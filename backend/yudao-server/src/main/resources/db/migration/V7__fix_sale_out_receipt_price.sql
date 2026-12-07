-- =============================================================================
-- V7: E2E D-01 修复（销售出库 receipt_price 为 NULL 导致反审批 NPE）
-- =============================================================================
-- 依据：.local/e2e-report.md D-01（2026-11-17 E2E）。
--
-- 背景：
--   * V1 的 erp_sale_out.receipt_price 为 NULL 且无默认值；
--     创建销售出库（ErpSaleOutServiceImpl.createSaleOut）不写该列。
--   * 反审批在 ErpSaleOutServiceImpl:175 直接调用
--     getReceiptPrice().compareTo(BigDecimal.ZERO)，命中 NULL 抛 NPE
--     （HTTP 200 / code=500「系统异常」），导致任何新建销售出库单无法反审批、
--     库存无法回补。
--   * 与 V6 对 erp_sale_order.out_count 的修法一致：先把存量 NULL 回填 0，
--     再设 DEFAULT 0 + NOT NULL，语义上 0 表示未收款。
--
-- 说明：不修改已应用的 V1–V6；本迁移只动 erp_sale_out.receipt_price。
-- 可重复执行（UPDATE 幂等；SET DEFAULT / NOT NULL 幂等）。
-- =============================================================================

UPDATE erp_sale_out SET receipt_price = 0 WHERE receipt_price IS NULL;

ALTER TABLE erp_sale_out ALTER COLUMN receipt_price SET DEFAULT 0;
ALTER TABLE erp_sale_out ALTER COLUMN receipt_price SET NOT NULL;
