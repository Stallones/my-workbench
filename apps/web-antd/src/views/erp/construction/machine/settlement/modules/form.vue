<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionMachineApi } from '#/api/erp/construction/machine';

import { computed, nextTick, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import {
  Button,
  Checkbox,
  Descriptions,
  Input,
  InputNumber,
  message,
  Select,
  Tag,
} from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenForm } from '#/adapter/form';
import { TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  createMachineSettlement,
  getMachineSettlement,
  getMachineShiftUnsettleList,
  updateMachineSettlement,
} from '#/api/erp/construction/machine';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { $t } from '#/locales';
import { formatMoney } from '#/views/erp/construction/finance/constants';
import { toDateString } from '#/views/erp/construction/finance/owner-constants';

import { formatDays, getErrorMessage, useFormSchema } from '../data';

interface ShiftSelectRow {
  id: number;
  no?: string;
  projectId?: number;
  projectName?: string;
  machineId?: number;
  machineNo?: string;
  machineName?: string;
  workDate?: number[] | string;
  shiftDays?: number;
  dailyRate?: number;
  amount?: number;
}

interface AdjustRow {
  _rowKey: number;
  projectId?: number;
  amount: number;
  description: string;
  remark?: string;
}

const emit = defineEmits(['success']);
const settlement = ref<ErpConstructionMachineApi.MachineSettlement>();
const selectedShifts = ref<ShiftSelectRow[]>([]);
const poolShifts = ref<ErpConstructionMachineApi.MachineShift[]>([]);
const adjustRows = ref<AdjustRow[]>([]);
const projectOptions = ref<Array<{ label: string; value: number }>>([]);
const poolProjectId = ref<number>();
const headerSupplierId = ref<number>();
const headerPeriodYm = ref<string>();
const initializing = ref(false);
let poolRequestSeq = 0;
let adjustRowKeySeed = 0;

const getTitle = computed(() =>
  settlement.value?.id
    ? $t('ui.actionTitle.edit', ['机械月结'])
    : $t('ui.actionTitle.create', ['机械月结']),
);

const includeCrossPeriod = ref(false); // 勾选后不再按账期过滤，可并入跨月未结台班
const poolReady = computed(
  () =>
    Boolean(headerSupplierId.value) &&
    (Boolean(headerPeriodYm.value) || includeCrossPeriod.value),
);

const selectedIds = computed(
  () => new Set(selectedShifts.value.map((row) => row.id)),
);

const poolShiftIds = computed(
  () =>
    new Set(
      poolShifts.value
        .map((row) => row.id)
        .filter((id): id is number => id !== undefined),
    ),
);

const shiftTotal = computed(() =>
  selectedShifts.value.reduce((sum, row) => sum + getShiftRowAmount(row), 0),
);

const adjustTotal = computed(() =>
  adjustRows.value.reduce((sum, row) => sum + Number(row.amount ?? 0), 0),
);

const payableAmount = computed(() => shiftTotal.value + adjustTotal.value);

const projectTotals = computed(() => {
  const totals = new Map<
    number,
    { amount: number; projectId: number; projectName: string }
  >();
  const addAmount = (projectId?: number, projectName?: string, amount = 0) => {
    if (!projectId) {
      return;
    }
    const existing = totals.get(projectId) ?? {
      projectId,
      projectName:
        projectName ||
        projectOptions.value.find((option) => option.value === projectId)
          ?.label ||
        `项目 #${projectId}`,
      amount: 0,
    };
    existing.amount += amount;
    totals.set(projectId, existing);
  };
  for (const row of selectedShifts.value) {
    addAmount(row.projectId, row.projectName, getShiftRowAmount(row));
  }
  for (const row of adjustRows.value) {
    addAmount(row.projectId, undefined, Number(row.amount ?? 0));
  }
  return [...totals.values()];
});

function getShiftRowAmount(row: ShiftSelectRow) {
  const amount = Number(row.amount);
  if (Number.isFinite(amount)) {
    return amount;
  }
  return Number(row.shiftDays ?? 0) * Number(row.dailyRate ?? 0);
}

