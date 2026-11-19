<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { useAccess } from '@vben/access';
import { Page, useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import { deleteLoan, getLoanPage } from '#/api/erp/construction/labor';
import { $t } from '#/locales';

import PaymentForm from '../../finance/payment/modules/payment-form.vue';
import { useGridColumns, useGridFormSchema } from './data';
import Form from './modules/form.vue';

/** 借支台账 */
defineOptions({ name: 'ErpConstructionLaborLoan' });

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: Form,
  destroyOnClose: true,
});

const [PaymentModal, paymentModalApi] = useVbenModal({
  connectedComponent: PaymentForm,
  destroyOnClose: true,
});

const { hasAccessByCodes } = useAccess();

/** 刷新表格 */
function handleRefresh() {
  gridApi.query();
}

/** 创建借支 */
function handleCreate() {
  formModalApi.setData(null).open();
}

/** 编辑借支 */
function handleEdit(row: ErpConstructionLaborApi.Loan) {
  formModalApi.setData(row).open();
}

/** 删除借支 */
async function handleDelete(row: ErpConstructionLaborApi.Loan) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.no]),
    duration: 0,
  });
  try {
    await deleteLoan(row.id as number);
    message.success($t('ui.actionMessage.deleteSuccess', [row.no]));
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 放款：创建付款草稿（过账后借支才变为已放款） */
function handlePay(row: ErpConstructionLaborApi.Loan) {
  if (!hasAccessByCodes(['erp:payment:create'])) {
    message.warning('创建付款单需要权限 erp:payment:create');
    return;
  }
  if (!row.id) {
    return;
  }
  const payeeType = ['EMPLOYEE', 'TEAM', 'WORKER'].includes(row.borrowerType)
    ? row.borrowerType
    : 'OTHER';
  paymentModalApi
    .setData({
      title: '创建借支放款单',
      successMessage: '已创建付款草稿，请到付款单审批/过账',
      preset: {
        paymentType: 'LOAN',
        payeeType,
        payeeId:
          payeeType === 'OTHER' ? undefined : (row.borrowerId ?? undefined),
        projectId: row.projectId,
        remark: `借支单 ${row.no}`,
        items: [
          {
            bizType: 'LOAN',
            bizId: row.id,
            amount: row.amount,
          },
        ],
      },
    })
    .open();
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
          return await getLoanPage({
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
  } as VxeTableGridOptions<ErpConstructionLaborApi.Loan>,
});
</script>

<template>
  <Page auto-content-height>
    <FormModal @success="handleRefresh" />
    <PaymentModal @success="handleRefresh" />
    <Grid table-title="借支台账">
      <template #toolbar-tools>
        <TableAction
          :actions="[
            {
              label: $t('ui.actionTitle.create', ['借支']),
              type: 'primary',
              icon: ACTION_ICON.ADD,
              auth: ['erp:loan:create'],
              onClick: handleCreate,
            },
          ]"
        />
      </template>
      <template #actions="{ row }">
        <TableAction
          :actions="[
            {
              label: $t('common.edit'),
              type: 'link',
              icon: ACTION_ICON.EDIT,
              auth: ['erp:loan:update'],
              ifShow: () => row.status === 0,
              onClick: handleEdit.bind(null, row),
            },
            {
              label: $t('common.delete'),
              type: 'link',
              danger: true,
              icon: ACTION_ICON.DELETE,
              auth: ['erp:loan:delete'],
              ifShow: () => row.status === 0,
              popConfirm: {
                title: $t('ui.actionMessage.deleteConfirm', [row.no]),
                confirm: handleDelete.bind(null, row),
              },
            },
            {
              label: '放款',
              type: 'link',
              icon: ACTION_ICON.AUDIT,
              auth: ['erp:loan:pay'],
              ifShow: () => row.status === 0,
              onClick: handlePay.bind(null, row),
            },
          ]"
        />
      </template>
    </Grid>
  </Page>
</template>
