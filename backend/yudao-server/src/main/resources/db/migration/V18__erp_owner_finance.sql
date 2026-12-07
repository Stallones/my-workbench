-- =============================================================================
-- V18: erp 甲方财务（P2）
-- 依据：docs/local-business-p2-plan.md §2.4 / §5.5
-- 约定：每表一个序列、id 不写 DEFAULT、BaseDO 五列、无 tenant_id/外键；
--       金额 numeric(24,6)；比率 numeric(9,6)；唯一索引均为 partial（deleted=0）。
-- 说明：
--   * 13 张表 + 13 个序列；erp_contract 增加 payment_days；
--   * 18 个字典类型（722-739）、65 条字典数据（3204-3268）；
--   * 本批 13 张表无种子数据，不做 setval；
--   * 由 Flyway 只执行一次；字典插入用 ON CONFLICT (id) DO NOTHING 判重。
-- =============================================================================

-- ----------------------------
-- erp_contract 补充列：账期天数
-- 说明：payment_terms 是文本，无法计算到期日；用 payment_days 作为兜底。
-- ----------------------------
ALTER TABLE erp_contract ADD COLUMN IF NOT EXISTS payment_days int4 NOT NULL DEFAULT 30;
COMMENT ON COLUMN erp_contract.payment_days IS '付款账期天数（应收到期日兜底 = 计量日 + payment_days）';

