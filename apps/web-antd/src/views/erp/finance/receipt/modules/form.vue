<script lang="ts" setup>
import type { ErpFinanceReceiptApi } from '#/api/erp/finance/receipt';

import { ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { useVbenForm } from '#/adapter/form';
import { getFinanceReceipt } from '#/api/erp/finance/receipt';

import { useFormSchema } from '../data';
import ItemForm from './item-form.vue';

const formData = ref<Partial<ErpFinanceReceiptApi.FinanceReceipt>>({});

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 120,
  },
  wrapperClass: 'grid-cols-3',
  layout: 'vertical',
  schema: useFormSchema(),
  showDefaultActions: false,
});

/** 历史收款单只读详情 */
const [Modal, modalApi] = useVbenModal({
  showConfirmButton: false,
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      formData.value = {};
      return;
    }
    const data = modalApi.getData() as { id?: number };
    if (!data?.id) {
      return;
    }
    modalApi.lock();
    try {
      formData.value = await getFinanceReceipt(data.id);
      await formApi.setValues(formData.value, false);
      formApi.setDisabled(true);
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal title="收款单详情（历史只读）" class="w-3/4">
    <Form class="mx-3">
      <template #items>
        <ItemForm :items="formData?.items" class="w-full" />
      </template>
    </Form>
  </Modal>
</template>
