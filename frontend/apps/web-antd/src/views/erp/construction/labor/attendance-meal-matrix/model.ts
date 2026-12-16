import type { ErpAttendanceMealMatrixApi } from '#/api/erp/construction/labor/attendance-meal-matrix';

export type MatrixFocus = 'all' | 'attendance' | 'meal';
export type CellDisplayState = 'confirmed' | 'mixed' | 'none' | 'unconfirmed';
export type CellTone = 'attendance' | 'meal' | 'overtime' | 'unconfirmed';
export type RecordConfirmation = 'confirmed' | 'unconfirmed';

export type MatrixTotals = ErpAttendanceMealMatrixApi.Totals;
export type MatrixAttendance = ErpAttendanceMealMatrixApi.AttendanceDetail;
export type MatrixMeal = ErpAttendanceMealMatrixApi.MealDetail;

export interface SplitSummary {
  confirmed: MatrixTotals;
  unconfirmed: MatrixTotals;
}

export interface MatrixDay {
  date: string;
  dayOfMonth: number;
  weekday: number;
  weekdayLabel: string;
  isWeekend: boolean;
}

export interface MatrixWorker {
  workerId: number;
  workerName: string;
  entryDate?: string;
  leaveDate?: string;
  activeStartDate?: string;
  activeEndDate?: string;
  confirmed: MatrixTotals;
  unconfirmed: MatrixTotals;
  hasBackendTotals: boolean;
}

export interface MatrixCell {
  workerId: number;
  date: string;
  attendance: MatrixAttendance | null;
  lunch: MatrixMeal | null;
  dinner: MatrixMeal | null;
}

export interface CellParts {
  attendance: MatrixAttendance | null;
  lunch: MatrixMeal | null;
  dinner: MatrixMeal | null;
  rawAttendance: MatrixAttendance | null;
  rawLunch: MatrixMeal | null;
  rawDinner: MatrixMeal | null;
  hasRawInFocus: boolean;
  hasVisibleRecord: boolean;
  filterHidden: boolean;
  state: CellDisplayState;
}

export interface AggregatedTotals {
  grand: SplitSummary;
  workers: Map<number, SplitSummary>;
  columns: Map<string, SplitSummary>;
}

export interface MatrixModel {
  projectId: number;
  projectName: string;
  projectStartDate?: string;
  projectEndDate?: string;
  selectedMonth?: string;
  firstMonth?: string;
  lastMonth?: string;
  rangeStartDate?: string;
  rangeEndDate?: string;
  hasRecords: boolean;
  days: MatrixDay[];
  workers: MatrixWorker[];
  cells: Map<string, MatrixCell>;
  backendColumns: Map<string, SplitSummary>;
  backendGrandTotals?: SplitSummary;
}

export interface MatrixView {
  totals: AggregatedTotals;
  cellParts: Map<string, CellParts>;
}

export interface AttendanceTypeDisplay {
  code: string;
  label: string;
  shortLabel: string;
}

export const CONFIRMED_STATUS = 10;

export const FOCUS_OPTIONS: Array<{ label: string; value: MatrixFocus }> = [
  { label: '全部', value: 'all' },
  { label: '出勤', value: 'attendance' },
  { label: '餐次', value: 'meal' },
];

export const EMPTY_CELL_PARTS: CellParts = Object.freeze({
  attendance: null,
  lunch: null,
  dinner: null,
  rawAttendance: null,
  rawLunch: null,
  rawDinner: null,
  hasRawInFocus: false,
  hasVisibleRecord: false,
  filterHidden: false,
  state: 'none',
});

const WEEKDAY_LABELS = [
  '',
  '周一',
  '周二',
  '周三',
  '周四',
  '周五',
  '周六',
  '周日',
];

const ENGLISH_WEEKDAYS: Array<[string, number]> = [
  ['MON', 1],
  ['TUE', 2],
  ['WED', 3],
  ['THU', 4],
  ['FRI', 5],
  ['SAT', 6],
  ['SUN', 7],
];

