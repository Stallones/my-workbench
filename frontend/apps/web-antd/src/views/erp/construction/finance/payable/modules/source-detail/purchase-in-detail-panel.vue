<script lang="ts" setup>
import type { ErpPurchaseInApi } from '#/api/erp/purchase/in';

import type { PayableSourceDetailPayload } from './types';

import { computed, onMounted, ref, watch } from 'vue';

import { Descriptions, message } from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { getPurchaseIn } from '#/api/erp/purchase/in';
import ProofImagePreview from '#/views/erp/purchase/shared/proof-image-preview.vue';

import { formatMoney } from '../../../constants';
import { toDateString } from '../../../owner-constants';
import { purchaseGridColumns } from './purchase-columns';
import { buildStaticGridOptions, getErrorMessage, reloadGrid } from './types';

const props = defineProps<{
  payload?: PayableSourceDetailPayload;
  sourceId: number;
}>();

const emit = defineEmits<{
  loadingChange: [loading: boolean];
}>();

const purchaseIn = ref<ErpPurchaseInApi.PurchaseIn>();
const hasDocAttachments = computed(
  () =>
    Boolean(purchaseIn.value?.proofImages?.length) ||
    Boolean(purchaseIn.value?.fileUrl),
);
const hasPaymentProofs = computed(() =>
  Boolean(purchaseIn.value?.paymentProofImages?.length),
);

const [PurchaseItemGrid, purchaseItemGridApi] = useVbenVxeGrid({
  gridOptions: buildStaticGridOptions(purchaseGridColumns),
});

async function load(id: number) {
  emit('loadingChange', true);
  try {
    purchaseIn.value = await getPurchaseIn(id);
    await reloadGrid(purchaseItemGridApi, purchaseIn.value.items ?? []);
  } catch (error) {
    message.error(getErrorMessage(error, '加载来源单据失败'));
  } finally {
    emit('loadingChange', false);
  }
}

onMounted(() => load(props.sourceId));
watch(
  () => props.sourceId,
  (id) => {
    void load(id);
  },
);
</script>

<template>
  <div v-if="purchaseIn" class="flex flex-col gap-3">
    <Descriptions bordered :column="3" size="small">
      <Descriptions.Item label="采购入库单号">
        {{ purchaseIn.no }}
      </Descriptions.Item>
      <Descriptions.Item label="供应商">
        {{ purchaseIn.supplierName || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="入库日期">
        {{ toDateString(purchaseIn.inTime) || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="项目">
        {{ payload?.projectName || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="采购订单">
        {{ purchaseIn.orderNo || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="实付 / 含税金额">
        {{ formatMoney(purchaseIn.totalPrice) }}
        <span
          v-if="Number(purchaseIn.discountPrice ?? 0) > 0"
          class="ml-1 text-xs text-amber-600"
        >
          (已抹零 {{ formatMoney(purchaseIn.discountPrice) }})
        </span>
      </Descriptions.Item>
      <Descriptions.Item label="已付金额">
        {{ formatMoney(purchaseIn.paymentPrice) }}
      </Descriptions.Item>
      <Descriptions.Item label="待付余额">
        {{ formatMoney(purchaseIn.remainingPayableAmount) }}
      </Descriptions.Item>
      <Descriptions.Item label="发票类型">
        {{ purchaseIn.invoiceType || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="收票状态">
        {{ purchaseIn.invoiceStatus || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="发票号码">
        {{ purchaseIn.invoiceNo || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="开票日期">
        {{ toDateString(purchaseIn.invoiceDate) || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="车号" :span="2">
        {{ purchaseIn.truckNo || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="备注" :span="3">
        {{ purchaseIn.remark || '-' }}
      </Descriptions.Item>
      <Descriptions.Item
        v-if="
          hasPaymentProofs || hasDocAttachments || purchaseIn.invoiceFileUrl
        "
        label="凭证/附件"
        :span="3"
      >
        <div class="flex flex-wrap items-start gap-4">
          <div v-if="hasPaymentProofs" class="flex flex-col gap-1">
            <span class="text-xs text-muted-foreground">支付截图</span>
            <ProofImagePreview
              :urls="purchaseIn.paymentProofImages"
              :size="64"
            />
          </div>
          <div v-if="hasDocAttachments" class="flex flex-col gap-1">
            <span class="text-xs text-muted-foreground">收据/货单</span>
            <ProofImagePreview
              :urls="purchaseIn.proofImages"
              :fallback-url="purchaseIn.fileUrl"
              :size="64"
            />
          </div>
          <div v-if="purchaseIn.invoiceFileUrl" class="flex flex-col gap-1">
            <span class="text-xs text-muted-foreground">发票附件</span>
            <ProofImagePreview
              :fallback-url="purchaseIn.invoiceFileUrl"
              :size="64"
            />
          </div>
        </div>
      </Descriptions.Item>
    </Descriptions>
    <PurchaseItemGrid table-title="采购入库物料明细" />
  </div>
</template>
