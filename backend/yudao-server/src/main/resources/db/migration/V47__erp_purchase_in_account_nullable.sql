-- =============================================================================
-- V47: 采购入库单结算账户 account_id 允许为空（对齐采购订单可空口径）
--
-- 背景：采购订单 account_id 为可选字段；订单审批自动生成 1:1 采购入库草稿时，
-- 若订单未指定结算账户，erp_purchase_in.account_id 原 NOT NULL 约束会触发写入失败。
-- 幂等：检查 is_nullable = 'NO' 再执行 DROP NOT NULL，并在末尾校验生效。
-- =============================================================================

DO $$
BEGIN
  IF EXISTS (
    SELECT 1
    FROM information_schema.columns
    WHERE table_schema = current_schema()
      AND table_name = 'erp_purchase_in'
      AND column_name = 'account_id'
      AND is_nullable = 'NO'
  ) THEN
    ALTER TABLE erp_purchase_in ALTER COLUMN account_id DROP NOT NULL;
  END IF;
END $$;

DO $$
BEGIN
  IF EXISTS (
    SELECT 1
    FROM information_schema.columns
    WHERE table_schema = current_schema()
      AND table_name = 'erp_purchase_in'
      AND column_name = 'account_id'
      AND is_nullable <> 'YES'
  ) THEN
    RAISE EXCEPTION 'V47 放开 erp_purchase_in.account_id 可空失败';
  END IF;
END $$;
