<script lang="ts" setup>
import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpStockLedgerApi } from '#/api/erp/stock/ledger';

import { computed, nextTick, onMounted, ref, watch } from 'vue';

import { Page, useVbenModal } from '@vben/common-ui';
import { DICT_TYPE } from '@vben/constants';
import { getDictOptions } from '@vben/hooks';
import { erpCountInputFormatter } from '@vben/utils';

import { message, Tabs } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import {
  getProjectStockPage,
  getStockBatch,
  getStockBatchPage,
  getStockRecordPage,
  getStockSummary,
} from '#/api/erp/stock/ledger';
import { getWarehouseSimpleList } from '#/api/erp/stock/warehouse';
import { useResizablePane } from '#/views/erp/construction/shared/use-resizable-pane';

import AuxConsumeModal from './modules/aux-consume-modal.vue';
import AuxConsumeRecordsModal from './modules/aux-consume-records-modal.vue';

/** ERP 项目库存（主子表台账 + B 料辅材核销） */
defineOptions({ name: 'ErpStockProjectStock' });

const ITEM_SOURCE_OPTIONS = [
  { label: '计价清单', value: 'PRICING' },
  { label: '物料清单', value: 'CATALOG' },
  { label: '历史BOQ', value: 'BOQ_LEGACY' },
];

interface BatchRow {
  id: string;
  batchNo?: string;
  arrivalDate?: string;
  truckNo?: string;
  sourceNo?: string;
  inCount?: number;
  remainCount?: number;
  unitCostTaxIncl?: number;
  valuation?: number;
}

const projectNames = ref<Record<number, string>>({});
const warehouseNames = ref<Record<number, string>>({});
const selectedStock = ref<ErpStockLedgerApi.ProjectStock>();
const summary = ref<ErpStockLedgerApi.StockSummary>({});
const activeDetailTab = ref('batches');
const batchOnlyPositive = ref(true);
const allBatchRows = ref<BatchRow[]>([]);
const recordRows = ref<ErpStockLedgerApi.StockRecord[]>([]);

/** 主表高度（可拖拽调整），默认约占可视区 42% */
const {
  paneHeight: masterHeight,
  setSplitContainer,
  handleDividerPointerDown,
} = useResizablePane({
  storageKey: 'erp:project-stock:master-height',
  defaultRatio: 0.42,
  minHeight: 220,
  bottomMinHeight: 220,
});

const [AuxConsumeFormModal, auxConsumeModalApi] = useVbenModal({
  connectedComponent: AuxConsumeModal,
  destroyOnClose: true,
});

const [AuxConsumeRecords, auxConsumeRecordsApi] = useVbenModal({
  connectedComponent: AuxConsumeRecordsModal,
  destroyOnClose: true,
});

/** 当前勾选的 B 料结存行 */
const selectedRows = ref<ErpStockLedgerApi.ProjectStock[]>([]);

onMounted(async () => {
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

function getSourceLabel(row: ErpStockLedgerApi.ProjectStock) {
  if (row.itemSource === 'PRICING') {
    if (row.scopeType === 'CONTRACT_OUT') {
      return '计价清单 · 合同外';
    }
    if (row.scopeType === 'CONTRACT_IN') {
      return '计价清单 · 合同内';
    }
    return '计价清单';
  }
  if (row.itemSource === 'CATALOG') {
    return row.supplierName ? `物料清单 · ${row.supplierName}` : '物料清单';
  }
  if (row.materialSource === 'CONTRACT') {
    return '合同清单';
  }
  if (row.materialSource === 'PURCHASE') {
    return '物料清单';
  }
  if (row.materialSource === 'OWNER_EXTRA') {
    return '合同外甲供';
  }
  return '-';
}

/** 搜索表单 */
function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'projectId',
      label: '项目',
      component: 'ApiSelect',
      componentProps: {
        placeholder: '请选择项目',
        allowClear: true,
        showSearch: true,
        api: getProjectSimpleList,
        labelField: 'name',
        valueField: 'id',
      },
    },
    {
      fieldName: 'warehouseId',
      label: '现场仓',
      component: 'ApiSelect',
      componentProps: {
        placeholder: '请选择现场仓',
        allowClear: true,
        showSearch: true,
        api: getWarehouseSimpleList,
        labelField: 'name',
        valueField: 'id',
      },
    },
    {
      fieldName: 'ownerType',
      label: '货主',
      component: 'Select',
      componentProps: {
        options: getDictOptions(DICT_TYPE.ERP_STOCK_OWNER_TYPE, 'string'),
        placeholder: '请选择货主',
        allowClear: true,
      },
    },
    {
      fieldName: 'itemSource',
      label: '物料来源',
      component: 'Select',
      componentProps: {
        options: ITEM_SOURCE_OPTIONS,
        placeholder: '请选择物料来源',
        allowClear: true,
      },
    },
    {
      fieldName: 'keyword',
      label: '关键字',
      component: 'Input',
      componentProps: {
        placeholder: '材料编码 / 名称 / 规格',
        allowClear: true,
      },
    },
    {
      fieldName: 'onlyPositive',
      label: '仅看有结存',
      component: 'Switch',
      defaultValue: true,
    },
  ];
}

