<script lang="ts" setup>
import type { VbenFormSchema } from '#/adapter/form';
import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';
import { getDictOptions } from '@vben/hooks';

import { message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import { createProjectMember } from '#/api/erp/construction/project';
import { getSimpleUserList } from '#/api/system/user';
import { $t } from '#/locales';

import { ERP_PROJECT_DICT } from '../constants';

interface MemberFormData {
  projectId: number;
}

const emit = defineEmits(['success']);
const projectId = ref<number>();

function useFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'userId',
      label: '用户',
      component: 'ApiSelect',
      componentProps: {
        api: getSimpleUserList,
        labelField: 'nickname',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择用户',
      },
      rules: 'required',
    },
    {
      fieldName: 'roleType',
      label: '成员角色',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_PROJECT_DICT.PROJECT_MEMBER_ROLE),
        placeholder: '请选择成员角色',
      },
      defaultValue: 'SITE',
      rules: 'required',
    },
    {
      fieldName: 'startDate',
      label: '开始日期',
      component: 'DatePicker',
      componentProps: {
        valueFormat: 'YYYY-MM-DD',
        format: 'YYYY-MM-DD',
        placeholder: '请选择开始日期',
      },
    },
    {
      fieldName: 'endDate',
      label: '结束日期',
      component: 'DatePicker',
      componentProps: {
        valueFormat: 'YYYY-MM-DD',
        format: 'YYYY-MM-DD',
        placeholder: '请选择结束日期',
      },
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
  ];
}

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 90,
  },
  wrapperClass: 'grid-cols-1',
  layout: 'horizontal',
  schema: useFormSchema(),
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
      const values =
        (await formApi.getValues()) as ErpConstructionProjectApi.ProjectMember;
      await createProjectMember({
        ...values,
        projectId: projectId.value as number,
      });
      await modalApi.close();
      emit('success');
      message.success($t('ui.actionMessage.operationSuccess'));
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      projectId.value = undefined;
      return;
    }
    const data = modalApi.getData() as MemberFormData;
    projectId.value = data?.projectId;
    await formApi.reset();
  },
});
</script>

<template>
  <Modal title="新增项目成员" class="w-1/3">
    <Form class="mx-4" />
  </Modal>
</template>
