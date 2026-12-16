# Daily attendance and meal record

每日考勤餐费 (`/erp/labor/daily-record`) is the date-based entry surface for daily attendance and meal registration. It loads the project roster for a selected date, saves and locks attendance into a pending work log, links to work-log detail, and saves/confirms meals into the meal ledger and project cost.

## Sub-features

- `daily-context` switches project, date, task (`考勤`/`餐费`), and meal type (`中餐`/`晚餐`), and loads the three-worker roster for the date.
- `daily-attendance-fill` records attendance status, weather, and recalculated totals (`¥435.00` for `2026-11-09`).
- `daily-attendance-save` saves and locks attendance, creates a work log with status 5, total 435.00, and locks the attendance controls.
- `daily-work-log-link` follows `前往工单详情` to `/erp/labor/work-log-detail` and shows the saved work log in the list.
- `daily-meal-fill` records lunch unit price, dining state, and portions, with summary `2` diners / `3` portions / `¥66.00`.
- `daily-meal-confirm` saves and confirms lunch, creating a status-10 meal record and one `MEAL_RECORD` project cost row of `66` direction `1`.
- `daily-status-locking` disables the matching save and row controls after attendance locking or meal confirmation, updates the header tags, and exposes `前往工单详情确认/退回` for locked attendance or `反确认回草稿` for a confirmed meal.

## How to get to it (user POV)

- Log in, expand `ERP 系统` → `劳务管理`, and choose `每日考勤餐费` (`/erp/labor/daily-record`).
- From `餐费台账`, choose `去登记页` on a row; the app opens `/erp/labor/daily-record` with `projectId`, `date`, `mealType`, and `task=meal` query parameters. This cross-link is asserted by the `meal-record` journey.
- Use the date picker or calendar to change dates, the task segmented control to switch `考勤`/`餐费`, and the meal type control to switch `中餐`/`晚餐`.
- After attendance is locked, use `前往工单详情` (or `前往工单详情确认/退回`) to open `/erp/labor/work-log-detail`.

## Driving it with Playwright

Preconditions:

- A ready fresh run (`launch` + `doctor`, or `prove`) with deterministic seed and no prior mutation on `2026-11-09`.
- Fresh seed has no work log and no meal record on `2026-11-09`; `验收甲`, `验收乙`, and `验收丙` form the three-worker roster for that date.
- Default project `验收项目 2026年11月` is selected; user logged in through the real login page; AI dock collapsed.
- Run the journey with `node .agent/skills/verify-web-antd/scripts/verify.mjs drive --run-id <run-id> --feature daily-record` (or `--feature all`).

