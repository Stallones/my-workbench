<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { nextTick, onMounted, ref, watch } from 'vue';

import { getDictOptions } from '@vben/hooks';

import { Input, InputNumber, Select } from 'ant-design-vue';

import { TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  getWorkerSimpleList,
  getWorkTypeSimpleList,
} from '#/api/erp/construction/labor';

import { ERP_LABOR_DICT, formatMoney } from '../../constants';

interface EditableWorkLogItem extends ErpConstructionLaborApi.WorkLogItem {
  _rowKey: number;
}

const props = withDefaults(
  defineProps<{ items?: ErpConstructionLaborApi.WorkLogItem[] }>(),
  { items: () => [] },
);
const emit = defineEmits(['update:items']);

const rows = ref<EditableWorkLogItem[]>([]);
const workerOptions = ref<ErpConstructionLaborApi.Worker[]>([]);
const workTypeOptions = ref<ErpConstructionLaborApi.WorkType[]>([]);
const attendanceOptions = ref(getDictOptions(ERP_LABOR_DICT.ATTENDANCE_TYPE));
let rowKeySeed = 0;

/** 出勤类型对应默认正常工时 */
const attendanceHours: Record<string, number> = {
  FULL: 9,
  HALF: 4.5,
  LEAVE: 0,
};
/** 标准日工时：小时单价 = 日工价 ÷ 9 */
const DAILY_HOURS = 9;

/** 保留 6 位小数（与后端 HALF_UP 口径一致） */
function round6(value: number) {
  return Math.round((value + Number.EPSILON) * 1e6) / 1e6;
}

/** 前端即时计算加班费与当日合计，最终以后端返回为准 */
function recalcRow(row: EditableWorkLogItem) {
  if (row.attendanceType === 'LEAVE') {
    row.overtimePay = 0;
    row.amount = 0;
    return;
  }
  const dailyWage = Number(row.dailyWage ?? 0);
  const unitPrice = dailyWage / DAILY_HOURS;
  const multiplier = Number(row.overtimeMultiplier ?? 1);
  const overtimePay = unitPrice * Number(row.overtimeHours ?? 0) * multiplier;
  const normalPay = unitPrice * Number(row.normalHours ?? 0);
  row.overtimePay = round6(overtimePay);
  row.amount = round6(normalPay + overtimePay);
}

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: [
      {
        type: 'seq',
        title: '序号',
        width: 60,
        fixed: 'left',
      },
      {
        field: 'workerId',
        title: '工人',
        minWidth: 140,
        slots: { default: 'workerId' },
      },
      {
        field: 'workTypeId',
        title: '工种',
        minWidth: 130,
        slots: { default: 'workTypeId' },
      },
      {
        field: 'attendanceType',
        title: '出勤类型',
        minWidth: 110,
        slots: { default: 'attendanceType' },
      },
      {
        field: 'dailyWage',
        title: '日工价（元/天）',
        minWidth: 130,
        slots: { default: 'dailyWage' },
      },
      {
        field: 'normalHours',
        title: '正常工时',
        minWidth: 110,
        slots: { default: 'normalHours' },
      },
      {
        field: 'overtimeHours',
        title: '加班工时',
        minWidth: 110,
        slots: { default: 'overtimeHours' },
      },
      {
        field: 'overtimePay',
        title: '加班费',
        minWidth: 110,
        align: 'right',
        slots: { default: 'overtimePay' },
      },
      {
        field: 'amount',
        title: '当日合计',
        minWidth: 110,
        align: 'right',
        slots: { default: 'amount' },
      },
      {
        field: 'remark',
        title: '备注',
        minWidth: 150,
        slots: { default: 'remark' },
      },
      {
        title: '操作',
        width: 80,
        slots: { default: 'actions' },
      },
    ],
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
  } as VxeTableGridOptions<EditableWorkLogItem>,
});

/** 转换成后端保存格式 */
function toPayload(
  row: EditableWorkLogItem,
): ErpConstructionLaborApi.WorkLogItem {
  return {
    workerId: row.workerId,
    workTypeId: row.workTypeId,
    attendanceType: row.attendanceType,
    dailyWage: row.dailyWage,
    normalHours: row.normalHours,
    overtimeHours: row.overtimeHours,
    overtimeMultiplier: row.overtimeMultiplier ?? 1,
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

/** 同步到表格 */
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
  },
);

/** 新增明细行 */
async function handleAdd() {
  rows.value.push({
    _rowKey: ++rowKeySeed,
    attendanceType: 'FULL',
    normalHours: 9,
    overtimeHours: 0,
    overtimeMultiplier: 1,
  });
  await syncGrid();
  emitItems();
}

/** 删除明细行 */
async function handleDelete(row: EditableWorkLogItem) {
  const index = rows.value.findIndex((item) => item._rowKey === row._rowKey);
  if (index !== -1) {
    rows.value.splice(index, 1);
  }
  await syncGrid();
  emitItems();
}

