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

export const MODEL_PURPOSE_OPTIONS: Array<{
  color: string;
  label: string;
  value: string;
}> = [
  { label: '通用对话', value: 'GENERAL', color: 'default' },
  { label: '视觉识图 / OCR', value: 'VISION_OCR', color: 'processing' },
  { label: '文本结构化抽取', value: 'TEXT_EXTRACT', color: 'gold' },
  { label: '向量嵌入', value: 'EMBEDDING', color: 'cyan' },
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

export function getPurposeMeta(purpose?: string) {
  return (
    MODEL_PURPOSE_OPTIONS.find((item) => item.value === purpose) ?? {
      label: purpose || '-',
      value: purpose || '',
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
      fieldName: 'purpose',
      label: '用途',
      component: 'Select',
      componentProps: {
        options: MODEL_PURPOSE_OPTIONS.map(({ label, value }) => ({
          label,
          value,
        })),
        allowClear: true,
        placeholder: '请选择用途',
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
      minWidth: 160,
      fixed: 'left',
    },
    {
      field: 'provider',
      title: '供应商',
      width: 150,
      slots: { default: 'provider' },
    },
    {
      field: 'purpose',
      title: '用途',
      width: 150,
      slots: { default: 'purpose' },
    },
    {
      field: 'modelId',
      title: 'Model ID',
      minWidth: 160,
    },
    {
      field: 'baseUrl',
      title: 'Base URL',
      minWidth: 230,
      showOverflow: 'tooltip',
    },
    {
      field: 'apiKeyMasked',
      title: 'API Key（脱敏）',
      width: 150,
      formatter: ({ cellValue }) => cellValue || '-',
    },
    {
      field: 'isDefault',
      title: '默认路由',
      width: 110,
      align: 'center',
      slots: { default: 'isDefault' },
    },
    {
      field: 'status',
      title: '状态',
      width: 90,
      align: 'center',
      slots: { default: 'status' },
    },
    {
      field: 'lastTestStatus',
      title: '最近连通测试',
      minWidth: 210,
      slots: { default: 'lastTest' },
    },
    {
      title: '操作',
      width: 260,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 新增/编辑表单 Schema */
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
        placeholder: '如：阿里云千问视觉 / Gemini Flash',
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
      fieldName: 'purpose',
      label: '用途',
      component: 'Select',
      rules: 'required',
      defaultValue: 'GENERAL',
      componentProps: {
        options: MODEL_PURPOSE_OPTIONS.map(({ label, value }) => ({
          label,
          value,
        })),
        placeholder: '请选择用途',
      },
    },
    {
      fieldName: 'modelId',
      label: 'Model ID',
      component: 'Input',
      rules: 'required',
      componentProps: {
        maxlength: 128,
        placeholder: '如：qwen-vl-max / gemini-2.5-flash',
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
        placeholder: '如：https://dashscope.aliyuncs.com/compatible-mode/v1',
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
      fieldName: 'temperature',
      label: '采样温度',
      component: 'InputNumber',
      defaultValue: 0.1,
      componentProps: {
        min: 0,
        max: 2,
        step: 0.05,
        precision: 2,
        placeholder: '表单抽取建议 0.00~0.20',
      },
    },
    {
      fieldName: 'timeoutSeconds',
      label: '超时时间(秒)',
      component: 'InputNumber',
      defaultValue: 60,
      componentProps: {
        min: 3,
        max: 600,
        precision: 0,
      },
    },
    {
      fieldName: 'maxRetries',
      label: '最大重试次数',
      component: 'InputNumber',
      defaultValue: 1,
      componentProps: {
        min: 0,
        max: 5,
        precision: 0,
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
      label: '设为默认路由',
      component: 'Switch',
      defaultValue: false,
      help: '同用途下仅允许一个默认启用模型',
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
