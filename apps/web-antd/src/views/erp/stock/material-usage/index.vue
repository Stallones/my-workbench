<script lang="ts" setup>
import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpStockAuxConsumeApi } from '#/api/erp/stock/aux-consume';

import { nextTick, ref } from 'vue';

import { Page, useVbenModal } from '@vben/common-ui';
import { erpCountInputFormatter } from '@vben/utils';

import { message, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getAuxConsumePage, voidAuxConsume } from '#/api/erp/stock/aux-consume';
import { getWarehouseSimpleList } from '#/api/erp/stock/warehouse';
import { useResizablePane } from '#/views/erp/construction/shared/use-resizable-pane';

import UsageFormModal from './modules/usage-form-modal.vue';

/** 工程管理 - 物料使用登记（B 料领用与盘点消耗登记） */
defineOptions({ name: 'ErpStockMaterialUsage' });

const OP_TYPE_LABELS: Record<string, string> = {
  DIRECT_USE: '直接领用消耗',
  MARK_EMPTY: '批量标记用完',
  PHYSICAL_ADJUST: '实盘余量核销',
  RESTOCK_CLEAR: '采购入库顺手核销',
};

function getOpTypeLabel(value?: string) {
  return value ? (OP_TYPE_LABELS[value] ?? value) : '-';
}

function getErrorMessage(error: unknown, fallback = '操作失败') {
  if (
    error !== null &&
    typeof error === 'object' &&
    'message' in error &&
    typeof error.message === 'string' &&
    error.message
  ) {
    return error.message;
  }
  return fallback;
}

const selectedDoc = ref<ErpStockAuxConsumeApi.AuxConsume>();

const {
  paneHeight: masterHeight,
  setSplitContainer,
  handleDividerPointerDown,
} = useResizablePane({
  storageKey: 'erp:material-usage:master-height',
  defaultRatio: 0.48,
  minHeight: 220,
  bottomMinHeight: 200,
});

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: UsageFormModal,
  destroyOnClose: true,
});

function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'projectId',
      label: '项目',
      component: 'ApiSelect',
      componentProps: {
        api: getProjectSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择项目',
      },
    },
    {
      fieldName: 'warehouseId',
      label: '现场仓',
      component: 'ApiSelect',
      componentProps: {
        api: getWarehouseSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择现场仓',
      },
    },
    {
      fieldName: 'opType',
      label: '登记方式',
      component: 'Select',
      componentProps: {
        options: [
          { label: '直接领用消耗', value: 'DIRECT_USE' },
          { label: '实盘余量核销', value: 'PHYSICAL_ADJUST' },
          { label: '批量标记用完', value: 'MARK_EMPTY' },
          { label: '采购入库顺手核销', value: 'RESTOCK_CLEAR' },
        ],
        allowClear: true,
        placeholder: '请选择登记方式',
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: [
          { label: '有效', value: 20 },
          { label: '已作废', value: 40 },
        ],
        allowClear: true,
        placeholder: '请选择状态',
      },
    },
    {
      fieldName: 'bizDate',
      label: '使用日期',
      component: 'RangePicker',
      componentProps: {
        format: 'YYYY-MM-DD',
        valueFormat: 'YYYY-MM-DD',
        allowClear: true,
      },
    },
    {
      fieldName: 'no',
      label: '登记单号',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: '请输入登记单号',
      },
    },
  ];
}

function handleRefresh() {
  gridApi.query();
}

function handleCreate() {
  formModalApi.setData({}).open();
}

async function handleVoid(row: ErpStockAuxConsumeApi.AuxConsume) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({ content: '作废中...', duration: 0 });
  try {
    await voidAuxConsume(row.id);
    message.success('登记单已作废，对应库存数量已回补');
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '作废登记单失败'));
  } finally {
    hideLoading();
  }
}

function loadDetailRows(doc?: ErpStockAuxConsumeApi.AuxConsume) {
  selectedDoc.value = doc;
  void nextTick(() => {
    void itemGridApi.grid?.reloadData(doc?.items ?? []);
  });
}

