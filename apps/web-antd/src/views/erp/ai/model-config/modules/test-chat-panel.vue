<script lang="ts" setup>
import type { ErpAiApi } from '#/api/erp/ai';

import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue';

import {
  Alert,
  Button,
  Empty,
  Image,
  Input,
  message,
  Popover,
  Select,
  Tag,
  Tooltip,
} from 'ant-design-vue';

import { getPlaygroundMenu, sendPlaygroundChat } from '#/api/erp/ai';
import { getProjectSimpleList } from '#/api/erp/construction/project';

interface PendingUploadItem {
  id: string;
  file: File;
  previewUrl: string;
}

defineProps<{
  showClose?: boolean;
}>();

const emit = defineEmits<{
  close: [];
}>();

interface ChatUiMessage {
  id: string;
  role: 'assistant' | 'user';
  text: string;
  images?: Array<{ fileName: string; fileUrl: string }>;
  toolTraces?: ErpAiApi.PlaygroundToolTrace[];
  pendingConfirmAction?: {
    label: string;
    replyText: string;
  };
}

const loadingMenu = ref(false);
const sending = ref(false);
const menuInfo = ref<ErpAiApi.PlaygroundMenuInfo>();
const projectOptions = ref<Array<{ label: string; value: number }>>([]);
const selectedProjectId = ref<number | undefined>();
const inputText = ref('');
const pendingImages = ref<PendingUploadItem[]>([]);
const chatMessages = ref<ChatUiMessage[]>([]);
const historyPayload = ref<Array<Record<string, any>>>([]);
const fileInputRef = ref<HTMLInputElement>();
const messageListRef = ref<HTMLElement>();

const TRACE_STATUS_COLORS: Record<string, string> = {
  OK: 'success',
  SUCCESS: 'success',
  NEED_CONFIRM: 'warning',
  AMBIGUOUS: 'gold',
  FORBIDDEN: 'error',
  VALIDATION_ERROR: 'volcano',
  ERROR: 'error',
};

function getTraceStatusColor(status?: string) {
  return TRACE_STATUS_COLORS[status || ''] ?? 'default';
}

function formatTraceJson(val: any): string {
  if (typeof val === 'string') {
    try {
      return JSON.stringify(JSON.parse(val), null, 2);
    } catch {
      return val;
    }
  }
  try {
    return JSON.stringify(val, null, 2);
  } catch {
    return String(val);
  }
}

function revokePendingUrls() {
  for (const item of pendingImages.value) {
    URL.revokeObjectURL(item.previewUrl);
  }
}

async function scrollToBottom() {
  await nextTick();
  if (messageListRef.value) {
    messageListRef.value.scrollTop = messageListRef.value.scrollHeight;
  }
}

async function refreshMenu() {
  loadingMenu.value = true;
  try {
    menuInfo.value = await getPlaygroundMenu();
  } catch {
    // 菜单加载异常不阻断对话框展示
  } finally {
    loadingMenu.value = false;
  }
}

async function loadProjects() {
  try {
    const list = await getProjectSimpleList();
    projectOptions.value = list
      .filter((item) => item.id !== undefined)
      .map((item) => ({
        label: item.no ? `${item.name} (${item.no})` : item.name,
        value: item.id as number,
      }));
    if (
      selectedProjectId.value === undefined &&
      projectOptions.value.length > 0
    ) {
      selectedProjectId.value = projectOptions.value[0]?.value;
    }
  } catch {
    // 项目下拉加载失败不影响手动测试
  }
}

function triggerFilePick() {
  fileInputRef.value?.click();
}

function appendFiles(files: File[]) {
  const allowedExt = new Set(['jpeg', 'jpg', 'png', 'webp']);
  for (const file of files) {
    const ext = file.name.split('.').pop()?.toLowerCase() ?? '';
    if (!allowedExt.has(ext) && !file.type.startsWith('image/')) {
      message.warning(`文件「${file.name}」不是支持的 PNG/JPG/WEBP 图片`);
      continue;
    }
    if (file.size > 10 * 1024 * 1024) {
      message.warning(`图片「${file.name}」超过 10MB 限制`);
      continue;
    }
    pendingImages.value.push({
      id: `${Date.now()}-${Math.random()}`,
      file,
      previewUrl: URL.createObjectURL(file),
    });
  }
}

