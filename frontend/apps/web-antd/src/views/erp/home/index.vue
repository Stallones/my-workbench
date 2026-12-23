<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';

import type { ErpOverviewApi } from '#/api/erp/statistics/overview';

import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';

import { useAccess } from '@vben/access';
import { Page } from '@vben/common-ui';
import { IconifyIcon } from '@vben/icons';

import { Card, Select, Spin, Table, Tag, Tooltip } from 'ant-design-vue';

import { getErpOverview } from '#/api/erp/statistics/overview';
import { useErpProjectStore } from '#/store/erp-project';
import { useProjectSync } from '#/views/erp/construction/shared/use-project-sync';

import AttendanceTrendChart from './modules/attendance-trend-chart.vue';
import TimeSummaryChart from './modules/time-summary-chart.vue';

/** ERP 概览 */
defineOptions({ name: 'ErpHome' });

interface TodoMeta {
  group: 'business' | 'finance';
  highlighted?: boolean;
  key: string;
  path: string;
  permission: string;
  title: string;
}

interface TodoDisplayItem extends TodoMeta {
  count: number;
  extraGlobalCount?: number;
}

const TODO_META: TodoMeta[] = [
  // 待人工确认（财务红线）
  {
    group: 'finance',
    key: 'PAYMENT_PENDING',
    path: '/erp/finance/cash-settlement',
    permission: 'erp:payment:query',
    title: '付款待审批/过账',
  },
  {
    group: 'finance',
    key: 'REIMBURSE_PENDING',
    path: '/erp/reimburse?status=0',
    permission: 'erp:reimburse:query',
    title: '报销单待审批',
  },
  {
    group: 'finance',
    key: 'PAYROLL_DRAFT',
    path: '/erp/finance/payable-hub?tab=payroll',
    permission: 'erp:payroll:query',
    title: '工资单待确认',
  },
  {
    group: 'finance',
    key: 'MACHINE_SETTLEMENT_DRAFT',
    path: '/erp/finance/payable-hub?tab=payable',
    permission: 'erp:machine-settlement:query',
    title: '机械月结待确认',
  },
  {
    group: 'finance',
    key: 'MEASUREMENT_PENDING',
    path: '/erp/engineering/measurement',
    permission: 'erp:measurement:query',
    title: '月度计量待审定',
  },
  // 业务待办与 AI 待复核（AI 置顶）
  {
    group: 'business',
    highlighted: true,
    key: 'AI_GATEWAY_PENDING',
    path: '/ai/mcp-log',
    permission: 'erp:ai-mcp-log:query',
    title: 'AI 录入待复核',
  },
  {
    group: 'business',
    key: 'WORK_LOG_PENDING',
    path: '/erp/labor/work-log',
    permission: 'erp:work-log:query',
    title: '记工单待确认',
  },
  {
    group: 'business',
    key: 'PURCHASE_ORDER_UNAUDITED',
    path: '/erp/purchase/order',
    permission: 'erp:purchase-order:query',
    title: '采购订单待审核',
  },
  {
    group: 'business',
    key: 'PURCHASE_IN_UNAUDITED',
    path: '/erp/purchase/in',
    permission: 'erp:purchase-in:query',
    title: '采购入库待审核',
  },
  {
    group: 'business',
    key: 'PURCHASE_RETURN_UNAUDITED',
    path: '/erp/purchase/return',
    permission: 'erp:purchase-return:query',
    title: '采购退货待审核',
  },
  {
    group: 'business',
    key: 'OWNER_SUPPLIED_IN_UNAUDITED',
    path: '/erp/engineering/owner-supplied-in',
    permission: 'erp:owner-supplied:query',
    title: '甲供入库待审核',
  },
  {
    group: 'business',
    key: 'OWNER_RETURN_UNAUDITED',
    path: '/erp/engineering/owner-return',
    permission: 'erp:owner-return:query',
    title: '甲供退回待审核',
  },
  {
    group: 'business',
    key: 'DAILY_MEASURE_DRAFT',
    path: '/erp/engineering/daily-measure',
    permission: 'erp:daily-measure:query',
    title: '每日计量待确认',
  },
  {
    group: 'business',
    key: 'CHANGE_ORDER_DRAFT',
    path: '/erp/engineering/change-order',
    permission: 'erp:change-order:query',
    title: '每日签证待确认',
  },
  {
    group: 'business',
    key: 'MACHINE_SHIFT_DRAFT',
    path: '/erp/machine/shift',
    permission: 'erp:machine-shift:query',
    title: '机械台班待确认',
  },
  {
    group: 'business',
    key: 'WORKER_DISABLED',
    path: '/erp/labor/worker',
    permission: 'erp:worker:query',
    title: '工人待启用',
  },
];

