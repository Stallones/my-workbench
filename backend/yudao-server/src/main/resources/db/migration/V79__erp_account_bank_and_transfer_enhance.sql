-- =============================================================================
-- V79: 结算账户银行档案完善与账户转账网银要素增强
--
-- 1. erp_account 新增开户户名、银行账号、开户银行、开户支行、开户省市、联行号
--    （DDL 层保持可空以兼容历史数据与测试夹具；公户必填在 Service/API 层校验）。
-- 2. erp_fin_account_transfer 新增手续费、用途、银行/客户方流水号、跨行标识及双方银行快照
--    （电子回单附件统一存 erp_fin_attachment，biz_type = 'ACCOUNT_TRANSFER'，遵守 STO-2）。
--
-- 幂等：ADD COLUMN IF NOT EXISTS / CREATE INDEX IF NOT EXISTS；无外键、无 tenant_id；金额 numeric(24,6)。
-- =============================================================================

SET lock_timeout = '5s';

-- ---------------------------------------------------------------------------
-- 1. erp_account 银行档案字段
-- ---------------------------------------------------------------------------
ALTER TABLE erp_account
  ADD COLUMN IF NOT EXISTS account_holder_name varchar(128) NULL,
  ADD COLUMN IF NOT EXISTS bank_account_no varchar(64) NULL,
  ADD COLUMN IF NOT EXISTS bank_name varchar(64) NULL,
  ADD COLUMN IF NOT EXISTS bank_branch_name varchar(128) NULL,
  ADD COLUMN IF NOT EXISTS bank_province varchar(64) NULL,
  ADD COLUMN IF NOT EXISTS bank_city varchar(64) NULL,
  ADD COLUMN IF NOT EXISTS bank_union_no varchar(32) NULL;

COMMENT ON COLUMN erp_account.account_holder_name IS '开户户名（公户必填，私户选填）';
COMMENT ON COLUMN erp_account.bank_account_no IS '银行账号/卡号（公户必填，私户选填）';
COMMENT ON COLUMN erp_account.bank_name IS '开户银行名称（公户必填，私户选填）';
COMMENT ON COLUMN erp_account.bank_branch_name IS '开户支行全称';
COMMENT ON COLUMN erp_account.bank_province IS '开户省份';
COMMENT ON COLUMN erp_account.bank_city IS '开户城市/区县';
COMMENT ON COLUMN erp_account.bank_union_no IS '联行号（CNAPS）';

CREATE INDEX IF NOT EXISTS idx_erp_account_bank_no
  ON erp_account (bank_account_no)
  WHERE deleted = 0 AND bank_account_no IS NOT NULL;

-- ---------------------------------------------------------------------------
-- 2. erp_fin_account_transfer 网银要素与双方银行快照字段
-- ---------------------------------------------------------------------------
ALTER TABLE erp_fin_account_transfer
  ADD COLUMN IF NOT EXISTS fee_amount numeric(24,6) NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS purpose varchar(64) NULL,
  ADD COLUMN IF NOT EXISTS bank_txn_no varchar(100) NULL,
  ADD COLUMN IF NOT EXISTS cross_bank bool NULL,
  ADD COLUMN IF NOT EXISTS from_account_holder_name varchar(128) NULL,
  ADD COLUMN IF NOT EXISTS from_bank_account_no varchar(64) NULL,
  ADD COLUMN IF NOT EXISTS from_bank_name varchar(64) NULL,
  ADD COLUMN IF NOT EXISTS from_bank_branch_name varchar(128) NULL,
  ADD COLUMN IF NOT EXISTS from_bank_province varchar(64) NULL,
  ADD COLUMN IF NOT EXISTS from_bank_city varchar(64) NULL,
  ADD COLUMN IF NOT EXISTS from_bank_union_no varchar(32) NULL,
  ADD COLUMN IF NOT EXISTS to_account_holder_name varchar(128) NULL,
  ADD COLUMN IF NOT EXISTS to_bank_account_no varchar(64) NULL,
  ADD COLUMN IF NOT EXISTS to_bank_name varchar(64) NULL,
  ADD COLUMN IF NOT EXISTS to_bank_branch_name varchar(128) NULL,
  ADD COLUMN IF NOT EXISTS to_bank_province varchar(64) NULL,
  ADD COLUMN IF NOT EXISTS to_bank_city varchar(64) NULL,
  ADD COLUMN IF NOT EXISTS to_bank_union_no varchar(32) NULL;

