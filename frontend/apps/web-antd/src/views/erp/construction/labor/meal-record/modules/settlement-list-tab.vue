<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionMealApi } from '#/api/erp/construction/labor/meal-record';

import { ref } from 'vue';
import { useRouter } from 'vue-router';

import { useVbenDrawer } from '@vben/common-ui';

import { Button, Descriptions, message, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  getMealSettlementPage,
  getMealSettlementSummary,
  returnMealSettlement,
} from '#/api/erp/construction/labor/meal-record';

import { formatMoney } from '../../constants';
import {
  getMealPaymentStatusTag,
  useMealSettlementColumns,
  useMealSettlementFormSchema,
} from '../data';
import SettlementDetailDrawer from './settlement-detail-drawer.vue';

const emit = defineEmits<{
  settlementChanged: [];
}>();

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

function canReturn(row: ErpConstructionMealApi.MealSettlement) {
  return Number(row.paidAmount ?? 0) === 0 && !hasPendingPayment(row);
}

function getReturnDisabledTip(row: ErpConstructionMealApi.MealSettlement) {
  if (hasPendingPayment(row)) {
    return '存在待出纳确认付款，请先到收付款管理退回';
  }
  if (Number(row.paidAmount ?? 0) > 0) {
    return '已发生付款，不能退回';
  }
  return undefined;
}

function goCashSettlement() {
  void router.push('/erp/finance/cash-settlement');
}

async function handleReturn(row: ErpConstructionMealApi.MealSettlement) {
  if (!row.id) {
    return;
  }
  await returnMealSettlement(row.id);
  message.success(`已退回汇总单 ${row.no}，所含 ${row.recordCount} 条记录已回到草稿`);
  emit('settlementChanged');
  refresh();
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
      <Grid table-title="餐费汇总应付单（退回后所含餐费记录将恢复为草稿）">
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
                label: '退回',
                type: 'link',
                danger: true,
                icon: ACTION_ICON.REFRESH,
                auth: ['erp:meal-record:unconfirm'],
                disabled: !canReturn(row),
                tooltip: canReturn(row)
                  ? undefined
                  : getReturnDisabledTip(row),
                popConfirm: {
                  title: `确认退回汇总单 ${row.no}（共 ${row.recordCount} 条）吗？将移出应付台账、反冲成本并释放所含餐费回草稿。`,
                  confirm: handleReturn.bind(null, row),
                },
              },
            ]"
          />
        </template>
      </Grid>
    </div>
  </div>
</template>
