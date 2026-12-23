<script lang="ts" setup>
import type { ErpAgentApi } from '#/api/erp/ai/agent';

import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';

import { useClipboard } from '@vueuse/core';
import {
  Alert,
  Button,
  Checkbox,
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
  attachAgentChat,
  compactAgentSession,
  createAgentSession,
  deleteAgentSession,
  getAgentSessionMessages,
  getAgentSessionStats,
  getAgentStatus,
  listAgentSessions,
  renameAgentSession,
  stopAgentChat,
  streamAgentChat,
} from '#/api/erp/ai/agent';
import { useErpProjectStore } from '#/store/erp-project';
import { resolveBizRoute } from '#/views/erp/ai/shared/biz-route-map';
import { fetchProjectSimpleListCached } from '#/views/erp/construction/shared/use-default-project';

import { renderAssistantMarkdown } from './markdown';
import {
  type AiQuickPrompt,
  buildPageContextSnapshot,
  getQuickPromptsForRoute,
  useAiDocumentContext,
} from './page-context';

interface PendingUploadItem {
  id: string;
  file: File;
  previewUrl: string;
}

interface ChatUiMessage {
  id: string;
  dbId?: number;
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

const STORAGE_ACTIVE_SESSION_KEY = 'erp_ai_active_session_key';
const STORAGE_CTX_EXPANDED_KEY = 'erp_ai_ctx_expanded';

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

const route = useRoute();
const router = useRouter();
const erpProjectStore = useErpProjectStore();
const { documentContext } = useAiDocumentContext();
const { copy } = useClipboard();
const isDev = import.meta.env.DEV;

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

function readSavedCtxExpanded(): boolean {
  try {
    return localStorage.getItem(STORAGE_CTX_EXPANDED_KEY) === '1';
  } catch {
    return false;
  }
}

function readSavedSessionKey(): string | undefined {
  try {
    return localStorage.getItem(STORAGE_ACTIVE_SESSION_KEY) || undefined;
  } catch {
    return undefined;
  }
}

function persistActiveSessionKey(key?: string) {
  try {
    if (key) {
      localStorage.setItem(STORAGE_ACTIVE_SESSION_KEY, key);
    } else {
      localStorage.removeItem(STORAGE_ACTIVE_SESSION_KEY);
    }
  } catch {
    // 忽略本地存储异常
  }
}

function persistCtxExpanded(val: boolean) {
  try {
    localStorage.setItem(STORAGE_CTX_EXPANDED_KEY, val ? '1' : '0');
  } catch {
    // 忽略本地存储异常
  }
}

const loadingStatus = ref(false);
const loadingSessions = ref(false);
const loadingSessionView = ref(true);
const compactingSessionKeys = ref<Record<string, boolean>>({});
const deletingSessionKeys = ref<Record<string, boolean>>({});
const stoppingSessionKeys = ref<Record<string, boolean>>({});
const refreshingSessionKeys = ref<Record<string, number>>({});
const ctxExpanded = ref<boolean>(readSavedCtxExpanded());
const showDevTools = ref(false);

const renamingSession = ref(false);
const renameTitle = ref('');
const renameInputRef = ref<any>();
let renameCommitted = false;

interface ActiveStreamState {
  controller: AbortController;
  runSeq: number;
  viewSeq: number;
  sessionKey?: string;
  assistantMessageId: string;
}

const MAX_AUTO_REATTACH = 12;
const AUTO_REATTACH_DELAY_MS = 400;

let sessionViewSeq = 0;
let isUnmounted = false;
let streamGeneration = 0;
let sessionListGeneration = 0;
let runningPollTimer: ReturnType<typeof setInterval> | undefined;
const localRunningSince = new Map<string, number>();

const statusInfo = ref<ErpAgentApi.AgentStatusInfo>();
const sessions = ref<ErpAgentApi.AgentSession[]>([]);
const activeSessionKey = ref<string | undefined>(readSavedSessionKey());
const sessionStats = ref<ErpAgentApi.AgentSessionStats | null>(null);
const projectOptions = ref<Array<{ label: string; value: number }>>([]);
const selectedProjectId = ref<number | undefined>();
const inputText = ref('');
const includePageContext = ref(true);
const imageUploadHint = ref('');
const pendingImages = ref<PendingUploadItem[]>([]);
const chatMessages = ref<ChatUiMessage[]>([]);
const fileInputRef = ref<HTMLInputElement>();
const textInputRef = ref<any>();
const messageListRef = ref<HTMLElement>();
const activeStream = ref<ActiveStreamState | null>(null);
const sending = computed(() => activeStream.value !== null);
const isActiveSessionCompacting = computed(() =>
  Boolean(
    activeSessionKey.value && compactingSessionKeys.value[activeSessionKey.value],
  ),
);
const isActiveSessionDeleting = computed(() =>
  Boolean(
    activeSessionKey.value && deletingSessionKeys.value[activeSessionKey.value],
  ),
);
const isActiveSessionRefreshing = computed(() =>
  Boolean(
    activeSessionKey.value &&
      (refreshingSessionKeys.value[activeSessionKey.value] || 0) > 0,
  ),
);
const isActiveSessionBusy = computed(
  () =>
    sending.value ||
    isActiveSessionCompacting.value ||
    isActiveSessionRefreshing.value ||
    Boolean(
      activeSessionKey.value &&
        (deletingSessionKeys.value[activeSessionKey.value] ||
          stoppingSessionKeys.value[activeSessionKey.value]),
    ),
);

const activeSession = computed(
  () =>
    sessions.value.find((s) => s.sessionKey === activeSessionKey.value) || null,
);

const sessionOptions = computed(() =>
  sessions.value.map((s) => ({
    label: s.running ? `● ${s.title || '新对话'} (生成中)` : s.title || '新对话',
    value: s.sessionKey,
  })),
);

const inputPlaceholder = computed(() =>
  !loadingSessionView.value && chatMessages.value.length === 0
    ? '试试输入：登记今日打卡、查询本月报销、录入送货单，或粘贴/上传凭证图片（Enter 发送，Shift+Enter 换行）'
    : '',
);

const currentRouteTitle = computed(() =>
  typeof route.meta?.title === 'string' ? route.meta.title.trim() : '',
);

const currentPageContextSnapshot = computed(() =>
  buildPageContextSnapshot(route, documentContext.value),
);

const currentProjectDisplayName = computed(() => {
  if (selectedProjectId.value === undefined) {
    return '全部项目';
  }
  const matchedProject = erpProjectStore.projects.find(
    (item) => item.id === selectedProjectId.value,
  );
  if (matchedProject?.name) {
    return matchedProject.name;
  }
  const matchedOption = projectOptions.value.find(
    (item) => item.value === selectedProjectId.value,
  );
  return matchedOption?.label || `项目 #${selectedProjectId.value}`;
});

const contextSummaryText = computed(() => {
  const parts = [
    currentProjectDisplayName.value,
    currentRouteTitle.value || route.path || '当前页',
  ];
  if (documentContext.value?.docNo) {
    parts.push(documentContext.value.docNo);
  }
  return parts.join(' · ');
});

const quickPrompts = computed(() => getQuickPromptsForRoute(route.path));

watch(inputText, (val) => {
  if (!val.trim() && imageUploadHint.value) {
    imageUploadHint.value = '';
  }
});

const meterStats = computed(() => {
  const defaultWin = Number(statusInfo.value?.contextWindow || 32768);
  const st = sessionStats.value;
  const used = st ? Number(st.usedTokens || 0) : 0;
  const win = st ? Number(st.contextWindow || defaultWin) : defaultWin;
  const pct = st ? Number(st.usagePct || 0) : 0;
  const compactedCount = st
    ? Number(st.compactedCount || 0)
    : Number(activeSession.value?.compactedCount || 0);
  const barWidth = Math.max(0, Math.min(100, pct));
  let barClass = 'bg-primary';
  if (pct >= 85) {
    barClass = 'bg-red-500';
  } else if (pct >= 65) {
    barClass = 'bg-amber-500';
  }
  return {
    used,
    win,
    pct,
    barWidth,
    barClass,
    compactedCount,
    activeMessages: st?.activeMessages ?? chatMessages.value.length,
    totalMessages: st?.totalMessages ?? chatMessages.value.length,
    summaryChars:
      st?.summaryChars ?? (activeSession.value?.summaryText?.length || 0),
    autoThresholdPct: st?.autoThresholdPct ?? 72,
  };
});

const summaryCardConfig = computed(() => {
  const summaryText = (activeSession.value?.summaryText || '').trim();
  if (!summaryText) {
    return null;
  }
  const compactedCount = Math.max(
    1,
    Number(
      sessionStats.value?.compactedCount ||
        activeSession.value?.compactedCount ||
        1,
    ),
  );
  const cutoffId = Number(
    sessionStats.value?.compactedBeforeTurnId ??
      activeSession.value?.compactedBeforeTurnId ??
      0,
  );
  let insertAfterIndex = -1;
  if (cutoffId > 0) {
    for (let i = 0; i < chatMessages.value.length; i++) {
      const m = chatMessages.value[i];
      if (m?.dbId && m.dbId <= cutoffId) {
        insertAfterIndex = i;
      }
    }
  }
  return {
    summaryText,
    compactedCount,
    cutoffId,
    insertAfterIndex,
  };
});

function formatTok(n?: number): string {
  const num = Number(n || 0);
  if (num >= 1000) {
    return `${(num / 1000).toFixed(1).replace(/\.0$/, '')}k`;
  }
  return String(Math.round(num));
}

function isArchivedMessage(msg: ChatUiMessage): boolean {
  const cutoff = summaryCardConfig.value?.cutoffId || 0;
  return Boolean(cutoff > 0 && msg.dbId && msg.dbId <= cutoff);
}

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

function getTraceDocTarget(trace: ErpAgentApi.AgentToolTrace) {
  return resolveBizRoute(trace.bizType);
}

function getTraceDocRef(trace: ErpAgentApi.AgentToolTrace): string {
  if (trace.bizNo) {
    return trace.bizNo;
  }
  if (trace.bizId !== undefined && trace.bizId !== null && trace.bizId > 0) {
    return `#${trace.bizId}`;
  }
  return '';
}

function handleNavigateTrace(trace: ErpAgentApi.AgentToolTrace) {
  const target = resolveBizRoute(trace.bizType);
  if (!target) {
    return;
  }
  const query: Record<string, string> = {};
  if (trace.bizNo) {
    query.no = trace.bizNo;
  } else if (
    trace.bizId !== undefined &&
    trace.bizId !== null &&
    trace.bizId > 0
  ) {
    query.id = String(trace.bizId);
  }
  void router.push({
    path: target.path,
    ...(Object.keys(query).length > 0 ? { query } : {}),
  });
  if (props.showClose && props.closeOnNavigate) {
    emit('close');
  }
}

function handleNavigateModelConfig() {
  if (router.hasRoute('ErpAiModelConfig')) {
    void router.push({ name: 'ErpAiModelConfig' });
    if (props.showClose && props.closeOnNavigate) {
      emit('close');
    }
  } else {
    message.info('请前往左侧菜单「AI 管理 → 模型配置」配置默认模型');
  }
}

function toggleCtxExpanded() {
  ctxExpanded.value = !ctxExpanded.value;
  persistCtxExpanded(ctxExpanded.value);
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

function isCurrentView(seq: number, expectedSessionKey?: string): boolean {
  if (isUnmounted || seq !== sessionViewSeq) {
    return false;
  }
  if (
    expectedSessionKey !== undefined &&
    activeSessionKey.value !== expectedSessionKey
  ) {
    return false;
  }
  return true;
}

function waitWithSignal(ms: number, signal: AbortSignal): Promise<void> {
  if (signal.aborted) {
    return Promise.reject(new DOMException('Aborted', 'AbortError'));
  }
  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => {
      signal.removeEventListener('abort', onAbort);
      resolve();
    }, ms);
    const onAbort = () => {
      clearTimeout(timer);
      reject(new DOMException('Aborted', 'AbortError'));
    };
    signal.addEventListener('abort', onAbort, { once: true });
  });
}

