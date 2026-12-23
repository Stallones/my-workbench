import { useAppConfig } from '@vben/hooks';
import { useAccessStore } from '@vben/stores';

import { requestClient } from '#/api/request';

export namespace ErpAgentApi {
  export interface AgentPageContext {
    routePath?: string;
    routeTitle?: string;
    docType?: string;
    docId?: number;
    docNo?: string;
  }

  export interface AgentStatusInfo {
    modelReady: boolean;
    activeModelName?: string;
    activeProvider?: string;
    registeredTools: string[];
    contextWindow?: number;
    reasoningEffort?: string;
  }

  export interface AgentSession {
    sessionKey: string;
    title: string;
    projectId?: number;
    summaryText?: string;
    messageCount?: number;
    compactedCount?: number;
    compactedBeforeTurnId?: number;
    lastCompactedTime?: string;
    running?: boolean;
    lastActiveTime?: string;
    createTime?: string;
  }

  export interface AgentSessionStats {
    sessionKey: string;
    usedTokens: number;
    estTokens: number;
    contextWindow: number;
    usagePct: number;
    activeMessages: number;
    totalMessages: number;
    compactedCount: number;
    compactedBeforeTurnId: number;
    summaryChars: number;
    lastCompactedTime?: string;
    autoThresholdPct: number;
    running: boolean;
  }

  export interface AgentSessionCompactResult {
    compacted: boolean;
    reason?: string;
    compactedMessages?: number;
    beforeTokens?: number;
    afterTokens?: number;
    session?: AgentSession;
    stats?: AgentSessionStats;
  }

  export interface AgentToolTrace {
    toolCallId?: string;
    toolName: string;
    argumentsJson?: string;
    status: string;
    summary?: string;
    bizType?: string;
    bizId?: number;
    bizNo?: string;
    warnings?: string[];
    durationMs?: number;
    rawResult?: any;
  }

  export interface AgentTurnMessage {
    id?: number;
    turnIndex?: number;
    role: 'assistant' | 'user';
    contentText: string;
    thinkingText?: string;
    mediaUrls?: string[];
    toolTraces?: AgentToolTrace[];
    status?: string;
    modelName?: string;
    provider?: string;
    createTime?: string;
  }

  export interface StreamSessionPayload {
    sessionKey: string;
    title: string;
    modelName: string;
    provider: string;
    mediaUrls?: string[];
  }

  export interface StreamSnapshotPayload {
    sessionKey: string;
    thinkingText?: string;
    reply?: string;
    toolTraces?: AgentToolTrace[];
    modelName?: string;
    provider?: string;
  }

  export interface StreamIdlePayload {
    sessionKey: string;
    stats?: AgentSessionStats;
  }

  export interface StreamCompactedPayload {
    auto?: boolean;
    session?: AgentSession;
    stats?: AgentSessionStats;
  }

  export interface StreamDonePayload {
    sessionKey: string;
    reply: string;
    thinkingText?: string;
    status: string;
    modelName?: string;
    provider?: string;
    toolTraces?: AgentToolTrace[];
    contextStats?: AgentSessionStats;
  }

  export interface StreamCallbacks {
    signal?: AbortSignal;
    onSession?: (payload: StreamSessionPayload) => void;
    onSnapshot?: (payload: StreamSnapshotPayload) => void;
    onIdle?: (payload: StreamIdlePayload) => void;
    onThinking?: (delta: string) => void;
    onDelta?: (delta: string) => void;
    onToolStart?: (payload: { toolCallId?: string; toolName: string }) => void;
    onToolEnd?: (trace: AgentToolTrace) => void;
    onCompacted?: (payload: StreamCompactedPayload) => void;
    onContextStats?: (stats: AgentSessionStats) => void;
    onDone?: (payload: StreamDonePayload) => void;
    onError?: (message: string) => void;
  }
}

const { apiURL } = useAppConfig(import.meta.env, import.meta.env.PROD);

export async function getAgentStatus() {
  return requestClient.get<ErpAgentApi.AgentStatusInfo>('/erp/ai/agent/status');
}

export async function listAgentSessions() {
  return requestClient.get<ErpAgentApi.AgentSession[]>(
    '/erp/ai/agent/session/list',
  );
}

export async function createAgentSession(data?: {
  projectId?: number;
  title?: string;
}) {
  return requestClient.post<ErpAgentApi.AgentSession>(
    '/erp/ai/agent/session/create',
    data ?? {},
  );
}

export async function renameAgentSession(data: {
  sessionKey: string;
  title: string;
}) {
  return requestClient.put<boolean>('/erp/ai/agent/session/rename', data);
}

export async function deleteAgentSession(sessionKey: string) {
  return requestClient.delete<boolean>('/erp/ai/agent/session/delete', {
    params: { sessionKey },
  });
}

export async function getAgentSessionMessages(sessionKey: string) {
  return requestClient.get<ErpAgentApi.AgentTurnMessage[]>(
    '/erp/ai/agent/session/messages',
    {
      params: { sessionKey },
    },
  );
}

export async function getAgentSessionStats(sessionKey: string) {
  return requestClient.get<ErpAgentApi.AgentSessionStats>(
    '/erp/ai/agent/session/stats',
    {
      params: { sessionKey },
    },
  );
}

export async function compactAgentSession(data: {
  force?: boolean;
  keepRecentTurns?: number;
  sessionKey: string;
}) {
  return requestClient.post<ErpAgentApi.AgentSessionCompactResult>(
    '/erp/ai/agent/session/compact',
    data,
  );
}

export async function stopAgentChat(sessionKey: string) {
  return requestClient.post<boolean>(
    '/erp/ai/agent/chat/stop',
    {},
    {
      params: { sessionKey },
    },
  );
}

