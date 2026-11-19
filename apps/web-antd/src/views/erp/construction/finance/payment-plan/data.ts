import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { getDictOptions } from '@vben/hooks';

import { z } from '#/adapter/form';
import { getOwnerContractsByProjectId } from '#/api/erp/construction/owner-finance';
import { getProjectSimpleList } from '#/api/erp/construction/project';

import {
  ERP_OWNER_DICT,
  formatMoney,
  formatPercent,
  toDateString,
} from '../owner-constants';

/** 项目合同联动下拉（仅业主/补充且生效） */
function getContractSelectProps(projectId?: number) {
  return {
    api: async () => await getOwnerContractsByProjectId(projectId),
    immediate: false,
    alwaysLoad: true,
    labelField: 'no',
    valueField: 'id',
    allowClear: true,
    showSearch: true,
    placeholder: '请选择甲方合同',
  };
}

/** 列表的搜索表单 */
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
        placeholder: '请选择项目',
      },
    },
    {
      fieldName: 'contractId',
      label: '合同',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['projectId'],
        componentProps: (values) => getContractSelectProps(values.projectId),
      },
      componentProps: getContractSelectProps(),
    },
    {
      fieldName: 'planStage',
      label: '阶段',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_OWNER_DICT.PAYMENT_PLAN_STAGE, 'string'),
        allowClear: true,
        placeholder: '请选择计划阶段',
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_OWNER_DICT.PAYMENT_PLAN_STATUS, 'number'),
        allowClear: true,
        placeholder: '请选择状态',
      },
    },
    {
      fieldName: 'dueDate',
      label: '到期日',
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

/** 列表的字段 */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionOwnerFinanceApi.PaymentPlan>['columns'] {
  return [
    { field: 'no', title: '计划号', minWidth: 150 },
    { field: 'projectName', title: '项目', minWidth: 170 },
    { field: 'contractName', title: '合同', minWidth: 160 },
    {
      field: 'planStage',
      title: '阶段',
      minWidth: 110,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_OWNER_DICT.PAYMENT_PLAN_STAGE },
      },
    },
    { field: 'planName', title: '名称', minWidth: 160 },
    {
      field: 'dueDate',
      title: '到期日',
      minWidth: 110,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '',
    },
    {
      field: 'amount',
      title: '金额',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'percent',
      title: '比例',
      minWidth: 100,
      align: 'right',
      formatter: ({ cellValue }) =>
        cellValue === null || cellValue === undefined
          ? '-'
          : formatPercent(cellValue),
    },
    { field: 'paymentCondition', title: '付款条件', minWidth: 180 },
    {
      field: 'status',
      title: '状态',
      minWidth: 110,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_OWNER_DICT.PAYMENT_PLAN_STATUS },
      },
    },
    {
      field: 'receivableNo',
      title: '关联应收',
      minWidth: 150,
      formatter: ({ cellValue, row }) => cellValue ?? row.receivableId ?? '-',
    },
    {
      title: '操作',
      width: 300,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 新增/修改付款计划的表单 */
export function usePlanFormSchema(): VbenFormSchema[] {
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
      fieldName: 'contractId',
      label: '合同',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['projectId'],
        componentProps: (values) => getContractSelectProps(values.projectId),
      },
      componentProps: {
        ...getContractSelectProps(),
        placeholder: '请先选择项目',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'planStage',
      label: '阶段',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_OWNER_DICT.PAYMENT_PLAN_STAGE, 'string'),
        placeholder: '请选择计划阶段',
      },
      defaultValue: 'PROGRESS',
      rules: 'selectRequired',
    },
    {
      fieldName: 'planName',
      label: '计划名称',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: '请输入计划名称',
      },
    },
    {
      fieldName: 'dueDate',
      label: '到期日',
      component: 'DatePicker',
      componentProps: {
        format: 'YYYY-MM-DD',
        valueFormat: 'YYYY-MM-DD',
        placeholder: '请选择到期日',
      },
      rules: 'required',
    },
    {
      fieldName: 'amount',
      label: '计划金额',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 0.01,
        placeholder: '请输入计划金额，单位：元',
      },
      defaultValue: 0,
      rules: z
        .number({ message: '计划金额不能为空' })
        .gt(0, '计划金额必须大于 0'),
    },
    {
      fieldName: 'percent',
      label: '比例',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        max: 100,
        precision: 2,
        step: 0.01,
        addonAfter: '%',
        placeholder: '可选，0-100',
      },
    },
    {
      fieldName: 'paymentCondition',
      label: '付款条件',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: '请输入付款条件',
      },
    },
    {
      fieldName: 'sort',
      label: '排序',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 0,
        placeholder: '请输入排序',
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
