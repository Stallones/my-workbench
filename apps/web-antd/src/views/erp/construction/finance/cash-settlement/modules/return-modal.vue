<script lang="ts" setup>
import type { CashSettlementRow } from '../data';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Alert, message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import {
  returnOwnerReceipt,
  returnPayment,
} from '#/api/erp/construction/finance';

import { formatMoney } from '../../constants';
import {
  getCashAmount,
  getCashBizTypeLabel,
  getCashDirectionLabel,
} from '../data';

const emit = defineEmits<{
  success: [];
}>();

const row = ref<CashSettlementRow>();

const modalTitle = computed(() => {
  if (row.value?.direction === 'RECEIPT') {
    return row.value?.no ? `退回收款 - ${row.value.no}` : '退回收款';
  }
  return row.value?.no ? `退回付款 - ${row.value.no}` : '退回付款';
});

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
        placeholder: '请填写退回原因，便于业务端修改后重新推送',
      },
      rules: 'required',
    },
  ],
  showDefaultActions: false,
});

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const current = row.value;
    if (!current?.id || !current.direction) {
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
      const payload = {
        id: current.id,
        returnReason,
      };
      await (current.direction === 'RECEIPT'
        ? returnOwnerReceipt(payload)
        : returnPayment(payload));
      await modalApi.close();
      emit('success');
      message.success('已退回，业务端可修改后重新推送');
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
    const data = modalApi.getData() as CashSettlementRow | undefined;
    if (!data?.id || !data.direction) {
      return;
    }
    row.value = data;
    await formApi.reset();
  },
});

/** 提取后端业务提示，避免只显示通用 HTTP 文案 */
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
        message="退回后单据将置为已退回，业务端需修改后重新推送；已退回单据不能再确认过账。"
      />
      <div
        v-if="row"
        class="grid grid-cols-2 gap-x-4 gap-y-2 rounded-md border border-border bg-muted/40 p-3 text-sm"
      >
        <div>
          <span class="text-muted-foreground">方向：</span>
          {{ getCashDirectionLabel(row.direction) }}
        </div>
        <div>
          <span class="text-muted-foreground">业务类型：</span>
          {{ getCashBizTypeLabel(row) }}
        </div>
        <div>
          <span class="text-muted-foreground">项目：</span>
          {{ row.projectName || '-' }}
        </div>
        <div>
          <span class="text-muted-foreground">金额：</span>
          <span class="font-semibold">{{
            formatMoney(getCashAmount(row))
          }}</span>
        </div>
      </div>
      <Form />
    </div>
  </Modal>
</template>
