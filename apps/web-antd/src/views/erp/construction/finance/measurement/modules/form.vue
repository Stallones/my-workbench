<script lang="ts" setup>
import type {
  EngineeringQuotaSimple,
  MeasurementImportedRow,
  MeasurementManualRow,
  MeasurementSourceDoc,
} from '../data';

import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionEngineeringApi } from '#/api/erp/construction/engineering';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { computed, nextTick, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Button, message, Tabs } from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenForm } from '#/adapter/form';
import { TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  getEngChangeOrderUnmeasuredList,
  getEngQuotaSimpleList,
  getEngReworkUnmeasuredOwnerList,
} from '#/api/erp/construction/engineering';
import {
  createMeasurement,
  getBoqItemListByContract,
  getMeasurement,
  updateMeasurement,
} from '#/api/erp/construction/owner-finance';
import { $t } from '#/locales';

import { formatMoney, toDateString } from '../../owner-constants';
import {
  flattenSourceDocRows,
  getPricingSourceLabel,
  groupMeasurementItemsAsSourceDocs,
  MEASUREMENT_WORK_CATEGORY_LABELS,
  nextManualRowKey,
  useMeasurementFormSchema,
} from '../data';
import ManualItemTable from './manual-item-table.vue';

interface MeasurementFormData {
  id?: number;
}

interface CategorySubtotal {
  key: ErpConstructionOwnerFinanceApi.MeasurementWorkCategory;
  label: string;
  declaredAmount: number;
}

type PickerMode = 'CHANGE_ORDER' | 'REWORK';

type EngineeringUnmeasuredDoc =
  | ErpConstructionEngineeringApi.ChangeOrder
  | ErpConstructionEngineeringApi.Rework;

const emit = defineEmits(['success']);
const measurement = ref<ErpConstructionOwnerFinanceApi.Measurement>();
const initializing = ref(false);
const newInstallRows = ref<MeasurementManualRow[]>([]);
const demolitionRows = ref<MeasurementManualRow[]>([]);
const boqOptions = ref<ErpConstructionOwnerFinanceApi.BoqItemSimple[]>([]);
const quotaOptions = ref<EngineeringQuotaSimple[]>([]);
const currentProjectId = ref<number>();
const currentContractId = ref<number>();
const changeDocs = ref<MeasurementSourceDoc[]>([]);
const reworkDocs = ref<MeasurementSourceDoc[]>([]);
const activeTab =
  ref<ErpConstructionOwnerFinanceApi.MeasurementWorkCategory>('NEW_INSTALL');
const newInstallTableRef = ref<InstanceType<typeof ManualItemTable>>();
const demolitionTableRef = ref<InstanceType<typeof ManualItemTable>>();
const pickerMode = ref<PickerMode>('CHANGE_ORDER');
const pickerDocs = ref<MeasurementSourceDoc[]>([]);

const getTitle = computed(() => {
  return measurement.value?.id
    ? $t('ui.actionTitle.edit', ['月度计量'])
    : $t('ui.actionTitle.create', ['月度计量']);
});

