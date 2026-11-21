-- =============================================================================
-- V37: 阶段三 工程管理与月度计量增强
-- 依据：docs/erp-stage3-engineering-measurement-design.md §2。
-- 1. 新建定额库、变更签证单、返工单（主+明细）五张表及序列；
-- 2. erp_fin_measurement 增加四类申报/审定汇总列并回填历史数据、加恒等 CHECK；
-- 3. erp_fin_measurement_item 支持清单外定额、负变更、来源单据全局防重；
-- 4. 新增字典 755–760 / 数据 3450–3467。
-- PostgreSQL 规范：无物理外键、无 tenant_id、金额 numeric(24,6)、partial unique index。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 0. 前置校验
-- ---------------------------------------------------------------------------
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.tables
                 WHERE table_schema = current_schema() AND table_name = 'erp_fin_measurement') THEN
    RAISE EXCEPTION 'V37 缺少 erp_fin_measurement，已停止迁移';
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 1. 企业/清单外定额库 erp_eng_quota
-- ---------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS erp_eng_quota_seq START 1;
CREATE TABLE IF NOT EXISTS erp_eng_quota (
  id int8 NOT NULL,
  code varchar(64) NOT NULL,
  name varchar(256) NOT NULL,
  category varchar(128) NOT NULL DEFAULT '',
  spec varchar(256) NOT NULL DEFAULT '',
  material varchar(128) NOT NULL DEFAULT '',
  unit varchar(32) NOT NULL DEFAULT '',
  unit_price numeric(24,6) NOT NULL DEFAULT 0,
  source_desc varchar(256) NOT NULL DEFAULT '',
  status int2 NOT NULL DEFAULT 0,
  remark varchar(500) NOT NULL DEFAULT '',
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_eng_quota DROP CONSTRAINT IF EXISTS pk_erp_eng_quota;
ALTER TABLE erp_eng_quota ADD CONSTRAINT pk_erp_eng_quota PRIMARY KEY (id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_eng_quota_code_spec ON erp_eng_quota (code, spec) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_eng_quota_category ON erp_eng_quota (category, status) WHERE deleted = 0;
ALTER TABLE erp_eng_quota DROP CONSTRAINT IF EXISTS chk_erp_eng_quota_price;
ALTER TABLE erp_eng_quota ADD CONSTRAINT chk_erp_eng_quota_price CHECK (unit_price >= 0);
COMMENT ON TABLE erp_eng_quota IS '企业/清单外定额参考库（清单外计量与变更签证 QUOTA 价）';

-- ---------------------------------------------------------------------------
-- 2. 变更签证单 erp_eng_change_order / erp_eng_change_order_item
-- ---------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS erp_eng_change_order_seq START 1;
CREATE TABLE IF NOT EXISTS erp_eng_change_order (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  project_id int8 NOT NULL,
  contract_id int8 NOT NULL,
  change_type varchar(32) NOT NULL,
  title varchar(256) NOT NULL,
  occur_date date NOT NULL,
  period_ym varchar(7) NOT NULL,
  total_amount numeric(24,6) NOT NULL DEFAULT 0,
  reason varchar(1000) NOT NULL DEFAULT '',
  status int2 NOT NULL DEFAULT 0,
  measurement_id int8 NULL,
  confirm_time timestamp NULL,
  confirmed_by varchar(64) NOT NULL DEFAULT '',
  remark varchar(500) NOT NULL DEFAULT '',
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_eng_change_order DROP CONSTRAINT IF EXISTS pk_erp_eng_change_order;
ALTER TABLE erp_eng_change_order ADD CONSTRAINT pk_erp_eng_change_order PRIMARY KEY (id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_eng_change_order_no ON erp_eng_change_order (no) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_eng_change_order_pool
  ON erp_eng_change_order (contract_id, status, measurement_id) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_eng_change_order_project
  ON erp_eng_change_order (project_id, period_ym) WHERE deleted = 0;
COMMENT ON TABLE erp_eng_change_order IS '变更签证单头（可正增补/负核减，确认后可整单导入月度计量）';

CREATE SEQUENCE IF NOT EXISTS erp_eng_change_order_item_seq START 1;
CREATE TABLE IF NOT EXISTS erp_eng_change_order_item (
  id int8 NOT NULL,
  change_order_id int8 NOT NULL,
  project_id int8 NOT NULL,
  direction int2 NOT NULL DEFAULT 1,
  pricing_source varchar(16) NOT NULL,
  boq_item_id int8 NULL,
  quota_id int8 NULL,
  item_code varchar(64) NOT NULL DEFAULT '',
  item_name varchar(256) NOT NULL,
  spec varchar(256) NOT NULL DEFAULT '',
  material varchar(128) NOT NULL DEFAULT '',
  unit varchar(32) NOT NULL DEFAULT '',
  quantity numeric(24,6) NOT NULL,
  unit_price numeric(24,6) NOT NULL DEFAULT 0,
  amount numeric(24,6) NOT NULL DEFAULT 0,
  remark varchar(500) NOT NULL DEFAULT '',
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_eng_change_order_item DROP CONSTRAINT IF EXISTS pk_erp_eng_change_order_item;
ALTER TABLE erp_eng_change_order_item ADD CONSTRAINT pk_erp_eng_change_order_item PRIMARY KEY (id);
CREATE INDEX IF NOT EXISTS idx_erp_eng_change_order_item_cid
  ON erp_eng_change_order_item (change_order_id) WHERE deleted = 0;
ALTER TABLE erp_eng_change_order_item DROP CONSTRAINT IF EXISTS chk_erp_eng_change_order_item_vals;
ALTER TABLE erp_eng_change_order_item ADD CONSTRAINT chk_erp_eng_change_order_item_vals
  CHECK (direction IN (1, -1) AND quantity > 0 AND unit_price >= 0);
COMMENT ON TABLE erp_eng_change_order_item IS '变更签证明细（带符号金额 = direction × 数量 × 单价）';

-- ---------------------------------------------------------------------------
-- 3. 返工单 erp_eng_rework / erp_eng_rework_item
-- ---------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS erp_eng_rework_seq START 1;
CREATE TABLE IF NOT EXISTS erp_eng_rework (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  project_id int8 NOT NULL,
  contract_id int8 NULL,
  liability_type varchar(16) NOT NULL,
  supplier_id int8 NULL,
  team_id int8 NULL,
  worker_id int8 NULL,
  title varchar(256) NOT NULL,
  occur_date date NOT NULL,
  period_ym varchar(7) NOT NULL,
  total_amount numeric(24,6) NOT NULL DEFAULT 0,
  deduct_amount numeric(24,6) NOT NULL DEFAULT 0,
  deduct_source_type varchar(32) NULL,
  deduct_source_id int8 NULL,
  responsible_party_name varchar(128) NOT NULL DEFAULT '',
  reason varchar(1000) NOT NULL DEFAULT '',
  linked_deduct_note varchar(500) NOT NULL DEFAULT '',
  status int2 NOT NULL DEFAULT 0,
  measurement_id int8 NULL,
  confirm_time timestamp NULL,
  confirmed_by varchar(64) NOT NULL DEFAULT '',
  remark varchar(500) NOT NULL DEFAULT '',
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_eng_rework DROP CONSTRAINT IF EXISTS pk_erp_eng_rework;
ALTER TABLE erp_eng_rework ADD CONSTRAINT pk_erp_eng_rework PRIMARY KEY (id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_eng_rework_no ON erp_eng_rework (no) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_eng_rework_pool
  ON erp_eng_rework (contract_id, liability_type, status, measurement_id) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_eng_rework_project
  ON erp_eng_rework (project_id, liability_type, status) WHERE deleted = 0;
ALTER TABLE erp_eng_rework DROP CONSTRAINT IF EXISTS chk_erp_eng_rework_owner;
ALTER TABLE erp_eng_rework ADD CONSTRAINT chk_erp_eng_rework_owner
  CHECK (liability_type = 'OWNER' OR measurement_id IS NULL);
ALTER TABLE erp_eng_rework DROP CONSTRAINT IF EXISTS chk_erp_eng_rework_supplier;
ALTER TABLE erp_eng_rework ADD CONSTRAINT chk_erp_eng_rework_supplier
  CHECK (liability_type <> 'SUPPLIER' OR supplier_id IS NOT NULL);
COMMENT ON TABLE erp_eng_rework IS '返工单头（OWNER 可计量；SELF/SUPPLIER 只做质量台账与追偿，不写成本）';

CREATE SEQUENCE IF NOT EXISTS erp_eng_rework_item_seq START 1;
CREATE TABLE IF NOT EXISTS erp_eng_rework_item (
  id int8 NOT NULL,
  rework_id int8 NOT NULL,
  project_id int8 NOT NULL,
  pricing_source varchar(16) NOT NULL,
  boq_item_id int8 NULL,
  quota_id int8 NULL,
  item_code varchar(64) NOT NULL DEFAULT '',
  item_name varchar(256) NOT NULL,
  spec varchar(256) NOT NULL DEFAULT '',
  material varchar(128) NOT NULL DEFAULT '',
  unit varchar(32) NOT NULL DEFAULT '',
  quantity numeric(24,6) NOT NULL,
  unit_price numeric(24,6) NOT NULL DEFAULT 0,
  amount numeric(24,6) NOT NULL DEFAULT 0,
  remark varchar(500) NOT NULL DEFAULT '',
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_eng_rework_item DROP CONSTRAINT IF EXISTS pk_erp_eng_rework_item;
ALTER TABLE erp_eng_rework_item ADD CONSTRAINT pk_erp_eng_rework_item PRIMARY KEY (id);
CREATE INDEX IF NOT EXISTS idx_erp_eng_rework_item_rid
  ON erp_eng_rework_item (rework_id) WHERE deleted = 0;
ALTER TABLE erp_eng_rework_item DROP CONSTRAINT IF EXISTS chk_erp_eng_rework_item_vals;
ALTER TABLE erp_eng_rework_item ADD CONSTRAINT chk_erp_eng_rework_item_vals
  CHECK (quantity > 0 AND unit_price >= 0);
COMMENT ON TABLE erp_eng_rework_item IS '返工明细（正数量，金额 = 数量 × 单价）';

-- ---------------------------------------------------------------------------
-- 4. 月度计量单头：四类申报/审定汇总列 + 回填 + 恒等 CHECK
-- ---------------------------------------------------------------------------
ALTER TABLE erp_fin_measurement ADD COLUMN IF NOT EXISTS new_install_declared_amount numeric(24,6) NOT NULL DEFAULT 0;
ALTER TABLE erp_fin_measurement ADD COLUMN IF NOT EXISTS new_install_approved_amount numeric(24,6) NOT NULL DEFAULT 0;
ALTER TABLE erp_fin_measurement ADD COLUMN IF NOT EXISTS demolition_declared_amount numeric(24,6) NOT NULL DEFAULT 0;
ALTER TABLE erp_fin_measurement ADD COLUMN IF NOT EXISTS demolition_approved_amount numeric(24,6) NOT NULL DEFAULT 0;
ALTER TABLE erp_fin_measurement ADD COLUMN IF NOT EXISTS change_visa_declared_amount numeric(24,6) NOT NULL DEFAULT 0;
ALTER TABLE erp_fin_measurement ADD COLUMN IF NOT EXISTS change_visa_approved_amount numeric(24,6) NOT NULL DEFAULT 0;
ALTER TABLE erp_fin_measurement ADD COLUMN IF NOT EXISTS rework_declared_amount numeric(24,6) NOT NULL DEFAULT 0;
ALTER TABLE erp_fin_measurement ADD COLUMN IF NOT EXISTS rework_approved_amount numeric(24,6) NOT NULL DEFAULT 0;

-- 回填历史行（含逻辑删除行）：表级 CHECK 会校验全表，漏掉 deleted = 1 会让存量库迁移中断
UPDATE erp_fin_measurement
SET new_install_declared_amount = declared_amount,
    new_install_approved_amount = approved_amount
WHERE new_install_declared_amount = 0
  AND new_install_approved_amount = 0
  AND demolition_declared_amount = 0
  AND demolition_approved_amount = 0
  AND change_visa_declared_amount = 0
  AND change_visa_approved_amount = 0
  AND rework_declared_amount = 0
  AND rework_approved_amount = 0
  AND (declared_amount <> 0 OR approved_amount <> 0);

DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_erp_fin_measurement_declared_sum') THEN
    ALTER TABLE erp_fin_measurement ADD CONSTRAINT chk_erp_fin_measurement_declared_sum
      CHECK (declared_amount = new_install_declared_amount + demolition_declared_amount
             + change_visa_declared_amount + rework_declared_amount);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_erp_fin_measurement_approved_sum') THEN
    ALTER TABLE erp_fin_measurement ADD CONSTRAINT chk_erp_fin_measurement_approved_sum
      CHECK (approved_amount = new_install_approved_amount + demolition_approved_amount
             + change_visa_approved_amount + rework_approved_amount);
  END IF;
END $$;

COMMENT ON COLUMN erp_fin_measurement.new_install_declared_amount IS '本月装新清单工件申报小计';
COMMENT ON COLUMN erp_fin_measurement.demolition_declared_amount IS '本月旧件拆除申报小计';
COMMENT ON COLUMN erp_fin_measurement.change_visa_declared_amount IS '本月签证变更申报小计（可为负）';
COMMENT ON COLUMN erp_fin_measurement.rework_declared_amount IS '本月甲方返工申报小计';

-- ---------------------------------------------------------------------------
-- 5. 月度计量明细：清单外定额、负变更、四分类、来源单全局防重
-- ---------------------------------------------------------------------------
ALTER TABLE erp_fin_measurement_item ALTER COLUMN boq_item_id DROP NOT NULL;
ALTER TABLE erp_fin_measurement_item ADD COLUMN IF NOT EXISTS work_category varchar(16) NOT NULL DEFAULT 'NEW_INSTALL';
ALTER TABLE erp_fin_measurement_item ADD COLUMN IF NOT EXISTS pricing_source varchar(16) NOT NULL DEFAULT 'BOQ';
ALTER TABLE erp_fin_measurement_item ADD COLUMN IF NOT EXISTS quota_id int8 NULL;
ALTER TABLE erp_fin_measurement_item ADD COLUMN IF NOT EXISTS quota_code varchar(64) NOT NULL DEFAULT '';
ALTER TABLE erp_fin_measurement_item ADD COLUMN IF NOT EXISTS spec varchar(256) NOT NULL DEFAULT '';
ALTER TABLE erp_fin_measurement_item ADD COLUMN IF NOT EXISTS material varchar(128) NOT NULL DEFAULT '';
ALTER TABLE erp_fin_measurement_item ADD COLUMN IF NOT EXISTS approved_unit_price numeric(24,6) NULL;
ALTER TABLE erp_fin_measurement_item ADD COLUMN IF NOT EXISTS source_doc_type varchar(32) NULL;
ALTER TABLE erp_fin_measurement_item ADD COLUMN IF NOT EXISTS source_doc_id int8 NULL;
ALTER TABLE erp_fin_measurement_item ADD COLUMN IF NOT EXISTS source_doc_no varchar(64) NOT NULL DEFAULT '';
ALTER TABLE erp_fin_measurement_item ADD COLUMN IF NOT EXISTS source_doc_item_id int8 NULL;
ALTER TABLE erp_fin_measurement_item ADD COLUMN IF NOT EXISTS is_active int2 NOT NULL DEFAULT 1;

DROP INDEX IF EXISTS uk_erp_fin_measurement_item;
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_fin_measurement_item_boq
  ON erp_fin_measurement_item (measurement_id, work_category, boq_item_id)
  WHERE deleted = 0 AND boq_item_id IS NOT NULL AND source_doc_id IS NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_fin_measurement_item_source
  ON erp_fin_measurement_item (source_doc_type, source_doc_item_id)
  WHERE deleted = 0 AND is_active = 1 AND source_doc_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_erp_fin_measurement_item_cat
  ON erp_fin_measurement_item (measurement_id, work_category) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_fin_measurement_item_source_doc
  ON erp_fin_measurement_item (source_doc_type, source_doc_id)
  WHERE deleted = 0 AND is_active = 1;

COMMENT ON COLUMN erp_fin_measurement_item.work_category IS '业务分类：NEW_INSTALL/DEMOLITION/CHANGE_VISA/REWORK';
COMMENT ON COLUMN erp_fin_measurement_item.pricing_source IS '计价来源：BOQ 清单价 / QUOTA 定额价';
COMMENT ON COLUMN erp_fin_measurement_item.approved_unit_price IS '审定单价：NULL 表示沿用申报价，0 为合法零价';
COMMENT ON COLUMN erp_fin_measurement_item.is_active IS '有效占用标记：作废计量时置 0，释放来源单全局防重';

-- ---------------------------------------------------------------------------
-- 6. 字典 755–760 / 3450–3467
-- ---------------------------------------------------------------------------
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time)
VALUES (755, '计量业务分类', 'erp_measurement_work_category', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL),
       (756, '计量计价方式', 'erp_measurement_pricing_source', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL),
       (757, '变更签证类型', 'erp_eng_change_type', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL),
       (758, '变更签证状态', 'erp_eng_change_status', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL),
       (759, '返工责任归属', 'erp_eng_rework_liability', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL),
       (760, '返工单状态', 'erp_eng_rework_status', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES
(3450, 1, '装新清单工件', 'NEW_INSTALL', 'erp_measurement_work_category', 0, 'success', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3451, 2, '旧件拆除', 'DEMOLITION', 'erp_measurement_work_category', 0, 'warning', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3452, 3, '签证变更', 'CHANGE_VISA', 'erp_measurement_work_category', 0, 'processing', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3453, 4, '返工计量', 'REWORK', 'erp_measurement_work_category', 0, 'error', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3454, 1, '合同清单价', 'BOQ', 'erp_measurement_pricing_source', 0, 'processing', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3455, 2, '定额价', 'QUOTA', 'erp_measurement_pricing_source', 0, 'default', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3456, 1, '业主变更', 'OWNER_CHANGE', 'erp_eng_change_type', 0, 'processing', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3457, 2, '现场签证', 'SITE_VISA', 'erp_eng_change_type', 0, 'warning', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3458, 3, '设计变更', 'DESIGN_CHANGE', 'erp_eng_change_type', 0, 'default', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3459, 1, '草稿', '0', 'erp_eng_change_status', 0, 'default', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3460, 2, '已确认', '10', 'erp_eng_change_status', 0, 'success', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3461, 3, '已作废', '40', 'erp_eng_change_status', 0, 'error', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3462, 1, '甲方原因', 'OWNER', 'erp_eng_rework_liability', 0, 'processing', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3463, 2, '乙方自责', 'SELF', 'erp_eng_rework_liability', 0, 'warning', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3464, 3, '供应商原因', 'SUPPLIER', 'erp_eng_rework_liability', 0, 'error', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3465, 1, '草稿', '0', 'erp_eng_rework_status', 0, 'default', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3466, 2, '已确认', '10', 'erp_eng_rework_status', 0, 'success', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3467, 3, '已作废', '40', 'erp_eng_rework_status', 0, 'error', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 7. 校验：表、列、索引、字典
-- ---------------------------------------------------------------------------
DO $$
DECLARE
  missing text;
BEGIN
  SELECT string_agg(v.name, ', ') INTO missing
  FROM (VALUES
    ('erp_eng_quota'), ('erp_eng_change_order'), ('erp_eng_change_order_item'),
    ('erp_eng_rework'), ('erp_eng_rework_item')
  ) AS v(name)
  WHERE NOT EXISTS (
    SELECT 1 FROM information_schema.tables t
    WHERE t.table_schema = current_schema() AND t.table_name = v.name
  );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V37 建表缺失: %', missing;
  END IF;
END $$;

DO $$
DECLARE
  missing text;
BEGIN
  SELECT string_agg(v.name, ', ') INTO missing
  FROM (VALUES
    ('work_category'), ('pricing_source'), ('quota_id'), ('approved_unit_price'),
    ('source_doc_type'), ('source_doc_id'), ('source_doc_item_id'), ('is_active')
  ) AS v(name)
  WHERE NOT EXISTS (
    SELECT 1 FROM information_schema.columns c
    WHERE c.table_schema = current_schema() AND c.table_name = 'erp_fin_measurement_item'
      AND c.column_name = v.name
  );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V37 计量明细列缺失: %', missing;
  END IF;
END $$;

DO $$
DECLARE
  missing text;
BEGIN
  SELECT string_agg(v.name, ', ') INTO missing
  FROM (VALUES
    ('uk_erp_fin_measurement_item_boq'),
    ('uk_erp_fin_measurement_item_source'),
    ('idx_erp_fin_measurement_item_cat')
  ) AS v(name)
  WHERE NOT EXISTS (
    SELECT 1 FROM pg_indexes i
    WHERE i.schemaname = current_schema() AND i.indexname = v.name
  );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V37 索引缺失: %', missing;
  END IF;
END $$;

DO $$
DECLARE
  missing text;
BEGIN
  SELECT string_agg(v.id::text, ', ') INTO missing
  FROM (VALUES (755), (756), (757), (758), (759), (760)) AS v(id)
  WHERE NOT EXISTS (
    SELECT 1 FROM system_dict_type t WHERE t.id = v.id AND t.deleted = 0
  );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V37 字典类型缺失: %', missing;
  END IF;
  SELECT string_agg(v.id::text, ', ') INTO missing
  FROM (VALUES (3450), (3451), (3452), (3453), (3454), (3455), (3456), (3457),
               (3458), (3459), (3460), (3461), (3462), (3463), (3464), (3465),
               (3466), (3467)) AS v(id)
  WHERE NOT EXISTS (
    SELECT 1 FROM system_dict_data d WHERE d.id = v.id AND d.deleted = 0
  );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V37 字典数据缺失: %', missing;
  END IF;
END $$;

SELECT setval('system_dict_type_seq', COALESCE((SELECT MAX(id) FROM system_dict_type), 352), true);
SELECT setval('system_dict_data_seq', COALESCE((SELECT MAX(id) FROM system_dict_data), 1634), true);
