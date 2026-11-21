<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionEngineeringApi } from '#/api/erp/construction/engineering';

import { Page, useVbenModal } from '@vben/common-ui';

import { message, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  deleteEngQuota,
  getEngQuotaPage,
  updateEngQuotaStatus,
} from '#/api/erp/construction/engineering';
import { $t } from '#/locales';

import {
  getErrorMessage,
  getQuotaStatusTag,
  useGridColumns,
  useGridFormSchema,
} from './data';
import Form from './modules/form.vue';

/** 定额清单（挂项目+合同，手填单价） */
defineOptions({ name: 'ErpConstructionEngQuota' });

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: Form,
  destroyOnClose: true,
});

/** 刷新表格 */
function handleRefresh() {
  gridApi.query();
}

/** 新增定额 */
function handleCreate() {
  formModalApi.setData(null).open();
}

/** 编辑定额 */
function handleEdit(row: ErpConstructionEngineeringApi.Quota) {
  formModalApi.setData(row).open();
}

/** 启用 / 停用 */
async function handleToggleStatus(row: ErpConstructionEngineeringApi.Quota) {
  if (!row.id) {
    return;
  }
  const nextStatus = row.status === 0 ? 1 : 0;
  const actionLabel = nextStatus === 0 ? '启用' : '停用';
  const hideLoading = message.loading({
    content: `${actionLabel}中...`,
    duration: 0,
  });
  try {
    await updateEngQuotaStatus(row.id, nextStatus);
    message.success(`${actionLabel}成功`);
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, `${actionLabel}失败`));
  } finally {
    hideLoading();
  }
}

/** 删除定额 */
async function handleDelete(row: ErpConstructionEngineeringApi.Quota) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.name]),
    duration: 0,
  });
  try {
    await deleteEngQuota(row.id);
    message.success($t('ui.actionMessage.deleteSuccess', [row.name]));
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '删除失败，定额已被引用时请改为停用'));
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
          return await getEngQuotaPage({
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
  } as VxeTableGridOptions<ErpConstructionEngineeringApi.Quota>,
});
</script>

<template>
  <Page auto-content-height>
    <FormModal @success="handleRefresh" />
    <Grid table-title="定额清单">
      <template #toolbar-tools>
        <TableAction
          :actions="[
            {
              label: $t('ui.actionTitle.create', ['定额清单']),
              type: 'primary',
              icon: ACTION_ICON.ADD,
              auth: ['erp:quota:create'],
              onClick: handleCreate,
            },
          ]"
        />
      </template>
      <template #status="{ row }">
        <Tag :color="getQuotaStatusTag(row.status).color">
          {{ getQuotaStatusTag(row.status).label }}
        </Tag>
      </template>
      <template #actions="{ row }">
        <TableAction
          :actions="[
            {
              label: $t('common.edit'),
              type: 'link',
              icon: ACTION_ICON.EDIT,
              auth: ['erp:quota:update'],
              onClick: handleEdit.bind(null, row),
            },
            {
              label: row.status === 0 ? '停用' : '启用',
              type: 'link',
              auth: ['erp:quota:update'],
              ifShow: () => row.status === 0 || row.status === 1,
              popConfirm: {
                title:
                  row.status === 0
                    ? `停用后该定额不可再被选价引用，确认停用 ${row.name} 吗？`
                    : `确认启用 ${row.name} 吗？`,
                confirm: handleToggleStatus.bind(null, row),
              },
            },
            {
              label: $t('common.delete'),
              type: 'link',
              danger: true,
              icon: ACTION_ICON.DELETE,
              auth: ['erp:quota:delete'],
              popConfirm: {
                title: $t('ui.actionMessage.deleteConfirm', [row.name]),
                confirm: handleDelete.bind(null, row),
              },
            },
          ]"
        />
      </template>
    </Grid>
  </Page>
</template>
