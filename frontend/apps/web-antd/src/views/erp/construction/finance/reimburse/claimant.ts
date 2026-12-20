import { REIMBURSE_APPLICANT_TYPE_OPTIONS } from '../constants';

export const DEFAULT_REIMBURSE_CLAIMANT_TYPE = 'WORKER';
export const THIRD_PARTY_CLAIMANT_TYPE = 'OTHER';

export type ReimburseClaimantPayloadResult =
  | {
      error: string;
      success: false;
    }
  | {
      payload: {
        claimantId?: number;
        claimantName?: string;
        claimantType: string;
      };
      success: true;
    };

export function normalizeReimburseClaimantType(type?: null | string) {
  const normalized = type?.trim().toUpperCase();
  if (
    normalized &&
    REIMBURSE_APPLICANT_TYPE_OPTIONS.some((item) => item.value === normalized)
  ) {
    return normalized;
  }
  return THIRD_PARTY_CLAIMANT_TYPE;
}

export function getReimburseClaimantTypeLabel(type?: null | string) {
  const normalized = normalizeReimburseClaimantType(type);
  return (
    REIMBURSE_APPLICANT_TYPE_OPTIONS.find(
      (item) => item.value === normalized,
    )?.label ?? '第三方人员'
  );
}

export function buildReimburseClaimantPayload(
  type: string | undefined,
  id: null | number | undefined,
  name?: null | string,
): ReimburseClaimantPayloadResult {
  const claimantType = normalizeReimburseClaimantType(type);
  if (claimantType === THIRD_PARTY_CLAIMANT_TYPE) {
    const claimantName = name?.trim();
    if (!claimantName) {
      return { error: '请输入第三方人员姓名', success: false };
    }
    return {
      payload: {
        claimantName,
        claimantType,
      },
      success: true,
    };
  }
  if (!id || id <= 0) {
    return {
      error: '请选择报销人档案，或切换为「第三方人员」后手写姓名',
      success: false,
    };
  }
  return {
    payload: {
      claimantId: id,
      claimantType,
    },
    success: true,
  };
}
