<script lang="ts" setup>
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';
import type { ErpAccountApi } from '#/api/erp/finance/account';

import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';

import { useAccess } from '@vben/access';
import { Page } from '@vben/common-ui';
import { erpNumberFormatter } from '@vben/utils';

import { getPayableSummary } from '#/api/erp/construction/finance';
import { getAccountBalanceList } from '#/api/erp/finance/account';

/** 财务概览 */
defineOptions({ name: 'ErpConstructionFinanceOverview' });

const QUICK_ENTRIES = [
  {
    title: '账户与收支',
    description: '查看公户、私户余额与每一笔收支流水',
    path: '/erp/finance/account-ledger',
    permission: 'erp:fund-ledger:query',
  },
  {
    title: '报销管理',
    description: '登记垫付、上传凭证并完成批量核销',
    path: '/erp/reimburse',
    permission: 'erp:reimburse:query',
  },
  {
    title: '应付与付款',
    description: '核对未付单据并统一发起付款',
    path: '/erp/finance/payable-hub',
    permission: 'erp:payable:query',
  },
  {
    title: '成本与毛利',
    description: '查看项目成本、收入与毛利表现',
    path: '/erp/finance/profit-hub',
    permission: 'erp:report:profit:query',
  },
  {
    title: '发票与税费',
    description: '登记进销项发票并跟踪项目缺票情况',
    path: '/erp/finance/invoice-tax',
    permission: 'erp:fin-invoice:query',
  },
] as const;

const router = useRouter();
const { hasAccessByCodes } = useAccess();
const loading = ref(false);
const balances = ref<ErpAccountApi.AccountBalance[]>([]);
const payables = ref<ErpConstructionFinanceApi.PayableSummary[]>([]);

const canViewBalances = hasAccessByCodes(['erp:fund-ledger:query']);
const canViewPayables = hasAccessByCodes(['erp:payable:query']);
const visibleQuickEntries = computed(() =>
  QUICK_ENTRIES.filter((entry) => hasAccessByCodes([entry.permission])),
);

const totalBalance = computed(() =>
  balances.value.reduce(
    (sum, balance) => sum + Number(balance.balance ?? 0),
    0,
  ),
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
const privateAdvance = computed(() =>
  balances.value
    .filter(
      (balance) =>
        balance.accountType === 'PRIVATE' && Number(balance.balance ?? 0) < 0,
    )
    .reduce((sum, balance) => sum + Math.abs(Number(balance.balance ?? 0)), 0),
);
const unpaidAmount = computed(() =>
  payables.value.reduce(
    (sum, item) =>
      sum + Number(item.unpaidAmount ?? item.totalUnpaidAmount ?? 0),
    0,
  ),
);
const unpaidCount = computed(() =>
  payables.value.reduce((sum, item) => sum + Number(item.count ?? 0), 0),
);

/** 加载账户与应付汇总，任一接口失败时保留其余数据 */
async function loadOverview() {
  loading.value = true;
  try {
    const [accountBalances, payableSummary] = await Promise.all([
      canViewBalances
        ? getAccountBalanceList().catch(() => [])
        : Promise.resolve([]),
      canViewPayables
        ? getPayableSummary({}).catch(() => [])
        : Promise.resolve([]),
    ]);
    balances.value = accountBalances;
    payables.value = payableSummary;
  } finally {
    loading.value = false;
  }
}

function formatCurrency(value?: null | number) {
  return `¥${erpNumberFormatter(Number(value ?? 0), 2)}`;
}

onMounted(loadOverview);
</script>

<template>
  <Page auto-content-height>
    <div class="h-full overflow-auto p-4">
      <div class="mx-auto flex max-w-6xl flex-col gap-4">
        <header class="rounded-lg border border-border bg-card p-4">
          <h1 class="text-xl font-semibold">财务概览</h1>
          <p class="mt-1 text-xs text-muted-foreground">
            资金、应付与项目经营数据的统一入口。
          </p>
        </header>

        <div class="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
          <div class="rounded-lg border border-border bg-card p-4">
            <div class="text-xs text-muted-foreground">全部账户余额</div>
            <div class="mt-2 text-2xl font-semibold tabular-nums">
              {{ loading ? '...' : formatCurrency(totalBalance) }}
            </div>
            <div class="mt-1 text-xs text-muted-foreground">
              公户与私户实时余额合计
            </div>
          </div>
          <div class="rounded-lg border border-border bg-card p-4">
            <div class="text-xs text-muted-foreground">公户合计</div>
            <div class="mt-2 text-2xl font-semibold tabular-nums">
              {{ loading ? '...' : formatCurrency(publicBalance) }}
            </div>
            <div class="mt-1 text-xs text-muted-foreground">
              银行对公账户可用资金
            </div>
          </div>
          <div class="rounded-lg border border-border bg-card p-4">
            <div class="text-xs text-muted-foreground">私户合计</div>
            <div class="mt-2 text-2xl font-semibold tabular-nums">
              {{ loading ? '...' : formatCurrency(privateBalance) }}
            </div>
            <div class="mt-1 text-xs text-muted-foreground tabular-nums">
              <span v-if="privateAdvance > 0">
                待公户补回 {{ formatCurrency(privateAdvance) }}
              </span>
              <span v-else>个人垫付账户余额合计</span>
            </div>
          </div>
          <div class="rounded-lg border border-border bg-card p-4">
            <div class="text-xs text-muted-foreground">应付未付</div>
            <div class="mt-2 text-2xl font-semibold tabular-nums">
              {{ loading ? '...' : formatCurrency(unpaidAmount) }}
            </div>
            <div class="mt-1 text-xs text-muted-foreground tabular-nums">
              共 {{ unpaidCount }} 张单据待付款
            </div>
          </div>
        </div>

        <section class="rounded-lg border border-border bg-card p-4">
          <div>
            <h2 class="text-base font-semibold">快捷入口</h2>
            <p class="mt-1 text-xs text-muted-foreground">
              按当前账号权限展示可访问的财务页面。
            </p>
          </div>
          <div
            v-if="visibleQuickEntries.length > 0"
            class="mt-3 grid gap-2 sm:grid-cols-2 lg:grid-cols-5"
          >
            <button
              v-for="entry in visibleQuickEntries"
              :key="entry.path"
              type="button"
              class="cursor-pointer rounded-lg border border-border bg-muted/30 p-3 text-left transition-colors hover:border-primary/40 hover:bg-primary/5"
              @click="router.push(entry.path)"
            >
              <span class="text-sm font-medium">{{ entry.title }}</span>
              <span class="mt-1 block text-xs text-muted-foreground">
                {{ entry.description }}
              </span>
            </button>
          </div>
          <p v-else class="mt-3 text-sm text-muted-foreground">
            暂无财务页面访问权限。
          </p>
        </section>
      </div>
    </div>
  </Page>
</template>
