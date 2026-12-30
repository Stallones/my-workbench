import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';

import { CommonStatusEnum, DICT_TYPE } from '@vben/constants';
import { getDictOptions } from '@vben/hooks';
import { erpNumberFormatter } from '@vben/utils';

import { z } from '#/adapter/form';
import { getSupplierSimpleList } from '#/api/erp/purchase/supplier';
import { toDateString } from '#/views/erp/construction/shared/date';

/** 物料清单相关字典 */
export const PURCHASE_CATALOG_DICT = {
  CATEGORY: 'erp_material_category',
  INVOICE_TYPE: 'erp_invoice_type',
  SUPPLIER_TYPE: 'erp_supplier_type',
} as const;

/** 物料清单分类静态兜底（与 erp_material_category 字典一致） */
export const MATERIAL_CATEGORY_FALLBACK: Array<{
  label: string;
  value: string;
}> = [
  { value: 'PIPE_FITTING', label: '管材管件' },
  { value: 'VALVE_FLANGE', label: '阀门法兰' },
  { value: 'WELDING_CONSUMABLE', label: '焊材耗材' },
  { value: 'FASTENER_GASKET', label: '紧固件垫片' },
  { value: 'ANTICORROSION_INSULATION', label: '防腐保温' },
  { value: 'ELECTRIC_INSTRUMENT', label: '电气仪表' },
  { value: 'HARDWARE_PPE', label: '五金劳保' },
  { value: 'OTHER', label: '其他' },
];

/** 分类下拉 */
export function getCategoryOptions() {
  const options = getDictOptions(PURCHASE_CATALOG_DICT.CATEGORY, 'string');
  if (options && options.length > 0) {
    return options;
  }
  return MATERIAL_CATEGORY_FALLBACK.map((item) => ({
    label: item.label,
    value: item.value,
  }));
}

/** 发票类型下拉 */
export function getInvoiceTypeOptions() {
  return getDictOptions(PURCHASE_CATALOG_DICT.INVOICE_TYPE, 'string');
}

/** 新增/修改物料清单表单 */
export function useFormSchema(): VbenFormSchema[] {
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
      fieldName: 'category',
      label: '材料分类',
      component: 'Select',
      defaultValue: 'OTHER',
      componentProps: {
        options: getCategoryOptions(),
        placeholder: '请选择材料分类',
        allowClear: true,
      },
      rules: z.string().default('OTHER'),
    },
    {
      fieldName: 'name',
      label: '材料名称',
      component: 'Input',
      componentProps: {
        placeholder: '请输入材料名称',
        maxlength: 255,
      },
      rules: 'required',
    },
    {
      fieldName: 'spec',
      label: '规格型号',
      component: 'Input',
      componentProps: {
        placeholder: '请输入规格型号',
        maxlength: 128,
      },
    },
    {
      fieldName: 'unit',
      label: '单位',
      component: 'Input',
      componentProps: {
        placeholder: '请输入单位，如 kg、个、m',
        maxlength: 32,
      },
      rules: 'required',
    },
    {
      fieldName: 'supplierId',
      label: '供应商',
      component: 'ApiSelect',
      componentProps: {
        placeholder: '请选择供应商',
        allowClear: true,
        showSearch: true,
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'refUnitPrice',
      label: '参考未税单价',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        placeholder: '请输入参考未税单价',
        min: 0,
        precision: 2,
      },
      rules: z.number().min(0).optional(),
    },
    {
      fieldName: 'refUnitPriceTaxIncl',
      label: '参考含税单价',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        precision: 2,
        disabled: true,
      },
      dependencies: {
        triggerFields: ['refUnitPrice', 'defaultTaxPercent'],
        componentProps: (values, actions) => {
          const price = Number(values.refUnitPrice ?? 0);
          const taxPercent = Number(values.defaultTaxPercent ?? 0);
          const taxIncl = price * (1 + taxPercent / 100);
          void actions.setFieldValue(
            'refUnitPriceTaxIncl',
            Number(taxIncl.toFixed(2)),
          );
          return {};
        },
      },
    },
    {
      fieldName: 'defaultInvoiceType',
      label: '默认发票类型',
      component: 'Select',
      defaultValue: 'NONE',
      componentProps: {
        options: getInvoiceTypeOptions(),
        placeholder: '请选择默认发票类型',
        allowClear: true,
      },
      rules: z.string().default('NONE'),
    },
    {
      fieldName: 'defaultTaxPercent',
      label: '默认税率(%)',
      component: 'InputNumber',
      defaultValue: 0,
      componentProps: {
        class: '!w-full',
        placeholder: '请输入默认税率',
        min: 0,
        max: 100,
        precision: 2,
      },
      rules: z.number().min(0).max(100).default(0),
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'RadioGroup',
      defaultValue: CommonStatusEnum.ENABLE,
      componentProps: {
        options: getDictOptions(DICT_TYPE.COMMON_STATUS, 'number'),
        buttonStyle: 'solid',
        optionType: 'button',
      },
      rules: z.number().default(CommonStatusEnum.ENABLE),
    },
    {
      fieldName: 'remark',
      label: '备注',
      component: 'Textarea',
      componentProps: {
        placeholder: '请输入备注',
        rows: 2,
        maxlength: 500,
      },
      formItemClass: 'col-span-2',
    },
  ];
}

