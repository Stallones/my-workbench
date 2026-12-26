<script lang="ts" setup>
import { computed, ref, watch } from 'vue';
import { useRoute } from 'vue-router';

import { useAccess } from '@vben/access';
import { Page } from '@vben/common-ui';

import { Empty, Tabs } from 'ant-design-vue';

import PayrollPage from '../../labor/payroll/payroll-page.vue';
import PayablePage from '../payable/payable-page.vue';

/** 应付管理（聚合页：应付台账 / 工资单） */
defineOptions({ name: 'ErpConstructionFinancePayableHub' });

const HUB_TABS = [
  { key: 'payable', tab: '应付台账', perm: 'erp:payable:query' },
  { key: 'payroll', tab: '工资单', perm: 'erp:payroll:query' },
] as const;

const route = useRoute();
const { hasAccessByCodes } = useAccess();
const visibleTabs = computed(() =>
  HUB_TABS.filter((tab) => hasAccessByCodes([tab.perm])),
);
const visibleTabKeys = computed(
  () => new Set<string>(visibleTabs.value.map((tab) => tab.key)),
);
const activeTab = ref(visibleTabs.value[0]?.key ?? '');

function syncTabFromQuery() {
  const queryTab = route.query.tab;
  if (typeof queryTab === 'string' && visibleTabKeys.value.has(queryTab)) {
    activeTab.value = queryTab;
  }
}

watch(
  visibleTabs,
  (tabs) => {
    const queryTab = route.query.tab;
    if (typeof queryTab === 'string' && visibleTabKeys.value.has(queryTab)) {
      activeTab.value = queryTab;
      return;
    }
    if (!tabs.some((tab) => tab.key === activeTab.value)) {
      activeTab.value = tabs[0]?.key ?? '';
    }
  },
  { immediate: true },
);

watch(
  () => route.query.tab,
  () => {
    syncTabFromQuery();
  },
  { immediate: true },
);
</script>

<template>
  <Page auto-content-height>
    <div class="finance-hub flex h-full min-h-0 flex-col">
      <div
        v-if="visibleTabs.length === 0"
        class="flex flex-1 items-center justify-center"
      >
        <Empty description="暂无访问权限" />
      </div>
      <Tabs v-else v-model:active-key="activeTab" class="min-h-0 flex-1">
        <Tabs.TabPane
          v-if="visibleTabKeys.has('payable')"
          key="payable"
          tab="应付台账"
          force-render
        >
          <PayablePage v-if="activeTab === 'payable'" />
        </Tabs.TabPane>
        <Tabs.TabPane
          v-if="visibleTabKeys.has('payroll')"
          key="payroll"
          tab="工资单"
          force-render
        >
          <PayrollPage v-if="activeTab === 'payroll'" />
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

.finance-hub :deep(> .ant-tabs > .ant-tabs-nav) {
  padding: 0 16px;
  margin-bottom: 10px;
  background: hsl(var(--card));
  border: 1px solid hsl(var(--border));
  border-radius: 8px;
}

.finance-hub :deep(> .ant-tabs > .ant-tabs-nav::before) {
  border-bottom-color: transparent;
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
