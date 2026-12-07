-- V56: 采购订单、甲供入库、甲供退回全屏工作台改由隐藏菜单独立页面承载

-- ---------------------------------------------------------------------------
-- 1. 新增 3 个隐藏菜单页面（visible = false, keep_alive = false）
--    * 31691: /erp/purchase/order-form -> erp/purchase/order/form-page
--    * 31692: /erp/engineering/owner-supplied-in-form -> erp/stock/owner-supplied-in/form-page
--    * 31693: /erp/engineering/owner-return-form -> erp/stock/owner-return/form-page
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES
  (31691, '采购订单编辑', '', 2, 91, 636, 'order-form', 'ep:edit',
   'erp/purchase/order/form-page', 'ErpPurchaseOrderForm',
   0, false, false, false, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31692, '甲供入库编辑', '', 2, 92, 31500, 'owner-supplied-in-form', 'ep:edit',
   'erp/stock/owner-supplied-in/form-page', 'ErpStockOwnerSuppliedInForm',
   0, false, false, false, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31693, '甲供退回编辑', '', 2, 93, 31500, 'owner-return-form', 'ep:edit',
   'erp/stock/owner-return/form-page', 'ErpStockOwnerReturnForm',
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

-- ---------------------------------------------------------------------------
-- 2. 幂等补齐角色菜单授权（角色 1、300 及原列表页已授权角色）
-- ---------------------------------------------------------------------------
WITH target_grants AS (
    SELECT DISTINCT v.role_id, v.menu_id
    FROM (
        SELECT role_id, 31691 AS menu_id FROM system_role_menu WHERE deleted = 0 AND menu_id = 700
        UNION
        SELECT 1::bigint, 31691
        UNION
        SELECT 300::bigint, 31691
        UNION
        SELECT role_id, 31692 AS menu_id FROM system_role_menu WHERE deleted = 0 AND menu_id = 31403
        UNION
        SELECT 1::bigint, 31692
        UNION
        SELECT 300::bigint, 31692
        UNION
        SELECT role_id, 31693 AS menu_id FROM system_role_menu WHERE deleted = 0 AND menu_id = 31405
        UNION
        SELECT 1::bigint, 31693
        UNION
        SELECT 300::bigint, 31693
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

SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 31693), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 1), true);
