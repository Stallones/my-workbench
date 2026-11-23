<script lang="ts" setup>
import type { ErpConstructionPricingApi } from '#/api/erp/construction/pricing';

import { computed, ref } from 'vue';

import { Button, Select } from 'ant-design-vue';

import {
  getPricingCategoryLabel,
  PRICING_CATEGORY_OPTIONS,
  PRICING_SCOPE_OPTIONS,
} from '#/views/erp/construction/finance/pricing/data';

const props = withDefaults(
  defineProps<{
    actionText?: string;
    disabled?: boolean;
    options: ErpConstructionPricingApi.PricingItemSimple[];
    placeholder?: string;
  }>(),
  {
    actionText: '从计价清单添加',
    disabled: false,
    placeholder: '按编号 / 名称 / 材质 / 牌号 / 连接方式 / DN 搜索计价项',
  },
);

const emit = defineEmits<{
  select: [item: ErpConstructionPricingApi.PricingItemSimple];
}>();

const selectedScope = ref<string>();
const selectedCategory = ref<string>();
const selectedId = ref<number>();

const filteredOptions = computed(() =>
  props.options
    .filter((item) => {
      if (selectedScope.value && item.scopeType !== selectedScope.value) {
        return false;
      }
      if (selectedCategory.value && item.category !== selectedCategory.value) {
        return false;
      }
      return true;
    })
    .map((item) => {
      const scopeTag = item.scopeType === 'CONTRACT_IN' ? '合同内' : '合同外';
      const catLabel = getPricingCategoryLabel(item.category);
      const specParts =
        item.specMode === 'STANDARD'
          ? [
              item.material,
              item.materialGrade && item.materialGrade !== item.material
                ? `(${item.materialGrade})`
                : '',
              item.connMethod,
              item.dn,
            ].filter(Boolean)
          : [item.description || item.material].filter(Boolean);
      const specText = specParts.join(' ');
      const priceText = `${Number(item.unitPrice ?? 0).toFixed(2)}元/${item.unit || '-'}`;
      const label = `[${scopeTag}] ${item.code ?? ''} · ${catLabel} · ${item.name}${specText ? ` · ${specText}` : ''} · ${priceText}`;
      return {
        label,
        value: item.id,
      };
    }),
);

function handleFilterReset() {
  selectedId.value = undefined;
}

function handlePick() {
  if (!selectedId.value) {
    return;
  }
  const matched = props.options.find((item) => item.id === selectedId.value);
  if (!matched) {
    return;
  }
  emit('select', matched);
  selectedId.value = undefined;
}
</script>

<template>
  <div class="flex flex-wrap items-center gap-2">
    <Select
      v-model:value="selectedScope"
      :disabled="disabled"
      :options="PRICING_SCOPE_OPTIONS"
      allow-clear
      class="w-28"
      placeholder="全部范围"
      @change="handleFilterReset"
    />
    <Select
      v-model:value="selectedCategory"
      :disabled="disabled"
      :options="PRICING_CATEGORY_OPTIONS"
      allow-clear
      show-search
      option-filter-prop="label"
      class="w-32"
      placeholder="全部分类"
      @change="handleFilterReset"
    />
    <Select
      v-model:value="selectedId"
      :disabled="disabled || filteredOptions.length === 0"
      :options="filteredOptions"
      allow-clear
      show-search
      option-filter-prop="label"
      class="min-w-80 flex-1"
      :placeholder="
        disabled
          ? '请先选择项目与合同'
          : filteredOptions.length > 0
            ? placeholder
            : '当前条件下暂无可选计价项'
      "
    />
    <Button type="primary" :disabled="disabled || !selectedId" @click="handlePick">
      {{ actionText }}
    </Button>
  </div>
</template>
