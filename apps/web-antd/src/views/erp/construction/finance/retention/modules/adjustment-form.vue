<script lang="ts" setup>
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenForm } from '#/adapter/form';
import {
  createRetentionAdjustment,
  getRetentionAdjustment,
  updateRetentionAdjustment,
} from '#/api/erp/construction/owner-finance';
import { $t } from '#/locales';

import { toDateString } from '../../owner-constants';
import { useAdjustmentFormSchema } from '../data';

interface AdjustmentFormData {
  id?: number;
  retentionId?: number;
}

const emit = defineEmits(['success']);
const adjustmentRow = ref<ErpConstructionOwnerFinanceApi.RetentionAdjustment>();
const initializing = ref(false);

const getTitle = computed(() => {
  return adjustmentRow.value?.id ? '编辑质保金调整' : '新增质保金调整';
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
  schema: useAdjustmentFormSchema(),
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
      const values = await formApi.getValues();
      const data: ErpConstructionOwnerFinanceApi.RetentionAdjustmentSaveReq = {
        retentionId: values.retentionId,
        adjustmentType: values.adjustmentType,
        adjustmentDate: values.adjustmentDate,
        amount: Number(values.amount ?? 0),
        reason: values.reason,
        remark: values.remark,
      };
      if (adjustmentRow.value?.id) {
        data.id = adjustmentRow.value.id;
        await updateRetentionAdjustment(data);
      } else {
        await createRetentionAdjustment(data);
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
      adjustmentRow.value = undefined;
      return;
    }
    const data = (modalApi.getData() as AdjustmentFormData) ?? {};
    if (!data.id) {
      adjustmentRow.value = undefined;
      initializing.value = true;
      try {
        await formApi.reset();
        await formApi.setValues({
          retentionId: data.retentionId,
          adjustmentType: 'MANUAL',
          adjustmentDate: dayjs().format('YYYY-MM-DD'),
          amount: 0,
        });
      } finally {
        initializing.value = false;
      }
      return;
    }
    modalApi.lock();
    try {
      adjustmentRow.value = await getRetentionAdjustment(data.id);
      initializing.value = true;
      await formApi.reset();
      await formApi.setValues({
        id: adjustmentRow.value.id,
        retentionId: adjustmentRow.value.retentionId,
        adjustmentType: adjustmentRow.value.adjustmentType,
        adjustmentDate: toDateString(adjustmentRow.value.adjustmentDate),
        amount: Number(adjustmentRow.value.amount ?? 0),
        reason: adjustmentRow.value.reason,
        remark: adjustmentRow.value.remark,
      });
    } finally {
      initializing.value = false;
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
