<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { computed, nextTick, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Button, Input, InputNumber, message, Select } from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenForm } from '#/adapter/form';
import { TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  createMeasurement,
  getBoqItemListByContract,
  getMeasurement,
  updateMeasurement,
} from '#/api/erp/construction/owner-finance';
import { $t } from '#/locales';

import { formatMoney, toDateString } from '../../owner-constants';
import { useMeasurementFormSchema } from '../data';

interface MeasurementFormData {
  id?: number;
}

interface MeasurementRow
  extends ErpConstructionOwnerFinanceApi.MeasurementItem {
  _rowKey: number;
  remainingQuantity?: number;
}

const emit = defineEmits(['success']);
const measurement = ref<ErpConstructionOwnerFinanceApi.Measurement>();
const initializing = ref(false);
const rows = ref<MeasurementRow[]>([]);
const boqOptions = ref<ErpConstructionOwnerFinanceApi.BoqItemSimple[]>([]);
const boqToAdd = ref<number>();
let rowKeySeed = 0;

const boqSelectOptions = computed(() =>
  boqOptions.value.map((item) => ({
    label: `${item.itemCode ?? ''} ${item.itemName ?? ''}`.trim(),
    value: item.id as number,
  })),
);

const getTitle = computed(() => {
  return measurement.value?.id
    ? $t('ui.actionTitle.edit', ['月度计量'])
    : $t('ui.actionTitle.create', ['月度计量']);
});

const getItemColumns = (): VxeTableGridOptions<MeasurementRow>['columns'] => [
  { type: 'seq', title: '序号', width: 60, fixed: 'left' },
  { field: 'itemCode', title: '清单编码', minWidth: 130 },
  { field: 'itemName', title: '清单名称', minWidth: 180 },
  { field: 'unit', title: '单位', minWidth: 70 },
  {
    field: 'remainingQuantity',
    title: '剩余数量',
    minWidth: 100,
    align: 'right',
    formatter: ({ cellValue }) =>
      cellValue === undefined || cellValue === null ? '-' : cellValue,
  },
  {
    field: 'unitPrice',
    title: '单价',
    minWidth: 100,
    align: 'right',
    formatter: ({ cellValue }) => formatMoney(cellValue),
  },
  {
    field: 'declaredQuantity',
    title: '申报数量',
    minWidth: 130,
    slots: { default: 'declaredQuantity' },
  },
  {
    field: 'declaredAmount',
    title: '申报金额',
    minWidth: 120,
    align: 'right',
    slots: { default: 'declaredAmount' },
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
  {
    field: 'remark',
    title: '备注',
    minWidth: 150,
    slots: { default: 'remark' },
  },
  {
    title: '操作',
    width: 70,
    fixed: 'right',
    slots: { default: 'actions' },
  },
];

const [ItemGrid, itemGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: getItemColumns(),
    data: [],
    minHeight: 240,
    border: true,
    rowConfig: {
      keyField: '_rowKey',
      isHover: true,
    },
    pagerConfig: {
      enabled: false,
    },
    toolbarConfig: {
      enabled: false,
    },
  } as VxeTableGridOptions<MeasurementRow>,
});

async function syncGrid() {
  await nextTick();
  if (itemGridApi.grid) {
    await itemGridApi.grid.reloadData(rows.value);
  }
}

async function loadBoqOptions(contractId?: number) {
  if (!contractId) {
    boqOptions.value = [];
    return;
  }
  boqOptions.value = await getBoqItemListByContract(contractId, {
    onlyLeaf: true,
    status: 0,
  });
}

function getRemainingQuantity(boqItemId?: number) {
  const option = boqOptions.value.find((item) => item.id === boqItemId);
  if (!option) {
    return undefined;
  }
  return Math.max(
    Number(option.quantity ?? 0) - Number(option.measuredQuantity ?? 0),
    0,
  );
}

async function handleAddRow() {
  if (!boqToAdd.value) {
    message.warning('请先选择 BOQ 清单项');
    return;
  }
  if (rows.value.some((row) => row.boqItemId === boqToAdd.value)) {
    message.warning('该清单项已在明细中');
    return;
  }
  const option = boqOptions.value.find((item) => item.id === boqToAdd.value);
  if (!option) {
    return;
  }
  rows.value.push({
    _rowKey: ++rowKeySeed,
    boqItemId: option.id as number,
    itemCode: option.itemCode,
    itemName: option.itemName,
    unit: option.unit,
    unitPrice: Number(option.unitPrice ?? 0),
    declaredQuantity: 0,
    approvedQuantity: undefined,
    remainingQuantity: getRemainingQuantity(option.id),
    remark: undefined,
  });
  boqToAdd.value = undefined;
  await syncGrid();
}

async function handleDeleteRow(row: MeasurementRow) {
  const index = rows.value.findIndex((item) => item._rowKey === row._rowKey);
  if (index !== -1) {
    rows.value.splice(index, 1);
  }
  await syncGrid();
}

