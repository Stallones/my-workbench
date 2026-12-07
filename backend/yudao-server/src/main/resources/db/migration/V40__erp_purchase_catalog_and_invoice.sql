-- =============================================================================
-- V40: 采购管理优化（公用供应商 + 采购清单 + 采购订单票税 + 入库收票跟踪）
--
-- 依据：ERP 采购管理优化任务书（公用供应商归位 + 采购清单主子表 +
--       采购订单主子表 + 辅材票税跟踪）。
-- 幂等：新增列一律 ADD COLUMN IF NOT EXISTS，回填仅处理 NULL；
--       约束先 DROP IF EXISTS 再 ADD；表/序列/索引 IF NOT EXISTS。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. 公用供应商类型
-- ---------------------------------------------------------------------------
ALTER TABLE erp_supplier ADD COLUMN IF NOT EXISTS supplier_type varchar(16);
UPDATE erp_supplier SET supplier_type = 'BOTH' WHERE supplier_type IS NULL;
ALTER TABLE erp_supplier ALTER COLUMN supplier_type SET DEFAULT 'BOTH';
ALTER TABLE erp_supplier ALTER COLUMN supplier_type SET NOT NULL;
ALTER TABLE erp_supplier DROP CONSTRAINT IF EXISTS chk_erp_supplier_type;
ALTER TABLE erp_supplier ADD CONSTRAINT chk_erp_supplier_type
  CHECK (supplier_type IN ('MATERIAL', 'MACHINE', 'BOTH'));
CREATE INDEX IF NOT EXISTS idx_erp_supplier_type
  ON erp_supplier (supplier_type, status) WHERE deleted = 0;

COMMENT ON COLUMN erp_supplier.supplier_type
  IS '供应商类型：MATERIAL 材料商 / MACHINE 机械租赁商 / BOTH 综合';

