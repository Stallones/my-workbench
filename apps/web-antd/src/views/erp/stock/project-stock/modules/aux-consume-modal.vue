<script lang="ts" setup>
import type { ErpStockAuxConsumeApi } from '#/api/erp/stock/aux-consume';
import type { StockSelectableItem } from '../../shared/stock-item-select.vue';

import { computed, ref, watch } from 'vue';

import { useVbenModal } from '@vben/common-ui';
import { erpCountInputFormatter } from '@vben/utils';

import {
  Button,
  DatePicker,
  Input,
  InputNumber,
  message,
  Select,
} from 'ant-design-vue';

import { getProjectSimpleList } from '#/api/erp/construction/project';
import { createAuxConsume } from '#/api/erp/stock/aux-consume';
import { getStockAvailable } from '#/api/erp/stock/ledger';
import { getWarehouseSimpleList } from '#/api/erp/stock/warehouse';

import StockItemSelect from '../../shared/stock-item-select.vue';

interface Row {
  catalogId?: number;
  boqItemId?: number;
  itemName?: string;
  unit?: string;
  bookCount?: number;
  actualRemainCount: number;
}

const emit = defineEmits(['success']);

const opTypeOptions = [
  { label: '批量标记用完', value: 'MARK_EMPTY' },
  { label: '实盘余量核销', value: 'PHYSICAL_ADJUST' },
];

const projectOptions = ref<Array<{ label: string; value: number }>>([]);
const warehouseOptions = ref<Array<{ label: string; value: number }>>([]);
const projectId = ref<number>();
const warehouseId = ref<number>();
const bizDate = ref<string>();
const opType = ref('MARK_EMPTY');
const remark = ref('');
const rows = ref<Row[]>([]);

const canSubmit = computed(
  () =>
    !!projectId.value &&
    !!warehouseId.value &&
    rows.value.length > 0 &&
    rows.value.every(
      (row) =>
        !!(row.catalogId ?? row.boqItemId) &&
        (opType.value === 'MARK_EMPTY' ||
          (row.actualRemainCount !== undefined && row.actualRemainCount >= 0)),
    ),
);

/** 切换为标记用完时统一将实盘余量归零 */
watch(opType, (value) => {
  if (value === 'MARK_EMPTY') {
    for (const row of rows.value) {
      row.actualRemainCount = 0;
    }
  }
});

async function loadOptions() {
  if (projectOptions.value.length === 0) {
    const projects = await getProjectSimpleList();
    projectOptions.value = projects.map((item) => ({
      label: item.name,
      value: item.id!,
    }));
  }
  if (warehouseOptions.value.length === 0) {
    const warehouses = await getWarehouseSimpleList();
    warehouseOptions.value = warehouses.map((item) => ({
      label: item.name,
      value: item.id!,
    }));
  }
}

function addRow(catalogId?: number, itemName?: string, unit?: string) {
  rows.value.push({
    catalogId,
    boqItemId: catalogId,
    actualRemainCount: 0,
    itemName,
    unit,
  });
  if (catalogId && projectId.value && warehouseId.value) {
    void refreshBookCount(rows.value[rows.value.length - 1] as Row);
  }
}

function removeRow(index: number) {
  rows.value.splice(index, 1);
}

async function refreshBookCount(row: Row) {
  const effectiveId = row.catalogId ?? row.boqItemId;
  if (!effectiveId || !projectId.value || !warehouseId.value) {
    row.bookCount = undefined;
    return;
  }
  row.bookCount = await getStockAvailable({
    itemSource: 'CATALOG',
    itemId: effectiveId,
    ownerType: 'B',
    projectId: projectId.value,
    warehouseId: warehouseId.value,
  });
}