function validateRows() {
  if (rows.value.length === 0) {
    throw new Error('请添加计量明细');
  }
  let totalDeclared = 0;
  rows.value.forEach((row, index) => {
    const prefix = `第 ${index + 1} 行：`;
    const declared = Number(row.declaredQuantity ?? 0);
    if (!Number.isFinite(declared) || declared < 0) {
      throw new Error(`${prefix}申报数量必须大于等于 0`);
    }
    if (
      row.remainingQuantity !== undefined &&
      declared > row.remainingQuantity + 1e-6
    ) {
      throw new Error(`${prefix}申报数量超过剩余数量 ${row.remainingQuantity}`);
    }
    if (row.approvedQuantity !== undefined && row.approvedQuantity !== null) {
      const approved = Number(row.approvedQuantity);
      if (!Number.isFinite(approved) || approved < 0) {
        throw new Error(`${prefix}审定数量必须大于等于 0`);
      }
      if (approved > declared + 1e-6) {
        throw new Error(`${prefix}审定数量不能超过申报数量`);
      }
    }
    totalDeclared += declared;
  });
  if (totalDeclared <= 0) {
    throw new Error('申报总数量必须大于 0');
  }
}

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 100,
  },
  wrapperClass: 'grid-cols-2',
  layout: 'horizontal',
  schema: useMeasurementFormSchema(),
  showDefaultActions: false,
  handleValuesChange: (values, changedFields) => {
    if (initializing.value) {
      return;
    }
    if (changedFields.includes('projectId')) {
      formApi.setValues({ contractId: undefined });
      rows.value = [];
      boqOptions.value = [];
      boqToAdd.value = undefined;
      void syncGrid();
    }
    if (changedFields.includes('contractId')) {
      rows.value = [];
      boqToAdd.value = undefined;
      void loadBoqOptions(values.contractId).then(syncGrid);
    }
  },
});

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    try {
      validateRows();
    } catch (error: any) {
      message.error(error.message || '计量明细校验失败');
      return;
    }
    modalApi.lock();
    try {
      const values = await formApi.getValues();
      const data: ErpConstructionOwnerFinanceApi.MeasurementSaveReq = {
        projectId: values.projectId,
        contractId: values.contractId,
        periodYm: values.periodYm,
        measureDate: values.measureDate,
        remark: values.remark,
        items: rows.value.map((row) => ({
          boqItemId: row.boqItemId,
          declaredQuantity: Number(row.declaredQuantity ?? 0),
          approvedQuantity:
            row.approvedQuantity === undefined || row.approvedQuantity === null
              ? undefined
              : Number(row.approvedQuantity),
          remark: row.remark,
        })),
      };
      if (measurement.value?.id) {
        data.id = measurement.value.id;
        await updateMeasurement(data);
      } else {
        await createMeasurement(data);
      }
      await modalApi.close();
      emit('success');
      message.success($t('ui.actionMessage.operationSuccess'));
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      measurement.value = undefined;
      rows.value = [];
      boqOptions.value = [];
      boqToAdd.value = undefined;
      return;
    }
    const data = (modalApi.getData() as MeasurementFormData) ?? {};
    if (!data.id) {
      measurement.value = undefined;
      initializing.value = true;
      try {
        await formApi.reset();
        await formApi.setValues({
          periodYm: dayjs().format('YYYY-MM'),
          measureDate: dayjs().format('YYYY-MM-DD'),
        });
      } finally {
        initializing.value = false;
      }
      rows.value = [];
      boqOptions.value = [];
      boqToAdd.value = undefined;
      await syncGrid();
      return;
    }
    modalApi.lock();
    try {
      measurement.value = await getMeasurement(data.id);
      initializing.value = true;
      await formApi.reset();
      await formApi.setValues({
        id: measurement.value.id,
        projectId: measurement.value.projectId,
        contractId: measurement.value.contractId,
        periodYm: measurement.value.periodYm,
        measureDate: toDateString(measurement.value.measureDate),
        remark: measurement.value.remark,
      });
      initializing.value = false;
      await loadBoqOptions(measurement.value.contractId);
      rows.value = (measurement.value.items ?? []).map((item) => ({
        ...item,
        _rowKey: ++rowKeySeed,
        remainingQuantity: getRemainingQuantity(item.boqItemId),
      }));
      boqToAdd.value = undefined;
      await syncGrid();
    } finally {
      initializing.value = false;
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal :title="getTitle" class="w-4/5">
    <Form class="mx-3">
      <template #items>
        <div class="mb-3 flex items-center gap-2">
          <Select
            v-model:value="boqToAdd"
            :options="boqSelectOptions"
            :disabled="!boqOptions.length"
            show-search
            allow-clear
            class="w-96"
            :placeholder="
              boqOptions.length ? '请选择 BOQ 清单项' : '请先选择项目与合同'
            "
          />
          <Button type="primary" :disabled="!boqToAdd" @click="handleAddRow">
            添加清单行
          </Button>
        </div>
        <ItemGrid class="w-full">
          <template #declaredQuantity="{ row }">
            <InputNumber
              v-model:value="row.declaredQuantity"
              :min="0"
              :precision="4"
              :step="0.0001"
              class="w-full"
              placeholder="申报数量"
            />
          </template>
          <template #declaredAmount="{ row }">
            {{
              formatMoney(
                Number(row.declaredQuantity ?? 0) * Number(row.unitPrice ?? 0),
              )
            }}
          </template>
          <template #approvedQuantity="{ row }">
            <InputNumber
              v-model:value="row.approvedQuantity"
              :min="0"
              :max="Number(row.declaredQuantity ?? 0)"
              :precision="4"
              :step="0.0001"
              class="w-full"
              placeholder="审定时必填"
            />
          </template>
          <template #approvedAmount="{ row }">
            {{
              formatMoney(
                Number(row.approvedQuantity ?? 0) * Number(row.unitPrice ?? 0),
              )
            }}
          </template>
          <template #remark="{ row }">
            <Input
              v-model:value="row.remark"
              class="w-full"
              placeholder="备注"
            />
          </template>
          <template #actions="{ row }">
            <TableAction
              :actions="[
                {
                  label: '删除',
                  type: 'link',
                  danger: true,
                  popConfirm: {
                    title: '确认删除该计量明细吗？',
                    confirm: handleDeleteRow.bind(null, row),
                  },
                },
              ]"
            />
          </template>
        </ItemGrid>
      </template>
    </Form>
  </Modal>
</template>
