<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpPurchaseOrderApi } from '#/api/erp/purchase/order';

import { onActivated, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';

import { useAccess } from '@vben/access';
import { DocAlert, Page, useVbenDrawer } from '@vben/common-ui';
import { downloadFileFromBlobPart, isEmpty } from '@vben/utils';

import { Button, message } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  deletePurchaseOrder,
  exportPurchaseOrder,
  getPurchaseOrderPage,
  updatePurchaseOrderStatus,
} from '#/api/erp/purchase/order';
import { $t } from '#/locales';
import { useMasterDetailSelection } from '#/views/erp/construction/shared/use-master-detail-selection';
import { useResizablePane } from '#/views/erp/construction/shared/use-resizable-pane';

import { useGridColumns, useGridFormSchema } from './data';
import ProofImagePreview from '../shared/proof-image-preview.vue';
import DetailDrawer from './modules/detail-drawer.vue';
import OrderItemSubTable from './modules/order-item-sub-table.vue';

/** ERP 采购订单：表头列表 + 可拖拽明细子表 */
defineOptions({ name: 'ErpPurchaseOrder' });

const router = useRouter();
const { hasAccessByCodes } = useAccess();

const hasMounted = ref(false);
const {
  selectedRow: selectedOrder,
  detailVersion,
  selectRow,
  clearIfDeleted,
  syncFromRows,
} = useMasterDetailSelection<ErpPurchaseOrderApi.PurchaseOrder>();

const {
  paneHeight: masterHeight,
  setSplitContainer,
  handleDividerPointerDown,
} = useResizablePane({
  storageKey: 'erp:purchase-order:master-height',
  defaultRatio: 0.46,
  minHeight: 220,
  bottomMinHeight: 220,
});

const [DetailDrawerComp, detailDrawerApi] = useVbenDrawer({
  connectedComponent: DetailDrawer,
  destroyOnClose: true,
});

/** 刷新表格 */
function handleRefresh() {
  gridApi.query();
}

onMounted(() => {
  hasMounted.value = true;
});

onActivated(() => {
  if (hasMounted.value) {
    handleRefresh();
  }
});

/** 导出表格 */
async function handleExport() {
  const data = await exportPurchaseOrder(await gridApi.formApi.getValues());
  downloadFileFromBlobPart({ fileName: '采购订单.xls', source: data });
}

/** 新增采购订单（独立隐藏菜单页面） */
function handleCreate() {
  void router.push('/erp/purchase/order-form');
}

/** 查看采购订单详情（半宽右侧抽屉） */
function handleDetail(row: ErpPurchaseOrderApi.PurchaseOrder) {
  detailDrawerApi.setData({ id: row.id }).open();
}

/** 编辑或查看采购订单 */
function handleEdit(row: ErpPurchaseOrderApi.PurchaseOrder) {
  if (row.status === 20) {
    handleDetail(row);
    return;
  }
  void router.push({
    path: '/erp/purchase/order-form',
    query: { id: String(row.id) },
  });
}

/** 删除采购订单 */
async function handleDelete(ids: number[]) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting'),
    duration: 0,
  });
  try {
    await deletePurchaseOrder(ids);
    message.success($t('ui.actionMessage.deleteSuccess'));
    clearIfDeleted(ids);
    checkedIds.value = [];
    void gridApi.grid?.clearCheckboxRow?.();
    handleRefresh();
  } catch (error: unknown) {
    const text =
      error !== null &&
      typeof error === 'object' &&
      'message' in error &&
      typeof error.message === 'string'
        ? error.message
        : '删除采购订单失败';
    message.error(text);
  } finally {
    hideLoading();
  }
}

/** 审批/退回操作 */
async function handleUpdateStatus(
  row: ErpPurchaseOrderApi.PurchaseOrder,
  status: number,
) {
  if (
    status === 20 &&
    (!row.paymentProofImages || row.paymentProofImages.length === 0)
  ) {
    message.warning('该采购订单尚未上传支付截图，请先编辑上传后再审批');
    return;
  }
  const hideLoading = message.loading({
    content: `${status === 20 ? '审批' : '退回'}中...`,
    duration: 0,
  });
  try {
    await updatePurchaseOrderStatus(row.id!, status);
    message.success(
      status === 20 ? '审批成功，已自动生成对应采购入库单' : '已退回草稿',
    );
    handleRefresh();
  } catch (error: unknown) {
    const text =
      error !== null &&
      typeof error === 'object' &&
      'message' in error &&
      typeof error.message === 'string'
        ? error.message
        : '操作失败';
    message.error(text);
  } finally {
    hideLoading();
  }
}

