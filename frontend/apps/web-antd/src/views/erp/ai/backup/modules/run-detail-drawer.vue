<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';

import type { ErpBackupApi } from '#/api/erp/ai/backup';

import { computed, ref } from 'vue';

import { useVbenDrawer } from '@vben/common-ui';
import { formatDateTime } from '@vben/utils';

import {
  Alert,
  Button,
  Descriptions,
  Empty,
  message,
  Spin,
  Table,
  Tag,
  Tooltip,
} from 'ant-design-vue';

import { getBackupRunDetail, verifyBackupSnapshot } from '#/api/erp/ai/backup';

import {
  formatBytes,
  formatDurationMs,
  getRunStatusMeta,
  getRunTypeLabel,
  getStepStatusMeta,
  getTargetLabel,
} from '../data';

const loading = ref(false);
const run = ref<ErpBackupApi.BackupRun | null>(null);
const canVerify = ref(false);
const verifyingPath = ref<null | string>(null);
const verifyResult = ref<ErpBackupApi.BackupVerifyResp | null>(null);

const DEFAULT_REMINDERS = [
  '本页面为只读备份与一致性校验视图，不提供一键恢复/导入功能；如需灾备演练或恢复，请按运维 Runbook 人工执行。',
  '恢复数据库与业务配置时请确保保留原环境 AI_CRYPTO_KEY，否则已加密的第三方模型 API Key 将无法解密。',
];

const allReminders = computed(() => {
  const fromRun = run.value?.recoveryReminders ?? [];
  const merged = [...fromRun];
  for (const fallback of DEFAULT_REMINDERS) {
    if (!merged.includes(fallback)) {
      merged.push(fallback);
    }
  }
  return merged;
});

const targetColumns: TableColumnsType<ErpBackupApi.TargetResult> = [
  { title: '目标', dataIndex: 'target', width: 150 },
  { title: '状态', dataIndex: 'status', width: 88, align: 'center' },
  { title: '目标路径 / 资源', dataIndex: 'destination', ellipsis: true },
  { title: '快照戳', dataIndex: 'snapshotStamp', width: 148 },
  { title: '写入大小', dataIndex: 'bytesWritten', width: 108, align: 'right' },
  { title: 'SHA-256 校验', dataIndex: 'verified', width: 112, align: 'center' },
  { title: '清理旧份', dataIndex: 'prunedCount', width: 86, align: 'center' },
  { title: '说明', dataIndex: 'message', width: 180, ellipsis: true },
  { title: '操作', key: 'action', width: 116, align: 'center', fixed: 'right' },
];

const stepColumns: TableColumnsType<ErpBackupApi.StepLog> = [
  { title: '步骤', dataIndex: 'stepName', width: 200 },
  { title: '状态', dataIndex: 'status', width: 92, align: 'center' },
  { title: '开始时间', dataIndex: 'startedAt', width: 168 },
  { title: '耗时', dataIndex: 'durationMs', width: 100, align: 'right' },
  { title: '说明', dataIndex: 'message', ellipsis: true },
];

function isVerifiableSnapshot(record: ErpBackupApi.TargetResult): boolean {
  const dest = (record.destination ?? '').trim();
  if (!dest) {
    return false;
  }
  return (
    record.target === 'WINDOWS_ARCHIVE' ||
    record.target === 'REMOVABLE_MEDIA' ||
    dest.startsWith('/') ||
    /^[A-Za-z]:[\\/]/.test(dest)
  );
}

async function handleVerify(record: ErpBackupApi.TargetResult) {
  const snapshotPath = (record.destination ?? '').trim();
  if (!snapshotPath) {
    return;
  }
  verifyingPath.value = snapshotPath;
  try {
    const resp = await verifyBackupSnapshot({ snapshotPath });
    verifyResult.value = resp;
    if (resp.valid) {
      message.success(
        `校验通过：共检查 ${resp.checkedFiles} 个文件，pg_restore TOC ${resp.pgTocValid ? '有效' : '异常'}`,
      );
    } else {
      message.error(`校验未通过：${resp.message || '存在缺失或哈希不匹配文件'}`);
    }
  } finally {
    verifyingPath.value = null;
  }
}

