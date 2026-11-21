<script lang="ts" setup>
import type { ErpStockMaterialItemApi } from '#/api/erp/stock/material-item';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import {
  createMaterialItem,
  getMaterialItem,
  updateMaterialItem,
} from '#/api/erp/stock/material-item';
import { $t } from '#/locales';

import { useFormSchema } from '../data';

const emit = defineEmits(['success']);
const formData = ref<ErpStockMaterialItemApi.MaterialItem>();
const initializing = ref(false);

const getTitle = computed(() => {
  return formData.value?.id
    ? $t('ui.actionTitle.edit', ['材料清单'])
    : $t('ui.actionTitle.create', ['材料清单']);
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
  schema: useFormSchema(),
  showDefaultActions: false,
  handleValuesChange: (_values, changedFields) => {
    if (initializing.value) {
      return;
    }
    // 项目变更后，合同回到项目级（0）
    if (changedFields.includes('projectId')) {
      void formApi.setValues({ contractId: 0 });
    }
  },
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
        (await formApi.getValues()) as ErpStockMaterialItemApi.MaterialItemSaveReq;
      const data: ErpStockMaterialItemApi.MaterialItemSaveReq = {
        id: formData.value?.id,
        projectId: values.projectId,
        contractId: values.contractId ?? 0,
        itemCode: values.itemCode,
        itemName: values.itemName,
        spec: values.spec,
        material: values.material,
        unit: values.unit,
        status: values.status ?? 0,
        remark: values.remark,
      };
      if (formData.value?.id) {
        await updateMaterialItem(data);
      } else {
        delete data.id;
        await createMaterialItem(data);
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
    const data = modalApi.getData() as { id?: number };
    if (!data?.id) {
      formData.value = undefined;
      initializing.value = true;
      try {
        await formApi.reset();
      } finally {
        initializing.value = false;
      }
      return;
    }
    modalApi.lock();
    try {
      formData.value = await getMaterialItem(data.id);
      initializing.value = true;
      try {
        await formApi.reset();
        await formApi.setValues(formData.value, false);
      } finally {
        initializing.value = false;
      }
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
