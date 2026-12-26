import type { ErpBackupApi } from '#/api/erp/ai/backup';

import { describe, expect, it } from 'vitest';

import {
  canMutateBackup,
  findDriveForPath,
  formatBytes,
  formatDurationMs,
  getCrossStoreBadge,
  getRunStatusMeta,
  getRunTypeLabel,
  getStepStatusMeta,
  getTargetLabel,
  isRefreshDevConfirmValid,
  shouldLoadBackupRunnerData,
  shortRunId,
  validateWindowsPathInput,
} from '../data';

const SAMPLE_DRIVES: ErpBackupApi.DriveInfo[] = [
  {
    letter: 'C:',
    mountPath: '/mnt/c',
    windowsPath: 'C:\\',
    fsType: '9p',
    totalBytes: 512 * 1024 ** 3,
    freeBytes: 120 * 1024 ** 3,
    writable: true,
    systemDrive: true,
    label: 'Windows',
  },
  {
    letter: 'D:',
    mountPath: '/mnt/d',
    windowsPath: 'D:\\',
    fsType: '9p',
    totalBytes: 2 * 1024 ** 4,
    freeBytes: 1.5 * 1024 ** 4,
    writable: true,
    systemDrive: false,
    label: 'Data',
  },
  {
    letter: 'E',
    mountPath: '/mnt/e',
    windowsPath: 'E:\\',
    fsType: '9p',
    totalBytes: 128 * 1024 ** 3,
    freeBytes: 100 * 1024 ** 3,
    writable: false,
    systemDrive: false,
    label: 'ColdUSB',
  },
];

