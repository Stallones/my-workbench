import type { PageParam, PageResult } from '@vben/request';

import { requestClient } from '#/api/request';

export namespace ErpConstructionEngineeringApi {
  // ==================== 定额参考库 ====================

  /** 定额清单（按项目+合同维护，手填单价、累计已计量） */
  export interface Quota {
    id?: number; // 定额编号
    code?: string; // 定额编码（留空后端自动生成 DE 编号）
    name: string; // 定额项目名称
    projectId?: number; // 项目编号（新录入必填）
    projectName?: string; // 项目名称
    contractId?: number; // 合同编号（新录入必填）
    contractName?: string; // 合同名称
    groupName?: string; // 表内分组
    category?: string; // 专业分类（erp_boq_category）
    spec?: string; // 规格型号
    material?: string; // 材质
    unit?: string; // 计量单位
    quantity?: number; // 暂估/参考工程量
    unitPrice?: number; // 定额手填单价
    amount?: number; // 金额 = quantity × unitPrice
    measuredQuantity?: number; // 累计已审定计量数量
    measuredAmount?: number; // 累计已审定计量金额
    sort?: number; // 排序号
    sourceDesc?: string; // 定额来源说明
    status?: number; // 状态：0 启用 / 1 停用
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }

  /** 定额清单分页查询参数 */
  export interface QuotaPageParam extends PageParam {
    projectId?: number;
    contractId?: number;
    code?: string;
    name?: string;
    keyword?: string;
    groupName?: string;
    category?: string;
    spec?: string;
    material?: string;
    status?: number;
  }

  /** 定额清单精简列表项 */
  export interface QuotaSimple {
    id: number;
    code?: string;
    name: string;
    projectId?: number;
    contractId?: number;
    groupName?: string;
    category?: string;
    spec?: string;
    material?: string;
    unit?: string;
    quantity?: number;
    unitPrice?: number;
    status?: number;
  }

  /** 定额清单新增/修改请求 */
  export interface QuotaSaveReq {
    id?: number;
    code?: string;
    name: string;
    projectId: number;
    contractId: number;
    groupName?: string;
    category?: string;
    spec?: string;
    material?: string;
    unit?: string;
    quantity?: number;
    unitPrice?: number;
    sort?: number;
    sourceDesc?: string;
    status?: number;
    remark?: string;
  }

  // ==================== 变更签证单 ====================

  /** 单据附件 */
  export interface EngAttachment {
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

  /** 单据附件新增请求 */
  export interface EngAttachmentSaveReq {
    bizId: number;
    fileId?: number;
    fileUrl: string;
    fileName?: string;
    fileSize?: number;
    remark?: string;
  }

  /** 变更签证明细 */
  export interface ChangeOrderItem {
    id?: number; // 明细编号
    changeOrderId?: number; // 变更单编号
    projectId?: number; // 项目编号
    direction?: number; // 增减方向：1 增项 / -1 核减
    pricingSource?: string; // 计价来源：BOQ 合同清单价 / QUOTA 定额价
    boqItemId?: number; // BOQ 清单项编号（BOQ 时必填）
    quotaId?: number; // 定额编号（QUOTA 时可选）
    pricingItemId?: number; // 统一计价清单编号
    itemCode?: string; // 清单编码 / 定额编码快照
    itemName?: string; // 工件/工作名称
    spec?: string; // 规格型号
    material?: string; // 材质
    unit?: string; // 单位
    quantity?: number; // 变更工程量（绝对值）
    unitPrice?: number; // 单价
    amount?: number; // 带符号金额
    remark?: string; // 备注
  }

  /** 每日签证工人明细 */
  export interface ChangeOrderWorker {
    id?: number;
    changeOrderId?: number;
    workerId?: number;
    workerName?: string;
    workTypeId?: number;
    workTypeName?: string;
    workHours?: number;
    hourlyRate?: number;
    amount?: number;
    remark?: string;
  }

  /** 每日签证工人明细保存请求 */
  export interface ChangeOrderWorkerSaveReq {
    workerId?: number;
    workerName?: string;
    workTypeId?: number;
    workTypeName?: string;
    workHours?: number;
    hourlyRate?: number;
    remark?: string;
  }

