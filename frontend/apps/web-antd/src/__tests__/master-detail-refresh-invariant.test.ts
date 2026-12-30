import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { nextTick } from 'vue';

import { describe, expect, it, vi } from 'vitest';

import { useMasterDetailSelection } from '#/views/erp/construction/shared/use-master-detail-selection';

const SUB_TABLE_EXPOSE_REFRESH_PATTERN =
  /\bdefineExpose\s*\(\s*\{[^}]*\brefresh\b[^}]*\}\s*\)/s;

const MASTER_GRID_REFRESH_PATTERN = /\bgridApi\.(?:query|reload)\s*\(/;
const SUB_TABLE_REF_REFRESH_PATTERN = /\b\w*SubTableRef\b\.value\?\.refresh\s*\(/;

function collectVueFiles(dir: string, rootDir: string, out: Record<string, string>) {
  if (!fs.existsSync(dir)) {
    return;
  }
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const fullPath = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      collectVueFiles(fullPath, rootDir, out);
    } else if (entry.isFile() && entry.name.endsWith('.vue')) {
      out[path.relative(rootDir, fullPath).replaceAll(path.sep, '/')] =
        fs.readFileSync(fullPath, 'utf8');
    }
  }
}

/**
 * 机械守卫：防止主子表在删除/退回选中行后并发调用子表命令式 refresh()，
 * 导致子表用已删除 ID 拉取详情报错（如「其它入库单不存在」）。
 */
export function findMasterDetailRefreshViolations(
  sources: Record<string, string>,
): string[] {
  const violations: string[] = [];

  for (const [filePath, content] of Object.entries(sources)) {
    const baseName = path.basename(filePath);
    if (
      baseName.includes('sub-table') &&
      SUB_TABLE_EXPOSE_REFRESH_PATTERN.test(content)
    ) {
      violations.push(
        `${filePath}: sub-table must not defineExpose({ refresh }). ` +
          'Accept a `refreshKey?: number` prop driven by `useMasterDetailSelection` (`:refresh-key="detailVersion"`) instead.',
      );
    }

    if (
      MASTER_GRID_REFRESH_PATTERN.test(content) &&
      SUB_TABLE_REF_REFRESH_PATTERN.test(content)
    ) {
      violations.push(
        `${filePath}: master page calls gridApi.query()/reload() alongside imperative *SubTableRef.value?.refresh(). ` +
          'This races on delete/return and fetches the deleted ID. Use `useMasterDetailSelection` (`syncFromRows` + `clearIfDeleted` + `:refresh-key="detailVersion"`) instead.',
      );
    }
  }

  return violations;
}

describe('master-detail refresh invariant', () => {
  it('forbids imperative sub-table refresh across all ERP views', () => {
    const currentDir = path.dirname(fileURLToPath(import.meta.url));
    const erpViewsDir = path.resolve(currentDir, '../views/erp');
    const sources: Record<string, string> = {};
    collectVueFiles(erpViewsDir, erpViewsDir, sources);

    expect(Object.keys(sources).length).toBeGreaterThan(0);
    expect(findMasterDetailRefreshViolations(sources)).toEqual([]);
  });

  it('catches the real past owner-supplied-in master-detail refresh race', () => {
    const badSources = {
      'stock/owner-supplied-in/index.vue': `
        function handleRefresh() {
          gridApi.query();
          void itemSubTableRef.value?.refresh();
        }
      `,
      'stock/owner-supplied-in/modules/item-sub-table.vue': `
        defineExpose({ refresh: loadDetail });
      `,
    };

    const violations = findMasterDetailRefreshViolations(badSources);
    expect(violations).toHaveLength(2);
    expect(violations[0]).toContain('useMasterDetailSelection');
    expect(violations[0]).toContain('deleted ID');
    expect(violations[1]).toContain('useMasterDetailSelection');
    expect(violations[1]).toContain(':refresh-key');
  });
});

describe('useMasterDetailSelection', () => {
  it('clears deleted selected row, selects next row, and does not bump detailVersion', async () => {
    const row2 = { id: 2, name: 'B' };
    const setCurrentRow = vi.fn();
    const clearCurrentRow = vi.fn();
    const {
      selectedRow,
      detailVersion,
      selectRow,
      clearIfDeleted,
      syncFromRows,
    } = useMasterDetailSelection<{ id: number; name: string }>();

    selectRow({ id: 1, name: 'A' });
    clearIfDeleted([1]);
    expect(selectedRow.value).toBeUndefined();

    syncFromRows([row2], { setCurrentRow, clearCurrentRow });
    await nextTick();

    expect(selectedRow.value).toEqual(row2);
    expect(detailVersion.value).toBe(0);
    expect(setCurrentRow).toHaveBeenCalledWith(row2);
    expect(clearCurrentRow).not.toHaveBeenCalled();
  });

  it('clears selection and grid current row when deleting the last row', async () => {
    const setCurrentRow = vi.fn();
    const clearCurrentRow = vi.fn();
    const {
      selectedRow,
      detailVersion,
      selectRow,
      clearIfDeleted,
      syncFromRows,
    } = useMasterDetailSelection<{ id: number; name: string }>();

    selectRow({ id: 1, name: 'A' });
    clearIfDeleted([1]);
    syncFromRows([], { setCurrentRow, clearCurrentRow });
    await nextTick();

    expect(selectedRow.value).toBeUndefined();
    expect(detailVersion.value).toBe(0);
    expect(clearCurrentRow).toHaveBeenCalledTimes(1);
    expect(setCurrentRow).not.toHaveBeenCalled();
  });

  it('still falls back without bumping detailVersion if selected row vanished during reload', async () => {
    const row2 = { id: 2, name: 'B' };
    const setCurrentRow = vi.fn();
    const { selectedRow, detailVersion, selectRow, syncFromRows } =
      useMasterDetailSelection<{ id: number; name: string }>();

    selectRow({ id: 1, name: 'A' });
    syncFromRows([row2], { setCurrentRow });
    await nextTick();

    expect(selectedRow.value).toEqual(row2);
    expect(detailVersion.value).toBe(0);
    expect(setCurrentRow).toHaveBeenCalledWith(row2);

    syncFromRows([], { setCurrentRow });
    await nextTick();
    expect(selectedRow.value).toBeUndefined();
    expect(detailVersion.value).toBe(0);
  });

  it('updates selectedRow and bumps detailVersion when the same row survives reload', async () => {
    const updatedRow1 = { id: 1, name: 'A-updated' };
    const setCurrentRow = vi.fn();
    const { selectedRow, detailVersion, selectRow, syncFromRows } =
      useMasterDetailSelection<{ id: number; name: string }>();

    selectRow({ id: 1, name: 'A' });
    syncFromRows([updatedRow1], { setCurrentRow });
    await nextTick();

    expect(selectedRow.value).toEqual(updatedRow1);
    expect(detailVersion.value).toBe(1);
    expect(setCurrentRow).toHaveBeenCalledWith(updatedRow1);
  });
});
