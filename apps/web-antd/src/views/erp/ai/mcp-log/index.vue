<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpAiApi } from '#/api/erp/ai';

import { onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';

import { Page, useVbenDrawer } from '@vben/common-ui';

import { Badge, Button, Card, message, Tag, Tooltip } from 'ant-design-vue';

import { TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import { getMcpLogPage, getMcpLogStats } from '#/api/erp/ai';
import { getProjectSimpleList } from '#/api/erp/construction/project';

import {
  getMcpStatusMeta,
  getModuleMeta,
  resolveBizRoute,
  useGridColumns,
  useGridFormSchema,
} from './data';
import DetailDrawer from './modules/detail-drawer.vue';

defineOptions({ name: 'ErpAiMcpLog' });

const router = useRouter();
const projectNameMap = ref<Record<number, string>>({});
const stats = ref<ErpAiApi.McpLogStats>({
  todayTotalCount: 0,
  todaySuccessWriteCount: 0,
  todayMemoryUpdateCount: 0,
  todayAbnormalCount: 0,
});

const [DetailDrawerComp, detailDrawerApi] = useVbenDrawer({
  connectedComponent: DetailDrawer,
  destroyOnClose: true,
});

async function loadProjects() {
  try {
    const list = await getProjectSimpleList();
    const map: Record<number, string> = {};
    for (const item of list) {
      if (item.id !== undefined) {
        map[item.id] = item.name;
      }
    }
    projectNameMap.value = map;
  } catch {
    // 项目映射失败不阻塞日志列表
  }
}

async function loadStats() {
  try {
    stats.value = await getMcpLogStats();
  } catch {
    // 统计加载失败不阻塞列表
  }
}

function getProjectName(projectId?: number): string {
  if (!projectId) {
    return '-';
  }
  return projectNameMap.value[projectId] || `项目 #${projectId}`;
}

function handleDetail(row: ErpAiApi.McpLog) {
  detailDrawerApi
    .setData({
      id: row.id,
      projectName: row.projectId ? getProjectName(row.projectId) : '',
    })
    .open();
}

function handleJumpBiz(row: ErpAiApi.McpLog) {
  const target = resolveBizRoute(row.bizType);
  if (!target) {
    message.info(`单据类型「${row.bizType || '未知'}」暂未配置直跳路由`);
    return;
  }
  void router.push({
    path: target.path,
    query: row.bizNo
      ? {
          keyword: row.bizNo,
          ...(row.bizId ? { bizId: String(row.bizId) } : {}),
        }
      : undefined,
  });
}

const [Grid] = useVbenVxeGrid({
  formOptions: {
    schema: useGridFormSchema(),
  },
  gridOptions: {
    columns: useGridColumns(),
    height: 'auto',
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          void loadStats();
          const { createTime, onlyNonSuccess, ...rest } = (formValues ??
            {}) as ErpAiApi.McpLogPageParam;
          const params: ErpAiApi.McpLogPageParam = {
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...rest,
            ...(onlyNonSuccess ? { onlyNonSuccess: true } : {}),
          };
          const [beginTime, endTime] = createTime ?? [];
          if (beginTime && endTime) {
            params.createTime = [beginTime, endTime];
          }
          return await getMcpLogPage(params);
        },
      },
    },
    rowConfig: {
      keyField: 'id',
      isHover: true,
    },
    toolbarConfig: {
      refresh: true,
      search: true,
    },
  } as VxeTableGridOptions<ErpAiApi.McpLog>,
  gridEvents: {
    cellClick: ({
      row,
      column,
    }: {
      column?: { slots?: { default?: string } };
      row: ErpAiApi.McpLog;
    }) => {
      if (
        column?.slots?.default === 'actions' ||
        column?.slots?.default === 'bizNo'
      ) {
        return;
      }
      handleDetail(row);
    },
  },
});

onMounted(() => {
  void loadProjects();
  void loadStats();
});
</script>