-- ---------------------------------------------------------------------------
-- 2. 公司级采购清单
-- ---------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS erp_purchase_catalog_seq START 1;
CREATE TABLE IF NOT EXISTS erp_purchase_catalog (
  id int8 NOT NULL,
  code varchar(64) NOT NULL,
  category varchar(32) NOT NULL DEFAULT 'OTHER',
  name varchar(255) NOT NULL,
  spec varchar(128) NOT NULL DEFAULT '',
  unit varchar(32) NOT NULL,
  supplier_id int8 NOT NULL,
  ref_unit_price numeric(24,6) NOT NULL DEFAULT 0,
  default_invoice_type varchar(16) NOT NULL DEFAULT 'NONE',
  default_tax_percent numeric(10,4) NOT NULL DEFAULT 0,
  cumulative_count numeric(24,6) NOT NULL DEFAULT 0,
  cumulative_amount numeric(24,6) NOT NULL DEFAULT 0,
  last_purchase_date date,
  source_type varchar(16) NOT NULL DEFAULT 'MANUAL',
  status int2 NOT NULL DEFAULT 0,
  remark varchar(500) NULL DEFAULT '',
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_purchase_catalog DROP CONSTRAINT IF EXISTS pk_erp_purchase_catalog;
ALTER TABLE erp_purchase_catalog ADD CONSTRAINT pk_erp_purchase_catalog PRIMARY KEY (id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_purchase_catalog_supplier_item
  ON erp_purchase_catalog (supplier_id, name, spec, unit) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_purchase_catalog_supplier
  ON erp_purchase_catalog (supplier_id) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_purchase_catalog_name
  ON erp_purchase_catalog (name) WHERE deleted = 0;
ALTER TABLE erp_purchase_catalog DROP CONSTRAINT IF EXISTS chk_erp_purchase_catalog_price;
ALTER TABLE erp_purchase_catalog ADD CONSTRAINT chk_erp_purchase_catalog_price
  CHECK (ref_unit_price >= 0 AND cumulative_count >= 0 AND cumulative_amount >= 0);
ALTER TABLE erp_purchase_catalog DROP CONSTRAINT IF EXISTS chk_erp_purchase_catalog_tax;
ALTER TABLE erp_purchase_catalog ADD CONSTRAINT chk_erp_purchase_catalog_tax
  CHECK (default_tax_percent >= 0 AND default_tax_percent <= 100);
ALTER TABLE erp_purchase_catalog DROP CONSTRAINT IF EXISTS chk_erp_purchase_catalog_invoice;
ALTER TABLE erp_purchase_catalog ADD CONSTRAINT chk_erp_purchase_catalog_invoice
  CHECK (default_invoice_type IN ('NONE', 'NORMAL', 'SPECIAL'));
ALTER TABLE erp_purchase_catalog DROP CONSTRAINT IF EXISTS chk_erp_purchase_catalog_source;
ALTER TABLE erp_purchase_catalog ADD CONSTRAINT chk_erp_purchase_catalog_source
  CHECK (source_type IN ('MANUAL', 'ORDER_AUTO'));
ALTER TABLE erp_purchase_catalog DROP CONSTRAINT IF EXISTS chk_erp_purchase_catalog_status;
ALTER TABLE erp_purchase_catalog ADD CONSTRAINT chk_erp_purchase_catalog_status
  CHECK (status IN (0, 1));
COMMENT ON TABLE erp_purchase_catalog IS '公司级采购清单：供应商辅材历史价与默认票税';

-- ---------------------------------------------------------------------------
-- 3. 采购订单票税与明细分类/规格
-- ---------------------------------------------------------------------------
ALTER TABLE erp_purchase_order ADD COLUMN IF NOT EXISTS invoice_type varchar(16);
UPDATE erp_purchase_order SET invoice_type = 'NONE' WHERE invoice_type IS NULL;
ALTER TABLE erp_purchase_order ALTER COLUMN invoice_type SET DEFAULT 'NONE';
ALTER TABLE erp_purchase_order ALTER COLUMN invoice_type SET NOT NULL;

ALTER TABLE erp_purchase_order ADD COLUMN IF NOT EXISTS default_tax_percent numeric(10,4);
UPDATE erp_purchase_order SET default_tax_percent = 0 WHERE default_tax_percent IS NULL;
ALTER TABLE erp_purchase_order ALTER COLUMN default_tax_percent SET DEFAULT 0;
ALTER TABLE erp_purchase_order ALTER COLUMN default_tax_percent SET NOT NULL;

ALTER TABLE erp_purchase_order DROP CONSTRAINT IF EXISTS chk_erp_purchase_order_invoice;
ALTER TABLE erp_purchase_order ADD CONSTRAINT chk_erp_purchase_order_invoice
  CHECK (invoice_type IN ('NONE', 'NORMAL', 'SPECIAL'));
ALTER TABLE erp_purchase_order DROP CONSTRAINT IF EXISTS chk_erp_purchase_order_tax;
ALTER TABLE erp_purchase_order ADD CONSTRAINT chk_erp_purchase_order_tax
  CHECK (default_tax_percent >= 0 AND default_tax_percent <= 100);

ALTER TABLE erp_purchase_order_items ADD COLUMN IF NOT EXISTS catalog_id int8;
ALTER TABLE erp_purchase_order_items ADD COLUMN IF NOT EXISTS category varchar(32);
UPDATE erp_purchase_order_items SET category = 'OTHER' WHERE category IS NULL;
ALTER TABLE erp_purchase_order_items ALTER COLUMN category SET DEFAULT 'OTHER';
ALTER TABLE erp_purchase_order_items ALTER COLUMN category SET NOT NULL;

ALTER TABLE erp_purchase_order_items ADD COLUMN IF NOT EXISTS spec varchar(128);
UPDATE erp_purchase_order_items SET spec = '' WHERE spec IS NULL;
ALTER TABLE erp_purchase_order_items ALTER COLUMN spec SET DEFAULT '';
ALTER TABLE erp_purchase_order_items ALTER COLUMN spec SET NOT NULL;

CREATE INDEX IF NOT EXISTS idx_erp_purchase_order_items_catalog
  ON erp_purchase_order_items (catalog_id) WHERE deleted = 0;

COMMENT ON COLUMN erp_purchase_order.invoice_type IS '发票类型：NONE 无票/收据 / NORMAL 普票 / SPECIAL 专票';
COMMENT ON COLUMN erp_purchase_order.default_tax_percent IS '默认税率（%），明细未填时回退';
COMMENT ON COLUMN erp_purchase_order_items.catalog_id IS '采购清单编号，可空以兼容历史数据';

-- ---------------------------------------------------------------------------
-- 4. 采购入库票税与收票跟踪
-- ---------------------------------------------------------------------------
ALTER TABLE erp_purchase_in ADD COLUMN IF NOT EXISTS invoice_type varchar(16);
UPDATE erp_purchase_in SET invoice_type = 'NONE' WHERE invoice_type IS NULL;
ALTER TABLE erp_purchase_in ALTER COLUMN invoice_type SET DEFAULT 'NONE';
ALTER TABLE erp_purchase_in ALTER COLUMN invoice_type SET NOT NULL;

ALTER TABLE erp_purchase_in ADD COLUMN IF NOT EXISTS invoice_status varchar(16);
UPDATE erp_purchase_in SET invoice_status = 'NOT_REQUIRED' WHERE invoice_status IS NULL;
ALTER TABLE erp_purchase_in ALTER COLUMN invoice_status SET DEFAULT 'NOT_REQUIRED';
ALTER TABLE erp_purchase_in ALTER COLUMN invoice_status SET NOT NULL;

ALTER TABLE erp_purchase_in ADD COLUMN IF NOT EXISTS invoice_no varchar(128);
UPDATE erp_purchase_in SET invoice_no = '' WHERE invoice_no IS NULL;
ALTER TABLE erp_purchase_in ALTER COLUMN invoice_no SET DEFAULT '';

ALTER TABLE erp_purchase_in ADD COLUMN IF NOT EXISTS invoice_date date;
ALTER TABLE erp_purchase_in ADD COLUMN IF NOT EXISTS invoice_file_url varchar(512);
UPDATE erp_purchase_in SET invoice_file_url = '' WHERE invoice_file_url IS NULL;
ALTER TABLE erp_purchase_in ALTER COLUMN invoice_file_url SET DEFAULT '';

ALTER TABLE erp_purchase_in DROP CONSTRAINT IF EXISTS chk_erp_purchase_in_invoice_type;
ALTER TABLE erp_purchase_in ADD CONSTRAINT chk_erp_purchase_in_invoice_type
  CHECK (invoice_type IN ('NONE', 'NORMAL', 'SPECIAL'));
ALTER TABLE erp_purchase_in DROP CONSTRAINT IF EXISTS chk_erp_purchase_in_invoice_status;
ALTER TABLE erp_purchase_in ADD CONSTRAINT chk_erp_purchase_in_invoice_status
  CHECK (invoice_status IN ('NOT_REQUIRED', 'UNRECEIVED', 'RECEIVED'));

COMMENT ON COLUMN erp_purchase_in.invoice_status
  IS '收票状态：NOT_REQUIRED 无需开票 / UNRECEIVED 待收票 / RECEIVED 已收票';

-- 历史入库单回填（不过滤 deleted，避免旧行触发 CHECK）
UPDATE erp_purchase_in SET invoice_type = 'NONE' WHERE invoice_type IS NULL;
UPDATE erp_purchase_in SET invoice_status = 'NOT_REQUIRED' WHERE invoice_status IS NULL;

-- ---------------------------------------------------------------------------
-- 5. 字典 761–763 / 3470–3478
-- ---------------------------------------------------------------------------
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time)
VALUES (761, '供应商类型', 'erp_supplier_type', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL),
       (762, '发票类型', 'erp_invoice_type', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL),
       (763, '收票状态', 'erp_invoice_status', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES
(3470, 1, '材料商', 'MATERIAL', 'erp_supplier_type', 0, 'processing', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3471, 2, '机械租赁商', 'MACHINE', 'erp_supplier_type', 0, 'warning', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3472, 3, '综合', 'BOTH', 'erp_supplier_type', 0, 'default', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3473, 1, '无票/收据', 'NONE', 'erp_invoice_type', 0, 'default', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3474, 2, '增值税普票', 'NORMAL', 'erp_invoice_type', 0, 'processing', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3475, 3, '增值税专票', 'SPECIAL', 'erp_invoice_type', 0, 'success', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3476, 1, '无需开票', 'NOT_REQUIRED', 'erp_invoice_status', 0, 'default', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3477, 2, '待收票', 'UNRECEIVED', 'erp_invoice_status', 0, 'warning', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
(3478, 3, '已收票', 'RECEIVED', 'erp_invoice_status', 0, 'success', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 6. 校验
-- ---------------------------------------------------------------------------
DO $$
DECLARE
  missing text;
BEGIN
  SELECT string_agg(v.name, ', ') INTO missing
  FROM (VALUES
    ('erp_purchase_catalog'),
    ('uk_erp_purchase_catalog_supplier_item'),
    ('idx_erp_purchase_catalog_supplier'),
    ('idx_erp_purchase_catalog_name'),
    ('chk_erp_supplier_type'),
    ('chk_erp_purchase_order_invoice'),
    ('chk_erp_purchase_order_tax'),
    ('chk_erp_purchase_in_invoice_type'),
    ('chk_erp_purchase_in_invoice_status')
  ) AS v(name)
  WHERE NOT EXISTS (
    SELECT 1 FROM information_schema.tables t
    WHERE t.table_schema = current_schema() AND t.table_name = v.name
  )
  AND NOT EXISTS (
    SELECT 1 FROM pg_indexes i
    WHERE i.schemaname = current_schema() AND i.indexname = v.name
  )
  AND NOT EXISTS (
    SELECT 1 FROM pg_constraint c
    WHERE c.conname = v.name
  );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V40 缺少对象: %', missing;
  END IF;

  SELECT string_agg(v.name, ', ') INTO missing
  FROM (VALUES
    ('erp_supplier.supplier_type'),
    ('erp_purchase_order.invoice_type'),
    ('erp_purchase_order.default_tax_percent'),
    ('erp_purchase_order_items.catalog_id'),
    ('erp_purchase_order_items.category'),
    ('erp_purchase_order_items.spec'),
    ('erp_purchase_in.invoice_type'),
    ('erp_purchase_in.invoice_status'),
    ('erp_purchase_in.invoice_no'),
    ('erp_purchase_in.invoice_date'),
    ('erp_purchase_in.invoice_file_url')
  ) AS v(name)
  WHERE NOT EXISTS (
    SELECT 1 FROM information_schema.columns c
    WHERE c.table_schema = current_schema()
      AND c.table_name = split_part(v.name, '.', 1)
      AND c.column_name = split_part(v.name, '.', 2)
  );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V40 缺少列: %', missing;
  END IF;

  SELECT string_agg(v.id::text, ', ') INTO missing
  FROM (VALUES (761), (762), (763)) AS v(id)
  WHERE NOT EXISTS (SELECT 1 FROM system_dict_type t WHERE t.id = v.id AND t.deleted = 0);
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V40 缺少字典类型: %', missing;
  END IF;

  SELECT string_agg(v.id::text, ', ') INTO missing
  FROM (VALUES (3470), (3471), (3472), (3473), (3474), (3475), (3476), (3477), (3478)) AS v(id)
  WHERE NOT EXISTS (SELECT 1 FROM system_dict_data d WHERE d.id = v.id AND d.deleted = 0);
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V40 缺少字典数据: %', missing;
  END IF;
END $$;

SELECT setval('system_dict_type_seq', COALESCE((SELECT MAX(id) FROM system_dict_type), 352), true);
SELECT setval('system_dict_data_seq', COALESCE((SELECT MAX(id) FROM system_dict_data), 1634), true);