const CHINESE_WEEKDAYS: Array<[string, number]> = [
  ['一', 1],
  ['二', 2],
  ['三', 3],
  ['四', 4],
  ['五', 5],
  ['六', 6],
  ['日', 7],
  ['天', 7],
];

const numberFormatter = new Intl.NumberFormat('zh-CN', {
  maximumFractionDigits: 2,
});
const integerFormatter = new Intl.NumberFormat('zh-CN', {
  maximumFractionDigits: 0,
});
const daysFormatter = new Intl.NumberFormat('zh-CN', {
  maximumFractionDigits: 1,
});
const hoursFormatter = new Intl.NumberFormat('zh-CN', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});
const moneyFormatter = new Intl.NumberFormat('zh-CN', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});

function pad2(value: number) {
  return String(value).padStart(2, '0');
}

export function toNumber(value: unknown): number {
  const result = Number(value ?? 0);
  return Number.isFinite(result) ? result : 0;
}

export function roundTo(value: number, digits: number): number {
  if (!Number.isFinite(value)) {
    return 0;
  }
  const factor = 10 ** digits;
  return Math.round((value + Number.EPSILON) * factor) / factor;
}

export function formatCount(value?: null | number | string): string {
  return integerFormatter.format(toNumber(value));
}

export function formatQuantity(value?: null | number | string): string {
  return numberFormatter.format(toNumber(value));
}

export function formatDays(value?: null | number | string): string {
  return daysFormatter.format(toNumber(value));
}

export function formatHours(value?: null | number | string): string {
  return hoursFormatter.format(toNumber(value));
}

export function formatMoney(value?: null | number | string): string {
  const amount = toNumber(value);
  const formatted = moneyFormatter.format(Math.abs(amount));
  return `${amount < 0 ? '-' : ''}¥${formatted}`;
}

export function createEmptyTotals(): MatrixTotals {
  return {
    attendanceCount: 0,
    attendanceDays: 0,
    fullDays: 0,
    halfDays: 0,
    leaveDays: 0,
    normalHours: 0,
    overtimeHours: 0,
    attendanceAmount: 0,
    lunchPortions: 0,
    dinnerPortions: 0,
    mealAmount: 0,
  };
}

export function normalizeTotals(
  raw?: Partial<MatrixTotals> | null,
): MatrixTotals {
  return {
    attendanceCount: toNumber(raw?.attendanceCount),
    attendanceDays: roundTo(toNumber(raw?.attendanceDays), 1),
    fullDays: toNumber(raw?.fullDays),
    halfDays: toNumber(raw?.halfDays),
    leaveDays: toNumber(raw?.leaveDays),
    normalHours: roundTo(toNumber(raw?.normalHours), 2),
    overtimeHours: roundTo(toNumber(raw?.overtimeHours), 2),
    attendanceAmount: roundTo(toNumber(raw?.attendanceAmount), 6),
    lunchPortions: toNumber(raw?.lunchPortions),
    dinnerPortions: toNumber(raw?.dinnerPortions),
    mealAmount: roundTo(toNumber(raw?.mealAmount), 6),
  };
}

export function createEmptySplit(): SplitSummary {
  return {
    confirmed: createEmptyTotals(),
    unconfirmed: createEmptyTotals(),
  };
}

export function normalizeSplit(
  raw?: null | Partial<ErpAttendanceMealMatrixApi.SplitTotals>,
): SplitSummary {
  return {
    confirmed: normalizeTotals(raw?.confirmed),
    unconfirmed: normalizeTotals(raw?.unconfirmed),
  };
}

