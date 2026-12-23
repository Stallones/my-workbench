import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { getDictOptions } from '@vben/hooks';

import { getNumericToneClass } from '#/adapter/vxe-table';
import { getProjectSimpleList } from '#/api/erp/construction/project';

import { ERP_OWNER_DICT, toDateString } from '../owner-constants';
import { formatMoneyOrDash, getPaymentTypeLabel } from '../payment-helpers';

export interface CashSettlementRow
  extends ErpConstructionFinanceApi.CashSettlement {
  _rowKey: string;
}

/** 统一确认状态 */
export const CASH_CONFIRM_STATUS = {
  PENDING: 0,
  CONFIRMED: 10,
  RETURNED: 40,
} as const;

export const CASH_DIRECTION_OPTIONS = [
  { label: '全部', value: '' },
  { label: '收款', value: 'RECEIPT' },
  { label: '付款', value: 'PAYMENT' },
];

export const CASH_STATUS_OPTIONS = [
  { label: '待确认', value: CASH_CONFIRM_STATUS.PENDING },
  { label: '全部', value: -1 },
  { label: '已确认', value: CASH_CONFIRM_STATUS.CONFIRMED },
  { label: '已退回', value: CASH_CONFIRM_STATUS.RETURNED },
];

const RECEIPT_TYPE_LABELS: Record<string, string> = {
  ADVANCE: '预收款',
  PROGRESS: '进度款',
  SETTLEMENT: '结算款',
  RETENTION: '质保金',
  OTHER: '其他',
};

const SETTLEMENT_TYPE_LABELS: Record<string, string> = {
  CASH: '现金',
  OWNER_DIRECT_PAY: '甲方直付',
  ACCEPTANCE_BILL: '承兑汇票',
  MATERIAL_OFFSET: '材料抵扣',
  OTHER: '其他',
};

/** 收款结算方式下拉：字典优先，本地兜底保证未加载字典时可用 */
export function getSettlementTypeOptions() {
  const dictOptions = getDictOptions(
    ERP_OWNER_DICT.SETTLEMENT_TYPE,
    'string',
  ).map((option) => ({
    label: option.label,
    value: option.value,
  }));
  const dictValues = new Set(dictOptions.map((option) => option.value));
  const fallbackOptions = Object.entries(SETTLEMENT_TYPE_LABELS)
    .filter(([value]) => !dictValues.has(value))
    .map(([value, label]) => ({ label, value }));
  return [...dictOptions, ...fallbackOptions];
}

export function getSettlementTypeLabel(value?: null | string) {
  if (!value) {
    return '-';
  }
  return SETTLEMENT_TYPE_LABELS[value] ?? value;
}

export function getCashDirectionLabel(value?: null | string) {
  if (value === 'RECEIPT') {
    return '收款';
  }
  if (value === 'PAYMENT') {
    return '付款';
  }
  return '-';
}

export function getCashDirectionTagColor(value?: null | string) {
  return value === 'RECEIPT' ? 'green' : 'orange';
}

/** 兼容仅返回原始状态的旧后端 */
export function getCashConfirmStatus(
  row: Pick<
    ErpConstructionFinanceApi.CashSettlement,
    'confirmStatus' | 'direction' | 'status'
  >,
) {
  if (row.confirmStatus !== null && row.confirmStatus !== undefined) {
    return row.confirmStatus;
  }
  if (row.status === null || row.status === undefined) {
    return undefined;
  }
  if (row.status === 0) {
    return CASH_CONFIRM_STATUS.PENDING;
  }
  if (row.direction === 'PAYMENT') {
    if (row.status === 10) {
      return CASH_CONFIRM_STATUS.PENDING;
    }
    if (row.status === 20) {
      return CASH_CONFIRM_STATUS.CONFIRMED;
    }
    if (row.status === 30 || row.status === 40) {
      return CASH_CONFIRM_STATUS.RETURNED;
    }
  } else {
    if (row.status === 10) {
      return CASH_CONFIRM_STATUS.CONFIRMED;
    }
    if (row.status === 40) {
      return CASH_CONFIRM_STATUS.RETURNED;
    }
  }
  return undefined;
}

export function getCashConfirmStatusLabel(
  row: Pick<
    ErpConstructionFinanceApi.CashSettlement,
    'confirmStatus' | 'direction' | 'returnReason' | 'status' | 'statusName'
  >,
) {
  const status = getCashConfirmStatus(row);
  if (status === CASH_CONFIRM_STATUS.PENDING) {
    return '待确认';
  }
  if (status === CASH_CONFIRM_STATUS.CONFIRMED) {
    return '已确认';
  }
  if (status === CASH_CONFIRM_STATUS.RETURNED) {
    if (row.returnReason) {
      return '已退回';
    }
    return row.statusName || '已退回';
  }
  return '-';
}

