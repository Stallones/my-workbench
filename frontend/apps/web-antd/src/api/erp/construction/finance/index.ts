import type { PageParam, PageResult } from '@vben/request';

import { requestClient } from '#/api/request';

export namespace ErpConstructionFinanceApi {
  // ==================== 报销 ====================

  /** 报销明细 */
  export interface ReimburseItem {
    id?: number; // 明细编号
    reimburseId?: number; // 报销单编号
    projectId?: number; // 项目编号（为空时取单头项目）
    projectName?: string; // 项目名称
    costCodeId?: number; // 成本科目编号（0 表示未指定）
    costCodeName?: string; // 成本科目名称
    expenseCategory: string; // 费用类型
    amount: number; // 金额
    taxAmount?: number; // 税额
    invoiceNo?: string; // 发票号
    workerId?: number; // 工人编号
    workerName?: string; // 工人姓名
    teamId?: number; // 班组编号
    teamName?: string; // 班组名称
    machineId?: number; // 关联机械编号（油料/维修报销可选，空表示公共/未指定机械）
    machineName?: string; // 关联机械名称
    allowIncludedOverride?: boolean; // 机械租金已含油/含修时是否显式覆盖
    description?: string; // 费用说明
    remark?: string; // 备注（机械含油/含修覆盖时作为覆盖原因）
  }

  /** 报销单 */
  export interface Reimburse {
    id?: number; // 报销单编号
    no?: string; // 报销单号
    projectId?: number; // 项目编号
    projectName?: string; // 项目名称
    applicantType: string; // 申请人类型：WORKER/TEAM/EMPLOYEE/OTHER
    applicantId: number; // 申请人编号
    applicantName?: string; // 申请人名称
    reimburseDate: string; // 报销日期
    totalAmount?: number; // 报销总金额
    approvedAmount?: number; // 审批金额
    loanOffsetAmount?: number; // 冲借支金额
    paidAmount?: number; // 已付金额
    payWithSalary?: boolean; // 是否随工资发放
    payrollId?: number; // 关联工资单编号
    paymentId?: number; // 付款单编号
    pendingPaymentAmount?: number; // 待出纳确认付款金额
    pendingPaymentNos?: string[]; // 占用的待确认付款单号列表
    status?: number; // 状态：0 待报销，10 内部已审批兼容，20 已报销，40 已作废
    remark?: string; // 备注
    items?: ReimburseItem[]; // 报销明细
    createTime?: string; // 创建时间
    // V52 流水账式快捷报销
    expenseDate?: string; // 实际消费日期
    claimantType?: string; // 报销人类型
    claimantId?: number; // 报销人编号
    claimantName?: string; // 报销人姓名（支持自由输入）
    expenseCategory?: string; // 费用类别
    summary?: string; // 摘要/事由
    amount?: number; // 单条报销金额
    originalPayChannel?: string; // 原私下支付方式
    proofImages?: string[]; // 支付截图/票据 URL
    settlementMode?: string; // 核销方式：ACCOUNT/LOAN_OFFSET/MIXED
    settledTime?: string; // 核销结清时间
    purchaseInIds?: number[]; // 关联采购入库单编号
    purchaseIns?: ReimbursePurchaseIn[]; // 关联采购入库单明细
  }

  /** 报销关联采购入库单 */
  export interface ReimbursePurchaseIn {
    purchaseInId?: number;
    purchaseInNo?: string;
    projectId?: number;
    projectName?: string;
    supplierId?: number;
    supplierName?: string;
    inTime?: string;
    settlementMode?: string;
    advancePayerName?: string;
    totalPrice?: number;
    paymentPrice?: number;
    amount?: number;
    remainingAmount?: number;
  }

  /** 报销单分页查询参数 */
  export interface ReimbursePageParam extends PageParam {
    no?: string;
    projectId?: number;
    unassignedProject?: boolean;
    claimantNameExact?: string;
    claimantType?: string;
    claimantId?: number;
    applicantType?: string;
    applicantId?: number;
    status?: number;
    payWithSalary?: boolean;
    expenseCategory?: string;
    reimburseDate?: string[];
    claimantName?: string;
    expenseDate?: string[];
    purchaseInId?: number;
  }

  /** 报销左侧树查询参数 */
  export interface ReimburseTreeParam {
    status?: number;
    expenseCategory?: string;
    expenseDate?: string[];
  }

  /** 报销左侧树 - 报销人二级节点 */
  export interface ReimburseTreeClaimant {
    claimantType: string;
    claimantId?: number;
    claimantName: string;
    count: number;
    totalAmount: number;
  }

