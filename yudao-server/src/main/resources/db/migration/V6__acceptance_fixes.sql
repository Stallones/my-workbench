-- =============================================================================
-- V6: 阶段五验收失败项修复（销售订单数量列 + 工作台菜单形态）
-- =============================================================================
-- 依据：docs/phase5-plan.md §3 第 4 条、§5 失败路由；docs/phase5-report.md；
--       docs/decision-log.md D-010。
--
-- 背景 1（阶段三 schema 缺陷，G4 冒烟暴露）：
--   * V1 的 erp_sale_order.out_count / return_count 与
--     erp_sale_order_items.out_count / return_count 为 NULL 且无默认值；
--     采购订单对应列则是 NOT NULL DEFAULT 0。
--   * 销售订单创建时不写这四列，反审核在 ErpSaleOrderServiceImpl:149 直接
--     调用 getOutCount().compareTo(...)，命中 NULL 抛 NPE（HTTP 200 / code=500）。
--   * 销售出库/退货回写订单时同样会对明细的 out_count / return_count 调
--     compareTo，若不修，后续出库链路会再次 NPE。
--   * 修复：先把存量 NULL 回填为 0，再设 DEFAULT 0 + NOT NULL，与采购订单口径一致。
--
-- 背景 2（阶段四菜单形态缺陷，G5 浏览器验收暴露）：
--   * V4 把工作台做成根分组 30000（type=1, /workbench）+ 子页 30001
--     （type=2, index, component=workbench/index）。Vben 的菜单转换会把子路径
--     拼成绝对路径 /workbench/index，且 generateAccessible 对首子路由为绝对路径
--     的根路由不生成 redirect，因此访问 /workbench 只渲染布局并打印
--     "Component view not found"；实际页面在 /workbench/index。
--   * 修复：把 30000 改为顶级单页菜单（type=2, parent_id=0, path=/workbench,
--     component=workbench/index），删除子菜单 30001 及其授权。
--     顶级 type=2 菜单无 children，会作为 /workbench 直接渲染页面，不再依赖 redirect。
--   * 原阶段四判据「菜单 2 行」由 D-010 取代为「1 行顶级菜单 + 页面可渲染」。
--
-- 可重复执行：回填只更新 NULL；SET DEFAULT / SET NOT NULL 幂等；
--   菜单更新按主键；删除子菜单与授权按 id（不存在则 0 行）。
-- 回滚：
--   * 销售订单四列可 ALTER COLUMN ... DROP NOT NULL / DROP DEFAULT（不恢复 NULL 数据）；
--   * 工作台菜单需先重建 30001 及授权，再 UPDATE 30000 回 type=1/component=NULL。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. 销售订单数量列：回填 NULL + 默认值 + NOT NULL
-- ---------------------------------------------------------------------------
UPDATE erp_sale_order SET out_count = 0 WHERE out_count IS NULL;
UPDATE erp_sale_order SET return_count = 0 WHERE return_count IS NULL;
ALTER TABLE erp_sale_order ALTER COLUMN out_count SET DEFAULT 0;
ALTER TABLE erp_sale_order ALTER COLUMN out_count SET NOT NULL;
ALTER TABLE erp_sale_order ALTER COLUMN return_count SET DEFAULT 0;
ALTER TABLE erp_sale_order ALTER COLUMN return_count SET NOT NULL;

UPDATE erp_sale_order_items SET out_count = 0 WHERE out_count IS NULL;
UPDATE erp_sale_order_items SET return_count = 0 WHERE return_count IS NULL;
ALTER TABLE erp_sale_order_items ALTER COLUMN out_count SET DEFAULT 0;
ALTER TABLE erp_sale_order_items ALTER COLUMN out_count SET NOT NULL;
ALTER TABLE erp_sale_order_items ALTER COLUMN return_count SET DEFAULT 0;
ALTER TABLE erp_sale_order_items ALTER COLUMN return_count SET NOT NULL;

-- ---------------------------------------------------------------------------
-- 2. 工作台：根菜单改为顶级单页菜单，删除子菜单与授权
-- ---------------------------------------------------------------------------
UPDATE system_menu
SET type           = 2,
    component      = 'workbench/index',
    component_name = 'Workbench',
    keep_alive     = true,
    always_show    = true,
    updater        = 'flyway',
    update_time    = CURRENT_TIMESTAMP
WHERE id = 30000
  AND deleted = 0;

DELETE FROM system_role_menu WHERE menu_id = 30001;
DELETE FROM system_menu WHERE id = 30001;
