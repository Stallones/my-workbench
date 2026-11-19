<script lang="ts" setup>
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenForm } from '#/adapter/form';
import { saveRetentionRate } from '#/api/erp/construction/owner-finance';
import { $t } from '#/locales';

import { fromPercentValue, toPercentValue } from '../../owner-constants';
import { useRateFormSchema } from '../data';

interface RateFormData extends ErpConstructionOwnerFinanceApi.RetentionRate {
  id?: number;
}

const emit = defineEmits(['success']);
const rateRow = ref<RateFormData>();

const getTitle = computed(() => {
  return rateRow.value?.id ? '编辑当月比率' : '新增当月比率';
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
  schema: useRateFormSchema(),
  showDefaultActions: false,
});

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    const values = await formApi.getValues();
    modalApi.lock();
    try {
      await saveRetentionRate({
        id: rateRow.value?.id,
        periodYm: values.periodYm,
        rate: fromPercentValue(values.rate) ?? 0,
        status: values.status ?? 0,
        remark: values.remark,
      });
      await modalApi.close();
      emit('success');
      message.success($t('ui.actionMessage.operationSuccess'));
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      rateRow.value = undefined;
      return;
    }
    const data = (modalApi.getData() as RateFormData) ?? {};
    rateRow.value = data.id ? data : undefined;
    await formApi.reset();
    if (!data.id) {
      await formApi.setValues({
        periodYm: dayjs().format('YYYY-MM'),
        rate: 0,
        status: 0,
      });
      return;
    }
    await formApi.setValues({
      id: data.id,
      periodYm: data.periodYm,
      rate: toPercentValue(data.rate),
      status: data.status ?? 0,
      remark: data.remark,
    });
  },
});
</script>

<template>
  <Modal :title="getTitle" class="w-1/3">
    <Form class="mx-4" />
  </Modal>
</template>
