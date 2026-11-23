<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { computed, nextTick, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Alert, Descriptions, InputNumber, message, Tag } from 'ant-design-vue';

import { useVbenForm, z } from '#/adapter/form';
import { useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  approveMeasurement,
  getMeasurement,
} from '#/api/erp/construction/owner-finance';

import { formatMoney, formatPercent } from '../../owner-constants';
import {
  getWorkCategoryLabel,
  MEASUREMENT_WORK_CATEGORY_COLORS,
  MEASUREMENT_WORK_CATEGORY_LABELS,
} from '../data';

interface ApproveRow extends Omit<
  ErpConstructionOwnerFinanceApi.MeasurementItem,
  'approvedUnitPrice'
> {
  approvedQuantity: number;
  approvedUnitPrice?: number;
}

const emit = defineEmits(['success']);
const measurement = ref<ErpConstructionOwnerFinanceApi.Measurement>();
const rows = ref<ApproveRow[]>([]);
const deductionValues = ref({
  deductAdvanceAmount: 0,
  deductMaterialAmount: 0,
  deductOtherAmount: 0,
  deductPenaltyAmount: 0,
});

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 110,
  },
  wrapperClass: 'grid-cols-2',
  layout: 'horizontal',
  schema: [
    {
      fieldName: 'deductAdvanceAmount',
      label: '预付款扣回',
      component: 'InputNumber',
      defaultValue: 0,
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 0.01,
        placeholder: '扣回预付款，单位：元',
      },
      rules: z.number().min(0, '预付款扣回不能小于 0'),
    },
    {
      fieldName: 'deductMaterialAmount',
      label: '甲供材扣款',
      component: 'InputNumber',
      defaultValue: 0,
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 0.01,
        placeholder: '甲供材扣款，单位：元',
      },
      rules: z.number().min(0, '甲供材扣款不能小于 0'),
    },
    {
      fieldName: 'deductPenaltyAmount',
      label: '罚款',
      component: 'InputNumber',
      defaultValue: 0,
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 0.01,
        placeholder: '罚款，单位：元',
      },
      rules: z.number().min(0, '罚款不能小于 0'),
    },
    {
      fieldName: 'deductOtherAmount',
      label: '其他扣款',
      component: 'InputNumber',
      defaultValue: 0,
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 0.01,
        placeholder: '其他扣款，单位：元',
      },
      rules: z.number().min(0, '其他扣款不能小于 0'),
    },
    {
      fieldName: 'dueDate',
      label: '到期日',
      component: 'DatePicker',
      componentProps: {
        allowClear: true,
        format: 'YYYY-MM-DD',
        valueFormat: 'YYYY-MM-DD',
        placeholder: '可选，默认按合同账期',
      },
    },
    {
      fieldName: 'comment',
      label: '审定意见',
      component: 'Textarea',
      componentProps: {
        rows: 2,
        placeholder: '请输入审定意见',
      },
      formItemClass: 'col-span-2',
    },
  ],
  showDefaultActions: false,
  handleValuesChange: (values) => {
    deductionValues.value = {
      deductAdvanceAmount: Number(values.deductAdvanceAmount ?? 0),
      deductMaterialAmount: Number(values.deductMaterialAmount ?? 0),
      deductPenaltyAmount: Number(values.deductPenaltyAmount ?? 0),
      deductOtherAmount: Number(values.deductOtherAmount ?? 0),
    };
  },
});

/** 装新 + 合同清单内（BOQ）行审定单价锁定为合同单价 */
function isBoqPriceLocked(row: ApproveRow) {
  return (
    (row.workCategory ?? 'NEW_INSTALL') === 'NEW_INSTALL' &&
    row.pricingSource === 'BOQ'
  );
}

/** 审定单价留空沿用申报价，0 为零价核定 */
function getEffectiveApprovedUnitPrice(row: ApproveRow) {
  if (row.approvedUnitPrice === null || row.approvedUnitPrice === undefined) {
    return Number(row.unitPrice ?? 0);
  }
  const price = Number(row.approvedUnitPrice);
  return Number.isFinite(price) ? price : Number(row.unitPrice ?? 0);
}

