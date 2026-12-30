<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpPurchaseInApi } from '#/api/erp/purchase/in';

import { onMounted, ref } from 'vue';

import { useAccess } from '@vben/access';
import { DocAlert, Page, useVbenDrawer, useVbenModal } from '@vben/common-ui';
import { downloadFileFromBlobPart } from '@vben/utils';

import { Button, message, Segmented } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import {
  exportPurchaseIn,
  getPurchaseInPage,
  returnPurchaseInToOrder,
} from '#/api/erp/purchase/in';
import { getWarehouseSimpleList } from '#/api/erp/stock/warehouse';
import { $t } from '#/locales';
import { useMasterDetailSelection } from '#/views/erp/construction/shared/use-master-detail-selection';
import { useResizablePane } from '#/views/erp/construction/shared/use-resizable-pane';

import { useGridColumns, useGridFormSchema } from './data';
import ClearPreviousStockModal from './modules/clear-previous-stock-modal.vue';
import DetailDrawer from './modules/detail-drawer.vue';
import ItemSubTable from './modules/item-sub-table.vue';

/** ERP 采购入库列表（聚焦材料、数量与入仓，主表 + 可拖拽入库明细子表） */
defineOptions({ name: 'ErpPurchaseIn' });

type StageKey = 'ALL' | 'APPROVED' | 'PENDING_AUDIT';

const { hasAccessByCodes } = useAccess();
const {
  selectedRow: selectedDoc,
  detailVersion,
  selectRow,
  clearIfDeleted,
  syncFromRows,
} = useMasterDetailSelection<ErpPurchaseInApi.PurchaseIn>();
const activeStage = ref<StageKey>('PENDING_AUDIT');
const projectNameMap = ref<Record<number, string>>({});
const warehouseNameMap = ref<Record<number, string>>({});

const STAGE_OPTIONS = [
  { label: '待入库', value: 'PENDING_AUDIT' },
  { label: '已入库', value: 'APPROVED' },
  { label: '全部', value: 'ALL' },
];

function resolveName(map: Record<number, string>, id?: number): string {
  if (!id) {
    return '-';
  }
  return map[id] || `#${id}`;
}

async function loadReferenceMaps() {
  const [projects, warehouses] = await Promise.all([
    getProjectSimpleList().catch(() => []),
    getWarehouseSimpleList().catch(() => []),
  ]);
  projectNameMap.value = Object.fromEntries(
    projects.flatMap((p) => (p.id ? [[p.id, p.name]] : [])),
  );
  warehouseNameMap.value = Object.fromEntries(
    warehouses.flatMap((w) => (w.id ? [[w.id, w.name]] : [])),
  );
  gridApi.grid?.refreshColumn?.();
}

onMounted(() => {
  void loadReferenceMaps();
});

function buildStageParams(): Partial<ErpPurchaseInApi.PurchaseInPageParam> {
  switch (activeStage.value) {
    case 'APPROVED': {
      return { status: 20 };
    }
    case 'PENDING_AUDIT': {
      return { status: 10 };
    }
    default: {
      return {};
    }
  }
}

function handleStageChange(value: number | string) {
  activeStage.value =
    typeof value === 'string' ? (value as StageKey) : 'PENDING_AUDIT';
  void gridApi.reload();
}

const {
  paneHeight: masterHeight,
  setSplitContainer,
  handleDividerPointerDown,
} = useResizablePane({
  storageKey: 'erp:purchase-in:master-height',
  defaultRatio: 0.45,
  minHeight: 220,
  bottomMinHeight: 220,
});

const [DetailDrawerComp, detailDrawerApi] = useVbenDrawer({
  connectedComponent: DetailDrawer,
  destroyOnClose: true,
});

/** 审批前置校验：B 料前批结存默认不勾选 */
const [ClearPreviousStockCheckModal, clearPreviousStockModalApi] = useVbenModal(
  {
    connectedComponent: ClearPreviousStockModal,
    destroyOnClose: true,
  },
);

/** 刷新表格 */
function handleRefresh() {
  gridApi.query();
}

/** 导出表格 */
async function handleExport() {
  const formValues = await gridApi.formApi.getValues();
  const data = await exportPurchaseIn({
    ...formValues,
    ...buildStageParams(),
  });
  downloadFileFromBlobPart({ fileName: '采购入库.xls', source: data });
}

/** 查看采购入库详情（半宽右侧抽屉） */
function handleDetail(row: ErpPurchaseInApi.PurchaseIn) {
  detailDrawerApi.setData({ id: row.id }).open();
}

