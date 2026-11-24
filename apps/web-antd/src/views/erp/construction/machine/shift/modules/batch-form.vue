<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionMachineApi } from '#/api/erp/construction/machine';

import { computed, nextTick, ref } from 'vue';

import { useVbenDrawer } from '@vben/common-ui';

import {
  Alert,
  Button,
  Checkbox,
  DatePicker,
  Input,
  InputNumber,
  message,
  Select,
} from 'ant-design-vue';
import dayjs from 'dayjs';

import { TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import { batchCreateMachineShifts } from '#/api/erp/construction/machine';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { resolveDefaultProjectId } from '#/views/erp/construction/shared/use-default-project';

import {
  getErrorMessage,
  getLeaseContractsByProjectId,
  getLeasedMachineOptions,
} from '../data';

interface BatchShiftRow {
  _rowKey: number;
  projectId?: number;
  machineId?: number;
  contractId?: number;
  workDate?: string;
  shiftDays: number;
  dailyRate: number;
  operatorName?: string;
  workContent?: string;
  remark?: string;
}

const emit = defineEmits(['success']);
const rows = ref<BatchShiftRow[]>([]);
const defaultProjectId = ref<number>();
const projectOptions = ref<Array<{ label: string; value: number }>>([]);
const machineOptions = ref<
  Array<{ defaultDailyRate: number; label: string; value: number }>
>([]);
const contractOptionsMap = ref<
  Record<number, Array<{ label: string; value: number }>>
>({});
const overtimeConfirmed = ref(false);
const overtimeReason = ref('');
let rowKeySeed = 0;

/** 同机同日累计超过 1 天的分组键 */
const overtimeKeys = computed(() => {
  const totals = new Map<string, number>();
  for (const row of rows.value) {
    if (!row.machineId || !row.workDate) {
      continue;
    }
    const days = Number(row.shiftDays ?? 0);
    if (!(days > 0)) {
      continue;
    }
    const key = `${row.machineId}|${row.workDate}`;
    totals.set(key, (totals.get(key) ?? 0) + days);
  }
  const keys = new Set<string>();
  totals.forEach((total, key) => {
    if (total > 1 + 1e-6) {
      keys.add(key);
    }
  });
  return keys;
});

const hasOvertime = computed(() => overtimeKeys.value.size > 0);

/** 加载项目与外租机械下拉 */
async function loadOptions() {
  const [projects, machines] = await Promise.all([
    getProjectSimpleList(),
    getLeasedMachineOptions(),
  ]);
  defaultProjectId.value = resolveDefaultProjectId(projects);
  projectOptions.value = projects
    .filter(
      (project): project is typeof project & { id: number } =>
        project.id !== undefined,
    )
    .map((project) => ({ label: project.name, value: project.id }));
  if (defaultProjectId.value) {
    void ensureContractOptions(defaultProjectId.value);
  }
  machineOptions.value = machines.map((machine) => ({
    label: `${machine.no ?? ''} ${machine.name}`.trim(),
    value: machine.id,
    defaultDailyRate: Number(machine.defaultDailyRate ?? 0),
  }));
}

/** 按项目懒加载租赁合同下拉 */
async function ensureContractOptions(projectId?: number) {
  if (!projectId || contractOptionsMap.value[projectId]) {
    return;
  }
  try {
    const contracts = await getLeaseContractsByProjectId(projectId);
    contractOptionsMap.value = {
      ...contractOptionsMap.value,
      [projectId]: contracts
        .filter(
          (contract): contract is typeof contract & { id: number } =>
            contract.id !== undefined,
        )
        .map((contract) => ({
          label: `${contract.no} ${contract.name}`,
          value: contract.id,
        })),
    };
  } catch {
    // 合同下拉加载失败不阻断台班录入（合同为可选项）
  }
}

function getContractOptions(projectId?: number) {
  return projectId ? (contractOptionsMap.value[projectId] ?? []) : [];
}

function createRow(): BatchShiftRow {
  return {
    _rowKey: ++rowKeySeed,
    projectId: defaultProjectId.value,
    workDate: dayjs().format('YYYY-MM-DD'),
    shiftDays: 1,
    dailyRate: 0,
  };
}

async function syncGrid() {
  await nextTick();
  await gridApi.grid?.reloadData(rows.value);
}

async function handleAddRow() {
  rows.value.push(createRow());
  await syncGrid();
}

async function handleDeleteRow(row: BatchShiftRow) {
  const index = rows.value.findIndex((item) => item._rowKey === row._rowKey);
  if (index !== -1) {
    rows.value.splice(index, 1);
  }
  await syncGrid();
}

function handleProjectChange(row: BatchShiftRow, value: unknown) {
  row.projectId = typeof value === 'number' ? value : undefined;
  row.contractId = undefined;
  void ensureContractOptions(row.projectId);
}

function handleMachineChange(row: BatchShiftRow, value: unknown) {
  row.machineId = typeof value === 'number' ? value : undefined;
  const machine = machineOptions.value.find(
    (item) => item.value === row.machineId,
  );
  row.dailyRate = machine?.defaultDailyRate ?? 0;
}

const columns: VxeTableGridOptions<BatchShiftRow>['columns'] = [
  { type: 'seq', title: '#', width: 50 },
  {
    field: 'projectId',
    title: '项目',
    minWidth: 220,
    slots: { default: 'project' },
  },
  {
    field: 'machineId',
    title: '机械',
    minWidth: 210,
    slots: { default: 'machine' },
  },
  {
    field: 'contractId',
    title: '租赁合同',
    minWidth: 200,
    slots: { default: 'contract' },
  },
  {
    field: 'workDate',
    title: '作业日期',
    minWidth: 145,
    slots: { default: 'workDate' },
  },
  {
    field: 'shiftDays',
    title: '天数',
    minWidth: 120,
    slots: { default: 'shiftDays' },
  },
  {
    field: 'dailyRate',
    title: '日租',
    minWidth: 135,
    slots: { default: 'dailyRate' },
  },
  {
    field: 'operatorName',
    title: '机手',
    minWidth: 130,
    slots: { default: 'operatorName' },
  },
  {
    field: 'workContent',
    title: '作业内容',
    minWidth: 170,
    slots: { default: 'workContent' },
  },
  {
    field: 'remark',
    title: '备注',
    minWidth: 150,
    slots: { default: 'remark' },
  },
  {
    title: '操作',
    width: 70,
    fixed: 'right',
    slots: { default: 'actions' },
  },
];

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns,
    data: [],
    minHeight: 280,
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
  } as VxeTableGridOptions<BatchShiftRow>,
});