function detachLocalStream(expectedController?: AbortController) {
  const current = activeStream.value;
  if (!current) {
    return;
  }
  if (expectedController && current.controller !== expectedController) {
    return;
  }
  streamGeneration += 1;
  activeStream.value = null;
  current.controller.abort();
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
    await erpProjectStore.init();
    const list =
      erpProjectStore.projects.length > 0
        ? erpProjectStore.projects
        : await fetchProjectSimpleListCached();
    projectOptions.value = list
      .filter((item) => item.id !== undefined)
      .map((item) => ({
        label: item.no ? `${item.name} (${item.no})` : item.name,
        value: item.id as number,
      }));
    if (selectedProjectId.value === undefined) {
      selectedProjectId.value = erpProjectStore.currentProjectId;
    }
  } catch {
    // 忽略项目加载异常
  }
}

watch(
  () => erpProjectStore.currentProjectId,
  (nextId) => {
    selectedProjectId.value = nextId;
  },
);

function updateSessionInList(updated?: ErpAgentApi.AgentSession | null) {
  if (!updated?.sessionKey) {
    return;
  }
  sessionListGeneration += 1;
  const idx = sessions.value.findIndex(
    (s) => s.sessionKey === updated.sessionKey,
  );
  if (idx >= 0) {
    sessions.value[idx] = { ...sessions.value[idx], ...updated };
  } else {
    sessions.value.unshift(updated);
  }
}

function beginSessionRefresh(sessionKey: string) {
  refreshingSessionKeys.value = {
    ...refreshingSessionKeys.value,
    [sessionKey]: (refreshingSessionKeys.value[sessionKey] || 0) + 1,
  };
}

function endSessionRefresh(sessionKey: string) {
  const next = { ...refreshingSessionKeys.value };
  const remaining = (next[sessionKey] || 0) - 1;
  if (remaining > 0) {
    next[sessionKey] = remaining;
  } else {
    delete next[sessionKey];
  }
  refreshingSessionKeys.value = next;
}

async function loadSessions(autoSelect = true) {
  const initSeq = sessionViewSeq;
  const listReqSeq = ++sessionListGeneration;
  loadingSessions.value = true;
  try {
    const list = await listAgentSessions();
    if (
      isUnmounted ||
      initSeq !== sessionViewSeq ||
      listReqSeq !== sessionListGeneration
    ) {
      return;
    }
    sessions.value = list;
    loadingSessions.value = false;
    if (!autoSelect) {
      return;
    }
    if (sessions.value.length === 0) {
      activeSessionKey.value = undefined;
      persistActiveSessionKey(undefined);
      sessionStats.value = null;
      chatMessages.value = [];
      loadingSessionView.value = false;
      return;
    }
    const saved = activeSessionKey.value || readSavedSessionKey();
    const target =
      sessions.value.find((s) => s.sessionKey === saved) ||
      sessions.value.find((s) => s.running) ||
      sessions.value[0];
    if (target) {
      await handleSelectSession(target.sessionKey);
    }
  } catch {
    if (!isUnmounted && autoSelect && initSeq === sessionViewSeq) {
      loadingSessionView.value = false;
    }
  } finally {
    loadingSessions.value = false;
  }
}

async function refreshRunningSessionStates() {
  if (isUnmounted || !sessions.value.some((item) => item.running)) {
    return;
  }
  try {
    const list = await listAgentSessions();
    if (isUnmounted) {
      return;
    }
    const runningByKey = new Map(
      list.map((item) => [item.sessionKey, Boolean(item.running)]),
    );
    const locallyRunningKey = activeStream.value?.sessionKey;
    const now = Date.now();
    for (const item of sessions.value) {
      if (runningByKey.has(item.sessionKey)) {
        const remoteRunning = runningByKey.get(item.sessionKey) === true;
        const localSince = localRunningSince.get(item.sessionKey) || 0;
        const keepLocalRunning =
          !remoteRunning && localSince > 0 && now - localSince < 15_000;
        item.running =
          remoteRunning ||
          item.sessionKey === locallyRunningKey ||
          keepLocalRunning;
        if (!item.running) {
          localRunningSince.delete(item.sessionKey);
        }
      }
    }
  } catch {
    // 后台状态轮询失败不影响当前视图
  }
}

function mapTurnRowsToUi(
  rows: ErpAgentApi.AgentTurnMessage[],
): ChatUiMessage[] {
  return rows.map((row) => ({
    id: `m-${row.id ?? Math.random()}`,
    dbId: row.id,
    role: row.role,
    text: row.contentText || '',
    thinkingText: row.thinkingText || '',
    status: row.status,
    images: row.mediaUrls?.map((url, idx) => ({
      fileName: `图片${idx + 1}`,
      fileUrl: url,
    })),
    toolTraces: row.toolTraces,
    pendingConfirmAction: resolveConfirmAction(row.toolTraces || []),
  }));
}

