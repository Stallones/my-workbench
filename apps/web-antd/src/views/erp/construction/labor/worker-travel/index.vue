<script lang="ts" setup>
import ReimbursePage from '../../finance/reimburse/reimburse-page.vue';

/** 工人车船杂费（复用报销页，固定费用类型 WORKER_TRAVEL） */
defineOptions({ name: 'ErpConstructionLaborWorkerTravel' });
</script>

<template>
  <ReimbursePage
    title="工人车船杂费"
    expense-category="WORKER_TRAVEL"
    :default-pay-with-salary="true"
  />
</template>
