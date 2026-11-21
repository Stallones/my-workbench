<script lang="ts" setup>
import type { ChangeOrderItemRow } from '../data';

import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionEngineeringApi } from '#/api/erp/construction/engineering';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { computed, nextTick, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import {
  Alert,
  Button,
  Input,
  InputNumber,
  message,
  Select,
} from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenForm } from '#/adapter/form';
import { TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  createAndConfirmEngChangeOrder,
  createEngChangeOrder,
  getEngChangeOrder,
  getEngQuotaSimpleList,
  updateEngChangeOrder,
} from '#/api/erp/construction/engineering';
import { getBoqItemListByContract } from '#/api/erp/construction/owner-finance';
import { $t } from '#/locales';
import { toDateString } from '#/views/erp/construction/finance/owner-constants';

import Attachment from '../../modules/attachment.vue';
import {
  calcSignedLineAmount,
  DIRECTION_OPTIONS,
  formatSignedMoney,
  getAmountClass,
  getErrorMessage,
  getPricingSourceOptions,
  roundMoney,
  useFormSchema,
  useItemColumns,
} from '../data';

const emit = defineEmits(['success']);
const changeOrder = ref<ErpConstructionEngineeringApi.ChangeOrder>();
const rows = ref<ChangeOrderItemRow[]>([]);
const boqOptions = ref<ErpConstructionOwnerFinanceApi.BoqItemSimple[]>([]);
const quotaOptions = ref<ErpConstructionEngineeringApi.QuotaSimple[]>([]);
const currentProjectId = ref<number>();
const currentContractId = ref<number>();
const initializing = ref(false);
const savingAndConfirm = ref(false);
const readonly = ref(false);
const quickBoqId = ref<number>();
const quickQuotaId = ref<number>();
let rowKeySeed = 0;

const getTitle = computed(() => {
  if (readonly.value && changeOrder.value?.id) {
    return `签证变更详情 - ${changeOrder.value.no ?? ''}`;
  }
  return changeOrder.value?.id
    ? $t('ui.actionTitle.edit', ['变更签证'])
    : $t('ui.actionTitle.create', ['变更签证']);
});

const boqSelectOptions = computed(() =>
  boqOptions.value
    .filter(
      (
        item,
      ): item is ErpConstructionOwnerFinanceApi.BoqItemSimple & {
        id: number;
      } => item.id !== undefined,
    )
    .map((item) => ({
      label: [item.itemCode, item.itemName, item.spec ? `(${item.spec})` : '']
        .filter(Boolean)
        .join(' '),
      value: item.id,
    })),
);

const quotaSelectOptions = computed(() =>
  quotaOptions.value
    .filter(
      (
        item,
      ): item is ErpConstructionEngineeringApi.QuotaSimple & {
        id: number;
      } => item.id !== undefined,
    )
    .map((item) => ({
      label: [item.code, item.name, item.spec ? `(${item.spec})` : '']
        .filter(Boolean)
        .join(' '),
      value: item.id,
    })),
);

const totalAmount = computed(() =>
  roundMoney(rows.value.reduce((sum, row) => sum + getRowAmount(row), 0)),
);

function getRowAmount(row: ChangeOrderItemRow) {
  return calcSignedLineAmount(row.direction, row.quantity, row.unitPrice);
}

const [ItemGrid, itemGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: useItemColumns(),
    data: [],
    minHeight: 220,
    maxHeight: 360,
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
  } as VxeTableGridOptions<ChangeOrderItemRow>,
});

