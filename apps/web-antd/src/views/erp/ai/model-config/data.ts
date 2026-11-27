import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpAiApi } from '#/api/erp/ai';

export const MODEL_PROVIDER_OPTIONS: Array<{
  color: string;
  label: string;
  value: string;
}> = [
  { label: 'OpenAI 兼容接口', value: 'OPENAI_COMPAT', color: 'blue' },
  { label: 'Google Gemini', value: 'GEMINI', color: 'geekblue' },
  { label: 'Anthropic Claude', value: 'ANTHROPIC', color: 'purple' },
  { label: '本地 Ollama', value: 'OLLAMA', color: 'cyan' },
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
      minWidth: 140,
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

/** 新增/编辑表单 Schema（精简版：单默认模型同时服务文本与图片） */
export function useFormSchema(): VbenFormSchema[] {
  return [
    {
      component: 'Input',
      fieldName: 'id',
      dependencies: {
        triggerFields: [''],
        show: () => false,
      },
    },
    {
      fieldName: 'name',
      label: '配置名称',
      component: 'Input',
      rules: 'required',
      componentProps: {
        maxlength: 100,
        placeholder: '如：Fake 测试网关 / 阿里云千问多模态',
      },
    },
    {
      fieldName: 'provider',
      label: '供应商',
      component: 'Select',
      rules: 'required',
      defaultValue: 'OPENAI_COMPAT',
      componentProps: {
        options: MODEL_PROVIDER_OPTIONS.map(({ label, value }) => ({
          label,
          value,
        })),
        placeholder: '请选择供应商',
      },
    },
    {
      fieldName: 'modelId',
      label: 'Model ID',
      component: 'Input',
      rules: 'required',
      formItemClass: 'col-span-2',
      componentProps: {
        maxlength: 128,
        placeholder: '如：fake-vision-v1 / qwen-vl-max / gemini-2.5-flash',
      },
    },
    {
      fieldName: 'baseUrl',
      label: 'Base URL',
      component: 'Input',
      rules: 'required',
      formItemClass: 'col-span-2',
      componentProps: {
        maxlength: 512,
        placeholder:
          '如：http://127.0.0.1:18080/v1 或 https://dashscope.aliyuncs.com/compatible-mode/v1',
      },
    },
    {
      fieldName: 'apiKey',
      label: 'API Key',
      component: 'InputPassword',
      formItemClass: 'col-span-2',
      help: '编辑时留空或保持脱敏串则维持原加密密钥不变；本地 Ollama 可留空',
      componentProps: {
        autocomplete: 'new-password',
        placeholder: '请输入 API Key（AES-256-GCM 加密存储）',
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'RadioGroup',
      defaultValue: 0,
      componentProps: {
        options: MODEL_STATUS_OPTIONS.map(({ label, value }) => ({
          label,
          value,
        })),
      },
    },
    {
      fieldName: 'isDefault',
      label: '设为默认模型',
      component: 'Switch',
      defaultValue: true,
      help: '全局默认模型同时接管文本对话与图片识图，采用系统默认参数',
    },
    {
      fieldName: 'remark',
      label: '备注',
      component: 'Textarea',
      formItemClass: 'col-span-2',
      componentProps: {
        maxlength: 500,
        rows: 3,
        placeholder: '请输入备注说明',
      },
    },
  ];
}
