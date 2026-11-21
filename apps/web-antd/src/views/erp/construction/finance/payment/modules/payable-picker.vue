<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { nextTick, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Alert, message, Tag } from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { getPayableUnpaidList } from '#/api/erp/construction/finance';

import { toDateString } from '../../owner-constants';
import {
  formatMoneyOrDash,
  getPayableSourceTypeLabel,
  getPayableStatusLabel,
  getPaymentTypeLabel,
  PAYMENT_TYPE_SOURCE_TYPES,
} from '../data';

interface PickerContext {
  payeeId?: number;
  payeeType?: string;
  paymentType?: string;
}

const emit = defineEmits<{
  success: [rows: ErpConstructionFinanceApi.Payable[]];
}>();

const context = ref<PickerContext>({});
const rows = ref<ErpConstructionFinanceApi.Payable[]>([]);
const loading = ref(false);

/** 付款类型 -> 可选的应付来源类型 */
function getSourceTypes() {
  if (!context.value.paymentType) {
    return null;
  }
  return PAYMENT_TYPE_SOURCE_TYPES[context.value.paymentType] ?? [];
}

/** 是否与单头收款对象一致 */
function matchPayee(row: ErpConstructionFinanceApi.Payable) {
  const { payeeId, payeeType } = context.value;
  if (payeeType && row.payeeType && row.payeeType !== payeeType) {
    return false;
  }
  if (payeeId !== undefined && payeeId !== null && row.payeeId) {
    return row.payeeId === payeeId;
  }
  return true;
}

/** 按付款类型/收款对象过滤待付单据（unpaid-list 仅支持 projectId/sourceType） */
function filterRows(list: ErpConstructionFinanceApi.Payable[]) {
  const sourceTypes = getSourceTypes();
  return list.filter((row) => {
    if (sourceTypes && !sourceTypes.includes(row.sourceType)) {
      return false;
    }
    if (Number(row.unpaidAmount ?? 0) === 0) {
      return false;
    }
    return matchPayee(row);
  });
}

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: [
      { type: 'checkbox', width: 44, fixed: 'left' },
      {
        field: 'sourceType',
        title: '来源类型',
        minWidth: 110,
        formatter: ({ cellValue }) => getPayableSourceTypeLabel(cellValue),
      },
      { field: 'sourceNo', title: '来源单号', minWidth: 160 },
      {
        field: 'sourceDate',
        title: '应付日期',
        minWidth: 110,
        formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
      },
      { field: 'projectName', title: '项目', minWidth: 160 },
      { field: 'payeeName', title: '收款方', minWidth: 130 },
      {
        field: 'totalAmount',
        title: '应付总额',
        minWidth: 120,
        align: 'right',
        formatter: ({ cellValue }) => formatMoneyOrDash(cellValue),
      },
      {
        field: 'paidAmount',
        title: '已付/已退',
        minWidth: 120,
        align: 'right',
        formatter: ({ cellValue }) => formatMoneyOrDash(cellValue),
      },
      {
        field: 'unpaidAmount',
        title: '待付/待抵扣',
        minWidth: 130,
        align: 'right',
        slots: { default: 'unpaidAmount' },
      },
      {
        field: 'status',
        title: '状态',
        minWidth: 100,
        formatter: ({ cellValue }) => getPayableStatusLabel(cellValue),
      },
      {
        field: 'projectAllocationEstimated',
        title: '归属口径',
        minWidth: 110,
        slots: { default: 'estimated' },
      },
    ],
    data: [],
    minHeight: 360,
    border: true,
    rowConfig: {
      keyField: 'sourceNo',
      isHover: true,
    },
    checkboxConfig: {
      highlight: true,
      range: true,
    },
    pagerConfig: {
      enabled: false,
    },
    toolbarConfig: {
      enabled: false,
    },
  } as VxeTableGridOptions<ErpConstructionFinanceApi.Payable>,
});

/** 加载待付清单 */
async function loadData() {
  loading.value = true;
  try {
    const result = await getPayableUnpaidList({});
    const list = Array.isArray(result) ? result : [];
    rows.value = filterRows(list);
    await nextTick();
    if (gridApi.grid) {
      await gridApi.grid.reloadData(rows.value);
      await gridApi.grid.clearCheckboxRow();
    }
  } finally {
    loading.value = false;
  }
}

/** 确认选择 */
function handleOk() {
  const selected = (gridApi.grid?.getCheckboxRecords?.() ??
    []) as ErpConstructionFinanceApi.Payable[];
  if (selected.length === 0) {
    message.warning('请选择要支付的单据');
    return;
  }
  emit('success', selected);
  modalApi.close();
}

const [Modal, modalApi] = useVbenModal({
  onConfirm: handleOk,
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      context.value = {};
      rows.value = [];
      return;
    }
    context.value = (modalApi.getData() as PickerContext | undefined) ?? {};
    await loadData();
  },
});
</script>

<template>
  <Modal
    :title="`从应付台账选择待付单据${
      context.paymentType
        ? `（${getPaymentTypeLabel(context.paymentType)}）`
        : ''
    }`"
    class="w-4/5"
  >
    <Alert
      class="mb-3"
      type="info"
      show-icon
      message="采购退货为负数，可与同一供应商的采购入库正数同单轧差；单头净实付必须大于 0。"
    />
    <div v-if="loading" class="mb-2 text-sm text-gray-500">加载中...</div>
    <Grid table-title="待付清单">
      <template #unpaidAmount="{ row }">
        <span :class="Number(row.unpaidAmount ?? 0) < 0 ? 'text-red-500' : ''">
          {{ formatMoneyOrDash(row.unpaidAmount) }}
        </span>
      </template>
      <template #estimated="{ row }">
        <Tag v-if="row.projectAllocationEstimated" color="orange">估算</Tag>
        <span v-else>-</span>
      </template>
    </Grid>
  </Modal>
</template>
