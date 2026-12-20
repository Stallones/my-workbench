import { describe, expect, it } from 'vitest';

import {
  buildReimburseClaimantPayload,
  getReimburseClaimantTypeLabel,
  normalizeReimburseClaimantType,
} from './claimant';

describe('reimburse claimant', () => {
  it('keeps third-party names as free text even when a worker id is present', () => {
    expect(
      buildReimburseClaimantPayload('OTHER', 11, ' 张三 '),
    ).toEqual({
      payload: {
        claimantName: '张三',
        claimantType: 'OTHER',
      },
      success: true,
    });
  });

  it('binds archive claimants by type and id without a name snapshot', () => {
    expect(buildReimburseClaimantPayload('WORKER', 11, '张三')).toEqual({
      payload: {
        claimantId: 11,
        claimantType: 'WORKER',
      },
      success: true,
    });
  });

  it('requires an archive selection or a third-party name', () => {
    expect(buildReimburseClaimantPayload('WORKER', undefined, '张三')).toEqual({
      error: '请选择报销人档案，或切换为「第三方人员」后手写姓名',
      success: false,
    });
    expect(buildReimburseClaimantPayload('OTHER', undefined, '  ')).toEqual({
      error: '请输入第三方人员姓名',
      success: false,
    });
  });

  it('treats missing historical claimant type as third-party rather than worker', () => {
    expect(normalizeReimburseClaimantType(null)).toBe('OTHER');
    expect(getReimburseClaimantTypeLabel('OTHER')).toBe('第三方人员');
  });
});
