import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { getDictOptions } from '@vben/hooks';

import {
  getTeamSimpleList,
  getWorkerSimpleList,
} from '#/api/erp/construction/labor';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getAccountSimpleList } from '#/api/erp/finance/account';
import { getSupplierSimpleList } from '#/api/erp/purchase/supplier';
import { getSimpleUserList } from '#/api/system/user';

import {
  ERP_FINANCE_DICT,
  formatMoney,
  getOptionLabel,
  PAYEE_TYPE_OPTIONS,
  PAYMENT_TYPE_OPTIONS,
} from '../constants';
import { toDateString } from '../owner-constants';

/** 付款表单弹窗数据 */
export interface PaymentFormData {
  /** 编辑时传付款单编号 */
  id?: number;
  /** 新建时预填（来自工资/报销/借支） */
  preset?: Partial<ErpConstructionFinanceApi.PaymentSaveReq>;
  /** 新建后是否立即过账 */
  postImmediately?: boolean;
  /** 成功提示文案 */
  successMessage?: string;
  /** 弹窗标题 */
  title?: string;
}

/** 按收款对象类型返回下拉数据源 */
export function getPayeeOptions(payeeType?: string) {
  switch (payeeType) {
    case 'TEAM': {
      return {
        api: getTeamSimpleList,
        labelField: 'name',
        valueField: 'id',
        placeholder: '请选择班组',
      };
    }
    case 'EMPLOYEE': {
      return {
        api: getSimpleUserList,
        labelField: 'nickname',
        valueField: 'id',
        placeholder: '请选择员工',
      };
    }
    case 'SUPPLIER':
    case 'SUBCONTRACTOR': {
      return {
        api: getSupplierSimpleList,
        labelField: 'name',
        valueField: 'id',
        placeholder: '请选择供应商',
      };
    }
    case 'WORKER': {
      return {
        api: getWorkerSimpleList,
        labelField: 'name',
        valueField: 'id',
        placeholder: '请选择工人',
      };
    }
    default: {
      return {
        api: async () => [],
        labelField: 'name',
        valueField: 'id',
        placeholder: '请先选择收款类型',
      };
    }
  }
}

