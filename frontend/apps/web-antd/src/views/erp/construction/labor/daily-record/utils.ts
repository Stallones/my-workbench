import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';
import type { ErpConstructionMealApi } from '#/api/erp/construction/labor/meal-record';

import type {
  AttendanceRosterRow,
  AttendanceSummary,
  MealRosterRow,
  MealSummary,
  StatusMeta,
} from './types';

import {
  WORK_LOG_STATUS_CONFIRMED,
  WORK_LOG_STATUS_DRAFT,
  WORK_LOG_STATUS_SUBMITTED,
} from '../constants';
import {
  getMealRecordStatusTag,
  MEAL_RECORD_STATUS_CONFIRMED,
  MEAL_RECORD_STATUS_DRAFT,
} from '../meal-record/data';

export const STANDARD_DAILY_HOURS = 9;
export const WORK_LOG_STATUS_VOIDED = 20;

export const ATTENDANCE_HOURS: Record<string, number> = {
  FULL: 9,
  HALF: 4.5,
  LEAVE: 0,
};

export const ATTENDANCE_OPTIONS: Array<{ label: string; value: string }> = [
  { label: '未登记', value: '' },
  { label: '全勤', value: 'FULL' },
  { label: '半勤', value: 'HALF' },
  { label: '请假', value: 'LEAVE' },
];

export const MEAL_DINING_OPTIONS: Array<{ label: string; value: string }> = [
  { label: '未就餐', value: 'NOT_DINED' },
  { label: '已就餐', value: 'DINED' },
];

export function buildAttendanceLoadKey(projectId: number, date: string) {
  return `${projectId}|${date}`;
}

export function buildMealLoadKey(
  projectId: number,
  date: string,
  mealType: string,
) {
  return `${projectId}|${date}|${mealType}`;
}

export function buildMonthStatusKey(projectId: number, monthYm: string) {
  return `${projectId}|${monthYm}`;
}

export function round6(value: number) {
  return Math.round((value + Number.EPSILON) * 1e6) / 1e6;
}

export function getWorkLogStatusMeta(status?: number): StatusMeta {
  if (status === WORK_LOG_STATUS_CONFIRMED) {
    return { color: 'green', label: '已确认', tone: 'confirmed' };
  }
  if (status === WORK_LOG_STATUS_SUBMITTED) {
    return { color: 'blue', label: '待确认', tone: 'submitted' };
  }
  if (status === WORK_LOG_STATUS_DRAFT) {
    return { color: 'orange', label: '草稿', tone: 'draft' };
  }
  if (status === WORK_LOG_STATUS_VOIDED) {
    return { color: 'default', label: '已作废', tone: 'neutral' };
  }
  return { color: 'default', label: '未登记', tone: 'neutral' };
}

export function getMealStatusMeta(status?: number): StatusMeta {
  const tag = getMealRecordStatusTag(status);
  if (status === MEAL_RECORD_STATUS_CONFIRMED) {
    return { color: tag.color, label: tag.label, tone: 'confirmed' };
  }
  if (status === MEAL_RECORD_STATUS_DRAFT) {
    return { color: tag.color, label: tag.label, tone: 'draft' };
  }
  return { color: tag.color, label: tag.label, tone: 'neutral' };
}

export function getStatusToneClass(tone: StatusMeta['tone']) {
  if (tone === 'confirmed') {
    return 'bg-green-500';
  }
  if (tone === 'submitted') {
    return 'bg-blue-500';
  }
  if (tone === 'draft') {
    return 'bg-orange-500';
  }
  return 'bg-slate-300 dark:bg-slate-600';
}

export function getAttendanceStatusLabel(status?: string) {
  return (
    ATTENDANCE_OPTIONS.find((item) => item.value === (status ?? ''))?.label ??
    '未登记'
  );
}

function normalizeNumber(value: unknown): number | undefined {
  if (value === null || value === undefined || value === '') {
    return undefined;
  }
  const num = Number(value);
  return Number.isFinite(num) ? num : undefined;
}

function normalizePositiveNumber(value: unknown): number | undefined {
  const num = normalizeNumber(value);
  return num !== undefined && num > 0 ? num : undefined;
}

