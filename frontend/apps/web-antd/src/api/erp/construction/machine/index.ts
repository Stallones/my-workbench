import type { PageParam, PageResult } from '@vben/request';

import { requestClient } from '#/api/request';

export namespace ErpConstructionMachineApi {
  // ==================== 机械档案 ====================

  /** 机械档案 */
  export interface Machine {
    id?: number; // 机械编号
    no?: string; // 机械编号（JX 前缀）
    name: string; // 机械名称
    model?: string; // 型号/规格
    plateOrSerial?: string; // 车牌号/出厂机身号
    ownershipType: string; // 权属类型：LEASED 外租 / OWNED 自有
    supplierId?: number; // 默认出租供应商编号
    supplierName?: string; // 供应商名称
    billingUnit?: string; // 计费方式，当前固定 DAY
    defaultDailyRate?: number; // 默认参考日租单价
    fuelIncluded?: boolean; // 租金是否含油
    repairIncluded?: boolean; // 租金是否含修
    status?: number; // 状态：0 启用 / 1 停用
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }

  /** 机械档案分页查询参数 */
  export interface MachinePageParam extends PageParam {
    no?: string;
    name?: string;
    plateOrSerial?: string;
    ownershipType?: string;
    supplierId?: number;
    fuelIncluded?: boolean;
    repairIncluded?: boolean;
    status?: number;
  }

  /** 机械档案新增/修改请求 */
  export interface MachineSaveReq {
    id?: number;
    name: string;
    model?: string;
    plateOrSerial?: string;
    ownershipType: string;
    supplierId?: number;
    billingUnit?: string;
    defaultDailyRate?: number;
    fuelIncluded?: boolean;
    repairIncluded?: boolean;
    status?: number;
    remark?: string;
  }

  /** 机械精简列表项 */
  export interface MachineSimple {
    id: number;
    no?: string;
    name: string;
    model?: string;
    ownershipType?: string;
    supplierId?: number;
    defaultDailyRate?: number;
    fuelIncluded?: boolean;
    repairIncluded?: boolean;
    status?: number;
  }

  /** 单机机械成本统计查询参数 */
  export interface MachineCostSummaryParam {
    projectId?: number;
    periodYm?: string;
  }

  /** 单机机械成本统计行 */
  export interface MachineCostSummary {
    machineId?: number; // 机械编号；为空表示未指定机械的公共油修
    machineNo?: string;
    machineName?: string;
    ownershipType?: string;
    settlementAmount?: number; // 台班月结租金
    reimburseAmount?: number; // 油料/维修报销金额
    otherEntryAmount?: number; // 其他直接计入机械成本的支出
    totalAmount?: number; // 全口径合计
    publicExpense?: boolean; // 是否为未指定机械的公共成本兜底行
  }

  // ==================== 机械台班 ====================

  /** 机械台班 */
  export interface MachineShift {
    id?: number; // 台班编号
    no?: string; // 台班单号（TB 前缀）
    projectId?: number;
    projectName?: string;
    machineId?: number;
    machineNo?: string;
    machineName?: string;
    supplierId?: number;
    supplierName?: string;
    contractId?: number;
    contractNo?: string;
    workDate?: number[] | string; // 作业日期（后端 LocalDate 可能为数组）
    periodYm?: string; // 账期 YYYY-MM
    shiftDays?: number; // 台班天数
    dailyRate?: number; // 日租单价
    amount?: number; // 台班金额
    paidAmount?: number; // 已付金额（机械付款直接核销）
    unpaidAmount?: number; // 未付金额（后端计算；前端可按 amount - paidAmount 兜底）
    overtimeConfirmed?: boolean; // 同机同日超 1 天确认标志
    overtimeReason?: string; // 同机同日超 1 天原因
    operatorName?: string; // 机手/联系人
    workContent?: string; // 作业内容/部位摘要
    status?: number; // 状态：0 草稿 / 10 已确认 / 40 已作废
    statusName?: string;
    settlementId?: number; // 历史月结单编号；V53 后不再主动生成
    settlementNo?: string; // 历史月结单号
    confirmTime?: string;
    confirmUserId?: number;
    confirmedBy?: string;
    remark?: string;
    createTime?: string;
  }

  /** 机械台班分页查询参数 */
  export interface MachineShiftPageParam extends PageParam {
    projectId?: number;
    machineId?: number;
    supplierId?: number;
    contractId?: number;
    periodYm?: string;
    workDate?: string[]; // 作业日期区间 [开始, 结束]
    status?: number;
    settled?: boolean;
  }

  /** 机械台班新增/修改请求 */
  export interface MachineShiftSaveReq {
    id?: number;
    projectId: number;
    machineId: number;
    contractId?: number;
    workDate: string; // YYYY-MM-DD
    shiftDays: number;
    dailyRate: number;
    overtimeConfirmed?: boolean;
    overtimeReason?: string;
    operatorName?: string;
    workContent?: string;
    remark?: string;
  }

