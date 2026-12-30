<script lang="ts" setup>
import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpStockLedgerApi } from '#/api/erp/stock/ledger';

import { computed, nextTick, onMounted, ref, watch } from 'vue';

import { Page } from '@vben/common-ui';
import { DICT_TYPE } from '@vben/constants';
import {
  erpCountInputFormatter,
  erpNumberFormatter,
  erpPriceInputFormatter,
} from '@vben/utils';

import { Tabs } from 'ant-design-vue';

import { createNumericColumnOptions, useVbenVxeGrid } from '#/adapter/vxe-table';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import {
  getProjectStockPage,
  getStockBatch,
  getStockBatchPage,
  getStockRecordPage,
  getStockSummary,
} from '#/api/erp/stock/ledger';
import { getWarehouseSimpleList } from '#/api/erp/stock/warehouse';
import { toDateString } from '#/views/erp/construction/shared/date';
import { useResizablePane } from '#/views/erp/construction/shared/use-resizable-pane';

interface Props {
  ownerType: 'A' | 'B';
  title: string;
}

const props = defineProps<Props>();

interface BatchRow {
  arrivalDate?: string;
  batchNo?: string;
  id: string;
  inCount?: number;
  remainCount?: number;
  sourceNo?: string;
  truckNo?: string;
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

const {
  paneHeight: masterHeight,
  setSplitContainer,
  handleDividerPointerDown,
} = useResizablePane({
  storageKey: `erp:${props.ownerType === 'A' ? 'owner' : 'material'}-stock:master-height`,
  defaultRatio: 0.45,
  minHeight: 220,
  bottomMinHeight: 220,
});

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

/** 搜索表单（仅保留只读台账检索字段） */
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
      fieldName: 'keyword',
      label: '关键字',
      component: 'Input',
      componentProps: {
        placeholder: '编码 / 名称 / 规格',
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

/** 主表只读列（按 A 料甲供 / B 料自购分离列结构） */
function useGridColumns(): VxeTableGridOptions['columns'] {
  const baseCols: NonNullable<VxeTableGridOptions['columns']> = [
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
      field: 'itemSource',
      title: '物料来源',
      minWidth: 140,
      formatter: ({ row }) => getSourceLabel(row),
    },
    {
      field: 'itemCode',
      title: '编码',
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
  ];

  if (props.ownerType === 'A') {
    return [
      ...baseCols,
      {
        field: 'contractQuantity',
        title: '合同清单量',
        minWidth: 110,
        ...createNumericColumnOptions(),
        formatter: ({ row }) =>
          row.itemSource === 'PRICING' || row.materialSource === 'CONTRACT'
            ? erpCountInputFormatter(row.contractQuantity) || '-'
            : '-',
      },
      {
        field: 'totalInCount',
        title: '累计到场',
        minWidth: 110,
        ...createNumericColumnOptions(),
        formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
      },
      {
        field: 'totalReturnCount',
        title: '已退回',
        minWidth: 110,
        ...createNumericColumnOptions(),
        formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
      },
      {
        field: 'totalConsumeCount',
        title: '累计消耗',
        minWidth: 110,
        ...createNumericColumnOptions(),
        formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
      },
      {
        field: 'count',
        title: '当前结存',
        minWidth: 110,
        ...createNumericColumnOptions(),
        formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
      },
    ];
  }

  return [
    ...baseCols,
    {
      field: 'totalInCount',
      title: '累计入库',
      minWidth: 110,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
    },
    {
      field: 'totalReturnCount',
      title: '累计退货',
      minWidth: 110,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
    },
    {
      field: 'totalConsumeCount',
      title: '累计消耗',
      minWidth: 110,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
    },
    {
      field: 'count',
      title: '当前结存',
      minWidth: 110,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
    },
    {
      field: 'valuationAmount',
      title: '结存估值（元）',
      minWidth: 120,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => erpPriceInputFormatter(cellValue) || '-',
    },
  ];
}

function buildBatchColumns(): VxeTableGridOptions['columns'] {
  const cols: NonNullable<VxeTableGridOptions['columns']> = [
    { field: 'batchNo', title: '批次号', minWidth: 160 },
    {
      field: 'arrivalDate',
      title: '到场日',
      width: 110,
      formatter: ({ cellValue }) => toDateString(cellValue) || '-',
    },
    { field: 'truckNo', title: '车号', minWidth: 100 },
    { field: 'sourceNo', title: '来源单号', minWidth: 160 },
    {
      field: 'inCount',
      title: '入库数量',
      minWidth: 110,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
    },
    {
      field: 'remainCount',
      title: '当前剩余',
      minWidth: 110,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
    },
  ];
  if (props.ownerType === 'B') {
    cols.push(
      {
        field: 'unitCostTaxIncl',
        title: '含税单价（元）',
        minWidth: 110,
        ...createNumericColumnOptions(),
        formatter: ({ cellValue }) =>
          cellValue === undefined ? '-' : erpPriceInputFormatter(cellValue),
      },
      {
        field: 'valuation',
        title: '剩余估值（元）',
        minWidth: 120,
        ...createNumericColumnOptions(),
        formatter: ({ cellValue }) =>
          cellValue === undefined ? '-' : erpPriceInputFormatter(cellValue),
      },
    );
  }
  return cols;
}

function buildRecordColumns(): VxeTableGridOptions['columns'] {
  const cols: NonNullable<VxeTableGridOptions['columns']> = [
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
      ...createNumericColumnOptions({ positiveColor: true }),
      formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
    },
    {
      field: 'totalCount',
      title: '变动后结存',
      minWidth: 110,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
    },
  ];
  if (props.ownerType === 'B') {
    cols.push(
      {
        field: 'unitCostTaxIncl',
        title: '含税单价（元）',
        minWidth: 110,
        ...createNumericColumnOptions(),
        formatter: ({ cellValue }) => erpPriceInputFormatter(cellValue) || '-',
      },
      {
        field: 'amountTaxIncl',
        title: '成本额（元）',
        minWidth: 120,
        ...createNumericColumnOptions(),
        formatter: ({ cellValue }) => erpPriceInputFormatter(cellValue) || '-',
      },
    );
  }
  cols.push({
    field: 'postingVersion',
    title: '版本',
    width: 80,
  });
  return cols;
}

async function loadDetails(row?: ErpStockLedgerApi.ProjectStock) {
  selectedStock.value = row;
  const effectiveItemId = row?.itemId ?? row?.boqItemId;
  if (!row?.projectId || !row.warehouseId || !effectiveItemId) {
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
      ownerType: props.ownerType,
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
      ownerType: props.ownerType,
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
          (!row.itemSource ||
            !item.itemSource ||
            item.itemSource === row.itemSource),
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
          props.ownerType === 'A' ? undefined : item.unitCostTaxIncl,
        valuation:
          props.ownerType === 'A'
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
            ownerType: props.ownerType,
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
    columns: buildBatchColumns(),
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
    columns: buildRecordColumns(),
    border: true,
    data: [],
    height: 'auto',
    minHeight: 0,
    pagerConfig: { enabled: false },
    rowConfig: { keyField: 'id', isHover: true },
  },
});

