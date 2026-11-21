<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { computed, ref } from 'vue';

import { useAccess } from '@vben/access';
import { useVbenModal } from '@vben/common-ui';

import { Descriptions, message, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  getPayablePage,
  getPayableSummary,
} from '#/api/erp/construction/finance';

import { formatMoney } from '../constants';
import {
  formatMoneyOrDash,
  PAYABLE_SOURCE_TO_PAYMENT_TYPE,
} from '../payment/data';
import PaymentForm from '../payment/modules/payment-form.vue';
import { getPayableStatusTag, useGridColumns, useGridFormSchema } from './data';

/** 统一应付台账 */
defineOptions({ name: 'ErpConstructionFinancePayableContent' });

const props = withDefaults(defineProps<{ hubMode?: boolean }>(), {
  hubMode: false,
});
const emit = defineEmits<{
  pay: [preset: Partial<ErpConstructionFinanceApi.PaymentSaveReq>];
}>();

const { hasAccessByCodes } = useAccess();
const summary = ref<ErpConstructionFinanceApi.PayableSummary[]>([]);
const selectedRows = ref<ErpConstructionFinanceApi.Payable[]>([]);

const [PaymentFormModal, paymentFormModalApi] = useVbenModal({
  connectedComponent: PaymentForm,
  destroyOnClose: true,
});

/** 刷新台账 */
function handleRefresh() {
  gridApi.query();
}

/** 是否允许发起付款 */
function canPay(row: ErpConstructionFinanceApi.Payable) {
  return row.status !== 20 && Number(row.unpaidAmount ?? 0) !== 0;
}

/** 汇总字段兼容别名（后端按项目/来源返回多行，前端聚合） */
const summaryCount = computed(() =>
  (summary.value ?? []).reduce((sum, row) => sum + Number(row.count ?? 0), 0),
);
const totalAmount = computed(() =>
  (summary.value ?? []).reduce(
    (sum, row) => sum + Number(row.totalAmount ?? row.totalPayableAmount ?? 0),
    0,
  ),
);
const paidAmount = computed(() =>
  (summary.value ?? []).reduce(
    (sum, row) => sum + Number(row.paidAmount ?? row.totalPaidAmount ?? 0),
    0,
  ),
);
const unpaidAmount = computed(() =>
  (summary.value ?? []).reduce(
    (sum, row) => sum + Number(row.unpaidAmount ?? row.totalUnpaidAmount ?? 0),
    0,
  ),
);

/** 从应付行构建付款单（同付款类型、同收款方、可跨项目） */
function buildPaymentPreset(rows: ErpConstructionFinanceApi.Payable[]) {
  const payableRows = rows.filter((row) => canPay(row));
  if (payableRows.length === 0) {
    message.warning('所选单据已付清，无可付金额');
    return null;
  }
  const paymentTypes = new Set(
    payableRows.map(
      (row) => PAYABLE_SOURCE_TO_PAYMENT_TYPE[row.sourceType] ?? 'OTHER',
    ),
  );
  if (paymentTypes.size > 1) {
    message.warning('请选择同一付款类型的应付单据（采购/工资/报销/机械）');
    return null;
  }
  const payees = new Set(
    payableRows.map((row) => `${row.payeeType ?? ''}:${row.payeeId ?? ''}`),
  );
  if (payees.size > 1) {
    message.warning('请选择同一收款方的应付单据');
    return null;
  }
  const paymentType = [...paymentTypes][0]!;
  const first = payableRows[0]!;
  const projectIds = new Set(
    payableRows
      .map((row) => row.projectId)
      .filter((projectId): projectId is number => !!projectId),
  );
  const payeeType = paymentType === 'PURCHASE' ? 'SUPPLIER' : first.payeeType;
  return {
    paymentType,
    payeeType,
    payeeId: first.payeeId,
    projectId: projectIds.size === 1 ? [...projectIds][0] : undefined,
    remark: `应付台账付款：${payableRows
      .map((row) => row.sourceNo)
      .filter(Boolean)
      .join('、')}`,
    items: payableRows.map((row) => ({
      amount: Number(row.unpaidAmount ?? 0),
      bizId: row.sourceId,
      bizNo: row.sourceNo,
      bizType: row.sourceType,
      projectId: row.projectId,
    })),
  } satisfies Partial<ErpConstructionFinanceApi.PaymentSaveReq>;
}

