<script lang="ts" setup>
import type { EChartsOption, EchartsUIType } from '@vben/plugins/echarts';

import type { ErpPurchaseStatisticsApi } from '#/api/erp/statistics/purchase';

import { onMounted, ref, watch } from 'vue';

import { EchartsUI, useEcharts } from '@vben/plugins/echarts';

import { Card } from 'ant-design-vue';

import { getPurchaseTimeSummary } from '#/api/erp/statistics/purchase';

interface Props {
  title: string;
}

const props = defineProps<Props>();

/** 采购时段统计 */
const purchaseTimeSummaryList =
  ref<ErpPurchaseStatisticsApi.PurchaseTimeSummaryRespVO[]>();

const chartRef = ref<EchartsUIType>();
const { renderEcharts } = useEcharts(chartRef);

/** 折线图配置 */
const lineChartOptions: EChartsOption = {
  grid: {
    left: 20,
    right: 20,
    bottom: 20,
    top: 80,
    containLabel: true,
  },
  legend: {
    top: 50,
  },
  series: [
    {
      name: '采购金额',
      type: 'line',
      smooth: true,
      areaStyle: {},
      data: [],
    },
  ],
  toolbox: {
    feature: {
      dataZoom: {
        yAxisIndex: false,
      },
      brush: {
        type: ['lineX', 'clear'],
      },
      saveAsImage: {
        show: true,
        name: props.title,
      },
    },
  },
  tooltip: {
    trigger: 'axis',
    axisPointer: {
      type: 'cross',
    },
    padding: [5, 10],
  },
  xAxis: {
    type: 'category',
    boundaryGap: false,
    axisTick: {
      show: false,
    },
    data: [],
  },
  yAxis: {
    axisTick: {
      show: false,
    },
  },
};

/** 初始化数据 */
const initData = async () => {
  purchaseTimeSummaryList.value = await getPurchaseTimeSummary();
};

/** 监听数据变化并更新图表 */
watch(
  () => purchaseTimeSummaryList.value,
  (val) => {
    if (!val || val.length === 0) {
      return;
    }
    const xAxisData = val.map((item) => item.time);
    const seriesData = val.map((item) => item.price);
    const options = {
      ...lineChartOptions,
      xAxis: {
        ...lineChartOptions.xAxis,
        data: xAxisData,
      },
      series: [
        {
          ...(lineChartOptions.series as any)[0],
          data: seriesData,
        },
      ],
    };
    renderEcharts(options);
  },
  { immediate: true },
);

/** 组件挂载时初始化数据 */
onMounted(() => {
  initData();
});
</script>

<template>
  <Card>
    <template #title>
      <span>{{ title }}</span>
    </template>
    <!-- 折线图 -->
    <EchartsUI ref="chartRef" />
  </Card>
</template>
