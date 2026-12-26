<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';

import type { ErpBackupApi } from '#/api/erp/ai/backup';

import {
  computed,
  onBeforeUnmount,
  onMounted,
  reactive,
  ref,
} from 'vue';

import { useAccess } from '@vben/access';
import { Page, useVbenDrawer } from '@vben/common-ui';
import { formatDateTime } from '@vben/utils';

import {
  Alert,
  Badge,
  Button,
  Card,
  Checkbox,
  Form,
  Input,
  InputNumber,
  message,
  Modal,
  Popconfirm,
  Select,
  Spin,
  Switch,
  Table,
  Tag,
  TimePicker,
  Tooltip,
} from 'ant-design-vue';

import {
  getBackupDrives,
  getBackupRuns,
  getBackupStatus,
  refreshDevFromMirror,
  triggerBackupRun,
  updateBackupConfig,
} from '#/api/erp/ai/backup';

import {
  canMutateBackup,
  createDefaultBackupConfig,
  DAY_OF_WEEK_OPTIONS,
  DEFAULT_REMOVABLE_SUBDIR,
  DEFAULT_WINDOWS_ARCHIVE_SUBDIR,
  findDriveForPath,
  formatBytes,
  formatDurationMs,
  getCrossStoreBadge,
  getRunStatusMeta,
  getRunTypeLabel,
  getStepStatusMeta,
  getTargetLabel,
  isRefreshDevConfirmValid,
  REFRESH_DEV_CONFIRM_TEXT,
  SCHEDULE_FREQUENCY_OPTIONS,
  shouldLoadBackupRunnerData,
  shortRunId,
  validateWindowsPathInput,
} from './data';
import RunDetailDrawerComponent from './modules/run-detail-drawer.vue';

defineOptions({ name: 'ErpAiBackup' });

const POLL_INTERVAL_MS = 2000;

const { hasAccessByCodes } = useAccess();

const hasConfigPermission = computed(() =>
  hasAccessByCodes(['erp:backup:config']),
);
const hasRunPermission = computed(() => hasAccessByCodes(['erp:backup:run']));
const hasRefreshDevPermission = computed(() =>
  hasAccessByCodes(['erp:backup:refresh-dev']),
);

const statusLoading = ref(false);
const drivesLoading = ref(false);
const runsLoading = ref(false);
const savingConfig = ref(false);
const triggeringAction = ref<null | string>(null);

const status = ref<ErpBackupApi.BackupStatus | null>(null);
const drives = ref<ErpBackupApi.DriveInfo[]>([]);
const runs = ref<ErpBackupApi.BackupRun[]>([]);

const configForm = reactive<ErpBackupApi.BackupConfig>(
  createDefaultBackupConfig(),
);

const selectedRemovableMountPath = ref<string | undefined>(undefined);
const selectedArchiveDriveMount = ref<string | undefined>(undefined);

const refreshDevModalOpen = ref(false);
const refreshDevConfirmText = ref('');
const refreshDevSyncMinio = ref(true);
const refreshingDev = ref(false);

let pollTimer: null | ReturnType<typeof setInterval> = null;

const [RunDetailDrawer, runDetailDrawerApi] = useVbenDrawer({
  connectedComponent: RunDetailDrawerComponent,
  destroyOnClose: true,
});

const featureEnabled = computed(() => Boolean(status.value?.featureEnabled));
const runnerOnline = computed(() => Boolean(status.value?.runnerOnline));
const isRunActive = computed(
  () => status.value?.activeRun?.status === 'RUNNING',
);

const canEditConfig = computed(
  () => hasConfigPermission.value && featureEnabled.value && runnerOnline.value,
);
const canSaveConfig = computed(() =>
  canMutateBackup(status.value, hasConfigPermission.value),
);
const canTriggerRun = computed(() =>
  canMutateBackup(status.value, hasRunPermission.value),
);
const canRefreshDev = computed(
  () =>
    Boolean(status.value?.allowDevRefresh) &&
    canMutateBackup(status.value, hasRefreshDevPermission.value),
);

const enabledScheduledTargets = computed<ErpBackupApi.TargetType[]>(() => {
  const targets: ErpBackupApi.TargetType[] = [];
  if (configForm.commonMirrorEnabled) {
    targets.push('COMMON_MIRROR');
  }
  if (configForm.windowsArchiveEnabled) {
    targets.push('WINDOWS_ARCHIVE');
  }
  return targets;
});

const windowsPathValidation = computed(() =>
  validateWindowsPathInput(configForm.windowsArchivePath),
);

const matchedArchiveDrive = computed(() =>
  findDriveForPath(configForm.windowsArchivePath, drives.value),
);

const selectedRemovableDrive = computed(() =>
  drives.value.find((d) => d.mountPath === selectedRemovableMountPath.value),
);

const sourceFlywayVersion = computed(() => {
  const raw =
    status.value?.lastSuccessRun?.sourceFlywayVersion ||
    status.value?.commonMirrorInfo?.flywayVersion;
  return raw ? `V${raw.replace(/^V/i, '')}` : '-';
});

const isStaleAlertVisible = computed(() =>
  Boolean(status.value?.stale || status.value?.missedScheduleWindow),
);

