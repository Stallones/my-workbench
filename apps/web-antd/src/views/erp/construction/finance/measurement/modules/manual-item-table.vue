<script lang="ts" setup>
import type {
  EngineeringQuotaSimple,
  MeasurementConsumptionRow,
  MeasurementManualRow,
} from '../data';

import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';
import type { ErpConstructionPricingApi } from '#/api/erp/construction/pricing';
import type { StockSelectableItem } from '../../../../stock/shared/stock-item-select.vue';

import { computed, nextTick, ref, watch } from 'vue';

import { Button, Input, InputNumber, message, Select } from 'ant-design-vue';

import { TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import { buildPricingSpecSummary } from '#/views/erp/construction/finance/pricing/data';
import PricingItemPicker from '#/views/erp/construction/shared/pricing-item-picker.vue';

import StockItemSelect from '../../../../stock/shared/stock-item-select.vue';
import { formatMoney } from '../../owner-constants';
import {
  getPricingSourceLabel,
  MEASUREMENT_PRICING_SOURCE_OPTIONS,
  nextManualRowKey,
} from '../data';

const props = defineProps<{
  boqOptions: ErpConstructionOwnerFinanceApi.BoqItemSimple[];
  category: 'DEMOLITION' | 'NEW_INSTALL';
  contractId?: number;
  pricingOptions: ErpConstructionPricingApi.PricingItemSimple[];
  projectId?: number;
  quotaOptions: EngineeringQuotaSimple[];
}>();

const rows = defineModel<MeasurementManualRow[]>('rows', { required: true });

const isNewInstall = computed(() => props.category === 'NEW_INSTALL');

/** 手工录入行只允许合同清单价与定额价（协商定价仅来自变更/返工导入） */
const MANUAL_PRICING_SOURCE_OPTIONS = MEASUREMENT_PRICING_SOURCE_OPTIONS.filter(
  (option) => option.value === 'BOQ' || option.value === 'QUOTA',
);
/** 当前维护消耗的计量行 */
const activeRow = ref<MeasurementManualRow>();
const activeConsumptions = ref<MeasurementConsumptionRow[]>([]);

const boqSelectOptions = computed(() =>
  props.boqOptions.map((item) => ({
    label: `${item.itemCode ?? ''} ${item.itemName ?? ''}`.trim(),
    value: item.id as number,
  })),
);

const quotaSelectOptions = computed(() =>
  props.quotaOptions.map((item) => ({
    label: `${item.code ?? ''} ${item.name ?? ''} ${item.spec ?? ''}`.trim(),
    value: item.id,
  })),
);

/** 计算 BOQ 剩余可计量合同量 */
function getBoqRemaining(item: ErpConstructionOwnerFinanceApi.BoqItemSimple) {
  if (item.remainingQuantity !== undefined && item.remainingQuantity !== null) {
    return Number(item.remainingQuantity);
  }
  return Math.max(
    Number(item.quantity ?? 0) - Number(item.measuredQuantity ?? 0),
    0,
  );
}

function isOverRemaining(row: MeasurementManualRow) {
  if (!isNewInstall.value || row.pricingSource !== 'BOQ') {
    return false;
  }
  if (row.remainingQuantity === undefined) {
    return false;
  }
  return Number(row.declaredQuantity ?? 0) > row.remainingQuantity + 1e-6;
}

const getItemColumns =
  (): VxeTableGridOptions<MeasurementManualRow>['columns'] => {
    const columns: VxeTableGridOptions<MeasurementManualRow>['columns'] = [
      { type: 'seq', title: '序号', width: 60, fixed: 'left' },
      {
        field: 'pricingSource',
        title: '计价来源',
        width: 140,
        slots: { default: 'pricingSource' },
      },
      {
        field: 'itemCode',
        title: '编码 / 名称',
        minWidth: 250,
        slots: { default: 'item' },
      },
      { field: 'spec', title: '规格型号', minWidth: 110 },
      { field: 'material', title: '材质', minWidth: 100 },
      { field: 'unit', title: '单位', width: 80 },
      {
        field: 'unitPrice',
        title: '单价',
        minWidth: 120,
        align: 'right',
        slots: { default: 'unitPrice' },
      },
    ];
    if (isNewInstall.value) {
      columns.push({
        field: 'remainingQuantity',
        title: '剩余可计量合同量',
        minWidth: 150,
        align: 'right',
        slots: { default: 'remainingQuantity' },
      });
    }
    columns.push(
      {
        field: 'declaredQuantity',
        title: '申报数量',
        minWidth: 150,
        slots: { default: 'declaredQuantity' },
      },
      {
        field: 'declaredAmount',
        title: '申报金额',
        minWidth: 120,
        align: 'right',
        slots: { default: 'declaredAmount' },
      },
      {
        field: 'remark',
        title: '备注',
        minWidth: 150,
        slots: { default: 'remark' },
      },
      {
        title: '操作',
        width: 110,
        fixed: 'right',
        slots: { default: 'actions' },
      },
    );
    return columns;
  };

const [ItemGrid, itemGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: getItemColumns(),
    data: [],
    minHeight: 240,
    border: true,
    rowConfig: {
      keyField: '_rowKey',
      isHover: true,
    },
    pagerConfig: {
      enabled: false,
    },
    toolbarConfig: {
      enabled: false,
    },
  } as VxeTableGridOptions<MeasurementManualRow>,
});

