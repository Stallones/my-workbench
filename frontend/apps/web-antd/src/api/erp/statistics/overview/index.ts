import { requestClient } from '#/api/request';

export namespace ErpOverviewApi {
  export interface Kpi {
    projectTotal: number;
    projectActive: number;
    projectNotStarted: number;
    workerActive: number;
    todayAttendance: number;
    monthPurchaseInCount: number;
    monthPurchaseInAmount: number;
    monthShiftDays: number;
    monthDailyMeasureAmount: number;
  }

  export interface TodoItem {
    key: string;
    count: number;
    extraGlobalCount?: null | number;
  }

  export interface AttendanceTrendItem {
    date: string;
    headcount: number;
  }

  export interface ProjectItem {
    id: number;
    name: string;
    status: number;
    startDate?: null | string;
    todayAttendance: number;
    monthDailyMeasureAmount: number;
    pendingCount: number;
  }

  export interface StockSummary {
    ownerAItemCount: number;
    ownerBItemCount: number;
  }

  export interface OverviewRespVO {
    today: string;
    projectId?: null | number;
    kpi: Kpi;
    todos: TodoItem[];
    attendanceTrend: AttendanceTrendItem[];
    projects: ProjectItem[];
    stock: StockSummary;
  }
}

/** 获得 ERP 非财务经营概览 */
export function getErpOverview(params?: { projectId?: number }) {
  return requestClient.get<ErpOverviewApi.OverviewRespVO>(
    '/erp/overview/summary',
    { params },
  );
}
