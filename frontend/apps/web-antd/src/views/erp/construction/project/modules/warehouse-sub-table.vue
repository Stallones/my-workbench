<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { nextTick, ref, watch } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  deleteProjectWarehouse,
  getProjectWarehouseListByProjectId,
} from '#/api/erp/construction/project';
import { $t } from '#/locales';

import WarehouseForm from './warehouse-form.vue';

const props = defineProps<{ projectId?: number }>();

const currentRows = ref<ErpConstructionProjectApi.ProjectWarehouse[]>([]);

const [WarehouseFormModal, warehouseFormModalApi] = useVbenModal({
  connectedComponent: WarehouseForm,
  destroyOnClose: true,
});

const gridColumns: VxeTableGridOptions<ErpConstructionProjectApi.ProjectWarehouse>['columns'] =
  [
    {
      field: 'warehouseId',
      title: '仓库编号',
      width: 110,
    },
    {
      field: 'warehouseName',
      title: '仓库名称',
      minWidth: 180,
    },
    {
      field: 'isDefault',
      title: '默认仓',
      width: 110,
      slots: { default: 'isDefault' },
    },
    {
      field: 'remark',
      title: '备注',
      minWidth: 160,
      showOverflow: 'tooltip',
    },
    {
      field: 'createTime',
      title: '关联时间',
      width: 180,
      formatter: 'formatDateTime',
    },
    {
      title: '操作',
      width: 120,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: gridColumns,
    height: 'auto',
    pagerConfig: {
      enabled: false,
    },
    rowConfig: {
      keyField: 'id',
      isHover: true,
    },
    toolbarConfig: {
      refresh: true,
      custom: true,
      zoom: false,
      search: false,
    },
  } as VxeTableGridOptions<ErpConstructionProjectApi.ProjectWarehouse>,
});

/** 刷新项目现场仓列表 */
async function handleRefresh() {
  if (!props.projectId) {
    currentRows.value = [];
    await gridApi.grid.loadData([]);
    return;
  }
  const list = await getProjectWarehouseListByProjectId(props.projectId);
  currentRows.value = list;
  await gridApi.grid.loadData(list);
}

function handleCreate() {
  if (!props.projectId) {
    message.warning('请先选择项目');
    return;
  }
  warehouseFormModalApi
    .setData({
      projectId: props.projectId,
      existingWarehouseIds: currentRows.value.map((item) => item.warehouseId),
      hasDefault: currentRows.value.some((item) => item.isDefault),
    })
    .open();
}

async function handleDelete(row: ErpConstructionProjectApi.ProjectWarehouse) {
  if (!row.id) {
    return;
  }
  const label = row.warehouseName || `仓库#${row.warehouseId}`;
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [label]),
    duration: 0,
  });
  try {
    await deleteProjectWarehouse(row.id);
    message.success($t('ui.actionMessage.deleteSuccess', [label]));
    await handleRefresh();
  } finally {
    hideLoading();
  }
}

watch(
  () => props.projectId,
  async (val) => {
    await nextTick();
    if (!val) {
      currentRows.value = [];
      await gridApi.grid.loadData([]);
      return;
    }
    await handleRefresh();
  },
  { immediate: true },
);
</script>

<template>
  <div class="flex h-full min-h-0 flex-col">
    <WarehouseFormModal @success="handleRefresh" />
    <div class="min-h-0 flex-1">
      <Grid table-title="项目现场仓">
        <template #toolbar-tools>
          <TableAction
            :actions="[
              {
                label: '关联现场仓',
                type: 'primary',
                icon: ACTION_ICON.ADD,
                auth: ['erp:project-warehouse:create'],
                onClick: handleCreate,
              },
            ]"
          />
        </template>
        <template #isDefault="{ row }">
          <Tag v-if="row.isDefault" color="blue">默认</Tag>
          <Tag v-else>否</Tag>
        </template>
        <template #empty>
          <div class="py-10 text-center text-gray-500">
            {{
              projectId
                ? '当前项目暂未绑定现场仓，请点击右上角「关联现场仓」'
                : '请先选择项目'
            }}
          </div>
        </template>
        <template #actions="{ row }">
          <TableAction
            :actions="[
              {
                label: '解除关联',
                type: 'link',
                danger: true,
                icon: ACTION_ICON.DELETE,
                auth: ['erp:project-warehouse:delete'],
                popConfirm: {
                  title: `确认解除现场仓「${row.warehouseName || row.warehouseId}」的关联吗？`,
                  confirm: handleDelete.bind(null, row),
                },
              },
            ]"
          />
        </template>
      </Grid>
    </div>
  </div>
</template>
