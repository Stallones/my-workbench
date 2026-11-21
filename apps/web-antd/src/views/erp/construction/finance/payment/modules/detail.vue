<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { nextTick, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Descriptions, Tag } from 'ant-design-vue';

import { TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import { getPayment } from '#/api/erp/construction/finance';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { DictTag } from '#/components/dict-tag';

import {
  ERP_FINANCE_DICT,
  getOptionLabel,
  PAYEE_TYPE_OPTIONS,
  PAYMENT_ITEM_STATUS,
  PAYMENT_METHOD_OPTIONS,
  PAYMENT_STATUS,
} from '../../constants';
import { toDateString } from '../../owner-constants';
import {
  ALLOCATION_BASIS_LABELS,
  formatMoneyOrDash,
  getPaymentItemBizTypeLabel,
  getPaymentTypeLabel,
} from '../data';
import FailForm from './fail-form.vue';

const emit = defineEmits(['success']);
const payment = ref<ErpConstructionFinanceApi.Payment>();
const projectNameMap = ref<Record<number, string>>({});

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
  if (Object.keys(projectNameMap.value).length === 0) {
    const projects = await getProjectSimpleList();
    projectNameMap.value = Object.fromEntries(
      projects.map((project) => [project.id as number, project.name]),
    );
  }
  await nextTick();
  if (gridApi.grid) {
    await gridApi.grid.reloadData(payment.value.items ?? []);
  }
}

/** 项目展示 */
function getProjectName(row: ErpConstructionFinanceApi.PaymentItem) {
  if (row.projectName) {
    return row.projectName;
  }
  if (row.projectId) {
    return projectNameMap.value[row.projectId] ?? `项目 ${row.projectId}`;
  }
  return '-';
}

/** 明细项目分摊行：优先用后端固化分摊，旧数据回退单项目精确归属 */
function getItemAllocations(row: ErpConstructionFinanceApi.PaymentItem) {
  if (row.allocations && row.allocations.length > 0) {
    return row.allocations.map((allocation) => ({
      ...allocation,
      projectName:
        allocation.projectName ??
        projectNameMap.value[allocation.projectId] ??
        `项目 ${allocation.projectId}`,
    }));
  }
  if (
    payment.value?.status === PAYMENT_STATUS.POSTED &&
    (row.projectId || row.projectName)
  ) {
    return [
      {
        allocationBasis: row.allocationBasis ?? 'EXACT',
        amount: Number(row.amount ?? 0),
        projectId: row.projectId,
        projectName: getProjectName(row),
      },
    ];
  }
  return [];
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
        minWidth: 120,
        formatter: ({ cellValue }) => getPaymentItemBizTypeLabel(cellValue),
      },
      { field: 'bizNo', title: '业务单据号', minWidth: 150 },
      { field: 'bizId', title: '单据编号', minWidth: 110 },
      {
        field: 'projectName',
        title: '项目',
        minWidth: 150,
        slots: { default: 'project' },
      },
      {
        title: '项目分摊',
        minWidth: 220,
        slots: { default: 'allocation' },
      },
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
        slots: { default: 'amount' },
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
          {{ getPaymentTypeLabel(payment.paymentType) }}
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
          {{ formatMoneyOrDash(payment.totalAmount) }}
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
        <template #project="{ row }">
          {{ getProjectName(row) }}
        </template>
        <template #allocation="{ row }">
          <div
            v-if="getItemAllocations(row).length > 0"
            class="flex flex-wrap gap-1"
          >
            <Tag
              v-for="(allocation, index) in getItemAllocations(row)"
              :key="index"
              :color="
                allocation.allocationBasis === 'PROPORTIONAL'
                  ? 'orange'
                  : 'blue'
              "
            >
              {{ allocation.projectName }}：{{
                formatMoneyOrDash(allocation.amount)
              }}
              （{{
                ALLOCATION_BASIS_LABELS[allocation.allocationBasis] ??
                allocation.allocationBasis
              }}）
            </Tag>
          </div>
          <span v-else>-</span>
        </template>
        <template #amount="{ row }">
          <span :class="Number(row.amount ?? 0) < 0 ? 'text-red-500' : ''">
            {{ formatMoneyOrDash(row.amount) }}
          </span>
        </template>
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
