<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';

import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { onMounted, ref, watch } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message, Table, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction } from '#/adapter/vxe-table';
import {
  deleteProjectWarehouse,
  getProjectWarehousePage,
} from '#/api/erp/construction/project';
import { $t } from '#/locales';

import WarehouseForm from './warehouse-form.vue';

const props = defineProps<{ projectId: number }>();

const loading = ref(false);
const list = ref<ErpConstructionProjectApi.ProjectWarehouse[]>([]);

const [WarehouseFormModal, warehouseFormModalApi] = useVbenModal({
  connectedComponent: WarehouseForm,
  destroyOnClose: true,
});

const columns: TableColumnsType<ErpConstructionProjectApi.ProjectWarehouse> = [
  {
    title: '仓库',
    dataIndex: 'warehouseName',
    key: 'warehouseName',
    width: 200,
  },
  { title: '默认仓库', dataIndex: 'isDefault', key: 'isDefault', width: 110 },
  { title: '备注', dataIndex: 'remark', key: 'remark' },
  { title: '操作', key: 'actions', width: 100 },
];

async function loadData() {
  if (!props.projectId) {
    return;
  }
  loading.value = true;
  try {
    const result = await getProjectWarehousePage({
      pageNo: 1,
      pageSize: 100,
      projectId: props.projectId,
    });
    list.value = result.list;
  } finally {
    loading.value = false;
  }
}

function handleCreate() {
  warehouseFormModalApi.setData({ projectId: props.projectId }).open();
}

async function handleDelete(row: Record<string, any>) {
  const mapping = row as ErpConstructionProjectApi.ProjectWarehouse;
  if (!mapping.id) {
    return;
  }
  const name = mapping.warehouseName || mapping.warehouseId;
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [name]),
    duration: 0,
  });
  try {
    await deleteProjectWarehouse(mapping.id);
    message.success($t('ui.actionMessage.deleteSuccess', [name]));
    await loadData();
  } finally {
    hideLoading();
  }
}

onMounted(loadData);
watch(() => props.projectId, loadData);
</script>

<template>
  <div>
    <WarehouseFormModal @success="loadData" />
    <div class="mb-3 flex justify-end">
      <TableAction
        :actions="[
          {
            label: '新增项目仓',
            type: 'primary',
            icon: ACTION_ICON.ADD,
            auth: ['erp:project-warehouse:create'],
            onClick: handleCreate,
          },
        ]"
      />
    </div>
    <Table
      :columns="columns"
      :data-source="list"
      :loading="loading"
      :pagination="false"
      row-key="id"
      size="small"
    >
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'warehouseName'">
          {{ record.warehouseName || record.warehouseId }}
        </template>
        <template v-else-if="column.key === 'isDefault'">
          <Tag :color="record.isDefault ? 'blue' : 'default'">
            {{ record.isDefault ? '是' : '否' }}
          </Tag>
        </template>
        <template v-else-if="column.key === 'actions'">
          <TableAction
            :actions="[
              {
                label: $t('common.delete'),
                type: 'link',
                danger: true,
                icon: ACTION_ICON.DELETE,
                auth: ['erp:project-warehouse:delete'],
                popConfirm: {
                  title: $t('ui.actionMessage.deleteConfirm', [
                    record.warehouseName || record.warehouseId,
                  ]),
                  confirm: handleDelete.bind(null, record),
                },
              },
            ]"
          />
        </template>
      </template>
    </Table>
  </div>
</template>
