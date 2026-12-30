import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';

import { DICT_TYPE } from '@vben/constants';

import { createNumericColumnOptions } from '#/adapter/vxe-table';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getSupplierSimpleList } from '#/api/erp/purchase/supplier';
import { getWarehouseSimpleList } from '#/api/erp/stock/warehouse';
import { getRangePickerDefaultProps } from '#/utils';
import { toDateString } from '#/views/erp/construction/shared/date';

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
        api: getProjectSimpleList,
        labelField: 'name',
        valueField: 'id',
      },
    },
    {
      fieldName: 'supplierId',
      label: '供应商',
      component: 'ApiSelect',
      componentProps: {
        placeholder: '请选择供应商',
        allowClear: true,
        showSearch: true,
        api: () => getSupplierSimpleList('MATERIAL'),
        labelField: 'name',
        valueField: 'id',
      },
    },
    {
      fieldName: 'inTime',
      label: '入库时间',
      component: 'RangePicker',
      componentProps: {
        ...getRangePickerDefaultProps(),
        allowClear: true,
      },
    },
    {
      fieldName: 'no',
      label: '入库单号',
      component: 'Input',
      componentProps: {
        placeholder: '请输入入库单号',
        allowClear: true,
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
  ];
}

export interface PurchaseInColumnResolvers {
  resolveProjectName: (id?: number) => string;
  resolveWarehouseName: (id?: number) => string;
}

/** 列表的字段（聚焦收货与入仓实物信息：材料、数量、项目/现场仓、到场信息） */
export function useGridColumns(
  resolvers?: PurchaseInColumnResolvers,
): VxeTableGridOptions['columns'] {
  return [
    {
      field: 'itemNames',
      title: '材料信息',
      showOverflow: 'tooltip',
      minWidth: 220,
    },
    {
      field: 'totalCount',
      title: '入库数量',
      formatter: 'formatAmount4',
      minWidth: 100,
      ...createNumericColumnOptions(),
    },
    {
      field: 'status',
      title: '入库状态',
      width: 95,
      cellRender: {
        name: 'CellDict',
        props: { type: DICT_TYPE.ERP_AUDIT_STATUS },
      },
    },
    {
      field: 'projectId',
      title: '所属项目',
      minWidth: 140,
      showOverflow: 'tooltip',
      formatter: ({ cellValue }) =>
        resolvers ? resolvers.resolveProjectName(cellValue) : cellValue || '-',
    },
    {
      field: 'warehouseId',
      title: '现场仓',
      minWidth: 130,
      showOverflow: 'tooltip',
      formatter: ({ cellValue }) =>
        resolvers ? resolvers.resolveWarehouseName(cellValue) : cellValue || '-',
    },
    {
      field: 'supplierName',
      title: '供应商',
      showOverflow: 'tooltip',
      minWidth: 140,
    },
    {
      field: 'arrivalDate',
      title: '到场日',
      width: 110,
      formatter: ({ cellValue }) => toDateString(cellValue) || '-',
    },
    {
      field: 'truckNo',
      title: '车号',
      width: 100,
    },
    {
      field: 'inTime',
      title: '入库时间',
      width: 155,
      formatter: 'formatDate',
    },
    {
      field: 'no',
      title: '入库单号',
      width: 185,
      slots: { default: 'no' },
    },
    {
      field: 'orderNo',
      title: '关联订单',
      width: 175,
    },
    {
      field: 'creatorName',
      title: '创建人',
      minWidth: 95,
    },
    {
      title: '操作',
      width: 180,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}
