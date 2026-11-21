<script lang="ts" setup>
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { nextTick, ref } from 'vue';

import { Page } from '@vben/common-ui';

import { Tabs } from 'ant-design-vue';

import PayablePage from '../payable/payable-page.vue';
import PaymentPage from '../payment/payment-page.vue';

/** 应付与付款（聚合页：应付台账 / 付款管理） */
defineOptions({ name: 'ErpConstructionFinancePayableHub' });

const activeTab = ref('payable');
const paymentPageRef = ref<InstanceType<typeof PaymentPage>>();

/** 应付台账「去付款」：切到付款管理 Tab 并带入待付单据 */
async function handlePay(
  preset: Partial<ErpConstructionFinanceApi.PaymentSaveReq>,
) {
  activeTab.value = 'payment';
  await nextTick();
  paymentPageRef.value?.openPayment(preset);
}
</script>

<template>
  <Page auto-content-height>
    <div class="finance-hub flex h-full min-h-0 flex-col px-2 pt-2">
      <Tabs v-model:active-key="activeTab" class="min-h-0 flex-1">
        <Tabs.TabPane key="payable" tab="应付台账" force-render>
          <PayablePage
            v-if="activeTab === 'payable'"
            hub-mode
            @pay="handlePay"
          />
        </Tabs.TabPane>
        <Tabs.TabPane key="payment" tab="付款管理" force-render>
          <PaymentPage v-if="activeTab === 'payment'" ref="paymentPageRef" />
        </Tabs.TabPane>
      </Tabs>
    </div>
  </Page>
</template>

<style scoped>
.finance-hub :deep(.ant-tabs) {
  display: flex;
  flex-direction: column;
}

.finance-hub :deep(.ant-tabs-nav) {
  margin-bottom: 8px;
}

.finance-hub :deep(.ant-tabs-content-holder) {
  display: flex;
  flex: 1;
  min-height: 0;
}

.finance-hub :deep(.ant-tabs-content) {
  flex: 1;
  min-height: 0;
}

.finance-hub :deep(.ant-tabs-tabpane) {
  height: 100%;
}
</style>
