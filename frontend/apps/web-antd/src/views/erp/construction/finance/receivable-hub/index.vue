<script lang="ts" setup>
import { computed, ref, watch } from 'vue';
import { useRoute } from 'vue-router';

import { useAccess } from '@vben/access';
import { Page } from '@vben/common-ui';

import { Empty, Tabs } from 'ant-design-vue';

import ReceivablePage from '../receivable/receivable-page.vue';
import RetentionPage from '../retention/retention-page.vue';

/** 应收管理（聚合页：应收台账 / 质保金） */
defineOptions({ name: 'ErpConstructionFinanceReceivableHub' });

const HUB_TABS = [
  { key: 'receivable', tab: '应收台账', perm: 'erp:receivable:query' },
  { key: 'retention', tab: '质保金', perm: 'erp:retention:query' },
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
          v-if="visibleTabKeys.has('receivable')"
          key="receivable"
          tab="应收台账"
          force-render
        >
          <ReceivablePage v-if="activeTab === 'receivable'" />
        </Tabs.TabPane>
        <Tabs.TabPane
          v-if="visibleTabKeys.has('retention')"
          key="retention"
          tab="质保金"
          force-render
        >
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
