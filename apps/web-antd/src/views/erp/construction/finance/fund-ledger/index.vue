<script lang="ts" setup>
import type { VbenFormSchema } from '#/adapter/form';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { onMounted, ref } from 'vue';

import { Page, useVbenModal } from '@vben/common-ui';

import { Button, Descriptions, Spin } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import { getFundLedgerSummary } from '#/api/erp/construction/finance';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getAccountSimpleList } from '#/api/erp/finance/account';

import { formatMoney } from '../constants';
import { toDateString } from '../owner-constants';
import OpeningList from './modules/opening-list.vue';

/** 资金流水 */
defineOptions({ name: 'ErpConstructionFinanceFundLedger' });

const loading = ref(false);
const summary = ref<ErpConstructionFinanceApi.FundLedgerSummary>();
const lastQuery = ref<ErpConstructionFinanceApi.FundLedgerSummaryReq>({});

const [OpeningModal, openingModalApi] = useVbenModal({
  connectedComponent: OpeningList,
  destroyOnClose: true,
});

/** 查询汇总 */
async function loadSummary(
  params: ErpConstructionFinanceApi.FundLedgerSummaryReq,
) {
  loading.value = true;
  try {
    lastQuery.value = params;
    summary.value = await getFundLedgerSummary(params);
  } finally {
    loading.value = false;
  }
}

/** 刷新汇总（期初维护后） */
function refreshSummary() {
  loadSummary(lastQuery.value);
}

/** 打开期初维护 */
function handleOpening() {
  openingModalApi.setData({}).open();
}

const schema: VbenFormSchema[] = [
  {
    fieldName: 'accountId',
    label: '付款账户',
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
    fieldName: 'beginDate',
    label: '开始日期',
    component: 'DatePicker',
    componentProps: {
      valueFormat: 'YYYY-MM-DD',
      format: 'YYYY-MM-DD',
      allowClear: true,
      placeholder: '请选择开始日期',
    },
  },
  {
    fieldName: 'endDate',
    label: '结束日期',
    component: 'DatePicker',
    componentProps: {
      valueFormat: 'YYYY-MM-DD',
      format: 'YYYY-MM-DD',
      allowClear: true,
      placeholder: '请选择结束日期',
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
      placeholder: '请选择项目',
    },
  },
];

const [Form] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 80,
  },
  wrapperClass: 'grid-cols-4',
  layout: 'horizontal',
  schema,
  showDefaultActions: true,
  submitButtonOptions: {
    content: '查询',
  },
  handleSubmit: async (values) => {
    await loadSummary(values as ErpConstructionFinanceApi.FundLedgerSummaryReq);
  },
});

onMounted(() => refreshSummary());
</script>

<template>
  <Page>
    <OpeningModal @success="refreshSummary" />
    <div class="mb-4 rounded-lg bg-card p-4">
      <Form />
    </div>
    <div class="mb-2 flex items-center justify-between">
      <div class="text-base font-medium">资金台账汇总</div>
      <Button v-access:code="['erp:fund-ledger:update']" @click="handleOpening">
        期初维护
      </Button>
    </div>
    <Spin :spinning="loading">
      <Descriptions bordered :column="3" size="small">
        <Descriptions.Item label="付款账户">
          {{ summary?.accountName || '全部账户' }}
        </Descriptions.Item>
        <Descriptions.Item label="期初日期">
          {{ toDateString(summary?.openingDate) || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="期初余额">
          {{ formatMoney(summary?.openingBalance) }}
        </Descriptions.Item>
        <Descriptions.Item label="ERP 收款">
          {{ formatMoney(summary?.erpReceiptAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="ERP 付款">
          {{ formatMoney(summary?.erpPaymentAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="项目付款">
          {{ formatMoney(summary?.constructionPaymentAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="项目收款">
          {{ formatMoney(summary?.constructionReceiptAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="余额" :span="2">
          <span class="text-lg font-semibold">
            {{ formatMoney(summary?.balance) }}
          </span>
        </Descriptions.Item>
      </Descriptions>
    </Spin>
  </Page>
</template>
