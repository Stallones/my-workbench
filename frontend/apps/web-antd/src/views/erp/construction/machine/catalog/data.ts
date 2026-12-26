import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionMachineApi } from '#/api/erp/construction/machine';

import { getDictOptions } from '@vben/hooks';

import { createNumericColumnOptions } from '#/adapter/vxe-table';
import { getSupplierSimpleList } from '#/api/erp/purchase/supplier';
import { formatMoney } from '#/views/erp/construction/finance/constants';

/** 机械权属字典类型 */
export const MACHINE_OWNERSHIP_DICT = 'erp_machine_ownership_type';

/** 机械档案状态字典类型 */
export const MACHINE_STATUS_DICT = 'erp_machine_status';

/** 权属本地兜底（字典未加载时保证下拉可用） */
const OWNERSHIP_TYPE_FALLBACK = [
  { label: '外租机械', value: 'LEASED' },
  { label: '自有机械', value: 'OWNED' },
];

/** 状态本地兜底 */
const MACHINE_STATUS_FALLBACK = [
  { label: '启用', value: 0 },
  { label: '停用', value: 1 },
];

/** 合并字典选项与本地兜底选项（本地仅补充缺失值） */
function mergeOptions<T extends number | string>(
  primary: Array<{ label: string; value: T }>,
  fallback: Array<{ label: string; value: T }>,
) {
  const exists = new Set(primary.map((option) => String(option.value)));
  return [
    ...primary,
    ...fallback.filter((option) => !exists.has(String(option.value))),
  ];
}

/** 权属下拉（字典驱动 + 本地兜底） */
export function getOwnershipTypeOptions() {
  const dictOptions = getDictOptions(MACHINE_OWNERSHIP_DICT, 'string').map(
    (option) => ({ label: option.label, value: option.value }),
  );
  return mergeOptions(dictOptions, OWNERSHIP_TYPE_FALLBACK);
}

/** 机械档案状态下拉（字典驱动 + 本地兜底） */
export function getMachineStatusOptions() {
  const dictOptions = getDictOptions(MACHINE_STATUS_DICT, 'number').map(
    (option) => ({ label: option.label, value: option.value }),
  );
  return mergeOptions(dictOptions, MACHINE_STATUS_FALLBACK);
}

/** 权属展示 */
export function getOwnershipTypeLabel(value?: null | string) {
  return (
    getOwnershipTypeOptions().find((option) => option.value === value)?.label ??
    value ??
    ''
  );
}

/** 权属短标签（列表 Tag 使用“外租/自有”） */
export function getOwnershipShortLabel(value?: null | string) {
  if (value === 'LEASED') {
    return '外租';
  }
  if (value === 'OWNED') {
    return '自有';
  }
  return getOwnershipTypeLabel(value);
}

/** 机械状态展示 */
export function getMachineStatusLabel(value?: null | number) {
  if (value === null || value === undefined) {
    return '';
  }
  return (
    getMachineStatusOptions().find((option) => option.value === value)?.label ??
    `${value}`
  );
}

/** 机械状态标签 */
export function getMachineStatusTag(status?: number) {
  return status === 0
    ? { color: 'success', label: getMachineStatusLabel(status) }
    : { color: 'default', label: getMachineStatusLabel(status) };
}

/** 错误信息兼容提取（后端业务异常或普通 Error） */
export function getErrorMessage(error: unknown, fallback = '操作失败') {
  if (
    error !== null &&
    typeof error === 'object' &&
    'message' in error &&
    typeof error.message === 'string' &&
    error.message
  ) {
    return error.message;
  }
  return fallback;
}