async function syncGrid() {
  await nextTick();
  if (itemGridApi.grid) {
    await itemGridApi.grid.reloadData(rows.value);
  }
}

/** 父组件回填/清空明细时同步表格，并清理已失效的消耗维护行 */
watch(rows, () => {
  if (activeRow.value && !rows.value.includes(activeRow.value)) {
    activeRow.value = undefined;
    activeConsumptions.value = [];
    void syncConsumptions();
  }
  void syncGrid();
});

/** 材料消耗表格列 */
const getConsumptionColumns = (): VxeTableGridOptions['columns'] => [
  { type: 'seq', title: '序号', width: 60 },
  {
    field: 'boqItemId',
    title: '材料名称',
    minWidth: 220,
    slots: { default: 'boqItemId' },
  },
  {
    field: 'ownerType',
    title: '货主',
    minWidth: 120,
    slots: { default: 'ownerType' },
  },
  {
    field: 'quantity',
    title: '消耗数量',
    minWidth: 140,
    slots: { default: 'quantity' },
  },
  {
    field: 'unit',
    title: '单位',
    width: 90,
  },
  {
    field: 'remark',
    title: '备注',
    minWidth: 160,
    slots: { default: 'remark' },
  },
  {
    title: '操作',
    width: 70,
    slots: { default: 'actions' },
  },
];

const [ConsumptionGrid, consumptionGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: getConsumptionColumns(),
    data: [],
    minHeight: 180,
    border: true,
    rowConfig: {
      isHover: true,
    },
    pagerConfig: {
      enabled: false,
    },
    toolbarConfig: {
      enabled: false,
    },
  } as VxeTableGridOptions,
});

async function syncConsumptions() {
  await nextTick();
  if (consumptionGridApi.grid) {
    await consumptionGridApi.grid.reloadData(activeConsumptions.value);
  }
}

/** 打开某计量行的材料消耗 */
async function handleOpenConsumptions(row: MeasurementManualRow) {
  if (!row.consumptions) {
    row.consumptions = [];
  }
  activeRow.value = row;
  activeConsumptions.value = row.consumptions;
  await syncConsumptions();
}

/** 添加消耗行 */
async function handleAddConsumption() {
  if (!activeRow.value) {
    return;
  }
  activeConsumptions.value.push({
    ownerType: 'B',
    quantity: 1,
  });
  await syncConsumptions();
}

/** 删除消耗行 */
async function handleDeleteConsumption(row: MeasurementConsumptionRow) {
  const index = activeConsumptions.value.indexOf(row);
  if (index !== -1) {
    activeConsumptions.value.splice(index, 1);
  }
  await syncConsumptions();
}

/** 消耗材料变更（A 含 WORK，B 默认仅 MATERIAL） */
function handleConsumptionMaterialChange(
  item: StockSelectableItem | undefined,
  row: MeasurementConsumptionRow,
) {
  if (!item?.itemId) {
    row.itemSource = undefined;
    row.itemId = undefined;
    row.boqItemId = undefined;
    row.itemCode = undefined;
    row.itemName = undefined;
    row.unit = undefined;
    return;
  }
  row.itemSource = item.itemSource;
  row.itemId = item.itemId;
  row.boqItemId = item.itemSource === 'PRICING' ? undefined : item.itemId;
  row.itemCode = item.itemCode;
  row.itemName = item.itemName;
  row.unit = item.stockUnit || item.unit;
}

/** 计算计价清单（合同内）剩余可计量合同量 */
function getPricingRemaining(
  item: ErpConstructionPricingApi.PricingItemSimple,
) {
  if (item.remainingQuantity !== undefined && item.remainingQuantity !== null) {
    return Number(item.remainingQuantity);
  }
  return Math.max(
    Number(item.quantity ?? 0) - Number(item.measuredQuantity ?? 0),
    0,
  );
}

