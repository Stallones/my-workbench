/** erp 劳务字典类型（V14 迁移写入 system_dict_type） */
export const ERP_LABOR_DICT = {
  WORKER_STATUS: 'erp_worker_status',
  TAX_TYPE: 'erp_tax_type',
  TEAM_STATUS: 'erp_team_status',
  WORK_LOG_STATUS: 'erp_work_log_status',
  ATTENDANCE_TYPE: 'erp_attendance_type',
  PAYROLL_STATUS: 'erp_payroll_status',
  LOAN_STATUS: 'erp_loan_status',
} as const;

/** 记工单状态：草稿（0）、待确认（5）、已确认（10） */
export const WORK_LOG_STATUS_DRAFT = 0;
export const WORK_LOG_STATUS_SUBMITTED = 5;
export const WORK_LOG_STATUS_CONFIRMED = 10;

/** 工种状态（后端无专用字典，与班组状态取值一致） */
export const WORK_TYPE_STATUS_OPTIONS = [
  { label: '正常', value: 0 },
  { label: '停用', value: 20 },
];

/** 工价状态（后端无专用字典，与班组状态取值一致） */
export const WORK_RATE_STATUS_OPTIONS = [
  { label: '正常', value: 0 },
  { label: '停用', value: 20 },
];

/** 工价范围类型 */
export const WORK_RATE_SCOPE_TYPE_OPTIONS = [
  { label: '工人', value: 'WORKER' },
  { label: '班组', value: 'TEAM' },
  { label: '工种', value: 'WORK_TYPE' },
  { label: '项目', value: 'PROJECT' },
];

/** 工人计薪方式 */
export const WORKER_PAY_MODE_OPTIONS = [
  { label: '按日记工', value: 'DAILY' },
  { label: '固定月薪', value: 'MONTHLY' },
];

/** 工资明细拆解来源 */
export const PAYROLL_ALLOC_SOURCE_KIND_OPTIONS = [
  { label: '记工', value: 'WORK_LOG' },
  { label: '固定月薪', value: 'MONTHLY_SALARY' },
];

/** 工资单范围类型 */
export const PAYROLL_SCOPE_TYPE_OPTIONS = [
  { label: '全部', value: 'ALL' },
  { label: '项目', value: 'PROJECT' },
  { label: '班组', value: 'TEAM' },
];

/** 借支借款人类型 */
export const LOAN_BORROWER_TYPE_OPTIONS = [
  { label: '工人', value: 'WORKER' },
  { label: '班组', value: 'TEAM' },
  { label: '员工', value: 'EMPLOYEE' },
  { label: '其他', value: 'OTHER' },
];

export { toDateString } from '../shared/date';

/** 金额格式化：保留两位小数 */
export function formatMoney(value?: null | number | string) {
  const amount = Number(value);
  if (!Number.isFinite(amount)) {
    return '0.00';
  }
  return amount.toFixed(2);
}

/** 金额格式化：纯千分位 + 两位小数（无货币符号，符合 D-030） */
export function formatMoneyThousand(value?: null | number | string) {
  const amount = Number(value);
  if (!Number.isFinite(amount)) {
    return '0.00';
  }
  return amount.toLocaleString('en-US', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  });
}

/** 工时格式化：保留两位小数 */
export function formatHours(value?: null | number | string) {
  const hours = Number(value);
  if (!Number.isFinite(hours)) {
    return '0.00';
  }
  return hours.toFixed(2);
}

/** 倍率格式化：保留两位小数 */
export function formatMultiplier(value?: null | number | string) {
  const multiplier = Number(value);
  if (!Number.isFinite(multiplier)) {
    return '0.00';
  }
  return multiplier.toFixed(2);
}

/** 比率格式化：0.05 -> 5.00% */
export function formatPercent(value?: null | number | string) {
  const rate = Number(value);
  if (!Number.isFinite(rate)) {
    return '0.00%';
  }
  return `${(rate * 100).toFixed(2)}%`;
}

/** 小数比率转百分比数值：0.05 -> 5 */
export function toPercentValue(value?: null | number | string) {
  if (value === null || value === undefined || value === '') {
    return undefined;
  }
  return Number((Number(value) * 100).toFixed(4));
}

/** 百分比数值转小数比率：5 -> 0.05 */
export function fromPercentValue(value?: null | number | string) {
  if (value === null || value === undefined || value === '') {
    return undefined;
  }
  return Number((Number(value) / 100).toFixed(6));
}

/** 从硬编码选项中取标签 */
export function getOptionLabel(
  options: Array<{ label: string; value: number | string }>,
  value?: null | number | string,
): string {
  if (value === null || value === undefined) {
    return '';
  }
  return options.find((item) => item.value === value)?.label ?? `${value}`;
}
