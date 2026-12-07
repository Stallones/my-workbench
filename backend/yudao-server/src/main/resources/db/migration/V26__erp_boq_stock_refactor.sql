-- =====================================================================
-- V26: BOQ 单维库存重构（D-026 v2.1）
-- 1. erp_boq_item: WORK/MATERIAL、stock_unit、项目级 MATERIAL（contract_id=0）
-- 2. erp_stock / erp_stock_record: BOQ 维度、货主、批次、幂等版本
-- 3. erp_stock_batch(_item): 批次权威子账
-- 4. erp_purchase_*: 项目/合同/仓库/到场日/车号、BOQ 行、成本快照
-- 5. erp_stock_in/out: 甲供入库/甲供退回 scene/source/posting_version
-- 6. erp_engineering_consumption: 工程量消耗子表
-- 7. erp_project.consumption_source: 计量/进度单来源开关
-- 8. erp_project_warehouse: 一仓一项目
-- 不修改 V1–V25；旧 product 列保留并改为 nullable，旧 uk_erp_stock_01 暂留。
-- =====================================================================

-- ---------------------------------------------------------------------
-- 1. erp_boq_item
-- ---------------------------------------------------------------------
ALTER TABLE erp_boq_item ADD COLUMN IF NOT EXISTS item_type varchar(16) NOT NULL DEFAULT 'WORK';
ALTER TABLE erp_boq_item ADD COLUMN IF NOT EXISTS stock_unit varchar(32) NULL;
UPDATE erp_boq_item SET item_type = 'WORK' WHERE item_type IS NULL;
UPDATE erp_boq_item SET stock_unit = unit WHERE stock_unit IS NULL AND item_type = 'MATERIAL';
ALTER TABLE erp_boq_item DROP CONSTRAINT IF EXISTS chk_erp_boq_item_type;
ALTER TABLE erp_boq_item ADD CONSTRAINT chk_erp_boq_item_type CHECK (item_type IN ('WORK', 'MATERIAL'));
DROP INDEX IF EXISTS uk_erp_boq_item_code;
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_boq_item_code
  ON erp_boq_item (project_id, contract_id, item_code) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_boq_item_type ON erp_boq_item (project_id, item_type, status);

-- ---------------------------------------------------------------------
-- 2. erp_stock（聚合投影）
-- ---------------------------------------------------------------------
ALTER TABLE erp_stock ADD COLUMN IF NOT EXISTS boq_item_id int8 NULL;
ALTER TABLE erp_stock ADD COLUMN IF NOT EXISTS project_id int8 NULL;
ALTER TABLE erp_stock ADD COLUMN IF NOT EXISTS owner_type varchar(8) NULL;
ALTER TABLE erp_stock ALTER COLUMN product_id DROP NOT NULL;
ALTER TABLE erp_stock DROP CONSTRAINT IF EXISTS chk_erp_stock_owner_type;
ALTER TABLE erp_stock ADD CONSTRAINT chk_erp_stock_owner_type
  CHECK (boq_item_id IS NULL OR owner_type IN ('A', 'B'));
ALTER TABLE erp_stock DROP CONSTRAINT IF EXISTS chk_erp_stock_count_non_negative;
ALTER TABLE erp_stock ADD CONSTRAINT chk_erp_stock_count_non_negative
  CHECK (boq_item_id IS NULL OR count >= 0);
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_stock_boq
  ON erp_stock (boq_item_id, warehouse_id, owner_type)
  WHERE deleted = 0 AND boq_item_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_erp_stock_project ON erp_stock (project_id, boq_item_id, owner_type);

