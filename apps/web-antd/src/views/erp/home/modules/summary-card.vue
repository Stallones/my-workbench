<script lang="ts" setup>
import type { AnalysisOverviewItem } from '@vben/common-ui';

import { computed } from 'vue';

import { AnalysisOverview } from '@vben/common-ui';
import { SvgBellIcon, SvgCakeIcon, SvgCardIcon } from '@vben/icons';

interface Props {
  purchaseSummary?: {
    monthPrice?: number;
    todayPrice?: number;
    yearPrice?: number;
    yesterdayPrice?: number;
  };
}

const props = withDefaults(defineProps<Props>(), {
  purchaseSummary: () => ({}),
});

/** 概览数据（采购口径） */
const overviewItems = computed<AnalysisOverviewItem[]>(() => [
  {
    icon: SvgCardIcon,
    title: '今日采购',
    value: props.purchaseSummary?.todayPrice || 0,
    totalTitle: '本年累计',
    totalValue: props.purchaseSummary?.yearPrice || 0,
  },
  {
    icon: SvgCakeIcon,
    title: '昨日采购',
    value: props.purchaseSummary?.yesterdayPrice || 0,
    totalTitle: '本年累计',
    totalValue: props.purchaseSummary?.yearPrice || 0,
  },
  {
    icon: SvgBellIcon,
    title: '本月采购',
    value: props.purchaseSummary?.monthPrice || 0,
    totalTitle: '本年累计',
    totalValue: props.purchaseSummary?.yearPrice || 0,
  },
]);
</script>

<template>
  <AnalysisOverview :items="overviewItems" />
</template>
