<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { computed, nextTick, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Button, Descriptions, message, Table, Tag } from 'ant-design-vue';

import { useVbenForm, z } from '#/adapter/form';
import { TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  correctMeasurementConsumption,
  getMeasurement,
} from '#/api/erp/construction/owner-finance';
import { DictTag } from '#/components/dict-tag';

import {
  ERP_OWNER_DICT,
  formatMoney,
  formatPercent,
  MEASUREMENT_STATUS,
  toDateString,
} from '../../owner-constants';
import {
  getWorkCategoryLabel,
  MEASUREMENT_WORK_CATEGORY_COLORS,
} from '../data';
import DocFlowTimeline from '../../../shared/doc-flow-timeline.vue';
import ConsumptionForm from './consumption-form.vue';

const CONSUMPTION_STATUS_LABELS: Record<number, string> = {
  0: '草稿',
  20: '已过账',
  40: '已反冲',
};

const OWNER_TYPE_LABELS: Record<string, string> = {
  A: '甲供',
  B: '乙自购',
};

const consumptionColumns = [
  { dataIndex: 'itemCode', key: 'itemCode', title: '材料编码', width: 140 },
  { dataIndex: 'itemName', key: 'itemName', title: '材料名称', width: 180 },
  { dataIndex: 'ownerType', key: 'ownerType', title: '货主', width: 100 },
  {
    dataIndex: 'quantity',
    key: 'quantity',
    title: '消耗数量',
    width: 120,
    align: 'right' as const,
  },
  { dataIndex: 'unit', key: 'unit', title: '单位', width: 80 },
  { dataIndex: 'status', key: 'status', title: '状态', width: 100 },
  { dataIndex: 'remark', key: 'remark', title: '备注', width: 160 },
  { key: 'actions', title: '操作', width: 120 },
];

const measurement = ref<ErpConstructionOwnerFinanceApi.Measurement>();
const correctingConsumption =
  ref<ErpConstructionOwnerFinanceApi.MeasurementConsumption>();

const canMaintainConsumption = computed(
  () =>
    measurement.value?.status === MEASUREMENT_STATUS.DRAFT ||
    measurement.value?.status === MEASUREMENT_STATUS.DECLARED,
);

const [ConsumptionModal, consumptionModalApi] = useVbenModal({
  connectedComponent: ConsumptionForm,
  destroyOnClose: true,
});

/** 打开材料消耗维护抽屉（草稿/已申报） */
function handleMaintainConsumption() {
  if (!measurement.value?.id) {
    return;
  }
  consumptionModalApi.setData({ id: measurement.value.id }).open();
}

/** 消耗保存后刷新详情 */
function handleConsumptionSuccess() {
  if (measurement.value?.id) {
    void loadDetail(measurement.value.id);
  }
}

function getAmountClass(value?: number) {
  const amount = Number(value ?? 0);
  return amount < 0 ? 'text-red-500' : '';
}

/** 仅已审定单的已过账消耗行允许更正 */
function canCorrectConsumption(
  consumption: ErpConstructionOwnerFinanceApi.MeasurementConsumption,
) {
  return (
    measurement.value?.status === MEASUREMENT_STATUS.APPROVED &&
    consumption.status === 20
  );
}

const [CorrectForm, correctFormApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 110,
  },
  wrapperClass: 'grid-cols-1',
  layout: 'horizontal',
  schema: [
    {
      fieldName: 'itemName',
      label: '材料',
      component: 'Input',
      componentProps: {
        disabled: true,
      },
    },
    {
      fieldName: 'oldQuantity',
      label: '原消耗数量',
      component: 'Input',
      componentProps: {
        disabled: true,
      },
    },
    {
      fieldName: 'quantity',
      label: '更正后数量',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 1,
        placeholder: '更正后的绝对消耗数量，0 表示取消该行',
      },
      rules: z.number({ message: '请输入更正后数量' }).min(0, '数量不能为负'),
    },
    {
      fieldName: 'batchItemId',
      label: '批次明细 ID',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 1,
        precision: 0,
        placeholder: '可选，留空按 FIFO 扣减',
      },
    },
    {
      fieldName: 'reason',
      label: '更正原因',
      component: 'Textarea',
      componentProps: {
        rows: 3,
        placeholder: '必填，将写入单据事件',
      },
      rules: 'required',
    },
  ],
  showDefaultActions: false,
});