function getRowApprovedAmount(row: ApproveRow) {
  return Number(row.approvedQuantity ?? 0) * getEffectiveApprovedUnitPrice(row);
}

function getApprovedQuantityMin(row: ApproveRow) {
  return Math.min(Number(row.declaredQuantity ?? 0), 0);
}

function getApprovedQuantityMax(row: ApproveRow) {
  return Math.max(Number(row.declaredQuantity ?? 0), 0);
}

function getAmountClass(value?: number) {
  const amount = Number(value ?? 0);
  if (amount < 0) {
    return 'text-red-500';
  }
  if (amount > 0) {
    return 'text-green-600';
  }
  return '';
}

const approvedAmountTotal = computed(() =>
  rows.value.reduce((total, row) => total + getRowApprovedAmount(row), 0),
);

/** 审定时各类审定小计（实时；无返工明细时隐藏返工项） */
const approvedCategorySubtotals = computed(() => {
  const subtotals: Record<string, number> = {
    NEW_INSTALL: 0,
    DEMOLITION: 0,
    CHANGE_VISA: 0,
    REWORK: 0,
  };
  let hasRework = false;
  rows.value.forEach((row) => {
    const key = row.workCategory ?? 'NEW_INSTALL';
    if (key === 'REWORK') {
      hasRework = true;
    }
    subtotals[key] = (subtotals[key] ?? 0) + getRowApprovedAmount(row);
  });
  return (
    Object.keys(
      MEASUREMENT_WORK_CATEGORY_LABELS,
    ) as Array<ErpConstructionOwnerFinanceApi.MeasurementWorkCategory>
  )
    .filter(
      (key) =>
        key !== 'REWORK' || hasRework || Math.abs(subtotals.REWORK ?? 0) > 1e-6,
    )
    .map((key) => ({
      key,
      label: MEASUREMENT_WORK_CATEGORY_LABELS[key],
      amount: subtotals[key] ?? 0,
    }));
});

const retentionRate = computed(() =>
  Number(measurement.value?.monthlyRetentionRate ?? 0),
);

const retentionDeductAmount = computed(
  () => approvedAmountTotal.value * retentionRate.value,
);

const deductionTotal = computed(
  () =>
    deductionValues.value.deductAdvanceAmount +
    deductionValues.value.deductMaterialAmount +
    retentionDeductAmount.value +
    deductionValues.value.deductPenaltyAmount +
    deductionValues.value.deductOtherAmount,
);

const netAmount = computed(
  () => approvedAmountTotal.value - deductionTotal.value,
);

async function syncGrid() {
  await nextTick();
  if (gridApi.grid) {
    await gridApi.grid.reloadData(rows.value);
  }
}

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: [
      { type: 'seq', title: '序号', width: 60 },
      {
        field: 'workCategory',
        title: '分类',
        width: 120,
        slots: { default: 'workCategory' },
      },
      { field: 'sourceDocNo', title: '来源单号', minWidth: 150 },
      { field: 'itemCode', title: '编码', minWidth: 120 },
      { field: 'itemName', title: '名称', minWidth: 170 },
      { field: 'spec', title: '规格型号', minWidth: 110 },
      { field: 'material', title: '材质', minWidth: 90 },
      { field: 'unit', title: '单位', width: 70 },
      {
        field: 'declaredQuantity',
        title: '申报数量',
        minWidth: 110,
        align: 'right',
        slots: { default: 'declaredQuantity' },
      },
      {
        field: 'unitPrice',
        title: '申报单价',
        minWidth: 110,
        align: 'right',
        formatter: ({ cellValue }) => formatMoney(cellValue),
      },
      {
        field: 'approvedQuantity',
        title: '审定数量',
        minWidth: 140,
        slots: { default: 'approvedQuantity' },
      },
      {
        field: 'approvedUnitPrice',
        title: '审定单价',
        minWidth: 200,
        slots: { default: 'approvedUnitPrice' },
      },
      {
        field: 'approvedAmount',
        title: '审定金额',
        minWidth: 120,
        align: 'right',
        slots: { default: 'approvedAmount' },
      },
    ] as VxeTableGridOptions<ApproveRow>['columns'],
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
  } as VxeTableGridOptions<ApproveRow>,
});

