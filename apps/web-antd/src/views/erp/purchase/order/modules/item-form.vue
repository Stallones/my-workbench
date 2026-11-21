<script lang="ts" setup>
import type { ErpPurchaseOrderApi } from '#/api/erp/purchase/order';
import type { ErpStockMaterialItemApi } from '#/api/erp/stock/material-item';

import { computed, nextTick, ref, watch } from 'vue';

import {
  erpCountInputFormatter,
  erpPriceInputFormatter,
  erpPriceMultiply,
} from '@vben/utils';

import { Checkbox, Input, InputNumber } from 'ant-design-vue';

import { TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import { getStockSelectableList } from '#/api/erp/stock/material-item';

import StockItemSelect from '../../../stock/shared/stock-item-select.vue';
import { useFormItemColumns } from '../data';

interface Props {
  items?: ErpPurchaseOrderApi.PurchaseOrderItem[];
  contractId?: number;
  disabled?: boolean;
  discountPercent?: number;
  projectId?: number;
}

const props = withDefaults(defineProps<Props>(), {
  items: () => [],
  contractId: undefined,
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
const includeWork = ref(false); // 是否含合同主材（WORK 叶子项）
let workChecked = false; // 编辑回显时是否已探测过 WORK 行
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

/**
 * 编辑回显时探测订单行是否含合同主材（WORK）。
 * WORK 项不在默认选品范围内，必须展开 includeWork 才能正确显示名称、避免误清空。
 */
async function detectWorkItems(items: ErpPurchaseOrderApi.PurchaseOrderItem[]) {
  if (workChecked || !props.projectId || items.length === 0) {
    return;
  }
  workChecked = true;
  try {
    const options = await getStockSelectableList({
      projectId: props.projectId,
      contractId: props.contractId,
      ownerType: 'B',
      includeWork: true,
    });
    const workIds = new Set(
      options
        .filter((item) => item.itemType === 'WORK' && item.id !== undefined)
        .map((item) => item.id),
    );
    if (items.some((item) => item.boqItemId && workIds.has(item.boqItemId))) {
      includeWork.value = true;
    }
  } catch {
    // 探测失败不阻断编辑，最坏情况为 WORK 行显示编号
  }
}

/** 监听外部传入的列数据 */
watch(
  () => props.items,
  async (items) => {
    if (!items) {
      return;
    }
    await detectWorkItems(items);
    items.forEach((item, index) => {
      if (item.seq === undefined || item.seq === null) {
        item.seq = index + 1;
      }
      initRow(item);
    });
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
    // 行键使用 seq，新增行必须编号，否则删除按 seq 定位会失效
    seq:
      Math.max(0, ...tableData.value.map((item) => Number(item.seq ?? 0))) + 1,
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

/** 处理材料变更（B 料默认 MATERIAL，勾选后可含 WORK 叶子项） */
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
  <div class="w-full">
    <div class="mb-2 flex items-center space-x-2">
      <Checkbox v-if="!disabled" v-model:checked="includeWork">
        含合同主材(WORK)
      </Checkbox>
      <span class="text-muted-foreground text-xs">
        乙供 B 料默认仅材料清单项；勾选后可选择合同清单 WORK
        叶子项（合同主材转乙购）
      </span>
    </div>
    <Grid class="w-full">
      <template #boqItemId="{ row }">
        <StockItemSelect
          v-model:value="row.boqItemId"
          :project-id="projectId"
          :contract-id="contractId"
          owner-type="B"
          :include-work="includeWork"
          :disabled="disabled"
          placeholder="请选择材料"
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
        <span v-else>{{
          erpPriceInputFormatter(row.purchasePrice) || '-'
        }}</span>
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
              <span>
                税额：{{ erpPriceInputFormatter(summaries.taxPrice) }}
              </span>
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
  </div>
</template>