  /** 每日签证（变更签证单） */
  export interface ChangeOrder {
    id?: number; // 签证单编号
    no?: string; // 单号（BG 前缀）
    projectId?: number; // 项目编号
    projectName?: string; // 项目名称
    contractId?: number; // 业主合同编号
    contractNo?: string; // 合同编号
    contractName?: string; // 合同名称
    changeType?: string; // 类型：SITE_VISA / OWNER_CHANGE / DESIGN_CHANGE
    changeTypeName?: string; // 类型名称
    title?: string; // 签证主题
    workContent?: string; // 每日签证工作内容
    workerCount?: number; // 工人数（主表优先）
    workHours?: number; // 总工时（小时，主表优先）
    hourlyRate?: number; // 工时单价（选填）
    imageUrls?: string[]; // 现场签证图片 URL 列表
    occurDate?: number[] | string; // 发生/签证日期
    periodYm?: string; // 归属月份 YYYY-MM
    totalAmount?: number; // 带符号估算净额（0=待月度审定定价）
    reason?: string; // 变更/签证原因
    status?: number; // 状态：0 草稿 / 10 已确认 / 40 已作废
    statusName?: string;
    measurementId?: number; // 已导入的月度计量单编号
    measurementNo?: string; // 已导入的月度计量单号
    confirmTime?: string;
    confirmUserId?: number;
    confirmedBy?: string;
    remark?: string;
    createTime?: string;
    workers?: ChangeOrderWorker[];
    items?: ChangeOrderItem[];
    attachments?: EngAttachment[];
  }

  /** 每日签证分页查询参数 */
  export interface ChangeOrderPageParam extends PageParam {
    no?: string;
    projectId?: number;
    contractId?: number;
    changeType?: string;
    title?: string;
    periodYm?: string;
    status?: number;
    measured?: boolean; // 是否已导入计量单
    occurDate?: string[]; // 发生日期区间 [开始, 结束]
  }

  /** 变更签证明细新增/修改请求 */
  export interface ChangeOrderItemSaveReq {
    id?: number;
    direction: number;
    pricingSource: string;
    boqItemId?: number;
    quotaId?: number;
    pricingItemId?: number;
    itemCode?: string;
    itemName: string;
    spec?: string;
    material?: string;
    unit?: string;
    quantity: number;
    unitPrice: number;
    remark?: string;
  }

  /** 每日签证新增/修改请求 */
  export interface ChangeOrderSaveReq {
    id?: number;
    projectId: number;
    contractId: number;
    changeType?: string;
    title?: string;
    occurDate: string;
    periodYm?: string;
    workContent?: string;
    workerCount?: number;
    workHours?: number;
    hourlyRate?: number;
    totalAmount?: number;
    imageUrls?: string[];
    workers?: ChangeOrderWorkerSaveReq[];
    reason?: string;
    remark?: string;
    items?: ChangeOrderItemSaveReq[];
  }

  /** 待计量变更签证查询参数 */
  export interface ChangeOrderUnmeasuredParam {
    contractId: number;
    projectId?: number;
  }

  // ==================== 返工单 ====================

  /** 返工明细 */
  export interface ReworkItem {
    id?: number; // 明细编号
    reworkId?: number; // 返工单编号
    projectId?: number; // 项目编号
    pricingSource?: string; // 计价来源：BOQ / QUOTA
    boqItemId?: number; // BOQ 清单项编号
    quotaId?: number; // 定额编号
    pricingItemId?: number; // 统一计价清单编号
    itemCode?: string; // 清单编码 / 定额编码快照
    itemName?: string; // 工件/工作名称
    spec?: string; // 规格型号
    material?: string; // 材质
    unit?: string; // 单位
    quantity?: number; // 返工工程量
    unitPrice?: number; // 单价
    amount?: number; // 金额
    remark?: string; // 备注
  }

