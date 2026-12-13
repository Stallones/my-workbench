<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { ref } from 'vue';

import { useAccess } from '@vben/access';
import { confirm, Page, useVbenModal } from '@vben/common-ui';
import { downloadFileFromBlobPart } from '@vben/utils';

import { Button, message, Tabs } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  deleteProject,
  exportProject,
  getProjectPage,
  updateProjectDefaultStatus,
} from '#/api/erp/construction/project';
import { $t } from '#/locales';
import { invalidateDefaultProjectCache } from '#/views/erp/construction/shared/use-default-project';
import { useResizablePane } from '#/views/erp/construction/shared/use-resizable-pane';

import { useGridColumns, useGridFormSchema } from './data';
import BoqSubTable from './modules/boq-sub-table.vue';
import ContractSubTable from './modules/contract-sub-table.vue';
import Form from './modules/form.vue';
import ProjectDetail from './modules/project-detail.vue';
import WarehouseSubTable from './modules/warehouse-sub-table.vue';

/** 项目台账 */
defineOptions({ name: 'ErpConstructionProject' });

const selectedProject = ref<ErpConstructionProjectApi.Project>();
const activeSubTab = ref<'boq' | 'contracts' | 'warehouses'>('contracts');

/** 主表高度（可拖拽调整），默认约占可视区 45% */
const {
  paneHeight: masterHeight,
  setSplitContainer,
  handleDividerPointerDown,
} = useResizablePane({
  storageKey: 'erp:project:master-height',
  defaultRatio: 0.45,
  minHeight: 220,
  bottomMinHeight: 220,
});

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
    columns: useGridColumns(handleDefaultStatusChange),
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
    <div :ref="setSplitContainer" class="flex h-full min-h-0 flex-col">
      <!-- 主表：项目台账，高度可拖拽调整 -->
      <div
        class="shrink-0"
        :style="{
          height: `${masterHeight}px`,
          maxHeight: 'calc(100% - 220px)',
          minHeight: '220px',
        }"
      >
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
                  popConfirm: {
                    title: $t('ui.actionMessage.deleteConfirm', [row.name]),
                    confirm: handleDelete.bind(null, row),
                  },
                },
              ]"
            />
          </template>
        </Grid>
      </div>

      <!-- 拖拽分隔条 -->
      <div
        class="group flex h-3 shrink-0 cursor-row-resize items-center justify-center"
        role="separator"
        aria-orientation="horizontal"
        title="拖动调整主表高度"
        @pointerdown="handleDividerPointerDown"
      >
        <span
          class="h-1 w-16 rounded-full bg-gray-300 transition-colors group-hover:bg-blue-500"
        ></span>
      </div>

      <!-- 子表：项目合同 / 合同清单 -->
      <div class="flex min-h-0 flex-1 flex-col overflow-hidden">
        <Tabs
          v-model:active-key="activeSubTab"
          class="project-sub-tabs flex h-full min-h-0 flex-col"
        >
          <Tabs.TabPane key="contracts" tab="项目合同">
            <ContractSubTable :project-id="selectedProject?.id" />
          </Tabs.TabPane>
          <Tabs.TabPane
            v-if="hasAccessByCodes(['erp:boq:query'])"
            key="boq"
            tab="合同清单"
          >
            <BoqSubTable :project-id="selectedProject?.id" />
          </Tabs.TabPane>
          <Tabs.TabPane
            v-if="hasAccessByCodes(['erp:project-warehouse:query'])"
            key="warehouses"
            tab="项目现场仓"
          >
            <WarehouseSubTable :project-id="selectedProject?.id" />
          </Tabs.TabPane>
        </Tabs>
      </div>
    </div>
  </Page>
</template>

<style scoped>
.project-sub-tabs :deep(.ant-tabs-nav) {
  margin-bottom: 8px;
}

.project-sub-tabs :deep(.ant-tabs-content-holder) {
  display: flex;
  flex: 1 1 0%;
  min-height: 0;
}

.project-sub-tabs :deep(.ant-tabs-content) {
  display: flex;
  flex: 1 1 0%;
  width: 100%;
  height: 100%;
  min-height: 0;
}

.project-sub-tabs :deep(.ant-tabs-tabpane) {
  display: flex;
  flex-direction: column;
  width: 100%;
  height: 100%;
  min-height: 0;
}

.project-sub-tabs :deep(.ant-tabs-tabpane-hidden) {
  display: none;
}
</style>
