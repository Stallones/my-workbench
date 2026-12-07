import { getDictOptions } from '@vben/hooks';

/** P2a/P2b 甲方财务字典类型（V18 迁移写入 system_dict_type） */
export const ERP_OWNER_DICT = {
  BOQ_ITEM_STATUS: 'erp_boq_item_status',
  BOQ_CATEGORY: 'erp_boq_category',
  MEASUREMENT_STATUS: 'erp_measurement_status',
  RECEIVABLE_SOURCE_TYPE: 'erp_receivable_source_type',
  RECEIVABLE_STATUS: 'erp_receivable_status',
  RETENTION_TYPE: 'erp_retention_type',
  RETENTION_STATUS: 'erp_retention_status',
  DUE_DATE_SOURCE: 'erp_due_date_source',
  RECEIPT_TYPE: 'erp_owner_receipt_type',
  SETTLEMENT_TYPE: 'erp_settlement_type',
  OWNER_RECEIPT_STATUS: 'erp_owner_receipt_status',
  RECEIPT_ALLOCATION_STATUS: 'erp_receipt_allocation_status',
  RETENTION_RELEASE_TYPE: 'erp_retention_release_type',
  RETENTION_ADJUSTMENT_TYPE: 'erp_retention_adjustment_type',
  RETENTION_DOC_STATUS: 'erp_retention_doc_status',
  PAYMENT_PLAN_STAGE: 'erp_payment_plan_stage',
  PAYMENT_PLAN_STATUS: 'erp_payment_plan_status',
  RECONCILIATION_STATUS: 'erp_reconciliation_status',
  RECONCILIATION_BIZ_TYPE: 'erp_reconciliation_biz_type',
} as const;

/** BOQ 状态值 */
export const BOQ_ITEM_STATUS = {
  ENABLED: 0,
  DISABLED: 20,
} as const;

/** 计量状态值 */
export const MEASUREMENT_STATUS = {
  DRAFT: 0,
  DECLARED: 10,
  APPROVED: 20,
  VOIDED: 40,
} as const;

/** 应收状态值 */
export const RECEIVABLE_STATUS = {
  PENDING: 0,
  PARTIAL: 10,
  RECEIVED: 20,
  VOIDED: 40,
} as const;

/** 质保金台账状态值 */
export const RETENTION_STATUS = {
  ACCRUING: 0,
  SETTLED: 10,
  RELEASED: 20,
} as const;

/** 甲方收款状态值 */
export const OWNER_RECEIPT_STATUS = {
  DRAFT: 0,
  POSTED: 10,
  VOIDED: 40,
} as const;

/** 收款核销明细状态值 */
export const RECEIPT_ALLOCATION_STATUS = {
  NORMAL: 0,
  VOIDED: 40,
} as const;

/** 质保金释放/调整单据状态值 */
export const RETENTION_DOC_STATUS = {
  DRAFT: 0,
  APPROVED: 10,
  VOIDED: 40,
} as const;

/** 付款计划状态值 */
export const PAYMENT_PLAN_STATUS = {
  PENDING: 0,
  GENERATED: 10,
  VOIDED: 40,
} as const;

/** 对账单状态值 */
export const RECONCILIATION_STATUS = {
  DRAFT: 0,
  CONFIRMED: 10,
  VOIDED: 40,
} as const;

/** 现金结算方式（仅 CASH 需要收款账户并计入资金台账） */
export const SETTLEMENT_TYPE_CASH = 'CASH';

/** 对账明细方向选项 */
export const RECONCILIATION_DIRECTION_OPTIONS = [
  { label: '增加应收', value: 1 },
  { label: '减少应收', value: -1 },
  { label: '仅备注', value: 0 },
];

/** 账龄桶选项（与后端 agingBucket 约定一致） */
export const AGING_BUCKET_OPTIONS = [
  { label: '未到期', value: 'NOT_DUE' },
  { label: '0-30 天', value: '0_30' },
  { label: '31-60 天', value: '31_60' },
  { label: '61-90 天', value: '61_90' },
  { label: '91-180 天', value: '91_180' },
  { label: '180+ 天', value: '180_PLUS' },
];

/** 手工可创建的应收来源（自动来源由源单生成） */
export const MANUAL_RECEIVABLE_SOURCE_TYPES = [
  'SETTLEMENT',
  'ADVANCE',
  'OPENING',
  'OTHER',
];

/** 质保金当月比率状态（0 启用 / 20 停用；不复用 common_status 的 0/1） */
export const RETENTION_RATE_STATUS_OPTIONS = [
  { label: '启用', value: 0 },
  { label: '停用', value: 20 },
];

/** 是否手工来源应收 */
export function isManualReceivableSource(sourceType?: string) {
  return !!sourceType && MANUAL_RECEIVABLE_SOURCE_TYPES.includes(sourceType);
}

/** 手工来源应收下拉（从字典过滤） */
export function getManualReceivableSourceOptions() {
  return getDictOptions(ERP_OWNER_DICT.RECEIVABLE_SOURCE_TYPE, 'string').filter(
    (option) => MANUAL_RECEIVABLE_SOURCE_TYPES.includes(option.value),
  );
}

export { toDateString } from '../shared/date';
/** 金额格式化：保留两位小数（复用 P1 财务常量） */
export { formatMoney, getOptionLabel } from './constants';

/** 比率格式化：0.03 -> 3.00% */
export function formatPercent(value?: null | number | string) {
  const rate = Number(value);
  if (!Number.isFinite(rate)) {
    return '0.00%';
  }
  return `${(rate * 100).toFixed(2)}%`;
}

/** 小数比率转百分比数值：0.03 -> 3 */
export function toPercentValue(value?: null | number | string) {
  if (value === null || value === undefined || value === '') {
    return undefined;
  }
  return Number((Number(value) * 100).toFixed(4));
}

/** 百分比数值转小数比率：3 -> 0.03 */
export function fromPercentValue(value?: null | number | string) {
  if (value === null || value === undefined || value === '') {
    return undefined;
  }
  return Number((Number(value) / 100).toFixed(6));
}
