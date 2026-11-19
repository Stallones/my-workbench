<script lang="ts" setup>
import type { VbenFormSchema } from '#/adapter/form';
import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import { createProjectDoc } from '#/api/erp/construction/project';
import { $t } from '#/locales';

interface ProjectDocFormData {
  projectId: number;
}

const emit = defineEmits(['success']);
const projectId = ref<number>();

function useFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'bizType',
      label: '单据类型',
      component: 'Input',
      componentProps: {
        placeholder: '如 PURCHASE_IN、SALE_OUT',
      },
      rules: 'required',
    },
    {
      fieldName: 'bizId',
      label: '单据编号',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 1,
        precision: 0,
        placeholder: '请输入 ERP 单据编号',
      },
      rules: 'required',
    },
    {
      fieldName: 'bizNo',
      label: '单据号',
      component: 'Input',
      componentProps: {
        placeholder: '请输入 ERP 单据号',
      },
    },
    {
      fieldName: 'remark',
      label: '备注',
      component: 'Textarea',
      componentProps: {
        placeholder: '请输入备注',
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
    labelWidth: 90,
  },
  wrapperClass: 'grid-cols-1',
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
    try {
      const values =
        (await formApi.getValues()) as ErpConstructionProjectApi.ProjectDoc;
      await createProjectDoc({
        ...values,
        projectId: projectId.value as number,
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
      projectId.value = undefined;
      return;
    }
    const data = modalApi.getData() as ProjectDocFormData;
    projectId.value = data?.projectId;
    await formApi.reset();
  },
});
</script>

<template>
  <Modal title="新增 ERP 单据关联" class="w-1/3">
    <Form class="mx-4" />
  </Modal>
</template>
