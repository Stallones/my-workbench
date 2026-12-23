<script lang="ts" setup>
import type { Dayjs } from 'dayjs';

import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';
import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { computed, nextTick, onMounted, ref, watch } from 'vue';

import { useAccess } from '@vben/access';
import { Page } from '@vben/common-ui';
import { getDictOptions } from '@vben/hooks';

import {
  Button,
  Calendar,
  Card,
  Input,
  InputNumber,
  message,
  Modal,
  Select,
  Tag,
} from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  getCheckInCandidates,
  getWorkLogByDate,
  getWorkLogPage,
  getWorkTypeSimpleList,
  saveAndLockWorkLog,
} from '#/api/erp/construction/labor';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import {
  getWorkspaceFilterProjectId,
  rememberWorkspaceProject,
  resolveDefaultProjectId,
} from '#/views/erp/construction/shared/use-default-project';

import { useResizablePane } from '../../shared/use-resizable-pane';
import {
  ERP_LABOR_DICT,
  formatMoney,
  toDateString,
  WORK_LOG_STATUS_CONFIRMED,
  WORK_LOG_STATUS_DRAFT,
  WORK_LOG_STATUS_SUBMITTED,
} from '../constants';

interface EditableWorkLogItem extends ErpConstructionLaborApi.WorkLogItem {
  _rowKey: number;
}

/** 每日签到（左日历选日 + 右待签工勾选转移 + 下当日详情条目保存锁定） */
defineOptions({ name: 'ErpConstructionLaborWorkLog' });

const DAILY_HOURS = 9;
const ATTENDANCE_HOURS: Record<string, number> = {
  FULL: 9,
  HALF: 4.5,
  LEAVE: 0,
};

const { hasAccessByCodes } = useAccess();
const canEdit = computed(
  () =>
    hasAccessByCodes(['erp:work-log:create']) ||
    hasAccessByCodes(['erp:work-log:update']),
);

const projectOptions = ref<ErpConstructionProjectApi.Project[]>([]);
const workTypeOptions = ref<ErpConstructionLaborApi.WorkType[]>([]);
const attendanceOptions = ref(getDictOptions(ERP_LABOR_DICT.ATTENDANCE_TYPE));

const checkInProjectId = ref<number>();
const checkInDate = ref<string>(dayjs().format('YYYY-MM-DD'));
const visibleMonth = ref<string>(dayjs().format('YYYY-MM'));
const checkInWeather = ref<string>('');
const keyword = ref<string>('');

const candidates = ref<ErpConstructionLaborApi.CheckInCandidate[]>([]);
const currentWorkLog = ref<ErpConstructionLaborApi.WorkLog>();
const detailItems = ref<EditableWorkLogItem[]>([]);
const monthStatusMap = ref<Record<string, number>>({});

const loadingDay = ref(false);
const saving = ref(false);
const dirty = ref(false);

let rowKeySeed = 0;
let dayRequestSeq = 0;
let monthRequestSeq = 0;

const calendarValue = computed<Dayjs>(() => dayjs(checkInDate.value));

const isLocked = computed(() => {
  const status = currentWorkLog.value?.status;
  return (
    status === WORK_LOG_STATUS_SUBMITTED || status === WORK_LOG_STATUS_CONFIRMED
  );
});

const statusTagInfo = computed(() => {
  const status = currentWorkLog.value?.status;
  if (status === WORK_LOG_STATUS_CONFIRMED) {
    return { color: 'green', label: '已确认（已锁定）' };
  }
  if (status === WORK_LOG_STATUS_SUBMITTED) {
    return { color: 'blue', label: '待确认（已锁定）' };
  }
  if (status === WORK_LOG_STATUS_DRAFT) {
    return { color: 'orange', label: '草稿待保存' };
  }
  return { color: 'default', label: '未记工' };
});

const detailTotalAmount = computed(() => {
  let sum = 0;
  for (const item of detailItems.value) {
    sum += Number(item.amount ?? 0);
  }
  return sum;
});

/** 待签工工人列表：排除已转移至下栏详情条目的工人 */
const pendingCandidates = computed(() => {
  const selectedIds = new Set(
    detailItems.value
      .map((item) => item.workerId)
      .filter((id): id is number => id !== undefined),
  );
  const text = keyword.value.trim().toLowerCase();
  return candidates.value.filter((candidate) => {
    if (selectedIds.has(candidate.workerId)) {
      return false;
    }
    if (!text) {
      return true;
    }
    return (
      (candidate.workerName ?? '').toLowerCase().includes(text) ||
      (candidate.workerNo ?? '').toLowerCase().includes(text)
    );
  });
});