export function addTotals(
  left: MatrixTotals,
  right?: null | Partial<MatrixTotals>,
): MatrixTotals {
  const other = normalizeTotals(right);
  return {
    attendanceCount: left.attendanceCount + other.attendanceCount,
    attendanceDays: roundTo(left.attendanceDays + other.attendanceDays, 1),
    fullDays: left.fullDays + other.fullDays,
    halfDays: left.halfDays + other.halfDays,
    leaveDays: left.leaveDays + other.leaveDays,
    normalHours: roundTo(left.normalHours + other.normalHours, 2),
    overtimeHours: roundTo(left.overtimeHours + other.overtimeHours, 2),
    attendanceAmount: roundTo(
      left.attendanceAmount + other.attendanceAmount,
      6,
    ),
    lunchPortions: left.lunchPortions + other.lunchPortions,
    dinnerPortions: left.dinnerPortions + other.dinnerPortions,
    mealAmount: roundTo(left.mealAmount + other.mealAmount, 6),
  };
}

export function combineSplitTotals(split: SplitSummary): MatrixTotals {
  return addTotals(split.confirmed, split.unconfirmed);
}

export function normalizeDateValue(value: unknown): string | undefined {
  if (value === null || value === undefined || value === '') {
    return undefined;
  }
  if (Array.isArray(value)) {
    const [yearValue, monthValue, dayValue] = value.map(Number);
    if (
      typeof yearValue !== 'number' ||
      !Number.isFinite(yearValue) ||
      typeof monthValue !== 'number' ||
      !Number.isFinite(monthValue)
    ) {
      return undefined;
    }
    if (typeof dayValue !== 'number' || !Number.isFinite(dayValue)) {
      return `${yearValue}-${pad2(monthValue)}`;
    }
    return `${yearValue}-${pad2(monthValue)}-${pad2(dayValue)}`;
  }
  if (typeof value === 'string') {
    const trimmed = value.trim();
    if (!trimmed) {
      return undefined;
    }
    const matched = trimmed.match(/^(\d{4}-\d{2}(?:-\d{2})?)/);
    return matched?.[1] ?? trimmed;
  }
  if (typeof value === 'number') {
    const date = new Date(value);
    if (Number.isNaN(date.getTime())) {
      return undefined;
    }
    return `${date.getFullYear()}-${pad2(date.getMonth() + 1)}-${pad2(date.getDate())}`;
  }
  return undefined;
}

export function normalizeMonthValue(value: unknown): string | undefined {
  const normalized = normalizeDateValue(value);
  return normalized?.match(/^(\d{4}-\d{2})/)?.[1];
}

export function resolveWeekday(value: unknown, date?: string): number {
  if (
    typeof value === 'number' &&
    Number.isInteger(value) &&
    value >= 1 &&
    value <= 7
  ) {
    return value;
  }
  if (typeof value === 'string') {
    const trimmed = value.trim();
    if (/^[1-7]$/.test(trimmed)) {
      return Number(trimmed);
    }
    const english = ENGLISH_WEEKDAYS.find(([prefix]) =>
      trimmed.toUpperCase().startsWith(prefix),
    );
    if (english) {
      return english[1];
    }
    if (trimmed.includes('周') || trimmed.includes('星期')) {
      const chinese = CHINESE_WEEKDAYS.find(([token]) =>
        trimmed.includes(token),
      );
      if (chinese) {
        return chinese[1];
      }
    }
  }
  if (date) {
    const [year, month, day] = date.split('-').map(Number);
    if (year && month && day) {
      const jsWeekday = new Date(year, month - 1, day).getDay();
      return jsWeekday === 0 ? 7 : jsWeekday;
    }
  }
  return 0;
}

export function getWeekdayLabel(weekday: number): string {
  return WEEKDAY_LABELS[weekday] ?? '';
}

export function getAttendanceTypeDisplay(
  type?: null | string,
): AttendanceTypeDisplay {
  if (type === 'FULL') {
    return { code: 'FULL', label: '全天', shortLabel: '全' };
  }
  if (type === 'HALF') {
    return { code: 'HALF', label: '半天', shortLabel: '半' };
  }
  if (type === 'LEAVE') {
    return { code: 'LEAVE', label: '请假', shortLabel: '假' };
  }
  return {
    code: type ?? 'UNKNOWN',
    label: type || '未知考勤',
    shortLabel: '勤',
  };
}

