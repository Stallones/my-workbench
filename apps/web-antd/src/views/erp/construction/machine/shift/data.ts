import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionMachineApi } from '#/api/erp/construction/machine';

import { getDictOptions } from '@vben/hooks';

import { getMachineSimpleList } from '#/api/erp/construction/machine';
import {
  getContractListByProjectId,
  getProjectSimpleList,
} from '#/api/erp/construction/project';
import { getSupplierSimpleList } from '#/api/erp/purchase/supplier';
import { formatMoney } from '#/views/erp/construction/finance/constants';
import { toDateString } from '#/views/erp/construction/finance/owner-constants';

/** 机械台班状态字典类型 */
export const MACHINE_SHIFT_STATUS_DICT = 'erp_machine_shift_status';

/** 台班状态本地兜底 */
const SHIFT_STATUS_FALLBACK = [
  { label: '草稿', value: 0 },
  { label: '已确认', value: 10 },
  { label: '已作废', value: 40 },
];

/** 结算状态筛选 */
export const SHIFT_SETTLED_OPTIONS = [
  { label: '未结算', value: false },
  { label: '已结算', value: true },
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

/** 台班状态下拉（字典驱动 + 本地兜底） */
export function getShiftStatusOptions() {
  const dictOptions = getDictOptions(MACHINE_SHIFT_STATUS_DICT, 'number').map(
    (option) => ({ label: option.label, value: option.value }),
  );
  return mergeOptions(dictOptions, SHIFT_STATUS_FALLBACK);
}

/** 台班状态展示 */
export function getShiftStatusLabel(value?: null | number) {
  if (value === null || value === undefined) {
    return '';
  }
  return (
    getShiftStatusOptions().find((option) => option.value === value)?.label ??
    `${value}`
  );
}

/** 台班状态标签 */
export function getShiftStatusTag(status?: number) {
  switch (status) {
    case 10: {
      return { color: 'processing', label: getShiftStatusLabel(status) };
    }
    case 40: {
      return { color: 'error', label: getShiftStatusLabel(status) };
    }
    default: {
      return { color: 'default', label: getShiftStatusLabel(status) };
    }
  }
}

/** 错误信息兼容提取（后端业务异常或普通 Error） */
export function getErrorMessage(error: unknown, fallback = '操作失败') {
  if (error !== null && typeof error === 'object') {
    const record = error as Record<string, unknown>;
    const directMessage = extractMessage(record.data);
    if (directMessage) {
      return directMessage;
    }
    const response = record.response;
    if (response !== null && typeof response === 'object') {
      const responseMessage = extractMessage(
        (response as Record<string, unknown>).data,
      );
      if (responseMessage) {
        return responseMessage;
      }
    }
    const ownMessage = extractMessage(error);
    if (ownMessage) {
      return ownMessage;
    }
  }
  return fallback;
}

function extractMessage(value: unknown) {
  if (value === null || typeof value !== 'object') {
    return undefined;
  }
  const record = value as Record<string, unknown>;
  for (const key of ['msg', 'message', 'error']) {
    const candidate = record[key];
    if (typeof candidate === 'string' && candidate.trim()) {
      return candidate;
    }
  }
  return undefined;
}

/** 天数展示 */
export function formatDays(value?: null | number | string) {
  const days = Number(value);
  return Number.isFinite(days) ? days.toFixed(2) : '-';
}

/** 台班未付金额：amount - paidAmount，负数兜底 0 */
export function getShiftUnpaidAmount(
  row: ErpConstructionMachineApi.MachineShift,
) {
  return Math.max((row.amount ?? 0) - (row.paidAmount ?? 0), 0);
}

/** 查询启用外租机械（台班仅可选外租机械） */
export async function getLeasedMachineOptions() {
  return await getMachineSimpleList({ ownershipType: 'LEASED', status: 0 });
}

/** 启用外租机械下拉配置 */
export function getLeasedMachineSelectProps() {
  return {
    api: getLeasedMachineOptions,
    labelField: 'name',
    valueField: 'id',
    allowClear: true,
    showSearch: true,
    placeholder: '请选择外租机械',
  };
}

/** 按项目查询租赁合同（仅 LEASE 类型） */
export async function getLeaseContractsByProjectId(projectId?: number) {
  if (!projectId) {
    return [];
  }
  const contracts = await getContractListByProjectId(projectId);
  return contracts.filter((contract) => contract.contractType === 'LEASE');
}

/** 租赁合同下拉配置 */
export function getLeaseContractSelectProps(projectId?: number) {
  return {
    api: async () => await getLeaseContractsByProjectId(projectId),
    immediate: false,
    alwaysLoad: true,
    labelField: 'name',
    valueField: 'id',
    allowClear: true,
    showSearch: true,
    placeholder: projectId ? '请选择租赁合同（可选）' : '请先选择项目',
  };
}

/** 机械台班搜索表单 */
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
    {
      fieldName: 'machineId',
      label: '机械',
      component: 'ApiSelect',
      componentProps: {
        ...getLeasedMachineSelectProps(),
        allowClear: true,
        placeholder: '全部外租机械',
      },
    },
    {
      fieldName: 'periodYm',
      label: '账期',
      component: 'DatePicker',
      componentProps: {
        picker: 'month',
        format: 'YYYY-MM',
        valueFormat: 'YYYY-MM',
        allowClear: true,
        placeholder: '全部账期',
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getShiftStatusOptions(),
        allowClear: true,
        placeholder: '全部状态',
      },
    },
    {
      fieldName: 'settled',
      label: '结算状态',
      component: 'Select',
      componentProps: {
        options: SHIFT_SETTLED_OPTIONS,
        allowClear: true,
        placeholder: '全部结算状态',
      },
    },
    {
      fieldName: 'workDate',
      label: '作业日期',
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

/** 机械台班列表字段 */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionMachineApi.MachineShift>['columns'] {
  return [
    { type: 'checkbox', width: 44, fixed: 'left' },
    { field: 'no', title: '台班单号', minWidth: 155 },
    { field: 'projectName', title: '项目', minWidth: 150 },
    {
      field: 'machineName',
      title: '机械',
      minWidth: 160,
      slots: { default: 'machine' },
    },
    { field: 'supplierName', title: '供应商', minWidth: 140 },
    {
      field: 'workDate',
      title: '作业日期',
      minWidth: 115,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
    },
    {
      field: 'shiftDays',
      title: '天数',
      minWidth: 90,
      align: 'right',
      formatter: ({ cellValue }) => formatDays(cellValue),
    },
    {
      field: 'dailyRate',
      title: '日租',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'amount',
      title: '金额',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    { field: 'workContent', title: '作业内容', minWidth: 160 },
    {
      field: 'status',
      title: '状态',
      minWidth: 95,
      slots: { default: 'status' },
    },
    {
      field: 'paidAmount',
      title: '已付 / 未付',
      minWidth: 200,
      slots: { default: 'paid' },
    },
    {
      title: '操作',
      width: 240,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 新增/修改机械台班表单 */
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
      componentProps: {
        api: getProjectSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择项目',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'machineId',
      label: '机械',
      component: 'ApiSelect',
      componentProps: {
        ...getLeasedMachineSelectProps(),
        placeholder: '请选择启用外租机械',
      },
      help: '仅启用状态的外租机械可录台班；确认后直接计入项目成本并进入应付台账（无需月结）',
      rules: 'selectRequired',
    },
    {
      fieldName: 'contractId',
      label: '租赁合同',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['projectId'],
        componentProps: (values) =>
          getLeaseContractSelectProps(values.projectId as number | undefined),
      },
      componentProps: {
        ...getLeaseContractSelectProps(),
      },
    },
    {
      fieldName: 'workDate',
      label: '作业日期',
      component: 'DatePicker',
      componentProps: {
        format: 'YYYY-MM-DD',
        valueFormat: 'YYYY-MM-DD',
        placeholder: '请选择作业日期',
      },
      rules: 'required',
    },
    {
      fieldName: 'shiftDays',
      label: '台班天数',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0.5,
        precision: 2,
        step: 0.5,
        placeholder: '支持 0.5 步进',
      },
      defaultValue: 1,
      rules: 'required',
    },
    {
      fieldName: 'dailyRate',
      label: '日租单价',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 10,
        placeholder: '元/天',
      },
      help: '从机械档案带出默认日租，可手改；修改仅影响本台班，不回写档案',
      defaultValue: 0,
      rules: 'required',
    },
    {
      fieldName: 'overtimeConfirmed',
      label: '加班确认',
      component: 'Switch',
      componentProps: {
        checkedChildren: '已确认',
        unCheckedChildren: '未确认',
      },
      help: '同机同日累计超过 1 天时必须开启并填写原因，后端会硬校验并留痕',
      defaultValue: false,
    },
    {
      fieldName: 'overtimeReason',
      label: '加班/换班原因',
      component: 'Input',
      dependencies: {
        triggerFields: ['overtimeConfirmed'],
        show: (values) => Boolean(values.overtimeConfirmed),
        rules: (values) => (values.overtimeConfirmed ? 'required' : null),
      },
      componentProps: {
        placeholder: '请输入夜间加班/换班等原因',
      },
    },
    {
      fieldName: 'operatorName',
      label: '机手/联系人',
      component: 'Input',
      componentProps: {
        placeholder: '请输入机手或联系人',
      },
    },
    {
      fieldName: 'workContent',
      label: '作业内容',
      component: 'Input',
      componentProps: {
        placeholder: '如：3 号厂房吊装',
      },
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
