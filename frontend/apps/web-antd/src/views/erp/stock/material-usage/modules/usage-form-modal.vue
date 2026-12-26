<script lang="ts" setup>
import type { ErpStockAuxConsumeApi } from '#/api/erp/stock/aux-consume';
import type { ErpWarehouseApi } from '#/api/erp/stock/warehouse';
import type { SelectOptionItem } from '#/views/erp/stock/shared/owner-workbench';

import { computed, ref, watch } from 'vue';

import { useVbenModal } from '@vben/common-ui';
import { erpCountInputFormatter } from '@vben/utils';

import {
  Button,
  DatePicker,
  Empty,
  Input,
  InputNumber,
  message,
  Select,
  Spin,
} from 'ant-design-vue';
import dayjs from 'dayjs';

import { createAuxConsume } from '#/api/erp/stock/aux-consume';
import { getProjectStockPage } from '#/api/erp/stock/ledger';
import { getWarehouseSimpleList } from '#/api/erp/stock/warehouse';
import {
  fetchProjectSimpleListCached,
  resolveDefaultProjectId,
} from '#/views/erp/construction/shared/use-default-project';
import { loadProjectWarehouseOptions } from '#/views/erp/stock/shared/owner-workbench';

interface StockTakeRow {
  actualRemainCount?: number;
  bookCount: number;
  catalogId: number;
  itemCode?: string;
  itemName?: string;
  spec?: string;
  unit?: string;
}

const emit = defineEmits(['success']);

const projectOptions = ref<SelectOptionItem[]>([]);
const warehouseOptions = ref<SelectOptionItem[]>([]);
const allWarehouses = ref<ErpWarehouseApi.Warehouse[]>([]);

const projectId = ref<number>();
const warehouseId = ref<number>();
const bizDate = ref<string>();
const remark = ref('');
const keyword = ref('');
const loadingStock = ref(false);
const rows = ref<StockTakeRow[]>([]);

let stockLoadSeq = 0;

function round1(val: number): number {
  return Number(val.toFixed(1));
}

function getRowConsume(row: StockTakeRow): number {
  const actual =
    row.actualRemainCount === undefined ? row.bookCount : row.actualRemainCount;
  return Math.max(round1(row.bookCount - Number(actual || 0)), 0);
}

const filteredRows = computed(() => {
  const kw = keyword.value.trim().toLowerCase();
  if (!kw) {
    return rows.value;
  }
  return rows.value.filter(
    (row) =>
      (row.itemName || '').toLowerCase().includes(kw) ||
      (row.itemCode || '').toLowerCase().includes(kw) ||
      (row.spec || '').toLowerCase().includes(kw),
  );
});

const changedRows = computed(() =>
  rows.value.filter((row) => {
    if (row.actualRemainCount === undefined || row.actualRemainCount === null) {
      return false;
    }
    const remain = Number(row.actualRemainCount);
    return remain >= 0 && remain < row.bookCount;
  }),
);

const hasInvalidRow = computed(() =>
  rows.value.some((row) => {
    if (row.actualRemainCount === undefined || row.actualRemainCount === null) {
      return true;
    }
    const remain = Number(row.actualRemainCount);
    return !Number.isFinite(remain) || remain < 0 || remain > row.bookCount;
  }),
);

const canSubmit = computed(
  () =>
    Boolean(projectId.value) &&
    Boolean(warehouseId.value) &&
    !loadingStock.value &&
    !hasInvalidRow.value &&
    changedRows.value.length > 0,
);

async function loadPositiveBStock() {
  const pid = projectId.value;
  const wid = warehouseId.value;
  const seq = ++stockLoadSeq;
  if (!pid || !wid) {
    rows.value = [];
    loadingStock.value = false;
    return;
  }
  loadingStock.value = true;
  try {
    const loaded: StockTakeRow[] = [];
    let pageNo = 1;
    const pageSize = 100;
    while (pageNo <= 50) {
      const page = await getProjectStockPage({
        pageNo,
        pageSize,
        projectId: pid,
        warehouseId: wid,
        ownerType: 'B',
        itemSource: 'CATALOG',
        onlyPositive: true,
      });
      if (seq !== stockLoadSeq) {
        return;
      }
      const list = page.list ?? [];
      for (const stock of list) {
        const catalogId = stock.itemId;
        const bookCount = Number(stock.count ?? 0);
        if (!catalogId || bookCount <= 0) {
          continue;
        }
        loaded.push({
          catalogId,
          itemCode: stock.itemCode,
          itemName: stock.itemName,
          spec: stock.spec,
          unit: stock.unit,
          bookCount,
          actualRemainCount: bookCount,
        });
      }
      if (list.length < pageSize || pageNo * pageSize >= (page.total || 0)) {
        break;
      }
      pageNo += 1;
    }
    if (seq === stockLoadSeq) {
      rows.value = loaded;
    }
  } finally {
    if (seq === stockLoadSeq) {
      loadingStock.value = false;
    }
  }
}

