<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionMealApi } from '#/api/erp/construction/labor/meal-record';

import { nextTick, ref } from 'vue';

import { useVbenDrawer } from '@vben/common-ui';

import { Descriptions, Spin, Tag } from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { getMealRecord } from '#/api/erp/construction/labor/meal-record';

import { formatMoney, toDateString } from '../../constants';
import {
  getMealPaymentStatusTag,
  getMealRecordStatusTag,
  getMealTypeTag,
} from '../data';

const loading = ref(false);
const detail = ref<ErpConstructionMealApi.MealRecord>();

const [ItemGrid, itemGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: [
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
      { field: 'remark', title: '备注', minWidth: 150 },
    ],
    data: [],
    minHeight: 220,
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
  } as VxeTableGridOptions<ErpConstructionMealApi.MealRecordItem>,
});

const [Drawer, drawerApi] = useVbenDrawer({
  class: 'w-[min(920px,92vw)]!',
  closeOnClickModal: true,
  showConfirmButton: false,
  contentClass: 'overflow-y-auto p-4',
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      detail.value = undefined;
      return;
    }
    const data = drawerApi.getData() as { id?: number } | undefined;
    const id = data?.id;
    if (!id) {
      return;
    }
    loading.value = true;
    try {
      detail.value = await getMealRecord(id);
      await nextTick();
      await itemGridApi.grid?.reloadData?.(detail.value.items ?? []);
    } finally {
      loading.value = false;
    }
  },
});
</script>

<template>
  <Drawer title="餐费记录明细">
    <Spin :spinning="loading">
      <div v-if="detail" class="flex flex-col gap-3">
        <Descriptions bordered :column="3" size="small">
          <Descriptions.Item label="单号">{{ detail.no }}</Descriptions.Item>
          <Descriptions.Item label="日期">
            {{ toDateString(detail.mealDate) || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="餐次">
            <Tag :color="getMealTypeTag(detail.mealType).color">
              {{ getMealTypeTag(detail.mealType).label }}
            </Tag>
          </Descriptions.Item>
          <Descriptions.Item label="项目">
            {{ detail.projectName || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="餐次数">
            {{ detail.mealCount ?? 0 }}
          </Descriptions.Item>
          <Descriptions.Item label="餐标（元）">
            {{ formatMoney(detail.unitPrice) }}
          </Descriptions.Item>
          <Descriptions.Item label="餐费总额">
            <span class="font-semibold">
              ¥{{ formatMoney(detail.totalAmount) }}
            </span>
          </Descriptions.Item>
          <Descriptions.Item label="已付金额">
            ¥{{ formatMoney(detail.paidAmount) }}
          </Descriptions.Item>
          <Descriptions.Item label="未付金额">
            ¥{{ formatMoney(detail.unpaidAmount) }}
          </Descriptions.Item>
          <Descriptions.Item label="收款方">
            {{ detail.payeeName || '餐费' }}
          </Descriptions.Item>
          <Descriptions.Item label="单据状态">
            <Tag :color="getMealRecordStatusTag(detail.status).color">
              {{ getMealRecordStatusTag(detail.status).label }}
            </Tag>
          </Descriptions.Item>
          <Descriptions.Item label="所属汇总单">
            {{ detail.settlementNo || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="付款状态">
            <Tag :color="getMealPaymentStatusTag(detail.paymentStatus).color">
              {{ getMealPaymentStatusTag(detail.paymentStatus).label }}
            </Tag>
          </Descriptions.Item>
          <Descriptions.Item label="备注" :span="2">
            {{ detail.remark || '-' }}
          </Descriptions.Item>
        </Descriptions>

        <ItemGrid table-title="用餐工人明细" />
      </div>
    </Spin>
  </Drawer>
</template>
