-- =============================================================================
-- V13: erp 费用与支付（报销/付款/账户期初）
-- =============================================================================

-- ----------------------------
-- erp_fin_reimburse（报销单头）
-- pay_with_salary=true 时，工人车船杂费可并入工资发放。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_fin_reimburse_seq START 1;
CREATE TABLE erp_fin_reimburse (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  project_id int8 NULL,
  applicant_type varchar(32) NOT NULL,
  applicant_id int8 NOT NULL,
  reimburse_date date NOT NULL,
  total_amount numeric(24,6) NOT NULL DEFAULT 0,
  approved_amount numeric(24,6) NOT NULL DEFAULT 0,
  loan_offset_amount numeric(24,6) NOT NULL DEFAULT 0,
  paid_amount numeric(24,6) NOT NULL DEFAULT 0,
  pay_with_salary bool NOT NULL DEFAULT false,
  payroll_id int8 NULL,
  payment_id int8 NULL,
  status int2 NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_fin_reimburse ADD CONSTRAINT pk_erp_fin_reimburse PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_erp_fin_reimburse_no ON erp_fin_reimburse (no) WHERE deleted = 0;
CREATE INDEX idx_erp_fin_reimburse_01 ON erp_fin_reimburse (project_id);
CREATE INDEX idx_erp_fin_reimburse_02 ON erp_fin_reimburse (applicant_type, applicant_id);
CREATE INDEX idx_erp_fin_reimburse_03 ON erp_fin_reimburse (status);
CREATE INDEX idx_erp_fin_reimburse_04 ON erp_fin_reimburse (reimburse_date);
COMMENT ON TABLE erp_fin_reimburse IS '报销单';

-- ----------------------------
-- erp_fin_reimburse_item（报销明细）
-- expense_category=WORKER_TRAVEL 时带 worker_id/team_id（工人往返/调遣车船费）。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_fin_reimburse_item_seq START 1;
CREATE TABLE erp_fin_reimburse_item (
  id int8 NOT NULL,
  reimburse_id int8 NOT NULL,
  project_id int8 NULL,
  cost_code_id int8 NULL,
  expense_category varchar(32) NOT NULL,
  amount numeric(24,6) NOT NULL,
  tax_amount numeric(24,6) NOT NULL DEFAULT 0,
  invoice_no varchar(64) NULL,
  worker_id int8 NULL,
  team_id int8 NULL,
  description varchar(255) NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_fin_reimburse_item ADD CONSTRAINT pk_erp_fin_reimburse_item PRIMARY KEY (id);
CREATE INDEX idx_erp_fin_reimburse_item_01 ON erp_fin_reimburse_item (reimburse_id);
CREATE INDEX idx_erp_fin_reimburse_item_02 ON erp_fin_reimburse_item (project_id, expense_category);
CREATE INDEX idx_erp_fin_reimburse_item_03 ON erp_fin_reimburse_item (worker_id);
COMMENT ON TABLE erp_fin_reimburse_item IS '报销明细';

-- ----------------------------
-- erp_fin_attachment（单据附件）
-- file_id 指向 infra_file；file_url 为访问地址。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_fin_attachment_seq START 1;
CREATE TABLE erp_fin_attachment (
  id int8 NOT NULL,
  biz_type varchar(32) NOT NULL,
  biz_id int8 NOT NULL,
  file_id int8 NULL,
  file_url varchar(500) NOT NULL,
  file_name varchar(255) NULL,
  file_size int8 NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_fin_attachment ADD CONSTRAINT pk_erp_fin_attachment PRIMARY KEY (id);
CREATE INDEX idx_erp_fin_attachment_01 ON erp_fin_attachment (biz_type, biz_id);
COMMENT ON TABLE erp_fin_attachment IS '单据附件';

-- ----------------------------
-- erp_fin_payment（付款单头）
-- payment_type: SALARY/REIMBURSE/LOAN/SUBCONTRACT/PREPAY/TAX/OTHER
-- status: 0 草稿/10 已审批/20 已过账/30 失败/40 作废
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_fin_payment_seq START 1;
CREATE TABLE erp_fin_payment (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  payment_type varchar(32) NOT NULL,
  payee_type varchar(32) NOT NULL,
  payee_id int8 NULL,
  account_id int8 NOT NULL,
  payment_method varchar(16) NOT NULL DEFAULT 'BANK',
  payment_date date NOT NULL,
  total_amount numeric(24,6) NOT NULL DEFAULT 0,
  status int2 NOT NULL DEFAULT 0,
  project_id int8 NULL,
  batch_no varchar(64) NULL,
  posted_time timestamp NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_fin_payment ADD CONSTRAINT pk_erp_fin_payment PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_erp_fin_payment_no ON erp_fin_payment (no) WHERE deleted = 0;
CREATE INDEX idx_erp_fin_payment_01 ON erp_fin_payment (payment_type);
CREATE INDEX idx_erp_fin_payment_02 ON erp_fin_payment (payee_type, payee_id);
CREATE INDEX idx_erp_fin_payment_03 ON erp_fin_payment (account_id, payment_date);
CREATE INDEX idx_erp_fin_payment_04 ON erp_fin_payment (status);
COMMENT ON TABLE erp_fin_payment IS '付款单';

-- ----------------------------
-- erp_fin_payment_item（付款明细）
-- biz_type: PAYROLL/REIMBURSE/LOAN/SUBCONTRACT_SETTLEMENT/PREPAY/OTHER
-- paid_amount 是本次付款前的已付；amount 是本次付款。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_fin_payment_item_seq START 1;
CREATE TABLE erp_fin_payment_item (
  id int8 NOT NULL,
  payment_id int8 NOT NULL,
  biz_type varchar(32) NOT NULL,
  biz_id int8 NOT NULL,
  payable_amount numeric(24,6) NOT NULL DEFAULT 0,
  paid_amount numeric(24,6) NOT NULL DEFAULT 0,
  amount numeric(24,6) NOT NULL DEFAULT 0,
  status int2 NOT NULL DEFAULT 0,
  bank_txn_no varchar(64) NULL,
  fail_reason varchar(255) NULL,
  refund_of int8 NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_fin_payment_item ADD CONSTRAINT pk_erp_fin_payment_item PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_erp_fin_payment_item ON erp_fin_payment_item (payment_id, biz_type, biz_id) WHERE deleted = 0;
CREATE INDEX idx_erp_fin_payment_item_01 ON erp_fin_payment_item (biz_type, biz_id);
COMMENT ON TABLE erp_fin_payment_item IS '付款明细';

-- ----------------------------
-- erp_fin_account_opening（账户期初）
-- 资金台账只读汇总：期初 + ERP 已审核收付 + erp 已过账收付。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_fin_account_opening_seq START 1;
CREATE TABLE erp_fin_account_opening (
  id int8 NOT NULL,
  account_id int8 NOT NULL,
  opening_date date NOT NULL,
  opening_balance numeric(24,6) NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_fin_account_opening ADD CONSTRAINT pk_erp_fin_account_opening PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_erp_fin_account_opening ON erp_fin_account_opening (account_id) WHERE deleted = 0;
COMMENT ON TABLE erp_fin_account_opening IS 'ERP 账户期初余额';
