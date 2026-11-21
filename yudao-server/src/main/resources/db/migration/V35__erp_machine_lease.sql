-- =============================================================================
-- V35: 阶段二机械租赁域
-- 依据：docs/erp-stage2-machine-lease-design.md §2。
-- 内容：
--   1. erp_machine 机械档案（外租 LEASED / 自有 OWNED，含油/含修标记）；
--   2. erp_machine_shift 台班记录（仅外租、按天计费、同机同日超 1 天留痕）；
--   3. erp_machine_settlement / _item 机械月结（唯一成本过账点）；
--   4. erp_fin_reimburse_item.machine_id 油修报销关联机械；
--   5. 合同类型字典新增 LEASE，并新增机械域字典类型 750–754 / 字典项 3400–3414。
-- 幂等：CREATE ... IF NOT EXISTS / ADD COLUMN IF NOT EXISTS / DROP CONSTRAINT IF EXISTS
--       + ADD CONSTRAINT / INSERT ... ON CONFLICT DO NOTHING；结尾校验 ID 未被占用。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. 机械档案 erp_machine
-- ---------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS erp_machine_seq START 1;
CREATE TABLE IF NOT EXISTS erp_machine (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  name varchar(128) NOT NULL,
  model varchar(128) NOT NULL DEFAULT '',
  plate_or_serial varchar(64) NOT NULL DEFAULT '',
  ownership_type varchar(16) NOT NULL DEFAULT 'LEASED',
  supplier_id int8 NULL,
  billing_unit varchar(16) NOT NULL DEFAULT 'DAY',
  default_daily_rate numeric(24,6) NOT NULL DEFAULT 0,
  fuel_included bool NOT NULL DEFAULT false,
  repair_included bool NOT NULL DEFAULT false,
  status int2 NOT NULL DEFAULT 0,
  remark varchar(500) NOT NULL DEFAULT '',
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);

DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint
    WHERE conname = 'pk_erp_machine' AND conrelid = 'erp_machine'::regclass
  ) THEN
    ALTER TABLE erp_machine ADD CONSTRAINT pk_erp_machine PRIMARY KEY (id);
  END IF;
END $$;
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_machine_no
  ON erp_machine (no) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_machine_supplier
  ON erp_machine (supplier_id, status) WHERE deleted = 0 AND supplier_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_erp_machine_ownership
  ON erp_machine (ownership_type, status) WHERE deleted = 0;
ALTER TABLE erp_machine DROP CONSTRAINT IF EXISTS chk_erp_machine_rate;
ALTER TABLE erp_machine ADD CONSTRAINT chk_erp_machine_rate CHECK (default_daily_rate >= 0);
ALTER TABLE erp_machine DROP CONSTRAINT IF EXISTS chk_erp_machine_unit;
ALTER TABLE erp_machine ADD CONSTRAINT chk_erp_machine_unit CHECK (billing_unit = 'DAY');
ALTER TABLE erp_machine DROP CONSTRAINT IF EXISTS chk_erp_machine_ownership;
ALTER TABLE erp_machine ADD CONSTRAINT chk_erp_machine_ownership
  CHECK (ownership_type IN ('LEASED', 'OWNED')
    AND ((ownership_type = 'LEASED' AND supplier_id IS NOT NULL)
      OR (ownership_type = 'OWNED' AND supplier_id IS NULL)));
ALTER TABLE erp_machine DROP CONSTRAINT IF EXISTS chk_erp_machine_status;
ALTER TABLE erp_machine ADD CONSTRAINT chk_erp_machine_status CHECK (status IN (0, 1));
COMMENT ON TABLE erp_machine IS '机械档案（外租/自有；外租可台班与月结，自有仅归集油修报销）';
COMMENT ON COLUMN erp_machine.ownership_type IS '权属类型：LEASED 外租 / OWNED 自有';
COMMENT ON COLUMN erp_machine.fuel_included IS '租金是否含油，用于油料报销防双计';
COMMENT ON COLUMN erp_machine.repair_included IS '租金是否含修，用于维修报销防双计';

