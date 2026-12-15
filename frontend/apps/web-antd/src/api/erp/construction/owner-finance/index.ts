import type { PageParam, PageResult } from '@vben/request';

import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { getContractListByProjectId } from '#/api/erp/construction/project';
import { requestClient } from '#/api/request';

/**
 * 查询项目的甲方合同（业主/补充且生效），用于 BOQ/计量/应收/质保金选择。
 * 仅前端过滤，后端仍会校验合同类型与状态。
 */
export async function getOwnerContractsByProjectId(projectId?: number) {
  if (!projectId) {
    return [] as ErpConstructionProjectApi.Contract[];
  }
  const contracts = await getContractListByProjectId(projectId);
  return contracts.filter(
    (contract) =>
      (contract.contractType === 'OWNER' ||
        contract.contractType === 'SUPPLEMENT') &&
      contract.status === 10,
  );
}

export namespace ErpConstructionOwnerFinanceApi {
  // ==================== BOQ 清单 ====================

  /** BOQ 清单项 */
  export interface BoqItem {
    id?: number; // 清单项编号
    no?: string; // 内部号（后端生成）
    projectId: number; // 项目编号
    projectName?: string; // 项目名称
    contractId: number; // 合同编号
    contractName?: string; // 合同名称
    itemType?: string; // 清单项类型：WORK/MATERIAL
    stockUnit?: string; // 材料项库存单位
    category?: string; // 合同清单分类
    groupName?: string; // 表内分组
    spec?: string; // 配件规格
    material?: string; // 材质
    ext1?: string; // 备用字段1（设备类=单重(t)）
    ext2?: string; // 备用字段2（设备类=楼层）
    ext3?: string; // 备用字段3
    ext4?: string; // 备用字段4
    ext5?: string; // 备用字段5
    parentId?: number; // 父项编号，0 表示根
    itemCode: string; // 清单编码
    itemName: string; // 清单名称
    wbsCode?: string; // WBS 编码
    unit?: string; // 单位
    quantity: number; // 清单数量
    unitPrice: number; // 单价
    amount?: number; // 金额 = 数量 × 单价
    measuredQuantity?: number; // 累计计量数量
    measuredAmount?: number; // 累计计量金额
    remainingQuantity?: number; // 剩余数量 = 清单数量 - 累计计量数量
    status?: number; // 状态：0 启用，20 停用
    sort?: number; // 排序
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }

  /** BOQ 精简项（计量/材料选择用） */
  export interface BoqItemSimple {
    id?: number; // 清单项编号
    no?: string; // 内部号
    itemCode?: string; // 清单编码
    itemName?: string; // 清单名称
    unit?: string; // 单位
    itemType?: string; // 清单项类型：WORK/MATERIAL
    stockUnit?: string; // 材料项库存单位
    category?: string; // 合同清单分类
    groupName?: string; // 表内分组
    spec?: string; // 配件规格
    material?: string; // 材质
    ext1?: string; // 备用字段1（设备类=单重(t)）
    ext2?: string; // 备用字段2（设备类=楼层）
    ext3?: string; // 备用字段3
    ext4?: string; // 备用字段4
    ext5?: string; // 备用字段5
    parentId?: number; // 父项编号，0 表示根
    wbsCode?: string; // WBS 编码
    amount?: number; // 清单金额
    status?: number; // 状态
    sort?: number; // 排序
    remark?: string; // 备注
    quantity?: number; // 清单数量
    measuredQuantity?: number; // 累计计量数量
    remainingQuantity?: number; // 剩余数量
    unitPrice?: number; // 单价
  }

  /** 计量材料消耗行 */
  export interface MeasurementConsumption {
    id?: number;
    sourceItemId?: number;
    itemSource?: string;
    itemId?: number;
    boqItemId?: number;
    itemCode?: string;
    itemName?: string;
    ownerType?: string; // A 甲供 / B 乙自购
    warehouseId?: number;
    quantity?: number;
    unit?: string;
    status?: number; // 0 草稿 / 20 已过账 / 40 已反冲
    postingVersion?: number;
    remark?: string;
  }

  /** BOQ 分页查询参数 */
  export interface BoqItemPageParam extends PageParam {
    projectId?: number;
    contractId?: number;
    itemType?: string;
    materialSource?: string;
    category?: string;
    itemCode?: string;
    itemName?: string;
    material?: string;
    status?: number;
  }

  /** BOQ 新增/修改请求 */
  export interface BoqItemSaveReq {
    id?: number;
    projectId: number;
    contractId: number;
    itemType?: string;
    stockUnit?: string;
    category?: string;
    groupName?: string;
    spec?: string;
    material?: string;
    ext1?: string;
    ext2?: string;
    ext3?: string;
    ext4?: string;
    ext5?: string;
    parentId?: number;
    itemCode: string;
    itemName: string;
    wbsCode?: string;
    unit?: string;
    quantity: number;
    unitPrice: number;
    status?: number;
    sort?: number;
    remark?: string;
  }

  // ==================== 月度计量 ====================

  /** 计量业务分类：装新 / 拆除 / 签证变更 / 返工 */
  export type MeasurementWorkCategory =
    | 'CHANGE_VISA'
    | 'DEMOLITION'
    | 'NEW_INSTALL'
    | 'REWORK';

  /** 计量计价来源：合同清单价 / 定额价 */
  export type MeasurementPricingSource = 'BOQ' | 'NEGOTIATED' | 'QUOTA';

  /** 计量明细来源单据类型 */
  export type MeasurementSourceDocType =
    | 'CHANGE_ORDER'
    | 'DAILY_MEASURE'
    | 'MANUAL'
    | 'REWORK';

