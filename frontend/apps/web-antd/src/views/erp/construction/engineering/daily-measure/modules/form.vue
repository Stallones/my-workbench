<script lang="ts" setup>
import type { DailyCatalogFilterState } from '../data';

import type { ErpConstructionEngineeringApi } from '#/api/erp/construction/engineering';
import type { ErpConstructionPricingApi } from '#/api/erp/construction/pricing';

import { computed, ref } from 'vue';

import { useVbenDrawer } from '@vben/common-ui';

import {
  Alert,
  Button,
  DatePicker,
  Descriptions,
  Input,
  InputNumber,
  message,
  Select,
  Table,
  TabPane,
  Tabs,
  Tag,
} from 'ant-design-vue';
import dayjs from 'dayjs';

import {
  confirmEngDailyMeasure,
  createAndConfirmEngDailyMeasure,
  createEngDailyMeasure,
  getEngDailyMeasure,
  getEngDailyMeasureSelectableStockList,
  updateEngDailyMeasure,
} from '#/api/erp/construction/engineering';
import { getPricingItemSimpleList } from '#/api/erp/construction/pricing';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { resolveDefaultProjectId } from '#/views/erp/construction/shared/use-default-project';
import {
  ensureWarehouseOption,
  loadProjectContractOptions,
  loadProjectWarehouseOptions,
} from '#/views/erp/stock/shared/owner-workbench';

import {
  buildPricingSpecSummary,
  computeCatalogFilterOptions,
  filterCatalogRows,
  formatMoney,
  getDailyMeasureStatusTag,
  getErrorMessage,
  getPricingCategoryLabel,
  toDateString,
} from '../data';

interface SelectOption {
  label: string;
  value: number;
}

interface DailyMeasureDraftRow {
  _rowKey: number;
  availableStock?: number;
  baseUnitPrice: number;
  category?: string;
  connMethod?: string;
  dn?: string;
  id?: number;
  itemCode?: string;
  itemName: string;
  material?: string;
  materialGrade?: string;
  priceFactor: number;
  pricingItemId?: number;
  quantity: number;
  remark?: string;
  sourceMode: ErpConstructionEngineeringApi.DailyMeasureSourceMode;
  spec?: string;
  unit: string;
  unitPrice: number;
  workCategory: ErpConstructionEngineeringApi.DailyMeasureWorkCategory;
}

const emit = defineEmits<{ success: [] }>();

const mode = ref<'create' | 'detail' | 'edit'>('create');
const readonly = computed(() => mode.value === 'detail');
const detailDoc = ref<ErpConstructionEngineeringApi.DailyMeasure>();

const projectId = ref<number>();
const contractId = ref<number>();
const warehouseId = ref<number>();
const measureDate = ref<string>(dayjs().format('YYYY-MM-DD'));
const remark = ref<string>('');

const projectOptions = ref<SelectOption[]>([]);
const contractOptions = ref<SelectOption[]>([]);
const warehouseOptions = ref<SelectOption[]>([]);

const activeTab = ref<'DEMOLITION' | 'NEW_INSTALL'>('NEW_INSTALL');
const stockPool = ref<
  ErpConstructionEngineeringApi.DailyMeasureSelectableStock[]
>([]);
const stockLoading = ref(false);
const pricingPool = ref<ErpConstructionPricingApi.PricingItemSimple[]>([]);
const pricingLoading = ref(false);

const defaultDemolitionFactor = ref<number>(0.5);
const submitting = ref(false);

let rowKeySeed = 0;
const selectedRows = ref<DailyMeasureDraftRow[]>([]);

function createEmptyFilter(): DailyCatalogFilterState {
  return {
    category: undefined,
    name: undefined,
    material: undefined,
    materialGrade: undefined,
    connMethod: undefined,
    dn: undefined,
    keyword: '',
  };
}

const stockFilter = ref<DailyCatalogFilterState>(createEmptyFilter());
const demoFilter = ref<DailyCatalogFilterState>(createEmptyFilter());

const stockFacetOptions = computed(() =>
  computeCatalogFilterOptions(stockPool.value, stockFilter.value),
);
const filteredStockPool = computed(() =>
  filterCatalogRows(stockPool.value, stockFilter.value),
);

const demoFacetOptions = computed(() =>
  computeCatalogFilterOptions(pricingPool.value, demoFilter.value),
);
const filteredPricingPool = computed(() =>
  filterCatalogRows(pricingPool.value, demoFilter.value),
);

const selectedStockQtyMap = computed(() => {
  const map = new Map<number, number>();
  for (const row of selectedRows.value) {
    if (row.workCategory === 'NEW_INSTALL' && row.pricingItemId) {
      map.set(
        row.pricingItemId,
        (map.get(row.pricingItemId) ?? 0) + Number(row.quantity ?? 0),
      );
    }
  }
  return map;
});

const stockPoolMap = computed(() => {
  const map = new Map<
    number,
    ErpConstructionEngineeringApi.DailyMeasureSelectableStock
  >();
  for (const item of stockPool.value) {
    map.set(item.pricingItemId, item);
  }
  return map;
});

