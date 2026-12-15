<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLogApi } from '#/api/erp/construction/construction-log';

import { computed, onActivated, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';

import { useAccess } from '@vben/access';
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
import PreviewDrawerComp from './modules/preview-drawer.vue';

defineOptions({ name: 'ErpConstructionLog' });

const router = useRouter();
const { hasAccessByCodes } = useAccess();
const canEdit = computed(() =>
  hasAccessByCodes(['erp:construction-log:update']),
);
const hasMounted = ref(false);

const [PreviewDrawer, previewDrawerApi] = useVbenDrawer({
  connectedComponent: PreviewDrawerComp,
  destroyOnClose: true,
});

function handleRefresh() {
  void gridApi.query();
}

onMounted(() => {
  hasMounted.value = true;
});

onActivated(() => {
  if (hasMounted.value) {
    handleRefresh();
  }
});

/** 新增（独立隐藏菜单整页） */
function handleCreate() {
  void router.push('/erp/engineering/construction-log-form');
}

/** 编辑（独立隐藏菜单整页） */
function handleEdit(row: ErpConstructionLogApi.ConstructionLog) {
  if (!row.id) {
    return;
  }
  void router.push({
    path: '/erp/engineering/construction-log-form',
    query: { id: String(row.id) },
  });
}

function handlePreview(row: ErpConstructionLogApi.ConstructionLog) {
  previewDrawerApi.setData({ id: row.id, record: row }).open();
}

function formatLogLabel(row: ErpConstructionLogApi.ConstructionLog) {
  return `${toDateString(row.logDate) || '未填日期'}${row.projectName ? ` ${row.projectName}` : ''}`;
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
  const label = formatLogLabel(row);
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [label]),
    duration: 0,
  });
  try {
    await deleteConstructionLog(row.id);
    message.success($t('ui.actionMessage.deleteSuccess', [label]));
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
      <template #logDate="{ row }">
        <Button
          v-if="canEdit"
          class="!px-0"
          size="small"
          type="link"
          title="点击编辑施工日志"
          @click.stop="handleEdit(row)"
        >
          {{ toDateString(row.logDate) || '-' }}
        </Button>
        <span v-else>{{ toDateString(row.logDate) || '-' }}</span>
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
              label: $t('common.edit'),
              type: 'link',
              icon: ACTION_ICON.EDIT,
              auth: ['erp:construction-log:update'],
              onClick: handleEdit.bind(null, row),
            },
            {
              label: '导出 PDF',
              type: 'link',
              icon: ACTION_ICON.DOWNLOAD,
              auth: ['erp:construction-log:export', 'erp:construction-log:query'],
              onClick: handleExportPdf.bind(null, row),
            },
            {
              label: $t('common.delete'),
              type: 'link',
              danger: true,
              icon: ACTION_ICON.DELETE,
              auth: ['erp:construction-log:delete'],
              popConfirm: {
                title: $t('ui.actionMessage.deleteConfirm', [
                  formatLogLabel(row),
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
