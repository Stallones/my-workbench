-- =============================================================================
-- V74: ERP 全库引用完整性收口、余额 CHECK 与零行退役守卫
--   1. 零行退役守卫：若 8 张退役表仍存在有效数据（deleted = 0）则立即中止
--   2. 停用并隐藏已退役菜单（721/728/31016/31148-31152），软删除角色菜单授权
--   3. 为全部活跃父表补齐 UNIQUE (id, deleted)（以及 erp_agent_session(session_key, deleted)）
--   4. 为子表补齐 active_ref 生成列与 (col, active_ref) 复合外键（NOT VALID）+ 必要子列索引
--      注：业务哨兵 0 列（cost_code_id、采购/计价 contract_id）不加外键，保持现有语义
--   5. 为应收/收款/质保金/报销补齐算术平衡与非负 CHECK（NOT VALID）
--   6. 新增只读核验视图 v_erp_schema_integrity_closure_audit（4 列同 V71 口径）
-- =============================================================================

SET lock_timeout = '5s';

-- -----------------------------------------------------------------------------
-- 1. 零行退役守卫（FinancePayment/Receipt/Loan/WorkRate/ProjectDoc）
-- -----------------------------------------------------------------------------
DO $$
DECLARE
    retired_table text;
    active_count bigint;
BEGIN
    FOREACH retired_table IN ARRAY ARRAY[
        'erp_finance_payment',
        'erp_finance_payment_item',
        'erp_finance_receipt',
        'erp_finance_receipt_item',
        'erp_fin_loan',
        'erp_fin_loan_offset',
        'erp_work_rate',
        'erp_project_doc'
    ]
    LOOP
        IF EXISTS (
            SELECT 1
            FROM information_schema.tables
            WHERE table_schema = current_schema()
              AND table_name = retired_table
        ) THEN
            EXECUTE format('SELECT count(*) FROM %I WHERE deleted = 0', retired_table)
                INTO active_count;
            IF active_count > 0 THEN
                RAISE EXCEPTION 'V74 aborted: retired table % still has % active row(s)',
                    retired_table, active_count;
            END IF;
        END IF;
    END LOOP;
END $$;

-- -----------------------------------------------------------------------------
-- 2. 停用并隐藏已退役菜单及授权（幂等）
-- -----------------------------------------------------------------------------
UPDATE system_menu
SET status = 1,
    visible = false,
    update_time = CURRENT_TIMESTAMP
WHERE id IN (721, 728, 31016, 31148, 31149, 31150, 31151, 31152)
  AND (status <> 1 OR visible <> false);

UPDATE system_role_menu
SET deleted = 1,
    update_time = CURRENT_TIMESTAMP
WHERE menu_id IN (721, 728, 31016, 31148, 31149, 31150, 31151, 31152)
  AND deleted = 0;

-- -----------------------------------------------------------------------------
-- 3. 父表补齐 UNIQUE (id, deleted) 与 erp_agent_session(session_key, deleted)
-- -----------------------------------------------------------------------------
DO $$
DECLARE
    table_name text;
    constraint_name text;
BEGIN
    FOREACH table_name IN ARRAY ARRAY[
        'erp_fin_reimburse',
        'erp_fin_payment',
        'erp_fin_payment_item',
        'erp_fin_measurement',
        'erp_fin_receivable',
        'erp_fin_owner_receipt',
        'erp_fin_retention',
        'erp_fin_reconciliation',
        'erp_fin_payment_plan',
        'erp_purchase_order',
        'erp_purchase_order_items',
        'erp_purchase_in',
        'erp_purchase_in_items',
        'erp_purchase_return',
        'erp_purchase_catalog',
        'erp_stock_batch',
        'erp_stock_batch_item',
        'erp_stock_in',
        'erp_stock_in_item',
        'erp_stock_out',
        'erp_stock_aux_consume',
        'erp_eng_daily_measure',
        'erp_eng_rework',
        'erp_construction_log',
        'erp_work_log',
        'erp_payroll',
        'erp_engineering_consumption'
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

    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'uk_erp_agent_session_key_del'
          AND conrelid = format('%I.%I', current_schema(), 'erp_agent_session')::regclass
    ) THEN
        ALTER TABLE erp_agent_session
            ADD CONSTRAINT uk_erp_agent_session_key_del UNIQUE (session_key, deleted);
    END IF;
