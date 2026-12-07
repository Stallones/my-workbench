import type { VbenFormSchema } from '#/adapter/form';

import { z } from '#/adapter/form';
import { getWorkerSimpleList } from '#/api/erp/construction/labor';

/** 新增班组成员的表单 */
export function useMemberFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'workerId',
      label: '工人',
      component: 'ApiSelect',
      componentProps: {
        api: getWorkerSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择工人',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'joinDate',
      label: '加入日期',
      component: 'DatePicker',
      componentProps: {
        valueFormat: 'YYYY-MM-DD',
        format: 'YYYY-MM-DD',
        placeholder: '请选择加入日期',
      },
    },
    {
      fieldName: 'leaveDate',
      label: '离开日期',
      component: 'DatePicker',
      componentProps: {
        valueFormat: 'YYYY-MM-DD',
        format: 'YYYY-MM-DD',
        placeholder: '请选择离开日期',
      },
    },
    {
      fieldName: 'isLeader',
      label: '是否班组长',
      component: 'Switch',
      defaultValue: false,
      rules: z.boolean().default(false),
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