async function handleItemChange(
  item: StockSelectableItem | undefined,
  row: Row,
) {
  row.catalogId = item?.itemId;
  row.boqItemId = item?.itemId;
  row.itemName = item?.itemName;
  row.unit = item?.stockUnit || item?.unit;
  row.actualRemainCount = 0;
  await refreshBookCount(row);
}

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    if (!canSubmit.value) {
      message.warning('请完整填写核销项目、现场仓和物料行');
      return;
    }
    modalApi.lock();
    try {
      const data: ErpStockAuxConsumeApi.AuxConsumeSaveReq = {
        projectId: projectId.value!,
        warehouseId: warehouseId.value!,
        bizDate: bizDate.value,
        opType: opType.value,
        remark: remark.value,
        items: rows.value.map((row) => ({
          catalogId: (row.catalogId ?? row.boqItemId)!,
          actualRemainCount:
            opType.value === 'MARK_EMPTY' ? 0 : row.actualRemainCount,
        })),
      };
      await createAuxConsume(data);
      message.success('辅材核销成功，库存数量账已扣减');
      await modalApi.close();
      emit('success');
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      rows.value = [];
      return;
    }
    const data = modalApi.getData() as {
      boqItemId?: number;
      catalogId?: number;
      itemId?: number;
      itemName?: string;
      items?: Array<{
        boqItemId?: number;
        catalogId?: number;
        itemId?: number;
        itemName?: string;
        unit?: string;
      }>;
      opType?: string;
      projectId?: number;
      unit?: string;
      warehouseId?: number;
    };
    await loadOptions();
    projectId.value = data.projectId;
    warehouseId.value = data.warehouseId;
    opType.value = data.opType || 'MARK_EMPTY';
    remark.value = '';
    bizDate.value = undefined;
    rows.value = [];
    if (data.items && data.items.length > 0) {
      for (const item of data.items) {
        addRow(
          item.catalogId ?? item.itemId ?? item.boqItemId,
          item.itemName,
          item.unit,
        );
      }
    } else if (data.catalogId || data.itemId || data.boqItemId) {
      addRow(
        data.catalogId ?? data.itemId ?? data.boqItemId,
        data.itemName,
        data.unit,
      );
    }
  },
});
</script>

<template>
  <Modal
    title="乙供辅材核销（只扣数量账）"
    class="w-3/4"
    :close-on-click-modal="false"
  >
    <div class="grid grid-cols-4 gap-3">
      <div>
        <div class="mb-1 text-xs text-muted-foreground">项目</div>
        <Select
          v-model:value="projectId"
          :options="projectOptions"
          show-search
          option-filter-prop="label"
          class="w-full"
          placeholder="请选择项目"
        />
      </div>
      <div>
        <div class="mb-1 text-xs text-muted-foreground">现场仓</div>
        <Select
          v-model:value="warehouseId"
          :options="warehouseOptions"
          show-search
          option-filter-prop="label"
          class="w-full"
          placeholder="请选择现场仓"
        />
      </div>
      <div>
        <div class="mb-1 text-xs text-muted-foreground">核销方式</div>
        <Select
          v-model:value="opType"
          :options="opTypeOptions"
          class="w-full"
        />
      </div>
      <div>
        <div class="mb-1 text-xs text-muted-foreground">业务日期</div>
        <DatePicker
          v-model:value="bizDate"
          value-format="YYYY-MM-DD"
          class="w-full"
        />
      </div>
    </div>
    <div class="mt-2">
      <Input v-model:value="remark" placeholder="备注（可选）" />
    </div>
    <div class="mt-3">
      <div class="mb-2 flex items-center justify-between">
        <div class="text-sm font-medium">核销明细（仅 B 料）</div>
        <Button size="small" @click="addRow()">添加物料</Button>
      </div>
      <div class="overflow-x-auto rounded border border-border">
        <table class="w-full text-sm">
          <thead class="bg-muted">
            <tr>
              <th class="px-2 py-2 text-left">物料</th>
              <th class="px-2 py-2 text-right">账面结存</th>
              <th class="px-2 py-2 text-right">实盘余量</th>
              <th class="px-2 py-2 text-right">核销数量</th>
              <th class="px-2 py-2 text-center">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="(row, index) in rows" :key="index" class="border-t">
              <td class="px-2 py-1">
                <StockItemSelect
                  :value="row.catalogId ?? row.boqItemId"
                  item-source="CATALOG"
                  :project-id="projectId"
                  owner-type="B"
                  :include-work="false"
                  placeholder="请选择物料清单物料"
                  @change="handleItemChange($event, row)"
                />
              </td>
              <td class="px-2 py-1 text-right">
                {{ erpCountInputFormatter(row.bookCount) || '-' }}
              </td>
              <td class="px-2 py-1 text-right">
                <InputNumber
                  v-model:value="row.actualRemainCount"
                  :disabled="opType === 'MARK_EMPTY'"
                  :min="0"
                  :precision="6"
                  class="w-32"
                />
              </td>
              <td class="px-2 py-1 text-right">
                {{
                  row.bookCount === undefined
                    ? '-'
                    : erpCountInputFormatter(
                        Math.max(
                          row.bookCount - (row.actualRemainCount || 0),
                          0,
                        ),
                      )
                }}
              </td>
              <td class="px-2 py-1 text-center">
                <Button
                  type="link"
                  danger
                  size="small"
                  @click="removeRow(index)"
                >
                  删除
                </Button>
              </td>
            </tr>
            <tr v-if="rows.length === 0">
              <td
                colspan="5"
                class="px-2 py-6 text-center text-muted-foreground"
              >
                请点击「添加物料」选择需要核销的 B 料
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </Modal>
</template>
