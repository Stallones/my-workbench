import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLogApi } from '#/api/erp/construction/construction-log';

import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getRangePickerDefaultProps } from '#/utils';

export { toDateString } from '../../finance/owner-constants';
export { getErrorMessage } from '../../finance/pricing/data';

export const WEATHER_OPTIONS = [
  { label: '晴', value: 'SUNNY' },
  { label: '阴', value: 'CLOUDY' },
  { label: '雨', value: 'RAINY' },
  { label: '雪', value: 'SNOWY' },
] as const;

export const QUALITY_CERT_OPTIONS = [
  { label: '有', value: '有' },
  { label: '无', value: '无' },
  { label: '未开箱', value: '未开箱' },
  { label: '/', value: '/' },
];

export const SOURCE_TYPE_OPTIONS = [
  { label: '人工填报', value: 'MANUAL' },
  { label: 'AI 代填', value: 'AI' },
];

const WEATHER_LABEL_MAP: Record<string, string> = {
  CLOUDY: '阴',
  RAINY: '雨',
  SNOWY: '雪',
  SUNNY: '晴',
};

export function formatWeatherSummary(
  row: Partial<ErpConstructionLogApi.ConstructionLog>,
): string {
  const labels = (row.weatherTypes || [])
    .map((code) => WEATHER_LABEL_MAP[code] || code)
    .filter(Boolean);
  const weatherText = labels.length > 0 ? labels.join(' / ') : '-';
  const tMin = row.tempMin?.trim();
  const tMax = row.tempMax?.trim();
  if (tMin || tMax) {
    return `${weatherText}（${tMin || '?'}~${tMax || '?'}℃）`;
  }
  return weatherText;
}

export function getSourceTypeTag(sourceType?: string) {
  if (sourceType === 'AI') {
    return { color: 'purple', label: 'AI 代填' };
  }
  return { color: 'blue', label: '人工填报' };
}

export function getMaterialSourceTag(sourceBillType?: string) {
  if (sourceBillType === 'OWNER_SUPPLIED_IN') {
    return { color: 'blue', label: '甲供' };
  }
  if (sourceBillType === 'PURCHASE_IN') {
    return { color: 'orange', label: '采购' };
  }
  return { color: 'default', label: '手填' };
}

export interface OptionalMaterialColumnDef {
  detailWidth: number;
  editorWidth: number;
  inputType: 'select' | 'text';
  key: string;
  label: string;
  options?: { label: string; value: string }[];
  pdfWeight: number;
  placement: 'afterDate' | 'afterName' | 'afterQuantity';
  placeholder?: string;
  redWhenValue?: string;
  storage: 'extra' | 'field';
}

export const DEFAULT_LEGACY_OPTIONAL_COLUMNS = [
  'positionNo',
  'qualityCertStatus',
];

/**
 * 第 2 页材料汇总表可扩展可选列注册表
 * 后续新增列只需在此追加定义（storage: 'extra'），前后端表格与 PDF 自动联动
 */
export const OPTIONAL_MATERIAL_COLUMNS: OptionalMaterialColumnDef[] = [
  {
    key: 'positionNo',
    label: '位号',
    storage: 'field',
    placement: 'afterName',
    inputType: 'text',
    editorWidth: 110,
    detailWidth: 105,
    pdfWeight: 13,
    placeholder: '如 T1001',
  },
  {
    key: 'ownerCode',
    label: '甲方编码',
    storage: 'extra',
    placement: 'afterName',
    inputType: 'text',
    editorWidth: 130,
    detailWidth: 120,
    pdfWeight: 15,
    placeholder: '甲方编码',
  },
  {
    key: 'spec',
    label: '规格型号',
    storage: 'extra',
    placement: 'afterName',
    inputType: 'text',
    editorWidth: 130,
    detailWidth: 125,
    pdfWeight: 15,
    placeholder: '规格型号',
  },
  {
    key: 'qualityCertStatus',
    label: '质量证明文件',
    storage: 'field',
    placement: 'afterQuantity',
    inputType: 'select',
    options: QUALITY_CERT_OPTIONS,
    editorWidth: 115,
    detailWidth: 96,
    pdfWeight: 13,
    redWhenValue: '有',
  },
  {
    key: 'remark',
    label: '备注',
    storage: 'field',
    placement: 'afterDate',
    inputType: 'text',
    editorWidth: 140,
    detailWidth: 135,
    pdfWeight: 16,
    placeholder: '备注',
  },
];