  /** 报销左侧树 - 项目一级节点 */
  export interface ReimburseTreeProject {
    projectId?: number;
    projectName: string;
    unassignedProject?: boolean;
    count: number;
    totalAmount: number;
    children?: ReimburseTreeClaimant[];
  }

  /** 报销单新增/修改请求 */
  export interface ReimburseSaveReq {
    id?: number;
    projectId?: number;
    applicantType?: string;
    applicantId?: number;
    reimburseDate?: string;
    payWithSalary?: boolean;
    loanOffsetAmount?: number;
    remark?: string;
    items?: ReimburseItem[];
    attachments?: ReimburseAttachmentSaveReq[]; // 附件（付款截图凭证，审批前必填）
    // V52 流水账式快捷报销
    expenseDate?: string;
    claimantType?: string;
    claimantId?: number;
    claimantName?: string;
    expenseCategory?: string;
    machineId?: number; // 关联机械编号（油料/维修报销可选，空表示公共/未指定机械）
    allowIncludedOverride?: boolean; // 所选机械租金已含油/含修时是否显式覆盖（需在 remark 填写原因）
    summary?: string;
    amount?: number;
    originalPayChannel?: string;
    proofImages?: string[];
    purchaseInIds?: number[];
  }

  /** 报销批量核销请求 */
  export interface ReimburseBatchSettleReq {
    ids: number[];
    settlementMode: 'ACCOUNT' | 'LOAN_OFFSET' | 'MIXED';
    accountId?: number;
    loanOffsetAmount?: number;
    settleDate?: string;
    remark?: string;
  }

  /** 报销单审批请求 */
  export interface ReimburseApproveReq {
    id: number;
    approvedAmount: number;
    loanOffsetAmount?: number;
    comment?: string;
  }

  /** 报销单批量全额审批请求 */
  export interface ReimburseBatchApproveReq {
    ids: number[];
  }

  /** 报销附件 */
  export interface ReimburseAttachment {
    id?: number;
    bizType?: string;
    bizId?: number;
    fileId?: number;
    fileUrl: string;
    fileName?: string;
    fileSize?: number;
    remark?: string;
    createTime?: string;
  }

  /** 报销附件新增请求 */
  export interface ReimburseAttachmentSaveReq {
    bizId?: number; // 报销单编号（随单提交时可空）
    fileId?: number;
    fileUrl: string;
    fileName?: string;
    fileSize?: number;
    remark?: string;
  }

  // ==================== 付款 ====================

  /** 付款明细项目分摊行（过账后由后端固化） */
  export interface PaymentItemProjectAllocation {
    id?: number; // 分摊行编号
    paymentItemId?: number; // 付款明细编号
    projectId: number; // 项目编号
    projectName?: string; // 项目名称
    amount: number; // 本项目分摊金额
    allocationBasis: string; // 分摊依据：EXACT 精确归属 / PROPORTIONAL 按比例固化
  }

  /** 付款明细 */
  export interface PaymentItem {
    id?: number; // 明细编号
    paymentId?: number; // 付款单编号
    bizType: string; // 业务类型：PURCHASE_IN/PURCHASE_RETURN/PAYROLL/REIMBURSE/...
    bizId: number; // 业务单据编号
    bizNo?: string; // 业务单据号
    projectId?: number; // 项目编号（源单归属项目）
    projectName?: string; // 项目名称
    allocationBasis?: string; // 分摊依据：EXACT/PROPORTIONAL
    allocations?: PaymentItemProjectAllocation[]; // 跨项目分摊明细（后端字段名）
    payableAmount?: number; // 应付金额
    paidAmount?: number; // 本次付款前的已付金额
    amount: number; // 本次付款金额（采购退货为负数）
    status?: number; // 状态：0 待处理，10 成功，20 失败
    bankTxnNo?: string; // 银行流水号
    failReason?: string; // 失败原因
    remark?: string; // 备注
  }

  /** 付款单 */
  export interface Payment {
    id?: number; // 付款单编号
    no?: string; // 付款单号
    paymentType: string; // 付款类型
    payeeType: string; // 收款对象类型
    payeeId?: number; // 收款对象编号
    payeeName?: string; // 收款对象名称
    accountId?: number; // 付款账户编号（待出纳确认的草稿可为空）
    accountName?: string; // 付款账户名称
    paymentMethod?: string; // 付款方式
    paymentDate: string; // 付款日期
    totalAmount?: number; // 付款总金额
    status?: number; // 状态：0 草稿，10 已审批，20 已过账，30 失败，40 已作废
    projectId?: number; // 项目编号
    projectName?: string; // 项目名称
    batchNo?: string; // 批次号
    postedTime?: string; // 过账时间
    returnReason?: string; // 出纳退回原因
    remark?: string; // 备注
    items?: PaymentItem[]; // 付款明细
    createTime?: string; // 创建时间
  }

