# Attendance and meal matrix

考勤就餐汇总 (`/erp/labor/attendance-meal-matrix`) is the desktop monthly view of worker attendance and meal counts. It shows attendance person-times, normal hours, overtime hours, lunch person-times and dinner person-times without any amount. Each recorded cell has two rows (`班`/`加` and `中`/`晚`). Confirmed attendance is green (`班` or `假`) or red (`加`), confirmed meals are blue (`中`/`晚`), and every pending sub-block is gray. The full calendar month, including a 31-day month, must fit without horizontal scrolling.

## Sub-features

- `matrix-summary` shows five cards: `出勤人次`, `正常工时`, `加班工时`, `中餐人次` and `晚餐人次`, each with `已确认` and `待确认` splits. Leave time is shown as a note and excluded from attendance person-times.
- `matrix-cells` renders one row per active worker, a fixed per-worker `月合计` column, and one column per displayed date. Attendance uses `班` (or two equal halves `班`/`加` when overtime is present; leave uses `假`), and meals use equal `中`/`晚` halves. Confirmed sub-blocks use type colors (`班`/`假` green, `加` red, `中`/`晚` blue); pending sub-blocks use gray, with no visible state text inside the cell. Out-of-range dates show hatched `非在岗` cells.
- `matrix-detail` opens on hover or click, pins on click, closes on outside pointer or `Escape`, and shows attendance type, normal/overtime hours, meal person-times, remarks and per-record confirmation labels. It never shows an amount or unit price.
- `matrix-search` narrows rows by worker name and shows an explicit no-match message.
- `matrix-filters` applies `范围` (`全部`/`出勤`/`餐次`), recomputes summary cards, hides non-matching recorded cells without placeholder text, and adds `当前筛选`. There is no status filter.
- `matrix-full-month-layout` selects the independent 31-day December fixture and proves all 31 day headers render on one row with no horizontal overflow.
- `matrix-empty-project` switches to an empty project and shows `该项目暂无考勤或就餐记录`.
- `matrix-month-bounds` shows `2026-11` on the default one-month project and disables previous/next month.
- `matrix-api-readback` separately records the rendered 30-day fixture contract and the 31-day layout geometry.

## How to get to it (user POV)

- Log in, expand `ERP 系统` → `劳务管理`, and choose `考勤就餐汇总` (`/erp/labor/attendance-meal-matrix`).
- On entry, the page resolves the workspace project filter first, then the default project (`验收项目 2026年11月` when `default_status = true`), and shows month `2026-11`.
- Switch projects with the project selector in `.amm-topbar`. The default project covers `2026-11-01` to `2026-11-30`; `验收整月项目 2026年12月` covers all 31 days of December. The `范围` segmented control sits in `.amm-topbar` (above the summary cards), and the worker search box sits in `.amm-matrix-toolbar` (below the summary cards, above the grid).

## Driving it with Playwright

Preconditions:

- A ready fresh run (`launch` + `doctor`, or `prove`) with the deterministic seed and no prior feature mutations.
- The user is logged in through the real login page; the AI dock is collapsed with `button[aria-label="收起"]`.
- Default fixture: project `验收项目 2026年11月`, month `2026-11`, range `2026-11-01` to `2026-11-30`, 30 days, 4 workers (`验收甲`/`验收乙`/`验收丙`/`验收戊`), and 5 recorded cells.
- Full-month fixture: project `验收整月项目 2026年12月`, range `2026-12-01` to `2026-12-31`, 31 days, 4 active workers, and one recorded cell for `验收全月` on `2026-12-31`.
- Run with `node .agent/skills/verify-web-antd/scripts/verify.mjs drive --run-id <run-id> --feature attendance-meal-matrix` (or `--feature all`).

- **Coverage boundary.** Drives click-pin + `Escape` (not hover-open or outside-pointer-close) and `范围` `出勤` → `全部` (not `餐次`). The fresh seed has no confirmed overtime cell, so overtime tone is verified against the pending (`unconfirmed`/gray) overtime block plus the distinct legend swatch.
- **Open the page.** Navigate through the sidebar to `/erp/labor/attendance-meal-matrix`; `.amm-page` and 5 `.amm-summary-card` elements become visible.
- **Check header and meta.** Title is `考勤就餐汇总`. `.amm-meta` contains project name, project period, `记录范围：2026-11-01 ~ 2026-11-30`, and `全月 30 天 · 4 人`.
- **Check worker rows.** Read `tbody .amm-name-cell`; the names are exactly `验收甲`, `验收乙`, `验收丙`, `验收戊` in any order.
- **Check the five cards.** Read each `.amm-summary-card` through its `data-metric`, label, total, state spans, and note:

  | Metric key | Card | Total | 已确认 | 待确认 |
  | :--- | :--- | :--- | :--- | :--- |
  | `attendance` | `出勤人次` | `3 人次` | `1` | `2` |
  | `normalHours` | `正常工时` | `22.50 小时` | `9.00` | `13.50` |
  | `overtimeHours` | `加班工时` | `1.00 小时` | `0.00` | `1.00` |
  | `lunch` | `中餐人次` | `4 人次` | `1` | `3` |
  | `dinner` | `晚餐人次` | `4 人次` | `2` | `2` |

  The attendance note is `全天 2 · 半天 1 · 请假 1 不计`. Assert that the page contains no `¥`, `￥`, `金额`, `单价`, `确认态` or `非确认态`.
