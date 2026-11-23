-- =============================================================================
-- V49: 库存与上下游全面解耦 erp_boq_item（1A / 2A / 3A）
--   1. 甲供入库 / 甲供退回 -> 全面对接计价清单（pricing_item_id / item_source='PRICING'）
--   2. 采购订单 / 采购入库 / 采购退货 -> 全面对接物料清单（catalog_id / item_source='CATALOG'）
--   3. 库存引擎（erp_stock / erp_stock_batch_item / erp_stock_record /
--      erp_stock_aux_consume_item / erp_engineering_consumption）升级为 (item_source, item_id) 维度
--   4. 重建库存对账视图；菜单 31630 改名为「物料清单」，隐藏旧菜单 31501（材料清单）
--   注：严禁改动 V1-V48，也不改动原始合同清单 erp_boq_item 的业务语义。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. 新增双来源维度字段并放开 boq_item_id 非空约束
-- ---------------------------------------------------------------------------
ALTER TABLE erp_stock ADD COLUMN IF NOT EXISTS item_source varchar(16);
ALTER TABLE erp_stock ADD COLUMN IF NOT EXISTS item_id int8;

ALTER TABLE erp_stock_batch_item ALTER COLUMN boq_item_id DROP NOT NULL;
ALTER TABLE erp_stock_batch_item ADD COLUMN IF NOT EXISTS item_source varchar(16);
ALTER TABLE erp_stock_batch_item ADD COLUMN IF NOT EXISTS item_id int8;
ALTER TABLE erp_stock_batch_item ADD COLUMN IF NOT EXISTS spec varchar(255) NOT NULL DEFAULT '';

ALTER TABLE erp_stock_record ADD COLUMN IF NOT EXISTS item_source varchar(16);
ALTER TABLE erp_stock_record ADD COLUMN IF NOT EXISTS item_id int8;
ALTER TABLE erp_stock_record ADD COLUMN IF NOT EXISTS item_code varchar(64);
ALTER TABLE erp_stock_record ADD COLUMN IF NOT EXISTS item_name varchar(255);

ALTER TABLE erp_stock_aux_consume_item ALTER COLUMN boq_item_id DROP NOT NULL;
ALTER TABLE erp_stock_aux_consume_item ADD COLUMN IF NOT EXISTS item_source varchar(16) NOT NULL DEFAULT 'CATALOG';
ALTER TABLE erp_stock_aux_consume_item ADD COLUMN IF NOT EXISTS item_id int8;
ALTER TABLE erp_stock_aux_consume_item ADD COLUMN IF NOT EXISTS catalog_id int8;

ALTER TABLE erp_engineering_consumption ALTER COLUMN boq_item_id DROP NOT NULL;
ALTER TABLE erp_engineering_consumption ADD COLUMN IF NOT EXISTS item_source varchar(16);
ALTER TABLE erp_engineering_consumption ADD COLUMN IF NOT EXISTS item_id int8;

ALTER TABLE erp_stock_in_item ADD COLUMN IF NOT EXISTS pricing_item_id int8;
ALTER TABLE erp_stock_in_item ADD COLUMN IF NOT EXISTS spec varchar(255) NOT NULL DEFAULT '';
ALTER TABLE erp_stock_in_item ADD COLUMN IF NOT EXISTS material varchar(64) NOT NULL DEFAULT '';
ALTER TABLE erp_stock_in_item ADD COLUMN IF NOT EXISTS category varchar(32) NOT NULL DEFAULT '';

ALTER TABLE erp_stock_out_item ADD COLUMN IF NOT EXISTS pricing_item_id int8;
ALTER TABLE erp_stock_out_item ADD COLUMN IF NOT EXISTS spec varchar(255) NOT NULL DEFAULT '';
ALTER TABLE erp_stock_out_item ADD COLUMN IF NOT EXISTS material varchar(64) NOT NULL DEFAULT '';
ALTER TABLE erp_stock_out_item ADD COLUMN IF NOT EXISTS category varchar(32) NOT NULL DEFAULT '';

ALTER TABLE erp_purchase_in_items ADD COLUMN IF NOT EXISTS catalog_id int8;
ALTER TABLE erp_purchase_in_items ADD COLUMN IF NOT EXISTS spec varchar(128) NOT NULL DEFAULT '';

