import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionEngineeringApi } from '#/api/erp/construction/engineering';

import { getDictOptions } from '@vben/hooks';

import {
  getTeamSimpleList,
  getWorkerSimpleList,
} from '#/api/erp/construction/labor';
import { getOwnerContractsByProjectId } from '#/api/erp/construction/owner-finance';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getSupplierSimpleList } from '#/api/erp/purchase/supplier';
import { formatMoney } from '#/views/erp/construction/finance/constants';
import { toDateString } from '#/views/erp/construction/finance/owner-constants';

import { getMeasurementTag } from '../change-order/data';

export { getMeasurementTag };

export {
  getErrorMessage,
  getPricingSourceOptions,
  roundMoney,
} from '../change-order/data';

/** 返工责任归属字典类型 */
export const ENG_REWORK_LIABILITY_DICT = 'erp_eng_rework_liability';

/** 返工单状态字典类型 */
export const ENG_REWORK_STATUS_DICT = 'erp_eng_rework_status';

/** 责任归属本地兜底 */
const LIABILITY_FALLBACK = [
  { label: '甲方原因', value: 'OWNER' },
  { label: '乙方自责', value: 'SELF' },
  { label: '供应商原因', value: 'SUPPLIER' },
];

/** 返工状态本地兜底 */
const REWORK_STATUS_FALLBACK = [
  { label: '草稿', value: 0 },
  { label: '已确认', value: 10 },
  { label: '已作废', value: 40 },
];

/** 责任归属快捷筛选 Tab */
export const LIABILITY_TAB_OPTIONS = [
  { label: '全部', value: 'ALL' },
  { label: '甲方原因可计量', value: 'OWNER' },
  { label: '乙方自责', value: 'SELF' },
  { label: '供应商责任', value: 'SUPPLIER' },
];

