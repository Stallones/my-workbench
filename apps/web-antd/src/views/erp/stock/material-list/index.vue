<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpStockMaterialItemApi } from '#/api/erp/stock/material-item';

import { onMounted, ref } from 'vue';

import { Page, useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import {
  deleteMaterialItem,
  getMaterialItemPage,
} from '#/api/erp/stock/material-item';
import { $t } from '#/locales';

import { useGridColumns, useGridFormSchema } from './data';
import Form from './modules/form.vue';

/** 材料清单（仅 MATERIAL，独立于只读合同清单） */
defineOptions({ name: 'ErpStockMaterialList' });

const projectNames = ref<Record<number, string>>({});

onMounted(async () => {
  const projects = await getProjectSimpleList();
  projectNames.value = Object.fromEntries(
    projects.map((item) => [item.id!, item.name]),
  );
});

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: Form,
  destroyOnClose: true,
});

/** 刷新表格 */
function handleRefresh() {
  gridApi.query();
}

/** 新增材料 */
function handleCreate() {
  formModalApi.setData({}).open();
}

/** 编辑材料 */
function handleEdit(row: ErpStockMaterialItemApi.MaterialItem) {
  formModalApi.setData({ id: row.id }).open();
}

/** 删除材料 */
async function handleDelete(row: ErpStockMaterialItemApi.MaterialItem) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.itemName]),
    duration: 0,
  });
  try {
    await deleteMaterialItem(row.id as number);
    message.success($t('ui.actionMessage.deleteSuccess', [row.itemName]));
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
          const result = await getMaterialItemPage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...formValues,
          });
          // 后端未回填名称时用项目简单列表兜底
          return {
            ...result,
            list: (result.list ?? []).map((item) => ({
              ...item,
              projectName:
                item.projectName ||
                projectNames.value[item.projectId] ||
                (item.projectId ? `项目#${item.projectId}` : '-'),
            })),
          };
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
  } as VxeTableGridOptions<ErpStockMaterialItemApi.MaterialItem>,
});
</script>

<template>
  <Page auto-content-height>
    <FormModal @success="handleRefresh" />
    <Grid table-title="材料清单">
      <template #toolbar-tools>
        <TableAction
          :actions="[
            {
              label: $t('ui.actionTitle.create', ['材料清单']),
              type: 'primary',
              icon: ACTION_ICON.ADD,
              auth: ['erp:material-item:create'],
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
              auth: ['erp:material-item:update'],
              onClick: handleEdit.bind(null, row),
            },
            {
              label: $t('common.delete'),
              type: 'link',
              danger: true,
              icon: ACTION_ICON.DELETE,
              auth: ['erp:material-item:delete'],
              popConfirm: {
                title: $t('ui.actionMessage.deleteConfirm', [row.itemName]),
                confirm: handleDelete.bind(null, row),
              },
            },
          ]"
        />
      </template>
    </Grid>
  </Page>
</template>