COMMENT ON COLUMN erp_fin_account_transfer.fee_amount IS '转账手续费，单位：元（默认 0，从转出账户另行扣减）';
COMMENT ON COLUMN erp_fin_account_transfer.purpose IS '转账用途（如：劳务费、备用金、内部调拨、补回私户垫付）';
COMMENT ON COLUMN erp_fin_account_transfer.bank_txn_no IS '银行/客户方流水号';
COMMENT ON COLUMN erp_fin_account_transfer.cross_bank IS '是否跨行：false 同行 / true 跨行';
COMMENT ON COLUMN erp_fin_account_transfer.from_account_holder_name IS '付款方开户户名快照';
COMMENT ON COLUMN erp_fin_account_transfer.from_bank_account_no IS '付款方银行账号快照';
COMMENT ON COLUMN erp_fin_account_transfer.from_bank_name IS '付款方开户银行快照';
COMMENT ON COLUMN erp_fin_account_transfer.from_bank_branch_name IS '付款方开户支行快照';
COMMENT ON COLUMN erp_fin_account_transfer.from_bank_province IS '付款方开户省份快照';
COMMENT ON COLUMN erp_fin_account_transfer.from_bank_city IS '付款方开户城市/区县快照';
COMMENT ON COLUMN erp_fin_account_transfer.from_bank_union_no IS '付款方联行号快照';
COMMENT ON COLUMN erp_fin_account_transfer.to_account_holder_name IS '收款方开户户名快照';
COMMENT ON COLUMN erp_fin_account_transfer.to_bank_account_no IS '收款方银行账号快照';
COMMENT ON COLUMN erp_fin_account_transfer.to_bank_name IS '收款方开户银行快照';
COMMENT ON COLUMN erp_fin_account_transfer.to_bank_branch_name IS '收款方开户支行快照';
COMMENT ON COLUMN erp_fin_account_transfer.to_bank_province IS '收款方开户省份快照';
COMMENT ON COLUMN erp_fin_account_transfer.to_bank_city IS '收款方开户城市/区县快照';
COMMENT ON COLUMN erp_fin_account_transfer.to_bank_union_no IS '收款方联行号快照';

CREATE INDEX IF NOT EXISTS idx_erp_fin_account_transfer_05
  ON erp_fin_account_transfer (bank_txn_no)
  WHERE deleted = 0 AND bank_txn_no IS NOT NULL;

-- ---------------------------------------------------------------------------
-- 3. 校验
-- ---------------------------------------------------------------------------
DO $$
DECLARE
  missing_col text;
BEGIN
  SELECT col INTO missing_col
  FROM unnest(ARRAY[
    'account_holder_name', 'bank_account_no', 'bank_name',
    'bank_branch_name', 'bank_province', 'bank_city', 'bank_union_no'
  ]) AS col
  WHERE NOT EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = current_schema()
      AND table_name = 'erp_account'
      AND column_name = col
  )
  LIMIT 1;
  IF missing_col IS NOT NULL THEN
    RAISE EXCEPTION 'V79 缺少 erp_account.%', missing_col;
  END IF;

  SELECT col INTO missing_col
  FROM unnest(ARRAY[
    'fee_amount', 'purpose', 'bank_txn_no', 'cross_bank',
    'from_account_holder_name', 'from_bank_account_no', 'from_bank_name',
    'from_bank_branch_name', 'from_bank_province', 'from_bank_city', 'from_bank_union_no',
    'to_account_holder_name', 'to_bank_account_no', 'to_bank_name',
    'to_bank_branch_name', 'to_bank_province', 'to_bank_city', 'to_bank_union_no'
  ]) AS col
  WHERE NOT EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = current_schema()
      AND table_name = 'erp_fin_account_transfer'
      AND column_name = col
  )
  LIMIT 1;
  IF missing_col IS NOT NULL THEN
    RAISE EXCEPTION 'V79 缺少 erp_fin_account_transfer.%', missing_col;
  END IF;
END $$;
