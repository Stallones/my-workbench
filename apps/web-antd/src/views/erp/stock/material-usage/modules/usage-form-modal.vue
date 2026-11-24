<script lang="ts" setup>
import type { ErpStockAuxConsumeApi } from '#/api/erp/stock/aux-consume';
import type { ErpWarehouseApi } from '#/api/erp/stock/warehouse';
import type { SelectOptionItem } from '#/views/erp/stock/shared/owner-workbench';
import type { StockSelectableItem } from '#/views/erp/stock/shared/stock-item-select.vue';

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
import dayjs from 'dayjs';

import { createAuxConsume } from '#/api/erp/stock/aux-consume';
import { getStockAvailable } from '#/api/erp/stock/ledger';
import { getWarehouseSimpleList } from '#/api/erp/stock/warehouse';
import {
  fetchProjectSimpleListCached,
  resolveDefaultProjectId,
} from '#/views/erp/construction/shared/use-default-project';
import { loadProjectWarehouseOptions } from '#/views/erp/stock/shared/owner-workbench';
import StockItemSelect from '#/views/erp/stock/shared/stock-item-select.vue';

interface UsageRow {
  _rowKey: string;
  actualRemainCount?: number;
  bookCount?: number;
  catalogId?: number;
  consumeCount?: number;
  itemName?: string;
  unit?: string;
}

const emit = defineEmits(['success']);

const OP_TYPE_OPTIONS = [
  { label: '直接领用消耗', value: 'DIRECT_USE' },
  { label: '实盘余量核销', value: 'PHYSICAL_ADJUST' },
  { label: '批量标记用完', value: 'MARK_EMPTY' },
];

const projectOptions = ref<SelectOptionItem[]>([]);
const warehouseOptions = ref<SelectOptionItem[]>([]);
const allWarehouses = ref<ErpWarehouseApi.Warehouse[]>([]);

const projectId = ref<number>();
const warehouseId = ref<number>();
const bizDate = ref<string>();
const opType = ref('DIRECT_USE');
const remark = ref('');
const rows = ref<UsageRow[]>([]);

let rowKeySeed = 0;

function nextRowKey() {
  rowKeySeed += 1;
  return `usage-row-${rowKeySeed}`;
}

const isDirectUse = computed(() => opType.value === 'DIRECT_USE');
const isMarkEmpty = computed(() => opType.value === 'MARK_EMPTY');

const canSubmit = computed(() => {
  if (!projectId.value || !warehouseId.value || rows.value.length === 0) {
    return false;
  }
  return rows.value.every((row) => {
    if (!row.catalogId) {
      return false;
    }
    const book = Number(row.bookCount ?? 0);
    if (book <= 0) {
      return false;
    }
    if (isDirectUse.value) {
      const qty = Number(row.consumeCount ?? 0);
      return qty > 0 && qty <= book;
    }
    if (isMarkEmpty.value) {
      return true;
    }
    const remain = Number(row.actualRemainCount ?? -1);
    return remain >= 0 && remain < book;
  });
});

watch(opType, (val) => {
  for (const row of rows.value) {
    if (val === 'MARK_EMPTY') {
      row.actualRemainCount = 0;
      row.consumeCount = row.bookCount;
    } else if (val === 'DIRECT_USE') {
      row.consumeCount =
        row.bookCount && row.bookCount >= 1 ? 1 : row.bookCount;
      row.actualRemainCount = undefined;
    } else {
      row.actualRemainCount = 0;
      row.consumeCount = undefined;
    }
  }
});

watch([projectId, warehouseId], () => {
  for (const row of rows.value) {
    if (row.catalogId) {
      void refreshBookCount(row);
    }
  }
});

async function loadProjectWarehouses(pid?: number) {
  const { options, autoWarehouseId } = await loadProjectWarehouseOptions(
    pid,
    allWarehouses.value,
  );
  warehouseOptions.value = options;
  if (autoWarehouseId !== undefined) {
    warehouseId.value = autoWarehouseId;
  } else if (
    warehouseId.value !== undefined &&
    !options.some((item) => item.value === warehouseId.value)
  ) {
    warehouseId.value = options[0]?.value;
  }
}

