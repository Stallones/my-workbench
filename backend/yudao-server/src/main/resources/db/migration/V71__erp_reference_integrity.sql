-- =============================================================================
-- V71: ERP 外键与引用完整性
-- =============================================================================

SET lock_timeout = '5s';

-- -----------------------------------------------------------------------------
-- 1. 报销单：回填 claimant_* 后删除重复的 applicant_* 列
-- -----------------------------------------------------------------------------
DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = current_schema()
          AND table_name = 'erp_fin_reimburse'
          AND column_name = 'applicant_type'
    ) THEN
        EXECUTE '
            UPDATE erp_fin_reimburse
            SET claimant_type = COALESCE(claimant_type, applicant_type)
            WHERE claimant_type IS NULL
        ';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = current_schema()
          AND table_name = 'erp_fin_reimburse'
          AND column_name = 'applicant_id'
    ) THEN
        EXECUTE '
            UPDATE erp_fin_reimburse
            SET claimant_id = COALESCE(claimant_id, NULLIF(applicant_id, 0))
            WHERE claimant_id IS NULL
              AND applicant_id IS NOT NULL
              AND applicant_id > 0
        ';
    END IF;
END $$;

UPDATE erp_fin_reimburse
SET claimant_id = NULL
WHERE claimant_type = 'OTHER' OR claimant_id = 0;

DROP INDEX IF EXISTS idx_erp_fin_reimburse_02;

CREATE INDEX IF NOT EXISTS idx_erp_fin_reimburse_claimant
    ON erp_fin_reimburse (claimant_type, claimant_id)
    WHERE deleted = 0;

ALTER TABLE erp_fin_reimburse
    DROP COLUMN IF EXISTS applicant_type,
    DROP COLUMN IF EXISTS applicant_id;

-- -----------------------------------------------------------------------------
-- 2. 餐费明细：显示名称不再作为落库副本
-- -----------------------------------------------------------------------------
ALTER TABLE erp_meal_record_item
    DROP COLUMN IF EXISTS worker_name;

-- -----------------------------------------------------------------------------
-- 3. 变更签证工人明细：补工种外键并按唯一证据确定性回填
-- -----------------------------------------------------------------------------
ALTER TABLE erp_eng_change_order_worker
    ADD COLUMN IF NOT EXISTS work_type_id bigint;

UPDATE erp_eng_change_order_worker child
SET work_type_id = matched.id
FROM (
    SELECT btrim(work_type.name) AS name, MIN(work_type.id) AS id
    FROM erp_work_type work_type
    WHERE work_type.name IS NOT NULL
      AND btrim(work_type.name) <> ''
    GROUP BY btrim(work_type.name)
    HAVING COUNT(*) = 1
) matched
WHERE child.worker_id IS NOT NULL
  AND child.work_type_id IS NULL
  AND btrim(child.work_type_name) = matched.name;

UPDATE erp_eng_change_order_worker child
SET work_type_id = worker.work_type_id
FROM erp_worker worker
WHERE child.worker_id = worker.id
  AND child.worker_id IS NOT NULL
  AND child.work_type_id IS NULL
  AND child.work_type_name = ''
  AND worker.work_type_id IS NOT NULL;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'fk_erp_eng_change_order_worker_work_type'
          AND conrelid = format('%I.%I', current_schema(), 'erp_eng_change_order_worker')::regclass
    ) THEN
        ALTER TABLE erp_eng_change_order_worker
            ADD CONSTRAINT fk_erp_eng_change_order_worker_work_type
            FOREIGN KEY (work_type_id)
            REFERENCES erp_work_type (id)
            NOT VALID;
    END IF;
END $$;

-- -----------------------------------------------------------------------------
-- 4. 五张确认表：新增确认人用户 ID，按唯一证据回填
-- -----------------------------------------------------------------------------
DO $$
DECLARE
    table_name text;