export const OPTIONAL_MATERIAL_COLUMN_MAP = new Map<
  string,
  OptionalMaterialColumnDef
>(OPTIONAL_MATERIAL_COLUMNS.map((col) => [col.key, col]));

export const OPTIONAL_MATERIAL_COLUMN_OPTIONS = OPTIONAL_MATERIAL_COLUMNS.map(
  (col) => ({
    label: col.label,
    value: col.key,
  }),
);

/**
 * 解析启用的可选列（严格保持注册表规范顺序）：
 * - keys === undefined：历史未显式配置时按兼容默认（位号、质量证明文件）
 * - keys !== undefined：按显式配置（空数组即不启用任何可选列）
 */
export function resolveEnabledOptionalColumns(
  keys?: string[],
): OptionalMaterialColumnDef[] {
  const effectiveKeys = keys ?? DEFAULT_LEGACY_OPTIONAL_COLUMNS;
  if (effectiveKeys.length === 0) {
    return [];
  }
  const keySet = new Set(effectiveKeys);
  return OPTIONAL_MATERIAL_COLUMNS.filter((col) => keySet.has(col.key));
}

export function getOptionalColumnValue(
  row: ErpConstructionLogApi.ConstructionLogMaterial,
  col: OptionalMaterialColumnDef,
): string {
  if (col.storage === 'field') {
    if (col.key === 'positionNo') {
      return row.positionNo || '';
    }
    if (col.key === 'qualityCertStatus') {
      return row.qualityCertStatus || '';
    }
    if (col.key === 'remark') {
      return row.remark || '';
    }
    return '';
  }
  return row.extraFields?.[col.key] || '';
}

export function setOptionalColumnValue(
  row: ErpConstructionLogApi.ConstructionLogMaterial,
  col: OptionalMaterialColumnDef,
  val: string | undefined,
): void {
  const nextVal = val ?? '';
  if (col.storage === 'field') {
    if (col.key === 'positionNo') {
      row.positionNo = nextVal;
    } else if (col.key === 'qualityCertStatus') {
      row.qualityCertStatus = nextVal;
    } else if (col.key === 'remark') {
      row.remark = nextVal;
    }
    return;
  }
  if (!row.extraFields) {
    row.extraFields = {};
  }
  row.extraFields[col.key] = nextVal;
}

export interface PaperMaterialColumn {
  fixedKey?: 'date' | 'name' | 'qty' | 'seq' | 'unit';
  key: string;
  label: string;
  optional?: OptionalMaterialColumnDef;
  widthPercent: string;
}

export function buildPaperMaterialColumns(
  optionalKeys?: string[],
): PaperMaterialColumn[] {
  const enabled = resolveEnabledOptionalColumns(optionalKeys);
  const rawCols: {
    fixedKey?: 'date' | 'name' | 'qty' | 'seq' | 'unit';
    key: string;
    label: string;
    optional?: OptionalMaterialColumnDef;
    weight: number;
  }[] = [
    { key: 'seq', fixedKey: 'seq', label: '序号', weight: 7 },
    { key: 'name', fixedKey: 'name', label: '名称', weight: 24 },
  ];

  for (const col of enabled) {
    if (col.placement === 'afterName') {
      rawCols.push({
        key: col.key,
        label: col.label,
        optional: col,
        weight: col.pdfWeight,
      });
    }
  }

  rawCols.push(
    { key: 'unit', fixedKey: 'unit', label: '单位', weight: 8 },
    { key: 'qty', fixedKey: 'qty', label: '数量', weight: 9 },
  );

  for (const col of enabled) {
    if (col.placement === 'afterQuantity') {
      rawCols.push({
        key: col.key,
        label: col.label,
        optional: col,
        weight: col.pdfWeight,
      });
    }
  }

  rawCols.push({
    key: 'date',
    fixedKey: 'date',
    label: '进场日期',
    weight: 20,
  });

  for (const col of enabled) {
    if (col.placement === 'afterDate') {
      rawCols.push({
        key: col.key,
        label: col.label,
        optional: col,
        weight: col.pdfWeight,
      });
    }
  }

  const totalWeight = rawCols.reduce((sum, col) => sum + col.weight, 0) || 1;
  return rawCols.map((col) => ({
    key: col.key,
    fixedKey: col.fixedKey,
    label: col.label,
    optional: col.optional,
    widthPercent: `${((col.weight / totalWeight) * 100).toFixed(2)}%`,
  }));
}

