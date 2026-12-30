<script lang="ts" setup>
import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpStockLedgerApi } from '#/api/erp/stock/ledger';

import { onMounted, ref } from 'vue';

import { useAccess } from '@vben/access';
import { Page, useVbenModal } from '@vben/common-ui';
import { DICT_TYPE } from '@vben/constants';
import { getDictOptions } from '@vben/hooks';

import { Button } from 'ant-design-vue';

import { createNumericColumnOptions, useVbenVxeGrid } from '#/adapter/vxe-table';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getStockBatchPage } from '#/api/erp/stock/ledger';
import { getWarehouseSimpleList } from '#/api/erp/stock/warehouse';

import Detail from './modules/detail.vue';

/** ERP 库存批次 */
defineOptions({ name: 'ErpStockBatch' });

const { hasAccessByCodes } = useAccess();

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

const [DetailModal, detailModalApi] = useVbenModal({
  connectedComponent: Detail,
  destroyOnClose: true,
});

/** 查看详情 */
function handleDetail(row: ErpStockLedgerApi.StockBatch) {
  detailModalApi.setData({ id: row.id }).open();
}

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
      fieldName: 'ownerType',
      label: '货主',
      component: 'Select',
      componentProps: {
        options: getDictOptions(DICT_TYPE.ERP_STOCK_OWNER_TYPE, 'string'),
        placeholder: '请选择货主',
        allowClear: true,
      },
    },
    {
      fieldName: 'status',
      label: '批次状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(DICT_TYPE.ERP_STOCK_BATCH_STATUS, 'number'),
        placeholder: '请选择批次状态',
        allowClear: true,
      },
    },
    {
      fieldName: 'arrivalDate',
      label: '到场日',
      component: 'RangePicker',
      componentProps: {
        valueFormat: 'YYYY-MM-DD',
        allowClear: true,
      },
    },
    {
      fieldName: 'batchNo',
      label: '批次号',
      component: 'Input',
      componentProps: {
        placeholder: '请输入批次号',
        allowClear: true,
      },
    },
  ];
}

/** 列表字段 */
function useGridColumns(): VxeTableGridOptions['columns'] {
  return [
    {
      field: 'arrivalDate',
      title: '到场日',
      width: 115,
    },
    {
      field: 'ownerType',
      title: '货主',
      width: 90,
      cellRender: {
        name: 'CellDict',
        props: { type: DICT_TYPE.ERP_STOCK_OWNER_TYPE },
      },
    },
    {
      field: 'totalAmountTaxIncl',
      title: '含税总额（元）',
      minWidth: 120,
      ...createNumericColumnOptions(),
      formatter: 'formatAmount2',
    },
    {
      field: 'status',
      title: '状态',
      width: 95,
      cellRender: {
        name: 'CellDict',
        props: { type: DICT_TYPE.ERP_STOCK_BATCH_STATUS },
      },
    },
    {
      field: 'truckNo',
      title: '车号',
      minWidth: 100,
    },
    {
      field: 'sourceType',
      title: '来源类型',
      minWidth: 120,
    },
    {
      field: 'sourceNo',
      title: '来源单号',
      minWidth: 175,
    },
    {
      field: 'batchNo',
      title: '批次号',
      width: 160,
      slots: { default: 'batchNo' },
    },
    {
      field: 'warehouseId',
      title: '现场仓',
      minWidth: 135,
      showOverflow: 'tooltip',
      formatter: ({ row }) => warehouseNames.value[row.warehouseId] || '-',
    },
    {
      field: 'projectId',
      title: '项目',
      minWidth: 150,
      showOverflow: 'tooltip',
      formatter: ({ row }) => projectNames.value[row.projectId] || '-',
    },
    {
      field: 'createTime',
      title: '创建时间',
      minWidth: 155,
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
          return await getStockBatchPage({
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
  } as VxeTableGridOptions<ErpStockLedgerApi.StockBatch>,
});
</script>

<template>
  <Page auto-content-height>
    <DetailModal />
    <Grid table-title="库存批次">
      <template #batchNo="{ row }">
        <Button
          v-if="hasAccessByCodes(['erp:stock:query'])"
          class="!px-0"
          size="small"
          type="link"
          @click.stop="handleDetail(row)"
        >
          {{ row.batchNo }}
        </Button>
        <span v-else>{{ row.batchNo }}</span>
      </template>
    </Grid>
  </Page>
</template>
