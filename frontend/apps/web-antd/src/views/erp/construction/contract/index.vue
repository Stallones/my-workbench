<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { useAccess } from '@vben/access';
import { Page, useVbenModal } from '@vben/common-ui';

import { Button, message } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import { deleteContract, getContractPage } from '#/api/erp/construction/project';
import { $t } from '#/locales';

import { useGridColumns, useGridFormSchema } from './data';
import ContractDetail from './modules/contract-detail.vue';
import ContractForm from './modules/contract-form.vue';
import ContractPreview from './modules/contract-preview.vue';

/** 项目合同 */
defineOptions({ name: 'ErpConstructionContract' });

const { hasAccessByCodes } = useAccess();

const [ContractFormModal, contractFormModalApi] = useVbenModal({
  connectedComponent: ContractForm,
  destroyOnClose: true,
});

const [ContractDetailModal, contractDetailModalApi] = useVbenModal({
  connectedComponent: ContractDetail,
  destroyOnClose: true,
});

const [ContractPreviewModal, contractPreviewModalApi] = useVbenModal({
  connectedComponent: ContractPreview,
  destroyOnClose: true,
});

/** 刷新表格 */
function handleRefresh() {
  gridApi.query();
}

function handleCreate() {
  contractFormModalApi.setData({}).open();
}

function handleDetail(row: ErpConstructionProjectApi.Contract) {
  if (!row.id) {
    return;
  }
  contractDetailModalApi.setData(row).open();
}

function handlePreview(row: ErpConstructionProjectApi.Contract) {
  if (!row.id) {
    return;
  }
  contractPreviewModalApi.setData(row).open();
}

function handleEdit(row: ErpConstructionProjectApi.Contract) {
  contractFormModalApi
    .setData({ projectId: row.projectId, contract: row })
    .open();
}

async function handleDelete(row: ErpConstructionProjectApi.Contract) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.name]),
    duration: 0,
  });
  try {
    await deleteContract(row.id);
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
          return await getContractPage({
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
  } as VxeTableGridOptions<ErpConstructionProjectApi.Contract>,
});
</script>

<template>
  <Page auto-content-height>
    <ContractFormModal @success="handleRefresh" />
    <ContractDetailModal />
    <ContractPreviewModal />
    <Grid table-title="项目合同">
      <template #toolbar-tools>
        <TableAction
          :actions="[
            {
              label: '新增合同',
              type: 'primary',
              icon: ACTION_ICON.ADD,
              auth: ['erp:contract:create'],
              onClick: handleCreate,
            },
          ]"
        />
      </template>
      <template #no="{ row }">
        <Button
          v-if="hasAccessByCodes(['erp:contract:query'])"
          class="!px-0"
          size="small"
          type="link"
          @click.stop="handleDetail(row)"
        >
          {{ row.no }}
        </Button>
        <span v-else>{{ row.no }}</span>
      </template>
      <template #actions="{ row }">
        <TableAction
          :actions="[
            {
              label: '合同预览',
              type: 'link',
              auth: ['erp:contract:query'],
              onClick: handlePreview.bind(null, row),
            },
            {
              label: $t('common.edit'),
              type: 'link',
              icon: ACTION_ICON.EDIT,
              auth: ['erp:contract:update'],
              onClick: handleEdit.bind(null, row),
            },
            {
              label: $t('common.delete'),
              type: 'link',
              danger: true,
              icon: ACTION_ICON.DELETE,
              auth: ['erp:contract:delete'],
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