/** 上栏高度（可拖拽调整），默认约占可视区 48% */
const {
  paneHeight: upperPaneHeight,
  setSplitContainer,
  handleDividerPointerDown,
} = useResizablePane({
  storageKey: 'erp:work-log:checkin-height',
  defaultRatio: 0.48,
  minHeight: 330,
  bottomMinHeight: 240,
});

/** 上栏右：待签工列表（工人工种工价） */
const [PendingGrid, pendingGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: [
      { type: 'checkbox', width: 44 },
      { field: 'workerNo', title: '工号', width: 100 },
      { field: 'workerName', title: '工人', minWidth: 110 },
      { field: 'workTypeName', title: '工种', minWidth: 110 },
      {
        field: 'dailyWage',
        title: '日工价（元/天）',
        minWidth: 130,
        align: 'right',
        formatter: ({ cellValue }) =>
          Number(cellValue) > 0 ? formatMoney(cellValue) : '未设置',
      },
    ],
    data: [],
    height: 'auto',
    border: true,
    rowConfig: {
      keyField: 'workerId',
      isHover: true,
    },
    checkboxConfig: {
      highlight: true,
      checkMethod: () => !isLocked.value && canEdit.value,
    },
    pagerConfig: {
      enabled: false,
    },
    toolbarConfig: {
      enabled: false,
    },
  } as VxeTableGridOptions<ErpConstructionLaborApi.CheckInCandidate>,
});

/** 下栏：当日签到详情条目 */
const [DetailGrid, detailGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: [
      { type: 'seq', title: '序号', width: 55, fixed: 'left' },
      { field: 'workerName', title: '工人', minWidth: 110, fixed: 'left' },
      {
        field: 'workTypeId',
        title: '工种',
        minWidth: 130,
        slots: { default: 'workTypeId' },
      },
      {
        field: 'attendanceType',
        title: '出勤类型',
        minWidth: 110,
        slots: { default: 'attendanceType' },
      },
      {
        field: 'dailyWage',
        title: '日工价（元/天）',
        minWidth: 130,
        slots: { default: 'dailyWage' },
      },
      {
        field: 'normalHours',
        title: '正常工时',
        minWidth: 110,
        slots: { default: 'normalHours' },
      },
      {
        field: 'overtimeHours',
        title: '加班工时',
        minWidth: 110,
        slots: { default: 'overtimeHours' },
      },
      {
        field: 'overtimePay',
        title: '加班费',
        minWidth: 100,
        align: 'right',
        slots: { default: 'overtimePay' },
      },
      {
        field: 'amount',
        title: '当日合计',
        minWidth: 110,
        align: 'right',
        slots: { default: 'amount' },
      },
      {
        field: 'remark',
        title: '备注',
        minWidth: 150,
        slots: { default: 'remark' },
      },
      {
        title: '操作',
        width: 80,
        fixed: 'right',
        slots: { default: 'actions' },
      },
    ],
    data: [],
    height: 'auto',
    border: true,
    rowConfig: {
      keyField: '_rowKey',
      isHover: true,
    },
    pagerConfig: {
      enabled: false,
    },
    toolbarConfig: {
      enabled: false,
    },
  } as VxeTableGridOptions<EditableWorkLogItem>,
});

function round6(value: number) {
  return Math.round((value + Number.EPSILON) * 1e6) / 1e6;
}

/** 即时重算行加班费与当日合计（最终以后端为准） */
function recalcRow(row: EditableWorkLogItem) {
  if (row.attendanceType === 'LEAVE') {
    row.overtimePay = 0;
    row.amount = 0;
    return;
  }
  const dailyWage = Number(row.dailyWage ?? 0);
  const unitPrice = dailyWage / DAILY_HOURS;
  const multiplier = Number(row.overtimeMultiplier ?? 1);
  const overtimePay = unitPrice * Number(row.overtimeHours ?? 0) * multiplier;
  const normalPay = unitPrice * Number(row.normalHours ?? 0);
  row.overtimePay = round6(overtimePay);
  row.amount = round6(normalPay + overtimePay);
}

