<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { computed, nextTick, ref } from 'vue';

import { useVbenDrawer } from '@vben/common-ui';

import { Descriptions, Tag } from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { getPayment } from '#/api/erp/construction/finance';
import { getOwnerReceipt } from '#/api/erp/construction/owner-finance';

import {
  getOptionLabel,
  PAYEE_TYPE_OPTIONS,
  PAYMENT_METHOD_OPTIONS,
  PAYMENT_STATUS,
} from '../../constants';
import { toDateString } from '../../owner-constants';
import {
  formatMoneyOrDash,
  getPaymentItemBizTypeLabel,
  getPaymentTypeLabel,
} from '../../payment-helpers';
import DocFlowTimeline from '../../../shared/doc-flow-timeline.vue';

interface CashSettlementRow extends ErpConstructionFinanceApi.CashSettlement {
  _rowKey?: string;
}

const receipt = ref<ErpConstructionOwnerFinanceApi.OwnerReceipt>();
const payment = ref<ErpConstructionFinanceApi.Payment>();
const direction = ref<ErpConstructionFinanceApi.CashSettlementDirection>();

const drawerTitle = computed(() => {
  if (direction.value === 'RECEIPT') {
    return `收款详情${receipt.value?.no ? ` - ${receipt.value.no}` : ''}`;
  }
  return `付款详情${payment.value?.no ? ` - ${payment.value.no}` : ''}`;
});

const [Drawer, drawerApi] = useVbenDrawer({
  appendToMain: true,
  class: 'w-[min(1000px,100%)]!',
  closeOnClickModal: true,
  showConfirmButton: false,
  contentClass: 'overflow-y-auto p-4',
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      receipt.value = undefined;
      payment.value = undefined;
      direction.value = undefined;
      return;
    }
    const row = drawerApi.getData() as CashSettlementRow | undefined;
    if (!row?.id || !row.direction) {
      return;
    }
    direction.value = row.direction;
    drawerApi.lock();
    try {
      if (row.direction === 'RECEIPT') {
        receipt.value = await getOwnerReceipt(row.id);
        await reloadGrid(receiptGridApi, receipt.value.allocations ?? []);
      } else {
        payment.value = await getPayment(row.id);
        await reloadGrid(paymentGridApi, payment.value.items ?? []);
      }
    } finally {
      drawerApi.unlock();
    }
  },
});

const receiptColumns: VxeTableGridOptions<ErpConstructionOwnerFinanceApi.ReceiptAllocation>['columns'] =
  [
    { field: 'receivableNo', title: '应收单号', minWidth: 170 },
    {
      field: 'dueDate',
      title: '到期日',
      minWidth: 110,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
    },
    {
      field: 'amount',
      title: '核销金额',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoneyOrDash(cellValue),
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 100,
      formatter: ({ cellValue }) => (cellValue === 40 ? '已退回' : '正常'),
    },
    { field: 'remark', title: '备注', minWidth: 160 },
  ];

const paymentColumns: VxeTableGridOptions<ErpConstructionFinanceApi.PaymentItem>['columns'] =
  [
    {
      field: 'bizType',
      title: '业务类型',
      minWidth: 120,
      formatter: ({ cellValue }) => getPaymentItemBizTypeLabel(cellValue),
    },
    { field: 'bizNo', title: '来源单号', minWidth: 170 },
    { field: 'projectName', title: '项目', minWidth: 150 },
    {
      field: 'payableAmount',
      title: '应付金额',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoneyOrDash(cellValue),
    },
    {
      field: 'paidAmount',
      title: '付款前已付',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoneyOrDash(cellValue),
    },
    {
      field: 'amount',
      title: '本次付款',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoneyOrDash(cellValue),
    },
    {
      field: 'status',
      title: '明细状态',
      minWidth: 100,
      formatter: ({ cellValue }) => getPaymentItemStatusLabel(cellValue),
    },
    { field: 'bankTxnNo', title: '银行流水号', minWidth: 150 },
    { field: 'remark', title: '备注', minWidth: 140 },
  ];

const [ReceiptGrid, receiptGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: receiptColumns,
    data: [],
    minHeight: 200,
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
  } as VxeTableGridOptions<ErpConstructionOwnerFinanceApi.ReceiptAllocation>,
});

const [PaymentGrid, paymentGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: paymentColumns,
    data: [],
    minHeight: 200,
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
  } as VxeTableGridOptions<ErpConstructionFinanceApi.PaymentItem>,
});

async function reloadGrid<T extends Record<string, any>>(
  gridApi: { grid?: { reloadData?: (rows: T[]) => Promise<unknown> } },
  rows: T[],
) {
  await nextTick();
  await gridApi.grid?.reloadData?.(rows);
}

function getReceiptStatusLabel(status?: number) {
  if (status === 10) {
    return '已过账';
  }
  if (status === 40) {
    return '已退回';
  }
  return '草稿';
}

