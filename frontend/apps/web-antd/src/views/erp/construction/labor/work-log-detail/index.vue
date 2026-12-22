<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { computed, nextTick, ref } from 'vue';
import { useRouter } from 'vue-router';

import { useAccess } from '@vben/access';
import { Page } from '@vben/common-ui';
import { formatDateTime } from '@vben/utils';

import {
  Button,
  Descriptions,
  Image,
  message,
  Popconfirm,
  Segmented,
  Tooltip,
} from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  confirmWorkLog,
  deleteWorkLog,
  getWorkLog,
  getWorkLogPage,
  returnWorkLog,
} from '#/api/erp/construction/labor';
import { DictTag } from '#/components/dict-tag';
import { $t } from '#/locales';

import { useResizablePane } from '../../shared/use-resizable-pane';
import {
  ERP_LABOR_DICT,
  formatMoney,
  toDateString,
  WORK_LOG_STATUS_CONFIRMED,
  WORK_LOG_STATUS_DRAFT,
  WORK_LOG_STATUS_SUBMITTED,
} from '../constants';
import { useGridColumns, useGridFormSchema, useItemColumns } from './data';

defineOptions({ name: 'ErpConstructionLaborWorkLogDetail' });

const router = useRouter();
const { hasAccessByCodes } = useAccess();
const canConfirm = computed(() => hasAccessByCodes(['erp:work-log:confirm']));
const canReturnConfirmed = computed(() =>
  hasAccessByCodes(['erp:work-log:confirm', 'erp:work-log:void']),
);

const STAGE_OPTIONS = [
  { label: '待确认', value: 'PENDING_CONFIRM' },
  { label: '待发工资', value: 'WAIT_PAYROLL' },
  { label: '已进工资', value: 'IN_PAYROLL' },
  { label: '全部', value: 'ALL' },
];
const activeStage = ref<string>('PENDING_CONFIRM');

function handleStageChange(value: number | string) {
  activeStage.value = typeof value === 'string' ? value : 'PENDING_CONFIRM';
  void gridApi.reload();
}

function goPayroll() {
  void router.push('/erp/finance/payable-hub?tab=payroll');
}

/** 判断附件是否为图片，便于原图预览 */
function isImageAttachment(fileName?: string, fileUrl?: string) {
  const target = fileName || fileUrl || '';
  return /\.(png|jpe?g|gif|webp|bmp|svg)(\?.*)?$/i.test(target);
}

const imageAttachments = computed(() =>
  (selectedLog.value?.attachments ?? []).filter(
    (item) => item.fileUrl && isImageAttachment(item.fileName, item.fileUrl),
  ),
);

const fileAttachments = computed(() =>
  (selectedLog.value?.attachments ?? []).filter(
    (item) => item.fileUrl && !isImageAttachment(item.fileName, item.fileUrl),
  ),
);

/** 当前选中的记工单（详情） */
const selectedLog = ref<ErpConstructionLaborApi.WorkLog>();
/** 明细加载状态 */
const detailLoading = ref(false);
/** 明细请求序号，用于丢弃过期响应 */
let detailRequestSeq = 0;

/** 主表高度（可拖拽调整），默认约占可视区 42% */
const {
  paneHeight: masterHeight,
  setSplitContainer,
  handleDividerPointerDown,
} = useResizablePane({
  storageKey: 'erp:work-log-detail:master-height',
  defaultRatio: 0.42,
  minHeight: 220,
  bottomMinHeight: 220,
});

/** 记工明细表格 */
const [ItemGrid, itemGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: useItemColumns(),
    data: [],
    height: 'auto',
    border: true,
    rowConfig: {
      keyField: 'id',
      isHover: true,
    },
    pagerConfig: {
      enabled: false,
    },
    toolbarConfig: {
      enabled: false,
    },
  } as VxeTableGridOptions<ErpConstructionLaborApi.WorkLogItem>,
});

