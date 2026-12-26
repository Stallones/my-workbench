<script lang="ts" setup>
import type { ErpConstructionMealApi } from '#/api/erp/construction/labor/meal-record';

import { ref } from 'vue';
import { useRouter } from 'vue-router';

import { Page } from '@vben/common-ui';

import { Tabs } from 'ant-design-vue';

import { toDateString } from '../constants';
import RecordListTab from './modules/record-list-tab.vue';
import SettlementListTab from './modules/settlement-list-tab.vue';

defineOptions({ name: 'ErpConstructionLaborMealRecord' });

const router = useRouter();
const activeTab = ref<'records' | 'settlements'>('records');
const recordTabRef = ref<InstanceType<typeof RecordListTab>>();
const settlementTabRef = ref<InstanceType<typeof SettlementListTab>>();

function handleTabChange(key: number | string) {
  activeTab.value = key === 'settlements' ? 'settlements' : 'records';
  if (activeTab.value === 'settlements') {
    settlementTabRef.value?.refresh();
  } else {
    recordTabRef.value?.refresh();
  }
}

function handleSettlementChanged() {
  recordTabRef.value?.refresh();
  settlementTabRef.value?.refresh();
}

function handleEditRecord(record: ErpConstructionMealApi.MealRecord) {
  if (!record.projectId || !record.mealType) {
    return;
  }
  router.push({
    path: '/erp/labor/daily-record',
    query: {
      date: toDateString(record.mealDate) ?? '',
      mealType: record.mealType,
      projectId: String(record.projectId),
      task: 'meal',
    },
  });
}
</script>

<template>
  <Page auto-content-height>
    <div class="meal-record-page flex h-full min-h-0 flex-col">
      <Tabs
        :active-key="activeTab"
        class="meal-record-tabs flex min-h-0 flex-1 flex-col"
        @change="handleTabChange"
      >
        <Tabs.TabPane key="records" tab="餐费明细">
          <div class="h-full min-h-0">
            <RecordListTab
              ref="recordTabRef"
              @edit-record="handleEditRecord"
              @settlement-changed="handleSettlementChanged"
            />
          </div>
        </Tabs.TabPane>
        <Tabs.TabPane key="settlements" tab="餐费汇总单">
          <div class="h-full min-h-0">
            <SettlementListTab
              ref="settlementTabRef"
              @settlement-changed="handleSettlementChanged"
            />
          </div>
        </Tabs.TabPane>
      </Tabs>
    </div>
  </Page>
</template>

<style scoped>
.meal-record-tabs :deep(> .ant-tabs-nav) {
  padding: 0 16px;
  margin-bottom: 10px;
  background: hsl(var(--card));
  border: 1px solid hsl(var(--border));
  border-radius: 8px;
}

.meal-record-tabs :deep(> .ant-tabs-nav::before) {
  border-bottom-color: transparent;
}

.meal-record-tabs :deep(.ant-tabs-content-holder) {
  flex: 1;
  min-height: 0;
}

.meal-record-tabs :deep(.ant-tabs-content) {
  height: 100%;
}

.meal-record-tabs :deep(.ant-tabs-tabpane) {
  height: 100%;
}
</style>