  /** 付款单分页查询参数 */
  export interface PaymentPageParam extends PageParam {
    no?: string;
    paymentType?: string;
    payeeType?: string;
    payeeId?: number;
    accountId?: number;
    status?: number;
    projectId?: number;
    batchNo?: string;
    paymentDate?: string[];
  }

  /** 付款单新增/修改请求 */
  export interface PaymentSaveReq {
    id?: number;
    paymentType: string;
    payeeType: string;
    payeeId?: number;
    accountId?: number;
    paymentMethod?: string;
    paymentDate: string;
    projectId?: number;
    batchNo?: string;
    remark?: string;
    items: PaymentItem[];
  }

  /** 付款明细标记失败请求 */
  export interface PaymentFailReq {
    itemId: number;
    failReason: string;
  }

  // ==================== 资金台账 ====================

  /** 资金台账汇总查询参数 */
  export interface FundLedgerSummaryReq {
    accountId?: number;
    projectId?: number;
    beginDate?: string;
    endDate?: string;
  }

  /** 资金台账汇总 */
  export interface FundLedgerSummary {
    accountId?: number;
    accountName?: string;
    openingDate?: string;
    openingBalance?: number;
    erpReceiptAmount?: number;
    erpPaymentAmount?: number;
    constructionReceiptAmount?: number;
    constructionPaymentAmount?: number;
    balance?: number;
    beginDate?: string;
    endDate?: string;
  }

  /** 账户期初 */
  export interface FundAccountOpening {
    id?: number;
    accountId: number;
    accountName?: string;
    openingDate: string;
    openingBalance: number;
    remark?: string;
    createTime?: string;
  }

  /** 账户期初新增/修改请求 */
  export interface FundAccountOpeningSaveReq {
    id?: number;
    accountId: number;
    openingDate: string;
    openingBalance: number;
    remark?: string;
  }

  /** 收支明细总账行 */
  export interface FundLedgerLine {
    lineKey: string; // 行唯一键
    sourceType: string; // 来源类型
    sourceName?: string; // 来源名称
    sourceId?: number; // 来源单据编号
    bizNo?: string; // 单据号
    bizDate?: number[] | string; // 业务日期（后端 LocalDate 可能为数组）
    accountId?: number; // 账户编号
    accountName?: string; // 账户名称
    direction?: string; // 方向：IN 收入 / OUT 支出
    amount?: number; // 金额
    balance?: number; // 账户余额（Running Balance）
    projectId?: number; // 项目编号
    projectName?: string; // 项目名称
    allocationBasis?: string; // 付款项目分摊依据：EXACT/PROPORTIONAL
    projectAllocationEstimated?: boolean; // 是否跨项目估算归属
    includeInCost?: boolean; // 其他收支是否计入项目成本
    costType?: string; // 计入的成本类型
    bizType?: string; // 关联业务类型（如 PURCHASE_RETURN）
    counterpartyName?: string; // 对方名称
    remark?: string; // 备注
    internal?: boolean; // 是否内部流水（期初/转账，不计本期收支）
  }

  /** 收支明细总账分页查询参数 */
  export interface FundLedgerLinePageParam extends PageParam {
    accountId?: number; // 账户编号
    projectId?: number; // 项目编号
    beginDate?: string; // 开始日期（含）
    endDate?: string; // 结束日期（含）
    direction?: string; // 方向：IN/OUT
    sourceType?: string; // 来源类型；TRANSFER 匹配转入+转出，OTHER 匹配其他收入+支出
    keyword?: string; // 单号/来源名称/对方/备注
  }

  /** 收支明细总账分页结果（含汇总） */
  export interface FundLedgerPage extends PageResult<FundLedgerLine> {
    beginBalance?: number; // 期初余额合计
    endBalance?: number; // 期末余额合计
    totalIncome?: number; // 本期收入
    totalExpense?: number; // 本期支出
    transferInAmount?: number; // 转账流入合计
    transferOutAmount?: number; // 转账流出合计
    balanced?: boolean; // 余额校验是否一致
    checkDifference?: number; // 校验差异
  }

