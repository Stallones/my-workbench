import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionPricingApi } from '#/api/erp/construction/pricing';

import { erpCountInputFormatter } from '@vben/utils';

import { createNumericColumnOptions } from '#/adapter/vxe-table';
import { getOwnerContractsByProjectId } from '#/api/erp/construction/owner-finance';
import { getProjectSimpleList } from '#/api/erp/construction/project';

import { formatMoney } from '../owner-constants';

/** 计价清单 11 大精细分类及默认口径 */
export const PRICING_CATEGORY_OPTIONS: Array<{
  defaultSpecMode: ErpConstructionPricingApi.PricingSpecMode;
  label: string;
  value: ErpConstructionPricingApi.PricingCategory;
}> = [
  {
    value: 'LOW_PRESSURE_PIPE',
    label: '低压管道',
    defaultSpecMode: 'STANDARD',
  },
  {
    value: 'LOW_PRESSURE_FLANGE',
    label: '低压法兰',
    defaultSpecMode: 'STANDARD',
  },
  {
    value: 'LOW_PRESSURE_VALVE',
    label: '低压阀门',
    defaultSpecMode: 'STANDARD',
  },
  {
    value: 'LOW_PRESSURE_FITTING',
    label: '低压管件',
    defaultSpecMode: 'STANDARD',
  },
  {
    value: 'MID_PRESSURE_PIPE',
    label: '中压管道',
    defaultSpecMode: 'STANDARD',
  },
  {
    value: 'MID_PRESSURE_FLANGE',
    label: '中压法兰',
    defaultSpecMode: 'STANDARD',
  },
  {
    value: 'MID_PRESSURE_VALVE',
    label: '中压阀门',
    defaultSpecMode: 'STANDARD',
  },
  {
    value: 'MID_PRESSURE_FITTING',
    label: '中压管件',
    defaultSpecMode: 'STANDARD',
  },
  {
    value: 'ELECTRIC_INSTRUMENT',
    label: '电气仪表',
    defaultSpecMode: 'CUSTOM',
  },
  { value: 'EQUIPMENT', label: '设备', defaultSpecMode: 'CUSTOM' },
  { value: 'OTHER', label: '其他', defaultSpecMode: 'CUSTOM' },
];

export const PRICING_SCOPE_OPTIONS = [
  { label: '合同内', value: 'CONTRACT_IN' },
  { label: '合同外', value: 'CONTRACT_OUT' },
];

export const PRICING_SPEC_MODE_OPTIONS = [
  { label: '统一口径', value: 'STANDARD' },
  { label: '非标', value: 'CUSTOM' },
];

export const PRICING_STATUS_OPTIONS = [
  { label: '启用', value: 0 },
  { label: '停用', value: 1 },
];

export const PRICING_TAB_OPTIONS = [
  { key: 'ALL', label: '全部' },
  { key: 'CONTRACT_IN_STANDARD', label: '合同内·统一口径' },
  { key: 'CONTRACT_IN_CUSTOM', label: '合同内·非标' },
  { key: 'CONTRACT_OUT', label: '合同外' },
] as const;

export type PricingTabKey = (typeof PRICING_TAB_OPTIONS)[number]['key'];

export type PricingFacetFieldKey =
  | 'connMethod'
  | 'dn'
  | 'material'
  | 'materialGrade'
  | 'name';

const FACET_FIELD_KEYS: PricingFacetFieldKey[] = [
  'name',
  'material',
  'materialGrade',
  'connMethod',
  'dn',
];

export const PRICING_UNIT_OPTIONS = [
  '米',
  '件',
  '个',
  '台',
  '套',
  '组',
  '项',
  '根',
  '处',
  '副',
  '吨',
  'kg',
  'm²',
  'm³',
].map((unit) => ({ label: unit, value: unit }));

export function parseDnNumber(dn: string): number {
  const match = /^(\d+)/.exec(dn);
  return match?.[1] ? Number.parseInt(match[1], 10) : Number.MAX_SAFE_INTEGER;
}

export function normalizePricingGrade(value?: string): string {
  return (value ?? '').trim().toUpperCase();
}

