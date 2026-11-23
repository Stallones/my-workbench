<script lang="ts" setup>
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';
import type { StockSelectableItem } from '../../../../stock/shared/stock-item-select.vue';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import {
  Button,
  Input,
  InputNumber,
  message,
  Select,
  Table,
} from 'ant-design-vue';

import {
  getMeasurement,
  updateMeasurementConsumptions,
} from '#/api/erp/construction/owner-finance';

import StockItemSelect from '../../../../stock/shared/stock-item-select.vue';
import { MEASUREMENT_STATUS } from '../../owner-constants';
import { getWorkCategoryLabel } from '../data';

interface ConsumptionDraftRow {
  _key: number;
  sourceItemId?: number;
  itemSource?: string;
  itemId?: number;
  boqItemId?: number;
  ownerType: string;
  warehouseId?: number;
  quantity: number;
  remark?: string;
  itemCode?: string;
  itemName?: string;
  unit?: string;
}

const emit = defineEmits(['success']);

const measurement = ref<ErpConstructionOwnerFinanceApi.Measurement>();
const rows = ref<ConsumptionDraftRow[]>([]);
let rowSeq = 0;

/** 计量行下拉：包含手工行与变更/返工来源单行 */
const itemOptions = computed(() =>
  (measurement.value?.items ?? [])
    .filter((item) => item.id !== undefined)
    .map((item) => ({
      label: [
        getWorkCategoryLabel(item.workCategory ?? 'NEW_INSTALL'),
        item.sourceDocNo,
        item.itemCode,
        item.itemName,
      ]
        .filter(Boolean)
        .join(' · '),
      value: item.id as number,
    })),
);

/** 已有消耗行的仓库必须保持一致，新增行沿用同一现场仓 */
const sharedWarehouseId = computed(
  () => rows.value.find((row) => row.warehouseId)?.warehouseId,
);

const columns = [
  { key: 'sourceItemId', title: '计量行', width: 320 },
  { key: 'boqItemId', title: '材料', width: 260 },
  { key: 'ownerType', title: '货主', width: 110 },
  { key: 'quantity', title: '消耗数量', width: 140 },
  { dataIndex: 'unit', key: 'unit', title: '单位', width: 80 },
  { key: 'remark', title: '备注', width: 200 },
  { key: 'actions', title: '操作', width: 70 },
];

function toDraftRow(
  consumption: ErpConstructionOwnerFinanceApi.MeasurementConsumption,
): ConsumptionDraftRow {
  const ownerType = consumption.ownerType ?? 'B';
  return {
    _key: ++rowSeq,
    sourceItemId: consumption.sourceItemId,
    itemSource:
      consumption.itemSource || (ownerType === 'A' ? 'PRICING' : 'CATALOG'),
    itemId: consumption.itemId ?? consumption.boqItemId,
    boqItemId: consumption.boqItemId,
    ownerType,
    warehouseId: consumption.warehouseId,
    quantity: Number(consumption.quantity ?? 0),
    remark: consumption.remark,
    itemCode: consumption.itemCode,
    itemName: consumption.itemName,
    unit: consumption.unit,
  };
}

async function loadMeasurement(id: number) {
  const detail = await getMeasurement(id);
  measurement.value = detail;
  if (
    detail.status !== MEASUREMENT_STATUS.DRAFT &&
    detail.status !== MEASUREMENT_STATUS.DECLARED
  ) {
    rows.value = [];
    message.warning('仅草稿或已申报状态的计量单可维护材料消耗');
    return;
  }
  const loaded: ConsumptionDraftRow[] = [];
  for (const item of detail.items ?? []) {
    for (const consumption of item.consumptions ?? []) {
      loaded.push(toDraftRow({ ...consumption, sourceItemId: item.id }));
    }
  }
  rows.value = loaded;
}

function handleAddRow() {
  rows.value.push({
    _key: ++rowSeq,
    sourceItemId: itemOptions.value[0]?.value,
    itemSource: 'CATALOG',
    ownerType: 'B',
    warehouseId: sharedWarehouseId.value,
    quantity: 1,
    remark: '',
  });
}

function handleRemoveRow(row: ConsumptionDraftRow) {
  rows.value = rows.value.filter((item) => item._key !== row._key);
}

function handleOwnerTypeChange(row: ConsumptionDraftRow) {
  row.itemSource = row.ownerType === 'A' ? 'PRICING' : 'CATALOG';
  row.itemId = undefined;
  row.boqItemId = undefined;
  row.itemCode = undefined;
  row.itemName = undefined;
  row.unit = undefined;
}

