<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpPurchaseCatalogApi } from '#/api/erp/purchase/catalog';

import { computed, nextTick, ref, watch } from 'vue';

import { erpNumberFormatter } from '@vben/utils';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { getPurchaseCatalogPage } from '#/api/erp/purchase/catalog';

import { useSupplierCatalogColumns } from '../data';

const props = defineProps<{
  supplierId?: number;
  supplierName?: string;
}>();

const rows = ref<ErpPurchaseCatalogApi.Catalog[]>([]);
const total = ref(0);

/** 标题：供应商 + 供货清单统计 */
const title = computed(() => {
  if (!props.supplierId) {
    return '供货清单';
  }
  const amount = rows.value.reduce(
    (sum, row) => sum + Number(row.cumulativeAmount ?? 0),
    0,
  );
  const supplierName = props.supplierName || '当前供应商';
  return `${supplierName} 供货清单（共 ${total.value} 种，累计采购 ¥${erpNumberFormatter(amount, 2)}）`;
});

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: useSupplierCatalogColumns(),
    maxHeight: 420,
    pagerConfig: {
      enabled: false,
    },
    rowConfig: {
      keyField: 'id',
      isHover: true,
    },
    toolbarConfig: {
      refresh: false,
      custom: true,
      zoom: false,
      search: false,
    },
  } as VxeTableGridOptions<ErpPurchaseCatalogApi.Catalog>,
});

async function loadData() {
  if (!props.supplierId) {
    rows.value = [];
    total.value = 0;
    await gridApi.grid.loadData([]);
    return;
  }
  const result = await getPurchaseCatalogPage({
    pageNo: 1,
    pageSize: 1000,
    supplierId: props.supplierId,
  });
  rows.value = result.list;
  total.value = result.total;
  await gridApi.grid.loadData(result.list);
}

watch(
  () => props.supplierId,
  async () => {
    await nextTick();
    await loadData();
  },
  { immediate: true },
);

defineExpose({ refresh: loadData });
</script>

<template>
  <div class="px-4 py-3">
    <Grid :table-title="title">
      <template #empty>
        <div class="py-10 text-center text-gray-500">
          {{ supplierId ? '该供应商暂无供货清单' : '请先选择采购清单行' }}
        </div>
      </template>
    </Grid>
  </div>
</template>
