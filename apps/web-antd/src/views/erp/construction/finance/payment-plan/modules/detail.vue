<script lang="ts" setup>
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Descriptions } from 'ant-design-vue';

import { getPaymentPlan } from '#/api/erp/construction/owner-finance';
import { DictTag } from '#/components/dict-tag';

import {
  ERP_OWNER_DICT,
  formatMoney,
  formatPercent,
  toDateString,
} from '../../owner-constants';

const plan = ref<ErpConstructionOwnerFinanceApi.PaymentPlan>();

const [Modal, modalApi] = useVbenModal({
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      plan.value = undefined;
      return;
    }
    const data =
      modalApi.getData() as ErpConstructionOwnerFinanceApi.PaymentPlan;
    if (!data?.id) {
      return;
    }
    modalApi.lock();
    try {
      plan.value = await getPaymentPlan(data.id);
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal
    :title="plan ? `付款计划详情 - ${plan.no}` : '付款计划详情'"
    class="w-2/3"
    :show-cancel-button="false"
    :show-confirm-button="false"
  >
    <template v-if="plan">
      <Descriptions :column="3" bordered size="small">
        <Descriptions.Item label="计划号">
          {{ plan.no }}
        </Descriptions.Item>
        <Descriptions.Item label="项目">
          {{ plan.projectName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="合同">
          {{ plan.contractName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="阶段">
          <DictTag
            :type="ERP_OWNER_DICT.PAYMENT_PLAN_STAGE"
            :value="plan.planStage"
          />
        </Descriptions.Item>
        <Descriptions.Item label="计划名称">
          {{ plan.planName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="状态">
          <DictTag
            :type="ERP_OWNER_DICT.PAYMENT_PLAN_STATUS"
            :value="plan.status"
          />
        </Descriptions.Item>
        <Descriptions.Item label="到期日">
          {{ toDateString(plan.dueDate) || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="计划金额">
          {{ formatMoney(plan.amount) }}
        </Descriptions.Item>
        <Descriptions.Item label="比例">
          {{
            plan.percent === null || plan.percent === undefined
              ? '-'
              : formatPercent(plan.percent)
          }}
        </Descriptions.Item>
        <Descriptions.Item label="付款条件" :span="2">
          {{ plan.paymentCondition || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="关联应收">
          {{ plan.receivableNo || plan.receivableId || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="排序">
          {{ plan.sort ?? 0 }}
        </Descriptions.Item>
        <Descriptions.Item label="备注" :span="3">
          {{ plan.remark || '-' }}
        </Descriptions.Item>
      </Descriptions>
    </template>
  </Modal>
</template>
