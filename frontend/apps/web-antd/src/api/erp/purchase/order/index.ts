import type { PageParam, PageResult } from '@vben/request';

import { requestClient } from '#/api/request';

export namespace ErpPurchaseOrderApi {
  /** 发票类型 */
  export type InvoiceType = 'NONE' | 'NORMAL' | 'SPECIAL';

  /** 采购订单信息 */
  export interface PurchaseOrder {
    id?: number; // 订单编号
    no?: string; // 采购订单号
    status?: number; // 状态
    supplierId?: number; // 供应商编号
    supplierName?: string; // 供应商名称
    accountId?: number; // 结算账户编号
    orderTime?: Date | string; // 订单时间
    projectId?: number; // 项目编号
    contractId?: number; // 合同编号
    warehouseId?: number; // 现场仓编号
    arrivalDate?: string; // 到场日
    truckNo?: string; // 车号
    postingVersion?: number; // 过账版本
    invoiceType?: InvoiceType; // 发票类型
    defaultTaxPercent?: number; // 默认税率
    totalCount?: number; // 合计数量
    totalPrice?: number; // 含税金额合计
    totalProductPrice?: number; // 未税金额合计
    totalTaxPrice?: number; // 税额合计
    discountPercent?: number; // 优惠率，百分比
    discountPrice?: number; // 优惠金额
    depositPrice?: number; // 定金金额
    fileUrl?: string; // 附件地址
    proofImages?: string[]; // 收据/货单图片附件地址列表（选填）
    paymentProofImages?: string[]; // 支付截图 URL 列表（审批必填）
    remark?: string; // 备注
    creator?: string;
    creatorName?: string; // 创建人名称
    createTime?: Date; // 创建时间
    inCount?: number; // 采购入库数量
    returnCount?: number; // 采购退货数量
    itemCount?: number; // 明细行数
    itemNames?: string; // 材料名称列表
    items?: PurchaseOrderItem[]; // 订单项列表
  }

  /** 采购订单项信息 */
  export interface PurchaseOrderItem {
    id?: number; // 订单项编号
    seq?: number; // 前端行号
    orderId?: number; // 采购订单编号
    boqItemId?: number; // BOQ 材料项编号
    catalogId?: number; // 采购清单编号
    category?: string; // 材料分类
    itemCode?: string; // 材料编码快照
    itemName?: string; // 材料名称快照
    spec?: string; // 规格型号
    unit?: string; // 单位快照
    purchasePrice?: number; // 采购未税单价
    count?: number; // 数量
    taxPercent?: number; // 税率，百分比
    taxPrice?: number; // 税额
    totalPrice?: number; // 未税金额
    totalProductPrice?: number; // 未税金额（前端兼容字段）
    totalPriceTaxIncl?: number; // 含税金额（前端计算字段）
    grossUnitPrice?: number; // 含税单价（前端计算字段）
    remark?: string; // 备注
    inCount?: number; // 已入库数量
    returnCount?: number; // 已退货数量
  }

  /** 采购订单分页查询参数 */
  export interface PurchaseOrderPageParam extends PageParam {
    no?: string;
    projectId?: number;
    supplierId?: number;
    orderTime?: string[];
    invoiceType?: InvoiceType;
    creator?: string;
    status?: number;
    remark?: string;
    inStatus?: number;
    returnStatus?: number;
    inEnable?: boolean;
  }

  /** 采购订单明细新增/修改请求 */
  export interface PurchaseOrderItemSaveReq {
    id?: number; // 明细编号
    orderId: number; // 采购订单编号
    catalogId?: number; // 采购清单编号
    boqItemId?: number; // BOQ 材料项编号
    category?: string; // 材料分类
    itemName?: string; // 材料名称
    spec?: string; // 规格型号
    unit?: string; // 单位
    count: number; // 数量
    purchasePrice?: number; // 未税单价
    taxPercent?: number; // 税率
    remark?: string; // 备注
  }

  /** 采购订单整单保存请求明细 */
  export interface PurchaseOrderSaveItem {
    id?: number;
    catalogId?: number;
    boqItemId?: number;
    category?: string;
    itemName: string;
    spec?: string;
    unit: string;
    count: number;
    purchasePrice: number;
    taxPercent: number;
    remark?: string;
  }

  /** 采购订单整单保存请求 */
  export interface PurchaseOrderSaveReq extends Omit<PurchaseOrder, 'items'> {
    items: PurchaseOrderSaveItem[];
  }
}

/** 查询采购订单分页 */
export function getPurchaseOrderPage(
  params: ErpPurchaseOrderApi.PurchaseOrderPageParam,
) {
  return requestClient.get<PageResult<ErpPurchaseOrderApi.PurchaseOrder>>(
    '/erp/purchase-order/page',
    { params },
  );
}

/** 查询采购订单详情 */
export function getPurchaseOrder(id: number) {
  return requestClient.get<ErpPurchaseOrderApi.PurchaseOrder>(
    `/erp/purchase-order/get?id=${id}`,
  );
}

/** 新增采购订单 */
export function createPurchaseOrder(
  data: ErpPurchaseOrderApi.PurchaseOrder | ErpPurchaseOrderApi.PurchaseOrderSaveReq,
) {
  return requestClient.post<number>('/erp/purchase-order/create', data);
}

/** 修改采购订单 */
export function updatePurchaseOrder(
  data: ErpPurchaseOrderApi.PurchaseOrder | ErpPurchaseOrderApi.PurchaseOrderSaveReq,
) {
  return requestClient.put('/erp/purchase-order/update', data);
}

/** 更新采购订单的状态 */
export function updatePurchaseOrderStatus(id: number, status: number) {
  return requestClient.put('/erp/purchase-order/update-status', null, {
    params: { id, status },
  });
}

/** 删除采购订单 */
export function deletePurchaseOrder(ids: number[]) {
  return requestClient.delete('/erp/purchase-order/delete', {
    params: { ids: ids.join(',') },
  });
}

/** 导出采购订单 Excel */
export function exportPurchaseOrder(params: any) {
  return requestClient.download('/erp/purchase-order/export-excel', { params });
}

/** 查询采购订单明细列表 */
export function getPurchaseOrderItemList(orderId: number) {
  return requestClient.get<ErpPurchaseOrderApi.PurchaseOrderItem[]>(
    '/erp/purchase-order/item/list',
    { params: { orderId } },
  );
}

/** 新增采购订单明细 */
export function createPurchaseOrderItem(
  data: ErpPurchaseOrderApi.PurchaseOrderItemSaveReq,
) {
  return requestClient.post<number>('/erp/purchase-order/item/create', data);
}

/** 修改采购订单明细 */
export function updatePurchaseOrderItem(
  data: ErpPurchaseOrderApi.PurchaseOrderItemSaveReq,
) {
  return requestClient.put('/erp/purchase-order/item/update', data);
}

/** 删除采购订单明细 */
export function deletePurchaseOrderItem(id: number) {
  return requestClient.delete('/erp/purchase-order/item/delete', {
    params: { id },
  });
}
