<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';

import type { ErpPurchaseInApi } from '#/api/erp/purchase/in';

import { computed, ref, watch } from 'vue';

import { useAccess } from '@vben/access';
import { erpCountInputFormatter, erpNumberFormatter } from '@vben/utils';

import { Button, Empty, Table, Tag } from 'ant-design-vue';

import { getPurchaseIn } from '#/api/erp/purchase/in';
import { DictTag } from '#/components/dict-tag';
import { toDateString } from '#/views/erp/construction/shared/date';

import {
  PURCHASE_INVOICE_STATUS_DICT,
  PURCHASE_INVOICE_TYPE_DICT,
} from '../data';

defineOptions({ name: 'ErpPurchaseInItemSubTable' });

const props = defineProps<{
  doc?: ErpPurchaseInApi.PurchaseIn;
}>();

const emit = defineEmits<{
  edit: [doc: ErpPurchaseInApi.PurchaseIn];
  registerInvoice: [doc: ErpPurchaseInApi.PurchaseIn];
}>();

const { hasAccessByCodes } = useAccess();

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
  () => props.doc?.id,
  () => {
    void loadDetail();
  },
  { immediate: true },
);

defineExpose({ refresh: loadDetail });

const displayDoc = computed(() => detail.value ?? props.doc);
const items = computed(() => detail.value?.items ?? []);
const isApproved = computed(() => displayDoc.value?.status === 20);
const canEdit = computed(
  () =>
    Boolean(props.doc?.id) &&
    !isApproved.value &&
    hasAccessByCodes(['erp:purchase-in:update']),
);
const canRegisterInvoice = computed(
  () =>
    Boolean(props.doc?.id) &&
    isApproved.value &&
    displayDoc.value?.invoiceStatus !== 'RECEIVED' &&
    hasAccessByCodes(['erp:purchase-in:register-invoice']),
);

function round2(value: number) {
  return Number(value.toFixed(2));
}

function resolveItemGross(record: ErpPurchaseInApi.PurchaseInItem): number {
  if (record.totalPrice !== undefined && record.totalPrice !== null) {
    return Number(record.totalPrice);
  }
  const net =
    record.totalProductPrice !== undefined && record.totalProductPrice !== null
      ? Number(record.totalProductPrice)
      : round2(Number(record.purchasePrice ?? 0) * Number(record.count ?? 0));
  const tax =
    record.taxPrice !== undefined && record.taxPrice !== null
      ? Number(record.taxPrice)
      : round2(net * (Number(record.taxPercent ?? 0) / 100));
  return round2(net + tax);
}

function resolveInKey(record: ErpPurchaseInApi.PurchaseInItem): string {
  if (record.inKey) {
    return record.inKey;
  }
  if (displayDoc.value?.no && record.itemCode) {
    return `${displayDoc.value.no}-${record.itemCode}`;
  }
  return '-';
}

const totalGross = computed(() => {
  if (
    displayDoc.value?.totalPrice !== undefined &&
    displayDoc.value?.totalPrice !== null
  ) {
    return Number(displayDoc.value.totalPrice);
  }
  return items.value.reduce((sum, item) => sum + resolveItemGross(item), 0);
});

const columns: TableColumnsType<ErpPurchaseInApi.PurchaseInItem> = [
  {
    title: '入库唯一Key',
    key: 'inKey',
    width: 215,
    fixed: 'left',
  },
  {
    title: '序号',
    key: 'seq',
    width: 55,
    align: 'center',
  },
  {
    title: '物料编码',
    dataIndex: 'itemCode',
    key: 'itemCode',
    width: 140,
  },
  {
    title: '材料名称',
    dataIndex: 'itemName',
    key: 'itemName',
    width: 190,
    ellipsis: true,
  },
  {
    title: '规格型号',
    dataIndex: 'spec',
    key: 'spec',
    width: 150,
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
    width: 105,
    align: 'right',
  },
  {
    title: '未税单价',
    key: 'purchasePrice',
    width: 110,
    align: 'right',
  },
  {
    title: '税率(%)',
    key: 'taxPercent',
    width: 85,
    align: 'right',
  },
  {
    title: '税额',
    key: 'taxPrice',
    width: 105,
    align: 'right',
  },
  {
    title: '含税小计',
    key: 'totalPrice',
    width: 115,
    align: 'right',
  },
  {
    title: '备注',
    dataIndex: 'remark',
    key: 'remark',
    width: 160,
    ellipsis: true,
  },
];
</script>

