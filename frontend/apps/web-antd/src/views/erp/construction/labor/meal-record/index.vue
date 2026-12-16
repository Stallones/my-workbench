<script lang="ts" setup>
import type { ErpConstructionMealApi } from '#/api/erp/construction/labor/meal-record';

import { useRouter } from 'vue-router';

import { Page } from '@vben/common-ui';

import { toDateString } from '../constants';
import RecordListTab from './modules/record-list-tab.vue';

defineOptions({ name: 'ErpConstructionLaborMealRecord' });

const router = useRouter();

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
    <div class="meal-record-page h-full min-h-0 px-2 pt-1">
      <RecordListTab @edit-record="handleEditRecord" />
    </div>
  </Page>
</template>