ALTER TABLE erp_purchase_return_items ADD COLUMN IF NOT EXISTS catalog_id int8;
ALTER TABLE erp_purchase_return_items ADD COLUMN IF NOT EXISTS spec varchar(128) NOT NULL DEFAULT '';

-- ---------------------------------------------------------------------------
-- 2. 存量历史数据幂等迁移与回填
-- ---------------------------------------------------------------------------

-- 2.1 存量 OWNER_EXTRA（合同外甲供）迁移进 erp_pricing_item，确保历史甲供库存/流水可追溯至计价清单
INSERT INTO erp_pricing_item (
  id, project_id, contract_id, scope_type, spec_mode, boq_item_id, legacy_quota_id,
  code, category, name, material, material_grade, conn_method, dn, description,
  unit, quantity, unit_price, amount, measured_quantity, measured_amount,
  ext1, ext2, sort, status, remark, creator, create_time, updater, update_time, deleted
)
SELECT
  nextval('erp_pricing_item_seq'),
  b.project_id,
  COALESCE(b.contract_id, 0),
  'CONTRACT_OUT',
  'CUSTOM',
  b.id,
  NULL,
  COALESCE(NULLIF(TRIM(b.item_code), ''), 'QD-' || b.id),
  'OTHER',
  COALESCE(NULLIF(TRIM(b.item_name), ''), '合同外甲供'),
  '',
  '',
  '',
  '',
  COALESCE(NULLIF(TRIM(b.spec), ''), NULLIF(TRIM(b.item_name), ''), '合同外甲供'),
  COALESCE(NULLIF(TRIM(b.stock_unit), ''), NULLIF(TRIM(b.unit), ''), ''),
  GREATEST(COALESCE(b.quantity, 0), 0),
  GREATEST(COALESCE(b.unit_price, 0), 0),
  GREATEST(COALESCE(b.amount, 0), 0),
  0,
  0,
  '',
  '',
  COALESCE(b.sort, 0),
  CASE WHEN b.status = 0 THEN 0 ELSE 1 END,
  COALESCE(b.remark, ''),
  COALESCE(b.creator, ''),
  COALESCE(b.create_time, CURRENT_TIMESTAMP),
  COALESCE(b.updater, ''),
  COALESCE(b.update_time, CURRENT_TIMESTAMP),
  0
FROM erp_boq_item b
WHERE b.deleted = 0
  AND b.material_source = 'OWNER_EXTRA'
  AND NOT EXISTS (
    SELECT 1 FROM erp_pricing_item p WHERE p.boq_item_id = b.id AND p.deleted = 0
  )
ON CONFLICT DO NOTHING;

-- 2.2 回填甲供入库 / 甲供退回明细的 pricing_item_id 与规格快照
UPDATE erp_stock_in_item i
SET pricing_item_id = p.id,
    spec = COALESCE(NULLIF(i.spec, ''), p.description, ''),
    material = COALESCE(NULLIF(i.material, ''), p.material, ''),
    category = COALESCE(NULLIF(i.category, ''), p.category, '')
FROM erp_pricing_item p
WHERE p.deleted = 0
  AND p.boq_item_id = i.boq_item_id
  AND i.pricing_item_id IS NULL
  AND i.boq_item_id IS NOT NULL;

UPDATE erp_stock_out_item i
SET pricing_item_id = p.id,
    spec = COALESCE(NULLIF(i.spec, ''), p.description, ''),
    material = COALESCE(NULLIF(i.material, ''), p.material, ''),
    category = COALESCE(NULLIF(i.category, ''), p.category, '')
FROM erp_pricing_item p
WHERE p.deleted = 0
  AND p.boq_item_id = i.boq_item_id
  AND i.pricing_item_id IS NULL
  AND i.boq_item_id IS NOT NULL;

-- 2.3 回填采购入库明细的 catalog_id 与 spec
UPDATE erp_purchase_in_items i
SET catalog_id = COALESCE(i.catalog_id, poi.catalog_id),
    spec = COALESCE(NULLIF(i.spec, ''), poi.spec, '')
