import type { PageParam, PageResult } from '@vben/request';

import { requestClient } from '#/api/request';

export namespace ErpConstructionProjectApi {
  /** 项目 */
  export interface Project {
    id?: number; // 项目编号
    no: string; // 项目编号
    name: string; // 项目名称
    status: number; // 项目状态
    managerUserId?: number; // 项目经理用户编号
    managerUserName?: string; // 项目经理名称
    location?: string; // 项目地点
    startDate?: string; // 开工日期
    endDate?: string; // 完工日期
    contractAmount: number; // 合同金额
    defaultStatus?: boolean; // 是否默认项目
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }

  /** 合同（业主/补充/采购/分包） */
  export interface Contract {
    id?: number; // 合同编号
    no: string; // 合同编号
    projectId: number; // 项目编号
    projectName?: string; // 项目名称
    parentContractId?: number; // 父合同编号
    parentContractNo?: string; // 父合同编号
    contractType: string; // 合同类型
    partyType?: string; // 合同对方类型（采购=SUPPLIER，分包=OTHER，业主/补充不传）
    partyId?: number; // 合同对方编号（仅采购合同传供应商）
    partyName?: string; // 合同对方名称
    name: string; // 合同名称
    contractAmount: number; // 合同金额
    pricingMethod: string; // 计价方式
    retentionRate: number; // 质保金比例
    advanceRate?: number; // 预付款比例
    invoiceRequired: boolean; // 是否要求发票
    startDate?: string; // 开始日期
    endDate?: string; // 结束日期
    signDate?: string; // 签订日期
    status: number; // 合同状态
    paymentTerms?: string; // 付款条件
    paymentDays?: number; // 付款账期天数（应收到期日兜底）
    fileUrl?: string; // 合同附件
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }

  /** 项目成员 */
  export interface ProjectMember {
    id?: number; // 成员编号
    projectId: number; // 项目编号
    userId: number; // 用户编号
    userName?: string; // 用户名称
    roleType: string; // 成员角色
    startDate?: string; // 开始日期
    endDate?: string; // 结束日期
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }

  /** 项目现场仓映射 */
  export interface ProjectWarehouse {
    id?: number; // 映射编号
    projectId: number; // 项目编号
    warehouseId: number; // 仓库编号
    warehouseName?: string; // 仓库名称
    isDefault: boolean; // 是否默认仓库
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }

  /** 项目与 ERP 单据关联 */
  export interface ProjectDoc {
    id?: number; // 关联编号
    projectId: number; // 项目编号
    bizType: string; // ERP 单据类型
    bizId: number; // ERP 单据编号
    bizNo?: string; // ERP 单据号
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }
}

/** 查询项目分页 */
export function getProjectPage(params: PageParam) {
  return requestClient.get<PageResult<ErpConstructionProjectApi.Project>>(
    '/erp/project/page',
    { params },
  );
}

/** 查询项目精简列表 */
export function getProjectSimpleList() {
  return requestClient.get<ErpConstructionProjectApi.Project[]>(
    '/erp/project/simple-list',
  );
}

/** 查询项目详情 */
export function getProject(id: number) {
  return requestClient.get<ErpConstructionProjectApi.Project>(
    `/erp/project/get?id=${id}`,
  );
}

/** 新增项目 */
export function createProject(data: ErpConstructionProjectApi.Project) {
  return requestClient.post('/erp/project/create', data);
}

/** 修改项目 */
export function updateProject(data: ErpConstructionProjectApi.Project) {
  return requestClient.put('/erp/project/update', data);
}

/** 更新项目是否默认 */
export function updateProjectDefaultStatus(id: number, defaultStatus: boolean) {
  return requestClient.put('/erp/project/update-default-status', undefined, {
    params: { id, defaultStatus },
  });
}

/** 删除项目 */
export function deleteProject(id: number) {
  return requestClient.delete(`/erp/project/delete?id=${id}`);
}

/** 导出项目 Excel */
export function exportProject(params: any) {
  return requestClient.download('/erp/project/export-excel', { params });
}

/** 查询合同分页 */
export function getContractPage(params: PageParam) {
  return requestClient.get<PageResult<ErpConstructionProjectApi.Contract>>(
    '/erp/contract/page',
    { params },
  );
}

/** 按项目查询合同列表 */
export function getContractListByProjectId(projectId: number) {
  return requestClient.get<ErpConstructionProjectApi.Contract[]>(
    '/erp/contract/list-by-project-id',
    { params: { projectId } },
  );
}

