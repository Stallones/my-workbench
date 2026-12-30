<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';

import type { ErpPurchaseInApi } from '#/api/erp/purchase/in';

import { computed, ref, watch } from 'vue';

import { Checkbox, Empty, Table, Tag } from 'ant-design-vue';

import { getPurchaseIn } from '#/api/erp/purchase/in';
import { toDateString } from '#/views/erp/construction/shared/date';

import { formatPurchaseCount } from '../../order/data';

defineOptions({ name: 'ErpPurchaseInItemSubTable' });

const props = defineProps<{
  doc?: ErpPurchaseInApi.PurchaseIn;
  refreshKey?: number;
}>();

const loading = ref(false);
const detail = ref<ErpPurchaseInApi.PurchaseIn | undefined>(undefined);
let requestSeq = 0;

/** 加载采购入库单明细（递增请求序号防止快速切换串单） */
async function loadDetail() {
  const id = props.doc?.id;
  const seq = ++requestSeq;
  if (!id) {
    detail.value = undefined;
    loading.value = false;
    return;
  }
  loading.value = true;
  try {
    const res = await getPurchaseIn(id);
    if (seq !== requestSeq) {
      return;
    }
    detail.value = res;
  } catch {
    if (seq === requestSeq) {
      detail.value = undefined;
    }
  } finally {
    if (seq === requestSeq) {
      loading.value = false;
    }
  }
}

watch(
  [() => props.doc?.id, () => props.refreshKey],
  () => {
    void loadDetail();
  },
  { immediate: true },
);

const displayDoc = computed(() => detail.value ?? props.doc);
const items = computed(() => detail.value?.items ?? []);
const isApproved = computed(() => displayDoc.value?.status === 20);

function resolveInKey(record: ErpPurchaseInApi.PurchaseInItem): string {
  if (record.inKey) {
    return record.inKey;
  }
  if (displayDoc.value?.no && record.itemCode) {
    return `${displayDoc.value.no}-${record.itemCode}`;
  }
  return '-';
}

const showInKey = ref(false);

const columns = computed<TableColumnsType<ErpPurchaseInApi.PurchaseInItem>>(
  () => {
    const cols: TableColumnsType<ErpPurchaseInApi.PurchaseInItem> = [
      {
        title: '序号',
        key: 'seq',
        width: 55,
        align: 'center',
      },
      {
        title: '材料名称',
        dataIndex: 'itemName',
        key: 'itemName',
        width: 210,
        ellipsis: true,
      },
      {
        title: '规格型号',
        dataIndex: 'spec',
        key: 'spec',
        width: 170,
        ellipsis: true,
      },
      {
        title: '单位',
        dataIndex: 'unit',
        key: 'unit',
        width: 75,
        align: 'center',
      },
      {
        title: '入库数量',
        key: 'count',
        width: 110,
        align: 'right',
      },
      {
        title: '备注',
        dataIndex: 'remark',
        key: 'remark',
        width: 180,
        ellipsis: true,
      },
      {
        title: '物料编码',
        dataIndex: 'itemCode',
        key: 'itemCode',
        width: 150,
      },
    ];
    if (showInKey.value) {
      cols.push({
        title: '入库唯一Key',
        key: 'inKey',
        width: 215,
      });
    }
    return cols;
  },
);
</script>

<template>
  <div
    class="flex h-full min-h-0 flex-col rounded-md border border-border bg-card p-3"
  >
    <Empty
      v-if="!doc?.id"
      class="my-auto py-8"
      description="请在上方列表点击一条采购入库单查看明细"
    />

    <template v-else>
      <!-- 顶部单据摘要栏（仅保留实物收货信息） -->
      <div
        class="mb-2.5 flex shrink-0 flex-wrap items-center justify-between gap-2 border-b border-border pb-2"
      >
        <div class="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs">
          <span class="text-sm font-medium text-foreground">
            入库明细 · {{ displayDoc?.no || '-' }}
          </span>
          <Tag :color="isApproved ? 'success' : 'default'" class="!mr-0">
            {{ isApproved ? '已入库' : '待入库' }}
          </Tag>
          <span class="text-muted-foreground">
            关联采购订单：<strong
              class="font-mono font-normal text-foreground"
              >{{ displayDoc?.orderNo || '-' }}</strong>
          </span>
          <span class="text-muted-foreground">
            供应商：<strong class="font-normal text-foreground">{{
              displayDoc?.supplierName || '-'
            }}</strong>
          </span>
          <span class="text-muted-foreground">
            到场日：<strong class="font-normal text-foreground">{{
              toDateString(displayDoc?.arrivalDate) || '-'
            }}</strong>
          </span>
          <span class="text-muted-foreground">
            车号：<strong class="font-normal text-foreground">{{
              displayDoc?.truckNo || '-'
            }}</strong>
          </span>
          <span class="text-muted-foreground">
            合计数量：
            <strong class="font-medium text-foreground tabular-nums">
              {{ formatPurchaseCount(displayDoc?.totalCount ?? 0) }}
            </strong>
          </span>
          <span v-if="displayDoc?.remark" class="text-muted-foreground">
            备注：<strong class="font-normal text-foreground">{{
              displayDoc.remark
            }}</strong>
          </span>
        </div>
        <Checkbox v-model:checked="showInKey" class="shrink-0 text-xs">
          显示入库唯一Key
        </Checkbox>
      </div>

      <!-- 只读明细表 -->
      <div class="min-h-0 flex-1 overflow-auto">
        <Table
          size="small"
          bordered
          :loading="loading"
          :row-key="(record: any, idx?: number) => record.id ?? idx"
          :columns="columns"
          :data-source="items"
          :pagination="false"
          :scroll="{ x: 'max-content' }"
        >
          <template #bodyCell="{ column, record, index }">
            <template v-if="column.key === 'inKey'">
              <Tag color="blue" class="!mr-0 font-mono text-xs">
                {{ resolveInKey(record) }}
              </Tag>
            </template>
            <template v-else-if="column.key === 'seq'">
              {{ index + 1 }}
            </template>
            <template v-else-if="column.key === 'itemCode'">
              <span class="font-mono text-xs">{{
                record.itemCode || '-'
              }}</span>
            </template>
            <template v-else-if="column.key === 'spec'">
              {{ record.spec || '-' }}
            </template>
            <template v-else-if="column.key === 'unit'">
              {{ record.unit || '-' }}
            </template>
            <template v-else-if="column.key === 'count'">
              {{ formatPurchaseCount(record.count) }}
            </template>
            <template v-else-if="column.key === 'remark'">
              {{ record.remark || '-' }}
            </template>
          </template>
        </Table>
      </div>
    </template>
  </div>
</template>