async function syncItemGrid() {
  await nextTick();
  await itemGridApi.grid?.reloadData(rows.value);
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

async function loadQuotaOptions(projectId?: number, contractId?: number) {
  try {
    quotaOptions.value = await getEngQuotaSimpleList({
      projectId,
      contractId,
    });
  } catch (error: unknown) {
    quotaOptions.value = [];
    message.warning(
      getErrorMessage(error, '定额清单加载失败，定额价行暂不可选'),
    );
  }
}

function itemToRow(
  item: ErpConstructionEngineeringApi.ChangeOrderItem,
): ChangeOrderItemRow {
  return {
    _rowKey: ++rowKeySeed,
    id: item.id,
    direction: item.direction === -1 ? -1 : 1,
    pricingSource: item.pricingSource ?? 'NEGOTIATED',
    boqItemId: item.boqItemId,
    quotaId: item.quotaId,
    itemCode: item.itemCode ?? '',
    itemName: item.itemName ?? '',
    spec: item.spec ?? '',
    material: item.material ?? '',
    unit: item.unit ?? '',
    quantity: Number(item.quantity ?? 0),
    unitPrice: Number(item.unitPrice ?? 0),
    remark: item.remark,
  };
}

function handleAddRow() {
  rows.value.push({
    _rowKey: ++rowKeySeed,
    direction: 1,
    pricingSource: 'NEGOTIATED',
    itemCode: '',
    itemName: '',
    spec: '',
    material: '',
    unit: '项',
    quantity: 1,
    unitPrice: 0,
  });
  void syncItemGrid();
}

/** 从合同清单快捷带入一行（仍可现场调整协商单价） */
function handleQuickBoq(boqItemId: unknown) {
  if (boqItemId === undefined || boqItemId === null) {
    return;
  }
  const row: ChangeOrderItemRow = {
    _rowKey: ++rowKeySeed,
    direction: 1,
    pricingSource: 'BOQ',
    boqItemId: Number(boqItemId),
    itemCode: '',
    itemName: '',
    spec: '',
    material: '',
    unit: '',
    quantity: 1,
    unitPrice: 0,
  };
  handleBoqSelect(row, boqItemId);
  rows.value.push(row);
  quickBoqId.value = undefined;
  void syncItemGrid();
}

/** 从定额清单快捷带入一行 */
function handleQuickQuota(quotaId: unknown) {
  if (quotaId === undefined || quotaId === null) {
    return;
  }
  const row: ChangeOrderItemRow = {
    _rowKey: ++rowKeySeed,
    direction: 1,
    pricingSource: 'QUOTA',
    quotaId: Number(quotaId),
    itemCode: '',
    itemName: '',
    spec: '',
    material: '',
    unit: '',
    quantity: 1,
    unitPrice: 0,
  };
  handleQuotaSelect(row, quotaId);
  rows.value.push(row);
  quickQuotaId.value = undefined;
  void syncItemGrid();
}

function handleDeleteRow(row: ChangeOrderItemRow) {
  rows.value = rows.value.filter((item) => item._rowKey !== row._rowKey);
  void syncItemGrid();
}

/** 切换计价来源后清空快照，避免清单/定额字段串用 */
function handlePricingSourceChange(row: ChangeOrderItemRow) {
  row.boqItemId = undefined;
  row.quotaId = undefined;
  row.itemCode = '';
  row.itemName = '';
  row.spec = '';
  row.material = '';
  row.unit = row.pricingSource === 'NEGOTIATED' ? '项' : '';
  row.unitPrice = 0;
}

function handleBoqSelect(row: ChangeOrderItemRow, value: unknown) {
  const boqItemId =
    value === undefined || value === null ? undefined : Number(value);
  row.boqItemId = boqItemId;
  const item = boqOptions.value.find((option) => option.id === boqItemId);
  if (!item) {
    row.itemCode = '';
    row.itemName = '';
    row.spec = '';
    row.material = '';
    row.unit = '';
    row.unitPrice = 0;
    return;
  }
  row.itemCode = item.itemCode ?? '';
  row.itemName = item.itemName ?? '';
  row.spec = item.spec ?? '';
  row.material = item.material ?? '';
  row.unit = item.unit ?? '';
  row.unitPrice = Number(item.unitPrice ?? 0);
}

function handleQuotaSelect(row: ChangeOrderItemRow, value: unknown) {
  const quotaId =
    value === undefined || value === null ? undefined : Number(value);
  row.quotaId = quotaId;
  const item = quotaOptions.value.find((option) => option.id === quotaId);
  if (!item) {
    row.itemCode = '';
    row.itemName = '';
    row.spec = '';
    row.material = '';
    row.unit = '';
    row.unitPrice = 0;
    return;
  }
  row.itemCode = item.code ?? '';
  row.itemName = item.name ?? '';
  row.spec = item.spec ?? '';
  row.material = item.material ?? '';
  row.unit = item.unit ?? '';
  row.unitPrice = Number(item.unitPrice ?? 0);
}

function validateRows() {
  if (rows.value.length === 0) {
    throw new Error('请至少添加 1 条变更明细');
  }
  rows.value.forEach((row, index) => {
    const prefix = `第 ${index + 1} 行：`;
    if (row.direction !== 1 && row.direction !== -1) {
      throw new Error(`${prefix}请选择增项或核减方向`);
    }
    if (row.pricingSource === 'BOQ' && !row.boqItemId) {
      throw new Error(`${prefix}请选择 BOQ 清单项`);
    }
    if (row.pricingSource === 'QUOTA' && !row.quotaId) {
      throw new Error(`${prefix}请选择定额`);
    }
    if (!row.itemName.trim()) {
      throw new Error(`${prefix}名称不能为空`);
    }
    const quantity = Number(row.quantity ?? 0);
    if (!Number.isFinite(quantity) || quantity <= 0) {
      throw new Error(`${prefix}数量必须大于 0`);
    }
    const unitPrice = Number(row.unitPrice ?? 0);
    if (!Number.isFinite(unitPrice) || unitPrice < 0) {
      throw new Error(`${prefix}单价必须大于等于 0`);
    }
  });
}

function buildItems(): ErpConstructionEngineeringApi.ChangeOrderItemSaveReq[] {
  validateRows();
  return rows.value.map((row) => ({
    id: row.id,
    direction: row.direction === -1 ? -1 : 1,
    pricingSource: row.pricingSource,
    boqItemId: row.pricingSource === 'BOQ' ? row.boqItemId : undefined,
    quotaId: row.pricingSource === 'QUOTA' ? row.quotaId : undefined,
    itemCode: row.itemCode || undefined,
    itemName: row.itemName.trim(),
    spec: row.spec || undefined,
    material: row.material || undefined,
    unit: row.unit || undefined,
    quantity: Number(row.quantity ?? 0),
    unitPrice: Number(row.unitPrice ?? 0),
    remark: row.remark || undefined,
  }));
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
  schema: useFormSchema(),
  showDefaultActions: false,
  handleValuesChange: (values, changedFields) => {
    if (initializing.value) {
      return;
    }
    if (changedFields.includes('projectId')) {
      void formApi.setValues({ contractId: undefined });
      currentProjectId.value = values.projectId as number | undefined;
      currentContractId.value = undefined;
      rows.value = [];
      boqOptions.value = [];
      quotaOptions.value = [];
      void syncItemGrid();
    }
    if (changedFields.includes('contractId')) {
      currentContractId.value = values.contractId as number | undefined;
      rows.value = [];
      void loadBoqOptions(values.contractId as number | undefined)
        .then(syncItemGrid)
        .catch((error: unknown) => {
          message.error(getErrorMessage(error, '加载合同清单失败'));
        });
      void loadQuotaOptions(
        currentProjectId.value,
        values.contractId as number | undefined,
      );
    }
  },
});

