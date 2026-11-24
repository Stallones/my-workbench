-- V57: 项目库存拆分（甲供库存 + 物料库存纯只读）+ 工程管理新增「物料使用登记」
--      + 报销预设 7 分类字典规范 + 报销管理/供应商管理升为 ERP 根二级叶子菜单

-- ---------------------------------------------------------------------------
-- 0. 前置校验：确认关键目录、菜单与目标 path 无冲突
-- ---------------------------------------------------------------------------
DO $$
DECLARE
  missing text;
  conflicts text;
BEGIN
  SELECT string_agg(v.id::text, ', ') INTO missing
  FROM (VALUES (597), (617), (31401), (31500), (31021), (31683), (31641), (31642)) AS v(id)
  WHERE NOT EXISTS (
    SELECT 1 FROM system_menu m WHERE m.id = v.id AND m.deleted = 0
  );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V57 缺少前置菜单，已停止迁移: %', missing;
  END IF;

  SELECT string_agg(m.id::text || ':' || m.path, ', ') INTO conflicts
  FROM system_menu m
  WHERE m.deleted = 0
    AND m.parent_id = 597
    AND m.id NOT IN (31021, 31683)
    AND m.path IN ('reimburse', 'supplier');
  IF conflicts IS NOT NULL THEN
    RAISE EXCEPTION 'V57 ERP 根目录 597 下存在重复 path，已停止迁移: %', conflicts;
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 1. 扩展物料消耗（原辅材核销）操作方式约束，支持 DIRECT_USE（直接领用消耗）
-- ---------------------------------------------------------------------------
ALTER TABLE erp_stock_aux_consume DROP CONSTRAINT IF EXISTS chk_erp_stock_aux_consume_op;
ALTER TABLE erp_stock_aux_consume ADD CONSTRAINT chk_erp_stock_aux_consume_op
  CHECK (op_type IN ('DIRECT_USE', 'MARK_EMPTY', 'PHYSICAL_ADJUST', 'RESTOCK_CLEAR'));

-- ---------------------------------------------------------------------------
-- 2. 规范报销费用分类字典 erp_expense_category：仅启用 7 个预设分类
-- ---------------------------------------------------------------------------
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark,
                              creator, create_time, updater, update_time, deleted)
