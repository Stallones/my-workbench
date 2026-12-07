import type { PageParam, PageResult } from '@vben/request';

import { requestClient } from '#/api/request';

export namespace ErpConstructionPricingApi {
  /** 范围标签：合同内 / 合同外 */
  export type PricingScopeType = 'CONTRACT_IN' | 'CONTRACT_OUT';

  /** 口径模式：统一口径 / 非标 */
  export type PricingSpecMode = 'CUSTOM' | 'STANDARD';

  /** 计价清单 11 大精细分类 */
  export type PricingCategory =
    | 'ELECTRIC_INSTRUMENT'
    | 'EQUIPMENT'
    | 'LOW_PRESSURE_FITTING'
    | 'LOW_PRESSURE_FLANGE'
    | 'LOW_PRESSURE_PIPE'
    | 'LOW_PRESSURE_VALVE'
    | 'MID_PRESSURE_FITTING'
    | 'MID_PRESSURE_FLANGE'
    | 'MID_PRESSURE_PIPE'
    | 'MID_PRESSURE_VALVE'
    | 'OTHER';

  /** 计价清单项 */
  export interface PricingItem {
    id?: number;
    projectId?: number;
    projectName?: string;
    contractId?: number;
    contractName?: string;
    scopeType?: PricingScopeType;
    scopeTypeName?: string;
    specMode?: PricingSpecMode;
    specModeName?: string;
    boqItemId?: number;
    legacyQuotaId?: number;
    code?: string;
    category?: PricingCategory;
    categoryName?: string;
    name?: string;
    material?: string;
    materialGrade?: string;
    connMethod?: string;
    dn?: string;
    description?: string;
    unit?: string;
    quantity?: number;
    unitPrice?: number;
    amount?: number;
    measuredQuantity?: number;
    measuredAmount?: number;
    remainingQuantity?: number;
    ext1?: string;
    ext2?: string;
    sort?: number;
    status?: number;
    statusName?: string;
    remark?: string;
    createTime?: string;
  }

  /** 计价清单精简项（供计量/变更/返工统一选品） */
  export interface PricingItemSimple {
    id: number;
    projectId?: number;
    contractId?: number;
    scopeType?: PricingScopeType;
    specMode?: PricingSpecMode;
    boqItemId?: number;
    legacyQuotaId?: number;
    code?: string;
    category?: PricingCategory;
    name: string;
    material?: string;
    materialGrade?: string;
    connMethod?: string;
    dn?: string;
    description?: string;
    unit?: string;
    quantity?: number;
    unitPrice?: number;
    measuredQuantity?: number;
    remainingQuantity?: number;
    status?: number;
  }

  /** 计价清单分页查询参数 */
  export interface PricingItemPageParam extends PageParam {
    projectId?: number;
    contractId?: number;
    scopeType?: string;
    specMode?: string;
    category?: string;
    code?: string;
    name?: string;
    material?: string;
    materialGrade?: string;
    connMethod?: string;
    dn?: string;
    keyword?: string;
    status?: number;
  }

  /** 计价清单新增/修改请求 */
  export interface PricingItemSaveReq {
    id?: number;
    projectId?: number;
    contractId?: number;
    code?: string;
    category: string;
    specMode?: string;
    name: string;
    material?: string;
    materialGrade?: string;
    connMethod?: string;
    dn?: string;
    description?: string;
    unit?: string;
    quantity?: number;
    unitPrice?: number;
    sort?: number;
    status?: number;
    remark?: string;
  }

  /** 多维筛选下拉选项 */
  export interface PricingFilterOptions {
    names: string[];
    materials: string[];
    materialGrades: string[];
    connMethods: string[];
    dns: string[];
  }

  /** 同步合同清单响应 */
  export interface PricingSyncResp {
    contractId: number;
    createdCount: number;
    skippedCount: number;
  }

  /** 分类计数（供左侧三级树展示） */
  export interface PricingCategoryCount {
    projectId: number;
    contractId: number;
    category: string;
    count: number;
  }

  /** 多维联动轻量聚合元组（供前端内存 0 卡顿联动筛选） */
  export interface PricingFacet {
    scopeType: string;
    specMode: string;
    category: string;
    name: string;
    material: string;
    materialGrade: string;
    connMethod: string;
    dn: string;
    sampleCode?: string;
    count: number;
  }
}

const PREFIX = '/erp/construction/pricing-item';

/** 查询计价清单分页 */
export function getPricingItemPage(
  params: ErpConstructionPricingApi.PricingItemPageParam,
) {
  return requestClient.get<PageResult<ErpConstructionPricingApi.PricingItem>>(
    `${PREFIX}/page`,
    { params },
  );
}

/** 查询计价清单详情 */
export function getPricingItem(id: number) {
  return requestClient.get<ErpConstructionPricingApi.PricingItem>(
    `${PREFIX}/get`,
    { params: { id } },
  );
}

/** 查询启用计价清单精简列表（统一选品） */
export function getPricingItemSimpleList(params?: {
  category?: string;
  contractId?: number;
  keyword?: string;
  projectId?: number;
  scopeType?: string;
}) {
  return requestClient.get<ErpConstructionPricingApi.PricingItemSimple[]>(
    `${PREFIX}/simple-list`,
    { params },
  );
}

/** 查询多维筛选下拉选项 */
export function getPricingFilterOptions(params?: {
  category?: string;
  contractId?: number;
  projectId?: number;
  scopeType?: string;
  specMode?: string;
}) {
  return requestClient.get<ErpConstructionPricingApi.PricingFilterOptions>(
    `${PREFIX}/filter-options`,
    { params },
  );
}

/** 从合同清单同步未入库的合同工作项 */
export function syncPricingFromBoq(contractId: number) {
  return requestClient.post<ErpConstructionPricingApi.PricingSyncResp>(
    `${PREFIX}/sync-from-boq`,
    undefined,
    { params: { contractId } },
  );
}

/** 新增合同外计价项 */
export function createPricingItem(
  data: ErpConstructionPricingApi.PricingItemSaveReq,
) {
  return requestClient.post<number>(`${PREFIX}/create`, data);
}

/** 修改计价项 */
export function updatePricingItem(
  data: ErpConstructionPricingApi.PricingItemSaveReq,
) {
  return requestClient.put<boolean>(`${PREFIX}/update`, data);
}

/** 删除合同外计价项 */
export function deletePricingItem(id: number) {
  return requestClient.delete<boolean>(`${PREFIX}/delete`, {
    params: { id },
  });
}

/** 查询项目/合同/分类条目数统计（左侧三级树） */
export function getPricingCategoryCounts() {
  return requestClient.get<ErpConstructionPricingApi.PricingCategoryCount[]>(
    `${PREFIX}/category-counts`,
  );
}

/** 查询多维联动轻量聚合元组（前端本地内存实时联动） */
export function getPricingFacets(params?: {
  contractId?: number;
  projectId?: number;
}) {
  return requestClient.get<ErpConstructionPricingApi.PricingFacet[]>(
    `${PREFIX}/facets`,
    { params },
  );
}