const checkedIds = ref<number[]>([]);
function handleRowCheckboxChange({
  records,
}: {
  records: ErpPurchaseOrderApi.PurchaseOrder[];
}) {
  checkedIds.value = records.map((item) => item.id!);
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
          const result = await getPurchaseOrderPage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...formValues,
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
  } as VxeTableGridOptions<ErpPurchaseOrderApi.PurchaseOrder>,
  gridEvents: {
    checkboxAll: handleRowCheckboxChange,
    checkboxChange: handleRowCheckboxChange,
    cellClick: ({
      row,
      column,
    }: {
      column?: { type?: string };
      row: ErpPurchaseOrderApi.PurchaseOrder;
    }) => {
      if (column?.type !== 'checkbox') {
        selectRow(row);
      }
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

    <DetailDrawerComp @edit="handleEdit" />
    <div :ref="setSplitContainer" class="flex h-full min-h-0 flex-col">
      <!-- 主表：高度可拖拽调整 -->
      <div
        class="shrink-0"
        :style="{
          height: `${masterHeight}px`,
          minHeight: '220px',
          maxHeight: 'calc(100% - 220px)',
        }"
      >
        <Grid table-title="采购订单列表">
          <template #no="{ row }">
            <Button
              v-if="hasAccessByCodes(['erp:purchase-order:query'])"
              class="!px-0"
              size="small"
              type="link"
              @click.stop="handleDetail(row)"
            >
              {{ row.no }}
            </Button>
            <span v-else>{{ row.no }}</span>
          </template>
          <template #paymentProofImages="{ row }">
            <div class="inline-flex items-center" @click.stop>
              <ProofImagePreview
                :urls="row.paymentProofImages"
                :size="28"
                :max-visible="2"
              />
            </div>
          </template>
          <template #proofImages="{ row }">
            <div class="inline-flex items-center" @click.stop>
              <ProofImagePreview
                :urls="row.proofImages"
                :fallback-url="row.fileUrl"
                :size="28"
                :max-visible="2"
              />
            </div>
          </template>
          <template #toolbar-tools>
            <TableAction
              :actions="[
                {
                  label: $t('ui.actionTitle.create', ['采购订单']),
                  type: 'primary',
                  icon: ACTION_ICON.ADD,
                  auth: ['erp:purchase-order:create'],
                  onClick: handleCreate,
                },
                {
                  label: $t('ui.actionTitle.export'),
                  type: 'primary',
                  icon: ACTION_ICON.DOWNLOAD,
                  auth: ['erp:purchase-order:export'],
                  onClick: handleExport,
                },
                {
                  label: '批量删除',
                  type: 'primary',
                  danger: true,
                  disabled: isEmpty(checkedIds),
                  icon: ACTION_ICON.DELETE,
                  auth: ['erp:purchase-order:delete'],
                  popConfirm: {
                    title: `是否删除所选中数据？`,
                    confirm: handleDelete.bind(null, checkedIds),
                  },
                },
              ]"
            />
          </template>
          <template #actions="{ row }">
            <TableAction
              :actions="[
                {
                  label: '确认',
                  type: 'link',
                  icon: ACTION_ICON.AUDIT,
                  auth: ['erp:purchase-order:update-status'],
                  ifShow: () => row.status === 10,
                  popConfirm: {
                    title: `确认审批${row.no}吗？`,
                    confirm: handleUpdateStatus.bind(null, row, 20),
                  },
                },
              ]"
              :drop-down-actions="[
                {
                  label: $t('common.delete'),
                  type: 'link',
                  danger: true,
                  icon: ACTION_ICON.DELETE,
                  auth: ['erp:purchase-order:delete'],
                  ifShow: () => row.status === 10,
                  popConfirm: {
                    title: $t('ui.actionMessage.deleteConfirm', [row.no]),
                    confirm: handleDelete.bind(null, [row.id!]),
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
          class="h-1 w-16 rounded-full bg-border transition-colors group-hover:bg-primary"
        ></span>
      </div>

      <!-- 明细子表 -->
      <div class="flex min-h-0 flex-1 flex-col overflow-hidden">
        <OrderItemSubTable
          :order="selectedOrder"
          :refresh-key="detailVersion"
          @edit-order="handleEdit"
          @refresh="handleRefresh"
        />
      </div>
    </div>
  </Page>
</template>
