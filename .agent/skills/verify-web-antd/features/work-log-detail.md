# Work log detail

工单详情 (`/erp/labor/work-log-detail`) lets a user inspect work logs by stage, confirm a pending log into the project payroll for the work log's month, and return a confirmed log to draft while removing its now-empty draft payroll and unlocking the daily attendance record.

## Sub-features

- `worklog-stages` shows the `待确认`, `待发工资`, `已进工资`, and `全部` stage tabs.
- `worklog-fixture-inspect` selects seed fixture `WGVERIFY-WL-20261110` and shows its description fields and two item rows.
- `worklog-target-resolve` uses the `2026-11-09` work log created by `daily-record` when present, otherwise falls back to the seed fixture `WGVERIFY-WL-20261110` (`2026-11-10`).
- `worklog-confirm` confirms the target, sets status 10 and `confirmTime`, creates one draft project payroll for `2026-11` / `PROJECT` / `900001`, and links every target work-log item to that payroll.
- `worklog-return` returns the confirmed log to draft (`status 0`), clears `confirmTime`, clears item `payrollId`, logically deletes the draft payroll when that leaves it empty, and moves the row back to `待确认` as `草稿`.
- `worklog-daily-unlock` verifies that returning the resolved target log leaves `每日考勤餐费` editable with `考勤：草稿（可编辑）` on its work date.
- `worklog-readback` checks API and SQL side effects for both confirm and return.

## How to get to it (user POV)

- Log in, expand `ERP 系统` → `劳务管理`, and choose `工单详情` (`/erp/labor/work-log-detail`).
- From `每日考勤餐费`, after saving/locking attendance, choose `前往工单详情` (or `前往工单详情确认/退回`), which opens `/erp/labor/work-log-detail`.
- In the master pane, switch stages with the segmented control, filter with the search form (`projectId` / `workDateRange`), use the toolbar `工资单` shortcut (`/erp/finance/payable-hub?tab=payroll`), click a work-log row to load its detail below (including optional attachment preview bar), and use `确认` or `退回修改` in the detail area (or row dropdown `删除` for drafts with `erp:work-log:delete`). `Driving it with Playwright` does not exercise the search form, `工资单` shortcut, attachment preview, draft `删除`, or `待发工资`/`全部` stage filtering.

## Driving it with Playwright

Preconditions:

- A ready fresh run (`launch` + `doctor`, or `prove`) with deterministic seed; user logged in through the real login page; AI dock collapsed.
- Seed `WGVERIFY-WL-20261110` (id `9001002`) is in `待确认` (status 5) with total `470.00`, weather `多云`, and items `验收甲` (`200.00`) and `验收乙` (`270.00`).
- When run as part of `--feature all`, `daily-record` has already created a `2026-11-09` work log with status 5 and total `435.00`; `work-log-detail` prefers that log as its confirm/return target. When run standalone, no `2026-11-09` log exists and the seed fixture is the target.
- No `erp_payroll` rows and no work-log item `payroll_id` values exist in a fresh run.
- Run the journey with `node .agent/skills/verify-web-antd/scripts/verify.mjs drive --run-id <run-id> --feature work-log-detail` (or `--feature all`).

