/**
 * 创建仅抽屉详情页使用的整行单元格点击处理器：
 * 跳过复选框、序号、展开、操作列以及单元格内部交互元素或文本拖选。
 */
export function createDetailCellClickHandler<T = Record<string, any>>(
  onOpen: (row: T) => void,
  canOpen?: (row: T) => boolean,
) {
  return (params: {
    $event?: Event;
    column?: { field?: string; type?: string };
    row?: T;
  }) => {
    const { $event, column, row } = params;
    if (!row || !column) {
      return;
    }
    const colType = column.type ?? '';
    if (['checkbox', 'expand', 'radio', 'seq'].includes(colType)) {
      return;
    }
    if (column.field === 'actions' || column.field === 'action') {
      return;
    }
    const target = $event?.target;
    if (
      target instanceof Element &&
      target.closest(
        'a, button, input, textarea, select, .ant-btn, .ant-switch, .ant-checkbox, .vxe-cell--checkbox, .vxe-table--expanded',
      )
    ) {
      return;
    }
    const selectedText = window.getSelection()?.toString()?.trim();
    if (selectedText) {
      return;
    }
    if (canOpen && !canOpen(row)) {
      return;
    }
    onOpen(row);
  };
}
