import { useAppConfig } from '@vben/hooks';
import { useAccessStore } from '@vben/stores';

import { requestClient } from '#/api/request';

export namespace ErpAgentApi {
  export interface AgentStatusInfo {
    modelReady: boolean;
    activeModelName?: string;
    activeProvider?: string;
    registeredTools: string[];
  }

  export interface AgentSession {
    sessionKey: string;
    title: string;
    projectId?: number;
    summaryText?: string;
    messageCount?: number;
    lastActiveTime?: string;
    createTime?: string;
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

  export interface StreamDonePayload {
    sessionKey: string;
    reply: string;
    status: string;
    modelName?: string;
    provider?: string;
    toolTraces?: AgentToolTrace[];
  }

  export interface StreamCallbacks {
    signal?: AbortSignal;
    onSession?: (payload: StreamSessionPayload) => void;
    onThinking?: (delta: string) => void;
    onDelta?: (delta: string) => void;
    onToolStart?: (payload: { toolCallId?: string; toolName: string }) => void;
    onToolEnd?: (trace: AgentToolTrace) => void;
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
    case 'session': {
      callbacks.onSession?.(parsed as ErpAgentApi.StreamSessionPayload);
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

export async function streamAgentChat(
  params: {
    files?: File[];
    message?: string;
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
  if (params.files?.length) {
    for (const file of params.files) {
      formData.append('files', file);
    }
  }

  const accessStore = useAccessStore();
  const headers: Record<string, string> = {
    Accept: 'text/event-stream',
  };
  if (accessStore.accessToken) {
    headers.Authorization = `Bearer ${accessStore.accessToken}`;
  }

  const base = apiURL.endsWith('/') ? apiURL.slice(0, -1) : apiURL;
  const response = await fetch(`${base}/erp/ai/agent/chat/stream`, {
    method: 'POST',
    headers,
    body: formData,
    signal: callbacks.signal,
  });

  const contentType = (
    response.headers.get('content-type') || ''
  ).toLowerCase();
  if (!response.ok || contentType.includes('application/json')) {
    const rawText = await response.text();
    let errMsg = rawText || `请求失败 (${response.status})`;
    try {
      const json = JSON.parse(rawText);
      errMsg = json?.msg || json?.message || `请求失败 (${response.status})`;
    } catch {
      // ignore non-JSON response body and fall back to rawText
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
