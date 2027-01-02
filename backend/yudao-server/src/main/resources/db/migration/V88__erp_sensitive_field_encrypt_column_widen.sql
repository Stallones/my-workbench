-- =============================================================================
-- V88: 敏感字段统一加密存储扩列（DB-2 / DB-4）
--
-- 说明：
-- 1. erp_worker.id_card / erp_worker.bank_account / erp_payroll_item.bank_account
--    已在 V12 为 varchar(255)，此处补齐其余敏感字段扩列至 varchar(255) 以容纳
--    ENC:v1:<AES-Base64> 密文。
-- 2. 移除已加密列 erp_account.bank_account_no 上的明文检索索引。
-- 3. 存量数据由应用启动期幂等回填器 ErpSensitiveDataEncryptBackfillRunner 完成加密。
-- =============================================================================

SET lock_timeout = '5s';

ALTER TABLE erp_worker
  ALTER COLUMN mobile TYPE varchar(255);

ALTER TABLE erp_account
  ALTER COLUMN bank_account_no TYPE varchar(255);

ALTER TABLE erp_fin_account_transfer
  ALTER COLUMN from_bank_account_no TYPE varchar(255),
  ALTER COLUMN to_bank_account_no TYPE varchar(255);

ALTER TABLE erp_supplier
  ALTER COLUMN mobile TYPE varchar(255),
  ALTER COLUMN telephone TYPE varchar(255),
  ALTER COLUMN bank_account TYPE varchar(255);

DROP INDEX IF EXISTS idx_erp_account_bank_no;
