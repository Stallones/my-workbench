<script lang="ts" setup>
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { useVbenForm, z } from '#/adapter/form';
import { approveReimburse, getReimburse } from '#/api/erp/construction/finance';

import { formatMoney } from '../../constants';

const emit = defineEmits(['success']);
const reimburse = ref<ErpConstructionFinanceApi.Reimburse>();

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 110,
  },
  wrapperClass: 'grid-cols-1',
  layout: 'horizontal',
  schema: [
    {
      fieldName: 'approvedAmount',
      label: '审批金额',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 0.01,
        placeholder: '请输入审批金额，单位：元',
      },
      rules: z
        .number({ message: '审批金额不能为空' })
        .min(0, '审批金额不能小于 0'),
    },
    {
      fieldName: 'loanOffsetAmount',
      label: '冲借支金额',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 0.01,
        placeholder: '请输入冲借支金额，单位：元',
      },
      rules: z.number().min(0, '冲借支金额不能小于 0'),
    },
    {
      fieldName: 'comment',
      label: '审批意见',
      component: 'Textarea',
      componentProps: {
        placeholder: '请输入审批意见',
        rows: 3,
      },
    },
  ],
  showDefaultActions: false,
});

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid || !reimburse.value?.id) {
      return;
    }
    const values = await formApi.getValues();
    const approvedAmount = Number(values.approvedAmount);
    const loanOffsetAmount = Number(values.loanOffsetAmount ?? 0);
    const totalAmount = Number(reimburse.value.totalAmount ?? 0);
    if (approvedAmount > totalAmount) {
      message.error(`审批金额不能超过报销金额 ${formatMoney(totalAmount)}`);
      return;
    }
    if (loanOffsetAmount > approvedAmount) {
      message.error('冲借支金额不能超过审批金额');
      return;
    }
    if (loanOffsetAmount > 0 && reimburse.value.applicantType !== 'WORKER') {
      message.error('仅工人类型的报销单支持冲借支');
      return;
    }
    modalApi.lock();
    try {
      await approveReimburse({
        id: reimburse.value.id,
        approvedAmount,
        loanOffsetAmount,
        comment: values.comment,
      });
      await modalApi.close();
      emit('success');
      message.success('审批成功');
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      reimburse.value = undefined;
      return;
    }
    const data = modalApi.getData() as ErpConstructionFinanceApi.Reimburse;
    if (!data?.id) {
      return;
    }
    modalApi.lock();
    try {
      reimburse.value = await getReimburse(data.id);
      await formApi.reset();
      await formApi.setValues({
        approvedAmount: Number(reimburse.value.totalAmount ?? 0),
        loanOffsetAmount: Number(reimburse.value.loanOffsetAmount ?? 0),
        comment: '',
      });
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal
    :title="reimburse ? `审批报销单 - ${reimburse.no}` : '审批报销单'"
    class="w-1/2"
  >
    <div v-if="reimburse" class="mx-3 mb-3 text-sm text-gray-500">
      申请人：{{ reimburse.applicantName || '-' }}；报销金额：
      {{ formatMoney(reimburse.totalAmount) }}；随工资发放：
      {{ reimburse.payWithSalary ? '是' : '否' }}
    </div>
    <Form class="mx-3" />
  </Modal>
</template>
