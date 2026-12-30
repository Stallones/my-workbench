# Meal ledger

餐费台账 (`/erp/labor/meal-record`) is a two-tab ledger (`餐费明细` and `餐费汇总单`). It shows record summaries and rows, links to the daily registration page via `编辑`, opens item/settlement detail drawers from clickable document numbers, confirms records into a `CFHZ` meal settlement (`MEAL_SETTLEMENT` project cost), and returns settlements to draft with additive cost reversal and soft-delete.

## Sub-features

- `meal-summary` shows 4 records, 8 portions (4 lunch / 4 dinner), `¥186.00` total, `¥116.00` pending (`待入应付总额`), and `¥70.00` confirmed (`已入应付总额`).
- `meal-rows` renders the four fixture records with date, meal type, unit price, total, status (`草稿`/`已入应付`), and legacy direct-confirm tag (`历史直进`) for confirmed seed fixtures with `settlement_id = NULL`. Also checks the PR 2 numeric column convention on `餐费总额（元）` (right-aligned header and cells, `tabular-nums`, no `¥` prefix inside table cells).
- `meal-detail` opens `餐费记录明细` by clicking the record number link `WGVERIFY-CF-20261110-L` and shows its two worker items.
- `meal-entry-link` navigates from `编辑` to `/erp/labor/daily-record` in the meal task for the same date, meal type, and project.
- `meal-confirm` confirms `WGVERIFY-CF-20261110-L` into a `CFHZ` meal settlement (`erp_meal_settlement`), sets record status 10 / `confirmTime` / `settlementId` / `settlementNo`, and creates one `MEAL_SETTLEMENT` project cost row of `66` with direction `1`.
- `meal-settlement-tab` displays the generated `CFHZ` settlement in `餐费汇总单`, checks its summary strip, and opens `餐费汇总应付单详情` containing the linked meal record.
- `meal-settlement-return` follows `去应付台账` to `/erp/finance/payable-hub?tab=payable`, filters `餐费`, clicks `退回`, submits the `退回源单` modal with a required reason, verifies the settlement leaves the payable ledger, logically deletes the settlement (`deleted = 1`), clears `confirmTime` / `settlementId` / `settlementNo` on the meal record (status `0`), and appends a `-66` reversal cost row linked to the original cost.
- `meal-cost-readback` verifies `erp_project_cost` rows (`source_type = 'MEAL_SETTLEMENT'`) both by SQL and through `/admin-api/erp/project-cost/page`.

## How to get to it (user POV)

- Log in, expand `ERP 系统` → `劳务管理`, and choose `餐费台账` (`/erp/labor/meal-record`).
- Switch between `餐费明细` and `餐费汇总单` tabs.
- In `餐费明细`, toolbar actions provide `新增登记` (`erp:meal-record:create` → `/erp/labor/daily-record?task=meal`) and `批量确认入应付` (`erp:meal-record:confirm`). Click a record number (`no`) to open `餐费记录明细`, or click `所属汇总单` (`CFHZ`) to open `餐费汇总应付单详情`. Fixed-right actions on draft rows offer `编辑`, `确认`, and dropdown `删除`; confirmed unpaid/partial rows (`paymentStatus !== 20`) offer `去应付台账`. This journey does not exercise batch multi-row confirm or dropdown `删除`.
- In `餐费汇总单`, click a `CFHZ` number to open `餐费汇总应付单详情` (child record numbers drill into `餐费记录明细`), or click fixed-right `去出纳确认` (when `pendingPaymentAmount > 0`) / `去应付台账` to navigate to `/erp/finance/payable-hub?tab=payable`, where finance returns the settlement via the `退回源单` modal (`erp:payable:return`).
- The daily registration page can also be reached from the sidebar as `每日考勤餐费` (`/erp/labor/daily-record`).

## Driving it with Playwright

Preconditions:

- A ready fresh run (`launch` + `doctor`, or `prove`) with deterministic seed and no prior meal mutations.
- Target draft record `WGVERIFY-CF-20261110-L` (id `9003003`) exists with `settlement_id IS NULL` and two items (`验收甲` 1 portion, `验收乙` 2 portions).
- Confirmed seed fixtures `WGVERIFY-CF-20261102-L` and `WGVERIFY-CF-20261111-D` have `settlement_id IS NULL` (`历史直进`).
- Fresh seed has zero `erp_meal_settlement` rows and `GET /admin-api/erp/construction/meal-record/settlement/page?projectId=900001&pageNo=1&pageSize=20` returns total `0`.
- User logged in through the real login page; AI dock collapsed; run with `node .agent/skills/verify-web-antd/scripts/verify.mjs drive --run-id <run-id> --feature meal-record` (or `--feature all`).
- Scope all VXE and summary selectors to `MEAL_ACTIVE_TAB = '.meal-record-page .ant-tabs-tabpane-active'`.

