import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { getDictOptions } from '@vben/hooks';

import {
  getTeamSimpleList,
  getWorkerSimpleList,
} from '#/api/erp/construction/labor';
import { getReimbursePurchaseInOptions } from '#/api/erp/construction/finance';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getSimpleUserList } from '#/api/system/user';

import {
  ERP_FINANCE_DICT,
  formatMoney,
  PAY_WITH_SALARY_OPTIONS,
  REIMBURSE_APPLICANT_TYPE_OPTIONS,
  REIMBURSE_STATUS,
} from '../constants';
import { toDateString } from '../owner-constants';

/** 报销费用分类兜底（V33 字典 erp_expense_category 新增机械油料/维修） */
export const EXPENSE_CATEGORY_FALLBACK_OPTIONS = [
  { label: '工人往返/调遣车船费', value: 'WORKER_TRAVEL' },
  { label: '差旅', value: 'TRAVEL' },
  { label: '餐费', value: 'MEAL' },
  { label: '住宿', value: 'HOTEL' },
  { label: '材料杂费', value: 'MATERIAL_MISC' },
  { label: '机械油料', value: 'MACHINE_FUEL' },
  { label: '机械维修', value: 'MACHINE_REPAIR' },
  { label: '其他', value: 'MISC' },
  { label: '加油/车辆', value: 'FUEL' },
  { label: '采购垫付', value: 'PURCHASE_ADVANCE' },
  { label: '机械维修/耗材', value: 'REPAIR' },
  { label: '办公/通讯', value: 'OFFICE' },
  { label: '其他杂费', value: 'OTHER' },
];

/** 原私下支付方式（V52） */
export const REIMBURSE_PAY_CHANNEL_OPTIONS = [
  { label: '微信', value: 'WECHAT' },
  { label: '支付宝', value: 'ALIPAY' },
  { label: '个人卡', value: 'PERSONAL_CARD' },
  { label: '现金', value: 'CASH' },
];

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

/** 原私下支付方式展示 */
export function getPayChannelLabel(value?: null | string) {
  return (
    REIMBURSE_PAY_CHANNEL_OPTIONS.find((option) => option.value === value)
      ?.label ??
    value ??
    '-'
  );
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

/** 费用分类下拉：字典驱动，缺少 V33 新分类时本地兜底补齐 */
export function getExpenseCategoryOptions() {
  const dictOptions = getDictOptions(
    ERP_FINANCE_DICT.EXPENSE_CATEGORY,
    'string',
  ).map((option) => ({
    label: option.label,
    value: option.value,
  }));
  const exists = new Set(dictOptions.map((option) => option.value));
  return [
    ...dictOptions,
    ...EXPENSE_CATEGORY_FALLBACK_OPTIONS.filter(
      (option) => !exists.has(option.value),
    ),
  ];
}

/** 费用分类展示 */
export function getExpenseCategoryLabel(value?: null | string) {
  if (!value) {
    return '';
  }
  return (
    getDictOptions(ERP_FINANCE_DICT.EXPENSE_CATEGORY, 'string').find(
      (option) => option.value === value,
    )?.label ??
    EXPENSE_CATEGORY_FALLBACK_OPTIONS.find((option) => option.value === value)
      ?.label ??
    value
  );
}

/** 按申请人类型返回下拉数据源 */
export function getApplicantOptions(applicantType?: string) {
  switch (applicantType) {
    case 'TEAM': {
      return {
        api: getTeamSimpleList,
        labelField: 'name',
        valueField: 'id',
        placeholder: '请选择班组',
      };
    }
    case 'EMPLOYEE': {
      return {
        api: getSimpleUserList,
        labelField: 'nickname',
        valueField: 'id',
        placeholder: '请选择员工',
      };
    }
    case 'WORKER': {
      return {
        api: getWorkerSimpleList,
        labelField: 'name',
        valueField: 'id',
        placeholder: '请选择工人',
      };
    }
    default: {
      return {
        api: async () => [],
        labelField: 'name',
        valueField: 'id',
        placeholder: '请先选择申请人类型',
      };
    }
  }
}

/** 列表的搜索表单 */
export function useGridFormSchema(options?: {
  fixedExpenseCategory?: string;
}): VbenFormSchema[] {
  const schema: VbenFormSchema[] = [
    {
      fieldName: 'no',
      label: '报销单号',
      component: 'Input',
      componentProps: {
        placeholder: '请输入报销单号',
        allowClear: true,
      },
    },
    {
      fieldName: 'claimantName',
      label: '报销人',
      component: 'Input',
      componentProps: {
        placeholder: '报销人姓名',
        allowClear: true,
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
      fieldName: 'payWithSalary',
      label: '随工资发放',
      component: 'Select',
      componentProps: {
        options: PAY_WITH_SALARY_OPTIONS,
        allowClear: true,
        placeholder: '请选择',
      },
    },
  ];
  if (!options?.fixedExpenseCategory) {
    schema.push({
      fieldName: 'expenseCategory',
      label: '费用类别',
      component: 'Select',
      componentProps: {
        options: getExpenseCategoryOptions(),
        allowClear: true,
        placeholder: '请选择费用类别',
      },
    });
  }
  return schema;
}

/** 列表的字段 */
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
      width: 130,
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
      field: 'originalPayChannel',
      title: '原支付',
      width: 100,
      formatter: ({ cellValue }) => getPayChannelLabel(cellValue),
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

/** 新增/修改报销单的表单（V52 流水账式快捷录入） */
export function useReimburseFormSchema(): VbenFormSchema[] {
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
      fieldName: 'claimantType',
      label: '报销人类型',
      component: 'Select',
      componentProps: {
        options: REIMBURSE_APPLICANT_TYPE_OPTIONS,
        placeholder: '请选择报销人类型',
      },
      defaultValue: 'WORKER',
      rules: 'selectRequired',
    },
    {
      fieldName: 'claimantId',
      label: '报销人',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['claimantType'],
        show: (values) => values.claimantType !== 'OTHER',
        rules: (values) =>
          values.claimantType === 'OTHER' ? null : 'selectRequired',
        componentProps: (values) => getApplicantOptions(values.claimantType),
      },
      componentProps: {
        ...getApplicantOptions('WORKER'),
        allowClear: true,
        showSearch: true,
      },
    },
    {
      fieldName: 'claimantName',
      label: '报销人姓名',
      component: 'Input',
      dependencies: {
        triggerFields: ['claimantType'],
        show: (values) => values.claimantType === 'OTHER',
        rules: (values) =>
          values.claimantType === 'OTHER' ? 'required' : null,
      },
      componentProps: {
        placeholder: '自由输入报销人姓名',
        allowClear: true,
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
      fieldName: 'summary',
      label: '摘要/事由',
      component: 'Input',
      componentProps: {
        placeholder: '如：工程车加油 / 买水泥 / 班组车费',
        maxlength: 255,
        allowClear: true,
      },
      rules: 'required',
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
      fieldName: 'originalPayChannel',
      label: '原支付方式',
      component: 'Select',
      componentProps: {
        options: REIMBURSE_PAY_CHANNEL_OPTIONS,
        placeholder: '申请前你用什么垫付的',
      },
      defaultValue: 'WECHAT',
      rules: 'selectRequired',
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
        triggerFields: ['claimantType'],
        show: (values) => values.claimantType === 'WORKER',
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
