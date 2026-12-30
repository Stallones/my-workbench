<script lang="ts" setup>
import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpStockLedgerApi } from '#/api/erp/stock/ledger';

import type { OwnerMovementCategory } from './stock-ledger-records';

import { computed, nextTick, onMounted, ref, watch } from 'vue';
import { useRouter } from 'vue-router';

import { useAccess } from '@vben/access';
import { Page } from '@vben/common-ui';
import { DICT_TYPE } from '@vben/constants';
import {
  erpCountInputFormatter,
  erpNumberFormatter,
  erpPriceInputFormatter,
} from '@vben/utils';

import { Button, Tabs } from 'ant-design-vue';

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

import {
  buildMaterialRecordRows,
  buildOwnerMovementRows,
  countOwnerMovementByCategory,
  resolveStockSourceRoute,
} from './stock-ledger-records';

interface Props {
  ownerType: 'A' | 'B';
  title: string;
}

const props = defineProps<Props>();
const router = useRouter();
const { hasAccessByCodes } = useAccess();

interface BatchRow {
  arrivalDate?: string;
  batchNo?: string;
  id: string;
  inCount?: number;
  remainCount?: number;
  sourceNo?: string;
  sourceType?: string;
  unitCostTaxIncl?: number;
  valuation?: number;
}

const OWNER_CATEGORY_OPTIONS: Array<{
  label: string;
  value: OwnerMovementCategory;
}> = [
  { value: 'ALL', label: '全部' },
  { value: 'IN', label: '到货入库' },
  { value: 'CONSUME', label: '计量消耗' },
  { value: 'RETURN', label: '甲供退回' },
];

const projectNames = ref<Record<number, string>>({});
const warehouseNames = ref<Record<number, string>>({});
const selectedStock = ref<ErpStockLedgerApi.ProjectStock>();
const summary = ref<ErpStockLedgerApi.StockSummary>({});
const activeDetailTab = ref('batches');
const batchOnlyPositive = ref(true);
const showCancelledRecords = ref(false);
const ownerCategory = ref<OwnerMovementCategory>('ALL');
const allBatchRows = ref<BatchRow[]>([]);
const rawRecordRows = ref<ErpStockLedgerApi.StockRecord[]>([]);

let detailRequestSeq = 0;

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

const ownerCategoryCounts = computed(() =>
  countOwnerMovementByCategory(rawRecordRows.value, showCancelledRecords.value),
);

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

function handleNavigateSource(sourceType?: string, bizType?: number) {
  const target = resolveStockSourceRoute(sourceType, bizType);
  if (target) {
    void router.push(target);
  }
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
  const leadCols: NonNullable<VxeTableGridOptions['columns']> = [
    {
      field: 'itemName',
      title: '材料名称',
      minWidth: 170,
    },
    {
      field: 'spec',
      title: '规格型号',
      minWidth: 130,
      showOverflow: 'tooltip',
    },
    {
      field: 'unit',
      title: '单位',
      width: 72,
    },
    {
      field: 'count',
      title: '当前结存',
      minWidth: 105,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
    },
  ];

  const tailCols: NonNullable<VxeTableGridOptions['columns']> = [
    {
      field: 'itemCode',
      title: '编码',
      minWidth: 140,
    },
    {
      field: 'itemSource',
      title: '物料来源',
      minWidth: props.ownerType === 'A' ? 140 : 150,
      showOverflow: 'tooltip',
      formatter: ({ row }) => getSourceLabel(row),
    },
    {
      field: 'warehouseName',
      title: '现场仓',
      minWidth: 130,
      showOverflow: 'tooltip',
      formatter: ({ row }) =>
        row.warehouseName || warehouseNames.value[row.warehouseId] || '-',
    },
    {
      field: 'projectName',
      title: '项目',
      minWidth: 140,
      showOverflow: 'tooltip',
      formatter: ({ row }) =>
        row.projectName || projectNames.value[row.projectId] || '-',
    },
  ];

  if (props.ownerType === 'A') {
    return [
      ...leadCols,
      {
        field: 'contractQuantity',
        title: '合同清单量',
        minWidth: 105,
        ...createNumericColumnOptions(),
        formatter: ({ row }) =>
          row.itemSource === 'PRICING' || row.materialSource === 'CONTRACT'
            ? erpCountInputFormatter(row.contractQuantity) || '-'
            : '-',
      },
      {
        field: 'totalInCount',
        title: '累计到场',
        minWidth: 100,
        ...createNumericColumnOptions(),
        formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
      },
      {
        field: 'totalConsumeCount',
        title: '累计消耗',
        minWidth: 100,
        ...createNumericColumnOptions(),
        formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
      },
      {
        field: 'totalReturnCount',
        title: '已退回',
        minWidth: 100,
        ...createNumericColumnOptions(),
        formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
      },
      ...tailCols,
    ];
  }

  return [
    ...leadCols,
    {
      field: 'valuationAmount',
      title: '结存估值（元）',
      minWidth: 120,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => erpPriceInputFormatter(cellValue) || '-',
    },
    {
      field: 'totalInCount',
      title: '累计入库',
      minWidth: 100,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
    },
    {
      field: 'totalConsumeCount',
      title: '累计消耗',
      minWidth: 100,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
    },
    {
      field: 'totalReturnCount',
      title: '累计退货',
      minWidth: 100,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
    },
    ...tailCols,
  ];
}

