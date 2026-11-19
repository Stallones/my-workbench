<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { Page, useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  deleteReceivable,
  getReceivablePage,
  voidReceivable,
} from '#/api/erp/construction/owner-finance';
import { $t } from '#/locales';

import {
  isManualReceivableSource,
  RECEIVABLE_STATUS,
} from '../owner-constants';
import { useGridColumns, useGridFormSchema } from './data';
import Detail from './modules/detail.vue';
import Form from './modules/form.vue';

/** 应收台账 */
defineOptions({ name: 'ErpConstructionFinanceReceivable' });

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

/** 新增应收（手工来源） */
function handleCreate() {
  formModalApi.setData({}).open();
}

/** 编辑应收（手工来源） */
function handleEdit(row: ErpConstructionOwnerFinanceApi.Receivable) {
  formModalApi.setData({ id: row.id }).open();
}

/** 查看详情 */
function handleDetail(row: ErpConstructionOwnerFinanceApi.Receivable) {
  detailModalApi.setData(row).open();
}

/** 删除应收 */
async function handleDelete(row: ErpConstructionOwnerFinanceApi.Receivable) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.no]),
    duration: 0,
  });
  try {
    await deleteReceivable(row.id as number);
    message.success($t('ui.actionMessage.deleteSuccess', [row.no]));
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 作废应收 */
async function handleVoid(row: ErpConstructionOwnerFinanceApi.Receivable) {
  const hideLoading = message.loading({ content: '作废中...', duration: 0 });
  try {
    await voidReceivable(row.id as number);
    message.success('作废成功');
    handleRefresh();
  } finally {
    hideLoading();
  }
}

function isAutoSource(row: ErpConstructionOwnerFinanceApi.Receivable) {
  return !isManualReceivableSource(row.sourceType);
}

function canDelete(row: ErpConstructionOwnerFinanceApi.Receivable) {
  return (
    !isAutoSource(row) &&
    row.status === RECEIVABLE_STATUS.PENDING &&
    Number(row.receivedAmount ?? 0) === 0
  );
}

function canVoid(row: ErpConstructionOwnerFinanceApi.Receivable) {
  return !isAutoSource(row) && Number(row.receivedAmount ?? 0) === 0;
}

function deleteDisabledTip(row: ErpConstructionOwnerFinanceApi.Receivable) {
  if (isAutoSource(row)) {
    return '自动来源应收，请作废源单';
  }
  if (Number(row.receivedAmount ?? 0) > 0) {
    return '已有收款，不能删除';
  }
  return row.status === RECEIVABLE_STATUS.PENDING
    ? undefined
    : '当前状态不能删除';
}

function voidDisabledTip(row: ErpConstructionOwnerFinanceApi.Receivable) {
  if (isAutoSource(row)) {
    return '自动来源应收，请作废源单';
  }
  return Number(row.receivedAmount ?? 0) > 0 ? '已有收款，不能作废' : undefined;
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
          return await getReceivablePage({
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
  } as VxeTableGridOptions<ErpConstructionOwnerFinanceApi.Receivable>,
});
</script>

<template>
  <Page auto-content-height>
    <FormModal @success="handleRefresh" />
    <DetailModal />
    <Grid table-title="应收台账">
      <template #toolbar-tools>
        <TableAction
          :actions="[
            {
              label: $t('ui.actionTitle.create', ['应收']),
              type: 'primary',
              icon: ACTION_ICON.ADD,
              auth: ['erp:receivable:create'],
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
              auth: ['erp:receivable:query'],
              onClick: handleDetail.bind(null, row),
            },
            {
              label: $t('common.edit'),
              type: 'link',
              icon: ACTION_ICON.EDIT,
              auth: ['erp:receivable:update'],
              ifShow: () => row.status !== RECEIVABLE_STATUS.VOIDED,
              disabled: isAutoSource(row),
              tooltip: isAutoSource(row)
                ? '自动来源应收，请作废源单'
                : undefined,
              onClick: handleEdit.bind(null, row),
            },
            {
              label: $t('common.delete'),
              type: 'link',
              danger: true,
              icon: ACTION_ICON.DELETE,
              auth: ['erp:receivable:delete'],
              ifShow: () => row.status !== RECEIVABLE_STATUS.VOIDED,
              disabled: !canDelete(row),
              tooltip: deleteDisabledTip(row),
              popConfirm: {
                title: $t('ui.actionMessage.deleteConfirm', [row.no]),
                confirm: handleDelete.bind(null, row),
              },
            },
            {
              label: '作废',
              type: 'link',
              danger: true,
              icon: ACTION_ICON.CLOSE,
              auth: ['erp:receivable:void'],
              ifShow: () => row.status !== RECEIVABLE_STATUS.VOIDED,
              disabled: !canVoid(row),
              tooltip: voidDisabledTip(row),
              popConfirm: {
                title: `确认要作废应收 ${row.no} 吗？`,
                confirm: handleVoid.bind(null, row),
              },
            },
          ]"
        />
      </template>
    </Grid>
  </Page>
</template>