export function buildDailyArrivalSummary(
  materials?: ErpConstructionLogApi.ConstructionLogMaterial[],
  optionalKeys?: string[],
): string {
  const dailyRows = (materials || []).filter(
    (item) => Boolean(item.isDailyArrival) && item.materialName?.trim(),
  );
  if (dailyRows.length === 0) {
    return '/';
  }
  const showPositionNo = resolveEnabledOptionalColumns(optionalKeys).some(
    (col) => col.key === 'positionNo',
  );
  return dailyRows
    .map((item, idx) => {
      const parts = [`${idx + 1}. ${item.materialName?.trim() || '-'}`];
      if (showPositionNo && item.positionNo?.trim()) {
        parts[0] += `（位号：${item.positionNo.trim()}）`;
      }
      const qtyStr = formatQuantityDisplay(item.quantity);
      if (qtyStr) {
        parts.push(qtyStr);
      }
      if (item.unit?.trim()) {
        parts.push(item.unit.trim());
      }
      return parts.join(' ');
    })
    .join('\n');
}

export function formatQuantityDisplay(qty?: number | string | null): string {
  if (qty === undefined || qty === null || qty === '') {
    return '';
  }
  const num = Number(qty);
  if (!Number.isFinite(num)) {
    return String(qty);
  }
  return String(Number(num.toFixed(6)));
}

/** 搜索表单定义 */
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
        api: () => getProjectSimpleList(),
        labelField: 'name',
        valueField: 'id',
      },
    },
    {
      fieldName: 'logDate',
      label: '日志日期',
      component: 'RangePicker',
      componentProps: {
        ...getRangePickerDefaultProps(),
        allowClear: true,
      },
    },
    {
      fieldName: 'logNo',
      label: '编号/版号',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: '如 HFL-WX-2026-001',
      },
    },
    {
      fieldName: 'sourceType',
      label: '填报来源',
      component: 'Select',
      componentProps: {
        allowClear: true,
        options: SOURCE_TYPE_OPTIONS,
        placeholder: '全部来源',
      },
    },
    {
      fieldName: 'keyword',
      label: '关键字',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: '工程名称/工作内容/协调事项',
      },
    },
  ];
}

/** 列表列定义 */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionLogApi.ConstructionLog>['columns'] {
  return [
    { type: 'seq', width: 55, title: '序号' },
    {
      field: 'logNo',
      title: '编号/版号',
      minWidth: 155,
      slots: { default: 'logNo' },
    },
    {
      field: 'logDate',
      title: '日期',
      width: 115,
      slots: { default: 'logDate' },
    },
    { field: 'projectName', title: '所属项目', minWidth: 150 },
    { field: 'engineeringName', title: '工程名称', minWidth: 180 },
    {
      field: 'weatherTypes',
      title: '天气与气温',
      minWidth: 145,
      formatter: ({ row }) => formatWeatherSummary(row),
    },
    {
      field: 'workerCount',
      title: '施工/管理人员',
      width: 120,
      align: 'center',
      formatter: ({ row }) =>
        `${row.workerCount ?? '-'}人 / ${row.managerCount ?? '-'}人`,
    },
    {
      field: 'dailyArrivalText',
      title: '当日到货材料设备',
      minWidth: 170,
      showOverflow: 'tooltip',
    },
    {
      field: 'materialCount',
      title: '汇总材料项',
      width: 100,
      align: 'center',
      formatter: ({ cellValue }) => `${cellValue ?? 0} 项`,
    },
    {
      field: 'sourceType',
      title: '来源',
      width: 95,
      align: 'center',
      slots: { default: 'sourceType' },
    },
    {
      field: 'createTime',
      title: '创建时间',
      width: 165,
      formatter: 'formatDateTime',
    },
    {
      title: '操作',
      width: 155,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}