END $$;

-- -----------------------------------------------------------------------------
-- 4. 子表补齐 active_ref 生成列与 (col, active_ref) 复合外键（NOT VALID）
-- -----------------------------------------------------------------------------
DO $$
DECLARE
    table_name text;
BEGIN
    FOREACH table_name IN ARRAY ARRAY[
        'erp_fin_reimburse',
        'erp_fin_reimburse_item',
        'erp_fin_reimburse_purchase_in',
        'erp_fin_payment',
        'erp_fin_payment_item',
        'erp_fin_payment_item_project',
        'erp_fin_account_opening',
        'erp_fin_account_transfer',
        'erp_fin_other_entry',
        'erp_fin_measurement',
        'erp_fin_measurement_item',
        'erp_fin_receivable',
        'erp_fin_owner_receipt',
        'erp_fin_receipt_allocation',
        'erp_fin_retention',
        'erp_fin_retention_adjustment',
        'erp_fin_retention_release',
        'erp_fin_reconciliation',
        'erp_fin_reconciliation_item',
        'erp_fin_payment_plan',
        'erp_eng_change_order',
        'erp_eng_change_order_item',
        'erp_eng_daily_measure',
        'erp_eng_daily_measure_item',
        'erp_eng_rework_item',
        'erp_construction_log',
        'erp_construction_log_material',
        'erp_contract',
        'erp_pricing_item',
        'erp_project_cost',
        'erp_project_warehouse',
        'erp_project_member',
        'erp_work_log',
        'erp_work_log_item',
        'erp_payroll_item',
        'erp_meal_record',
        'erp_purchase_catalog',
        'erp_purchase_order',
        'erp_purchase_order_items',
        'erp_purchase_in',
        'erp_purchase_in_items',
        'erp_purchase_return',
        'erp_purchase_return_items',
        'erp_stock',
        'erp_stock_batch',
        'erp_stock_batch_item',
        'erp_stock_in',
        'erp_stock_in_item',
        'erp_stock_out',
        'erp_stock_out_item',
        'erp_stock_aux_consume',
        'erp_stock_aux_consume_item',
        'erp_engineering_consumption',
        'erp_agent_session',
        'erp_agent_turn_log'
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
            -- Finance core
            ('erp_fin_reimburse', 'project_id', 'erp_project', 'id', 'fk_reimb_proj_live'),
            ('erp_fin_reimburse', 'payroll_id', 'erp_payroll', 'id', 'fk_reimb_payroll_live'),
            ('erp_fin_reimburse', 'payment_id', 'erp_fin_payment', 'id', 'fk_reimb_pay_live'),
            ('erp_fin_reimburse_item', 'reimburse_id', 'erp_fin_reimburse', 'id', 'fk_reimb_item_hdr_live'),
            ('erp_fin_reimburse_purchase_in', 'reimburse_id', 'erp_fin_reimburse', 'id', 'fk_reimb_pin_hdr_live'),
            ('erp_fin_reimburse_purchase_in', 'purchase_in_id', 'erp_purchase_in', 'id', 'fk_reimb_pin_in_live'),
            ('erp_fin_payment', 'account_id', 'erp_account', 'id', 'fk_pay_acct_live'),
            ('erp_fin_payment', 'project_id', 'erp_project', 'id', 'fk_pay_proj_live'),
            ('erp_fin_payment_item', 'payment_id', 'erp_fin_payment', 'id', 'fk_pay_item_hdr_live'),
            ('erp_fin_payment_item', 'project_id', 'erp_project', 'id', 'fk_pay_item_proj_live'),
            ('erp_fin_payment_item_project', 'payment_id', 'erp_fin_payment', 'id', 'fk_pay_ip_hdr_live'),
            ('erp_fin_payment_item_project', 'payment_item_id', 'erp_fin_payment_item', 'id', 'fk_pay_ip_item_live'),
            ('erp_fin_payment_item_project', 'project_id', 'erp_project', 'id', 'fk_pay_ip_proj_live'),
            ('erp_fin_account_opening', 'account_id', 'erp_account', 'id', 'fk_acct_open_acct_live'),
            ('erp_fin_account_transfer', 'from_account_id', 'erp_account', 'id', 'fk_acct_xfer_from_live'),
            ('erp_fin_account_transfer', 'to_account_id', 'erp_account', 'id', 'fk_acct_xfer_to_live'),
            ('erp_fin_other_entry', 'account_id', 'erp_account', 'id', 'fk_other_acct_live'),
            ('erp_fin_other_entry', 'project_id', 'erp_project', 'id', 'fk_other_proj_live'),
            -- Owner finance
            ('erp_fin_measurement', 'project_id', 'erp_project', 'id', 'fk_meas_proj_live'),
            ('erp_fin_measurement', 'contract_id', 'erp_contract', 'id', 'fk_meas_contract_live'),
            ('erp_fin_measurement', 'payment_plan_id', 'erp_fin_payment_plan', 'id', 'fk_meas_plan_live'),
            ('erp_fin_measurement', 'receivable_id', 'erp_fin_receivable', 'id', 'fk_meas_recv_live'),
            ('erp_fin_measurement_item', 'measurement_id', 'erp_fin_measurement', 'id', 'fk_meas_item_hdr_live'),
            ('erp_fin_measurement_item', 'project_id', 'erp_project', 'id', 'fk_meas_item_proj_live'),
            ('erp_fin_receivable', 'project_id', 'erp_project', 'id', 'fk_recv_proj_live'),
            ('erp_fin_receivable', 'contract_id', 'erp_contract', 'id', 'fk_recv_contract_live'),
            ('erp_fin_receivable', 'customer_id', 'erp_customer', 'id', 'fk_recv_cust_live'),
            ('erp_fin_receivable', 'payment_plan_id', 'erp_fin_payment_plan', 'id', 'fk_recv_plan_live'),
            ('erp_fin_owner_receipt', 'project_id', 'erp_project', 'id', 'fk_orec_proj_live'),
            ('erp_fin_owner_receipt', 'contract_id', 'erp_contract', 'id', 'fk_orec_contract_live'),
            ('erp_fin_owner_receipt', 'customer_id', 'erp_customer', 'id', 'fk_orec_cust_live'),
            ('erp_fin_owner_receipt', 'account_id', 'erp_account', 'id', 'fk_orec_acct_live'),
            ('erp_fin_receipt_allocation', 'receipt_id', 'erp_fin_owner_receipt', 'id', 'fk_ralloc_rec_live'),
            ('erp_fin_receipt_allocation', 'receivable_id', 'erp_fin_receivable', 'id', 'fk_ralloc_recv_live'),
            ('erp_fin_receipt_allocation', 'project_id', 'erp_project', 'id', 'fk_ralloc_proj_live'),
            ('erp_fin_retention', 'project_id', 'erp_project', 'id', 'fk_ret_proj_live'),
            ('erp_fin_retention', 'contract_id', 'erp_contract', 'id', 'fk_ret_contract_live'),
            ('erp_fin_retention_adjustment', 'retention_id', 'erp_fin_retention', 'id', 'fk_ret_adj_hdr_live'),
            ('erp_fin_retention_adjustment', 'project_id', 'erp_project', 'id', 'fk_ret_adj_proj_live'),
            ('erp_fin_retention_adjustment', 'contract_id', 'erp_contract', 'id', 'fk_ret_adj_contract_live'),
            ('erp_fin_retention_release', 'retention_id', 'erp_fin_retention', 'id', 'fk_ret_rel_hdr_live'),
            ('erp_fin_retention_release', 'project_id', 'erp_project', 'id', 'fk_ret_rel_proj_live'),
            ('erp_fin_retention_release', 'contract_id', 'erp_contract', 'id', 'fk_ret_rel_contract_live'),
            ('erp_fin_retention_release', 'receivable_id', 'erp_fin_receivable', 'id', 'fk_ret_rel_recv_live'),
            ('erp_fin_reconciliation', 'project_id', 'erp_project', 'id', 'fk_recon_proj_live'),
            ('erp_fin_reconciliation', 'contract_id', 'erp_contract', 'id', 'fk_recon_contract_live'),
            ('erp_fin_reconciliation', 'customer_id', 'erp_customer', 'id', 'fk_recon_cust_live'),
            ('erp_fin_reconciliation_item', 'reconciliation_id', 'erp_fin_reconciliation', 'id', 'fk_recon_item_hdr_live'),
            ('erp_fin_payment_plan', 'project_id', 'erp_project', 'id', 'fk_pplan_proj_live'),
            ('erp_fin_payment_plan', 'contract_id', 'erp_contract', 'id', 'fk_pplan_contract_live'),
            ('erp_fin_payment_plan', 'receivable_id', 'erp_fin_receivable', 'id', 'fk_pplan_recv_live'),
            -- Engineering & Construction Log
            ('erp_eng_change_order', 'project_id', 'erp_project', 'id', 'fk_chg_proj_live'),
            ('erp_eng_change_order', 'contract_id', 'erp_contract', 'id', 'fk_chg_contract_live'),
            ('erp_eng_change_order', 'measurement_id', 'erp_fin_measurement', 'id', 'fk_chg_meas_live'),
            ('erp_eng_change_order_item', 'change_order_id', 'erp_eng_change_order', 'id', 'fk_chg_item_hdr_live'),
            ('erp_eng_change_order_item', 'project_id', 'erp_project', 'id', 'fk_chg_item_proj_live'),
            ('erp_eng_daily_measure', 'project_id', 'erp_project', 'id', 'fk_dmeas_proj_live'),
            ('erp_eng_daily_measure', 'contract_id', 'erp_contract', 'id', 'fk_dmeas_contract_live'),
            ('erp_eng_daily_measure', 'warehouse_id', 'erp_warehouse', 'id', 'fk_dmeas_wh_live'),
            ('erp_eng_daily_measure', 'measurement_id', 'erp_fin_measurement', 'id', 'fk_dmeas_meas_live'),
            ('erp_eng_daily_measure_item', 'daily_measure_id', 'erp_eng_daily_measure', 'id', 'fk_dmeas_item_hdr_live'),
            ('erp_eng_daily_measure_item', 'project_id', 'erp_project', 'id', 'fk_dmeas_item_proj_live'),
            ('erp_eng_rework_item', 'rework_id', 'erp_eng_rework', 'id', 'fk_rework_item_hdr_live'),
            ('erp_eng_rework_item', 'project_id', 'erp_project', 'id', 'fk_rework_item_proj_live'),
            ('erp_construction_log', 'project_id', 'erp_project', 'id', 'fk_clog_proj_live'),
            ('erp_construction_log_material', 'log_id', 'erp_construction_log', 'id', 'fk_clog_mat_hdr_live'),
            ('erp_construction_log_material', 'source_stock_in_id', 'erp_stock_in', 'id', 'fk_clog_mat_sin_live'),
            ('erp_construction_log_material', 'source_stock_in_item_id', 'erp_stock_in_item', 'id', 'fk_clog_mat_sini_live'),
            -- Project / Pricing / Cost / Labor
            ('erp_contract', 'project_id', 'erp_project', 'id', 'fk_contract_proj_live'),
            ('erp_contract', 'parent_contract_id', 'erp_contract', 'id', 'fk_contract_parent_live'),
            ('erp_pricing_item', 'project_id', 'erp_project', 'id', 'fk_pricing_proj_live'),
            ('erp_project_cost', 'project_id', 'erp_project', 'id', 'fk_pcost_proj_live'),
            ('erp_project_warehouse', 'project_id', 'erp_project', 'id', 'fk_pwh_proj_live'),
            ('erp_project_warehouse', 'warehouse_id', 'erp_warehouse', 'id', 'fk_pwh_wh_live'),
            ('erp_project_member', 'project_id', 'erp_project', 'id', 'fk_pmem_proj_live'),
            ('erp_work_log', 'project_id', 'erp_project', 'id', 'fk_wlog_proj_live'),
            ('erp_work_log', 'team_id', 'erp_team', 'id', 'fk_wlog_team_live'),
            ('erp_work_log_item', 'log_id', 'erp_work_log', 'id', 'fk_wlog_item_hdr_live'),
            ('erp_work_log_item', 'payroll_id', 'erp_payroll', 'id', 'fk_wlog_item_pay_live'),
            ('erp_payroll_item', 'payroll_id', 'erp_payroll', 'id', 'fk_payroll_item_hdr_live'),
            ('erp_meal_record', 'project_id', 'erp_project', 'id', 'fk_meal_proj_live'),
            -- Purchase & Stock
            ('erp_purchase_catalog', 'supplier_id', 'erp_supplier', 'id', 'fk_pcat_supp_live'),
            ('erp_purchase_order', 'supplier_id', 'erp_supplier', 'id', 'fk_po_supp_live'),
            ('erp_purchase_order', 'account_id', 'erp_account', 'id', 'fk_po_acct_live'),
            ('erp_purchase_order', 'project_id', 'erp_project', 'id', 'fk_po_proj_live'),
            ('erp_purchase_order', 'warehouse_id', 'erp_warehouse', 'id', 'fk_po_wh_live'),
            ('erp_purchase_order_items', 'order_id', 'erp_purchase_order', 'id', 'fk_poi_hdr_live'),
            ('erp_purchase_order_items', 'catalog_id', 'erp_purchase_catalog', 'id', 'fk_poi_cat_live'),
            ('erp_purchase_in', 'supplier_id', 'erp_supplier', 'id', 'fk_pin_supp_live'),
            ('erp_purchase_in', 'account_id', 'erp_account', 'id', 'fk_pin_acct_live'),
            ('erp_purchase_in', 'order_id', 'erp_purchase_order', 'id', 'fk_pin_po_live'),
            ('erp_purchase_in', 'project_id', 'erp_project', 'id', 'fk_pin_proj_live'),
            ('erp_purchase_in', 'warehouse_id', 'erp_warehouse', 'id', 'fk_pin_wh_live'),
            ('erp_purchase_in', 'advance_reimburse_id', 'erp_fin_reimburse', 'id', 'fk_pin_reimb_live'),
            ('erp_purchase_in_items', 'in_id', 'erp_purchase_in', 'id', 'fk_pini_hdr_live'),
            ('erp_purchase_in_items', 'order_item_id', 'erp_purchase_order_items', 'id', 'fk_pini_poi_live'),
            ('erp_purchase_in_items', 'warehouse_id', 'erp_warehouse', 'id', 'fk_pini_wh_live'),
            ('erp_purchase_in_items', 'catalog_id', 'erp_purchase_catalog', 'id', 'fk_pini_cat_live'),
            ('erp_purchase_return', 'supplier_id', 'erp_supplier', 'id', 'fk_pret_supp_live'),
            ('erp_purchase_return', 'account_id', 'erp_account', 'id', 'fk_pret_acct_live'),
            ('erp_purchase_return', 'order_id', 'erp_purchase_order', 'id', 'fk_pret_po_live'),
            ('erp_purchase_return', 'project_id', 'erp_project', 'id', 'fk_pret_proj_live'),
            ('erp_purchase_return', 'warehouse_id', 'erp_warehouse', 'id', 'fk_pret_wh_live'),
            ('erp_purchase_return_items', 'return_id', 'erp_purchase_return', 'id', 'fk_preti_hdr_live'),
            ('erp_purchase_return_items', 'order_item_id', 'erp_purchase_order_items', 'id', 'fk_preti_poi_live'),
            ('erp_purchase_return_items', 'warehouse_id', 'erp_warehouse', 'id', 'fk_preti_wh_live'),
            ('erp_purchase_return_items', 'source_purchase_in_item_id', 'erp_purchase_in_items', 'id', 'fk_preti_pini_live'),
            ('erp_purchase_return_items', 'catalog_id', 'erp_purchase_catalog', 'id', 'fk_preti_cat_live'),
            ('erp_stock', 'warehouse_id', 'erp_warehouse', 'id', 'fk_stock_wh_live'),
            ('erp_stock', 'project_id', 'erp_project', 'id', 'fk_stock_proj_live'),
            ('erp_stock_batch', 'project_id', 'erp_project', 'id', 'fk_sbatch_proj_live'),
            ('erp_stock_batch', 'warehouse_id', 'erp_warehouse', 'id', 'fk_sbatch_wh_live'),
            ('erp_stock_batch_item', 'batch_id', 'erp_stock_batch', 'id', 'fk_sbatchi_hdr_live'),
            ('erp_stock_in', 'supplier_id', 'erp_supplier', 'id', 'fk_sin_supp_live'),
            ('erp_stock_in', 'customer_id', 'erp_customer', 'id', 'fk_sin_cust_live'),
            ('erp_stock_in', 'project_id', 'erp_project', 'id', 'fk_sin_proj_live'),
            ('erp_stock_in', 'warehouse_id', 'erp_warehouse', 'id', 'fk_sin_wh_live'),
            ('erp_stock_in_item', 'in_id', 'erp_stock_in', 'id', 'fk_sini_hdr_live'),
            ('erp_stock_in_item', 'warehouse_id', 'erp_warehouse', 'id', 'fk_sini_wh_live'),
            ('erp_stock_out', 'customer_id', 'erp_customer', 'id', 'fk_sout_cust_live'),
            ('erp_stock_out', 'project_id', 'erp_project', 'id', 'fk_sout_proj_live'),
            ('erp_stock_out', 'warehouse_id', 'erp_warehouse', 'id', 'fk_sout_wh_live'),
            ('erp_stock_out_item', 'out_id', 'erp_stock_out', 'id', 'fk_souti_hdr_live'),
            ('erp_stock_out_item', 'warehouse_id', 'erp_warehouse', 'id', 'fk_souti_wh_live'),
            ('erp_stock_out_item', 'consumption_id', 'erp_engineering_consumption', 'id', 'fk_souti_cons_live'),
            ('erp_stock_out_item', 'batch_item_id', 'erp_stock_batch_item', 'id', 'fk_souti_bi_live'),
            ('erp_stock_aux_consume', 'project_id', 'erp_project', 'id', 'fk_saux_proj_live'),
            ('erp_stock_aux_consume', 'warehouse_id', 'erp_warehouse', 'id', 'fk_saux_wh_live'),
            ('erp_stock_aux_consume', 'source_purchase_in_id', 'erp_purchase_in', 'id', 'fk_saux_pin_live'),
            ('erp_stock_aux_consume_item', 'consume_id', 'erp_stock_aux_consume', 'id', 'fk_sauxi_hdr_live'),
            ('erp_stock_aux_consume_item', 'catalog_id', 'erp_purchase_catalog', 'id', 'fk_sauxi_cat_live'),
            ('erp_engineering_consumption', 'project_id', 'erp_project', 'id', 'fk_econs_proj_live'),
            ('erp_engineering_consumption', 'warehouse_id', 'erp_warehouse', 'id', 'fk_econs_wh_live'),
            -- Agent
            ('erp_agent_session', 'project_id', 'erp_project', 'id', 'fk_asess_proj_live'),
            ('erp_agent_turn_log', 'session_key', 'erp_agent_session', 'session_key', 'fk_aturn_sess_live')
        ) AS t (child_table, child_col, parent_table, parent_col, constraint_name)
    LOOP
        IF NOT EXISTS (
            SELECT 1
            FROM pg_constraint
            WHERE conname = relation.constraint_name
              AND conrelid = format('%I.%I', current_schema(), relation.child_table)::regclass
        ) THEN
            EXECUTE format(
                'ALTER TABLE %I ADD CONSTRAINT %I
                 FOREIGN KEY (%I, active_ref)
                 REFERENCES %I (%I, deleted)
                 NOT VALID',
                relation.child_table,
                relation.constraint_name,
                relation.child_col,
                relation.parent_table,
                relation.parent_col
            );
        END IF;
    END LOOP;
