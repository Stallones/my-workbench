<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionMealApi } from '#/api/erp/construction/labor/meal-record';

import { ref } from 'vue';

import { useVbenDrawer } from '@vben/common-ui';

import { Button, Descriptions, message, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  confirmMealRecord,
  confirmMealRecordBatch,
  deleteMealRecord,
  getMealRecordPage,
  getMealRecordSummary,
  unconfirmMealRecord,
} from '#/api/erp/construction/labor/meal-record';

import { formatMoney, toDateString } from '../../constants';
import {
  getMealPaymentStatusTag,
  getMealRecordStatusTag,
  getMealTypeTag,
  MEAL_RECORD_STATUS_CONFIRMED,
  MEAL_RECORD_STATUS_DRAFT,
  useMealRecordColumns,
  useMealRecordFormSchema,
} from '../data';
import MealDetailDrawer from './detail-drawer.vue';

const emit = defineEmits<{
  editRecord: [record: ErpConstructionMealApi.MealRecord];
}>();

const summary = ref<ErpConstructionMealApi.MealRecordSummary>();
const selectedRows = ref<ErpConstructionMealApi.MealRecord[]>([]);

const [DetailDrawerComp, detailDrawerApi] = useVbenDrawer({
  connectedComponent: MealDetailDrawer,
  destroyOnClose: true,
});

function refresh() {
  gridApi.query();
}

function handleDetail(row: ErpConstructionMealApi.MealRecord) {
  if (!row.id) {
    return;
  }
  detailDrawerApi.setData({ id: row.id }).open();
}

async function handleConfirm(row: ErpConstructionMealApi.MealRecord) {
  if (!row.id) {
    return;
  }
  await confirmMealRecord(row.id);
  message.success('确认成功，已进入应付台账');
  refresh();
}

async function handleBatchConfirm() {
  const draftIds = selectedRows.value
    .filter((row) => row.status === MEAL_RECORD_STATUS_DRAFT && row.id)
    .map((row) => row.id!);
  if (draftIds.length === 0) {
    message.warning('请先勾选草稿状态的餐费记录');
    return;
  }
  await confirmMealRecordBatch(draftIds);
  message.success(`已批量确认 ${draftIds.length} 条餐费记录入应付`);
  refresh();
}

async function handleUnconfirm(row: ErpConstructionMealApi.MealRecord) {
  if (!row.id) {
    return;
  }
  await unconfirmMealRecord(row.id);
  message.success('已反确认回草稿');
  refresh();
}

async function handleDelete(row: ErpConstructionMealApi.MealRecord) {
  if (!row.id) {
    return;
  }
  await deleteMealRecord(row.id);
  message.success('删除成功');
  refresh();
}

const [Grid, gridApi] = useVbenVxeGrid({
  formOptions: {
    schema: useMealRecordFormSchema(),
  },
  gridOptions: {
    columns: useMealRecordColumns(),
    height: 'auto',
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          selectedRows.value = [];
          await gridApi.grid?.clearCheckboxRow?.();
          const result = await getMealRecordPage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...formValues,
          });
          try {
            summary.value = await getMealRecordSummary(formValues);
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
    checkboxConfig: {
      highlight: true,
      range: true,
    },
    toolbarConfig: {
      refresh: true,
      search: true,
    },
  } as VxeTableGridOptions<ErpConstructionMealApi.MealRecord>,
  gridEvents: {
    checkboxAll: ({
      records,
    }: {
      records: ErpConstructionMealApi.MealRecord[];
    }) => {
      selectedRows.value = records;
    },
    checkboxChange: ({
      records,
    }: {
      records: ErpConstructionMealApi.MealRecord[];
    }) => {
      selectedRows.value = records;
    },
  },
});

defineExpose({ refresh });
</script>

<template>
  <DetailDrawerComp />
  <div class="flex h-full min-h-0 flex-col gap-3">
    <div class="shrink-0 rounded-md border border-border bg-card p-3">
      <Descriptions bordered :column="5" size="small">
        <Descriptions.Item label="记录数">
          {{ summary?.recordCount ?? 0 }}
        </Descriptions.Item>
        <Descriptions.Item label="总餐次（中 / 晚）">
          {{ summary?.totalMealCount ?? 0 }} 餐（{{
            summary?.lunchCount ?? 0
          }}
          / {{ summary?.dinnerCount ?? 0 }}）
        </Descriptions.Item>
        <Descriptions.Item label="餐费总额">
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
      <Grid table-title="餐费记录台账">
        <template #toolbar-tools>
          <TableAction
            :actions="[
              {
                label: '批量确认入应付',
                type: 'primary',
                icon: ACTION_ICON.ADD,
                auth: ['erp:meal-record:confirm'],
                onClick: handleBatchConfirm,
              },
            ]"
          />
        </template>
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
        <template #mealType="{ row }">
          <Tag :color="getMealTypeTag(row.mealType).color">
            {{ getMealTypeTag(row.mealType).label }}
          </Tag>
        </template>
        <template #status="{ row }">
          <Tag :color="getMealRecordStatusTag(row.status).color">
            {{ getMealRecordStatusTag(row.status).label }}
          </Tag>
        </template>
        <template #paymentStatus="{ row }">
          <Tag :color="getMealPaymentStatusTag(row.paymentStatus).color">
            {{ getMealPaymentStatusTag(row.paymentStatus).label }}
          </Tag>
        </template>
        <template #actions="{ row }">
          <TableAction
            :actions="[
              {
                label: '明细',
                type: 'link',
                onClick: handleDetail.bind(null, row),
              },
              {
                label: '去登记页',
                type: 'link',
                onClick: () =>
                  emit('editRecord', {
                    ...row,
                    mealDate: toDateString(row.mealDate) ?? '',
                  }),
              },
              {
                label: '确认入应付',
                type: 'link',
                auth: ['erp:meal-record:confirm'],
                ifShow: row.status === MEAL_RECORD_STATUS_DRAFT,
                popConfirm: {
                  title: '确认入应付并计入项目费用成本吗？',
                  confirm: handleConfirm.bind(null, row),
                },
              },
              {
                label: '反确认',
                type: 'link',
                danger: true,
                auth: ['erp:meal-record:unconfirm'],
                ifShow:
                  row.status === MEAL_RECORD_STATUS_CONFIRMED &&
                  Number(row.paidAmount ?? 0) === 0,
                popConfirm: {
                  title: '反确认后将移出应付台账并反冲成本，确认继续？',
                  confirm: handleUnconfirm.bind(null, row),
                },
              },
              {
                label: '删除',
                type: 'link',
                danger: true,
                auth: ['erp:meal-record:delete'],
                ifShow: row.status === MEAL_RECORD_STATUS_DRAFT,
                popConfirm: {
                  title: '确认删除该草稿餐费记录吗？',
                  confirm: handleDelete.bind(null, row),
                },
              },
            ]"
          />
        </template>
      </Grid>
    </div>
  </div>
</template>
