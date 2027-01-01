# Meal ledger

餐费台账 (`/erp/labor/meal-record`) is a two-tab ledger (`餐费明细` and `餐费汇总单`). It links draft rows to `/erp/labor/daily-record?task=meal`, opens item/settlement detail drawers from document numbers, confirms meals into `CFHZ` settlements (`MEAL_SETTLEMENT` project cost), and routes returns through `/erp/finance/payable-hub?tab=payable` with additive cost reversal and soft-delete.

## Sub-features

- `meal-summary` & `meal-rows` — 4 seeded rows (`历史直进` tag for confirmed rows with `settlement_id = NULL`), summary strips, and numeric-column formatting (`餐费总额（元）` / `应付总额（元）`: right-aligned, `tabular-nums`, no `¥` in table cells).
- `meal-detail` — clicking record number opens `餐费记录明细`.
- `meal-entry-link` — fixed-right `编辑` opens `/erp/labor/daily-record` in `meal` mode for that date/type.
- `meal-confirm` — confirms `WGVERIFY-CF-20261110-L` (`66.00`) into `CFHZ` settlement + 1 `MEAL_SETTLEMENT` `erp_project_cost` row (`direction: 1`).
- `meal-settlement-tab` — `餐费汇总单` tab summary, numeric column, and `餐费汇总应付单详情` drawer.
- `meal-settlement-return` — `去应付台账` → filter `餐费` → `退回源单` modal with required `returnReason`; soft-deletes settlement (`deleted = 1`), resets meal record to draft, appends `-66` reversal row (`reversal_of`).

## How to get to it (user POV)

- Sidebar: `ERP 系统` → `劳务管理` → `餐费台账` (`/erp/labor/meal-record`).
- Confirmed rows hand off to `/erp/finance/payable-hub?tab=payable` via `去应付台账` (`erp:payable:return`).

## Driving it with Playwright

Preconditions: fresh ready run before `daily-record` adds a `2026-11-09` draft meal; AI dock collapsed.

- Run `node .agent/skills/verify-web-antd/scripts/verify.mjs drive --run-id <run-id> --feature meal-record` (implemented in `scripts/drive.mjs#driveMealRecord`).
- Covers: `餐费明细` summary/rows/numeric formatting, `编辑` cross-link & return, `餐费记录明细` drawer, `确认` into `CFHZ` settlement + API/SQL `MEAL_SETTLEMENT` cost checks, `餐费汇总单` summary/drawer/numeric formatting, `去应付台账` → `餐费` → `退回源单` (`确 认`, reason `验收退回测试`), post-return draft state, `erp_meal_settlement.deleted = 1`, and additive `-66` cost reversal via SQL + `project-cost/page` API.
- Uncovered: batch multi-row confirm (`批量确认入应付`), dropdown `删除`, `新增登记` shortcut, and `去出纳确认`.

## Gotchas

- `meal-record` keeps visited tab panes mounted; always scope VXE and `ant-descriptions` locators to `.ant-tabs-tabpane-active`. Switching tabs triggers refresh via `handleTabChange` in `meal-record/index.vue`.
- `useVbenVxeGrid` opens unfiltered across all projects unless URL query sets `projectId` (safe on fresh seed because meal records exist only on `900001`).
- V76 posts cost as `source_type = 'MEAL_SETTLEMENT'` (`source_id = settlement.id`), not `MEAL_RECORD`; V77 moved return into `payable-hub` via a reason-required modal (additive reversal, never hard delete).
- `payable-hub?tab=payable` initially loads all payable sources (including `PayrollPayableSource`) before clicking `餐费`, so the backend requires V86 applied.
- Close Vben drawers with `取 消` (not `Escape`).
