import type { PageParam, PageResult } from '@vben/request';

import { requestClient } from '#/api/request';

export namespace ErpAiApi {
  /** AI 模型供应商（仅保留 OpenAI 兼容与 DeepSeek） */
  export type ModelProvider = 'DEEPSEEK' | 'OPENAI_COMPAT';

  /** 思考强度 */
  export type ReasoningEffort = 'HIGH' | 'LOW' | 'MEDIUM' | 'NONE';

  /** AI 模型用途 */
  export type ModelPurpose =
    | 'EMBEDDING'
    | 'GENERAL'
    | 'TEXT_EXTRACT'
    | 'VISION_OCR';

  /** 最近连通测试状态 */
  export type ModelTestStatus = 'FAILED' | 'SUCCESS' | 'UNTESTED';

  /** AI 模型配置分页查询参数 */
  export interface ModelConfigPageParam extends PageParam {
    name?: string;
    provider?: ModelProvider;
    purpose?: ModelPurpose;
    status?: number;
  }

  /** AI 模型配置响应 */
  export interface ModelConfig {
    id?: number;
    name: string;
    provider: ModelProvider;
    purpose: ModelPurpose;
    baseUrl: string;
    apiKeyMasked?: string;
    modelId: string;
    contextWindow?: number;
    reasoningEffort?: ReasoningEffort;
    temperature?: number;
    timeoutSeconds?: number;
    maxRetries?: number;
    isDefault?: boolean;
    status?: number;
    lastTestStatus?: ModelTestStatus;
    lastTestTime?: string;
    lastTestMessage?: string;
    remark?: string;
    createTime?: string;
    updateTime?: string;
  }

  /** AI 模型配置新增/修改请求 */
  export interface ModelConfigSaveReq {
    id?: number;
    name: string;
    provider: ModelProvider;
    purpose?: ModelPurpose;
    baseUrl: string;
    apiKey?: string;
    modelId: string;
    contextWindow?: number;
    reasoningEffort?: ReasoningEffort;
    temperature?: number;
    timeoutSeconds?: number;
    maxRetries?: number;
    isDefault?: boolean;
    status?: number;
    remark?: string;
  }

  /** 远程 /models 拉取到的单个模型及规格推断 */
  export interface RemoteModelOption {
    modelId: string;
    ownedBy?: string;
    contextWindow: number;
    supportsThinking: boolean;
    recommendedReasoningEffort: ReasoningEffort;
    metadataSource: 'INFERRED' | 'REMOTE';
  }

  /** 从 Base URL 拉取可用模型响应 */
  export interface ModelFetchResult {
    resolvedModelsUrl: string;
    total: number;
    models: RemoteModelOption[];
  }

  /** AI 模型连通性测试结果 */
  export interface ModelConfigTestResult {
    success: boolean;
    status: ModelTestStatus;
    message?: string;
    latencyMs?: number;
    testTime?: string;
  }

  /** 项目记忆作用域信息 */
  export interface MemoryScope {
    scope: string;
    label: string;
    projectId?: number;
    projectNo?: string;
    exists: boolean;
    itemCount: number;
    lastModifiedTime?: string;
  }

  /** 项目记忆结构化表格行（第 1~3 节） */
  export interface MemoryTableRow {
    key: string;
    type: string;
    targetId: string;
    standardName: string;
    remark: string;
    updateDate: string;
  }

  /** 项目记忆内容 */
  export interface MemoryContent {
    scope: string;
    title: string;
    lastUpdated: string;
    updatedBy: string;
    exists: boolean;
    rawContent: string;
    section1Rows: MemoryTableRow[];
    section2Rows: MemoryTableRow[];
    section3Rows: MemoryTableRow[];
    section4Rules: string[];
  }

  /** 保存项目记忆 Markdown 请求 */
  export interface MemorySaveReq {
    scope: string;
    rawContent: string;
  }

  /** 项目记忆历史快照条目 */
  export interface MemoryHistoryItem {
    fileName: string;
    sizeBytes: number;
    createTime?: string;
  }

  /** 回滚项目记忆快照请求 */
  export interface MemoryRollbackReq {
    scope: string;
    file: string;
  }

  /** MCP 审计日志分页查询参数 */
  export interface McpLogPageParam extends PageParam {
    createTime?: string[];
    projectId?: number;
    module?: string;
    toolName?: string;
    status?: string;
    onlyNonSuccess?: boolean;
    keyword?: string;
  }

  /** MCP 审计日志 */
  export interface McpLog {
    id: number;
    traceId: string;
    idempotencyKey?: string;
    clientIp?: string;
    toolName: string;
    module: string;
    actionType: string;
    projectId?: number;
    bizType?: string;
    bizId?: number;
    bizNo?: string;
    requestArgs?: Record<string, any>;
    responseSummary?: string;
    responseData?: any;
    warnings?: string[];
    mediaFileIds?: number[];
    mediaUrls?: string[];
    status: string;
    errorCode?: number;
    errorMessage?: string;
    durationMs?: number;
    creator?: string;
    createTime?: string;
    currentBizStatus?: number;
    currentBizStatusLabel?: string;
    currentBizStatusColor?: string;
  }

