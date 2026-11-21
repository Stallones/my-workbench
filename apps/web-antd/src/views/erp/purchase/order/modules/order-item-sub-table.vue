<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpPurchaseOrderApi } from '#/api/erp/purchase/order';

import { computed, nextTick, ref, watch } from 'vue';

import { useVbenModal } from '@vben/common-ui';
import { erpNumberFormatter } from '@vben/utils';

import { message, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  deletePurchaseOrderItem,
  getPurchaseOrderItemList,
} from '#/api/erp/purchase/order';

import InForm from '../../in/modules/form.vue';
import { useItemGridColumns } from '../data';
import ItemFormModal from './item-form-modal.vue';

const props = defineProps<{
  order?: ErpPurchaseOrderApi.PurchaseOrder;
}>();

const emit = defineEmits(['refresh']);

const items = ref<ErpPurchaseOrderApi.PurchaseOrderItem[]>([]);
const approved = computed(() => props.order?.status === 20);
const remainInCount = computed(
  () =>
    Number(props.order?.totalCount ?? 0) - Number(props.order?.inCount ?? 0),
);

const [ItemForm, itemFormApi] = useVbenModal({
  connectedComponent: ItemFormModal,
  destroyOnClose: true,
});

const [InFormModal, inFormModalApi] = useVbenModal({
  connectedComponent: InForm,
  destroyOnClose: true,
});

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
    maxHeight: 360,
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
  if (!props.order?.id) {
    items.value = [];
    await gridApi.grid.loadData([]);
    return;
  }
  const list = await getPurchaseOrderItemList(props.order.id);
  items.value = normalizeRows(list);
  await gridApi.grid.loadData(items.value);
}

function handleCreate() {
  if (!props.order?.id) {
    return;
  }
  itemFormApi.setData({ order: props.order }).open();
}

function handleEdit(row: ErpPurchaseOrderApi.PurchaseOrderItem) {
  if (!props.order?.id) {
    return;
  }
  itemFormApi.setData({ order: props.order, item: row }).open();
}

async function handleDelete(row: ErpPurchaseOrderApi.PurchaseOrderItem) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: '删除采购明细中...',
    duration: 0,
  });
  try {
    await deletePurchaseOrderItem(row.id);
    message.success('采购明细已删除');
    await loadItems();
    emit('refresh');
  } catch (error: unknown) {
    const text =
      error !== null &&
      typeof error === 'object' &&
      'message' in error &&
      typeof error.message === 'string'
        ? error.message
        : '删除采购明细失败';
    message.error(text);
  } finally {
    hideLoading();
  }
}

async function handleItemSaved() {
  await loadItems();
  emit('refresh');
}

/** 一键入库：打开采购入库单，自动带出订单可入库明细 */
function handleCreateInbound() {
  if (!props.order?.id) {
    return;
  }
  inFormModalApi
    .setData({ formType: 'create', orderId: props.order.id })
    .open();
}

async function handleInboundSaved() {
  await loadItems();
  emit('refresh');
}

watch(
  () => props.order?.id,
  async () => {
    await nextTick();
    await loadItems();
  },
  { immediate: true },
);

defineExpose({ refresh: loadItems });
</script>

<template>
  <div class="px-4 py-3">
    <ItemForm @success="handleItemSaved" />
    <InFormModal @success="handleInboundSaved" />
    <Grid :table-title="order?.no ? `采购明细 · ${order.no}` : '采购明细'">
      <template #toolbar-tools>
        <div class="flex items-center gap-2">
          <Tag v-if="approved" color="success">已审核</Tag>
          <Tag v-else color="processing">待审核</Tag>
          <TableAction
            :actions="[
              {
                label: '新增明细',
                type: 'primary',
                icon: ACTION_ICON.ADD,
                auth: ['erp:purchase-order:update'],
                disabled: approved || !order?.id,
                onClick: handleCreate,
              },
              {
                label: '一键入库',
                type: 'primary',
                icon: ACTION_ICON.ADD,
                auth: ['erp:purchase-in:create'],
                ifShow: () => approved && remainInCount > 0,
                onClick: handleCreateInbound,
              },
            ]"
          />
        </div>
      </template>
      <template #empty>
        <div class="py-8 text-center text-gray-500">
          {{
            order?.id
              ? '该订单暂无明细，点击“新增明细”添加（新增后表头项目/供应商将锁定）'
              : '请先在上方选择采购订单'
          }}
        </div>
      </template>
      <template #actions="{ row }">
        <TableAction
          :actions="[
            {
              label: '编辑',
              type: 'link',
              icon: ACTION_ICON.EDIT,
              auth: ['erp:purchase-order:update'],
              ifShow: () => !approved,
              onClick: handleEdit.bind(null, row),
            },
            {
              label: '删除',
              type: 'link',
              danger: true,
              icon: ACTION_ICON.DELETE,
              auth: ['erp:purchase-order:update'],
              ifShow: () => !approved,
              popConfirm: {
                title: '确认删除该采购明细吗？删除后将重算订单合计。',
                confirm: handleDelete.bind(null, row),
              },
            },
          ]"
        />
      </template>
      <template #bottom>
        <div class="bg-muted mt-2 rounded border border-border p-2">
          <div class="text-muted-foreground flex justify-between text-sm">
            <span class="text-foreground font-medium">明细合计：</span>
            <div class="flex flex-wrap gap-x-4">
              <span>数量：{{ erpNumberFormatter(summaries.count, 3) }}</span>
              <span>未税：{{ erpNumberFormatter(summaries.net, 2) }}</span>
              <span>税额：{{ erpNumberFormatter(summaries.tax, 2) }}</span>
              <span>含税：{{ erpNumberFormatter(summaries.gross, 2) }}</span>
            </div>
          </div>
        </div>
      </template>
    </Grid>
  </div>
</template>
