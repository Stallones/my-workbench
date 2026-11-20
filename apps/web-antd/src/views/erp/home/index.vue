<script lang="ts" setup>
import type { ErpPurchaseStatisticsApi } from '#/api/erp/statistics/purchase';

import { onMounted, ref } from 'vue';

import { DocAlert, Page } from '@vben/common-ui';

import { Spin } from 'ant-design-vue';

import { getPurchaseSummary } from '#/api/erp/statistics/purchase';

import SummaryCard from './modules/summary-card.vue';
import TimeSummaryChart from './modules/time-summary-chart.vue';

/** ERP 首页 */
defineOptions({ name: 'ErpHome' });

const loading = ref(false); // 加载中
const purchaseSummary = ref<ErpPurchaseStatisticsApi.PurchaseSummaryRespVO>();

onMounted(async () => {
  loading.value = true;
  try {
    purchaseSummary.value = await getPurchaseSummary();
  } finally {
    loading.value = false;
  }
});
</script>

<template>
  <Page>
    <template #doc>
      <DocAlert
        title="ERP 手册（功能开启）"
        url="https://doc.iocoder.cn/erp/build/"
      />
    </template>

    <Spin :spinning="loading">
      <div class="flex flex-col gap-4">
        <!-- 采购的全局统计 -->
        <SummaryCard :purchase-summary="purchaseSummary" />

        <!-- 采购的时段统计 -->
        <TimeSummaryChart title="采购统计" />
      </div>
    </Spin>
  </Page>
</template>
