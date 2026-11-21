import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpStockMaterialItemApi } from '#/api/erp/stock/material-item';

import { getOwnerContractsByProjectId } from '#/api/erp/construction/owner-finance';
import { getProjectSimpleList } from '#/api/erp/construction/project';

/** 材料清单状态（与 BOQ 清单项保持一致：0 启用 / 20 停用） */
export const MATERIAL_ITEM_STATUS_OPTIONS = [
  { label: '启用', value: 0 },
  { label: '停用', value: 20 },
];

/** 物料来源（三源总目录） */
export const MATERIAL_SOURCE_OPTIONS = [
  { label: '合同清单', value: 'CONTRACT', color: 'blue' },
  { label: '采购辅材', value: 'PURCHASE', color: 'green' },
  { label: '合同外甲供', value: 'OWNER_EXTRA', color: 'orange' },
];

/** 物料来源展示文案 */
export function getMaterialSourceLabel(source?: string) {
  return (
    MATERIAL_SOURCE_OPTIONS.find((item) => item.value === source)?.label ?? '-'
  );
}

/** 项目合同下拉（仅业主/补充且生效，含项目级 0 选项） */
function getContractSelectProps(projectId?: number, allowClear = false) {
  return {
    api: async () => {
      if (!projectId) {
        return [];
      }
      const contracts = await getOwnerContractsByProjectId(projectId);
      return [
        { id: 0, name: '项目级（无合同）' },
        ...contracts.map((contract) => ({
          ...contract,
          name: `${contract.no ?? ''} ${contract.name ?? ''}`.trim(),
        })),
      ];
    },
    immediate: false,
    alwaysLoad: true,
    labelField: 'name',
    valueField: 'id',
    allowClear,
    showSearch: true,
    placeholder: '请选择合同',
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
        placeholder: '请选择项目',
        allowClear: true,
        showSearch: true,
        api: getProjectSimpleList,
        labelField: 'name',
        valueField: 'id',
      },
    },
    {
      fieldName: 'contractId',
      label: '合同',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['projectId'],
        componentProps: (values) =>
          getContractSelectProps(values.projectId, true),
      },
      componentProps: getContractSelectProps(),
    },
    {
      fieldName: 'keyword',
      label: '关键字',
      component: 'Input',
      componentProps: {
        placeholder: '编码 / 名称 / 规格',
        allowClear: true,
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: MATERIAL_ITEM_STATUS_OPTIONS,
        placeholder: '请选择状态',
        allowClear: true,
      },
    },
  ];
}

/** 列表的字段 */
export function useGridColumns(): VxeTableGridOptions<ErpStockMaterialItemApi.MaterialItem>['columns'] {
  return [
    {
      field: 'projectName',
      title: '项目',
      minWidth: 160,
      formatter: ({ row }) =>
        row.projectName || (row.projectId ? `项目#${row.projectId}` : '-'),
    },
    {
      field: 'contractName',
      title: '合同',
      minWidth: 160,
      formatter: ({ row }) =>
        row.contractId
          ? row.contractName || `合同#${row.contractId}`
          : '项目级',
    },
    {
      field: 'materialSource',
      title: '物料来源',
      width: 120,
      formatter: ({ cellValue }) => getMaterialSourceLabel(cellValue),
    },
    {
      field: 'itemCode',
      title: '清单编码',
      minWidth: 120,
    },
    {
      field: 'itemName',
      title: '清单名称',
      minWidth: 180,
    },
    {
      field: 'spec',
      title: '规格',
      minWidth: 160,
    },
    {
      field: 'material',
      title: '材质',
      minWidth: 100,
    },
    {
      field: 'unit',
      title: '单位',
      width: 80,
    },
    {
      field: 'status',
      title: '状态',
      width: 90,
      formatter: ({ cellValue }) =>
        MATERIAL_ITEM_STATUS_OPTIONS.find((item) => item.value === cellValue)
          ?.label ?? '-',
    },
    {
      field: 'remark',
      title: '备注',
      minWidth: 160,
    },
    {
      field: 'createTime',
      title: '创建时间',
      minWidth: 160,
      formatter: 'formatDate',
    },
    {
      title: '操作',
      width: 160,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 新增/修改材料清单的表单 */
export function useFormSchema(): VbenFormSchema[] {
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
      rules: 'required',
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
      fieldName: 'spec',
      label: '规格',
      component: 'Input',
      componentProps: {
        placeholder: '请输入规格',
      },
    },
    {
      fieldName: 'material',
      label: '材质',
      component: 'Input',
      componentProps: {
        placeholder: '请输入材质',
      },
    },
    {
      fieldName: 'unit',
      label: '单位',
      component: 'Input',
      componentProps: {
        placeholder: '请输入单位',
      },
      rules: 'required',
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: MATERIAL_ITEM_STATUS_OPTIONS,
        placeholder: '请选择状态',
      },
      defaultValue: 0,
    },
    {
      fieldName: 'remark',
      label: '备注',
      component: 'Textarea',
      componentProps: {
        placeholder: '请输入备注',
        rows: 2,
      },
      formItemClass: 'col-span-2',
    },
  ];
}
