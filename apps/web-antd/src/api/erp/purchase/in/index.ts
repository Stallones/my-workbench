import type { PageParam, PageResult } from '@vben/request';

import { requestClient } from '#/api/request';

export namespace ErpPurchaseInApi {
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
    totalCount?: number; // 合计数量
    totalPrice?: number; // 含税金额合计
    paymentPrice?: number; // 已付款金额
    totalProductPrice?: number; // 未税金额合计
    totalTaxPrice?: number; // 税额合计
    discountPercent?: number; // 优惠率，百分比
    discountPrice?: number; // 优惠金额
    otherPrice?: number; // 其它金额
    fileUrl?: string; // 附件地址
    remark?: string; // 备注
    creator?: string;
    creatorName?: string; // 创建人名称
    createTime?: Date; // 创建时间
    itemNames?: string; // 材料名称列表
    items?: PurchaseInItem[]; // 采购入库明细
  }

  /** 采购入库明细 */
  export interface PurchaseInItem {
    id?: number;
    seq?: number; // 前端行号
    orderItemId?: number; // 采购订单项编号
    warehouseId?: number; // 仓库编号（必须等于表头现场仓）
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
  }
}

/** 查询采购入库分页 */
export function getPurchaseInPage(params: PageParam) {
  return requestClient.get<PageResult<ErpPurchaseInApi.PurchaseIn>>(
    '/erp/purchase-in/page',
    {
      params,
    },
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
export function updatePurchaseInStatus(id: number, status: number) {
  return requestClient.put('/erp/purchase-in/update-status', null, {
    params: {
      id,
      status,
    },
  });
}

/** 删除采购入库 */
export function deletePurchaseIn(ids: number[]) {
  return requestClient.delete('/erp/purchase-in/delete', {
    params: {
      ids: ids.join(','),
    },
  });
}

/** 导出采购入库 Excel */
export function exportPurchaseIn(params: any) {
  return requestClient.download('/erp/purchase-in/export-excel', {
    params,
  });
}