- **Open the ledger.** From the sidebar navigate to `a[href="/erp/labor/meal-record"]`. Path is `/erp/labor/meal-record`, `.meal-record-page` is visible, and a VXE row in `MEAL_ACTIVE_TAB` contains `WGVERIFY-CF-20261110-L`.
- **Check summaries.** Read `${MEAL_ACTIVE_TAB} .ant-descriptions`: `记录数` = `4`, `总餐次（中 / 晚）` = `8 餐（4 / 4）`, `餐费总额` = `¥186.00`, `待入应付总额` = `¥116.00`, and `已入应付总额` = `¥70.00`.
- **Check the four rows.** In `${MEAL_ACTIVE_TAB} .vxe-table--main-wrapper .vxe-body--row`, verify:
  - `WGVERIFY-CF-20261111-D`: `2026-11-11`, `晚餐`, `25.00`, `50.00`, `已入应付`, `历史直进`.
  - `WGVERIFY-CF-20261110-L`: `2026-11-10`, `中餐`, `22.00`, `66.00`, `草稿`.
  - `WGVERIFY-CF-20261102-D`: `2026-11-02`, `晚餐`, `25.00`, `50.00`, `草稿`.
  - `WGVERIFY-CF-20261102-L`: `2026-11-02`, `中餐`, `20.00`, `20.00`, `已入应付`, `历史直进`.
