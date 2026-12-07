<script lang="ts" setup>
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import {
  createWorkType,
  getWorkType,
  updateWorkType,
} from '#/api/erp/construction/labor';
import { $t } from '#/locales';

import { useWorkTypeFormSchema } from '../data';

const emit = defineEmits(['success']);
const formData = ref<ErpConstructionLaborApi.WorkType>();

const getTitle = computed(() => {
  return formData.value?.id
    ? $t('ui.actionTitle.edit', ['工种'])
    : $t('ui.actionTitle.create', ['工种']);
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
  schema: useWorkTypeFormSchema(),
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
      const data =
        (await formApi.getValues()) as ErpConstructionLaborApi.WorkType;
      await (formData.value?.id ? updateWorkType(data) : createWorkType(data));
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
    const data = modalApi.getData() as ErpConstructionLaborApi.WorkType;
    if (!data || !data.id) {
      await formApi.reset();
      return;
    }
    modalApi.lock();
    try {
      formData.value = await getWorkType(data.id);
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
