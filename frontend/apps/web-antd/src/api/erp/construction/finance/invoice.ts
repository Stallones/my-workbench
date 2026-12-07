import type { PageParam, PageResult } from '@vben/request';

import { requestClient } from '#/api/request';

export namespace ErpConstructionFinanceInvoiceApi {
  /** 发票台账 */
  export interface Invoice {
    id?: number; // 发票台账编号
    no?: string; // 内部编号 FP + yyyyMMdd + 6位
    projectId?: number; // 项目编号
    projectName?: string; // 项目名称
    contractId?: number; // 合同编号
    contractName?: string; // 合同名称
    direction?: string; // 发票方向：QUAL_TO_OWNER/SELF_TO_QUAL/SUPPLIER_IN
    receiverType?: string; // 受票方：OWNER/QUAL_COMPANY/SELF
    issuerName?: string; // 开票方名称
    receiverName?: string; // 受票方抬头名称
    invoiceType?: string; // 发票类型：NORMAL 普票 / SPECIAL 专票
    invoiceNo?: string; // 发票号码
    invoiceDate?: string; // 开票日期
    periodYm?: string; // 归属月份 YYYY-MM
    amountTaxIncl?: number; // 含税金额
    taxPercent?: number; // 税率（%）
    amountTaxExcl?: number; // 不含税金额
    taxAmount?: number; // 票面税额
    selfTaxPaid?: number; // 个体实缴税额
    includeInCost?: boolean; // 是否计入项目成本 TAX
    sourceBizType?: string; // 来源业务类型
    sourceBizId?: number; // 来源业务编号
    sourceBizNo?: string; // 来源业务单号
    fileUrl?: string; // 发票附件地址
    status?: number; // 状态：20 已生效，40 已作废
    remark?: string; // 备注
    createTime?: string; // 创建时间
    purchaseInSynced?: boolean; // 是否采购入库同步生成（金额/票号只读）
  }

  /** 发票台账分页查询参数 */
  export interface InvoicePageParam extends PageParam {
    no?: string;
    projectId?: number;
    contractId?: number;
    direction?: string;
    receiverType?: string;
    invoiceType?: string;
    invoiceNo?: string;
    status?: number;
    periodYm?: string;
    invoiceDate?: string[];
  }

  /** 发票台账新增/修改请求 */
  export interface InvoiceSaveReq {
    id?: number;
    projectId: number;
    contractId?: number;
    direction: string;
    receiverType?: string;
    issuerName?: string;
    receiverName?: string;
    invoiceType: string;
    invoiceNo?: string;
    invoiceDate: string;
    periodYm?: string;
    amountTaxIncl: number;
    taxPercent?: number;
    amountTaxExcl?: number;
    taxAmount?: number;
    selfTaxPaid?: number;
    includeInCost?: boolean;
    fileUrl?: string;
    remark?: string;
  }

  /** 发票抬头归属修改请求 */
  export interface InvoiceReceiverTypeReq {
    id: number;
    receiverType: string;
  }

  /** 项目开票与税费汇总查询参数 */
  export interface InvoiceProjectSummaryReq {
    projectId?: number;
    periodYm?: string;
  }

  /** 项目开票与税费汇总 */
  export interface InvoiceProjectSummary {
    projectId?: number; // 项目编号
    projectName?: string; // 项目名称
    periodYm?: string; // 统计月份；空表示累计
    approvedOutputAmount?: number; // 项目累计审定产值
    qualToOwnerAmount?: number; // 资质开给甲方含税开票合计
    unbilledOwnerAmount?: number; // 未给甲方开票额
    qualToOwnerTaxAmount?: number; // 资质开给甲方销项税额
    selfToQualAmount?: number; // 个体开给资质发票合计
    supplierToQualAmount?: number; // 供应商开给资质公司发票合计
    supplierToSelfAmount?: number; // 供应商开给我方个体发票合计
    supplierSpecialTaxAmount?: number; // 供应商专票进项税
    qualInvoiceGapAmount?: number; // 尚缺资质公司票额（>0 标红警示）
    selfTaxPaidAmount?: number; // 个体开票实缴税合计
    qualTaxDeductAmount?: number; // 收款单资质扣税合计
    qualMgmtFeeAmount?: number; // 收款单资质管理费合计
    otherTaxCostAmount?: number; // 其他税金成本合计
    totalTaxCostAmount?: number; // 项目税金成本合计
  }
}

/** 查询发票台账分页 */
export function getInvoicePage(
  params: ErpConstructionFinanceInvoiceApi.InvoicePageParam,
) {
  return requestClient.get<
    PageResult<ErpConstructionFinanceInvoiceApi.Invoice>
  >('/erp/fin-invoice/page', { params });
}

/** 查询发票台账详情 */
export function getInvoice(id: number) {
  return requestClient.get<ErpConstructionFinanceInvoiceApi.Invoice>(
    '/erp/fin-invoice/get',
    { params: { id } },
  );
}

/** 新增发票台账 */
export function createInvoice(
  data: ErpConstructionFinanceInvoiceApi.InvoiceSaveReq,
) {
  return requestClient.post<number>('/erp/fin-invoice/create', data);
}

/** 修改发票台账 */
export function updateInvoice(
  data: ErpConstructionFinanceInvoiceApi.InvoiceSaveReq,
) {
  return requestClient.put('/erp/fin-invoice/update', data);
}

/** 删除发票台账 */
export function deleteInvoice(id: number) {
  return requestClient.delete('/erp/fin-invoice/delete', { params: { id } });
}

/** 作废发票台账 */
export function voidInvoice(id: number) {
  return requestClient.post('/erp/fin-invoice/void', null, { params: { id } });
}

/** 修改发票抬头归属（采购入库同步票仅允许改抬头） */
export function updateInvoiceReceiverType(
  data: ErpConstructionFinanceInvoiceApi.InvoiceReceiverTypeReq,
) {
  return requestClient.put('/erp/fin-invoice/update-receiver-type', data);
}

/** 查询项目开票与税费汇总 */
export function getInvoiceProjectSummary(
  params?: ErpConstructionFinanceInvoiceApi.InvoiceProjectSummaryReq,
) {
  return requestClient.get<
    ErpConstructionFinanceInvoiceApi.InvoiceProjectSummary[]
  >('/erp/fin-invoice/project-summary', { params });
}
