import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { z } from '#/adapter/form';

import {
  formatMoney,
  getOptionLabel,
  WORK_TYPE_STATUS_OPTIONS,
} from '../constants';

/** 工种列表的搜索表单 */
export function useWorkTypeGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'code',
      label: '工种编码',
      component: 'Input',
      componentProps: {
        placeholder: '请输入工种编码',
        allowClear: true,
      },
    },
    {
      fieldName: 'name',
      label: '工种名称',
      component: 'Input',
      componentProps: {
        placeholder: '请输入工种名称',
        allowClear: true,
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: WORK_TYPE_STATUS_OPTIONS,
        allowClear: true,
        placeholder: '请选择状态',
      },
    },
  ];
}

/** 工种列表的字段 */
export function useWorkTypeGridColumns(): VxeTableGridOptions<ErpConstructionLaborApi.WorkType>['columns'] {
  return [
    {
      field: 'code',
      title: '工种编码',
      minWidth: 140,
    },
    {
      field: 'name',
      title: '工种名称',
      minWidth: 160,
    },
    {
      field: 'defaultDailyWage',
      title: '默认日工价（元/天）',
      minWidth: 150,
      align: 'right',
      formatter: ({ cellValue }) =>
        Number(cellValue) > 0 ? formatMoney(cellValue) : '未设置',
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 100,
      formatter: ({ cellValue }) =>
        getOptionLabel(WORK_TYPE_STATUS_OPTIONS, cellValue),
    },
    {
      field: 'sort',
      title: '排序',
      width: 90,
    },
    {
      field: 'remark',
      title: '备注',
      minWidth: 200,
    },
    {
      title: '操作',
      width: 160,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 新增/修改工种的表单 */
export function useWorkTypeFormSchema(): VbenFormSchema[] {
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
      label: '工种名称',
      rules: 'required',
      componentProps: {
        placeholder: '请输入工种名称',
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
        placeholder: '0 或留空表示未设置',
      },
      defaultValue: 0,
      rules: z.number().min(0, '默认日工价不能小于 0').default(0),
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: WORK_TYPE_STATUS_OPTIONS,
        placeholder: '请选择状态',
      },
      defaultValue: 0,
      rules: z.number().default(0),
    },
    {
      fieldName: 'sort',
      label: '排序',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 0,
        placeholder: '请输入排序号',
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