/** 关联扣款/赔款来源类型 */
export const DEDUCT_SOURCE_OPTIONS = [
  // OTHER_ENTRY 只能由其他收支单的「返工赔款」系统联动登记，禁止手工伪造
  { label: '工资单扣款', value: 'PAYROLL' },
  { label: '采购退货', value: 'PURCHASE_RETURN' },
  { label: '其他', value: 'OTHER' },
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

/** 责任归属下拉（字典驱动 + 本地兜底） */
export function getLiabilityOptions() {
  const dictOptions = getDictOptions(ENG_REWORK_LIABILITY_DICT, 'string').map(
    (option) => ({ label: option.label, value: option.value }),
  );
  return mergeOptions(dictOptions, LIABILITY_FALLBACK);
}

/** 责任归属展示 */
export function getLiabilityLabel(value?: null | string) {
  return (
    getLiabilityOptions().find((option) => option.value === value)?.label ??
    value ??
    ''
  );
}

/** 责任归属标签 */
export function getLiabilityTag(value?: null | string) {
  switch (value) {
    case 'OWNER': {
      return { color: 'processing', label: getLiabilityLabel(value) };
    }
    case 'SELF': {
      return { color: 'warning', label: getLiabilityLabel(value) };
    }
    case 'SUPPLIER': {
      return { color: 'error', label: getLiabilityLabel(value) };
    }
    default: {
      return { color: 'default', label: getLiabilityLabel(value) };
    }
  }
}

/** 返工状态下拉（字典驱动 + 本地兜底） */
export function getReworkStatusOptions() {
  const dictOptions = getDictOptions(ENG_REWORK_STATUS_DICT, 'number').map(
    (option) => ({ label: option.label, value: option.value }),
  );
  return mergeOptions(dictOptions, REWORK_STATUS_FALLBACK);
}

/** 返工状态展示 */
export function getReworkStatusLabel(value?: null | number) {
  if (value === null || value === undefined) {
    return '';
  }
  return (
    getReworkStatusOptions().find((option) => option.value === value)?.label ??
    `${value}`
  );
}

/** 返工状态标签 */
export function getReworkStatusTag(status?: number) {
  switch (status) {
    case 10: {
      return { color: 'processing', label: getReworkStatusLabel(status) };
    }
    case 40: {
      return { color: 'error', label: getReworkStatusLabel(status) };
    }
    default: {
      return { color: 'default', label: getReworkStatusLabel(status) };
    }
  }
}

/** 扣款来源展示 */
export function getDeductSourceLabel(value?: null | string) {
  return (
    DEDUCT_SOURCE_OPTIONS.find((option) => option.value === value)?.label ??
    value ??
    ''
  );
}

/** 未追偿金额（优先取后端字段，兜底 = 返工金额 - 已关联） */
export function getUndeductedAmount(row: ErpConstructionEngineeringApi.Rework) {
  if (row.undeductedAmount !== undefined && row.undeductedAmount !== null) {
    return row.undeductedAmount;
  }
  return Math.max((row.totalAmount ?? 0) - (row.deductAmount ?? 0), 0);
}

/** 返工计量关联标签：仅甲方原因可计量，其余显示不计量 */
export function getReworkMeasurementTag(
  row: ErpConstructionEngineeringApi.Rework,
) {
  if (row.liabilityType !== 'OWNER') {
    return { color: 'default', label: '不计量' };
  }
  return getMeasurementTag(row);
}

/** 责任方展示文本（供应商 / 班组+工人 / 甲方指令人） */
export function getResponsiblePartyText(
  row: ErpConstructionEngineeringApi.Rework,
) {
  if (row.liabilityType === 'SUPPLIER') {
    return (
      row.supplierName || (row.supplierId ? `供应商 #${row.supplierId}` : '-')
    );
  }
  if (row.liabilityType === 'SELF') {
    const party = [
      row.teamName || (row.teamId ? `班组 #${row.teamId}` : ''),
      row.workerName || (row.workerId ? `工人 #${row.workerId}` : ''),
    ].filter(Boolean);
    return party.length > 0 ? party.join(' / ') : '-';
  }
  return row.responsiblePartyName || '-';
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

/** 供应商下拉配置 */
export function getSupplierSelectProps() {
  return {
    api: getSupplierSimpleList,
    labelField: 'name',
    valueField: 'id',
    allowClear: true,
    showSearch: true,
    placeholder: '请选择责任供应商',
  };
}

/** 班组下拉配置（按项目加载） */
export function getTeamSelectProps(projectId?: number) {
  return {
    api: async () => await getTeamSimpleList({ projectId, status: 0 }),
    immediate: false,
    alwaysLoad: true,
    labelField: 'name',
    valueField: 'id',
    allowClear: true,
    showSearch: true,
    disabled: !projectId,
    placeholder: projectId ? '可选：选择责任班组' : '请先选择项目',
  };
}

/** 工人下拉配置 */
export function getWorkerSelectProps() {
  return {
    api: async () => await getWorkerSimpleList({ status: 0 }),
    immediate: false,
    alwaysLoad: true,
    labelField: 'name',
    valueField: 'id',
    allowClear: true,
    showSearch: true,
    placeholder: '可选：选择责任工人',
  };
}

/** 返工单搜索表单 */
export function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'no',
      label: '返工单号',
      component: 'Input',
      componentProps: {
        placeholder: '请输入返工单号',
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
      fieldName: 'title',
      label: '返工事项',
      component: 'Input',
      componentProps: {
        placeholder: '请输入返工部位/事项标题',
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
        options: getReworkStatusOptions(),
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

/** 返工单列表字段 */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionEngineeringApi.Rework>['columns'] {
  return [
    { field: 'no', title: '返工单号', minWidth: 155 },
    { field: 'projectName', title: '项目', minWidth: 150 },
    {
      field: 'contractNo',
      title: '合同',
      minWidth: 150,
      formatter: ({ row }) => row.contractNo || row.contractName || '-',
    },
    {
      field: 'liabilityType',
      title: '责任归属',
      minWidth: 110,
      slots: { default: 'liabilityType' },
    },
    {
      field: 'responsibleParty',
      title: '责任方',
      minWidth: 160,
      formatter: ({ row }) => getResponsiblePartyText(row),
    },
    { field: 'title', title: '返工事项', minWidth: 190 },
    {
      field: 'occurDate',
      title: '发生日期',
      minWidth: 115,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
    },
    { field: 'periodYm', title: '期间', minWidth: 90 },
    {
      field: 'totalAmount',
      title: '返工金额',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'deductAmount',
      title: '已扣 / 未扣',
      minWidth: 160,
      slots: { default: 'deduct' },
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 100,
      slots: { default: 'status' },
    },
    {
      field: 'measurementId',
      title: '计量关联',
      minWidth: 130,
      slots: { default: 'measurement' },
    },
    {
      title: '操作',
      width: 320,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 返工单主表单 */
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
        triggerFields: ['projectId', 'liabilityType'],
        componentProps: (values) =>
          getOwnerContractSelectProps(values.projectId as number | undefined),
        required: (values) => values.liabilityType === 'OWNER',
        rules: (values) =>
          values.liabilityType === 'OWNER' ? 'selectRequired' : null,
      },
      componentProps: getOwnerContractSelectProps(),
      help: '甲方原因返工必填；乙方自责 / 供应商责任可留空',
    },
    {
      fieldName: 'liabilityType',
      label: '责任归属',
      component: 'Select',
      componentProps: {
        options: getLiabilityOptions(),
        placeholder: '请选择责任归属',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'supplierId',
      label: '责任供应商',
      component: 'ApiSelect',
      componentProps: getSupplierSelectProps(),
      dependencies: {
        triggerFields: ['liabilityType'],
        if: (values) => values.liabilityType === 'SUPPLIER',
        required: (values) => values.liabilityType === 'SUPPLIER',
        rules: (values) =>
          values.liabilityType === 'SUPPLIER' ? 'selectRequired' : null,
      },
    },
    {
      fieldName: 'teamId',
      label: '责任班组',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['projectId', 'liabilityType'],
        componentProps: (values) =>
          getTeamSelectProps(values.projectId as number | undefined),
        if: (values) => values.liabilityType === 'SELF',
      },
      componentProps: getTeamSelectProps(),
    },
    {
      fieldName: 'workerId',
      label: '责任工人',
      component: 'ApiSelect',
      componentProps: getWorkerSelectProps(),
      dependencies: {
        triggerFields: ['liabilityType'],
        if: (values) => values.liabilityType === 'SELF',
      },
    },
    {
      fieldName: 'title',
      label: '返工事项',
      component: 'Input',
      componentProps: {
        placeholder: '请输入返工部位/事项标题',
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
        placeholder: '请选择返工发生日期',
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
      fieldName: 'responsiblePartyName',
      label: '责任方说明',
      component: 'Input',
      componentProps: {
        placeholder: '如：甲方张工现场指令 / 供应商张三',
      },
    },
    {
      fieldName: 'reason',
      label: '原因方案',
      component: 'Textarea',
      componentProps: {
        rows: 2,
        placeholder: '请输入返工原因与处理方案',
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

/** 返工明细编辑行（含表格内部行键） */
export interface ReworkItemRow {
  _rowKey: number;
  id?: number;
  pricingSource: string;
  pricingItemId?: number;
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

/** 返工明细表格字段（编辑态） */
export function useItemColumns(): VxeTableGridOptions<ReworkItemRow>['columns'] {
  return [
    { type: 'seq', title: '#', width: 50, fixed: 'left' },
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
