-- =============================================================================
-- V43: 甲供管理独立目录 + 定额清单更名 + 辅材核销按钮
--
-- 1. ERP 根 597 下新增「甲供管理」31640，31403/31405 改挂。
-- 2. 31603「定额参考库」更名「定额清单」。
-- 3. 项目库存 31401 下新增辅材核销按钮 31641 / 31642。
-- 幂等：菜单 ON CONFLICT DO NOTHING；改挂/更名幂等 UPDATE；
--       授权按 role_id + menu_id 判重。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 0. 前置校验
-- ---------------------------------------------------------------------------
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id = 597 AND deleted = 0) THEN
    RAISE EXCEPTION 'V43 缺少 ERP 根菜单 597，已停止迁移';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id = 617 AND deleted = 0) THEN
    RAISE EXCEPTION 'V43 缺少库存管理目录 617，已停止迁移';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id = 31401 AND deleted = 0) THEN
    RAISE EXCEPTION 'V43 缺少项目库存菜单 31401，已停止迁移';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id = 31403 AND deleted = 0) THEN
    RAISE EXCEPTION 'V43 缺少甲供入库菜单 31403，已停止迁移';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id = 31405 AND deleted = 0) THEN
    RAISE EXCEPTION 'V43 缺少甲供退回菜单 31405，已停止迁移';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id = 31603 AND deleted = 0) THEN
    RAISE EXCEPTION 'V43 缺少定额菜单 31603，已停止迁移';
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 1. 甲供管理独立目录
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31640, '甲供管理', '', 1, 35, 597, 'owner-supply', 'ep:box',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

UPDATE system_menu
SET parent_id = 31640,
    sort = 1,
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31403 AND deleted = 0;

UPDATE system_menu
SET parent_id = 31640,
    sort = 2,
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31405 AND deleted = 0;

-- ---------------------------------------------------------------------------
-- 2. 定额清单更名
-- ---------------------------------------------------------------------------
UPDATE system_menu
SET name = '定额清单',
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31603 AND deleted = 0;

-- ---------------------------------------------------------------------------
-- 3. 辅材核销按钮
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31641, '乙供辅材核销', 'erp:stock:aux-consume', 3, 10, 31401, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31642, '辅材核销作废', 'erp:stock:aux-consume-void', 3, 11, 31401, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 4. 校验菜单属性与父级
-- ---------------------------------------------------------------------------
DO $$
DECLARE
  missing text;
BEGIN
  SELECT string_agg(v.id::text || ':' || v.parent_id::text, ', ') INTO missing
  FROM (VALUES
      (31640, 597, 1::int2),
      (31403, 31640, 2::int2),
      (31405, 31640, 2::int2),
      (31641, 31401, 3::int2),
      (31642, 31401, 3::int2)
  ) AS v(id, parent_id, type)
  WHERE NOT EXISTS (
    SELECT 1 FROM system_menu m
    WHERE m.id = v.id AND m.deleted = 0
      AND m.parent_id = v.parent_id
      AND m.type = v.type
  );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V43 菜单 ID 被占用或属性不符，缺少: %', missing;
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM system_menu m
    WHERE m.id = 31403 AND m.deleted = 0
      AND m.component_name = 'ErpStockOwnerSuppliedIn'
  ) THEN
    RAISE EXCEPTION 'V43 甲供入库菜单 31403 组件名被改动';
  END IF;
  IF NOT EXISTS (
    SELECT 1 FROM system_menu m
    WHERE m.id = 31405 AND m.deleted = 0
      AND m.component_name = 'ErpStockOwnerReturn'
  ) THEN
    RAISE EXCEPTION 'V43 甲供退回菜单 31405 组件名被改动';
  END IF;
  IF NOT EXISTS (
    SELECT 1 FROM system_menu m
    WHERE m.id = 31603 AND m.deleted = 0 AND m.name = '定额清单'
  ) THEN
    RAISE EXCEPTION 'V43 定额菜单 31603 更名失败';
  END IF;

  SELECT string_agg(m.id::text || ':' || m.name || '->' || m.parent_id::text, ', ') INTO missing
  FROM system_menu m
  WHERE m.deleted = 0
    AND m.id IN (31640, 31641, 31642)
    AND NOT EXISTS (
      SELECT 1 FROM system_menu p WHERE p.id = m.parent_id AND p.deleted = 0
    );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V43 存在悬空 parent_id，已停止迁移: %', missing;
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 5. 授权 role 1 / 300
-- ---------------------------------------------------------------------------
WITH missing_grant AS (
    SELECT v.role_id,
           v.menu_id,
           ROW_NUMBER() OVER (ORDER BY v.role_id, v.menu_id) AS seq
    FROM (VALUES
        (1, 31640), (1, 31641), (1, 31642),
        (300, 31640), (300, 31641), (300, 31642)
    ) AS v(role_id, menu_id)
    WHERE EXISTS (
        SELECT 1 FROM system_menu m WHERE m.id = v.menu_id AND m.deleted = 0
    )
      AND NOT EXISTS (
        SELECT 1 FROM system_role_menu rm
        WHERE rm.role_id = v.role_id AND rm.menu_id = v.menu_id AND rm.deleted = 0
    )
), id_base AS (
    SELECT COALESCE(MAX(id), 0) AS base_id FROM system_role_menu
)
INSERT INTO system_role_menu (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT id_base.base_id + missing_grant.seq,
       missing_grant.role_id,
       missing_grant.menu_id,
       'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, 1
FROM missing_grant
CROSS JOIN id_base
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 6. 推进序列
-- ---------------------------------------------------------------------------
SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 12939), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 9099), true);
