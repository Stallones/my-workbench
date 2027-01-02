import type { App } from 'vue';

import { createApp, h, nextTick, reactive } from 'vue';

import { afterEach, describe, expect, it, vi } from 'vitest';

import BankCodeInput from '../bank-code-input.vue';
import {
  maskBankAccountForDisplay,
  maskIdCardForDisplay,
  maskMobileForDisplay,
} from '../sensitive-mask';

let app: App | undefined;
let host: HTMLElement | undefined;

function getNativeInput(): HTMLInputElement {
  const input = host?.querySelector('input');
  if (!input) {
    throw new Error('Expected native <input> element to be rendered');
  }
  return input;
}

function mountWithModelValue(initialValue?: null | string, maxlength?: number) {
  const state = reactive<{ modelValue?: null | string }>({
    modelValue: initialValue,
  });
  const onUpdateModelValue = vi.fn((val: string) => {
    state.modelValue = val;
  });
  host = document.createElement('div');
  document.body.append(host);
  app = createApp({
    render: () =>
      h(BankCodeInput, {
        maxlength,
        modelValue: state.modelValue,
        'onUpdate:modelValue': onUpdateModelValue,
      }),
  });
  app.mount(host);
  return { state, onUpdateModelValue };
}

function mountWithValue(initialValue?: null | string) {
  const state = reactive<{ value?: null | string }>({
    value: initialValue,
  });
  const onUpdateValue = vi.fn((val: string) => {
    state.value = val;
  });
  host = document.createElement('div');
  document.body.append(host);
  app = createApp({
    render: () =>
      h(BankCodeInput, {
        value: state.value,
        'onUpdate:value': onUpdateValue,
      }),
  });
  app.mount(host);
  return { state, onUpdateValue };
}

afterEach(() => {
  app?.unmount();
  host?.remove();
  app = undefined;
  host = undefined;
});

describe('BankCodeInput', () => {
  it('renders initial modelValue formatted in 4-char groups', () => {
    mountWithModelValue('6222021234567890');
    expect(getNativeInput().value).toBe('6222 0212 3456 7890');
  });

  it('emits raw digits via update:modelValue and preserves formatted display after nextTick', async () => {
    const { state, onUpdateModelValue } = mountWithModelValue(undefined);
    const input = getNativeInput();
    expect(input.value).toBe('');

    input.value = '6222 02123456 7890';
    input.dispatchEvent(new Event('input', { bubbles: true }));
    await nextTick();

    expect(onUpdateModelValue).toHaveBeenCalledWith('6222021234567890');
    expect(state.modelValue).toBe('6222021234567890');
    expect(getNativeInput().value).toBe('6222 0212 3456 7890');
  });

  it('updates rendered input when modelValue changes externally', async () => {
    const { state } = mountWithModelValue('');
    state.modelValue = '105538300304';
    await nextTick();

    expect(getNativeInput().value).toBe('1055 3830 0304');
  });

  it('emits empty string via update:modelValue when cleared via change event', async () => {
    const { state, onUpdateModelValue } = mountWithModelValue(
      '6222021234567890',
    );
    const input = getNativeInput();

    input.value = '';
    input.dispatchEvent(new Event('change', { bubbles: true }));
    await nextTick();

    expect(onUpdateModelValue).toHaveBeenCalledWith('');
    expect(state.modelValue).toBe('');
    expect(getNativeInput().value).toBe('');
  });

  it('truncates input to maxlength when provided', async () => {
    const { state, onUpdateModelValue } = mountWithModelValue('', 12);
    const input = getNativeInput();

    input.value = '1055 3830 0304 9999';
    input.dispatchEvent(new Event('input', { bubbles: true }));
    await nextTick();

    expect(onUpdateModelValue).toHaveBeenCalledWith('105538300304');
    expect(state.modelValue).toBe('105538300304');
    expect(getNativeInput().value).toBe('1055 3830 0304');
  });

  it('remains backward-compatible with :value and update:value when modelValue is omitted', async () => {
    const { state, onUpdateValue } = mountWithValue('42250133820100004223');
    expect(getNativeInput().value).toBe('4225 0133 8201 0000 4223');

    const input = getNativeInput();
    input.value = '6222021234567890';
    input.dispatchEvent(new Event('input', { bubbles: true }));
    await nextTick();

    expect(onUpdateValue).toHaveBeenCalledWith('6222021234567890');
    expect(state.value).toBe('6222021234567890');
    expect(getNativeInput().value).toBe('6222 0212 3456 7890');
  });
});

describe('sensitive-mask helpers', () => {
  it('masks ID cards matching backend ErpMaskUtils.maskIdCard', () => {
    expect(maskIdCardForDisplay('123456789012345678')).toBe(
      '123***********5678',
    );
    expect(maskIdCardForDisplay('1234 5678 9012 3456 78')).toBe(
      '123***********5678',
    );
    expect(maskIdCardForDisplay(' 110***********1234 ')).toBe(
      '110***********1234',
    );
    expect(maskIdCardForDisplay('1234567')).toBe('*******');
    expect(maskIdCardForDisplay('1234')).toBe('****');
    expect(maskIdCardForDisplay('')).toBe('');
    expect(maskIdCardForDisplay('   ')).toBe('');
    expect(maskIdCardForDisplay(null)).toBe('');
    expect(maskIdCardForDisplay(undefined)).toBe('');
  });

  it('masks mobile numbers keeping first 3 and last 4 digits', () => {
    expect(maskMobileForDisplay('13800138000')).toBe('138****8000');
    expect(maskMobileForDisplay('138 0013 8000')).toBe('138****8000');
    expect(maskMobileForDisplay(' 138****8000 ')).toBe('138****8000');
    expect(maskMobileForDisplay('1234567')).toBe('*******');
    expect(maskMobileForDisplay('')).toBe('');
    expect(maskMobileForDisplay(null)).toBe('');
    expect(maskMobileForDisplay(undefined)).toBe('');
  });

  it('masks bank accounts keeping last 4 digits and grouping by 4', () => {
    expect(maskBankAccountForDisplay('6222021234567890')).toBe(
      '**** **** **** 7890',
    );
    expect(maskBankAccountForDisplay('6222 0212 3456 7890')).toBe(
      '**** **** **** 7890',
    );
    expect(maskBankAccountForDisplay('************7890')).toBe(
      '**** **** **** 7890',
    );
    expect(maskBankAccountForDisplay('**** **** **** 7890')).toBe(
      '**** **** **** 7890',
    );
    expect(maskBankAccountForDisplay('1234')).toBe('****');
    expect(maskBankAccountForDisplay('123')).toBe('***');
    expect(maskBankAccountForDisplay('')).toBe('');
    expect(maskBankAccountForDisplay('   ')).toBe('');
    expect(maskBankAccountForDisplay(null)).toBe('');
    expect(maskBankAccountForDisplay(undefined)).toBe('');
  });
});