/** 新增/修改机械档案表单 */
export function useFormSchema(): VbenFormSchema[] {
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
      fieldName: 'name',
      label: '机械名称',
      component: 'Input',
      componentProps: {
        placeholder: '请输入机械名称，如：25T 汽车吊',
      },
      rules: 'required',
    },
    {
      fieldName: 'model',
      label: '型号/规格',
      component: 'Input',
      componentProps: {
        placeholder: '请输入型号/规格',
      },
    },
    {
      fieldName: 'plateOrSerial',
      label: '车牌/机身号',
      component: 'Input',
      componentProps: {
        placeholder: '请输入车牌号或出厂机身号',
      },
    },
    {
      fieldName: 'ownershipType',
      label: '权属类型',
      component: 'RadioGroup',
      componentProps: {
        options: getOwnershipTypeOptions(),
        buttonStyle: 'solid',
        optionType: 'button',
      },
      defaultValue: 'LEASED',
      rules: 'selectRequired',
    },
    {
      fieldName: 'supplierId',
      label: '出租供应商',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['ownershipType'],
        show: (values) => values.ownershipType === 'LEASED',
        rules: (values) =>
          values.ownershipType === 'LEASED' ? 'selectRequired' : null,
      },
      componentProps: {
        api: () => getSupplierSimpleList('MACHINE'),
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择出租供应商',
      },
    },
    {
      fieldName: 'defaultDailyRate',
      label: '默认日租',
      component: 'InputNumber',
      dependencies: {
        triggerFields: ['ownershipType'],
        disabled: (values) => values.ownershipType === 'OWNED',
      },
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 10,
        placeholder: '元/天，仅外租机械',
      },
      defaultValue: 0,
    },
    {
      fieldName: 'fuelIncluded',
      label: '租金含油',
      component: 'Switch',
      dependencies: {
        triggerFields: ['ownershipType'],
        show: (values) => values.ownershipType === 'LEASED',
      },
      componentProps: {
        checkedChildren: '含油',
        unCheckedChildren: '不含油',
      },
      defaultValue: false,
    },
    {
      fieldName: 'repairIncluded',
      label: '租金含修',
      component: 'Switch',
      dependencies: {
        triggerFields: ['ownershipType'],
        show: (values) => values.ownershipType === 'LEASED',
      },
      componentProps: {
        checkedChildren: '含修',
        unCheckedChildren: '不含修',
      },
      defaultValue: false,
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getMachineStatusOptions(),
        placeholder: '请选择状态',
      },
      defaultValue: 0,
    },
    {
      fieldName: 'remark',
      label: '备注',
      component: 'Textarea',
      componentProps: {
        rows: 2,
        placeholder: '请输入备注',
      },
      formItemClass: 'col-span-2',
    },
  ];
}

/** 机械目录搜索表单 */
export function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'no',
      label: '机械编号',
      component: 'Input',
      componentProps: {
        placeholder: '请输入机械编号',
        allowClear: true,
      },
    },
    {
      fieldName: 'name',
      label: '机械名称',
      component: 'Input',
      componentProps: {
        placeholder: '请输入机械名称',
        allowClear: true,
      },
    },
    {
      fieldName: 'plateOrSerial',
      label: '车牌/机身号',
      component: 'Input',
      componentProps: {
        placeholder: '请输入车牌/机身号',
        allowClear: true,
      },
    },
    {
      fieldName: 'ownershipType',
      label: '权属类型',
      component: 'Select',
      componentProps: {
        options: getOwnershipTypeOptions(),
        allowClear: true,
        placeholder: '全部权属',
      },
    },
    {
      fieldName: 'supplierId',
      label: '供应商',
      component: 'ApiSelect',
      componentProps: {
        api: () => getSupplierSimpleList('MACHINE'),
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '全部供应商',
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getMachineStatusOptions(),
        allowClear: true,
        placeholder: '全部状态',
      },
    },
  ];
}

/** 机械目录列表字段 */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionMachineApi.Machine>['columns'] {
  return [
    { field: 'no', title: '机械编号', minWidth: 150 },
    { field: 'name', title: '机械名称', minWidth: 160 },
    { field: 'model', title: '型号/规格', minWidth: 120 },
    { field: 'plateOrSerial', title: '车牌/机身号', minWidth: 130 },
    {
      field: 'ownershipType',
      title: '权属',
      minWidth: 100,
      slots: { default: 'ownershipType' },
    },
    { field: 'supplierName', title: '供应商', minWidth: 150 },
    {
      field: 'defaultDailyRate',
      title: '默认日租（元）',
      minWidth: 120,
      ...createNumericColumnOptions(),
      formatter: 'formatAmount2',
    },
    {
      field: 'fuelIncluded',
      title: '含油',
      minWidth: 90,
      slots: { default: 'fuelIncluded' },
    },
    {
      field: 'repairIncluded',
      title: '含修',
      minWidth: 90,
      slots: { default: 'repairIncluded' },
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 90,
      slots: { default: 'status' },
    },
    {
      title: '操作',
      width: 220,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 单机成本统计字段 */
export function useCostSummaryColumns(): VxeTableGridOptions<ErpConstructionMachineApi.MachineCostSummary>['columns'] {
  return [
    {
      field: 'machineName',
      title: '机械',
      minWidth: 220,
      slots: { default: 'machine' },
    },
    {
      field: 'ownershipType',
      title: '权属',
      minWidth: 100,
      formatter: ({ cellValue }) => getOwnershipTypeLabel(cellValue),
    },
    {
      field: 'settlementAmount',
      title: '台班租金',
      minWidth: 130,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'reimburseAmount',
      title: '油修报销',
      minWidth: 130,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'otherEntryAmount',
      title: '其他费用',
      minWidth: 130,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'totalAmount',
      title: '合计',
      minWidth: 130,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
  ];
}
