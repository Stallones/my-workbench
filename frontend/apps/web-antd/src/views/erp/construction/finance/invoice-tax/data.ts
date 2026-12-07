import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceInvoiceApi } from '#/api/erp/construction/finance/invoice';

import { getDictOptions } from '@vben/hooks';

import { z } from '#/adapter/form';
import { getOwnerContractsByProjectId } from '#/api/erp/construction/owner-finance';
import { getProjectSimpleList } from '#/api/erp/construction/project';

import {
  ERP_FINANCE_DICT,
  formatMoney,
  INVOICE_DIRECTION_OPTIONS,
  INVOICE_RECEIVER_TYPE_OPTIONS,
} from '../constants';
import { toDateString } from '../owner-constants';

/** 发票方向选项（优先字典，未加载时用内置兜底） */
export function getInvoiceDirectionOptions() {
  const options = getDictOptions(ERP_FINANCE_DICT.INVOICE_DIRECTION, 'string');
  return options.length > 0 ? options : INVOICE_DIRECTION_OPTIONS;
}

/** 发票受票方选项（优先字典，未加载时用内置兜底） */
export function getInvoiceReceiverOptions() {
  const options = getDictOptions(
    ERP_FINANCE_DICT.INVOICE_RECEIVER_TYPE,
    'string',
  );
  return options.length > 0 ? options : INVOICE_RECEIVER_TYPE_OPTIONS;
}

/** 按发票方向过滤允许的受票方选项（与后端 validateReceiverType 对齐） */
export function getInvoiceReceiverOptionsByDirection(direction?: string) {
  const options = getInvoiceReceiverOptions();
  switch (direction) {
    case 'QUAL_TO_OWNER': {
      return options.filter((option) => option.value === 'OWNER');
    }
    case 'SELF_TO_QUAL': {
      return options.filter((option) => option.value === 'QUAL_COMPANY');
    }
    case 'SUPPLIER_IN': {
      return options.filter((option) => option.value !== 'OWNER');
    }
    default: {
      return options;
    }
  }
}

/** 发票类型选项 */
export const INVOICE_TYPE_OPTIONS = [
  { label: '普票', value: 'NORMAL' },
  { label: '专票', value: 'SPECIAL' },
];

/** 发票台账搜索表单 */
export function useGridFormSchema(): VbenFormSchema[] {
  return [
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
        placeholder: '全部项目',
      },
    },
    {
      fieldName: 'direction',
      label: '发票方向',
      component: 'Select',
      componentProps: {
        options: getInvoiceDirectionOptions(),
        allowClear: true,
        placeholder: '全部方向',
      },
    },
    {
      fieldName: 'receiverType',
      label: '受票方',
      component: 'Select',
      componentProps: {
        options: getInvoiceReceiverOptions(),
        allowClear: true,
        placeholder: '全部抬头',
      },
    },
    {
      fieldName: 'invoiceType',
      label: '发票类型',
      component: 'Select',
      componentProps: {
        options: INVOICE_TYPE_OPTIONS,
        allowClear: true,
        placeholder: '全部类型',
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_FINANCE_DICT.INVOICE_STATUS, 'number'),
        allowClear: true,
        placeholder: '全部状态',
      },
    },
    {
      fieldName: 'periodYm',
      label: '归属月份',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: 'YYYY-MM',
      },
    },
    {
      fieldName: 'invoiceDate',
      label: '开票日期',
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

/** 发票台账列表字段 */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionFinanceInvoiceApi.Invoice>['columns'] {
  return [
    { field: 'no', title: '内部编号', minWidth: 160, fixed: 'left' },
    { field: 'projectName', title: '项目', minWidth: 170 },
    {
      field: 'direction',
      title: '发票方向',
      minWidth: 130,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_FINANCE_DICT.INVOICE_DIRECTION },
      },
    },
    {
      field: 'receiverType',
      title: '受票方',
      minWidth: 110,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_FINANCE_DICT.INVOICE_RECEIVER_TYPE },
      },
    },
    { field: 'issuerName', title: '开票方', minWidth: 160 },
    { field: 'receiverName', title: '受票抬头', minWidth: 160 },
    {
      field: 'invoiceType',
      title: '票种',
      minWidth: 80,
      formatter: ({ cellValue }) =>
        INVOICE_TYPE_OPTIONS.find((option) => option.value === cellValue)
          ?.label ?? cellValue,
    },
    { field: 'invoiceNo', title: '发票号码', minWidth: 180 },
    {
      field: 'invoiceDate',
      title: '开票日期',
      minWidth: 110,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '',
    },
    { field: 'periodYm', title: '归属月份', minWidth: 100 },
    {
      field: 'amountTaxIncl',
      title: '含税金额',
      minWidth: 130,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'taxPercent',
      title: '税率',
      minWidth: 90,
      align: 'right',
      formatter: ({ cellValue }) => `${Number(cellValue ?? 0)}%`,
    },
    {
      field: 'taxAmount',
      title: '税额',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'selfTaxPaid',
      title: '个体实缴税',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'includeInCost',
      title: '计入成本',
      minWidth: 90,
      align: 'center',
      formatter: ({ cellValue }) => (cellValue ? '是' : '否'),
    },
    { field: 'sourceBizNo', title: '来源单据', minWidth: 160 },
    {
      field: 'status',
      title: '状态',
      minWidth: 100,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_FINANCE_DICT.INVOICE_STATUS },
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

