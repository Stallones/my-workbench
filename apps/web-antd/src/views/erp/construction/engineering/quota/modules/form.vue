<script lang="ts" setup>
import type { ErpConstructionEngineeringApi } from '#/api/erp/construction/engineering';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import {
  createEngQuota,
  getEngQuota,
  updateEngQuota,
} from '#/api/erp/construction/engineering';
import { $t } from '#/locales';

import { getErrorMessage, useFormSchema } from '../data';

const emit = defineEmits(['success']);
const quota = ref<ErpConstructionEngineeringApi.Quota>();
const initializing = ref(false);

const getTitle = computed(() =>
  quota.value?.id
    ? $t('ui.actionTitle.edit', ['定额清单'])
    : $t('ui.actionTitle.create', ['定额清单']),
);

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
  handleValuesChange: (_values, changedFields) => {
    if (initializing.value) {
      return;
    }
    if (changedFields.includes('projectId')) {
      void formApi.setValues({ contractId: undefined });
    }
  },
});

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    const values = (await formApi.getValues()) as Record<string, unknown>;
    const data: ErpConstructionEngineeringApi.QuotaSaveReq = {
      projectId: Number(values.projectId),
      contractId: Number(values.contractId),
      name: String(values.name ?? '').trim(),
      code: String(values.code ?? '').trim() || undefined,
      groupName: (values.groupName as string | undefined) || undefined,
      category: (values.category as string | undefined) || undefined,
      spec: (values.spec as string | undefined) || undefined,
      material: (values.material as string | undefined) || undefined,
      unit: (values.unit as string | undefined) || undefined,
      quantity: Number(values.quantity ?? 0),
      unitPrice: Number(values.unitPrice ?? 0),
      sort: Number(values.sort ?? 0),
      sourceDesc: (values.sourceDesc as string | undefined) || undefined,
      status: Number(values.status ?? 0),
      remark: (values.remark as string | undefined) || undefined,
    };
    if (quota.value?.id) {
      data.id = quota.value.id;
    }
    modalApi.lock();
    try {
      await (quota.value?.id ? updateEngQuota(data) : createEngQuota(data));
      await modalApi.close();
      emit('success');
      message.success($t('ui.actionMessage.operationSuccess'));
    } catch (error: unknown) {
      message.error(getErrorMessage(error, '保存定额失败'));
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      quota.value = undefined;
      return;
    }
    const data =
      (modalApi.getData() as ErpConstructionEngineeringApi.Quota) ?? undefined;
    if (!data?.id) {
      quota.value = undefined;
      initializing.value = true;
      try {
        await formApi.reset();
      } finally {
        initializing.value = false;
      }
      return;
    }
    modalApi.lock();
    initializing.value = true;
    try {
      quota.value = await getEngQuota(data.id);
      await formApi.reset();
      await formApi.setValues({
        id: quota.value.id,
        measuredQuantity: Number(quota.value.measuredQuantity ?? 0),
        projectId: quota.value.projectId,
        contractId: quota.value.contractId,
        code: quota.value.code,
        name: quota.value.name,
        groupName: quota.value.groupName,
        category: quota.value.category,
        spec: quota.value.spec,
        material: quota.value.material,
        unit: quota.value.unit,
        quantity: Number(quota.value.quantity ?? 0),
        unitPrice: Number(quota.value.unitPrice ?? 0),
        sort: Number(quota.value.sort ?? 0),
        sourceDesc: quota.value.sourceDesc,
        status: quota.value.status ?? 0,
        remark: quota.value.remark,
      });
    } catch (error: unknown) {
      message.error(getErrorMessage(error, '加载定额失败'));
      await modalApi.close();
    } finally {
      initializing.value = false;
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal :title="getTitle" class="w-3/5">
    <Form class="mx-4" />
  </Modal>
</template>
