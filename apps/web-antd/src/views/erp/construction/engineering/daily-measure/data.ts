import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionEngineeringApi } from '#/api/erp/construction/engineering';

import {
  getContractSimpleList,
  getProjectSimpleList,
} from '#/api/erp/construction/project';
import { getRangePickerDefaultProps } from '#/utils';

import { formatMoney, toDateString } from '../../finance/owner-constants';
import {
  getPricingCategoryLabel,
  parseDnNumber,
  PRICING_CATEGORY_OPTIONS,
} from '../../finance/pricing/data';

export { formatMoney, toDateString } from '../../finance/owner-constants';
export {
  buildPricingSpecSummary,
  getErrorMessage,
  getPricingCategoryLabel,
} from '../../finance/pricing/data';

export const DAILY_MEASURE_STATUS_OPTIONS = [
  { label: '草稿', value: 0 },
  { label: '已确认', value: 10 },
  { label: '已作废', value: 40 },
];

export const DAILY_MEASURE_MEASURED_OPTIONS = [
  { label: '待月度计量', value: false },
  { label: '已导入月度计量', value: true },
];

export function getDailyMeasureStatusTag(status?: number) {
  if (status === 10) {
    return { color: 'success', label: '已确认（已扣库存）' };
  }
  if (status === 40) {
    return { color: 'error', label: '已作废（已回库）' };
  }
  return { color: 'default', label: '草稿' };
}

export function getDailyMeasureMeasurementTag(
  row: ErpConstructionEngineeringApi.DailyMeasure,
) {
  if (row.status === 40) {
    return { color: 'default', label: '已作废' };
  }
  if (row.measurementId) {
    return {
      color: 'processing',
      label: row.measurementNo ? `已计量 · ${row.measurementNo}` : '已计量',
    };
  }
  if (row.status === 10) {
    return { color: 'success', label: '待月度计量' };
  }
  return { color: 'default', label: '草稿未确认' };
}

/** 可选清单多维筛选条件（与计价清单一致，不区分合同内外） */
export interface DailyCatalogFilterState {
  category?: string;
  connMethod?: string;
  dn?: string;
  keyword: string;
  material?: string;
  materialGrade?: string;
  name?: string;
}

export interface CatalogFilterableRow {
  category?: string;
  code?: string;
  connMethod?: string;
  description?: string;
  dn?: string;
  material?: string;
  materialGrade?: string;
  name?: string;
}

export const CATALOG_FILTER_FIELDS = [
  'name',
  'material',
  'materialGrade',
  'connMethod',
  'dn',
] as const;

export type CatalogFilterFieldKey = (typeof CATALOG_FILTER_FIELDS)[number];

/** 多维交叉筛选（忽略 skipField，保留其余条件以生成实时联动下拉选项） */
export function filterCatalogRows<T extends CatalogFilterableRow>(
  rows: T[],
  filter: DailyCatalogFilterState,
  skipField?: 'category' | CatalogFilterFieldKey,
): T[] {
  const kw = filter.keyword.trim().toLowerCase();
  return rows.filter((row) => {
    if (
      skipField !== 'category' &&
      filter.category &&
      row.category !== filter.category
    ) {
      return false;
    }
    if (skipField !== 'name' && filter.name && row.name !== filter.name) {
      return false;
    }
    if (
      skipField !== 'material' &&
      filter.material &&
      row.material !== filter.material
    ) {
      return false;
    }
    if (
      skipField !== 'materialGrade' &&
      filter.materialGrade &&
      row.materialGrade !== filter.materialGrade
    ) {
      return false;
    }
    if (
      skipField !== 'connMethod' &&
      filter.connMethod &&
      row.connMethod !== filter.connMethod
    ) {
      return false;
    }
    if (skipField !== 'dn' && filter.dn && row.dn !== filter.dn) {
      return false;
    }
    if (kw) {
      const text = [
        row.code,
        row.name,
        row.material,
        row.materialGrade,
        row.connMethod,
        row.dn,
        row.description,
      ]
        .filter(Boolean)
        .join(' ')
        .toLowerCase();
      if (!text.includes(kw)) {
        return false;
      }
    }
    return true;
  });
}

