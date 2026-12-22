<script lang="ts" setup>
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Alert, message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import { returnReceivable } from '#/api/erp/construction/owner-finance';

import { formatMoney } from '../../owner-constants';

const emit = defineEmits<{
  success: [];
}>();

const row = ref<ErpConstructionOwnerFinanceApi.Receivable>();

const modalTitle = computed(() =>
  row.value?.no ? `退回源单 - ${row.value.no}` : '退回源单',
);

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 80,
  },
  wrapperClass: 'grid-cols-1',
  layout: 'horizontal',
  schema: [
    {
      fieldName: 'returnReason',
      label: '退回原因',
      component: 'Textarea',
      componentProps: {
        rows: 4,
        maxlength: 500,
        showCount: true,
        placeholder: '请填写退回原因，便于业务端修改后重新申报审定',
      },
      rules: 'required',
    },
  ],
  showDefaultActions: false,
});

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const current = row.value;
    if (!current?.id) {
      return;
    }
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    const values = await formApi.getValues();
    const returnReason = String(values.returnReason ?? '').trim();
    if (!returnReason) {
      message.warning('请填写退回原因');
      return;
    }
    modalApi.lock();
    try {
      await returnReceivable({
        id: current.id,
        returnReason,
      });
      await modalApi.close();
      emit('success');
      message.success('已退回来源计量单至草稿，并反冲对应应收与质保金');
    } catch (error: unknown) {
      message.error(getBackendErrorMessage(error, '退回失败'));
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      row.value = undefined;
      return;
    }
    const data = modalApi.getData() as
      | ErpConstructionOwnerFinanceApi.Receivable
      | undefined;
    if (!data?.id) {
      return;
    }
    row.value = data;
    await formApi.reset();
  },
});

/** 提取后端业务提示 */
function getBackendErrorMessage(error: unknown, fallback: string) {
  if (error && typeof error === 'object') {
    const responseData =
      'response' in error
        ? (error.response as { data?: Record<string, unknown> } | undefined)
            ?.data
        : undefined;
    const backendMessage =
      responseData?.msg ?? responseData?.message ?? responseData?.error;
    if (typeof backendMessage === 'string' && backendMessage) {
      return backendMessage;
    }
    if ('message' in error && typeof error.message === 'string') {
      return error.message;
    }
  }
  return fallback;
}
</script>

<template>
  <Modal :title="modalTitle" class="w-[560px]">
    <div class="space-y-3 px-4 pb-2">
      <Alert
        type="warning"
        show-icon
        message="退回后将删除该应收、反冲质保金与材料消耗，并将关联月度计量单退回草稿供业务端修改后重新申报。"
      />
      <div
        v-if="row"
        class="grid grid-cols-2 gap-x-4 gap-y-2 rounded-md border border-border bg-muted/40 p-3 text-sm"
      >
        <div>
          <span class="text-muted-foreground">应收单号：</span>
          {{ row.no || '-' }}
        </div>
        <div>
          <span class="text-muted-foreground">来源：</span>
          月度计量
        </div>
        <div>
          <span class="text-muted-foreground">项目：</span>
          {{ row.projectName || '-' }}
        </div>
        <div>
          <span class="text-muted-foreground">客户：</span>
          {{ row.customerName || '-' }}
        </div>
        <div class="col-span-2">
          <span class="text-muted-foreground">应收金额：</span>
          <span class="font-semibold">{{ formatMoney(row.amount) }}</span>
        </div>
      </div>
      <Form />
    </div>
  </Modal>
</template>
