import type { Ref } from 'vue';

import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { getDictOptions } from '@vben/hooks';

import { z } from '#/adapter/form';
import { getOwnerContractsByProjectId } from '#/api/erp/construction/owner-finance';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getCustomerSimpleList } from '#/api/erp/customer';

import {
  ERP_OWNER_DICT,
  formatMoney,
  getManualReceivableSourceOptions,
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
      fieldName: 'no',
      label: '应收号',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: '请输入应收号',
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
      fieldName: 'customerId',
      label: '客户',
      component: 'ApiSelect',
      componentProps: {
        api: getCustomerSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择客户',
      },
    },
    {
      fieldName: 'sourceType',
      label: '来源',
      component: 'Select',
      componentProps: {
        options: getDictOptions(
          ERP_OWNER_DICT.RECEIVABLE_SOURCE_TYPE,
          'string',
        ),
        allowClear: true,
        placeholder: '请选择来源',
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_OWNER_DICT.RECEIVABLE_STATUS, 'number'),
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
export function useGridColumns(): VxeTableGridOptions<ErpConstructionOwnerFinanceApi.Receivable>['columns'] {
  return [
    { type: 'checkbox', width: 44, fixed: 'left' },
    { field: 'no', title: '应收号', minWidth: 160 },
    { field: 'projectName', title: '项目', minWidth: 170 },
    { field: 'contractName', title: '合同', minWidth: 160 },
    { field: 'customerName', title: '客户', minWidth: 130 },
    {
      field: 'sourceType',
      title: '来源',
      minWidth: 100,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_OWNER_DICT.RECEIVABLE_SOURCE_TYPE },
      },
    },
    { field: 'sourceNo', title: '来源单号', minWidth: 150 },
    {
      field: 'receivableDate',
      title: '应收日期',
      minWidth: 110,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '',
    },
    {
      field: 'dueDate',
      title: '到期日',
      minWidth: 110,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '',
    },
    {
      field: 'dueDateSource',
      title: '到期日来源',
      minWidth: 110,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_OWNER_DICT.DUE_DATE_SOURCE },
      },
    },
    {
      field: 'amount',
      title: '金额',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'receivedAmount',
      title: '已收',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'unreceivedAmount',
      title: '未收',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 100,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_OWNER_DICT.RECEIVABLE_STATUS },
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

/** 新增/修改应收的表单 */
export function useReceivableFormSchema(options: {
  amountEditable: Ref<boolean>;
  isEdit: Ref<boolean>;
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
      fieldName: 'projectId',
      label: '项目',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['id'],
        componentProps: () => ({
          api: getProjectSimpleList,
          labelField: 'name',
          valueField: 'id',
          allowClear: true,
          showSearch: true,
          disabled: options.isEdit.value,
          placeholder: '请选择项目',
        }),
      },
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
        componentProps: (values) => ({
          ...getContractSelectProps(values.projectId),
          disabled: options.isEdit.value,
        }),
      },
      componentProps: {
        ...getContractSelectProps(),
        placeholder: '请先选择项目',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'customerId',
      label: '客户',
      component: 'ApiSelect',
      componentProps: {
        api: getCustomerSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择客户',
      },
    },
    {
      fieldName: 'sourceType',
      label: '来源',
      component: 'Select',
      dependencies: {
        triggerFields: ['id'],
        componentProps: () => ({
          options: getManualReceivableSourceOptions(),
          disabled: options.isEdit.value,
          placeholder: '请选择来源',
        }),
      },
      componentProps: {
        options: getManualReceivableSourceOptions(),
        placeholder: '请选择来源',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'receivableDate',
      label: '应收日期',
      component: 'DatePicker',
      dependencies: {
        triggerFields: ['id'],
        componentProps: () => ({
          format: 'YYYY-MM-DD',
          valueFormat: 'YYYY-MM-DD',
          disabled: options.isEdit.value,
          placeholder: '请选择应收日期',
        }),
      },
      componentProps: {
        format: 'YYYY-MM-DD',
        valueFormat: 'YYYY-MM-DD',
        placeholder: '请选择应收日期',
      },
      rules: 'required',
    },
    {
      fieldName: 'dueDate',
      label: '到期日',
      component: 'DatePicker',
      dependencies: {
        triggerFields: ['id'],
        componentProps: () => ({
          disabled: options.isEdit.value && !options.amountEditable.value,
          format: 'YYYY-MM-DD',
          valueFormat: 'YYYY-MM-DD',
          placeholder: '请选择到期日',
        }),
      },
      componentProps: {
        format: 'YYYY-MM-DD',
        valueFormat: 'YYYY-MM-DD',
        placeholder: '请选择到期日',
      },
      rules: 'required',
    },
    {
      fieldName: 'amount',
      label: '应收金额',
      component: 'InputNumber',
      dependencies: {
        triggerFields: ['id', 'amount'],
        componentProps: () => ({
          class: '!w-full',
          min: 0,
          precision: 2,
          step: 0.01,
          disabled: options.isEdit.value && !options.amountEditable.value,
          placeholder: '请输入应收金额，单位：元',
        }),
      },
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 0.01,
        placeholder: '请输入应收金额，单位：元',
      },
      rules: z
        .number({ message: '应收金额不能为空' })
        .gt(0, '应收金额必须大于 0'),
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
