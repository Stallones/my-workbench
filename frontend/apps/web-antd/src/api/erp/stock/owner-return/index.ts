import type { PageParam, PageResult } from '@vben/request';

import { requestClient } from '#/api/request';

export namespace ErpOwnerReturnApi {
  /** 甲供退回明细 */
  export interface OwnerReturnItem {
    id?: number;
    pricingItemId?: number;
    boqItemId?: number;
    scopeType?: string;
    itemCode?: string;
    itemName?: string;
    spec?: string; // 规格型号
    material?: string; // 材质
    materialGrade?: string; // 牌号
    connMethod?: string; // 连接方式
    dn?: string;
    description?: string;
    category?: string; // 专业分类
    groupName?: string; // 表内分组
    unit?: string;
    ownerType?: string; // 固定 A
    batchItemId?: number;
    count: number;
    remark?: string;
  }

  /** 甲供退回单 */
  export interface OwnerReturn {
    id?: number;
    no?: string;
    status?: number; // 10 草稿 / 20 已审核
    projectId?: number;
    contractId?: number;
    warehouseId?: number;
    customerId?: number;
    customerName?: string;
    outTime?: string;
    totalCount?: number;
    postingVersion?: number;
    remark?: string;
    fileUrl?: string;
    createTime?: string;
    items?: OwnerReturnItem[];
  }

  /** 甲供退回分页参数 */
  export interface OwnerReturnPageParam extends PageParam {
    no?: string;
    projectId?: number;
    warehouseId?: number;
    customerId?: number;
    outTime?: string[];
    status?: number;
    remark?: string;
    creator?: string;
  }

  /** 甲供退回新增/修改请求 */
  export interface OwnerReturnSaveReq {
    id?: number;
    projectId: number;
    contractId?: number;
    warehouseId: number;
    customerId?: number;
    outTime: string;
    fileUrl?: string;
    remark?: string;
    items: Array<{
      batchItemId?: number;
      boqItemId?: number;
      count: number;
      id?: number;
      pricingItemId: number;
      remark?: string;
    }>;
  }
}

/** 查询甲供退回分页 */
export function getOwnerReturnPage(
  params: ErpOwnerReturnApi.OwnerReturnPageParam,
) {
  return requestClient.get<PageResult<ErpOwnerReturnApi.OwnerReturn>>(
    '/erp/owner-return/page',
    { params },
  );
}

/** 查询甲供退回详情 */
export function getOwnerReturn(id: number) {
  return requestClient.get<ErpOwnerReturnApi.OwnerReturn>(
    '/erp/owner-return/get',
    { params: { id } },
  );
}

/** 创建甲供退回单 */
export function createOwnerReturn(data: ErpOwnerReturnApi.OwnerReturnSaveReq) {
  return requestClient.post<number>('/erp/owner-return/create', data);
}

/** 更新甲供退回单（仅草稿） */
export function updateOwnerReturn(data: ErpOwnerReturnApi.OwnerReturnSaveReq) {
  return requestClient.put<boolean>('/erp/owner-return/update', data);
}

/** 审核/反审核甲供退回单 */
export function updateOwnerReturnStatus(id: number, status: number) {
  return requestClient.put<boolean>('/erp/owner-return/update-status', null, {
    params: { id, status },
  });
}

/** 删除甲供退回单（仅草稿） */
export function deleteOwnerReturn(ids: number[]) {
  return requestClient.delete<boolean>('/erp/owner-return/delete', {
    params: { ids: ids.join(',') },
  });
}