function normalizeAttendanceType(value?: string): string | undefined {
  return value === 'FULL' || value === 'HALF' || value === 'LEAVE'
    ? value
    : undefined;
}

export function recalculateAttendanceRow(row: AttendanceRosterRow) {
  if (!row.attendanceType || row.attendanceType === 'LEAVE') {
    row.overtimePay = 0;
    row.amount = 0;
    if (row.attendanceType === 'LEAVE') {
      row.normalHours = 0;
      row.overtimeHours = 0;
    }
    return;
  }
  const wage = row.dailyWage ?? 0;
  const multiplier = row.overtimeMultiplier > 0 ? row.overtimeMultiplier : 1;
  if (!(wage > 0)) {
    row.overtimePay = 0;
    row.amount = 0;
    return;
  }
  const normalHours = Math.max(0, row.normalHours ?? 0);
  const overtimeHours = Math.max(0, row.overtimeHours ?? 0);
  const normalSalary = round6((wage * normalHours) / STANDARD_DAILY_HOURS);
  const overtimePay = round6(
    (wage * overtimeHours * multiplier) / STANDARD_DAILY_HOURS,
  );
  row.overtimePay = overtimePay;
  row.amount = round6(normalSalary + overtimePay);
}

export function applyAttendanceStatus(
  row: AttendanceRosterRow,
  status?: string,
) {
  const nextStatus = normalizeAttendanceType(status);
  row.attendanceType = nextStatus;
  if (!nextStatus) {
    row.normalHours = undefined;
    row.overtimeHours = undefined;
    row.overtimePay = 0;
    row.amount = 0;
    return;
  }
  row.normalHours = ATTENDANCE_HOURS[nextStatus] ?? STANDARD_DAILY_HOURS;
  if (nextStatus === 'LEAVE') {
    row.overtimeHours = 0;
  } else if (row.overtimeHours === undefined) {
    row.overtimeHours = 0;
  }
  recalculateAttendanceRow(row);
}

function createAttendanceRow(
  workerId: number,
  candidate: ErpConstructionLaborApi.CheckInCandidate | undefined,
  item: ErpConstructionLaborApi.WorkLogItem | undefined,
  checkedCandidate: ErpConstructionLaborApi.CheckInCandidate | undefined,
): AttendanceRosterRow {
  const attendanceType = normalizeAttendanceType(
    item?.attendanceType ??
      checkedCandidate?.attendanceType ??
      (item ? 'FULL' : undefined),
  );
  const candidateWage =
    normalizePositiveNumber(candidate?.dailyWage) ??
    normalizePositiveNumber(checkedCandidate?.dailyWage);
  const dailyWage = normalizePositiveNumber(item?.dailyWage) ?? candidateWage;
  const normalHours = attendanceType
    ? (item?.normalHours ??
      checkedCandidate?.normalHours ??
      ATTENDANCE_HOURS[attendanceType] ??
      STANDARD_DAILY_HOURS)
    : undefined;
  const overtimeHours = attendanceType
    ? (item?.overtimeHours ?? checkedCandidate?.overtimeHours ?? 0)
    : undefined;
  const hasServerAmount =
    item?.amount !== undefined || checkedCandidate?.amount !== undefined;
  const row: AttendanceRosterRow = {
    workerId,
    workerNo: candidate?.workerNo ?? checkedCandidate?.workerNo,
    workerName:
      item?.workerName ??
      candidate?.workerName ??
      checkedCandidate?.workerName ??
      `工人 ${workerId}`,
    workTypeId:
      item?.workTypeId ?? candidate?.workTypeId ?? checkedCandidate?.workTypeId,
    workTypeName:
      item?.workTypeName ??
      candidate?.workTypeName ??
      checkedCandidate?.workTypeName,
    dailyWage,
    attendanceType,
    normalHours,
    overtimeHours,
    overtimeMultiplier: normalizePositiveNumber(item?.overtimeMultiplier) ?? 1,
    overtimePay: attendanceType
      ? (item?.overtimePay ?? checkedCandidate?.overtimePay ?? 0)
      : 0,
    amount: attendanceType
      ? (item?.amount ?? checkedCandidate?.amount ?? 0)
      : 0,
    remark: item?.remark ?? '',
    retainedFromRecord: Boolean(!candidate && item),
  };
  if (attendanceType && attendanceType !== 'LEAVE' && !hasServerAmount) {
    recalculateAttendanceRow(row);
  }
  return row;
}