const newInstallSubtotal = computed(() =>
  selectedRows.value
    .filter((row) => row.workCategory === 'NEW_INSTALL')
    .reduce(
      (sum, row) =>
        sum + Number(row.quantity ?? 0) * Number(row.unitPrice ?? 0),
      0,
    ),
);

const demolitionSubtotal = computed(() =>
  selectedRows.value
    .filter((row) => row.workCategory === 'DEMOLITION')
    .reduce(
      (sum, row) =>
        sum + Number(row.quantity ?? 0) * Number(row.unitPrice ?? 0),
      0,
    ),
);

const grandTotal = computed(
  () => newInstallSubtotal.value + demolitionSubtotal.value,
);

const drawerTitle = computed(() => {
  if (mode.value === 'detail') {
    return detailDoc.value?.no
      ? `每日计量单详情 - ${detailDoc.value.no}`
      : '每日计量单详情';
  }
  if (mode.value === 'edit') {
    return detailDoc.value?.no
      ? `编辑每日计量草稿 - ${detailDoc.value.no}`
      : '编辑每日计量草稿';
  }
  return '新增每日计量单';
});

const [Drawer, drawerApi] = useVbenDrawer({
  onOpenChange: async (isOpen) => {
    if (!isOpen) {
      resetState();
      return;
    }
    await initDrawer();
  },
});

function resetState() {
  mode.value = 'create';
  detailDoc.value = undefined;
  projectId.value = undefined;
  contractId.value = undefined;
  warehouseId.value = undefined;
  measureDate.value = dayjs().format('YYYY-MM-DD');
  remark.value = '';
  contractOptions.value = [];
  warehouseOptions.value = [];
  stockPool.value = [];
  pricingPool.value = [];
  selectedRows.value = [];
  stockFilter.value = createEmptyFilter();
  demoFilter.value = createEmptyFilter();
  activeTab.value = 'NEW_INSTALL';
  defaultDemolitionFactor.value = 0.5;
}

async function initDrawer() {
  const data = (drawerApi.getData() || {}) as {
    mode?: 'create' | 'detail' | 'edit';
    record?: ErpConstructionEngineeringApi.DailyMeasure;
  };
  mode.value = data.mode ?? 'create';
  await loadProjects();

  if (data.record?.id && (mode.value === 'edit' || mode.value === 'detail')) {
    drawerApi.lock();
    try {
      const detail = await getEngDailyMeasure(data.record.id);
      detailDoc.value = detail;
      projectId.value = detail.projectId;
      await handleProjectDepsLoad(detail.projectId, {
        preserveContractId: detail.contractId,
        preserveWarehouseId: detail.warehouseId,
      });
      measureDate.value =
        toDateString(detail.measureDate) || dayjs().format('YYYY-MM-DD');
      remark.value = detail.remark ?? '';
      selectedRows.value = (detail.items ?? []).map((item) => ({
        _rowKey: ++rowKeySeed,
        id: item.id,
        workCategory: item.workCategory ?? 'NEW_INSTALL',
        sourceMode: item.sourceMode ?? 'PRICING',
        pricingItemId: item.pricingItemId,
        category: item.category,
        itemCode: item.itemCode ?? '',
        itemName: item.itemName ?? '',
        material: item.material ?? '',
        materialGrade: item.materialGrade ?? '',
        connMethod: item.connMethod ?? '',
        dn: item.dn ?? '',
        spec: item.spec ?? '',
        unit: item.unit ?? '',
        availableStock:
          item.currentStock === undefined
            ? item.availableStock
            : Number(item.currentStock),
        quantity: Number(item.quantity ?? 0),
        baseUnitPrice: Number(item.baseUnitPrice ?? item.unitPrice ?? 0),
        priceFactor: Number(item.priceFactor ?? 1),
        unitPrice: Number(item.unitPrice ?? 0),
        remark: item.remark ?? '',
      }));
      if (mode.value === 'edit' && projectId.value) {
        await Promise.all([loadStockPool(), loadPricingCatalog()]);
      }
    } finally {
      drawerApi.unlock();
    }
    return;
  }

  measureDate.value = dayjs().format('YYYY-MM-DD');
  const autoProjectId =
    defaultProjectId.value ??
    (projectOptions.value.length === 1
      ? projectOptions.value[0]?.value
      : undefined);
  if (autoProjectId) {
    projectId.value = autoProjectId;
    await onProjectChange(projectId.value);
  }
}

const defaultProjectId = ref<number>();

async function loadProjects() {
  try {
    const list = await getProjectSimpleList({ projectType: 'PROJECT' });
    defaultProjectId.value = resolveDefaultProjectId(list);
    projectOptions.value = (list ?? []).flatMap((item) =>
      item.id === undefined
        ? []
        : [{ label: item.name || `项目#${item.id}`, value: item.id }],
    );
  } catch (error: unknown) {
    defaultProjectId.value = undefined;
    projectOptions.value = [];
    message.warning(getErrorMessage(error, '项目列表加载失败'));
  }
}

