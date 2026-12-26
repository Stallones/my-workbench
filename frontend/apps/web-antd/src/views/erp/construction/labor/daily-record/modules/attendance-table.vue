<script lang="ts" setup>
import type { TableColumnsType, TableProps } from 'ant-design-vue';

import type { AttendanceRosterRow } from '../types';

import { computed } from 'vue';

import {
  Button,
  Input,
  InputNumber,
  Select,
  Table,
  Tag,
  Tooltip,
} from 'ant-design-vue';

import { formatMoney } from '../../constants';
import { useTableScrollY } from '../use-table-scroll-y';
import { ATTENDANCE_OPTIONS } from '../utils';

const props = defineProps<{
  compact?: boolean;
  editable: boolean;
  keyword: string;
  loading: boolean;
  rows: AttendanceRosterRow[];
  selectedRowKeys: number[];
}>();

const emit = defineEmits<{
  'batch-status': [status: string];
  'field-change': [
    payload: {
      field: 'dailyWage' | 'normalHours' | 'overtimeHours' | 'remark';
      row: AttendanceRosterRow;
      value: null | number | string | undefined;
    },
  ];
  'keyword-change': [value: string];
  'selection-change': [keys: number[]];
  'status-change': [
    payload: {
      row: AttendanceRosterRow;
      status: string;
    },
  ];
}>();

const { tableScrollY, setTableWrapRef } = useTableScrollY();

const filteredRows = computed(() => {
  const text = props.keyword.trim().toLowerCase();
  if (!text) {
    return props.rows;
  }
  return props.rows.filter(
    (row) =>
      row.workerName.toLowerCase().includes(text) ||
      (row.workerNo ?? '').toLowerCase().includes(text),
  );
});

const fullColumns: TableColumnsType<AttendanceRosterRow> = [
  { title: '序号', key: 'index', width: 58, align: 'center' },
  {
    title: '工号',
    dataIndex: 'workerNo',
    key: 'workerNo',
    width: 98,
    fixed: 'left',
    ellipsis: true,
  },
  {
    title: '工人',
    dataIndex: 'workerName',
    key: 'workerName',
    width: 160,
    fixed: 'left',
    ellipsis: true,
  },
  {
    title: '工种',
    dataIndex: 'workTypeName',
    key: 'workTypeName',
    width: 120,
    ellipsis: true,
  },
  { title: '考勤登记', key: 'attendanceType', width: 140 },
  {
    title: '日工价（元/天）',
    key: 'dailyWage',
    width: 130,
    align: 'right',
  },
  { title: '正常工时', key: 'normalHours', width: 105, align: 'right' },
  { title: '加班工时', key: 'overtimeHours', width: 105, align: 'right' },
  { title: '加班费', key: 'overtimePay', width: 105, align: 'right' },
  { title: '当日合计', key: 'amount', width: 115, align: 'right' },
  { title: '备注', key: 'remark', width: 170 },
];

const compactColumns: TableColumnsType<AttendanceRosterRow> = [
  {
    title: '工人',
    key: 'worker',
    width: 164,
    fixed: 'left',
    ellipsis: true,
  },
  { title: '考勤登记', key: 'attendanceType', width: 98 },
  {
    title: '日工价/天',
    key: 'dailyWage',
    width: 82,
    align: 'right',
  },
  { title: '正常工时', key: 'normalHours', width: 68, align: 'right' },
  { title: '加班工时', key: 'overtimeHours', width: 68, align: 'right' },
  { title: '合计(元)', key: 'amount', width: 96, align: 'right' },
  { title: '备注', key: 'remark', width: 80 },
];

const columns = computed<TableColumnsType<AttendanceRosterRow>>(() =>
  props.compact ? compactColumns : fullColumns,
);

const tableScrollX = computed(
  () =>
    columns.value.reduce(
      (sum, column) => sum + Number(column.width ?? 100),
      0,
    ) + (props.compact ? 40 : 44),
);

