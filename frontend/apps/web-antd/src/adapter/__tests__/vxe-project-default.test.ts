import { beforeEach, describe, expect, it, vi } from 'vitest';

const { useGridMock, routeState, currentInstanceState } = vi.hoisted(() => ({
  useGridMock: vi.fn((options: any) => [
    {},
    {
      formApi: {
        getValues: vi.fn(async () => ({})),
        setFieldValue: vi.fn(async () => {}),
        setLatestSubmissionValues: vi.fn(),
      },
      reload: vi.fn(async () => {}),
    },
    options,
  ]),
  routeState: {
    query: {} as Record<string, any>,
  },
  currentInstanceState: {
    value: {
      appContext: {
        config: {
          globalProperties: {
            $route: true,
          },
        },
      },
    } as any,
  },
}));

vi.mock('vue', async () => {
  const actual = await vi.importActual<typeof import('vue')>('vue');
  return {
    ...actual,
    getCurrentInstance: () => currentInstanceState.value,
    onActivated: vi.fn(),
  };
});

vi.mock('vue-router', () => ({
  useRoute: () => routeState,
}));

vi.mock('@vben/plugins/vxe-table', () => ({
  AsyncVxeColumn: {},
  AsyncVxeTable: {},
  createRequiredValidation: vi.fn(),
  setupVbenVxeTable: vi.fn(),
  useVbenVxeGrid: useGridMock,
}));

vi.mock('@vben/icons', () => ({
  IconifyIcon: {},
}));

vi.mock('@vben/locales', () => ({
  $te: vi.fn(() => false),
}));

vi.mock('@vben/utils', () => ({
  erpCountInputFormatter: vi.fn((v) => String(v ?? '')),
  erpNumberFormatter: vi.fn((v) => String(v ?? '')),
  fenToYuan: vi.fn((v) => v),
  formatFileSize: vi.fn((v) => String(v ?? '')),
  formatPast2: vi.fn((v) => String(v ?? '')),
  isFunction: (v: unknown) => typeof v === 'function',
  isString: (v: unknown) => typeof v === 'string',
}));

vi.mock('ant-design-vue', () => ({
  Button: {},
  Image: {},
  ImagePreviewGroup: {},
  Popconfirm: {},
  Switch: {},
  Tag: {},
}));

vi.mock('#/components/dict-tag', () => ({
  DictTag: {},
}));

vi.mock('#/components/table-action', () => ({}));

vi.mock('#/locales', () => ({
  $t: (key: string) => key,
}));

vi.mock('../form', () => ({
  useVbenForm: vi.fn(),
}));

import { useVbenVxeGrid } from '../vxe-table';

describe('useVbenVxeGrid project filter defaults', () => {
  beforeEach(() => {
    useGridMock.mockClear();
    routeState.query = {};
  });

  it('does not inject a default projectId when route query has no projectId', async () => {
    useVbenVxeGrid({
      formOptions: {
        schema: [{ fieldName: 'projectId', label: '项目', component: 'ApiSelect' }],
      },
      gridOptions: {},
    } as any);

    const passedOptions = useGridMock.mock.calls[0]?.[0];
    const formApi = { setFieldValue: vi.fn(async () => {}) };
    await passedOptions.formOptions.beforeAutoLoad(formApi);

    expect(formApi.setFieldValue).not.toHaveBeenCalled();
  });

  it('backfills projectId when explicitly provided in route query', async () => {
    routeState.query = { projectId: '42' };

    useVbenVxeGrid({
      formOptions: {
        schema: [{ fieldName: 'projectId', label: '项目', component: 'ApiSelect' }],
      },
      gridOptions: {},
    } as any);

    const passedOptions = useGridMock.mock.calls[0]?.[0];
    const formApi = { setFieldValue: vi.fn(async () => {}) };
    await passedOptions.formOptions.beforeAutoLoad(formApi);

    expect(formApi.setFieldValue).toHaveBeenCalledWith('projectId', 42);
  });
});