  /** 计量明细 */
  export interface MeasurementItem {
    id?: number; // 明细编号
    measurementId?: number; // 计量单编号
    projectId?: number; // 项目编号
    workCategory?: MeasurementWorkCategory; // 业务分类（缺省 NEW_INSTALL）
    pricingSource?: MeasurementPricingSource; // 计价来源（缺省 BOQ）
    boqItemId?: number; // BOQ 清单项编号（定额/变更行为空）
    quotaId?: number; // 定额编号
    pricingItemId?: number; // 统一计价清单编号
    quotaCode?: string; // 定额编码快照
    itemCode?: string; // 清单/定额编码快照
    itemName?: string; // 清单/定额名称快照
    spec?: string; // 规格型号快照
    material?: string; // 材质快照
    wbsCode?: string; // WBS 编码
    unit?: string; // 单位
    declaredQuantity: number; // 申报数量（负变更时为负）
    approvedQuantity?: number; // 审定数量
    unitPrice?: number; // 申报单价（BOQ/定额快照）
    approvedUnitPrice?: null | number; // 审定单价；空表示沿用申报价
    declaredAmount?: number; // 申报金额（负变更时为负）
    approvedAmount?: number; // 审定金额
    sourceDocType?: MeasurementSourceDocType; // 来源单据类型
    sourceDocId?: number; // 来源主单编号
    sourceDocNo?: string; // 来源单号快照
    sourceDocItemId?: number; // 来源单据明细编号
    consumptions?: MeasurementConsumption[]; // 材料消耗行
    remark?: string; // 备注
  }

  /** 月度计量单 */
  export interface Measurement {
    id?: number; // 计量单编号
    no?: string; // 计量单号（后端生成）
    projectId?: number; // 项目编号
    projectName?: string; // 项目名称
    contractId?: number; // 合同编号
    contractName?: string; // 合同名称
    periodYm?: string; // 期间 YYYY-MM
    measureDate?: string; // 计量日期
    declaredAmount?: number; // 申报金额
    approvedAmount?: number; // 审定金额
    newInstallDeclaredAmount?: number; // 本月装新清单工件申报小计
    newInstallApprovedAmount?: number; // 本月装新清单工件审定小计
    demolitionDeclaredAmount?: number; // 本月旧件拆除申报小计
    demolitionApprovedAmount?: number; // 本月旧件拆除审定小计
    changeVisaDeclaredAmount?: number; // 本月签证变更申报小计（可为负）
    changeVisaApprovedAmount?: number; // 本月签证变更审定小计（可为负）
    reworkDeclaredAmount?: number; // 本月甲方返工申报小计
    reworkApprovedAmount?: number; // 本月甲方返工审定小计
    deductAdvanceAmount?: number; // 扣预付款
    deductMaterialAmount?: number; // 扣甲供材
    deductRetentionAmount?: number; // 扣质保金（后端计算）
    deductPenaltyAmount?: number; // 扣罚款
    deductOtherAmount?: number; // 其他扣款
    deductionAmount?: number; // 扣款合计
    netAmount?: number; // 净额
    monthlyRetentionRate?: number; // 当月质保金率（快照）
    paymentPlanId?: number; // 付款计划编号
    receivableId?: number; // 生成的应收编号
    status?: number; // 状态：0 草稿，10 已申报，20 已审定，40 已作废
    submitTime?: string; // 提交时间
    approveTime?: string; // 审定时间
    approvedBy?: number; // 审定人
    approveRemark?: string; // 审定意见
    remark?: string; // 备注
    consumptionPostingVersion?: number; // 消耗过账版本
    items?: MeasurementItem[]; // 计量明细
    createTime?: string; // 创建时间
  }

  /** 计量分页查询参数 */
  export interface MeasurementPageParam extends PageParam {
    projectId?: number;
    contractId?: number;
    periodYm?: string;
    status?: number;
    stage?: string;
    measureDate?: string[];
  }

  /** 计量材料消耗新增/修改请求 */
  export interface MeasurementConsumptionSaveReq {
    itemSource?: string;
    itemId?: number;
    boqItemId?: number;
    ownerType: string;
    warehouseId?: number;
    quantity: number;
    remark?: string;
  }

  /** 计量明细新增/修改请求（仅装新/拆除手动行） */
  export interface MeasurementItemSaveReq {
    workCategory?: MeasurementWorkCategory; // 装新 / 拆除
    pricingSource?: MeasurementPricingSource; // 合同清单价 / 定额价
    boqItemId?: number; // 清单价时必填
    quotaId?: number; // 定额价时必填
    pricingItemId?: number; // 统一计价清单编号（优先传此字段）
    unitPrice?: number; // 申报单价（QUOTA 行允许微调；BOQ 行后端强制合同价）
    declaredQuantity: number; // 申报数量
    approvedQuantity?: number; // 审定数量（兼容旧字段）
    consumptions?: MeasurementConsumptionSaveReq[]; // 材料消耗行
    remark?: string; // 备注
  }

  /** 计量新增/修改请求 */
  export interface MeasurementSaveReq {
    id?: number;
    projectId: number;
    contractId: number;
    periodYm: string;
    measureDate: string;
    remark?: string;
    dailyMeasureIds?: number[]; // 整单导入的每日计量单编号
    changeOrderIds?: number[]; // 整单导入的每日签证单编号
    reworkIds?: number[]; // 历史兼容：甲方返工单编号
    items: MeasurementItemSaveReq[]; // 手动录入的装新/拆除明细（新流程传空数组）
  }

  /** 计量审定明细 */
  export interface MeasurementApproveItem {
    id: number; // 计量明细编号
    approvedQuantity: number; // 审定数量
    approvedUnitPrice?: number; // 审定单价：留空沿用申报价，0 为零价核定
  }

  /** 计量消耗修改请求 */
  export interface MeasurementConsumptionUpdateReq {
    measurementId: number;
    items: Array<MeasurementConsumptionSaveReq & { sourceItemId: number }>;
  }

  /** 计量审定请求 */
  export interface MeasurementApproveReq {
    id: number;
    items: MeasurementApproveItem[];
    deductAdvanceAmount?: number;
    deductMaterialAmount?: number;
    deductPenaltyAmount?: number;
    deductOtherAmount?: number;
    paymentPlanId?: number; // P2a 前端暂不使用
    dueDate?: string;
    comment?: string;
  }

