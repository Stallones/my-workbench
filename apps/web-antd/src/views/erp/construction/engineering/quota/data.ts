import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionEngineeringApi } from '#/api/erp/construction/engineering';

import { getDictOptions } from '@vben/hooks';

import { getOwnerContractsByProjectId } from '#/api/erp/construction/owner-finance';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { formatMoney } from '#/views/erp/construction/finance/constants';

/** 定额状态（复用 CommonStatusEnum：0 启用 / 1 停用） */
export const QUOTA_STATUS_OPTIONS = [
  { label: '启用', value: 0 },
  { label: '停用', value: 1 },
];

/** 定额状态展示 */
export function getQuotaStatusLabel(value?: null | number) {
  if (value === null || value === undefined) {
    return '';
  }
  return (
    QUOTA_STATUS_OPTIONS.find((option) => option.value === value)?.label ??
    `${value}`
  );
}

/** 定额状态标签 */
export function getQuotaStatusTag(status?: number) {
  return status === 0
    ? { color: 'success', label: getQuotaStatusLabel(status) }
    : { color: 'default', label: getQuotaStatusLabel(status) };
}

/** 错误信息兼容提取（后端业务异常或普通 Error） */
export function getErrorMessage(error: unknown, fallback = '操作失败') {
  if (
    error !== null &&
    typeof error === 'object' &&
    'message' in error &&
    typeof error.message === 'string' &&
    error.message
  ) {
    return error.message;
  }
  return fallback;
}

/** 项目下拉配置 */
export function getProjectSelectProps() {
  return {
    api: getProjectSimpleList,
    labelField: 'name',
    valueField: 'id',
    allowClear: true,
    showSearch: true,
    placeholder: '请选择项目',
  };
}

/** 业主合同下拉配置（按项目加载已生效 OWNER/SUPPLEMENT） */
export function getOwnerContractSelectProps(projectId?: number) {
  return {
    api: async () => await getOwnerContractsByProjectId(projectId),
    immediate: false,
    alwaysLoad: true,
    labelField: 'name',
    valueField: 'id',
    allowClear: true,
    showSearch: true,
    disabled: !projectId,
    placeholder: projectId ? '请选择业主合同' : '请先选择项目',
  };
}

/** 定额清单搜索表单 */
export function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'projectId',
      label: '项目',
      component: 'ApiSelect',
      componentProps: {
        ...getProjectSelectProps(),
        placeholder: '全部项目',
      },
    },
    {
      fieldName: 'contractId',
      label: '合同',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['projectId'],
        componentProps: (values) => ({
          ...getOwnerContractSelectProps(
            values.projectId as number | undefined,
          ),
          allowClear: true,
        }),
      },
      componentProps: {
        ...getOwnerContractSelectProps(),
        disabled: false,
        placeholder: '全部合同',
      },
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
      fieldName: 'groupName',
      label: '分组',
      component: 'Input',
      componentProps: {
        placeholder: '如：一、拆除项目',
        allowClear: true,
      },
    },
    {
      fieldName: 'category',
      label: '分类',
      component: 'Select',
      componentProps: {
        options: getDictOptions('erp_boq_category'),
        allowClear: true,
        placeholder: '全部分类',
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: QUOTA_STATUS_OPTIONS,
        allowClear: true,
        placeholder: '全部状态',
      },
    },
  ];
}