-- ---------------------------------------------------------------------------
-- 2. 机械台班 erp_machine_shift（作业证据，不过任何财务账）
-- ---------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS erp_machine_shift_seq START 1;
CREATE TABLE IF NOT EXISTS erp_machine_shift (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  project_id int8 NOT NULL,
  machine_id int8 NOT NULL,
  supplier_id int8 NOT NULL,
  contract_id int8 NULL,
  work_date date NOT NULL,
  period_ym varchar(7) NOT NULL,
  shift_days numeric(24,6) NOT NULL,
  daily_rate numeric(24,6) NOT NULL,
  amount numeric(24,6) NOT NULL,
  overtime_confirmed bool NOT NULL DEFAULT false,
  overtime_reason varchar(255) NOT NULL DEFAULT '',
  operator_name varchar(64) NOT NULL DEFAULT '',
  work_content varchar(500) NOT NULL DEFAULT '',
  status int2 NOT NULL DEFAULT 0,
  settlement_id int8 NULL,
  confirm_time timestamp NULL,
  confirmed_by varchar(64) NOT NULL DEFAULT '',
  remark varchar(500) NOT NULL DEFAULT '',
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);

DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint
    WHERE conname = 'pk_erp_machine_shift' AND conrelid = 'erp_machine_shift'::regclass
  ) THEN
    ALTER TABLE erp_machine_shift ADD CONSTRAINT pk_erp_machine_shift PRIMARY KEY (id);
  END IF;
END $$;
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_machine_shift_no
  ON erp_machine_shift (no) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_machine_shift_pool
  ON erp_machine_shift (supplier_id, status, settlement_id, period_ym) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_machine_shift_project_date
  ON erp_machine_shift (project_id, work_date) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_machine_shift_settlement
  ON erp_machine_shift (settlement_id) WHERE deleted = 0 AND settlement_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_erp_machine_shift_machine_date
  ON erp_machine_shift (machine_id, work_date) WHERE deleted = 0;
ALTER TABLE erp_machine_shift DROP CONSTRAINT IF EXISTS chk_erp_machine_shift_positive;
ALTER TABLE erp_machine_shift ADD CONSTRAINT chk_erp_machine_shift_positive
  CHECK (shift_days > 0 AND daily_rate >= 0 AND amount >= 0);
ALTER TABLE erp_machine_shift DROP CONSTRAINT IF EXISTS chk_erp_machine_shift_status;
ALTER TABLE erp_machine_shift ADD CONSTRAINT chk_erp_machine_shift_status
  CHECK (status IN (0, 10, 40));
COMMENT ON TABLE erp_machine_shift IS '机械台班记录（仅外租；仅作业证据，不写成本/应付/资金）';
COMMENT ON COLUMN erp_machine_shift.overtime_confirmed IS '同机同日累计超过 1 天的确认标志';
COMMENT ON COLUMN erp_machine_shift.settlement_id IS '已占用台班的月结单编号；未结算为空';

-- ---------------------------------------------------------------------------
-- 3. 机械月结 erp_machine_settlement / erp_machine_settlement_item
-- ---------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS erp_machine_settlement_seq START 1;
CREATE TABLE IF NOT EXISTS erp_machine_settlement (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  supplier_id int8 NOT NULL,
  project_id int8 NULL,
  contract_id int8 NULL,
  period_ym varchar(7) NOT NULL,
  settle_date date NOT NULL,
  shift_amount numeric(24,6) NOT NULL DEFAULT 0,
  adjust_amount numeric(24,6) NOT NULL DEFAULT 0,
  payable_amount numeric(24,6) NOT NULL DEFAULT 0,
  paid_amount numeric(24,6) NOT NULL DEFAULT 0,
  status int2 NOT NULL DEFAULT 0,
  confirm_time timestamp NULL,
  confirmed_by varchar(64) NOT NULL DEFAULT '',
  remark varchar(500) NOT NULL DEFAULT '',
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);

DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint
    WHERE conname = 'pk_erp_machine_settlement'
      AND conrelid = 'erp_machine_settlement'::regclass
  ) THEN
    ALTER TABLE erp_machine_settlement ADD CONSTRAINT pk_erp_machine_settlement PRIMARY KEY (id);
  END IF;
END $$;
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_machine_settlement_no
  ON erp_machine_settlement (no) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_machine_settlement_supplier_period
  ON erp_machine_settlement (supplier_id, period_ym, status) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_machine_settlement_project
  ON erp_machine_settlement (project_id, status) WHERE deleted = 0 AND project_id IS NOT NULL;
