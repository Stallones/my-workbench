-- =============================================================================
-- V83: 合同字段重构与 party_type 可空修复
-- 说明：
--   1. 修复新增业主/补充合同时 party_type NOT NULL 约束导致系统异常的问题；
--   2. 新增手填字段：发包方、承包方、合同签订地点、税点（0~100%）；
--   3. 全部幂等：DROP NOT NULL / ADD COLUMN IF NOT EXISTS / CHECK 约束存在性判断。
-- =============================================================================

-- 1. 允许 party_type 为空（业主/补充合同不强制关联相对方）
ALTER TABLE erp_contract
  ALTER COLUMN party_type DROP NOT NULL;

-- 2. 新增发包方、承包方、合同签订地点、税点（百分比 0~100）
ALTER TABLE erp_contract
  ADD COLUMN IF NOT EXISTS employer_name varchar(128) NULL;
ALTER TABLE erp_contract
  ADD COLUMN IF NOT EXISTS contractor_name varchar(128) NULL;
ALTER TABLE erp_contract
  ADD COLUMN IF NOT EXISTS sign_location varchar(255) NULL;
ALTER TABLE erp_contract
  ADD COLUMN IF NOT EXISTS tax_percent numeric(10,4) NULL;

-- 3. 税点范围约束：NULL 或 0~100
DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1
    FROM pg_constraint
    WHERE conname = 'ck_erp_contract_tax_percent'
      AND conrelid = 'erp_contract'::regclass
  ) THEN
    ALTER TABLE erp_contract
      ADD CONSTRAINT ck_erp_contract_tax_percent
      CHECK (tax_percent IS NULL OR (tax_percent >= 0 AND tax_percent <= 100));
  END IF;
END $$;

-- 4. 字段注释
COMMENT ON COLUMN erp_contract.party_type IS '相对方类型（历史采购/租赁/分包使用，业主/补充合同可为空）';
COMMENT ON COLUMN erp_contract.employer_name IS '发包方（手填）';
COMMENT ON COLUMN erp_contract.contractor_name IS '承包方（手填）';
COMMENT ON COLUMN erp_contract.sign_location IS '合同签订地点';
COMMENT ON COLUMN erp_contract.tax_percent IS '税点（百分比 0~100）';