function handleFileChange(event: Event) {
  const input = event.target as HTMLInputElement;
  if (input.files?.length) {
    appendFiles([...input.files]);
  }
  input.value = '';
}

function handlePaste(event: ClipboardEvent) {
  const items = event.clipboardData?.items;
  if (!items?.length) {
    return;
  }
  const files: File[] = [];
  for (const item of items) {
    if (item.kind === 'file' && item.type.startsWith('image/')) {
      const file = item.getAsFile();
      if (file) {
        files.push(file);
      }
    }
  }
  if (files.length > 0) {
    event.preventDefault();
    appendFiles(files);
  }
}

function removePendingImage(id: string) {
  const idx = pendingImages.value.findIndex((item) => item.id === id);
  if (idx !== -1) {
    const [removed] = pendingImages.value.splice(idx, 1);
    if (removed) {
      URL.revokeObjectURL(removed.previewUrl);
    }
  }
}

function resolveConfirmAction(
  traces: ErpAiApi.PlaygroundToolTrace[],
): ChatUiMessage['pendingConfirmAction'] {
  const needConfirm = traces.find((t) => t.status === 'NEED_CONFIRM');
  if (!needConfirm) {
    return undefined;
  }
  if (needConfirm.toolName === 'erp_prepare_purchase_and_in') {
    return { label: '一键确认入库', replyText: '确认入库' };
  }
  return { label: '一键回复确认', replyText: '确认' };
}

async function handleSend(overrideText?: string) {
  if (sending.value) {
    return;
  }
  if (!menuInfo.value?.modelReady) {
    message.warning('请先在左侧新增并启用一条默认模型配置');
    return;
  }

  const text = (overrideText ?? inputText.value).trim();
  const filesToSend = pendingImages.value.map((item) => item.file);
  if (!text && filesToSend.length === 0) {
    message.warning('请输入测试指令或选择测试图片');
    return;
  }

  const localUserImages = pendingImages.value.map((item) => ({
    fileName: item.file.name,
    fileUrl: item.previewUrl,
  }));

  chatMessages.value.push({
    id: `u-${Date.now()}`,
    role: 'user',
    text: text || `已上传 ${filesToSend.length} 张测试图片`,
    images: localUserImages.length > 0 ? localUserImages : undefined,
  });

  if (overrideText === undefined) {
    inputText.value = '';
  }
  pendingImages.value = [];
  await scrollToBottom();

  sending.value = true;
  try {
    const resp = await sendPlaygroundChat({
      message: text,
      files: filesToSend,
      historyJson:
        historyPayload.value.length > 0
          ? JSON.stringify(historyPayload.value)
          : undefined,
      projectId: selectedProjectId.value,
    });
    historyPayload.value = resp.messages || [];

    chatMessages.value.push({
      id: `a-${Date.now()}`,
      role: 'assistant',
      text: resp.reply || '（无文本返回）',
      toolTraces: resp.toolTraces,
      pendingConfirmAction: resolveConfirmAction(resp.toolTraces || []),
    });
  } catch (error: any) {
    const errText = error?.message || '调用失败，请检查默认模型地址或服务状态';
    chatMessages.value.push({
      id: `err-${Date.now()}`,
      role: 'assistant',
      text: `执行异常：${errText}`,
    });
  } finally {
    sending.value = false;
    await scrollToBottom();
  }
}

function handleClearSession() {
  revokePendingUrls();
  pendingImages.value = [];
  chatMessages.value = [];
  historyPayload.value = [];
}

function handleTextareaKeydown(event: KeyboardEvent) {
  if (event.key === 'Enter' && !event.shiftKey) {
    event.preventDefault();
    void handleSend();
  }
}

onMounted(() => {
  void refreshMenu();
  void loadProjects();
});

onBeforeUnmount(() => {
  revokePendingUrls();
});

defineExpose({
  refreshMenu,
});
</script>