/** 选中记工单：按 id 查询详情并刷新明细子表 */
async function selectLog(row: ErpConstructionLaborApi.WorkLog) {
  if (!row.id) {
    return;
  }
  const requestSeq = ++detailRequestSeq;
  detailLoading.value = true;
  // 切换单据时先清空旧详情，避免加载期间头部与高亮行不一致
  if (selectedLog.value?.id !== row.id) {
    selectedLog.value = undefined;
    await itemGridApi.grid?.reloadData([]);
  }
  try {
    const detail = await getWorkLog(row.id);
    // 快速切换行时丢弃过期响应，避免明细串单
    if (requestSeq !== detailRequestSeq) {
      return;
    }
    selectedLog.value = detail;
    await nextTick();
    await itemGridApi.grid?.reloadData(detail.items ?? []);
  } catch {
    if (requestSeq === detailRequestSeq) {
      selectedLog.value = undefined;
      await itemGridApi.grid?.reloadData([]);
    }
  } finally {
    if (requestSeq === detailRequestSeq) {
      detailLoading.value = false;
    }
  }
}

async function refreshAfterMutation(
  row: ErpConstructionLaborApi.WorkLog,
  deleted = false,
) {
  if (deleted && selectedLog.value?.id === row.id) {
    selectedLog.value = undefined;
    await itemGridApi.grid?.reloadData([]);
  }
  await gridApi.query();
  if (!deleted && selectedLog.value?.id === row.id) {
    await selectLog(row);
  }
}

/** 确认记工单（并入当月项目工资单） */
async function handleConfirm(row: ErpConstructionLaborApi.WorkLog) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({ content: '确认中...', duration: 0 });
  try {
    await confirmWorkLog(row.id);
    message.success('记工单确认成功，可在工资单生成月工资');
    await refreshAfterMutation(row);
  } finally {
    hideLoading();
  }
}

/** 退回记工单（待确认/已确认 -> 草稿，解锁每日签到继续修改） */
async function handleReturn(row: ErpConstructionLaborApi.WorkLog) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({ content: '退回中...', duration: 0 });
  try {
    await returnWorkLog(row.id);
    message.success(
      row.status === WORK_LOG_STATUS_CONFIRMED
        ? '已从工资单撤回并退回「每日签到」，可继续修改'
        : '已退回至「每日签到」，可重新修改后保存锁定',
    );
    await refreshAfterMutation(row);
  } finally {
    hideLoading();
  }
}

/** 删除草稿记工单 */
async function handleDelete(row: ErpConstructionLaborApi.WorkLog) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.no]),
    duration: 0,
  });
  try {
    await deleteWorkLog(row.id);
    message.success($t('ui.actionMessage.deleteSuccess', [row.no]));
    await refreshAfterMutation(row, true);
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
          const { workDateRange, ...rest } = (formValues ??
            {}) as ErpConstructionLaborApi.WorkLogPageParam;
          const params: ErpConstructionLaborApi.WorkLogPageParam = {
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...rest,
            stage: activeStage.value,
          };
          // 区间仅在开头、结尾都选择时传给后端
          const [rangeBegin, rangeEnd] = workDateRange ?? [];
          if (rangeBegin && rangeEnd) {
            params.workDateRange = [rangeBegin, rangeEnd];
          }
          const result = await getWorkLogPage(params);
          return result;
        },
      },
    },
    rowConfig: {
      keyField: 'id',
      isHover: true,
      isCurrent: true,
    },
    toolbarConfig: {
      refresh: true,
      search: true,
    },
  } as VxeTableGridOptions<ErpConstructionLaborApi.WorkLog>,
  gridEvents: {
    cellClick: ({
      row,
      column,
    }: {
      column?: { slots?: { default?: string } };
      row: ErpConstructionLaborApi.WorkLog;
    }) => {
      if (column?.slots?.default === 'actions') {
        return;
      }
      void selectLog(row);
    },
    // 数据落表后同步详情：保留仍在列表中的选中行，否则选中第一行
    dataChange: ({
      visibleData,
    }: {
      visibleData?: ErpConstructionLaborApi.WorkLog[];
    }) => {
      const rows = visibleData ?? [];
      const currentId = selectedLog.value?.id;
      if (currentId && rows.some((row) => row.id === currentId)) {
        return;
      }
      const firstRow = rows[0];
      if (!firstRow?.id) {
        // 筛选/翻页后没有数据：清空详情，避免展示旧单
        detailRequestSeq++;
        selectedLog.value = undefined;
        detailLoading.value = false;
        void itemGridApi.grid?.reloadData([]);
        return;
      }
      gridApi.grid?.setCurrentRow?.(firstRow);
      void selectLog(firstRow);
    },
  },
});
</script>

