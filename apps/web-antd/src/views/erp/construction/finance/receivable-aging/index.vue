<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';

import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { computed, ref } from 'vue';

import { Page, useVbenModal } from '@vben/common-ui';

import { Table } from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  getReceivableAgingDetail,
  getReceivableAgingSummary,
} from '#/api/erp/construction/owner-finance';
import { DictTag } from '#/components/dict-tag';

import {
  AGING_BUCKET_OPTIONS,
  ERP_OWNER_DICT,
  formatMoney,
} from '../owner-constants';
import { useAgingFormSchema, useAgingGridColumns } from './data';

/** 应收账龄 */
defineOptions({ name: 'ErpConstructionFinanceReceivableAging' });

const summary = ref<ErpConstructionOwnerFinanceApi.AgingSummary>();
const retentionRows = ref<
  ErpConstructionOwnerFinanceApi.AgingRetentionBalance[]
>([]);

const BUCKET_COLORS: Record<string, string> = {
  NOT_DUE: 'text-blue-500',
  '0_30': 'text-cyan-600',
  '31_60': 'text-amber-500',
  '61_90': 'text-orange-500',
  '91_180': 'text-red-500',
  '180_PLUS': 'text-red-700',
};

const bucketCards = computed(() =>
  AGING_BUCKET_OPTIONS.map((option) => {
    const bucket = summary.value?.buckets?.find(
      (item) => item.bucket === option.value,
    );
    return {
      key: option.value,
      label: bucket?.name ?? option.label,
      amount: Number(bucket?.amount ?? 0),
      count: Number(bucket?.count ?? 0),
      color: BUCKET_COLORS[option.value] ?? '',
    };
  }),
);

const retentionColumns: TableColumnsType<ErpConstructionOwnerFinanceApi.AgingRetentionBalance> =
  [
    { title: '台账号', dataIndex: 'no', key: 'no', width: 160 },
    { title: '项目', dataIndex: 'projectName', key: 'projectName', width: 170 },
    {
      title: '合同',
      dataIndex: 'contractName',
      key: 'contractName',
      width: 190,
    },
    {
      title: '类型',
      dataIndex: 'retentionType',
      key: 'retentionType',
      width: 130,
    },
    {
      title: '余额',
      dataIndex: 'balanceAmount',
      key: 'balanceAmount',
      width: 140,
      align: 'right',
      customRender: ({ text }) => formatMoney(text),
    },
    { title: '状态', dataIndex: 'status', key: 'status', width: 110 },
  ];

/** 打开质保金余额明细（账龄汇总内单列，不进账龄桶） */
function handleOpenRetention() {
  retentionRows.value = (summary.value?.retentionItems ?? []).filter(
    (item) => Number(item.balanceAmount ?? 0) > 0,
  );
  retentionModalApi.open();
}

const [RetentionModal, retentionModalApi] = useVbenModal({});

const [Grid] = useVbenVxeGrid({
  formOptions: {
    schema: useAgingFormSchema(),
  },
  gridOptions: {
    columns: useAgingGridColumns(),
    height: 'auto',
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          const params: ErpConstructionOwnerFinanceApi.AgingReq = {
            ...formValues,
            asOfDate: formValues.asOfDate || dayjs().format('YYYY-MM-DD'),
          };
          const [summaryData, detailList] = await Promise.all([
            getReceivableAgingSummary(params),
            getReceivableAgingDetail(params),
          ]);
          summary.value = summaryData;
          const list = detailList ?? [];
          const start = (page.currentPage - 1) * page.pageSize;
          return {
            list: list.slice(start, start + page.pageSize),
            total: list.length,
          };
        },
      },
    },
    rowConfig: {
      keyField: 'receivableId',
      isHover: true,
    },
    toolbarConfig: {
      refresh: true,
      search: true,
    },
  } as VxeTableGridOptions<ErpConstructionOwnerFinanceApi.AgingDetail>,
});
</script>

<template>
  <Page auto-content-height>
    <RetentionModal
      title="质保金余额明细"
      class="w-2/3"
      :show-cancel-button="false"
      :show-confirm-button="false"
    >
      <Table
        :columns="retentionColumns"
        :data-source="retentionRows"
        :pagination="false"
        row-key="id"
        size="small"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'retentionType'">
            <DictTag
              :type="ERP_OWNER_DICT.RETENTION_TYPE"
              :value="record.retentionType"
            />
          </template>
          <template v-else-if="column.key === 'status'">
            <DictTag
              :type="ERP_OWNER_DICT.RETENTION_STATUS"
              :value="record.status"
            />
          </template>
        </template>
      </Table>
    </RetentionModal>

    <div class="mb-4 grid grid-cols-2 gap-3 md:grid-cols-4">
      <div class="rounded-lg border bg-card p-3">
        <div class="text-xs text-gray-500">未收总额</div>
        <div class="mt-1 text-lg font-semibold">
          {{ formatMoney(summary?.totalUnreceivedAmount) }}
        </div>
        <div class="mt-1 text-xs text-gray-400">
          应收 {{ formatMoney(summary?.totalAmount) }} / 已收
          {{ formatMoney(summary?.totalReceivedAmount) }}
        </div>
      </div>
      <div
        v-for="card in bucketCards"
        :key="card.key"
        class="rounded-lg border bg-card p-3"
      >
        <div class="text-xs text-gray-500">
          {{ card.label }}
          <span v-if="card.count" class="text-gray-400">（{{ card.count }} 笔）</span>
        </div>
        <div class="mt-1 text-lg font-semibold" :class="[card.color]">
          {{ formatMoney(card.amount) }}
        </div>
      </div>
      <button
        type="button"
        class="cursor-pointer rounded-lg border bg-card p-3 text-left hover:border-primary"
        @click="handleOpenRetention"
      >
        <div class="text-xs text-gray-500">质保金余额（点击查看明细）</div>
        <div class="mt-1 text-lg font-semibold text-purple-600">
          {{ formatMoney(summary?.retentionBalance) }}
        </div>
      </button>
    </div>

    <Grid table-title="应收账龄明细" />
  </Page>
</template>
