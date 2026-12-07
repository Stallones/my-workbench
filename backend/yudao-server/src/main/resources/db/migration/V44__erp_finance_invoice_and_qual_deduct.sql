-- =============================================================================
-- V44: 收款资质扣点净额 + 发票与税费台账
--
-- 依据：ERP 财务管理优化细化设计（V44 / V45）。
-- 1. erp_fin_owner_receipt 增加资质扣税 / 资质管理费 / 银行实收净额三列并全表回填。
-- 2. 新建 erp_fin_invoice 发票台账（三类票：资质→甲方 / 个体→资质 / 供应商进项）。
-- 3. 字典 765–767 / 3500–3507。
--
-- 幂等：新增列 ADD COLUMN IF NOT EXISTS；约束先 DROP IF EXISTS 再 ADD；
--       表/序列/索引 IF NOT EXISTS；字典 ON CONFLICT DO NOTHING；
--       回填只命中 net_cash_amount = 0 的行，重跑不改变既有数据。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 0. 前置校验
-- ---------------------------------------------------------------------------
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.tables
                 WHERE table_schema = 'public' AND table_name = 'erp_fin_owner_receipt') THEN
    RAISE EXCEPTION 'V44 缺少表 erp_fin_owner_receipt，已停止迁移';
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 1. erp_fin_owner_receipt：资质扣点与银行实收净额
-- ---------------------------------------------------------------------------
ALTER TABLE erp_fin_owner_receipt
  ADD COLUMN IF NOT EXISTS qual_tax_deduct_amount numeric(24,6) NOT NULL DEFAULT 0;
ALTER TABLE erp_fin_owner_receipt
  ADD COLUMN IF NOT EXISTS qual_mgmt_fee_amount numeric(24,6) NOT NULL DEFAULT 0;
ALTER TABLE erp_fin_owner_receipt
  ADD COLUMN IF NOT EXISTS net_cash_amount numeric(24,6) NOT NULL DEFAULT 0;

-- 历史全表回填（含 deleted = 1）：默认旧收款为全额银行到账
UPDATE erp_fin_owner_receipt
SET net_cash_amount = amount
WHERE qual_tax_deduct_amount = 0
  AND qual_mgmt_fee_amount = 0
  AND net_cash_amount = 0
  AND amount <> 0;

ALTER TABLE erp_fin_owner_receipt
  DROP CONSTRAINT IF EXISTS chk_erp_fin_owner_receipt_qual_deduct;
ALTER TABLE erp_fin_owner_receipt
  ADD CONSTRAINT chk_erp_fin_owner_receipt_qual_deduct
  CHECK (qual_tax_deduct_amount >= 0
         AND qual_mgmt_fee_amount >= 0
         AND net_cash_amount >= 0
         AND amount = net_cash_amount + qual_tax_deduct_amount + qual_mgmt_fee_amount);

COMMENT ON COLUMN erp_fin_owner_receipt.qual_tax_deduct_amount
  IS '资质公司扣税/税差，过账写入项目成本 TAX';
COMMENT ON COLUMN erp_fin_owner_receipt.qual_mgmt_fee_amount
  IS '资质公司扣管理费/挂靠费，过账写入项目成本 EXPENSE';
COMMENT ON COLUMN erp_fin_owner_receipt.net_cash_amount
  IS '实际银行收款净额；资金总账与毛利实收只认该金额';
COMMENT ON COLUMN erp_fin_owner_receipt.amount
  IS '本次收款毛额/冲抵应收总额 = net_cash_amount + qual_tax_deduct_amount + qual_mgmt_fee_amount';

-- ---------------------------------------------------------------------------
-- 2. 发票台账 erp_fin_invoice
-- ---------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS erp_fin_invoice_seq START 1;

