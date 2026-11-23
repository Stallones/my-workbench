<script lang="ts" setup>
import type { ReworkItemRow } from '../data';

import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionEngineeringApi } from '#/api/erp/construction/engineering';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';
import type { ErpConstructionPricingApi } from '#/api/erp/construction/pricing';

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
  createAndConfirmEngRework,
  createEngRework,
  getEngQuotaSimpleList,
  getEngRework,
  updateEngRework,
} from '#/api/erp/construction/engineering';
import { getBoqItemListByContract } from '#/api/erp/construction/owner-finance';
import { getPricingItemSimpleList } from '#/api/erp/construction/pricing';
import { $t } from '#/locales';
import { formatMoney } from '#/views/erp/construction/finance/constants';
import { toDateString } from '#/views/erp/construction/finance/owner-constants';
import { buildPricingSpecSummary } from '#/views/erp/construction/finance/pricing/data';
import PricingItemPicker from '#/views/erp/construction/shared/pricing-item-picker.vue';

import Attachment from '../../modules/attachment.vue';
import {
  getErrorMessage,
  getPricingSourceOptions,
  roundMoney,
  useFormSchema,
  useItemColumns,
} from '../data';

const emit = defineEmits(['success']);
const rework = ref<ErpConstructionEngineeringApi.Rework>();
const rows = ref<ReworkItemRow[]>([]);
const boqOptions = ref<ErpConstructionOwnerFinanceApi.BoqItemSimple[]>([]);
const quotaOptions = ref<ErpConstructionEngineeringApi.QuotaSimple[]>([]);
const pricingOptions = ref<ErpConstructionPricingApi.PricingItemSimple[]>([]);
const currentProjectId = ref<number>();
const currentContractId = ref<number>();
const currentLiabilityType = ref<string>();
const initializing = ref(false);
const savingAndConfirm = ref(false);
const readonly = ref(false);
let rowKeySeed = 0;