ALTER TABLE erp_machine_settlement DROP CONSTRAINT IF EXISTS chk_erp_machine_settlement_amounts;
ALTER TABLE erp_machine_settlement ADD CONSTRAINT chk_erp_machine_settlement_amounts
  CHECK (payable_amount >= 0 AND paid_amount >= 0 AND paid_amount <= payable_amount);
ALTER TABLE erp_machine_settlement DROP CONSTRAINT IF EXISTS chk_erp_machine_settlement_status;
ALTER TABLE erp_machine_settlement ADD CONSTRAINT chk_erp_machine_settlement_status
  CHECK (status IN (0, 10, 15, 20, 40));
COMMENT ON TABLE erp_machine_settlement IS '机械月度结算单（唯一成本过账点；同供应商同月允许多单）';
COMMENT ON COLUMN erp_machine_settlement.project_id IS '单项目快捷字段；跨项目明细时为空，成本以明细 project_id 为准';

CREATE SEQUENCE IF NOT EXISTS erp_machine_settlement_item_seq START 1;
CREATE TABLE IF NOT EXISTS erp_machine_settlement_item (
  id int8 NOT NULL,
  settlement_id int8 NOT NULL,
  item_type varchar(16) NOT NULL,
  project_id int8 NOT NULL,
  shift_id int8 NULL,
  machine_id int8 NULL,
  work_date date NULL,
  shift_days numeric(24,6) NOT NULL DEFAULT 0,
  daily_rate numeric(24,6) NOT NULL DEFAULT 0,
  amount numeric(24,6) NOT NULL,
  description varchar(500) NOT NULL DEFAULT '',
  is_active int2 NOT NULL DEFAULT 1,
  remark varchar(500) NOT NULL DEFAULT '',
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);

DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint
    WHERE conname = 'pk_erp_machine_settlement_item'
      AND conrelid = 'erp_machine_settlement_item'::regclass
  ) THEN
    ALTER TABLE erp_machine_settlement_item
      ADD CONSTRAINT pk_erp_machine_settlement_item PRIMARY KEY (id);
  END IF;
END $$;
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_machine_settlement_item_shift
  ON erp_machine_settlement_item (shift_id)
  WHERE deleted = 0 AND is_active = 1 AND shift_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_erp_machine_settlement_item_sid
  ON erp_machine_settlement_item (settlement_id) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_machine_settlement_item_project
  ON erp_machine_settlement_item (project_id) WHERE deleted = 0;
ALTER TABLE erp_machine_settlement_item DROP CONSTRAINT IF EXISTS chk_erp_machine_settlement_item_type;
ALTER TABLE erp_machine_settlement_item ADD CONSTRAINT chk_erp_machine_settlement_item_type
  CHECK ((item_type = 'SHIFT' AND shift_id IS NOT NULL AND machine_id IS NOT NULL AND amount > 0)
    OR (item_type = 'ADJUST' AND shift_id IS NULL AND amount <> 0));
ALTER TABLE erp_machine_settlement_item DROP CONSTRAINT IF EXISTS chk_erp_machine_settlement_item_active;
ALTER TABLE erp_machine_settlement_item ADD CONSTRAINT chk_erp_machine_settlement_item_active
  CHECK (is_active IN (0, 1));
COMMENT ON TABLE erp_machine_settlement_item IS '机械月结明细（SHIFT 台班 / ADJUST 调整；按 item.id 逐条写 MACHINE 成本）';
COMMENT ON COLUMN erp_machine_settlement_item.is_active IS '占用锁标志：生效链条为 1，整单作废置 0';

-- ---------------------------------------------------------------------------
-- 4. 报销明细关联机械（油料/维修防双计）
-- ---------------------------------------------------------------------------
ALTER TABLE erp_fin_reimburse_item ADD COLUMN IF NOT EXISTS machine_id int8 NULL;
CREATE INDEX IF NOT EXISTS idx_erp_fin_reimburse_item_machine
  ON erp_fin_reimburse_item (machine_id) WHERE deleted = 0 AND machine_id IS NOT NULL;
COMMENT ON COLUMN erp_fin_reimburse_item.machine_id
  IS '关联机械编号；油料/维修报销可选，NULL 表示公共/未指定机械';

