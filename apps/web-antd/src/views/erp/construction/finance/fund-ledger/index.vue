<script lang="ts" setup>
import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { computed, ref } from 'vue';

import { Page, useVbenModal } from '@vben/common-ui';

import { Descriptions, message, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  getFundLedgerPage,
  voidOtherEntry,
} from '#/api/erp/construction/finance';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getAccountSimpleList } from '#/api/erp/finance/account';

import { formatMoney } from '../constants';
import { toDateString } from '../owner-constants';
import OpeningList from './modules/opening-list.vue';
import OtherEntryForm from './modules/other-entry-form.vue';

/** 收支明细总账 */
defineOptions({ name: 'ErpConstructionFinanceFundLedger' });

/** 方向筛选 */
const DIRECTION_OPTIONS = [
  { label: '收入', value: 'IN' },
  { label: '支出', value: 'OUT' },
];

/** 来源筛选（账户转账匹配转入+转出） */
const SOURCE_TYPE_OPTIONS = [
  { label: '销售收款', value: 'SALES_RECEIPT' },
  { label: '采购付款', value: 'PURCHASE_PAYMENT' },
  { label: '机械付款', value: 'MACHINE_PAYMENT' },
  { label: '项目收款', value: 'PROJECT_RECEIPT' },
  { label: '工资付款', value: 'SALARY' },
  { label: '报销付款', value: 'REIMBURSE' },
  { label: '项目付款', value: 'PROJECT_PAYMENT' },
  { label: '账户转账', value: 'TRANSFER' },
  { label: '其他收入', value: 'OTHER_INCOME' },
  { label: '其他支出', value: 'OTHER_EXPENSE' },
  { label: '期初', value: 'OPENING' },
];

/** 来源类型 -> 展示标签 */
const SOURCE_TYPE_LABEL_MAP: Record<string, string> = {
  OPENING: '期初',
  SALES_RECEIPT: '销售收款',
  PURCHASE_PAYMENT: '采购付款',
  MACHINE_PAYMENT: '机械付款',
  PROJECT_RECEIPT: '项目收款',
  SALARY: '工资付款',
  REIMBURSE: '报销付款',
  PROJECT_PAYMENT: '项目付款',
  TRANSFER_IN: '账户转入',
  TRANSFER_OUT: '账户转出',
  OTHER_INCOME: '其他收入',
  OTHER_EXPENSE: '其他支出',
};

/** 成本类型展示（含历史返工/分包） */
const COST_TYPE_LABEL_MAP: Record<string, string> = {
  LABOR: '人工',
  MATERIAL: '材料',
  MACHINE: '机械',
  EXPENSE: '费用',
  TAX: '税金',
  OTHER: '其他',
  REWORK: '返工（历史）',
  SUBCONTRACT: '分包（历史）',
};

/** 关联业务展示 */
const BIZ_TYPE_LABEL_MAP: Record<string, string> = {
  PURCHASE_RETURN: '采购退货退款',
  REWORK_CLAIM: '返工赔款',
};

/** 分摊标签文案 */
function getAllocationLabel(row: ErpConstructionFinanceApi.FundLedgerLine) {
  const labels: string[] = [];
  if (row.allocationBasis === 'PROPORTIONAL') {
    labels.push('按比例分摊');
  }
  if (row.allocationBasis === 'NET_OFFSET') {
    labels.push('净额抵扣');
  }
  if (row.projectAllocationEstimated) {
    labels.push('估算');
  }
  return labels.join('/');
}

/** 项目筛选时优先展示后端返回的本项目分摊金额 */
function getDisplayAmount(row: ErpConstructionFinanceApi.FundLedgerLine) {
  return row.projectAmount ?? row.amount;
}

const summary = ref<ErpConstructionFinanceApi.FundLedgerPage>();

/** 转账净额 = 转入 - 转出 */
const transferNetAmount = computed(
  () =>
    Number(summary.value?.transferInAmount ?? 0) -
    Number(summary.value?.transferOutAmount ?? 0),
);

