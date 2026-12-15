import type { PageParam, PageResult } from '@vben/request';

import { requestClient } from '#/api/request';

export namespace ErpConstructionLaborApi {
  /** 工种 */
  export interface WorkType {
    id?: number; // 工种编号
    code: string; // 工种编码
    name: string; // 工种名称
    defaultDailyWage?: number; // 默认日工价（元/天）
    status: number; // 状态
    sort: number; // 显示顺序
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }

  /** 工人档案 */
  export interface Worker {
    id?: number; // 工人编号
    no: string; // 工号
    name: string; // 姓名
    idCard?: string; // 身份证号（脱敏后带 *，编辑时留空表示不修改）
    mobile?: string; // 手机号
    workTypeId?: number; // 工种编号
    workTypeName?: string; // 工种名称
    workTypeDefaultDailyWage?: number; // 工种默认日工价（元/天）
    defaultDailyWage?: number; // 默认日工价（元/天），为空表示使用工种默认工价
    effectiveDailyWage?: number; // 有效日工价（元/天）：个人默认优先，否则取工种默认
    bankName?: string; // 开户行
    bankAccount?: string; // 银行卡号（脱敏后带 *，编辑时留空表示不修改）
    bankAccountName?: string; // 户名
    taxType: string; // 扣税方式
    entryDate?: string; // 进场日期
    leaveDate?: string; // 退场日期
    status: number; // 状态
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }

  /** 班组 */
  export interface Team {
    id?: number; // 班组编号
    no: string; // 班组编号
    name: string; // 班组名称
    projectId?: number; // 项目编号
    projectName?: string; // 项目名称
    workTypeId?: number; // 工种编号
    workTypeName?: string; // 工种名称
    leaderWorkerId?: number; // 班组长工人编号
    leaderWorkerName?: string; // 班组长姓名
    status: number; // 状态
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }

  /** 班组成员 */
  export interface TeamMember {
    id?: number; // 成员编号
    teamId: number; // 班组编号
    workerId: number; // 工人编号
    workerName?: string; // 工人姓名
    joinDate?: string; // 加入日期
    leaveDate?: string; // 离开日期
    isLeader: boolean; // 是否班组长
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }

  /** 工价版本 */
  export interface WorkRate {
    id?: number; // 工价编号
    scopeType: string; // 范围类型：WORKER/TEAM/WORK_TYPE/PROJECT
    scopeId: number; // 范围编号
    scopeName?: string; // 范围名称
    workTypeId?: number; // 工种编号（0 表示不限工种）
    workTypeName?: string; // 工种名称
    unitPrice: number; // 单价（元/小时）
    overtimeMultiplier: number; // 加班倍率
    effectiveFrom: string; // 生效日期
    effectiveTo?: string; // 失效日期
    version?: number; // 版本号
    status: number; // 状态
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }

  /** 记工明细 */
  export interface WorkLogItem {
    id?: number; // 明细编号
    logId?: number; // 记工单编号
    logNo?: string; // 记工单号
    logStatus?: number; // 记工单状态
    workerId?: number; // 工人编号
    workerName?: string; // 工人姓名
    bankName?: string; // 开户行快照
    bankAccount?: string; // 银行卡号快照（脱敏）
    teamId?: number; // 班组编号
    workTypeId?: number; // 工种编号
    workTypeName?: string; // 工种名称
    projectName?: string; // 项目名称
    workDate?: string; // 记工日期
    attendanceType?: string; // 出勤类型：FULL/HALF/LEAVE
    normalHours?: number; // 正常工时
    overtimeHours?: number; // 加班工时
    dailyWage?: number; // 日工价（元/天）
    rateId?: number; // 工价编号
    unitPrice?: number; // 工价单价（元/小时）
    overtimeMultiplier?: number; // 加班倍率
    overtimePay?: number; // 加班费（元）
    amount?: number; // 当日合计（元）
    payrollId?: number; // 工资单编号
    remark?: string; // 备注
  }

  /** 签到候选工人 */
  export interface CheckInCandidate {
    workerId: number; // 工人编号
    workerNo?: string; // 工号
    workerName: string; // 工人姓名
    workTypeId?: number; // 工种编号
    workTypeName?: string; // 工种名称
    dailyWage?: number; // 日工价（已签到取记录工价，否则取有效默认日工价）
    checked: boolean; // 是否已签到
    itemId?: number; // 已签到时对应的记工明细编号
    attendanceType?: string; // 出勤类型
    normalHours?: number; // 正常工时
    overtimeHours?: number; // 加班工时
    overtimePay?: number; // 加班费（元）
    amount?: number; // 当日合计（元）
  }

