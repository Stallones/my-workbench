import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { nextTick } from 'vue';

export interface PayableSourceDetailPayload
  extends ErpConstructionFinanceApi.Payable {
  _rowKey?: string;
}

export interface LinkFile {
  label: string;
  url: string;
}

export function buildStaticGridOptions<T extends Record<string, any>>(
  columns: VxeTableGridOptions<T>['columns'],
): VxeTableGridOptions<T> {
  return {
    columns,
    data: [],
    minHeight: 180,
    border: true,
    rowConfig: {
      keyField: 'id',
      isHover: true,
    },
    pagerConfig: {
      enabled: false,
    },
    toolbarConfig: {
      enabled: false,
    },
  } as VxeTableGridOptions<T>;
}

export async function reloadGrid<T extends Record<string, any>>(
  gridApi: { grid?: { reloadData?: (rows: T[]) => Promise<unknown> } },
  rows: T[],
) {
  await nextTick();
  await gridApi.grid?.reloadData?.(rows);
}

export function getErrorMessage(error: unknown, fallback: string) {
  if (
    error &&
    typeof error === 'object' &&
    'message' in error &&
    typeof error.message === 'string'
  ) {
    return error.message;
  }
  return fallback;
}
