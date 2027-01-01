# Attendance and meal matrix

考勤就餐汇总 (`/erp/labor/attendance-meal-matrix`) is the desktop monthly matrix of worker attendance and meal counts (no monetary amounts). Each recorded cell has two rows (`班`/`加` or `假`, and `中`/`晚`): confirmed attendance green (`班`/`假`) or red (`加`), confirmed meals blue (`中`/`晚`), pending sub-blocks gray, with zero state text inside cells. A 31-day month must fit at `1440×900` with no horizontal scrolling.

## Sub-features

- `matrix-summary` — five cards (`出勤人次`, `正常工时`, `加班工时`, `中餐人次`, `晚餐人次`) split `已确认` / `待确认`; leave excluded from attendance count.
- `matrix-cells` — active workers × dates + fixed `月合计`, per-sub-block color tone, hatched `非在岗` out-of-range cells.
- `matrix-detail` — hover/click popover (pins on click, closes on outside pointer / `Escape`), no currency or unit price.
- `matrix-search` — worker name search with explicit no-match state.
- `matrix-filters` — `范围` (`全部`/`出勤`/`餐次`) recomputes cards and adds `当前筛选`; no status filter.
- `matrix-full-month-layout` — 31-day December fixture fits on one header row with no horizontal overflow.
- `matrix-empty-project` — shows `该项目暂无考勤或就餐记录`.
- `matrix-month-bounds` — disables prev/next buttons at project bounds.
- `matrix-api-readback` — compares rendered 30-day fixture and 31-day geometry against `/monthly` API.

## How to get to it (user POV)

- Sidebar: `ERP 系统` → `劳务管理` → `考勤就餐汇总` (`/erp/labor/attendance-meal-matrix`).
- Effective project precedence (via `useErpProjectStore`): ledger default (`default_status = true`) > remembered workspace project > first project.

## Driving it with Playwright

Preconditions: fresh ready run before `daily-record`/`meal-record` mutate November fixtures; AI dock collapsed.

- Run `node .agent/skills/verify-web-antd/scripts/verify.mjs drive --run-id <run-id> --feature attendance-meal-matrix` (implemented in `scripts/drive.mjs#driveAttendanceMealMatrix`).
- Covers: header/meta, 4 active worker rows, 5 summary cards and forbidden amount/status terms, 5 recorded cells + 4 distinct legend tones + mixed cell sub-block tones, click-pin `验收甲 2026-11-02` detail + `Escape`, search/no-match/clear, `范围` `出勤` → `全部`, empty project (`900002`), `2026-11` month bounds, 31-day layout geometry (`900003`: single header row, `scrollWidth <= clientWidth + 1`, min width ≥ 22px), and `/monthly` API readback.
- Uncovered: hover-open / outside-pointer-close, `范围 = 餐次`, confirmed overtime tone (seed has pending overtime only), and `OVERHEAD` project selection.

## Gotchas

- Collapse the AI dock before measuring 31-day geometry.
- Status is per sub-block (never a whole-cell label); `出勤人次` is `fullDays + halfDays`, excluding leave.
- **V85 `OVERHEAD` project**: `index.vue` calls `getProjectSimpleList()` unfiltered, so `公司（公共费用）` appears in `.amm-project-select` with `start_date = NULL`; selecting it triggers `ATTENDANCE_MEAL_MATRIX_PROJECT_START_DATE_MISSING`. Default entry is unaffected (`default_status = false`).
- **V86 `MONTHLY` workers**: `buildAttendanceMatrixQuery` filters by entry/leave dates, not `pay_mode` (seed workers default to `DAILY`).
- Do not run `daily-record` or `meal-record` before this feature on the same DB.
- Projects without `end_date` show `开工日期 ~ 至今`; seed fixtures set explicit `end_date`.
