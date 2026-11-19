<script lang="ts" setup>
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Descriptions, message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import { settleRetention } from '#/api/erp/construction/owner-finance';

import {
  formatMoney,
  fromPercentValue,
  toPercentValue,
} from '../../owner-constants';
import { useSettleFormSchema } from '../data';

interface SettleFormData extends ErpConstructionOwnerFinanceApi.Retention {
  id: number;
}

const emit = defineEmits(['success']);
const retention = ref<SettleFormData>();
const settlementAmount = ref(0);
const ratePercent = ref(0);

const targetAmount = computed(
  () =>
    Number(settlementAmount.value ?? 0) *
    (fromPercentValue(ratePercent.value) ?? 0),
);

const retainedAmount = computed(() =>
  Number(retention.value?.retainedAmount ?? 0),
);

const differenceAmount = computed(
  () => targetAmount.value - retainedAmount.value,
);

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 120,
  },
  wrapperClass: 'grid-cols-2',
  layout: 'horizontal',
  schema: useSettleFormSchema(),
  showDefaultActions: false,
  handleValuesChange: (values) => {
    settlementAmount.value = Number(values.finalSettlementAmount ?? 0);
    ratePercent.value = Number(values.contractRetentionRate ?? 0);
  },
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
    modalApi.lock();
    try {
      const values = await formApi.getValues();
      const adjustmentId = await settleRetention({
        retentionId: retention.value.id,
        finalSettlementAmount: Number(values.finalSettlementAmount ?? 0),
        contractRetentionRate: fromPercentValue(values.contractRetentionRate),
        reason: values.reason,
      });
      await modalApi.close();
      emit('success');
      message.success(
        `结算确认成功，已生成结算调整草稿${adjustmentId ? `（ID ${adjustmentId}）` : ''}，请到「调整」页签审批`,
      );
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      retention.value = undefined;
      settlementAmount.value = 0;
      ratePercent.value = 0;
      return;
    }
    const data = modalApi.getData() as SettleFormData;
    if (!data?.id) {
      return;
    }
    retention.value = data;
    const amount = Number(data.finalSettlementAmount ?? 0);
    const rate = toPercentValue(data.contractRetentionRate) ?? 0;
    settlementAmount.value = amount;
    ratePercent.value = rate;
    await formApi.reset();
    await formApi.setValues({
      finalSettlementAmount: amount,
      contractRetentionRate: rate,
      reason: '',
    });
  },
});
</script>

<template>
  <Modal
    :title="retention ? `质保金结算确认 - ${retention.no}` : '质保金结算确认'"
    class="w-2/3"
  >
    <template v-if="retention">
      <Descriptions :column="3" bordered size="small" class="mx-4 mb-4">
        <Descriptions.Item label="项目">
          {{ retention.projectName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="合同">
          {{ retention.contractName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="当前状态">
          {{ retention.status }}
        </Descriptions.Item>
        <Descriptions.Item label="当前最终结算额">
          {{ formatMoney(retention.finalSettlementAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="当前合同比例">
          {{
            retention.contractRetentionRate === null ||
            retention.contractRetentionRate === undefined
              ? '-'
              : `${(Number(retention.contractRetentionRate) * 100).toFixed(2)}%`
          }}
        </Descriptions.Item>
        <Descriptions.Item label="当前累计已扣">
          {{ formatMoney(retainedAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="预览目标金额">
          {{ formatMoney(targetAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="预览差额（目标 - 已扣）">
          <span :class="differenceAmount < 0 ? 'text-red-500' : ''">
            {{ formatMoney(differenceAmount) }}
          </span>
        </Descriptions.Item>
        <Descriptions.Item label="说明">
          {{ differenceAmount >= 0 ? '正数需补扣' : '负数需退还' }}
        </Descriptions.Item>
      </Descriptions>
      <Form class="mx-4" />
    </template>
  </Modal>
</template>