FROM erp_purchase_order_items poi
WHERE poi.id = i.order_item_id
  AND (i.catalog_id IS NULL OR i.spec = '');

UPDATE erp_purchase_in_items i
SET catalog_id = COALESCE(i.catalog_id, b.catalog_id),
    spec = COALESCE(NULLIF(i.spec, ''), b.spec, '')
FROM erp_boq_item b
WHERE b.id = i.boq_item_id
  AND (i.catalog_id IS NULL OR i.spec = '');

-- 2.4 回填采购退货明细的 catalog_id 与 spec
UPDATE erp_purchase_return_items r
SET catalog_id = COALESCE(r.catalog_id, pii.catalog_id),
    spec = COALESCE(NULLIF(r.spec, ''), pii.spec, '')
FROM erp_purchase_in_items pii
WHERE pii.id = r.source_purchase_in_item_id
  AND (r.catalog_id IS NULL OR r.spec = '');

UPDATE erp_purchase_return_items r
SET catalog_id = COALESCE(r.catalog_id, poi.catalog_id),
    spec = COALESCE(NULLIF(r.spec, ''), poi.spec, '')
FROM erp_purchase_order_items poi
WHERE poi.id = r.order_item_id
  AND (r.catalog_id IS NULL OR r.spec = '');

UPDATE erp_purchase_return_items r
SET catalog_id = COALESCE(r.catalog_id, b.catalog_id),
    spec = COALESCE(NULLIF(r.spec, ''), b.spec, '')
FROM erp_boq_item b
WHERE b.id = r.boq_item_id
  AND (r.catalog_id IS NULL OR r.spec = '');

-- 2.5 回填批次明细 erp_stock_batch_item 的 (item_source, item_id, spec)
-- 注意：PostgreSQL 的 UPDATE ... FROM 中，JOIN ON 里不能引用更新目标表别名，
-- 因此先在同源 CTE 内完成批头/计价/采购/BOQ 关联，再按主键回写。
WITH batch_item_src AS (
  SELECT bi.id AS batch_item_id,
         CASE
           WHEN b.owner_type = 'A' AND p.id IS NOT NULL THEN 'PRICING'
           WHEN b.owner_type = 'B' AND COALESCE(pii.catalog_id, qb.catalog_id) IS NOT NULL THEN 'CATALOG'
           ELSE 'BOQ_LEGACY'
         END AS item_source,
         CASE
           WHEN b.owner_type = 'A' AND p.id IS NOT NULL THEN p.id
           WHEN b.owner_type = 'B' AND COALESCE(pii.catalog_id, qb.catalog_id) IS NOT NULL THEN COALESCE(pii.catalog_id, qb.catalog_id)
           ELSE bi.boq_item_id
         END AS item_id,
         COALESCE(NULLIF(bi.spec, ''), p.description, pii.spec, qb.spec, '') AS spec
  FROM erp_stock_batch_item bi
  JOIN erp_stock_batch b ON b.id = bi.batch_id
  LEFT JOIN erp_pricing_item p ON p.deleted = 0 AND p.boq_item_id = bi.boq_item_id
  LEFT JOIN erp_purchase_in_items pii ON b.source_type = 'PURCHASE_IN' AND pii.id = bi.source_item_id
  LEFT JOIN erp_boq_item qb ON qb.id = bi.boq_item_id
  WHERE bi.item_source IS NULL OR bi.item_id IS NULL
)
UPDATE erp_stock_batch_item bi
SET item_source = src.item_source,
    item_id = src.item_id,
    spec = src.spec
FROM batch_item_src src
WHERE bi.id = src.batch_item_id;

-- 2.6 回填流水 erp_stock_record 的 (item_source, item_id, item_code, item_name)
UPDATE erp_stock_record r
SET item_source = bi.item_source,
    item_id = bi.item_id,
    item_code = COALESCE(NULLIF(r.item_code, ''), bi.item_code),
    item_name = COALESCE(NULLIF(r.item_name, ''), bi.item_name)
FROM erp_stock_batch_item bi
WHERE r.batch_item_id > 0
  AND bi.id = r.batch_item_id
  AND (r.item_source IS NULL OR r.item_id IS NULL);

