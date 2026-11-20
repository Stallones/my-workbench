<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpPurchaseInApi } from '#/api/erp/purchase/in';

import { ref } from 'vue';

import { IconifyIcon } from '@vben/icons';

import { Input, message, Modal } from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { getPurchaseIn, getPurchaseInPage } from '#/api/erp/purchase/in';

import { useInGridColumns, useInGridFormSchema } from '../data';

defineProps({
  inNo: {
    type: String,
    default: () => undefined,
  },
  disabled: {
    type: Boolean,
    default: false,
  },
});

const emit = defineEmits<{
  'update:in': [purchaseIn: ErpPurchaseInApi.PurchaseIn];
}>();

const purchaseIn = ref<ErpPurchaseInApi.PurchaseIn>(); // 选择的采购入库单
const open = ref<boolean>(false); // 选择弹窗是否打开

/** 表格配置 */
const [Grid] = useVbenVxeGrid({
  formOptions: {
    schema: useInGridFormSchema(),
  },
  gridOptions: {
    columns: useInGridColumns(),
    height: 520,
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          return await getPurchaseInPage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            returnEnable: true,
            ...formValues,
          });
        },
      },
    },
    rowConfig: {
      keyField: 'id',
      isHover: true,
    },
    radioConfig: {
      trigger: 'row',
      highlight: true,
    },
    toolbarConfig: {
      refresh: true,
      search: true,
    },
  } as VxeTableGridOptions<ErpPurchaseInApi.PurchaseIn>,
  gridEvents: {
    radioChange: ({ row }: { row: ErpPurchaseInApi.PurchaseIn }) => {
      handleSelectPurchaseIn(row);
    },
  },
});

/** 选择采购入库单并加载明细 */
async function handleSelectPurchaseIn(row: ErpPurchaseInApi.PurchaseIn) {
  purchaseIn.value = row.id ? await getPurchaseIn(row.id) : row;
}

/** 确认选择采购入库单 */
async function handleOk() {
  if (!purchaseIn.value) {
    message.warning('请选择一个采购入库单');
    return;
  }
  const detail =
    purchaseIn.value.items === undefined && purchaseIn.value.id
      ? await getPurchaseIn(purchaseIn.value.id)
      : purchaseIn.value;
  emit('update:in', detail);
  open.value = false;
}
</script>

<template>
  <div>
    <Input
      readonly
      :value="inNo"
      :disabled="disabled"
      @click="() => !disabled && (open = true)"
    >
      <template #addonAfter>
        <div>
          <IconifyIcon
            class="h-full w-6 cursor-pointer"
            icon="ant-design:setting-outlined"
            :style="{ cursor: disabled ? 'not-allowed' : 'pointer' }"
            @click="() => !disabled && (open = true)"
          />
        </div>
      </template>
    </Input>
    <Modal
      v-model:open="open"
      title="选择原采购入库单"
      width="80%"
      @cancel.stop="open = false"
      @ok.stop="handleOk"
    >
      <Grid table-title="采购入库单列表(仅展示可退货)" />
    </Modal>
  </div>
</template>
