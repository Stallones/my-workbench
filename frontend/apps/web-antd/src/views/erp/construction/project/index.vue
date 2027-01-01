<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { useAccess } from '@vben/access';
import { confirm, Page, useVbenModal } from '@vben/common-ui';
import { downloadFileFromBlobPart } from '@vben/utils';

import { Button, message, Switch, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  deleteProject,
  exportProject,
  getProjectPage,
  updateProjectDefaultStatus,
} from '#/api/erp/construction/project';
import { $t } from '#/locales';
import { invalidateDefaultProjectCache } from '#/views/erp/construction/shared/use-default-project';

import { useGridColumns, useGridFormSchema } from './data';
import Form from './modules/form.vue';
import ProjectDetail from './modules/project-detail.vue';

/** 项目台账 */
defineOptions({ name: 'ErpConstructionProject' });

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
  invalidateDefaultProjectCache();
  gridApi.query();
}

const { hasAccessByCodes } = useAccess();

/** 修改默认状态 */
async function handleDefaultStatusChange(
  newStatus: boolean,
  row: ErpConstructionProjectApi.Project,
): Promise<boolean | undefined> {
  if (row.projectType === 'OVERHEAD') {
    return false;
  }
  const text = newStatus ? '设置' : '取消';
  try {
    await confirm(`确认要${text}"${row.name}"为默认项目吗?`);
  } catch {
    return false;
  }
  await updateProjectDefaultStatus(row.id!, newStatus);
  message.success(`${text}默认成功`);
  handleRefresh();
  return true;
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
    height: 'auto',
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
    },
    toolbarConfig: {
      refresh: true,
      search: true,
    },
  } as VxeTableGridOptions<ErpConstructionProjectApi.Project>,
});
</script>

<template>
  <Page auto-content-height>
    <FormModal @success="handleRefresh" />
    <ProjectDetailModal />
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
      <template #no="{ row }">
        <Button
          v-if="hasAccessByCodes(['erp:project:query'])"
          class="!px-0"
          size="small"
          type="link"
          @click.stop="handleProjectDetail(row)"
        >
          {{ row.no }}
        </Button>
        <span v-else>{{ row.no }}</span>
      </template>
      <template #name="{ row }">
        <span>{{ row.name }}</span>
        <Tag v-if="row.projectType === 'OVERHEAD'" class="ml-1" color="purple">
          公共费用
        </Tag>
      </template>
      <template #defaultStatus="{ row }">
        <span
          v-if="row.projectType === 'OVERHEAD'"
          class="text-xs text-muted-foreground"
        >
          不可设默认
        </span>
        <Switch
          v-else
          :checked="Boolean(row.defaultStatus)"
          :disabled="!hasAccessByCodes(['erp:project:update'])"
          @change="
            (checked) => handleDefaultStatusChange(Boolean(checked), row)
          "
        />
      </template>
      <template #actions="{ row }">
        <TableAction
          :actions="[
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
              ifShow: row.projectType !== 'OVERHEAD',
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
