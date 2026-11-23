import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';

import { DICT_TYPE } from '@vben/constants';
import { getDictOptions } from '@vben/hooks';
import { erpNumberFormatter, erpPriceInputFormatter } from '@vben/utils';

import { z } from '#/adapter/form';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getAccountSimpleList } from '#/api/erp/finance/account';
import { getSupplierSimpleList } from '#/api/erp/purchase/supplier';
import { getWarehouseSimpleList } from '#/api/erp/stock/warehouse';
import { getSimpleUserList } from '#/api/system/user';
import { getRangePickerDefaultProps } from '#/utils';

/** 表单类型 */
export type FormType = 'create' | 'detail' | 'edit';

/** 发票类型字典 */
export const PURCHASE_INVOICE_TYPE_DICT = 'erp_invoice_type';

/** 收票状态字典 */
export const PURCHASE_INVOICE_STATUS_DICT = 'erp_invoice_status';

/** 发票类型下拉 */
export function getInvoiceTypeOptions() {
  return getDictOptions(PURCHASE_INVOICE_TYPE_DICT, 'string');
}

/** 收票状态下拉 */
export function getInvoiceStatusOptions() {
  return getDictOptions(PURCHASE_INVOICE_STATUS_DICT, 'string');
}

/** 表单的配置项 */
export function useFormSchema(formType: FormType): VbenFormSchema[] {
  const disabled = formType === 'detail';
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
      fieldName: 'no',
      label: '入库单号',
      component: 'Input',
      componentProps: {
        placeholder: '系统自动生成',
        disabled: true,
      },
    },
    {
      fieldName: 'inTime',
      label: '入库时间',
      component: 'DatePicker',
      componentProps: {
        disabled,
        placeholder: '选择入库时间',
        showTime: true,
        format: 'YYYY-MM-DD HH:mm:ss',
        valueFormat: 'x',
      },
      rules: 'required',
    },
    {
      fieldName: 'orderNo',
      label: '关联订单',
      component: 'Input',
      formItemClass: 'col-span-1',
      rules: 'required',
      componentProps: {
        placeholder: '请选择关联订单',
        disabled: formType !== 'create',
      },
    },
    {
      fieldName: 'projectId',
      label: '项目',
      component: 'ApiSelect',
      componentProps: {
        disabled: true,
        placeholder: '请选择项目',
        allowClear: true,
        showSearch: true,
        api: getProjectSimpleList,
        labelField: 'name',
        valueField: 'id',
      },
      rules: 'required',
    },
    {
      fieldName: 'warehouseId',
      label: '现场仓',
      component: 'ApiSelect',
      componentProps: {
        disabled: true,
        placeholder: '请选择现场仓',
        allowClear: true,
        showSearch: true,
        api: getWarehouseSimpleList,
        labelField: 'name',
        valueField: 'id',
      },
      rules: 'required',
    },
    {
      fieldName: 'arrivalDate',
      label: '到场日',
      component: 'DatePicker',
      componentProps: {
        disabled,
        placeholder: '到场日',
        format: 'YYYY-MM-DD',
        valueFormat: 'YYYY-MM-DD',
      },
    },
    {
      fieldName: 'truckNo',
      label: '车号',
      component: 'Input',
      componentProps: {
        disabled,
        placeholder: '车号',
        allowClear: true,
      },
    },
    {
      fieldName: 'supplierId',
      label: '供应商',
      component: 'ApiSelect',
      componentProps: {
        disabled: true,
        placeholder: '请选择供应商',
        allowClear: true,
        showSearch: true,
        api: () => getSupplierSimpleList('MATERIAL'),
        labelField: 'name',
        valueField: 'id',
      },
      rules: 'required',
    },
    {
      fieldName: 'settlementMode',
      label: '结算方式',
      component: 'Select',
      defaultValue: 'PAYABLE',
      componentProps: {
        disabled,
        placeholder: '请选择结算方式',
        options: [
          { label: '对公应付', value: 'PAYABLE' },
          { label: '私户垫付待报销', value: 'PRIVATE_ADVANCE' },
        ],
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'advancePayerName',
      label: '垫付人',
      component: 'Input',
      dependencies: {
        triggerFields: ['settlementMode'],
        show: (values) => values.settlementMode === 'PRIVATE_ADVANCE',
        rules: (values) =>
          values.settlementMode === 'PRIVATE_ADVANCE' ? 'required' : null,
      },
      componentProps: {
        disabled,
        placeholder: '私户垫付人姓名',
        allowClear: true,
      },
    },
    {
      fieldName: 'invoiceType',
      label: '发票类型',
      component: 'Select',
      componentProps: {
        disabled,
        placeholder: '默认继承采购订单',
        options: getInvoiceTypeOptions(),
        allowClear: true,
      },
    },
    {
      fieldName: 'invoiceNo',
      label: '发票号码',
      component: 'Input',
      componentProps: {
        disabled,
        placeholder: '请输入发票号码',
        maxlength: 128,
        allowClear: true,
      },
    },
    {
      fieldName: 'invoiceDate',
      label: '开票日期',
      component: 'DatePicker',
      componentProps: {
        disabled,
        placeholder: '选择开票日期',
        format: 'YYYY-MM-DD',
        valueFormat: 'YYYY-MM-DD',
      },
    },
    {
      fieldName: 'invoiceFileUrl',
      label: '发票附件',
      component: 'FileUpload',
      componentProps: {
        maxNumber: 1,
        maxSize: 10,
        accept: ['pdf', 'jpg', 'jpeg', 'png'],
        showDescription: !disabled,
        disabled,
      },
      formItemClass: 'col-span-3',
    },
    {
      fieldName: 'remark',
      label: '备注',
      component: 'Textarea',
      componentProps: {
        placeholder: '请输入备注',
        autoSize: { minRows: 1, maxRows: 1 },
        disabled,
      },
      formItemClass: 'col-span-2',
    },
    {
      fieldName: 'fileUrl',
      label: '附件',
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
        showDescription: !disabled,
        disabled,
      },
      formItemClass: 'col-span-3',
    },
    {
      fieldName: 'items',
      label: '入库材料清单',
      component: 'Input',
      formItemClass: 'col-span-3',
    },
    {
      fieldName: 'discountPercent',
      label: '优惠率(%)',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        disabled,
        placeholder: '请输入优惠率',
        min: 0,
        max: 100,
        precision: 2,
      },
      rules: z.number().min(0).optional(),
    },
    {
      fieldName: 'discountPrice',
      label: '付款优惠',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        placeholder: '付款优惠',
        precision: 2,
        formatter: erpPriceInputFormatter,
        disabled: true,
      },
    },
    {
      fieldName: 'discountedPrice',
      label: '优惠后金额',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        placeholder: '优惠后金额',
        precision: 2,
        formatter: erpPriceInputFormatter,
        disabled: true,
      },
      dependencies: {
        triggerFields: ['totalPrice', 'otherPrice'],
        componentProps: (values, actions) => {
          const totalPrice = values.totalPrice || 0;
          const otherPrice = values.otherPrice || 0;

          void actions.setFieldValue(
            'discountedPrice',
            totalPrice - otherPrice,
          );
          return {};
        },
      },
    },
    {
      fieldName: 'otherPrice',
      label: '其他费用',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        disabled,
        placeholder: '请输入其他费用',
        precision: 2,
        formatter: erpPriceInputFormatter,
      },
    },
    {
      fieldName: 'accountId',
      label: '结算账户',
      component: 'ApiSelect',
      componentProps: {
        disabled,
        placeholder: '请选择结算账户',
        allowClear: true,
        showSearch: true,
        api: getAccountSimpleList,
        labelField: 'name',
        valueField: 'id',
      },
    },
    {
      fieldName: 'totalPrice',
      label: '应付金额',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        precision: 2,
        min: 0,
        disabled: true,
      },
      rules: z.number().min(0).optional(),
    },
  ];
}

