<script lang="ts" setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';

import { useAccess } from '@vben/access';

import { Tooltip } from 'ant-design-vue';

import AiAssistantPanel from './ai-assistant-panel.vue';

defineOptions({ name: 'AiAssistantDock' });

const STORAGE_OPEN_KEY = 'erp_ai_dock_open';
const STORAGE_WIDTH_KEY = 'erp_ai_dock_width';
const DEFAULT_WIDTH = 420;
const MIN_WIDTH = 320;

const { hasAccessByCodes } = useAccess();
const canUseAgent = computed(
  () =>
    hasAccessByCodes(['erp:ai-agent:chat']) ||
    hasAccessByCodes(['erp:ai-model:test']) ||
    hasAccessByCodes(['erp:ai-model:query']),
);

function readInitialOpen(): boolean {
  try {
    const saved = localStorage.getItem(STORAGE_OPEN_KEY);
    if (saved === '1' || saved === 'true') {
      return true;
    }
    if (saved === '0' || saved === 'false') {
      return false;
    }
  } catch {
    // 忽略本地存储读取异常
  }
  return typeof window === 'undefined' ? true : window.innerWidth >= 1024;
}

function readInitialWidth(): number {
  try {
    const raw = Number(localStorage.getItem(STORAGE_WIDTH_KEY));
    if (Number.isFinite(raw) && raw > 0) {
      return Math.round(raw);
    }
  } catch {
    // 忽略本地存储读取异常
  }
  return DEFAULT_WIDTH;
}

const open = ref<boolean>(readInitialOpen());
const hasOpened = ref<boolean>(open.value);
const storedWidth = ref<number>(readInitialWidth());
const workspaceWidth = ref<number>(
  typeof window === 'undefined' ? 1280 : window.innerWidth,
);
const isDragging = ref(false);

const rootRef = ref<HTMLElement>();
const panelRef = ref<InstanceType<typeof AiAssistantPanel>>();

let resizeObserver: null | ResizeObserver = null;
let dragStartX = 0;
let dragStartWidth = DEFAULT_WIDTH;

const maxWidth = computed(() =>
  Math.max(0, Math.floor(workspaceWidth.value * 0.5)),
);
const effectiveMinWidth = computed(() => Math.min(MIN_WIDTH, maxWidth.value));
const clampedWidth = computed(() => {
  const max = maxWidth.value;
  const min = effectiveMinWidth.value;
  if (max <= 0) {
    return DEFAULT_WIDTH;
  }
  return Math.min(max, Math.max(min, storedWidth.value));
});

function persistOpen(val: boolean) {
  try {
    localStorage.setItem(STORAGE_OPEN_KEY, val ? '1' : '0');
  } catch {
    // 忽略存储异常
  }
}

function persistWidth(val: number) {
  try {
    localStorage.setItem(STORAGE_WIDTH_KEY, String(Math.round(val)));
  } catch {
    // 忽略存储异常
  }
}

function setOpen(val: boolean) {
  open.value = val;
}

watch(
  open,
  (val) => {
    persistOpen(val);
    if (val) {
      hasOpened.value = true;
      void panelRef.value?.refreshStatus();
    }
  },
  { flush: 'post' },
);

function updateWorkspaceWidth() {
  const workspaceEl =
    (rootRef.value?.closest(
      '[data-layout-region="content-workspace"]',
    ) as HTMLElement | null) ?? rootRef.value?.parentElement;
  if (workspaceEl && workspaceEl.clientWidth > 0) {
    workspaceWidth.value = workspaceEl.clientWidth;
  } else if (typeof window !== 'undefined') {
    workspaceWidth.value = window.innerWidth;
  }
}

function stopDragging() {
  if (!isDragging.value) {
    return;
  }
  isDragging.value = false;
  if (typeof window !== 'undefined') {
    window.removeEventListener('pointermove', onPointerMove);
    window.removeEventListener('pointerup', stopDragging);
    window.removeEventListener('pointercancel', stopDragging);
  }
  if (typeof document !== 'undefined') {
    document.body.style.userSelect = '';
    document.body.style.cursor = '';
  }
  persistWidth(clampedWidth.value);
}