-- ---------------------------------------------------------------------
-- 3. erp_stock_record（不可变流水）
-- ---------------------------------------------------------------------
ALTER TABLE erp_stock_record ADD COLUMN IF NOT EXISTS boq_item_id int8 NULL;
ALTER TABLE erp_stock_record ADD COLUMN IF NOT EXISTS project_id int8 NULL;
ALTER TABLE erp_stock_record ADD COLUMN IF NOT EXISTS owner_type varchar(8) NULL;
ALTER TABLE erp_stock_record ADD COLUMN IF NOT EXISTS batch_id int8 NULL;
ALTER TABLE erp_stock_record ADD COLUMN IF NOT EXISTS batch_item_id int8 NOT NULL DEFAULT 0;
ALTER TABLE erp_stock_record ADD COLUMN IF NOT EXISTS batch_no varchar(64) NULL;
ALTER TABLE erp_stock_record ADD COLUMN IF NOT EXISTS source_type varchar(24) NULL;
ALTER TABLE erp_stock_record ADD COLUMN IF NOT EXISTS biz_time timestamp NULL;
ALTER TABLE erp_stock_record ADD COLUMN IF NOT EXISTS posting_version int4 NOT NULL DEFAULT 0;
ALTER TABLE erp_stock_record ADD COLUMN IF NOT EXISTS unit varchar(32) NULL;
ALTER TABLE erp_stock_record ADD COLUMN IF NOT EXISTS unit_cost_tax_incl numeric(24,6) NULL;
ALTER TABLE erp_stock_record ADD COLUMN IF NOT EXISTS amount_tax_incl numeric(24,6) NULL;
ALTER TABLE erp_stock_record ALTER COLUMN product_id DROP NOT NULL;
ALTER TABLE erp_stock_record DROP CONSTRAINT IF EXISTS chk_erp_stock_record_owner_type;
ALTER TABLE erp_stock_record ADD CONSTRAINT chk_erp_stock_record_owner_type
  CHECK (boq_item_id IS NULL OR owner_type IN ('A', 'B'));
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_stock_record_idem
  ON erp_stock_record (biz_type, biz_id, biz_item_id, batch_item_id, posting_version)
  WHERE deleted = 0 AND batch_item_id > 0;
CREATE INDEX IF NOT EXISTS idx_erp_stock_record_boq
  ON erp_stock_record (boq_item_id, warehouse_id, owner_type, biz_time);
CREATE INDEX IF NOT EXISTS idx_erp_stock_record_batch
  ON erp_stock_record (batch_item_id);