CREATE TABLE IF NOT EXISTS erp_fin_invoice (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  project_id int8 NOT NULL,
  contract_id int8 NULL,
  direction varchar(24) NOT NULL,
  receiver_type varchar(24) NOT NULL,
  issuer_name varchar(128) NOT NULL DEFAULT '',
  receiver_name varchar(128) NOT NULL DEFAULT '',
  invoice_type varchar(16) NOT NULL,
  invoice_no varchar(128) NOT NULL DEFAULT '',
  invoice_date date NOT NULL,
  period_ym varchar(7) NOT NULL,
  amount_tax_incl numeric(24,6) NOT NULL,
  tax_percent numeric(10,4) NOT NULL DEFAULT 0,
  amount_tax_excl numeric(24,6) NOT NULL,
  tax_amount numeric(24,6) NOT NULL DEFAULT 0,
  self_tax_paid numeric(24,6) NOT NULL DEFAULT 0,
  include_in_cost bool NOT NULL DEFAULT false,
  source_biz_type varchar(32) NULL,
  source_biz_id int8 NULL,
  file_url varchar(512) NOT NULL DEFAULT '',
  status int2 NOT NULL DEFAULT 20,
  remark varchar(500) NOT NULL DEFAULT '',
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);

ALTER TABLE erp_fin_invoice DROP CONSTRAINT IF EXISTS pk_erp_fin_invoice;
ALTER TABLE erp_fin_invoice ADD CONSTRAINT pk_erp_fin_invoice PRIMARY KEY (id);

CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_fin_invoice_no
  ON erp_fin_invoice (no) WHERE deleted = 0;
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_fin_invoice_source_purchase_in
  ON erp_fin_invoice (source_biz_type, source_biz_id)
  WHERE deleted = 0 AND status = 20 AND source_biz_type = 'PURCHASE_IN';
CREATE INDEX IF NOT EXISTS idx_erp_fin_invoice_proj
  ON erp_fin_invoice (project_id, direction, status, period_ym) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_fin_invoice_source
  ON erp_fin_invoice (source_biz_type, source_biz_id) WHERE deleted = 0;

ALTER TABLE erp_fin_invoice DROP CONSTRAINT IF EXISTS chk_erp_fin_invoice_direction;
ALTER TABLE erp_fin_invoice ADD CONSTRAINT chk_erp_fin_invoice_direction
  CHECK (direction IN ('QUAL_TO_OWNER', 'SELF_TO_QUAL', 'SUPPLIER_IN'));
ALTER TABLE erp_fin_invoice DROP CONSTRAINT IF EXISTS chk_erp_fin_invoice_receiver;
ALTER TABLE erp_fin_invoice ADD CONSTRAINT chk_erp_fin_invoice_receiver
  CHECK (receiver_type IN ('OWNER', 'QUAL_COMPANY', 'SELF'));
ALTER TABLE erp_fin_invoice DROP CONSTRAINT IF EXISTS chk_erp_fin_invoice_type;
ALTER TABLE erp_fin_invoice ADD CONSTRAINT chk_erp_fin_invoice_type
  CHECK (invoice_type IN ('NORMAL', 'SPECIAL'));
ALTER TABLE erp_fin_invoice DROP CONSTRAINT IF EXISTS chk_erp_fin_invoice_status;
ALTER TABLE erp_fin_invoice ADD CONSTRAINT chk_erp_fin_invoice_status
  CHECK (status IN (20, 40));
ALTER TABLE erp_fin_invoice DROP CONSTRAINT IF EXISTS chk_erp_fin_invoice_amounts;
ALTER TABLE erp_fin_invoice ADD CONSTRAINT chk_erp_fin_invoice_amounts
  CHECK (amount_tax_incl > 0
         AND amount_tax_excl >= 0
         AND tax_amount >= 0
         AND amount_tax_incl = amount_tax_excl + tax_amount
         AND self_tax_paid >= 0
         AND tax_percent >= 0
         AND tax_percent <= 100);
ALTER TABLE erp_fin_invoice DROP CONSTRAINT IF EXISTS chk_erp_fin_invoice_cost_rule;
ALTER TABLE erp_fin_invoice ADD CONSTRAINT chk_erp_fin_invoice_cost_rule
  CHECK (NOT include_in_cost OR (direction = 'SELF_TO_QUAL' AND self_tax_paid > 0));