function asPositiveNumber(value: unknown) {
  const result = Number(value);
  return Number.isFinite(result) && result > 0 ? result : undefined;
}

function toShiftSelectRow(
  shift: ErpConstructionMachineApi.MachineShift,
): ShiftSelectRow | undefined {
  if (!shift.id) {
    return undefined;
  }
  return {
    id: shift.id,
    no: shift.no,
    projectId: shift.projectId,
    projectName: shift.projectName,
    machineId: shift.machineId,
    machineNo: shift.machineNo,
    machineName: shift.machineName,
    workDate: shift.workDate,
    shiftDays: shift.shiftDays,
    dailyRate: shift.dailyRate,
    amount: shift.amount,
  };
}

function itemToShiftSelectRow(
  item: ErpConstructionMachineApi.MachineSettlementItem,
): ShiftSelectRow | undefined {
  if (item.itemType !== 'SHIFT' || !item.shiftId) {
    return undefined;
  }
  return {
    id: item.shiftId,
    no: item.shiftNo,
    projectId: item.projectId,
    projectName: item.projectName,
    machineId: item.machineId,
    machineNo: item.machineNo,
    machineName: item.machineName,
    workDate: item.workDate,
    shiftDays: item.shiftDays,
    dailyRate: item.dailyRate,
    amount: item.amount,
  };
}

// ==================== 待结算台班池 ====================

const poolColumns =
  (): VxeTableGridOptions<ErpConstructionMachineApi.MachineShift>['columns'] => [
    { type: 'checkbox', width: 44 },
    { field: 'no', title: '台班单号', minWidth: 150 },
    { field: 'projectName', title: '项目', minWidth: 150 },
    {
      field: 'machineName',
      title: '机械',
      minWidth: 150,
      formatter: ({ row }) =>
        `${row.machineNo ?? ''} ${row.machineName ?? ''}`.trim() || '-',
    },
    {
      field: 'workDate',
      title: '日期',
      minWidth: 105,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
    },
    {
      field: 'shiftDays',
      title: '天数',
      minWidth: 80,
      align: 'right',
      formatter: ({ cellValue }) => formatDays(cellValue),
    },
    {
      field: 'dailyRate',
      title: '日租',
      minWidth: 100,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'amount',
      title: '金额',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
  ];

const [PoolGrid, poolGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: poolColumns(),
    data: [],
    minHeight: 180,
    maxHeight: 260,
    border: true,
    rowConfig: {
      keyField: 'id',
      isHover: true,
    },
    checkboxConfig: {
      highlight: true,
      range: true,
    },
    pagerConfig: {
      enabled: false,
    },
    toolbarConfig: {
      enabled: false,
    },
  } as VxeTableGridOptions<ErpConstructionMachineApi.MachineShift>,
  gridEvents: {
    checkboxAll: ({
      records,
    }: {
      records: ErpConstructionMachineApi.MachineShift[];
    }) => {
      handlePoolSelectionChange(records);
    },
    checkboxChange: ({
      records,
    }: {
      records: ErpConstructionMachineApi.MachineShift[];
    }) => {
      handlePoolSelectionChange(records);
    },
  },
});

function handlePoolSelectionChange(
  records: ErpConstructionMachineApi.MachineShift[],
) {
  // 当前池未展示的历史已选行（如编辑时该台班已不在未结池）必须保留
  const hiddenSelected = selectedShifts.value.filter(
    (row) => !poolShiftIds.value.has(row.id),
  );
  const merged = new Map<number, ShiftSelectRow>();
  hiddenSelected.forEach((row) => merged.set(row.id, row));
  records.forEach((record) => {
    const row = toShiftSelectRow(record);
    if (row) {
      merged.set(row.id, row);
    }
  });
  selectedShifts.value = [...merged.values()];
  void syncSelectedGrid();
}