/** 主表字段 */
function useGridColumns(): VxeTableGridOptions['columns'] {
  return [
    {
      type: 'checkbox',
      width: 50,
      fixed: 'left',
    },
    {
      field: 'projectName',
      title: '项目',
      minWidth: 150,
      formatter: ({ row }) =>
        row.projectName || projectNames.value[row.projectId] || '-',
    },
    {
      field: 'warehouseName',
      title: '现场仓',
      minWidth: 120,
      formatter: ({ row }) =>
        row.warehouseName || warehouseNames.value[row.warehouseId] || '-',
    },
    {
      field: 'ownerType',
      title: '货主',
      width: 90,
      cellRender: {
        name: 'CellDict',
        props: { type: DICT_TYPE.ERP_STOCK_OWNER_TYPE },
      },
    },
    {
      field: 'itemSource',
      title: '物料来源',
      minWidth: 140,
      formatter: ({ row }) => getSourceLabel(row),
    },
    {
      field: 'itemCode',
      title: '材料编码',
      minWidth: 120,
    },
    {
      field: 'itemName',
      title: '材料名称',
      minWidth: 180,
    },
    {
      field: 'spec',
      title: '规格型号',
      minWidth: 140,
    },
    {
      field: 'unit',
      title: '单位',
      width: 80,
    },
    {
      field: 'contractQuantity',
      title: '合同清单量',
      minWidth: 110,
      formatter: ({ row }) =>
        row.itemSource === 'PRICING' || row.materialSource === 'CONTRACT'
          ? erpCountInputFormatter(row.contractQuantity) || '-'
          : '-',
    },
    {
      field: 'totalInCount',
      title: '累计入库',
      minWidth: 110,
      formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
    },
    {
      field: 'totalReturnCount',
      title: '累计退货/退甲',
      minWidth: 120,
      formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
    },
    {
      field: 'totalConsumeCount',
      title: '累计消耗',
      minWidth: 110,
      formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
    },
    {
      field: 'count',
      title: '当前结存',
      minWidth: 110,
      formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
    },
    {
      field: 'valuationAmount',
      title: '结存估值',
      minWidth: 120,
      formatter: ({ row }) =>
        row.ownerType === 'A'
          ? '-'
          : erpCountInputFormatter(row.valuationAmount) || '-',
    },
    {
      title: '操作',
      width: 160,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 加载主表选中行的批次与流水 */
async function loadDetails(row?: ErpStockLedgerApi.ProjectStock) {
  selectedStock.value = row;
  const effectiveItemId = row?.itemId ?? row?.boqItemId;
  if (!row?.projectId || !row.warehouseId || !effectiveItemId || !row.ownerType) {
    allBatchRows.value = [];
    recordRows.value = [];
    await batchGridApi.grid?.reloadData([]);
    await recordGridApi.grid?.reloadData([]);
    return;
  }
  const [batchPage, recordPage] = await Promise.all([
    getStockBatchPage({
      pageNo: 1,
      pageSize: 50,
      itemSource: row.itemSource,
      itemId: effectiveItemId,
      boqItemId: row.boqItemId,
      fifoOrder: true,
      ownerType: row.ownerType,
      projectId: row.projectId,
      status: 20,
      warehouseId: row.warehouseId,
    }),
    getStockRecordPage({
      pageNo: 1,
      pageSize: 100,
      itemSource: row.itemSource,
      itemId: effectiveItemId,
      boqItemId: row.boqItemId,
      ownerType: row.ownerType,
      projectId: row.projectId,
      warehouseId: row.warehouseId,
    }),
  ]);
  const batchDetails = await Promise.all(
    (batchPage.list || [])
      .filter((batch) => batch.id)
      .map((batch) =>
        Array.isArray(batch.items)
          ? Promise.resolve(batch)
          : getStockBatch(batch.id as number),
      ),
  );
  allBatchRows.value = batchDetails.flatMap((batch) =>
    (batch.items || [])
      .filter(
        (item) =>
          (item.itemId ?? item.boqItemId) === effectiveItemId &&
          (!row.itemSource || !item.itemSource || item.itemSource === row.itemSource),
      )
      .map((item) => ({
        id: `${batch.id}-${item.id}`,
        arrivalDate: batch.arrivalDate,
        batchNo: batch.batchNo,
        inCount: item.inCount,
        remainCount: item.remainCount,
        sourceNo: batch.sourceNo,
        truckNo: batch.truckNo,
        unitCostTaxIncl:
          row.ownerType === 'A' ? undefined : item.unitCostTaxIncl,
        valuation:
          row.ownerType === 'A'
            ? undefined
            : (item.remainCount || 0) * (item.unitCostTaxIncl || 0),
      })),
  );
  recordRows.value = recordPage.list || [];
  applyBatchFilter();
  await recordGridApi.grid?.reloadData(recordRows.value);
}

watch(activeDetailTab, async (tab) => {
  await nextTick();
  if (tab === 'records') {
    await recordGridApi.grid?.reloadData(recordRows.value);
    await recordGridApi.grid?.recalculate?.(true);
  } else {
    applyBatchFilter();
    await batchGridApi.grid?.recalculate?.(true);
  }
});

function applyBatchFilter() {
  const rows = batchOnlyPositive.value
    ? allBatchRows.value.filter((row) => (row.remainCount || 0) > 0)
    : allBatchRows.value;
  void batchGridApi.grid?.reloadData(rows);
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
          const params = {
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...formValues,
          };
          const [result, summaryResult] = await Promise.all([
            getProjectStockPage(params),
            getStockSummary(params),
          ]);
          summary.value = summaryResult;
          return result;
        },
      },
    },
    checkboxConfig: {
      highlight: true,
      checkMethod: ({ row }: { row: ErpStockLedgerApi.ProjectStock }) =>
        row.ownerType === 'B' && Number(row.count ?? 0) > 0,
    },
    rowConfig: {
      keyField: 'id',
      isCurrent: true,
      isHover: true,
    },
    toolbarConfig: {
      refresh: true,
      search: true,
    },
  } as VxeTableGridOptions<ErpStockLedgerApi.ProjectStock>,
  gridEvents: {
    checkboxAll: ({
      records,
    }: {
      records: ErpStockLedgerApi.ProjectStock[];
    }) => {
      selectedRows.value = records;
    },
    checkboxChange: ({
      records,
    }: {
      records: ErpStockLedgerApi.ProjectStock[];
    }) => {
      selectedRows.value = records;
    },
    cellClick: ({ row }: { row: ErpStockLedgerApi.ProjectStock }) => {
      void loadDetails(row);
    },
    dataChange: ({
      visibleData,
    }: {
      visibleData?: ErpStockLedgerApi.ProjectStock[];
    }) => {
      const rows = visibleData ?? [];
      const selectedId = selectedStock.value?.id;
      const currentRow = selectedId
        ? rows.find((row) => row.id === selectedId)
        : undefined;
      if (currentRow) {
        selectedStock.value = currentRow;
        return;
      }
      const firstRow = rows[0];
      if (!firstRow?.id) {
        void loadDetails(undefined);
        return;
      }
      gridApi.grid?.setCurrentRow?.(firstRow);
      void loadDetails(firstRow);
    },
  },
});

