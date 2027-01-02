<script lang="ts" setup>
import type { ErpAccountApi } from '#/api/erp/finance/account';

import { computed, nextTick, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import {
  createAccount,
  getAccount,
  updateAccount,
} from '#/api/erp/finance/account';
import { $t } from '#/locales';
import { useBankBranchCascade } from '#/views/erp/shared/bank-branch-cascade';

import { useFormSchema } from '../data';

const emit = defineEmits(['success']);
const formData = ref<ErpAccountApi.Account>();
/** 回填表单或自动补全联行号时避免触发下游级联重置 */
const initializing = ref(false);
const getTitle = computed(() => {
  return formData.value?.id
    ? $t('ui.actionTitle.edit', ['结算账户'])
    : $t('ui.actionTitle.create', ['结算账户']);
});

let formApiRef: ReturnType<typeof useVbenForm>[1];
const bankCascade = useBankBranchCascade(() => formApiRef, { initializing });

/** 判断后端是否返回了脱敏值（含 *） */
function isMasked(value?: string) {
  return typeof value === 'string' && value.includes('*');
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
  schema: useFormSchema(bankCascade),
  showDefaultActions: false,
  handleValuesChange: async (values, changedFields) => {
    await bankCascade.handleValuesChange(values, changedFields);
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
    // 提交表单
    const data = (await formApi.getValues()) as ErpAccountApi.Account;
    if (formData.value?.id && !data.bankAccountNo) {
      delete data.bankAccountNo;
    }
    try {
      await (formData.value?.id ? updateAccount(data) : createAccount(data));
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
      formData.value = undefined;
      return;
    }
    initializing.value = true;
    try {
      await formApi.reset();
      await bankCascade.loadMeta();
      // 加载数据
      const data = modalApi.getData() as ErpAccountApi.Account;
      if (!data || !data.id) {
        await bankCascade.syncForInitialValues(undefined);
        return;
      }
      modalApi.lock();
      try {
        formData.value = await getAccount(data.id);
        // 脱敏值不回填，编辑时留空表示不修改
        await formApi.setValues({
          ...formData.value,
          bankAccountNo: isMasked(formData.value.bankAccountNo)
            ? ''
            : formData.value.bankAccountNo,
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
</script>

<template>
  <Modal class="w-[680px] max-w-[92vw]" :title="getTitle">
    <Form class="mx-2" />
  </Modal>
</template>
