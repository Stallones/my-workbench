<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionReportApi } from '#/api/erp/construction/report';

import { ref } from 'vue';

import { useAccess } from '@vben/access';
import { useVbenModal } from '@vben/common-ui';
import { downloadFileFromBlobPart } from '@vben/utils';

import { Alert, Button, message, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  exportProjectProfit,
  getProjectProfitPage,
  getProjectProfitSummary,
} from '#/api/erp/construction/report';

import {
  formatMoneyOrDash,
  hasResidualStock,
  useGridColumns,
  useGridFormSchema,
} from './data';
import Detail from './modules/detail.vue';

/** 项目毛利报表 */
defineOptions({ name: 'ErpConstructionReportProjectProfitContent' });

const props = withDefaults(defineProps<{ hubMode?: boolean }>(), {
  hubMode: false,
});
const emit = defineEmits<{
  drillCost: [payload: { costType: string; projectId: number }];
}>();

/** 成本列 → 成本类型（供聚合页下钻项目成本台账） */
const COST_FIELD_TO_TYPE: Record<string, string> = {
  laborCost: 'LABOR',
  materialCost: 'MATERIAL',
  machineCost: 'MACHINE',
  expenseCost: 'EXPENSE',
  taxCost: 'TAX',
  otherCost: 'OTHER',
};

const { hasAccessByCodes } = useAccess();
const unattributedHistoricalPaymentAmount = ref<number>();
const summary = ref<ErpConstructionReportApi.ProjectProfitSummary>();

const [DetailModal, detailModalApi] = useVbenModal({
  connectedComponent: Detail,
  destroyOnClose: true,
});

/** 查看明细（可选下钻） */
function handleDetail(row: ErpConstructionReportApi.ProjectProfit) {
  detailModalApi.setData(row).open();
}

/** 导出 Excel */
async function handleExport() {
  if (!hasAccessByCodes(['erp:report:profit:export'])) {
    message.warning('导出需要「毛利报表导出」权限');
    return;
  }
  const hideLoading = message.loading({ content: '导出中...', duration: 0 });
  try {
    const params =
      (await gridApi.formApi.getValues()) as ErpConstructionReportApi.ProjectProfitPageParam;
    const data = await exportProjectProfit(params);
    downloadFileFromBlobPart({ fileName: '项目毛利报表.xls', source: data });
  } finally {
    hideLoading();
  }
}

const [Grid, gridApi] = useVbenVxeGrid({
  formOptions: {
    schema: useGridFormSchema(),
  },
  gridOptions: {
    columns: useGridColumns(),
    height: 'auto',
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          const params = {
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...formValues,
          };
          const result = await getProjectProfitPage(params);
          try {
            const summaryResult = await getProjectProfitSummary(params);
            summary.value = summaryResult;
            unattributedHistoricalPaymentAmount.value =
              summaryResult.unattributedHistoricalPaymentAmount ??
              result.unattributedHistoricalPaymentAmount;
          } catch {
            summary.value = result.summary;
            unattributedHistoricalPaymentAmount.value =
              result.unattributedHistoricalPaymentAmount ??
              result.summary?.unattributedHistoricalPaymentAmount;
          }
          return { list: result.list, total: result.total };
        },
      },
    },
    rowConfig: {
      keyField: 'projectId',
      isHover: true,
    },
    rowClassName: ({
      row,
    }: {
      row: ErpConstructionReportApi.ProjectProfit;
    }) => (row?.projectType === 'OVERHEAD' ? 'erp-profit-overhead-row' : ''),
    toolbarConfig: {
      refresh: true,
      search: true,
      custom: true,
    },
  } as VxeTableGridOptions<ErpConstructionReportApi.ProjectProfit>,
  gridEvents: {
    cellClick: ({
      row,
      column,
    }: {
      column?: { field?: string };
      row: ErpConstructionReportApi.ProjectProfit;
    }) => {
      if (!props.hubMode || !row?.projectId || !column?.field) {
        return;
      }
      const costType = COST_FIELD_TO_TYPE[column.field];
      if (costType) {
        emit('drillCost', { costType, projectId: row.projectId });
      }
    },
  },
});
</script>