export function buildAttendanceRows(
  candidates: ErpConstructionLaborApi.CheckInCandidate[],
  workLog: ErpConstructionLaborApi.WorkLog | null | undefined,
): AttendanceRosterRow[] {
  const candidatesById = new Map<
    number,
    ErpConstructionLaborApi.CheckInCandidate
  >();
  for (const candidate of candidates) {
    if (!candidatesById.has(candidate.workerId)) {
      candidatesById.set(candidate.workerId, candidate);
    }
  }
  const itemsById = new Map<number, ErpConstructionLaborApi.WorkLogItem>();
  for (const item of workLog?.items ?? []) {
    if (typeof item.workerId === 'number' && !itemsById.has(item.workerId)) {
      itemsById.set(item.workerId, item);
    }
  }
  const rows: AttendanceRosterRow[] = [];
  const seen = new Set<number>();
  for (const candidate of candidates) {
    if (seen.has(candidate.workerId)) {
      continue;
    }
    const item = itemsById.get(candidate.workerId);
    const checkedCandidate = candidate.checked ? candidate : undefined;
    rows.push(
      createAttendanceRow(
        candidate.workerId,
        candidate,
        item,
        checkedCandidate,
      ),
    );
    seen.add(candidate.workerId);
  }
  for (const item of itemsById.values()) {
    if (item.workerId === undefined || seen.has(item.workerId)) {
      continue;
    }
    rows.push(createAttendanceRow(item.workerId, undefined, item, undefined));
    seen.add(item.workerId);
  }
  return rows;
}

export function buildWorkLogItemsPayload(
  rows: AttendanceRosterRow[],
): ErpConstructionLaborApi.WorkLogItem[] {
  return rows
    .filter((row) => Boolean(row.attendanceType))
    .map((row) => {
      const isLeave = row.attendanceType === 'LEAVE';
      return {
        workerId: row.workerId,
        workTypeId: row.workTypeId,
        attendanceType: row.attendanceType,
        dailyWage: isLeave ? 0 : row.dailyWage,
        normalHours: isLeave ? 0 : row.normalHours,
        overtimeHours: isLeave ? 0 : row.overtimeHours,
        overtimeMultiplier: row.overtimeMultiplier ?? 1,
        remark: row.remark?.trim() || undefined,
      };
    });
}

export function validateAttendanceRows(rows: AttendanceRosterRow[]) {
  const registered = rows.filter((row) => Boolean(row.attendanceType));
  if (registered.length === 0) {
    return '请至少登记一名工人的考勤（全勤/半勤/请假）';
  }
  for (const row of registered) {
    if (row.attendanceType === 'LEAVE') {
      continue;
    }
    const name = row.workerName || `工人 ${row.workerId}`;
    if (!(Number(row.dailyWage) > 0)) {
      return `工人「${name}」缺少有效日工价，请补全后再提交`;
    }
    const normalHours = row.normalHours ?? 0;
    const overtimeHours = row.overtimeHours ?? 0;
    if (
      !Number.isFinite(normalHours) ||
      !Number.isFinite(overtimeHours) ||
      normalHours < 0 ||
      overtimeHours < 0
    ) {
      return `工人「${name}」的工时不能为负数`;
    }
    if (normalHours + overtimeHours <= 0) {
      return `工人「${name}」正常工时与加班工时之和必须大于 0`;
    }
  }
  return undefined;
}

export function calculateAttendanceSummary(
  rows: AttendanceRosterRow[],
): AttendanceSummary {
  let full = 0;
  let half = 0;
  let leave = 0;
  let registered = 0;
  let amount = 0;
  for (const row of rows) {
    if (!row.attendanceType) {
      continue;
    }
    registered += 1;
    if (row.attendanceType === 'FULL') {
      full += 1;
    } else if (row.attendanceType === 'HALF') {
      half += 1;
    } else if (row.attendanceType === 'LEAVE') {
      leave += 1;
    }
    amount += row.amount ?? 0;
  }
  return {
    amount: round6(amount),
    full,
    half,
    leave,
    registered,
    total: rows.length,
    unregistered: rows.length - registered,
  };
}