const staleAlertDescription = computed(() => {
  const parts: string[] = [];
  if (status.value?.staleReason) {
    parts.push(status.value.staleReason);
  }
  if (
    status.value?.hoursSinceLastSuccess !== undefined &&
    status.value?.hoursSinceLastSuccess !== null
  ) {
    parts.push(
      `距上次成功已过去 ${status.value.hoursSinceLastSuccess.toFixed(1)} 小时`,
    );
  }
  if (parts.length === 0) {
    parts.push('请检查定时策略与宿主机 WSL Runner 运行状态后手动触发备份。');
  }
  return parts.join('；');
});

const activeRunStepColumns: TableColumnsType<ErpBackupApi.StepLog> = [
  { title: '步骤', dataIndex: 'stepName', width: 200 },
  { title: '状态', dataIndex: 'status', width: 92, align: 'center' },
  { title: '耗时', dataIndex: 'durationMs', width: 100, align: 'right' },
  { title: '说明', dataIndex: 'message', ellipsis: true },
];

const historyColumns: TableColumnsType<ErpBackupApi.BackupRun> = [
  { title: 'Run ID', dataIndex: 'runId', width: 150, fixed: 'left' },
  { title: '类型', dataIndex: 'runType', width: 118, align: 'center' },
  { title: '快照戳', dataIndex: 'snapshotStamp', width: 150 },
  { title: '状态', dataIndex: 'status', width: 88, align: 'center' },
  { title: 'Flyway', dataIndex: 'sourceFlywayVersion', width: 84, align: 'center' },
  { title: '资产体积（DB / MinIO / 记忆）', key: 'assets', width: 245 },
  { title: '跨库校验', key: 'crossStore', width: 102, align: 'center' },
  { title: '耗时', dataIndex: 'durationMs', width: 98, align: 'right' },
  { title: '开始时间', dataIndex: 'startedAt', width: 165 },
  { title: '触发人', dataIndex: 'triggeredBy', width: 105, ellipsis: true },
  { title: '操作', key: 'action', width: 76, align: 'center', fixed: 'right' },
];

function applyConfig(cfg?: ErpBackupApi.BackupConfig | null) {
  if (!cfg) {
    return;
  }
  configForm.scheduleEnabled = Boolean(cfg.scheduleEnabled);
  configForm.scheduleFrequency = cfg.scheduleFrequency || 'DAILY';
  configForm.scheduleTime = cfg.scheduleTime || '02:30';
  configForm.scheduleDayOfWeek = cfg.scheduleDayOfWeek ?? 7;
  configForm.scheduleIntervalHours = cfg.scheduleIntervalHours ?? 24;
  configForm.staleThresholdHours = cfg.staleThresholdHours ?? 26;
  configForm.includeAiMemory = cfg.includeAiMemory ?? true;
  configForm.commonMirrorEnabled = cfg.commonMirrorEnabled ?? true;
  configForm.commonMirrorSyncMinio = cfg.commonMirrorSyncMinio ?? true;
  configForm.windowsArchiveEnabled = Boolean(cfg.windowsArchiveEnabled);
  configForm.windowsArchivePath = cfg.windowsArchivePath ?? '';
  configForm.windowsArchiveKeepCount = cfg.windowsArchiveKeepCount ?? 14;
  configForm.removableSubdir = cfg.removableSubdir || DEFAULT_REMOVABLE_SUBDIR;

  const matched = findDriveForPath(configForm.windowsArchivePath, drives.value);
  selectedArchiveDriveMount.value = matched?.mountPath;
}

function stopPolling() {
  if (pollTimer !== null) {
    clearInterval(pollTimer);
    pollTimer = null;
  }
}

function syncPollingState() {
  if (status.value?.activeRun?.status === 'RUNNING') {
    if (pollTimer === null) {
      pollTimer = setInterval(() => {
        void pollActiveRun();
      }, POLL_INTERVAL_MS);
    }
  } else {
    stopPolling();
  }
}

async function pollActiveRun() {
  try {
    const prevRunning = status.value?.activeRun?.status === 'RUNNING';
    const [nextStatus, nextRuns] = await Promise.all([
      getBackupStatus(),
      getBackupRuns(30),
    ]);
    status.value = nextStatus;
    runs.value = nextRuns;
    if (prevRunning && nextStatus.activeRun?.status !== 'RUNNING') {
      stopPolling();
      const finished = nextStatus.activeRun;
      if (finished?.status === 'SUCCESS') {
        message.success('备份任务执行完成');
      } else if (finished?.status === 'FAILED') {
        message.error(
          `备份任务执行失败：${finished.errorMessage || '请打开详情查看步骤日志'}`,
        );
      }
    }
  } catch {
    // Keep polling softly on transient errors; user can manually refresh if offline
  }
}

async function loadStatus(syncForm = false) {
  statusLoading.value = true;
  try {
    const nextStatus = await getBackupStatus();
    status.value = nextStatus;
    if (syncForm) {
      applyConfig(nextStatus.config);
    }
    syncPollingState();
  } finally {
    statusLoading.value = false;
  }
}