/** 从统一口径「计价清单」添加手动明细行 */
async function handlePricingPick(
  picked: ErpConstructionPricingApi.PricingItemSimple,
) {
  if (rows.value.some((row) => row.pricingItemId === picked.id)) {
    message.warning('该计价项已在当前页签中');
    return;
  }
  const contractIn = picked.scopeType === 'CONTRACT_IN';
  const row: MeasurementManualRow = {
    _rowKey: nextManualRowKey(),
    workCategory: props.category,
    pricingSource: contractIn ? 'BOQ' : 'QUOTA',
    pricingItemId: picked.id,
    boqItemId: contractIn ? picked.boqItemId : undefined,
    quotaId: contractIn ? undefined : picked.legacyQuotaId,
    itemCode: picked.code,
    itemName: picked.name,
    spec: buildPricingSpecSummary(picked),
    material: picked.material,
    unit: picked.unit,
    unitPrice: Number(picked.unitPrice ?? 0),
    declaredQuantity: 0,
    remainingQuantity: contractIn ? getPricingRemaining(picked) : undefined,
    consumptions: [],
  };
  rows.value = [...rows.value, row];
  await syncGrid();
}

/** 应用 BOQ 清单快照 */
function applyBoqOption(
  row: MeasurementManualRow,
  option: ErpConstructionOwnerFinanceApi.BoqItemSimple,
) {
  row.boqItemId = option.id;
  row.quotaId = undefined;
  row.itemCode = option.itemCode;
  row.itemName = option.itemName;
  row.spec = option.spec;
  row.material = option.material;
  row.unit = option.unit;
  row.unitPrice = Number(option.unitPrice ?? 0);
  row.remainingQuantity = getBoqRemaining(option);
}

/** 应用定额快照 */
function applyQuotaOption(
  row: MeasurementManualRow,
  option: EngineeringQuotaSimple,
) {
  row.quotaId = option.id;
  row.boqItemId = undefined;
  row.itemCode = option.code;
  row.itemName = option.name;
  row.spec = option.spec;
  row.material = option.material;
  row.unit = option.unit;
  row.unitPrice = Number(option.unitPrice ?? 0);
  row.remainingQuantity = undefined;
}

/** 清空行内来源快照（切换计价来源/清空选择用） */
function clearRowSnapshot(row: MeasurementManualRow) {
  row.boqItemId = undefined;
  row.quotaId = undefined;
  row.itemCode = undefined;
  row.itemName = undefined;
  row.spec = undefined;
  row.material = undefined;
  row.unit = undefined;
  row.unitPrice = 0;
  row.remainingQuantity = undefined;
}

/** 行内切换计价来源（清空原来源快照） */
async function handleRowPricingSourceChange(row: MeasurementManualRow) {
  clearRowSnapshot(row);
  await syncGrid();
}

/** 单选值归一为数字 id */
function toOptionalId(value: unknown) {
  const raw = Array.isArray(value) ? value[0] : value;
  if (raw === undefined || raw === null || raw === '') {
    return undefined;
  }
  const id = Number(raw);
  return Number.isFinite(id) ? id : undefined;
}

/** 行内选择 BOQ 清单项 */
async function handleRowBoqChange(row: MeasurementManualRow, value?: unknown) {
  const boqItemId = toOptionalId(value);
  if (boqItemId === undefined) {
    clearRowSnapshot(row);
    await syncGrid();
    return;
  }
  const option = props.boqOptions.find((item) => item.id === boqItemId);
  if (!option) {
    return;
  }
  if (
    rows.value.some(
      (item) => item._rowKey !== row._rowKey && item.boqItemId === boqItemId,
    )
  ) {
    message.warning('该清单项已在当前页签中');
    clearRowSnapshot(row);
    await syncGrid();
    return;
  }
  applyBoqOption(row, option);
  await syncGrid();
}

/** 行内选择定额项 */
async function handleRowQuotaChange(
  row: MeasurementManualRow,
  value?: unknown,
) {
  const quotaId = toOptionalId(value);
  if (quotaId === undefined) {
    clearRowSnapshot(row);
    await syncGrid();
    return;
  }
  const option = props.quotaOptions.find((item) => item.id === quotaId);
  if (!option) {
    return;
  }
  if (
    rows.value.some(
      (item) => item._rowKey !== row._rowKey && item.quotaId === quotaId,
    )
  ) {
    message.warning('该定额项已在当前页签中');
    clearRowSnapshot(row);
    await syncGrid();
    return;
  }
  applyQuotaOption(row, option);
  await syncGrid();
}

