<script lang="ts" setup>
import type { ErpAiApi } from '#/api/erp/ai';

import { computed, ref } from 'vue';

import { useVbenDrawer } from '@vben/common-ui';
import { formatDateTime } from '@vben/utils';

import { Button, Empty, message, Popconfirm, Spin, Tag } from 'ant-design-vue';

import {
  getMemoryHistory,
  getMemoryHistoryContent,
  rollbackMemory,
} from '#/api/erp/ai';

const emit = defineEmits<{
  rollback: [content: ErpAiApi.MemoryContent];
}>();

const scope = ref('');
const scopeLabel = ref('');
const listLoading = ref(false);
const contentLoading = ref(false);
const rollingBack = ref(false);
const historyList = ref<ErpAiApi.MemoryHistoryItem[]>([]);
const selectedFile = ref('');
const previewContent = ref('');

const selectedSnapshot = computed(() =>
  historyList.value.find((item) => item.fileName === selectedFile.value),
);

function formatSize(bytes?: number): string {
  if (!bytes || bytes <= 0) {
    return '0 B';
  }
  if (bytes < 1024) {
    return `${bytes} B`;
  }
  return `${(bytes / 1024).toFixed(1)} KB`;
}

async function selectSnapshot(fileName: string) {
  if (!scope.value || !fileName) {
    return;
  }
  selectedFile.value = fileName;
  contentLoading.value = true;
  try {
    previewContent.value = await getMemoryHistoryContent(scope.value, fileName);
  } finally {
    contentLoading.value = false;
  }
}

async function loadHistory() {
  if (!scope.value) {
    return;
  }
  listLoading.value = true;
  try {
    const items = await getMemoryHistory(scope.value);
    historyList.value = items;
    if (items.length > 0 && items[0]?.fileName) {
      await selectSnapshot(items[0].fileName);
    } else {
      selectedFile.value = '';
      previewContent.value = '';
    }
  } finally {
    listLoading.value = false;
  }
}

async function handleRollback() {
  if (!scope.value || !selectedFile.value) {
    return;
  }
  rollingBack.value = true;
  try {
    const updated = await rollbackMemory({
      scope: scope.value,
      file: selectedFile.value,
    });
    message.success(`已回滚至快照 ${selectedFile.value}`);
    emit('rollback', updated);
    await drawerApi.close();
  } finally {
    rollingBack.value = false;
  }
}

const [Drawer, drawerApi] = useVbenDrawer({
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      historyList.value = [];
      selectedFile.value = '';
      previewContent.value = '';
      return;
    }
    const data = drawerApi.getData() as {
      label?: string;
      scope: string;
    };
    scope.value = data?.scope || '';
    scopeLabel.value = data?.label || scope.value;
    await loadHistory();
  },
});
</script>

<template>
  <Drawer
    :title="`历史快照版本 - ${scopeLabel}（${scope}）`"
    class="w-4/5 max-w-5xl"
    :footer="false"
  >
    <div class="flex h-full min-h-[480px] gap-4">
      <!-- 左侧快照列表 -->
      <div
        class="flex w-72 shrink-0 flex-col rounded-md border border-border bg-card"
      >
        <div
          class="flex items-center justify-between border-b border-border px-3 py-2.5"
        >
          <span class="text-sm font-medium">快照列表</span>
          <Tag>{{ historyList.length }} 份</Tag>
        </div>
        <div class="min-h-0 flex-1 overflow-y-auto p-2">
          <Spin :spinning="listLoading">
            <div v-if="historyList.length === 0" class="py-12">
              <Empty description="暂无历史快照" />
            </div>
            <div v-else class="flex flex-col gap-1.5">
              <div
                v-for="item in historyList"
                :key="item.fileName"
                class="cursor-pointer rounded-md border px-3 py-2 transition-colors"
                :class="
                  selectedFile === item.fileName
                    ? 'border-primary bg-primary/5'
                    : 'border-transparent hover:border-border hover:bg-muted/40'
                "
                @click="selectSnapshot(item.fileName)"
              >
                <div class="truncate font-mono text-xs font-medium">
                  {{ item.fileName }}
                </div>
                <div
                  class="mt-1 flex items-center justify-between text-[11px] text-muted-foreground"
                >
                  <span>{{ formatDateTime(item.createTime) || '-' }}</span>
                  <span>{{ formatSize(item.sizeBytes) }}</span>
                </div>
              </div>
            </div>
          </Spin>
        </div>
      </div>

      <!-- 右侧快照 Markdown 原文预览 -->
      <div
        class="flex min-w-0 flex-1 flex-col rounded-md border border-border bg-card"
      >
        <div
          class="flex flex-wrap items-center justify-between gap-2 border-b border-border px-4 py-2.5"
        >
          <div class="flex items-center gap-2">
            <span class="text-sm font-medium">快照原文预览</span>
            <Tag v-if="selectedSnapshot" color="blue" class="font-mono">
              {{ selectedSnapshot.fileName }}
            </Tag>
          </div>
          <Popconfirm
            v-if="selectedFile"
            :title="`确认将「${scopeLabel}」回滚至快照 ${selectedFile} 吗？回滚前当前内容也会自动保留一份历史快照。`"
            ok-text="确认回滚"
            cancel-text="取消"
            @confirm="handleRollback"
          >
            <Button
              v-access:code="['erp:ai-memory:rollback']"
              type="primary"
              danger
              size="small"
              :loading="rollingBack"
            >
              回滚到此版本
            </Button>
          </Popconfirm>
        </div>
        <div class="min-h-0 flex-1 overflow-auto p-4">
          <Spin :spinning="contentLoading">
            <pre
              v-if="previewContent"
              class="m-0 whitespace-pre-wrap break-words rounded-md bg-muted/30 p-3 font-mono text-xs leading-relaxed text-foreground"
              >{{ previewContent }}</pre>
            <Empty v-else class="py-16" description="请选择左侧快照查看" />
          </Spin>
        </div>
      </div>
    </div>
  </Drawer>
</template>
