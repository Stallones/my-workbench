<script lang="ts" setup>
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';
import type { ErpPurchaseOrderApi } from '#/api/erp/purchase/order';

import { computed, nextTick, ref, watch } from 'vue';

import {
  erpCountInputFormatter,
  erpPriceInputFormatter,
  erpPriceMultiply,
} from '@vben/utils';

import { Input, InputNumber, Select } from 'ant-design-vue';

import { TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import { getBoqMaterialList } from '#/api/erp/construction/owner-finance';

import { useFormItemColumns } from '../data';

interface Props {
  items?: ErpPurchaseOrderApi.PurchaseOrderItem[];
  disabled?: boolean;
  discountPercent?: number;
  projectId?: number;
}

const props = withDefaults(defineProps<Props>(), {
  items: () => [],
  disabled: false,
  discountPercent: 0,
  projectId: undefined,
});

const emit = defineEmits([
  'update:items',
  'update:discountPrice',
  'update:totalPrice',
]);

const tableData = ref<ErpPurchaseOrderApi.PurchaseOrderItem[]>([]); // 表格数据
const materialOptions = ref<ErpConstructionOwnerFinanceApi.BoqItemSimple[]>([]); // 材料下拉选项

/** 加载项目的 BOQ 材料项 */
async function loadMaterialOptions(projectId?: number) {
  if (!projectId) {
    materialOptions.value = [];
    return;
  }
  materialOptions.value = await getBoqMaterialList({
    projectId,
    status: 0,
  });
}

watch(
  () => props.projectId,
  async (projectId) => {
    await loadMaterialOptions(projectId);
  },
  { immediate: true },
);

/** 获取表格合计数据 */
const summaries = computed(() => {
  return {
    count: tableData.value.reduce((sum, item) => sum + (item.count || 0), 0),
    totalProductPrice: tableData.value.reduce(
      (sum, item) => sum + (item.totalProductPrice || 0),
      0,
    ),
    taxPrice: tableData.value.reduce(
      (sum, item) => sum + (item.taxPrice || 0),
      0,
    ),
    totalPrice: tableData.value.reduce(
      (sum, item) => sum + (item.totalPrice || 0),
      0,
    ),
  };
});

/** 表格配置 */
const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: useFormItemColumns(props.disabled),
    data: tableData.value,
    minHeight: 250,
    autoResize: true,
    border: true,
    rowConfig: {
      keyField: 'seq',
      isHover: true,
    },
    pagerConfig: {
      enabled: false,
    },
    toolbarConfig: {
      enabled: false,
    },
  },
});

/** 监听外部传入的列数据 */
watch(
  () => props.items,
  async (items) => {
    if (!items) {
      return;
    }
    items.forEach((item) => initRow(item));
    tableData.value = [...items];
    await nextTick(); // 特殊：保证 gridApi 已经初始化
    await gridApi.grid.reloadData(tableData.value);
  },
  {
    immediate: true,
  },
);

/** 计算 discountPrice、totalPrice 价格 */
watch(
  () => [tableData.value, props.discountPercent],
  () => {
    const totalPrice = tableData.value.reduce(
      (prev, curr) => prev + (curr.totalPrice || 0),
      0,
    );
    const discountPrice =
      props.discountPercent === null || props.discountPercent === undefined
        ? 0
        : erpPriceMultiply(totalPrice, props.discountPercent / 100);
    const finalTotalPrice = totalPrice - discountPrice!;
    // 通知父组件更新
    emit('update:discountPrice', discountPrice);
    emit('update:totalPrice', finalTotalPrice);
  },
  { deep: true },
);

/** 处理新增 */
function handleAdd() {
  const newRow: ErpPurchaseOrderApi.PurchaseOrderItem = {
    id: undefined,
    boqItemId: undefined,
    itemCode: undefined,
    itemName: undefined,
    unit: undefined,
    purchasePrice: undefined,
    count: 1,
    taxPercent: 0,
    taxPrice: undefined,
    totalProductPrice: undefined,
    totalPrice: undefined,
    remark: undefined,
  };
  tableData.value.push(newRow);
  // 通知父组件更新
  emit('update:items', [...tableData.value]);
}

/** 处理删除 */
function handleDelete(row: ErpPurchaseOrderApi.PurchaseOrderItem) {
  const index = tableData.value.findIndex((item) => item.seq === row.seq);
  if (index !== -1) {
    tableData.value.splice(index, 1);
  }
  // 通知父组件更新
  emit('update:items', [...tableData.value]);
}

/** 处理材料变更 */
function handleMaterialChange(boqItemId: any, row: any) {
  const material = materialOptions.value.find((m) => m.id === boqItemId);
  if (!material) {
    return;
  }
  row.boqItemId = boqItemId;
  row.itemCode = material.itemCode;
  row.itemName = material.itemName;
  row.unit = material.stockUnit || material.unit;
  row.count = row.count || 1;
  initRow(row);
  handleRowChange(row);
}

