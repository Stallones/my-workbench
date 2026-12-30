<script lang="ts" setup>
import type { ComponentPublicInstance } from 'vue';

import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue';

import { Alert, Spin } from 'ant-design-vue';

import {
  getContractPreviewMeta,
  getContractPreviewPage,
} from '#/api/erp/construction/project';

defineOptions({ name: 'ContractFilePreview' });

const props = defineProps<{ contractId?: number; url?: string }>();

interface PreviewPageState {
  objectUrl: string;
  status: 'error' | 'idle' | 'loaded' | 'loading';
}

const metaLoading = ref(false);
const metaFailed = ref(false);
const pageCount = ref(0);
const pages = ref<PreviewPageState[]>([]);
const scrollContainer = ref<HTMLElement>();
const normalizedUrl = computed(() => normalizeFileUrl(props.url ?? ''));

const pageElements = new Map<number, HTMLElement>();
let observer: IntersectionObserver | undefined;
let requestSeq = 0;

/**
 * 后端返回的附件地址可能带 http://127.0.0.1:48080 主机。
 * 转成同源相对路径，走前端开发代理，避免错误端口或域名。
 */
function normalizeFileUrl(url: string) {
  if (!url) {
    return '';
  }
  if (url.startsWith('/')) {
    return url;
  }
  try {
    const parsed = new URL(url, window.location.href);
    if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
      return url;
    }
    if (parsed.origin === window.location.origin) {
      return `${parsed.pathname}${parsed.search}${parsed.hash}`;
    }
    const loopbackHosts = new Set(['127.0.0.1', '::1', '[::1]', 'localhost']);
    const isAdminApi =
      parsed.pathname === '/admin-api' ||
      parsed.pathname.startsWith('/admin-api/');
    if (loopbackHosts.has(parsed.hostname) && isAdminApi) {
      return `${parsed.pathname}${parsed.search}${parsed.hash}`;
    }
    return parsed.href;
  } catch {
    return url;
  }
}

function openOriginal() {
  if (normalizedUrl.value) {
    window.open(normalizedUrl.value, '_blank', 'noopener,noreferrer');
  }
}

function releasePageUrls() {
  for (const page of pages.value) {
    if (page.objectUrl) {
      URL.revokeObjectURL(page.objectUrl);
    }
  }
}

function clearPages() {
  observer?.disconnect();
  observer = undefined;
  pageElements.clear();
  releasePageUrls();
  pages.value = [];
  pageCount.value = 0;
}

async function loadMeta() {
  const currentSeq = ++requestSeq;
  clearPages();
  metaFailed.value = false;
  metaLoading.value = true;
  if (props.contractId === undefined) {
    metaLoading.value = false;
    return;
  }
  try {
    const count = await getContractPreviewMeta(props.contractId);
    if (currentSeq !== requestSeq) {
      return;
    }
    pageCount.value = Math.max(0, Number(count) || 0);
    pages.value = Array.from(
      { length: pageCount.value },
      (): PreviewPageState => ({ objectUrl: '', status: 'idle' }),
    );
    // 先让分页容器渲染出来，再以它为 root 建立懒加载观察器
    metaLoading.value = false;
    await nextTick();
    if (currentSeq !== requestSeq) {
      return;
    }
    setupObserver();
  } catch {
    if (currentSeq !== requestSeq) {
      return;
    }
    metaFailed.value = true;
    metaLoading.value = false;
  }
}

function setupObserver() {
  observer?.disconnect();
  observer = undefined;
  const root = scrollContainer.value;
  if (!root || pages.value.length === 0) {
    return;
  }
  // 极老浏览器不支持 IntersectionObserver 时退化为直接加载，避免白屏
  if (typeof IntersectionObserver === 'undefined') {
    pages.value.forEach((_, index) => {
      void loadPage(index);
    });
    return;
  }
  observer = new IntersectionObserver(
    (entries) => {
      for (const entry of entries) {
        if (!entry.isIntersecting) {
          continue;
        }
        const index = Number((entry.target as HTMLElement).dataset.pageIndex);
        if (!Number.isInteger(index)) {
          continue;
        }
        observer?.unobserve(entry.target);
        void loadPage(index);
      }
    },
    { root, rootMargin: '240px 0px', threshold: 0.01 },
  );
  for (const [index, element] of pageElements) {
    if (pages.value[index]?.status === 'idle') {
      observer.observe(element);
    }
  }
}

function setPageEl(
  index: number,
  element: ComponentPublicInstance | Element | null,
) {
  if (element instanceof HTMLElement) {
    pageElements.set(index, element);
  } else {
    pageElements.delete(index);
  }
}

