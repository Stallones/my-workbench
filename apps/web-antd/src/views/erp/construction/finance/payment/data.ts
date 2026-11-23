import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { getDictOptions } from '@vben/hooks';

import {
  getTeamSimpleList,
  getWorkerSimpleList,
} from '#/api/erp/construction/labor';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getAccountSimpleList } from '#/api/erp/finance/account';
import { getSupplierSimpleList } from '#/api/erp/purchase/supplier';
import { getSimpleUserList } from '#/api/system/user';

import {
  ERP_FINANCE_DICT,
  formatMoney,
  getOptionLabel,
  PAYEE_TYPE_OPTIONS,
} from '../constants';
import { toDateString } from '../owner-constants';

/** 金额空值显示 '-'（负值红色由单元格插槽处理） */
export function formatMoneyOrDash(value?: null | number | string) {
  if (value === null || value === undefined || value === '') {
    return '-';
  }
  return formatMoney(value);
}

/** 新建付款单可选付款类型（隐藏分包/借支/预付） */
export const ACTIVE_PAYMENT_TYPES = [
  'PURCHASE',
  'MACHINE',
  'SALARY',
  'REIMBURSE',
  'TAX',
  'OTHER',
] as const;

/** 付款类型展示标签（含历史类型，避免旧单回显为英文码） */
const PAYMENT_TYPE_LABELS: Record<string, string> = {
  PURCHASE: '采购付款',
  MACHINE: '机械付款',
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
  PAYROLL: '工资',
  REIMBURSE: '报销',
  SUBCONTRACT_SETTLEMENT: '分包结算',
  PREPAY: '预付',
  TAX: '税金',
  OTHER: '其他',
  LOAN: '借支',
};

/** 付款类型 -> 可选付款明细业务类型 */
export const PAYMENT_TYPE_BIZ_TYPES: Record<string, string[]> = {
  PURCHASE: ['PURCHASE_IN', 'PURCHASE_RETURN'],
  MACHINE: ['MACHINE_SHIFT', 'MACHINE_SETTLEMENT'],
  SALARY: ['PAYROLL'],
  REIMBURSE: ['REIMBURSE'],
  TAX: ['TAX'],
  OTHER: ['OTHER'],
  SUBCONTRACT: ['SUBCONTRACT_SETTLEMENT'],
  PREPAY: ['PREPAY'],
  LOAN: ['LOAN'],
};

/** 付款类型 -> 应付台账来源类型（用于选源单） */
export const PAYMENT_TYPE_SOURCE_TYPES: Record<string, string[]> = {
  PURCHASE: ['PURCHASE_IN', 'PURCHASE_RETURN'],
  MACHINE: ['MACHINE_SHIFT', 'MACHINE_SETTLEMENT'],
  SALARY: ['PAYROLL'],
  REIMBURSE: ['REIMBURSE'],
};

/** 应付来源类型 -> 默认付款类型 */
export const PAYABLE_SOURCE_TO_PAYMENT_TYPE: Record<string, string> = {
  PURCHASE_IN: 'PURCHASE',
  PURCHASE_RETURN: 'PURCHASE',
  MACHINE_SHIFT: 'MACHINE',
  MACHINE_SETTLEMENT: 'MACHINE',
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
];

/** 应付台账状态筛选/展示 */
export const PAYABLE_STATUS_OPTIONS = [
  { label: '未付', value: 0 },
  { label: '部分付款', value: 10 },
  { label: '已付清', value: 20 },
];

/** 项目分摊依据展示 */
export const ALLOCATION_BASIS_LABELS: Record<string, string> = {
  EXACT: '精确归属',
  PROPORTIONAL: '按比例分摊',
};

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

/** 付款类型 -> 默认付款明细业务类型 */
export const PAYMENT_TYPE_TO_BIZ_TYPE: Record<string, string> = {
  PURCHASE: 'PURCHASE_IN',
  MACHINE: 'MACHINE_SHIFT',
  SALARY: 'PAYROLL',
  REIMBURSE: 'REIMBURSE',
  SUBCONTRACT: 'SUBCONTRACT_SETTLEMENT',
  PREPAY: 'PREPAY',
  TAX: 'TAX',
  OTHER: 'OTHER',
  LOAN: 'LOAN',
};

/** 合并字典选项与本地兜底选项（本地仅补充缺失值） */
function mergeOptions(
  primary: Array<{ label: string; value: any }>,
  fallback: Array<{ label: string; value: any }>,
) {
  const exists = new Set(primary.map((option) => String(option.value)));
  return [
    ...primary,
    ...fallback.filter((option) => !exists.has(String(option.value))),
  ];
}

