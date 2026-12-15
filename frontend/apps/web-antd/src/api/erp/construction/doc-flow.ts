import { requestClient } from '#/api/request';

export namespace ErpDocFlowApi {
  export type DocFlowStepState = 'ACTIVE' | 'DONE' | 'PENDING' | 'VOIDED';

  export interface DocFlowRef {
    docType: string;
    docId?: number;
    docNo?: string;
    statusLabel?: string;
    statusColor?: string;
    amount?: number;
    routePath?: string;
  }

  export interface DocFlowStep {
    stageKey: string;
    stageLabel: string;
    docType?: string;
    docId?: number;
    docNo?: string;
    state: DocFlowStepState;
    statusLabel?: string;
    statusColor?: string;
    amountSummary?: string;
    routePath?: string;
    subDocs?: DocFlowRef[];
  }

  export interface DocFlowTraceResp {
    docType?: string;
    docId?: number;
    lineType?: string;
    steps: DocFlowStep[];
  }
}

/** 查询单据上下游流转轨迹 */
export function getDocFlowTrace(docType: string, docId: number) {
  return requestClient.get<ErpDocFlowApi.DocFlowTraceResp>(
    '/erp/construction/finance/doc-flow/trace',
    { params: { docType, docId } },
  );
}