VALUES
  (3171, 1, '吃饭', 'MEAL',             'erp_expense_category', 0, '', '', 'V57 报销预设分类', 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3172, 2, '住宿', 'HOTEL',            'erp_expense_category', 0, '', '', 'V57 报销预设分类', 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3424, 3, '采购', 'PURCHASE_ADVANCE', 'erp_expense_category', 0, '', '', 'V57 报销预设分类', 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3425, 4, '机械', 'REPAIR',           'erp_expense_category', 0, '', '', 'V57 报销预设分类', 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3423, 5, '加油', 'FUEL',             'erp_expense_category', 0, '', '', 'V57 报销预设分类', 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3170, 6, '路费', 'TRAVEL',           'erp_expense_category', 0, '', '', 'V57 报销预设分类', 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3427, 7, '其他', 'OTHER',            'erp_expense_category', 0, '', '', 'V57 报销预设分类', 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO UPDATE
SET sort        = EXCLUDED.sort,
    label       = EXCLUDED.label,
    value       = EXCLUDED.value,
    dict_type   = EXCLUDED.dict_type,
    status      = 0,
    deleted     = 0,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP;

UPDATE system_dict_data
SET status      = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE dict_type = 'erp_expense_category'
  AND deleted = 0
  AND value NOT IN ('MEAL', 'HOTEL', 'PURCHASE_ADVANCE', 'REPAIR', 'FUEL', 'TRAVEL', 'OTHER');

-- ---------------------------------------------------------------------------
-- 3. 库存管理（617）拆分为「甲供库存」与「物料库存」
-- ---------------------------------------------------------------------------
UPDATE system_menu
SET name           = '甲供库存',
    parent_id      = 617,
    path           = 'owner-stock',
    icon           = 'ep:box',
    component      = 'erp/stock/owner-stock/index',
    component_name = 'ErpStockOwnerStock',
    sort           = 1,
    status         = 0,
    visible        = true,
    keep_alive     = true,
    always_show    = false,
    updater        = 'flyway',
    update_time    = CURRENT_TIMESTAMP
WHERE id = 31401 AND deleted = 0;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES
  (31694, '物料库存', 'erp:stock:query', 2, 2, 617, 'material-stock', 'ep:goods',
   'erp/stock/material-stock/index', 'ErpStockMaterialStock',
   0, true, true, false, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31695, '物料使用登记', 'erp:stock:query', 2, 35, 31500, 'material-usage', 'ep:document-checked',
   'erp/stock/material-usage/index', 'ErpStockMaterialUsage',
   0, true, true, false, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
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
    visible        = true,
    keep_alive     = true,
    always_show    = false,
    deleted        = 0,
    updater        = 'flyway',
    update_time    = CURRENT_TIMESTAMP;

-- ---------------------------------------------------------------------------
-- 4. 将物料消耗按钮权限 31641 / 31642 从 31401 迁入 31695「物料使用登记」
-- ---------------------------------------------------------------------------
UPDATE system_menu
SET parent_id   = 31695,
    name        = '物料使用登记新增',
    sort        = 1,
    status      = 0,
    visible     = true,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31641 AND deleted = 0;

UPDATE system_menu
SET parent_id   = 31695,
    name        = '物料使用登记作废',
    sort        = 2,
    status      = 0,
    visible     = true,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31642 AND deleted = 0;

-- ---------------------------------------------------------------------------
-- 5. 报销管理（31021）与供应商管理（31683）升为 ERP 根（597）下的二级叶子菜单
-- ---------------------------------------------------------------------------
UPDATE system_menu
SET parent_id   = 597,
    name        = '报销管理',
    path        = 'reimburse',
    sort        = 46,
    status      = 0,
    visible     = true,
    always_show = false,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31021 AND deleted = 0;

UPDATE system_menu
SET parent_id   = 597,
    name        = '供应商管理',
    path        = 'supplier',
    sort        = 47,
    status      = 0,
    visible     = true,
    always_show = false,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31683 AND deleted = 0;

-- ---------------------------------------------------------------------------
-- 6. 幂等补齐角色菜单授权（角色 1、300 及原 31401 / 31021 / 31683 授权角色）
-- ---------------------------------------------------------------------------
WITH target_grants AS (
    SELECT DISTINCT v.role_id, v.menu_id
    FROM (
        SELECT role_id, 31694 AS menu_id FROM system_role_menu WHERE deleted = 0 AND menu_id = 31401
        UNION
        SELECT 1::bigint, 31694
        UNION
        SELECT 300::bigint, 31694
        UNION
        SELECT role_id, 31695 AS menu_id FROM system_role_menu WHERE deleted = 0 AND menu_id = 31401
        UNION
        SELECT 1::bigint, 31695
        UNION
        SELECT 300::bigint, 31695
        UNION
        SELECT 1::bigint, 31021
        UNION
        SELECT 300::bigint, 31021
        UNION
        SELECT 1::bigint, 31683
        UNION
        SELECT 300::bigint, 31683
    ) AS v
    WHERE EXISTS (SELECT 1 FROM system_menu m WHERE m.id = v.menu_id AND m.deleted = 0)
      AND NOT EXISTS (
        SELECT 1 FROM system_role_menu rm
        WHERE rm.role_id = v.role_id AND rm.menu_id = v.menu_id AND rm.deleted = 0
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

SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 31695), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 1), true);
SELECT setval('system_dict_data_seq', COALESCE((SELECT MAX(id) FROM system_dict_data), 3428), true);
