-- =============================================================================
-- V6: 阶段五验收失败项修复（销售订单数量列）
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
-- 可重复执行：回填只更新 NULL；SET DEFAULT / SET NOT NULL 幂等；
--   菜单更新按主键；删除子菜单与授权按 id（不存在则 0 行）。
-- 回滚：
--   * 销售订单四列可 ALTER COLUMN ... DROP NOT NULL / DROP DEFAULT（不恢复 NULL 数据）。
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
-- 2. 旧工作台菜单段已由 D-024 删除；施工业务菜单改由 V15+ 挂在 ERP 根 597。
-- ---------------------------------------------------------------------------
