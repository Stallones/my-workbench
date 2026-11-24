<script lang="ts" setup>
import type { PricingFacetFieldKey } from '../data';

import type { ErpConstructionPricingApi } from '#/api/erp/construction/pricing';

import { computed, reactive, ref, watch } from 'vue';

import { erpCountInputFormatter } from '@vben/utils';

import {
  AutoComplete,
  Button,
  Card,
  Input,
  InputNumber,
  message,
  Popconfirm,
  Select,
  Spin,
  Tag,
} from 'ant-design-vue';

import {
  createPricingItem,
  getPricingItem,
  updatePricingItem,
} from '#/api/erp/construction/pricing';

import { formatMoney } from '../../owner-constants';
import {
  buildAutoCompleteOptions,
  buildStandardDescription,
  filterAutoCompleteOption,
  findDuplicateStandardFacet,
  getDefaultSpecMode,
  getErrorMessage,
  normalizePricingDn,
  normalizePricingGrade,
  PRICING_CATEGORY_OPTIONS,
  PRICING_SPEC_MODE_OPTIONS,
  PRICING_STATUS_OPTIONS,
  PRICING_UNIT_OPTIONS,
} from '../data';

defineOptions({ name: 'PricingInlineAddBar' });

const props = defineProps<{
  canDelete?: boolean;
  canUpdate?: boolean;
  contractId?: number;
  contractName?: string;
  currentFilters?: {
    connMethod?: string;
    dn?: string;
    material?: string;
    materialGrade?: string;
    name?: string;
  };
  defaultCategory?: string;
  editUnlocked?: boolean;
  facets: ErpConstructionPricingApi.PricingFacet[];
  mode?: 'awaiting' | 'create' | 'edit';
  projectId?: number;
  projectName?: string;
}>();

const emit = defineEmits<{
  close: [];
  delete: [id: number];
  editingChange: [id?: number];
  saved: [payload: PricingSavedPayload];
  switchCreate: [];
}>();

export interface PricingSavedPayload {
  category: string;
  connMethod: string;
  dn: string;
  material: string;
  materialGrade: string;
  mode: 'create' | 'edit';
  name: string;
  scopeType: ErpConstructionPricingApi.PricingScopeType;
  specMode: ErpConstructionPricingApi.PricingSpecMode;
  status: number;
}

const loading = ref(false);
const saving = ref(false);
const editingItem = ref<ErpConstructionPricingApi.PricingItem>();

const draft = reactive({
  category: 'LOW_PRESSURE_PIPE' as string,
  code: '',
  connMethod: '',
  description: '',
  dn: '',
  material: '',
  materialGrade: '',
  name: '',
  quantity: 0 as number | undefined,
  remark: '',
  specMode: 'STANDARD' as ErpConstructionPricingApi.PricingSpecMode,
  status: 0,
  unit: '',
  unitPrice: undefined as number | undefined,
});

const isEditMode = computed(() => Boolean(editingItem.value?.id));
const isAwaitingSelection = computed(
  () => props.mode === 'awaiting' && !isEditMode.value,
);
const isContractIn = computed(
  () => editingItem.value?.scopeType === 'CONTRACT_IN',
);
const isFieldsLocked = computed(
  () => isAwaitingSelection.value || (isEditMode.value && !props.editUnlocked),
);
const isStandard = computed(() => draft.specMode === 'STANDARD');

const headerTitle = computed(() => {
  if (isAwaitingSelection.value) {
    return '已解锁编辑（请点击上方清单行载入编辑，或点击「新增合同外项」）';
  }
  if (!editingItem.value?.id) {
    return '新增合同外计价项（对照上方清单逐列录入）';
  }
  return isContractIn.value
    ? `校准合同内口径 - ${editingItem.value.code ?? ''}`
    : `编辑合同外计价项 - ${editingItem.value.code ?? ''}`;
});

