import type { Ref } from 'vue';

import type { VbenFormSchema } from '#/adapter/form';

import { getDictOptions } from '@vben/hooks';

import {
  getContractListByProjectId,
  getProjectSimpleList,
} from '#/api/erp/construction/project';

import { ERP_PROJECT_DICT } from '../../project/constants';

const ALLOWED_CONTRACT_TYPES = new Set(['OWNER', 'SUPPLEMENT']);

function getContractTypeOptions(editingContractType?: string) {
  return getDictOptions(ERP_PROJECT_DICT.CONTRACT_TYPE).filter(
    (option) =>
      ALLOWED_CONTRACT_TYPES.has(String(option.value)) ||
      (Boolean(editingContractType) &&
        String(option.value) === editingContractType),
  );
}

/** 新增/修改合同的表单 */
export function useContractFormSchema(
  projectId: Ref<number | undefined>,
  editingContractType?: Ref<string | undefined>,
): VbenFormSchema[] {
  return [
    {
      component: 'Input',
      fieldName: 'id',
      dependencies: {
        triggerFields: [''],
        show: () => false,
      },
    },
    {
      fieldName: 'projectId',
      label: '所属项目',
      component: 'ApiSelect',
      rules: 'required',
      componentProps: {
        api: () => getProjectSimpleList({ projectType: 'PROJECT' }),
        labelField: 'name',
        valueField: 'id',
        showSearch: true,
        allowClear: true,
        placeholder: '请选择所属项目',
      },
    },
    {
      fieldName: 'name',
      label: '合同名称',
      component: 'Input',
      rules: 'required',
      componentProps: {
        placeholder: '请输入合同名称',
      },
    },
    {
      fieldName: 'contractType',
      label: '合同类型',
      component: 'Select',
      dependencies: {
        triggerFields: ['id', 'contractType'],
        componentProps: () => ({
          // 采购和机械有独立菜单，新增仅开放业主/补充；编辑历史合同时保留原类型用于展示
          options: getContractTypeOptions(editingContractType?.value),
          placeholder: '请选择合同类型',
        }),
      },
      defaultValue: 'OWNER',
      rules: 'required',
    },
    {
      fieldName: 'parentContractId',
      label: '父合同',
      component: 'ApiSelect',
      componentProps: {
        api: async () => {
          if (!projectId.value) {
            return [];
          }
          return await getContractListByProjectId(projectId.value);
        },
        immediate: false,
        alwaysLoad: true,
        labelField: 'no',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择父合同（补充合同时）',
      },
    },
    {
      fieldName: 'employerName',
      label: '发包方',
      component: 'Input',
      componentProps: {
        maxlength: 128,
        placeholder: '请输入发包方',
      },
    },
    {
      fieldName: 'contractorName',
      label: '承包方',
      component: 'Input',
      componentProps: {
        maxlength: 128,
        placeholder: '请输入承包方',
      },
    },
    {
      fieldName: 'signLocation',
      label: '合同签订地点',
      component: 'Input',
      componentProps: {
        maxlength: 255,
        placeholder: '请输入合同签订地点',
      },
    },
    {
      fieldName: 'contractAmount',
      label: '合同金额',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 0.01,
        placeholder: '请输入合同金额，单位：元（选填）',
      },
    },
    {
      fieldName: 'retentionRate',
      label: '质保金比例',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        max: 100,
        precision: 2,
        step: 0.01,
        addonAfter: '%',
        placeholder: '请输入质保金比例',
      },
      defaultValue: 0,
    },
    {
      fieldName: 'taxPercent',
      label: '税点',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        max: 100,
        precision: 2,
        step: 0.01,
        addonAfter: '%',
        placeholder: '请输入税点，如 9',
      },
    },
    {
      fieldName: 'signDate',
      label: '签订日期',
      component: 'DatePicker',
      componentProps: {
        valueFormat: 'YYYY-MM-DD',
        format: 'YYYY-MM-DD',
        placeholder: '请选择签订日期',
      },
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
      fieldName: 'status',
      label: '合同状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_PROJECT_DICT.CONTRACT_STATUS, 'number'),
        placeholder: '请选择合同状态',
      },
      defaultValue: 0,
      rules: 'required',
    },
    {
      fieldName: 'paymentTerms',
      label: '付款条件',
      component: 'Textarea',
      componentProps: {
        placeholder: '请输入付款条件',
        rows: 2,
      },
    },
    {
      fieldName: 'fileUrl',
      label: '合同附件',
      component: 'FileUpload',
      componentProps: {
        maxNumber: 1,
        maxSize: 64,
        accept: ['pdf'],
      },
    },
    {
      fieldName: 'remark',
      label: '备注',
      component: 'Textarea',
      formItemClass: 'col-span-2',
      componentProps: {
        placeholder: '请输入备注',
        rows: 2,
      },
    },
  ];
}