export function normalizePricingDn(value?: string): string {
  const compact = (value ?? '').trim().replaceAll(/\s+/g, '');
  if (!compact) {
    return '';
  }
  if (/^\d+$/.test(compact)) {
    return `${compact}mm`;
  }
  const mmMatch = /^(.+?)mm$/i.exec(compact);
  if (mmMatch?.[1]) {
    return `${mmMatch[1]}mm`;
  }
  return compact;
}

export function buildStandardDescription(draft: {
  category?: string;
  connMethod?: string;
  dn?: string;
  material?: string;
  materialGrade?: string;
  name?: string;
}): string {
  const name = (draft.name ?? '').trim();
  const categoryLabel = draft.category
    ? getPricingCategoryLabel(draft.category)
    : '';
  const material = (draft.material ?? '').trim();
  const grade = normalizePricingGrade(draft.materialGrade);
  const connMethod = (draft.connMethod ?? '').trim();
  const dn = normalizePricingDn(draft.dn);
  let materialPart = material;
  if (material && grade && grade !== material) {
    materialPart = `${material}(${grade})`;
  } else if (!material && grade) {
    materialPart = grade;
  }
  return [name, categoryLabel, materialPart, connMethod, dn]
    .filter(Boolean)
    .join('-');
}

export function findDuplicateStandardFacet(
  facets: ErpConstructionPricingApi.PricingFacet[],
  candidate: {
    category?: string;
    connMethod?: string;
    dn?: string;
    material?: string;
    materialGrade?: string;
    name?: string;
    specMode?: string;
  },
): ErpConstructionPricingApi.PricingFacet | undefined {
  if (candidate.specMode !== 'STANDARD') {
    return undefined;
  }
  const category = (candidate.category ?? '').trim();
  const name = (candidate.name ?? '').trim();
  const material = (candidate.material ?? '').trim();
  const grade = normalizePricingGrade(candidate.materialGrade);
  const connMethod = (candidate.connMethod ?? '').trim();
  const dn = normalizePricingDn(candidate.dn);
  if (!category || !name || !material || !grade || !connMethod || !dn) {
    return undefined;
  }
  return facets.find(
    (item) =>
      item.specMode === 'STANDARD' &&
      item.category === category &&
      item.name.trim() === name &&
      item.material.trim() === material &&
      normalizePricingGrade(item.materialGrade) === grade &&
      item.connMethod.trim() === connMethod &&
      normalizePricingDn(item.dn) === dn,
  );
}

function compareFieldValue(
  targetKey: PricingFacetFieldKey,
  a: string,
  b: string,
): number {
  if (targetKey === 'dn') {
    const diff = parseDnNumber(a) - parseDnNumber(b);
    if (diff !== 0) {
      return diff;
    }
  }
  return a.localeCompare(b, 'zh-Hans-CN');
}

function normalizeFacetField(
  key: PricingFacetFieldKey,
  value?: string,
): string {
  if (key === 'materialGrade') {
    return normalizePricingGrade(value);
  }
  if (key === 'dn') {
    return normalizePricingDn(value);
  }
  return (value ?? '').trim();
}

/** 根据当前分类与已填规格构建优先级排序的 AutoComplete 候选（联动命中置顶 + 合同内兜底） */
export function buildAutoCompleteOptions(
  facets: ErpConstructionPricingApi.PricingFacet[],
  category: string | undefined,
  draft: Partial<Record<PricingFacetFieldKey, string | undefined>>,
  targetKey: PricingFacetFieldKey,
): Array<{ label: string; value: string }> {
  const primaryCounts = new Map<string, number>();
  const categoryValues = new Set<string>();
  const contractValues = new Set<string>();

  facets.forEach((facet) => {
    const rawVal = facet[targetKey]?.trim();
    if (!rawVal) {
      return;
    }
    contractValues.add(rawVal);
    if (category && facet.category !== category) {
      return;
    }
    categoryValues.add(rawVal);

    const matchedOthers = FACET_FIELD_KEYS.every((key) => {
      if (key === targetKey) {
        return true;
      }
      const selected = normalizeFacetField(key, draft[key]);
      if (!selected) {
        return true;
      }
      return normalizeFacetField(key, facet[key]) === selected;
    });
    if (matchedOthers) {
      primaryCounts.set(
        rawVal,
        (primaryCounts.get(rawVal) ?? 0) + (facet.count ?? 0),
      );
    }
  });

  const seen = new Set<string>();
  const result: Array<{ label: string; value: string }> = [];

  const primaryEntries = [...primaryCounts.entries()].toSorted((a, b) =>
    compareFieldValue(targetKey, a[0], b[0]),
  );
  primaryEntries.forEach(([value, count]) => {
    seen.add(value);
    result.push({ label: `${value} (${count})`, value });
  });

  const categoryRest = [...categoryValues]
    .filter((v) => !seen.has(v))
    .toSorted((a, b) => compareFieldValue(targetKey, a, b));
  categoryRest.forEach((value) => {
    seen.add(value);
    result.push({ label: value, value });
  });

  const contractRest = [...contractValues]
    .filter((v) => !seen.has(v))
    .toSorted((a, b) => compareFieldValue(targetKey, a, b));
  contractRest.forEach((value) => {
    seen.add(value);
    result.push({ label: value, value });
  });

  return result;
}

