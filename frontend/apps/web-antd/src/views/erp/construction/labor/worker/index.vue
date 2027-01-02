<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { ref } from 'vue';

import { useAccess } from '@vben/access';
import { Page, useVbenDrawer, useVbenModal } from '@vben/common-ui';
import { downloadFileFromBlobPart } from '@vben/utils';

import { Button, message } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  deleteWorker,
  exportWorker,
  getWorkerPage,
  getWorkerWorkLogPage,
} from '#/api/erp/construction/labor';
import { $t } from '#/locales';
import SensitiveText from '#/views/erp/shared/sensitive-text.vue';

import { useResizablePane } from '../../shared/use-resizable-pane';
import { WORK_LOG_STATUS_CONFIRMED } from '../constants';
import {
  useConfirmedItemColumns,
  useGridColumns,
  useGridFormSchema,
} from './data';
import Detail from './modules/detail.vue';
import Form from './modules/form.vue';

/** 工人档案 */
defineOptions({ name: 'ErpConstructionLaborWorker' });

const { hasAccessByCodes } = useAccess();

/** 当前选中的工人（下方关联工单详情） */
const selectedWorker = ref<ErpConstructionLaborApi.Worker>();
/** 关联工单加载状态 */
const detailLoading = ref(false);
/** 关联工单加载失败（避免请求失败后继续展示上一个工人的数据） */
const detailError = ref(false);
/** 明细请求序号，用于丢弃过期查询 */
let detailRequestSeq = 0;
/**
 * 关联工单查询队列。
 * vxe 在 tableLoading=true 时会直接丢弃新的 query，快速切换工人时必须串行排队，
 * 否则后一次切换的请求不会发出，表格会停留在上一个工人的数据。
 */
let detailQueryChain: Promise<void> = Promise.resolve();

/** 主表高度（可拖拽调整），默认约占可视区 42% */
const {
  paneHeight: masterHeight,
  setSplitContainer,
  handleDividerPointerDown,
} = useResizablePane({
  storageKey: 'erp:worker:master-height',
  defaultRatio: 0.42,
  minHeight: 220,
  bottomMinHeight: 220,
});

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: Form,
  destroyOnClose: true,
});

const [DetailDrawer, detailDrawerApi] = useVbenDrawer({
  connectedComponent: Detail,
  destroyOnClose: true,
});

/** 关联工单详情表格：仅显示当前工人已确认的记工明细 */
const [ItemGrid, itemGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: useConfirmedItemColumns(),
    height: 'auto',
    border: true,
    rowConfig: {
      keyField: 'id',
      isHover: true,
    },
    pagerConfig: {
      enabled: true,
    },
    proxyConfig: {
      autoLoad: false,
      ajax: {
        query: async ({ page }) => {
          if (!selectedWorker.value?.id) {
            return { list: [], total: 0 };
          }
          return await getWorkerWorkLogPage({
            workerId: selectedWorker.value.id,
            logStatus: WORK_LOG_STATUS_CONFIRMED,
            pageNo: page.currentPage,
            pageSize: page.pageSize,
          });
        },
        queryError: () => {
          // 请求失败时清空旧数据，避免头部已是新工人、表格还显示上一个工人的明细
          detailError.value = true;
          itemGridApi.grid?.loadData([]);
        },
        querySuccess: () => {
          detailError.value = false;
        },
      },
    },
    toolbarConfig: {
      enabled: false,
    },
  } as VxeTableGridOptions<ErpConstructionLaborApi.WorkLogItem>,
});

/**
 * 排队执行详情查询；vxe 加载中会丢查询，必须等上一次请求结束再发下一次。
 * 执行时若已有更新的选择（requestSeq 变化），直接跳过这次过期查询。
 */
function enqueueDetailQuery(requestSeq: number, resetPage: boolean) {
  detailQueryChain = detailQueryChain
    .then(async () => {
      if (requestSeq !== detailRequestSeq) {
        return;
      }
      if (resetPage) {
        // setCurrentPage 本身不会触发查询
        itemGridApi.grid?.setCurrentPage(1);
      }
      await itemGridApi.query();
    })
    .catch(() => {
      // 查询异常由 queryError 处理，这里兜底避免查询队列中断
    });
  return detailQueryChain;
}

/** 选中工人：加载其已确认的关联工单，切换工人时回到明细第一页 */
async function selectWorker(row: ErpConstructionLaborApi.Worker) {
  if (!row.id) {
    return;
  }
  const requestSeq = ++detailRequestSeq;
  const switched = selectedWorker.value?.id !== row.id;
  selectedWorker.value = row;
  detailError.value = false;
  detailLoading.value = true;
  try {
    await enqueueDetailQuery(requestSeq, switched);
  } finally {
    if (requestSeq === detailRequestSeq) {
      detailLoading.value = false;
    }
  }
}

/** 清空关联工单详情 */
async function clearSelectedWorker() {
  const requestSeq = ++detailRequestSeq;
  selectedWorker.value = undefined;
  detailError.value = false;
  detailLoading.value = true;
  try {
    await enqueueDetailQuery(requestSeq, true);
  } finally {
    if (requestSeq === detailRequestSeq) {
      detailLoading.value = false;
    }
  }
}

/** 刷新表格 */
async function handleRefresh() {
  await gridApi.query();
}

/** 导出表格 */
async function handleExport() {
  const data = await exportWorker(await gridApi.formApi.getValues());
  downloadFileFromBlobPart({ fileName: '工人档案.xls', source: data });
}

/** 创建工人 */
function handleCreate() {
  formModalApi.setData(null).open();
}

/** 编辑工人 */
function handleEdit(row: ErpConstructionLaborApi.Worker) {
  formModalApi.setData(row).open();
}