  // ==================== 应收台账 ====================

  /** 应收 */
  export interface Receivable {
    id?: number; // 应收编号
    no?: string; // 应收号
    projectId?: number; // 项目编号
    projectName?: string; // 项目名称
    contractId?: number; // 合同编号
    contractName?: string; // 合同名称
    customerId?: number; // 客户编号
    customerName?: string; // 客户名称
    sourceType?: string; // 来源：MEASUREMENT/SETTLEMENT/RETAINAGE/ADVANCE/OPENING/OTHER
    sourceId?: number; // 来源单据编号
    sourceNo?: string; // 来源单号
    receivableDate?: string; // 应收日期
    dueDate?: string; // 到期日
    dueDateSource?: string; // 到期日来源：PLAN/TERMS/MANUAL
    paymentPlanId?: number; // 付款计划编号
    amount?: number; // 应收金额
    receivedAmount?: number; // 已收金额
    unreceivedAmount?: number; // 未收金额
    pendingReceiptAmount?: number; // 待出纳确认收款金额
    availableAmount?: number; // 当前可发起收款金额
    pendingReceiptNos?: string[]; // 占用的待确认收款单号列表
    status?: number; // 状态：0 待收款，10 部分收款，20 已收清，40 已作废
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }

  /** 应收分页查询参数 */
  export interface ReceivablePageParam extends PageParam {
    no?: string;
    projectId?: number;
    contractId?: number;
    customerId?: number;
    sourceType?: string;
    status?: number;
    stage?: string;
    dueDate?: string[];
  }

  /** 应收新增/修改请求（手工来源） */
  export interface ReceivableSaveReq {
    id?: number;
    projectId: number;
    contractId: number;
    customerId?: number;
    sourceType: string; // SETTLEMENT/ADVANCE/OPENING/OTHER
    receivableDate: string;
    dueDate: string;
    amount: number;
    remark?: string;
  }

  /** 未收应收（P2b 收款核销选择器用） */
  export interface ReceivableUnreceived {
    id?: number; // 应收编号
    no?: string; // 应收号
    dueDate?: string; // 到期日
    amount?: number; // 应收金额
    receivedAmount?: number; // 已收金额
    unreceivedAmount?: number; // 未收金额
  }

  // ==================== 质保金台账 / 当月比率 ====================

  /** 质保金台账 */
  export interface Retention {
    id?: number; // 台账编号
    no?: string; // 台账号
    projectId?: number; // 项目编号
    projectName?: string; // 项目名称
    contractId?: number; // 合同编号
    contractName?: string; // 合同名称
    retentionType?: string; // 类型：QUALITY/PERFORMANCE/WAGE_DEPOSIT/OTHER
    finalSettlementAmount?: number; // 最终结算额
    contractRetentionRate?: number; // 合同质保金比例（小数）
    targetAmount?: number; // 目标金额
    retainedAmount?: number; // 累计已扣
    adjustedAmount?: number; // 累计调整
    releasedAmount?: number; // 累计已释放
    balanceAmount?: number; // 余额
    status?: number; // 状态：0 计提中，10 已结算，20 已释放完毕
    settledDate?: string; // 结算日期
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }

  /** 质保金台账分页查询参数 */
  export interface RetentionPageParam extends PageParam {
    projectId?: number;
    contractId?: number;
    retentionType?: string;
    status?: number;
  }

  /** 当月质保金比率 */
  export interface RetentionRate {
    id?: number; // 比率编号
    periodYm: string; // 期间 YYYY-MM
    rate: number; // 比率（小数，0.03 = 3%）
    status?: number; // 状态：0 启用，20 停用
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }

  /** 当月质保金比率分页查询参数 */
  export interface RetentionRatePageParam extends PageParam {
    periodYm?: string;
  }

  /** 当月质保金比率新增/修改请求 */
  export interface RetentionRateSaveReq {
    id?: number;
    periodYm: string;
    rate: number;
    status?: number;
    remark?: string;
  }

  // ==================== 甲方收款 / 核销 ====================

  /** 收款核销明细 */
  export interface ReceiptAllocation {
    id?: number; // 分配编号
    receiptId?: number; // 收款编号
    receivableId: number; // 应收编号
    projectId?: number; // 项目编号
    receivableNo?: string; // 应收号
    dueDate?: string; // 到期日
    amount: number; // 分配金额
    status?: number; // 状态：0 正常，40 已作废
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }

  /** 甲方收款 */
  export interface OwnerReceipt {
    id?: number; // 收款编号
    no?: string; // 收款号
    projectId?: number; // 项目编号
    projectName?: string; // 项目名称
    contractId?: number; // 合同编号
    contractName?: string; // 合同名称
    customerId?: number; // 客户编号
    customerName?: string; // 客户名称
    receiptType?: string; // 收款类型：ADVANCE/PROGRESS/SETTLEMENT/RETENTION/OTHER
    settlementType?: string; // 结算方式：CASH/OWNER_DIRECT_PAY/ACCEPTANCE_BILL/MATERIAL_OFFSET/OTHER
    accountId?: number; // 收款账户编号（仅 CASH）
    accountName?: string; // 收款账户名称
    receiptDate?: string; // 收款日期
    amount?: number; // 收款金额（毛额 = 净现金 + 资质扣税 + 资质管理费）
    qualTaxDeductAmount?: number; // 资质方扣税金额（甲方直接扣留）
    qualMgmtFeeAmount?: number; // 资质方管理费金额（甲方直接扣留）
    netCashAmount?: number; // 净现金到账金额
    allocatedAmount?: number; // 已分配金额
    unallocatedAmount?: number; // 未分配金额
    bankTxnNo?: string; // 银行流水号
    status?: number; // 状态：0 草稿，10 已过账，40 已作废
    postedTime?: string; // 过账时间
    remark?: string; // 备注
    allocations?: ReceiptAllocation[]; // 核销明细
    createTime?: string; // 创建时间
  }

