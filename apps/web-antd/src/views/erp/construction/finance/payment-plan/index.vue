<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { Page, useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  deletePaymentPlan,
  generatePaymentPlanReceivable,
  getPaymentPlanPage,
} from '#/api/erp/construction/owner-finance';
import { $t } from '#/locales';

import {
  formatMoney,
  PAYMENT_PLAN_STATUS,
  toDateString,
} from '../owner-constants';
import { useGridColumns, useGridFormSchema } from './data';
import Detail from './modules/detail.vue';
import Form from './modules/form.vue';

/** 付款计划 */
defineOptions({ name: 'ErpConstructionFinancePaymentPlan' });

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: Form,
  destroyOnClose: true,
});

const [DetailModal, detailModalApi] = useVbenModal({
  connectedComponent: Detail,
  destroyOnClose: true,
});

/** 刷新表格 */
function handleRefresh() {
  gridApi.query();
}

/** 新增付款计划 */
function handleCreate() {
  formModalApi.setData({}).open();
}

/** 编辑付款计划（仅未执行） */
function handleEdit(row: ErpConstructionOwnerFinanceApi.PaymentPlan) {
  formModalApi.setData({ id: row.id }).open();
}

/** 查看详情 */
function handleDetail(row: ErpConstructionOwnerFinanceApi.PaymentPlan) {
  detailModalApi.setData(row).open();
}

/** 删除付款计划（仅未执行） */
async function handleDelete(row: ErpConstructionOwnerFinanceApi.PaymentPlan) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.no]),
    duration: 0,
  });
  try {
    await deletePaymentPlan(row.id as number);
    message.success($t('ui.actionMessage.deleteSuccess', [row.no]));
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 按计划生成应收 */
async function handleGenerate(row: ErpConstructionOwnerFinanceApi.PaymentPlan) {
  const hideLoading = message.loading({
    content: '生成应收中...',
    duration: 0,
  });
  try {
    await generatePaymentPlanReceivable(row.id as number);
    message.success('已生成应收');
    handleRefresh();
  } finally {
    hideLoading();
  }
}

function generateConfirmTitle(row: ErpConstructionOwnerFinanceApi.PaymentPlan) {
  return `确认按金额 ${formatMoney(row.amount)}、到期日 ${
    toDateString(row.dueDate) ?? '-'
  } 生成应收吗？`;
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
          return await getPaymentPlanPage({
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
  } as VxeTableGridOptions<ErpConstructionOwnerFinanceApi.PaymentPlan>,
});
</script>

<template>
  <Page auto-content-height>
    <FormModal @success="handleRefresh" />
    <DetailModal />
    <Grid table-title="付款计划">
      <template #toolbar-tools>
        <TableAction
          :actions="[
            {
              label: $t('ui.actionTitle.create', ['付款计划']),
              type: 'primary',
              icon: ACTION_ICON.ADD,
              auth: ['erp:payment-plan:create'],
              onClick: handleCreate,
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
              auth: ['erp:payment-plan:query'],
              onClick: handleDetail.bind(null, row),
            },
            {
              label: $t('common.edit'),
              type: 'link',
              icon: ACTION_ICON.EDIT,
              auth: ['erp:payment-plan:update'],
              ifShow: () => row.status === PAYMENT_PLAN_STATUS.PENDING,
              onClick: handleEdit.bind(null, row),
            },
            {
              label: $t('common.delete'),
              type: 'link',
              danger: true,
              icon: ACTION_ICON.DELETE,
              auth: ['erp:payment-plan:delete'],
              ifShow: () => row.status === PAYMENT_PLAN_STATUS.PENDING,
              popConfirm: {
                title: $t('ui.actionMessage.deleteConfirm', [row.no]),
                confirm: handleDelete.bind(null, row),
              },
            },
            {
              label: '生成应收',
              type: 'link',
              icon: ACTION_ICON.ADD,
              auth: ['erp:payment-plan:generate'],
              ifShow: () => row.status === PAYMENT_PLAN_STATUS.PENDING,
              popConfirm: {
                title: generateConfirmTitle(row),
                confirm: handleGenerate.bind(null, row),
              },
            },
          ]"
        />
      </template>
    </Grid>
  </Page>
</template>