export function isConfirmedStatus(status?: null | number): boolean {
  return Number(status) === CONFIRMED_STATUS;
}

export function getRecordConfirmation(
  status?: null | number,
): RecordConfirmation {
  return isConfirmedStatus(status) ? 'confirmed' : 'unconfirmed';
}

export function getStateLabel(state: CellDisplayState): string {
  if (state === 'confirmed') {
    return '已确认';
  }
  if (state === 'unconfirmed') {
    return '待确认';
  }
  if (state === 'mixed') {
    return '已确认与待确认混合';
  }
  return '未登记';
}

export function getConfirmationLabel(confirmation: RecordConfirmation): string {
  return confirmation === 'confirmed' ? '已确认' : '待确认';
}

export function getCellTone(
  confirmation: null | RecordConfirmation,
  kind: Exclude<CellTone, 'unconfirmed'>,
): CellTone | null {
  if (!confirmation) {
    return null;
  }
  return confirmation === 'confirmed' ? kind : 'unconfirmed';
}

export function getAttendanceCellMark(type?: null | string): string {
  if (type === 'LEAVE') {
    return '假';
  }
  if (type === 'FULL' || type === 'HALF') {
    return '班';
  }
  return '';
}

export function getAttendancePersonCount(totals: MatrixTotals): number {
  return toNumber(totals.fullDays) + toNumber(totals.halfDays);
}

export function hasAttendanceRecord(
  record?: MatrixAttendance | null,
): record is MatrixAttendance {
  if (!record || typeof record !== 'object') {
    return false;
  }
  return (
    (record.status !== undefined && record.status !== null) ||
    (record.attendanceType !== undefined &&
      record.attendanceType !== null &&
      record.attendanceType !== '') ||
    (record.normalHours !== undefined && record.normalHours !== null) ||
    (record.overtimeHours !== undefined && record.overtimeHours !== null) ||
    (record.amount !== undefined && record.amount !== null) ||
    (record.remark !== undefined &&
      record.remark !== null &&
      record.remark !== '') ||
    (record.workLogId !== undefined && record.workLogId !== null) ||
    (record.itemId !== undefined && record.itemId !== null)
  );
}

export function hasMealRecord(
  record?: MatrixMeal | null,
): record is MatrixMeal {
  if (!record || typeof record !== 'object') {
    return false;
  }
  return (
    (record.status !== undefined && record.status !== null) ||
    (record.mealPortions !== undefined && record.mealPortions !== null) ||
    (record.unitPrice !== undefined && record.unitPrice !== null) ||
    (record.amount !== undefined && record.amount !== null) ||
    (record.remark !== undefined &&
      record.remark !== null &&
      record.remark !== '') ||
    (record.recordId !== undefined && record.recordId !== null) ||
    (record.itemId !== undefined && record.itemId !== null)
  );
}

export function getCellKey(workerId: number, date: string): string {
  return `${workerId}|${date}`;
}

export function isDateInWorkerRange(
  worker: Pick<
    MatrixWorker,
    'activeEndDate' | 'activeStartDate' | 'entryDate' | 'leaveDate'
  >,
  date: string,
): boolean {
  const startDate = worker.activeStartDate ?? worker.entryDate;
  const endDate = worker.activeEndDate ?? worker.leaveDate;
  if (startDate && date < startDate) {
    return false;
  }
  if (endDate && date > endDate) {
    return false;
  }
  return true;
}

