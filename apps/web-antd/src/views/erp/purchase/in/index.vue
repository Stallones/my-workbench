<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpPurchaseInApi } from '#/api/erp/purchase/in';

import { nextTick, ref } from 'vue';

import { useAccess } from '@vben/access';
import { DocAlert, Page, useVbenModal } from '@vben/common-ui';
import {
  downloadFileFromBlobPart,
  erpNumberFormatter,
  isEmpty,
} from '@vben/utils';

import { Button, message } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  deletePurchaseIn,
  exportPurchaseIn,
  getPurchaseInPage,
  getPurchaseInSummary,
  updatePurchaseInStatus,
} from '#/api/erp/purchase/in';
import { $t } from '#/locales';
import { useResizablePane } from '#/views/erp/construction/shared/use-resizable-pane';

import { useGridColumns, useGridFormSchema } from './data';
import ClearPreviousStockModal from './modules/clear-previous-stock-modal.vue';
import Form from './modules/form.vue';
import ItemSubTable from './modules/item-sub-table.vue';
import RegisterInvoiceForm from './modules/register-invoice-modal.vue';

/** ERP 采购入库列表（1:1 关联采购订单，主表 + 可拖拽入库明细子表） */
defineOptions({ name: 'ErpPurchaseIn' });

const { hasAccessByCodes } = useAccess();
const selectedDoc = ref<ErpPurchaseInApi.PurchaseIn>();
const itemSubTableRef = ref<InstanceType<typeof ItemSubTable>>();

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

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: Form,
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
    const result = await getPurchaseInSummary(
      (await gridApi.formApi.getValues()) as Record<string, any>,
    );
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
  const data = await exportPurchaseIn(await gridApi.formApi.getValues());
  downloadFileFromBlobPart({ fileName: '采购入库.xls', source: data });
}

/** 核验编辑草稿入库单 */
function handleEdit(row: ErpPurchaseInApi.PurchaseIn) {
  formModalApi.setData({ formType: 'edit', id: row.id }).open();
}

/** 查看采购入库详情 */
function handleDetail(row: ErpPurchaseInApi.PurchaseIn) {
  formModalApi.setData({ formType: 'detail', id: row.id }).open();
}

/** 删除采购入库 */
async function handleDelete(ids: number[]) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting'),
    duration: 0,
  });
  try {
    await deletePurchaseIn(ids);
    message.success($t('ui.actionMessage.deleteSuccess'));
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 审批/反审批操作：审批先弹 B 料前批结存前置校验；反审批直接执行 */
async function handleUpdateStatus(
  row: ErpPurchaseInApi.PurchaseIn,
  status: number,
) {
  if (status === 20) {
    clearPreviousStockModalApi.setData(row).open();
    return;
  }
  const hideLoading = message.loading({
    content: '反审批中...',
    duration: 0,
  });
  try {
    await updatePurchaseInStatus(row.id!, status);
    message.success('反审批成功');
    handleRefresh();
  } finally {
    hideLoading();
  }
}

const checkedIds = ref<number[]>([]);
function handleRowCheckboxChange({
  records,
}: {
  records: ErpPurchaseInApi.PurchaseIn[];
}) {
  checkedIds.value = records.map((item) => item.id!);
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
    checkboxAll: handleRowCheckboxChange,
    checkboxChange: handleRowCheckboxChange,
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

    <FormModal @success="handleRefresh" />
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
                  {
                    label: '批量删除',
                    type: 'primary',
                    danger: true,
                    disabled: isEmpty(checkedIds),
                    icon: ACTION_ICON.DELETE,
                    auth: ['erp:purchase-in:delete'],
                    popConfirm: {
                      title: '是否删除所选中数据？',
                      confirm: handleDelete.bind(null, checkedIds),
                    },
                  },
                ]"
              />
            </template>
            <template #actions="{ row }">
              <TableAction
                :actions="[
                  {
                    label: '核验编辑',
                    type: 'link',
                    icon: ACTION_ICON.EDIT,
                    auth: ['erp:purchase-in:update'],
                    ifShow: () => row.status !== 20,
                    onClick: handleEdit.bind(null, row),
                  },
                  {
                    label: row.status === 10 ? '审批' : '反审批',
                    type: 'link',
                    icon: ACTION_ICON.AUDIT,
                    auth: ['erp:purchase-in:update-status'],
                    ...(row.status === 10
                      ? {
                          onClick: handleUpdateStatus.bind(null, row, 20),
                        }
                      : {
                          popConfirm: {
                            title: `确认反审批${row.no}吗？`,
                            confirm: handleUpdateStatus.bind(null, row, 10),
                          },
                        }),
                  },
                  {
                    label: '登记收票',
                    type: 'link',
                    auth: ['erp:purchase-in:register-invoice'],
                    ifShow: () => row.status === 20,
                    onClick: handleRegisterInvoice.bind(null, row),
                  },
                  {
                    label: $t('common.delete'),
                    type: 'link',
                    danger: true,
                    icon: ACTION_ICON.DELETE,
                    auth: ['erp:purchase-in:delete'],
                    ifShow: () => row.status !== 20,
                    popConfirm: {
                      title: $t('ui.actionMessage.deleteConfirm', [row.no]),
                      confirm: handleDelete.bind(null, [row.id!]),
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
          <ItemSubTable
            ref="itemSubTableRef"
            :doc="selectedDoc"
            @edit="handleEdit"
            @register-invoice="handleRegisterInvoice"
          />
        </div>
      </div>
    </div>
  </Page>
</template>
