<script lang="ts" setup>
import type { ErpAiApi } from '#/api/erp/ai';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import {
  createModelConfig,
  getModelConfig,
  updateModelConfig,
} from '#/api/erp/ai';
import { $t } from '#/locales';

import { useFormSchema } from '../data';

const emit = defineEmits(['success']);
const formData = ref<ErpAiApi.ModelConfig>();

const getTitle = computed(() => {
  return formData.value?.id
    ? $t('ui.actionTitle.edit', ['模型配置'])
    : $t('ui.actionTitle.create', ['模型配置']);
});

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 110,
  },
  wrapperClass: 'grid-cols-2',
  layout: 'horizontal',
  schema: useFormSchema(),
  showDefaultActions: false,
});

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    const values = (await formApi.getValues()) as ErpAiApi.ModelConfigSaveReq;
    const payload: ErpAiApi.ModelConfigSaveReq = {
      id: formData.value?.id,
      name: String(values.name ?? '').trim(),
      provider: values.provider,
      baseUrl: String(values.baseUrl ?? '').trim(),
      modelId: String(values.modelId ?? '').trim(),
      apiKey: values.apiKey ? String(values.apiKey).trim() : '',
      isDefault: Boolean(values.isDefault),
      status: values.status ?? 0,
      remark: values.remark ? String(values.remark).trim() : '',
    };

    modalApi.lock();
    try {
      await (formData.value?.id
        ? updateModelConfig(payload)
        : createModelConfig(payload));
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
    const data = modalApi.getData() as undefined | { id?: number };
    if (!data?.id) {
      formData.value = undefined;
      await formApi.resetForm();
      return;
    }
    modalApi.lock();
    try {
      const detail = await getModelConfig(data.id);
      formData.value = detail;
      await formApi.setValues({
        ...detail,
        apiKey: detail.apiKeyMasked || '',
      });
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal :title="getTitle" class="w-3/5 max-w-3xl">
    <Form class="mx-2" />
  </Modal>
</template>
