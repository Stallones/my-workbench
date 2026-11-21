<script lang="ts" setup>
import { Page } from '@vben/common-ui';

import PayablePage from './payable-page.vue';

/** 统一应付台账（独立入口，聚合页复用内容组件） */
defineOptions({ name: 'ErpConstructionFinancePayable' });
</script>

<template>
  <Page auto-content-height>
    <PayablePage />
  </Page>
</template>
