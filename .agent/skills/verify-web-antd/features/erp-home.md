# ERP overview and AI assistant context

概览 (`/erp/home`) is the default action workbench for `frontend/apps/web-antd`. It displays KPI counters, a split todo inbox (finance redline vs business/AI review), two charts (`近 7 天出勤人数趋势` and `近 6 个月采购入库`), an active/not-started project table with a local-only single-project filter (decoupled from `useErpProjectStore`, defaulting to all projects), stock summary counts, quick entries, and the right-hand AI assistant dock's live route/project context bar (which still tracks `useErpProjectStore`) and route-aware quick prompts.

## Sub-features

- `home-kpi` renders four KPI cards (`在建项目`, `今日出勤`, `本月采购入库`, `本月每日计量产值`) matching `GET /admin-api/erp/overview/summary`.
- `home-todo-inbox` separates `待人工确认（财务红线）` and `业务待办与 AI 待复核`, hides zero-count items by default, and toggles them via `展开全部（N）` / `收起零项`.
- `home-project-filter` initializes to all projects (`selectedProjectId = undefined`, no `(已筛选)` badge, chart title `近 6 个月采购入库`); filtering can be toggled via either the header `Select` (`筛选项目：`) or clicking a project row button in `未开工与在建项目`, adding `(已筛选)` and changing the purchase chart title to `近 6 个月采购入库（全部项目）`. Filtering to `验收空项目 2026年11月` hides `记工单待确认`; clicking the selected row again clears back to all projects.
- `home-stock-and-entries` renders `库存概览` (`甲供有货品项`, `自购有货品项`) and permission-gated `快捷入口`, alongside `近 7 天出勤人数趋势`.
- `ai-context-and-prompts` expands `[data-layout-region="ai-assistant-dock"]`, asserts `当前上下文：验收项目 2026年11月 · 概览` (from `useErpProjectStore` default `900001`) with `附带当前页上下文` checked by default, switches to `每日考勤餐费` prompts (`核对考勤餐费`, `登记今日打卡(带图)`) upon navigating to `/erp/labor/daily-record`, and verifies clicking the image prompt fills the textarea with an upload hint without auto-sending.

## How to get to it (user POV)

- Log in through the real login page; `/erp/home` is the default landing route (or click `概览` at `a[href="/erp/home"]` under `ERP 系统` in the sidebar).
- Filter by project using either the header `Select` (`筛选项目：`, placeholder `全部项目`, clearable) or by clicking any project row button in `未开工与在建项目`; click the already-selected row again to return to all projects.
- Expand/collapse the right-hand AI assistant dock with `button[aria-label="展开 ERP AI 对话助手"]` and `button[aria-label="收起"]`.

## Driving it with Playwright

Preconditions:

- A ready fresh run (`launch` + `doctor`, or `prove`) with deterministic seed and no prior mutations.
- User logged in with `REQUIRED_PERMISSIONS` (including `erp:statistics:query`, `erp:project:query`, `erp:work-log:query`, `erp:stock:query`, `erp:payment:query`, `erp:ai-mcp-log:query`, and `erp:ai-agent:chat`).
- Fresh seed has 3 active projects (`900001` default, `900002` empty, `900003` full-month), 5 active workers (`900104` left/disabled status `10`, not `20`), 1 pending work log (`WGVERIFY-WL-20261110` on `900001`), and 0 stock/purchase/measurement/finance pending rows.
- Run with `node .agent/skills/verify-web-antd/scripts/verify.mjs drive --run-id <run-id> --feature erp-home` (or `--feature all`, where `erp-home` runs first).

