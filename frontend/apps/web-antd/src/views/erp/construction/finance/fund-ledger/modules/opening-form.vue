<script lang="ts" setup>
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Alert, message } from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenForm, z } from '#/adapter/form';
import { saveAccountOpening } from '#/api/erp/construction/finance';
import { getAccountSimpleList } from '#/api/erp/finance/account';

import { toDateString } from '../../owner-constants';

const emit = defineEmits(['success']);
const opening = ref<ErpConstructionFinanceApi.FundAccountOpening>();

const getTitle = computed(() => {
  return opening.value?.id ? '编辑账户期初' : '新增账户期初';
});

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 100,
  },
  wrapperClass: 'grid-cols-2',
  layout: 'horizontal',
  schema: [
    {
      fieldName: 'accountId',
      label: '付款账户',
      component: 'ApiSelect',
      componentProps: {
        api: getAccountSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择付款账户',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'openingDate',
      label: '期初日期',
      component: 'DatePicker',
      componentProps: {
        valueFormat: 'YYYY-MM-DD',
        format: 'YYYY-MM-DD',
        placeholder: '请选择期初日期',
      },
      rules: 'required',
    },
    {
      fieldName: 'openingBalance',
      label: '期初余额',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        precision: 2,
        step: 0.01,
        placeholder: '请输入期初余额，单位：元',
      },
      rules: z.number({ message: '期初余额不能为空' }),
    },
    {
      fieldName: 'remark',
      label: '备注',
      component: 'Textarea',
      componentProps: {
        placeholder: '请输入备注',
        rows: 2,
      },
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
      await saveAccountOpening({
        id: opening.value?.id,
        accountId: values.accountId,
        openingDate: values.openingDate,
        openingBalance: values.openingBalance,
        remark: values.remark,
      });
      await modalApi.close();
      emit('success');
      message.success('账户期初保存成功');
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      opening.value = undefined;
      return;
    }
    const data =
      modalApi.getData() as ErpConstructionFinanceApi.FundAccountOpening;
    opening.value = data?.id ? data : undefined;
    await formApi.reset();
    await formApi.setValues(
      data?.id
        ? {
            ...data,
            // 后端 LocalDate 为数组，DatePicker 需要 YYYY-MM-DD 字符串
            openingDate: toDateString(data.openingDate),
          }
        : {
            openingDate: dayjs().format('YYYY-MM-DD'),
          },
    );
  },
});
</script>

<template>
  <Modal :title="getTitle" class="w-1/2">
    <Alert
      class="mx-4 mb-3"
      type="info"
      show-icon
      message="期初日期须早于或等于该账户所有已过账收付款、转账与其他收支的业务日期；此后过账单据的业务日期也不能早于期初日期。"
    />
    <Form class="mx-4" />
  </Modal>
</template>