const QUICK_ENTRIES = [
  {
    description: '登记与确认每日施工考勤出勤',
    path: '/erp/labor/work-log',
    permission: 'erp:work-log:query',
    title: '每日签到',
  },
  {
    description: '查看与审核项目材料采购订单',
    path: '/erp/purchase/order',
    permission: 'erp:purchase-order:query',
    title: '采购订单',
  },
  {
    description: '核对到货数量与入库审核',
    path: '/erp/purchase/in',
    permission: 'erp:purchase-in:query',
    title: '采购入库',
  },
  {
    description: '查看项目自购材料实时结存',
    path: '/erp/stock/material-stock',
    permission: 'erp:stock:query',
    title: '物料库存',
  },
  {
    description: '核对甲方供料可用库存余量',
    path: '/erp/stock/owner-stock',
    permission: 'erp:stock:query',
    title: '甲供库存',
  },
  {
    description: '记录机械现场台班与确认工时',
    path: '/erp/machine/shift',
    permission: 'erp:machine-shift:query',
    title: '台班记录',
  },
  {
    description: '登记工程每日计量与消耗核减',
    path: '/erp/engineering/daily-measure',
    permission: 'erp:daily-measure:query',
    title: '每日计量',
  },
  {
    description: '管理施工现场变更与签证单据',
    path: '/erp/engineering/change-order',
    permission: 'erp:change-order:query',
    title: '每日签证',
  },
  {
    description: '填报施工日志并导出甲方标准双页 PDF',
    path: '/erp/engineering/construction-log',
    permission: 'erp:construction-log:query',
    title: '施工日志',
  },
  {
    description: '维护项目基础信息与开完工状态',
    path: '/erp/project/list',
    permission: 'erp:project:query',
    title: '项目台账',
  },
] as const;

const PROJECT_COLUMNS: TableColumnsType<ErpOverviewApi.ProjectItem> = [
  { dataIndex: 'name', key: 'name', title: '项目名称' },
  { dataIndex: 'status', key: 'status', title: '状态', width: 110 },
  { dataIndex: 'startDate', key: 'startDate', title: '开工日期', width: 130 },
  {
    align: 'right',
    dataIndex: 'todayAttendance',
    key: 'todayAttendance',
    title: '今日出勤',
    width: 110,
  },
  {
    align: 'right',
    dataIndex: 'monthDailyMeasureAmount',
    key: 'monthDailyMeasureAmount',
    title: '本月计量产值（元）',
    width: 170,
  },
  {
    align: 'right',
    dataIndex: 'pendingCount',
    key: 'pendingCount',
    title: '待办数',
    width: 110,
  },
];

const router = useRouter();
const { hasAccessByCodes } = useAccess();
const erpProjectStore = useErpProjectStore();

const loading = ref(false);
const showZeroTodos = ref(false);
const selectedProjectId = ref<number | undefined>(undefined);
const overview = ref<ErpOverviewApi.OverviewRespVO>();

const canViewProjects = computed(() => hasAccessByCodes(['erp:project:query']));
const canViewWorkLog = computed(() => hasAccessByCodes(['erp:work-log:query']));
const canViewStock = computed(() => hasAccessByCodes(['erp:stock:query']));

const projectOptions = computed(() => {
  const items = (overview.value?.projects ?? []).map((item) => ({
    label: item.name,
    value: item.id,
  }));
  const currentId = erpProjectStore.currentProjectId;
  if (
    currentId !== undefined &&
    !items.some((item) => item.value === currentId)
  ) {
    items.unshift({
      label: erpProjectStore.currentProjectName || `#${currentId}`,
      value: currentId,
    });
  }
  return items;
});