/** 确认入库：先弹 B 料前批结存前置校验 */
function handleApproveIn(row: ErpPurchaseInApi.PurchaseIn) {
  clearPreviousStockModalApi.setData(row).open();
}

/** 退回采购订单（删除入库单并反冲已入库账务，解锁采购订单草稿） */
async function handleReturnToOrder(row: ErpPurchaseInApi.PurchaseIn) {
  const hideLoading = message.loading({
    content: '退回采购订单中...',
    duration: 0,
  });
  try {
    await returnPurchaseInToOrder(row.id!);
    message.success(
      row.status === 20
        ? '已反冲入库并退回采购订单，可前往采购订单重新修改'
        : '已退回采购订单，可前往采购订单修改后重新确认',
    );
    clearIfDeleted([row.id!]);
    handleRefresh();
  } finally {
    hideLoading();
  }
}

const [Grid, gridApi] = useVbenVxeGrid({
  formOptions: {
    schema: useGridFormSchema(),
  },
  gridOptions: {
    columns: useGridColumns({
      resolveProjectName: (id) => resolveName(projectNameMap.value, id),
      resolveWarehouseName: (id) => resolveName(warehouseNameMap.value, id),
    }),
    height: 'auto',
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          const result = await getPurchaseInPage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...formValues,
            ...buildStageParams(),
          });
          syncFromRows(result.list ?? [], gridApi.grid);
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
  } as VxeTableGridOptions<ErpPurchaseInApi.PurchaseIn>,
  gridEvents: {
    cellClick: ({ row }: { row: ErpPurchaseInApi.PurchaseIn }) => {
      selectRow(row);
    },
  },
});
</script>

<template>
  <Page auto-content-height>
    <template #doc>
      <DocAlert
        title="【采购】采购订单、入库、退货"
        url="https://doc.iocoder.cn/erp/purchase/"
      />
    </template>

    <DetailDrawerComp />
    <ClearPreviousStockCheckModal @success="handleRefresh" />

    <div :ref="setSplitContainer" class="flex h-full min-h-0 flex-col">
      <!-- 主表 + 可拖拽明细子表 -->
      <div
        class="shrink-0"
        :style="{
          height: `${masterHeight}px`,
          minHeight: '220px',
          maxHeight: 'calc(100% - 220px)',
        }"
      >
        <Grid table-title="采购入库列表">
          <template #toolbar-actions>
            <div class="ml-3 flex flex-wrap items-center gap-3">
              <Segmented
                :options="STAGE_OPTIONS"
                :value="activeStage"
                size="small"
                @change="handleStageChange"
              />
            </div>
          </template>
          <template #no="{ row }">
            <Button
              v-if="hasAccessByCodes(['erp:purchase-in:query'])"
              class="!px-0"
              size="small"
              type="link"
              @click.stop="handleDetail(row)"
            >
              {{ row.no }}
            </Button>
            <span v-else>{{ row.no }}</span>
          </template>
          <template #toolbar-tools>
            <TableAction
              :actions="[
                {
                  label: $t('ui.actionTitle.export'),
                  type: 'primary',
                  icon: ACTION_ICON.DOWNLOAD,
                  auth: ['erp:purchase-in:export'],
                  onClick: handleExport,
                },
              ]"
            />
          </template>
          <template #actions="{ row }">
            <TableAction
              :actions="[
                {
                  label: '入库',
                  type: 'link',
                  icon: ACTION_ICON.AUDIT,
                  auth: ['erp:purchase-in:update-status'],
                  ifShow: () => row.status === 10,
                  onClick: handleApproveIn.bind(null, row),
                },
                {
                  label: '退回采购订单',
                  type: 'link',
                  danger: true,
                  auth: ['erp:purchase-in:update-status'],
                  ifShow: () => row.status === 10,
                  popConfirm: {
                    title: `确认删除待入库单 ${row.no} 并退回采购订单修改吗？`,
                    confirm: handleReturnToOrder.bind(null, row),
                  },
                },
              ]"
            />
          </template>
        </Grid>
      </div>

      <!-- 拖拽分隔条 -->
      <div
        class="group flex h-3 shrink-0 cursor-row-resize items-center justify-center"
        role="separator"
        aria-orientation="horizontal"
        title="拖动调整主表高度"
        @pointerdown="handleDividerPointerDown"
      >
        <span
          class="h-1 w-16 rounded-full bg-muted transition-colors group-hover:bg-primary"
        ></span>
      </div>

      <!-- 明细子表 -->
      <div class="flex min-h-0 flex-1 flex-col overflow-hidden">
        <ItemSubTable :doc="selectedDoc" :refresh-key="detailVersion" />
      </div>
    </div>
  </Page>
</template>
