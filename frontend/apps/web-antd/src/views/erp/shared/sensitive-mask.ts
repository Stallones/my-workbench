/**
 * 身份证号脱敏展示：保留前 3 位、后 4 位（与后端 ErpMaskUtils.maskIdCard 同口径）。
 * 已包含 `*` 的脱敏值原样返回（仅去除首尾空白），避免二次脱敏。
 */
export function maskIdCardForDisplay(value?: null | string): string {
  const raw = String(value ?? '').trim();
  if (!raw) {
    return '';
  }
  if (raw.includes('*')) {
    return raw;
  }
  const cleaned = raw.replaceAll(/\s+/g, '');
  if (!cleaned) {
    return '';
  }
  if (cleaned.length <= 7) {
    return '*'.repeat(cleaned.length);
  }
  return `${cleaned.slice(0, 3)}${'*'.repeat(cleaned.length - 7)}${cleaned.slice(-4)}`;
}

/**
 * 手机号/联系电话脱敏展示：保留前 3 位、后 4 位（与后端 ErpMaskUtils.maskMobile 同口径）。
 * 已包含 `*` 的脱敏值原样返回（仅去除首尾空白），避免二次脱敏。
 */
export function maskMobileForDisplay(value?: null | string): string {
  const raw = String(value ?? '').trim();
  if (!raw) {
    return '';
  }
  if (raw.includes('*')) {
    return raw;
  }
  const cleaned = raw.replaceAll(/\s+/g, '');
  if (!cleaned) {
    return '';
  }
  if (cleaned.length <= 7) {
    return '*'.repeat(cleaned.length);
  }
  return `${cleaned.slice(0, 3)}${'*'.repeat(cleaned.length - 7)}${cleaned.slice(-4)}`;
}

/**
 * 银行卡号脱敏展示：仅保留后 4 位，并按每 4 位空一格分组。
 * 已包含 `*` 的脱敏值直接按每 4 位分组返回，避免二次脱敏。
 */
export function maskBankAccountForDisplay(value?: null | string): string {
  const cleaned = String(value ?? '').replaceAll(/\s+/g, '');
  if (!cleaned) {
    return '';
  }
  let masked: string;
  if (cleaned.includes('*')) {
    masked = cleaned;
  } else if (cleaned.length <= 4) {
    masked = '*'.repeat(cleaned.length);
  } else {
    masked = `${'*'.repeat(cleaned.length - 4)}${cleaned.slice(-4)}`;
  }
  return masked.replaceAll(/(.{4})(?=.)/g, '$1 ');
}
