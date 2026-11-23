<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { computed, ref } from 'vue';

import { useAccess } from '@vben/access';
import { useVbenDrawer, useVbenModal } from '@vben/common-ui';

import { Button, Descriptions, message, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  getPayablePage,
  getPayableSummary,
} from '#/api/erp/construction/finance';

import { formatMoney } from '../constants';
import {
  formatMoneyOrDash,
  PAYABLE_SOURCE_TO_PAYMENT_TYPE,
} from '../payment/data';
import { getPayableStatusTag, useGridColumns, useGridFormSchema } from './data';
import PaymentPushModal from './modules/payment-push-modal.vue';
import SourceDetailDrawer from './modules/source-detail-drawer.vue';

interface PayableRow extends ErpConstructionFinanceApi.Payable {
  _rowKey: string;
}

/** 统一应付台账 */
defineOptions({ name: 'ErpConstructionFinancePayableContent' });

const { hasAccessByCodes } = useAccess();
const summary = ref<ErpConstructionFinanceApi.PayableSummary[]>([]);
const selectedRows = ref<PayableRow[]>([]);

const [SourceDetailDrawerComp, sourceDetailDrawerApi] = useVbenDrawer({
  connectedComponent: SourceDetailDrawer,
  destroyOnClose: true,
});

const [PaymentPushModalComp, paymentPushModalApi] = useVbenModal({
  connectedComponent: PaymentPushModal,
  destroyOnClose: true,
});

/** 刷新台账 */
function handleRefresh() {
  gridApi.query();
}

/** 是否允许发起付款：私户垫付由报销核销，不走对公付款 */
function canPay(row: ErpConstructionFinanceApi.Payable) {
  if (row.settlementMode === 'PRIVATE_ADVANCE') {
    return false;
  }
  return row.status !== 20 && Number(row.unpaidAmount ?? 0) !== 0;
}

/** 汇总字段兼容别名（后端按项目/来源返回多行，前端聚合） */
const summaryCount = computed(() =>
  (summary.value ?? []).reduce((sum, row) => sum + Number(row.count ?? 0), 0),
);
const totalAmount = computed(() =>
  (summary.value ?? []).reduce(
    (sum, row) => sum + Number(row.totalAmount ?? row.totalPayableAmount ?? 0),
    0,
  ),
);
const paidAmount = computed(() =>
  (summary.value ?? []).reduce(
    (sum, row) => sum + Number(row.paidAmount ?? row.totalPaidAmount ?? 0),
    0,
  ),
);
const unpaidAmount = computed(() =>
  (summary.value ?? []).reduce(
    (sum, row) => sum + Number(row.unpaidAmount ?? row.totalUnpaidAmount ?? 0),
    0,
  ),
);

/** 打开来源单详情 */
function handleDetail(row: ErpConstructionFinanceApi.Payable) {
  sourceDetailDrawerApi.setData(row).open();
}

/** 发起付款：仅推送付款草稿，由出纳确认过账 */
function handlePay(rows: ErpConstructionFinanceApi.Payable[]) {
  if (!hasAccessByCodes(['erp:payment:create'])) {
    message.warning('发起付款需要「付款新增」权限');
    return;
  }
  const payableRows = rows.filter((row) => canPay(row));
  if (payableRows.length === 0) {
    message.warning('所选单据已付清，无可付金额');
    return;
  }
  const paymentTypes = new Set(
    payableRows.map(
      (row) => PAYABLE_SOURCE_TO_PAYMENT_TYPE[row.sourceType] ?? 'OTHER',
    ),
  );
  if (paymentTypes.size > 1) {
    message.warning('请选择同一付款类型的应付单据（采购/工资/报销/机械）');
    return;
  }
  const payees = new Set(
    payableRows.map(
      (row) => `${row.payeeType ?? ''}:${row.payeeId ?? row.payeeName ?? ''}`,
    ),
  );
  if (payees.size > 1) {
    message.warning('请选择同一收款方的应付单据');
    return;
  }
  paymentPushModalApi.setData({ rows: payableRows }).open();
}

/** 勾选批量发起付款 */
function handleBatchPay() {
  if (selectedRows.value.length === 0) {
    message.warning('请先勾选应付单据');
    return;
  }
  handlePay(selectedRows.value);
}

