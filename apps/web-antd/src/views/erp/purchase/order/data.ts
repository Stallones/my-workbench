import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';

import { DICT_TYPE } from '@vben/constants';
import { getDictOptions } from '@vben/hooks';
import { erpNumberFormatter, erpPriceInputFormatter } from '@vben/utils';

import { z } from '#/adapter/form';
import { getOwnerContractsByProjectId } from '#/api/erp/construction/owner-finance';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getAccountSimpleList } from '#/api/erp/finance/account';
import { getSupplierSimpleList } from '#/api/erp/purchase/supplier';
import { getWarehouseSimpleList } from '#/api/erp/stock/warehouse';
import { getSimpleUserList } from '#/api/system/user';
import { getRangePickerDefaultProps } from '#/utils';

/** 表单类型 */
export type FormType = 'create' | 'detail' | 'edit';

/** 发票类型字典 */
export const PURCHASE_INVOICE_DICT = 'erp_invoice_type';

/** 发票类型下拉 */
export function getInvoiceTypeOptions() {
  return getDictOptions(PURCHASE_INVOICE_DICT, 'string');
}

/** 项目合同下拉（仅业主/补充且生效，含项目级 0 选项） */
function getContractSelectProps(projectId?: number) {
  return {
    api: async () => {
      if (!projectId) {
        return [];
      }
      const contracts = await getOwnerContractsByProjectId(projectId);
      return [{ id: 0, name: '项目级（无合同）' }, ...contracts];
    },
    immediate: false,
    alwaysLoad: true,
    labelField: 'name',
    valueField: 'id',
    allowClear: true,
    showSearch: true,
    placeholder: '请选择合同（可选）',
  };
}

/** 表头表单（项目/合同/现场仓/供应商在已有明细时锁定） */
export function useFormSchema(
  formType: FormType,
  headerLocked = false,
): VbenFormSchema[] {
  const disabled = formType === 'detail';
  const lockHeader = headerLocked || disabled;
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
      label: '订单单号',
      component: 'Input',
      componentProps: {
        placeholder: '系统自动生成',
        disabled: true,
      },
    },
    {
      fieldName: 'orderTime',
      label: '订单时间',
      component: 'DatePicker',
      componentProps: {
        disabled,
        placeholder: '选择订单时间',
        showTime: true,
        format: 'YYYY-MM-DD HH:mm:ss',
        valueFormat: 'x',
      },
      rules: 'required',
    },
    {
      fieldName: 'projectId',
      label: '项目',
      component: 'ApiSelect',
      componentProps: {
        disabled: lockHeader,
        placeholder: '请选择项目',
        allowClear: true,
        showSearch: true,
        api: getProjectSimpleList,
        labelField: 'name',
        valueField: 'id',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'contractId',
      label: '合同',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['projectId'],
        componentProps: (values) => ({
          ...getContractSelectProps(values.projectId),
          disabled: lockHeader,
        }),
      },
      componentProps: {
        ...getContractSelectProps(),
        disabled: lockHeader,
      },
    },
    {
      fieldName: 'warehouseId',
      label: '现场仓',
      component: 'ApiSelect',
      componentProps: {
        disabled: lockHeader,
        placeholder: '请选择现场仓',
        allowClear: true,
        showSearch: true,
        api: getWarehouseSimpleList,
        labelField: 'name',
        valueField: 'id',
      },
      rules: 'selectRequired',
    },
    {
      label: '供应商',
      fieldName: 'supplierId',
      component: 'ApiSelect',
      componentProps: {
        disabled: lockHeader,
        placeholder: '请选择供应商',
        allowClear: true,
        showSearch: true,
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'invoiceType',
      label: '发票类型',
      component: 'Select',
      componentProps: {
        disabled,
        placeholder: '请选择发票类型',
        options: getInvoiceTypeOptions(),
      },
      rules: z.string().default('NONE'),
    },
    {
      fieldName: 'defaultTaxPercent',
      label: '默认税率(%)',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        disabled,
        placeholder: '明细未填税率时的回退值',
        min: 0,
        max: 100,
        precision: 2,
      },
      rules: z.number().min(0).max(100).default(0),
    },
    {
      fieldName: 'arrivalDate',
      label: '到场日',
      component: 'DatePicker',
      componentProps: {
        disabled,
        placeholder: '选择到场日',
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
        placeholder: '请输入车号',
        allowClear: true,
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
      rules: z.number().min(0).max(100).optional(),
    },
    {
      fieldName: 'depositPrice',
      label: '支付订金',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        disabled,
        placeholder: '请输入支付订金',
        precision: 2,
        min: 0,
      },
      rules: z.number().min(0).optional(),
    },
    {
      fieldName: 'totalCount',
      label: '明细数量',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        placeholder: '明细自动汇总',
        precision: 3,
        disabled: true,
      },
    },
    {
      fieldName: 'totalProductPrice',
      label: '未税合计',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        placeholder: '明细自动汇总',
        precision: 2,
        formatter: erpPriceInputFormatter,
        disabled: true,
      },
    },
    {
      fieldName: 'totalTaxPrice',
      label: '税额合计',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        placeholder: '明细自动汇总',
        precision: 2,
        formatter: erpPriceInputFormatter,
        disabled: true,
      },
    },
    {
      fieldName: 'totalPrice',
      label: '价税合计（优惠后）',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        placeholder: '明细自动汇总',
        precision: 2,
        formatter: erpPriceInputFormatter,
        disabled: true,
      },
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
  ];
}

