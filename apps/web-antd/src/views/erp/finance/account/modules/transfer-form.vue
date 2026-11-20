<script lang="ts" setup>
import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenForm, z } from '#/adapter/form';
import {
  createAccountTransfer,
  getAccountSimpleList,
} from '#/api/erp/finance/account';

const emit = defineEmits(['success']);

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
      fieldName: 'fromAccountId',
      label: '转出账户',
      component: 'ApiSelect',
      componentProps: {
        api: getAccountSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择转出账户',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'toAccountId',
      label: '转入账户',
      component: 'ApiSelect',
      componentProps: {
        api: getAccountSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择转入账户',
      },
      dependencies: {
        triggerFields: ['fromAccountId'],
        rules: (values) =>
          z
            .number({ message: '请选择转入账户' })
            .refine(
              (value) => value !== values.fromAccountId,
              '转入账户不能与转出账户相同',
            ),
      },
    },
    {
      fieldName: 'transferDate',
      label: '转账日期',
      component: 'DatePicker',
      componentProps: {
        valueFormat: 'YYYY-MM-DD',
        format: 'YYYY-MM-DD',
        placeholder: '请选择转账日期',
      },
      rules: 'required',
    },
    {
      fieldName: 'amount',
      label: '金额',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        precision: 2,
        step: 0.01,
        min: 0.01,
        placeholder: '请输入转账金额，单位：元',
      },
      rules: z
        .number({ message: '转账金额不能为空' })
        .positive('转账金额必须大于 0'),
    },
    {
      fieldName: 'remark',
      label: '备注',
      component: 'Textarea',
      componentProps: {
        rows: 2,
        placeholder: '请输入备注',
      },
      formItemClass: 'col-span-2',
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
      await createAccountTransfer({
        fromAccountId: values.fromAccountId,
        toAccountId: values.toAccountId,
        transferDate: values.transferDate,
        amount: values.amount,
        remark: values.remark,
      });
      await modalApi.close();
      emit('success');
      message.success('转账成功');
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      return;
    }
    await formApi.reset();
    await formApi.setValues({
      transferDate: dayjs().format('YYYY-MM-DD'),
    });
  },
});
</script>

<template>
  <Modal title="新增转账" class="w-1/2">
    <Form class="mx-4" />
  </Modal>
</template>