/** 是否为其他收入/支出行（可作废） */
function isOtherEntry(row: ErpConstructionFinanceApi.FundLedgerLine) {
  return (
    row.sourceType === 'OTHER_INCOME' || row.sourceType === 'OTHER_EXPENSE'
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

/** 作废确认文案 */
function getVoidConfirmTitle(row: ErpConstructionFinanceApi.FundLedgerLine) {
  const label = row.sourceType === 'OTHER_INCOME' ? '其他收入' : '其他支出';
  return `确认作废该笔${label}吗？作废后将从总账移除并重算余额。`;
}

const searchSchema: VbenFormSchema[] = [
  {
    fieldName: 'accountId',
    label: '账户',
    component: 'ApiSelect',
    componentProps: {
      api: getAccountSimpleList,
      labelField: 'name',
      valueField: 'id',
      allowClear: true,
      showSearch: true,
      placeholder: '全部账户',
    },
  },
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
      minWidth: 110,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '',
    },
    { field: 'accountName', title: '账户', minWidth: 130 },
    {
      field: 'sourceName',
      title: '来源',
      minWidth: 110,
      formatter: ({ row }) => getSourceLabel(row),
    },
    { field: 'bizNo', title: '单据号', minWidth: 160 },
    {
      field: 'projectName',
      title: '项目',
      minWidth: 180,
      slots: { default: 'project' },
    },
    {
      field: 'includeInCost',
      title: '计入成本',
      minWidth: 120,
      slots: { default: 'includeInCost' },
    },
    {
      field: 'bizType',
      title: '关联业务',
      minWidth: 130,
      slots: { default: 'bizType' },
    },
    { field: 'counterpartyName', title: '对方', minWidth: 130 },
    {
      title: '收入',
      minWidth: 110,
      align: 'right',
      slots: { default: 'income' },
    },
    {
      title: '支出',
      minWidth: 110,
      align: 'right',
      slots: { default: 'expense' },
    },
    {
      field: 'balance',
      title: '余额',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    { field: 'remark', title: '备注', minWidth: 160 },
    {
      title: '操作',
      width: 100,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];

const [OtherEntryModal, otherEntryModalApi] = useVbenModal({
  connectedComponent: OtherEntryForm,
  destroyOnClose: true,
});

const [OpeningModal, openingModalApi] = useVbenModal({
  connectedComponent: OpeningList,
  destroyOnClose: true,
});

const [Grid, gridApi] = useVbenVxeGrid({
  formOptions: {
    schema: searchSchema,
  },
  gridOptions: {
    columns,
    height: 'auto',
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          const { dateRange, ...rest } = formValues as Record<string, any>;
          const result = await getFundLedgerPage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...rest,
            beginDate: dateRange?.[0],
            endDate: dateRange?.[1],
          });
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
      custom: true,
    },
  } as VxeTableGridOptions<ErpConstructionFinanceApi.FundLedgerLine>,
});

/** 刷新表格（同时刷新汇总） */
function handleRefresh() {
  gridApi.query();
}

/** 打开其他收支登记：IN 其他收入 / OUT 其他支出 */
function handleOtherEntry(direction: 'IN' | 'OUT') {
  otherEntryModalApi.setData({ direction }).open();
}

/** 打开期初维护 */
function handleOpening() {
  openingModalApi.setData({}).open();
}

/** 作废其他收入/支出 */
async function handleVoidOtherEntry(
  row: ErpConstructionFinanceApi.FundLedgerLine,
) {
  if (!row.sourceId) {
    return;
  }
  const hideLoading = message.loading({ content: '作废中...', duration: 0 });
  try {
    await voidOtherEntry(row.sourceId);
    message.success('作废成功');
    handleRefresh();
  } finally {
    hideLoading();
  }
}
</script>