/** 删除手动明细行 */
async function handleDeleteRow(row: MeasurementManualRow) {
  rows.value = rows.value.filter((item) => item._rowKey !== row._rowKey);
  if (activeRow.value === row) {
    activeRow.value = undefined;
    activeConsumptions.value = [];
    await syncConsumptions();
  }
  await syncGrid();
}

/** 校验手动行与材料消耗 */
function validate() {
  rows.value.forEach((row, index) => {
    const prefix = `第 ${index + 1} 行：`;
    if (!row.pricingItemId) {
      if (row.pricingSource === 'BOQ' && !row.boqItemId) {
        throw new Error(`${prefix}请选择合同清单项`);
      }
      if (row.pricingSource === 'QUOTA' && !row.quotaId) {
        throw new Error(`${prefix}请选择定额项`);
      }
    }
    const declared = Number(row.declaredQuantity ?? 0);
    if (!Number.isFinite(declared) || declared < 0) {
      throw new Error(`${prefix}申报数量必须大于等于 0`);
    }
    const keys = new Set<string>();
    (row.consumptions || []).forEach((consumption, cIndex) => {
      const cPrefix = `${prefix}消耗第 ${cIndex + 1} 行：`;
      const effectiveItemId = consumption.itemId ?? consumption.boqItemId;
      if (!effectiveItemId) {
        throw new Error(`${cPrefix}材料不能为空`);
      }
      if (!consumption.ownerType) {
        throw new Error(`${cPrefix}货主不能为空`);
      }
      const quantity = Number(consumption.quantity ?? 0);
      if (!Number.isFinite(quantity) || quantity <= 0) {
        throw new Error(`${cPrefix}消耗数量必须大于 0`);
      }
      const source =
        consumption.itemSource ||
        (consumption.ownerType === 'A' ? 'PRICING' : 'CATALOG');
      const key = `${source}-${effectiveItemId}-${consumption.ownerType}`;
      if (keys.has(key)) {
        throw new Error(`${cPrefix}同一材料同一货主重复`);
      }
      keys.add(key);
    });
  });
}

/** 组装保存请求中的手动明细 */
function getSaveItems(): ErpConstructionOwnerFinanceApi.MeasurementItemSaveReq[] {
  return rows.value.map((row) => ({
    workCategory: props.category,
    pricingSource: row.pricingSource,
    pricingItemId: row.pricingItemId,
    boqItemId: row.pricingSource === 'BOQ' ? row.boqItemId : undefined,
    quotaId: row.pricingSource === 'QUOTA' ? row.quotaId : undefined,
    unitPrice:
      row.pricingSource === 'BOQ' ? undefined : Number(row.unitPrice ?? 0),
    declaredQuantity: Number(row.declaredQuantity ?? 0),
    consumptions: (row.consumptions || []).map((consumption) => ({
      itemSource:
        consumption.itemSource ||
        (consumption.ownerType === 'A' ? 'PRICING' : 'CATALOG'),
      itemId: consumption.itemId ?? consumption.boqItemId,
      boqItemId: consumption.boqItemId,
      ownerType: consumption.ownerType,
      warehouseId: consumption.warehouseId,
      quantity: Number(consumption.quantity ?? 0),
      remark: consumption.remark,
    })),
    remark: row.remark,
  }));
}

defineExpose({ getSaveItems, validate });
</script>

