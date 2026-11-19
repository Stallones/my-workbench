import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { getDictOptions } from '@vben/hooks';

import { z } from '#/adapter/form';
import {
  getTeamSimpleList,
  getWorkerSimpleList,
} from '#/api/erp/construction/labor';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getSimpleUserList } from '#/api/system/user';

import {
  ERP_LABOR_DICT,
  formatMoney,
  getOptionLabel,
  LOAN_BORROWER_TYPE_OPTIONS,
  toDateString,
} from '../constants';

/** 列表的搜索表单 */
export function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'borrowerType',
      label: '借款人类型',
      component: 'Select',
      componentProps: {
        options: LOAN_BORROWER_TYPE_OPTIONS,
        allowClear: true,
        placeholder: '请选择借款人类型',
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
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_LABOR_DICT.LOAN_STATUS, 'number'),
        allowClear: true,
        placeholder: '请选择状态',
      },
    },
  ];
}

/** 列表的字段 */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionLaborApi.Loan>['columns'] {
  return [
    {
      field: 'no',
      title: '借支单号',
      minWidth: 150,
    },
    {
      field: 'borrowerType',
      title: '借款人类型',
      minWidth: 110,
      formatter: ({ cellValue }) =>
        getOptionLabel(LOAN_BORROWER_TYPE_OPTIONS, cellValue),
    },
    {
      field: 'borrowerName',
      title: '借款人',
      minWidth: 130,
    },
    {
      field: 'projectName',
      title: '项目',
      minWidth: 180,
    },
    {
      field: 'loanDate',
      title: '借款日期',
      minWidth: 120,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
    },
    {
      field: 'amount',
      title: '借款金额',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'offsetAmount',
      title: '已冲销',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'balanceAmount',
      title: '未冲销余额',
      minWidth: 130,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 110,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_LABOR_DICT.LOAN_STATUS },
      },
    },
    {
      title: '操作',
      width: 220,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 新增/修改借支的表单 */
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
      fieldName: 'borrowerType',
      label: '借款人类型',
      component: 'Select',
      componentProps: {
        options: LOAN_BORROWER_TYPE_OPTIONS,
        placeholder: '请选择借款人类型',
      },
      defaultValue: 'WORKER',
      rules: 'required',
    },
    {
      fieldName: 'borrowerId',
      label: '借款人',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['borrowerType'],
        show: (values) => values.borrowerType !== 'OTHER',
        required: (values) => values.borrowerType !== 'OTHER',
        componentProps: (values) => {
          switch (values.borrowerType) {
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
            case 'OTHER': {
              return { api: async () => [] };
            }
            default: {
              return {
                api: getWorkerSimpleList,
                labelField: 'name',
                valueField: 'id',
                placeholder: '请选择工人',
              };
            }
          }
        },
      },
      componentProps: {
        api: getWorkerSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择借款人',
      },
      rules: 'selectRequired',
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
      fieldName: 'loanDate',
      label: '借款日期',
      component: 'DatePicker',
      componentProps: {
        valueFormat: 'YYYY-MM-DD',
        format: 'YYYY-MM-DD',
        placeholder: '请选择借款日期',
      },
      rules: 'required',
    },
    {
      fieldName: 'amount',
      label: '借款金额',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0.01,
        precision: 2,
        step: 0.01,
        placeholder: '请输入借款金额，单位：元',
      },
      rules: z.number().positive('借款金额必须大于 0'),
    },
    {
      fieldName: 'remark',
      label: '备注',
      component: 'Textarea',
      componentProps: {
        placeholder: '请输入备注',
        rows: 3,
      },
    },
  ];
}
