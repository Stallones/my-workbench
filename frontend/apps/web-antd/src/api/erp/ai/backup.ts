import { requestClient } from '#/api/request';

export namespace ErpBackupApi {
  /** 定时备份频率 */
  export type ScheduleFrequency = 'DAILY' | 'INTERVAL_HOURS' | 'WEEKLY';

  /** 备份任务状态 */
  export type RunStatus = 'FAILED' | 'RUNNING' | 'SUCCESS';

  /** 单步执行状态 */
  export type StepStatus =
    | 'FAILED'
    | 'PENDING'
    | 'RUNNING'
    | 'SKIPPED'
    | 'SUCCESS';

  /** 备份/同步目标类型 */
  export type TargetType =
    | 'COMMON_MIRROR'
    | 'DEV_REFRESH'
    | 'REMOVABLE_MEDIA'
    | 'WINDOWS_ARCHIVE';

  /** 备份策略配置 */
  export interface BackupConfig {
    scheduleEnabled: boolean;
    scheduleFrequency: ScheduleFrequency;
    scheduleTime: string;
    scheduleDayOfWeek?: number;
    scheduleIntervalHours?: number;
    staleThresholdHours: number;
    includeAiMemory: boolean;
    commonMirrorEnabled: boolean;
    commonMirrorSyncMinio: boolean;
    windowsArchiveEnabled: boolean;
    windowsArchivePath?: string;
    windowsArchiveKeepCount: number;
    removableSubdir?: string;
  }

  /** 宿主机/移动介质盘符信息 */
  export interface DriveInfo {
    letter: string;
    mountPath: string;
    windowsPath: string;
    fsType: string;
    totalBytes: number;
    freeBytes: number;
    writable: boolean;
    systemDrive: boolean;
    label?: string;
  }

  /** 单步执行日志 */
  export interface StepLog {
    stepKey: string;
    stepName: string;
    status: StepStatus;
    startedAt?: string;
    finishedAt?: string;
    durationMs?: number;
    message?: string;
  }

  /** 单个目标执行结果 */
  export interface TargetResult {
    target: TargetType;
    status: RunStatus;
    destination?: string;
    snapshotStamp?: string;
    bytesWritten?: number;
    verified?: boolean;
    sha256Summary?: string;
    prunedCount?: number;
    message?: string;
  }

  /** 跨库一致性校验结果（PostgreSQL ↔ MinIO） */
  export interface CrossStoreCheck {
    checked: boolean;
    passed: boolean;
    dbActiveFileCount: number;
    minioObjectCount: number;
    missingObjects?: string[];
    extraObjectsCount?: number;
    message?: string;
  }

  /** 备份/同步运行记录 */
  export interface BackupRun {
    runId: string;
    runType: string;
    status: RunStatus;
    triggeredBy?: string;
    targets?: TargetType[];
    snapshotStamp?: string;
    startedAt?: string;
    finishedAt?: string;
    durationMs?: number;
    sourceFlywayVersion?: string;
    pgDumpBytes?: number;
    minioObjectCount?: number;
    minioTotalBytes?: number;
    aiMemoryFileCount?: number;
    aiMemoryTotalBytes?: number;
    crossStoreCheck?: CrossStoreCheck;
    targetResults?: TargetResult[];
    steps?: StepLog[];
    errorMessage?: string;
    recoveryReminders?: string[];
  }

  /** common 同机镜像状态 */
  export interface CommonMirrorInfo {
    exists: boolean;
    databaseName?: string;
    bucketName?: string;
    flywayVersion?: string;
    lastSyncedAt?: string;
    tableCount?: number;
    activeFileCount?: number;
    minioObjectCount?: number;
  }

  /** 备份系统总览状态 */
  export interface BackupStatus {
    featureEnabled: boolean;
    environment?: string;
    allowDevRefresh: boolean;
    disabledReason?: string;
    runnerOnline: boolean;
    runnerVersion?: string;
    runnerMessage?: string;
    stale: boolean;
    staleReason?: string;
    missedScheduleWindow: boolean;
    hoursSinceLastSuccess?: number;
    nextScheduledAt?: string;
    activeRun?: BackupRun | null;
    lastSuccessRun?: BackupRun | null;
    commonMirrorInfo?: CommonMirrorInfo | null;
    config: BackupConfig;
  }

  /** 手动触发备份请求 */
  export interface BackupRunTriggerReq {
    targets: TargetType[];
    windowsArchivePath?: string;
    windowsArchiveKeepCount?: number;
    removableMountPath?: string;
    removableSubdir?: string;
    includeAiMemory?: boolean;
  }

  /** 从镜像库刷新 dev 主库请求 */
  export interface BackupDevRefreshReq {
    confirmText: string;
    syncMinio?: boolean;
  }

  /** 快照完整性校验请求 */
  export interface BackupVerifyReq {
    snapshotPath: string;
  }

  /** 快照完整性校验响应 */
  export interface BackupVerifyResp {
    valid: boolean;
    snapshotPath: string;
    checkedFiles: number;
    mismatchedFiles?: string[];
    missingFiles?: string[];
    pgTocValid: boolean;
    pgTocEntries?: number;
    message?: string;
    verifiedAt?: string;
  }
}

/** 查询备份系统当前状态、镜像信息与策略 */
export function getBackupStatus() {
  return requestClient.get<ErpBackupApi.BackupStatus>('/erp/ai/backup/status');
}

/** 查询可用 Windows 盘符与移动介质 */
export function getBackupDrives() {
  return requestClient.get<ErpBackupApi.DriveInfo[]>('/erp/ai/backup/drives');
}

/** 更新定时与目标策略配置 */
export function updateBackupConfig(data: ErpBackupApi.BackupConfig) {
  return requestClient.put<ErpBackupApi.BackupConfig>(
    '/erp/ai/backup/config',
    data,
  );
}

/** 手动触发一次备份/同步任务 */
export function triggerBackupRun(data: ErpBackupApi.BackupRunTriggerReq) {
  return requestClient.post<ErpBackupApi.BackupRun>('/erp/ai/backup/run', data, {
    timeout: 60_000,
  });
}

/** 从 common 镜像库刷新本地 dev 主库 */
export function refreshDevFromMirror(data: ErpBackupApi.BackupDevRefreshReq) {
  return requestClient.post<ErpBackupApi.BackupRun>(
    '/erp/ai/backup/refresh-dev',
    data,
    { timeout: 60_000 },
  );
}

/** 查询最近备份运行记录列表 */
export function getBackupRuns(limit = 30) {
  return requestClient.get<ErpBackupApi.BackupRun[]>('/erp/ai/backup/runs', {
    params: { limit },
  });
}

/** 查询单次备份运行记录详情 */
export function getBackupRunDetail(runId: string) {
  return requestClient.get<ErpBackupApi.BackupRun>(
    `/erp/ai/backup/runs/${encodeURIComponent(runId)}`,
  );
}

/** 校验指定快照目录的 SHA-256 清单与 pg_restore TOC */
export function verifyBackupSnapshot(data: ErpBackupApi.BackupVerifyReq) {
  return requestClient.post<ErpBackupApi.BackupVerifyResp>(
    '/erp/ai/backup/verify',
    data,
    { timeout: 120_000 },
  );
}