  /** 返工单 */
  export interface Rework {
    id?: number; // 返工单编号
    no?: string; // 单号（FG 前缀）
    projectId?: number; // 项目编号
    projectName?: string; // 项目名称
    contractId?: number; // 业主合同编号（OWNER 时必填）
    contractNo?: string; // 合同编号
    contractName?: string; // 合同名称
    liabilityType?: string; // 责任归属：OWNER / SELF / SUPPLIER
    liabilityTypeName?: string;
    supplierId?: number; // 责任供应商编号（SUPPLIER 时必填）
    supplierName?: string; // 供应商名称
    teamId?: number; // 责任班组编号（SELF 时可选）
    teamName?: string; // 班组名称
    workerId?: number; // 责任工人编号（SELF 时可选）
    workerName?: string; // 工人姓名
    title?: string; // 返工部位/事项标题
    occurDate?: number[] | string; // 返工发生日期
    periodYm?: string; // 归属月份 YYYY-MM
    totalAmount?: number; // 返工核算金额
    deductAmount?: number; // 已关联追偿/扣款金额
    undeductedAmount?: number; // 未追偿金额
    deductSourceType?: string; // 关联扣款/赔款单据类型
    deductSourceId?: number; // 关联扣款/赔款单据编号
    responsiblePartyName?: string; // 责任方展示名称/甲方指令人说明
    reason?: string; // 返工原因与处理方案
    linkedDeductNote?: string; // 追溯备注
    status?: number; // 状态：0 草稿 / 10 已确认 / 40 已作废
    statusName?: string;
    measurementId?: number; // 已导入的月度计量单编号
    measurementNo?: string; // 已导入的月度计量单号
    confirmTime?: string;
    confirmUserId?: number;
    confirmedBy?: string;
    remark?: string;
    createTime?: string;
    items?: ReworkItem[];
    attachments?: EngAttachment[];
  }

  /** 返工单分页查询参数 */
  export interface ReworkPageParam extends PageParam {
    no?: string;
    projectId?: number;
    contractId?: number;
    liabilityType?: string;
    supplierId?: number;
    title?: string;
    periodYm?: string;
    status?: number;
    measured?: boolean; // 是否已导入计量单
    occurDate?: string[]; // 发生日期区间 [开始, 结束]
  }

  /** 返工明细新增/修改请求 */
  export interface ReworkItemSaveReq {
    id?: number;
    pricingSource: string;
    boqItemId?: number;
    quotaId?: number;
    pricingItemId?: number;
    itemCode?: string;
    itemName: string;
    spec?: string;
    material?: string;
    unit?: string;
    quantity: number;
    unitPrice: number;
    remark?: string;
  }

  /** 返工单新增/修改请求 */
  export interface ReworkSaveReq {
    id?: number;
    projectId: number;
    contractId?: number;
    liabilityType: string;
    supplierId?: number;
    teamId?: number;
    workerId?: number;
    title: string;
    occurDate: string;
    periodYm: string;
    responsiblePartyName?: string;
    reason?: string;
    linkedDeductNote?: string;
    remark?: string;
    items: ReworkItemSaveReq[];
  }

  /** 待计量甲方返工单查询参数 */
  export interface ReworkUnmeasuredOwnerParam {
    contractId: number;
    projectId?: number;
  }

  /** 返工关联扣款/追偿请求 */
  export interface ReworkLinkDeductReq {
    reworkId: number; // 返工单编号
    sourceType: string; // OTHER_ENTRY / PAYROLL / PURCHASE_RETURN / OTHER
    sourceId?: number; // 来源单据编号
    amount: number; // 本次关联金额
    note?: string; // 追溯备注
  }

  // ==================== 每日计量单 ====================

  /** 每日计量作业分类 */
  export type DailyMeasureWorkCategory = 'DEMOLITION' | 'NEW_INSTALL';

  /** 每日计量来源模式 */
  export type DailyMeasureSourceMode = 'CUSTOM' | 'PRICING';

  /** 可选甲供库存计价项（不区分合同内外） */
  export interface DailyMeasureSelectableStock {
    pricingItemId: number;
    code?: string;
    category?: string;
    specMode?: string;
    name?: string;
    material?: string;
    materialGrade?: string;
    connMethod?: string;
    dn?: string;
    description?: string;
    unit?: string;
    unitPrice?: number;
    availableStock?: number;
  }

  /** 每日计量明细 */
  export interface DailyMeasureItem {
    id?: number;
    dailyMeasureId?: number;
    projectId?: number;
    workCategory?: DailyMeasureWorkCategory;
    workCategoryName?: string;
    sourceMode?: DailyMeasureSourceMode;
    pricingItemId?: number;
    boqItemId?: number;
    category?: string;
    itemCode?: string;
    itemName?: string;
    material?: string;
    materialGrade?: string;
    connMethod?: string;
    dn?: string;
    spec?: string;
    unit?: string;
    availableStock?: number;
    currentStock?: number;
    quantity?: number;
    baseUnitPrice?: number;
    priceFactor?: number;
    unitPrice?: number;
    amount?: number;
    remark?: string;
  }

