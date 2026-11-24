<script lang="ts" setup>
import type { CashSettlementRow } from './data';

import type { ActionItem, VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { computed, ref } from 'vue';

import { useAccess } from '@vben/access';
import { Page, useVbenDrawer, useVbenModal } from '@vben/common-ui';

import { Button, message, Segmented, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  getCashSettlementPage,
  getCashSettlementSummary,
} from '#/api/erp/construction/finance';
import { voidOwnerReceipt } from '#/api/erp/construction/owner-finance';
import { createDetailCellClickHandler } from '#/views/erp/construction/shared/detail-link';

import { formatMoney } from '../constants';
import {
  CASH_CONFIRM_STATUS,
  CASH_DIRECTION_OPTIONS,
  CASH_STATUS_OPTIONS,
  formatCashAmount,
  getCashAmount,
  getCashConfirmStatus,
  getCashConfirmStatusColor,
  getCashConfirmStatusLabel,
  getCashDirectionLabel,
  getCashDirectionTagColor,
  getCashRowKey,
  useGridColumns,
  useGridFormSchema,
} from './data';
import ConfirmPostModal from './modules/confirm-post-modal.vue';
import DetailDrawer from './modules/detail-drawer.vue';
import ReturnModal from './modules/return-modal.vue';

/** 收付款管理（出纳执行池） */
defineOptions({ name: 'ErpConstructionFinanceCashSettlement' });

const direction = ref<'' | ErpConstructionFinanceApi.CashSettlementDirection>(
  '',
);
const status = ref<number>(CASH_CONFIRM_STATUS.PENDING);
const summary = ref<ErpConstructionFinanceApi.CashSettlementSummary>();
const summaryLoading = ref(false);

const [DetailDrawerComp, detailDrawerApi] = useVbenDrawer({
  connectedComponent: DetailDrawer,
  destroyOnClose: true,
});

const [ConfirmPostModalComp, confirmPostModalApi] = useVbenModal({
  connectedComponent: ConfirmPostModal,
  destroyOnClose: true,
});

const [ReturnModalComp, returnModalApi] = useVbenModal({
  connectedComponent: ReturnModal,
  destroyOnClose: true,
});

const summaryCards = computed(() => [
  {
    key: 'pendingReceipt',
    label: '待确认收款',
    count: summary.value?.pendingReceiptCount ?? 0,
    amount: summary.value?.pendingReceiptAmount ?? 0,
    hint: '等待出纳确认过账',
  },
  {
    key: 'pendingPayment',
    label: '待确认付款',
    count: summary.value?.pendingPaymentCount ?? 0,
    amount: summary.value?.pendingPaymentAmount ?? 0,
    hint: '等待出纳补录账户',
  },
  {
    key: 'todayReceipt',
    label: '今日已确认收款',
    count: summary.value?.todayReceiptCount ?? 0,
    amount:
      summary.value?.todayReceiptAmount ??
      summary.value?.todayConfirmedReceiptAmount ??
      0,
    hint: '今日已过账收款',
  },
  {
    key: 'todayPayment',
    label: '今日已确认付款',
    count: summary.value?.todayPaymentCount ?? 0,
    amount:
      summary.value?.todayPaymentAmount ??
      summary.value?.todayConfirmedPaymentAmount ??
      0,
    hint: '今日已过账付款',
  },
]);

/** 刷新列表与统计 */
function handleRefresh() {
  void gridApi.query();
}

/** 加载顶部统计 */
async function loadSummary(projectId?: number) {
  summaryLoading.value = true;
  try {
    summary.value = await getCashSettlementSummary(projectId);
  } catch {
    summary.value = undefined;
  } finally {
    summaryLoading.value = false;
  }
}

/** 查看收付款详情 */
function handleDetail(row: CashSettlementRow) {
  detailDrawerApi.setData(row).open();
}

/** 确认过账 */
function handleConfirm(row: CashSettlementRow) {
  confirmPostModalApi.setData(row).open();
}

/** 退回业务端 */
function handleReturn(row: CashSettlementRow) {
  returnModalApi.setData(row).open();
}

/** 作废已确认收款（红冲） */
async function handleVoid(row: CashSettlementRow) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: '作废红冲中...',
    duration: 0,
  });
  try {
    await voidOwnerReceipt(row.id);
    message.success('收款已作废并红冲');
    handleRefresh();
  } finally {
    hideLoading();
  }
}

const { hasAccessByCodes } = useAccess();

function canViewDetail(row: CashSettlementRow) {
  return hasAccessByCodes(
    row.direction === 'RECEIPT'
      ? ['erp:owner-receipt:query']
      : ['erp:payment:query'],
  );
}

