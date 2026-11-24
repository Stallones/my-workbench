import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { getReimbursePurchaseInOptions } from '#/api/erp/construction/finance';
import { getProjectSimpleList } from '#/api/erp/construction/project';

import { formatMoney, REIMBURSE_STATUS } from '../constants';
import { toDateString } from '../owner-constants';

/** 报销预设 7 大费用分类 */
export const PRESET_EXPENSE_CATEGORY_OPTIONS = [
  { label: '吃饭', value: 'MEAL' },
  { label: '住宿', value: 'HOTEL' },
  { label: '采购', value: 'PURCHASE_ADVANCE' },
  { label: '机械', value: 'REPAIR' },
  { label: '加油', value: 'FUEL' },
  { label: '路费', value: 'TRAVEL' },
  { label: '其他', value: 'OTHER' },
];

/** 历史费用分类标签兜底（兼容已有历史单据展示） */
const LEGACY_EXPENSE_CATEGORY_LABELS: Record<string, string> = {
  WORKER_TRAVEL: '工人往返/调遣车船费',
  MATERIAL_MISC: '材料杂费',
  MACHINE_FUEL: '加油',
  MACHINE_REPAIR: '机械',
  MISC: '其他',
  OFFICE: '办公/通讯',
};

/** 核销方式标签 */
export const REIMBURSE_SETTLEMENT_MODE_OPTIONS = [
  { label: '账户打款', value: 'ACCOUNT' },
  { label: '冲借支+补付', value: 'LOAN_OFFSET' },
  { label: '混合核销', value: 'MIXED' },
];

/** 关联采购入库下拉展示 */
export function mapReimbursePurchaseInOptions(
  list: ErpConstructionFinanceApi.ReimbursePurchaseIn[],
) {
  return list.map((item) => ({
    ...item,
    label: `${item.purchaseInNo ?? item.purchaseInId}（可核销 ${formatMoney(
      item.remainingAmount,
    )}）`,
    value: item.purchaseInId,
  }));
}

/** 报销状态展示（10 为内部已审批待付款，业务口径仍显示待报销） */
export function getReimburseStatusLabel(status?: null | number) {
  switch (status) {
    case REIMBURSE_STATUS.DRAFT: {
      return '待报销';
    }
    case REIMBURSE_STATUS.APPROVED: {
      return '待报销';
    }
    case REIMBURSE_STATUS.PAID: {
      return '已报销';
    }
    case REIMBURSE_STATUS.VOIDED: {
      return '已作废';
    }
    default: {
      return '-';
    }
  }
}

/** 报销状态标签颜色 */
export function getReimburseStatusColor(status?: null | number) {
  if (status === REIMBURSE_STATUS.DRAFT) {
    return 'orange';
  }
  if (status === REIMBURSE_STATUS.APPROVED) {
    return 'orange';
  }
  if (status === REIMBURSE_STATUS.PAID) {
    return 'green';
  }
  return 'red';
}

/** 核销方式展示 */
export function getSettlementModeLabel(value?: null | string) {
  return (
    REIMBURSE_SETTLEMENT_MODE_OPTIONS.find((option) => option.value === value)
      ?.label ??
    value ??
    '-'
  );
}

/** 费用分类下拉：固定预设 7 类 */
export function getExpenseCategoryOptions() {
  return [...PRESET_EXPENSE_CATEGORY_OPTIONS];
}

/** 费用分类展示（优先预设 7 类，兼容历史旧编码） */
export function getExpenseCategoryLabel(value?: null | string) {
  if (!value) {
    return '';
  }
  return (
    PRESET_EXPENSE_CATEGORY_OPTIONS.find((option) => option.value === value)
      ?.label ??
    LEGACY_EXPENSE_CATEGORY_LABELS[value] ??
    value
  );
}

