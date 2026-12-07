<script lang="ts" setup>
import type { ErpAgentApi } from '#/api/erp/ai/agent';

import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';

import {
  Alert,
  Button,
  Empty,
  Image,
  Input,
  message,
  Popconfirm,
  Popover,
  Select,
  Tag,
  Tooltip,
} from 'ant-design-vue';

import {
  createAgentSession,
  deleteAgentSession,
  getAgentSessionMessages,
  getAgentStatus,
  listAgentSessions,
  stopAgentChat,
  streamAgentChat,
} from '#/api/erp/ai/agent';
import { getProjectSimpleList } from '#/api/erp/construction/project';

interface PendingUploadItem {
  id: string;
  file: File;
  previewUrl: string;
}

interface ChatUiMessage {
  id: string;
  role: 'assistant' | 'user';
  text: string;
  thinkingText?: string;
  streaming?: boolean;
  status?: string;
  images?: Array<{ fileName: string; fileUrl: string }>;
  toolTraces?: ErpAgentApi.AgentToolTrace[];
  pendingConfirmAction?: {
    label: string;
    replyText: string;
  };
}

interface VoucherPreset {
  accentColor: string;
  buttonLabel: string;
  fileName: string;
  lines: string[];
  prompt: string;
  tip: string;
  title: string;
}

const props = withDefaults(
  defineProps<{
    showClose?: boolean;
    closeLabel?: string;
    closeOnNavigate?: boolean;
  }>(),
  {
    showClose: false,
    closeLabel: '关闭',
    closeOnNavigate: true,
  },
);

const emit = defineEmits<{
  close: [];
}>();

const router = useRouter();
const isDev = import.meta.env.DEV;

const BIZ_TYPE_ROUTE_NAMES: Record<
  string,
  { label: string; routeName: string }
> = {
  WORKER: { label: '工人档案', routeName: 'ErpConstructionLaborWorker' },
  TEAM: { label: '班组管理', routeName: 'ErpConstructionLaborTeam' },
  WORK_LOG: { label: '记工日', routeName: 'ErpConstructionLaborWorkLog' },
  REIMBURSE: { label: '报销单', routeName: 'ErpConstructionFinanceReimburse' },
};

const WRITE_IMAGE_PRESETS: VoucherPreset[] = [
  {
    buttonLabel: '打卡(带图)',
    fileName: 'checkin_daily.png',
    title: '镇江项目 · 今日全体打卡合照（不识图）',
    lines: [
      '项目：镇江项目管道安装',
      '动作：全员出勤建记工单(status=5)',
      '凭证：直接挂接 WORK_LOG 原图',
    ],
    prompt: '请按默认流程登记今日打卡',
    tip: '自动生成 checkin_daily.png 并提交今日打卡记工单',
    accentColor: '#1677ff',
  },
  {
    buttonLabel: '报销(带图)',
    fileName: 'reimburse_ok.png',
    title: '微信支付凭证 · 加班工作餐',
    lines: ['商户：老味道餐馆', '实付金额：¥328.50', '报销人：张伟（MEAL）'],
    prompt: '登记报销：张伟 328.50元 工作餐',
    tip: '自动生成 reimburse_ok.png 并创建待审批报销单草稿',
    accentColor: '#13c2c2',
  },
  {
    buttonLabel: '采购入库(带图)',
    fileName: 'purchase_ok.png',
    title: '材料送货单 · 顺达/材料供应商1',
    lines: [
      '镀锌铁丝 DN12：100kg × ¥12.50 = ¥1250',
      '膨胀螺栓 M12：20盒 × ¥30.00 = ¥600',
      '合计：¥1850.00（待审核入库 status=10）',
    ],
    prompt: '录入送货单并生成待入库单',
    tip: '自动生成 purchase_ok.png 核算建采购单+待入库单(status=10)',
    accentColor: '#52c41a',
  },
  {
    buttonLabel: '现场签证(带图)',
    fileName: 'change_order.png',
    title: '工程现场签证 · 管道沟槽应急处置',
    lines: [
      '内容：东侧管道沟槽临时抽水与支护',
      '工时：2人 × 8小时 × ¥60 = ¥960',
      '附件：现场签证原图直接挂载',
    ],
    prompt: '请根据现场照片创建现场签证草稿',
    tip: '自动生成 change_order.png 并创建工程变更/签证草稿',
    accentColor: '#722ed1',
  },
];

