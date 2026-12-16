<script lang="ts" setup>
import type { MatrixFocus, SplitSummary } from '../model';

import { computed } from 'vue';

import {
  combineSplitTotals,
  formatCount,
  formatHours,
  getAttendancePersonCount,
} from '../model';

interface WorkerMetric {
  ariaLabel: string;
  key: string;
  label: string;
  value: string;
}

const props = defineProps<{
  focus: MatrixFocus;
  split: SplitSummary;
}>();

const metrics = computed<WorkerMetric[]>(() => {
  const total = combineSplitTotals(props.split);
  const result: WorkerMetric[] = [];

  if (props.focus !== 'meal') {
    const attendance = getAttendancePersonCount(total);
    const normalHours = formatHours(total.normalHours);
    const overtimeHours = formatHours(total.overtimeHours);
    result.push(
      {
        key: 'attendance',
        label: '出勤',
        value: `${formatCount(attendance)} 人次`,
        ariaLabel: `出勤 ${formatCount(attendance)} 人次`,
      },
      {
        key: 'normalHours',
        label: '工时',
        value: `${normalHours}h`,
        ariaLabel: `正常工时 ${normalHours} 小时`,
      },
      {
        key: 'overtimeHours',
        label: '加班',
        value: `${overtimeHours}h`,
        ariaLabel: `加班工时 ${overtimeHours} 小时`,
      },
    );
  }

  if (props.focus !== 'attendance') {
    const lunch = formatCount(total.lunchPortions);
    const dinner = formatCount(total.dinnerPortions);
    result.push(
      {
        key: 'lunch',
        label: '中餐',
        value: `${lunch} 人次`,
        ariaLabel: `中餐 ${lunch} 人次`,
      },
      {
        key: 'dinner',
        label: '晚餐',
        value: `${dinner} 人次`,
        ariaLabel: `晚餐 ${dinner} 人次`,
      },
    );
  }

  return result;
});
</script>

<template>
  <div
    class="amm-worker-totals"
    :data-metrics="metrics.length"
    aria-label="该工人月度合计"
  >
    <span
      v-for="metric in metrics"
      :key="metric.key"
      class="amm-worker-metric"
      :title="metric.ariaLabel"
    >
      <span class="amm-worker-metric__label">{{ metric.label }}</span>
      <span class="amm-worker-metric__value">{{ metric.value }}</span>
    </span>
  </div>
</template>
