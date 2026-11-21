import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionEngineeringApi } from '#/api/erp/construction/engineering';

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

/** 定额参考库搜索表单 */
export function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'code',
      label: '定额编码',
      component: 'Input',
      componentProps: {
        placeholder: '请输入定额编码',
        allowClear: true,
      },
    },
    {
      fieldName: 'name',
      label: '定额名称',
      component: 'Input',
      componentProps: {
        placeholder: '请输入定额项目名称',
        allowClear: true,
      },
    },
    {
      fieldName: 'category',
      label: '专业类别',
      component: 'Input',
      componentProps: {
        placeholder: '如：电气 / 管道 / 拆除',
        allowClear: true,
      },
    },
    {
      fieldName: 'spec',
      label: '规格型号',
      component: 'Input',
      componentProps: {
        placeholder: '请输入规格型号',
        allowClear: true,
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

/** 定额参考库列表字段 */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionEngineeringApi.Quota>['columns'] {
  return [
    { field: 'code', title: '定额编码', minWidth: 145 },
    { field: 'name', title: '定额名称', minWidth: 180 },
    { field: 'category', title: '专业类别', minWidth: 120 },
    { field: 'spec', title: '规格型号', minWidth: 140 },
    { field: 'material', title: '材质', minWidth: 100 },
    { field: 'unit', title: '单位', minWidth: 80 },
    {
      field: 'unitPrice',
      title: '定额单价',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    { field: 'sourceDesc', title: '来源说明', minWidth: 170 },
    {
      field: 'status',
      title: '状态',
      minWidth: 90,
      slots: { default: 'status' },
    },
    { field: 'remark', title: '备注', minWidth: 160 },
    {
      title: '操作',
      width: 180,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 新增/修改定额参考库表单 */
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
      fieldName: 'code',
      label: '定额编码',
      component: 'Input',
      componentProps: {
        placeholder: '留空由后端自动生成 DE 编号',
      },
      help: '同编码可并存不同规格；留空时后端自动生成 DE+流水',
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
      fieldName: 'category',
      label: '专业类别',
      component: 'Input',
      componentProps: {
        placeholder: '如：电气 / 管道 / 拆除 / 焊装',
      },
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
        placeholder: '如：台 / 米 / 吨',
      },
    },
    {
      fieldName: 'unitPrice',
      label: '定额单价',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 1,
        placeholder: '元',
      },
      defaultValue: 0,
      rules: 'required',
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
        placeholder: '请输入备注',
      },
      formItemClass: 'col-span-2',
    },
  ];
}
