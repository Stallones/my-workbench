-- V59: 清理历史作废状态数据（统一改为退回重改或撤回删除），并将物料使用登记更名为物料盘点登记

-- ---------------------------------------------------------------------------
-- 1. 软删除历史作废单据及明细（全局不再保留作废状态）
-- ---------------------------------------------------------------------------
UPDATE erp_work_log_item
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0
  AND log_id IN (SELECT id FROM erp_work_log WHERE deleted = 0 AND status = 20);

UPDATE erp_work_log
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0 AND status = 20;

UPDATE erp_fin_measurement_item
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0
  AND measurement_id IN (SELECT id FROM erp_fin_measurement WHERE deleted = 0 AND status = 40);

UPDATE erp_fin_measurement
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0 AND status = 40;

UPDATE erp_fin_receivable
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0 AND status = 40;

UPDATE erp_payroll_item
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0
  AND payroll_id IN (SELECT id FROM erp_payroll WHERE deleted = 0 AND status = 40);

UPDATE erp_payroll
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0 AND status = 40;

UPDATE erp_machine_shift
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0 AND status = 40;

UPDATE erp_eng_daily_measure_item
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0
  AND daily_measure_id IN (SELECT id FROM erp_eng_daily_measure WHERE deleted = 0 AND status = 40);

UPDATE erp_eng_daily_measure
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0 AND status = 40;

UPDATE erp_eng_change_order_item
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0
  AND change_order_id IN (SELECT id FROM erp_eng_change_order WHERE deleted = 0 AND status = 40);

UPDATE erp_eng_change_order
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0 AND status = 40;

UPDATE erp_fin_reimburse_item
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0
  AND reimburse_id IN (SELECT id FROM erp_fin_reimburse WHERE deleted = 0 AND status = 40);

UPDATE erp_fin_reimburse
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0 AND status = 40;

UPDATE erp_fin_retention_release
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0 AND status = 40;

UPDATE erp_fin_retention_adjustment
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0 AND status = 40;

UPDATE erp_fin_receipt_allocation
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0
  AND receipt_id IN (SELECT id FROM erp_fin_owner_receipt WHERE deleted = 0 AND status = 40);

UPDATE erp_fin_owner_receipt
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0 AND status = 40;

UPDATE erp_fin_payment_item
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0
  AND payment_id IN (SELECT id FROM erp_fin_payment WHERE deleted = 0 AND status = 40);

UPDATE erp_fin_payment
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0 AND status = 40;

UPDATE erp_fin_other_entry
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0 AND status = 40;

UPDATE erp_fin_account_transfer
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0 AND status = 40;

UPDATE erp_fin_invoice
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0 AND status = 40;

UPDATE erp_stock_aux_consume_item
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0
  AND consume_id IN (SELECT id FROM erp_stock_aux_consume WHERE deleted = 0 AND status = 40);

UPDATE erp_stock_aux_consume
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0 AND status = 40;

-- ---------------------------------------------------------------------------
-- 2. 将菜单 31695 更名为「物料盘点登记」，并同步按钮名称
-- ---------------------------------------------------------------------------
UPDATE system_menu
SET name        = '物料盘点登记',
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31695 AND deleted = 0;

UPDATE system_menu
SET name        = '物料盘点登记新增',
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31641 AND deleted = 0;

UPDATE system_menu
SET name        = '物料盘点登记撤回',
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31642 AND deleted = 0;
