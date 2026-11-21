<script lang="ts" setup>
import { Page } from '@vben/common-ui';

import RetentionPage from './retention-page.vue';

/** 质保金（独立入口，聚合页复用内容组件） */
defineOptions({ name: 'ErpConstructionFinanceRetention' });
</script>

<template>
  <Page auto-content-height>
    <RetentionPage />
  </Page>
</template>