-- ---------------------------------------------------------------------------
-- 5. 字典：合同类型 LEASE + 机械域字典
-- ---------------------------------------------------------------------------
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted)
VALUES (3400, 5, '机械租赁合同', 'LEASE', 'erp_contract_type', 0, '', 'info', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time)
VALUES (750, '机械档案状态', 'erp_machine_status', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL),
       (751, '机械权属类型', 'erp_machine_ownership_type', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL),
       (752, '机械台班状态', 'erp_machine_shift_status', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL),
       (753, '机械结算状态', 'erp_machine_settlement_status', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL),
       (754, '机械结算明细类型', 'erp_machine_settlement_item_type', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES
(3401, 1, '启用', '0', 'erp_machine_status', 0, 'success', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3402, 2, '停用', '1', 'erp_machine_status', 0, 'default', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3403, 1, '外租机械', 'LEASED', 'erp_machine_ownership_type', 0, 'processing', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3404, 2, '自有机械', 'OWNED', 'erp_machine_ownership_type', 0, 'default', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3405, 1, '草稿', '0', 'erp_machine_shift_status', 0, 'default', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3406, 2, '已确认', '10', 'erp_machine_shift_status', 0, 'success', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3407, 3, '已作废', '40', 'erp_machine_shift_status', 0, 'error', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3408, 1, '草稿', '0', 'erp_machine_settlement_status', 0, 'default', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3409, 2, '已确认', '10', 'erp_machine_settlement_status', 0, 'success', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3410, 3, '部分付款', '15', 'erp_machine_settlement_status', 0, 'warning', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3411, 4, '已付清', '20', 'erp_machine_settlement_status', 0, 'success', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3412, 5, '已作废', '40', 'erp_machine_settlement_status', 0, 'error', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3413, 1, '台班明细', 'SHIFT', 'erp_machine_settlement_item_type', 0, 'processing', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3414, 2, '调整扣减', 'ADJUST', 'erp_machine_settlement_item_type', 0, 'warning', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 6. 字典写入校验：ID 被其他模块占用时显式失败，避免下拉缺项
-- ---------------------------------------------------------------------------
DO $$
DECLARE
  missing text;
BEGIN
  SELECT string_agg(v.id::text || ':' || v.dict_type || '=' || v.value, ', ') INTO missing
  FROM (VALUES
      (3400, 'erp_contract_type', 'LEASE'),
      (3401, 'erp_machine_status', '0'),
      (3402, 'erp_machine_status', '1'),
      (3403, 'erp_machine_ownership_type', 'LEASED'),
      (3404, 'erp_machine_ownership_type', 'OWNED'),
      (3405, 'erp_machine_shift_status', '0'),
      (3406, 'erp_machine_shift_status', '10'),
      (3407, 'erp_machine_shift_status', '40'),
      (3408, 'erp_machine_settlement_status', '0'),
      (3409, 'erp_machine_settlement_status', '10'),
      (3410, 'erp_machine_settlement_status', '15'),
      (3411, 'erp_machine_settlement_status', '20'),
      (3412, 'erp_machine_settlement_status', '40'),
      (3413, 'erp_machine_settlement_item_type', 'SHIFT'),
      (3414, 'erp_machine_settlement_item_type', 'ADJUST')
  ) AS v(id, dict_type, value)
  WHERE NOT EXISTS (
    SELECT 1 FROM system_dict_data d
    WHERE d.id = v.id AND d.dict_type = v.dict_type AND d.value = v.value AND d.deleted = 0
  );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V35 字典数据 ID 被占用或属性不符，缺少: %', missing;
  END IF;

  SELECT string_agg(v.id::text || ':' || v.type, ', ') INTO missing
  FROM (VALUES
      (750, 'erp_machine_status'),
      (751, 'erp_machine_ownership_type'),
      (752, 'erp_machine_shift_status'),
      (753, 'erp_machine_settlement_status'),
      (754, 'erp_machine_settlement_item_type')
  ) AS v(id, type)
  WHERE NOT EXISTS (
    SELECT 1 FROM system_dict_type t
    WHERE t.id = v.id AND t.type = v.type AND t.deleted = 0
  );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V35 字典类型 ID 被占用或属性不符，缺少: %', missing;
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 7. 推进序列
-- ---------------------------------------------------------------------------
SELECT setval('system_dict_type_seq', COALESCE((SELECT MAX(id) FROM system_dict_type), 352), true);
SELECT setval('system_dict_data_seq', COALESCE((SELECT MAX(id) FROM system_dict_data), 1634), true);