watch([projectId, warehouseId], () => {
  void loadPositiveBStock();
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
    warehouseId.value === undefined ||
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

function handleClearAll() {
  for (const row of rows.value) {
    row.actualRemainCount = 0;
  }
}

function handleResetAll() {
  for (const row of rows.value) {
    row.actualRemainCount = row.bookCount;
  }
}

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    if (hasInvalidRow.value) {
      message.warning('实盘余量必须在 0 与账面结存之间');
      return;
    }
    if (
      !projectId.value ||
      !warehouseId.value ||
      changedRows.value.length === 0
    ) {
      message.warning('请至少调整一项物料的实盘余量（小于账面结存）');
      return;
    }
    modalApi.lock();
    try {
      const payload: ErpStockAuxConsumeApi.AuxConsumeSaveReq = {
        projectId: projectId.value,
        warehouseId: warehouseId.value,
        bizDate: bizDate.value,
        opType: 'PHYSICAL_ADJUST',
        remark: remark.value.trim() || undefined,
        items: changedRows.value.map((row) => ({
          catalogId: row.catalogId,
          actualRemainCount: Number(row.actualRemainCount),
        })),
      };
      await createAuxConsume(payload);
      message.success('物料盘点登记成功，B 料库存已按实盘余量核销');
      await modalApi.close();
      emit('success');
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      rows.value = [];
      keyword.value = '';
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
    bizDate.value = dayjs().format('YYYY-MM-DD');
    remark.value = '';
    keyword.value = '';
    await loadPositiveBStock();
  },
});
</script>

<template>
  <Modal
    title="新增物料盘点登记"
    class="w-3/4"
    :close-on-click-modal="false"
    :confirm-disabled="!canSubmit"
  >
    <div class="grid grid-cols-3 gap-3">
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
        <div class="mb-1 text-xs text-muted-foreground">盘点日期</div>
        <DatePicker
          v-model:value="bizDate"
          value-format="YYYY-MM-DD"
          class="w-full"
        />
      </div>
    </div>

    <div class="mt-2">
      <div class="mb-1 text-xs text-muted-foreground">备注</div>
      <Input v-model:value="remark" placeholder="如：月底 B 料现场盘点" />
    </div>

    <div class="mt-3">
      <div class="mb-2 flex flex-wrap items-center justify-between gap-2">
        <div
          class="flex items-center gap-2 text-sm font-medium text-foreground"
        >
          <span>现场仓正结存 B 料（仅提交实盘少于账面的条目）</span>
          <span class="text-xs font-normal text-muted-foreground">
            已调整
            <strong class="text-primary">{{ changedRows.length }}</strong> /
            {{ rows.length }} 项
          </span>
        </div>
        <div class="flex items-center gap-2">
          <Input
            v-model:value="keyword"
            size="small"
            allow-clear
            placeholder="搜索编码/名称/规格"
            class="!w-48"
          />
          <Button
            size="small"
            danger
            :disabled="rows.length === 0"
            @click="handleClearAll"
          >
            一键全部清零
          </Button>
          <Button
            size="small"
            :disabled="rows.length === 0"
            @click="handleResetAll"
          >
            重置为账面结存
          </Button>
        </div>
      </div>

      <Spin :spinning="loadingStock">
        <div
          class="max-h-[420px] overflow-auto rounded border border-border bg-card"
        >
          <table v-if="filteredRows.length > 0" class="w-full text-sm">
            <thead
              class="sticky top-0 z-10 bg-muted/80 text-xs text-muted-foreground backdrop-blur"
            >
              <tr>
                <th class="border-b border-border px-2 py-1.5 text-left">
                  物料编码
                </th>
                <th class="border-b border-border px-2 py-1.5 text-left">
                  物料名称
                </th>
                <th class="border-b border-border px-2 py-1.5 text-left">
                  规格型号
                </th>
                <th class="w-16 border-b border-border px-2 py-1.5 text-center">
                  单位
                </th>
                <th class="w-24 border-b border-border px-2 py-1.5 text-right">
                  账面结存
                </th>
                <th class="w-36 border-b border-border px-2 py-1.5 text-right">
                  实盘余量
                </th>
                <th class="w-24 border-b border-border px-2 py-1.5 text-right">
                  推算消耗
                </th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="row in filteredRows"
                :key="row.catalogId"
                class="border-t border-border"
              >
                <td class="px-2 py-1.5 font-mono text-xs text-muted-foreground">
                  {{ row.itemCode || '-' }}
                </td>
                <td class="px-2 py-1.5 font-medium text-foreground">
                  {{ row.itemName || '-' }}
                </td>
                <td class="px-2 py-1.5 text-xs text-muted-foreground">
                  {{ row.spec || '-' }}
                </td>
                <td
                  class="px-2 py-1.5 text-center text-xs text-muted-foreground"
                >
                  {{ row.unit || '-' }}
                </td>
                <td class="px-2 py-1.5 text-right">
                  {{ erpCountInputFormatter(row.bookCount) }}
                </td>
                <td class="px-2 py-1.5 text-right">
                  <InputNumber
                    v-model:value="row.actualRemainCount"
                    size="small"
                    :min="0"
                    :max="row.bookCount"
                    :precision="1"
                    class="w-32"
                  />
                </td>
                <td
                  class="px-2 py-1.5 text-right font-medium"
                  :class="
                    getRowConsume(row) > 0
                      ? 'text-primary'
                      : 'text-muted-foreground'
                  "
                >
                  {{ erpCountInputFormatter(getRowConsume(row)) || '0.0' }}
                </td>
              </tr>
            </tbody>
          </table>
          <Empty
            v-else
            :image="Empty.PRESENTED_IMAGE_SIMPLE"
            :description="
              rows.length === 0
                ? '当前项目现场仓暂无正结存 B 料'
                : '无匹配的 B 料库存条目'
            "
            class="my-8!"
          />
        </div>
      </Spin>
    </div>
  </Modal>
</template>
