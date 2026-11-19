import type { Ref } from 'vue';

import type { VbenFormSchema } from '#/adapter/form';

import { getDictOptions } from '@vben/hooks';

import { z } from '#/adapter/form';
import { getContractListByProjectId } from '#/api/erp/construction/project';
import { getSupplierSimpleList } from '#/api/erp/purchase/supplier';
import { getCustomerSimpleList } from '#/api/erp/sale/customer';

import { ERP_PROJECT_DICT } from '../constants';

/** 新增/修改合同的表单 */
export function useContractFormSchema(
  projectId: Ref<number | undefined>,
  partyType: Ref<string>,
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
      componentProps: {
        options: getDictOptions(ERP_PROJECT_DICT.CONTRACT_TYPE),
        placeholder: '请选择合同类型',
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
        placeholder: '请选择父合同（补充/分包时）',
      },
    },
    {
      fieldName: 'partyType',
      label: '对方类型',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_PROJECT_DICT.CONTRACT_PARTY_TYPE),
        placeholder: '请选择对方类型',
      },
      defaultValue: 'CUSTOMER',
      rules: 'required',
    },
    {
      fieldName: 'partyId',
      label: '合同对方',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['partyType'],
        show: (formValues) =>
          formValues.partyType === 'CUSTOMER' ||
          formValues.partyType === 'SUPPLIER',
      },
      componentProps: {
        api: async () => {
          if (partyType.value === 'SUPPLIER') {
            return await getSupplierSimpleList();
          }
          return await getCustomerSimpleList();
        },
        immediate: false,
        alwaysLoad: true,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择合同对方',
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
        placeholder: '请输入合同金额，单位：元',
      },
      defaultValue: 0,
      rules: 'required',
    },
    {
      fieldName: 'pricingMethod',
      label: '计价方式',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_PROJECT_DICT.CONTRACT_PRICING_METHOD),
        placeholder: '请选择计价方式',
      },
      defaultValue: 'BOQ',
      rules: 'required',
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
      rules: 'required',
    },
    {
      fieldName: 'advanceRate',
      label: '预付款比例',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        max: 100,
        precision: 2,
        step: 0.01,
        addonAfter: '%',
        placeholder: '请输入预付款比例',
      },
    },
    {
      fieldName: 'paymentDays',
      label: '账期天数',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 0,
        step: 1,
        addonAfter: '天',
        placeholder: '应收到期日兜底 = 计量日 + 账期天数',
      },
      defaultValue: 30,
      rules: z
        .number({ message: '账期天数不能为空' })
        .int('账期天数必须为整数')
        .min(0, '账期天数不能小于 0'),
    },
    {
      fieldName: 'invoiceRequired',
      label: '要求发票',
      component: 'RadioGroup',
      componentProps: {
        options: [
          { label: '是', value: true },
          { label: '否', value: false },
        ],
        buttonStyle: 'solid',
        optionType: 'button',
      },
      defaultValue: false,
      rules: 'required',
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
        maxSize: 10,
        accept: [
          'pdf',
          'doc',
          'docx',
          'xls',
          'xlsx',
          'txt',
          'jpg',
          'jpeg',
          'png',
        ],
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
