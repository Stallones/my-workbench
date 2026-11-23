<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { computed, nextTick, ref, watch } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Input, InputNumber, message, Select } from 'ant-design-vue';

import { TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';

import { formatMoney } from '../../constants';
import { getPaymentItemBizTypeOptions, usePaymentItemColumns } from '../data';
import PayablePicker from './payable-picker.vue';

interface EditablePaymentItem extends ErpConstructionFinanceApi.PaymentItem {
  _rowKey: number;
}

const props = withDefaults(
  defineProps<{
    items?: ErpConstructionFinanceApi.PaymentItem[];
    payeeId?: number;
    payeeType?: string;
    paymentType?: string;
    projectId?: number;
  }>(),
  {
    items: () => [],
    payeeId: undefined,
    payeeType: undefined,
    paymentType: undefined,
    projectId: undefined,
  },
);
const emit = defineEmits(['update:items']);

const rows = ref<EditablePaymentItem[]>([]);
let rowKeySeed = 0;

const isPurchase = computed(() => props.paymentType === 'PURCHASE');

/** 必须绑定源单编号的业务类型；其余手工类型 bizId 允许为空 */
const SOURCE_BOUND_BIZ_TYPES = new Set([
  'MACHINE_SHIFT',
  'MACHINE_SETTLEMENT',
  'PAYROLL',
  'PURCHASE_IN',
  'PURCHASE_RETURN',
  'REIMBURSE',
]);

function requiresBizId(row: { bizType?: string }) {
  return SOURCE_BOUND_BIZ_TYPES.has(row.bizType ?? '');
}

/** 空占位行：未绑定源单且金额为 0 */
function isEmptyPlaceholder(row: EditablePaymentItem) {
  return !row.bizId && !Number(row.amount ?? 0);
}

/** 可从应付台账选源单的付款类型 */
const canPickPayable = computed(() =>
  ['MACHINE', 'PURCHASE', 'REIMBURSE', 'SALARY'].includes(
    props.paymentType ?? '',
  ),
);

/** 当前付款类型可选的付款明细业务类型 */
const bizTypeOptions = computed(() =>
  getPaymentItemBizTypeOptions(props.paymentType),
);

/** 单头净实付 */
const netAmount = computed(() =>
  rows.value.reduce((sum, row) => sum + Number(row.amount ?? 0), 0),
);

const [PayablePickerModal, payablePickerApi] = useVbenModal({
  connectedComponent: PayablePicker,
  destroyOnClose: true,
});

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: usePaymentItemColumns(),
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
  } as VxeTableGridOptions<EditablePaymentItem>,
});

