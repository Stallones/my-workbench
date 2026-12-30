import type { ErpStockLedgerApi } from '#/api/erp/stock/ledger';

export type OwnerMovementCategory = 'ALL' | 'CONSUME' | 'IN' | 'RETURN';

export interface OwnerMovementRow extends ErpStockLedgerApi.StockRecord {
  rowKey: string;
}

const CANCEL_BIZ_TYPES = new Set([
  11, 21, 31, 33, 41, 43, 51, 61, 71, 81, 91, 101, 103, 105, 111, 121, 131, 141,
]);

const OWNER_IN_BIZ_TYPES = new Set([90, 91, 120, 121]);
const OWNER_CONSUME_BIZ_TYPES = new Set([
  100, 101, 102, 103, 104, 105, 140, 141,
]);
const OWNER_RETURN_BIZ_TYPES = new Set([110, 111]);

function buildPostingRefKey(
  bizType: number,
  record: ErpStockLedgerApi.StockRecord,
): string {
  return `${bizType}|${record.bizId ?? record.bizNo ?? ''}|${record.postingVersion ?? 0}`;
}

/**
 * 过滤被撤回/作废冲销的库存流水。
 * - showCancelled = true 时原样返回。
 * - showCancelled = false 时同时隐藏冲销流水及与之成对的原过账流水。
 */
export function filterCancelledRecords(
  records: ErpStockLedgerApi.StockRecord[],
  showCancelled: boolean,
): ErpStockLedgerApi.StockRecord[] {
  if (showCancelled) {
    return records;
  }
  const reversedOriginalKeys = new Set<string>();
  for (const record of records) {
    if (
      typeof record.bizType === 'number' &&
      CANCEL_BIZ_TYPES.has(record.bizType)
    ) {
      reversedOriginalKeys.add(buildPostingRefKey(record.bizType - 1, record));
    }
  }
  return records.filter((record) => {
    if (typeof record.bizType !== 'number') {
      return true;
    }
    if (CANCEL_BIZ_TYPES.has(record.bizType)) {
      return false;
    }
    return !reversedOriginalKeys.has(
      buildPostingRefKey(record.bizType, record),
    );
  });
}

function matchOwnerCategory(
  bizType: number | undefined,
  category: OwnerMovementCategory,
): boolean {
  if (category === 'ALL') {
    return true;
  }
  if (typeof bizType !== 'number') {
    return false;
  }
  if (category === 'IN') {
    return OWNER_IN_BIZ_TYPES.has(bizType);
  }
  if (category === 'CONSUME') {
    return OWNER_CONSUME_BIZ_TYPES.has(bizType);
  }
  return OWNER_RETURN_BIZ_TYPES.has(bizType);
}

function aggregateOwnerMovements(
  records: ErpStockLedgerApi.StockRecord[],
  showCancelled: boolean,
): OwnerMovementRow[] {
  const filtered = filterCancelledRecords(records, showCancelled);
  const groups = new Map<
    string,
    {
      countSum: number;
      latest: ErpStockLedgerApi.StockRecord;
      maxId: number;
      remark?: string;
      truckNo?: string;
    }
  >();

  for (const record of filtered) {
    const groupKey = `${record.bizType ?? ''}|${record.bizId ?? record.bizNo ?? record.id ?? ''}|${record.postingVersion ?? 0}`;
    const recordId = record.id ?? 0;
    const countVal = Number(record.count || 0);
    const truckNo = record.truckNo?.trim() || undefined;
    const remark = record.remark?.trim() || undefined;

    const existing = groups.get(groupKey);
    if (!existing) {
      groups.set(groupKey, {
        countSum: countVal,
        latest: record,
        maxId: recordId,
        truckNo,
        remark,
      });
      continue;
    }

    existing.countSum += countVal;
    if (recordId >= existing.maxId) {
      existing.maxId = recordId;
      existing.latest = record;
    }
    if (!existing.truckNo && truckNo) {
      existing.truckNo = truckNo;
    }
    if (!existing.remark && remark) {
      existing.remark = remark;
    }
  }

  return [...groups.entries()]
    .sort((a, b) => b[1].maxId - a[1].maxId)
    .map(([groupKey, group]) => ({
      ...group.latest,
      rowKey: `owner-move-${groupKey}`,
      count: Number(group.countSum.toFixed(6)),
      truckNo: group.truckNo,
      remark: group.remark,
    }));
}

/**
 * 构建甲供料（A 料）单据级收发变动行：合并同一单据跨批次 FIFO 拆分的流水。
 */
export function buildOwnerMovementRows(
  records: ErpStockLedgerApi.StockRecord[],
  options: { category: OwnerMovementCategory; showCancelled: boolean },
): OwnerMovementRow[] {
  const aggregated = aggregateOwnerMovements(records, options.showCancelled);
  if (options.category === 'ALL') {
    return aggregated;
  }
  return aggregated.filter((row) =>
    matchOwnerCategory(row.bizType, options.category),
  );
}

/**
 * 统计甲供料（A 料）各分类单据级变动条数。
 */
export function countOwnerMovementByCategory(
  records: ErpStockLedgerApi.StockRecord[],
  showCancelled: boolean,
): Record<OwnerMovementCategory, number> {
  const aggregated = aggregateOwnerMovements(records, showCancelled);
  const counts: Record<OwnerMovementCategory, number> = {
    ALL: aggregated.length,
    IN: 0,
    CONSUME: 0,
    RETURN: 0,
  };
  for (const row of aggregated) {
    if (matchOwnerCategory(row.bizType, 'IN')) {
      counts.IN += 1;
    } else if (matchOwnerCategory(row.bizType, 'CONSUME')) {
      counts.CONSUME += 1;
    } else if (matchOwnerCategory(row.bizType, 'RETURN')) {
      counts.RETURN += 1;
    }
  }
  return counts;
}

/**
 * 构建自购料（B 料）变动流水行：保留每条 FIFO 批次成本明细，仅按需过滤撤回/作废记录。
 */
export function buildMaterialRecordRows(
  records: ErpStockLedgerApi.StockRecord[],
  showCancelled: boolean,
): ErpStockLedgerApi.StockRecord[] {
  return filterCancelledRecords(records, showCancelled);
}

/**
 * 按来源类型或业务类型解析对应的源单据前端路由。
 */
export function resolveStockSourceRoute(
  sourceType?: string,
  bizType?: number,
): string | undefined {
  if (
    sourceType === 'OWNER_SUPPLIED' ||
    bizType === 90 ||
    bizType === 91
  ) {
    return '/erp/stock/owner-supplied-in';
  }
  if (sourceType === 'OWNER_RETURN' || bizType === 110 || bizType === 111) {
    return '/erp/stock/owner-return';
  }
  if (sourceType === 'PURCHASE_IN' || bizType === 70 || bizType === 71) {
    return '/erp/purchase/in';
  }
  if (sourceType === 'PURCHASE_RETURN' || bizType === 80 || bizType === 81) {
    return '/erp/purchase/return';
  }
  if (sourceType === 'DAILY_MEASURE' || bizType === 140 || bizType === 141) {
    return '/erp/engineering/daily-measure';
  }
  if (
    sourceType === 'MEASUREMENT' ||
    bizType === 100 ||
    bizType === 101 ||
    bizType === 104 ||
    bizType === 105
  ) {
    return '/erp/engineering/measurement';
  }
  if (sourceType === 'AUX_CONSUME' || bizType === 130 || bizType === 131) {
    return '/erp/stock/material-usage';
  }
  return undefined;
}