/** 新建付款单付款类型下拉（字典驱动 + 新增类型兜底） */
export function getPaymentTypeOptions() {
  const dictOptions = getDictOptions(
    ERP_FINANCE_DICT.PAYMENT_TYPE,
    'string',
  ).filter((option) =>
    (ACTIVE_PAYMENT_TYPES as readonly string[]).includes(option.value),
  );
  return mergeOptions(
    dictOptions.map((option) => ({
      label: option.label,
      value: option.value,
    })),
    ACTIVE_PAYMENT_TYPES.map((value) => ({
      label: PAYMENT_TYPE_LABELS[value] ?? value,
      value,
    })),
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

/** 按付款类型返回可选付款明细业务类型 */
export function getPaymentItemBizTypeOptions(paymentType?: string) {
  const bizTypes =
    (paymentType && PAYMENT_TYPE_BIZ_TYPES[paymentType]) ??
    ACTIVE_PAYMENT_TYPES.flatMap((type) => PAYMENT_TYPE_BIZ_TYPES[type] ?? []);
  return [...new Set(bizTypes)].map((value) => ({
    label: getPaymentItemBizTypeLabel(value),
    value,
  }));
}

/** 付款表单弹窗数据 */
export interface PaymentFormData {
  /** 编辑时传付款单编号 */
  id?: number;
  /** 新建时预填（来自工资/报销/借支） */
  preset?: Partial<ErpConstructionFinanceApi.PaymentSaveReq>;
  /** 新建后是否立即过账 */
  postImmediately?: boolean;
  /** 成功提示文案 */
  successMessage?: string;
  /** 弹窗标题 */
  title?: string;
}

/** 按收款对象类型返回下拉数据源 */
export function getPayeeOptions(payeeType?: string) {
  switch (payeeType) {
    case 'TEAM': {
      return {
        api: getTeamSimpleList,
        labelField: 'name',
        valueField: 'id',
        placeholder: '请选择班组',
      };
    }
    case 'EMPLOYEE': {
      return {
        api: getSimpleUserList,
        labelField: 'nickname',
        valueField: 'id',
        placeholder: '请选择员工',
      };
    }
    case 'SUPPLIER':
    case 'SUBCONTRACTOR': {
      return {
        api: getSupplierSimpleList,
        labelField: 'name',
        valueField: 'id',
        placeholder: '请选择供应商',
      };
    }
    case 'WORKER': {
      return {
        api: getWorkerSimpleList,
        labelField: 'name',
        valueField: 'id',
        placeholder: '请选择工人',
      };
    }
    default: {
      return {
        api: async () => [],
        labelField: 'name',
        valueField: 'id',
        placeholder: '请先选择收款类型',
      };
    }
  }
}

/** 列表的搜索表单 */
export function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'no',
      label: '付款单号',
      component: 'Input',
      componentProps: {
        placeholder: '请输入付款单号',
        allowClear: true,
      },
    },
    {
      fieldName: 'paymentType',
      label: '付款类型',
      component: 'Select',
      componentProps: {
        options: getPaymentTypeOptions(),
        allowClear: true,
        placeholder: '请选择付款类型',
      },
    },
    {
      fieldName: 'payeeType',
      label: '收款类型',
      component: 'Select',
      componentProps: {
        options: PAYEE_TYPE_OPTIONS,
        allowClear: true,
        placeholder: '请选择收款类型',
      },
    },
    {
      fieldName: 'payeeId',
      label: '收款对象',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['payeeType'],
        componentProps: (values) => getPayeeOptions(values.payeeType),
      },
      componentProps: {
        ...getPayeeOptions(),
        allowClear: true,
        showSearch: true,
      },
    },
    {
      fieldName: 'accountId',
      label: '付款账户',
      component: 'ApiSelect',
      componentProps: {
        api: getAccountSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择付款账户',
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_FINANCE_DICT.PAYMENT_STATUS, 'number'),
        allowClear: true,
        placeholder: '请选择状态',
      },
    },
    {
      fieldName: 'projectId',
      label: '项目',
      component: 'ApiSelect',
      componentProps: {
        api: getProjectSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择项目',
      },
    },
    {
      fieldName: 'paymentDate',
      label: '付款日期',
      component: 'RangePicker',
      componentProps: {
        format: 'YYYY-MM-DD',
        valueFormat: 'YYYY-MM-DD',
        allowClear: true,
        placeholder: ['开始日期', '结束日期'],
      },
    },
  ];
}

