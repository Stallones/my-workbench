<script lang="ts" setup>
import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpStockAuxConsumeApi } from '#/api/erp/stock/aux-consume';

import { nextTick, ref } from 'vue';

import { Page, useVbenModal } from '@vben/common-ui';
import { erpCountInputFormatter } from '@vben/utils';

import { message } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getAuxConsumePage, voidAuxConsume } from '#/api/erp/stock/aux-consume';
import { getWarehouseSimpleList } from '#/api/erp/stock/warehouse';
import { toDateString } from '#/views/erp/construction/shared/date';
import { useResizablePane } from '#/views/erp/construction/shared/use-resizable-pane';

import UsageFormModal from './modules/usage-form-modal.vue';

/** 工程管理 - 物料盘点登记（B 料仅采购入库与实盘余量核销） */
defineOptions({ name: 'ErpStockMaterialUsage' });

const OP_TYPE_LABELS: Record<string, string> = {
  DIRECT_USE: '历史领用',
  MARK_EMPTY: '批量清零',
  PHYSICAL_ADJUST: '盘点余量',
  RESTOCK_CLEAR: '入库清旧',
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
          { label: '盘点余量', value: 'PHYSICAL_ADJUST' },
          { label: '批量清零', value: 'MARK_EMPTY' },
          { label: '入库清旧', value: 'RESTOCK_CLEAR' },
        ],
        allowClear: true,
        placeholder: '请选择登记方式',
      },
    },
    {
      fieldName: 'bizDate',
      label: '盘点日期',
      component: 'RangePicker',
      componentProps: {
        format: 'YYYY-MM-DD',
        valueFormat: 'YYYY-MM-DD',
        allowClear: true,
      },
    },
    {
      fieldName: 'no',
      label: '盘点单号',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: '请输入盘点单号',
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

async function handleWithdrawDelete(row: ErpStockAuxConsumeApi.AuxConsume) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: '撤回删除中...',
    duration: 0,
  });
  try {
    await voidAuxConsume(row.id);
    message.success('盘点单已撤回删除，对应 B 料库存数量已回补');
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '撤回删除盘点单失败'));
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
      {
        field: 'bizDate',
        title: '盘点日期',
        width: 110,
        formatter: ({ cellValue }) => toDateString(cellValue) || '-',
      },
      {
        field: 'opType',
        title: '登记方式',
        width: 110,
        formatter: ({ cellValue }) => getOpTypeLabel(cellValue),
      },
      {
        field: 'items',
        title: '品种数',
        width: 85,
        align: 'right',
        formatter: ({ row }) => `${row.items?.length ?? 0} 项`,
      },
      {
        field: 'consumeTotal',
        title: '推算消耗合计',
        width: 120,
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
        field: 'remark',
        title: '备注',
        minWidth: 160,
        showOverflow: 'tooltip',
      },
      { field: 'no', title: '盘点单号', minWidth: 165 },
      {
        field: 'warehouseName',
        title: '现场仓',
        minWidth: 130,
        showOverflow: 'tooltip',
      },
      {
        field: 'projectName',
        title: '项目',
        minWidth: 150,
        showOverflow: 'tooltip',
      },
      {
        field: 'createTime',
        title: '创建时间',
        minWidth: 155,
        formatter: 'formatDate',
      },
      {
        title: '操作',
        width: 100,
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
        title: '账面结存',
        minWidth: 110,
        align: 'right',
        formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
      },
      {
        field: 'actualRemainCount',
        title: '实盘余量',
        minWidth: 110,
        align: 'right',
        formatter: ({ cellValue }) =>
          erpCountInputFormatter(cellValue) || '0.0',
      },
      {
        field: 'consumeCount',
        title: '推算消耗',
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
      <!-- 主表：物料盘点登记 -->
      <div
        class="shrink-0"
        :style="{
          height: `${masterHeight}px`,
          maxHeight: 'calc(100% - 200px)',
          minHeight: '220px',
        }"
      >
        <Grid table-title="物料盘点登记">
          <template #toolbar-tools>
            <TableAction
              :actions="[
                {
                  label: '新增盘点登记',
                  type: 'primary',
                  icon: ACTION_ICON.ADD,
                  auth: ['erp:stock:aux-consume'],
                  onClick: handleCreate,
                },
              ]"
            />
          </template>
          <template #actions="{ row }">
            <TableAction
              :actions="[
                {
                  label: '撤回删除',
                  type: 'link',
                  danger: true,
                  auth: ['erp:stock:aux-consume-void'],
                  popConfirm: {
                    title: `确认撤回删除盘点单 ${row.no} 吗？对应 B 料库存批次将回补并删除该记录。`,
                    confirm: handleWithdrawDelete.bind(null, row),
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
      <div
        class="flex min-h-0 flex-1 flex-col overflow-hidden rounded border border-border bg-card p-2"
      >
        <div class="mb-2 text-sm font-medium text-foreground">
          <template v-if="selectedDoc">
            盘点明细 - {{ selectedDoc.no }}（{{
              getOpTypeLabel(selectedDoc.opType)
            }}）
          </template>
          <span v-else class="text-muted-foreground">
            请选择一条物料盘点登记查看明细
          </span>
        </div>
        <div class="min-h-0 flex-1">
          <ItemGrid />
        </div>
      </div>
    </div>
  </Page>
</template>
