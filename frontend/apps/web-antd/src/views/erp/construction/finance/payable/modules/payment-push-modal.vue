<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { computed, nextTick, ref } from 'vue';
import { useRouter } from 'vue-router';

import { useVbenModal } from '@vben/common-ui';

import { Alert, Modal as AntModal, InputNumber, message } from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { createPayment } from '#/api/erp/construction/finance';

import { formatMoney } from '../../constants';
import { toDateString } from '../../owner-constants';
import {
  formatMoneyOrDash,
  getPayableSourceTypeLabel,
  getPaymentTypeLabel,
  PAYABLE_SOURCE_TO_PAYMENT_TYPE,
} from '../../payment-helpers';

interface PayableRow extends ErpConstructionFinanceApi.Payable {
  _rowKey?: string;
}

interface PaymentPushData {
  rows?: PayableRow[];
}

interface PushRow extends PayableRow {
  _pushKey: string;
  amount: number;
}

const emit = defineEmits<{
  success: [];
}>();

const router = useRouter();
const sourceRows = ref<PayableRow[]>([]);
const pushRows = ref<PushRow[]>([]);
let rowKeySeed = 0;

const paymentType = computed(() => {
  if (sourceRows.value.length === 0) {
    return 'OTHER';
  }
  return (
    PAYABLE_SOURCE_TO_PAYMENT_TYPE[sourceRows.value[0]?.sourceType ?? ''] ??
    'OTHER'
  );
});

const payee = computed(() => {
  const first = sourceRows.value[0];
  const payeeType =
    paymentType.value === 'PURCHASE' || paymentType.value === 'MACHINE'
      ? 'SUPPLIER'
      : (first?.payeeType ?? 'OTHER');
  return {
    payeeId: first?.payeeId,
    payeeName: first?.payeeName,
    payeeType,
  };
});

const netAmount = computed(() =>
  pushRows.value.reduce((sum, row) => sum + Number(row.amount ?? 0), 0),
);

const validationMessage = computed(() => {
  if (sourceRows.value.length === 0) {
    return '请选择要发起付款的应付单据';
  }
  const paymentTypes = new Set(
    sourceRows.value.map(
      (row) => PAYABLE_SOURCE_TO_PAYMENT_TYPE[row.sourceType] ?? 'OTHER',
    ),
  );
  if (paymentTypes.size > 1) {
    return '只能同时推送同一付款类型的应付单据';
  }
  const payees = new Set(
    sourceRows.value.map((row) =>
      row.payeeType === 'OTHER'
        ? `OTHER:${(row.payeeName ?? '').trim()}`
        : `${row.payeeType ?? ''}:${row.payeeId ?? row.payeeName ?? ''}`,
    ),
  );
  if (payees.size > 1) {
    return '只能同时推送同一收款方的应付单据';
  }
  return '';
});

const columns: VxeTableGridOptions<PushRow>['columns'] = [
  {
    field: 'sourceType',
    title: '来源类型',
    minWidth: 120,
    formatter: ({ cellValue }) => getPayableSourceTypeLabel(cellValue),
  },
  { field: 'sourceNo', title: '来源单号', minWidth: 170 },
  {
    field: 'sourceDate',
    title: '应付日期',
    minWidth: 110,
    formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
  },
  { field: 'projectName', title: '项目', minWidth: 150 },
  {
    field: 'unpaidAmount',
    title: '未付金额',
    minWidth: 110,
    align: 'right',
    formatter: ({ cellValue }) => formatMoneyOrDash(cellValue),
  },
  {
    field: 'pendingPaymentAmount',
    title: '待出纳确认',
    minWidth: 110,
    align: 'right',
    formatter: ({ cellValue }) =>
      Number(cellValue ?? 0) === 0 ? '-' : formatMoneyOrDash(cellValue),
  },
  {
    field: 'availableAmount',
    title: '可发起金额',
    minWidth: 110,
    align: 'right',
    formatter: ({ row }) =>
      formatMoneyOrDash(row.availableAmount ?? row.unpaidAmount),
  },
  {
    field: 'amount',
    title: '本次推送金额',
    minWidth: 160,
    align: 'right',
    slots: { default: 'amount' },
  },
  { field: 'remark', title: '备注', minWidth: 140 },
];

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    if (validationMessage.value) {
      message.warning(validationMessage.value);
      return;
    }
    const invalid = pushRows.value.find((row) => {
      const amount = Number(row.amount ?? 0);
      const available = getRowAvailableAmount(row);
      if (!Number.isFinite(amount) || amount === 0) {
        return true;
      }
      if (available >= 0) {
        return amount < 0 || amount > available;
      }
      return amount > 0 || amount < available;
    });
    if (invalid) {
      message.warning(
        `报销/应付单 ${invalid.sourceNo} 的推送金额无效或超过当前可发起金额`,
      );
      return;
    }
    if (paymentType.value === 'PURCHASE' && netAmount.value <= 0) {
      message.warning('采购付款净实付必须大于 0，请调整入库与退货金额');
      return;
    }
    modalApi.lock();
    try {
      const projectIds = new Set(
        sourceRows.value
          .map((row) => row.projectId)
          .filter((projectId): projectId is number => !!projectId),
      );
      await createPayment({
        paymentType: paymentType.value,
        payeeType: payee.value.payeeType,
        payeeId:
          payee.value.payeeType === 'OTHER' ? undefined : payee.value.payeeId,
        accountId: undefined,
        paymentMethod: 'BANK',
        paymentDate: dayjs().format('YYYY-MM-DD'),
        projectId: projectIds.size === 1 ? [...projectIds][0] : undefined,
        remark: `应付管理推送：${sourceRows.value
          .map((row) => row.sourceNo)
          .filter(Boolean)
          .join('、')}`,
        items: pushRows.value.map((row) => ({
          amount: Number(row.amount),
          bizId: row.sourceId,
          bizNo: row.sourceNo,
          bizType: row.sourceType,
          projectId: row.projectId,
        })),
      });
      await modalApi.close();
      emit('success');
      message.success('已推送至收付款管理，等待出纳确认');
      AntModal.success({
        title: '付款单已推送',
        content:
          '单据已进入收付款管理，等待出纳确认账户并过账。请勿重复发起同一应付单的付款。',
        okText: '前往收付款管理',
        cancelText: '留在应付管理',
        onOk: () => {
          router.push('/erp/finance/cash-settlement');
        },
      });
    } catch (error) {
      message.error(getBackendErrorMessage(error, '推送付款失败'));
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      sourceRows.value = [];
      pushRows.value = [];
      gridApi.setGridOptions({ data: [] });
      return;
    }
    const data = (modalApi.getData() as PaymentPushData | undefined) ?? {};
    sourceRows.value = data.rows ?? [];
    pushRows.value = sourceRows.value.map((row) => ({
      ...row,
      _pushKey: `${row.sourceType}_${row.sourceId}_${++rowKeySeed}`,
      amount: getRowAvailableAmount(row),
    }));
    gridApi.setGridOptions({ data: pushRows.value });
    await nextTick();
    if (typeof gridApi.grid?.reloadData === 'function') {
      await gridApi.grid.reloadData(pushRows.value);
    }
  },
});

