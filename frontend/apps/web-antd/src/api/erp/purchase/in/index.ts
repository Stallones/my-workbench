import type { PageParam, PageResult } from '@vben/request';

import { requestClient } from '#/api/request';

export namespace ErpPurchaseInApi {
  /** 发票类型 */
  export type InvoiceType = 'NONE' | 'NORMAL' | 'SPECIAL';

  /** 收票状态 */
  export type InvoiceStatus = 'NOT_REQUIRED' | 'RECEIVED' | 'UNRECEIVED';

  /** 采购入库信息 */
  export interface PurchaseIn {
    id?: number; // 入库编号
    no?: string; // 采购入库号
    status?: number; // 状态
    supplierId?: number; // 供应商编号
    supplierName?: string; // 供应商名称
    accountId?: number; // 结算账户编号
    inTime?: Date | string; // 入库时间
    projectId?: number; // 项目编号
    contractId?: number; // 合同编号
    warehouseId?: number; // 现场仓编号
    arrivalDate?: string; // 到场日
    truckNo?: string; // 车号
    postingVersion?: number; // 过账版本
    orderId?: number; // 采购订单编号
    orderNo?: string; // 采购订单号
    invoiceType?: InvoiceType; // 发票类型
    invoiceStatus?: InvoiceStatus; // 收票状态
    invoiceNo?: string; // 发票号码
    invoiceDate?: string; // 开票日期
    invoiceFileUrl?: string; // 发票附件
    totalCount?: number; // 合计数量
    totalPrice?: number; // 含税金额合计
    paymentPrice?: number; // 已付款金额
    remainingPayableAmount?: number; // 待付/待核销金额（V52）
    settlementMode?: 'PAYABLE' | 'PRIVATE_ADVANCE'; // 结算方式（V52）
    advancePayerName?: string; // 私户垫付人
    advanceReimburseId?: number; // 已核销报销单编号
    totalProductPrice?: number; // 未税金额合计
    totalTaxPrice?: number; // 税额合计
    discountPercent?: number; // 优惠率，百分比
    discountPrice?: number; // 优惠金额
    otherPrice?: number; // 其它金额
    fileUrl?: string; // 附件地址
    proofImages?: string[]; // 收据/货单图片附件地址列表（选填）
    paymentProofImages?: string[]; // 支付截图 URL 列表
    remark?: string; // 备注
    creator?: string;
    creatorName?: string; // 创建人名称
    createTime?: Date; // 创建时间
    itemNames?: string; // 材料名称列表
    items?: PurchaseInItem[]; // 采购入库明细
  }

  /** 采购入库分页查询参数 */
  export interface PurchaseInPageParam extends PageParam {
    no?: string;
    inKey?: string;
    orderNo?: string;
    projectId?: number;
    supplierId?: number;
    warehouseId?: number;
    accountId?: number;
    invoiceType?: InvoiceType;
    invoiceStatus?: InvoiceStatus;
    paymentStatus?: number;
    paymentEnable?: boolean;
    settlementMode?: string;
    status?: number;
    creator?: string;
    remark?: string;
    inTime?: string[];
  }

  /** 采购入库明细 */
  export interface PurchaseInItem {
    id?: number;
    seq?: number; // 前端行号
    inKey?: string; // 入库唯一Key（入库单号-物料编码）
    orderItemId?: number; // 采购订单项编号
    warehouseId?: number; // 仓库编号（必须等于表头现场仓）
    catalogId?: number; // 物料清单编号
    boqItemId?: number; // BOQ 材料项编号（兼容旧字段）
    itemCode?: string; // 材料编码快照
    itemName?: string; // 材料名称快照
    spec?: string; // 规格型号
    unit?: string; // 单位快照
    purchasePrice?: number; // 采购单价
    count?: number; // 数量
    taxPercent?: number; // 税率，百分比
    taxPrice?: number; // 税额
    totalPrice?: number; // 含税金额
    totalProductPrice?: number; // 未税金额
    remark?: string; // 备注
  }

