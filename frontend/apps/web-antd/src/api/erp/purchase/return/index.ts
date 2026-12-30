import type { PageResult } from '@vben/request';

import { requestClient } from '#/api/request';

export namespace ErpPurchaseReturnApi {
  /** 采购退货信息 */
  export interface PurchaseReturn {
    id?: number; // 采购退货编号
    no?: string; // 采购退货号
    status?: number; // 状态
    supplierId?: number; // 供应商编号
    supplierName?: string; // 供应商名称
    accountId?: number; // 结算账户编号
    returnTime?: Date | string; // 退货时间
    projectId?: number; // 项目编号
    contractId?: number; // 合同编号
    warehouseId?: number; // 现场仓编号
    arrivalDate?: string; // 到场日
    truckNo?: string; // 车号
    postingVersion?: number; // 过账版本
    orderId?: number; // 采购订单编号
    orderNo?: string; // 采购订单号
    totalCount?: number; // 合计数量
    totalPrice?: number; // 含税金额合计
    refundPrice?: number; // 已退款金额
    totalProductPrice?: number; // 未税金额合计
    totalTaxPrice?: number; // 税额合计
    discountPercent?: number; // 优惠率，百分比
    discountPrice?: number; // 优惠金额
    otherPrice?: number; // 其它金额
    fileUrl?: string; // 附件地址
    proofImages?: string[]; // 图片附件地址列表
    remark?: string; // 备注
    itemNames?: string; // 材料名称列表
    items?: PurchaseReturnItem[];
  }

  /** 采购退货项 */
  export interface PurchaseReturnItem {
    id?: number;
    seq?: number; // 前端行号
    orderItemId?: number; // 采购订单项编号
    sourcePurchaseInItemId?: number; // 原采购入库行编号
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
}

/** 查询采购退货分页 */
export function getPurchaseReturnPage(params: any) {
  return requestClient.get<PageResult<ErpPurchaseReturnApi.PurchaseReturn>>(
    '/erp/purchase-return/page',
    {
      params,
    },
  );
}

/** 查询采购退货详情 */
export function getPurchaseReturn(id: number) {
  return requestClient.get<ErpPurchaseReturnApi.PurchaseReturn>(
    `/erp/purchase-return/get?id=${id}`,
  );
}

/** 新增采购退货 */
export function createPurchaseReturn(
  data: ErpPurchaseReturnApi.PurchaseReturn,
) {
  return requestClient.post('/erp/purchase-return/create', data);
}

/** 修改采购退货 */
export function updatePurchaseReturn(
  data: ErpPurchaseReturnApi.PurchaseReturn,
) {
  return requestClient.put('/erp/purchase-return/update', data);
}

/** 更新采购退货的状态 */
export function updatePurchaseReturnStatus(id: number, status: number) {
  return requestClient.put('/erp/purchase-return/update-status', null, {
    params: { id, status },
  });
}

/** 删除采购退货 */
export function deletePurchaseReturn(ids: number[]) {
  return requestClient.delete('/erp/purchase-return/delete', {
    params: {
      ids: ids.join(','),
    },
  });
}

/** 导出采购退货 Excel */
export function exportPurchaseReturn(params: any) {
  return requestClient.download('/erp/purchase-return/export-excel', {
    params,
  });
}
