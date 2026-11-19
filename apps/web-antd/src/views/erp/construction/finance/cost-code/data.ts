import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { getDictOptions } from '@vben/hooks';

import { z } from '#/adapter/form';
import { getCostCodeSimpleList } from '#/api/erp/construction/finance';

import {
  COST_CODE_STATUS_OPTIONS,
  COST_TYPE_OPTIONS,
  ERP_FINANCE_DICT,
  getOptionLabel,
} from '../constants';

/** 列表的搜索表单 */
export function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'code',
      label: '科目编码',
      component: 'Input',
      componentProps: {
        placeholder: '请输入科目编码',
        allowClear: true,
      },
    },
    {
      fieldName: 'name',
      label: '科目名称',
      component: 'Input',
      componentProps: {
        placeholder: '请输入科目名称',
        allowClear: true,
      },
    },
    {
      fieldName: 'costType',
      label: '成本类型',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_FINANCE_DICT.COST_TYPE, 'string'),
        allowClear: true,
        placeholder: '请选择成本类型',
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: COST_CODE_STATUS_OPTIONS,
        allowClear: true,
        placeholder: '请选择状态',
      },
    },
  ];
}

/** 列表的字段 */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionFinanceApi.CostCode>['columns'] {
  return [
    {
      field: 'code',
      title: '科目编码',
      minWidth: 120,
    },
    {
      field: 'name',
      title: '科目名称',
      minWidth: 180,
    },
    {
      field: 'parentId',
      title: '科目层级',
      minWidth: 110,
      formatter: ({ cellValue }) =>
        Number(cellValue) === 0 ? '一级科目' : '二级科目',
    },
    {
      field: 'costType',
      title: '成本类型',
      minWidth: 110,
      formatter: ({ cellValue }) =>
        getOptionLabel(COST_TYPE_OPTIONS, cellValue),
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 100,
      formatter: ({ cellValue }) =>
        getOptionLabel(COST_CODE_STATUS_OPTIONS, cellValue),
    },
    {
      field: 'sort',
      title: '排序',
      width: 90,
    },
    {
      field: 'remark',
      title: '备注',
      minWidth: 160,
    },
    {
      title: '操作',
      width: 180,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 新增/修改成本科目的表单 */
export function useFormSchema(
  getEditingId: () => number | undefined,
): VbenFormSchema[] {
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
      fieldName: 'name',
      label: '科目名称',
      component: 'Input',
      componentProps: {
        placeholder: '请输入科目名称',
      },
      rules: 'required',
    },
    {
      fieldName: 'parentId',
      label: '父级科目',
      component: 'ApiSelect',
      componentProps: {
        api: async () => {
          const list = await getCostCodeSimpleList();
          const editingId = getEditingId();
          return [
            {
              id: 0,
              code: '',
              name: '无（一级科目）',
              costType: 'LABOR',
              parentId: 0,
            },
            ...list.filter(
              (item) =>
                item.parentId === 0 &&
                item.id !== undefined &&
                item.id !== editingId,
            ),
          ];
        },
        labelField: 'name',
        valueField: 'id',
        allowClear: false,
        showSearch: true,
        placeholder: '请选择父级科目',
      },
      defaultValue: 0,
      rules: 'selectRequired',
    },
    {
      fieldName: 'costType',
      label: '成本类型',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_FINANCE_DICT.COST_TYPE, 'string'),
        placeholder: '请选择成本类型',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: COST_CODE_STATUS_OPTIONS,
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
        placeholder: '请输入排序',
      },
      defaultValue: 0,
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
  ];
}