export function resolveCellParts(
  cell: MatrixCell | undefined,
  focus: MatrixFocus,
): CellParts {
  if (!cell) {
    return EMPTY_CELL_PARTS;
  }
  const rawAttendance = hasAttendanceRecord(cell.attendance)
    ? cell.attendance
    : null;
  const rawLunch = hasMealRecord(cell.lunch) ? cell.lunch : null;
  const rawDinner = hasMealRecord(cell.dinner) ? cell.dinner : null;

  const attendanceInFocus = focus !== 'meal';
  const mealsInFocus = focus !== 'attendance';
  const focusedAttendance = attendanceInFocus ? rawAttendance : null;
  const focusedLunch = mealsInFocus ? rawLunch : null;
  const focusedDinner = mealsInFocus ? rawDinner : null;

  const attendance = focusedAttendance;
  const lunch = focusedLunch;
  const dinner = focusedDinner;

  const visibleRecords = [attendance, lunch, dinner].filter(
    (record): record is MatrixAttendance | MatrixMeal => record !== null,
  );
  const hasRawInFocus = Boolean(
    focusedAttendance || focusedLunch || focusedDinner,
  );
  const hasVisibleRecord = visibleRecords.length > 0;
  const confirmedFlags = visibleRecords.map((record) =>
    isConfirmedStatus(record.status),
  );

  let state: CellDisplayState = 'none';
  if (confirmedFlags.length > 0) {
    if (confirmedFlags.every(Boolean)) {
      state = 'confirmed';
    } else if (confirmedFlags.some(Boolean)) {
      state = 'mixed';
    } else {
      state = 'unconfirmed';
    }
  }

  return {
    attendance,
    lunch,
    dinner,
    rawAttendance: focusedAttendance,
    rawLunch: focusedLunch,
    rawDinner: focusedDinner,
    hasRawInFocus,
    hasVisibleRecord,
    filterHidden: !hasVisibleRecord && hasRawInFocus,
    state,
  };
}

function addAttendanceToBucket(
  totals: MatrixTotals,
  attendance: MatrixAttendance,
) {
  totals.attendanceCount += 1;
  if (attendance.attendanceType === 'FULL') {
    totals.fullDays += 1;
    totals.attendanceDays += 1;
  } else if (attendance.attendanceType === 'HALF') {
    totals.halfDays += 1;
    totals.attendanceDays += 0.5;
  } else if (attendance.attendanceType === 'LEAVE') {
    totals.leaveDays += 1;
  }
  totals.normalHours += toNumber(attendance.normalHours);
  totals.overtimeHours += toNumber(attendance.overtimeHours);
  totals.attendanceAmount += toNumber(attendance.amount);
}

function addMealToBucket(
  totals: MatrixTotals,
  meal: MatrixMeal,
  isLunch: boolean,
) {
  if (isLunch) {
    totals.lunchPortions += toNumber(meal.mealPortions);
  } else {
    totals.dinnerPortions += toNumber(meal.mealPortions);
  }
  totals.mealAmount += toNumber(meal.amount);
}

function addRecordToBucket(bucket: MatrixTotals, parts: CellParts) {
  if (parts.attendance) {
    addAttendanceToBucket(bucket, parts.attendance);
  }
  if (parts.lunch) {
    addMealToBucket(bucket, parts.lunch, true);
  }
  if (parts.dinner) {
    addMealToBucket(bucket, parts.dinner, false);
  }
}

function finalizeSqlTotals(split: SplitSummary): SplitSummary {
  return {
    confirmed: normalizeTotals(split.confirmed),
    unconfirmed: normalizeTotals(split.unconfirmed),
  };
}