/** 处理行数据变更 */
function handleRowChange(row: any) {
  initRow(row);
  const index = tableData.value.findIndex((item) => item.seq === row.seq);
  if (index === -1) {
    tableData.value.push(row);
  } else {
    tableData.value[index] = row;
  }
  emit('update:items', [...tableData.value]);
}

/** 初始化行数据 */
function initRow(row: ErpPurchaseOrderApi.PurchaseOrderItem) {
  if (
    row.purchasePrice !== null &&
    row.purchasePrice !== undefined &&
    row.count !== null &&
    row.count !== undefined
  ) {
    row.totalProductPrice = erpPriceMultiply(row.purchasePrice, row.count) ?? 0;
    row.taxPrice =
      erpPriceMultiply(row.totalProductPrice, (row.taxPercent || 0) / 100) ?? 0;
    row.totalPrice = row.totalProductPrice + row.taxPrice;
  } else {
    row.totalProductPrice = undefined;
    row.taxPrice = undefined;
    row.totalPrice = undefined;
  }
}

/** 表单校验 */
function validate() {
  for (let i = 0; i < tableData.value.length; i++) {
    const item = tableData.value[i];
    if (item) {
      if (!item.boqItemId) {
        throw new Error(`第 ${i + 1} 行：材料不能为空`);
      }
      if (!item.count || item.count <= 0) {
        throw new Error(`第 ${i + 1} 行：材料数量不能为空`);
      }
      if (!item.purchasePrice || item.purchasePrice <= 0) {
        throw new Error(`第 ${i + 1} 行：采购单价不能为空`);
      }
    }
  }
}

defineExpose({
  validate,
});
</script>

<template>
  <Grid class="w-full">
    <template #boqItemId="{ row }">
      <Select
        v-model:value="row.boqItemId"
        :options="materialOptions"
        :field-names="{ label: 'itemName', value: 'id' }"
        :disabled="disabled"
        class="w-full"
        placeholder="请选择材料"
        show-search
        :filter-option="
          (input: string, option: any) =>
            `${option.itemName ?? ''}${option.itemCode ?? ''}`
              .toLowerCase()
              .includes(input.toLowerCase())
        "
        @change="handleMaterialChange($event, row)"
      />
    </template>
    <template #count="{ row }">
      <InputNumber
        v-if="!disabled"
        v-model:value="row.count"
        :min="0"
        :precision="3"
        @change="handleRowChange(row)"
      />
      <span v-else>{{ erpCountInputFormatter(row.count) || '-' }}</span>
    </template>
    <template #purchasePrice="{ row }">
      <InputNumber
        v-if="!disabled"
        v-model:value="row.purchasePrice"
        :min="0"
        :precision="2"
        @change="handleRowChange(row)"
      />
      <span v-else>{{ erpPriceInputFormatter(row.purchasePrice) || '-' }}</span>
    </template>
    <template #remark="{ row }">
      <Input v-if="!disabled" v-model:value="row.remark" class="w-full" />
      <span v-else>{{ row.remark || '-' }}</span>
    </template>
    <template #taxPercent="{ row }">
      <InputNumber
        v-if="!disabled"
        v-model:value="row.taxPercent"
        :min="0"
        :max="100"
        :precision="2"
        @change="handleRowChange(row)"
      />
      <span v-else>{{ row.taxPercent || '-' }}</span>
    </template>
    <template #actions="{ row }">
      <TableAction
        :actions="[
          {
            label: '删除',
            type: 'link',
            danger: true,
            popConfirm: {
              title: '确认删除该材料吗？',
              confirm: handleDelete.bind(null, row),
            },
          },
        ]"
      />
    </template>

    <template #bottom>
      <div class="mt-2 rounded border border-border bg-muted p-2">
        <div class="flex justify-between text-sm text-muted-foreground">
          <span class="font-medium text-foreground">合计：</span>
          <div class="flex space-x-4">
            <span>数量：{{ erpCountInputFormatter(summaries.count) }}</span>
            <span>
              金额：{{ erpPriceInputFormatter(summaries.totalProductPrice) }}
            </span>
            <span>税额：{{ erpPriceInputFormatter(summaries.taxPrice) }}</span>
            <span>
              含税合计：{{ erpPriceInputFormatter(summaries.totalPrice) }}
            </span>
          </div>
        </div>
      </div>
      <TableAction
        v-if="!disabled"
        class="mt-2 flex justify-center"
        :actions="[
          {
            label: '添加采购材料',
            type: 'default',
            onClick: handleAdd,
          },
        ]"
      />
    </template>
  </Grid>
</template>
