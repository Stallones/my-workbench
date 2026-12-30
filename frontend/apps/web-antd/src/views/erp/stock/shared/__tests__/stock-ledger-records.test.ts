import type { ErpStockLedgerApi } from '#/api/erp/stock/ledger';

import { describe, expect, it } from 'vitest';

import {
  buildMaterialRecordRows,
  buildOwnerMovementRows,
  countOwnerMovementByCategory,
  filterCancelledRecords,
  resolveStockSourceRoute,
} from '../stock-ledger-records';

function makeRecord(
  partial: Partial<ErpStockLedgerApi.StockRecord>,
): ErpStockLedgerApi.StockRecord {
  return {
    id: 1,
    bizType: 90,
    bizId: 100,
    bizNo: 'JGRK-001',
    postingVersion: 1,
    count: 10,
    totalCount: 10,
    bizTime: '2026-12-01 10:00:00',
    ...partial,
  };
}

describe('stock-ledger-records', () => {
  it('merges cross-batch FIFO splits of the same document for owner movement rows', () => {
    const records = [
      makeRecord({
        id: 10,
        bizType: 140,
        bizId: 501,
        bizNo: 'MRJL-001',
        sourceType: 'DAILY_MEASURE',
        postingVersion: 1,
        count: -3.2,
        totalCount: 6.8,
        remark: '第一批扣减',
      }),
      makeRecord({
        id: 11,
        bizType: 140,
        bizId: 501,
        bizNo: 'MRJL-001',
        sourceType: 'DAILY_MEASURE',
        postingVersion: 1,
        count: -1.8,
        totalCount: 5,
      }),
      makeRecord({
        id: 5,
        bizType: 90,
        bizId: 201,
        bizNo: 'JGRK-001',
        sourceType: 'OWNER_SUPPLIED',
        postingVersion: 1,
        count: 10,
        totalCount: 10,
        truckNo: '鄂A-88888',
        remark: '首批到场',
      }),
    ];

    const rows = buildOwnerMovementRows(records, {
      category: 'ALL',
      showCancelled: false,
    });

    expect(rows).toHaveLength(2);
    expect(rows[0]?.bizNo).toBe('MRJL-001');
    expect(rows[0]?.count).toBe(-5);
    expect(rows[0]?.totalCount).toBe(5);
    expect(rows[0]?.remark).toBe('第一批扣减');
    expect(rows[1]?.bizNo).toBe('JGRK-001');
    expect(rows[1]?.truckNo).toBe('鄂A-88888');
  });

  it('hides cancelled original and cancel pairs when showCancelled is false', () => {
    const records = [
      makeRecord({
        id: 1,
        bizType: 90,
        bizId: 200,
        bizNo: 'JGRK-200',
        postingVersion: 1,
        count: 20,
        totalCount: 20,
      }),
      makeRecord({
        id: 2,
        bizType: 91,
        bizId: 200,
        bizNo: 'JGRK-200',
        postingVersion: 1,
        count: -20,
        totalCount: 0,
      }),
      makeRecord({
        id: 3,
        bizType: 90,
        bizId: 200,
        bizNo: 'JGRK-200',
        postingVersion: 2,
        count: 15,
        totalCount: 15,
      }),
    ];

    const hidden = filterCancelledRecords(records, false);
    expect(hidden.map((r) => r.id)).toEqual([3]);

    const visible = filterCancelledRecords(records, true);
    expect(visible.map((r) => r.id)).toEqual([1, 2, 3]);

    const bRows = buildMaterialRecordRows(records, false);
    expect(bRows.map((r) => r.id)).toEqual([3]);
  });

  it('filters owner movements by category and counts accurately', () => {
    const records = [
      makeRecord({ id: 1, bizType: 90, bizId: 1, bizNo: 'IN-1', count: 100 }),
      makeRecord({ id: 2, bizType: 120, bizId: 2, bizNo: 'OP-1', count: 50 }),
      makeRecord({ id: 3, bizType: 140, bizId: 3, bizNo: 'DM-1', count: -20 }),
      makeRecord({ id: 4, bizType: 140, bizId: 3, bizNo: 'DM-1', count: -10 }),
      makeRecord({ id: 5, bizType: 100, bizId: 4, bizNo: 'MS-1', count: -5 }),
      makeRecord({ id: 6, bizType: 110, bizId: 5, bizNo: 'RT-1', count: -8 }),
    ];

    expect(countOwnerMovementByCategory(records, false)).toEqual({
      ALL: 5,
      IN: 2,
      CONSUME: 2,
      RETURN: 1,
    });

    expect(
      buildOwnerMovementRows(records, {
        category: 'IN',
        showCancelled: false,
      }).map((r) => r.bizNo),
    ).toEqual(['OP-1', 'IN-1']);

    expect(
      buildOwnerMovementRows(records, {
        category: 'CONSUME',
        showCancelled: false,
      }).map((r) => r.bizNo),
    ).toEqual(['MS-1', 'DM-1']);

    expect(
      buildOwnerMovementRows(records, {
        category: 'RETURN',
        showCancelled: false,
      }).map((r) => r.bizNo),
    ).toEqual(['RT-1']);
  });

  it('resolves source routes by sourceType or bizType', () => {
    expect(resolveStockSourceRoute('OWNER_SUPPLIED')).toBe(
      '/erp/stock/owner-supplied-in',
    );
    expect(resolveStockSourceRoute(undefined, 90)).toBe(
      '/erp/stock/owner-supplied-in',
    );
    expect(resolveStockSourceRoute(undefined, 91)).toBe(
      '/erp/stock/owner-supplied-in',
    );
    expect(resolveStockSourceRoute('OWNER_RETURN')).toBe(
      '/erp/stock/owner-return',
    );
    expect(resolveStockSourceRoute(undefined, 110)).toBe(
      '/erp/stock/owner-return',
    );
    expect(resolveStockSourceRoute('PURCHASE_IN')).toBe('/erp/purchase/in');
    expect(resolveStockSourceRoute(undefined, 70)).toBe('/erp/purchase/in');
    expect(resolveStockSourceRoute('PURCHASE_RETURN')).toBe(
      '/erp/purchase/return',
    );
    expect(resolveStockSourceRoute(undefined, 80)).toBe(
      '/erp/purchase/return',
    );
    expect(resolveStockSourceRoute('DAILY_MEASURE')).toBe(
      '/erp/engineering/daily-measure',
    );
    expect(resolveStockSourceRoute(undefined, 140)).toBe(
      '/erp/engineering/daily-measure',
    );
    expect(resolveStockSourceRoute('MEASUREMENT')).toBe(
      '/erp/engineering/measurement',
    );
    expect(resolveStockSourceRoute(undefined, 104)).toBe(
      '/erp/engineering/measurement',
    );
    expect(resolveStockSourceRoute('AUX_CONSUME')).toBe(
      '/erp/stock/material-usage',
    );
    expect(resolveStockSourceRoute(undefined, 130)).toBe(
      '/erp/stock/material-usage',
    );
    expect(resolveStockSourceRoute('UNKNOWN', 999)).toBeUndefined();
  });
});
