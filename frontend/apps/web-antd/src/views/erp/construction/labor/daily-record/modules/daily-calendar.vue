<script lang="ts" setup>
import type { Dayjs } from 'dayjs';

import type { ErpConstructionMealApi } from '#/api/erp/construction/labor/meal-record';

import type { StatusMeta } from '../types';

import { computed } from 'vue';

import { Button, Calendar, Card } from 'ant-design-vue';
import dayjs from 'dayjs';

import {
  getMealStatusMeta,
  getStatusToneClass,
  getWorkLogStatusMeta,
} from '../utils';

const props = withDefaults(
  defineProps<{
    canQueryAttendance: boolean;
    canQueryMeal: boolean;
    collapsed: boolean;
    attendanceStatusMeta: StatusMeta;
    dinnerStatusMeta: StatusMeta;
    error?: string;
    loading: boolean;
    lunchStatusMeta: StatusMeta;
    mealStatuses: Record<string, ErpConstructionMealApi.MealRecordMonthStatus>;
    month: string;
    selectedDate: string;
    workLogStatuses: Record<string, number>;
  }>(),
  {
    error: '',
  },
);

const emit = defineEmits<{
  'date-select': [date: string];
  'month-change': [month: string];
  retry: [];
  'toggle-collapsed': [];
}>();

const calendarValue = computed(() => dayjs(props.selectedDate));

const attendanceLegend = [
  { className: getStatusToneClass('neutral'), label: '未登记' },
  { className: getStatusToneClass('draft'), label: '草稿' },
  { className: getStatusToneClass('submitted'), label: '待确认' },
  { className: getStatusToneClass('confirmed'), label: '已确认' },
];

const mealLegend = [
  { className: getStatusToneClass('neutral'), label: '未登记' },
  { className: getStatusToneClass('draft'), label: '草稿' },
  { className: getStatusToneClass('confirmed'), label: '已入应付' },
];

function getAttendanceStatus(date: Dayjs) {
  return props.workLogStatuses[date.format('YYYY-MM-DD')];
}

function getLunchStatus(date: Dayjs) {
  return props.mealStatuses[date.format('YYYY-MM-DD')]?.lunchStatus;
}

function getDinnerStatus(date: Dayjs) {
  return props.mealStatuses[date.format('YYYY-MM-DD')]?.dinnerStatus;
}

function getAttendanceDotClass(date: Dayjs) {
  if (!props.canQueryAttendance) {
    return getStatusToneClass('neutral');
  }
  return getStatusToneClass(
    getWorkLogStatusMeta(getAttendanceStatus(date)).tone,
  );
}

function getLunchDotClass(date: Dayjs) {
  if (!props.canQueryMeal) {
    return getStatusToneClass('neutral');
  }
  return getStatusToneClass(getMealStatusMeta(getLunchStatus(date)).tone);
}

function getDinnerDotClass(date: Dayjs) {
  if (!props.canQueryMeal) {
    return getStatusToneClass('neutral');
  }
  return getStatusToneClass(getMealStatusMeta(getDinnerStatus(date)).tone);
}

function getCellTitle(date: Dayjs) {
  const dateText = date.format('YYYY-MM-DD');
  const attendanceText = props.canQueryAttendance
    ? getWorkLogStatusMeta(getAttendanceStatus(date)).label
    : '无权限';
  const lunchText = props.canQueryMeal
    ? getMealStatusMeta(getLunchStatus(date)).label
    : '无权限';
  const dinnerText = props.canQueryMeal
    ? getMealStatusMeta(getDinnerStatus(date)).label
    : '无权限';
  return `${dateText}\n考勤：${attendanceText}\n中餐：${lunchText}\n晚餐：${dinnerText}`;
}

function handleSelect(date: Dayjs | string) {
  emit('date-select', dayjs(date).format('YYYY-MM-DD'));
}

function handlePanelChange(date: Dayjs | string) {
  const nextMonth = dayjs(date).format('YYYY-MM');
  if (nextMonth !== props.month) {
    emit('month-change', nextMonth);
  }
}
</script>