<template>
  <div
    class="flex h-full min-h-0 flex-col rounded-md border border-border bg-card p-3"
  >
    <Empty
      v-if="!doc?.id"
      class="my-auto py-8"
      description="请在上方列表点击一条采购入库单查看明细与入库唯一Key"
    />

    <template v-else>
      <!-- 顶部单据摘要栏 -->
      <div
        class="mb-2.5 flex shrink-0 flex-wrap items-center justify-between gap-2 border-b border-border pb-2"
      >
        <div class="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs">
          <span class="text-sm font-medium text-foreground">
            入库明细 · {{ displayDoc?.no || '-' }}
          </span>
          <Tag :color="isApproved ? 'success' : 'default'" class="!mr-0">
            {{ isApproved ? '已审核' : '待审核' }}
          </Tag>
          <span class="text-muted-foreground">
            关联采购订单：<strong
              class="font-mono font-normal text-foreground"
              >{{ displayDoc?.orderNo || '-' }}</strong>
          </span>
          <span class="inline-flex items-center gap-1 text-muted-foreground">
            发票：
            <DictTag
              v-if="displayDoc?.invoiceType"
              :type="PURCHASE_INVOICE_TYPE_DICT"
              :value="displayDoc.invoiceType"
            />
            <span v-else>-</span>
          </span>
          <span class="inline-flex items-center gap-1 text-muted-foreground">
            收票状态：
            <DictTag
              v-if="displayDoc?.invoiceStatus"
              :type="PURCHASE_INVOICE_STATUS_DICT"
              :value="displayDoc.invoiceStatus"
            />
            <span v-else>-</span>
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
            含税总额：
            <strong class="text-primary">
              ¥{{ erpNumberFormatter(totalGross, 2) }}
            </strong>
          </span>
          <a
            v-if="displayDoc?.fileUrl"
            :href="displayDoc.fileUrl"
            target="_blank"
            rel="noopener noreferrer"
            class="text-primary underline"
          >
            查看单据附件
          </a>
          <a
            v-if="displayDoc?.invoiceFileUrl"
            :href="displayDoc.invoiceFileUrl"
            target="_blank"
            rel="noopener noreferrer"
            class="text-primary underline"
          >
            查看发票附件
          </a>
          <span v-if="displayDoc?.remark" class="text-muted-foreground">
            备注：<strong class="font-normal text-foreground">{{
              displayDoc.remark
            }}</strong>
          </span>
        </div>

        <div class="flex shrink-0 items-center gap-2">
          <Button
            v-if="canEdit && doc"
            size="small"
            type="primary"
            @click="emit('edit', doc)"
          >
            核验编辑
          </Button>
          <Button
            v-if="canRegisterInvoice && doc"
            size="small"
            type="primary"
            @click="emit('registerInvoice', doc)"
          >
            登记收票
          </Button>
        </div>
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
              {{ erpCountInputFormatter(record.count) }}
            </template>
            <template v-else-if="column.key === 'purchasePrice'">
              ¥{{ erpNumberFormatter(record.purchasePrice ?? 0, 2) }}
            </template>
            <template v-else-if="column.key === 'taxPercent'">
              {{ Number(record.taxPercent ?? 0) }}%
            </template>
            <template v-else-if="column.key === 'taxPrice'">
              ¥{{ erpNumberFormatter(record.taxPrice ?? 0, 2) }}
            </template>
            <template v-else-if="column.key === 'totalPrice'">
              <span class="font-medium">
                ¥{{ erpNumberFormatter(resolveItemGross(record), 2) }}
              </span>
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
