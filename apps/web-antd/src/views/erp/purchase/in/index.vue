<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpPurchaseInApi } from '#/api/erp/purchase/in';

import { ref } from 'vue';

import { DocAlert, Page, useVbenModal } from '@vben/common-ui';
import {
  downloadFileFromBlobPart,
  erpNumberFormatter,
  isEmpty,
} from '@vben/utils';

import { message } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  deletePurchaseIn,
  exportPurchaseIn,
  getPurchaseInPage,
  getPurchaseInSummary,
  updatePurchaseInStatus,
} from '#/api/erp/purchase/in';
import { $t } from '#/locales';

import { useGridColumns, useGridFormSchema } from './data';
import ClearPreviousStockModal from './modules/clear-previous-stock-modal.vue';
import Form from './modules/form.vue';
import RegisterInvoiceForm from './modules/register-invoice-modal.vue';

/** ERP 采购入库列表 */
defineOptions({ name: 'ErpPurchaseIn' });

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

/** 刷新表格 */
function handleRefresh() {
  gridApi.query();
  void loadSummary();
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

/** 新增采购入库 */
function handleCreate() {
  formModalApi.setData({ formType: 'create' }).open();
}

/** 编辑采购入库 */
function handleEdit(row: ErpPurchaseInApi.PurchaseIn) {
  formModalApi.setData({ formType: 'edit', id: row.id }).open();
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
    content: `反审批中...`,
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

/** 查看详情 */
function handleDetail(row: ErpPurchaseInApi.PurchaseIn) {
  formModalApi.setData({ formType: 'detail', id: row.id }).open();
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
          return await getPurchaseInPage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...formValues,
          });
        },
      },
    },
    rowConfig: {
      keyField: 'id',
      isHover: true,
    },
    toolbarConfig: {
      refresh: true,
      search: true,
    },
  } as VxeTableGridOptions<ErpPurchaseInApi.PurchaseIn>,
  gridEvents: {
    checkboxAll: handleRowCheckboxChange,
    checkboxChange: handleRowCheckboxChange,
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
    <div class="mb-3 grid grid-cols-3 gap-3">
      <div class="rounded border border-border bg-card px-4 py-2">
        <div class="text-muted-foreground text-xs">已审核含税总额</div>
        <div class="text-lg font-semibold">
          ¥{{ erpNumberFormatter(summary.totalAmount, 2) }}
        </div>
      </div>
      <div class="rounded border border-border bg-card px-4 py-2">
        <div class="text-muted-foreground text-xs">专票可抵扣进项税</div>
        <div class="text-lg font-semibold text-green-600">
          ¥{{ erpNumberFormatter(summary.deductibleTax, 2) }}
        </div>
      </div>
      <div class="rounded border border-border bg-card px-4 py-2">
        <div class="text-muted-foreground text-xs">待收票金额</div>
        <div class="text-lg font-semibold text-orange-600">
          ¥{{ erpNumberFormatter(summary.pendingInvoiceAmount, 2) }}
        </div>
      </div>
    </div>
    <Grid table-title="采购入库列表">
      <template #toolbar-tools>
        <TableAction
          :actions="[
            {
              label: $t('ui.actionTitle.create', ['采购入库']),
              type: 'primary',
              icon: ACTION_ICON.ADD,
              auth: ['erp:purchase-in:create'],
              onClick: handleCreate,
            },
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
                title: `是否删除所选中数据？`,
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
              label: $t('common.detail'),
              type: 'link',
              icon: ACTION_ICON.VIEW,
              auth: ['erp:purchase-in:query'],
              onClick: handleDetail.bind(null, row),
            },
            {
              label: $t('common.edit'),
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
              popConfirm: {
                title: $t('ui.actionMessage.deleteConfirm', [row.no]),
                confirm: handleDelete.bind(null, [row.id!]),
              },
            },
          ]"
        />
      </template>
    </Grid>
  </Page>
</template>
