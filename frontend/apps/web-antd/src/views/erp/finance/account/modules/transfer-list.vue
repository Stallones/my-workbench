<script lang="ts" setup>
import type { TableColumnsType, TablePaginationConfig } from 'ant-design-vue';

import type { ErpAccountApi } from '#/api/erp/finance/account';

import { computed, reactive, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Button, Input, message, Select, Table, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction } from '#/adapter/vxe-table';
import {
  getAccountSimpleList,
  getAccountTransferPage,
  voidAccountTransfer,
} from '#/api/erp/finance/account';
import { formatMoney } from '#/views/erp/construction/finance/constants';
import { toDateString } from '#/views/erp/construction/finance/owner-constants';

import {
  formatAccountBankSubtitle,
  getTransferFlowTag,
} from '../bank-helpers';
import TransferDetailModal from './transfer-detail-modal.vue';
import TransferForm from './transfer-form.vue';

const emit = defineEmits(['success']);

/** 转账状态：10 已生效 */
const TRANSFER_STATUS = {
  EFFECTIVE: 10,
} as const;

const loading = ref(false);
const transfers = ref<ErpAccountApi.AccountTransfer[]>([]);
const accounts = ref<ErpAccountApi.Account[]>([]);
const accountMap = ref<Record<number, ErpAccountApi.Account>>({});
const filters = reactive<{
  bankTxnNo?: string;
  fromAccountId?: number;
  no?: string;
  purpose?: string;
  toAccountId?: number;
}>({});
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

const accountSelectOptions = computed(() =>
  accounts.value.map((item) => ({
    label: item.name,
    value: item.id!,
  })),
);

const columns: TableColumnsType<ErpAccountApi.AccountTransfer> = [
  { title: '单号', dataIndex: 'no', key: 'no', width: 155 },
  {
    title: '日期',
    dataIndex: 'transferDate',
    key: 'transferDate',
    width: 102,
    customRender: ({ text }) => toDateString(text) ?? '-',
  },
  {
    title: '类型',
    key: 'flow',
    width: 112,
  },
  {
    title: '转出账户',
    key: 'fromAccount',
    width: 170,
  },
  {
    title: '转入账户',
    key: 'toAccount',
    width: 170,
  },
  {
    title: '转账金额（元）',
    dataIndex: 'amount',
    key: 'amount',
    width: 125,
    align: 'right',
    customRender: ({ text }) => formatMoney(text),
  },
  {
    title: '手续费（元）',
    dataIndex: 'feeAmount',
    key: 'feeAmount',
    width: 105,
    align: 'right',
    customRender: ({ text }) =>
      Number(text ?? 0) > 0 ? formatMoney(text) : '-',
  },
  {
    title: '用途',
    dataIndex: 'purpose',
    key: 'purpose',
    width: 100,
    customRender: ({ text }) => text || '-',
  },
  {
    title: '银行流水号',
    dataIndex: 'bankTxnNo',
    key: 'bankTxnNo',
    width: 145,
    ellipsis: true,
    customRender: ({ text }) => text || '-',
  },
  {
    title: '回单',
    key: 'receipts',
    width: 68,
    align: 'center',
  },
  { title: '状态', dataIndex: 'status', key: 'status', width: 82 },
  { title: '操作', key: 'actions', width: 135, fixed: 'right' },
];

/** 优先使用后端返回的快照银行信息，缺失时回退到账户当前档案 */
function getAccountSub(
  accountId: number | undefined,
  bankName?: string,
  bankAccountNo?: string,
): string {
  const snapshotSub = formatAccountBankSubtitle({ bankName, bankAccountNo });
  if (snapshotSub) {
    return snapshotSub;
  }
  if (accountId !== undefined && accountMap.value[accountId]) {
    return formatAccountBankSubtitle(accountMap.value[accountId]);
  }
  return '';
}

function getAccountName(accountId?: number, accountName?: string): string {
  if (accountName) {
    return accountName;
  }
  if (accountId === null || accountId === undefined) {
    return '-';
  }
  return accountMap.value[accountId]?.name ?? String(accountId);
}

/** 加载转账列表 */
async function loadData() {
  loading.value = true;
  try {
    const [result, accountList] = await Promise.all([
      getAccountTransferPage({
        pageNo: page.current,
        pageSize: page.pageSize,
        no: filters.no?.trim() || undefined,
        bankTxnNo: filters.bankTxnNo?.trim() || undefined,
        purpose: filters.purpose?.trim() || undefined,
        fromAccountId: filters.fromAccountId,
        toAccountId: filters.toAccountId,
      }),
      getAccountSimpleList().catch(() => []),
    ]);
    transfers.value = result?.list ?? [];
    page.total = result?.total ?? 0;
    accounts.value = accountList ?? [];
    const nextMap: Record<number, ErpAccountApi.Account> = {};
    for (const item of accounts.value) {
      if (item.id !== undefined) {
        nextMap[item.id] = item;
      }
    }
    accountMap.value = nextMap;
  } finally {
    loading.value = false;
  }
}

function handleSearch() {
  page.current = 1;
  void loadData();
}

function handleReset() {
  filters.no = undefined;
  filters.bankTxnNo = undefined;
  filters.purpose = undefined;
  filters.fromAccountId = undefined;
  filters.toAccountId = undefined;
  page.current = 1;
  void loadData();
}

/** 翻页 */
function handleTableChange(paginationConfig: TablePaginationConfig) {
  page.current = paginationConfig.current ?? 1;
  page.pageSize = paginationConfig.pageSize ?? 20;
  void loadData();
}

/** 新增转账 */
function handleCreate() {
  formModalApi.setData({}).open();
}

