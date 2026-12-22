import type { PageParam, PageResult } from '@vben/request';

import { requestClient } from '#/api/request';

export namespace ErpConstructionMealApi {
  /** 餐次类型 */
  export type MealType = 'DINNER' | 'LUNCH';

  /** 餐费勾选候选工人 */
  export interface MealRecordCandidate {
    workerId: number;
    workerNo?: string;
    workerName: string;
    workTypeId?: number;
    workTypeName?: string;
    checkedInToday?: boolean;
  }

  /** 月度每日中/晚餐登记状态 */
  export interface MealRecordMonthStatus {
    mealDate: string;
    lunchStatus?: number;
    dinnerStatus?: number;
    lunchCount?: number;
    dinnerCount?: number;
    lunchAmount?: number;
    dinnerAmount?: number;
  }

  /** 餐费统计工人明细 */
  export interface MealRecordItem {
    id?: number;
    recordId?: number;
    workerId: number;
    workerNo?: string;
    workerName?: string;
    workTypeId?: number;
    workTypeName?: string;
    mealPortions: number;
    unitPrice?: number;
    amount?: number;
    remark?: string;
  }

  /** 餐费统计主记录 */
  export interface MealRecord {
    id?: number;
    no?: string;
    projectId: number;
    projectName?: string;
    mealDate: string;
    mealType: MealType;
    mealTypeName?: string;
    mealCount?: number;
    unitPrice: number;
    totalAmount?: number;
    payeeName?: string;
    status?: number;
    settlementId?: number;
    settlementNo?: string;
    settlementRecordCount?: number;
    paidAmount?: number;
    unpaidAmount?: number;
    paymentStatus?: number;
    recorderUserId?: number;
    confirmUserId?: number;
    confirmTime?: string;
    remark?: string;
    createTime?: string;
    items?: MealRecordItem[];
  }

  /** 餐费统计保存入参 */
  export interface MealRecordSaveReq {
    projectId: number;
    mealDate: string;
    mealType: MealType;
    unitPrice: number;
    payeeName?: string;
    remark?: string;
    items: Array<{
      mealPortions: number;
      remark?: string;
      workerId: number;
    }>;
  }

  /** 餐费统计分页/汇总查询入参 */
  export interface MealRecordPageReq extends PageParam {
    mealDateRange?: [string, string];
    mealType?: MealType;
    payeeName?: string;
    paymentStatus?: number;
    projectId?: number;
    status?: number;
    settlementId?: number;
  }

  /** 餐费统计汇总 */
  export interface MealRecordSummary {
    recordCount: number;
    totalMealCount: number;
    lunchCount: number;
    dinnerCount: number;
    totalAmount: number;
    paidAmount: number;
    unpaidAmount: number;
    draftAmount?: number;
    confirmedAmount?: number;
  }

  /** 批量确认汇总入应付响应 */
  export interface MealRecordBatchConfirmResp {
    confirmedRecordCount: number;
    settlementCount: number;
    settlementIds: number[];
    settlementNos: string[];
  }

  /** 餐费汇总应付单 */
  export interface MealSettlement {
    id: number;
    no: string;
    projectId: number;
    projectName?: string;
    payeeName?: string;
    startDate: string;
    endDate: string;
    recordCount: number;
    mealCount: number;
    lunchCount: number;
    dinnerCount: number;
    totalAmount: number;
    paidAmount: number;
    unpaidAmount: number;
    pendingPaymentAmount?: number;
    pendingPaymentNos?: string[];
    status: number;
    paymentStatus: number;
    confirmUserId?: number;
    confirmTime?: string;
    remark?: string;
    createTime?: string;
    records?: MealRecord[];
  }

  /** 餐费汇总应付单分页/统计入参 */
  export interface MealSettlementPageReq extends PageParam {
    dateRange?: [string, string];
    no?: string;
    payeeName?: string;
    paymentStatus?: number;
    projectId?: number;
  }

  /** 餐费汇总应付单统计 */
  export interface MealSettlementSummary {
    settlementCount: number;
    recordCount: number;
    totalMealCount: number;
    lunchCount: number;
    dinnerCount: number;
    totalAmount: number;
    paidAmount: number;
    unpaidAmount: number;
  }
}

/** 查询候选工人（含当日签到标记） */
export function getMealRecordCandidates(params: {
  mealDate: string;
  projectId: number;
}) {
  return requestClient.get<ErpConstructionMealApi.MealRecordCandidate[]>(
    '/erp/construction/meal-record/candidates',
    { params },
  );
}

