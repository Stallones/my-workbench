<script lang="ts" setup>
import type { ErpConstructionMealApi } from '#/api/erp/construction/labor/meal-record';

import { nextTick, ref } from 'vue';

import { Page } from '@vben/common-ui';

import { Tabs } from 'ant-design-vue';

import CheckInTab from './modules/check-in-tab.vue';
import RecordListTab from './modules/record-list-tab.vue';

/** 餐费统计（每日中/晚餐勾选 + 餐费记录台账） */
defineOptions({ name: 'ErpConstructionLaborMealRecord' });

const activeTab = ref('check-in');
const checkInTabRef = ref<InstanceType<typeof CheckInTab>>();
const recordListTabRef = ref<InstanceType<typeof RecordListTab>>();

function handleSaved() {
  recordListTabRef.value?.refresh();
}

async function handleEditRecord(record: ErpConstructionMealApi.MealRecord) {
  activeTab.value = 'check-in';
  await nextTick();
  if (record.projectId && record.mealDate && record.mealType) {
    await checkInTabRef.value?.openTarget({
      projectId: record.projectId,
      mealDate: record.mealDate,
      mealType: record.mealType,
    });
  }
}
</script>

<template>
  <Page auto-content-height>
    <div class="meal-record-page flex h-full min-h-0 flex-col px-2 pt-1">
      <Tabs v-model:active-key="activeTab" class="min-h-0 flex-1">
        <Tabs.TabPane key="check-in" tab="每日餐费登记" force-render>
          <CheckInTab ref="checkInTabRef" @saved="handleSaved" />
        </Tabs.TabPane>
        <Tabs.TabPane key="list" tab="餐费记录台账" force-render>
          <RecordListTab
            ref="recordListTabRef"
            @edit-record="handleEditRecord"
          />
        </Tabs.TabPane>
      </Tabs>
    </div>
  </Page>
</template>

<style scoped>
.meal-record-page :deep(.ant-tabs) {
  display: flex;
  flex-direction: column;
}

.meal-record-page :deep(.ant-tabs-nav) {
  margin-bottom: 8px;
}

.meal-record-page :deep(.ant-tabs-content-holder) {
  display: flex;
  flex: 1;
  min-height: 0;
}

.meal-record-page :deep(.ant-tabs-content) {
  flex: 1;
  min-height: 0;
}

.meal-record-page :deep(.ant-tabs-tabpane) {
  height: 100%;
}
</style>
