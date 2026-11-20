<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { useAccess } from '@vben/access';
import { Page, useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  deleteReimburse,
  getReimbursePage,
  voidReimburse,
} from '#/api/erp/construction/finance';
import { $t } from '#/locales';

import { REIMBURSE_STATUS } from '../constants';
import PaymentForm from '../payment/modules/payment-form.vue';
import { useGridColumns, useGridFormSchema } from './data';
import ApproveForm from './modules/approve-form.vue';
import Detail from './modules/detail.vue';
import Form from './modules/form.vue';

const props = withDefaults(
  defineProps<{
    defaultPayWithSalary?: boolean;
    expenseCategory?: string;
    title?: string;
  }>(),
  {
    title: '报销单',
    expenseCategory: undefined,
    defaultPayWithSalary: false,
  },
);

const { hasAccessByCodes } = useAccess();

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: Form,
  destroyOnClose: true,
});

const [ApproveModal, approveModalApi] = useVbenModal({
  connectedComponent: ApproveForm,
  destroyOnClose: true,
});

const [DetailModal, detailModalApi] = useVbenModal({
  connectedComponent: Detail,
  destroyOnClose: true,
});

const [PaymentFormModal, paymentFormModalApi] = useVbenModal({
  connectedComponent: PaymentForm,
  destroyOnClose: true,
});

/** 刷新表格 */
function handleRefresh() {
  gridApi.query();
}

/** 新增报销单 */
function handleCreate() {
  formModalApi
    .setData({
      fixedExpenseCategory: props.expenseCategory,
      defaultPayWithSalary: props.defaultPayWithSalary,
    })
    .open();
}

/** 编辑报销单 */
function handleEdit(row: ErpConstructionFinanceApi.Reimburse) {
  formModalApi
    .setData({
      id: row.id,
      fixedExpenseCategory: props.expenseCategory,
    })
    .open();
}

/** 查看详情 */
function handleDetail(row: ErpConstructionFinanceApi.Reimburse) {
  detailModalApi.setData(row).open();
}

/** 审批 */
function handleApprove(row: ErpConstructionFinanceApi.Reimburse) {
  approveModalApi.setData(row).open();
}

/** 删除报销单 */
async function handleDelete(row: ErpConstructionFinanceApi.Reimburse) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.no]),
    duration: 0,
  });
  try {
    await deleteReimburse(row.id as number);
    message.success($t('ui.actionMessage.deleteSuccess', [row.no]));
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 作废报销单 */
async function handleVoid(row: ErpConstructionFinanceApi.Reimburse) {
  const hideLoading = message.loading({ content: '作废中...', duration: 0 });
  try {
    await voidReimburse(row.id as number);
    message.success('作废成功');
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 可付金额 = 审批金额 - 冲借支金额 - 已付金额 */
function getPayableAmount(row: ErpConstructionFinanceApi.Reimburse) {
  return Math.max(
    Number(row.approvedAmount ?? 0) -
      Number(row.loanOffsetAmount ?? 0) -
      Number(row.paidAmount ?? 0),
    0,
  );
}

/** 报销付款（一步创建并过账） */
function handlePay(row: ErpConstructionFinanceApi.Reimburse) {
  // hasAccessByCodes 是 any-of 语义，一步付款必须分别校验创建与过账
  if (
    !hasAccessByCodes(['erp:payment:create']) ||
    !hasAccessByCodes(['erp:payment:post'])
  ) {
    message.warning('付款需要权限 erp:payment:create 和 erp:payment:post');
    return;
  }
  const amount = getPayableAmount(row);
  if (amount <= 0) {
    message.warning('该报销单无可付金额');
    return;
  }
  paymentFormModalApi
    .setData({
      title: '创建报销付款单',
      successMessage: '付款成功',
      postImmediately: true,
      preset: {
        paymentType: 'REIMBURSE',
        payeeType: row.applicantType,
        payeeId: row.applicantType === 'OTHER' ? undefined : row.applicantId,
        projectId: row.projectId,
        remark: `报销单 ${row.no}`,
        items: [
          {
            bizType: 'REIMBURSE',
            bizId: row.id as number,
            amount,
          },
        ],
      },
    })
    .open();
}

/** 是否允许作废：已审批/审批即结清，且未发生任何付款或工资归集 */
function canVoid(row: ErpConstructionFinanceApi.Reimburse) {
  if (
    row.status !== REIMBURSE_STATUS.APPROVED &&
    row.status !== REIMBURSE_STATUS.PAID
  ) {
    return false;
  }
  return Number(row.paidAmount ?? 0) === 0 && !row.paymentId && !row.payrollId;
}

const [Grid, gridApi] = useVbenVxeGrid({
  formOptions: {
    schema: useGridFormSchema({
      fixedExpenseCategory: props.expenseCategory,
    }),
  },
  gridOptions: {
    columns: useGridColumns(),
    height: 'auto',
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          return await getReimbursePage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...formValues,
            ...(props.expenseCategory
              ? { expenseCategory: props.expenseCategory }
              : {}),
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
  } as VxeTableGridOptions<ErpConstructionFinanceApi.Reimburse>,
});
</script>

<template>
  <Page auto-content-height>
    <FormModal @success="handleRefresh" />
    <ApproveModal @success="handleRefresh" />
    <DetailModal />
    <PaymentFormModal @success="handleRefresh" />
    <Grid :table-title="title">
      <template #toolbar-tools>
        <TableAction
          :actions="[
            {
              label: $t('ui.actionTitle.create', [title]),
              type: 'primary',
              icon: ACTION_ICON.ADD,
              auth: ['erp:reimburse:create'],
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
              auth: ['erp:reimburse:query'],
              onClick: handleDetail.bind(null, row),
            },
            {
              label: $t('common.edit'),
              type: 'link',
              icon: ACTION_ICON.EDIT,
              auth: ['erp:reimburse:update'],
              ifShow: () => row.status === REIMBURSE_STATUS.DRAFT,
              onClick: handleEdit.bind(null, row),
            },
            {
              label: '审批',
              type: 'link',
              icon: ACTION_ICON.AUDIT,
              auth: ['erp:reimburse:approve'],
              ifShow: () => row.status === REIMBURSE_STATUS.DRAFT,
              onClick: handleApprove.bind(null, row),
            },
            {
              label: '付款',
              type: 'link',
              auth: ['erp:reimburse:pay'],
              ifShow: () =>
                row.status === REIMBURSE_STATUS.APPROVED &&
                !row.payWithSalary &&
                getPayableAmount(row) > 0,
              onClick: handlePay.bind(null, row),
            },
            {
              label: '作废',
              type: 'link',
              danger: true,
              icon: ACTION_ICON.CLOSE,
              auth: ['erp:reimburse:approve'],
              ifShow: () => canVoid(row),
              popConfirm: {
                title: `确认要作废报销单 ${row.no} 吗？`,
                confirm: handleVoid.bind(null, row),
              },
            },
            {
              label: $t('common.delete'),
              type: 'link',
              danger: true,
              icon: ACTION_ICON.DELETE,
              auth: ['erp:reimburse:delete'],
              ifShow: () => row.status === REIMBURSE_STATUS.DRAFT,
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
