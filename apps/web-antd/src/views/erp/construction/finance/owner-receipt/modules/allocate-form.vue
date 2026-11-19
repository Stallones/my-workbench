<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { computed, nextTick, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import {
  Button,
  Descriptions,
  Input,
  InputNumber,
  message,
  Select,
} from 'ant-design-vue';

import { TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  allocateOwnerReceipt,
  getOwnerReceipt,
  getReceivableListUnreceived,
} from '#/api/erp/construction/owner-finance';

import {
  formatMoney,
  RECEIPT_ALLOCATION_STATUS,
  toDateString,
} from '../../owner-constants';

interface AllocationRow {
  _rowKey: number;
  receivableId: number;
  receivableNo?: string;
  dueDate?: string;
  unreceivedAmount: number;
  amount: number;
  remark?: string;
}

const emit = defineEmits(['success']);
const receipt = ref<ErpConstructionOwnerFinanceApi.OwnerReceipt>();
const receivables = ref<ErpConstructionOwnerFinanceApi.ReceivableUnreceived[]>(
  [],
);
const rows = ref<AllocationRow[]>([]);
const receivableToAdd = ref<number>();
let rowKeySeed = 0;

const allocatedIds = computed(
  () =>
    new Set(
      (receipt.value?.allocations ?? [])
        .filter(
          (allocation) =>
            allocation.status !== RECEIPT_ALLOCATION_STATUS.VOIDED,
        )
        .map((allocation) => allocation.receivableId),
    ),
);

const receivableOptions = computed(() => {
  const usedIds = new Set([
    ...allocatedIds.value,
    ...rows.value.map((row) => row.receivableId),
  ]);
  return receivables.value
    .filter((item) => !usedIds.has(item.id as number))
    .map((item) => ({
      label: `${item.no ?? ''}（到期 ${toDateString(item.dueDate) ?? '-'}，未收 ${formatMoney(item.unreceivedAmount)}）`,
      value: item.id as number,
    }));
});

const remainingUnallocated = computed(() => {
  const base = Number(receipt.value?.unallocatedAmount ?? 0);
  return base - allocatedTotal.value;
});

const allocatedTotal = computed(() =>
  rows.value.reduce((total, row) => total + Number(row.amount ?? 0), 0),
);

const columns = (): VxeTableGridOptions<AllocationRow>['columns'] => [
  { type: 'seq', title: '序号', width: 60 },
  { field: 'receivableNo', title: '应收号', minWidth: 170 },
  {
    field: 'dueDate',
    title: '到期日',
    minWidth: 110,
    formatter: ({ cellValue }) => toDateString(cellValue) ?? '',
  },
  {
    field: 'unreceivedAmount',
    title: '应收未收',
    minWidth: 120,
    align: 'right',
    formatter: ({ cellValue }) => formatMoney(cellValue),
  },
  {
    field: 'amount',
    title: '追加核销',
    minWidth: 160,
    slots: { default: 'amount' },
  },
  {
    field: 'remark',
    title: '备注',
    minWidth: 160,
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
    columns: columns(),
    data: [],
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
  } as VxeTableGridOptions<AllocationRow>,
});

async function syncGrid() {
  await nextTick();
  if (gridApi.grid) {
    await gridApi.grid.reloadData(rows.value);
  }
}

function findReceivable(receivableId: number) {
  return receivables.value.find((item) => item.id === receivableId);
}

async function handleAddRow() {
  if (!receivableToAdd.value) {
    message.warning('请先选择未收应收');
    return;
  }
  const receivable = findReceivable(receivableToAdd.value);
  if (!receivable) {
    return;
  }
  const available = Math.max(
    Math.min(
      Number(receivable.unreceivedAmount ?? 0),
      Number(remainingUnallocated.value ?? 0),
    ),
    0,
  );
  if (available <= 0) {
    message.warning('该收款已无可分配余额');
    return;
  }
  rows.value.push({
    _rowKey: ++rowKeySeed,
    receivableId: receivable.id as number,
    receivableNo: receivable.no,
    dueDate: toDateString(receivable.dueDate),
    unreceivedAmount: Number(receivable.unreceivedAmount ?? 0),
    amount: Number(available.toFixed(2)),
    remark: undefined,
  });
  receivableToAdd.value = undefined;
  await syncGrid();
}

