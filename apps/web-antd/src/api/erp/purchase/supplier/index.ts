import type { PageParam, PageResult } from '@vben/request';

import { requestClient } from '#/api/request';

export namespace ErpSupplierApi {
  /** 供应商类型：材料商 / 机械租赁商 / 综合 */
  export type SupplierType = 'BOTH' | 'MACHINE' | 'MATERIAL';

  /** 供应商信息 */
  export interface Supplier {
    id?: number; // 供应商编号
    name: string; // 供应商名称
    supplierType?: SupplierType; // 供应商类型
    contact: string; // 联系人
    mobile: string; // 手机号码
    telephone: string; // 联系电话
    email: string; // 电子邮箱
    fax: string; // 传真
    remark: string; // 备注
    status: number; // 开启状态
    sort: number; // 排序
    taxNo: string; // 纳税人识别号
    taxPercent: number; // 税率
    bankName: string; // 开户行
    bankAccount: string; // 开户账号
    bankAddress: string; // 开户地址
  }

  /** 供应商快捷建档请求 */
  export interface SupplierQuickCreateReq {
    name: string; // 供应商名称
    supplierType?: SupplierType; // 供应商类型
    contact?: string; // 联系人
    mobile?: string; // 手机号码
    taxPercent?: number; // 税率
  }
}

/** 查询供应商分页 */
export function getSupplierPage(params: PageParam) {
  return requestClient.get<PageResult<ErpSupplierApi.Supplier>>(
    '/erp/supplier/page',
    { params },
  );
}

/** 获得供应商精简列表（可按供应商类型过滤） */
export function getSupplierSimpleList(
  supplierType?: ErpSupplierApi.SupplierType,
) {
  return requestClient.get<ErpSupplierApi.Supplier[]>(
    '/erp/supplier/simple-list',
    { params: supplierType ? { supplierType } : undefined },
  );
}

/** 查询供应商详情 */
export function getSupplier(id: number) {
  return requestClient.get<ErpSupplierApi.Supplier>(
    `/erp/supplier/get?id=${id}`,
  );
}

/** 新增供应商 */
export function createSupplier(data: ErpSupplierApi.Supplier) {
  return requestClient.post('/erp/supplier/create', data);
}

/** 供应商快捷建档：名称必填，同名直接复用已有供应商 */
export function quickCreateSupplier(
  data: ErpSupplierApi.SupplierQuickCreateReq,
) {
  return requestClient.post<number>('/erp/supplier/quick-create', data);
}

/** 修改供应商 */
export function updateSupplier(data: ErpSupplierApi.Supplier) {
  return requestClient.put('/erp/supplier/update', data);
}

/** 删除供应商 */
export function deleteSupplier(id: number) {
  return requestClient.delete(`/erp/supplier/delete?id=${id}`);
}

/** 导出供应商 Excel */
export function exportSupplier(params: any) {
  return requestClient.download('/erp/supplier/export-excel', { params });
}