interface StreamBinding {
  runSeq: number;
  viewSeq: number;
  getSessionKey: () => string | undefined;
  setSessionKey: (key: string) => void;
  assistantMessageId: string;
  isAttach?: boolean;
  onTerminal?: () => void;
}

function findAssistantMessage(messageId: string): ChatUiMessage | undefined {
  return chatMessages.value.find(
    (m) => m.id === messageId && m.role === 'assistant',
  );
}

function appendStreamErrorToTarget(
  target: ChatUiMessage,
  prefix: string,
  errText: string,
) {
  target.streaming = false;
  target.status = 'FAILED';
  target.text = target.text
    ? `${target.text}\n\n> ⚠ ${prefix}：${errText}`
    : `${prefix}：${errText}`;
}

function createStreamCallbacks(
  binding: StreamBinding,
): ErpAgentApi.StreamCallbacks {
  const isBoundViewActive = () => {
    if (
      isUnmounted ||
      binding.viewSeq !== sessionViewSeq ||
      binding.runSeq !== streamGeneration
    ) {
      return false;
    }
    const boundKey = binding.getSessionKey();
    if (boundKey !== undefined && activeSessionKey.value !== boundKey) {
      return false;
    }
    return true;
  };

  const getTarget = () => {
    if (!isBoundViewActive()) {
      return undefined;
    }
    return findAssistantMessage(binding.assistantMessageId);
  };

  return {
    onSession(payload) {
      if (!isBoundViewActive()) {
        return;
      }
      binding.setSessionKey(payload.sessionKey);
      if (
        activeStream.value?.runSeq === binding.runSeq &&
        activeStream.value.viewSeq === binding.viewSeq
      ) {
        activeStream.value.sessionKey = payload.sessionKey;
      }
      const existing = sessions.value.find(
        (s) => s.sessionKey === payload.sessionKey,
      );
      if (existing) {
        updateSessionInList({
          ...existing,
          title: payload.title || existing.title,
          running: true,
        });
      } else {
        updateSessionInList({
          sessionKey: payload.sessionKey,
          title: payload.title || '新对话',
          projectId: selectedProjectId.value,
          running: true,
        } as ErpAgentApi.AgentSession);
      }
      localRunningSince.set(payload.sessionKey, Date.now());
      if (!isUnmounted && binding.viewSeq === sessionViewSeq) {
        activeSessionKey.value = payload.sessionKey;
        persistActiveSessionKey(payload.sessionKey);
      }
    },
    onSnapshot(payload) {
      if (!isBoundViewActive() || binding.getSessionKey() !== payload.sessionKey) {
        return;
      }
      const target = getTarget();
      if (target) {
        target.thinkingText = payload.thinkingText || '';
        target.text = payload.reply || '';
        target.toolTraces = payload.toolTraces ? [...payload.toolTraces] : [];
        target.streaming = true;
        void scrollToBottom();
      }
    },
    async onIdle(payload) {
      binding.onTerminal?.();
      const sess = sessions.value.find(
        (s) => s.sessionKey === payload.sessionKey,
      );
      if (sess) {
        sess.running = false;
        localRunningSince.delete(payload.sessionKey);
      }
      if (!isBoundViewActive() || binding.getSessionKey() !== payload.sessionKey) {
        return;
      }
      if (payload.stats) {
        sessionStats.value = payload.stats;
      }
      const target = getTarget();
      if (target) {
        target.streaming = false;
      }
      beginSessionRefresh(payload.sessionKey);
      try {
        const [rows, stats] = await Promise.all([
          getAgentSessionMessages(payload.sessionKey),
          getAgentSessionStats(payload.sessionKey).catch(() => null),
        ]);
        if (
          isCurrentView(binding.viewSeq, payload.sessionKey) &&
          binding.runSeq === streamGeneration
        ) {
          // 刚在刷新间隙跑完：成功取回记录后再移除临时占位，避免失败时丢失错误落点
          const targetIdx = chatMessages.value.findIndex(
            (m) =>
              m.id === binding.assistantMessageId && m.role === 'assistant',
          );
          const target =
            targetIdx >= 0 ? chatMessages.value[targetIdx] : undefined;
          if (
            target &&
            !target.text &&
            !target.toolTraces?.length
          ) {
            chatMessages.value.splice(targetIdx, 1);
          }
          chatMessages.value = mapTurnRowsToUi(rows);
          if (stats) {
            sessionStats.value = stats;
          }
          await scrollToBottom();
        }
      } catch {
        const curTarget = getTarget();
        if (curTarget) {
          appendStreamErrorToTarget(
            curTarget,
            '刷新会话记录失败',
            '请切换会话后重试',
          );
        }
      } finally {
        endSessionRefresh(payload.sessionKey);
      }
    },
    onThinking(delta) {
      const target = getTarget();
      if (target) {
        target.thinkingText = (target.thinkingText || '') + delta;
        void scrollToBottom();
      }
    },
    onDelta(delta) {
      const target = getTarget();
      if (target) {
        target.text += delta;
        void scrollToBottom();
      }
    },
    onToolStart(payload) {
      const target = getTarget();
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
      const target = getTarget();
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
    onCompacted(payload) {
      if (payload.session) {
        updateSessionInList(payload.session);
      }
      const eventSessionKey =
        payload.stats?.sessionKey || payload.session?.sessionKey;
      if (
        isBoundViewActive() &&
        (!eventSessionKey || activeSessionKey.value === eventSessionKey)
      ) {
        if (payload.stats) {
          sessionStats.value = payload.stats;
        }
        if (payload.auto) {
          message.info('上下文占用较高，已自动压缩早期对话摘要');
        }
      }
    },
    onContextStats(stats) {
      if (isBoundViewActive() && activeSessionKey.value === stats.sessionKey) {
        sessionStats.value = stats;
      }
    },
    async onDone(payload) {
      binding.onTerminal?.();
      const sess = sessions.value.find(
        (s) => s.sessionKey === payload.sessionKey,
      );
      if (sess) {
        sess.running = false;
        localRunningSince.delete(payload.sessionKey);
      }
      if (!isBoundViewActive() || binding.getSessionKey() !== payload.sessionKey) {
        return;
      }
      const target = getTarget();
      if (target) {
        target.streaming = false;
        target.status = payload.status;
        if (!target.text && payload.reply) {
          target.text = payload.reply;
        }
        if (!target.thinkingText && payload.thinkingText) {
          target.thinkingText = payload.thinkingText;
        }
        if (payload.toolTraces?.length) {
          target.toolTraces = payload.toolTraces;
          target.pendingConfirmAction = resolveConfirmAction(payload.toolTraces);
        }
      }
      if (payload.contextStats && activeSessionKey.value === payload.sessionKey) {
        sessionStats.value = payload.contextStats;
      }
      if (binding.isAttach) {
        // 附着完成后同步一次数据库 ID，确保后续压缩分界线精确对齐
        beginSessionRefresh(payload.sessionKey);
        try {
          const rows = await getAgentSessionMessages(payload.sessionKey);
          if (
            isCurrentView(binding.viewSeq, payload.sessionKey) &&
            binding.runSeq === streamGeneration
          ) {
            chatMessages.value = mapTurnRowsToUi(rows);
          }
        } catch {
          // 附着完成后同步失败时保留已渲染的流式内容
        } finally {
          endSessionRefresh(payload.sessionKey);
        }
      }
    },
    onError(errText) {
      binding.onTerminal?.();
      const key = binding.getSessionKey();
      if (key) {
        const sess = sessions.value.find((s) => s.sessionKey === key);
        if (sess) {
          sess.running = false;
        }
        localRunningSince.delete(key);
      }
      const target = getTarget();
      if (target) {
        appendStreamErrorToTarget(target, '执行异常', errText);
      }
    },
  };
}

async function reattachUntilTerminal(
  controller: AbortController,
  runSeq: number,
  viewSeq: number,
  getSessionKey: () => string | undefined,
  setSessionKey: (key: string) => void,
  assistantMessageId: string,
  initialTerminalReceived: boolean,
) {
  let terminalReceived = initialTerminalReceived;
  let attempts = 0;

  while (
    !terminalReceived &&
    !controller.signal.aborted &&
    attempts < MAX_AUTO_REATTACH
  ) {
    const key = getSessionKey();
    if (!key || !isCurrentView(viewSeq, key)) {
      break;
    }
    attempts += 1;
    await waitWithSignal(AUTO_REATTACH_DELAY_MS, controller.signal);
    if (controller.signal.aborted || !isCurrentView(viewSeq, key)) {
      break;
    }
    await attachAgentChat(key, {
      signal: controller.signal,
      ...createStreamCallbacks({
        runSeq,
        viewSeq,
        getSessionKey,
        setSessionKey,
        assistantMessageId,
        isAttach: true,
        onTerminal: () => {
          terminalReceived = true;
        },
      }),
    });
  }
}

async function attachRunningSession(sessionKey: string, viewSeq: number) {
  if (!isCurrentView(viewSeq, sessionKey)) {
    return;
  }
  const runSeq = ++streamGeneration;
  const assistantMessageId = `a-attach-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`;
  const placeholder: ChatUiMessage = {
    id: assistantMessageId,
    role: 'assistant',
    text: '',
    thinkingText: '',
    streaming: true,
    toolTraces: [],
  };
  chatMessages.value.push(placeholder);
  await scrollToBottom();

  if (!isCurrentView(viewSeq, sessionKey)) {
    return;
  }

  const controller = new AbortController();
  activeStream.value = {
    controller,
    runSeq,
    viewSeq,
    sessionKey,
    assistantMessageId,
  };
  localRunningSince.set(sessionKey, Date.now());
  let boundSessionKey: string | undefined = sessionKey;
  let terminalReceived = false;

  try {
    await attachAgentChat(sessionKey, {
      signal: controller.signal,
      ...createStreamCallbacks({
        runSeq,
        viewSeq,
        getSessionKey: () => boundSessionKey,
        setSessionKey: (k) => {
          boundSessionKey = k;
        },
        assistantMessageId,
        isAttach: true,
        onTerminal: () => {
          terminalReceived = true;
        },
      }),
    });
    if (!terminalReceived && !controller.signal.aborted) {
      await reattachUntilTerminal(
        controller,
        runSeq,
        viewSeq,
        () => boundSessionKey,
        (k) => {
          boundSessionKey = k;
        },
        assistantMessageId,
        false,
      );
    }
  } catch (error: any) {
    if (error?.name !== 'AbortError' && isCurrentView(viewSeq, boundSessionKey)) {
      const target = findAssistantMessage(assistantMessageId);
      if (target) {
        appendStreamErrorToTarget(
          target,
          '重连流中断',
          error?.message || '请刷新重试',
        );
      }
    }
  } finally {
    if (activeStream.value?.controller === controller) {
      activeStream.value = null;
    }
    if (isCurrentView(viewSeq, boundSessionKey)) {
      const target = findAssistantMessage(assistantMessageId);
      if (target) {
        target.streaming = false;
      }
    }
    if (!isUnmounted) {
      void loadSessions(false);
    }
  }
}

async function handleSelectSession(sessionKey: string) {
  if (!sessionKey) {
    return;
  }
  const seq = ++sessionViewSeq;
  // 切换会话仅断开前端本地 SSE 订阅，绝不中断后台仍在跑的会话
  detachLocalStream();
  renamingSession.value = false;

  activeSessionKey.value = sessionKey;
  persistActiveSessionKey(sessionKey);
  chatMessages.value = [];
  sessionStats.value = null;
  loadingSessionView.value = true;

  const matched = sessions.value.find((s) => s.sessionKey === sessionKey);
  if (matched?.projectId) {
    selectedProjectId.value = matched.projectId;
  }

  try {
    const [rows, stats] = await Promise.all([
      getAgentSessionMessages(sessionKey),
      getAgentSessionStats(sessionKey).catch(() => null),
    ]);
    if (!isCurrentView(seq, sessionKey)) {
      return;
    }
    chatMessages.value = mapTurnRowsToUi(rows);
    sessionStats.value = stats;
    loadingSessionView.value = false;
    await scrollToBottom();

    if (!isCurrentView(seq, sessionKey)) {
      return;
    }
    if (stats?.running || matched?.running) {
      await attachRunningSession(sessionKey, seq);
    }
  } catch (error: any) {
    if (isCurrentView(seq, sessionKey)) {
      message.error(error?.message || '加载会话记录失败');
    }
  } finally {
    if (seq === sessionViewSeq) {
      loadingSessionView.value = false;
    }
  }
}

async function handleNewSession() {
  const seq = ++sessionViewSeq;
  detachLocalStream();
  renamingSession.value = false;
  activeSessionKey.value = undefined;
  chatMessages.value = [];
  sessionStats.value = null;
  loadingSessionView.value = true;

  try {
    const created = await createAgentSession({
      projectId: selectedProjectId.value,
      title: '新对话',
    });
    if (isUnmounted) {
      return;
    }
    updateSessionInList(created);
    if (!isCurrentView(seq)) {
      return;
    }
    activeSessionKey.value = created.sessionKey;
    persistActiveSessionKey(created.sessionKey);
    chatMessages.value = [];
    loadingSessionView.value = false;
    const stats = await getAgentSessionStats(created.sessionKey).catch(
      () => null,
    );
    if (isCurrentView(seq, created.sessionKey)) {
      sessionStats.value = stats;
    }
  } catch (error: any) {
    if (isCurrentView(seq)) {
      message.error(error?.message || '新建会话失败');
    }
  } finally {
    if (seq === sessionViewSeq) {
      loadingSessionView.value = false;
    }
  }
}

function startRenameSession() {
  const sess = activeSession.value;
  if (!sess) {
    return;
  }
  renameCommitted = false;
  renameTitle.value = sess.title || '新对话';
  renamingSession.value = true;
  void nextTick(() => {
    const inputEl = renameInputRef.value?.input ?? renameInputRef.value;
    if (inputEl && typeof inputEl.focus === 'function') {
      inputEl.focus();
      inputEl.select?.();
    }
  });
}

async function finishRenameSession(save: boolean) {
  if (renameCommitted || !renamingSession.value) {
    return;
  }
  renameCommitted = true;
  renamingSession.value = false;

  if (!save || !activeSession.value) {
    return;
  }
  const targetKey = activeSession.value.sessionKey;
  const oldTitle = activeSession.value.title;
  const nextTitle = renameTitle.value.trim();
  if (!nextTitle || nextTitle === oldTitle) {
    return;
  }
  try {
    await renameAgentSession({ sessionKey: targetKey, title: nextTitle });
    if (isUnmounted) {
      return;
    }
    const targetSession = sessions.value.find(
      (s) => s.sessionKey === targetKey,
    );
    if (targetSession) {
      updateSessionInList({ ...targetSession, title: nextTitle });
    }
    message.success('对话名称已更新');
  } catch (error: any) {
    if (!isUnmounted) {
      message.error(error?.message || '重命名失败');
    }
  }
}

function handleRenameKeydown(event: KeyboardEvent) {
  if (event.isComposing || event.keyCode === 229) {
    return;
  }
  if (event.key === 'Enter') {
    event.preventDefault();
    void finishRenameSession(true);
  } else if (event.key === 'Escape') {
    event.preventDefault();
    void finishRenameSession(false);
  }
}

async function handleCompactSession() {
  const key = activeSessionKey.value;
  if (!key || isActiveSessionBusy.value || loadingSessionView.value) {
    return;
  }
  streamGeneration += 1;
  compactingSessionKeys.value = { ...compactingSessionKeys.value, [key]: true };
  try {
    const res = await compactAgentSession({
      sessionKey: key,
      keepRecentTurns: 2,
      force: false,
    });
    if (isUnmounted) {
      return;
    }
    if (res.session) {
      updateSessionInList(res.session);
    }
    if (res.stats && activeSessionKey.value === key && !loadingSessionView.value) {
      sessionStats.value = res.stats;
    }
    if (res.compacted) {
      const savedTokens = Math.max(
        0,
        Number(res.beforeTokens || 0) - Number(res.afterTokens || 0),
      );
      const tokenTip =
        savedTokens > 0 ? `，节省约 ${formatTok(savedTokens)} tokens` : '';
      message.success(
        `已完成上下文压缩（归档 ${res.compactedMessages || 0} 条早期消息${tokenTip}）`,
      );
      if (activeSessionKey.value === key && !loadingSessionView.value) {
        const reloadSeq = sessionViewSeq;
        try {
          const rows = await getAgentSessionMessages(key);
          if (isCurrentView(reloadSeq, key)) {
            chatMessages.value = mapTurnRowsToUi(rows);
          }
        } catch {
          if (isCurrentView(reloadSeq, key)) {
            message.warning('上下文已压缩，但刷新消息列表失败，请切换会话重试');
          }
        }
      }
    } else {
      message.info(res.reason || '当前对话较短，暂无可压缩历史');
    }
  } catch (error: any) {
    if (!isUnmounted) {
      message.error(error?.message || '上下文压缩失败');
    }
  } finally {
    const nextMap = { ...compactingSessionKeys.value };
    delete nextMap[key];
    compactingSessionKeys.value = nextMap;
  }
}

async function handleDeleteCurrentSession() {
  const key = activeSessionKey.value;
  if (!key) {
    chatMessages.value = [];
    return;
  }
  if (
    loadingSessionView.value ||
    isActiveSessionRefreshing.value ||
    compactingSessionKeys.value[key] ||
    deletingSessionKeys.value[key] ||
    stoppingSessionKeys.value[key]
  ) {
    return;
  }
  sessionViewSeq += 1;
  sessionListGeneration += 1;
  deletingSessionKeys.value = { ...deletingSessionKeys.value, [key]: true };
  if (
    activeStream.value &&
    activeStream.value.sessionKey === key
  ) {
    detachLocalStream(activeStream.value.controller);
  }
  try {
    await deleteAgentSession(key);
    if (isUnmounted) {
      return;
    }
    sessionListGeneration += 1;
    sessions.value = sessions.value.filter((s) => s.sessionKey !== key);
    message.success('已删除对话');
    if (activeSessionKey.value !== key) {
      return;
    }
    const nextKey = sessions.value[0]?.sessionKey;
    if (nextKey) {
      await handleSelectSession(nextKey);
    } else {
      sessionViewSeq += 1;
      activeSessionKey.value = undefined;
      persistActiveSessionKey(undefined);
      chatMessages.value = [];
      sessionStats.value = null;
    }
  } catch (error: any) {
    if (!isUnmounted && activeSessionKey.value === key) {
      message.error(error?.message || '删除对话失败');
    }
  } finally {
    sessionListGeneration += 1;
    const nextMap = { ...deletingSessionKeys.value };
    delete nextMap[key];
    deletingSessionKeys.value = nextMap;
  }
}

function triggerFilePick() {
  fileInputRef.value?.click();
}

function appendFiles(files: File[]) {
  const allowedExt = new Set(['jpeg', 'jpg', 'png', 'webp']);
  let addedCount = 0;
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
    addedCount += 1;
  }
  if (addedCount > 0) {
    imageUploadHint.value = '';
  }
}

