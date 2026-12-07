<script lang="ts" setup>
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import { createPayroll } from '#/api/erp/construction/labor';
import { $t } from '#/locales';
import { applyDefaultProjectToForm } from '#/views/erp/construction/shared/use-default-project';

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
  handleValuesChange: (values, changedFields) => {
    if (changedFields.includes('scopeType')) {
      void formApi.setValues({ scopeId: undefined }).then(() => {
        if (values.scopeType === 'PROJECT') {
          return applyDefaultProjectToForm(formApi, 'scopeId');
        }
        return undefined;
      });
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
        taxEnabled: false,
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
    const values = await formApi.getValues();
    if (values.scopeType === 'PROJECT') {
      await applyDefaultProjectToForm(formApi, 'scopeId');
    }
  },
});
</script>

<template>
  <Modal title="补录同步工资" class="w-1/2">
    <div
      class="mx-4 mb-2 rounded-md bg-muted/40 px-3 py-2 text-xs text-muted-foreground"
    >
      记工确认时已自动归集到当月项目草稿工资单。仅当需要从历史记工补录或手工重算时使用本入口。
    </div>
    <Form class="mx-4" />
  </Modal>
</template>