const rowSelection = computed<
  NonNullable<TableProps<AttendanceRosterRow>['rowSelection']>
>(() => ({
  columnWidth: props.compact ? 40 : 44,
  fixed: 'left',
  selectedRowKeys: props.selectedRowKeys,
  onChange: (keys) => {
    emit(
      'selection-change',
      keys.map(Number).filter((key) => Number.isFinite(key)),
    );
  },
  getCheckboxProps: () => ({ disabled: !props.editable }),
}));

function isFieldDisabled(row: Record<string, any>) {
  return (
    !props.editable || !row.attendanceType || row.attendanceType === 'LEAVE'
  );
}

function isRemarkDisabled(row: Record<string, any>) {
  return !props.editable || !row.attendanceType;
}

function handleKeywordChange(value: string) {
  emit('keyword-change', value);
}

function handleStatusChange(record: Record<string, any>, value: unknown) {
  emit('status-change', {
    row: record as AttendanceRosterRow,
    status: typeof value === 'string' ? value : '',
  });
}

function handleNumberChange(
  record: Record<string, any>,
  field: 'dailyWage' | 'normalHours' | 'overtimeHours',
  value: null | number | string | undefined,
) {
  emit('field-change', {
    field,
    row: record as AttendanceRosterRow,
    value,
  });
}

function handleRemarkChange(record: Record<string, any>, value: string) {
  emit('field-change', {
    field: 'remark',
    row: record as AttendanceRosterRow,
    value,
  });
}

function selectAllVisible() {
  if (!props.editable) {
    return;
  }
  emit(
    'selection-change',
    filteredRows.value.map((row) => row.workerId),
  );
}

function clearSelection() {
  emit('selection-change', []);
}
</script>

