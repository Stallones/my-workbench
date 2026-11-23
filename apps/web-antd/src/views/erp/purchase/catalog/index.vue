<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpPurchaseCatalogApi } from '#/api/erp/purchase/catalog';

import { Page, useVbenDrawer, useVbenModal } from '@vben/common-ui';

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
import SupplierCatalogDrawer from './modules/supplier-catalog-drawer.vue';

/** 物料清单：公用供应商维度的辅材历史价台账 */
defineOptions({ name: 'ErpPurchaseCatalog' });

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: Form,
  destroyOnClose: true,
});

const [SupplierCatalogDrawerComp, supplierCatalogDrawerApi] = useVbenDrawer({
  connectedComponent: SupplierCatalogDrawer,
  destroyOnClose: true,
});

/** 刷新列表 */
function handleRefresh() {
  gridApi.query();
}

/** 新增 */
function handleCreate() {
  formModalApi.setData(null).open();
}

/** 编辑 */
function handleEdit(row: ErpPurchaseCatalogApi.Catalog) {
  formModalApi.setData(row).open();
}

/** 查看同供应商供货清单抽屉 */
function handleViewSupplierCatalog(row: ErpPurchaseCatalogApi.Catalog) {
  if (!row.supplierId) {
    return;
  }
  supplierCatalogDrawerApi
    .setData({
      supplierId: row.supplierId,
      supplierName: row.supplierName,
    })
    .open();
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
        : '删除物料清单失败';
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
    height: 'auto',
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
    },
    toolbarConfig: {
      refresh: true,
      search: true,
    },
  } as VxeTableGridOptions<ErpPurchaseCatalogApi.Catalog>,
});
</script>

<template>
  <Page auto-content-height>
    <FormModal @success="handleRefresh" />
    <SupplierCatalogDrawerComp />
    <Grid table-title="物料清单">
      <template #toolbar-tools>
        <TableAction
          :actions="[
            {
              label: $t('ui.actionTitle.create', ['物料清单']),
              type: 'primary',
              icon: ACTION_ICON.ADD,
              auth: ['erp:purchase-catalog:create'],
              onClick: handleCreate,
            },
          ]"
        />
      </template>
      <template #supplierName="{ row }">
        <button
          v-if="row.supplierId && row.supplierName"
          type="button"
          class="cursor-pointer text-left text-primary hover:underline"
          title="查看该供应商供货清单"
          @click.stop="handleViewSupplierCatalog(row)"
        >
          {{ row.supplierName }}
        </button>
        <span v-else>{{ row.supplierName || '-' }}</span>
      </template>
      <template #actions="{ row }">
        <TableAction
          :actions="[
            {
              label: '同供应商清单',
              type: 'link',
              ifShow: () => Boolean(row.supplierId),
              onClick: handleViewSupplierCatalog.bind(null, row),
            },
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
  </Page>
</template>
