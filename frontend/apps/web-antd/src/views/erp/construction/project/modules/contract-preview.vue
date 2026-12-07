<script lang="ts" setup>
import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { getContract } from '#/api/erp/construction/project';

import ContractFilePreview from './contract-file-preview.vue';

const contract = ref<ErpConstructionProjectApi.Contract>();

const getTitle = computed(() =>
  contract.value?.name ? `合同预览 - ${contract.value.name}` : '合同预览',
);

const [Modal, modalApi] = useVbenModal({
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      contract.value = undefined;
      return;
    }
    const data = modalApi.getData() as ErpConstructionProjectApi.Contract;
    if (!data?.id) {
      return;
    }
    modalApi.lock();
    try {
      contract.value = await getContract(data.id);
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
    <div v-if="contract">
      <ContractFilePreview :contract-id="contract.id" :url="contract.fileUrl" />
    </div>
  </Modal>
</template>
