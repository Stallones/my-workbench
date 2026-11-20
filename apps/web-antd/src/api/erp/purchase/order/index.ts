import type { PageParam, PageResult } from '@vben/request';

import { requestClient } from '#/api/request';

export namespace ErpPurchaseOrderApi {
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
    totalCount?: number; // 合计数量
    totalPrice?: number; // 含税金额合计
    totalProductPrice?: number; // 未税金额合计
    totalTaxPrice?: number; // 税额合计
    discountPercent?: number; // 优惠率，百分比
    discountPrice?: number; // 优惠金额
    depositPrice?: number; // 定金金额
    fileUrl?: string; // 附件地址
    remark?: string; // 备注
    creator?: string;
    creatorName?: string; // 创建人名称
    createTime?: Date; // 创建时间
    inCount?: number; // 采购入库数量
    returnCount?: number; // 采购退货数量
    itemNames?: string; // 材料名称列表
    items?: PurchaseOrderItem[]; // 订单项列表
  }

  /** 采购订单项信息 */
  export interface PurchaseOrderItem {
    id?: number; // 订单项编号
    seq?: number; // 前端行号
    orderId?: number; // 采购订单编号
    boqItemId?: number; // BOQ 材料项编号
    itemCode?: string; // 材料编码快照
    itemName?: string; // 材料名称快照
    unit?: string; // 单位快照
    purchasePrice?: number; // 采购单价
    count?: number; // 数量
    taxPercent?: number; // 税率，百分比
    taxPrice?: number; // 税额
    totalPrice?: number; // 含税金额
    totalProductPrice?: number; // 未税金额
    remark?: string; // 备注
    inCount?: number; // 已入库数量
    returnCount?: number; // 已退货数量
  }
}

/** 查询采购订单分页 */
export function getPurchaseOrderPage(params: PageParam) {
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
export function createPurchaseOrder(data: ErpPurchaseOrderApi.PurchaseOrder) {
  return requestClient.post('/erp/purchase-order/create', data);
}

/** 修改采购订单 */
export function updatePurchaseOrder(data: ErpPurchaseOrderApi.PurchaseOrder) {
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
