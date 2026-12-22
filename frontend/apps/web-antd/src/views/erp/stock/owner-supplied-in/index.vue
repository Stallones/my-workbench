<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpOwnerSuppliedInApi } from '#/api/erp/stock/owner-supplied-in';

import { nextTick, onActivated, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';

import { useAccess } from '@vben/access';
import { Page, useVbenDrawer } from '@vben/common-ui';
import { isEmpty } from '@vben/utils';

import { Button, message } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import {
  deleteOwnerSuppliedIn,
  getOwnerSuppliedInPage,
  updateOwnerSuppliedInStatus,
} from '#/api/erp/stock/owner-supplied-in';
import { getWarehouseSimpleList } from '#/api/erp/stock/warehouse';
import { $t } from '#/locales';
import { useResizablePane } from '#/views/erp/construction/shared/use-resizable-pane';

import { useGridColumns, useGridFormSchema } from './data';
import DetailDrawer from './modules/detail-drawer.vue';
import ItemSubTable from './modules/item-sub-table.vue';

/** ERP 甲供入库（主表 + 下方明细子表） */
defineOptions({ name: 'ErpStockOwnerSuppliedIn' });

const router = useRouter();
const { hasAccessByCodes } = useAccess();

const projectNames = ref<Record<number, string>>({});
const warehouseNames = ref<Record<number, string>>({});
const selectedDoc = ref<ErpOwnerSuppliedInApi.OwnerSuppliedIn>();
const itemSubTableRef = ref<InstanceType<typeof ItemSubTable>>();
const hasMounted = ref(false);

/** 主表高度（可拖拽调整），默认约占可视区 45% */
const {
  paneHeight: masterHeight,
  setSplitContainer,
  handleDividerPointerDown,
} = useResizablePane({
  storageKey: 'erp:owner-supplied-in:master-height',
  defaultRatio: 0.45,
  minHeight: 220,
  bottomMinHeight: 220,
});

onMounted(async () => {
  hasMounted.value = true;
  const [projects, warehouses] = await Promise.all([
    getProjectSimpleList(),
    getWarehouseSimpleList(),
  ]);
  projectNames.value = Object.fromEntries(
    projects.map((item) => [item.id!, item.name]),
  );
  warehouseNames.value = Object.fromEntries(
    warehouses.map((item) => [item.id!, item.name]),
  );
});

onActivated(() => {
  if (hasMounted.value) {
    handleRefresh();
  }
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

/** 新增（独立隐藏菜单页面） */
function handleCreate() {
  void router.push('/erp/engineering/owner-supplied-in-form');
}

/** 查看详情（半宽右侧抽屉） */
function handleDetail(row: ErpOwnerSuppliedInApi.OwnerSuppliedIn) {
  detailDrawerApi.setData({ id: row.id }).open();
}

/** 编辑（独立隐藏菜单页面；已审核记录打开只读详情） */
function handleEdit(row: ErpOwnerSuppliedInApi.OwnerSuppliedIn) {
  if (row.status === 20) {
    handleDetail(row);
    return;
  }
  void router.push({
    path: '/erp/engineering/owner-supplied-in-form',
    query: { id: String(row.id) },
  });
}

/** 删除 */
async function handleDelete(ids: number[]) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting'),
    duration: 0,
  });
  try {
    await deleteOwnerSuppliedIn(ids);
    message.success($t('ui.actionMessage.deleteSuccess'));
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 审核/退回 */
async function handleUpdateStatus(
  row: ErpOwnerSuppliedInApi.OwnerSuppliedIn,
  status: number,
) {
  const hideLoading = message.loading({
    content: `${status === 20 ? '审核' : '退回'}中...`,
    duration: 0,
  });
  try {
    await updateOwnerSuppliedInStatus(row.id!, status);
    message.success(status === 20 ? '审核成功' : '已退回草稿');
    handleRefresh();
  } finally {
    hideLoading();
  }
}

const checkedIds = ref<number[]>([]);
function handleRowCheckboxChange({
  records,
}: {
  records: ErpOwnerSuppliedInApi.OwnerSuppliedIn[];
}) {
  checkedIds.value = records.map((item) => item.id!);
}

/** 列表字段（补充项目/仓库名称） */
function buildGridColumns(): VxeTableGridOptions['columns'] {
  const columns = useGridColumns() || [];
  columns.splice(2, 0, {
    field: 'projectId',
    title: '项目',
    minWidth: 160,
    formatter: ({ row }) => projectNames.value[row.projectId] || '-',
  });
  columns.splice(3, 0, {
    field: 'warehouseId',
    title: '现场仓',
    minWidth: 140,
    formatter: ({ row }) => warehouseNames.value[row.warehouseId] || '-',
  });
  return columns;
}

const [Grid, gridApi] = useVbenVxeGrid({
  formOptions: {
    schema: useGridFormSchema(),
  },
  gridOptions: {
    columns: buildGridColumns(),
    height: 'auto',
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          const result = await getOwnerSuppliedInPage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...formValues,
          });
          const rows = result.list ?? [];
          const selectedId = selectedDoc.value?.id;
          const matched = selectedId
            ? rows.find((row) => row.id === selectedId)
            : undefined;
          const nextSelected = matched ?? rows[0];
          selectedDoc.value = nextSelected;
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
  } as VxeTableGridOptions<ErpOwnerSuppliedInApi.OwnerSuppliedIn>,
  gridEvents: {
    checkboxAll: handleRowCheckboxChange,
    checkboxChange: handleRowCheckboxChange,
    cellClick: ({
      row,
      column,
    }: {
      column?: { type?: string };
      row: ErpOwnerSuppliedInApi.OwnerSuppliedIn;
    }) => {
      if (column?.type !== 'checkbox') {
        selectedDoc.value = row;
      }
    },
  },
});
</script>

