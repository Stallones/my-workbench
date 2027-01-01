# Work log detail

工单详情 (`/erp/labor/work-log-detail`) inspects work logs by stage, confirms pending logs into the month's unified company merged draft payroll (V86: `scope_type = 'ALL'`, `scope_id IS NULL`), and returns confirmed logs to draft while removing empty merged items/allocs/draft payroll and unlocking `每日考勤餐费`.

## Sub-features

- `worklog-stages` — `待确认` (status 0/5), `待发工资` (confirmed, unlinked), `已进工资` (confirmed, linked), `全部`.
- `worklog-fixture-inspect` — selects `WGVERIFY-WL-20261110` (`470.00`, 2 items).
- `worklog-target-resolve` — prefers `2026-11-09` created by `daily-record`, else seed `9001002` (`2026-11-10`).
- `worklog-confirm` — confirms into `2026-11` `ALL` merged draft payroll; verifies `erp_payroll_item` (`project_id IS NULL`) and `erp_payroll_item_alloc` (`project_id = 900001`, `source_kind = 'WORK_LOG'`).
- `worklog-return` — withdraws `WORK_LOG` alloc, resets status `0`, clears `confirmTime` & `payrollId`, deletes empty draft payroll when no `MONTHLY` workers or other items remain.
- `worklog-daily-unlock` — verifies `每日考勤餐费` unlocks (`考勤：草稿（可编辑）`) on target date.

## How to get to it (user POV)

- Sidebar: `ERP 系统` → `劳务管理` → `工单详情` (`/erp/labor/work-log-detail`).
- From `每日考勤餐费`: `前往工单详情` (or `前往工单详情确认/退回`).
- Toolbar `工资单` jumps to `/erp/finance/payable-hub?tab=payroll`.

## Driving it with Playwright

Preconditions: fresh ready run (`drive --feature work-log-detail` or `all` after `daily-record`); AI dock collapsed; no pre-existing `erp_payroll` rows or active `MONTHLY` workers in seed.

- Run `node .agent/skills/verify-web-antd/scripts/verify.mjs drive --run-id <run-id> --feature work-log-detail` (implemented in `scripts/drive.mjs#driveWorkLogDetail`).
- Covers: stage tabs, inspecting `WGVERIFY-WL-20261110`, resolving target (`2026-11-09` vs `9001002`), detail `确认` (popconfirm `...当月公司合并工资单。`, toast `记工单确认成功，可在工资单生成月工资`), SQL/API checks on `erp_payroll` (`scope_type='ALL'`, `scope_id IS NULL`), `erp_payroll_item` (`project_id IS NULL`), `erp_payroll_item_alloc` (`source_kind='WORK_LOG'`), `payroll/page?periodYm=2026-11&scopeType=ALL`, `已进工资` view, detail `退回修改` (asserts cleared `payrollId`, 0 active payrolls/allocs), `待确认` draft reappearance, and `每日考勤餐费` unlock check.
- Uncovered: search form filters, `工资单` shortcut, attachment preview, draft `删除`, `待发工资`/`全部` filtering, and active `MONTHLY` worker retention on return.

## Gotchas

- **V86 merged payroll**: `confirmWorkLog` no longer creates `PROJECT`/`900001` payrolls; it merges into the month's single `ALL` draft (`scope_id IS NULL`) and auto-includes any active `MONTHLY` workers (`default_monthly_salary > 0`). In fresh `seed.sql` all workers default to `DAILY`, so return deletes the empty draft; if a `MONTHLY` worker exists, the draft is retained.
- Stage transitions remove the target from the current tab; switch tabs (`已进工资` / `待确认`) and wait for row presence/absence.
- Fresh seed's `待发工资` shows 3 confirmed fixtures across projects (`900001` + `900003`) because the grid opens unfiltered.
- Always click detail-area `退回修改` (not the fixed-right row `退回`) after selecting the row.
- Returning to `daily-record` via sidebar hits Vben tab cache; switch to `考勤` and bounce the date to force a fresh `get-by-date`.
