<script lang="ts" setup>
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import { createLoan, getLoan, updateLoan } from '#/api/erp/construction/labor';
import { $t } from '#/locales';

import { toDateString } from '../../constants';
import { useFormSchema } from '../data';

const emit = defineEmits(['success']);
const formData = ref<ErpConstructionLaborApi.Loan>();
const initializing = ref(false);

const getTitle = computed(() => {
  return formData.value?.id
    ? $t('ui.actionTitle.edit', ['借支'])
    : $t('ui.actionTitle.create', ['借支']);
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
  handleValuesChange: (_values, changedFields) => {
    if (initializing.value) {
      return;
    }
    if (changedFields.includes('borrowerType')) {
      formApi.setValues({ borrowerId: undefined });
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
        (await formApi.getValues()) as ErpConstructionLaborApi.Loan;
      const data: ErpConstructionLaborApi.Loan = {
        borrowerType: values.borrowerType,
        borrowerId: values.borrowerType === 'OTHER' ? null : values.borrowerId,
        projectId: values.projectId,
        loanDate: values.loanDate,
        amount: values.amount,
        remark: values.remark,
      };
      if (formData.value?.id) {
        data.id = formData.value.id;
        await updateLoan(data);
      } else {
        await createLoan(data);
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
    const data = modalApi.getData() as ErpConstructionLaborApi.Loan;
    if (!data || !data.id) {
      await formApi.reset();
      return;
    }
    modalApi.lock();
    try {
      formData.value = await getLoan(data.id);
      initializing.value = true;
      await formApi.setValues({
        ...formData.value,
        // 后端 LocalDate 为数组，DatePicker 需要 YYYY-MM-DD 字符串
        loanDate: toDateString(formData.value.loanDate),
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