  /** 收款分页查询参数 */
  export interface OwnerReceiptPageParam extends PageParam {
    no?: string;
    projectId?: number;
    contractId?: number;
    customerId?: number;
    receiptType?: string;
    settlementType?: string;
    status?: number;
    receiptDate?: string[];
  }

  /** 收款核销行新增请求 */
  export interface ReceiptAllocationSaveReq {
    receivableId: number;
    amount: number;
    remark?: string;
  }

  /** 收款新增/修改请求 */
  export interface OwnerReceiptSaveReq {
    id?: number;
    projectId: number;
    contractId?: number;
    customerId?: number;
    receiptType: string;
    settlementType: string;
    accountId?: number;
    receiptDate: string;
    amount?: number; // 收款毛额（不传时按净额 + 扣税 + 管理费推导）
    qualTaxDeductAmount?: number; // 资质方扣税金额
    qualMgmtFeeAmount?: number; // 资质方管理费金额
    netCashAmount?: number; // 净现金到账金额
    bankTxnNo?: string;
    remark?: string;
    allocations?: ReceiptAllocationSaveReq[];
  }

  /** 已过账收款追加核销请求 */
  export interface ReceiptAllocationReq {
    receiptId: number;
    items: ReceiptAllocationSaveReq[];
  }

  // ==================== 质保金释放 / 调整 / 结算 ====================

  /** 质保金释放单 */
  export interface RetentionRelease {
    id?: number; // 释放编号
    no?: string; // 释放号
    retentionId?: number; // 台账编号
    projectId?: number; // 项目编号
    projectName?: string; // 项目名称
    contractId?: number; // 合同编号
    contractName?: string; // 合同名称
    releaseDate?: string; // 释放日期
    releaseType?: string; // 释放类型：PARTIAL/FULL
    amount?: number; // 释放金额
    receivableId?: number; // 生成的应收编号
    status?: number; // 状态：0 草稿，10 已审批，40 已作废
    approveTime?: string; // 审批时间
    approvedBy?: number; // 审批人
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }

  /** 质保金释放分页查询参数 */
  export interface RetentionReleasePageParam extends PageParam {
    retentionId?: number;
    projectId?: number;
    contractId?: number;
    status?: number;
  }

  /** 质保金释放新增/修改请求 */
  export interface RetentionReleaseSaveReq {
    id?: number;
    retentionId: number;
    releaseDate: string;
    releaseType: string;
    amount: number;
    remark?: string;
  }

  /** 质保金调整 */
  export interface RetentionAdjustment {
    id?: number; // 调整编号
    no?: string; // 调整号
    retentionId?: number; // 台账编号
    projectId?: number; // 项目编号
    projectName?: string; // 项目名称
    contractId?: number; // 合同编号
    contractName?: string; // 合同名称
    adjustmentType?: string; // 调整类型：SETTLEMENT/MANUAL
    adjustmentDate?: string; // 调整日期
    amount?: number; // 调整金额（正数补扣，负数退还）
    reason?: string; // 原因
    status?: number; // 状态：0 草稿，10 已审批，40 已作废
    approveTime?: string; // 审批时间
    approvedBy?: number; // 审批人
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }

  /** 质保金调整分页查询参数 */
  export interface RetentionAdjustmentPageParam extends PageParam {
    retentionId?: number;
    projectId?: number;
    contractId?: number;
    adjustmentType?: string;
    status?: number;
  }

  /** 质保金调整新增/修改请求 */
  export interface RetentionAdjustmentSaveReq {
    id?: number;
    retentionId: number;
    adjustmentType: string;
    adjustmentDate: string;
    amount: number;
    reason?: string;
    remark?: string;
  }

  /** 质保金结算确认请求 */
  export interface RetentionSettleReq {
    retentionId: number;
    finalSettlementAmount: number;
    contractRetentionRate?: number;
    reason?: string;
  }

  // ==================== 付款计划 ====================

  /** 付款计划 */
  export interface PaymentPlan {
    id?: number; // 计划编号
    no?: string; // 计划号
    projectId?: number; // 项目编号
    projectName?: string; // 项目名称
    contractId?: number; // 合同编号
    contractName?: string; // 合同名称
    planStage?: string; // 阶段：ADVANCE/PROGRESS/SETTLEMENT/RETENTION/OTHER
    planName?: string; // 计划名称
    dueDate?: string; // 到期日
    amount?: number; // 计划金额
    percent?: number; // 比例（小数）
    paymentCondition?: string; // 付款条件
    status?: number; // 状态：0 未执行，10 已生成应收，40 已作废
    receivableId?: number; // 关联应收编号
    receivableNo?: string; // 关联应收单号
    sort?: number; // 排序
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }

  /** 付款计划分页查询参数 */
  export interface PaymentPlanPageParam extends PageParam {
    projectId?: number;
    contractId?: number;
    planStage?: string;
    status?: number;
    dueDate?: string[];
  }

  /** 付款计划新增/修改请求 */
  export interface PaymentPlanSaveReq {
    id?: number;
    projectId: number;
    contractId: number;
    planStage: string;
    planName?: string;
    dueDate: string;
    amount: number;
    percent?: number;
    paymentCondition?: string;
    sort?: number;
    remark?: string;
  }

  // ==================== 甲方对账 ====================

  /** 对账明细 */
  export interface ReconciliationItem {
    id?: number; // 明细编号
    reconciliationId?: number; // 对账单编号
    bizType: string; // 业务类型：CONTRACT/MEASUREMENT/RECEIVABLE/INVOICE/RECEIPT/ADJUSTMENT
    bizId?: number; // 业务单据编号
    bizNo?: string; // 业务单号
    bizDate?: string; // 业务日期
    direction?: number; // 方向：1 增加应收，-1 减少应收，0 仅备注
    ourAmount?: number; // 我方金额
    theirAmount?: number; // 甲方金额
    differenceAmount?: number; // 差异 = 我方 - 甲方
    description?: string; // 说明
    remark?: string; // 备注
  }