async function handleProjectDepsLoad(
  pid?: number,
  options?: {
    preserveContractId?: number;
    preserveWarehouseId?: number;
  },
) {
  if (!pid) {
    contractOptions.value = [];
    warehouseOptions.value = [];
    contractId.value = undefined;
    warehouseId.value = undefined;
    return;
  }
  const [contracts, warehouseResult] = await Promise.all([
    loadProjectContractOptions(pid),
    loadProjectWarehouseOptions(pid, []),
  ]);
  contractOptions.value = contracts;
  if (options?.preserveContractId) {
    contractId.value = options.preserveContractId;
  } else {
    contractId.value = contracts.length === 1 ? contracts[0]?.value : undefined;
  }

  const ensuredWarehouses = options?.preserveWarehouseId
    ? ensureWarehouseOption(
        warehouseResult.options,
        options.preserveWarehouseId,
        [],
      )
    : warehouseResult.options;
  warehouseOptions.value = ensuredWarehouses;
  warehouseId.value =
    options?.preserveWarehouseId ?? warehouseResult.autoWarehouseId;
}

async function onProjectChange(val: unknown) {
  const nextPid = typeof val === 'number' ? val : undefined;
  projectId.value = nextPid;
  selectedRows.value = [];
  stockPool.value = [];
  pricingPool.value = [];
  stockFilter.value = createEmptyFilter();
  demoFilter.value = createEmptyFilter();
  await handleProjectDepsLoad(nextPid);
  if (nextPid) {
    await Promise.all([loadPricingCatalog(), loadStockPool()]);
  }
}

async function onWarehouseChange(val: unknown) {
  warehouseId.value = typeof val === 'number' ? val : undefined;
  // 切换现场仓时清空已选装新行（各仓库库存不同），保留旧件拆除行
  selectedRows.value = selectedRows.value.filter(
    (row) => row.workCategory === 'DEMOLITION',
  );
  await loadStockPool();
}

async function loadStockPool() {
  if (!projectId.value || !warehouseId.value) {
    stockPool.value = [];
    return;
  }
  stockLoading.value = true;
  try {
    stockPool.value =
      (await getEngDailyMeasureSelectableStockList({
        projectId: projectId.value,
        warehouseId: warehouseId.value,
      })) ?? [];
  } catch (error: unknown) {
    stockPool.value = [];
    message.error(getErrorMessage(error, '加载可用甲供库存失败'));
  } finally {
    stockLoading.value = false;
  }
}

async function loadPricingCatalog() {
  if (!projectId.value) {
    pricingPool.value = [];
    return;
  }
  pricingLoading.value = true;
  try {
    pricingPool.value =
      (await getPricingItemSimpleList({ projectId: projectId.value })) ?? [];
  } catch (error: unknown) {
    pricingPool.value = [];
    message.warning(getErrorMessage(error, '加载计价清单失败'));
  } finally {
    pricingLoading.value = false;
  }
}

function getRemainingStock(
  item: ErpConstructionEngineeringApi.DailyMeasureSelectableStock,
) {
  const avail = Number(item.availableStock ?? 0);
  const used = selectedStockQtyMap.value.get(item.pricingItemId) ?? 0;
  return Math.max(0, Number((avail - used).toFixed(6)));
}

function handleAddNewInstall(
  item: ErpConstructionEngineeringApi.DailyMeasureSelectableStock,
) {
  const avail = Number(item.availableStock ?? 0);
  const used = selectedStockQtyMap.value.get(item.pricingItemId) ?? 0;
  const remaining = avail - used;
  if (remaining <= 0) {
    message.warning(`「${item.name}」当前仓库可用甲供库存已用完`);
    return;
  }
  const existing = selectedRows.value.find(
    (row) =>
      row.workCategory === 'NEW_INSTALL' &&
      row.pricingItemId === item.pricingItemId,
  );
  if (existing) {
    const nextQty = Math.min(avail, Number((existing.quantity + 1).toFixed(6)));
    existing.quantity = nextQty;
    existing.availableStock = avail;
    message.success(`已累加「${item.name}」数量至 ${nextQty}`);
    return;
  }
  const specSummary =
    buildPricingSpecSummary({
      material: item.material,
      materialGrade: item.materialGrade,
      connMethod: item.connMethod,
      dn: item.dn,
      description: item.description,
    }) ||
    item.description ||
    '';
  selectedRows.value.push({
    _rowKey: ++rowKeySeed,
    workCategory: 'NEW_INSTALL',
    sourceMode: 'PRICING',
    pricingItemId: item.pricingItemId,
    category: item.category,
    itemCode: item.code ?? '',
    itemName: item.name ?? '',
    material: item.material ?? '',
    materialGrade: item.materialGrade ?? '',
    connMethod: item.connMethod ?? '',
    dn: item.dn ?? '',
    spec: specSummary,
    unit: item.unit ?? '',
    availableStock: avail,
    quantity: Math.min(1, avail),
    baseUnitPrice: Number(item.unitPrice ?? 0),
    priceFactor: 1,
    unitPrice: Number(item.unitPrice ?? 0),
    remark: '',
  });
}