const visibleTodos = computed<TodoDisplayItem[]>(() => {
  const todoMap = new Map<string, ErpOverviewApi.TodoItem>();
  for (const item of overview.value?.todos ?? []) {
    todoMap.set(item.key, item);
  }
  return TODO_META.filter((meta) => hasAccessByCodes([meta.permission])).map(
    (meta) => {
      const matched = todoMap.get(meta.key);
      return {
        ...meta,
        count: Number(matched?.count ?? 0),
        extraGlobalCount:
          matched?.extraGlobalCount == null
            ? undefined
            : Number(matched.extraGlobalCount),
      };
    },
  );
});

function isActionableTodo(item: TodoDisplayItem) {
  if (item.count > 0) {
    return true;
  }
  return item.key === 'PAYROLL_DRAFT' && (item.extraGlobalCount ?? 0) > 0;
}

const hasHiddenZeroTodos = computed(() =>
  visibleTodos.value.some((item) => !isActionableTodo(item)),
);

const financeTodos = computed(() => {
  const list = visibleTodos.value.filter((item) => item.group === 'finance');
  return showZeroTodos.value ? list : list.filter(isActionableTodo);
});

const businessTodos = computed(() => {
  const list = visibleTodos.value.filter((item) => item.group === 'business');
  return showZeroTodos.value ? list : list.filter(isActionableTodo);
});

const totalVisibleTodoCount = computed(() => visibleTodos.value.length);

const visibleQuickEntries = computed(() =>
  QUICK_ENTRIES.filter((entry) => hasAccessByCodes([entry.permission])),
);

function formatAmountNumber(value?: null | number) {
  const num = Number(value ?? 0);
  return num.toLocaleString('zh-CN', {
    maximumFractionDigits: 2,
    minimumFractionDigits: 2,
  });
}

function formatMoney(value?: null | number) {
  return `¥${formatAmountNumber(value)}`;
}

function getTodoCardClass(item: TodoDisplayItem) {
  if (item.group === 'finance') {
    if (item.count > 0) {
      return 'cursor-pointer border-destructive/40 bg-destructive/5 hover:border-destructive/70 hover:bg-destructive/10';
    }
    if (isActionableTodo(item)) {
      return 'cursor-pointer border-destructive/30 bg-card hover:border-destructive/60 hover:bg-destructive/5';
    }
    return 'cursor-pointer border-border bg-muted/20 opacity-70 hover:opacity-100 hover:border-destructive/40';
  }
  if (item.highlighted && item.count > 0) {
    return 'cursor-pointer border-primary/50 bg-primary/5 hover:border-primary hover:bg-primary/10';
  }
  if (item.count > 0) {
    return 'cursor-pointer border-primary/40 bg-primary/5 hover:border-primary hover:bg-primary/10';
  }
  return 'cursor-pointer border-border bg-muted/20 opacity-70 hover:opacity-100 hover:border-primary/40';
}

function getTodoTagColor(item: TodoDisplayItem) {
  if (item.count <= 0) {
    return 'default';
  }
  if (item.group === 'finance') {
    return 'error';
  }
  return 'processing';
}

function formatDays(value?: null | number) {
  const num = Number(value ?? 0);
  return Number.isInteger(num) ? String(num) : num.toFixed(1);
}

async function loadOverview() {
  loading.value = true;
  try {
    overview.value = await getErpOverview(
      selectedProjectId.value === undefined
        ? undefined
        : { projectId: selectedProjectId.value },
    );
  } finally {
    loading.value = false;
  }
}

function handleProjectChange(val: number | undefined) {
  const nextId =
    typeof val === 'number' && Number.isSafeInteger(val) && val > 0
      ? val
      : undefined;
  selectedProjectId.value = nextId;
  erpProjectStore.setCurrentProject(nextId);
  markSynced(erpProjectStore.currentProjectId);
  void loadOverview();
}

function handleSelectProjectRow(projectId: number) {
  handleProjectChange(
    selectedProjectId.value === projectId ? undefined : projectId,
  );
}

let projectReady = false;
const { markSynced } = useProjectSync((nextId) => {
  if (!projectReady) {
    return;
  }
  selectedProjectId.value = nextId;
  void loadOverview();
});

onMounted(async () => {
  await erpProjectStore.init();
  selectedProjectId.value = erpProjectStore.currentProjectId;
  markSynced(erpProjectStore.currentProjectId);
  projectReady = true;
  await loadOverview();
});
</script>

