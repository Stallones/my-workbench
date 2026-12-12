<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';

import type { ErpOverviewApi } from '#/api/erp/statistics/overview';

import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';

import { useAccess } from '@vben/access';
import { Page } from '@vben/common-ui';

import { Card, Select, Spin, Table, Tag } from 'ant-design-vue';

import { getErpOverview } from '#/api/erp/statistics/overview';

import AttendanceTrendChart from './modules/attendance-trend-chart.vue';
import TimeSummaryChart from './modules/time-summary-chart.vue';

/** ERP 概览 */
defineOptions({ name: 'ErpHome' });

interface TodoMeta {
  key: string;
  path: string;
  permission: string;
  title: string;
}

const TODO_META: TodoMeta[] = [
  {
    key: 'WORK_LOG_PENDING',
    path: '/erp/labor/work-log',
    permission: 'erp:work-log:query',
    title: '记工单待确认',
  },
  {
    key: 'PURCHASE_ORDER_UNAUDITED',
    path: '/erp/purchase/order',
    permission: 'erp:purchase-order:query',
    title: '采购订单待审核',
  },
  {
    key: 'PURCHASE_IN_UNAUDITED',
    path: '/erp/purchase/in',
    permission: 'erp:purchase-in:query',
    title: '采购入库待审核',
  },
  {
    key: 'PURCHASE_RETURN_UNAUDITED',
    path: '/erp/purchase/return',
    permission: 'erp:purchase-return:query',
    title: '采购退货待审核',
  },
  {
    key: 'OWNER_SUPPLIED_IN_UNAUDITED',
    path: '/erp/engineering/owner-supplied-in',
    permission: 'erp:owner-supplied:query',
    title: '甲供入库待审核',
  },
  {
    key: 'OWNER_RETURN_UNAUDITED',
    path: '/erp/engineering/owner-return',
    permission: 'erp:owner-return:query',
    title: '甲供退回待审核',
  },
  {
    key: 'DAILY_MEASURE_DRAFT',
    path: '/erp/engineering/daily-measure',
    permission: 'erp:daily-measure:query',
    title: '每日计量待确认',
  },
  {
    key: 'CHANGE_ORDER_DRAFT',
    path: '/erp/engineering/change-order',
    permission: 'erp:change-order:query',
    title: '每日签证待确认',
  },
  {
    key: 'MEASUREMENT_PENDING',
    path: '/erp/engineering/measurement',
    permission: 'erp:measurement:query',
    title: '月度计量待审定',
  },
  {
    key: 'MACHINE_SHIFT_DRAFT',
    path: '/erp/machine/shift',
    permission: 'erp:machine-shift:query',
    title: '机械台班待确认',
  },
  {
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
    title: '本月计量产值',
    width: 150,
  },
  {
    align: 'right',
    dataIndex: 'pendingCount',
    key: 'pendingCount',
    title: '待办数',
    width: 100,
  },
];

const router = useRouter();
const { hasAccessByCodes } = useAccess();

const loading = ref(false);
const selectedProjectId = ref<number | undefined>();
const overview = ref<ErpOverviewApi.OverviewRespVO>();

const canViewStock = computed(() => hasAccessByCodes(['erp:stock:query']));

const projectOptions = computed(() =>
  (overview.value?.projects ?? []).map((item) => ({
    label: item.name,
    value: item.id,
  })),
);

const visibleTodos = computed(() => {
  const countMap = new Map<string, number>();
  for (const item of overview.value?.todos ?? []) {
    countMap.set(item.key, Number(item.count ?? 0));
  }
  return TODO_META.filter((meta) => hasAccessByCodes([meta.permission])).map(
    (meta) => ({
      ...meta,
      count: countMap.get(meta.key) ?? 0,
    }),
  );
});

const hasPendingTodo = computed(() =>
  visibleTodos.value.some((item) => item.count > 0),
);

const visibleQuickEntries = computed(() =>
  QUICK_ENTRIES.filter((entry) => hasAccessByCodes([entry.permission])),
);

function formatMoney(value?: null | number) {
  const num = Number(value ?? 0);
  return `¥${num.toLocaleString('zh-CN', {
    maximumFractionDigits: 2,
    minimumFractionDigits: 2,
  })}`;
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
  selectedProjectId.value = val;
  void loadOverview();
}

function handleSelectProjectRow(projectId: number) {
  selectedProjectId.value =
    selectedProjectId.value === projectId ? undefined : projectId;
  void loadOverview();
}

