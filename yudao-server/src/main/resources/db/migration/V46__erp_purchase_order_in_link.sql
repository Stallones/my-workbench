-- =============================================================================
-- V46: 采购订单与采购入库单 1:1 关联约束 & 入库明细唯一标识 in_key
--
-- 1. erp_purchase_in_items 新增 in_key 列（入库单号-物料编码）并回填历史数据。
-- 2. 对有效行（deleted = 0）历史重复 in_key 追加 '-' || id 去重，再建部分唯一索引。
-- 3. 检查 erp_purchase_in.order_id 是否存在历史一对多，若无冲突则建 1:1 部分唯一索引。
--
-- 幂等：ADD COLUMN IF NOT EXISTS；索引 IF NOT EXISTS；回填仅命中空值。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. erp_purchase_in_items.in_key 列与历史回填
-- ---------------------------------------------------------------------------
ALTER TABLE erp_purchase_in_items
  ADD COLUMN IF NOT EXISTS in_key varchar(128) NULL;

COMMENT ON COLUMN erp_purchase_in_items.in_key IS '入库明细唯一标识：入库单号-物料编码';

-- 从所属入库单号与物料编码回填历史空值（含已删除行，保证历史追溯完整）
UPDATE erp_purchase_in_items item
SET in_key = LEFT(
      hdr.no || '-' || COALESCE(NULLIF(BTRIM(item.item_code), ''), 'ITEM-' || item.id::text),
      128
    )
FROM erp_purchase_in hdr
WHERE item.in_id = hdr.id
  AND (item.in_key IS NULL OR BTRIM(item.in_key) = '');

-- 有效行如存在历史同单重复 in_key，按 id 升序保留首行，其余追加 '-' || id 去重
WITH ranked AS (
  SELECT id,
         in_key,
         ROW_NUMBER() OVER (PARTITION BY in_key ORDER BY id) AS rn
  FROM erp_purchase_in_items
  WHERE deleted = 0
    AND in_key IS NOT NULL
    AND BTRIM(in_key) <> ''
)
UPDATE erp_purchase_in_items item
SET in_key = LEFT(ranked.in_key, 128 - LENGTH('-' || ranked.id::text)) || '-' || ranked.id::text
FROM ranked
WHERE item.id = ranked.id
  AND ranked.rn > 1;

-- 唯一索引已覆盖 in_key 的等值与前缀查询，无需再建重复普通索引
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_purchase_in_items_in_key
  ON erp_purchase_in_items (in_key)
  WHERE deleted = 0 AND in_key IS NOT NULL AND in_key <> '';

-- ---------------------------------------------------------------------------
-- 2. erp_purchase_in.order_id 1:1 部分唯一索引（历史脏数据不阻断迁移）
-- ---------------------------------------------------------------------------
DO $$
DECLARE
  dup_count int;
BEGIN
  SELECT COUNT(*) INTO dup_count
  FROM (
    SELECT order_id
    FROM erp_purchase_in
    WHERE deleted = 0 AND order_id IS NOT NULL
    GROUP BY order_id
    HAVING COUNT(*) > 1
  ) t;

  IF dup_count = 0 THEN
    EXECUTE 'CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_purchase_in_order_id ON erp_purchase_in (order_id) WHERE deleted = 0 AND order_id IS NOT NULL';
  ELSE
    RAISE NOTICE 'V46 跳过创建 uk_erp_purchase_in_order_id：检测到 % 个 order_id 存在多条有效采购入库单', dup_count;
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 3. 校验
-- ---------------------------------------------------------------------------
DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_name = 'erp_purchase_in_items' AND column_name = 'in_key'
  ) THEN
    RAISE EXCEPTION 'V46 缺少 erp_purchase_in_items.in_key 列';
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM pg_indexes
    WHERE tablename = 'erp_purchase_in_items' AND indexname = 'uk_erp_purchase_in_items_in_key'
  ) THEN
    RAISE EXCEPTION 'V46 缺少索引 uk_erp_purchase_in_items_in_key';
  END IF;
END $$;
