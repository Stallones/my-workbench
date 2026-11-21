<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpPurchaseCatalogApi } from '#/api/erp/purchase/catalog';

import { ref } from 'vue';

import { Page, useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  deletePurchaseCatalog,
  getPurchaseCatalogPage,
  updatePurchaseCatalogStatus,
} from '#/api/erp/purchase/catalog';
import { $t } from '#/locales';

import { useGridColumns, useGridFormSchema } from './data';
import Form from './modules/form.vue';
import SupplierCatalogSubTable from './modules/supplier-catalog-sub-table.vue';

/** 采购清单：公用供应商维度的辅材历史价台账 */
defineOptions({ name: 'ErpPurchaseCatalog' });

const selectedCatalog = ref<ErpPurchaseCatalogApi.Catalog>();
const subTableRef = ref<InstanceType<typeof SupplierCatalogSubTable>>();

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: Form,
  destroyOnClose: true,
});

/** 刷新列表 */
function handleRefresh() {
  gridApi.query();
  void subTableRef.value?.refresh();
}

/** 新增 */
function handleCreate() {
  formModalApi.setData(null).open();
}

/** 编辑 */
function handleEdit(row: ErpPurchaseCatalogApi.Catalog) {
  formModalApi.setData(row).open();
}

/** 启用/停用 */
async function handleToggleStatus(row: ErpPurchaseCatalogApi.Catalog) {
  const nextStatus = row.status === 0 ? 1 : 0;
  const hideLoading = message.loading({
    content: `${nextStatus === 0 ? '启用' : '停用'}中...`,
    duration: 0,
  });
  try {
    await updatePurchaseCatalogStatus(row.id!, nextStatus);
    message.success(`${nextStatus === 0 ? '启用' : '停用'}成功`);
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 删除（后端校验被订单引用时拒绝） */
async function handleDelete(row: ErpPurchaseCatalogApi.Catalog) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.name]),
    duration: 0,
  });
  try {
    await deletePurchaseCatalog(row.id!);
    message.success($t('ui.actionMessage.deleteSuccess', [row.name]));
    handleRefresh();
  } catch (error: unknown) {
    const text =
      error !== null &&
      typeof error === 'object' &&
      'message' in error &&
      typeof error.message === 'string'
        ? error.message
        : '删除采购清单失败';
    message.error(text);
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
          return await getPurchaseCatalogPage({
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
  } as VxeTableGridOptions<ErpPurchaseCatalogApi.Catalog>,
  gridEvents: {
    cellClick: ({ row }: { row: ErpPurchaseCatalogApi.Catalog }) => {
      selectedCatalog.value = row;
    },
    dataChange: ({
      visibleData,
    }: {
      visibleData?: ErpPurchaseCatalogApi.Catalog[];
    }) => {
      const rows = visibleData ?? [];
      const selectedId = selectedCatalog.value?.id;
      const currentRow = selectedId
        ? rows.find((row) => row.id === selectedId)
        : undefined;
      if (currentRow) {
        selectedCatalog.value = currentRow;
        return;
      }
      const firstRow = rows[0];
      if (!firstRow?.id) {
        selectedCatalog.value = undefined;
        return;
      }
      gridApi.grid?.setCurrentRow?.(firstRow);
      selectedCatalog.value = firstRow;
    },
  },
});
</script>

<template>
  <Page auto-content-height>
    <FormModal @success="handleRefresh" />
    <div>
      <Grid table-title="采购清单">
        <template #toolbar-tools>
          <TableAction
            :actions="[
              {
                label: $t('ui.actionTitle.create', ['采购清单']),
                type: 'primary',
                icon: ACTION_ICON.ADD,
                auth: ['erp:purchase-catalog:create'],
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
                auth: ['erp:purchase-catalog:update'],
                onClick: handleEdit.bind(null, row),
              },
              {
                label: row.status === 0 ? '停用' : '启用',
                type: 'link',
                auth: ['erp:purchase-catalog:update'],
                popConfirm: {
                  title: `确认${row.status === 0 ? '停用' : '启用'}${row.name}吗？`,
                  confirm: handleToggleStatus.bind(null, row),
                },
              },
              {
                label: $t('common.delete'),
                type: 'link',
                danger: true,
                icon: ACTION_ICON.DELETE,
                auth: ['erp:purchase-catalog:delete'],
                popConfirm: {
                  title: $t('ui.actionMessage.deleteConfirm', [row.name]),
                  confirm: handleDelete.bind(null, row),
                },
              },
            ]"
          />
        </template>
      </Grid>
      <SupplierCatalogSubTable
        ref="subTableRef"
        :supplier-id="selectedCatalog?.supplierId"
        :supplier-name="selectedCatalog?.supplierName"
      />
    </div>
  </Page>
</template>
