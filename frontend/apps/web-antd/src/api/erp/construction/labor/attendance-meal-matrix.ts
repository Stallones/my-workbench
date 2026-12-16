import { requestClient } from '#/api/request';

export namespace ErpAttendanceMealMatrixApi {
  /** 考勤明细 */
  export interface AttendanceDetail {
    /** 记工单状态：10 为确认态，其余为非确认态 */
    status?: null | number;
    attendanceType?: null | string;
    normalHours?: null | number;
    overtimeHours?: null | number;
    amount?: null | number;
    remark?: null | string;
    workLogId?: null | number;
    itemId?: null | number;
  }

  /** 餐费明细 */
  export interface MealDetail {
    /** 餐费记录状态：10 为确认态，其余为非确认态 */
    status?: null | number;
    mealPortions?: null | number;
    unitPrice?: null | number;
    amount?: null | number;
    remark?: null | string;
    recordId?: null | number;
    itemId?: null | number;
  }

  /** 矩阵单元格 */
  export interface Cell {
    workerId: number;
    date: string;
    attendance?: AttendanceDetail | null;
    lunch?: MealDetail | null;
    dinner?: MealDetail | null;
  }

  /** 日期列 */
  export interface Day {
    date: string;
    dayOfMonth: number;
    /** 1 至 7 表示周一至周日 */
    weekday: number | string;
  }

  /** 合计 */
  export interface Totals {
    /** 考勤登记次数（FULL/HALF/LEAVE 各算 1 条） */
    attendanceCount: number;
    /** 出勤人日：FULL=1、HALF=0.5、LEAVE=0 */
    attendanceDays: number;
    fullDays: number;
    halfDays: number;
    leaveDays: number;
    normalHours: number;
    overtimeHours: number;
    attendanceAmount: number;
    lunchPortions: number;
    dinnerPortions: number;
    mealAmount: number;
  }

  /** 确认态 / 非确认态合计 */
  export interface SplitTotals {
    confirmed?: null | Totals;
    unconfirmed?: null | Totals;
  }

  /** 工人行 */
  export interface Worker {
    workerId: number;
    workerName: string;
    entryDate?: null | string;
    leaveDate?: null | string;
    activeStartDate?: null | string;
    activeEndDate?: null | string;
    confirmed?: null | Totals;
    unconfirmed?: null | Totals;
  }

  /** 日期列合计 */
  export interface ColumnTotals extends SplitTotals {
    date: string;
  }

  /** 月度考勤就餐汇总矩阵 */
  export interface MonthlyMatrix {
    projectId: number;
    projectName: string;
    projectStartDate?: null | string;
    projectEndDate?: null | string;
    selectedMonth?: null | string;
    firstMonth?: null | string;
    lastMonth?: null | string;
    rangeStartDate?: null | string;
    rangeEndDate?: null | string;
    hasRecords: boolean;
    days: Day[];
    workers: Worker[];
    cells: Cell[];
    columns: ColumnTotals[];
    grandTotals?: null | SplitTotals;
  }
}

/** 查询项目月度考勤就餐汇总矩阵；month 为空时由后端返回最新记录月 */
export function getAttendanceMealMatrixMonthly(params: {
  month?: string;
  projectId: number;
}) {
  const query: { month?: string; projectId: number } = {
    projectId: params.projectId,
  };
  if (params.month) {
    query.month = params.month;
  }
  return requestClient.get<ErpAttendanceMealMatrixApi.MonthlyMatrix>(
    '/erp/construction/labor/attendance-meal-matrix/monthly',
    { params: query },
  );
}