/** 列表的字段 */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionFinanceApi.Payment>['columns'] {
  return [
    {
      field: 'no',
      title: '付款单号',
      minWidth: 160,
    },
    {
      field: 'paymentType',
      title: '付款类型',
      minWidth: 100,
      formatter: ({ cellValue }) => getPaymentTypeLabel(cellValue),
    },
    {
      field: 'payeeType',
      title: '收款类型',
      minWidth: 100,
      formatter: ({ cellValue }) =>
        getOptionLabel(PAYEE_TYPE_OPTIONS, cellValue),
    },
    {
      field: 'payeeName',
      title: '收款对象',
      minWidth: 130,
    },
    {
      field: 'accountName',
      title: '付款账户',
      minWidth: 130,
    },
    {
      field: 'paymentDate',
      title: '付款日期',
      minWidth: 120,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
    },
    {
      field: 'totalAmount',
      title: '付款金额',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'projectName',
      title: '项目',
      minWidth: 170,
    },
    {
      field: 'batchNo',
      title: '批次号',
      minWidth: 120,
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 100,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_FINANCE_DICT.PAYMENT_STATUS },
      },
    },
    {
      title: '操作',
      width: 280,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 新增/修改付款单的表单 */
export function usePaymentFormSchema(): VbenFormSchema[] {
  return [
    {
      component: 'Input',
      fieldName: 'id',
      dependencies: {
        triggerFields: [''],
        show: () => false,
      },
    },
    {
      fieldName: 'paymentType',
      label: '付款类型',
      component: 'Select',
      componentProps: {
        options: getPaymentTypeOptions(),
        placeholder: '请选择付款类型',
      },
      defaultValue: 'OTHER',
      rules: 'selectRequired',
    },
    {
      fieldName: 'payeeType',
      label: '收款类型',
      component: 'Select',
      dependencies: {
        triggerFields: ['paymentType'],
        componentProps: (values) => ({
          options:
            values.paymentType === 'PURCHASE' ||
            values.paymentType === 'MACHINE'
              ? PAYEE_TYPE_OPTIONS.filter(
                  (option) => option.value === 'SUPPLIER',
                )
              : PAYEE_TYPE_OPTIONS,
          placeholder: '请选择收款类型',
        }),
        rules: (values) =>
          values.paymentType === 'PURCHASE' || values.paymentType === 'MACHINE'
            ? 'selectRequired'
            : null,
      },
      componentProps: {
        options: PAYEE_TYPE_OPTIONS,
        placeholder: '请选择收款类型',
      },
      defaultValue: 'OTHER',
      rules: 'selectRequired',
    },
    {
      fieldName: 'payeeId',
      label: '收款对象',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['payeeType', 'paymentType'],
        show: (values) => values.payeeType !== 'OTHER',
        rules: (values) =>
          values.paymentType === 'PURCHASE' || values.paymentType === 'MACHINE'
            ? 'selectRequired'
            : null,
        componentProps: (values) => getPayeeOptions(values.payeeType),
      },
      componentProps: {
        ...getPayeeOptions(),
        allowClear: true,
        showSearch: true,
      },
    },
    {
      fieldName: 'accountId',
      label: '付款账户',
      component: 'ApiSelect',
      componentProps: {
        api: getAccountSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择付款账户',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'paymentMethod',
      label: '付款方式',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_FINANCE_DICT.PAYMENT_METHOD, 'string'),
        placeholder: '请选择付款方式',
      },
      defaultValue: 'BANK',
      rules: 'selectRequired',
    },
    {
      fieldName: 'paymentDate',
      label: '付款日期',
      component: 'DatePicker',
      componentProps: {
        valueFormat: 'YYYY-MM-DD',
        format: 'YYYY-MM-DD',
        placeholder: '请选择付款日期',
      },
      rules: 'required',
    },
    {
      fieldName: 'projectId',
      label: '项目',
      component: 'ApiSelect',
      componentProps: {
        api: getProjectSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择项目',
      },
    },
    {
      fieldName: 'batchNo',
      label: '批次号',
      component: 'Input',
      componentProps: {
        placeholder: '请输入批次号',
      },
    },
    {
      fieldName: 'remark',
      label: '备注',
      component: 'Textarea',
      componentProps: {
        placeholder: '请输入备注',
        rows: 2,
      },
    },
    {
      fieldName: 'items',
      label: '付款明细',
      component: 'Input',
      formItemClass: 'col-span-2',
    },
  ];
}

/** 付款明细表格的字段 */
export function usePaymentItemColumns(): VxeTableGridOptions<ErpConstructionFinanceApi.PaymentItem>['columns'] {
  return [
    {
      type: 'seq',
      title: '序号',
      width: 60,
      fixed: 'left',
    },
    {
      field: 'bizType',
      title: '业务类型',
      minWidth: 140,
      slots: { default: 'bizType' },
    },
    {
      field: 'bizNo',
      title: '业务单据号',
      minWidth: 150,
      slots: { default: 'bizNo' },
    },
    {
      field: 'bizId',
      title: '单据编号',
      minWidth: 120,
      slots: { default: 'bizId' },
    },
    {
      field: 'projectName',
      title: '项目',
      minWidth: 160,
      slots: { default: 'projectName' },
    },
    {
      field: 'amount',
      title: '付款金额',
      minWidth: 130,
      slots: { default: 'amount' },
    },
    {
      field: 'bankTxnNo',
      title: '银行流水号',
      minWidth: 160,
      slots: { default: 'bankTxnNo' },
    },
    {
      field: 'remark',
      title: '备注',
      minWidth: 160,
      slots: { default: 'remark' },
    },
    {
      title: '操作',
      width: 80,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}