describe('backup helpers', () => {
  it('formats byte sizes cleanly across units and invalid inputs', () => {
    expect(formatBytes(undefined)).toBe('0 B');
    expect(formatBytes(null)).toBe('0 B');
    expect(formatBytes(0)).toBe('0 B');
    expect(formatBytes(-42)).toBe('0 B');
    expect(formatBytes(Number.NaN)).toBe('0 B');
    expect(formatBytes(512)).toBe('512 B');
    expect(formatBytes(1024)).toBe('1.0 KB');
    expect(formatBytes(1536)).toBe('1.5 KB');
    expect(formatBytes(5 * 1024 ** 2)).toBe('5.00 MB');
    expect(formatBytes(2.5 * 1024 ** 3)).toBe('2.50 GB');
    expect(formatBytes(1.25 * 1024 ** 4)).toBe('1.25 TB');
  });

  it('formats durations across ms, seconds, minutes, and hours', () => {
    expect(formatDurationMs(undefined)).toBe('-');
    expect(formatDurationMs(null)).toBe('-');
    expect(formatDurationMs(-5)).toBe('-');
    expect(formatDurationMs(420)).toBe('420 ms');
    expect(formatDurationMs(1500)).toBe('1.5 秒');
    expect(formatDurationMs(60_000)).toBe('1 分');
    expect(formatDurationMs(125_000)).toBe('2 分 5 秒');
    expect(formatDurationMs(3_600_000)).toBe('1 时');
    expect(formatDurationMs(3_780_000)).toBe('1 时 3 分');
  });

  it('maps run status, run type, target, and step status metadata', () => {
    expect(getRunStatusMeta('SUCCESS')).toEqual({
      color: 'success',
      label: '成功',
    });
    expect(getRunStatusMeta('RUNNING')).toEqual({
      color: 'processing',
      label: '执行中',
    });
    expect(getRunStatusMeta('FAILED')).toEqual({
      color: 'error',
      label: '失败',
    });
    expect(getRunStatusMeta('OTHER')).toEqual({
      color: 'default',
      label: 'OTHER',
    });

    expect(getRunTypeLabel('SCHEDULED')).toBe('定时备份');
    expect(getRunTypeLabel('MANUAL')).toBe('手动备份');
    expect(getRunTypeLabel('DEV_REFRESH')).toBe('镜像刷新 DEV');
    expect(getRunTypeLabel('CUSTOM')).toBe('CUSTOM');

    expect(getTargetLabel('COMMON_MIRROR')).toBe('common 同机镜像');
    expect(getTargetLabel('WINDOWS_ARCHIVE')).toBe('Windows 目录归档');
    expect(getTargetLabel('REMOVABLE_MEDIA')).toBe('移动介质冷备');
    expect(getTargetLabel('DEV_REFRESH')).toBe('镜像刷新 dev 主库');
    expect(getTargetLabel('UNKNOWN')).toBe('UNKNOWN');

    expect(getStepStatusMeta('PENDING').label).toBe('等待中');
    expect(getStepStatusMeta('RUNNING').color).toBe('processing');
    expect(getStepStatusMeta('SUCCESS').color).toBe('success');
    expect(getStepStatusMeta('SKIPPED').label).toBe('已跳过');
    expect(getStepStatusMeta('FAILED').color).toBe('error');
  });

  it('matches drives from Windows paths, lowercase paths, and WSL mount paths', () => {
    expect(findDriveForPath('D:\\workbench-backups', SAMPLE_DRIVES)?.letter).toBe(
      'D:',
    );
    expect(findDriveForPath('c:/backups/test', SAMPLE_DRIVES)?.systemDrive).toBe(
      true,
    );
    expect(
      findDriveForPath('/mnt/e/workbench-cold-backups', SAMPLE_DRIVES)?.writable,
    ).toBe(false);
    expect(findDriveForPath('/mnt/d', SAMPLE_DRIVES)?.letter).toBe('D:');
    expect(findDriveForPath('Z:\\missing', SAMPLE_DRIVES)).toBeUndefined();
    expect(findDriveForPath('', SAMPLE_DRIVES)).toBeUndefined();
    expect(findDriveForPath('/var/lib/data', SAMPLE_DRIVES)).toBeUndefined();
  });

  it('guards backup mutations on permission, feature flag, runner online, and active run', () => {
    expect(
      canMutateBackup(
        { featureEnabled: true, runnerOnline: true, activeRun: null },
        true,
      ),
    ).toBe(true);
    expect(
      canMutateBackup(
        {
          featureEnabled: true,
          runnerOnline: true,
          activeRun: {
            runId: 'r1',
            runType: 'MANUAL',
            status: 'SUCCESS',
          },
        },
        true,
      ),
    ).toBe(true);
    expect(
      canMutateBackup(
        {
          featureEnabled: true,
          runnerOnline: true,
          activeRun: {
            runId: 'r2',
            runType: 'MANUAL',
            status: 'RUNNING',
          },
        },
        true,
      ),
    ).toBe(false);
    expect(
      canMutateBackup(
        { featureEnabled: false, runnerOnline: true, activeRun: null },
        true,
      ),
    ).toBe(false);
    expect(
      canMutateBackup(
        { featureEnabled: true, runnerOnline: false, activeRun: null },
        true,
      ),
    ).toBe(false);
    expect(
      canMutateBackup(
        { featureEnabled: true, runnerOnline: true, activeRun: null },
        false,
      ),
    ).toBe(false);
    expect(canMutateBackup(undefined, true)).toBe(false);
  });

  it('loads drive and run data only when feature enabled and runner online', () => {
    expect(
      shouldLoadBackupRunnerData({
        featureEnabled: true,
        runnerOnline: true,
      }),
    ).toBe(true);
    expect(
      shouldLoadBackupRunnerData({
        featureEnabled: false,
        runnerOnline: true,
      }),
    ).toBe(false);
    expect(
      shouldLoadBackupRunnerData({
        featureEnabled: true,
        runnerOnline: false,
      }),
    ).toBe(false);
    expect(shouldLoadBackupRunnerData(undefined)).toBe(false);
  });

  it('validates Windows and WSL archive path inputs safely', () => {
    expect(validateWindowsPathInput('D:\\workbench-backups')).toEqual({
      valid: true,
    });
    expect(validateWindowsPathInput('d:/erp/backups/2026')).toEqual({
      valid: true,
    });
    expect(validateWindowsPathInput('/mnt/d/workbench-backups')).toEqual({
      valid: true,
    });

    expect(validateWindowsPathInput('').valid).toBe(false);
    expect(validateWindowsPathInput('D:\\').valid).toBe(false);
    expect(validateWindowsPathInput('/mnt/d/').valid).toBe(false);
    expect(validateWindowsPathInput('D:\\backups\\..\\secret').valid).toBe(false);
    expect(validateWindowsPathInput('D:\\bad*dir').valid).toBe(false);
    expect(validateWindowsPathInput('relative/path').valid).toBe(false);
    expect(validateWindowsPathInput('file:///mnt/d/backups').valid).toBe(false);
  });

  it('validates REFRESH_DEV confirmation text strictly', () => {
    expect(isRefreshDevConfirmValid('REFRESH_DEV')).toBe(true);
    expect(isRefreshDevConfirmValid('  REFRESH_DEV  ')).toBe(true);
    expect(isRefreshDevConfirmValid('refresh_dev')).toBe(false);
    expect(isRefreshDevConfirmValid('REFRESH')).toBe(false);
    expect(isRefreshDevConfirmValid('')).toBe(false);
    expect(isRefreshDevConfirmValid(undefined)).toBe(false);
  });

  it('formats short run ids and cross-store check badges', () => {
    expect(shortRunId(undefined)).toBe('-');
    expect(shortRunId('run-123')).toBe('run-123');
    expect(shortRunId('20261220T023000Z-abcdef1234')).toBe('20261220T02300…');

    expect(getCrossStoreBadge(undefined)).toEqual({
      color: 'default',
      label: '未校验',
    });
    expect(
      getCrossStoreBadge({
        checked: false,
        passed: false,
        dbActiveFileCount: 0,
        minioObjectCount: 0,
      }),
    ).toEqual({ color: 'default', label: '未校验' });
    expect(
      getCrossStoreBadge({
        checked: true,
        passed: true,
        dbActiveFileCount: 12,
        minioObjectCount: 12,
      }),
    ).toEqual({ color: 'success', label: '通过' });
    expect(
      getCrossStoreBadge({
        checked: true,
        passed: false,
        dbActiveFileCount: 12,
        minioObjectCount: 9,
        missingObjects: ['a', 'b', 'c'],
      }),
    ).toEqual({ color: 'error', label: '缺 3 个' });
  });
});