function handleMaterialChange(
  item: StockSelectableItem | undefined,
  row: ConsumptionDraftRow,
) {
  if (!item?.itemId) {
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

function validateRows() {
  const keys = new Set<string>();
  rows.value.forEach((row, index) => {
    const prefix = `第 ${index + 1} 行：`;
    if (!row.sourceItemId) {
      throw new Error(`${prefix}请选择计量行`);
    }
    const effectiveItemId = row.itemId ?? row.boqItemId;
    if (!effectiveItemId) {
      throw new Error(`${prefix}请选择材料`);
    }
    if (row.ownerType !== 'A' && row.ownerType !== 'B') {
      throw new Error(`${prefix}货主必须为甲供或乙自购`);
    }
    const quantity = Number(row.quantity ?? 0);
    if (!Number.isFinite(quantity) || quantity <= 0) {
      throw new Error(`${prefix}消耗数量必须大于 0`);
    }
    const source =
      row.itemSource || (row.ownerType === 'A' ? 'PRICING' : 'CATALOG');
    const key = `${row.sourceItemId}-${source}-${effectiveItemId}-${row.ownerType}`;
    if (keys.has(key)) {
      throw new Error(`${prefix}同一计量行、材料与货主重复`);
    }
    keys.add(key);
  });
  const sourceItemIds = new Set(itemOptions.value.map((item) => item.value));
  rows.value.forEach((row, index) => {
    if (row.sourceItemId && !sourceItemIds.has(row.sourceItemId)) {
      throw new Error(`第 ${index + 1} 行：计量行已失效，请重新选择`);
    }
  });
}

function getErrorMessage(error: unknown, fallback = '操作失败') {
  return error instanceof Error ? error.message : fallback;
}

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    if (!measurement.value?.id) {
      return;
    }
    try {
      validateRows();
    } catch (error) {
      message.error(getErrorMessage(error, '材料消耗校验失败'));
      return;
    }
    modalApi.lock();
    try {
      await updateMeasurementConsumptions({
        measurementId: measurement.value.id,
        items: rows.value.map((row) => ({
          sourceItemId: row.sourceItemId as number,
          itemSource:
            row.itemSource || (row.ownerType === 'A' ? 'PRICING' : 'CATALOG'),
          itemId: (row.itemId ?? row.boqItemId) as number,
          boqItemId: row.boqItemId,
          ownerType: row.ownerType,
          warehouseId: row.warehouseId,
          quantity: Number(row.quantity ?? 0),
          remark: row.remark,
        })),
      });
      await modalApi.close();
      emit('success');
      message.success('材料消耗已保存');
    } catch (error) {
      message.error(getErrorMessage(error, '材料消耗保存失败'));
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      measurement.value = undefined;
      rows.value = [];
      return;
    }
    const data = (modalApi.getData() as { id?: number }) ?? {};
    if (!data.id) {
      return;
    }
    modalApi.lock();
    try {
      await loadMeasurement(data.id);
    } catch (error) {
      message.error(getErrorMessage(error, '加载计量明细失败'));
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal
    :title="
      measurement ? `材料消耗维护 - ${measurement.no ?? ''}` : '材料消耗维护'
    "
    class="w-4/5"
  >
    <div class="mx-3 mb-3 flex flex-wrap items-center justify-between gap-2">
      <span class="text-xs text-gray-500">
        可对装新、拆除、签证变更、返工计量行录入材料消耗；同一计量行、材料、货主只能一行。
        保存后按计量单整体替换草稿消耗行。
      </span>
      <Button type="primary" @click="handleAddRow">添加消耗行</Button>
    </div>
    <Table
      :columns="columns"
      :data-source="rows"
      :pagination="false"
      bordered
      row-key="_key"
      size="small"
    >
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'sourceItemId'">
          <Select
            v-model:value="record.sourceItemId"
            :options="itemOptions"
            :disabled="itemOptions.length === 0"
            class="w-full"
            option-filter-prop="label"
            placeholder="请选择计量行"
            show-search
          />
        </template>
        <template v-else-if="column.key === 'boqItemId'">
          <StockItemSelect
            :value="record.itemId ?? record.boqItemId"
            :item-source="record.itemSource"
            :contract-id="measurement?.contractId"
            :include-work="record.ownerType === 'A'"
            :owner-type="record.ownerType === 'A' ? 'A' : 'B'"
            :project-id="measurement?.projectId"
            placeholder="请选择材料"
            @change="
              handleMaterialChange($event, record as ConsumptionDraftRow)
            "
          />
        </template>
        <template v-else-if="column.key === 'ownerType'">
          <Select
            v-model:value="record.ownerType"
            :options="[
              { label: '甲供', value: 'A' },
              { label: '乙自购', value: 'B' },
            ]"
            class="w-full"
            @change="handleOwnerTypeChange(record as ConsumptionDraftRow)"
          />
        </template>
        <template v-else-if="column.key === 'quantity'">
          <InputNumber
            v-model:value="record.quantity"
            :min="0"
            :precision="4"
            :step="0.0001"
            class="w-full"
            placeholder="消耗数量"
          />
        </template>
        <template v-else-if="column.key === 'remark'">
          <Input
            v-model:value="record.remark"
            class="w-full"
            placeholder="备注"
          />
        </template>
        <template v-else-if="column.key === 'actions'">
          <Button
            danger
            size="small"
            type="link"
            @click="handleRemoveRow(record as ConsumptionDraftRow)"
          >
            删除
          </Button>
        </template>
      </template>
    </Table>
    <div
      v-if="rows.length === 0"
      class="py-8 text-center text-sm text-gray-500"
    >
      暂无材料消耗，点击「添加消耗行」录入。
    </div>
  </Modal>
</template>
