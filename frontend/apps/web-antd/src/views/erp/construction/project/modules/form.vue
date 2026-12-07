<script lang="ts" setup>
import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import {
  createProject,
  getProject,
  updateProject,
} from '#/api/erp/construction/project';
import { $t } from '#/locales';

import { toDateString } from '../constants';
import { useFormSchema } from '../data';

const emit = defineEmits(['success']);
const formData = ref<ErpConstructionProjectApi.Project>();
const getTitle = computed(() => {
  return formData.value?.id
    ? $t('ui.actionTitle.edit', ['项目'])
    : $t('ui.actionTitle.create', ['项目']);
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
    modalApi.lock();
    // 提交表单
    const data =
      (await formApi.getValues()) as ErpConstructionProjectApi.Project;
    try {
      await (formData.value?.id ? updateProject(data) : createProject(data));
      // 关闭并提示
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
    // 加载数据
    const data = modalApi.getData() as ErpConstructionProjectApi.Project;
    if (!data || !data.id) {
      await formApi.reset();
      return;
    }
    modalApi.lock();
    try {
      formData.value = await getProject(data.id);
      // 设置到 values；后端 LocalDate 为数组，DatePicker 需要 YYYY-MM-DD 字符串
      await formApi.setValues({
        ...formData.value,
        startDate: toDateString(formData.value.startDate),
        endDate: toDateString(formData.value.endDate),
      });
    } finally {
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
