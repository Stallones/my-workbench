<script lang="ts" setup>
import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { computed, nextTick, onMounted, ref } from 'vue';

import { Page } from '@vben/common-ui';

import { Descriptions } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { getProjectCostPage } from '#/api/erp/construction/finance';
import { getProjectSimpleList } from '#/api/erp/construction/project';

import {
  COST_TYPE_OPTIONS,
  formatMoney,
  getOptionLabel,
} from '../../finance/constants';
import { toDateString } from '../../finance/owner-constants';

/** 项目人工成本 */
defineOptions({ name: 'ErpConstructionReportProjectLaborCost' });

const loading = ref(false);
const rows = ref<ErpConstructionFinanceApi.ProjectCost[]>([]);

/** 按成本类型汇总（direction=-1 表示反向冲销） */
const costTypeSummary = computed(() =>
  COST_TYPE_OPTIONS.map((option) => ({
    ...option,
    amount: rows.value
      .filter((row) => row.costType === option.value)
      .reduce(
        (sum, row) =>
          sum + Number(row.amount ?? 0) * Number(row.direction ?? 1),
        0,
      ),
  })),
);

/** 合计 */
const totalAmount = computed(() =>
  rows.value.reduce(
    (sum, row) => sum + Number(row.amount ?? 0) * Number(row.direction ?? 1),
    0,
  ),
);

/** 分页拉取全部成本明细（pageSize 上限 200，循环拉取保证汇总准确） */
async function loadAllCosts(
  params: ErpConstructionFinanceApi.ProjectCostPageParam,
) {
  loading.value = true;
  try {
    const pageSize = 200;
    let pageNo = 1;
    let total = 0;
    const all: ErpConstructionFinanceApi.ProjectCost[] = [];
    // 防御性上限，避免异常 total 导致无限循环
    for (let i = 0; i < 50; i++) {
      const result = await getProjectCostPage({
        ...params,
        pageNo,
        pageSize,
      });
      all.push(...result.list);
      total = result.total;
      if (all.length >= total || result.list.length === 0) {
        break;
      }
      pageNo++;
    }
    rows.value = all;
    await nextTick();
    if (gridApi.grid) {
      await gridApi.grid.reloadData(all);
    }
  } finally {
    loading.value = false;
  }
}

const schema: VbenFormSchema[] = [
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
    fieldName: 'costType',
    label: '成本类型',
    component: 'Select',
    componentProps: {
      options: COST_TYPE_OPTIONS,
      allowClear: true,
      placeholder: '全部成本类型',
    },
  },
  {
    fieldName: 'businessDate',
    label: '业务日期',
    component: 'RangePicker',
    componentProps: {
      format: 'YYYY-MM-DD',
      valueFormat: 'YYYY-MM-DD',
      allowClear: true,
      placeholder: ['开始日期', '结束日期'],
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
    await loadAllCosts(
      values as ErpConstructionFinanceApi.ProjectCostPageParam,
    );
  },
});

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: [
      { type: 'seq', title: '序号', width: 60 },
      { field: 'projectName', title: '项目', minWidth: 180 },
      {
        field: 'businessDate',
        title: '业务日期',
        minWidth: 120,
        formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
      },
      {
        field: 'costType',
        title: '成本类型',
        minWidth: 100,
        formatter: ({ cellValue }) =>
          getOptionLabel(COST_TYPE_OPTIONS, cellValue),
      },
      { field: 'costCodeName', title: '成本科目', minWidth: 130 },
      { field: 'sourceType', title: '来源类型', minWidth: 120 },
      { field: 'sourceId', title: '来源单据', minWidth: 110 },
      {
        field: 'amount',
        title: '金额',
        minWidth: 120,
        align: 'right',
        formatter: ({ row }) =>
          formatMoney(Number(row.amount ?? 0) * Number(row.direction ?? 1)),
      },
      { field: 'remark', title: '备注', minWidth: 180 },
    ],
    data: [],
    minHeight: 320,
    border: true,
    rowConfig: {
      keyField: 'id',
      isHover: true,
    },
    pagerConfig: {
      enabled: false,
    },
    toolbarConfig: {
      enabled: false,
    },
  } as VxeTableGridOptions<ErpConstructionFinanceApi.ProjectCost>,
});

onMounted(() => loadAllCosts({}));
</script>

<template>
  <Page auto-content-height>
    <div class="mb-4 rounded-lg bg-card p-4">
      <Form />
    </div>
    <div class="mb-4 rounded-lg bg-card p-4">
      <div v-if="loading" class="mb-2 text-sm text-gray-500">加载中...</div>
      <Descriptions bordered :column="5" size="small" title="按成本类型汇总">
        <Descriptions.Item
          v-for="item in costTypeSummary"
          :key="item.value"
          :label="item.label"
        >
          {{ formatMoney(item.amount) }}
        </Descriptions.Item>
        <Descriptions.Item label="合计">
          <span class="font-semibold">{{ formatMoney(totalAmount) }}</span>
        </Descriptions.Item>
      </Descriptions>
    </div>
    <Grid table-title="成本明细" />
  </Page>
</template>
