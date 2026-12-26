import type { ErpBackupApi } from '#/api/erp/ai/backup';

export const REFRESH_DEV_CONFIRM_TEXT = 'REFRESH_DEV';

export const DEFAULT_WINDOWS_ARCHIVE_SUBDIR = 'workbench-backups';

export const DEFAULT_REMOVABLE_SUBDIR = 'workbench-cold-backups';

export const SCHEDULE_FREQUENCY_OPTIONS: Array<{
  label: string;
  value: ErpBackupApi.ScheduleFrequency;
}> = [
  { label: '每日', value: 'DAILY' },
  { label: '每周', value: 'WEEKLY' },
  { label: '间隔小时', value: 'INTERVAL_HOURS' },
];

export const DAY_OF_WEEK_OPTIONS: Array<{ label: string; value: number }> = [
  { label: '周一', value: 1 },
  { label: '周二', value: 2 },
  { label: '周三', value: 3 },
  { label: '周四', value: 4 },
  { label: '周五', value: 5 },
  { label: '周六', value: 6 },
  { label: '周日', value: 7 },
];

export function createDefaultBackupConfig(): ErpBackupApi.BackupConfig {
  return {
    scheduleEnabled: false,
    scheduleFrequency: 'DAILY',
    scheduleTime: '02:30',
    scheduleDayOfWeek: 7,
    scheduleIntervalHours: 24,
    staleThresholdHours: 26,
    includeAiMemory: true,
    commonMirrorEnabled: true,
    commonMirrorSyncMinio: true,
    windowsArchiveEnabled: false,
    windowsArchivePath: '',
    windowsArchiveKeepCount: 14,
    removableSubdir: DEFAULT_REMOVABLE_SUBDIR,
  };
}

export function formatBytes(bytes?: null | number): string {
  if (bytes === null || bytes === undefined || !Number.isFinite(bytes) || bytes <= 0) {
    return '0 B';
  }
  const units = ['B', 'KB', 'MB', 'GB', 'TB'];
  let value = bytes;
  let unitIndex = 0;
  while (value >= 1024 && unitIndex < units.length - 1) {
    value /= 1024;
    unitIndex += 1;
  }
  if (unitIndex === 0) {
    return `${Math.round(value)} B`;
  }
  const decimals = unitIndex === 1 ? 1 : 2;
  return `${value.toFixed(decimals)} ${units[unitIndex]}`;
}

export function formatDurationMs(durationMs?: null | number): string {
  if (
    durationMs === null ||
    durationMs === undefined ||
    !Number.isFinite(durationMs) ||
    durationMs < 0
  ) {
    return '-';
  }
  if (durationMs < 1000) {
    return `${Math.round(durationMs)} ms`;
  }
  const totalSeconds = Math.round(durationMs / 1000);
  if (totalSeconds < 60) {
    return `${(durationMs / 1000).toFixed(1)} 秒`;
  }
  const hours = Math.floor(totalSeconds / 3600);
  const minutes = Math.floor((totalSeconds % 3600) / 60);
  const seconds = totalSeconds % 60;
  if (hours === 0) {
    return seconds === 0 ? `${minutes} 分` : `${minutes} 分 ${seconds} 秒`;
  }
  return minutes === 0 ? `${hours} 时` : `${hours} 时 ${minutes} 分`;
}

export function getRunStatusMeta(status?: string): {
  color: string;
  label: string;
} {
  switch ((status || '').toUpperCase()) {
    case 'FAILED': {
      return { color: 'error', label: '失败' };
    }
    case 'RUNNING': {
      return { color: 'processing', label: '执行中' };
    }
    case 'SUCCESS': {
      return { color: 'success', label: '成功' };
    }
    default: {
      return { color: 'default', label: status || '未知' };
    }
  }
}

export function getRunTypeLabel(runType?: string): string {
  switch ((runType || '').toUpperCase()) {
    case 'DEV_REFRESH': {
      return '镜像刷新 DEV';
    }
    case 'MANUAL': {
      return '手动备份';
    }
    case 'SCHEDULED': {
      return '定时备份';
    }
    default: {
      return runType || '-';
    }
  }
}

export function getTargetLabel(target?: string): string {
  switch ((target || '').toUpperCase()) {
    case 'COMMON_MIRROR': {
      return 'common 同机镜像';
    }
    case 'DEV_REFRESH': {
      return '镜像刷新 dev 主库';
    }
    case 'REMOVABLE_MEDIA': {
      return '移动介质冷备';
    }
    case 'WINDOWS_ARCHIVE': {
      return 'Windows 目录归档';
    }
    default: {
      return target || '-';
    }
  }
}

export function getStepStatusMeta(status?: string): {
  color: string;
  label: string;
} {
  switch ((status || '').toUpperCase()) {
    case 'FAILED': {
      return { color: 'error', label: '失败' };
    }
    case 'PENDING': {
      return { color: 'default', label: '等待中' };
    }
    case 'RUNNING': {
      return { color: 'processing', label: '执行中' };
    }
    case 'SKIPPED': {
      return { color: 'default', label: '已跳过' };
    }
    case 'SUCCESS': {
      return { color: 'success', label: '成功' };
    }
    default: {
      return { color: 'default', label: status || '未知' };
    }
  }
}

