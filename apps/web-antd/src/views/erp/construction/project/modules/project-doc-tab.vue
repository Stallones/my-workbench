<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';

import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { onMounted, ref, watch } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message, Table } from 'ant-design-vue';

import { ACTION_ICON, TableAction } from '#/adapter/vxe-table';
import {
  deleteProjectDoc,
  getProjectDocPage,
} from '#/api/erp/construction/project';
import { $t } from '#/locales';

import ProjectDocForm from './project-doc-form.vue';

const props = defineProps<{ projectId: number }>();

const loading = ref(false);
const list = ref<ErpConstructionProjectApi.ProjectDoc[]>([]);

const [ProjectDocFormModal, projectDocFormModalApi] = useVbenModal({
  connectedComponent: ProjectDocForm,
  destroyOnClose: true,
});

const columns: TableColumnsType<ErpConstructionProjectApi.ProjectDoc> = [
  { title: '单据类型', dataIndex: 'bizType', key: 'bizType', width: 140 },
  { title: '单据号', dataIndex: 'bizNo', key: 'bizNo', width: 180 },
  { title: '单据编号', dataIndex: 'bizId', key: 'bizId', width: 120 },
  { title: '备注', dataIndex: 'remark', key: 'remark' },
  { title: '创建时间', dataIndex: 'createTime', key: 'createTime', width: 180 },
  { title: '操作', key: 'actions', width: 100 },
];

async function loadData() {
  if (!props.projectId) {
    return;
  }
  loading.value = true;
  try {
    const result = await getProjectDocPage({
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
  projectDocFormModalApi.setData({ projectId: props.projectId }).open();
}

async function handleDelete(row: Record<string, any>) {
  const projectDoc = row as ErpConstructionProjectApi.ProjectDoc;
  if (!projectDoc.id) {
    return;
  }
  const name = projectDoc.bizNo || `${projectDoc.bizType}/${projectDoc.bizId}`;
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [name]),
    duration: 0,
  });
  try {
    await deleteProjectDoc(projectDoc.id);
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
    <ProjectDocFormModal @success="loadData" />
    <div class="mb-3 flex justify-end">
      <TableAction
        :actions="[
          {
            label: '新增 ERP 单据关联',
            type: 'primary',
            icon: ACTION_ICON.ADD,
            auth: ['erp:project-doc:create'],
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
        <template v-if="column.key === 'actions'">
          <TableAction
            :actions="[
              {
                label: $t('common.delete'),
                type: 'link',
                danger: true,
                icon: ACTION_ICON.DELETE,
                auth: ['erp:project-doc:delete'],
                popConfirm: {
                  title: $t('ui.actionMessage.deleteConfirm', [
                    record.bizNo || record.bizType,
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
