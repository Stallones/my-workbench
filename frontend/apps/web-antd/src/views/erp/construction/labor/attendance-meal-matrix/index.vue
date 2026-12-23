<script lang="ts" setup>
import type { Dayjs } from 'dayjs';

import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';
import type {
  CellParts,
  MatrixFocus,
  MatrixModel,
  SplitSummary,
} from './model';

import { computed, onMounted, reactive, ref } from 'vue';
import { useRoute } from 'vue-router';

import { Page } from '@vben/common-ui';

import {
  Alert,
  Button,
  DatePicker,
  Empty,
  Segmented,
  Select,
  Spin,
} from 'ant-design-vue';
import dayjs from 'dayjs';

import { getAttendanceMealMatrixMonthly } from '#/api/erp/construction/labor/attendance-meal-matrix';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import {
  getWorkspaceFilterProjectId,
  rememberWorkspaceProject,
  resolveDefaultProjectId,
} from '#/views/erp/construction/shared/use-default-project';

import {
  createEmptySplit,
  FOCUS_OPTIONS,
  normalizeMatrixResponse,
  normalizeMonthValue,
  resolveMatrixView,
} from './model';
import MatrixGrid from './modules/matrix-grid.vue';
import SummaryCards from './modules/summary-cards.vue';

import './styles.css';

defineOptions({ name: 'ErpConstructionLaborAttendanceMealMatrix' });

type LayoutVariant = 'baseline' | 'compact' | 'dense';

interface MatrixRequest {
  month?: string;
  projectId: number;
}

interface ProjectMeta {
  projectEndDate?: string;
  projectId: number;
  projectName: string;
  projectStartDate?: string;
}

const emptyCellPartsMap = new Map<string, CellParts>();
const emptyWorkerTotalsMap = new Map<number, SplitSummary>();
const simpleEmptyImage = Empty.PRESENTED_IMAGE_SIMPLE;
const route = useRoute();

const layoutVariant = computed<LayoutVariant>(() => {
  if (!import.meta.env.DEV) {
    return 'dense';
  }
  const raw = route.query.layout;
  const value = Array.isArray(raw) ? raw[0] : raw;
  return value === 'baseline' || value === 'compact' || value === 'dense'
    ? value
    : 'dense';
});

const projects = ref<ErpConstructionProjectApi.Project[]>([]);
const projectsLoading = ref(false);
const projectsError = ref<null | string>(null);
const projectId = ref<number | undefined>(undefined);

const matrix = ref<MatrixModel | null>(null);
const projectMeta = ref<ProjectMeta | null>(null);
const selectedMonth = ref<string | undefined>(undefined);
const monthRange = reactive<{ first?: string; last?: string }>({
  first: undefined,
  last: undefined,
});
const loading = ref(false);
const requestError = ref<null | string>(null);
const lastRequest = ref<MatrixRequest | null>(null);

const focus = ref<MatrixFocus>('all');

let projectsSeq = 0;
let requestSeq = 0;

const projectSelectOptions = computed(() =>
  projects.value
    .filter(
      (
        project,
      ): project is ErpConstructionProjectApi.Project & { id: number } =>
        typeof project.id === 'number' && Number.isFinite(project.id),
    )
    .map((project) => ({
      label: project.name?.trim() || `项目 ${project.id}`,
      value: project.id,
    })),
);

const monthBoundsReady = computed(() =>
  Boolean(monthRange.first && monthRange.last),
);

const monthPlaceholder = computed(() =>
  monthBoundsReady.value ? '选择月份' : '暂无月份',
);

const canPrevMonth = computed(() => {
  if (loading.value || !selectedMonth.value || !monthRange.first) {
    return false;
  }
  return selectedMonth.value > monthRange.first;
});

const canNextMonth = computed(() => {
  if (loading.value || !selectedMonth.value || !monthRange.last) {
    return false;
  }
  return selectedMonth.value < monthRange.last;
});

const resolvedView = computed(() => {
  if (!matrix.value) {
    return null;
  }
  return resolveMatrixView(matrix.value, focus.value);
});

const filtered = computed(() => focus.value !== 'all');

const summaryTotals = computed<SplitSummary>(
  () => resolvedView.value?.totals.grand ?? createEmptySplit(),
);

