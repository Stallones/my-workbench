-- =============================================================================
-- V72: 计价清单单源深化（erp_pricing_item 成为唯一计价数据源）
-- 目标：
--   1. 前置阻断检查：确认 erp_eng_quota 无未迁移到 erp_pricing_item 的活动行；
--   2. 确定性回填 erp_fin_measurement_item / erp_eng_change_order_item /
--      erp_eng_rework_item 的 pricing_item_id（无法回填则阻断）；
--   3. 统一唯一索引 uk_erp_pricing_item_scope_code（CONTRACT_IN 与 CONTRACT_OUT 同口径）；
--   4. 删除 3NF 派生累计列 measured_quantity / measured_amount，改为实时聚合 + FOR UPDATE 行锁；
--   5. 为 erp_pricing_item 补齐 UNIQUE (id, deleted) 并给 6 张引用子表建立 active_ref 复合外键；
--   6. 补充按 (pricing_item_id, work_category) 聚合辅助索引；
--   7. 停用并隐藏遗留 BOQ 查询菜单 31300 及有效角色授权。
-- 注意：严禁修改 V1–V71。本脚本按幂等方式编写，不静默跳过数据异常。
-- =============================================================================

SET lock_timeout = '5s';

-- -----------------------------------------------------------------------------
-- 1. 前置检查：旧定额表 erp_eng_quota 不得存在未迁移的活动行
-- -----------------------------------------------------------------------------
DO $$
DECLARE
    unmigrated_count bigint;
BEGIN
    SELECT COUNT(1) INTO unmigrated_count
    FROM erp_eng_quota q
    WHERE q.deleted = 0
      AND NOT EXISTS (
          SELECT 1 FROM erp_pricing_item p
          WHERE p.legacy_quota_id = q.id AND p.deleted = 0
      );
    IF unmigrated_count > 0 THEN
        RAISE EXCEPTION 'V72 发现 % 条未迁移至 erp_pricing_item 的活动 erp_eng_quota 行，已停止迁移',
            unmigrated_count;
    END IF;
END $$;

-- -----------------------------------------------------------------------------
-- 2. 确定性回填下游明细表 pricing_item_id 并阻断无法回填的活动行
-- -----------------------------------------------------------------------------
UPDATE erp_fin_measurement_item i
SET pricing_item_id = p.id
FROM erp_pricing_item p
WHERE i.deleted = 0
  AND i.pricing_item_id IS NULL
  AND i.boq_item_id IS NOT NULL
  AND p.deleted = 0
  AND p.boq_item_id = i.boq_item_id;

UPDATE erp_fin_measurement_item i
SET pricing_item_id = p.id
FROM erp_pricing_item p
WHERE i.deleted = 0
  AND i.pricing_item_id IS NULL
  AND i.quota_id IS NOT NULL
  AND p.deleted = 0
  AND p.legacy_quota_id = i.quota_id;

UPDATE erp_eng_change_order_item i
SET pricing_item_id = p.id
FROM erp_pricing_item p
WHERE i.deleted = 0
  AND i.pricing_item_id IS NULL
  AND i.boq_item_id IS NOT NULL
  AND p.deleted = 0
  AND p.boq_item_id = i.boq_item_id;

UPDATE erp_eng_change_order_item i
SET pricing_item_id = p.id
FROM erp_pricing_item p
WHERE i.deleted = 0
  AND i.pricing_item_id IS NULL
  AND i.quota_id IS NOT NULL
  AND p.deleted = 0
  AND p.legacy_quota_id = i.quota_id;

UPDATE erp_eng_rework_item i
SET pricing_item_id = p.id
FROM erp_pricing_item p
WHERE i.deleted = 0
  AND i.pricing_item_id IS NULL
  AND i.boq_item_id IS NOT NULL
  AND p.deleted = 0
  AND p.boq_item_id = i.boq_item_id;

UPDATE erp_eng_rework_item i
SET pricing_item_id = p.id
FROM erp_pricing_item p
WHERE i.deleted = 0
  AND i.pricing_item_id IS NULL
  AND i.quota_id IS NOT NULL
  AND p.deleted = 0
  AND p.legacy_quota_id = i.quota_id;

DO $$
DECLARE
    m_missing bigint;
    c_missing bigint;
    r_missing bigint;
BEGIN
    SELECT COUNT(1) INTO m_missing
    FROM erp_fin_measurement_item
    WHERE deleted = 0 AND pricing_item_id IS NULL
      AND (boq_item_id IS NOT NULL OR quota_id IS NOT NULL);

    SELECT COUNT(1) INTO c_missing
    FROM erp_eng_change_order_item
    WHERE deleted = 0 AND pricing_item_id IS NULL
      AND (boq_item_id IS NOT NULL OR quota_id IS NOT NULL);

    SELECT COUNT(1) INTO r_missing
    FROM erp_eng_rework_item
    WHERE deleted = 0 AND pricing_item_id IS NULL
      AND (boq_item_id IS NOT NULL OR quota_id IS NOT NULL);

    IF m_missing > 0 OR c_missing > 0 OR r_missing > 0 THEN
        RAISE EXCEPTION 'V72 仍存在无法回填 pricing_item_id 的活动明细行（measurement=%, change_order=%, rework=%），已停止迁移',
            m_missing, c_missing, r_missing;
    END IF;