<template>
  <Page auto-content-height>
    <Spin :spinning="loading">
      <div class="h-full overflow-auto p-4">
        <div class="mx-auto flex max-w-6xl flex-col gap-4">
          <header
            class="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-border bg-card p-4 shadow-sm"
          >
            <div>
              <h1 class="text-xl font-semibold">概览</h1>
              <p class="mt-1 text-xs text-muted-foreground">
                当前日期：{{ overview?.today || '-' }} ·
                项目、劳务、采供、库存与工程进度总览
              </p>
            </div>
            <div class="flex items-center gap-2">
              <span class="text-xs text-muted-foreground">筛选项目：</span>
              <Select
                :value="selectedProjectId"
                allow-clear
                class="w-60"
                placeholder="全部项目"
                :options="projectOptions"
                @change="
                  (val) => handleProjectChange(val as number | undefined)
                "
              />
            </div>
          </header>

          <div class="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
            <component
              :is="canViewProjects ? 'button' : 'div'"
              :type="canViewProjects ? 'button' : undefined"
              class="rounded-xl border border-border bg-card p-4 text-left shadow-sm"
              :class="
                canViewProjects
                  ? 'cursor-pointer transition-colors hover:border-primary/50 hover:bg-primary/5'
                  : ''
              "
              @click="canViewProjects && router.push('/erp/project/list')"
            >
              <div class="text-xs text-muted-foreground">在建项目</div>
              <div class="mt-2 text-2xl font-semibold tabular-nums">
                {{ overview?.kpi?.projectActive ?? 0 }}
              </div>
              <div class="mt-1 text-xs text-muted-foreground tabular-nums">
                共 {{ overview?.kpi?.projectTotal ?? 0 }} 个，未开工
                {{ overview?.kpi?.projectNotStarted ?? 0 }} 个
              </div>
            </component>

            <component
              :is="canViewWorkLog ? 'button' : 'div'"
              :type="canViewWorkLog ? 'button' : undefined"
              class="rounded-xl border border-border bg-card p-4 text-left shadow-sm"
              :class="
                canViewWorkLog
                  ? 'cursor-pointer transition-colors hover:border-primary/50 hover:bg-primary/5'
                  : ''
              "
              @click="canViewWorkLog && router.push('/erp/labor/work-log')"
            >
              <div class="text-xs text-muted-foreground">今日出勤</div>
              <div class="mt-2 text-2xl font-semibold tabular-nums">
                {{ overview?.kpi?.todayAttendance ?? 0 }} 人
              </div>
              <div class="mt-1 text-xs text-muted-foreground tabular-nums">
                在职工人 {{ overview?.kpi?.workerActive ?? 0 }} 人
              </div>
            </component>

            <div class="rounded-xl border border-border bg-card p-4 shadow-sm">
              <div class="text-xs text-muted-foreground">本月采购入库</div>
              <div class="mt-2 text-2xl font-semibold tabular-nums">
                {{ formatMoney(overview?.kpi?.monthPurchaseInAmount) }}
              </div>
              <div class="mt-1 text-xs text-muted-foreground tabular-nums">
                已审核入库 {{ overview?.kpi?.monthPurchaseInCount ?? 0 }} 单
              </div>
            </div>

            <div class="rounded-xl border border-border bg-card p-4 shadow-sm">
              <div class="text-xs text-muted-foreground">本月每日计量产值</div>
              <div class="mt-2 text-2xl font-semibold tabular-nums">
                {{ formatMoney(overview?.kpi?.monthDailyMeasureAmount) }}
              </div>
              <div class="mt-1 text-xs text-muted-foreground tabular-nums">
                本月确认机械台班
                {{ formatDays(overview?.kpi?.monthShiftDays) }} 天
              </div>
            </div>
          </div>

          <section
            class="rounded-xl border border-border bg-card p-4 shadow-sm"
          >
            <div class="flex flex-wrap items-center justify-between gap-2">
              <div>
                <h2 class="text-base font-semibold">待办收件箱</h2>
                <p class="mt-1 text-xs text-muted-foreground">
                  按当前账号权限统计待审核与草稿单据，点击卡片可前往处理。
                </p>
              </div>
              <button
                v-if="hasHiddenZeroTodos"
                type="button"
                class="cursor-pointer rounded-md border border-border bg-background px-2.5 py-1 text-xs text-muted-foreground transition-colors hover:border-primary/40 hover:text-foreground"
                @click="showZeroTodos = !showZeroTodos"
              >
                {{
                  showZeroTodos
                    ? '收起零项'
                    : `展开全部（${totalVisibleTodoCount}）`
                }}
              </button>
            </div>

            <div class="mt-3 grid gap-4 lg:grid-cols-2">
              <!-- 左栏：财务红线待人工确认 -->
              <div class="flex flex-col gap-2 rounded-lg border border-border bg-muted/10 p-3">
                <div class="flex items-center justify-between">
                  <h3 class="text-sm font-semibold text-foreground">
                    待人工确认（财务红线）
                  </h3>
                  <span class="text-xs text-muted-foreground tabular-nums">
                    {{ financeTodos.length }} 项
                  </span>
                </div>
                <div v-if="financeTodos.length > 0" class="flex flex-col gap-2">
                  <button
                    v-for="item in financeTodos"
                    :key="item.key"
                    type="button"
                    class="flex items-start justify-between gap-3 rounded-lg border p-3 text-left transition-colors"
                    :class="getTodoCardClass(item)"
                    @click="router.push(item.path)"
                  >
                    <div class="min-w-0 flex-1">
                      <div class="text-sm font-medium text-foreground">
                        {{ item.title }}
                      </div>
                      <div
                        v-if="
                          item.key === 'PAYROLL_DRAFT' &&
                          item.extraGlobalCount &&
                          item.extraGlobalCount > 0
                        "
                        class="mt-1 text-xs text-muted-foreground tabular-nums"
                      >
                        另有 {{ item.extraGlobalCount }} 张全局/班组工资单待确认
                      </div>
                    </div>
                    <Tag
                      :color="getTodoTagColor(item)"
                      class="shrink-0 tabular-nums"
                    >
                      {{ item.count }}
                    </Tag>
                  </button>
                </div>
                <p v-else class="py-3 text-xs text-muted-foreground">
                  当前无待处理项
                </p>
              </div>

              <!-- 右栏：业务待办与 AI 待复核 -->
              <div class="flex flex-col gap-2 rounded-lg border border-border bg-muted/10 p-3">
                <div class="flex items-center justify-between">
                  <h3 class="text-sm font-semibold text-foreground">
                    业务待办与 AI 待复核
                  </h3>
                  <span class="text-xs text-muted-foreground tabular-nums">
                    {{ businessTodos.length }} 项
                  </span>
                </div>
                <div
                  v-if="businessTodos.length > 0"
                  class="flex flex-col gap-2"
                >
                  <button
                    v-for="item in businessTodos"
                    :key="item.key"
                    type="button"
                    class="flex items-center justify-between gap-3 rounded-lg border p-3 text-left transition-colors"
                    :class="getTodoCardClass(item)"
                    @click="router.push(item.path)"
                  >
                    <span class="text-sm font-medium text-foreground">
                      {{ item.title }}
                    </span>
                    <Tag
                      :color="getTodoTagColor(item)"
                      class="shrink-0 tabular-nums"
                    >
                      {{ item.count }}
                    </Tag>
                  </button>
                </div>
                <p v-else class="py-3 text-xs text-muted-foreground">
                  当前无待处理项
                </p>
              </div>
            </div>
          </section>

          <div class="grid gap-4 lg:grid-cols-2">
            <AttendanceTrendChart
              :attendance-trend="overview?.attendanceTrend ?? []"
              title="近 7 天出勤人数趋势"
            />
            <TimeSummaryChart
              :title="
                selectedProjectId !== undefined
                  ? '近 6 个月采购入库（全部项目）'
                  : '近 6 个月采购入库'
              "
            />
          </div>

          <Card title="未开工与在建项目">
            <Table
              :columns="PROJECT_COLUMNS"
              :data-source="overview?.projects ?? []"
              :pagination="false"
              row-key="id"
              size="small"
            >
              <template #headerCell="{ column }">
                <template v-if="column.key === 'pendingCount'">
                  <Tooltip
                    title="仅含该项目现场/业务待办数（不含跨项目财务红线待办）"
                  >
                    <span class="inline-flex cursor-help items-center gap-1">
                      待办数
                      <IconifyIcon
                        class="size-3.5 text-muted-foreground"
                        icon="ant-design:question-circle-outlined"
                      />
                    </span>
                  </Tooltip>
                </template>
              </template>
              <template #bodyCell="{ column, record }">
                <template v-if="column.key === 'name'">
                  <button
                    type="button"
                    class="cursor-pointer font-medium text-primary hover:underline"
                    @click="handleSelectProjectRow(record.id)"
                  >
                    {{ record.name }}
                    <span
                      v-if="selectedProjectId === record.id"
                      class="ml-1 text-xs text-muted-foreground"
                    >
                      (已筛选)
                    </span>
                  </button>
                </template>
                <template v-else-if="column.key === 'status'">
                  <Tag :color="record.status === 10 ? 'processing' : 'default'">
                    {{ record.status === 10 ? '在建' : '未开工' }}
                  </Tag>
                </template>
                <template v-else-if="column.key === 'startDate'">
                  <span class="tabular-nums">{{ record.startDate || '-' }}</span>
                </template>
                <template v-else-if="column.key === 'todayAttendance'">
                  <span class="tabular-nums">{{ record.todayAttendance ?? 0 }} 人</span>
                </template>
                <template v-else-if="column.key === 'monthDailyMeasureAmount'">
                  <span class="tabular-nums">{{ formatAmountNumber(record.monthDailyMeasureAmount) }}</span>
                </template>
                <template v-else-if="column.key === 'pendingCount'">
                  <Tag
                    :color="record.pendingCount > 0 ? 'warning' : 'default'"
                    class="tabular-nums"
                  >
                    {{ record.pendingCount ?? 0 }}
                  </Tag>
                </template>
              </template>
            </Table>
          </Card>

          <div
            v-if="canViewStock"
            class="rounded-xl border border-border bg-card p-4 shadow-sm"
          >
            <h2 class="text-base font-semibold">库存概览</h2>
            <p class="mt-1 text-xs text-muted-foreground">
              当前有货库存品项数（结存数量 &gt; 0）。
            </p>
            <div class="mt-3 grid gap-3 sm:grid-cols-2">
              <button
                type="button"
                class="flex items-center justify-between rounded-lg border border-border bg-muted/30 p-3 text-left transition-colors hover:border-primary/40 hover:bg-primary/5"
                @click="router.push('/erp/stock/owner-stock')"
              >
                <div>
                  <div class="text-sm font-medium">甲供有货品项</div>
                  <div class="mt-1 text-xs text-muted-foreground">
                    查看甲供材料实时库存明细
                  </div>
                </div>
                <div class="text-xl font-semibold">
                  {{ overview?.stock?.ownerAItemCount ?? 0 }}
                </div>
              </button>
              <button
                type="button"
                class="flex items-center justify-between rounded-lg border border-border bg-muted/30 p-3 text-left transition-colors hover:border-primary/40 hover:bg-primary/5"
                @click="router.push('/erp/stock/material-stock')"
              >
                <div>
                  <div class="text-sm font-medium">自购有货品项</div>
                  <div class="mt-1 text-xs text-muted-foreground">
                    查看乙自购材料库存结存明细
                  </div>
                </div>
                <div class="text-xl font-semibold">
                  {{ overview?.stock?.ownerBItemCount ?? 0 }}
                </div>
              </button>
            </div>
          </div>

          <section
            class="rounded-xl border border-border bg-card p-4 shadow-sm"
          >
            <div>
              <h2 class="text-base font-semibold">快捷入口</h2>
              <p class="mt-1 text-xs text-muted-foreground">
                按当前账号权限展示常用业务入口。
              </p>
            </div>
            <div
              v-if="visibleQuickEntries.length > 0"
              class="mt-3 grid gap-2 sm:grid-cols-2 xl:grid-cols-3"
            >
              <button
                v-for="entry in visibleQuickEntries"
                :key="entry.path"
                type="button"
                class="rounded-lg border border-border bg-muted/30 p-3 text-left transition-colors hover:border-primary/40 hover:bg-primary/5"
                @click="router.push(entry.path)"
              >
                <span class="text-sm font-medium">{{ entry.title }}</span>
                <span class="mt-1 block text-xs text-muted-foreground">
                  {{ entry.description }}
                </span>
              </button>
            </div>
            <p v-else class="mt-3 text-sm text-muted-foreground">
              暂无业务页面访问权限。
            </p>
          </section>
        </div>
      </div>
    </Spin>
  </Page>
</template>
