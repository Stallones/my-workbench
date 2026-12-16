<script lang="ts" setup>
import type { MatrixFocus, MatrixTotals, SplitSummary } from '../model';

import { computed } from 'vue';

import {
  combineSplitTotals,
  formatCount,
  formatHours,
  getAttendancePersonCount,
} from '../model';

interface SummaryCard {
  confirmedValue: string;
  key: string;
  label: string;
  note?: string;
  totalUnit: string;
  totalValue: string;
  unconfirmedValue: string;
}

const props = defineProps<{
  focus: MatrixFocus;
  filtered: boolean;
  totals: SplitSummary;
}>();

function createCard(
  key: string,
  label: string,
  total: string,
  unit: string,
  confirmed: string,
  unconfirmed: string,
  note?: string,
): SummaryCard {
  return {
    key,
    label,
    totalValue: total,
    totalUnit: unit,
    confirmedValue: confirmed,
    unconfirmedValue: unconfirmed,
    note,
  };
}

function attendanceCountText(totals: MatrixTotals): string {
  return formatCount(getAttendancePersonCount(totals));
}

const cards = computed<SummaryCard[]>(() => {
  const total = combineSplitTotals(props.totals);
  const { confirmed, unconfirmed } = props.totals;
  const result: SummaryCard[] = [];

  if (props.focus !== 'meal') {
    result.push(
      createCard(
        'attendance',
        '出勤人次',
        attendanceCountText(total),
        '人次',
        attendanceCountText(confirmed),
        attendanceCountText(unconfirmed),
        `全天 ${formatCount(total.fullDays)} · 半天 ${formatCount(total.halfDays)} · 请假 ${formatCount(total.leaveDays)} 不计`,
      ),
      createCard(
        'normalHours',
        '正常工时',
        formatHours(total.normalHours),
        '小时',
        formatHours(confirmed.normalHours),
        formatHours(unconfirmed.normalHours),
      ),
      createCard(
        'overtimeHours',
        '加班工时',
        formatHours(total.overtimeHours),
        '小时',
        formatHours(confirmed.overtimeHours),
        formatHours(unconfirmed.overtimeHours),
      ),
    );
  }

  if (props.focus !== 'attendance') {
    result.push(
      createCard(
        'lunch',
        '中餐人次',
        formatCount(total.lunchPortions),
        '人次',
        formatCount(confirmed.lunchPortions),
        formatCount(unconfirmed.lunchPortions),
      ),
      createCard(
        'dinner',
        '晚餐人次',
        formatCount(total.dinnerPortions),
        '人次',
        formatCount(confirmed.dinnerPortions),
        formatCount(unconfirmed.dinnerPortions),
      ),
    );
  }

  return result;
});
</script>

<template>
  <section class="amm-summary-grid" aria-label="月度出勤餐次合计">
    <article
      v-for="card in cards"
      :key="card.key"
      class="amm-summary-card"
      :data-metric="card.key"
    >
      <div class="amm-summary-card__head">
        <span class="amm-summary-card__label">{{ card.label }}</span>
        <span v-if="filtered" class="amm-summary-card__filter">当前筛选</span>
      </div>

      <div class="amm-summary-card__value">
        <strong>{{ card.totalValue }}</strong>
        <span>{{ card.totalUnit }}</span>
      </div>

      <div class="amm-summary-card__states">
        <span data-state="confirmed">
          <i aria-hidden="true"></i>
          已确认 {{ card.confirmedValue }}
        </span>
        <span data-state="unconfirmed">
          <i aria-hidden="true"></i>
          待确认 {{ card.unconfirmedValue }}
        </span>
      </div>

      <p v-if="card.note" class="amm-summary-card__note">{{ card.note }}</p>
    </article>
  </section>
</template>
