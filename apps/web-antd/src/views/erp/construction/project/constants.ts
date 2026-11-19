export { toDateString } from '../shared/date';

/** erp 字典类型（V14 迁移写入 system_dict_type） */
export const ERP_PROJECT_DICT = {
  PROJECT_STATUS: 'erp_project_status',
  CONTRACT_TYPE: 'erp_contract_type',
  CONTRACT_STATUS: 'erp_contract_status',
  CONTRACT_PRICING_METHOD: 'erp_contract_pricing_method',
  CONTRACT_PARTY_TYPE: 'erp_contract_party_type',
  PROJECT_MEMBER_ROLE: 'erp_project_member_role',
} as const;

/** 金额格式化：保留两位小数 */
export function formatMoney(value?: null | number | string) {
  const amount = Number(value);
  if (!Number.isFinite(amount)) {
    return '0.00';
  }
  return amount.toFixed(2);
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
