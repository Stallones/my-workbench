import type { PageParam, PageResult } from '@vben/request';

import { requestClient } from '#/api/request';

export namespace ErpStockLedgerApi {
  /** 项目库存 */
  export interface ProjectStock {
    id?: number;
    projectId?: number;
    projectName?: string;
    itemSource?: string; // PRICING / CATALOG / BOQ_LEGACY
    itemId?: number;
    boqItemId?: number;
    itemCode?: string;
    itemName?: string;
    spec?: string;
    unit?: string;
    category?: string;
    scopeType?: string; // CONTRACT_IN / CONTRACT_OUT
    supplierName?: string;
    materialSource?: string; // CONTRACT / PURCHASE / OWNER_EXTRA
    contractQuantity?: number; // 合同清单量（仅 CONTRACT）
    totalInCount?: number;
    totalReturnCount?: number;
    totalConsumeCount?: number;
    valuationAmount?: number;
    warehouseId?: number;
    warehouseName?: string;
    ownerType?: string; // A 甲供 / B 乙自购
    count?: number;
    updateTime?: string;
  }

  /** 项目库存顶部汇总 */
  export interface StockSummary {
    aMaterialCount?: number;
    bMaterialCount?: number;
    bValuationAmount?: number;
  }

  /** 项目库存分页参数 */
  export interface ProjectStockPageParam extends PageParam {
    projectId?: number;
    warehouseId?: number;
    itemSource?: string;
    itemId?: number;
    boqItemId?: number;
    ownerType?: string;
    materialSource?: string;
    keyword?: string;
    onlyPositive?: boolean;
  }

  /** 库存批次 */
  export interface StockBatch {
    id?: number;
    batchNo?: string;
    projectId?: number;
    warehouseId?: number;
    ownerType?: string;
    sourceType?: string;
    sourceId?: number;
    sourceNo?: string;
    arrivalDate?: string;
    truckNo?: string;
    status?: number;
    totalAmountTaxIncl?: number;
    costBasis?: string;
    remark?: string;
    createTime?: string;
    items?: StockBatchItem[];
  }

  /** 库存批次明细 */
  export interface StockBatchItem {
    id?: number;
    batchId?: number;
    itemSource?: string;
    itemId?: number;
    boqItemId?: number;
    itemCode?: string;
    itemName?: string;
    spec?: string;
    unit?: string;
    sourceItemId?: number;
    inCount?: number;
    remainCount?: number;
    unitPrice?: number;
    unitCostTaxIncl?: number;
    amountTaxIncl?: number;
  }

  /** 库存批次分页参数 */
  export interface StockBatchPageParam extends PageParam {
    batchNo?: string;
    projectId?: number;
    warehouseId?: number;
    ownerType?: string;
    itemSource?: string;
    itemId?: number;
    boqItemId?: number;
    sourceType?: string;
    status?: number;
    arrivalDate?: string[];
    onlyPositive?: boolean;
    fifoOrder?: boolean;
  }

  /** 工程量消耗台账 */
  export interface Consumption {
    id?: number;
    sourceType?: string; // MEASUREMENT / PROGRESS
    sourceId?: number;
    sourceItemId?: number;
    projectId?: number;
    itemSource?: string;
    itemId?: number;
    boqItemId?: number;
    itemCode?: string;
    itemName?: string;
    ownerType?: string;
    warehouseId?: number;
    quantity?: number;
    unit?: string;
    status?: number; // 0 草稿 / 20 已过账 / 40 已反冲
    postingVersion?: number;
    remark?: string;
    createTime?: string;
  }

  /** 消耗台账分页参数 */
  export interface ConsumptionPageParam extends PageParam {
    projectId?: number;
    sourceType?: string;
    sourceId?: number;
    itemSource?: string;
    itemId?: number;
    boqItemId?: number;
    ownerType?: string;
    status?: number;
  }

  /** 库存流水 */
  export interface StockRecord {
    id?: number;
    itemSource?: string;
    itemId?: number;
    boqItemId?: number;
    itemCode?: string;
    itemName?: string;
    projectId?: number;
    ownerType?: string;
    warehouseId?: number;
    batchId?: number;
    batchItemId?: number;
    batchNo?: string;
    sourceType?: string;
    bizType?: number;
    bizId?: number;
    bizItemId?: number;
    bizNo?: string;
    bizTime?: string;
    postingVersion?: number;
    count?: number;
    totalCount?: number;
    unit?: string;
    unitCostTaxIncl?: number;
    amountTaxIncl?: number;
    truckNo?: string;
    remark?: string;
    createTime?: string;
  }

  /** 库存流水分页参数 */
  export interface StockRecordPageParam extends PageParam {
    projectId?: number;
    itemSource?: string;
    itemId?: number;
    boqItemId?: number;
    ownerType?: string;
    warehouseId?: number;
    batchNo?: string;
    sourceType?: string;
    bizType?: number;
    bizTime?: string[];
  }

  /** 库存对账报告 */
  export interface Reconciliation {
    stockDiff?: Record<string, any>[];
    consumptionDiff?: Record<string, any>[];
    recordDuplicates?: Record<string, any>[];
    consistent?: boolean;
  }
}

/** 查询项目库存分页 */
export function getProjectStockPage(
  params: ErpStockLedgerApi.ProjectStockPageParam,
) {
  return requestClient.get<PageResult<ErpStockLedgerApi.ProjectStock>>(
    '/erp/stock-ledger/stock-page',
    { params },
  );
}

/** 查询项目库存顶部汇总（A/B 在库品种数、B 料结存估值） */
export function getStockSummary(
  params: ErpStockLedgerApi.ProjectStockPageParam,
) {
  return requestClient.get<ErpStockLedgerApi.StockSummary>(
    '/erp/stock-ledger/stock-summary',
    { params },
  );
}

/** 查询库存批次分页 */
export function getStockBatchPage(
  params: ErpStockLedgerApi.StockBatchPageParam,
) {
  return requestClient.get<PageResult<ErpStockLedgerApi.StockBatch>>(
    '/erp/stock-ledger/batch-page',
    { params },
  );
}

/** 查询库存批次及明细 */
export function getStockBatch(id: number) {
  return requestClient.get<ErpStockLedgerApi.StockBatch>(
    '/erp/stock-ledger/batch-get',
    { params: { id } },
  );
}

/** 查询工程量消耗台账分页 */
export function getConsumptionPage(
  params: ErpStockLedgerApi.ConsumptionPageParam,
) {
  return requestClient.get<PageResult<ErpStockLedgerApi.Consumption>>(
    '/erp/stock-ledger/consumption-page',
    { params },
  );
}

/** 查询库存流水分页 */
export function getStockRecordPage(
  params: ErpStockLedgerApi.StockRecordPageParam,
) {
  return requestClient.get<PageResult<ErpStockLedgerApi.StockRecord>>(
    '/erp/stock-ledger/record-page',
    { params },
  );
}

/** 查询项目现场仓可用数量 */
export function getStockAvailable(params: {
  boqItemId?: number;
  itemId?: number;
  itemSource?: string;
  ownerType: string;
  projectId: number;
  warehouseId: number;
}) {
  return requestClient.get<number>('/erp/stock-ledger/available', { params });
}

/** 查询库存对账报告 */
export function getStockReconciliation() {
  return requestClient.get<ErpStockLedgerApi.Reconciliation>(
    '/erp/stock-ledger/reconciliation',
  );
}

/** 按批次余量重建库存聚合投影 */
export function rebuildStockProjection() {
  return requestClient.post<number>('/erp/stock-ledger/reconciliation/rebuild');
}