END $$;

-- -----------------------------------------------------------------------------
-- 3. 唯一性前置检查与统一唯一索引 uk_erp_pricing_item_scope_code
-- -----------------------------------------------------------------------------
DO $$
DECLARE
    dup_samples text;
BEGIN
    SELECT string_agg(sample, '; ') INTO dup_samples
    FROM (
        SELECT '(' || contract_id || ',' || scope_type || ',' || code || ',' || COALESCE(description, '') || ') x' || COUNT(1) AS sample
        FROM erp_pricing_item
        WHERE deleted = 0
        GROUP BY contract_id, scope_type, code, COALESCE(description, '')
        HAVING COUNT(1) > 1
        LIMIT 10
    ) d;

    IF dup_samples IS NOT NULL THEN
        RAISE EXCEPTION 'V72 发现重复的 (contract_id, scope_type, code, description)，已停止迁移: %',
            dup_samples;
    END IF;
END $$;

DROP INDEX IF EXISTS uk_erp_pricing_item_out_code;

CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_pricing_item_scope_code
    ON erp_pricing_item (contract_id, scope_type, code, COALESCE(description, ''))
    WHERE deleted = 0;

-- -----------------------------------------------------------------------------
-- 4. 删除 3NF 派生累计列（由 PricingCatalog 实时聚合 + FOR UPDATE 行锁替代）
-- -----------------------------------------------------------------------------
ALTER TABLE erp_pricing_item DROP COLUMN IF EXISTS measured_quantity;
ALTER TABLE erp_pricing_item DROP COLUMN IF EXISTS measured_amount;

-- -----------------------------------------------------------------------------
-- 5. 复合外键加固（沿用 V71 active_ref 模式）与聚合辅助索引
-- -----------------------------------------------------------------------------
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conrelid = 'erp_pricing_item'::regclass
          AND conname = 'uk_erp_pricing_item_id_deleted'
    ) THEN
        ALTER TABLE erp_pricing_item
            ADD CONSTRAINT uk_erp_pricing_item_id_deleted UNIQUE (id, deleted);
    END IF;
END $$;

DO $$
DECLARE
    tbl text;
BEGIN
    FOREACH tbl IN ARRAY ARRAY[
        'erp_fin_measurement_item',
        'erp_eng_change_order_item',
        'erp_eng_rework_item',
        'erp_eng_daily_measure_item',
        'erp_stock_in_item',
        'erp_stock_out_item'
    ]
    LOOP
        IF NOT EXISTS (
            SELECT 1
            FROM information_schema.columns
            WHERE table_schema = current_schema()
              AND table_name = tbl
              AND column_name = 'active_ref'
        ) THEN
            EXECUTE format(
                'ALTER TABLE %I
                 ADD COLUMN active_ref smallint
                 GENERATED ALWAYS AS (
                     CASE WHEN deleted = 0 THEN 0 ELSE NULL END
                 ) STORED',
                tbl
            );
        END IF;
    END LOOP;
END $$;

DO $$
DECLARE
    rel record;
BEGIN
    FOR rel IN
        SELECT *
        FROM (VALUES
            ('erp_fin_measurement_item',   'fk_measurement_item_pricing_live'),
            ('erp_eng_change_order_item',  'fk_change_order_item_pricing_live'),
            ('erp_eng_rework_item',        'fk_rework_item_pricing_live'),
            ('erp_eng_daily_measure_item', 'fk_daily_measure_item_pricing_live'),
            ('erp_stock_in_item',          'fk_stock_in_item_pricing_live'),
            ('erp_stock_out_item',         'fk_stock_out_item_pricing_live')
        ) AS t(child_table, fk_name)
    LOOP
        IF NOT EXISTS (
            SELECT 1
            FROM pg_constraint
            WHERE conrelid = format('%I', rel.child_table)::regclass
              AND conname = rel.fk_name
        ) THEN
            EXECUTE format(
                'ALTER TABLE %I
                 ADD CONSTRAINT %I
                 FOREIGN KEY (pricing_item_id, active_ref)
                 REFERENCES erp_pricing_item (id, deleted)
                 NOT VALID',
                rel.child_table,
                rel.fk_name
            );
        END IF;
    END LOOP;
END $$;

CREATE INDEX IF NOT EXISTS idx_erp_fin_measurement_item_pricing_cat
    ON erp_fin_measurement_item (pricing_item_id, work_category)
    WHERE deleted = 0 AND pricing_item_id IS NOT NULL;

-- -----------------------------------------------------------------------------
-- 6. 停用并隐藏遗留 BOQ 查询菜单 31300 及有效角色授权
-- -----------------------------------------------------------------------------
UPDATE system_menu
SET status      = 1,
    visible     = false,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0
  AND id = 31300
  AND (status <> 1 OR visible IS DISTINCT FROM false);

UPDATE system_role_menu
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0
  AND menu_id = 31300;