/** 打开消耗更正弹窗 */
function handleCorrectConsumption(
  consumption: ErpConstructionOwnerFinanceApi.MeasurementConsumption,
) {
  correctModalApi.setData(consumption).open();
}

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: [
      { type: 'expand', width: 50, slots: { content: 'expand_content' } },
      { type: 'seq', title: '序号', width: 60 },
      {
        field: 'workCategory',
        title: '分类',
        width: 120,
        slots: { default: 'workCategory' },
      },
      { field: 'sourceDocNo', title: '来源单号', minWidth: 150 },
      { field: 'itemCode', title: '编码', minWidth: 120 },
      { field: 'itemName', title: '名称', minWidth: 180 },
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
        formatter: ({ cellValue }) =>
          cellValue === null || cellValue === undefined
            ? '—'
            : formatMoney(cellValue),
      },
      {
        field: 'approvedQuantity',
        title: '审定数量',
        minWidth: 110,
        align: 'right',
        slots: { default: 'approvedQuantity' },
      },
      {
        field: 'approvedUnitPrice',
        title: '审定单价',
        minWidth: 110,
        align: 'right',
        slots: { default: 'approvedUnitPrice' },
      },
      {
        field: 'declaredAmount',
        title: '申报金额',
        minWidth: 120,
        align: 'right',
        formatter: ({ cellValue }) => formatMoney(cellValue),
      },
      {
        field: 'approvedAmount',
        title: '审定金额',
        minWidth: 120,
        align: 'right',
        slots: { default: 'approvedAmount' },
      },
      { field: 'remark', title: '备注', minWidth: 150 },
    ] as VxeTableGridOptions<ErpConstructionOwnerFinanceApi.MeasurementItem>['columns'],
    data: [],
    minHeight: 220,
    border: true,
    expandConfig: {
      expandAll: false,
    },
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
  } as VxeTableGridOptions<ErpConstructionOwnerFinanceApi.MeasurementItem>,
});

async function loadDetail(id: number) {
  measurement.value = await getMeasurement(id);
  await nextTick();
  if (gridApi.grid) {
    await gridApi.grid.reloadData(measurement.value.items ?? []);
  }
}

const [Modal, modalApi] = useVbenModal({
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      measurement.value = undefined;
      correctingConsumption.value = undefined;
      return;
    }
    const data =
      modalApi.getData() as ErpConstructionOwnerFinanceApi.Measurement;
    if (!data?.id) {
      return;
    }
    modalApi.lock();
    try {
      await loadDetail(data.id);
    } finally {
      modalApi.unlock();
    }
  },
});

// 嵌套弹窗须在主 Modal 之后声明，避免抢占 connectedComponent 注入的外部 modalApi
const [CorrectModal, correctModalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await correctFormApi.validate();
    if (!valid || !correctingConsumption.value?.id) {
      return;
    }
    const measurementId = measurement.value?.id;
    const values = await correctFormApi.getValues();
    correctModalApi.lock();
    try {
      await correctMeasurementConsumption({
        consumptionId: correctingConsumption.value.id,
        quantity: Number(values.quantity),
        reason: values.reason,
        batchItemId:
          values.batchItemId === null || values.batchItemId === undefined
            ? undefined
            : Number(values.batchItemId),
      });
      await correctModalApi.close();
      if (measurementId) {
        await loadDetail(measurementId);
      }
      message.success('消耗更正成功，已生成 104 更正流水');
    } finally {
      correctModalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      correctingConsumption.value = undefined;
      return;
    }
    const data =
      correctModalApi.getData() as ErpConstructionOwnerFinanceApi.MeasurementConsumption;
    correctingConsumption.value = data;
    await correctFormApi.reset();
    await correctFormApi.setValues({
      itemName: `${data.itemCode ?? ''} ${data.itemName ?? ''}`.trim(),
      oldQuantity: String(data.quantity ?? ''),
      quantity: Number(data.quantity ?? 0),
      batchItemId: undefined,
      reason: '',
    });
  },
});
</script>

