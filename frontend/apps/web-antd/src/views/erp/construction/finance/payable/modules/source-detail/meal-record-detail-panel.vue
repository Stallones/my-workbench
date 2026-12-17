<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionMealApi } from '#/api/erp/construction/labor/meal-record';

import type { PayableSourceDetailPayload } from './types';

import { onMounted, ref, watch } from 'vue';

import { Descriptions, message } from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { getMealRecord } from '#/api/erp/construction/labor/meal-record';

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

const mealRecord = ref<ErpConstructionMealApi.MealRecord>();

const mealItemColumns: VxeTableGridOptions<ErpConstructionMealApi.MealRecordItem>['columns'] =
  [
    { type: 'seq', title: '序号', width: 60 },
    { field: 'workerNo', title: '工号', width: 110 },
    { field: 'workerName', title: '工人姓名', minWidth: 120 },
    { field: 'workTypeName', title: '工种', minWidth: 120 },
    { field: 'mealPortions', title: '份数', width: 90, align: 'right' },
    {
      field: 'unitPrice',
      title: '餐标（元）',
      width: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'amount',
      title: '小计（元）',
      width: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    { field: 'remark', title: '备注', minWidth: 140 },
  ];

const [MealItemGrid, mealItemGridApi] = useVbenVxeGrid({
  gridOptions: buildStaticGridOptions(mealItemColumns),
});

async function load(id: number) {
  emit('loadingChange', true);
  try {
    mealRecord.value = await getMealRecord(id);
    await reloadGrid(mealItemGridApi, mealRecord.value.items ?? []);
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
  <div v-if="mealRecord" class="flex flex-col gap-3">
    <Descriptions bordered :column="3" size="small">
      <Descriptions.Item label="餐费单号">
        {{ mealRecord.no }}
      </Descriptions.Item>
      <Descriptions.Item label="项目">
        {{ mealRecord.projectName || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="用餐日期">
        {{ toDateString(mealRecord.mealDate) || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="餐次">
        {{ mealRecord.mealTypeName || mealRecord.mealType }}
      </Descriptions.Item>
      <Descriptions.Item label="餐次数">
        {{ mealRecord.mealCount ?? 0 }} 餐
      </Descriptions.Item>
      <Descriptions.Item label="餐标（元）">
        {{ formatMoney(mealRecord.unitPrice) }}
      </Descriptions.Item>
      <Descriptions.Item label="餐费总额">
        {{ formatMoney(mealRecord.totalAmount) }}
      </Descriptions.Item>
      <Descriptions.Item label="已付金额">
        {{ formatMoney(mealRecord.paidAmount) }}
      </Descriptions.Item>
      <Descriptions.Item label="未付金额">
        {{ formatMoney(mealRecord.unpaidAmount) }}
      </Descriptions.Item>
      <Descriptions.Item label="收款方">
        {{ mealRecord.payeeName || '餐费' }}
      </Descriptions.Item>
      <Descriptions.Item label="备注" :span="2">
        {{ mealRecord.remark || '-' }}
      </Descriptions.Item>
    </Descriptions>
    <MealItemGrid table-title="用餐工人明细" />
  </div>
</template>
