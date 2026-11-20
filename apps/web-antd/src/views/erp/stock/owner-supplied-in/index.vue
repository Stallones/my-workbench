<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpOwnerSuppliedInApi } from '#/api/erp/stock/owner-supplied-in';

import { onMounted, ref } from 'vue';

import { Page, useVbenModal } from '@vben/common-ui';
import { isEmpty } from '@vben/utils';

import { message } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import {
  deleteOwnerSuppliedIn,
  getOwnerSuppliedInPage,
  updateOwnerSuppliedInStatus,
} from '#/api/erp/stock/owner-supplied-in';
import { getWarehouseSimpleList } from '#/api/erp/stock/warehouse';
import { $t } from '#/locales';

import { useGridColumns, useGridFormSchema } from './data';
import Form from './modules/form.vue';

/** ERP 甲供入库 */
defineOptions({ name: 'ErpStockOwnerSuppliedIn' });

const projectNames = ref<Record<number, string>>({});
const warehouseNames = ref<Record<number, string>>({});

onMounted(async () => {
  const [projects, warehouses] = await Promise.all([
    getProjectSimpleList(),
    getWarehouseSimpleList(),
  ]);
  projectNames.value = Object.fromEntries(
    projects.map((item) => [item.id!, item.name]),
  );
  warehouseNames.value = Object.fromEntries(
    warehouses.map((item) => [item.id!, item.name]),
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

/** 新增 */
function handleCreate() {
  formModalApi.setData({ formType: 'create' }).open();
}

/** 编辑 */
function handleEdit(row: ErpOwnerSuppliedInApi.OwnerSuppliedIn) {
  formModalApi.setData({ formType: 'edit', id: row.id }).open();
}

/** 详情 */
function handleDetail(row: ErpOwnerSuppliedInApi.OwnerSuppliedIn) {
  formModalApi.setData({ formType: 'detail', id: row.id }).open();
}

/** 删除 */
async function handleDelete(ids: number[]) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting'),
    duration: 0,
  });
  try {
    await deleteOwnerSuppliedIn(ids);
    message.success($t('ui.actionMessage.deleteSuccess'));
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 审核/反审核 */
async function handleUpdateStatus(
  row: ErpOwnerSuppliedInApi.OwnerSuppliedIn,
  status: number,
) {
  const hideLoading = message.loading({
    content: `${status === 20 ? '审核' : '反审核'}中...`,
    duration: 0,
  });
  try {
    await updateOwnerSuppliedInStatus(row.id!, status);
    message.success(`${status === 20 ? '审核' : '反审核'}成功`);
    handleRefresh();
  } finally {
    hideLoading();
  }
}

const checkedIds = ref<number[]>([]);
function handleRowCheckboxChange({
  records,
}: {
  records: ErpOwnerSuppliedInApi.OwnerSuppliedIn[];
}) {
  checkedIds.value = records.map((item) => item.id!);
}

/** 列表字段（补充项目/仓库名称） */
function buildGridColumns(): VxeTableGridOptions['columns'] {
  const columns = useGridColumns() || [];
  columns.splice(2, 0, {
    field: 'projectId',
    title: '项目',
    minWidth: 160,
    formatter: ({ row }) => projectNames.value[row.projectId] || '-',
  });
  columns.splice(3, 0, {
    field: 'warehouseId',
    title: '现场仓',
    minWidth: 140,
    formatter: ({ row }) => warehouseNames.value[row.warehouseId] || '-',
  });
  return columns;
}

const [Grid, gridApi] = useVbenVxeGrid({
  formOptions: {
    schema: useGridFormSchema(),
  },
  gridOptions: {
    columns: buildGridColumns(),
    height: 'auto',
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          return await getOwnerSuppliedInPage({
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
  } as VxeTableGridOptions<ErpOwnerSuppliedInApi.OwnerSuppliedIn>,
  gridEvents: {
    checkboxAll: handleRowCheckboxChange,
    checkboxChange: handleRowCheckboxChange,
  },
});
</script>

<template>
  <Page auto-content-height>
    <FormModal @success="handleRefresh" />
    <Grid table-title="甲供入库">
      <template #toolbar-tools>
        <TableAction
          :actions="[
            {
              label: $t('ui.actionTitle.create', ['甲供入库单']),
              type: 'primary',
              icon: ACTION_ICON.ADD,
              auth: ['erp:owner-supplied:create'],
              onClick: handleCreate,
            },
            {
              label: '批量删除',
              type: 'primary',
              danger: true,
              disabled: isEmpty(checkedIds),
              icon: ACTION_ICON.DELETE,
              auth: ['erp:owner-supplied:delete'],
              popConfirm: {
                title: '是否删除所选中数据？',
                confirm: handleDelete.bind(null, checkedIds),
              },
            },
          ]"
        />
      </template>
      <template #actions="{ row }">
        <TableAction
          :actions="[
            {
              label: $t('common.detail'),
              type: 'link',
              icon: ACTION_ICON.VIEW,
              auth: ['erp:owner-supplied:query'],
              onClick: handleDetail.bind(null, row),
            },
            {
              label: $t('common.edit'),
              type: 'link',
              icon: ACTION_ICON.EDIT,
              auth: ['erp:owner-supplied:update'],
              ifShow: () => row.status !== 20,
              onClick: handleEdit.bind(null, row),
            },
            {
              label: row.status === 20 ? '反审核' : '审核',
              type: 'link',
              icon: ACTION_ICON.AUDIT,
              auth: ['erp:owner-supplied:update-status'],
              popConfirm: {
                title: `确认${row.status === 20 ? '反审核' : '审核'}${row.no}吗？`,
                confirm: handleUpdateStatus.bind(
                  null,
                  row,
                  row.status === 20 ? 10 : 20,
                ),
              },
            },
            {
              label: $t('common.delete'),
              type: 'link',
              danger: true,
              icon: ACTION_ICON.DELETE,
              auth: ['erp:owner-supplied:delete'],
              ifShow: () => row.status !== 20,
              popConfirm: {
                title: $t('ui.actionMessage.deleteConfirm', [row.no]),
                confirm: handleDelete.bind(null, [row.id!]),
              },
            },
          ]"
        />
      </template>
    </Grid>
  </Page>
</template>
