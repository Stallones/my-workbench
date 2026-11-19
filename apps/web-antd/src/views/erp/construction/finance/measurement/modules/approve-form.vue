<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { computed, nextTick, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Descriptions, InputNumber, message } from 'ant-design-vue';

import { useVbenForm, z } from '#/adapter/form';
import { useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  approveMeasurement,
  getMeasurement,
} from '#/api/erp/construction/owner-finance';

import { formatMoney, formatPercent } from '../../owner-constants';

interface ApproveRow extends ErpConstructionOwnerFinanceApi.MeasurementItem {
  approvedQuantity: number;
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

const approvedAmountTotal = computed(() =>
  rows.value.reduce(
    (total, row) =>
      total + Number(row.approvedQuantity ?? 0) * Number(row.unitPrice ?? 0),
    0,
  ),
);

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
      { field: 'itemCode', title: '清单编码', minWidth: 120 },
      { field: 'itemName', title: '清单名称', minWidth: 170 },
      { field: 'unit', title: '单位', minWidth: 70 },
      {
        field: 'declaredQuantity',
        title: '申报数量',
        minWidth: 100,
        align: 'right',
      },
      {
        field: 'unitPrice',
        title: '单价',
        minWidth: 100,
        align: 'right',
        formatter: ({ cellValue }) => formatMoney(cellValue),
      },
      {
        field: 'approvedQuantity',
        title: '审定数量',
        minWidth: 130,
        slots: { default: 'approvedQuantity' },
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
    const prefix = `第 ${index + 1} 行：`;
    if (row.id === undefined) {
      throw new Error(`${prefix}明细编号缺失，请重新打开`);
    }
    const approved = Number(row.approvedQuantity);
    if (!Number.isFinite(approved) || approved < 0) {
      throw new Error(`${prefix}审定数量必须大于等于 0`);
    }
    if (approved > Number(row.declaredQuantity ?? 0) + 1e-6) {
      throw new Error(`${prefix}审定数量不能超过申报数量`);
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
    } catch (error: any) {
      message.error(error.message || '审定明细校验失败');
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
      message.success('审定成功，已生成应收');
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
      rows.value = (measurement.value.items ?? []).map((item) => ({
        ...item,
        approvedQuantity: Number(
          item.approvedQuantity ?? item.declaredQuantity ?? 0,
        ),
      }));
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
      <div class="mx-3 mb-3 text-sm text-gray-500">
        项目：{{ measurement.projectName || '-' }}；合同：{{
          measurement.contractName || '-'
        }}；期间：{{ measurement.periodYm }}；当月质保金率：{{
          formatPercent(measurement.monthlyRetentionRate)
        }}
      </div>
      <Form class="mx-3" />
      <div class="mx-3 mt-3">
        <Grid>
          <template #approvedQuantity="{ row }">
            <InputNumber
              v-model:value="row.approvedQuantity"
              :min="0"
              :max="Number(row.declaredQuantity ?? 0)"
              :precision="4"
              :step="0.0001"
              class="w-full"
              placeholder="审定数量"
            />
          </template>
          <template #approvedAmount="{ row }">
            {{
              formatMoney(
                Number(row.approvedQuantity ?? 0) * Number(row.unitPrice ?? 0),
              )
            }}
          </template>
        </Grid>
      </div>
      <Descriptions :column="4" bordered size="small" class="mx-3 mt-4">
        <Descriptions.Item label="审定金额">
          {{ formatMoney(approvedAmountTotal) }}
        </Descriptions.Item>
        <Descriptions.Item label="质保金扣款（只读）">
          {{ formatMoney(retentionDeductAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="扣款合计">
          {{ formatMoney(deductionTotal) }}
        </Descriptions.Item>
        <Descriptions.Item label="净额">
          {{ formatMoney(netAmount) }}
        </Descriptions.Item>
      </Descriptions>
    </template>
  </Modal>
</template>