function getErrorMessage(error: unknown, fallback = '操作失败') {
  return error instanceof Error ? error.message : fallback;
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

/** BOQ 剩余可计量合同量 */
function getRemainingQuantity(boqItemId?: number) {
  const option = boqOptions.value.find((item) => item.id === boqItemId);
  if (!option) {
    return undefined;
  }
  if (
    option.remainingQuantity !== undefined &&
    option.remainingQuantity !== null
  ) {
    return Number(option.remainingQuantity);
  }
  return Math.max(
    Number(option.quantity ?? 0) - Number(option.measuredQuantity ?? 0),
    0,
  );
}

/** 手动明细行金额 = 申报数量 × 单价快照 */
function sumManualAmount(rows: MeasurementManualRow[]) {
  return rows.reduce(
    (total, row) =>
      total + Number(row.declaredQuantity ?? 0) * Number(row.unitPrice ?? 0),
    0,
  );
}

const changeRows = computed(() =>
  flattenSourceDocRows(changeDocs.value, 'CHANGE_ORDER'),
);
const reworkRows = computed(() =>
  flattenSourceDocRows(reworkDocs.value, 'REWORK'),
);
const changeTotal = computed(() =>
  changeRows.value.reduce((total, row) => total + row.amount, 0),
);
const reworkTotal = computed(() =>
  reworkRows.value.reduce((total, row) => total + row.amount, 0),
);

/** 四类申报小计 + 本月申报合计 */
const categorySubtotals = computed<CategorySubtotal[]>(() => [
  {
    key: 'NEW_INSTALL',
    label: MEASUREMENT_WORK_CATEGORY_LABELS.NEW_INSTALL,
    declaredAmount: sumManualAmount(newInstallRows.value),
  },
  {
    key: 'DEMOLITION',
    label: MEASUREMENT_WORK_CATEGORY_LABELS.DEMOLITION,
    declaredAmount: sumManualAmount(demolitionRows.value),
  },
  {
    key: 'CHANGE_VISA',
    label: MEASUREMENT_WORK_CATEGORY_LABELS.CHANGE_VISA,
    declaredAmount: changeTotal.value,
  },
  {
    key: 'REWORK',
    label: MEASUREMENT_WORK_CATEGORY_LABELS.REWORK,
    declaredAmount: reworkTotal.value,
  },
]);
const declaredTotal = computed(() =>
  categorySubtotals.value.reduce(
    (total, item) => total + item.declaredAmount,
    0,
  ),
);

/** 已导入来源单行（只读表格列） */
function getImportedColumns(): VxeTableGridOptions<MeasurementImportedRow>['columns'] {
  return [
    { type: 'seq', title: '序号', width: 60 },
    { field: 'sourceDocNo', title: '来源单号', minWidth: 160 },
    {
      field: 'pricingSource',
      title: '计价来源',
      width: 110,
      formatter: ({ cellValue }) => getPricingSourceLabel(cellValue),
    },
    { field: 'itemCode', title: '编码', minWidth: 130 },
    { field: 'itemName', title: '名称', minWidth: 180 },
    { field: 'spec', title: '规格型号', minWidth: 110 },
    { field: 'material', title: '材质', minWidth: 100 },
    { field: 'unit', title: '单位', width: 80 },
    {
      field: 'quantity',
      title: '数量（带方向）',
      minWidth: 120,
      align: 'right',
      slots: { default: 'quantity' },
    },
    {
      field: 'unitPrice',
      title: '单价',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'amount',
      title: '金额（带符号）',
      minWidth: 130,
      align: 'right',
      slots: { default: 'amount' },
    },
    {
      title: '操作',
      width: 110,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

const [ChangeDocGrid, changeDocGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: getImportedColumns(),
    data: [],
    minHeight: 200,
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
  } as VxeTableGridOptions<MeasurementImportedRow>,
});

const [ReworkDocGrid, reworkDocGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: getImportedColumns(),
    data: [],
    minHeight: 200,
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
  } as VxeTableGridOptions<MeasurementImportedRow>,
});

async function syncDocGrids() {
  await nextTick();
  if (changeDocGridApi.grid) {
    await changeDocGridApi.grid.reloadData(changeRows.value);
  }
  if (reworkDocGridApi.grid) {
    await reworkDocGridApi.grid.reloadData(reworkRows.value);
  }
}

/** 来源主单唯一键（与 flattenSourceDocRows 保持一致） */
function getDocKey(
  sourceDocType: ErpConstructionOwnerFinanceApi.MeasurementSourceDocType,
  doc: MeasurementSourceDoc,
) {
  return `${sourceDocType}-${doc.id ?? doc.no ?? ''}`;
}

const [PickerGrid, pickerGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: [
      { type: 'checkbox', width: 44, fixed: 'left' },
      { field: 'no', title: '单号', minWidth: 170 },
      { field: 'title', title: '标题', minWidth: 220 },
      { field: 'periodYm', title: '归属期间', width: 100 },
      {
        field: 'totalAmount',
        title: '来源单净额',
        minWidth: 130,
        align: 'right',
        slots: { default: 'totalAmount' },
      },
    ] as VxeTableGridOptions<MeasurementSourceDoc>['columns'],
    data: [],
    minHeight: 320,
    border: true,
    rowConfig: {
      keyField: 'id',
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
  } as VxeTableGridOptions<MeasurementSourceDoc>,
});

