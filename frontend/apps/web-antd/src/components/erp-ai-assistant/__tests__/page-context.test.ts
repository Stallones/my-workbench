import { describe, expect, it } from 'vitest';

import {
  BIZ_ROUTE_MAP,
  resolveBizRoute,
} from '#/views/erp/ai/shared/biz-route-map';

import {
  buildPageContextSnapshot,
  getQuickPromptsForRoute,
  useAiDocumentContext,
} from '../page-context';

describe('resolveBizRoute', () => {
  it('covers all 21 business route types with exact paths and labels', () => {
    const entries = Object.entries(BIZ_ROUTE_MAP);
    expect(entries).toHaveLength(21);
    expect(resolveBizRoute('CONTRACT')).toEqual({
      path: '/erp/project/contract',
      label: '项目合同',
    });

    for (const [bizType, target] of entries) {
      expect(resolveBizRoute(bizType)).toEqual(target);
    }
  });

  it('handles case-insensitivity and whitespace trimming', () => {
    expect(resolveBizRoute('  purchase_in  ')).toEqual(
      BIZ_ROUTE_MAP.PURCHASE_IN,
    );
    expect(resolveBizRoute('Work_Log')).toEqual(BIZ_ROUTE_MAP.WORK_LOG);
    expect(resolveBizRoute('owner_supplied_in')).toEqual(
      BIZ_ROUTE_MAP.OWNER_SUPPLIED_IN,
    );
  });

  it('returns undefined for empty or unknown bizType', () => {
    expect(resolveBizRoute()).toBeUndefined();
    expect(resolveBizRoute('')).toBeUndefined();
    expect(resolveBizRoute('   ')).toBeUndefined();
    expect(resolveBizRoute('NON_EXISTENT_TYPE')).toBeUndefined();
  });
});

describe('getQuickPromptsForRoute', () => {
  it('matches purchase and owner-supplied/return routes', () => {
    for (const path of [
      '/erp/purchase',
      '/erp/purchase/in',
      '/erp/stock/owner-supplied-in',
      '/erp/stock/owner-supplied-in-form',
      '/erp/stock/owner-return',
    ]) {
      const prompts = getQuickPromptsForRoute(path);
      expect(prompts.map((p) => p.label)).toEqual([
        '待审核入库单',
        '录入送货单(带图)',
      ]);
      expect(prompts[1]?.prompt).toBe('录入送货单并生成待审核采购订单');
      expect(prompts[0]?.needsImage).toBeFalsy();
      expect(prompts[1]?.needsImage).toBe(true);
      expect(prompts[1]?.imageHint).toBeTruthy();
    }
  });

  it('matches finance and reimburse routes', () => {
    for (const path of ['/erp/finance', '/erp/finance/cost', '/erp/reimburse']) {
      const prompts = getQuickPromptsForRoute(path);
      expect(prompts.map((p) => p.label)).toEqual([
        '本月成本分析',
        '未付应付汇总',
      ]);
      expect(prompts.every((p) => !p.needsImage)).toBe(true);
    }
  });

  it('matches labor routes', () => {
    const prompts = getQuickPromptsForRoute('/erp/labor/work-log');
    expect(prompts.map((p) => p.label)).toEqual([
      '核对考勤餐费',
      '登记今日打卡(带图)',
    ]);
    expect(prompts[0]?.needsImage).toBeFalsy();
    expect(prompts[1]?.needsImage).toBe(true);
    expect(prompts[1]?.imageHint).toBeTruthy();
  });

  it('matches engineering routes other than owner-supplied/return', () => {
    const prompts = getQuickPromptsForRoute('/erp/engineering/daily-measure');
    expect(prompts.map((p) => p.label)).toEqual([
      '本月待审计量',
      '创建签证草稿(带图)',
    ]);
    expect(prompts[0]?.needsImage).toBeFalsy();
    expect(prompts[1]?.needsImage).toBe(true);
    expect(prompts[1]?.imageHint).toBeTruthy();
  });

  it('matches machine routes', () => {
    const prompts = getQuickPromptsForRoute('/erp/machine/shift');
    expect(prompts.map((p) => p.label)).toEqual(['待确认台班']);
    expect(prompts[0]?.needsImage).toBeFalsy();
  });

  it('returns default fallback prompts for unrelated routes', () => {
    for (const path of ['/', '/dashboard', '/erp/project/list', '']) {
      const prompts = getQuickPromptsForRoute(path);
      expect(prompts.map((p) => p.label)).toEqual([
        '在建项目概况',
        '我的待办指引',
      ]);
      expect(prompts.every((p) => !p.needsImage)).toBe(true);
    }
  });
});

