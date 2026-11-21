<script lang="ts" setup>
import { ref } from 'vue';

import { Page } from '@vben/common-ui';

import { Tabs } from 'ant-design-vue';

import OwnerReceiptPage from '../owner-receipt/owner-receipt-page.vue';
import ReceivablePage from '../receivable/receivable-page.vue';
import RetentionPage from '../retention/retention-page.vue';

/** 收款与应收（聚合页：应收台账 / 收款单 / 质保金） */
defineOptions({ name: 'ErpConstructionFinanceReceivableHub' });

const activeTab = ref('receivable');
</script>

<template>
  <Page auto-content-height>
    <div class="finance-hub flex h-full min-h-0 flex-col px-2 pt-2">
      <Tabs v-model:active-key="activeTab" class="min-h-0 flex-1">
        <Tabs.TabPane key="receivable" tab="应收台账" force-render>
          <ReceivablePage v-if="activeTab === 'receivable'" />
        </Tabs.TabPane>
        <Tabs.TabPane key="owner-receipt" tab="收款单" force-render>
          <OwnerReceiptPage v-if="activeTab === 'owner-receipt'" />
        </Tabs.TabPane>
        <Tabs.TabPane key="retention" tab="质保金" force-render>
          <RetentionPage v-if="activeTab === 'retention'" />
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