/** 查询合同精简列表 */
export function getContractSimpleList(projectId?: number) {
  return requestClient.get<ErpConstructionProjectApi.Contract[]>(
    '/erp/contract/simple-list',
    { params: { projectId } },
  );
}

/** 查询合同详情 */
export function getContract(id: number) {
  return requestClient.get<ErpConstructionProjectApi.Contract>(
    `/erp/contract/get?id=${id}`,
  );
}

/** 查询合同附件预览页数 */
export function getContractPreviewMeta(id: number) {
  return requestClient.get<number>('/erp/contract/preview-meta', {
    params: { id },
  });
}

/** 查询合同附件指定页 PNG */
export function getContractPreviewPage(id: number, page: number) {
  return requestClient.download('/erp/contract/preview-page', {
    params: { id, page },
  });
}

/** 新增合同 */
export function createContract(data: ErpConstructionProjectApi.Contract) {
  return requestClient.post('/erp/contract/create', data);
}

/** 修改合同 */
export function updateContract(data: ErpConstructionProjectApi.Contract) {
  return requestClient.put('/erp/contract/update', data);
}

/** 删除合同 */
export function deleteContract(id: number) {
  return requestClient.delete(`/erp/contract/delete?id=${id}`);
}

/** 查询项目成员分页 */
export function getProjectMemberPage(params: PageParam) {
  return requestClient.get<PageResult<ErpConstructionProjectApi.ProjectMember>>(
    '/erp/project-member/page',
    { params },
  );
}

/** 查询项目成员详情 */
export function getProjectMember(id: number) {
  return requestClient.get<ErpConstructionProjectApi.ProjectMember>(
    `/erp/project-member/get?id=${id}`,
  );
}

/** 新增项目成员 */
export function createProjectMember(
  data: ErpConstructionProjectApi.ProjectMember,
) {
  return requestClient.post('/erp/project-member/create', data);
}

/** 修改项目成员 */
export function updateProjectMember(
  data: ErpConstructionProjectApi.ProjectMember,
) {
  return requestClient.put('/erp/project-member/update', data);
}

/** 删除项目成员 */
export function deleteProjectMember(id: number) {
  return requestClient.delete(`/erp/project-member/delete?id=${id}`);
}

/** 查询项目仓映射分页 */
export function getProjectWarehousePage(params: PageParam) {
  return requestClient.get<
    PageResult<ErpConstructionProjectApi.ProjectWarehouse>
  >('/erp/project-warehouse/page', { params });
}

/** 查询项目下的现场仓列表 */
export function getProjectWarehouseListByProjectId(projectId: number) {
  return requestClient.get<ErpConstructionProjectApi.ProjectWarehouse[]>(
    '/erp/project-warehouse/list',
    { params: { projectId } },
  );
}

/** 查询项目仓映射详情 */
export function getProjectWarehouse(id: number) {
  return requestClient.get<ErpConstructionProjectApi.ProjectWarehouse>(
    `/erp/project-warehouse/get?id=${id}`,
  );
}

/** 新增项目仓映射 */
export function createProjectWarehouse(
  data: ErpConstructionProjectApi.ProjectWarehouse,
) {
  return requestClient.post('/erp/project-warehouse/create', data);
}

/** 修改项目仓映射 */
export function updateProjectWarehouse(
  data: ErpConstructionProjectApi.ProjectWarehouse,
) {
  return requestClient.put('/erp/project-warehouse/update', data);
}

/** 删除项目仓映射 */
export function deleteProjectWarehouse(id: number) {
  return requestClient.delete(`/erp/project-warehouse/delete?id=${id}`);
}

/** 查询项目 ERP 单据关联分页 */
export function getProjectDocPage(params: PageParam) {
  return requestClient.get<PageResult<ErpConstructionProjectApi.ProjectDoc>>(
    '/erp/project-doc/page',
    { params },
  );
}

/** 查询项目 ERP 单据关联详情 */
export function getProjectDoc(id: number) {
  return requestClient.get<ErpConstructionProjectApi.ProjectDoc>(
    `/erp/project-doc/get?id=${id}`,
  );
}

/** 新增项目 ERP 单据关联 */
export function createProjectDoc(data: ErpConstructionProjectApi.ProjectDoc) {
  return requestClient.post('/erp/project-doc/create', data);
}

/** 修改项目 ERP 单据关联 */
export function updateProjectDoc(data: ErpConstructionProjectApi.ProjectDoc) {
  return requestClient.put('/erp/project-doc/update', data);
}

/** 删除项目 ERP 单据关联 */
export function deleteProjectDoc(id: number) {
  return requestClient.delete(`/erp/project-doc/delete?id=${id}`);
}