export function filterAutoCompleteOption(
  input: string,
  option?: { value?: number | string },
): boolean {
  const keyword = input.trim().toLowerCase();
  if (!keyword) {
    return true;
  }
  return String(option?.value ?? '')
    .toLowerCase()
    .includes(keyword);
}

export function getPricingCategoryLabel(value?: string) {
  return (
    PRICING_CATEGORY_OPTIONS.find((item) => item.value === value)?.label ??
    value ??
    '-'
  );
}

export function getDefaultSpecMode(category?: string) {
  return (
    PRICING_CATEGORY_OPTIONS.find((item) => item.value === category)
      ?.defaultSpecMode ?? 'CUSTOM'
  );
}

export function getPricingScopeTag(scopeType?: string) {
  return scopeType === 'CONTRACT_IN'
    ? { color: 'blue', label: '合同内' }
    : { color: 'orange', label: '合同外' };
}

export function getPricingSpecModeTag(specMode?: string) {
  return specMode === 'STANDARD'
    ? { color: 'green', label: '统一口径' }
    : { color: 'default', label: '非标' };
}

export function getPricingStatusTag(status?: number) {
  return status === 0
    ? { color: 'success', label: '启用' }
    : { color: 'default', label: '停用' };
}

/** 拼装规格摘要，供下游单据展示 */
export function buildPricingSpecSummary(
  item?: Partial<ErpConstructionPricingApi.PricingItemSimple>,
) {
  if (!item) {
    return '';
  }
  if (item.specMode === 'STANDARD') {
    const parts = [
      item.materialGrade || item.material,
      item.connMethod,
      item.dn,
    ].filter(Boolean);
    if (parts.length > 0) {
      return parts.join(' ');
    }
  }
  return item.description || '';
}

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

/** 计价清单表格列 */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionPricingApi.PricingItem>['columns'] {
  return [
    { field: 'code', title: '编号', minWidth: 120, fixed: 'left' },
    {
      field: 'category',
      title: '分类',
      minWidth: 105,
      formatter: ({ cellValue }) => getPricingCategoryLabel(cellValue),
    },
    { field: 'name', title: '名称', minWidth: 145 },
    { field: 'material', title: '材质', minWidth: 85 },
    { field: 'materialGrade', title: '牌号', minWidth: 85 },
    { field: 'connMethod', title: '连接方式', minWidth: 95 },
    { field: 'dn', title: 'DN', minWidth: 80 },
    { field: 'unit', title: '单位', width: 70 },
    {
      field: 'quantity',
      title: '数量',
      minWidth: 95,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) =>
        cellValue === null || cellValue === undefined
          ? '-'
          : erpCountInputFormatter(cellValue),
    },
    {
      field: 'unitPrice',
      title: '价格（元）',
      minWidth: 110,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'amount',
      title: '合价（元）',
      minWidth: 115,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'scopeType',
      title: '标签',
      width: 90,
      slots: { default: 'scopeType' },
    },
    {
      field: 'specMode',
      title: '口径',
      width: 95,
      slots: { default: 'specMode' },
    },
    { field: 'description', title: '描述', minWidth: 240 },
    {
      field: 'measuredQuantity',
      title: '已计量',
      minWidth: 95,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) =>
        cellValue === null || cellValue === undefined
          ? '-'
          : erpCountInputFormatter(cellValue),
    },
    {
      field: 'status',
      title: '状态',
      width: 80,
      slots: { default: 'status' },
    },
    { field: 'remark', title: '备注', minWidth: 140 },
  ];
}

