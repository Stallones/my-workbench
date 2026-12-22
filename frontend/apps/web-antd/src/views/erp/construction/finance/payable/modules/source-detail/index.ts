import type { Component } from 'vue';

import MachineSettlementDetailPanel from './machine-settlement-detail-panel.vue';
import MachineShiftDetailPanel from './machine-shift-detail-panel.vue';
import MealRecordDetailPanel from './meal-record-detail-panel.vue';
import MealSettlementDetailPanel from './meal-settlement-detail-panel.vue';
import PayrollDetailPanel from './payroll-detail-panel.vue';
import PurchaseInDetailPanel from './purchase-in-detail-panel.vue';
import PurchaseReturnDetailPanel from './purchase-return-detail-panel.vue';
import ReimburseDetailPanel from './reimburse-detail-panel.vue';

/**
 * 应付台账来源单据详情注册表：按 sourceType 映射各自自包含的详情面板，
 * 新增来源只需新增面板组件并在此注册。
 */
export const PAYABLE_SOURCE_DETAIL_REGISTRY: Record<string, Component> = {
  PAYROLL: PayrollDetailPanel,
  PURCHASE_IN: PurchaseInDetailPanel,
  PURCHASE_RETURN: PurchaseReturnDetailPanel,
  REIMBURSE: ReimburseDetailPanel,
  MACHINE_SHIFT: MachineShiftDetailPanel,
  MACHINE_SETTLEMENT: MachineSettlementDetailPanel,
  MEAL_SETTLEMENT: MealSettlementDetailPanel,
  MEAL_RECORD: MealRecordDetailPanel,
};

export function resolveSourceDetailComponent(
  sourceType?: string,
): Component | undefined {
  if (!sourceType) {
    return undefined;
  }
  return PAYABLE_SOURCE_DETAIL_REGISTRY[sourceType];
}