  /** 一键签到请求 */
  export interface CheckInReq {
    projectId: number; // 项目编号
    workDate: string; // 记工日期
    weather?: string; // 天气
    workerIds: number[]; // 签到工人编号列表
  }

  /** 一键签到响应 */
  export interface CheckInResp {
    logId: number; // 记工单编号
    createdCount: number; // 新增签到人数
    skippedCount: number; // 已存在跳过人数
  }

  /** 记工明细更新请求（记录内改价） */
  export interface WorkLogItemUpdateReq {
    id: number; // 明细编号
    dailyWage?: number; // 日工价（元/天）
    attendanceType?: string; // 出勤类型
    normalHours?: number; // 正常工时
    overtimeHours?: number; // 加班工时
    overtimeMultiplier?: number; // 加班倍率
    remark?: string; // 备注
  }

  /** 记工单附件 */
  export interface WorkLogAttachment {
    id?: number; // 附件编号
    bizType?: string; // 业务类型
    bizId?: number; // 记工单编号
    fileId?: number; // 文件编号
    fileUrl: string; // 文件访问地址
    fileName?: string; // 文件名
    fileSize?: number; // 文件大小（字节）
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }

  /** 记工单 */
  export interface WorkLog {
    id?: number; // 记工单编号
    no?: string; // 记工单号
    projectId: number; // 项目编号
    projectName?: string; // 项目名称
    workDate: string; // 记工日期
    weather?: string; // 天气
    status?: number; // 状态
    totalAmount?: number; // 合计金额
    recorderUserId?: number; // 记工员编号
    recorderUserName?: string; // 记工员姓名
    confirmTime?: string; // 确认时间
    remark?: string; // 备注
    items?: WorkLogItem[]; // 记工明细
    attachments?: WorkLogAttachment[]; // 记工附件列表
    createTime?: string; // 创建时间
  }

  /** 记工单分页参数 */
  export interface WorkLogPageParam extends PageParam {
    projectId?: number; // 项目编号
    status?: number; // 状态
    stage?: string; // 工位分段
    workDate?: string; // 记工日期
    workDateRange?: string[]; // 记工日期区间
  }

  /** 工资明细 */
  export interface PayrollItem {
    id?: number; // 明细编号
    payrollId?: number; // 工资单编号
    workerId?: number; // 工人编号
    workerName?: string; // 工人姓名
    teamId?: number; // 班组编号
    teamName?: string; // 班组名称
    projectId?: number; // 项目编号
    projectName?: string; // 项目名称
    workTypeId?: number; // 工种编号
    workTypeName?: string; // 工种名称
    normalHours?: number; // 正常工时
    overtimeHours?: number; // 加班工时
    workAmount?: number; // 工时金额
    reimburseAmount?: number; // 报销并入金额
    grossAmount?: number; // 应发金额
    loanOffsetAmount?: number; // 借支冲销金额
    deductionAmount?: number; // 扣款金额
    taxType?: string; // 扣税方式
    taxableAmount?: number; // 应纳税所得额
    taxAmount?: number; // 税额
    netAmount?: number; // 实发金额
    remark?: string; // 备注
  }

  /** 月工资单 */
  export interface Payroll {
    id?: number; // 工资单编号
    no: string; // 工资单号
    periodYm: string; // 工资月份
    scopeType: string; // 范围类型：ALL/PROJECT/TEAM
    scopeId?: number; // 范围编号
    scopeName?: string; // 范围名称
    status: number; // 状态
    taxEnabled: boolean; // 是否扣税
    totalNormalHours?: number; // 正常工时合计
    totalOvertimeHours?: number; // 加班工时合计
    totalGrossAmount?: number; // 应发合计
    totalTaxAmount?: number; // 税额合计
    totalLoanOffsetAmount?: number; // 借支冲销合计
    totalDeductionAmount?: number; // 扣款合计
    totalNetAmount?: number; // 实发合计
    paidAmount?: number; // 已付金额
    pendingPaymentAmount?: number; // 待出纳确认付款单占用金额
    pendingPaymentNos?: string[]; // 待出纳确认付款单号列表
    confirmTime?: string; // 确认时间
    remark?: string; // 备注
    items?: PayrollItem[]; // 工资明细
    createTime?: string; // 创建时间
  }

