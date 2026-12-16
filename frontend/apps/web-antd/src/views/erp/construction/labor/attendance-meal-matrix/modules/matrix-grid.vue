<script lang="ts" setup>
import type {
  CellParts,
  MatrixDay,
  MatrixFocus,
  MatrixWorker,
  RecordConfirmation,
  SplitSummary,
} from '../model';

import {
  computed,
  nextTick,
  onBeforeUnmount,
  onMounted,
  ref,
  watch,
} from 'vue';

import { Input } from 'ant-design-vue';

import {
  createEmptySplit,
  EMPTY_CELL_PARTS,
  filterWorkersByName,
  formatHours,
  formatQuantity,
  getCellTone,
  getAttendanceCellMark,
  getAttendanceTypeDisplay,
  getCellKey,
  getConfirmationLabel,
  getRecordConfirmation,
  isDateInWorkerRange,
  toNumber,
} from '../model';
import CellDetailCard from './cell-detail-card.vue';
import WorkerTotals from './worker-totals.vue';

interface RenderCell {
  ariaLabel: string;
  attendanceMark: string;
  attendanceState: RecordConfirmation | null;
  available: boolean;
  day: MatrixDay;
  dinnerState: RecordConfirmation | null;
  hasOvertime: boolean;
  key: string;
  lunchState: RecordConfirmation | null;
  parts: CellParts;
}

interface RenderRow {
  cells: RenderCell[];
  totals: SplitSummary;
  worker: MatrixWorker;
}

interface ActiveCell {
  anchorEl: HTMLElement;
  day: MatrixDay;
  key: string;
  parts: CellParts;
  worker: MatrixWorker;
}

interface OverlayPlacement {
  arrowLeft: number;
  left: number;
  maxHeight: number;
  placement: 'above' | 'below';
  top: number;
  width: number;
}

const props = defineProps<{
  cellParts: Map<string, CellParts>;
  days: MatrixDay[];
  focus: MatrixFocus;
  totalsFirst?: boolean;
  workerTotals: Map<number, SplitSummary>;
  workers: MatrixWorker[];
}>();

const VIEWPORT_MARGIN = 12;
const OVERLAY_GAP = 8;
const OVERLAY_MAX_WIDTH = 360;
const OVERLAY_ESTIMATED_HEIGHT = 300;
const OVERLAY_MIN_HEIGHT = 140;
const HOVER_CLOSE_DELAY = 140;

const keyword = ref('');
const matrixRef = ref<HTMLElement | null>(null);
const overlayRef = ref<HTMLElement | null>(null);
const overlayScrollRef = ref<HTMLElement | null>(null);
const pinnedCell = ref<ActiveCell | null>(null);
const hoveredCell = ref<ActiveCell | null>(null);
const overlayPlacement = ref<OverlayPlacement>({
  arrowLeft: 24,
  left: 0,
  maxHeight: 480,
  placement: 'below',
  top: 0,
  width: OVERLAY_MAX_WIDTH,
});

let hoverCloseTimer: ReturnType<typeof setTimeout> | undefined;

const activeCell = computed(() => pinnedCell.value ?? hoveredCell.value);

function buildCellAriaLabel(
  worker: MatrixWorker,
  day: MatrixDay,
  parts: CellParts,
): string {
  const base = `${worker.workerName} ${day.date} ${day.weekdayLabel}`.trim();
  if (!parts.hasVisibleRecord) {
    return parts.filterHidden ? `${base} 当前筛选无记录` : `${base} 未登记`;
  }

  const items: string[] = [];
  if (parts.attendance) {
    items.push(
      `${getAttendanceTypeDisplay(parts.attendance.attendanceType).label}，${getConfirmationLabel(getRecordConfirmation(parts.attendance.status))}，正常 ${formatHours(parts.attendance.normalHours)} 小时，加班 ${formatHours(parts.attendance.overtimeHours)} 小时`,
    );
  }
  if (parts.lunch) {
    items.push(
      `中餐 ${formatQuantity(parts.lunch.mealPortions)} 人次，${getConfirmationLabel(getRecordConfirmation(parts.lunch.status))}`,
    );
  }
  if (parts.dinner) {
    items.push(
      `晚餐 ${formatQuantity(parts.dinner.mealPortions)} 人次，${getConfirmationLabel(getRecordConfirmation(parts.dinner.status))}`,
    );
  }
  return `${base}，${items.join('；')}，查看详情`;
}

