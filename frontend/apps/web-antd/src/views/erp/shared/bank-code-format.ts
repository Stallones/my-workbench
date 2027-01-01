/** 去除银行账号/联行号中的所有空白字符 */
export function stripBankCodeSpaces(value?: null | string): string {
  return String(value ?? '').replaceAll(/\s+/g, '');
}

/**
 * UI 展示用：按每 4 位空一格格式化银行账号或 12 位联行号。
 * 含 `*` 的脱敏值原样返回（仅去除首尾空白）。
 */
export function formatBankCodeForDisplay(value?: null | string): string {
  const raw = String(value ?? '');
  if (!raw.trim()) {
    return '';
  }
  if (raw.includes('*')) {
    return raw.trim();
  }
  const cleaned = stripBankCodeSpaces(raw);
  if (!cleaned) {
    return '';
  }
  return cleaned.replaceAll(/(.{4})(?=.)/g, '$1 ');
}

/**
 * 根据光标前非空白字符数，计算格式化（每 4 位插一个空格）后的光标索引。
 */
export function computeFormattedCaretPos(nonSpaceCountBeforeCaret: number): number {
  if (nonSpaceCountBeforeCaret <= 0) {
    return 0;
  }
  return nonSpaceCountBeforeCaret + Math.floor((nonSpaceCountBeforeCaret - 1) / 4);
}
