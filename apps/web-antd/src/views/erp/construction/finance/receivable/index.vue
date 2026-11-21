<script lang="ts" setup>
import { Page } from '@vben/common-ui';

import ReceivablePage from './receivable-page.vue';

/** 应收台账（独立入口，聚合页复用内容组件） */
defineOptions({ name: 'ErpConstructionFinanceReceivable' });
</script>

<template>
  <Page auto-content-height>
    <ReceivablePage />
  </Page>
</template>