const rows = computed<RenderRow[]>(() =>
  filterWorkersByName(props.workers, keyword.value).map((worker) => ({
    worker,
    totals: props.workerTotals.get(worker.workerId) ?? createEmptySplit(),
    cells: props.days.map((day) => {
      const key = getCellKey(worker.workerId, day.date);
      const available = isDateInWorkerRange(worker, day.date);
      const parts = available
        ? (props.cellParts.get(key) ?? EMPTY_CELL_PARTS)
        : EMPTY_CELL_PARTS;
      const attendance = parts.attendance;
      return {
        key,
        day,
        available,
        parts,
        attendanceMark: attendance
          ? getAttendanceCellMark(attendance.attendanceType)
          : '',
        attendanceState: attendance
          ? getRecordConfirmation(attendance.status)
          : null,
        hasOvertime:
          toNumber(attendance?.overtimeHours) > 0 &&
          getAttendanceCellMark(attendance?.attendanceType) !== '',
        lunchState: parts.lunch
          ? getRecordConfirmation(parts.lunch.status)
          : null,
        dinnerState: parts.dinner
          ? getRecordConfirmation(parts.dinner.status)
          : null,
        ariaLabel: buildCellAriaLabel(worker, day, parts),
      };
    }),
  })),
);

const overlayStyle = computed(() => ({
  left: `${overlayPlacement.value.left}px`,
  top: `${overlayPlacement.value.top}px`,
  width: `${overlayPlacement.value.width}px`,
}));

const overlayScrollStyle = computed(() => ({
  maxHeight: `${overlayPlacement.value.maxHeight}px`,
}));

const arrowStyle = computed(() => ({
  left: `${overlayPlacement.value.arrowLeft}px`,
}));

function clamp(value: number, min: number, max: number) {
  return Math.min(Math.max(value, min), max);
}

function cancelScheduledClose() {
  if (hoverCloseTimer !== undefined) {
    clearTimeout(hoverCloseTimer);
    hoverCloseTimer = undefined;
  }
}

function closeOverlay() {
  cancelScheduledClose();
  pinnedCell.value = null;
  hoveredCell.value = null;
}

function scheduleHoverClose() {
  if (pinnedCell.value) {
    return;
  }
  cancelScheduledClose();
  hoverCloseTimer = setTimeout(() => {
    hoverCloseTimer = undefined;
    if (pinnedCell.value) {
      return;
    }
    if (hoveredCell.value?.anchorEl.contains(document.activeElement)) {
      return;
    }
    hoveredCell.value = null;
  }, HOVER_CLOSE_DELAY);
}

function updateOverlayPosition(anchorEl: HTMLElement) {
  if (!anchorEl.isConnected) {
    closeOverlay();
    return;
  }

  const rect = anchorEl.getBoundingClientRect();
  const matrixRect = matrixRef.value?.getBoundingClientRect();
  const viewportWidth = window.innerWidth;
  const viewportHeight = window.innerHeight;
  const boundsTop = Math.max(
    VIEWPORT_MARGIN,
    matrixRect?.top ?? VIEWPORT_MARGIN,
  );
  const boundsBottom = Math.min(
    viewportHeight - VIEWPORT_MARGIN,
    matrixRect?.bottom ?? viewportHeight - VIEWPORT_MARGIN,
  );
  const boundsHeight = Math.max(80, boundsBottom - boundsTop);
  const width = Math.min(
    OVERLAY_MAX_WIDTH,
    Math.max(220, viewportWidth - VIEWPORT_MARGIN * 2),
  );

  let left = rect.left;
  if (left + width > viewportWidth - VIEWPORT_MARGIN) {
    left = rect.right - width;
  }
  left = clamp(
    left,
    VIEWPORT_MARGIN,
    Math.max(VIEWPORT_MARGIN, viewportWidth - width - VIEWPORT_MARGIN),
  );

  const measuredHeight = overlayScrollRef.value?.scrollHeight ?? 0;
  const naturalHeight =
    measuredHeight > 0 ? measuredHeight : OVERLAY_ESTIMATED_HEIGHT;
  const spaceBelow = boundsBottom - rect.bottom - OVERLAY_GAP;
  const spaceAbove = rect.top - boundsTop - OVERLAY_GAP;
  let placement: 'above' | 'below' = 'below';

  if (naturalHeight <= spaceBelow) {
    placement = 'below';
  } else if (naturalHeight <= spaceAbove) {
    placement = 'above';
  } else {
    placement = spaceBelow >= spaceAbove ? 'below' : 'above';
  }

  const sideSpace = placement === 'below' ? spaceBelow : spaceAbove;
  const maxHeight = clamp(
    sideSpace,
    Math.min(OVERLAY_MIN_HEIGHT, boundsHeight),
    boundsHeight,
  );
  const renderedHeight = Math.min(naturalHeight, maxHeight);
  let top =
    placement === 'below'
      ? rect.bottom + OVERLAY_GAP
      : rect.top - OVERLAY_GAP - renderedHeight;
  top = clamp(
    top,
    boundsTop,
    Math.max(boundsTop, boundsBottom - renderedHeight),
  );

  const anchorCenterX = rect.left + rect.width / 2;
  overlayPlacement.value = {
    arrowLeft: clamp(anchorCenterX - left, 18, width - 18),
    left,
    maxHeight,
    placement,
    top,
    width,
  };
}

