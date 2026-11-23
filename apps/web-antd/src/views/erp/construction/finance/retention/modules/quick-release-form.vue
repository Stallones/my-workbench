<script lang="ts" setup>
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Alert, message } from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenForm } from '#/adapter/form';
import { quickReleaseRetention } from '#/api/erp/construction/owner-finance';

import { formatMoney } from '../../owner-constants';
import { useQuickReleaseFormSchema } from '../data';

interface QuickReleaseFormData
  extends ErpConstructionOwnerFinanceApi.Retention {
  id: number;
}

const emit = defineEmits(['success']);
const retention = ref<QuickReleaseFormData>();
const balanceAmount = computed(() =>
  Number(retention.value?.balanceAmount ?? 0),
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
  schema: useQuickReleaseFormSchema(),
  showDefaultActions: false,
});

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    if (!retention.value?.id) {
      return;
    }
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    const values = await formApi.getValues();
    const amount = Number(values.amount ?? 0);
    if (!Number.isFinite(amount) || amount <= 0) {
      message.warning('释放金额必须大于 0');
      return;
    }
    if (amount > balanceAmount.value + 1e-6) {
      message.warning(
        `释放金额不能超过未释余额 ${formatMoney(balanceAmount.value)}`,
      );
      return;
    }
    modalApi.lock();
    try {
      await quickReleaseRetention({
        retentionId: retention.value.id,
        amount,
        releaseDate: values.releaseDate,
        remark: values.remark,
      });
      await modalApi.close();
      emit('success');
      message.success('已生成 RETAINAGE 应收进入应收台账');
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      retention.value = undefined;
      return;
    }
    const data = modalApi.getData() as QuickReleaseFormData;
    if (!data?.id) {
      return;
    }
    retention.value = data;
    await formApi.reset();
    await formApi.setValues({
      amount: Number(data.balanceAmount ?? 0),
      releaseDate: dayjs().format('YYYY-MM-DD'),
      remark: '',
    });
  },
});
</script>

<template>
  <Modal
    :title="retention ? `释放转应收 - ${retention.no}` : '释放转应收'"
    class="w-1/2"
  >
    <div v-if="retention" class="mx-4 space-y-3">
      <Alert
        type="info"
        show-icon
        :message="`当前未释余额：${formatMoney(balanceAmount)}`"
        description="提交后立即生成 RETAINAGE 应收并进入应收台账。"
      />
      <Form />
    </div>
  </Modal>
</template>
