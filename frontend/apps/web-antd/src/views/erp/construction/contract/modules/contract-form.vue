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
const editingContractType = ref<string>();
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
  schema: useContractFormSchema(projectId, editingContractType),
  showDefaultActions: false,
  handleValuesChange: (values, changedFields) => {
    if (initializing.value) {
      return;
    }
    if (changedFields.includes('projectId')) {
      projectId.value = values.projectId;
      formApi.setValues({ parentContractId: undefined });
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
      const rawTaxPercent = values.taxPercent as unknown;
      const isLegacyContract =
        values.contractType !== 'OWNER' &&
        values.contractType !== 'SUPPLEMENT';
      const data: ErpConstructionProjectApi.Contract = {
        id: values.id,
        no: values.no,
        projectId: values.projectId as number,
        parentContractId: values.parentContractId,
        name: values.name,
        contractType: values.contractType,
        employerName: values.employerName,
        contractorName: values.contractorName,
        signLocation: values.signLocation,
        contractAmount: values.contractAmount ?? 0,
        retentionRate: fromPercentValue(values.retentionRate) ?? 0,
        taxPercent:
          rawTaxPercent === '' ||
          rawTaxPercent === null ||
          rawTaxPercent === undefined
            ? undefined
            : Number(rawTaxPercent),
        signDate: values.signDate,
        startDate: values.startDate,
        endDate: values.endDate,
        status: values.status,
        paymentTerms: values.paymentTerms,
        fileUrl: values.fileUrl,
        remark: values.remark,
        // 历史采购/租赁/分包编辑时保留原相对方关联，避免触发后端 validateParty 失败
        partyType: isLegacyContract ? formData.value?.partyType : undefined,
        partyId: isLegacyContract ? formData.value?.partyId : undefined,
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
      editingContractType.value = undefined;
      return;
    }
    const data = modalApi.getData() as ContractFormData | undefined;
    projectId.value = data?.projectId;
    if (!data?.contract?.id) {
      editingContractType.value = undefined;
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
      editingContractType.value = formData.value.contractType;
      initializing.value = true;
      await formApi.setValues({
        ...formData.value,
        retentionRate: toPercentValue(formData.value.retentionRate),
        taxPercent: formData.value.taxPercent ?? undefined,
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