async function isPngBlob(blob: Blob) {
  if (blob.type.toLowerCase().includes('image/png')) {
    return true;
  }
  if (blob.size < 4) {
    return false;
  }
  const header = new Uint8Array(await blob.slice(0, 4).arrayBuffer());
  return (
    header[0] === 137 &&
    header[1] === 80 &&
    header[2] === 78 &&
    header[3] === 71
  );
}

async function loadPage(index: number) {
  const page = pages.value[index];
  const contractId = props.contractId;
  if (
    !page ||
    contractId === undefined ||
    page.status === 'loading' ||
    page.status === 'loaded'
  ) {
    return;
  }
  const currentSeq = requestSeq;
  page.status = 'loading';
  try {
    const blob = await getContractPreviewPage(contractId, index + 1);
    if (currentSeq !== requestSeq) {
      return;
    }
    if (!(await isPngBlob(blob))) {
      throw new Error('预览接口返回的不是 PNG 图片');
    }
    if (currentSeq !== requestSeq) {
      return;
    }
    page.objectUrl = URL.createObjectURL(blob);
    page.status = 'loaded';
  } catch {
    if (currentSeq !== requestSeq) {
      return;
    }
    page.status = 'error';
  }
}

function retryPage(index: number) {
  const page = pages.value[index];
  if (!page) {
    return;
  }
  if (page.objectUrl) {
    URL.revokeObjectURL(page.objectUrl);
    page.objectUrl = '';
  }
  page.status = 'idle';
  void loadPage(index);
}

function handleImageError(index: number) {
  const page = pages.value[index];
  if (!page) {
    return;
  }
  if (page.objectUrl) {
    URL.revokeObjectURL(page.objectUrl);
    page.objectUrl = '';
  }
  page.status = 'error';
}

watch([() => props.contractId, () => props.url], () => void loadMeta(), {
  immediate: true,
});

onBeforeUnmount(() => {
  requestSeq += 1;
  clearPages();
});
</script>

<template>
  <div class="min-h-[240px]">
    <div
      v-if="metaLoading"
      class="flex min-h-[240px] items-center justify-center rounded border border-solid border-border bg-accent"
    >
      <Spin tip="合同附件加载中..." />
    </div>
    <Alert
      v-else-if="metaFailed"
      :closable="false"
      message="合同附件预览加载失败"
      show-icon
      type="error"
    >
      <template #description>
        <div class="flex items-center gap-4">
          <a v-if="normalizedUrl" @click="openOriginal">打开原件</a>
          <a @click="loadMeta">重新加载</a>
        </div>
      </template>
    </Alert>
    <template v-else>
      <div v-if="normalizedUrl" class="mb-2 flex justify-end">
        <a @click="openOriginal">打开原件</a>
      </div>
      <div
        v-if="pageCount > 0"
        ref="scrollContainer"
        class="max-h-[70vh] overflow-y-auto rounded border border-solid border-border bg-accent p-3"
      >
        <div v-for="(page, index) in pages" :key="index" class="mb-4">
          <div
            class="mb-2 flex items-center justify-between text-sm text-muted-foreground"
          >
            <span>第 {{ index + 1 }} 页 / 共 {{ pageCount }} 页</span>
          </div>
          <div
            :ref="(el) => setPageEl(index, el)"
            :data-page-index="index"
            class="min-h-[360px]"
          >
            <img
              v-if="page.status === 'loaded' && page.objectUrl"
              :src="page.objectUrl"
              :alt="`第 ${index + 1} 页`"
              class="block w-full rounded border border-solid border-border bg-background"
              @error="handleImageError(index)"
            />
            <div
              v-else-if="page.status === 'error'"
              class="flex min-h-[360px] flex-col items-center justify-center gap-3 rounded border border-dashed border-border bg-background text-sm text-muted-foreground"
            >
              <span>第 {{ index + 1 }} 页加载失败</span>
              <a @click="retryPage(index)">重新加载</a>
            </div>
            <div
              v-else
              class="flex min-h-[360px] flex-col items-center justify-center gap-3 rounded border border-dashed border-border bg-background text-sm text-muted-foreground"
            >
              <Spin :spinning="page.status === 'loading'" />
              <span>
                {{ page.status === 'loading' ? '加载中...' : '等待加载...' }}
              </span>
            </div>
          </div>
        </div>
      </div>
      <Alert
        v-else
        :closable="false"
        message="该合同未上传合同附件"
        show-icon
        type="info"
      />
      <div v-if="normalizedUrl" class="mt-3 flex justify-end">
        <a @click="openOriginal">打开原件</a>
      </div>
    </template>
  </div>
</template>