function extractDriveLetter(rawPath: string): string | undefined {
  const trimmed = rawPath.trim();
  const winMatch = /^([A-Za-z]):(?:[\\/]|$)/.exec(trimmed);
  if (winMatch?.[1]) {
    return winMatch[1].toUpperCase();
  }
  const mntMatch = /^\/mnt\/([A-Za-z])(?:\/|$)/i.exec(trimmed);
  if (mntMatch?.[1]) {
    return mntMatch[1].toUpperCase();
  }
  return undefined;
}

export function findDriveForPath(
  rawPath: string | undefined,
  drives: ErpBackupApi.DriveInfo[],
): ErpBackupApi.DriveInfo | undefined {
  if (!rawPath || !rawPath.trim() || drives.length === 0) {
    return undefined;
  }
  const trimmed = rawPath.trim();
  const normalizedPosix = trimmed.replaceAll('\\', '/').replace(/\/+$/, '').toLowerCase();

  // Prefer exact/longest mountPath prefix match first (handles non-/mnt/X mounts too)
  const mountMatched = [...drives]
    .filter((drive) => Boolean(drive.mountPath))
    .toSorted((a, b) => b.mountPath.length - a.mountPath.length)
    .find((drive) => {
      const mount = drive.mountPath.replaceAll('\\', '/').replace(/\/+$/, '').toLowerCase();
      return normalizedPosix === mount || normalizedPosix.startsWith(`${mount}/`);
    });
  if (mountMatched) {
    return mountMatched;
  }

  const letter = extractDriveLetter(trimmed);
  if (!letter) {
    return undefined;
  }
  return drives.find((drive) => {
    const driveLetter = drive.letter.replaceAll(':', '').trim().toUpperCase();
    return driveLetter === letter;
  });
}

export function canMutateBackup(
  status:
    | null
    | Pick<ErpBackupApi.BackupStatus, 'activeRun' | 'featureEnabled' | 'runnerOnline'>
    | undefined,
  hasPermission: boolean,
): boolean {
  if (!hasPermission || !status) {
    return false;
  }
  if (!status.featureEnabled || !status.runnerOnline) {
    return false;
  }
  return status.activeRun?.status !== 'RUNNING';
}

export function shouldLoadBackupRunnerData(
  status:
    | null
    | Pick<ErpBackupApi.BackupStatus, 'featureEnabled' | 'runnerOnline'>
    | undefined,
): boolean {
  return Boolean(status?.featureEnabled && status?.runnerOnline);
}

export function validateWindowsPathInput(rawPath?: string): {
  error?: string;
  valid: boolean;
} {
  const trimmed = (rawPath ?? '').trim();
  if (!trimmed) {
    return {
      valid: false,
      error: '请输入 Windows 归档目录路径（如 D:\\workbench-backups 或 /mnt/d/workbench-backups）',
    };
  }
  if (trimmed.includes('://')) {
    return {
      valid: false,
      error: '仅支持本地盘符或 WSL 挂载路径，不支持网络 URL',
    };
  }
  const normalized = trimmed.replaceAll('\\', '/');
  const segments = normalized.split('/');
  if (segments.includes('..')) {
    return {
      valid: false,
      error: '路径中不能包含 ".." 上级目录跳转',
    };
  }

  const isWinPath = /^[A-Za-z]:\/.+/.test(normalized);
  const isWslMountPath = /^\/mnt\/[A-Za-z]\/.+/.test(normalized);
  if (!isWinPath && !isWslMountPath) {
    return {
      valid: false,
      error: '请填写包含子目录的 Windows 路径（如 D:\\workbench-backups）或 WSL 路径（如 /mnt/d/workbench-backups）',
    };
  }

  const body = isWinPath ? normalized.slice(3) : normalized.slice(7);
  const cleanedBody = body.replace(/\/+$/, '');
  if (!cleanedBody) {
    return {
      valid: false,
      error: '请指定具体归档子目录，避免直接写入盘符根目录',
    };
  }
  if (/[:*?"<>|\u0000-\u001F]/.test(cleanedBody)) {
    return {
      valid: false,
      error: '路径包含非法字符（不允许 : * ? " < > | 或控制字符）',
    };
  }

  return { valid: true };
}

export function isRefreshDevConfirmValid(confirmText?: string): boolean {
  return (confirmText ?? '').trim() === REFRESH_DEV_CONFIRM_TEXT;
}

export function shortRunId(runId?: string): string {
  if (!runId) {
    return '-';
  }
  return runId.length > 14 ? `${runId.slice(0, 14)}…` : runId;
}

export function getCrossStoreBadge(check?: ErpBackupApi.CrossStoreCheck): {
  color: string;
  label: string;
} {
  if (!check || !check.checked) {
    return { color: 'default', label: '未校验' };
  }
  if (check.passed) {
    return { color: 'success', label: '通过' };
  }
  const missingCount = check.missingObjects?.length ?? 0;
  return {
    color: 'error',
    label: missingCount > 0 ? `缺 ${missingCount} 个` : '不一致',
  };
}
