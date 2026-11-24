<script lang="ts" setup>
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenForm } from '#/adapter/form';
import {
  createReceivable,
  getReceivable,
  updateReceivable,
} from '#/api/erp/construction/owner-finance';
import { $t } from '#/locales';
import { applyDefaultProjectToForm } from '#/views/erp/construction/shared/use-default-project';

import { toDateString } from '../../owner-constants';
import { useReceivableFormSchema } from '../data';

interface ReceivableFormData {
  id?: number;
}

const emit = defineEmits(['success']);
const receivable = ref<ErpConstructionOwnerFinanceApi.Receivable>();
const initializing = ref(false);
const isEdit = ref(false);
const amountEditable = ref(true);

const getTitle = computed(() => {
  return receivable.value?.id
    ? $t('ui.actionTitle.edit', ['应收'])
    : $t('ui.actionTitle.create', ['应收']);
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
  schema: useReceivableFormSchema({ isEdit, amountEditable }),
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
    modalApi.lock();
    try {
      const values = await formApi.getValues();
      const data: ErpConstructionOwnerFinanceApi.ReceivableSaveReq = {
        projectId: values.projectId,
        contractId: values.contractId,
        customerId: values.customerId,
        sourceType: values.sourceType,
        receivableDate: values.receivableDate,
        dueDate: values.dueDate,
        amount: Number(values.amount ?? 0),
        remark: values.remark,
      };
      if (receivable.value?.id) {
        data.id = receivable.value.id;
        await updateReceivable(data);
      } else {
        await createReceivable(data);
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
      receivable.value = undefined;
      isEdit.value = false;
      amountEditable.value = true;
      return;
    }
    const data = (modalApi.getData() as ReceivableFormData) ?? {};
    if (!data.id) {
      receivable.value = undefined;
      isEdit.value = false;
      amountEditable.value = true;
      initializing.value = true;
      try {
        await formApi.reset();
        await formApi.setValues({
          sourceType: 'SETTLEMENT',
          receivableDate: dayjs().format('YYYY-MM-DD'),
          dueDate: dayjs().add(30, 'day').format('YYYY-MM-DD'),
          amount: 0,
        });
        await applyDefaultProjectToForm(formApi);
      } finally {
        initializing.value = false;
      }
      return;
    }
    modalApi.lock();
    try {
      receivable.value = await getReceivable(data.id);
      isEdit.value = true;
      amountEditable.value = Number(receivable.value.receivedAmount ?? 0) === 0;
      initializing.value = true;
      await formApi.reset();
      await formApi.setValues({
        id: receivable.value.id,
        projectId: receivable.value.projectId,
        contractId: receivable.value.contractId,
        customerId: receivable.value.customerId,
        sourceType: receivable.value.sourceType,
        receivableDate: toDateString(receivable.value.receivableDate),
        dueDate: toDateString(receivable.value.dueDate),
        amount: Number(receivable.value.amount ?? 0),
        remark: receivable.value.remark,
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
