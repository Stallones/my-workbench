<script lang="ts" setup>
import type { ErpStockLedgerApi } from '#/api/erp/stock/ledger';

import { ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { useVbenForm, z } from '#/adapter/form';
import { correctMeasurementConsumption } from '#/api/erp/construction/owner-finance';

const emit = defineEmits(['success']);

const currentRow = ref<Partial<ErpStockLedgerApi.Consumption>>({});

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 100,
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
        placeholder: '请输入更正后的绝对消耗数量，0 表示取消该行',
      },
      rules: z.number({ message: '请输入更正后数量' }).min(0, '数量不能为负'),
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

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    modalApi.lock();
    try {
      const values = await formApi.getValues();
      await correctMeasurementConsumption({
        consumptionId: currentRow.value.id!,
        quantity: values.quantity,
        reason: values.reason,
      });
      await modalApi.close();
      emit('success');
      message.success('消耗更正成功');
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      currentRow.value = {};
      return;
    }
    const data = modalApi.getData() as {
      row?: ErpStockLedgerApi.Consumption;
    };
    currentRow.value = data?.row ?? {};
    await formApi.reset();
    await formApi.setValues({
      itemName: `${currentRow.value.itemCode || ''} ${
        currentRow.value.itemName || ''
      }`.trim(),
      oldQuantity: String(currentRow.value.quantity ?? ''),
      quantity: Number(currentRow.value.quantity ?? 0),
      reason: '',
    });
  },
});
</script>

<template>
  <Modal title="材料消耗更正（管理员）" class="w-1/2">
    <div class="text-warning mx-4 mb-3 text-sm">
      仅更正已审定计量填错的消耗数量，生成 104
      更正流水，不改计量金额/应收；更正后该计量单不允许作废。
    </div>
    <Form class="mx-4" />
  </Modal>
</template>
