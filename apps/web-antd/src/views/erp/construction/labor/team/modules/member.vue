<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';

import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message, Table, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction } from '#/adapter/vxe-table';
import {
  deleteTeamMember,
  getTeamMemberList,
} from '#/api/erp/construction/labor';
import { $t } from '#/locales';

import { toDateString } from '../../constants';
import MemberForm from './member-form.vue';

const teamId = ref<number>();
const teamName = ref('');
const loading = ref(false);
const list = ref<ErpConstructionLaborApi.TeamMember[]>([]);

const [MemberFormModal, memberFormModalApi] = useVbenModal({
  connectedComponent: MemberForm,
  destroyOnClose: true,
});

const columns: TableColumnsType<ErpConstructionLaborApi.TeamMember> = [
  { title: '工人', dataIndex: 'workerName', key: 'workerName', width: 140 },
  {
    title: '加入日期',
    dataIndex: 'joinDate',
    key: 'joinDate',
    width: 120,
    customRender: ({ text }) => toDateString(text) ?? '-',
  },
  {
    title: '离开日期',
    dataIndex: 'leaveDate',
    key: 'leaveDate',
    width: 120,
    customRender: ({ text }) => toDateString(text) ?? '-',
  },
  { title: '班组长', dataIndex: 'isLeader', key: 'isLeader', width: 100 },
  { title: '备注', dataIndex: 'remark', key: 'remark' },
  { title: '操作', key: 'actions', width: 100 },
];

async function loadData() {
  if (!teamId.value) {
    return;
  }
  loading.value = true;
  try {
    list.value = await getTeamMemberList({ teamId: teamId.value });
  } finally {
    loading.value = false;
  }
}

function handleCreate() {
  memberFormModalApi
    .setData({ teamId: teamId.value, teamName: teamName.value })
    .open();
}

async function handleDelete(row: Record<string, any>) {
  const member = row as ErpConstructionLaborApi.TeamMember;
  if (!member.id) {
    return;
  }
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [member.workerName]),
    duration: 0,
  });
  try {
    await deleteTeamMember(member.id);
    message.success($t('ui.actionMessage.deleteSuccess', [member.workerName]));
    await loadData();
  } finally {
    hideLoading();
  }
}

const [Modal, modalApi] = useVbenModal({
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      teamId.value = undefined;
      teamName.value = '';
      list.value = [];
      return;
    }
    const data = modalApi.getData() as {
      teamId: number;
      teamName?: string;
    };
    teamId.value = data?.teamId;
    teamName.value = data?.teamName ?? '';
    await loadData();
  },
});
</script>

<template>
  <Modal
    :title="teamName ? `班组成员 - ${teamName}` : '班组成员'"
    class="w-2/3"
    :show-cancel-button="false"
    :show-confirm-button="false"
  >
    <MemberFormModal @success="loadData" />
    <div class="mb-3 flex justify-end">
      <TableAction
        :actions="[
          {
            label: '新增成员',
            type: 'primary',
            icon: ACTION_ICON.ADD,
            auth: ['erp:team:create'],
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
        <template v-if="column.key === 'workerName'">
          {{ record.workerName || record.workerId }}
        </template>
        <template v-else-if="column.key === 'isLeader'">
          <Tag v-if="record.isLeader" color="blue">是</Tag>
          <Tag v-else>否</Tag>
        </template>
        <template v-else-if="column.key === 'actions'">
          <TableAction
            :actions="[
              {
                label: $t('common.delete'),
                type: 'link',
                danger: true,
                icon: ACTION_ICON.DELETE,
                auth: ['erp:team:delete'],
                popConfirm: {
                  title: $t('ui.actionMessage.deleteConfirm', [
                    record.workerName || record.workerId,
                  ]),
                  confirm: handleDelete.bind(null, record),
                },
              },
            ]"
          />
        </template>
      </template>
    </Table>
  </Modal>
</template>
