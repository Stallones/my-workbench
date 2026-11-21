<script lang="ts" setup>
import type { FormType } from '../data';

import type { ErpOwnerSuppliedInApi } from '#/api/erp/stock/owner-supplied-in';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';
import { $t } from '@vben/locales';

import { message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import {
  createOwnerSuppliedIn,
  getOwnerSuppliedIn,
  updateOwnerSuppliedIn,
} from '#/api/erp/stock/owner-supplied-in';

import { useFormSchema } from '../data';
import ItemForm from './item-form.vue';

const emit = defineEmits(['success']);
const formData = ref<Partial<ErpOwnerSuppliedInApi.OwnerSuppliedIn>>({});
const formType = ref<FormType>('create');
const itemFormRef = ref<InstanceType<typeof ItemForm>>();

const getTitle = computed(() => {
  if (formType.value === 'create') {
    return $t('ui.actionTitle.create', ['甲供入库单']);
  } else if (formType.value === 'edit') {
    return $t('ui.actionTitle.edit', ['甲供入库单']);
  }
  return '甲供入库单详情';
});

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 120,
  },
  wrapperClass: 'grid-cols-3',
  layout: 'vertical',
  schema: useFormSchema(formType.value),
  showDefaultActions: false,
  handleValuesChange: (values, changedFields) => {
    if (changedFields.includes('projectId')) {
      formData.value = { ...formData.value, projectId: values.projectId };
    }
  },
});

/** 更新明细 */
function handleUpdateItems(items: ErpOwnerSuppliedInApi.OwnerSuppliedInItem[]) {
  formData.value = { ...formData.value, items };
  formApi.setValues({ items });
}

/** 更新合计数量 */
function handleUpdateTotalCount(totalCount: number) {
  formApi.setValues({ totalCount });
}

/** 创建或更新 */
const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    const itemFormInstance = Array.isArray(itemFormRef.value)
      ? itemFormRef.value[0]
      : itemFormRef.value;
    try {
      itemFormInstance?.validate();
    } catch (error: any) {
      message.error(error.message || '明细校验失败');
      return;
    }
    modalApi.lock();
    const data = (await formApi.getValues()) as
      | any
      | ErpOwnerSuppliedInApi.OwnerSuppliedInSaveReq;
    data.items = (formData.value.items || []).map((item: any) => ({
      id: formType.value === 'create' ? undefined : item.id,
      boqItemId: item.boqItemId || undefined,
      // 未选已有物料时按合同外甲供手填字段提交，由后端自动沉淀 OWNER_EXTRA 物料
      materialName: item.boqItemId ? undefined : item.materialName,
      spec: item.boqItemId ? undefined : item.spec,
      unit: item.boqItemId ? undefined : item.unit,
      category: item.boqItemId ? undefined : item.category || 'OTHER',
      count: item.count,
      remark: item.remark,
    }));
    if (data.fileUrl && Array.isArray(data.fileUrl)) {
      data.fileUrl = data.fileUrl.length > 0 ? data.fileUrl[0] : '';
    }
    try {
      await (formType.value === 'create'
        ? createOwnerSuppliedIn(data)
        : updateOwnerSuppliedIn(data));
      await modalApi.close();
      emit('success');
      message.success($t('ui.actionMessage.operationSuccess'));
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      formData.value = {};
      return;
    }
    const data = modalApi.getData() as { formType: FormType; id?: number };
    formType.value = data.formType;
    formApi.setDisabled(formType.value === 'detail');
    formApi.updateSchema(useFormSchema(formType.value));
    if (!data?.id) {
      return;
    }
    modalApi.lock();
    try {
      formData.value = await getOwnerSuppliedIn(data.id);
      await formApi.setValues(formData.value, false);
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal
    :title="getTitle"
    class="w-3/4"
    :close-on-click-modal="false"
    :show-confirm-button="formType !== 'detail'"
  >
    <Form class="mx-3">
      <template #items>
        <ItemForm
          ref="itemFormRef"
          :items="formData?.items"
          :disabled="formType === 'detail'"
          :project-id="formData?.projectId"
          @update:items="handleUpdateItems"
          @update:total-count="handleUpdateTotalCount"
        />
      </template>
    </Form>
  </Modal>
</template>
