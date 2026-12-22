/** erp 财务字典类型（V14 迁移写入 system_dict_type） */
export const ERP_FINANCE_DICT = {
  REIMBURSE_STATUS: 'erp_reimburse_status',
  PAYMENT_TYPE: 'erp_payment_type',
  PAYMENT_STATUS: 'erp_payment_status',
  PAYMENT_METHOD: 'erp_payment_method',
  PAYMENT_ITEM_BIZ_TYPE: 'erp_payment_item_biz_type',
  EXPENSE_CATEGORY: 'erp_expense_category',
  COST_TYPE: 'erp_cost_type',
  INVOICE_DIRECTION: 'erp_fin_invoice_direction',
  INVOICE_RECEIVER_TYPE: 'erp_fin_invoice_receiver_type',
  INVOICE_STATUS: 'erp_fin_invoice_status',
} as const;

/** 发票方向（字典 erp_fin_invoice_direction 兜底） */
export const INVOICE_DIRECTION_OPTIONS = [
  { label: '资质开给甲方', value: 'QUAL_TO_OWNER' },
  { label: '个体开给资质', value: 'SELF_TO_QUAL' },
  { label: '供应商进项票', value: 'SUPPLIER_IN' },
];

/** 发票受票方（字典 erp_fin_invoice_receiver_type 兜底） */
export const INVOICE_RECEIVER_TYPE_OPTIONS = [
  { label: '甲方', value: 'OWNER' },
  { label: '资质公司', value: 'QUAL_COMPANY' },
  { label: '我方个体', value: 'SELF' },
];

/** 发票状态值 */
export const INVOICE_STATUS = {
  ACTIVE: 20,
  VOID: 40,
} as const;

/** 发票方向默认受票方（与后端 FinInvoiceDirectionEnum 对齐） */
export const INVOICE_DIRECTION_DEFAULT_RECEIVER: Record<string, string> = {
  QUAL_TO_OWNER: 'OWNER',
  SELF_TO_QUAL: 'QUAL_COMPANY',
  SUPPLIER_IN: 'QUAL_COMPANY',
};

/** 发票方向展示标签 */
export function getInvoiceDirectionLabel(value?: null | string) {
  return (
    INVOICE_DIRECTION_OPTIONS.find((option) => option.value === value)?.label ??
    value ??
    ''
  );
}

/** 发票受票方展示标签 */
export function getInvoiceReceiverTypeLabel(value?: null | string) {
  return (
    INVOICE_RECEIVER_TYPE_OPTIONS.find((option) => option.value === value)
      ?.label ??
    value ??
    ''
  );
}

/** 报销状态值 */
export const REIMBURSE_STATUS = {
  DRAFT: 0,
  APPROVED: 10,
  PAID: 20,
  VOIDED: 40,
} as const;

/** 付款状态值 */
export const PAYMENT_STATUS = {
  DRAFT: 0,
  APPROVED: 10,
  POSTED: 20,
  FAILED: 30,
  VOIDED: 40,
} as const;

/** 付款明细状态值 */
export const PAYMENT_ITEM_STATUS = {
  PENDING: 0,
  SUCCESS: 10,
  FAILED: 20,
} as const;

/** 报销申请人类型（后端 ReimburseApplicantTypeEnum） */
export const REIMBURSE_APPLICANT_TYPE_OPTIONS = [
  { label: '工人', value: 'WORKER' },
  { label: '班组', value: 'TEAM' },
  { label: '员工', value: 'EMPLOYEE' },
  { label: '第三方人员', value: 'OTHER' },
];

/** 付款收款对象类型（后端 PayeeTypeEnum） */
export const PAYEE_TYPE_OPTIONS = [
  { label: '工人', value: 'WORKER' },
  { label: '班组', value: 'TEAM' },
  { label: '员工', value: 'EMPLOYEE' },
  { label: '供应商', value: 'SUPPLIER' },
  { label: '分包商', value: 'SUBCONTRACTOR' },
  { label: '其他', value: 'OTHER' },
];

/** 付款类型（后端 PaymentTypeEnum） */
export const PAYMENT_TYPE_OPTIONS = [
  { label: '工资', value: 'SALARY' },
  { label: '报销', value: 'REIMBURSE' },
  { label: '餐费付款', value: 'MEAL' },
  { label: '分包', value: 'SUBCONTRACT' },
  { label: '预付', value: 'PREPAY' },
  { label: '税金', value: 'TAX' },
  { label: '其他', value: 'OTHER' },
];

/** 付款方式（后端 PaymentMethodEnum） */
export const PAYMENT_METHOD_OPTIONS = [
  { label: '银行', value: 'BANK' },
  { label: '现金', value: 'CASH' },
  { label: '微信', value: 'WECHAT' },
  { label: '支付宝', value: 'ALIPAY' },
  { label: '其他', value: 'OTHER' },
];

/** 付款明细业务类型（后端 PaymentItemBizTypeEnum） */
export const PAYMENT_ITEM_BIZ_TYPE_OPTIONS = [
  { label: '机械台班', value: 'MACHINE_SHIFT' },
  { label: '餐费汇总', value: 'MEAL_SETTLEMENT' },
  { label: '餐费统计', value: 'MEAL_RECORD' },
  { label: '工资', value: 'PAYROLL' },
  { label: '报销', value: 'REIMBURSE' },
  { label: '分包结算', value: 'SUBCONTRACT_SETTLEMENT' },
  { label: '预付', value: 'PREPAY' },
  { label: '税金', value: 'TAX' },
  { label: '其他', value: 'OTHER' },
];

/** 费用类型（后端 ExpenseCategoryEnum） */
export const EXPENSE_CATEGORY_OPTIONS = [
  { label: '工人往返/调遣车船费', value: 'WORKER_TRAVEL' },
  { label: '差旅', value: 'TRAVEL' },
  { label: '餐费', value: 'MEAL' },
  { label: '住宿', value: 'HOTEL' },
  { label: '材料杂费', value: 'MATERIAL_MISC' },
  { label: '其他', value: 'MISC' },
];

/** 成本类型（后端 CostTypeEnum） */
export const COST_TYPE_OPTIONS = [
  { label: '人工', value: 'LABOR' },
  { label: '材料', value: 'MATERIAL' },
  { label: '机械', value: 'MACHINE' },
  { label: '分包', value: 'SUBCONTRACT' },
  { label: '费用', value: 'EXPENSE' },
  { label: '返工', value: 'REWORK' },
  { label: '税金', value: 'TAX' },
  { label: '其他', value: 'OTHER' },
];

/** 成本科目状态（CommonStatusEnum） */
export const COST_CODE_STATUS_OPTIONS = [
  { label: '开启', value: 0 },
  { label: '停用', value: 20 },
];

/** 是否随工资发放 */
export const PAY_WITH_SALARY_OPTIONS = [
  { label: '是', value: true },
  { label: '否', value: false },
];

/** 付款类型 -> 付款明细业务类型 */
export const PAYMENT_TYPE_TO_BIZ_TYPE: Record<string, string> = {
  SALARY: 'PAYROLL',
  REIMBURSE: 'REIMBURSE',
  MEAL: 'MEAL_SETTLEMENT',
  SUBCONTRACT: 'SUBCONTRACT_SETTLEMENT',
  PREPAY: 'PREPAY',
  TAX: 'TAX',
  OTHER: 'OTHER',
};

/** 金额格式化：保留两位小数 */
export function formatMoney(value?: null | number | string) {
  const amount = Number(value);
  if (!Number.isFinite(amount)) {
    return '0.00';
  }
  return amount.toFixed(2);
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