const [BatchGrid, batchGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: [
      { field: 'batchNo', title: '批次号', minWidth: 160 },
      { field: 'arrivalDate', title: '到场日', width: 110 },
      { field: 'truckNo', title: '车号', minWidth: 100 },
      { field: 'sourceNo', title: '来源单号', minWidth: 160 },
      {
        field: 'inCount',
        title: '入库数量',
        minWidth: 110,
        formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
      },
      {
        field: 'remainCount',
        title: '当前剩余',
        minWidth: 110,
        formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
      },
      {
        field: 'unitCostTaxIncl',
        title: '含税单价',
        minWidth: 110,
        formatter: ({ cellValue }) =>
          cellValue === undefined ? '-' : erpCountInputFormatter(cellValue),
      },
      {
        field: 'valuation',
        title: '剩余估值',
        minWidth: 120,
        formatter: ({ cellValue }) =>
          cellValue === undefined ? '-' : erpCountInputFormatter(cellValue),
      },
    ] as VxeTableGridOptions['columns'],
    border: true,
    data: [],
    height: 'auto',
    minHeight: 0,
    pagerConfig: { enabled: false },
    rowConfig: { keyField: 'id', isHover: true },
  },
});

const [RecordGrid, recordGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: [
      {
        field: 'bizTime',
        title: '业务时间',
        minWidth: 160,
        formatter: 'formatDate',
      },
      {
        field: 'bizType',
        title: '业务类型',
        width: 140,
        cellRender: {
          name: 'CellDict',
          props: { type: DICT_TYPE.ERP_STOCK_BIZ_TYPE },
        },
      },
      { field: 'batchNo', title: '批次号', minWidth: 150 },
      { field: 'bizNo', title: '来源单号', minWidth: 160 },
      {
        field: 'count',
        title: '变动数量',
        minWidth: 110,
        cellClassName: ({ row }: { row: ErpStockLedgerApi.StockRecord }) =>
          Number(row.count) < 0 ? 'text-red-500' : 'text-green-600',
        formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
      },
      {
        field: 'totalCount',
        title: '变动后结存',
        minWidth: 110,
        formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
      },
      {
        field: 'unitCostTaxIncl',
        title: '含税单价',
        minWidth: 110,
        formatter: ({ cellValue }) =>
          selectedStock.value?.ownerType === 'A'
            ? '-'
            : erpCountInputFormatter(cellValue) || '-',
      },
      {
        field: 'amountTaxIncl',
        title: '成本额',
        minWidth: 120,
        formatter: ({ cellValue }) =>
          selectedStock.value?.ownerType === 'A'
            ? '-'
            : erpCountInputFormatter(cellValue) || '-',
      },
      {
        field: 'postingVersion',
        title: '版本',
        width: 80,
      },
    ] as VxeTableGridOptions['columns'],
    border: true,
    data: [],
    height: 'auto',
    minHeight: 0,
    pagerConfig: { enabled: false },
    rowConfig: { keyField: 'id', isHover: true },
  },
});

