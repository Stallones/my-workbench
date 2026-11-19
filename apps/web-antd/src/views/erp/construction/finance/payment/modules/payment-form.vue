<script lang="ts" setup>
import type { PaymentFormData } from '../data';

import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenForm } from '#/adapter/form';
import {
  createPayment,
  getPayment,
  updatePayment,
} from '#/api/erp/construction/finance';
import { $t } from '#/locales';

import { PAYMENT_TYPE_TO_BIZ_TYPE } from '../../constants';
import { toDateString } from '../../owner-constants';
import { usePaymentFormSchema } from '../data';
import ItemGrid from './item-grid.vue';

const emit = defineEmits(['success']);
const payment = ref<ErpConstructionFinanceApi.Payment>();
const config = ref<PaymentFormData>({});
const initializing = ref(false);
const initialItems = ref<ErpConstructionFinanceApi.PaymentItem[]>([]);
const itemGridRef = ref<InstanceType<typeof ItemGrid>>();

const getTitle = computed(() => {
  if (config.value.title) {
    return config.value.title;
  }
  return payment.value?.id
    ? $t('ui.actionTitle.edit', ['付款单'])
    : $t('ui.actionTitle.create', ['付款单']);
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
  schema: usePaymentFormSchema(),
  showDefaultActions: false,
  handleValuesChange: (_values, changedFields) => {
    if (initializing.value) {
      return;
    }
    if (changedFields.includes('payeeType')) {
      formApi.setValues({ payeeId: undefined });
    }
  },
});

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    try {
      itemGridRef.value?.validate();
    } catch (error: any) {
      message.error(error.message || '付款明细校验失败');
      return;
    }
    modalApi.lock();
    try {
      const values = await formApi.getValues();
      const data: ErpConstructionFinanceApi.PaymentSaveReq = {
        paymentType: values.paymentType,
        payeeType: values.payeeType,
        payeeId: values.payeeType === 'OTHER' ? undefined : values.payeeId,
        accountId: values.accountId,
        paymentMethod: values.paymentMethod,
        paymentDate: values.paymentDate,
        projectId: values.projectId,
        batchNo: values.batchNo,
        remark: values.remark,
        items: itemGridRef.value?.getItems() ?? [],
      };
      if (payment.value?.id) {
        data.id = payment.value.id;
        await updatePayment(data);
      } else {
        await createPayment(data);
      }
      await modalApi.close();
      emit('success');
      message.success(
        config.value.successMessage ?? $t('ui.actionMessage.operationSuccess'),
      );
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      payment.value = undefined;
      config.value = {};
      initialItems.value = [];
      return;
    }
    const data = (modalApi.getData() as PaymentFormData) ?? {};
    config.value = data;
    if (data.id) {
      modalApi.lock();
      try {
        payment.value = await getPayment(data.id);
        initializing.value = true;
        await formApi.reset();
        await formApi.setValues({
          id: payment.value.id,
          paymentType: payment.value.paymentType,
          payeeType: payment.value.payeeType,
          payeeId: payment.value.payeeId,
          accountId: payment.value.accountId,
          paymentMethod: payment.value.paymentMethod,
          // 后端 LocalDate 为数组，DatePicker 需要 YYYY-MM-DD 字符串
          paymentDate: toDateString(payment.value.paymentDate),
          projectId: payment.value.projectId,
          batchNo: payment.value.batchNo,
          remark: payment.value.remark,
        });
        initialItems.value = payment.value.items ?? [];
      } finally {
        initializing.value = false;
        modalApi.unlock();
      }
      return;
    }
    const preset = data.preset ?? {};
    const paymentType = preset.paymentType ?? 'OTHER';
    initializing.value = true;
    try {
      await formApi.reset();
      await formApi.setValues({
        paymentType,
        payeeType: preset.payeeType ?? 'OTHER',
        payeeId: preset.payeeId,
        accountId: preset.accountId,
        paymentMethod: preset.paymentMethod ?? 'BANK',
        paymentDate: preset.paymentDate ?? dayjs().format('YYYY-MM-DD'),
        projectId: preset.projectId,
        batchNo: preset.batchNo,
        remark: preset.remark,
      });
    } finally {
      initializing.value = false;
    }
    initialItems.value =
      preset.items && preset.items.length > 0
        ? preset.items
        : [
            {
              bizType: PAYMENT_TYPE_TO_BIZ_TYPE[paymentType] ?? 'OTHER',
              bizId: 0,
              amount: 0,
            },
          ];
  },
});
</script>

<template>
  <Modal :title="getTitle" class="w-3/4">
    <Form class="mx-3">
      <template #items>
        <ItemGrid ref="itemGridRef" :items="initialItems" />
      </template>
    </Form>
  </Modal>
</template>
