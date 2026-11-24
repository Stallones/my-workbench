<script lang="ts" setup>
import type { FormType } from '../data';

import type { ErpPurchaseInApi } from '#/api/erp/purchase/in';
import type { ErpPurchaseOrderApi } from '#/api/erp/purchase/order';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';
import { $t } from '@vben/locales';

import { message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import { getAccountSimpleList } from '#/api/erp/finance/account';
import {
  createPurchaseIn,
  getPurchaseIn,
  updatePurchaseIn,
} from '#/api/erp/purchase/in';
import { getPurchaseOrder } from '#/api/erp/purchase/order';
import { applyDefaultProjectToForm } from '#/views/erp/construction/shared/use-default-project';

import { useFormSchema } from '../data';
import ItemForm from './item-form.vue';
import PurchaseOrderSelect from './purchase-order-select.vue';

const emit = defineEmits(['success']);
const formData = ref<
  ErpPurchaseInApi.PurchaseIn & {
    accountId?: number;
    customerId?: number;
    discountPercent?: number;
    fileUrl?: string;
    order?: ErpPurchaseOrderApi.PurchaseOrder;
    orderId?: number;
    orderNo?: string;
  }
>({
  id: undefined,
  no: undefined,
  accountId: undefined,
  inTime: undefined,
  remark: undefined,
  fileUrl: undefined,
  discountPercent: 0,
  supplierId: undefined,
  discountPrice: 0,
  totalPrice: 0,
  otherPrice: 0,
  items: [],
});
const formType = ref<FormType>('create'); // 表单类型：'create' | 'edit' | 'detail'
const itemFormRef = ref<InstanceType<typeof ItemForm>>();

const getTitle = computed(() => {
  if (formType.value === 'create') {
    return $t('ui.actionTitle.create', ['采购入库']);
  } else if (formType.value === 'edit') {
    return '核验编辑采购入库';
  } else {
    return '采购入库详情';
  }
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

/** 更新采购入库项 */
const handleUpdateItems = (items: ErpPurchaseInApi.PurchaseInItem[]) => {
  formData.value.items = items;
  formApi.setValues({
    items,
  });
};

/** 更新其他费用 */
const handleUpdateOtherPrice = (otherPrice: number) => {
  formApi.setValues({
    otherPrice,
  });
};

/** 更新优惠金额 */
const handleUpdateDiscountPrice = (discountPrice: number) => {
  formApi.setValues({
    discountPrice,
  });
};

/** 更新总金额 */
const handleUpdateTotalPrice = (totalPrice: number) => {
  formApi.setValues({
    totalPrice,
  });
};

/** 选择采购订单 */
const handleUpdateOrder = (order: ErpPurchaseOrderApi.PurchaseOrder) => {
  formData.value = {
    ...formData.value,
    orderId: order.id,
    orderNo: order.no!,
    supplierId: order.supplierId!,
    accountId: order.accountId!,
    projectId: order.projectId,
    contractId: order.contractId,
    warehouseId: order.warehouseId,
    arrivalDate: order.arrivalDate,
    truckNo: order.truckNo,
    invoiceType: order.invoiceType,
    invoiceNo: '',
    invoiceDate: undefined,
    invoiceFileUrl: '',
    remark: order.remark!,
    discountPercent: order.discountPercent!,
    fileUrl: order.fileUrl!,
  };
  // 将订单项设置到入库单项：可入库数量 = 订单数量 - 已入库数量
  formData.value.items = (order.items || [])
    .map((item) => {
      const totalCount = item.count ?? 0;
      const inCount = item.inCount ?? 0;
      return {
        ...item,
        id: undefined,
        orderItemId: item.id,
        warehouseId: order.warehouseId,
        totalCount,
        inCount,
        count: totalCount - inCount,
      };
    })
    .filter(
      (item) => (item.count ?? 0) > 0,
    ) as ErpPurchaseInApi.PurchaseInItem[];
  formApi.setValues(formData.value, false);
};

/** 创建或更新采购入库 */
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
    const values = (await formApi.getValues()) as Record<string, any>;
    if (Array.isArray(values.invoiceFileUrl)) {
      values.invoiceFileUrl =
        values.invoiceFileUrl.length > 0 ? values.invoiceFileUrl[0] : '';
    }
    const data = values as ErpPurchaseInApi.PurchaseIn;
    try {
      await (formType.value === 'create'
        ? createPurchaseIn(data)
        : updatePurchaseIn(data));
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
      formData.value = {} as ErpPurchaseInApi.PurchaseIn;
      return;
    }
    // 加载数据
    const data = modalApi.getData() as {
      formType: FormType;
      id?: number;
      orderId?: number;
    };
    formType.value = data.formType;
    formApi.setDisabled(formType.value === 'detail');
    formApi.updateSchema(useFormSchema(formType.value));
    if (!data || !data.id) {
      // 新增时，默认选中账户
      const accountList = await getAccountSimpleList();
      const defaultAccount = accountList.find((item) => item.defaultStatus);
      if (defaultAccount) {
        await formApi.setValues({ accountId: defaultAccount.id });
      }
      // 采购订单“一键入库”：带入订单表头与可入库明细
      if (data?.orderId) {
        modalApi.lock();
        try {
          const order = await getPurchaseOrder(data.orderId);
          handleUpdateOrder(order);
        } finally {
          modalApi.unlock();
        }
      } else {
        await applyDefaultProjectToForm(formApi);
      }
      return;
    }
    modalApi.lock();
    try {
      formData.value = await getPurchaseIn(data.id);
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
        <PurchaseOrderSelect
          :order-no="formData?.orderNo"
          :disabled="formType !== 'create'"
          @update:order="handleUpdateOrder"
        />
      </template>
    </Form>
  </Modal>
</template>
