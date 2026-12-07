import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { getDictOptions } from '@vben/hooks';
import { formatDateTime } from '@vben/utils';

import { getProjectSimpleList } from '#/api/erp/construction/project';

import {
  ERP_LABOR_DICT,
  formatHours,
  formatMoney,
  formatMultiplier,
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
      fieldName: 'workDateRange',
      label: '记工日期',
      component: 'RangePicker',
      componentProps: {
        valueFormat: 'YYYY-MM-DD',
        format: 'YYYY-MM-DD',
        allowClear: true,
        placeholder: ['开始日期', '结束日期'],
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
      field: 'confirmTime',
      title: '确认时间',
      minWidth: 170,
      formatter: ({ cellValue }) => formatDateTime(cellValue) || '-',
    },
    {
      title: '操作',
      width: 210,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 记工明细表格的字段 */
export function useItemColumns(): VxeTableGridOptions<ErpConstructionLaborApi.WorkLogItem>['columns'] {
  return [
    {
      type: 'seq',
      title: '序号',
      width: 60,
    },
    {
      field: 'workerName',
      title: '工人',
      minWidth: 120,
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
      minWidth: 130,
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
      field: 'unitPrice',
      title: '工价单价（元/小时）',
      minWidth: 150,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'overtimeMultiplier',
      title: '加班倍率',
      minWidth: 100,
      align: 'right',
      formatter: ({ cellValue }) => formatMultiplier(cellValue),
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
      field: 'payrollId',
      title: '工资单',
      minWidth: 110,
      formatter: ({ cellValue }) =>
        Number(cellValue) > 0 ? '已进工资单' : '未进工资单',
    },
    {
      field: 'remark',
      title: '备注',
      minWidth: 160,
    },
  ];
}
