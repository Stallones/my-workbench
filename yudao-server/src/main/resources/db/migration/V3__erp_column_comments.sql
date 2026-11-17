-- =============================================================================
-- V3: ERP 列注释
-- =============================================================================
-- 依据：docs/plan.md §3.2.2（P-10 金额单位「元」）；docs/erp-schema-map.md §0.5
--       （status 语义必须逐表标注：主数据 common_status 0/1，单据 erp_audit_status 10/20）。
-- 说明：
--   * 只加 COMMENT ON COLUMN，不改列类型/默认值/可空性，可重复执行。
--   * 金额注释统一为「元」（D-007）；不改 DO 字段名与 DO 注释。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. 主数据状态：common_status 0 开启 / 1 关闭
-- ---------------------------------------------------------------------------
COMMENT ON COLUMN erp_product.status IS '状态：0 开启 / 1 关闭（common_status）';
COMMENT ON COLUMN erp_product_category.status IS '状态：0 开启 / 1 关闭（common_status）';
COMMENT ON COLUMN erp_product_unit.status IS '状态：0 开启 / 1 关闭（common_status）';
COMMENT ON COLUMN erp_supplier.status IS '状态：0 开启 / 1 关闭（common_status）';
COMMENT ON COLUMN erp_customer.status IS '状态：0 开启 / 1 关闭（common_status）';
COMMENT ON COLUMN erp_warehouse.status IS '状态：0 开启 / 1 关闭（common_status）';
COMMENT ON COLUMN erp_account.status IS '状态：0 开启 / 1 关闭（common_status）';

COMMENT ON COLUMN erp_account.default_status IS '是否默认账户：true 是 / false 否';
COMMENT ON COLUMN erp_warehouse.default_status IS '是否默认仓库：true 是 / false 否';

-- ---------------------------------------------------------------------------
-- 2. 单据状态：erp_audit_status 10 未审核 / 20 已审核
-- ---------------------------------------------------------------------------
COMMENT ON COLUMN erp_purchase_order.status IS '状态：10 未审核 / 20 已审核（erp_audit_status）';
COMMENT ON COLUMN erp_purchase_in.status IS '状态：10 未审核 / 20 已审核（erp_audit_status）';
COMMENT ON COLUMN erp_purchase_return.status IS '状态：10 未审核 / 20 已审核（erp_audit_status）';
COMMENT ON COLUMN erp_sale_order.status IS '状态：10 未审核 / 20 已审核（erp_audit_status）';
COMMENT ON COLUMN erp_sale_out.status IS '状态：10 未审核 / 20 已审核（erp_audit_status）';
COMMENT ON COLUMN erp_sale_return.status IS '状态：10 未审核 / 20 已审核（erp_audit_status）';
COMMENT ON COLUMN erp_stock_in.status IS '状态：10 未审核 / 20 已审核（erp_audit_status）';
COMMENT ON COLUMN erp_stock_out.status IS '状态：10 未审核 / 20 已审核（erp_audit_status）';
COMMENT ON COLUMN erp_stock_move.status IS '状态：10 未审核 / 20 已审核（erp_audit_status）';
COMMENT ON COLUMN erp_stock_check.status IS '状态：10 未审核 / 20 已审核（erp_audit_status）';
COMMENT ON COLUMN erp_finance_payment.status IS '状态：10 未审核 / 20 已审核（erp_audit_status）';
COMMENT ON COLUMN erp_finance_receipt.status IS '状态：10 未审核 / 20 已审核（erp_audit_status）';

-- ---------------------------------------------------------------------------
-- 3. 财务金额：统一「元」（P-10）
-- ---------------------------------------------------------------------------
COMMENT ON COLUMN erp_finance_payment.total_price IS '合计金额，单位：元';
COMMENT ON COLUMN erp_finance_payment.discount_price IS '优惠金额，单位：元';
COMMENT ON COLUMN erp_finance_payment.payment_price IS '本次付款金额，单位：元';

COMMENT ON COLUMN erp_finance_payment_item.total_price IS '合计金额，单位：元';
COMMENT ON COLUMN erp_finance_payment_item.paid_price IS '已付金额，单位：元';
COMMENT ON COLUMN erp_finance_payment_item.payment_price IS '本次付款金额，单位：元';

COMMENT ON COLUMN erp_finance_receipt.total_price IS '合计金额，单位：元';
COMMENT ON COLUMN erp_finance_receipt.discount_price IS '优惠金额，单位：元';
COMMENT ON COLUMN erp_finance_receipt.receipt_price IS '本次收款金额，单位：元';

COMMENT ON COLUMN erp_finance_receipt_item.total_price IS '合计金额，单位：元';
COMMENT ON COLUMN erp_finance_receipt_item.receipted_price IS '已收金额，单位：元';
COMMENT ON COLUMN erp_finance_receipt_item.receipt_price IS '本次收款金额，单位：元';
