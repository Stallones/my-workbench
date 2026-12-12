import type { PageParam, PageResult } from '@vben/request';

import { requestClient } from '#/api/request';

export namespace ErpOwnerSuppliedInApi {
  /** 甲供入库可选计价清单项 */
  export interface SelectablePricingItem {
    pricingItemId: number;
    boqItemId?: number;
    projectId?: number;
    contractId?: number;
    scopeType?: string; // CONTRACT_IN / CONTRACT_OUT
    category?: string;
    code?: string;
    name?: string;
    material?: string;
    materialGrade?: string;
    connMethod?: string;
    dn?: string;
    spec?: string;
    unit?: string;
    pricingQuantity?: number;
    approvedInCount?: number;
    description?: string;
    remark?: string;
  }

  /** 甲供入库明细 */
  export interface OwnerSuppliedInItem {
    id?: number;
    pricingItemId?: number;
    boqItemId?: number;
    scopeType?: string;
    itemCode?: string;
    itemName?: string;
    unit?: string;
    spec?: string;
    material?: string; // 材质
    materialGrade?: string; // 牌号
    connMethod?: string; // 连接方式
    dn?: string;
    description?: string;
    groupName?: string; // 表内分组
    category?: string;
    count: number;
    positionNo?: string;
    qualityCertStatus?: string;
    strikethrough?: boolean;
    changeNote?: string;
    remark?: string;
  }

  /** 甲供入库单 */
  export interface OwnerSuppliedIn {
    id?: number;
    no?: string;
    status?: number; // 10 草稿 / 20 已审核
    projectId?: number;
    contractId?: number;
    warehouseId?: number;
    customerId?: number;
    customerName?: string;
    inTime?: string;
    arrivalDate?: string;
    truckNo?: string;
    totalCount?: number;
    postingVersion?: number;
    remark?: string;
    fileUrl?: string;
    createTime?: string;
    items?: OwnerSuppliedInItem[];
  }

  /** 甲供入库分页参数 */
  export interface OwnerSuppliedInPageParam extends PageParam {
    no?: string;
    projectId?: number;
    warehouseId?: number;
    customerId?: number;
    inTime?: string[];
    status?: number;
    remark?: string;
    creator?: string;
  }

  /** 甲供入库新增/修改请求 */
  export interface OwnerSuppliedInSaveReq {
    id?: number;
    projectId: number;
    contractId?: number;
    warehouseId: number;
    customerId?: number;
    inTime: string;
    arrivalDate?: string;
    truckNo?: string;
    fileUrl?: string;
    remark?: string;
    items: Array<{
      changeNote?: string;
      count: number;
      id?: number;
      positionNo?: string;
      pricingItemId: number;
      qualityCertStatus?: string;
      remark?: string;
      strikethrough?: boolean;
    }>;
  }
}

/** 查询甲供入库可选计价清单 */
export function getSelectablePricingList(params: {
  category?: string;
  contractId?: number;
  keyword?: string;
  projectId: number;
  scopeType?: string;
}) {
  return requestClient.get<ErpOwnerSuppliedInApi.SelectablePricingItem[]>(
    '/erp/owner-supplied-in/selectable-list',
    { params },
  );
}

/** 查询甲供入库分页 */
export function getOwnerSuppliedInPage(
  params: ErpOwnerSuppliedInApi.OwnerSuppliedInPageParam,
) {
  return requestClient.get<PageResult<ErpOwnerSuppliedInApi.OwnerSuppliedIn>>(
    '/erp/owner-supplied-in/page',
    { params },
  );
}

/** 查询甲供入库详情 */
export function getOwnerSuppliedIn(id: number) {
  return requestClient.get<ErpOwnerSuppliedInApi.OwnerSuppliedIn>(
    '/erp/owner-supplied-in/get',
    { params: { id } },
  );
}

/** 创建甲供入库单 */
export function createOwnerSuppliedIn(
  data: ErpOwnerSuppliedInApi.OwnerSuppliedInSaveReq,
) {
  return requestClient.post<number>('/erp/owner-supplied-in/create', data);
}

/** 更新甲供入库单（仅草稿） */
export function updateOwnerSuppliedIn(
  data: ErpOwnerSuppliedInApi.OwnerSuppliedInSaveReq,
) {
  return requestClient.put<boolean>('/erp/owner-supplied-in/update', data);
}

/** 审核/反审核甲供入库单 */
export function updateOwnerSuppliedInStatus(id: number, status: number) {
  return requestClient.put<boolean>(
    '/erp/owner-supplied-in/update-status',
    null,
    {
      params: { id, status },
    },
  );
}

/** 删除甲供入库单（仅草稿） */
export function deleteOwnerSuppliedIn(ids: number[]) {
  return requestClient.delete<boolean>('/erp/owner-supplied-in/delete', {
    params: { ids: ids.join(',') },
  });
}