UPDATE erp_stock_record r
SET item_source = CASE
      WHEN r.owner_type = 'A' AND p.id IS NOT NULL THEN 'PRICING'
      WHEN r.owner_type = 'B' AND b.catalog_id IS NOT NULL THEN 'CATALOG'
      ELSE 'BOQ_LEGACY'
    END,
    item_id = CASE
      WHEN r.owner_type = 'A' AND p.id IS NOT NULL THEN p.id
      WHEN r.owner_type = 'B' AND b.catalog_id IS NOT NULL THEN b.catalog_id
      ELSE r.boq_item_id
    END,
    item_code = COALESCE(NULLIF(r.item_code, ''), b.item_code),
    item_name = COALESCE(NULLIF(r.item_name, ''), b.item_name)
FROM erp_boq_item b
LEFT JOIN erp_pricing_item p ON p.deleted = 0 AND p.boq_item_id = b.id
WHERE r.boq_item_id = b.id
  AND (r.item_source IS NULL OR r.item_id IS NULL);

-- 2.7 回填乙供辅材核销明细 erp_stock_aux_consume_item
UPDATE erp_stock_aux_consume_item ci
SET item_source = CASE WHEN b.catalog_id IS NOT NULL THEN 'CATALOG' ELSE 'BOQ_LEGACY' END,
    item_id = COALESCE(b.catalog_id, ci.boq_item_id),
    catalog_id = COALESCE(ci.catalog_id, b.catalog_id)
FROM erp_boq_item b
WHERE b.id = ci.boq_item_id
  AND ci.item_id IS NULL;

-- 2.8 回填工程量消耗 erp_engineering_consumption
UPDATE erp_engineering_consumption c
SET item_source = CASE
      WHEN c.owner_type = 'A' AND p.id IS NOT NULL THEN 'PRICING'
      WHEN c.owner_type = 'B' AND b.catalog_id IS NOT NULL THEN 'CATALOG'
      ELSE 'BOQ_LEGACY'
    END,
    item_id = CASE
      WHEN c.owner_type = 'A' AND p.id IS NOT NULL THEN p.id
      WHEN c.owner_type = 'B' AND b.catalog_id IS NOT NULL THEN b.catalog_id
      ELSE c.boq_item_id
    END
FROM erp_boq_item b
LEFT JOIN erp_pricing_item p ON p.deleted = 0 AND p.boq_item_id = b.id
WHERE c.boq_item_id = b.id
  AND (c.item_source IS NULL OR c.item_id IS NULL);

-- 2.9 回填聚合库存投影 erp_stock 并安全合并重复维度
UPDATE erp_stock s
SET item_source = CASE
      WHEN s.owner_type = 'A' AND p.id IS NOT NULL THEN 'PRICING'
      WHEN s.owner_type = 'B' AND b.catalog_id IS NOT NULL THEN 'CATALOG'
      ELSE 'BOQ_LEGACY'
    END,
    item_id = CASE
      WHEN s.owner_type = 'A' AND p.id IS NOT NULL THEN p.id
      WHEN s.owner_type = 'B' AND b.catalog_id IS NOT NULL THEN b.catalog_id
      ELSE s.boq_item_id
    END
FROM erp_boq_item b
LEFT JOIN erp_pricing_item p ON p.deleted = 0 AND p.boq_item_id = b.id
WHERE s.boq_item_id = b.id
  AND (s.item_source IS NULL OR s.item_id IS NULL);

-- 合并历史上因 BOQ 不同行映射同一 catalog_id 产生的同键库存投影行
WITH dup_agg AS (
  SELECT MIN(id) AS keep_id,
         item_source, item_id, warehouse_id, owner_type,
         SUM(count) AS total_count,
         COUNT(*) AS cnt
  FROM erp_stock
  WHERE deleted = 0 AND item_id IS NOT NULL
  GROUP BY item_source, item_id, warehouse_id, owner_type
  HAVING COUNT(*) > 1
)
UPDATE erp_stock s
SET count = d.total_count,
    update_time = CURRENT_TIMESTAMP
FROM dup_agg d
WHERE s.id = d.keep_id;