/** 打开辅材核销弹窗 */
function handleAuxConsume(
  row?: ErpStockLedgerApi.ProjectStock,
  opType?: string,
) {
  auxConsumeModalApi
    .setData({
      catalogId: row?.itemId ?? row?.boqItemId,
      itemId: row?.itemId ?? row?.boqItemId,
      boqItemId: row?.boqItemId,
      itemName: row?.itemName,
      opType,
      projectId: row?.projectId,
      unit: row?.unit,
      warehouseId: row?.warehouseId,
    })
    .open();
}

/** 批量标记用完 / 实盘余量核销（所选行必须同一项目、同一现场仓） */
function handleBatchAuxConsume(opType: 'MARK_EMPTY' | 'PHYSICAL_ADJUST') {
  if (selectedRows.value.length === 0) {
    return;
  }
  const first = selectedRows.value[0];
  const mixed = selectedRows.value.some(
    (row) =>
      row.projectId !== first?.projectId ||
      row.warehouseId !== first?.warehouseId,
  );
  if (mixed) {
    message.warning('请选择同一项目、同一现场仓的 B 料结存行');
    return;
  }
  auxConsumeModalApi
    .setData({
      items: selectedRows.value.map((row) => ({
        catalogId: row.itemId ?? row.boqItemId,
        itemId: row.itemId ?? row.boqItemId,
        boqItemId: row.boqItemId,
        itemName: row.itemName,
        unit: row.unit,
      })),
      opType,
      projectId: first?.projectId,
      warehouseId: first?.warehouseId,
    })
    .open();
}

/** 核销成功后刷新主表与子表 */
function handleAuxConsumeSuccess() {
  gridApi.query();
  selectedRows.value = [];
  if (selectedStock.value) {
    void loadDetails(selectedStock.value);
  }
}

const summaryCards = computed(() => [
  {
    label: 'A 料在库品种数',
    value: summary.value.aMaterialCount ?? 0,
  },
  {
    label: 'B 料在库品种数',
    value: summary.value.bMaterialCount ?? 0,
  },
  {
    label: 'B 料结存估值（元）',
    value: erpCountInputFormatter(summary.value.bValuationAmount) || '0',
  },
]);
</script>

