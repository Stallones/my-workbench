<script lang="ts" setup>
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenForm } from '#/adapter/form';
import {
  createPaymentPlan,
  getPaymentPlan,
  updatePaymentPlan,
} from '#/api/erp/construction/owner-finance';
import { $t } from '#/locales';

import {
  fromPercentValue,
  toDateString,
  toPercentValue,
} from '../../owner-constants';
import { usePlanFormSchema } from '../data';

interface PlanFormData {
  id?: number;
}

const emit = defineEmits(['success']);
const plan = ref<ErpConstructionOwnerFinanceApi.PaymentPlan>();
const initializing = ref(false);

const getTitle = computed(() => {
  return plan.value?.id
    ? $t('ui.actionTitle.edit', ['付款计划'])
    : $t('ui.actionTitle.create', ['付款计划']);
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
  schema: usePlanFormSchema(),
  showDefaultActions: false,
  handleValuesChange: (_values, changedFields) => {
    if (initializing.value) {
      return;
    }
    if (changedFields.includes('projectId')) {
      formApi.setValues({ contractId: undefined });
    }
  },
});

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    modalApi.lock();
    try {
      const values = await formApi.getValues();
      const data: ErpConstructionOwnerFinanceApi.PaymentPlanSaveReq = {
        projectId: values.projectId,
        contractId: values.contractId,
        planStage: values.planStage,
        planName: values.planName,
        dueDate: values.dueDate,
        amount: Number(values.amount ?? 0),
        percent:
          values.percent === undefined || values.percent === null
            ? undefined
            : fromPercentValue(values.percent),
        paymentCondition: values.paymentCondition,
        sort: values.sort ?? 0,
        remark: values.remark,
      };
      if (plan.value?.id) {
        data.id = plan.value.id;
        await updatePaymentPlan(data);
      } else {
        await createPaymentPlan(data);
      }
      await modalApi.close();
      emit('success');
      message.success($t('ui.actionMessage.operationSuccess'));
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      plan.value = undefined;
      return;
    }
    const data = (modalApi.getData() as PlanFormData) ?? {};
    if (!data.id) {
      plan.value = undefined;
      initializing.value = true;
      try {
        await formApi.reset();
        await formApi.setValues({
          planStage: 'PROGRESS',
          dueDate: dayjs().add(30, 'day').format('YYYY-MM-DD'),
          amount: 0,
          sort: 0,
        });
      } finally {
        initializing.value = false;
      }
      return;
    }
    modalApi.lock();
    try {
      plan.value = await getPaymentPlan(data.id);
      initializing.value = true;
      await formApi.reset();
      await formApi.setValues({
        id: plan.value.id,
        projectId: plan.value.projectId,
        contractId: plan.value.contractId,
        planStage: plan.value.planStage,
        planName: plan.value.planName,
        dueDate: toDateString(plan.value.dueDate),
        amount: Number(plan.value.amount ?? 0),
        percent: toPercentValue(plan.value.percent),
        paymentCondition: plan.value.paymentCondition,
        sort: Number(plan.value.sort ?? 0),
        remark: plan.value.remark,
      });
    } finally {
      initializing.value = false;
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal :title="getTitle" class="w-2/3">
    <Form class="mx-4" />
  </Modal>
</template>
