<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';
import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { computed, nextTick, onMounted, ref, watch } from 'vue';

import { useAccess } from '@vben/access';
import { Page, useVbenModal } from '@vben/common-ui';

import {
  Button,
  Card,
  DatePicker,
  Input,
  message,
  Select,
} from 'ant-design-vue';
import dayjs from 'dayjs';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  checkIn,
  confirmWorkLog,
  deleteWorkLog,
  getCheckInCandidates,
  getWorkLogPage,
  voidWorkLog,
} from '#/api/erp/construction/labor';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { $t } from '#/locales';

import { useResizablePane } from '../../shared/use-resizable-pane';
import { formatMoney } from '../constants';
import { useGridColumns, useGridFormSchema } from './data';
import Detail from './modules/detail.vue';
import Form from './modules/form.vue';

/** 每日签到 */
defineOptions({ name: 'ErpConstructionLaborWorkLog' });

const { hasAccessByCodes } = useAccess();
const canCheckIn = computed(() => hasAccessByCodes(['erp:work-log:update']));

/** 签到区状态 */
const projectOptions = ref<ErpConstructionProjectApi.Project[]>([]);
const checkInProjectId = ref<number>();
const checkInDate = ref<string>(dayjs().format('YYYY-MM-DD'));
const checkInWeather = ref<string>('');
const keyword = ref<string>('');
const candidates = ref<ErpConstructionLaborApi.CheckInCandidate[]>([]);
const submitting = ref(false);

/** 签到区高度（可拖拽调整），默认约占可视区 42% */
const {
  paneHeight: checkInPaneHeight,
  setSplitContainer,
  handleDividerPointerDown,
} = useResizablePane({
  storageKey: 'erp:work-log:checkin-height',
  defaultRatio: 0.42,
  minHeight: 300,
  bottomMinHeight: 220,
});

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: Form,
  destroyOnClose: true,
});

const [DetailModal, detailModalApi] = useVbenModal({
  connectedComponent: Detail,
  destroyOnClose: true,
});

/** 签到候选工人表格 */
const [CheckInGrid, checkInGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: [
      { type: 'checkbox', width: 44 },
      { field: 'workerName', title: '姓名', minWidth: 110 },
      { field: 'workTypeName', title: '工种', minWidth: 120 },
      {
        field: 'dailyWage',
        title: '默认日工价（元/天）',
        minWidth: 150,
        align: 'right',
        formatter: ({ cellValue }) =>
          Number(cellValue) > 0 ? formatMoney(cellValue) : '未设置',
      },
      {
        field: 'checked',
        title: '已签到',
        width: 100,
        formatter: ({ cellValue }) => (cellValue ? '已签到' : ''),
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
      // 已签到、未配置日工价的工人不可勾选
      checkMethod: ({
        row,
      }: {
        row: ErpConstructionLaborApi.CheckInCandidate;
      }) => !row.checked && Number(row.dailyWage ?? 0) > 0,
    },
    pagerConfig: {
      enabled: false,
    },
    toolbarConfig: {
      enabled: false,
    },
  } as VxeTableGridOptions<ErpConstructionLaborApi.CheckInCandidate>,
});

/** 按姓名搜索后的候选工人 */
function getVisibleCandidates() {
  const text = keyword.value.trim();
  if (!text) {
    return candidates.value;
  }
  return candidates.value.filter((item) =>
    (item.workerName ?? '').includes(text),
  );
}

/** 同步候选工人到表格，并回显已签到勾选 */
async function syncCandidateGrid(resetSelection = false) {
  await nextTick();
  if (!checkInGridApi.grid) {
    return;
  }
  if (resetSelection) {
    await checkInGridApi.grid.clearCheckboxRow();
  }
  const visibleRows = getVisibleCandidates();
  await checkInGridApi.grid.reloadData(visibleRows);
  const checkedRows = visibleRows.filter((row) => row.checked);
  if (checkedRows.length > 0) {
    await checkInGridApi.grid.setCheckboxRow(checkedRows, true);
  }
}

/** 加载签到候选工人；resetSelection 用于单据状态变化后清掉旧的勾选 */
async function loadCandidates(resetSelection = false) {
  if (!checkInProjectId.value || !checkInDate.value) {
    candidates.value = [];
    await syncCandidateGrid(resetSelection);
    return;
  }
  try {
    candidates.value = await getCheckInCandidates({
      projectId: checkInProjectId.value,
      workDate: checkInDate.value,
    });
  } catch {
    candidates.value = [];
  }
  await syncCandidateGrid(resetSelection);
}