BEGIN
    FOREACH table_name IN ARRAY ARRAY[
        'erp_machine_shift',
        'erp_machine_settlement',
        'erp_eng_change_order',
        'erp_eng_daily_measure',
        'erp_eng_rework'
    ]
    LOOP
        EXECUTE format(
            'ALTER TABLE %I ADD COLUMN IF NOT EXISTS confirm_user_id bigint',
            table_name
        );

        EXECUTE format(
            $sql$
                UPDATE %1$I target
                SET confirm_user_id = matched.user_id
                FROM (
                    SELECT source.id AS row_id, MIN(u.id) AS user_id
                    FROM %1$I source
                    JOIN system_users u
                      ON u.nickname = btrim(source.confirmed_by)
                     AND (source.confirm_time IS NULL
                          OR u.create_time <= source.confirm_time)
                    WHERE source.confirm_user_id IS NULL
                      AND btrim(source.confirmed_by) <> ''
                    GROUP BY source.id
                    HAVING COUNT(*) = 1
                ) matched
                WHERE target.id = matched.row_id
            $sql$,
            table_name
        );
    END LOOP;
END $$;

DO $$
DECLARE
    table_name text;
    constraint_name text;
    index_name text;
BEGIN
    FOREACH table_name IN ARRAY ARRAY[
        'erp_machine_shift',
        'erp_machine_settlement',
        'erp_eng_change_order',
        'erp_eng_daily_measure',
        'erp_eng_rework'
    ]
    LOOP
        constraint_name := 'fk_' || table_name || '_confirm_user';
        index_name := 'idx_' || table_name || '_confirm_user_id';

        IF NOT EXISTS (
            SELECT 1
            FROM pg_constraint
            WHERE conname = constraint_name
              AND conrelid = format('%I.%I', current_schema(), table_name)::regclass
        ) THEN
            EXECUTE format(
                'ALTER TABLE %I ADD CONSTRAINT %I
                 FOREIGN KEY (confirm_user_id)
                 REFERENCES system_users (id)
                 NOT VALID',
                table_name,
                constraint_name
            );
        END IF;

        EXECUTE format(
            'CREATE INDEX IF NOT EXISTS %I
             ON %I (confirm_user_id)
             WHERE confirm_user_id IS NOT NULL',
            index_name,
            table_name
        );
    END LOOP;
END $$;

-- -----------------------------------------------------------------------------
-- 5. 核心主数据父表提供 (id, deleted) 复合唯一键
-- -----------------------------------------------------------------------------
DO $$
DECLARE
    table_name text;
    constraint_name text;
BEGIN
    FOREACH table_name IN ARRAY ARRAY[
        'erp_project',
        'erp_contract',
        'erp_customer',
        'erp_supplier',
        'erp_worker',
        'erp_team',
        'erp_work_type',
        'erp_machine',
        'erp_account',
        'erp_warehouse',
        'erp_meal_record',
        'erp_eng_change_order'
    ]
    LOOP
        constraint_name := 'uk_' || table_name || '_id_deleted';
        IF NOT EXISTS (
            SELECT 1
            FROM pg_constraint
            WHERE conname = constraint_name
              AND conrelid = format('%I.%I', current_schema(), table_name)::regclass
        ) THEN
            EXECUTE format(
                'ALTER TABLE %I ADD CONSTRAINT %I UNIQUE (id, deleted)',
                table_name,
                constraint_name
            );
        END IF;
    END LOOP;
END $$;

-- -----------------------------------------------------------------------------
-- 6. 高风险 LIVE 子表：active_ref + 复合外键，以及弱历史引用
-- -----------------------------------------------------------------------------
DO $$
DECLARE
    table_name text;
