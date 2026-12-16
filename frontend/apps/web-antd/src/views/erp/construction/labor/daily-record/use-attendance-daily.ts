import type { ComputedRef } from 'vue';

import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import type { AttendanceRosterRow, SaveResult } from './types';

import { computed, reactive } from 'vue';

import { message } from 'ant-design-vue';

import {
  getCheckInCandidates,
  getWorkLogByDate,
  saveAndLockWorkLog,
} from '#/api/erp/construction/labor';

import {
  WORK_LOG_STATUS_CONFIRMED,
  WORK_LOG_STATUS_SUBMITTED,
} from '../constants';
import {
  applyAttendanceStatus,
  buildAttendanceLoadKey,
  buildAttendanceRows,
  buildWorkLogItemsPayload,
  calculateAttendanceSummary,
  getAttendanceStatusLabel,
  getWorkLogStatusMeta,
  recalculateAttendanceRow,
  validateAttendanceRows,
} from './utils';

interface AttendanceDailyState {
  dirty: boolean;
  error: string;
  keyword: string;
  loadedKey: string;
  loading: boolean;
  rows: AttendanceRosterRow[];
  saving: boolean;
  selectedRowKeys: number[];
  weather: string;
  workLog?: ErpConstructionLaborApi.WorkLog;
}

interface AttendanceDailyOptions {
  canEdit: ComputedRef<boolean>;
  canQuery: ComputedRef<boolean>;
}

