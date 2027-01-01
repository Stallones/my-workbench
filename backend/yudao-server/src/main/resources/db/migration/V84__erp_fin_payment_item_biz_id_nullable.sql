-- =============================================================================
-- V84: 允许付款明细 biz_id 为空（对齐手工 OTHER 付款明细无来源单据口径）
-- 背景：ErpFinPaymentServiceImpl 允许非源单绑定（OTHER）付款明细不传 bizId，
--       但 V13 原表定义 biz_id int8 NOT NULL，导致手工其他付款明细落库失败。
--       唯一索引 uk_erp_fin_payment_item (payment_id, biz_type, biz_id) WHERE deleted = 0
--       在 PostgreSQL 中对 NULL 视作互异，天然支持同单多条手工 OTHER 明细。
-- =============================================================================

ALTER TABLE erp_fin_payment_item
  ALTER COLUMN biz_id DROP NOT NULL;

COMMENT ON COLUMN erp_fin_payment_item.biz_id IS '来源业务单据编号（手工 OTHER 付款明细可为空）';
