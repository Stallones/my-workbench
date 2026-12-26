<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { computed, ref } from 'vue';
import { useRouter } from 'vue-router';

import { useAccess } from '@vben/access';
import { useVbenDrawer, useVbenModal } from '@vben/common-ui';
import { erpNumberFormatter } from '@vben/utils';

import { Button, Descriptions, message, Segmented, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  getPayablePage,
  getPayableSummary,
} from '#/api/erp/construction/finance';
import { createDetailCellClickHandler } from '#/views/erp/construction/shared/detail-link';

import {
  formatMoneyOrDash,
  PAYABLE_SOURCE_TO_PAYMENT_TYPE,
} from '../payment-helpers';
import { getPayableStatusTag, useGridColumns, useGridFormSchema } from './data';
import PaymentPushModal from './modules/payment-push-modal.vue';
import ReturnModal from './modules/return-modal.vue';
import SourceDetailDrawer from './modules/source-detail-drawer.vue';

interface PayableRow extends ErpConstructionFinanceApi.Payable {
  _rowKey: string;
}

/** 统一应付台账 */
defineOptions({ name: 'ErpConstructionFinancePayableContent' });

const router = useRouter();
const { hasAccessByCodes } = useAccess();
const summary = ref<ErpConstructionFinanceApi.PayableSummary[]>([]);
const selectedRows = ref<PayableRow[]>([]);
const activeSourceGroup = ref<string>('');
const activeStage = ref<string>('PENDING_PUSH');

const STAGE_OPTIONS = [
  { label: '待发起付款', value: 'PENDING_PUSH' },
  { label: '待出纳确认', value: 'IN_TRANSIT' },
  { label: '已付清', value: 'PAID' },
  { label: '全部', value: 'ALL' },
];

const SOURCE_GROUP_OPTIONS = [
  { label: '全部', value: '' },
  { label: '采购', value: 'PURCHASE' },
  { label: '机械', value: 'MACHINE' },
  { label: '工资', value: 'PAYROLL' },
  { label: '报销', value: 'REIMBURSE' },
  { label: '餐费', value: 'MEAL' },
];

/** 同一收款方分组键：自由输入报销人(OTHER)按姓名区分 */
function getPayeeGroupKey(row: ErpConstructionFinanceApi.Payable) {
  if (row.payeeType === 'OTHER') {
    return `OTHER:${(row.payeeName ?? '').trim()}`;
  }
  return `${row.payeeType ?? ''}:${row.payeeId ?? row.payeeName ?? ''}`;
}

/** 切换来源分组后立即重新查询 */
function handleSourceGroupChange(value: number | string) {
  activeSourceGroup.value = typeof value === 'string' ? value : '';
  handleRefresh();
}

/** 切换主表标题后状态滑块立即重新查询 */
function handleStageChange(value: number | string) {
  activeStage.value = typeof value === 'string' ? value : 'PENDING_PUSH';
  void gridApi.reload();
}

function goCashSettlement() {
  void router.push('/erp/finance/cash-settlement');
}

const [SourceDetailDrawerComp, sourceDetailDrawerApi] = useVbenDrawer({
  connectedComponent: SourceDetailDrawer,
  destroyOnClose: true,
});

const [PaymentPushModalComp, paymentPushModalApi] = useVbenModal({
  connectedComponent: PaymentPushModal,
  destroyOnClose: true,
});

const [ReturnModalComp, returnModalApi] = useVbenModal({
  connectedComponent: ReturnModal,
  destroyOnClose: true,
});

/** 刷新台账 */
function handleRefresh() {
  gridApi.query();
}

/** 当前可发起付款金额 */
function getAvailableAmount(row: ErpConstructionFinanceApi.Payable) {
  return Number(row.availableAmount ?? row.unpaidAmount ?? 0);
}

/** 是否存在待出纳确认付款单 */
function hasPendingPayment(row: ErpConstructionFinanceApi.Payable) {
  return Number(row.pendingPaymentAmount ?? 0) !== 0;
}

