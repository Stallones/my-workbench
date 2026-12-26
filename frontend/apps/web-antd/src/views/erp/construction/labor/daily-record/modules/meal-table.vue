<script lang="ts" setup>
import type { TableColumnsType, TableProps } from 'ant-design-vue';

import type { MealRosterRow } from '../types';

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
import { calculateMealRowAmount, MEAL_DINING_OPTIONS } from '../utils';

const props = defineProps<{
  compact?: boolean;
  editable: boolean;
  keyword: string;
  loading: boolean;
  rows: MealRosterRow[];
  selectedRowKeys: number[];
  unitPrice: number;
}>();

const emit = defineEmits<{
  'batch-dined': [dined: boolean];
  'dined-change': [payload: { dined: boolean; row: MealRosterRow }];
  'keyword-change': [value: string];
  'portions-change': [
    payload: { row: MealRosterRow; value: null | number | string | undefined },
  ];
  'remark-change': [payload: { row: MealRosterRow; value: string }];
  'selection-change': [keys: number[]];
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

const checkedInUndinedRows = computed(() =>
  props.rows.filter((row) => row.checkedInToday && !row.dined),
);

const fullColumns: TableColumnsType<MealRosterRow> = [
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
  { title: '当日签到', key: 'checkedInToday', width: 96, align: 'center' },
  { title: '就餐状态', key: 'dined', width: 130 },
  { title: '份数', key: 'mealPortions', width: 106, align: 'right' },
  { title: '小计（元）', key: 'amount', width: 118, align: 'right' },
  { title: '备注', key: 'remark', width: 180 },
];

const compactColumns: TableColumnsType<MealRosterRow> = [
  {
    title: '工人',
    key: 'worker',
    width: 164,
    fixed: 'left',
    ellipsis: true,
  },
  { title: '当日签到', key: 'checkedInToday', width: 72, align: 'center' },
  { title: '就餐状态', key: 'dined', width: 100 },
  { title: '份数', key: 'mealPortions', width: 80, align: 'right' },
  { title: '小计(元)', key: 'amount', width: 90, align: 'right' },
  { title: '备注', key: 'remark', width: 80 },
];

const columns = computed<TableColumnsType<MealRosterRow>>(() =>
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
  NonNullable<TableProps<MealRosterRow>['rowSelection']>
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

function handleKeywordChange(value: string) {
  emit('keyword-change', value);
}

function handleDiningChange(record: Record<string, any>, value: unknown) {
  emit('dined-change', {
    row: record as MealRosterRow,
    dined: value === 'DINED',
  });
}

function handlePortionsChange(
  record: Record<string, any>,
  value: null | number | string | undefined,
) {
  emit('portions-change', { row: record as MealRosterRow, value });
}

function handleRemarkChange(record: Record<string, any>, value: string) {
  emit('remark-change', { row: record as MealRosterRow, value });
}

function getRowAmount(record: Record<string, any>) {
  return calculateMealRowAmount(record as MealRosterRow, props.unitPrice);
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

function selectCheckedInUndined() {
  if (!props.editable) {
    return;
  }
  emit(
    'selection-change',
    checkedInUndinedRows.value.map((row) => row.workerId),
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
          :disabled="!editable || checkedInUndinedRows.length === 0"
          @click="selectCheckedInUndined"
        >
          勾选已签到（{{ checkedInUndinedRows.length }}）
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
          size="small"
          :disabled="!editable || selectedRowKeys.length === 0"
          @click="emit('batch-dined', true)"
        >
          已就餐
        </Button>
        <Button
          size="small"
          :disabled="!editable || selectedRowKeys.length === 0"
          @click="emit('batch-dined', false)"
        >
          未就餐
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
                title="候选人接口未返回该工人，已按当日已有餐费记录保留"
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
                  title="候选人接口未返回该工人，已按当日已有餐费记录保留"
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
          <template v-else-if="column.key === 'checkedInToday'">
            <Tag v-if="record.checkedInToday === true" color="green">
              已签到
            </Tag>
            <span
              v-else-if="record.checkedInToday === false"
              class="text-xs text-muted-foreground"
            >
              未签到
            </span>
            <span v-else class="text-xs text-muted-foreground">—</span>
          </template>
          <template v-else-if="column.key === 'dined'">
            <Select
              :value="record.dined ? 'DINED' : 'NOT_DINED'"
              :options="MEAL_DINING_OPTIONS"
              :disabled="!editable"
              size="small"
              class="w-full"
              @change="handleDiningChange(record, $event)"
            />
          </template>
          <template v-else-if="column.key === 'mealPortions'">
            <InputNumber
              :value="record.mealPortions"
              :min="1"
              :precision="0"
              :step="1"
              :disabled="!editable || !record.dined"
              :controls="!compact"
              size="small"
              class="w-full"
              @update:value="handlePortionsChange(record, $event)"
            />
          </template>
          <template v-else-if="column.key === 'amount'">
            <span class="font-medium">
              {{ formatMoney(getRowAmount(record)) }}
            </span>
          </template>
          <template v-else-if="column.key === 'remark'">
            <Input
              :value="record.remark ?? ''"
              size="small"
              :disabled="!editable || !record.dined"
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
                : '当前日期暂无可登记工人（无项目候选人，且当日无已有餐费记录）'
            }}
          </div>
        </template>
      </Table>
    </div>
  </div>
</template>
