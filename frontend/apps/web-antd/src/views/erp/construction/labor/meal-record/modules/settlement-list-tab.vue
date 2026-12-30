<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionMealApi } from '#/api/erp/construction/labor/meal-record';

import { ref } from 'vue';
import { useRouter } from 'vue-router';

import { useVbenDrawer } from '@vben/common-ui';

import { Button, Descriptions, Tag } from 'ant-design-vue';

import { TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  getMealSettlementPage,
  getMealSettlementSummary,
} from '#/api/erp/construction/labor/meal-record';

import { formatMoney } from '../../constants';
import {
  getMealPaymentStatusTag,
  MEAL_PAYMENT_STATUS_PAID,
  useMealSettlementColumns,
  useMealSettlementFormSchema,
} from '../data';
import SettlementDetailDrawer from './settlement-detail-drawer.vue';

const emit = defineEmits<{
  settlementChanged: [];
}>();
void emit;

const router = useRouter();
const summary = ref<ErpConstructionMealApi.MealSettlementSummary>();

const [DetailDrawerComp, detailDrawerApi] = useVbenDrawer({
  connectedComponent: SettlementDetailDrawer,
  destroyOnClose: true,
});

function refresh() {
  gridApi.query();
}

function handleDetail(row: ErpConstructionMealApi.MealSettlement) {
  if (!row.id) {
    return;
  }
  detailDrawerApi.setData({ id: row.id }).open();
}

function hasPendingPayment(row: ErpConstructionMealApi.MealSettlement) {
  return Number(row.pendingPaymentAmount ?? 0) > 0;
}

function goCashSettlement() {
  void router.push('/erp/finance/cash-settlement');
}

function goPayableHub() {
  void router.push('/erp/finance/payable-hub?tab=payable');
}

const [Grid, gridApi] = useVbenVxeGrid({
  formOptions: {
    schema: useMealSettlementFormSchema(),
  },
  gridOptions: {
    columns: useMealSettlementColumns(),
    height: 'auto',
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          const result = await getMealSettlementPage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...formValues,
          });
          try {
            summary.value = await getMealSettlementSummary(formValues);
          } catch {
            summary.value = undefined;
          }
          return result;
        },
      },
    },
    rowConfig: {
      keyField: 'id',
      isHover: true,
    },
    toolbarConfig: {
      refresh: true,
      search: true,
    },
  } as VxeTableGridOptions<ErpConstructionMealApi.MealSettlement>,
});

defineExpose({ refresh });
</script>

<template>
  <DetailDrawerComp />
  <div class="flex h-full min-h-0 flex-col gap-3">
    <div class="shrink-0 rounded-md border border-border bg-card p-3">
      <Descriptions bordered :column="6" size="small">
        <Descriptions.Item label="汇总单数">
          {{ summary?.settlementCount ?? 0 }}
        </Descriptions.Item>
        <Descriptions.Item label="含餐次记录">
          {{ summary?.recordCount ?? 0 }} 条
        </Descriptions.Item>
        <Descriptions.Item label="总餐次（中 / 晚）">
          {{ summary?.totalMealCount ?? 0 }}（{{ summary?.lunchCount ?? 0 }} /
          {{ summary?.dinnerCount ?? 0 }}）
        </Descriptions.Item>
        <Descriptions.Item label="应付总额">
          <span class="font-semibold">
            ¥{{ formatMoney(summary?.totalAmount) }}
          </span>
        </Descriptions.Item>
        <Descriptions.Item label="已付总额">
          ¥{{ formatMoney(summary?.paidAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="未付总额">
          <span class="font-semibold text-primary">
            ¥{{ formatMoney(summary?.unpaidAmount) }}
          </span>
        </Descriptions.Item>
      </Descriptions>
    </div>

    <div class="min-h-0 flex-1">
      <Grid table-title="餐费汇总应付单（如需退回，请由财务在应付台账操作）">
        <template #no="{ row }">
          <Button
            v-if="row.no"
            type="link"
            size="small"
            class="!h-auto !px-0"
            @click.stop="handleDetail(row)"
          >
            {{ row.no }}
          </Button>
          <span v-else>-</span>
        </template>
        <template #paymentStatus="{ row }">
          <Tag v-if="hasPendingPayment(row)" color="cyan">
            待出纳确认
          </Tag>
          <Tag v-else :color="getMealPaymentStatusTag(row.paymentStatus).color">
            {{ getMealPaymentStatusTag(row.paymentStatus).label }}
          </Tag>
        </template>
        <template #actions="{ row }">
          <TableAction
            :actions="[
              {
                label: '去出纳确认',
                type: 'link',
                ifShow: () => hasPendingPayment(row),
                onClick: goCashSettlement,
              },
              {
                label: '去应付台账',
                type: 'link',
                ifShow: () =>
                  !hasPendingPayment(row) &&
                  row.paymentStatus !== MEAL_PAYMENT_STATUS_PAID,
                onClick: goPayableHub,
              },
            ]"
          />
        </template>
      </Grid>
    </div>
  </div>
</template>
