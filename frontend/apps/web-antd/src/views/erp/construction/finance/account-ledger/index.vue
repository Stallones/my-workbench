<script lang="ts" setup>
import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';
import type { ErpAccountApi } from '#/api/erp/finance/account';

import { computed, onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';

import { Page, useVbenModal } from '@vben/common-ui';
import { IconifyIcon } from '@vben/icons';
import {
  downloadFileFromBlobPart,
  erpNumberFormatter,
} from '@vben/utils';

import {
  Button,
  Descriptions,
  Input,
  message,
  Pagination,
  Tag,
} from 'ant-design-vue';

import {
  ACTION_ICON,
  createNumericColumnOptions,
  getNumericToneClass,
  TableAction,
  useVbenVxeGrid,
} from '#/adapter/vxe-table';
import {
  getFundLedgerPage,
  voidOtherEntry,
} from '#/api/erp/construction/finance';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import {
  getAccountBalanceList,
  getAccountPage,
} from '#/api/erp/finance/account';
import { $t } from '#/locales';
import TransferDetailModal from '#/views/erp/finance/account/modules/transfer-detail-modal.vue';
import TransferList from '#/views/erp/finance/account/modules/transfer-list.vue';
import { formatAccountBankSubtitle } from '#/views/erp/finance/account/bank-helpers';

import { formatMoney } from '../constants';
import OtherEntryForm from '../fund-ledger/modules/other-entry-form.vue';
import { toDateString } from '../owner-constants';

/** 账户与收支 */
defineOptions({ name: 'ErpConstructionFinanceAccountLedger' });

interface AccountWithBalance extends ErpAccountApi.Account {
  balance: number;
  incomeAmount: number;
  openingBalance: number;
}

const router = useRouter();

/** 方向筛选 */
const DIRECTION_OPTIONS = [
  { label: '收入', value: 'IN' },
  { label: '支出', value: 'OUT' },
];

/** 来源筛选（账户转账匹配转入+转出） */
const SOURCE_TYPE_OPTIONS = [
  { label: '采购付款', value: 'PURCHASE_PAYMENT' },
  { label: '机械付款', value: 'MACHINE_PAYMENT' },
  { label: '项目收款', value: 'PROJECT_RECEIPT' },
  { label: '工资付款', value: 'SALARY' },
  { label: '报销付款', value: 'REIMBURSE' },
  { label: '餐费付款', value: 'MEAL_PAYMENT' },
  { label: '项目付款', value: 'PROJECT_PAYMENT' },
  { label: '账户转账', value: 'TRANSFER' },
  { label: '其他收入', value: 'OTHER_INCOME' },
  { label: '其他支出', value: 'OTHER_EXPENSE' },
  { label: '期初', value: 'OPENING' },
];

/** 来源类型 -> 展示标签 */
const SOURCE_TYPE_LABEL_MAP: Record<string, string> = {
  OPENING: '期初',
  PURCHASE_PAYMENT: '采购付款',
  MACHINE_PAYMENT: '机械付款',
  PROJECT_RECEIPT: '项目收款',
  SALARY: '工资付款',
  REIMBURSE: '报销付款',
  MEAL_PAYMENT: '餐费付款',
  PROJECT_PAYMENT: '项目付款',
  TRANSFER_IN: '账户转入',
  TRANSFER_OUT: '账户转出',
  TRANSFER_FEE: '转账手续费',
  OTHER_INCOME: '其他收入',
  OTHER_EXPENSE: '其他支出',
};

const accounts = ref<AccountWithBalance[]>([]);
const balances = ref<ErpAccountApi.AccountBalance[]>([]);
const accountCount = ref(0);
const publicAccountCount = ref(0);
const privateAccountCount = ref(0);
const loadingAccounts = ref(false);
const selectedAccountId = ref<number>();
const selectedAccountName = ref<string>();
const accountPage = reactive({
  current: 1,
  pageSize: 50,
  total: 0,
  keyword: '',
});

const publicAccounts = computed(() =>
  accounts.value.filter((account) => account.accountType !== 'PRIVATE'),
);
const privateAccounts = computed(() =>
  accounts.value.filter((account) => account.accountType === 'PRIVATE'),
);
const publicBalance = computed(() =>
  balances.value
    .filter((balance) => balance.accountType !== 'PRIVATE')
    .reduce((sum, balance) => sum + Number(balance.balance ?? 0), 0),
);
const privateBalance = computed(() =>
  balances.value
    .filter((balance) => balance.accountType === 'PRIVATE')
    .reduce((sum, balance) => sum + Number(balance.balance ?? 0), 0),
);
const totalBalance = computed(() =>
  balances.value.reduce(
    (sum, balance) => sum + Number(balance.balance ?? 0),
    0,
  ),
);
/** 私户累计垫付 = 负余额私户的绝对值合计，等待公户补回 */
const privateAdvance = computed(() =>
  balances.value
    .filter(
      (balance) =>
        balance.accountType === 'PRIVATE' && Number(balance.balance ?? 0) < 0,
    )
    .reduce((sum, balance) => sum + Math.abs(Number(balance.balance ?? 0)), 0),
);
const privateNegativeCount = computed(
  () =>
    balances.value.filter(
      (balance) =>
        balance.accountType === 'PRIVATE' && Number(balance.balance ?? 0) < 0,
    ).length,
);
const selectedTitle = computed(() => selectedAccountName.value ?? '全部账户');

/** 是否为其他收入/支出行（可撤回删除） */
function isOtherEntry(row: ErpConstructionFinanceApi.FundLedgerLine) {
  return (
    row.sourceType === 'OTHER_INCOME' || row.sourceType === 'OTHER_EXPENSE'
  );
}

/** 是否为转账相关流水行（可查看转账详情与回单） */
function isTransferLine(row: ErpConstructionFinanceApi.FundLedgerLine) {
  return (
    row.sourceType === 'TRANSFER_IN' ||
    row.sourceType === 'TRANSFER_OUT' ||
    row.sourceType === 'TRANSFER_FEE'
  );
}

/** 来源展示：优先后端名称，其次本地映射 */
function getSourceLabel(row: ErpConstructionFinanceApi.FundLedgerLine) {
  return (
    row.sourceName ||
    SOURCE_TYPE_LABEL_MAP[row.sourceType] ||
    row.sourceType ||
    '-'
  );
}

/** 撤回删除确认文案 */
function getWithdrawConfirmTitle(
  row: ErpConstructionFinanceApi.FundLedgerLine,
) {
  const label = row.sourceType === 'OTHER_INCOME' ? '其他收入' : '其他支出';
  return `确认撤回删除该笔${label}吗？将回滚关联账务并从总账移除、重算余额。`;
}

const searchSchema: VbenFormSchema[] = [
  {
    fieldName: 'projectId',
    label: '项目',
    component: 'ApiSelect',
    componentProps: {
      api: getProjectSimpleList,
      labelField: 'name',
      valueField: 'id',
      allowClear: true,
      showSearch: true,
      placeholder: '全部项目',
    },
  },
  {
    fieldName: 'dateRange',
    label: '日期范围',
    component: 'RangePicker',
    componentProps: {
      format: 'YYYY-MM-DD',
      valueFormat: 'YYYY-MM-DD',
      allowClear: true,
      placeholder: ['开始日期', '结束日期'],
    },
  },
  {
    fieldName: 'direction',
    label: '方向',
    component: 'Select',
    componentProps: {
      options: DIRECTION_OPTIONS,
      allowClear: true,
      placeholder: '全部',
    },
  },
  {
    fieldName: 'sourceType',
    label: '来源',
    component: 'Select',
    componentProps: {
      options: SOURCE_TYPE_OPTIONS,
      allowClear: true,
      placeholder: '全部来源',
    },
  },
  {
    fieldName: 'keyword',
    label: '关键字',
    component: 'Input',
    componentProps: {
      allowClear: true,
      placeholder: '单号/来源/对方/备注',
    },
  },
];

const columns: VxeTableGridOptions<ErpConstructionFinanceApi.FundLedgerLine>['columns'] =
  [
    {
      field: 'bizDate',
      title: '日期',
      width: 110,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '',
    },
    { field: 'accountName', title: '账户', minWidth: 120 },
    {
      field: 'sourceName',
      title: '来源',
      minWidth: 110,
      formatter: ({ row }) => getSourceLabel(row),
    },
    { field: 'bizNo', title: '单据号', minWidth: 150 },
    { field: 'projectName', title: '项目', minWidth: 150 },
    { field: 'counterpartyName', title: '对方', minWidth: 120 },
    {
      title: '收入（元）',
      minWidth: 110,
      align: 'right',
      headerAlign: 'right',
      className: ({ row }: any) =>
        getNumericToneClass(row?.direction === 'IN' ? row?.amount : undefined),
      slots: { default: 'income' },
    },
    {
      title: '支出（元）',
      minWidth: 110,
      align: 'right',
      headerAlign: 'right',
      className: ({ row }: any) =>
        getNumericToneClass(row?.direction === 'OUT' ? row?.amount : undefined),
      slots: { default: 'expense' },
    },
    {
      field: 'balance',
      title: '余额（元）',
      minWidth: 120,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    { field: 'remark', title: '备注', minWidth: 160 },
    {
      title: '操作',
      width: 80,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];

const summary = ref<ErpConstructionFinanceApi.FundLedgerPage>();

const [TransferListModal, transferListModalApi] = useVbenModal({
  connectedComponent: TransferList,
  destroyOnClose: true,
});

const [TransferDetail, transferDetailModalApi] = useVbenModal({
  connectedComponent: TransferDetailModal,
  destroyOnClose: true,
});

const [OtherEntryModal, otherEntryModalApi] = useVbenModal({
  connectedComponent: OtherEntryForm,
  destroyOnClose: true,
});

/** 账户列表与实时余额合并 */
async function loadAccounts() {
  loadingAccounts.value = true;
  try {
    const [pageResult, accountBalances, allResult, publicResult] =
      await Promise.all([
        getAccountPage({
          pageNo: accountPage.current,
          pageSize: accountPage.pageSize,
          name: accountPage.keyword || undefined,
        }),
        getAccountBalanceList().catch(() => []),
        getAccountPage({ pageNo: 1, pageSize: 1 }),
        getAccountPage({
          pageNo: 1,
          pageSize: 1,
          accountType: 'PUBLIC',
        }),
      ]);
    balances.value = accountBalances ?? [];
    accountCount.value = allResult.total ?? 0;
    publicAccountCount.value = publicResult.total ?? 0;
    privateAccountCount.value = Math.max(
      accountCount.value - publicAccountCount.value,
      0,
    );
    accountPage.total = pageResult.total ?? 0;
    const balanceMap = new Map<number, ErpAccountApi.AccountBalance>();
    for (const item of balances.value) {
      balanceMap.set(item.accountId, item);
    }
    accounts.value = (pageResult.list ?? []).map((account) => {
      const balance = balanceMap.get(account.id as number);
      return {
        ...account,
        accountType: account.accountType ?? 'PUBLIC',
        balance: balance?.balance ?? 0,
        incomeAmount: balance?.incomeAmount ?? 0,
        openingBalance: balance?.openingBalance ?? 0,
      };
    });
    const selected = accounts.value.find(
      (account) => account.id === selectedAccountId.value,
    );
    if (selected) {
      selectedAccountName.value = selected.name;
    }
  } finally {
    loadingAccounts.value = false;
  }
}

/** 首次进入即加载左侧账户主表，否则只有新增/编辑后才刷新出来 */
onMounted(loadAccounts);

/** 组装总账查询参数（左侧账户 + 右侧筛选） */
function buildLedgerParams(
  formValues: Record<string, any>,
  pageNo: number,
  pageSize: number,
) {
  const { dateRange, ...rest } = formValues;
  return {
    pageNo,
    pageSize,
    ...rest,
    accountId: selectedAccountId.value,
    beginDate: dateRange?.[0],
    endDate: dateRange?.[1],
  };
}

const [Grid, gridApi] = useVbenVxeGrid({
  formOptions: {
    schema: searchSchema,
    commonConfig: {
      labelWidth: 76,
    },
    wrapperClass: 'grid-cols-1 xl:grid-cols-2 2xl:grid-cols-3',
  },
  gridOptions: {
    columns,
    height: 'auto',
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          const result = await getFundLedgerPage(
            buildLedgerParams(
              formValues as Record<string, any>,
              page.currentPage,
              page.pageSize,
            ),
          );
          summary.value = result;
          return { list: result.list, total: result.total };
        },
      },
    },
    rowConfig: {
      keyField: 'lineKey',
      isHover: true,
    },
    toolbarConfig: {
      refresh: true,
      search: true,
    },
  } as VxeTableGridOptions<ErpConstructionFinanceApi.FundLedgerLine>,
});

