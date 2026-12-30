import { getCurrentInstance, onUnmounted, readonly, shallowRef } from 'vue';

export interface AiPageContext {
  docId?: number;
  docNo?: string;
  docType?: string;
  routePath?: string;
  routeTitle?: string;
}

export interface AiQuickPrompt {
  imageHint?: string;
  label: string;
  needsImage?: boolean;
  prompt: string;
}

type AiDocumentContext = Pick<AiPageContext, 'docId' | 'docNo' | 'docType'>;

const MAX_ROUTE_PATH_LEN = 120;
const MAX_ROUTE_TITLE_LEN = 80;
const MAX_DOC_TYPE_LEN = 40;
const MAX_DOC_NO_LEN = 64;
const MAX_JSON_LEN = 500;

const ROUTE_PATH_RE = /^[A-Za-z0-9/_-]+$/;
const DOC_TYPE_RE = /^[A-Za-z0-9_-]+$/;
// eslint-disable-next-line no-control-regex
const CONTROL_CHARS_RE = /[\r\n\t\x00-\x1F\x7F]+/g;

const activeDocumentContext = shallowRef<AiDocumentContext | null>(null);
let activeOwnerToken: null | symbol = null;

function sanitizeText(value: unknown, maxLen: number): string | undefined {
  if (typeof value !== 'string') {
    return undefined;
  }
  const cleaned = value.replace(CONTROL_CHARS_RE, ' ').trim();
  if (!cleaned) {
    return undefined;
  }
  return cleaned.length > maxLen ? cleaned.slice(0, maxLen) : cleaned;
}

export function useAiDocumentContext() {
  const ownerToken = Symbol('ai-document-context');

  function clearDocumentContext() {
    if (activeOwnerToken === ownerToken) {
      activeOwnerToken = null;
      activeDocumentContext.value = null;
    }
  }

  function setDocumentContext(ctx: AiDocumentContext | null) {
    if (!ctx) {
      clearDocumentContext();
      return;
    }
    activeOwnerToken = ownerToken;
    activeDocumentContext.value = {
      docType: ctx.docType,
      docId: ctx.docId,
      docNo: ctx.docNo,
    };
  }

  if (getCurrentInstance()) {
    onUnmounted(() => {
      clearDocumentContext();
    });
  }

  return {
    documentContext: readonly(activeDocumentContext),
    setDocumentContext,
    clearDocumentContext,
  };
}

export function buildPageContextSnapshot(
  route: { meta?: { title?: unknown }; path?: string },
  docCtx?: AiDocumentContext | null,
): AiPageContext | undefined {
  const snapshot: AiPageContext = {};

  if (typeof route.path === 'string') {
    const cleanedPath = route.path
      .replace(CONTROL_CHARS_RE, '')
      .trim()
      .slice(0, MAX_ROUTE_PATH_LEN);
    if (cleanedPath.startsWith('/') && ROUTE_PATH_RE.test(cleanedPath)) {
      snapshot.routePath = cleanedPath;
    }
  }

  const routeTitle = sanitizeText(route.meta?.title, MAX_ROUTE_TITLE_LEN);
  if (routeTitle) {
    snapshot.routeTitle = routeTitle;
  }

  if (docCtx) {
    if (typeof docCtx.docType === 'string') {
      const cleanedDocType = docCtx.docType
        .replace(CONTROL_CHARS_RE, '')
        .trim()
        .slice(0, MAX_DOC_TYPE_LEN);
      if (cleanedDocType && DOC_TYPE_RE.test(cleanedDocType)) {
        snapshot.docType = cleanedDocType;
      }
    }

    if (
      typeof docCtx.docId === 'number' &&
      Number.isInteger(docCtx.docId) &&
      docCtx.docId > 0
    ) {
      snapshot.docId = docCtx.docId;
    }

    const docNo = sanitizeText(docCtx.docNo, MAX_DOC_NO_LEN);
    if (docNo) {
      snapshot.docNo = docNo;
    }
  }

  const dropOrder: Array<keyof AiPageContext> = [
    'docNo',
    'routeTitle',
    'docId',
    'docType',
  ];
  while (JSON.stringify(snapshot).length > MAX_JSON_LEN && dropOrder.length > 0) {
    const key = dropOrder.shift();
    if (key) {
      delete snapshot[key];
    }
  }

  if (JSON.stringify(snapshot).length > MAX_JSON_LEN) {
    return undefined;
  }

  return Object.keys(snapshot).length > 0 ? snapshot : undefined;
}

function matchesRoutePrefix(path: string, prefix: string): boolean {
  return path === prefix || path.startsWith(`${prefix}/`);
}

interface RoutePromptRule {
  prefixes: string[];
  prompts: AiQuickPrompt[];
}

// 最长/最具体的路由前缀必须排在前面
const ROUTE_PROMPT_RULES: RoutePromptRule[] = [
  {
    prefixes: [
      '/erp/stock/owner-supplied-in',
      '/erp/stock/owner-supplied-in-form',
      '/erp/stock/owner-return',
      '/erp/stock/owner-return-form',
      '/erp/purchase',
    ],
    prompts: [
      {
        label: '待审核入库单',
        prompt: '查询当前项目待审核入库单',
      },
      {
        label: '录入送货单(带图)',
        prompt: '录入送货单并生成待审核采购订单',
        needsImage: true,
        imageHint: '请粘贴或点击回形针上传送货单图片后再发送',
      },
    ],
  },
  {
    prefixes: ['/erp/finance', '/erp/reimburse'],
    prompts: [
      {
        label: '本月成本分析',
        prompt: '分析当前项目本月成本构成与异常',
      },
      {
        label: '未付应付汇总',
        prompt: '查询当前项目未付应付汇总',
      },
    ],
  },
  {
    prefixes: ['/erp/labor'],
    prompts: [
      {
        label: '核对考勤餐费',
        prompt: '核对今日考勤与餐费记录差异',
      },
      {
        label: '登记今日打卡(带图)',
        prompt: '请按默认流程登记今日打卡',
        needsImage: true,
        imageHint: '请粘贴或点击回形针上传今日打卡合照后再发送',
      },
    ],
  },
  {
    prefixes: ['/erp/engineering'],
    prompts: [
      {
        label: '本月待审计量',
        prompt: '汇总当前项目本月待审计量项',
      },
      {
        label: '创建签证草稿(带图)',
        prompt: '请根据现场照片创建签证草稿',
        needsImage: true,
        imageHint: '请粘贴或点击回形针上传现场签证照片后再发送',
      },
    ],
  },
  {
    prefixes: ['/erp/machine'],
    prompts: [
      {
        label: '待确认台班',
        prompt: '查询当前项目本月待确认台班汇总',
      },
    ],
  },
];

const DEFAULT_QUICK_PROMPTS: AiQuickPrompt[] = [
  {
    label: '在建项目概况',
    prompt: '查询当前项目在建概况',
  },
  {
    label: '我的待办指引',
    prompt: '查看我的待办指引',
  },
];

export function getQuickPromptsForRoute(routePath: string): AiQuickPrompt[] {
  const path = (routePath || '').trim();
  for (const rule of ROUTE_PROMPT_RULES) {
    if (rule.prefixes.some((prefix) => matchesRoutePrefix(path, prefix))) {
      return rule.prompts;
    }
  }
  return DEFAULT_QUICK_PROMPTS;
}