/** 表单的明细表格列 */
export function useFormItemColumns(
  formData?: any[],
  disabled?: boolean,
): VxeTableGridOptions['columns'] {
  return [
    { type: 'seq', title: '序号', minWidth: 50, fixed: 'left' },
    {
      field: 'inKey',
      title: '入库唯一Key',
      minWidth: 210,
      slots: { default: 'inKey' },
    },
    {
      field: 'boqItemId',
      title: '材料名称',
      minWidth: 200,
      slots: { default: 'boqItemId' },
    },
    {
      field: 'itemCode',
      title: '材料编码',
      minWidth: 120,
    },
    {
      field: 'spec',
      title: '规格型号',
      minWidth: 130,
      showOverflow: 'tooltip',
    },
    {
      field: 'unit',
      title: '单位',
      minWidth: 80,
    },
    {
      field: 'remark',
      title: '备注',
      minWidth: 150,
      slots: { default: 'remark' },
    },
    {
      field: 'totalCount',
      title: '原数量',
      formatter: 'formatAmount3',
      minWidth: 120,
      fixed: 'right',
      visible: formData && formData[0]?.orderItemId !== undefined,
    },
    {
      field: 'inCount',
      title: '已入库',
      formatter: 'formatAmount3',
      minWidth: 120,
      fixed: 'right',
      visible: formData && formData[0]?.inCount !== undefined,
    },
    {
      field: 'count',
      title: '数量',
      minWidth: 120,
      fixed: 'right',
      slots: { default: 'count' },
    },
    {
      field: 'purchasePrice',
      title: '采购单价',
      fixed: 'right',
      minWidth: 120,
      slots: { default: 'purchasePrice' },
    },
    {
      field: 'totalProductPrice',
      fixed: 'right',
      title: '材料金额',
      minWidth: 120,
      formatter: 'formatAmount2',
    },
    {
      fixed: 'right',
      field: 'taxPercent',
      title: '税率(%)',
      minWidth: 105,
      slots: { default: 'taxPercent' },
    },
    {
      fixed: 'right',
      field: 'taxPrice',
      title: '税额',
      minWidth: 120,
      formatter: 'formatAmount2',
    },
    {
      field: 'totalPrice',
      fixed: 'right',
      title: '含税金额',
      minWidth: 120,
      formatter: 'formatAmount2',
    },
    {
      title: '操作',
      width: 50,
      fixed: 'right',
      slots: { default: 'actions' },
      visible: !disabled,
    },
  ];
}

