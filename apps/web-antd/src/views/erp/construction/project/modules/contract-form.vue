<script lang="ts" setup>
import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import {
  createContract,
  getContract,
  updateContract,
} from '#/api/erp/construction/project';
import { $t } from '#/locales';

import { fromPercentValue, toDateString, toPercentValue } from '../constants';
import { useContractFormSchema } from './contract-data';

interface ContractFormData {
  projectId: number;
  contract?: ErpConstructionProjectApi.Contract;
}

const emit = defineEmits(['success']);
const formData = ref<ErpConstructionProjectApi.Contract>();
const projectId = ref<number>();
const partyType = ref('CUSTOMER');
const initializing = ref(false);

const getTitle = computed(() => {
  return formData.value?.id
    ? $t('ui.actionTitle.edit', ['合同'])
    : $t('ui.actionTitle.create', ['合同']);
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
  schema: useContractFormSchema(projectId, partyType),
  showDefaultActions: false,
  handleValuesChange: (values, changedFields) => {
    if (initializing.value) {
      return;
    }
    if (changedFields.includes('partyType')) {
      partyType.value = values.partyType ?? 'CUSTOMER';
      formApi.setValues({ partyId: undefined });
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
        (await formApi.getValues()) as ErpConstructionProjectApi.Contract;
      const data: ErpConstructionProjectApi.Contract = {
        ...values,
        projectId: projectId.value as number,
        retentionRate: fromPercentValue(values.retentionRate) ?? 0,
        advanceRate: fromPercentValue(values.advanceRate),
        invoiceRequired: Boolean(values.invoiceRequired),
      };
      await (formData.value?.id ? updateContract(data) : createContract(data));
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
      projectId.value = undefined;
      partyType.value = 'CUSTOMER';
      return;
    }
    const data = modalApi.getData() as ContractFormData;
    projectId.value = data?.projectId;
    partyType.value = data?.contract?.partyType ?? 'CUSTOMER';
    if (!data?.contract?.id) {
      await formApi.reset();
      return;
    }
    modalApi.lock();
    try {
      formData.value = await getContract(data.contract.id);
      initializing.value = true;
      await formApi.setValues({
        ...formData.value,
        retentionRate: toPercentValue(formData.value.retentionRate),
        advanceRate: toPercentValue(formData.value.advanceRate),
        // 后端 LocalDate 为数组，DatePicker 需要 YYYY-MM-DD 字符串
        signDate: toDateString(formData.value.signDate),
        startDate: toDateString(formData.value.startDate),
        endDate: toDateString(formData.value.endDate),
      });
      partyType.value = formData.value.partyType;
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