async function handleProjectChange(val: unknown) {
  const nextId = typeof val === 'number' ? val : undefined;
  projectId.value = nextId;
  await loadProjectWarehouses(nextId);
}

function addRow() {
  rows.value.push({
    _rowKey: nextRowKey(),
    actualRemainCount: 0,
    consumeCount: undefined,
  });
}

function removeRow(index: number) {
  rows.value.splice(index, 1);
}

async function refreshBookCount(row: UsageRow) {
  if (!row.catalogId || !projectId.value || !warehouseId.value) {
    row.bookCount = undefined;
    return;
  }
  const available = await getStockAvailable({
    itemSource: 'CATALOG',
    itemId: row.catalogId,
    ownerType: 'B',
    projectId: projectId.value,
    warehouseId: warehouseId.value,
  });
  row.bookCount = available;
  if (isDirectUse.value) {
    row.consumeCount = available > 0 ? Math.min(1, available) : 0;
  } else {
    row.actualRemainCount = 0;
  }
}

async function handleItemChange(
  item: StockSelectableItem | undefined,
  row: UsageRow,
) {
  row.catalogId = item?.itemId;
  row.itemName = item?.itemName;
  row.unit = item?.stockUnit || item?.unit;
  await refreshBookCount(row);
}

function resolveRemainPreview(row: UsageRow): number | undefined {
  if (row.bookCount === undefined) {
    return undefined;
  }
  if (isDirectUse.value) {
    return Math.max(row.bookCount - Number(row.consumeCount || 0), 0);
  }
  if (isMarkEmpty.value) {
    return 0;
  }
  return row.actualRemainCount;
}

function resolveConsumePreview(row: UsageRow): number | undefined {
  if (row.bookCount === undefined) {
    return undefined;
  }
  if (isDirectUse.value) {
    return row.consumeCount;
  }
  if (isMarkEmpty.value) {
    return row.bookCount;
  }
  return Math.max(row.bookCount - Number(row.actualRemainCount || 0), 0);
}

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    if (!canSubmit.value) {
      message.warning('请完整填写项目、现场仓、B 料明细及有效的消耗数量');
      return;
    }
    const seen = new Set<number>();
    for (const row of rows.value) {
      if (row.catalogId && seen.has(row.catalogId)) {
        message.warning(`物料 ${row.itemName || row.catalogId} 重复选择`);
        return;
      }
      if (row.catalogId) {
        seen.add(row.catalogId);
      }
    }
    modalApi.lock();
    try {
      const resolveActualRemain = (row: UsageRow) => {
        if (isDirectUse.value) {
          return undefined;
        }
        return isMarkEmpty.value ? 0 : row.actualRemainCount;
      };
      const payload: ErpStockAuxConsumeApi.AuxConsumeSaveReq = {
        projectId: projectId.value!,
        warehouseId: warehouseId.value!,
        bizDate: bizDate.value,
        opType: opType.value,
        remark: remark.value.trim() || undefined,
        items: rows.value.map((row) => ({
          catalogId: row.catalogId!,
          consumeCount: isDirectUse.value ? row.consumeCount : undefined,
          actualRemainCount: resolveActualRemain(row),
        })),
      };
      await createAuxConsume(payload);
      message.success('物料使用登记成功，库存数量已扣减');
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
    const [projects, warehouses] = await Promise.all([
      fetchProjectSimpleListCached(),
      getWarehouseSimpleList(),
    ]);
    projectOptions.value = projects.flatMap((item) =>
      item.id === undefined ? [] : [{ label: item.name, value: item.id }],
    );
    allWarehouses.value = warehouses;
    const defaultProjectId = resolveDefaultProjectId(projects);
    projectId.value = defaultProjectId ?? projects[0]?.id;
    warehouseId.value = undefined;
    await loadProjectWarehouses(projectId.value);
    opType.value = 'DIRECT_USE';
    bizDate.value = dayjs().format('YYYY-MM-DD');
    remark.value = '';
    rows.value = [];
    addRow();
  },
});
</script>

