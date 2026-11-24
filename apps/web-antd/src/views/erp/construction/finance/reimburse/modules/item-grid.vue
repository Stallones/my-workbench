<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { nextTick, onMounted, ref, watch } from 'vue';

import { Input, InputNumber, Select, Tag } from 'ant-design-vue';

import { TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import { getCostCodeSimpleList } from '#/api/erp/construction/finance';
import {
  getTeamSimpleList,
  getWorkerSimpleList,
} from '#/api/erp/construction/labor';
import { getMachineSimpleList } from '#/api/erp/construction/machine';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { resolveDefaultProjectId } from '#/views/erp/construction/shared/use-default-project';

import { getExpenseCategoryOptions, useReimburseItemColumns } from '../data';

interface MachineOption {
  fuelIncluded?: boolean;
  id?: number;
  name?: string;
  repairIncluded?: boolean;
}

interface EditableReimburseItem
  extends ErpConstructionFinanceApi.ReimburseItem {
  _rowKey: number;
  /** 覆盖原因（仅机械含油/含修冲突行使用，提交时写入 remark） */
  overrideReason?: string;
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
const machineOptions = ref<MachineOption[]>([]);
const defaultProjectId = ref<number>();
const expenseCategoryOptions = ref(getExpenseCategoryOptions());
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

/** 机械油料/维修费用类型 */
function isMachineExpenseCategory(category?: string) {
  return category === 'MACHINE_FUEL' || category === 'MACHINE_REPAIR';
}

/** 当前行选中的机械 */
function getSelectedMachine(row: EditableReimburseItem) {
  return machineOptions.value.find((machine) => machine.id === row.machineId);
}

/** 机械租金已含油/含修，与当前费用类型构成重复计费冲突 */
function isIncludedConflict(row: EditableReimburseItem) {
  if (!row.machineId || !isMachineExpenseCategory(row.expenseCategory)) {
    return false;
  }
  const machine = getSelectedMachine(row);
  if (!machine) {
    return false;
  }
  return row.expenseCategory === 'MACHINE_FUEL'
    ? machine.fuelIncluded === true
    : machine.repairIncluded === true;
}

/** 转换成后端保存格式 */
function toPayload(
  row: EditableReimburseItem,
): ErpConstructionFinanceApi.ReimburseItem {
  const conflict = isIncludedConflict(row);
  return {
    projectId: row.projectId,
    costCodeId: row.costCodeId ?? 0,
    expenseCategory: row.expenseCategory,
    amount: row.amount,
    taxAmount: 0,
    invoiceNo: row.invoiceNo,
    workerId: row.workerId,
    teamId: row.teamId,
    machineId: isMachineExpenseCategory(row.expenseCategory)
      ? row.machineId
      : undefined,
    allowIncludedOverride: conflict,
    description: row.description,
    remark: conflict ? row.overrideReason?.trim() : row.remark,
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
    rows.value = (items ?? []).map((item) => {
      const expenseCategory =
        props.fixedExpenseCategory ?? item.expenseCategory;
      return {
        ...item,
        expenseCategory,
        // 机械油修行的原备注可能即为覆盖原因，回显到覆盖原因输入框
        overrideReason: isMachineExpenseCategory(expenseCategory)
          ? item.remark
          : undefined,
        _rowKey: ++rowKeySeed,
      };
    });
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
    projectId: defaultProjectId.value,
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

/** 费用类型切换：切离机械油修时清空关联机械与覆盖原因 */
function handleExpenseCategoryChange(row: EditableReimburseItem) {
  if (!isMachineExpenseCategory(row.expenseCategory)) {
    row.machineId = undefined;
    row.overrideReason = undefined;
  }
  handleRowChange();
}

/** 关联机械切换：新机械不再冲突时清空旧的覆盖原因 */
function handleMachineChange(row: EditableReimburseItem) {
  if (!isIncludedConflict(row)) {
    row.overrideReason = undefined;
  }
  handleRowChange();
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
    if (isIncludedConflict(row) && !row.overrideReason?.trim()) {
      throw new Error(`${prefix}机械租金已含油/含修，请填写覆盖原因`);
    }
  });
}

/** 获取明细 */
function getItems() {
  return rows.value.map((row) => toPayload(row));
}

defineExpose({ getItems, validate });

onMounted(async () => {
  // 任一字典接口 403/异常时不应清空其他下拉选项
  const [workers, teams, projects, costCodes, machines] =
    await Promise.allSettled([
      getWorkerSimpleList(),
      getTeamSimpleList(),
      getProjectSimpleList(),
      getCostCodeSimpleList(),
      getMachineSimpleList({ status: 0 }),
    ]);
  if (workers.status === 'fulfilled') {
    workerOptions.value =
      workers.value as unknown as ErpConstructionFinanceApi.ReimburseItem[];
  }
  if (teams.status === 'fulfilled') {
    teamOptions.value =
      teams.value as unknown as ErpConstructionFinanceApi.ReimburseItem[];
  }
  if (projects.status === 'fulfilled') {
    defaultProjectId.value = resolveDefaultProjectId(projects.value);
    projectOptions.value =
      projects.value as unknown as ErpConstructionFinanceApi.ReimburseItem[];
  }
  if (costCodes.status === 'fulfilled') {
    costCodeOptions.value =
      costCodes.value as unknown as ErpConstructionFinanceApi.ReimburseItem[];
  }
  if (machines.status === 'fulfilled') {
    machineOptions.value = machines.value.map((machine: MachineOption) => ({
      id: machine.id,
      name: machine.name,
      fuelIncluded: machine.fuelIncluded,
      repairIncluded: machine.repairIncluded,
    }));
  }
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
        @change="handleExpenseCategoryChange(row)"
      />
    </template>
    <template #machineId="{ row }">
      <template v-if="isMachineExpenseCategory(row.expenseCategory)">
        <Select
          v-model:value="row.machineId"
          :options="machineOptions"
          :field-names="{ label: 'name', value: 'id' }"
          class="w-full"
          allow-clear
          show-search
          placeholder="公共/未指定机械"
          @change="handleMachineChange(row)"
        />
        <Tag v-if="isIncludedConflict(row)" color="red" class="mt-1">
          租金含油/含修，需填写覆盖原因
        </Tag>
      </template>
      <span v-else>-</span>
    </template>
    <template #overrideReason="{ row }">
      <Input
        v-if="
          isMachineExpenseCategory(row.expenseCategory) &&
          isIncludedConflict(row)
        "
        v-model:value="row.overrideReason"
        class="w-full"
        placeholder="必填：为何仍需报销"
        @change="handleRowChange"
      />
      <span v-else>-</span>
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
