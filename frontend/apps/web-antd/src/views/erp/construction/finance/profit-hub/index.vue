<script lang="ts" setup>
import { computed, nextTick, ref, watch } from 'vue';

import { useAccess } from '@vben/access';
import { Page } from '@vben/common-ui';

import { Empty, message, Tabs } from 'ant-design-vue';

import ProjectProfitPage from '../../report/project-profit/project-profit-page.vue';
import ProjectCostPage from '../project-cost/project-cost-page.vue';

/** 成本与毛利（聚合页：项目毛利报表 / 项目成本台账） */
defineOptions({ name: 'ErpConstructionFinanceProfitHub' });

const HUB_TABS = [
  { key: 'profit', tab: '项目毛利报表', perm: 'erp:report:profit:query' },
  { key: 'project-cost', tab: '项目成本台账', perm: 'erp:project-cost:query' },
] as const;

const { hasAccessByCodes } = useAccess();
const visibleTabs = computed(() =>
  HUB_TABS.filter((tab) => hasAccessByCodes([tab.perm])),
);
const visibleTabKeys = computed(
  () => new Set<string>(visibleTabs.value.map((tab) => tab.key)),
);
const activeTab = ref(visibleTabs.value[0]?.key ?? '');
const projectCostPageRef = ref<InstanceType<typeof ProjectCostPage>>();

watch(
  visibleTabs,
  (tabs) => {
    if (!tabs.some((tab) => tab.key === activeTab.value)) {
      activeTab.value = tabs[0]?.key ?? '';
    }
  },
  { immediate: true },
);

/** 毛利报表点击成本额：切到成本台账 Tab 并预填项目 + 成本类型 */
async function handleDrillCost(payload: {
  costType: string;
  projectId: number;
}) {
  if (!hasAccessByCodes(['erp:project-cost:query'])) {
    message.warning('暂无项目成本台账查询权限');
    return;
  }
  activeTab.value = 'project-cost';
  await nextTick();
  await projectCostPageRef.value?.applyFilter(payload);
}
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
          v-if="visibleTabKeys.has('profit')"
          key="profit"
          tab="项目毛利报表"
          force-render
        >
          <ProjectProfitPage
            v-if="activeTab === 'profit'"
            hub-mode
            @drill-cost="handleDrillCost"
          />
        </Tabs.TabPane>
        <Tabs.TabPane
          v-if="visibleTabKeys.has('project-cost')"
          key="project-cost"
          tab="项目成本台账"
          force-render
        >
          <ProjectCostPage
            v-if="activeTab === 'project-cost'"
            ref="projectCostPageRef"
          />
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
