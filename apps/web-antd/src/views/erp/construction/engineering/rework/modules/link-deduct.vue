<script lang="ts" setup>
import type { ErpConstructionEngineeringApi } from '#/api/erp/construction/engineering';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Alert, message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import { linkEngReworkDeduct } from '#/api/erp/construction/engineering';
import { formatMoney } from '#/views/erp/construction/finance/constants';

import {
  DEDUCT_SOURCE_OPTIONS,
  getDeductSourceLabel,
  getErrorMessage,
  getLiabilityLabel,
} from '../data';

const emit = defineEmits(['success']);
const rework = ref<ErpConstructionEngineeringApi.Rework>();

const getTitle = computed(() => `关联扣款/追偿 - ${rework.value?.no ?? ''}`);

const maxDeductAmount = computed(() => {
  const row = rework.value;
  if (!row) {
    return 0;
  }
  if (row.undeductedAmount !== undefined && row.undeductedAmount !== null) {
    return Number(row.undeductedAmount);
  }
  return Math.max(
    Number(row.totalAmount ?? 0) - Number(row.deductAmount ?? 0),
    0,
  );
});

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
  },
  wrapperClass: 'grid-cols-1',
  layout: 'vertical',
  schema: [
    {
      fieldName: 'sourceType',
      label: '来源单据类型',
      component: 'Select',
      componentProps: {
        options: DEDUCT_SOURCE_OPTIONS,
        placeholder: '请选择扣款/赔款来源类型',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'sourceId',
      label: '来源单据编号',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 1,
        precision: 0,
        placeholder: '可选：填写工资单/采购退货/其他收支单编号',
      },
    },
    {
      fieldName: 'amount',
      label: '本次关联金额',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0.01,
        precision: 2,
        step: 1,
        placeholder: '请输入本次追偿/扣款金额',
      },
      rules: 'required',
    },
    {
      fieldName: 'note',
      label: '追溯备注',
      component: 'Textarea',
      componentProps: {
        rows: 3,
        placeholder: '如：供应商现金赔付 / 工资扣款 / 采购退货冲减',
      },
    },
  ],
  showDefaultActions: false,
});

const [Modal, modalApi] = useVbenModal({
  class: 'w-2/5',
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    if (!rework.value?.id) {
      return;
    }
    const values = (await formApi.getValues()) as Record<string, unknown>;
    const amount = Number(values.amount ?? 0);
    if (!Number.isFinite(amount) || amount <= 0) {
      message.warning('关联金额必须大于 0');
      return;
    }
    if (amount > maxDeductAmount.value + 0.000001) {
      message.warning(
        `本次关联金额不能超过未追偿金额 ${formatMoney(maxDeductAmount.value)}`,
      );
      return;
    }
    modalApi.lock();
    try {
      await linkEngReworkDeduct({
        reworkId: rework.value.id,
        sourceType: String(values.sourceType ?? ''),
        sourceId:
          values.sourceId === undefined || values.sourceId === null
            ? undefined
            : Number(values.sourceId),
        amount,
        note: (values.note as string | undefined) || undefined,
      });
      await modalApi.close();
      emit('success');
      message.success('关联扣款/追偿成功');
    } catch (error: unknown) {
      message.error(getErrorMessage(error, '关联扣款/追偿失败'));
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      rework.value = undefined;
      return;
    }
    const data =
      (modalApi.getData() as ErpConstructionEngineeringApi.Rework) ?? undefined;
    rework.value = data;
    await formApi.reset();
    if (!data?.id) {
      return;
    }
    const defaultAmount = Math.max(
      Number(data.undeductedAmount ?? 0) > 0
        ? Number(data.undeductedAmount)
        : Number(data.totalAmount ?? 0) - Number(data.deductAmount ?? 0),
      0,
    );
    await formApi.setValues({
      amount: defaultAmount > 0 ? defaultAmount : undefined,
    });
  },
});
</script>

<template>
  <Modal :title="getTitle" class="w-2/5">
    <div class="mx-3 flex flex-col gap-3">
      <div
        v-if="rework"
        class="rounded-md border border-gray-200 bg-gray-50 p-3 text-sm leading-6"
      >
        <div>
          返工单：{{ rework.no }}
          <span class="ml-3 text-gray-500">
            责任归属：{{ getLiabilityLabel(rework.liabilityType) }}
          </span>
        </div>
        <div>
          返工金额：{{ formatMoney(rework.totalAmount) }}
          <span class="ml-3 text-gray-500">
            已关联：{{ formatMoney(rework.deductAmount) }}
          </span>
          <span class="ml-3 text-gray-500">
            未追偿：{{ formatMoney(maxDeductAmount) }}
          </span>
        </div>
        <div v-if="rework.deductSourceType" class="text-gray-500">
          最近关联来源：{{ getDeductSourceLabel(rework.deductSourceType) }}
          <span v-if="rework.deductSourceId">
            #{{ rework.deductSourceId }}
          </span>
        </div>
      </div>
      <Alert
        v-if="rework?.liabilityType === 'SUPPLIER'"
        type="warning"
        show-icon
        message="供应商现金赔款请到资金总账登记「其他收入」并关联本返工单，系统会自动回写追偿金额，无需在此重复关联；采购退货/工资扣款可直接在此选择来源类型与单据编号。"
      />
      <Form class="mx-1" />
    </div>
  </Modal>
</template>
