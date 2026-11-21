<script lang="ts" setup>
import { Page } from '@vben/common-ui';

import ProjectCostPage from './project-cost-page.vue';

/** 项目成本台账（独立入口，聚合页复用内容组件） */
defineOptions({ name: 'ErpConstructionFinanceProjectCost' });
</script>

<template>
  <Page auto-content-height>
    <ProjectCostPage />
  </Page>
</template>