const getTitle = computed(() => {
  if (readonly.value && rework.value?.id) {
    return `返工单详情 - ${rework.value.no ?? ''}`;
  }
  return rework.value?.id
    ? $t('ui.actionTitle.edit', ['返工单'])
    : $t('ui.actionTitle.create', ['返工单']);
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

const liabilityAlert = computed(() => {
  switch (currentLiabilityType.value) {
    case 'OWNER': {
      return {
        type: 'info' as const,
        message:
          '甲方原因返工：确认后可导入月度计量单向甲方请款；请上传甲方签认单与现场照片作为证据链。',
      };
    }
    case 'SUPPLIER': {
      return {
        type: 'warning' as const,
        message:
          '供应商责任返工：严禁导入月度计量；请上传质量缺陷照片，并通过「关联扣款」登记采购退货/工资/其他扣款。现金赔款请到资金总账登记其他收入并关联本返工单。',
      };
    }
    case 'SELF': {
      return {
        type: 'warning' as const,
        message:
          '乙方自责返工：仅作质量台账与毛利表「返工损失备忘额」，不进甲方计量、也不重复写入项目成本；可关联责任班组/工人并走工资扣款。',
      };
    }
    default: {
      return {
        type: 'info' as const,
        message:
          '请先选择责任归属：仅甲方原因（OWNER）可进入月度计量，乙方自责与供应商责任只做质量台账与扣款闭环。',
      };
    }
  }
});

function getRowAmount(row: ReworkItemRow) {
  return roundMoney(Number(row.quantity ?? 0) * Number(row.unitPrice ?? 0));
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
  } as VxeTableGridOptions<ReworkItemRow>,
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

async function loadPricingOptions(projectId?: number, contractId?: number) {
  if (!projectId) {
    pricingOptions.value = [];
    return;
  }
  try {
    pricingOptions.value =
      (await getPricingItemSimpleList({ projectId, contractId })) ?? [];
  } catch (error: unknown) {
    pricingOptions.value = [];
    message.warning(getErrorMessage(error, '计价清单加载失败'));
  }
}

function itemToRow(
  item: ErpConstructionEngineeringApi.ReworkItem,
): ReworkItemRow {
  return {
    _rowKey: ++rowKeySeed,
    id: item.id,
    pricingSource: item.pricingSource ?? 'NEGOTIATED',
    pricingItemId: item.pricingItemId,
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

/** 从统一口径「计价清单」快捷带入一行 */
function handleQuickPricing(
  picked: ErpConstructionPricingApi.PricingItemSimple,
) {
  const contractIn = picked.scopeType === 'CONTRACT_IN';
  rows.value.push({
    _rowKey: ++rowKeySeed,
    pricingSource: contractIn ? 'BOQ' : 'QUOTA',
    pricingItemId: picked.id,
    boqItemId: contractIn ? picked.boqItemId : undefined,
    quotaId: contractIn ? undefined : picked.legacyQuotaId,
    itemCode: picked.code ?? '',
    itemName: picked.name ?? '',
    spec: buildPricingSpecSummary(picked),
    material: picked.material ?? '',
    unit: picked.unit ?? '',
    quantity: 1,
    unitPrice: Number(picked.unitPrice ?? 0),
  });
  void syncItemGrid();
}

function handleDeleteRow(row: ReworkItemRow) {
  rows.value = rows.value.filter((item) => item._rowKey !== row._rowKey);
  void syncItemGrid();
}

/** 切换计价来源后清空快照，避免清单/定额字段串用 */
function handlePricingSourceChange(row: ReworkItemRow) {
  row.pricingItemId = undefined;
  row.boqItemId = undefined;
  row.quotaId = undefined;
  row.itemCode = '';
  row.itemName = '';
  row.spec = '';
  row.material = '';
  row.unit = row.pricingSource === 'NEGOTIATED' ? '项' : '';
  row.unitPrice = 0;
}

function handleBoqSelect(row: ReworkItemRow, value: unknown) {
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

function handleQuotaSelect(row: ReworkItemRow, value: unknown) {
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
    throw new Error('请至少添加 1 条返工明细');
  }
  rows.value.forEach((row, index) => {
    const prefix = `第 ${index + 1} 行：`;
    if (!row.pricingItemId) {
      if (row.pricingSource === 'BOQ' && !row.boqItemId) {
        throw new Error(`${prefix}请选择 BOQ 清单项`);
      }
      if (row.pricingSource === 'QUOTA' && !row.quotaId) {
        throw new Error(`${prefix}请选择定额`);
      }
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

function buildItems(): ErpConstructionEngineeringApi.ReworkItemSaveReq[] {
  validateRows();
  return rows.value.map((row) => ({
    id: row.id,
    pricingSource: row.pricingSource,
    pricingItemId: row.pricingItemId,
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
    if (changedFields.includes('liabilityType')) {
      currentLiabilityType.value = values.liabilityType as string | undefined;
      const liability = values.liabilityType as string | undefined;
      if (liability !== 'SUPPLIER' && values.supplierId !== undefined) {
        void formApi.setValues({ supplierId: undefined });
      }
      if (
        liability !== 'SELF' &&
        (values.teamId !== undefined || values.workerId !== undefined)
      ) {
        void formApi.setValues({ teamId: undefined, workerId: undefined });
      }
    }
    if (changedFields.includes('projectId')) {
      void formApi.setValues({ contractId: undefined, teamId: undefined });
      currentProjectId.value = values.projectId as number | undefined;
      currentContractId.value = undefined;
      rows.value = [];
      boqOptions.value = [];
      quotaOptions.value = [];
      pricingOptions.value = [];
      void syncItemGrid();
      if (values.projectId) {
        const contractId = changedFields.includes('contractId')
          ? (values.contractId as number | undefined)
          : undefined;
        void loadQuotaOptions(values.projectId as number, contractId);
        void loadPricingOptions(values.projectId as number, contractId);
      }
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
      void loadPricingOptions(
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
  const values = (await formApi.getValues()) as Record<string, unknown>;
  const liabilityType = String(values.liabilityType ?? '');
  if (liabilityType === 'OWNER' && !values.contractId) {
    message.warning('甲方原因返工必须选择业主合同');
    return;
  }
  if (liabilityType === 'SUPPLIER' && !values.supplierId) {
    message.warning('供应商责任返工必须选择责任供应商');
    return;
  }
  let items: ErpConstructionEngineeringApi.ReworkItemSaveReq[];
  try {
    items = buildItems();
  } catch (error: unknown) {
    message.warning(getErrorMessage(error, '返工明细校验失败'));
    return;
  }
  const data: ErpConstructionEngineeringApi.ReworkSaveReq = {
    projectId: Number(values.projectId),
    contractId:
      values.contractId === undefined || values.contractId === null
        ? undefined
        : Number(values.contractId),
    liabilityType,
    supplierId:
      liabilityType === 'SUPPLIER' && values.supplierId !== undefined
        ? Number(values.supplierId)
        : undefined,
    teamId:
      liabilityType === 'SELF' && values.teamId !== undefined
        ? Number(values.teamId)
        : undefined,
    workerId:
      liabilityType === 'SELF' && values.workerId !== undefined
        ? Number(values.workerId)
        : undefined,
    title: String(values.title ?? '').trim(),
    occurDate: String(values.occurDate ?? ''),
    periodYm: String(values.periodYm ?? ''),
    responsiblePartyName:
      (values.responsiblePartyName as string | undefined) || undefined,
    reason: (values.reason as string | undefined) || undefined,
    remark: (values.remark as string | undefined) || undefined,
    items,
  };
  const isEdit = Boolean(rework.value?.id);
  if (isEdit) {
    data.id = rework.value?.id;
  }
  modalApi.lock();
  try {
    if (isEdit) {
      await updateEngRework(data);
    } else if (confirmImmediately) {
      await createAndConfirmEngRework(data);
    } else {
      await createEngRework(data);
    }
    await modalApi.close();
    emit('success');
    let successMessage = $t('ui.actionMessage.operationSuccess');
    if (!isEdit) {
      successMessage = confirmImmediately
        ? '返工单已创建并确认'
        : '返工单草稿已创建';
    }
    message.success(successMessage);
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '保存返工单失败'));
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
      rework.value = undefined;
      rows.value = [];
      boqOptions.value = [];
      quotaOptions.value = [];
      pricingOptions.value = [];
      currentProjectId.value = undefined;
      currentContractId.value = undefined;
      currentLiabilityType.value = undefined;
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
      rework.value = undefined;
      rows.value = [];
      boqOptions.value = [];
      pricingOptions.value = [];
      currentProjectId.value = undefined;
      currentContractId.value = undefined;
      currentLiabilityType.value = undefined;
      await formApi.reset();
      formApi.setDisabled(readonly.value);
      if (data.id) {
        rework.value = await getEngRework(data.id);
        await formApi.setValues({
          id: rework.value.id,
          projectId: rework.value.projectId,
          contractId: rework.value.contractId,
          liabilityType: rework.value.liabilityType,
          supplierId: rework.value.supplierId,
          teamId: rework.value.teamId,
          workerId: rework.value.workerId,
          title: rework.value.title,
          occurDate: toDateString(rework.value.occurDate),
          periodYm: rework.value.periodYm,
          responsiblePartyName: rework.value.responsiblePartyName,
          reason: rework.value.reason,
          remark: rework.value.remark,
        });
        currentProjectId.value = rework.value.projectId;
        currentContractId.value = rework.value.contractId;
        currentLiabilityType.value = rework.value.liabilityType;
        await loadBoqOptions(rework.value.contractId);
        await loadQuotaOptions(rework.value.projectId, rework.value.contractId);
        await loadPricingOptions(
          rework.value.projectId,
          rework.value.contractId,
        );
        rows.value = (rework.value.items ?? []).map((item) => itemToRow(item));
      } else {
        await formApi.setValues({
          occurDate: dayjs().format('YYYY-MM-DD'),
          periodYm: dayjs().format('YYYY-MM'),
        });
      }
      await syncItemGrid();
    } catch (error: unknown) {
      message.error(getErrorMessage(error, '加载返工单失败'));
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
      <Alert
        :message="liabilityAlert.message"
        :type="liabilityAlert.type"
        show-icon
      />
      <div class="rounded-md border border-gray-200 p-3">
        <div class="mb-2 flex flex-wrap items-center justify-between gap-2">
          <div class="font-semibold">
            返工明细
            <span class="ml-2 text-xs font-normal text-gray-500">
              默认协商定价（工作内容 + 单位「项」+ 数量 1 +
              协商单价），也可从「计价清单」快捷带入
            </span>
          </div>
          <div v-if="!readonly" class="flex flex-wrap items-center gap-2">
            <PricingItemPicker
              :options="pricingOptions"
              :disabled="!currentProjectId"
              action-text="从计价清单带入"
              @select="handleQuickPricing"
            />
            <Button @click="handleAddRow">新增协商明细</Button>
          </div>
        </div>
        <ItemGrid>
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
            <span v-if="row.pricingItemId">
              {{ [row.itemCode, row.itemName].filter(Boolean).join(' ') }}
            </span>
            <Select
              v-else-if="row.pricingSource === 'BOQ'"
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
            <span>{{ formatMoney(getRowAmount(row)) }}</span>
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
          <span class="text-gray-500">返工核算合计：</span>
          <span class="text-base font-semibold">
            {{ formatMoney(totalAmount) }}
          </span>
        </div>
      </div>

      <div v-if="rework?.id" class="rounded-md border border-gray-200 p-3">
        <div class="mb-2 font-semibold">
          附件
          <span class="ml-2 text-xs font-normal text-gray-500">
            质量缺陷照片、返工签认单等证据
          </span>
        </div>
        <Attachment
          biz-type="REWORK"
          :biz-id="rework.id"
          permission-prefix="erp:rework"
          :readonly="readonly"
        />
      </div>
      <Alert
        v-else
        type="info"
        show-icon
        message="保存草稿后可再次编辑并上传质量缺陷照片与返工签认单"
      />
    </div>
    <template #append-footer>
      <Button
        v-if="!rework?.id"
        :loading="savingAndConfirm"
        type="primary"
        @click="handleSaveAndConfirm"
      >
        保存并确认
      </Button>
    </template>
  </Modal>
</template>