  /** 机械台班批量录入请求 */
  export interface MachineShiftBatchSaveReq {
    items: MachineShiftSaveReq[];
  }

  /** 待结算台班池查询参数 */
  export interface MachineShiftUnsettleListParam {
    supplierId: number;
    projectId?: number;
    periodYm?: string;
  }

  // ==================== 机械月结 ====================

  /** 机械月结明细 */
  export interface MachineSettlementItem {
    id?: number;
    settlementId?: number;
    itemType: string; // SHIFT 台班 / ADJUST 调整
    itemTypeName?: string;
    projectId?: number;
    projectName?: string;
    shiftId?: number;
    shiftNo?: string;
    machineId?: number;
    machineNo?: string;
    machineName?: string;
    workDate?: number[] | string;
    shiftDays?: number;
    dailyRate?: number;
    amount?: number;
    description?: string; // 费用/调整说明
    isActive?: number; // 是否生效占用：1 是 / 0 否
    remark?: string;
  }

  /** 机械月结按项目汇总 */
  export interface MachineSettlementProjectAmount {
    projectId?: number;
    projectName?: string;
    amount?: number;
  }

  /** 机械月结关联付款记录 */
  export interface MachineSettlementPayment {
    paymentId?: number;
    paymentNo?: string;
    paymentDate?: number[] | string;
    amount?: number;
    status?: number; // 付款单状态
    statusName?: string;
    itemStatus?: number; // 付款明细状态：0 待处理 / 10 成功 / 20 失败
    failReason?: string;
  }

  /** 机械月结 */
  export interface MachineSettlement {
    id?: number;
    no?: string; // 结算单号（JXJS 前缀）
    supplierId?: number;
    supplierName?: string;
    projectId?: number; // 单项目快捷字段；跨项目时为空
    projectName?: string;
    contractId?: number;
    contractNo?: string;
    periodYm?: string;
    settleDate?: number[] | string;
    shiftAmount?: number;
    adjustAmount?: number;
    payableAmount?: number;
    paidAmount?: number;
    unpaidAmount?: number;
    status?: number; // 0 草稿 / 10 已确认 / 15 部分付款 / 20 已付清 / 40 已作废
    statusName?: string;
    confirmTime?: string;
    confirmUserId?: number;
    confirmedBy?: string;
    remark?: string;
    createTime?: string;
    items?: MachineSettlementItem[];
    projectAmounts?: MachineSettlementProjectAmount[];
    payments?: MachineSettlementPayment[];
  }

  /** 机械月结分页查询参数 */
  export interface MachineSettlementPageParam extends PageParam {
    no?: string;
    supplierId?: number;
    projectId?: number;
    periodYm?: string;
    status?: number;
    settleDate?: string[]; // 结算日期区间 [开始, 结束]
  }

  /** 机械月结明细新增/修改请求 */
  export interface MachineSettlementItemSaveReq {
    itemType: string;
    projectId: number;
    shiftId?: number;
    machineId?: number;
    amount?: number;
    description?: string;
    remark?: string;
  }

  /** 机械月结新增/修改请求 */
  export interface MachineSettlementSaveReq {
    id?: number;
    supplierId: number;
    contractId?: number;
    periodYm: string;
    settleDate: string; // YYYY-MM-DD
    remark?: string;
    items: MachineSettlementItemSaveReq[];
  }
}

// ==================== 机械档案 ====================

/** 查询机械档案分页 */
export function getMachinePage(
  params: ErpConstructionMachineApi.MachinePageParam,
) {
  return requestClient.get<PageResult<ErpConstructionMachineApi.Machine>>(
    '/erp/machine/page',
    { params },
  );
}

/** 查询启用机械精简列表（可按权属过滤） */
export function getMachineSimpleList(params?: {
  ownershipType?: string;
  status?: number;
}) {
  return requestClient.get<ErpConstructionMachineApi.MachineSimple[]>(
    '/erp/machine/simple-list',
    { params },
  );
}

/** 查询机械档案详情 */
export function getMachine(id: number) {
  return requestClient.get<ErpConstructionMachineApi.Machine>(
    `/erp/machine/get?id=${id}`,
  );
}

/** 新增机械档案 */
export function createMachine(data: ErpConstructionMachineApi.MachineSaveReq) {
  return requestClient.post<number>('/erp/machine/create', data);
}

/** 修改机械档案 */
export function updateMachine(data: ErpConstructionMachineApi.MachineSaveReq) {
  return requestClient.put<boolean>('/erp/machine/update', data);
}

/** 启用 / 停用机械档案 */
export function updateMachineStatus(id: number, status: number) {
  return requestClient.put<boolean>(
    `/erp/machine/update-status?id=${id}&status=${status}`,
  );
}