/** 行操作按方向与确认状态动态展示 */
function getRowActions(row: CashSettlementRow): ActionItem[] {
  const isReceipt = row.direction === 'RECEIPT';
  const confirmStatus = getCashConfirmStatus(row);
  const pending = confirmStatus === CASH_CONFIRM_STATUS.PENDING;
  const confirmed = confirmStatus === CASH_CONFIRM_STATUS.CONFIRMED;
  return [
    {
      label: '确认过账',
      type: 'link',
      icon: ACTION_ICON.AUDIT,
      auth: isReceipt ? ['erp:owner-receipt:post'] : ['erp:payment:post'],
      ifShow: () => pending,
      onClick: handleConfirm.bind(null, row),
    },
    {
      label: '退回',
      type: 'link',
      danger: true,
      icon: ACTION_ICON.CLOSE,
      auth: isReceipt ? ['erp:owner-receipt:void'] : ['erp:payment:void'],
      ifShow: () => pending && (row.status === 0 || row.status === 10),
      onClick: handleReturn.bind(null, row),
    },
    {
      label: '作废红冲',
      type: 'link',
      danger: true,
      icon: ACTION_ICON.CLOSE,
      auth: ['erp:owner-receipt:void'],
      ifShow: () => isReceipt && confirmed,
      popConfirm: {
        title: `确认作废收款 ${row.no ?? ''} 吗？作废后将反冲核销、资金流水与资质扣点成本。`,
        confirm: handleVoid.bind(null, row),
      },
    },
  ];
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
          const projectId = formValues.projectId
            ? Number(formValues.projectId)
            : undefined;
          const [result] = await Promise.all([
            getCashSettlementPage({
              pageNo: page.currentPage,
              pageSize: page.pageSize,
              ...formValues,
              direction: direction.value || undefined,
              status: status.value === -1 ? undefined : status.value,
            }),
            loadSummary(projectId),
          ]);
          return {
            ...result,
            list: (result.list ?? []).map((row) => ({
              ...row,
              _rowKey: getCashRowKey(row),
            })),
          };
        },
      },
    },
    rowConfig: {
      keyField: '_rowKey',
      isHover: true,
    },
    toolbarConfig: {
      refresh: true,
      search: true,
    },
  } as VxeTableGridOptions<CashSettlementRow>,
  gridEvents: {
    cellClick: createDetailCellClickHandler(handleDetail, canViewDetail),
  },
});

/** 切换方向后立即重新查询 */
function handleDirectionChange(value: number | string) {
  direction.value = value === 'RECEIPT' || value === 'PAYMENT' ? value : '';
  void gridApi.query();
}

/** 切换状态后立即重新查询 */
function handleStatusChange(value: number | string) {
  status.value =
    typeof value === 'number' ? value : CASH_CONFIRM_STATUS.PENDING;
  void gridApi.query();
}
</script>

<template>
  <Page auto-content-height>
    <DetailDrawerComp />
    <ConfirmPostModalComp @success="handleRefresh" />
    <ReturnModalComp @success="handleRefresh" />
    <div class="flex h-full min-h-0 flex-col gap-3 p-3">
      <div class="grid shrink-0 gap-3 sm:grid-cols-2 xl:grid-cols-4">
        <div
          v-for="card in summaryCards"
          :key="card.key"
          class="rounded-xl border border-border bg-card p-4 shadow-sm"
        >
          <div class="text-xs text-muted-foreground">{{ card.label }}</div>
          <div class="mt-2 text-2xl font-semibold">
            {{ summaryLoading ? '...' : formatMoney(card.amount) }}
          </div>
          <div class="mt-1 text-xs text-muted-foreground">
            {{ card.count }} 笔 · {{ card.hint }}
          </div>
        </div>
      </div>

      <div class="shrink-0 rounded-lg border border-border bg-card p-3">
        <div class="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h2 class="text-base font-semibold">收付款出纳池</h2>
            <p class="mt-1 text-xs text-muted-foreground">
              单据由应收/应付管理推送，出纳仅确认过账或退回；确认收款时可补录账户、银行流水与资质扣费。
            </p>
          </div>
          <div class="flex flex-wrap items-center gap-4">
            <div class="flex items-center gap-2">
              <span class="text-xs text-muted-foreground">方向</span>
              <Segmented
                :value="direction"
                :options="CASH_DIRECTION_OPTIONS"
                @change="handleDirectionChange"
              />
            </div>
            <div class="flex items-center gap-2">
              <span class="text-xs text-muted-foreground">状态</span>
              <Segmented
                :value="status"
                :options="CASH_STATUS_OPTIONS"
                @change="handleStatusChange"
              />
            </div>
          </div>
        </div>
      </div>

      <div class="min-h-0 flex-1">
        <Grid table-title="收付款待确认/已确认明细">
          <template #no="{ row }">
            <Button
              v-if="canViewDetail(row)"
              class="!px-0"
              size="small"
              type="link"
              @click.stop="handleDetail(row)"
            >
              {{ row.no || row.businessNo || '-' }}
            </Button>
            <span v-else>{{ row.no || row.businessNo || '-' }}</span>
          </template>
          <template #direction="{ row }">
            <Tag :color="getCashDirectionTagColor(row.direction)">
              {{ getCashDirectionLabel(row.direction) }}
            </Tag>
          </template>
          <template #amount="{ row }">
            <span
              :class="Number(getCashAmount(row) ?? 0) < 0 ? 'text-red-500' : ''"
            >
              {{ formatCashAmount(row) }}
            </span>
          </template>
          <template #status="{ row }">
            <Tag :color="getCashConfirmStatusColor(row)">
              {{ getCashConfirmStatusLabel(row) }}
            </Tag>
          </template>
          <template #actions="{ row }">
            <TableAction :actions="getRowActions(row)" />
          </template>
        </Grid>
      </div>
    </div>
  </Page>
</template>