  /** 其他收入/支出 */
  export interface FundOtherEntry {
    id?: number; // 编号
    no?: string; // 单号
    accountId?: number; // 账户编号
    accountName?: string; // 账户名称
    entryDate?: string; // 发生日期
    direction?: string; // 方向：IN 收入 / OUT 支出
    category?: string; // 类别
    amount?: number; // 金额
    projectId?: number; // 项目编号
    projectName?: string; // 项目名称
    includeInCost?: boolean; // 是否计入项目成本（仅支出）
    costType?: string; // 计入的成本类型（6 类有效成本）
    bizType?: string; // 关联业务类型（如 PURCHASE_RETURN）
    bizId?: number; // 关联业务单据编号
    bizNo?: string; // 关联业务单据号
    counterparty?: string; // 对方
    status?: number; // 状态：10 已生效，40 已作废
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }

  /** 其他收入/支出分页查询参数 */
  export interface FundOtherEntryPageParam extends PageParam {
    no?: string; // 单号（模糊）
    accountId?: number; // 账户编号
    projectId?: number; // 项目编号
    direction?: string; // 方向：IN/OUT
    category?: string; // 类别
    status?: number; // 状态：10 已生效，40 已作废
    entryDate?: string[]; // 收支日期区间 [开始, 结束]
  }

  /** 其他收入/支出新增请求 */
  export interface FundOtherEntrySaveReq {
    direction: string; // 方向：IN 收入 / OUT 支出
    accountId: number; // 账户编号
    entryDate: string; // 发生日期
    category: string; // 类别
    amount: number; // 金额
    projectId?: number; // 项目编号
    includeInCost?: boolean; // 支出是否计入项目成本
    costType?: string; // 计入的成本类型（6 类有效成本）
    bizType?: string; // 收入关联业务类型（PURCHASE_RETURN 采购退货现金退款）
    bizId?: number; // 关联业务单据编号（已审核采购退货单）
    counterparty?: string; // 对方
    remark?: string; // 备注
  }

  // ==================== 成本科目 ====================

  /** 成本科目 */
  export interface CostCode {
    id?: number; // 科目编号
    parentId?: number; // 父科目编号，0 表示一级科目
    code: string; // 科目编码
    name: string; // 科目名称
    costType: string; // 成本类型
    status?: number; // 状态
    sort?: number; // 排序
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }

  /** 成本科目分页查询参数 */
  export interface CostCodePageParam extends PageParam {
    parentId?: number;
    code?: string;
    name?: string;
    costType?: string;
    status?: number;
  }

  // ==================== 项目成本 ====================

  /** 项目成本 */
  export interface ProjectCost {
    id?: number; // 编号
    projectId: number; // 项目编号
    projectName?: string; // 项目名称
    costType: string; // 成本类型
    costCodeId?: number; // 成本科目编号
    costCodeName?: string; // 成本科目名称
    sourceType: string; // 来源类型
    sourceId: number; // 来源单据编号
    sourceNo?: string; // 来源单据号
    sourceItemId?: number; // 来源单据明细编号
    postingVersion?: number; // 过账版本
    amount: number; // 金额
    businessDate: string; // 业务日期
    direction?: number; // 方向：1 正向，-1 反向
    reversalOf?: number; // 被冲销的成本编号
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }

  /** 项目成本分页查询参数 */
  export interface ProjectCostPageParam extends PageParam {
    projectId?: number;
    costType?: string;
    costCodeId?: number;
    sourceType?: string;
    sourceId?: number;
    sourceItemId?: number;
    direction?: number;
    businessDate?: string[];
  }

  // ==================== 统一应付台账 ====================

  /** 应付台账行（只读聚合） */
  export interface Payable {
    id?: number; // 行编号（聚合行可能没有物理主键）
    _rowKey?: string; // 前端行唯一键：sourceType_sourceId
    sourceType: string; // 来源类型：PURCHASE_IN/PURCHASE_RETURN/PAYROLL/REIMBURSE/MACHINE_SHIFT/MACHINE_SETTLEMENT
    sourceId: number; // 来源单据编号
    sourceNo?: string; // 来源单据号
    sourceDate?: number[] | string; // 应付基准日
    projectId?: number; // 项目编号
    projectName?: string; // 项目名称
    payeeType?: string; // 收款方类型
    payeeId?: number; // 收款方编号
    payeeName?: string; // 收款方名称
    totalAmount?: number; // 应付总额（采购退货为负数）
    paidAmount?: number; // 已付/已退金额
    unpaidAmount?: number; // 未付余额（采购退货为负数）
    pendingPaymentAmount?: number; // 待出纳确认付款金额（采购退货为负数）
    availableAmount?: number; // 当前可发起付款金额（采购退货为负数）
    pendingPaymentNos?: string[]; // 占用的待确认付款单号列表
    status?: number; // 状态：0 未付，10 部分付款，20 已付清
    statusName?: string; // 状态文案（私户垫付未结清 = 待私户报销；全额在途 = 待出纳确认）
    sourceTypeName?: string; // 来源类型文案（采购入库（私户垫付））
    settlementMode?: string; // 采购结算方式：PAYABLE/PRIVATE_ADVANCE
    advancePayerName?: string; // 私户垫付人
    projectAllocationEstimated?: boolean; // 跨项目工资/报销按占比估算归属
  }