function buildBatchColumns(): VxeTableGridOptions['columns'] {
  return [
    {
      field: 'arrivalDate',
      title: '到场日',
      width: 110,
      formatter: ({ cellValue }) => toDateString(cellValue) || '-',
    },
    {
      field: 'inCount',
      title: '入库数量',
      minWidth: 105,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
    },
    {
      field: 'remainCount',
      title: '当前剩余',
      minWidth: 105,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
    },
    {
      field: 'unitCostTaxIncl',
      title: '含税单价（元）',
      minWidth: 115,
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
    {
      field: 'sourceNo',
      title: '来源单号',
      minWidth: 165,
      slots: { default: 'batchSourceNo' },
    },
    { field: 'batchNo', title: '批次号', minWidth: 150 },
  ];
}

function buildRecordColumns(): VxeTableGridOptions['columns'] {
  if (props.ownerType === 'A') {
    return [
      {
        field: 'bizTime',
        title: '业务时间',
        minWidth: 155,
        formatter: 'formatDate',
      },
      {
        field: 'bizType',
        title: '业务类型',
        width: 135,
        cellRender: {
          name: 'CellDict',
          props: { type: DICT_TYPE.ERP_STOCK_BIZ_TYPE },
        },
      },
      {
        field: 'count',
        title: '变动数量',
        minWidth: 105,
        ...createNumericColumnOptions({ positiveColor: true }),
        formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
      },
      {
        field: 'totalCount',
        title: '变动后结存',
        minWidth: 105,
        ...createNumericColumnOptions(),
        formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
      },
      {
        field: 'bizNo',
        title: '来源单号',
        minWidth: 165,
        slots: { default: 'bizNo' },
      },
      {
        field: 'truckNo',
        title: '车号',
        minWidth: 110,
        formatter: ({ cellValue }) => cellValue || '-',
      },
      {
        field: 'remark',
        title: '备注',
        minWidth: 160,
        showOverflow: 'tooltip',
        formatter: ({ cellValue }) => cellValue || '-',
      },
    ];
  }

  return [
    {
      field: 'bizTime',
      title: '业务时间',
      minWidth: 155,
      formatter: 'formatDate',
    },
    {
      field: 'bizType',
      title: '业务类型',
      width: 135,
      cellRender: {
        name: 'CellDict',
        props: { type: DICT_TYPE.ERP_STOCK_BIZ_TYPE },
      },
    },
    {
      field: 'count',
      title: '变动数量',
      minWidth: 105,
      ...createNumericColumnOptions({ positiveColor: true }),
      formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
    },
    {
      field: 'totalCount',
      title: '变动后结存',
      minWidth: 105,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => erpCountInputFormatter(cellValue) || '-',
    },
    {
      field: 'unitCostTaxIncl',
      title: '含税单价（元）',
      minWidth: 115,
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
    {
      field: 'bizNo',
      title: '来源单号',
      minWidth: 165,
      slots: { default: 'bizNo' },
    },
    { field: 'batchNo', title: '批次号', minWidth: 145 },
  ];
}

function applyBatchFilter() {
  if (props.ownerType !== 'B') {
    return;
  }
  const rows = batchOnlyPositive.value
    ? allBatchRows.value.filter((row) => (row.remainCount || 0) > 0)
    : allBatchRows.value;
  void batchGridApi.grid?.reloadData(rows);
}

function applyRecordFilter() {
  const rows =
    props.ownerType === 'A'
      ? buildOwnerMovementRows(rawRecordRows.value, {
          category: ownerCategory.value,
          showCancelled: showCancelledRecords.value,
        })
      : buildMaterialRecordRows(
          rawRecordRows.value,
          showCancelledRecords.value,
        );
  void recordGridApi.grid?.reloadData(rows);
}

async function loadDetails(row?: ErpStockLedgerApi.ProjectStock) {
  const seq = ++detailRequestSeq;
  selectedStock.value = row;
  const effectiveItemId = row?.itemId ?? row?.boqItemId;
  if (!row?.projectId || !row.warehouseId || !effectiveItemId) {
    allBatchRows.value = [];
    rawRecordRows.value = [];
    if (props.ownerType === 'B') {
      await batchGridApi.grid?.reloadData([]);
    }
    await recordGridApi.grid?.reloadData([]);
    return;
  }

  if (props.ownerType === 'A') {
    const recordPage = await getStockRecordPage({
      pageNo: 1,
      pageSize: 200,
      itemSource: row.itemSource,
      itemId: effectiveItemId,
      boqItemId: row.boqItemId,
      ownerType: 'A',
      projectId: row.projectId,
      warehouseId: row.warehouseId,
    });
    if (seq !== detailRequestSeq) {
      return;
    }
    rawRecordRows.value = recordPage.list || [];
    applyRecordFilter();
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
      ownerType: 'B',
      projectId: row.projectId,
      status: 20,
      warehouseId: row.warehouseId,
    }),
    getStockRecordPage({
      pageNo: 1,
      pageSize: 200,
      itemSource: row.itemSource,
      itemId: effectiveItemId,
      boqItemId: row.boqItemId,
      ownerType: 'B',
      projectId: row.projectId,
      warehouseId: row.warehouseId,
    }),
  ]);
  if (seq !== detailRequestSeq) {
    return;
  }
  const batchDetails = await Promise.all(
    (batchPage.list || [])
      .filter((batch) => batch.id)
      .map((batch) =>
        Array.isArray(batch.items)
          ? Promise.resolve(batch)
          : getStockBatch(batch.id as number),
      ),
  );
  if (seq !== detailRequestSeq) {
    return;
  }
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
        sourceType: batch.sourceType,
        unitCostTaxIncl: item.unitCostTaxIncl,
        valuation: (item.remainCount || 0) * (item.unitCostTaxIncl || 0),
      })),
  );
  rawRecordRows.value = recordPage.list || [];
  applyBatchFilter();
  applyRecordFilter();
}

