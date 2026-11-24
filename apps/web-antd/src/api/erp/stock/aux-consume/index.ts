import type { PageParam, PageResult } from '@vben/request';

import { requestClient } from '#/api/request';

export namespace ErpStockAuxConsumeApi {
  /** 乙供辅材核销明细 */
  export interface AuxConsumeItem {
    id?: number;
    consumeId?: number;
    itemSource?: string;
    itemId?: number;
    catalogId?: number;
    boqItemId?: number;
    itemCode?: string;
    itemName?: string;
    spec?: string;
    unit?: string;
    bookCount?: number; // 核销前账面结存
    actualRemainCount?: number; // 实盘余量
    consumeCount?: number; // 核销数量 = 账面 - 实盘
  }

  /** 乙供辅材核销单 */
  export interface AuxConsume {
    id?: number;
    no?: string;
    projectId?: number;
    projectName?: string;
    warehouseId?: number;
    warehouseName?: string;
    bizDate?: string;
    opType?: string; // MARK_EMPTY / PHYSICAL_ADJUST / RESTOCK_CLEAR
    sourcePurchaseInId?: number;
    status?: number; // 20 有效 / 40 已作废
    remark?: string;
    createTime?: string;
    items?: AuxConsumeItem[];
  }

  /** 分页参数 */
  export interface AuxConsumePageParam extends PageParam {
    projectId?: number;
    warehouseId?: number;
    opType?: string;
    status?: number;
    no?: string;
    bizDate?: string[];
  }

  /** 新增核销：逐行按 B 料账面结存 - 实盘余量扣减 */
  export interface AuxConsumeSaveReq {
    projectId: number;
    warehouseId: number;
    bizDate?: string;
    opType: string;
    sourcePurchaseInId?: number;
    remark?: string;
    items: Array<{
      actualRemainCount?: number;
      boqItemId?: number;
      catalogId?: number;
      consumeCount?: number;
    }>;
  }
}

/** 查询辅材核销分页 */
export function getAuxConsumePage(
  params: ErpStockAuxConsumeApi.AuxConsumePageParam,
) {
  return requestClient.get<PageResult<ErpStockAuxConsumeApi.AuxConsume>>(
    '/erp/stock-aux-consume/page',
    { params },
  );
}

/** 查询辅材核销单及明细 */
export function getAuxConsume(id: number) {
  return requestClient.get<ErpStockAuxConsumeApi.AuxConsume>(
    '/erp/stock-aux-consume/get',
    { params: { id } },
  );
}

/** 创建辅材核销（仅 B 料，只扣数量账） */
export function createAuxConsume(
  data: ErpStockAuxConsumeApi.AuxConsumeSaveReq,
) {
  return requestClient.post<number>('/erp/stock-aux-consume/create', data);
}

/** 作废辅材核销（精确回补原批次） */
export function voidAuxConsume(id: number) {
  return requestClient.post<boolean>('/erp/stock-aux-consume/void', null, {
    params: { id },
  });
}