function focusInputTextarea() {
  void nextTick(() => {
    const refVal = textInputRef.value;
    if (!refVal) {
      return;
    }
    if (typeof refVal.focus === 'function') {
      refVal.focus();
    } else if (
      refVal.resizableTextArea?.textArea &&
      typeof refVal.resizableTextArea.textArea.focus === 'function'
    ) {
      refVal.resizableTextArea.textArea.focus();
    }
  });
}

function handleQuickPromptClick(item: AiQuickPrompt) {
  if (item.needsImage) {
    inputText.value = item.prompt;
    imageUploadHint.value =
      item.imageHint || '请粘贴或点击回形针上传相关图片后再发送';
    focusInputTextarea();
    return;
  }
  imageUploadHint.value = '';
  inputText.value = item.prompt;
  if (!isActiveSessionBusy.value && statusInfo.value?.modelReady) {
    void handleSend();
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
  if (isActiveSessionBusy.value || loadingSessionView.value) {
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
  const current = activeStream.value;
  const key = current?.sessionKey || activeSessionKey.value;
  if (key && stoppingSessionKeys.value[key]) {
    return;
  }
  if (key) {
    stoppingSessionKeys.value = { ...stoppingSessionKeys.value, [key]: true };
  }
  if (current) {
    detachLocalStream(current.controller);
  }
  if (!key) {
    return;
  }
  try {
    await stopAgentChat(key);
    const sess = sessions.value.find((s) => s.sessionKey === key);
    if (sess) {
      sess.running = false;
      localRunningSince.delete(key);
    }
  } catch {
    // 忽略停止接口异常
  } finally {
    const nextMap = { ...stoppingSessionKeys.value };
    delete nextMap[key];
    stoppingSessionKeys.value = nextMap;
  }
}

async function handleSend(overrideText?: string, overrideFiles?: File[]) {
  if (isActiveSessionBusy.value || loadingSessionView.value) {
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

  imageUploadHint.value = '';

  const localUserImages = useOverrideFiles
    ? filesToSend.map((file) => ({
        fileName: file.name,
        fileUrl: URL.createObjectURL(file),
      }))
    : pendingImages.value.map((item) => ({
        fileName: item.file.name,
        fileUrl: item.previewUrl,
      }));

  const viewSeq = sessionViewSeq;
  const runSeq = ++streamGeneration;
  let boundSessionKey = activeSessionKey.value;
  const assistantMessageId = `a-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`;

  chatMessages.value.push({
    id: `u-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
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
    id: assistantMessageId,
    role: 'assistant',
    text: '',
    thinkingText: '',
    streaming: true,
    toolTraces: [],
  };
  chatMessages.value.push(assistantMsg);
  await scrollToBottom();

  const controller = new AbortController();
  activeStream.value = {
    controller,
    runSeq,
    viewSeq,
    sessionKey: boundSessionKey,
    assistantMessageId,
  };
  if (boundSessionKey) {
    localRunningSince.set(boundSessionKey, Date.now());
  }
  let terminalReceived = false;

  try {
    await streamAgentChat(
      {
        sessionKey: boundSessionKey,
        message: text,
        files: filesToSend,
        projectId: selectedProjectId.value,
        pageContext: includePageContext.value
          ? currentPageContextSnapshot.value
          : undefined,
      },
      {
        signal: controller.signal,
        ...createStreamCallbacks({
          runSeq,
          viewSeq,
          getSessionKey: () => boundSessionKey,
          setSessionKey: (k) => {
            boundSessionKey = k;
          },
          assistantMessageId,
          onTerminal: () => {
            terminalReceived = true;
          },
        }),
      },
    );
    if (!terminalReceived && !controller.signal.aborted && boundSessionKey) {
      await reattachUntilTerminal(
        controller,
        runSeq,
        viewSeq,
        () => boundSessionKey,
        (k) => {
          boundSessionKey = k;
        },
        assistantMessageId,
        false,
      );
    }
  } catch (error: any) {
    if (isCurrentView(viewSeq, boundSessionKey)) {
      const target = findAssistantMessage(assistantMessageId);
      if (error?.name === 'AbortError') {
        if (target) {
          target.streaming = false;
          target.status = 'INTERRUPTED';
          if (!target.text && !target.toolTraces?.length) {
            target.text = '已停止生成';
          }
        }
      } else {
        const errText =
          error?.message || '调用失败，请检查模型配置与服务状态';
        if (target) {
          appendStreamErrorToTarget(target, '执行异常', errText);
        }
      }
    }
  } finally {
    if (activeStream.value?.controller === controller) {
      activeStream.value = null;
    }
    if (isCurrentView(viewSeq, boundSessionKey)) {
      const target = findAssistantMessage(assistantMessageId);
      if (target) {
        target.streaming = false;
        if (!target.text && !target.toolTraces?.length) {
          target.text = '（无文本返回）';
        }
      }
      await scrollToBottom();
    }
    if (!isUnmounted) {
      void loadSessions(false);
    }
  }
}

function handleTextareaKeydown(event: KeyboardEvent) {
  if (
    event.key === 'Enter' &&
    !event.shiftKey &&
    !event.isComposing &&
    event.keyCode !== 229
  ) {
    event.preventDefault();
    void handleSend();
  }
}

function handleMessageListClick(event: MouseEvent) {
  const targetEl = event.target as HTMLElement | null;
  const copyBtn = targetEl?.closest?.('.ai-code-copy-btn');
  if (copyBtn) {
    const codeText =
      copyBtn.closest('.ai-code-wrap')?.querySelector('code')?.textContent ?? '';
    if (codeText) {
      void copy(codeText).then(() => {
        message.success('代码已复制');
      });
    }
  }
}

async function initPanel() {
  await Promise.all([refreshStatus(), loadProjects(), loadSessions(true)]);
}

onMounted(() => {
  void initPanel();
  runningPollTimer = setInterval(() => {
    void refreshRunningSessionStates();
  }, 5000);
});

onBeforeUnmount(() => {
  // 组件卸载/页面销毁时仅取消前端 SSE 读取，绝不终止后端执行
  isUnmounted = true;
  sessionViewSeq += 1;
  streamGeneration += 1;
  if (runningPollTimer) {
    clearInterval(runningPollTimer);
    runningPollTimer = undefined;
  }
  detachLocalStream();
  revokePendingUrls();
});

defineExpose({
  refreshStatus,
});
</script>

<template>
  <div class="flex h-full flex-col overflow-hidden bg-card">
    <!-- 顶部栏：单行紧凑（会话切换 + 行内改名 + 模型状态 + 新建/删除/收起） -->
    <div
      class="flex h-12 shrink-0 items-center justify-between gap-2 border-b border-border px-2.5"
    >
      <div class="flex min-w-0 flex-1 items-center gap-1.5">
        <span class="shrink-0 text-sm font-semibold text-primary">✦</span>

        <template v-if="renamingSession">
          <Input
            ref="renameInputRef"
            v-model:value="renameTitle"
            size="small"
            :maxlength="80"
            placeholder="输入对话名称..."
            class="min-w-0 flex-1"
            @keydown="handleRenameKeydown"
            @blur="finishRenameSession(true)"
          />
        </template>
        <template v-else>
          <Select
            :value="activeSessionKey"
            :options="sessionOptions"
            :loading="loadingSessions"
            placeholder="新对话"
            size="small"
            class="min-w-0 flex-1"
            @change="(val) => handleSelectSession(String(val))"
          />
          <Tooltip title="重命名当前对话">
            <Button
              size="small"
              type="text"
              aria-label="重命名当前对话"
              class="shrink-0 !px-1.5 text-muted-foreground hover:text-primary"
              :disabled="
                !activeSessionKey ||
                isActiveSessionBusy ||
                loadingSessionView
              "
              @click="startRenameSession"
            >
              ✎
            </Button>
          </Tooltip>
        </template>
      </div>

      <div class="flex shrink-0 items-center gap-1">
        <Tooltip
          :title="
            statusInfo?.modelReady
              ? `当前模型：${statusInfo.activeModelName}（点击前往模型配置）`
              : '未配置默认模型，点击前往设置'
          "
        >
          <button
            type="button"
            :aria-label="
              statusInfo?.modelReady
                ? `当前模型 ${statusInfo.activeModelName}，前往模型配置`
                : '未配置默认模型，前往模型配置'
            "
            class="inline-flex h-6 max-w-28 cursor-pointer items-center gap-1.5 rounded-full border border-border bg-muted/40 px-2 text-[11px] text-muted-foreground transition-colors hover:border-primary hover:text-primary"
            @click="handleNavigateModelConfig"
          >
            <span
              :class="
                statusInfo?.modelReady ? 'bg-emerald-500' : 'bg-amber-500'
              "
              class="h-1.5 w-1.5 shrink-0 rounded-full"
            ></span>
            <span class="truncate">
              {{
                statusInfo?.modelReady
                  ? statusInfo.activeModelName
                  : '未配置'
              }}
            </span>
          </button>
        </Tooltip>

        <Button size="small" @click="handleNewSession">+ 新对话</Button>

        <Popconfirm
          v-if="activeSessionKey"
          title="确定删除当前会话及其全部记录吗？"
          :disabled="
            isActiveSessionCompacting ||
            isActiveSessionDeleting ||
            isActiveSessionRefreshing ||
            (activeSessionKey && stoppingSessionKeys[activeSessionKey]) ||
            loadingSessionView
          "
          @confirm="handleDeleteCurrentSession"
        >
          <Button
            size="small"
            danger
            ghost
            aria-label="删除当前对话"
            :disabled="
              isActiveSessionCompacting ||
              isActiveSessionDeleting ||
              isActiveSessionRefreshing ||
              (activeSessionKey && stoppingSessionKeys[activeSessionKey]) ||
              loadingSessionView
            "
          >
            删
          </Button>
        </Popconfirm>

        <Button
          v-if="showClose"
          size="small"
          type="text"
          :aria-label="closeLabel || '关闭'"
          @click="emit('close')"
        >
          ✕
        </Button>
      </div>
    </div>

    <!-- 可折叠上下文面板：默认仅单行进度压缩条，点击展开默认项目与开发测试 -->
    <div class="shrink-0 border-b border-border bg-muted/20 px-2.5 py-1.5">
      <div class="flex items-center gap-2">
        <Tooltip
          :title="`活跃消息 ${meterStats.activeMessages} / 总消息 ${meterStats.totalMessages} 条 · 摘要 ${meterStats.summaryChars} 字 · 自动压缩阈值 ${meterStats.autoThresholdPct}%`"
        >
          <div class="flex min-w-0 flex-1 items-center gap-2">
            <div
              role="progressbar"
              :aria-valuenow="meterStats.pct"
              aria-valuemin="0"
              aria-valuemax="100"
              :aria-label="`上下文占用 ${meterStats.pct.toFixed(0)}%`"
              class="h-1.5 min-w-12 flex-1 overflow-hidden rounded-full bg-border"
            >
              <div
                :class="meterStats.barClass"
                :style="{ width: `${meterStats.barWidth}%` }"
                class="h-full rounded-full transition-all duration-200"
              ></div>
            </div>
            <span
              class="shrink-0 font-mono text-[11px] whitespace-nowrap text-muted-foreground"
            >
              上下文 {{ formatTok(meterStats.used) }} /
              {{ formatTok(meterStats.win) }} ({{ meterStats.pct.toFixed(0) }}%)
              <template v-if="meterStats.compactedCount > 0">
                · 已压缩{{ meterStats.compactedCount }}次
              </template>
            </span>
          </div>
        </Tooltip>

        <Tooltip title="手动压缩早期对话上下文并保留近期回合">
          <Button
            size="small"
            :loading="isActiveSessionCompacting"
            :disabled="
              !activeSessionKey ||
              isActiveSessionBusy ||
              loadingSessionView
            "
            @click="handleCompactSession"
          >
            {{ isActiveSessionCompacting ? '压缩中...' : '压缩' }}
          </Button>
        </Tooltip>

        <Tooltip :title="ctxExpanded ? '收起上下文选项' : '展开默认项目与选项'">
          <Button
            size="small"
            type="text"
            :aria-label="ctxExpanded ? '收起上下文选项' : '展开默认项目与选项'"
            :aria-expanded="ctxExpanded"
            class="shrink-0 !px-1.5 text-[11px] text-muted-foreground"
            @click="toggleCtxExpanded"
          >
            {{ ctxExpanded ? '▴' : '▾' }}
          </Button>
        </Tooltip>
      </div>

      <div v-if="ctxExpanded" class="mt-2 space-y-1.5 border-t border-border/60 pt-2">
        <div class="flex items-center gap-2">
          <span class="shrink-0 text-[11px] text-muted-foreground">
            默认项目
          </span>
          <Select
            v-model:value="selectedProjectId"
            :options="projectOptions"
            allow-clear
            placeholder="未绑定默认项目"
            size="small"
            class="min-w-0 flex-1"
          />
        </div>

        <div
          v-if="isDev"
          class="flex flex-wrap items-center justify-between gap-1 text-[11px]"
        >
          <div class="flex items-center gap-1">
            <Button
              size="small"
              :disabled="isActiveSessionBusy || loadingSessionView"
              @click="handleSend('0')"
            >
              菜单
            </Button>
            <Button
              size="small"
              type="dashed"
              @click="showDevTools = !showDevTools"
            >
              {{ showDevTools ? '收起开发测试' : '开发测试' }}
            </Button>
          </div>
          <span class="text-muted-foreground">
            工具：erp_schema / query / write
          </span>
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
              :disabled="isActiveSessionBusy || loadingSessionView"
              @click="handlePresetVoucherTest(preset)"
            >
              {{ preset.buttonLabel }}
            </Button>
          </Tooltip>
          <Popover placement="bottomRight" trigger="click">
            <template #content>
              <div class="flex flex-col gap-1">
                <Button
                  size="small"
                  :disabled="isActiveSessionBusy || loadingSessionView"
                  @click="handleSend('1')"
                >
                  1.查记忆
                </Button>
                <Button
                  size="small"
                  :disabled="isActiveSessionBusy || loadingSessionView"
                  @click="handleSend('2')"
                >
                  2.打卡候选人
                </Button>
                <Button
                  size="small"
                  :disabled="isActiveSessionBusy || loadingSessionView"
                  @click="handleSend('12')"
                >
                  12.操作手册
                </Button>
                <Button
                  size="small"
                  danger
                  :disabled="isActiveSessionBusy || loadingSessionView"
                  @click="handleSend('8')"
                >
                  8.财务红线拦截(403)
                </Button>
              </div>
            </template>
            <Button size="small">更多指令</Button>
          </Popover>
        </div>
      </div>

      <Alert
        v-if="!loadingStatus && statusInfo && !statusInfo.modelReady"
        banner
        show-icon
        type="warning"
        message="当前没有启用的默认模型，请点击右上角状态胶囊前往配置。"
        class="mt-1.5 rounded text-xs"
      />
    </div>

    <!-- 当前页上下文状态条（默认开启附带） -->
    <div
      class="flex shrink-0 items-center justify-between gap-2 border-b border-border bg-muted/40 px-2.5 py-1 text-xs text-muted-foreground"
    >
      <Tooltip :title="contextSummaryText">
        <span class="min-w-0 flex-1 truncate">
          当前上下文：{{ contextSummaryText }}
        </span>
      </Tooltip>
      <Checkbox
        v-model:checked="includePageContext"
        class="shrink-0 !text-xs text-muted-foreground"
      >
        附带当前页上下文
      </Checkbox>
    </div>

    <!-- 消息记录区 -->
    <div
      ref="messageListRef"
      class="flex-1 space-y-2.5 overflow-y-auto bg-muted/10 p-3"
      @click="handleMessageListClick"
    >
      <Empty
        v-if="chatMessages.length === 0 && !summaryCardConfig"
        :image="Empty.PRESENTED_IMAGE_SIMPLE"
        description="你好，我是 ERP 业务助手，可在下方输入业务指令或上传凭证图片开始对话。"
        class="my-12"
      />

      <!-- 若尚未对齐到具体消息之后（如首次自动压缩或摘要置顶），展示于流顶部 -->
      <details
        v-if="summaryCardConfig && summaryCardConfig.insertAfterIndex === -1"
        class="ai-compact-card"
      >
        <summary>
          📦 已压缩早期对话上下文（第 {{ summaryCardConfig.compactedCount }} 次
          · {{ summaryCardConfig.summaryText.length }} 字 · 点击查看摘要）
        </summary>
        <div class="ai-compact-body">{{ summaryCardConfig.summaryText }}</div>
      </details>

      <template v-for="(msg, msgIdx) in chatMessages" :key="msg.id">
        <div
          :class="[
            msg.role === 'user'
              ? 'flex flex-col items-end'
              : 'flex flex-col items-start',
            isArchivedMessage(msg) ? 'opacity-75' : '',
          ]"
        >
          <div
            :class="
              msg.role === 'user'
                ? 'max-w-[90%] rounded-lg rounded-br-sm bg-primary px-3 py-2 text-xs leading-relaxed text-primary-foreground'
                : 'w-full rounded-lg border border-border bg-card px-3 py-2 text-xs text-foreground shadow-2xs'
            "
          >
            <!-- 思考过程与工具调用步骤条（置于正式回复结论之前，符合执行时间线） -->
            <div
              v-if="
                msg.role === 'assistant' &&
                (msg.thinkingText || msg.toolTraces?.length)
              "
              :class="[
                'space-y-1.5',
                msg.text || msg.streaming ? 'mb-2' : '',
              ]"
            >
              <details v-if="msg.thinkingText" class="ai-step">
                <summary class="ai-step-head">
                  <span class="ai-step-dot bg-amber-500"></span>
                  <span
                    class="shrink-0 whitespace-nowrap font-medium text-foreground"
                  >
                    思考过程
                  </span>
                  <span class="ai-step-preview">
                    {{ msg.thinkingText.replace(/\s+/g, ' ').trim() }}
                  </span>
                  <span
                    class="shrink-0 whitespace-nowrap font-mono text-[10px] text-muted-foreground"
                  >
                    {{ msg.thinkingText.length }} 字
                  </span>
                </summary>
                <div
                  class="ai-step-body whitespace-pre-wrap break-words font-mono text-[11px] leading-relaxed text-muted-foreground"
                >
                  {{ msg.thinkingText }}
                </div>
              </details>

              <details
                v-for="(trace, idx) in msg.toolTraces || []"
                :key="`${msg.id}-t-${idx}`"
                class="ai-step"
              >
                <summary class="ai-step-head">
                  <span
                    :class="
                      trace.status === 'RUNNING'
                        ? 'animate-ping bg-primary'
                        : trace.status === 'ERROR' ||
                            trace.status === 'FORBIDDEN'
                          ? 'bg-red-500'
                          : trace.status === 'NEED_CONFIRM'
                            ? 'bg-amber-500'
                            : 'bg-emerald-500'
                    "
                    class="ai-step-dot"
                  ></span>
                  <code
                    class="shrink-0 whitespace-nowrap font-mono text-[11px] font-semibold"
                  >
                    {{ trace.toolName }}
                  </code>
                  <Tag
                    :color="getTraceStatusColor(trace.status)"
                    class="m-0 shrink-0 text-[10px]"
                  >
                    {{ trace.status }}
                  </Tag>
                  <button
                    v-if="getTraceDocTarget(trace)"
                    type="button"
                    class="inline-flex shrink-0 cursor-pointer items-center gap-1 rounded-full border border-primary/30 bg-primary/5 px-1.5 py-0.5 text-[10px] font-medium text-primary transition-colors hover:bg-primary/10"
                    :title="`前往${getTraceDocTarget(trace)?.label}`"
                    @click.stop="handleNavigateTrace(trace)"
                  >
                    <span>{{ getTraceDocTarget(trace)?.label }}</span>
                    <span v-if="getTraceDocRef(trace)" class="font-mono">
                      {{ getTraceDocRef(trace) }}
                    </span>
                    <span aria-hidden="true">→</span>
                  </button>
                  <Tag
                    v-else-if="trace.bizNo"
                    color="blue"
                    class="m-0 shrink-0 text-[10px]"
                  >
                    {{ trace.bizNo }}
                  </Tag>
                  <span class="ai-step-preview">
                    {{ trace.summary || '' }}
                  </span>
                  <span
                    v-if="trace.durationMs"
                    class="shrink-0 whitespace-nowrap font-mono text-[10px] text-muted-foreground"
                  >
                    {{ trace.durationMs }}ms
                  </span>
                </summary>
                <div class="ai-step-body space-y-1.5">
                  <div
                    v-if="trace.summary"
                    class="text-[11px] text-foreground"
                  >
                    {{ trace.summary }}
                  </div>
                  <div
                    v-if="trace.warnings?.length"
                    class="space-y-0.5 text-[11px] text-amber-600"
                  >
                    <div v-for="(w, wIdx) in trace.warnings" :key="wIdx">
                      ⚠ {{ w }}
                    </div>
                  </div>
                  <div v-if="getTraceDocTarget(trace)">
                    <Button
                      size="small"
                      type="link"
                      class="!h-auto !p-0 text-[11px]"
                      @click="handleNavigateTrace(trace)"
                    >
                      前往{{ getTraceDocTarget(trace)?.label }}
                      <template v-if="getTraceDocRef(trace)">
                        {{ getTraceDocRef(trace) }}
                      </template>
                      →
                    </Button>
                  </div>
                  <pre
                    v-if="trace.status !== 'RUNNING'"
                    class="m-0 max-h-40 overflow-auto rounded bg-muted p-1.5 font-mono text-[10px] leading-snug"
                  >args: {{ formatTraceJson(trace.argumentsJson) }}
result: {{ formatTraceJson(trace.rawResult) }}</pre>
                </div>
              </details>
            </div>

            <!-- 用户纯文本 / 助手安全 Markdown 正文结论 -->
            <div
              v-if="msg.role === 'user'"
              class="whitespace-pre-wrap break-words leading-relaxed"
            >
              {{ msg.text }}
            </div>
            <div v-else class="ai-md break-words">
              <div
                v-if="msg.text"
                v-dompurify-html="renderAssistantMarkdown(msg.text)"
              ></div>
              <span
                v-if="msg.streaming"
                class="ml-1 inline-block h-3 w-1.5 animate-pulse bg-primary align-middle"
              ></span>
            </div>

            <!-- 上传图片附件缩略图 -->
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

            <div v-if="msg.pendingConfirmAction" class="mt-2">
              <Button
                size="small"
                type="primary"
                :disabled="isActiveSessionBusy || loadingSessionView"
                @click="handleSend(msg.pendingConfirmAction.replyText)"
              >
                {{ msg.pendingConfirmAction.label }}
              </Button>
            </div>
          </div>
        </div>

        <!-- 在已压缩分界处渲染摘要卡片 -->
        <details
          v-if="
            summaryCardConfig && summaryCardConfig.insertAfterIndex === msgIdx
          "
          class="ai-compact-card"
        >
          <summary>
            📦 已压缩早期对话上下文（第
            {{ summaryCardConfig.compactedCount }} 次 ·
            {{ summaryCardConfig.summaryText.length }} 字 · 点击查看摘要）
          </summary>
          <div class="ai-compact-body">{{ summaryCardConfig.summaryText }}</div>
        </details>
      </template>
    </div>

    <!-- 底部输入与传图区 -->
    <div class="shrink-0 border-t border-border p-2.5">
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
            :aria-label="`移除图片 ${item.file.name}`"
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

      <div
        v-if="quickPrompts.length > 0"
        class="mb-1.5 flex flex-wrap items-center gap-1"
      >
        <button
          v-for="item in quickPrompts"
          :key="item.label"
          type="button"
          :disabled="
            isActiveSessionBusy ||
            loadingSessionView ||
            (!item.needsImage && !statusInfo?.modelReady)
          "
          class="inline-flex cursor-pointer items-center gap-1 rounded-full border border-border bg-muted/40 px-2 py-0.5 text-[11px] text-foreground transition-colors hover:border-primary hover:bg-primary/5 hover:text-primary disabled:cursor-not-allowed disabled:opacity-50"
          @click="handleQuickPromptClick(item)"
        >
          <span>{{ item.label }}</span>
        </button>
      </div>

      <div
        v-if="imageUploadHint"
        class="mb-1.5 flex items-center justify-between gap-2 rounded border border-primary/20 bg-primary/5 px-2 py-1 text-[11px] text-primary"
      >
        <span>{{ imageUploadHint }}</span>
        <button
          type="button"
          aria-label="关闭图片提示"
          class="cursor-pointer text-primary/70 hover:text-primary"
          @click="imageUploadHint = ''"
        >
          ×
        </button>
      </div>

      <Input.TextArea
        ref="textInputRef"
        v-model:value="inputText"
        :auto-size="{ minRows: 2, maxRows: 4 }"
        :placeholder="inputPlaceholder"
        @keydown="handleTextareaKeydown"
        @paste="handlePaste"
      />

      <div class="mt-2 flex items-center justify-between gap-2">
        <span class="text-[11px] text-muted-foreground">
          支持：PNG/JPG/WEBP（≤10MB）
        </span>
        <div class="flex items-center gap-1.5">
          <Button
            size="small"
            :disabled="isActiveSessionBusy || loadingSessionView"
            @click="triggerFilePick"
          >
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
          <Button
            v-else
            size="small"
            type="primary"
            :disabled="isActiveSessionBusy || loadingSessionView"
            @click="handleSend()"
          >
            发送
          </Button>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.ai-compact-card {
  overflow: hidden;
  border: 1px dashed hsl(var(--primary) / 40%);
  border-radius: 6px;
  background: hsl(var(--primary) / 4%);
}

.ai-compact-card > summary {
  padding: 6px 10px;
  font-size: 11.5px;
  font-weight: 500;
  color: hsl(var(--primary));
  cursor: pointer;
  user-select: none;
  list-style: none;
}

.ai-compact-card > summary::-webkit-details-marker {
  display: none;
}

.ai-compact-body {
  max-height: 220px;
  padding: 8px 10px;
  overflow-y: auto;
  font-size: 11.5px;
  line-height: 1.55;
  color: hsl(var(--muted-foreground));
  white-space: pre-wrap;
  background: hsl(var(--card));
  border-top: 1px dashed hsl(var(--primary) / 25%);
}

.ai-step {
  overflow: hidden;
  border: 1px solid hsl(var(--border));
  border-radius: 6px;
  background: hsl(var(--muted) / 25%);
}

.ai-step-head {
  display: flex;
  gap: 6px;
  align-items: center;
  min-width: 0;
  height: 28px;
  padding: 0 8px;
  font-size: 11.5px;
  cursor: pointer;
  user-select: none;
  list-style: none;
}

.ai-step-head::-webkit-details-marker {
  display: none;
}

.ai-step-head:hover {
  background: hsl(var(--muted) / 50%);
}

.ai-step-dot {
  flex: 0 0 auto;
  width: 6px;
  height: 6px;
  border-radius: 9999px;
}

.ai-step-preview {
  flex: 1 1 auto;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  font-size: 11px;
  color: hsl(var(--muted-foreground));
  white-space: nowrap;
}

.ai-step-body {
  max-height: 220px;
  padding: 7px 9px;
  overflow-y: auto;
  background: hsl(var(--card));
  border-top: 1px solid hsl(var(--border));
}

.ai-md :deep(p) {
  margin: 0 0 6px;
  line-height: 1.6;
}

.ai-md :deep(p:last-child) {
  margin-bottom: 0;
}

.ai-md :deep(h1),
.ai-md :deep(h2),
.ai-md :deep(h3),
.ai-md :deep(h4) {
  margin: 8px 0 4px;
  font-size: 13px;
  font-weight: 600;
  line-height: 1.45;
}

.ai-md :deep(ul),
.ai-md :deep(ol) {
  padding-left: 18px;
  margin: 4px 0 6px;
}

.ai-md :deep(ul) {
  list-style-type: disc;
}

.ai-md :deep(ol) {
  list-style-type: decimal;
}

.ai-md :deep(li) {
  margin: 2px 0;
  line-height: 1.55;
}

.ai-md :deep(blockquote) {
  padding: 2px 8px;
  margin: 4px 0 6px;
  color: hsl(var(--muted-foreground));
  border-left: 2px solid hsl(var(--border));
}

.ai-md :deep(code) {
  padding: 1px 4px;
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 11px;
  background: hsl(var(--muted) / 60%);
  border-radius: 3px;
}

.ai-md :deep(table) {
  display: block;
  width: 100%;
  margin: 6px 0;
  overflow-x: auto;
  font-size: 11.5px;
  border-collapse: collapse;
}

.ai-md :deep(th),
.ai-md :deep(td) {
  padding: 4px 7px;
  text-align: left;
  border: 1px solid hsl(var(--border));
}

.ai-md :deep(th) {
  font-weight: 600;
  background: hsl(var(--muted) / 40%);
}

.ai-md :deep(.ai-code-wrap) {
  margin: 6px 0;
  overflow: hidden;
  border: 1px solid hsl(var(--border));
  border-radius: 6px;
  background: hsl(var(--muted) / 30%);
}

.ai-md :deep(.ai-code-head) {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 3px 8px;
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 10.5px;
  color: hsl(var(--muted-foreground));
  background: hsl(var(--muted) / 50%);
  border-bottom: 1px solid hsl(var(--border));
}

.ai-md :deep(.ai-code-copy-btn) {
  padding: 1px 6px;
  font-size: 10.5px;
  color: hsl(var(--foreground));
  cursor: pointer;
  background: hsl(var(--card));
  border: 1px solid hsl(var(--border));
  border-radius: 4px;
}

.ai-md :deep(.ai-code-copy-btn:hover) {
  color: hsl(var(--primary));
  border-color: hsl(var(--primary));
}

.ai-md :deep(.ai-code-wrap pre) {
  max-height: 220px;
  padding: 8px;
  margin: 0;
  overflow: auto;
}

.ai-md :deep(.ai-code-wrap pre code) {
  padding: 0;
  background: transparent;
}
</style>