/** 是否允许发起付款（私户垫付不走应付付款；全额在途占用时不可重复发起） */
function canPay(row: ErpConstructionFinanceApi.Payable) {
  if (row.settlementMode === 'PRIVATE_ADVANCE') {
    return false;
  }
  return row.status !== 20 && getAvailableAmount(row) !== 0;
}

/** 是否允许从应付台账退回源单（未付款且无待出纳确认付款单） */
function canReturn(row: ErpConstructionFinanceApi.Payable) {
  return (
    row.status !== 20 &&
    Number(row.paidAmount ?? 0) === 0 &&
    !hasPendingPayment(row)
  );
}

/** 退回按钮禁用原因 */
function getReturnDisabledTip(row: ErpConstructionFinanceApi.Payable) {
  if (hasPendingPayment(row)) {
    const nos = row.pendingPaymentNos?.join('、') || '';
    return `已被待确认付款单${nos ? ` ${nos}` : ''} 占用，请先在收付款管理退回`;
  }
  return '已发生付款/核销，不能退回';
}

/** 打开退回源单弹窗 */
function handleReturn(row: ErpConstructionFinanceApi.Payable) {
  returnModalApi.setData(row).open();
}

/** 状态标签颜色 */
function getPayableRowStatusColor(row: ErpConstructionFinanceApi.Payable) {
  if (row.statusName === '待出纳确认') {
    return 'cyan';
  }
  if (row.statusName === '待私户报销') {
    return 'orange';
  }
  return getPayableStatusTag(row.status).color;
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
const pendingPaymentAmount = computed(() =>
  (summary.value ?? []).reduce(
    (sum, row) => sum + Number(row.pendingPaymentAmount ?? 0),
    0,
  ),
);
const availableAmount = computed(() =>
  (summary.value ?? []).reduce(
    (sum, row) => sum + Number(row.availableAmount ?? 0),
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
    message.warning('所选单据当前无可发起付款金额（可能已付清或已推送待出纳确认）');
    return;
  }
  const paymentTypes = new Set(
    payableRows.map(
      (row) => PAYABLE_SOURCE_TO_PAYMENT_TYPE[row.sourceType] ?? 'OTHER',
    ),
  );
  if (paymentTypes.size > 1) {
    message.warning('请选择同一付款类型的应付单据（采购/工资/报销/机械/餐费）');
    return;
  }
  const payees = new Set(payableRows.map((row) => getPayeeGroupKey(row)));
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
    collapsed: false,
    showCollapseButton: false,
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
          const queryParams = {
            ...formValues,
            sourceType: activeSourceGroup.value || undefined,
            stage: activeStage.value,
          };
          const result = await getPayablePage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...queryParams,
          });
          try {
            summary.value = await getPayableSummary(queryParams);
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
    cellClick: createDetailCellClickHandler(handleDetail),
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
  <ReturnModalComp @success="handleRefresh" />
  <div class="flex h-full min-h-0 flex-col gap-3">
    <div class="shrink-0 rounded-lg border border-border bg-card p-3">
      <Descriptions bordered :column="3" size="small">
        <Descriptions.Item label="单据数">
          <span class="tabular-nums">{{ summaryCount || '-' }}</span>
        </Descriptions.Item>
        <Descriptions.Item label="应付总额">
          <span class="tabular-nums">
            {{ erpNumberFormatter(totalAmount, 2) }}
          </span>
        </Descriptions.Item>
        <Descriptions.Item label="已付/已退">
          <span class="tabular-nums">
            {{ erpNumberFormatter(paidAmount, 2) }}
          </span>
        </Descriptions.Item>
        <Descriptions.Item label="未付/待抵扣">
          <span
            class="tabular-nums"
            :class="unpaidAmount < 0 ? 'text-destructive' : 'font-semibold'"
          >
            {{ erpNumberFormatter(unpaidAmount, 2) }}
          </span>
        </Descriptions.Item>
        <Descriptions.Item label="待出纳确认">
          <span class="text-amber-600 tabular-nums dark:text-amber-400">
            {{ erpNumberFormatter(pendingPaymentAmount, 2) }}
          </span>
        </Descriptions.Item>
        <Descriptions.Item label="可发起付款">
          <span
            class="tabular-nums"
            :class="
              availableAmount < 0
                ? 'text-destructive'
                : 'font-semibold text-primary'
            "
          >
            {{ erpNumberFormatter(availableAmount, 2) }}
          </span>
        </Descriptions.Item>
      </Descriptions>
      <div class="mt-2 flex flex-wrap items-center justify-between gap-2">
        <div class="text-xs text-muted-foreground">
          采购入库、机械台班、工资单、报销单、餐费统计确认/审批后统一进入应付台账；财务可发起付款推送至收付款管理由出纳确认过账，或未付款时直接退回源单。
        </div>
        <Segmented
          v-model:value="activeSourceGroup"
          :options="SOURCE_GROUP_OPTIONS"
          @change="handleSourceGroupChange"
        />
      </div>
    </div>
    <div class="min-h-0 flex-1">
      <Grid table-title="应付台账">
        <template #toolbar-actions>
          <div class="ml-3 flex flex-wrap items-center gap-3">
            <Segmented
              :options="STAGE_OPTIONS"
              :value="activeStage"
              size="small"
              @change="handleStageChange"
            />
            <span class="text-xs font-normal text-muted-foreground">
              发起付款后自动流转至
              <Button
                class="!h-auto !px-1 text-xs"
                size="small"
                type="link"
                @click="goCashSettlement"
              >
                收付款管理
              </Button>
            </span>
          </div>
        </template>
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
            @click.stop="handleDetail(row)"
          >
            {{ row.sourceNo }}
          </Button>
          <span v-else>-</span>
        </template>
        <template #unpaidAmount="{ row }">
          <span
            :class="Number(row.unpaidAmount ?? 0) < 0 ? 'text-destructive' : ''"
          >
            {{ formatMoneyOrDash(row.unpaidAmount) }}
          </span>
        </template>
        <template #pendingPaymentAmount="{ row }">
          <div
            v-if="hasPendingPayment(row)"
            class="flex flex-col items-end gap-0.5"
            @click.stop
          >
            <span class="text-amber-600 dark:text-amber-400">
              {{ formatMoneyOrDash(row.pendingPaymentAmount) }}
            </span>
            <div class="flex flex-wrap justify-end gap-1">
              <Button
                v-for="docNo in row.pendingPaymentNos ?? []"
                :key="docNo"
                class="!h-auto !px-0 text-xs"
                size="small"
                type="link"
                @click="goCashSettlement"
              >
                {{ docNo }}
              </Button>
            </div>
          </div>
          <span v-else class="text-muted-foreground">-</span>
        </template>
        <template #availableAmount="{ row }">
          <span
            :class="
              getAvailableAmount(row) < 0
                ? 'text-destructive'
                : getAvailableAmount(row) > 0
                  ? 'font-semibold'
                  : 'text-muted-foreground'
            "
          >
            {{ formatMoneyOrDash(getAvailableAmount(row)) }}
          </span>
        </template>
        <template #estimated="{ row }">
          <Tag v-if="row.projectAllocationEstimated" color="orange">估算</Tag>
          <span v-else>-</span>
        </template>
        <template #status="{ row }">
          <Tag :color="getPayableRowStatusColor(row)">
            {{ row.statusName || getPayableStatusTag(row.status).label }}
          </Tag>
        </template>
        <template #actions="{ row }">
          <TableAction
            :actions="[
              {
                label: '发起付款',
                type: 'link',
                icon: ACTION_ICON.ADD,
                auth: ['erp:payment:create'],
                ifShow: () => canPay(row),
                onClick: handlePay.bind(null, [row]),
              },
              {
                label: '去出纳确认',
                type: 'link',
                ifShow: () => hasPendingPayment(row),
                onClick: goCashSettlement,
              },
              {
                label: '退回',
                type: 'link',
                danger: true,
                icon: ACTION_ICON.REFRESH,
                auth: ['erp:payable:return'],
                ifShow: () => row.status !== 20,
                disabled: !canReturn(row),
                tooltip: canReturn(row)
                  ? undefined
                  : getReturnDisabledTip(row),
                onClick: handleReturn.bind(null, row),
              },
            ]"
          />
        </template>
      </Grid>
    </div>
  </div>
</template>
