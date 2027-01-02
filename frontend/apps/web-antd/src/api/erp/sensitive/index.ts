import { requestClient } from '#/api/request';

export type SensitiveBizType =
  | 'ACCOUNT'
  | 'ACCOUNT_TRANSFER'
  | 'PAYROLL_ITEM'
  | 'SUPPLIER'
  | 'WORKER';

export type SensitiveFieldName =
  | 'bankAccount'
  | 'bankAccountNo'
  | 'fromBankAccountNo'
  | 'idCard'
  | 'mobile'
  | 'telephone'
  | 'toBankAccountNo';

export namespace ErpSensitiveApi {
  export interface RevealReq {
    bizId: number;
    bizType: SensitiveBizType;
    field: SensitiveFieldName | string;
  }

  export interface RevealResp {
    value?: null | string;
  }
}

/** 按需查看单条敏感字段明文（后端校验权限并记录审计日志） */
export function revealSensitiveField(data: ErpSensitiveApi.RevealReq) {
  return requestClient.post<ErpSensitiveApi.RevealResp>(
    '/erp/sensitive/reveal',
    data,
  );
}
