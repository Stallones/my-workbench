import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { getDictOptions } from '@vben/hooks';

import { z } from '#/adapter/form';
import { getTeamSimpleList } from '#/api/erp/construction/labor';
import { getProjectSimpleList } from '#/api/erp/construction/project';

import {
  ERP_LABOR_DICT,
  formatHours,
  formatMoney,
  getOptionLabel,
  PAYROLL_SCOPE_TYPE_OPTIONS,
} from '../constants';

/** 列表的搜索表单 */
export function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'periodYm',
      label: '工资月份',
      component: 'DatePicker',
      componentProps: {
        picker: 'month',
        valueFormat: 'YYYY-MM',
        format: 'YYYY-MM',
        placeholder: '请选择工资月份',
        allowClear: true,
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_LABOR_DICT.PAYROLL_STATUS, 'number'),
        allowClear: true,
        placeholder: '请选择状态',
      },
    },
  ];
}

/** 列表的字段 */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionLaborApi.Payroll>['columns'] {
  return [
    {
      field: 'no',
      title: '工资单号',
      minWidth: 150,
    },
    {
      field: 'periodYm',
      title: '工资月份',
      minWidth: 110,
    },
    {
      field: 'scopeType',
      title: '范围类型',
      minWidth: 110,
      formatter: ({ cellValue }) =>
        getOptionLabel(PAYROLL_SCOPE_TYPE_OPTIONS, cellValue),
    },
    {
      field: 'totalGrossAmount',
      title: '应发合计',
      minWidth: 130,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'totalTaxAmount',
      title: '税额合计',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'totalNetAmount',
      title: '实发合计',
      minWidth: 130,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 100,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_LABOR_DICT.PAYROLL_STATUS },
      },
    },
    {
      title: '操作',
      width: 240,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 生成工资的表单 */
export function useGenerateFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'periodYm',
      label: '工资月份',
      component: 'DatePicker',
      componentProps: {
        picker: 'month',
        valueFormat: 'YYYY-MM',
        format: 'YYYY-MM',
        placeholder: '请选择工资月份',
      },
      rules: 'required',
    },
    {
      fieldName: 'scopeType',
      label: '范围类型',
      component: 'Select',
      componentProps: {
        // 班组已退业务流，工资生成不再按班组
        options: PAYROLL_SCOPE_TYPE_OPTIONS.filter(
          (item) => item.value !== 'TEAM',
        ),
        placeholder: '请选择范围类型',
      },
      defaultValue: 'ALL',
      rules: 'required',
    },
    {
      fieldName: 'scopeId',
      label: '范围对象',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['scopeType'],
        show: (values) => values.scopeType !== 'ALL',
        required: (values) => values.scopeType !== 'ALL',
        componentProps: (values) => {
          if (values.scopeType === 'PROJECT') {
            return {
              api: getProjectSimpleList,
              labelField: 'name',
              valueField: 'id',
              placeholder: '请选择项目',
            };
          }
          if (values.scopeType === 'TEAM') {
            return {
              api: getTeamSimpleList,
              labelField: 'name',
              valueField: 'id',
              placeholder: '请选择班组',
            };
          }
          return { api: async () => [] };
        },
      },
      componentProps: {
        api: async () => [],
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择范围对象',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'taxEnabled',
      label: '是否扣税',
      component: 'Switch',
      defaultValue: false,
      rules: z.boolean().default(false),
      componentProps: {
        checkedChildren: '扣税',
        unCheckedChildren: '不扣税',
      },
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

/** 工资明细表格的字段 */
export function usePayrollItemColumns(): VxeTableGridOptions<ErpConstructionLaborApi.PayrollItem>['columns'] {
  return [
    { field: 'workerName', title: '工人', minWidth: 110 },
    { field: 'projectName', title: '项目', minWidth: 160 },
    {
      field: 'normalHours',
      title: '正常工时',
      minWidth: 100,
      align: 'right',
      formatter: ({ cellValue }) => formatHours(cellValue),
    },
    {
      field: 'overtimeHours',
      title: '加班工时',
      minWidth: 100,
      align: 'right',
      formatter: ({ cellValue }) => formatHours(cellValue),
    },
    {
      field: 'workAmount',
      title: '工时金额',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'reimburseAmount',
      title: '报销并入',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'grossAmount',
      title: '应发金额',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'loanOffsetAmount',
      title: '借支冲销',
      minWidth: 120,
      align: 'right',
      slots: { default: 'loanOffsetAmount' },
    },
    {
      field: 'deductionAmount',
      title: '扣款金额',
      minWidth: 120,
      align: 'right',
      slots: { default: 'deductionAmount' },
    },
    {
      field: 'taxAmount',
      title: '税额',
      minWidth: 110,
      align: 'right',
      slots: { default: 'taxAmount' },
    },
    {
      field: 'netAmount',
      title: '实发金额',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'remark',
      title: '备注',
      minWidth: 150,
      slots: { default: 'remark' },
    },
  ];
}
