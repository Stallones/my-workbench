import { nextTick, onBeforeUnmount, ref } from 'vue';

export function useTableScrollY(headerOffset = 60, minHeight = 140) {
  const tableWrapRef = ref<HTMLElement>();
  const tableScrollY = ref(320);
  let resizeObserver: null | ResizeObserver = null;

  function updateTableScrollY() {
    const height = tableWrapRef.value?.clientHeight ?? 0;
    if (height > 0) {
      tableScrollY.value = Math.max(minHeight, height - headerOffset);
    }
  }

  function setTableWrapRef(element: unknown) {
    resizeObserver?.disconnect();
    resizeObserver = null;
    tableWrapRef.value = element instanceof HTMLElement ? element : undefined;
    if (!tableWrapRef.value) {
      return;
    }
    void nextTick(updateTableScrollY);
    if (typeof ResizeObserver !== 'undefined') {
      resizeObserver = new ResizeObserver(updateTableScrollY);
      resizeObserver.observe(tableWrapRef.value);
    }
  }

  onBeforeUnmount(() => {
    resizeObserver?.disconnect();
    resizeObserver = null;
  });

  return { tableScrollY, setTableWrapRef };
}