- **Coverage boundary.** This journey drives the default project, date submission, `考勤` → `餐费` task switch, lunch registration/confirmation, and the ordinary `前往工单详情` link. It reads but does not switch the dinner tab; it does not exercise project switching, calendar shortcuts, `保存草稿`, the unsaved-change switch dialog, `反确认回草稿`, or `前往工单详情确认/退回`. The `meal-record` journey owns the cross-link into this page.
- **Open the page.** Navigate via the sidebar to `a[href="/erp/labor/daily-record"]`. The path is `/erp/labor/daily-record`, `.daily-record-page` is visible, and the first `.ant-select` displays `验收项目 2026年11月（默认）`.
- **Select the date.** Fill `.daily-record-page .ant-picker input` with `2026-11-09` and press `Enter`. The driver waits for a successful `/admin-api/erp/work-log/get-by-date` or `/admin-api/erp/construction/meal-record/get-by-date` response for that date, then asserts a committed input value of `2026-11-09` and 3 `.ant-table-tbody tr.ant-table-row` rows for `验收甲`, `验收乙`, and `验收丙`. If the picker already shows the target date, the helper first commits `2026-11-08` and then returns to `2026-11-09` so data is re-fetched.
- **Fill attendance.** For each row, select the first `.ant-select` option: `验收甲` → `全勤` (row shows `300.00`), `验收乙` → `半勤` (row shows `135.00`), `验收丙` → `请假`. Fill `input[placeholder="天气（选填）"]` with `晴`. The summary strip (`.daily-record-page .daily-record-summary`) contains `考勤汇总`, `工人 3`, `已登记 3`, `未登记 0`, `全勤 1`, `半勤 1`, `请假 1`, and `合计金额 ¥435.00`. Capture `screenshots/daily-record-attendance-filled.png`.
- **Save and lock attendance.** Click the button with exact text `保存并锁定`. The toast reads `考勤已保存并锁定为待确认，请前往工单详情确认或退回`; `.ant-tag` shows `考勤：待确认（已锁定）`; the header contains `考勤：待确认`, `中餐：未登记`, and `晚餐：未登记`. The save button and all three attendance selects are disabled. API `GET /admin-api/erp/work-log/get-by-date?projectId=900001&workDate=2026-11-09` returns an id, `status: 5`, `totalAmount: 435`, `weather: "晴"`, and items: `验收甲` `FULL` `300`, `验收乙` `HALF` `135`, `验收丙` `LEAVE` `0`. Capture `screenshots/daily-record-attendance-saved.png`.
- **Follow `前往工单详情`.** Click the exact button `前往工单详情`. The URL pathname becomes `/erp/labor/work-log-detail`, `.work-log-master-pane` is visible, and a VXE row contains the saved work-log number (`WG2026...`) and `435.00`. Capture `screenshots/daily-record-work-log-detail-link.png`, then navigate back to `/erp/labor/daily-record` through the sidebar.
- **Fill lunch meal.** Click the segmented item `餐费`; wait for a table header containing `就餐状态` and 3 rows. The meal-type segmented control shows `中餐（未登记）` and `晚餐（未登记）`. Fill `input[placeholder="餐标"]` with `22` and press `Tab`. For each row: `验收甲` → `已就餐`, portions `1`; `验收乙` → `已就餐`, portions `2`; `验收丙` → `未就餐`. The meal summary contains `中餐汇总`, `餐标 ¥22.00`, `就餐人数 2`, `总份数 3`, `合计金额 ¥66.00`, and `状态 未登记`; row subtotals are `22.00` for `验收甲` and `44.00` for `验收乙`. Capture `screenshots/daily-record-meal-filled.png`.
- **Save and confirm lunch.** Click the exact button `保存并确认入应付`. The toast reads `餐费已保存并确认入应付`; `.ant-tag` shows `中餐：已确认（已入应付）`; the header contains `中餐：已确认`; `保存并确认入应付` and all three meal selects are disabled; a button matching `/反确认回草稿/` is visible. API `GET /admin-api/erp/construction/meal-record/get-by-date?projectId=900001&mealDate=2026-11-09&mealType=LUNCH` returns an id, `status: 10`, `mealCount: 3`, `totalAmount: 66`, items `验收甲` 1 portion / `22.00` and `验收乙` 2 portions / `44.00`. SQL returns exactly one `erp_project_cost` row for `source_type = 'MEAL_RECORD'` and `source_id = <mealRecord.id>`: `projectId: 900001`, `amount: 66`, `direction: 1`, `reversalOf: null`. Capture `screenshots/daily-record-meal-confirmed.png`.
- **Inspect evidence.** `drive.json` records `results["daily-record"].apiReadbacks.workLog20261109`, `results["daily-record"].apiReadbacks.mealRecord20261109`, and `results["daily-record"].dbChecks.dailyMealCost`.

## Gotchas

- Vben keeps `daily-record` alive across tabs. After work-log confirm/return, returning via the sidebar can show stale cached attendance because `attendance.load` skips when its `loadedKey` matches. To force a fresh server read, switch to the `考勤` task first and bounce the date (when the picker already shows `2026-11-09`, the helper commits `2026-11-08` and then returns to `2026-11-09`), or reload the page. Do not assume sidebar navigation refreshes cached tab state.
- `前往工单详情` is rendered only after an attendance work log exists; while locked, `前往工单详情确认/退回` is an additional button that calls the same handler. The current journey clicks only `前往工单详情`; it asserts the `/erp/labor/work-log-detail` pathname and the saved `435.00` row, but does not separately exercise the confirm/return-labelled button.
- Date changes commit on `Enter` and drive async `get-by-date` requests. Wait for the response and loaded rows, not a fixed delay. When the picker already shows the target date, filling it again is a no-op; bounce to another date first.
- The task segmented options are plain `考勤`/`餐费`, while the meal-type segment includes status suffixes such as `中餐（未登记）`. Locate the task group by its first segment and use exact option labels only where the rendered option truly matches.
- Unit price and portion inputs update on blur/`Tab`; press `Tab` after filling and before asserting recalculated totals. Only dining state is an Ant Design select, so scope its options to `.ant-select-dropdown:visible`; portions use an Ant Design `InputNumber` and are filled through `.ant-input-number-input` before `Tab`.
- `保存并确认入应付` becomes disabled after confirmation and `反确认回草稿` appears only when locked. Assert both transitions before moving on.
- Fresh seed has no `2026-11-09` work log or meal record. Re-running on the same instance edits the previously created records; `seed` does not remove them. Use a fresh run ID for a clean daily-record proof.
- The attendance save triggers async calendar/status reloads. Wait for the locked header tag and disabled controls before following the work-log link so the created record is ready to display.
