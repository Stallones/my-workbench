<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';
import type { Key } from 'ant-design-vue/es/table/interface';

import type { ErpPurchaseCatalogApi } from '#/api/erp/purchase/catalog';

import {
  computed,
  nextTick,
  onBeforeUnmount,
  onMounted,
  ref,
  watch,
} from 'vue';

import { erpNumberFormatter } from '@vben/utils';

import {
  Alert,
  Button,
  Empty,
  Input,
  message,
  Radio,
  Select,
  Table,
  Tag,
} from 'ant-design-vue';

import { getPurchaseCatalogSimpleList } from '#/api/erp/purchase/catalog';
import { getSupplierSimpleList } from '#/api/erp/purchase/supplier';

import {
  getCategoryOptions,
  MATERIAL_CATEGORY_FALLBACK,
} from '../../catalog/data';

type ScopeFilter = 'ALL' | 'SUPPLIER';

interface EnrichedCatalogSimple extends ErpPurchaseCatalogApi.CatalogSimple {
  supplierNameResolved: string;
}

interface Props {
  supplierId?: number;
  selectedCatalogIds: number[];
  disabled?: boolean;
}

defineOptions({ name: 'ErpPurchaseCatalogPicker' });

const props = withDefaults(defineProps<Props>(), {
  supplierId: undefined,
  disabled: false,
});

const emit = defineEmits<{
  add: [items: ErpPurchaseCatalogApi.CatalogSimple[]];
}>();

const loading = ref(false);
const rawItems = ref<ErpPurchaseCatalogApi.CatalogSimple[]>([]);
const supplierNameMap = ref<Record<number, string>>({});
const checkedRowKeys = ref<number[]>([]);

const scopeFilter = ref<ScopeFilter>('ALL');
const activeCategory = ref<string>('ALL');
const selectedMaterialName = ref<string | undefined>(undefined);
const searchKeyword = ref('');

let requestSeq = 0;

/** 分类选项（优先字典，缺失时兜底） */
const categoryOptions = computed(() => {
  const dict = getCategoryOptions();
  if (dict && dict.length > 0) {
    return dict.map((item) => ({
      label: item.label,
      value: item.value,
    }));
  }
  return [...MATERIAL_CATEGORY_FALLBACK];
});

const categoryLabelMap = computed(() => {
  const map: Record<string, string> = {};
  for (const item of categoryOptions.value) {
    map[item.value] = item.label;
  }
  return map;
});

function getCategoryLabel(category?: string): string {
  if (!category) {
    return '-';
  }
  return categoryLabelMap.value[category] || category;
}

const selectedSet = computed(() => new Set(props.selectedCatalogIds));

/** 附带供应商名称的清单列表 */
const enrichedItems = computed<EnrichedCatalogSimple[]>(() =>
  rawItems.value.map((item) => ({
    ...item,
    supplierNameResolved:
      item.supplierName ||
      (item.supplierId ? supplierNameMap.value[item.supplierId] : undefined) ||
      '-',
  })),
);

/** 当前供应商名下清单数量 */
const supplierItemCount = computed(() => {
  if (!props.supplierId) {
    return 0;
  }
  return enrichedItems.value.filter(
    (item) => item.supplierId === props.supplierId,
  ).length;
});

/** 范围过滤后的数据集（用于统计各分类实时计数） */
const scopeFilteredItems = computed(() => {
  if (scopeFilter.value === 'SUPPLIER') {
    if (!props.supplierId) {
      return [];
    }
    return enrichedItems.value.filter(
      (item) => item.supplierId === props.supplierId,
    );
  }
  return enrichedItems.value;
});

/** 各材料分类实时计数 */
const categoryCounts = computed(() => {
  const counts: Record<string, number> = {
    ALL: scopeFilteredItems.value.length,
  };
  for (const cat of categoryOptions.value) {
    counts[cat.value] = 0;
  }
  for (const item of scopeFilteredItems.value) {
    if (item.category && counts[item.category] !== undefined) {
      counts[item.category] = (counts[item.category] ?? 0) + 1;
    }
  }
  return counts;
});

/** 叠加分类过滤后的数据集（用于聚合材料名下拉） */
const categoryFilteredItems = computed(() => {
  if (activeCategory.value === 'ALL') {
    return scopeFilteredItems.value;
  }
  return scopeFilteredItems.value.filter(
    (item) => item.category === activeCategory.value,
  );
});