/** 列表的搜索表单 */
export function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'no',
      label: '入库单号',
      component: 'Input',
      componentProps: {
        placeholder: '请输入入库单号',
        allowClear: true,
      },
    },
    {
      fieldName: 'inKey',
      label: '入库唯一Key',
      component: 'Input',
      componentProps: {
        placeholder: '输入 入库单号-物料编码',
        allowClear: true,
      },
    },
    {
      fieldName: 'projectId',
      label: '项目',
      component: 'ApiSelect',
      componentProps: {
        placeholder: '请选择项目',
        allowClear: true,
        showSearch: true,
        api: getProjectSimpleList,
        labelField: 'name',
        valueField: 'id',
      },
    },
    {
      fieldName: 'inTime',
      label: '入库时间',
      component: 'RangePicker',
      componentProps: {
        ...getRangePickerDefaultProps(),
        allowClear: true,
      },
    },
    {
      fieldName: 'supplierId',
      label: '供应商',
      component: 'ApiSelect',
      componentProps: {
        placeholder: '请选择供应商',
        allowClear: true,
        showSearch: true,
        api: () => getSupplierSimpleList('MATERIAL'),
        labelField: 'name',
        valueField: 'id',
      },
    },
    {
      fieldName: 'warehouseId',
      label: '现场仓',
      component: 'ApiSelect',
      componentProps: {
        placeholder: '请选择现场仓',
        allowClear: true,
        showSearch: true,
        api: getWarehouseSimpleList,
        labelField: 'name',
        valueField: 'id',
      },
    },
    {
      fieldName: 'creator',
      label: '创建人',
      component: 'ApiSelect',
      componentProps: {
        placeholder: '请选择创建人',
        allowClear: true,
        showSearch: true,
        api: getSimpleUserList,
        labelField: 'nickname',
        valueField: 'id',
      },
    },
    {
      fieldName: 'orderNo',
      label: '关联订单',
      component: 'Input',
      componentProps: {
        placeholder: '请输入关联订单号',
        allowClear: true,
      },
    },
    {
      fieldName: 'settlementMode',
      label: '结算方式',
      component: 'Select',
      componentProps: {
        options: [
          { label: '对公应付', value: 'PAYABLE' },
          { label: '私户垫付待报销', value: 'PRIVATE_ADVANCE' },
        ],
        allowClear: true,
        placeholder: '全部',
      },
    },
    {
      fieldName: 'invoiceType',
      label: '发票类型',
      component: 'Select',
      componentProps: {
        options: getInvoiceTypeOptions(),
        placeholder: '请选择发票类型',
        allowClear: true,
      },
    },
    {
      fieldName: 'invoiceStatus',
      label: '收票状态',
      component: 'Select',
      componentProps: {
        options: getInvoiceStatusOptions(),
        placeholder: '请选择收票状态',
        allowClear: true,
      },
    },
    {
      fieldName: 'accountId',
      label: '结算账户',
      component: 'ApiSelect',
      componentProps: {
        placeholder: '请选择结算账户',
        allowClear: true,
        showSearch: true,
        api: getAccountSimpleList,
        labelField: 'name',
        valueField: 'id',
      },
    },
    {
      fieldName: 'paymentStatus',
      label: '付款状态',
      component: 'Select',
      componentProps: {
        options: [
          { label: '未付款', value: 0 },
          { label: '部分付款', value: 1 },
          { label: '全部付款', value: 2 },
        ],
        placeholder: '请选择付款状态',
        allowClear: true,
      },
    },
    {
      fieldName: 'status',
      label: '审批状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(DICT_TYPE.ERP_AUDIT_STATUS, 'number'),
        placeholder: '请选择审批状态',
        allowClear: true,
      },
    },
    {
      fieldName: 'remark',
      label: '备注',
      component: 'Input',
      componentProps: {
        placeholder: '请输入备注',
        allowClear: true,
      },
    },
  ];
}