  /** 借支 */
  export interface Loan {
    id?: number; // 借支编号
    no?: string; // 借支单号
    borrowerType: string; // 借款人类型：WORKER/TEAM/EMPLOYEE/OTHER
    borrowerId?: null | number; // 借款人编号（OTHER 可为空）
    borrowerName?: string; // 借款人名称
    projectId?: number; // 项目编号
    projectName?: string; // 项目名称
    loanDate: string; // 借款日期
    amount: number; // 借款金额
    offsetAmount?: number; // 已冲销金额
    balanceAmount?: number; // 未冲销余额
    status?: number; // 状态
    paymentId?: number; // 付款单编号
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }

  /** 生成工资请求 */
  export interface PayrollGenerateReq {
    periodYm: string; // 工资月份
    scopeType: string; // 范围类型：ALL/PROJECT/TEAM
    scopeId?: number; // 范围编号
    taxEnabled: boolean; // 是否扣税
    remark?: string; // 备注
  }

  /** 工资单明细更新项 */
  export interface PayrollItemUpdateReq {
    id?: number; // 明细编号
    loanOffsetAmount?: number; // 借支冲销金额
    deductionAmount?: number; // 扣款金额
    taxAmount?: number; // 税额
    remark?: string; // 备注
  }

  /** 工资单更新请求 */
  export interface PayrollUpdateReq {
    id: number; // 工资单编号
    taxEnabled?: boolean; // 是否扣税
    remark?: string; // 备注
    items?: PayrollItemUpdateReq[]; // 明细更新项
  }
}

// ==================== 工种 ====================

/** 查询工种分页 */
export function getWorkTypePage(params: PageParam) {
  return requestClient.get<PageResult<ErpConstructionLaborApi.WorkType>>(
    '/erp/work-type/page',
    { params },
  );
}

/** 查询工种精简列表 */
export function getWorkTypeSimpleList() {
  return requestClient.get<ErpConstructionLaborApi.WorkType[]>(
    '/erp/work-type/simple-list',
  );
}

/** 查询工种详情 */
export function getWorkType(id: number) {
  return requestClient.get<ErpConstructionLaborApi.WorkType>(
    `/erp/work-type/get?id=${id}`,
  );
}

/** 新增工种 */
export function createWorkType(data: ErpConstructionLaborApi.WorkType) {
  return requestClient.post('/erp/work-type/create', data);
}

/** 修改工种 */
export function updateWorkType(data: ErpConstructionLaborApi.WorkType) {
  return requestClient.put('/erp/work-type/update', data);
}

/** 删除工种 */
export function deleteWorkType(id: number) {
  return requestClient.delete(`/erp/work-type/delete?id=${id}`);
}

// ==================== 工人 ====================

/** 查询工人分页 */
export function getWorkerPage(params: PageParam) {
  return requestClient.get<PageResult<ErpConstructionLaborApi.Worker>>(
    '/erp/worker/page',
    { params },
  );
}

/** 查询工人精简列表 */
export function getWorkerSimpleList(params?: Record<string, any>) {
  return requestClient.get<ErpConstructionLaborApi.Worker[]>(
    '/erp/worker/simple-list',
    { params },
  );
}

/** 查询工人详情 */
export function getWorker(id: number) {
  return requestClient.get<ErpConstructionLaborApi.Worker>(
    `/erp/worker/get?id=${id}`,
  );
}

/** 新增工人 */
export function createWorker(data: ErpConstructionLaborApi.Worker) {
  return requestClient.post('/erp/worker/create', data);
}

/** 修改工人 */
export function updateWorker(data: ErpConstructionLaborApi.Worker) {
  return requestClient.put('/erp/worker/update', data);
}

/** 删除工人 */
export function deleteWorker(id: number) {
  return requestClient.delete(`/erp/worker/delete?id=${id}`);
}

/** 导出工人 Excel */
export function exportWorker(params: any) {
  return requestClient.download('/erp/worker/export-excel', { params });
}

// ==================== 班组 ====================

/** 查询班组分页 */
export function getTeamPage(params: PageParam) {
  return requestClient.get<PageResult<ErpConstructionLaborApi.Team>>(
    '/erp/team/page',
    { params },
  );
}

/** 查询班组精简列表 */
export function getTeamSimpleList(params?: Record<string, any>) {
  return requestClient.get<ErpConstructionLaborApi.Team[]>(
    '/erp/team/simple-list',
    { params },
  );
}