const [PickerModal, pickerModalApi] = useVbenModal({
  onConfirm: handleImportDocs,
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      pickerDocs.value = [];
      return;
    }
    await nextTick();
    if (pickerGridApi.grid) {
      await pickerGridApi.grid.reloadData(pickerDocs.value);
      await pickerGridApi.grid.clearCheckboxRow();
    }
  },
});

function toPricingSource(value?: string) {
  if (value === 'BOQ' || value === 'QUOTA') {
    return value as ErpConstructionOwnerFinanceApi.MeasurementPricingSource;
  }
  return undefined;
}

/** 待计量来源单 -> 表单只读单据 */
function toSourceDoc(doc: EngineeringUnmeasuredDoc): MeasurementSourceDoc {
  return {
    id: doc.id,
    no: doc.no,
    title: doc.title,
    periodYm: doc.periodYm,
    totalAmount: Number(doc.totalAmount ?? 0),
    items: (doc.items ?? []).map((item) => ({
      id: item.id,
      direction: 'direction' in item ? item.direction : 1,
      pricingSource: toPricingSource(item.pricingSource),
      itemCode: item.itemCode,
      itemName: item.itemName,
      spec: item.spec,
      material: item.material,
      unit: item.unit,
      quantity: item.quantity,
      unitPrice: item.unitPrice,
      amount: item.amount,
      remark: item.remark,
    })),
  };
}

/** 打开待计量单据导入弹窗 */
async function handleOpenPicker(mode: PickerMode) {
  const contractId = currentContractId.value;
  const projectId = currentProjectId.value;
  if (!projectId || !contractId) {
    message.warning('请先选择项目与合同');
    return;
  }
  pickerMode.value = mode;
  const existingDocs =
    mode === 'CHANGE_ORDER' ? changeDocs.value : reworkDocs.value;
  const existingIds = new Set(
    existingDocs
      .map((doc) => doc.id)
      .filter((id): id is number => id !== undefined),
  );
  const params = { contractId, projectId };
  try {
    const list =
      mode === 'CHANGE_ORDER'
        ? await getEngChangeOrderUnmeasuredList(params)
        : await getEngReworkUnmeasuredOwnerList(params);
    pickerDocs.value = (list ?? [])
      .filter(
        (doc) =>
          doc.id !== undefined &&
          !existingIds.has(doc.id) &&
          (doc.items?.length ?? 0) > 0,
      )
      .map((doc) => toSourceDoc(doc));
  } catch (error) {
    message.error(getErrorMessage(error, '加载待计量单据失败'));
    return;
  }
  if (pickerDocs.value.length === 0) {
    message.info('暂无可导入的待计量单据');
    return;
  }
  await pickerModalApi.open();
}

/** 确认导入整单（含全部正负明细） */
async function handleImportDocs() {
  const selected = (pickerGridApi.grid?.getCheckboxRecords?.() ??
    []) as MeasurementSourceDoc[];
  if (selected.length === 0) {
    message.warning('请勾选要导入的来源单据');
    return;
  }
  if (pickerMode.value === 'CHANGE_ORDER') {
    changeDocs.value = [...changeDocs.value, ...selected];
  } else {
    reworkDocs.value = [...reworkDocs.value, ...selected];
  }
  await syncDocGrids();
  await pickerModalApi.close();
  message.success(
    `已导入 ${selected.length} 张${
      pickerMode.value === 'CHANGE_ORDER' ? '变更签证单' : '甲方返工单'
    }`,
  );
}