/** 列表的字段 */
export function useGridColumns(): VxeTableGridOptions['columns'] {
  return [
    {
      type: 'checkbox',
      width: 50,
      fixed: 'left',
    },
    {
      field: 'no',
      title: '入库单号',
      width: 200,
      fixed: 'left',
    },
    {
      field: 'orderNo',
      title: '关联订单',
      width: 185,
    },
    {
      field: 'itemNames',
      title: '材料信息',
      showOverflow: 'tooltip',
      minWidth: 160,
    },
    {
      field: 'supplierName',
      title: '供应商',
      minWidth: 120,
    },
    {
      field: 'settlementMode',
      title: '结算方式',
      minWidth: 150,
      formatter: ({ row }) => {
        if (row.settlementMode === 'PRIVATE_ADVANCE') {
          const remaining =
            Number(row.totalPrice ?? 0) - Number(row.paymentPrice ?? 0);
          return remaining > 0
            ? `私户垫付·待报销${row.advancePayerName ? `（${row.advancePayerName}）` : ''}`
            : '私户垫付·已核销';
        }
        return '对公应付';
      },
    },
    {
      field: 'invoiceType',
      title: '发票类型',
      width: 110,
      cellRender: {
        name: 'CellDict',
        props: { type: PURCHASE_INVOICE_TYPE_DICT },
      },
    },
    {
      field: 'invoiceStatus',
      title: '收票状态',
      width: 110,
      cellRender: {
        name: 'CellDict',
        props: { type: PURCHASE_INVOICE_STATUS_DICT },
      },
    },
    {
      field: 'invoiceNo',
      title: '发票号码',
      minWidth: 150,
    },
    {
      field: 'inTime',
      title: '入库时间',
      width: 160,
      formatter: 'formatDate',
    },
    {
      field: 'creatorName',
      title: '创建人',
      minWidth: 120,
    },
    {
      field: 'totalCount',
      title: '总数量',
      formatter: 'formatAmount3',
      minWidth: 120,
    },
    {
      field: 'totalPrice',
      title: '应付金额',
      formatter: 'formatAmount2',
      minWidth: 120,
    },
    {
      field: 'paymentPrice',
      title: '已付金额',
      formatter: 'formatAmount2',
      minWidth: 120,
    },
    {
      field: 'unPaymentPrice',
      title: '未付金额',
      formatter: ({ row }) => {
        return `${erpNumberFormatter(row.totalPrice - row.paymentPrice, 2)}元`;
      },
      minWidth: 120,
    },
    {
      field: 'status',
      title: '审批状态',
      minWidth: 120,
      cellRender: {
        name: 'CellDict',
        props: { type: DICT_TYPE.ERP_AUDIT_STATUS },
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

/** 列表的搜索表单（采购订单选择器） */
export function useOrderGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'no',
      label: '订单单号',
      component: 'Input',
      componentProps: {
        placeholder: '请输入订单单号',
        allowClear: true,
      },
    },
    {
      fieldName: 'projectId',
      label: '项目',
      component: 'ApiSelect',
      componentProps: {
        placeholder: '请选择项目',
        allowClear: true,
        showSearch: true,
        api: getProjectSimpleList,
        labelField: 'name',
        valueField: 'id',
      },
    },
    {
      fieldName: 'orderTime',
      label: '订单时间',
      component: 'RangePicker',
      componentProps: {
        ...getRangePickerDefaultProps(),
        allowClear: true,
      },
    },
  ];
}

/** 列表的字段（采购订单选择器） */
export function useOrderGridColumns(): VxeTableGridOptions['columns'] {
  return [
    {
      type: 'radio',
      width: 50,
      fixed: 'left',
    },
    {
      field: 'no',
      title: '订单单号',
      width: 200,
      fixed: 'left',
    },
    {
      field: 'itemNames',
      title: '材料信息',
      showOverflow: 'tooltip',
      minWidth: 160,
    },
    {
      field: 'supplierName',
      title: '供应商',
      minWidth: 120,
    },
    {
      field: 'orderTime',
      title: '订单时间',
      width: 160,
      formatter: 'formatDate',
    },
    {
      field: 'creatorName',
      title: '创建人',
      minWidth: 120,
    },
    {
      field: 'totalCount',
      title: '总数量',
      formatter: 'formatAmount3',
      minWidth: 120,
    },
    {
      field: 'inCount',
      title: '入库数量',
      formatter: 'formatAmount3',
      minWidth: 120,
    },
    {
      field: 'totalProductPrice',
      title: '金额合计',
      formatter: 'formatAmount2',
      minWidth: 120,
    },
    {
      field: 'totalPrice',
      title: '含税金额',
      formatter: 'formatAmount2',
      minWidth: 120,
    },
  ];
}
