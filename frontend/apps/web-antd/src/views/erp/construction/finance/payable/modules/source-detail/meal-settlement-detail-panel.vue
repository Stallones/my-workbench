<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionMealApi } from '#/api/erp/construction/labor/meal-record';

import type { PayableSourceDetailPayload } from './types';

import { onMounted, ref, watch } from 'vue';

import { Descriptions, message, Tag } from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { getMealSettlement } from '#/api/erp/construction/labor/meal-record';

import { formatMoney } from '../../../constants';
import { toDateString } from '../../../owner-constants';
import { buildStaticGridOptions, getErrorMessage, reloadGrid } from './types';

const props = defineProps<{
  payload?: PayableSourceDetailPayload;
  sourceId: number;
}>();

const emit = defineEmits<{
  loadingChange: [loading: boolean];
}>();

const settlement = ref<ErpConstructionMealApi.MealSettlement>();

function formatRange(start?: string, end?: string) {
  const s = toDateString(start) ?? '';
  const e = toDateString(end) ?? '';
  if (!s && !e) {
    return '-';
  }
  return !e || s === e ? s : `${s} ~ ${e}`;
}

const recordColumns: VxeTableGridOptions<ErpConstructionMealApi.MealRecord>['columns'] =
  [
    { type: 'seq', title: '序号', width: 60 },
    { field: 'no', title: '餐费单号', minWidth: 155 },
    {
      field: 'mealDate',
      title: '用餐日期',
      width: 110,
      formatter: ({ cellValue }) => toDateString(cellValue) || '-',
    },
    {
      field: 'mealTypeName',
      title: '餐次',
      width: 85,
      formatter: ({ row }) =>
        row.mealTypeName || (row.mealType === 'LUNCH' ? '中餐' : '晚餐'),
    },
    { field: 'mealCount', title: '餐次数', width: 85, align: 'right' },
    {
      field: 'unitPrice',
      title: '餐标（元）',
      width: 105,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'totalAmount',
      title: '小计（元）',
      width: 115,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    { field: 'remark', title: '备注', minWidth: 130 },
  ];

const [RecordGrid, recordGridApi] = useVbenVxeGrid({
  gridOptions: buildStaticGridOptions(recordColumns),
});

async function load(id: number) {
  emit('loadingChange', true);
  try {
    settlement.value = await getMealSettlement(id);
    await reloadGrid(recordGridApi, settlement.value.records ?? []);
  } catch (error) {
    message.error(getErrorMessage(error, '加载来源单据失败'));
  } finally {
    emit('loadingChange', false);
  }
}

onMounted(() => load(props.sourceId));
watch(
  () => props.sourceId,
  (id) => {
    void load(id);
  },
);
</script>

<template>
  <div v-if="settlement" class="flex flex-col gap-3">
    <Descriptions bordered :column="3" size="small">
      <Descriptions.Item label="汇总单号">
        {{ settlement.no }}
      </Descriptions.Item>
      <Descriptions.Item label="项目">
        {{ settlement.projectName || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="收款方">
        {{ settlement.payeeName || '餐费' }}
      </Descriptions.Item>
      <Descriptions.Item label="用餐区间">
        {{ formatRange(settlement.startDate, settlement.endDate) }}
      </Descriptions.Item>
      <Descriptions.Item label="餐次条数">
        {{ settlement.recordCount ?? 0 }} 条
      </Descriptions.Item>
      <Descriptions.Item label="总餐次（中 / 晚）">
        {{ settlement.mealCount ?? 0 }} 餐（{{ settlement.lunchCount ?? 0 }} /
        {{ settlement.dinnerCount ?? 0 }}）
      </Descriptions.Item>
      <Descriptions.Item label="应付总额">
        {{ formatMoney(settlement.totalAmount) }}
      </Descriptions.Item>
      <Descriptions.Item label="已付金额">
        {{ formatMoney(settlement.paidAmount) }}
      </Descriptions.Item>
      <Descriptions.Item label="未付金额">
        {{ formatMoney(settlement.unpaidAmount) }}
      </Descriptions.Item>
      <Descriptions.Item label="付款状态">
        <Tag
          v-if="Number(settlement.pendingPaymentAmount ?? 0) > 0"
          color="cyan"
        >
          待出纳确认 ¥{{ formatMoney(settlement.pendingPaymentAmount) }}
        </Tag>
        <Tag v-else-if="settlement.paymentStatus === 20" color="success">
          已付清
        </Tag>
        <Tag v-else-if="settlement.paymentStatus === 10" color="processing">
          部分付款
        </Tag>
        <Tag v-else>未付</Tag>
      </Descriptions.Item>
      <Descriptions.Item label="备注" :span="2">
        {{ settlement.remark || '-' }}
      </Descriptions.Item>
    </Descriptions>
    <RecordGrid table-title="汇总包含的每日餐费记录" />
  </div>
</template>