/** 提取后端业务提示，避免只显示通用 HTTP 文案 */
function getBackendErrorMessage(error: unknown, fallback: string) {
  if (error && typeof error === 'object') {
    const responseData =
      'response' in error
        ? (error.response as undefined | { data?: Record<string, unknown> })
            ?.data
        : undefined;
    const backendMessage =
      responseData?.msg ?? responseData?.message ?? responseData?.error;
    if (typeof backendMessage === 'string' && backendMessage) {
      return backendMessage;
    }
    if ('message' in error && typeof error.message === 'string') {
      return error.message;
    }
  }
  return fallback;
}

function getRowAvailableAmount(row: PayableRow) {
  return Number(row.availableAmount ?? row.unpaidAmount ?? 0);
}

function getAmountMin(row: PushRow) {
  const available = getRowAvailableAmount(row);
  return available < 0 ? available : 0.01;
}

function getAmountMax(row: PushRow) {
  const available = getRowAvailableAmount(row);
  return available < 0 ? -0.01 : available;
}

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns,
    data: [],
    minHeight: 260,
    border: true,
    rowConfig: {
      keyField: '_pushKey',
      isHover: true,
    },
    pagerConfig: {
      enabled: false,
    },
    toolbarConfig: {
      enabled: false,
    },
  } as VxeTableGridOptions<PushRow>,
});
</script>

<template>
  <Modal title="发起付款（推送出纳）" class="w-4/5">
    <Alert
      v-if="validationMessage"
      class="mb-3"
      type="warning"
      show-icon
      :message="validationMessage"
    />
    <Alert
      v-else
      class="mb-3"
      type="info"
      show-icon
      message="确认后仅生成付款草稿并推送至收付款管理，不直接过账；金额可部分填写，出纳确认后生效。"
    />
    <div
      class="mb-3 grid grid-cols-2 gap-3 rounded-md border border-border bg-muted/40 p-3 text-sm"
    >
      <div>
        <span class="text-muted-foreground">付款类型：</span>
        {{ getPaymentTypeLabel(paymentType) }}
      </div>
      <div>
        <span class="text-muted-foreground">收款方：</span>
        {{ payee.payeeName || '-' }}
      </div>
      <div>
        <span class="text-muted-foreground">源单数：</span>
        {{ sourceRows.length }}
      </div>
      <div>
        <span class="text-muted-foreground">推送合计：</span>
        <span
          class="font-semibold"
          :class="netAmount < 0 ? 'text-red-500' : ''"
        >
          {{ formatMoney(netAmount) }}
        </span>
      </div>
    </div>
    <Grid table-title="所选应付源单">
      <template #amount="{ row }">
        <InputNumber
          v-model:value="row.amount"
          :min="getAmountMin(row)"
          :max="getAmountMax(row)"
          :precision="2"
          :step="0.01"
          class="w-full"
        />
      </template>
    </Grid>
  </Modal>
</template>
