import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpAccountApi } from '#/api/erp/finance/account';

import type {
  BankBranchCascadeController,
  BankFieldDependencies,
} from '#/views/erp/shared/bank-branch-cascade';

import { markRaw } from 'vue';

import { CommonStatusEnum, DICT_TYPE } from '@vben/constants';
import { getDictOptions } from '@vben/hooks';

import { z } from '#/adapter/form';
import { createNumericColumnOptions } from '#/adapter/vxe-table';
import { formatMoney } from '#/views/erp/construction/finance/constants';
import {
  createBankBranchSchemas,
  filterAutoCompleteWithExactBypass,
} from '#/views/erp/shared/bank-branch-cascade';
import BankCodeInput from '#/views/erp/shared/bank-code-input.vue';

import { COMMON_BANK_OPTIONS, formatBankAccountNo } from './bank-helpers';

/** 新增/修改的表单 */
export function useFormSchema(
  bankCascade?: BankBranchCascadeController,
): VbenFormSchema[] {
  const bankNameDependencies: BankFieldDependencies = {
    triggerFields: ['accountType'],
    rules: (values) => (values.accountType === 'PRIVATE' ? null : 'required'),
  };
  const bankSchemas: VbenFormSchema[] = bankCascade
    ? createBankBranchSchemas(bankCascade, {
        bankNameDependencies,
        bankNamePlaceholder: '公户必填，可选择或输入银行名',
      })
    : [
        {
          fieldName: 'bankName',
          label: '开户银行',
          component: 'AutoComplete',
          dependencies: bankNameDependencies,
          componentProps: {
            options: COMMON_BANK_OPTIONS,
            filterOption: (input: string, option: any) =>
              filterAutoCompleteWithExactBypass(
                input,
                option,
                COMMON_BANK_OPTIONS,
              ),
            placeholder: '公户必填，可选择或输入银行名',
            allowClear: true,
          },
        },
        {
          fieldName: 'bankProvince',
          label: '开户省份',
          component: 'Input',
          componentProps: {
            placeholder: '如：湖北省',
            allowClear: true,
          },
        },
        {
          fieldName: 'bankCity',
          label: '开户城市',
          component: 'Input',
          componentProps: {
            placeholder: '如：荆门市 / 武汉市',
            allowClear: true,
          },
        },
        {
          fieldName: 'bankBranchName',
          label: '开户支行',
          component: 'Input',
          formItemClass: 'col-span-2',
          componentProps: {
            placeholder: '如：中国建设银行股份有限公司沙洋支行',
            allowClear: true,
          },
        },
        {
          fieldName: 'bankUnionNo',
          label: '联行号',
          component: markRaw(BankCodeInput),
          componentProps: {
            placeholder: '选择支行自动带出',
            allowClear: true,
          },
        },
      ];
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
      component: 'Input',
      fieldName: 'name',
      label: '账户简称',
      rules: 'required',
      componentProps: {
        placeholder: '如：建行基本户 / 张三农行卡',
      },
    },
    {
      fieldName: 'accountType',
      label: '账户类型',
      component: 'RadioGroup',
      componentProps: {
        options: [
          { label: '公户', value: 'PUBLIC' },
          { label: '私户/借支户', value: 'PRIVATE' },
        ],
        buttonStyle: 'solid',
        optionType: 'button',
      },
      defaultValue: 'PUBLIC',
      rules: 'selectRequired',
    },
    {
      fieldName: 'holderName',
      label: '持有人',
      component: 'Input',
      formItemClass: 'col-span-2',
      dependencies: {
        triggerFields: ['accountType'],
        show: (values) => values.accountType === 'PRIVATE',
        rules: (values) =>
          values.accountType === 'PRIVATE' ? 'required' : null,
      },
      componentProps: {
        placeholder: '如：老板微信 / 财务备用金 / 张三借支户',
        allowClear: true,
      },
    },
    {
      fieldName: 'accountHolderName',
      label: '开户户名',
      component: 'Input',
      dependencies: {
        triggerFields: ['accountType'],
        rules: (values) =>
          values.accountType === 'PRIVATE' ? null : 'required',
      },
      componentProps: {
        placeholder: '公户必填：与银行开户名一致',
        allowClear: true,
      },
    },
    {
      fieldName: 'bankAccountNo',
      label: '银行账号',
      component: markRaw(BankCodeInput),
      dependencies: {
        triggerFields: ['accountType'],
        rules: (values) =>
          values.accountType === 'PRIVATE' ? null : 'required',
      },
      componentProps: {
        placeholder: '公户必填，私户银行卡选填',
        allowClear: true,
      },
    },
    ...bankSchemas,
    {
      fieldName: 'no',
      label: '编码',
      component: 'Input',
      componentProps: {
        placeholder: '内部编码（选填）',
        allowClear: true,
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'RadioGroup',
      componentProps: {
        options: getDictOptions(DICT_TYPE.COMMON_STATUS, 'number'),
        buttonStyle: 'solid',
        optionType: 'button',
      },
      rules: z.number().default(CommonStatusEnum.ENABLE),
    },
    {
      fieldName: 'defaultStatus',
      label: '是否默认',
      component: 'RadioGroup',
      componentProps: {
        options: [
          {
            label: '是',
            value: true,
          },
          {
            label: '否',
            value: false,
          },
        ],
        buttonStyle: 'solid',
        optionType: 'button',
      },
      rules: z.boolean().default(false).optional(),
    },
    {
      fieldName: 'sort',
      label: '排序',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        placeholder: '请输入排序',
        precision: 0,
      },
      rules: 'required',
      defaultValue: 0,
    },
    {
      fieldName: 'remark',
      label: '备注',
      component: 'Textarea',
      formItemClass: 'col-span-2',
      componentProps: {
        placeholder: '私户微信/现金可不填银行字段，仅填写持有人即可',
        rows: 2,
      },
    },
  ];
}