/** 采购明细只读列（主子表下方子表） */
export function useItemGridColumns(): VxeTableGridOptions['columns'] {
  return [
    { type: 'seq', title: '序号', width: 55, fixed: 'left' },
    {
      field: 'category',
      title: '分类',
      width: 100,
      cellRender: {
        name: 'CellDict',
        props: { type: 'erp_boq_category' },
      },
    },
    {
      field: 'itemCode',
      title: '材料编码',
      width: 150,
    },
    {
      field: 'itemName',
      title: '材料名称',
      minWidth: 180,
    },
    {
      field: 'spec',
      title: '规格型号',
      minWidth: 140,
      showOverflow: 'tooltip',
    },
    {
      field: 'unit',
      title: '单位',
      width: 80,
    },
    {
      field: 'count',
      title: '数量',
      width: 100,
      align: 'right',
      formatter: 'formatAmount3',
    },
    {
      field: 'purchasePrice',
      title: '未税单价',
      width: 110,
      align: 'right',
      formatter: ({ cellValue }) => erpNumberFormatter(cellValue, 4),
    },
    {
      field: 'grossUnitPrice',
      title: '含税单价',
      width: 110,
      align: 'right',
      formatter: ({ cellValue }) => erpNumberFormatter(cellValue, 4),
    },
    {
      field: 'totalProductPrice',
      title: '未税金额',
      width: 120,
      align: 'right',
      formatter: 'formatAmount2',
    },
    {
      field: 'taxPercent',
      title: '税率(%)',
      width: 90,
      align: 'right',
    },
    {
      field: 'taxPrice',
      title: '税额',
      width: 110,
      align: 'right',
      formatter: 'formatAmount2',
    },
    {
      field: 'totalPriceTaxIncl',
      title: '含税金额',
      width: 120,
      align: 'right',
      formatter: 'formatAmount2',
    },
    {
      field: 'inCount',
      title: '已入库',
      width: 100,
      align: 'right',
      formatter: 'formatAmount3',
    },
    {
      field: 'remark',
      title: '备注',
      minWidth: 120,
      showOverflow: 'tooltip',
    },
    {
      title: '操作',
      width: 120,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 列表的搜索表单 */
export function useGridFormSchema(): VbenFormSchema[] {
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
      fieldName: 'orderTime',
      label: '订单时间',
      component: 'RangePicker',
      componentProps: {
        ...getRangePickerDefaultProps(),
        allowClear: true,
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
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(DICT_TYPE.ERP_AUDIT_STATUS, 'number'),
        placeholder: '请选择状态',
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
    {
      fieldName: 'inStatus',
      label: '入库状态',
      component: 'Select',
      componentProps: {
        options: [
          { label: '未入库', value: 0 },
          { label: '部分入库', value: 1 },
          { label: '全部入库', value: 2 },
        ],
        placeholder: '请选择入库状态',
        allowClear: true,
      },
    },
    {
      fieldName: 'returnStatus',
      label: '退货状态',
      component: 'Select',
      componentProps: {
        options: [
          { label: '未退货', value: 0 },
          { label: '部分退货', value: 1 },
          { label: '全部退货', value: 2 },
        ],
        placeholder: '请选择退货状态',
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
      minWidth: 140,
    },
    {
      field: 'orderTime',
      title: '订单时间',
      width: 160,
      formatter: 'formatDate',
    },
    {
      field: 'invoiceType',
      title: '发票类型',
      width: 110,
      cellRender: {
        name: 'CellDict',
        props: { type: PURCHASE_INVOICE_DICT },
      },
    },
    {
      field: 'creatorName',
      title: '创建人',
      minWidth: 110,
    },
    {
      field: 'itemCount',
      title: '明细行数',
      width: 90,
      align: 'right',
    },
    {
      field: 'totalCount',
      title: '总数量',
      formatter: 'formatAmount3',
      minWidth: 110,
    },
    {
      field: 'inCount',
      title: '入库数量',
      formatter: 'formatAmount3',
      minWidth: 110,
    },
    {
      field: 'returnCount',
      title: '退货数量',
      formatter: 'formatAmount3',
      minWidth: 110,
    },
    {
      field: 'totalProductPrice',
      title: '未税金额',
      formatter: 'formatAmount2',
      minWidth: 120,
    },
    {
      field: 'totalPrice',
      title: '含税金额',
      formatter: 'formatAmount2',
      minWidth: 120,
    },
    {
      field: 'depositPrice',
      title: '支付订金',
      formatter: 'formatAmount2',
      minWidth: 110,
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 110,
      cellRender: {
        name: 'CellDict',
        props: { type: DICT_TYPE.ERP_AUDIT_STATUS },
      },
    },
    {
      title: '操作',
      width: 260,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}
