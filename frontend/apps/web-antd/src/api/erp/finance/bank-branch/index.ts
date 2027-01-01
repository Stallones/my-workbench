import { requestClient } from '#/api/request';

export namespace ErpBankBranchApi {
  /** 银行省市级联 */
  export interface BankRegion {
    province: string;
    cities: string[];
  }

  /** 银行支行/联行号记录 */
  export interface BankBranch {
    cnapsCode: string;
    bankName: string;
    province: string;
    city: string;
    branchName: string;
  }

  /** 支行查询参数 */
  export interface BranchQueryParams {
    bankName?: string;
    province?: string;
    city?: string;
    keyword?: string;
    limit?: number;
  }
}

/** 获得总行名称列表 */
export function getBankNameList() {
  return requestClient.get<string[]>('/erp/bank-branch/banks');
}

/** 获得有有效支行的省市级联列表 */
export function getBankRegionList(bankName?: string) {
  return requestClient.get<ErpBankBranchApi.BankRegion[]>(
    '/erp/bank-branch/regions',
    { params: bankName ? { bankName } : undefined },
  );
}

/** 按总行、省市、支行关键词/联行号查询支行列表 */
export function searchBankBranchList(params: ErpBankBranchApi.BranchQueryParams) {
  return requestClient.get<ErpBankBranchApi.BankBranch[]>(
    '/erp/bank-branch/branches',
    { params },
  );
}