/** 删除机械档案 */
export function deleteMachine(id: number) {
  return requestClient.delete<boolean>(`/erp/machine/delete?id=${id}`);
}

/** 查询单机机械成本统计 */
export function getMachineCostSummary(
  params: ErpConstructionMachineApi.MachineCostSummaryParam,
) {
  return requestClient.get<ErpConstructionMachineApi.MachineCostSummary[]>(
    '/erp/machine/cost-summary',
    { params },
  );
}

// ==================== 机械台班 ====================

/** 查询机械台班分页 */
export function getMachineShiftPage(
  params: ErpConstructionMachineApi.MachineShiftPageParam,
) {
  return requestClient.get<PageResult<ErpConstructionMachineApi.MachineShift>>(
    '/erp/machine-shift/page',
    { params },
  );
}

/** 查询待结算台班池 */
export function getMachineShiftUnsettleList(
  params: ErpConstructionMachineApi.MachineShiftUnsettleListParam,
) {
  return requestClient.get<ErpConstructionMachineApi.MachineShift[]>(
    '/erp/machine-shift/unsettle-list',
    { params },
  );
}

/** 查询机械台班详情 */
export function getMachineShift(id: number) {
  return requestClient.get<ErpConstructionMachineApi.MachineShift>(
    `/erp/machine-shift/get?id=${id}`,
  );
}

/** 新增机械台班 */
export function createMachineShift(
  data: ErpConstructionMachineApi.MachineShiftSaveReq,
) {
  return requestClient.post<number>('/erp/machine-shift/create', data);
}

/** 批量录入机械台班 */
export function batchCreateMachineShifts(
  data: ErpConstructionMachineApi.MachineShiftBatchSaveReq,
) {
  return requestClient.post<number[]>('/erp/machine-shift/batch-create', data);
}

/** 新增并确认机械台班 */
export function createAndConfirmMachineShift(
  data: ErpConstructionMachineApi.MachineShiftSaveReq,
) {
  return requestClient.post<number>(
    '/erp/machine-shift/create-and-confirm',
    data,
  );
}

/** 修改机械台班 */
export function updateMachineShift(
  data: ErpConstructionMachineApi.MachineShiftSaveReq,
) {
  return requestClient.put<boolean>('/erp/machine-shift/update', data);
}

/** 删除机械台班 */
export function deleteMachineShift(id: number) {
  return requestClient.delete<boolean>(`/erp/machine-shift/delete?id=${id}`);
}

/** 批量确认机械台班 */
export function confirmMachineShifts(ids: number[]) {
  return requestClient.post<boolean>('/erp/machine-shift/confirm', ids);
}

/** 反确认机械台班（回草稿） */
export function unconfirmMachineShift(id: number) {
  return requestClient.post<boolean>(`/erp/machine-shift/unconfirm?id=${id}`);
}

/** 作废机械台班 */
export function voidMachineShift(id: number) {
  return requestClient.post<boolean>(`/erp/machine-shift/void?id=${id}`);
}

// ==================== 机械月结 ====================

/** 查询机械月结分页 */
export function getMachineSettlementPage(
  params: ErpConstructionMachineApi.MachineSettlementPageParam,
) {
  return requestClient.get<
    PageResult<ErpConstructionMachineApi.MachineSettlement>
  >('/erp/machine-settlement/page', { params });
}

/** 查询机械月结详情（含明细与按项目汇总） */
export function getMachineSettlement(id: number) {
  return requestClient.get<ErpConstructionMachineApi.MachineSettlement>(
    `/erp/machine-settlement/get?id=${id}`,
  );
}

/** 查询机械月结明细 */
export function getMachineSettlementItems(id: number) {
  return requestClient.get<ErpConstructionMachineApi.MachineSettlementItem[]>(
    `/erp/machine-settlement/list-items?id=${id}`,
  );
}

/** 新增机械月结草稿 */
export function createMachineSettlement(
  data: ErpConstructionMachineApi.MachineSettlementSaveReq,
) {
  return requestClient.post<number>('/erp/machine-settlement/create', data);
}

/** 修改机械月结草稿 */
export function updateMachineSettlement(
  data: ErpConstructionMachineApi.MachineSettlementSaveReq,
) {
  return requestClient.put<boolean>('/erp/machine-settlement/update', data);
}

/** 删除机械月结草稿 */
export function deleteMachineSettlement(id: number) {
  return requestClient.delete<boolean>(
    `/erp/machine-settlement/delete?id=${id}`,
  );
}

/** 确认过账机械月结 */
export function confirmMachineSettlement(id: number) {
  return requestClient.post<boolean>(
    `/erp/machine-settlement/confirm?id=${id}`,
  );
}

/** 作废机械月结 */
export function voidMachineSettlement(id: number) {
  return requestClient.post<boolean>(`/erp/machine-settlement/void?id=${id}`);
}
