<script lang="ts" setup>
import type { ErpFinanceReceiptApi } from '#/api/erp/finance/receipt';

import { nextTick, ref, watch } from 'vue';

import { erpPriceInputFormatter } from '@vben/utils';

import { useVbenVxeGrid } from '#/adapter/vxe-table';

import { useFormItemColumns } from '../data';

interface Props {
  items?: ErpFinanceReceiptApi.FinanceReceiptItem[];
}

const props = withDefaults(defineProps<Props>(), {
  items: () => [],
});

const tableData = ref<ErpFinanceReceiptApi.FinanceReceiptItem[]>([]);

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: useFormItemColumns(true),
    data: tableData.value,
    minHeight: 250,
    autoResize: true,
    border: true,
    rowConfig: {
      keyField: 'seq',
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

watch(
  () => props.items,
  async (items) => {
    tableData.value = items ?? [];
    await nextTick();
    await gridApi.grid.reloadData(tableData.value);
  },
  { immediate: true },
);
</script>

<template>
  <Grid class="w-full">
    <template #receiptPrice="{ row }">
      <span>{{ erpPriceInputFormatter(row.receiptPrice) || '-' }}</span>
    </template>
    <template #remark="{ row }">
      <span>{{ row.remark || '-' }}</span>
    </template>
  </Grid>
</template>
