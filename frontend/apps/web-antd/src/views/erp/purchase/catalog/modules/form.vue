<script lang="ts" setup>
import type { ErpPurchaseCatalogApi } from '#/api/erp/purchase/catalog';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';
import { CommonStatusEnum } from '@vben/constants';

import { message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import {
  createPurchaseCatalog,
  getPurchaseCatalog,
  updatePurchaseCatalog,
} from '#/api/erp/purchase/catalog';
import { $t } from '#/locales';
import SupplierSelect from '#/views/erp/purchase/supplier/modules/supplier-select.vue';

import { useFormSchema } from '../data';

const emit = defineEmits(['success']);

const catalog = ref<ErpPurchaseCatalogApi.Catalog>();

const getTitle = computed(() =>
  catalog.value?.id
    ? $t('ui.actionTitle.edit', ['物料清单'])
    : $t('ui.actionTitle.create', ['物料清单']),
);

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
  return '保存物料清单失败';
}

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    const values = (await formApi.getValues()) as ErpPurchaseCatalogApi.Catalog;
    const data: ErpPurchaseCatalogApi.Catalog = {
      id: catalog.value?.id,
      category: values.category,
      name: values.name,
      spec: values.spec,
      unit: values.unit,
      supplierId: values.supplierId,
      refUnitPrice: values.refUnitPrice ?? 0,
      defaultInvoiceType: values.defaultInvoiceType ?? 'NONE',
      defaultTaxPercent: values.defaultTaxPercent ?? 0,
      status: values.status ?? CommonStatusEnum.ENABLE,
      remark: values.remark,
    };
    modalApi.lock();
    try {
      await (catalog.value?.id
        ? updatePurchaseCatalog(data)
        : createPurchaseCatalog(data));
      await modalApi.close();
      emit('success');
      message.success($t('ui.actionMessage.operationSuccess'));
    } catch (error: unknown) {
      message.error(getErrorMessage(error));
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      catalog.value = undefined;
      return;
    }
    const data = modalApi.getData() as ErpPurchaseCatalogApi.Catalog;
    if (!data?.id) {
      catalog.value = undefined;
      await formApi.reset();
      await formApi.setValues({
        category: 'OTHER',
        defaultInvoiceType: 'NONE',
        defaultTaxPercent: 0,
        status: CommonStatusEnum.ENABLE,
      });
      return;
    }
    modalApi.lock();
    try {
      catalog.value = await getPurchaseCatalog(data.id);
      await formApi.setValues({
        id: catalog.value.id,
        category: catalog.value.category,
        name: catalog.value.name,
        spec: catalog.value.spec,
        unit: catalog.value.unit,
        supplierId: catalog.value.supplierId,
        refUnitPrice: Number(catalog.value.refUnitPrice ?? 0),
        defaultInvoiceType: catalog.value.defaultInvoiceType ?? 'NONE',
        defaultTaxPercent: Number(catalog.value.defaultTaxPercent ?? 0),
        status: catalog.value.status ?? 0,
        remark: catalog.value.remark,
      });
    } catch (error: unknown) {
      message.error(getErrorMessage(error));
      await modalApi.close();
    } finally {
      modalApi.unlock();
    }
  },
});

defineExpose({ modalApi });
</script>

<template>
  <Modal :title="getTitle" class="w-3/5">
    <Form class="mx-4">
      <template #supplierId="{ componentProps }">
        <SupplierSelect
          v-bind="componentProps"
          supplier-type="MATERIAL"
          placeholder="请选择供应商"
        />
      </template>
    </Form>
  </Modal>
</template>
