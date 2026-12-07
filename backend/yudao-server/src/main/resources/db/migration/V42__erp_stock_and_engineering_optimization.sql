-- =============================================================================
-- V42: 库存（甲供/项目物料/辅材核销）与工程计价优化
--
-- 依据：ERP 甲供管理、库存管理与工程管理优化细化设计（V42 / V43）。
-- 1. erp_boq_item 增加 material_source / catalog_id，并按业务来源回填。
-- 2. 新增乙供辅材核销单 erp_stock_aux_consume(_item)。
-- 3. erp_eng_quota 对齐合同清单维度与累计计量统计列。
-- 4. 三张计价明细表统一 pricing_source 合法值（含 NEGOTIATED）。
-- 5. 字典 764 / 3490–3496。
--
-- 幂等：新增列一律 ADD COLUMN IF NOT EXISTS；回填不含 deleted 条件；
--       约束先 DROP IF EXISTS 再 ADD；表/序列/索引 IF NOT EXISTS。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. erp_boq_item：项目物料三来源
-- ---------------------------------------------------------------------------
ALTER TABLE erp_boq_item ADD COLUMN IF NOT EXISTS material_source varchar(16);
ALTER TABLE erp_boq_item ADD COLUMN IF NOT EXISTS catalog_id int8;

-- 全表回填（含 deleted = 1，避免软删行触发表级 CHECK）
UPDATE erp_boq_item
SET material_source = 'CONTRACT'
WHERE material_source IS NULL
  AND item_type = 'WORK';

UPDATE erp_boq_item
SET material_source = 'PURCHASE'
WHERE material_source IS NULL
  AND item_type = 'MATERIAL'
  AND (
    catalog_id IS NOT NULL
    OR EXISTS (SELECT 1 FROM erp_purchase_order_items poi WHERE poi.boq_item_id = erp_boq_item.id)
    OR EXISTS (SELECT 1 FROM erp_purchase_in_items pii WHERE pii.boq_item_id = erp_boq_item.id)
  );

UPDATE erp_boq_item
SET material_source = 'OWNER_EXTRA'
WHERE material_source IS NULL
  AND item_type = 'MATERIAL';

-- 兜底：历史异常类型统一按合同清单处理
UPDATE erp_boq_item
SET material_source = 'CONTRACT'
WHERE material_source IS NULL;

ALTER TABLE erp_boq_item ALTER COLUMN material_source SET DEFAULT 'CONTRACT';
ALTER TABLE erp_boq_item ALTER COLUMN material_source SET NOT NULL;
ALTER TABLE erp_boq_item DROP CONSTRAINT IF EXISTS chk_erp_boq_item_material_source;
ALTER TABLE erp_boq_item ADD CONSTRAINT chk_erp_boq_item_material_source
  CHECK (material_source IN ('CONTRACT', 'PURCHASE', 'OWNER_EXTRA'));
CREATE INDEX IF NOT EXISTS idx_erp_boq_item_material_source
  ON erp_boq_item (project_id, material_source, item_type, status) WHERE deleted = 0;

COMMENT ON COLUMN erp_boq_item.material_source
  IS '物料来源：CONTRACT 合同清单 / PURCHASE 采购辅材 / OWNER_EXTRA 合同外甲供';
COMMENT ON COLUMN erp_boq_item.catalog_id IS '可选：来源采购清单 erp_purchase_catalog.id';

