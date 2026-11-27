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

interface VoucherPreset {
  accentColor: string;
  buttonLabel: string;
  fileName: string;
  lines: string[];
  prompt: string;
  tip: string;
  title: string;
}

defineProps<{
  showClose?: boolean;
}>();

const emit = defineEmits<{
  close: [];
}>();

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
    tip: '自动生成 checkin_daily.png 并提交今日打卡记工单（严禁识图）',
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
      '合计：¥1850.00（两阶段确认入库）',
    ],
    prompt: '录入送货单并准备采购入库',
    tip: '自动生成 purchase_ok.png 建采购单+待入库单，支持一键确认入库',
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

const FAULT_PRESETS: VoucherPreset[] = [
  {
    buttonLabel: '金额不符拦截',
    fileName: 'reimburse_mismatch.png',
    title: '报销截图交叉校验测试',
    lines: [
      '口述金额：¥500.00',
      '截图识别：¥328.50',
      '预期：NEED_CONFIRM 拦截二次确认',
    ],
    prompt: '登记报销：张伟 500元 工作餐',
    tip: '口述 500 vs 截图 328.50，验证 NEED_CONFIRM 拦截',
    accentColor: '#fa8c16',
  },
  {
    buttonLabel: '采购偏差拦截',
    fileName: 'purchase_diff.png',
    title: '送货单金额偏差拦截测试',
    lines: [
      '行1小计虚报：1200 != 1250',
      '宣称总额：2000 != 1850',
      '预期：BigDecimal VALIDATION_ERROR 拒绝建单',
    ],
    prompt: '录入送货单并准备采购入库',
    tip: '触发服务端 BigDecimal 算术拦截，拒绝入库',
    accentColor: '#f5222d',
  },
];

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
  const raw =
    needConfirm.rawResult && typeof needConfirm.rawResult === 'object'
      ? (needConfirm.rawResult as Record<string, any>)
      : {};
  const token =
    (typeof raw.confirmToken === 'string' && raw.confirmToken) ||
    (typeof raw.data?.batchToken === 'string' && raw.data.batchToken) ||
    '';

  if (needConfirm.toolName === 'erp_prepare_purchase_and_in') {
    return {
      label: '一键确认入库',
      replyText: token ? `确认入库 confirmToken=${token}` : '确认入库',
    };
  }
  if (needConfirm.toolName === 'erp_batch_preview') {
    return {
      label: '一键确认批量提交',
      replyText: token ? `确认提交 batchToken=${token}` : '确认提交',
    };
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

async function handleSend(overrideText?: string, overrideFiles?: File[]) {
  if (sending.value) {
    return;
  }
  if (!menuInfo.value?.modelReady) {
    message.warning('请先在「AI 管理 → 模型配置」中新增并启用默认模型');
    return;
  }

  const text = (overrideText ?? inputText.value).trim();
  const useOverrideFiles = Boolean(overrideFiles?.length);
  const filesToSend = useOverrideFiles
    ? (overrideFiles as File[])
    : pendingImages.value.map((item) => item.file);

  if (!text && filesToSend.length === 0) {
    message.warning('请输入测试指令或选择测试图片');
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
    text: text || `已上传 ${filesToSend.length} 张测试图片`,
    images: localUserImages.length > 0 ? localUserImages : undefined,
  });

  if (overrideText === undefined) {
    inputText.value = '';
  }
  if (!useOverrideFiles) {
    pendingImages.value = [];
  }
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

      <!-- 真实写入测试区 -->
      <div class="space-y-1">
        <div class="text-[11px] font-medium text-primary">
          写入链路测试（点击直接落库并写审计日志）
        </div>
        <div class="flex flex-wrap gap-1">
          <Tooltip title="写入项目记忆：老王 → 王强">
            <Button
              size="small"
              type="primary"
              ghost
              :disabled="sending"
              @click="handleSend('10')"
            >
              写记忆
            </Button>
          </Tooltip>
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
          <Tooltip title="写入机械台班草稿（挖掘机 0.5 天）">
            <Button
              size="small"
              type="primary"
              ghost
              :disabled="sending"
              @click="handleSend('11')"
            >
              机械台班
            </Button>
          </Tooltip>
          <Tooltip title="批量新建工人（预检 -> 一键确认提交）">
            <Button
              size="small"
              type="primary"
              ghost
              :disabled="sending"
              @click="handleSend('7')"
            >
              批量建工人
            </Button>
          </Tooltip>
          <Popover placement="bottomRight" trigger="click">
            <template #content>
              <div class="flex flex-col gap-1.5">
                <Button
                  v-for="fault in FAULT_PRESETS"
                  :key="fault.fileName"
                  size="small"
                  danger
                  ghost
                  :disabled="sending"
                  @click="handlePresetVoucherTest(fault)"
                >
                  {{ fault.buttonLabel }}
                </Button>
                <Button
                  size="small"
                  danger
                  ghost
                  :disabled="sending"
                  @click="handleSend('8')"
                >
                  8.财务红线越权(403)
                </Button>
              </div>
            </template>
            <Button size="small" danger ghost :disabled="sending">
              拦截测试
            </Button>
          </Popover>
        </div>
      </div>

      <!-- 只读查询测试区 -->
      <div class="space-y-1">
        <div class="text-[11px] font-medium text-muted-foreground">
          只读查询测试
        </div>
        <div class="flex flex-wrap gap-1">
          <Tooltip
            v-for="cmd in (menuInfo?.commands || []).filter(
              (c) => !['0', '7', '8'].includes(c.code),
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
      </div>

      <Alert
        v-if="!loadingMenu && menuInfo && !menuInfo.modelReady"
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
        description="点上方「写入链路测试」可一键生成凭证图并落库；也可发送数字 0~11 或自己上传固定名图片"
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
        placeholder="输入数字指令(0~11)或业务消息，支持粘贴/上传固定名称测试图（Enter 发送，Shift+Enter 换行）"
        @keydown="handleTextareaKeydown"
        @paste="handlePaste"
      />

      <div class="mt-2 flex items-center justify-between gap-2">
        <span class="text-[11px] text-muted-foreground">
          支持：打卡图 / 支付截图 / 采购清单图 / 现场签证图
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
