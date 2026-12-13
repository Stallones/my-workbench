import type { Dayjs } from 'dayjs';

import type { ErpWarehouseApi } from '#/api/erp/stock/warehouse';

import { getDictOptions } from '@vben/hooks';

import dayjs from 'dayjs';

import {
  getContractSimpleList,
  getProjectWarehouseListByProjectId,
} from '#/api/erp/construction/project';
import { getWarehouseSimpleList } from '#/api/erp/stock/warehouse';
import { PRICING_CATEGORY_OPTIONS } from '#/views/erp/construction/finance/pricing/data';
import { MATERIAL_CATEGORY_FALLBACK } from '#/views/erp/purchase/catalog/data';

export interface SelectOptionItem<T = number> {
  label: string;
  value: T;
}

/** 附件上传允许的扩展名 */
export const OWNER_FILE_ACCEPT = [
  'pdf',
  'doc',
  'docx',
  'xls',
  'xlsx',
  'txt',
  'jpg',
  'jpeg',
  'png',
];

/** 专业分类静态兜底（与 erp_boq_category 字典一致） */
export const BOQ_CATEGORY_FALLBACK: Array<{ label: string; value: string }> = [
  { value: 'LOW_PRESSURE', label: '低压' },
  { value: 'MID_PRESSURE', label: '中压' },
  { value: 'NON_METAL', label: '非金属' },
  { value: 'ELECTRIC_INSTRUMENT', label: '电气仪表' },
  { value: 'OTHER', label: '其他' },
  { value: 'EQUIPMENT', label: '设备' },
];

/** 获取专业分类选项（优先字典，缺失时使用静态兜底） */
export function getBoqCategoryOptions(): Array<{
  label: string;
  value: string;
}> {
  const dict = getDictOptions('erp_boq_category', 'string');
  if (dict && dict.length > 0) {
    return dict.map((item) => ({
      label: item.label,
      value: item.value,
    }));
  }
  return [...BOQ_CATEGORY_FALLBACK];
}

/** 获取专业分类展示名称（兼容计价清单 11 大分类、物料清单分类与传统 BOQ 分类） */
export function getBoqCategoryLabel(category?: string): string {
  if (!category) {
    return '-';
  }
  const pricingFound = PRICING_CATEGORY_OPTIONS.find(
    (item) => item.value === category,
  );
  if (pricingFound) {
    return pricingFound.label;
  }
  const materialDict = getDictOptions('erp_material_category', 'string');
  const materialFound = (
    materialDict && materialDict.length > 0
      ? materialDict
      : MATERIAL_CATEGORY_FALLBACK
  ).find((item) => item.value === category);
  if (materialFound) {
    return materialFound.label;
  }
  const found = getBoqCategoryOptions().find((item) => item.value === category);
  return found?.label || category;
}

/** 兼容后端日期时间格式（时间戳 / ISO 字符串 / 数组）转为 Dayjs */
export function toDayjs(value: unknown): Dayjs | undefined {
  if (value === null || value === undefined || value === '') {
    return undefined;
  }
  if (dayjs.isDayjs(value)) {
    return value.isValid() ? value : undefined;
  }
  if (Array.isArray(value)) {
    if (value.length < 3) {
      return undefined;
    }
    const [year, month, day, hour = 0, minute = 0, second = 0] =
      value.map(Number);
    if (
      year === undefined ||
      month === undefined ||
      day === undefined ||
      !Number.isFinite(year) ||
      !Number.isFinite(month) ||
      !Number.isFinite(day)
    ) {
      return undefined;
    }
    const parsed = dayjs(new Date(year, month - 1, day, hour, minute, second));
    return parsed.isValid() ? parsed : undefined;
  }
  const parsed = dayjs(value as number | string);
  return parsed.isValid() ? parsed : undefined;
}

/** 格式化日期时间为 YYYY-MM-DD HH:mm:ss */
export function formatDateTimeDisplay(value: unknown): string {
  return toDayjs(value)?.format('YYYY-MM-DD HH:mm:ss') || '-';
}

/** 提取可读错误提示 */
export function getErrorMessage(error: unknown, fallback = '操作失败'): string {
  if (error instanceof Error && error.message) {
    return error.message;
  }
  if (
    error &&
    typeof error === 'object' &&
    'message' in error &&
    typeof (error as { message?: unknown }).message === 'string'
  ) {
    return (error as { message: string }).message;
  }
  return fallback;
}

/** 加载项目合同下拉选项 */
export async function loadProjectContractOptions(
  projectId?: number,
): Promise<SelectOptionItem[]> {
  if (!projectId) {
    return [];
  }
  try {
    const list = await getContractSimpleList(projectId);
    return (list || []).flatMap((item) =>
      item.id === undefined
        ? []
        : [
            {
              label: item.no ? `${item.no} ${item.name}` : item.name,
              value: item.id,
            },
          ],
    );
  } catch {
    return [];
  }
}

/**
 * 加载项目关联现场仓（优先默认仓，仅 1 个时自动选中）；
 * 当项目未配置现场仓时返回 unconfigured: true 且不降级，避免用户误选未绑定仓库导致保存报错；
 * 仅在无项目仓接口权限或请求失败时降级使用全量仓库精简列表。
 */
export async function loadProjectWarehouseOptions(
  projectId: number | undefined,
  allWarehouses: ErpWarehouseApi.Warehouse[],
): Promise<{
  autoWarehouseId?: number;
  options: SelectOptionItem[];
  unconfigured?: boolean;
}> {
  let warehousePool = allWarehouses;
  if (warehousePool.length === 0) {
    try {
      warehousePool = await getWarehouseSimpleList();
    } catch {
      warehousePool = [];
    }
  }
  const nameMap = new Map<number, string>();
  const fallbackOptions: SelectOptionItem[] = [];
  for (const w of warehousePool) {
    if (w.id !== undefined) {
      nameMap.set(w.id, w.name);
      fallbackOptions.push({ label: w.name, value: w.id });
    }
  }
  if (!projectId) {
    return {
      autoWarehouseId: undefined,
      options: fallbackOptions,
      unconfigured: false,
    };
  }
  try {
    const mapped = await getProjectWarehouseListByProjectId(projectId);
    if (mapped && mapped.length > 0) {
      const options: SelectOptionItem[] = mapped.map((item) => ({
        label:
          item.warehouseName ||
          nameMap.get(item.warehouseId) ||
          `仓库#${item.warehouseId}`,
        value: item.warehouseId,
      }));
      const defaultMapped = mapped.find((item) => item.isDefault);
      const autoWarehouseId =
        defaultMapped?.warehouseId ??
        (options.length === 1 ? options[0]?.value : undefined);
      return { autoWarehouseId, options, unconfigured: false };
    }
    return { autoWarehouseId: undefined, options: [], unconfigured: true };
  } catch {
    // 无项目仓权限或接口失败时静默降级至全量仓库列表
  }
  return {
    autoWarehouseId: undefined,
    options: fallbackOptions,
    unconfigured: false,
  };
}

/** 确保回显的仓库编号在下拉选项中存在（兼容历史单据） */
export function ensureWarehouseOption(
  options: SelectOptionItem[],
  warehouseId: number | undefined,
  allWarehouses: ErpWarehouseApi.Warehouse[],
): SelectOptionItem[] {
  if (!warehouseId || options.some((item) => item.value === warehouseId)) {
    return options;
  }
  const matched = allWarehouses.find((item) => item.id === warehouseId);
  return [
    ...options,
    {
      label: matched?.name || `仓库#${warehouseId}`,
      value: warehouseId,
    },
  ];
}
