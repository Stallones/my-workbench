<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpPurchaseInApi } from '#/api/erp/purchase/in';

import { nextTick, ref } from 'vue';
import { useRouter } from 'vue-router';

import { useAccess } from '@vben/access';
import { DocAlert, Page, useVbenDrawer, useVbenModal } from '@vben/common-ui';
import { downloadFileFromBlobPart, erpNumberFormatter } from '@vben/utils';

import { Button, message, Segmented } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  exportPurchaseIn,
  getPurchaseInPage,
  getPurchaseInSummary,
  returnPurchaseInToOrder,
} from '#/api/erp/purchase/in';
import { $t } from '#/locales';
import { useResizablePane } from '#/views/erp/construction/shared/use-resizable-pane';

import { useGridColumns, useGridFormSchema } from './data';
import ClearPreviousStockModal from './modules/clear-previous-stock-modal.vue';
import DetailDrawer from './modules/detail-drawer.vue';
import ItemSubTable from './modules/item-sub-table.vue';
import RegisterInvoiceForm from './modules/register-invoice-modal.vue';

/** ERP 采购入库列表（1:1 关联采购订单，主表 + 可拖拽入库明细子表） */
defineOptions({ name: 'ErpPurchaseIn' });

type StageKey = 'ALL' | 'PENDING_AUDIT' | 'SETTLED' | 'TRANSFERRED';

const router = useRouter();
const { hasAccessByCodes } = useAccess();
const selectedDoc = ref<ErpPurchaseInApi.PurchaseIn>();
const itemSubTableRef = ref<InstanceType<typeof ItemSubTable>>();
const activeStage = ref<StageKey>('PENDING_AUDIT');

const STAGE_OPTIONS = [
  { label: '待审批', value: 'PENDING_AUDIT' },
  { label: '已流转', value: 'TRANSFERRED' },
  { label: '已结清', value: 'SETTLED' },
  { label: '全部', value: 'ALL' },
];

function buildStageParams(): Partial<ErpPurchaseInApi.PurchaseInPageParam> {
  switch (activeStage.value) {
    case 'PENDING_AUDIT': {
      return { status: 10 };
    }
    case 'SETTLED': {
      return { status: 20, paymentStatus: 2 };
    }
    case 'TRANSFERRED': {
      return { status: 20, paymentEnable: true };
    }
    default: {
      return {};
    }
  }
}

function handleStageChange(value: number | string) {
  activeStage.value =
    typeof value === 'string' ? (value as StageKey) : 'PENDING_AUDIT';
  void gridApi.reload();
  void loadSummary();
}

function goPayableHub() {
  void router.push('/erp/finance/payable-hub?tab=payable');
}

function goReimburse() {
  void router.push('/erp/reimburse');
}

const {
  paneHeight: masterHeight,
  setSplitContainer,
  handleDividerPointerDown,
} = useResizablePane({
  storageKey: 'erp:purchase-in:master-height',
  defaultRatio: 0.45,
  minHeight: 220,
  bottomMinHeight: 220,
});

const [DetailDrawerComp, detailDrawerApi] = useVbenDrawer({
  connectedComponent: DetailDrawer,
  destroyOnClose: true,
});

const [RegisterInvoiceModal, registerInvoiceModalApi] = useVbenModal({
  connectedComponent: RegisterInvoiceForm,
  destroyOnClose: true,
});

/** 审批前置校验：B 料前批结存默认不勾选 */
const [ClearPreviousStockCheckModal, clearPreviousStockModalApi] = useVbenModal(
  {
    connectedComponent: ClearPreviousStockModal,
    destroyOnClose: true,
  },
);

/** 票税汇总 */
const summary = ref({
  totalAmount: 0,
  deductibleTax: 0,
  pendingInvoiceAmount: 0,
});

