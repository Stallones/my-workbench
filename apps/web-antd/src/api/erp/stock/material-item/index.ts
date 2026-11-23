import type { PageParam, PageResult } from '@vben/request';

import { requestClient } from '#/api/request';

export namespace ErpStockMaterialItemApi {
  /** 材料清单项（项目物料总目录：合同清单 / 采购辅材 / 合同外甲供） */
  export interface MaterialItem {
    id?: number; // 清单项编号
    projectId: number; // 项目编号
    projectName?: string; // 项目名称（后端回填）
    contractId?: number; // 合同编号，0 表示项目级通用
    contractName?: string; // 合同名称（后端回填）
    itemType?: string; // 清单项类型：WORK / MATERIAL
    materialSource?: string; // 物料来源：CONTRACT / PURCHASE / OWNER_EXTRA
    catalogId?: number; // 采购清单追溯编号
    itemCode: string; // 清单编码
    itemName: string; // 清单名称
    spec?: string; // 规格
    material?: string; // 材质
    unit: string; // 单位
    stockUnit?: string; // 库存单位
    status?: number; // 状态：0 启用，20 停用
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }

  /** 材料清单分页查询参数 */
  export interface MaterialItemPageParam extends PageParam {
    projectId?: number;
    contractId?: number;
    itemType?: string;
    materialSource?: string;
    keyword?: string;
    itemCode?: string;
    itemName?: string;
    status?: number;
  }

  /** 材料清单新增/修改请求（数量、单价、库存单位由后端固定） */
  export interface MaterialItemSaveReq {
    id?: number;
    projectId: number;
    contractId?: number;
    materialSource?: string;
    catalogId?: number;
    itemCode: string;
    itemName: string;
    spec?: string;
    material?: string;
    unit: string;
    status?: number;
    remark?: string;
  }

  /** 库存选品项（沿用 BOQ 精简 VO，WORK 为合同清单叶子项） */
  export interface StockSelectableItem {
    id?: number; // 清单项编号
    no?: string; // 内部单号
    itemCode?: string; // 清单编码
    itemName?: string; // 清单名称
    unit?: string; // 单位
    stockUnit?: string; // 库存单位
    itemType?: string; // 清单项类型：WORK/MATERIAL
    contractId?: number; // 合同编号
    status?: number; // 状态
    remainingQuantity?: number; // 剩余数量
    quantity?: number; // 清单数量
    measuredQuantity?: number; // 累计计量数量
    unitPrice?: number; // 单价
    spec?: string; // 规格
    material?: string; // 材质
    category?: string; // 专业分类
    groupName?: string; // 表内分组
    materialSource?: string; // 物料来源：CONTRACT / PURCHASE / OWNER_EXTRA
    remark?: string; // 备注
    ownerSuppliedInCount?: number; // 累计甲供入库数量
    availableStockCount?: number; // 现场仓可用库存（传入 warehouseId 时返回）
  }

  /** 库存选品查询参数 */
  export interface StockSelectableParams {
    projectId: number; // 项目编号，必填
    contractId?: number; // 合同编号，可选（0 视为不传）
    ownerType: 'A' | 'B'; // 货主类型：A 甲供 / B 乙自购
    includeWork?: boolean; // 是否包含合同清单 WORK 叶子项
    warehouseId?: number; // 现场仓编号（可选，传入时回填可用库存）
  }
}

/** 查询材料清单分页 */
export function getMaterialItemPage(
  params: ErpStockMaterialItemApi.MaterialItemPageParam,
) {
  return requestClient.get<PageResult<ErpStockMaterialItemApi.MaterialItem>>(
    '/erp/material-item/page',
    { params },
  );
}

/** 查询材料清单详情 */
export function getMaterialItem(id: number) {
  return requestClient.get<ErpStockMaterialItemApi.MaterialItem>(
    '/erp/material-item/get',
    { params: { id } },
  );
}

/** 创建材料清单项 */
export function createMaterialItem(
  data: ErpStockMaterialItemApi.MaterialItemSaveReq,
) {
  return requestClient.post<number>('/erp/material-item/create', data);
}

/** 更新材料清单项 */
export function updateMaterialItem(
  data: ErpStockMaterialItemApi.MaterialItemSaveReq,
) {
  return requestClient.put<boolean>('/erp/material-item/update', data);
}

/** 启用/停用材料清单项（合同清单只读，采购辅材仅允许启停） */
export function updateMaterialItemStatus(id: number, status: number) {
  return requestClient.put<boolean>(
    `/erp/material-item/update-status?id=${id}&status=${status}`,
  );
}

/** 删除材料清单项 */
export function deleteMaterialItem(id: number) {
  return requestClient.delete<boolean>(`/erp/material-item/delete?id=${id}`);
}

/**
 * 查询库存选品列表（采购/甲供/消耗统一入口）。
 * A 料默认包含 WORK + MATERIAL；B 料默认仅 MATERIAL，勾选“含合同主材(WORK)”后展开 WORK。
 */
export function getStockSelectableList(
  params: ErpStockMaterialItemApi.StockSelectableParams,
) {
  return requestClient.get<ErpStockMaterialItemApi.StockSelectableItem[]>(
    '/erp/boq-item/stock-selectable-list',
    {
      params: {
        ...params,
        contractId:
          params.contractId && params.contractId > 0
            ? params.contractId
            : undefined,
      },
    },
  );
}
