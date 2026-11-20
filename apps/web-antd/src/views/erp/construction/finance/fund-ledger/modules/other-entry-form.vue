<script lang="ts" setup>
import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenForm, z } from '#/adapter/form';
import { createOtherEntry } from '#/api/erp/construction/finance';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getAccountSimpleList } from '#/api/erp/finance/account';

import { toDateString } from '../../owner-constants';

interface OtherEntryFormData {
  /** 预填方向：IN 其他收入 / OUT 其他支出 */
  direction?: 'IN' | 'OUT';
}

const emit = defineEmits(['success']);

const direction = ref<'IN' | 'OUT'>('IN');

const getTitle = computed(() =>
  direction.value === 'IN' ? '登记其他收入' : '登记其他支出',
);

/** 方向选项 */
const DIRECTION_OPTIONS = [
  { label: '其他收入', value: 'IN' },
  { label: '其他支出', value: 'OUT' },
];

/** 常用类别（可输入自定义类别） */
const CATEGORY_OPTIONS = [
  { label: '利息收入', value: '利息收入' },
  { label: '租金收入', value: '租金收入' },
  { label: '废料收入', value: '废料收入' },
  { label: '补贴收入', value: '补贴收入' },
  { label: '办公费', value: '办公费' },
  { label: '招待费', value: '招待费' },
  { label: '差旅费', value: '差旅费' },
  { label: '材料杂费', value: '材料杂费' },
  { label: '手续费', value: '手续费' },
  { label: '其他', value: '其他' },
];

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
      fieldName: 'direction',
      label: '类型',
      component: 'Select',
      componentProps: {
        options: DIRECTION_OPTIONS,
        placeholder: '请选择类型',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'accountId',
      label: '账户',
      component: 'ApiSelect',
      componentProps: {
        api: getAccountSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择收付款账户',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'entryDate',
      label: '发生日期',
      component: 'DatePicker',
      componentProps: {
        valueFormat: 'YYYY-MM-DD',
        format: 'YYYY-MM-DD',
        placeholder: '请选择发生日期',
      },
      rules: 'required',
    },
    {
      fieldName: 'category',
      label: '类别',
      component: 'AutoComplete',
      componentProps: {
        options: CATEGORY_OPTIONS,
        allowClear: true,
        placeholder: '请选择或输入类别',
      },
      rules: 'required',
    },
    {
      fieldName: 'amount',
      label: '金额',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 0.01,
        placeholder: '请输入金额，单位：元',
      },
      rules: z.number({ message: '金额不能为空' }).gt(0, '金额必须大于 0'),
    },
    {
      fieldName: 'projectId',
      label: '项目',
      component: 'ApiSelect',
      componentProps: {
        api: getProjectSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择项目（可空）',
      },
    },
    {
      fieldName: 'counterparty',
      label: '对方',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: '请输入对方名称',
      },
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
  handleValuesChange: (values, changedFields) => {
    if (changedFields.includes('direction') && values.direction) {
      direction.value = values.direction;
    }
  },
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
      await createOtherEntry({
        direction: values.direction,
        accountId: values.accountId,
        entryDate: toDateString(values.entryDate) ?? values.entryDate,
        category: values.category,
        amount: Number(values.amount ?? 0),
        projectId: values.projectId || undefined,
        counterparty: values.counterparty || undefined,
        remark: values.remark || undefined,
      });
      await modalApi.close();
      emit('success');
      message.success('登记成功');
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      direction.value = 'IN';
      return;
    }
    const data = (modalApi.getData() as OtherEntryFormData) ?? {};
    const presetDirection = data.direction === 'OUT' ? 'OUT' : 'IN';
    direction.value = presetDirection;
    await formApi.reset();
    await formApi.setValues({
      direction: presetDirection,
      entryDate: dayjs().format('YYYY-MM-DD'),
    });
  },
});
</script>

<template>
  <Modal :title="getTitle" class="w-1/2">
    <Form class="mx-4" />
  </Modal>
</template>