async function syncPoolGrid() {
  await nextTick();
  await poolGridApi.grid?.reloadData(poolShifts.value);
  await nextTick();
  const checkedRows = poolShifts.value.filter(
    (row) => row.id !== undefined && selectedIds.value.has(row.id),
  );
  if (checkedRows.length > 0) {
    await poolGridApi.grid?.setCheckboxRow(checkedRows, true);
  }
}

async function loadPool() {
  const supplierId = headerSupplierId.value;
  const periodYm = headerPeriodYm.value;
  if (!supplierId || (!periodYm && !includeCrossPeriod.value)) {
    poolShifts.value = [];
    await syncPoolGrid();
    return;
  }
  const requestSeq = ++poolRequestSeq;
  poolGridApi.setLoading(true);
  try {
    const rows = await getMachineShiftUnsettleList({
      supplierId,
      projectId: poolProjectId.value,
      // 勾选合并跨期时传空账期，后端按供应商/项目返回全部未结台班
      periodYm: includeCrossPeriod.value ? undefined : periodYm,
    });
    if (requestSeq !== poolRequestSeq) {
      return;
    }
    poolShifts.value = rows;
    await syncPoolGrid();
  } catch (error: unknown) {
    if (requestSeq === poolRequestSeq) {
      poolShifts.value = [];
      await syncPoolGrid();
      message.error(getErrorMessage(error, '加载待结算台班失败'));
    }
  } finally {
    if (requestSeq === poolRequestSeq) {
      poolGridApi.setLoading(false);
    }
  }
}

// ==================== 已选台班 ====================

const selectedColumns = (): VxeTableGridOptions<ShiftSelectRow>['columns'] => [
  { field: 'no', title: '台班单号', minWidth: 150 },
  { field: 'projectName', title: '项目', minWidth: 150 },
  {
    field: 'machineName',
    title: '机械',
    minWidth: 150,
    formatter: ({ row }) =>
      `${row.machineNo ?? ''} ${row.machineName ?? ''}`.trim() || '-',
  },
  {
    field: 'workDate',
    title: '日期',
    minWidth: 105,
    formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
  },
  {
    field: 'shiftDays',
    title: '天数',
    minWidth: 80,
    align: 'right',
    formatter: ({ cellValue }) => formatDays(cellValue),
  },
  {
    field: 'dailyRate',
    title: '日租',
    minWidth: 100,
    align: 'right',
    formatter: ({ cellValue }) => formatMoney(cellValue),
  },
  {
    field: 'amount',
    title: '金额',
    minWidth: 110,
    align: 'right',
    formatter: ({ row }) => formatMoney(getShiftRowAmount(row)),
  },
  {
    field: 'poolState',
    title: '来源',
    minWidth: 100,
    slots: { default: 'poolState' },
  },
  {
    title: '操作',
    width: 70,
    fixed: 'right',
    slots: { default: 'actions' },
  },
];

const [SelectedGrid, selectedGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: selectedColumns(),
    data: [],
    minHeight: 140,
    maxHeight: 240,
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
  } as VxeTableGridOptions<ShiftSelectRow>,
});

async function syncSelectedGrid() {
  await nextTick();
  await selectedGridApi.grid?.reloadData(selectedShifts.value);
}

async function handleRemoveSelected(row: ShiftSelectRow) {
  selectedShifts.value = selectedShifts.value.filter(
    (item) => item.id !== row.id,
  );
  const poolRow = poolShifts.value.find((item) => item.id === row.id);
  if (poolRow) {
    await poolGridApi.grid?.setCheckboxRow(poolRow, false);
  }
  await syncSelectedGrid();
}

// ==================== 调整行 ====================

const adjustColumns = (): VxeTableGridOptions<AdjustRow>['columns'] => [
  { type: 'seq', title: '#', width: 50 },
  {
    field: 'projectId',
    title: '项目',
    minWidth: 210,
    slots: { default: 'project' },
  },
  {
    field: 'amount',
    title: '金额（正加负扣）',
    minWidth: 160,
    slots: { default: 'amount' },
  },
  {
    field: 'description',
    title: '说明',
    minWidth: 220,
    slots: { default: 'description' },
  },
  {
    field: 'remark',
    title: '备注',
    minWidth: 180,
    slots: { default: 'remark' },
  },
  {
    title: '操作',
    width: 70,
    fixed: 'right',
    slots: { default: 'actions' },
  },
];

