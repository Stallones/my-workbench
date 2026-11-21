<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionEngineeringApi } from '#/api/erp/construction/engineering';

import { Page, useVbenModal } from '@vben/common-ui';

import { message, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  confirmEngChangeOrder,
  deleteEngChangeOrder,
  getEngChangeOrderPage,
  unconfirmEngChangeOrder,
  voidEngChangeOrder,
} from '#/api/erp/construction/engineering';
import { $t } from '#/locales';

import {
  formatSignedMoney,
  getAmountClass,
  getChangeStatusTag,
  getChangeTypeTag,
  getErrorMessage,
  getMeasurementTag,
  useGridColumns,
  useGridFormSchema,
} from './data';
import Form from './modules/form.vue';

/** 签证变更 */
defineOptions({ name: 'ErpConstructionEngineeringChangeOrder' });

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: Form,
  destroyOnClose: true,
});

/** 刷新表格 */
function handleRefresh() {
  gridApi.query();
}

/** 新增签证变更 */
function handleCreate() {
  formModalApi.setData({}).open();
}

/** 编辑签证变更草稿 */
function handleEdit(row: ErpConstructionEngineeringApi.ChangeOrder) {
  formModalApi.setData({ id: row.id }).open();
}

/** 查看签证变更详情（只读） */
function handleDetail(row: ErpConstructionEngineeringApi.ChangeOrder) {
  formModalApi.setData({ id: row.id, readonly: true }).open();
}

/** 确认签证变更（进入待计量池） */
async function handleConfirm(row: ErpConstructionEngineeringApi.ChangeOrder) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: '确认中...',
    duration: 0,
  });
  try {
    await confirmEngChangeOrder(row.id);
    message.success('签证变更已确认，进入待计量池');
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '确认签证变更失败'));
  } finally {
    hideLoading();
  }
}

/** 反确认签证变更 */
async function handleUnconfirm(row: ErpConstructionEngineeringApi.ChangeOrder) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: '反确认中...',
    duration: 0,
  });
  try {
    await unconfirmEngChangeOrder(row.id);
    message.success('已反确认，单据回到草稿状态');
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '反确认签证变更失败'));
  } finally {
    hideLoading();
  }
}

/** 作废签证变更 */
async function handleVoid(row: ErpConstructionEngineeringApi.ChangeOrder) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: '作废中...',
    duration: 0,
  });
  try {
    await voidEngChangeOrder(row.id);
    message.success('签证变更已作废');
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '作废签证变更失败'));
  } finally {
    hideLoading();
  }
}

/** 删除签证变更草稿 */
async function handleDelete(row: ErpConstructionEngineeringApi.ChangeOrder) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.no ?? '']),
    duration: 0,
  });
  try {
    await deleteEngChangeOrder(row.id);
    message.success($t('ui.actionMessage.deleteSuccess', [row.no ?? '']));
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '删除签证变更草稿失败'));
  } finally {
    hideLoading();
  }
}

/** 已确认且尚未导入计量单时允许反确认 / 作废 */
function isConfirmedUnmeasured(row: ErpConstructionEngineeringApi.ChangeOrder) {
  return row.status === 10 && !row.measurementId;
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
          return await getEngChangeOrderPage({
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
  } as VxeTableGridOptions<ErpConstructionEngineeringApi.ChangeOrder>,
});
</script>

<template>
  <Page auto-content-height>
    <FormModal @success="handleRefresh" />
    <Grid table-title="签证变更">
      <template #toolbar-tools>
        <TableAction
          :actions="[
            {
              label: $t('ui.actionTitle.create', ['签证变更']),
              type: 'primary',
              icon: ACTION_ICON.ADD,
              auth: ['erp:change-order:create'],
              onClick: handleCreate,
            },
          ]"
        />
      </template>
      <template #changeType="{ row }">
        <Tag :color="getChangeTypeTag(row.changeType).color">
          {{ getChangeTypeTag(row.changeType).label }}
        </Tag>
      </template>
      <template #totalAmount="{ row }">
        <span :class="getAmountClass(row.totalAmount)">
          {{ formatSignedMoney(row.totalAmount) }}
        </span>
      </template>
      <template #status="{ row }">
        <Tag :color="getChangeStatusTag(row.status).color">
          {{ getChangeStatusTag(row.status).label }}
        </Tag>
      </template>
      <template #measurement="{ row }">
        <Tag :color="getMeasurementTag(row).color">
          {{ getMeasurementTag(row).label }}
        </Tag>
      </template>
      <template #actions="{ row }">
        <TableAction
          :actions="[
            {
              label: '详情',
              type: 'link',
              icon: ACTION_ICON.VIEW,
              auth: ['erp:change-order:query'],
              onClick: handleDetail.bind(null, row),
            },
            {
              label: $t('common.edit'),
              type: 'link',
              icon: ACTION_ICON.EDIT,
              auth: ['erp:change-order:update'],
              ifShow: () => row.status === 0,
              onClick: handleEdit.bind(null, row),
            },
            {
              label: '确认',
              type: 'link',
              icon: ACTION_ICON.AUDIT,
              auth: ['erp:change-order:confirm'],
              ifShow: () => row.status === 0,
              popConfirm: {
                title: `确认 ${row.no ?? ''} 后进入待计量池，确认继续吗？`,
                confirm: handleConfirm.bind(null, row),
              },
            },
            {
              label: '反确认',
              type: 'link',
              auth: ['erp:change-order:confirm'],
              ifShow: () => isConfirmedUnmeasured(row),
              popConfirm: {
                title: `确认反确认 ${row.no ?? ''} 吗？反确认后单据回到草稿状态。`,
                confirm: handleUnconfirm.bind(null, row),
              },
            },
            {
              label: '作废',
              type: 'link',
              danger: true,
              icon: ACTION_ICON.CLOSE,
              auth: ['erp:change-order:void'],
              ifShow: () => isConfirmedUnmeasured(row),
              popConfirm: {
                title: `确认作废 ${row.no ?? ''} 吗？作废后不可再导入计量单。`,
                confirm: handleVoid.bind(null, row),
              },
            },
            {
              label: $t('common.delete'),
              type: 'link',
              danger: true,
              icon: ACTION_ICON.DELETE,
              auth: ['erp:change-order:delete'],
              ifShow: () => row.status === 0,
              popConfirm: {
                title: $t('ui.actionMessage.deleteConfirm', [row.no ?? '']),
                confirm: handleDelete.bind(null, row),
              },
            },
          ]"
        />
      </template>
    </Grid>
  </Page>
</template>