WITH dup_agg AS (
  SELECT MIN(id) AS keep_id,
         item_source, item_id, warehouse_id, owner_type
  FROM erp_stock
  WHERE deleted = 0 AND item_id IS NOT NULL
  GROUP BY item_source, item_id, warehouse_id, owner_type
  HAVING COUNT(*) > 1
)
UPDATE erp_stock s
SET deleted = 1,
    update_time = CURRENT_TIMESTAMP
FROM dup_agg d
WHERE s.deleted = 0
  AND s.item_source = d.item_source
  AND s.item_id = d.item_id
  AND s.warehouse_id = d.warehouse_id
  AND s.owner_type = d.owner_type
  AND s.id <> d.keep_id;

-- ---------------------------------------------------------------------------
-- 3. 重建唯一索引、约束与对账视图
-- ---------------------------------------------------------------------------
DROP INDEX IF EXISTS uk_erp_stock_boq;
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_stock_item
  ON erp_stock (item_source, item_id, warehouse_id, owner_type)
  WHERE deleted = 0 AND item_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_erp_stock_project_item
  ON erp_stock (project_id, item_source, item_id, owner_type);

ALTER TABLE erp_stock DROP CONSTRAINT IF EXISTS chk_erp_stock_item_source;
ALTER TABLE erp_stock ADD CONSTRAINT chk_erp_stock_item_source
  CHECK (item_id IS NULL OR item_source IN ('PRICING', 'CATALOG', 'BOQ_LEGACY'));
ALTER TABLE erp_stock DROP CONSTRAINT IF EXISTS chk_erp_stock_owner_type;
ALTER TABLE erp_stock ADD CONSTRAINT chk_erp_stock_owner_type
  CHECK (item_id IS NULL OR owner_type IN ('A', 'B'));
ALTER TABLE erp_stock DROP CONSTRAINT IF EXISTS chk_erp_stock_count_non_negative;
ALTER TABLE erp_stock ADD CONSTRAINT chk_erp_stock_count_non_negative
  CHECK (item_id IS NULL OR count >= 0);

DROP INDEX IF EXISTS uk_erp_stock_batch_item_boq;
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_stock_batch_item_ref
  ON erp_stock_batch_item (batch_id, item_source, item_id)
  WHERE deleted = 0 AND item_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_erp_stock_batch_item_ref_fifo
  ON erp_stock_batch_item (item_source, item_id, batch_id);

CREATE INDEX IF NOT EXISTS idx_erp_stock_record_item
  ON erp_stock_record (item_source, item_id, warehouse_id, owner_type, biz_time);

DROP INDEX IF EXISTS uk_erp_engineering_consumption_active;
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_engineering_consumption_active
  ON erp_engineering_consumption
    (source_type, source_id, source_item_id, item_source, item_id, owner_type, warehouse_id)
  WHERE deleted = 0 AND status <> 40;
CREATE INDEX IF NOT EXISTS idx_erp_engineering_consumption_item
  ON erp_engineering_consumption (project_id, item_source, item_id, owner_type, status);

CREATE INDEX IF NOT EXISTS idx_erp_stock_in_item_pricing ON erp_stock_in_item (pricing_item_id);
CREATE INDEX IF NOT EXISTS idx_erp_stock_out_item_pricing ON erp_stock_out_item (pricing_item_id);
CREATE INDEX IF NOT EXISTS idx_erp_purchase_in_items_catalog ON erp_purchase_in_items (catalog_id);
CREATE INDEX IF NOT EXISTS idx_erp_purchase_return_items_catalog ON erp_purchase_return_items (catalog_id);

DROP VIEW IF EXISTS v_erp_stock_reconciliation;
DROP VIEW IF EXISTS v_erp_stock_batch_balance;
DROP VIEW IF EXISTS v_erp_consumption_reconciliation;

CREATE OR REPLACE VIEW v_erp_stock_batch_balance AS
SELECT b.project_id,
       b.warehouse_id,
       b.owner_type,
       i.item_source,
       i.item_id,
       SUM(i.remain_count) AS remain_count
FROM erp_stock_batch_item i
JOIN erp_stock_batch b ON b.id = i.batch_id
WHERE i.deleted = 0 AND b.deleted = 0 AND b.status = 20 AND i.item_id IS NOT NULL
GROUP BY b.project_id, b.warehouse_id, b.owner_type, i.item_source, i.item_id;