  /** 每日计量单 */
  export interface DailyMeasure {
    id?: number;
    no?: string; // 单号（DJ 前缀）
    projectId?: number;
    projectName?: string;
    contractId?: number;
    contractNo?: string;
    contractName?: string;
    warehouseId?: number;
    warehouseName?: string;
    measureDate?: number[] | string;
    periodYm?: string;
    newInstallAmount?: number;
    demolitionAmount?: number;
    totalAmount?: number;
    status?: number; // 0 草稿 / 10 已确认 / 40 已作废
    statusName?: string;
    measurementId?: number;
    measurementNo?: string;
    confirmTime?: string;
    confirmUserId?: number;
    confirmedBy?: string;
    remark?: string;
    createTime?: string;
    itemCount?: number;
    items?: DailyMeasureItem[];
  }

  /** 每日计量分页查询参数 */
  export interface DailyMeasurePageParam extends PageParam {
    no?: string;
    projectId?: number;
    contractId?: number;
    warehouseId?: number;
    periodYm?: string;
    status?: number;
    measured?: boolean;
    measureDate?: string[];
  }

  /** 每日计量明细新增/修改请求 */
  export interface DailyMeasureItemSaveReq {
    workCategory: DailyMeasureWorkCategory;
    sourceMode?: DailyMeasureSourceMode;
    pricingItemId?: number;
    category?: string;
    itemCode?: string;
    itemName?: string;
    material?: string;
    materialGrade?: string;
    connMethod?: string;
    dn?: string;
    spec?: string;
    unit?: string;
    quantity: number;
    priceFactor?: number;
    unitPrice?: number;
    remark?: string;
  }