/** 查看详情 */
function handleDetail(row: Record<string, any>) {
  const transfer = row as ErpAccountApi.AccountTransfer;
  if (!transfer.id) {
    return;
  }
  detailModalApi.setData({ id: transfer.id }).open();
}

/** 转账保存成功：刷新列表并通知账户页刷新余额 */
async function handleSaved() {
  page.current = 1;
  await loadData();
  emit('success');
}

/** 撤回删除转账 */
async function handleWithdrawDelete(
  row: ErpAccountApi.AccountTransfer | Record<string, any>,
) {
  const transfer = row as ErpAccountApi.AccountTransfer;
  if (!transfer.id) {
    return;
  }
  const hideLoading = message.loading({
    content: '撤回删除中...',
    duration: 0,
  });
  try {
    await voidAccountTransfer(transfer.id);
    message.success('已撤回删除，账户余额已恢复');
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
      accounts.value = [];
      accountMap.value = {};
      page.current = 1;
      page.total = 0;
      handleReset();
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

const [DetailModal, detailModalApi] = useVbenModal({
  connectedComponent: TransferDetailModal,
  destroyOnClose: true,
});
</script>

<template>
  <Modal
    title="账户转账"
    class="w-[1140px] max-w-[95vw]"
    :show-confirm-button="false"
  >
    <FormModal @success="handleSaved" />
    <DetailModal />
    <div class="mb-3 flex flex-wrap items-center justify-between gap-2">
      <div class="flex flex-wrap items-center gap-2">
        <Input
          v-model:value="filters.no"
          allow-clear
          placeholder="转账单号"
          class="w-[140px]"
          size="small"
          @press-enter="handleSearch"
        />
        <Input
          v-model:value="filters.bankTxnNo"
          allow-clear
          placeholder="银行流水号"
          class="w-[140px]"
          size="small"
          @press-enter="handleSearch"
        />
        <Input
          v-model:value="filters.purpose"
          allow-clear
          placeholder="用途"
          class="w-[110px]"
          size="small"
          @press-enter="handleSearch"
        />
        <Select
          v-model:value="filters.fromAccountId"
          :options="accountSelectOptions"
          allow-clear
          show-search
          placeholder="转出账户"
          class="w-[140px]"
          size="small"
        />
        <Select
          v-model:value="filters.toAccountId"
          :options="accountSelectOptions"
          allow-clear
          show-search
          placeholder="转入账户"
          class="w-[140px]"
          size="small"
        />
        <Button size="small" type="primary" ghost @click="handleSearch">
          查询
        </Button>
        <Button size="small" @click="handleReset">重置</Button>
      </div>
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
      :scroll="{ x: 1380 }"
      row-key="id"
      size="small"
      @change="handleTableChange"
    >
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'flow'">
          <div class="flex flex-wrap items-center gap-1">
            <Tag
              v-if="getTransferFlowTag(record.fromAccountType, record.toAccountType)"
              :color="
                getTransferFlowTag(record.fromAccountType, record.toAccountType)
                  ?.color
              "
              class="!mr-0"
            >
              {{
                getTransferFlowTag(record.fromAccountType, record.toAccountType)
                  ?.label
              }}
            </Tag>
            <Tag
              v-if="record.crossBank === true"
              color="purple"
              class="!mr-0"
            >
              跨行
            </Tag>
            <Tag
              v-else-if="record.crossBank === false"
              color="geekblue"
              class="!mr-0"
            >
              同行
            </Tag>
          </div>
        </template>
        <template v-else-if="column.key === 'fromAccount'">
          <div class="leading-tight">
            <div class="font-medium">
              {{ getAccountName(record.fromAccountId, record.fromAccountName) }}
            </div>
            <div class="text-xs text-muted-foreground">
              {{
                getAccountSub(
                  record.fromAccountId,
                  record.fromBankName,
                  record.fromBankAccountNo,
                ) || '-'
              }}
            </div>
          </div>
        </template>
        <template v-else-if="column.key === 'toAccount'">
          <div class="leading-tight">
            <div class="font-medium">
              {{ getAccountName(record.toAccountId, record.toAccountName) }}
            </div>
            <div class="text-xs text-muted-foreground">
              {{
                getAccountSub(
                  record.toAccountId,
                  record.toBankName,
                  record.toBankAccountNo,
                ) || '-'
              }}
            </div>
          </div>
        </template>
        <template v-else-if="column.key === 'amount'">
          <span class="tabular-nums">{{ formatMoney(record.amount) }}</span>
        </template>
        <template v-else-if="column.key === 'feeAmount'">
          <span class="tabular-nums">
            {{
              Number(record.feeAmount ?? 0) > 0
                ? formatMoney(record.feeAmount)
                : '-'
            }}
          </span>
        </template>
        <template v-else-if="column.key === 'receipts'">
          <a
            v-if="record.receiptUrls?.length"
            class="text-primary"
            @click="handleDetail(record)"
          >
            {{ record.receiptUrls.length }} 张
          </a>
          <span v-else class="text-muted-foreground">-</span>
        </template>
        <template v-else-if="column.key === 'status'">
          <Tag color="green">已生效</Tag>
        </template>
        <template v-else-if="column.key === 'actions'">
          <TableAction
            :actions="[
              {
                label: '详情',
                type: 'link',
                auth: ['erp:account:transfer:query'],
                onClick: handleDetail.bind(null, record),
              },
              {
                label: '撤回',
                type: 'link',
                danger: true,
                auth: ['erp:account:transfer:void'],
                ifShow: () => record.status === TRANSFER_STATUS.EFFECTIVE,
                popConfirm: {
                  title: `确认要撤回删除转账单 ${record.no ?? record.id} 吗？将恢复双方账户余额。`,
                  confirm: handleWithdrawDelete.bind(null, record),
                },
              },
            ]"
          />
        </template>
      </template>
    </Table>
  </Modal>
</template>
