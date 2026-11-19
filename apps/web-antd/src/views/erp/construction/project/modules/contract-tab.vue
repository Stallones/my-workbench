<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';

import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { onMounted, ref, watch } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message, Table } from 'ant-design-vue';

import { ACTION_ICON, TableAction } from '#/adapter/vxe-table';
import {
  deleteContract,
  getContractListByProjectId,
} from '#/api/erp/construction/project';
import { DictTag } from '#/components/dict-tag';
import { $t } from '#/locales';

import {
  ERP_PROJECT_DICT,
  formatMoney,
  formatPercent,
  toDateString,
} from '../constants';
import ContractForm from './contract-form.vue';

const props = defineProps<{ projectId: number }>();

const loading = ref(false);
const list = ref<ErpConstructionProjectApi.Contract[]>([]);

const [ContractFormModal, contractFormModalApi] = useVbenModal({
  connectedComponent: ContractForm,
  destroyOnClose: true,
});

const columns: TableColumnsType<ErpConstructionProjectApi.Contract> = [
  { title: '合同编号', dataIndex: 'no', key: 'no', width: 150 },
  { title: '合同名称', dataIndex: 'name', key: 'name', width: 200 },
  {
    title: '合同类型',
    dataIndex: 'contractType',
    key: 'contractType',
    width: 100,
  },
  { title: '对方类型', dataIndex: 'partyType', key: 'partyType', width: 100 },
  { title: '合同对方', dataIndex: 'partyName', key: 'partyName', width: 160 },
  {
    title: '合同金额',
    dataIndex: 'contractAmount',
    key: 'contractAmount',
    width: 120,
    align: 'right',
  },
  {
    title: '质保金比例',
    dataIndex: 'retentionRate',
    key: 'retentionRate',
    width: 110,
    align: 'right',
  },
  {
    title: '开始日期',
    dataIndex: 'startDate',
    key: 'startDate',
    width: 110,
    customRender: ({ text }) => toDateString(text) ?? '-',
  },
  {
    title: '结束日期',
    dataIndex: 'endDate',
    key: 'endDate',
    width: 110,
    customRender: ({ text }) => toDateString(text) ?? '-',
  },
  { title: '状态', dataIndex: 'status', key: 'status', width: 90 },
  { title: '操作', key: 'actions', width: 120 },
];

async function loadData() {
  if (!props.projectId) {
    return;
  }
  loading.value = true;
  try {
    list.value = await getContractListByProjectId(props.projectId);
  } finally {
    loading.value = false;
  }
}

function handleCreate() {
  contractFormModalApi.setData({ projectId: props.projectId }).open();
}

function handleEdit(row: Record<string, any>) {
  const contract = row as ErpConstructionProjectApi.Contract;
  contractFormModalApi.setData({ projectId: props.projectId, contract }).open();
}

async function handleDelete(row: Record<string, any>) {
  const contract = row as ErpConstructionProjectApi.Contract;
  if (!contract.id) {
    return;
  }
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [contract.name]),
    duration: 0,
  });
  try {
    await deleteContract(contract.id);
    message.success($t('ui.actionMessage.deleteSuccess', [contract.name]));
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
    <ContractFormModal @success="loadData" />
    <div class="mb-3 flex justify-end">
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
        <template v-if="column.key === 'contractType'">
          <DictTag
            :type="ERP_PROJECT_DICT.CONTRACT_TYPE"
            :value="record.contractType"
          />
        </template>
        <template v-else-if="column.key === 'partyType'">
          <DictTag
            :type="ERP_PROJECT_DICT.CONTRACT_PARTY_TYPE"
            :value="record.partyType"
          />
        </template>
        <template v-else-if="column.key === 'contractAmount'">
          {{ formatMoney(record.contractAmount) }}
        </template>
        <template v-else-if="column.key === 'retentionRate'">
          {{ formatPercent(record.retentionRate) }}
        </template>
        <template v-else-if="column.key === 'status'">
          <DictTag
            :type="ERP_PROJECT_DICT.CONTRACT_STATUS"
            :value="record.status"
          />
        </template>
        <template v-else-if="column.key === 'actions'">
          <TableAction
            :actions="[
              {
                label: $t('common.edit'),
                type: 'link',
                icon: ACTION_ICON.EDIT,
                auth: ['erp:contract:update'],
                onClick: handleEdit.bind(null, record),
              },
              {
                label: $t('common.delete'),
                type: 'link',
                danger: true,
                icon: ACTION_ICON.DELETE,
                auth: ['erp:contract:delete'],
                popConfirm: {
                  title: $t('ui.actionMessage.deleteConfirm', [record.name]),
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
