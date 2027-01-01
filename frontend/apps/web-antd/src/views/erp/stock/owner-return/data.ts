import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';

import { DICT_TYPE } from '@vben/constants';
import { getDictOptions } from '@vben/hooks';

import { createNumericColumnOptions } from '#/adapter/vxe-table';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getCustomerSimpleList } from '#/api/erp/customer';
import { getWarehouseSimpleList } from '#/api/erp/stock/warehouse';
import { getRangePickerDefaultProps } from '#/utils';

/** 表单类型 */
export type FormType = 'create' | 'detail' | 'edit';

/** 列表的搜索表单 */
export function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'projectId',
      label: '项目',
      component: 'ApiSelect',
      componentProps: {
        placeholder: '请选择项目',
        allowClear: true,
        showSearch: true,
        api: () => getProjectSimpleList({ projectType: 'PROJECT' }),
        labelField: 'name',
        valueField: 'id',
      },
    },
    {
      fieldName: 'warehouseId',
      label: '现场仓',
      component: 'ApiSelect',
      componentProps: {
        placeholder: '请选择现场仓',
        allowClear: true,
        showSearch: true,
        api: getWarehouseSimpleList,
        labelField: 'name',
        valueField: 'id',
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(DICT_TYPE.ERP_AUDIT_STATUS, 'number'),
        placeholder: '请选择状态',
        allowClear: true,
      },
    },
    {
      fieldName: 'outTime',
      label: '退回时间',
      component: 'RangePicker',
      componentProps: {
        ...getRangePickerDefaultProps(),
        allowClear: true,
      },
    },
    {
      fieldName: 'no',
      label: '退回单号',
      component: 'Input',
      componentProps: {
        placeholder: '请输入退回单号',
        allowClear: true,
      },
    },
    {
      fieldName: 'customerId',
      label: '甲方',
      component: 'ApiSelect',
      componentProps: {
        placeholder: '请选择甲方',
        allowClear: true,
        showSearch: true,
        api: getCustomerSimpleList,
        labelField: 'name',
        valueField: 'id',
      },
    },
  ];
}

/** 列表的字段 */
export function useGridColumns(): VxeTableGridOptions['columns'] {
  return [
    {
      type: 'checkbox',
      width: 50,
      fixed: 'left',
    },
    {
      field: 'outTime',
      title: '退回时间',
      width: 155,
      formatter: 'formatDate',
    },
    {
      field: 'totalCount',
      title: '合计数量',
      minWidth: 110,
      ...createNumericColumnOptions(),
      formatter: 'formatAmount3',
    },
    {
      field: 'status',
      title: '状态',
      width: 95,
      cellRender: {
        name: 'CellDict',
        props: { type: DICT_TYPE.ERP_AUDIT_STATUS },
      },
    },
    {
      field: 'remark',
      title: '备注',
      minWidth: 160,
      showOverflow: 'tooltip',
    },
    {
      field: 'no',
      title: '退回单号',
      width: 185,
      slots: { default: 'no' },
    },
    {
      field: 'customerName',
      title: '甲方',
      minWidth: 130,
    },
    {
      field: 'createTime',
      title: '创建时间',
      minWidth: 155,
      formatter: 'formatDate',
    },
    {
      title: '操作',
      width: 260,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}