/** 计算各维度可选值（DN 按数字升序） */
export function computeCatalogFilterOptions(
  rows: CatalogFilterableRow[],
  filter: DailyCatalogFilterState,
) {
  const categorySet = new Set<string>();
  for (const row of filterCatalogRows(rows, filter, 'category')) {
    if (row.category) {
      categorySet.add(row.category);
    }
  }
  const categoryOptions = PRICING_CATEGORY_OPTIONS.filter((opt) =>
    categorySet.has(opt.value),
  ).map((opt) => ({ label: opt.label, value: opt.value }));

  const fieldOptions: Record<
    CatalogFilterFieldKey,
    Array<{ label: string; value: string }>
  > = {
    name: [],
    material: [],
    materialGrade: [],
    connMethod: [],
    dn: [],
  };

  for (const field of CATALOG_FILTER_FIELDS) {
    const matched = filterCatalogRows(rows, filter, field);
    const valSet = new Set<string>();
    for (const row of matched) {
      const val = row[field];
      if (val) {
        valSet.add(val);
      }
    }
    const sorted = [...valSet].toSorted((a, b) => {
      if (field === 'dn') {
        const na = parseDnNumber(a);
        const nb = parseDnNumber(b);
        if (na !== nb) {
          return na - nb;
        }
      }
      return a.localeCompare(b, 'zh-CN');
    });
    fieldOptions[field] = sorted.map((val) => ({ label: val, value: val }));
  }

  return {
    categoryOptions,
    getCategoryLabel: getPricingCategoryLabel,
    ...fieldOptions,
  };
}

/** 分页查询表单 Schema */
export function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'projectId',
      label: '所属项目',
      component: 'ApiSelect',
      componentProps: {
        allowClear: true,
        showSearch: true,
        optionFilterProp: 'label',
        placeholder: '全部项目',
        api: getProjectSimpleList,
        labelField: 'name',
        valueField: 'id',
      },
    },
    {
      fieldName: 'periodYm',
      label: '归属月份',
      component: 'DatePicker',
      componentProps: {
        picker: 'month',
        valueFormat: 'YYYY-MM',
        placeholder: '选择月份',
        allowClear: true,
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        allowClear: true,
        options: DAILY_MEASURE_STATUS_OPTIONS,
        placeholder: '全部状态',
      },
    },
    {
      fieldName: 'measured',
      label: '月度计量',
      component: 'Select',
      componentProps: {
        allowClear: true,
        options: DAILY_MEASURE_MEASURED_OPTIONS,
        placeholder: '全部',
      },
    },
    {
      fieldName: 'contractId',
      label: '业主合同',
      component: 'ApiSelect',
      componentProps: {
        allowClear: true,
        showSearch: true,
        optionFilterProp: 'label',
        placeholder: '全部合同',
        api: () => getContractSimpleList(),
        labelField: 'name',
        valueField: 'id',
      },
    },
    {
      fieldName: 'measureDate',
      label: '计量日期',
      component: 'RangePicker',
      componentProps: {
        ...getRangePickerDefaultProps(),
        allowClear: true,
      },
    },
    {
      fieldName: 'no',
      label: '单号',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: '输入每日计量单号',
      },
    },
  ];
}

/** 列表列定义 */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionEngineeringApi.DailyMeasure>['columns'] {
  return [
    { type: 'seq', width: 55, title: '序号' },
    { field: 'no', title: '单号', minWidth: 155, slots: { default: 'no' } },
    {
      field: 'measureDate',
      title: '计量日期',
      minWidth: 110,
      formatter: ({ cellValue }) => toDateString(cellValue) || '-',
    },
    { field: 'periodYm', title: '月份', width: 90 },
    { field: 'projectName', title: '所属项目', minWidth: 150 },
    { field: 'contractName', title: '业主合同', minWidth: 150 },
    { field: 'warehouseName', title: '扣减现场仓', minWidth: 130 },
    { field: 'itemCount', title: '条目数', width: 80, align: 'right' },
    {
      field: 'newInstallAmount',
      title: '装新小计',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'demolitionAmount',
      title: '旧件拆除小计',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'totalAmount',
      title: '当日合计',
      minWidth: 115,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 135,
      slots: { default: 'status' },
    },
    {
      field: 'measurementNo',
      title: '月度计量状态',
      minWidth: 150,
      slots: { default: 'measurement' },
    },
    { field: 'remark', title: '备注', minWidth: 140 },
    {
      title: '操作',
      width: 240,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}
