<script lang="ts" setup>
import type { SelectValue } from 'ant-design-vue/es/select';

import type { ErpStockMaterialItemApi } from '#/api/erp/stock/material-item';

import { ref, watch } from 'vue';

import { Select } from 'ant-design-vue';

import { getStockSelectableList } from '#/api/erp/stock/material-item';

/** 选品下拉属性 */
interface Props {
  value?: number; // 当前选中的清单项编号
  projectId?: number; // 项目编号
  contractId?: number; // 合同编号，可选
  ownerType?: 'A' | 'B'; // 货主类型：A 甲供 / B 乙自购
  includeWork?: boolean; // 是否包含合同清单 WORK 叶子项
  disabled?: boolean;
  placeholder?: string;
}

/** 库存选品下拉：统一走 /erp/boq-item/stock-selectable-list */
defineOptions({ name: 'ErpStockItemSelect' });

const props = withDefaults(defineProps<Props>(), {
  value: undefined,
  projectId: undefined,
  contractId: undefined,
  ownerType: 'B',
  includeWork: undefined, // A 料未显式传入时默认展开 WORK
  disabled: false,
  placeholder: '请选择材料',
});

const emit = defineEmits<{
  change: [item: ErpStockMaterialItemApi.StockSelectableItem | undefined];
  'update:value': [value: number | undefined];
}>();

interface StockItemOption {
  label: string;
  value: number;
  item: ErpStockMaterialItemApi.StockSelectableItem;
}

const options = ref<StockItemOption[]>([]);
const loading = ref(false);

/** 并发去重：相同查询参数只发一次请求 */
const inflightCache = new Map<
  string,
  Promise<ErpStockMaterialItemApi.StockSelectableItem[]>
>();

let requestSeq = 0;
let hasLoadedOnce = false; // 首次回显不清理历史选中值，仅参数切换后清理失效项

/** 下拉展示：编码 + 名称 + 库存单位；WORK 项追加合同主材标识 */
function formatLabel(item: ErpStockMaterialItemApi.StockSelectableItem) {
  const base = `${item.itemCode ?? ''} ${item.itemName ?? ''}`.trim();
  const unit = item.stockUnit || item.unit;
  const workFlag = item.itemType === 'WORK' ? ' [合同主材(WORK)]' : '';
  return `${base}${unit ? ` · ${unit}` : ''}${workFlag}`;
}

/** 带并发去重的选品查询 */
function fetchSelectableItems(
  params: ErpStockMaterialItemApi.StockSelectableParams,
) {
  const key = JSON.stringify(params);
  const cached = inflightCache.get(key);
  if (cached) {
    return cached;
  }
  const promise = getStockSelectableList(params).finally(() => {
    inflightCache.delete(key);
  });
  inflightCache.set(key, promise);
  return promise;
}

/** 加载选品选项 */
async function loadOptions() {
  const seq = ++requestSeq;
  if (!props.projectId) {
    options.value = [];
    loading.value = false;
    return;
  }
  loading.value = true;
  try {
    const list = await fetchSelectableItems({
      projectId: props.projectId,
      contractId: props.contractId,
      ownerType: props.ownerType,
      includeWork: props.includeWork ?? props.ownerType === 'A',
    });
    if (seq !== requestSeq) {
      return;
    }
    options.value = list
      .filter((item) => item.id !== undefined)
      .map((item) => ({
        label: formatLabel(item),
        value: item.id as number,
        item,
      }));
    // 切换货主/合同后，原选项若已不可选则清空，避免提交无效清单项
    if (
      hasLoadedOnce &&
      props.value &&
      !options.value.some((item) => item.value === props.value)
    ) {
      emit('update:value', undefined);
      emit('change', undefined);
    }
    hasLoadedOnce = true;
  } catch {
    // 请求异常时保持下拉为空，错误提示由请求客户端统一处理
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
  () => [props.projectId, props.contractId, props.ownerType, props.includeWork],
  loadOptions,
  { immediate: true },
);

/** 选中项变更 */
function handleChange(value: SelectValue) {
  const normalized = typeof value === 'number' ? value : undefined;
  const option = options.value.find((item) => item.value === normalized);
  emit('update:value', normalized);
  emit('change', option?.item);
}
</script>

<template>
  <Select
    :value="value"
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
