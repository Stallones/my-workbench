# ERP overview and AI assistant context

概览 (`/erp/home`) is the default ERP action workbench: four KPI cards, a split todo inbox (finance redline vs business/AI), two charts (`近 7 天出勤人数趋势`, `近 6 个月采购入库`), an active/not-started `PROJECT` table with a local-only single-project filter (decoupled from `useErpProjectStore`), stock counts, quick entries, and the collapsible right-hand AI assistant dock.

## Sub-features

- `home-kpi` — `在建项目`, `今日出勤`, `本月采购入库`, `本月每日计量产值` (V85 excludes `OVERHEAD` from project counts and table rows).
- `home-todo-inbox` — separates `待人工确认（财务红线）` and `业务待办与 AI 待复核`; collapses zero-count items behind `展开全部（N）` / `收起零项`.
- `home-project-filter` — defaults to all projects; toggling via header `Select` or clicking a project row adds `(已筛选)` and switches purchase chart title to `近 6 个月采购入库（全部项目）`.
- `home-stock-and-entries` — `甲供有货品项`, `自购有货品项`, `快捷入口`, and 7-day attendance trend.
- `ai-context-and-prompts` — tracks `useErpProjectStore` (default `900001`), shows live route/project context with `附带当前页上下文` checked, swaps prompts on route change, and fills image prompts without auto-sending.

## How to get to it (user POV)

- Default landing page after login, or sidebar `ERP 系统` → `概览` (`/erp/home`).
- AI dock toggle: `button[aria-label="展开 ERP AI 对话助手"]` / `button[aria-label="收起"]`.

## Driving it with Playwright

Preconditions: fresh ready run with zero prior mutations (`erp-home` runs first in `--feature all`).

- Run `node .agent/skills/verify-web-antd/scripts/verify.mjs drive --run-id <run-id> --feature erp-home` (implemented in `scripts/drive.mjs#driveErpHome`).
- Covers: API `overview/summary` readbacks, initial all-projects KPIs (`todayAttendance`/`workerActive` matched dynamically; project count `3` excludes V85 `OVERHEAD`, amounts `¥0.00`), split todo inbox + zero-count toggle, 3 `PROJECT` rows + row-click filter toggle (`900001` → `900002` → clear), stock/quick-entry section presence, and AI dock context/prompt swap on navigation to `/erp/labor/daily-record` (image prompt fill-without-send, no LLM called).
- Uncovered: header `Select` dropdown, 7-day chart assertions, KPI/quick-entry navigation clicks, and stock numeric counts.

## Gotchas

- **V85 `OVERHEAD` row**: `erp_project` now has 4 active rows (3 `PROJECT` + built-in `PRJ-OVERHEAD`), but `ErpOverviewMapper.xml` excludes `OVERHEAD` from KPIs and `未开工与在建项目`. Unfiltered `getProjectSimpleList()` in the AI dock dropdown includes `公司（公共费用）`, though `ck_erp_project_overhead_not_default` keeps `900001` as default.
- **V86 payroll note**: `ErpOverviewMapper.xml` counts `PAYROLL_DRAFT` by `scope_type='PROJECT'` in single-project mode and surfaces `ALL` merged drafts via `PAYROLL_DRAFT_EXTRA_GLOBAL` hint.
- `/erp/home` never reads/writes `useErpProjectStore`; the AI dock does. Do not expect them coupled on load.
- Keep the AI dock open for the `/erp/home` → `/erp/labor/daily-record` check, then collapse it so `attendance-meal-matrix` gets full 1440px width.
- `erp-home` must run before `daily-record`/`meal-record`/`purchase-proof`.
