<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';

import type { ErpOwnerSuppliedInApi } from '#/api/erp/stock/owner-supplied-in';

import {
  computed,
  nextTick,
  onBeforeUnmount,
  onMounted,
  ref,
  watch,
} from 'vue';
import { useRouter } from 'vue-router';

import {
  Button,
  Checkbox,
  Empty,
  Input,
  Select,
  Spin,
  Table,
  Tag,
  Tooltip,
} from 'ant-design-vue';

import { getProjectStockPage } from '#/api/erp/stock/ledger';
import { getSelectablePricingList } from '#/api/erp/stock/owner-supplied-in';
import { PRICING_CATEGORY_OPTIONS } from '#/views/erp/construction/finance/pricing/data';

import { getBoqCategoryLabel } from './owner-workbench';

export interface OwnerPickerItem
  extends ErpOwnerSuppliedInApi.SelectablePricingItem {
  id: number;
  availableStockCount?: number;
}

defineOptions({ name: 'ErpOwnerMaterialPicker' });

const props = withDefaults(
  defineProps<{
    mode?: 'in' | 'return';
    projectId?: number;
    contractId?: number;
    warehouseId?: number;
    selectedIds?: number[];
    disabled?: boolean;
  }>(),
  {
    mode: 'in',
    projectId: undefined,
    contractId: undefined,
    warehouseId: undefined,
    selectedIds: () => [],
    disabled: false,
  },
);

const emit = defineEmits<{
  add: [items: OwnerPickerItem[]];
  loaded: [items: OwnerPickerItem[]];
}>();

const router = useRouter();

const loading = ref(false);
const allItems = ref<OwnerPickerItem[]>([]);
const checkedRowKeys = ref<number[]>([]);
const activeCategory = ref<string>('ALL');
const sourceFilter = ref<'ALL' | 'CONTRACT_IN' | 'CONTRACT_OUT'>('ALL');
const selectedMaterialName = ref<string | undefined>(undefined);
const searchKeyword = ref('');
const onlyInStock = ref(true);

let requestSeq = 0;

function formatQty(val?: null | number): string {
  if (val === undefined || val === null) {
    return '-';
  }
  const num = Number(val);
  if (!Number.isFinite(num)) {
    return '-';
  }
  return num.toFixed(1).replace(/\.?0+$/, '');
}

function buildSpecText(item: OwnerPickerItem): string {
  const parts = [
    item.material,
    item.materialGrade,
    item.connMethod,
    item.dn,
    item.spec,
  ].filter(Boolean);
  return parts.length > 0 ? parts.join(' / ') : item.description || '-';
}

async function hydrateReturnStock(items: OwnerPickerItem[]) {
  if (props.mode !== 'return' || !props.projectId || !props.warehouseId) {
    return;
  }
  const stockMap = new Map<number, number>();
  let pageNo = 1;
  const pageSize = 100;
  while (pageNo <= 50) {
    const page = await getProjectStockPage({
      pageNo,
      pageSize,
      projectId: props.projectId,
      warehouseId: props.warehouseId,
      ownerType: 'A',
      itemSource: 'PRICING',
      onlyPositive: true,
    });
    const list = page.list || [];
    for (const stock of list) {
      const key = stock.itemId ?? stock.boqItemId;
      if (!key) {
        continue;
      }
      stockMap.set(key, (stockMap.get(key) ?? 0) + Number(stock.count || 0));
    }
    if (list.length < pageSize || pageNo * pageSize >= (page.total || 0)) {
      break;
    }
    pageNo += 1;
  }
  for (const item of items) {
    item.availableStockCount = stockMap.get(item.pricingItemId) ?? 0;
  }
}

async function loadSelectableItems() {
  const seq = ++requestSeq;
  checkedRowKeys.value = [];
  if (!props.projectId) {
    allItems.value = [];
    emit('loaded', []);
    return;
  }
  if (props.mode === 'return' && !props.warehouseId) {
    allItems.value = [];
    emit('loaded', []);
    return;
  }
  loading.value = true;
  try {
    const rawList = await getSelectablePricingList({
      projectId: props.projectId,
      contractId: props.contractId,
    });
    if (seq !== requestSeq) {
      return;
    }
    const mapped: OwnerPickerItem[] = (rawList || []).map((row) => ({
      ...row,
      id: row.pricingItemId,
      availableStockCount: undefined,
    }));
    if (props.mode === 'return') {
      await hydrateReturnStock(mapped);
      if (seq !== requestSeq) {
        return;
      }
    }
    allItems.value = mapped;
    emit('loaded', mapped);
  } finally {
    if (seq === requestSeq) {
      loading.value = false;
    }
  }
}

