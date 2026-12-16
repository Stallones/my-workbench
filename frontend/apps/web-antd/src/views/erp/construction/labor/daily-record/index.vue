<script lang="ts" setup>
import type { ErpConstructionMealApi } from '#/api/erp/construction/labor/meal-record';
import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import type {
  AttendanceRosterRow,
  DailyTask,
  MealRosterRow,
  MealType,
  PendingContextChange,
  SaveResult,
  StatusMeta,
} from './types';

import { computed, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';

import { useAccess } from '@vben/access';
import { Page } from '@vben/common-ui';

import {
  Alert,
  Button,
  Card,
  DatePicker,
  Empty,
  Input,
  InputNumber,
  message,
  Modal,
  Segmented,
  Select,
  Spin,
  Tag,
} from 'ant-design-vue';
import dayjs from 'dayjs';

import { getWorkLogPage } from '#/api/erp/construction/labor';
import { getMealRecordMonthStatus } from '#/api/erp/construction/labor/meal-record';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { resolveDefaultProjectId } from '#/views/erp/construction/shared/use-default-project';

import {
  formatMoney,
  toDateString,
  WORK_LOG_STATUS_CONFIRMED,
  WORK_LOG_STATUS_DRAFT,
  WORK_LOG_STATUS_SUBMITTED,
} from '../constants';
import AttendanceTable from './modules/attendance-table.vue';
import DailyCalendar from './modules/daily-calendar.vue';
import MealTable from './modules/meal-table.vue';
import { useAttendanceDaily } from './use-attendance-daily';
import { useMealDaily } from './use-meal-daily';
import {
  buildAttendanceLoadKey,
  buildMealLoadKey,
  buildMonthStatusKey,
  calculateMealSummary,
  getMealStatusMeta,
  getWorkLogStatusMeta,
  WORK_LOG_STATUS_VOIDED,
} from './utils';

interface HeaderStatusItem {
  key: 'attendance' | 'dinner' | 'lunch';
  label: string;
  mealType?: MealType;
  meta: StatusMeta;
  task: DailyTask;
}

interface MonthMarkerBucket {
  attendanceError: boolean;
  attendanceLoaded: boolean;
  mealError: boolean;
  mealLoaded: boolean;
  mealStatuses: Record<string, ErpConstructionMealApi.MealRecordMonthStatus>;
  workLogStatuses: Record<string, number>;
}

type DirtyTaskKey = 'attendance' | 'DINNER' | 'LUNCH';
type MealSaveMode = '' | 'confirm' | 'draft' | 'unconfirm';

defineOptions({ name: 'ErpConstructionLaborDailyRecord' });

const TASK_OPTIONS = [
  { label: '考勤', value: 'attendance' },
  { label: '餐费', value: 'meal' },
];

const CALENDAR_COLLAPSED_STORAGE_KEY =
  'erp:construction:labor:daily-record:calendar-collapsed';
const simpleEmptyImage = Empty.PRESENTED_IMAGE_SIMPLE;

const route = useRoute();
const router = useRouter();
const { hasAccessByCodes } = useAccess();

const canQueryAttendance = computed(() =>
  hasAccessByCodes(['erp:work-log:query']),
);
const canEditAttendance = computed(
  () =>
    hasAccessByCodes(['erp:work-log:create']) ||
    hasAccessByCodes(['erp:work-log:update']),
);
const canQueryMeal = computed(() =>
  hasAccessByCodes(['erp:meal-record:query']),
);
const canEditMeal = computed(
  () =>
    hasAccessByCodes(['erp:meal-record:create']) ||
    hasAccessByCodes(['erp:meal-record:update']),
);
const canConfirmMeal = computed(() =>
  hasAccessByCodes(['erp:meal-record:confirm']),
);
const canUnconfirmMeal = computed(() =>
  hasAccessByCodes(['erp:meal-record:unconfirm']),
);

const attendance = useAttendanceDaily({
  canEdit: canEditAttendance,
  canQuery: canQueryAttendance,
});
const meal = useMealDaily({
  canConfirm: canConfirmMeal,
  canEdit: canEditMeal,
  canQuery: canQueryMeal,
  canUnconfirm: canUnconfirmMeal,
});

const attendanceSummary = attendance.summary;
const attendanceLocked = attendance.isLocked;

const projects = ref<ErpConstructionProjectApi.Project[]>([]);
const projectsLoading = ref(false);
const projectsError = ref('');

const projectId = ref<number>();
const selectedDate = ref(dayjs().format('YYYY-MM-DD'));
const visibleMonth = ref(selectedDate.value.slice(0, 7));
const activeTask = ref<DailyTask>('attendance');
const selectedMealType = ref<MealType>('LUNCH');
const calendarCollapsed = ref(readCalendarCollapsed());
const forceCalendarCollapsed = computed(
  () =>
    import.meta.env.DEV && getQueryString(route.query.layout) === 'focus',
);
const effectiveCalendarCollapsed = computed(
  () => forceCalendarCollapsed.value || calendarCollapsed.value,
);

function createMonthMarkerBucket(): MonthMarkerBucket {
  return {
    attendanceError: false,
    attendanceLoaded: false,
    mealError: false,
    mealLoaded: false,
    mealStatuses: {},
    workLogStatuses: {},
  };
}

const monthMarkerCache = ref<Record<string, MonthMarkerBucket>>({});
const monthLoadingKey = ref('');

const pendingChange = ref<PendingContextChange | null>(null);
const pendingSaving = ref(false);
const pendingSaveError = ref('');
const mealSavingMode = ref<MealSaveMode>('');

let monthRequestSeq = 0;
let markerProjectId: number | undefined;
let routeQueryReady = false;

function readCalendarCollapsed() {
  if (typeof window === 'undefined') {
    return false;
  }
  try {
    return window.localStorage.getItem(CALENDAR_COLLAPSED_STORAGE_KEY) === '1';
  } catch {
    return false;
  }
}

function writeCalendarCollapsed(value: boolean) {
  if (typeof window === 'undefined') {
    return;
  }
  try {
    window.localStorage.setItem(
      CALENDAR_COLLAPSED_STORAGE_KEY,
      value ? '1' : '0',
    );
  } catch {}
}

function toggleCalendarCollapsed() {
  calendarCollapsed.value = !calendarCollapsed.value;
  writeCalendarCollapsed(calendarCollapsed.value);
}

function getQueryString(value: unknown): string | undefined {
  if (Array.isArray(value)) {
    return typeof value[0] === 'string' ? value[0] : undefined;
  }
  return typeof value === 'string' ? value : undefined;
}

function normalizeProjectId(value?: string): number | undefined {
  if (!value) {
    return undefined;
  }
  const num = Number(value);
  return Number.isInteger(num) && num > 0 ? num : undefined;
}

function normalizeDateString(value?: string): string | undefined {
  if (!value || !/^\d{4}-\d{2}-\d{2}$/.test(value)) {
    return undefined;
  }
  const parsed = dayjs(value);
  if (!parsed.isValid() || parsed.format('YYYY-MM-DD') !== value) {
    return undefined;
  }
  return value;
}

function extractDateValue(value: unknown): string | undefined {
  if (typeof value === 'string') {
    return normalizeDateString(value);
  }
  if (value !== null && typeof value === 'object' && 'format' in value) {
    const formatter = (value as { format?: unknown }).format;
    if (typeof formatter === 'function') {
      return normalizeDateString(formatter.call(value, 'YYYY-MM-DD') as string);
    }
  }
  return undefined;
}

function readRouteContext() {
  const query = route.query;
  return {
    date: normalizeDateString(getQueryString(query.date)),
    mealType: (getQueryString(query.mealType) === 'DINNER'
      ? 'DINNER'
      : 'LUNCH') as MealType,
    projectId: normalizeProjectId(getQueryString(query.projectId)),
    task: (getQueryString(query.task) === 'meal'
      ? 'meal'
      : 'attendance') as DailyTask,
  };
}

const routeQueryKey = computed(() => {
  const query = route.query;
  return [
    getQueryString(query.projectId) ?? '',
    getQueryString(query.date) ?? '',
    getQueryString(query.task) ?? '',
    getQueryString(query.mealType) ?? '',
  ].join('|');
});

const visibleMonthKey = computed(() =>
  projectId.value
    ? buildMonthStatusKey(projectId.value, visibleMonth.value)
    : '',
);

const selectedMonthKey = computed(() =>
  projectId.value
    ? buildMonthStatusKey(projectId.value, selectedDate.value.slice(0, 7))
    : '',
);

const visibleMonthBucket = computed(() =>
  visibleMonthKey.value
    ? monthMarkerCache.value[visibleMonthKey.value]
    : undefined,
);

const selectedMonthBucket = computed(() =>
  selectedMonthKey.value
    ? monthMarkerCache.value[selectedMonthKey.value]
    : undefined,
);

const workLogStatuses = computed(
  () => visibleMonthBucket.value?.workLogStatuses ?? {},
);

const mealStatuses = computed(
  () => visibleMonthBucket.value?.mealStatuses ?? {},
);

const monthLoading = computed(
  () =>
    Boolean(visibleMonthKey.value) &&
    monthLoadingKey.value === visibleMonthKey.value,
);

const selectedMonthLoading = computed(
  () =>
    Boolean(selectedMonthKey.value) &&
    monthLoadingKey.value === selectedMonthKey.value,
);

const attendanceMonthError = computed(() =>
  visibleMonthBucket.value?.attendanceError ? '考勤月度状态加载失败' : '',
);

const mealMonthError = computed(() =>
  visibleMonthBucket.value?.mealError ? '餐费月度状态加载失败' : '',
);

const projectSelectOptions = computed(() => {
  const options = projects.value
    .filter(
      (
        project,
      ): project is ErpConstructionProjectApi.Project & { id: number } =>
        typeof project.id === 'number' && Number.isFinite(project.id),
    )
    .map((project) => ({
      label: project.defaultStatus
        ? `${project.name || `项目 ${project.id}`}（默认）`
        : project.name || `项目 ${project.id}`,
      value: project.id,
    }));
  if (
    projectId.value !== undefined &&
    !options.some((option) => option.value === projectId.value)
  ) {
    options.unshift({
      label: `项目 #${projectId.value}`,
      value: projectId.value,
    });
  }
  return options;
});

const monthError = computed(() => {
  const failed: string[] = [];
  if (attendanceMonthError.value) {
    failed.push('考勤');
  }
  if (mealMonthError.value) {
    failed.push('餐费');
  }
  if (failed.length === 0) {
    return '';
  }
  return `月度状态加载失败：${failed.join('、')}`;
});

const attendanceStatusKey = computed(() =>
  projectId.value
    ? buildAttendanceLoadKey(projectId.value, selectedDate.value)
    : '',
);

const attendanceLoaded = computed(
  () =>
    canQueryAttendance.value &&
    Boolean(projectId.value) &&
    attendance.state.loadedKey === attendanceStatusKey.value &&
    !attendance.state.error,
);

const attendanceStatus = computed(() => {
  if (!canQueryAttendance.value) {
    return undefined;
  }
  if (attendanceLoaded.value) {
    return attendance.state.workLog?.status;
  }
  return selectedMonthBucket.value?.workLogStatuses[selectedDate.value];
});

const attendanceStatusLoading = computed(() => {
  if (!canQueryAttendance.value || !projectId.value) {
    return false;
  }
  if (attendanceLoaded.value) {
    return false;
  }
  if (activeTask.value === 'attendance' && attendance.state.loading) {
    return true;
  }
  return (
    selectedMonthLoading.value && !selectedMonthBucket.value?.attendanceLoaded
  );
});

const attendanceStatusMetaView = computed<StatusMeta>(() => {
  if (!canQueryAttendance.value) {
    return { color: 'default', label: '无权限', tone: 'neutral' };
  }
  if (!projectId.value) {
    return { color: 'default', label: '未选择项目', tone: 'neutral' };
  }
  if (attendanceStatusLoading.value) {
    return { color: 'default', label: '加载中', tone: 'neutral' };
  }
  if (
    !attendanceLoaded.value &&
    (!selectedMonthBucket.value?.attendanceLoaded ||
      selectedMonthBucket.value.attendanceError)
  ) {
    return { color: 'default', label: '状态未知', tone: 'neutral' };
  }
  return getWorkLogStatusMeta(attendanceStatus.value);
});

function isMealLoaded(type: MealType) {
  if (!canQueryMeal.value || !projectId.value) {
    return false;
  }
  const state = meal.states[type];
  return (
    state.loadedKey ===
      buildMealLoadKey(projectId.value, selectedDate.value, type) &&
    !state.error
  );
}

function getMealStatus(type: MealType) {
  if (isMealLoaded(type)) {
    return meal.states[type].record?.status;
  }
  const marker = selectedMonthBucket.value?.mealStatuses[selectedDate.value];
  return type === 'LUNCH' ? marker?.lunchStatus : marker?.dinnerStatus;
}

function isMealStatusLoading(type: MealType) {
  if (!canQueryMeal.value || !projectId.value) {
    return false;
  }
  if (isMealLoaded(type)) {
    return false;
  }
  if (
    activeTask.value === 'meal' &&
    selectedMealType.value === type &&
    meal.states[type].loading
  ) {
    return true;
  }
  return selectedMonthLoading.value && !selectedMonthBucket.value?.mealLoaded;
}

function resolveMealStatusMeta(type: MealType): StatusMeta {
  if (!canQueryMeal.value) {
    return { color: 'default', label: '无权限', tone: 'neutral' };
  }
  if (!projectId.value) {
    return { color: 'default', label: '未选择项目', tone: 'neutral' };
  }
  if (isMealStatusLoading(type)) {
    return { color: 'default', label: '加载中', tone: 'neutral' };
  }
  if (
    !isMealLoaded(type) &&
    (!selectedMonthBucket.value?.mealLoaded ||
      selectedMonthBucket.value.mealError)
  ) {
    return { color: 'default', label: '状态未知', tone: 'neutral' };
  }
  return getMealStatusMeta(getMealStatus(type));
}

const lunchStatusMetaView = computed(() => resolveMealStatusMeta('LUNCH'));
const dinnerStatusMetaView = computed(() => resolveMealStatusMeta('DINNER'));

const headerStatuses = computed<HeaderStatusItem[]>(() => [
  {
    key: 'attendance',
    label: '考勤',
    meta: attendanceStatusMetaView.value,
    task: 'attendance',
  },
  {
    key: 'lunch',
    label: '中餐',
    mealType: 'LUNCH',
    meta: lunchStatusMetaView.value,
    task: 'meal',
  },
  {
    key: 'dinner',
    label: '晚餐',
    mealType: 'DINNER',
    meta: dinnerStatusMetaView.value,
    task: 'meal',
  },
]);

const currentMealState = computed(() => meal.states[selectedMealType.value]);
const currentMealLocked = computed(() => meal.isLocked(currentMealState.value));
const currentMealSummary = computed(() =>
  calculateMealSummary(
    currentMealState.value.rows,
    Number(currentMealState.value.unitPrice ?? 0),
  ),
);

const activeStatusKey = computed(() => {
  if (activeTask.value === 'attendance') {
    return 'attendance';
  }
  return selectedMealType.value === 'LUNCH' ? 'lunch' : 'dinner';
});

const activeStatusMeta = computed<StatusMeta>(() => {
  if (activeTask.value === 'attendance') {
    return attendanceStatusMetaView.value;
  }
  return selectedMealType.value === 'LUNCH'
    ? lunchStatusMetaView.value
    : dinnerStatusMetaView.value;
});

const activeStatusLabel = computed(() => {
  if (activeTask.value === 'attendance') {
    const base = `考勤：${attendanceStatusMetaView.value.label}`;
    if (attendanceLoaded.value && attendanceLocked.value) {
      return `${base}（已锁定）`;
    }
    if (
      attendanceLoaded.value &&
      attendanceStatus.value === WORK_LOG_STATUS_DRAFT
    ) {
      return '考勤：草稿（可编辑）';
    }
    return base;
  }
  const prefix = selectedMealType.value === 'LUNCH' ? '中餐' : '晚餐';
  const meta =
    selectedMealType.value === 'LUNCH'
      ? lunchStatusMetaView.value
      : dinnerStatusMetaView.value;
  const base = `${prefix}：${meta.label}`;
  if (isMealLoaded(selectedMealType.value)) {
    if (currentMealLocked.value) {
      return `${base}（已入应付）`;
    }
    if (currentMealState.value.record) {
      return `${prefix}：草稿（可编辑）`;
    }
  }
  return base;
});

const attendanceEditable = computed(
  () =>
    canQueryAttendance.value &&
    canEditAttendance.value &&
    !attendance.state.loading &&
    !attendance.state.saving &&
    !attendanceLocked.value,
);

const mealEditable = computed(
  () =>
    canQueryMeal.value &&
    canEditMeal.value &&
    !currentMealState.value.loading &&
    !currentMealState.value.saving &&
    !currentMealLocked.value,
);

const attendanceRecordExists = computed(() =>
  Boolean(attendance.state.workLog?.id || attendance.state.workLog?.no),
);

const attendanceSaveDisabledReason = computed(() => {
  if (!canQueryAttendance.value) {
    return '缺少考勤查询权限';
  }
  if (!projectId.value) {
    return '请先选择项目';
  }
  if (!canEditAttendance.value) {
    return '缺少考勤新增或修改权限';
  }
  if (attendance.state.saving) {
    return '正在保存';
  }
  if (attendance.state.loading) {
    return '考勤数据加载中';
  }
  if (attendance.state.error) {
    return '考勤数据加载失败，请重试';
  }
  if (attendanceLocked.value) {
    return `考勤记录已${attendanceStatusMetaView.value.label}并锁定，不能直接保存`;
  }
  if (attendance.state.rows.length === 0) {
    return '当前日期没有可登记的候选工人';
  }
  return '';
});

const attendanceSaveDisabled = computed(() =>
  Boolean(attendanceSaveDisabledReason.value),
);

const mealSaveDisabledReason = computed(() => {
  if (!canQueryMeal.value) {
    return '缺少餐费查询权限';
  }
  if (!projectId.value) {
    return '请先选择项目';
  }
  if (!canEditMeal.value) {
    return '缺少餐费新增或修改权限';
  }
  if (currentMealState.value.saving) {
    return '正在保存';
  }
  if (currentMealState.value.loading) {
    return '餐费数据加载中';
  }
  if (currentMealState.value.error) {
    return '餐费数据加载失败，请重试';
  }
  if (currentMealLocked.value) {
    return '餐费记录已确认入应付，不能直接保存';
  }
  if (currentMealState.value.rows.length === 0) {
    return '当前日期没有可登记的候选工人';
  }
  return '';
});

const mealSaveDisabled = computed(() => Boolean(mealSaveDisabledReason.value));

const mealConfirmDisabledReason = computed(() => {
  if (mealSaveDisabledReason.value) {
    return mealSaveDisabledReason.value;
  }
  if (!canConfirmMeal.value) {
    return '缺少餐费确认权限';
  }
  return '';
});

const mealConfirmDisabled = computed(() =>
  Boolean(mealConfirmDisabledReason.value),
);

const mealUnconfirmDisabledReason = computed(() => {
  if (!canQueryMeal.value) {
    return '缺少餐费查询权限';
  }
  if (!projectId.value) {
    return '请先选择项目';
  }
  if (!currentMealLocked.value) {
    return '只有已确认的餐费记录可以反确认';
  }
  if (!canUnconfirmMeal.value) {
    return '缺少餐费反确认权限';
  }
  if (Number(currentMealState.value.record?.paidAmount ?? 0) > 0) {
    return '该餐费记录已有付款金额，不能反确认';
  }
  if (currentMealState.value.saving || currentMealState.value.loading) {
    return '正在处理，请稍候';
  }
  return '';
});

const mealUnconfirmDisabled = computed(() =>
  Boolean(mealUnconfirmDisabledReason.value),
);

const attendanceHintText = computed(() => {
  if (!canQueryAttendance.value) {
    return '当前账号缺少考勤查询权限（erp:work-log:query）';
  }
  if (!projectId.value) {
    return '';
  }
  if (!canEditAttendance.value) {
    return '只读：缺少考勤新增或修改权限（erp:work-log:create / update）';
  }
  if (attendanceLocked.value) {
    if (attendanceStatus.value === WORK_LOG_STATUS_SUBMITTED) {
      return '考勤已保存并锁定为待确认，需在工单详情确认或退回';
    }
    if (attendanceStatus.value === WORK_LOG_STATUS_CONFIRMED) {
      return '考勤已确认并锁定，如需修改请先在工单详情退回';
    }
    return `考勤当前为${attendanceStatusMetaView.value.label}状态，已锁定`;
  }
  if (attendanceStatus.value === WORK_LOG_STATUS_DRAFT) {
    return '当前为已退回草稿，保存并锁定后转为待确认';
  }
  if (attendance.state.dirty) {
    return '有未保存修改，保存并锁定后转为待确认';
  }
  return '保存并锁定后转为待确认，由工单详情确认或退回';
});

const attendanceHintTone = computed(() =>
  !canQueryAttendance.value ||
  !canEditAttendance.value ||
  attendanceLocked.value ||
  attendance.state.dirty
    ? 'warning'
    : 'muted',
);

const mealActionHint = computed(() => {
  if (!canQueryMeal.value) {
    return '当前账号缺少餐费查询权限（erp:meal-record:query）';
  }
  if (!projectId.value) {
    return '';
  }
  if (!canEditMeal.value) {
    return '只读：缺少餐费新增或修改权限（erp:meal-record:create / update）';
  }
  if (currentMealLocked.value) {
    const paidAmount = Number(currentMealState.value.record?.paidAmount ?? 0);
    if (paidAmount > 0) {
      return `已确认入应付（已有付款 ¥${formatMoney(paidAmount)}，不能反确认）`;
    }
    if (!canUnconfirmMeal.value) {
      return '已确认入应付（只读）：缺少餐费反确认权限（erp:meal-record:unconfirm）';
    }
    return '已确认入应付（只读），未付款时可反确认回草稿后修改';
  }
  if (!canConfirmMeal.value) {
    return currentMealState.value.dirty
      ? '有未保存修改；缺少确认权限，仅可保存草稿'
      : '缺少餐费确认权限，仅可保存草稿';
  }
  if (currentMealState.value.dirty) {
    return '有未保存修改；保存草稿不进入应付，保存并确认后计入应付';
  }
  return '保存草稿不进入应付；保存并确认后计入项目成本与应付台账';
});

const mealActionHintTone = computed(() =>
  !canQueryMeal.value ||
  !canEditMeal.value ||
  currentMealLocked.value ||
  !canConfirmMeal.value ||
  currentMealState.value.dirty
    ? 'warning'
    : 'muted',
);

const mealTypeOptions = computed(() => [
  { label: `中餐（${lunchStatusMetaView.value.label}）`, value: 'LUNCH' },
  { label: `晚餐（${dinnerStatusMetaView.value.label}）`, value: 'DINNER' },
]);

const dirtyTaskKeys = computed<DirtyTaskKey[]>(() => {
  const keys: DirtyTaskKey[] = [];
  if (attendance.state.dirty) {
    keys.push('attendance');
  }
  if (meal.states.LUNCH.dirty) {
    keys.push('LUNCH');
  }
  if (meal.states.DINNER.dirty) {
    keys.push('DINNER');
  }
  return keys;
});

const hasUnsavedChanges = computed(() => dirtyTaskKeys.value.length > 0);

function getDirtyTaskLabel(key: DirtyTaskKey) {
  if (key === 'attendance') {
    return '考勤';
  }
  return key === 'LUNCH' ? '中餐' : '晚餐';
}

const dirtyTaskLabels = computed(() =>
  dirtyTaskKeys.value.map((key) => getDirtyTaskLabel(key)).join('、'),
);

const activeTaskDirty = computed(() =>
  activeTask.value === 'attendance'
    ? attendance.state.dirty
    : currentMealState.value.dirty,
);

const anySaving = computed(
  () =>
    attendance.state.saving ||
    meal.states.LUNCH.saving ||
    meal.states.DINNER.saving,
);

const pendingChangeProjectName = computed(() => {
  const target = pendingChange.value;
  if (!target) {
    return '';
  }
  if (target.projectId === undefined) {
    return '未选择项目';
  }
  return (
    projects.value.find((project) => project.id === target.projectId)?.name ||
    `项目 #${target.projectId}`
  );
});

const pendingChangeDirtyLabels = computed(() => dirtyTaskLabels.value || '无');

const noProjectTitle = computed(() => {
  if (projectsError.value) {
    return '项目列表加载失败';
  }
  if (projects.value.length === 0) {
    return '暂无可选项目';
  }
  return '尚未选择项目';
});

const noProjectHint = computed(() => {
  if (projectsError.value) {
    return '请检查网络或稍后重试加载项目列表。';
  }
  if (projects.value.length === 0) {
    return '请先在项目管理中创建项目，再回到本页登记考勤与餐费。';
  }
  return '请从顶部项目下拉框选择项目，或提前在项目管理中设置默认项目。';
});

function reportSaveFailure(result: SaveResult) {
  if (!result.ok && result.notify && result.message) {
    message.warning(result.message);
  }
}

async function loadProjects() {
  if (projectsLoading.value) {
    return;
  }
  projectsLoading.value = true;
  projectsError.value = '';
  try {
    const list = await getProjectSimpleList();
    projects.value = Array.isArray(list) ? list : [];
  } catch {
    projects.value = [];
    projectsError.value = '项目列表加载失败，请重试';
  } finally {
    projectsLoading.value = false;
  }
}

async function retryProjects() {
  if (projectsLoading.value) {
    return;
  }
  await loadProjects();
  if (projectsError.value) {
    return;
  }
  if (!projectId.value) {
    const defaultProjectId = resolveDefaultProjectId(projects.value);
    if (defaultProjectId !== undefined) {
      applyContextChange({
        date: selectedDate.value,
        projectId: defaultProjectId,
      });
    }
  }
}

async function loadMonthMarkers() {
  const currentProjectId = projectId.value;
  const month = visibleMonth.value;
  if (markerProjectId !== currentProjectId) {
    markerProjectId = currentProjectId;
    monthMarkerCache.value = {};
    monthLoadingKey.value = '';
  }
  if (!currentProjectId || !/^\d{4}-\d{2}$/.test(month)) {
    monthRequestSeq += 1;
    monthLoadingKey.value = '';
    return;
  }

  const key = buildMonthStatusKey(currentProjectId, month);
  const canAttendance = canQueryAttendance.value;
  const canMeal = canQueryMeal.value;
  if (!canAttendance && !canMeal) {
    monthRequestSeq += 1;
    monthLoadingKey.value = '';
    return;
  }

  const seq = ++monthRequestSeq;
  monthLoadingKey.value = key;
  const previous = monthMarkerCache.value[key] ?? createMonthMarkerBucket();
  monthMarkerCache.value = {
    ...monthMarkerCache.value,
    [key]: {
      ...previous,
      attendanceError: false,
      mealError: false,
    },
  };

  const monthStart = dayjs(`${month}-01`).startOf('month').format('YYYY-MM-DD');
  const monthEnd = dayjs(`${month}-01`).endOf('month').format('YYYY-MM-DD');

  const [attendanceResult, mealResult] = await Promise.allSettled([
    canAttendance
      ? getWorkLogPage({
          pageNo: 1,
          pageSize: 200,
          projectId: currentProjectId,
          workDateRange: [monthStart, monthEnd],
        })
      : Promise.resolve(null),
    canMeal
      ? getMealRecordMonthStatus({
          monthYm: month,
          projectId: currentProjectId,
        })
      : Promise.resolve(null),
  ]);
  if (seq !== monthRequestSeq) {
    return;
  }

  const nextBucket: MonthMarkerBucket = {
    ...(monthMarkerCache.value[key] ?? createMonthMarkerBucket()),
  };
  if (canAttendance) {
    if (attendanceResult.status === 'fulfilled') {
      const map: Record<string, number> = {};
      for (const item of attendanceResult.value?.list ?? []) {
        const dateText = toDateString(item.workDate);
        if (
          dateText &&
          item.status !== undefined &&
          item.status !== WORK_LOG_STATUS_VOIDED
        ) {
          map[dateText] = item.status;
        }
      }
      nextBucket.workLogStatuses = map;
      nextBucket.attendanceLoaded = true;
      nextBucket.attendanceError = false;
    } else {
      nextBucket.workLogStatuses = {};
      nextBucket.attendanceLoaded = false;
      nextBucket.attendanceError = true;
    }
  } else {
    nextBucket.workLogStatuses = {};
    nextBucket.attendanceLoaded = false;
    nextBucket.attendanceError = false;
  }

  if (canMeal) {
    if (mealResult.status === 'fulfilled') {
      const map: Record<string, ErpConstructionMealApi.MealRecordMonthStatus> =
        {};
      for (const item of mealResult.value ?? []) {
        const dateText = toDateString(item.mealDate);
        if (dateText) {
          map[dateText] = item;
        }
      }
      nextBucket.mealStatuses = map;
      nextBucket.mealLoaded = true;
      nextBucket.mealError = false;
    } else {
      nextBucket.mealStatuses = {};
      nextBucket.mealLoaded = false;
      nextBucket.mealError = true;
    }
  } else {
    nextBucket.mealStatuses = {};
    nextBucket.mealLoaded = false;
    nextBucket.mealError = false;
  }

  monthMarkerCache.value = {
    ...monthMarkerCache.value,
    [key]: nextBucket,
  };
  if (monthLoadingKey.value === key) {
    monthLoadingKey.value = '';
  }
}

function loadActiveTask(force = false) {
  const currentProjectId = projectId.value;
  if (!currentProjectId) {
    return Promise.resolve();
  }
  if (activeTask.value === 'attendance') {
    return attendance.load(currentProjectId, selectedDate.value, force);
  }
  return meal.load(
    selectedMealType.value,
    currentProjectId,
    selectedDate.value,
    force,
  );
}

function retryActiveTask() {
  void loadActiveTask(true);
}

function handleMonthRetry() {
  if (monthLoading.value) {
    return;
  }
  void loadMonthMarkers();
}

function applyContextChange(target: PendingContextChange) {
  projectId.value = target.projectId;
  selectedDate.value = target.date;
  visibleMonth.value = target.date.slice(0, 7);
  if (!target.projectId) {
    attendance.reset();
    meal.resetAll();
    void loadMonthMarkers();
    return;
  }
  void loadMonthMarkers();
  void loadActiveTask();
}

function requestContextChange(target: PendingContextChange) {
  if (anySaving.value) {
    message.warning('正在保存，请稍候再切换项目和日期');
    return;
  }
  if (
    target.projectId === projectId.value &&
    target.date === selectedDate.value
  ) {
    return;
  }
  if (!hasUnsavedChanges.value) {
    applyContextChange(target);
    return;
  }
  pendingSaveError.value = '';
  pendingChange.value = target;
}

function handleCancelPendingChange() {
  if (pendingSaving.value) {
    return;
  }
  pendingChange.value = null;
  pendingSaveError.value = '';
}

function handleDiscardAndSwitch() {
  if (!pendingChange.value || pendingSaving.value) {
    return;
  }
  const target = pendingChange.value;
  attendance.reset();
  meal.resetAll();
  pendingChange.value = null;
  pendingSaveError.value = '';
  applyContextChange(target);
}

function syncMealCheckedInFromAttendance() {
  const currentProjectId = projectId.value;
  if (!currentProjectId) {
    return;
  }
  if (
    attendance.state.loadedKey !==
    buildAttendanceLoadKey(currentProjectId, selectedDate.value)
  ) {
    return;
  }
  const checkedInByWorkerId = new Map<number, boolean>();
  for (const row of attendance.state.rows) {
    checkedInByWorkerId.set(
      row.workerId,
      Boolean(row.attendanceType && row.attendanceType !== 'LEAVE'),
    );
  }
  meal.syncCheckedInToday(
    currentProjectId,
    selectedDate.value,
    checkedInByWorkerId,
  );
}

async function refreshSavedTasksAfterPartialFailure(
  savedAttendance: boolean,
  savedMealTypes: MealType[],
  currentProjectId: number,
  currentDate: string,
) {
  const tasks: Array<Promise<unknown>> = [];
  if (savedAttendance) {
    tasks.push(attendance.load(currentProjectId, currentDate, true));
  }
  for (const mealType of savedMealTypes) {
    tasks.push(meal.load(mealType, currentProjectId, currentDate, true));
  }
  if (tasks.length === 0) {
    return;
  }
  await Promise.all(tasks);
  await loadMonthMarkers();
}

async function handleSaveAndSwitch() {
  const target = pendingChange.value;
  if (!target || pendingSaving.value) {
    return;
  }
  const currentProjectId = projectId.value;
  const currentDate = selectedDate.value;
  pendingSaveError.value = '';

  if (!currentProjectId) {
    pendingChange.value = null;
    applyContextChange(target);
    return;
  }

  const validationErrors: string[] = [];
  if (attendance.state.dirty) {
    const error = attendance.validate();
    if (error) {
      validationErrors.push(`考勤：${error}`);
    }
  }
  if (meal.states.LUNCH.dirty) {
    const error = meal.validate('LUNCH');
    if (error) {
      validationErrors.push(`中餐：${error}`);
    }
  }
  if (meal.states.DINNER.dirty) {
    const error = meal.validate('DINNER');
    if (error) {
      validationErrors.push(`晚餐：${error}`);
    }
  }
  if (validationErrors.length > 0) {
    pendingSaveError.value = validationErrors.join('；');
    message.warning(validationErrors[0] ?? '请先补全未保存内容');
    return;
  }

  pendingSaving.value = true;
  let savedAttendance = false;
  const savedMealTypes: MealType[] = [];
  try {
    if (attendance.state.dirty) {
      const result = await attendance.save(currentProjectId, currentDate, {
        reload: false,
      });
      if (!result.ok) {
        pendingSaveError.value = result.message || '考勤保存失败，请稍后重试';
        if (result.notify) {
          message.warning(pendingSaveError.value);
        }
        await refreshSavedTasksAfterPartialFailure(
          savedAttendance,
          savedMealTypes,
          currentProjectId,
          currentDate,
        );
        return;
      }
      savedAttendance = true;
      syncMealCheckedInFromAttendance();
    }

    for (const mealType of ['LUNCH', 'DINNER'] as const) {
      if (!meal.states[mealType].dirty) {
        continue;
      }
      const label = mealType === 'LUNCH' ? '中餐' : '晚餐';
      const result = await meal.save(
        mealType,
        currentProjectId,
        currentDate,
        'draft',
        { reload: false },
      );
      if (!result.ok) {
        pendingSaveError.value = `${label}：${result.message || '保存失败，请稍后重试'}`;
        if (result.notify) {
          message.warning(pendingSaveError.value);
        }
        await refreshSavedTasksAfterPartialFailure(
          savedAttendance,
          savedMealTypes,
          currentProjectId,
          currentDate,
        );
        return;
      }
      savedMealTypes.push(mealType);
    }

    pendingChange.value = null;
    applyContextChange(target);
    message.success('已保存全部未保存内容并切换');
  } finally {
    pendingSaving.value = false;
  }
}

function handleTaskChange(value: unknown) {
  if (value !== 'attendance' && value !== 'meal') {
    return;
  }
  if (activeTask.value === value) {
    return;
  }
  activeTask.value = value;
  void loadActiveTask();
}

function handleMealTypeChange(value: unknown) {
  if (value !== 'LUNCH' && value !== 'DINNER') {
    return;
  }
  if (selectedMealType.value === value) {
    return;
  }
  selectedMealType.value = value;
  if (activeTask.value === 'meal') {
    void loadActiveTask();
  }
}

function focusStatus(item: HeaderStatusItem) {
  const taskChanged = activeTask.value !== item.task;
  const mealChanged =
    item.task === 'meal' &&
    item.mealType !== undefined &&
    selectedMealType.value !== item.mealType;
  activeTask.value = item.task;
  if (item.mealType) {
    selectedMealType.value = item.mealType;
  }
  if (taskChanged || mealChanged) {
    void loadActiveTask();
  }
}

function handleProjectChange(value: unknown) {
  let nextProjectId: number | undefined;
  if (value !== undefined && value !== null && value !== '') {
    const num = typeof value === 'number' ? value : Number(value);
    nextProjectId = Number.isInteger(num) && num > 0 ? num : undefined;
  }
  if (nextProjectId === projectId.value) {
    return;
  }
  requestContextChange({
    date: selectedDate.value,
    projectId: nextProjectId,
  });
}

function handleDatePickerChange(value: unknown) {
  const nextDate = extractDateValue(value);
  if (!nextDate || nextDate === selectedDate.value) {
    return;
  }
  requestContextChange({ date: nextDate, projectId: projectId.value });
}

function shiftDate(delta: number) {
  const nextDate = dayjs(selectedDate.value)
    .add(delta, 'day')
    .format('YYYY-MM-DD');
  requestContextChange({ date: nextDate, projectId: projectId.value });
}

function goToday() {
  const today = dayjs().format('YYYY-MM-DD');
  if (today === selectedDate.value) {
    return;
  }
  requestContextChange({ date: today, projectId: projectId.value });
}

function handleCalendarDateSelect(date: string) {
  const nextDate = normalizeDateString(date);
  if (!nextDate) {
    return;
  }
  requestContextChange({ date: nextDate, projectId: projectId.value });
}

function handleCalendarMonthChange(month: string) {
  if (!/^\d{4}-\d{2}$/.test(month) || month === visibleMonth.value) {
    return;
  }
  visibleMonth.value = month;
  void loadMonthMarkers();
}

function handleWeatherChange(value: string) {
  attendance.setWeather(value);
}

function handleAttendanceStatusChange(payload: {
  row: AttendanceRosterRow;
  status: string;
}) {
  attendance.setStatus(payload.row, payload.status);
}

function handleAttendanceFieldChange(payload: {
  field: 'dailyWage' | 'normalHours' | 'overtimeHours' | 'remark';
  row: AttendanceRosterRow;
  value: null | number | string | undefined;
}) {
  attendance.setField(payload.row, payload.field, payload.value);
}

function handleMealKeywordChange(value: string) {
  meal.setKeyword(selectedMealType.value, value);
}

function handleMealSelectionChange(keys: number[]) {
  meal.setSelection(selectedMealType.value, keys);
}

function handleMealDinedChange(payload: {
  dined: boolean;
  row: MealRosterRow;
}) {
  meal.setDined(selectedMealType.value, payload.row, payload.dined);
}

function handleMealPortionsChange(payload: {
  row: MealRosterRow;
  value: null | number | string | undefined;
}) {
  meal.setPortions(selectedMealType.value, payload.row, payload.value);
}

function handleMealRemarkChange(payload: {
  row: MealRosterRow;
  value: string;
}) {
  meal.setRemark(selectedMealType.value, payload.row, payload.value);
}

function handleMealBatchDined(dined: boolean) {
  meal.batchSetDined(selectedMealType.value, dined);
}

function handleMealUnitPriceChange(value: null | number | string | undefined) {
  meal.setUnitPrice(selectedMealType.value, value);
}

function handleMealPayeeChange(value: string) {
  meal.setPayeeName(selectedMealType.value, value);
}

function handleMealOrderRemarkChange(value: string) {
  meal.setOrderRemark(selectedMealType.value, value);
}

async function handleSaveAttendance() {
  if (attendanceSaveDisabled.value) {
    if (attendanceSaveDisabledReason.value) {
      message.warning(attendanceSaveDisabledReason.value);
    }
    return;
  }
  const currentProjectId = projectId.value;
  if (!currentProjectId) {
    return;
  }
  const result = await attendance.save(currentProjectId, selectedDate.value);
  if (!result.ok) {
    reportSaveFailure(result);
    return;
  }
  syncMealCheckedInFromAttendance();
  message.success('考勤已保存并锁定为待确认，请前往工单详情确认或退回');
  await loadMonthMarkers();
}

async function saveMealAction(mode: 'confirm' | 'draft') {
  const currentProjectId = projectId.value;
  if (!currentProjectId) {
    return;
  }
  const reason =
    mode === 'confirm'
      ? mealConfirmDisabledReason.value
      : mealSaveDisabledReason.value;
  if (reason) {
    message.warning(reason);
    return;
  }
  mealSavingMode.value = mode;
  try {
    const result = await meal.save(
      selectedMealType.value,
      currentProjectId,
      selectedDate.value,
      mode,
    );
    if (!result.ok) {
      reportSaveFailure(result);
      return;
    }
    message.success(
      mode === 'confirm' ? '餐费已保存并确认入应付' : '餐费草稿已保存',
    );
    await loadMonthMarkers();
  } finally {
    mealSavingMode.value = '';
  }
}

function handleSaveMealDraft() {
  void saveMealAction('draft');
}

function handleSaveMealConfirm() {
  void saveMealAction('confirm');
}

function handleUnconfirmMeal() {
  if (mealUnconfirmDisabledReason.value) {
    message.warning(mealUnconfirmDisabledReason.value);
    return;
  }
  const currentProjectId = projectId.value;
  if (!currentProjectId) {
    return;
  }
  const mealType = selectedMealType.value;
  const date = selectedDate.value;
  const label = mealType === 'LUNCH' ? '中餐' : '晚餐';
  Modal.confirm({
    cancelText: '取消',
    content:
      '反确认后将冲减对应项目费用成本并移出应付台账，餐费记录回到草稿状态，是否继续？',
    okText: '确认反确认',
    onOk: async () => {
      mealSavingMode.value = 'unconfirm';
      try {
        const result = await meal.unconfirm(mealType, currentProjectId, date);
        if (!result.ok) {
          reportSaveFailure(result);
          return;
        }
        message.success('已反确认回草稿');
        await loadMonthMarkers();
      } finally {
        mealSavingMode.value = '';
      }
    },
    title: `反确认${label}回草稿？`,
  });
}

function goWorkLogDetail() {
  void router.push('/erp/labor/work-log-detail');
}

function applyRouteContextOnChange() {
  const query = readRouteContext();
  const nextProjectId =
    query.projectId ??
    resolveDefaultProjectId(projects.value) ??
    projectId.value;
  const nextDate = query.date ?? selectedDate.value;
  const taskChanged =
    activeTask.value !== query.task ||
    selectedMealType.value !== query.mealType;
  activeTask.value = query.task;
  selectedMealType.value = query.mealType;

  if (nextProjectId !== projectId.value || nextDate !== selectedDate.value) {
    const previousPending = pendingChange.value;
    requestContextChange({ date: nextDate, projectId: nextProjectId });
    if (pendingChange.value && pendingChange.value !== previousPending) {
      void loadActiveTask();
    }
    return;
  }
  if (taskChanged) {
    void loadActiveTask();
  }
}

async function initializePage() {
  await loadProjects();
  const query = readRouteContext();
  const nextDate = query.date ?? dayjs().format('YYYY-MM-DD');
  projectId.value = query.projectId ?? resolveDefaultProjectId(projects.value);
  selectedDate.value = nextDate;
  visibleMonth.value = nextDate.slice(0, 7);
  activeTask.value = query.task;
  selectedMealType.value = query.mealType;
  routeQueryReady = true;
  await Promise.all([loadMonthMarkers(), loadActiveTask()]);
}

watch(routeQueryKey, () => {
  if (!routeQueryReady) {
    return;
  }
  applyRouteContextOnChange();
});

onMounted(() => {
  void initializePage();
});
</script>

<template>
  <Page auto-content-height>
    <div class="daily-record-page flex h-full min-h-0 flex-col gap-3">
      <Card
        size="small"
        class="shrink-0"
        :body-style="{ padding: '10px 12px' }"
      >
        <div class="flex flex-wrap items-center justify-between gap-3">
          <div class="flex flex-wrap items-center gap-3">
            <div class="flex items-center gap-2">
              <span class="text-sm text-muted-foreground">项目</span>
              <Select
                :disabled="projectsLoading"
                :loading="projectsLoading"
                :options="projectSelectOptions"
                :value="projectId"
                allow-clear
                class="w-64"
                option-filter-prop="label"
                placeholder="请选择项目"
                show-search
                @change="handleProjectChange"
              />
            </div>
            <div class="flex items-center gap-1.5">
              <span class="text-sm text-muted-foreground">日期</span>
              <Button
                aria-label="前一天"
                size="small"
                title="前一天"
                @click="shiftDate(-1)"
              >
                ‹
              </Button>
              <DatePicker
                :allow-clear="false"
                :value="selectedDate"
                class="w-36"
                format="YYYY-MM-DD"
                value-format="YYYY-MM-DD"
                @change="handleDatePickerChange"
              />
              <Button
                aria-label="后一天"
                size="small"
                title="后一天"
                @click="shiftDate(1)"
              >
                ›
              </Button>
              <Button size="small" @click="goToday">今天</Button>
            </div>
          </div>

          <div class="flex flex-wrap items-center gap-1.5">
            <button
              v-for="item in headerStatuses"
              :key="item.key"
              :aria-pressed="activeStatusKey === item.key"
              class="cursor-pointer rounded border-0 bg-transparent p-0"
              :class="
                activeStatusKey === item.key ? 'ring-2 ring-blue-400/60' : ''
              "
              type="button"
              @click="focusStatus(item)"
            >
              <Tag :color="item.meta.color" class="m-0!">
                {{ item.label }}：{{ item.meta.label }}
              </Tag>
            </button>
          </div>
        </div>

        <div
          v-if="projectsError"
          class="mt-2 flex flex-wrap items-center justify-between gap-2 rounded border border-red-200 bg-red-50 px-2 py-1.5 text-xs text-red-700"
        >
          <span>{{ projectsError }}</span>
          <Button
            :loading="projectsLoading"
            class="!h-auto !px-1"
            size="small"
            type="link"
            @click="retryProjects"
          >
            重新加载项目
          </Button>
        </div>
      </Card>

      <div class="flex min-h-0 flex-1 gap-3">
        <div
          class="h-full shrink-0"
          :class="effectiveCalendarCollapsed ? 'w-11' : 'w-[336px]'"
        >
          <DailyCalendar
            :can-query-attendance="canQueryAttendance"
            :can-query-meal="canQueryMeal"
            :collapsed="effectiveCalendarCollapsed"
            :attendance-status-meta="attendanceStatusMetaView"
            :dinner-status-meta="dinnerStatusMetaView"
            :error="monthError"
            :loading="monthLoading"
            :lunch-status-meta="lunchStatusMetaView"
            :meal-statuses="mealStatuses"
            :month="visibleMonth"
            :selected-date="selectedDate"
            :work-log-statuses="workLogStatuses"
            @date-select="handleCalendarDateSelect"
            @month-change="handleCalendarMonthChange"
            @retry="handleMonthRetry"
            @toggle-collapsed="toggleCalendarCollapsed"
          />
        </div>

        <div class="flex min-h-0 min-w-0 flex-1 flex-col gap-2">
          <Card
            size="small"
            class="shrink-0"
            :body-style="{ padding: '10px 12px' }"
          >
            <div class="flex flex-col gap-2">
              <div class="flex flex-wrap items-center justify-between gap-2">
                <div class="flex flex-wrap items-center gap-2">
                  <Segmented
                    :options="TASK_OPTIONS"
                    :value="activeTask"
                    size="small"
                    @change="handleTaskChange"
                  />
                  <Segmented
                    v-if="activeTask === 'meal'"
                    :options="mealTypeOptions"
                    :value="selectedMealType"
                    size="small"
                    @change="handleMealTypeChange"
                  />
                  <Tag :color="activeStatusMeta.color">
                    {{ activeStatusLabel }}
                  </Tag>
                  <span
                    v-if="activeTaskDirty"
                    class="text-xs font-medium text-orange-600"
                  >
                    有未保存修改
                  </span>
                </div>

                <div
                  v-if="activeTask === 'attendance'"
                  class="flex flex-wrap items-center gap-2"
                >
                  <span class="text-xs text-muted-foreground">天气</span>
                  <Input
                    :disabled="!attendanceEditable"
                    :value="attendance.state.weather"
                    allow-clear
                    class="w-28"
                    placeholder="天气（选填）"
                    size="small"
                    @update:value="handleWeatherChange"
                  />
                  <Button
                    :disabled="attendanceSaveDisabled"
                    :loading="attendance.state.saving"
                    :title="attendanceSaveDisabledReason || undefined"
                    size="small"
                    type="primary"
                    @click="handleSaveAttendance"
                  >
                    保存并锁定
                  </Button>
                  <Button
                    v-if="attendanceRecordExists"
                    class="!px-1"
                    size="small"
                    type="link"
                    @click="goWorkLogDetail"
                  >
                    前往工单详情
                  </Button>
                </div>

                <div v-else class="flex flex-wrap items-center gap-2">
                  <Button
                    :disabled="mealSaveDisabled"
                    :loading="
                      currentMealState.saving && mealSavingMode === 'draft'
                    "
                    :title="mealSaveDisabledReason || undefined"
                    size="small"
                    @click="handleSaveMealDraft"
                  >
                    保存草稿
                  </Button>
                  <Button
                    :disabled="mealConfirmDisabled"
                    :loading="
                      currentMealState.saving && mealSavingMode === 'confirm'
                    "
                    :title="mealConfirmDisabledReason || undefined"
                    size="small"
                    type="primary"
                    @click="handleSaveMealConfirm"
                  >
                    保存并确认入应付
                  </Button>
                  <Button
                    v-if="currentMealLocked"
                    :disabled="mealUnconfirmDisabled"
                    :loading="
                      currentMealState.saving && mealSavingMode === 'unconfirm'
                    "
                    :title="mealUnconfirmDisabledReason || undefined"
                    danger
                    size="small"
                    @click="handleUnconfirmMeal"
                  >
                    反确认回草稿
                  </Button>
                </div>
              </div>

              <div
                v-if="activeTask === 'attendance' && attendanceHintText"
                class="flex flex-wrap items-center gap-2 text-xs"
                :class="
                  attendanceHintTone === 'warning'
                    ? 'text-orange-600'
                    : 'text-muted-foreground'
                "
              >
                <span>{{ attendanceHintText }}</span>
                <Button
                  v-if="attendanceLocked"
                  class="!h-auto !px-1"
                  size="small"
                  type="link"
                  @click="goWorkLogDetail"
                >
                  前往工单详情确认/退回
                </Button>
              </div>

              <div
                v-if="activeTask === 'meal'"
                class="flex flex-wrap items-center gap-3 border-t border-border/60 pt-2"
              >
                <div class="flex items-center gap-1.5">
                  <span class="text-xs text-muted-foreground">
                    餐标（元/餐）
                  </span>
                  <InputNumber
                    :disabled="!mealEditable"
                    :min="0"
                    :precision="2"
                    :step="1"
                    :value="currentMealState.unitPrice"
                    class="w-24"
                    placeholder="餐标"
                    size="small"
                    @update:value="handleMealUnitPriceChange"
                  />
                </div>
                <div class="flex items-center gap-1.5">
                  <span class="text-xs text-muted-foreground">收款方</span>
                  <Input
                    :disabled="!mealEditable"
                    :value="currentMealState.payeeName"
                    allow-clear
                    class="w-36"
                    placeholder="默认：餐费"
                    size="small"
                    @update:value="handleMealPayeeChange"
                  />
                </div>
                <div class="flex min-w-[220px] flex-1 items-center gap-1.5">
                  <span class="shrink-0 text-xs text-muted-foreground">
                    整单备注
                  </span>
                  <Input
                    :disabled="!mealEditable"
                    :value="currentMealState.remark"
                    allow-clear
                    placeholder="整单备注（选填）"
                    size="small"
                    @update:value="handleMealOrderRemarkChange"
                  />
                </div>
                <span
                  v-if="currentMealState.record?.no"
                  class="text-xs text-muted-foreground"
                >
                  单号：{{ currentMealState.record.no }}
                </span>
              </div>

              <div
                v-if="activeTask === 'meal' && mealActionHint"
                class="text-xs"
                :class="
                  mealActionHintTone === 'warning'
                    ? 'text-orange-600'
                    : 'text-muted-foreground'
                "
              >
                {{ mealActionHint }}
              </div>
            </div>
          </Card>

          <div
            class="min-h-0 flex-1 overflow-hidden rounded-md border border-border bg-card"
          >
            <div
              v-if="!projectId"
              class="flex h-full items-center justify-center p-6"
            >
              <Spin v-if="projectsLoading" size="large" />
              <Empty v-else :image="simpleEmptyImage">
                <template #description>
                  <div class="space-y-1 text-center">
                    <div class="text-sm font-medium text-foreground">
                      {{ noProjectTitle }}
                    </div>
                    <div class="text-xs text-muted-foreground">
                      {{ noProjectHint }}
                    </div>
                  </div>
                </template>
                <Button
                  v-if="projectsError"
                  :loading="projectsLoading"
                  size="small"
                  type="primary"
                  @click="retryProjects"
                >
                  重新加载项目
                </Button>
              </Empty>
            </div>

            <template v-else-if="activeTask === 'attendance'">
              <div
                v-if="!canQueryAttendance"
                class="flex h-full items-center justify-center p-6"
              >
                <Empty :image="simpleEmptyImage">
                  <template #description>
                    <div class="space-y-1 text-center">
                      <div class="text-sm font-medium text-foreground">
                        无考勤查询权限
                      </div>
                      <div class="text-xs text-muted-foreground">
                        需要权限 erp:work-log:query，请联系管理员授权。
                      </div>
                    </div>
                  </template>
                </Empty>
              </div>
              <div
                v-else-if="
                  attendance.state.loading && attendance.state.rows.length === 0
                "
                class="flex h-full flex-col items-center justify-center gap-2 text-sm text-muted-foreground"
              >
                <Spin size="large" />
                <span>正在加载考勤数据...</span>
              </div>
              <div
                v-else-if="
                  attendance.state.error && attendance.state.rows.length === 0
                "
                class="flex h-full flex-col items-center justify-center gap-3 p-6"
              >
                <Alert
                  :message="attendance.state.error"
                  class="max-w-md"
                  show-icon
                  type="error"
                />
                <Button size="small" type="primary" @click="retryActiveTask">
                  重试
                </Button>
              </div>
              <AttendanceTable
                v-else
                :compact="true"
                :editable="attendanceEditable"
                :keyword="attendance.state.keyword"
                :loading="attendance.state.loading"
                :rows="attendance.state.rows"
                :selected-row-keys="attendance.state.selectedRowKeys"
                @batch-status="attendance.batchSetStatus"
                @field-change="handleAttendanceFieldChange"
                @keyword-change="attendance.setKeyword"
                @selection-change="attendance.setSelection"
                @status-change="handleAttendanceStatusChange"
              />
            </template>

            <template v-else>
              <div
                v-if="!canQueryMeal"
                class="flex h-full items-center justify-center p-6"
              >
                <Empty :image="simpleEmptyImage">
                  <template #description>
                    <div class="space-y-1 text-center">
                      <div class="text-sm font-medium text-foreground">
                        无餐费查询权限
                      </div>
                      <div class="text-xs text-muted-foreground">
                        需要权限 erp:meal-record:query，请联系管理员授权。
                      </div>
                    </div>
                  </template>
                </Empty>
              </div>
              <div
                v-else-if="
                  currentMealState.loading && currentMealState.rows.length === 0
                "
                class="flex h-full flex-col items-center justify-center gap-2 text-sm text-muted-foreground"
              >
                <Spin size="large" />
                <span>
                  正在加载{{
                    selectedMealType === 'LUNCH' ? '中餐' : '晚餐'
                  }}数据...
                </span>
              </div>
              <div
                v-else-if="
                  currentMealState.error && currentMealState.rows.length === 0
                "
                class="flex h-full flex-col items-center justify-center gap-3 p-6"
              >
                <Alert
                  :message="currentMealState.error"
                  class="max-w-md"
                  show-icon
                  type="error"
                />
                <Button size="small" type="primary" @click="retryActiveTask">
                  重试
                </Button>
              </div>
              <MealTable
                v-else
                :compact="true"
                :editable="mealEditable"
                :keyword="currentMealState.keyword"
                :loading="currentMealState.loading"
                :rows="currentMealState.rows"
                :selected-row-keys="currentMealState.selectedRowKeys"
                :unit-price="currentMealState.unitPrice"
                @batch-dined="handleMealBatchDined"
                @dined-change="handleMealDinedChange"
                @keyword-change="handleMealKeywordChange"
                @portions-change="handleMealPortionsChange"
                @remark-change="handleMealRemarkChange"
                @selection-change="handleMealSelectionChange"
              />
            </template>
          </div>

          <div
            class="daily-record-summary shrink-0 rounded-md border border-border bg-card px-4 py-2"
          >
            <div
              class="flex flex-wrap items-center justify-between gap-x-6 gap-y-1"
            >
              <div
                v-if="activeTask === 'attendance'"
                class="flex flex-wrap items-center gap-x-5 gap-y-1 text-sm"
              >
                <span class="font-medium text-foreground">考勤汇总</span>
                <span>
                  工人
                  <span class="font-semibold">
                    {{ attendanceSummary.total }}
                  </span>
                </span>
                <span>
                  已登记
                  <span class="font-semibold">
                    {{ attendanceSummary.registered }}
                  </span>
                </span>
                <span>
                  未登记
                  <span class="font-semibold">
                    {{ attendanceSummary.unregistered }}
                  </span>
                </span>
                <span>全勤 {{ attendanceSummary.full }}</span>
                <span>半勤 {{ attendanceSummary.half }}</span>
                <span>请假 {{ attendanceSummary.leave }}</span>
                <span>
                  合计金额
                  <span class="font-semibold text-primary">
                    ¥{{ formatMoney(attendanceSummary.amount) }}
                  </span>
                </span>
              </div>
              <div
                v-else
                class="flex flex-wrap items-center gap-x-5 gap-y-1 text-sm"
              >
                <span class="font-medium text-foreground">
                  {{ selectedMealType === 'LUNCH' ? '中餐' : '晚餐' }}汇总
                </span>
                <span>
                  餐标
                  <span class="font-semibold">
                    ¥{{ formatMoney(currentMealState.unitPrice) }}
                  </span>
                </span>
                <span>
                  就餐人数
                  <span class="font-semibold">
                    {{ currentMealSummary.dinerCount }}
                  </span>
                </span>
                <span>
                  总份数
                  <span class="font-semibold">
                    {{ currentMealSummary.portionCount }}
                  </span>
                </span>
                <span>
                  合计金额
                  <span class="font-semibold text-primary">
                    ¥{{ formatMoney(currentMealSummary.amount) }}
                  </span>
                </span>
                <span>状态 {{ activeStatusMeta.label }}</span>
              </div>
              <div class="text-xs">
                <span
                  v-if="hasUnsavedChanges"
                  class="font-medium text-orange-600"
                >
                  未保存修改：{{ dirtyTaskLabels }}
                </span>
                <span v-else class="text-muted-foreground">
                  所有任务均已保存或未修改
                </span>
              </div>
            </div>
          </div>
        </div>
      </div>

      <Modal
        :closable="!pendingSaving"
        :keyboard="!pendingSaving"
        :mask-closable="false"
        :open="pendingChange !== null"
        :width="560"
        title="切换前处理未保存修改"
        @cancel="handleCancelPendingChange"
      >
        <div class="space-y-2 text-sm">
          <p>
            当前有未保存内容：
            <span class="font-medium text-orange-600">
              {{ pendingChangeDirtyLabels }}
            </span>
            。
          </p>
          <p v-if="pendingChange" class="text-muted-foreground">
            即将切换至
            <span class="font-medium text-foreground">
              {{ pendingChangeProjectName }}
            </span>
            · {{ pendingChange.date }}。
          </p>
          <p class="text-xs text-muted-foreground">
            选择“保存并切换”时：考勤将保存并锁定为待确认，餐费将保存为草稿；任一任务保存失败会停留在当前记录。
          </p>
          <div
            v-if="pendingSaveError"
            class="rounded border border-red-200 bg-red-50 px-2 py-1.5 text-xs text-red-600"
          >
            {{ pendingSaveError }}
          </div>
        </div>
        <template #footer>
          <div class="flex items-center justify-end gap-2">
            <Button
              :disabled="pendingSaving"
              @click="handleCancelPendingChange"
            >
              取消
            </Button>
            <Button
              danger
              :disabled="pendingSaving"
              @click="handleDiscardAndSwitch"
            >
              放弃并切换
            </Button>
            <Button
              :loading="pendingSaving"
              type="primary"
              @click="handleSaveAndSwitch"
            >
              保存并切换
            </Button>
          </div>
        </template>
      </Modal>
    </div>
  </Page>
</template>