<template>
  <Page auto-content-height>
    <DetailDrawerComp />
    <div class="flex h-full min-h-0 flex-col gap-3">
      <!-- 顶部 4 格统计卡片 -->
      <div class="grid shrink-0 grid-cols-2 gap-3 lg:grid-cols-4">
        <Card size="small">
          <div class="text-xs text-muted-foreground">今日总调用</div>
          <div class="mt-1 text-2xl font-semibold text-foreground">
            {{ stats.todayTotalCount }}
          </div>
        </Card>
        <Card size="small">
          <div class="text-xs text-muted-foreground">成功写入单据数</div>
          <div class="mt-1 text-2xl font-semibold text-green-600">
            {{ stats.todaySuccessWriteCount }}
          </div>
        </Card>
        <Card size="small">
          <div class="text-xs text-muted-foreground">记忆沉淀次数</div>
          <div class="mt-1 text-2xl font-semibold text-blue-600">
            {{ stats.todayMemoryUpdateCount }}
          </div>
        </Card>
        <Card size="small">
          <div class="text-xs text-muted-foreground">异常 / 拦截数</div>
          <div
            class="mt-1 text-2xl font-semibold"
            :class="
              stats.todayAbnormalCount > 0 ? 'text-red-600' : 'text-foreground'
            "
          >
            {{ stats.todayAbnormalCount }}
          </div>
        </Card>
      </div>

      <!-- 审计日志表格 -->
      <div class="min-h-0 flex-1">
        <Grid table-title="MCP 审计日志">
          <template #toolAndModule="{ row }">
            <div class="flex flex-wrap items-center gap-1.5">
              <Tag :color="getModuleMeta(row.module).color" class="mr-0">
                {{ getModuleMeta(row.module).label }}
              </Tag>
              <span class="font-mono text-xs text-foreground">
                {{ row.toolName }}
              </span>
            </div>
          </template>

          <template #project="{ row }">
            <span>{{ getProjectName(row.projectId) }}</span>
          </template>

          <template #status="{ row }">
            <Tag :color="getMcpStatusMeta(row.status).color">
              {{ getMcpStatusMeta(row.status).label }}
            </Tag>
          </template>

          <template #summary="{ row }">
            <div class="flex items-center justify-between gap-2">
              <Tooltip :title="row.responseSummary || row.errorMessage || '-'">
                <span class="truncate text-xs text-foreground">
                  {{ row.responseSummary || row.errorMessage || '-' }}
                </span>
              </Tooltip>
              <Badge
                v-if="row.warnings?.length"
                :count="`告警 ${row.warnings.length}`"
                :number-style="{
                  backgroundColor: '#faad14',
                  color: '#fff',
                  fontSize: '11px',
                }"
              />
            </div>
          </template>

          <template #bizNo="{ row }">
            <div class="flex flex-wrap items-center gap-1">
              <Button
                v-if="row.bizNo || row.bizType"
                class="!px-0 font-mono text-xs"
                size="small"
                type="link"
                @click.stop="handleJumpBiz(row)"
              >
                {{
                  row.bizNo ||
                  resolveBizRoute(row.bizType)?.label ||
                  row.bizType
                }}
              </Button>
              <span v-else class="text-xs text-muted-foreground">-</span>
              <Tag
                v-if="row.currentBizStatusLabel"
                :color="row.currentBizStatusColor || 'default'"
                class="mr-0 text-[11px]"
              >
                {{ row.currentBizStatusLabel }}
              </Tag>
            </div>
          </template>

          <template #mediaCount="{ row }">
            <Badge
              v-if="row.mediaUrls?.length"
              :count="row.mediaUrls.length"
              :number-style="{ backgroundColor: '#1677ff' }"
            />
            <span v-else class="text-xs text-muted-foreground">0</span>
          </template>

          <template #actions="{ row }">
            <TableAction
              :actions="[
                {
                  label: '详情',
                  type: 'link',
                  onClick: handleDetail.bind(null, row),
                },
              ]"
            />
          </template>
        </Grid>
      </div>
    </div>
  </Page>
</template>