async function loadSummary() {
  try {
    const formValues = (await gridApi.formApi.getValues()) as Record<
      string,
      any
    >;
    const result = await getPurchaseInSummary({
      ...formValues,
      ...buildStageParams(),
    });
    summary.value = {
      totalAmount: Number(result.totalAmount ?? 0),
      deductibleTax: Number(result.deductibleTax ?? 0),
      pendingInvoiceAmount: Number(result.pendingInvoiceAmount ?? 0),
    };
  } catch {
    // 汇总失败不影响列表主流程
  }
}

/** 刷新表格与下方明细子表 */
function handleRefresh() {
  gridApi.query();
  void loadSummary();
  void itemSubTableRef.value?.refresh();
}

/** 登记收票 */
function handleRegisterInvoice(row: ErpPurchaseInApi.PurchaseIn) {
  registerInvoiceModalApi.setData(row).open();
}

/** 导出表格 */
async function handleExport() {
  const formValues = await gridApi.formApi.getValues();
  const data = await exportPurchaseIn({
    ...formValues,
    ...buildStageParams(),
  });
  downloadFileFromBlobPart({ fileName: '采购入库.xls', source: data });
}

/** 查看采购入库详情（半宽右侧抽屉） */
function handleDetail(row: ErpPurchaseInApi.PurchaseIn) {
  detailDrawerApi.setData({ id: row.id }).open();
}

/** 确认入库：先弹 B 料前批结存前置校验 */
function handleApproveIn(row: ErpPurchaseInApi.PurchaseIn) {
  clearPreviousStockModalApi.setData(row).open();
}

/** 退回采购订单（删除入库单并反冲已入库账务，解锁采购订单草稿） */
async function handleReturnToOrder(row: ErpPurchaseInApi.PurchaseIn) {
  const hideLoading = message.loading({
    content: '退回采购订单中...',
    duration: 0,
  });
  try {
    await returnPurchaseInToOrder(row.id!);
    message.success(
      row.status === 20
        ? '已反冲入库并退回采购订单，可前往采购订单重新修改'
        : '已退回采购订单，可前往采购订单修改后重新确认',
    );
    handleRefresh();
  } finally {
    hideLoading();
  }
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
          const result = await getPurchaseInPage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...formValues,
            ...buildStageParams(),
          });
          const rows = result.list ?? [];
          const selectedId = selectedDoc.value?.id;
          const matched = selectedId
            ? rows.find((row) => row.id === selectedId)
            : undefined;
          const nextSelected = matched ?? rows[0];
          selectedDoc.value = nextSelected;
          void nextTick(() => {
            if (nextSelected) {
              gridApi.grid?.setCurrentRow?.(nextSelected);
            } else {
              gridApi.grid?.clearCurrentRow?.();
            }
          });
          return result;
        },
      },
    },
    rowConfig: {
      keyField: 'id',
      isHover: true,
      isCurrent: true,
    },
    toolbarConfig: {
      refresh: true,
      search: true,
    },
  } as VxeTableGridOptions<ErpPurchaseInApi.PurchaseIn>,
  gridEvents: {
    cellClick: ({
      row,
      column,
    }: {
      column?: { type?: string };
      row: ErpPurchaseInApi.PurchaseIn;
    }) => {
      if (column?.type !== 'checkbox') {
        selectedDoc.value = row;
      }
    },
    dataChange: () => {
      void loadSummary();
    },
  },
});
</script>

