<script lang="ts" setup>
import type { ErpSupplierApi } from '#/api/erp/purchase/supplier';

import { computed, onMounted, ref, watch } from 'vue';

import { useAccess } from '@vben/access';

import { Button, Select } from 'ant-design-vue';

import { getSupplierSimpleList } from '#/api/erp/purchase/supplier';

import SupplierQuickCreate from './supplier-quick-create.vue';

interface Props {
  modelValue?: number;
  supplierType?: ErpSupplierApi.SupplierType;
  disabled?: boolean;
  placeholder?: string;
}

const props = withDefaults(defineProps<Props>(), {
  modelValue: undefined,
  supplierType: 'BOTH',
  disabled: false,
  placeholder: '请选择供应商',
});

const emit = defineEmits<{
  'update:modelValue': [value?: number];
  change: [supplier?: SupplierRef];
  blur: [];
}>();

interface SupplierRef {
  id: number;
  name: string;
  supplierType?: ErpSupplierApi.SupplierType;
}

interface SupplierOption {
  label: string;
  supplierType?: ErpSupplierApi.SupplierType;
  value: number;
}

const { hasAccessByCodes } = useAccess();
const canCreateSupplier = computed(() =>
  hasAccessByCodes(['erp:supplier:create']),
);
const options = ref<SupplierOption[]>([]);
const loading = ref(false);
const quickCreateRef = ref<InstanceType<typeof SupplierQuickCreate>>();

async function loadSuppliers() {
  loading.value = true;
  try {
    const list = await getSupplierSimpleList(props.supplierType);
    options.value = list
      .filter((item) => item.id !== undefined)
      .map((item) => ({
        label: item.name,
        supplierType: item.supplierType,
        value: item.id as number,
      }));
  } finally {
    loading.value = false;
  }
}

function handleChange(rawValue: unknown) {
  const value =
    rawValue === null || rawValue === undefined || rawValue === ''
      ? undefined
      : Number(rawValue);
  emit('update:modelValue', value);
  const matched = options.value.find((option) => option.value === value);
  emit(
    'change',
    matched
      ? {
          id: matched.value,
          name: matched.label,
          supplierType: matched.supplierType,
        }
      : undefined,
  );
}

function handleQuickCreate() {
  quickCreateRef.value?.open(props.supplierType);
}

async function handleQuickCreated(supplier: { id: number; name: string }) {
  await loadSuppliers();
  emit('update:modelValue', supplier.id);
  emit('change', {
    id: supplier.id,
    name: supplier.name,
    supplierType: props.supplierType,
  });
}

watch(
  () => props.supplierType,
  () => {
    void loadSuppliers();
  },
);

onMounted(() => {
  void loadSuppliers();
});

defineExpose({ reload: loadSuppliers });
</script>

<template>
  <div class="flex w-full items-center gap-1">
    <Select
      class="min-w-0 flex-1"
      :value="modelValue"
      :options="options"
      :loading="loading"
      :disabled="disabled"
      :placeholder="placeholder"
      :allow-clear="!disabled"
      show-search
      option-filter-prop="label"
      @blur="emit('blur')"
      @change="handleChange"
    />
    <Button
      v-if="!disabled && canCreateSupplier"
      class="px-1"
      type="link"
      size="small"
      @click="handleQuickCreate"
    >
      + 新建
    </Button>
    <SupplierQuickCreate ref="quickCreateRef" @success="handleQuickCreated" />
  </div>
</template>