async function handleDeleteRow(row: AllocationRow) {
  const index = rows.value.findIndex((item) => item._rowKey === row._rowKey);
  if (index !== -1) {
    rows.value.splice(index, 1);
  }
  await syncGrid();
}

function validateRows() {
  if (rows.value.length === 0) {
    throw new Error('请添加追加核销行');
  }
  let total = 0;
  rows.value.forEach((row, index) => {
    const prefix = `第 ${index + 1} 行：`;
    const rowAmount = Number(row.amount ?? 0);
    if (!Number.isFinite(rowAmount) || rowAmount <= 0) {
      throw new Error(`${prefix}核销金额必须大于 0`);
    }
    if (rowAmount > row.unreceivedAmount + 1e-6) {
      throw new Error(`${prefix}核销金额不能超过应收未收金额`);
    }
    total += rowAmount;
  });
  if (total > Number(receipt.value?.unallocatedAmount ?? 0) + 1e-6) {
    throw new Error('追加核销合计不能超过收款未分配金额');
  }
}

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    if (!receipt.value?.id) {
      return;
    }
    try {
      validateRows();
    } catch (error: any) {
      message.error(error.message || '核销明细校验失败');
      return;
    }
    modalApi.lock();
    try {
      await allocateOwnerReceipt({
        receiptId: receipt.value.id,
        items: rows.value.map((row) => ({
          receivableId: row.receivableId,
          amount: Number(row.amount ?? 0),
          remark: row.remark,
        })),
      });
      await modalApi.close();
      emit('success');
      message.success('追加核销成功');
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      receipt.value = undefined;
      receivables.value = [];
      rows.value = [];
      receivableToAdd.value = undefined;
      return;
    }
    const data =
      modalApi.getData() as ErpConstructionOwnerFinanceApi.OwnerReceipt;
    if (!data?.id) {
      return;
    }
    modalApi.lock();
    try {
      receipt.value = await getOwnerReceipt(data.id);
      receivables.value = await getReceivableListUnreceived({
        projectId: receipt.value.projectId,
        contractId: receipt.value.contractId,
      });
      rows.value = [];
      receivableToAdd.value = undefined;
      await syncGrid();
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal
    :title="receipt ? `收款核销 - ${receipt.no}` : '收款核销'"
    class="w-4/5"
  >
    <template v-if="receipt">
      <Descriptions :column="4" bordered size="small" class="mx-3 mb-3">
        <Descriptions.Item label="项目">
          {{ receipt.projectName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="合同">
          {{ receipt.contractName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="收款金额">
          {{ formatMoney(receipt.amount) }}
        </Descriptions.Item>
        <Descriptions.Item label="已分配/未分配">
          {{ formatMoney(receipt.allocatedAmount) }} /
          {{ formatMoney(receipt.unallocatedAmount) }}
        </Descriptions.Item>
      </Descriptions>
      <div class="mx-3">
        <div class="mb-3 flex items-center gap-2">
          <Select
            v-model:value="receivableToAdd"
            :options="receivableOptions"
            :disabled="!receivableOptions.length"
            show-search
            allow-clear
            class="w-[520px]"
            :placeholder="
              receivableOptions.length ? '请选择未收应收' : '暂无可用未收应收'
            "
          />
          <Button
            type="primary"
            :disabled="!receivableToAdd"
            @click="handleAddRow"
          >
            添加核销行
          </Button>
        </div>
        <Grid class="w-full">
          <template #amount="{ row }">
            <InputNumber
              v-model:value="row.amount"
              :min="0"
              :max="Number(row.unreceivedAmount ?? 0)"
              :precision="2"
              :step="0.01"
              class="w-full"
              placeholder="追加核销金额"
            />
          </template>
          <template #remark="{ row }">
            <Input
              v-model:value="row.remark"
              class="w-full"
              placeholder="备注"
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
                    title: '确认删除该核销行吗？',
                    confirm: handleDeleteRow.bind(null, row),
                  },
                },
              ]"
            />
          </template>
        </Grid>
        <Descriptions :column="2" bordered size="small" class="mt-3">
          <Descriptions.Item label="本次追加合计">
            {{ formatMoney(allocatedTotal) }}
          </Descriptions.Item>
          <Descriptions.Item label="追加后未分配">
            <span :class="remainingUnallocated < 0 ? 'text-red-500' : ''">
              {{ formatMoney(remainingUnallocated) }}
            </span>
          </Descriptions.Item>
        </Descriptions>
      </div>
    </template>
  </Modal>
</template>
