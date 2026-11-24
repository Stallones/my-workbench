<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpPurchaseOrderApi } from '#/api/erp/purchase/order';

import { nextTick, onActivated, onMounted, ref } from 'vue';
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
import { useResizablePane } from '#/views/erp/construction/shared/use-resizable-pane';

import { useGridColumns, useGridFormSchema } from './data';
import DetailDrawer from './modules/detail-drawer.vue';
import OrderItemSubTable from './modules/order-item-sub-table.vue';

/** ERP 采购订单：表头列表 + 可拖拽明细子表 */
defineOptions({ name: 'ErpPurchaseOrder' });

const router = useRouter();
const { hasAccessByCodes } = useAccess();

const hasMounted = ref(false);
const selectedOrder = ref<ErpPurchaseOrderApi.PurchaseOrder>();
const itemSubTableRef = ref<InstanceType<typeof OrderItemSubTable>>();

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
  void itemSubTableRef.value?.refresh();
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

/** 审批/反审批操作 */
async function handleUpdateStatus(
  row: ErpPurchaseOrderApi.PurchaseOrder,
  status: number,
) {
  const hideLoading = message.loading({
    content: `${status === 20 ? '审批' : '反审批'}中...`,
    duration: 0,
  });
  try {
    await updatePurchaseOrderStatus(row.id!, status);
    message.success(
      status === 20 ? '审批成功，已自动生成对应采购入库单' : '反审批成功',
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
          const rows = result.list ?? [];
          const selectedId = selectedOrder.value?.id;
          const matched = selectedId
            ? rows.find((row) => row.id === selectedId)
            : undefined;
          const nextSelected = matched ?? rows[0];
          selectedOrder.value = nextSelected;
          void nextTick(() => {
            if (nextSelected) {
              gridApi.grid?.setCurrentRow?.(nextSelected);
            } else {
              gridApi.grid?.clearCurrentRow?.();
            }
          });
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
        selectedOrder.value = row;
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

    <DetailDrawerComp />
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
                  label: '编辑',
                  type: 'link',
                  icon: ACTION_ICON.EDIT,
                  auth: ['erp:purchase-order:update'],
                  ifShow: () => row.status !== 20,
                  onClick: handleEdit.bind(null, row),
                },
                {
                  label: row.status === 10 ? '审批' : '反审批',
                  type: 'link',
                  icon: ACTION_ICON.AUDIT,
                  auth: ['erp:purchase-order:update-status'],
                  popConfirm: {
                    title: `确认${row.status === 10 ? '审批' : '反审批'}${row.no}吗？`,
                    confirm: handleUpdateStatus.bind(
                      null,
                      row,
                      row.status === 10 ? 20 : 10,
                    ),
                  },
                },
                {
                  label: $t('common.delete'),
                  type: 'link',
                  danger: true,
                  icon: ACTION_ICON.DELETE,
                  auth: ['erp:purchase-order:delete'],
                  ifShow: () => row.status !== 20,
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
          class="h-1 w-16 rounded-full bg-gray-300 transition-colors group-hover:bg-blue-500"
        ></span>
      </div>

      <!-- 明细子表 -->
      <div class="flex min-h-0 flex-1 flex-col overflow-hidden">
        <OrderItemSubTable
          ref="itemSubTableRef"
          :order="selectedOrder"
          @edit-order="handleEdit"
          @refresh="handleRefresh"
        />
      </div>
    </div>
  </Page>
</template>