function getReceiptStatusColor(status?: number) {
  if (status === 10) {
    return 'success';
  }
  if (status === 40) {
    return 'error';
  }
  return 'default';
}

function getPaymentItemStatusLabel(status?: number) {
  if (status === 10) {
    return '成功';
  }
  if (status === 20) {
    return '失败';
  }
  return '待处理';
}

function getPaymentStatusLabel(status?: number) {
  switch (status) {
    case PAYMENT_STATUS.DRAFT: {
      return '草稿';
    }
    case PAYMENT_STATUS.APPROVED: {
      return '已审批';
    }
    case PAYMENT_STATUS.POSTED: {
      return '已过账';
    }
    case PAYMENT_STATUS.FAILED: {
      return '失败';
    }
    case PAYMENT_STATUS.VOIDED: {
      return '已退回';
    }
    default: {
      return '-';
    }
  }
}
</script>

<template>
  <Drawer :title="drawerTitle">
    <DocFlowTimeline
      v-if="receipt || payment"
      :doc-id="direction === 'RECEIPT' ? receipt?.id : payment?.id"
      :doc-type="direction === 'RECEIPT' ? 'OWNER_RECEIPT' : 'PAYMENT'"
      @navigate="drawerApi.close()"
    />
    <div v-if="receipt" class="flex flex-col gap-3">
      <Descriptions bordered :column="3" size="small">
        <Descriptions.Item label="收款单号">
          {{ receipt.no }}
        </Descriptions.Item>
        <Descriptions.Item label="项目">
          {{ receipt.projectName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="合同">
          {{ receipt.contractName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="客户">
          {{ receipt.customerName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="收款日期">
          {{ toDateString(receipt.receiptDate) || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="收款账户">
          {{ receipt.accountName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="结算方式">
          {{ receipt.settlementType || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="银行流水号">
          {{ receipt.bankTxnNo || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="状态">
          <Tag :color="getReceiptStatusColor(receipt.status)">
            {{ getReceiptStatusLabel(receipt.status) }}
          </Tag>
        </Descriptions.Item>
        <Descriptions.Item label="收款毛额">
          {{ formatMoneyOrDash(receipt.amount) }}
        </Descriptions.Item>
        <Descriptions.Item label="净现金到账">
          {{ formatMoneyOrDash(receipt.netCashAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="资质扣税">
          {{ formatMoneyOrDash(receipt.qualTaxDeductAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="资质管理费">
          {{ formatMoneyOrDash(receipt.qualMgmtFeeAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="已分配">
          {{ formatMoneyOrDash(receipt.allocatedAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="未分配">
          {{ formatMoneyOrDash(receipt.unallocatedAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="备注" :span="3">
          {{ receipt.remark || '-' }}
        </Descriptions.Item>
      </Descriptions>
      <ReceiptGrid table-title="收款核销明细">
        <template #empty>
          <div class="py-8 text-center text-muted-foreground">暂无核销明细</div>
        </template>
      </ReceiptGrid>
    </div>

    <div v-else-if="payment" class="flex flex-col gap-3">
      <Descriptions bordered :column="3" size="small">
        <Descriptions.Item label="付款单号">
          {{ payment.no }}
        </Descriptions.Item>
        <Descriptions.Item label="付款类型">
          {{ getPaymentTypeLabel(payment.paymentType) }}
        </Descriptions.Item>
        <Descriptions.Item label="状态">
          {{ getPaymentStatusLabel(payment.status) }}
        </Descriptions.Item>
        <Descriptions.Item label="收款类型">
          {{ getOptionLabel(PAYEE_TYPE_OPTIONS, payment.payeeType) }}
        </Descriptions.Item>
        <Descriptions.Item label="收款对象">
          {{ payment.payeeName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="付款账户">
          {{ payment.accountName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="付款方式">
          {{ getOptionLabel(PAYMENT_METHOD_OPTIONS, payment.paymentMethod) }}
        </Descriptions.Item>
        <Descriptions.Item label="付款日期">
          {{ toDateString(payment.paymentDate) || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="付款金额">
          {{ formatMoneyOrDash(payment.totalAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="项目">
          {{ payment.projectName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="批次号">
          {{ payment.batchNo || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="过账时间">
          {{
            payment.postedTime
              ? dayjs(payment.postedTime).format('YYYY-MM-DD HH:mm:ss')
              : '-'
          }}
        </Descriptions.Item>
        <Descriptions.Item label="退回原因" :span="3">
          {{ payment.returnReason || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="备注" :span="3">
          {{ payment.remark || '-' }}
        </Descriptions.Item>
      </Descriptions>
      <PaymentGrid table-title="付款明细与源单">
        <template #empty>
          <div class="py-8 text-center text-muted-foreground">暂无付款明细</div>
        </template>
      </PaymentGrid>
    </div>
  </Drawer>
</template>