/** 同步上下两栏表格数据 */
async function syncPendingGrid() {
  await nextTick();
  if (!pendingGridApi.grid) {
    return;
  }
  await pendingGridApi.grid.reloadData(pendingCandidates.value);
}

async function syncDetailGrid() {
  await nextTick();
  if (!detailGridApi.grid) {
    return;
  }
  await detailGridApi.grid.reloadData(detailItems.value);
}

async function syncGrids() {
  await Promise.all([syncPendingGrid(), syncDetailGrid()]);
}

/** 加载当月日历签到状态圆点 */
async function loadMonthMarkers(monthYm = visibleMonth.value) {
  if (!checkInProjectId.value) {
    monthStatusMap.value = {};
    return;
  }
  const seq = ++monthRequestSeq;
  const monthStart = dayjs(`${monthYm}-01`)
    .startOf('month')
    .format('YYYY-MM-DD');
  const monthEnd = dayjs(`${monthYm}-01`).endOf('month').format('YYYY-MM-DD');
  try {
    const res = await getWorkLogPage({
      projectId: checkInProjectId.value,
      workDateRange: [monthStart, monthEnd],
      pageNo: 1,
      pageSize: 100,
    });
    if (seq !== monthRequestSeq) {
      return;
    }
    const map: Record<string, number> = {};
    for (const item of res.list ?? []) {
      const dateStr = toDateString(item.workDate);
      if (dateStr && item.status !== undefined) {
        map[dateStr] = item.status;
      }
    }
    monthStatusMap.value = map;
  } catch {
    if (seq === monthRequestSeq) {
      monthStatusMap.value = {};
    }
  }
}

/** 加载当前项目与日期的候选工人及当日记工详情 */
async function loadDayState() {
  if (!checkInProjectId.value || !checkInDate.value) {
    candidates.value = [];
    currentWorkLog.value = undefined;
    detailItems.value = [];
    checkInWeather.value = '';
    dirty.value = false;
    await syncGrids();
    return;
  }
  const seq = ++dayRequestSeq;
  loadingDay.value = true;
  try {
    const [candidateList, workLog] = await Promise.all([
      getCheckInCandidates({
        projectId: checkInProjectId.value,
        workDate: checkInDate.value,
      }),
      getWorkLogByDate({
        projectId: checkInProjectId.value,
        workDate: checkInDate.value,
      }),
    ]);
    if (seq !== dayRequestSeq) {
      return;
    }
    candidates.value = candidateList ?? [];
    currentWorkLog.value = workLog ?? undefined;
    checkInWeather.value = workLog?.weather ?? '';
    detailItems.value = (workLog?.items ?? []).map((item) => ({
      ...item,
      _rowKey: ++rowKeySeed,
    }));
    dirty.value = false;
    await pendingGridApi.grid?.clearCheckboxRow?.();
    await syncGrids();
  } catch {
    if (seq === dayRequestSeq) {
      candidates.value = [];
      currentWorkLog.value = undefined;
      detailItems.value = [];
      dirty.value = false;
      await syncGrids();
    }
  } finally {
    if (seq === dayRequestSeq) {
      loadingDay.value = false;
    }
  }
}

function getDateMarkerClass(date: Dayjs) {
  const status = monthStatusMap.value[date.format('YYYY-MM-DD')];
  if (status === WORK_LOG_STATUS_CONFIRMED) {
    return 'bg-green-500';
  }
  if (status === WORK_LOG_STATUS_SUBMITTED) {
    return 'bg-blue-500';
  }
  if (status === WORK_LOG_STATUS_DRAFT) {
    return 'bg-orange-500';
  }
  return '';
}

function confirmDiscardIfDirty(onProceed: () => void) {
  if (!dirty.value) {
    onProceed();
    return;
  }
  Modal.confirm({
    title: '放弃未保存的签到修改？',
    content: '当前日期有未保存的签到明细调整，切换后将丢失，是否继续？',
    okText: '放弃并切换',
    cancelText: '留在本页',
    onOk: () => {
      dirty.value = false;
      onProceed();
    },
  });
}

function handleProjectChange(projectId: number | undefined) {
  if (projectId === checkInProjectId.value) {
    return;
  }
  confirmDiscardIfDirty(() => {
    checkInProjectId.value = projectId;
    rememberWorkspaceProject(projectId);
  });
}