- **Open the page and stages.** Navigate through the sidebar to `a[href="/erp/labor/work-log-detail"]`. The path is `/erp/labor/work-log-detail`, `.work-log-master-pane` is visible, and the stage segmented control contains `待确认`, `待发工资`, `已进工资`, and `全部`.
- **Inspect the fixture row.** Wait for a `.vxe-table--main-wrapper .vxe-body--row` containing `WGVERIFY-WL-20261110`; its text includes `470.00` and `待确认`. Click that row. The detail area after `.work-log-detail-divider` shows `记工明细（WGVERIFY-WL-20261110）`, `验收甲`, `验收乙`, and `待确认`. Read the bordered descriptions: `记工单号` = `WGVERIFY-WL-20261110`, `记工日期` = `2026-11-10`, `天气` = `多云`, `合计金额` = `470.00`, `状态` = `待确认`. The item grid has 2 `vxe-body--row` entries and includes `验收甲`, `验收乙`, `200.00`, and `270.00`. Capture `screenshots/work-log-detail-fixture.png`.
- **Resolve the target.** Query `GET /admin-api/erp/work-log/get-by-date?projectId=900001&workDate=2026-11-09`. If it returns a log with status `0` or `5`, that is the target (`source: daily-record-created-2026-11-09`); otherwise use `GET /admin-api/erp/work-log/get?id=9001002` (`source: seed-fixture-2026-11-10`). If the resolved target is not already selected, wait for its row, click it, and verify the detail shows `记工单号` = target number, `状态` = `草稿` (for status `0`) or `待确认` (for status `5`), and `合计金额` = target total formatted to 2 decimals. Record the target in `drive.json` `apiReadbacks.workLogTarget`.
- **Confirm into payroll.** In the detail area, click the primary button whose text matches `/确\s*认/`. Confirm the popconfirm titled `确认要确认记工单 <target.no> 吗？确认后将自动并入当月项目工资单。` with its primary button. The toast reads `记工单确认成功，可在工资单生成月工资` and the target row disappears from `待确认`. API `GET /admin-api/erp/work-log/get?id=<target.id>` returns `status: 10`, a set `confirmTime`, and every item with `payrollId > 0`. SQL finds exactly 1 active `erp_payroll` row for `period_ym = '2026-11'`, `scope_type = 'PROJECT'`, `scope_id = 900001`: `status: 0` (DRAFT), `totalGrossAmount` equal to the target total, and all target work-log items have `payroll_id` equal to that payroll id. `GET /admin-api/erp/payroll/page?periodYm=2026-11&scopeType=PROJECT&scopeId=900001&pageNo=1&pageSize=20` reports `total: 1` and the same gross.
- **Check the `已进工资` stage.** Click the segmented item `已进工资`; wait for the target row to appear with `已确认`, click it, and verify the detail contains `已进工资单`, `状态` = `已确认`, and a non-`-` `确认时间`. Capture `screenshots/work-log-detail-in-payroll.png`.
- **Return to draft.** Click the detail button matching `/退回修改/`. Confirm the popconfirm titled `确认要退回记工单 <target.no> 吗？将从工资单撤回并解锁「每日签到」修改。`. The toast reads `已从工资单撤回并退回「每日签到」，可继续修改` and the target row disappears from the current stage. API get returns `status: 0`, no `confirmTime`, and every item `payrollId` null/0. SQL shows 0 active rows (`deleted = 0`) in the `2026-11` / `PROJECT` / `900001` payroll query and all target work-log items have `payroll_id IS NULL`. Click `待确认`; the target row reappears with `草稿`; click it and verify `状态` = `草稿`, `确认时间` = `-`, and detail text includes `未进工资单`. Capture `screenshots/work-log-detail-returned.png`.
- **Verify daily-record unlock.** Navigate via the sidebar to `/erp/labor/daily-record`, wait for `.daily-record-page` and the default project. Click the `考勤` segmented item, then commit the resolved target date in `.daily-record-page .ant-picker input` (when already selected, the helper bounces to another date first). Wait for 3 rows and text `考勤：草稿（可编辑）`. The exact `保存并锁定` button is enabled and `验收甲`'s row has no `.ant-select-disabled`. Capture `screenshots/work-log-detail-daily-record-unlocked.png`.
- **Inspect evidence.** `drive.json` records `results["work-log-detail"].apiReadbacks.workLogTarget`, `results["work-log-detail"].dbChecks.payrollAfterConfirm`, and `results["work-log-detail"].dbChecks.payrollAfterReturn`.

## Gotchas

- Stage semantics depend on status and payroll linkage: `待确认` contains both draft (`0`) and submitted (`5`); `待发工资` contains confirmed logs with no item `payroll_id`; `已进工资` contains confirmed logs with at least one linked `payroll_id`. Because `useVbenVxeGrid` opens unfiltered across all projects, fresh seed's `待发工资` shows **3** confirmed fixtures (`2026-11-02`, `2026-11-11` on `900001`, and `2026-12-31` on `900003`), not `已进工资`.
- After confirming, the target disappears from `待确认` and appears in `已进工资`. After returning, it disappears from `已进工资` and reappears in `待确认` with status text `草稿` (not `待确认`). Switch stages and wait for row presence/absence; do not assume the row vanished permanently.
- Cross-feature coverage differs by invocation: `--feature all` runs `daily-record` before `work-log-detail`, so the target is the generated `2026-11-09` log and the daily-record unlock check proves real cross-feature behavior. Standalone `work-log-detail` targets seed fixture `WGVERIFY-WL-20261110` (`2026-11-10`) and proves the same unlock flow on that date. Report which path was actually exercised.
- `daily-record` is cached by Vben tabs. Returning to it via the sidebar after a work-log return can show stale locked state because the attendance load key has not changed. Switch to `考勤` first and bounce the date (or reload) to force a fresh `get-by-date` request.
- Confirm and return update the master grid and detail asynchronously. Wait for the row to disappear and for the fresh API status before switching stages or clicking the next action.
- Popconfirm copy embeds the dynamic work-log number. Read `target.no` from the API/row and expect the same number; never hardcode a generated `WG2026...` value.
- Use the detail-area `退回修改` button after selecting a confirmed row. A fixed-right row `退回` action also exists; mixing it with the detail button can target the wrong cloned row.
- Fresh seed has no payroll rows, and confirmed fixtures have null item `payroll_id`. Confirm creates a DRAFT payroll; return logically deletes it only when no other `erp_payroll_item` rows remain (including salary-reimburse items). If another item still links to the payroll, it is retained and its total is recalculated. Running against an instance with earlier confirmations changes the expected payroll count, so use a fresh run ID for the exact `1`/`0` assertions.
- Bordered Ant Design `Descriptions` puts labels and values in sibling cells; read `.ant-descriptions-item-label` and its following `.ant-descriptions-item-content` rather than concatenating the whole block.