/** 刷新账户与总账 */
async function handleRefresh() {
  await loadAccounts();
  await gridApi.query();
}

/** 选择账户（不传则查看全部） */
async function handleSelectAccount(account?: AccountWithBalance) {
  selectedAccountId.value = account?.id;
  selectedAccountName.value = account?.name;
  await gridApi.query();
}

/** 账户名称服务端搜索 */
function handleAccountSearch(value: string) {
  accountPage.keyword = value.trim();
  accountPage.current = 1;
  void loadAccounts();
}

/** 清空搜索时立即恢复完整账户列表 */
function handleAccountKeywordChange(value: Event | string) {
  const keyword =
    typeof value === 'string'
      ? value
      : ((value?.target as HTMLInputElement | null)?.value ?? '');
  if (!keyword.trim()) {
    handleAccountSearch('');
  }
}

/** 账户列表翻页 */
function handleAccountPageChange(pageNo: number) {
  accountPage.current = pageNo;
  void loadAccounts();
}

/** 打开账户转账 */
function handleTransfer() {
  transferListModalApi.open();
}

/** 查看转账详情 */
function handleTransferDetail(row: ErpConstructionFinanceApi.FundLedgerLine) {
  if (!row.sourceId) {
    return;
  }
  transferDetailModalApi.setData({ id: row.sourceId }).open();
}