function handleDateSelect(date: Dayjs | string) {
  const nextDate = dayjs(date).format('YYYY-MM-DD');
  if (nextDate === checkInDate.value) {
    return;
  }
  confirmDiscardIfDirty(() => {
    checkInDate.value = nextDate;
    const nextMonth = dayjs(nextDate).format('YYYY-MM');
    if (nextMonth !== visibleMonth.value) {
      visibleMonth.value = nextMonth;
      void loadMonthMarkers(nextMonth);
    }
  });
}

function handleCalendarPanelChange(date: Dayjs | string) {
  const nextMonth = dayjs(date).format('YYYY-MM');
  if (nextMonth !== visibleMonth.value) {
    visibleMonth.value = nextMonth;
    void loadMonthMarkers(nextMonth);
  }
}

/** 全选待签工列表 */
async function handleSelectAll() {
  if (isLocked.value || !canEdit.value || !pendingGridApi.grid) {
    return;
  }
  if (pendingCandidates.value.length > 0) {
    await pendingGridApi.grid.setCheckboxRow(pendingCandidates.value, true);
  }
}

/** 清空勾选 */
async function handleClearSelection() {
  await pendingGridApi.grid?.clearCheckboxRow?.();
}

/** 批量勾选后签到：转移到下栏详情条目待修改详情 */
async function handleBatchCheckIn() {
  if (isLocked.value || !canEdit.value) {
    return;
  }
  const selected = (pendingGridApi.grid?.getCheckboxRecords?.() ??
    []) as ErpConstructionLaborApi.CheckInCandidate[];
  if (selected.length === 0) {
    message.warning('请先勾选待签工列表中的工人');
    return;
  }
  const existingIds = new Set(
    detailItems.value
      .map((item) => item.workerId)
      .filter((id): id is number => id !== undefined),
  );
  const toTransfer = selected.filter((c) => !existingIds.has(c.workerId));
  if (toTransfer.length === 0) {
    message.warning('所选工人已在当日详情条目中');
    return;
  }
  for (const candidate of toTransfer) {
    const newItem: EditableWorkLogItem = {
      _rowKey: ++rowKeySeed,
      workerId: candidate.workerId,
      workerName: candidate.workerName,
      workTypeId: candidate.workTypeId,
      workTypeName: candidate.workTypeName,
      attendanceType: 'FULL',
      dailyWage:
        Number(candidate.dailyWage ?? 0) > 0
          ? Number(candidate.dailyWage)
          : undefined,
      normalHours: 9,
      overtimeHours: 0,
      overtimeMultiplier: 1,
    };
    recalcRow(newItem);
    detailItems.value.push(newItem);
  }
  dirty.value = true;
  await pendingGridApi.grid?.clearCheckboxRow?.();
  await syncGrids();
}

/** 移回待签工列表 */
async function handleRemoveItem(row: EditableWorkLogItem) {
  if (isLocked.value) {
    return;
  }
  const idx = detailItems.value.findIndex(
    (item) => item._rowKey === row._rowKey,
  );
  if (idx !== -1) {
    detailItems.value.splice(idx, 1);
    dirty.value = true;
    await syncGrids();
  }
}

function handleWorkTypeChange(row: EditableWorkLogItem) {
  if (isLocked.value) {
    return;
  }
  const workType = workTypeOptions.value.find(
    (item) => item.id === row.workTypeId,
  );
  row.workTypeName = workType?.name;
  // 若当前尚未填写工价，则回填工种默认工价
  if (
    !(Number(row.dailyWage ?? 0) > 0) &&
    Number(workType?.defaultDailyWage ?? 0) > 0
  ) {
    row.dailyWage = Number(workType!.defaultDailyWage);
    recalcRow(row);
  }
  dirty.value = true;
}

function handleAttendanceChange(row: EditableWorkLogItem) {
  if (isLocked.value) {
    return;
  }
  row.normalHours = ATTENDANCE_HOURS[row.attendanceType ?? 'FULL'] ?? 9;
  if (row.attendanceType === 'LEAVE') {
    row.overtimeHours = 0;
  }
  recalcRow(row);
  dirty.value = true;
}

function handleCalcChange(row: EditableWorkLogItem) {
  if (isLocked.value) {
    return;
  }
  recalcRow(row);
  dirty.value = true;
}

