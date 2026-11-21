import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { getDictOptions } from '@vben/hooks';

import { z } from '#/adapter/form';
import { getOwnerContractsByProjectId } from '#/api/erp/construction/owner-finance';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getCustomerSimpleList } from '#/api/erp/customer';
import { getAccountSimpleList } from '#/api/erp/finance/account';

import {
  ERP_OWNER_DICT,
  formatMoney,
  SETTLEMENT_TYPE_CASH,
  toDateString,
} from '../owner-constants';

/** 项目合同联动下拉（仅业主/补充且生效） */
export function getReceiptContractSelectProps(projectId?: number) {
  return {
    api: async () => await getOwnerContractsByProjectId(projectId),
    immediate: false,
    alwaysLoad: true,
    labelField: 'no',
    valueField: 'id',
    allowClear: true,
    showSearch: true,
    placeholder: '请选择甲方合同（可空）',
  };
}

/** 列表的搜索表单 */
export function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'no',
      label: '收款号',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: '请输入收款号',
      },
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
        placeholder: '请选择项目',
      },
    },
    {
      fieldName: 'contractId',
      label: '合同',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['projectId'],
        componentProps: (values) =>
          getReceiptContractSelectProps(values.projectId),
      },
      componentProps: getReceiptContractSelectProps(),
    },
    {
      fieldName: 'customerId',
      label: '客户',
      component: 'ApiSelect',
      componentProps: {
        api: getCustomerSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择客户',
      },
    },
    {
      fieldName: 'receiptType',
      label: '收款类型',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_OWNER_DICT.RECEIPT_TYPE, 'string'),
        allowClear: true,
        placeholder: '请选择收款类型',
      },
    },
    {
      fieldName: 'settlementType',
      label: '结算方式',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_OWNER_DICT.SETTLEMENT_TYPE, 'string'),
        allowClear: true,
        placeholder: '请选择结算方式',
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_OWNER_DICT.OWNER_RECEIPT_STATUS, 'number'),
        allowClear: true,
        placeholder: '请选择状态',
      },
    },
    {
      fieldName: 'receiptDate',
      label: '收款日期',
      component: 'RangePicker',
      componentProps: {
        format: 'YYYY-MM-DD',
        valueFormat: 'YYYY-MM-DD',
        allowClear: true,
        placeholder: ['开始日期', '结束日期'],
      },
    },
  ];
}

/** 列表的字段 */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionOwnerFinanceApi.OwnerReceipt>['columns'] {
  return [
    { field: 'no', title: '收款号', minWidth: 160 },
    { field: 'projectName', title: '项目', minWidth: 170 },
    { field: 'contractName', title: '合同', minWidth: 160 },
    { field: 'customerName', title: '客户', minWidth: 130 },
    {
      field: 'receiptType',
      title: '收款类型',
      minWidth: 110,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_OWNER_DICT.RECEIPT_TYPE },
      },
    },
    {
      field: 'settlementType',
      title: '结算方式',
      minWidth: 130,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_OWNER_DICT.SETTLEMENT_TYPE },
      },
    },
    { field: 'accountName', title: '账户', minWidth: 130 },
    {
      field: 'receiptDate',
      title: '收款日期',
      minWidth: 110,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '',
    },
    {
      field: 'amount',
      title: '收款毛额',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'netCashAmount',
      title: '净现金到账',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'qualTaxDeductAmount',
      title: '资质扣税',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'qualMgmtFeeAmount',
      title: '资质管理费',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'allocatedAmount',
      title: '已分配',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'unallocatedAmount',
      title: '未分配',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 100,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_OWNER_DICT.OWNER_RECEIPT_STATUS },
      },
    },
    {
      title: '操作',
      width: 300,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 新增/修改收款单的表单头 */
export function useReceiptFormSchema(): VbenFormSchema[] {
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
      label: '项目',
      component: 'ApiSelect',
      componentProps: {
        api: getProjectSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择项目',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'contractId',
      label: '合同',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['projectId'],
        componentProps: (values) =>
          getReceiptContractSelectProps(values.projectId),
      },
      componentProps: {
        ...getReceiptContractSelectProps(),
        placeholder: '请选择甲方合同（可空）',
      },
    },
    {
      fieldName: 'customerId',
      label: '客户',
      component: 'ApiSelect',
      componentProps: {
        api: getCustomerSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择客户',
      },
    },
    {
      fieldName: 'receiptType',
      label: '收款类型',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_OWNER_DICT.RECEIPT_TYPE, 'string'),
        placeholder: '请选择收款类型',
      },
      defaultValue: 'PROGRESS',
      rules: 'selectRequired',
    },
    {
      fieldName: 'settlementType',
      label: '结算方式',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_OWNER_DICT.SETTLEMENT_TYPE, 'string'),
        placeholder: '请选择结算方式',
      },
      defaultValue: SETTLEMENT_TYPE_CASH,
      rules: 'selectRequired',
    },
    {
      fieldName: 'accountId',
      label: '收款账户',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['settlementType', 'netCashAmount'],
        show: (values) => values.settlementType === SETTLEMENT_TYPE_CASH,
        // 仅现金结算且净现金到账 > 0 时账户必填；全额抵扣无现金进卡可不填
        rules: (values) =>
          values.settlementType === SETTLEMENT_TYPE_CASH &&
          Number(values.netCashAmount ?? 0) > 0
            ? 'selectRequired'
            : null,
      },
      componentProps: {
        api: getAccountSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '现金结算且净现金到账时必填',
      },
    },
    {
      fieldName: 'receiptDate',
      label: '收款日期',
      component: 'DatePicker',
      componentProps: {
        format: 'YYYY-MM-DD',
        valueFormat: 'YYYY-MM-DD',
        placeholder: '请选择收款日期',
      },
      rules: 'required',
    },
    {
      fieldName: 'netCashAmount',
      label: '净现金到账',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 0.01,
        placeholder: '银行实际到账净额，单位：元',
      },
      defaultValue: 0,
      rules: z
        .number({ message: '净现金到账不能为空' })
        .min(0, '净现金到账不能小于 0'),
    },
    {
      fieldName: 'qualTaxDeductAmount',
      label: '资质扣税',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 0.01,
        placeholder: '甲方直接扣留的资质税差，单位：元',
      },
      defaultValue: 0,
      rules: z
        .number({ message: '资质扣税不能为空' })
        .min(0, '资质扣税不能小于 0'),
    },
    {
      fieldName: 'qualMgmtFeeAmount',
      label: '资质管理费',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 0.01,
        placeholder: '甲方直接扣留的资质管理费，单位：元',
      },
      defaultValue: 0,
      rules: z
        .number({ message: '资质管理费不能为空' })
        .min(0, '资质管理费不能小于 0'),
    },
    {
      fieldName: 'bankTxnNo',
      label: '银行流水号',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: '请输入银行流水号',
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
    {
      fieldName: 'allocations',
      label: '核销明细',
      component: 'Input',
      formItemClass: 'col-span-2',
    },
  ];
}
