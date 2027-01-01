import type { ErpAccountApi } from '#/api/erp/finance/account';

/** 常用国内开户银行下拉建议 */
export const COMMON_BANK_OPTIONS = [
  '中国建设银行',
  '中国农业银行',
  '中国工商银行',
  '中国银行',
  '交通银行',
  '中国邮政储蓄银行',
  '招商银行',
  '兴业银行',
  '上海浦东发展银行',
  '中信银行',
  '中国光大银行',
  '中国民生银行',
  '平安银行',
  '华夏银行',
  '广发银行',
  '农商银行',
  '湖北银行',
  '汉口银行',
].map((name) => ({ label: name, value: name }));

/** 常用账户转账用途下拉建议 */
export const TRANSFER_PURPOSE_OPTIONS = [
  '劳务费',
  '材料款',
  '机械费',
  '备用金',
  '内部调拨',
  '补回私户垫付',
  '工资款',
  '报销款',
  '税费',
  '工程款',
  '往来款',
].map((purpose) => ({ label: purpose, value: purpose }));

const CN_DIGITS = ['零', '壹', '贰', '叁', '肆', '伍', '陆', '柒', '捌', '玖'];
const CN_RADICES = ['', '拾', '佰', '仟'];
const CN_BIG_RADICES = ['', '万', '亿', '兆'];

/**
 * 金额转人民币大写（支持 0 到万亿级，最多精确到分）。
 */
export function amountToChineseUpper(input?: null | number | string): string {
  if (input === null || input === undefined || input === '') {
    return '';
  }
  const num = Number(input);
  if (!Number.isFinite(num) || num < 0) {
    return '';
  }
  if (num === 0) {
    return '零元整';
  }
  const roundedCents = Math.round(num * 100);
  const integerPart = Math.floor(roundedCents / 100);
  const decimalPart = roundedCents % 100;
  const jiao = Math.floor(decimalPart / 10);
  const fen = decimalPart % 10;

  let result = '';
  if (integerPart > 0) {
    const intStr = String(integerPart);
    let zeroCount = 0;
    for (let i = 0; i < intStr.length; i++) {
      const digit = Number(intStr[i]);
      const p = intStr.length - i - 1;
      const q = Math.floor(p / 4);
      const m = p % 4;
      if (digit === 0) {
        zeroCount++;
      } else {
        if (zeroCount > 0) {
          result += CN_DIGITS[0];
        }
        zeroCount = 0;
        result += CN_DIGITS[digit]! + CN_RADICES[m]!;
      }
      if (m === 0 && zeroCount < 4) {
        result += CN_BIG_RADICES[q]!;
      }
    }
    result += '元';
  }

  if (jiao === 0 && fen === 0) {
    result += '整';
  } else {
    if (jiao > 0) {
      result += `${CN_DIGITS[jiao]}角`;
    } else if (integerPart > 0) {
      result += '零';
    }
    if (fen > 0) {
      result += `${CN_DIGITS[fen]}分`;
    }
  }
  return result;
}

/** 银行账号/卡号按每 4 位分组显示 */
export function formatBankAccountNo(accountNo?: null | string): string {
  const cleaned = String(accountNo ?? '').replaceAll(/\s+/g, '');
  if (!cleaned) {
    return '';
  }
  return cleaned.replaceAll(/(.{4})(?=.)/g, '$1 ');
}

/** 提取银行账号后 4 位 */
export function getBankAccountTail(accountNo?: null | string): string {
  const cleaned = String(accountNo ?? '').replaceAll(/\s+/g, '');
  if (!cleaned) {
    return '';
  }
  return cleaned.length > 4 ? cleaned.slice(-4) : cleaned;
}

/** 账户副标题展示：优先银行+尾号，否则持有人或编码 */
export function formatAccountBankSubtitle(
  account?: Partial<ErpAccountApi.Account>,
): string {
  if (!account) {
    return '';
  }
  const bankName = account.bankName?.trim();
  const tail = getBankAccountTail(account.bankAccountNo);
  if (bankName && tail) {
    return `${bankName} · 尾号 ${tail}`;
  }
  if (bankName) {
    return bankName;
  }
  if (tail) {
    return `尾号 ${tail}`;
  }
  if (account.holderName && account.holderName !== account.name) {
    return account.holderName;
  }
  return account.no ?? '';
}

/** 依据双方开户行名称推导是否跨行；任一缺失时返回 undefined */
export function inferCrossBank(
  fromBankName?: null | string,
  toBankName?: null | string,
): boolean | undefined {
  const from = fromBankName?.trim();
  const to = toBankName?.trim();
  if (!from || !to) {
    return undefined;
  }
  return from !== to;
}

/** 流转方向标签（公转公 / 公转私 / 私转公 / 私转私） */
export function getTransferFlowTag(
  fromType?: 'PRIVATE' | 'PUBLIC',
  toType?: 'PRIVATE' | 'PUBLIC',
): { color: string; label: string } | undefined {
  if (!fromType || !toType) {
    return undefined;
  }
  if (fromType === 'PUBLIC' && toType === 'PUBLIC') {
    return { label: '公转公', color: 'blue' };
  }
  if (fromType === 'PUBLIC' && toType === 'PRIVATE') {
    return { label: '公转私', color: 'orange' };
  }
  if (fromType === 'PRIVATE' && toType === 'PUBLIC') {
    return { label: '私转公', color: 'cyan' };
  }
  return { label: '私转私', color: 'default' };
}

/** 判断 URL 是否为图片回单 */
export function isReceiptImageUrl(url?: null | string): boolean {
  if (!url) {
    return false;
  }
  return /\.(png|jpe?g|gif|webp|bmp|svg)(\?.*)?$/i.test(url);
}
