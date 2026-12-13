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
  existingWarehouseIds?: number[];
  hasDefault?: boolean;
}

const emit = defineEmits(['success']);
const projectId = ref<number>();

function useFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'warehouseId',
      label: '现场仓',
      component: 'Select',
      rules: 'required',
      componentProps: {
        allowClear: true,
        showSearch: true,
        optionFilterProp: 'label',
        options: [],
        placeholder: '请选择待关联的仓库',
      },
    },
    {
      fieldName: 'isDefault',
      label: '默认现场仓',
      component: 'Switch',
      defaultValue: false,
    },
    {
      fieldName: 'remark',
      label: '备注',
      component: 'Textarea',
      componentProps: {
        placeholder: '请输入备注',
        rows: 3,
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
  layout: 'horizontal',
  schema: useFormSchema(),
  showDefaultActions: false,
});

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid || !projectId.value) {
      return;
    }
    modalApi.lock();
    try {
      const values = (await formApi.getValues()) as Partial<
        ErpConstructionProjectApi.ProjectWarehouse
      >;
      await createProjectWarehouse({
        projectId: projectId.value,
        warehouseId: Number(values.warehouseId),
        isDefault: Boolean(values.isDefault),
        remark: values.remark,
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
    await formApi.resetForm();
    const existingSet = new Set(data?.existingWarehouseIds ?? []);
    modalApi.lock();
    try {
      const warehouses = await getWarehouseSimpleList().catch(() => []);
      const options = warehouses.flatMap((w) =>
        w.id === undefined || existingSet.has(w.id)
          ? []
          : [{ label: w.name, value: w.id }],
      );
      formApi.updateSchema([
        {
          fieldName: 'warehouseId',
          componentProps: {
            allowClear: true,
            showSearch: true,
            optionFilterProp: 'label',
            options,
            placeholder:
              options.length > 0
                ? '请选择待关联的仓库'
                : '暂无可选仓库，请先到仓库信息中新增',
          },
        },
      ]);
      await formApi.setValues({
        isDefault: !data?.hasDefault,
      });
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal title="关联现场仓" class="w-1/2 max-w-[560px]">
    <Form class="mx-4" />
  </Modal>
</template>