/** 列表的搜索表单 */
export function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'no',
      label: '付款单号',
      component: 'Input',
      componentProps: {
        placeholder: '请输入付款单号',
        allowClear: true,
      },
    },
    {
      fieldName: 'paymentType',
      label: '付款类型',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_FINANCE_DICT.PAYMENT_TYPE, 'string').filter(
          (option) => option.value !== 'LOAN',
        ),
        allowClear: true,
        placeholder: '请选择付款类型',
      },
    },
    {
      fieldName: 'payeeType',
      label: '收款类型',
      component: 'Select',
      componentProps: {
        options: PAYEE_TYPE_OPTIONS,
        allowClear: true,
        placeholder: '请选择收款类型',
      },
    },
    {
      fieldName: 'payeeId',
      label: '收款对象',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['payeeType'],
        componentProps: (values) => getPayeeOptions(values.payeeType),
      },
      componentProps: {
        ...getPayeeOptions(),
        allowClear: true,
        showSearch: true,
      },
    },
    {
      fieldName: 'accountId',
      label: '付款账户',
      component: 'ApiSelect',
      componentProps: {
        api: getAccountSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择付款账户',
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_FINANCE_DICT.PAYMENT_STATUS, 'number'),
        allowClear: true,
        placeholder: '请选择状态',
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
      fieldName: 'paymentDate',
      label: '付款日期',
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
export function useGridColumns(): VxeTableGridOptions<ErpConstructionFinanceApi.Payment>['columns'] {
  return [
    {
      field: 'no',
      title: '付款单号',
      minWidth: 160,
    },
    {
      field: 'paymentType',
      title: '付款类型',
      minWidth: 100,
      formatter: ({ cellValue }) =>
        getOptionLabel(PAYMENT_TYPE_OPTIONS, cellValue),
    },
    {
      field: 'payeeType',
      title: '收款类型',
      minWidth: 100,
      formatter: ({ cellValue }) =>
        getOptionLabel(PAYEE_TYPE_OPTIONS, cellValue),
    },
    {
      field: 'payeeName',
      title: '收款对象',
      minWidth: 130,
    },
    {
      field: 'accountName',
      title: '付款账户',
      minWidth: 130,
    },
    {
      field: 'paymentDate',
      title: '付款日期',
      minWidth: 120,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
    },
    {
      field: 'totalAmount',
      title: '付款金额',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'projectName',
      title: '项目',
      minWidth: 170,
    },
    {
      field: 'batchNo',
      title: '批次号',
      minWidth: 120,
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 100,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_FINANCE_DICT.PAYMENT_STATUS },
      },
    },
    {
      title: '操作',
      width: 280,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 新增/修改付款单的表单 */
export function usePaymentFormSchema(): VbenFormSchema[] {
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
      fieldName: 'paymentType',
      label: '付款类型',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_FINANCE_DICT.PAYMENT_TYPE, 'string').filter(
          (option) => option.value !== 'LOAN',
        ),
        placeholder: '请选择付款类型',
      },
      defaultValue: 'OTHER',
      rules: 'selectRequired',
    },
    {
      fieldName: 'payeeType',
      label: '收款类型',
      component: 'Select',
      componentProps: {
        options: PAYEE_TYPE_OPTIONS,
        placeholder: '请选择收款类型',
      },
      defaultValue: 'OTHER',
      rules: 'selectRequired',
    },
    {
      fieldName: 'payeeId',
      label: '收款对象',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['payeeType'],
        show: (values) => values.payeeType !== 'OTHER',
        componentProps: (values) => getPayeeOptions(values.payeeType),
      },
      componentProps: {
        ...getPayeeOptions(),
        allowClear: true,
        showSearch: true,
      },
    },
    {
      fieldName: 'accountId',
      label: '付款账户',
      component: 'ApiSelect',
      componentProps: {
        api: getAccountSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择付款账户',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'paymentMethod',
      label: '付款方式',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_FINANCE_DICT.PAYMENT_METHOD, 'string'),
        placeholder: '请选择付款方式',
      },
      defaultValue: 'BANK',
      rules: 'selectRequired',
    },
    {
      fieldName: 'paymentDate',
      label: '付款日期',
      component: 'DatePicker',
      componentProps: {
        valueFormat: 'YYYY-MM-DD',
        format: 'YYYY-MM-DD',
        placeholder: '请选择付款日期',
      },
      rules: 'required',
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
      fieldName: 'batchNo',
      label: '批次号',
      component: 'Input',
      componentProps: {
        placeholder: '请输入批次号',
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
    {
      fieldName: 'items',
      label: '付款明细',
      component: 'Input',
      formItemClass: 'col-span-2',
    },
  ];
}

/** 付款明细表格的字段 */
export function usePaymentItemColumns(): VxeTableGridOptions<ErpConstructionFinanceApi.PaymentItem>['columns'] {
  return [
    {
      type: 'seq',
      title: '序号',
      width: 60,
      fixed: 'left',
    },
    {
      field: 'bizType',
      title: '业务类型',
      minWidth: 150,
      slots: { default: 'bizType' },
    },
    {
      field: 'bizId',
      title: '业务单据编号',
      minWidth: 130,
      slots: { default: 'bizId' },
    },
    {
      field: 'amount',
      title: '付款金额',
      minWidth: 130,
      slots: { default: 'amount' },
    },
    {
      field: 'bankTxnNo',
      title: '银行流水号',
      minWidth: 160,
      slots: { default: 'bankTxnNo' },
    },
    {
      field: 'remark',
      title: '备注',
      minWidth: 160,
      slots: { default: 'remark' },
    },
    {
      title: '操作',
      width: 80,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}
