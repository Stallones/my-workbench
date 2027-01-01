import { describe, expect, it } from 'vitest';

import {
  buildBranchOptions,
  buildCityOptions,
  buildProvinceOptions,
  computeCascadeResets,
  filterAutoCompleteWithExactBypass,
  shouldFetchBranches,
} from '../bank-branch-cascade';
import {
  computeFormattedCaretPos,
  formatBankCodeForDisplay,
  stripBankCodeSpaces,
} from '../bank-code-format';

const SAMPLE_REGIONS = [
  {
    province: '湖北省',
    cities: ['武汉市', '荆门市', '宜昌市'],
  },
  {
    province: '广东省',
    cities: ['广州市', '深圳市'],
  },
];

describe('bank-branch-cascade helpers', () => {
  it('builds province and city options', () => {
    expect(buildProvinceOptions(SAMPLE_REGIONS)).toEqual([
      { label: '湖北省', value: '湖北省' },
      { label: '广东省', value: '广东省' },
    ]);
    expect(buildCityOptions(SAMPLE_REGIONS, '湖北省')).toEqual([
      { label: '武汉市', value: '武汉市' },
      { label: '荆门市', value: '荆门市' },
      { label: '宜昌市', value: '宜昌市' },
    ]);
    expect(buildCityOptions(SAMPLE_REGIONS, '不存在省')).toEqual([]);
    expect(buildCityOptions(SAMPLE_REGIONS, undefined)).toEqual([]);
  });

  it('formats branch options with grouped CNAPS code in label and title', () => {
    expect(
      buildBranchOptions([
        {
          cnapsCode: '105538300304',
          bankName: '中国建设银行',
          province: '湖北省',
          city: '荆门市',
          branchName: '中国建设银行股份有限公司沙洋支行',
        },
      ]),
    ).toEqual([
      {
        label: '中国建设银行股份有限公司沙洋支行（1055 3830 0304）',
        title: '中国建设银行股份有限公司沙洋支行（1055 3830 0304）',
        value: '中国建设银行股份有限公司沙洋支行',
      },
    ]);
  });

  it('formats and strips bank codes and computes caret positions', () => {
    expect(formatBankCodeForDisplay('42250133820100004223')).toBe(
      '4225 0133 8201 0000 4223',
    );
    expect(formatBankCodeForDisplay('105538300304')).toBe('1055 3830 0304');
    expect(formatBankCodeForDisplay('************7890')).toBe('************7890');
    expect(formatBankCodeForDisplay('')).toBe('');

    expect(stripBankCodeSpaces('4225 0133 8201 0000 4223')).toBe(
      '42250133820100004223',
    );
    expect(stripBankCodeSpaces(' 1055 3830 0304 ')).toBe('105538300304');

    expect(computeFormattedCaretPos(0)).toBe(0);
    expect(computeFormattedCaretPos(4)).toBe(4);
    expect(computeFormattedCaretPos(5)).toBe(6);
    expect(computeFormattedCaretPos(8)).toBe(9);
    expect(computeFormattedCaretPos(9)).toBe(11);
    expect(computeFormattedCaretPos(12)).toBe(14);
  });

  it('bypasses AutoComplete filter when input is empty or exactly matches an option', () => {
    const cities = [
      { label: '武汉市', value: '武汉市' },
      { label: '荆门市', value: '荆门市' },
      { label: '仙桃市', value: '仙桃市' },
    ];
    // Empty input -> all visible
    expect(
      cities.filter((o) => filterAutoCompleteWithExactBypass('', o, cities)),
    ).toHaveLength(3);
    // Exact match to selected option -> all visible so user can switch directly
    expect(
      cities.filter((o) =>
        filterAutoCompleteWithExactBypass('仙桃市', o, cities),
      ),
    ).toHaveLength(3);
    // Partial keyword -> normal filtering
    expect(
      cities
        .filter((o) => filterAutoCompleteWithExactBypass('荆', o, cities))
        .map((o) => o.value),
    ).toEqual(['荆门市']);
  });

  it('decides when to fetch branches', () => {
    expect(
      shouldFetchBranches({ bankName: '中国建设银行', bankCity: '荆门市' }),
    ).toBe(true);
    expect(
      shouldFetchBranches({ bankName: '中国建设银行', bankCity: '' }),
    ).toBe(false);
    expect(shouldFetchBranches({ keyword: '沙洋' })).toBe(true);
    expect(shouldFetchBranches({ keyword: '1055' })).toBe(true);
    expect(shouldFetchBranches({ keyword: '沙' })).toBe(false);
    expect(shouldFetchBranches({})).toBe(false);
  });

  it('computes downstream resets only for affected fields', () => {
    // Switching province when city doesn't belong resets city, branch, unionNo
    expect(
      computeCascadeResets(
        ['bankProvince'],
        {
          bankProvince: '广东省',
          bankCity: '荆门市',
          bankBranchName: '沙洋支行',
          bankUnionNo: '105538300304',
        },
        SAMPLE_REGIONS,
      ),
    ).toEqual({
      bankCity: undefined,
      bankBranchName: undefined,
      bankUnionNo: undefined,
    });

    // Switching province when current city is still valid keeps city
    expect(
      computeCascadeResets(
        ['bankProvince'],
        {
          bankProvince: '湖北省',
          bankCity: '武汉市',
        },
        SAMPLE_REGIONS,
      ),
    ).toEqual({});

    // Switching bank or city resets branch and unionNo
    expect(
      computeCascadeResets(
        ['bankCity'],
        { bankName: '中国建设银行', bankCity: '宜昌市' },
        SAMPLE_REGIONS,
      ),
    ).toEqual({
      bankBranchName: undefined,
      bankUnionNo: undefined,
    });
    expect(
      computeCascadeResets(
        ['bankName'],
        { bankName: '中国农业银行', bankCity: '荆门市' },
        SAMPLE_REGIONS,
      ),
    ).toEqual({
      bankBranchName: undefined,
      bankUnionNo: undefined,
    });
  });
});
