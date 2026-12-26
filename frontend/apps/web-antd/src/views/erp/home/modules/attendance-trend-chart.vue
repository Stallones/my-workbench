<script lang="ts" setup>
import type { EChartsOption, EchartsUIType } from '@vben/plugins/echarts';

import type { ErpOverviewApi } from '#/api/erp/statistics/overview';

import { ref, watch } from 'vue';

import { EchartsUI, useEcharts } from '@vben/plugins/echarts';

import { Card } from 'ant-design-vue';

interface Props {
  attendanceTrend?: ErpOverviewApi.AttendanceTrendItem[];
  title?: string;
}

const props = withDefaults(defineProps<Props>(), {
  attendanceTrend: () => [],
  title: '近 7 天出勤人数趋势',
});

const chartRef = ref<EchartsUIType>();
const { renderEcharts } = useEcharts(chartRef);

const baseOptions: EChartsOption = {
  grid: {
    bottom: 20,
    containLabel: true,
    left: 20,
    right: 24,
    top: 36,
  },
  series: [
    {
      barMaxWidth: 36,
      data: [],
      itemStyle: {
        borderRadius: [4, 4, 0, 0],
      },
      name: '出勤人数',
      type: 'bar',
    },
  ],
  tooltip: {
    axisPointer: {
      type: 'shadow',
    },
    padding: [5, 10],
    trigger: 'axis',
  },
  xAxis: {
    axisTick: {
      show: false,
    },
    data: [],
    type: 'category',
  },
  yAxis: {
    axisTick: {
      show: false,
    },
    minInterval: 1,
    type: 'value',
  },
};

watch(
  () => props.attendanceTrend,
  (list) => {
    if (!list || list.length === 0) {
      return;
    }
    const xAxisData = list.map((item) => item.date.slice(5));
    const seriesData = list.map((item) => item.headcount ?? 0);
    renderEcharts({
      ...baseOptions,
      series: [
        {
          ...(baseOptions.series as Record<string, any>[])[0],
          data: seriesData,
        },
      ],
      xAxis: {
        ...baseOptions.xAxis,
        data: xAxisData,
      },
    });
  },
  { deep: true, immediate: true },
);
</script>

<template>
  <Card>
    <template #title>
      <span>{{ title }}</span>
    </template>
    <EchartsUI ref="chartRef" />
  </Card>
</template>