/** 构建批量提交明细并做前端校验 */
function buildItems(): ErpConstructionMachineApi.MachineShiftSaveReq[] {
  if (rows.value.length === 0) {
    throw new Error('请至少录入一行台班');
  }
  if (hasOvertime.value && !overtimeConfirmed.value) {
    throw new Error('同机同日累计超过 1 天，请勾选加班确认并填写原因');
  }
  if (overtimeConfirmed.value && !overtimeReason.value.trim()) {
    throw new Error('已勾选加班/换班确认，请填写原因');
  }
  // 库中已有当日台班也可能导致超标，前端无法预知；一旦用户勾选确认，整批行均留痕
  const confirmedOvertime =
    overtimeConfirmed.value && !!overtimeReason.value.trim();
  return rows.value.map((row, index) => {
    const prefix = `第 ${index + 1} 行：`;
    if (!row.projectId) {
      throw new Error(`${prefix}请选择项目`);
    }
    if (!row.machineId) {
      throw new Error(`${prefix}请选择机械`);
    }
    if (!row.workDate) {
      throw new Error(`${prefix}请选择作业日期`);
    }
    const shiftDays = Number(row.shiftDays ?? 0);
    if (!Number.isFinite(shiftDays) || shiftDays <= 0) {
      throw new Error(`${prefix}台班天数必须大于 0`);
    }
    const dailyRate = Number(row.dailyRate ?? 0);
    if (!Number.isFinite(dailyRate) || dailyRate <= 0) {
      throw new Error(`${prefix}日租单价必须大于 0`);
    }
    return {
      projectId: row.projectId,
      machineId: row.machineId,
      contractId: row.contractId,
      workDate: row.workDate,
      shiftDays,
      dailyRate,
      overtimeConfirmed: confirmedOvertime,
      overtimeReason: confirmedOvertime
        ? overtimeReason.value.trim()
        : undefined,
      operatorName: row.operatorName || undefined,
      workContent: row.workContent || undefined,
      remark: row.remark || undefined,
    };
  });
}

