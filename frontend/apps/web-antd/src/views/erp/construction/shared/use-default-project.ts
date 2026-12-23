import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { getActivePinia } from 'pinia';

import { getProjectSimpleList } from '#/api/erp/construction/project';

const CACHE_TTL_MS = 30_000;

let cachedProjects: ErpConstructionProjectApi.Project[] | undefined;
let cachedAt = 0;
let inflightPromise: null | Promise<ErpConstructionProjectApi.Project[]> = null;
const invalidationListeners = new Set<() => void>();

/** 从项目列表中解析默认项目 ID */
export function resolveDefaultProjectId(
  projects?: ErpConstructionProjectApi.Project[],
): number | undefined {
  return projects?.find((item) => item.defaultStatus && item.id)?.id;
}

/**
 * 注册项目缓存失效监听器（供全局项目状态 Store 感知台账默认项目变更或登出）。
 * 返回取消注册函数。
 */
export function registerProjectCacheInvalidationListener(
  listener: () => void,
): () => void {
  invalidationListeners.add(listener);
  return () => {
    invalidationListeners.delete(listener);
  };
}

/** 清除默认项目内存缓存（项目新增、编辑、切换默认、删除或账号切换后调用） */
export function invalidateDefaultProjectCache(): void {
  cachedProjects = undefined;
  cachedAt = 0;
  inflightPromise = null;
  for (const listener of invalidationListeners) {
    try {
      listener();
    } catch {
      // 忽略单个监听器异常，避免阻塞其他清理逻辑
    }
  }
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
 * 记住用户在当前菜单主动选择的项目（无台账默认项目时跨菜单无感跟随；清空传 undefined 表示记住「全部项目」）。
 * 若项目台账已设置默认项目，Store 内部会自动忽略覆写。
 */
export function rememberWorkspaceProject(projectId: number | undefined): void {
  if (!getActivePinia()) {
    return;
  }
  void import('#/store/erp-project')
    .then(({ useErpProjectStore }) => {
      if (!getActivePinia()) {
        return;
      }
      useErpProjectStore().setCurrentProject(projectId);
    })
    .catch(() => {
      // 忽略非活跃上下文异常
    });
}

/**
 * 获取列表筛选区使用的工作区项目 ID：
 * - 项目台账有默认项目时返回台账默认项目；
 * - 无默认项目时返回最近记忆的项目（可能为 undefined，表示「全部项目」）。
 */
export async function getWorkspaceFilterProjectId(): Promise<
  number | undefined
> {
  if (!getActivePinia()) {
    return undefined;
  }
  const { useErpProjectStore } = await import('#/store/erp-project');
  const erpProjectStore = useErpProjectStore();
  await erpProjectStore.init();
  return erpProjectStore.currentProjectId;
}

/**
 * 获取新建表单默认项目 ID：
 * 与全局工作区口径保持一致（有台账默认取默认，无默认取最近记忆的项目）。
 */
export async function getCreateFormProjectId(): Promise<number | undefined> {
  if (getActivePinia()) {
    const { useErpProjectStore } = await import('#/store/erp-project');
    const erpProjectStore = useErpProjectStore();
    await erpProjectStore.init();
    if (erpProjectStore.loaded) {
      return erpProjectStore.currentProjectId;
    }
  }
  return await fetchDefaultProjectId();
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
  const defaultId = await getCreateFormProjectId();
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