<template>
  <Modal title="新增物料使用登记" class="w-3/4" :close-on-click-modal="false">
    <div class="grid grid-cols-4 gap-3">
      <div>
        <div class="mb-1 text-xs text-muted-foreground">
          <span class="text-red-500">*</span> 项目
        </div>
        <Select
          :value="projectId"
          :options="projectOptions"
          show-search
          option-filter-prop="label"
          class="w-full"
          placeholder="请选择项目"
          @change="handleProjectChange"
        />
      </div>
      <div>
        <div class="mb-1 text-xs text-muted-foreground">
          <span class="text-red-500">*</span> 现场仓
        </div>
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
        <div class="mb-1 text-xs text-muted-foreground">
          <span class="text-red-500">*</span> 登记方式
        </div>
        <Select
          v-model:value="opType"
          :options="OP_TYPE_OPTIONS"
          class="w-full"
        />
      </div>
      <div>
        <div class="mb-1 text-xs text-muted-foreground">使用日期</div>
        <DatePicker
          v-model:value="bizDate"
          value-format="YYYY-MM-DD"
          class="w-full"
        />
      </div>
    </div>

    <div class="mt-2">
      <div class="mb-1 text-xs text-muted-foreground">备注</div>
      <Input
        v-model:value="remark"
        placeholder="如：施工一队管道焊接领用 / 月底盘点消耗"
      />
    </div>

    <div class="mt-3">
      <div class="mb-2 flex items-center justify-between">
        <span class="text-sm font-medium text-foreground">
          物料消耗明细（从物料清单选择 B 料）
        </span>
        <Button type="dashed" size="small" @click="addRow">添加物料</Button>
      </div>
      <table class="w-full border border-border text-sm">
        <thead class="bg-muted/50 text-xs text-muted-foreground">
          <tr>
            <th class="border-b border-border px-2 py-1.5 text-left">
              物料清单物料
            </th>
            <th class="w-20 border-b border-border px-2 py-1.5 text-center">
              单位
            </th>
            <th class="w-28 border-b border-border px-2 py-1.5 text-right">
              当前结存
            </th>
            <th class="w-36 border-b border-border px-2 py-1.5 text-right">
              {{ isDirectUse ? '本次使用数量' : '实盘余量' }}
            </th>
            <th class="w-28 border-b border-border px-2 py-1.5 text-right">
              {{ isDirectUse ? '预计余量' : '本次消耗' }}
            </th>
            <th class="w-16 border-b border-border px-2 py-1.5 text-center">
              操作
            </th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="(row, idx) in rows"
            :key="row._rowKey"
            class="border-t border-border"
          >
            <td class="px-2 py-1.5">
              <StockItemSelect
                :value="row.catalogId"
                :project-id="projectId"
                owner-type="B"
                :include-work="false"
                placeholder="请选择物料清单物料"
                @change="handleItemChange($event, row)"
              />
            </td>
            <td class="px-2 py-1.5 text-center text-xs text-muted-foreground">
              {{ row.unit || '-' }}
            </td>
            <td class="px-2 py-1.5 text-right">
              {{
                row.bookCount === undefined
                  ? '-'
                  : erpCountInputFormatter(row.bookCount)
              }}
            </td>
            <td class="px-2 py-1.5 text-right">
              <InputNumber
                v-if="isDirectUse"
                v-model:value="row.consumeCount"
                :min="0.1"
                :max="row.bookCount"
                :precision="1"
                class="w-32"
              />
              <InputNumber
                v-else
                v-model:value="row.actualRemainCount"
                :disabled="isMarkEmpty"
                :min="0"
                :precision="1"
                class="w-32"
              />
            </td>
            <td class="px-2 py-1.5 text-right font-medium text-primary">
              {{
                (isDirectUse
                  ? resolveRemainPreview(row)
                  : resolveConsumePreview(row)) !== undefined
                  ? erpCountInputFormatter(
                      isDirectUse
                        ? resolveRemainPreview(row)
                        : resolveConsumePreview(row),
                    )
                  : '-'
              }}
            </td>
            <td class="px-2 py-1.5 text-center">
              <Button type="link" danger size="small" @click="removeRow(idx)">
                移除
              </Button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </Modal>
</template>
