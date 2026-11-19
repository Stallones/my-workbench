<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { nextTick, onMounted, ref, watch } from 'vue';

import { getDictOptions } from '@vben/hooks';

import { Input, InputNumber, Select } from 'ant-design-vue';

import { TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import { getCostCodeSimpleList } from '#/api/erp/construction/finance';
import {
  getTeamSimpleList,
  getWorkerSimpleList,
} from '#/api/erp/construction/labor';
import { getProjectSimpleList } from '#/api/erp/construction/project';

import { ERP_FINANCE_DICT } from '../../constants';
import { useReimburseItemColumns } from '../data';

interface EditableReimburseItem
  extends ErpConstructionFinanceApi.ReimburseItem {
  _rowKey: number;
}

const props = withDefaults(
  defineProps<{
    fixedExpenseCategory?: string;
    items?: ErpConstructionFinanceApi.ReimburseItem[];
    payWithSalary?: boolean;
  }>(),
  {
    fixedExpenseCategory: undefined,
    items: () => [],
    payWithSalary: false,
  },
);
const emit = defineEmits(['update:items']);

const rows = ref<EditableReimburseItem[]>([]);
const workerOptions = ref<ErpConstructionFinanceApi.ReimburseItem[]>([]);
const teamOptions = ref<ErpConstructionFinanceApi.ReimburseItem[]>([]);
const projectOptions = ref<ErpConstructionFinanceApi.ReimburseItem[]>([]);
const costCodeOptions = ref<ErpConstructionFinanceApi.ReimburseItem[]>([]);
const expenseCategoryOptions = ref(
  getDictOptions(ERP_FINANCE_DICT.EXPENSE_CATEGORY, 'string'),
);
let rowKeySeed = 0;

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: useReimburseItemColumns(),
    data: rows.value,
    minHeight: 220,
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
  } as VxeTableGridOptions<EditableReimburseItem>,
});

/** 转换成后端保存格式 */
function toPayload(
  row: EditableReimburseItem,
): ErpConstructionFinanceApi.ReimburseItem {
  return {
    projectId: row.projectId,
    costCodeId: row.costCodeId ?? 0,
    expenseCategory: row.expenseCategory,
    amount: row.amount,
    taxAmount: row.taxAmount ?? 0,
    workerId: row.workerId,
    teamId: row.teamId,
    description: row.description,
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
      expenseCategory: props.fixedExpenseCategory ?? item.expenseCategory,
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
    expenseCategory: props.fixedExpenseCategory ?? 'MISC',
    amount: 0,
    taxAmount: 0,
    costCodeId: 0,
  } as EditableReimburseItem);
  await syncGrid();
  emitItems();
}

/** 删除明细行 */
async function handleDelete(row: EditableReimburseItem) {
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
    throw new Error('请添加报销明细');
  }
  rows.value.forEach((row, index) => {
    const prefix = `第 ${index + 1} 行：`;
    if (!row.expenseCategory) {
      throw new Error(`${prefix}请选择费用类型`);
    }
    if (row.amount === undefined || row.amount === null || row.amount <= 0) {
      throw new Error(`${prefix}金额必须大于 0`);
    }
    if (
      row.taxAmount !== undefined &&
      row.taxAmount !== null &&
      (row.taxAmount < 0 || Number(row.taxAmount) > Number(row.amount))
    ) {
      throw new Error(`${prefix}税额不能小于 0 或大于金额`);
    }
    if (
      (props.payWithSalary || row.expenseCategory === 'WORKER_TRAVEL') &&
      !row.workerId
    ) {
      throw new Error(
        `${prefix}${
          row.expenseCategory === 'WORKER_TRAVEL'
            ? '工人车船杂费必须选择工人'
            : '随工资发放时明细必须选择工人'
        }`,
      );
    }
  });
}

/** 获取明细 */
function getItems() {
  return rows.value.map((row) => toPayload(row));
}

defineExpose({ getItems, validate });

onMounted(async () => {
  const [workers, teams, projects, costCodes] = await Promise.all([
    getWorkerSimpleList(),
    getTeamSimpleList(),
    getProjectSimpleList(),
    getCostCodeSimpleList(),
  ]);
  workerOptions.value =
    workers as unknown as ErpConstructionFinanceApi.ReimburseItem[];
  teamOptions.value =
    teams as unknown as ErpConstructionFinanceApi.ReimburseItem[];
  projectOptions.value =
    projects as unknown as ErpConstructionFinanceApi.ReimburseItem[];
  costCodeOptions.value =
    costCodes as unknown as ErpConstructionFinanceApi.ReimburseItem[];
});
</script>

<template>
  <Grid class="w-full">
    <template #expenseCategory="{ row }">
      <Select
        v-model:value="row.expenseCategory"
        :options="expenseCategoryOptions"
        :disabled="Boolean(fixedExpenseCategory)"
        class="w-full"
        placeholder="请选择费用类型"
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
        placeholder="金额"
        @change="handleRowChange"
      />
    </template>
    <template #taxAmount="{ row }">
      <InputNumber
        v-model:value="row.taxAmount"
        :min="0"
        :precision="2"
        :step="0.01"
        class="w-full"
        placeholder="税额"
        @change="handleRowChange"
      />
    </template>
    <template #workerId="{ row }">
      <Select
        v-model:value="row.workerId"
        :options="workerOptions"
        :field-names="{ label: 'name', value: 'id' }"
        class="w-full"
        allow-clear
        show-search
        placeholder="请选择工人"
        @change="handleRowChange"
      />
    </template>
    <template #teamId="{ row }">
      <Select
        v-model:value="row.teamId"
        :options="teamOptions"
        :field-names="{ label: 'name', value: 'id' }"
        class="w-full"
        allow-clear
        show-search
        placeholder="请选择班组"
        @change="handleRowChange"
      />
    </template>
    <template #projectId="{ row }">
      <Select
        v-model:value="row.projectId"
        :options="projectOptions"
        :field-names="{ label: 'name', value: 'id' }"
        class="w-full"
        allow-clear
        show-search
        placeholder="默认取单头项目"
        @change="handleRowChange"
      />
    </template>
    <template #costCodeId="{ row }">
      <Select
        v-model:value="row.costCodeId"
        :options="costCodeOptions"
        :field-names="{ label: 'name', value: 'id' }"
        class="w-full"
        allow-clear
        show-search
        placeholder="请选择成本科目"
        @change="handleRowChange"
      />
    </template>
    <template #description="{ row }">
      <Input
        v-model:value="row.description"
        class="w-full"
        placeholder="费用说明"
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
              title: '确认删除该报销明细吗？',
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
