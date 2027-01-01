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
  wrapperClass: 'grid-cols-1',
  layout: 'horizontal',
  schema: useGenerateFormSchema(),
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
      const data: ErpConstructionLaborApi.PayrollGenerateReq = {
        periodYm: values.periodYm,
        scopeType: 'ALL',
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
  },
});
</script>

<template>
  <Modal title="生成月度合并工资单" class="w-[480px]">
    <div
      class="mx-4 mb-3 rounded-md bg-muted/40 px-3 py-2 text-xs text-muted-foreground"
    >
      系统将自动汇总当月全部已确认未入单记工、在职固定月薪人员（归入「公司（公共费用）」）以及已审批未归集的随薪报销，生成唯一的公司月度合并工资单（每人一行）。
    </div>
    <Form class="mx-4" />
  </Modal>
</template>