<template>
  <Page auto-content-height>
    <template #doc>
      <DocAlert
        title="【采购】采购订单、入库、退货"
        url="https://doc.iocoder.cn/erp/purchase/"
      />
    </template>

    <DetailDrawerComp @register-invoice="handleRegisterInvoice" />
    <RegisterInvoiceModal @success="handleRefresh" />
    <ClearPreviousStockCheckModal @success="handleRefresh" />

    <div class="flex h-full min-h-0 flex-col">
      <!-- 票税汇总卡片 -->
      <div class="mb-3 grid shrink-0 grid-cols-3 gap-3">
        <div class="rounded border border-border bg-card px-4 py-2">
          <div class="text-xs text-muted-foreground">已审核含税总额</div>
          <div class="text-lg font-semibold">
            ¥{{ erpNumberFormatter(summary.totalAmount, 2) }}
          </div>
        </div>
        <div class="rounded border border-border bg-card px-4 py-2">
          <div class="text-xs text-muted-foreground">专票可抵扣进项税</div>
          <div class="text-lg font-semibold text-green-600">
            ¥{{ erpNumberFormatter(summary.deductibleTax, 2) }}
          </div>
        </div>
        <div class="rounded border border-border bg-card px-4 py-2">
          <div class="text-xs text-muted-foreground">待收票金额</div>
          <div class="text-lg font-semibold text-orange-600">
            ¥{{ erpNumberFormatter(summary.pendingInvoiceAmount, 2) }}
          </div>
        </div>
      </div>

      <!-- 主表 + 可拖拽明细子表 -->
      <div :ref="setSplitContainer" class="flex min-h-0 flex-1 flex-col">
        <div
          class="shrink-0"
          :style="{
            height: `${masterHeight}px`,
            minHeight: '220px',
            maxHeight: 'calc(100% - 220px)',
          }"
        >
          <Grid table-title="采购入库列表">
            <template #toolbar-actions>
              <div class="ml-3 flex flex-wrap items-center gap-3">
                <Segmented
                  :options="STAGE_OPTIONS"
                  :value="activeStage"
                  size="small"
                  @change="handleStageChange"
                />
                <span class="text-xs font-normal text-muted-foreground">
                  审批后对公流转至
                  <Button
                    class="!h-auto !px-1 text-xs"
                    size="small"
                    type="link"
                    @click="goPayableHub"
                  >
                    应付管理
                  </Button>
                  ，私户垫付可转
                  <Button
                    class="!h-auto !px-1 text-xs"
                    size="small"
                    type="link"
                    @click="goReimburse"
                  >
                    报销管理
                  </Button>
                </span>
              </div>
            </template>
            <template #no="{ row }">
              <Button
                v-if="hasAccessByCodes(['erp:purchase-in:query'])"
                class="!px-0"
                size="small"
                type="link"
                @click.stop="handleDetail(row)"
              >
                {{ row.no }}
              </Button>
              <span v-else>{{ row.no }}</span>
            </template>
            <template #toolbar-tools>
              <TableAction
                :actions="[
                  {
                    label: $t('ui.actionTitle.export'),
                    type: 'primary',
                    icon: ACTION_ICON.DOWNLOAD,
                    auth: ['erp:purchase-in:export'],
                    onClick: handleExport,
                  },
                ]"
              />
            </template>
            <template #actions="{ row }">
              <TableAction
                :actions="[
                  {
                    label: '入库',
                    type: 'link',
                    icon: ACTION_ICON.AUDIT,
                    auth: ['erp:purchase-in:update-status'],
                    ifShow: () => row.status === 10,
                    onClick: handleApproveIn.bind(null, row),
                  },
                  {
                    label: '退回采购订单',
                    type: 'link',
                    danger: true,
                    auth: ['erp:purchase-in:update-status'],
                    popConfirm: {
                      title:
                        row.status === 20
                          ? `确认反冲入库单 ${row.no} 并退回采购订单重新修改吗？`
                          : `确认删除待入库单 ${row.no} 并退回采购订单修改吗？`,
                      confirm: handleReturnToOrder.bind(null, row),
                    },
                  },
                ]"
              />
            </template>
          </Grid>
        </div>

        <!-- 拖拽分隔条 -->
        <div
          class="group flex h-3 shrink-0 cursor-row-resize items-center justify-center"
          role="separator"
          aria-orientation="horizontal"
          title="拖动调整主表高度"
          @pointerdown="handleDividerPointerDown"
        >
          <span
            class="h-1 w-16 rounded-full bg-muted transition-colors group-hover:bg-primary"
          ></span>
        </div>

        <!-- 明细子表 -->
        <div class="flex min-h-0 flex-1 flex-col overflow-hidden">
          <ItemSubTable ref="itemSubTableRef" :doc="selectedDoc" />
        </div>
      </div>
    </div>
  </Page>
</template>
