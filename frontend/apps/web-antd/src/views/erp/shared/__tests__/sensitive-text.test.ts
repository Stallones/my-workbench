import type { App } from 'vue';

import type { SensitiveBizType } from '../../../../api/erp/sensitive';

import { createApp, h, nextTick } from 'vue';

import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const revealSensitiveFieldMock = vi.fn();

vi.mock('../../../../api/erp/sensitive', () => ({
  revealSensitiveField: (params: unknown) => revealSensitiveFieldMock(params),
}));

import SensitiveText from '../sensitive-text.vue';

let app: App | undefined;
let host: HTMLElement | undefined;

function mountSensitiveText(props: {
  bizId?: number;
  bizType: SensitiveBizType;
  canReveal?: boolean;
  copyLabel?: string;
  field: string;
  kind: 'bankAccount' | 'idCard' | 'mobile';
  value?: null | string;
}) {
  host = document.createElement('div');
  document.body.append(host);
  app = createApp({
    render: () => h(SensitiveText, props),
  });
  app.mount(host);
  return host;
}

async function flushPromises() {
  await Promise.resolve();
  await Promise.resolve();
  await nextTick();
}

beforeEach(() => {
  revealSensitiveFieldMock.mockReset();
});

afterEach(() => {
  app?.unmount();
  host?.remove();
  app = undefined;
  host = undefined;
});

describe('SensitiveText', () => {
  it('renders masked bank account by default and reveals formatted plaintext on click', async () => {
    revealSensitiveFieldMock.mockResolvedValueOnce({
      value: '6222021234567890',
    });

    const el = mountSensitiveText({
      bizType: 'ACCOUNT',
      bizId: 101,
      field: 'bankAccountNo',
      kind: 'bankAccount',
      value: '************7890',
      copyLabel: '银行账号',
    });

    expect(el.textContent).toContain('**** **** **** 7890');
    const links = el.querySelectorAll('a');
    expect(links).toHaveLength(2);

    // Click 查看
    links[0]!.click();
    await flushPromises();

    expect(revealSensitiveFieldMock).toHaveBeenCalledWith({
      bizType: 'ACCOUNT',
      bizId: 101,
      field: 'bankAccountNo',
    });
    expect(el.textContent).toContain('6222 0212 3456 7890');
    expect(links[0]!.textContent?.trim()).toBe('隐藏');

    // Click 隐藏 -> back to masked without re-fetching
    links[0]!.click();
    await nextTick();
    expect(el.textContent).toContain('**** **** **** 7890');
    expect(revealSensitiveFieldMock).toHaveBeenCalledTimes(1);
  });

  it('copies raw plaintext without displaying it when clicking 复制', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator, 'clipboard', {
      value: { writeText },
      configurable: true,
    });
    revealSensitiveFieldMock.mockResolvedValueOnce({
      value: '6222 0212 3456 7890',
    });

    const el = mountSensitiveText({
      bizType: 'ACCOUNT_TRANSFER',
      bizId: 202,
      field: 'toBankAccountNo',
      kind: 'bankAccount',
      value: '************7890',
      copyLabel: '收款账号',
    });

    const copyLink = el.querySelectorAll('a')[1]!;
    copyLink.click();
    await flushPromises();

    expect(writeText).toHaveBeenCalledWith('6222021234567890');
    expect(el.textContent).toContain('**** **** **** 7890');
  });

  it('hides reveal/copy buttons when canReveal is false', () => {
    const el = mountSensitiveText({
      bizType: 'WORKER',
      bizId: 1,
      field: 'mobile',
      kind: 'mobile',
      value: '138****8000',
      canReveal: false,
    });

    expect(el.textContent).toContain('138****8000');
    expect(el.querySelectorAll('a')).toHaveLength(0);
  });

  it('renders dash when value is empty', () => {
    const el = mountSensitiveText({
      bizType: 'WORKER',
      bizId: 1,
      field: 'idCard',
      kind: 'idCard',
      value: '',
    });

    expect(el.textContent?.trim()).toBe('-');
  });
});