<template>
  <Page auto-content-height>
    <div :ref="setSplitContainer" class="flex h-full min-h-0 flex-col">
      <!-- 主表：全部状态的记工单，支持确认/退回；高度可拖拽调整 -->
      <div
        class="work-log-master-pane shrink-0"
        :style="{
          height: `${masterHeight}px`,
          maxHeight: 'calc(100% - 232px)',
          minHeight: '220px',
        }"
      >
        <Grid table-title="记工单列表">
          <template #toolbar-actions>
            <div class="ml-3 flex flex-wrap items-center gap-3">
              <Segmented
                :options="STAGE_OPTIONS"
                :value="activeStage"
                size="small"
                @change="handleStageChange"
              />
              <span class="text-xs font-normal text-muted-foreground">
                确认后可前往
                <Button
                  class="!h-auto !px-1 text-xs"
                  size="small"
                  type="link"
                  @click="goPayroll"
                >
                  工资单
                </Button>
                生成月工资
              </span>
            </div>
          </template>
          <template #actions="{ row }">
            <TableAction
              :actions="[
                {
                  label: '确认',
                  type: 'link',
                  icon: ACTION_ICON.AUDIT,
                  auth: ['erp:work-log:confirm'],
                  ifShow: () =>
                    row.status === WORK_LOG_STATUS_SUBMITTED ||
                    row.status === WORK_LOG_STATUS_DRAFT,
                  popConfirm: {
                    title: `确认要确认记工单 ${row.no} 吗？确认后将自动并入当月项目工资单。`,
                    confirm: handleConfirm.bind(null, row),
                  },
                },
                {
                  label: '退回',
                  type: 'link',
                  danger: true,
                  icon: ACTION_ICON.REFRESH,
                  auth: ['erp:work-log:confirm', 'erp:work-log:void'],
                  ifShow: () =>
                    row.status === WORK_LOG_STATUS_SUBMITTED ||
                    row.status === WORK_LOG_STATUS_CONFIRMED,
                  popConfirm: {
                    title:
                      row.status === WORK_LOG_STATUS_CONFIRMED
                        ? `确认要退回记工单 ${row.no} 吗？将从工资单撤回并解锁「每日签到」修改。`
                        : `确认要退回记工单 ${row.no} 吗？退回后可在「每日签到」重新修改。`,
                    confirm: handleReturn.bind(null, row),
                  },
                },
              ]"
              :drop-down-actions="[
                {
                  label: $t('common.delete'),
                  type: 'link',
                  danger: true,
                  icon: ACTION_ICON.DELETE,
                  auth: ['erp:work-log:delete'],
                  ifShow: () => row.status === WORK_LOG_STATUS_DRAFT,
                  popConfirm: {
                    title: $t('ui.actionMessage.deleteConfirm', [row.no]),
                    confirm: handleDelete.bind(null, row),
                  },
                },
              ]"
            />
          </template>
        </Grid>
      </div>

      <!-- 拖拽分隔条 -->
      <div
        class="work-log-detail-divider group flex h-3 shrink-0 cursor-row-resize items-center justify-center"
        role="separator"
        aria-orientation="horizontal"
        title="拖动调整主表高度"
        @pointerdown="handleDividerPointerDown"
      >
        <span
          class="h-1 w-16 rounded-full bg-muted transition-colors group-hover:bg-primary"
        ></span>
      </div>

      <!-- 明细区：单头信息 + 确认/退回快捷操作 + 记工明细 -->
      <div class="flex min-h-0 flex-1 flex-col rounded-md bg-card p-4">
        <div
          v-if="selectedLog"
          class="mb-2 flex shrink-0 flex-wrap items-center justify-between gap-2"
        >
          <span class="text-sm font-medium text-foreground">
            记工明细（{{ selectedLog.no || '-' }}）
          </span>
          <div class="flex flex-wrap items-center gap-2">
            <Popconfirm
              v-if="
                canConfirm &&
                (selectedLog.status === WORK_LOG_STATUS_SUBMITTED ||
                  selectedLog.status === WORK_LOG_STATUS_DRAFT)
              "
              :title="`确认要确认记工单 ${selectedLog.no} 吗？确认后将自动并入当月项目工资单。`"
              @confirm="handleConfirm(selectedLog)"
            >
              <Button size="small" type="primary">确认</Button>
            </Popconfirm>
            <Popconfirm
              v-if="
                (selectedLog.status === WORK_LOG_STATUS_SUBMITTED &&
                  canConfirm) ||
                (selectedLog.status === WORK_LOG_STATUS_CONFIRMED &&
                  canReturnConfirmed)
              "
              :title="
                selectedLog.status === WORK_LOG_STATUS_CONFIRMED
                  ? `确认要退回记工单 ${selectedLog.no} 吗？将从工资单撤回并解锁「每日签到」修改。`
                  : `确认要退回记工单 ${selectedLog.no} 吗？退回后可在「每日签到」重新修改。`
              "
              @confirm="handleReturn(selectedLog)"
            >
              <Button danger size="small">退回修改</Button>
            </Popconfirm>
          </div>
        </div>

        <Descriptions
          v-if="selectedLog"
          bordered
          size="small"
          :column="3"
          class="shrink-0"
        >
          <Descriptions.Item label="记工单号">
            {{ selectedLog.no || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="项目">
            {{ selectedLog.projectName || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="记工日期">
            {{ toDateString(selectedLog.workDate) ?? '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="天气">
            {{ selectedLog.weather || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="状态">
            <DictTag
              :type="ERP_LABOR_DICT.WORK_LOG_STATUS"
              :value="selectedLog.status"
            />
          </Descriptions.Item>
          <Descriptions.Item label="记工员">
            {{ selectedLog.recorderUserName || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="确认时间">
            {{ formatDateTime(selectedLog.confirmTime) || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="合计金额">
            {{ formatMoney(selectedLog.totalAmount) }}
          </Descriptions.Item>
          <Descriptions.Item label="备注">
            {{ selectedLog.remark || '-' }}
          </Descriptions.Item>
        </Descriptions>

        <div
          v-if="
            selectedLog && (imageAttachments.length || fileAttachments.length)
          "
          class="mt-2.5 flex shrink-0 flex-wrap items-center gap-3 rounded-md border border-border bg-muted/20 px-3 py-2"
        >
          <span class="text-xs font-medium text-muted-foreground">
            打卡原图/附件（{{
              imageAttachments.length + fileAttachments.length
            }}）：
          </span>
          <Image.PreviewGroup v-if="imageAttachments.length">
            <div class="flex flex-wrap items-center gap-2">
              <Tooltip
                v-for="item in imageAttachments"
                :key="item.id || item.fileUrl"
                :title="item.fileName || '打卡合照'"
              >
                <div class="flex flex-col items-center gap-1">
                  <Image
                    :src="item.fileUrl"
                    :alt="item.fileName || '打卡合照'"
                    :width="64"
                    :height="64"
                    class="rounded border border-border object-cover"
                  />
                  <span
                    v-if="item.fileName"
                    class="max-w-16 truncate text-[11px] text-muted-foreground"
                  >
                    {{ item.fileName }}
                  </span>
                </div>
              </Tooltip>
            </div>
          </Image.PreviewGroup>
          <div
            v-if="fileAttachments.length"
            class="flex flex-wrap items-center gap-2"
          >
            <a
              v-for="item in fileAttachments"
              :key="item.id || item.fileUrl"
              :href="item.fileUrl"
              target="_blank"
              rel="noopener noreferrer"
              class="text-xs text-primary underline"
            >
              {{ item.fileName || '查看附件' }}
            </a>
          </div>
        </div>

        <div class="relative mt-3 min-h-0 flex-1">
          <ItemGrid class="h-full" />
          <div
            v-if="!selectedLog && !detailLoading"
            class="absolute inset-0 z-10 flex items-center justify-center rounded-md bg-card text-sm text-muted-foreground"
          >
            请选择记工单
          </div>
          <div
            v-if="detailLoading"
            class="absolute inset-0 z-10 flex items-center justify-center rounded-md bg-card text-sm text-muted-foreground"
          >
            加载中...
          </div>
        </div>
      </div>
    </div>
  </Page>
</template>
