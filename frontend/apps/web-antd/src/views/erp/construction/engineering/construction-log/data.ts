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
      width: 245,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}