/** 查看工人详情 */
function handleDetail(row: ErpConstructionLaborApi.Worker) {
  detailDrawerApi.setData(row).open();
}

/** 删除工人 */
async function handleDelete(row: ErpConstructionLaborApi.Worker) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.name]),
    duration: 0,
  });
  try {
    await deleteWorker(row.id as number);
    message.success($t('ui.actionMessage.deleteSuccess', [row.name]));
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
          return await getWorkerPage({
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
      isCurrent: true,
    },
    toolbarConfig: {
      refresh: true,
      search: true,
    },
  } as VxeTableGridOptions<ErpConstructionLaborApi.Worker>,
  gridEvents: {
    cellClick: ({ row }: { row: ErpConstructionLaborApi.Worker }) => {
      // 点击当前已选中的工人也强制刷新关联工单
      selectWorker(row);
    },
    // 数据落表后同步详情：保留仍在列表中的选中工人，否则选中第一行
    dataChange: ({
      visibleData,
    }: {
      visibleData?: ErpConstructionLaborApi.Worker[];
    }) => {
      const rows = visibleData ?? [];
      const currentId = selectedWorker.value?.id;
      const currentRow = currentId
        ? rows.find((row) => row.id === currentId)
        : undefined;
      if (currentRow) {
        // 刷新后同步最新行数据（如改名），避免详情头部停留在旧对象
        selectedWorker.value = currentRow;
        return;
      }
      const firstRow = rows[0];
      if (!firstRow?.id) {
        // 筛选/翻页后没有数据：清空详情，避免展示旧工人
        clearSelectedWorker();
        return;
      }
      gridApi.grid?.setCurrentRow?.(firstRow);
      selectWorker(firstRow);
    },
  },
});
</script>

<template>
  <Page auto-content-height>
    <FormModal @success="handleRefresh" />
    <DetailDrawer />
    <div :ref="setSplitContainer" class="flex h-full min-h-0 flex-col">
      <!-- 主表：工人档案，高度可拖拽调整 -->
      <div
        class="worker-master-pane shrink-0"
        :style="{
          height: `${masterHeight}px`,
          maxHeight: 'calc(100% - 232px)',
          minHeight: '220px',
        }"
      >
        <Grid table-title="工人档案">
          <template #toolbar-tools>
            <TableAction
              :actions="[
                {
                  label: $t('ui.actionTitle.create', ['工人']),
                  type: 'primary',
                  icon: ACTION_ICON.ADD,
                  auth: ['erp:worker:create'],
                  onClick: handleCreate,
                },
                {
                  label: $t('ui.actionTitle.export'),
                  type: 'primary',
                  icon: ACTION_ICON.DOWNLOAD,
                  auth: ['erp:worker:export'],
                  onClick: handleExport,
                },
              ]"
            />
          </template>
          <template #no="{ row }">
            <Button
              v-if="hasAccessByCodes(['erp:worker:query'])"
              class="!px-0"
              size="small"
              type="link"
              @click.stop="handleDetail(row)"
            >
              {{ row.no }}
            </Button>
            <span v-else>{{ row.no }}</span>
          </template>
          <template #mobile="{ row }">
            <SensitiveText
              biz-type="WORKER"
              :biz-id="row.id"
              field="mobile"
              kind="mobile"
              :value="row.mobile"
              :can-reveal="hasAccessByCodes(['erp:worker:sensitive'])"
              copy-label="手机号"
            />
          </template>
          <template #actions="{ row }">
            <TableAction
              :actions="[
                {
                  label: $t('common.edit'),
                  type: 'link',
                  icon: ACTION_ICON.EDIT,
                  auth: ['erp:worker:update'],
                  onClick: handleEdit.bind(null, row),
                },
                {
                  label: $t('common.delete'),
                  type: 'link',
                  danger: true,
                  icon: ACTION_ICON.DELETE,
                  auth: ['erp:worker:delete'],
                  popConfirm: {
                    title: $t('ui.actionMessage.deleteConfirm', [row.name]),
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
        class="worker-detail-divider group flex h-3 shrink-0 cursor-row-resize items-center justify-center"
        role="separator"
        aria-orientation="horizontal"
        title="拖动调整主表高度"
        @pointerdown="handleDividerPointerDown"
      >
        <span
          class="h-1 w-16 rounded-full bg-border transition-colors group-hover:bg-primary"
        ></span>
      </div>

      <!-- 详情区：当前工人已确认的关联工单，只读 -->
      <div class="flex min-h-0 flex-1 flex-col rounded-md bg-card p-4">
        <div class="flex shrink-0 items-center gap-3">
          <span class="text-base font-medium">关联工单详情</span>
          <span class="text-xs text-gray-500">仅显示已确认工单</span>
          <span v-if="selectedWorker" class="text-sm text-gray-600">
            {{ selectedWorker.name }}
          </span>
        </div>

        <div class="relative mt-3 min-h-0 flex-1">
          <ItemGrid class="h-full" />
          <div
            v-if="!selectedWorker && !detailLoading"
            class="absolute inset-0 z-10 flex items-center justify-center rounded-md bg-card text-sm text-gray-500"
          >
            请选择工人
          </div>
          <div
            v-if="detailLoading"
            class="absolute inset-0 z-10 flex items-center justify-center rounded-md bg-card text-sm text-gray-500"
          >
            加载中...
          </div>
          <div
            v-else-if="detailError && selectedWorker"
            class="absolute inset-0 z-10 flex items-center justify-center rounded-md bg-card text-sm text-gray-500"
          >
            关联工单加载失败，请重试
          </div>
        </div>
      </div>
    </div>
  </Page>
</template>