<template>
  <Modal
    :title="measurement ? `计量单详情 - ${measurement.no}` : '计量单详情'"
    class="w-4/5"
    :show-cancel-button="false"
    :show-confirm-button="false"
  >
    <template v-if="measurement">
      <DocFlowTimeline
        :doc-id="measurement.id"
        doc-type="MEASUREMENT"
        @navigate="modalApi.close()"
      />
      <Descriptions :column="3" bordered size="small" class="mb-4">
        <Descriptions.Item label="计量单号">
          {{ measurement.no }}
        </Descriptions.Item>
        <Descriptions.Item label="项目">
          {{ measurement.projectName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="合同">
          {{ measurement.contractName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="期间">
          {{ measurement.periodYm }}
        </Descriptions.Item>
        <Descriptions.Item label="计量日期">
          {{ toDateString(measurement.measureDate) || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="状态">
          <DictTag
            :type="ERP_OWNER_DICT.MEASUREMENT_STATUS"
            :value="measurement.status"
          />
        </Descriptions.Item>
        <Descriptions.Item label="申报金额">
          {{ formatMoney(measurement.declaredAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="审定金额">
          {{ formatMoney(measurement.approvedAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="当月质保金率">
          {{ formatPercent(measurement.monthlyRetentionRate) }}
        </Descriptions.Item>
        <Descriptions.Item label="扣预付款">
          {{ formatMoney(measurement.deductAdvanceAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="扣甲供材">
          {{ formatMoney(measurement.deductMaterialAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="扣质保金">
          {{ formatMoney(measurement.deductRetentionAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="扣罚款">
          {{ formatMoney(measurement.deductPenaltyAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="其他扣款">
          {{ formatMoney(measurement.deductOtherAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="扣款合计">
          {{ formatMoney(measurement.deductionAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="净额">
          {{ formatMoney(measurement.netAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="应收编号">
          {{ measurement.receivableId || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="审定意见" :span="2">
          {{ measurement.approveRemark || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="备注" :span="3">
          {{ measurement.remark || '-' }}
        </Descriptions.Item>
      </Descriptions>

      <div
        v-if="canMaintainConsumption"
        class="mb-2 flex items-center justify-end gap-2"
      >
        <span class="text-xs text-gray-500">
          草稿/已申报状态可维护材料消耗，审定后仅能逐行更正。
        </span>
        <Button type="primary" @click="handleMaintainConsumption">
          材料消耗维护
        </Button>
      </div>
      <Grid table-title="计量明细">
        <template #expand_content="{ row }">
          <div class="mx-4 my-2">
            <div
              v-if="!row.consumptions || row.consumptions.length === 0"
              class="text-sm text-gray-500"
            >
              暂无材料消耗
            </div>
            <Table
              v-else
              :columns="consumptionColumns"
              :data-source="row.consumptions"
              :pagination="false"
              bordered
              row-key="id"
              size="small"
            >
              <template #bodyCell="{ column, record }">
                <template v-if="column.key === 'ownerType'">
                  {{ OWNER_TYPE_LABELS[record.ownerType] || record.ownerType }}
                </template>
                <template v-else-if="column.key === 'status'">
                  {{ CONSUMPTION_STATUS_LABELS[record.status] || '-' }}
                </template>
                <template v-else-if="column.key === 'actions'">
                  <TableAction
                    v-if="canCorrectConsumption(record)"
                    :actions="[
                      {
                        label: '更正消耗',
                        type: 'link',
                        auth: ['erp:measurement:update-consumption'],
                        onClick: handleCorrectConsumption.bind(null, record),
                      },
                    ]"
                  />
                  <span v-else>-</span>
                </template>
              </template>
            </Table>
          </div>
        </template>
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
          <span :class="Number(row.declaredQuantity) < 0 ? 'text-red-500' : ''">
            {{ formatMoney(row.declaredQuantity) }}
          </span>
        </template>
        <template #approvedQuantity="{ row }">
          <span :class="Number(row.approvedQuantity) < 0 ? 'text-red-500' : ''">
            {{ formatMoney(row.approvedQuantity) }}
          </span>
        </template>
        <template #approvedUnitPrice="{ row }">
          <span>
            {{
              row.approvedUnitPrice === null ||
              row.approvedUnitPrice === undefined
                ? '—'
                : formatMoney(row.approvedUnitPrice)
            }}
          </span>
        </template>
        <template #approvedAmount="{ row }">
          <span :class="getAmountClass(row.approvedAmount)">
            {{ formatMoney(row.approvedAmount) }}
          </span>
        </template>
      </Grid>

      <ConsumptionModal @success="handleConsumptionSuccess" />

      <CorrectModal title="材料消耗更正（管理员）" class="w-1/2">
        <div class="text-warning mx-4 mb-3 text-sm">
          仅更正已审定计量填错的消耗数量，生成 104
          更正流水，不改计量金额/应收；更正后该计量单不允许退回。
        </div>
        <CorrectForm class="mx-4" />
      </CorrectModal>
    </template>
  </Modal>
</template>