function handleAddPricingDemolition(
  item: ErpConstructionPricingApi.PricingItemSimple,
) {
  const factor = Number(defaultDemolitionFactor.value ?? 0.5);
  const basePrice = Number(item.unitPrice ?? 0);
  const unitPrice = Number((basePrice * factor).toFixed(6));
  const specSummary =
    buildPricingSpecSummary({
      material: item.material,
      materialGrade: item.materialGrade,
      connMethod: item.connMethod,
      dn: item.dn,
      description: item.description,
    }) ||
    item.description ||
    '';
  selectedRows.value.push({
    _rowKey: ++rowKeySeed,
    workCategory: 'DEMOLITION',
    sourceMode: 'PRICING',
    pricingItemId: item.id,
    category: item.category,
    itemCode: item.code ?? '',
    itemName: item.name ?? '',
    material: item.material ?? '',
    materialGrade: item.materialGrade ?? '',
    connMethod: item.connMethod ?? '',
    dn: item.dn ?? '',
    spec: specSummary,
    unit: item.unit ?? '',
    quantity: 1,
    baseUnitPrice: basePrice,
    priceFactor: factor,
    unitPrice,
    remark: '',
  });
}

function handleAddCustomDemolition() {
  selectedRows.value.push({
    _rowKey: ++rowKeySeed,
    workCategory: 'DEMOLITION',
    sourceMode: 'CUSTOM',
    category: 'OTHER',
    itemCode: '',
    itemName: '',
    material: '',
    materialGrade: '',
    connMethod: '',
    dn: '',
    spec: '',
    unit: '项',
    quantity: 1,
    baseUnitPrice: 0,
    priceFactor: 1,
    unitPrice: 0,
    remark: '',
  });
}

function onDemolitionFactorChange(row: DailyMeasureDraftRow) {
  const factor = Number(row.priceFactor ?? 0);
  if (row.sourceMode === 'PRICING') {
    row.unitPrice = Number((row.baseUnitPrice * factor).toFixed(6));
  }
}

function handleDeleteRow(row: DailyMeasureDraftRow) {
  selectedRows.value = selectedRows.value.filter(
    (item) => item._rowKey !== row._rowKey,
  );
}

function asStockRow(record: Record<string, any>) {
  return record as ErpConstructionEngineeringApi.DailyMeasureSelectableStock;
}

function asPricingRow(record: Record<string, any>) {
  return record as ErpConstructionPricingApi.PricingItemSimple;
}

function asDraftRow(record: Record<string, any>) {
  return record as DailyMeasureDraftRow;
}

function getEffectiveAvailStock(row: DailyMeasureDraftRow) {
  if (row.pricingItemId && stockPoolMap.value.has(row.pricingItemId)) {
    return Number(
      stockPoolMap.value.get(row.pricingItemId)?.availableStock ?? 0,
    );
  }
  return Number(row.availableStock ?? 0);
}

function validateAndBuildPayload(): ErpConstructionEngineeringApi.DailyMeasureSaveReq {
  if (!projectId.value) {
    throw new Error('请选择所属项目');
  }
  if (!contractId.value) {
    throw new Error('请选择业主合同');
  }
  if (!warehouseId.value) {
    throw new Error('请选择扣减现场仓');
  }
  if (!measureDate.value) {
    throw new Error('请选择计量日期');
  }
  if (selectedRows.value.length === 0) {
    throw new Error('请至少添加一条装新或旧件拆除明细');
  }

  const newInstallQtyByItem = new Map<number, number>();
  const items: ErpConstructionEngineeringApi.DailyMeasureItemSaveReq[] =
    selectedRows.value.map((row, index) => {
      const prefix = `第 ${index + 1} 行（${row.itemName || '未命名'}）：`;
      const qty = Number(row.quantity);
      if (!Number.isFinite(qty) || qty <= 0) {
        throw new Error(`${prefix}计量数量必须大于 0`);
      }
      const price = Number(row.unitPrice);
      if (!Number.isFinite(price) || price < 0) {
        throw new Error(`${prefix}单价不能为负`);
      }
      if (row.workCategory === 'NEW_INSTALL') {
        if (!row.pricingItemId) {
          throw new Error(`${prefix}装新项必须来自计价清单甲供库存`);
        }
        const totalForItem =
          (newInstallQtyByItem.get(row.pricingItemId) ?? 0) + qty;
        newInstallQtyByItem.set(row.pricingItemId, totalForItem);
        const avail = getEffectiveAvailStock(row);
        if (totalForItem > avail + 1e-6) {
          throw new Error(
            `${prefix}合计计量数量 ${totalForItem} 超过当前可用甲供库存 ${avail}`,
          );
        }
        return {
          workCategory: 'NEW_INSTALL',
          sourceMode: 'PRICING',
          pricingItemId: row.pricingItemId,
          quantity: qty,
          priceFactor: 1,
          unitPrice: price,
          remark: row.remark?.trim() || undefined,
        };
      }

      if (row.sourceMode === 'PRICING') {
        if (!row.pricingItemId) {
          throw new Error(`${prefix}清单拆除项缺少计价清单引用`);
        }
        return {
          workCategory: 'DEMOLITION',
          sourceMode: 'PRICING',
          pricingItemId: row.pricingItemId,
          quantity: qty,
          priceFactor: Number(row.priceFactor ?? 0.5),
          unitPrice: price,
          remark: row.remark?.trim() || undefined,
        };
      }

      if (!row.itemName.trim()) {
        throw new Error(`${prefix}非标拆除项名称不能为空`);
      }
      if (!row.unit.trim()) {
        throw new Error(`${prefix}非标拆除项单位不能为空`);
      }
      return {
        workCategory: 'DEMOLITION',
        sourceMode: 'CUSTOM',
        category: row.category || 'OTHER',
        itemCode: row.itemCode?.trim() || undefined,
        itemName: row.itemName.trim(),
        material: row.material?.trim() || undefined,
        materialGrade: row.materialGrade?.trim() || undefined,
        connMethod: row.connMethod?.trim() || undefined,
        dn: row.dn?.trim() || undefined,
        spec: row.spec?.trim() || undefined,
        unit: row.unit.trim(),
        quantity: qty,
        priceFactor: 1,
        unitPrice: price,
        remark: row.remark?.trim() || undefined,
      };
    });

  return {
    id: detailDoc.value?.id,
    projectId: projectId.value,
    contractId: contractId.value,
    warehouseId: warehouseId.value,
    measureDate: measureDate.value,
    remark: remark.value.trim() || undefined,
    items,
  };
}