/** 查询项目默认餐标单价 */
export function getMealDefaultUnitPrice(params: {
  mealType?: ErpConstructionMealApi.MealType;
  projectId: number;
}) {
  return requestClient.get<null | number>(
    '/erp/construction/meal-record/default-unit-price',
    { params },
  );
}

/** 按项目、日期与餐次查询单条餐费记录 */
export function getMealRecordByDate(params: {
  mealDate: string;
  mealType: ErpConstructionMealApi.MealType;
  projectId: number;
}) {
  return requestClient.get<ErpConstructionMealApi.MealRecord | null>(
    '/erp/construction/meal-record/get-by-date',
    { params },
  );
}

/** 查询某月每日中餐/晚餐登记状态 */
export function getMealRecordMonthStatus(params: {
  monthYm: string;
  projectId: number;
}) {
  return requestClient.get<ErpConstructionMealApi.MealRecordMonthStatus[]>(
    '/erp/construction/meal-record/month-status',
    { params },
  );
}

/** 查询餐费记录详情 */
export function getMealRecord(id: number) {
  return requestClient.get<ErpConstructionMealApi.MealRecord>(
    '/erp/construction/meal-record/get',
    { params: { id } },
  );
}

/** 查询餐费记录分页 */
export function getMealRecordPage(
  params: ErpConstructionMealApi.MealRecordPageReq,
) {
  return requestClient.get<PageResult<ErpConstructionMealApi.MealRecord>>(
    '/erp/construction/meal-record/page',
    { params },
  );
}

/** 查询餐费记录汇总 */
export function getMealRecordSummary(
  params: Omit<ErpConstructionMealApi.MealRecordPageReq, 'pageNo' | 'pageSize'>,
) {
  return requestClient.get<ErpConstructionMealApi.MealRecordSummary>(
    '/erp/construction/meal-record/summary',
    { params },
  );
}

/** 保存餐费记录草稿 */
export function saveMealRecord(data: ErpConstructionMealApi.MealRecordSaveReq) {
  return requestClient.post<number>(
    '/erp/construction/meal-record/save',
    data,
  );
}

/** 保存并确认餐费记录入应付 */
export function saveAndConfirmMealRecord(
  data: ErpConstructionMealApi.MealRecordSaveReq,
) {
  return requestClient.post<number>(
    '/erp/construction/meal-record/save-and-confirm',
    data,
  );
}

/** 确认餐费记录入应付 */
export function confirmMealRecord(id: number) {
  return requestClient.post<boolean>(
    '/erp/construction/meal-record/confirm',
    null,
    { params: { id } },
  );
}

/** 批量确认餐费记录并按项目与收款方汇总入应付 */
export function confirmMealRecordBatch(ids: number[], remark?: string) {
  return requestClient.post<ErpConstructionMealApi.MealRecordBatchConfirmResp>(
    '/erp/construction/meal-record/confirm-batch',
    { ids, remark },
  );
}

/** 退回历史直进餐费记录回草稿 */
export function unconfirmMealRecord(id: number) {
  return requestClient.post<boolean>(
    '/erp/construction/meal-record/unconfirm',
    null,
    { params: { id } },
  );
}

/** 查询餐费汇总应付单分页 */
export function getMealSettlementPage(
  params: ErpConstructionMealApi.MealSettlementPageReq,
) {
  return requestClient.get<PageResult<ErpConstructionMealApi.MealSettlement>>(
    '/erp/construction/meal-record/settlement/page',
    { params },
  );
}

/** 查询餐费汇总应付单统计 */
export function getMealSettlementSummary(
  params: Omit<
    ErpConstructionMealApi.MealSettlementPageReq,
    'pageNo' | 'pageSize'
  >,
) {
  return requestClient.get<ErpConstructionMealApi.MealSettlementSummary>(
    '/erp/construction/meal-record/settlement/summary',
    { params },
  );
}

/** 查询餐费汇总应付单详情 */
export function getMealSettlement(id: number) {
  return requestClient.get<ErpConstructionMealApi.MealSettlement>(
    '/erp/construction/meal-record/settlement/get',
    { params: { id } },
  );
}

/** 退回餐费汇总应付单（解绑全部子记录回草稿） */
export function returnMealSettlement(id: number) {
  return requestClient.post<boolean>(
    '/erp/construction/meal-record/settlement/return',
    null,
    { params: { id } },
  );
}

/** 删除草稿餐费记录 */
export function deleteMealRecord(id: number) {
  return requestClient.delete<boolean>(
    '/erp/construction/meal-record/delete',
    { params: { id } },
  );
}
