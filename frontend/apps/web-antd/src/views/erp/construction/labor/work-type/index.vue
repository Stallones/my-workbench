<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { Page, useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import { deleteWorkType, getWorkTypePage } from '#/api/erp/construction/labor';
import { $t } from '#/locales';

import { useWorkTypeGridColumns, useWorkTypeGridFormSchema } from './data';
import WorkTypeForm from './modules/work-type-form.vue';

/** 工种管理 */
defineOptions({ name: 'ErpConstructionLaborWorkType' });

const [WorkTypeFormModal, workTypeFormModalApi] = useVbenModal({
  connectedComponent: WorkTypeForm,
  destroyOnClose: true,
});

/** 刷新工种 */
function handleWorkTypeRefresh() {
  workTypeGridApi.query();
}

/** 创建工种 */
function handleWorkTypeCreate() {
  workTypeFormModalApi.setData(null).open();
}

/** 编辑工种 */
function handleWorkTypeEdit(row: ErpConstructionLaborApi.WorkType) {
  workTypeFormModalApi.setData(row).open();
}

/** 删除工种 */
async function handleWorkTypeDelete(row: ErpConstructionLaborApi.WorkType) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.name]),
    duration: 0,
  });
  try {
    await deleteWorkType(row.id as number);
    message.success($t('ui.actionMessage.deleteSuccess', [row.name]));
    handleWorkTypeRefresh();
  } finally {
    hideLoading();
  }
}

const [WorkTypeGrid, workTypeGridApi] = useVbenVxeGrid({
  formOptions: {
    schema: useWorkTypeGridFormSchema(),
  },
  gridOptions: {
    columns: useWorkTypeGridColumns(),
    height: 600,
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          return await getWorkTypePage({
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
  } as VxeTableGridOptions<ErpConstructionLaborApi.WorkType>,
});
</script>

<template>
  <Page auto-content-height>
    <WorkTypeFormModal @success="handleWorkTypeRefresh" />
    <WorkTypeGrid table-title="工种管理">
      <template #toolbar-tools>
        <TableAction
          :actions="[
            {
              label: $t('ui.actionTitle.create', ['工种']),
              type: 'primary',
              icon: ACTION_ICON.ADD,
              auth: ['erp:work-type:create'],
              onClick: handleWorkTypeCreate,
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
              auth: ['erp:work-type:update'],
              onClick: handleWorkTypeEdit.bind(null, row),
            },
            {
              label: $t('common.delete'),
              type: 'link',
              danger: true,
              icon: ACTION_ICON.DELETE,
              auth: ['erp:work-type:delete'],
              popConfirm: {
                title: $t('ui.actionMessage.deleteConfirm', [row.name]),
                confirm: handleWorkTypeDelete.bind(null, row),
              },
            },
          ]"
        />
      </template>
    </WorkTypeGrid>
  </Page>
</template>