const workerTotals = computed(
  () => resolvedView.value?.totals.workers ?? emptyWorkerTotalsMap,
);

const matrixCellParts = computed(
  () => resolvedView.value?.cellParts ?? emptyCellPartsMap,
);

const hasMatrixRecords = computed(() => Boolean(matrix.value?.hasRecords));

const hasMatrixEmpty = computed(() =>
  Boolean(matrix.value && !matrix.value.hasRecords),
);

const matrixDays = computed(() =>
  matrix.value?.hasRecords ? matrix.value.days : [],
);

const matrixWorkers = computed(() =>
  matrix.value?.hasRecords ? matrix.value.workers : [],
);

const matrixDayCount = computed(() => matrixDays.value.length);

const matrixWorkerCount = computed(() => matrixWorkers.value.length);

const projectNameText = computed(() => projectMeta.value?.projectName ?? '');

const projectPeriodText = computed(() => {
  const start = projectMeta.value?.projectStartDate;
  const end = projectMeta.value?.projectEndDate;
  if (start && end) {
    return `${start} ~ ${end}`;
  }
  if (start) {
    return `${start} ~ 至今`;
  }
  return start || end || '';
});

const matrixRangeText = computed(() => {
  if (!matrix.value?.hasRecords) {
    return '';
  }
  const start = matrix.value.rangeStartDate;
  const end = matrix.value.rangeEndDate;
  if (start && end) {
    return `${start} ~ ${end}`;
  }
  return start || end || '';
});

const hasMeta = computed(() =>
  Boolean(
    projectNameText.value ||
    projectPeriodText.value ||
    matrixRangeText.value ||
    hasMatrixRecords.value,
  ),
);

function getErrorMessage(error: unknown, fallback: string): string {
  if (error !== null && typeof error === 'object') {
    const record = error as {
      data?: { message?: unknown; msg?: unknown };
      message?: unknown;
      response?: { data?: { message?: unknown; msg?: unknown } };
    };
    const candidates = [
      record.data?.msg,
      record.data?.message,
      record.response?.data?.msg,
      record.response?.data?.message,
      record.message,
    ];
    for (const candidate of candidates) {
      if (typeof candidate === 'string' && candidate.trim()) {
        return candidate.trim();
      }
    }
  }
  return fallback;
}

function extractMonthValue(value: unknown): string | undefined {
  if (
    value !== null &&
    typeof value === 'object' &&
    'format' in value &&
    typeof (value as { format?: unknown }).format === 'function'
  ) {
    const formatted = (value as { format: (pattern: string) => string }).format(
      'YYYY-MM',
    );
    return normalizeMonthValue(formatted);
  }
  return normalizeMonthValue(value);
}

function clearMonthRange() {
  monthRange.first = undefined;
  monthRange.last = undefined;
}

function isMonthDisabled(current: Dayjs): boolean {
  if (!current || typeof current.format !== 'function') {
    return true;
  }
  if (!monthRange.first || !monthRange.last) {
    return true;
  }
  const month = current.format('YYYY-MM');
  return month < monthRange.first || month > monthRange.last;
}

async function requestMatrix(request: MatrixRequest) {
  const seq = ++requestSeq;
  lastRequest.value = { ...request };
  loading.value = true;
  requestError.value = null;
  matrix.value = null;
  selectedMonth.value = request.month;

  try {
    const response = await getAttendanceMealMatrixMonthly(
      request.month
        ? { month: request.month, projectId: request.projectId }
        : { projectId: request.projectId },
    );
    if (seq !== requestSeq) {
      return;
    }
    if (!response) {
      throw new Error('接口未返回月度矩阵数据');
    }
    const normalized = normalizeMatrixResponse(response);
    matrix.value = normalized;
    projectMeta.value = {
      projectId: normalized.projectId,
      projectName: normalized.projectName,
      projectStartDate: normalized.projectStartDate,
      projectEndDate: normalized.projectEndDate,
    };
    if (normalized.hasRecords) {
      monthRange.first = normalized.firstMonth;
      monthRange.last = normalized.lastMonth;
      selectedMonth.value =
        normalized.selectedMonth ?? request.month ?? undefined;
    } else {
      clearMonthRange();
      selectedMonth.value = undefined;
    }
  } catch (error) {
    if (seq !== requestSeq) {
      return;
    }
    requestError.value = getErrorMessage(error, '加载考勤就餐矩阵失败');
  } finally {
    if (seq === requestSeq) {
      loading.value = false;
    }
  }
}

