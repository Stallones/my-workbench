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
import dayjs from 'dayjs';

import { useVbenForm } from '#/adapter/form';
import { TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  createAndPostOwnerReceipt,
  getOwnerReceipt,
  getReceivableListUnreceived,
  updateOwnerReceipt,
} from '#/api/erp/construction/owner-finance';
import { $t } from '#/locales';

import {
  formatMoney,
  RECEIPT_ALLOCATION_STATUS,
  SETTLEMENT_TYPE_CASH,
  toDateString,
} from '../../owner-constants';
import { useReceiptFormSchema } from '../data';

interface ReceiptFormData {
  id?: number;
}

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
const netCashAmount = ref(0);
const qualTaxDeductAmount = ref(0);
const qualMgmtFeeAmount = ref(0);
// 收款毛额 = 净现金到账 + 资质扣税 + 资质管理费（冲抵应收）
const receiptAmount = computed(
  () =>
    Number(netCashAmount.value ?? 0) +
    Number(qualTaxDeductAmount.value ?? 0) +
    Number(qualMgmtFeeAmount.value ?? 0),
);
const initializing = ref(false);
const rows = ref<AllocationRow[]>([]);
const receivables = ref<ErpConstructionOwnerFinanceApi.ReceivableUnreceived[]>(
  [],
);
const receivableToAdd = ref<number>();
let rowKeySeed = 0;

const receivableOptions = computed(() => {
  const usedIds = new Set(rows.value.map((row) => row.receivableId));
  return receivables.value
    .filter((item) => !usedIds.has(item.id as number))
    .map((item) => ({
      label: `${item.no ?? ''}（到期 ${toDateString(item.dueDate) ?? '-'}，未收 ${formatMoney(item.unreceivedAmount)}）`,
      value: item.id as number,
    }));
});

const allocatedTotal = computed(() =>
  rows.value.reduce((total, row) => total + Number(row.amount ?? 0), 0),
);

const unallocatedAmount = computed(
  () => Number(receiptAmount.value ?? 0) - allocatedTotal.value,
);

const getTitle = computed(() => {
  return receipt.value?.id
    ? $t('ui.actionTitle.edit', ['甲方收款'])
    : $t('ui.actionTitle.create', ['甲方收款']);
});

