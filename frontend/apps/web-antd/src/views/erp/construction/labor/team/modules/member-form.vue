<script lang="ts" setup>
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import { createTeamMember } from '#/api/erp/construction/labor';
import { $t } from '#/locales';

import { useMemberFormSchema } from './member-data';

interface MemberFormData {
  teamId: number;
  teamName?: string;
}

const emit = defineEmits(['success']);
const teamId = ref<number>();

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 100,
  },
  wrapperClass: 'grid-cols-2',
  layout: 'horizontal',
  schema: useMemberFormSchema(),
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
      const values =
        (await formApi.getValues()) as ErpConstructionLaborApi.TeamMember;
      await createTeamMember({
        ...values,
        teamId: teamId.value as number,
        isLeader: Boolean(values.isLeader),
      });
      await modalApi.close();
      emit('success');
      message.success($t('ui.actionMessage.operationSuccess'));
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      teamId.value = undefined;
      return;
    }
    const data = modalApi.getData() as MemberFormData;
    teamId.value = data?.teamId;
    await formApi.reset();
  },
});
</script>

<template>
  <Modal title="新增班组成员" class="w-1/2">
    <Form class="mx-4" />
  </Modal>
</template>