  /** 甲方对账单 */
  export interface Reconciliation {
    id?: number; // 对账单编号
    no?: string; // 对账号
    projectId?: number; // 项目编号
    projectName?: string; // 项目名称
    contractId?: number; // 合同编号
    contractName?: string; // 合同名称
    customerId?: number; // 客户编号
    customerName?: string; // 客户名称
    periodStart?: string; // 期间开始
    periodEnd?: string; // 期间结束
    openingBalance?: number; // 期初余额
    ourAmount?: number; // 本期我方金额（净额）
    theirAmount?: number; // 本期甲方金额（净额）
    differenceAmount?: number; // 差异
    closingBalance?: number; // 期末余额
    status?: number; // 状态：0 草稿，10 已确认，40 已作废
    confirmTime?: string; // 确认时间
    confirmedBy?: number; // 确认人
    remark?: string; // 备注
    items?: ReconciliationItem[]; // 对账明细
    createTime?: string; // 创建时间
  }

  /** 对账分页查询参数 */
  export interface ReconciliationPageParam extends PageParam {
    no?: string;
    projectId?: number;
    contractId?: number;
    customerId?: number;
    status?: number;
    periodStart?: string;
    periodEnd?: string;
  }

  /** 对账新增/修改请求 */
  export interface ReconciliationSaveReq {
    id?: number;
    projectId: number;
    contractId: number;
    periodStart: string;
    periodEnd: string;
    remark?: string;
  }

  /** 对账明细更新请求 */
  export interface ReconciliationItemUpdateReq {
    reconciliationId: number;
    items: Array<{
      id: number;
      theirAmount?: number;
      description?: string;
    }>;
  }

  /** 对账新增调整行请求 */
  export interface ReconciliationAdjustmentItemReq {
    reconciliationId: number;
    direction: number;
    ourAmount: number;
    theirAmount: number;
    bizDate?: string;
    description?: string;
    remark?: string;
  }

  /** 对账确认请求 */
  export interface ReconciliationConfirmReq {
    id: number;
    comment?: string;
  }

  // ==================== 应收账龄 ====================

  /** 账龄查询参数 */
  export interface AgingReq {
    asOfDate?: string;
    projectId?: number;
    contractId?: number;
    customerId?: number;
  }

  /** 质保金余额明细（账龄页单列） */
  export interface AgingRetentionBalance {
    id?: number; // 台账编号
    no?: string; // 台账号
    projectId?: number; // 项目编号
    projectName?: string; // 项目名称
    contractId?: number; // 合同编号
    contractName?: string; // 合同名称
    retentionType?: string; // 质保金类型：QUALITY/PERFORMANCE/WAGE_DEPOSIT/OTHER
    balanceAmount?: number; // 余额
    status?: number; // 状态：0 计提中，10 已结算
  }

  /** 账龄桶 */
  export interface AgingBucket {
    bucket?: string; // 桶编码：NOT_DUE/0_30/31_60/61_90/91_180/180_PLUS
    name?: string; // 桶名称
    count?: number; // 应收笔数
    amount?: number; // 未收金额合计
  }

  /** 账龄汇总 */
  export interface AgingSummary {
    asOfDate?: string; // 基准日
    totalAmount?: number; // 应收金额合计
    totalReceivedAmount?: number; // 已收金额合计
    totalUnreceivedAmount?: number; // 未收金额合计
    buckets?: AgingBucket[]; // 账龄桶（固定 6 个）
    retentionBalance?: number; // 质保金余额（单列）
    retentionItems?: AgingRetentionBalance[]; // 质保金余额明细
  }

  /** 账龄明细 */
  export interface AgingDetail {
    receivableId?: number; // 应收编号
    no?: string; // 应收单号
    customerId?: number; // 客户编号
    customerName?: string; // 客户名称
    projectId?: number; // 项目编号
    projectName?: string; // 项目名称
    contractId?: number; // 合同编号
    contractName?: string; // 合同名称
    dueDate?: string; // 到期日
    amount?: number; // 应收金额
    receivedAmount?: number; // 已收金额
    unreceivedAmount?: number; // 未收金额
    overdueDays?: number; // 逾期天数
    bucket?: string; // 账龄桶：NOT_DUE/0_30/31_60/61_90/91_180/180_PLUS
    bucketName?: string; // 账龄桶名称
  }
}

// ==================== BOQ 清单 ====================

/** 查询 BOQ 分页 */
export function getBoqItemPage(
  params: ErpConstructionOwnerFinanceApi.BoqItemPageParam,
) {
  return requestClient.get<PageResult<ErpConstructionOwnerFinanceApi.BoqItem>>(
    '/erp/boq-item/page',
    { params },
  );
}

/** 查询 BOQ 详情 */
export function getBoqItem(id: number) {
  return requestClient.get<ErpConstructionOwnerFinanceApi.BoqItem>(
    `/erp/boq-item/get?id=${id}`,
  );
}

/** 查询项目下可用材料项（采购/甲供/消耗选择器） */
export function getBoqMaterialList(params: {
  contractId?: number;
  projectId: number;
  status?: number;
}) {
  return requestClient.get<ErpConstructionOwnerFinanceApi.BoqItemSimple[]>(
    '/erp/boq-item/material-list',
    { params },
  );
}

/** 按合同查询 BOQ 清单（默认仅启用叶子行） */
export function getBoqItemListByContract(
  contractId: number,
  params?: { onlyLeaf?: boolean; status?: number },
) {
  return requestClient.get<ErpConstructionOwnerFinanceApi.BoqItemSimple[]>(
    '/erp/boq-item/list-by-contract',
    { params: { contractId, ...params } },
  );
}