<template>
  <div class="flex h-full min-h-0 flex-col">
    <div
      class="flex shrink-0 flex-wrap items-center justify-between gap-2 border-b border-border/60 px-3 py-2"
    >
      <div class="flex flex-wrap items-center gap-2">
        <Input
          :value="keyword"
          size="small"
          class="!w-56"
          placeholder="按姓名或工号搜索"
          allow-clear
          @update:value="handleKeywordChange"
        />
        <span class="text-xs text-muted-foreground">
          已选 {{ selectedRowKeys.length }} 人
        </span>
        <Button
          size="small"
          :disabled="!editable || filteredRows.length === 0"
          @click="selectAllVisible"
        >
          全选当前
        </Button>
        <Button
          size="small"
          :disabled="selectedRowKeys.length === 0"
          @click="clearSelection"
        >
          清空选择
        </Button>
      </div>
      <div class="flex flex-wrap items-center gap-1.5">
        <span class="text-xs text-muted-foreground">批量设为</span>
        <Button
          v-for="option in ATTENDANCE_OPTIONS"
          :key="option.value || 'UNREGISTERED'"
          size="small"
          :disabled="!editable || selectedRowKeys.length === 0"
          @click="emit('batch-status', option.value)"
        >
          {{ option.label }}
        </Button>
      </div>
    </div>

    <div :ref="setTableWrapRef" class="min-h-0 flex-1 overflow-hidden p-2">
      <Table
        bordered
        size="small"
        row-key="workerId"
        :columns="columns"
        :data-source="filteredRows"
        :loading="loading"
        :pagination="false"
        :row-selection="rowSelection"
        :scroll="{ x: tableScrollX, y: tableScrollY }"
      >
        <template #bodyCell="{ column, index, record }">
          <template v-if="column.key === 'index'">
            <span class="text-xs text-muted-foreground">{{ index + 1 }}</span>
          </template>
          <template v-else-if="column.key === 'workerNo'">
            {{ record.workerNo || '—' }}
          </template>
          <template v-else-if="column.key === 'workerName'">
            <div class="flex min-w-0 items-center gap-1">
              <span class="truncate">{{ record.workerName }}</span>
              <Tooltip
                v-if="record.retainedFromRecord"
                title="候选人接口未返回该工人，已按当日已有考勤记录保留"
              >
                <Tag color="default" class="mr-0! px-1! text-[11px]!">
                  已有记录
                </Tag>
              </Tooltip>
            </div>
          </template>
          <template v-else-if="column.key === 'workTypeName'">
            {{ record.workTypeName || '—' }}
          </template>
          <template v-else-if="column.key === 'worker'">
            <div
              class="flex min-w-0 flex-col leading-tight"
              :title="`${record.workerName} ${record.workerNo || ''} ${record.workTypeName || ''}`"
            >
              <div class="flex min-w-0 items-center gap-1">
                <span class="truncate">{{ record.workerName }}</span>
                <Tooltip
                  v-if="record.retainedFromRecord"
                  title="候选人接口未返回该工人，已按当日已有考勤记录保留"
                >
                  <Tag color="default" class="mr-0! px-1! text-[10px]!">
                    已有
                  </Tag>
                </Tooltip>
              </div>
              <span class="truncate text-[10px] text-muted-foreground">
                {{ record.workerNo || '—' }} · {{ record.workTypeName || '—' }}
              </span>
            </div>
          </template>
          <template v-else-if="column.key === 'attendanceType'">
            <Select
              :value="record.attendanceType || ''"
              :options="ATTENDANCE_OPTIONS"
              :disabled="!editable"
              size="small"
              class="w-full"
              @change="handleStatusChange(record, $event)"
            />
          </template>
          <template v-else-if="column.key === 'dailyWage'">
            <InputNumber
              :value="record.dailyWage"
              :min="0"
              :precision="2"
              :step="10"
              :disabled="isFieldDisabled(record)"
              :controls="!compact"
              size="small"
              class="w-full"
              placeholder="元/天"
              @update:value="handleNumberChange(record, 'dailyWage', $event)"
            />
          </template>
          <template v-else-if="column.key === 'normalHours'">
            <InputNumber
              :value="record.normalHours"
              :min="0"
              :precision="2"
              :step="0.5"
              :disabled="isFieldDisabled(record)"
              :controls="!compact"
              size="small"
              class="w-full"
              @update:value="handleNumberChange(record, 'normalHours', $event)"
            />
          </template>
          <template v-else-if="column.key === 'overtimeHours'">
            <InputNumber
              :value="record.overtimeHours"
              :min="0"
              :precision="2"
              :step="0.5"
              :disabled="isFieldDisabled(record)"
              :controls="!compact"
              size="small"
              class="w-full"
              @update:value="
                handleNumberChange(record, 'overtimeHours', $event)
              "
            />
          </template>
          <template v-else-if="column.key === 'overtimePay'">
            <span>{{ formatMoney(record.overtimePay) }}</span>
          </template>
          <template v-else-if="column.key === 'amount'">
            <div
              v-if="compact"
              class="flex flex-col items-end leading-tight"
            >
              <span class="font-medium">{{ formatMoney(record.amount) }}</span>
              <span class="text-[10px] text-muted-foreground">
                加班费 {{ formatMoney(record.overtimePay) }}
              </span>
            </div>
            <span v-else class="font-medium">
              {{ formatMoney(record.amount) }}
            </span>
          </template>
          <template v-else-if="column.key === 'remark'">
            <Input
              :value="record.remark ?? ''"
              size="small"
              :disabled="isRemarkDisabled(record)"
              placeholder="备注"
              @update:value="handleRemarkChange(record, $event)"
            />
          </template>
        </template>

        <template #emptyText>
          <div class="py-8 text-sm text-muted-foreground">
            {{
              keyword
                ? '没有匹配的工人'
                : '当前日期暂无可登记工人（无项目候选人，且当日无已有考勤记录）'
            }}
          </div>
        </template>
      </Table>
    </div>
  </div>
</template>