const itemColumns = (): VxeTableGridOptions<AllocationRow>['columns'] => [
  { type: 'seq', title: '序号', width: 60 },
  { field: 'receivableNo', title: '应收号', minWidth: 160 },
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
    title: '本次核销',
    minWidth: 150,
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

const [ItemGrid, itemGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: itemColumns(),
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
  if (itemGridApi.grid) {
    await itemGridApi.grid.reloadData(rows.value);
  }
}

async function loadReceivables(projectId?: number, contractId?: number) {
  if (!projectId) {
    receivables.value = [];
    return;
  }
  receivables.value = await getReceivableListUnreceived({
    projectId,
    contractId,
  });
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
      Number(unallocatedAmount.value ?? 0),
    ),
    0,
  );
  if (available <= 0) {
    message.warning('收款未分配金额不足，请先调整收款金额或其他核销行');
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

function validateAllocations() {
  const amount = Number(receiptAmount.value ?? 0);
  if (!(amount > 0)) {
    throw new Error('收款金额必须大于 0');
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
  if (total > amount + 1e-6) {
    throw new Error('核销合计不能超过收款金额');
  }
}

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 100,
  },
  wrapperClass: 'grid-cols-2',
  layout: 'horizontal',
  schema: useReceiptFormSchema(),
  showDefaultActions: false,
  handleValuesChange: (values, changedFields) => {
    if (changedFields.includes('netCashAmount')) {
      netCashAmount.value = Number(values.netCashAmount ?? 0);
    }
    if (changedFields.includes('qualTaxDeductAmount')) {
      qualTaxDeductAmount.value = Number(values.qualTaxDeductAmount ?? 0);
    }
    if (changedFields.includes('qualMgmtFeeAmount')) {
      qualMgmtFeeAmount.value = Number(values.qualMgmtFeeAmount ?? 0);
    }
    if (initializing.value) {
      return;
    }
    if (changedFields.includes('projectId')) {
      formApi.setValues({ contractId: undefined });
      rows.value = [];
      receivableToAdd.value = undefined;
      receivables.value = [];
      void loadReceivables(values.projectId, undefined).then(syncGrid);
      return;
    }
    if (changedFields.includes('contractId')) {
      rows.value = [];
      receivableToAdd.value = undefined;
      void loadReceivables(values.projectId, values.contractId).then(syncGrid);
      return;
    }
    if (
      changedFields.includes('settlementType') &&
      values.settlementType !== SETTLEMENT_TYPE_CASH
    ) {
      formApi.setValues({ accountId: undefined });
    }
  },
});

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    try {
      validateAllocations();
    } catch (error: any) {
      message.error(error.message || '核销明细校验失败');
      return;
    }
    modalApi.lock();
    try {
      const values = await formApi.getValues();
      const data: ErpConstructionOwnerFinanceApi.OwnerReceiptSaveReq = {
        projectId: values.projectId,
        contractId: values.contractId || undefined,
        customerId: values.customerId,
        receiptType: values.receiptType,
        settlementType: values.settlementType,
        accountId:
          values.settlementType === SETTLEMENT_TYPE_CASH
            ? values.accountId
            : undefined,
        receiptDate: values.receiptDate,
        // 毛额由后端按净额 + 资质扣税 + 管理费强校验并推导
        netCashAmount: Number(values.netCashAmount ?? 0),
        qualTaxDeductAmount: Number(values.qualTaxDeductAmount ?? 0),
        qualMgmtFeeAmount: Number(values.qualMgmtFeeAmount ?? 0),
        bankTxnNo: values.bankTxnNo,
        remark: values.remark,
        allocations: rows.value.map((row) => ({
          receivableId: row.receivableId,
          amount: Number(row.amount ?? 0),
          remark: row.remark,
        })),
      };
      const isEdit = !!receipt.value?.id;
      if (isEdit) {
        data.id = receipt.value?.id;
        await updateOwnerReceipt(data);
      } else {
        // 新增收款保存即过账入账；历史草稿仍走页面上的「过账」入口
        await createAndPostOwnerReceipt(data);
      }
      await modalApi.close();
      emit('success');
      message.success(
        isEdit ? $t('ui.actionMessage.operationSuccess') : '收款成功，已入账',
      );
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      receipt.value = undefined;
      netCashAmount.value = 0;
      qualTaxDeductAmount.value = 0;
      qualMgmtFeeAmount.value = 0;
      rows.value = [];
      receivables.value = [];
      receivableToAdd.value = undefined;
      return;
    }
    const data = (modalApi.getData() as ReceiptFormData) ?? {};
    if (!data.id) {
      receipt.value = undefined;
      netCashAmount.value = 0;
      qualTaxDeductAmount.value = 0;
      qualMgmtFeeAmount.value = 0;
      initializing.value = true;
      try {
        await formApi.reset();
        await formApi.setValues({
          receiptType: 'PROGRESS',
          settlementType: SETTLEMENT_TYPE_CASH,
          receiptDate: dayjs().format('YYYY-MM-DD'),
          netCashAmount: 0,
          qualTaxDeductAmount: 0,
          qualMgmtFeeAmount: 0,
        });
      } finally {
        initializing.value = false;
      }
      rows.value = [];
      receivables.value = [];
      receivableToAdd.value = undefined;
      await syncGrid();
      return;
    }
    modalApi.lock();
    try {
      receipt.value = await getOwnerReceipt(data.id);
      // 历史收款单未拆分净额/扣费时，净额回退为毛额
      netCashAmount.value = Number(
        receipt.value.netCashAmount ?? receipt.value.amount ?? 0,
      );
      qualTaxDeductAmount.value = Number(
        receipt.value.qualTaxDeductAmount ?? 0,
      );
      qualMgmtFeeAmount.value = Number(receipt.value.qualMgmtFeeAmount ?? 0);
      initializing.value = true;
      await formApi.reset();
      await formApi.setValues({
        id: receipt.value.id,
        projectId: receipt.value.projectId,
        contractId: receipt.value.contractId,
        customerId: receipt.value.customerId,
        receiptType: receipt.value.receiptType,
        settlementType: receipt.value.settlementType,
        accountId: receipt.value.accountId,
        receiptDate: toDateString(receipt.value.receiptDate),
        netCashAmount: netCashAmount.value,
        qualTaxDeductAmount: qualTaxDeductAmount.value,
        qualMgmtFeeAmount: qualMgmtFeeAmount.value,
        bankTxnNo: receipt.value.bankTxnNo,
        remark: receipt.value.remark,
      });
      initializing.value = false;
      await loadReceivables(receipt.value.projectId, receipt.value.contractId);
      rows.value = (receipt.value.allocations ?? [])
        .filter(
          (allocation) =>
            allocation.status !== RECEIPT_ALLOCATION_STATUS.VOIDED,
        )
        .map((allocation) => {
          const receivable = findReceivable(allocation.receivableId);
          return {
            _rowKey: ++rowKeySeed,
            receivableId: allocation.receivableId,
            receivableNo: allocation.receivableNo ?? receivable?.no,
            dueDate: toDateString(allocation.dueDate ?? receivable?.dueDate),
            unreceivedAmount: Number(
              receivable?.unreceivedAmount ?? allocation.amount ?? 0,
            ),
            amount: Number(allocation.amount ?? 0),
            remark: allocation.remark,
          };
        });
      receivableToAdd.value = undefined;
      await syncGrid();
    } finally {
      initializing.value = false;
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal :title="getTitle" class="w-4/5">
    <Form class="mx-3">
      <template #allocations>
        <div class="mb-3 flex items-center gap-2">
          <Select
            v-model:value="receivableToAdd"
            :options="receivableOptions"
            :disabled="!receivables.length"
            show-search
            allow-clear
            class="w-[520px]"
            :placeholder="
              receivables.length
                ? '请选择未收应收'
                : '请先选择项目（合同可选）后加载未收应收'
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
        <ItemGrid class="w-full">
          <template #amount="{ row }">
            <InputNumber
              v-model:value="row.amount"
              :min="0"
              :max="Number(row.unreceivedAmount ?? 0)"
              :precision="2"
              :step="0.01"
              class="w-full"
              placeholder="本次核销金额"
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
        </ItemGrid>
        <Descriptions :column="3" bordered size="small" class="mt-3">
          <Descriptions.Item label="收款毛额（净额+扣税+管理费）">
            {{ formatMoney(receiptAmount) }}
          </Descriptions.Item>
          <Descriptions.Item label="已分配">
            {{ formatMoney(allocatedTotal) }}
          </Descriptions.Item>
          <Descriptions.Item label="未分配">
            <span :class="unallocatedAmount < 0 ? 'text-red-500' : ''">
              {{ formatMoney(unallocatedAmount) }}
            </span>
          </Descriptions.Item>
        </Descriptions>
      </template>
    </Form>
  </Modal>
</template>
