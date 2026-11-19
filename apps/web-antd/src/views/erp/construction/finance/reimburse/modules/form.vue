<script lang="ts" setup>
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenForm } from '#/adapter/form';
import {
  createReimburse,
  getReimburse,
  updateReimburse,
} from '#/api/erp/construction/finance';
import { $t } from '#/locales';

import { toDateString } from '../../owner-constants';
import { useReimburseFormSchema } from '../data';
import ItemGrid from './item-grid.vue';

interface ReimburseFormData {
  defaultPayWithSalary?: boolean;
  fixedExpenseCategory?: string;
  id?: number;
}

const emit = defineEmits(['success']);
const formData = ref<ErpConstructionFinanceApi.Reimburse>();
const config = ref<ReimburseFormData>({});
const initializing = ref(false);
const payWithSalary = ref(false);
const initialItems = ref<ErpConstructionFinanceApi.ReimburseItem[]>([]);
const itemGridRef = ref<InstanceType<typeof ItemGrid>>();

const getTitle = computed(() => {
  return formData.value?.id
    ? $t('ui.actionTitle.edit', ['报销单'])
    : $t('ui.actionTitle.create', ['报销单']);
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
  schema: useReimburseFormSchema(),
  showDefaultActions: false,
  handleValuesChange: (values, changedFields) => {
    if (changedFields.includes('payWithSalary')) {
      payWithSalary.value = Boolean(values.payWithSalary);
    }
    if (initializing.value) {
      return;
    }
    if (changedFields.includes('applicantType')) {
      formApi.setValues({
        applicantId: undefined,
        applicantIdOther: undefined,
      });
    }
  },
});

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    const values = await formApi.getValues();
    if (values.payWithSalary) {
      if (values.applicantType !== 'WORKER') {
        message.error('随工资发放时，申请人类型必须为工人');
        return;
      }
      if (!values.projectId) {
        message.error('随工资发放时，项目必填');
        return;
      }
    }
    try {
      itemGridRef.value?.validate();
    } catch (error: any) {
      message.error(error.message || '报销明细校验失败');
      return;
    }
    modalApi.lock();
    try {
      const items = itemGridRef.value?.getItems() ?? [];
      const data: ErpConstructionFinanceApi.ReimburseSaveReq = {
        applicantType: values.applicantType,
        applicantId:
          values.applicantType === 'OTHER'
            ? values.applicantIdOther
            : values.applicantId,
        projectId: values.projectId,
        reimburseDate: values.reimburseDate,
        payWithSalary: Boolean(values.payWithSalary),
        loanOffsetAmount: values.loanOffsetAmount ?? 0,
        remark: values.remark,
        items,
      };
      if (formData.value?.id) {
        data.id = formData.value.id;
        await updateReimburse(data);
      } else {
        await createReimburse(data);
      }
      await modalApi.close();
      emit('success');
      message.success($t('ui.actionMessage.operationSuccess'));
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      formData.value = undefined;
      config.value = {};
      initialItems.value = [];
      payWithSalary.value = false;
      return;
    }
    const data = modalApi.getData() as ReimburseFormData;
    config.value = data ?? {};
    if (!data?.id) {
      formData.value = undefined;
      initializing.value = true;
      try {
        await formApi.reset();
        await formApi.setValues({
          payWithSalary: Boolean(data?.defaultPayWithSalary),
          reimburseDate: dayjs().format('YYYY-MM-DD'),
        });
      } finally {
        initializing.value = false;
      }
      payWithSalary.value = Boolean(data?.defaultPayWithSalary);
      initialItems.value = [
        {
          expenseCategory: data?.fixedExpenseCategory ?? 'MISC',
          amount: 0,
          taxAmount: 0,
          costCodeId: 0,
        },
      ];
      return;
    }
    modalApi.lock();
    try {
      formData.value = await getReimburse(data.id);
      initializing.value = true;
      await formApi.setValues({
        ...formData.value,
        applicantIdOther:
          formData.value.applicantType === 'OTHER'
            ? formData.value.applicantId
            : undefined,
        // 后端 LocalDate 为数组，DatePicker 需要 YYYY-MM-DD 字符串
        reimburseDate: toDateString(formData.value.reimburseDate),
      });
      initialItems.value = formData.value.items ?? [];
      payWithSalary.value = Boolean(formData.value.payWithSalary);
    } finally {
      initializing.value = false;
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal :title="getTitle" class="w-3/4">
    <Form class="mx-3">
      <template #items>
        <ItemGrid
          ref="itemGridRef"
          :fixed-expense-category="config.fixedExpenseCategory"
          :items="initialItems"
          :pay-with-salary="payWithSalary"
        />
      </template>
    </Form>
  </Modal>
</template>