const saveButtonLabel = computed(() => {
  if (!isEditMode.value) {
    return '保存新增';
  }
  return isContractIn.value ? '保存校准' : '保存修改';
});

const contractLabel = computed(() => {
  const proj = editingItem.value?.projectName || props.projectName;
  const cont = editingItem.value?.contractName || props.contractName;
  if (proj && cont) {
    return `${proj} / ${cont}`;
  }
  return cont || proj || '当前合同';
});

const computedAmountText = computed(() =>
  formatMoney((draft.quantity ?? 0) * (draft.unitPrice ?? 0)),
);

const measuredQuantityText = computed(() => {
  const raw = editingItem.value?.measuredQuantity;
  if (raw === null || raw === undefined) {
    return '0.0';
  }
  return erpCountInputFormatter(raw) || '0.0';
});

function facetOptions(key: PricingFacetFieldKey) {
  return buildAutoCompleteOptions(props.facets, draft.category, draft, key);
}

const nameOptions = computed(() => facetOptions('name'));
const materialOptions = computed(() => facetOptions('material'));
const materialGradeOptions = computed(() => facetOptions('materialGrade'));
const connMethodOptions = computed(() => facetOptions('connMethod'));
const dnOptions = computed(() => facetOptions('dn'));

const duplicateFacet = computed(() => {
  if (isAwaitingSelection.value) {
    return undefined;
  }
  const dup = findDuplicateStandardFacet(props.facets, {
    category: draft.category,
    specMode: draft.specMode,
    name: draft.name,
    material: draft.material,
    materialGrade: draft.materialGrade,
    connMethod: draft.connMethod,
    dn: draft.dn,
  });
  if (!dup) {
    return undefined;
  }
  const current = editingItem.value;
  if (current?.id) {
    const sameAsOriginal =
      current.specMode === 'STANDARD' &&
      current.category === draft.category &&
      (current.name ?? '').trim() === draft.name.trim() &&
      (current.material ?? '').trim() === draft.material.trim() &&
      normalizePricingGrade(current.materialGrade) ===
        normalizePricingGrade(draft.materialGrade) &&
      (current.connMethod ?? '').trim() === draft.connMethod.trim() &&
      normalizePricingDn(current.dn) === normalizePricingDn(draft.dn);
    if (sameAsOriginal && dup.count <= 1) {
      return undefined;
    }
  }
  return dup;
});

const allStandardSpecFilled = computed(
  () =>
    !isAwaitingSelection.value &&
    isStandard.value &&
    Boolean(
      draft.category &&
      draft.name.trim() &&
      draft.material.trim() &&
      normalizePricingGrade(draft.materialGrade) &&
      draft.connMethod.trim() &&
      normalizePricingDn(draft.dn),
    ),
);

const descriptionPreview = computed(() => {
  if (isAwaitingSelection.value) {
    return '选择列表行后可编辑';
  }
  if (!isStandard.value) {
    return '非标必填：请填写工作内容及描述';
  }
  const preview = buildStandardDescription(draft);
  return preview ? `留空自动生成：${preview}` : '留空将按规格自动拼接';
});

function handleCategoryChange(val: unknown) {
  const category = typeof val === 'string' ? val : 'LOW_PRESSURE_PIPE';
  draft.category = category;
  draft.specMode = getDefaultSpecMode(category);
}

function handleGradeBlur() {
  draft.materialGrade = normalizePricingGrade(draft.materialGrade);
}

function handleDnBlur() {
  draft.dn = normalizePricingDn(draft.dn);
}

function handleClearAll() {
  draft.name = '';
  draft.material = '';
  draft.materialGrade = '';
  draft.connMethod = '';
  draft.dn = '';
  draft.unit = '';
  draft.quantity = 0;
  draft.unitPrice = undefined;
  draft.code = '';
  draft.description = '';
  draft.remark = '';
  draft.status = 0;
}

