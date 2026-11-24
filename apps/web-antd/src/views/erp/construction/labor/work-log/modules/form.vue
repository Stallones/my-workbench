<script lang="ts" setup>
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import {
  createWorkLog,
  getWorkLog,
  updateWorkLog,
} from '#/api/erp/construction/labor';
import { $t } from '#/locales';
import { applyDefaultProjectToForm } from '#/views/erp/construction/shared/use-default-project';

import { toDateString } from '../../constants';
import { useFormSchema } from '../data';
import WorkLogItemGrid from './item-grid.vue';

const emit = defineEmits(['success']);
const formData = ref<ErpConstructionLaborApi.WorkLog>();
const itemGridRef = ref<InstanceType<typeof WorkLogItemGrid>>();

const getTitle = computed(() => {
  return formData.value?.id
    ? $t('ui.actionTitle.edit', ['记工单'])
    : $t('ui.actionTitle.create', ['记工单']);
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
  schema: useFormSchema(),
  showDefaultActions: false,
});

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    try {
      itemGridRef.value?.validate();
    } catch (error: any) {
      message.error(error.message || '记工明细校验失败');
      return;
    }
    modalApi.lock();
    try {
      const values = await formApi.getValues();
      const data: ErpConstructionLaborApi.WorkLog = {
        projectId: values.projectId,
        workDate: values.workDate,
        weather: values.weather,
        remark: values.remark,
        items: itemGridRef.value?.getItems() ?? [],
      };
      if (formData.value?.id) {
        data.id = formData.value.id;
        await updateWorkLog(data);
      } else {
        await createWorkLog(data);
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
    const data = modalApi.getData() as ErpConstructionLaborApi.WorkLog;
    if (!data || !data.id) {
      formData.value = undefined;
      await formApi.reset();
      await applyDefaultProjectToForm(formApi);
      return;
    }
    modalApi.lock();
    try {
      formData.value = await getWorkLog(data.id);
      await formApi.setValues({
        ...formData.value,
        // 后端 LocalDate 为数组，DatePicker 需要 YYYY-MM-DD 字符串
        workDate: toDateString(formData.value.workDate),
      });
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal :title="getTitle" class="w-3/4">
    <Form class="mx-3">
      <template #items>
        <WorkLogItemGrid ref="itemGridRef" :items="formData?.items" />
      </template>
    </Form>
  </Modal>
</template>