async function refreshOverlayPosition() {
  await nextTick();
  const current = activeCell.value;
  if (current) {
    updateOverlayPosition(current.anchorEl);
  }
}

function createActiveCell(
  worker: MatrixWorker,
  cell: RenderCell,
  anchorEl: HTMLElement,
): ActiveCell {
  return {
    anchorEl,
    day: cell.day,
    key: cell.key,
    parts: cell.parts,
    worker,
  };
}

function handleCellEnter(
  worker: MatrixWorker,
  cell: RenderCell,
  event: MouseEvent,
) {
  if (pinnedCell.value) {
    return;
  }
  cancelScheduledClose();
  hoveredCell.value = createActiveCell(
    worker,
    cell,
    event.currentTarget as HTMLElement,
  );
  updateOverlayPosition(event.currentTarget as HTMLElement);
  void refreshOverlayPosition();
}

function handleCellLeave() {
  if (!pinnedCell.value) {
    scheduleHoverClose();
  }
}

function handleCellFocus(
  worker: MatrixWorker,
  cell: RenderCell,
  event: FocusEvent,
) {
  if (pinnedCell.value) {
    return;
  }
  cancelScheduledClose();
  hoveredCell.value = createActiveCell(
    worker,
    cell,
    event.currentTarget as HTMLElement,
  );
  updateOverlayPosition(event.currentTarget as HTMLElement);
  void refreshOverlayPosition();
}

function handleCellBlur(cellKey: string, event: FocusEvent) {
  const nextTarget = event.relatedTarget as Node | null;
  if (nextTarget && overlayRef.value?.contains(nextTarget)) {
    return;
  }
  if (pinnedCell.value?.key === cellKey) {
    closeOverlay();
    return;
  }
  if (hoveredCell.value?.key === cellKey) {
    hoveredCell.value = null;
  }
}

function handleCellClick(
  worker: MatrixWorker,
  cell: RenderCell,
  event: MouseEvent,
) {
  event.stopPropagation();
  cancelScheduledClose();
  if (pinnedCell.value?.key === cell.key) {
    return;
  }
  pinnedCell.value = createActiveCell(
    worker,
    cell,
    event.currentTarget as HTMLElement,
  );
  hoveredCell.value = null;
  updateOverlayPosition(event.currentTarget as HTMLElement);
  void refreshOverlayPosition();
}

function handleWindowScroll(event: Event) {
  const target = event.target;
  if (target instanceof Node && overlayRef.value?.contains(target)) {
    return;
  }
  const current = activeCell.value;
  if (!current) {
    return;
  }
  if (!current.anchorEl.isConnected) {
    closeOverlay();
    return;
  }
  updateOverlayPosition(current.anchorEl);
}

function handleWindowResize() {
  const current = activeCell.value;
  if (current) {
    updateOverlayPosition(current.anchorEl);
  }
}

function handleDocumentPointerDown(event: PointerEvent) {
  if (!pinnedCell.value) {
    return;
  }
  const target = event.target;
  if (!(target instanceof Node)) {
    return;
  }
  if (
    pinnedCell.value.anchorEl.contains(target) ||
    overlayRef.value?.contains(target)
  ) {
    return;
  }
  closeOverlay();
}

function handleDocumentKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape' && activeCell.value) {
    event.preventDefault();
    closeOverlay();
  }
}

