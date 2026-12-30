import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionMealApi } from '#/api/erp/construction/labor/meal-record';

import { createNumericColumnOptions } from '#/adapter/vxe-table';
import { getProjectSimpleList } from '#/api/erp/construction/project';

import { toDateString } from '../constants';

export const MEAL_RECORD_STATUS_DRAFT = 0;
export const MEAL_RECORD_STATUS_CONFIRMED = 10;

export const MEAL_PAYMENT_STATUS_UNPAID = 0;
export const MEAL_PAYMENT_STATUS_PARTIAL = 10;
export const MEAL_PAYMENT_STATUS_PAID = 20;

export const MEAL_TYPE_OPTIONS = [
  { label: '中餐', value: 'LUNCH' },
  { label: '晚餐', value: 'DINNER' },
];

export const MEAL_RECORD_STATUS_OPTIONS = [
  { label: '草稿', value: MEAL_RECORD_STATUS_DRAFT },
  { label: '已入应付', value: MEAL_RECORD_STATUS_CONFIRMED },
];

export const MEAL_PAYMENT_STATUS_OPTIONS = [
  { label: '未付', value: MEAL_PAYMENT_STATUS_UNPAID },
  { label: '部分付款', value: MEAL_PAYMENT_STATUS_PARTIAL },
  { label: '已付清', value: MEAL_PAYMENT_STATUS_PAID },
];

export function formatMealDateRange(startDate?: string, endDate?: string) {
  const start = toDateString(startDate) ?? '';
  const end = toDateString(endDate) ?? '';
  if (!start && !end) {
    return '-';
  }
  if (start === end || !end) {
    return start;
  }
  if (!start) {
    return end;
  }
  return `${start} ~ ${end}`;
}

export function getMealTypeTag(mealType?: string) {
  if (mealType === 'LUNCH') {
    return { color: 'orange', label: '中餐' };
  }
  if (mealType === 'DINNER') {
    return { color: 'blue', label: '晚餐' };
  }
  return { color: 'default', label: mealType ?? '-' };
}

export function getMealRecordStatusTag(status?: number) {
  if (status === MEAL_RECORD_STATUS_CONFIRMED) {
    return { color: 'green', label: '已入应付' };
  }
  if (status === MEAL_RECORD_STATUS_DRAFT) {
    return { color: 'orange', label: '草稿' };
  }
  return { color: 'default', label: '未登记' };
}

export function getMealPaymentStatusTag(status?: number) {
  if (status === MEAL_PAYMENT_STATUS_PAID) {
    return { color: 'success', label: '已付清' };
  }
  if (status === MEAL_PAYMENT_STATUS_PARTIAL) {
    return { color: 'processing', label: '部分付款' };
  }
  return { color: 'default', label: '未付' };
}

export function useMealRecordFormSchema(): VbenFormSchema[] {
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
      fieldName: 'mealDateRange',
      label: '用餐日期',
      component: 'RangePicker',
      componentProps: {
        format: 'YYYY-MM-DD',
        valueFormat: 'YYYY-MM-DD',
        allowClear: true,
        placeholder: ['开始日期', '结束日期'],
      },
    },
    {
      fieldName: 'mealType',
      label: '餐次',
      component: 'Select',
      componentProps: {
        options: MEAL_TYPE_OPTIONS,
        allowClear: true,
        placeholder: '全部餐次',
      },
    },
    {
      fieldName: 'status',
      label: '单据状态',
      component: 'Select',
      componentProps: {
        options: MEAL_RECORD_STATUS_OPTIONS,
        allowClear: true,
        placeholder: '全部状态',
      },
    },
    {
      fieldName: 'paymentStatus',
      label: '付款状态',
      component: 'Select',
      componentProps: {
        options: MEAL_PAYMENT_STATUS_OPTIONS,
        allowClear: true,
        placeholder: '全部付款状态',
      },
    },
    {
      fieldName: 'payeeName',
      label: '收款方',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: '收款方名称',
      },
    },
  ];
}