function createMealRow(
  workerId: number,
  candidate: ErpConstructionMealApi.MealRecordCandidate | undefined,
  item: ErpConstructionMealApi.MealRecordItem | undefined,
  retained: boolean,
): MealRosterRow {
  const rawPortions = item?.mealPortions ?? 1;
  const mealPortions =
    Number.isFinite(rawPortions) && rawPortions >= 1
      ? Math.trunc(rawPortions)
      : 1;
  return {
    workerId,
    workerNo: candidate?.workerNo ?? item?.workerNo,
    workerName: item?.workerName ?? candidate?.workerName ?? `工人 ${workerId}`,
    workTypeId: item?.workTypeId ?? candidate?.workTypeId,
    workTypeName: item?.workTypeName ?? candidate?.workTypeName,
    checkedInToday: candidate?.checkedInToday,
    dined: Boolean(item),
    mealPortions,
    remark: item?.remark ?? '',
    retainedFromRecord: Boolean(retained && item),
  };
}

export function buildMealRows(
  candidates: ErpConstructionMealApi.MealRecordCandidate[],
  record: ErpConstructionMealApi.MealRecord | null | undefined,
): MealRosterRow[] {
  const itemsById = new Map<number, ErpConstructionMealApi.MealRecordItem>();
  for (const item of record?.items ?? []) {
    if (typeof item.workerId === 'number' && !itemsById.has(item.workerId)) {
      itemsById.set(item.workerId, item);
    }
  }
  const rows: MealRosterRow[] = [];
  const seen = new Set<number>();
  for (const candidate of candidates) {
    if (seen.has(candidate.workerId)) {
      continue;
    }
    rows.push(
      createMealRow(
        candidate.workerId,
        candidate,
        itemsById.get(candidate.workerId),
        false,
      ),
    );
    seen.add(candidate.workerId);
  }
  for (const item of itemsById.values()) {
    if (seen.has(item.workerId)) {
      continue;
    }
    rows.push(createMealRow(item.workerId, undefined, item, true));
    seen.add(item.workerId);
  }
  return rows;
}

export function calculateMealRowAmount(row: MealRosterRow, unitPrice: number) {
  if (!row.dined) {
    return 0;
  }
  const portions = row.mealPortions ?? 0;
  if (!Number.isFinite(portions) || portions <= 0) {
    return 0;
  }
  return round6((unitPrice || 0) * portions);
}

export function calculateMealSummary(
  rows: MealRosterRow[],
  unitPrice: number,
): MealSummary {
  let dinerCount = 0;
  let portionCount = 0;
  for (const row of rows) {
    if (!row.dined) {
      continue;
    }
    dinerCount += 1;
    const portions = row.mealPortions ?? 0;
    if (Number.isFinite(portions) && portions > 0) {
      portionCount += portions;
    }
  }
  return {
    amount: round6((unitPrice || 0) * portionCount),
    dinerCount,
    portionCount,
  };
}

export function buildMealItemsPayload(
  rows: MealRosterRow[],
): ErpConstructionMealApi.MealRecordSaveReq['items'] {
  return rows
    .filter((row) => row.dined)
    .map((row) => ({
      workerId: row.workerId,
      mealPortions: Math.max(1, Math.trunc(row.mealPortions ?? 1)),
      remark: row.remark?.trim() || undefined,
    }));
}

export function validateMealRows(rows: MealRosterRow[], unitPrice: number) {
  if (!(unitPrice > 0)) {
    return '请输入大于 0 的餐标单价';
  }
  const dinedRows = rows.filter((row) => row.dined);
  if (dinedRows.length === 0) {
    return '请至少选择一名已就餐人员';
  }
  for (const row of dinedRows) {
    const portions = Number(row.mealPortions);
    if (!Number.isInteger(portions) || portions < 1) {
      return `工人「${row.workerName || row.workerId}」的餐份数必须为大于等于 1 的整数`;
    }
  }
  return undefined;
}