function validateRows() {
  if (rows.value.length === 0) {
    throw new Error('计量明细为空，无法审定');
  }
  rows.value.forEach((row, index) => {
    const prefix = `第 ${index + 1} 行（${getWorkCategoryLabel(
      row.workCategory ?? 'NEW_INSTALL',
    )}）：`;
    if (row.id === undefined) {
      throw new Error(`${prefix}明细编号缺失，请重新打开`);
    }
    const declared = Number(row.declaredQuantity ?? 0);
    const approved = Number(row.approvedQuantity);
    if (!Number.isFinite(approved)) {
      throw new TypeError(`${prefix}审定数量必须为数字`);
    }
    if (declared >= 0) {
      if (approved < -1e-6) {
        throw new Error(`${prefix}正向明细审定数量不能为负`);
      }
      if (approved > declared + 1e-6) {
        throw new Error(`${prefix}审定数量不能超过申报数量`);
      }
    } else {
      if (approved > 1e-6) {
        throw new Error(`${prefix}负核减明细审定数量不能大于 0`);
      }
      if (approved < declared - 1e-6) {
        throw new Error(`${prefix}审定数量不能小于申报核减数量`);
      }
    }
    if (row.approvedUnitPrice !== null && row.approvedUnitPrice !== undefined) {
      const price = Number(row.approvedUnitPrice);
      if (!Number.isFinite(price) || price < 0) {
        throw new Error(`${prefix}审定单价不能为负`);
      }
    }
  });
}

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid || !measurement.value?.id) {
      return;
    }
    try {
      validateRows();
    } catch (error) {
      message.error(
        error instanceof Error ? error.message : '审定明细校验失败',
      );
      return;
    }
    if (netAmount.value < -1e-6) {
      message.error('扣款合计不能超过审定金额（净额不能为负）');
      return;
    }
    const values = await formApi.getValues();
    modalApi.lock();
    try {
      await approveMeasurement({
        id: measurement.value.id,
        items: rows.value.map((row) => ({
          id: row.id as number,
          approvedQuantity: Number(row.approvedQuantity ?? 0),
          approvedUnitPrice:
            row.approvedUnitPrice === null ||
            row.approvedUnitPrice === undefined
              ? undefined
              : Number(row.approvedUnitPrice),
        })),
        deductAdvanceAmount: Number(values.deductAdvanceAmount ?? 0),
        deductMaterialAmount: Number(values.deductMaterialAmount ?? 0),
        deductPenaltyAmount: Number(values.deductPenaltyAmount ?? 0),
        deductOtherAmount: Number(values.deductOtherAmount ?? 0),
        dueDate: values.dueDate || undefined,
        comment: values.comment,
      });
      await modalApi.close();
      emit('success');
      message.success('审定成功，列表已刷新');
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      measurement.value = undefined;
      rows.value = [];
      return;
    }
    const data =
      modalApi.getData() as ErpConstructionOwnerFinanceApi.Measurement;
    if (!data?.id) {
      return;
    }
    modalApi.lock();
    try {
      measurement.value = await getMeasurement(data.id);
      await formApi.reset();
      await formApi.setValues({
        deductAdvanceAmount: Number(measurement.value.deductAdvanceAmount ?? 0),
        deductMaterialAmount: Number(
          measurement.value.deductMaterialAmount ?? 0,
        ),
        deductPenaltyAmount: Number(measurement.value.deductPenaltyAmount ?? 0),
        deductOtherAmount: Number(measurement.value.deductOtherAmount ?? 0),
        dueDate: undefined,
        comment: '',
      });
      rows.value = (measurement.value.items ?? []).map((item) => {
        const locked =
          (item.workCategory ?? 'NEW_INSTALL') === 'NEW_INSTALL' &&
          item.pricingSource === 'BOQ';
        return {
          ...item,
          approvedQuantity: Number(item.declaredQuantity ?? 0),
          approvedUnitPrice: locked ? Number(item.unitPrice ?? 0) : undefined,
        };
      });
      await syncGrid();
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal
    :title="measurement ? `审定计量单 - ${measurement.no}` : '审定计量单'"
    class="w-4/5"
  >
    <template v-if="measurement">
      <div class="mx-3 mb-2 text-sm text-gray-500">
        项目：{{ measurement.projectName || '-' }}；合同：{{
          measurement.contractName || '-'
        }}；期间：{{ measurement.periodYm }}；当月质保金率：{{
          formatPercent(measurement.monthlyRetentionRate)
        }}
      </div>
      <Alert
        class="mx-3 mb-3"
        type="info"
        show-icon
        message="装新合同清单内（BOQ）行审定单价锁定合同单价不可改；拆旧/合同外/每日签证（含 0 元签证核定单价）允许甲方审定改价（留空 = 沿用申报价，填数 = 按审定单价核定，0 = 零价核定，负数不允许）。"
      />
      <Form class="mx-3" />
      <div class="mx-3 mt-3">
        <Grid>
          <template #workCategory="{ row }">
            <Tag
              :color="
                MEASUREMENT_WORK_CATEGORY_COLORS[
                  row.workCategory ?? 'NEW_INSTALL'
                ] || 'default'
              "
            >
              {{ getWorkCategoryLabel(row.workCategory ?? 'NEW_INSTALL') }}
            </Tag>
          </template>
          <template #declaredQuantity="{ row }">
            <span
              :class="Number(row.declaredQuantity) < 0 ? 'text-red-500' : ''"
            >
              {{ formatMoney(row.declaredQuantity) }}
            </span>
          </template>
          <template #approvedQuantity="{ row }">
            <InputNumber
              v-model:value="row.approvedQuantity"
              :min="getApprovedQuantityMin(row)"
              :max="getApprovedQuantityMax(row)"
              :precision="4"
              :step="0.0001"
              class="w-full"
              placeholder="审定数量"
            />
          </template>
          <template #approvedUnitPrice="{ row }">
            <InputNumber
              v-if="isBoqPriceLocked(row)"
              :value="Number(row.unitPrice ?? 0)"
              :precision="6"
              class="w-full"
              disabled
            />
            <InputNumber
              v-else
              v-model:value="row.approvedUnitPrice"
              :min="0"
              :precision="6"
              :step="0.01"
              class="w-full"
              placeholder="留空沿用申报价，0=零价核定"
            />
          </template>
          <template #approvedAmount="{ row }">
            <span :class="getAmountClass(getRowApprovedAmount(row))">
              {{ formatMoney(getRowApprovedAmount(row)) }}
            </span>
          </template>
        </Grid>
      </div>
      <div class="mx-3 mt-2 flex flex-wrap gap-x-5 gap-y-1 text-sm">
        <span
          v-for="item in approvedCategorySubtotals"
          :key="item.key"
          class="flex items-baseline gap-1"
        >
          <span class="text-gray-500">{{ item.label }}</span>
          <span :class="getAmountClass(item.amount)">
            {{ formatMoney(item.amount) }}
          </span>
        </span>
      </div>
      <Descriptions :column="4" bordered size="small" class="mx-3 mt-3">
        <Descriptions.Item label="审定合计">
          {{ formatMoney(approvedAmountTotal) }}
        </Descriptions.Item>
        <Descriptions.Item label="质保金扣款（只读）">
          {{ formatMoney(retentionDeductAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="扣款合计">
          {{ formatMoney(deductionTotal) }}
        </Descriptions.Item>
        <Descriptions.Item label="净额">
          <span :class="getAmountClass(netAmount)">
            {{ formatMoney(netAmount) }}
          </span>
        </Descriptions.Item>
      </Descriptions>
    </template>
  </Modal>
</template>