<template>
  <Page auto-content-height>
    <AuxConsumeFormModal @success="handleAuxConsumeSuccess" />
    <AuxConsumeRecords @success="handleAuxConsumeSuccess" />
    <div class="flex h-full min-h-0 flex-col gap-2">
      <!-- 顶部汇总卡片 -->
      <div class="grid shrink-0 grid-cols-3 gap-3">
        <div
          v-for="card in summaryCards"
          :key="card.label"
          class="rounded border border-border bg-card p-3"
        >
          <div class="text-xs text-muted-foreground">{{ card.label }}</div>
          <div class="mt-1 text-xl font-semibold">{{ card.value }}</div>
        </div>
      </div>

      <!-- 主子表可拖拽分栏区 -->
      <div :ref="setSplitContainer" class="flex min-h-0 flex-1 flex-col">
        <!-- 主表：项目库存，高度可拖拽调整 -->
        <div
          class="shrink-0"
          :style="{
            height: `${masterHeight}px`,
            maxHeight: 'calc(100% - 220px)',
            minHeight: '220px',
          }"
        >
          <Grid table-title="项目库存">
            <template #toolbar-tools>
              <TableAction
                :actions="[
                  {
                    label: '批量标记用完',
                    type: 'primary',
                    icon: ACTION_ICON.ADD,
                    auth: ['erp:stock:aux-consume'],
                    disabled: selectedRows.length === 0,
                    onClick: handleBatchAuxConsume.bind(null, 'MARK_EMPTY'),
                  },
                  {
                    label: '实盘余量核销',
                    type: 'primary',
                    auth: ['erp:stock:aux-consume'],
                    disabled: selectedRows.length === 0,
                    onClick: handleBatchAuxConsume.bind(
                      null,
                      'PHYSICAL_ADJUST',
                    ),
                  },
                  {
                    label: '辅材核销记录',
                    type: 'primary',
                    auth: ['erp:stock:query'],
                    onClick: () => auxConsumeRecordsApi.open(),
                  },
                ]"
              />
            </template>
            <template #actions="{ row }">
              <TableAction
                v-if="row.ownerType === 'B' && Number(row.count ?? 0) > 0"
                :actions="[
                  {
                    label: '标记用完',
                    type: 'link',
                    auth: ['erp:stock:aux-consume'],
                    onClick: handleAuxConsume.bind(null, row, 'MARK_EMPTY'),
                  },
                  {
                    label: '实盘调整',
                    type: 'link',
                    auth: ['erp:stock:aux-consume'],
                    onClick: handleAuxConsume.bind(
                      null,
                      row,
                      'PHYSICAL_ADJUST',
                    ),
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

        <!-- 子表：批次结存与库存流水 -->
        <div
          class="project-stock-detail-tabs flex min-h-0 flex-1 flex-col overflow-hidden rounded border border-border bg-card p-2"
        >
          <div class="mb-2 flex shrink-0 items-center justify-between">
            <div class="text-sm font-medium">
              <template v-if="selectedStock">
                {{ selectedStock.itemCode }} {{ selectedStock.itemName }}
                <span class="text-muted-foreground">
                  （{{ selectedStock.ownerType === 'A' ? '甲供' : '乙自购' }}）
                </span>
              </template>
              <span v-else class="text-muted-foreground">
                请选择一条库存记录查看批次与流水
              </span>
            </div>
            <label class="flex items-center gap-1 text-xs text-muted-foreground">
              <input
                v-model="batchOnlyPositive"
                type="checkbox"
                @change="applyBatchFilter"
              />
              批次仅看剩余 &gt; 0
            </label>
          </div>
          <Tabs
            v-model:active-key="activeDetailTab"
            class="min-h-0 flex-1"
            size="small"
          >
            <Tabs.TabPane key="batches" tab="批次结存">
              <BatchGrid table-title="批次结存" />
            </Tabs.TabPane>
            <Tabs.TabPane key="records" tab="库存流水" force-render>
              <RecordGrid table-title="库存流水" />
            </Tabs.TabPane>
          </Tabs>
        </div>
      </div>
    </div>
  </Page>
</template>

<style scoped>
.project-stock-detail-tabs :deep(.ant-tabs) {
  display: flex;
  flex-direction: column;
}

.project-stock-detail-tabs :deep(.ant-tabs-nav) {
  margin-bottom: 8px;
}

.project-stock-detail-tabs :deep(.ant-tabs-content-holder) {
  display: flex;
  flex: 1;
  min-height: 0;
}

.project-stock-detail-tabs :deep(.ant-tabs-content) {
  flex: 1;
  min-height: 0;
}

.project-stock-detail-tabs :deep(.ant-tabs-tabpane) {
  height: 100%;
}
</style>