function getWeekdayAxisLabel(label: string) {
  return label.replace(/^周/, '');
}

watch(keyword, closeOverlay);
watch(
  () => [
    props.focus,
    props.cellParts,
    props.days,
    props.workers,
  ],
  closeOverlay,
);

onMounted(() => {
  document.addEventListener('pointerdown', handleDocumentPointerDown);
  document.addEventListener('keydown', handleDocumentKeydown);
  window.addEventListener('resize', handleWindowResize);
  window.addEventListener('scroll', handleWindowScroll, true);
});

onBeforeUnmount(() => {
  cancelScheduledClose();
  document.removeEventListener('pointerdown', handleDocumentPointerDown);
  document.removeEventListener('keydown', handleDocumentKeydown);
  window.removeEventListener('resize', handleWindowResize);
  window.removeEventListener('scroll', handleWindowScroll, true);
});
</script>

<template>
  <section class="amm-matrix-panel">
    <div class="amm-matrix-toolbar">
      <div class="amm-matrix-toolbar-left">
        <div class="amm-matrix-title-group">
          <h2 class="amm-matrix-title">出勤与餐次</h2>
          <span class="amm-matrix-subtitle">
            全月 {{ days.length }} 天一屏展开 · 悬停或点击查看详情
          </span>
        </div>
        <div class="amm-matrix-legend" aria-label="颜色图例">
          <span class="amm-legend-item">
            <span class="amm-legend-swatch" data-tone="attendance"></span>
            班（已确认）
          </span>
          <span class="amm-legend-item">
            <span class="amm-legend-swatch" data-tone="overtime"></span>
            加（已确认）
          </span>
          <span class="amm-legend-item">
            <span class="amm-legend-swatch" data-tone="meal"></span>
            餐（已确认）
          </span>
          <span class="amm-legend-item">
            <span class="amm-legend-swatch" data-tone="unconfirmed"></span>
            待确认
          </span>
          <span class="amm-legend-item">
            <span class="amm-legend-swatch"></span>
            无记录
          </span>
          <span class="amm-legend-item">
            <span
              class="amm-legend-swatch amm-legend-swatch--unavailable"
            ></span>
            非在岗
          </span>
        </div>
      </div>

      <div class="amm-matrix-toolbar-right">
        <span class="amm-matrix-count">
          {{ rows.length }} / {{ workers.length }} 人
        </span>
        <Input
          v-model:value="keyword"
          allow-clear
          aria-label="搜索工人姓名"
          class="amm-worker-search"
          placeholder="搜索姓名"
          size="small"
        >
          <template #prefix>
            <svg
              class="amm-icon amm-search-icon"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="2"
              stroke-linecap="round"
              stroke-linejoin="round"
              aria-hidden="true"
            >
              <circle cx="11" cy="11" r="7" />
              <path d="m20 20-3.5-3.5" />
            </svg>
          </template>
        </Input>
      </div>
    </div>

    <div v-if="rows.length === 0" class="amm-matrix-empty" role="status">
      <span v-if="workers.length === 0">当前有效范围内暂无在岗工人</span>
      <span v-else>未找到匹配“{{ keyword.trim() }}”的工人</span>
    </div>

    <div
      v-else
      ref="matrixRef"
      class="amm-matrix-viewport"
      aria-label="出勤与餐次月度矩阵"
      role="region"
    >
      <table
        class="amm-table"
        :class="{ 'amm-table--totals-first': totalsFirst }"
      >
        <colgroup>
          <col class="amm-col-name" />
          <col v-if="totalsFirst" class="amm-col-total" />
          <col v-for="day in days" :key="`col-${day.date}`" />
          <col v-if="!totalsFirst" class="amm-col-total" />
        </colgroup>
        <thead>
          <tr>
            <th scope="col" class="amm-name-head">工人</th>
            <th v-if="totalsFirst" scope="col" class="amm-total-head">
              月合计
            </th>
            <th
              v-for="day in days"
              :key="day.date"
              scope="col"
              class="amm-day-head"
              :class="{ 'is-weekend': day.isWeekend }"
              :title="`${day.date} ${day.weekdayLabel}`"
              :aria-label="`${day.date} ${day.weekdayLabel}`"
            >
              <span class="amm-day-head-weekday">
                {{ getWeekdayAxisLabel(day.weekdayLabel) }}
              </span>
              <span class="amm-day-head-date">{{ day.dayOfMonth }}</span>
            </th>
            <th v-if="!totalsFirst" scope="col" class="amm-total-head">
              月合计
            </th>
          </tr>
        </thead>

        <tbody>
          <tr v-for="row in rows" :key="row.worker.workerId">
            <th
              scope="row"
              class="amm-name-cell"
              :title="row.worker.workerName"
            >
              {{ row.worker.workerName }}
            </th>

            <td v-if="totalsFirst" class="amm-row-total-cell">
              <WorkerTotals :focus="focus" :split="row.totals" />
            </td>

            <td
              v-for="cell in row.cells"
              :key="cell.key"
              class="amm-cell-td"
              :class="{
                'amm-cell-td--unavailable': !cell.available,
                'is-weekend': cell.day.isWeekend && cell.available,
              }"
            >
              <button
                v-if="cell.available && cell.parts.hasVisibleRecord"
                type="button"
                class="amm-cell-button"
                :class="{
                  'is-active': activeCell?.key === cell.key,
                  'is-pinned': pinnedCell?.key === cell.key,
                }"
                :aria-label="cell.ariaLabel"
                aria-haspopup="dialog"
                @mouseenter="handleCellEnter(row.worker, cell, $event)"
                @mouseleave="handleCellLeave"
                @focus="handleCellFocus(row.worker, cell, $event)"
                @blur="handleCellBlur(cell.key, $event)"
                @click="handleCellClick(row.worker, cell, $event)"
              >
                <span class="amm-cell-row" aria-hidden="true">
                  <template v-if="cell.attendanceMark">
                    <span
                      v-if="cell.hasOvertime"
                      class="amm-cell-half"
                      :data-state="cell.attendanceState"
                      :data-tone="
                        getCellTone(cell.attendanceState, 'attendance')
                      "
                    >
                      {{ cell.attendanceMark }}
                    </span>
                    <span
                      v-if="cell.hasOvertime"
                      class="amm-cell-half amm-cell-half--overtime"
                      :data-state="cell.attendanceState"
                      :data-tone="getCellTone(cell.attendanceState, 'overtime')"
                    >
                      加
                    </span>
                    <span
                      v-else
                      class="amm-cell-half amm-cell-half--full"
                      :data-state="cell.attendanceState"
                      :data-tone="
                        getCellTone(cell.attendanceState, 'attendance')
                      "
                    >
                      {{ cell.attendanceMark }}
                    </span>
                  </template>
                </span>
                <span class="amm-cell-row" aria-hidden="true">
                  <span
                    class="amm-cell-half"
                    :data-state="cell.lunchState"
                    :data-tone="getCellTone(cell.lunchState, 'meal')"
                  >
                    {{ cell.lunchState ? '中' : '' }}
                  </span>
                  <span
                    class="amm-cell-half"
                    :data-state="cell.dinnerState"
                    :data-tone="getCellTone(cell.dinnerState, 'meal')"
                  >
                    {{ cell.dinnerState ? '晚' : '' }}
                  </span>
                </span>
              </button>
              <div
                v-else
                class="amm-cell-empty"
                aria-hidden="true"
                :title="
                  !cell.available
                    ? '非在岗'
                    : cell.parts.filterHidden
                      ? '当前筛选无记录'
                      : '未登记'
                "
              ></div>
            </td>

            <td v-if="!totalsFirst" class="amm-row-total-cell">
              <WorkerTotals :focus="focus" :split="row.totals" />
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <Teleport to="body">
      <div
        v-if="activeCell"
        ref="overlayRef"
        class="amm-detail-overlay"
        :class="`amm-detail-overlay--${overlayPlacement.placement}`"
        :style="overlayStyle"
        tabindex="-1"
        role="dialog"
        :aria-label="`${activeCell.worker.workerName} ${activeCell.day.date} 出勤餐次详情`"
        @mouseenter="cancelScheduledClose"
        @mouseleave="scheduleHoverClose"
        @pointerdown.stop
        @click.stop
      >
        <span class="amm-detail-arrow" :style="arrowStyle"></span>
        <div
          ref="overlayScrollRef"
          class="amm-detail-scroll"
          :style="overlayScrollStyle"
        >
          <CellDetailCard
            :day="activeCell.day"
            :parts="activeCell.parts"
            :pinned="Boolean(pinnedCell)"
            :worker-name="activeCell.worker.workerName"
          />
        </div>
      </div>
    </Teleport>
  </section>
</template>
