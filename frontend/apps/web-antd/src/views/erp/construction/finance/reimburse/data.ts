import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { createNumericColumnOptions } from '#/adapter/vxe-table';
import { getMachineSimpleList } from '#/api/erp/construction/machine';
import { getProjectSimpleList } from '#/api/erp/construction/project';

import {
  formatMoney,
  REIMBURSE_APPLICANT_TYPE_OPTIONS,
  REIMBURSE_STATUS,
} from '../constants';
import { toDateString } from '../owner-constants';

/** 报销预设 7 大费用分类 */
export const PRESET_EXPENSE_CATEGORY_OPTIONS = [
  { label: '吃饭', value: 'MEAL' },
  { label: '住宿', value: 'HOTEL' },
  { label: '采购', value: 'PURCHASE_ADVANCE' },
  { label: '机械', value: 'REPAIR' },
  { label: '加油/车辆', value: 'FUEL' },
  { label: '路费', value: 'TRAVEL' },
  { label: '其他', value: 'OTHER' },
];

const MACHINE_EXPENSE_CATEGORIES = new Set([
  'FUEL',
  'MACHINE_FUEL',
  'MACHINE_REPAIR',
  'REPAIR',
]);

export function isMachineExpenseCategory(value?: null | string) {
  return Boolean(value && MACHINE_EXPENSE_CATEGORIES.has(value));
}

/** 历史费用分类标签兜底（兼容已有历史单据展示） */
const LEGACY_EXPENSE_CATEGORY_LABELS: Record<string, string> = {
  WORKER_TRAVEL: '工人往返/调遣车船费',
  MATERIAL_MISC: '材料杂费',
  MACHINE_FUEL: '加油',
  MACHINE_REPAIR: '机械',
  MISC: '其他',
  OFFICE: '办公/通讯',
};

/** 报销状态展示：0 待审批 / 10 已审批待付 / 20 已付款 */
export function getReimburseStatusLabel(status?: null | number) {
  switch (status) {
    case REIMBURSE_STATUS.APPROVED: {
      return '已审批待付';
    }
    case REIMBURSE_STATUS.DRAFT: {
      return '待审批';
    }
    case REIMBURSE_STATUS.PAID: {
      return '已付款';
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
    return 'processing';
  }
  if (status === REIMBURSE_STATUS.PAID) {
    return 'success';
  }
  return 'default';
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

/** 列表的搜索表单：仅保留消费日期，状态滑块置于主表标题后 */
export function useGridFormSchema(_options?: {
  fixedExpenseCategory?: string;
}): VbenFormSchema[] {
  return [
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
      title: '金额（元）',
      width: 110,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'proofImages',
      title: '支付截图',
      width: 155,
      slots: { default: 'proofImages' },
    },
    {
      field: 'payWithSalary',
      title: '随工资',
      width: 90,
      formatter: ({ cellValue }) => (cellValue ? '是' : '否'),
    },
    {
      field: 'status',
      title: '状态',
      width: 110,
      slots: { default: 'status' },
    },
    {
      title: '操作',
      width: 190,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 新增/修改报销单的表单（档案报销人按 ID 绑定，第三方人员手写姓名） */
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
      defaultValue: 'WORKER',
      componentProps: {
        options: REIMBURSE_APPLICANT_TYPE_OPTIONS,
        placeholder: '请选择报销人类型',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'claimantId',
      label: '报销人',
      component: 'Select',
      dependencies: {
        triggerFields: ['claimantType'],
        show: (values) => values.claimantType !== 'OTHER',
        rules: (values) =>
          values.claimantType !== 'OTHER' ? 'selectRequired' : null,
      },
      componentProps: {
        allowClear: true,
        options: [],
        optionFilterProp: 'label',
        placeholder: '请选择档案报销人',
        showSearch: true,
      },
    },
    {
      fieldName: 'claimantName',
      label: '第三方人员姓名',
      component: 'Input',
      dependencies: {
        triggerFields: ['claimantType'],
        show: (values) => values.claimantType === 'OTHER',
        rules: (values) =>
          values.claimantType === 'OTHER' ? 'required' : null,
      },
      componentProps: {
        allowClear: true,
        maxlength: 64,
        placeholder: '请输入第三方人员姓名',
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
      fieldName: 'machineId',
      label: '关联机械',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['expenseCategory'],
        show: (values) => isMachineExpenseCategory(values.expenseCategory),
      },
      componentProps: {
        api: getMachineSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '可选：选择关联机械',
      },
      help: '可选：油料/维修费用关联具体机械，便于按机械归集成本',
    },
    {
      fieldName: 'allowIncludedOverride',
      label: '覆盖含油/含修冲突',
      component: 'Switch',
      dependencies: {
        triggerFields: ['expenseCategory', 'machineId'],
        show: (values) =>
          Boolean(values.machineId) &&
          isMachineExpenseCategory(values.expenseCategory),
      },
      defaultValue: false,
      componentProps: {
        checkedChildren: '确认覆盖',
        unCheckedChildren: '默认拦截',
      },
      help: '所选机械租金已含油/含修时默认拦截；确需报销请开启并在备注中填写原因',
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
        placeholder: '如：工程车加油 / 零星五金采购 / 班组车费',
        maxlength: 255,
        allowClear: true,
      },
      formItemClass: 'col-span-2',
      rules: 'required',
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
        unCheckedChildren: '统一进应付',
      },
    },
    {
      fieldName: 'remark',
      label: '备注',
      component: 'Textarea',
      dependencies: {
        triggerFields: ['allowIncludedOverride', 'expenseCategory', 'machineId'],
        rules: (values) =>
          values.allowIncludedOverride &&
          values.machineId &&
          isMachineExpenseCategory(values.expenseCategory)
            ? 'required'
            : null,
      },
      componentProps: {
        placeholder: '备注（可选）；覆盖含油/含修冲突时必填原因',
        rows: 2,
      },
      formItemClass: 'col-span-2',
    },
  ];
}