END $$;

-- 补齐关键子列索引（聚焦高频父子联表与外键删除校验路径）
CREATE INDEX IF NOT EXISTS idx_reimb_item_hdr_live
    ON erp_fin_reimburse_item (reimburse_id, active_ref);
CREATE INDEX IF NOT EXISTS idx_pay_item_hdr_live
    ON erp_fin_payment_item (payment_id, active_ref);
CREATE INDEX IF NOT EXISTS idx_pay_ip_item_live
    ON erp_fin_payment_item_project (payment_item_id, active_ref);
CREATE INDEX IF NOT EXISTS idx_meas_item_hdr_live
    ON erp_fin_measurement_item (measurement_id, active_ref);
CREATE INDEX IF NOT EXISTS idx_ralloc_rec_live
    ON erp_fin_receipt_allocation (receipt_id, active_ref);
CREATE INDEX IF NOT EXISTS idx_ralloc_recv_live
    ON erp_fin_receipt_allocation (receivable_id, active_ref);
CREATE INDEX IF NOT EXISTS idx_poi_hdr_live
    ON erp_purchase_order_items (order_id, active_ref);
CREATE INDEX IF NOT EXISTS idx_pini_hdr_live
    ON erp_purchase_in_items (in_id, active_ref);
CREATE INDEX IF NOT EXISTS idx_preti_hdr_live
    ON erp_purchase_return_items (return_id, active_ref);
