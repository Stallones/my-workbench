# Daily attendance and meal record

每日考勤餐费 (`/erp/labor/daily-record`) is the date-based entry surface for daily attendance and meals: loads the date's roster, saves/locks attendance as a pending work log (`status: 5`), links to `工单详情`, saves draft meal records (`status: 0`, 0 cost rows), and links to `餐费台账`.

## Sub-features

- `daily-context` — project/date/task (`考勤`/`餐费`)/meal-type (`中餐`/`晚餐`) selectors and roster loading.
- `daily-attendance-fill` & `daily-attendance-save` — fills attendance + weather, locks as pending work log (`status: 5`, `435.00` on `2026-11-09`).
- `daily-work-log-link` — `前往工单详情` opens `/erp/labor/work-log-detail`.
- `daily-meal-fill` & `daily-meal-draft-save` — saves lunch draft (`status: 0`, `66.00`, 0 `erp_project_cost` rows, `删除草稿` visible).
- `daily-meal-ledger-link` — `前往餐费台账` opens `/erp/labor/meal-record`.

## How to get to it (user POV)

- Sidebar: `ERP 系统` → `劳务管理` → `每日考勤餐费` (`/erp/labor/daily-record`).
- Also entered via `餐费台账` (`新增登记` / `编辑`), `work-log-detail` unlock check, and `erp-home` AI dock context check.

## Driving it with Playwright

Preconditions: fresh ready run with no prior mutation on `2026-11-09`; default project `900001` selected; AI dock collapsed.

- Run `node .agent/skills/verify-web-antd/scripts/verify.mjs drive --run-id <run-id> --feature daily-record` (implemented in `scripts/drive.mjs#driveDailyRecord`).
- Covers: default project, `2026-11-09` date commit, attendance fill/lock (`435.00`, disabled controls, `work-log/get-by-date` `status: 5`), `前往工单详情` link, lunch meal fill/draft save (`66.00`, `status: 0`, `删除草稿` visible, SQL 0 `MEAL_RECORD` cost rows), and `前往餐费台账` link (triggers `搜 索` to refresh cached tab).
- Uncovered: dinner tab edits, executing `删除草稿`, project switching, calendar shortcuts, unsaved-change dialog, and `前往工单详情确认/退回`.

## Gotchas

- V76: `daily-record` saves meals as draft only (`0` cost rows); confirmation happens in `餐费台账`.
- Vben caches `daily-record` across tabs; after work-log confirm/return, switch to `考勤` and bounce the date to force a fresh `get-by-date`.
- Date inputs commit on `Enter` (filling the already-selected date is a no-op); unit price and portions update on blur/`Tab`.
- Task segments are plain `考勤`/`餐费`; meal-type segments carry status suffixes (`中餐（未登记）`).
- V85/V86 note: project dropdown calls `getProjectSimpleList()` unfiltered (shows `公司（公共费用）`, never default), and `ErpWorkerMapper.selectCheckInList` does not filter `pay_mode = 'MONTHLY'` (seed workers default to `DAILY`).