async function handleSubmit(confirmImmediately: boolean) {
  let payload: ErpConstructionEngineeringApi.DailyMeasureSaveReq;
  try {
    payload = validateAndBuildPayload();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '校验失败'));
    return;
  }

  submitting.value = true;
  drawerApi.lock();
  try {
    if (confirmImmediately) {
      if (mode.value === 'edit' && detailDoc.value?.id) {
        await updateEngDailyMeasure(payload);
        await confirmEngDailyMeasure(detailDoc.value.id);
      } else {
        await createAndConfirmEngDailyMeasure(payload);
      }
      message.success('每日计量已确认，装新耗料已实时扣减甲供库存');
    } else if (mode.value === 'edit' && detailDoc.value?.id) {
      await updateEngDailyMeasure(payload);
      message.success('每日计量草稿已更新');
    } else {
      await createEngDailyMeasure(payload);
      message.success('每日计量草稿已保存');
    }
    await drawerApi.close();
    emit('success');
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '保存失败'));
  } finally {
    submitting.value = false;
    drawerApi.unlock();
  }
}

const catalogColumns = [
  { dataIndex: 'category', key: 'category', title: '分类', width: 105 },
  { dataIndex: 'code', key: 'code', title: '编码', width: 130 },
  { dataIndex: 'name', key: 'name', title: '名称', width: 140 },
  { key: 'specSummary', title: '规格 / 口径', width: 200 },
  { dataIndex: 'unit', key: 'unit', title: '单位', width: 65 },
  {
    dataIndex: 'unitPrice',
    key: 'unitPrice',
    title: '清单单价',
    width: 100,
    align: 'right' as const,
  },
  {
    dataIndex: 'availableStock',
    key: 'availableStock',
    title: '可用库存 / 剩余',
    width: 135,
    align: 'right' as const,
  },
  { key: 'action', title: '操作', width: 95, fixed: 'right' as const },
];

const demolitionCatalogColumns = catalogColumns.filter(
  (col) => col.key !== 'availableStock',
);

const selectedColumns = [
  { key: 'seq', title: '序号', width: 55 },
  { key: 'workCategory', title: '作业分类', width: 95 },
  { key: 'sourceMode', title: '来源', width: 95 },
  { key: 'nameSpec', title: '名称与规格口径', minWidth: 260 },
  { dataIndex: 'unit', key: 'unit', title: '单位', width: 85 },
  {
    key: 'availableStock',
    title: '可用库存',
    width: 95,
    align: 'right' as const,
  },
  { key: 'quantity', title: '当日数量', width: 120 },
  { key: 'priceFactor', title: '折算系数', width: 105 },
  { key: 'unitPrice', title: '折算单价', width: 125 },
  { key: 'amount', title: '行金额', width: 110, align: 'right' as const },
  { key: 'remark', title: '备注', width: 140 },
  { key: 'actions', title: '操作', width: 70, fixed: 'right' as const },
];
</script>

