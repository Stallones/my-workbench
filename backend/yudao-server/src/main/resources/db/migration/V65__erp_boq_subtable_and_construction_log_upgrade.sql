-- =============================================================================
-- V65: 1. 合同清单（31002）改挂项目台账（31001）子表：迁移查询权限 31300、停用隐藏 31002
--      2. 新增施工日志独立编辑隐藏菜单（31736）及角色授权
--      3. erp_construction_log_material 新增 source_bill_type（MANUAL / OWNER_SUPPLIED_IN / PURCHASE_IN）
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 0. 前置校验：确认目标目录/菜单存在，且无路径冲突
-- ---------------------------------------------------------------------------
DO $$
DECLARE
    conflicts text;
BEGIN
    IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id = 31001 AND deleted = 0) THEN
        RAISE EXCEPTION 'V65 缺少前置菜单 31001（项目台账），已停止迁移';
    END IF;

    IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id = 31500 AND deleted = 0) THEN
        RAISE EXCEPTION 'V65 缺少前置菜单 31500（工程管理），已停止迁移';
    END IF;

    IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id = 31730 AND deleted = 0) THEN
        RAISE EXCEPTION 'V65 缺少前置菜单 31730（施工日志），已停止迁移';
    END IF;

    SELECT string_agg(m.id::text || ':' || m.path, ', ') INTO conflicts
    FROM system_menu m
    WHERE m.deleted = 0
      AND m.parent_id = 31500
      AND m.id <> 31736
      AND m.path = 'construction-log-form';
    IF conflicts IS NOT NULL THEN
        RAISE EXCEPTION 'V65 工程管理 31500 下存在重复 path，已停止迁移: %', conflicts;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 1. 合同清单权限迁移与独立菜单停用隐藏
--    * 保留 31300（erp:boq:query）及现有角色授权，仅将 parent_id 迁至 31001（项目台账）
--    * 停用并隐藏独立菜单 31002，并软删除指向 31002 的角色菜单关联
-- ---------------------------------------------------------------------------
UPDATE system_menu
SET parent_id   = 31001,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0
  AND id = 31300
  AND parent_id <> 31001
  AND EXISTS (SELECT 1 FROM system_menu p WHERE p.id = 31001 AND p.deleted = 0);

UPDATE system_menu
SET status      = 1,
    visible     = false,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0
  AND id = 31002
  AND (status <> 1 OR visible IS DISTINCT FROM false);

UPDATE system_role_menu rm
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE rm.deleted = 0
  AND rm.menu_id = 31002;

-- ---------------------------------------------------------------------------
-- 2. 新增施工日志独立编辑隐藏菜单（31736, visible = false, keep_alive = false）
--    * 路由：/erp/engineering/construction-log-form -> erp/construction/engineering/construction-log/form-page
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES
  (31736, '施工日志编辑', '', 2, 94, 31500, 'construction-log-form', 'ep:edit',
   'erp/construction/engineering/construction-log/form-page', 'ErpConstructionLogForm',
   0, false, false, false, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO UPDATE
SET name           = EXCLUDED.name,
    permission     = EXCLUDED.permission,
    type           = EXCLUDED.type,
    sort           = EXCLUDED.sort,
    parent_id      = EXCLUDED.parent_id,
    path           = EXCLUDED.path,
    icon           = EXCLUDED.icon,
    component      = EXCLUDED.component,
    component_name = EXCLUDED.component_name,
    status         = 0,
    visible        = false,
    keep_alive     = false,
    always_show    = false,
    deleted        = 0,
    updater        = 'flyway',
    update_time    = CURRENT_TIMESTAMP;

WITH target_roles AS (
    SELECT DISTINCT role_id
    FROM system_role_menu
    WHERE deleted = 0 AND menu_id = 31730
    UNION
    SELECT 1::bigint
    UNION
    SELECT 300::bigint
),
target_grants AS (
    SELECT r.role_id, 31736::bigint AS menu_id
    FROM target_roles r
    WHERE EXISTS (SELECT 1 FROM system_role sr WHERE sr.id = r.role_id AND sr.deleted = 0)
      AND EXISTS (SELECT 1 FROM system_menu m WHERE m.id = 31736 AND m.deleted = 0)
      AND NOT EXISTS (
        SELECT 1 FROM system_role_menu rm
        WHERE rm.role_id = r.role_id AND rm.menu_id = 31736 AND rm.deleted = 0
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

-- ---------------------------------------------------------------------------
-- 3. 施工日志材料快照表扩展 source_bill_type（支持手工 / 甲供入库 / 采购入库合并勾选防重）
-- ---------------------------------------------------------------------------
ALTER TABLE erp_construction_log_material
    ADD COLUMN IF NOT EXISTS source_bill_type varchar(32) NOT NULL DEFAULT 'MANUAL';

UPDATE erp_construction_log_material
SET source_bill_type = 'OWNER_SUPPLIED_IN'
WHERE source_bill_type = 'MANUAL'
  AND (source_stock_in_id IS NOT NULL OR source_stock_in_item_id IS NOT NULL);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'chk_erp_construction_log_material_source_bill_type'
          AND conrelid = 'erp_construction_log_material'::regclass
    ) THEN
        ALTER TABLE erp_construction_log_material
            ADD CONSTRAINT chk_erp_construction_log_material_source_bill_type
            CHECK (source_bill_type IN ('MANUAL', 'OWNER_SUPPLIED_IN', 'PURCHASE_IN'));
    END IF;
END $$;

COMMENT ON COLUMN erp_construction_log_material.source_bill_type IS '来源单据类型：MANUAL 手填 / OWNER_SUPPLIED_IN 甲供入库 / PURCHASE_IN 采购入库';

-- ---------------------------------------------------------------------------
-- 4. 重置序列
-- ---------------------------------------------------------------------------
SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 31736), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 1), true);