CREATE INDEX IF NOT EXISTS idx_sbatchi_hdr_live
    ON erp_stock_batch_item (batch_id, active_ref);
CREATE INDEX IF NOT EXISTS idx_clog_mat_hdr_live
    ON erp_construction_log_material (log_id, active_ref);
CREATE INDEX IF NOT EXISTS idx_aturn_sess_live
    ON erp_agent_turn_log (session_key, active_ref);

-- -----------------------------------------------------------------------------
-- 5. 财务余额与非负 CHECK 约束（NOT VALID）
-- -----------------------------------------------------------------------------
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'chk_erp_fin_receivable_balance'
          AND conrelid = format('%I.%I', current_schema(), 'erp_fin_receivable')::regclass
    ) THEN
        ALTER TABLE erp_fin_receivable
            ADD CONSTRAINT chk_erp_fin_receivable_balance
            CHECK (amount >= 0
                AND received_amount >= 0
                AND unreceived_amount >= 0
                AND received_amount + unreceived_amount = amount)
            NOT VALID;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'chk_erp_fin_owner_receipt_allocation'
          AND conrelid = format('%I.%I', current_schema(), 'erp_fin_owner_receipt')::regclass
    ) THEN
        ALTER TABLE erp_fin_owner_receipt
            ADD CONSTRAINT chk_erp_fin_owner_receipt_allocation
            CHECK (allocated_amount >= 0
                AND unallocated_amount >= 0
                AND allocated_amount + unallocated_amount = amount)
            NOT VALID;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'chk_erp_fin_retention_balance'
          AND conrelid = format('%I.%I', current_schema(), 'erp_fin_retention')::regclass
    ) THEN
        ALTER TABLE erp_fin_retention
            ADD CONSTRAINT chk_erp_fin_retention_balance
            CHECK (balance_amount = retained_amount + adjusted_amount - released_amount)
            NOT VALID;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'chk_erp_fin_reimburse_amounts'
          AND conrelid = format('%I.%I', current_schema(), 'erp_fin_reimburse')::regclass
    ) THEN
        ALTER TABLE erp_fin_reimburse
            ADD CONSTRAINT chk_erp_fin_reimburse_amounts
            CHECK (total_amount >= 0
                AND approved_amount >= 0
                AND paid_amount >= 0)
            NOT VALID;
    END IF;