- **Check numeric column formatting.** In `MEAL_ACTIVE_TAB`, locate header `餐费总额（元）` by text and match its `colid` body cells; assert header and body `textAlign === 'right'`, body `fontVariantNumeric` contains `tabular-nums`, and no cell text contains `¥` or `￥`.
- **Capture the ledger.** Screenshot `screenshots/meal-record-ledger.png`.
- **Follow `编辑`.** Click fixed-right `编辑` for `WGVERIFY-CF-20261110-L` in `MEAL_ACTIVE_TAB`. Wait for `/erp/labor/daily-record` with `projectId=900001`, `date=2026-11-10`, `mealType=LUNCH`, and `task=meal`; verify date input `2026-11-10`, `中餐：草稿（可编辑）`, and `单号：WGVERIFY-CF-20261110-L`. Capture `screenshots/meal-record-entry-link.png`, then return to `/erp/labor/meal-record` via the sidebar.
- **Inspect the detail drawer.** Click the `WGVERIFY-CF-20261110-L` link button in its main row. `div[role="dialog"].z-popup` containing `餐费记录明细` appears with 2 item rows and text including `WGVERIFY-CF-20261110-L`, `2026-11-10`, `验收项目 2026年11月`, `中餐`, `66.00`, `验收甲`, `验收乙`, `22.00`, and `44.00`. Capture `screenshots/meal-record-detail.png`, close with `取 消`.
- **Verify pre-confirm state.** `GET /admin-api/erp/construction/meal-record/settlement/page?projectId=900001&pageNo=1&pageSize=20` has `total: 0`.
- **Confirm into settlement.** Click fixed-right `确认` for `WGVERIFY-CF-20261110-L`; confirm the popconfirm `确认后将生成 1 张餐费汇总应付单并计入项目成本，确认继续？`. Toast includes `确认成功，生成汇总应付单`; the row updates to `已入应付` with a `CFHZ` settlement number. API `GET /admin-api/erp/construction/meal-record/get?id=9003003` returns `status: 10`, `confirmTime`, `settlementId > 0`, and `settlementNo` starting with `CFHZ`. API `GET /admin-api/erp/construction/meal-record/settlement/get?id=<settlementId>` returns matching `no`, `projectId: 900001`, `recordCount: 1`, `mealCount: 3`, `lunchCount: 3`, `dinnerCount: 0`, `totalAmount: 66`, `status: 10`, and 1 child record. SQL `erp_project_cost` for `source_type = 'MEAL_SETTLEMENT'` and `source_id = <settlementId>` returns 1 row (`projectId: 900001`, `amount: 66`, `direction: 1`, `reversalOf: null`, `deleted: 0`); the project-cost page API returns `total: 1` and amount `66`. Capture `screenshots/meal-record-confirmed.png`.
- **Inspect `餐费汇总单` tab and drawer.** Switch to tab `餐费汇总单`. Wait for the `settlementNo` row (`2026-11-10`, `66.00`, `未付`). Read descriptions in `MEAL_ACTIVE_TAB`: `汇总单数` = `1`, `含餐次记录` = `1 条`, `总餐次（中 / 晚）` = `3（3 / 0）`, `应付总额` = `¥66.00`, `已付总额` = `¥0.00`, `未付总额` = `¥66.00`. Verify numeric column formatting on `应付总额（元）` (right-aligned header and cells, `tabular-nums`, no `¥` prefix). Click the `settlementNo` button; `div[role="dialog"].z-popup` containing `餐费汇总应付单详情` shows 1 child record (`WGVERIFY-CF-20261110-L`) and `settlementNo`, `验收项目 2026年11月`, `66.00`, `2026-11-10`. Capture `screenshots/meal-record-settlement-detail.png`, close with `取 消`.
- **Return settlement via payable hub and verify reversal.** Click fixed-right `去应付台账` for `settlementNo` in `餐费汇总单`; wait for `/erp/finance/payable-hub?tab=payable` and `.finance-hub` visible. Scope table selectors to `PAYABLE_ACTIVE_TAB = '.finance-hub .ant-tabs-tabpane-active'`, click segmented filter `餐费`, wait for `settlementNo`, and click fixed-right `退回`. In the `退回源单 - <settlementNo>` modal, verify the warning copy `退回后将解散该餐费汇总单、移出应付台账、反冲项目成本，并释放所含餐费记录回草稿。`, fill `textarea[placeholder="请填写退回原因，便于业务端修改后重新推送"]` with `验收退回测试`, and click primary `确认`. Toast reads `已退回源单，业务端可修改后重新提交`, the modal closes, and `settlementNo` leaves the payable table. Capture `screenshots/meal-record-payable-returned.png`. Navigate back to `/erp/labor/meal-record` via the sidebar and switch to `餐费明细` (`clickAntTab` triggers refresh); `WGVERIFY-CF-20261110-L` returns to `草稿` without `settlementNo`. API get returns `status: 0` with no `confirmTime`, `settlementId`, or `settlementNo`. SQL `erp_meal_settlement` shows 1 row with `deleted: 1`. SQL `erp_project_cost` (`MEAL_SETTLEMENT`) shows 2 rows: original `66` (`direction: 1`) and reversal `-66` (`direction: -1`, `reversalOf = original.id`), both `deleted: 0`, netting to `0`; project-cost page API returns `total: 2`. Capture `screenshots/meal-record-reversed.png`.
- **Inspect evidence.** `drive.json` records `apiReadbacks.confirmedMeal`, `apiReadbacks.mealSettlement`, `dbChecks.mealCostAfterConfirm`, `dbChecks.mealSettlementAfterReturn`, and `dbChecks.mealCostAfterReturn`.

## Gotchas

- `meal-record` keeps visited tab panes mounted; `payable-hub` uses `force-render` panes while unmounting inactive `PayablePage` via `v-if`. Always scope VXE and `ant-descriptions` queries to `.ant-tabs-tabpane-active`.
- Since `useVbenVxeGrid` no longer auto-backfills `projectId` from the default project, `meal-record` and `payable-hub` open unfiltered across all projects unless specified in the URL query (safe on the fresh seed because meal records exist only on `900001`).
- Since V76, confirming a meal record creates a `CFHZ` settlement and posts `erp_project_cost` with `source_type = 'MEAL_SETTLEMENT'` and `source_id = settlement.id`, not `MEAL_RECORD`.
- Since V77, returning confirmed meal settlements moved out of `meal-record` into `/erp/finance/payable-hub?tab=payable` (`erp:payable:return`) via a modal that requires a non-empty `returnReason`. Confirmed rows in `meal-record` expose `去应付台账`.
- Fixed-right `明细` and `去登记页` buttons were replaced by clicking the record number link (`no`) and fixed-right `编辑`.
- Return (`退回`) is an additive cost reversal plus logical deletion of the settlement (`erp_meal_settlement.deleted = 1`), never a hard delete of cost rows.
- Close Vben drawers with `取 消`; do not assume `Escape` closes them.
- Do not run `meal-record` after `daily-record` on the same instance when asserting baseline totals: `daily-record` adds a `2026-11-09` draft meal record. Use a fresh run ID or `--feature all`.
