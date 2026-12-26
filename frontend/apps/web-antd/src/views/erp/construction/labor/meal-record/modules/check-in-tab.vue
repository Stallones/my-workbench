<script lang="ts" setup>
import type { Dayjs } from 'dayjs';

import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionMealApi } from '#/api/erp/construction/labor/meal-record';
import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { computed, nextTick, onMounted, ref, watch } from 'vue';

import { useAccess } from '@vben/access';

import {
  Button,
  Calendar,
  Card,
  Input,
  InputNumber,
  message,
  Modal,
  Segmented,
  Select,
  Tag,
} from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  getMealDefaultUnitPrice,
  getMealRecordByDate,
  getMealRecordCandidates,
  getMealRecordMonthStatus,
  saveAndConfirmMealRecord,
  saveMealRecord,
  unconfirmMealRecord,
} from '#/api/erp/construction/labor/meal-record';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import {
  getWorkspaceFilterProjectId,
  rememberWorkspaceProject,
  resolveDefaultProjectId,
} from '#/views/erp/construction/shared/use-default-project';

import { useResizablePane } from '../../../shared/use-resizable-pane';
import { formatMoney, toDateString } from '../../constants';
import {
  MEAL_RECORD_STATUS_CONFIRMED,
  MEAL_RECORD_STATUS_DRAFT,
} from '../data';

interface EditableMealItem {
  _rowKey: number;
  workerId: number;
  workerNo?: string;
  workerName: string;
  workTypeId?: number;
  workTypeName?: string;
  mealPortions: number;
  unitPrice: number;
  amount: number;
  remark?: string;
}

const emit = defineEmits<{
  saved: [];
}>();

const { hasAccessByCodes } = useAccess();
const canEdit = computed(
  () =>
    hasAccessByCodes(['erp:meal-record:create']) ||
    hasAccessByCodes(['erp:meal-record:update']),
);
const canConfirm = computed(() =>
  hasAccessByCodes(['erp:meal-record:confirm']),
);
const canUnconfirm = computed(() =>
  hasAccessByCodes(['erp:meal-record:unconfirm']),
);

const projectOptions = ref<ErpConstructionProjectApi.Project[]>([]);
const projectId = ref<number>();
const mealDate = ref<string>(dayjs().format('YYYY-MM-DD'));
const mealType = ref<ErpConstructionMealApi.MealType>('LUNCH');
const visibleMonth = ref<string>(dayjs().format('YYYY-MM'));
const unitPrice = ref<number | undefined>(20);
const payeeName = ref<string>('');
const remark = ref<string>('');
const keyword = ref<string>('');

const candidates = ref<ErpConstructionMealApi.MealRecordCandidate[]>([]);
const currentRecord = ref<ErpConstructionMealApi.MealRecord>();
const detailItems = ref<EditableMealItem[]>([]);
const monthStatusMap = ref<
  Record<string, ErpConstructionMealApi.MealRecordMonthStatus>
>({});

const loadingDay = ref(false);
const saving = ref(false);
const dirty = ref(false);

let rowKeySeed = 0;
let dayRequestSeq = 0;
let monthRequestSeq = 0;

const calendarValue = computed<Dayjs>(() => dayjs(mealDate.value));

const isLocked = computed(
  () => currentRecord.value?.status === MEAL_RECORD_STATUS_CONFIRMED,
);

const statusTagInfo = computed(() => {
  const status = currentRecord.value?.status;
  if (status === MEAL_RECORD_STATUS_CONFIRMED) {
    return { color: 'green', label: '已确认（已入应付）' };
  }
  if (status === MEAL_RECORD_STATUS_DRAFT) {
    return { color: 'orange', label: '草稿' };
  }
  return { color: 'default', label: '未登记' };
});

const mealTypeLabel = computed(() =>
  mealType.value === 'DINNER' ? '晚餐' : '中餐',
);

const totalMealCount = computed(() =>
  detailItems.value.reduce(
    (sum, item) => sum + Math.max(1, Math.trunc(Number(item.mealPortions ?? 1))),
    0,
  ),
);

