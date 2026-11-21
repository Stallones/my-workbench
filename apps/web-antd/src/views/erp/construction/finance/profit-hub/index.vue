<script lang="ts" setup>
import { nextTick, ref } from 'vue';

import { Page } from '@vben/common-ui';

import { Tabs } from 'ant-design-vue';

import ProjectProfitPage from '../../report/project-profit/project-profit-page.vue';
import ProjectCostPage from '../project-cost/project-cost-page.vue';

/** 成本与毛利（聚合页：项目毛利报表 / 项目成本台账） */
defineOptions({ name: 'ErpConstructionFinanceProfitHub' });

const activeTab = ref('profit');
const projectCostPageRef = ref<InstanceType<typeof ProjectCostPage>>();

/** 毛利报表点击成本额：切到成本台账 Tab 并预填项目 + 成本类型 */
async function handleDrillCost(payload: {
  costType: string;
  projectId: number;
}) {
  activeTab.value = 'project-cost';
  await nextTick();
  await projectCostPageRef.value?.applyFilter(payload);
}
</script>

<template>
  <Page auto-content-height>
    <div class="finance-hub flex h-full min-h-0 flex-col px-2 pt-2">
      <Tabs v-model:active-key="activeTab" class="min-h-0 flex-1">
        <Tabs.TabPane key="profit" tab="项目毛利报表" force-render>
          <ProjectProfitPage
            v-if="activeTab === 'profit'"
            hub-mode
            @drill-cost="handleDrillCost"
          />
        </Tabs.TabPane>
        <Tabs.TabPane key="project-cost" tab="项目成本台账" force-render>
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