  /** MCP 审计日志今日统计 */
  export interface McpLogStats {
    todayTotalCount: number;
    todaySuccessWriteCount: number;
    todayMemoryUpdateCount: number;
    todayAbnormalCount: number;
  }

  /** AI 识图自动填表：报销单抽取结果 */
  export interface VisionReimburseExtractResult {
    fileUrl: string;
    modelName: string;
    expenseDate?: string;
    amount?: number;
    expenseCategory?: string;
    summary?: string;
    merchantName?: string;
    paymentChannel?: string;
    remark?: string;
    warnings?: string[];
  }

  /** AI 识图自动填表：采购单明细行 */
  export interface VisionPurchaseExtractItem {
    itemName?: string;
    spec?: string;
    unit?: string;
    count?: number;
    purchasePrice?: number;
    taxPercent?: number;
    lineTotal?: number;
    remark?: string;
  }

  /** AI 识图自动填表：采购订单抽取结果 */
  export interface VisionPurchaseExtractResult {
    fileUrl: string;
    modelName: string;
    supplierName?: string;
    matchedSupplierId?: number;
    matchedSupplierName?: string;
    orderDate?: string;
    truckNo?: string;
    invoiceType?: 'NONE' | 'NORMAL' | 'SPECIAL';
    declaredTotal?: number;
    computedTotal?: number;
    remark?: string;
    items?: VisionPurchaseExtractItem[];
    warnings?: string[];
  }

  /** AI 链路测试台：数字快捷指令 */
  export interface PlaygroundMenuCommand {
    code: string;
    label: string;
    description: string;
    sampleInput: string;
  }

  /** AI 链路测试台：固定图片触发剧本 */
  export interface PlaygroundImageFlow {
    fileName: string;
    label: string;
    description: string;
  }

  /** AI 链路测试台：默认菜单与活跃模型信息 */
  export interface PlaygroundMenuInfo {
    activeModelName?: string;
    activeProvider?: ModelProvider;
    modelReady: boolean;
    commands: PlaygroundMenuCommand[];
    imageFlows: PlaygroundImageFlow[];
    registeredTools: string[];
  }

  /** AI 链路测试台：上传图片回传元数据 */
  export interface PlaygroundUploadedMedia {
    fileName: string;
    localPath: string;
    fileUrl: string;
  }

  /** AI 链路测试台：工具调用轨迹 */
  export interface PlaygroundToolTrace {
    toolName: string;
    argumentsJson: string;
    status: string;
    summary: string;
    bizType?: string;
    bizId?: number;
    bizNo?: string;
    warnings?: string[];
    durationMs?: number;
    rawResult?: any;
  }

  /** AI 链路测试台：对话响应 */
  export interface PlaygroundChatResult {
    reply: string;
    modelName: string;
    provider: ModelProvider;
    uploadedImages: PlaygroundUploadedMedia[];
    toolTraces: PlaygroundToolTrace[];
    messages: Array<Record<string, any>>;
  }
}

// ==================== 模型配置 ====================

/** 查询 AI 模型配置分页 */
export function getModelConfigPage(params: ErpAiApi.ModelConfigPageParam) {
  return requestClient.get<PageResult<ErpAiApi.ModelConfig>>(
    '/erp/ai/model-config/page',
    { params },
  );
}

/** 查询 AI 模型配置详情 */
export function getModelConfig(id: number) {
  return requestClient.get<ErpAiApi.ModelConfig>('/erp/ai/model-config/get', {
    params: { id },
  });
}

/** 创建 AI 模型配置 */
export function createModelConfig(data: ErpAiApi.ModelConfigSaveReq) {
  return requestClient.post<number>('/erp/ai/model-config/create', data);
}

/** 更新 AI 模型配置 */
export function updateModelConfig(data: ErpAiApi.ModelConfigSaveReq) {
  return requestClient.put<boolean>('/erp/ai/model-config/update', data);
}

/** 删除 AI 模型配置 */
export function deleteModelConfig(id: number) {
  return requestClient.delete<boolean>('/erp/ai/model-config/delete', {
    params: { id },
  });
}

/** 设为同用途默认模型 */
export function setDefaultModelConfig(id: number) {
  return requestClient.put<boolean>(
    '/erp/ai/model-config/set-default',
    undefined,
    { params: { id } },
  );
}

/** 测试 AI 模型连通性 */
export function testModelConnection(id: number) {
  return requestClient.post<ErpAiApi.ModelConfigTestResult>(
    '/erp/ai/model-config/test',
    undefined,
    { params: { id } },
  );
}

