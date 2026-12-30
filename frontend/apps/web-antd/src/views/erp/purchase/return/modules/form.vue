<script lang="ts" setup>
// oxlint-disable unicorn/no-nested-ternary
import type { FormType } from '../data';

import type { ErpPurchaseInApi } from '#/api/erp/purchase/in';
import type { ErpPurchaseReturnApi } from '#/api/erp/purchase/return';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';
import { $t } from '@vben/locales';

import { message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import { getAccountSimpleList } from '#/api/erp/finance/account';
import {
  createPurchaseReturn,
  getPurchaseReturn,
  updatePurchaseReturn,
} from '#/api/erp/purchase/return';
import { applyDefaultProjectToForm } from '#/views/erp/construction/shared/use-default-project';

import ProofImageUpload from '../../shared/proof-image-upload.vue';
import { useFormSchema } from '../data';
import ItemForm from './item-form.vue';
import PurchaseInSelect from './purchase-in-select.vue';

const emit = defineEmits(['success']);
const formData = ref<
  ErpPurchaseReturnApi.PurchaseReturn & {
    accountId?: number;
    discountPercent?: number;
    fileUrl?: string;
    proofImages?: string[];
    purchaseIn?: ErpPurchaseInApi.PurchaseIn;
    orderId?: number;
    orderNo?: string;
    supplierId?: number;
  }
>({
  id: undefined,
  no: undefined,
  accountId: undefined,
  returnTime: undefined,
  remark: undefined,
  fileUrl: undefined,
  proofImages: [],
  discountPercent: 0,
  supplierId: undefined,
  discountPrice: 0,
  totalPrice: 0,
  otherPrice: 0,
  items: [],
});
const formType = ref<FormType>('create'); // 表单类型：'create' | 'edit' | 'detail'
const itemFormRef = ref<InstanceType<typeof ItemForm>>();

const getTitle = computed(() =>
  formType.value === 'create'
    ? $t('ui.actionTitle.create', ['采购退货'])
    : formType.value === 'edit'
      ? $t('ui.actionTitle.edit', ['采购退货'])
      : '采购退货详情',
);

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
    // 目的：同步到 item-form 组件，触发整体的价格计算
    if (formData.value) {
      if (changedFields.includes('otherPrice')) {
        formData.value.otherPrice = values.otherPrice;
      }
      if (changedFields.includes('discountPercent')) {
        formData.value.discountPercent = values.discountPercent;
      }
    }
  },
});

/** 更新采购退货项 */
function handleUpdateItems(items: ErpPurchaseReturnApi.PurchaseReturnItem[]) {
  formData.value.items = items;
  formApi.setValues({
    items,
  });
}

/** 更新其他费用 */
function handleUpdateOtherPrice(otherPrice: number) {
  formApi.setValues({
    otherPrice,
  });
}

/** 更新优惠金额 */
function handleUpdateDiscountPrice(discountPrice: number) {
  formApi.setValues({
    discountPrice,
  });
}

/** 更新总金额 */
function handleUpdateTotalPrice(totalPrice: number) {
  formApi.setValues({
    totalPrice,
  });
}

/** 选择原采购入库单 */
function handleUpdatePurchaseIn(purchaseIn: ErpPurchaseInApi.PurchaseIn) {
  formData.value = {
    ...formData.value,
    orderId: purchaseIn.orderId,
    orderNo: purchaseIn.no!,
    supplierId: purchaseIn.supplierId!,
    accountId: purchaseIn.accountId!,
    projectId: purchaseIn.projectId,
    contractId: purchaseIn.contractId,
    warehouseId: purchaseIn.warehouseId,
    arrivalDate: purchaseIn.arrivalDate,
    truckNo: purchaseIn.truckNo,
    remark: purchaseIn.remark!,
    discountPercent: purchaseIn.discountPercent!,
    fileUrl: purchaseIn.fileUrl!,
    proofImages:
      purchaseIn.proofImages && purchaseIn.proofImages.length > 0
        ? [...purchaseIn.proofImages]
        : purchaseIn.fileUrl
          ? [purchaseIn.fileUrl]
          : [],
  };
  // 将以原采购入库行为基础生成退货行（需指定 sourcePurchaseInItemId）
  formData.value.items = (purchaseIn.items || [])
    .filter((item) => (item.count ?? 0) > 0)
    .map((item) => ({
      id: undefined,
      orderItemId: item.orderItemId,
      sourcePurchaseInItemId: item.id,
      warehouseId: purchaseIn.warehouseId,
      catalogId: item.catalogId,
      boqItemId: item.boqItemId,
      itemCode: item.itemCode,
      itemName: item.itemName,
      spec: item.spec,
      unit: item.unit,
      purchasePrice: item.purchasePrice,
      count: item.count,
      taxPercent: item.taxPercent,
      remark: item.remark,
      inCount: item.count,
    })) as ErpPurchaseReturnApi.PurchaseReturnItem[];
  formApi.setValues(formData.value, false);
}

/** 创建或更新采购退货 */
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
      itemFormInstance.validate();
    } catch (error: any) {
      message.error(error.message || '子表单验证失败');
      return;
    }

    modalApi.lock();
    // 提交表单
    const data =
      (await formApi.getValues()) as ErpPurchaseReturnApi.PurchaseReturn;
    data.proofImages = [...(formData.value.proofImages ?? [])];
    data.fileUrl = data.proofImages[0] || undefined;
    try {
      await (formType.value === 'create'
        ? createPurchaseReturn(data)
        : updatePurchaseReturn(data));
      // 关闭并提示
      await modalApi.close();
      emit('success');
      message.success($t('ui.actionMessage.operationSuccess'));
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      formData.value = {} as ErpPurchaseReturnApi.PurchaseReturn;
      return;
    }
    // 加载数据
    const data = modalApi.getData() as { formType: FormType; id?: number };
    formType.value = data.formType;
    formApi.setDisabled(formType.value === 'detail');
    formApi.updateSchema(useFormSchema(formType.value));
    if (!data || !data.id) {
      // 新增时，默认选中账户与默认项目
      const accountList = await getAccountSimpleList();
      const defaultAccount = accountList.find((item) => item.defaultStatus);
      if (defaultAccount) {
        await formApi.setValues({ accountId: defaultAccount.id });
      }
      await applyDefaultProjectToForm(formApi);
      return;
    }
    modalApi.lock();
    try {
      const detail = await getPurchaseReturn(data.id);
      formData.value = {
        ...detail,
        proofImages:
          detail.proofImages && detail.proofImages.length > 0
            ? [...detail.proofImages]
            : detail.fileUrl
              ? [detail.fileUrl]
              : [],
      };
      // 设置到 values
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
          :discount-percent="formData?.discountPercent ?? 0"
          :other-price="formData?.otherPrice ?? 0"
          @update:items="handleUpdateItems"
          @update:discount-price="handleUpdateDiscountPrice"
          @update:other-price="handleUpdateOtherPrice"
          @update:total-price="handleUpdateTotalPrice"
        />
      </template>
      <template #orderNo>
        <PurchaseInSelect
          :in-no="formData?.orderNo"
          :disabled="formType === 'detail'"
          @update:in="handleUpdatePurchaseIn"
        />
      </template>
      <template #fileUrl>
        <ProofImageUpload
          :model-value="formData?.proofImages ?? []"
          :disabled="formType === 'detail'"
          @update:model-value="
            (urls) => {
              formData.proofImages = urls;
              formData.fileUrl = urls[0] || undefined;
            }
          "
        />
      </template>
    </Form>
  </Modal>
</template>
