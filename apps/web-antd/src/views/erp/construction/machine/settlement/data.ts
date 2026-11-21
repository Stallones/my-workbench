import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionMachineApi } from '#/api/erp/construction/machine';

import { getDictOptions } from '@vben/hooks';

import {
  getContractPage,
  getProjectSimpleList,
} from '#/api/erp/construction/project';
import { getSupplierSimpleList } from '#/api/erp/purchase/supplier';
import { formatMoney } from '#/views/erp/construction/finance/constants';
import { toDateString } from '#/views/erp/construction/finance/owner-constants';

/** 机械月结状态字典类型 */
export const MACHINE_SETTLEMENT_STATUS_DICT = 'erp_machine_settlement_status';

/** 月结状态本地兜底 */
const SETTLEMENT_STATUS_FALLBACK = [
  { label: '草稿', value: 0 },
  { label: '已确认', value: 10 },
  { label: '部分付款', value: 15 },
  { label: '已付清', value: 20 },
  { label: '已作废', value: 40 },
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

/** 月结状态下拉（字典驱动 + 本地兜底） */
export function getSettlementStatusOptions() {
  const dictOptions = getDictOptions(
    MACHINE_SETTLEMENT_STATUS_DICT,
    'number',
  ).map((option) => ({ label: option.label, value: option.value }));
  return mergeOptions(dictOptions, SETTLEMENT_STATUS_FALLBACK);
}

/** 月结状态展示 */
export function getSettlementStatusLabel(value?: null | number) {
  if (value === null || value === undefined) {
    return '';
  }
  return (
    getSettlementStatusOptions().find((option) => option.value === value)
      ?.label ?? `${value}`
  );
}

/** 月结状态标签 */
export function getSettlementStatusTag(status?: number) {
  switch (status) {
    case 10: {
      return { color: 'processing', label: getSettlementStatusLabel(status) };
    }
    case 15: {
      return { color: 'warning', label: getSettlementStatusLabel(status) };
    }
    case 20: {
      return { color: 'success', label: getSettlementStatusLabel(status) };
    }
    case 40: {
      return { color: 'error', label: getSettlementStatusLabel(status) };
    }
    default: {
      return { color: 'default', label: getSettlementStatusLabel(status) };
    }
  }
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

/** 天数展示 */
export function formatDays(value?: null | number | string) {
  const days = Number(value);
  return Number.isFinite(days) ? days.toFixed(2) : '-';
}

/** 查询供应商名下生效的租赁合同（可选合同） */
export async function getLeaseContractsBySupplier(supplierId?: number) {
  if (!supplierId) {
    return [];
  }
  const params = {
    pageNo: 1,
    pageSize: 100,
    contractType: 'LEASE',
    partyType: 'SUPPLIER',
    partyId: supplierId,
    status: 10,
  };
  const page = await getContractPage(params);
  return page.list;
}

/** 租赁合同下拉配置 */
export function getLeaseContractSelectProps(supplierId?: number) {
  return {
    api: async () => await getLeaseContractsBySupplier(supplierId),
    immediate: false,
    alwaysLoad: true,
    labelField: 'name',
    valueField: 'id',
    allowClear: true,
    showSearch: true,
    placeholder: supplierId ? '请选择租赁合同（可选）' : '请先选择供应商',
  };
}

/** 机械月结搜索表单 */
export function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'no',
      label: '结算单号',
      component: 'Input',
      componentProps: {
        placeholder: '请输入结算单号',
        allowClear: true,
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
        options: getSettlementStatusOptions(),
        allowClear: true,
        placeholder: '全部状态',
      },
    },
    {
      fieldName: 'settleDate',
      label: '结算日期',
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

/** 机械月结列表字段 */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionMachineApi.MachineSettlement>['columns'] {
  return [
    { field: 'no', title: '结算单号', minWidth: 155 },
    { field: 'supplierName', title: '供应商', minWidth: 150 },
    {
      field: 'projectName',
      title: '归属项目',
      minWidth: 150,
      slots: { default: 'projectScope' },
    },
    { field: 'periodYm', title: '账期', minWidth: 90 },
    {
      field: 'settleDate',
      title: '结算日期',
      minWidth: 115,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
    },
    {
      field: 'shiftAmount',
      title: '台班金额',
      minWidth: 115,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'adjustAmount',
      title: '调整金额',
      minWidth: 115,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'payableAmount',
      title: '应付',
      minWidth: 115,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'paidAmount',
      title: '已付',
      minWidth: 115,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'unpaidAmount',
      title: '未付',
      minWidth: 115,
      align: 'right',
      slots: { default: 'unpaidAmount' },
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 95,
      slots: { default: 'status' },
    },
    {
      title: '操作',
      width: 350,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 机械月结新建/编辑表单（单头字段） */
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
      fieldName: 'supplierId',
      label: '供应商',
      component: 'ApiSelect',
      componentProps: {
        api: getSupplierSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择供应商',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'periodYm',
      label: '账期',
      component: 'DatePicker',
      componentProps: {
        picker: 'month',
        format: 'YYYY-MM',
        valueFormat: 'YYYY-MM',
        placeholder: '请选择结算账期',
      },
      rules: 'required',
    },
    {
      fieldName: 'settleDate',
      label: '结算日期',
      component: 'DatePicker',
      componentProps: {
        format: 'YYYY-MM-DD',
        valueFormat: 'YYYY-MM-DD',
        placeholder: '请选择结算/入账日期',
      },
      rules: 'required',
    },
    {
      fieldName: 'contractId',
      label: '租赁合同',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['supplierId'],
        componentProps: (values) =>
          getLeaseContractSelectProps(values.supplierId as number | undefined),
      },
      componentProps: {
        ...getLeaseContractSelectProps(),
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

/** 机械月结明细字段（详情/已选台班只读展示） */
export function useSettlementItemColumns(): VxeTableGridOptions<ErpConstructionMachineApi.MachineSettlementItem>['columns'] {
  return [
    {
      field: 'itemTypeName',
      title: '类型',
      minWidth: 90,
      formatter: ({ cellValue }) => cellValue ?? '-',
    },
    { field: 'shiftNo', title: '台班单号', minWidth: 150 },
    { field: 'projectName', title: '项目', minWidth: 150 },
    {
      field: 'machineName',
      title: '机械',
      minWidth: 160,
      formatter: ({ row }) =>
        `${row.machineNo ?? ''} ${row.machineName ?? ''}`.trim() || '-',
    },
    {
      field: 'workDate',
      title: '日期',
      minWidth: 110,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
    },
    {
      field: 'shiftDays',
      title: '天数',
      minWidth: 80,
      align: 'right',
      formatter: ({ cellValue }) => formatDays(cellValue),
    },
    {
      field: 'dailyRate',
      title: '日租',
      minWidth: 105,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'amount',
      title: '金额',
      minWidth: 110,
      align: 'right',
      slots: { default: 'amount' },
    },
    { field: 'description', title: '说明', minWidth: 160 },
    { field: 'remark', title: '备注', minWidth: 140 },
  ];
}
