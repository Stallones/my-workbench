<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpPurchaseCatalogApi } from '#/api/erp/purchase/catalog';

import { computed, nextTick, ref } from 'vue';

import { useVbenDrawer } from '@vben/common-ui';
import { erpNumberFormatter } from '@vben/utils';

import { Button, message } from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { getPurchaseCatalogListBySupplier } from '#/api/erp/purchase/catalog';

import { useSupplierCatalogColumns } from '../data';

defineOptions({ name: 'ErpSupplierCatalogDrawer' });

interface DrawerPayload {
  supplierId?: number;
  supplierName?: string;
}

const supplierId = ref<number>();
const supplierName = ref<string>('');
const rows = ref<ErpPurchaseCatalogApi.Catalog[]>([]);
const total = ref(0);
let requestSeq = 0;

/** 汇总标题：供应商 + 供货清单统计 */
const summaryTitle = computed(() => {
  const name = supplierName.value || '当前供应商';
  const amount = rows.value.reduce(
    (sum, row) => sum + Number(row.cumulativeAmount ?? 0),
    0,
  );
  return `${name} 供货清单（共 ${total.value} 种，累计采购 ¥${erpNumberFormatter(amount, 2)}）`;
});

const drawerTitle = computed(() =>
  supplierName.value ? `${supplierName.value} · 供货清单` : '同供应商供货清单',
);

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: useSupplierCatalogColumns(),
    height: 'auto',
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

async function loadData(targetSupplierId?: number) {
  const seq = ++requestSeq;
  if (!targetSupplierId) {
    rows.value = [];
    total.value = 0;
    await nextTick();
    await gridApi.grid?.loadData([]);
    return;
  }
  drawerApi.lock();
  try {
    const list = await getPurchaseCatalogListBySupplier(targetSupplierId);
    if (seq !== requestSeq) {
      return;
    }
    rows.value = list ?? [];
    total.value = rows.value.length;
    await nextTick();
    await gridApi.grid?.loadData(rows.value);
  } catch (error: unknown) {
    if (seq !== requestSeq) {
      return;
    }
    rows.value = [];
    total.value = 0;
    await nextTick();
    await gridApi.grid?.loadData([]);
    const text =
      error !== null &&
      typeof error === 'object' &&
      'message' in error &&
      typeof error.message === 'string'
        ? error.message
        : '加载同供应商清单失败';
    message.error(text);
  } finally {
    if (seq === requestSeq) {
      drawerApi.unlock();
    }
  }
}

const [Drawer, drawerApi] = useVbenDrawer({
  appendToMain: true,
  class: 'w-1/2! max-w-[920px]! min-w-[540px]!',
  closeOnClickModal: true,
  showConfirmButton: false,
  contentClass: 'flex flex-col overflow-hidden p-3',
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      requestSeq += 1;
      supplierId.value = undefined;
      supplierName.value = '';
      rows.value = [];
      total.value = 0;
      return;
    }
    const data = (drawerApi.getData() ?? {}) as DrawerPayload;
    supplierId.value = data.supplierId;
    supplierName.value = data.supplierName ?? '';
    await loadData(data.supplierId);
  },
});
</script>

<template>
  <Drawer :title="drawerTitle">
    <div class="flex h-full min-h-0 flex-col gap-2">
      <div
        class="flex shrink-0 items-center justify-between rounded border border-border bg-muted/30 px-3 py-2 text-sm font-medium"
      >
        <span>{{ summaryTitle }}</span>
      </div>
      <div class="min-h-0 flex-1">
        <Grid>
          <template #empty>
            <div class="py-10 text-center text-gray-500">
              {{ supplierId ? '该供应商暂无供货清单' : '未指定供应商' }}
            </div>
          </template>
        </Grid>
      </div>
    </div>

    <template #footer>
      <div class="flex justify-end">
        <Button @click="drawerApi.close()">关闭</Button>
      </div>
    </template>
  </Drawer>
</template>