  /** 应付台账分页查询参数 */
  export interface PayablePageParam extends PageParam {
    projectId?: number;
    sourceType?: string;
    supplierId?: number;
    status?: number;
    stage?: string;
  }

  /** 应付待付清单查询参数 */
  export interface PayableUnpaidListParam {
    projectId?: number;
    sourceType?: string;
  }

  /** 应付台账汇总查询参数 */
  export interface PayableSummaryParam {
    projectId?: number;
    sourceType?: string;
    supplierId?: number;
    status?: number;
    stage?: string;
  }

  /** 应付台账退回源单请求 */
  export interface PayableReturnReq {
    sourceType: string;
    sourceId: number;
    returnReason: string;
  }

  /** 应付台账汇总 */
  export interface PayableSummary {
    projectId?: number; // 项目编号
    projectName?: string; // 项目名称
    sourceType?: string; // 应付来源类型
    sourceTypeName?: string; // 应付来源类型名
    count?: number; // 单据数
    totalAmount?: number; // 应付总额
    paidAmount?: number; // 已付金额
    unpaidAmount?: number; // 未付金额
    pendingPaymentAmount?: number; // 待出纳确认金额
    availableAmount?: number; // 当前可发起金额
    totalPayableAmount?: number; // 应付总额（字段别名兜底）
    totalPaidAmount?: number; // 已付金额（字段别名兜底）
    totalUnpaidAmount?: number; // 未付金额（字段别名兜底）
  }

  // ==================== 收付款管理（出纳池） ====================

  /** 收付款方向 */
  export type CashSettlementDirection = 'PAYMENT' | 'RECEIPT';

  /** 收付款待确认/已确认/已退回的统一出纳池行 */
  export interface CashSettlement {
    id?: number; // 来源收款/付款单编号
    settlementKey?: string; // 行唯一键
    direction: CashSettlementDirection; // RECEIPT 收款 / PAYMENT 付款
    directionName?: string; // 方向名称
    bizType?: string; // 业务类型
    bizTypeName?: string; // 业务类型名称
    no?: string; // 收款单号/付款单号
    businessNo?: string; // 单号别名
    projectId?: number; // 项目编号
    projectName?: string; // 项目名称
    counterpartyName?: string; // 往来对象
    counterparty?: string; // 往来对象别名
    payeeName?: string; // 收款对象别名
    customerName?: string; // 客户名称别名
    sourceNo?: string; // 来源单号摘要
    sourceNoSummary?: string; // 来源单号摘要别名
    sourceSummary?: string; // 来源摘要别名
    amount?: number; // 金额
    confirmAmount?: number; // 应确认金额
    totalAmount?: number; // 应确认金额别名
    accountId?: number; // 确认账户编号
    accountName?: string; // 确认账户名称
    settlementType?: string; // 收款结算方式
    paymentMethod?: string; // 付款方式
    status?: number; // 原始状态
    statusName?: string; // 原始状态名称
    confirmStatus?: number; // 统一状态：0 待确认，10 已确认，40 已退回
    returnReason?: string; // 退回原因
    bizDate?: number[] | string; // 业务日期
    receiptDate?: number[] | string; // 收款日期别名
    paymentDate?: number[] | string; // 付款日期别名
    bankTxnNo?: string; // 银行流水号
    qualTaxDeductAmount?: number; // 资质扣税
    qualMgmtFeeAmount?: number; // 资质管理费
    netCashAmount?: number; // 收款净现金到账
    createTime?: string; // 创建时间
    postedTime?: string; // 过账时间
  }

  /** 收付款统一出纳池分页查询参数 */
  export interface CashSettlementPageParam extends PageParam {
    direction?: CashSettlementDirection; // 收款/付款；为空表示全部
    status?: number; // 统一状态：0 待确认，10 已确认，40 已退回
    projectId?: number; // 项目编号
    keyword?: string; // 单号/往来对象/来源单号关键字
    bizDate?: string[]; // 业务日期区间 [开始, 结束]
  }