/** 全选（已签到、未配置日工价的工人不可勾选） */
async function handleSelectAll() {
  const rows = getVisibleCandidates().filter(
    (row) => !row.checked && Number(row.dailyWage ?? 0) > 0,
  );
  if (rows.length > 0 && checkInGridApi.grid) {
    await checkInGridApi.grid.setCheckboxRow(rows, true);
  }
}

/** 清空勾选（保留已签到回显） */
async function handleClearSelection() {
  if (!checkInGridApi.grid) {
    return;
  }
  await checkInGridApi.grid.clearCheckboxRow();
  const checkedRows = getVisibleCandidates().filter((row) => row.checked);
  if (checkedRows.length > 0) {
    await checkInGridApi.grid.setCheckboxRow(checkedRows, true);
  }
}

/** 一键签到：为勾选工人生成记工记录 */
async function handleCheckIn() {
  if (!checkInProjectId.value) {
    message.warning('请选择项目');
    return;
  }
  if (!checkInDate.value) {
    message.warning('请选择日期');
    return;
  }
  const selected = (checkInGridApi.grid?.getCheckboxRecords?.() ??
    []) as ErpConstructionLaborApi.CheckInCandidate[];
  const chosen = selected.filter((row) => !row.checked);
  const noWageCount = chosen.filter(
    (row) => !(Number(row.dailyWage ?? 0) > 0),
  ).length;
  const workerIds = chosen
    .filter((row) => Number(row.dailyWage ?? 0) > 0)
    .map((row) => row.workerId);
  if (workerIds.length === 0) {
    message.warning(
      noWageCount > 0
        ? '勾选的工人未设置日工价，请先维护工价'
        : '请勾选要签到的工人',
    );
    return;
  }
  if (noWageCount > 0) {
    message.warning(`已忽略 ${noWageCount} 名未设置日工价的工人`);
  }
  const hideLoading = message.loading({
    content: '签到中...',
    duration: 0,
  });
  submitting.value = true;
  try {
    const result = await checkIn({
      projectId: checkInProjectId.value,
      workDate: checkInDate.value,
      weather: checkInWeather.value || undefined,
      workerIds,
    });
    message.success(
      `签到成功：新增 ${result.createdCount} 人，跳过 ${result.skippedCount} 人`,
    );
    // 刷新签到区（回显已签到）与下方记工单列表
    await handleRefresh();
  } finally {
    submitting.value = false;
    hideLoading();
  }
}

watch([checkInProjectId, checkInDate], () => loadCandidates(true));
watch(keyword, () => syncCandidateGrid(false));

onMounted(async () => {
  projectOptions.value = await getProjectSimpleList();
});

/** 刷新记工单列表与签到候选（状态变化后候选的已签到/可勾选状态会变） */
async function handleRefresh() {
  await Promise.all([gridApi.query(), loadCandidates(true)]);
}

/** 创建记工单 */
function handleCreate() {
  formModalApi.setData(null).open();
}

/** 编辑记工单 */
function handleEdit(row: ErpConstructionLaborApi.WorkLog) {
  formModalApi.setData(row).open();
}

/** 查看详情 */
function handleDetail(row: ErpConstructionLaborApi.WorkLog) {
  detailModalApi.setData(row).open();
}

/** 删除记工单 */
async function handleDelete(row: ErpConstructionLaborApi.WorkLog) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.no]),
    duration: 0,
  });
  try {
    await deleteWorkLog(row.id as number);
    message.success($t('ui.actionMessage.deleteSuccess', [row.no]));
    await handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 确认记工单 */
async function handleConfirm(row: ErpConstructionLaborApi.WorkLog) {
  const hideLoading = message.loading({
    content: '确认中...',
    duration: 0,
  });
  try {
    await confirmWorkLog(row.id as number);
    message.success('确认成功');
    await handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 作废记工单 */
async function handleVoid(row: ErpConstructionLaborApi.WorkLog) {
  const hideLoading = message.loading({
    content: '作废中...',
    duration: 0,
  });
  try {
    await voidWorkLog(row.id as number);
    message.success('作废成功');
    await handleRefresh();
  } finally {
    hideLoading();
  }
}

const [Grid, gridApi] = useVbenVxeGrid({
  formOptions: {
    schema: useGridFormSchema(),
  },
  gridOptions: {
    columns: useGridColumns(),
    height: 'auto',
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          return await getWorkLogPage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...formValues,
          });
        },
      },
    },
    rowConfig: {
      keyField: 'id',
      isHover: true,
    },
    toolbarConfig: {
      refresh: true,
      search: true,
    },
  } as VxeTableGridOptions<ErpConstructionLaborApi.WorkLog>,
});
</script>

