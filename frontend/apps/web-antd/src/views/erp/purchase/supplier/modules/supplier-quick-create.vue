<script lang="ts" setup>
import type { ErpSupplierApi } from '#/api/erp/purchase/supplier';

import { ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import { quickCreateSupplier } from '#/api/erp/purchase/supplier';

import { getSupplierTypeOptions } from '../data';

const emit = defineEmits<{
  success: [supplier: { id: number; name: string }];
}>();

const defaultSupplierType = ref<ErpSupplierApi.SupplierType>('BOTH');

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 90,
  },
  wrapperClass: 'grid-cols-1',
  layout: 'horizontal',
  showDefaultActions: false,
  schema: [
    {
      fieldName: 'name',
      label: '供应商名称',
      component: 'Input',
      componentProps: {
        placeholder: '请输入供应商名称，同名将直接复用',
        maxlength: 100,
      },
      rules: 'required',
    },
    {
      fieldName: 'supplierType',
      label: '供应商类型',
      component: 'Select',
      componentProps: {
        options: getSupplierTypeOptions(),
        placeholder: '请选择供应商类型',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'contact',
      label: '联系人',
      component: 'Input',
      componentProps: {
        placeholder: '请输入联系人',
        maxlength: 50,
      },
    },
    {
      fieldName: 'mobile',
      label: '手机号码',
      component: 'Input',
      componentProps: {
        placeholder: '请输入手机号码',
        maxlength: 20,
      },
      rules: 'mobile',
    },
    {
      fieldName: 'taxPercent',
      label: '税率(%)',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        placeholder: '请输入默认税率',
        min: 0,
        max: 100,
        precision: 2,
      },
    },
  ],
});

function getErrorMessage(error: unknown) {
  if (
    error !== null &&
    typeof error === 'object' &&
    'message' in error &&
    typeof error.message === 'string' &&
    error.message
  ) {
    return error.message;
  }
  return '供应商建档失败';
}

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    const values =
      (await formApi.getValues()) as ErpSupplierApi.SupplierQuickCreateReq;
    modalApi.lock();
    try {
      const id = await quickCreateSupplier(values);
      emit('success', { id, name: values.name });
      await modalApi.close();
      message.success('供应商已就绪');
    } catch (error: unknown) {
      message.error(getErrorMessage(error));
    } finally {
      modalApi.unlock();
    }
  },
  onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      return;
    }
    void formApi.reset();
    void formApi.setValues({
      supplierType: defaultSupplierType.value,
      taxPercent: 0,
    });
  },
});

/** 打开快捷建档弹窗 */
function open(supplierType?: ErpSupplierApi.SupplierType) {
  defaultSupplierType.value = supplierType ?? 'BOTH';
  modalApi.open();
}

defineExpose({ open });
</script>

<template>
  <Modal title="快速新增供应商" class="w-[480px]" :destroy-on-close="true">
    <Form class="mx-4" />
  </Modal>
</template>