export function useAttendanceDaily(options: AttendanceDailyOptions) {
  const state = reactive<AttendanceDailyState>({
    dirty: false,
    error: '',
    keyword: '',
    loadedKey: '',
    loading: false,
    rows: [],
    saving: false,
    selectedRowKeys: [],
    weather: '',
    workLog: undefined,
  });
  let requestSeq = 0;

  const isLocked = computed(() => {
    const status = state.workLog?.status;
    return (
      status === WORK_LOG_STATUS_SUBMITTED ||
      status === WORK_LOG_STATUS_CONFIRMED
    );
  });
  const statusMeta = computed(() =>
    getWorkLogStatusMeta(state.workLog?.status),
  );
  const summary = computed(() => calculateAttendanceSummary(state.rows));
  const isBusy = computed(() => state.loading || state.saving);

  function reset() {
    requestSeq += 1;
    state.dirty = false;
    state.error = '';
    state.keyword = '';
    state.loadedKey = '';
    state.loading = false;
    state.rows = [];
    state.saving = false;
    state.selectedRowKeys = [];
    state.weather = '';
    state.workLog = undefined;
  }

  async function load(projectId: number, date: string, force = false) {
    const key = buildAttendanceLoadKey(projectId, date);
    if (!options.canQuery.value) {
      reset();
      return;
    }
    if (!force && state.loadedKey === key) {
      return;
    }
    const seq = ++requestSeq;
    const isNewContext = state.loadedKey !== key;
    if (isNewContext) {
      state.dirty = false;
      state.keyword = '';
      state.loadedKey = '';
      state.rows = [];
      state.selectedRowKeys = [];
      state.weather = '';
      state.workLog = undefined;
    }
    state.loading = true;
    state.error = '';
    try {
      const [candidateList, workLog] = await Promise.all([
        getCheckInCandidates({ projectId, workDate: date }),
        getWorkLogByDate({ projectId, workDate: date }),
      ]);
      if (seq !== requestSeq) {
        return;
      }
      state.workLog = workLog ?? undefined;
      state.rows = buildAttendanceRows(candidateList ?? [], workLog);
      state.weather = workLog?.weather ?? '';
      state.selectedRowKeys = [];
      state.dirty = false;
      state.loadedKey = key;
    } catch {
      if (seq !== requestSeq) {
        return;
      }
      state.error = '考勤数据加载失败，请重试';
      state.workLog = undefined;
      state.rows = [];
      state.weather = '';
      state.selectedRowKeys = [];
      state.dirty = false;
      state.loadedKey = '';
    } finally {
      if (seq === requestSeq) {
        state.loading = false;
      }
    }
  }

  function setKeyword(value: string) {
    state.keyword = value;
    state.selectedRowKeys = [];
  }

  function setSelection(keys: number[]) {
    state.selectedRowKeys = keys;
  }

  function setWeather(value: string) {
    if (!options.canEdit.value || isLocked.value || isBusy.value) {
      return;
    }
    state.weather = value;
    state.dirty = true;
  }

  function setStatus(row: AttendanceRosterRow, status: string) {
    if (!options.canEdit.value || isLocked.value || isBusy.value) {
      return;
    }
    applyAttendanceStatus(row, status);
    state.dirty = true;
  }

  function setField(
    row: AttendanceRosterRow,
    field: 'dailyWage' | 'normalHours' | 'overtimeHours' | 'remark',
    value: null | number | string | undefined,
  ) {
    if (
      !options.canEdit.value ||
      isLocked.value ||
      isBusy.value ||
      !row.attendanceType
    ) {
      return;
    }
    if (field === 'remark') {
      row.remark = value === null || value === undefined ? '' : String(value);
      state.dirty = true;
      return;
    }
    if (row.attendanceType === 'LEAVE') {
      return;
    }
    const num =
      value === null || value === undefined || value === ''
        ? undefined
        : Number(value);
    const normalized =
      num !== undefined && Number.isFinite(num) ? num : undefined;
    if (field === 'dailyWage') {
      row.dailyWage = normalized;
    } else if (field === 'normalHours') {
      row.normalHours = normalized;
    } else {
      row.overtimeHours = normalized;
    }
    recalculateAttendanceRow(row);
    state.dirty = true;
  }

  function batchSetStatus(status: string) {
    if (!options.canEdit.value || isLocked.value || isBusy.value) {
      return;
    }
    const selected = new Set(state.selectedRowKeys);
    if (selected.size === 0) {
      message.warning('请先勾选要批量设置的工人');
      return;
    }
    let count = 0;
    for (const row of state.rows) {
      if (!selected.has(row.workerId)) {
        continue;
      }
      applyAttendanceStatus(row, status);
      count += 1;
    }
    if (count > 0) {
      state.dirty = true;
      message.success(
        `已将 ${count} 人设为${getAttendanceStatusLabel(status)}`,
      );
    }
  }

  function validate() {
    return validateAttendanceRows(state.rows);
  }

  function buildPayload(projectId: number, date: string) {
    return {
      id: state.workLog?.id,
      projectId,
      workDate: date,
      weather: state.weather.trim() || undefined,
      remark: state.workLog?.remark,
      items: buildWorkLogItemsPayload(state.rows),
    } satisfies ErpConstructionLaborApi.WorkLog;
  }

  async function save(
    projectId: number,
    date: string,
    config?: { reload?: boolean },
  ): Promise<SaveResult> {
    if (!options.canQuery.value) {
      return {
        ok: false,
        notify: true,
        message: '缺少考勤查询权限',
      };
    }
    if (!options.canEdit.value) {
      return {
        ok: false,
        notify: true,
        message: '缺少考勤新增或修改权限',
      };
    }
    if (isLocked.value) {
      return {
        ok: false,
        notify: true,
        message: '考勤记录已锁定，不能直接保存',
      };
    }
    if (state.saving) {
      return { ok: false, notify: true, message: '正在保存，请稍候' };
    }
    const validationError = validate();
    if (validationError) {
      return { ok: false, notify: true, message: validationError };
    }
    state.saving = true;
    try {
      await saveAndLockWorkLog(buildPayload(projectId, date));
      state.dirty = false;
      if (config?.reload !== false) {
        await load(projectId, date, true);
      }
      return { ok: true };
    } catch {
      return { ok: false, notify: false, message: '保存失败，请稍后重试' };
    } finally {
      state.saving = false;
    }
  }

  return {
    state,
    isLocked,
    statusMeta,
    summary,
    load,
    reset,
    save,
    setField,
    setKeyword,
    setSelection,
    setStatus,
    setWeather,
    batchSetStatus,
    validate,
  };
}
