-- =============================================================================
-- V82: 库存流转与菜单收口（第一刀 + A1）
--
-- 1. 将「甲供入库」(31403)、「甲供退回」(31405)、「物料盘点登记」(31695)
--    及隐藏表单页「甲供入库编辑」(31692)、「甲供退回编辑」(31693)
--    从工程管理(31500)迁入库存管理(617)，并规范库存管理下排序：
--      10 甲供入库 / 20 甲供退回 / 30 甲供库存 / 40 物料盘点登记 / 50 物料库存 / 60 仓库信息
-- 2. 停用并隐藏冗余只读台账菜单及查询按钮：
--      31402 库存批次 / 31413 批次查询 / 31404 消耗台账 / 31419 消耗台账查询
-- 3. 角色菜单卫生：幂等补齐持有迁入菜单(31403/31405/31695)有效角色的目录 617 授权，
--    并软删除指向已停用菜单(31402/31413/31404/31419)的 system_role_menu 记录。
--    严格遵守 V78 红线：不授予任何 ai_operator 禁授权限。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 0. 前置校验：确认关键目录、页面菜单存在且库存管理 617 下无 path 冲突
-- ---------------------------------------------------------------------------
DO $$
DECLARE
    missing text;
    conflicts text;
BEGIN
    SELECT string_agg(v.id::text, ', ') INTO missing
    FROM (VALUES
        (617), (31500), (31401), (31694), (31403), (31405), (31692), (31693), (31695), (618)
    ) AS v(id)
    WHERE NOT EXISTS (
        SELECT 1 FROM system_menu m WHERE m.id = v.id AND m.deleted = 0
    );
    IF missing IS NOT NULL THEN
        RAISE EXCEPTION 'V82 缺少前置菜单，已停止迁移: %', missing;
    END IF;

    SELECT string_agg(m.id::text || ':' || m.path, ', ') INTO conflicts
    FROM system_menu m
    WHERE m.deleted = 0
      AND m.status = 0
      AND m.parent_id = 617
      AND m.id NOT IN (31403, 31405, 31692, 31693, 31695)
      AND m.path IN (
          'owner-supplied-in',
          'owner-return',
          'owner-supplied-in-form',
          'owner-return-form',
          'material-usage'
      );
    IF conflicts IS NOT NULL THEN
        RAISE EXCEPTION 'V82 库存管理 617 下存在重复 path，已停止迁移: %', conflicts;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 1. 迁入库存管理(617)并规范可见菜单与隐藏编辑页排序
-- ---------------------------------------------------------------------------
UPDATE system_menu AS m
SET parent_id   = 617,
    sort        = v.sort,
    status      = 0,
    visible     = v.visible,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
FROM (VALUES
    (31403, 10, true),   -- 甲供入库
    (31405, 20, true),   -- 甲供退回
    (31401, 30, true),   -- 甲供库存
    (31695, 40, true),   -- 物料盘点登记
    (31694, 50, true),   -- 物料库存
    (618,   60, true),   -- 仓库信息
    (31692, 92, false),  -- 甲供入库编辑（隐藏表单页）
    (31693, 93, false)   -- 甲供退回编辑（隐藏表单页）
) AS v(id, sort, visible)
WHERE m.id = v.id
  AND m.deleted = 0
  AND (m.parent_id IS DISTINCT FROM 617
       OR m.sort IS DISTINCT FROM v.sort
       OR m.status IS DISTINCT FROM 0
       OR m.visible IS DISTINCT FROM v.visible);

-- ---------------------------------------------------------------------------
-- 2. 停用并隐藏冗余只读台账菜单及查询按钮
-- ---------------------------------------------------------------------------
UPDATE system_menu
SET status      = 1,
    visible     = false,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0
  AND id IN (31402, 31413, 31404, 31419)
  AND (status <> 1 OR visible IS DISTINCT FROM false);

-- ---------------------------------------------------------------------------
-- 3. 角色菜单卫生：补齐目录 617 授权 + 清理已停用菜单授权
-- ---------------------------------------------------------------------------
WITH target_grants AS (
    SELECT DISTINCT rm.role_id, 617::bigint AS menu_id
    FROM system_role_menu rm
    INNER JOIN system_role sr ON sr.id = rm.role_id AND sr.deleted = 0
    WHERE rm.deleted = 0
      AND rm.menu_id IN (31403, 31405, 31695)
      AND EXISTS (SELECT 1 FROM system_menu m WHERE m.id = 617 AND m.deleted = 0)
      AND NOT EXISTS (
          SELECT 1 FROM system_role_menu existing
          WHERE existing.role_id = rm.role_id
            AND existing.menu_id = 617
            AND existing.deleted = 0
      )
),
ordered_grants AS (
    SELECT role_id, menu_id, ROW_NUMBER() OVER (ORDER BY role_id, menu_id) AS seq
    FROM target_grants
),
id_base AS (
    SELECT COALESCE(MAX(id), 0) AS base_id FROM system_role_menu
)
INSERT INTO system_role_menu (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT id_base.base_id + ordered_grants.seq,
       ordered_grants.role_id,
       ordered_grants.menu_id,
       'flyway',
       CURRENT_TIMESTAMP,
       'flyway',
       CURRENT_TIMESTAMP,
       0,
       1
FROM ordered_grants
CROSS JOIN id_base;

UPDATE system_role_menu
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0
  AND menu_id IN (31402, 31413, 31404, 31419);

SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 1), true);

-- ---------------------------------------------------------------------------
-- 4. 自检断言
-- ---------------------------------------------------------------------------
DO $$
DECLARE
    invalid text;
BEGIN
    SELECT string_agg(v.id::text, ', ') INTO invalid
    FROM (VALUES (31403), (31405), (31401), (31695), (31694), (618)) AS v(id)
    WHERE NOT EXISTS (
        SELECT 1 FROM system_menu m
        WHERE m.id = v.id
          AND m.deleted = 0
          AND m.parent_id = 617
          AND m.status = 0
          AND m.visible = true
    );
    IF invalid IS NOT NULL THEN
        RAISE EXCEPTION 'V82 库存管理可见子菜单校验失败: %', invalid;
    END IF;

    SELECT string_agg(v.id::text, ', ') INTO invalid
    FROM (VALUES (31692), (31693)) AS v(id)
    WHERE NOT EXISTS (
        SELECT 1 FROM system_menu m
        WHERE m.id = v.id
          AND m.deleted = 0
          AND m.parent_id = 617
          AND m.status = 0
          AND m.visible = false
    );
    IF invalid IS NOT NULL THEN
        RAISE EXCEPTION 'V82 库存管理隐藏表单菜单校验失败: %', invalid;
    END IF;

    SELECT string_agg(v.id::text, ', ') INTO invalid
    FROM (VALUES (31402), (31413), (31404), (31419)) AS v(id)
    WHERE EXISTS (
        SELECT 1 FROM system_menu m
        WHERE m.id = v.id
          AND m.deleted = 0
          AND (m.status <> 1 OR m.visible IS DISTINCT FROM false)
    );
    IF invalid IS NOT NULL THEN
        RAISE EXCEPTION 'V82 冗余库存台账菜单未停用隐藏: %', invalid;
    END IF;
END $$;