/** 去重材料名下拉选项：name (count) */
const materialNameOptions = computed(() => {
  const countMap = new Map<string, number>();
  for (const item of categoryFilteredItems.value) {
    const name = item.name?.trim();
    if (name) {
      countMap.set(name, (countMap.get(name) ?? 0) + 1);
    }
  }
  const collator = new Intl.Collator('zh-CN');
  return [...countMap.entries()]
    .toSorted((a, b) => b[1] - a[1] || collator.compare(a[0], b[0]))
    .map(([name, count]) => ({
      label: `${name} (${count})`,
      value: name,
    }));
});

/** 最终表格展示列表（叠加材料名与即时关键词） */
const filteredItems = computed(() => {
  const kw = searchKeyword.value.trim().toLowerCase();
  return categoryFilteredItems.value.filter((item) => {
    if (
      selectedMaterialName.value &&
      item.name?.trim() !== selectedMaterialName.value
    ) {
      return false;
    }
    if (kw) {
      const haystacks = [
        item.name,
        item.spec,
        item.supplierNameResolved,
        item.category,
        getCategoryLabel(item.category),
      ];
      const matched = haystacks.some((val) =>
        val ? val.toLowerCase().includes(kw) : false,
      );
      if (!matched) {
        return false;
      }
    }
    return true;
  });
});

/** 当前有效勾选（排除已加入右侧的 catalogId） */
const effectiveCheckedItems = computed(() => {
  const checkedSet = new Set(checkedRowKeys.value);
  return rawItems.value.filter(
    (item) =>
      item.id !== undefined &&
      checkedSet.has(item.id) &&
      !selectedSet.value.has(item.id),
  );
});

/** 加载全量启用采购清单与供应商名称映射 */
async function loadCatalogItems() {
  const seq = ++requestSeq;
  loading.value = true;
  try {
    const [catalogs, suppliers] = await Promise.all([
      getPurchaseCatalogSimpleList({ status: 0 }),
      getSupplierSimpleList('BOTH').catch(() => []),
    ]);
    if (seq !== requestSeq) {
      return;
    }
    const map: Record<number, string> = {};
    for (const s of suppliers) {
      if (s.id !== undefined) {
        map[s.id] = s.name;
      }
    }
    supplierNameMap.value = map;
    rawItems.value = (catalogs || []).filter((item) => item.id !== undefined);
    checkedRowKeys.value = [];
  } catch {
    if (seq === requestSeq) {
      rawItems.value = [];
      checkedRowKeys.value = [];
    }
  } finally {
    if (seq === requestSeq) {
      loading.value = false;
    }
  }
}

onMounted(() => {
  void loadCatalogItems();
});

// 供应商切换时自动切换范围并清空勾选
watch(
  () => props.supplierId,
  (nextId, prevId) => {
    checkedRowKeys.value = [];
    if (!nextId) {
      scopeFilter.value = 'ALL';
    } else if (nextId !== prevId) {
      scopeFilter.value = 'SUPPLIER';
    }
  },
  { immediate: true },
);

// 若当前选中的材料名不在候选中，自动清空
watch(materialNameOptions, (options) => {
  if (
    selectedMaterialName.value &&
    !options.some((opt) => opt.value === selectedMaterialName.value)
  ) {
    selectedMaterialName.value = undefined;
  }
});

const rowSelection = computed(() => ({
  selectedRowKeys: checkedRowKeys.value,
  onChange: (keys: Key[]) => {
    checkedRowKeys.value = keys.map(Number);
  },
  getCheckboxProps: (record: EnrichedCatalogSimple) => ({
    disabled: props.disabled || !record.id || selectedSet.value.has(record.id),
  }),
}));

const columns = computed<TableColumnsType<EnrichedCatalogSimple>>(() => [
  {
    title: '材料名称',
    dataIndex: 'name',
    key: 'name',
    width: 190,
    ellipsis: true,
  },
  {
    title: '规格型号',
    dataIndex: 'spec',
    key: 'spec',
    width: 150,
    ellipsis: true,
  },
  {
    title: '分类',
    key: 'category',
    width: 90,
    ellipsis: true,
  },
  {
    title: '单位',
    dataIndex: 'unit',
    key: 'unit',
    width: 65,
    align: 'center',
  },
  {
    title: '供应商',
    key: 'supplier',
    width: 135,
    ellipsis: true,
  },
  {
    title: '参考未税价',
    key: 'refUnitPrice',
    width: 105,
    align: 'right',
  },
  {
    title: '税率',
    key: 'defaultTaxPercent',
    width: 65,
    align: 'right',
  },
  {
    title: '操作',
    key: 'action',
    width: 76,
    fixed: 'right',
    align: 'center',
  },
]);

