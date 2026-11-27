<script lang="ts" setup>
import type { ErpAiApi } from '#/api/erp/ai';

import { computed, ref } from 'vue';
import { useRouter } from 'vue-router';

import { useVbenDrawer } from '@vben/common-ui';
import { formatDateTime } from '@vben/utils';

import {
  Alert,
  Button,
  Descriptions,
  Empty,
  Image,
  message,
  Spin,
  Tag,
} from 'ant-design-vue';

import { getMcpLog } from '#/api/erp/ai';

import {
  getMcpStatusMeta,
  getModuleMeta,
  isImageUrl,
  resolveBizRoute,
} from '../data';

const router = useRouter();
const loading = ref(false);
const logDetail = ref<ErpAiApi.McpLog>();
const projectName = ref('');

const imageUrls = computed(() =>
  (logDetail.value?.mediaUrls ?? []).filter((url) => isImageUrl(url)),
);
const otherUrls = computed(() =>
  (logDetail.value?.mediaUrls ?? []).filter((url) => url && !isImageUrl(url)),
);
const bizRoute = computed(() => resolveBizRoute(logDetail.value?.bizType));

function formatJson(value: unknown): string {
  if (value === undefined || value === null) {
    return '-';
  }
  if (typeof value === 'string') {
    try {
      return JSON.stringify(JSON.parse(value), null, 2);
    } catch {
      return value;
    }
  }
  try {
    return JSON.stringify(value, null, 2);
  } catch {
    return String(value);
  }
}

async function handleJumpBiz() {
  const row = logDetail.value;
  if (!row) {
    return;
  }
  const target = resolveBizRoute(row.bizType);
  if (!target) {
    message.info(`单据类型「${row.bizType || '未知'}」暂未配置直跳路由`);
    return;
  }
  await drawerApi.close();
  await router.push({
    path: target.path,
    query: row.bizNo
      ? {
          keyword: row.bizNo,
          ...(row.bizId ? { bizId: String(row.bizId) } : {}),
        }
      : undefined,
  });
}

const [Drawer, drawerApi] = useVbenDrawer({
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      logDetail.value = undefined;
      projectName.value = '';
      return;
    }
    const data = drawerApi.getData() as {
      id: number;
      projectName?: string;
    };
    projectName.value = data?.projectName || '';
    if (!data?.id) {
      return;
    }
    loading.value = true;
    try {
      logDetail.value = await getMcpLog(data.id);
    } finally {
      loading.value = false;
    }
  },
});
</script>