/** 整单移除来源单 */
async function handleRemoveDoc(row: MeasurementImportedRow) {
  if (row.sourceDocType === 'CHANGE_ORDER') {
    changeDocs.value = changeDocs.value.filter(
      (doc) => getDocKey('CHANGE_ORDER', doc) !== row.orderKey,
    );
  } else {
    reworkDocs.value = reworkDocs.value.filter(
      (doc) => getDocKey('REWORK', doc) !== row.orderKey,
    );
  }
  await syncDocGrids();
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

/** 定额清单按项目 + 合同加载（含历史通用定额），加载失败时保留清单价录入能力 */
async function loadQuotaOptions(projectId?: number, contractId?: number) {
  if (!projectId || !contractId) {
    quotaOptions.value = [];
    return;
  }
  try {
    const list = await getEngQuotaSimpleList({ projectId, contractId });
    quotaOptions.value = (list ?? []).map((item) => ({
      id: item.id,
      code: item.code,
      name: item.name,
      category: item.category,
      spec: item.spec,
      material: item.material,
      unit: item.unit,
      unitPrice: item.unitPrice,
    }));
  } catch {
    quotaOptions.value = [];
  }
}

/** 编辑回填：后端明细 -> 手动行 */
function toManualRow(
  item: ErpConstructionOwnerFinanceApi.MeasurementItem,
  workCategory: 'DEMOLITION' | 'NEW_INSTALL',
): MeasurementManualRow {
  return {
    _rowKey: nextManualRowKey(),
    workCategory,
    pricingSource: item.pricingSource === 'QUOTA' ? 'QUOTA' : 'BOQ',
    boqItemId: item.boqItemId,
    quotaId: item.quotaId,
    itemCode: item.itemCode ?? item.quotaCode,
    itemName: item.itemName,
    spec: item.spec,
    material: item.material,
    unit: item.unit,
    unitPrice: Number(item.unitPrice ?? 0),
    declaredQuantity: Number(item.declaredQuantity ?? 0),
    remainingQuantity: getRemainingQuantity(item.boqItemId),
    consumptions: (item.consumptions ?? []).map((consumption) => ({
      boqItemId: consumption.boqItemId,
      ownerType: consumption.ownerType ?? 'B',
      warehouseId: consumption.warehouseId,
      quantity: Number(consumption.quantity ?? 0),
      itemCode: consumption.itemCode,
      itemName: consumption.itemName,
      unit: consumption.unit,
      remark: consumption.remark,
    })),
    remark: item.remark,
  };
}

function validateManualTable(
  tableRef: InstanceType<typeof ManualItemTable> | undefined,
  label: string,
) {
  try {
    tableRef?.validate();
  } catch (error) {
    throw new Error(`${label}：${getErrorMessage(error)}`, { cause: error });
  }
}

function validateRows() {
  validateManualTable(newInstallTableRef.value, '装新清单工件');
  validateManualTable(demolitionTableRef.value, '旧件拆除');
  const itemCount =
    newInstallRows.value.length +
    demolitionRows.value.length +
    changeRows.value.length +
    reworkRows.value.length;
  if (itemCount === 0) {
    throw new Error('请至少添加一条计量明细或导入一张来源单据');
  }
  if (declaredTotal.value <= 0) {
    throw new Error('本月申报合计必须大于 0');
  }
}

/** 组装保存请求：手动行 + 整单导入来源单编号 */
function buildSaveReq(
  values: Record<string, any>,
): ErpConstructionOwnerFinanceApi.MeasurementSaveReq {
  const manualItems = [
    ...(newInstallTableRef.value?.getSaveItems() ?? []),
    ...(demolitionTableRef.value?.getSaveItems() ?? []),
  ];
  return {
    projectId: values.projectId,
    contractId: values.contractId,
    periodYm: values.periodYm,
    measureDate: values.measureDate,
    remark: values.remark,
    changeOrderIds: changeDocs.value
      .map((doc) => doc.id)
      .filter((id): id is number => id !== undefined),
    reworkIds: reworkDocs.value
      .map((doc) => doc.id)
      .filter((id): id is number => id !== undefined),
    items: manualItems,
  };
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
      currentProjectId.value = values.projectId;
      currentContractId.value = undefined;
      newInstallRows.value = [];
      demolitionRows.value = [];
      changeDocs.value = [];
      reworkDocs.value = [];
      boqOptions.value = [];
      quotaOptions.value = [];
      void syncDocGrids();
    }
    if (changedFields.includes('contractId')) {
      currentContractId.value = values.contractId;
      newInstallRows.value = [];
      demolitionRows.value = [];
      changeDocs.value = [];
      reworkDocs.value = [];
      void syncDocGrids();
      void loadBoqOptions(values.contractId);
      void loadQuotaOptions(currentProjectId.value, values.contractId);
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
    } catch (error) {
      message.error(getErrorMessage(error, '计量明细校验失败'));
      return;
    }
    modalApi.lock();
    try {
      const values = await formApi.getValues();
      const data = buildSaveReq(values);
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
      newInstallRows.value = [];
      demolitionRows.value = [];
      boqOptions.value = [];
      quotaOptions.value = [];
      changeDocs.value = [];
      reworkDocs.value = [];
      currentProjectId.value = undefined;
      currentContractId.value = undefined;
      activeTab.value = 'NEW_INSTALL';
      pickerDocs.value = [];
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
      newInstallRows.value = [];
      demolitionRows.value = [];
      boqOptions.value = [];
      changeDocs.value = [];
      reworkDocs.value = [];
      currentProjectId.value = undefined;
      currentContractId.value = undefined;
      activeTab.value = 'NEW_INSTALL';
      await Promise.all([loadQuotaOptions(), syncDocGrids()]);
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
      currentProjectId.value = measurement.value.projectId;
      currentContractId.value = measurement.value.contractId;
      await Promise.all([
        loadBoqOptions(measurement.value.contractId),
        loadQuotaOptions(
          measurement.value.projectId,
          measurement.value.contractId,
        ),
      ]);
      const items = measurement.value.items ?? [];
      const manualItems = items.filter((item) => !item.sourceDocType);
      newInstallRows.value = manualItems
        .filter(
          (item) => (item.workCategory ?? 'NEW_INSTALL') === 'NEW_INSTALL',
        )
        .map((item) => toManualRow(item, 'NEW_INSTALL'));
      demolitionRows.value = manualItems
        .filter((item) => item.workCategory === 'DEMOLITION')
        .map((item) => toManualRow(item, 'DEMOLITION'));
      changeDocs.value = groupMeasurementItemsAsSourceDocs(
        items.filter((item) => item.sourceDocType === 'CHANGE_ORDER'),
        'CHANGE_ORDER',
      );
      reworkDocs.value = groupMeasurementItemsAsSourceDocs(
        items.filter((item) => item.sourceDocType === 'REWORK'),
        'REWORK',
      );
      activeTab.value = 'NEW_INSTALL';
      await syncDocGrids();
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
        <Tabs v-model:active-key="activeTab">
          <Tabs.TabPane key="NEW_INSTALL" tab="装新清单工件" force-render>
            <ManualItemTable
              ref="newInstallTableRef"
              v-model:rows="newInstallRows"
              category="NEW_INSTALL"
              :boq-options="boqOptions"
              :quota-options="quotaOptions"
              :project-id="currentProjectId"
              :contract-id="currentContractId"
            />
          </Tabs.TabPane>
          <Tabs.TabPane key="DEMOLITION" tab="旧件拆除" force-render>
            <div class="mb-2 text-xs text-gray-500">
              旧件拆除可参照合同清单选价或选定额，不累计消耗、不占用主清单安装量。
            </div>
            <ManualItemTable
              ref="demolitionTableRef"
              v-model:rows="demolitionRows"
              category="DEMOLITION"
              :boq-options="boqOptions"
              :quota-options="quotaOptions"
              :project-id="currentProjectId"
              :contract-id="currentContractId"
            />
          </Tabs.TabPane>
          <Tabs.TabPane key="CHANGE_VISA" tab="签证变更" force-render>
            <div class="mb-2 flex flex-wrap items-center gap-2">
              <Button
                type="primary"
                :disabled="!currentContractId"
                @click="handleOpenPicker('CHANGE_ORDER')"
              >
                导入待计量变更单
              </Button>
              <span class="text-xs text-gray-500">
                整单导入已确认未计量的变更签证单，核减行以负数量和负金额红字展示。
              </span>
            </div>
            <ChangeDocGrid class="w-full">
              <template #quantity="{ row }">
                <span :class="row.quantity < 0 ? 'text-red-500' : ''">
                  {{ formatMoney(row.quantity) }}
                </span>
              </template>
              <template #amount="{ row }">
                <span :class="row.amount < 0 ? 'text-red-500' : ''">
                  {{ formatMoney(row.amount) }}
                </span>
              </template>
              <template #actions="{ row }">
                <TableAction
                  :actions="[
                    {
                      label: '移除整单',
                      type: 'link',
                      danger: true,
                      popConfirm: {
                        title: `确认移除来源单 ${
                          row.sourceDocNo || ''
                        } 的全部明细吗？`,
                        confirm: handleRemoveDoc.bind(null, row),
                      },
                    },
                  ]"
                />
              </template>
            </ChangeDocGrid>
          </Tabs.TabPane>
          <Tabs.TabPane key="REWORK" tab="返工计量" force-render>
            <div class="mb-2 flex flex-wrap items-center gap-2">
              <Button
                type="primary"
                :disabled="!currentContractId"
                @click="handleOpenPicker('REWORK')"
              >
                导入甲方返工单
              </Button>
              <span class="text-xs text-gray-500">
                仅责任在甲方的已确认返工单可整单导入计量。
              </span>
            </div>
            <ReworkDocGrid class="w-full">
              <template #quantity="{ row }">
                <span :class="row.quantity < 0 ? 'text-red-500' : ''">
                  {{ formatMoney(row.quantity) }}
                </span>
              </template>
              <template #amount="{ row }">
                <span :class="row.amount < 0 ? 'text-red-500' : ''">
                  {{ formatMoney(row.amount) }}
                </span>
              </template>
              <template #actions="{ row }">
                <TableAction
                  :actions="[
                    {
                      label: '移除整单',
                      type: 'link',
                      danger: true,
                      popConfirm: {
                        title: `确认移除来源单 ${
                          row.sourceDocNo || ''
                        } 的全部明细吗？`,
                        confirm: handleRemoveDoc.bind(null, row),
                      },
                    },
                  ]"
                />
              </template>
            </ReworkDocGrid>
          </Tabs.TabPane>
        </Tabs>
      </template>
    </Form>

    <div
      class="bg-card sticky bottom-0 z-10 mx-3 mt-3 flex flex-wrap items-center gap-x-6 gap-y-2 rounded border px-4 py-3 shadow-sm"
    >
      <span class="font-medium">本月总账</span>
      <div
        v-for="item in categorySubtotals"
        :key="item.key"
        class="flex items-baseline gap-2 text-sm"
      >
        <span class="text-gray-500">{{ item.label }}</span>
        <span :class="getAmountClass(item.declaredAmount)">
          {{ formatMoney(item.declaredAmount) }}
        </span>
      </div>
      <div class="ml-auto flex items-baseline gap-2">
        <span class="text-sm text-gray-500">本月拟转总预收（申报合计）</span>
        <span
          class="text-lg font-semibold"
          :class="getAmountClass(declaredTotal)"
        >
          {{ formatMoney(declaredTotal) }}
        </span>
      </div>
    </div>

    <PickerModal
      :title="
        pickerMode === 'CHANGE_ORDER'
          ? '导入待计量变更签证单'
          : '导入待计量甲方返工单'
      "
      class="w-3/4"
    >
      <div class="mx-3 mb-3 text-sm text-gray-500">
        按来源主单整单导入全部明细（含正负核减行）；保存后来源单锁定，移除后释放回待计量池。
      </div>
      <PickerGrid table-title="待计量单据">
        <template #totalAmount="{ row }">
          <span :class="getAmountClass(row.totalAmount)">
            {{ formatMoney(row.totalAmount) }}
          </span>
        </template>
      </PickerGrid>
    </PickerModal>
  </Modal>
</template>