BEGIN
    FOREACH table_name IN ARRAY ARRAY[
        'erp_meal_record_item',
        'erp_eng_change_order_worker',
        'erp_fin_reimburse_item',
        'erp_fin_invoice',
        'erp_machine',
        'erp_machine_shift',
        'erp_machine_settlement',
        'erp_machine_settlement_item',
        'erp_work_log_item',
        'erp_payroll_item',
        'erp_team_member',
        'erp_eng_rework',
        'erp_stock_record'
    ]
    LOOP
        EXECUTE format(
            'ALTER TABLE %I
             ADD COLUMN IF NOT EXISTS active_ref smallint
             GENERATED ALWAYS AS (
                 CASE WHEN deleted = 0 THEN 0 ELSE NULL END
             ) STORED',
            table_name
        );
    END LOOP;
END $$;

DO $$
DECLARE
    relation record;
BEGIN
    FOR relation IN
        SELECT *
        FROM (VALUES
            ('erp_meal_record_item', 'record_id', 'erp_meal_record',
             'fk_erp_meal_record_item_record_live'),
            ('erp_meal_record_item', 'worker_id', 'erp_worker',
             'fk_erp_meal_record_item_worker_live'),
            ('erp_eng_change_order_worker', 'change_order_id', 'erp_eng_change_order',
             'fk_erp_eng_change_order_worker_change_order_live'),
            ('erp_eng_change_order_worker', 'worker_id', 'erp_worker',
             'fk_erp_eng_change_order_worker_worker_live'),
            ('erp_eng_change_order_worker', 'project_id', 'erp_project',
             'fk_erp_eng_change_order_worker_project_live'),
            ('erp_fin_reimburse_item', 'project_id', 'erp_project',
             'fk_erp_fin_reimburse_item_project_live'),
            ('erp_fin_reimburse_item', 'worker_id', 'erp_worker',
             'fk_erp_fin_reimburse_item_worker_live'),
            ('erp_fin_reimburse_item', 'team_id', 'erp_team',
             'fk_erp_fin_reimburse_item_team_live'),
            ('erp_fin_reimburse_item', 'machine_id', 'erp_machine',
             'fk_erp_fin_reimburse_item_machine_live'),
            ('erp_fin_invoice', 'project_id', 'erp_project',
             'fk_erp_fin_invoice_project_live'),
            ('erp_fin_invoice', 'contract_id', 'erp_contract',
             'fk_erp_fin_invoice_contract_live'),
            ('erp_machine', 'supplier_id', 'erp_supplier',
             'fk_erp_machine_supplier_live'),
            ('erp_machine_shift', 'supplier_id', 'erp_supplier',
             'fk_erp_machine_shift_supplier_live'),
            ('erp_machine_shift', 'project_id', 'erp_project',
             'fk_erp_machine_shift_project_live'),
            ('erp_machine_shift', 'machine_id', 'erp_machine',
             'fk_erp_machine_shift_machine_live'),
            ('erp_machine_shift', 'contract_id', 'erp_contract',
             'fk_erp_machine_shift_contract_live'),
            ('erp_machine_settlement', 'supplier_id', 'erp_supplier',
             'fk_erp_machine_settlement_supplier_live'),
            ('erp_machine_settlement', 'project_id', 'erp_project',
             'fk_erp_machine_settlement_project_live'),
            ('erp_machine_settlement', 'contract_id', 'erp_contract',
             'fk_erp_machine_settlement_contract_live'),
            ('erp_machine_settlement_item', 'project_id', 'erp_project',
             'fk_erp_machine_settlement_item_project_live'),
            ('erp_machine_settlement_item', 'machine_id', 'erp_machine',
             'fk_erp_machine_settlement_item_machine_live'),
            ('erp_work_log_item', 'worker_id', 'erp_worker',
             'fk_erp_work_log_item_worker_live'),
            ('erp_work_log_item', 'team_id', 'erp_team',
             'fk_erp_work_log_item_team_live'),
            ('erp_payroll_item', 'worker_id', 'erp_worker',
             'fk_erp_payroll_item_worker_live'),
            ('erp_payroll_item', 'team_id', 'erp_team',
             'fk_erp_payroll_item_team_live'),
            ('erp_payroll_item', 'project_id', 'erp_project',
             'fk_erp_payroll_item_project_live'),
            ('erp_team_member', 'team_id', 'erp_team',
             'fk_erp_team_member_team_live'),
            ('erp_team_member', 'worker_id', 'erp_worker',
             'fk_erp_team_member_worker_live'),
            ('erp_eng_rework', 'project_id', 'erp_project',
             'fk_erp_eng_rework_project_live'),
            ('erp_eng_rework', 'contract_id', 'erp_contract',
             'fk_erp_eng_rework_contract_live'),
            ('erp_eng_rework', 'supplier_id', 'erp_supplier',
             'fk_erp_eng_rework_supplier_live'),
            ('erp_eng_rework', 'team_id', 'erp_team',
             'fk_erp_eng_rework_team_live'),
            ('erp_eng_rework', 'worker_id', 'erp_worker',
             'fk_erp_eng_rework_worker_live'),
            ('erp_stock_record', 'project_id', 'erp_project',
             'fk_erp_stock_record_project_live'),
            ('erp_stock_record', 'warehouse_id', 'erp_warehouse',
             'fk_erp_stock_record_warehouse_live')
        ) AS values_table (
            child_table,
            child_column,
            parent_table,
            constraint_name
        )
    LOOP
        IF NOT EXISTS (
            SELECT 1
            FROM pg_constraint
            WHERE conname = relation.constraint_name
              AND conrelid = format(
                  '%I.%I',
                  current_schema(),
                  relation.child_table
              )::regclass
        ) THEN
            EXECUTE format(
                'ALTER TABLE %I ADD CONSTRAINT %I
                 FOREIGN KEY (%I, active_ref)
                 REFERENCES %I (id, deleted)
                 NOT VALID',
                relation.child_table,
                relation.constraint_name,
                relation.child_column,
                relation.parent_table
            );
        END IF;
    END LOOP;