<template>
  <div
    class="flex h-full flex-col overflow-hidden rounded-lg border border-border bg-card shadow-xs"
  >
    <!-- 顶部栏 -->
    <div
      class="flex items-center justify-between gap-2 border-b border-border px-3 py-2.5"
    >
      <div class="flex min-w-0 items-center gap-2">
        <span class="font-medium text-sm">AI 链路测试台</span>
        <Tag
          v-if="menuInfo?.modelReady"
          color="success"
          class="m-0 max-w-36 truncate"
        >
          {{ menuInfo.activeModelName }}
        </Tag>
        <Tag v-else color="warning" class="m-0">未配置默认模型</Tag>
      </div>
      <div class="flex shrink-0 items-center gap-1">
        <Button size="small" :loading="sending" @click="handleSend('0')">
          菜单
        </Button>
        <Button size="small" @click="handleClearSession">清空</Button>
        <Button v-if="showClose" size="small" @click="emit('close')">
          关闭
        </Button>
      </div>
    </div>

    <!-- 默认项目与快捷菜单区 -->
    <div class="space-y-2 border-b border-border bg-muted/20 px-3 py-2">
      <div class="flex items-center justify-between gap-2">
        <Select
          v-model:value="selectedProjectId"
          :options="projectOptions"
          allow-clear
          placeholder="默认测试项目（可选）"
          size="small"
          class="min-w-0 flex-1"
        />
        <Popover placement="bottomRight" trigger="click">
          <template #content>
            <div class="w-80 space-y-1.5 text-xs">
              <div class="font-medium text-foreground">
                固定图片文件名触发说明（tools/fake-provider/fixtures/）
              </div>
              <div
                v-for="flow in menuInfo?.imageFlows || []"
                :key="flow.fileName"
                class="rounded border border-border/70 p-1.5"
              >
                <div class="flex items-center justify-between gap-2">
                  <code class="font-mono text-primary">{{
                    flow.fileName
                  }}</code>
                  <Tag class="m-0">{{ flow.label }}</Tag>
                </div>
                <div class="mt-0.5 text-muted-foreground">
                  {{ flow.description }}
                </div>
              </div>
            </div>
          </template>
          <Button size="small" type="dashed">图片剧本说明</Button>
        </Popover>
      </div>

      <!-- 数字快捷指令 1~9 -->
      <div class="flex flex-wrap gap-1">
        <Tooltip
          v-for="cmd in (menuInfo?.commands || []).filter(
            (c) => c.code !== '0',
          )"
          :key="cmd.code"
          :title="cmd.description"
        >
          <Button
            size="small"
            :disabled="sending"
            @click="handleSend(cmd.sampleInput)"
          >
            {{ cmd.code }}.{{ cmd.label }}
          </Button>
        </Tooltip>
      </div>

      <Alert
        v-if="!loadingMenu && menuInfo && !menuInfo.modelReady"
        banner
        show-icon
        type="warning"
        message="当前没有启用的默认模型，请先在左侧配置并开启「默认模型」。"
        class="rounded text-xs"
      />
    </div>

    <!-- 消息记录区 -->
    <div ref="messageListRef" class="flex-1 space-y-3 overflow-y-auto p-3">
      <Empty
        v-if="chatMessages.length === 0"
        :image="Empty.PRESENTED_IMAGE_SIMPLE"
        description="点击上方 1~9 指令、直接打字（如发送 0 查看菜单）、或上传/粘贴固定名称图片即可跑通完整工具链路"
        class="my-8"
      />

      <div
        v-for="msg in chatMessages"
        :key="msg.id"
        :class="
          msg.role === 'user'
            ? 'flex flex-col items-end'
            : 'flex flex-col items-start'
        "
      >
        <div
          :class="
            msg.role === 'user'
              ? 'max-w-[90%] rounded-lg bg-primary px-3 py-2 text-xs text-primary-foreground'
              : 'w-full rounded-lg border border-border bg-muted/30 px-3 py-2 text-xs text-foreground'
          "
        >
          <div class="whitespace-pre-wrap break-words leading-relaxed">
            {{ msg.text }}
          </div>

          <div v-if="msg.images?.length" class="mt-2 flex flex-wrap gap-1.5">
            <div
              v-for="img in msg.images"
              :key="img.fileUrl"
              class="overflow-hidden rounded border border-white/30 bg-background/80 p-1"
            >
              <Image
                :src="img.fileUrl"
                :width="56"
                :height="56"
                class="rounded object-cover"
              />
              <div class="mt-0.5 max-w-16 truncate text-[10px] opacity-85">
                {{ img.fileName }}
              </div>
            </div>
          </div>

          <!-- 工具调用执行轨迹 -->
          <div
            v-if="msg.toolTraces?.length"
            class="mt-2 space-y-1.5 border-t border-border/70 pt-2"
          >
            <div class="text-[11px] font-medium text-muted-foreground">
              MCP 工具执行轨迹（{{ msg.toolTraces.length }} 步）
            </div>
            <div
              v-for="(trace, idx) in msg.toolTraces"
              :key="`${msg.id}-t-${idx}`"
              class="rounded border border-border bg-background p-2"
            >
              <div class="flex flex-wrap items-center justify-between gap-1">
                <div class="flex items-center gap-1.5">
                  <code class="font-mono text-[11px] font-semibold">
                    {{ trace.toolName }}
                  </code>
                  <Tag
                    :color="getTraceStatusColor(trace.status)"
                    class="m-0 text-[10px]"
                  >
                    {{ trace.status }}
                  </Tag>
                  <Tag v-if="trace.bizNo" color="blue" class="m-0 text-[10px]">
                    {{ trace.bizNo }}
                  </Tag>
                </div>
                <span
                  v-if="trace.durationMs"
                  class="text-[10px] text-muted-foreground"
                >
                  {{ trace.durationMs }}ms
                </span>
              </div>

              <div
                v-if="trace.summary"
                class="mt-1 text-[11px] text-foreground/90"
              >
                {{ trace.summary }}
              </div>

              <div
                v-if="trace.warnings?.length"
                class="mt-1 space-y-0.5 text-[11px] text-amber-600"
              >
                <div v-for="(w, wIdx) in trace.warnings" :key="wIdx">
                  ⚠ {{ w }}
                </div>
              </div>

              <details class="mt-1 text-[10px] text-muted-foreground">
                <summary class="cursor-pointer select-none">
                  查看入参 / 出参 JSON
                </summary>
                <pre
                  class="mt-1 max-h-40 overflow-auto rounded bg-muted p-1.5 font-mono text-[10px]"
                >