function onPointerMove(event: PointerEvent) {
  if (!isDragging.value) {
    return;
  }
  const delta = dragStartX - event.clientX;
  const next = Math.round(dragStartWidth + delta);
  const clamped = Math.min(
    maxWidth.value,
    Math.max(effectiveMinWidth.value, next),
  );
  storedWidth.value = clamped;
}

function handleDragStart(event: PointerEvent) {
  if (event.button !== 0) {
    return;
  }
  event.preventDefault();
  updateWorkspaceWidth();
  dragStartX = event.clientX;
  dragStartWidth = clampedWidth.value;
  isDragging.value = true;
  if (typeof document !== 'undefined') {
    document.body.style.userSelect = 'none';
    document.body.style.cursor = 'col-resize';
  }
  if (typeof window !== 'undefined') {
    window.addEventListener('pointermove', onPointerMove);
    window.addEventListener('pointerup', stopDragging);
    window.addEventListener('pointercancel', stopDragging);
  }
}

function handleResetWidth() {
  updateWorkspaceWidth();
  const next = Math.min(
    maxWidth.value,
    Math.max(effectiveMinWidth.value, DEFAULT_WIDTH),
  );
  storedWidth.value = next;
  persistWidth(next);
}

onMounted(() => {
  updateWorkspaceWidth();
  const workspaceEl =
    (rootRef.value?.closest(
      '[data-layout-region="content-workspace"]',
    ) as HTMLElement | null) ?? rootRef.value?.parentElement;
  if (workspaceEl && typeof ResizeObserver !== 'undefined') {
    resizeObserver = new ResizeObserver((entries) => {
      for (const entry of entries) {
        if (entry.contentRect.width > 0) {
          workspaceWidth.value = Math.round(entry.contentRect.width);
        }
      }
    });
    resizeObserver.observe(workspaceEl);
  } else if (typeof window !== 'undefined') {
    window.addEventListener('resize', updateWorkspaceWidth);
  }
});

onBeforeUnmount(() => {
  stopDragging();
  resizeObserver?.disconnect();
  resizeObserver = null;
  if (typeof window !== 'undefined') {
    window.removeEventListener('resize', updateWorkspaceWidth);
  }
});
</script>

<template>
  <div v-if="canUseAgent" ref="rootRef" class="contents">
    <aside
      v-show="open"
      data-layout-region="ai-assistant-dock"
      :style="{ width: `${clampedWidth}px` }"
      class="relative flex h-full min-h-0 shrink-0 flex-col border-l border-border bg-card shadow-xs"
    >
      <div
        role="separator"
        aria-orientation="vertical"
        aria-label="调整 AI 助手区域宽度"
        title="左右拖拽调整宽度（最大占内容区一半），双击恢复默认宽度"
        class="group absolute top-0 bottom-0 left-0 z-20 w-1.5 -translate-x-1/2 cursor-col-resize touch-none select-none"
        @pointerdown="handleDragStart"
        @dblclick="handleResetWidth"
      >
        <div
          :class="
            isDragging
              ? 'w-0.5 bg-primary'
              : 'w-px bg-transparent group-hover:w-0.5 group-hover:bg-primary/60'
          "
          class="mx-auto h-full transition-colors"
        ></div>
      </div>

      <AiAssistantPanel
        v-if="hasOpened"
        ref="panelRef"
        show-close
        close-label="收起"
        :close-on-navigate="false"
        @close="setOpen(false)"
      />
    </aside>

    <Tooltip v-if="!open" placement="left" title="展开 ERP AI 对话助手">
      <button
        type="button"
        data-layout-region="ai-assistant-rail"
        aria-label="展开 ERP AI 对话助手"
        class="flex h-full w-9 shrink-0 cursor-pointer flex-col items-center justify-center gap-2 border-l border-border bg-card/95 px-1 text-muted-foreground transition-colors select-none hover:bg-muted/60 hover:text-foreground"
        @click="setOpen(true)"
      >
        <span class="text-sm leading-none font-semibold">«</span>
        <span
          class="text-xs font-medium tracking-widest [writing-mode:vertical-rl]"
        >
          AI 助手
        </span>
      </button>
    </Tooltip>
  </div>
</template>
