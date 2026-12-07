<script lang="ts" setup>
import type { PricingFacetFieldKey } from '../data';

import type { ErpConstructionPricingApi } from '#/api/erp/construction/pricing';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Alert, message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import {
  createPricingItem,
  getPricingItem,
  updatePricingItem,
} from '#/api/erp/construction/pricing';
import { $t } from '#/locales';
import { fetchDefaultProjectId } from '#/views/erp/construction/shared/use-default-project';

import {
  buildAutoCompleteOptions,
  findDuplicateStandardFacet,
  getDefaultSpecMode,
  getErrorMessage,
  normalizePricingDn,
  normalizePricingGrade,
  useFormSchema,
} from '../data';

const emit = defineEmits(['success']);
const pricingItem = ref<ErpConstructionPricingApi.PricingItem>();
const modalFacets = ref<ErpConstructionPricingApi.PricingFacet[]>([]);
const duplicateWarning = ref('');
const initializing = ref(false);

const isContractIn = computed(
  () => pricingItem.value?.scopeType === 'CONTRACT_IN',
);

const getTitle = computed(() => {
  if (!pricingItem.value?.id) {
    return '新增合同外计价项';
  }
  return isContractIn.value
    ? `校准合同内口径 - ${pricingItem.value.code ?? ''}`
    : `编辑合同外计价项 - ${pricingItem.value.code ?? ''}`;
});

function refreshDuplicateWarning(values: Record<string, unknown>) {
  const candidate = {
    category: values.category as string | undefined,
    specMode: values.specMode as string | undefined,
    name: values.name as string | undefined,
    material: values.material as string | undefined,
    materialGrade: values.materialGrade as string | undefined,
    connMethod: values.connMethod as string | undefined,
    dn: values.dn as string | undefined,
  };
  const dup = findDuplicateStandardFacet(modalFacets.value, candidate);
  if (!dup) {
    duplicateWarning.value = '';
    return;
  }
  const current = pricingItem.value;
  const sameAsOriginal =
    current &&
    current.specMode === 'STANDARD' &&
    current.category === candidate.category &&
    (current.name ?? '').trim() === (candidate.name ?? '').trim() &&
    (current.material ?? '').trim() === (candidate.material ?? '').trim() &&
    normalizePricingGrade(current.materialGrade) ===
      normalizePricingGrade(candidate.materialGrade) &&
    (current.connMethod ?? '').trim() === (candidate.connMethod ?? '').trim() &&
    normalizePricingDn(current.dn) === normalizePricingDn(candidate.dn);
  if (sameAsOriginal && Number(dup.count ?? 0) <= 1) {
    duplicateWarning.value = '';
    return;
  }
  const scopeLabel = dup.scopeType === 'CONTRACT_IN' ? '合同内' : '合同外';
  duplicateWarning.value = `同合同下已存在相同统一口径规格（编号：${dup.sampleCode || '已有项'}，${scopeLabel}），保存将被拦截`;
}

function getFieldFacetOptions(
  key: PricingFacetFieldKey,
  values: Record<string, unknown>,
) {
  return buildAutoCompleteOptions(
    modalFacets.value,
    values.category as string | undefined,
    {
      name: values.name as string | undefined,
      material: values.material as string | undefined,
      materialGrade: values.materialGrade as string | undefined,
      connMethod: values.connMethod as string | undefined,
      dn: values.dn as string | undefined,
    },
    key,
  );
}

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 96,
  },
  wrapperClass: 'grid-cols-2',
  layout: 'horizontal',
  schema: useFormSchema(getFieldFacetOptions),
  showDefaultActions: false,
  handleValuesChange: (values, changedFields) => {
    if (initializing.value) {
      return;
    }
    if (changedFields.includes('projectId')) {
      void formApi.setValues({ contractId: undefined });
    }
    if (changedFields.includes('category') && values.category) {
      void formApi.setValues({
        specMode: getDefaultSpecMode(String(values.category)),
      });
    }
    refreshDuplicateWarning(values);
  },
});