<template>
  <Drawer
    :title="
      logDetail
        ? `MCP 调用审计详情 - ${logDetail.toolName}`
        : 'MCP 调用审计详情'
    "
    class="w-[88%] max-w-6xl"
    :footer="false"
  >
    <Spin :spinning="loading">
      <div v-if="logDetail" class="grid grid-cols-1 gap-4 lg:grid-cols-12">
        <!-- 左侧：基础信息、告警/报错、单据直跳、入参出参 JSON -->
        <div class="flex min-w-0 flex-col gap-4 lg:col-span-7">
          <Descriptions :column="2" bordered size="small">
            <Descriptions.Item label="追踪号 (traceId)">
              <span class="font-mono text-xs">{{ logDetail.traceId }}</span>
            </Descriptions.Item>
            <Descriptions.Item label="幂等键">
              <span class="font-mono text-xs">
                {{ logDetail.idempotencyKey || '-' }}
              </span>
            </Descriptions.Item>
            <Descriptions.Item label="工具名称">
              <span class="font-mono text-xs font-medium">
                {{ logDetail.toolName }}
              </span>
            </Descriptions.Item>
            <Descriptions.Item label="所属模块">
              <Tag :color="getModuleMeta(logDetail.module).color">
                {{ getModuleMeta(logDetail.module).label }}
              </Tag>
            </Descriptions.Item>
            <Descriptions.Item label="执行状态">
              <Tag :color="getMcpStatusMeta(logDetail.status).color">
                {{ getMcpStatusMeta(logDetail.status).label }}
              </Tag>
            </Descriptions.Item>
            <Descriptions.Item label="耗时">
              {{ logDetail.durationMs ?? 0 }} ms
            </Descriptions.Item>
            <Descriptions.Item label="客户端 IP">
              {{ logDetail.clientIp || '-' }}
            </Descriptions.Item>
            <Descriptions.Item label="归属项目">
              {{
                projectName ||
                (logDetail.projectId ? `项目 #${logDetail.projectId}` : '-')
              }}
            </Descriptions.Item>
            <Descriptions.Item label="调用人">
              {{ logDetail.creator || '-' }}
            </Descriptions.Item>
            <Descriptions.Item label="调用时间">
              {{ formatDateTime(logDetail.createTime) || '-' }}
            </Descriptions.Item>
            <Descriptions.Item label="执行摘要" :span="2">
              {{ logDetail.responseSummary || '-' }}
            </Descriptions.Item>
          </Descriptions>

          <!-- 关联单据直跳栏 -->
          <div
            v-if="logDetail.bizNo || logDetail.bizType"
            class="flex flex-wrap items-center justify-between gap-2 rounded-md border border-border bg-muted/20 px-3 py-2"
          >
            <div class="flex flex-wrap items-center gap-2 text-xs">
              <span class="font-medium text-foreground">关联业务单据：</span>
              <Tag v-if="logDetail.bizType" color="blue">
                {{ bizRoute?.label || logDetail.bizType }}
              </Tag>
              <span class="font-mono font-medium text-foreground">
                {{ logDetail.bizNo || `#${logDetail.bizId}` }}
              </span>
              <Tag
                v-if="logDetail.currentBizStatusLabel"
                :color="logDetail.currentBizStatusColor || 'default'"
                class="mr-0"
              >
                最新状态：{{ logDetail.currentBizStatusLabel }}
              </Tag>
            </div>
            <Button size="small" type="primary" ghost @click="handleJumpBiz">
              {{ bizRoute ? `前往${bizRoute.label}` : '查看单据类型' }}
            </Button>
          </div>

          <!-- 告警列表 -->
          <div v-if="logDetail.warnings?.length" class="flex flex-col gap-2">
            <Alert
              v-for="(warn, idx) in logDetail.warnings"
              :key="idx"
              type="warning"
              show-icon
              :message="warn"
            />
          </div>

          <!-- 错误码与错误详情 -->
          <Alert
            v-if="logDetail.errorCode || logDetail.errorMessage"
            type="error"
            show-icon
            :message="`错误码：${logDetail.errorCode ?? '-'}`"
          >
            <template #description>
              <pre
                class="m-0 max-h-40 overflow-auto whitespace-pre-wrap break-words font-mono text-xs"
                >{{ logDetail.errorMessage || '无详细错误信息' }}</pre>
            </template>
          </Alert>

          <!-- 入参 JSON -->
          <div class="rounded-md border border-border">
            <div
              class="border-b border-border bg-muted/30 px-3 py-2 text-xs font-medium"
            >
              请求入参 (requestArgs)
            </div>
            <pre
              class="m-0 max-h-60 overflow-auto p-3 font-mono text-xs leading-relaxed"
              >{{ formatJson(logDetail.requestArgs) }}</pre>
          </div>

          <!-- 出参 JSON -->
          <div class="rounded-md border border-border">
            <div
              class="border-b border-border bg-muted/30 px-3 py-2 text-xs font-medium"
            >
              返回结果 (responseData)
            </div>
            <pre
              class="m-0 max-h-64 overflow-auto p-3 font-mono text-xs leading-relaxed"
              >{{ formatJson(logDetail.responseData) }}</pre>
          </div>
        </div>

        <!-- 右侧：原图凭证预览区 -->
        <div
          class="flex min-w-0 flex-col rounded-md border border-border bg-card p-3 lg:col-span-5"
        >
          <div
            class="mb-3 flex items-center justify-between border-b border-border pb-2"
          >
            <span class="text-sm font-medium text-foreground">
              原始凭证图像预览
            </span>
            <Tag color="blue"> {{ logDetail.mediaUrls?.length ?? 0 }} 份 </Tag>
          </div>

          <div
            v-if="!logDetail.mediaUrls || logDetail.mediaUrls.length === 0"
            class="flex flex-1 items-center justify-center py-12"
          >
            <Empty description="本次调用未挂载原图凭证" />
          </div>

          <div v-else class="flex flex-col gap-3">
            <Image.PreviewGroup v-if="imageUrls.length > 0">
              <div class="grid grid-cols-2 gap-3">
                <div
                  v-for="(url, idx) in imageUrls"
                  :key="url + idx"
                  class="flex flex-col items-center gap-1 rounded-md border border-border bg-muted/20 p-2"
                >
                  <Image
                    :src="url"
                    :alt="`凭证原图 ${idx + 1}`"
                    class="max-h-48 w-full rounded object-contain"
                  />
                  <span class="text-[11px] text-muted-foreground">
                    原图 #{{ idx + 1 }}（点击放大）
                  </span>
                </div>
              </div>
            </Image.PreviewGroup>

            <div
              v-if="otherUrls.length > 0"
              class="flex flex-col gap-1.5 rounded-md border border-border p-2.5"
            >
              <span class="text-xs font-medium text-muted-foreground">
                其他文件附件
              </span>
              <a
                v-for="(url, idx) in otherUrls"
                :key="url + idx"
                :href="url"
                target="_blank"
                rel="noopener noreferrer"
                class="truncate text-xs text-primary underline"
              >
                {{ url }}
              </a>
            </div>
          </div>
        </div>
      </div>
    </Spin>
  </Drawer>
</template>