COMMENT ON TABLE erp_fin_invoice IS 'ERP 发票与税费台账：QUAL_TO_OWNER 资质→甲方 / SELF_TO_QUAL 个体→资质 / SUPPLIER_IN 供应商进项';
COMMENT ON COLUMN erp_fin_invoice.no IS '内部编号 FP + yyyyMMdd + 6 位自增';
COMMENT ON COLUMN erp_fin_invoice.receiver_type IS '受票方：OWNER 甲方 / QUAL_COMPANY 资质公司 / SELF 我方个体';
COMMENT ON COLUMN erp_fin_invoice.self_tax_paid IS '个体开票实缴税额；免税额内默认 0';
COMMENT ON COLUMN erp_fin_invoice.include_in_cost IS 'true 且 self_tax_paid > 0 时写入项目成本 TAX';
COMMENT ON COLUMN erp_fin_invoice.source_biz_type IS '来源业务类型：PURCHASE_IN 等；手工录入为空';
COMMENT ON COLUMN erp_fin_invoice.status IS '20 已生效 / 40 已作废';

-- ---------------------------------------------------------------------------
-- 3. 字典
-- ---------------------------------------------------------------------------
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time)
VALUES
  (765, '发票方向', 'erp_fin_invoice_direction', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL),
  (766, '发票受票方', 'erp_fin_invoice_receiver_type', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL),
  (767, '发票状态', 'erp_fin_invoice_status', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted)
VALUES
  (3500, 1, '资质开给甲方', 'QUAL_TO_OWNER', 'erp_fin_invoice_direction', 0, 'primary', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3501, 2, '个体开给资质', 'SELF_TO_QUAL', 'erp_fin_invoice_direction', 0, 'success', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3502, 3, '供应商进项票', 'SUPPLIER_IN', 'erp_fin_invoice_direction', 0, 'warning', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3503, 1, '甲方', 'OWNER', 'erp_fin_invoice_receiver_type', 0, 'primary', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3504, 2, '资质公司', 'QUAL_COMPANY', 'erp_fin_invoice_receiver_type', 0, 'success', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3505, 3, '我方个体', 'SELF', 'erp_fin_invoice_receiver_type', 0, 'info', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3506, 1, '已生效', '20', 'erp_fin_invoice_status', 0, 'success', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3507, 2, '已作废', '40', 'erp_fin_invoice_status', 0, 'default', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 4. 校验
-- ---------------------------------------------------------------------------
DO $$
DECLARE
  missing text;
BEGIN
  SELECT string_agg(v.id::text, ', ') INTO missing
  FROM (VALUES (765), (766), (767)) AS v(id)
  WHERE NOT EXISTS (
    SELECT 1 FROM system_dict_type t WHERE t.id = v.id AND t.deleted = 0
  );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V44 缺少字典类型: %', missing;
  END IF;

  SELECT string_agg(v.id::text, ', ') INTO missing
  FROM (VALUES (3500), (3501), (3502), (3503), (3504), (3505), (3506), (3507)) AS v(id)
  WHERE NOT EXISTS (
    SELECT 1 FROM system_dict_data d WHERE d.id = v.id AND d.deleted = 0
  );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V44 缺少字典数据: %', missing;
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_name = 'erp_fin_owner_receipt' AND column_name = 'net_cash_amount'
  ) THEN
    RAISE EXCEPTION 'V44 收款净额列缺失';
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint WHERE conname = 'chk_erp_fin_owner_receipt_qual_deduct'
  ) THEN
    RAISE EXCEPTION 'V44 收款资质扣点 CHECK 约束缺失';
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM information_schema.tables
    WHERE table_schema = 'public' AND table_name = 'erp_fin_invoice'
  ) THEN
    RAISE EXCEPTION 'V44 发票台账表缺失';
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 5. 推进序列
-- ---------------------------------------------------------------------------
SELECT setval('system_dict_type_seq', COALESCE((SELECT MAX(id) FROM system_dict_type), 352), true);
SELECT setval('system_dict_data_seq', COALESCE((SELECT MAX(id) FROM system_dict_data), 1634), true);
