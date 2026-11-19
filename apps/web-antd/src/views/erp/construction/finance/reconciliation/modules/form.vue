<script lang="ts" setup>
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenForm } from '#/adapter/form';
import {
  createReconciliation,
  getReconciliation,
  updateReconciliation,
} from '#/api/erp/construction/owner-finance';
import { $t } from '#/locales';

import { toDateString } from '../../owner-constants';
import { useReconciliationFormSchema } from '../data';

interface ReconciliationFormData {
  id?: number;
}

const emit = defineEmits(['success']);
const reconciliation = ref<ErpConstructionOwnerFinanceApi.Reconciliation>();
const initializing = ref(false);

const getTitle = computed(() => {
  return reconciliation.value?.id
    ? $t('ui.actionTitle.edit', ['对账单'])
    : $t('ui.actionTitle.create', ['对账单']);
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
  schema: useReconciliationFormSchema(),
  showDefaultActions: false,
  handleValuesChange: (_values, changedFields) => {
    if (initializing.value) {
      return;
    }
    if (changedFields.includes('projectId')) {
      formApi.setValues({ contractId: undefined });
    }
  },
});

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    const values = await formApi.getValues();
    if (values.periodStart > values.periodEnd) {
      message.error('期间开始不能晚于期间结束');
      return;
    }
    modalApi.lock();
    try {
      const data: ErpConstructionOwnerFinanceApi.ReconciliationSaveReq = {
        projectId: values.projectId,
        contractId: values.contractId,
        periodStart: values.periodStart,
        periodEnd: values.periodEnd,
        remark: values.remark,
      };
      if (reconciliation.value?.id) {
        data.id = reconciliation.value.id;
        await updateReconciliation(data);
      } else {
        await createReconciliation(data);
      }
      await modalApi.close();
      emit('success');
      message.success(
        reconciliation.value?.id
          ? $t('ui.actionMessage.operationSuccess')
          : '创建成功，请点击「生成明细」拉取对账数据',
      );
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      reconciliation.value = undefined;
      return;
    }
    const data = (modalApi.getData() as ReconciliationFormData) ?? {};
    if (!data.id) {
      reconciliation.value = undefined;
      initializing.value = true;
      try {
        await formApi.reset();
        await formApi.setValues({
          periodStart: dayjs().startOf('month').format('YYYY-MM-DD'),
          periodEnd: dayjs().endOf('month').format('YYYY-MM-DD'),
        });
      } finally {
        initializing.value = false;
      }
      return;
    }
    modalApi.lock();
    try {
      reconciliation.value = await getReconciliation(data.id);
      initializing.value = true;
      await formApi.reset();
      await formApi.setValues({
        id: reconciliation.value.id,
        projectId: reconciliation.value.projectId,
        contractId: reconciliation.value.contractId,
        periodStart: toDateString(reconciliation.value.periodStart),
        periodEnd: toDateString(reconciliation.value.periodEnd),
        remark: reconciliation.value.remark,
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
