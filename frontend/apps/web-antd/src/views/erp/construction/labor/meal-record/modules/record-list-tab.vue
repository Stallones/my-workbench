<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionMealApi } from '#/api/erp/construction/labor/meal-record';

import { ref } from 'vue';
import { useRouter } from 'vue-router';

import { useVbenDrawer } from '@vben/common-ui';

import { Button, Descriptions, message, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  confirmMealRecordBatch,
  deleteMealRecord,
  getMealRecordPage,
  getMealRecordSummary,
  returnMealSettlement,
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
import SettlementDetailDrawer from './settlement-detail-drawer.vue';

const emit = defineEmits<{
  editRecord: [record: ErpConstructionMealApi.MealRecord];
  settlementChanged: [];
}>();

const router = useRouter();
const summary = ref<ErpConstructionMealApi.MealRecordSummary>();
const selectedRows = ref<ErpConstructionMealApi.MealRecord[]>([]);

const [DetailDrawerComp, detailDrawerApi] = useVbenDrawer({
  connectedComponent: MealDetailDrawer,
  destroyOnClose: true,
});

const [SettlementDrawerComp, settlementDrawerApi] = useVbenDrawer({
  connectedComponent: SettlementDetailDrawer,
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

function handleOpenSettlement(settlementId?: number) {
  if (!settlementId) {
    return;
  }
  settlementDrawerApi.setData({ id: settlementId }).open();
}

async function handleConfirm(row: ErpConstructionMealApi.MealRecord) {
  if (!row.id) {
    return;
  }
  const resp = await confirmMealRecordBatch([row.id]);
  const noHint =
    resp?.settlementNos?.length > 0
      ? `，生成汇总应付单 ${resp.settlementNos.join('、')}`
      : '';
  message.success(`确认成功${noHint}`);
  emit('settlementChanged');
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
  const resp = await confirmMealRecordBatch(draftIds);
  if (resp && resp.settlementCount > 0) {
    const noList = resp.settlementNos?.join('、') ?? '';
    message.success(
      `已确认 ${resp.confirmedRecordCount} 条餐费，生成 ${resp.settlementCount} 张汇总应付单${noList ? `（${noList}）` : ''}`,
    );
  } else {
    message.success(`已批量确认 ${draftIds.length} 条餐费记录入应付`);
  }
  emit('settlementChanged');
  refresh();
}

function canReturnRow(row: ErpConstructionMealApi.MealRecord) {
  if (row.status !== MEAL_RECORD_STATUS_CONFIRMED) {
    return false;
  }
  if (row.settlementId) {
    return row.paymentStatus === 0;
  }
  return Number(row.paidAmount ?? 0) === 0;
}

function getReturnConfirmTitle(row: ErpConstructionMealApi.MealRecord) {
  if (row.settlementId) {
    const count = row.settlementRecordCount ?? 1;
    const noText = row.settlementNo || `#${row.settlementId}`;
    return `将退回整张汇总单 ${noText}（共 ${count} 条），反冲成本并释放所含餐费回草稿，确认继续？`;
  }
  return '退回后将移出应付台账并反冲成本，确认继续？';
}

async function handleReturn(row: ErpConstructionMealApi.MealRecord) {
  if (!row.id) {
    return;
  }
  if (row.settlementId) {
    await returnMealSettlement(row.settlementId);
    message.success(`已退回汇总单 ${row.settlementNo ?? ''}，所含记录已回到草稿`);
  } else {
    await unconfirmMealRecord(row.id);
    message.success('已退回草稿');
  }
  emit('settlementChanged');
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
  <SettlementDrawerComp />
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
        <Descriptions.Item label="待入应付总额">
          <span class="font-semibold text-orange-600">
            ¥{{ formatMoney(summary?.draftAmount) }}
          </span>
        </Descriptions.Item>
        <Descriptions.Item label="已入应付总额">
          <span class="font-semibold text-primary">
            ¥{{ formatMoney(summary?.confirmedAmount) }}
          </span>
        </Descriptions.Item>
      </Descriptions>
    </div>

    <div class="min-h-0 flex-1">
      <Grid table-title="餐费记录明细（批量勾选自动按项目与收款方汇总入应付）">
        <template #toolbar-tools>
          <TableAction
            :actions="[
              {
                label: '新增登记',
                icon: ACTION_ICON.ADD,
                auth: ['erp:meal-record:create'],
                onClick: () =>
                  router.push({
                    path: '/erp/labor/daily-record',
                    query: { task: 'meal' },
                  }),
              },
              {
                label: '批量确认入应付',
                type: 'primary',
                icon: ACTION_ICON.AUDIT,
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
        <template #settlementNo="{ row }">
          <Button
            v-if="row.settlementId && row.settlementNo"
            type="link"
            size="small"
            class="!h-auto !px-0"
            @click.stop="handleOpenSettlement(row.settlementId)"
          >
            {{ row.settlementNo }}
          </Button>
          <Tag
            v-else-if="row.status === MEAL_RECORD_STATUS_CONFIRMED"
            color="default"
          >
            历史直进
          </Tag>
          <span v-else class="text-muted-foreground">-</span>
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
                label: '编辑',
                type: 'link',
                icon: ACTION_ICON.EDIT,
                ifShow: row.status === MEAL_RECORD_STATUS_DRAFT,
                onClick: () =>
                  emit('editRecord', {
                    ...row,
                    mealDate: toDateString(row.mealDate) ?? '',
                  }),
              },
              {
                label: '确认',
                type: 'link',
                icon: ACTION_ICON.AUDIT,
                auth: ['erp:meal-record:confirm'],
                ifShow: row.status === MEAL_RECORD_STATUS_DRAFT,
                popConfirm: {
                  title: '确认后将生成 1 张餐费汇总应付单并计入项目成本，确认继续？',
                  confirm: handleConfirm.bind(null, row),
                },
              },
              {
                label: '退回',
                type: 'link',
                danger: true,
                icon: ACTION_ICON.REFRESH,
                auth: ['erp:meal-record:unconfirm'],
                ifShow: row.status === MEAL_RECORD_STATUS_CONFIRMED,
                disabled: !canReturnRow(row),
                tooltip: canReturnRow(row)
                  ? undefined
                  : '已发生付款，不能退回',
                popConfirm: {
                  title: getReturnConfirmTitle(row),
                  confirm: handleReturn.bind(null, row),
                },
              },
            ]"
            :drop-down-actions="[
              {
                label: '删除',
                type: 'link',
                danger: true,
                icon: ACTION_ICON.DELETE,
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
