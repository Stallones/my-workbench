import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpAiApi } from '#/api/erp/ai';

export const MODEL_PROVIDER_OPTIONS: Array<{
  color: string;
  label: string;
  value: ErpAiApi.ModelProvider;
}> = [
  { label: 'OpenAI 兼容接口', value: 'OPENAI_COMPAT', color: 'blue' },
  { label: 'DeepSeek', value: 'DEEPSEEK', color: 'geekblue' },
];

export const REASONING_EFFORT_OPTIONS: Array<{
  color: string;
  label: string;
  value: ErpAiApi.ReasoningEffort;
}> = [
  { label: '关闭', value: 'NONE', color: 'default' },
  { label: '低 (low)', value: 'LOW', color: 'cyan' },
  { label: '中 (medium)', value: 'MEDIUM', color: 'blue' },
  { label: '高 (high)', value: 'HIGH', color: 'purple' },
];

export const MODEL_STATUS_OPTIONS: Array<{
  color: string;
  label: string;
  value: number;
}> = [
  { label: '启用', value: 0, color: 'success' },
  { label: '停用', value: 1, color: 'default' },
];

export const MODEL_TEST_STATUS_META: Record<
  string,
  { color: string; label: string }
> = {
  UNTESTED: { label: '未测试', color: 'default' },
  SUCCESS: { label: '连通成功', color: 'success' },
  FAILED: { label: '连接失败', color: 'error' },
};

export function getProviderMeta(provider?: string) {
  return (
    MODEL_PROVIDER_OPTIONS.find((item) => item.value === provider) ?? {
      label: provider || '-',
      value: provider || '',
      color: 'default',
    }
  );
}

export function getReasoningEffortMeta(effort?: string) {
  const normalized = (effort || 'NONE').toUpperCase();
  return (
    REASONING_EFFORT_OPTIONS.find((item) => item.value === normalized) ?? {
      label: '关闭',
      value: 'NONE',
      color: 'default',
    }
  );
}

export function formatContextWindow(tokens?: number): string {
  if (!tokens || tokens <= 0) {
    return '32K';
  }
  if (tokens >= 1_000_000 && tokens % 1024 !== 0) {
    return `${(tokens / 1_000_000).toFixed(1)}M`;
  }
  if (tokens >= 1_048_576 && tokens % 1_048_576 === 0) {
    return `${tokens / 1_048_576}M`;
  }
  if (tokens >= 1024) {
    return `${Math.round(tokens / 1024)}K`;
  }
  return String(tokens);
}

export function getStatusMeta(status?: number) {
  return (
    MODEL_STATUS_OPTIONS.find((item) => item.value === status) ?? {
      label: '未知',
      value: status ?? -1,
      color: 'default',
    }
  );
}

export function getTestStatusMeta(testStatus?: string) {
  return (
    MODEL_TEST_STATUS_META[testStatus || 'UNTESTED'] ?? {
      label: testStatus || '未测试',
      color: 'default',
    }
  );
}

/** 列表筛选表单 */
export function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'name',
      label: '配置名称',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: '请输入配置名称',
      },
    },
    {
      fieldName: 'provider',
      label: '供应商',
      component: 'Select',
      componentProps: {
        options: MODEL_PROVIDER_OPTIONS.map(({ label, value }) => ({
          label,
          value,
        })),
        allowClear: true,
        placeholder: '请选择供应商',
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: MODEL_STATUS_OPTIONS.map(({ label, value }) => ({
          label,
          value,
        })),
        allowClear: true,
        placeholder: '请选择状态',
      },
    },
  ];
}

/** 列表表格列 */
export function useGridColumns(): VxeTableGridOptions<ErpAiApi.ModelConfig>['columns'] {
  return [
    {
      field: 'name',
      title: '配置名称',
      minWidth: 140,
      fixed: 'left',
    },
    {
      field: 'provider',
      title: '供应商',
      width: 140,
      slots: { default: 'provider' },
    },
    {
      field: 'modelId',
      title: 'Model ID',
      minWidth: 150,
    },
    {
      field: 'contextWindow',
      title: '上下文',
      width: 96,
      align: 'center',
      slots: { default: 'contextWindow' },
    },
    {
      field: 'reasoningEffort',
      title: '思考强度',
      width: 110,
      align: 'center',
      slots: { default: 'reasoningEffort' },
    },
    {
      field: 'baseUrl',
      title: 'Base URL',
      minWidth: 200,
      showOverflow: 'tooltip',
    },
    {
      field: 'apiKeyMasked',
      title: 'API Key（脱敏）',
      width: 130,
      formatter: ({ cellValue }) => cellValue || '-',
    },
    {
      field: 'isDefault',
      title: '默认模型',
      width: 100,
      align: 'center',
      slots: { default: 'isDefault' },
    },
    {
      field: 'status',
      title: '状态',
      width: 80,
      align: 'center',
      slots: { default: 'status' },
    },
    {
      field: 'lastTestStatus',
      title: '最近连通测试',
      minWidth: 190,
      slots: { default: 'lastTest' },
    },
    {
      title: '操作',
      width: 240,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}