<template>
  <div>
    <div class="mb-3">
      <PricingItemPicker
        :options="pricingOptions"
        :disabled="!projectId || !contractId"
        action-text="添加到明细"
        @select="handlePricingPick"
      />
    </div>
    <ItemGrid class="w-full">
      <template #pricingSource="{ row }">
        <span v-if="row.pricingItemId">
          {{ row.pricingSource === 'BOQ' ? '合同内' : '合同外' }}
        </span>
        <Select
          v-else-if="isNewInstall"
          v-model:value="row.pricingSource"
          :options="MANUAL_PRICING_SOURCE_OPTIONS"
          class="w-full"
          @change="handleRowPricingSourceChange(row)"
        />
        <span v-else>{{ getPricingSourceLabel(row.pricingSource) }}</span>
      </template>
      <template #unitPrice="{ row }">
        <InputNumber
          v-if="row.pricingSource !== 'BOQ'"
          v-model:value="row.unitPrice"
          :min="0"
          :precision="4"
          :step="0.01"
          class="w-full"
          placeholder="合同外价可微调"
        />
        <span v-else>{{ formatMoney(row.unitPrice) }}</span>
      </template>
      <template #item="{ row }">
        <span v-if="row.pricingItemId">
          {{ [row.itemCode, row.itemName].filter(Boolean).join(' ') }}
        </span>
        <Select
          v-else-if="row.pricingSource === 'BOQ'"
          v-model:value="row.boqItemId"
          :options="boqSelectOptions"
          :disabled="!boqSelectOptions.length"
          show-search
          allow-clear
          class="w-full"
          :placeholder="
            boqSelectOptions.length ? '请选择合同清单项' : '请先选择项目与合同'
          "
          @change="handleRowBoqChange(row, $event)"
        />
        <Select
          v-else
          v-model:value="row.quotaId"
          :options="quotaSelectOptions"
          :disabled="!quotaSelectOptions.length"
          show-search
          allow-clear
          class="w-full"
          :placeholder="
            quotaSelectOptions.length ? '请选择定额项' : '暂无启用定额'
          "
          @change="handleRowQuotaChange(row, $event)"
        />
      </template>
      <template #remainingQuantity="{ row }">
        <span v-if="row.pricingSource === 'BOQ'">
          {{
            row.remainingQuantity === undefined
              ? '-'
              : formatMoney(row.remainingQuantity)
          }}
          <span v-if="isOverRemaining(row)" class="ml-1 text-red-500">
            已超出
          </span>
        </span>
        <span v-else>-</span>
      </template>
      <template #declaredQuantity="{ row }">
        <div>
          <InputNumber
            v-model:value="row.declaredQuantity"
            :min="0"
            :precision="4"
            :step="0.0001"
            class="w-full"
            placeholder="申报数量"
          />
          <div v-if="isOverRemaining(row)" class="text-xs text-red-500">
            超出剩余可计量合同量，保存时请确认
          </div>
        </div>
      </template>
      <template #declaredAmount="{ row }">
        {{
          formatMoney(
            Number(row.declaredQuantity ?? 0) * Number(row.unitPrice ?? 0),
          )
        }}
      </template>
      <template #remark="{ row }">
        <Input v-model:value="row.remark" class="w-full" placeholder="备注" />
      </template>
      <template #actions="{ row }">
        <TableAction
          :actions="[
            {
              label: '消耗',
              type: 'link',
              onClick: handleOpenConsumptions.bind(null, row),
            },
            {
              label: '删除',
              type: 'link',
              danger: true,
              popConfirm: {
                title: '确认删除该计量明细吗？',
                confirm: handleDeleteRow.bind(null, row),
              },
            },
          ]"
        />
      </template>
    </ItemGrid>

    <div v-if="activeRow" class="mt-4 rounded border p-3">
      <div class="mb-2 flex items-center justify-between">
        <span class="font-medium">
          材料消耗：{{ activeRow.itemCode }} {{ activeRow.itemName }}
        </span>
        <Button size="small" @click="handleAddConsumption">添加消耗</Button>
      </div>
      <ConsumptionGrid class="w-full">
        <template #boqItemId="{ row }">
          <StockItemSelect
            :value="row.itemId ?? row.boqItemId"
            :item-source="row.itemSource"
            :project-id="projectId"
            :contract-id="contractId"
            :owner-type="row.ownerType || 'B'"
            :include-work="row.ownerType === 'A'"
            placeholder="请选择材料"
            @change="handleConsumptionMaterialChange($event, row)"
          />
        </template>
        <template #ownerType="{ row }">
          <Select
            v-model:value="row.ownerType"
            :options="[
              { label: '甲供', value: 'A' },
              { label: '乙自购', value: 'B' },
            ]"
            class="w-full"
            @change="
              () => {
                row.itemId = undefined;
                row.boqItemId = undefined;
                row.itemSource = row.ownerType === 'A' ? 'PRICING' : 'CATALOG';
                row.unit = undefined;
              }
            "
          />
        </template>
        <template #quantity="{ row }">
          <InputNumber
            v-model:value="row.quantity"
            :min="0"
            :precision="4"
            :step="0.0001"
            class="w-full"
            placeholder="消耗数量"
          />
        </template>
        <template #remark="{ row }">
          <Input v-model:value="row.remark" class="w-full" placeholder="备注" />
        </template>
        <template #actions="{ row }">
          <TableAction
            :actions="[
              {
                label: '删除',
                type: 'link',
                danger: true,
                popConfirm: {
                  title: '确认删除该消耗行吗？',
                  confirm: handleDeleteConsumption.bind(null, row),
                },
              },
            ]"
          />
        </template>
      </ConsumptionGrid>
    </div>
  </div>
</template>