/** 新增/修改发票表单 */
export function useInvoiceFormSchema(): VbenFormSchema[] {
  const disabledWhenSynced = {
    triggerFields: ['purchaseInSynced'],
    disabled: (values: Record<string, any>) => Boolean(values.purchaseInSynced),
  };
  return [
    {
      fieldName: 'id',
      component: 'Input',
      dependencies: {
        triggerFields: [''],
        show: () => false,
      },
    },
    {
      fieldName: 'purchaseInSynced',
      component: 'Input',
      dependencies: {
        triggerFields: [''],
        show: () => false,
      },
    },
    {
      fieldName: 'projectId',
      label: '项目',
      component: 'ApiSelect',
      dependencies: disabledWhenSynced,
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
        triggerFields: ['projectId', 'purchaseInSynced'],
        disabled: (values: Record<string, any>) =>
          Boolean(values.purchaseInSynced) || !values.projectId,
        componentProps: (values: Record<string, any>) =>
          getInvoiceContractSelectProps(values.projectId),
      },
      componentProps: getInvoiceContractSelectProps(),
    },
    {
      fieldName: 'direction',
      label: '发票方向',
      component: 'Select',
      dependencies: disabledWhenSynced,
      componentProps: {
        options: getInvoiceDirectionOptions(),
        placeholder: '请选择发票方向',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'receiverType',
      label: '受票方',
      component: 'Select',
      // 采购入库同步票仅允许改抬头归属，选项受发票方向约束
      dependencies: {
        triggerFields: ['direction'],
        componentProps: (values: Record<string, any>) => ({
          options: getInvoiceReceiverOptionsByDirection(values.direction),
          placeholder: '请选择受票方',
        }),
      },
      componentProps: {
        options: getInvoiceReceiverOptions(),
        placeholder: '请选择受票方',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'issuerName',
      label: '开票方名称',
      component: 'Input',
      dependencies: disabledWhenSynced,
      componentProps: {
        allowClear: true,
        placeholder: '请输入开票方名称',
      },
    },
    {
      fieldName: 'receiverName',
      label: '受票抬头名称',
      component: 'Input',
      dependencies: disabledWhenSynced,
      componentProps: {
        allowClear: true,
        placeholder: '请输入受票方抬头名称',
      },
    },
    {
      fieldName: 'invoiceType',
      label: '发票类型',
      component: 'Select',
      dependencies: disabledWhenSynced,
      componentProps: {
        options: INVOICE_TYPE_OPTIONS,
        placeholder: '请选择发票类型',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'invoiceNo',
      label: '发票号码',
      component: 'Input',
      dependencies: disabledWhenSynced,
      componentProps: {
        allowClear: true,
        placeholder: '请输入纸质/数电发票号',
      },
    },
    {
      fieldName: 'invoiceDate',
      label: '开票日期',
      component: 'DatePicker',
      dependencies: disabledWhenSynced,
      componentProps: {
        format: 'YYYY-MM-DD',
        valueFormat: 'YYYY-MM-DD',
        placeholder: '请选择开票日期',
      },
      rules: 'required',
    },
    {
      fieldName: 'periodYm',
      label: '归属月份',
      component: 'Input',
      dependencies: disabledWhenSynced,
      componentProps: {
        allowClear: true,
        placeholder: 'YYYY-MM（为空取开票日期所在月）',
      },
    },
    {
      fieldName: 'amountTaxIncl',
      label: '含税金额',
      component: 'InputNumber',
      dependencies: disabledWhenSynced,
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 0.01,
        placeholder: '请输入含税金额，单位：元',
      },
      rules: z
        .number({ message: '含税金额不能为空' })
        .gt(0, '含税金额必须大于 0'),
    },
    {
      fieldName: 'taxPercent',
      label: '税率（%）',
      component: 'InputNumber',
      dependencies: disabledWhenSynced,
      componentProps: {
        class: '!w-full',
        min: 0,
        max: 100,
        precision: 2,
        step: 0.01,
        placeholder: '如 9 表示 9%',
      },
      defaultValue: 0,
      rules: z
        .number({ message: '税率不能为空' })
        .min(0, '税率不能小于 0')
        .max(100, '税率不能大于 100'),
    },
    {
      fieldName: 'amountTaxExcl',
      label: '不含税金额',
      component: 'InputNumber',
      dependencies: disabledWhenSynced,
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 0.01,
        placeholder: '留空按含税金额与税率计算',
      },
    },
    {
      fieldName: 'taxAmount',
      label: '票面税额',
      component: 'InputNumber',
      dependencies: disabledWhenSynced,
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 0.01,
        placeholder: '留空按含税金额与税率计算',
      },
    },
    {
      fieldName: 'selfTaxPaid',
      label: '个体实缴税',
      component: 'InputNumber',
      dependencies: {
        ...disabledWhenSynced,
        triggerFields: ['direction', 'purchaseInSynced'],
        show: (values: Record<string, any>) =>
          values.direction === 'SELF_TO_QUAL',
      },
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 0.01,
        placeholder: '免税额内填 0，超免税额实缴时填正数',
      },
      defaultValue: 0,
    },
    {
      fieldName: 'includeInCost',
      label: '实缴税计入成本',
      component: 'Switch',
      dependencies: {
        ...disabledWhenSynced,
        triggerFields: ['direction', 'purchaseInSynced'],
        show: (values: Record<string, any>) =>
          values.direction === 'SELF_TO_QUAL',
      },
      componentProps: {},
      defaultValue: false,
    },
    {
      fieldName: 'fileUrl',
      label: '发票附件',
      component: 'FileUpload',
      dependencies: disabledWhenSynced,
      componentProps: {
        accept: ['pdf', 'jpg', 'jpeg', 'png'],
        maxNumber: 1,
        helpText: '支持 PDF / 图片，单张',
      },
      formItemClass: 'col-span-2',
    },
    {
      fieldName: 'remark',
      label: '备注',
      component: 'Textarea',
      dependencies: disabledWhenSynced,
      componentProps: {
        rows: 2,
        placeholder: '请输入备注',
      },
      formItemClass: 'col-span-2',
    },
  ];
}

/** 发票关联合同下拉（仅业主/补充合同，可空） */
export function getInvoiceContractSelectProps(projectId?: number) {
  return {
    api: async () => await getOwnerContractsByProjectId(projectId),
    immediate: false,
    alwaysLoad: true,
    labelField: 'no',
    valueField: 'id',
    allowClear: true,
    showSearch: true,
    placeholder: projectId ? '请选择合同（可空）' : '请先选择项目',
  } satisfies Record<string, any>;
}
