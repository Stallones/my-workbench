import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { createPinia, setActivePinia } from 'pinia';
import { beforeEach, describe, expect, it, vi } from 'vitest';

const { getProjectSimpleListMock, userState } = vi.hoisted(() => ({
  getProjectSimpleListMock: vi.fn<() => Promise<any[]>>(),
  userState: {
    userInfo: { username: 'alice' } as null | { username: string },
  },
}));

vi.mock('#/api/erp/construction/project', () => ({
  getProjectSimpleList: getProjectSimpleListMock,
}));

vi.mock('@vben/stores', () => ({
  useUserStore: () => userState,
}));

import { useErpProjectStore } from '#/store/erp-project';
import {
  getCreateFormProjectId,
  getWorkspaceFilterProjectId,
  invalidateDefaultProjectCache,
} from '#/views/erp/construction/shared/use-default-project';

const PROJECTS_NO_DEFAULT: ErpConstructionProjectApi.Project[] = [
  { id: 1, name: '项目A', defaultStatus: false } as any,
  { id: 2, name: '项目B', defaultStatus: false } as any,
];

const PROJECTS_WITH_DEFAULT: ErpConstructionProjectApi.Project[] = [
  { id: 1, name: '项目A', defaultStatus: false } as any,
  { id: 2, name: '默认项目B', defaultStatus: true } as any,
];

describe('useErpProjectStore & silent global project helpers', () => {
  beforeEach(() => {
    localStorage.clear();
    invalidateDefaultProjectCache();
    getProjectSimpleListMock.mockReset();
    getProjectSimpleListMock.mockResolvedValue(PROJECTS_NO_DEFAULT);
    userState.userInfo = { username: 'alice' };
    setActivePinia(createPinia());
  });

  it('locks to ledger default project when defaultStatus=true and ignores local overrides', async () => {
    getProjectSimpleListMock.mockResolvedValue(PROJECTS_WITH_DEFAULT);
    const store = useErpProjectStore();
    await store.init();

    expect(store.hasLedgerDefault).toBe(true);
    expect(store.defaultProjectId).toBe(2);
    expect(store.currentProjectId).toBe(2);

    store.setCurrentProject(1);
    expect(store.currentProjectId).toBe(2);
    expect(localStorage.getItem('erp:workspace:project:alice')).toBeNull();

    store.setCurrentProject(undefined);
    expect(store.currentProjectId).toBe(2);
    expect(localStorage.getItem('erp:workspace:project:alice')).toBeNull();
  });

  it('remembers A -> B -> ALL silently when ledger has no default project', async () => {
    const store = useErpProjectStore();
    await store.init();
    expect(store.hasLedgerDefault).toBe(false);
    expect(store.currentProjectId).toBeUndefined();

    store.setCurrentProject(1);
    expect(store.currentProjectId).toBe(1);
    expect(localStorage.getItem('erp:workspace:project:alice')).toBe('1');

    store.setCurrentProject(2);
    expect(store.currentProjectId).toBe(2);
    expect(localStorage.getItem('erp:workspace:project:alice')).toBe('2');

    // Clear filter => remember ALL across reloads
    store.setCurrentProject(undefined);
    expect(store.currentProjectId).toBeUndefined();
    expect(localStorage.getItem('erp:workspace:project:alice')).toBe('ALL');

    store.$reset();
    await store.init();
    expect(store.currentProjectId).toBeUndefined();
  });

  it('isolates remembered preference per username in localStorage', async () => {
    localStorage.setItem('erp:workspace:project:alice', '2');
    localStorage.setItem('erp:workspace:project:bob', '1');

    const store = useErpProjectStore();
    await store.init();
    expect(store.currentProjectId).toBe(2);

    userState.userInfo = { username: 'bob' };
    await store.init();
    expect(store.currentProjectId).toBe(1);
  });

  it('falls back to undefined and clears stale project ID not in project list', async () => {
    localStorage.setItem('erp:workspace:project:alice', '9999');

    const store = useErpProjectStore();
    await store.init();
    expect(store.currentProjectId).toBeUndefined();
    expect(localStorage.getItem('erp:workspace:project:alice')).toBeNull();
  });

  it('invalidates store on invalidateDefaultProjectCache so ledger default changes take effect', async () => {
    getProjectSimpleListMock.mockResolvedValueOnce(PROJECTS_NO_DEFAULT);
    const store = useErpProjectStore();
    await store.init();
    store.setCurrentProject(1);
    expect(store.currentProjectId).toBe(1);

    // Ledger now sets project 2 as default
    getProjectSimpleListMock.mockResolvedValueOnce(PROJECTS_WITH_DEFAULT);
    invalidateDefaultProjectCache();
    expect(store.loaded).toBe(false);

    await store.init();
    expect(store.hasLedgerDefault).toBe(true);
    expect(store.currentProjectId).toBe(2);

    // Ledger removes default again => remembered project 1 resumes
    getProjectSimpleListMock.mockResolvedValueOnce(PROJECTS_NO_DEFAULT);
    invalidateDefaultProjectCache();
    await store.init();
    expect(store.hasLedgerDefault).toBe(false);
    expect(store.currentProjectId).toBe(1);
  });

  it('resets in-memory state on $reset()', async () => {
    const store = useErpProjectStore();
    await store.init();
    store.setCurrentProject(2);

    store.$reset();
    expect(store.currentProjectId).toBeUndefined();
    expect(store.projects).toEqual([]);
    expect(store.loaded).toBe(false);
    expect(store.initializedUser).toBe('');
  });

  it('aligns getWorkspaceFilterProjectId and getCreateFormProjectId with global rule', async () => {
    getProjectSimpleListMock.mockResolvedValue(PROJECTS_NO_DEFAULT);
    localStorage.setItem('erp:workspace:project:alice', '1');
    expect(await getWorkspaceFilterProjectId()).toBe(1);
    expect(await getCreateFormProjectId()).toBe(1);

    localStorage.setItem('erp:workspace:project:alice', 'ALL');
    invalidateDefaultProjectCache();
    expect(await getWorkspaceFilterProjectId()).toBeUndefined();
    expect(await getCreateFormProjectId()).toBeUndefined();

    getProjectSimpleListMock.mockResolvedValue(PROJECTS_WITH_DEFAULT);
    invalidateDefaultProjectCache();
    expect(await getWorkspaceFilterProjectId()).toBe(2);
    expect(await getCreateFormProjectId()).toBe(2);
  });
});