<template>
  <Page auto-content-height>
    <OtherEntryModal @success="handleRefresh" />
    <OpeningModal @success="handleRefresh" />
    <div class="flex h-full min-h-0 flex-col gap-3">
      <div class="shrink-0 rounded-md bg-card p-3">
        <Descriptions bordered :column="6" size="small">
          <Descriptions.Item label="期初余额">
            {{ formatMoney(summary?.beginBalance) }}
          </Descriptions.Item>
          <Descriptions.Item label="本期收入">
            {{ formatMoney(summary?.totalIncome) }}
          </Descriptions.Item>
          <Descriptions.Item label="本期支出">
            {{ formatMoney(summary?.totalExpense) }}
          </Descriptions.Item>
          <Descriptions.Item label="转账净额">
            {{ formatMoney(transferNetAmount) }}
          </Descriptions.Item>
          <Descriptions.Item label="期末余额">
            <span class="font-semibold">
              {{ formatMoney(summary?.endBalance) }}
            </span>
          </Descriptions.Item>
          <Descriptions.Item label="校验">
            <template v-if="summary && summary.balanced !== undefined">
              <span v-if="summary.balanced" class="text-green-600">一致</span>
              <span v-else class="text-red-500">
                不一致（差异 {{ formatMoney(summary.checkDifference) }}）
              </span>
            </template>
            <span v-else>-</span>
          </Descriptions.Item>
        </Descriptions>
      </div>
      <div class="min-h-0 flex-1">
        <Grid table-title="收支明细总账">
          <template #toolbar-tools>
            <TableAction
              :actions="[
                {
                  label: '其他收入',
                  type: 'primary',
                  icon: ACTION_ICON.ADD,
                  auth: ['erp:fund-ledger:entry:create'],
                  onClick: () => handleOtherEntry('IN'),
                },
                {
                  label: '其他支出',
                  type: 'primary',
                  icon: ACTION_ICON.ADD,
                  auth: ['erp:fund-ledger:entry:create'],
                  onClick: () => handleOtherEntry('OUT'),
                },
                {
                  label: '期初维护',
                  type: 'primary',
                  icon: ACTION_ICON.EDIT,
                  auth: ['erp:fund-ledger:update'],
                  onClick: handleOpening,
                },
              ]"
            />
          </template>
          <template #project="{ row }">
            <span>{{ row.projectName || '-' }}</span>
            <Tag v-if="getAllocationLabel(row)" class="ml-1" color="orange">
              {{ getAllocationLabel(row) }}
            </Tag>
          </template>
          <template #includeInCost="{ row }">
            <Tag v-if="row.includeInCost" color="blue">
              {{
                COST_TYPE_LABEL_MAP[row.costType ?? ''] ??
                row.costType ??
                '成本'
              }}
            </Tag>
            <span v-else>-</span>
          </template>
          <template #bizType="{ row }">
            <span v-if="row.bizType">
              {{ BIZ_TYPE_LABEL_MAP[row.bizType ?? ''] ?? row.bizType }}
            </span>
            <span v-else>-</span>
          </template>
          <template #income="{ row }">
            {{
              row.direction === 'IN' ? formatMoney(getDisplayAmount(row)) : ''
            }}
          </template>
          <template #expense="{ row }">
            {{
              row.direction === 'OUT' ? formatMoney(getDisplayAmount(row)) : ''
            }}
          </template>
          <template #actions="{ row }">
            <TableAction
              :actions="[
                {
                  label: '作废',
                  type: 'link',
                  danger: true,
                  icon: ACTION_ICON.CLOSE,
                  auth: ['erp:fund-ledger:entry:void'],
                  ifShow: () => isOtherEntry(row),
                  popConfirm: {
                    title: getVoidConfirmTitle(row),
                    confirm: handleVoidOtherEntry.bind(null, row),
                  },
                },
              ]"
            />
          </template>
        </Grid>
      </div>
    </div>
  </Page>
</template>