<template>
  <div
    v-if="collapsed"
    class="flex h-full w-11 shrink-0 flex-col items-center justify-between rounded-md border border-border bg-card py-2"
  >
    <Button
      size="small"
      type="text"
      class="px-1"
      title="展开月历"
      @click="emit('toggle-collapsed')"
    >
      展开
    </Button>
    <div class="daily-calendar-collapsed-label text-xs text-muted-foreground">
      {{ month }}
    </div>
    <div class="flex flex-col items-center gap-1.5">
      <span class="text-[10px] text-muted-foreground">考</span>
      <span
        class="size-2 rounded-full"
        :class="getStatusToneClass(attendanceStatusMeta.tone)"
        :title="`考勤：${attendanceStatusMeta.label}`"
      ></span>
      <span class="text-[10px] text-muted-foreground">中</span>
      <span
        class="size-2 rounded-full"
        :class="getStatusToneClass(lunchStatusMeta.tone)"
        :title="`中餐：${lunchStatusMeta.label}`"
      ></span>
      <span class="text-[10px] text-muted-foreground">晚</span>
      <span
        class="size-2 rounded-full"
        :class="getStatusToneClass(dinnerStatusMeta.tone)"
        :title="`晚餐：${dinnerStatusMeta.label}`"
      ></span>
    </div>
  </div>

  <Card
    v-else
    size="small"
    class="flex h-full min-w-0 flex-col"
    :body-style="{
      display: 'flex',
      flexDirection: 'column',
      flex: '1 1 0',
      minHeight: 0,
      overflow: 'auto',
      padding: '8px',
    }"
  >
    <template #title>
      <div class="flex items-center gap-2">
        <span>月度状态</span>
        <span class="text-xs font-normal text-muted-foreground">{{
          month
        }}</span>
        <span v-if="loading" class="text-xs font-normal text-muted-foreground">
          加载中...
        </span>
      </div>
    </template>
    <template #extra>
      <Button
        size="small"
        type="text"
        title="收起月历"
        @click="emit('toggle-collapsed')"
      >
        收起
      </Button>
    </template>

    <div
      v-if="error"
      class="mb-2 flex items-center justify-between gap-2 rounded border border-amber-500/30 bg-amber-500/10 px-2 py-1 text-xs text-amber-700 dark:text-amber-300"
    >
      <span>{{ error }}</span>
      <Button
        size="small"
        type="link"
        class="!h-auto !px-1"
        @click="emit('retry')"
      >
        重试
      </Button>
    </div>

    <Calendar
      :value="calendarValue"
      :fullscreen="false"
      class="daily-calendar"
      @panel-change="handlePanelChange"
      @select="handleSelect"
    >
      <template #dateFullCellRender="{ current }">
        <div
          class="ant-picker-cell-inner ant-picker-calendar-date daily-cal-cell"
          :class="{
            'daily-cal-cell--outside': current.format('YYYY-MM') !== month,
          }"
          :title="getCellTitle(current)"
        >
          <span class="daily-cal-num">{{ current.date() }}</span>
          <span
            class="daily-cal-attendance-dot"
            :class="getAttendanceDotClass(current)"
          ></span>
          <span class="daily-cal-meal-dots">
            <span
              class="daily-cal-meal-dot"
              :class="getLunchDotClass(current)"
            ></span>
            <span
              class="daily-cal-meal-dot"
              :class="getDinnerDotClass(current)"
            ></span>
          </span>
        </div>
      </template>
    </Calendar>

    <div
      class="mt-2 shrink-0 space-y-1 text-[11px] leading-5 text-muted-foreground"
    >
      <div class="flex flex-wrap items-center gap-x-2 gap-y-1">
        <span class="font-medium text-foreground">考勤</span>
        <span
          v-for="item in attendanceLegend"
          :key="item.label"
          class="inline-flex items-center gap-1"
        >
          <span
            class="inline-block size-2 rounded-full"
            :class="item.className"
          ></span>
          {{ item.label }}
        </span>
        <span v-if="!canQueryAttendance" class="text-amber-600 dark:text-amber-400">无权限</span>
      </div>
      <div class="flex flex-wrap items-center gap-x-2 gap-y-1">
        <span class="font-medium text-foreground">餐费</span>
        <span class="inline-flex items-center gap-1">
          <span
            class="inline-block size-1.5 rounded-full bg-muted-foreground/60"
          ></span>
          左点中餐
        </span>
        <span class="inline-flex items-center gap-1">
          <span
            class="inline-block size-1.5 rounded-full bg-muted-foreground/60"
          ></span>
          右点晚餐
        </span>
        <span
          v-for="item in mealLegend"
          :key="item.label"
          class="inline-flex items-center gap-1"
        >
          <span
            class="inline-block size-2 rounded-full"
            :class="item.className"
          ></span>
          {{ item.label }}
        </span>
        <span v-if="!canQueryMeal" class="text-amber-600 dark:text-amber-400">无权限</span>
      </div>
    </div>
  </Card>
</template>

<style scoped>
.daily-calendar-collapsed-label {
  writing-mode: vertical-rl;
  letter-spacing: 0.2em;
}

.daily-calendar :deep(.ant-picker-cell) {
  padding: 2px 0;
  vertical-align: middle;
}

.daily-calendar :deep(.daily-cal-cell) {
  display: inline-flex;
  flex-direction: column;
  gap: 2px;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 42px;
  padding: 0;
  margin: 0 auto;
  line-height: 1;
  border: 1px solid transparent;
  border-radius: 6px;
}

.daily-calendar :deep(.daily-cal-num) {
  font-size: 13px;
  line-height: 15px;
}

.daily-calendar :deep(.daily-cal-attendance-dot) {
  display: inline-block;
  flex-shrink: 0;
  width: 6px;
  height: 6px;
  border-radius: 9999px;
}

.daily-calendar :deep(.daily-cal-meal-dots) {
  display: inline-flex;
  gap: 3px;
  align-items: center;
}

.daily-calendar :deep(.daily-cal-meal-dot) {
  display: inline-block;
  flex-shrink: 0;
  width: 5px;
  height: 5px;
  border-radius: 9999px;
}

.daily-calendar :deep(.daily-cal-cell--outside) {
  color: hsl(var(--muted-foreground));
  opacity: 0.52;
}

.daily-calendar :deep(.ant-picker-cell-today .daily-cal-cell) {
  border-color: var(--ant-color-primary, #1677ff);
}

.daily-calendar :deep(.ant-picker-cell-selected .daily-cal-cell) {
  color: var(--ant-color-primary, #1677ff);
  background-color: var(--ant-color-primary-bg, rgb(22 119 255 / 10%));
  border-color: var(--ant-color-primary, #1677ff);
}
</style>
