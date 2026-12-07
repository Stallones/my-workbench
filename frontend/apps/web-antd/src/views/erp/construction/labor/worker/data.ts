import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { getDictOptions } from '@vben/hooks';

import { z } from '#/adapter/form';
import { getWorkTypeSimpleList } from '#/api/erp/construction/labor';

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
      fieldName: 'no',
      label: '工号',
      component: 'Input',
      componentProps: {
        placeholder: '请输入工号',
        allowClear: true,
      },
    },
    {
      fieldName: 'name',
      label: '姓名',
      component: 'Input',
      componentProps: {
        placeholder: '请输入姓名',
        allowClear: true,
      },
    },
    {
      fieldName: 'workTypeId',
      label: '工种',
      component: 'ApiSelect',
      componentProps: {
        api: getWorkTypeSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择工种',
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_LABOR_DICT.WORKER_STATUS, 'number'),
        allowClear: true,
        placeholder: '请选择状态',
      },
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
      component: 'Input',
      fieldName: 'name',
      label: '姓名',
      rules: 'required',
      componentProps: {
        placeholder: '请输入姓名',
      },
    },
    {
      component: 'Input',
      fieldName: 'idCard',
      label: '身份证号',
      dependencies: {
        triggerFields: ['id'],
        rules: (values) =>
          values.id
            ? z.string().optional()
            : z.string().min(1, '请输入身份证号'),
      },
      componentProps: {
        placeholder: '新增时必填，编辑时留空表示不修改',
      },
    },
    {
      component: 'Input',
      fieldName: 'mobile',
      label: '手机号',
      rules: 'mobile',
      componentProps: {
        placeholder: '请输入手机号',
      },
    },
    {
      fieldName: 'workTypeId',
      label: '工种',
      component: 'ApiSelect',
      componentProps: {
        api: getWorkTypeSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择工种',
      },
    },
    {
      fieldName: 'defaultDailyWage',
      label: '默认日工价（元/天）',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 10,
        placeholder: '留空或 0 表示使用工种默认日工价',
      },
    },
    {
      component: 'Input',
      fieldName: 'bankName',
      label: '开户行',
      componentProps: {
        placeholder: '请输入开户行',
      },
    },
    {
      component: 'Input',
      fieldName: 'bankAccount',
      label: '银行卡号',
      componentProps: {
        placeholder: '编辑时留空表示不修改',
      },
    },
    {
      component: 'Input',
      fieldName: 'bankAccountName',
      label: '户名',
      componentProps: {
        placeholder: '请输入银行账户户名',
      },
    },
    {
      fieldName: 'taxType',
      label: '扣税方式',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_LABOR_DICT.TAX_TYPE),
        placeholder: '请选择扣税方式',
      },
      defaultValue: 'NONE',
      rules: 'required',
    },
    {
      fieldName: 'entryDate',
      label: '进场日期',
      component: 'DatePicker',
      componentProps: {
        valueFormat: 'YYYY-MM-DD',
        format: 'YYYY-MM-DD',
        placeholder: '请选择进场日期',
      },
    },
    {
      fieldName: 'leaveDate',
      label: '退场日期',
      component: 'DatePicker',
      componentProps: {
        valueFormat: 'YYYY-MM-DD',
        format: 'YYYY-MM-DD',
        placeholder: '请选择退场日期',
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_LABOR_DICT.WORKER_STATUS, 'number'),
        placeholder: '请选择状态',
      },
      defaultValue: 0,
      rules: z.number().default(0),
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

/** 列表的字段 */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionLaborApi.Worker>['columns'] {
  return [
    {
      field: 'no',
      title: '工号',
      minWidth: 120,
      slots: { default: 'no' },
    },
    {
      field: 'name',
      title: '姓名',
      minWidth: 120,
    },
    {
      field: 'workTypeName',
      title: '工种',
      minWidth: 120,
    },
    {
      field: 'defaultDailyWage',
      title: '默认日工价（元/天）',
      minWidth: 150,
      align: 'right',
      formatter: ({ cellValue }) => {
        if (cellValue === null || cellValue === undefined) {
          return '-';
        }
        return Number(cellValue) > 0 ? formatMoney(cellValue) : '未设置';
      },
    },
    {
      field: 'mobile',
      title: '手机号',
      minWidth: 130,
    },
    {
      field: 'taxType',
      title: '扣税方式',
      minWidth: 120,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_LABOR_DICT.TAX_TYPE },
      },
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 100,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_LABOR_DICT.WORKER_STATUS },
      },
    },
    {
      field: 'entryDate',
      title: '进场日期',
      minWidth: 120,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
    },
    {
      title: '操作',
      width: 220,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 关联工单详情（已确认记工明细）的字段 */
export function useConfirmedItemColumns(): VxeTableGridOptions<ErpConstructionLaborApi.WorkLogItem>['columns'] {
  return [
    {
      type: 'seq',
      title: '序号',
      width: 60,
    },
    {
      field: 'logNo',
      title: '记工单号',
      minWidth: 150,
    },
    {
      field: 'workDate',
      title: '记工日期',
      minWidth: 120,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
    },
    {
      field: 'projectName',
      title: '项目',
      minWidth: 180,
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
      title: '日工价',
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
      field: 'unitPrice',
      title: '工价单价',
      minWidth: 130,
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
