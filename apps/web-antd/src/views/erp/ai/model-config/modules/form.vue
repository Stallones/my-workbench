<script lang="ts" setup>
import type { FormInstance } from 'ant-design-vue';

import type { ErpAiApi } from '#/api/erp/ai';

import { computed, reactive, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import {
  AutoComplete,
  Button,
  Form,
  FormItem,
  Input,
  InputNumber,
  InputPassword,
  message,
  Radio,
  RadioGroup,
  Select,
  Switch,
  Tag,
} from 'ant-design-vue';

import {
  createModelConfig,
  fetchRemoteModels,
  getModelConfig,
  updateModelConfig,
} from '#/api/erp/ai';
import { $t } from '#/locales';

import {
  formatContextWindow,
  getReasoningEffortMeta,
  MODEL_PROVIDER_OPTIONS,
  MODEL_STATUS_OPTIONS,
  REASONING_EFFORT_OPTIONS,
} from '../data';

const emit = defineEmits(['success']);

const formRef = ref<FormInstance>();
const formData = ref<ErpAiApi.ModelConfig>();
const fetchingModels = ref(false);
const fetchedModels = ref<ErpAiApi.RemoteModelOption[]>([]);
const fetchedFromUrl = ref('');
const selectedMetaHint = ref('');

const CONTEXT_WINDOW_PRESETS = [
  { label: '32K', value: 32_768 },
  { label: '64K', value: 65_536 },
  { label: '128K', value: 131_072 },
  { label: '200K', value: 200_000 },
  { label: '1M', value: 1_048_576 },
];

const formState = reactive<{
  apiKey: string;
  baseUrl: string;
  contextWindow: number;
  id?: number;
  isDefault: boolean;
  modelId: string;
  name: string;
  provider: ErpAiApi.ModelProvider;
  reasoningEffort: ErpAiApi.ReasoningEffort;
  remark: string;
  status: number;
}>({
  id: undefined,
  name: '',
  provider: 'OPENAI_COMPAT',
  baseUrl: '',
  apiKey: '',
  modelId: '',
  contextWindow: 32_768,
  reasoningEffort: 'NONE',
  isDefault: true,
  status: 0,
  remark: '',
});

const getTitle = computed(() => {
  return formData.value?.id
    ? $t('ui.actionTitle.edit', ['模型配置'])
    : $t('ui.actionTitle.create', ['模型配置']);
});

const autoCompleteOptions = computed(() => {
  const kw = formState.modelId.trim().toLowerCase();
  const isExactMatch = fetchedModels.value.some(
    (m) => m.modelId.toLowerCase() === kw,
  );
  const list =
    !kw || isExactMatch
      ? fetchedModels.value
      : fetchedModels.value.filter((m) => m.modelId.toLowerCase().includes(kw));
  return list.map((m) => ({
    value: m.modelId,
    option: m,
  }));
});

function resetFormState() {
  formState.id = undefined;
  formState.name = '';
  formState.provider = 'OPENAI_COMPAT';
  formState.baseUrl = '';
  formState.apiKey = '';
  formState.modelId = '';
  formState.contextWindow = 32_768;
  formState.reasoningEffort = 'NONE';
  formState.isDefault = true;
  formState.status = 0;
  formState.remark = '';
  fetchedModels.value = [];
  fetchedFromUrl.value = '';
  selectedMetaHint.value = '';
}

function handleProviderChange(val: any) {
  const provider = val as ErpAiApi.ModelProvider;
  if (provider === 'DEEPSEEK' && !formState.baseUrl.trim()) {
    formState.baseUrl = 'https://api.deepseek.com/v1';
  }
}

function applyModelSpec(option: ErpAiApi.RemoteModelOption) {
  formState.modelId = option.modelId;
  formState.contextWindow = option.contextWindow || 32_768;
  formState.reasoningEffort = option.recommendedReasoningEffort || 'NONE';
  const sourceLabel =
    option.metadataSource === 'REMOTE' ? '接口返回规格' : '按模型规格推断';
  const thinkingLabel = option.supportsThinking ? '支持思考' : '常规对话';
  selectedMetaHint.value = `${option.modelId}：${formatContextWindow(formState.contextWindow)}（${formState.contextWindow}） · ${thinkingLabel}（${sourceLabel}）`;
}

function handleSelectFetchedModel(value: any) {
  const modelId = String(value ?? '');
  const matched = fetchedModels.value.find((m) => m.modelId === modelId);
  if (matched) {
    applyModelSpec(matched);
  }
}

async function handleFetchRemoteModels() {
  const baseUrl = formState.baseUrl.trim();
  if (!baseUrl) {
    message.warning('请先填写 Base URL');
    return;
  }
  fetchingModels.value = true;
  try {
    const res = await fetchRemoteModels({
      id: formState.id,
      provider: formState.provider,
      baseUrl,
      apiKey: formState.apiKey.trim(),
    });
    fetchedModels.value = res.models || [];
    fetchedFromUrl.value = res.resolvedModelsUrl || '';

    if (fetchedModels.value.length === 0) {
      message.warning('接口请求成功，但未返回可用模型列表');
      return;
    }

    const currentMatched = fetchedModels.value.find(
      (m) => m.modelId === formState.modelId.trim(),
    );
    const chosen = currentMatched ?? fetchedModels.value[0];
    if (chosen) {
      applyModelSpec(chosen);
    }
    message.success(
      `已获取 ${fetchedModels.value.length} 个模型，并自动填充上下文与思考强度`,
    );
  } finally {
    fetchingModels.value = false;
  }
}

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    try {
      await formRef.value?.validate();
    } catch {
      return;
    }

    const payload: ErpAiApi.ModelConfigSaveReq = {
      id: formData.value?.id,
      name: formState.name.trim(),
      provider: formState.provider,
      baseUrl: formState.baseUrl.trim(),
      modelId: formState.modelId.trim(),
      apiKey: formState.apiKey.trim(),
      contextWindow: formState.contextWindow || 32_768,
      reasoningEffort: formState.reasoningEffort || 'NONE',
      isDefault: Boolean(formState.isDefault),
      status: formState.status ?? 0,
      remark: formState.remark.trim(),
    };

    modalApi.lock();
    try {
      await (formData.value?.id
        ? updateModelConfig(payload)
        : createModelConfig(payload));
      await modalApi.close();
      emit('success');
      message.success($t('ui.actionMessage.operationSuccess'));
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      formData.value = undefined;
      resetFormState();
      return;
    }
    const data = modalApi.getData() as undefined | { id?: number };
    resetFormState();
    formRef.value?.clearValidate();

    if (!data?.id) {
      formData.value = undefined;
      return;
    }

    modalApi.lock();
    try {
      const detail = await getModelConfig(data.id);
      formData.value = detail;
      formState.id = detail.id;
      formState.name = detail.name || '';
      formState.provider =
        detail.provider === 'DEEPSEEK' ? 'DEEPSEEK' : 'OPENAI_COMPAT';
      formState.baseUrl = detail.baseUrl || '';
      formState.apiKey = detail.apiKeyMasked || '';
      formState.modelId = detail.modelId || '';
      formState.contextWindow = detail.contextWindow || 32_768;
      formState.reasoningEffort = detail.reasoningEffort || 'NONE';
      formState.isDefault = Boolean(detail.isDefault);
      formState.status = detail.status ?? 0;
      formState.remark = detail.remark || '';
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal :title="getTitle" class="w-3/5 max-w-3xl">
    <Form
      ref="formRef"
      :model="formState"
      :label-col="{ style: { width: '104px' } }"
      layout="horizontal"
      class="mx-2 pt-2"
    >
      <div class="grid grid-cols-2 gap-x-4">
        <FormItem
          label="配置名称"
          name="name"
          :rules="[{ required: true, message: '请输入配置名称' }]"
        >
          <Input
            v-model:value="formState.name"
            :maxlength="100"
            placeholder="如：DeepSeek 生产 / 本地测试网关"
          />
        </FormItem>

        <FormItem
          label="供应商"
          name="provider"
          :rules="[{ required: true, message: '请选择供应商' }]"
        >
          <Select
            v-model:value="formState.provider"
            :options="MODEL_PROVIDER_OPTIONS"
            placeholder="请选择供应商"
            @change="handleProviderChange"
          />
        </FormItem>

        <FormItem
          label="Base URL"
          name="baseUrl"
          class="col-span-2"
          :rules="[{ required: true, message: '请输入 Base URL' }]"
        >
          <div class="flex items-center gap-2">
            <Input
              v-model:value="formState.baseUrl"
              :maxlength="512"
              placeholder="如：https://api.deepseek.com/v1 或 http://127.0.0.1:18080/v1"
              class="min-w-0 flex-1"
            />
            <Button
              type="primary"
              ghost
              :loading="fetchingModels"
              @click="handleFetchRemoteModels"
            >
              从 URL 获取模型
            </Button>
          </div>
          <div v-if="fetchedFromUrl" class="mt-1 text-xs text-muted-foreground">
            已拉取：{{ fetchedFromUrl }}（共 {{ fetchedModels.length }} 个模型）
          </div>
        </FormItem>

        <FormItem
          label="API Key"
          name="apiKey"
          class="col-span-2"
          extra="编辑时留空或保留脱敏串则维持原加密密钥不变；拉取模型会优先使用此处输入的密钥"
        >
          <InputPassword
            v-model:value="formState.apiKey"
            autocomplete="new-password"
            placeholder="请输入 API Key（AES-256-GCM 加密存储）"
          />
        </FormItem>

        <FormItem
          label="Model ID"
          name="modelId"
          class="col-span-2"
          :rules="[{ required: true, message: '请输入或选择 Model ID' }]"
        >
          <AutoComplete
            v-model:value="formState.modelId"
            :options="autoCompleteOptions"
            :filter-option="false"
            allow-clear
            placeholder="点击上方「从 URL 获取模型」后下拉选择，或直接手输模型 ID"
            @select="handleSelectFetchedModel"
          >
            <template #option="item">
              <div class="flex items-center justify-between gap-2">
                <span
                  class="font-mono text-xs"
                  :class="
                    item.value === formState.modelId
                      ? 'font-semibold text-primary'
                      : ''
                  "
                >
                  {{ item.value }}
                </span>
                <div class="flex items-center gap-1">
                  <Tag class="m-0 text-[10px]">
                    {{ formatContextWindow(item.option.contextWindow) }}
                  </Tag>
                  <Tag
                    v-if="item.option.supportsThinking"
                    color="purple"
                    class="m-0 text-[10px]"
                  >
                    {{
                      item.option.recommendedReasoningEffort === 'NONE'
                        ? '支持思考'
                        : `思考:${getReasoningEffortMeta(item.option.recommendedReasoningEffort).label}`
                    }}
                  </Tag>
                </div>
              </div>
            </template>
          </AutoComplete>
          <div v-if="selectedMetaHint" class="mt-1 text-xs text-primary">
            {{ selectedMetaHint }}
          </div>
        </FormItem>

        <FormItem label="上下文窗口" name="contextWindow" class="col-span-2">
          <div class="flex flex-wrap items-center gap-2">
            <InputNumber
              v-model:value="formState.contextWindow"
              :min="1024"
              :max="4000000"
              :step="1024"
              class="w-40"
              addon-after="tokens"
            />
            <div class="flex flex-wrap gap-1">
              <Button
                v-for="preset in CONTEXT_WINDOW_PRESETS"
                :key="preset.value"
                size="small"
                :type="
                  formState.contextWindow === preset.value
                    ? 'primary'
                    : 'default'
                "
                @click="formState.contextWindow = preset.value"
              >
                {{ preset.label }}
              </Button>
            </div>
          </div>
        </FormItem>

        <FormItem label="思考强度" name="reasoningEffort" class="col-span-2">
          <RadioGroup
            v-model:value="formState.reasoningEffort"
            option-type="button"
            button-style="solid"
          >
            <Radio.Button
              v-for="item in REASONING_EFFORT_OPTIONS"
              :key="item.value"
              :value="item.value"
            >
              {{ item.label }}
            </Radio.Button>
          </RadioGroup>
        </FormItem>

        <FormItem label="状态" name="status">
          <RadioGroup
            v-model:value="formState.status"
            :options="MODEL_STATUS_OPTIONS"
          />
        </FormItem>

        <FormItem label="设为默认模型" name="isDefault">
          <Switch v-model:checked="formState.isDefault" />
        </FormItem>

        <FormItem label="备注" name="remark" class="col-span-2">
          <Input.TextArea
            v-model:value="formState.remark"
            :maxlength="500"
            :rows="2"
            placeholder="请输入备注说明"
          />
        </FormItem>
      </div>
    </Form>
  </Modal>
</template>