function getOwnerContractSelectProps(projectId?: number) {
  return {
    api: async () => await getOwnerContractsByProjectId(projectId),
    immediate: false,
    alwaysLoad: true,
    labelField: 'name',
    valueField: 'id',
    allowClear: true,
    showSearch: true,
    placeholder: projectId ? '请选择业主合同' : '请先选择项目',
  };
}

/** 计价清单新增/编辑弹窗表单 */
export function useFormSchema(
  getFacetOptions?: (
    key: PricingFacetFieldKey,
    values: Record<string, unknown>,
  ) => Array<{ label: string; value: string }>,
): VbenFormSchema[] {
  const isStandardContractOut = (values: Record<string, unknown>) =>
    values.scopeType !== 'CONTRACT_IN' && values.specMode === 'STANDARD';
  const isContractOut = (values: Record<string, unknown>) =>
    values.scopeType !== 'CONTRACT_IN';

  return [
    {
      fieldName: 'id',
      component: 'Input',
      dependencies: {
        show: () => false,
        triggerFields: ['id'],
      },
    },
    {
      fieldName: 'scopeType',
      component: 'Input',
      dependencies: {
        show: () => false,
        triggerFields: ['scopeType'],
      },
    },
    {
      fieldName: 'projectId',
      label: '所属项目',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['scopeType'],
        disabled: (values) => values.scopeType === 'CONTRACT_IN',
      },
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
      label: '业主合同',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['projectId', 'scopeType'],
        componentProps: (values) => ({
          ...getOwnerContractSelectProps(
            values.projectId as number | undefined,
          ),
          disabled: !values.projectId || values.scopeType === 'CONTRACT_IN',
        }),
      },
      componentProps: {
        ...getOwnerContractSelectProps(),
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'category',
      label: '分类',
      component: 'Select',
      componentProps: {
        options: PRICING_CATEGORY_OPTIONS,
        showSearch: true,
        optionFilterProp: 'label',
        placeholder: '请选择分类',
      },
      defaultValue: 'LOW_PRESSURE_PIPE',
      rules: 'selectRequired',
    },
    {
      fieldName: 'specMode',
      label: '口径模式',
      component: 'Select',
      componentProps: {
        options: PRICING_SPEC_MODE_OPTIONS,
        placeholder: '请选择口径模式',
      },
      defaultValue: 'STANDARD',
      rules: 'selectRequired',
    },
    {
      fieldName: 'code',
      label: '编号',
      component: 'Input',
      dependencies: {
        triggerFields: ['scopeType'],
        disabled: (values) => values.scopeType === 'CONTRACT_IN',
      },
      componentProps: {
        placeholder: '合同外留空自动生成 JJ 编号',
      },
    },
    {
      fieldName: 'name',
      label: '名称',
      component: 'AutoComplete',
      dependencies: {
        triggerFields: [
          'category',
          'material',
          'materialGrade',
          'connMethod',
          'dn',
        ],
        componentProps: (values) => ({
          allowClear: true,
          filterOption: filterAutoCompleteOption,
          options: getFacetOptions ? getFacetOptions('name', values) : [],
          placeholder: '如：无缝钢管 / 平焊法兰(PL/SO) / 弯头三通',
        }),
      },
      componentProps: {
        allowClear: true,
        filterOption: filterAutoCompleteOption,
        placeholder: '如：无缝钢管 / 平焊法兰(PL/SO) / 弯头三通',
      },
      rules: 'required',
    },
    {
      fieldName: 'material',
      label: '材质',
      component: 'AutoComplete',
      dependencies: {
        triggerFields: [
          'scopeType',
          'specMode',
          'category',
          'name',
          'materialGrade',
          'connMethod',
          'dn',
        ],
        required: isStandardContractOut,
        componentProps: (values) => ({
          allowClear: true,
          filterOption: filterAutoCompleteOption,
          options: getFacetOptions ? getFacetOptions('material', values) : [],
          placeholder: '如：碳钢 / 不锈钢 / PP / PPR',
        }),
      },
      componentProps: {
        allowClear: true,
        filterOption: filterAutoCompleteOption,
        placeholder: '如：碳钢 / 不锈钢 / PP / PPR',
      },
    },
    {
      fieldName: 'materialGrade',
      label: '牌号',
      component: 'AutoComplete',
      dependencies: {
        triggerFields: [
          'scopeType',
          'specMode',
          'category',
          'name',
          'material',
          'connMethod',
          'dn',
        ],
        required: isStandardContractOut,
        componentProps: (values) => ({
          allowClear: true,
          filterOption: filterAutoCompleteOption,
          options: getFacetOptions
            ? getFacetOptions('materialGrade', values)
            : [],
          placeholder: '如：20# / 304 / 316L / Q235B',
        }),
      },
      componentProps: {
        allowClear: true,
        filterOption: filterAutoCompleteOption,
        placeholder: '如：20# / 304 / 316L / Q235B',
      },
    },
    {
      fieldName: 'connMethod',
      label: '连接方式',
      component: 'AutoComplete',
      dependencies: {
        triggerFields: [
          'scopeType',
          'specMode',
          'category',
          'name',
          'material',
          'materialGrade',
          'dn',
        ],
        required: isStandardContractOut,
        componentProps: (values) => ({
          allowClear: true,
          filterOption: filterAutoCompleteOption,
          options: getFacetOptions ? getFacetOptions('connMethod', values) : [],
          placeholder: '如：电弧焊 / 氩电联焊 / 热风焊 / 法兰连接',
        }),
      },
      componentProps: {
        allowClear: true,
        filterOption: filterAutoCompleteOption,
        placeholder: '如：电弧焊 / 氩电联焊 / 热风焊 / 法兰连接',
      },
    },
    {
      fieldName: 'dn',
      label: 'DN',
      component: 'AutoComplete',
      dependencies: {
        triggerFields: [
          'scopeType',
          'specMode',
          'category',
          'name',
          'material',
          'materialGrade',
          'connMethod',
        ],
        required: isStandardContractOut,
        componentProps: (values) => ({
          allowClear: true,
          filterOption: filterAutoCompleteOption,
          options: getFacetOptions ? getFacetOptions('dn', values) : [],
          placeholder: '如：15mm / 50mm / 100mm',
        }),
      },
      componentProps: {
        allowClear: true,
        filterOption: filterAutoCompleteOption,
        placeholder: '如：15mm / 50mm / 100mm',
      },
    },
    {
      fieldName: 'unit',
      label: '单位',
      component: 'AutoComplete',
      dependencies: {
        triggerFields: ['scopeType'],
        disabled: (values) => values.scopeType === 'CONTRACT_IN',
        required: isContractOut,
      },
      componentProps: {
        allowClear: true,
        filterOption: filterAutoCompleteOption,
        options: PRICING_UNIT_OPTIONS,
        placeholder: '如：米 / 件 / 台 / 项',
      },
    },
    {
      fieldName: 'quantity',
      label: '数量',
      component: 'InputNumber',
      dependencies: {
        triggerFields: ['scopeType'],
        disabled: (values) => values.scopeType === 'CONTRACT_IN',
      },
      componentProps: {
        class: 'w-full!',
        min: 0,
        precision: 1,
        step: 1,
        placeholder: '工程量',
      },
      defaultValue: 0,
    },
    {
      fieldName: 'unitPrice',
      label: '价格',
      component: 'InputNumber',
      dependencies: {
        triggerFields: ['scopeType'],
        disabled: (values) => values.scopeType === 'CONTRACT_IN',
      },
      componentProps: {
        class: 'w-full!',
        min: 0,
        precision: 2,
        step: 1,
        placeholder: '单价（元）',
      },
      defaultValue: 0,
      rules: 'required',
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: PRICING_STATUS_OPTIONS,
        placeholder: '请选择状态',
      },
      defaultValue: 0,
    },
    {
      fieldName: 'description',
      label: '描述',
      component: 'Input',
      dependencies: {
        triggerFields: ['scopeType', 'specMode'],
        required: (values) =>
          values.scopeType !== 'CONTRACT_IN' && values.specMode !== 'STANDARD',
      },
      componentProps: {
        placeholder:
          '原规格说明或非标工作描述（如：夹套管-低压不锈钢氩电联焊直径65/100mm内）',
      },
      formItemClass: 'col-span-2',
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
