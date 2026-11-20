<script lang="ts" setup>
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';
import type { ErpOwnerSuppliedInApi } from '#/api/erp/stock/owner-supplied-in';

import { computed, nextTick, ref, watch } from 'vue';

import { erpCountInputFormatter } from '@vben/utils';

import { Input, InputNumber, Select } from 'ant-design-vue';

import { TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import { getBoqMaterialList } from '#/api/erp/construction/owner-finance';

import { useFormItemColumns } from '../data';

interface Props {
  items?: ErpOwnerSuppliedInApi.OwnerSuppliedInItem[];
  disabled?: boolean;
  projectId?: number;
}

const props = withDefaults(defineProps<Props>(), {
  items: () => [],
  disabled: false,
  projectId: undefined,
});

const emit = defineEmits(['update:items', 'update:totalCount']);

const tableData = ref<ErpOwnerSuppliedInApi.OwnerSuppliedInItem[]>([]);
const materialOptions = ref<ErpConstructionOwnerFinanceApi.BoqItemSimple[]>([]);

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

/** 合计数量 */
const totalCount = computed(() =>
  tableData.value.reduce((sum, item) => sum + (item.count || 0), 0),
);

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: useFormItemColumns(props.disabled),
    data: tableData.value,
    minHeight: 250,
    autoResize: true,
    border: true,
    rowConfig: {
      keyField: 'id',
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

/** 监听外部传入的明细 */
watch(
  () => props.items,
  async (items) => {
    tableData.value = items ? [...items] : [];
    await nextTick();
    await gridApi.grid.reloadData(tableData.value);
    emit('update:totalCount', totalCount.value);
  },
  { immediate: true },
);

/** 新增行 */
function handleAdd() {
  tableData.value.push({
    boqItemId: undefined as unknown as number,
    count: 1,
    remark: undefined,
  });
  emit('update:items', [...tableData.value]);
}

/** 删除行 */
function handleDelete(row: ErpOwnerSuppliedInApi.OwnerSuppliedInItem) {
  const index = tableData.value.indexOf(row);
  if (index !== -1) {
    tableData.value.splice(index, 1);
  }
  emit('update:items', [...tableData.value]);
  emit('update:totalCount', totalCount.value);
}

/** 材料变更 */
function handleMaterialChange(boqItemId: any, row: any) {
  const material = materialOptions.value.find((m) => m.id === boqItemId);
  if (!material) {
    return;
  }
  row.boqItemId = boqItemId;
  row.itemCode = material.itemCode;
  row.itemName = material.itemName;
  row.unit = material.stockUnit || material.unit;
  handleRowChange(row);
}

/** 行变更 */
function handleRowChange(_row: any) {
  emit('update:items', [...tableData.value]);
  emit('update:totalCount', totalCount.value);
}

/** 校验 */
function validate() {
  if (tableData.value.length === 0) {
    throw new Error('请添加甲供材料明细');
  }
  for (let i = 0; i < tableData.value.length; i++) {
    const item = tableData.value[i];
    if (!item?.boqItemId) {
      throw new Error(`第 ${i + 1} 行：材料不能为空`);
    }
    if (!item.count || item.count <= 0) {
      throw new Error(`第 ${i + 1} 行：数量必须大于 0`);
    }
  }
}

defineExpose({ validate });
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
        @change="handleMaterialChange($event, row)"
      />
    </template>
    <template #remark="{ row }">
      <Input v-if="!disabled" v-model:value="row.remark" class="w-full" />
      <span v-else>{{ row.remark || '-' }}</span>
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
          <span>数量：{{ erpCountInputFormatter(totalCount) }}</span>
        </div>
      </div>
      <TableAction
        v-if="!disabled"
        class="mt-2 flex justify-center"
        :actions="[
          {
            label: '添加甲供材料',
            type: 'default',
            onClick: handleAdd,
          },
        ]"
      />
    </template>
  </Grid>
</template>
