import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { createNumericColumnOptions } from '#/adapter/vxe-table';

import {
  formatMoneyThousand,
  getOptionLabel,
  PAYROLL_SCOPE_TYPE_OPTIONS,
  WORKER_PAY_MODE_OPTIONS,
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
  ];
}

/** 列表的字段 */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionLaborApi.Payroll>['columns'] {
  return [
    {
      field: 'no',
      title: '工资单号',
      minWidth: 150,
      slots: { default: 'no' },
    },
    {
      field: 'periodYm',
      title: '工资月份',
      minWidth: 110,
    },
    {
      field: 'scopeName',
      title: '核算范围',
      minWidth: 150,
      formatter: ({ row }) =>
        row.scopeName ||
        (row.scopeType === 'ALL'
          ? '全公司（月度合并）'
          : getOptionLabel(PAYROLL_SCOPE_TYPE_OPTIONS, row.scopeType)),
    },
    {
      field: 'totalGrossAmount',
      title: '应发合计（元）',
      minWidth: 135,
      ...createNumericColumnOptions(),
      className: 'tabular-nums',
      formatter: ({ cellValue }) => formatMoneyThousand(cellValue),
    },
    {
      field: 'totalNetAmount',
      title: '实发合计（元）',
      minWidth: 135,
      ...createNumericColumnOptions(),
      className: 'tabular-nums',
      formatter: ({ cellValue }) => formatMoneyThousand(cellValue),
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 150,
      slots: { default: 'status' },
    },
    {
      title: '操作',
      width: 240,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 生成公司月度统一合并工资单的表单 */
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
      fieldName: 'remark',
      label: '备注',
      component: 'Textarea',
      componentProps: {
        placeholder: '请输入备注（可选）',
        rows: 3,
      },
    },
  ];
}

/** 工资明细表格的字段（统一合并单每人一行，支持展开查看项目拆解） */
export function usePayrollItemColumns(): VxeTableGridOptions<ErpConstructionLaborApi.PayrollItem>['columns'] {
  return [
    {
      type: 'expand',
      width: 44,
      slots: { content: 'expand' },
    },
    { field: 'workerName', title: '工人', minWidth: 100 },
    {
      field: 'payMode',
      title: '计薪方式',
      minWidth: 96,
      formatter: ({ cellValue }) =>
        getOptionLabel(WORKER_PAY_MODE_OPTIONS, cellValue ?? 'DAILY'),
    },
    {
      field: 'projectWorkAmount',
      title: '项目工费（元）',
      minWidth: 120,
      ...createNumericColumnOptions(),
      className: 'tabular-nums',
      formatter: ({ cellValue }) => formatMoneyThousand(cellValue),
    },
    {
      field: 'overheadWorkAmount',
      title: '公共月薪（元）',
      minWidth: 120,
      ...createNumericColumnOptions(),
      className: 'tabular-nums',
      formatter: ({ cellValue }) => formatMoneyThousand(cellValue),
    },
    {
      field: 'reimburseAmount',
      title: '随薪报销（元）',
      minWidth: 120,
      ...createNumericColumnOptions(),
      className: 'tabular-nums',
      formatter: ({ cellValue }) => formatMoneyThousand(cellValue),
    },
    {
      field: 'grossAmount',
      title: '应发合计（元）',
      minWidth: 120,
      ...createNumericColumnOptions(),
      className: 'tabular-nums',
      formatter: ({ cellValue }) => formatMoneyThousand(cellValue),
    },
    {
      field: 'deductionAmount',
      title: '扣款（元）',
      minWidth: 120,
      ...createNumericColumnOptions(),
      className: 'tabular-nums',
      slots: { default: 'deductionAmount' },
    },
    {
      field: 'netAmount',
      title: '实发金额（元）',
      minWidth: 120,
      ...createNumericColumnOptions(),
      className: 'tabular-nums font-medium',
      formatter: ({ cellValue }) => formatMoneyThousand(cellValue),
    },
    { field: 'bankName', title: '开户行', minWidth: 120 },
    {
      field: 'bankAccount',
      title: '银行卡',
      minWidth: 230,
      slots: { default: 'bankAccount' },
    },
    {
      field: 'projectSummary',
      title: '归属项目摘要',
      minWidth: 220,
      formatter: ({ row }) => row.projectSummary || row.projectName || '-',
    },
    {
      field: 'remark',
      title: '备注',
      minWidth: 140,
      slots: { default: 'remark' },
    },
  ];
}
