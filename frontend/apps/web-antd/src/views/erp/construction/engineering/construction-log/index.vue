<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLogApi } from '#/api/erp/construction/construction-log';

import { Page, useVbenDrawer } from '@vben/common-ui';
import { downloadFileFromBlob } from '@vben/utils';

import { Button, message, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  deleteConstructionLog,
  exportConstructionLogPdf,
  getConstructionLogPage,
} from '#/api/erp/construction/construction-log';
import { $t } from '#/locales';
import { createDetailCellClickHandler } from '#/views/erp/construction/shared/detail-link';

import {
  getErrorMessage,
  getSourceTypeTag,
  toDateString,
  useGridColumns,
  useGridFormSchema,
} from './data';
import FormDrawerComp from './modules/form-drawer.vue';
import PreviewDrawerComp from './modules/preview-drawer.vue';

defineOptions({ name: 'ErpConstructionLog' });

const [FormDrawer, formDrawerApi] = useVbenDrawer({
  connectedComponent: FormDrawerComp,
  destroyOnClose: true,
});

const [PreviewDrawer, previewDrawerApi] = useVbenDrawer({
  connectedComponent: PreviewDrawerComp,
  destroyOnClose: true,
});

function handleRefresh() {
  void gridApi.query();
}

function handleCreate() {
  formDrawerApi.setData({ mode: 'create' }).open();
}

function handleEdit(row: ErpConstructionLogApi.ConstructionLog) {
  formDrawerApi.setData({ mode: 'edit', record: row }).open();
}

function handlePreview(row: ErpConstructionLogApi.ConstructionLog) {
  previewDrawerApi.setData({ id: row.id, record: row }).open();
}

function handlePreviewById(id: number) {
  previewDrawerApi.setData({ id }).open();
}

async function handleExportPdf(row: ErpConstructionLogApi.ConstructionLog) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: '正在生成施工日志 PDF...',
    duration: 0,
  });
  try {
    const blob = await exportConstructionLogPdf(row.id);
    const safeNo = (row.logNo || 'HFL-WX-2026-001').replaceAll(
      /[\\/:*?"<>|]/g,
      '_',
    );
    const dateStr = toDateString(row.logDate) || 'unknown';
    downloadFileFromBlob({
      source: blob,
      fileName: `施工日志_${safeNo}_${dateStr}.pdf`,
    });
    message.success('PDF 导出成功');
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '导出施工日志 PDF 失败'));
  } finally {
    hideLoading();
  }
}

async function handleDelete(row: ErpConstructionLogApi.ConstructionLog) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.logNo ?? '']),
    duration: 0,
  });
  try {
    await deleteConstructionLog(row.id);
    message.success($t('ui.actionMessage.deleteSuccess', [row.logNo ?? '']));
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '删除施工日志失败'));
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
          return await getConstructionLogPage({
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
  } as VxeTableGridOptions<ErpConstructionLogApi.ConstructionLog>,
  gridEvents: {
    cellClick: createDetailCellClickHandler(handlePreview),
  },
});
</script>

<template>
  <Page auto-content-height>
    <FormDrawer @success="handleRefresh" @preview="handlePreviewById" />
    <PreviewDrawer @edit="handleEdit" />
    <Grid table-title="施工日志">
      <template #toolbar-tools>
        <TableAction
          :actions="[
            {
              label: $t('ui.actionTitle.create', ['施工日志']),
              type: 'primary',
              icon: ACTION_ICON.ADD,
              auth: ['erp:construction-log:create'],
              onClick: handleCreate,
            },
          ]"
        />
      </template>
      <template #logNo="{ row }">
        <Button
          class="!px-0"
          size="small"
          type="link"
          @click.stop="handlePreview(row)"
        >
          {{ row.logNo || 'HFL-WX-2026-001' }}
        </Button>
      </template>
      <template #logDate="{ row }">
        {{ toDateString(row.logDate) || '-' }}
      </template>
      <template #sourceType="{ row }">
        <Tag :color="getSourceTypeTag(row.sourceType).color">
          {{ getSourceTypeTag(row.sourceType).label }}
        </Tag>
      </template>
      <template #actions="{ row }">
        <TableAction
          :actions="[
            {
              label: '导出预览',
              type: 'link',
              icon: ACTION_ICON.VIEW,
              auth: ['erp:construction-log:query'],
              onClick: handlePreview.bind(null, row),
            },
            {
              label: '导出 PDF',
              type: 'link',
              icon: ACTION_ICON.DOWNLOAD,
              auth: ['erp:construction-log:export', 'erp:construction-log:query'],
              onClick: handleExportPdf.bind(null, row),
            },
            {
              label: $t('common.edit'),
              type: 'link',
              icon: ACTION_ICON.EDIT,
              auth: ['erp:construction-log:update'],
              onClick: handleEdit.bind(null, row),
            },
            {
              label: $t('common.delete'),
              type: 'link',
              danger: true,
              icon: ACTION_ICON.DELETE,
              auth: ['erp:construction-log:delete'],
              popConfirm: {
                title: $t('ui.actionMessage.deleteConfirm', [
                  `${row.logNo ?? ''} (${toDateString(row.logDate) ?? ''})`,
                ]),
                confirm: handleDelete.bind(null, row),
              },
            },
          ]"
        />
      </template>
    </Grid>
  </Page>
</template>
