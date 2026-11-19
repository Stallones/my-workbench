<script lang="ts" setup>
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import { createPayroll } from '#/api/erp/construction/labor';
import { $t } from '#/locales';

import { useGenerateFormSchema } from '../data';

const emit = defineEmits(['success']);

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 100,
  },
  wrapperClass: 'grid-cols-2',
  layout: 'horizontal',
  schema: useGenerateFormSchema(),
  showDefaultActions: false,
  handleValuesChange: (_values, changedFields) => {
    if (changedFields.includes('scopeType')) {
      formApi.setValues({ scopeId: undefined });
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
      const data: ErpConstructionLaborApi.PayrollGenerateReq = {
        periodYm: values.periodYm,
        scopeType: values.scopeType,
        scopeId: values.scopeType === 'ALL' ? undefined : values.scopeId,
        taxEnabled: Boolean(values.taxEnabled),
        remark: values.remark,
      };
      await createPayroll(data);
      await modalApi.close();
      emit('success');
      message.success($t('ui.actionMessage.operationSuccess'));
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      return;
    }
    await formApi.reset();
  },
});
</script>

<template>
  <Modal title="生成工资" class="w-1/2">
    <Form class="mx-4" />
  </Modal>
</template>