function handleAddSingle(item: EnrichedCatalogSimple) {
  if (props.disabled || !item.id || selectedSet.value.has(item.id)) {
    return;
  }
  checkedRowKeys.value = checkedRowKeys.value.filter((id) => id !== item.id);
  emit('add', [item]);
}

function handleBatchAdd() {
  const items = effectiveCheckedItems.value;
  if (items.length === 0) {
    return;
  }
  emit('add', items);
  checkedRowKeys.value = [];
  message.success(`已加入 ${items.length} 项材料`);
}

function handleClearChecked() {
  checkedRowKeys.value = [];
}

function customRow(record: EnrichedCatalogSimple) {
  return {
    onDblclick: () => {
      handleAddSingle(record);
    },
  };
}

const tableWrapRef = ref<HTMLElement>();
const tableScrollY = ref(360);
let resizeObserver: null | ResizeObserver = null;

function updateTableScrollY() {
  const height = tableWrapRef.value?.clientHeight ?? 0;
  if (height > 0) {
    tableScrollY.value = Math.max(220, height - 88);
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

defineExpose({ refresh: loadCatalogItems });
</script>

<template>
  <div class="flex h-full min-h-0 flex-col gap-2">
    <!-- 未选供应商或当前供应商无清单时的友好提示 -->
    <Alert
      v-if="scopeFilter === 'SUPPLIER' && !supplierId"
      type="info"
      show-icon
      banner
    >
      <template #message>
        <span>请先在上方选择供应商，或</span>
        <Button
          size="small"
          type="link"
          class="!px-1"
          @click="scopeFilter = 'ALL'"
        >
          切换为全部物料清单比价
        </Button>
      </template>
    </Alert>
    <Alert
      v-else-if="
        scopeFilter === 'SUPPLIER' &&
        supplierId &&
        !loading &&
        supplierItemCount === 0
      "
      type="info"
      show-icon
      banner
    >
      <template #message>
        <span>当前供应商暂无历史物料清单，可</span>
        <Button
          size="small"
          type="link"
          class="!px-1"
          @click="scopeFilter = 'ALL'"
        >
          切换至全部物料清单比价
        </Button>
        <span>或在右侧“+ 手填新辅材”</span>
      </template>
    </Alert>

    <!-- 高密度筛选工具栏 -->
    <div
      class="flex flex-col gap-1.5 rounded border border-border bg-muted/30 p-2"
    >
      <!-- 范围切换 + 刷新 -->
      <div class="flex flex-wrap items-center justify-between gap-2">
        <Radio.Group
          v-model:value="scopeFilter"
          size="small"
          button-style="solid"
        >
          <Radio.Button value="SUPPLIER">
            当前供应商供货 ({{ supplierItemCount }})
          </Radio.Button>
          <Radio.Button value="ALL">
            全部物料清单比价 ({{ enrichedItems.length }})
          </Radio.Button>
        </Radio.Group>

        <Button size="small" :loading="loading" @click="loadCatalogItems">
          刷新清单
        </Button>
      </div>

      <!-- 分类快捷按钮 -->
      <div class="flex flex-wrap items-center gap-1">
        <button
          type="button"
          class="cursor-pointer rounded border px-2 py-0.5 text-xs transition-colors"
          :class="
            activeCategory === 'ALL'
              ? 'border-primary bg-primary text-primary-foreground'
              : 'border-border bg-background text-foreground hover:border-primary/60'
          "
          @click="activeCategory = 'ALL'"
        >
          全部 ({{ categoryCounts.ALL ?? 0 }})
        </button>
        <button
          v-for="cat in categoryOptions"
          :key="cat.value"
          type="button"
          class="cursor-pointer rounded border px-2 py-0.5 text-xs transition-colors"
          :class="
            activeCategory === cat.value
              ? 'border-primary bg-primary text-primary-foreground'
              : 'border-border bg-background text-foreground hover:border-primary/60'
          "
          @click="activeCategory = cat.value"
        >
          {{ cat.label }} ({{ categoryCounts[cat.value] ?? 0 }})
        </button>
      </div>

      <!-- 材料名筛选 + 即时关键词搜索 -->
      <div class="flex flex-wrap items-center gap-2">
        <Select
          v-model:value="selectedMaterialName"
          :options="materialNameOptions"
          allow-clear
          show-search
          option-filter-prop="label"
          size="small"
          placeholder="按材料名筛选"
          class="w-48"
        />

        <Input
          v-model:value="searchKeyword"
          allow-clear
          size="small"
          placeholder="搜索材料名称 / 规格 / 供应商 / 分类"
          class="min-w-[200px] flex-1"
        />
      </div>
    </div>

    <!-- 选材列表 -->
    <div ref="tableWrapRef" class="min-h-0 flex-1 overflow-hidden">
      <Table
        size="small"
        bordered
        row-key="id"
        :loading="loading"
        :columns="columns"
        :data-source="filteredItems"
        :row-selection="rowSelection"
        :custom-row="customRow"
        :scroll="{ x: 'max-content', y: tableScrollY }"
        :pagination="{
          defaultPageSize: 50,
          pageSizeOptions: ['20', '50', '100', '200'],
          showSizeChanger: true,
          size: 'small',
          showTotal: (total: number) => `共 ${total} 项`,
        }"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'category'">
            <span>{{ getCategoryLabel(record.category) }}</span>
          </template>
          <template v-else-if="column.key === 'spec'">
            <span>{{ record.spec || '-' }}</span>
          </template>
          <template v-else-if="column.key === 'supplier'">
            <div class="flex items-center gap-1">
              <span class="truncate" :title="record.supplierNameResolved">
                {{ record.supplierNameResolved }}
              </span>
              <Tag
                v-if="
                  scopeFilter === 'ALL' &&
                  supplierId &&
                  record.supplierId === supplierId
                "
                color="blue"
                class="!mr-0 shrink-0 !px-1 !text-[10px] leading-4"
              >
                当前
              </Tag>
            </div>
          </template>
          <template v-else-if="column.key === 'refUnitPrice'">
            <span>¥{{ erpNumberFormatter(record.refUnitPrice ?? 0, 2) }}</span>
          </template>
          <template v-else-if="column.key === 'defaultTaxPercent'">
            <span>{{ Number(record.defaultTaxPercent ?? 0) }}%</span>
          </template>
          <template v-else-if="column.key === 'action'">
            <Tag
              v-if="record.id && selectedSet.has(record.id)"
              color="success"
              class="!mr-0"
            >
              已选
            </Tag>
            <Button
              v-else
              size="small"
              type="link"
              class="!px-1"
              :disabled="disabled"
              @click.stop="handleAddSingle(record as EnrichedCatalogSimple)"
            >
              + 加入
            </Button>
          </template>
        </template>
        <template #emptyText>
          <Empty
            v-if="
              scopeFilter === 'SUPPLIER' &&
              supplierId &&
              supplierItemCount === 0
            "
            :image="Empty.PRESENTED_IMAGE_SIMPLE"
            description="该供应商暂无历史物料清单"
          >
            <Button size="small" type="link" @click="scopeFilter = 'ALL'">
              查看全部物料清单比价
            </Button>
          </Empty>
          <Empty
            v-else
            :image="Empty.PRESENTED_IMAGE_SIMPLE"
            description="暂无匹配的物料清单材料"
          />
        </template>
      </Table>
    </div>

    <!-- 底部批量加入栏 -->
    <div
      class="flex shrink-0 items-center justify-between rounded border border-border bg-muted/30 px-2.5 py-1.5 text-xs"
    >
      <div class="text-muted-foreground">
        当前筛选
        <strong class="text-foreground">{{ filteredItems.length }}</strong> 项
        ｜ 已勾选
        <strong class="text-primary">{{ effectiveCheckedItems.length }}</strong>
        项
        <span class="ml-2 hidden sm:inline">（支持双击未选行快速加入）</span>
      </div>
      <div class="flex items-center gap-2">
        <Button
          size="small"
          :disabled="effectiveCheckedItems.length === 0"
          @click="handleClearChecked"
        >
          清空勾选
        </Button>
        <Button
          size="small"
          type="primary"
          :disabled="disabled || effectiveCheckedItems.length === 0"
          @click="handleBatchAdd"
        >
          批量加入右侧 ({{ effectiveCheckedItems.length }} 项)
        </Button>
      </div>
    </div>
  </div>
</template>
