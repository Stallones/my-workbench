# Daily attendance and meal record

每日考勤餐费 (`/erp/labor/daily-record`) is the date-based entry surface for daily attendance and meal registration. It loads the project roster for a selected date, saves and locks attendance into a pending work log, links to work-log detail, saves draft meal records (without posting payable/cost), and links to the meal ledger.

## Sub-features

- `daily-context` switches project, date, task (`考勤`/`餐费`), and meal type (`中餐`/`晚餐`), and loads the three-worker roster for the date.
- `daily-attendance-fill` records attendance status, weather, and recalculated totals (`¥435.00` for `2026-11-09`).
- `daily-attendance-save` saves and locks attendance, creates a work log with status 5, total 435.00, and locks the attendance controls.
- `daily-work-log-link` follows `前往工单详情` to `/erp/labor/work-log-detail` and shows the saved work log in the list.
- `daily-meal-fill` records lunch unit price, dining state, and portions, with summary `2` diners / `3` portions / `¥66.00`.
- `daily-meal-draft-save` saves lunch as a draft (`status: 0`, no `settlementId`, zero `erp_project_cost` rows), keeps `保存草稿` enabled, exposes `删除草稿` (requires `erp:meal-record:delete`), and displays the generated `CF` number.
- `daily-meal-ledger-link` follows `前往餐费台账` to `/erp/labor/meal-record` and shows the saved `2026-11-09` draft row in `餐费明细`.

## How to get to it (user POV)

- Log in, expand `ERP 系统` → `劳务管理`, and choose `每日考勤餐费` (`/erp/labor/daily-record`).
- From `餐费台账`, click toolbar `新增登记` (`/erp/labor/daily-record?task=meal`) or `编辑` on a draft row (`/erp/labor/daily-record` with `projectId`, `date`, `mealType`, and `task=meal`). The `编辑` cross-link is asserted by the `meal-record` journey.
- Cross-feature visits also arrive from `work-log-detail` (checking unlocked `考勤：草稿（可编辑）` after return) and `erp-home` (checking AI dock route-aware prompts on `/erp/labor/daily-record`).
- Use the date picker or calendar to change dates, the task segmented control to switch `考勤`/`餐费`, and the meal type control to switch `中餐`/`晚餐`.
- After attendance is locked, use `前往工单详情` (or `前往工单详情确认/退回`) to open `/erp/labor/work-log-detail`.
- On the `餐费` tab, `前往餐费台账` is always visible (and `前往餐费台账汇总/退回` appears when confirmed/locked) to open `/erp/labor/meal-record`.

## Driving it with Playwright

Preconditions:

- A ready fresh run (`launch` + `doctor`, or `prove`) with deterministic seed and no prior mutation on `2026-11-09`.
- Fresh seed has no work log and no meal record on `2026-11-09`; `验收甲`, `验收乙`, and `验收丙` form the three-worker roster for that date.
- Default project `验收项目 2026年11月` is selected; user logged in with `REQUIRED_PERMISSIONS` (`erp:daily-labor:query`, `erp:work-log:{query,create,update}`, `erp:meal-record:{query,create,update,delete}`); AI dock collapsed.
- Run with `node .agent/skills/verify-web-antd/scripts/verify.mjs drive --run-id <run-id> --feature daily-record` (or `--feature all`).