  /** 收付款出纳池顶部统计 */
  export interface CashSettlementSummary {
    pendingReceiptCount?: number; // 待确认收款笔数
    pendingReceiptAmount?: number; // 待确认收款金额
    pendingPaymentCount?: number; // 待确认付款笔数
    pendingPaymentAmount?: number; // 待确认付款金额
    todayReceiptCount?: number; // 今日已确认收款笔数
    todayReceiptAmount?: number; // 今日已确认收款金额
    todayPaymentCount?: number; // 今日已确认付款笔数
    todayPaymentAmount?: number; // 今日已确认付款金额
    todayConfirmedReceiptAmount?: number; // 今日已确认收款金额别名
    todayConfirmedPaymentAmount?: number; // 今日已确认付款金额别名
  }

  /** 收款确认过账请求 */
  export interface OwnerReceiptConfirmPostReq {
    id: number;
    accountId?: number;
    receiptDate?: string;
    settlementType?: string;
    bankTxnNo?: string;
    qualTaxDeductAmount?: number;
    qualMgmtFeeAmount?: number;
    remark?: string;
  }

  /** 付款确认过账请求 */
  export interface PaymentConfirmPostReq {
    id: number;
    accountId?: number;
    paymentDate?: string;
    paymentMethod?: string;
    remark?: string;
  }

  /** 出纳退回请求 */
  export interface CashSettlementReturnReq {
    id: number;
    returnReason: string;
  }
}

// ==================== 报销 ====================

/** 创建报销单 */
export function createReimburse(
  data: ErpConstructionFinanceApi.ReimburseSaveReq,
) {
  return requestClient.post<number>('/erp/reimburse/create', data);
}

/** 更新报销单 */
export function updateReimburse(
  data: ErpConstructionFinanceApi.ReimburseSaveReq,
) {
  return requestClient.put<boolean>('/erp/reimburse/update', data);
}

/** 删除报销单 */
export function deleteReimburse(id: number) {
  return requestClient.delete<boolean>(`/erp/reimburse/delete?id=${id}`);
}

/** 查询报销单详情 */
export function getReimburse(id: number) {
  return requestClient.get<ErpConstructionFinanceApi.Reimburse>(
    `/erp/reimburse/get?id=${id}`,
  );
}

/** 查询报销单分页 */
export function getReimbursePage(
  params: ErpConstructionFinanceApi.ReimbursePageParam,
) {
  return requestClient.get<PageResult<ErpConstructionFinanceApi.Reimburse>>(
    '/erp/reimburse/page',
    { params },
  );
}

/** 查询报销左侧树（一级项目、二级报销人） */
export function getReimburseTree(
  params?: ErpConstructionFinanceApi.ReimburseTreeParam,
) {
  return requestClient.get<ErpConstructionFinanceApi.ReimburseTreeProject[]>(
    '/erp/reimburse/tree',
    { params },
  );
}

/** 审批报销单 */
export function approveReimburse(
  data: ErpConstructionFinanceApi.ReimburseApproveReq,
) {
  return requestClient.post<boolean>('/erp/reimburse/approve', data);
}

/** 批量按申请金额全额审批报销单 */
export function batchApproveReimburse(
  data: ErpConstructionFinanceApi.ReimburseBatchApproveReq,
) {
  return requestClient.post<boolean>('/erp/reimburse/batch-approve', data);
}

/** 退回报销单（已审批且未进入工资单/未付款 -> 退回草稿） */
export function returnReimburse(id: number) {
  return requestClient.post<boolean>(`/erp/reimburse/return?id=${id}`);
}

/** 作废报销单 */
export function voidReimburse(id: number) {
  return requestClient.post<boolean>(`/erp/reimburse/void?id=${id}`);
}

/** 批量核销报销单 */
export function batchSettleReimburse(
  data: ErpConstructionFinanceApi.ReimburseBatchSettleReq,
) {
  return requestClient.post<boolean>('/erp/reimburse/batch-settle', data);
}

/** 取消报销核销 */
export function unsettleReimburse(id: number) {
  return requestClient.post<boolean>(`/erp/reimburse/unsettle?id=${id}`);
}

/** 查询可关联的采购垫付入库单 */
export function getReimbursePurchaseInOptions(params?: {
  keyword?: string;
  projectId?: number;
}) {
  return requestClient.get<ErpConstructionFinanceApi.ReimbursePurchaseIn[]>(
    '/erp/reimburse/purchase-in-options',
    { params },
  );
}

/** 新增报销附件 */
export function createReimburseAttachment(
  data: ErpConstructionFinanceApi.ReimburseAttachmentSaveReq,
) {
  return requestClient.post<number>('/erp/reimburse/attachment/create', data);
}