async function loadProjects() {
  const seq = ++projectsSeq;
  requestSeq += 1;
  loading.value = false;
  projectsLoading.value = true;
  projectsError.value = null;

  try {
    const list = await getProjectSimpleList();
    if (seq !== projectsSeq) {
      return;
    }
    projectsLoading.value = false;
    projects.value = Array.isArray(list) ? list : [];
    const workspaceProjectId = await getWorkspaceFilterProjectId();
    const defaultProjectId = resolveDefaultProjectId(projects.value);
    const firstProjectId = projects.value.find(
      (project) => typeof project.id === 'number',
    )?.id;
    const nextProjectId =
      workspaceProjectId ?? defaultProjectId ?? firstProjectId;

    matrix.value = null;
    projectMeta.value = null;
    selectedMonth.value = undefined;
    requestError.value = null;
    clearMonthRange();

    if (nextProjectId === undefined) {
      projectId.value = undefined;
      return;
    }
    projectId.value = nextProjectId;
    void requestMatrix({ projectId: nextProjectId });
  } catch (error) {
    if (seq !== projectsSeq) {
      return;
    }
    projectsLoading.value = false;
    projects.value = [];
    projectId.value = undefined;
    matrix.value = null;
    projectMeta.value = null;
    selectedMonth.value = undefined;
    requestError.value = null;
    clearMonthRange();
    projectsError.value = getErrorMessage(error, '加载项目列表失败');
  } finally {
    if (seq === projectsSeq) {
      projectsLoading.value = false;
    }
  }
}

function retryProjects() {
  if (projectsLoading.value) {
    return;
  }
  void loadProjects();
}

function retryMatrix() {
  if (loading.value || !lastRequest.value) {
    return;
  }
  void requestMatrix(lastRequest.value);
}

function handleProjectChange(value: unknown) {
  const nextProjectId = typeof value === 'number' ? value : Number(value);
  if (
    !Number.isFinite(nextProjectId) ||
    nextProjectId <= 0 ||
    nextProjectId === projectId.value
  ) {
    return;
  }
  projectId.value = nextProjectId;
  rememberWorkspaceProject(nextProjectId);
  matrix.value = null;
  projectMeta.value = null;
  selectedMonth.value = undefined;
  requestError.value = null;
  clearMonthRange();
  void requestMatrix({ projectId: nextProjectId });
}

function handleMonthChange(value: unknown) {
  if (loading.value || !projectId.value) {
    return;
  }
  const month = extractMonthValue(value);
  if (!month) {
    return;
  }
  if (monthRange.first && month < monthRange.first) {
    return;
  }
  if (monthRange.last && month > monthRange.last) {
    return;
  }
  if (month === selectedMonth.value && matrix.value) {
    return;
  }
  void requestMatrix({ month, projectId: projectId.value });
}

function shiftMonth(offset: -1 | 1) {
  if (loading.value || !projectId.value || !selectedMonth.value) {
    return;
  }
  const target = dayjs(`${selectedMonth.value}-01`)
    .add(offset, 'month')
    .format('YYYY-MM');
  if (monthRange.first && target < monthRange.first) {
    return;
  }
  if (monthRange.last && target > monthRange.last) {
    return;
  }
  void requestMatrix({ month: target, projectId: projectId.value });
}

function handleFocusChange(value: unknown) {
  if (value === 'all' || value === 'attendance' || value === 'meal') {
    focus.value = value;
  }
}

onMounted(() => {
  void loadProjects();
});
</script>