const loadingStatus = ref(false);
const loadingSessions = ref(false);
const sending = ref(false);
const showDevTools = ref(false);
const statusInfo = ref<ErpAgentApi.AgentStatusInfo>();
const sessions = ref<ErpAgentApi.AgentSession[]>([]);
const activeSessionKey = ref<string | undefined>();
const projectOptions = ref<Array<{ label: string; value: number }>>([]);
const selectedProjectId = ref<number | undefined>();
const inputText = ref('');
const pendingImages = ref<PendingUploadItem[]>([]);
const chatMessages = ref<ChatUiMessage[]>([]);
const fileInputRef = ref<HTMLInputElement>();
const messageListRef = ref<HTMLElement>();
const activeAbortController = ref<AbortController | null>(null);

const sessionOptions = computed(() =>
  sessions.value.map((s) => ({
    label: s.title || '新对话',
    value: s.sessionKey,
  })),
);

const TRACE_STATUS_COLORS: Record<string, string> = {
  OK: 'success',
  SUCCESS: 'success',
  IDEMPOTENT_HIT: 'cyan',
  RUNNING: 'processing',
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

function resolveTraceRoute(bizType?: string) {
  if (!bizType) {
    return null;
  }
  const target = BIZ_TYPE_ROUTE_NAMES[bizType];
  if (!target || !router.hasRoute(target.routeName)) {
    return null;
  }
  return target;
}

function handleNavigateTrace(bizType?: string) {
  const target = resolveTraceRoute(bizType);
  if (target) {
    void router.push({ name: target.routeName });
    if (props.showClose && props.closeOnNavigate) {
      emit('close');
    }
  }
}

async function createTestVoucherFile(preset: VoucherPreset): Promise<File> {
  const canvas = document.createElement('canvas');
  canvas.width = 480;
  canvas.height = 240;
  const ctx = canvas.getContext('2d');
  if (!ctx) {
    throw new Error('浏览器不支持 Canvas 绘图');
  }
  ctx.fillStyle = '#ffffff';
  ctx.fillRect(0, 0, canvas.width, canvas.height);
  ctx.fillStyle = preset.accentColor;
  ctx.fillRect(0, 0, canvas.width, 48);
  ctx.fillStyle = '#ffffff';
  ctx.font = 'bold 18px sans-serif';
  ctx.fillText(preset.title, 18, 31);
  ctx.fillStyle = '#1f2937';
  ctx.font = '15px sans-serif';
  preset.lines.forEach((line, idx) => {
    ctx.fillText(line, 20, 86 + idx * 34);
  });
  ctx.strokeStyle = '#e5e7eb';
  ctx.strokeRect(1, 1, canvas.width - 2, canvas.height - 2);
  ctx.fillStyle = '#6b7280';
  ctx.font = '12px monospace';
  ctx.fillText(`AI-PLAYGROUND FIXTURE · ${preset.fileName}`, 20, 218);

  const blob = await new Promise<Blob>((resolve, reject) => {
    canvas.toBlob((res) => {
      if (res) {
        resolve(res);
      } else {
        reject(new Error('生成测试凭证图片失败'));
      }
    }, 'image/png');
  });
  return new File([blob], preset.fileName, { type: 'image/png' });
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

async function refreshStatus() {
  loadingStatus.value = true;
  try {
    statusInfo.value = await getAgentStatus();
  } catch {
    // 忽略状态探测失败
  } finally {
    loadingStatus.value = false;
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
    // 忽略项目加载异常
  }
}

async function loadSessions(autoSelectFirst = true) {
  loadingSessions.value = true;
  try {
    sessions.value = await listAgentSessions();
    if (
      autoSelectFirst &&
      !activeSessionKey.value &&
      sessions.value.length > 0
    ) {
      const first = sessions.value[0];
      if (first) {
        await handleSelectSession(first.sessionKey);
      }
    }
  } catch {
    // 忽略列表加载异常
  } finally {
    loadingSessions.value = false;
  }
}

async function handleSelectSession(sessionKey: string) {
  if (sending.value) {
    message.warning('请先等待或停止当前生成的回复');
    return;
  }
  activeSessionKey.value = sessionKey;
  const matched = sessions.value.find((s) => s.sessionKey === sessionKey);
  if (matched?.projectId) {
    selectedProjectId.value = matched.projectId;
  }
  try {
    const rows = await getAgentSessionMessages(sessionKey);
    chatMessages.value = rows.map((row) => ({
      id: `m-${row.id ?? Math.random()}`,
      role: row.role,
      text: row.contentText || '',
      status: row.status,
      images: row.mediaUrls?.map((url, idx) => ({
        fileName: `图片${idx + 1}`,
        fileUrl: url,
      })),
      toolTraces: row.toolTraces,
      pendingConfirmAction: resolveConfirmAction(row.toolTraces || []),
    }));
    await scrollToBottom();
  } catch (error: any) {
    message.error(error?.message || '加载会话记录失败');
  }
}

async function handleNewSession() {
  if (sending.value) {
    return;
  }
  try {
    const created = await createAgentSession({
      projectId: selectedProjectId.value,
      title: '新对话',
    });
    sessions.value.unshift(created);
    activeSessionKey.value = created.sessionKey;
    chatMessages.value = [];
  } catch (error: any) {
    message.error(error?.message || '新建会话失败');
  }
}

async function handleDeleteCurrentSession() {
  const key = activeSessionKey.value;
  if (!key || sending.value) {
    chatMessages.value = [];
    return;
  }
  try {
    await deleteAgentSession(key);
    sessions.value = sessions.value.filter((s) => s.sessionKey !== key);
    activeSessionKey.value = sessions.value[0]?.sessionKey;
    if (activeSessionKey.value) {
      await handleSelectSession(activeSessionKey.value);
    } else {
      chatMessages.value = [];
    }
  } catch (error: any) {
    message.error(error?.message || '删除会话失败');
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
  traces: ErpAgentApi.AgentToolTrace[],
): ChatUiMessage['pendingConfirmAction'] {
  const needConfirm = traces.find((t) => t.status === 'NEED_CONFIRM');
  if (!needConfirm) {
    return undefined;
  }
  return { label: '一键回复确认', replyText: '确认' };
}

async function handlePresetVoucherTest(preset: VoucherPreset) {
  if (sending.value) {
    return;
  }
  try {
    const file = await createTestVoucherFile(preset);
    await handleSend(preset.prompt, [file]);
  } catch (error: any) {
    message.error(error?.message || '生成测试图片失败');
  }
}

async function handleStopGeneration() {
  const key = activeSessionKey.value;
  if (key) {
    try {
      await stopAgentChat(key);
    } catch {
      // 忽略停止接口异常
    }
  }
  activeAbortController.value?.abort();
  activeAbortController.value = null;
}

async function handleSend(overrideText?: string, overrideFiles?: File[]) {
  if (sending.value) {
    return;
  }
  if (statusInfo.value && !statusInfo.value.modelReady) {
    message.warning('请先在「AI 管理 → 模型配置」中启用默认模型');
    return;
  }

  const text = (overrideText ?? inputText.value).trim();
  const useOverrideFiles = Boolean(overrideFiles?.length);
  const filesToSend = useOverrideFiles
    ? (overrideFiles as File[])
    : pendingImages.value.map((item) => item.file);

  if (!text && filesToSend.length === 0) {
    message.warning('请输入消息或上传图片');
    return;
  }

  const localUserImages = useOverrideFiles
    ? filesToSend.map((file) => ({
        fileName: file.name,
        fileUrl: URL.createObjectURL(file),
      }))
    : pendingImages.value.map((item) => ({
        fileName: item.file.name,
        fileUrl: item.previewUrl,
      }));

  chatMessages.value.push({
    id: `u-${Date.now()}`,
    role: 'user',
    text: text || `已上传 ${filesToSend.length} 张图片`,
    images: localUserImages.length > 0 ? localUserImages : undefined,
  });

  if (overrideText === undefined) {
    inputText.value = '';
  }
  if (!useOverrideFiles) {
    pendingImages.value = [];
  }

  const assistantMsg: ChatUiMessage = {
    id: `a-${Date.now()}`,
    role: 'assistant',
    text: '',
    thinkingText: '',
    streaming: true,
    toolTraces: [],
  };
  chatMessages.value.push(assistantMsg);
  const assistantIndex = chatMessages.value.length - 1;
  await scrollToBottom();

  const controller = new AbortController();
  activeAbortController.value = controller;
  sending.value = true;

  try {
    await streamAgentChat(
      {
        sessionKey: activeSessionKey.value,
        message: text,
        files: filesToSend,
        projectId: selectedProjectId.value,
      },
      {
        signal: controller.signal,
        onSession(payload) {
          activeSessionKey.value = payload.sessionKey;
          const existing = sessions.value.find(
            (s) => s.sessionKey === payload.sessionKey,
          );
          if (existing) {
            existing.title = payload.title || existing.title;
          } else {
            sessions.value.unshift({
              sessionKey: payload.sessionKey,
              title: payload.title || '新对话',
              projectId: selectedProjectId.value,
            });
          }
        },
        onThinking(delta) {
          const target = chatMessages.value[assistantIndex];
          if (target) {
            target.thinkingText = (target.thinkingText || '') + delta;
            void scrollToBottom();
          }
        },
        onDelta(delta) {
          const target = chatMessages.value[assistantIndex];
          if (target) {
            target.text += delta;
            void scrollToBottom();
          }
        },
        onToolStart(payload) {
          const target = chatMessages.value[assistantIndex];
          if (target) {
            target.toolTraces = target.toolTraces || [];
            target.toolTraces.push({
              toolCallId: payload.toolCallId,
              toolName: payload.toolName,
              status: 'RUNNING',
              summary: '正在执行...',
            });
            void scrollToBottom();
          }
        },
        onToolEnd(trace) {
          const target = chatMessages.value[assistantIndex];
          if (target) {
            target.toolTraces = target.toolTraces || [];
            const matchIdx = target.toolTraces.findIndex(
              (t) =>
                t.status === 'RUNNING' &&
                ((trace.toolCallId && t.toolCallId === trace.toolCallId) ||
                  t.toolName === trace.toolName),
            );
            if (matchIdx === -1) {
              target.toolTraces.push(trace);
            } else {
              target.toolTraces[matchIdx] = trace;
            }
            void scrollToBottom();
          }
        },
        onDone(payload) {
          const target = chatMessages.value[assistantIndex];
          if (target) {
            target.streaming = false;
            target.status = payload.status;
            if (!target.text && payload.reply) {
              target.text = payload.reply;
            }
            if (payload.toolTraces?.length) {
              target.toolTraces = payload.toolTraces;
              target.pendingConfirmAction = resolveConfirmAction(
                payload.toolTraces,
              );
            }
          }
        },
        onError(errText) {
          const target = chatMessages.value[assistantIndex];
          if (target) {
            target.streaming = false;
            target.status = 'FAILED';
            if (!target.text) {
              target.text = `执行异常：${errText}`;
            }
          }
        },
      },
    );
  } catch (error: any) {
    const target = chatMessages.value[assistantIndex];
    if (error?.name === 'AbortError') {
      if (target) {
        target.streaming = false;
        target.status = 'INTERRUPTED';
        if (!target.text) {
          target.text = '已停止生成';
        }
      }
    } else {
      const errText = error?.message || '调用失败，请检查模型配置与服务状态';
      if (target) {
        target.streaming = false;
        target.status = 'FAILED';
        target.text = `执行异常：${errText}`;
      }
    }
  } finally {
    const target = chatMessages.value[assistantIndex];
    if (target) {
      target.streaming = false;
      if (!target.text && !target.toolTraces?.length) {
        target.text = '（无文本返回）';
      }
    }
    sending.value = false;
    activeAbortController.value = null;
    await scrollToBottom();
    void loadSessions(false);
  }
}

function handleTextareaKeydown(event: KeyboardEvent) {
  if (event.key === 'Enter' && !event.shiftKey) {
    event.preventDefault();
    void handleSend();
  }
}

async function initPanel() {
  await Promise.all([refreshStatus(), loadProjects(), loadSessions(true)]);
}

onMounted(() => {
  void initPanel();
});

onBeforeUnmount(() => {
  activeAbortController.value?.abort();
  revokePendingUrls();
});

defineExpose({
  refreshStatus,
});
</script>

<template>
  <div class="flex h-full flex-col overflow-hidden bg-card">
    <!-- 顶部栏 -->
    <div
      class="flex items-center justify-between gap-2 border-b border-border px-3 py-2.5"
    >
      <div class="flex min-w-0 items-center gap-2">
        <span class="text-sm font-medium">ERP AI 助手</span>
        <Tag
          v-if="statusInfo?.modelReady"
          color="success"
          class="m-0 max-w-36 truncate"
        >
          {{ statusInfo.activeModelName }}
        </Tag>
        <Tag v-else color="warning" class="m-0">未配置默认模型</Tag>
      </div>
      <div class="flex shrink-0 items-center gap-1">
        <Button size="small" :disabled="sending" @click="handleNewSession">
          新对话
        </Button>
        <Popconfirm
          v-if="activeSessionKey"
          title="确定删除当前会话吗？"
          @confirm="handleDeleteCurrentSession"
        >
          <Button size="small" :disabled="sending">删除</Button>
        </Popconfirm>
        <Button v-if="showClose" size="small" @click="emit('close')">
          {{ props.closeLabel }}
        </Button>
      </div>
    </div>

    <!-- 会话切换与项目选择栏 -->
    <div class="space-y-2 border-b border-border bg-muted/20 px-3 py-2">
      <div class="flex items-center gap-2">
        <Select
          :value="activeSessionKey"
          :options="sessionOptions"
          :loading="loadingSessions"
          :disabled="sending"
          placeholder="选择历史对话或直接发消息新建"
          size="small"
          class="min-w-0 flex-1"
          @change="(val) => handleSelectSession(String(val))"
        />
        <Select
          v-model:value="selectedProjectId"
          :options="projectOptions"
          allow-clear
          placeholder="默认项目"
          size="small"
          class="w-36 shrink-0"
        />
      </div>

      <div
        v-if="isDev"
        class="flex flex-wrap items-center justify-between gap-1 text-[11px]"
      >
        <div class="flex items-center gap-1">
          <Button size="small" :disabled="sending" @click="handleSend('0')">
            菜单
          </Button>
          <Button
            size="small"
            type="dashed"
            @click="showDevTools = !showDevTools"
          >
            {{ showDevTools ? '收起开发快捷测试' : '开发快捷测试' }}
          </Button>
        </div>
        <span class="text-muted-foreground">工具：erp_schema / query / write</span>
      </div>

      <div v-if="isDev && showDevTools" class="flex flex-wrap gap-1 pt-0.5">
        <Tooltip
          v-for="preset in WRITE_IMAGE_PRESETS"
          :key="preset.fileName"
          :title="preset.tip"
        >
          <Button
            size="small"
            type="primary"
            ghost
            :disabled="sending"
            @click="handlePresetVoucherTest(preset)"
          >
            {{ preset.buttonLabel }}
          </Button>
        </Tooltip>
        <Popover placement="bottomRight" trigger="click">
          <template #content>
            <div class="flex flex-col gap-1">
              <Button size="small" :disabled="sending" @click="handleSend('1')">
                1.查记忆
              </Button>
              <Button size="small" :disabled="sending" @click="handleSend('2')">
                2.打卡候选人
              </Button>
              <Button
                size="small"
                :disabled="sending"
                @click="handleSend('12')"
              >
                12.操作手册
              </Button>
              <Button
                size="small"
                danger
                :disabled="sending"
                @click="handleSend('8')"
              >
                8.财务红线拦截(403)
              </Button>
            </div>
          </template>
          <Button size="small">更多指令</Button>
        </Popover>
      </div>

      <Alert
        v-if="!loadingStatus && statusInfo && !statusInfo.modelReady"
        banner
        show-icon
        type="warning"
        message="当前没有启用的默认模型，请先在「AI 管理 → 模型配置」中配置并启用默认模型。"
        class="rounded text-xs"
      />
    </div>

    <!-- 消息记录区 -->
    <div ref="messageListRef" class="flex-1 space-y-3 overflow-y-auto p-3">
      <Empty
        v-if="chatMessages.length === 0"
        :image="Empty.PRESENTED_IMAGE_SIMPLE"
        description="你好，我是 ERP 业务助手。可直接输入记工、报销、采购入库、台账查询需求，或上传现场/凭证图片。"
        class="my-10"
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
          <details
            v-if="msg.thinkingText"
            class="mb-1.5 rounded bg-background/70 px-2 py-1 text-[11px] text-muted-foreground"
          >
            <summary class="cursor-pointer select-none">思考过程</summary>
            <div class="mt-1 whitespace-pre-wrap break-words">
              {{ msg.thinkingText }}
            </div>
          </details>

          <div class="whitespace-pre-wrap break-words leading-relaxed">
            {{ msg.text }}
            <span
              v-if="msg.streaming"
              class="ml-1 inline-block h-3 w-1.5 animate-pulse bg-primary align-middle"
            ></span>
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
              工具调用轨迹（{{ msg.toolTraces.length }} 步）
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
                <div class="flex items-center gap-1.5">
                  <Button
                    v-if="resolveTraceRoute(trace.bizType)"
                    size="small"
                    type="link"
                    class="!h-auto !p-0 text-[11px]"
                    @click="handleNavigateTrace(trace.bizType)"
                  >
                    前往{{ resolveTraceRoute(trace.bizType)?.label }}
                  </Button>
                  <span
                    v-if="trace.durationMs"
                    class="text-[10px] text-muted-foreground"
                  >
                    {{ trace.durationMs }}ms
                  </span>
                </div>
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

              <details
                v-if="trace.status !== 'RUNNING'"
                class="mt-1 text-[10px] text-muted-foreground"
              >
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
        placeholder="输入业务指令或提问，支持粘贴/上传凭证与现场图片（Enter 发送，Shift+Enter 换行）"
        @keydown="handleTextareaKeydown"
        @paste="handlePaste"
      />

      <div class="mt-2 flex items-center justify-between gap-2">
        <span class="text-[11px] text-muted-foreground">
          支持：PNG/JPG/WEBP（≤10MB）
        </span>
        <div class="flex items-center gap-1.5">
          <Button size="small" :disabled="sending" @click="triggerFilePick">
            上传图片
          </Button>
          <Button
            v-if="sending"
            size="small"
            danger
            @click="handleStopGeneration"
          >
            停止生成
          </Button>
          <Button v-else size="small" type="primary" @click="handleSend()">
            发送
          </Button>
        </div>
      </div>
    </div>
  </div>
</template>
