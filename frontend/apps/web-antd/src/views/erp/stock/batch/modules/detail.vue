<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpStockLedgerApi } from '#/api/erp/stock/ledger';

import { ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { createNumericColumnOptions, useVbenVxeGrid } from '#/adapter/vxe-table';
import { getStockBatch } from '#/api/erp/stock/ledger';

const batch = ref<ErpStockLedgerApi.StockBatch>({});
const items = ref<ErpStockLedgerApi.StockBatchItem[]>([]);

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: [
      { type: 'seq', title: '序号', width: 60 },
      { field: 'itemCode', title: '材料编码', minWidth: 120 },
      { field: 'itemName', title: '材料名称', minWidth: 200 },
      { field: 'unit', title: '单位', width: 80 },
      {
        field: 'inCount',
        title: '入库数量',
        minWidth: 120,
        ...createNumericColumnOptions(),
        formatter: 'formatAmount3',
      },
      {
        field: 'remainCount',
        title: '剩余数量',
        minWidth: 120,
        ...createNumericColumnOptions(),
        formatter: 'formatAmount3',
      },
      {
        field: 'unitPrice',
        title: '单价（元）',
        minWidth: 110,
        ...createNumericColumnOptions(),
        formatter: 'formatAmount2',
      },
      {
        field: 'unitCostTaxIncl',
        title: '含税单位成本（元）',
        minWidth: 140,
        ...createNumericColumnOptions(),
        formatter: 'formatAmount2',
      },
      {
        field: 'amountTaxIncl',
        title: '含税金额（元）',
        minWidth: 130,
        ...createNumericColumnOptions(),
        formatter: 'formatAmount2',
      },
    ] as VxeTableGridOptions['columns'],
    data: items.value,
    minHeight: 300,
    autoResize: true,
    border: true,
    rowConfig: {
      keyField: 'id',
      isHover: true,
    },
    pagerConfig: {
      enabled: false,
    },
    toolbarConfig: {
      enabled: false,
    },
  },
});

/** 批次详情 */
const [Modal, modalApi] = useVbenModal({
  showConfirmButton: false,
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      batch.value = {};
      items.value = [];
      return;
    }
    const data = modalApi.getData() as { id?: number };
    if (!data?.id) {
      return;
    }
    modalApi.lock();
    try {
      batch.value = (await getStockBatch(data.id)) || {};
      items.value = batch.value.items ?? [];
      await gridApi.grid.reloadData(items.value);
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal title="库存批次详情" class="w-3/4">
    <div class="mb-3 grid grid-cols-3 gap-2 text-sm">
      <div>批次号：{{ batch.batchNo || '-' }}</div>
      <div>来源类型：{{ batch.sourceType || '-' }}</div>
      <div>来源单号：{{ batch.sourceNo || '-' }}</div>
      <div>到场日：{{ batch.arrivalDate || '-' }}</div>
      <div>车号：{{ batch.truckNo || '-' }}</div>
      <div>成本口径：{{ batch.costBasis || '-' }}</div>
      <div>含税总额：{{ batch.totalAmountTaxIncl ?? '-' }}</div>
      <div>备注：{{ batch.remark || '-' }}</div>
    </div>
    <Grid class="w-full" />
  </Modal>
</template>
