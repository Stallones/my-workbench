import type { ErpConstructionMealApi } from '#/api/erp/construction/labor/meal-record';

export type DailyTask = 'attendance' | 'meal';

export type MealType = ErpConstructionMealApi.MealType;

export type StatusTone = 'confirmed' | 'draft' | 'neutral' | 'submitted';

export interface StatusMeta {
  color: string;
  label: string;
  tone: StatusTone;
}

export interface AttendanceRosterRow {
  amount: number;
  attendanceType?: string;
  dailyWage?: number;
  normalHours?: number;
  overtimeHours?: number;
  overtimeMultiplier: number;
  overtimePay: number;
  remark?: string;
  retainedFromRecord: boolean;
  workTypeId?: number;
  workTypeName?: string;
  workerId: number;
  workerName: string;
  workerNo?: string;
}

export interface AttendanceSummary {
  amount: number;
  full: number;
  half: number;
  leave: number;
  registered: number;
  total: number;
  unregistered: number;
}

export interface MealRosterRow {
  checkedInToday?: boolean;
  dined: boolean;
  mealPortions?: number;
  remark?: string;
  retainedFromRecord: boolean;
  workTypeId?: number;
  workTypeName?: string;
  workerId: number;
  workerName: string;
  workerNo?: string;
}

export interface MealSummary {
  amount: number;
  dinerCount: number;
  portionCount: number;
}

export interface SaveResult {
  message?: string;
  notify?: boolean;
  ok: boolean;
}

export interface PendingContextChange {
  date: string;
  projectId?: number;
}