- **Check cell marks and type colors.** Exactly five `.amm-cell-button` elements are recorded, matching the five exact `aria-label` strings. Their visible text after removing whitespace is the set `班中晚`, `班加中`, `假晚`, `班中`, `晚`; no status word appears inside a cell. Verify `.amm-legend-swatch[data-tone]` exposes 4 distinct colors (`attendance`, `overtime`, `meal`, `unconfirmed`). In the mixed `验收甲 2026-11-02` cell, the ordered sub-blocks are `班`/`confirmed`/`attendance`, `中`/`confirmed`/`meal`, `晚`/`unconfirmed`/`unconfirmed`, matching the legend swatch colors. On `验收甲 2026-11-10`, the pending `.amm-cell-half--overtime` block uses `data-tone="unconfirmed"` and matches `legendColors.unconfirmed` (gray).
- **Capture baseline.** Screenshot `screenshots/attendance-meal-matrix.png`.
- **Open the mixed detail.** Locate a button whose ARIA label starts with `验收甲 2026-11-02`, scroll it below the sticky header, confirm `elementFromPoint` hits it, and click. The dialog has `aria-label="验收甲 2026-11-02 出勤餐次详情"` and shows attendance type, hours, meal person-times, remarks (`已确认全勤`, `中餐已确认`, `晚餐草稿`), and confirmation labels (`已确认`, `待确认`). It contains no currency, amount, unit price or `混合态`. Capture `screenshots/attendance-meal-matrix-detail.png`, press `Escape`, and verify it closes.
- **Search workers.** Fill `input[aria-label="搜索工人姓名"]` with `验收乙`; one `tbody tr` remains and `.amm-matrix-count` says `1 / 4 人`. A non-matching query shows `未找到匹配“不存在的工人”的工人`; clearing restores 4 rows.
- **Apply and reset the range filter.** Confirm there is no `状态` filter. Under `范围` choose `出勤`; three cards remain (`出勤人次`, `正常工时`, `加班工时`), all marked `当前筛选`; the attendance card totals `3 人次`. Four recorded cells remain; the meal-only cell is blank with no placeholder or status text. Reset `范围` to `全部`; 5 cards, 5 recorded cells and 0 filter badges return.
- **Check the empty project.** Select `验收空项目 2026年11月`; `该项目暂无考勤或就餐记录` appears. Restore `验收项目 2026年11月`.
- **Check month bounds.** The month input is `2026-11`; previous and next month buttons are disabled.
- **Prove the 31-day layout.** Select `验收整月项目 2026年12月`; wait for 31 `.amm-day-head` elements and meta `全月 31 天 · 4 人`. Assert all header tops share one row, `scrollWidth <= clientWidth + 1`, the last day column ends inside `.amm-matrix-viewport`, and the minimum day width is at least 22 px. Capture `screenshots/attendance-meal-matrix-full-month.png`, then restore the default project.
- **Read back through the API.** `GET /admin-api/erp/construction/labor/attendance-meal-matrix/monthly?projectId=900001&month=2026-11` returns 30 days, 4 workers, 5 cells, confirmed attendance person-times 1, pending attendance person-times 2, confirmed normal hours 9, pending overtime hours 1, confirmed lunch person-times 1 and pending dinner person-times 2. The response and 31-day layout measurements are stored under `results["attendance-meal-matrix"].apiReadbacks`.

## Gotchas

- The AI dock consumes horizontal space; collapse it with `button[aria-label="收起"]` before relying on column-width geometry.
- Status is encoded per sub-block, not as one whole-cell status. A cell can contain confirmed attendance/lunch and pending dinner at the same time. Do not add a visible `确`/`待` or mixed-state word inside the cell; state remains available in ARIA text and the detail dialog.
- `出勤人次` is `fullDays + halfDays`, not `attendanceCount` (which also counts leave). `请假` is displayed as `假` on the first row but excluded from the attendance card total.
- `中餐人次`/`晚餐人次` use the existing summed `mealPortions` values. The table does not recalculate from amounts.
- `.amm-matrix-viewport` may scroll vertically but must never introduce horizontal scrolling. Fixed worker and total columns plus flexible equal day columns are what allow 31 dates to fit at the 1440×900 verification viewport.
- Do not restore the removed trend panel, amount cards or per-cell status labels; current verification explicitly rejects them.
- The matrix is derived from current records. Running `daily-record` or `meal-record` before the matrix on the same run changes November totals and cells; use a fresh run ID or keep the `--feature all` order.
- The full-month project intentionally has four active workers but one recorded cell on `2026-12-31`; if fixture rows change, update `seed.sql`, `FIXTURE`, seed counts in `verify.mjs`, and this file together.
- Projects without `end_date` display `开工日期 ~ 至今` in the period header; all three verification fixtures set explicit `end_date` values.