/** 查询班组详情 */
export function getTeam(id: number) {
  return requestClient.get<ErpConstructionLaborApi.Team>(
    `/erp/team/get?id=${id}`,
  );
}

/** 新增班组 */
export function createTeam(data: ErpConstructionLaborApi.Team) {
  return requestClient.post('/erp/team/create', data);
}

/** 修改班组 */
export function updateTeam(data: ErpConstructionLaborApi.Team) {
  return requestClient.put('/erp/team/update', data);
}

/** 删除班组 */
export function deleteTeam(id: number) {
  return requestClient.delete(`/erp/team/delete?id=${id}`);
}

// ==================== 班组成员 ====================

/** 查询班组成员列表 */
export function getTeamMemberList(params: Record<string, any>) {
  return requestClient.get<ErpConstructionLaborApi.TeamMember[]>(
    '/erp/team-member/list',
    { params },
  );
}

/** 新增班组成员 */
export function createTeamMember(data: ErpConstructionLaborApi.TeamMember) {
  return requestClient.post('/erp/team-member/create', data);
}

/** 修改班组成员 */
export function updateTeamMember(data: ErpConstructionLaborApi.TeamMember) {
  return requestClient.put('/erp/team-member/update', data);
}

/** 删除班组成员 */
export function deleteTeamMember(id: number) {
  return requestClient.delete(`/erp/team-member/delete?id=${id}`);
}

// ==================== 工价 ====================

/** 查询工价分页 */
export function getWorkRatePage(params: PageParam) {
  return requestClient.get<PageResult<ErpConstructionLaborApi.WorkRate>>(
    '/erp/work-rate/page',
    { params },
  );
}

/** 查询工价列表 */
export function getWorkRateList(params?: Record<string, any>) {
  return requestClient.get<ErpConstructionLaborApi.WorkRate[]>(
    '/erp/work-rate/list',
    { params },
  );
}

/** 查询工价详情 */
export function getWorkRate(id: number) {
  return requestClient.get<ErpConstructionLaborApi.WorkRate>(
    `/erp/work-rate/get?id=${id}`,
  );
}

/** 新增工价 */
export function createWorkRate(data: ErpConstructionLaborApi.WorkRate) {
  return requestClient.post('/erp/work-rate/create', data);
}

/** 修改工价 */
export function updateWorkRate(data: ErpConstructionLaborApi.WorkRate) {
  return requestClient.put('/erp/work-rate/update', data);
}

/** 删除工价 */
export function deleteWorkRate(id: number) {
  return requestClient.delete(`/erp/work-rate/delete?id=${id}`);
}

// ==================== 记工 ====================

/** 查询记工单分页 */
export function getWorkLogPage(
  params: ErpConstructionLaborApi.WorkLogPageParam,
) {
  return requestClient.get<PageResult<ErpConstructionLaborApi.WorkLog>>(
    '/erp/work-log/page',
    { params },
  );
}

/** 查询记工单详情 */
export function getWorkLog(id: number) {
  return requestClient.get<ErpConstructionLaborApi.WorkLog>(
    `/erp/work-log/get?id=${id}`,
  );
}

/** 按项目与日期查询当前有效记工单（无记录时返回 null） */
export function getWorkLogByDate(params: {
  projectId: number | string;
  workDate: string;
}) {
  return requestClient.get<ErpConstructionLaborApi.WorkLog | null>(
    '/erp/work-log/get-by-date',
    { params },
  );
}

/** 每日签到保存并锁定记工单（置为待确认） */
export function saveAndLockWorkLog(data: ErpConstructionLaborApi.WorkLog) {
  return requestClient.post<number>('/erp/work-log/save-and-lock', data);
}

/** 退回记工单（待确认 -> 草稿，解锁每日签到修改） */
export function returnWorkLog(id: number) {
  return requestClient.post(`/erp/work-log/return?id=${id}`);
}

/** 新增记工单 */
export function createWorkLog(data: ErpConstructionLaborApi.WorkLog) {
  return requestClient.post('/erp/work-log/create', data);
}

/** 修改记工单 */
export function updateWorkLog(data: ErpConstructionLaborApi.WorkLog) {
  return requestClient.put('/erp/work-log/update', data);
}

/** 删除记工单 */
export function deleteWorkLog(id: number) {
  return requestClient.delete(`/erp/work-log/delete?id=${id}`);
}

