import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { computed, ref } from 'vue';

import { useUserStore } from '@vben/stores';

import { defineStore } from 'pinia';

import {
  fetchProjectSimpleListCached,
  registerProjectCacheInvalidationListener,
  resolveDefaultProjectId,
} from '#/views/erp/construction/shared/use-default-project';

const STORAGE_KEY_PREFIX = 'erp:workspace:project:';
const ALL_SENTINEL = 'ALL';

function getStorageKey(username: string): string {
  return `${STORAGE_KEY_PREFIX}${username || 'anon'}`;
}

function readStorage(key: string): null | string {
  try {
    return localStorage.getItem(key);
  } catch {
    return null;
  }
}

function writeStorage(key: string, value: string): void {
  try {
    localStorage.setItem(key, value);
  } catch {
    // 忽略本地存储异常（如无痕模式配额受限）
  }
}

function removeStorage(key: string): void {
  try {
    localStorage.removeItem(key);
  } catch {
    // 忽略本地存储异常
  }
}

function parsePositiveInt(raw: string): number | undefined {
  if (!/^[1-9]\d*$/.test(raw)) {
    return undefined;
  }
  const num = Number(raw);
  return Number.isSafeInteger(num) && num > 0 ? num : undefined;
}

export const useErpProjectStore = defineStore('erp-project', () => {
  /** 用户在「无台账默认项目」模式下最近一次主动选择的项目（undefined 表示「全部项目」） */
  const rememberedProjectId = ref<number | undefined>(undefined);
  const projects = ref<ErpConstructionProjectApi.Project[]>([]);
  const loaded = ref(false);
  const loading = ref(false);
  const initializedUser = ref('');

  let inflightInit: null | Promise<void> = null;
  let inflightUser: null | string = null;
  let generation = 0;
  let initSeq = 0;

  /** 项目台账设定的默认项目 ID（存在时全局以此为准） */
  const defaultProjectId = computed(() =>
    resolveDefaultProjectId(projects.value),
  );

  /** 项目台账是否已配置默认项目 */
  const hasLedgerDefault = computed(() => defaultProjectId.value !== undefined);

  /** 全局有效默认项目 ID：有台账默认则全局默认，否则跟随最近选择（可为 undefined 表示「全部项目」） */
  const currentProjectId = computed<number | undefined>(() =>
    defaultProjectId.value === undefined
      ? rememberedProjectId.value
      : defaultProjectId.value,
  );

  const currentProject = computed(() =>
    currentProjectId.value === undefined
      ? undefined
      : projects.value.find((item) => item.id === currentProjectId.value),
  );

  const currentProjectName = computed(() => currentProject.value?.name ?? '');

  function getCurrentUsername(): string {
    try {
      return useUserStore().userInfo?.username || 'anon';
    } catch {
      return 'anon';
    }
  }

  function applyPersistedPreference(
    username: string,
    list: ErpConstructionProjectApi.Project[],
  ): void {
    const key = getStorageKey(username);
    const saved = readStorage(key);
    if (saved === ALL_SENTINEL) {
      rememberedProjectId.value = undefined;
      return;
    }
    if (saved !== null && saved !== '') {
      const parsedId = parsePositiveInt(saved);
      if (parsedId !== undefined && list.some((item) => item.id === parsedId)) {
        rememberedProjectId.value = parsedId;
        return;
      }
      // 失效或已删除的项目 ID：回到全部项目并清理脏缓存
      rememberedProjectId.value = undefined;
      removeStorage(key);
      return;
    }
    rememberedProjectId.value = undefined;
  }

  function markCacheStale(): void {
    generation += 1;
    loaded.value = false;
    loading.value = false;
    initializedUser.value = '';
    inflightInit = null;
    inflightUser = null;
  }

  registerProjectCacheInvalidationListener(markCacheStale);

  async function init(forceRefresh = false): Promise<void> {
    const username = getCurrentUsername();
    if (!forceRefresh && loaded.value && initializedUser.value === username) {
      return;
    }
    if (!forceRefresh && inflightInit && inflightUser === username) {
      return inflightInit;
    }

    const runGeneration = generation;
    const runSeq = ++initSeq;
    loading.value = true;
    inflightUser = username;

    const task = (async () => {
      try {
        const list = await fetchProjectSimpleListCached(forceRefresh);
        if (runGeneration !== generation) {
          return;
        }
        const safeList = Array.isArray(list) ? list : [];
        projects.value = safeList;
        applyPersistedPreference(username, safeList);
        initializedUser.value = username;
        loaded.value = true;
      } catch {
        // 保持 loaded = false 安全降级，避免阻塞页面渲染
        if (runGeneration === generation) {
          loaded.value = false;
        }
      } finally {
        if (runGeneration === generation && runSeq === initSeq) {
          inflightInit = null;
          inflightUser = null;
          loading.value = false;
        }
      }
    })();

    inflightInit = task;
    return task;
  }

  /**
   * 记录用户主动切换的项目选择。
   * 当项目台账已设置默认项目时，全局继续锁定默认项目，不覆写持久化偏好。
   */
  function setCurrentProject(id: number | undefined): void {
    if (defaultProjectId.value !== undefined) {
      return;
    }
    const nextId =
      typeof id === 'number' && Number.isSafeInteger(id) && id > 0
        ? id
        : undefined;
    rememberedProjectId.value = nextId;
    const key = getStorageKey(getCurrentUsername());
    writeStorage(key, nextId === undefined ? ALL_SENTINEL : String(nextId));
  }

  async function refreshProjects(): Promise<void> {
    await init(true);
  }

  function $reset(): void {
    markCacheStale();
    rememberedProjectId.value = undefined;
    projects.value = [];
  }

  return {
    $reset,
    currentProject,
    currentProjectId,
    currentProjectName,
    defaultProjectId,
    hasLedgerDefault,
    init,
    initializedUser,
    loaded,
    loading,
    projects,
    refreshProjects,
    rememberedProjectId,
    setCurrentProject,
  };
});