async function handleSubmit(confirmImmediately: boolean) {
  const { valid } = await formApi.validate();
  if (!valid) {
    return;
  }
  let items: ErpConstructionEngineeringApi.ChangeOrderItemSaveReq[];
  try {
    items = buildItems();
  } catch (error: unknown) {
    message.warning(getErrorMessage(error, '变更明细校验失败'));
    return;
  }
  const values = (await formApi.getValues()) as Record<string, unknown>;
  const data: ErpConstructionEngineeringApi.ChangeOrderSaveReq = {
    projectId: Number(values.projectId),
    contractId: Number(values.contractId),
    changeType: String(values.changeType ?? ''),
    title: String(values.title ?? '').trim(),
    occurDate: String(values.occurDate ?? ''),
    periodYm: String(values.periodYm ?? ''),
    reason: (values.reason as string | undefined) || undefined,
    remark: (values.remark as string | undefined) || undefined,
    items,
  };
  const isEdit = Boolean(changeOrder.value?.id);
  if (isEdit) {
    data.id = changeOrder.value?.id;
  }
  modalApi.lock();
  try {
    if (isEdit) {
      await updateEngChangeOrder(data);
    } else if (confirmImmediately) {
      await createAndConfirmEngChangeOrder(data);
    } else {
      await createEngChangeOrder(data);
    }
    await modalApi.close();
    emit('success');
    let successMessage = $t('ui.actionMessage.operationSuccess');
    if (!isEdit) {
      successMessage = confirmImmediately
        ? '变更签证已创建并确认，进入待计量池'
        : '变更签证草稿已创建';
    }
    message.success(successMessage);
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '保存变更签证失败'));
  } finally {
    modalApi.unlock();
  }
}

