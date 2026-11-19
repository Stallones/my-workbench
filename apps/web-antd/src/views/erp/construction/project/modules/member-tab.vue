<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';

import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { onMounted, ref, watch } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message, Table } from 'ant-design-vue';

import { ACTION_ICON, TableAction } from '#/adapter/vxe-table';
import {
  deleteProjectMember,
  getProjectMemberPage,
} from '#/api/erp/construction/project';
import { DictTag } from '#/components/dict-tag';
import { $t } from '#/locales';

import { ERP_PROJECT_DICT, toDateString } from '../constants';
import MemberForm from './member-form.vue';

const props = defineProps<{ projectId: number }>();

const loading = ref(false);
const list = ref<ErpConstructionProjectApi.ProjectMember[]>([]);

const [MemberFormModal, memberFormModalApi] = useVbenModal({
  connectedComponent: MemberForm,
  destroyOnClose: true,
});

const columns: TableColumnsType<ErpConstructionProjectApi.ProjectMember> = [
  { title: '用户', dataIndex: 'userName', key: 'userName', width: 160 },
  { title: '成员角色', dataIndex: 'roleType', key: 'roleType', width: 110 },
  {
    title: '开始日期',
    dataIndex: 'startDate',
    key: 'startDate',
    width: 120,
    customRender: ({ text }) => toDateString(text) ?? '-',
  },
  {
    title: '结束日期',
    dataIndex: 'endDate',
    key: 'endDate',
    width: 120,
    customRender: ({ text }) => toDateString(text) ?? '-',
  },
  { title: '备注', dataIndex: 'remark', key: 'remark' },
  { title: '操作', key: 'actions', width: 100 },
];

async function loadData() {
  if (!props.projectId) {
    return;
  }
  loading.value = true;
  try {
    const result = await getProjectMemberPage({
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
  memberFormModalApi.setData({ projectId: props.projectId }).open();
}

async function handleDelete(row: Record<string, any>) {
  const member = row as ErpConstructionProjectApi.ProjectMember;
  if (!member.id) {
    return;
  }
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [
      member.userName || member.userId,
    ]),
    duration: 0,
  });
  try {
    await deleteProjectMember(member.id);
    message.success(
      $t('ui.actionMessage.deleteSuccess', [member.userName || member.userId]),
    );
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
    <MemberFormModal @success="loadData" />
    <div class="mb-3 flex justify-end">
      <TableAction
        :actions="[
          {
            label: '新增成员',
            type: 'primary',
            icon: ACTION_ICON.ADD,
            auth: ['erp:project-member:create'],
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
        <template v-if="column.key === 'userName'">
          {{ record.userName || record.userId }}
        </template>
        <template v-else-if="column.key === 'roleType'">
          <DictTag
            :type="ERP_PROJECT_DICT.PROJECT_MEMBER_ROLE"
            :value="record.roleType"
          />
        </template>
        <template v-else-if="column.key === 'actions'">
          <TableAction
            :actions="[
              {
                label: $t('common.delete'),
                type: 'link',
                danger: true,
                icon: ACTION_ICON.DELETE,
                auth: ['erp:project-member:delete'],
                popConfirm: {
                  title: $t('ui.actionMessage.deleteConfirm', [
                    record.userName || record.userId,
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