function validateDetailItems(): string | undefined {
  if (detailItems.value.length === 0) {
    return '请先勾选待签工工人并签到转移至当日详情条目';
  }
  for (const [index, row] of detailItems.value.entries()) {
    const label = row.workerName || `第 ${index + 1} 行`;
    if (!row.attendanceType) {
      return `工人「${label}」请选择出勤类型`;
    }
    if (row.attendanceType !== 'LEAVE') {
      if (!(Number(row.dailyWage) > 0)) {
        return `工人「${label}」请输入大于 0 的日工价`;
      }
      if (Number(row.normalHours ?? 0) + Number(row.overtimeHours ?? 0) <= 0) {
        return `工人「${label}」正常工时与加班工时之和必须大于 0`;
      }
    }
  }
  return undefined;
}

/** 保存并锁定：写入待确认记工单，锁定修改并等待工单详情确认或退回 */
async function handleSaveAndLock() {
  if (!checkInProjectId.value) {
    message.warning('请选择项目');
    return;
  }
  if (isLocked.value) {
    return;
  }
  const errMsg = validateDetailItems();
  if (errMsg) {
    message.warning(errMsg);
    return;
  }
  saving.value = true;
  const hideLoading = message.loading({
    content: '保存并锁定中...',
    duration: 0,
  });
  try {
    await saveAndLockWorkLog({
      id: currentWorkLog.value?.id,
      projectId: checkInProjectId.value,
      workDate: checkInDate.value,
      weather: checkInWeather.value.trim() || undefined,
      remark: currentWorkLog.value?.remark,
      items: detailItems.value.map((row) => ({
        workerId: row.workerId,
        workTypeId: row.workTypeId,
        attendanceType: row.attendanceType,
        dailyWage: row.dailyWage,
        normalHours: row.normalHours,
        overtimeHours: row.overtimeHours,
        overtimeMultiplier: row.overtimeMultiplier ?? 1,
        remark: row.remark,
      })),
    });
    dirty.value = false;
    message.success('保存并锁定成功，请在「工单详情」确认或退回');
    await Promise.all([loadDayState(), loadMonthMarkers()]);
  } finally {
    saving.value = false;
    hideLoading();
  }
}

watch(checkInProjectId, () => {
  void loadDayState();
  void loadMonthMarkers();
});

watch(checkInDate, () => {
  void loadDayState();
});

watch(keyword, () => {
  void syncPendingGrid();
});

onMounted(async () => {
  const [projects, workTypes] = await Promise.all([
    getProjectSimpleList(),
    getWorkTypeSimpleList(),
  ]);
  projectOptions.value = projects;
  workTypeOptions.value = workTypes;
  if (!checkInProjectId.value) {
    checkInProjectId.value =
      (await getWorkspaceFilterProjectId()) ??
      resolveDefaultProjectId(projects);
  }
});
</script>

