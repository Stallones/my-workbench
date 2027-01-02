<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpAccountApi } from '#/api/erp/finance/account';

import { ref } from 'vue';
import { useRouter } from 'vue-router';

import { confirm, DocAlert, Page, useVbenModal } from '@vben/common-ui';
import { downloadFileFromBlobPart } from '@vben/utils';

import { message } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  deleteAccount,
  exportAccount,
  getAccountBalanceList,
  getAccountPage,
  updateAccountDefaultStatus,
} from '#/api/erp/finance/account';
import { $t } from '#/locales';
import SensitiveText from '#/views/erp/shared/sensitive-text.vue';
import { formatMoney } from '#/views/erp/construction/finance/constants';
import OpeningList from '#/views/erp/construction/finance/fund-ledger/modules/opening-list.vue';

import { useGridColumns, useGridFormSchema } from './data';
import Form from './modules/form.vue';
import TransferList from './modules/transfer-list.vue';

/** 结算账户管理 */
defineOptions({ name: 'ErpAccount' });

const router = useRouter();

/** 账户数 */
const accountCount = ref(0);
/** 账户余额合计 */
const totalBalance = ref(0);

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: Form,
  destroyOnClose: true,
});

const [OpeningListModal, openingListModalApi] = useVbenModal({
  connectedComponent: OpeningList,
  destroyOnClose: true,
});

const [TransferListModal, transferListModalApi] = useVbenModal({
  connectedComponent: TransferList,
  destroyOnClose: true,
});

/** 打开期初维护 */
function handleOpening() {
  openingListModalApi.setData({}).open();
}

/** 打开账户转账 */
function handleTransfer() {
  transferListModalApi.open();
}

/** 刷新表格 */
function handleRefresh() {
  gridApi.query();
}

/** 返回账户与收支 */
function handleBackToLedger() {
  router.push('/erp/finance/account-ledger');
}

/** 导出表格 */
async function handleExport() {
  const data = await exportAccount(await gridApi.formApi.getValues());
  downloadFileFromBlobPart({ fileName: '结算账户信息.xls', source: data });
}

/** 创建结算账户 */
function handleCreate() {
  formModalApi.setData(null).open();
}

/** 编辑结算账户 */
function handleEdit(row: ErpAccountApi.Account) {
  formModalApi.setData(row).open();
}

/** 删除结算账户 */
async function handleDelete(row: ErpAccountApi.Account) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.name]),
    duration: 0,
  });
  try {
    await deleteAccount(row.id as number);
    message.success($t('ui.actionMessage.deleteSuccess', [row.name]));
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 修改默认状态 */
async function handleDefaultStatusChange(
  newStatus: boolean,
  row: ErpAccountApi.Account,
): Promise<boolean | undefined> {
  const text = newStatus ? '设置' : '取消';
  try {
    await confirm(`确认要${text}"${row.name}"默认吗?`);
  } catch {
    return false;
  }
  // 更新默认状态
  await updateAccountDefaultStatus(row.id!, newStatus);
  // 提示并返回成功
  message.success(`${text}默认成功`);
  handleRefresh();
  return true;
}

const [Grid, gridApi] = useVbenVxeGrid({
  formOptions: {
    schema: useGridFormSchema(),
  },
  gridOptions: {
    columns: useGridColumns(handleDefaultStatusChange),
    height: 'auto',
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          // 账户分页与实时余额并行查询，按账户编号合并；余额是增强信息，失败时不影响账户列表
          const [pageResult, balances] = await Promise.all([
            getAccountPage({
              pageNo: page.currentPage,
              pageSize: page.pageSize,
              ...formValues,
            }),
            getAccountBalanceList().catch(() => []),
          ]);
          const balanceMap = new Map<number, ErpAccountApi.AccountBalance>();
          for (const item of balances ?? []) {
            balanceMap.set(item.accountId, item);
          }
          accountCount.value = pageResult.total ?? 0;
          totalBalance.value = (balances ?? []).reduce(
            (sum, item) => sum + Number(item.balance ?? 0),
            0,
          );
          return {
            // 余额接口可能只返回有流水的账户，缺失余额按 0 处理
            list: (pageResult.list ?? []).map((account) => {
              const accountBalance = balanceMap.get(account.id as number);
              return {
                ...account,
                openingBalance: accountBalance?.openingBalance ?? 0,
                incomeAmount: accountBalance?.incomeAmount ?? 0,
                expenseAmount: accountBalance?.expenseAmount ?? 0,
                balance: accountBalance?.balance ?? 0,
              };
            }),
            total: pageResult.total ?? 0,
          };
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
  } as VxeTableGridOptions<ErpAccountApi.Account>,
});
</script>

<template>
  <Page auto-content-height>
    <template #doc>
      <DocAlert
        title="【财务】采购付款、销售收款"
        url="https://doc.iocoder.cn/sale/finance-payment-receipt/"
      />
    </template>

    <FormModal @success="handleRefresh" />
    <OpeningListModal @success="handleRefresh" />
    <TransferListModal @success="handleRefresh" />
    <div
      class="mb-3 flex flex-wrap items-center gap-6 rounded-lg border bg-card px-4 py-2"
    >
      <div class="flex items-baseline gap-2">
        <span class="text-sm text-muted-foreground">账户数</span>
        <span class="text-base font-semibold">{{ accountCount }}</span>
      </div>
      <div class="flex items-baseline gap-2">
        <span class="text-sm text-muted-foreground">账户余额合计</span>
        <span class="text-base font-semibold">
          {{ formatMoney(totalBalance) }}
        </span>
      </div>
    </div>
    <Grid table-title="账户管理">
      <template #toolbar-tools>
        <TableAction
          :actions="[
            {
              label: '← 返回账户与收支',
              auth: ['erp:account:query'],
              onClick: handleBackToLedger,
            },
            {
              label: $t('ui.actionTitle.create', ['结算账户']),
              type: 'primary',
              icon: ACTION_ICON.ADD,
              auth: ['erp:account:create'],
              onClick: handleCreate,
            },
            {
              label: '期初维护',
              type: 'primary',
              icon: ACTION_ICON.EDIT,
              auth: ['erp:fund-ledger:update'],
              onClick: handleOpening,
            },
            {
              label: '账户转账',
              type: 'primary',
              icon: ACTION_ICON.COPY,
              auth: ['erp:account:transfer:query'],
              onClick: handleTransfer,
            },
            {
              label: $t('ui.actionTitle.export'),
              type: 'primary',
              icon: ACTION_ICON.DOWNLOAD,
              auth: ['erp:account:export'],
              onClick: handleExport,
            },
          ]"
        />
      </template>
      <template #bankAccountNo="{ row }">
        <SensitiveText
          biz-type="ACCOUNT"
          :biz-id="row.id"
          field="bankAccountNo"
          kind="bankAccount"
          :value="row.bankAccountNo"
          copy-label="银行账号"
        />
      </template>
      <template #actions="{ row }">
        <TableAction
          :actions="[
            {
              label: $t('common.edit'),
              type: 'link',
              icon: ACTION_ICON.EDIT,
              auth: ['erp:account:update'],
              onClick: handleEdit.bind(null, row),
            },
            {
              label: $t('common.delete'),
              type: 'link',
              danger: true,
              icon: ACTION_ICON.DELETE,
              auth: ['erp:account:delete'],
              popConfirm: {
                title: $t('ui.actionMessage.deleteConfirm', [row.name]),
                confirm: handleDelete.bind(null, row),
              },
            },
          ]"
        />
      </template>
    </Grid>
  </Page>
</template>
