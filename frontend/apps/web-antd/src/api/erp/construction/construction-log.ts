import type { PageParam, PageResult } from '@vben/request';

import { requestClient } from '#/api/request';

export namespace ErpConstructionLogApi {
  export interface ConstructionLogMaterial {
    id?: number;
    logId?: number;
    sortOrder?: number;
    sourceStockInId?: number;
    sourceStockInItemId?: number;
    materialName?: string;
    positionNo?: string;
    unit?: string;
    quantity?: number;
    qualityCertStatus?: string;
    arrivalDateText?: string;
    isDailyArrival?: boolean;
    strikethrough?: boolean;
    remark?: string;
  }

  export interface ConstructionLog {
    id?: number;
    projectId: number;
    projectName?: string;
    logNo?: string;
    logDate: string;
    engineeringName?: string;
    constructionUnit?: string;
    workerCount?: number;
    managerCount?: number;
    machineryDesc?: string;
    weatherTypes?: string[];
    tempMin?: string;
    tempMax?: string;
    dailyArrivalText?: string;
    overallProgress?: string;
    todayWorkSummary?: string;
    tomorrowWorkPlan?: string;
    coordinationIssues?: string;
    sourceType?: 'AI' | 'MANUAL';
    remark?: string;
    createTime?: string;
    materialCount?: number;
    materials?: ConstructionLogMaterial[];
  }

  export interface ConstructionLogDefaults {
    logNo: string;
    engineeringName: string;
    constructionUnit: string;
    dailyArrivalText: string;
    materials: ConstructionLogMaterial[];
  }

  export interface ConstructionLogMaterialPull {
    dailyArrivalText: string;
    materials: ConstructionLogMaterial[];
  }

  export interface ConstructionLogPageParam extends PageParam {
    projectId?: number;
    logNo?: string;
    logDate?: string[];
    sourceType?: string;
    keyword?: string;
  }

  export interface ConstructionLogSaveReq {
    id?: number;
    projectId: number;
    logNo?: string;
    logDate: string;
    engineeringName?: string;
    constructionUnit?: string;
    workerCount?: number;
    managerCount?: number;
    machineryDesc?: string;
    weatherTypes?: string[];
    tempMin?: string;
    tempMax?: string;
    dailyArrivalText?: string;
    overallProgress?: string;
    todayWorkSummary?: string;
    tomorrowWorkPlan?: string;
    coordinationIssues?: string;
    sourceType?: string;
    remark?: string;
    materials?: ConstructionLogMaterial[];
  }
}

/** 查询新建施工日志默认带出值 */
export function getConstructionLogDefaults(projectId: number, logDate?: string) {
  return requestClient.get<ErpConstructionLogApi.ConstructionLogDefaults>(
    '/erp/construction-log/defaults',
    { params: { projectId, logDate } },
  );
}

/** 拉取截至指定日期的甲供入库材料 */
export function pullConstructionLogMaterials(
  projectId: number,
  logDate?: string,
) {
  return requestClient.get<ErpConstructionLogApi.ConstructionLogMaterialPull>(
    '/erp/construction-log/pull-materials',
    { params: { projectId, logDate } },
  );
}

/** 查询施工日志分页 */
export function getConstructionLogPage(
  params: ErpConstructionLogApi.ConstructionLogPageParam,
) {
  return requestClient.get<PageResult<ErpConstructionLogApi.ConstructionLog>>(
    '/erp/construction-log/page',
    { params },
  );
}

/** 查询施工日志详情 */
export function getConstructionLog(id: number) {
  return requestClient.get<ErpConstructionLogApi.ConstructionLog>(
    '/erp/construction-log/get',
    { params: { id } },
  );
}

/** 创建施工日志 */
export function createConstructionLog(
  data: ErpConstructionLogApi.ConstructionLogSaveReq,
) {
  return requestClient.post<number>('/erp/construction-log/create', data);
}

/** 更新施工日志 */
export function updateConstructionLog(
  data: ErpConstructionLogApi.ConstructionLogSaveReq,
) {
  return requestClient.put<boolean>('/erp/construction-log/update', data);
}

/** 删除施工日志 */
export function deleteConstructionLog(id: number) {
  return requestClient.delete<boolean>('/erp/construction-log/delete', {
    params: { id },
  });
}

/** 导出施工日志双页 PDF */
export function exportConstructionLogPdf(id: number) {
  return requestClient.download<Blob>('/erp/construction-log/export-pdf', {
    params: { id },
  });
}
