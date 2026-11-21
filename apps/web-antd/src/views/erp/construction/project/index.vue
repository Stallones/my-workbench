<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { ref } from 'vue';

import { Page, useVbenModal } from '@vben/common-ui';
import { downloadFileFromBlobPart } from '@vben/utils';

import { message } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  deleteProject,
  exportProject,
  getProjectPage,
} from '#/api/erp/construction/project';
import { $t } from '#/locales';

import { useGridColumns, useGridFormSchema } from './data';
import ContractSubTable from './modules/contract-sub-table.vue';
import Form from './modules/form.vue';
import ProjectDetail from './modules/project-detail.vue';

/** 项目台账 */
defineOptions({ name: 'ErpConstructionProject' });

const selectedProject = ref<ErpConstructionProjectApi.Project>();

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: Form,
  destroyOnClose: true,
});

const [ProjectDetailModal, projectDetailModalApi] = useVbenModal({
  connectedComponent: ProjectDetail,
  destroyOnClose: true,
});

/** 刷新表格 */
function handleRefresh() {
  gridApi.query();
}

/** 导出表格 */
async function handleExport() {
  const data = await exportProject(await gridApi.formApi.getValues());
  downloadFileFromBlobPart({ fileName: '项目台账.xls', source: data });
}

/** 创建项目 */
function handleCreate() {
  formModalApi.setData(null).open();
}

/** 编辑项目 */
function handleEdit(row: ErpConstructionProjectApi.Project) {
  formModalApi.setData(row).open();
}

/** 项目详情 */
function handleProjectDetail(row: ErpConstructionProjectApi.Project) {
  if (!row.id) {
    return;
  }
  projectDetailModalApi.setData(row).open();
}

/** 删除项目 */
async function handleDelete(row: ErpConstructionProjectApi.Project) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.name]),
    duration: 0,
  });
  try {
    await deleteProject(row.id as number);
    message.success($t('ui.actionMessage.deleteSuccess', [row.name]));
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
    height: '380px',
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          return await getProjectPage({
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
      isCurrent: true,
    },
    toolbarConfig: {
      refresh: true,
      search: true,
    },
  } as VxeTableGridOptions<ErpConstructionProjectApi.Project>,
  gridEvents: {
    cellClick: ({ row }: { row: ErpConstructionProjectApi.Project }) => {
      selectedProject.value = row;
    },
    // 数据落表后同步子表：保留仍在当前页的选中项目，否则选中第一行
    dataChange: ({
      visibleData,
    }: {
      visibleData?: ErpConstructionProjectApi.Project[];
    }) => {
      const rows = visibleData ?? [];
      const selectedId = selectedProject.value?.id;
      const currentRow = selectedId
        ? rows.find((row) => row.id === selectedId)
        : undefined;
      if (currentRow) {
        selectedProject.value = currentRow;
        return;
      }
      const firstRow = rows[0];
      if (!firstRow?.id) {
        selectedProject.value = undefined;
        return;
      }
      gridApi.grid?.setCurrentRow?.(firstRow);
      selectedProject.value = firstRow;
    },
  },
});
</script>

<template>
  <Page auto-content-height>
    <FormModal @success="handleRefresh" />
    <ProjectDetailModal />
    <div>
      <Grid table-title="项目台账">
        <template #toolbar-tools>
          <TableAction
            :actions="[
              {
                label: $t('ui.actionTitle.create', ['项目']),
                type: 'primary',
                icon: ACTION_ICON.ADD,
                auth: ['erp:project:create'],
                onClick: handleCreate,
              },
              {
                label: $t('ui.actionTitle.export'),
                type: 'primary',
                icon: ACTION_ICON.DOWNLOAD,
                auth: ['erp:project:export'],
                onClick: handleExport,
              },
            ]"
          />
        </template>
        <template #actions="{ row }">
          <TableAction
            :actions="[
              {
                label: '详情',
                type: 'link',
                auth: ['erp:project:query'],
                onClick: handleProjectDetail.bind(null, row),
              },
              {
                label: $t('common.edit'),
                type: 'link',
                icon: ACTION_ICON.EDIT,
                auth: ['erp:project:update'],
                onClick: handleEdit.bind(null, row),
              },
              {
                label: $t('common.delete'),
                type: 'link',
                danger: true,
                icon: ACTION_ICON.DELETE,
                auth: ['erp:project:delete'],
                popConfirm: {
                  title: $t('ui.actionMessage.deleteConfirm', [row.name]),
                  confirm: handleDelete.bind(null, row),
                },
              },
            ]"
          />
        </template>
      </Grid>
      <ContractSubTable class="mt-4" :project-id="selectedProject?.id" />
    </div>
  </Page>
</template>
