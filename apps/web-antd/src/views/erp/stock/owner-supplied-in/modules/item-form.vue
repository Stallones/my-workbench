<script lang="ts" setup>
import type { ErpStockMaterialItemApi } from '#/api/erp/stock/material-item';
import type { ErpOwnerSuppliedInApi } from '#/api/erp/stock/owner-supplied-in';

import { computed, nextTick, ref, watch } from 'vue';

import { erpCountInputFormatter } from '@vben/utils';

import { Input, InputNumber } from 'ant-design-vue';

import { TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';

import StockItemSelect from '../../shared/stock-item-select.vue';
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

/** 材料变更（A 料：WORK 叶子项 + MATERIAL） */
function handleMaterialChange(
  item: ErpStockMaterialItemApi.StockSelectableItem | undefined,
  row: any,
) {
  if (!item?.id) {
    row.boqItemId = undefined;
    row.itemCode = undefined;
    row.itemName = undefined;
    row.unit = undefined;
    handleRowChange(row);
    return;
  }
  row.boqItemId = item.id;
  row.itemCode = item.itemCode;
  row.itemName = item.itemName;
  row.unit = item.stockUnit || item.unit;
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
  <div class="w-full">
    <div class="text-muted-foreground mb-2 text-xs">
      甲供 A 料：可选合同清单 WORK 叶子项（合同主材）及材料清单项
    </div>
    <Grid class="w-full">
      <template #boqItemId="{ row }">
        <StockItemSelect
          v-model:value="row.boqItemId"
          :project-id="projectId"
          owner-type="A"
          :include-work="true"
          :disabled="disabled"
          placeholder="请选择材料"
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
  </div>
</template>