args: {{ formatTraceJson(trace.argumentsJson) }}
result: {{ formatTraceJson(trace.rawResult) }}</pre>
              </details>
            </div>
          </div>

          <div v-if="msg.pendingConfirmAction" class="mt-2">
            <Button
              size="small"
              type="primary"
              :disabled="sending"
              @click="handleSend(msg.pendingConfirmAction.replyText)"
            >
              {{ msg.pendingConfirmAction.label }}
            </Button>
          </div>
        </div>
      </div>
    </div>

    <!-- 底部输入与传图区 -->
    <div class="border-t border-border p-2.5">
      <div v-if="pendingImages.length > 0" class="mb-2 flex flex-wrap gap-1.5">
        <div
          v-for="item in pendingImages"
          :key="item.id"
          class="flex items-center gap-1 rounded border border-border bg-muted/40 px-1.5 py-0.5 text-xs"
        >
          <img
            :src="item.previewUrl"
            :alt="item.file.name"
            class="h-5 w-5 rounded object-cover"
          />
          <span class="max-w-28 truncate">{{ item.file.name }}</span>
          <button
            type="button"
            class="ml-0.5 cursor-pointer text-muted-foreground hover:text-destructive"
            @click="removePendingImage(item.id)"
          >
            ×
          </button>
        </div>
      </div>

      <input
        ref="fileInputRef"
        type="file"
        accept="image/png,image/jpeg,image/webp"
        multiple
        class="hidden"
        @change="handleFileChange"
      />

      <Input.TextArea
        v-model:value="inputText"
        :auto-size="{ minRows: 2, maxRows: 4 }"
        placeholder="输入数字指令(0~9)或业务消息，支持粘贴/上传固定名称测试图（Enter 发送，Shift+Enter 换行）"
        @keydown="handleTextareaKeydown"
        @paste="handlePaste"
      />

      <div class="mt-2 flex items-center justify-between gap-2">
        <span class="text-[11px] text-muted-foreground">
          支持：打卡图 / 支付截图 / 采购清单图
        </span>
        <div class="flex items-center gap-1.5">
          <Button size="small" :disabled="sending" @click="triggerFilePick">
            上传图片
          </Button>
          <Button
            size="small"
            type="primary"
            :loading="sending"
            @click="handleSend()"
          >
            发送
          </Button>
        </div>
      </div>
    </div>
  </div>
</template>