/** 行数据变更 */
function handleRowChange(_row: EditableWorkLogItem) {
  emitItems();
}

/** 选择工人：带出工种与有效日工价 */
function handleWorkerChange(row: EditableWorkLogItem) {
  const worker = workerOptions.value.find((item) => item.id === row.workerId);
  if (worker) {
    row.workTypeId = worker.workTypeId;
    const wage = worker.effectiveDailyWage ?? worker.defaultDailyWage;
    // 未配置工价时清空，避免沿用上一行的旧工价
    row.dailyWage =
      wage !== undefined && wage !== null && Number(wage) > 0
        ? Number(wage)
        : undefined;
  }
  recalcRow(row);
  emitItems();
}

/** 出勤类型变化：默认 9 / 4.5 / 0 小时 */
function handleAttendanceChange(row: EditableWorkLogItem) {
  row.normalHours = attendanceHours[row.attendanceType ?? 'FULL'] ?? 9;
  recalcRow(row);
  emitItems();
}

/** 日工价/工时变化：即时重算加班费与合计 */
function handleCalcChange(row: EditableWorkLogItem) {
  recalcRow(row);
  emitItems();
}

/** 校验明细 */
function validate() {
  if (rows.value.length === 0) {
    throw new Error('请添加工人记工明细');
  }
  rows.value.forEach((row, index) => {
    if (!row.workerId) {
      throw new Error(`第 ${index + 1} 行：请选择工人`);
    }
    if (!row.attendanceType) {
      throw new Error(`第 ${index + 1} 行：请选择出勤类型`);
    }
    if (row.attendanceType !== 'LEAVE' && !(Number(row.dailyWage) > 0)) {
      throw new Error(`第 ${index + 1} 行：请输入大于 0 的日工价`);
    }
    if (row.normalHours === undefined || row.normalHours === null) {
      throw new Error(`第 ${index + 1} 行：请输入正常工时`);
    }
    if (row.overtimeHours === undefined || row.overtimeHours === null) {
      throw new Error(`第 ${index + 1} 行：请输入加班工时`);
    }
  });
}

/** 获取明细 */
function getItems() {
  return rows.value.map((row) => toPayload(row));
}

defineExpose({ getItems, validate });

onMounted(async () => {
  workerOptions.value = await getWorkerSimpleList();
  workTypeOptions.value = await getWorkTypeSimpleList();
});
</script>

<template>
  <Grid class="w-full">
    <template #workerId="{ row }">
      <Select
        v-model:value="row.workerId"
        :options="workerOptions"
        :field-names="{ label: 'name', value: 'id' }"
        class="w-full"
        show-search
        placeholder="请选择工人"
        @change="handleWorkerChange(row)"
      />
    </template>
    <template #workTypeId="{ row }">
      <Select
        v-model:value="row.workTypeId"
        :options="workTypeOptions"
        :field-names="{ label: 'name', value: 'id' }"
        class="w-full"
        allow-clear
        show-search
        placeholder="请选择工种"
        @change="handleRowChange(row)"
      />
    </template>
    <template #attendanceType="{ row }">
      <Select
        v-model:value="row.attendanceType"
        :options="attendanceOptions"
        class="w-full"
        placeholder="请选择"
        @change="handleAttendanceChange(row)"
      />
    </template>
    <template #dailyWage="{ row }">
      <InputNumber
        v-model:value="row.dailyWage"
        :min="0"
        :precision="2"
        :step="10"
        class="w-full"
        placeholder="元/天"
        @change="handleCalcChange(row)"
      />
    </template>
    <template #normalHours="{ row }">
      <InputNumber
        v-model:value="row.normalHours"
        :min="0"
        :precision="2"
        :step="0.5"
        class="w-full"
        @change="handleCalcChange(row)"
      />
    </template>
    <template #overtimeHours="{ row }">
      <InputNumber
        v-model:value="row.overtimeHours"
        :min="0"
        :precision="2"
        :step="0.5"
        class="w-full"
        @change="handleCalcChange(row)"
      />
    </template>
    <template #overtimePay="{ row }">
      <span>{{ formatMoney(row.overtimePay) }}</span>
    </template>
    <template #amount="{ row }">
      <span>{{ formatMoney(row.amount) }}</span>
    </template>
    <template #remark="{ row }">
      <Input v-model:value="row.remark" class="w-full" placeholder="备注" />
    </template>
    <template #actions="{ row }">
      <TableAction
        :actions="[
          {
            label: '删除',
            type: 'link',
            danger: true,
            popConfirm: {
              title: '确认删除该工人记工吗？',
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
            label: '添加工人',
            type: 'default',
            onClick: handleAdd,
          },
        ]"
      />
    </template>
  </Grid>
</template>