/** 创建 BOQ 清单项 */
export function createBoqItem(
  data: ErpConstructionOwnerFinanceApi.BoqItemSaveReq,
) {
  return requestClient.post<number>('/erp/boq-item/create', data);
}

/** 更新 BOQ 清单项 */
export function updateBoqItem(
  data: ErpConstructionOwnerFinanceApi.BoqItemSaveReq,
) {
  return requestClient.put<boolean>('/erp/boq-item/update', data);
}

/** 删除 BOQ 清单项 */
export function deleteBoqItem(id: number) {
  return requestClient.delete<boolean>(`/erp/boq-item/delete?id=${id}`);
}

// ==================== 月度计量 ====================

/** 查询计量分页 */
export function getMeasurementPage(
  params: ErpConstructionOwnerFinanceApi.MeasurementPageParam,
) {
  return requestClient.get<
    PageResult<ErpConstructionOwnerFinanceApi.Measurement>
  >('/erp/measurement/page', { params });
}

/** 查询计量详情（含明细） */
export function getMeasurement(id: number) {
  return requestClient.get<ErpConstructionOwnerFinanceApi.Measurement>(
    `/erp/measurement/get?id=${id}`,
  );
}

/** 查询计量明细 */
export function getMeasurementItems(measurementId: number) {
  return requestClient.get<ErpConstructionOwnerFinanceApi.MeasurementItem[]>(
    '/erp/measurement/list-items',
    { params: { measurementId } },
  );
}

/** 创建计量单 */
export function createMeasurement(
  data: ErpConstructionOwnerFinanceApi.MeasurementSaveReq,
) {
  return requestClient.post<number>('/erp/measurement/create', data);
}

/** 更新计量单（仅草稿） */
export function updateMeasurement(
  data: ErpConstructionOwnerFinanceApi.MeasurementSaveReq,
) {
  return requestClient.put<boolean>('/erp/measurement/update', data);
}

/** 删除计量单（仅草稿） */
export function deleteMeasurement(id: number) {
  return requestClient.delete<boolean>(`/erp/measurement/delete?id=${id}`);
}

/** 提交计量单 */
export function submitMeasurement(id: number) {
  return requestClient.post<boolean>(`/erp/measurement/submit?id=${id}`);
}

/** 审定计量单（生成应收/质保金累计） */
export function approveMeasurement(
  data: ErpConstructionOwnerFinanceApi.MeasurementApproveReq,
) {
  return requestClient.post<boolean>('/erp/measurement/approve', data);
}

/** 修改月度计量材料消耗（仅草稿/已申报） */
export function updateMeasurementConsumptions(
  data: ErpConstructionOwnerFinanceApi.MeasurementConsumptionUpdateReq,
) {
  return requestClient.put<boolean>(
    '/erp/measurement/update-consumptions',
    data,
  );
}

/** 更正已审定计量的材料消耗（管理员，生成 104 流水） */
export function correctMeasurementConsumption(data: {
  batchItemId?: number;
  consumptionId: number;
  quantity: number;
  reason: string;
}) {
  return requestClient.post<boolean>(
    '/erp/measurement/correct-consumption',
    data,
  );
}

/** 退回计量单（已申报/已审定 -> 退回草稿，反冲应收/BOQ/库存/质保金） */
export function returnMeasurement(id: number) {
  return requestClient.post<boolean>(`/erp/measurement/return?id=${id}`);
}

/** 作废计量单 */
export function voidMeasurement(id: number) {
  return requestClient.post<boolean>(`/erp/measurement/void?id=${id}`);
}

// ==================== 应收台账 ====================

/** 查询应收分页 */
export function getReceivablePage(
  params: ErpConstructionOwnerFinanceApi.ReceivablePageParam,
) {
  return requestClient.get<
    PageResult<ErpConstructionOwnerFinanceApi.Receivable>
  >('/erp/receivable/page', { params });
}

/** 查询应收详情 */
export function getReceivable(id: number) {
  return requestClient.get<ErpConstructionOwnerFinanceApi.Receivable>(
    `/erp/receivable/get?id=${id}`,
  );
}

/** 查询未收应收列表（P2b 收款核销选择器用） */
export function getReceivableListUnreceived(params: {
  contractId?: number;
  projectId?: number;
}) {
  return requestClient.get<
    ErpConstructionOwnerFinanceApi.ReceivableUnreceived[]
  >('/erp/receivable/list-unreceived', { params });
}

/** 手工创建应收 */
export function createReceivable(
  data: ErpConstructionOwnerFinanceApi.ReceivableSaveReq,
) {
  return requestClient.post<number>('/erp/receivable/create', data);
}

/** 更新应收（手工来源） */
export function updateReceivable(
  data: ErpConstructionOwnerFinanceApi.ReceivableSaveReq,
) {
  return requestClient.put<boolean>('/erp/receivable/update', data);
}

/** 删除应收（仅无来源、无分配的草稿） */
export function deleteReceivable(id: number) {
  return requestClient.delete<boolean>(`/erp/receivable/delete?id=${id}`);
}

/** 作废应收（仅手工来源、未收款） */
export function voidReceivable(id: number) {
  return requestClient.post<boolean>(`/erp/receivable/void?id=${id}`);
}

// ==================== 质保金台账 / 当月比率 ====================

/** 查询质保金台账分页 */
export function getRetentionPage(
  params: ErpConstructionOwnerFinanceApi.RetentionPageParam,
) {
  return requestClient.get<
    PageResult<ErpConstructionOwnerFinanceApi.Retention>
  >('/erp/retention/page', { params });
}

/** 查询质保金台账详情（按 id 或 contractId） */
export function getRetention(params: { contractId?: number; id?: number }) {
  return requestClient.get<ErpConstructionOwnerFinanceApi.Retention>(
    '/erp/retention/get',
    { params },
  );
}

/** 查询当月质保金比率分页 */
export function getRetentionRatePage(
  params: ErpConstructionOwnerFinanceApi.RetentionRatePageParam,
) {
  return requestClient.get<
    PageResult<ErpConstructionOwnerFinanceApi.RetentionRate>
  >('/erp/retention/rate/page', { params });
}