END $$;

DO $$
DECLARE
    relation record;
BEGIN
    FOR relation IN
        SELECT *
        FROM (VALUES
            ('erp_meal_record_item', 'work_type_id', 'erp_work_type',
             'fk_erp_meal_record_item_work_type'),
            ('erp_work_log_item', 'work_type_id', 'erp_work_type',
             'fk_erp_work_log_item_work_type'),
            ('erp_payroll_item', 'work_type_id', 'erp_work_type',
             'fk_erp_payroll_item_work_type')
        ) AS values_table (
            child_table,
            child_column,
            parent_table,
            constraint_name
        )
    LOOP
        IF NOT EXISTS (
            SELECT 1
            FROM pg_constraint
            WHERE conname = relation.constraint_name
              AND conrelid = format(
                  '%I.%I',
                  current_schema(),
                  relation.child_table
              )::regclass
        ) THEN
            EXECUTE format(
                'ALTER TABLE %I ADD CONSTRAINT %I
                 FOREIGN KEY (%I)
                 REFERENCES %I (id)
                 NOT VALID',
                relation.child_table,
                relation.constraint_name,
                relation.child_column,
                relation.parent_table
            );
        END IF;
    END LOOP;
END $$;

-- 补齐外键子列索引；已有同等前缀索引的列不重复创建。
CREATE INDEX IF NOT EXISTS idx_erp_meal_record_item_worker_live
    ON erp_meal_record_item (worker_id, active_ref);
CREATE INDEX IF NOT EXISTS idx_erp_meal_record_item_work_type
    ON erp_meal_record_item (work_type_id);

CREATE INDEX IF NOT EXISTS idx_erp_eng_change_order_worker_worker_live
    ON erp_eng_change_order_worker (worker_id, active_ref);
CREATE INDEX IF NOT EXISTS idx_erp_eng_change_order_worker_project_live
    ON erp_eng_change_order_worker (project_id, active_ref);
CREATE INDEX IF NOT EXISTS idx_erp_eng_change_order_worker_work_type
    ON erp_eng_change_order_worker (work_type_id);