const [Grid, gridApi] = useVbenVxeGrid({
  formOptions: {
    schema: useGridFormSchema(),
  },
  gridOptions: {
    columns: useGridColumns(),
    height: 'auto',
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          selectedRows.value = [];
          await gridApi.grid?.clearCheckboxRow();
          const result = await getPayablePage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...formValues,
          });
          try {
            summary.value = await getPayableSummary({ ...formValues });
          } catch {
            summary.value = [];
          }
          return {
            ...result,
            list: (result.list ?? []).map((row) => ({
              ...row,
              _rowKey: `${row.sourceType}_${row.sourceId}`,
            })),
          };
        },
      },
    },
    rowConfig: {
      keyField: '_rowKey',
      isHover: true,
    },
    checkboxConfig: {
      highlight: true,
      range: true,
    },
    toolbarConfig: {
      refresh: true,
      search: true,
    },
  } as VxeTableGridOptions<PayableRow>,
  gridEvents: {
    checkboxAll: ({ records }: { records: PayableRow[] }) => {
      selectedRows.value = records;
    },
    checkboxChange: ({ records }: { records: PayableRow[] }) => {
      selectedRows.value = records;
    },
  },
});
</script>

<template>
  <SourceDetailDrawerComp />
  <PaymentPushModalComp @success="handleRefresh" />
  <div class="flex h-full min-h-0 flex-col gap-3">
    <div class="shrink-0 rounded-md border border-border bg-card p-3">
      <Descriptions bordered :column="4" size="small">
        <Descriptions.Item label="单据数">
          {{ summaryCount || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="应付总额">
          {{ formatMoney(totalAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="已付/已退">
          {{ formatMoney(paidAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="未付/待抵扣">
          <span :class="unpaidAmount < 0 ? 'text-red-500' : 'font-semibold'">
            {{ formatMoney(unpaidAmount) }}
          </span>
        </Descriptions.Item>
      </Descriptions>
      <div class="mt-2 text-xs text-muted-foreground">
        未付为负数表示采购退货待抵扣（与同一供应商采购入库正数同单轧差）；
        跨项目工资/报销显示“估算”归属。付款先推送到收付款管理，由出纳确认后过账。
      </div>
    </div>
    <div class="min-h-0 flex-1">
      <Grid table-title="应付台账">
        <template #toolbar-tools>
          <TableAction
            :actions="[
              {
                label: '发起付款（勾选）',
                type: 'primary',
                icon: ACTION_ICON.ADD,
                auth: ['erp:payment:create'],
                onClick: handleBatchPay,
              },
            ]"
          />
        </template>
        <template #sourceNo="{ row }">
          <Button
            v-if="row.sourceNo"
            type="link"
            size="small"
            class="!h-auto !px-0"
            @click="handleDetail(row)"
          >
            {{ row.sourceNo }}
          </Button>
          <span v-else>-</span>
        </template>
        <template #unpaidAmount="{ row }">
          <span
            :class="Number(row.unpaidAmount ?? 0) < 0 ? 'text-red-500' : ''"
          >
            {{ formatMoneyOrDash(row.unpaidAmount) }}
          </span>
        </template>
        <template #estimated="{ row }">
          <Tag v-if="row.projectAllocationEstimated" color="orange">估算</Tag>
          <span v-else>-</span>
        </template>
        <template #status="{ row }">
          <Tag
            :color="
              row.settlementMode === 'PRIVATE_ADVANCE'
                ? 'orange'
                : getPayableStatusTag(row.status).color
            "
          >
            {{ row.statusName || getPayableStatusTag(row.status).label }}
          </Tag>
        </template>
        <template #actions="{ row }">
          <TableAction
            :actions="[
              {
                label: '详情',
                type: 'link',
                icon: ACTION_ICON.VIEW,
                auth: ['erp:payable:query'],
                onClick: handleDetail.bind(null, row),
              },
              {
                label: '发起付款',
                type: 'link',
                icon: ACTION_ICON.ADD,
                auth: ['erp:payment:create'],
                ifShow: () => canPay(row),
                onClick: handlePay.bind(null, [row]),
              },
            ]"
          />
        </template>
      </Grid>
    </div>
  </div>
</template>