<template>
  <Page auto-content-height>
    <FormModal @success="handleRefresh" />
    <DetailModal @success="handleRefresh" />
    <div :ref="setSplitContainer" class="flex h-full min-h-0 flex-col">
      <Card
        size="small"
        title="每日签到"
        class="work-log-checkin-pane flex shrink-0 flex-col"
        :style="{
          height: `${checkInPaneHeight}px`,
          maxHeight: 'calc(100% - 232px)',
          minHeight: '300px',
        }"
        :body-style="{
          display: 'flex',
          flexDirection: 'column',
          flex: '1 1 0',
          minHeight: 0,
        }"
      >
        <div class="mb-3 flex shrink-0 flex-wrap items-center gap-3">
          <Select
            v-model:value="checkInProjectId"
            :options="projectOptions"
            :field-names="{ label: 'name', value: 'id' }"
            class="w-64"
            show-search
            allow-clear
            placeholder="请选择项目"
          />
          <DatePicker
            v-model:value="checkInDate"
            value-format="YYYY-MM-DD"
            format="YYYY-MM-DD"
            class="w-40"
            placeholder="请选择日期"
          />
          <Input
            v-model:value="checkInWeather"
            class="w-36 flex-none"
            style="width: 9rem"
            placeholder="天气（选填）"
            allow-clear
          />
          <Input
            v-model:value="keyword"
            class="w-48 flex-none"
            style="width: 12rem"
            placeholder="按姓名搜索"
            allow-clear
          />
          <Button @click="handleSelectAll">全选</Button>
          <Button @click="handleClearSelection">清空</Button>
          <Button
            type="primary"
            :loading="submitting"
            :disabled="!canCheckIn"
            @click="handleCheckIn"
          >
            生成记工记录
          </Button>
        </div>
        <div class="min-h-0 flex-1">
          <CheckInGrid class="h-full" />
        </div>
      </Card>

      <!-- 拖拽分隔条：调整签到区与记工单列表高度 -->
      <div
        class="work-log-checkin-divider group flex h-3 shrink-0 cursor-row-resize items-center justify-center"
        role="separator"
        aria-orientation="horizontal"
        title="拖动调整签到区高度"
        @pointerdown="handleDividerPointerDown"
      >
        <span
          class="h-1 w-16 rounded-full bg-muted transition-colors group-hover:bg-primary"
        ></span>
      </div>

      <div class="shrink-0 rounded-md bg-muted/40 px-3 py-2 text-xs text-muted-foreground">
        确认记工后自动并入「当月 × 项目」草稿工资单；作废已确认记工会从工资单回退，工资单已付款时拒绝作废。
      </div>

      <div class="min-h-0 flex-1">
        <Grid table-title="记工单列表">
          <template #toolbar-tools>
            <TableAction
              :actions="[
                {
                  label: $t('ui.actionTitle.create', ['记工单']),
                  type: 'primary',
                  icon: ACTION_ICON.ADD,
                  auth: ['erp:work-log:create'],
                  onClick: handleCreate,
                },
              ]"
            />
          </template>
          <template #actions="{ row }">
            <TableAction
              :actions="[
                {
                  label: $t('common.detail'),
                  type: 'link',
                  icon: ACTION_ICON.VIEW,
                  auth: ['erp:work-log:query'],
                  onClick: handleDetail.bind(null, row),
                },
                {
                  label: $t('common.edit'),
                  type: 'link',
                  icon: ACTION_ICON.EDIT,
                  auth: ['erp:work-log:update'],
                  ifShow: () => row.status === 0,
                  onClick: handleEdit.bind(null, row),
                },
                {
                  label: $t('common.delete'),
                  type: 'link',
                  danger: true,
                  icon: ACTION_ICON.DELETE,
                  auth: ['erp:work-log:delete'],
                  ifShow: () => row.status === 0,
                  popConfirm: {
                    title: $t('ui.actionMessage.deleteConfirm', [row.no]),
                    confirm: handleDelete.bind(null, row),
                  },
                },
                {
                  label: '确认',
                  type: 'link',
                  icon: ACTION_ICON.AUDIT,
                  auth: ['erp:work-log:confirm'],
                  ifShow: () => row.status === 0,
                  popConfirm: {
                    title: `确认要确认记工单 ${row.no} 吗？`,
                    confirm: handleConfirm.bind(null, row),
                  },
                },
                {
                  label: '作废',
                  type: 'link',
                  danger: true,
                  icon: ACTION_ICON.CLOSE,
                  auth: ['erp:work-log:void'],
                  ifShow: () => row.status === 10,
                  popConfirm: {
                    title: `确认要作废记工单 ${row.no} 吗？`,
                    confirm: handleVoid.bind(null, row),
                  },
                },
              ]"
            />
          </template>
        </Grid>
      </div>
    </div>
  </Page>
</template>
