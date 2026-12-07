<script lang="ts" setup>
import type { ErpPurchaseInApi } from '#/api/erp/purchase/in';

import { ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';
import { erpCountInputFormatter } from '@vben/utils';

import { Button, Checkbox, message } from 'ant-design-vue';

import {
  getPreviousBStock,
  updatePurchaseInStatus,
} from '#/api/erp/purchase/in';

const emit = defineEmits(['success']);

const row = ref<ErpPurchaseInApi.PurchaseIn>();
const loading = ref(false);
const previousStocks = ref<ErpPurchaseInApi.PreviousBStock[]>([]);
/** 默认全部不勾选：只有用户主动确认才核销旧结存 */
const checkedIds = ref<number[]>([]);

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    if (!row.value?.id) {
      return;
    }
    modalApi.lock();
    try {
      await updatePurchaseInStatus(row.value.id, 20, checkedIds.value);
      message.success('审批成功');
      await modalApi.close();
      emit('success');
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      previousStocks.value = [];
      checkedIds.value = [];
      return;
    }
    row.value = modalApi.getData() as ErpPurchaseInApi.PurchaseIn;
    if (!row.value?.id) {
      return;
    }
    loading.value = true;
    try {
      previousStocks.value = await getPreviousBStock(row.value.id);
      checkedIds.value = [];
    } finally {
      loading.value = false;
    }
  },
});

function toggle(id: number, checked: boolean) {
  if (checked) {
    if (!checkedIds.value.includes(id)) {
      checkedIds.value.push(id);
    }
  } else {
    checkedIds.value = checkedIds.value.filter((item) => item !== id);
  }
}

function getItemKey(item: ErpPurchaseInApi.PreviousBStock): number {
  return item.catalogId ?? item.boqItemId ?? 0;
}

function toggleAll(checked: boolean) {
  checkedIds.value = checked
    ? previousStocks.value.map((item) => getItemKey(item)).filter((id) => id > 0)
    : [];
}
</script>

<template>
  <Modal title="审批采购入库" class="w-2/3" :close-on-click-modal="false">
    <div class="text-muted-foreground mb-2 text-xs">
      本次入库物料在项目现场仓仍有前批 B 料结存。勾选后将在新批次入库前按 FIFO
      先核销旧结存（只扣数量账，不产生成本），避免新批次被误当旧料扣减。默认不勾选。
    </div>
    <div v-if="loading" class="py-6 text-center text-muted-foreground">
      正在检查前批结存...
    </div>
    <div
      v-else-if="previousStocks.length === 0"
      class="py-6 text-center text-muted-foreground"
    >
      当前没有需要清空的 B 料旧结存，可直接审批。
    </div>
    <div v-else class="overflow-x-auto rounded border border-border">
      <table class="w-full text-sm">
        <thead class="bg-muted">
          <tr>
            <th class="px-2 py-2 text-left">
              <Checkbox
                :checked="
                  checkedIds.length === previousStocks.length &&
                  previousStocks.length > 0
                "
                :indeterminate="
                  checkedIds.length > 0 &&
                  checkedIds.length < previousStocks.length
                "
                @change="toggleAll(($event.target as any).checked)"
              />
            </th>
            <th class="px-2 py-2 text-left">材料编码</th>
            <th class="px-2 py-2 text-left">材料名称</th>
            <th class="px-2 py-2 text-left">规格</th>
            <th class="px-2 py-2 text-left">单位</th>
            <th class="px-2 py-2 text-right">前批结存</th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="item in previousStocks"
            :key="getItemKey(item)"
            class="border-t"
          >
            <td class="px-2 py-1">
              <Checkbox
                :checked="checkedIds.includes(getItemKey(item))"
                @change="toggle(getItemKey(item), ($event.target as any).checked)"
              />
            </td>
            <td class="px-2 py-1">{{ item.itemCode || '-' }}</td>
            <td class="px-2 py-1">{{ item.itemName }}</td>
            <td class="px-2 py-1">{{ item.spec || '-' }}</td>
            <td class="px-2 py-1">{{ item.unit || '-' }}</td>
            <td class="px-2 py-1 text-right">
              {{ erpCountInputFormatter(item.remainCount) }}
            </td>
          </tr>
        </tbody>
      </table>
    </div>
    <div v-if="previousStocks.length > 0" class="mt-2 text-right">
      <Button type="link" size="small" @click="toggleAll(true)"> 全选 </Button>
    </div>
  </Modal>
</template>