async function loadDetail(runId: string) {
  loading.value = true;
  try {
    const detail = await getBackupRunDetail(runId);
    run.value = detail;
  } finally {
    loading.value = false;
  }
}

const [Drawer, drawerApi] = useVbenDrawer({
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      run.value = null;
      verifyResult.value = null;
      verifyingPath.value = null;
      canVerify.value = false;
      return;
    }
    const data = drawerApi.getData() as {
      canVerify?: boolean;
      initialRun?: ErpBackupApi.BackupRun;
      runId?: string;
    };
    canVerify.value = Boolean(data?.canVerify);
    run.value = data?.initialRun ?? null;
    verifyResult.value = null;
    const runId = data?.runId || data?.initialRun?.runId;
    if (runId) {
      await loadDetail(runId);
    }
  },
});
</script>

<template>
  <Drawer
    :title="`备份任务详情${run?.runId ? ` · ${run.runId}` : ''}`"
    class="w-4/5 max-w-6xl"
    :footer="false"
  >
    <Spin :spinning="loading">
      <div v-if="!run" class="py-16">
        <Empty description="未加载到运行记录" />
      </div>

      <div v-else class="flex flex-col gap-4">
        <!-- 错误提示 -->
        <Alert
          v-if="run.errorMessage"
          type="error"
          show-icon
          message="任务执行异常"
          :description="run.errorMessage"
        />

        <!-- 汇总元数据 -->
        <Descriptions
          bordered
          size="small"
          :column="{ xs: 1, sm: 2, lg: 3 }"
          title="执行概况"
        >
          <Descriptions.Item label="Run ID">
            <span class="font-mono text-xs">{{ run.runId }}</span>
          </Descriptions.Item>
          <Descriptions.Item label="状态">
            <Tag :color="getRunStatusMeta(run.status).color">
              {{ getRunStatusMeta(run.status).label }}
            </Tag>
          </Descriptions.Item>
          <Descriptions.Item label="类型">
            <Tag color="blue">{{ getRunTypeLabel(run.runType) }}</Tag>
          </Descriptions.Item>
          <Descriptions.Item label="快照戳">
            <span class="font-mono text-xs">{{ run.snapshotStamp || '-' }}</span>
          </Descriptions.Item>
          <Descriptions.Item label="触发人">
            {{ run.triggeredBy || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="源 Flyway 版本">
            <Tag v-if="run.sourceFlywayVersion" color="geekblue">
              V{{ run.sourceFlywayVersion.replace(/^V/i, '') }}
            </Tag>
            <span v-else>-</span>
          </Descriptions.Item>
          <Descriptions.Item label="开始时间">
            {{ formatDateTime(run.startedAt) || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="结束时间">
            {{ formatDateTime(run.finishedAt) || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="总耗时">
            {{ formatDurationMs(run.durationMs) }}
          </Descriptions.Item>
          <Descriptions.Item label="PG Dump 体积">
            {{ formatBytes(run.pgDumpBytes) }}
          </Descriptions.Item>
          <Descriptions.Item label="MinIO 附件">
            {{ run.minioObjectCount ?? 0 }} 个 /
            {{ formatBytes(run.minioTotalBytes) }}
          </Descriptions.Item>
          <Descriptions.Item label="AI 记忆归档">
            {{ run.aiMemoryFileCount ?? 0 }} 个 /
            {{ formatBytes(run.aiMemoryTotalBytes) }}
          </Descriptions.Item>
          <Descriptions.Item label="执行目标" :span="3">
            <div class="flex flex-wrap gap-1.5">
              <Tag
                v-for="target in run.targets ?? []"
                :key="target"
                color="default"
              >
                {{ getTargetLabel(target) }}
              </Tag>
              <span v-if="!run.targets?.length">-</span>
            </div>
          </Descriptions.Item>
        </Descriptions>

        <!-- 跨库一致性校验 -->
        <div>
          <div class="mb-2 text-sm font-medium text-foreground">
            跨库一致性校验（PostgreSQL ↔ MinIO）
          </div>
          <Alert
            v-if="run.crossStoreCheck?.checked && run.crossStoreCheck.passed"
            type="success"
            show-icon
            :message="`校验通过：数据库活跃附件 ${run.crossStoreCheck.dbActiveFileCount} 个，MinIO 对象 ${run.crossStoreCheck.minioObjectCount} 个`"
            :description="
              run.crossStoreCheck.message ||
              (run.crossStoreCheck.extraObjectsCount
                ? `MinIO 中存在 ${run.crossStoreCheck.extraObjectsCount} 个额外对象（历史/未引用，未丢失）`
                : '活跃附件记录均能在 MinIO 找到对应对象。')
            "
          />
          <Alert
            v-else-if="run.crossStoreCheck?.checked"
            type="error"
            show-icon
            :message="`一致性校验未通过：缺少 ${run.crossStoreCheck.missingObjects?.length ?? 0} 个对象`"
          >
            <template #description>
              <div class="flex flex-col gap-2">
                <div>
                  数据库活跃附件 {{ run.crossStoreCheck.dbActiveFileCount }} 个，
                  MinIO 对象 {{ run.crossStoreCheck.minioObjectCount }} 个。
                  {{ run.crossStoreCheck.message || '' }}
                </div>
                <div
                  v-if="run.crossStoreCheck.missingObjects?.length"
                  class="max-h-40 overflow-y-auto rounded border border-red-200 bg-red-50/70 p-2 font-mono text-xs text-red-700 dark:border-red-900 dark:bg-red-950/40 dark:text-red-300"
                >
                  <div
                    v-for="obj in run.crossStoreCheck.missingObjects"
                    :key="obj"
                  >
                    {{ obj }}
                  </div>
                </div>
              </div>
            </template>
          </Alert>
          <Alert
            v-else
            type="info"
            show-icon
            message="本次任务未执行跨库一致性校验"
          />
        </div>

        <!-- 实时手动校验结果 -->
        <Alert
          v-if="verifyResult"
          :type="verifyResult.valid ? 'success' : 'error'"
          show-icon
          closable
          :message="
            verifyResult.valid
              ? `快照完整性校验通过（${verifyResult.snapshotPath}）`
              : `快照完整性校验失败（${verifyResult.snapshotPath}）`
          "
          @close="verifyResult = null"
        >
          <template #description>
            <div class="flex flex-col gap-1.5 text-xs">
              <div>
                检查文件数：{{ verifyResult.checkedFiles }} ｜ pg_restore TOC：
                <Tag :color="verifyResult.pgTocValid ? 'success' : 'error'">
                  {{
                    verifyResult.pgTocValid
                      ? `有效（${verifyResult.pgTocEntries ?? 0} 条）`
                      : '无效'
                  }}
                </Tag>
                <span v-if="verifyResult.verifiedAt" class="ml-2">
                  校验时间：{{ formatDateTime(verifyResult.verifiedAt) }}
                </span>
              </div>
              <div v-if="verifyResult.message">{{ verifyResult.message }}</div>
              <div
                v-if="verifyResult.missingFiles?.length"
                class="font-mono text-red-600"
              >
                缺失文件：{{ verifyResult.missingFiles.join('、') }}
              </div>
              <div
                v-if="verifyResult.mismatchedFiles?.length"
                class="font-mono text-red-600"
              >
                哈希不匹配：{{ verifyResult.mismatchedFiles.join('、') }}
              </div>
            </div>
          </template>
        </Alert>

        <!-- 各目标执行结果 -->
        <div>
          <div class="mb-2 text-sm font-medium text-foreground">
            各目标写入结果
          </div>
          <Table
            size="small"
            bordered
            :pagination="false"
            :columns="targetColumns"
            :data-source="run.targetResults ?? []"
            :scroll="{ x: 1080 }"
            :row-key="
              (record: ErpBackupApi.TargetResult) =>
                `${record.target}-${record.destination || ''}`
            "
            :locale="{ emptyText: '暂无目标结果记录' }"
          >
            <template #bodyCell="{ column, record }">
              <template v-if="column.dataIndex === 'target'">
                <span class="font-medium">
                  {{ getTargetLabel(record.target) }}
                </span>
              </template>
              <template v-else-if="column.dataIndex === 'status'">
                <Tag :color="getRunStatusMeta(record.status).color">
                  {{ getRunStatusMeta(record.status).label }}
                </Tag>
              </template>
              <template v-else-if="column.dataIndex === 'destination'">
                <Tooltip v-if="record.destination" :title="record.destination">
                  <span class="font-mono text-xs">{{ record.destination }}</span>
                </Tooltip>
                <span v-else>-</span>
              </template>
              <template v-else-if="column.dataIndex === 'snapshotStamp'">
                <span class="font-mono text-xs">
                  {{ record.snapshotStamp || '-' }}
                </span>
              </template>
              <template v-else-if="column.dataIndex === 'bytesWritten'">
                {{ formatBytes(record.bytesWritten) }}
              </template>
              <template v-else-if="column.dataIndex === 'verified'">
                <Tooltip :title="record.sha256Summary || ''">
                  <Tag :color="record.verified ? 'success' : 'default'">
                    {{ record.verified ? 'SHA-256 已校验' : '未校验' }}
                  </Tag>
                </Tooltip>
              </template>
              <template v-else-if="column.dataIndex === 'prunedCount'">
                {{ record.prunedCount ?? 0 }}
              </template>
              <template v-else-if="column.dataIndex === 'message'">
                <Tooltip v-if="record.message" :title="record.message">
                  <span class="text-xs text-muted-foreground">
                    {{ record.message }}
                  </span>
                </Tooltip>
                <span v-else>-</span>
              </template>
              <template v-else-if="column.key === 'action'">
                <Button
                  v-if="
                    isVerifiableSnapshot(record as ErpBackupApi.TargetResult)
                  "
                  size="small"
                  type="link"
                  :disabled="!canVerify"
                  :loading="verifyingPath === (record.destination ?? '').trim()"
                  @click="handleVerify(record as ErpBackupApi.TargetResult)"
                >
                  校验完整性
                </Button>
                <span v-else class="text-xs text-muted-foreground">-</span>
              </template>
            </template>
          </Table>
        </div>

        <!-- 步骤时间线 -->
        <div>
          <div class="mb-2 text-sm font-medium text-foreground">
            步骤执行时间线
          </div>
          <Table
            size="small"
            bordered
            :pagination="false"
            :columns="stepColumns"
            :data-source="run.steps ?? []"
            :scroll="{ x: 760 }"
            :row-key="(record: ErpBackupApi.StepLog) => record.stepKey"
            :locale="{ emptyText: '暂无步骤记录' }"
          >
            <template #bodyCell="{ column, record }">
              <template v-if="column.dataIndex === 'status'">
                <Tag :color="getStepStatusMeta(record.status).color">
                  {{ getStepStatusMeta(record.status).label }}
                </Tag>
              </template>
              <template v-else-if="column.dataIndex === 'startedAt'">
                {{ formatDateTime(record.startedAt) || '-' }}
              </template>
              <template v-else-if="column.dataIndex === 'durationMs'">
                {{ formatDurationMs(record.durationMs) }}
              </template>
              <template v-else-if="column.dataIndex === 'message'">
                <Tooltip v-if="record.message" :title="record.message">
                  <span class="text-xs">{{ record.message }}</span>
                </Tooltip>
                <span v-else>-</span>
              </template>
            </template>
          </Table>
        </div>

        <!-- 恢复与只读提醒（无恢复/导入按钮） -->
        <Alert type="warning" show-icon message="恢复与安全提醒">
          <template #description>
            <ul class="m-0 list-disc pl-4 text-xs leading-relaxed">
              <li v-for="(tip, idx) in allReminders" :key="idx">
                {{ tip }}
              </li>
            </ul>
          </template>
        </Alert>
      </div>
    </Spin>
  </Drawer>
</template>