  /** 每日计量新增/修改请求 */
  export interface DailyMeasureSaveReq {
    id?: number;
    projectId: number;
    contractId: number;
    warehouseId: number;
    measureDate: string;
    remark?: string;
    items: DailyMeasureItemSaveReq[];
  }
}

// ==================== 定额参考库 ====================

/** 查询定额参考库分页 */
export function getEngQuotaPage(
  params: ErpConstructionEngineeringApi.QuotaPageParam,
) {
  return requestClient.get<PageResult<ErpConstructionEngineeringApi.Quota>>(
    '/erp/eng-quota/page',
    { params },
  );
}

/** 查询启用定额精简列表（选价弹窗/明细行，可按项目+合同过滤） */
export function getEngQuotaSimpleList(params?: {
  contractId?: number;
  keyword?: string;
  projectId?: number;
}) {
  return requestClient.get<ErpConstructionEngineeringApi.QuotaSimple[]>(
    '/erp/eng-quota/simple-list',
    { params },
  );
}

/** 查询定额参考库详情 */
export function getEngQuota(id: number) {
  return requestClient.get<ErpConstructionEngineeringApi.Quota>(
    `/erp/eng-quota/get?id=${id}`,
  );
}

/** 新增定额参考库 */
export function createEngQuota(
  data: ErpConstructionEngineeringApi.QuotaSaveReq,
) {
  return requestClient.post<number>('/erp/eng-quota/create', data);
}

/** 修改定额参考库 */
export function updateEngQuota(
  data: ErpConstructionEngineeringApi.QuotaSaveReq,
) {
  return requestClient.put<boolean>('/erp/eng-quota/update', data);
}

/** 启用 / 停用定额参考库 */
export function updateEngQuotaStatus(id: number, status: number) {
  return requestClient.put<boolean>(
    `/erp/eng-quota/update-status?id=${id}&status=${status}`,
  );
}

/** 删除定额参考库（被引用时后端会提示改为停用） */
export function deleteEngQuota(id: number) {
  return requestClient.delete<boolean>(`/erp/eng-quota/delete?id=${id}`);
}

// ==================== 变更签证单 ====================

/** 查询变更签证分页 */
export function getEngChangeOrderPage(
  params: ErpConstructionEngineeringApi.ChangeOrderPageParam,
) {
  return requestClient.get<
    PageResult<ErpConstructionEngineeringApi.ChangeOrder>
  >('/erp/eng-change-order/page', { params });
}

/** 查询变更签证详情（含明细与附件） */
export function getEngChangeOrder(id: number) {
  return requestClient.get<ErpConstructionEngineeringApi.ChangeOrder>(
    `/erp/eng-change-order/get?id=${id}`,
  );
}

/** 查询合同下待计量变更签证池（已确认且未入计量单） */
export function getEngChangeOrderUnmeasuredList(
  params: ErpConstructionEngineeringApi.ChangeOrderUnmeasuredParam,
) {
  return requestClient.get<ErpConstructionEngineeringApi.ChangeOrder[]>(
    '/erp/eng-change-order/unmeasured-list',
    { params },
  );
}

/** 新增变更签证草稿 */
export function createEngChangeOrder(
  data: ErpConstructionEngineeringApi.ChangeOrderSaveReq,
) {
  return requestClient.post<number>('/erp/eng-change-order/create', data);
}

/** 新增并确认变更签证 */
export function createAndConfirmEngChangeOrder(
  data: ErpConstructionEngineeringApi.ChangeOrderSaveReq,
) {
  return requestClient.post<number>(
    '/erp/eng-change-order/create-and-confirm',
    data,
  );
}

/** 修改变更签证草稿 */
export function updateEngChangeOrder(
  data: ErpConstructionEngineeringApi.ChangeOrderSaveReq,
) {
  return requestClient.put<boolean>('/erp/eng-change-order/update', data);
}

/** 删除变更签证草稿 */
export function deleteEngChangeOrder(id: number) {
  return requestClient.delete<boolean>(`/erp/eng-change-order/delete?id=${id}`);
}

/** 确认变更签证（进入待计量池） */
export function confirmEngChangeOrder(id: number) {
  return requestClient.post<boolean>(`/erp/eng-change-order/confirm?id=${id}`);
}

/** 反确认变更签证（仅已确认且未计量） */
export function unconfirmEngChangeOrder(id: number) {
  return requestClient.post<boolean>(
    `/erp/eng-change-order/unconfirm?id=${id}`,
  );
}

/** 作废变更签证（仅已确认且未计量） */
export function voidEngChangeOrder(id: number) {
  return requestClient.post<boolean>(`/erp/eng-change-order/void?id=${id}`);
}

/** 查询变更签证附件列表 */
export function getEngChangeOrderAttachmentList(bizId: number) {
  return requestClient.get<ErpConstructionEngineeringApi.EngAttachment[]>(
    '/erp/eng-change-order/attachment/list',
    { params: { changeOrderId: bizId } },
  );
}

/** 新增变更签证附件 */
export function createEngChangeOrderAttachment(
  data: ErpConstructionEngineeringApi.EngAttachmentSaveReq,
) {
  return requestClient.post<number>(
    '/erp/eng-change-order/attachment/create',
    data,
  );
}

/** 删除变更签证附件 */
export function deleteEngChangeOrderAttachment(id: number) {
  return requestClient.delete<boolean>(
    `/erp/eng-change-order/attachment/delete?id=${id}`,
  );
}

// ==================== 返工单 ====================

/** 查询返工单分页 */
export function getEngReworkPage(
  params: ErpConstructionEngineeringApi.ReworkPageParam,
) {
  return requestClient.get<PageResult<ErpConstructionEngineeringApi.Rework>>(
    '/erp/eng-rework/page',
    { params },
  );
}

/** 查询返工单详情（含明细、附件与扣款追偿信息） */
export function getEngRework(id: number) {
  return requestClient.get<ErpConstructionEngineeringApi.Rework>(
    `/erp/eng-rework/get?id=${id}`,
  );
}

/** 查询合同下待计量甲方返工单池（OWNER / 已确认 / 未入计量单） */
export function getEngReworkUnmeasuredOwnerList(
  params: ErpConstructionEngineeringApi.ReworkUnmeasuredOwnerParam,
) {
  return requestClient.get<ErpConstructionEngineeringApi.Rework[]>(
    '/erp/eng-rework/unmeasured-owner-list',
    { params },
  );
}

/** 新增返工单草稿 */
export function createEngRework(
  data: ErpConstructionEngineeringApi.ReworkSaveReq,
) {
  return requestClient.post<number>('/erp/eng-rework/create', data);
}

/** 新增并确认返工单 */
export function createAndConfirmEngRework(
  data: ErpConstructionEngineeringApi.ReworkSaveReq,
) {
  return requestClient.post<number>('/erp/eng-rework/create-and-confirm', data);
}

/** 修改返工单草稿 */
export function updateEngRework(
  data: ErpConstructionEngineeringApi.ReworkSaveReq,
) {
  return requestClient.put<boolean>('/erp/eng-rework/update', data);
}

/** 删除返工单草稿 */
export function deleteEngRework(id: number) {
  return requestClient.delete<boolean>(`/erp/eng-rework/delete?id=${id}`);
}

/** 确认返工单 */
export function confirmEngRework(id: number) {
  return requestClient.post<boolean>(`/erp/eng-rework/confirm?id=${id}`);
}

/** 反确认返工单（仅已确认且未计量） */
export function unconfirmEngRework(id: number) {
  return requestClient.post<boolean>(`/erp/eng-rework/unconfirm?id=${id}`);
}

/** 作废返工单（仅已确认且未计量） */
export function voidEngRework(id: number) {
  return requestClient.post<boolean>(`/erp/eng-rework/void?id=${id}`);
}

/** 关联返工扣款/追偿（工资扣款、采购退货、其他收入等） */
export function linkEngReworkDeduct(
  data: ErpConstructionEngineeringApi.ReworkLinkDeductReq,
) {
  return requestClient.post<boolean>('/erp/eng-rework/link-deduct', data);
}

/** 查询返工单附件列表 */
export function getEngReworkAttachmentList(bizId: number) {
  return requestClient.get<ErpConstructionEngineeringApi.EngAttachment[]>(
    '/erp/eng-rework/attachment/list',
    { params: { reworkId: bizId } },
  );
}

/** 新增返工单附件 */
export function createEngReworkAttachment(
  data: ErpConstructionEngineeringApi.EngAttachmentSaveReq,
) {
  return requestClient.post<number>('/erp/eng-rework/attachment/create', data);
}

/** 删除返工单附件 */
export function deleteEngReworkAttachment(id: number) {
  return requestClient.delete<boolean>(
    `/erp/eng-rework/attachment/delete?id=${id}`,
  );
}

// ==================== 每日计量单 ====================

/** 查询可选甲供库存计价项（按项目+现场仓，不区分合同内外） */
export function getEngDailyMeasureSelectableStockList(params: {
  projectId: number;
  warehouseId: number;
}) {
  return requestClient.get<
    ErpConstructionEngineeringApi.DailyMeasureSelectableStock[]
  >('/erp/eng-daily-measure/selectable-stock-list', { params });
}

/** 查询每日计量单分页 */
export function getEngDailyMeasurePage(
  params: ErpConstructionEngineeringApi.DailyMeasurePageParam,
) {
  return requestClient.get<
    PageResult<ErpConstructionEngineeringApi.DailyMeasure>
  >('/erp/eng-daily-measure/page', { params });
}

/** 查询每日计量单详情 */
export function getEngDailyMeasure(id: number) {
  return requestClient.get<ErpConstructionEngineeringApi.DailyMeasure>(
    '/erp/eng-daily-measure/get',
    { params: { id } },
  );
}

/** 查询待月度计量每日计量单列表 */
export function getEngDailyMeasureUnmeasuredList(params?: {
  contractId?: number;
  projectId?: number;
}) {
  return requestClient.get<ErpConstructionEngineeringApi.DailyMeasure[]>(
    '/erp/eng-daily-measure/unmeasured-list',
    { params },
  );
}

/** 新增每日计量单草稿 */
export function createEngDailyMeasure(
  data: ErpConstructionEngineeringApi.DailyMeasureSaveReq,
) {
  return requestClient.post<number>('/erp/eng-daily-measure/create', data);
}

/** 新增并确认每日计量单（立即扣甲供库存） */
export function createAndConfirmEngDailyMeasure(
  data: ErpConstructionEngineeringApi.DailyMeasureSaveReq,
) {
  return requestClient.post<number>(
    '/erp/eng-daily-measure/create-and-confirm',
    data,
  );
}

/** 修改每日计量单草稿 */
export function updateEngDailyMeasure(
  data: ErpConstructionEngineeringApi.DailyMeasureSaveReq,
) {
  return requestClient.put<boolean>('/erp/eng-daily-measure/update', data);
}

/** 删除每日计量单草稿 */
export function deleteEngDailyMeasure(id: number) {
  return requestClient.delete<boolean>(`/erp/eng-daily-measure/delete?id=${id}`);
}

/** 确认每日计量单（扣减甲供库存） */
export function confirmEngDailyMeasure(id: number) {
  return requestClient.post<boolean>(
    `/erp/eng-daily-measure/confirm?id=${id}`,
  );
}

/** 反确认每日计量单（红冲回库） */
export function unconfirmEngDailyMeasure(id: number) {
  return requestClient.post<boolean>(
    `/erp/eng-daily-measure/unconfirm?id=${id}`,
  );
}

/** 作废每日计量单（红冲回库） */
export function voidEngDailyMeasure(id: number) {
  return requestClient.post<boolean>(`/erp/eng-daily-measure/void?id=${id}`);
}