function prefillFromFilters(
  category?: string,
  filterValues?: {
    connMethod?: string;
    dn?: string;
    material?: string;
    materialGrade?: string;
    name?: string;
  },
) {
  if (editingItem.value) {
    editingItem.value = undefined;
    emit('editingChange', undefined);
    handleClearAll();
  }
  const nextCategory =
    category || props.defaultCategory || draft.category || 'LOW_PRESSURE_PIPE';
  draft.category = nextCategory;
  draft.specMode = getDefaultSpecMode(nextCategory);
  draft.status = 0;
  if (filterValues?.name !== undefined) {
    draft.name = filterValues.name;
  }
  if (filterValues?.material !== undefined) {
    draft.material = filterValues.material;
  }
  if (filterValues?.materialGrade !== undefined) {
    draft.materialGrade = normalizePricingGrade(filterValues.materialGrade);
  }
  if (filterValues?.connMethod !== undefined) {
    draft.connMethod = filterValues.connMethod;
  }
  if (filterValues?.dn !== undefined) {
    draft.dn = normalizePricingDn(filterValues.dn);
  }
}

async function openEdit(id: number) {
  loading.value = true;
  try {
    const item = await getPricingItem(id);
    editingItem.value = item;
    emit('editingChange', item.id);
    const cat = item.category || 'LOW_PRESSURE_PIPE';
    draft.category = cat;
    draft.specMode = item.specMode || getDefaultSpecMode(cat);
    draft.code = item.code ?? '';
    draft.name = item.name ?? '';
    draft.material = item.material ?? '';
    draft.materialGrade = item.materialGrade ?? '';
    draft.connMethod = item.connMethod ?? '';
    draft.dn = item.dn ?? '';
    draft.unit = item.unit ?? '';
    draft.quantity = Number(item.quantity ?? 0);
    draft.unitPrice = Number(item.unitPrice ?? 0);
    draft.description = item.description ?? '';
    draft.remark = item.remark ?? '';
    draft.status = item.status ?? 0;
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '加载计价项详情失败'));
  } finally {
    loading.value = false;
  }
}

function resetToCreate() {
  editingItem.value = undefined;
  emit('editingChange', undefined);
  emit('switchCreate');
  const nextCategory = props.defaultCategory || 'LOW_PRESSURE_PIPE';
  draft.category = nextCategory;
  draft.specMode = getDefaultSpecMode(nextCategory);
  handleClearAll();
}

function clearEditingSelection() {
  editingItem.value = undefined;
  emit('editingChange', undefined);
  handleClearAll();
}

function handlePrefillCurrent() {
  prefillFromFilters(props.defaultCategory, {
    name: props.currentFilters?.name ?? '',
    material: props.currentFilters?.material ?? '',
    materialGrade: props.currentFilters?.materialGrade ?? '',
    connMethod: props.currentFilters?.connMethod ?? '',
    dn: props.currentFilters?.dn ?? '',
  });
}

function resetVolatileAfterCreate() {
  draft.code = '';
  draft.quantity = 0;
  draft.unitPrice = undefined;
  draft.description = '';
  draft.remark = '';
  if (isStandard.value) {
    // 保留分类、口径、名称、材质、牌号、连接方式、单位，方便逐个规格比对新增不同 DN
    draft.dn = '';
  } else {
    draft.name = '';
  }
}

