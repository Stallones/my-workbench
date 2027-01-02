<script lang="ts" setup>
import type { ErpSupplierApi } from '#/api/erp/purchase/supplier';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import {
  createSupplier,
  getSupplier,
  updateSupplier,
} from '#/api/erp/purchase/supplier';
import { $t } from '#/locales';

import { useFormSchema } from '../data';

const emit = defineEmits(['success']);
const formData = ref<ErpSupplierApi.Supplier>();
const getTitle = computed(() => {
  return formData.value?.id
    ? $t('ui.actionTitle.edit', ['供应商'])
    : $t('ui.actionTitle.create', ['供应商']);
});

/** 判断后端是否返回了脱敏值（含 *） */
function isMasked(value?: string) {
  return typeof value === 'string' && value.includes('*');
}

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 'auto',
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
    const data = (await formApi.getValues()) as ErpSupplierApi.Supplier;
    if (formData.value?.id) {
      // 敏感字段留空表示不修改，避免覆盖后端原值
      if (!data.mobile) {
        delete (data as Partial<ErpSupplierApi.Supplier>).mobile;
      }
      if (!data.telephone) {
        delete (data as Partial<ErpSupplierApi.Supplier>).telephone;
      }
      if (!data.bankAccount) {
        delete (data as Partial<ErpSupplierApi.Supplier>).bankAccount;
      }
    }
    try {
      await (formData.value?.id ? updateSupplier(data) : createSupplier(data));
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
    const data = modalApi.getData() as ErpSupplierApi.Supplier;
    if (!data || !data.id) {
      return;
    }
    modalApi.lock();
    try {
      formData.value = await getSupplier(data.id);
      // 脱敏值不回填，编辑时留空表示不修改
      await formApi.setValues({
        ...formData.value,
        mobile: isMasked(formData.value.mobile) ? '' : formData.value.mobile,
        telephone: isMasked(formData.value.telephone)
          ? ''
          : formData.value.telephone,
        bankAccount: isMasked(formData.value.bankAccount)
          ? ''
          : formData.value.bankAccount,
      });
    } finally {
      modalApi.unlock();
    }
  },
});

defineExpose({
  modalApi,
});
</script>

<template>
  <Modal :title="getTitle" class="w-1/2">
    <Form class="mx-4" />
  </Modal>
</template>
