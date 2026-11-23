import type { PageParam, PageResult } from '@vben/request';

import { requestClient } from '#/api/request';

export namespace ErpAccountApi {
  /** 结算账户信息 */
  export interface Account {
    id?: number; // 结算账户编号
    no: string; // 账户编码
    remark: string; // 备注
    status: number; // 开启状态
    sort: number; // 排序
    defaultStatus: boolean; // 是否默认
    name: string; // 账户名称
    accountType?: 'PRIVATE' | 'PUBLIC'; // 账户类型：PUBLIC 银行公户 / PRIVATE 私户
    holderName?: string; // 持有人姓名（私户）
  }

  /** 结算账户分页查询参数 */
  export interface AccountPageParam extends PageParam {
    no?: string;
    name?: string;
    remark?: string;
    accountType?: 'PRIVATE' | 'PUBLIC';
  }

  /** 账户余额（资金台账实时计算） */
  export interface AccountBalance {
    accountId: number; // 账户编号
    accountName?: string; // 账户名称
    openingDate?: string; // 期初日期
    openingBalance: number; // 期初余额
    incomeAmount: number; // 累计流入
    expenseAmount: number; // 累计流出
    balance: number; // 当前余额
    accountType?: 'PRIVATE' | 'PUBLIC'; // 账户类型
    holderName?: string; // 持有人姓名（私户）
  }

  /** 账户转账 */
  export interface AccountTransfer {
    id?: number; // 转账编号
    no?: string; // 转账单号
    fromAccountId: number; // 转出账户编号
    fromAccountName?: string; // 转出账户名称
    toAccountId: number; // 转入账户编号
    toAccountName?: string; // 转入账户名称
    transferDate: string; // 转账日期
    amount: number; // 转账金额
    status?: number; // 状态：10 已生效，40 已作废
    remark?: string; // 备注
    createTime?: string; // 创建时间
  }

  /** 账户转账分页查询参数 */
  export interface AccountTransferPageParam extends PageParam {
    no?: string;
    fromAccountId?: number;
    toAccountId?: number;
    status?: number;
    transferDate?: string[];
  }

  /** 账户转账新增请求 */
  export interface AccountTransferSaveReq {
    fromAccountId: number;
    toAccountId: number;
    transferDate: string;
    amount: number;
    remark?: string;
  }
}

/** 查询结算账户分页 */
export function getAccountPage(params: ErpAccountApi.AccountPageParam) {
  return requestClient.get<PageResult<ErpAccountApi.Account>>(
    '/erp/account/page',
    { params },
  );
}

/** 查询结算账户精简列表 */
export function getAccountSimpleList() {
  return requestClient.get<ErpAccountApi.Account[]>('/erp/account/simple-list');
}

/** 查询结算账户详情 */
export function getAccount(id: number) {
  return requestClient.get<ErpAccountApi.Account>(`/erp/account/get?id=${id}`);
}

/** 新增结算账户 */
export function createAccount(data: ErpAccountApi.Account) {
  return requestClient.post('/erp/account/create', data);
}

/** 修改结算账户 */
export function updateAccount(data: ErpAccountApi.Account) {
  return requestClient.put('/erp/account/update', data);
}

/** 修改结算账户默认状态 */
export function updateAccountDefaultStatus(id: number, defaultStatus: boolean) {
  return requestClient.put('/erp/account/update-default-status', null, {
    params: { id, defaultStatus },
  });
}

/** 删除结算账户 */
export function deleteAccount(id: number) {
  return requestClient.delete(`/erp/account/delete?id=${id}`);
}

/** 导出结算账户 Excel */
export function exportAccount(params: any) {
  return requestClient.download('/erp/account/export-excel', { params });
}

// ==================== 账户余额 ====================

/** 查询账户余额列表 */
export function getAccountBalanceList(accountId?: number) {
  return requestClient.get<ErpAccountApi.AccountBalance[]>(
    '/erp/fund-ledger/account-balances',
    { params: accountId ? { accountId } : undefined },
  );
}

// ==================== 账户转账 ====================

/** 查询账户转账分页 */
export function getAccountTransferPage(
  params: ErpAccountApi.AccountTransferPageParam,
) {
  return requestClient.get<PageResult<ErpAccountApi.AccountTransfer>>(
    '/erp/account-transfer/page',
    { params },
  );
}

/** 新增账户转账 */
export function createAccountTransfer(
  data: ErpAccountApi.AccountTransferSaveReq,
) {
  return requestClient.post('/erp/account-transfer/create', data);
}

/** 作废账户转账 */
export function voidAccountTransfer(id: number) {
  return requestClient.post(`/erp/account-transfer/void?id=${id}`);
}