async function handleSaveAndConfirm() {
  savingAndConfirm.value = true;
  try {
    await handleSubmit(true);
  } finally {
    savingAndConfirm.value = false;
  }
}

const [Modal, modalApi] = useVbenModal({
  class: 'w-[1250px]',
  async onConfirm() {
    await handleSubmit(false);
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      changeOrder.value = undefined;
      rows.value = [];
      boqOptions.value = [];
      quotaOptions.value = [];
      currentProjectId.value = undefined;
      currentContractId.value = undefined;
      readonly.value = false;
      return;
    }
    const data =
      (modalApi.getData() as undefined | { id?: number; readonly?: boolean }) ??
      {};
    readonly.value = Boolean(data.readonly);
    modalApi.setState({
      showConfirmButton: !readonly.value,
      cancelText: readonly.value ? '关闭' : '取消',
    });
    initializing.value = true;
    modalApi.lock();
    try {
      changeOrder.value = undefined;
      rows.value = [];
      boqOptions.value = [];
      currentProjectId.value = undefined;
      currentContractId.value = undefined;
      await formApi.reset();
      formApi.setDisabled(readonly.value);
      if (data.id) {
        changeOrder.value = await getEngChangeOrder(data.id);
        await formApi.setValues({
          id: changeOrder.value.id,
          projectId: changeOrder.value.projectId,
          contractId: changeOrder.value.contractId,
          changeType: changeOrder.value.changeType,
          title: changeOrder.value.title,
          occurDate: toDateString(changeOrder.value.occurDate),
          periodYm: changeOrder.value.periodYm,
          reason: changeOrder.value.reason,
          remark: changeOrder.value.remark,
        });
        currentProjectId.value = changeOrder.value.projectId;
        currentContractId.value = changeOrder.value.contractId;
        await loadBoqOptions(changeOrder.value.contractId);
        await loadQuotaOptions(
          changeOrder.value.projectId,
          changeOrder.value.contractId,
        );
        rows.value = (changeOrder.value.items ?? []).map((item) =>
          itemToRow(item),
        );
      } else {
        await formApi.setValues({
          occurDate: dayjs().format('YYYY-MM-DD'),
          periodYm: dayjs().format('YYYY-MM'),
        });
      }
      await syncItemGrid();
    } catch (error: unknown) {
      message.error(getErrorMessage(error, '加载变更签证失败'));
      await modalApi.close();
    } finally {
      initializing.value = false;
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal :title="getTitle" class="w-[1250px]">
    <Form class="mx-3" />
    <div class="mx-3 mt-3 flex flex-col gap-3">
      <div class="rounded-md border border-gray-200 p-3">
        <div class="mb-2 flex flex-wrap items-center justify-between gap-2">
          <div class="font-semibold">
            变更明细
            <span class="ml-2 text-xs font-normal text-gray-500">
              默认协商定价（工作内容 + 单位「项」+ 数量 1 +
              协商单价），也可从合同清单/定额清单带入
            </span>
          </div>
          <div v-if="!readonly" class="flex flex-wrap items-center gap-2">
            <Select
              v-model:value="quickBoqId"
              :options="boqSelectOptions"
              :disabled="!currentContractId"
              allow-clear
              show-search
              option-filter-prop="label"
              class="w-52"
              :placeholder="
                currentContractId ? '从合同清单带入' : '先选项目与合同'
              "
              @change="handleQuickBoq"
            />
            <Select
              v-model:value="quickQuotaId"
              :options="quotaSelectOptions"
              :disabled="!currentContractId"
              allow-clear
              show-search
              option-filter-prop="label"
              class="w-52"
              :placeholder="
                currentContractId ? '从定额清单带入' : '先选项目与合同'
              "
              @change="handleQuickQuota"
            />
            <Button @click="handleAddRow">新增明细</Button>
          </div>
        </div>
        <ItemGrid>
          <template #direction="{ row }">
            <Select
              v-model:value="row.direction"
              :disabled="readonly"
              :options="DIRECTION_OPTIONS"
              class="w-full"
            />
          </template>
          <template #pricingSource="{ row }">
            <Select
              v-model:value="row.pricingSource"
              :disabled="readonly"
              :options="getPricingSourceOptions()"
              class="w-full"
              @change="() => handlePricingSourceChange(row)"
            />
          </template>
          <template #itemSelect="{ row }">
            <Select
              v-if="row.pricingSource === 'BOQ'"
              v-model:value="row.boqItemId"
              :disabled="readonly || !currentContractId"
              :options="boqSelectOptions"
              allow-clear
              show-search
              option-filter-prop="label"
              class="w-full"
              :placeholder="
                currentContractId ? '请选择 BOQ 清单项' : '请先选择项目与合同'
              "
              @change="(value) => handleBoqSelect(row, value)"
            />
            <Select
              v-else-if="row.pricingSource === 'QUOTA'"
              v-model:value="row.quotaId"
              :disabled="readonly"
              :options="quotaSelectOptions"
              allow-clear
              show-search
              option-filter-prop="label"
              class="w-full"
              placeholder="请选择定额"
              @change="(value) => handleQuotaSelect(row, value)"
            />
            <Input
              v-else
              v-model:value="row.itemName"
              :disabled="readonly"
              placeholder="工作内容（必填），如：管道穿墙洞口封堵"
            />
          </template>
          <template #spec="{ row }">
            <Input
              v-model:value="row.spec"
              :disabled="readonly || row.pricingSource !== 'NEGOTIATED'"
              placeholder="规格/说明"
            />
          </template>
          <template #material="{ row }">
            <Input
              v-model:value="row.material"
              :disabled="readonly || row.pricingSource !== 'NEGOTIATED'"
              placeholder="材质"
            />
          </template>
          <template #unit="{ row }">
            <Input
              v-model:value="row.unit"
              :disabled="readonly || row.pricingSource !== 'NEGOTIATED'"
              placeholder="单位"
            />
          </template>
          <template #quantity="{ row }">
            <InputNumber
              v-model:value="row.quantity"
              :disabled="readonly"
              :min="0"
              :step="0.01"
              class="w-full"
              placeholder="数量"
            />
          </template>
          <template #unitPrice="{ row }">
            <InputNumber
              v-model:value="row.unitPrice"
              :disabled="readonly"
              :min="0"
              :step="0.01"
              class="w-full"
              placeholder="单价"
            />
          </template>
          <template #amount="{ row }">
            <span :class="getAmountClass(getRowAmount(row))">
              {{ formatSignedMoney(getRowAmount(row)) }}
            </span>
          </template>
          <template #remark="{ row }">
            <Input
              v-model:value="row.remark"
              :disabled="readonly"
              placeholder="备注"
            />
          </template>
          <template #actions="{ row }">
            <span v-if="readonly">-</span>
            <TableAction
              v-else
              :actions="[
                {
                  label: '删除',
                  type: 'link',
                  danger: true,
                  popConfirm: {
                    title: '确认删除该明细行吗？',
                    confirm: handleDeleteRow.bind(null, row),
                  },
                },
              ]"
            />
          </template>
        </ItemGrid>
        <div class="mt-2 flex items-center justify-end gap-2 text-sm">
          <span class="text-gray-500">带符号合计：</span>
          <span
            class="text-base font-semibold"
            :class="getAmountClass(totalAmount)"
          >
            {{ formatSignedMoney(totalAmount) }}
          </span>
        </div>
        <Alert
          class="mt-2"
          type="info"
          show-icon
          message="行金额 = ± 数量 × 单价（按 2 位小数显示），主单净额 = SUM(行金额)；纯核减签证可为负数。"
        />
      </div>

      <div v-if="changeOrder?.id" class="rounded-md border border-gray-200 p-3">
        <div class="mb-2 font-semibold">
          附件
          <span class="ml-2 text-xs font-normal text-gray-500">
            甲方签认单、现场签证照片等
          </span>
        </div>
        <Attachment
          biz-type="CHANGE_ORDER"
          :biz-id="changeOrder.id"
          permission-prefix="erp:change-order"
          :readonly="readonly"
        />
      </div>
      <Alert
        v-else
        type="info"
        show-icon
        message="保存草稿后可再次编辑上传甲方签认单与现场签证照片"
      />
    </div>
    <template #append-footer>
      <Button
        v-if="!changeOrder?.id"
        :loading="savingAndConfirm"
        type="primary"
        @click="handleSaveAndConfirm"
      >
        保存并确认
      </Button>
    </template>
  </Modal>
</template>
