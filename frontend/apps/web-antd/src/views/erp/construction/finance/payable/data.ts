import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { createNumericColumnOptions } from '#/adapter/vxe-table';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getSupplierSimpleList } from '#/api/erp/purchase/supplier';

import { toDateString } from '../owner-constants';
import {
  formatMoneyOrDash,
  getPayableSourceTypeLabel,
  getPayableStatusLabel,
} from '../payment-helpers';

/** 应付台账搜索表单：阶段滑块置于主表标题后 */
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
      fieldName: 'supplierId',
      label: '供应商',
      component: 'ApiSelect',
      componentProps: {
        api: getSupplierSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '全部供应商',
      },
    },
  ];
}

/** 应付台账列表字段 */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionFinanceApi.Payable>['columns'] {
  return [
    { type: 'checkbox', width: 44, fixed: 'left' },
    {
      field: 'sourceType',
      title: '来源类型',
      minWidth: 130,
      formatter: ({ row }) =>
        row.sourceTypeName || getPayableSourceTypeLabel(row.sourceType),
    },
    {
      field: 'sourceNo',
      title: '来源单号',
      minWidth: 170,
      slots: { default: 'sourceNo' },
    },
    {
      field: 'sourceDate',
      title: '应付日期',
      minWidth: 115,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
    },
    { field: 'projectName', title: '项目', minWidth: 170 },
    { field: 'payeeName', title: '收款方', minWidth: 140 },
    {
      field: 'totalAmount',
      title: '应付总额（元）',
      minWidth: 130,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoneyOrDash(cellValue),
    },
    {
      field: 'paidAmount',
      title: '已付/已退（元）',
      minWidth: 130,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoneyOrDash(cellValue),
    },
    {
      field: 'unpaidAmount',
      title: '待付/待抵扣（元）',
      minWidth: 135,
      ...createNumericColumnOptions(),
      slots: { default: 'unpaidAmount' },
    },
    {
      field: 'pendingPaymentAmount',
      title: '待出纳确认（元）',
      minWidth: 160,
      ...createNumericColumnOptions(),
      slots: { default: 'pendingPaymentAmount' },
    },
    {
      field: 'availableAmount',
      title: '可发起金额（元）',
      minWidth: 135,
      ...createNumericColumnOptions(),
      slots: { default: 'availableAmount' },
    },
    {
      field: 'projectAllocationEstimated',
      title: '归属口径',
      minWidth: 100,
      slots: { default: 'estimated' },
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 110,
      slots: { default: 'status' },
    },
    {
      title: '操作',
      width: 210,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 状态展示 */
export function getPayableStatusTag(status?: number) {
  switch (status) {
    case 10: {
      return { color: 'processing', label: getPayableStatusLabel(status) };
    }
    case 20: {
      return { color: 'success', label: getPayableStatusLabel(status) };
    }
    default: {
      return { color: 'default', label: getPayableStatusLabel(status) };
    }
  }
}
