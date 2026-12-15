import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionMealApi } from '#/api/erp/construction/labor/meal-record';

import { getProjectSimpleList } from '#/api/erp/construction/project';

import { formatMoney, toDateString } from '../constants';

export const MEAL_RECORD_STATUS_DRAFT = 0;
export const MEAL_RECORD_STATUS_CONFIRMED = 10;

export const MEAL_TYPE_OPTIONS = [
  { label: '中餐', value: 'LUNCH' },
  { label: '晚餐', value: 'DINNER' },
];

export const MEAL_RECORD_STATUS_OPTIONS = [
  { label: '草稿', value: MEAL_RECORD_STATUS_DRAFT },
  { label: '已确认', value: MEAL_RECORD_STATUS_CONFIRMED },
];

export const MEAL_PAYMENT_STATUS_OPTIONS = [
  { label: '未付', value: 0 },
  { label: '部分付款', value: 10 },
  { label: '已付清', value: 20 },
];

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
    return { color: 'green', label: '已确认' };
  }
  if (status === MEAL_RECORD_STATUS_DRAFT) {
    return { color: 'orange', label: '草稿' };
  }
  return { color: 'default', label: '未登记' };
}

export function getMealPaymentStatusTag(status?: number) {
  if (status === 20) {
    return { color: 'success', label: '已付清' };
  }
  if (status === 10) {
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
    { field: 'no', title: '单号', minWidth: 165, slots: { default: 'no' } },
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
    },
    {
      field: 'unitPrice',
      title: '餐标（元）',
      width: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'totalAmount',
      title: '餐费总额',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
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
      field: 'paidAmount',
      title: '已付金额',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'unpaidAmount',
      title: '未付金额',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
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
      width: 240,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}
