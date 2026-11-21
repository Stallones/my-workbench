import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { getDictOptions } from '@vben/hooks';

import {
  getTeamSimpleList,
  getWorkerSimpleList,
} from '#/api/erp/construction/labor';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getSimpleUserList } from '#/api/system/user';

import {
  ERP_FINANCE_DICT,
  formatMoney,
  getOptionLabel,
  PAY_WITH_SALARY_OPTIONS,
  REIMBURSE_APPLICANT_TYPE_OPTIONS,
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
];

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
      fieldName: 'applicantType',
      label: '申请人类型',
      component: 'Select',
      componentProps: {
        options: REIMBURSE_APPLICANT_TYPE_OPTIONS,
        allowClear: true,
        placeholder: '请选择申请人类型',
      },
    },
    {
      fieldName: 'applicantId',
      label: '申请人',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['applicantType'],
        componentProps: (values) => getApplicantOptions(values.applicantType),
      },
      componentProps: {
        ...getApplicantOptions(),
        allowClear: true,
        showSearch: true,
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_FINANCE_DICT.REIMBURSE_STATUS, 'number'),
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
    {
      fieldName: 'reimburseDate',
      label: '报销日期',
      component: 'RangePicker',
      componentProps: {
        format: 'YYYY-MM-DD',
        valueFormat: 'YYYY-MM-DD',
        allowClear: true,
        placeholder: ['开始日期', '结束日期'],
      },
    },
  ];
  // 工人车船杂费入口固定费用类型，不展示筛选项
  if (!options?.fixedExpenseCategory) {
    schema.push({
      fieldName: 'expenseCategory',
      label: '费用类型',
      component: 'Select',
      componentProps: {
        options: getExpenseCategoryOptions(),
        allowClear: true,
        placeholder: '请选择费用类型',
      },
    });
  }
  return schema;
}

/** 列表的字段 */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionFinanceApi.Reimburse>['columns'] {
  return [
    {
      field: 'no',
      title: '报销单号',
      minWidth: 160,
    },
    {
      field: 'projectName',
      title: '项目',
      minWidth: 180,
    },
    {
      field: 'applicantType',
      title: '申请人类型',
      minWidth: 110,
      formatter: ({ cellValue }) =>
        getOptionLabel(REIMBURSE_APPLICANT_TYPE_OPTIONS, cellValue),
    },
    {
      field: 'applicantName',
      title: '申请人',
      minWidth: 120,
    },
    {
      field: 'reimburseDate',
      title: '报销日期',
      minWidth: 120,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
    },
    {
      field: 'totalAmount',
      title: '报销金额',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'approvedAmount',
      title: '审批金额',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'paidAmount',
      title: '已付金额',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'payWithSalary',
      title: '随工资',
      minWidth: 90,
      formatter: ({ cellValue }) => (cellValue ? '是' : '否'),
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 100,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_FINANCE_DICT.REIMBURSE_STATUS },
      },
    },
    {
      title: '操作',
      width: 300,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 新增/修改报销单的表单 */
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
      fieldName: 'applicantType',
      label: '申请人类型',
      component: 'Select',
      componentProps: {
        options: REIMBURSE_APPLICANT_TYPE_OPTIONS,
        placeholder: '请选择申请人类型',
      },
      defaultValue: 'WORKER',
      rules: 'selectRequired',
    },
    {
      fieldName: 'applicantId',
      label: '申请人',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['applicantType'],
        show: (values) => values.applicantType !== 'OTHER',
        rules: (values) =>
          values.applicantType === 'OTHER' ? null : 'selectRequired',
        componentProps: (values) => getApplicantOptions(values.applicantType),
      },
      componentProps: {
        ...getApplicantOptions('WORKER'),
        allowClear: true,
        showSearch: true,
      },
    },
    {
      fieldName: 'applicantIdOther',
      label: '申请人编号',
      component: 'InputNumber',
      dependencies: {
        triggerFields: ['applicantType'],
        show: (values) => values.applicantType === 'OTHER',
        rules: (values) =>
          values.applicantType === 'OTHER' ? 'required' : null,
      },
      componentProps: {
        class: '!w-full',
        min: 1,
        precision: 0,
        placeholder: '请输入申请人编号',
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
        placeholder: '请选择项目（随工资发放时必填）',
      },
    },
    {
      fieldName: 'reimburseDate',
      label: '报销日期',
      component: 'DatePicker',
      componentProps: {
        valueFormat: 'YYYY-MM-DD',
        format: 'YYYY-MM-DD',
        placeholder: '请选择报销日期',
      },
      rules: 'required',
    },
    {
      fieldName: 'payWithSalary',
      label: '随工资发放',
      component: 'Switch',
      defaultValue: false,
      componentProps: {
        checkedChildren: '随工资',
        unCheckedChildren: '单独付款',
      },
    },
    {
      fieldName: 'remark',
      label: '备注',
      component: 'Textarea',
      componentProps: {
        placeholder: '请输入备注',
        rows: 2,
      },
    },
    {
      fieldName: 'items',
      label: '报销明细',
      component: 'Input',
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