/** 列表的搜索表单：仅保留状态与消费日期 */
export function useGridFormSchema(_options?: {
  fixedExpenseCategory?: string;
}): VbenFormSchema[] {
  return [
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: [
          { label: '待报销', value: REIMBURSE_STATUS.DRAFT },
          { label: '已报销', value: REIMBURSE_STATUS.PAID },
          { label: '已作废', value: REIMBURSE_STATUS.VOIDED },
        ],
        allowClear: true,
        placeholder: '请选择状态',
      },
    },
    {
      fieldName: 'expenseDate',
      label: '消费日期',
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

/** 列表的字段（已移除原支付方式） */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionFinanceApi.Reimburse>['columns'] {
  return [
    {
      type: 'checkbox',
      width: 50,
      fixed: 'left',
    },
    {
      field: 'no',
      title: '报销单号',
      width: 160,
      fixed: 'left',
      slots: { default: 'no' },
    },
    {
      field: 'expenseDate',
      title: '消费日期',
      width: 110,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
    },
    {
      field: 'claimantName',
      title: '报销人',
      width: 110,
    },
    {
      field: 'projectName',
      title: '项目',
      minWidth: 160,
    },
    {
      field: 'expenseCategory',
      title: '费用类别',
      width: 110,
      formatter: ({ cellValue }) => getExpenseCategoryLabel(cellValue),
    },
    {
      field: 'summary',
      title: '摘要/事由',
      minWidth: 180,
      showOverflow: 'tooltip',
    },
    {
      field: 'amount',
      title: '金额',
      width: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'payWithSalary',
      title: '随工资',
      width: 90,
      formatter: ({ cellValue }) => (cellValue ? '是' : '否'),
    },
    {
      field: 'settlementMode',
      title: '核销方式',
      width: 120,
      formatter: ({ cellValue }) => getSettlementModeLabel(cellValue),
    },
    {
      field: 'status',
      title: '状态',
      width: 100,
      slots: { default: 'status' },
    },
    {
      title: '操作',
      width: 280,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 新增/修改报销单的表单（去掉报销人类型与支付方式，单字段报销人支持选人或手输） */
export function useReimburseFormSchema(options?: {
  isWorkerClaimant?: (name?: string) => boolean;
}): VbenFormSchema[] {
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
      fieldName: 'expenseDate',
      label: '消费日期',
      component: 'DatePicker',
      componentProps: {
        valueFormat: 'YYYY-MM-DD',
        format: 'YYYY-MM-DD',
        placeholder: '实际消费日期',
      },
      rules: 'required',
    },
    {
      fieldName: 'claimantName',
      label: '报销人',
      component: 'AutoComplete',
      componentProps: {
        allowClear: true,
        options: [],
        placeholder: '选择或输入报销人姓名',
        filterOption: (input: string, option: { value?: string }) =>
          (option?.value ?? '')
            .toLowerCase()
            .includes(input.trim().toLowerCase()),
      },
      rules: 'required',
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
        placeholder: '可选；公司公共费用不选项目',
      },
    },
    {
      fieldName: 'expenseCategory',
      label: '费用类别',
      component: 'Select',
      componentProps: {
        options: getExpenseCategoryOptions(),
        placeholder: '请选择费用类别',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'amount',
      label: '金额',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0.01,
        precision: 2,
        placeholder: '实际垫付金额',
      },
      rules: 'required',
    },
    {
      fieldName: 'summary',
      label: '摘要/事由',
      component: 'Input',
      componentProps: {
        placeholder: '如：工程车加油 / 买水泥 / 班组车费',
        maxlength: 255,
        allowClear: true,
      },
      formItemClass: 'col-span-2',
      rules: 'required',
    },
    {
      fieldName: 'purchaseInIds',
      label: '关联采购入库',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['expenseCategory'],
        show: (values) => values.expenseCategory === 'PURCHASE_ADVANCE',
      },
      componentProps: {
        api: async () => {
          const list = await getReimbursePurchaseInOptions();
          return mapReimbursePurchaseInOptions(list);
        },
        labelField: 'label',
        valueField: 'value',
        mode: 'multiple',
        allowClear: true,
        showSearch: true,
        placeholder: '选择私户垫付的采购入库单（核销后不再重复记成本）',
      },
      formItemClass: 'col-span-2',
    },
    {
      fieldName: 'payWithSalary',
      label: '随工资发放',
      component: 'Switch',
      dependencies: {
        triggerFields: ['claimantName'],
        show: (values) =>
          Boolean(options?.isWorkerClaimant?.(values.claimantName)),
      },
      defaultValue: false,
      componentProps: {
        checkedChildren: '随工资',
        unCheckedChildren: '单独核销',
      },
    },
    {
      fieldName: 'remark',
      label: '备注',
      component: 'Textarea',
      componentProps: {
        placeholder: '备注（可选）',
        rows: 2,
      },
      formItemClass: 'col-span-2',
    },
  ];
}

/** 报销明细表格的字段 */
export function useReimburseItemColumns(): VxeTableGridOptions<ErpConstructionFinanceApi.ReimburseItem>['columns'] {
  return [
    {
      type: 'seq',
      title: '序号',
      width: 60,
      fixed: 'left',
    },
    {
      field: 'expenseCategory',
      title: '费用类型',
      minWidth: 170,
      slots: { default: 'expenseCategory' },
    },
    {
      field: 'machineId',
      title: '关联机械',
      minWidth: 180,
      slots: { default: 'machineId' },
    },
    {
      field: 'overrideReason',
      title: '覆盖原因',
      minWidth: 200,
      slots: { default: 'overrideReason' },
    },
    {
      field: 'amount',
      title: '金额',
      minWidth: 120,
      slots: { default: 'amount' },
    },
    {
      field: 'workerId',
      title: '工人',
      minWidth: 140,
      slots: { default: 'workerId' },
    },
    {
      field: 'teamId',
      title: '班组',
      minWidth: 140,
      slots: { default: 'teamId' },
    },
    {
      field: 'projectId',
      title: '项目',
      minWidth: 170,
      slots: { default: 'projectId' },
    },
    {
      field: 'costCodeId',
      title: '成本科目',
      minWidth: 150,
      slots: { default: 'costCodeId' },
    },
    {
      field: 'description',
      title: '说明',
      minWidth: 180,
      slots: { default: 'description' },
    },
    {
      title: '操作',
      width: 80,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}
