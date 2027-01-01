<script lang="ts" setup>
import type { VbenFormSchema } from '#/adapter/form';
import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';
import { getDictOptions } from '@vben/hooks';

import { Tag } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import { getProject } from '#/api/erp/construction/project';

import { ERP_PROJECT_DICT, formatMoney, toDateString } from '../constants';

const project = ref<ErpConstructionProjectApi.Project>();

const getTitle = computed(() =>
  project.value?.name ? `项目详情 - ${project.value.name}` : '项目详情',
);

function useDetailSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'no',
      label: '项目编号',
      component: 'Input',
    },
    {
      fieldName: 'name',
      label: '项目名称',
      component: 'Input',
    },
    {
      fieldName: 'projectTypeLabel',
      label: '项目类型',
      component: 'Input',
    },
    {
      fieldName: 'status',
      label: '项目状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_PROJECT_DICT.PROJECT_STATUS, 'number'),
      },
    },
    {
      fieldName: 'managerUserName',
      label: '项目经理',
      component: 'Input',
    },
    {
      fieldName: 'location',
      label: '项目地点',
      component: 'Input',
    },
    {
      fieldName: 'contractAmountText',
      label: '合同金额',
      component: 'Input',
    },
    {
      fieldName: 'startDateText',
      label: '开工日期',
      component: 'Input',
    },
    {
      fieldName: 'endDateText',
      label: '完工日期',
      component: 'Input',
    },
    {
      fieldName: 'remark',
      label: '备注',
      component: 'Textarea',
      formItemClass: 'col-span-2',
      componentProps: {
        rows: 3,
      },
    },
  ];
}

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 100,
  },
  wrapperClass: 'grid-cols-2',
  layout: 'horizontal',
  schema: useDetailSchema(),
  showDefaultActions: false,
});

const [Modal, modalApi] = useVbenModal({
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      project.value = undefined;
      await formApi.reset();
      return;
    }
    const data = modalApi.getData() as ErpConstructionProjectApi.Project;
    if (!data?.id) {
      return;
    }
    formApi.setDisabled(true);
    modalApi.lock();
    try {
      project.value = await getProject(data.id);
      await formApi.setValues({
        ...project.value,
        projectTypeLabel:
          project.value.projectType === 'OVERHEAD' ? '公司公共费用' : '工程项目',
        contractAmountText: formatMoney(project.value.contractAmount),
        startDateText: toDateString(project.value.startDate) ?? '-',
        endDateText: toDateString(project.value.endDate) ?? '-',
      });
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal
    :title="getTitle"
    class="w-1/2"
    :show-cancel-button="false"
    :show-confirm-button="false"
  >
    <div
      v-if="project?.projectType === 'OVERHEAD'"
      class="mx-4 mb-3 flex items-center gap-2"
    >
      <Tag color="purple">公共费用</Tag>
      <span class="text-xs text-muted-foreground">
        系统内置公司公共费用成本中心，不可删除、不可设为默认项目，不可用于工程业务单据。
      </span>
    </div>
    <Form class="mx-4" />
  </Modal>
</template>
