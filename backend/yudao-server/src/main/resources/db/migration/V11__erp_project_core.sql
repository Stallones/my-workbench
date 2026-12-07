-- =============================================================================
-- V11: erp 项目/合同/成本底座
-- 依据：docs/local-business-p0-plan.md §2.3 / §6.1；docs/decision-log.md D-112。
-- 约定同 V1：每表一个序列、id 不写 DEFAULT、BaseDO 五列、无 tenant_id/外键。
-- =============================================================================

-- ----------------------------
-- erp_project（项目）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_project_seq START 1;
CREATE TABLE erp_project (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  name varchar(128) NOT NULL,
  customer_id int8 NULL,
  status int2 NOT NULL DEFAULT 0,
  manager_user_id int8 NULL,
  location varchar(255) NULL,
  start_date date NULL,
  end_date date NULL,
  contract_amount numeric(24,6) NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_project ADD CONSTRAINT pk_erp_project PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_erp_project_no ON erp_project (no) WHERE deleted = 0;
CREATE INDEX idx_erp_project_01 ON erp_project (customer_id);
CREATE INDEX idx_erp_project_02 ON erp_project (status);
CREATE INDEX idx_erp_project_03 ON erp_project (manager_user_id);
COMMENT ON TABLE erp_project IS '项目';

-- ----------------------------
-- erp_contract（合同：业主/补充/采购/分包）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_contract_seq START 1;
CREATE TABLE erp_contract (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  project_id int8 NOT NULL,
  parent_contract_id int8 NULL,
  contract_type varchar(32) NOT NULL,
  party_type varchar(32) NOT NULL,
  party_id int8 NULL,
  name varchar(128) NOT NULL,
  contract_amount numeric(24,6) NOT NULL DEFAULT 0,
  pricing_method varchar(32) NOT NULL DEFAULT 'BOQ',
  retention_rate numeric(9,6) NOT NULL DEFAULT 0,
  advance_rate numeric(9,6) NULL,
  invoice_required bool NOT NULL DEFAULT false,
  start_date date NULL,
  end_date date NULL,
  sign_date date NULL,
  status int2 NOT NULL DEFAULT 0,
  payment_terms varchar(500) NULL,
  file_url varchar(500) NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_contract ADD CONSTRAINT pk_erp_contract PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_erp_contract_no ON erp_contract (no) WHERE deleted = 0;
CREATE INDEX idx_erp_contract_01 ON erp_contract (project_id);
CREATE INDEX idx_erp_contract_02 ON erp_contract (parent_contract_id);
CREATE INDEX idx_erp_contract_03 ON erp_contract (contract_type);
CREATE INDEX idx_erp_contract_04 ON erp_contract (party_type, party_id);
CREATE INDEX idx_erp_contract_05 ON erp_contract (status);
COMMENT ON TABLE erp_contract IS '合同（业主/补充/采购/分包）';

-- ----------------------------
-- erp_project_member（项目成员）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_project_member_seq START 1;
CREATE TABLE erp_project_member (
  id int8 NOT NULL,
  project_id int8 NOT NULL,
  user_id int8 NOT NULL,
  role_type varchar(32) NOT NULL,
  start_date date NULL,
  end_date date NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_project_member ADD CONSTRAINT pk_erp_project_member PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_erp_project_member ON erp_project_member (project_id, user_id) WHERE deleted = 0;
CREATE INDEX idx_erp_project_member_01 ON erp_project_member (user_id);
COMMENT ON TABLE erp_project_member IS '项目成员';

-- ----------------------------
-- erp_project_warehouse（项目现场仓映射）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_project_warehouse_seq START 1;
CREATE TABLE erp_project_warehouse (
  id int8 NOT NULL,
  project_id int8 NOT NULL,
  warehouse_id int8 NOT NULL,
  is_default bool NOT NULL DEFAULT false,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_project_warehouse ADD CONSTRAINT pk_erp_project_warehouse PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_erp_project_warehouse ON erp_project_warehouse (project_id, warehouse_id) WHERE deleted = 0;
CREATE UNIQUE INDEX uk_erp_project_warehouse_default ON erp_project_warehouse (project_id) WHERE is_default = true AND deleted = 0;
CREATE INDEX idx_erp_project_warehouse_01 ON erp_project_warehouse (warehouse_id);
COMMENT ON TABLE erp_project_warehouse IS '项目现场仓映射';

-- ----------------------------
-- erp_project_doc（项目 ↔ ERP 单据）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_project_doc_seq START 1;
CREATE TABLE erp_project_doc (
  id int8 NOT NULL,
  project_id int8 NOT NULL,
  biz_type varchar(32) NOT NULL,
  biz_id int8 NOT NULL,
  biz_no varchar(64) NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_project_doc ADD CONSTRAINT pk_erp_project_doc PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_erp_project_doc ON erp_project_doc (biz_type, biz_id) WHERE deleted = 0;
CREATE INDEX idx_erp_project_doc_01 ON erp_project_doc (project_id, biz_type);
COMMENT ON TABLE erp_project_doc IS '项目与 ERP 单据关联';

-- ----------------------------
-- erp_document_event（单据事件，追加式）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_document_event_seq START 1;
CREATE TABLE erp_document_event (
  id int8 NOT NULL,
  biz_type varchar(32) NOT NULL,
  biz_id int8 NOT NULL,
  action varchar(32) NOT NULL,
  from_status int2 NULL,
  to_status int2 NULL,
  operator_user_id int8 NULL,
  event_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  comment varchar(500) NULL,
  snapshot text NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_document_event ADD CONSTRAINT pk_erp_document_event PRIMARY KEY (id);
CREATE INDEX idx_erp_document_event_01 ON erp_document_event (biz_type, biz_id, event_time);
COMMENT ON TABLE erp_document_event IS '单据状态/操作事件';

-- ----------------------------
-- erp_fin_cost_code（成本科目）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_fin_cost_code_seq START 1;
CREATE TABLE erp_fin_cost_code (
  id int8 NOT NULL,
  parent_id int8 NOT NULL DEFAULT 0,
  code varchar(64) NOT NULL,
  name varchar(128) NOT NULL,
  cost_type varchar(32) NOT NULL,
  status int2 NOT NULL DEFAULT 0,
  sort int4 NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_fin_cost_code ADD CONSTRAINT pk_erp_fin_cost_code PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_erp_fin_cost_code_code ON erp_fin_cost_code (code) WHERE deleted = 0;
CREATE INDEX idx_erp_fin_cost_code_01 ON erp_fin_cost_code (parent_id);
CREATE INDEX idx_erp_fin_cost_code_02 ON erp_fin_cost_code (cost_type);
COMMENT ON TABLE erp_fin_cost_code IS '成本科目';

-- ----------------------------
-- erp_project_cost（项目成本台账，追加式）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_project_cost_seq START 1;
CREATE TABLE erp_project_cost (
  id int8 NOT NULL,
  project_id int8 NOT NULL,
  cost_type varchar(32) NOT NULL,
  cost_code_id int8 NOT NULL DEFAULT 0,
  source_type varchar(32) NOT NULL,
  source_id int8 NOT NULL,
  source_item_id int8 NOT NULL DEFAULT 0,
  amount numeric(24,6) NOT NULL,
  business_date date NOT NULL,
  direction int2 NOT NULL DEFAULT 1,
  reversal_of int8 NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_project_cost ADD CONSTRAINT pk_erp_project_cost PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_erp_project_cost_source ON erp_project_cost
  (source_type, source_id, source_item_id, cost_code_id) WHERE direction = 1 AND deleted = 0;
CREATE INDEX idx_erp_project_cost_01 ON erp_project_cost (project_id, business_date);
CREATE INDEX idx_erp_project_cost_02 ON erp_project_cost (cost_type);
CREATE INDEX idx_erp_project_cost_03 ON erp_project_cost (cost_code_id);
COMMENT ON TABLE erp_project_cost IS '项目成本台账（追加式）';