async function loadDrives() {
  drivesLoading.value = true;
  try {
    const list = await getBackupDrives();
    drives.value = list;
    if (
      selectedRemovableMountPath.value &&
      !list.some((d) => d.mountPath === selectedRemovableMountPath.value)
    ) {
      selectedRemovableMountPath.value = undefined;
    }
    if (!selectedRemovableMountPath.value) {
      const preferred = list.find((d) => !d.systemDrive && d.writable);
      selectedRemovableMountPath.value = preferred?.mountPath;
    }
    const matched = findDriveForPath(
      configForm.windowsArchivePath,
      drives.value,
    );
    selectedArchiveDriveMount.value = matched?.mountPath;
  } finally {
    drivesLoading.value = false;
  }
}

async function loadRuns() {
  runsLoading.value = true;
  try {
    runs.value = await getBackupRuns(30);
  } finally {
    runsLoading.value = false;
  }
}

async function handleRefreshAll(syncForm = false) {
  await loadStatus(syncForm);
  if (!shouldLoadBackupRunnerData(status.value)) {
    runs.value = [];
    drives.value = [];
    return;
  }
  await Promise.all([loadRuns(), loadDrives()]);
}

function handleQuickDriveSelect(mountPath: string | undefined) {
  selectedArchiveDriveMount.value = mountPath;
  if (!mountPath) {
    return;
  }
  const drive = drives.value.find((d) => d.mountPath === mountPath);
  if (!drive) {
    return;
  }
  const baseWin = (drive.windowsPath || `${drive.letter.replaceAll(':', '')}:\\`)
    .replace(/[\\/]+$/, '');
  configForm.windowsArchivePath = `${baseWin}\\${DEFAULT_WINDOWS_ARCHIVE_SUBDIR}`;
}

async function handleSaveConfig() {
  if (configForm.windowsArchiveEnabled && !windowsPathValidation.value.valid) {
    message.warning(windowsPathValidation.value.error || '请检查归档路径');
    return;
  }
  savingConfig.value = true;
  try {
    const saved = await updateBackupConfig({
      ...configForm,
      windowsArchivePath: configForm.windowsArchivePath?.trim() || '',
      removableSubdir:
        configForm.removableSubdir?.trim() || DEFAULT_REMOVABLE_SUBDIR,
    });
    applyConfig(saved);
    message.success('备份策略已保存');
    await loadStatus(false);
  } finally {
    savingConfig.value = false;
  }
}

async function executeTrigger(
  actionKey: string,
  payload: ErpBackupApi.BackupRunTriggerReq,
  successHint: string,
) {
  triggeringAction.value = actionKey;
  try {
    const createdRun = await triggerBackupRun(payload);
    message.success(`${successHint}（Run ID: ${shortRunId(createdRun.runId)}）`);
    await Promise.all([loadStatus(false), loadRuns()]);
  } finally {
    triggeringAction.value = null;
  }
}

async function handleTriggerScheduledTargets() {
  if (enabledScheduledTargets.value.length === 0) {
    message.warning('请先启用至少一个定时目标（common 镜像或 Windows 归档）');
    return;
  }
  if (
    enabledScheduledTargets.value.includes('WINDOWS_ARCHIVE') &&
    !windowsPathValidation.value.valid
  ) {
    message.warning(
      windowsPathValidation.value.error || 'Windows 归档路径格式无效',
    );
    return;
  }
  await executeTrigger(
    'scheduled',
    {
      targets: enabledScheduledTargets.value,
      ...(enabledScheduledTargets.value.includes('WINDOWS_ARCHIVE')
        ? {
            windowsArchivePath: configForm.windowsArchivePath?.trim(),
            windowsArchiveKeepCount: configForm.windowsArchiveKeepCount,
          }
        : {}),
      includeAiMemory: configForm.includeAiMemory,
    },
    '已触发已启用定时目标备份',
  );
}

async function handleTriggerCommonMirror() {
  await executeTrigger(
    'common',
    {
      targets: ['COMMON_MIRROR'],
      includeAiMemory: configForm.includeAiMemory,
    },
    '已触发 common 同机镜像同步',
  );
}

async function handleTriggerWindowsArchive() {
  if (!windowsPathValidation.value.valid) {
    message.warning(
      windowsPathValidation.value.error || '请输入有效的 Windows 归档目录',
    );
    return;
  }
  await executeTrigger(
    'windows',
    {
      targets: ['WINDOWS_ARCHIVE'],
      windowsArchivePath: configForm.windowsArchivePath?.trim(),
      windowsArchiveKeepCount: configForm.windowsArchiveKeepCount,
      includeAiMemory: configForm.includeAiMemory,
    },
    '已触发 Windows 目录归档',
  );
}

async function handleTriggerRemovable() {
  if (!selectedRemovableMountPath.value) {
    message.warning('请先选择目标移动介质盘符');
    return;
  }
  if (selectedRemovableDrive.value && !selectedRemovableDrive.value.writable) {
    message.error('当前所选盘符不可写，请检查写保护或挂载权限');
    return;
  }
  const subdir = configForm.removableSubdir?.trim() || DEFAULT_REMOVABLE_SUBDIR;
  await executeTrigger(
    'removable',
    {
      targets: ['REMOVABLE_MEDIA'],
      removableMountPath: selectedRemovableMountPath.value,
      removableSubdir: subdir,
      includeAiMemory: configForm.includeAiMemory,
    },
    '已触发移动介质离线冷备',
  );
}