export function useMealRecordColumns(): VxeTableGridOptions<ErpConstructionMealApi.MealRecord>['columns'] {
  return [
    { type: 'checkbox', width: 44, fixed: 'left' },
    { field: 'no', title: '单号', minWidth: 195, slots: { default: 'no' } },
    {
      field: 'mealDate',
      title: '日期',
      minWidth: 110,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
    },
    { field: 'projectName', title: '项目', minWidth: 160 },
    {
      field: 'mealType',
      title: '餐次',
      width: 90,
      slots: { default: 'mealType' },
    },
    {
      field: 'mealCount',
      title: '餐次数',
      width: 90,
      align: 'right',
      headerAlign: 'right',
      className: 'tabular-nums',
    },
    {
      field: 'unitPrice',
      title: '餐标（元）',
      width: 110,
      ...createNumericColumnOptions(),
      formatter: 'formatAmount2',
    },
    {
      field: 'totalAmount',
      title: '餐费总额（元）',
      minWidth: 130,
      ...createNumericColumnOptions(),
      formatter: 'formatAmount2',
    },
    {
      field: 'payeeName',
      title: '收款方',
      minWidth: 120,
      formatter: ({ cellValue }) => cellValue || '餐费',
    },
    {
      field: 'status',
      title: '单据状态',
      width: 100,
      slots: { default: 'status' },
    },
    {
      field: 'settlementNo',
      title: '所属汇总单',
      minWidth: 195,
      slots: { default: 'settlementNo' },
    },
    {
      field: 'paymentStatus',
      title: '付款状态',
      width: 100,
      slots: { default: 'paymentStatus' },
    },
    { field: 'remark', title: '备注', minWidth: 140 },
    {
      title: '操作',
      width: 190,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

export function useMealSettlementFormSchema(): VbenFormSchema[] {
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
      fieldName: 'no',
      label: '汇总单号',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: 'CFHZ 单号',
      },
    },
    {
      fieldName: 'dateRange',
      label: '结算截止日期',
      component: 'RangePicker',
      componentProps: {
        format: 'YYYY-MM-DD',
        valueFormat: 'YYYY-MM-DD',
        allowClear: true,
        placeholder: ['开始日期', '结束日期'],
      },
    },
    {
      fieldName: 'payeeName',
      label: '收款方',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: '收款方名称',
      },
    },
    {
      fieldName: 'paymentStatus',
      label: '付款状态',
      component: 'Select',
      componentProps: {
        options: MEAL_PAYMENT_STATUS_OPTIONS,
        allowClear: true,
        placeholder: '全部付款状态',
      },
    },
  ];
}

export function useMealSettlementColumns(): VxeTableGridOptions<ErpConstructionMealApi.MealSettlement>['columns'] {
  return [
    { field: 'no', title: '汇总单号', minWidth: 175, slots: { default: 'no' } },
    { field: 'projectName', title: '项目', minWidth: 160 },
    {
      field: 'startDate',
      title: '用餐区间',
      minWidth: 195,
      formatter: ({ row }) => formatMealDateRange(row.startDate, row.endDate),
    },
    {
      field: 'recordCount',
      title: '餐次条数',
      width: 90,
      align: 'right',
      headerAlign: 'right',
      className: 'tabular-nums',
    },
    {
      field: 'mealCount',
      title: '总餐次（中 / 晚）',
      minWidth: 150,
      align: 'right',
      headerAlign: 'right',
      className: 'tabular-nums',
      formatter: ({ row }) =>
        `${row.mealCount ?? 0}（${row.lunchCount ?? 0} / ${row.dinnerCount ?? 0}）`,
    },
    {
      field: 'totalAmount',
      title: '应付总额（元）',
      minWidth: 130,
      ...createNumericColumnOptions(),
      formatter: 'formatAmount2',
    },
    {
      field: 'payeeName',
      title: '收款方',
      minWidth: 120,
      formatter: ({ cellValue }) => cellValue || '餐费',
    },
    {
      field: 'paidAmount',
      title: '已付金额（元）',
      minWidth: 120,
      ...createNumericColumnOptions(),
      formatter: 'formatAmount2',
    },
    {
      field: 'unpaidAmount',
      title: '未付金额（元）',
      minWidth: 120,
      ...createNumericColumnOptions(),
      formatter: 'formatAmount2',
    },
    {
      field: 'paymentStatus',
      title: '付款状态',
      width: 125,
      slots: { default: 'paymentStatus' },
    },
    {
      field: 'confirmTime',
      title: '确认时间',
      minWidth: 130,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
    },
    { field: 'remark', title: '备注', minWidth: 140 },
    {
      title: '操作',
      width: 165,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}
