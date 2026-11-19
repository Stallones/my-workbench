<script lang="ts" setup>
import type { VbenFormSchema } from '#/adapter/form';
import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import { createProjectWarehouse } from '#/api/erp/construction/project';
import { getWarehouseSimpleList } from '#/api/erp/stock/warehouse';
import { $t } from '#/locales';

interface WarehouseFormData {
  projectId: number;
}

const emit = defineEmits(['success']);
const projectId = ref<number>();

function useFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'warehouseId',
      label: 'ERP 仓库',
      component: 'ApiSelect',
      componentProps: {
        api: getWarehouseSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择 ERP 仓库',
      },
      rules: 'required',
    },
    {
      fieldName: 'isDefault',
      label: '默认仓库',
      component: 'RadioGroup',
      componentProps: {
        options: [
          { label: '是', value: true },
          { label: '否', value: false },
        ],
        buttonStyle: 'solid',
        optionType: 'button',
      },
      defaultValue: false,
      rules: 'required',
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
        (await formApi.getValues()) as ErpConstructionProjectApi.ProjectWarehouse;
      await createProjectWarehouse({
        ...values,
        projectId: projectId.value as number,
        isDefault: Boolean(values.isDefault),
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
    const data = modalApi.getData() as WarehouseFormData;
    projectId.value = data?.projectId;
    await formApi.reset();
  },
});
</script>

<template>
  <Modal title="新增项目仓" class="w-1/3">
    <Form class="mx-4" />
  </Modal>
</template>