/** 查询指定期间质保金比率 */
export function getRetentionRate(periodYm: string) {
  return requestClient.get<ErpConstructionOwnerFinanceApi.RetentionRate>(
    '/erp/retention/rate/get',
    { params: { periodYm } },
  );
}

/** 保存当月质保金比率（按期间 upsert） */
export function saveRetentionRate(
  data: ErpConstructionOwnerFinanceApi.RetentionRateSaveReq,
) {
  return requestClient.post<number>('/erp/retention/rate/save', data);
}

/** 删除当月质保金比率 */
export function deleteRetentionRate(id: number) {
  return requestClient.delete<boolean>(`/erp/retention/rate/delete?id=${id}`);
}

// ==================== 甲方收款 / 核销 ====================

/** 查询甲方收款分页 */
export function getOwnerReceiptPage(
  params: ErpConstructionOwnerFinanceApi.OwnerReceiptPageParam,
) {
  return requestClient.get<
    PageResult<ErpConstructionOwnerFinanceApi.OwnerReceipt>
  >('/erp/owner-receipt/page', { params });
}

/** 查询甲方收款详情（含核销明细） */
export function getOwnerReceipt(id: number) {
  return requestClient.get<ErpConstructionOwnerFinanceApi.OwnerReceipt>(
    `/erp/owner-receipt/get?id=${id}`,
  );
}

/** 创建甲方收款 */
export function createOwnerReceipt(
  data: ErpConstructionOwnerFinanceApi.OwnerReceiptSaveReq,
) {
  return requestClient.post<number>('/erp/owner-receipt/create', data);
}

/** 创建并过账甲方收款（保存即入账，失败整体回滚） */
export function createAndPostOwnerReceipt(
  data: ErpConstructionOwnerFinanceApi.OwnerReceiptSaveReq,
) {
  return requestClient.post<number>('/erp/owner-receipt/create-and-post', data);
}

/** 更新甲方收款（仅草稿） */
export function updateOwnerReceipt(
  data: ErpConstructionOwnerFinanceApi.OwnerReceiptSaveReq,
) {
  return requestClient.put<boolean>('/erp/owner-receipt/update', data);
}

/** 删除甲方收款（仅草稿） */
export function deleteOwnerReceipt(id: number) {
  return requestClient.delete<boolean>(`/erp/owner-receipt/delete?id=${id}`);
}

/** 过账甲方收款（应用核销、计入资金台账） */
export function postOwnerReceipt(id: number) {
  return requestClient.post<boolean>(`/erp/owner-receipt/post?id=${id}`);
}

/** 已过账收款追加核销 */
export function allocateOwnerReceipt(
  data: ErpConstructionOwnerFinanceApi.ReceiptAllocationReq,
) {
  return requestClient.post<boolean>('/erp/owner-receipt/allocate', data);
}

/** 作废甲方收款（反冲核销） */
export function voidOwnerReceipt(id: number) {
  return requestClient.post<boolean>(`/erp/owner-receipt/void?id=${id}`);
}

// ==================== 质保金释放 / 调整 / 结算 ====================

/** 查询质保金释放分页 */
export function getRetentionReleasePage(
  params: ErpConstructionOwnerFinanceApi.RetentionReleasePageParam,
) {
  return requestClient.get<
    PageResult<ErpConstructionOwnerFinanceApi.RetentionRelease>
  >('/erp/retention/release/page', { params });
}

/** 查询质保金释放详情 */
export function getRetentionRelease(id: number) {
  return requestClient.get<ErpConstructionOwnerFinanceApi.RetentionRelease>(
    `/erp/retention/release/get?id=${id}`,
  );
}

/** 创建质保金释放单 */
export function createRetentionRelease(
  data: ErpConstructionOwnerFinanceApi.RetentionReleaseSaveReq,
) {
  return requestClient.post<number>('/erp/retention/release/create', data);
}

/** 更新质保金释放单（仅草稿） */
export function updateRetentionRelease(
  data: ErpConstructionOwnerFinanceApi.RetentionReleaseSaveReq,
) {
  return requestClient.put<boolean>('/erp/retention/release/update', data);
}

/** 删除质保金释放单（仅草稿） */
export function deleteRetentionRelease(id: number) {
  return requestClient.delete<boolean>(
    `/erp/retention/release/delete?id=${id}`,
  );
}

/** 审批质保金释放单（生成 RETAINAGE 应收） */
export function approveRetentionRelease(id: number) {
  return requestClient.post<boolean>(`/erp/retention/release/approve?id=${id}`);
}

/** 退回质保金释放单（已审批且应收未收款 -> 退回草稿） */
export function returnRetentionRelease(id: number) {
  return requestClient.post<boolean>(`/erp/retention/release/return?id=${id}`);
}

/** 作废质保金释放单 */
export function voidRetentionRelease(id: number) {
  return requestClient.post<boolean>(`/erp/retention/release/void?id=${id}`);
}

/** 查询质保金调整分页 */
export function getRetentionAdjustmentPage(
  params: ErpConstructionOwnerFinanceApi.RetentionAdjustmentPageParam,
) {
  return requestClient.get<
    PageResult<ErpConstructionOwnerFinanceApi.RetentionAdjustment>
  >('/erp/retention/adjustment/page', { params });
}

/** 查询质保金调整详情 */
export function getRetentionAdjustment(id: number) {
  return requestClient.get<ErpConstructionOwnerFinanceApi.RetentionAdjustment>(
    `/erp/retention/adjustment/get?id=${id}`,
  );
}

/** 创建质保金调整单 */
export function createRetentionAdjustment(
  data: ErpConstructionOwnerFinanceApi.RetentionAdjustmentSaveReq,
) {
  return requestClient.post<number>('/erp/retention/adjustment/create', data);
}