/** 删除报销附件 */
export function deleteReimburseAttachment(id: number) {
  return requestClient.delete<boolean>(
    `/erp/reimburse/attachment/delete?id=${id}`,
  );
}

/** 查询报销附件列表 */
export function getReimburseAttachmentList(reimburseId: number) {
  return requestClient.get<ErpConstructionFinanceApi.ReimburseAttachment[]>(
    '/erp/reimburse/attachment/list',
    { params: { reimburseId } },
  );
}

// ==================== 付款 ====================

/** 创建付款单 */
export function createPayment(data: ErpConstructionFinanceApi.PaymentSaveReq) {
  return requestClient.post<number>('/erp/payment/create', data);
}

/** 创建并过账付款单 */
export function createAndPostPayment(
  data: ErpConstructionFinanceApi.PaymentSaveReq,
) {
  return requestClient.post<number>('/erp/payment/create-and-post', data);
}

/** 更新付款单 */
export function updatePayment(data: ErpConstructionFinanceApi.PaymentSaveReq) {
  return requestClient.put<boolean>('/erp/payment/update', data);
}

/** 删除付款单 */
export function deletePayment(id: number) {
  return requestClient.delete<boolean>(`/erp/payment/delete?id=${id}`);
}

/** 查询付款单详情 */
export function getPayment(id: number) {
  return requestClient.get<ErpConstructionFinanceApi.Payment>(
    `/erp/payment/get?id=${id}`,
  );
}

/** 查询付款单分页 */
export function getPaymentPage(
  params: ErpConstructionFinanceApi.PaymentPageParam,
) {
  return requestClient.get<PageResult<ErpConstructionFinanceApi.Payment>>(
    '/erp/payment/page',
    { params },
  );
}

/** 审批付款单 */
export function approvePayment(id: number) {
  return requestClient.post<boolean>(`/erp/payment/approve?id=${id}`);
}

/** 付款过账 / 失败重试 */
export function postPayment(id: number) {
  return requestClient.post<boolean>(`/erp/payment/post?id=${id}`);
}

/** 标记付款明细失败并回滚源单 */
export function failPaymentItem(
  data: ErpConstructionFinanceApi.PaymentFailReq,
) {
  return requestClient.post<boolean>('/erp/payment/fail-item', data);
}

/** 作废付款单 */
export function voidPayment(id: number) {
  return requestClient.post<boolean>(`/erp/payment/void?id=${id}`);
}

// ==================== 资金台账 ====================

/** 查询资金台账汇总 */
export function getFundLedgerSummary(
  params: ErpConstructionFinanceApi.FundLedgerSummaryReq,
) {
  return requestClient.get<ErpConstructionFinanceApi.FundLedgerSummary>(
    '/erp/fund-ledger/summary',
    { params },
  );
}

/** 查询账户期初详情 */
export function getAccountOpening(id: number) {
  return requestClient.get<ErpConstructionFinanceApi.FundAccountOpening>(
    `/erp/fund-ledger/opening/get?id=${id}`,
  );
}

/** 查询账户期初列表 */
export function getAccountOpeningList(accountId?: number) {
  return requestClient.get<ErpConstructionFinanceApi.FundAccountOpening[]>(
    '/erp/fund-ledger/opening/list',
    { params: accountId ? { accountId } : undefined },
  );
}

/** 保存账户期初（按账户 upsert） */
export function saveAccountOpening(
  data: ErpConstructionFinanceApi.FundAccountOpeningSaveReq,
) {
  return requestClient.post<number>('/erp/fund-ledger/opening/save', data);
}

/** 删除账户期初 */
export function deleteAccountOpening(id: number) {
  return requestClient.delete<boolean>(
    `/erp/fund-ledger/opening/delete?id=${id}`,
  );
}

/** 查询收支明细总账分页（含期初/期末余额与校验汇总） */
export function getFundLedgerPage(
  params: ErpConstructionFinanceApi.FundLedgerLinePageParam,
) {
  return requestClient.get<ErpConstructionFinanceApi.FundLedgerPage>(
    '/erp/fund-ledger/page',
    { params },
  );
}

// ==================== 其他收入/支出 ====================

/** 查询其他收入/支出分页 */
export function getOtherEntryPage(
  params: ErpConstructionFinanceApi.FundOtherEntryPageParam,
) {
  return requestClient.get<
    PageResult<ErpConstructionFinanceApi.FundOtherEntry>
  >('/erp/fund-other-entry/page', { params });
}

/** 登记其他收入/支出 */
export function createOtherEntry(
  data: ErpConstructionFinanceApi.FundOtherEntrySaveReq,
) {
  return requestClient.post<number>('/erp/fund-other-entry/create', data);
}

