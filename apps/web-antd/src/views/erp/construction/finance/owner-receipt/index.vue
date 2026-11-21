<script lang="ts" setup>
import { Page } from '@vben/common-ui';

import OwnerReceiptPage from './owner-receipt-page.vue';

/** 甲方收款（独立入口，聚合页复用内容组件） */
defineOptions({ name: 'ErpConstructionFinanceOwnerReceipt' });
</script>

<template>
  <Page auto-content-height>
    <OwnerReceiptPage />
  </Page>
</template>