END $$;

-- -----------------------------------------------------------------------------
-- 6. 只读核验视图：V74 新增核心主子表孤儿引用审计（4 列与 V71 视图一致）
-- -----------------------------------------------------------------------------
CREATE OR REPLACE VIEW v_erp_schema_integrity_closure_audit AS
WITH issues AS (
    SELECT 'HISTORICAL_ORPHAN_REFERENCE' AS issue_type,
           'erp_fin_reimburse_item.reimburse_id' AS table_name,
           c.id::text AS record_id,
           'reimburse_id=' || c.reimburse_id AS detail
    FROM erp_fin_reimburse_item c
    LEFT JOIN erp_fin_reimburse p ON p.id = c.reimburse_id AND p.deleted = 0
    WHERE c.deleted = 0 AND p.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_fin_payment_item.payment_id',
           c.id::text,
           'payment_id=' || c.payment_id
    FROM erp_fin_payment_item c
    LEFT JOIN erp_fin_payment p ON p.id = c.payment_id AND p.deleted = 0
    WHERE c.deleted = 0 AND p.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_fin_payment_item_project.payment_item_id',
           c.id::text,
           'payment_item_id=' || c.payment_item_id
    FROM erp_fin_payment_item_project c
    LEFT JOIN erp_fin_payment_item p ON p.id = c.payment_item_id AND p.deleted = 0
    WHERE c.deleted = 0 AND p.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_fin_measurement_item.measurement_id',
           c.id::text,
           'measurement_id=' || c.measurement_id
    FROM erp_fin_measurement_item c
    LEFT JOIN erp_fin_measurement p ON p.id = c.measurement_id AND p.deleted = 0
    WHERE c.deleted = 0 AND p.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_fin_receipt_allocation.receipt_id',
           c.id::text,
           'receipt_id=' || c.receipt_id
    FROM erp_fin_receipt_allocation c
    LEFT JOIN erp_fin_owner_receipt p ON p.id = c.receipt_id AND p.deleted = 0
    WHERE c.deleted = 0 AND p.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_fin_receipt_allocation.receivable_id',
           c.id::text,
           'receivable_id=' || c.receivable_id
    FROM erp_fin_receipt_allocation c
    LEFT JOIN erp_fin_receivable p ON p.id = c.receivable_id AND p.deleted = 0
    WHERE c.deleted = 0 AND p.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_purchase_order_items.order_id',
           c.id::text,
           'order_id=' || c.order_id
    FROM erp_purchase_order_items c
    LEFT JOIN erp_purchase_order p ON p.id = c.order_id AND p.deleted = 0
    WHERE c.deleted = 0 AND p.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_purchase_in_items.in_id',
           c.id::text,
           'in_id=' || c.in_id
    FROM erp_purchase_in_items c
    LEFT JOIN erp_purchase_in p ON p.id = c.in_id AND p.deleted = 0
    WHERE c.deleted = 0 AND p.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_purchase_return_items.return_id',
           c.id::text,
           'return_id=' || c.return_id
    FROM erp_purchase_return_items c
    LEFT JOIN erp_purchase_return p ON p.id = c.return_id AND p.deleted = 0
    WHERE c.deleted = 0 AND p.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_stock_batch_item.batch_id',
           c.id::text,
           'batch_id=' || c.batch_id
    FROM erp_stock_batch_item c
    LEFT JOIN erp_stock_batch p ON p.id = c.batch_id AND p.deleted = 0
    WHERE c.deleted = 0 AND p.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_construction_log_material.log_id',
           c.id::text,
           'log_id=' || c.log_id
    FROM erp_construction_log_material c
    LEFT JOIN erp_construction_log p ON p.id = c.log_id AND p.deleted = 0
    WHERE c.deleted = 0 AND p.id IS NULL
    UNION ALL
    SELECT 'HISTORICAL_ORPHAN_REFERENCE',
           'erp_agent_turn_log.session_key',
           c.id::text,
           'session_key=' || c.session_key
    FROM erp_agent_turn_log c
    LEFT JOIN erp_agent_session p ON p.session_key = c.session_key AND p.deleted = 0
    WHERE c.deleted = 0 AND p.id IS NULL
)
SELECT issue_type, table_name, record_id, detail
FROM issues;
