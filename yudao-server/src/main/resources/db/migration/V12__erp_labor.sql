-- =============================================================================
-- V12: erp 劳务（工种/工人/班组/工价/记工/工资）与借支
-- =============================================================================

-- ----------------------------
-- erp_work_type（工种）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_work_type_seq START 1;
CREATE TABLE erp_work_type (
  id int8 NOT NULL,
  code varchar(64) NOT NULL,
  name varchar(64) NOT NULL,
  status int2 NOT NULL DEFAULT 0,
  sort int4 NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_work_type ADD CONSTRAINT pk_erp_work_type PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_erp_work_type_code ON erp_work_type (code) WHERE deleted = 0;
CREATE INDEX idx_erp_work_type_01 ON erp_work_type (status);
COMMENT ON TABLE erp_work_type IS '工种';

-- ----------------------------
-- erp_worker（工人）
-- id_card/bank_account 由 EncryptTypeHandler 加密；id_card_hash 用于唯一/检索。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_worker_seq START 1;
CREATE TABLE erp_worker (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  name varchar(64) NOT NULL,
  id_card varchar(255) NULL,
  id_card_hash varchar(64) NULL,
  mobile varchar(32) NULL,
  work_type_id int8 NULL,
  default_team_id int8 NULL,
  bank_name varchar(128) NULL,
  bank_account varchar(255) NULL,
  bank_account_name varchar(64) NULL,
  tax_type varchar(16) NOT NULL DEFAULT 'NONE',
  entry_date date NULL,
  leave_date date NULL,
  status int2 NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_worker ADD CONSTRAINT pk_erp_worker PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_erp_worker_no ON erp_worker (no) WHERE deleted = 0;
CREATE UNIQUE INDEX uk_erp_worker_id_card ON erp_worker (id_card_hash) WHERE deleted = 0 AND id_card_hash IS NOT NULL;
CREATE INDEX idx_erp_worker_01 ON erp_worker (work_type_id);
CREATE INDEX idx_erp_worker_02 ON erp_worker (default_team_id);
CREATE INDEX idx_erp_worker_03 ON erp_worker (status);
CREATE INDEX idx_erp_worker_04 ON erp_worker (name);
COMMENT ON TABLE erp_worker IS '工人档案';

-- ----------------------------
-- erp_team（班组）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_team_seq START 1;
CREATE TABLE erp_team (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  name varchar(64) NOT NULL,
  project_id int8 NULL,
  work_type_id int8 NULL,
  leader_worker_id int8 NULL,
  status int2 NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_team ADD CONSTRAINT pk_erp_team PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_erp_team_no ON erp_team (no) WHERE deleted = 0;
CREATE INDEX idx_erp_team_01 ON erp_team (project_id);
CREATE INDEX idx_erp_team_02 ON erp_team (work_type_id);
CREATE INDEX idx_erp_team_03 ON erp_team (leader_worker_id);
COMMENT ON TABLE erp_team IS '班组';

-- ----------------------------
-- erp_team_member（班组成员）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_team_member_seq START 1;
CREATE TABLE erp_team_member (
  id int8 NOT NULL,
  team_id int8 NOT NULL,
  worker_id int8 NOT NULL,
  join_date date NULL,
  leave_date date NULL,
  is_leader bool NOT NULL DEFAULT false,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_team_member ADD CONSTRAINT pk_erp_team_member PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_erp_team_member ON erp_team_member (team_id, worker_id) WHERE deleted = 0;
CREATE INDEX idx_erp_team_member_01 ON erp_team_member (worker_id);
COMMENT ON TABLE erp_team_member IS '班组成员';

-- ----------------------------
-- erp_work_rate（工价版本）
-- unit_price 元/小时；overtime_multiplier 默认 1.000，可配 1.5/2.0。
-- scope_type: WORKER/TEAM/WORK_TYPE/PROJECT；work_type_id=0 表示不限工种。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_work_rate_seq START 1;
CREATE TABLE erp_work_rate (
  id int8 NOT NULL,
  scope_type varchar(32) NOT NULL,
  scope_id int8 NOT NULL,
  work_type_id int8 NOT NULL DEFAULT 0,
  unit_price numeric(24,6) NOT NULL,
  overtime_multiplier numeric(9,6) NOT NULL DEFAULT 1.000,
  effective_from date NOT NULL,
  effective_to date NULL,
  version int4 NOT NULL DEFAULT 1,
  status int2 NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_work_rate ADD CONSTRAINT pk_erp_work_rate PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_erp_work_rate ON erp_work_rate
  (scope_type, scope_id, work_type_id, effective_from) WHERE deleted = 0;
CREATE INDEX idx_erp_work_rate_01 ON erp_work_rate (scope_type, scope_id, effective_from);
CREATE INDEX idx_erp_work_rate_02 ON erp_work_rate (work_type_id);
COMMENT ON TABLE erp_work_rate IS '工价版本（生效日期 + 加班倍率）';

-- ----------------------------
-- erp_work_log（记工单头）
-- 同一项目 × 班组 × 日期唯一。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_work_log_seq START 1;
CREATE TABLE erp_work_log (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  project_id int8 NOT NULL,
  team_id int8 NOT NULL,
  work_date date NOT NULL,
  weather varchar(32) NULL,
  recorder_user_id int8 NULL,
  status int2 NOT NULL DEFAULT 0,
  total_amount numeric(24,6) NOT NULL DEFAULT 0,
  confirm_user_id int8 NULL,
  confirm_time timestamp NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_work_log ADD CONSTRAINT pk_erp_work_log PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_erp_work_log ON erp_work_log (project_id, team_id, work_date) WHERE deleted = 0;
CREATE UNIQUE INDEX uk_erp_work_log_no ON erp_work_log (no) WHERE deleted = 0;
CREATE INDEX idx_erp_work_log_01 ON erp_work_log (project_id, work_date);
CREATE INDEX idx_erp_work_log_02 ON erp_work_log (status);
COMMENT ON TABLE erp_work_log IS '记工单';

-- ----------------------------
-- erp_work_log_item（记工明细）
-- 金额 = normal_hours * unit_price + overtime_hours * unit_price * overtime_multiplier
-- payroll_id 在生成工资单时回填，防止同一工时重复进工资。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_work_log_item_seq START 1;
CREATE TABLE erp_work_log_item (
  id int8 NOT NULL,
  log_id int8 NOT NULL,
  worker_id int8 NOT NULL,
  team_id int8 NOT NULL,
  work_type_id int8 NULL,
  work_date date NOT NULL,
  attendance_type varchar(16) NOT NULL DEFAULT 'FULL',
  normal_hours numeric(9,2) NOT NULL DEFAULT 9.00,
  overtime_hours numeric(9,2) NOT NULL DEFAULT 0.00,
  rate_id int8 NULL,
  unit_price numeric(24,6) NOT NULL DEFAULT 0,
  overtime_multiplier numeric(9,6) NOT NULL DEFAULT 1.000,
  amount numeric(24,6) NOT NULL DEFAULT 0,
  payroll_id int8 NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_work_log_item ADD CONSTRAINT pk_erp_work_log_item PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_erp_work_log_item ON erp_work_log_item (log_id, worker_id) WHERE deleted = 0;
CREATE INDEX idx_erp_work_log_item_01 ON erp_work_log_item (worker_id, work_date);
CREATE INDEX idx_erp_work_log_item_02 ON erp_work_log_item (team_id);
CREATE INDEX idx_erp_work_log_item_03 ON erp_work_log_item (payroll_id);
COMMENT ON TABLE erp_work_log_item IS '记工明细';

-- ----------------------------
-- erp_fin_loan（借支/借款）
-- borrower_type: WORKER/TEAM/EMPLOYEE/OTHER；借支是资产，余额不为负。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_fin_loan_seq START 1;
CREATE TABLE erp_fin_loan (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  borrower_type varchar(32) NOT NULL,
  borrower_id int8 NULL,
  project_id int8 NULL,
  loan_date date NOT NULL,
  amount numeric(24,6) NOT NULL,
  offset_amount numeric(24,6) NOT NULL DEFAULT 0,
  balance_amount numeric(24,6) NOT NULL DEFAULT 0,
  status int2 NOT NULL DEFAULT 0,
  payment_id int8 NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_fin_loan ADD CONSTRAINT pk_erp_fin_loan PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_erp_fin_loan_no ON erp_fin_loan (no) WHERE deleted = 0;
CREATE INDEX idx_erp_fin_loan_01 ON erp_fin_loan (borrower_type, borrower_id);
CREATE INDEX idx_erp_fin_loan_02 ON erp_fin_loan (project_id);
CREATE INDEX idx_erp_fin_loan_03 ON erp_fin_loan (status);
COMMENT ON TABLE erp_fin_loan IS '借支/借款';

-- ----------------------------
-- erp_fin_loan_offset（借支冲销）
-- biz_type: PAYROLL/REIMBURSE/CASH_REPAY/OTHER；同一业务单据对同一借款只冲一次。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_fin_loan_offset_seq START 1;
CREATE TABLE erp_fin_loan_offset (
  id int8 NOT NULL,
  loan_id int8 NOT NULL,
  biz_type varchar(32) NOT NULL,
  biz_id int8 NOT NULL,
  amount numeric(24,6) NOT NULL,
  offset_date date NOT NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_fin_loan_offset ADD CONSTRAINT pk_erp_fin_loan_offset PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_erp_fin_loan_offset ON erp_fin_loan_offset (loan_id, biz_type, biz_id) WHERE deleted = 0;
CREATE INDEX idx_erp_fin_loan_offset_01 ON erp_fin_loan_offset (biz_type, biz_id);
COMMENT ON TABLE erp_fin_loan_offset IS '借支冲销明细';

-- ----------------------------
-- erp_payroll（工资单头）
-- tax_enabled 默认 false（个税默认不扣）；period_ym 形如 2026-11。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_payroll_seq START 1;
CREATE TABLE erp_payroll (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  period_ym varchar(7) NOT NULL,
  scope_type varchar(16) NOT NULL DEFAULT 'ALL',
  scope_id int8 NULL,
  status int2 NOT NULL DEFAULT 0,
  tax_enabled bool NOT NULL DEFAULT false,
  total_normal_hours numeric(24,2) NOT NULL DEFAULT 0,
  total_overtime_hours numeric(24,2) NOT NULL DEFAULT 0,
  total_gross_amount numeric(24,6) NOT NULL DEFAULT 0,
  total_tax_amount numeric(24,6) NOT NULL DEFAULT 0,
  total_loan_offset_amount numeric(24,6) NOT NULL DEFAULT 0,
  total_deduction_amount numeric(24,6) NOT NULL DEFAULT 0,
  total_net_amount numeric(24,6) NOT NULL DEFAULT 0,
  paid_amount numeric(24,6) NOT NULL DEFAULT 0,
  confirm_user_id int8 NULL,
  confirm_time timestamp NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_payroll ADD CONSTRAINT pk_erp_payroll PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_erp_payroll_no ON erp_payroll (no) WHERE deleted = 0;
CREATE INDEX idx_erp_payroll_01 ON erp_payroll (period_ym, status);
CREATE INDEX idx_erp_payroll_02 ON erp_payroll (scope_type, scope_id);
COMMENT ON TABLE erp_payroll IS '月工资单';

-- ----------------------------
-- erp_payroll_item（工资明细，按工人 × 项目）
-- work_amount=记工应发；reimburse_amount=随工资发放的工人车船报销；
-- gross_amount=work_amount+reimburse_amount；net=gross-tax-loan_offset-deduction。
-- bank_name/bank_account 是发放时快照；tax_type 快照工人个税口径。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_payroll_item_seq START 1;
CREATE TABLE erp_payroll_item (
  id int8 NOT NULL,
  payroll_id int8 NOT NULL,
  worker_id int8 NOT NULL,
  team_id int8 NULL,
  project_id int8 NOT NULL,
  work_type_id int8 NULL,
  normal_hours numeric(9,2) NOT NULL DEFAULT 0,
  overtime_hours numeric(9,2) NOT NULL DEFAULT 0,
  work_amount numeric(24,6) NOT NULL DEFAULT 0,
  reimburse_amount numeric(24,6) NOT NULL DEFAULT 0,
  gross_amount numeric(24,6) NOT NULL DEFAULT 0,
  loan_offset_amount numeric(24,6) NOT NULL DEFAULT 0,
  deduction_amount numeric(24,6) NOT NULL DEFAULT 0,
  tax_type varchar(16) NOT NULL DEFAULT 'NONE',
  taxable_amount numeric(24,6) NOT NULL DEFAULT 0,
  tax_amount numeric(24,6) NOT NULL DEFAULT 0,
  net_amount numeric(24,6) NOT NULL DEFAULT 0,
  bank_name varchar(128) NULL,
  bank_account varchar(255) NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_payroll_item ADD CONSTRAINT pk_erp_payroll_item PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_erp_payroll_item ON erp_payroll_item (payroll_id, worker_id, project_id) WHERE deleted = 0;
CREATE INDEX idx_erp_payroll_item_01 ON erp_payroll_item (worker_id);
CREATE INDEX idx_erp_payroll_item_02 ON erp_payroll_item (project_id);
COMMENT ON TABLE erp_payroll_item IS '工资明细';