const [AdjustGrid, adjustGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: adjustColumns(),
    data: [],
    minHeight: 120,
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
  } as VxeTableGridOptions<AdjustRow>,
});

async function syncAdjustGrid() {
  await nextTick();
  await adjustGridApi.grid?.reloadData(adjustRows.value);
}

async function handleAddAdjustRow() {
  adjustRows.value.push({
    _rowKey: ++adjustRowKeySeed,
    projectId: undefined,
    amount: 0,
    description: '',
    remark: undefined,
  });
  await syncAdjustGrid();
}

async function handleRemoveAdjustRow(row: AdjustRow) {
  adjustRows.value = adjustRows.value.filter(
    (item) => item._rowKey !== row._rowKey,
  );
  await syncAdjustGrid();
}

// ==================== 表单 ====================

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 100,
  },
  wrapperClass: 'grid-cols-3',
  layout: 'horizontal',
  schema: useFormSchema(),
  showDefaultActions: false,
  handleValuesChange: (values, changedFields) => {
    headerSupplierId.value = asPositiveNumber(values.supplierId);
    headerPeriodYm.value =
      typeof values.periodYm === 'string' ? values.periodYm : undefined;
    if (initializing.value) {
      return;
    }
    if (changedFields.includes('supplierId')) {
      void formApi.setValues({ contractId: undefined });
    }
    if (
      changedFields.includes('supplierId') ||
      changedFields.includes('periodYm')
    ) {
      selectedShifts.value = [];
      poolShifts.value = [];
      void syncSelectedGrid();
      void loadPool();
    }
  },
});

async function loadProjectOptions() {
  const projects = await getProjectSimpleList();
  projectOptions.value = projects
    .filter(
      (project): project is typeof project & { id: number } =>
        project.id !== undefined,
    )
    .map((project) => ({ label: project.name, value: project.id }));
}

/** 构建提交明细（SHIFT + ADJUST） */
function buildItems(): ErpConstructionMachineApi.MachineSettlementItemSaveReq[] {
  const items: ErpConstructionMachineApi.MachineSettlementItemSaveReq[] = [];
  for (const row of selectedShifts.value) {
    if (!row.projectId) {
      throw new Error(`台班 ${row.no ?? row.id} 缺少项目归属`);
    }
    items.push({
      itemType: 'SHIFT',
      projectId: row.projectId,
      shiftId: row.id,
    });
  }
  adjustRows.value.forEach((row, index) => {
    const prefix = `调整行 ${index + 1}：`;
    if (!row.projectId) {
      throw new Error(`${prefix}请选择项目`);
    }
    const amount = Number(row.amount ?? 0);
    if (!Number.isFinite(amount) || amount === 0) {
      throw new Error(`${prefix}金额不能为 0`);
    }
    if (!row.description.trim()) {
      throw new Error(`${prefix}说明不能为空`);
    }
    items.push({
      itemType: 'ADJUST',
      projectId: row.projectId,
      amount,
      description: row.description.trim(),
      remark: row.remark || undefined,
    });
  });
  if (items.length === 0) {
    throw new Error('请至少勾选一条台班或添加一条调整行');
  }
  return items;
}

