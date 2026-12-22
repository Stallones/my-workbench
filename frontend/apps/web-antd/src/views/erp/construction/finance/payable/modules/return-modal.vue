<script lang="ts" setup>
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Alert, message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import { returnPayable } from '#/api/erp/construction/finance';

import { formatMoney } from '../../constants';
import { getPayableSourceTypeLabel } from '../../payment-helpers';

const emit = defineEmits<{
  success: [];
}>();

const row = ref<ErpConstructionFinanceApi.Payable>();

const sourceLabel = computed(() =>
  row.value
    ? row.value.sourceTypeName ||
      getPayableSourceTypeLabel(row.value.sourceType)
    : '-',
);

const modalTitle = computed(() =>
  row.value?.sourceNo ? `退回源单 - ${row.value.sourceNo}` : '退回源单',
);

const alertMessage = computed(() => {
  switch (row.value?.sourceType) {
    case 'MACHINE_SETTLEMENT': {
      return '退回后将作废该历史机械月结单、反冲项目成本，并释放所含台班回待结算池。';
    }
    case 'MEAL_SETTLEMENT': {
      return '退回后将解散该餐费汇总单、移出应付台账、反冲项目成本，并释放所含餐费记录回草稿。';
    }
    case 'PURCHASE_IN': {
      return '退回后将移出应付台账、反冲入库库存/成本与同步发票，单据回到「待入库」状态供重新入库或退回采购订单。';
    }
    case 'PURCHASE_RETURN': {
      return '退回后将移出应付台账、反冲退货库存与成本，单据回到草稿状态供修改后重新审批。';
    }
    default: {
      return '退回后将移出应付台账，源单回到草稿状态供业务端修改后重新提交。';
    }
  }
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
    if (!current?.sourceType || !current.sourceId) {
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
      await returnPayable({
        sourceType: current.sourceType,
        sourceId: current.sourceId,
        returnReason,
      });
      await modalApi.close();
      emit('success');
      message.success('已退回源单，业务端可修改后重新提交');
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
      | ErpConstructionFinanceApi.Payable
      | undefined;
    if (!data?.sourceType || !data.sourceId) {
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
      <Alert type="warning" show-icon :message="alertMessage" />
      <div
        v-if="row"
        class="grid grid-cols-2 gap-x-4 gap-y-2 rounded-md border border-border bg-muted/40 p-3 text-sm"
      >
        <div>
          <span class="text-muted-foreground">来源类型：</span>
          {{ sourceLabel }}
        </div>
        <div>
          <span class="text-muted-foreground">来源单号：</span>
          {{ row.sourceNo || '-' }}
        </div>
        <div>
          <span class="text-muted-foreground">项目：</span>
          {{ row.projectName || '-' }}
        </div>
        <div>
          <span class="text-muted-foreground">收款方：</span>
          {{ row.payeeName || '-' }}
        </div>
        <div class="col-span-2">
          <span class="text-muted-foreground">应付总额：</span>
          <span class="font-semibold">{{ formatMoney(row.totalAmount) }}</span>
        </div>
      </div>
      <Form />
    </div>
  </Modal>
</template>