<template>
  <Page auto-content-height>
    <DetailDrawerComp />
    <div :ref="setSplitContainer" class="flex h-full min-h-0 flex-col">
      <!-- 主表：甲供入库单，高度可拖拽调整 -->
      <div
        class="shrink-0"
        :style="{
          height: `${masterHeight}px`,
          maxHeight: 'calc(100% - 220px)',
          minHeight: '220px',
        }"
      >
        <Grid table-title="甲供入库">
          <template #toolbar-tools>
            <TableAction
              :actions="[
                {
                  label: $t('ui.actionTitle.create', ['甲供入库单']),
                  type: 'primary',
                  icon: ACTION_ICON.ADD,
                  auth: ['erp:owner-supplied:create'],
                  onClick: handleCreate,
                },
                {
                  label: '批量删除',
                  type: 'primary',
                  danger: true,
                  disabled: isEmpty(checkedIds),
                  icon: ACTION_ICON.DELETE,
                  auth: ['erp:owner-supplied:delete'],
                  popConfirm: {
                    title: '是否删除所选中数据？',
                    confirm: handleDelete.bind(null, checkedIds),
                  },
                },
              ]"
            />
          </template>
          <template #no="{ row }">
            <Button
              v-if="hasAccessByCodes(['erp:owner-supplied:query'])"
              class="!px-0"
              size="small"
              type="link"
              @click.stop="handleDetail(row)"
            >
              {{ row.no }}
            </Button>
            <span v-else>{{ row.no }}</span>
          </template>
          <template #actions="{ row }">
            <TableAction
              :actions="[
                {
                  label: $t('common.edit'),
                  type: 'link',
                  icon: ACTION_ICON.EDIT,
                  auth: ['erp:owner-supplied:update'],
                  ifShow: () => row.status !== 20,
                  onClick: handleEdit.bind(null, row),
                },
                {
                  label: '审核',
                  type: 'link',
                  icon: ACTION_ICON.AUDIT,
                  auth: ['erp:owner-supplied:update-status'],
                  ifShow: () => row.status !== 20,
                  popConfirm: {
                    title: `确认审核${row.no}吗？`,
                    confirm: handleUpdateStatus.bind(null, row, 20),
                  },
                },
                {
                  label: '退回',
                  type: 'link',
                  danger: true,
                  icon: ACTION_ICON.REFRESH,
                  auth: ['erp:owner-supplied:update-status'],
                  ifShow: () => row.status === 20,
                  popConfirm: {
                    title: `确认将${row.no}退回草稿继续修改吗？`,
                    confirm: handleUpdateStatus.bind(null, row, 10),
                  },
                },
              ]"
              :drop-down-actions="[
                {
                  label: $t('common.delete'),
                  type: 'link',
                  danger: true,
                  icon: ACTION_ICON.DELETE,
                  auth: ['erp:owner-supplied:delete'],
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
        <ItemSubTable
          ref="itemSubTableRef"
          :doc="selectedDoc"
          :project-name="
            selectedDoc?.projectId
              ? projectNames[selectedDoc.projectId]
              : undefined
          "
          :warehouse-name="
            selectedDoc?.warehouseId
              ? warehouseNames[selectedDoc.warehouseId]
              : undefined
          "
          @edit="handleEdit"
        />
      </div>
    </div>
  </Page>
</template>