CREATE OR REPLACE VIEW v_erp_stock_reconciliation AS
SELECT COALESCE(s.project_id, bb.project_id) AS project_id,
       COALESCE(s.warehouse_id, bb.warehouse_id) AS warehouse_id,
       COALESCE(s.owner_type, bb.owner_type) AS owner_type,
       COALESCE(s.item_source, bb.item_source) AS item_source,
       COALESCE(s.item_id, bb.item_id) AS item_id,
       COALESCE(s.count, 0) AS stock_count,
       COALESCE(bb.remain_count, 0) AS batch_remain_count,
       COALESCE(s.count, 0) - COALESCE(bb.remain_count, 0) AS diff_count
FROM erp_stock s
FULL OUTER JOIN v_erp_stock_batch_balance bb
  ON s.deleted = 0
 AND s.item_source = bb.item_source
 AND s.item_id = bb.item_id
 AND s.warehouse_id = bb.warehouse_id
 AND s.owner_type = bb.owner_type
WHERE ((s.deleted = 0 AND s.item_id IS NOT NULL) OR s.id IS NULL)
  AND (
    COALESCE(s.count, 0) <> COALESCE(bb.remain_count, 0)
    OR (s.id IS NULL AND bb.item_id IS NOT NULL)
    OR (s.id IS NOT NULL AND bb.item_id IS NULL)
  );

CREATE OR REPLACE VIEW v_erp_consumption_reconciliation AS
SELECT c.id AS consumption_id,
       c.source_type,
       c.source_id,
       c.source_item_id,
       c.project_id,
       c.item_source,
       c.item_id,
       c.owner_type,
       c.warehouse_id,
       c.quantity,
       c.status,
       c.posting_version,
       CASE
         WHEN c.status = 20 AND r.id IS NULL THEN 'MISSING_RECORD'
         WHEN c.status <> 20 AND EXISTS (
           SELECT 1
           FROM erp_stock_record r0
           WHERE r0.deleted = 0
             AND r0.biz_type IN (100, 104)
             AND r0.biz_id = c.source_id
             AND r0.biz_item_id = c.id
             AND r0.batch_item_id > 0
             AND NOT EXISTS (
               SELECT 1
               FROM erp_stock_record rr
               WHERE rr.deleted = 0
                 AND rr.biz_type = 101
                 AND rr.biz_id = c.source_id
                 AND rr.biz_item_id = c.id
                 AND rr.posting_version = r0.posting_version
                 AND rr.batch_item_id > 0)
         ) THEN 'STATUS_MISMATCH'
       END AS issue
FROM erp_engineering_consumption c
LEFT JOIN erp_stock_record r
  ON r.deleted = 0
 AND r.biz_type IN (100, 104)
 AND r.biz_id = c.source_id
 AND r.biz_item_id = c.id
 AND r.posting_version = c.posting_version
 AND r.batch_item_id > 0
WHERE c.deleted = 0
  AND ((c.status = 20 AND r.id IS NULL)
    OR (c.status <> 20 AND EXISTS (
      SELECT 1
      FROM erp_stock_record r0
      WHERE r0.deleted = 0
        AND r0.biz_type IN (100, 104)
        AND r0.biz_id = c.source_id
        AND r0.biz_item_id = c.id
        AND r0.batch_item_id > 0
        AND NOT EXISTS (
          SELECT 1
          FROM erp_stock_record rr
          WHERE rr.deleted = 0
            AND rr.biz_type = 101
            AND rr.biz_id = c.source_id
            AND rr.biz_item_id = c.id
            AND rr.posting_version = r0.posting_version
            AND rr.batch_item_id > 0)
    )));

-- ---------------------------------------------------------------------------
-- 4. 菜单调整：1A（31630 -> 物料清单）+ 3A（隐藏 31501 旧材料清单）
-- ---------------------------------------------------------------------------
UPDATE system_menu
SET name = '物料清单',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31630 AND deleted = 0;

UPDATE system_menu
SET visible = false,
    status = 1,
    update_time = CURRENT_TIMESTAMP
WHERE id IN (31501, 31510, 31511, 31512, 31513) AND deleted = 0;