const [Grid, gridApi] = useVbenVxeGrid({
  formOptions: {
    schema: useGridFormSchema(),
  },
  gridOptions: {
    columns: [
      { field: 'no', title: '登记单号', minWidth: 165, fixed: 'left' },
      { field: 'bizDate', title: '使用日期', width: 110 },
      { field: 'projectName', title: '项目', minWidth: 150 },
      { field: 'warehouseName', title: '现场仓', minWidth: 120 },
      {
        field: 'opType',
        title: '登记方式',
        width: 140,
        formatter: ({ cellValue }) => getOpTypeLabel(cellValue),
      },
      {
        field: 'items',
        title: '品种数',
        width: 90,
        align: 'right',
        formatter: ({ row }) => `${row.items?.length ?? 0} 项`,
      },
      {
        field: 'consumeTotal',
        title: '消耗数量合计',
        width: 125,
        align: 'right',
        formatter: ({ row }) =>
          erpCountInputFormatter(
            (row.items ?? []).reduce(
              (sum: number, item: any) => sum + Number(item.consumeCount ?? 0),
              0,
            ),
          ) || '-',
      },
      {
        field: 'status',
        title: '状态',
        width: 90,
        slots: { default: 'status' },
      },
      { field: 'remark', title: '备注', minWidth: 160 },
      {
        field: 'createTime',
        title: '创建时间',
        minWidth: 160,
        formatter: 'formatDate',
      },
      {
        title: '操作',
        width: 90,
        fixed: 'right',
        slots: { default: 'actions' },
      },
    ] as VxeTableGridOptions<ErpStockAuxConsumeApi.AuxConsume>['columns'],
    height: 'auto',
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          const result = await getAuxConsumePage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...formValues,
          });
          const rows = result.list ?? [];
          const selectedId = selectedDoc.value?.id;
          const matched = selectedId
            ? rows.find((item) => item.id === selectedId)
            : undefined;
          const nextSelected = matched ?? rows[0];
          loadDetailRows(nextSelected);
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
    rowConfig: { keyField: 'id', isCurrent: true, isHover: true },
    toolbarConfig: { refresh: true, search: true },
  } as VxeTableGridOptions<ErpStockAuxConsumeApi.AuxConsume>,
  gridEvents: {
    cellClick: ({ row }: { row: ErpStockAuxConsumeApi.AuxConsume }) => {
      loadDetailRows(row);
    },
  },
});

const [ItemGrid, itemGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: [
      { type: 'seq', title: '序号', width: 60 },
      { field: 'itemCode', title: '物料编码', minWidth: 120 },
      { field: 'itemName', title: '物料名称', minWidth: 180 },
      { field: 'spec', title: '规格型号', minWidth: 140 },
      { field: 'unit', title: '单位', width: 80 },
      {
        field: 'bookCount',
        title: '登记前结存',
        minWidth: 110,
        align: 'right',
        formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
      },
      {
        field: 'consumeCount',
        title: '本次消耗',
        minWidth: 110,
        align: 'right',
        formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
      },
      {
        field: 'actualRemainCount',
        title: '登记后余量',
        minWidth: 110,
        align: 'right',
        formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
      },
    ] as VxeTableGridOptions<ErpStockAuxConsumeApi.AuxConsumeItem>['columns'],
    border: true,
    data: [],
    height: 'auto',
    minHeight: 0,
    pagerConfig: { enabled: false },
    rowConfig: { keyField: 'id', isHover: true },
  },
});
</script>

<template>
  <Page auto-content-height>
    <FormModal @success="handleRefresh" />
    <div :ref="setSplitContainer" class="flex h-full min-h-0 flex-col">
      <!-- 主表：物料使用登记 -->
      <div
        class="shrink-0"
        :style="{
          height: `${masterHeight}px`,
          maxHeight: 'calc(100% - 200px)',
          minHeight: '220px',
        }"
      >
        <Grid table-title="物料使用登记">
          <template #toolbar-tools>
            <TableAction
              :actions="[
                {
                  label: '新增使用登记',
                  type: 'primary',
                  icon: ACTION_ICON.ADD,
                  auth: ['erp:stock:aux-consume'],
                  onClick: handleCreate,
                },
              ]"
            />
          </template>
          <template #status="{ row }">
            <Tag :color="row.status === 20 ? 'success' : 'default'">
              {{ row.status === 20 ? '有效' : '已作废' }}
            </Tag>
          </template>
          <template #actions="{ row }">
            <TableAction
              :actions="[
                {
                  label: '作废',
                  type: 'link',
                  danger: true,
                  auth: ['erp:stock:aux-consume-void'],
                  ifShow: () => row.status === 20,
                  popConfirm: {
                    title: `确认作废登记单 ${row.no} 吗？对应消耗数量将回补原批次。`,
                    confirm: handleVoid.bind(null, row),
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
      <div
        class="flex min-h-0 flex-1 flex-col overflow-hidden rounded border border-border bg-card p-2"
      >
        <div class="mb-2 text-sm font-medium text-foreground">
          <template v-if="selectedDoc">
            使用明细 - {{ selectedDoc.no }}（{{
              getOpTypeLabel(selectedDoc.opType)
            }}）
          </template>
          <span v-else class="text-muted-foreground">
            请选择一条物料使用登记查看明细
          </span>
        </div>
        <div class="min-h-0 flex-1">
          <ItemGrid />
        </div>
      </div>
    </div>
  </Page>
</template>