function openRefreshDevModal() {
  refreshDevConfirmText.value = '';
  refreshDevSyncMinio.value = true;
  refreshDevModalOpen.value = true;
}

async function handleConfirmRefreshDev() {
  if (!isRefreshDevConfirmValid(refreshDevConfirmText.value)) {
    message.warning(`请输入 ${REFRESH_DEV_CONFIRM_TEXT} 以确认覆盖 dev 主库`);
    return;
  }
  refreshingDev.value = true;
  try {
    const createdRun = await refreshDevFromMirror({
      confirmText: refreshDevConfirmText.value.trim(),
      syncMinio: refreshDevSyncMinio.value,
    });
    refreshDevModalOpen.value = false;
    message.success(
      `已启动 dev 主库刷新任务（${shortRunId(createdRun.runId)}），完成后请重启本地 dev 后端。`,
    );
    await Promise.all([loadStatus(false), loadRuns()]);
  } finally {
    refreshingDev.value = false;
  }
}

function openRunDetail(record: ErpBackupApi.BackupRun) {
  runDetailDrawerApi
    .setData({
      runId: record.runId,
      initialRun: record,
      canVerify: featureEnabled.value && runnerOnline.value,
    })
    .open();
}

function formatDriveOptionLabel(drive: ErpBackupApi.DriveInfo): string {
  const letter = drive.letter.replaceAll(':', '').toUpperCase();
  const label = drive.label ? ` (${drive.label})` : '';
  return `${letter}:${label} · 可用 ${formatBytes(drive.freeBytes)} / ${formatBytes(drive.totalBytes)}`;
}

onMounted(async () => {
  await loadStatus(true);
  if (!shouldLoadBackupRunnerData(status.value)) {
    return;
  }
  await Promise.all([loadDrives(), loadRuns()]);
});

onBeforeUnmount(() => {
  stopPolling();
});
</script>