/** 列表的搜索表单 */
export function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'name',
      label: '名称',
      component: 'Input',
      componentProps: {
        placeholder: '请输入账户简称',
        allowClear: true,
      },
    },
    {
      fieldName: 'bankName',
      label: '开户银行',
      component: 'Input',
      componentProps: {
        placeholder: '请输入开户银行',
        allowClear: true,
      },
    },
    {
      fieldName: 'bankAccountNo',
      label: '银行账号',
      component: 'Input',
      componentProps: {
        placeholder: '请输入银行账号',
        allowClear: true,
      },
    },
    {
      fieldName: 'accountType',
      label: '账户类型',
      component: 'Select',
      componentProps: {
        options: [
          { label: '公户', value: 'PUBLIC' },
          { label: '私户/借支户', value: 'PRIVATE' },
        ],
        allowClear: true,
        placeholder: '请选择账户类型',
      },
    },
  ];
}

/** 列表的字段 */
export function useGridColumns(
  onDefaultStatusChange?: (
    newStatus: boolean,
    row: ErpAccountApi.Account,
  ) => PromiseLike<boolean | undefined>,
): VxeTableGridOptions['columns'] {
  return [
    {
      field: 'name',
      title: '账户简称',
      minWidth: 140,
    },
    {
      field: 'accountType',
      title: '账户类型',
      minWidth: 100,
      formatter: ({ cellValue }) =>
        cellValue === 'PRIVATE' ? '私户/借支户' : '公户',
    },
    {
      field: 'accountHolderName',
      title: '开户户名',
      minWidth: 160,
      showOverflow: 'tooltip',
    },
    {
      field: 'bankName',
      title: '开户银行',
      minWidth: 130,
      showOverflow: 'tooltip',
    },
    {
      field: 'bankAccountNo',
      title: '银行账号',
      minWidth: 200,
      formatter: ({ cellValue }) => formatBankAccountNo(cellValue) || '-',
    },
    {
      field: 'bankBranchName',
      title: '开户支行',
      minWidth: 180,
      showOverflow: 'tooltip',
    },
    {
      field: 'holderName',
      title: '持有人',
      minWidth: 100,
    },
    {
      field: 'openingBalance',
      title: '期初余额（元）',
      minWidth: 130,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'incomeAmount',
      title: '累计流入（元）',
      minWidth: 130,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'expenseAmount',
      title: '累计流出（元）',
      minWidth: 130,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'balance',
      title: '当前余额（元）',
      minWidth: 130,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 90,
      cellRender: {
        name: 'CellDict',
        props: { type: DICT_TYPE.COMMON_STATUS },
      },
    },
    {
      field: 'defaultStatus',
      title: '默认',
      minWidth: 80,
      cellRender: {
        attrs: { beforeChange: onDefaultStatusChange },
        name: 'CellSwitch',
        props: {
          checkedValue: true,
          unCheckedValue: false,
        },
      },
    },
    {
      field: 'remark',
      title: '备注',
      minWidth: 140,
      showOverflow: 'tooltip',
    },
    {
      title: '操作',
      width: 130,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}