/** 作废其他收入/支出 */
export function voidOtherEntry(id: number) {
  return requestClient.post<boolean>(`/erp/fund-other-entry/void?id=${id}`);
}

// ==================== 成本科目 ====================

/** 创建成本科目 */
export function createCostCode(data: ErpConstructionFinanceApi.CostCode) {
  return requestClient.post<number>('/erp/cost-code/create', data);
}

/** 更新成本科目 */
export function updateCostCode(data: ErpConstructionFinanceApi.CostCode) {
  return requestClient.put<boolean>('/erp/cost-code/update', data);
}

/** 删除成本科目 */
export function deleteCostCode(id: number) {
  return requestClient.delete<boolean>(`/erp/cost-code/delete?id=${id}`);
}

/** 查询成本科目详情 */
export function getCostCode(id: number) {
  return requestClient.get<ErpConstructionFinanceApi.CostCode>(
    `/erp/cost-code/get?id=${id}`,
  );
}

/** 查询成本科目分页 */
export function getCostCodePage(
  params: ErpConstructionFinanceApi.CostCodePageParam,
) {
  return requestClient.get<PageResult<ErpConstructionFinanceApi.CostCode>>(
    '/erp/cost-code/page',
    { params },
  );
}

/** 查询成本科目精简列表 */
export function getCostCodeSimpleList() {
  return requestClient.get<ErpConstructionFinanceApi.CostCode[]>(
    '/erp/cost-code/simple-list',
  );
}

// ==================== 项目成本 ====================

/** 查询项目成本分页 */
export function getProjectCostPage(
  params: ErpConstructionFinanceApi.ProjectCostPageParam,
) {
  return requestClient.get<PageResult<ErpConstructionFinanceApi.ProjectCost>>(
    '/erp/project-cost/page',
    { params },
  );
}

// ==================== 统一应付台账 ====================

/** 查询统一应付台账分页 */
export function getPayablePage(
  params: ErpConstructionFinanceApi.PayablePageParam,
) {
  return requestClient.get<PageResult<ErpConstructionFinanceApi.Payable>>(
    '/erp/payable/page',
    { params },
  );
}

/** 查询待付清单（供付款选源单） */
export function getPayableUnpaidList(
  params: ErpConstructionFinanceApi.PayableUnpaidListParam,
) {
  return requestClient.get<ErpConstructionFinanceApi.Payable[]>(
    '/erp/payable/unpaid-list',
    { params },
  );
}

/** 查询应付台账汇总 */
export function getPayableSummary(
  params: ErpConstructionFinanceApi.PayableSummaryParam,
) {
  return requestClient.get<ErpConstructionFinanceApi.PayableSummary[]>(
    '/erp/payable/summary',
    { params },
  );
}

/** 从应付台账退回源单 */
export function returnPayable(data: ErpConstructionFinanceApi.PayableReturnReq) {
  return requestClient.post<boolean>('/erp/payable/return', data);
}

// ==================== 收付款管理（出纳池） ====================

/** 查询收付款统一出纳池分页 */
export function getCashSettlementPage(
  params: ErpConstructionFinanceApi.CashSettlementPageParam,
) {
  return requestClient.get<
    PageResult<ErpConstructionFinanceApi.CashSettlement>
  >('/erp/fin-cash-settlement/page', { params });
}

/** 查询收付款统一出纳池顶部统计 */
export function getCashSettlementSummary(projectId?: number) {
  return requestClient.get<ErpConstructionFinanceApi.CashSettlementSummary>(
    '/erp/fin-cash-settlement/summary',
    { params: projectId ? { projectId } : undefined },
  );
}

/** 出纳确认收款过账 */
export function confirmPostOwnerReceipt(
  data: ErpConstructionFinanceApi.OwnerReceiptConfirmPostReq,
) {
  return requestClient.post<boolean>(
    '/erp/fin-owner-receipt/confirm-post',
    data,
  );
}

/** 出纳退回收款 */
export function returnOwnerReceipt(
  data: ErpConstructionFinanceApi.CashSettlementReturnReq,
) {
  return requestClient.post<boolean>('/erp/fin-owner-receipt/return', data);
}

/** 出纳确认付款过账 */
export function confirmPostPayment(
  data: ErpConstructionFinanceApi.PaymentConfirmPostReq,
) {
  return requestClient.post<boolean>('/erp/payment/confirm-post', data);
}

/** 出纳退回付款 */
export function returnPayment(
  data: ErpConstructionFinanceApi.CashSettlementReturnReq,
) {
  return requestClient.post<boolean>('/erp/payment/return', data);
}
