<script lang="ts" setup>
import type { VbenFormSchema } from '#/adapter/form';
import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';
import { getDictOptions } from '@vben/hooks';

import { useVbenForm } from '#/adapter/form';
import { getContract } from '#/api/erp/construction/project';

import {
  ERP_PROJECT_DICT,
  formatMoney,
  formatPercent,
  toDateString,
} from '../../project/constants';
import ContractFilePreview from './contract-file-preview.vue';

const contract = ref<ErpConstructionProjectApi.Contract>();

const getTitle = computed(() =>
  contract.value?.name ? `合同详情 - ${contract.value.name}` : '合同详情',
);

/** 业主/补充合同：甲方即本项目主体 */
function isOwnerPartyContract(data: ErpConstructionProjectApi.Contract) {
  return data.contractType === 'OWNER' || data.contractType === 'SUPPLEMENT';
}

function getPartyTypeName(data: ErpConstructionProjectApi.Contract) {
  if (isOwnerPartyContract(data)) {
    return '甲方';
  }
  if (data.contractType === 'SUPPLIER' || data.contractType === 'LEASE') {
    return '供应商';
  }
  return '-';
}

function getPartyName(data: ErpConstructionProjectApi.Contract) {
  if (isOwnerPartyContract(data)) {
    return '甲方（本项目）';
  }
  if (data.contractType === 'SUPPLIER' || data.contractType === 'LEASE') {
    return data.partyName || '-';
  }
  return '-';
}

function useDetailSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'no',
      label: '合同编号',
      component: 'Input',
    },
    {
      fieldName: 'name',
      label: '合同名称',
      component: 'Input',
    },
    {
      fieldName: 'contractType',
      label: '合同类型',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_PROJECT_DICT.CONTRACT_TYPE),
      },
    },
    {
      fieldName: 'partyTypeName',
      label: '对方类型',
      component: 'Input',
    },
    {
      fieldName: 'partyNameText',
      label: '合同对方',
      component: 'Input',
    },
    {
      fieldName: 'contractAmountText',
      label: '合同金额',
      component: 'Input',
    },
    {
      fieldName: 'retentionRateText',
      label: '质保金比例',
      component: 'Input',
    },
    {
      fieldName: 'startDateText',
      label: '开始日期',
      component: 'Input',
    },
    {
      fieldName: 'endDateText',
      label: '结束日期',
      component: 'Input',
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_PROJECT_DICT.CONTRACT_STATUS, 'number'),
      },
    },
    {
      fieldName: 'remark',
      label: '备注',
      component: 'Textarea',
      formItemClass: 'col-span-2',
      componentProps: {
        rows: 2,
      },
    },
  ];
}

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 100,
  },
  wrapperClass: 'grid-cols-2',
  layout: 'horizontal',
  schema: useDetailSchema(),
  showDefaultActions: false,
});

const [Modal, modalApi] = useVbenModal({
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      contract.value = undefined;
      await formApi.reset();
      return;
    }
    const data = modalApi.getData() as ErpConstructionProjectApi.Contract;
    if (!data?.id) {
      return;
    }
    formApi.setDisabled(true);
    modalApi.lock();
    try {
      // 打开时取最新合同，保证展示与附件地址为最新
      contract.value = await getContract(data.id);
      await formApi.setValues({
        ...contract.value,
        partyTypeName: getPartyTypeName(contract.value),
        partyNameText: getPartyName(contract.value),
        contractAmountText: formatMoney(contract.value.contractAmount),
        retentionRateText: formatPercent(contract.value.retentionRate),
        startDateText: toDateString(contract.value.startDate) ?? '-',
        endDateText: toDateString(contract.value.endDate) ?? '-',
      });
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal
    :title="getTitle"
    class="w-3/4"
    :show-cancel-button="false"
    :show-confirm-button="false"
  >
    <Form class="mx-4" />
    <div v-if="contract" class="mx-4 mt-2">
      <div class="mb-2 font-medium">合同附件</div>
      <ContractFilePreview :contract-id="contract.id" :url="contract.fileUrl" />
    </div>
  </Modal>
</template>
