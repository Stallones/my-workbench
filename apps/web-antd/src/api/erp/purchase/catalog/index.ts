import type { PageParam, PageResult } from '@vben/request';

import { requestClient } from '#/api/request';

export namespace ErpPurchaseCatalogApi {
  /** 发票类型 */
  export type InvoiceType = 'NONE' | 'NORMAL' | 'SPECIAL';

  /** 来源类型 */
  export type SourceType = 'MANUAL' | 'ORDER_AUTO';

  /** 采购清单 */
  export interface Catalog {
    id?: number; // 编号
    code?: string; // 编码
    category?: string; // 分类
    name: string; // 名称
    spec?: string; // 规格型号
    unit: string; // 单位
    supplierId?: number; // 供应商编号
    supplierName?: string; // 供应商名称
    refUnitPrice?: number; // 参考未税单价
    refUnitPriceTaxIncl?: number; // 参考含税单价
    defaultInvoiceType?: InvoiceType; // 默认发票类型
    defaultTaxPercent?: number; // 默认税率
    cumulativeCount?: number; // 累计采购数量
    cumulativeAmount?: number; // 累计采购含税金额
    lastPurchaseDate?: string; // 最近采购日期
    sourceType?: SourceType; // 来源类型
    status?: number; // 状态
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }

  /** 采购清单精简信息 */
  export interface CatalogSimple {
    id?: number;
    name: string;
    spec?: string;
    unit: string;
    category?: string;
    supplierId?: number;
    supplierName?: string;
    refUnitPrice?: number;
    defaultInvoiceType?: InvoiceType;
    defaultTaxPercent?: number;
    status?: number;
  }
}

/** 查询采购清单分页 */
export function getPurchaseCatalogPage(params: PageParam) {
  return requestClient.get<PageResult<ErpPurchaseCatalogApi.Catalog>>(
    '/erp/purchase-catalog/page',
    { params },
  );
}

/** 查询采购清单精简列表 */
export function getPurchaseCatalogSimpleList(params?: {
  keyword?: string;
  status?: number;
  supplierId?: number;
}) {
  return requestClient.get<ErpPurchaseCatalogApi.CatalogSimple[]>(
    '/erp/purchase-catalog/simple-list',
    { params },
  );
}

/** 查询指定供应商的物料清单完整列表 */
export function getPurchaseCatalogListBySupplier(
  supplierId: number,
  status?: number,
) {
  return requestClient.get<ErpPurchaseCatalogApi.Catalog[]>(
    '/erp/purchase-catalog/list-by-supplier',
    { params: { supplierId, status } },
  );
}

/** 查询采购清单详情 */
export function getPurchaseCatalog(id: number) {
  return requestClient.get<ErpPurchaseCatalogApi.Catalog>(
    `/erp/purchase-catalog/get?id=${id}`,
  );
}

/** 新增采购清单 */
export function createPurchaseCatalog(data: ErpPurchaseCatalogApi.Catalog) {
  return requestClient.post<number>('/erp/purchase-catalog/create', data);
}

/** 修改采购清单 */
export function updatePurchaseCatalog(data: ErpPurchaseCatalogApi.Catalog) {
  return requestClient.put('/erp/purchase-catalog/update', data);
}

/** 更新采购清单状态 */
export function updatePurchaseCatalogStatus(id: number, status: number) {
  return requestClient.put('/erp/purchase-catalog/update-status', null, {
    params: { id, status },
  });
}

/** 删除采购清单 */
export function deletePurchaseCatalog(id: number) {
  return requestClient.delete('/erp/purchase-catalog/delete', {
    params: { id },
  });
}