-- ----------------------------
-- erp_boq_item（BOQ 清单项）
-- status: 0 启用 / 20 停用；parent_id=0 表示根；仅叶子行可计量。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_boq_item_seq START 1;
CREATE TABLE IF NOT EXISTS erp_boq_item (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  project_id int8 NOT NULL,
  contract_id int8 NOT NULL,
  parent_id int8 NOT NULL DEFAULT 0,
  item_code varchar(64) NOT NULL,
  item_name varchar(255) NOT NULL,
  wbs_code varchar(64) NULL,
  unit varchar(32) NULL,
  quantity numeric(24,6) NOT NULL DEFAULT 0,
  unit_price numeric(24,6) NOT NULL DEFAULT 0,
  amount numeric(24,6) NOT NULL DEFAULT 0,
  measured_quantity numeric(24,6) NOT NULL DEFAULT 0,
  measured_amount numeric(24,6) NOT NULL DEFAULT 0,
  status int2 NOT NULL DEFAULT 0,
  sort int4 NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_boq_item ADD CONSTRAINT pk_erp_boq_item PRIMARY KEY (id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_boq_item_no ON erp_boq_item (no) WHERE deleted = 0;
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_boq_item_code ON erp_boq_item (contract_id, item_code) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_boq_item_01 ON erp_boq_item (project_id);
CREATE INDEX IF NOT EXISTS idx_erp_boq_item_02 ON erp_boq_item (contract_id);
CREATE INDEX IF NOT EXISTS idx_erp_boq_item_03 ON erp_boq_item (parent_id);
CREATE INDEX IF NOT EXISTS idx_erp_boq_item_04 ON erp_boq_item (status);
COMMENT ON TABLE erp_boq_item IS 'BOQ 清单项（甲方合同清单，parent_id 支持分部分项层级）';

-- ----------------------------
-- erp_fin_measurement（月度计量单头）
-- status: 0 草稿 / 10 已申报 / 20 已审定 / 40 已作废。
-- 扣款分列；net_amount = approved_amount - deduction_amount。
-- monthly_retention_rate 在提交时快照（小数）。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_fin_measurement_seq START 1;
CREATE TABLE IF NOT EXISTS erp_fin_measurement (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  project_id int8 NOT NULL,
  contract_id int8 NOT NULL,
  period_ym varchar(7) NOT NULL,
  measure_date date NOT NULL,
  declared_amount numeric(24,6) NOT NULL DEFAULT 0,
  approved_amount numeric(24,6) NOT NULL DEFAULT 0,
  deduct_advance_amount numeric(24,6) NOT NULL DEFAULT 0,
  deduct_material_amount numeric(24,6) NOT NULL DEFAULT 0,
  deduct_retention_amount numeric(24,6) NOT NULL DEFAULT 0,
  deduct_penalty_amount numeric(24,6) NOT NULL DEFAULT 0,
  deduct_other_amount numeric(24,6) NOT NULL DEFAULT 0,
  deduction_amount numeric(24,6) NOT NULL DEFAULT 0,
  net_amount numeric(24,6) NOT NULL DEFAULT 0,
  monthly_retention_rate numeric(9,6) NOT NULL DEFAULT 0,
  payment_plan_id int8 NULL,
  receivable_id int8 NULL,
  status int2 NOT NULL DEFAULT 0,
  submit_time timestamp NULL,
  approve_time timestamp NULL,
  approved_by int8 NULL,
  approve_remark varchar(500) NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_fin_measurement ADD CONSTRAINT pk_erp_fin_measurement PRIMARY KEY (id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_fin_measurement_no ON erp_fin_measurement (no) WHERE deleted = 0;
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_fin_measurement_period ON erp_fin_measurement
  (contract_id, period_ym) WHERE deleted = 0 AND status <> 40;
CREATE INDEX IF NOT EXISTS idx_erp_fin_measurement_01 ON erp_fin_measurement (project_id);
CREATE INDEX IF NOT EXISTS idx_erp_fin_measurement_02 ON erp_fin_measurement (contract_id);
CREATE INDEX IF NOT EXISTS idx_erp_fin_measurement_03 ON erp_fin_measurement (period_ym);
CREATE INDEX IF NOT EXISTS idx_erp_fin_measurement_04 ON erp_fin_measurement (status);
CREATE INDEX IF NOT EXISTS idx_erp_fin_measurement_05 ON erp_fin_measurement (project_id, period_ym);
COMMENT ON TABLE erp_fin_measurement IS '月度计量/报量单头（扣款分列，审定生成应收）';

-- ----------------------------
-- erp_fin_measurement_item（计量明细）
-- 单价为 BOQ 快照；申报/审定数量、金额分行保存。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_fin_measurement_item_seq START 1;
CREATE TABLE IF NOT EXISTS erp_fin_measurement_item (
  id int8 NOT NULL,
  measurement_id int8 NOT NULL,
  project_id int8 NOT NULL,
  boq_item_id int8 NOT NULL,
  item_code varchar(64) NOT NULL,
  item_name varchar(255) NOT NULL,
  wbs_code varchar(64) NULL,
  unit varchar(32) NULL,
  declared_quantity numeric(24,6) NOT NULL DEFAULT 0,
  approved_quantity numeric(24,6) NOT NULL DEFAULT 0,
  unit_price numeric(24,6) NOT NULL DEFAULT 0,
  declared_amount numeric(24,6) NOT NULL DEFAULT 0,
  approved_amount numeric(24,6) NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_fin_measurement_item ADD CONSTRAINT pk_erp_fin_measurement_item PRIMARY KEY (id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_fin_measurement_item ON erp_fin_measurement_item
  (measurement_id, boq_item_id) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_fin_measurement_item_01 ON erp_fin_measurement_item (measurement_id);
CREATE INDEX IF NOT EXISTS idx_erp_fin_measurement_item_02 ON erp_fin_measurement_item (boq_item_id);
CREATE INDEX IF NOT EXISTS idx_erp_fin_measurement_item_03 ON erp_fin_measurement_item (project_id);
COMMENT ON TABLE erp_fin_measurement_item IS '月度计量明细（BOQ 行、单价快照、申报/审定数量）';

-- ----------------------------
-- erp_fin_receivable（应收台账）
-- source_type: MEASUREMENT/SETTLEMENT/RETAINAGE/ADVANCE/OPENING/OTHER
-- status: 0 待收款 / 10 部分收款 / 20 已收清 / 40 已作废
-- due_date_source: PLAN/TERMS/MANUAL
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_fin_receivable_seq START 1;
CREATE TABLE IF NOT EXISTS erp_fin_receivable (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  project_id int8 NOT NULL,
  contract_id int8 NOT NULL,
  customer_id int8 NULL,
  source_type varchar(32) NOT NULL,
  source_id int8 NULL,
  source_no varchar(64) NULL,
  receivable_date date NOT NULL,
  due_date date NOT NULL,
  due_date_source varchar(16) NOT NULL DEFAULT 'TERMS',
  payment_plan_id int8 NULL,
  amount numeric(24,6) NOT NULL DEFAULT 0,
  received_amount numeric(24,6) NOT NULL DEFAULT 0,
  unreceived_amount numeric(24,6) NOT NULL DEFAULT 0,
  status int2 NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_fin_receivable ADD CONSTRAINT pk_erp_fin_receivable PRIMARY KEY (id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_fin_receivable_no ON erp_fin_receivable (no) WHERE deleted = 0;
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_fin_receivable_source ON erp_fin_receivable
  (source_type, source_id) WHERE deleted = 0 AND source_id IS NOT NULL AND status <> 40;
CREATE INDEX IF NOT EXISTS idx_erp_fin_receivable_01 ON erp_fin_receivable (project_id);
CREATE INDEX IF NOT EXISTS idx_erp_fin_receivable_02 ON erp_fin_receivable (contract_id);
CREATE INDEX IF NOT EXISTS idx_erp_fin_receivable_03 ON erp_fin_receivable (status);
CREATE INDEX IF NOT EXISTS idx_erp_fin_receivable_04 ON erp_fin_receivable (due_date);
CREATE INDEX IF NOT EXISTS idx_erp_fin_receivable_05 ON erp_fin_receivable (project_id, status, due_date);
CREATE INDEX IF NOT EXISTS idx_erp_fin_receivable_06 ON erp_fin_receivable (payment_plan_id);
CREATE INDEX IF NOT EXISTS idx_erp_fin_receivable_07 ON erp_fin_receivable (customer_id);
COMMENT ON TABLE erp_fin_receivable IS '应收台账（来源计量/结算/质保金/预付/期初/其他）';

-- ----------------------------
-- erp_fin_owner_receipt（甲方收款）
-- receipt_type: ADVANCE/PROGRESS/SETTLEMENT/RETENTION/OTHER
-- settlement_type: CASH/OWNER_DIRECT_PAY/ACCEPTANCE_BILL/MATERIAL_OFFSET/OTHER
-- status: 0 草稿 / 10 已过账 / 40 已作废
-- 现金必须 account_id；非现金 account_id 必须为空。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_fin_owner_receipt_seq START 1;
CREATE TABLE IF NOT EXISTS erp_fin_owner_receipt (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  project_id int8 NOT NULL,
  contract_id int8 NULL,
  customer_id int8 NULL,
  receipt_type varchar(32) NOT NULL,
  settlement_type varchar(32) NOT NULL DEFAULT 'CASH',
  account_id int8 NULL,
  receipt_date date NOT NULL,
  amount numeric(24,6) NOT NULL DEFAULT 0,
  allocated_amount numeric(24,6) NOT NULL DEFAULT 0,
  unallocated_amount numeric(24,6) NOT NULL DEFAULT 0,
  bank_txn_no varchar(64) NULL,
  status int2 NOT NULL DEFAULT 0,
  posted_time timestamp NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_fin_owner_receipt ADD CONSTRAINT pk_erp_fin_owner_receipt PRIMARY KEY (id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_fin_owner_receipt_no ON erp_fin_owner_receipt (no) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_fin_owner_receipt_01 ON erp_fin_owner_receipt (project_id);
CREATE INDEX IF NOT EXISTS idx_erp_fin_owner_receipt_02 ON erp_fin_owner_receipt (contract_id);
CREATE INDEX IF NOT EXISTS idx_erp_fin_owner_receipt_03 ON erp_fin_owner_receipt (account_id, receipt_date);
CREATE INDEX IF NOT EXISTS idx_erp_fin_owner_receipt_04 ON erp_fin_owner_receipt (status);
CREATE INDEX IF NOT EXISTS idx_erp_fin_owner_receipt_05 ON erp_fin_owner_receipt (receipt_type);
CREATE INDEX IF NOT EXISTS idx_erp_fin_owner_receipt_06 ON erp_fin_owner_receipt (customer_id);
COMMENT ON TABLE erp_fin_owner_receipt IS '甲方收款（现金/甲方直付/承兑/材料抵扣/其他）';

-- ----------------------------
-- erp_fin_receipt_allocation（收款核销明细）
-- status: 0 正常 / 40 已作废；同一收款+应收只有一条正常分配。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_fin_receipt_allocation_seq START 1;
CREATE TABLE IF NOT EXISTS erp_fin_receipt_allocation (
  id int8 NOT NULL,
  receipt_id int8 NOT NULL,
  receivable_id int8 NOT NULL,
  project_id int8 NOT NULL,
  amount numeric(24,6) NOT NULL DEFAULT 0,
  status int2 NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_fin_receipt_allocation ADD CONSTRAINT pk_erp_fin_receipt_allocation PRIMARY KEY (id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_fin_receipt_allocation ON erp_fin_receipt_allocation
  (receipt_id, receivable_id) WHERE deleted = 0 AND status <> 40;
CREATE INDEX IF NOT EXISTS idx_erp_fin_receipt_allocation_01 ON erp_fin_receipt_allocation (receipt_id);
CREATE INDEX IF NOT EXISTS idx_erp_fin_receipt_allocation_02 ON erp_fin_receipt_allocation (receivable_id);
CREATE INDEX IF NOT EXISTS idx_erp_fin_receipt_allocation_03 ON erp_fin_receipt_allocation (project_id);
COMMENT ON TABLE erp_fin_receipt_allocation IS '收款核销明细（收款→应收分配）';

-- ----------------------------
-- erp_fin_retention（按合同质保金台账）
-- retention_type: QUALITY/PERFORMANCE/WAGE_DEPOSIT/OTHER
-- status: 0 计提中 / 10 已结算 / 20 已释放完毕
-- balance_amount = retained_amount + adjusted_amount - released_amount
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_fin_retention_seq START 1;
CREATE TABLE IF NOT EXISTS erp_fin_retention (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  project_id int8 NOT NULL,
  contract_id int8 NOT NULL,
  retention_type varchar(32) NOT NULL DEFAULT 'QUALITY',
  final_settlement_amount numeric(24,6) NOT NULL DEFAULT 0,
  contract_retention_rate numeric(9,6) NOT NULL DEFAULT 0,
  target_amount numeric(24,6) NOT NULL DEFAULT 0,
  retained_amount numeric(24,6) NOT NULL DEFAULT 0,
  adjusted_amount numeric(24,6) NOT NULL DEFAULT 0,
  released_amount numeric(24,6) NOT NULL DEFAULT 0,
  balance_amount numeric(24,6) NOT NULL DEFAULT 0,
  status int2 NOT NULL DEFAULT 0,
  settled_date date NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_fin_retention ADD CONSTRAINT pk_erp_fin_retention PRIMARY KEY (id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_fin_retention_no ON erp_fin_retention (no) WHERE deleted = 0;
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_fin_retention_contract ON erp_fin_retention
  (contract_id, retention_type) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_fin_retention_01 ON erp_fin_retention (project_id);
CREATE INDEX IF NOT EXISTS idx_erp_fin_retention_02 ON erp_fin_retention (contract_id);
CREATE INDEX IF NOT EXISTS idx_erp_fin_retention_03 ON erp_fin_retention (status);
COMMENT ON TABLE erp_fin_retention IS '按合同质保金台账（累计已扣/调整/已释放/余额）';

-- ----------------------------
-- erp_fin_retention_release（质保金释放单）
-- release_type: PARTIAL/FULL；status: 0 草稿 / 10 已审批 / 40 已作废
-- 审批后生成 source_type=RETAINAGE 的应收，并回写台账。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_fin_retention_release_seq START 1;
CREATE TABLE IF NOT EXISTS erp_fin_retention_release (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  retention_id int8 NOT NULL,
  project_id int8 NOT NULL,
  contract_id int8 NOT NULL,
  release_date date NOT NULL,
  release_type varchar(32) NOT NULL DEFAULT 'PARTIAL',
  amount numeric(24,6) NOT NULL DEFAULT 0,
  receivable_id int8 NULL,
  status int2 NOT NULL DEFAULT 0,
  approve_time timestamp NULL,
  approved_by int8 NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_fin_retention_release ADD CONSTRAINT pk_erp_fin_retention_release PRIMARY KEY (id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_fin_retention_release_no ON erp_fin_retention_release (no) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_fin_retention_release_01 ON erp_fin_retention_release (retention_id);
CREATE INDEX IF NOT EXISTS idx_erp_fin_retention_release_02 ON erp_fin_retention_release (project_id);
CREATE INDEX IF NOT EXISTS idx_erp_fin_retention_release_03 ON erp_fin_retention_release (contract_id);
CREATE INDEX IF NOT EXISTS idx_erp_fin_retention_release_04 ON erp_fin_retention_release (status);
CREATE INDEX IF NOT EXISTS idx_erp_fin_retention_release_05 ON erp_fin_retention_release (release_date);
COMMENT ON TABLE erp_fin_retention_release IS '质保金释放单（审批生成 RETAINAGE 应收）';

-- ----------------------------
-- erp_fin_retention_rate（当月全局质保金比率）
-- period_ym 格式 yyyy-MM；rate 存小数（0.03 = 3%）；status: 0 启用 / 20 停用
-- 全部项目共用一个当月比率，可每月调整。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_fin_retention_rate_seq START 1;
CREATE TABLE IF NOT EXISTS erp_fin_retention_rate (
  id int8 NOT NULL,
  period_ym varchar(7) NOT NULL,
  rate numeric(9,6) NOT NULL DEFAULT 0,
  status int2 NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_fin_retention_rate ADD CONSTRAINT pk_erp_fin_retention_rate PRIMARY KEY (id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_fin_retention_rate_period ON erp_fin_retention_rate (period_ym) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_fin_retention_rate_01 ON erp_fin_retention_rate (status);
COMMENT ON TABLE erp_fin_retention_rate IS '当月全局质保金比率（period_ym, rate）';

-- ----------------------------
-- erp_fin_retention_adjustment（质保金调整）
-- adjustment_type: SETTLEMENT（竣工多退少补）/ MANUAL（手工）
-- amount 有符号：正数补扣，负数退还。
-- status: 0 草稿 / 10 已审批 / 40 已作废（仅草稿可作废）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_fin_retention_adjustment_seq START 1;
CREATE TABLE IF NOT EXISTS erp_fin_retention_adjustment (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  retention_id int8 NOT NULL,
  project_id int8 NOT NULL,
  contract_id int8 NOT NULL,
  adjustment_type varchar(32) NOT NULL,
  adjustment_date date NOT NULL,
  amount numeric(24,6) NOT NULL DEFAULT 0,
  reason varchar(500) NULL,
  status int2 NOT NULL DEFAULT 0,
  approve_time timestamp NULL,
  approved_by int8 NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_fin_retention_adjustment ADD CONSTRAINT pk_erp_fin_retention_adjustment PRIMARY KEY (id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_fin_retention_adjustment_no ON erp_fin_retention_adjustment (no) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_fin_retention_adjustment_01 ON erp_fin_retention_adjustment (retention_id);
CREATE INDEX IF NOT EXISTS idx_erp_fin_retention_adjustment_02 ON erp_fin_retention_adjustment (project_id);
CREATE INDEX IF NOT EXISTS idx_erp_fin_retention_adjustment_03 ON erp_fin_retention_adjustment (contract_id);
CREATE INDEX IF NOT EXISTS idx_erp_fin_retention_adjustment_04 ON erp_fin_retention_adjustment (status);
CREATE INDEX IF NOT EXISTS idx_erp_fin_retention_adjustment_05 ON erp_fin_retention_adjustment (adjustment_date);
COMMENT ON TABLE erp_fin_retention_adjustment IS '质保金调整（竣工多退少补/手工，金额有符号）';

-- ----------------------------
-- erp_fin_payment_plan（合同收付款计划）
-- plan_stage: ADVANCE/PROGRESS/SETTLEMENT/RETENTION/OTHER
-- status: 0 未执行 / 10 已生成应收 / 40 已作废
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_fin_payment_plan_seq START 1;
CREATE TABLE IF NOT EXISTS erp_fin_payment_plan (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  project_id int8 NOT NULL,
  contract_id int8 NOT NULL,
  plan_stage varchar(32) NOT NULL,
  plan_name varchar(128) NULL,
  due_date date NOT NULL,
  amount numeric(24,6) NOT NULL DEFAULT 0,
  percent numeric(9,6) NULL,
  payment_condition varchar(500) NULL,
  status int2 NOT NULL DEFAULT 0,
  receivable_id int8 NULL,
  sort int4 NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_fin_payment_plan ADD CONSTRAINT pk_erp_fin_payment_plan PRIMARY KEY (id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_fin_payment_plan_no ON erp_fin_payment_plan (no) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_fin_payment_plan_01 ON erp_fin_payment_plan (project_id);
CREATE INDEX IF NOT EXISTS idx_erp_fin_payment_plan_02 ON erp_fin_payment_plan (contract_id);
CREATE INDEX IF NOT EXISTS idx_erp_fin_payment_plan_03 ON erp_fin_payment_plan (due_date);
CREATE INDEX IF NOT EXISTS idx_erp_fin_payment_plan_04 ON erp_fin_payment_plan (status);
CREATE INDEX IF NOT EXISTS idx_erp_fin_payment_plan_05 ON erp_fin_payment_plan (contract_id, status);
COMMENT ON TABLE erp_fin_payment_plan IS '合同收付款计划（预付款/进度款/结算款/质保金节点）';

-- ----------------------------
-- erp_fin_reconciliation（甲方对账单头）
-- status: 0 草稿 / 10 已确认 / 40 已作废；确认后锁定。
-- our_amount/their_amount/difference_amount 为本期发生净额。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_fin_reconciliation_seq START 1;
CREATE TABLE IF NOT EXISTS erp_fin_reconciliation (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  project_id int8 NOT NULL,
  contract_id int8 NOT NULL,
  customer_id int8 NULL,
  period_start date NOT NULL,
  period_end date NOT NULL,
  opening_balance numeric(24,6) NOT NULL DEFAULT 0,
  our_amount numeric(24,6) NOT NULL DEFAULT 0,
  their_amount numeric(24,6) NOT NULL DEFAULT 0,
  difference_amount numeric(24,6) NOT NULL DEFAULT 0,
  closing_balance numeric(24,6) NOT NULL DEFAULT 0,
  status int2 NOT NULL DEFAULT 0,
  confirm_time timestamp NULL,
  confirmed_by int8 NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_fin_reconciliation ADD CONSTRAINT pk_erp_fin_reconciliation PRIMARY KEY (id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_fin_reconciliation_no ON erp_fin_reconciliation (no) WHERE deleted = 0;
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_fin_reconciliation_period ON erp_fin_reconciliation
  (contract_id, period_start, period_end) WHERE deleted = 0 AND status <> 40;
CREATE INDEX IF NOT EXISTS idx_erp_fin_reconciliation_01 ON erp_fin_reconciliation (project_id);
CREATE INDEX IF NOT EXISTS idx_erp_fin_reconciliation_02 ON erp_fin_reconciliation (contract_id);
CREATE INDEX IF NOT EXISTS idx_erp_fin_reconciliation_03 ON erp_fin_reconciliation (status);
CREATE INDEX IF NOT EXISTS idx_erp_fin_reconciliation_04 ON erp_fin_reconciliation (period_start, period_end);
CREATE INDEX IF NOT EXISTS idx_erp_fin_reconciliation_05 ON erp_fin_reconciliation (customer_id);
COMMENT ON TABLE erp_fin_reconciliation IS '甲方对账单头（期间、期初/期末、双方金额/差异）';

-- ----------------------------
-- erp_fin_reconciliation_item（对账明细）
-- biz_type: CONTRACT/MEASUREMENT/INVOICE/RECEIPT/ADJUSTMENT
-- direction: 1 增加应收 / -1 减少应收 / 0 仅备注（合同额）
-- difference_amount = our_amount - their_amount
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_fin_reconciliation_item_seq START 1;
CREATE TABLE IF NOT EXISTS erp_fin_reconciliation_item (
  id int8 NOT NULL,
  reconciliation_id int8 NOT NULL,
  biz_type varchar(32) NOT NULL,
  biz_id int8 NULL,
  biz_no varchar(64) NULL,
  biz_date date NULL,
  direction int2 NOT NULL DEFAULT 1,
  our_amount numeric(24,6) NOT NULL DEFAULT 0,
  their_amount numeric(24,6) NOT NULL DEFAULT 0,
  difference_amount numeric(24,6) NOT NULL DEFAULT 0,
  description varchar(255) NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_fin_reconciliation_item ADD CONSTRAINT pk_erp_fin_reconciliation_item PRIMARY KEY (id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_fin_reconciliation_item ON erp_fin_reconciliation_item
  (reconciliation_id, biz_type, biz_id) WHERE deleted = 0 AND biz_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_erp_fin_reconciliation_item_01 ON erp_fin_reconciliation_item (reconciliation_id);
CREATE INDEX IF NOT EXISTS idx_erp_fin_reconciliation_item_02 ON erp_fin_reconciliation_item (biz_type, biz_id);
COMMENT ON TABLE erp_fin_reconciliation_item IS '对账明细（本期发生、双方金额、差异）';

-- ---------------------------------------------------------------------------
-- 序列说明
-- 本批 13 张表无种子数据，不做 setval；MyBatis-Plus @KeySequence 从 1 开始取号。
-- 若后续迁移写入种子行，参照 V14 的方式按 MAX(id) 推进对应序列。
-- ---------------------------------------------------------------------------

-- ---------------------------------------------------------------------------
-- 5. 字典类型（722-739，18 个）
-- ---------------------------------------------------------------------------

INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time) VALUES (722, 'BOQ 清单项状态', 'erp_boq_item_status', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time) VALUES (723, '计量状态', 'erp_measurement_status', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time) VALUES (724, '应收来源类型', 'erp_receivable_source_type', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time) VALUES (725, '应收状态', 'erp_receivable_status', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time) VALUES (726, '甲方收款类型', 'erp_owner_receipt_type', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time) VALUES (727, '收款结算方式', 'erp_settlement_type', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time) VALUES (728, '甲方收款状态', 'erp_owner_receipt_status', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time) VALUES (729, '质保金类型', 'erp_retention_type', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time) VALUES (730, '质保金台账状态', 'erp_retention_status', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time) VALUES (731, '质保金释放类型', 'erp_retention_release_type', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time) VALUES (732, '质保金调整类型', 'erp_retention_adjustment_type', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time) VALUES (733, '质保金单据状态', 'erp_retention_doc_status', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time) VALUES (734, '付款计划阶段', 'erp_payment_plan_stage', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time) VALUES (735, '付款计划状态', 'erp_payment_plan_status', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time) VALUES (736, '应收到期日来源', 'erp_due_date_source', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time) VALUES (737, '对账状态', 'erp_reconciliation_status', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time) VALUES (738, '对账业务类型', 'erp_reconciliation_biz_type', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time) VALUES (739, '收款分配状态', 'erp_receipt_allocation_status', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL) ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 6. 字典数据（3204-3268，65 条）
-- ---------------------------------------------------------------------------

-- 722 erp_boq_item_status
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3204, 1, '启用', '0', 'erp_boq_item_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3205, 2, '停用', '20', 'erp_boq_item_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
-- 723 erp_measurement_status
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3206, 1, '草稿', '0', 'erp_measurement_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3207, 2, '已申报', '10', 'erp_measurement_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3208, 3, '已审定', '20', 'erp_measurement_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3209, 4, '已作废', '40', 'erp_measurement_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
-- 724 erp_receivable_source_type
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3210, 1, '计量', 'MEASUREMENT', 'erp_receivable_source_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3211, 2, '结算', 'SETTLEMENT', 'erp_receivable_source_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3212, 3, '质保金', 'RETAINAGE', 'erp_receivable_source_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3213, 4, '预付款', 'ADVANCE', 'erp_receivable_source_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3214, 5, '期初', 'OPENING', 'erp_receivable_source_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3215, 6, '其他', 'OTHER', 'erp_receivable_source_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
-- 725 erp_receivable_status
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3216, 1, '待收款', '0', 'erp_receivable_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3217, 2, '部分收款', '10', 'erp_receivable_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3218, 3, '已收清', '20', 'erp_receivable_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3219, 4, '已作废', '40', 'erp_receivable_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
-- 726 erp_owner_receipt_type
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3220, 1, '预收款', 'ADVANCE', 'erp_owner_receipt_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3221, 2, '进度款', 'PROGRESS', 'erp_owner_receipt_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3222, 3, '结算款', 'SETTLEMENT', 'erp_owner_receipt_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3223, 4, '质保金', 'RETENTION', 'erp_owner_receipt_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3224, 5, '其他', 'OTHER', 'erp_owner_receipt_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
-- 727 erp_settlement_type
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3225, 1, '现金', 'CASH', 'erp_settlement_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3226, 2, '甲方直付', 'OWNER_DIRECT_PAY', 'erp_settlement_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3227, 3, '承兑汇票', 'ACCEPTANCE_BILL', 'erp_settlement_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3228, 4, '材料抵扣', 'MATERIAL_OFFSET', 'erp_settlement_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3229, 5, '其他', 'OTHER', 'erp_settlement_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
-- 728 erp_owner_receipt_status
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3230, 1, '草稿', '0', 'erp_owner_receipt_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3231, 2, '已过账', '10', 'erp_owner_receipt_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3232, 3, '已作废', '40', 'erp_owner_receipt_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
-- 729 erp_retention_type
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3233, 1, '质量保证金', 'QUALITY', 'erp_retention_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3234, 2, '履约保证金', 'PERFORMANCE', 'erp_retention_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3235, 3, '农民工工资保证金', 'WAGE_DEPOSIT', 'erp_retention_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3236, 4, '其他', 'OTHER', 'erp_retention_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
-- 730 erp_retention_status
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3237, 1, '计提中', '0', 'erp_retention_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3238, 2, '已结算', '10', 'erp_retention_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3239, 3, '已释放完毕', '20', 'erp_retention_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
-- 731 erp_retention_release_type
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3240, 1, '部分释放', 'PARTIAL', 'erp_retention_release_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3241, 2, '全额释放', 'FULL', 'erp_retention_release_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
-- 732 erp_retention_adjustment_type
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3242, 1, '竣工结算调整', 'SETTLEMENT', 'erp_retention_adjustment_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3243, 2, '人工调整', 'MANUAL', 'erp_retention_adjustment_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
-- 733 erp_retention_doc_status
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3244, 1, '草稿', '0', 'erp_retention_doc_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3245, 2, '已审批', '10', 'erp_retention_doc_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3246, 3, '已作废', '40', 'erp_retention_doc_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
-- 734 erp_payment_plan_stage
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3247, 1, '预付款', 'ADVANCE', 'erp_payment_plan_stage', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3248, 2, '进度款', 'PROGRESS', 'erp_payment_plan_stage', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3249, 3, '结算款', 'SETTLEMENT', 'erp_payment_plan_stage', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3250, 4, '质保金', 'RETENTION', 'erp_payment_plan_stage', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3251, 5, '其他', 'OTHER', 'erp_payment_plan_stage', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
-- 735 erp_payment_plan_status
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3252, 1, '未执行', '0', 'erp_payment_plan_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3253, 2, '已生成应收', '10', 'erp_payment_plan_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3254, 3, '已作废', '40', 'erp_payment_plan_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
-- 736 erp_due_date_source
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3255, 1, '付款计划', 'PLAN', 'erp_due_date_source', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3256, 2, '合同账期', 'TERMS', 'erp_due_date_source', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3257, 3, '手工指定', 'MANUAL', 'erp_due_date_source', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
-- 737 erp_reconciliation_status
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3258, 1, '草稿', '0', 'erp_reconciliation_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3259, 2, '已确认', '10', 'erp_reconciliation_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3260, 3, '已作废', '40', 'erp_reconciliation_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
-- 738 erp_reconciliation_biz_type
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3261, 1, '合同', 'CONTRACT', 'erp_reconciliation_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3262, 2, '计量', 'MEASUREMENT', 'erp_reconciliation_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3263, 3, '应收（其他来源）', 'RECEIVABLE', 'erp_reconciliation_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3264, 4, '发票', 'INVOICE', 'erp_reconciliation_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3265, 5, '收款', 'RECEIPT', 'erp_reconciliation_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3266, 6, '调整', 'ADJUSTMENT', 'erp_reconciliation_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
-- 739 erp_receipt_allocation_status
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3267, 1, '正常', '0', 'erp_receipt_allocation_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3268, 2, '已作废', '40', 'erp_receipt_allocation_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 7. 推进字典序列
-- ---------------------------------------------------------------------------
SELECT setval('system_dict_type_seq', COALESCE((SELECT MAX(id) FROM system_dict_type), 352), true);
SELECT setval('system_dict_data_seq', COALESCE((SELECT MAX(id) FROM system_dict_data), 1634), true);