/** 前往账户管理 */
function handleManageAccounts() {
  router.push('/erp/finance/account');
}

/** 登记其他收入/支出 */
function handleOtherEntry(direction: 'IN' | 'OUT') {
  otherEntryModalApi
    .setData({ direction, accountId: selectedAccountId.value })
    .open();
}

/** 撤回删除其他收入/支出 */
async function handleWithdrawOtherEntry(
  row: ErpConstructionFinanceApi.FundLedgerLine,
) {
  if (!row.sourceId) {
    return;
  }
  const hideLoading = message.loading({
    content: '撤回删除中...',
    duration: 0,
  });
  try {
    await voidOtherEntry(row.sourceId);
    message.success('已撤回删除，余额已重算');
    await handleRefresh();
  } finally {
    hideLoading();
  }
}

/** CSV 单元格转义 */
function csvCell(value: unknown) {
  return `"${String(value ?? '').replaceAll('"', '""')}"`;
}

/** 导出当前筛选条件下的全部流水为 CSV */
async function handleExport() {
  const formValues = (await gridApi.formApi.getValues()) as Record<string, any>;
  const rows: ErpConstructionFinanceApi.FundLedgerLine[] = [];
  let pageNo = 1;
  while (true) {
    const result = await getFundLedgerPage(
      buildLedgerParams(formValues, pageNo, 200),
    );
    const total = result.total ?? 0;
    rows.push(...(result.list ?? []));
    if (rows.length >= total || (result.list ?? []).length === 0) {
      break;
    }
    pageNo += 1;
  }
  const header = [
    '日期',
    '账户',
    '来源',
    '单据号',
    '项目',
    '对方',
    '收入',
    '支出',
    '余额',
    '备注',
  ];
  const lines = rows.map((row) =>
    [
      toDateString(row.bizDate) ?? '',
      row.accountName ?? '',
      getSourceLabel(row),
      row.bizNo ?? '',
      row.projectName ?? '',
      row.counterpartyName ?? '',
      row.direction === 'IN' ? (row.amount ?? '') : '',
      row.direction === 'OUT' ? (row.amount ?? '') : '',
      row.balance ?? '',
      row.remark ?? '',
    ]
      .map((cell) => csvCell(cell))
      .join(','),
  );
  downloadFileFromBlobPart({
    fileName: `账户收支明细_${selectedTitle.value}.csv`,
    source: `\uFEFF${[header.map((cell) => csvCell(cell)).join(','), ...lines].join('\n')}`,
  });
  message.success(`已导出 ${rows.length} 条流水`);
}
</script>

