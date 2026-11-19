<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { Page, useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  confirmReconciliation,
  deleteReconciliation,
  generateReconciliation,
  getReconciliationPage,
  voidReconciliation,
} from '#/api/erp/construction/owner-finance';
import { $t } from '#/locales';

import { RECONCILIATION_STATUS } from '../owner-constants';
import { useGridColumns, useGridFormSchema } from './data';
import Detail from './modules/detail.vue';
import Form from './modules/form.vue';

/** 甲方对账 */
defineOptions({ name: 'ErpConstructionFinanceReconciliation' });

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

/** 新增对账单 */
function handleCreate() {
  formModalApi.setData({}).open();
}

/** 编辑对账单（仅草稿） */
function handleEdit(row: ErpConstructionOwnerFinanceApi.Reconciliation) {
  formModalApi.setData({ id: row.id }).open();
}

/** 查看详情 */
function handleDetail(row: ErpConstructionOwnerFinanceApi.Reconciliation) {
  detailModalApi.setData(row).open();
}

/** 删除对账单（仅草稿） */
async function handleDelete(
  row: ErpConstructionOwnerFinanceApi.Reconciliation,
) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.no]),
    duration: 0,
  });
  try {
    await deleteReconciliation(row.id as number);
    message.success($t('ui.actionMessage.deleteSuccess', [row.no]));
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 生成/重算明细（仅草稿） */
async function handleGenerate(
  row: ErpConstructionOwnerFinanceApi.Reconciliation,
) {
  const hideLoading = message.loading({
    content: '生成明细中...',
    duration: 0,
  });
  try {
    await generateReconciliation(row.id as number);
    message.success('明细已生成/重算');
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 确认对账单 */
async function handleConfirm(
  row: ErpConstructionOwnerFinanceApi.Reconciliation,
) {
  if (!canConfirm(row)) {
    message.warning('差异非 0 时请先编辑对账单填写差异备注');
    return;
  }
  const hideLoading = message.loading({ content: '确认中...', duration: 0 });
  try {
    await confirmReconciliation({
      id: row.id as number,
      comment: row.remark,
    });
    message.success('对账已确认');
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 作废对账单（仅草稿） */
async function handleVoid(row: ErpConstructionOwnerFinanceApi.Reconciliation) {
  const hideLoading = message.loading({ content: '作废中...', duration: 0 });
  try {
    await voidReconciliation(row.id as number);
    message.success('作废成功');
    handleRefresh();
  } finally {
    hideLoading();
  }
}

function canConfirm(row: ErpConstructionOwnerFinanceApi.Reconciliation) {
  if (row.status !== RECONCILIATION_STATUS.DRAFT) {
    return false;
  }
  return (
    Number(row.differenceAmount ?? 0) === 0 || !!String(row.remark ?? '').trim()
  );
}

function confirmDisabledTip(
  row: ErpConstructionOwnerFinanceApi.Reconciliation,
) {
  return Number(row.differenceAmount ?? 0) === 0 ||
    String(row.remark ?? '').trim()
    ? undefined
    : '差异非 0，请先编辑填写备注';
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
          return await getReconciliationPage({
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
  } as VxeTableGridOptions<ErpConstructionOwnerFinanceApi.Reconciliation>,
});
</script>

<template>
  <Page auto-content-height>
    <FormModal @success="handleRefresh" />
    <DetailModal @success="handleRefresh" />
    <Grid table-title="甲方对账">
      <template #toolbar-tools>
        <TableAction
          :actions="[
            {
              label: $t('ui.actionTitle.create', ['对账单']),
              type: 'primary',
              icon: ACTION_ICON.ADD,
              auth: ['erp:reconciliation:create'],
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
              auth: ['erp:reconciliation:query'],
              onClick: handleDetail.bind(null, row),
            },
            {
              label: $t('common.edit'),
              type: 'link',
              icon: ACTION_ICON.EDIT,
              auth: ['erp:reconciliation:update'],
              ifShow: () => row.status === RECONCILIATION_STATUS.DRAFT,
              onClick: handleEdit.bind(null, row),
            },
            {
              label: $t('common.delete'),
              type: 'link',
              danger: true,
              icon: ACTION_ICON.DELETE,
              auth: ['erp:reconciliation:delete'],
              ifShow: () => row.status === RECONCILIATION_STATUS.DRAFT,
              popConfirm: {
                title: $t('ui.actionMessage.deleteConfirm', [row.no]),
                confirm: handleDelete.bind(null, row),
              },
            },
            {
              label: '生成明细',
              type: 'link',
              icon: ACTION_ICON.REFRESH,
              auth: ['erp:reconciliation:update'],
              ifShow: () => row.status === RECONCILIATION_STATUS.DRAFT,
              popConfirm: {
                title: '确认要重新生成期初与明细吗？已有草稿明细将被替换。',
                confirm: handleGenerate.bind(null, row),
              },
            },
            {
              label: '确认',
              type: 'link',
              icon: ACTION_ICON.AUDIT,
              auth: ['erp:reconciliation:confirm'],
              ifShow: () => row.status === RECONCILIATION_STATUS.DRAFT,
              disabled: !canConfirm(row),
              tooltip: confirmDisabledTip(row),
              popConfirm: {
                title: `确认要对账 ${row.no} 进行确认吗？确认后不可修改。`,
                confirm: handleConfirm.bind(null, row),
              },
            },
            {
              label: '作废',
              type: 'link',
              danger: true,
              icon: ACTION_ICON.CLOSE,
              auth: ['erp:reconciliation:void'],
              ifShow: () => row.status === RECONCILIATION_STATUS.DRAFT,
              popConfirm: {
                title: `确认要作废对账单 ${row.no} 吗？`,
                confirm: handleVoid.bind(null, row),
              },
            },
          ]"
        />
      </template>
    </Grid>
  </Page>
</template>
