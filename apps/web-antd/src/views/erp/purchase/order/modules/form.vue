<script lang="ts" setup>
import type { FormType } from '../data';

import type { ErpPurchaseOrderApi } from '#/api/erp/purchase/order';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Alert, message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import { getAccountSimpleList } from '#/api/erp/finance/account';
import {
  createPurchaseOrder,
  getPurchaseOrder,
  updatePurchaseOrder,
} from '#/api/erp/purchase/order';
import { $t } from '#/locales';
import SupplierSelect from '#/views/erp/purchase/supplier/modules/supplier-select.vue';

import { useFormSchema } from '../data';

const emit = defineEmits(['success']);

const formData = ref<ErpPurchaseOrderApi.PurchaseOrder>();
const formType = ref<FormType>('create');
const headerLocked = ref(false);

const getTitle = computed(() => {
  if (formType.value === 'create') {
    return $t('ui.actionTitle.create', ['采购订单']);
  } else if (formType.value === 'edit') {
    return $t('ui.actionTitle.edit', ['采购订单']);
  }
  return '采购订单详情';
});

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 120,
  },
  wrapperClass: 'grid-cols-3',
  layout: 'vertical',
  schema: useFormSchema('create'),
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
  return formType.value === 'create' ? '创建采购订单失败' : '保存采购订单失败';
}

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    const values = (await formApi.getValues()) as Record<string, any>;
    let fileUrl = values.fileUrl;
    if (Array.isArray(fileUrl)) {
      fileUrl = fileUrl.length > 0 ? fileUrl[0] : '';
    }
    const data: ErpPurchaseOrderApi.PurchaseOrder = {
      id: formData.value?.id,
      orderTime: values.orderTime,
      projectId: values.projectId,
      contractId: values.contractId,
      warehouseId: values.warehouseId,
      supplierId: values.supplierId,
      invoiceType: values.invoiceType ?? 'NONE',
      defaultTaxPercent: values.defaultTaxPercent ?? 0,
      arrivalDate: values.arrivalDate,
      truckNo: values.truckNo,
      accountId: values.accountId,
      discountPercent: values.discountPercent ?? 0,
      depositPrice: values.depositPrice ?? 0,
      remark: values.remark,
      fileUrl,
    };
    modalApi.lock();
    try {
      await (formData.value?.id
        ? updatePurchaseOrder(data)
        : createPurchaseOrder(data));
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
      formData.value = undefined;
      headerLocked.value = false;
      return;
    }
    const data = modalApi.getData() as { formType: FormType; id?: number };
    formType.value = data.formType;
    formData.value = undefined;
    headerLocked.value = false;
    formApi.setDisabled(formType.value === 'detail');
    formApi.updateSchema(useFormSchema(formType.value));
    await formApi.reset();
    if (!data?.id) {
      const accountList = await getAccountSimpleList();
      const defaultAccount = accountList.find((item) => item.defaultStatus);
      await formApi.setValues({
        orderTime: Date.now(),
        invoiceType: 'NONE',
        defaultTaxPercent: 0,
        discountPercent: 0,
        depositPrice: 0,
        totalCount: 0,
        totalProductPrice: 0,
        totalTaxPrice: 0,
        totalPrice: 0,
        ...(defaultAccount ? { accountId: defaultAccount.id } : {}),
      });
      return;
    }
    modalApi.lock();
    try {
      const order = await getPurchaseOrder(data.id);
      formData.value = order;
      headerLocked.value =
        Number(order.itemCount ?? order.items?.length ?? 0) > 0;
      formApi.updateSchema(useFormSchema(formType.value, headerLocked.value));
      await formApi.setValues({
        id: order.id,
        no: order.no,
        orderTime: order.orderTime,
        projectId: order.projectId,
        contractId: order.contractId,
        warehouseId: order.warehouseId,
        supplierId: order.supplierId,
        invoiceType: order.invoiceType ?? 'NONE',
        defaultTaxPercent: Number(order.defaultTaxPercent ?? 0),
        arrivalDate: order.arrivalDate,
        truckNo: order.truckNo,
        accountId: order.accountId,
        discountPercent: Number(order.discountPercent ?? 0),
        depositPrice: Number(order.depositPrice ?? 0),
        totalCount: Number(order.totalCount ?? 0),
        totalProductPrice: Number(order.totalProductPrice ?? 0),
        totalTaxPrice: Number(order.totalTaxPrice ?? 0),
        totalPrice: Number(order.totalPrice ?? 0),
        remark: order.remark,
        fileUrl: order.fileUrl,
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
  <Modal
    :title="getTitle"
    class="w-3/4"
    :show-confirm-button="formType !== 'detail'"
  >
    <Alert
      v-if="headerLocked && formType !== 'detail'"
      class="mx-4 mb-2"
      type="info"
      show-icon
      message="该订单已有明细：项目、合同、现场仓、供应商已锁定。如需变更，请先在下方明细子表中删除全部明细。"
    />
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