export function resolveMatrixView(
  model: MatrixModel,
  focus: MatrixFocus,
): MatrixView {
  const workerMap = new Map(
    model.workers.map((worker) => [worker.workerId, worker]),
  );
  const daySet = new Set(model.days.map((day) => day.date));

  const workers = new Map<number, SplitSummary>();
  for (const worker of model.workers) {
    workers.set(worker.workerId, createEmptySplit());
  }
  const columns = new Map<string, SplitSummary>();
  for (const day of model.days) {
    columns.set(day.date, createEmptySplit());
  }
  let grand = createEmptySplit();

  const cellParts = new Map<string, CellParts>();
  for (const [key, cell] of model.cells) {
    const parts = resolveCellParts(cell, focus);
    cellParts.set(key, parts);
    if (!parts.hasVisibleRecord) {
      continue;
    }
    const worker = workerMap.get(cell.workerId);
    if (
      !worker ||
      !daySet.has(cell.date) ||
      !isDateInWorkerRange(worker, cell.date)
    ) {
      continue;
    }
    const workerTotals = workers.get(cell.workerId);
    const columnTotals = columns.get(cell.date);
    if (!workerTotals || !columnTotals) {
      continue;
    }
    const attendanceBucket =
      parts.attendance?.status !== undefined &&
      parts.attendance?.status !== null &&
      isConfirmedStatus(parts.attendance.status)
        ? 'confirmed'
        : 'unconfirmed';
    if (parts.attendance) {
      addRecordToBucket(workerTotals[attendanceBucket], {
        ...EMPTY_CELL_PARTS,
        attendance: parts.attendance,
      });
      addRecordToBucket(columnTotals[attendanceBucket], {
        ...EMPTY_CELL_PARTS,
        attendance: parts.attendance,
      });
      addRecordToBucket(grand[attendanceBucket], {
        ...EMPTY_CELL_PARTS,
        attendance: parts.attendance,
      });
    }
    if (parts.lunch || parts.dinner) {
      for (const [meal, isLunch] of [
        [parts.lunch, true],
        [parts.dinner, false],
      ] as const) {
        if (!meal) {
          continue;
        }
        const bucket =
          getRecordConfirmation(meal.status) === 'confirmed'
            ? 'confirmed'
            : 'unconfirmed';
        const mealParts: CellParts = {
          ...EMPTY_CELL_PARTS,
          lunch: isLunch ? meal : null,
          dinner: isLunch ? null : meal,
        };
        addRecordToBucket(workerTotals[bucket], mealParts);
        addRecordToBucket(columnTotals[bucket], mealParts);
        addRecordToBucket(grand[bucket], mealParts);
      }
    }
  }

  for (const [workerId, split] of workers) {
    workers.set(workerId, finalizeSqlTotals(split));
  }
  for (const [date, split] of columns) {
    columns.set(date, finalizeSqlTotals(split));
  }
  grand = finalizeSqlTotals(grand);

  if (focus === 'all') {
    if (model.backendGrandTotals) {
      grand = model.backendGrandTotals;
    }
    for (const worker of model.workers) {
      if (worker.hasBackendTotals) {
        workers.set(worker.workerId, {
          confirmed: worker.confirmed,
          unconfirmed: worker.unconfirmed,
        });
      }
    }
    for (const day of model.days) {
      const backendColumn = model.backendColumns.get(day.date);
      if (backendColumn) {
        columns.set(day.date, backendColumn);
      }
    }
  }

  return {
    totals: { grand, workers, columns },
    cellParts,
  };
}