/** 发起付款 */
function handlePay(rows: ErpConstructionFinanceApi.Payable[]) {
  if (!hasAccessByCodes(['erp:payment:create'])) {
    message.warning('发起付款需要「付款新增」权限');
    return;
  }
  const preset = buildPaymentPreset(rows);
  if (!preset) {
    return;
  }
  if (
    preset.paymentType === 'PURCHASE' &&
    (preset.items ?? []).reduce(
      (sum, item) => sum + Number(item.amount ?? 0),
      0,
    ) <= 0
  ) {
    message.info('当前仅为退货负向抵扣，请在付款单中继续选择采购入库单轧差');
  }
  // 聚合页内：切到「付款管理」Tab 并带入待付单据
  if (props.hubMode) {
    emit('pay', preset);
    return;
  }
  paymentFormModalApi
    .setData({
      title: '发起付款（应付台账）',
      preset,
    })
    .open();
}

/** 勾选批量发起付款 */
function handleBatchPay() {
  if (selectedRows.value.length === 0) {
    message.warning('请先勾选应付单据');
    return;
  }
  handlePay(selectedRows.value);
}

const [Grid, gridApi] = useVbenVxeGrid({
  formOptions: {
    schema: useGridFormSchema(),
  },
  gridOptions: {
    columns: useGridColumns(),
    height: 'auto',
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          // 刷新/查询后清空旧勾选，避免对已不在结果集中的单据发起付款
          selectedRows.value = [];
          await gridApi.grid?.clearCheckboxRow();
          const result = await getPayablePage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...formValues,
          });
          try {
            // 汇总与列表使用同一组筛选条件（项目/来源/供应商/状态）
            summary.value = await getPayableSummary({ ...formValues });
          } catch {
            summary.value = [];
          }
          return result;
        },
      },
    },
    rowConfig: {
      keyField: 'sourceNo',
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
  } as VxeTableGridOptions<ErpConstructionFinanceApi.Payable>,
  gridEvents: {
    checkboxAll: ({
      records,
    }: {
      records: ErpConstructionFinanceApi.Payable[];
    }) => {
      selectedRows.value = records;
    },
    checkboxChange: ({
      records,
    }: {
      records: ErpConstructionFinanceApi.Payable[];
    }) => {
      selectedRows.value = records;
    },
  },
});
</script>

<template>
  <PaymentFormModal @success="handleRefresh" />
  <div class="flex h-full min-h-0 flex-col gap-3">
    <div class="shrink-0 rounded-md bg-card p-3">
      <Descriptions bordered :column="4" size="small">
        <Descriptions.Item label="单据数">
          {{ summaryCount || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="应付总额">
          {{ formatMoney(totalAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="已付/已退">
          {{ formatMoney(paidAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="未付/待抵扣">
          <span :class="unpaidAmount < 0 ? 'text-red-500' : 'font-semibold'">
            {{ formatMoney(unpaidAmount) }}
          </span>
        </Descriptions.Item>
      </Descriptions>
      <div class="mt-2 text-xs text-gray-500">
        未付为负数表示采购退货待抵扣（与同一供应商采购入库正数同单轧差）；
        跨项目工资/报销显示“估算”归属。
      </div>
    </div>
    <div class="min-h-0 flex-1">
      <Grid table-title="应付台账">
        <template #toolbar-tools>
          <TableAction
            :actions="[
              {
                label: '发起付款（勾选）',
                type: 'primary',
                icon: ACTION_ICON.ADD,
                auth: ['erp:payment:create'],
                onClick: handleBatchPay,
              },
            ]"
          />
        </template>
        <template #unpaidAmount="{ row }">
          <span
            :class="Number(row.unpaidAmount ?? 0) < 0 ? 'text-red-500' : ''"
          >
            {{ formatMoneyOrDash(row.unpaidAmount) }}
          </span>
        </template>
        <template #estimated="{ row }">
          <Tag v-if="row.projectAllocationEstimated" color="orange"> 估算 </Tag>
          <span v-else>-</span>
        </template>
        <template #status="{ row }">
          <Tag :color="getPayableStatusTag(row.status).color">
            {{ getPayableStatusTag(row.status).label }}
          </Tag>
        </template>
        <template #actions="{ row }">
          <TableAction
            :actions="[
              {
                label: '发起付款',
                type: 'link',
                icon: ACTION_ICON.ADD,
                auth: ['erp:payment:create'],
                ifShow: () => canPay(row),
                onClick: handlePay.bind(null, [row]),
              },
            ]"
          />
        </template>
      </Grid>
    </div>
  </div>
</template>
