import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { getDictOptions } from '@vben/hooks';

import { getNumericToneClass } from '#/adapter/vxe-table';
import { getCostCodeSimpleList } from '#/api/erp/construction/finance';
import { getProjectSimpleList } from '#/api/erp/construction/project';

import { ERP_FINANCE_DICT, formatMoney } from '../constants';
import { toDateString } from '../owner-constants';

/** 6 类有效成本（筛选仅开放有效成本，历史返工/分包仍可在列表回显） */
export const EFFECTIVE_COST_TYPE_OPTIONS = [
  { label: '人工', value: 'LABOR' },
  { label: '材料', value: 'MATERIAL' },
  { label: '机械', value: 'MACHINE' },
  { label: '费用', value: 'EXPENSE' },
  { label: '税金', value: 'TAX' },
  { label: '其他', value: 'OTHER' },
];

/** 成本类型展示（含历史 REWORK/SUBCONTRACT） */
const COST_TYPE_LABEL_MAP: Record<string, string> = {
  LABOR: '人工',
  MATERIAL: '材料',
  MACHINE: '机械',
  EXPENSE: '费用',
  TAX: '税金',
  OTHER: '其他',
  REWORK: '返工（历史）',
  SUBCONTRACT: '分包（历史）',
};

/** 成本来源类型 */
export const COST_SOURCE_TYPE_OPTIONS = [
  { label: '采购入库', value: 'PURCHASE_IN' },
  { label: '采购退货', value: 'PURCHASE_RETURN' },
  { label: '采购退货价差', value: 'PURCHASE_RETURN_DIFF' },
  { label: '机械月结', value: 'MACHINE_SETTLEMENT' },
  { label: '工资单', value: 'PAYROLL' },
  { label: '报销单', value: 'REIMBURSE' },
  { label: '餐费汇总', value: 'MEAL_SETTLEMENT' },
  { label: '餐费统计', value: 'MEAL_RECORD' },
  { label: '其他收支', value: 'OTHER_ENTRY' },
  { label: '付款', value: 'PAYMENT' },
];

/** 方向 */
export const COST_DIRECTION_OPTIONS = [
  { label: '增加成本', value: 1 },
  { label: '冲减/反冲', value: -1 },
];

/** 成本类型展示 */
export function getCostTypeLabel(value?: null | string) {
  if (!value) {
    return '';
  }
  const dictOption = getDictOptions(ERP_FINANCE_DICT.COST_TYPE, 'string').find(
    (option) => option.value === value,
  );
  return dictOption?.label ?? COST_TYPE_LABEL_MAP[value] ?? value;
}

/** 来源类型展示 */
export function getCostSourceTypeLabel(value?: null | string) {
  return (
    COST_SOURCE_TYPE_OPTIONS.find((option) => option.value === value)?.label ??
    value ??
    ''
  );
}

/** 方向展示 */
export function getCostDirectionLabel(value?: null | number) {
  if ((value ?? 1) === -1) {
    return '冲减/反冲';
  }
  return '增加成本';
}

/**
 * 带符号金额
 *
 * 后端落库时已把 direction = -1 的分录存为负值 amount，
 * 前端不得再次乘 direction，否则冲减/反冲会被负负得正。
 */
export function getSignedCostAmount(
  row: ErpConstructionFinanceApi.ProjectCost,
) {
  return row.amount ?? 0;
}

/** 项目成本台账搜索表单 */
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
      fieldName: 'costType',
      label: '成本类型',
      component: 'Select',
      componentProps: {
        options: EFFECTIVE_COST_TYPE_OPTIONS,
        allowClear: true,
        placeholder: '6 类有效成本',
      },
    },
    {
      fieldName: 'costCodeId',
      label: '成本科目',
      component: 'ApiSelect',
      componentProps: {
        api: getCostCodeSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '全部成本科目',
      },
    },
    {
      fieldName: 'sourceType',
      label: '来源类型',
      component: 'Select',
      componentProps: {
        options: COST_SOURCE_TYPE_OPTIONS,
        allowClear: true,
        placeholder: '全部来源',
      },
    },
    {
      fieldName: 'direction',
      label: '方向',
      component: 'Select',
      componentProps: {
        options: COST_DIRECTION_OPTIONS,
        allowClear: true,
        placeholder: '全部方向',
      },
    },
    {
      fieldName: 'businessDate',
      label: '业务日期',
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

/** 项目成本台账列表字段 */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionFinanceApi.ProjectCost>['columns'] {
  return [
    { type: 'seq', title: '序号', width: 60, fixed: 'left' },
    { field: 'projectName', title: '项目', minWidth: 170 },
    {
      field: 'costType',
      title: '成本类型',
      minWidth: 110,
      formatter: ({ cellValue }) => getCostTypeLabel(cellValue),
    },
    { field: 'costCodeName', title: '成本科目', minWidth: 140 },
    {
      field: 'sourceType',
      title: '来源类型',
      minWidth: 120,
      formatter: ({ cellValue }) => getCostSourceTypeLabel(cellValue),
    },
    {
      field: 'sourceNo',
      title: '来源单据号',
      minWidth: 160,
      formatter: ({ cellValue }) => cellValue || '-',
    },
    { field: 'sourceId', title: '来源单据编号', minWidth: 120 },
    {
      field: 'postingVersion',
      title: '过账版本',
      minWidth: 90,
      align: 'center',
    },
    {
      field: 'businessDate',
      title: '业务日期',
      minWidth: 115,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
    },
    {
      field: 'direction',
      title: '方向',
      minWidth: 100,
      slots: { default: 'direction' },
    },
    {
      field: 'amount',
      title: '净成本金额（元）',
      minWidth: 130,
      align: 'right',
      headerAlign: 'right',
      className: ({ row }: any) =>
        getNumericToneClass(getSignedCostAmount(row)),
      slots: { default: 'amount' },
    },
    { field: 'remark', title: '备注', minWidth: 180 },
    {
      field: 'createTime',
      title: '创建时间',
      minWidth: 160,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
    },
  ];
}

/** 金额格式化（负数红色由单元格插槽处理） */
export { formatMoney };