<template>
  <Page auto-content-height>
    <div :ref="setSplitContainer" class="flex h-full min-h-0 flex-col">
      <!-- 顶部上下文栏：项目、天气与当日记工单状态 -->
      <Card size="small" class="mb-3 shrink-0">
        <div class="flex flex-wrap items-center justify-between gap-3">
          <div class="flex flex-wrap items-center gap-3">
            <div class="flex items-center gap-2">
              <span class="text-sm text-muted-foreground">项目</span>
              <Select
                :value="checkInProjectId"
                :options="projectOptions"
                :field-names="{ label: 'name', value: 'id' }"
                class="w-64"
                show-search
                allow-clear
                placeholder="请选择项目"
                @change="
                  (val) => handleProjectChange(val as number | undefined)
                "
              />
            </div>
            <div class="flex items-center gap-2">
              <span class="text-sm text-muted-foreground">天气</span>
              <Input
                v-model:value="checkInWeather"
                class="w-36"
                placeholder="天气（选填）"
                :disabled="isLocked"
                allow-clear
                @change="dirty = true"
              />
            </div>
          </div>
          <div class="flex flex-wrap items-center gap-2 text-sm">
            <span class="text-muted-foreground">签到日期：</span>
            <span class="font-medium text-foreground">{{ checkInDate }}</span>
            <Tag :color="statusTagInfo.color">{{ statusTagInfo.label }}</Tag>
            <span
              v-if="currentWorkLog?.no"
              class="text-xs text-muted-foreground"
            >
              单号：{{ currentWorkLog.no }}
            </span>
          </div>
        </div>
      </Card>

      <!-- 上栏：左摆日期组件 + 右摆待签工列表 -->
      <div
        class="work-log-checkin-pane flex shrink-0 gap-3"
        :style="{
          height: `${upperPaneHeight}px`,
          minHeight: '330px',
          maxHeight: 'calc(100% - 296px)',
        }"
      >
        <!-- 上栏左：日期组件 -->
        <Card
          size="small"
          title="签到日期"
          class="flex h-full w-[320px] shrink-0 flex-col"
          :body-style="{
            display: 'flex',
            flexDirection: 'column',
            flex: '1 1 0',
            minHeight: 0,
            overflow: 'auto',
            padding: '8px',
          }"
        >
          <Calendar
            :value="calendarValue"
            :fullscreen="false"
            class="work-log-calendar"
            @select="handleDateSelect"
            @panel-change="handleCalendarPanelChange"
          >
            <template #dateFullCellRender="{ current }">
              <div
                class="ant-picker-cell-inner ant-picker-calendar-date work-log-cal-cell"
              >
                <span class="work-log-cal-num">{{ current.date() }}</span>
                <span
                  class="work-log-cal-dot"
                  :class="getDateMarkerClass(current) || 'opacity-0'"
                ></span>
              </div>
            </template>
          </Calendar>
          <div
            class="mt-2 flex shrink-0 items-center justify-center gap-4 text-xs text-muted-foreground"
          >
            <span class="flex items-center gap-1">
              <span
                class="inline-block size-2 rounded-full bg-orange-500"
              ></span>
              草稿
            </span>
            <span class="flex items-center gap-1">
              <span class="inline-block size-2 rounded-full bg-blue-500"></span>
              待确认
            </span>
            <span class="flex items-center gap-1">
              <span
                class="inline-block size-2 rounded-full bg-green-500"
              ></span>
              已确认
            </span>
          </div>
        </Card>

        <!-- 上栏右：待签工列表（工人工种工价）批量勾选后签到 -->
        <Card
          size="small"
          class="flex h-full min-w-0 flex-1 flex-col"
          :body-style="{
            display: 'flex',
            flexDirection: 'column',
            flex: '1 1 0',
            minHeight: 0,
          }"
        >
          <template #title>
            <span>待签工列表（{{ pendingCandidates.length }} 人）</span>
          </template>
          <template #extra>
            <div class="flex flex-wrap items-center gap-2">
              <Input
                v-model:value="keyword"
                class="w-44"
                size="small"
                placeholder="按姓名或工号搜索"
                allow-clear
              />
              <Button
                size="small"
                :disabled="
                  isLocked || !canEdit || pendingCandidates.length === 0
                "
                @click="handleSelectAll"
              >
                全选
              </Button>
              <Button
                size="small"
                :disabled="isLocked || !canEdit"
                @click="handleClearSelection"
              >
                清空
              </Button>
              <Button
                size="small"
                type="primary"
                :disabled="isLocked || !canEdit || !checkInProjectId"
                @click="handleBatchCheckIn"
              >
                批量签到
              </Button>
            </div>
          </template>
          <div class="min-h-0 flex-1">
            <PendingGrid class="h-full" :loading="loadingDay" />
          </div>
        </Card>
      </div>

      <!-- 拖拽分隔条 -->
      <div
        class="work-log-checkin-divider group flex h-3 shrink-0 cursor-row-resize items-center justify-center"
        role="separator"
        aria-orientation="horizontal"
        title="拖动调整上下栏高度"
        @pointerdown="handleDividerPointerDown"
      >
        <span
          class="h-1 w-16 rounded-full bg-muted transition-colors group-hover:bg-primary"
        ></span>
      </div>

      <!-- 下栏：当日签到详情条目，编辑后保存并锁定；确认和退回交给工单详情 -->
      <Card
        size="small"
        class="flex min-h-0 flex-1 flex-col"
        :body-style="{
          display: 'flex',
          flexDirection: 'column',
          flex: '1 1 0',
          minHeight: 0,
        }"
      >
        <template #title>
          <div class="flex flex-wrap items-center gap-3">
            <span>当日签到详情条目（{{ detailItems.length }} 人）</span>
            <span class="text-xs font-normal text-muted-foreground">
              合计金额：¥{{ formatMoney(detailTotalAmount) }}
            </span>
          </div>
        </template>
        <template #extra>
          <div class="flex items-center gap-3">
            <span v-if="isLocked" class="text-xs text-muted-foreground">
              {{
                currentWorkLog?.status === WORK_LOG_STATUS_CONFIRMED
                  ? '工单已确认并进入工资单，如需修改请在「工单详情」退回（已付款工资单不可退回）'
                  : '已保存锁定（待确认），如需修改请前往「工单详情」退回'
              }}
            </span>
            <Button
              v-else
              type="primary"
              :loading="saving"
              :disabled="
                detailItems.length === 0 || !canEdit || !checkInProjectId
              "
              @click="handleSaveAndLock"
            >
              保存并锁定
            </Button>
          </div>
        </template>

        <div class="min-h-0 flex-1">
          <DetailGrid class="h-full" :loading="loadingDay">
            <template #workTypeId="{ row }">
              <Select
                v-model:value="row.workTypeId"
                :options="workTypeOptions"
                :field-names="{ label: 'name', value: 'id' }"
                :disabled="isLocked"
                class="w-full"
                allow-clear
                show-search
                placeholder="工种"
                @change="handleWorkTypeChange(row)"
              />
            </template>
            <template #attendanceType="{ row }">
              <Select
                v-model:value="row.attendanceType"
                :options="attendanceOptions"
                :disabled="isLocked"
                class="w-full"
                placeholder="出勤类型"
                @change="handleAttendanceChange(row)"
              />
            </template>
            <template #dailyWage="{ row }">
              <InputNumber
                v-model:value="row.dailyWage"
                :min="0"
                :precision="2"
                :step="10"
                :disabled="isLocked || row.attendanceType === 'LEAVE'"
                class="w-full"
                placeholder="元/天"
                @change="handleCalcChange(row)"
              />
            </template>
            <template #normalHours="{ row }">
              <InputNumber
                v-model:value="row.normalHours"
                :min="0"
                :precision="2"
                :step="0.5"
                :disabled="isLocked || row.attendanceType === 'LEAVE'"
                class="w-full"
                @change="handleCalcChange(row)"
              />
            </template>
            <template #overtimeHours="{ row }">
              <InputNumber
                v-model:value="row.overtimeHours"
                :min="0"
                :precision="2"
                :step="0.5"
                :disabled="isLocked || row.attendanceType === 'LEAVE'"
                class="w-full"
                @change="handleCalcChange(row)"
              />
            </template>
            <template #overtimePay="{ row }">
              <span>{{ formatMoney(row.overtimePay) }}</span>
            </template>
            <template #amount="{ row }">
              <span class="font-medium">{{ formatMoney(row.amount) }}</span>
            </template>
            <template #remark="{ row }">
              <Input
                v-model:value="row.remark"
                :disabled="isLocked"
                class="w-full"
                placeholder="备注"
                @change="dirty = true"
              />
            </template>
            <template #actions="{ row }">
              <Button
                v-if="!isLocked"
                size="small"
                type="link"
                danger
                @click="handleRemoveItem(row)"
              >
                移回
              </Button>
              <span v-else class="text-xs text-muted-foreground">已锁定</span>
            </template>
          </DetailGrid>
        </div>
      </Card>
    </div>
  </Page>
</template>

<style scoped>
.work-log-calendar :deep(.ant-picker-cell) {
  padding: 2px 0;
  vertical-align: middle;
}

.work-log-calendar :deep(.work-log-cal-cell) {
  display: inline-flex;
  flex-direction: column;
  gap: 2px;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  padding: 0;
  margin: 0 auto;
  line-height: 1;
  border: 1px solid transparent;
  border-radius: 6px;
}

.work-log-calendar :deep(.work-log-cal-num) {
  font-size: 13px;
  line-height: 16px;
}

.work-log-calendar :deep(.work-log-cal-dot) {
  display: inline-block;
  flex-shrink: 0;
  width: 5px;
  height: 5px;
  border-radius: 9999px;
}

.work-log-calendar :deep(.ant-picker-cell-today .work-log-cal-cell) {
  border-color: var(--ant-color-primary, #1677ff);
}

.work-log-calendar :deep(.ant-picker-cell-selected .work-log-cal-cell) {
  color: #fff;
  background-color: var(--ant-color-primary, #1677ff);
}

.work-log-calendar :deep(.ant-picker-cell-selected .work-log-cal-dot) {
  background-color: #fff;
}
</style>
