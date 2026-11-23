<script lang="ts" setup>
import type { ErpPurchaseInApi } from '#/api/erp/purchase/in';

import { ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import { registerPurchaseInInvoice } from '#/api/erp/purchase/in';

import { getInvoiceStatusOptions, getInvoiceTypeOptions } from '../data';

const emit = defineEmits(['success']);

const purchaseIn = ref<ErpPurchaseInApi.PurchaseIn>();

/** 收票登记仅允许普票/专票 */
const invoiceTypeOptions = getInvoiceTypeOptions().filter(
  (option) => option.value !== 'NONE',
);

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
      fieldName: 'invoiceType',
      label: '发票类型',
      component: 'Select',
      componentProps: {
        options: invoiceTypeOptions,
        placeholder: '请选择发票类型',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'invoiceStatus',
      label: '收票状态',
      component: 'Select',
      componentProps: {
        options: getInvoiceStatusOptions().filter(
          (option) => option.value !== 'NOT_REQUIRED',
        ),
        placeholder: '请选择收票状态',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'invoiceNo',
      label: '发票号码',
      component: 'Input',
      componentProps: {
        placeholder: '待收票可暂不填写',
        maxlength: 128,
        allowClear: true,
      },
    },
    {
      fieldName: 'invoiceDate',
      label: '开票日期',
      component: 'DatePicker',
      componentProps: {
        placeholder: '选择开票日期',
        format: 'YYYY-MM-DD',
        valueFormat: 'YYYY-MM-DD',
      },
    },
    {
      fieldName: 'invoiceFileUrl',
      label: '发票附件',
      component: 'FileUpload',
      componentProps: {
        maxNumber: 1,
        maxSize: 10,
        accept: ['pdf', 'jpg', 'jpeg', 'png'],
        showDescription: true,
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
  return '登记收票失败';
}

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid || !purchaseIn.value?.id) {
      return;
    }
    const values = (await formApi.getValues()) as Record<string, any>;
    if (
      values.invoiceStatus === 'RECEIVED' &&
      !String(values.invoiceNo ?? '').trim()
    ) {
      message.warning('已收票时必须填写发票号码');
      return;
    }
    if (Array.isArray(values.invoiceFileUrl)) {
      values.invoiceFileUrl =
        values.invoiceFileUrl.length > 0 ? values.invoiceFileUrl[0] : '';
    }
    const data: ErpPurchaseInApi.RegisterInvoiceReq = {
      id: purchaseIn.value.id,
      invoiceType: values.invoiceType,
      invoiceStatus: values.invoiceStatus,
      invoiceNo: values.invoiceNo ?? '',
      invoiceDate: values.invoiceDate,
      invoiceFileUrl: values.invoiceFileUrl ?? '',
    };
    modalApi.lock();
    try {
      await registerPurchaseInInvoice(data);
      await modalApi.close();
      emit('success');
      message.success('收票信息已登记');
    } catch (error: unknown) {
      message.error(getErrorMessage(error));
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      purchaseIn.value = undefined;
      return;
    }
    const row = modalApi.getData() as ErpPurchaseInApi.PurchaseIn;
    purchaseIn.value = row;
    await formApi.reset();
    await formApi.setValues({
      invoiceType:
        row.invoiceType && row.invoiceType !== 'NONE'
          ? row.invoiceType
          : 'NORMAL',
      invoiceStatus:
        row.invoiceStatus && row.invoiceStatus !== 'NOT_REQUIRED'
          ? row.invoiceStatus
          : 'UNRECEIVED',
      invoiceNo: row.invoiceNo ?? '',
      invoiceDate: row.invoiceDate,
      invoiceFileUrl: row.invoiceFileUrl ?? '',
    });
  },
});
</script>

<template>
  <Modal :title="`登记收票 · ${purchaseIn?.no ?? ''}`" class="w-[520px]">
    <div class="text-muted-foreground mx-4 mb-2 text-xs">
      仅补录票税信息，不会改动库存、成本与应付金额。
    </div>
    <Form class="mx-4" />
  </Modal>
</template>