<template>
  <Page auto-content-height>
    <div
      class="amm-page"
      :class="{
        'amm-page--compact': layoutVariant !== 'baseline',
        'amm-page--dense': layoutVariant === 'dense',
      }"
    >
      <header class="amm-topbar">
        <div class="amm-topbar-main">
          <h1 class="amm-page-title">考勤就餐汇总</h1>
          <p class="amm-page-subtitle">
            按月核对出勤、工时、加班与中晚餐人次；底色区分确认状态。
          </p>
          <div v-if="hasMeta" class="amm-meta">
            <span v-if="projectNameText" class="amm-meta-item">
              项目：{{ projectNameText }}
            </span>
            <span v-if="projectPeriodText" class="amm-meta-item">
              项目周期：{{ projectPeriodText }}
            </span>
            <span v-if="matrixRangeText" class="amm-meta-item">
              记录范围：{{ matrixRangeText }}
            </span>
            <span v-if="hasMatrixRecords" class="amm-meta-item">
              全月 {{ matrixDayCount }} 天 · {{ matrixWorkerCount }} 人
            </span>
          </div>
        </div>

        <div class="amm-controls">
          <div class="amm-control-group">
            <span class="amm-control-label">项目</span>
            <Select
              :disabled="projectsLoading || projectSelectOptions.length === 0"
              :loading="projectsLoading"
              :options="projectSelectOptions"
              :value="projectId"
              class="amm-project-select"
              option-filter-prop="label"
              placeholder="请选择项目"
              show-search
              size="small"
              @change="handleProjectChange"
            />
          </div>

          <div class="amm-control-group">
            <span class="amm-control-label">月份</span>
            <div class="amm-month-controls">
              <Button
                :disabled="!canPrevMonth"
                aria-label="上一月"
                size="small"
                @click="shiftMonth(-1)"
              >
                上一月
              </Button>
              <DatePicker
                :allow-clear="false"
                :disabled="!monthBoundsReady || loading"
                :disabled-date="isMonthDisabled"
                :placeholder="monthPlaceholder"
                :value="selectedMonth"
                class="amm-month-picker"
                format="YYYY-MM"
                picker="month"
                size="small"
                value-format="YYYY-MM"
                @change="handleMonthChange"
              />
              <Button
                :disabled="!canNextMonth"
                aria-label="下一月"
                size="small"
                @click="shiftMonth(1)"
              >
                下一月
              </Button>
            </div>
          </div>

          <div class="amm-control-group">
            <span class="amm-control-label">范围</span>
            <Segmented
              :options="FOCUS_OPTIONS"
              :value="focus"
              size="small"
              @change="handleFocusChange"
            />
          </div>

        </div>
      </header>

      <main class="amm-main">
        <div v-if="projectsLoading" class="amm-state-panel">
          <Spin size="large" />
          <span class="amm-loading-text">正在加载项目…</span>
        </div>

        <div v-else-if="projectsError" class="amm-state-panel">
          <Alert
            class="amm-error-alert"
            :message="projectsError"
            show-icon
            type="error"
          />
          <Button size="small" type="primary" @click="retryProjects">
            重新加载项目
          </Button>
        </div>

        <div v-else-if="!projectId" class="amm-state-panel">
          <Empty :image="simpleEmptyImage" description="暂无可查询的项目">
            <div class="amm-empty-hint">
              请先在项目管理中创建项目并配置开工、竣工日期。
            </div>
          </Empty>
        </div>

        <div v-else-if="loading" class="amm-state-panel">
          <Spin size="large" />
          <span class="amm-loading-text">正在加载考勤就餐矩阵…</span>
        </div>

        <div v-else-if="requestError" class="amm-state-panel">
          <Alert
            class="amm-error-alert"
            :message="requestError"
            show-icon
            type="error"
          />
          <Button size="small" type="primary" @click="retryMatrix">
            重试
          </Button>
        </div>

        <div v-else-if="hasMatrixEmpty" class="amm-state-panel">
          <Empty
            :image="simpleEmptyImage"
            description="该项目暂无考勤或就餐记录"
          >
            <div class="amm-empty-hint">
              仅展示后端已存在的记录；录入考勤或就餐后，汇总矩阵会自动出现。
            </div>
          </Empty>
        </div>

        <template v-else-if="hasMatrixRecords">
          <SummaryCards
            :filtered="filtered"
            :focus="focus"
            :totals="summaryTotals"
          />

          <MatrixGrid
            :cell-parts="matrixCellParts"
            :days="matrixDays"
            :focus="focus"
            :totals-first="layoutVariant === 'dense'"
            :worker-totals="workerTotals"
            :workers="matrixWorkers"
          />
        </template>
      </main>
    </div>
  </Page>
</template>