CREATE INDEX IF NOT EXISTS idx_erp_fin_reimburse_item_team_live
    ON erp_fin_reimburse_item (team_id, active_ref);

CREATE INDEX IF NOT EXISTS idx_erp_fin_invoice_contract_live
    ON erp_fin_invoice (contract_id, active_ref);

CREATE INDEX IF NOT EXISTS idx_erp_machine_shift_contract_live
    ON erp_machine_shift (contract_id, active_ref);

CREATE INDEX IF NOT EXISTS idx_erp_machine_settlement_contract_live
    ON erp_machine_settlement (contract_id, active_ref);

CREATE INDEX IF NOT EXISTS idx_erp_machine_settlement_item_machine_live
    ON erp_machine_settlement_item (machine_id, active_ref);

CREATE INDEX IF NOT EXISTS idx_erp_work_log_item_work_type
    ON erp_work_log_item (work_type_id);

CREATE INDEX IF NOT EXISTS idx_erp_payroll_item_team_live
    ON erp_payroll_item (team_id, active_ref);
CREATE INDEX IF NOT EXISTS idx_erp_payroll_item_work_type
    ON erp_payroll_item (work_type_id);

CREATE INDEX IF NOT EXISTS idx_erp_eng_rework_supplier_live
    ON erp_eng_rework (supplier_id, active_ref);
CREATE INDEX IF NOT EXISTS idx_erp_eng_rework_team_live
    ON erp_eng_rework (team_id, active_ref);
CREATE INDEX IF NOT EXISTS idx_erp_eng_rework_worker_live
    ON erp_eng_rework (worker_id, active_ref);

CREATE INDEX IF NOT EXISTS idx_erp_stock_record_project_live
    ON erp_stock_record (project_id, active_ref);
CREATE INDEX IF NOT EXISTS idx_erp_stock_record_warehouse_live
    ON erp_stock_record (warehouse_id, active_ref);