const detailTotalAmount = computed(() =>
  detailItems.value.reduce((sum, item) => sum + Number(item.amount ?? 0), 0),
);

const currentDayStatus = computed(() => monthStatusMap.value[mealDate.value]);

const mealTypeSegmentedOptions = computed(() => [
  {
    label: `中餐${renderMealBadge(currentDayStatus.value?.lunchStatus)}`,
    value: 'LUNCH',
  },
  {
    label: `晚餐${renderMealBadge(currentDayStatus.value?.dinnerStatus)}`,
    value: 'DINNER',
  },
]);

function renderMealBadge(status?: number) {
  if (status === MEAL_RECORD_STATUS_CONFIRMED) {
    return '（已确认）';
  }
  if (status === MEAL_RECORD_STATUS_DRAFT) {
    return '（草稿）';
  }
  return '';
}

const pendingCandidates = computed(() => {
  const selectedIds = new Set(detailItems.value.map((item) => item.workerId));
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

const checkedInPendingCount = computed(
  () =>
    pendingCandidates.value.filter((candidate) => candidate.checkedInToday)
      .length,
);

const {
  paneHeight: upperPaneHeight,
  setSplitContainer,
  handleDividerPointerDown,
} = useResizablePane({
  storageKey: 'erp:meal-record:checkin-height',
  defaultRatio: 0.48,
  minHeight: 330,
  bottomMinHeight: 240,
});

const [PendingGrid, pendingGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: [
      { type: 'checkbox', width: 44 },
      { field: 'workerNo', title: '工号', width: 100 },
      { field: 'workerName', title: '工人', minWidth: 110 },
      { field: 'workTypeName', title: '工种', minWidth: 110 },
      {
        field: 'checkedInToday',
        title: '当日签到',
        width: 110,
        slots: { default: 'checkedInToday' },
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
  } as VxeTableGridOptions<ErpConstructionMealApi.MealRecordCandidate>,
});

const [DetailGrid, detailGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: [
      { type: 'seq', title: '序号', width: 55, fixed: 'left' },
      { field: 'workerNo', title: '工号', width: 100 },
      { field: 'workerName', title: '工人', minWidth: 110 },
      { field: 'workTypeName', title: '工种', minWidth: 110 },
      {
        field: 'mealPortions',
        title: '份数',
        width: 110,
        slots: { default: 'mealPortions' },
      },
      {
        field: 'unitPrice',
        title: '餐标（元）',
        width: 110,
        align: 'right',
        slots: { default: 'unitPrice' },
      },
      {
        field: 'amount',
        title: '小计（元）',
        width: 120,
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
  } as VxeTableGridOptions<EditableMealItem>,
});

function round6(value: number) {
  return Math.round((value + Number.EPSILON) * 1e6) / 1e6;
}

function recalcAllRows() {
  const price = Number(unitPrice.value ?? 0);
  for (const row of detailItems.value) {
    const portions = Math.max(1, Math.trunc(Number(row.mealPortions ?? 1)));
    row.mealPortions = portions;
    row.unitPrice = price;
    row.amount = round6(price * portions);
  }
}

async function syncPendingGrid() {
  await nextTick();
  await pendingGridApi.grid?.reloadData?.(pendingCandidates.value);
}

async function syncDetailGrid() {
  await nextTick();
  await detailGridApi.grid?.reloadData?.(detailItems.value);
}

async function syncGrids() {
  await Promise.all([syncPendingGrid(), syncDetailGrid()]);
}

async function loadMonthMarkers(monthYm = visibleMonth.value) {
  if (!projectId.value) {
    monthStatusMap.value = {};
    return;
  }
  const seq = ++monthRequestSeq;
  try {
    const list = await getMealRecordMonthStatus({
      projectId: projectId.value,
      monthYm,
    });
    if (seq !== monthRequestSeq) {
      return;
    }
    const map: Record<string, ErpConstructionMealApi.MealRecordMonthStatus> =
      {};
    for (const item of list ?? []) {
      const dateStr = toDateString(item.mealDate);
      if (dateStr) {
        map[dateStr] = item;
      }
    }
    monthStatusMap.value = map;
  } catch {
    if (seq === monthRequestSeq) {
      monthStatusMap.value = {};
    }
  }
}

async function loadDayState() {
  if (!projectId.value || !mealDate.value) {
    candidates.value = [];
    currentRecord.value = undefined;
    detailItems.value = [];
    payeeName.value = '';
    remark.value = '';
    dirty.value = false;
    await syncGrids();
    return;
  }
  const seq = ++dayRequestSeq;
  loadingDay.value = true;
  try {
    const [candidateList, record] = await Promise.all([
      getMealRecordCandidates({
        projectId: projectId.value,
        mealDate: mealDate.value,
      }),
      getMealRecordByDate({
        projectId: projectId.value,
        mealDate: mealDate.value,
        mealType: mealType.value,
      }),
    ]);
    if (seq !== dayRequestSeq) {
      return;
    }
    candidates.value = candidateList ?? [];
    currentRecord.value = record ?? undefined;
    if (record) {
      unitPrice.value = Number(record.unitPrice ?? 20);
      payeeName.value = record.payeeName ?? '';
      remark.value = record.remark ?? '';
      detailItems.value = (record.items ?? []).map((item) => ({
        _rowKey: ++rowKeySeed,
        workerId: item.workerId,
        workerNo: item.workerNo,
        workerName: item.workerName ?? '',
        workTypeId: item.workTypeId,
        workTypeName: item.workTypeName,
        mealPortions: Math.max(1, Number(item.mealPortions ?? 1)),
        unitPrice: Number(item.unitPrice ?? record.unitPrice ?? 0),
        amount: Number(item.amount ?? 0),
        remark: item.remark ?? '',
      }));
    } else {
      const defaultPrice = await getMealDefaultUnitPrice({
        projectId: projectId.value,
        mealType: mealType.value,
      }).catch(() => null);
      if (seq !== dayRequestSeq) {
        return;
      }
      if (defaultPrice !== null && defaultPrice !== undefined && defaultPrice > 0) {
        unitPrice.value = Number(defaultPrice);
      } else if (!(Number(unitPrice.value ?? 0) > 0)) {
        unitPrice.value = 20;
      }
      payeeName.value = '';
      remark.value = '';
      detailItems.value = [];
    }
    dirty.value = false;
    await pendingGridApi.grid?.clearCheckboxRow?.();
    await syncGrids();
  } catch {
    if (seq === dayRequestSeq) {
      candidates.value = [];
      currentRecord.value = undefined;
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

function getMealDotClass(status?: number) {
  if (status === MEAL_RECORD_STATUS_CONFIRMED) {
    return 'bg-green-500';
  }
  if (status === MEAL_RECORD_STATUS_DRAFT) {
    return 'bg-orange-500';
  }
  return 'opacity-0';
}

function confirmDiscardIfDirty(onProceed: () => void) {
  if (!dirty.value) {
    onProceed();
    return;
  }
  Modal.confirm({
    title: '放弃未保存的餐费修改？',
    content: '当前餐次有未保存的勾选调整，切换后将丢失，是否继续？',
    okText: '放弃并切换',
    cancelText: '留在本页',
    onOk: () => {
      dirty.value = false;
      onProceed();
    },
  });
}

function handleProjectChange(val: number | undefined) {
  if (val === projectId.value) {
    return;
  }
  confirmDiscardIfDirty(() => {
    projectId.value = val;
    rememberWorkspaceProject(val);
  });
}

function handleDateSelect(date: Dayjs | string) {
  const nextDate = dayjs(date).format('YYYY-MM-DD');
  if (nextDate === mealDate.value) {
    return;
  }
  confirmDiscardIfDirty(() => {
    mealDate.value = nextDate;
    const nextMonth = dayjs(nextDate).format('YYYY-MM');
    if (nextMonth !== visibleMonth.value) {
      visibleMonth.value = nextMonth;
      void loadMonthMarkers(nextMonth);
    }
  });
}

function handleMealTypeChange(val: number | string) {
  const nextType = val === 'DINNER' ? 'DINNER' : 'LUNCH';
  if (nextType === mealType.value) {
    return;
  }
  confirmDiscardIfDirty(() => {
    mealType.value = nextType;
  });
}

function handleCalendarPanelChange(date: Dayjs | string) {
  const nextMonth = dayjs(date).format('YYYY-MM');
  if (nextMonth !== visibleMonth.value) {
    visibleMonth.value = nextMonth;
    void loadMonthMarkers(nextMonth);
  }
}

function handleUnitPriceChange() {
  if (isLocked.value) {
    return;
  }
  recalcAllRows();
  dirty.value = true;
}

async function handleSelectAll() {
  if (isLocked.value || !canEdit.value || !pendingGridApi.grid) {
    return;
  }
  if (pendingCandidates.value.length > 0) {
    await pendingGridApi.grid.setCheckboxRow(pendingCandidates.value, true);
  }
}

async function handleClearSelection() {
  await pendingGridApi.grid?.clearCheckboxRow?.();
}

function appendWorkers(list: ErpConstructionMealApi.MealRecordCandidate[]) {
  const existingIds = new Set(detailItems.value.map((item) => item.workerId));
  const price = Number(unitPrice.value ?? 0);
  let added = 0;
  for (const candidate of list) {
    if (existingIds.has(candidate.workerId)) {
      continue;
    }
    detailItems.value.push({
      _rowKey: ++rowKeySeed,
      workerId: candidate.workerId,
      workerNo: candidate.workerNo,
      workerName: candidate.workerName,
      workTypeId: candidate.workTypeId,
      workTypeName: candidate.workTypeName,
      mealPortions: 1,
      unitPrice: price,
      amount: round6(price),
      remark: '',
    });
    added++;
  }
  return added;
}

async function handleAddSelected() {
  if (isLocked.value || !canEdit.value) {
    return;
  }
  const selected = (pendingGridApi.grid?.getCheckboxRecords?.() ??
    []) as ErpConstructionMealApi.MealRecordCandidate[];
  if (selected.length === 0) {
    message.warning('请先勾选待选工人');
    return;
  }
  const added = appendWorkers(selected);
  if (added === 0) {
    message.warning('所选工人已在本餐明细中');
    return;
  }
  dirty.value = true;
  await pendingGridApi.grid?.clearCheckboxRow?.();
  await syncGrids();
}

async function handleImportCheckedIn() {
  if (isLocked.value || !canEdit.value) {
    return;
  }
  const checkedInList = pendingCandidates.value.filter(
    (candidate) => candidate.checkedInToday,
  );
  if (checkedInList.length === 0) {
    message.info('当前项目当日暂无未加入的已签到工人');
    return;
  }
  const added = appendWorkers(checkedInList);
  dirty.value = true;
  await pendingGridApi.grid?.clearCheckboxRow?.();
  await syncGrids();
  message.success(`已带入 ${added} 名当日签到工人`);
}

async function handleRemoveItem(row: EditableMealItem) {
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

function handlePortionsChange(row: EditableMealItem) {
  if (isLocked.value) {
    return;
  }
  const price = Number(unitPrice.value ?? 0);
  const portions = Math.max(1, Math.trunc(Number(row.mealPortions ?? 1)));
  row.mealPortions = portions;
  row.unitPrice = price;
  row.amount = round6(price * portions);
  dirty.value = true;
}

function validateBeforeSubmit(): string | undefined {
  if (!projectId.value) {
    return '请选择项目';
  }
  if (!(Number(unitPrice.value) > 0)) {
    return '请输入大于 0 的餐标单价';
  }
  if (detailItems.value.length === 0) {
    return '请先勾选并加入本餐用餐工人';
  }
  for (const row of detailItems.value) {
    if (!Number.isInteger(Number(row.mealPortions)) || Number(row.mealPortions) < 1) {
      return `工人「${row.workerName}」的餐份数必须为大于等于 1 的整数`;
    }
  }
  return undefined;
}

function buildPayload(): ErpConstructionMealApi.MealRecordSaveReq {
  return {
    projectId: projectId.value!,
    mealDate: mealDate.value,
    mealType: mealType.value,
    unitPrice: Number(unitPrice.value),
    payeeName: payeeName.value.trim() || undefined,
    remark: remark.value.trim() || undefined,
    items: detailItems.value.map((row) => ({
      workerId: row.workerId,
      mealPortions: Math.max(1, Math.trunc(Number(row.mealPortions ?? 1))),
      remark: row.remark?.trim() || undefined,
    })),
  };
}

async function handleSaveDraft() {
  if (isLocked.value) {
    return;
  }
  const errMsg = validateBeforeSubmit();
  if (errMsg) {
    message.warning(errMsg);
    return;
  }
  saving.value = true;
  try {
    await saveMealRecord(buildPayload());
    dirty.value = false;
    message.success('餐费草稿已保存');
    await Promise.all([loadDayState(), loadMonthMarkers()]);
    emit('saved');
  } finally {
    saving.value = false;
  }
}

async function handleSaveAndConfirm() {
  if (isLocked.value) {
    return;
  }
  const errMsg = validateBeforeSubmit();
  if (errMsg) {
    message.warning(errMsg);
    return;
  }
  saving.value = true;
  try {
    await saveAndConfirmMealRecord(buildPayload());
    dirty.value = false;
    message.success('已确认并进入应付台账');
    await Promise.all([loadDayState(), loadMonthMarkers()]);
    emit('saved');
  } finally {
    saving.value = false;
  }
}

async function handleUnconfirm() {
  if (!currentRecord.value?.id) {
    return;
  }
  Modal.confirm({
    title: '退回草稿？',
    content: '退回后将冲减对应项目费用成本并移出应付台账，是否继续？',
    okText: '确认退回',
    cancelText: '取消',
    onOk: async () => {
      await unconfirmMealRecord(currentRecord.value!.id!);
      message.success('已退回草稿');
      await Promise.all([loadDayState(), loadMonthMarkers()]);
      emit('saved');
    },
  });
}

async function openTarget(params: {
  mealDate: string;
  mealType: ErpConstructionMealApi.MealType;
  projectId: number;
}) {
  const applyTarget = () => {
    projectId.value = params.projectId;
    mealDate.value = params.mealDate;
    mealType.value = params.mealType;
    const nextMonth = dayjs(params.mealDate).format('YYYY-MM');
    if (nextMonth !== visibleMonth.value) {
      visibleMonth.value = nextMonth;
    }
    void loadMonthMarkers(nextMonth);
    void loadDayState();
  };
  confirmDiscardIfDirty(applyTarget);
}

defineExpose({ openTarget });

watch(projectId, () => {
  void loadDayState();
  void loadMonthMarkers();
});

watch([mealDate, mealType], () => {
  void loadDayState();
});

watch(keyword, () => {
  void syncPendingGrid();
});

onMounted(async () => {
  const projects = await getProjectSimpleList();
  projectOptions.value = projects;
  if (!projectId.value) {
    projectId.value =
      (await getWorkspaceFilterProjectId()) ??
      resolveDefaultProjectId(projects);
  }
});
</script>

<template>
  <div :ref="setSplitContainer" class="flex h-full min-h-0 flex-col">
    <!-- 顶部上下文栏（不含收款方） -->
    <Card size="small" class="mb-3 shrink-0">
      <div class="flex flex-wrap items-center justify-between gap-3">
        <div class="flex flex-wrap items-center gap-3">
          <div class="flex items-center gap-2">
            <span class="text-sm text-muted-foreground">项目</span>
            <Select
              :value="projectId"
              :options="projectOptions"
              :field-names="{ label: 'name', value: 'id' }"
              class="w-60"
              show-search
              allow-clear
              placeholder="请选择项目"
              @change="(val) => handleProjectChange(val as number | undefined)"
            />
          </div>
          <div class="flex items-center gap-2">
            <span class="text-sm text-muted-foreground">餐次</span>
            <Segmented
              :value="mealType"
              :options="mealTypeSegmentedOptions"
              @change="handleMealTypeChange"
            />
          </div>
          <div class="flex items-center gap-2">
            <span class="text-sm text-muted-foreground">餐标（元/餐）</span>
            <InputNumber
              v-model:value="unitPrice"
              :min="0.01"
              :precision="2"
              :step="5"
              :disabled="isLocked"
              class="w-28"
              placeholder="餐标"
              @change="handleUnitPriceChange"
            />
          </div>
        </div>
        <div class="flex flex-wrap items-center gap-2 text-sm">
          <span class="text-muted-foreground">用餐日期：</span>
          <span class="font-medium text-foreground">{{ mealDate }}</span>
          <Tag :color="statusTagInfo.color">{{ statusTagInfo.label }}</Tag>
          <span
            v-if="currentRecord?.no"
            class="text-xs text-muted-foreground"
          >
            单号：{{ currentRecord.no }}
          </span>
        </div>
      </div>
    </Card>

    <!-- 上栏：左日历 + 右待选工人 -->
    <div
      class="flex shrink-0 gap-3"
      :style="{
        height: `${upperPaneHeight}px`,
        minHeight: '330px',
        maxHeight: 'calc(100% - 296px)',
      }"
    >
      <Card
        size="small"
        title="用餐日期（左点=中餐，右点=晚餐）"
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
          class="meal-calendar"
          @select="handleDateSelect"
          @panel-change="handleCalendarPanelChange"
        >
          <template #dateFullCellRender="{ current }">
            <div
              class="ant-picker-cell-inner ant-picker-calendar-date meal-cal-cell"
            >
              <span class="meal-cal-num">{{ current.date() }}</span>
              <span class="meal-cal-dots">
                <span
                  class="meal-cal-dot"
                  :class="
                    getMealDotClass(
                      monthStatusMap[current.format('YYYY-MM-DD')]?.lunchStatus,
                    )
                  "
                ></span>
                <span
                  class="meal-cal-dot"
                  :class="
                    getMealDotClass(
                      monthStatusMap[current.format('YYYY-MM-DD')]?.dinnerStatus,
                    )
                  "
                ></span>
              </span>
            </div>
          </template>
        </Calendar>
        <div
          class="mt-2 flex shrink-0 items-center justify-center gap-4 text-xs text-muted-foreground"
        >
          <span class="flex items-center gap-1">
            <span class="inline-block size-2 rounded-full bg-orange-500"></span>
            草稿
          </span>
          <span class="flex items-center gap-1">
            <span class="inline-block size-2 rounded-full bg-green-500"></span>
            已确认
          </span>
        </div>
      </Card>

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
          <span>待勾选工人（{{ pendingCandidates.length }} 人）</span>
        </template>
        <template #extra>
          <div class="flex flex-wrap items-center gap-2">
            <Input
              v-model:value="keyword"
              class="w-40"
              size="small"
              placeholder="按姓名或工号搜索"
              allow-clear
            />
            <Button
              size="small"
              :disabled="
                isLocked || !canEdit || checkedInPendingCount === 0 || !projectId
              "
              @click="handleImportCheckedIn"
            >
              带入当日签到（{{ checkedInPendingCount }}）
            </Button>
            <Button
              size="small"
              :disabled="isLocked || !canEdit || pendingCandidates.length === 0"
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
              :disabled="isLocked || !canEdit || !projectId"
              @click="handleAddSelected"
            >
              加入{{ mealTypeLabel }}
            </Button>
          </div>
        </template>
        <div class="min-h-0 flex-1">
          <PendingGrid class="h-full" :loading="loadingDay">
            <template #checkedInToday="{ row }">
              <Tag v-if="row.checkedInToday" color="green">已签到</Tag>
              <span v-else class="text-xs text-muted-foreground">未签到</span>
            </template>
          </PendingGrid>
        </div>
      </Card>
    </div>

    <!-- 拖拽分隔条 -->
    <div
      class="group flex h-3 shrink-0 cursor-row-resize items-center justify-center"
      role="separator"
      aria-orientation="horizontal"
      title="拖动调整上下栏高度"
      @pointerdown="handleDividerPointerDown"
    >
      <span
        class="h-1 w-16 rounded-full bg-muted transition-colors group-hover:bg-primary"
      ></span>
    </div>

    <!-- 下栏：本餐明细与操作 -->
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
          <span>
            {{ mealDate }} · {{ mealTypeLabel }}明细（{{ detailItems.length }} 人 /
            {{ totalMealCount }} 餐）
          </span>
          <span class="text-sm font-semibold text-primary">
            总额：¥{{ formatMoney(detailTotalAmount) }}
          </span>
          <span
            v-if="currentRecord && Number(currentRecord.paidAmount ?? 0) > 0"
            class="text-xs text-muted-foreground"
          >
            （已付 ¥{{ formatMoney(currentRecord.paidAmount) }}）
          </span>
        </div>
      </template>
      <template #extra>
        <div class="flex flex-wrap items-center gap-2">
          <template v-if="!isLocked">
            <Button
              :loading="saving"
              :disabled="detailItems.length === 0 || !canEdit || !projectId"
              @click="handleSaveDraft"
            >
              保存草稿
            </Button>
            <Button
              v-if="canConfirm"
              type="primary"
              :loading="saving"
              :disabled="detailItems.length === 0 || !canEdit || !projectId"
              @click="handleSaveAndConfirm"
            >
              保存并确认入应付
            </Button>
          </template>
          <template v-else>
            <span class="text-xs text-muted-foreground">
              已确认并进入应付台账
            </span>
              <Button
                v-if="canUnconfirm && Number(currentRecord?.paidAmount ?? 0) === 0"
                danger
                size="small"
                @click="handleUnconfirm"
              >
                退回
              </Button>
          </template>
        </div>
      </template>

      <div class="min-h-0 flex-1">
        <DetailGrid class="h-full" :loading="loadingDay">
          <template #mealPortions="{ row }">
            <InputNumber
              v-model:value="row.mealPortions"
              :min="1"
              :precision="0"
              :step="1"
              :disabled="isLocked"
              class="w-full"
              @change="handlePortionsChange(row)"
            />
          </template>
          <template #unitPrice="{ row }">
            <span>{{ formatMoney(row.unitPrice) }}</span>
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

      <!-- 底部选填收款方与整单备注（不在顶部栏） -->
      <div
        class="mt-2 flex shrink-0 flex-wrap items-center gap-4 border-t border-border pt-2 text-sm"
      >
        <div class="flex items-center gap-2">
          <span class="text-xs text-muted-foreground">收款方（选填）</span>
          <Input
            v-model:value="payeeName"
            :disabled="isLocked"
            class="!w-48"
            size="small"
            placeholder="留空默认按「餐费」入应付"
            allow-clear
            @change="dirty = true"
          />
        </div>
        <div class="flex flex-1 items-center gap-2">
          <span class="text-xs text-muted-foreground">整单备注</span>
          <Input
            v-model:value="remark"
            :disabled="isLocked"
            class="max-w-md flex-1"
            size="small"
            placeholder="整单备注（选填）"
            allow-clear
            @change="dirty = true"
          />
        </div>
      </div>
    </Card>
  </div>
</template>

<style scoped>
.meal-calendar :deep(.ant-picker-cell) {
  padding: 2px 0;
  vertical-align: middle;
}

.meal-calendar :deep(.meal-cal-cell) {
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

.meal-calendar :deep(.meal-cal-num) {
  font-size: 13px;
  line-height: 16px;
}

.meal-calendar :deep(.meal-cal-dots) {
  display: inline-flex;
  gap: 3px;
  align-items: center;
}

.meal-calendar :deep(.meal-cal-dot) {
  display: inline-block;
  flex-shrink: 0;
  width: 5px;
  height: 5px;
  border-radius: 9999px;
}

.meal-calendar :deep(.ant-picker-cell-today .meal-cal-cell) {
  border-color: var(--ant-color-primary, #1677ff);
}

.meal-calendar :deep(.ant-picker-cell-selected .meal-cal-cell) {
  color: #fff;
  background-color: var(--ant-color-primary, #1677ff);
}

.meal-calendar :deep(.ant-picker-cell-selected .meal-cal-dot) {
  background-color: #fff;
}
</style>
