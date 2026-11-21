<script lang="ts" setup>
import { Page } from '@vben/common-ui';

import PaymentPage from './payment-page.vue';

/** 付款管理（独立入口，聚合页复用内容组件） */
defineOptions({ name: 'ErpConstructionFinancePayment' });
</script>

<template>
  <Page auto-content-height>
    <PaymentPage />
  </Page>
</template>