/** 更新质保金调整单（仅草稿） */
export function updateRetentionAdjustment(
  data: ErpConstructionOwnerFinanceApi.RetentionAdjustmentSaveReq,
) {
  return requestClient.put<boolean>('/erp/retention/adjustment/update', data);
}

/** 删除质保金调整单（仅草稿） */
export function deleteRetentionAdjustment(id: number) {
  return requestClient.delete<boolean>(
    `/erp/retention/adjustment/delete?id=${id}`,
  );
}

/** 审批质保金调整单 */
export function approveRetentionAdjustment(id: number) {
  return requestClient.post<boolean>(
    `/erp/retention/adjustment/approve?id=${id}`,
  );
}

/** 作废质保金调整单（仅草稿） */
export function voidRetentionAdjustment(id: number) {
  return requestClient.post<boolean>(`/erp/retention/adjustment/void?id=${id}`);
}

/** 质保金结算确认（直接落账，不生成调整单） */
export function settleRetention(
  data: ErpConstructionOwnerFinanceApi.RetentionSettleReq,
) {
  return requestClient.post<number>('/erp/retention/settle', data);
}

/** 质保金快速释放（直接生成 RETAINAGE 应收） */
export function quickReleaseRetention(data: {
  retentionId: number;
  amount?: number;
  releaseDate: string;
  remark?: string;
}) {
  return requestClient.post<number>('/erp/retention/quick-release', data);
}

// ==================== 付款计划 ====================

/** 查询付款计划分页 */
export function getPaymentPlanPage(
  params: ErpConstructionOwnerFinanceApi.PaymentPlanPageParam,
) {
  return requestClient.get<
    PageResult<ErpConstructionOwnerFinanceApi.PaymentPlan>
  >('/erp/payment-plan/page', { params });
}

/** 查询付款计划详情 */
export function getPaymentPlan(id: number) {
  return requestClient.get<ErpConstructionOwnerFinanceApi.PaymentPlan>(
    `/erp/payment-plan/get?id=${id}`,
  );
}

/** 创建付款计划 */
export function createPaymentPlan(
  data: ErpConstructionOwnerFinanceApi.PaymentPlanSaveReq,
) {
  return requestClient.post<number>('/erp/payment-plan/create', data);
}

/** 更新付款计划（仅未执行） */
export function updatePaymentPlan(
  data: ErpConstructionOwnerFinanceApi.PaymentPlanSaveReq,
) {
  return requestClient.put<boolean>('/erp/payment-plan/update', data);
}

/** 删除付款计划（仅未执行） */
export function deletePaymentPlan(id: number) {
  return requestClient.delete<boolean>(`/erp/payment-plan/delete?id=${id}`);
}

/** 按付款计划生成应收 */
export function generatePaymentPlanReceivable(id: number) {
  return requestClient.post<number>(
    `/erp/payment-plan/generate-receivable?id=${id}`,
  );
}

// ==================== 甲方对账 ====================

/** 查询对账单分页 */
export function getReconciliationPage(
  params: ErpConstructionOwnerFinanceApi.ReconciliationPageParam,
) {
  return requestClient.get<
    PageResult<ErpConstructionOwnerFinanceApi.Reconciliation>
  >('/erp/reconciliation/page', { params });
}

/** 查询对账单详情（含明细） */
export function getReconciliation(id: number) {
  return requestClient.get<ErpConstructionOwnerFinanceApi.Reconciliation>(
    `/erp/reconciliation/get?id=${id}`,
  );
}

/** 创建对账单（草稿） */
export function createReconciliation(
  data: ErpConstructionOwnerFinanceApi.ReconciliationSaveReq,
) {
  return requestClient.post<number>('/erp/reconciliation/create', data);
}

/** 更新对账单（仅草稿） */
export function updateReconciliation(
  data: ErpConstructionOwnerFinanceApi.ReconciliationSaveReq,
) {
  return requestClient.put<boolean>('/erp/reconciliation/update', data);
}

/** 删除对账单（仅草稿） */
export function deleteReconciliation(id: number) {
  return requestClient.delete<boolean>(`/erp/reconciliation/delete?id=${id}`);
}

/** 生成/重算对账明细（仅草稿） */
export function generateReconciliation(id: number) {
  return requestClient.post<boolean>(`/erp/reconciliation/generate?id=${id}`);
}

/** 更新对账明细甲方金额/说明（仅草稿） */
export function updateReconciliationItems(
  data: ErpConstructionOwnerFinanceApi.ReconciliationItemUpdateReq,
) {
  return requestClient.put<boolean>('/erp/reconciliation/update-items', data);
}

/** 新增对账调整行（仅草稿） */
export function addReconciliationAdjustmentItem(
  data: ErpConstructionOwnerFinanceApi.ReconciliationAdjustmentItemReq,
) {
  return requestClient.post<number>(
    '/erp/reconciliation/add-adjustment-item',
    data,
  );
}

/** 确认对账单（锁定） */
export function confirmReconciliation(
  data: ErpConstructionOwnerFinanceApi.ReconciliationConfirmReq,
) {
  return requestClient.post<boolean>('/erp/reconciliation/confirm', data);
}

/** 作废对账单（仅草稿） */
export function voidReconciliation(id: number) {
  return requestClient.post<boolean>(`/erp/reconciliation/void?id=${id}`);
}

// ==================== 应收账龄 ====================

/** 查询应收账龄汇总 */
export function getReceivableAgingSummary(
  params: ErpConstructionOwnerFinanceApi.AgingReq,
) {
  return requestClient.get<ErpConstructionOwnerFinanceApi.AgingSummary>(
    '/erp/receivable-aging/summary',
    { params },
  );
}

/** 查询应收账龄明细 */
export function getReceivableAgingDetail(
  params: ErpConstructionOwnerFinanceApi.AgingReq,
) {
  return requestClient.get<ErpConstructionOwnerFinanceApi.AgingDetail[]>(
    '/erp/receivable-aging/detail',
    { params },
  );
}