function validateBeforeSave(): boolean {
  if (isAwaitingSelection.value) {
    message.warning('请先在上方清单点击需要编辑的行');
    return false;
  }
  if (!isEditMode.value && (!props.projectId || !props.contractId)) {
    message.warning('请先在左侧选择具体业主合同');
    return false;
  }
  if (!draft.category) {
    message.warning('请选择分类');
    return false;
  }
  if (!draft.name.trim()) {
    message.warning('请填写名称');
    return false;
  }
  if (duplicateFacet.value) {
    const scopeName =
      duplicateFacet.value.scopeType === 'CONTRACT_IN' ? '合同内' : '合同外';
    message.warning(
      `同合同下已存在相同统一口径规格（编号：${duplicateFacet.value.sampleCode || '-'}，${scopeName}），不可重复保存`,
    );
    return false;
  }
  if (isContractIn.value) {
    return true;
  }
  if (isStandard.value) {
    if (
      !draft.material.trim() ||
      !normalizePricingGrade(draft.materialGrade) ||
      !draft.connMethod.trim() ||
      !normalizePricingDn(draft.dn) ||
      !draft.unit.trim()
    ) {
      message.warning(
        '统一口径计价项必须完整填写：名称、材质、牌号、连接方式、DN、单位',
      );
      return false;
    }
  } else if (!draft.unit.trim() || !draft.description.trim()) {
    message.warning('非标计价项必须填写：名称、单位、描述');
    return false;
  }
  if (
    draft.unitPrice === undefined ||
    draft.unitPrice === null ||
    draft.unitPrice < 0
  ) {
    message.warning('请填写不小于 0 的单价');
    return false;
  }
  if (draft.quantity !== undefined && draft.quantity < 0) {
    message.warning('数量不能为负');
    return false;
  }
  return true;
}

function syncEditingItemAfterSave() {
  if (!editingItem.value) {
    return;
  }
  editingItem.value = {
    ...editingItem.value,
    category: draft.category as ErpConstructionPricingApi.PricingCategory,
    specMode: draft.specMode,
    name: draft.name.trim(),
    material: draft.material.trim(),
    materialGrade: draft.materialGrade,
    connMethod: draft.connMethod.trim(),
    dn: draft.dn,
    description: draft.description.trim(),
    status: draft.status,
    remark: draft.remark.trim(),
    ...(isContractIn.value
      ? {}
      : {
          code: draft.code.trim() || editingItem.value.code,
          unit: draft.unit.trim(),
          quantity: Number(draft.quantity ?? 0),
          unitPrice: Number(draft.unitPrice ?? 0),
        }),
  };
}

async function handleSave() {
  draft.materialGrade = normalizePricingGrade(draft.materialGrade);
  draft.dn = normalizePricingDn(draft.dn);
  if (!validateBeforeSave()) {
    return;
  }
  saving.value = true;
  try {
    if (isEditMode.value && editingItem.value?.id) {
      const payload: ErpConstructionPricingApi.PricingItemSaveReq = {
        id: editingItem.value.id,
        category: draft.category,
        specMode: draft.specMode,
        name: draft.name.trim(),
        material: draft.material.trim(),
        materialGrade: draft.materialGrade,
        connMethod: draft.connMethod.trim(),
        dn: draft.dn,
        description: draft.description.trim() || undefined,
        status: draft.status,
        remark: draft.remark.trim(),
      };
      if (!isContractIn.value) {
        payload.projectId = editingItem.value.projectId ?? props.projectId;
        payload.contractId = editingItem.value.contractId ?? props.contractId;
        payload.code = draft.code.trim() || undefined;
        payload.unit = draft.unit.trim();
        payload.quantity = Number(draft.quantity ?? 0);
        payload.unitPrice = Number(draft.unitPrice ?? 0);
      }
      await updatePricingItem(payload);
      syncEditingItemAfterSave();
      const savedPayload: PricingSavedPayload = {
        mode: 'edit',
        scopeType: isContractIn.value ? 'CONTRACT_IN' : 'CONTRACT_OUT',
        specMode: draft.specMode,
        category: draft.category,
        name: draft.name.trim(),
        material: draft.material.trim(),
        materialGrade: draft.materialGrade,
        connMethod: draft.connMethod.trim(),
        dn: draft.dn,
        status: draft.status,
      };
      message.success(
        isContractIn.value ? '合同内口径校准成功' : '合同外计价项修改成功',
      );
      emit('saved', savedPayload);
      return;
    }

    const savedPayload: PricingSavedPayload = {
      mode: 'create',
      scopeType: 'CONTRACT_OUT',
      specMode: draft.specMode,
      category: draft.category,
      name: draft.name.trim(),
      material: draft.material.trim(),
      materialGrade: draft.materialGrade,
      connMethod: draft.connMethod.trim(),
      dn: draft.dn,
      status: 0,
    };
    await createPricingItem({
      projectId: props.projectId,
      contractId: props.contractId,
      category: draft.category,
      specMode: draft.specMode,
      code: draft.code.trim() || undefined,
      name: draft.name.trim(),
      material: draft.material.trim(),
      materialGrade: draft.materialGrade,
      connMethod: draft.connMethod.trim(),
      dn: draft.dn,
      unit: draft.unit.trim(),
      quantity: Number(draft.quantity ?? 0),
      unitPrice: Number(draft.unitPrice ?? 0),
      description: draft.description.trim() || undefined,
      remark: draft.remark.trim(),
      status: 0,
    });
    message.success('合同外计价项新增成功');
    resetVolatileAfterCreate();
    emit('saved', savedPayload);
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '保存计价项失败'));
  } finally {
    saving.value = false;
  }
}

