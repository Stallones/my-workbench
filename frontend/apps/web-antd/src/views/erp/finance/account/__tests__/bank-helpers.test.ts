import { describe, expect, it } from 'vitest';

import {
  amountToChineseUpper,
  formatAccountBankSubtitle,
  formatBankAccountNo,
  getTransferFlowTag,
  inferCrossBank,
} from '../bank-helpers';

describe('bank-helpers', () => {
  it('converts amounts to Chinese uppercase accurately', () => {
    expect(amountToChineseUpper(0)).toBe('零元整');
    expect(amountToChineseUpper(100_000)).toBe('壹拾万元整');
    expect(amountToChineseUpper(100_015.5)).toBe('壹拾万零壹拾伍元伍角');
    expect(amountToChineseUpper(1002.03)).toBe('壹仟零贰元零叁分');
    expect(amountToChineseUpper(0.56)).toBe('伍角陆分');
    expect(amountToChineseUpper(12_345.67)).toBe('壹万贰仟叁佰肆拾伍元陆角柒分');
    expect(amountToChineseUpper(undefined)).toBe('');
  });

  it('formats bank account numbers in groups of 4', () => {
    expect(formatBankAccountNo('42050123456700000123')).toBe(
      '4205 0123 4567 0000 0123',
    );
    expect(formatBankAccountNo('6228 4800 1234')).toBe('6228 4800 1234');
    expect(formatBankAccountNo('')).toBe('');
  });

  it('builds bank subtitle with fallback', () => {
    expect(
      formatAccountBankSubtitle({
        name: '基本户',
        bankName: '中国建设银行',
        bankAccountNo: '42050123456700008901',
      }),
    ).toBe('中国建设银行 · 尾号 8901');
    expect(
      formatAccountBankSubtitle({
        name: '老板微信',
        holderName: '张三',
      }),
    ).toBe('张三');
  });

  it('infers cross-bank flag and transfer flow tag', () => {
    expect(inferCrossBank('中国建设银行', '中国农业银行')).toBe(true);
    expect(inferCrossBank('中国建设银行', '中国建设银行')).toBe(false);
    expect(inferCrossBank('中国建设银行', undefined)).toBeUndefined();

    expect(getTransferFlowTag('PUBLIC', 'PRIVATE')?.label).toBe('公转私');
    expect(getTransferFlowTag('PUBLIC', 'PUBLIC')?.label).toBe('公转公');
    expect(getTransferFlowTag('PRIVATE', 'PUBLIC')?.label).toBe('私转公');
  });
});
