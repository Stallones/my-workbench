import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionEngineeringApi } from '#/api/erp/construction/engineering';

import { getDictOptions } from '@vben/hooks';

import { getOwnerContractsByProjectId } from '#/api/erp/construction/owner-finance';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { formatMoney } from '#/views/erp/construction/finance/constants';
import { toDateString } from '#/views/erp/construction/finance/owner-constants';

/** 变更签证类型字典类型 */
export const ENG_CHANGE_TYPE_DICT = 'erp_eng_change_type';

/** 变更签证状态字典类型 */
export const ENG_CHANGE_STATUS_DICT = 'erp_eng_change_status';

/** 计量计价方式字典类型（V37 写入） */
export const MEASUREMENT_PRICING_SOURCE_DICT = 'erp_measurement_pricing_source';

/** 变更签证类型本地兜底 */
const CHANGE_TYPE_FALLBACK = [
  { label: '业主变更', value: 'OWNER_CHANGE' },
  { label: '现场签证', value: 'SITE_VISA' },
  { label: '设计变更', value: 'DESIGN_CHANGE' },
];

/** 变更签证状态本地兜底 */
const CHANGE_STATUS_FALLBACK = [
  { label: '草稿', value: 0 },
  { label: '已确认', value: 10 },
  { label: '已作废', value: 40 },
];

/** 计价来源本地兜底 */
const PRICING_SOURCE_FALLBACK = [
  { label: '协商定价', value: 'NEGOTIATED' },
  { label: 'BOQ 合同清单价', value: 'BOQ' },
  { label: '定额价', value: 'QUOTA' },
];

