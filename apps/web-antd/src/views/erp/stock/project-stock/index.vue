<script lang="ts" setup>
import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpStockLedgerApi } from '#/api/erp/stock/ledger';

import { onMounted, ref } from 'vue';

import { Page } from '@vben/common-ui';
import { DICT_TYPE } from '@vben/constants';
import { getDictOptions } from '@vben/hooks';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getProjectStockPage } from '#/api/erp/stock/ledger';
import { getWarehouseSimpleList } from '#/api/erp/stock/warehouse';

/** ERP 项目库存 */
defineOptions({ name: 'ErpStockProjectStock' });

const projectNames = ref<Record<number, string>>({});
const warehouseNames = ref<Record<number, string>>({});

onMounted(async () => {
  const [projects, warehouses] = await Promise.all([
    getProjectSimpleList(),
    getWarehouseSimpleList(),
  ]);
  projectNames.value = Object.fromEntries(
    projects.map((item) => [item.id!, item.name]),
  );
  warehouseNames.value = Object.fromEntries(
    warehouses.map((item) => [item.id!, item.name]),
  );
});

/** 搜索表单 */
function useGridFormSchema(): VbenFormSchema[] {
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
      fieldName: 'boqItemId',
      label: '材料项编号',
      component: 'InputNumber',
      componentProps: {
        placeholder: '请输入材料项编号',
        class: '!w-full',
      },
    },
    {
      fieldName: 'ownerType',
      label: '货主',
      component: 'Select',
      componentProps: {
        options: getDictOptions(DICT_TYPE.ERP_STOCK_OWNER_TYPE, 'string'),
        placeholder: '请选择货主',
        allowClear: true,
      },
    },
  ];
}

/** 列表字段 */
function useGridColumns(): VxeTableGridOptions['columns'] {
  return [
    {
      field: 'itemCode',
      title: '材料编码',
      minWidth: 120,
    },
    {
      field: 'itemName',
      title: '材料名称',
      minWidth: 200,
    },
    {
      field: 'unit',
      title: '单位',
      minWidth: 80,
    },
    {
      field: 'ownerType',
      title: '货主',
      minWidth: 100,
      cellRender: {
        name: 'CellDict',
        props: { type: DICT_TYPE.ERP_STOCK_OWNER_TYPE },
      },
    },
    {
      field: 'projectId',
      title: '项目',
      minWidth: 160,
      formatter: ({ row }) => projectNames.value[row.projectId] || '-',
    },
    {
      field: 'warehouseId',
      title: '现场仓',
      minWidth: 140,
      formatter: ({ row }) => warehouseNames.value[row.warehouseId] || '-',
    },
    {
      field: 'count',
      title: '库存数量',
      minWidth: 130,
      formatter: 'formatAmount3',
    },
    {
      field: 'updateTime',
      title: '更新时间',
      minWidth: 160,
      formatter: 'formatDate',
    },
  ];
}

const [Grid] = useVbenVxeGrid({
  formOptions: {
    schema: useGridFormSchema(),
  },
  gridOptions: {
    columns: useGridColumns(),
    height: 'auto',
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          return await getProjectStockPage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...formValues,
          });
        },
      },
    },
    rowConfig: {
      keyField: 'id',
      isHover: true,
    },
    toolbarConfig: {
      refresh: true,
      search: true,
    },
  } as VxeTableGridOptions<ErpStockLedgerApi.ProjectStock>,
});
</script>

<template>
  <Page auto-content-height>
    <Grid table-title="项目库存" />
  </Page>
</template>
