import { describe, expect, it, vi } from 'vitest';

vi.mock('@vben/plugins/vxe-table', () => ({
  AsyncVxeColumn: {},
  AsyncVxeTable: {},
  createRequiredValidation: vi.fn(),
  setupVbenVxeTable: vi.fn(),
  useVbenVxeGrid: vi.fn(),
}));

vi.mock('@vben/icons', () => ({
  IconifyIcon: {},
}));

vi.mock('@vben/locales', () => ({
  $te: vi.fn(() => false),
}));

vi.mock('@vben/utils', () => ({
  erpCountInputFormatter: vi.fn((v) => String(v ?? '')),
  erpNumberFormatter: vi.fn((v) => String(v ?? '')),
  fenToYuan: vi.fn((v) => v),
  formatFileSize: vi.fn((v) => String(v ?? '')),
  formatPast2: vi.fn((v) => String(v ?? '')),
  isFunction: (v: unknown) => typeof v === 'function',
  isString: (v: unknown) => typeof v === 'string',
}));

vi.mock('ant-design-vue', () => ({
  Button: {},
  Image: {},
  ImagePreviewGroup: {},
  Popconfirm: {},
  Switch: {},
  Tag: {},
}));

vi.mock('#/components/dict-tag', () => ({
  DictTag: {},
}));

vi.mock('#/components/table-action', () => ({}));

vi.mock('#/locales', () => ({
  $t: (key: string) => key,
}));

vi.mock('#/store/erp-project', () => ({
  useErpProjectStore: vi.fn(),
}));

vi.mock('#/views/erp/construction/shared/use-default-project', () => ({
  getWorkspaceFilterProjectId: vi.fn(),
}));

vi.mock('../form', () => ({
  useVbenForm: vi.fn(),
}));

import {
  createNumericColumnOptions,
  getNumericToneClass,
} from '../vxe-table';

describe('getNumericToneClass', () => {
  it('returns muted tabular-nums for null, undefined, empty, whitespace, NaN, and non-finite values', () => {
    const expected = 'tabular-nums text-muted-foreground';
    expect(getNumericToneClass(null)).toBe(expected);
    expect(getNumericToneClass(undefined)).toBe(expected);
    expect(getNumericToneClass('')).toBe(expected);
    expect(getNumericToneClass('   ')).toBe(expected);
    expect(getNumericToneClass(Number.NaN)).toBe(expected);
    expect(getNumericToneClass(Number.POSITIVE_INFINITY)).toBe(expected);
    expect(getNumericToneClass(Number.NEGATIVE_INFINITY)).toBe(expected);
    expect(getNumericToneClass('not-a-number')).toBe(expected);
  });

  it('returns destructive class for negative numbers and negative numeric strings', () => {
    const expected = 'tabular-nums text-destructive font-medium';
    expect(getNumericToneClass(-1)).toBe(expected);
    expect(getNumericToneClass(-0.01)).toBe(expected);
    expect(getNumericToneClass('-1234.56')).toBe(expected);
    expect(getNumericToneClass('-1,234.56')).toBe(expected);
    expect(getNumericToneClass(-10, { positiveColor: true })).toBe(expected);
  });

  it('returns muted class for zero values', () => {
    const expected = 'tabular-nums text-muted-foreground';
    expect(getNumericToneClass(0)).toBe(expected);
    expect(getNumericToneClass(-0)).toBe(expected);
    expect(getNumericToneClass('0')).toBe(expected);
    expect(getNumericToneClass('0.00')).toBe(expected);
    expect(getNumericToneClass(0, { positiveColor: true })).toBe(expected);
  });

  it('returns foreground class for positive values by default', () => {
    const expected = 'tabular-nums text-foreground font-medium';
    expect(getNumericToneClass(1)).toBe(expected);
    expect(getNumericToneClass(123.45)).toBe(expected);
    expect(getNumericToneClass('1,234.56')).toBe(expected);
  });

  it('returns emerald highlight class for positive values when positiveColor is true', () => {
    const expected =
      'tabular-nums text-emerald-600 dark:text-emerald-400 font-medium';
    expect(getNumericToneClass(1, { positiveColor: true })).toBe(expected);
    expect(getNumericToneClass('99.50', { positiveColor: true })).toBe(expected);
  });
});

describe('createNumericColumnOptions', () => {
  it('returns right-aligned column and header with dynamic className', () => {
    const opts = createNumericColumnOptions();
    expect(opts.align).toBe('right');
    expect(opts.headerAlign).toBe('right');
    expect(typeof opts.className).toBe('function');

    expect(
      opts.className({ row: { amount: 100 }, column: { field: 'amount' } }),
    ).toBe('tabular-nums text-foreground font-medium');
    expect(
      opts.className({ row: { amount: -50 }, column: { field: 'amount' } }),
    ).toBe('tabular-nums text-destructive font-medium');
    expect(
      opts.className({ row: { amount: 0 }, column: { field: 'amount' } }),
    ).toBe('tabular-nums text-muted-foreground');
    expect(opts.className({ row: {}, column: {} })).toBe(
      'tabular-nums text-muted-foreground',
    );
  });

  it('supports explicit field override and positiveColor option', () => {
    const opts = createNumericColumnOptions({
      field: 'profit',
      positiveColor: true,
    });
    expect(
      opts.className({ row: { profit: 42, other: -1 }, column: { field: 'other' } }),
    ).toBe('tabular-nums text-emerald-600 dark:text-emerald-400 font-medium');
  });
});