const [Modal, modalApi] = useVbenModal({
  class: 'w-3/5',
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    const values = (await formApi.getValues()) as Record<string, unknown>;
    refreshDuplicateWarning(values);
    if (duplicateWarning.value) {
      message.warning(duplicateWarning.value);
      return;
    }
    const payload: ErpConstructionPricingApi.PricingItemSaveReq = {
      category: String(values.category ?? ''),
      specMode: String(values.specMode ?? '') || undefined,
      name: String(values.name ?? '').trim(),
      material: String(values.material ?? '').trim(),
      materialGrade: normalizePricingGrade(
        values.materialGrade as string | undefined,
      ),
      connMethod: String(values.connMethod ?? '').trim(),
      dn: normalizePricingDn(values.dn as string | undefined),
      description: String(values.description ?? '').trim(),
      status: Number(values.status ?? 0),
      remark: String(values.remark ?? '').trim(),
    };
    if (pricingItem.value?.id) {
      payload.id = pricingItem.value.id;
    }
    // 合同外允许全字段保存；合同内锁定项目、合同、编号、单位、数量及单价不发送修改
    if (!isContractIn.value) {
      payload.projectId = Number(values.projectId);
      payload.contractId = Number(values.contractId);
      payload.code = String(values.code ?? '').trim() || undefined;
      payload.unit = String(values.unit ?? '').trim();
      payload.quantity = Number(values.quantity ?? 0);
      payload.unitPrice = Number(values.unitPrice ?? 0);
    }
    modalApi.lock();
    try {
      await (pricingItem.value?.id
        ? updatePricingItem(payload)
        : createPricingItem(payload));
      await modalApi.close();
      emit('success');
      message.success($t('ui.actionMessage.operationSuccess'));
    } catch (error: unknown) {
      message.error(getErrorMessage(error, '保存计价项失败'));
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      pricingItem.value = undefined;
      duplicateWarning.value = '';
      return;
    }
    const data =
      (modalApi.getData() as
        | undefined
        | {
            contractId?: number;
            facets?: ErpConstructionPricingApi.PricingFacet[];
            id?: number;
            projectId?: number;
          }) ?? {};
    modalFacets.value = data.facets ?? [];
    duplicateWarning.value = '';
    if (!data.id) {
      pricingItem.value = undefined;
      initializing.value = true;
      try {
        await formApi.reset();
        const projectId = data.projectId ?? (await fetchDefaultProjectId());
        await formApi.setValues({
          scopeType: 'CONTRACT_OUT',
          projectId,
          contractId: data.projectId ? data.contractId : undefined,
          category: 'LOW_PRESSURE_PIPE',
          specMode: 'STANDARD',
          status: 0,
        });
      } finally {
        initializing.value = false;
      }
      return;
    }
    modalApi.lock();
    initializing.value = true;
    try {
      pricingItem.value = await getPricingItem(data.id);
      await formApi.reset();
      await formApi.setValues({
        id: pricingItem.value.id,
        scopeType: pricingItem.value.scopeType,
        projectId: pricingItem.value.projectId,
        contractId: pricingItem.value.contractId,
        category: pricingItem.value.category,
        specMode: pricingItem.value.specMode,
        code: pricingItem.value.code,
        name: pricingItem.value.name,
        material: pricingItem.value.material,
        materialGrade: pricingItem.value.materialGrade,
        connMethod: pricingItem.value.connMethod,
        dn: pricingItem.value.dn,
        unit: pricingItem.value.unit,
        quantity: Number(pricingItem.value.quantity ?? 0),
        unitPrice: Number(pricingItem.value.unitPrice ?? 0),
        status: pricingItem.value.status ?? 0,
        description: pricingItem.value.description,
        remark: pricingItem.value.remark,
      });
    } catch (error: unknown) {
      message.error(getErrorMessage(error, '加载计价项失败'));
      await modalApi.close();
    } finally {
      initializing.value = false;
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal :title="getTitle">
    <Alert
      v-if="isContractIn"
      class="mx-4 mb-3"
      type="info"
      show-icon
      message="合同内计价项已锁定编号、单位、合同数量与单价，且绝不改动原始「合同清单」；此处仅校准分类、口径、材质/牌号、连接方式、DN 与描述。"
    />
    <Alert
      v-if="duplicateWarning"
      class="mx-4 mb-3"
      type="warning"
      show-icon
      :message="duplicateWarning"
    />
    <Form class="mx-4" />
  </Modal>
</template>