const summaryCards = computed(() =>
  props.ownerType === 'A'
    ? [
        {
          label: '甲供在库品种数',
          value: summary.value.aMaterialCount ?? 0,
        },
        {
          label: '管理口径',
          value: '只记数量（由每日计量与甲供退回驱动）',
        },
      ]
    : [
        {
          label: '物料在库品种数',
          value: summary.value.bMaterialCount ?? 0,
        },
        {
          label: '结存估值（元）',
          value: erpNumberFormatter(summary.value.bValuationAmount ?? 0, 2),
        },
      ],
);
</script>

<template>
  <Page auto-content-height>
    <div class="flex h-full min-h-0 flex-col gap-2">
      <!-- 顶部只读汇总卡片 -->
      <div class="grid shrink-0 grid-cols-2 gap-3">
        <div
          v-for="card in summaryCards"
          :key="card.label"
          class="rounded-lg border border-border bg-card px-4 py-3"
        >
          <div class="text-xs text-muted-foreground">{{ card.label }}</div>
          <div class="mt-1 text-lg font-semibold text-foreground tabular-nums">
            {{ card.value }}
          </div>
        </div>
      </div>

      <!-- 主子表可拖拽分栏区 -->
      <div :ref="setSplitContainer" class="flex min-h-0 flex-1 flex-col">
        <div
          class="shrink-0"
          :style="{
            height: `${masterHeight}px`,
            maxHeight: 'calc(100% - 220px)',
            minHeight: '220px',
          }"
        >
          <Grid :table-title="title" />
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

        <!-- 子表：批次结存与库存流水 -->
        <div
          class="stock-detail-tabs flex min-h-0 flex-1 flex-col overflow-hidden rounded border border-border bg-card p-2"
        >
          <div class="mb-2 flex shrink-0 items-center justify-between">
            <div class="text-sm font-medium">
              <template v-if="selectedStock">
                {{ selectedStock.itemCode }} {{ selectedStock.itemName }}
              </template>
              <span v-else class="text-muted-foreground">
                请选择一条库存记录查看批次与流水
              </span>
            </div>
            <label
              class="flex items-center gap-1 text-xs text-muted-foreground"
            >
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
.stock-detail-tabs :deep(.ant-tabs) {
  display: flex;
  flex-direction: column;
}

.stock-detail-tabs :deep(.ant-tabs-nav) {
  margin-bottom: 8px;
}

.stock-detail-tabs :deep(.ant-tabs-content-holder) {
  display: flex;
  flex: 1;
  min-height: 0;
}

.stock-detail-tabs :deep(.ant-tabs-content) {
  flex: 1;
  min-height: 0;
}

.stock-detail-tabs :deep(.ant-tabs-tabpane) {
  height: 100%;
}
</style>
