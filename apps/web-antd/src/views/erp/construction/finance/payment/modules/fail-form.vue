<script lang="ts" setup>
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import { failPaymentItem } from '#/api/erp/construction/finance';

import { formatMoney } from '../../constants';

const emit = defineEmits(['success']);
const item = ref<ErpConstructionFinanceApi.PaymentItem>();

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
      fieldName: 'failReason',
      label: '失败原因',
      component: 'Textarea',
      componentProps: {
        placeholder: '请输入失败原因',
        rows: 3,
      },
      rules: 'required',
    },
  ],
  showDefaultActions: false,
});

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid || !item.value?.id) {
      return;
    }
    const values = await formApi.getValues();
    modalApi.lock();
    try {
      await failPaymentItem({
        itemId: item.value.id,
        failReason: values.failReason,
      });
      await modalApi.close();
      emit('success');
      message.success('已标记失败并回滚源单');
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      item.value = undefined;
      return;
    }
    item.value = modalApi.getData() as ErpConstructionFinanceApi.PaymentItem;
    await formApi.reset();
  },
});
</script>

<template>
  <Modal
    :title="
      item ? `标记付款明细失败 - ${formatMoney(item.amount)}` : '标记失败'
    "
    class="w-1/2"
  >
    <Form class="mx-3" />
  </Modal>
</template>