const [Modal, modalApi] = useVbenModal({
  class: 'w-[1250px]',
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    let items: ErpConstructionMachineApi.MachineSettlementItemSaveReq[];
    try {
      items = buildItems();
    } catch (error: unknown) {
      message.warning(getErrorMessage(error, '月结明细校验失败'));
      return;
    }
    const values = (await formApi.getValues()) as Record<string, unknown>;
    const supplierId = asPositiveNumber(values.supplierId);
    if (!supplierId) {
      message.warning('请选择供应商');
      return;
    }
    const data: ErpConstructionMachineApi.MachineSettlementSaveReq = {
      supplierId,
      contractId: values.contractId ? Number(values.contractId) : undefined,
      periodYm: String(values.periodYm ?? ''),
      settleDate: String(values.settleDate ?? ''),
      remark: (values.remark as string | undefined) || undefined,
      items,
    };
    if (settlement.value?.id) {
      data.id = settlement.value.id;
    }
    const isEdit = Boolean(settlement.value?.id);
    modalApi.lock();
    try {
      await (isEdit
        ? updateMachineSettlement(data)
        : createMachineSettlement(data));
      await modalApi.close();
      emit('success');
      message.success(
        isEdit
          ? $t('ui.actionMessage.operationSuccess')
          : '月结草稿已创建，确认过账后才会写入项目成本',
      );
    } catch (error: unknown) {
      message.error(getErrorMessage(error, '保存机械月结失败'));
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      settlement.value = undefined;
      selectedShifts.value = [];
      poolShifts.value = [];
      adjustRows.value = [];
      poolProjectId.value = undefined;
      headerSupplierId.value = undefined;
      headerPeriodYm.value = undefined;
      includeCrossPeriod.value = false;
      return;
    }
    const data =
      (modalApi.getData() as undefined | { id?: number }) ?? undefined;
    initializing.value = true;
    modalApi.lock();
    try {
      settlement.value = undefined;
      selectedShifts.value = [];
      poolShifts.value = [];
      adjustRows.value = [];
      poolProjectId.value = undefined;
      headerSupplierId.value = undefined;
      headerPeriodYm.value = undefined;
      includeCrossPeriod.value = false;
      await formApi.reset();
      await loadProjectOptions();
      if (data?.id) {
        settlement.value = await getMachineSettlement(data.id);
        await formApi.setValues({
          id: settlement.value.id,
          supplierId: settlement.value.supplierId,
          periodYm: settlement.value.periodYm,
          settleDate: toDateString(settlement.value.settleDate),
          contractId: settlement.value.contractId,
          remark: settlement.value.remark,
        });
        headerSupplierId.value = settlement.value.supplierId;
        headerPeriodYm.value = settlement.value.periodYm;
        selectedShifts.value = (settlement.value.items ?? [])
          .filter((item) => item.itemType === 'SHIFT' && item.isActive !== 0)
          .map((item) => itemToShiftSelectRow(item))
          .filter((row): row is ShiftSelectRow => row !== undefined);
        adjustRows.value = (settlement.value.items ?? [])
          .filter((item) => item.itemType === 'ADJUST' && item.isActive !== 0)
          .map((item) => ({
            _rowKey: ++adjustRowKeySeed,
            projectId: item.projectId,
            amount: Number(item.amount ?? 0),
            description: item.description ?? '',
            remark: item.remark,
          }));
        await loadPool();
      } else {
        await formApi.setValues({
          periodYm: dayjs().format('YYYY-MM'),
          settleDate: dayjs().format('YYYY-MM-DD'),
        });
      }
      await syncSelectedGrid();
      await syncAdjustGrid();
      await syncPoolGrid();
    } catch (error: unknown) {
      message.error(getErrorMessage(error, '加载机械月结失败'));
      await modalApi.close();
    } finally {
      initializing.value = false;
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal :title="getTitle" class="w-[1250px]">
    <Form class="mx-3" />
    <div class="mx-3 mt-3 flex flex-col gap-3">
      <div class="rounded-md border border-gray-200 p-3">
        <div class="mb-2 flex flex-wrap items-center justify-between gap-2">
          <div class="font-semibold">
            待结算台班池
            <span class="ml-2 text-xs font-normal text-gray-500">
              仅展示已确认且未被其他月结占用的台班
            </span>
          </div>
          <div class="flex items-center gap-2">
            <Select
              v-model:value="poolProjectId"
              :options="projectOptions"
              allow-clear
              show-search
              option-filter-prop="label"
              class="w-56"
              placeholder="按项目筛选"
              @change="loadPool"
            />
            <Checkbox v-model:checked="includeCrossPeriod" @change="loadPool">
              含跨期未结
            </Checkbox>
            <Button :disabled="!poolReady" @click="loadPool">刷新</Button>
          </div>
        </div>
        <PoolGrid v-if="poolReady" />
        <div v-else class="rounded bg-gray-50 p-4 text-center text-gray-500">
          请先选择供应商与账期，再勾选待结算台班
        </div>
      </div>

      <div class="rounded-md border border-gray-200 p-3">
        <div class="mb-2 flex flex-wrap items-center justify-between gap-2">
          <div class="font-semibold">
            已选台班（{{ selectedShifts.length }} 条）
          </div>
          <div class="text-sm">
            台班合计：<span class="font-semibold">{{
              formatMoney(shiftTotal)
            }}</span>
          </div>
        </div>
        <SelectedGrid>
          <template #poolState="{ row }">
            <Tag :color="poolShiftIds.has(row.id) ? 'blue' : 'orange'">
              {{ poolShiftIds.has(row.id) ? '待结算池' : '已占用' }}
            </Tag>
          </template>
          <template #actions="{ row }">
            <TableAction
              :actions="[
                {
                  label: '移除',
                  type: 'link',
                  danger: true,
                  popConfirm: {
                    title: `确认从本单移除台班 ${row.no ?? row.id} 吗？`,
                    confirm: handleRemoveSelected.bind(null, row),
                  },
                },
              ]"
            />
          </template>
        </SelectedGrid>
      </div>

      <div class="rounded-md border border-gray-200 p-3">
        <div class="mb-2 flex flex-wrap items-center justify-between gap-2">
          <div class="font-semibold">调整行（正数加项、负数扣款）</div>
          <Button @click="handleAddAdjustRow">新增调整行</Button>
        </div>
        <AdjustGrid>
          <template #project="{ row }">
            <Select
              v-model:value="row.projectId"
              :options="projectOptions"
              allow-clear
              show-search
              option-filter-prop="label"
              class="w-full"
              placeholder="选择成本归属项目"
            />
          </template>
          <template #amount="{ row }">
            <InputNumber
              v-model:value="row.amount"
              :precision="2"
              :step="0.01"
              class="w-full"
              placeholder="正数加项 / 负数扣款"
            />
          </template>
          <template #description="{ row }">
            <Input
              v-model:value="row.description"
              placeholder="如：进出场费 / 停机扣款（必填）"
            />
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
                    title: '确认删除该调整行吗？',
                    confirm: handleRemoveAdjustRow.bind(null, row),
                  },
                },
              ]"
            />
          </template>
        </AdjustGrid>
      </div>

      <div class="rounded-md border border-gray-200 p-3">
        <div class="mb-2 font-semibold">按项目分组合计</div>
        <div
          v-for="item in projectTotals"
          :key="item.projectId"
          class="flex items-center justify-between border-b border-dashed border-gray-100 py-1 text-sm last:border-0"
        >
          <span>{{ item.projectName }}</span>
          <span :class="item.amount < 0 ? 'text-red-500' : ''">
            {{ formatMoney(item.amount) }}
          </span>
        </div>
        <div
          v-if="projectTotals.length === 0"
          class="py-2 text-sm text-gray-500"
        >
          暂无明细
        </div>
        <Descriptions :column="3" bordered size="small" class="mt-2">
          <Descriptions.Item label="台班合计">
            {{ formatMoney(shiftTotal) }}
          </Descriptions.Item>
          <Descriptions.Item label="调整合计">
            {{ formatMoney(adjustTotal) }}
          </Descriptions.Item>
          <Descriptions.Item label="应付金额">
            <span
              :class="payableAmount <= 0 ? 'text-red-500' : 'font-semibold'"
            >
              {{ formatMoney(payableAmount) }}
            </span>
          </Descriptions.Item>
        </Descriptions>
        <div class="mt-2 text-xs text-gray-500">
          净额必须 &gt; 0 才能确认过账；若为纯扣款，请顺延下月或走其他收入退赔。
        </div>
      </div>
    </div>
  </Modal>
</template>