/** 从供应商 Base URL 自动拉取模型列表与规格 */
export function fetchRemoteModels(data: {
  apiKey?: string;
  baseUrl: string;
  id?: number;
  provider?: ErpAiApi.ModelProvider;
}) {
  return requestClient.post<ErpAiApi.ModelFetchResult>(
    '/erp/ai/model-config/fetch-models',
    data,
  );
}

// ==================== 项目记忆 ====================

/** 查询全部项目记忆作用域列表 */
export function getMemoryScopes() {
  return requestClient.get<ErpAiApi.MemoryScope[]>('/erp/ai/memory/scopes');
}

/** 读取指定作用域记忆内容 */
export function getMemoryContent(scope: string) {
  return requestClient.get<ErpAiApi.MemoryContent>('/erp/ai/memory/content', {
    params: { scope },
  });
}

/** 保存整篇项目记忆 Markdown */
export function saveMemoryContent(data: ErpAiApi.MemorySaveReq) {
  return requestClient.put<ErpAiApi.MemoryContent>('/erp/ai/memory/save', data);
}

/** 查询指定作用域历史快照列表 */
export function getMemoryHistory(scope: string) {
  return requestClient.get<ErpAiApi.MemoryHistoryItem[]>(
    '/erp/ai/memory/history',
    { params: { scope } },
  );
}

/** 读取指定历史快照的 Markdown 原文 */
export function getMemoryHistoryContent(scope: string, file: string) {
  return requestClient.get<string>('/erp/ai/memory/history/content', {
    params: { scope, file },
  });
}

/** 回滚项目记忆至指定历史快照 */
export function rollbackMemory(data: ErpAiApi.MemoryRollbackReq) {
  return requestClient.post<ErpAiApi.MemoryContent>(
    '/erp/ai/memory/rollback',
    data,
  );
}

// ==================== MCP 审计日志 ====================

/** 查询 MCP 审计日志分页 */
export function getMcpLogPage(params: ErpAiApi.McpLogPageParam) {
  return requestClient.get<PageResult<ErpAiApi.McpLog>>(
    '/erp/ai/mcp-log/page',
    { params },
  );
}

/** 查询 MCP 审计日志详情 */
export function getMcpLog(id: number) {
  return requestClient.get<ErpAiApi.McpLog>('/erp/ai/mcp-log/get', {
    params: { id },
  });
}

/** 查询 MCP 审计日志今日统计 */
export function getMcpLogStats() {
  return requestClient.get<ErpAiApi.McpLogStats>('/erp/ai/mcp-log/stats');
}

// ==================== AI 视觉识图填表 ====================

/** AI 识别支付截图/票据自动填报销单 */
export function extractReimburseFromImage(file: File, projectId?: number) {
  const data: Record<string, any> & { file: File } = { file };
  if (projectId !== undefined && projectId !== null) {
    data.projectId = projectId;
  }
  return requestClient.upload<ErpAiApi.VisionReimburseExtractResult>(
    '/erp/ai/vision/extract-reimburse',
    data,
    { timeout: 90_000 },
  );
}

/** AI 识别采购送货单/清单自动填采购订单 */
export function extractPurchaseFromImage(file: File, projectId?: number) {
  const data: Record<string, any> & { file: File } = { file };
  if (projectId !== undefined && projectId !== null) {
    data.projectId = projectId;
  }
  return requestClient.upload<ErpAiApi.VisionPurchaseExtractResult>(
    '/erp/ai/vision/extract-purchase',
    data,
    { timeout: 90_000 },
  );
}

// ==================== AI 链路测试台 ====================

/** 获取 AI 链路测试台默认菜单与模型状态 */
export function getPlaygroundMenu() {
  return requestClient.get<ErpAiApi.PlaygroundMenuInfo>(
    '/erp/ai/playground/menu',
  );
}

/** 发送文本/图片消息至 AI 链路测试台 */
export function sendPlaygroundChat(params: {
  files?: File[];
  historyJson?: string;
  message?: string;
  projectId?: number;
}) {
  const formData = new FormData();
  if (params.message !== undefined && params.message !== '') {
    formData.append('message', params.message);
  }
  if (params.historyJson) {
    formData.append('historyJson', params.historyJson);
  }
  if (params.projectId !== undefined && params.projectId !== null) {
    formData.append('projectId', String(params.projectId));
  }
  if (params.files?.length) {
    for (const file of params.files) {
      formData.append('files', file);
    }
  }
  return requestClient.post<ErpAiApi.PlaygroundChatResult>(
    '/erp/ai/playground/chat',
    formData,
    {
      headers: { 'Content-Type': 'multipart/form-data' },
      timeout: 90_000,
    },
  );
}