-- -----------------------------------------------------------------------------
-- 7. 只读核验视图：无法回填的确认人，以及历史有效行中的孤儿引用
-- -----------------------------------------------------------------------------
CREATE OR REPLACE VIEW v_erp_reference_integrity_audit AS
WITH issues AS (
    SELECT 'UNRESOLVED_CONFIRMER' AS issue_type,
           'erp_machine_shift' AS table_name,
           id::text AS record_id,
           confirmed_by AS detail
    FROM erp_machine_shift
    WHERE confirm_user_id IS NULL AND btrim(confirmed_by) <> ''
    UNION ALL
    SELECT 'UNRESOLVED_CONFIRMER',
           'erp_machine_settlement',
           id::text,
           confirmed_by
    FROM erp_machine_settlement
    WHERE confirm_user_id IS NULL AND btrim(confirmed_by) <> ''
    UNION ALL
    SELECT 'UNRESOLVED_CONFIRMER',
           'erp_eng_change_order',
           id::text,
           confirmed_by
    FROM erp_eng_change_order
    WHERE confirm_user_id IS NULL AND btrim(confirmed_by) <> ''
    UNION ALL
    SELECT 'UNRESOLVED_CONFIRMER',
           'erp_eng_daily_measure',
           id::text,
           confirmed_by
    FROM erp_eng_daily_measure
    WHERE confirm_user_id IS NULL AND btrim(confirmed_by) <> ''
    UNION ALL
    SELECT 'UNRESOLVED_CONFIRMER',
           'erp_eng_rework',
           id::text,
           confirmed_by
    FROM erp_eng_rework
    WHERE confirm_user_id IS NULL AND btrim(confirmed_by) <> ''
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_meal_record_item.record_id',
           child.id::text,
           'record_id=' || child.record_id
    FROM erp_meal_record_item child
    LEFT JOIN erp_meal_record parent
      ON parent.id = child.record_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.record_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_meal_record_item.worker_id',
           child.id::text,
           'worker_id=' || child.worker_id
    FROM erp_meal_record_item child
    LEFT JOIN erp_worker parent
      ON parent.id = child.worker_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.worker_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_eng_change_order_worker.change_order_id',
           child.id::text,
           'change_order_id=' || child.change_order_id
    FROM erp_eng_change_order_worker child
    LEFT JOIN erp_eng_change_order parent
      ON parent.id = child.change_order_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.change_order_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_eng_change_order_worker.worker_id',
           child.id::text,
           'worker_id=' || child.worker_id
    FROM erp_eng_change_order_worker child
    LEFT JOIN erp_worker parent
      ON parent.id = child.worker_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.worker_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_eng_change_order_worker.project_id',
           child.id::text,
           'project_id=' || child.project_id
    FROM erp_eng_change_order_worker child
    LEFT JOIN erp_project parent
      ON parent.id = child.project_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.project_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_fin_reimburse_item.project_id',
           child.id::text,
           'project_id=' || child.project_id
    FROM erp_fin_reimburse_item child
    LEFT JOIN erp_project parent
      ON parent.id = child.project_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.project_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_fin_reimburse_item.worker_id',
           child.id::text,
           'worker_id=' || child.worker_id
    FROM erp_fin_reimburse_item child
    LEFT JOIN erp_worker parent
      ON parent.id = child.worker_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.worker_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_fin_reimburse_item.team_id',
           child.id::text,
           'team_id=' || child.team_id
    FROM erp_fin_reimburse_item child
    LEFT JOIN erp_team parent
      ON parent.id = child.team_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.team_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_fin_reimburse_item.machine_id',
           child.id::text,
           'machine_id=' || child.machine_id
    FROM erp_fin_reimburse_item child
    LEFT JOIN erp_machine parent
      ON parent.id = child.machine_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.machine_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_fin_invoice.project_id',
           child.id::text,
           'project_id=' || child.project_id
    FROM erp_fin_invoice child
    LEFT JOIN erp_project parent
      ON parent.id = child.project_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.project_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_fin_invoice.contract_id',
           child.id::text,
           'contract_id=' || child.contract_id
    FROM erp_fin_invoice child
    LEFT JOIN erp_contract parent
      ON parent.id = child.contract_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.contract_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_machine.supplier_id',
           child.id::text,
           'supplier_id=' || child.supplier_id
    FROM erp_machine child
    LEFT JOIN erp_supplier parent
      ON parent.id = child.supplier_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.supplier_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_machine_shift.supplier_id',
           child.id::text,
           'supplier_id=' || child.supplier_id
    FROM erp_machine_shift child
    LEFT JOIN erp_supplier parent
      ON parent.id = child.supplier_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.supplier_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_machine_shift.project_id',
           child.id::text,
           'project_id=' || child.project_id
    FROM erp_machine_shift child
    LEFT JOIN erp_project parent
      ON parent.id = child.project_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.project_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_machine_shift.machine_id',
           child.id::text,
           'machine_id=' || child.machine_id
    FROM erp_machine_shift child
    LEFT JOIN erp_machine parent
      ON parent.id = child.machine_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.machine_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_machine_shift.contract_id',
           child.id::text,
           'contract_id=' || child.contract_id
    FROM erp_machine_shift child
    LEFT JOIN erp_contract parent
      ON parent.id = child.contract_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.contract_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_machine_settlement.supplier_id',
           child.id::text,
           'supplier_id=' || child.supplier_id
    FROM erp_machine_settlement child
    LEFT JOIN erp_supplier parent
      ON parent.id = child.supplier_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.supplier_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_machine_settlement.project_id',
           child.id::text,
           'project_id=' || child.project_id
    FROM erp_machine_settlement child
    LEFT JOIN erp_project parent
      ON parent.id = child.project_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.project_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_machine_settlement.contract_id',
           child.id::text,
           'contract_id=' || child.contract_id
    FROM erp_machine_settlement child
    LEFT JOIN erp_contract parent
      ON parent.id = child.contract_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.contract_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_machine_settlement_item.project_id',
           child.id::text,
           'project_id=' || child.project_id
    FROM erp_machine_settlement_item child
    LEFT JOIN erp_project parent
      ON parent.id = child.project_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.project_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_machine_settlement_item.machine_id',
           child.id::text,
           'machine_id=' || child.machine_id
    FROM erp_machine_settlement_item child
    LEFT JOIN erp_machine parent
      ON parent.id = child.machine_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.machine_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_work_log_item.worker_id',
           child.id::text,
           'worker_id=' || child.worker_id
    FROM erp_work_log_item child
    LEFT JOIN erp_worker parent
      ON parent.id = child.worker_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.worker_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_work_log_item.team_id',
           child.id::text,
           'team_id=' || child.team_id
    FROM erp_work_log_item child
    LEFT JOIN erp_team parent
      ON parent.id = child.team_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.team_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_payroll_item.worker_id',
           child.id::text,
           'worker_id=' || child.worker_id
    FROM erp_payroll_item child
    LEFT JOIN erp_worker parent
      ON parent.id = child.worker_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.worker_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_payroll_item.team_id',
           child.id::text,
           'team_id=' || child.team_id
    FROM erp_payroll_item child
    LEFT JOIN erp_team parent
      ON parent.id = child.team_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.team_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_payroll_item.project_id',
           child.id::text,
           'project_id=' || child.project_id
    FROM erp_payroll_item child
    LEFT JOIN erp_project parent
      ON parent.id = child.project_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.project_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_team_member.team_id',
           child.id::text,
           'team_id=' || child.team_id
    FROM erp_team_member child
    LEFT JOIN erp_team parent
      ON parent.id = child.team_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.team_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_team_member.worker_id',
           child.id::text,
           'worker_id=' || child.worker_id
    FROM erp_team_member child
    LEFT JOIN erp_worker parent
      ON parent.id = child.worker_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.worker_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_eng_rework.project_id',
           child.id::text,
           'project_id=' || child.project_id
    FROM erp_eng_rework child
    LEFT JOIN erp_project parent
      ON parent.id = child.project_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.project_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_eng_rework.contract_id',
           child.id::text,
           'contract_id=' || child.contract_id
    FROM erp_eng_rework child
    LEFT JOIN erp_contract parent
      ON parent.id = child.contract_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.contract_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_eng_rework.supplier_id',
           child.id::text,
           'supplier_id=' || child.supplier_id
    FROM erp_eng_rework child
    LEFT JOIN erp_supplier parent
      ON parent.id = child.supplier_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.supplier_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_eng_rework.team_id',
           child.id::text,
           'team_id=' || child.team_id
    FROM erp_eng_rework child
    LEFT JOIN erp_team parent
      ON parent.id = child.team_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.team_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_eng_rework.worker_id',
           child.id::text,
           'worker_id=' || child.worker_id
    FROM erp_eng_rework child
    LEFT JOIN erp_worker parent
      ON parent.id = child.worker_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.worker_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_stock_record.project_id',
           child.id::text,
           'project_id=' || child.project_id
    FROM erp_stock_record child
    LEFT JOIN erp_project parent
      ON parent.id = child.project_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.project_id IS NOT NULL
      AND parent.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_stock_record.warehouse_id',
           child.id::text,
           'warehouse_id=' || child.warehouse_id
    FROM erp_stock_record child
    LEFT JOIN erp_warehouse parent
      ON parent.id = child.warehouse_id AND parent.deleted = 0
    WHERE child.deleted = 0
      AND child.warehouse_id IS NOT NULL
      AND parent.id IS NULL
)
SELECT issue_type,
       table_name,
       record_id,
       detail,
       COUNT(*) OVER (PARTITION BY issue_type, table_name) AS issue_count
FROM issues;
