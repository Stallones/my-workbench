-- =============================================================================
-- V69: 普通加油/车辆报销不再计入机械成本
--
-- 1. 报销费用类别 FUEL 表示“加油/车辆”；未关联具体机械时不得归入 MACHINE；
-- 2. 仅纠正来源为 REIMBURSE 且明细为 FUEL、machine_id 为空的既有成本分录；
-- 3. 同时调整原分录与反冲分录，保持净额不变，项目总成本不发生变化。
-- =============================================================================

UPDATE erp_project_cost pc
SET cost_type = 'EXPENSE',
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
FROM erp_fin_reimburse_item i
WHERE pc.source_type = 'REIMBURSE'
  AND pc.source_item_id = i.id
  AND pc.cost_type = 'MACHINE'
  AND i.expense_category = 'FUEL'
  AND i.machine_id IS NULL;

DO $$
DECLARE
    remaining_count BIGINT;
BEGIN
    SELECT COUNT(*)
    INTO remaining_count
    FROM erp_project_cost pc
    JOIN erp_fin_reimburse_item i ON i.id = pc.source_item_id
    WHERE pc.source_type = 'REIMBURSE'
      AND pc.cost_type = 'MACHINE'
      AND i.expense_category = 'FUEL'
      AND i.machine_id IS NULL;

    IF remaining_count > 0 THEN
        RAISE EXCEPTION 'V69 校验失败：仍有 % 条未关联机械的普通加油成本被记为 MACHINE',
            remaining_count;
    END IF;
END $$;