  /** 采购入库票税汇总 */
  export interface InvoiceSummary {
    totalAmount: number; // 已审核入库单含税总额
    deductibleTax: number; // 专票可抵扣进项税合计
    pendingInvoiceAmount: number; // 待收票金额
  }

  /** 本次采购入库涉及的 B 料旧结存 */
  export interface PreviousBStock {
    catalogId?: number;
    boqItemId?: number;
    itemCode?: string;
    itemName?: string;
    spec?: string;
    unit?: string;
    remainCount: number;
  }

  /** 登记收票请求 */
  export interface RegisterInvoiceReq {
    id: number; // 入库单编号
    invoiceType?: InvoiceType; // 发票类型
    invoiceStatus?: InvoiceStatus; // 收票状态
    invoiceNo?: string; // 发票号码
    invoiceDate?: string; // 开票日期
    invoiceFileUrl?: string; // 发票附件
  }
}

/** 查询采购入库分页 */
export function getPurchaseInPage(
  params: ErpPurchaseInApi.PurchaseInPageParam,
) {
  return requestClient.get<PageResult<ErpPurchaseInApi.PurchaseIn>>(
    '/erp/purchase-in/page',
    {
      params,
    },
  );
}

/** 查询采购入库票税汇总（按当前筛选条件） */
export function getPurchaseInSummary(
  params: ErpPurchaseInApi.PurchaseInPageParam,
) {
  return requestClient.get<ErpPurchaseInApi.InvoiceSummary>(
    '/erp/purchase-in/summary',
    { params },
  );
}

/** 查询采购入库详情 */
export function getPurchaseIn(id: number) {
  return requestClient.get<ErpPurchaseInApi.PurchaseIn>(
    `/erp/purchase-in/get?id=${id}`,
  );
}

/** 新增采购入库 */
export function createPurchaseIn(data: ErpPurchaseInApi.PurchaseIn) {
  return requestClient.post('/erp/purchase-in/create', data);
}

/** 修改采购入库 */
export function updatePurchaseIn(data: ErpPurchaseInApi.PurchaseIn) {
  return requestClient.put('/erp/purchase-in/update', data);
}

/** 更新采购入库的状态 */
export function updatePurchaseInStatus(
  id: number,
  status: number,
  clearPreviousItemIds?: number[],
) {
  return requestClient.put('/erp/purchase-in/update-status', null, {
    params: {
      id,
      status,
      clearPreviousItemIds:
        clearPreviousItemIds && clearPreviousItemIds.length > 0
          ? clearPreviousItemIds.join(',')
          : undefined,
    },
  });
}

/** 查询本次采购入库涉及的 B 料旧结存（审核前提示） */
export function getPreviousBStock(id: number) {
  return requestClient.get<ErpPurchaseInApi.PreviousBStock[]>(
    '/erp/purchase-in/previous-b-stock',
    { params: { id } },
  );
}

/** 删除采购入库 */
export function deletePurchaseIn(ids: number[]) {
  return requestClient.delete('/erp/purchase-in/delete', {
    params: {
      ids: ids.join(','),
    },
  });
}

/** 已审核入库单登记收票（仅票税字段，不改库存/成本） */
export function registerPurchaseInInvoice(
  data: ErpPurchaseInApi.RegisterInvoiceReq,
) {
  return requestClient.post('/erp/purchase-in/register-invoice', data);
}

/** 退回采购订单（删除入库单并反冲已入库账务，采购订单退回草稿） */
export function returnPurchaseInToOrder(id: number) {
  return requestClient.post('/erp/purchase-in/return-to-order', null, {
    params: { id },
  });
}

/** 导出采购入库 Excel */
export function exportPurchaseIn(params: any) {
  return requestClient.download('/erp/purchase-in/export-excel', {
    params,
  });
}