/** 列表搜索表单 */
export function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'code',
      label: '编码',
      component: 'Input',
      componentProps: {
        placeholder: '请输入编码',
        allowClear: true,
      },
    },
    {
      fieldName: 'name',
      label: '材料名称',
      component: 'Input',
      componentProps: {
        placeholder: '请输入材料名称',
        allowClear: true,
      },
    },
    {
      fieldName: 'category',
      label: '材料分类',
      component: 'Select',
      defaultValue: 'OTHER',
      componentProps: {
        options: getCategoryOptions(),
        placeholder: '请选择材料分类',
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
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(DICT_TYPE.COMMON_STATUS, 'number'),
        placeholder: '请选择状态',
        allowClear: true,
      },
    },
  ];
}

/** 主列表字段 */
export function useGridColumns(): VxeTableGridOptions['columns'] {
  return [
    {
      field: 'code',
      title: '编码',
      width: 170,
      fixed: 'left',
    },
    {
      field: 'category',
      title: '分类',
      width: 110,
      cellRender: {
        name: 'CellDict',
        props: { type: PURCHASE_CATALOG_DICT.CATEGORY },
      },
    },
    {
      field: 'name',
      title: '材料名称',
      minWidth: 160,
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
      field: 'supplierName',
      title: '供应商',
      minWidth: 150,
      slots: { default: 'supplierName' },
    },
    {
      field: 'refUnitPrice',
      title: '参考未税单价',
      width: 125,
      align: 'right',
      formatter: ({ cellValue }) => erpNumberFormatter(cellValue, 2),
    },
    {
      field: 'refUnitPriceTaxIncl',
      title: '参考含税单价',
      width: 125,
      align: 'right',
      formatter: ({ cellValue }) => erpNumberFormatter(cellValue, 2),
    },
    {
      field: 'defaultInvoiceType',
      title: '默认发票',
      width: 110,
      cellRender: {
        name: 'CellDict',
        props: { type: PURCHASE_CATALOG_DICT.INVOICE_TYPE },
      },
    },
    {
      field: 'defaultTaxPercent',
      title: '税率(%)',
      width: 90,
      align: 'right',
      formatter: ({ cellValue }) =>
        cellValue === null || cellValue === undefined ? '' : `${cellValue}`,
    },
    {
      field: 'cumulativeCount',
      title: '累计数量',
      width: 110,
      align: 'right',
      formatter: 'formatAmount4',
    },
    {
      field: 'cumulativeAmount',
      title: '累计含税金额',
      width: 130,
      align: 'right',
      formatter: 'formatAmount2',
    },
    {
      field: 'lastPurchaseDate',
      title: '最近采购',
      width: 110,
      formatter: ({ cellValue }) => toDateString(cellValue) || '-',
    },
    {
      field: 'status',
      title: '状态',
      width: 90,
      cellRender: {
        name: 'CellDict',
        props: { type: DICT_TYPE.COMMON_STATUS },
      },
    },
    {
      title: '操作',
      width: 180,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 同供应商供货清单只读列 */
export function useSupplierCatalogColumns(): VxeTableGridOptions['columns'] {
  return [
    {
      type: 'seq',
      title: '序号',
      width: 60,
    },
    {
      field: 'code',
      title: '编码',
      width: 170,
    },
    {
      field: 'category',
      title: '分类',
      width: 110,
      cellRender: {
        name: 'CellDict',
        props: { type: PURCHASE_CATALOG_DICT.CATEGORY },
      },
    },
    {
      field: 'name',
      title: '材料名称',
      minWidth: 160,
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
      field: 'refUnitPrice',
      title: '参考未税单价',
      width: 125,
      align: 'right',
      formatter: ({ cellValue }) => erpNumberFormatter(cellValue, 2),
    },
    {
      field: 'refUnitPriceTaxIncl',
      title: '参考含税单价',
      width: 125,
      align: 'right',
      formatter: ({ cellValue }) => erpNumberFormatter(cellValue, 2),
    },
    {
      field: 'defaultInvoiceType',
      title: '默认发票',
      width: 110,
      cellRender: {
        name: 'CellDict',
        props: { type: PURCHASE_CATALOG_DICT.INVOICE_TYPE },
      },
    },
    {
      field: 'defaultTaxPercent',
      title: '税率(%)',
      width: 90,
      align: 'right',
    },
    {
      field: 'cumulativeCount',
      title: '累计数量',
      width: 110,
      align: 'right',
      formatter: 'formatAmount4',
    },
    {
      field: 'cumulativeAmount',
      title: '累计含税金额',
      width: 130,
      align: 'right',
      formatter: 'formatAmount2',
    },
    {
      field: 'lastPurchaseDate',
      title: '最近采购',
      width: 110,
      formatter: ({ cellValue }) => toDateString(cellValue) || '-',
    },
    {
      field: 'status',
      title: '状态',
      width: 90,
      cellRender: {
        name: 'CellDict',
        props: { type: DICT_TYPE.COMMON_STATUS },
      },
    },
  ];
}