watch(
  () => ({
    mode: props.mode,
    projectId: props.projectId,
    contractId: props.contractId,
    warehouseId: props.mode === 'return' ? props.warehouseId : undefined,
  }),
  () => {
    void loadSelectableItems();
  },
  { immediate: true, deep: true },
);

watch(
  () => props.projectId,
  () => {
    checkedRowKeys.value = [];
    activeCategory.value = 'ALL';
    sourceFilter.value = 'ALL';
    selectedMaterialName.value = undefined;
    searchKeyword.value = '';
  },
);

const selectedSet = computed(() => new Set(props.selectedIds || []));

const categoryOrderMap = new Map<string, number>(
  PRICING_CATEGORY_OPTIONS.map((item, idx) => [item.value, idx]),
);

const categoryOptions = computed<
  Array<{ count: number; label: string; value: string }>
>(() => {
  const countMap = new Map<string, number>();
  for (const item of allItems.value) {
    if (item.category) {
      countMap.set(item.category, (countMap.get(item.category) ?? 0) + 1);
    }
  }
  return [...countMap.entries()]
    .toSorted(([a], [b]) => {
      const idxA = categoryOrderMap.get(a);
      const idxB = categoryOrderMap.get(b);
      if (idxA !== undefined && idxB !== undefined) {
        return idxA - idxB;
      }
      if (idxA !== undefined) {
        return -1;
      }
      if (idxB !== undefined) {
        return 1;
      }
      return a.localeCompare(b, 'zh-CN');
    })
    .map(([value, count]) => ({
      value,
      label: getBoqCategoryLabel(value),
      count,
    }));
});

const materialNameOptions = computed(() => {
  const set = new Set<string>();
  for (const item of allItems.value) {
    if (item.name) {
      set.add(item.name);
    }
  }
  return [...set]
    .toSorted((a, b) => a.localeCompare(b, 'zh-CN'))
    .map((name) => ({ label: name, value: name }));
});

const filteredItems = computed(() => {
  const kw = searchKeyword.value.trim().toLowerCase();
  return allItems.value.filter((item) => {
    if (
      activeCategory.value !== 'ALL' &&
      item.category !== activeCategory.value
    ) {
      return false;
    }
    if (sourceFilter.value !== 'ALL' && item.scopeType !== sourceFilter.value) {
      return false;
    }
    if (
      props.mode === 'return' &&
      onlyInStock.value &&
      Number(item.availableStockCount || 0) <= 0
    ) {
      return false;
    }
    if (
      selectedMaterialName.value &&
      item.name !== selectedMaterialName.value
    ) {
      return false;
    }
    if (!kw) {
      return true;
    }
    const haystack = [
      item.code,
      item.name,
      item.category,
      item.category ? getBoqCategoryLabel(item.category) : undefined,
      item.material,
      item.materialGrade,
      item.connMethod,
      item.dn,
      item.spec,
      item.description,
    ]
      .filter(Boolean)
      .join(' ')
      .toLowerCase();
    return haystack.includes(kw);
  });
});

const itemMap = computed(() => {
  const map = new Map<number, OwnerPickerItem>();
  for (const item of allItems.value) {
    map.set(item.pricingItemId, item);
  }
  return map;
});

const effectiveCheckedItems = computed(() =>
  checkedRowKeys.value
    .filter((id) => !selectedSet.value.has(id))
    .map((id) => itemMap.value.get(id))
    .filter((item): item is OwnerPickerItem => item !== undefined),
);

const columns = computed<TableColumnsType<OwnerPickerItem>>(() => {
  const baseCols: TableColumnsType<OwnerPickerItem> = [
    {
      title: '计价项 / 规格参数',
      key: 'name',
      ellipsis: true,
    },
    {
      title: '单位',
      dataIndex: 'unit',
      key: 'unit',
      width: 60,
      align: 'center',
    },
  ];
  if (props.mode === 'in') {
    baseCols.push(
      {
        title: '清单量',
        dataIndex: 'pricingQuantity',
        key: 'pricingQuantity',
        width: 78,
        align: 'right',
      },
      {
        title: '已审入库',
        dataIndex: 'approvedInCount',
        key: 'approvedInCount',
        width: 82,
        align: 'right',
      },
    );
  } else {
    baseCols.push({
      title: '当前可退',
      dataIndex: 'availableStockCount',
      key: 'availableStockCount',
      width: 84,
      align: 'right',
    });
  }
  baseCols.push({
    title: '操作',
    key: 'action',
    width: 72,
    fixed: 'right',
    align: 'center',
  });
  return baseCols;
});