<template>
  <Page>
    <RunDetailDrawer />

    <div class="flex flex-col gap-4">
      <!-- 1. 顶部环境与运行状态栏 -->
      <Card size="small">
        <Spin :spinning="statusLoading && !status">
          <div class="flex flex-wrap items-center justify-between gap-3">
            <div class="flex flex-wrap items-center gap-2">
              <span class="text-base font-medium text-foreground">
                数据备份与镜像同步
              </span>
              <Tag
                :color="
                  (status?.environment || '').toUpperCase() === 'PROD'
                    ? 'volcano'
                    : 'blue'
                "
              >
                {{
                  status
                    ? (status.environment || 'DEV').toUpperCase()
                    : '检测中'
                }}
              </Tag>
              <Tag
                :color="
                  !status ? 'default' : featureEnabled ? 'success' : 'default'
                "
              >
                {{
                  !status
                    ? '检测中'
                    : featureEnabled
                      ? '功能已启用'
                      : '默认关闭'
                }}
              </Tag>
              <Tag
                :color="
                  !status ? 'default' : runnerOnline ? 'success' : 'error'
                "
              >
                <Badge
                  :status="
                    !status ? 'default' : runnerOnline ? 'success' : 'error'
                  "
                  class="mr-1"
                />
                WSL Runner
                {{
                  !status ? '检测中' : runnerOnline ? '在线' : '离线'
                }}
                <template v-if="runnerOnline && status?.runnerVersion">
                  （{{ status.runnerVersion }}）
                </template>
              </Tag>
            </div>

            <div class="flex flex-wrap items-center gap-4 text-xs text-muted-foreground">
              <span>
                源 Flyway：
                <strong class="font-mono text-foreground">
                  {{ sourceFlywayVersion }}
                </strong>
              </span>
              <span>
                上次成功：
                <strong class="text-foreground">
                  {{
                    formatDateTime(
                      status?.lastSuccessRun?.finishedAt ||
                        status?.lastSuccessRun?.startedAt,
                    ) || '-'
                  }}
                </strong>
              </span>
              <span>
                下次计划：
                <strong class="text-foreground">
                  {{ formatDateTime(status?.nextScheduledAt) || '-' }}
                </strong>
              </span>
              <Button
                size="small"
                :loading="statusLoading || runsLoading || drivesLoading"
                @click="handleRefreshAll(false)"
              >
                刷新状态
              </Button>
            </div>
          </div>
        </Spin>
      </Card>

      <!-- 状态告警区 -->
      <Alert
        v-if="status && !featureEnabled"
        type="warning"
        show-icon
        message="备份功能当前处于关闭状态，所有写入与触发操作已锁定"
        :description="
          status.disabledReason ||
          '该环境未开启数据备份开关。请在确认部署边界后由运维开启并重启服务。'
        "
      />
      <Alert
        v-if="status && featureEnabled && !runnerOnline"
        type="error"
        show-icon
        message="WSL Runner 离线，无法执行备份、策略同步或完整性校验"
        :description="
          status.runnerMessage ||
          '请检查宿主机 WSL 备份 Runner 服务状态与连接配置。'
        "
      />
      <Alert
        v-if="status && isStaleAlertVisible"
        type="error"
        show-icon
        message="定时备份已逾期 / 错过窗口，系统不自动补跑，请手动点击执行"
        :description="staleAlertDescription"
      />

      <!-- 2. 定时备份策略卡片 -->
      <Card title="定时备份策略" size="small">
        <template #extra>
          <div class="flex flex-wrap items-center gap-2">
            <Button
              v-access:code="['erp:backup:run']"
              :disabled="!canTriggerRun || enabledScheduledTargets.length === 0"
              :loading="triggeringAction === 'scheduled'"
              @click="handleTriggerScheduledTargets"
            >
              立即执行已启用定时目标
            </Button>
            <Button
              v-access:code="['erp:backup:config']"
              type="primary"
              :disabled="!canSaveConfig"
              :loading="savingConfig"
              @click="handleSaveConfig"
            >
              保存策略
            </Button>
          </div>
        </template>

        <Form layout="inline" class="flex flex-wrap items-center gap-y-3">
          <Form.Item label="启用定时同步">
            <Switch
              v-model:checked="configForm.scheduleEnabled"
              :disabled="!canEditConfig"
              checked-children="开"
              un-checked-children="关"
            />
          </Form.Item>

          <Form.Item label="频率">
            <Select
              v-model:value="configForm.scheduleFrequency"
              :disabled="!canEditConfig"
              :options="SCHEDULE_FREQUENCY_OPTIONS"
              class="w-28"
            />
          </Form.Item>

          <Form.Item
            v-if="configForm.scheduleFrequency === 'WEEKLY'"
            label="星期"
          >
            <Select
              v-model:value="configForm.scheduleDayOfWeek"
              :disabled="!canEditConfig"
              :options="DAY_OF_WEEK_OPTIONS"
              class="w-24"
            />
          </Form.Item>

          <Form.Item
            v-if="
              configForm.scheduleFrequency === 'DAILY' ||
              configForm.scheduleFrequency === 'WEEKLY'
            "
            label="执行时间"
          >
            <TimePicker
              v-model:value="configForm.scheduleTime"
              :disabled="!canEditConfig"
              value-format="HH:mm"
              format="HH:mm"
              :allow-clear="false"
              class="w-28"
            />
          </Form.Item>

          <Form.Item
            v-if="configForm.scheduleFrequency === 'INTERVAL_HOURS'"
            label="间隔小时"
          >
            <InputNumber
              v-model:value="configForm.scheduleIntervalHours"
              :disabled="!canEditConfig"
              :min="1"
              :max="168"
              addon-after="h"
              class="w-28"
            />
          </Form.Item>

          <Form.Item label="逾期告警阈值">
            <InputNumber
              v-model:value="configForm.staleThresholdHours"
              :disabled="!canEditConfig"
              :min="1"
              :max="720"
              addon-after="小时"
              class="w-32"
            />
          </Form.Item>

          <Form.Item label="顺带归档项目记忆 /data/ai-memory">
            <Switch
              v-model:checked="configForm.includeAiMemory"
              :disabled="!canEditConfig"
              checked-children="是"
              un-checked-children="否"
            />
          </Form.Item>
        </Form>
      </Card>

      <!-- 3. 三列目标卡片 -->
      <div class="grid grid-cols-1 gap-4 lg:grid-cols-3">
        <!-- Card 1: common 同机镜像热备 -->
        <Card title="common 同机镜像热备（双库分离）" size="small" class="flex flex-col">
          <template #extra>
            <Tag
              :color="status?.commonMirrorInfo?.exists ? 'success' : 'default'"
            >
              {{ status?.commonMirrorInfo?.exists ? '镜像已就绪' : '未初始化' }}
            </Tag>
          </template>

          <div class="flex flex-1 flex-col justify-between gap-4">
            <div class="flex flex-col gap-3">
              <div
                class="rounded-md border border-border bg-muted/30 p-3 text-xs leading-6"
              >
                <div class="flex items-center justify-between gap-2">
                  <span class="text-muted-foreground">镜像库</span>
                  <span class="font-mono font-medium">
                    {{
                      status?.commonMirrorInfo?.databaseName ||
                      'my_workbench_prod_mirror'
                    }}
                  </span>
                </div>
                <div class="flex items-center justify-between gap-2">
                  <span class="text-muted-foreground">镜像桶</span>
                  <span class="font-mono font-medium">
                    {{
                      status?.commonMirrorInfo?.bucketName ||
                      'my-workbench-prod-mirror'
                    }}
                  </span>
                </div>
                <div class="flex items-center justify-between gap-2">
                  <span class="text-muted-foreground">Flyway 版本</span>
                  <span class="font-mono">
                    {{
                      status?.commonMirrorInfo?.flywayVersion
                        ? `V${status.commonMirrorInfo.flywayVersion.replace(/^V/i, '')}`
                        : '-'
                    }}
                  </span>
                </div>
                <div class="flex items-center justify-between gap-2">
                  <span class="text-muted-foreground">表 / 活跃附件 / 对象</span>
                  <span>
                    {{ status?.commonMirrorInfo?.tableCount ?? '-' }} /
                    {{ status?.commonMirrorInfo?.activeFileCount ?? '-' }} /
                    {{ status?.commonMirrorInfo?.minioObjectCount ?? '-' }}
                  </span>
                </div>
                <div class="flex items-center justify-between gap-2">
                  <span class="text-muted-foreground">上次同步</span>
                  <span>
                    {{
                      formatDateTime(status?.commonMirrorInfo?.lastSyncedAt) ||
                      '-'
                    }}
                  </span>
                </div>
              </div>

              <div class="flex flex-col gap-2 text-sm">
                <div class="flex items-center justify-between">
                  <span>纳入定时同步</span>
                  <Switch
                    v-model:checked="configForm.commonMirrorEnabled"
                    :disabled="!canEditConfig"
                  />
                </div>
                <div class="flex items-center justify-between">
                  <span>同步 MinIO 附件镜像桶</span>
                  <Switch
                    v-model:checked="configForm.commonMirrorSyncMinio"
                    :disabled="!canEditConfig"
                  />
                </div>
              </div>
            </div>

            <div class="flex flex-wrap gap-2 border-t border-border pt-3">
              <Button
                v-access:code="['erp:backup:run']"
                type="primary"
                :disabled="!canTriggerRun"
                :loading="triggeringAction === 'common'"
                @click="handleTriggerCommonMirror"
              >
                立即同步镜像
              </Button>
              <Button
                v-if="status?.allowDevRefresh && hasRefreshDevPermission"
                danger
                :disabled="!canRefreshDev"
                @click="openRefreshDevModal"
              >
                从镜像库刷新 dev 主库
              </Button>
            </div>
          </div>
        </Card>

        <!-- Card 2: Windows 指定目录归档 -->
        <Card title="Windows 指定目录归档（可选）" size="small" class="flex flex-col">
          <template #extra>
            <Tag :color="configForm.windowsArchiveEnabled ? 'blue' : 'default'">
              {{ configForm.windowsArchiveEnabled ? '已纳入定时' : '仅手动/未启用' }}
            </Tag>
          </template>

          <div class="flex flex-1 flex-col justify-between gap-4">
            <div class="flex flex-col gap-3">
              <div class="flex items-center justify-between text-sm">
                <span>纳入定时归档</span>
                <Switch
                  v-model:checked="configForm.windowsArchiveEnabled"
                  :disabled="!canEditConfig"
                />
              </div>

              <div class="flex flex-col gap-1">
                <span class="text-xs text-muted-foreground">快捷选择盘符</span>
                <Select
                  :value="selectedArchiveDriveMount"
                  allow-clear
                  placeholder="选择盘符自动填入路径"
                  :disabled="!canEditConfig"
                  :loading="drivesLoading"
                  @change="
                    (val) =>
                      handleQuickDriveSelect(
                        typeof val === 'string' ? val : undefined,
                      )
                  "
                >
                  <Select.Option
                    v-for="drive in drives"
                    :key="drive.mountPath"
                    :value="drive.mountPath"
                  >
                    <div class="flex items-center justify-between gap-2">
                      <span class="truncate">
                        {{ formatDriveOptionLabel(drive) }}
                      </span>
                      <Tag
                        v-if="drive.systemDrive"
                        color="warning"
                        class="mr-0 text-[11px]"
                      >
                        系统盘
                      </Tag>
                    </div>
                  </Select.Option>
                </Select>
              </div>

              <div class="flex flex-col gap-1">
                <span class="text-xs text-muted-foreground">
                  归档路径（支持 D:\workbench-backups 或 /mnt/d/workbench-backups）
                </span>
                <Input
                  v-model:value="configForm.windowsArchivePath"
                  :disabled="!canEditConfig"
                  placeholder="D:\workbench-backups"
                  class="font-mono text-xs"
                />
                <div
                  v-if="
                    configForm.windowsArchivePath &&
                    !windowsPathValidation.valid
                  "
                  class="text-xs text-red-500"
                >
                  {{ windowsPathValidation.error }}
                </div>
                <div
                  v-else-if="matchedArchiveDrive"
                  class="flex flex-wrap items-center gap-1.5 text-xs text-muted-foreground"
                >
                  <span>
                    剩余空间：{{ formatBytes(matchedArchiveDrive.freeBytes) }} /
                    {{ formatBytes(matchedArchiveDrive.totalBytes) }}
                  </span>
                  <Tag
                    v-if="matchedArchiveDrive.systemDrive"
                    color="warning"
                    class="mr-0 text-[11px]"
                  >
                    系统盘 C: 不推荐长期存放备份
                  </Tag>
                  <Tag
                    v-if="!matchedArchiveDrive.writable"
                    color="error"
                    class="mr-0 text-[11px]"
                  >
                    只读
                  </Tag>
                </div>
              </div>

              <div class="flex items-center justify-between gap-2 text-sm">
                <Tooltip title="0 = 永久保留，大于 0 时归档后自动清理超出数量的旧快照">
                  <span class="cursor-help border-b border-dashed border-muted-foreground">
                    保留份数（0 = 永久保留）
                  </span>
                </Tooltip>
                <InputNumber
                  v-model:value="configForm.windowsArchiveKeepCount"
                  :disabled="!canEditConfig"
                  :min="0"
                  :max="365"
                  class="w-24"
                />
              </div>
            </div>

            <div class="flex flex-wrap gap-2 border-t border-border pt-3">
              <Button
                v-access:code="['erp:backup:run']"
                type="primary"
                :disabled="!canTriggerRun || !windowsPathValidation.valid"
                :loading="triggeringAction === 'windows'"
                @click="handleTriggerWindowsArchive"
              >
                立即归档到 Windows 目录
              </Button>
            </div>
          </div>
        </Card>

        <!-- Card 3: 移动介质离线冷备 -->
        <Card title="移动介质离线冷备（仅手动）" size="small" class="flex flex-col">
          <template #extra>
            <Tag color="purple">仅手动触发 · 不参与定时</Tag>
          </template>

          <div class="flex flex-1 flex-col justify-between gap-4">
            <div class="flex flex-col gap-3">
              <div class="flex items-center justify-between gap-2">
                <span class="text-xs text-muted-foreground">目标盘符</span>
                <Button
                  size="small"
                  :loading="drivesLoading"
                  @click="loadDrives"
                >
                  刷新盘符
                </Button>
              </div>

              <Select
                v-model:value="selectedRemovableMountPath"
                placeholder="请选择移动硬盘 / U 盘盘符"
                :loading="drivesLoading"
                :disabled="!featureEnabled || !runnerOnline"
              >
                <Select.Option
                  v-for="drive in drives"
                  :key="drive.mountPath"
                  :value="drive.mountPath"
                >
                  <div class="flex items-center justify-between gap-1.5">
                    <span class="truncate text-xs">
                      {{ formatDriveOptionLabel(drive) }}
                    </span>
                    <span class="flex shrink-0 items-center gap-1">
                      <Tag
                        :color="drive.writable ? 'success' : 'error'"
                        class="mr-0 text-[11px]"
                      >
                        {{ drive.writable ? '可写' : '只读' }}
                      </Tag>
                      <Tag
                        v-if="drive.systemDrive"
                        color="warning"
                        class="mr-0 text-[11px]"
                      >
                        系统盘
                      </Tag>
                    </span>
                  </div>
                </Select.Option>
              </Select>

              <Alert
                v-if="selectedRemovableDrive?.systemDrive"
                type="warning"
                show-icon
                message="当前选中为系统盘，建议改选外部移动介质。"
              />
              <Alert
                v-else-if="
                  selectedRemovableDrive && !selectedRemovableDrive.writable
                "
                type="error"
                show-icon
                message="当前所选盘符为只读，无法写入冷备快照。"
              />

              <div class="flex flex-col gap-1">
                <span class="text-xs text-muted-foreground">介质内子目录名称</span>
                <Input
                  v-model:value="configForm.removableSubdir"
                  :disabled="!canEditConfig"
                  placeholder="workbench-cold-backups"
                  class="font-mono text-xs"
                />
              </div>
            </div>

            <div class="flex flex-wrap gap-2 border-t border-border pt-3">
              <Popconfirm
                title="写入期间及 SHA-256 回读校验完成前请勿拔出移动介质，确认开始同步吗？"
                ok-text="确认开始"
                cancel-text="取消"
                :disabled="
                  !canTriggerRun ||
                  !selectedRemovableMountPath ||
                  (selectedRemovableDrive ? !selectedRemovableDrive.writable : false)
                "
                @confirm="handleTriggerRemovable"
              >
                <Button
                  v-access:code="['erp:backup:run']"
                  type="primary"
                  :disabled="
                    !canTriggerRun ||
                    !selectedRemovableMountPath ||
                    (selectedRemovableDrive ? !selectedRemovableDrive.writable : false)
                  "
                  :loading="triggeringAction === 'removable'"
                >
                  同步到移动介质
                </Button>
              </Popconfirm>
            </div>
          </div>
        </Card>
      </div>

      <!-- 4. 当前活跃任务实时进度 -->
      <Card
        v-if="status?.activeRun"
        size="small"
        :title="`当前任务进度 · ${shortRunId(status.activeRun.runId)}`"
      >
        <template #extra>
          <div class="flex items-center gap-2">
            <Tag :color="getRunStatusMeta(status.activeRun.status).color">
              {{ getRunStatusMeta(status.activeRun.status).label }}
            </Tag>
            <Tag v-if="isRunActive" color="processing">每 2 秒自动刷新</Tag>
            <Button size="small" @click="openRunDetail(status.activeRun)">
              查看详情
            </Button>
          </div>
        </template>

        <div class="flex flex-col gap-3">
          <div class="flex flex-wrap items-center gap-4 text-xs text-muted-foreground">
            <span>类型：{{ getRunTypeLabel(status.activeRun.runType) }}</span>
            <span>
              快照戳：
              <span class="font-mono text-foreground">
                {{ status.activeRun.snapshotStamp || '-' }}
              </span>
            </span>
            <span>
              开始时间：{{ formatDateTime(status.activeRun.startedAt) || '-' }}
            </span>
            <span>
              耗时：{{ formatDurationMs(status.activeRun.durationMs) }}
            </span>
            <span class="flex flex-wrap items-center gap-1">
              目标：
              <Tag
                v-for="target in status.activeRun.targets ?? []"
                :key="target"
                class="mr-0"
              >
                {{ getTargetLabel(target) }}
              </Tag>
            </span>
          </div>

          <Alert
            v-if="status.activeRun.errorMessage"
            type="error"
            show-icon
            :message="status.activeRun.errorMessage"
          />

          <Table
            size="small"
            bordered
            :pagination="false"
            :columns="activeRunStepColumns"
            :data-source="status.activeRun.steps ?? []"
            :row-key="(record: ErpBackupApi.StepLog) => record.stepKey"
            :locale="{ emptyText: '任务初始化中，等待步骤日志…' }"
          >
            <template #bodyCell="{ column, record }">
              <template v-if="column.dataIndex === 'status'">
                <Tag :color="getStepStatusMeta(record.status).color">
                  {{ getStepStatusMeta(record.status).label }}
                </Tag>
              </template>
              <template v-else-if="column.dataIndex === 'durationMs'">
                {{ formatDurationMs(record.durationMs) }}
              </template>
              <template v-else-if="column.dataIndex === 'message'">
                <span class="text-xs">{{ record.message || '-' }}</span>
              </template>
            </template>
          </Table>
        </div>
      </Card>

      <!-- 5. 备份运行历史表 -->
      <Card title="备份运行历史（最近 30 条）" size="small">
        <template #extra>
          <Button size="small" :loading="runsLoading" @click="loadRuns">
            刷新列表
          </Button>
        </template>

        <Table
          size="small"
          bordered
          :loading="runsLoading"
          :columns="historyColumns"
          :data-source="runs"
          :scroll="{ x: 1320 }"
          :pagination="{ pageSize: 10, showSizeChanger: true }"
          :row-key="(record: ErpBackupApi.BackupRun) => record.runId"
          :locale="{ emptyText: '暂无备份运行记录' }"
        >
          <template #bodyCell="{ column, record }">
            <template v-if="column.dataIndex === 'runId'">
              <Tooltip :title="record.runId">
                <span class="font-mono text-xs">
                  {{ shortRunId(record.runId) }}
                </span>
              </Tooltip>
            </template>
            <template v-else-if="column.dataIndex === 'runType'">
              <Tag color="blue">{{ getRunTypeLabel(record.runType) }}</Tag>
            </template>
            <template v-else-if="column.dataIndex === 'snapshotStamp'">
              <span class="font-mono text-xs">
                {{ record.snapshotStamp || '-' }}
              </span>
            </template>
            <template v-else-if="column.dataIndex === 'status'">
              <Tag :color="getRunStatusMeta(record.status).color">
                {{ getRunStatusMeta(record.status).label }}
              </Tag>
            </template>
            <template v-else-if="column.dataIndex === 'sourceFlywayVersion'">
              <span v-if="record.sourceFlywayVersion" class="font-mono text-xs">
                V{{ record.sourceFlywayVersion.replace(/^V/i, '') }}
              </span>
              <span v-else>-</span>
            </template>
            <template v-else-if="column.key === 'assets'">
              <span class="text-xs">
                DB {{ formatBytes(record.pgDumpBytes) }} / MinIO
                {{ formatBytes(record.minioTotalBytes) }} / 记忆
                {{ formatBytes(record.aiMemoryTotalBytes) }}
              </span>
            </template>
            <template v-else-if="column.key === 'crossStore'">
              <Tooltip :title="record.crossStoreCheck?.message || ''">
                <Tag :color="getCrossStoreBadge(record.crossStoreCheck).color">
                  {{ getCrossStoreBadge(record.crossStoreCheck).label }}
                </Tag>
              </Tooltip>
            </template>
            <template v-else-if="column.dataIndex === 'durationMs'">
              {{ formatDurationMs(record.durationMs) }}
            </template>
            <template v-else-if="column.dataIndex === 'startedAt'">
              {{ formatDateTime(record.startedAt) || '-' }}
            </template>
            <template v-else-if="column.key === 'action'">
              <Button
                size="small"
                type="link"
                @click="openRunDetail(record as ErpBackupApi.BackupRun)"
              >
                详情
              </Button>
            </template>
          </template>
        </Table>
      </Card>
    </div>

    <!-- 从镜像库刷新 dev 主库确认弹窗 -->
    <Modal
      v-model:open="refreshDevModalOpen"
      title="从 common 镜像库刷新 dev 主库"
      :confirm-loading="refreshingDev"
      ok-text="确认覆盖 dev 主库"
      :ok-button-props="{
        danger: true,
        disabled: !isRefreshDevConfirmValid(refreshDevConfirmText),
      }"
      @ok="handleConfirmRefreshDev"
    >
      <div class="flex flex-col gap-3 pt-2">
        <Alert
          type="warning"
          show-icon
          message="高危操作：将使用 common 镜像库覆盖当前本地 dev 主库数据"
          description="操作完成后请务必重启本地 dev 后端以清理缓存与连接池状态；如涉及新加密配置，请保持 AI_CRYPTO_KEY 一致。"
        />
        <Checkbox v-model:checked="refreshDevSyncMinio">
          同时同步 MinIO 镜像桶到本地 dev 桶
        </Checkbox>
        <div class="flex flex-col gap-1">
          <span class="text-xs text-muted-foreground">
            请输入
            <strong class="font-mono text-red-600">
              {{ REFRESH_DEV_CONFIRM_TEXT }}
            </strong>
            以确认操作：
          </span>
          <Input
            v-model:value="refreshDevConfirmText"
            :placeholder="`输入 ${REFRESH_DEV_CONFIRM_TEXT}`"
            class="font-mono"
          />
        </div>
      </div>
    </Modal>
  </Page>
</template>
