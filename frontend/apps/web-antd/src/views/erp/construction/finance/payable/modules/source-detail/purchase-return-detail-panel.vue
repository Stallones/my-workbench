<script lang="ts" setup>
import type { ErpPurchaseReturnApi } from '#/api/erp/purchase/return';

import type { PayableSourceDetailPayload } from './types';

import { computed, onMounted, ref, watch } from 'vue';

import { Descriptions, message } from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { getPurchaseReturn } from '#/api/erp/purchase/return';

import { formatMoney } from '../../../constants';
import { toDateString } from '../../../owner-constants';
import { extractPurchaseFiles, purchaseGridColumns } from './purchase-columns';
import { buildStaticGridOptions, getErrorMessage, reloadGrid } from './types';

const props = defineProps<{
  payload?: PayableSourceDetailPayload;
  sourceId: number;
}>();

const emit = defineEmits<{
  loadingChange: [loading: boolean];
}>();

const purchaseReturn = ref<ErpPurchaseReturnApi.PurchaseReturn>();
const purchaseFiles = computed(() =>
  extractPurchaseFiles(purchaseReturn.value),
);

const [PurchaseItemGrid, purchaseItemGridApi] = useVbenVxeGrid({
  gridOptions: buildStaticGridOptions(purchaseGridColumns),
});

async function load(id: number) {
  emit('loadingChange', true);
  try {
    purchaseReturn.value = await getPurchaseReturn(id);
    await reloadGrid(purchaseItemGridApi, purchaseReturn.value.items ?? []);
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
  <div v-if="purchaseReturn" class="flex flex-col gap-3">
    <Descriptions bordered :column="3" size="small">
      <Descriptions.Item label="采购退货单号">
        {{ purchaseReturn.no }}
      </Descriptions.Item>
      <Descriptions.Item label="供应商">
        {{ purchaseReturn.supplierName || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="退货日期">
        {{ toDateString(purchaseReturn.returnTime) || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="项目">
        {{ payload?.projectName || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="采购订单">
        {{ purchaseReturn.orderNo || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="车号">
        {{ purchaseReturn.truckNo || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="含税金额">
        {{ formatMoney(purchaseReturn.totalPrice) }}
      </Descriptions.Item>
      <Descriptions.Item label="已退款">
        {{ formatMoney(purchaseReturn.refundPrice) }}
      </Descriptions.Item>
      <Descriptions.Item label="备注">
        {{ purchaseReturn.remark || '-' }}
      </Descriptions.Item>
      <Descriptions.Item v-if="purchaseFiles.length" label="附件" :span="3">
        <div class="flex flex-wrap gap-3">
          <a
            v-for="file in purchaseFiles"
            :key="file.url"
            :href="file.url"
            target="_blank"
            rel="noopener noreferrer"
            class="text-primary hover:underline"
          >
            {{ file.label }}
          </a>
        </div>
      </Descriptions.Item>
    </Descriptions>
    <PurchaseItemGrid table-title="采购退货物料明细" />
  </div>
</template>
