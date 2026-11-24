import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { getDictOptions } from '@vben/hooks';

import { getProjectSimpleList } from '#/api/erp/construction/project';

import {
  ERP_LABOR_DICT,
  formatHours,
  formatMoney,
  toDateString,
} from '../constants';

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
      fieldName: 'workDate',
      label: '记工日期',
      component: 'DatePicker',
      componentProps: {
        valueFormat: 'YYYY-MM-DD',
        format: 'YYYY-MM-DD',
        placeholder: '请选择记工日期',
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_LABOR_DICT.WORK_LOG_STATUS, 'number'),
        allowClear: true,
        placeholder: '请选择状态',
      },
    },
  ];
}

/** 列表的字段 */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionLaborApi.WorkLog>['columns'] {
  return [
    {
      field: 'no',
      title: '记工单号',
      minWidth: 150,
      slots: { default: 'no' },
    },
    {
      field: 'projectName',
      title: '项目',
      minWidth: 180,
    },
    {
      field: 'workDate',
      title: '记工日期',
      minWidth: 120,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
    },
    {
      field: 'weather',
      title: '天气',
      width: 100,
    },
    {
      field: 'totalAmount',
      title: '合计金额',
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
        props: { type: ERP_LABOR_DICT.WORK_LOG_STATUS },
      },
    },
    {
      field: 'recorderUserName',
      title: '记工员',
      minWidth: 120,
    },
    {
      title: '操作',
      width: 300,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 新增/修改的表单 */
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
      fieldName: 'workDate',
      label: '记工日期',
      component: 'DatePicker',
      componentProps: {
        valueFormat: 'YYYY-MM-DD',
        format: 'YYYY-MM-DD',
        placeholder: '请选择记工日期',
      },
      rules: 'required',
    },
    {
      fieldName: 'weather',
      label: '天气',
      component: 'Input',
      componentProps: {
        placeholder: '请输入天气',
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
      label: '记工明细',
      component: 'Input',
      formItemClass: 'col-span-2',
    },
  ];
}

/** 记工明细表格的字段 */
export function useItemGridColumns(): VxeTableGridOptions<ErpConstructionLaborApi.WorkLogItem>['columns'] {
  return [
    {
      field: 'workerName',
      title: '工人',
      minWidth: 130,
    },
    {
      field: 'workTypeName',
      title: '工种',
      minWidth: 120,
    },
    {
      field: 'attendanceType',
      title: '出勤类型',
      minWidth: 110,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_LABOR_DICT.ATTENDANCE_TYPE },
      },
    },
    {
      field: 'dailyWage',
      title: '日工价（元/天）',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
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
      field: 'overtimePay',
      title: '加班费',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'amount',
      title: '当日合计',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'remark',
      title: '备注',
      minWidth: 150,
    },
  ];
}
