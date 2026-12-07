import { onBeforeUnmount, onMounted, ref } from 'vue';

interface ResizablePaneOptions {
  /** localStorage 存储键 */
  storageKey: string;
  /** 首次进入时占可视区高度的比例 */
  defaultRatio?: number;
  /** 上方面板最小高度 */
  minHeight?: number;
  /** 下方区域最小高度 */
  bottomMinHeight?: number;
}

/**
 * 上下分栏拖拽高度。
 *
 * 返回的 paneHeight 绑定到上方容器高度，handleDividerPointerDown 绑定到分隔条。
 * 高度写入 localStorage，刷新后保持。
 */
export function useResizablePane({
  storageKey,
  defaultRatio = 0.42,
  minHeight = 220,
  bottomMinHeight = 220,
}: ResizablePaneOptions) {
  const paneHeight = ref(minHeight);
  const splitContainer = ref<HTMLElement>();
  let dragStartY = 0;
  let dragStartHeight = 0;
  let dragging = false;

  /** 绑定到分栏容器：<div :ref="setSplitContainer"> */
  function setSplitContainer(element: unknown) {
    splitContainer.value = element instanceof HTMLElement ? element : undefined;
  }

  function handlePointerDown(event: PointerEvent) {
    dragging = true;
    dragStartY = event.clientY;
    dragStartHeight = paneHeight.value;
    window.addEventListener('pointermove', handlePointerMove);
    window.addEventListener('pointerup', handlePointerUp);
    document.body.style.cursor = 'row-resize';
    event.preventDefault();
  }

  function handlePointerMove(event: PointerEvent) {
    if (!dragging || !splitContainer.value) {
      return;
    }
    const total = splitContainer.value.clientHeight;
    const maxHeight = Math.max(minHeight, total - bottomMinHeight - 12);
    paneHeight.value = Math.min(
      Math.max(dragStartHeight + event.clientY - dragStartY, minHeight),
      maxHeight,
    );
  }

  function handlePointerUp() {
    dragging = false;
    document.body.style.cursor = '';
    window.removeEventListener('pointermove', handlePointerMove);
    window.removeEventListener('pointerup', handlePointerUp);
    localStorage.setItem(storageKey, String(paneHeight.value));
  }

  onMounted(() => {
    const saved = Number(localStorage.getItem(storageKey));
    paneHeight.value =
      saved > 0
        ? saved
        : Math.max(minHeight, Math.round(window.innerHeight * defaultRatio));
  });

  onBeforeUnmount(() => {
    document.body.style.cursor = '';
    window.removeEventListener('pointermove', handlePointerMove);
    window.removeEventListener('pointerup', handlePointerUp);
  });

  return {
    paneHeight,
    setSplitContainer,
    handleDividerPointerDown: handlePointerDown,
  };
}
