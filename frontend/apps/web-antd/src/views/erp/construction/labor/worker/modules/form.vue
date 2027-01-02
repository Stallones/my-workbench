<script lang="ts" setup>
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { computed, nextTick, onMounted, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import {
  createWorker,
  getWorker,
  getWorkTypeSimpleList,
  updateWorker,
} from '#/api/erp/construction/labor';
import { $t } from '#/locales';
import { useBankBranchCascade } from '#/views/erp/shared/bank-branch-cascade';

import { toDateString } from '../../constants';
import { useFormSchema } from '../data';

const emit = defineEmits(['success']);
const formData = ref<ErpConstructionLaborApi.Worker>();
const workTypeOptions = ref<ErpConstructionLaborApi.WorkType[]>([]);
/** 回填表单时避免触发工种联动覆盖已有工价 */
const initializing = ref(false);

const getTitle = computed(() => {
  return formData.value?.id
    ? $t('ui.actionTitle.edit', ['工人'])
    : $t('ui.actionTitle.create', ['工人']);
});

/** 判断后端是否返回了脱敏值（含 *） */
function isMasked(value?: string) {
  return typeof value === 'string' && value.includes('*');
}

let formApiRef: ReturnType<typeof useVbenForm>[1];
const bankCascade = useBankBranchCascade(() => formApiRef, { initializing });

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 100,
  },
  wrapperClass: 'grid-cols-2',
  layout: 'horizontal',
  schema: useFormSchema(bankCascade),
  showDefaultActions: false,
  handleValuesChange: async (values, changedFields) => {
    if (initializing.value) {
      return;
    }
    await bankCascade.handleValuesChange(values, changedFields);
    if (!changedFields.includes('workTypeId')) {
      return;
    }
    if (values.payMode === 'MONTHLY') {
      return;
    }
    // 选择工种时自动带出该工种的默认日工价，用户仍可修改
    const workType = workTypeOptions.value.find(
      (item) => item.id === values.workTypeId,
    );
    if (workType) {
      // 工种未配置默认工价时留空，继续由后端回退，避免写入 0 覆盖
      const wage = Number(workType.defaultDailyWage);
      await formApi.setValues({
        defaultDailyWage: wage > 0 ? wage : undefined,
      });
    }
  },
});
formApiRef = formApi;

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    modalApi.lock();
    try {
      const values =
        (await formApi.getValues()) as ErpConstructionLaborApi.Worker;
      const data: ErpConstructionLaborApi.Worker = {
        ...values,
        payMode: values.payMode ?? 'DAILY',
      };
      if (data.payMode === 'DAILY') {
        if (
          data.defaultMonthlySalary === undefined ||
          data.defaultMonthlySalary === null
        ) {
          delete data.defaultMonthlySalary;
        }
      }
      if (formData.value?.id) {
        // 编辑时留空表示不修改：不提交空值，避免覆盖后端原值
        if (!data.idCard) {
          delete data.idCard;
        }
        if (!data.mobile) {
          delete data.mobile;
        }
        if (!data.bankAccount) {
          delete data.bankAccount;
        }
        await updateWorker(data);
      } else {
        await createWorker(data);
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
      return;
    }
    const data = modalApi.getData() as ErpConstructionLaborApi.Worker;
    initializing.value = true;
    try {
      await bankCascade.loadMeta();
      if (!data || !data.id) {
        await formApi.reset();
        await bankCascade.syncForInitialValues(undefined);
        return;
      }
      modalApi.lock();
      try {
        formData.value = await getWorker(data.id);
        // 脱敏值不回填，留空表示不修改
        await formApi.setValues({
          ...formData.value,
          payMode: formData.value.payMode ?? 'DAILY',
          idCard: isMasked(formData.value.idCard) ? '' : formData.value.idCard,
          mobile: isMasked(formData.value.mobile) ? '' : formData.value.mobile,
          bankAccount: isMasked(formData.value.bankAccount)
            ? ''
            : formData.value.bankAccount,
          // 后端 LocalDate 为数组，DatePicker 需要 YYYY-MM-DD 字符串
          entryDate: toDateString(formData.value.entryDate),
          leaveDate: toDateString(formData.value.leaveDate),
        });
        await bankCascade.syncForInitialValues(formData.value);
      } finally {
        modalApi.unlock();
      }
    } finally {
      await nextTick();
      initializing.value = false;
    }
  },
});

onMounted(async () => {
  workTypeOptions.value = await getWorkTypeSimpleList();
});
</script>

<template>
  <Modal :title="getTitle" class="w-2/3">
    <Form class="mx-4" />
  </Modal>
</template>
