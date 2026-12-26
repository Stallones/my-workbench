import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';

import { getDictOptions } from '@vben/hooks';

import { z } from '#/adapter/form';
import { createNumericColumnOptions } from '#/adapter/vxe-table';
import { getSimpleUserList } from '#/api/system/user';

import { ERP_PROJECT_DICT, toDateString } from './constants';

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
      label: '项目名称',
      rules: 'required',
      componentProps: {
        placeholder: '请输入项目名称',
      },
    },
    {
      fieldName: 'status',
      label: '项目状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_PROJECT_DICT.PROJECT_STATUS, 'number'),
        placeholder: '请选择项目状态',
      },
      rules: z.number().default(0),
    },
    {
      fieldName: 'managerUserId',
      label: '项目经理',
      component: 'ApiSelect',
      componentProps: {
        api: getSimpleUserList,
        labelField: 'nickname',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择项目经理',
      },
    },
    {
      fieldName: 'location',
      label: '项目地点',
      component: 'Input',
      componentProps: {
        placeholder: '请输入项目地点',
      },
    },
    {
      fieldName: 'startDate',
      label: '开工日期',
      component: 'DatePicker',
      componentProps: {
        valueFormat: 'YYYY-MM-DD',
        format: 'YYYY-MM-DD',
        placeholder: '请选择开工日期',
      },
    },
    {
      fieldName: 'endDate',
      label: '完工日期',
      component: 'DatePicker',
      componentProps: {
        valueFormat: 'YYYY-MM-DD',
        format: 'YYYY-MM-DD',
        placeholder: '请选择完工日期',
      },
    },
    {
      fieldName: 'contractAmount',
      label: '合同金额',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 0.01,
        placeholder: '请输入合同金额，单位：元',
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

/** 列表的搜索表单 */
export function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'no',
      label: '项目编号',
      component: 'Input',
      componentProps: {
        placeholder: '请输入项目编号',
        allowClear: true,
      },
    },
    {
      fieldName: 'name',
      label: '项目名称',
      component: 'Input',
      componentProps: {
        placeholder: '请输入项目名称',
        allowClear: true,
      },
    },
    {
      fieldName: 'status',
      label: '项目状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_PROJECT_DICT.PROJECT_STATUS, 'number'),
        allowClear: true,
        placeholder: '请选择项目状态',
      },
    },
  ];
}

/** 列表的字段 */
export function useGridColumns(
  onDefaultStatusChange?: (
    newStatus: boolean,
    row: any,
  ) => Promise<boolean | undefined>,
): VxeTableGridOptions['columns'] {
  return [
    {
      field: 'no',
      title: '项目编号',
      minWidth: 140,
      slots: { default: 'no' },
    },
    {
      field: 'name',
      title: '项目名称',
      minWidth: 200,
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 100,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_PROJECT_DICT.PROJECT_STATUS },
      },
    },
    {
      field: 'defaultStatus',
      title: '是否默认',
      minWidth: 90,
      cellRender: {
        attrs: { beforeChange: onDefaultStatusChange },
        name: 'CellSwitch',
        props: {
          checkedValue: true,
          unCheckedValue: false,
        },
      },
    },
    {
      field: 'contractAmount',
      title: '合同金额（元）',
      minWidth: 145,
      ...createNumericColumnOptions(),
      formatter: 'formatAmount2',
    },
    {
      field: 'startDate',
      title: '开工日期',
      minWidth: 120,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
    },
    {
      field: 'endDate',
      title: '完工日期',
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