/** 定额清单列表字段（口径对齐合同清单） */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionEngineeringApi.Quota>['columns'] {
  return [
    { field: 'projectName', title: '项目', minWidth: 150 },
    { field: 'contractName', title: '合同', minWidth: 150 },
    { field: 'groupName', title: '分组', minWidth: 140 },
    {
      field: 'category',
      title: '分类',
      minWidth: 100,
      cellRender: {
        name: 'CellDict',
        props: { type: 'erp_boq_category' },
      },
    },
    { field: 'code', title: '定额编码', minWidth: 140 },
    { field: 'name', title: '定额名称', minWidth: 180 },
    { field: 'spec', title: '规格型号', minWidth: 130 },
    { field: 'material', title: '材质', minWidth: 90 },
    { field: 'unit', title: '单位', minWidth: 70 },
    {
      field: 'quantity',
      title: '暂估量',
      minWidth: 100,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'unitPrice',
      title: '手填单价',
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
      title: '累计已计量量',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'measuredAmount',
      title: '累计已计量额',
      minWidth: 130,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 80,
      slots: { default: 'status' },
    },
    { field: 'remark', title: '备注', minWidth: 150 },
    {
      title: '操作',
      width: 180,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 新增/修改定额清单表单 */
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
      component: 'Input',
      fieldName: 'measuredQuantity',
      dependencies: {
        triggerFields: [''],
        show: () => false,
      },
    },
    {
      fieldName: 'projectId',
      label: '项目',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['measuredQuantity'],
        componentProps: (values) => ({
          ...getProjectSelectProps(),
          disabled: Number(values.measuredQuantity ?? 0) > 0,
        }),
      },
      componentProps: getProjectSelectProps(),
      rules: 'selectRequired',
    },
    {
      fieldName: 'contractId',
      label: '业主合同',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['projectId', 'measuredQuantity'],
        componentProps: (values) => ({
          ...getOwnerContractSelectProps(
            values.projectId as number | undefined,
          ),
          disabled:
            !values.projectId || Number(values.measuredQuantity ?? 0) > 0,
        }),
      },
      componentProps: {
        ...getOwnerContractSelectProps(),
        placeholder: '请先选择项目',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'groupName',
      label: '表内分组',
      component: 'Input',
      componentProps: {
        placeholder: '如：一、拆除项目 / 二、清单外安装',
      },
    },
    {
      fieldName: 'category',
      label: '专业分类',
      component: 'Select',
      componentProps: {
        options: getDictOptions('erp_boq_category'),
        placeholder: '请选择分类',
      },
      defaultValue: 'OTHER',
    },
    {
      fieldName: 'code',
      label: '定额编码',
      component: 'Input',
      componentProps: {
        placeholder: '留空由后端自动生成 DE 编号',
      },
      help: '同合同内编码+规格不可重复；留空时后端自动生成 DE+流水',
    },
    {
      fieldName: 'name',
      label: '定额名称',
      component: 'Input',
      componentProps: {
        placeholder: '请输入定额项目名称',
      },
      rules: 'required',
    },
    {
      fieldName: 'spec',
      label: '规格型号',
      component: 'Input',
      componentProps: {
        placeholder: '请输入规格型号',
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
      label: '计量单位',
      component: 'Input',
      componentProps: {
        placeholder: '如：台 / 米 / 吨 / 项',
      },
    },
    {
      fieldName: 'quantity',
      label: '暂估量',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 6,
        step: 1,
        placeholder: '参考工程量（仅核算，不拦截计量）',
      },
      defaultValue: 0,
    },
    {
      fieldName: 'unitPrice',
      label: '手填单价',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 6,
        step: 1,
        placeholder: '元',
      },
      defaultValue: 0,
      rules: 'required',
    },
    {
      fieldName: 'sort',
      label: '排序号',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 0,
        placeholder: '越小越靠前',
      },
      defaultValue: 0,
    },
    {
      fieldName: 'sourceDesc',
      label: '来源说明',
      component: 'Input',
      componentProps: {
        placeholder: '如：2024 省安装定额 / 双方协商价库',
      },
      formItemClass: 'col-span-2',
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: QUOTA_STATUS_OPTIONS,
        placeholder: '请选择状态',
      },
      defaultValue: 0,
    },
    {
      fieldName: 'remark',
      label: '备注',
      component: 'Textarea',
      componentProps: {
        rows: 2,
        placeholder: '请输入备注（金额 = 暂估量 × 手填单价，保存后自动计算）',
      },
      formItemClass: 'col-span-2',
    },
  ];
}
