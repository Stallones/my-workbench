<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionMealApi } from '#/api/erp/construction/labor/meal-record';

import { nextTick, ref } from 'vue';

import { useVbenDrawer } from '@vben/common-ui';

import { Button, Descriptions, Spin, Tag } from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { getMealSettlement } from '#/api/erp/construction/labor/meal-record';

import { formatMoney, toDateString } from '../../constants';
import {
  formatMealDateRange,
  getMealPaymentStatusTag,
  getMealTypeTag,
} from '../data';
import MealDetailDrawer from './detail-drawer.vue';

const loading = ref(false);
const detail = ref<ErpConstructionMealApi.MealSettlement>();

const [RecordDetailDrawerComp, recordDetailDrawerApi] = useVbenDrawer({
  connectedComponent: MealDetailDrawer,
  destroyOnClose: true,
});

function openRecordDetail(row: ErpConstructionMealApi.MealRecord) {
  if (!row.id) {
    return;
  }
  recordDetailDrawerApi.setData({ id: row.id }).open();
}

const [RecordGrid, recordGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: [
      { type: 'seq', title: '序号', width: 60 },
      { field: 'no', title: '餐费单号', minWidth: 160, slots: { default: 'no' } },
      {
        field: 'mealDate',
        title: '日期',
        width: 110,
        formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
      },
      {
        field: 'mealType',
        title: '餐次',
        width: 85,
        slots: { default: 'mealType' },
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
    ],
    data: [],
    minHeight: 240,
    border: true,
    rowConfig: {
      keyField: 'id',
      isHover: true,
    },
    pagerConfig: { enabled: false },
    toolbarConfig: { enabled: false },
  } as VxeTableGridOptions<ErpConstructionMealApi.MealRecord>,
});

const [Drawer, drawerApi] = useVbenDrawer({
  class: 'w-[min(980px,94vw)]!',
  closeOnClickModal: true,
  showConfirmButton: false,
  contentClass: 'overflow-y-auto p-4',
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      detail.value = undefined;
      return;
    }
    const data = drawerApi.getData() as { id?: number } | undefined;
    if (!data?.id) {
      return;
    }
    loading.value = true;
    try {
      detail.value = await getMealSettlement(data.id);
      await nextTick();
      await recordGridApi.grid?.reloadData?.(detail.value.records ?? []);
    } finally {
      loading.value = false;
    }
  },
});
</script>

<template>
  <RecordDetailDrawerComp />
  <Drawer title="餐费汇总应付单详情">
    <Spin :spinning="loading">
      <div v-if="detail" class="flex flex-col gap-3">
        <Descriptions bordered :column="3" size="small">
          <Descriptions.Item label="汇总单号">
            {{ detail.no }}
          </Descriptions.Item>
          <Descriptions.Item label="项目">
            {{ detail.projectName || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="收款方">
            {{ detail.payeeName || '餐费' }}
          </Descriptions.Item>
          <Descriptions.Item label="用餐区间">
            {{ formatMealDateRange(detail.startDate, detail.endDate) }}
          </Descriptions.Item>
          <Descriptions.Item label="餐次条数">
            {{ detail.recordCount }} 条
          </Descriptions.Item>
          <Descriptions.Item label="总餐次（中 / 晚）">
            {{ detail.mealCount }} 餐（{{ detail.lunchCount }} /
            {{ detail.dinnerCount }}）
          </Descriptions.Item>
          <Descriptions.Item label="应付总额">
            <span class="font-semibold">
              ¥{{ formatMoney(detail.totalAmount) }}
            </span>
          </Descriptions.Item>
          <Descriptions.Item label="已付金额">
            ¥{{ formatMoney(detail.paidAmount) }}
          </Descriptions.Item>
          <Descriptions.Item label="未付金额">
            <span class="font-semibold text-primary">
              ¥{{ formatMoney(detail.unpaidAmount) }}
            </span>
          </Descriptions.Item>
          <Descriptions.Item label="付款状态">
            <Tag
              v-if="Number(detail.pendingPaymentAmount ?? 0) > 0"
              color="cyan"
            >
              待出纳确认 ¥{{ formatMoney(detail.pendingPaymentAmount) }}
            </Tag>
            <Tag v-else :color="getMealPaymentStatusTag(detail.paymentStatus).color">
              {{ getMealPaymentStatusTag(detail.paymentStatus).label }}
            </Tag>
          </Descriptions.Item>
          <Descriptions.Item label="确认时间">
            {{ toDateString(detail.confirmTime) || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="备注">
            {{ detail.remark || '-' }}
          </Descriptions.Item>
        </Descriptions>

        <RecordGrid table-title="包含的每日餐费记录（点击单号查看用餐工人）">
          <template #no="{ row }">
            <Button
              type="link"
              size="small"
              class="!h-auto !px-0"
              @click.stop="openRecordDetail(row)"
            >
              {{ row.no }}
            </Button>
          </template>
          <template #mealType="{ row }">
            <Tag :color="getMealTypeTag(row.mealType).color">
              {{ getMealTypeTag(row.mealType).label }}
            </Tag>
          </template>
        </RecordGrid>
      </div>
    </Spin>
  </Drawer>
</template>
