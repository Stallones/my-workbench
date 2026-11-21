<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { useAccess } from '@vben/access';
import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  approvePayment,
  deletePayment,
  getPaymentPage,
  postPayment,
  voidPayment,
} from '#/api/erp/construction/finance';
import { $t } from '#/locales';

import { PAYMENT_STATUS } from '../constants';
import { useGridColumns, useGridFormSchema } from './data';
import Detail from './modules/detail.vue';
import PaymentForm from './modules/payment-form.vue';

/** 付款单 */
defineOptions({ name: 'ErpConstructionFinancePaymentContent' });

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: PaymentForm,
  destroyOnClose: true,
});

/** 供聚合页「应付台账 → 去付款」页内调用：带入待付单据直接打开付款表单 */
defineExpose({
  openPayment(
    preset: Partial<ErpConstructionFinanceApi.PaymentSaveReq>,
    title = '发起付款（应付台账）',
  ) {
    formModalApi.setData({ title, preset }).open();
  },
});

const [DetailModal, detailModalApi] = useVbenModal({
  connectedComponent: Detail,
  destroyOnClose: true,
});

/** 刷新表格 */
function handleRefresh() {
  gridApi.query();
}

const { hasAccessByCodes } = useAccess();

/** 新增付款单：可保存草稿，也可保存即过账 */
function handleCreate(postImmediately = false) {
  if (!hasAccessByCodes(['erp:payment:create'])) {
    message.warning('新增付款单需要「付款新增」权限');
    return;
  }
  if (postImmediately && !hasAccessByCodes(['erp:payment:post'])) {
    message.warning('保存即过账需要「付款过账」权限');
    return;
  }
  formModalApi
    .setData({
      title: postImmediately ? '新增付款单（保存并过账）' : '新增付款单',
      postImmediately,
    })
    .open();
}

/** 编辑付款单 */
function handleEdit(row: ErpConstructionFinanceApi.Payment) {
  formModalApi.setData({ id: row.id, title: '编辑付款单' }).open();
}

/** 查看详情 */
function handleDetail(row: ErpConstructionFinanceApi.Payment) {
  detailModalApi.setData(row).open();
}

/** 删除付款单 */
async function handleDelete(row: ErpConstructionFinanceApi.Payment) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.no]),
    duration: 0,
  });
  try {
    await deletePayment(row.id as number);
    message.success($t('ui.actionMessage.deleteSuccess', [row.no]));
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 审批付款单 */
async function handleApprove(row: ErpConstructionFinanceApi.Payment) {
  const hideLoading = message.loading({ content: '审批中...', duration: 0 });
  try {
    await approvePayment(row.id as number);
    message.success('审批成功');
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 过账 / 失败重试 */
async function handlePost(row: ErpConstructionFinanceApi.Payment) {
  const hideLoading = message.loading({ content: '过账中...', duration: 0 });
  try {
    await postPayment(row.id as number);
    message.success('过账成功');
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 作废付款单 */
async function handleVoid(row: ErpConstructionFinanceApi.Payment) {
  const hideLoading = message.loading({ content: '作废中...', duration: 0 });
  try {
    await voidPayment(row.id as number);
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
          return await getPaymentPage({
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
  } as VxeTableGridOptions<ErpConstructionFinanceApi.Payment>,
});
</script>

<template>
  <FormModal @success="handleRefresh" />
  <DetailModal @success="handleRefresh" />
  <Grid table-title="付款单">
    <template #toolbar-tools>
      <TableAction
        :actions="[
          {
            label: $t('ui.actionTitle.create', ['付款单']),
            type: 'primary',
            icon: ACTION_ICON.ADD,
            auth: ['erp:payment:create'],
            onClick: handleCreate.bind(null, false),
          },
          {
            label: '新增并过账',
            type: 'primary',
            icon: ACTION_ICON.AUDIT,
            auth: ['erp:payment:create'],
            onClick: handleCreate.bind(null, true),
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
            auth: ['erp:payment:query'],
            onClick: handleDetail.bind(null, row),
          },
          {
            label: $t('common.edit'),
            type: 'link',
            icon: ACTION_ICON.EDIT,
            auth: ['erp:payment:update'],
            ifShow: () => row.status === PAYMENT_STATUS.DRAFT,
            onClick: handleEdit.bind(null, row),
          },
          {
            label: '审批',
            type: 'link',
            icon: ACTION_ICON.AUDIT,
            auth: ['erp:payment:approve'],
            ifShow: () => row.status === PAYMENT_STATUS.DRAFT,
            popConfirm: {
              title: `确认要审批付款单 ${row.no} 吗？`,
              confirm: handleApprove.bind(null, row),
            },
          },
          {
            label: row.status === PAYMENT_STATUS.FAILED ? '重试过账' : '过账',
            type: 'link',
            icon: ACTION_ICON.AUDIT,
            auth: ['erp:payment:post'],
            ifShow: () =>
              row.status === PAYMENT_STATUS.APPROVED ||
              row.status === PAYMENT_STATUS.FAILED,
            popConfirm: {
              title: `确认要过账付款单 ${row.no} 吗？`,
              confirm: handlePost.bind(null, row),
            },
          },
          {
            label: '作废',
            type: 'link',
            danger: true,
            icon: ACTION_ICON.CLOSE,
            auth: ['erp:payment:void'],
            ifShow: () =>
              row.status === PAYMENT_STATUS.DRAFT ||
              row.status === PAYMENT_STATUS.APPROVED,
            popConfirm: {
              title: `确认要作废付款单 ${row.no} 吗？`,
              confirm: handleVoid.bind(null, row),
            },
          },
          {
            label: $t('common.delete'),
            type: 'link',
            danger: true,
            icon: ACTION_ICON.DELETE,
            auth: ['erp:payment:delete'],
            ifShow: () => row.status === PAYMENT_STATUS.DRAFT,
            popConfirm: {
              title: $t('ui.actionMessage.deleteConfirm', [row.no]),
              confirm: handleDelete.bind(null, row),
            },
          },
        ]"
      />
    </template>
  </Grid>
</template>
