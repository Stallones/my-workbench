import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { getDictOptions } from '@vben/hooks';

import { z } from '#/adapter/form';
import {
  getWorkerSimpleList,
  getWorkTypeSimpleList,
} from '#/api/erp/construction/labor';
import { getProjectSimpleList } from '#/api/erp/construction/project';

import { ERP_LABOR_DICT } from '../constants';

/** 列表的搜索表单 */
export function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'no',
      label: '班组编号',
      component: 'Input',
      componentProps: {
        placeholder: '请输入班组编号',
        allowClear: true,
      },
    },
    {
      fieldName: 'name',
      label: '班组名称',
      component: 'Input',
      componentProps: {
        placeholder: '请输入班组名称',
        allowClear: true,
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
        options: getDictOptions(ERP_LABOR_DICT.TEAM_STATUS, 'number'),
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
      label: '班组名称',
      rules: 'required',
      componentProps: {
        placeholder: '请输入班组名称',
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
      fieldName: 'leaderWorkerId',
      label: '班组长',
      component: 'ApiSelect',
      componentProps: {
        api: getWorkerSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择班组长',
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_LABOR_DICT.TEAM_STATUS, 'number'),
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
export function useGridColumns(): VxeTableGridOptions<ErpConstructionLaborApi.Team>['columns'] {
  return [
    {
      field: 'no',
      title: '班组编号',
      minWidth: 130,
    },
    {
      field: 'name',
      title: '班组名称',
      minWidth: 140,
    },
    {
      field: 'projectName',
      title: '所属项目',
      minWidth: 180,
    },
    {
      field: 'workTypeName',
      title: '工种',
      minWidth: 120,
    },
    {
      field: 'leaderWorkerName',
      title: '班组长',
      minWidth: 120,
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 100,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_LABOR_DICT.TEAM_STATUS },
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
