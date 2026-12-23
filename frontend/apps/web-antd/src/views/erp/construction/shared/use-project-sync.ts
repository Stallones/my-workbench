import { onActivated, onDeactivated, ref, watch } from 'vue';

import { useErpProjectStore } from '#/store/erp-project';

/**
 * 监听全局项目工作区切换，配合 keep-alive 实现后台标签页零请求懒刷新。
 */
export function useProjectSync(
  onSync: (projectId: number | undefined) => Promise<void> | void,
) {
  const erpProjectStore = useErpProjectStore();
  const isActive = ref(true);
  const dirty = ref(false);
  let lastSyncedProjectId: number | undefined = erpProjectStore.currentProjectId;

  function markSynced(id?: number) {
    lastSyncedProjectId = id ?? erpProjectStore.currentProjectId;
    dirty.value = false;
  }

  watch(
    () => erpProjectStore.currentProjectId,
    (nextId) => {
      if (nextId === lastSyncedProjectId && !dirty.value) {
        return;
      }
      if (isActive.value) {
        lastSyncedProjectId = nextId;
        dirty.value = false;
        void onSync(nextId);
      } else {
        dirty.value = true;
      }
    },
  );

  onDeactivated(() => {
    isActive.value = false;
  });

  onActivated(() => {
    isActive.value = true;
    const currentId = erpProjectStore.currentProjectId;
    if (dirty.value || lastSyncedProjectId !== currentId) {
      lastSyncedProjectId = currentId;
      dirty.value = false;
      void onSync(currentId);
    }
  });

  return {
    dirty,
    isActive,
    markSynced,
  };
}
