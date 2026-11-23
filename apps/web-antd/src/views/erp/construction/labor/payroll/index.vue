<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { useAccess } from '@vben/access';
import { Page, useVbenModal } from '@vben/common-ui';
import { downloadFileFromBlobPart } from '@vben/utils';

import { message } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  confirmPayroll,
  deletePayroll,
  exportPayroll,
  getPayrollPage,
  voidPayroll,
} from '#/api/erp/construction/labor';
import { $t } from '#/locales';

import PaymentForm from '../../finance/payment/modules/payment-form.vue';
import { useGridColumns, useGridFormSchema } from './data';
import Detail from './modules/detail.vue';
import GenerateForm from './modules/generate-form.vue';

/** 月工资 */
defineOptions({ name: 'ErpConstructionLaborPayroll' });

const [GenerateModal, generateModalApi] = useVbenModal({
  connectedComponent: GenerateForm,
  destroyOnClose: true,
});

const [DetailModal, detailModalApi] = useVbenModal({
  connectedComponent: Detail,
  destroyOnClose: true,
});

const [PaymentModal, paymentModalApi] = useVbenModal({
  connectedComponent: PaymentForm,
  destroyOnClose: true,
});

const { hasAccessByCodes } = useAccess();

/** 未付金额 = 实发合计 - 已付金额 */
function getRemainingAmount(row: ErpConstructionLaborApi.Payroll) {
  return Math.max(
    Number(row.totalNetAmount ?? 0) - Number(row.paidAmount ?? 0),
    0,
  );
}

/** 工资付款（一步创建并过账） */
function handlePay(row: ErpConstructionLaborApi.Payroll) {
  // hasAccessByCodes 是 any-of 语义，一步付款必须分别校验创建与过账
  if (
    !hasAccessByCodes(['erp:payment:create']) ||
    !hasAccessByCodes(['erp:payment:post'])
  ) {
    message.warning('付款需要权限 erp:payment:create 和 erp:payment:post');
    return;
  }
  const amount = getRemainingAmount(row);
  if (amount <= 0) {
    message.warning('该工资单已无可付金额');
    return;
  }
  const payeeType = row.scopeType === 'TEAM' && row.scopeId ? 'TEAM' : 'OTHER';
  paymentModalApi
    .setData({
      title: '创建工资付款单',
      successMessage: '付款成功',
      postImmediately: true,
      preset: {
        paymentType: 'SALARY',
        payeeType,
        payeeId: payeeType === 'TEAM' ? row.scopeId : undefined,
        projectId:
          row.scopeType === 'PROJECT' ? (row.scopeId as number) : undefined,
        remark: `工资单 ${row.no}`,
        items: [
          {
            bizType: 'PAYROLL',
            bizId: row.id as number,
            amount,
          },
        ],
      },
    })
    .open();
}

/** 刷新表格 */
function handleRefresh() {
  gridApi.query();
}

/** 生成工资 */
function handleGenerate() {
  generateModalApi.setData({}).open();
}

/** 导出工资单 */
async function handleExport() {
  const data = await exportPayroll(await gridApi.formApi.getValues());
  downloadFileFromBlobPart({ fileName: '工资单.xls', source: data });
}

/** 查看详情 */
function handleDetail(row: ErpConstructionLaborApi.Payroll) {
  detailModalApi.setData(row).open();
}

/** 删除工资单 */
async function handleDelete(row: ErpConstructionLaborApi.Payroll) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.no]),
    duration: 0,
  });
  try {
    await deletePayroll(row.id as number);
    message.success($t('ui.actionMessage.deleteSuccess', [row.no]));
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 确认工资单 */
async function handleConfirm(row: ErpConstructionLaborApi.Payroll) {
  const hideLoading = message.loading({
    content: '确认中...',
    duration: 0,
  });
  try {
    await confirmPayroll(row.id as number);
    message.success('确认成功');
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 作废工资单 */
async function handleVoid(row: ErpConstructionLaborApi.Payroll) {
  const hideLoading = message.loading({
    content: '作废中...',
    duration: 0,
  });
  try {
    await voidPayroll(row.id as number);
    message.success('作废成功');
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
          return await getPayrollPage({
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
  } as VxeTableGridOptions<ErpConstructionLaborApi.Payroll>,
});
</script>

<template>
  <Page auto-content-height>
    <GenerateModal @success="handleRefresh" />
    <DetailModal @success="handleRefresh" />
    <PaymentModal @success="handleRefresh" />
    <div class="mb-3 shrink-0 rounded-md bg-muted/40 px-3 py-2 text-xs text-muted-foreground">
      记工确认后会自动并入「当月 × 项目」草稿工资单；「补录同步」仅用于历史记工或手工补录，正常月份无需手动生成。
    </div>
    <Grid table-title="工资单">
      <template #toolbar-tools>
        <TableAction
          :actions="[
            {
              label: '补录同步',
              icon: ACTION_ICON.ADD,
              auth: ['erp:payroll:create'],
              onClick: handleGenerate,
            },
            {
              label: $t('ui.actionTitle.export'),
              type: 'primary',
              icon: ACTION_ICON.DOWNLOAD,
              auth: ['erp:payroll:export'],
              onClick: handleExport,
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
              auth: ['erp:payroll:query'],
              onClick: handleDetail.bind(null, row),
            },
            {
              label: '确认',
              type: 'link',
              icon: ACTION_ICON.AUDIT,
              auth: ['erp:payroll:confirm'],
              ifShow: () => row.status === 0,
              popConfirm: {
                title: `确认要确认工资单 ${row.no} 吗？`,
                confirm: handleConfirm.bind(null, row),
              },
            },
            {
              label: '付款',
              type: 'link',
              auth: ['erp:payroll:pay'],
              ifShow: () => row.status === 10 && getRemainingAmount(row) > 0,
              onClick: handlePay.bind(null, row),
            },
            {
              label: '作废',
              type: 'link',
              danger: true,
              icon: ACTION_ICON.CLOSE,
              auth: ['erp:payroll:confirm'],
              ifShow: () =>
                row.status === 10 && Number(row.paidAmount ?? 0) === 0,
              popConfirm: {
                title: `确认要作废工资单 ${row.no} 吗？`,
                confirm: handleVoid.bind(null, row),
              },
            },
            {
              label: $t('common.delete'),
              type: 'link',
              danger: true,
              icon: ACTION_ICON.DELETE,
              auth: ['erp:payroll:delete'],
              ifShow: () => row.status === 0,
              popConfirm: {
                title: $t('ui.actionMessage.deleteConfirm', [row.no]),
                confirm: handleDelete.bind(null, row),
              },
            },
          ]"
        />
      </template>
    </Grid>
  </Page>
</template>
