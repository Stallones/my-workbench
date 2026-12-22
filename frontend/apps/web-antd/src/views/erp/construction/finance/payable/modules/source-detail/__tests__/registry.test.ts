import { describe, expect, it } from 'vitest';

import {
  PAYABLE_SOURCE_DETAIL_REGISTRY,
  resolveSourceDetailComponent,
} from '../index';

describe('payable source-detail registry', () => {
  const canonicalTypes = [
    'PAYROLL',
    'PURCHASE_IN',
    'PURCHASE_RETURN',
    'REIMBURSE',
    'MACHINE_SHIFT',
    'MACHINE_SETTLEMENT',
    'MEAL_SETTLEMENT',
    'MEAL_RECORD',
  ];

  it('registers distinct components for all canonical payable source types', () => {
    expect(Object.keys(PAYABLE_SOURCE_DETAIL_REGISTRY).toSorted()).toEqual(
      canonicalTypes.toSorted(),
    );
    const resolved = canonicalTypes.map((type) =>
      resolveSourceDetailComponent(type),
    );
    for (const component of resolved) {
      expect(component).toBeTruthy();
    }
    expect(new Set(resolved).size).toBe(canonicalTypes.length);
  });

  it('returns undefined for empty or unknown source types', () => {
    expect(resolveSourceDetailComponent()).toBeUndefined();
    expect(resolveSourceDetailComponent('')).toBeUndefined();
    expect(resolveSourceDetailComponent('UNKNOWN_SOURCE')).toBeUndefined();
  });
});
