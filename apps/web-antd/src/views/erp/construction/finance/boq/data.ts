import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { getDictOptions } from '@vben/hooks';

import { z } from '#/adapter/form';
import {
  getBoqItemListByContract,
  getOwnerContractsByProjectId,
} from '#/api/erp/construction/owner-finance';
import { getProjectSimpleList } from '#/api/erp/construction/project';

import { ERP_OWNER_DICT, formatMoney } from '../owner-constants';

/** 项目合同联动下拉（仅业主/补充且生效） */
export function getContractSelectProps(projectId?: number) {
  return {
    api: async () => await getOwnerContractsByProjectId(projectId),
    immediate: false,
    alwaysLoad: true,
    labelField: 'no',
    valueField: 'id',
    allowClear: true,
    showSearch: true,
    placeholder: '请选择甲方合同',
  };
}

/** 列表的搜索表单 */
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
        placeholder: '请选择项目',
      },
    },
    {
      fieldName: 'contractId',
      label: '合同',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['projectId'],
        componentProps: (values) => getContractSelectProps(values.projectId),
      },
      componentProps: getContractSelectProps(),
    },
    {
      fieldName: 'itemCode',
      label: '清单编码',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: '请输入清单编码',
      },
    },
    {
      fieldName: 'itemName',
      label: '清单名称',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: '请输入清单名称',
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_OWNER_DICT.BOQ_ITEM_STATUS, 'number'),
        allowClear: true,
        placeholder: '请选择状态',
      },
    },
  ];
}

/** 列表的字段 */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionOwnerFinanceApi.BoqItem>['columns'] {
  return [
    { field: 'no', title: '内部号', minWidth: 150 },
    { field: 'itemCode', title: '清单编码', minWidth: 130 },
    { field: 'itemName', title: '清单名称', minWidth: 180 },
    { field: 'wbsCode', title: 'WBS', minWidth: 110 },
    { field: 'unit', title: '单位', minWidth: 80 },
    {
      field: 'quantity',
      title: '清单数量',
      minWidth: 110,
      align: 'right',
    },
    {
      field: 'unitPrice',
      title: '单价',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'amount',
      title: '金额',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'measuredQuantity',
      title: '累计计量数量',
      minWidth: 130,
      align: 'right',
    },
    {
      field: 'remainingQuantity',
      title: '剩余数量',
      minWidth: 110,
      align: 'right',
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 90,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_OWNER_DICT.BOQ_ITEM_STATUS },
      },
    },
    {
      title: '操作',
      width: 170,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 新增/修改 BOQ 的表单 */
export function useBoqFormSchema(): VbenFormSchema[] {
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
        componentProps: (values) => getContractSelectProps(values.projectId),
      },
      componentProps: {
        ...getContractSelectProps(),
        placeholder: '请先选择项目',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'parentId',
      label: '父项',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['contractId', 'id'],
        componentProps: (values) => ({
          api: async () => {
            if (!values.contractId) {
              return [];
            }
            const items = await getBoqItemListByContract(values.contractId, {
              onlyLeaf: false,
            });
            return items.filter((item) => item.id !== values.id);
          },
          immediate: false,
          alwaysLoad: true,
          labelField: 'itemName',
          valueField: 'id',
          allowClear: true,
          showSearch: true,
          placeholder: '请选择父项（可选）',
        }),
      },
      componentProps: {
        api: async () => [],
        labelField: 'itemName',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请先选择合同',
      },
    },
    {
      fieldName: 'itemCode',
      label: '清单编码',
      component: 'Input',
      componentProps: {
        placeholder: '请输入清单编码',
      },
      rules: 'required',
    },
    {
      fieldName: 'itemName',
      label: '清单名称',
      component: 'Input',
      componentProps: {
        placeholder: '请输入清单名称',
      },
      rules: 'required',
    },
    {
      fieldName: 'wbsCode',
      label: 'WBS 编码',
      component: 'Input',
      componentProps: {
        placeholder: '请输入 WBS 编码',
      },
    },
    {
      fieldName: 'unit',
      label: '单位',
      component: 'Input',
      componentProps: {
        placeholder: '请输入单位',
      },
    },
    {
      fieldName: 'quantity',
      label: '清单数量',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 4,
        step: 0.0001,
        placeholder: '请输入清单数量',
      },
      defaultValue: 0,
      rules: z.number({ message: '清单数量不能为空' }).min(0, '数量不能小于 0'),
    },
    {
      fieldName: 'unitPrice',
      label: '单价',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 0.01,
        placeholder: '请输入单价，单位：元',
      },
      defaultValue: 0,
      rules: z.number({ message: '单价不能为空' }).min(0, '单价不能小于 0'),
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_OWNER_DICT.BOQ_ITEM_STATUS, 'number'),
        placeholder: '请选择状态',
      },
      defaultValue: 0,
      rules: 'selectRequired',
    },
    {
      fieldName: 'sort',
      label: '排序',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 0,
        step: 1,
        placeholder: '请输入排序号',
      },
      defaultValue: 0,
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
  ];
}