describe('buildPageContextSnapshot', () => {
  it('sanitizes control characters and trims strings', () => {
    const result = buildPageContextSnapshot(
      {
        path: ' /erp/purchase/in\r\n\t\u0000 ',
        meta: { title: ' 采购\n入库\t单\u0007 ' },
      },
      {
        docType: 'PURCHASE_IN\r\n',
        docId: 42,
        docNo: ' RK-2026-001\n\u001F ',
      },
    );

    expect(result).toEqual({
      routePath: '/erp/purchase/in',
      routeTitle: '采购 入库 单',
      docType: 'PURCHASE_IN',
      docId: 42,
      docNo: 'RK-2026-001',
    });
  });

  it('validates routePath, docType, and ignores non-positive/non-integer docId', () => {
    expect(
      buildPageContextSnapshot(
        {
          path: 'erp/purchase/in',
          meta: { title: '采购入库' },
        },
        {
          docType: 'INVALID TYPE!',
          docId: 0,
          docNo: 'PO-1',
        },
      ),
    ).toEqual({
      routeTitle: '采购入库',
      docNo: 'PO-1',
    });

    expect(
      buildPageContextSnapshot(
        { path: '/erp/purchase?id=1' },
        { docId: -5 },
      ),
    ).toBeUndefined();

    expect(
      buildPageContextSnapshot({}, { docId: 1.5 }),
    ).toBeUndefined();
  });

  it('truncates long fields and enforces <= 500 JSON length', () => {
    const result = buildPageContextSnapshot(
      {
        path: `/${'a'.repeat(150)}`,
        meta: { title: '"'.repeat(100) },
      },
      {
        docType: 'X'.repeat(60),
        docId: 99,
        docNo: '"'.repeat(80),
      },
    );

    expect(result).toBeDefined();
    expect(result?.routePath?.length).toBeLessThanOrEqual(120);
    expect(result?.docType?.length).toBeLessThanOrEqual(40);
    expect(JSON.stringify(result).length).toBeLessThanOrEqual(500);
  });

  it('returns undefined when all fields are empty or invalid', () => {
    expect(buildPageContextSnapshot({})).toBeUndefined();
    expect(
      buildPageContextSnapshot(
        { path: '   ', meta: { title: '\r\n\t' } },
        { docType: '   ', docId: -1, docNo: '\u0000' },
      ),
    ).toBeUndefined();
  });
});

describe('useAiDocumentContext', () => {
  it('only clears context if the calling instance owns it', () => {
    const ownerA = useAiDocumentContext();
    const ownerB = useAiDocumentContext();

    ownerA.setDocumentContext({ docType: 'PURCHASE_IN', docId: 1, docNo: 'A1' });
    expect(ownerB.documentContext.value?.docNo).toBe('A1');

    ownerB.setDocumentContext({ docType: 'REIMBURSE', docId: 2, docNo: 'B2' });
    ownerA.clearDocumentContext();
    expect(ownerB.documentContext.value?.docNo).toBe('B2');

    ownerB.clearDocumentContext();
    expect(ownerA.documentContext.value).toBeNull();
  });
});