function handleAddSingle(item: OwnerPickerItem) {
  if (
    props.disabled ||
    !item.pricingItemId ||
    selectedSet.value.has(item.pricingItemId)
  ) {
    return;
  }
  checkedRowKeys.value = checkedRowKeys.value.filter(
    (id) => id !== item.pricingItemId,
  );
  emit('add', [item]);
}

function handleBatchAdd() {
  const items = effectiveCheckedItems.value;
  if (items.length === 0) {
    return;
  }
  checkedRowKeys.value = [];
  emit('add', items);
}

function goPricingList() {
  void router.push('/erp/engineering/pricing');
}

const emptyDescription = computed(() => {
  if (!props.projectId) {
    return '请先选择所属项目';
  }
  if (props.mode === 'return' && !props.warehouseId) {
    return '请先选择退回现场仓';
  }
  if (allItems.value.length === 0) {
    return props.mode === 'in'
      ? '该项目暂无可选计价清单项，请前往计价清单维护'
      : '该现场仓暂无可退甲供库存';
  }
  return '当前筛选条件下无匹配计价项';
});

const tableWrapRef = ref<HTMLElement>();
const tableScrollY = ref(380);
let resizeObserver: null | ResizeObserver = null;

function updateTableScrollY() {
  const height = tableWrapRef.value?.clientHeight ?? 0;
  if (height > 0) {
    tableScrollY.value = Math.max(220, height - 86);
  }
}

onMounted(() => {
  void nextTick(updateTableScrollY);
  if (typeof ResizeObserver !== 'undefined' && tableWrapRef.value) {
    resizeObserver = new ResizeObserver(updateTableScrollY);
    resizeObserver.observe(tableWrapRef.value);
  }
});

onBeforeUnmount(() => {
  resizeObserver?.disconnect();
  resizeObserver = null;
});
</script>

