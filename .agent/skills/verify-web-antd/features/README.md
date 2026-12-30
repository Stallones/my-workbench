# Web-antd verification map

This directory is the maintained source for verifying user-facing ERP overview, labor, finance account/transfer, purchase multi-proof, and backup console flows in `frontend/apps/web-antd`. Read this index before driving, then use the matching feature file as the recipe. All flows run against the real local Spring Boot API, PostgreSQL, and Redis launched by `.agent/skills/verify-web-antd/scripts/verify.mjs`.

## Baseline preconditions

- Start a fresh isolated run with `node .agent/skills/verify-web-antd/scripts/verify.mjs launch --run-id <run-id>` (or `prove`); a run is driveable only when `run.json` has `status: "ready"` and `doctor` reports `ok: true`.
- Use a unique run ID; `launch` refuses to reuse an existing `.local/verification/<run-id>/run.json`.
- The run uses its own PostgreSQL and Redis containers, backend on a free `127.0.0.1` port, and Vite dev server on a free `127.0.0.1` port. Nothing connects to production or shared containers.
- Credentials come from `VERIFY_USERNAME` / `VERIFY_PASSWORD` or `frontend/apps/web-antd/.env.development`; real login must have all `REQUIRED_PERMISSIONS` from `.agent/skills/verify-web-antd/scripts/lib.mjs` (statistics, project, stock, payment, account, account transfer, fund ledger, supplier, warehouse, purchase catalog/order/in/return, backup, ai-mcp-log, `ai-agent:chat`, matrix, daily labor, meal record query/create/update/delete/confirm/unconfirm, payable query/return, payroll, project cost, work log query/create/update/confirm/void).
- The deterministic seed (`scripts/seed.sql`) also switches `infra_file_config` `id=4` (`DBFileClientConfig`) to master with `domain=""` (enabling real same-origin binary image uploads without MinIO) and creates baseline master rows: warehouse `900001` (`验收一号现场仓`), `erp_project_warehouse` binding it as default for `900001`, supplier `900001` (`验收建材供应商`, `MATERIAL`), and account `900001` (`验收建行基准户`, `PUBLIC`, `ACC-VERIFY-001`).
- The deterministic seed (`scripts/seed.sql`) creates:
  - Projects: `900001` `验收项目 2026年11月` (default, `2026-11-01` to `2026-11-30`), `900002` `验收空项目 2026年11月`, and `900003` `验收整月项目 2026年12月` (`2026-12-01` to `2026-12-31`, 31-day layout fixture).
  - Workers: `验收甲` (`900101`, daily wage 300), `验收乙` (`900102`, 270), `验收丙` (`900103`, 240), `验收丁` (`900104`, left before November), `验收戊` (`900105`, enters `2026-11-12`), and `验收全月` (`900106`, enters `2026-12-01`).
  - Work logs: `WGVERIFY-WL-20261102` (confirmed, 300.00), `WGVERIFY-WL-20261110` (submitted/pending, 470.00), `WGVERIFY-WL-20261111` (confirmed leave, 0.00), and `WGVERIFY-WL-20261231` (confirmed full-month layout anchor, 300.00).
  - Meal records: `WGVERIFY-CF-20261102-L` (confirmed lunch, 20.00), `WGVERIFY-CF-20261102-D` (draft dinner, 50.00), `WGVERIFY-CF-20261110-L` (draft lunch, 66.00), and `WGVERIFY-CF-20261111-D` (confirmed dinner, 50.00).
- Seed row counts must remain exact: projects `3`, workers `6`, work logs `4`, work-log items `5`, meal records `4`, meal items `6`, warehouses `1`, project warehouses `1`, suppliers `1`, accounts `1`, default projects `1`, and `infra_file_config` master row `id=4` (`1`).
- The fresh seed intentionally has no `erp_project_cost` rows for the confirmed meal fixtures and no `erp_payroll` rows. Cost rows and payrolls are created only by the confirm actions under test.
- The fresh seed has no work log or meal record on `2026-11-09`; `daily-record` creates them.
- Each run uses a headless Chromium context at 1440×900, locale `zh-CN`, timezone `Asia/Shanghai`. The right-hand AI dock is open by default; collapse it with `button[aria-label="收起"]` before driving.

## Driving conventions

