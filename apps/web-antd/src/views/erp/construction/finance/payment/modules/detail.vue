<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { nextTick, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Descriptions, Tag } from 'ant-design-vue';

import { TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import { getPayment } from '#/api/erp/construction/finance';
import { DictTag } from '#/components/dict-tag';

import {
  ERP_FINANCE_DICT,
  formatMoney,
  getOptionLabel,
  PAYEE_TYPE_OPTIONS,
  PAYMENT_ITEM_BIZ_TYPE_OPTIONS,
  PAYMENT_ITEM_STATUS,
  PAYMENT_METHOD_OPTIONS,
  PAYMENT_STATUS,
  PAYMENT_TYPE_OPTIONS,
} from '../../constants';
import { toDateString } from '../../owner-constants';
import FailForm from './fail-form.vue';

const emit = defineEmits(['success']);
const payment = ref<ErpConstructionFinanceApi.Payment>();

const ITEM_STATUS_MAP: Record<number, { color: string; label: string }> = {
  [PAYMENT_ITEM_STATUS.PENDING]: { color: 'default', label: '待处理' },
  [PAYMENT_ITEM_STATUS.SUCCESS]: { color: 'success', label: '成功' },
  [PAYMENT_ITEM_STATUS.FAILED]: { color: 'error', label: '失败' },
};

const [FailModal, failModalApi] = useVbenModal({
  connectedComponent: FailForm,
  destroyOnClose: true,
});

async function loadPayment(id: number) {
  payment.value = await getPayment(id);
  await nextTick();
  if (gridApi.grid) {
    await gridApi.grid.reloadData(payment.value.items ?? []);
  }
}

/** 标记明细失败 */
function handleFail(row: ErpConstructionFinanceApi.PaymentItem) {
  failModalApi.setData(row).open();
}

/** 明细状态展示 */
function getItemStatus(status?: number) {
  return ITEM_STATUS_MAP[status as number] ?? { color: 'default', label: '-' };
}

/** 是否允许标记明细失败 */
function canFailItem(row: ErpConstructionFinanceApi.PaymentItem) {
  return (
    row.status === PAYMENT_ITEM_STATUS.SUCCESS &&
    (payment.value?.status === PAYMENT_STATUS.POSTED ||
      payment.value?.status === PAYMENT_STATUS.FAILED)
  );
}

/** 失败标记成功后刷新详情 */
async function handleFailSuccess() {
  if (payment.value?.id) {
    await loadPayment(payment.value.id);
  }
  emit('success');
}

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: [
      { type: 'seq', title: '序号', width: 60 },
      {
        field: 'bizType',
        title: '业务类型',
        minWidth: 130,
        formatter: ({ cellValue }) =>
          getOptionLabel(PAYMENT_ITEM_BIZ_TYPE_OPTIONS, cellValue),
      },
      { field: 'bizId', title: '业务单据编号', minWidth: 120 },
      {
        field: 'payableAmount',
        title: '应付金额',
        minWidth: 110,
        align: 'right',
        formatter: ({ cellValue }) => formatMoney(cellValue),
      },
      {
        field: 'paidAmount',
        title: '付款前已付',
        minWidth: 110,
        align: 'right',
        formatter: ({ cellValue }) => formatMoney(cellValue),
      },
      {
        field: 'amount',
        title: '本次付款',
        minWidth: 110,
        align: 'right',
        formatter: ({ cellValue }) => formatMoney(cellValue),
      },
      {
        field: 'status',
        title: '明细状态',
        minWidth: 100,
        slots: { default: 'status' },
      },
      { field: 'bankTxnNo', title: '银行流水号', minWidth: 150 },
      { field: 'failReason', title: '失败原因', minWidth: 160 },
      { field: 'remark', title: '备注', minWidth: 140 },
      {
        title: '操作',
        width: 100,
        fixed: 'right',
        slots: { default: 'actions' },
      },
    ],
    data: [],
    minHeight: 240,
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

const [Modal, modalApi] = useVbenModal({
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      payment.value = undefined;
      return;
    }
    const data = modalApi.getData() as ErpConstructionFinanceApi.Payment;
    if (!data?.id) {
      return;
    }
    modalApi.lock();
    try {
      await loadPayment(data.id);
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal
    :title="payment ? `付款单详情 - ${payment.no}` : '付款单详情'"
    class="w-3/4"
    :show-cancel-button="false"
    :show-confirm-button="false"
  >
    <FailModal @success="handleFailSuccess" />
    <template v-if="payment">
      <Descriptions :column="3" bordered size="small" class="mb-4">
        <Descriptions.Item label="付款单号">
          {{ payment.no }}
        </Descriptions.Item>
        <Descriptions.Item label="付款类型">
          {{ getOptionLabel(PAYMENT_TYPE_OPTIONS, payment.paymentType) }}
        </Descriptions.Item>
        <Descriptions.Item label="状态">
          <DictTag
            :type="ERP_FINANCE_DICT.PAYMENT_STATUS"
            :value="payment.status"
          />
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
          {{ formatMoney(payment.totalAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="项目">
          {{ payment.projectName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="批次号">
          {{ payment.batchNo || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="过账时间">
          {{ payment.postedTime || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="备注" :span="3">
          {{ payment.remark || '-' }}
        </Descriptions.Item>
      </Descriptions>

      <Grid table-title="付款明细">
        <template #status="{ row }">
          <Tag :color="getItemStatus(row.status).color">
            {{ getItemStatus(row.status).label }}
          </Tag>
        </template>
        <template #actions="{ row }">
          <TableAction
            v-if="canFailItem(row)"
            :actions="[
              {
                label: '标记失败',
                type: 'link',
                danger: true,
                auth: ['erp:payment:post'],
                onClick: handleFail.bind(null, row),
              },
            ]"
          />
        </template>
      </Grid>
    </template>
  </Modal>
</template>