- **Coverage boundary.** Drives the default project, date commit, attendance lock, `前往工单详情` link, `考勤` → `餐费` switch, lunch draft save, `删除草稿` button presence, and `前往餐费台账` link. Reads but does not switch the dinner tab; does not execute `删除草稿`, project switching, calendar shortcuts, unsaved-change dialog, or `前往工单详情确认/退回`.
- **Open the page.** Navigate via sidebar to `a[href="/erp/labor/daily-record"]`. Path is `/erp/labor/daily-record`, `.daily-record-page` is visible, and the first `.ant-select` displays `验收项目 2026年11月（默认）`.
- **Select the date.** Fill `.daily-record-page .ant-picker input` with `2026-11-09` and press `Enter`. Wait for a successful `get-by-date` response and 3 `.ant-table-tbody tr.ant-table-row` rows (`验收甲`, `验收乙`, `验收丙`). If already on the target date, bounce to `2026-11-08` first.
- **Fill attendance.** Select `验收甲` → `全勤` (`300.00`), `验收乙` → `半勤` (`135.00`), `验收丙` → `请假`. Fill `input[placeholder="天气（选填）"]` with `晴`. Verify `.daily-record-summary` contains `考勤汇总`, `工人 3`, `已登记 3`, `未登记 0`, `全勤 1`, `半勤 1`, `请假 1`, `合计金额 ¥435.00`. Capture `screenshots/daily-record-attendance-filled.png`.
- **Save and lock attendance.** Click exact button `保存并锁定`. Toast reads `考勤已保存并锁定为待确认，请前往工单详情确认或退回`; `.ant-tag` shows `考勤：待确认（已锁定）`; header contains `考勤：待确认`, `中餐：未登记`, `晚餐：未登记`. Save button and all three attendance selects are disabled. API `GET /admin-api/erp/work-log/get-by-date?projectId=900001&workDate=2026-11-09` returns `status: 5`, `totalAmount: 435`, `weather: "晴"`, and matching items. Capture `screenshots/daily-record-attendance-saved.png`.
- **Follow `前往工单详情`.** Click exact button `前往工单详情`. Path becomes `/erp/labor/work-log-detail`, `.work-log-master-pane` is visible, and a VXE row shows the saved work-log number and `435.00`. Capture `screenshots/daily-record-work-log-detail-link.png`, then return to `/erp/labor/daily-record` via sidebar.
- **Fill lunch meal.** Click segmented item `餐费`; wait for header `就餐状态` and 3 rows. Meal-type segment shows `中餐（未登记）` and `晚餐（未登记）`. Fill `input[placeholder="餐标"]` with `22` and press `Tab`. Set `验收甲` → `已就餐` / `1` (`22.00`), `验收乙` → `已就餐` / `2` (`44.00`), `验收丙` → `未就餐`. Verify summary contains `中餐汇总`, `餐标 ¥22.00`, `就餐人数 2`, `总份数 3`, `合计金额 ¥66.00`, `状态 未登记`. Capture `screenshots/daily-record-meal-filled.png`.
- **Save meal draft.** Click exact button `保存草稿`. Toast reads `餐费草稿已保存`; `.ant-tag` shows `中餐：草稿（可编辑）`; header contains `中餐：草稿`; `保存草稿` stays enabled; `删除草稿` button is visible; page displays `单号：CF`. API `GET /admin-api/erp/construction/meal-record/get-by-date?projectId=900001&mealDate=2026-11-09&mealType=LUNCH` returns `status: 0`, no `settlementId`, `mealCount: 3`, `totalAmount: 66`, items `验收甲` (1 / `22`) and `验收乙` (2 / `44`). SQL `erp_project_cost` for `source_type = 'MEAL_RECORD'` and `source_id = <mealRecord.id>` returns `[]`. Capture `screenshots/daily-record-meal-saved.png`.
- **Follow `前往餐费台账`.** Click exact button `前往餐费台账`. Path becomes `/erp/labor/meal-record`; click the form `搜 索` button in `.meal-record-page .ant-tabs-tabpane-active` unconditionally to refresh (relying on `餐费明细` being the active tab pane). Verify the VXE row shows `<mealRecord.no>`, `2026-11-09`, `中餐`, `66.00`, `草稿`. Capture `screenshots/daily-record-meal-ledger-link.png`.
- **Inspect evidence.** `drive.json` records `apiReadbacks.workLog20261109`, `apiReadbacks.mealRecord20261109`, and `dbChecks.dailyMealCost` (`[]`).

## Gotchas

- Since V76, `daily-record` no longer confirms meals into payable directly; `保存草稿` saves status `0` with zero `erp_project_cost` rows, and confirmation happens in `餐费台账` (`meal-record`).
- Vben keeps `daily-record` alive across tabs. After work-log confirm/return, returning via sidebar can show stale cached attendance because `loadedKey` matches; switch to `考勤` and bounce the date (or reload) to force a fresh `get-by-date`.
- `前往工单详情` appears only after an attendance work log exists; `前往工单详情确认/退回` calls the same handler while locked.
- Date changes commit on `Enter` and drive async `get-by-date` requests; filling the already-selected date is a no-op.
- Task segmented options are plain `考勤`/`餐费`, while meal-type segments include status suffixes (`中餐（未登记）`).
- Unit price and portion inputs update on blur/`Tab`; press `Tab` before asserting recalculated totals.
- Fresh seed has no `2026-11-09` work log or meal record; re-running on the same instance edits previously created rows. Use a fresh run ID for a clean proof.