- Invoke whole journeys through `node .agent/skills/verify-web-antd/scripts/verify.mjs drive --run-id <run-id> --feature <name|all>` or `prove`. The feature files below name the exact Playwright locators and observable results implemented in `.agent/skills/verify-web-antd/scripts/drive.mjs`.
- Navigate through the real UI. Login uses `input[placeholder="请输入用户名"]`, `input[placeholder="请输入密码"]`, and `button[aria-label="login"]`. Sidebar navigation starts under `[data-layout-region="sidebar"]`, expands `ERP 系统` → `劳务管理` if needed, and clicks `a[href="/erp/labor/..."]`.
- Prefer stable handles: route paths, ARIA labels, exact visible button text (`exactMatcher`), `div[role="dialog"]`, `.ant-segmented-item`, `.ant-select-dropdown:visible`, `.ant-popconfirm:not(.ant-popover-hidden)`, and `.ant-message-notice`.
- VXE tables render separate main and fixed-right wrappers. Data and status text live in `.vxe-table--main-wrapper .vxe-body--row`; action buttons live in `.vxe-table--fixed-right-wrapper .vxe-body--row`. Match rows by index from the main wrapper before clicking an action in the fixed-right wrapper; do not look for action labels in the main row text. In tabbed pages such as `meal-record`, scope table locators to `.ant-tabs-tabpane-active` so hidden tabs do not match.
- Ant Design popconfirms and toasts are asynchronous. Scope selectors to the visible popover/notice and assert the exact copy before confirming. For drawers (`div[role="dialog"].z-popup`), close with the `取 消` button rather than assuming Escape closes them.
- Wait for real signals: `waitForResponse` for `get-by-date` requests, row presence/absence, loading spinners gone, exact tags/toasts, and API readbacks. Do not replace data waits with fixed sleeps.
- API calls (`apiGet`) and PostgreSQL queries (`dbQuery`) are read-only readbacks. Mutations must go through the UI; the only direct database write is the deterministic fixture seed at launch.
- Vben keeps open tabs alive. Returning to a route through the sidebar can reuse cached component state instead of re-fetching. When a recipe needs fresh state after a cross-tab mutation, force a reload using UI actions (for example switch task and bounce the date) or a browser reload rather than assuming sidebar navigation refreshed it.
- Start every recipe from the baseline state unless its preconditions say otherwise. Use a fresh run ID for a clean proof; `seed --run-id <id>` upserts fixtures but does not undo confirm/return mutations.

## Proof and skip reporting

- Full proof command:

```bash
node .agent/skills/verify-web-antd/scripts/verify.mjs prove --run-id proof-20261216-01 --feature all
```

- Proof captures the real action and resulting state, not only a final screen:
  - UI action plus screenshot under `.local/verification/<run-id>/screenshots/`.
  - Toast/tag/row/status assertions in `drive.json` `checks`.
  - Read-only API readback in `drive.json` `apiReadbacks`.
  - PostgreSQL side effects in `drive.json` `dbChecks`.
- `prove` runs `launch` → `doctor` → `drive` → `cleanup` and always attempts cleanup in `finally`. It writes `proof.json` only after checking required evidence files are non-empty, at least one screenshot exists, and `run.json` is `stopped`.
- Report exact commands run, `proof.json`/`cleanup.json` outcome, any failed check with its `actual`/`expected` text, and any skipped path with the unmet precondition. Do not report a feature or entry path as verified through a different route.
- If a journey finds a new product defect, keep the assertion honest: record it in `drive.json` `knownProductIssues` (currently empty) and report it; do not weaken the journey or edit app source from the verification skill.
- `--skip-build` reuses a prebuilt backend jar and records `build.skipped: true`; use a full proof without `--skip-build` for final backend verification.

## Feature entry contract

Each feature file starts with an H1 title and one paragraph describing the user-visible behavior. It then uses exactly four H2 sections in this order:

1. `Sub-features` lists short IDs with one line for each behavior.
2. `How to get to it (user POV)` lists every user entry point.
3. `Driving it with Playwright` starts with `Preconditions:` and uses labeled bullets that pair each user action with exact selectors/commands and observable results.
4. `Gotchas` lists traps that can waste or invalidate a verification run.

## Features

- [ERP overview and AI assistant context](./erp-home.md) — KPI cards, split todo inbox (finance redline vs business/AI), zero-count toggle, project filter toggle, stock/quick-entry cards, and AI dock live context/route quick prompts (no LLM required).
- [Attendance and meal matrix](./attendance-meal-matrix.md) — five amount-free summary cards, two-row color-coded cells, detail dialog, search, filters, empty project, month bounds, 31-day no-horizontal-scroll layout, and API readback.
- [Meal ledger](./meal-record.md) — two-tab ledger (`餐费明细` and `餐费汇总单`), numeric column alignment/`tabular-nums`/no-`¥` check, item/settlement drawers, `编辑` navigation into daily record, confirm into `CFHZ` meal settlement + `MEAL_SETTLEMENT` project cost, and `去应付台账` return via `/erp/finance/payable-hub?tab=payable` modal with cost reversal and soft-delete.
- [Daily attendance and meal record](./daily-record.md) — date-based attendance entry and lock, `前往工单详情` navigation, lunch draft save (status 0, 0 project cost rows), `删除草稿` visibility, and `前往餐费台账` navigation.
- [Work log detail](./work-log-detail.md) — stage views, fixture detail, confirm into draft project payroll, return to draft with payroll removal, and daily-record unlock.
- [Settlement accounts and bank transfers](./finance-account.md) — V79 bank archive validation (public/private), opening balance, cross-bank transfer with fee & PNG receipt upload, frozen bank snapshots, ledger decomposition, and transfer withdrawal.
- [Purchase multi-image proof attachments](./purchase-proof.md) — order payment-proof guard, 2+2 multi-image upload, approval into purchase-in with inherited proofs, purchase-in approval, and purchase-return inheritance + 3rd upload.
- [Data backup and mirror sync](./ai-backup.md) — `/ai/backup` fail-closed state (`featureEnabled=false`, runner isolated), lazy `/status` mount, locked controls, `1031123000` API checks, and super-admin-only RBAC.
- Cross-feature order: `erp-home` runs first on the untouched seed; `daily-record` must run before `work-log-detail` for `work-log-detail` to exercise the `2026-11-09` created log (standalone `work-log-detail` exercises seed fixture `WGVERIFY-WL-20261110` on `2026-11-10`); `purchase-proof` runs after `erp-home` because approving purchase-in writes stock, project cost, and overview KPIs.
