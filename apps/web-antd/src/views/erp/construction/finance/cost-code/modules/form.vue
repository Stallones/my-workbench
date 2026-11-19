<script lang="ts" setup>
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import {
  createCostCode,
  getCostCode,
  updateCostCode,
} from '#/api/erp/construction/finance';
import { $t } from '#/locales';

import { useFormSchema } from '../data';

const emit = defineEmits(['success']);
const formData = ref<ErpConstructionFinanceApi.CostCode>();

const getTitle = computed(() => {
  return formData.value?.id
    ? $t('ui.actionTitle.edit', ['成本科目'])
    : $t('ui.actionTitle.create', ['成本科目']);
});

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 100,
  },
  wrapperClass: 'grid-cols-2',
  layout: 'horizontal',
  schema: useFormSchema(() => formData.value?.id),
  showDefaultActions: false,
});

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    modalApi.lock();
    try {
      const values =
        (await formApi.getValues()) as ErpConstructionFinanceApi.CostCode;
      const data: ErpConstructionFinanceApi.CostCode = {
        id: formData.value?.id,
        parentId: values.parentId ?? 0,
        code: values.code,
        name: values.name,
        costType: values.costType,
        status: values.status,
        sort: values.sort ?? 0,
        remark: values.remark,
      };
      if (formData.value?.id) {
        await updateCostCode(data);
      } else {
        delete data.id;
        await createCostCode(data);
      }
      await modalApi.close();
      emit('success');
      message.success($t('ui.actionMessage.operationSuccess'));
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      formData.value = undefined;
      return;
    }
    const data = modalApi.getData() as ErpConstructionFinanceApi.CostCode;
    if (!data?.id) {
      formData.value = undefined;
      await formApi.reset();
      return;
    }
    modalApi.lock();
    try {
      formData.value = await getCostCode(data.id);
      await formApi.setValues(formData.value);
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal :title="getTitle" class="w-1/2">
    <Form class="mx-4" />
  </Modal>
</template>
