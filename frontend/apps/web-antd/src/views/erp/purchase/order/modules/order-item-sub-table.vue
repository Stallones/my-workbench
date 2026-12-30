<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpPurchaseOrderApi } from '#/api/erp/purchase/order';

import { computed, nextTick, ref, watch } from 'vue';

import { useAccess } from '@vben/access';
import { erpNumberFormatter } from '@vben/utils';

import { Button, Tag } from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { getPurchaseOrderItemList } from '#/api/erp/purchase/order';

import { formatPurchaseCount, useItemGridColumns } from '../data';

const props = defineProps<{
  order?: ErpPurchaseOrderApi.PurchaseOrder;
  refreshKey?: number;
}>();

const emit = defineEmits<{
  editOrder: [order: ErpPurchaseOrderApi.PurchaseOrder];
  refresh: [];
}>();

const { hasAccessByCodes } = useAccess();

const items = ref<ErpPurchaseOrderApi.PurchaseOrderItem[]>([]);
const approved = computed(() => props.order?.status === 20);
const canEditOrder = computed(
  () =>
    Boolean(props.order?.id) &&
    !approved.value &&
    hasAccessByCodes(['erp:purchase-order:update']),
);

let requestSeq = 0;

function round2(value: number) {
  return Number(value.toFixed(2));
}

function round6(value: number) {
  return Number(value.toFixed(6));
}

/** 派生展示字段：未税金额、含税金额、含税单价 */
function normalizeRows(
  list: ErpPurchaseOrderApi.PurchaseOrderItem[],
): ErpPurchaseOrderApi.PurchaseOrderItem[] {
  return list.map((item, index) => {
    const net = Number(item.purchasePrice ?? 0) * Number(item.count ?? 0);
    const tax =
      item.taxPrice !== null && item.taxPrice !== undefined
        ? Number(item.taxPrice)
        : net * (Number(item.taxPercent ?? 0) / 100);
    return {
      ...item,
      seq: index + 1,
      totalProductPrice: round2(net),
      totalPriceTaxIncl: round2(net + tax),
      grossUnitPrice: round6(
        Number(item.purchasePrice ?? 0) *
          (1 + Number(item.taxPercent ?? 0) / 100),
      ),
    };
  });
}

const summaries = computed(() => {
  return {
    count: items.value.reduce((sum, item) => sum + Number(item.count ?? 0), 0),
    net: items.value.reduce(
      (sum, item) => sum + Number(item.totalProductPrice ?? 0),
      0,
    ),
    tax: items.value.reduce((sum, item) => sum + Number(item.taxPrice ?? 0), 0),
    gross: items.value.reduce(
      (sum, item) => sum + Number(item.totalPriceTaxIncl ?? 0),
      0,
    ),
  };
});

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: useItemGridColumns(),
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
  } as VxeTableGridOptions<ErpPurchaseOrderApi.PurchaseOrderItem>,
});

async function loadItems() {
  const seq = ++requestSeq;
  if (!props.order?.id) {
    items.value = [];
    await nextTick();
    await gridApi.grid?.loadData([]);
    return;
  }
  const list = await getPurchaseOrderItemList(props.order.id);
  if (seq !== requestSeq) {
    return;
  }
  items.value = normalizeRows(list);
  await nextTick();
  await gridApi.grid?.loadData(items.value);
}

watch(
  [() => props.order?.id, () => props.refreshKey],
  async () => {
    await nextTick();
    await loadItems();
  },
  { immediate: true },
);
</script>

<template>
  <div
    class="flex h-full min-h-0 flex-col rounded-md border border-border bg-card p-3"
  >
    <!-- 顶部单据状态与编辑入口 -->
    <div
      class="mb-2 flex shrink-0 flex-wrap items-center justify-between gap-2 border-b border-border pb-2"
    >
      <div class="flex flex-wrap items-center gap-2 text-sm">
        <span class="font-medium">
          {{ order?.no ? `采购明细 · ${order.no}` : '采购明细' }}
        </span>
        <Tag v-if="order?.id && approved" color="success" class="!mr-0">
          已审批 · 已自动生成 1:1 采购入库单
        </Tag>
        <Tag v-else-if="order?.id" color="processing" class="!mr-0">
          待审批
        </Tag>
        <span v-if="order?.supplierName" class="text-xs text-muted-foreground">
          供应商：<strong class="font-normal text-foreground">{{
            order.supplierName
          }}</strong>
        </span>
      </div>

      <Button
        v-if="canEditOrder && order"
        size="small"
        type="primary"
        @click="emit('editOrder', order)"
      >
        编辑订单明细
      </Button>
    </div>

    <!-- 明细表格 -->
    <div class="min-h-0 flex-1">
      <Grid>
        <template #empty>
          <div class="py-8 text-center text-gray-500">
            {{
              order?.id
                ? '该订单暂无明细，点击右上角“编辑订单明细”添加'
                : '请先在上方选择采购订单'
            }}
          </div>
        </template>
      </Grid>
    </div>

    <!-- 底部汇总栏 -->
    <div
      class="mt-2 shrink-0 rounded border border-border bg-muted px-3 py-1.5"
    >
      <div class="flex justify-between text-sm text-muted-foreground">
        <span class="font-medium text-foreground">明细合计：</span>
        <div class="flex flex-wrap gap-x-4">
          <span>数量：{{ formatPurchaseCount(summaries.count) }}</span>
          <span>未税：¥{{ erpNumberFormatter(summaries.net, 2) }}</span>
          <span>税额：¥{{ erpNumberFormatter(summaries.tax, 2) }}</span>
          <span>含税原价：¥{{ erpNumberFormatter(summaries.gross, 2) }}</span>
          <template v-if="Number(order?.discountPrice ?? 0) > 0">
            <span class="text-amber-600">
              抹零：-¥{{ erpNumberFormatter(order?.discountPrice ?? 0, 2) }}
            </span>
            <span class="font-medium text-foreground">
              实付：¥{{
                erpNumberFormatter(
                  order?.totalPrice ??
                    summaries.gross - Number(order?.discountPrice ?? 0),
                  2,
                )
              }}
            </span>
          </template>
        </div>
      </div>
    </div>
  </div>
</template>
