<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { nextTick, ref, watch } from 'vue';

import { getDictOptions } from '@vben/hooks';

import { Input, InputNumber, Select } from 'ant-design-vue';

import { TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';

import { ERP_FINANCE_DICT } from '../../constants';
import { usePaymentItemColumns } from '../data';

interface EditablePaymentItem extends ErpConstructionFinanceApi.PaymentItem {
  _rowKey: number;
}

const props = withDefaults(
  defineProps<{ items?: ErpConstructionFinanceApi.PaymentItem[] }>(),
  { items: () => [] },
);
const emit = defineEmits(['update:items']);

const rows = ref<EditablePaymentItem[]>([]);
const bizTypeOptions = ref(
  getDictOptions(ERP_FINANCE_DICT.PAYMENT_ITEM_BIZ_TYPE, 'string').filter(
    (option) => option.value !== 'LOAN',
  ),
);
let rowKeySeed = 0;

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: usePaymentItemColumns(),
    data: rows.value,
    minHeight: 200,
    border: true,
    rowConfig: {
      keyField: '_rowKey',
      isHover: true,
    },
    pagerConfig: {
      enabled: false,
    },
    toolbarConfig: {
      enabled: false,
    },
  } as VxeTableGridOptions<EditablePaymentItem>,
});

/** 转换成后端保存格式 */
function toPayload(
  row: EditablePaymentItem,
): ErpConstructionFinanceApi.PaymentItem {
  return {
    bizType: row.bizType,
    bizId: row.bizId,
    amount: row.amount,
    bankTxnNo: row.bankTxnNo,
    remark: row.remark,
  };
}

/** 通知父组件更新明细 */
function emitItems() {
  emit(
    'update:items',
    rows.value.map((row) => toPayload(row)),
  );
}

/** 同步明细到表格 */
async function syncGrid() {
  await nextTick();
  if (gridApi.grid) {
    await gridApi.grid.reloadData(rows.value);
  }
}

/** 监听外部传入的明细 */
watch(
  () => props.items,
  async (items) => {
    rows.value = (items ?? []).map((item) => ({
      ...item,
      _rowKey: ++rowKeySeed,
    }));
    await syncGrid();
  },
  {
    immediate: true,
    deep: true,
  },
);

/** 新增明细行 */
async function handleAdd() {
  rows.value.push({
    _rowKey: ++rowKeySeed,
    bizType: 'OTHER',
    bizId: 0,
    amount: 0,
  });
  await syncGrid();
  emitItems();
}

/** 删除明细行 */
async function handleDelete(row: EditablePaymentItem) {
  const index = rows.value.findIndex((item) => item._rowKey === row._rowKey);
  if (index !== -1) {
    rows.value.splice(index, 1);
  }
  await syncGrid();
  emitItems();
}

/** 行数据变更 */
function handleRowChange() {
  emitItems();
}

/** 校验明细 */
function validate() {
  if (rows.value.length === 0) {
    throw new Error('请添加付款明细');
  }
  const keys = new Set<string>();
  rows.value.forEach((row, index) => {
    const prefix = `第 ${index + 1} 行：`;
    if (!row.bizType) {
      throw new Error(`${prefix}请选择业务类型`);
    }
    if (!row.bizId || row.bizId <= 0) {
      throw new Error(`${prefix}业务单据编号必须大于 0`);
    }
    if (row.amount === undefined || row.amount === null || row.amount <= 0) {
      throw new Error(`${prefix}付款金额必须大于 0`);
    }
    const key = `${row.bizType}:${row.bizId}`;
    if (keys.has(key)) {
      throw new Error(`${prefix}同一业务单据不能重复付款`);
    }
    keys.add(key);
  });
}

/** 获取明细 */
function getItems() {
  return rows.value.map((row) => toPayload(row));
}

defineExpose({ getItems, validate });
</script>

<template>
  <Grid class="w-full">
    <template #bizType="{ row }">
      <Select
        v-model:value="row.bizType"
        :options="bizTypeOptions"
        class="w-full"
        placeholder="请选择业务类型"
        @change="handleRowChange"
      />
    </template>
    <template #bizId="{ row }">
      <InputNumber
        v-model:value="row.bizId"
        :min="1"
        :precision="0"
        class="w-full"
        placeholder="业务单据编号"
        @change="handleRowChange"
      />
    </template>
    <template #amount="{ row }">
      <InputNumber
        v-model:value="row.amount"
        :min="0"
        :precision="2"
        :step="0.01"
        class="w-full"
        placeholder="付款金额"
        @change="handleRowChange"
      />
    </template>
    <template #bankTxnNo="{ row }">
      <Input
        v-model:value="row.bankTxnNo"
        class="w-full"
        placeholder="银行流水号"
        @change="handleRowChange"
      />
    </template>
    <template #remark="{ row }">
      <Input
        v-model:value="row.remark"
        class="w-full"
        placeholder="备注"
        @change="handleRowChange"
      />
    </template>
    <template #actions="{ row }">
      <TableAction
        :actions="[
          {
            label: '删除',
            type: 'link',
            danger: true,
            popConfirm: {
              title: '确认删除该付款明细吗？',
              confirm: handleDelete.bind(null, row),
            },
          },
        ]"
      />
    </template>

    <template #bottom>
      <TableAction
        class="mt-2 flex justify-center"
        :actions="[
          {
            label: '添加明细',
            type: 'default',
            onClick: handleAdd,
          },
        ]"
      />
    </template>
  </Grid>
</template>
