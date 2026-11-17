-- =============================================================================
-- V1: ERP 模块 PostgreSQL 建表脚本
-- =============================================================================
-- 依据：docs/erp-schema-map.md（由 DO / VO / Mapper 反推，非官方 DDL）；
--       docs/plan.md §3.2；docs/_notes/pg-conventions.md §1-§5。
-- 约定：
--   * 只建 erp_* 对象；不改官方 system/infra 表；无 tenant_id、无外键。
--   * 每表一个序列 <table>_seq，名字与 DO 的 @KeySequence 逐字一致；
--     id 不写 DEFAULT nextval(...)，由 MyBatis-Plus 取号。
--   * 审计列由 BaseDO 维护：creator/create_time/updater/update_time/deleted；
--     deleted 为 int2（BaseDO 是 Integer，@TableLogic 拼 deleted = 0）。
--   * 金额/数量统一 numeric(24,6)（P-02 暂定值，后续按列复核）。
--   * 金额单位统一为「元」（D-007 / P-10）。
--   * 唯一约束按 P-07：仅单据 no 与 erp_stock(product_id, warehouse_id) 建
--     部分唯一索引（WHERE deleted = 0），其余唯一性由 Service 层校验。
-- =============================================================================


-- ----------------------------
-- erp_product（产品信息）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_product_seq START 1;
CREATE TABLE erp_product (
  id int8 NOT NULL,
  name varchar(100) NOT NULL,
  bar_code varchar(64) NOT NULL,
  category_id int8 NOT NULL,
  unit_id int8 NOT NULL,
  status int2 NOT NULL DEFAULT 0,
  standard varchar(100) NULL,
  remark varchar(500) NULL,
  expiry_day int4 NULL,
  weight numeric(24,6) NULL,
  purchase_price numeric(24,6) NULL,
  sale_price numeric(24,6) NULL,
  min_price numeric(24,6) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_product ADD CONSTRAINT pk_erp_product PRIMARY KEY (id);
CREATE INDEX idx_erp_product_01 ON erp_product (category_id);
CREATE INDEX idx_erp_product_02 ON erp_product (unit_id);
CREATE INDEX idx_erp_product_03 ON erp_product (status);
CREATE INDEX idx_erp_product_04 ON erp_product (create_time);
COMMENT ON TABLE erp_product IS '产品信息';

-- ----------------------------
-- erp_product_category（产品分类）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_product_category_seq START 1;
CREATE TABLE erp_product_category (
  id int8 NOT NULL,
  parent_id int8 NOT NULL DEFAULT 0,
  name varchar(100) NOT NULL,
  code varchar(64) NOT NULL,
  sort int4 NOT NULL,
  status int2 NOT NULL DEFAULT 0,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_product_category ADD CONSTRAINT pk_erp_product_category PRIMARY KEY (id);
CREATE INDEX idx_erp_product_category_01 ON erp_product_category (parent_id, name);
CREATE INDEX idx_erp_product_category_02 ON erp_product_category (status);
COMMENT ON TABLE erp_product_category IS '产品分类';

-- ----------------------------
-- erp_product_unit（产品单位）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_product_unit_seq START 1;
CREATE TABLE erp_product_unit (
  id int8 NOT NULL,
  name varchar(50) NOT NULL,
  status int2 NOT NULL DEFAULT 0,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_product_unit ADD CONSTRAINT pk_erp_product_unit PRIMARY KEY (id);
CREATE INDEX idx_erp_product_unit_01 ON erp_product_unit (name);
CREATE INDEX idx_erp_product_unit_02 ON erp_product_unit (status);
COMMENT ON TABLE erp_product_unit IS '产品单位';

-- ----------------------------
-- erp_supplier（供应商）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_supplier_seq START 1;
CREATE TABLE erp_supplier (
  id int8 NOT NULL,
  name varchar(128) NOT NULL,
  contact varchar(64) NULL,
  mobile varchar(32) NULL,
  telephone varchar(32) NULL,
  email varchar(128) NULL,
  fax varchar(32) NULL,
  remark varchar(500) NULL,
  status int2 NOT NULL DEFAULT 0,
  sort int4 NOT NULL DEFAULT 0,
  tax_no varchar(64) NULL,
  tax_percent numeric(24,6) NULL,
  bank_name varchar(128) NULL,
  bank_account varchar(64) NULL,
  bank_address varchar(255) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_supplier ADD CONSTRAINT pk_erp_supplier PRIMARY KEY (id);
CREATE INDEX idx_erp_supplier_01 ON erp_supplier (status);
CREATE INDEX idx_erp_supplier_02 ON erp_supplier (name);
COMMENT ON TABLE erp_supplier IS '供应商';

-- ----------------------------
-- erp_purchase_order（采购订单主表）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_purchase_order_seq START 1;
CREATE TABLE erp_purchase_order (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  status int2 NOT NULL DEFAULT 10,
  supplier_id int8 NOT NULL,
  account_id int8 NULL,
  order_time timestamp NOT NULL,
  total_count numeric(24,6) NOT NULL DEFAULT 0,
  total_price numeric(24,6) NOT NULL DEFAULT 0,
  total_product_price numeric(24,6) NOT NULL DEFAULT 0,
  total_tax_price numeric(24,6) NOT NULL DEFAULT 0,
  discount_percent numeric(24,6) NOT NULL DEFAULT 0,
  discount_price numeric(24,6) NOT NULL DEFAULT 0,
  deposit_price numeric(24,6) NULL,
  file_url varchar(512) NULL,
  remark varchar(500) NULL,
  in_count numeric(24,6) NOT NULL DEFAULT 0,
  return_count numeric(24,6) NOT NULL DEFAULT 0,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_purchase_order ADD CONSTRAINT pk_erp_purchase_order PRIMARY KEY (id);
CREATE INDEX idx_erp_purchase_order_01 ON erp_purchase_order (supplier_id);
CREATE INDEX idx_erp_purchase_order_02 ON erp_purchase_order (order_time);
CREATE INDEX idx_erp_purchase_order_03 ON erp_purchase_order (creator);
CREATE INDEX idx_erp_purchase_order_04 ON erp_purchase_order (status, in_count, total_count);
CREATE INDEX idx_erp_purchase_order_05 ON erp_purchase_order (status, return_count, in_count);
CREATE UNIQUE INDEX uk_erp_purchase_order_01 ON erp_purchase_order (no) WHERE deleted = 0;
COMMENT ON TABLE erp_purchase_order IS '采购订单主表';

-- ----------------------------
-- erp_purchase_order_items（采购订单明细）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_purchase_order_items_seq START 1;
CREATE TABLE erp_purchase_order_items (
  id int8 NOT NULL,
  order_id int8 NOT NULL,
  product_id int8 NOT NULL,
  product_unit_id int8 NOT NULL,
  product_price numeric(24,6) NOT NULL DEFAULT 0,
  count numeric(24,6) NOT NULL,
  total_price numeric(24,6) NOT NULL DEFAULT 0,
  tax_percent numeric(24,6) NULL,
  tax_price numeric(24,6) NULL DEFAULT 0,
  remark varchar(500) NULL,
  in_count numeric(24,6) NOT NULL DEFAULT 0,
  return_count numeric(24,6) NOT NULL DEFAULT 0,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_purchase_order_items ADD CONSTRAINT pk_erp_purchase_order_items PRIMARY KEY (id);
CREATE INDEX idx_erp_purchase_order_items_01 ON erp_purchase_order_items (order_id);
CREATE INDEX idx_erp_purchase_order_items_02 ON erp_purchase_order_items (product_id);
COMMENT ON TABLE erp_purchase_order_items IS '采购订单明细';

-- ----------------------------
-- erp_purchase_in（采购入库主表）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_purchase_in_seq START 1;
CREATE TABLE erp_purchase_in (
  id int8 NOT NULL,
  no varchar(255) NOT NULL,
  status int2 NOT NULL DEFAULT 10,
  supplier_id int8 NOT NULL,
  account_id int8 NOT NULL,
  in_time timestamp NOT NULL,
  order_id int8 NOT NULL,
  order_no varchar(255) NOT NULL,
  total_count numeric(24,6) NOT NULL DEFAULT 0,
  total_price numeric(24,6) NOT NULL DEFAULT 0,
  payment_price numeric(24,6) NOT NULL DEFAULT 0,
  total_product_price numeric(24,6) NOT NULL DEFAULT 0,
  total_tax_price numeric(24,6) NOT NULL DEFAULT 0,
  discount_percent numeric(24,6) NOT NULL DEFAULT 0,
  discount_price numeric(24,6) NOT NULL DEFAULT 0,
  other_price numeric(24,6) NULL,
  file_url varchar(512) NULL,
  remark varchar(1024) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_purchase_in ADD CONSTRAINT pk_erp_purchase_in PRIMARY KEY (id);
CREATE INDEX idx_erp_purchase_in_01 ON erp_purchase_in (supplier_id);
CREATE INDEX idx_erp_purchase_in_02 ON erp_purchase_in (in_time);
CREATE INDEX idx_erp_purchase_in_03 ON erp_purchase_in (creator);
CREATE INDEX idx_erp_purchase_in_04 ON erp_purchase_in (account_id);
CREATE INDEX idx_erp_purchase_in_05 ON erp_purchase_in (order_id);
CREATE INDEX idx_erp_purchase_in_06 ON erp_purchase_in (status, payment_price, total_price);
CREATE INDEX idx_erp_purchase_in_07 ON erp_purchase_in (status, in_time, total_price);
CREATE UNIQUE INDEX uk_erp_purchase_in_01 ON erp_purchase_in (no) WHERE deleted = 0;
COMMENT ON TABLE erp_purchase_in IS '采购入库主表';

-- ----------------------------
-- erp_purchase_in_items（采购入库明细）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_purchase_in_items_seq START 1;
CREATE TABLE erp_purchase_in_items (
  id int8 NOT NULL,
  in_id int8 NOT NULL,
  order_item_id int8 NOT NULL,
  warehouse_id int8 NOT NULL,
  product_id int8 NOT NULL,
  product_unit_id int8 NOT NULL,
  product_price numeric(24,6) NOT NULL DEFAULT 0,
  count numeric(24,6) NOT NULL,
  total_price numeric(24,6) NOT NULL DEFAULT 0,
  tax_percent numeric(24,6) NULL,
  tax_price numeric(24,6) NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_purchase_in_items ADD CONSTRAINT pk_erp_purchase_in_items PRIMARY KEY (id);
CREATE INDEX idx_erp_purchase_in_items_01 ON erp_purchase_in_items (in_id);
CREATE INDEX idx_erp_purchase_in_items_02 ON erp_purchase_in_items (order_item_id);
CREATE INDEX idx_erp_purchase_in_items_03 ON erp_purchase_in_items (warehouse_id);
CREATE INDEX idx_erp_purchase_in_items_04 ON erp_purchase_in_items (product_id);
COMMENT ON TABLE erp_purchase_in_items IS '采购入库明细';

-- ----------------------------
-- erp_purchase_return（采购退货主表）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_purchase_return_seq START 1;
CREATE TABLE erp_purchase_return (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  status int2 NOT NULL DEFAULT 10,
  supplier_id int8 NOT NULL,
  account_id int8 NOT NULL,
  return_time timestamp NOT NULL,
  order_id int8 NOT NULL,
  order_no varchar(64) NOT NULL,
  total_count numeric(24,6) NOT NULL DEFAULT 0,
  total_price numeric(24,6) NOT NULL DEFAULT 0,
  refund_price numeric(24,6) NOT NULL DEFAULT 0,
  total_product_price numeric(24,6) NOT NULL DEFAULT 0,
  total_tax_price numeric(24,6) NOT NULL DEFAULT 0,
  discount_percent numeric(24,6) NOT NULL DEFAULT 0,
  discount_price numeric(24,6) NOT NULL DEFAULT 0,
  other_price numeric(24,6) NULL,
  file_url varchar(512) NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_purchase_return ADD CONSTRAINT pk_erp_purchase_return PRIMARY KEY (id);
CREATE INDEX idx_erp_purchase_return_01 ON erp_purchase_return (supplier_id);
CREATE INDEX idx_erp_purchase_return_02 ON erp_purchase_return (return_time);
CREATE INDEX idx_erp_purchase_return_03 ON erp_purchase_return (creator);
CREATE INDEX idx_erp_purchase_return_04 ON erp_purchase_return (account_id);
CREATE INDEX idx_erp_purchase_return_05 ON erp_purchase_return (order_id);
CREATE INDEX idx_erp_purchase_return_06 ON erp_purchase_return (status, refund_price, total_price);
CREATE INDEX idx_erp_purchase_return_07 ON erp_purchase_return (status, return_time, total_price);
CREATE UNIQUE INDEX uk_erp_purchase_return_01 ON erp_purchase_return (no) WHERE deleted = 0;
COMMENT ON TABLE erp_purchase_return IS '采购退货主表';

-- ----------------------------
-- erp_purchase_return_items（采购退货明细）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_purchase_return_items_seq START 1;
CREATE TABLE erp_purchase_return_items (
  id int8 NOT NULL,
  return_id int8 NOT NULL,
  order_item_id int8 NOT NULL,
  warehouse_id int8 NOT NULL,
  product_id int8 NOT NULL,
  product_unit_id int8 NOT NULL,
  product_price numeric(24,6) NOT NULL DEFAULT 0,
  count numeric(24,6) NOT NULL,
  total_price numeric(24,6) NOT NULL DEFAULT 0,
  tax_percent numeric(24,6) NULL,
  tax_price numeric(24,6) NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_purchase_return_items ADD CONSTRAINT pk_erp_purchase_return_items PRIMARY KEY (id);
CREATE INDEX idx_erp_purchase_return_items_01 ON erp_purchase_return_items (return_id);
CREATE INDEX idx_erp_purchase_return_items_02 ON erp_purchase_return_items (order_item_id);
CREATE INDEX idx_erp_purchase_return_items_03 ON erp_purchase_return_items (warehouse_id);
CREATE INDEX idx_erp_purchase_return_items_04 ON erp_purchase_return_items (product_id);
COMMENT ON TABLE erp_purchase_return_items IS '采购退货明细';

-- ----------------------------
-- erp_customer（客户）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_customer_seq START 1;
CREATE TABLE erp_customer (
  id int8 NOT NULL,
  name varchar(255) NULL,
  contact varchar(255) NULL,
  mobile varchar(20) NULL,
  telephone varchar(50) NULL,
  email varchar(100) NULL,
  fax varchar(50) NULL,
  remark varchar(500) NULL,
  status int2 NULL,
  sort int4 NULL,
  tax_no varchar(50) NULL,
  tax_percent numeric(24,6) NULL,
  bank_name varchar(255) NULL,
  bank_account varchar(64) NULL,
  bank_address varchar(255) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_customer ADD CONSTRAINT pk_erp_customer PRIMARY KEY (id);
CREATE INDEX idx_erp_customer_01 ON erp_customer (mobile);
CREATE INDEX idx_erp_customer_02 ON erp_customer (telephone);
CREATE INDEX idx_erp_customer_03 ON erp_customer (status);
COMMENT ON TABLE erp_customer IS '客户';

-- ----------------------------
-- erp_sale_order（销售订单）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_sale_order_seq START 1;
CREATE TABLE erp_sale_order (
  id int8 NOT NULL,
  no varchar(64) NULL,
  status int2 NULL,
  customer_id int8 NULL,
  account_id int8 NULL,
  sale_user_id int8 NULL,
  order_time timestamp NULL,
  total_count numeric(24,6) NULL,
  total_price numeric(24,6) NULL,
  total_product_price numeric(24,6) NULL,
  total_tax_price numeric(24,6) NULL,
  discount_percent numeric(24,6) NULL,
  discount_price numeric(24,6) NULL,
  deposit_price numeric(24,6) NULL,
  file_url varchar(512) NULL,
  remark varchar(500) NULL,
  out_count numeric(24,6) NULL,
  return_count numeric(24,6) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_sale_order ADD CONSTRAINT pk_erp_sale_order PRIMARY KEY (id);
CREATE INDEX idx_erp_sale_order_01 ON erp_sale_order (customer_id);
CREATE INDEX idx_erp_sale_order_02 ON erp_sale_order (order_time);
CREATE INDEX idx_erp_sale_order_03 ON erp_sale_order (status);
CREATE INDEX idx_erp_sale_order_04 ON erp_sale_order (creator);
CREATE UNIQUE INDEX uk_erp_sale_order_01 ON erp_sale_order (no) WHERE deleted = 0;
COMMENT ON TABLE erp_sale_order IS '销售订单';

-- ----------------------------
-- erp_sale_order_items（销售订单项）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_sale_order_items_seq START 1;
CREATE TABLE erp_sale_order_items (
  id int8 NOT NULL,
  order_id int8 NULL,
  product_id int8 NULL,
  product_unit_id int8 NULL,
  product_price numeric(24,6) NULL,
  count numeric(24,6) NULL,
  total_price numeric(24,6) NULL,
  tax_percent numeric(24,6) NULL,
  tax_price numeric(24,6) NULL,
  remark varchar(500) NULL,
  out_count numeric(24,6) NULL,
  return_count numeric(24,6) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_sale_order_items ADD CONSTRAINT pk_erp_sale_order_items PRIMARY KEY (id);
CREATE INDEX idx_erp_sale_order_items_01 ON erp_sale_order_items (product_id);
CREATE INDEX idx_erp_sale_order_items_02 ON erp_sale_order_items (order_id, product_id);
COMMENT ON TABLE erp_sale_order_items IS '销售订单项';

-- ----------------------------
-- erp_sale_out（销售出库）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_sale_out_seq START 1;
CREATE TABLE erp_sale_out (
  id int8 NOT NULL,
  no varchar(64) NULL,
  status int2 NULL,
  customer_id int8 NULL,
  account_id int8 NOT NULL,
  sale_user_id int8 NULL,
  out_time timestamp NULL,
  order_id int8 NULL,
  order_no varchar(64) NULL,
  total_count numeric(24,6) NULL,
  total_price numeric(24,6) NULL,
  receipt_price numeric(24,6) NULL,
  total_product_price numeric(24,6) NULL,
  total_tax_price numeric(24,6) NULL,
  discount_percent numeric(24,6) NULL,
  discount_price numeric(24,6) NULL,
  other_price numeric(24,6) NULL,
  file_url varchar(512) NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_sale_out ADD CONSTRAINT pk_erp_sale_out PRIMARY KEY (id);
CREATE INDEX idx_erp_sale_out_01 ON erp_sale_out (customer_id);
CREATE INDEX idx_erp_sale_out_02 ON erp_sale_out (out_time);
CREATE INDEX idx_erp_sale_out_03 ON erp_sale_out (creator);
CREATE INDEX idx_erp_sale_out_04 ON erp_sale_out (account_id);
CREATE INDEX idx_erp_sale_out_05 ON erp_sale_out (order_id);
CREATE INDEX idx_erp_sale_out_06 ON erp_sale_out (status, out_time, total_price);
CREATE UNIQUE INDEX uk_erp_sale_out_01 ON erp_sale_out (no) WHERE deleted = 0;
COMMENT ON TABLE erp_sale_out IS '销售出库';

-- ----------------------------
-- erp_sale_out_items（销售出库项）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_sale_out_items_seq START 1;
CREATE TABLE erp_sale_out_items (
  id int8 NOT NULL,
  out_id int8 NULL,
  order_item_id int8 NULL,
  warehouse_id int8 NULL,
  product_id int8 NULL,
  product_unit_id int8 NULL,
  product_price numeric(24,6) NULL,
  count numeric(24,6) NULL,
  total_price numeric(24,6) NULL,
  tax_percent numeric(24,6) NULL,
  tax_price numeric(24,6) NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_sale_out_items ADD CONSTRAINT pk_erp_sale_out_items PRIMARY KEY (id);
CREATE INDEX idx_erp_sale_out_items_01 ON erp_sale_out_items (order_item_id);
CREATE INDEX idx_erp_sale_out_items_02 ON erp_sale_out_items (warehouse_id);
CREATE INDEX idx_erp_sale_out_items_03 ON erp_sale_out_items (product_id);
CREATE INDEX idx_erp_sale_out_items_04 ON erp_sale_out_items (out_id, order_item_id);
COMMENT ON TABLE erp_sale_out_items IS '销售出库项';

-- ----------------------------
-- erp_sale_return（销售退货）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_sale_return_seq START 1;
CREATE TABLE erp_sale_return (
  id int8 NOT NULL,
  no varchar(64) NULL,
  status int2 NULL,
  customer_id int8 NULL,
  account_id int8 NOT NULL,
  sale_user_id int8 NULL,
  return_time timestamp NULL,
  order_id int8 NULL,
  order_no varchar(64) NULL,
  total_count numeric(24,6) NULL,
  total_price numeric(24,6) NULL,
  refund_price numeric(24,6) NULL,
  total_product_price numeric(24,6) NULL,
  total_tax_price numeric(24,6) NULL,
  discount_percent numeric(24,6) NULL,
  discount_price numeric(24,6) NULL,
  other_price numeric(24,6) NULL,
  file_url varchar(512) NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_sale_return ADD CONSTRAINT pk_erp_sale_return PRIMARY KEY (id);
CREATE INDEX idx_erp_sale_return_01 ON erp_sale_return (customer_id);
CREATE INDEX idx_erp_sale_return_02 ON erp_sale_return (return_time);
CREATE INDEX idx_erp_sale_return_03 ON erp_sale_return (creator);
CREATE INDEX idx_erp_sale_return_04 ON erp_sale_return (account_id);
CREATE INDEX idx_erp_sale_return_05 ON erp_sale_return (order_id);
CREATE INDEX idx_erp_sale_return_06 ON erp_sale_return (status, return_time, total_price);
CREATE UNIQUE INDEX uk_erp_sale_return_01 ON erp_sale_return (no) WHERE deleted = 0;
COMMENT ON TABLE erp_sale_return IS '销售退货';

-- ----------------------------
-- erp_sale_return_items（销售退货项）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_sale_return_items_seq START 1;
CREATE TABLE erp_sale_return_items (
  id int8 NOT NULL,
  return_id int8 NULL,
  order_item_id int8 NULL,
  warehouse_id int8 NULL,
  product_id int8 NULL,
  product_unit_id int8 NULL,
  product_price numeric(24,6) NULL,
  count numeric(24,6) NULL,
  total_price numeric(24,6) NULL,
  tax_percent numeric(24,6) NULL,
  tax_price numeric(24,6) NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_sale_return_items ADD CONSTRAINT pk_erp_sale_return_items PRIMARY KEY (id);
CREATE INDEX idx_erp_sale_return_items_01 ON erp_sale_return_items (order_item_id);
CREATE INDEX idx_erp_sale_return_items_02 ON erp_sale_return_items (warehouse_id);
CREATE INDEX idx_erp_sale_return_items_03 ON erp_sale_return_items (product_id);
CREATE INDEX idx_erp_sale_return_items_04 ON erp_sale_return_items (return_id, order_item_id);
COMMENT ON TABLE erp_sale_return_items IS '销售退货项';

-- ----------------------------
-- erp_warehouse（仓库信息）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_warehouse_seq START 1;
CREATE TABLE erp_warehouse (
  id int8 NOT NULL,
  name varchar(100) NOT NULL,
  address varchar(255) NULL,
  sort int8 NOT NULL,
  remark varchar(500) NULL,
  principal varchar(64) NULL,
  warehouse_price numeric(24,6) NULL,
  truckage_price numeric(24,6) NULL,
  status int2 NOT NULL,
  default_status bool NOT NULL DEFAULT false,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_warehouse ADD CONSTRAINT pk_erp_warehouse PRIMARY KEY (id);
CREATE INDEX idx_erp_warehouse_01 ON erp_warehouse (status);
CREATE INDEX idx_erp_warehouse_02 ON erp_warehouse (default_status);
CREATE INDEX idx_erp_warehouse_03 ON erp_warehouse (name);
COMMENT ON TABLE erp_warehouse IS '仓库信息';

-- ----------------------------
-- erp_stock（产品库存）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_stock_seq START 1;
CREATE TABLE erp_stock (
  id int8 NOT NULL,
  product_id int8 NOT NULL,
  warehouse_id int8 NOT NULL,
  count numeric(24,6) NOT NULL DEFAULT 0,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_stock ADD CONSTRAINT pk_erp_stock PRIMARY KEY (id);
CREATE INDEX idx_erp_stock_01 ON erp_stock (product_id);
CREATE INDEX idx_erp_stock_02 ON erp_stock (warehouse_id);
CREATE UNIQUE INDEX uk_erp_stock_01 ON erp_stock (product_id, warehouse_id) WHERE deleted = 0;
COMMENT ON TABLE erp_stock IS '产品库存';

-- ----------------------------
-- erp_stock_record（产品库存明细）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_stock_record_seq START 1;
CREATE TABLE erp_stock_record (
  id int8 NOT NULL,
  product_id int8 NOT NULL,
  warehouse_id int8 NOT NULL,
  count numeric(24,6) NOT NULL,
  total_count numeric(24,6) NOT NULL,
  biz_type int2 NOT NULL,
  biz_id int8 NOT NULL,
  biz_item_id int8 NOT NULL,
  biz_no varchar(64) NOT NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_stock_record ADD CONSTRAINT pk_erp_stock_record PRIMARY KEY (id);
CREATE INDEX idx_erp_stock_record_01 ON erp_stock_record (product_id, warehouse_id);
CREATE INDEX idx_erp_stock_record_02 ON erp_stock_record (biz_type);
CREATE INDEX idx_erp_stock_record_03 ON erp_stock_record (biz_no);
CREATE INDEX idx_erp_stock_record_04 ON erp_stock_record (create_time);
COMMENT ON TABLE erp_stock_record IS '产品库存明细';

-- ----------------------------
-- erp_stock_in（其它入库单）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_stock_in_seq START 1;
CREATE TABLE erp_stock_in (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  supplier_id int8 NULL,
  in_time timestamp NOT NULL,
  total_count numeric(24,6) NOT NULL DEFAULT 0,
  total_price numeric(24,6) NOT NULL DEFAULT 0,
  status int2 NOT NULL DEFAULT 10,
  remark varchar(500) NULL,
  file_url varchar(512) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_stock_in ADD CONSTRAINT pk_erp_stock_in PRIMARY KEY (id);
CREATE INDEX idx_erp_stock_in_01 ON erp_stock_in (supplier_id);
CREATE INDEX idx_erp_stock_in_02 ON erp_stock_in (in_time);
CREATE INDEX idx_erp_stock_in_03 ON erp_stock_in (status);
CREATE INDEX idx_erp_stock_in_04 ON erp_stock_in (creator);
CREATE UNIQUE INDEX uk_erp_stock_in_01 ON erp_stock_in (no) WHERE deleted = 0;
COMMENT ON TABLE erp_stock_in IS '其它入库单';

-- ----------------------------
-- erp_stock_in_item（其它入库单项）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_stock_in_item_seq START 1;
CREATE TABLE erp_stock_in_item (
  id int8 NOT NULL,
  in_id int8 NOT NULL,
  warehouse_id int8 NOT NULL,
  product_id int8 NOT NULL,
  product_unit_id int8 NOT NULL,
  product_price numeric(24,6) NULL,
  count numeric(24,6) NOT NULL,
  total_price numeric(24,6) NOT NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_stock_in_item ADD CONSTRAINT pk_erp_stock_in_item PRIMARY KEY (id);
CREATE INDEX idx_erp_stock_in_item_01 ON erp_stock_in_item (in_id);
CREATE INDEX idx_erp_stock_in_item_02 ON erp_stock_in_item (warehouse_id);
CREATE INDEX idx_erp_stock_in_item_03 ON erp_stock_in_item (product_id);
COMMENT ON TABLE erp_stock_in_item IS '其它入库单项';

-- ----------------------------
-- erp_stock_out（其它出库单）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_stock_out_seq START 1;
CREATE TABLE erp_stock_out (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  customer_id int8 NULL,
  out_time timestamp NOT NULL,
  total_count numeric(24,6) NOT NULL DEFAULT 0,
  total_price numeric(24,6) NOT NULL DEFAULT 0,
  status int2 NOT NULL DEFAULT 10,
  remark varchar(500) NULL,
  file_url varchar(512) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_stock_out ADD CONSTRAINT pk_erp_stock_out PRIMARY KEY (id);
CREATE INDEX idx_erp_stock_out_01 ON erp_stock_out (customer_id);
CREATE INDEX idx_erp_stock_out_02 ON erp_stock_out (out_time);
CREATE INDEX idx_erp_stock_out_03 ON erp_stock_out (status);
CREATE INDEX idx_erp_stock_out_04 ON erp_stock_out (creator);
CREATE UNIQUE INDEX uk_erp_stock_out_01 ON erp_stock_out (no) WHERE deleted = 0;
COMMENT ON TABLE erp_stock_out IS '其它出库单';

-- ----------------------------
-- erp_stock_out_item（其它出库单项）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_stock_out_item_seq START 1;
CREATE TABLE erp_stock_out_item (
  id int8 NOT NULL,
  out_id int8 NOT NULL,
  warehouse_id int8 NOT NULL,
  product_id int8 NOT NULL,
  product_unit_id int8 NOT NULL,
  product_price numeric(24,6) NULL,
  count numeric(24,6) NOT NULL,
  total_price numeric(24,6) NOT NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_stock_out_item ADD CONSTRAINT pk_erp_stock_out_item PRIMARY KEY (id);
CREATE INDEX idx_erp_stock_out_item_01 ON erp_stock_out_item (out_id);
CREATE INDEX idx_erp_stock_out_item_02 ON erp_stock_out_item (warehouse_id);
CREATE INDEX idx_erp_stock_out_item_03 ON erp_stock_out_item (product_id);
COMMENT ON TABLE erp_stock_out_item IS '其它出库单项';

-- ----------------------------
-- erp_stock_move（库存调拨单）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_stock_move_seq START 1;
CREATE TABLE erp_stock_move (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  move_time timestamp NOT NULL,
  total_count numeric(24,6) NOT NULL DEFAULT 0,
  total_price numeric(24,6) NOT NULL DEFAULT 0,
  status int2 NOT NULL DEFAULT 10,
  remark varchar(500) NULL,
  file_url varchar(512) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_stock_move ADD CONSTRAINT pk_erp_stock_move PRIMARY KEY (id);
CREATE INDEX idx_erp_stock_move_01 ON erp_stock_move (move_time);
CREATE INDEX idx_erp_stock_move_02 ON erp_stock_move (status);
CREATE INDEX idx_erp_stock_move_03 ON erp_stock_move (creator);
CREATE UNIQUE INDEX uk_erp_stock_move_01 ON erp_stock_move (no) WHERE deleted = 0;
COMMENT ON TABLE erp_stock_move IS '库存调拨单';

-- ----------------------------
-- erp_stock_move_item（库存调拨单项）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_stock_move_item_seq START 1;
CREATE TABLE erp_stock_move_item (
  id int8 NOT NULL,
  move_id int8 NOT NULL,
  from_warehouse_id int8 NOT NULL,
  to_warehouse_id int8 NOT NULL,
  product_id int8 NOT NULL,
  product_unit_id int8 NOT NULL,
  product_price numeric(24,6) NULL,
  count numeric(24,6) NOT NULL,
  total_price numeric(24,6) NOT NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_stock_move_item ADD CONSTRAINT pk_erp_stock_move_item PRIMARY KEY (id);
CREATE INDEX idx_erp_stock_move_item_01 ON erp_stock_move_item (move_id);
CREATE INDEX idx_erp_stock_move_item_02 ON erp_stock_move_item (from_warehouse_id);
CREATE INDEX idx_erp_stock_move_item_03 ON erp_stock_move_item (product_id);
CREATE INDEX idx_erp_stock_move_item_04 ON erp_stock_move_item (to_warehouse_id);
COMMENT ON TABLE erp_stock_move_item IS '库存调拨单项';

-- ----------------------------
-- erp_stock_check（库存盘点单）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_stock_check_seq START 1;
CREATE TABLE erp_stock_check (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  check_time timestamp NOT NULL,
  total_count numeric(24,6) NOT NULL DEFAULT 0,
  total_price numeric(24,6) NOT NULL DEFAULT 0,
  status int2 NOT NULL DEFAULT 10,
  remark varchar(500) NULL,
  file_url varchar(512) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_stock_check ADD CONSTRAINT pk_erp_stock_check PRIMARY KEY (id);
CREATE INDEX idx_erp_stock_check_01 ON erp_stock_check (check_time);
CREATE INDEX idx_erp_stock_check_02 ON erp_stock_check (status);
CREATE INDEX idx_erp_stock_check_03 ON erp_stock_check (creator);
CREATE UNIQUE INDEX uk_erp_stock_check_01 ON erp_stock_check (no) WHERE deleted = 0;
COMMENT ON TABLE erp_stock_check IS '库存盘点单';

-- ----------------------------
-- erp_stock_check_item（库存盘点单项）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_stock_check_item_seq START 1;
CREATE TABLE erp_stock_check_item (
  id int8 NOT NULL,
  check_id int8 NOT NULL,
  warehouse_id int8 NOT NULL,
  product_id int8 NOT NULL,
  product_unit_id int8 NOT NULL,
  product_price numeric(24,6) NULL,
  stock_count numeric(24,6) NOT NULL,
  actual_count numeric(24,6) NOT NULL,
  count numeric(24,6) NOT NULL,
  total_price numeric(24,6) NOT NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_stock_check_item ADD CONSTRAINT pk_erp_stock_check_item PRIMARY KEY (id);
CREATE INDEX idx_erp_stock_check_item_01 ON erp_stock_check_item (check_id);
CREATE INDEX idx_erp_stock_check_item_02 ON erp_stock_check_item (warehouse_id);
CREATE INDEX idx_erp_stock_check_item_03 ON erp_stock_check_item (product_id);
COMMENT ON TABLE erp_stock_check_item IS '库存盘点单项';

-- ----------------------------
-- erp_account（结算账户）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_account_seq START 1;
CREATE TABLE erp_account (
  id int8 NOT NULL,
  name varchar(64) NOT NULL,
  no varchar(64) NULL,
  remark varchar(500) NULL,
  status int2 NOT NULL,
  sort int4 NOT NULL,
  default_status bool NULL DEFAULT false,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_account ADD CONSTRAINT pk_erp_account PRIMARY KEY (id);
CREATE INDEX idx_erp_account_01 ON erp_account (status);
CREATE INDEX idx_erp_account_02 ON erp_account (default_status);
CREATE INDEX idx_erp_account_03 ON erp_account (remark);
COMMENT ON TABLE erp_account IS '结算账户';

-- ----------------------------
-- erp_finance_payment（付款单）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_finance_payment_seq START 1;
CREATE TABLE erp_finance_payment (
  id int8 NOT NULL,
  no varchar(32) NOT NULL,
  status int2 NOT NULL,
  payment_time timestamp NOT NULL,
  finance_user_id int8 NULL,
  supplier_id int8 NOT NULL,
  account_id int8 NOT NULL,
  total_price numeric(24,6) NULL,
  discount_price numeric(24,6) NOT NULL,
  payment_price numeric(24,6) NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_finance_payment ADD CONSTRAINT pk_erp_finance_payment PRIMARY KEY (id);
CREATE INDEX idx_erp_finance_payment_01 ON erp_finance_payment (payment_time);
CREATE INDEX idx_erp_finance_payment_02 ON erp_finance_payment (supplier_id);
CREATE INDEX idx_erp_finance_payment_03 ON erp_finance_payment (creator);
CREATE INDEX idx_erp_finance_payment_04 ON erp_finance_payment (finance_user_id);
CREATE INDEX idx_erp_finance_payment_05 ON erp_finance_payment (account_id);
CREATE INDEX idx_erp_finance_payment_06 ON erp_finance_payment (status);
CREATE UNIQUE INDEX uk_erp_finance_payment_01 ON erp_finance_payment (no) WHERE deleted = 0;
COMMENT ON TABLE erp_finance_payment IS '付款单';

-- ----------------------------
-- erp_finance_payment_item（付款项）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_finance_payment_item_seq START 1;
CREATE TABLE erp_finance_payment_item (
  id int8 NOT NULL,
  payment_id int8 NOT NULL,
  biz_type int2 NOT NULL,
  biz_id int8 NOT NULL,
  biz_no varchar(64) NOT NULL,
  total_price numeric(24,6) NULL,
  paid_price numeric(24,6) NOT NULL,
  payment_price numeric(24,6) NOT NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_finance_payment_item ADD CONSTRAINT pk_erp_finance_payment_item PRIMARY KEY (id);
CREATE INDEX idx_erp_finance_payment_item_01 ON erp_finance_payment_item (biz_id, biz_type);
CREATE INDEX idx_erp_finance_payment_item_02 ON erp_finance_payment_item (biz_no);
CREATE INDEX idx_erp_finance_payment_item_03 ON erp_finance_payment_item (payment_id, biz_type, biz_id);
COMMENT ON TABLE erp_finance_payment_item IS '付款项';

-- ----------------------------
-- erp_finance_receipt（收款单）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_finance_receipt_seq START 1;
CREATE TABLE erp_finance_receipt (
  id int8 NOT NULL,
  no varchar(32) NOT NULL,
  status int2 NOT NULL,
  receipt_time timestamp NOT NULL,
  finance_user_id int8 NULL,
  customer_id int8 NOT NULL,
  account_id int8 NOT NULL,
  total_price numeric(24,6) NULL,
  discount_price numeric(24,6) NOT NULL,
  receipt_price numeric(24,6) NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_finance_receipt ADD CONSTRAINT pk_erp_finance_receipt PRIMARY KEY (id);
CREATE INDEX idx_erp_finance_receipt_01 ON erp_finance_receipt (receipt_time);
CREATE INDEX idx_erp_finance_receipt_02 ON erp_finance_receipt (customer_id);
CREATE INDEX idx_erp_finance_receipt_03 ON erp_finance_receipt (creator);
CREATE INDEX idx_erp_finance_receipt_04 ON erp_finance_receipt (finance_user_id);
CREATE INDEX idx_erp_finance_receipt_05 ON erp_finance_receipt (account_id);
CREATE INDEX idx_erp_finance_receipt_06 ON erp_finance_receipt (status);
CREATE UNIQUE INDEX uk_erp_finance_receipt_01 ON erp_finance_receipt (no) WHERE deleted = 0;
COMMENT ON TABLE erp_finance_receipt IS '收款单';

-- ----------------------------
-- erp_finance_receipt_item（收款项）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_finance_receipt_item_seq START 1;
CREATE TABLE erp_finance_receipt_item (
  id int8 NOT NULL,
  receipt_id int8 NOT NULL,
  biz_type int2 NOT NULL,
  biz_id int8 NOT NULL,
  biz_no varchar(64) NOT NULL,
  total_price numeric(24,6) NULL,
  receipted_price numeric(24,6) NOT NULL,
  receipt_price numeric(24,6) NOT NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_finance_receipt_item ADD CONSTRAINT pk_erp_finance_receipt_item PRIMARY KEY (id);
CREATE INDEX idx_erp_finance_receipt_item_01 ON erp_finance_receipt_item (biz_id, biz_type);
CREATE INDEX idx_erp_finance_receipt_item_02 ON erp_finance_receipt_item (biz_no);
CREATE INDEX idx_erp_finance_receipt_item_03 ON erp_finance_receipt_item (receipt_id, biz_type, biz_id);
COMMENT ON TABLE erp_finance_receipt_item IS '收款项';