function parseSseBlock(
  rawBlock: string,
  callbacks: ErpAgentApi.StreamCallbacks,
) {
  const lines = rawBlock.split(/\r?\n/);
  let eventName = 'message';
  const dataLines: string[] = [];

  for (const line of lines) {
    if (!line || line.startsWith(':')) {
      continue;
    }
    if (line.startsWith('event:')) {
      eventName = line.slice(6).trim();
    } else if (line.startsWith('data:')) {
      dataLines.push(line.slice(5).trimStart());
    }
  }
  if (dataLines.length === 0) {
    return;
  }

  const rawData = dataLines.join('\n');
  let parsed: any = rawData;
  try {
    parsed = JSON.parse(rawData);
  } catch {
    // 保持原始文本
  }

  switch (eventName) {
    case 'compacted': {
      callbacks.onCompacted?.(parsed as ErpAgentApi.StreamCompactedPayload);
      break;
    }
    case 'context_stats': {
      callbacks.onContextStats?.(parsed as ErpAgentApi.AgentSessionStats);
      break;
    }
    case 'delta': {
      if (parsed?.delta) {
        callbacks.onDelta?.(String(parsed.delta));
      }
      break;
    }
    case 'done': {
      callbacks.onDone?.(parsed as ErpAgentApi.StreamDonePayload);
      break;
    }
    case 'error': {
      callbacks.onError?.(String(parsed?.message || rawData));
      break;
    }
    case 'idle': {
      callbacks.onIdle?.(parsed as ErpAgentApi.StreamIdlePayload);
      break;
    }
    case 'session': {
      callbacks.onSession?.(parsed as ErpAgentApi.StreamSessionPayload);
      break;
    }
    case 'snapshot': {
      callbacks.onSnapshot?.(parsed as ErpAgentApi.StreamSnapshotPayload);
      break;
    }
    case 'thinking': {
      if (parsed?.delta) {
        callbacks.onThinking?.(String(parsed.delta));
      }
      break;
    }
    case 'tool_end': {
      callbacks.onToolEnd?.(parsed as ErpAgentApi.AgentToolTrace);
      break;
    }
    case 'tool_start': {
      callbacks.onToolStart?.(parsed);
      break;
    }
  }
}

async function consumeSseResponse(
  response: Response,
  callbacks: ErpAgentApi.StreamCallbacks,
) {
  const contentType = (
    response.headers.get('content-type') || ''
  ).toLowerCase();
  if (!response.ok || !contentType.includes('text/event-stream')) {
    const rawText = await response.text();
    let errMsg = !response.ok
      ? rawText || `请求失败 (${response.status})`
      : `流式响应格式异常 (${response.status}${contentType ? `, ${contentType}` : ''})`;
    if (contentType.includes('application/json')) {
      try {
        const json = JSON.parse(rawText);
        errMsg = json?.msg || json?.message || errMsg;
      } catch {
        // ignore non-JSON response body and fall back to errMsg
      }
    }
    throw new Error(errMsg);
  }

  const reader = response.body?.getReader();
  if (!reader) {
    throw new Error('浏览器不支持流式响应读取');
  }

  const decoder = new TextDecoder('utf-8');
  let buffer = '';

  while (true) {
    const { done, value } = await reader.read();
    if (done) {
      break;
    }
    buffer += decoder.decode(value, { stream: true });
    buffer = buffer.replaceAll('\r\n', '\n');

    let sepIdx = buffer.indexOf('\n\n');
    while (sepIdx !== -1) {
      const block = buffer.slice(0, sepIdx).trim();
      buffer = buffer.slice(sepIdx + 2);
      if (block) {
        parseSseBlock(block, callbacks);
      }
      sepIdx = buffer.indexOf('\n\n');
    }
  }

  const rest = buffer.trim();
  if (rest) {
    parseSseBlock(rest, callbacks);
  }
}

function buildSseHeaders() {
  const accessStore = useAccessStore();
  const headers: Record<string, string> = {
    Accept: 'text/event-stream',
  };
  if (accessStore.accessToken) {
    headers.Authorization = `Bearer ${accessStore.accessToken}`;
  }
  return headers;
}

export async function streamAgentChat(
  params: {
    files?: File[];
    message?: string;
    pageContext?: ErpAgentApi.AgentPageContext;
    projectId?: number;
    sessionKey?: string;
  },
  callbacks: ErpAgentApi.StreamCallbacks,
) {
  const formData = new FormData();
  if (params.sessionKey) {
    formData.append('sessionKey', params.sessionKey);
  }
  if (params.message !== undefined && params.message !== null) {
    formData.append('message', params.message);
  }
  if (params.projectId !== undefined && params.projectId !== null) {
    formData.append('projectId', String(params.projectId));
  }
  if (params.pageContext) {
    formData.append('pageContext', JSON.stringify(params.pageContext));
  }
  if (params.files?.length) {
    for (const file of params.files) {
      formData.append('files', file);
    }
  }

  const base = apiURL.endsWith('/') ? apiURL.slice(0, -1) : apiURL;
  const response = await fetch(`${base}/erp/ai/agent/chat/stream`, {
    method: 'POST',
    headers: buildSseHeaders(),
    body: formData,
    signal: callbacks.signal,
  });

  await consumeSseResponse(response, callbacks);
}

export async function attachAgentChat(
  sessionKey: string,
  callbacks: ErpAgentApi.StreamCallbacks,
) {
  const base = apiURL.endsWith('/') ? apiURL.slice(0, -1) : apiURL;
  const url = `${base}/erp/ai/agent/chat/attach?sessionKey=${encodeURIComponent(sessionKey)}`;
  const response = await fetch(url, {
    method: 'GET',
    headers: buildSseHeaders(),
    signal: callbacks.signal,
  });

  await consumeSseResponse(response, callbacks);
}
