import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { getProjectSimpleList } from '#/api/erp/construction/project';

const CACHE_TTL_MS = 30_000;

let cachedProjects: ErpConstructionProjectApi.Project[] | undefined;
let cachedAt = 0;
let inflightPromise: null | Promise<ErpConstructionProjectApi.Project[]> = null;

/** 从项目列表中解析默认项目 ID */
export function resolveDefaultProjectId(
  projects?: ErpConstructionProjectApi.Project[],
): number | undefined {
  return projects?.find((item) => item.defaultStatus && item.id)?.id;
}

/** 清除默认项目内存缓存（项目新增、编辑、切换默认或删除后调用） */
export function invalidateDefaultProjectCache(): void {
  cachedProjects = undefined;
  cachedAt = 0;
  inflightPromise = null;
}

/** 获取项目精简列表（带短时缓存和并发去重） */
export async function fetchProjectSimpleListCached(
  forceRefresh = false,
): Promise<ErpConstructionProjectApi.Project[]> {
  if (!forceRefresh && cachedProjects && Date.now() - cachedAt < CACHE_TTL_MS) {
    return cachedProjects;
  }
  if (!forceRefresh && inflightPromise) {
    return inflightPromise;
  }
  const request = getProjectSimpleList()
    .then((list) => {
      cachedProjects = list ?? [];
      cachedAt = Date.now();
      return cachedProjects;
    })
    .finally(() => {
      if (inflightPromise === request) {
        inflightPromise = null;
      }
    });
  inflightPromise = request;
  return request;
}

/** 获取当前默认项目 ID（无默认项目时返回 undefined） */
export async function fetchDefaultProjectId(
  forceRefresh = false,
): Promise<number | undefined> {
  try {
    const list = await fetchProjectSimpleListCached(forceRefresh);
    return resolveDefaultProjectId(list);
  } catch {
    return undefined;
  }
}

/**
 * 为 VbenForm 实例自动带出默认项目（仅当目标字段当前为空时填充）。
 */
export async function applyDefaultProjectToForm(
  formApi: {
    getValues: () => Promise<Record<string, any>>;
    setFieldValue: (field: string, value: any) => Promise<void> | void;
  },
  fieldName = 'projectId',
): Promise<number | undefined> {
  const defaultId = await fetchDefaultProjectId();
  if (!defaultId) {
    return undefined;
  }
  const values = await formApi.getValues();
  const current = values?.[fieldName];
  if (current === undefined || current === null || current === '') {
    await formApi.setFieldValue(fieldName, defaultId);
  }
  return defaultId;
}