/** 增减方向 */
export const DIRECTION_OPTIONS = [
  { label: '增项 (+)', value: 1 },
  { label: '核减 (-)', value: -1 },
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

/** 变更签证类型下拉（字典驱动 + 本地兜底） */
export function getChangeTypeOptions() {
  const dictOptions = getDictOptions(ENG_CHANGE_TYPE_DICT, 'string').map(
    (option) => ({ label: option.label, value: option.value }),
  );
  return mergeOptions(dictOptions, CHANGE_TYPE_FALLBACK);
}

/** 变更签证类型展示 */
export function getChangeTypeLabel(value?: null | string) {
  return (
    getChangeTypeOptions().find((option) => option.value === value)?.label ??
    value ??
    ''
  );
}

/** 变更签证类型标签 */
export function getChangeTypeTag(value?: null | string) {
  switch (value) {
    case 'OWNER_CHANGE': {
      return { color: 'blue', label: getChangeTypeLabel(value) };
    }
    case 'SITE_VISA': {
      return { color: 'green', label: getChangeTypeLabel(value) };
    }
    case 'DESIGN_CHANGE': {
      return { color: 'purple', label: getChangeTypeLabel(value) };
    }
    default: {
      return { color: 'default', label: getChangeTypeLabel(value) };
    }
  }
}

/** 变更签证状态下拉（字典驱动 + 本地兜底） */
export function getChangeStatusOptions() {
  const dictOptions = getDictOptions(ENG_CHANGE_STATUS_DICT, 'number').map(
    (option) => ({ label: option.label, value: option.value }),
  );
  return mergeOptions(dictOptions, CHANGE_STATUS_FALLBACK);
}

/** 变更签证状态展示 */
export function getChangeStatusLabel(value?: null | number) {
  if (value === null || value === undefined) {
    return '';
  }
  return (
    getChangeStatusOptions().find((option) => option.value === value)?.label ??
    `${value}`
  );
}

/** 变更签证状态标签 */
export function getChangeStatusTag(status?: number) {
  switch (status) {
    case 10: {
      return { color: 'processing', label: getChangeStatusLabel(status) };
    }
    case 40: {
      return { color: 'error', label: getChangeStatusLabel(status) };
    }
    default: {
      return { color: 'default', label: getChangeStatusLabel(status) };
    }
  }
}

/** 计价来源下拉（字典驱动 + 本地兜底） */
export function getPricingSourceOptions() {
  const dictOptions = getDictOptions(
    MEASUREMENT_PRICING_SOURCE_DICT,
    'string',
  ).map((option) => ({ label: option.label, value: option.value }));
  return mergeOptions(dictOptions, PRICING_SOURCE_FALLBACK);
}

/** 计量关联标签 */
export function getMeasurementTag(row: {
  measurementId?: number;
  measurementNo?: string;
}) {
  if (row.measurementNo) {
    return { color: 'blue', label: row.measurementNo };
  }
  if (row.measurementId) {
    return { color: 'blue', label: '已入单' };
  }
  return { color: 'orange', label: '未计量' };
}

/** 金额四舍五入到 2 位（仅用于展示与行金额，提交保留原始精度） */
export function roundMoney(value?: null | number | string) {
  const amount = Number(value);
  if (!Number.isFinite(amount)) {
    return 0;
  }
  return Math.round((amount + Number.EPSILON) * 100) / 100;
}

/** 带符号金额展示（正数加 +，负数保留 -） */
export function formatSignedMoney(value?: null | number | string) {
  const amount = roundMoney(value);
  return amount > 0 ? `+${amount.toFixed(2)}` : amount.toFixed(2);
}

/** 金额正负色标 */
export function getAmountClass(value?: null | number | string) {
  const amount = Number(value);
  if (!Number.isFinite(amount) || amount === 0) {
    return '';
  }
  return amount > 0 ? 'text-green-600' : 'text-red-500';
}

/** 计算带符号行金额：direction * round(quantity * unitPrice, 2) */
export function calcSignedLineAmount(
  direction?: number,
  quantity?: number,
  unitPrice?: number,
) {
  const amount = roundMoney((quantity ?? 0) * (unitPrice ?? 0));
  return direction === -1 ? -amount : amount;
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

/** 项目下拉配置 */
export function getProjectSelectProps() {
  return {
    api: getProjectSimpleList,
    labelField: 'name',
    valueField: 'id',
    allowClear: true,
    showSearch: true,
    placeholder: '请选择项目',
  };
}

/** 业主合同下拉配置（按项目加载） */
export function getOwnerContractSelectProps(projectId?: number) {
  return {
    api: async () => await getOwnerContractsByProjectId(projectId),
    immediate: false,
    alwaysLoad: true,
    labelField: 'name',
    valueField: 'id',
    allowClear: true,
    showSearch: true,
    disabled: !projectId,
    placeholder: projectId ? '请选择业主合同' : '请先选择项目',
  };
}

/** 变更签证搜索表单 */
export function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'no',
      label: '变更单号',
      component: 'Input',
      componentProps: {
        placeholder: '请输入变更单号',
        allowClear: true,
      },
    },
    {
      fieldName: 'projectId',
      label: '项目',
      component: 'ApiSelect',
      componentProps: {
        ...getProjectSelectProps(),
        placeholder: '全部项目',
      },
    },
    {
      fieldName: 'changeType',
      label: '类型',
      component: 'Select',
      componentProps: {
        options: getChangeTypeOptions(),
        allowClear: true,
        placeholder: '全部类型',
      },
    },
    {
      fieldName: 'title',
      label: '主题',
      component: 'Input',
      componentProps: {
        placeholder: '请输入变更签证主题',
        allowClear: true,
      },
    },
    {
      fieldName: 'periodYm',
      label: '归属月份',
      component: 'DatePicker',
      componentProps: {
        picker: 'month',
        format: 'YYYY-MM',
        valueFormat: 'YYYY-MM',
        allowClear: true,
        placeholder: '全部月份',
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getChangeStatusOptions(),
        allowClear: true,
        placeholder: '全部状态',
      },
    },
    {
      fieldName: 'occurDate',
      label: '发生日期',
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

/** 变更签证列表字段 */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionEngineeringApi.ChangeOrder>['columns'] {
  return [
    { field: 'no', title: '变更单号', minWidth: 155 },
    { field: 'projectName', title: '项目', minWidth: 150 },
    {
      field: 'contractNo',
      title: '合同',
      minWidth: 170,
      formatter: ({ row }) => row.contractNo || row.contractName || '-',
    },
    {
      field: 'changeType',
      title: '类型',
      minWidth: 110,
      slots: { default: 'changeType' },
    },
    { field: 'title', title: '主题', minWidth: 200 },
    { field: 'periodYm', title: '期间', minWidth: 90 },
    {
      field: 'occurDate',
      title: '发生日期',
      minWidth: 115,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
    },
    {
      field: 'totalAmount',
      title: '净金额',
      minWidth: 130,
      align: 'right',
      slots: { default: 'totalAmount' },
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 100,
      slots: { default: 'status' },
    },
    {
      field: 'measurementNo',
      title: '计量关联',
      minWidth: 140,
      slots: { default: 'measurement' },
    },
    {
      title: '操作',
      width: 280,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 变更签证单头表单 */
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
      fieldName: 'projectId',
      label: '项目',
      component: 'ApiSelect',
      componentProps: getProjectSelectProps(),
      rules: 'selectRequired',
    },
    {
      fieldName: 'contractId',
      label: '业主合同',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['projectId'],
        componentProps: (values) =>
          getOwnerContractSelectProps(values.projectId as number | undefined),
      },
      componentProps: getOwnerContractSelectProps(),
      rules: 'selectRequired',
    },
    {
      fieldName: 'changeType',
      label: '变更类型',
      component: 'Select',
      componentProps: {
        options: getChangeTypeOptions(),
        placeholder: '请选择变更类型',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'title',
      label: '变更主题',
      component: 'Input',
      componentProps: {
        placeholder: '请输入变更/签证主题',
      },
      rules: 'required',
    },
    {
      fieldName: 'occurDate',
      label: '发生日期',
      component: 'DatePicker',
      componentProps: {
        format: 'YYYY-MM-DD',
        valueFormat: 'YYYY-MM-DD',
        placeholder: '请选择发生/签证日期',
      },
      rules: 'required',
    },
    {
      fieldName: 'periodYm',
      label: '归属月份',
      component: 'DatePicker',
      componentProps: {
        picker: 'month',
        format: 'YYYY-MM',
        valueFormat: 'YYYY-MM',
        placeholder: '请选择归属月份',
      },
      rules: 'required',
    },
    {
      fieldName: 'reason',
      label: '原因依据',
      component: 'Textarea',
      componentProps: {
        rows: 2,
        placeholder: '请输入变更/签证原因及依据描述',
      },
      formItemClass: 'col-span-2',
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

/** 变更签证明细编辑行（含表格内部行键） */
export interface ChangeOrderItemRow {
  _rowKey: number;
  id?: number;
  direction: number;
  pricingSource: string;
  boqItemId?: number;
  quotaId?: number;
  itemCode: string;
  itemName: string;
  spec: string;
  material: string;
  unit: string;
  quantity: number;
  unitPrice: number;
  remark?: string;
}

/** 变更签证明细表格字段（编辑态） */
export function useItemColumns(): VxeTableGridOptions<ChangeOrderItemRow>['columns'] {
  return [
    { type: 'seq', title: '#', width: 50, fixed: 'left' },
    {
      field: 'direction',
      title: '增减',
      width: 110,
      slots: { default: 'direction' },
    },
    {
      field: 'pricingSource',
      title: '计价来源',
      width: 125,
      slots: { default: 'pricingSource' },
    },
    {
      field: 'itemName',
      title: '清单/定额项 / 工作内容',
      minWidth: 260,
      slots: { default: 'itemSelect' },
    },
    { field: 'spec', title: '规格', minWidth: 120, slots: { default: 'spec' } },
    {
      field: 'material',
      title: '材质',
      minWidth: 90,
      slots: { default: 'material' },
    },
    { field: 'unit', title: '单位', minWidth: 70, slots: { default: 'unit' } },
    {
      field: 'quantity',
      title: '数量',
      width: 120,
      slots: { default: 'quantity' },
    },
    {
      field: 'unitPrice',
      title: '单价',
      width: 120,
      slots: { default: 'unitPrice' },
    },
    {
      field: 'amount',
      title: '行金额',
      width: 130,
      align: 'right',
      slots: { default: 'amount' },
    },
    {
      field: 'remark',
      title: '备注',
      minWidth: 150,
      slots: { default: 'remark' },
    },
    {
      title: '操作',
      width: 70,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 单价展示 */
export function formatUnitPrice(value?: null | number | string) {
  return formatMoney(value);
}