export function normalizeMatrixResponse(
  raw: ErpAttendanceMealMatrixApi.MonthlyMatrix,
): MatrixModel {
  const days: MatrixDay[] = [];
  const daySet = new Set<string>();
  for (const rawDay of raw.days ?? []) {
    const date = normalizeDateValue(rawDay.date);
    if (!date || daySet.has(date)) {
      continue;
    }
    const weekday = resolveWeekday(rawDay.weekday, date);
    const parsedDayOfMonth = rawDay.dayOfMonth;
    const dayOfMonth =
      Number.isFinite(parsedDayOfMonth) && parsedDayOfMonth > 0
        ? parsedDayOfMonth
        : Number(date.slice(8, 10));
    days.push({
      date,
      dayOfMonth,
      weekday,
      weekdayLabel: getWeekdayLabel(weekday),
      isWeekend: weekday === 6 || weekday === 7,
    });
    daySet.add(date);
  }

  const workers: MatrixWorker[] = [];
  const workerSet = new Set<number>();
  for (const rawWorker of raw.workers ?? []) {
    const workerId = rawWorker.workerId;
    if (!Number.isFinite(workerId) || workerSet.has(workerId)) {
      continue;
    }
    const hasBackendTotals =
      rawWorker.confirmed !== undefined && rawWorker.confirmed !== null;
    workers.push({
      workerId,
      workerName: (rawWorker.workerName ?? '').trim() || '未命名工人',
      entryDate: normalizeDateValue(rawWorker.entryDate),
      leaveDate: normalizeDateValue(rawWorker.leaveDate),
      activeStartDate: normalizeDateValue(rawWorker.activeStartDate),
      activeEndDate: normalizeDateValue(rawWorker.activeEndDate),
      confirmed: normalizeTotals(rawWorker.confirmed),
      unconfirmed: normalizeTotals(rawWorker.unconfirmed),
      hasBackendTotals:
        hasBackendTotals ||
        (rawWorker.unconfirmed !== undefined && rawWorker.unconfirmed !== null),
    });
    workerSet.add(workerId);
  }

  const cells = new Map<string, MatrixCell>();
  for (const rawCell of raw.cells ?? []) {
    const workerId = rawCell.workerId;
    const date = normalizeDateValue(rawCell.date);
    if (
      !Number.isFinite(workerId) ||
      !date ||
      !workerSet.has(workerId) ||
      !daySet.has(date)
    ) {
      continue;
    }
    const attendance = hasAttendanceRecord(rawCell.attendance)
      ? rawCell.attendance
      : null;
    const lunch = hasMealRecord(rawCell.lunch) ? rawCell.lunch : null;
    const dinner = hasMealRecord(rawCell.dinner) ? rawCell.dinner : null;
    if (!attendance && !lunch && !dinner) {
      continue;
    }
    cells.set(getCellKey(workerId, date), {
      workerId,
      date,
      attendance,
      lunch,
      dinner,
    });
  }

  const backendColumns = new Map<string, SplitSummary>();
  for (const column of raw.columns ?? []) {
    const date = normalizeDateValue(column.date);
    if (!date || !daySet.has(date)) {
      continue;
    }
    backendColumns.set(date, normalizeSplit(column));
  }

  return {
    projectId: raw.projectId,
    projectName: (raw.projectName ?? '').trim() || `项目 ${raw.projectId}`,
    projectStartDate: normalizeDateValue(raw.projectStartDate),
    projectEndDate: normalizeDateValue(raw.projectEndDate),
    selectedMonth: normalizeMonthValue(raw.selectedMonth),
    firstMonth: normalizeMonthValue(raw.firstMonth),
    lastMonth: normalizeMonthValue(raw.lastMonth),
    rangeStartDate: normalizeDateValue(raw.rangeStartDate),
    rangeEndDate: normalizeDateValue(raw.rangeEndDate),
    hasRecords: raw.hasRecords,
    days,
    workers,
    cells,
    backendColumns,
    backendGrandTotals: raw.grandTotals
      ? normalizeSplit(raw.grandTotals)
      : undefined,
  };
}

export function filterWorkersByName(
  workers: MatrixWorker[],
  keyword: string,
): MatrixWorker[] {
  const text = keyword.trim().toLocaleLowerCase();
  if (!text) {
    return workers;
  }
  return workers.filter((worker) =>
    worker.workerName.toLocaleLowerCase().includes(text),
  );
}

export function getSplitTotals(
  split: SplitSummary,
  confirmation: RecordConfirmation,
): MatrixTotals {
  return confirmation === 'confirmed' ? split.confirmed : split.unconfirmed;
}

export function getAttendanceDaySubline(totals: MatrixTotals): string {
  return `全 ${formatCount(totals.fullDays)} · 半 ${formatCount(totals.halfDays)} · 假 ${formatCount(totals.leaveDays)} · 登记 ${formatCount(totals.attendanceCount)} 条`;
}

export function getMealPortions(totals: MatrixTotals): number {
  return totals.lunchPortions + totals.dinnerPortions;
}