watch(
  () => props.contractId,
  (nextContractId) => {
    if (!isEditMode.value) {
      handleClearAll();
      return;
    }
    if (
      editingItem.value?.contractId &&
      nextContractId &&
      editingItem.value.contractId !== nextContractId
    ) {
      clearEditingSelection();
    }
  },
);

defineExpose({
  clearEditingSelection,
  openEdit,
  prefillFromFilters,
  resetToCreate,
});
</script>

<template>
  <Card size="small" class="inline-add-card border-primary/40 shadow-sm">
    <Spin :spinning="loading">
      <div class="mb-2 flex flex-wrap items-center justify-between gap-2">
        <div class="flex flex-wrap items-center gap-2">
          <span class="text-sm font-semibold">{{ headerTitle }}</span>
          <Tag
            v-if="isEditMode"
            :color="isContractIn ? 'blue' : 'orange'"
            class="mr-0"
          >
            {{ isContractIn ? '合同内' : '合同外' }}
          </Tag>
          <Tag color="blue" class="mr-0">{{ contractLabel }}</Tag>
        </div>

        <div class="flex flex-wrap items-center gap-2">
          <Tag v-if="duplicateFacet" color="error" class="mr-0">
            已存在同规格：{{ duplicateFacet.sampleCode || '已有项' }}（{{
              duplicateFacet.scopeType === 'CONTRACT_IN' ? '合同内' : '合同外'
            }}），禁止重复保存
          </Tag>
          <span v-else-if="isContractIn" class="text-xs text-blue-600">
            合同内已锁定编号/单位/数量/价格，绝不改动原合同清单
          </span>
          <Tag v-else-if="allStandardSpecFilled" color="success" class="mr-0">
            6 维规格唯一，可保存
          </Tag>
          <span
            v-else-if="!isAwaitingSelection"
            class="text-xs text-muted-foreground"
          >
            {{
              isStandard
                ? '统一口径必填：分类 / 名称 / 材质 / 牌号 / 连接方式 / DN / 单位 / 价格'
                : '非标必填：分类 / 名称 / 单位 / 价格 / 描述'
            }}
          </span>

          <template v-if="isEditMode && contractId">
            <Button size="small" @click="resetToCreate">切回新增</Button>
          </template>
          <template v-else-if="!isAwaitingSelection">
            <Button size="small" @click="handlePrefillCurrent">
              带入当前筛选
            </Button>
            <Button size="small" @click="handleClearAll">清空</Button>
          </template>
          <Button size="small" @click="emit('close')">收起</Button>
        </div>
      </div>

      <!-- 与上方主表列顺序严格对齐：编号 -> 分类 -> 名称 -> 材质 -> 牌号 -> 连接方式 -> DN -> 单位 -> 数量 -> 价格 -> 合价 -> 标签 -> 口径 -> 描述 -> 已计量 -> 状态 -> 备注 -->
      <div class="flex flex-wrap items-end gap-x-1.5 gap-y-2">
        <div class="w-[115px] max-w-[130px] shrink-0">
          <div class="mb-0.5 text-xs text-muted-foreground">编号</div>
          <Input
            v-model:value="draft.code"
            :disabled="isFieldsLocked || isContractIn"
            allow-clear
            placeholder="自动 JJ"
          />
        </div>

        <div class="w-[125px] max-w-[140px] shrink-0">
          <div class="mb-0.5 text-xs text-muted-foreground">
            分类 <span class="text-red-500">*</span>
          </div>
          <Select
            :value="draft.category"
            :options="PRICING_CATEGORY_OPTIONS"
            :disabled="isFieldsLocked"
            class="w-full"
            show-search
            option-filter-prop="label"
            placeholder="分类"
            @change="handleCategoryChange"
          />
        </div>

        <div class="w-[145px] max-w-[180px] shrink-0">
          <div class="mb-0.5 text-xs text-muted-foreground">
            名称 <span class="text-red-500">*</span>
          </div>
          <AutoComplete
            v-model:value="draft.name"
            :disabled="isFieldsLocked"
            :options="nameOptions"
            :filter-option="filterAutoCompleteOption"
            allow-clear
            class="w-full"
            placeholder="如：无缝钢管"
          />
        </div>

        <div class="w-[95px] max-w-[115px] shrink-0">
          <div class="mb-0.5 text-xs text-muted-foreground">
            材质
            <span v-if="isStandard && !isContractIn" class="text-red-500">*</span>
          </div>
          <AutoComplete
            v-model:value="draft.material"
            :disabled="isFieldsLocked"
            :options="materialOptions"
            :filter-option="filterAutoCompleteOption"
            allow-clear
            class="w-full"
            placeholder="碳钢/不锈钢"
          />
        </div>

        <div class="w-[95px] max-w-[115px] shrink-0">
          <div class="mb-0.5 text-xs text-muted-foreground">
            牌号
            <span v-if="isStandard && !isContractIn" class="text-red-500">*</span>
          </div>
          <AutoComplete
            v-model:value="draft.materialGrade"
            :disabled="isFieldsLocked"
            :options="materialGradeOptions"
            :filter-option="filterAutoCompleteOption"
            allow-clear
            class="w-full"
            placeholder="20# / 304"
            @blur="handleGradeBlur"
          />
        </div>

        <div class="w-[105px] max-w-[125px] shrink-0">
          <div class="mb-0.5 text-xs text-muted-foreground">
            连接方式
            <span v-if="isStandard && !isContractIn" class="text-red-500">*</span>
          </div>
          <AutoComplete
            v-model:value="draft.connMethod"
            :disabled="isFieldsLocked"
            :options="connMethodOptions"
            :filter-option="filterAutoCompleteOption"
            allow-clear
            class="w-full"
            placeholder="电弧焊等"
          />
        </div>

        <div class="w-[82px] max-w-[96px] shrink-0">
          <div class="mb-0.5 text-xs text-muted-foreground">
            DN
            <span v-if="isStandard && !isContractIn" class="text-red-500">*</span>
          </div>
          <AutoComplete
            v-model:value="draft.dn"
            :disabled="isFieldsLocked"
            :options="dnOptions"
            :filter-option="filterAutoCompleteOption"
            allow-clear
            class="w-full"
            placeholder="100mm"
            @blur="handleDnBlur"
          />
        </div>

        <div class="w-[74px] max-w-[88px] shrink-0">
          <div class="mb-0.5 text-xs text-muted-foreground">
            单位
            <span v-if="!isContractIn" class="text-red-500">*</span>
          </div>
          <AutoComplete
            v-model:value="draft.unit"
            :disabled="isFieldsLocked || isContractIn"
            :options="PRICING_UNIT_OPTIONS"
            :filter-option="filterAutoCompleteOption"
            allow-clear
            class="w-full"
            placeholder="米/件"
          />
        </div>

        <div class="w-[92px] max-w-[110px] shrink-0">
          <div class="mb-0.5 text-xs text-muted-foreground">数量</div>
          <InputNumber
            v-model:value="draft.quantity"
            :disabled="isFieldsLocked || isContractIn"
            class="w-full!"
            :min="0"
            :precision="1"
            :step="1"
            placeholder="0.0"
          />
        </div>

        <div class="w-[100px] max-w-[120px] shrink-0">
          <div class="mb-0.5 text-xs text-muted-foreground">
            价格 <span v-if="!isContractIn" class="text-red-500">*</span>
          </div>
          <InputNumber
            v-model:value="draft.unitPrice"
            :disabled="isFieldsLocked || isContractIn"
            class="w-full!"
            :min="0"
            :precision="2"
            :step="1"
            placeholder="单价(元)"
          />
        </div>

        <div class="w-[105px] max-w-[125px] shrink-0">
          <div class="mb-0.5 text-xs text-muted-foreground">合价</div>
          <Input :value="computedAmountText" disabled class="text-right" />
        </div>

        <div class="w-[78px] max-w-[88px] shrink-0">
          <div class="mb-0.5 text-xs text-muted-foreground">标签</div>
          <Input
            :value="
              isEditMode ? (isContractIn ? '合同内' : '合同外') : '合同外'
            "
            disabled
            class="text-center"
          />
        </div>

        <div class="w-[92px] max-w-[105px] shrink-0">
          <div class="mb-0.5 text-xs text-muted-foreground">口径</div>
          <Select
            v-model:value="draft.specMode"
            :disabled="isFieldsLocked"
            :options="PRICING_SPEC_MODE_OPTIONS"
            class="w-full"
          />
        </div>

        <div class="min-w-[180px] max-w-[260px] flex-1">
          <div class="mb-0.5 text-xs text-muted-foreground">
            描述
            <span v-if="!isStandard && !isContractIn" class="text-red-500">*</span>
          </div>
          <Input
            v-model:value="draft.description"
            :disabled="isFieldsLocked"
            allow-clear
            :placeholder="descriptionPreview"
          />
        </div>

        <div class="w-[82px] max-w-[96px] shrink-0">
          <div class="mb-0.5 text-xs text-muted-foreground">已计量</div>
          <Input :value="measuredQuantityText" disabled class="text-right" />
        </div>

        <div class="w-[82px] max-w-[96px] shrink-0">
          <div class="mb-0.5 text-xs text-muted-foreground">状态</div>
          <Select
            v-model:value="draft.status"
            :disabled="isFieldsLocked || !isEditMode"
            :options="PRICING_STATUS_OPTIONS"
            class="w-full"
          />
        </div>

        <div class="w-[130px] max-w-[160px] shrink-0">
          <div class="mb-0.5 text-xs text-muted-foreground">备注</div>
          <Input
            v-model:value="draft.remark"
            :disabled="isFieldsLocked"
            allow-clear
            placeholder="选填"
          />
        </div>

        <div class="flex shrink-0 items-center gap-1.5">
          <Button
            v-if="!isAwaitingSelection && (!isEditMode || canUpdate !== false)"
            type="primary"
            :loading="saving"
            :disabled="Boolean(duplicateFacet) || isFieldsLocked"
            @click="handleSave"
          >
            {{ saveButtonLabel }}
          </Button>
          <Popconfirm
            v-if="
              isEditMode &&
              !isContractIn &&
              editUnlocked &&
              canDelete &&
              editingItem?.id
            "
            :title="`确认删除合同外计价项 ${editingItem.code ?? ''} 吗？`"
            @confirm="emit('delete', editingItem.id!)"
          >
            <Button danger>删除</Button>
          </Popconfirm>
        </div>
      </div>
    </Spin>
  </Card>
</template>
