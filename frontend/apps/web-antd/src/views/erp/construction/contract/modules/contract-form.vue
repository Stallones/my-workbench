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

import {
  fromPercentValue,
  toDateString,
  toPercentValue,
} from '../../project/constants';
import { useContractFormSchema } from './contract-data';

interface ContractFormData {
  projectId?: number;
  contract?: ErpConstructionProjectApi.Contract;
}

const emit = defineEmits(['success']);
const formData = ref<ErpConstructionProjectApi.Contract>();
const projectId = ref<number>();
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
  schema: useContractFormSchema(projectId),
  showDefaultActions: false,
  handleValuesChange: (values, changedFields) => {
    if (initializing.value) {
      return;
    }
    if (changedFields.includes('projectId')) {
      projectId.value = values.projectId;
      formApi.setValues({ parentContractId: undefined });
    }
    // 仅采购/机械租赁合同保留供应商，切换合同类型时清空旧的相对方
    if (
      changedFields.includes('contractType') &&
      values.contractType !== 'SUPPLIER' &&
      values.contractType !== 'LEASE'
    ) {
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
        projectId: values.projectId as number,
        retentionRate: fromPercentValue(values.retentionRate) ?? 0,
        advanceRate: fromPercentValue(values.advanceRate),
        invoiceRequired: Boolean(values.invoiceRequired),
      };
      // 相对方由合同类型决定：
      // 业主/补充合同甲方即本项目主体，分包无相对方；采购/机械租赁合同携带供应商
      if (
        values.contractType === 'SUPPLIER' ||
        values.contractType === 'LEASE'
      ) {
        data.partyType = 'SUPPLIER';
        data.partyId = values.partyId;
      } else if (values.contractType === 'SUBCONTRACT') {
        data.partyType = 'OTHER';
        data.partyId = undefined;
      } else {
        data.partyType = undefined;
        data.partyId = undefined;
      }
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
      return;
    }
    const data = modalApi.getData() as ContractFormData | undefined;
    projectId.value = data?.projectId;
    if (!data?.contract?.id) {
      initializing.value = true;
      await formApi.reset();
      if (data?.projectId) {
        await formApi.setValues({ projectId: data.projectId });
      }
      initializing.value = false;
      return;
    }
    modalApi.lock();
    try {
      formData.value = await getContract(data.contract.id);
      projectId.value = formData.value.projectId;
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