-- ---------------------------------------------------------------------
-- 4. erp_stock_batch / erp_stock_batch_item
-- ---------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS erp_stock_batch_seq START 1;
CREATE TABLE IF NOT EXISTS erp_stock_batch (
  id int8 NOT NULL,
  batch_no varchar(64) NOT NULL,
  project_id int8 NOT NULL,
  warehouse_id int8 NOT NULL,
  owner_type varchar(8) NOT NULL,
  source_type varchar(24) NOT NULL,
  source_id int8 NOT NULL DEFAULT 0,
  source_no varchar(64) NULL,
  arrival_date date NOT NULL,
  truck_no varchar(64) NULL,
  status int2 NOT NULL DEFAULT 20,
  total_amount_tax_incl numeric(24,6) NOT NULL DEFAULT 0,
  cost_basis varchar(24) NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_stock_batch ADD CONSTRAINT pk_erp_stock_batch PRIMARY KEY (id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_stock_batch_no ON erp_stock_batch (batch_no) WHERE deleted = 0;
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_stock_batch_source
  ON erp_stock_batch (source_type, source_id) WHERE deleted = 0 AND status = 20;
CREATE INDEX IF NOT EXISTS idx_erp_stock_batch_fifo
  ON erp_stock_batch (project_id, warehouse_id, owner_type, arrival_date);
ALTER TABLE erp_stock_batch DROP CONSTRAINT IF EXISTS chk_erp_stock_batch_owner;
ALTER TABLE erp_stock_batch ADD CONSTRAINT chk_erp_stock_batch_owner
  CHECK (owner_type IN ('A', 'B'));
ALTER TABLE erp_stock_batch DROP CONSTRAINT IF EXISTS chk_erp_stock_batch_status;
ALTER TABLE erp_stock_batch ADD CONSTRAINT chk_erp_stock_batch_status
  CHECK (status IN (20, 40));

CREATE SEQUENCE IF NOT EXISTS erp_stock_batch_item_seq START 1;
CREATE TABLE IF NOT EXISTS erp_stock_batch_item (
  id int8 NOT NULL,
  batch_id int8 NOT NULL,
  boq_item_id int8 NOT NULL,
  item_code varchar(64) NULL,
  item_name varchar(255) NULL,
  unit varchar(32) NULL,
  source_item_id int8 NOT NULL DEFAULT 0,
  in_count numeric(24,6) NOT NULL,
  remain_count numeric(24,6) NOT NULL,
  unit_price numeric(24,6) NOT NULL DEFAULT 0,
  tax_percent numeric(24,6) NULL,
  unit_cost_tax_incl numeric(24,6) NOT NULL DEFAULT 0,
  amount_tax_incl numeric(24,6) NOT NULL DEFAULT 0,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_stock_batch_item ADD CONSTRAINT pk_erp_stock_batch_item PRIMARY KEY (id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_stock_batch_item_boq
  ON erp_stock_batch_item (batch_id, boq_item_id) WHERE deleted = 0;
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_stock_batch_item_source
  ON erp_stock_batch_item (batch_id, source_item_id) WHERE deleted = 0 AND source_item_id > 0;
CREATE INDEX IF NOT EXISTS idx_erp_stock_batch_item_fifo
  ON erp_stock_batch_item (boq_item_id, batch_id);
ALTER TABLE erp_stock_batch_item DROP CONSTRAINT IF EXISTS chk_erp_stock_batch_item_remain;
ALTER TABLE erp_stock_batch_item ADD CONSTRAINT chk_erp_stock_batch_item_remain
  CHECK (remain_count >= 0 AND remain_count <= in_count);

-- ---------------------------------------------------------------------
-- 5. 甲供入库 / 甲供退回：复用 erp_stock_in / erp_stock_out
-- ---------------------------------------------------------------------
ALTER TABLE erp_stock_in ADD COLUMN IF NOT EXISTS scene varchar(24) NOT NULL DEFAULT 'OTHER';
ALTER TABLE erp_stock_in ADD COLUMN IF NOT EXISTS project_id int8 NULL;
ALTER TABLE erp_stock_in ADD COLUMN IF NOT EXISTS contract_id int8 NULL;
ALTER TABLE erp_stock_in ADD COLUMN IF NOT EXISTS warehouse_id int8 NULL;
ALTER TABLE erp_stock_in ADD COLUMN IF NOT EXISTS customer_id int8 NULL;
ALTER TABLE erp_stock_in ADD COLUMN IF NOT EXISTS arrival_date date NULL;
ALTER TABLE erp_stock_in ADD COLUMN IF NOT EXISTS truck_no varchar(64) NULL;
ALTER TABLE erp_stock_in ADD COLUMN IF NOT EXISTS source_type varchar(24) NULL;
ALTER TABLE erp_stock_in ADD COLUMN IF NOT EXISTS source_id int8 NULL;
ALTER TABLE erp_stock_in ADD COLUMN IF NOT EXISTS source_no varchar(64) NULL;
ALTER TABLE erp_stock_in ADD COLUMN IF NOT EXISTS posting_version int4 NOT NULL DEFAULT 0;
ALTER TABLE erp_stock_in_item ADD COLUMN IF NOT EXISTS boq_item_id int8 NULL;
ALTER TABLE erp_stock_in_item ADD COLUMN IF NOT EXISTS unit varchar(32) NULL;
ALTER TABLE erp_stock_in_item ADD COLUMN IF NOT EXISTS item_code varchar(64) NULL;
ALTER TABLE erp_stock_in_item ADD COLUMN IF NOT EXISTS item_name varchar(255) NULL;
ALTER TABLE erp_stock_in_item ALTER COLUMN product_id DROP NOT NULL;
ALTER TABLE erp_stock_in_item ALTER COLUMN product_unit_id DROP NOT NULL;
CREATE INDEX IF NOT EXISTS idx_erp_stock_in_scene ON erp_stock_in (scene, project_id);

ALTER TABLE erp_stock_out ADD COLUMN IF NOT EXISTS scene varchar(24) NOT NULL DEFAULT 'OTHER';
ALTER TABLE erp_stock_out ADD COLUMN IF NOT EXISTS project_id int8 NULL;
ALTER TABLE erp_stock_out ADD COLUMN IF NOT EXISTS contract_id int8 NULL;
ALTER TABLE erp_stock_out ADD COLUMN IF NOT EXISTS warehouse_id int8 NULL;
ALTER TABLE erp_stock_out ADD COLUMN IF NOT EXISTS source_type varchar(24) NULL;
ALTER TABLE erp_stock_out ADD COLUMN IF NOT EXISTS source_id int8 NULL;
ALTER TABLE erp_stock_out ADD COLUMN IF NOT EXISTS source_no varchar(64) NULL;
ALTER TABLE erp_stock_out ADD COLUMN IF NOT EXISTS posting_version int4 NOT NULL DEFAULT 0;
ALTER TABLE erp_stock_out_item ADD COLUMN IF NOT EXISTS boq_item_id int8 NULL;
ALTER TABLE erp_stock_out_item ADD COLUMN IF NOT EXISTS owner_type varchar(8) NULL;
ALTER TABLE erp_stock_out_item ADD COLUMN IF NOT EXISTS unit varchar(32) NULL;
ALTER TABLE erp_stock_out_item ADD COLUMN IF NOT EXISTS item_code varchar(64) NULL;
ALTER TABLE erp_stock_out_item ADD COLUMN IF NOT EXISTS item_name varchar(255) NULL;
ALTER TABLE erp_stock_out_item ADD COLUMN IF NOT EXISTS consumption_id int8 NULL;
ALTER TABLE erp_stock_out_item ADD COLUMN IF NOT EXISTS batch_item_id int8 NULL;
ALTER TABLE erp_stock_out_item ALTER COLUMN product_id DROP NOT NULL;
ALTER TABLE erp_stock_out_item ALTER COLUMN product_unit_id DROP NOT NULL;
CREATE INDEX IF NOT EXISTS idx_erp_stock_out_scene ON erp_stock_out (scene, project_id);

-- ---------------------------------------------------------------------
-- 6. 采购订单 / 入库 / 退货：项目、合同、仓库、到场日、车号、BOQ 行
-- ---------------------------------------------------------------------
ALTER TABLE erp_purchase_order ADD COLUMN IF NOT EXISTS project_id int8 NULL;
ALTER TABLE erp_purchase_order ADD COLUMN IF NOT EXISTS contract_id int8 NULL;
ALTER TABLE erp_purchase_order ADD COLUMN IF NOT EXISTS warehouse_id int8 NULL;
ALTER TABLE erp_purchase_order ADD COLUMN IF NOT EXISTS arrival_date date NULL;
ALTER TABLE erp_purchase_order ADD COLUMN IF NOT EXISTS truck_no varchar(64) NULL;
ALTER TABLE erp_purchase_order ADD COLUMN IF NOT EXISTS posting_version int4 NOT NULL DEFAULT 0;

ALTER TABLE erp_purchase_in ADD COLUMN IF NOT EXISTS project_id int8 NULL;
ALTER TABLE erp_purchase_in ADD COLUMN IF NOT EXISTS contract_id int8 NULL;
ALTER TABLE erp_purchase_in ADD COLUMN IF NOT EXISTS warehouse_id int8 NULL;
ALTER TABLE erp_purchase_in ADD COLUMN IF NOT EXISTS arrival_date date NULL;
ALTER TABLE erp_purchase_in ADD COLUMN IF NOT EXISTS truck_no varchar(64) NULL;
ALTER TABLE erp_purchase_in ADD COLUMN IF NOT EXISTS posting_version int4 NOT NULL DEFAULT 0;

ALTER TABLE erp_purchase_return ADD COLUMN IF NOT EXISTS project_id int8 NULL;
ALTER TABLE erp_purchase_return ADD COLUMN IF NOT EXISTS contract_id int8 NULL;
ALTER TABLE erp_purchase_return ADD COLUMN IF NOT EXISTS warehouse_id int8 NULL;
ALTER TABLE erp_purchase_return ADD COLUMN IF NOT EXISTS arrival_date date NULL;
ALTER TABLE erp_purchase_return ADD COLUMN IF NOT EXISTS truck_no varchar(64) NULL;
ALTER TABLE erp_purchase_return ADD COLUMN IF NOT EXISTS posting_version int4 NOT NULL DEFAULT 0;

ALTER TABLE erp_purchase_order_items ADD COLUMN IF NOT EXISTS boq_item_id int8 NULL;
ALTER TABLE erp_purchase_order_items ADD COLUMN IF NOT EXISTS unit varchar(32) NULL;
ALTER TABLE erp_purchase_order_items ADD COLUMN IF NOT EXISTS item_code varchar(64) NULL;
ALTER TABLE erp_purchase_order_items ADD COLUMN IF NOT EXISTS item_name varchar(255) NULL;
ALTER TABLE erp_purchase_order_items ADD COLUMN IF NOT EXISTS purchase_price numeric(24,6) NULL;
ALTER TABLE erp_purchase_order_items ALTER COLUMN product_id DROP NOT NULL;
ALTER TABLE erp_purchase_order_items ALTER COLUMN product_unit_id DROP NOT NULL;

ALTER TABLE erp_purchase_in_items ADD COLUMN IF NOT EXISTS boq_item_id int8 NULL;
ALTER TABLE erp_purchase_in_items ADD COLUMN IF NOT EXISTS unit varchar(32) NULL;
ALTER TABLE erp_purchase_in_items ADD COLUMN IF NOT EXISTS item_code varchar(64) NULL;
ALTER TABLE erp_purchase_in_items ADD COLUMN IF NOT EXISTS item_name varchar(255) NULL;
ALTER TABLE erp_purchase_in_items ADD COLUMN IF NOT EXISTS purchase_price numeric(24,6) NULL;
ALTER TABLE erp_purchase_in_items ALTER COLUMN product_id DROP NOT NULL;
ALTER TABLE erp_purchase_in_items ALTER COLUMN product_unit_id DROP NOT NULL;

ALTER TABLE erp_purchase_return_items ADD COLUMN IF NOT EXISTS boq_item_id int8 NULL;
ALTER TABLE erp_purchase_return_items ADD COLUMN IF NOT EXISTS unit varchar(32) NULL;
ALTER TABLE erp_purchase_return_items ADD COLUMN IF NOT EXISTS item_code varchar(64) NULL;
ALTER TABLE erp_purchase_return_items ADD COLUMN IF NOT EXISTS item_name varchar(255) NULL;
ALTER TABLE erp_purchase_return_items ADD COLUMN IF NOT EXISTS purchase_price numeric(24,6) NULL;
ALTER TABLE erp_purchase_return_items ADD COLUMN IF NOT EXISTS source_purchase_in_item_id int8 NULL;
ALTER TABLE erp_purchase_return_items ALTER COLUMN product_id DROP NOT NULL;
ALTER TABLE erp_purchase_return_items ALTER COLUMN product_unit_id DROP NOT NULL;

-- 历史单据快照回填（旧产品主数据退役后仍可读）
UPDATE erp_purchase_order_items i
SET item_code = COALESCE(i.item_code, p.bar_code),
    item_name = COALESCE(i.item_name, p.name),
    unit = COALESCE(i.unit, pu.name)
FROM erp_product p
LEFT JOIN erp_product_unit pu ON pu.id = p.unit_id
WHERE i.product_id = p.id AND (i.item_code IS NULL OR i.item_name IS NULL OR i.unit IS NULL);
UPDATE erp_purchase_in_items i
SET item_code = COALESCE(i.item_code, p.bar_code),
    item_name = COALESCE(i.item_name, p.name),
    unit = COALESCE(i.unit, pu.name)
FROM erp_product p
LEFT JOIN erp_product_unit pu ON pu.id = p.unit_id
WHERE i.product_id = p.id AND (i.item_code IS NULL OR i.item_name IS NULL OR i.unit IS NULL);
UPDATE erp_purchase_return_items i
SET item_code = COALESCE(i.item_code, p.bar_code),
    item_name = COALESCE(i.item_name, p.name),
    unit = COALESCE(i.unit, pu.name)
FROM erp_product p
LEFT JOIN erp_product_unit pu ON pu.id = p.unit_id
WHERE i.product_id = p.id AND (i.item_code IS NULL OR i.item_name IS NULL OR i.unit IS NULL);

CREATE INDEX IF NOT EXISTS idx_erp_purchase_order_item_boq ON erp_purchase_order_items (boq_item_id);
CREATE INDEX IF NOT EXISTS idx_erp_purchase_in_item_boq ON erp_purchase_in_items (boq_item_id);
CREATE INDEX IF NOT EXISTS idx_erp_purchase_return_item_boq ON erp_purchase_return_items (boq_item_id);

-- ---------------------------------------------------------------------
-- 7. 工程量消耗
-- ---------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS erp_engineering_consumption_seq START 1;
CREATE TABLE IF NOT EXISTS erp_engineering_consumption (
  id int8 NOT NULL,
  source_type varchar(24) NOT NULL,
  source_id int8 NOT NULL,
  source_item_id int8 NOT NULL,
  project_id int8 NOT NULL,
  boq_item_id int8 NOT NULL,
  item_code varchar(64) NULL,
  item_name varchar(255) NULL,
  owner_type varchar(8) NOT NULL,
  warehouse_id int8 NOT NULL,
  quantity numeric(24,6) NOT NULL,
  unit varchar(32) NULL,
  status int2 NOT NULL DEFAULT 0,
  posting_version int4 NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_engineering_consumption ADD CONSTRAINT pk_erp_engineering_consumption PRIMARY KEY (id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_engineering_consumption_active
  ON erp_engineering_consumption
    (source_type, source_id, source_item_id, boq_item_id, owner_type, warehouse_id)
  WHERE deleted = 0 AND status <> 40;
CREATE INDEX IF NOT EXISTS idx_erp_engineering_consumption_source
  ON erp_engineering_consumption (source_type, source_id);
CREATE INDEX IF NOT EXISTS idx_erp_engineering_consumption_boq
  ON erp_engineering_consumption (project_id, boq_item_id, owner_type, status);
ALTER TABLE erp_engineering_consumption DROP CONSTRAINT IF EXISTS chk_erp_consumption_status;
ALTER TABLE erp_engineering_consumption ADD CONSTRAINT chk_erp_consumption_status
  CHECK (status IN (0, 20, 40));
ALTER TABLE erp_engineering_consumption DROP CONSTRAINT IF EXISTS chk_erp_consumption_owner;
ALTER TABLE erp_engineering_consumption ADD CONSTRAINT chk_erp_consumption_owner
  CHECK (owner_type IN ('A', 'B'));

ALTER TABLE erp_fin_measurement ADD COLUMN IF NOT EXISTS consumption_posting_version int4 NOT NULL DEFAULT 0;

-- ---------------------------------------------------------------------
-- 8. 项目消耗来源开关 / 一仓一项目
-- ---------------------------------------------------------------------
ALTER TABLE erp_project ADD COLUMN IF NOT EXISTS consumption_source varchar(16) NOT NULL DEFAULT 'MEASUREMENT';
ALTER TABLE erp_project DROP CONSTRAINT IF EXISTS chk_erp_project_consumption_source;
ALTER TABLE erp_project ADD CONSTRAINT chk_erp_project_consumption_source
  CHECK (consumption_source IN ('MEASUREMENT', 'PROGRESS', 'NONE'));

CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_project_warehouse_warehouse
  ON erp_project_warehouse (warehouse_id) WHERE deleted = 0;

-- ---------------------------------------------------------------------
-- 9. 注释
-- ---------------------------------------------------------------------
COMMENT ON COLUMN erp_boq_item.item_type IS 'WORK 工作项 / MATERIAL 材料项';
COMMENT ON COLUMN erp_boq_item.stock_unit IS '材料项库存单位，P1 必须等于 unit';
COMMENT ON COLUMN erp_stock.boq_item_id IS 'BOQ 材料项编号；旧产品库存为 NULL';
COMMENT ON COLUMN erp_stock.owner_type IS 'A 甲供 / B 乙自购';
COMMENT ON COLUMN erp_stock_record.posting_version IS '来源单据过账版本，反审核重审递增';
COMMENT ON COLUMN erp_stock_batch.batch_no IS '全局批次号：yyyyMMdd-A01/B01';
COMMENT ON COLUMN erp_stock_batch_item.remain_count IS '批次剩余数量，数量权威';
COMMENT ON COLUMN erp_engineering_consumption.source_type IS 'MEASUREMENT / PROGRESS';
COMMENT ON COLUMN erp_engineering_consumption.quantity IS '实际消耗绝对数量，不按审定量比例缩放';
COMMENT ON COLUMN erp_project.consumption_source IS '计量/进度消耗来源开关，防双扣';
