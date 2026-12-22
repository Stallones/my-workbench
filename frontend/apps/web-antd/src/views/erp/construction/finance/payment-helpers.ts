import { getDictOptions } from '@vben/hooks';

import { ERP_FINANCE_DICT, formatMoney } from './constants';

/** 金额空值显示 '-'（负值红色由单元格插槽处理） */
export function formatMoneyOrDash(value?: null | number | string) {
  if (value === null || value === undefined || value === '') {
    return '-';
  }
  return formatMoney(value);
}

/** 付款类型展示标签（含历史类型，避免旧单回显为英文码） */
const PAYMENT_TYPE_LABELS: Record<string, string> = {
  PURCHASE: '采购付款',
  MACHINE: '机械付款',
  MEAL: '餐费付款',
  SALARY: '工资',
  REIMBURSE: '报销',
  SUBCONTRACT: '分包',
  PREPAY: '预付',
  TAX: '税金',
  OTHER: '其他',
  LOAN: '借支',
};

/** 付款明细业务类型展示标签（含历史类型） */
const PAYMENT_ITEM_BIZ_TYPE_LABELS: Record<string, string> = {
  PURCHASE_IN: '采购入库',
  PURCHASE_RETURN: '采购退货',
  MACHINE_SHIFT: '机械台班',
  MACHINE_SETTLEMENT: '机械月结',
  MEAL_SETTLEMENT: '餐费汇总',
  MEAL_RECORD: '餐费统计',
  PAYROLL: '工资',
  REIMBURSE: '报销',
  SUBCONTRACT_SETTLEMENT: '分包结算',
  PREPAY: '预付',
  TAX: '税金',
  OTHER: '其他',
  LOAN: '借支',
};

/** 应付来源类型 -> 默认付款类型 */
export const PAYABLE_SOURCE_TO_PAYMENT_TYPE: Record<string, string> = {
  PURCHASE_IN: 'PURCHASE',
  PURCHASE_RETURN: 'PURCHASE',
  MACHINE_SHIFT: 'MACHINE',
  MACHINE_SETTLEMENT: 'MACHINE',
  MEAL_SETTLEMENT: 'MEAL',
  MEAL_RECORD: 'MEAL',
  PAYROLL: 'SALARY',
  REIMBURSE: 'REIMBURSE',
};

/** 应付台账来源类型筛选/展示 */
export const PAYABLE_SOURCE_TYPE_OPTIONS = [
  { label: '采购入库', value: 'PURCHASE_IN' },
  { label: '采购退货', value: 'PURCHASE_RETURN' },
  { label: '工资单', value: 'PAYROLL' },
  { label: '报销单', value: 'REIMBURSE' },
  { label: '机械台班', value: 'MACHINE_SHIFT' },
  { label: '机械月结', value: 'MACHINE_SETTLEMENT' },
  { label: '餐费汇总', value: 'MEAL_SETTLEMENT' },
  { label: '餐费统计', value: 'MEAL_RECORD' },
];

/** 应付台账状态筛选/展示 */
export const PAYABLE_STATUS_OPTIONS = [
  { label: '未付', value: 0 },
  { label: '部分付款', value: 10 },
  { label: '已付清', value: 20 },
];

/** 应付来源类型展示 */
export function getPayableSourceTypeLabel(value?: null | string) {
  return (
    PAYABLE_SOURCE_TYPE_OPTIONS.find((option) => option.value === value)
      ?.label ??
    value ??
    ''
  );
}

/** 应付状态展示 */
export function getPayableStatusLabel(value?: null | number) {
  if (value === null || value === undefined) {
    return '';
  }
  return (
    PAYABLE_STATUS_OPTIONS.find((option) => option.value === value)?.label ??
    `${value}`
  );
}

/** 付款类型展示 */
export function getPaymentTypeLabel(value?: null | string) {
  if (!value) {
    return '';
  }
  const dictOption = getDictOptions(
    ERP_FINANCE_DICT.PAYMENT_TYPE,
    'string',
  ).find((option) => option.value === value);
  return dictOption?.label ?? PAYMENT_TYPE_LABELS[value] ?? value;
}

/** 付款明细业务类型展示 */
export function getPaymentItemBizTypeLabel(value?: null | string) {
  if (!value) {
    return '';
  }
  const dictOption = getDictOptions(
    ERP_FINANCE_DICT.PAYMENT_ITEM_BIZ_TYPE,
    'string',
  ).find((option) => option.value === value);
  return dictOption?.label ?? PAYMENT_ITEM_BIZ_TYPE_LABELS[value] ?? value;
}
