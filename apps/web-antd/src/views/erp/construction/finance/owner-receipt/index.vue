<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { computed } from 'vue';

import { useAccess } from '@vben/access';
import { Page, useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  deleteOwnerReceipt,
  getOwnerReceiptPage,
  postOwnerReceipt,
  voidOwnerReceipt,
} from '#/api/erp/construction/owner-finance';
import { $t } from '#/locales';

import { OWNER_RECEIPT_STATUS } from '../owner-constants';
import { useGridColumns, useGridFormSchema } from './data';
import AllocateForm from './modules/allocate-form.vue';
import Detail from './modules/detail.vue';
import Form from './modules/form.vue';

/** 甲方收款 */
defineOptions({ name: 'ErpConstructionFinanceOwnerReceipt' });

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: Form,
  destroyOnClose: true,
});

const [AllocateModal, allocateModalApi] = useVbenModal({
  connectedComponent: AllocateForm,
  destroyOnClose: true,
});

const [DetailModal, detailModalApi] = useVbenModal({
  connectedComponent: Detail,
  destroyOnClose: true,
});

const { hasAccessByCodes } = useAccess();

/** 新增收款保存即过账，需要同时具备新增与过账权限 */
const canCreateAndPost = computed(
  () =>
    hasAccessByCodes(['erp:owner-receipt:create']) &&
    hasAccessByCodes(['erp:owner-receipt:post']),
);

/** 刷新表格 */
function handleRefresh() {
  gridApi.query();
}

/** 新增收款 */
function handleCreate() {
  if (!canCreateAndPost.value) {
    message.warning('新增收款保存即入账，需要「收款新增」与「收款过账」权限');
    return;
  }
  formModalApi.setData({}).open();
}

/** 编辑收款（仅草稿） */
function handleEdit(row: ErpConstructionOwnerFinanceApi.OwnerReceipt) {
  formModalApi.setData({ id: row.id }).open();
}

/** 查看详情 */
function handleDetail(row: ErpConstructionOwnerFinanceApi.OwnerReceipt) {
  detailModalApi.setData(row).open();
}

/** 过账 */
async function handlePost(row: ErpConstructionOwnerFinanceApi.OwnerReceipt) {
  const hideLoading = message.loading({ content: '过账中...', duration: 0 });
  try {
    await postOwnerReceipt(row.id as number);
    message.success('过账成功');
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 追加核销（已过账） */
function handleAllocate(row: ErpConstructionOwnerFinanceApi.OwnerReceipt) {
  allocateModalApi.setData(row).open();
}

/** 删除（仅草稿） */
async function handleDelete(row: ErpConstructionOwnerFinanceApi.OwnerReceipt) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.no]),
    duration: 0,
  });
  try {
    await deleteOwnerReceipt(row.id as number);
    message.success($t('ui.actionMessage.deleteSuccess', [row.no]));
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 作废 */
async function handleVoid(row: ErpConstructionOwnerFinanceApi.OwnerReceipt) {
  const hideLoading = message.loading({ content: '作废中...', duration: 0 });
  try {
    await voidOwnerReceipt(row.id as number);
    message.success('作废成功，已反冲核销');
    handleRefresh();
  } finally {
    hideLoading();
  }
}

function canAllocate(row: ErpConstructionOwnerFinanceApi.OwnerReceipt) {
  return (
    row.status === OWNER_RECEIPT_STATUS.POSTED &&
    Number(row.unallocatedAmount ?? 0) > 0
  );
}

function allocateDisabledTip(row: ErpConstructionOwnerFinanceApi.OwnerReceipt) {
  if (row.status !== OWNER_RECEIPT_STATUS.POSTED) {
    return '过账后才能追加核销';
  }
  return Number(row.unallocatedAmount ?? 0) > 0
    ? undefined
    : '当前收款已全部分配';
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
          return await getOwnerReceiptPage({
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
  } as VxeTableGridOptions<ErpConstructionOwnerFinanceApi.OwnerReceipt>,
});
</script>

<template>
  <Page auto-content-height>
    <FormModal @success="handleRefresh" />
    <AllocateModal @success="handleRefresh" />
    <DetailModal />
    <Grid table-title="收款单">
      <template #toolbar-tools>
        <TableAction
          v-if="canCreateAndPost"
          :actions="[
            {
              label: '新增收款（保存即入账）',
              type: 'primary',
              icon: ACTION_ICON.ADD,
              auth: ['erp:owner-receipt:create'],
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
              auth: ['erp:owner-receipt:query'],
              onClick: handleDetail.bind(null, row),
            },
            {
              label: $t('common.edit'),
              type: 'link',
              icon: ACTION_ICON.EDIT,
              auth: ['erp:owner-receipt:update'],
              ifShow: () => row.status === OWNER_RECEIPT_STATUS.DRAFT,
              onClick: handleEdit.bind(null, row),
            },
            {
              label: $t('common.delete'),
              type: 'link',
              danger: true,
              icon: ACTION_ICON.DELETE,
              auth: ['erp:owner-receipt:delete'],
              ifShow: () => row.status === OWNER_RECEIPT_STATUS.DRAFT,
              popConfirm: {
                title: $t('ui.actionMessage.deleteConfirm', [row.no]),
                confirm: handleDelete.bind(null, row),
              },
            },
            {
              label: '过账',
              type: 'link',
              icon: ACTION_ICON.AUDIT,
              auth: ['erp:owner-receipt:post'],
              ifShow: () => row.status === OWNER_RECEIPT_STATUS.DRAFT,
              popConfirm: {
                title: `确认要过账收款 ${row.no} 吗？过账后将应用核销到应收。`,
                confirm: handlePost.bind(null, row),
              },
            },
            {
              label: '核销',
              type: 'link',
              icon: ACTION_ICON.ADD,
              auth: ['erp:owner-receipt:allocate'],
              ifShow: () => row.status === OWNER_RECEIPT_STATUS.POSTED,
              disabled: !canAllocate(row),
              tooltip: allocateDisabledTip(row),
              onClick: handleAllocate.bind(null, row),
            },
            {
              label: '作废',
              type: 'link',
              danger: true,
              icon: ACTION_ICON.CLOSE,
              auth: ['erp:owner-receipt:void'],
              ifShow: () => row.status !== OWNER_RECEIPT_STATUS.VOIDED,
              popConfirm: {
                title: `确认要作废收款 ${row.no} 吗？已过账收款会反冲所有核销并恢复应收未收。`,
                confirm: handleVoid.bind(null, row),
              },
            },
          ]"
        />
      </template>
    </Grid>
  </Page>
</template>