/** 确认记工单 */
export function confirmWorkLog(id: number) {
  return requestClient.post(`/erp/work-log/confirm?id=${id}`);
}

/** 作废记工单 */
export function voidWorkLog(id: number) {
  return requestClient.post(`/erp/work-log/void?id=${id}`);
}

/** 查询签到候选工人（已签到工人回显当日工价与勾选状态） */
export function getCheckInCandidates(params: {
  projectId: number | string;
  workDate: string;
}) {
  return requestClient.get<ErpConstructionLaborApi.CheckInCandidate[]>(
    '/erp/work-log/check-in-candidates',
    { params },
  );
}

/** 一键签到：为勾选工人生成记工记录 */
export function checkIn(data: ErpConstructionLaborApi.CheckInReq) {
  return requestClient.post<ErpConstructionLaborApi.CheckInResp>(
    '/erp/work-log/check-in',
    data,
  );
}

/** 查询工人记工明细分页（按日期倒序） */
export function getWorkerWorkLogPage(
  params: PageParam & { workerId: number; logStatus?: number },
) {
  return requestClient.get<PageResult<ErpConstructionLaborApi.WorkLogItem>>(
    '/erp/work-log/item/page',
    { params },
  );
}

/** 修改记工明细（记录内改价） */
export function updateWorkLogItem(
  data: ErpConstructionLaborApi.WorkLogItemUpdateReq,
) {
  return requestClient.put('/erp/work-log/item/update', data);
}

/** 查询记工单附件列表 */
export function getWorkLogAttachmentList(workLogId: number) {
  return requestClient.get<ErpConstructionLaborApi.WorkLogAttachment[]>(
    '/erp/work-log/attachment/list',
    { params: { workLogId } },
  );
}

// ==================== 工资 ====================

/** 查询工资单分页 */
export function getPayrollPage(params: PageParam) {
  return requestClient.get<PageResult<ErpConstructionLaborApi.Payroll>>(
    '/erp/payroll/page',
    { params },
  );
}

/** 查询工资单详情 */
export function getPayroll(id: number) {
  return requestClient.get<ErpConstructionLaborApi.Payroll>(
    `/erp/payroll/get?id=${id}`,
  );
}

/** 导出工资单 */
export function exportPayroll(params: any) {
  return requestClient.download('/erp/payroll/export-excel', { params });
}

/** 生成工资单 */
export function createPayroll(
  data: ErpConstructionLaborApi.PayrollGenerateReq,
) {
  return requestClient.post('/erp/payroll/create', data);
}

/** 修改工资单（草稿：税额/扣款/借支冲销调整） */
export function updatePayroll(data: ErpConstructionLaborApi.PayrollUpdateReq) {
  return requestClient.put('/erp/payroll/update', data);
}

/** 删除工资单 */
export function deletePayroll(id: number) {
  return requestClient.delete(`/erp/payroll/delete?id=${id}`);
}

/** 确认工资单 */
export function confirmPayroll(id: number) {
  return requestClient.post(`/erp/payroll/confirm?id=${id}`);
}

/** 退回工资单（已确认且未付款 -> 退回草稿，反冲成本与借支冲销） */
export function returnPayroll(id: number) {
  return requestClient.post(`/erp/payroll/return?id=${id}`);
}

/** 作废工资单 */
export function voidPayroll(id: number) {
  return requestClient.post(`/erp/payroll/void?id=${id}`);
}

// ==================== 借支 ====================

/** 查询借支分页 */
export function getLoanPage(params: PageParam) {
  return requestClient.get<PageResult<ErpConstructionLaborApi.Loan>>(
    '/erp/loan/page',
    { params },
  );
}

/** 查询借支详情 */
export function getLoan(id: number) {
  return requestClient.get<ErpConstructionLaborApi.Loan>(
    `/erp/loan/get?id=${id}`,
  );
}

/** 新增借支 */
export function createLoan(data: ErpConstructionLaborApi.Loan) {
  return requestClient.post('/erp/loan/create', data);
}

/** 修改借支 */
export function updateLoan(data: ErpConstructionLaborApi.Loan) {
  return requestClient.put('/erp/loan/update', data);
}

/** 删除借支 */
export function deleteLoan(id: number) {
  return requestClient.delete(`/erp/loan/delete?id=${id}`);
}

/** 借支放款 */
export function payLoan(id: number) {
  return requestClient.post(`/erp/loan/pay?id=${id}`);
}
