<script lang="ts" setup>
import { Page } from '@vben/common-ui';

import ProjectProfitPage from './project-profit-page.vue';

/** 项目毛利报表（独立入口，聚合页复用内容组件） */
defineOptions({ name: 'ErpConstructionReportProjectProfit' });
</script>

<template>
  <Page auto-content-height>
    <ProjectProfitPage />
  </Page>
</template>