<template>
  <DetailModal />
  <div class="flex h-full min-h-0 flex-col gap-2">
    <Alert class="shrink-0" type="info" show-icon>
      <template #message>口径说明</template>
      <template #description>
        「含期末库存参考毛利」= 投入口径毛利 + 期末在库 B
        料估值；口径基于“一项目一现场仓”，
        未扣减呆滞/损耗或余料折价，非最终会计净利润。跨项目工资/报销/机械付款按后端固化比例
        展示，并标注“估算”；未归属项目的历史采购付款在页底单独兜底核对。
        <span v-if="hubMode" class="text-primary">
          点击“成本·人工/材料/机械/费用/税金/其他”金额可直接下钻项目成本台账。
        </span>
      </template>
    </Alert>
    <div class="grid shrink-0 grid-cols-2 gap-2 md:grid-cols-4">
      <div class="rounded-lg border border-border bg-card px-3 py-2">
        <div class="text-xs text-muted-foreground">工程项目数</div>
        <div class="mt-0.5 text-lg font-semibold tabular-nums">
          {{ summary?.projectCount ?? '-' }}
        </div>
        <div class="text-[11px] text-muted-foreground">不含公司公共费用</div>
      </div>
      <div class="rounded-lg border border-border bg-card px-3 py-2">
        <div class="text-xs text-muted-foreground">工程项目毛利小计</div>
        <div
          class="mt-0.5 text-lg font-semibold tabular-nums"
          :class="
            Number(summary?.projectInvestedGrossProfitSubtotal ?? 0) < 0
              ? 'text-destructive'
              : ''
          "
        >
          {{ formatMoneyOrDash(summary?.projectInvestedGrossProfitSubtotal) }}
        </div>
        <div class="text-[11px] text-muted-foreground tabular-nums">
          含库存参考：{{
            formatMoneyOrDash(summary?.projectReferenceGrossProfitSubtotal)
          }}
        </div>
      </div>
      <div class="rounded-lg border border-border bg-card px-3 py-2">
        <div class="text-xs text-muted-foreground">公司公共费用</div>
        <div class="mt-0.5 text-lg font-semibold tabular-nums">
          {{ formatMoneyOrDash(summary?.overheadCostTotal) }}
        </div>
        <div class="text-[11px] text-muted-foreground">OVERHEAD 成本合计</div>
      </div>
      <div class="rounded-lg border border-border bg-card px-3 py-2">
        <div class="text-xs text-muted-foreground">公司参考净利</div>
        <div
          class="mt-0.5 text-lg font-semibold tabular-nums"
          :class="
            Number(summary?.totalInvestedGrossProfit ?? 0) < 0
              ? 'text-destructive'
              : ''
          "
        >
          {{ formatMoneyOrDash(summary?.totalInvestedGrossProfit) }}
        </div>
        <div class="text-[11px] text-muted-foreground tabular-nums">
          含库存参考：{{
            formatMoneyOrDash(summary?.totalReferenceGrossProfitWithStock)
          }}
        </div>
      </div>
    </div>
    <div class="min-h-0 flex-1">
      <Grid table-title="项目毛利与资金看板">
        <template #toolbar-tools>
          <TableAction
            :actions="[
              {
                label: '导出',
                type: 'primary',
                icon: ACTION_ICON.DOWNLOAD,
                auth: ['erp:report:profit:export'],
                onClick: handleExport,
              },
            ]"
          />
        </template>
        <template #projectNo="{ row }">
          <Button
            v-if="hasAccessByCodes(['erp:report:profit:query'])"
            class="!px-0"
            size="small"
            type="link"
            @click.stop="handleDetail(row)"
          >
            {{ row.projectNo || '-' }}
          </Button>
          <span v-else>{{ row.projectNo || '-' }}</span>
        </template>
        <template #projectName="{ row }">
          <span>{{ row.projectName || '-' }}</span>
          <Tag
            v-if="row.projectType === 'OVERHEAD'"
            class="ml-1"
            color="purple"
          >
            公共费用
          </Tag>
          <Tag v-if="hasResidualStock(row)" class="ml-1" color="warning">
            余料预警
          </Tag>
        </template>
        <template #investedGrossProfit="{ row }">
          <span
            :class="
              Number(row.investedGrossProfit ?? 0) < 0 ? 'text-destructive' : ''
            "
          >
            {{ formatMoneyOrDash(row.investedGrossProfit) }}
          </span>
        </template>
        <template #referenceGrossProfitWithStock="{ row }">
          <span
            :class="
              Number(row.referenceGrossProfitWithStock ?? 0) < 0
                ? 'text-destructive'
                : ''
            "
          >
            {{ formatMoneyOrDash(row.referenceGrossProfitWithStock) }}
          </span>
        </template>
        <template #receivableBalance="{ row }">
          <span
            :class="
              Number(row.receivableBalance ?? 0) < 0 ? 'text-destructive' : ''
            "
          >
            {{ formatMoneyOrDash(row.receivableBalance) }}
          </span>
        </template>
        <template #payableBalance="{ row }">
          <span
            :class="Number(row.payableBalance ?? 0) < 0 ? 'text-destructive' : ''"
          >
            {{ formatMoneyOrDash(row.payableBalance) }}
          </span>
          <Tag
            v-if="row.payableAllocationEstimated"
            class="ml-1"
            color="orange"
          >
            估算
          </Tag>
        </template>
        <template #netCashFlow="{ row }">
          <span :class="Number(row.netCashFlow ?? 0) < 0 ? 'text-destructive' : ''">
            {{ formatMoneyOrDash(row.netCashFlow) }}
          </span>
        </template>
        <template #crossProjectEstimated="{ row }">
          <Tag v-if="row.crossProjectEstimated" color="orange">估算</Tag>
          <span v-else>-</span>
        </template>
      </Grid>
    </div>
    <div
      class="shrink-0 rounded-lg border border-border bg-card px-3 py-2 text-sm tabular-nums"
    >
      <span class="text-muted-foreground">未归属项目历史采购付款：</span>
      <span class="ml-1 font-semibold">
        {{
          unattributedHistoricalPaymentAmount === undefined
            ? '-'
            : formatMoneyOrDash(unattributedHistoricalPaymentAmount)
        }}
      </span>
      <span class="ml-4 text-muted-foreground">返工损失备忘合计：</span>
      <span class="ml-1 font-semibold">
        {{ formatMoneyOrDash(summary?.totalReworkMemoAmount) }}
      </span>
      <span class="ml-4 text-muted-foreground">返工追偿/扣款合计：</span>
      <span class="ml-1 font-semibold">
        {{ formatMoneyOrDash(summary?.totalReworkClaimAmount) }}
      </span>
      <span
        v-if="unattributedHistoricalPaymentAmount === undefined"
        class="ml-2 text-xs text-amber-600 dark:text-amber-400"
      >
        后端未返回 unattributedHistoricalPaymentAmount 汇总字段
      </span>
    </div>
  </div>
</template>

<style scoped>
:deep(.erp-profit-overhead-row) {
  background-color: rgb(245 243 255 / 65%);
}
</style>

<style>
.dark .erp-profit-overhead-row,
.dark .erp-profit-overhead-row .vxe-body--column {
  background-color: rgb(76 29 149 / 24%);
}
</style>