const [Drawer, drawerApi] = useVbenDrawer({
  class: 'w-[1300px]',
  async onConfirm() {
    let items: ErpConstructionMachineApi.MachineShiftSaveReq[];
    try {
      items = buildItems();
    } catch (error: unknown) {
      message.warning(getErrorMessage(error, '台班明细校验失败'));
      return;
    }
    drawerApi.lock();
    try {
      await batchCreateMachineShifts({ items });
      await drawerApi.close();
      emit('success');
      message.success(`批量录入成功，共 ${items.length} 条台班`);
    } catch (error: unknown) {
      // 后端会对同机同日累计、合同归属等做硬校验，直接展示业务提示
      message.error(getErrorMessage(error, '批量录入台班失败'));
    } finally {
      drawerApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      rows.value = [];
      overtimeConfirmed.value = false;
      overtimeReason.value = '';
      return;
    }
    drawerApi.lock();
    try {
      rows.value = [];
      overtimeConfirmed.value = false;
      overtimeReason.value = '';
      await loadOptions();
      rows.value.push(createRow());
      await syncGrid();
    } catch (error: unknown) {
      message.error(getErrorMessage(error, '加载项目/机械失败'));
    } finally {
      drawerApi.unlock();
    }
  },
});
</script>

<template>
  <Drawer title="批量录入台班">
    <div class="flex h-full min-h-0 flex-col gap-3 px-3">
      <Alert
        v-if="hasOvertime"
        type="warning"
        show-icon
        message="检测到同机同日累计超过 1 天"
        description="请勾选加班确认并填写原因，否则后端会以 MACHINE_SHIFT_DAILY_EXCEED_ONE_DAY 拒绝提交。确认后将对该机该日的全部行留痕。"
      />
      <Alert
        type="info"
        show-icon
        message="台班确认后直接计入项目成本并进入应付台账（无需月结）"
      />
      <div class="flex flex-wrap items-center gap-3 rounded-md bg-muted/40 p-3">
        <Checkbox v-model:checked="overtimeConfirmed"> 加班/换班确认 </Checkbox>
        <Input
          v-model:value="overtimeReason"
          :disabled="!overtimeConfirmed"
          class="w-96"
          placeholder="请输入夜间加班/换班等原因（勾选后必填）"
        />
        <span class="text-xs text-muted-foreground">
          库中已有同机同日台班也可能累计超标，届时需勾选此项并填写原因
        </span>
      </div>
      <div class="flex items-center justify-between">
        <div class="text-xs text-muted-foreground">
          日租默认带出机械档案单价，可手改且不回写档案；合同为可选项。
        </div>
        <Button type="primary" @click="handleAddRow">新增一行</Button>
      </div>
      <div class="min-h-0 flex-1">
        <Grid>
          <template #project="{ row }">
            <Select
              v-model:value="row.projectId"
              :options="projectOptions"
              allow-clear
              show-search
              option-filter-prop="label"
              class="w-full"
              placeholder="选择项目"
              @change="handleProjectChange(row, $event)"
            />
          </template>
          <template #machine="{ row }">
            <Select
              v-model:value="row.machineId"
              :options="machineOptions"
              allow-clear
              show-search
              option-filter-prop="label"
              class="w-full"
              placeholder="选择外租机械"
              @change="handleMachineChange(row, $event)"
            />
          </template>
          <template #contract="{ row }">
            <Select
              v-model:value="row.contractId"
              :options="getContractOptions(row.projectId)"
              :disabled="!row.projectId"
              allow-clear
              show-search
              option-filter-prop="label"
              class="w-full"
              :placeholder="row.projectId ? '合同（可选）' : '请先选项目'"
            />
          </template>
          <template #workDate="{ row }">
            <DatePicker
              v-model:value="row.workDate"
              value-format="YYYY-MM-DD"
              format="YYYY-MM-DD"
              class="w-full"
            />
          </template>
          <template #shiftDays="{ row }">
            <InputNumber
              v-model:value="row.shiftDays"
              :min="0.5"
              :precision="2"
              :step="0.5"
              class="w-full"
            />
          </template>
          <template #dailyRate="{ row }">
            <InputNumber
              v-model:value="row.dailyRate"
              :min="0.01"
              :precision="2"
              :step="10"
              class="w-full"
            />
          </template>
          <template #operatorName="{ row }">
            <Input v-model:value="row.operatorName" placeholder="机手" />
          </template>
          <template #workContent="{ row }">
            <Input v-model:value="row.workContent" placeholder="作业内容" />
          </template>
          <template #remark="{ row }">
            <Input v-model:value="row.remark" placeholder="备注" />
          </template>
          <template #actions="{ row }">
            <TableAction
              :actions="[
                {
                  label: '删除',
                  type: 'link',
                  danger: true,
                  popConfirm: {
                    title: '确认删除该行台班吗？',
                    confirm: handleDeleteRow.bind(null, row),
                  },
                },
              ]"
            />
          </template>
        </Grid>
      </div>
    </div>
  </Drawer>
</template>