<template>
  <Drawer :title="drawerTitle" class="w-[92vw] max-w-[1440px]">
    <div class="flex flex-col gap-3">
      <Descriptions
        v-if="readonly && detailDoc"
        :column="4"
        bordered
        size="small"
      >
        <Descriptions.Item label="单号">
          {{ detailDoc.no || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="状态">
          <Tag :color="getDailyMeasureStatusTag(detailDoc.status).color">
            {{ getDailyMeasureStatusTag(detailDoc.status).label }}
          </Tag>
        </Descriptions.Item>
        <Descriptions.Item label="计量日期">
          {{ toDateString(detailDoc.measureDate) || '-' }}（{{
            detailDoc.periodYm || '-'
          }}）
        </Descriptions.Item>
        <Descriptions.Item label="月度计量关联">
          {{ detailDoc.measurementNo || '未导入' }}
        </Descriptions.Item>
        <Descriptions.Item label="所属项目">
          {{ detailDoc.projectName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="业主合同">
          {{ detailDoc.contractName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="扣减现场仓">
          {{ detailDoc.warehouseName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="备注">
          {{ detailDoc.remark || '-' }}
        </Descriptions.Item>
      </Descriptions>

      <div
        v-else
        class="grid grid-cols-1 gap-3 rounded-lg border border-border bg-card p-3 md:grid-cols-5"
      >
        <div>
          <div class="mb-1 text-xs text-muted-foreground">
            <span class="text-red-500">*</span> 所属项目
          </div>
          <Select
            v-model:value="projectId"
            :disabled="mode === 'edit'"
            :options="projectOptions"
            class="w-full"
            option-filter-prop="label"
            placeholder="选择项目"
            show-search
            @change="onProjectChange"
          />
        </div>
        <div>
          <div class="mb-1 text-xs text-muted-foreground">
            <span class="text-red-500">*</span> 业主合同
          </div>
          <Select
            v-model:value="contractId"
            :options="contractOptions"
            class="w-full"
            option-filter-prop="label"
            placeholder="选择合同"
            show-search
          />
        </div>
        <div>
          <div class="mb-1 text-xs text-muted-foreground">
            <span class="text-red-500">*</span> 现场仓（甲供扣减）
          </div>
          <Select
            v-model:value="warehouseId"
            :options="warehouseOptions"
            class="w-full"
            option-filter-prop="label"
            placeholder="选择现场仓"
            show-search
            @change="onWarehouseChange"
          />
        </div>
        <div>
          <div class="mb-1 text-xs text-muted-foreground">
            <span class="text-red-500">*</span> 计量日期
          </div>
          <DatePicker
            v-model:value="measureDate"
            class="w-full"
            placeholder="选择计量日期"
            value-format="YYYY-MM-DD"
          />
        </div>
        <div>
          <div class="mb-1 text-xs text-muted-foreground">备注</div>
          <Input v-model:value="remark" placeholder="当日施工说明 / 区域" />
        </div>
      </div>

      <div v-if="!readonly" class="rounded-lg border border-border bg-card p-3">
        <Tabs v-model:active-key="activeTab" size="small">
          <TabPane
            key="NEW_INSTALL"
            :tab="`装新选品（甲供库存 · ${filteredStockPool.length}/${stockPool.length}）`"
          >
            <Alert
              v-if="!projectId || !warehouseId"
              class="mb-2"
              message="请先选择「所属项目」和「现场仓」，系统将自动加载该仓库内有可用库存的甲供计价清单项（不区分合同内外）"
              show-icon
              type="info"
            />
            <template v-else>
              <div
                class="mb-2 grid grid-cols-2 gap-2 md:grid-cols-4 lg:grid-cols-8"
              >
                <Select
                  v-model:value="stockFilter.category"
                  :options="stockFacetOptions.categoryOptions"
                  allow-clear
                  placeholder="全部分类"
                  show-search
                />
                <Select
                  v-model:value="stockFilter.name"
                  :options="stockFacetOptions.name"
                  allow-clear
                  placeholder="名称"
                  show-search
                />
                <Select
                  v-model:value="stockFilter.material"
                  :options="stockFacetOptions.material"
                  allow-clear
                  placeholder="材质"
                  show-search
                />
                <Select
                  v-model:value="stockFilter.materialGrade"
                  :options="stockFacetOptions.materialGrade"
                  allow-clear
                  placeholder="牌号"
                  show-search
                />
                <Select
                  v-model:value="stockFilter.connMethod"
                  :options="stockFacetOptions.connMethod"
                  allow-clear
                  placeholder="连接方式"
                  show-search
                />
                <Select
                  v-model:value="stockFilter.dn"
                  :options="stockFacetOptions.dn"
                  allow-clear
                  placeholder="DN"
                  show-search
                />
                <Input
                  v-model:value="stockFilter.keyword"
                  allow-clear
                  placeholder="编号 / 名称 / 描述"
                />
                <Button @click="stockFilter = createEmptyFilter()">
                  清空筛选
                </Button>
              </div>
              <Table
                :columns="catalogColumns"
                :data-source="filteredStockPool"
                :loading="stockLoading"
                :pagination="{ pageSize: 6, showSizeChanger: false }"
                :scroll="{ x: 960 }"
                bordered
                row-key="pricingItemId"
                size="small"
              >
                <template #bodyCell="{ column, record }">
                  <template v-if="column.key === 'category'">
                    {{ getPricingCategoryLabel(record.category) }}
                  </template>
                  <template v-else-if="column.key === 'specSummary'">
                    {{
                      buildPricingSpecSummary(record) ||
                      record.description ||
                      '-'
                    }}
                  </template>
                  <template v-else-if="column.key === 'unitPrice'">
                    {{ formatMoney(record.unitPrice) }}
                  </template>
                  <template v-else-if="column.key === 'availableStock'">
                    <span>{{ record.availableStock }}</span>
                    <span class="ml-1 text-xs text-muted-foreground">
                      (余 {{ getRemainingStock(asStockRow(record)) }})
                    </span>
                  </template>
                  <template v-else-if="column.key === 'action'">
                    <Button
                      :disabled="getRemainingStock(asStockRow(record)) <= 0"
                      size="small"
                      type="link"
                      @click="handleAddNewInstall(asStockRow(record))"
                    >
                      + 加入
                    </Button>
                  </template>
                </template>
              </Table>
            </template>
          </TabPane>

          <TabPane
            key="DEMOLITION"
            :tab="`旧件拆除（不扣库存 · ${filteredPricingPool.length}/${pricingPool.length}）`"
          >
            <div
              class="mb-2 flex flex-wrap items-center justify-between gap-2 rounded bg-muted/40 p-2"
            >
              <div class="flex flex-wrap items-center gap-2 text-xs">
                <span class="text-muted-foreground">默认清单拆除系数：</span>
                <InputNumber
                  v-model:value="defaultDemolitionFactor"
                  :min="0"
                  :precision="2"
                  :step="0.1"
                  class="w-24"
                  size="small"
                />
                <span class="text-muted-foreground">
                  （从计价清单选品默认按 0.5
                  倍率折算单价，加入后仍可在明细中微调系数或单价）
                </span>
              </div>
              <Button
                size="small"
                type="primary"
                @click="handleAddCustomDemolition"
              >
                + 手填非标拆除项
              </Button>
            </div>
            <div
              class="mb-2 grid grid-cols-2 gap-2 md:grid-cols-4 lg:grid-cols-8"
            >
              <Select
                v-model:value="demoFilter.category"
                :options="demoFacetOptions.categoryOptions"
                allow-clear
                placeholder="全部分类"
                show-search
              />
              <Select
                v-model:value="demoFilter.name"
                :options="demoFacetOptions.name"
                allow-clear
                placeholder="名称"
                show-search
              />
              <Select
                v-model:value="demoFilter.material"
                :options="demoFacetOptions.material"
                allow-clear
                placeholder="材质"
                show-search
              />
              <Select
                v-model:value="demoFilter.materialGrade"
                :options="demoFacetOptions.materialGrade"
                allow-clear
                placeholder="牌号"
                show-search
              />
              <Select
                v-model:value="demoFilter.connMethod"
                :options="demoFacetOptions.connMethod"
                allow-clear
                placeholder="连接方式"
                show-search
              />
              <Select
                v-model:value="demoFilter.dn"
                :options="demoFacetOptions.dn"
                allow-clear
                placeholder="DN"
                show-search
              />
              <Input
                v-model:value="demoFilter.keyword"
                allow-clear
                placeholder="编号 / 名称 / 描述"
              />
              <Button @click="demoFilter = createEmptyFilter()">
                清空筛选
              </Button>
            </div>
            <Table
              :columns="demolitionCatalogColumns"
              :data-source="filteredPricingPool"
              :loading="pricingLoading"
              :pagination="{ pageSize: 6, showSizeChanger: false }"
              :scroll="{ x: 900 }"
              bordered
              row-key="id"
              size="small"
            >
              <template #bodyCell="{ column, record }">
                <template v-if="column.key === 'category'">
                  {{ getPricingCategoryLabel(record.category) }}
                </template>
                <template v-else-if="column.key === 'specSummary'">
                  {{
                    buildPricingSpecSummary(record) || record.description || '-'
                  }}
                </template>
                <template v-else-if="column.key === 'unitPrice'">
                  {{ formatMoney(record.unitPrice) }}
                </template>
                <template v-else-if="column.key === 'action'">
                  <Button
                    size="small"
                    type="link"
                    @click="handleAddPricingDemolition(asPricingRow(record))"
                  >
                    + 拆({{ defaultDemolitionFactor }}x)
                  </Button>
                </template>
              </template>
            </Table>
          </TabPane>
        </Tabs>
      </div>

      <div class="rounded-lg border border-border bg-card p-3">
        <div class="mb-2 flex items-center justify-between">
          <div class="font-semibold text-foreground">
            已选每日计量明细（{{ selectedRows.length }} 条）
          </div>
          <div class="flex flex-wrap items-center gap-4 text-sm">
            <span>
              装新小计：<strong class="text-foreground">{{
                formatMoney(newInstallSubtotal)
              }}</strong>
            </span>
            <span>
              旧件拆除小计：<strong class="text-foreground">{{
                formatMoney(demolitionSubtotal)
              }}</strong>
            </span>
            <span>
              当日合计：<strong class="text-base text-primary">{{
                formatMoney(grandTotal)
              }}</strong>
            </span>
          </div>
        </div>

        <Table
          :columns="selectedColumns"
          :data-source="selectedRows"
          :pagination="false"
          :scroll="{ x: 1180 }"
          bordered
          row-key="_rowKey"
          size="small"
        >
          <template #bodyCell="{ column, index, record }">
            <template v-if="column.key === 'seq'">
              {{ index + 1 }}
            </template>
            <template v-else-if="column.key === 'workCategory'">
              <Tag
                :color="
                  record.workCategory === 'NEW_INSTALL' ? 'blue' : 'orange'
                "
              >
                {{
                  record.workCategory === 'NEW_INSTALL' ? '装新' : '旧件拆除'
                }}
              </Tag>
            </template>
            <template v-else-if="column.key === 'sourceMode'">
              <Tag v-if="record.workCategory === 'NEW_INSTALL'" color="cyan">
                甲供库存
              </Tag>
              <Tag v-else-if="record.sourceMode === 'PRICING'" color="purple">
                清单拆除
              </Tag>
              <Tag v-else color="default">非标手填</Tag>
            </template>
            <template v-else-if="column.key === 'nameSpec'">
              <div
                v-if="
                  readonly ||
                  record.workCategory === 'NEW_INSTALL' ||
                  record.sourceMode === 'PRICING'
                "
                class="flex flex-col gap-0.5 text-xs"
              >
                <div class="font-medium text-foreground">
                  {{ record.itemName || '-' }}
                  <span
                    v-if="record.itemCode"
                    class="ml-1 text-muted-foreground"
                  >
                    [{{ record.itemCode }}]
                  </span>
                </div>
                <div class="text-muted-foreground">
                  {{ record.spec || '-' }}
                </div>
              </div>
              <div v-else class="grid grid-cols-2 gap-1.5">
                <Input
                  v-model:value="record.itemName"
                  placeholder="拆除项名称（必填）"
                  size="small"
                />
                <Input
                  v-model:value="record.spec"
                  placeholder="规格/工作描述"
                  size="small"
                />
                <Input
                  v-model:value="record.material"
                  placeholder="材质（选填）"
                  size="small"
                />
                <Input
                  v-model:value="record.dn"
                  placeholder="DN/口径（选填）"
                  size="small"
                />
              </div>
            </template>
            <template v-else-if="column.key === 'unit'">
              <span
                v-if="
                  readonly ||
                  record.workCategory === 'NEW_INSTALL' ||
                  record.sourceMode === 'PRICING'
                "
              >
                {{ record.unit || '-' }}
              </span>
              <Input
                v-else
                v-model:value="record.unit"
                placeholder="单位"
                size="small"
              />
            </template>
            <template v-else-if="column.key === 'availableStock'">
              <span v-if="record.workCategory === 'NEW_INSTALL'">
                {{ getEffectiveAvailStock(asDraftRow(record)) }}
              </span>
              <span v-else class="text-muted-foreground">-</span>
            </template>
            <template v-else-if="column.key === 'quantity'">
              <span v-if="readonly">{{ record.quantity }}</span>
              <InputNumber
                v-else
                v-model:value="record.quantity"
                :max="
                  record.workCategory === 'NEW_INSTALL'
                    ? Math.max(
                        0.0001,
                        getEffectiveAvailStock(asDraftRow(record)),
                      )
                    : undefined
                "
                :min="0.1"
                :precision="1"
                :step="1"
                class="w-full"
                size="small"
              />
            </template>
            <template v-else-if="column.key === 'priceFactor'">
              <span v-if="record.workCategory === 'NEW_INSTALL'">1.00</span>
              <span v-else-if="record.sourceMode === 'CUSTOM'">-</span>
              <span v-else-if="readonly">{{ record.priceFactor }}</span>
              <InputNumber
                v-else
                v-model:value="record.priceFactor"
                :min="0"
                :precision="4"
                :step="0.1"
                class="w-full"
                size="small"
                @change="onDemolitionFactorChange(asDraftRow(record))"
              />
            </template>
            <template v-else-if="column.key === 'unitPrice'">
              <span v-if="readonly || record.workCategory === 'NEW_INSTALL'">
                {{ formatMoney(record.unitPrice) }}
              </span>
              <InputNumber
                v-else
                v-model:value="record.unitPrice"
                :min="0"
                :precision="2"
                :step="1"
                class="w-full"
                size="small"
              />
            </template>
            <template v-else-if="column.key === 'amount'">
              {{
                formatMoney(
                  Number(record.quantity ?? 0) * Number(record.unitPrice ?? 0),
                )
              }}
            </template>
            <template v-else-if="column.key === 'remark'">
              <span v-if="readonly">{{ record.remark || '-' }}</span>
              <Input
                v-else
                v-model:value="record.remark"
                placeholder="备注"
                size="small"
              />
            </template>
            <template v-else-if="column.key === 'actions'">
              <span v-if="readonly" class="text-muted-foreground">-</span>
              <Button
                v-else
                danger
                size="small"
                type="link"
                @click="handleDeleteRow(asDraftRow(record))"
              >
                删除
              </Button>
            </template>
          </template>
        </Table>
      </div>
    </div>

    <template #footer>
      <div class="flex items-center justify-between gap-2">
        <div class="text-xs text-muted-foreground">
          确认后：装新项将实时扣减当前现场仓甲供库存；旧件拆除不扣减库存。
        </div>
        <div class="flex items-center gap-2">
          <Button @click="drawerApi.close()">
            {{ readonly ? '关闭' : '取消' }}
          </Button>
          <Button
            v-if="!readonly"
            :loading="submitting"
            @click="handleSubmit(false)"
          >
            保存草稿
          </Button>
          <Button
            v-if="!readonly"
            :loading="submitting"
            type="primary"
            @click="handleSubmit(true)"
          >
            保存并确认（实时扣甲供库存）
          </Button>
        </div>
      </div>
    </template>
  </Drawer>
</template>