<template>
  <div class="flex h-full flex-col gap-2">
    <div class="flex flex-wrap items-center justify-between gap-2">
      <div class="flex flex-wrap items-center gap-1">
        <Button
          size="small"
          :type="sourceFilter === 'ALL' ? 'primary' : 'default'"
          @click="sourceFilter = 'ALL'"
        >
          全部 ({{ allItems.length }})
        </Button>
        <Button
          size="small"
          :type="sourceFilter === 'CONTRACT_IN' ? 'primary' : 'default'"
          @click="sourceFilter = 'CONTRACT_IN'"
        >
          合同内
        </Button>
        <Button
          size="small"
          :type="sourceFilter === 'CONTRACT_OUT' ? 'primary' : 'default'"
          @click="sourceFilter = 'CONTRACT_OUT'"
        >
          合同外
        </Button>
      </div>
      <div class="flex items-center gap-2">
        <Checkbox
          v-if="mode === 'return'"
          v-model:checked="onlyInStock"
          class="text-xs!"
        >
          仅看有库存
        </Checkbox>
        <Button
          v-if="mode === 'in'"
          type="link"
          size="small"
          class="px-0! text-xs!"
          @click="goPricingList"
        >
          缺少合同外甲供件？前往计价清单维护
        </Button>
      </div>
    </div>

    <div
      v-if="categoryOptions.length > 0"
      class="flex flex-wrap items-center gap-1"
    >
      <Button
        size="small"
        :type="activeCategory === 'ALL' ? 'primary' : 'default'"
        @click="activeCategory = 'ALL'"
      >
        全部分类
      </Button>
      <Button
        v-for="cat in categoryOptions"
        :key="cat.value"
        size="small"
        :type="activeCategory === cat.value ? 'primary' : 'default'"
        @click="activeCategory = cat.value"
      >
        {{ cat.label }}
      </Button>
    </div>

    <div class="grid grid-cols-1 gap-2 sm:grid-cols-2">
      <Select
        v-model:value="selectedMaterialName"
        allow-clear
        show-search
        size="small"
        placeholder="按名称筛选"
        :options="materialNameOptions"
        :filter-option="
          (input, option) =>
            String(option?.label || '')
              .toLowerCase()
              .includes(input.toLowerCase())
        "
      />
      <Input
        v-model:value="searchKeyword"
        allow-clear
        size="small"
        placeholder="搜索编号 / 名称 / 材质 / 牌号 / DN"
      />
    </div>

    <div
      class="flex items-center justify-between rounded border border-border bg-muted/40 px-2.5 py-1.5 text-xs text-muted-foreground"
    >
      <span>
        已筛选 <b>{{ filteredItems.length }}</b> 项，已勾选
        <b>{{ effectiveCheckedItems.length }}</b> 项
      </span>
      <Button
        type="primary"
        size="small"
        :disabled="disabled || effectiveCheckedItems.length === 0"
        @click="handleBatchAdd"
      >
        批量加入 ({{ effectiveCheckedItems.length }})
      </Button>
    </div>

    <div ref="tableWrapRef" class="min-h-0 flex-1 overflow-hidden">
      <Spin :spinning="loading" wrapper-class-name="h-full">
        <Table
          v-if="filteredItems.length > 0"
          :columns="columns"
          :data-source="filteredItems"
          row-key="pricingItemId"
          size="small"
          :pagination="{
            pageSize: 12,
            showSizeChanger: false,
            simple: true,
          }"
          :row-selection="{
            selectedRowKeys: checkedRowKeys,
            onChange: (keys) => {
              checkedRowKeys = keys.map((k) => Number(k));
            },
            getCheckboxProps: (record) => ({
              disabled:
                disabled ||
                selectedSet.has(record.pricingItemId) ||
                (mode === 'return' &&
                  Number(record.availableStockCount || 0) <= 0),
            }),
          }"
          :scroll="{ y: tableScrollY }"
        >
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'name'">
              <div class="flex flex-col gap-0.5 py-0.5">
                <div class="flex flex-wrap items-center gap-1">
                  <Tag
                    :color="
                      record.scopeType === 'CONTRACT_OUT' ? 'orange' : 'blue'
                    "
                    class="mr-0! px-1! text-[11px]!"
                  >
                    {{
                      record.scopeType === 'CONTRACT_OUT' ? '合同外' : '合同内'
                    }}
                  </Tag>
                  <Tooltip :title="record.name">
                    <span class="font-medium text-foreground">
                      {{ record.name }}
                    </span>
                  </Tooltip>
                  <span
                    v-if="record.code"
                    class="text-xs text-muted-foreground"
                  >
                    ({{ record.code }})
                  </span>
                </div>
                <div class="truncate text-xs text-muted-foreground">
                  {{ buildSpecText(record as OwnerPickerItem) }}
                </div>
              </div>
            </template>

            <template v-else-if="column.key === 'pricingQuantity'">
              {{ formatQty(record.pricingQuantity) }}
            </template>

            <template v-else-if="column.key === 'approvedInCount'">
              {{ formatQty(record.approvedInCount) }}
            </template>

            <template v-else-if="column.key === 'availableStockCount'">
              <span
                :class="
                  Number(record.availableStockCount || 0) > 0
                    ? 'font-medium text-emerald-600'
                    : 'text-muted-foreground'
                "
              >
                {{ formatQty(record.availableStockCount) }}
              </span>
            </template>

            <template v-else-if="column.key === 'action'">
              <Button
                v-if="!selectedSet.has(record.pricingItemId)"
                type="link"
                size="small"
                class="px-1!"
                :disabled="
                  disabled ||
                  (mode === 'return' &&
                    Number(record.availableStockCount || 0) <= 0)
                "
                @click="handleAddSingle(record as OwnerPickerItem)"
              >
                加入
              </Button>
              <Tag v-else color="green" class="mr-0!">已加</Tag>
            </template>
          </template>
        </Table>
        <Empty
          v-else
          :image="Empty.PRESENTED_IMAGE_SIMPLE"
          :description="emptyDescription"
          class="my-8!"
        />
      </Spin>
    </div>
  </div>
</template>

<style scoped>
:deep(.ant-spin-nested-loading),
:deep(.ant-spin-container) {
  height: 100%;
  min-height: 0;
}
</style>