export function getCashConfirmStatusColor(
  row: Pick<
    ErpConstructionFinanceApi.CashSettlement,
    'confirmStatus' | 'direction' | 'status'
  >,
) {
  const status = getCashConfirmStatus(row);
  if (status === CASH_CONFIRM_STATUS.PENDING) {
    return 'warning';
  }
  if (status === CASH_CONFIRM_STATUS.CONFIRMED) {
    return 'success';
  }
  if (status === CASH_CONFIRM_STATUS.RETURNED) {
    return 'error';
  }
  return 'default';
}

export function getCashBizTypeLabel(
  row: ErpConstructionFinanceApi.CashSettlement,
) {
  if (row.bizTypeName) {
    return row.bizTypeName;
  }
  if (!row.bizType) {
    return '-';
  }
  if (row.direction === 'RECEIPT') {
    return RECEIPT_TYPE_LABELS[row.bizType] ?? row.bizType;
  }
  return getPaymentTypeLabel(row.bizType) || row.bizType;
}

export function getCashCounterparty(
  row: ErpConstructionFinanceApi.CashSettlement,
) {
  return (
    row.counterpartyName ||
    row.counterparty ||
    row.customerName ||
    row.payeeName ||
    '-'
  );
}

export function getCashSourceSummary(
  row: ErpConstructionFinanceApi.CashSettlement,
) {
  return row.sourceNoSummary || row.sourceSummary || row.sourceNo || '-';
}

export function getCashAmount(row: ErpConstructionFinanceApi.CashSettlement) {
  return row.confirmAmount ?? row.amount ?? row.totalAmount;
}

export function getCashBizDate(row: ErpConstructionFinanceApi.CashSettlement) {
  return row.bizDate ?? row.receiptDate ?? row.paymentDate;
}

export function getCashRowKey(row: ErpConstructionFinanceApi.CashSettlement) {
  return row.settlementKey ?? `${row.direction}_${row.id ?? ''}`;
}

/** 出纳池搜索表单 */
export function useGridFormSchema(): VbenFormSchema[] {
  return [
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
        placeholder: '全部项目',
      },
    },
    {
      fieldName: 'keyword',
      label: '关键字',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: '单号/往来对象/来源单号',
      },
    },
    {
      fieldName: 'bizDate',
      label: '业务日期',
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

/** 出纳池列表字段 */
export function useGridColumns(): VxeTableGridOptions<CashSettlementRow>['columns'] {
  return [
    {
      field: 'no',
      title: '单号',
      minWidth: 170,
      slots: { default: 'no' },
    },
    {
      field: 'direction',
      title: '方向',
      width: 80,
      slots: { default: 'direction' },
    },
    {
      field: 'bizType',
      title: '业务类型',
      minWidth: 110,
      formatter: ({ row }) => getCashBizTypeLabel(row),
    },
    { field: 'projectName', title: '项目', minWidth: 150 },
    {
      field: 'counterpartyName',
      title: '往来对象',
      minWidth: 130,
      formatter: ({ row }) => getCashCounterparty(row),
    },
    {
      field: 'sourceNoSummary',
      title: '来源单号摘要',
      minWidth: 180,
      showOverflow: 'tooltip',
      formatter: ({ row }) => getCashSourceSummary(row),
    },
    {
      field: 'amount',
      title: '应确认金额（元）',
      minWidth: 120,
      align: 'right',
      headerAlign: 'right',
      className: ({ row }: any) => getNumericToneClass(getCashAmount(row)),
      slots: { default: 'amount' },
    },
    { field: 'accountName', title: '账户', minWidth: 120 },
    {
      field: 'confirmStatus',
      title: '状态',
      width: 100,
      slots: { default: 'status' },
    },
    {
      field: 'returnReason',
      title: '退回原因',
      minWidth: 160,
      showOverflow: 'tooltip',
    },
    {
      field: 'bizDate',
      title: '业务日期',
      width: 110,
      formatter: ({ row }) => toDateString(getCashBizDate(row)) ?? '-',
    },
    {
      title: '操作',
      width: 260,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 金额展示（负值由页面单元格插槽标红） */
export function formatCashAmount(
  row: ErpConstructionFinanceApi.CashSettlement,
) {
  return formatMoneyOrDash(getCashAmount(row));
}