/** 转换成后端保存格式 */
function toPayload(
  row: EditablePaymentItem,
): ErpConstructionFinanceApi.PaymentItem {
  return {
    bizType: row.bizType,
    bizId: row.bizId,
    bizNo: row.bizNo,
    projectId: row.projectId,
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

/** 打开应付台账选源单 */
function handlePickPayable() {
  if (!canPickPayable.value) {
    return;
  }
  if (isPurchase.value && (props.payeeType !== 'SUPPLIER' || !props.payeeId)) {
    message.warning('采购付款请先在单头选择供应商');
    return;
  }
  payablePickerApi
    .setData({
      payeeId: props.payeeId,
      payeeType: props.payeeType,
      paymentType: props.paymentType,
    })
    .open();
}

/** 应付台账选源单回调 */
async function handlePicked(payables: ErpConstructionFinanceApi.Payable[]) {
  // 导入前先清掉空占位行，避免“0 元占位行 + 待付行”同时提交被后端拒绝
  rows.value = rows.value.filter((row) => !isEmptyPlaceholder(row));
  const exists = new Set(
    rows.value.map((row) => `${row.bizType}:${row.bizId}`),
  );
  const additions: EditablePaymentItem[] = [];
  for (const payable of payables) {
    const key = `${payable.sourceType}:${payable.sourceId}`;
    const amount = Number(payable.unpaidAmount ?? 0);
    if (exists.has(key) || !Number.isFinite(amount) || amount === 0) {
      continue;
    }
    exists.add(key);
    additions.push({
      _rowKey: ++rowKeySeed,
      amount,
      bizId: payable.sourceId,
      bizNo: payable.sourceNo,
      bizType: payable.sourceType,
      projectId: payable.projectId,
      projectName: payable.projectName,
    });
  }
  if (additions.length === 0) {
    message.info('所选单据已在明细中或无待付金额');
    return;
  }
  rows.value.push(...additions);
  await syncGrid();
  emitItems();
  message.success(`已添加 ${additions.length} 条待付单据`);
}

/** 新增明细行 */
async function handleAdd() {
  rows.value.push({
    _rowKey: ++rowKeySeed,
    bizType: bizTypeOptions.value[0]?.value ?? 'OTHER',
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

/** 行金额下限：仅采购退货允许负数 */
function getAmountMin(row: EditablePaymentItem) {
  return row.bizType === 'PURCHASE_RETURN' ? undefined : 0;
}

/** 校验明细 */
function validate() {
  if (rows.value.length === 0) {
    throw new Error('请添加付款明细');
  }
  const keys = new Set<string>();
  let net = 0;
  rows.value.forEach((row, index) => {
    const prefix = `第 ${index + 1} 行：`;
    if (!row.bizType) {
      throw new Error(`${prefix}请选择业务类型`);
    }
    if (requiresBizId(row) && (!row.bizId || row.bizId <= 0)) {
      throw new Error(`${prefix}该业务类型必须填写源单编号`);
    }
    const amount = Number(row.amount ?? 0);
    if (!Number.isFinite(amount) || amount === 0) {
      throw new Error(`${prefix}付款金额不能为 0`);
    }
    if (isPurchase.value) {
      if (!['PURCHASE_IN', 'PURCHASE_RETURN'].includes(row.bizType)) {
        throw new Error(`${prefix}采购付款明细只能是采购入库或采购退货`);
      }
      if (row.bizType === 'PURCHASE_RETURN' && amount >= 0) {
        throw new Error(`${prefix}采购退货金额必须为负数`);
      }
      if (row.bizType === 'PURCHASE_IN' && amount <= 0) {
        throw new Error(`${prefix}采购入库付款金额必须大于 0`);
      }
    } else {
      if (row.bizType === 'PURCHASE_RETURN') {
        throw new Error(`${prefix}采购退货只能归属采购付款单`);
      }
      if (amount <= 0) {
        throw new Error(`${prefix}付款金额必须大于 0`);
      }
    }
    net += amount;
    // 仅源单绑定类型要求同一单据不重复；手工明细（税金/其他等）可多行并存
    if (requiresBizId(row)) {
      const key = `${row.bizType}:${row.bizId}`;
      if (keys.has(key)) {
        throw new Error(`${prefix}同一业务单据不能重复付款`);
      }
      keys.add(key);
    }
  });
  if (isPurchase.value && net <= 0) {
    throw new Error(
      '单头净实付必须大于 0；采购退货应与采购入库正数同单轧差，纯退货现金退款请走「其他收入 → 采购退货退款」',
    );
  }
}

/** 获取明细 */
function getItems() {
  return rows.value.map((row) => toPayload(row));
}

/** 清除空占位行（切换付款类型时调用，保留已录入的有效明细） */
async function clearEmptyRows() {
  const before = rows.value.length;
  rows.value = rows.value.filter((row) => !isEmptyPlaceholder(row));
  if (rows.value.length !== before) {
    await syncGrid();
    emitItems();
  }
}

defineExpose({ clearEmptyRows, getItems, validate });
</script>

<template>
  <PayablePickerModal @success="handlePicked" />
  <div class="mb-2 flex items-center justify-between">
    <TableAction
      :actions="[
        {
          label: '从应付台账选择',
          type: 'primary',
          ifShow: canPickPayable,
          onClick: handlePickPayable,
        },
      ]"
    />
    <div class="text-sm">
      净实付：
      <span
        class="font-semibold"
        :class="netAmount <= 0 ? 'text-red-500' : 'text-green-600'"
      >
        {{ formatMoney(netAmount) }}
      </span>
      <span v-if="isPurchase" class="ml-2 text-gray-400">
        （采购退货填负数，与入库正数轧差）
      </span>
    </div>
  </div>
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
    <template #bizNo="{ row }">
      {{ row.bizNo || '-' }}
    </template>
    <template #bizId="{ row }">
      <InputNumber
        v-model:value="row.bizId"
        :min="requiresBizId(row) ? 1 : 0"
        :precision="0"
        class="w-full"
        :placeholder="requiresBizId(row) ? '业务单据编号' : '手工明细可不填'"
        @change="handleRowChange"
      />
    </template>
    <template #projectName="{ row }">
      {{ row.projectName || (row.projectId ? `项目 ${row.projectId}` : '-') }}
    </template>
    <template #amount="{ row }">
      <InputNumber
        v-model:value="row.amount"
        :min="getAmountMin(row)"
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