watch(activeDetailTab, async (tab) => {
  if (props.ownerType !== 'B') {
    return;
  }
  await nextTick();
  if (tab === 'records') {
    applyRecordFilter();
    await recordGridApi.grid?.recalculate?.(true);
  } else {
    applyBatchFilter();
    await batchGridApi.grid?.recalculate?.(true);
  }
});

watch([showCancelledRecords, ownerCategory], () => {
  applyRecordFilter();
});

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
      custom: true,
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

const [BatchGrid, batchGridApi] = useVbenVxeGrid<BatchRow>({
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

const [RecordGrid, recordGridApi] = useVbenVxeGrid<ErpStockLedgerApi.StockRecord>({
  gridOptions: {
    columns: buildRecordColumns(),
    border: true,
    data: [],
    height: 'auto',
    minHeight: 0,
    pagerConfig: { enabled: false },
    rowConfig: {
      keyField: props.ownerType === 'A' ? 'rowKey' : 'id',
      isHover: true,
    },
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
          value: '只记数量（由甲供入退与每日计量驱动）',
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
          <Grid :table-title="title">
            <template #toolbar-tools>
              <div class="mr-2 flex items-center gap-2">
                <template v-if="ownerType === 'A'">
                  <Button
                    v-if="hasAccessByCodes(['erp:owner-supplied:query'])"
                    size="small"
                    @click="router.push('/erp/stock/owner-supplied-in')"
                  >
                    甲供入库
                  </Button>
                  <Button
                    v-if="hasAccessByCodes(['erp:owner-return:query'])"
                    size="small"
                    @click="router.push('/erp/stock/owner-return')"
                  >
                    甲供退回
                  </Button>
                </template>
                <template v-else>
                  <Button
                    v-if="hasAccessByCodes(['erp:stock:query'])"
                    size="small"
                    @click="router.push('/erp/stock/material-usage')"
                  >
                    物料盘点登记
                  </Button>
                </template>
              </div>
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

        <!-- 甲供库存子表（B1）：单表收发变动明细 + 分类筛选胶囊 -->
        <div
          v-if="ownerType === 'A'"
          class="flex min-h-0 flex-1 flex-col overflow-hidden rounded border border-border bg-card p-2"
        >
          <div
            class="mb-2 flex shrink-0 flex-wrap items-center justify-between gap-2"
          >
            <div class="flex flex-wrap items-center gap-2">
              <div class="text-sm font-medium">
                <span>收发变动明细</span>
                <template v-if="selectedStock">
                  <span class="mx-1.5 text-muted-foreground">·</span>
                  <span>
                    {{ selectedStock.itemCode }} {{ selectedStock.itemName }}
                  </span>
                </template>
                <span v-else class="ml-2 text-xs font-normal text-muted-foreground">
                  请选择一条库存记录查看变动明细
                </span>
              </div>
              <div class="flex flex-wrap items-center gap-1">
                <button
                  v-for="opt in OWNER_CATEGORY_OPTIONS"
                  :key="opt.value"
                  type="button"
                  class="rounded-full border px-2.5 py-0.5 text-xs transition-colors"
                  :class="
                    ownerCategory === opt.value
                      ? 'border-primary bg-primary/10 font-medium text-primary'
                      : 'border-border bg-background text-muted-foreground hover:text-foreground'
                  "
                  @click="ownerCategory = opt.value"
                >
                  {{ opt.label }}
                  <span class="ml-1 tabular-nums">
                    {{ ownerCategoryCounts[opt.value] }}
                  </span>
                </button>
              </div>
            </div>
            <label
              class="flex cursor-pointer items-center gap-1 text-xs text-muted-foreground"
            >
              <input v-model="showCancelledRecords" type="checkbox" />
              显示撤回/作废记录
            </label>
          </div>
          <div class="min-h-0 flex-1">
            <RecordGrid>
              <template #bizNo="{ row }">
                <button
                  v-if="resolveStockSourceRoute(row.sourceType, row.bizType)"
                  type="button"
                  class="text-primary hover:underline"
                  @click="handleNavigateSource(row.sourceType, row.bizType)"
                >
                  {{ row.bizNo || '-' }}
                </button>
                <span v-else>{{ row.bizNo || '-' }}</span>
              </template>
            </RecordGrid>
          </div>
        </div>

        <!-- 物料库存子表：计价批次（FIFO） + 变动流水 -->
        <div
          v-else
          class="stock-detail-tabs flex min-h-0 flex-1 flex-col overflow-hidden rounded border border-border bg-card p-2"
        >
          <div class="mb-2 flex shrink-0 items-center justify-between gap-2">
            <div class="text-sm font-medium">
              <template v-if="selectedStock">
                {{ selectedStock.itemCode }} {{ selectedStock.itemName }}
              </template>
              <span v-else class="text-muted-foreground">
                请选择一条库存记录查看计价批次与变动流水
              </span>
            </div>
            <label
              v-if="activeDetailTab === 'batches'"
              class="flex cursor-pointer items-center gap-1 text-xs text-muted-foreground"
            >
              <input
                v-model="batchOnlyPositive"
                type="checkbox"
                @change="applyBatchFilter"
              />
              仅看有余量
            </label>
            <label
              v-else
              class="flex cursor-pointer items-center gap-1 text-xs text-muted-foreground"
            >
              <input v-model="showCancelledRecords" type="checkbox" />
              显示撤回/作废记录
            </label>
          </div>
          <Tabs
            v-model:active-key="activeDetailTab"
            class="min-h-0 flex-1"
            size="small"
          >
            <Tabs.TabPane key="batches" tab="计价批次（FIFO）">
              <BatchGrid>
                <template #batchSourceNo="{ row }">
                  <button
                    v-if="resolveStockSourceRoute(row.sourceType)"
                    type="button"
                    class="text-primary hover:underline"
                    @click="handleNavigateSource(row.sourceType)"
                  >
                    {{ row.sourceNo || '-' }}
                  </button>
                  <span v-else>{{ row.sourceNo || '-' }}</span>
                </template>
              </BatchGrid>
            </Tabs.TabPane>
            <Tabs.TabPane key="records" tab="变动流水" force-render>
              <RecordGrid>
                <template #bizNo="{ row }">
                  <button
                    v-if="resolveStockSourceRoute(row.sourceType, row.bizType)"
                    type="button"
                    class="text-primary hover:underline"
                    @click="handleNavigateSource(row.sourceType, row.bizType)"
                  >
                    {{ row.bizNo || '-' }}
                  </button>
                  <span v-else>{{ row.bizNo || '-' }}</span>
                </template>
              </RecordGrid>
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
