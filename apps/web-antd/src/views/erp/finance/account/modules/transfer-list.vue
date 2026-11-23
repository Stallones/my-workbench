<script lang="ts" setup>
import type { TableColumnsType, TablePaginationConfig } from 'ant-design-vue';

import type { ErpAccountApi } from '#/api/erp/finance/account';

import { computed, reactive, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message, Table, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction } from '#/adapter/vxe-table';
import {
  getAccountSimpleList,
  getAccountTransferPage,
  voidAccountTransfer,
} from '#/api/erp/finance/account';
import { formatMoney } from '#/views/erp/construction/finance/constants';
import { toDateString } from '#/views/erp/construction/finance/owner-constants';

import TransferForm from './transfer-form.vue';

const emit = defineEmits(['success']);

/** 转账状态：10 已生效，40 已作废 */
const TRANSFER_STATUS = {
  EFFECTIVE: 10,
  VOIDED: 40,
} as const;

const loading = ref(false);
const transfers = ref<ErpAccountApi.AccountTransfer[]>([]);
const accountNameMap = ref<Record<number, string>>({});
const page = reactive({
  current: 1,
  pageSize: 20,
  total: 0,
});

const pagination = computed<TablePaginationConfig>(() => ({
  current: page.current,
  pageSize: page.pageSize,
  total: page.total,
  showSizeChanger: true,
  showTotal: (total) => `共 ${total} 条`,
}));

const columns: TableColumnsType<ErpAccountApi.AccountTransfer> = [
  { title: '单号', dataIndex: 'no', key: 'no', width: 160 },
  {
    title: '日期',
    dataIndex: 'transferDate',
    key: 'transferDate',
    width: 110,
    customRender: ({ text }) => toDateString(text) ?? '-',
  },
  {
    title: '转出账户',
    dataIndex: 'fromAccountName',
    key: 'fromAccountName',
    width: 140,
    customRender: ({ record }) =>
      getAccountName(record.fromAccountId, record.fromAccountName),
  },
  {
    title: '转入账户',
    dataIndex: 'toAccountName',
    key: 'toAccountName',
    width: 140,
    customRender: ({ record }) =>
      getAccountName(record.toAccountId, record.toAccountName),
  },
  {
    title: '金额',
    dataIndex: 'amount',
    key: 'amount',
    width: 130,
    align: 'right',
    customRender: ({ text }) => formatMoney(text),
  },
  { title: '备注', dataIndex: 'remark', key: 'remark' },
  { title: '状态', dataIndex: 'status', key: 'status', width: 100 },
  { title: '操作', key: 'actions', width: 100 },
];

/** 优先使用后端返回的账户名称，缺失时回退到账户精简列表 */
function getAccountName(accountId?: number, accountName?: string): string {
  if (accountName) {
    return accountName;
  }
  if (accountId === null || accountId === undefined) {
    return '-';
  }
  return accountNameMap.value[accountId] ?? String(accountId);
}

/** 加载转账列表 */
async function loadData() {
  loading.value = true;
  try {
    const [result, accounts] = await Promise.all([
      getAccountTransferPage({
        pageNo: page.current,
        pageSize: page.pageSize,
      }),
      getAccountSimpleList().catch(() => []),
    ]);
    transfers.value = result?.list ?? [];
    page.total = result?.total ?? 0;
    const nameMap: Record<number, string> = {};
    for (const item of accounts ?? []) {
      if (item.id !== undefined) {
        nameMap[item.id] = item.name;
      }
    }
    accountNameMap.value = nameMap;
  } finally {
    loading.value = false;
  }
}

/** 翻页 */
function handleTableChange(paginationConfig: TablePaginationConfig) {
  page.current = paginationConfig.current ?? 1;
  page.pageSize = paginationConfig.pageSize ?? 20;
  loadData();
}

/** 新增转账 */
function handleCreate() {
  formModalApi.setData({}).open();
}

/** 转账保存成功：刷新列表并通知账户页刷新余额 */
async function handleSaved() {
  page.current = 1;
  await loadData();
  emit('success');
}

/** 作废转账 */
async function handleVoid(
  row: ErpAccountApi.AccountTransfer | Record<string, any>,
) {
  const transfer = row as ErpAccountApi.AccountTransfer;
  if (!transfer.id) {
    return;
  }
  const hideLoading = message.loading({
    content: '作废中...',
    duration: 0,
  });
  try {
    await voidAccountTransfer(transfer.id);
    message.success('作废成功');
    await loadData();
    emit('success');
  } finally {
    hideLoading();
  }
}

const [Modal, modalApi] = useVbenModal({
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      transfers.value = [];
      accountNameMap.value = {};
      page.current = 1;
      page.total = 0;
      return;
    }
    modalApi.lock();
    try {
      await loadData();
    } finally {
      modalApi.unlock();
    }
  },
});

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: TransferForm,
  destroyOnClose: true,
});
</script>

<template>
  <Modal title="账户转账" class="w-2/3" :show-confirm-button="false">
    <FormModal @success="handleSaved" />
    <div class="mb-3 flex justify-end">
      <TableAction
        :actions="[
          {
            label: '新增转账',
            type: 'primary',
            icon: ACTION_ICON.ADD,
            auth: ['erp:account:transfer:create'],
            onClick: handleCreate,
          },
        ]"
      />
    </div>
    <Table
      :columns="columns"
      :data-source="transfers"
      :loading="loading"
      :pagination="pagination"
      row-key="id"
      size="small"
      @change="handleTableChange"
    >
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'status'">
          <Tag v-if="record.status === TRANSFER_STATUS.EFFECTIVE" color="green">
            已生效
          </Tag>
          <Tag v-else color="red">已作废</Tag>
        </template>
        <template v-else-if="column.key === 'actions'">
          <TableAction
            :actions="[
              {
                label: '作废',
                type: 'link',
                danger: true,
                icon: ACTION_ICON.CLOSE,
                auth: ['erp:account:transfer:void'],
                ifShow: () => record.status === TRANSFER_STATUS.EFFECTIVE,
                popConfirm: {
                  title: `确认要作废转账单 ${record.no ?? record.id} 吗？`,
                  confirm: handleVoid.bind(null, record),
                },
              },
            ]"
          />
        </template>
      </template>
    </Table>
  </Modal>
</template>
