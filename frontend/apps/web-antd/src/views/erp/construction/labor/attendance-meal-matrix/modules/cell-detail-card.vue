<script lang="ts" setup>
import type { CellParts, MatrixDay } from '../model';

import { computed } from 'vue';

import {
  formatHours,
  formatQuantity,
  getAttendanceTypeDisplay,
  getCellTone,
  getConfirmationLabel,
  getRecordConfirmation,
} from '../model';

const props = defineProps<{
  day: MatrixDay;
  parts: CellParts;
  pinned: boolean;
  workerName: string;
}>();

const attendance = computed(() => props.parts.attendance);
const lunch = computed(() => props.parts.lunch);
const dinner = computed(() => props.parts.dinner);
const attendanceType = computed(() =>
  getAttendanceTypeDisplay(attendance.value?.attendanceType),
);
const attendanceConfirmation = computed(() =>
  getRecordConfirmation(attendance.value?.status),
);
const attendanceTone = computed(() =>
  getCellTone(attendanceConfirmation.value, 'attendance'),
);
const lunchConfirmation = computed(() =>
  getRecordConfirmation(lunch.value?.status),
);
const lunchTone = computed(() =>
  getCellTone(lunchConfirmation.value, 'meal'),
);
const dinnerConfirmation = computed(() =>
  getRecordConfirmation(dinner.value?.status),
);
const dinnerTone = computed(() =>
  getCellTone(dinnerConfirmation.value, 'meal'),
);

function displayRemark(remark?: null | string) {
  const value = remark?.trim();
  return value || '无备注';
}
</script>

<template>
  <article class="amm-detail-card">
    <header class="amm-detail-head">
      <div>
        <div class="amm-detail-worker">{{ workerName }}</div>
        <div class="amm-detail-date">
          {{ day.date }}
          <span v-if="day.weekdayLabel">· {{ day.weekdayLabel }}</span>
        </div>
      </div>
    </header>

    <section
      v-if="attendance"
      class="amm-detail-section"
      :data-state="attendanceConfirmation"
      :data-tone="attendanceTone"
    >
      <div class="amm-detail-section-head">
        <span class="amm-detail-section-title">出勤</span>
        <span
          class="amm-record-state"
          :data-state="attendanceConfirmation"
          :data-tone="attendanceTone"
        >
          <i aria-hidden="true"></i>
          {{ getConfirmationLabel(attendanceConfirmation) }}
        </span>
      </div>
      <dl class="amm-detail-grid">
        <div class="amm-detail-field">
          <dt>类型</dt>
          <dd>{{ attendanceType.label }}</dd>
        </div>
        <div class="amm-detail-field">
          <dt>正常工时</dt>
          <dd class="amm-tabular">
            {{ formatHours(attendance.normalHours) }} 小时
          </dd>
        </div>
        <div class="amm-detail-field">
          <dt>加班工时</dt>
          <dd class="amm-tabular">
            {{ formatHours(attendance.overtimeHours) }} 小时
          </dd>
        </div>
        <div class="amm-detail-field amm-detail-field--full">
          <dt>备注</dt>
          <dd class="amm-detail-remark">
            {{ displayRemark(attendance.remark) }}
          </dd>
        </div>
      </dl>
    </section>

    <section
      v-if="lunch"
      class="amm-detail-section"
      :data-state="lunchConfirmation"
      :data-tone="lunchTone"
    >
      <div class="amm-detail-section-head">
        <span class="amm-detail-section-title">中餐</span>
        <span
          class="amm-record-state"
          :data-state="lunchConfirmation"
          :data-tone="lunchTone"
        >
          <i aria-hidden="true"></i>
          {{ getConfirmationLabel(lunchConfirmation) }}
        </span>
      </div>
      <dl class="amm-detail-grid">
        <div class="amm-detail-field">
          <dt>人次</dt>
          <dd class="amm-tabular">
            {{ formatQuantity(lunch.mealPortions) }} 人次
          </dd>
        </div>
        <div class="amm-detail-field amm-detail-field--full">
          <dt>备注</dt>
          <dd class="amm-detail-remark">{{ displayRemark(lunch.remark) }}</dd>
        </div>
      </dl>
    </section>

    <section
      v-if="dinner"
      class="amm-detail-section"
      :data-state="dinnerConfirmation"
      :data-tone="dinnerTone"
    >
      <div class="amm-detail-section-head">
        <span class="amm-detail-section-title">晚餐</span>
        <span
          class="amm-record-state"
          :data-state="dinnerConfirmation"
          :data-tone="dinnerTone"
        >
          <i aria-hidden="true"></i>
          {{ getConfirmationLabel(dinnerConfirmation) }}
        </span>
      </div>
      <dl class="amm-detail-grid">
        <div class="amm-detail-field">
          <dt>人次</dt>
          <dd class="amm-tabular">
            {{ formatQuantity(dinner.mealPortions) }} 人次
          </dd>
        </div>
        <div class="amm-detail-field amm-detail-field--full">
          <dt>备注</dt>
          <dd class="amm-detail-remark">{{ displayRemark(dinner.remark) }}</dd>
        </div>
      </dl>
    </section>

    <footer v-if="pinned" class="amm-detail-foot">点击外部或按 Esc 收起</footer>
  </article>
</template>