<template>
  <Page auto-content-height>
    <TransferListModal @success="handleRefresh" />
    <TransferDetail />
    <OtherEntryModal @success="handleRefresh" />
    <div class="flex h-full min-h-0 gap-4">
      <!-- 左侧账户主表 -->
      <aside class="flex w-72 shrink-0 flex-col gap-3">
        <div class="rounded-lg border border-border bg-card p-3">
          <div class="flex items-baseline justify-between">
            <span class="text-sm text-muted-foreground">账户余额合计</span>
            <span class="text-lg font-semibold tabular-nums">
              {{ erpNumberFormatter(totalBalance, 2) }}
            </span>
          </div>
          <div
            class="mt-1 flex items-center justify-between text-xs text-muted-foreground"
          >
            <span class="tabular-nums">账户数 {{ accountCount }}</span>
            <span class="tabular-nums">
              公户 {{ publicAccountCount }} · 私户
              {{ privateAccountCount }}
            </span>
          </div>
          <div class="mt-2 grid grid-cols-2 gap-2">
            <div class="rounded-md bg-muted/40 px-2 py-1.5">
              <div class="text-xs text-muted-foreground">公户合计</div>
              <div class="mt-0.5 text-sm font-medium tabular-nums">
                {{ erpNumberFormatter(publicBalance, 2) }}
              </div>
            </div>
            <div class="rounded-md bg-muted/40 px-2 py-1.5">
              <div class="text-xs text-muted-foreground">私户合计</div>
              <div class="mt-0.5 text-sm font-medium tabular-nums">
                {{ erpNumberFormatter(privateBalance, 2) }}
              </div>
            </div>
          </div>
          <div
            v-if="privateAdvance > 0"
            class="mt-2 rounded-md bg-primary/10 px-2 py-1 text-xs text-primary tabular-nums"
          >
            累计私户垫付 {{ erpNumberFormatter(privateAdvance, 2) }} 待公户补回（{{
              privateNegativeCount
            }}
            个账户余额为负）
          </div>
        </div>

        <div
          class="flex min-h-0 flex-1 flex-col rounded-lg border border-border bg-card"
        >
          <div
            class="flex items-center justify-between border-b border-border px-3 py-2"
          >
            <span class="text-sm font-medium">账户</span>
            <div class="flex items-center">
              <Button
                v-access:code="['erp:account:transfer:query']"
                type="link"
                size="small"
                @click="handleTransfer"
              >
                转账
              </Button>
              <Button
                v-access:code="['erp:account:query']"
                type="link"
                size="small"
                @click="handleManageAccounts"
              >
                管理
              </Button>
            </div>
          </div>
          <div class="border-b border-border px-2 py-2">
            <Input
              v-model:value="accountPage.keyword"
              allow-clear
              placeholder="搜索账户名称"
              size="small"
              @change="handleAccountKeywordChange"
              @press-enter="handleAccountSearch(accountPage.keyword)"
            >
              <template #prefix>
                <IconifyIcon
                  class="size-3.5 text-muted-foreground"
                  icon="ant-design:search-outlined"
                />
              </template>
            </Input>
          </div>
          <div class="min-h-0 flex-1 overflow-auto p-2">
            <div
              class="cursor-pointer rounded-md px-3 py-2"
              :class="
                selectedAccountId === undefined
                  ? 'bg-primary/10 text-foreground'
                  : 'hover:bg-muted/40'
              "
              @click="handleSelectAccount()"
            >
              <div class="flex items-center justify-between">
                <span class="font-medium">全部账户</span>
                <span class="text-sm tabular-nums">
                  {{ erpNumberFormatter(totalBalance, 2) }}
                </span>
              </div>
              <div class="mt-0.5 text-xs text-muted-foreground">
                查看所有账户流水
              </div>
            </div>

            <div
              class="mt-3 px-2 text-xs font-medium uppercase text-muted-foreground"
            >
              公户 · 银行对公
            </div>
            <div
              v-if="loadingAccounts"
              class="px-3 py-2 text-xs text-muted-foreground"
            >
              加载中...
            </div>
            <div
              v-else-if="publicAccounts.length === 0"
              class="px-3 py-2 text-xs text-muted-foreground"
            >
              当前页暂无公户
            </div>
            <div
              v-for="account in publicAccounts"
              :key="account.id"
              class="mt-1 cursor-pointer rounded-md px-3 py-2"
              :class="
                selectedAccountId === account.id
                  ? 'bg-primary/10'
                  : 'hover:bg-muted/40'
              "
              @click="handleSelectAccount(account)"
            >
              <div class="flex items-center gap-2">
                <span class="size-2 shrink-0 rounded-full bg-blue-500"></span>
                <span class="truncate font-medium">{{ account.name }}</span>
                <Tag v-if="account.defaultStatus" color="blue">默认</Tag>
                <span class="ml-auto shrink-0 text-sm text-foreground tabular-nums">
                  {{ erpNumberFormatter(account.balance, 2) }}
                </span>
              </div>
              <div
                v-if="formatAccountBankSubtitle(account)"
                class="mt-0.5 truncate pl-4 text-xs text-muted-foreground"
              >
                {{ formatAccountBankSubtitle(account) }}
              </div>
            </div>

            <div
              class="mt-3 flex items-center gap-2 px-2 text-xs font-medium uppercase text-muted-foreground"
            >
              私户 · 个人垫付
            </div>
            <div
              v-if="!loadingAccounts && privateAccounts.length === 0"
              class="px-3 py-2 text-xs text-muted-foreground"
            >
              当前页暂无私户
            </div>
            <div
              v-for="account in privateAccounts"
              :key="account.id"
              class="mt-1 cursor-pointer rounded-md px-3 py-2"
              :class="
                selectedAccountId === account.id
                  ? 'bg-primary/10'
                  : 'hover:bg-muted/40'
              "
              @click="handleSelectAccount(account)"
            >
              <div class="flex items-center gap-2">
                <span class="size-2 shrink-0 rounded-full bg-orange-500"></span>
                <span class="truncate font-medium">{{ account.name }}</span>
                <Tag v-if="account.defaultStatus" color="blue">默认</Tag>
                <span
                  class="ml-auto shrink-0 text-sm tabular-nums"
                  :class="
                    Number(account.balance) < 0
                      ? 'text-destructive'
                      : 'text-foreground'
                  "
                >
                  {{ erpNumberFormatter(account.balance, 2) }}
                </span>
              </div>
              <div
                v-if="formatAccountBankSubtitle(account)"
                class="mt-0.5 truncate pl-4 text-xs text-muted-foreground"
              >
                {{ formatAccountBankSubtitle(account) }}
              </div>
            </div>
          </div>
          <div
            v-if="accountPage.total > accountPage.pageSize"
            class="flex justify-center border-t border-border px-2 py-2"
          >
            <Pagination
              :current="accountPage.current"
              :page-size="accountPage.pageSize"
              :total="accountPage.total"
              simple
              size="small"
              @change="handleAccountPageChange"
            />
          </div>
        </div>
      </aside>

      <!-- 右侧账户流水 -->
      <section class="flex min-w-0 flex-1 flex-col gap-3">
        <div class="shrink-0 rounded-lg border border-border bg-card p-3">
          <div class="mb-2 flex items-center justify-between">
            <span class="text-sm font-medium">
              {{ selectedTitle }} · 收支明细
            </span>
            <Tag
              v-if="summary && summary.balanced !== undefined"
              :color="summary.balanced ? 'success' : 'error'"
            >
              <template v-if="summary.balanced">余额校验一致</template>
              <template v-else>
                余额校验不一致（差异
                {{ erpNumberFormatter(summary.checkDifference, 2) }}）
              </template>
            </Tag>
          </div>
          <Descriptions bordered :column="4" size="small">
            <Descriptions.Item label="期初余额">
              <span class="tabular-nums">
                {{ erpNumberFormatter(summary?.beginBalance, 2) }}
              </span>
            </Descriptions.Item>
            <Descriptions.Item label="本期收入">
              <span class="tabular-nums">
                {{ erpNumberFormatter(summary?.totalIncome, 2) }}
              </span>
            </Descriptions.Item>
            <Descriptions.Item label="本期支出">
              <span class="tabular-nums">
                {{ erpNumberFormatter(summary?.totalExpense, 2) }}
              </span>
            </Descriptions.Item>
            <Descriptions.Item label="期末余额">
              <span class="font-semibold tabular-nums">
                {{ erpNumberFormatter(summary?.endBalance, 2) }}
              </span>
            </Descriptions.Item>
          </Descriptions>
        </div>
        <div class="min-h-0 flex-1">
          <Grid :table-title="`${selectedTitle} · 流水`">
            <template #toolbar-tools>
              <TableAction
                :actions="[
                  {
                    label: '登记其他收入',
                    type: 'primary',
                    icon: ACTION_ICON.ADD,
                    auth: ['erp:fund-ledger:entry:create'],
                    onClick: () => handleOtherEntry('IN'),
                  },
                  {
                    label: '登记其他支出',
                    type: 'primary',
                    icon: ACTION_ICON.ADD,
                    auth: ['erp:fund-ledger:entry:create'],
                    onClick: () => handleOtherEntry('OUT'),
                  },
                  {
                    label: $t('ui.actionTitle.export'),
                    type: 'primary',
                    icon: ACTION_ICON.DOWNLOAD,
                    auth: ['erp:fund-ledger:query'],
                    onClick: handleExport,
                  },
                ]"
              />
            </template>
            <template #income="{ row }">
              {{ row.direction === 'IN' ? formatMoney(row.amount) : '' }}
            </template>
            <template #expense="{ row }">
              {{ row.direction === 'OUT' ? formatMoney(row.amount) : '' }}
            </template>
            <template #actions="{ row }">
              <TableAction
                :actions="[
                  {
                    label: '详情',
                    type: 'link',
                    auth: ['erp:account:transfer:query'],
                    ifShow: () => isTransferLine(row),
                    onClick: handleTransferDetail.bind(null, row),
                  },
                  {
                    label: '撤回删除',
                    type: 'link',
                    danger: true,
                    icon: ACTION_ICON.DELETE,
                    auth: ['erp:fund-ledger:entry:void'],
                    ifShow: () => isOtherEntry(row),
                    popConfirm: {
                      title: getWithdrawConfirmTitle(row),
                      confirm: handleWithdrawOtherEntry.bind(null, row),
                    },
                  },
                ]"
              />
            </template>
          </Grid>
        </div>
      </section>
    </div>
  </Page>
</template>
