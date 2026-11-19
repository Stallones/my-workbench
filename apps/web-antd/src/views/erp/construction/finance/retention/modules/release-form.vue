<script lang="ts" setup>
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenForm } from '#/adapter/form';
import {
  createRetentionRelease,
  getRetentionRelease,
  updateRetentionRelease,
} from '#/api/erp/construction/owner-finance';
import { $t } from '#/locales';

import { toDateString } from '../../owner-constants';
import { useReleaseFormSchema } from '../data';

interface ReleaseFormData {
  id?: number;
  retentionId?: number;
}

const emit = defineEmits(['success']);
const releaseRow = ref<ErpConstructionOwnerFinanceApi.RetentionRelease>();
const initializing = ref(false);

const getTitle = computed(() => {
  return releaseRow.value?.id ? '编辑质保金释放' : '新增质保金释放';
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
  schema: useReleaseFormSchema(),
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
      const data: ErpConstructionOwnerFinanceApi.RetentionReleaseSaveReq = {
        retentionId: values.retentionId,
        releaseDate: values.releaseDate,
        releaseType: values.releaseType,
        amount: Number(values.amount ?? 0),
        remark: values.remark,
      };
      if (releaseRow.value?.id) {
        data.id = releaseRow.value.id;
        await updateRetentionRelease(data);
      } else {
        await createRetentionRelease(data);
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
      releaseRow.value = undefined;
      return;
    }
    const data = (modalApi.getData() as ReleaseFormData) ?? {};
    if (!data.id) {
      releaseRow.value = undefined;
      initializing.value = true;
      try {
        await formApi.reset();
        await formApi.setValues({
          retentionId: data.retentionId,
          releaseDate: dayjs().format('YYYY-MM-DD'),
          releaseType: 'PARTIAL',
          amount: 0,
        });
      } finally {
        initializing.value = false;
      }
      return;
    }
    modalApi.lock();
    try {
      releaseRow.value = await getRetentionRelease(data.id);
      initializing.value = true;
      await formApi.reset();
      await formApi.setValues({
        id: releaseRow.value.id,
        retentionId: releaseRow.value.retentionId,
        releaseDate: toDateString(releaseRow.value.releaseDate),
        releaseType: releaseRow.value.releaseType,
        amount: Number(releaseRow.value.amount ?? 0),
        remark: releaseRow.value.remark,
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
