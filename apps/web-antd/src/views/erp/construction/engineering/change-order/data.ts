import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionEngineeringApi } from '#/api/erp/construction/engineering';

import { getDictOptions } from '@vben/hooks';

import {
  getContractSimpleList,
  getProjectSimpleList,
} from '#/api/erp/construction/project';
import { getRangePickerDefaultProps } from '#/utils';
import { formatMoney } from '#/views/erp/construction/finance/constants';
import { toDateString } from '#/views/erp/construction/finance/owner-constants';

export const ERP_ENG_CHANGE_TYPE_DICT = 'erp_eng_change_type';
export const ERP_ENG_CHANGE_STATUS_DICT = 'erp_eng_change_status';

const CHANGE_TYPE_FALLBACK = [
  { label: '每日签证', value: 'SITE_VISA' },
  { label: '甲方变更', value: 'OWNER_CHANGE' },
  { label: '设计变更', value: 'DESIGN_CHANGE' },
];

const CHANGE_STATUS_FALLBACK = [
  { label: '草稿', value: 0 },
  { label: '已确认', value: 10 },
  { label: '已作废', value: 40 },
];

const PRICING_SOURCE_FALLBACK = [
  { label: '合同清单价', value: 'BOQ' },
  { label: '定额参考价', value: 'QUOTA' },
  { label: '协商定价', value: 'NEGOTIATED' },
];

export function getChangeTypeOptions() {
  const options = getDictOptions(ERP_ENG_CHANGE_TYPE_DICT, 'string');
  return options.length > 0 ? options : CHANGE_TYPE_FALLBACK;
}

export function getChangeStatusOptions() {
  const options = getDictOptions(ERP_ENG_CHANGE_STATUS_DICT, 'number');
  return options.length > 0 ? options : CHANGE_STATUS_FALLBACK;
}

export function getPricingSourceOptions() {
  return PRICING_SOURCE_FALLBACK;
}

export function getChangeTypeTag(value?: string) {
  if (value === 'OWNER_CHANGE') {
    return { color: 'blue', label: '甲方变更' };
  }
  if (value === 'DESIGN_CHANGE') {
    return { color: 'purple', label: '设计变更' };
  }
  return { color: 'cyan', label: '每日签证' };
}

export function getChangeStatusTag(status?: number) {
  if (status === 10) {
    return { color: 'success', label: '已确认' };
  }
  if (status === 40) {
    return { color: 'error', label: '已作废' };
  }
  return { color: 'default', label: '草稿' };
}

export function getMeasurementTag(row: {
  measurementId?: number;
  measurementNo?: string;
  status?: number;
}) {
  if (row.status === 40) {
    return { color: 'default', label: '已作废' };
  }
  if (row.measurementId) {
    return {
      color: 'processing',
      label: row.measurementNo ? `已计量 · ${row.measurementNo}` : '已计量',
    };
  }
  if (row.status === 10) {
    return { color: 'success', label: '待月度计量' };
  }
  return { color: 'default', label: '草稿未确认' };
}

export function roundMoney(value: number): number {
  return Math.round((value + Number.EPSILON) * 100) / 100;
}

export function formatSignedMoney(value?: null | number | string) {
  const num = Number(value ?? 0);
  if (!Number.isFinite(num) || num === 0) {
    return '0.00';
  }
  return num > 0 ? `+${formatMoney(num)}` : `-${formatMoney(Math.abs(num))}`;
}

export function getAmountClass(value?: null | number | string) {
  const num = Number(value ?? 0);
  if (num < 0) {
    return 'text-red-500';
  }
  if (num > 0) {
    return 'text-green-600';
  }
  return 'text-muted-foreground';
}

export function getErrorMessage(error: unknown, fallback = '操作失败') {
  if (
    error &&
    typeof error === 'object' &&
    'message' in error &&
    typeof (error as { message?: unknown }).message === 'string'
  ) {
    return (error as { message: string }).message;
  }
  if (typeof error === 'string' && error) {
    return error;
  }
  return fallback;
}

export const CHANGE_ORDER_MEASURED_OPTIONS = [
  { label: '待月度计量', value: false },
  { label: '已导入月度计量', value: true },
];

export function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'projectId',
      label: '所属项目',
      component: 'ApiSelect',
      componentProps: {
        allowClear: true,
        showSearch: true,
        optionFilterProp: 'label',
        placeholder: '全部项目',
        api: getProjectSimpleList,
        labelField: 'name',
        valueField: 'id',
      },
    },
    {
      fieldName: 'periodYm',
      label: '归属月份',
      component: 'DatePicker',
      componentProps: {
        picker: 'month',
        valueFormat: 'YYYY-MM',
        placeholder: '选择月份',
        allowClear: true,
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        allowClear: true,
        options: getChangeStatusOptions(),
        placeholder: '全部状态',
      },
    },
    {
      fieldName: 'measured',
      label: '月度计量',
      component: 'Select',
      componentProps: {
        allowClear: true,
        options: CHANGE_ORDER_MEASURED_OPTIONS,
        placeholder: '全部',
      },
    },
    {
      fieldName: 'contractId',
      label: '业主合同',
      component: 'ApiSelect',
      componentProps: {
        allowClear: true,
        showSearch: true,
        optionFilterProp: 'label',
        placeholder: '全部合同',
        api: () => getContractSimpleList(),
        labelField: 'name',
        valueField: 'id',
      },
    },
    {
      fieldName: 'occurDate',
      label: '签证日期',
      component: 'RangePicker',
      componentProps: {
        ...getRangePickerDefaultProps(),
        allowClear: true,
      },
    },
    {
      fieldName: 'no',
      label: '签证单号',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: '输入每日签证单号',
      },
    },
  ];
}

export function useGridColumns(): VxeTableGridOptions<ErpConstructionEngineeringApi.ChangeOrder>['columns'] {
  return [
    { type: 'seq', width: 55, title: '序号' },
    { field: 'no', title: '单号', minWidth: 155, slots: { default: 'no' } },
    {
      field: 'occurDate',
      title: '签证日期',
      minWidth: 110,
      formatter: ({ cellValue }) => toDateString(cellValue) || '-',
    },
    { field: 'periodYm', title: '归属月份', width: 95 },
    { field: 'projectName', title: '所属项目', minWidth: 140 },
    { field: 'contractName', title: '业主合同', minWidth: 140 },
    {
      field: 'workContent',
      title: '工作内容',
      minWidth: 240,
      slots: { default: 'workContent' },
    },
    {
      field: 'workerCount',
      title: '工人数',
      width: 85,
      align: 'right',
      formatter: ({ cellValue }) =>
        cellValue === null || cellValue === undefined ? '-' : `${cellValue}`,
    },
    {
      field: 'workHours',
      title: '总工时(h)',
      width: 95,
      align: 'right',
      formatter: ({ cellValue }) =>
        cellValue === null || cellValue === undefined ? '-' : `${cellValue}`,
    },
    {
      field: 'imageUrls',
      title: '现场照片',
      minWidth: 150,
      slots: { default: 'images' },
    },
    {
      field: 'totalAmount',
      title: '签证金额',
      minWidth: 130,
      align: 'right',
      slots: { default: 'totalAmount' },
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 95,
      slots: { default: 'status' },
    },
    {
      field: 'measurementNo',
      title: '月度计量状态',
      minWidth: 145,
      slots: { default: 'measurement' },
    },
    { field: 'remark', title: '备注', minWidth: 130 },
    {
      title: '操作',
      width: 240,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}