-- ---------------------------------------------------------------------------
-- 2. 乙供辅材核销单 erp_stock_aux_consume / erp_stock_aux_consume_item
-- ---------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS erp_stock_aux_consume_seq START 1;
CREATE TABLE IF NOT EXISTS erp_stock_aux_consume (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  project_id int8 NOT NULL,
  warehouse_id int8 NOT NULL,
  biz_date date NOT NULL,
  op_type varchar(24) NOT NULL,
  source_purchase_in_id int8 NULL,
  status int2 NOT NULL DEFAULT 20,
  posting_version int4 NOT NULL DEFAULT 1,
  remark varchar(500) NOT NULL DEFAULT '',
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_stock_aux_consume DROP CONSTRAINT IF EXISTS pk_erp_stock_aux_consume;
ALTER TABLE erp_stock_aux_consume ADD CONSTRAINT pk_erp_stock_aux_consume PRIMARY KEY (id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_stock_aux_consume_no
  ON erp_stock_aux_consume (no) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_stock_aux_consume_proj
  ON erp_stock_aux_consume (project_id, warehouse_id, biz_date) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_stock_aux_consume_source
  ON erp_stock_aux_consume (source_purchase_in_id) WHERE deleted = 0;
ALTER TABLE erp_stock_aux_consume DROP CONSTRAINT IF EXISTS chk_erp_stock_aux_consume_op;
ALTER TABLE erp_stock_aux_consume ADD CONSTRAINT chk_erp_stock_aux_consume_op
  CHECK (op_type IN ('MARK_EMPTY', 'PHYSICAL_ADJUST', 'RESTOCK_CLEAR'));
ALTER TABLE erp_stock_aux_consume DROP CONSTRAINT IF EXISTS chk_erp_stock_aux_consume_status;
ALTER TABLE erp_stock_aux_consume ADD CONSTRAINT chk_erp_stock_aux_consume_status
  CHECK (status IN (20, 40));
COMMENT ON TABLE erp_stock_aux_consume IS '乙供辅材核销单（只扣数量账，不写成本账）';

CREATE SEQUENCE IF NOT EXISTS erp_stock_aux_consume_item_seq START 1;
CREATE TABLE IF NOT EXISTS erp_stock_aux_consume_item (
  id int8 NOT NULL,
  consume_id int8 NOT NULL,
  boq_item_id int8 NOT NULL,
  item_code varchar(64) NULL DEFAULT '',
  item_name varchar(255) NULL DEFAULT '',
  spec varchar(255) NULL DEFAULT '',
  unit varchar(32) NULL DEFAULT '',
  book_count numeric(24,6) NOT NULL,
  actual_remain_count numeric(24,6) NOT NULL,
  consume_count numeric(24,6) NOT NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_stock_aux_consume_item DROP CONSTRAINT IF EXISTS pk_erp_stock_aux_consume_item;
ALTER TABLE erp_stock_aux_consume_item ADD CONSTRAINT pk_erp_stock_aux_consume_item PRIMARY KEY (id);
CREATE INDEX IF NOT EXISTS idx_erp_stock_aux_consume_item_cid
  ON erp_stock_aux_consume_item (consume_id) WHERE deleted = 0;
ALTER TABLE erp_stock_aux_consume_item DROP CONSTRAINT IF EXISTS chk_erp_stock_aux_consume_item_vals;
ALTER TABLE erp_stock_aux_consume_item ADD CONSTRAINT chk_erp_stock_aux_consume_item_vals
  CHECK (book_count > 0
         AND actual_remain_count >= 0
         AND actual_remain_count < book_count
         AND consume_count > 0
         AND actual_remain_count + consume_count = book_count);
COMMENT ON TABLE erp_stock_aux_consume_item IS '辅材核销明细：账面结存 = 实盘余量 + 本次核销';

-- ---------------------------------------------------------------------------
-- 3. 定额清单 erp_eng_quota 对齐合同清单
-- ---------------------------------------------------------------------------
ALTER TABLE erp_eng_quota ADD COLUMN IF NOT EXISTS project_id int8;
ALTER TABLE erp_eng_quota ADD COLUMN IF NOT EXISTS contract_id int8;
ALTER TABLE erp_eng_quota ADD COLUMN IF NOT EXISTS group_name varchar(128);
ALTER TABLE erp_eng_quota ADD COLUMN IF NOT EXISTS quantity numeric(24,6);
ALTER TABLE erp_eng_quota ADD COLUMN IF NOT EXISTS amount numeric(24,6);
ALTER TABLE erp_eng_quota ADD COLUMN IF NOT EXISTS measured_quantity numeric(24,6);
ALTER TABLE erp_eng_quota ADD COLUMN IF NOT EXISTS measured_amount numeric(24,6);
ALTER TABLE erp_eng_quota ADD COLUMN IF NOT EXISTS sort int4;

UPDATE erp_eng_quota SET project_id = 0 WHERE project_id IS NULL;
UPDATE erp_eng_quota SET contract_id = 0 WHERE contract_id IS NULL;
UPDATE erp_eng_quota SET group_name = '' WHERE group_name IS NULL;
UPDATE erp_eng_quota SET quantity = 0 WHERE quantity IS NULL;
UPDATE erp_eng_quota SET amount = 0 WHERE amount IS NULL;
UPDATE erp_eng_quota SET measured_quantity = 0 WHERE measured_quantity IS NULL;
UPDATE erp_eng_quota SET measured_amount = 0 WHERE measured_amount IS NULL;
UPDATE erp_eng_quota SET sort = 0 WHERE sort IS NULL;

ALTER TABLE erp_eng_quota ALTER COLUMN project_id SET DEFAULT 0;
ALTER TABLE erp_eng_quota ALTER COLUMN project_id SET NOT NULL;
ALTER TABLE erp_eng_quota ALTER COLUMN contract_id SET DEFAULT 0;
ALTER TABLE erp_eng_quota ALTER COLUMN contract_id SET NOT NULL;
ALTER TABLE erp_eng_quota ALTER COLUMN group_name SET DEFAULT '';
ALTER TABLE erp_eng_quota ALTER COLUMN group_name SET NOT NULL;
ALTER TABLE erp_eng_quota ALTER COLUMN quantity SET DEFAULT 0;
ALTER TABLE erp_eng_quota ALTER COLUMN quantity SET NOT NULL;
ALTER TABLE erp_eng_quota ALTER COLUMN amount SET DEFAULT 0;
ALTER TABLE erp_eng_quota ALTER COLUMN amount SET NOT NULL;
ALTER TABLE erp_eng_quota ALTER COLUMN measured_quantity SET DEFAULT 0;
ALTER TABLE erp_eng_quota ALTER COLUMN measured_quantity SET NOT NULL;
ALTER TABLE erp_eng_quota ALTER COLUMN measured_amount SET DEFAULT 0;
ALTER TABLE erp_eng_quota ALTER COLUMN measured_amount SET NOT NULL;
ALTER TABLE erp_eng_quota ALTER COLUMN sort SET DEFAULT 0;
ALTER TABLE erp_eng_quota ALTER COLUMN sort SET NOT NULL;

DROP INDEX IF EXISTS uk_erp_eng_quota_code_spec;
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_eng_quota_contract_code_spec
  ON erp_eng_quota (contract_id, code, spec) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_eng_quota_contract
  ON erp_eng_quota (project_id, contract_id, status) WHERE deleted = 0;
ALTER TABLE erp_eng_quota DROP CONSTRAINT IF EXISTS chk_erp_eng_quota_amount;
ALTER TABLE erp_eng_quota ADD CONSTRAINT chk_erp_eng_quota_amount
  CHECK (quantity >= 0 AND amount >= 0
         AND measured_quantity >= 0 AND measured_amount >= 0);

COMMENT ON COLUMN erp_eng_quota.project_id IS '项目编号；历史通用定额为 0';
COMMENT ON COLUMN erp_eng_quota.contract_id IS '业主合同/补充协议编号；历史通用定额为 0';
COMMENT ON COLUMN erp_eng_quota.group_name IS '表内分组';
COMMENT ON COLUMN erp_eng_quota.quantity IS '暂估/参考工程量';
COMMENT ON COLUMN erp_eng_quota.amount IS '金额 = quantity × unit_price';
COMMENT ON COLUMN erp_eng_quota.measured_quantity IS '累计已审定计量数量（不设超量拦截）';
COMMENT ON COLUMN erp_eng_quota.measured_amount IS '累计已审定计量金额';
COMMENT ON COLUMN erp_eng_quota.sort IS '排序号';

-- ---------------------------------------------------------------------------
-- 4. 计价来源合法值统一（含协商定价 NEGOTIATED）
-- ---------------------------------------------------------------------------
UPDATE erp_eng_change_order_item
SET pricing_source = 'BOQ'
WHERE pricing_source IS NULL OR pricing_source NOT IN ('BOQ', 'QUOTA', 'NEGOTIATED');
UPDATE erp_eng_rework_item
SET pricing_source = 'BOQ'
WHERE pricing_source IS NULL OR pricing_source NOT IN ('BOQ', 'QUOTA', 'NEGOTIATED');
UPDATE erp_fin_measurement_item
SET pricing_source = 'BOQ'
WHERE pricing_source IS NULL OR pricing_source NOT IN ('BOQ', 'QUOTA', 'NEGOTIATED');

ALTER TABLE erp_eng_change_order_item DROP CONSTRAINT IF EXISTS chk_erp_eng_change_order_item_pricing;
ALTER TABLE erp_eng_change_order_item ADD CONSTRAINT chk_erp_eng_change_order_item_pricing
  CHECK (pricing_source IN ('BOQ', 'QUOTA', 'NEGOTIATED'));
ALTER TABLE erp_eng_rework_item DROP CONSTRAINT IF EXISTS chk_erp_eng_rework_item_pricing;
ALTER TABLE erp_eng_rework_item ADD CONSTRAINT chk_erp_eng_rework_item_pricing
  CHECK (pricing_source IN ('BOQ', 'QUOTA', 'NEGOTIATED'));
ALTER TABLE erp_fin_measurement_item DROP CONSTRAINT IF EXISTS chk_erp_fin_measurement_item_pricing;
ALTER TABLE erp_fin_measurement_item ADD CONSTRAINT chk_erp_fin_measurement_item_pricing
  CHECK (pricing_source IN ('BOQ', 'QUOTA', 'NEGOTIATED'));

ALTER TABLE erp_fin_measurement_item ALTER COLUMN item_name TYPE varchar(256);

-- ---------------------------------------------------------------------------
-- 5. 字典
-- ---------------------------------------------------------------------------
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time)
VALUES (764, '物料来源', 'erp_boq_material_source', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted)
VALUES
  (3490, 1, '合同清单', 'CONTRACT', 'erp_boq_material_source', 0, 'primary', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3491, 2, '采购辅材', 'PURCHASE', 'erp_boq_material_source', 0, 'success', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3492, 3, '合同外甲供', 'OWNER_EXTRA', 'erp_boq_material_source', 0, 'warning', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3493, 8, '乙供辅材核销', 'AUX_CONSUME', 'erp_stock_source_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3494, 33, '乙供辅材核销', '130', 'erp_stock_biz_type', 0, 'warning', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3495, 34, '乙供辅材核销（作废）', '131', 'erp_stock_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3496, 3, '协商定价', 'NEGOTIATED', 'erp_measurement_pricing_source', 0, 'success', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

DO $$
DECLARE
  missing text;
BEGIN
  SELECT string_agg(v.id::text, ', ') INTO missing
  FROM (VALUES (764)) AS v(id)
  WHERE NOT EXISTS (SELECT 1 FROM system_dict_type t WHERE t.id = v.id AND t.deleted = 0);
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V42 缺少字典类型: %', missing;
  END IF;

  SELECT string_agg(v.id::text, ', ') INTO missing
  FROM (VALUES (3490), (3491), (3492), (3493), (3494), (3495), (3496)) AS v(id)
  WHERE NOT EXISTS (SELECT 1 FROM system_dict_data d WHERE d.id = v.id AND d.deleted = 0);
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V42 缺少字典数据: %', missing;
  END IF;
END $$;

SELECT setval('system_dict_type_seq', COALESCE((SELECT MAX(id) FROM system_dict_type), 352), true);
SELECT setval('system_dict_data_seq', COALESCE((SELECT MAX(id) FROM system_dict_data), 1634), true);
