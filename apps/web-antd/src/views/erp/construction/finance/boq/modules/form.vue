<script lang="ts" setup>
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import {
  createBoqItem,
  getBoqItem,
  updateBoqItem,
} from '#/api/erp/construction/owner-finance';
import { $t } from '#/locales';

import { useBoqFormSchema } from '../data';

interface BoqFormData {
  id?: number;
}

const emit = defineEmits(['success']);
const boqItem = ref<ErpConstructionOwnerFinanceApi.BoqItem>();
const initializing = ref(false);

const getTitle = computed(() => {
  return boqItem.value?.id
    ? $t('ui.actionTitle.edit', ['BOQ 清单项'])
    : $t('ui.actionTitle.create', ['BOQ 清单项']);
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
  schema: useBoqFormSchema(),
  showDefaultActions: false,
  handleValuesChange: (_values, changedFields) => {
    if (initializing.value) {
      return;
    }
    if (changedFields.includes('projectId')) {
      formApi.setValues({ contractId: undefined, parentId: undefined });
    }
    if (changedFields.includes('contractId')) {
      formApi.setValues({ parentId: undefined });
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
      const values = await formApi.getValues();
      const data: ErpConstructionOwnerFinanceApi.BoqItemSaveReq = {
        projectId: values.projectId,
        contractId: values.contractId,
        parentId: values.parentId ?? 0,
        itemCode: values.itemCode,
        itemName: values.itemName,
        wbsCode: values.wbsCode,
        unit: values.unit,
        quantity: Number(values.quantity ?? 0),
        unitPrice: Number(values.unitPrice ?? 0),
        status: values.status ?? 0,
        sort: values.sort ?? 0,
        remark: values.remark,
      };
      if (boqItem.value?.id) {
        data.id = boqItem.value.id;
        await updateBoqItem(data);
      } else {
        await createBoqItem(data);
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
      boqItem.value = undefined;
      initializing.value = false;
      return;
    }
    const data = (modalApi.getData() as BoqFormData) ?? {};
    if (!data.id) {
      boqItem.value = undefined;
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
      boqItem.value = await getBoqItem(data.id);
      initializing.value = true;
      await formApi.setValues({
        ...boqItem.value,
        parentId: boqItem.value.parentId || undefined,
      });
    } finally {
      initializing.value = false;
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal :title="getTitle" class="w-2/3">
    <Form class="mx-4" />
  </Modal>
</template>