onMounted(() => {
  void loadOverview();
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
            <div class="rounded-xl border border-border bg-card p-4 shadow-sm">
              <div class="text-xs text-muted-foreground">在建项目</div>
              <div class="mt-2 text-2xl font-semibold">
                {{ overview?.kpi?.projectActive ?? 0 }}
              </div>
              <div class="mt-1 text-xs text-muted-foreground">
                共 {{ overview?.kpi?.projectTotal ?? 0 }} 个，未开工
                {{ overview?.kpi?.projectNotStarted ?? 0 }} 个
              </div>
            </div>

            <div class="rounded-xl border border-border bg-card p-4 shadow-sm">
              <div class="text-xs text-muted-foreground">今日出勤</div>
              <div class="mt-2 text-2xl font-semibold">
                {{ overview?.kpi?.todayAttendance ?? 0 }} 人
              </div>
              <div class="mt-1 text-xs text-muted-foreground">
                在职工人 {{ overview?.kpi?.workerActive ?? 0 }} 人
              </div>
            </div>

            <div class="rounded-xl border border-border bg-card p-4 shadow-sm">
              <div class="text-xs text-muted-foreground">本月采购入库</div>
              <div class="mt-2 text-2xl font-semibold">
                {{ formatMoney(overview?.kpi?.monthPurchaseInAmount) }}
              </div>
              <div class="mt-1 text-xs text-muted-foreground">
                已审核入库 {{ overview?.kpi?.monthPurchaseInCount ?? 0 }} 单
              </div>
            </div>

            <div class="rounded-xl border border-border bg-card p-4 shadow-sm">
              <div class="text-xs text-muted-foreground">本月每日计量产值</div>
              <div class="mt-2 text-2xl font-semibold">
                {{ formatMoney(overview?.kpi?.monthDailyMeasureAmount) }}
              </div>
              <div class="mt-1 text-xs text-muted-foreground">
                本月确认机械台班
                {{ formatDays(overview?.kpi?.monthShiftDays) }} 天
              </div>
            </div>
          </div>

          <section
            class="rounded-xl border border-border bg-card p-4 shadow-sm"
          >
            <div class="flex items-center justify-between gap-2">
              <div>
                <h2 class="text-base font-semibold">待办事项</h2>
                <p class="mt-1 text-xs text-muted-foreground">
                  按当前账号权限统计待审核与草稿单据，点击高亮项可前往处理。
                </p>
              </div>
            </div>
            <div
              v-if="hasPendingTodo"
              class="mt-3 grid gap-2 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4"
            >
              <button
                v-for="item in visibleTodos"
                :key="item.key"
                type="button"
                :disabled="item.count === 0"
                class="flex items-center justify-between rounded-lg border p-3 text-left transition-colors"
                :class="
                  item.count > 0
                    ? 'cursor-pointer border-primary/40 bg-primary/5 hover:border-primary hover:bg-primary/10'
                    : 'cursor-default border-border bg-muted/20 opacity-60'
                "
                @click="item.count > 0 && router.push(item.path)"
              >
                <span class="text-sm font-medium">{{ item.title }}</span>
                <Tag :color="item.count > 0 ? 'processing' : 'default'">
                  {{ item.count }}
                </Tag>
              </button>
            </div>
            <p v-else class="mt-3 text-sm text-muted-foreground">暂无待办</p>
          </section>

          <div class="grid gap-4 lg:grid-cols-2">
            <AttendanceTrendChart
              :attendance-trend="overview?.attendanceTrend ?? []"
              title="近 7 天出勤人数趋势"
            />
            <TimeSummaryChart title="近 6 个月采购入库" />
          </div>

          <Card title="未开工与在建项目">
            <Table
              :columns="PROJECT_COLUMNS"
              :data-source="overview?.projects ?? []"
              :pagination="false"
              row-key="id"
              size="small"
            >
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
                  {{ record.startDate || '-' }}
                </template>
                <template v-else-if="column.key === 'todayAttendance'">
                  {{ record.todayAttendance ?? 0 }} 人
                </template>
                <template v-else-if="column.key === 'monthDailyMeasureAmount'">
                  {{ formatMoney(record.monthDailyMeasureAmount) }}
                </template>
                <template v-else-if="column.key === 'pendingCount'">
                  <Tag :color="record.pendingCount > 0 ? 'warning' : 'default'">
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
