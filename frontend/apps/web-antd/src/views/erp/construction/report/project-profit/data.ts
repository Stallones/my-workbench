import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionReportApi } from '#/api/erp/construction/report';

import { getDictOptions } from '@vben/hooks';

import { createNumericColumnOptions } from '#/adapter/vxe-table';
import { getProjectSimpleList } from '#/api/erp/construction/project';

import { formatMoney } from '../../finance/constants';

/** 项目状态兜底（字典 erp_project_status 未加载时使用） */
export const PROJECT_STATUS_FALLBACK_OPTIONS = [
  { label: '未开工', value: 0 },
  { label: '在建', value: 10 },
  { label: '已完工', value: 20 },
  { label: '已结算', value: 30 },
  { label: '已关闭', value: 40 },
];

/** 项目状态展示 */
export function getProjectStatusLabel(value?: null | number) {
  if (value === null || value === undefined) {
    return '-';
  }
  const dictOption = getDictOptions('erp_project_status', 'number').find(
    (option) => option.value === value,
  );
  return (
    dictOption?.label ??
    PROJECT_STATUS_FALLBACK_OPTIONS.find((option) => option.value === value)
      ?.label ??
    `${value}`
  );
}

/** 金额空值显示 '-'，其余按现有金额工具格式化 */
export function formatMoneyOrDash(value?: null | number | string) {
  if (value === null || value === undefined || value === '') {
    return '-';
  }
  return formatMoney(value);
}

/** 毛利率格式化：后端返回小数比率（0.1234 -> 12.34%） */
export function formatProfitRate(value?: null | number | string) {
  if (value === null || value === undefined || value === '') {
    return '-';
  }
  const rate = Number(value);
  if (!Number.isFinite(rate)) {
    return '-';
  }
  return `${(rate * 100).toFixed(2)}%`;
}

/** 是否完工/结案后仍有期末余料（黄色预警）；优先使用后端标记 */
export function hasResidualStock(row: ErpConstructionReportApi.ProjectProfit) {
  if (row.leftoverStockWarning !== undefined) {
    return row.leftoverStockWarning;
  }
  return (row.projectStatus ?? 0) >= 20 && (row.endingStockValuation ?? 0) > 0;
}

/** 项目毛利报表搜索表单 */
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
      fieldName: 'projectStatus',
      label: '项目状态',
      component: 'Select',
      componentProps: {
        options:
          getDictOptions('erp_project_status', 'number').length > 0
            ? getDictOptions('erp_project_status', 'number')
            : PROJECT_STATUS_FALLBACK_OPTIONS,
        allowClear: true,
        placeholder: '全部状态',
      },
    },
  ];
}

/** 项目毛利报表字段 */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionReportApi.ProjectProfit>['columns'] {
  return [
    {
      field: 'projectNo',
      title: '项目编号',
      minWidth: 120,
      fixed: 'left',
      slots: { default: 'projectNo' },
    },
    {
      field: 'projectName',
      title: '项目名称',
      minWidth: 190,
      fixed: 'left',
      slots: { default: 'projectName' },
    },
    {
      field: 'projectStatus',
      title: '状态',
      minWidth: 90,
      formatter: ({ cellValue }) => getProjectStatusLabel(cellValue),
    },
    {
      field: 'ownerContractAmount',
      title: '收入·业主合同额（元）',
      minWidth: 150,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoneyOrDash(cellValue),
    },
    {
      field: 'approvedOutputAmount',
      title: '收入·累计审定产值（元）',
      minWidth: 160,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoneyOrDash(cellValue),
    },
    {
      field: 'deductionAndRetentionAmount',
      title: '收入·扣款与质保金（元）',
      minWidth: 170,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoneyOrDash(cellValue),
    },
    {
      field: 'laborCost',
      title: '成本·人工（元）',
      minWidth: 125,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoneyOrDash(cellValue),
    },
    {
      field: 'materialCost',
      title: '成本·材料（元）',
      minWidth: 125,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoneyOrDash(cellValue),
    },
    {
      field: 'machineCost',
      title: '成本·机械（元）',
      minWidth: 125,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoneyOrDash(cellValue),
    },
    {
      field: 'expenseCost',
      title: '成本·费用（元）',
      minWidth: 125,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoneyOrDash(cellValue),
    },
    {
      field: 'taxCost',
      title: '成本·税金（元）',
      minWidth: 125,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoneyOrDash(cellValue),
    },
    {
      field: 'otherCost',
      title: '成本·其他（元）',
      minWidth: 125,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoneyOrDash(cellValue),
    },
    {
      field: 'totalCost',
      title: '项目总成本（元）',
      minWidth: 135,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoneyOrDash(cellValue),
    },
    {
      field: 'investedGrossProfit',
      title: '投入口径毛利（元）',
      minWidth: 140,
      ...createNumericColumnOptions({ positiveColor: true }),
      slots: { default: 'investedGrossProfit' },
    },
    {
      field: 'investedGrossProfitRate',
      title: '投入口径毛利率',
      minWidth: 130,
      ...createNumericColumnOptions({ positiveColor: true }),
      formatter: ({ cellValue }) => formatProfitRate(cellValue),
    },
    {
      field: 'endingStockValuation',
      title: '期末在库 B 料估值（元）',
      minWidth: 170,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoneyOrDash(cellValue),
    },
    {
      field: 'referenceGrossProfitWithStock',
      title: '含期末库存参考毛利（元）',
      minWidth: 175,
      ...createNumericColumnOptions({ positiveColor: true }),
      slots: { default: 'referenceGrossProfitWithStock' },
    },
    {
      field: 'reworkMemoAmount',
      title: '返工损失备忘（元）',
      minWidth: 140,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoneyOrDash(cellValue),
    },
    {
      field: 'reworkClaimAmount',
      title: '返工追偿/扣款（元）',
      minWidth: 145,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoneyOrDash(cellValue),
    },
    {
      field: 'receivableBalance',
      title: '甲方应收余额（元）',
      minWidth: 140,
      ...createNumericColumnOptions(),
      slots: { default: 'receivableBalance' },
    },
    {
      field: 'payableBalance',
      title: '乙方应付余额（元）',
      minWidth: 140,
      ...createNumericColumnOptions(),
      slots: { default: 'payableBalance' },
    },
    {
      field: 'receivedAmount',
      title: '项目实收（元）',
      minWidth: 125,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoneyOrDash(cellValue),
    },
    {
      field: 'paidAmount',
      title: '项目实付（元）',
      minWidth: 125,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoneyOrDash(cellValue),
    },
    {
      field: 'netCashFlow',
      title: '净现金流（元）',
      minWidth: 125,
      ...createNumericColumnOptions({ positiveColor: true }),
      slots: { default: 'netCashFlow' },
    },
    {
      field: 'crossProjectEstimated',
      title: '分摊口径',
      minWidth: 120,
      slots: { default: 'crossProjectEstimated' },
    },
  ];
}
