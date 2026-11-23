<script lang="ts" setup>
import type { SelectValue } from 'ant-design-vue/es/select';

import { computed, ref, watch } from 'vue';

import { Select } from 'ant-design-vue';

import { getPurchaseCatalogPage } from '#/api/erp/purchase/catalog';
import { getSelectablePricingList } from '#/api/erp/stock/owner-supplied-in';

export interface StockSelectableItem {
  id: number;
  itemId: number;
  itemSource: 'CATALOG' | 'PRICING';
  itemCode: string;
  itemName: string;
  spec?: string;
  unit?: string;
  stockUnit?: string;
  scopeType?: string;
  supplierName?: string;
}

/** 选品下拉属性 */
interface Props {
  value?: number | string; // 当前选中项：composite 模式为 'SOURCE:id'，否则为 numeric itemId
  itemSource?: string; // 外显传来源（当 value 为 numeric 时用于组装 key）
  valueMode?: 'composite' | 'id'; // 输出模式，默认 composite
  projectId?: number; // 项目编号
  contractId?: number; // 合同编号，可选
  ownerType?: 'A' | 'B'; // 货主类型：A 甲供计价清单 / B 乙自购物料清单
  includeWork?: boolean; // 兼容属性
  disabled?: boolean;
  placeholder?: string;
}

/** 库存选品下拉：A 走计价清单、B 走物料清单 */
defineOptions({ name: 'ErpStockItemSelect' });

const props = withDefaults(defineProps<Props>(), {
  value: undefined,
  itemSource: undefined,
  valueMode: 'id',
  projectId: undefined,
  contractId: undefined,
  ownerType: 'B',
  includeWork: undefined,
  disabled: false,
  placeholder: '请选择材料',
});

const emit = defineEmits<{
  change: [item: StockSelectableItem | undefined];
  'update:value': [value: number | string | undefined];
}>();

interface StockItemOption {
  label: string;
  value: string; // `${itemSource}:${itemId}`
  item: StockSelectableItem;
}

const options = ref<StockItemOption[]>([]);
const loading = ref(false);

const selectedCompositeValue = computed(() => {
  if (props.value === undefined || props.value === null || props.value === '') {
    return undefined;
  }
  if (typeof props.value === 'string' && props.value.includes(':')) {
    return props.value;
  }
  const source = props.itemSource || (props.ownerType === 'A' ? 'PRICING' : 'CATALOG');
  return `${source}:${props.value}`;
});

/** 并发去重 */
const inflightCache = new Map<string, Promise<StockSelectableItem[]>>();

let requestSeq = 0;
let hasLoadedOnce = false;

function formatLabel(item: StockSelectableItem) {
  const base = `${item.itemCode ?? ''} ${item.itemName ?? ''}`.trim();
  const extra = [item.spec, item.unit, item.supplierName]
    .filter(Boolean)
    .join(' · ');
  const scopeFlag =
    item.itemSource === 'PRICING' && item.scopeType === 'CONTRACT_OUT'
      ? ' [合同外]'
      : '';
  return `${base}${extra ? ` (${extra})` : ''}${scopeFlag}`;
}

function fetchSelectableItems(
  projectId: number | undefined,
  contractId: number | undefined,
  ownerType: 'A' | 'B',
): Promise<StockSelectableItem[]> {
  const key = JSON.stringify({ projectId, contractId, ownerType });
  const cached = inflightCache.get(key);
  if (cached) {
    return cached;
  }
  const promise = (async () => {
    if (ownerType === 'A') {
      if (!projectId) {
        return [];
      }
      const list = await getSelectablePricingList({ projectId, contractId });
      return (list || []).map((item) => ({
        id: item.pricingItemId,
        itemId: item.pricingItemId,
        itemSource: 'PRICING' as const,
        itemCode: item.code || '',
        itemName: item.name || '',
        spec: item.spec || '',
        unit: item.unit || '',
        stockUnit: item.unit || '',
        scopeType: item.scopeType,
      }));
    }
    const page = await getPurchaseCatalogPage({
      pageNo: 1,
      pageSize: 200,
      status: 0,
    } as any);
    return (page.list || [])
      .filter((item) => item.id !== undefined)
      .map((item) => ({
        id: item.id as number,
        itemId: item.id as number,
        itemSource: 'CATALOG' as const,
        itemCode: item.code || '',
        itemName: item.name || '',
        spec: item.spec || '',
        unit: item.unit || '',
        stockUnit: item.unit || '',
        supplierName: item.supplierName,
      }));
  })().finally(() => {
    inflightCache.delete(key);
  });
  inflightCache.set(key, promise);
  return promise;
}

/** 加载选品选项 */
async function loadOptions() {
  const seq = ++requestSeq;
  if (props.ownerType === 'A' && !props.projectId) {
    options.value = [];
    loading.value = false;
    return;
  }
  loading.value = true;
  try {
    const list = await fetchSelectableItems(
      props.projectId,
      props.contractId,
      props.ownerType,
    );
    if (seq !== requestSeq) {
      return;
    }
    options.value = list.map((item) => ({
      label: formatLabel(item),
      value: `${item.itemSource}:${item.itemId}`,
      item,
    }));
    const currentKey = selectedCompositeValue.value;
    if (
      hasLoadedOnce &&
      currentKey &&
      !options.value.some((item) => item.value === currentKey)
    ) {
      emit('update:value', undefined);
      emit('change', undefined);
    }
    hasLoadedOnce = true;
  } catch {
    if (seq === requestSeq) {
      options.value = [];
    }
  } finally {
    if (seq === requestSeq) {
      loading.value = false;
    }
  }
}

watch(
  () => [props.projectId, props.contractId, props.ownerType],
  loadOptions,
  { immediate: true },
);

/** 选中项变更 */
function handleChange(value: SelectValue) {
  const key = typeof value === 'string' ? value : undefined;
  const option = options.value.find((item) => item.value === key);
  if (props.valueMode === 'composite') {
    emit('update:value', option?.value);
  } else {
    emit('update:value', option?.item.itemId);
  }
  emit('change', option?.item);
}
</script>

<template>
  <Select
    :value="selectedCompositeValue"
    :options="options"
    :loading="loading"
    :disabled="disabled"
    :placeholder="placeholder"
    class="w-full"
    option-filter-prop="label"
    show-search
    allow-clear
    @change="handleChange"
  />
</template>