- **Coverage boundary.** Drives initial all-projects overview, zero-count todo expand/collapse, project-table row filter toggling, stock/quick-entry section presence, and AI dock context/route-prompt switching. Does not drive the header `Select` dropdown, `近 7 天出勤人数趋势` chart assertions, KPI/quick-entry navigation clicks, or stock numeric counts.
- **Open overview and read APIs.** Read `GET /admin-api/erp/overview/summary?projectId=900001` and `GET /admin-api/erp/overview/summary` (stored under `apiReadbacks.overviewDefault` and `apiReadbacks.overviewAll`). Collapse the AI dock if already on `/erp/home`. Wait for `h1` `概览`, `table button` containing `验收项目 2026年11月`, `近 6 个月采购入库`, and `记工单待确认`, with no `(已筛选)` badge and no `近 6 个月采购入库（全部项目）` suffix.
- **Check KPI cards and split todo inbox.** Compare initial KPIs against `overviewAll.kpi`: assert `在建项目 3` (`共 3 个，未开工 0 个`), `今日出勤 <api> 人` (`在职工人 <api> 人`), `本月采购入库 ¥0.00`, `本月每日计量产值 ¥0.00`. Scope to the `待人工确认（财务红线）` column (`h3` ancestor `div[2]`) and confirm `当前无待处理项`; confirm `业务待办与 AI 待复核` shows `记工单待确认` with tag `1`.
- **Toggle zero-count todos.** Click `展开全部（` button, confirm `收起零项`, `付款待审批/过账`, and `AI 录入待复核` become visible, then click `收起零项` to restore compact view.
- **Check project table, stock cards, and quick entries.** Confirm all three seeded projects appear, no `(已筛选)` badge or `（全部项目）` chart suffix renders on entry, and `近 6 个月采购入库`, `甲供有货品项`, `自购有货品项`, and `快捷入口` render. Capture `screenshots/erp-home-overview.png`.
- **Exercise project filter toggle.** Click `验收项目 2026年11月` in the project table; confirm `(已筛选)` appears on that row, chart title changes to `近 6 个月采购入库（全部项目）`, and `记工单待确认` remains visible (matches `overviewDefault` `WORK_LOG_PENDING === 1`). Read `GET /admin-api/erp/overview/summary?projectId=900002` (`WORK_LOG_PENDING === 0`, stored under `apiReadbacks.overviewEmpty`). Click `验收空项目 2026年11月` in the table; confirm `(已筛选)` moves to it and `记工单待确认` disappears. Click it again to clear the filter back to all projects; confirm `(已筛选)` and `（全部项目）` disappear and `记工单待确认` returns.
- **Check AI assistant context bar and route-aware quick prompts.** Expand the AI dock via `button[aria-label="展开 ERP AI 对话助手"]`. Assert `当前上下文：验收项目 2026年11月 · 概览`, `附带当前页上下文` checked, and default prompts `在建项目概况` and `我的待办指引` visible. Capture `screenshots/erp-home-ai-context.png`. Navigate via sidebar to `/erp/labor/daily-record` while keeping the dock open and wait for `.daily-record-page`; assert context updates to `每日考勤餐费` and prompts switch to `核对考勤餐费` and `登记今日打卡(带图)`. Click `登记今日打卡(带图)`; assert textarea value is `请按默认流程登记今日打卡` and upload hint `请粘贴或点击回形针上传今日打卡合照后再发送` appears. Dismiss the hint (`button[aria-label="关闭图片提示"]`), clear textarea, and collapse the dock so subsequent features start collapsed.

## Gotchas

- `erp-home` must run before `daily-record` and `meal-record` on a shared instance: those features create/confirm records that change todo and KPI counts.
- No LLM endpoint is called by this journey; it verifies the dock's context summary, checkbox default, route-prompt switching, and image-prompt fill-without-send contract only.
- `/erp/home` never reads or writes `useErpProjectStore` (it always mounts unfiltered on all projects), whereas `AiAssistantPanel` still initializes its own context project from `useErpProjectStore` (ledger default `900001`). Do not expect the overview filter and the AI dock project to be coupled on initial load.
- Always keep the AI dock open during the `/erp/home` → `/erp/labor/daily-record` check (`navigateViaSidebar(..., { keepAiDock: true })`), then collapse it afterward so `attendance-meal-matrix` gets the full 1440×900 width for its 31-day no-horizontal-scroll check.
- `WORK_LOG_PENDING` uses the actual seed row (`status = 5`); `验收丁` (`900104`) has worker `status = 10` (left), so `WORKER_DISABLED` (`status = 20`) stays `0` and `workerActive` (`status = 0`) is `5`.
