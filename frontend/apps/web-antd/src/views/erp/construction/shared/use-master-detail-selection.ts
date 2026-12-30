import { nextTick, ref } from 'vue';

export interface MasterDetailGridHandle<T> {
  clearCurrentRow?: () => unknown;
  setCurrentRow?: (row: T) => unknown;
}

/**
 * 主子表选中态与刷新协调（单源持有）。
 *
 * 子表通过 `:refresh-key="detailVersion"` 响应同单刷新，不再暴露命令式 `refresh()`，
 * 从结构上杜绝删除/退回选中行后「主表仍在异步查询、子表先用已删 ID 拉详情报错」的竞态。
 */
export function useMasterDetailSelection<T extends { id?: number }>() {
  const selectedRow = ref<T>();
  const detailVersion = ref(0);

  function selectRow(row: T | undefined) {
    selectedRow.value = row;
  }

  function clearIfDeleted(deletedIds: Iterable<number>) {
    const currentId = selectedRow.value?.id;
    if (currentId === undefined) {
      return;
    }
    const idSet = deletedIds instanceof Set ? deletedIds : new Set(deletedIds);
    if (idSet.has(currentId)) {
      selectedRow.value = undefined;
    }
  }

  function syncFromRows(rows: T[], grid?: MasterDetailGridHandle<T>) {
    const prevId = selectedRow.value?.id;
    const matched =
      prevId === undefined
        ? undefined
        : rows.find((row) => row.id === prevId);
    const nextSelected = matched ?? rows[0];
    selectedRow.value = nextSelected;
    if (prevId !== undefined && nextSelected?.id === prevId) {
      detailVersion.value += 1;
    }
    void nextTick(() => {
      if (nextSelected) {
        grid?.setCurrentRow?.(nextSelected);
      } else {
        grid?.clearCurrentRow?.();
      }
    });
  }

  return {
    selectedRow,
    detailVersion,
    selectRow,
    clearIfDeleted,
    syncFromRows,
  };
}
