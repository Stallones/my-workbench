# Meal ledger

餐费台账 (`/erp/labor/meal-record`) lists project meal records with summary totals, opens a per-record item drawer, links to the daily registration page, and confirms or unconfirms records into the project cost ledger.

## Sub-features

- `meal-summary` shows 4 records, 8 portions (4 lunch / 4 dinner), `¥186.00` total, `¥0.00` paid, and `¥186.00` unpaid.
- `meal-rows` renders the four fixture records with date, meal type, unit price, total, and status.
- `meal-detail` opens `餐费记录明细` for `WGVERIFY-CF-20261110-L` and shows its two worker items.
- `meal-entry-link` navigates from `去登记页` to `/erp/labor/daily-record` in the meal task for the same date, meal type, and project.
- `meal-confirm` confirms `WGVERIFY-CF-20261110-L` into payable, sets status 10 and `confirmTime`, and creates one `MEAL_RECORD` project cost row of `66` with direction `1`.
- `meal-unconfirm` returns the record to draft, clears `confirmTime`, and appends a `-66` reversal cost row linked to the original cost.
- `meal-cost-readback` verifies `erp_project_cost` rows both by SQL and through `/admin-api/erp/project-cost/page`.

## How to get to it (user POV)

- Log in, expand `ERP 系统` → `劳务管理`, and choose `餐费台账` (`/erp/labor/meal-record`); the default project `验收项目 2026年11月` is selected.
- Use row actions in the fixed-right column: `明细` and `去登记页` are available on rows; draft rows also show `确认入应付` and, with `erp:meal-record:delete`, `删除`; confirmed unpaid rows show `反确认`. This journey verifies the first four actions but does not exercise `删除`.
- The daily registration page can also be reached from the sidebar as `每日考勤餐费` (`/erp/labor/daily-record`).

## Driving it with Playwright

Preconditions:

- A ready fresh run (`launch` + `doctor`, or `prove`) with deterministic seed and no prior meal mutations.
- Target draft record `WGVERIFY-CF-20261110-L` (id `9003003`) exists and has two items (`验收甲` 1 portion, `验收乙` 2 portions).
- Fresh seed has zero `erp_project_cost` rows with `source_type = 'MEAL_RECORD'` and `source_id = 9003003`, and the project-cost page API returns total `0`.
- User logged in through the real login page; AI dock collapsed; run the journey with `node .agent/skills/verify-web-antd/scripts/verify.mjs drive --run-id <run-id> --feature meal-record` (or `--feature all`).

- **Open the ledger.** From the sidebar navigate to `a[href="/erp/labor/meal-record"]`. The URL path is `/erp/labor/meal-record`, `.meal-record-page` is visible, and a VXE main row contains `WGVERIFY-CF-20261110-L`.
- **Check summaries.** Read the first `.meal-record-page .ant-descriptions`: `记录数` = `4`, `总餐次（中 / 晚）` = `8 餐（4 / 4）`, `餐费总额` = `¥186.00`, `已付总额` = `¥0.00`, and `未付总额` = `¥186.00`.
- **Check the four rows.** In `.meal-record-page .vxe-table--main-wrapper .vxe-body--row`, verify:
  - `WGVERIFY-CF-20261111-D`: `2026-11-11`, `晚餐`, `25.00`, `50.00`, `已确认`.
  - `WGVERIFY-CF-20261110-L`: `2026-11-10`, `中餐`, `22.00`, `66.00`, `草稿`.
  - `WGVERIFY-CF-20261102-D`: `2026-11-02`, `晚餐`, `25.00`, `50.00`, `草稿`.
  - `WGVERIFY-CF-20261102-L`: `2026-11-02`, `中餐`, `20.00`, `20.00`, `已确认`.
- **Capture the ledger.** Screenshot `screenshots/meal-record-ledger.png`.
- **Follow `去登记页`.** Use the row's fixed-right wrapper (`.vxe-table--fixed-right-wrapper .vxe-body--row`) to click `去登记页` for `WGVERIFY-CF-20261110-L`. Wait for the URL pathname `/erp/labor/daily-record` and query parameters `projectId=900001`, `date=2026-11-10`, `mealType=LUNCH`, and `task=meal`. `.daily-record-page` becomes visible with date input `2026-11-10`, text `中餐：草稿（可编辑）`, and `单号：WGVERIFY-CF-20261110-L`. Capture `screenshots/meal-record-entry-link.png`, then navigate back to `/erp/labor/meal-record` through the sidebar and wait for the fixture row again.
- **Inspect the detail drawer.** Click fixed-right `明细` for `WGVERIFY-CF-20261110-L`. A `div[role="dialog"].z-popup` containing `餐费记录明细` appears; inside it, `.vxe-table--main-wrapper .vxe-body--row` has 2 rows and text includes `WGVERIFY-CF-20261110-L`, `2026-11-10`, `验收项目 2026年11月`, `中餐`, `66.00`, `验收甲`, `验收乙`, `22.00`, and `44.00`. Capture `screenshots/meal-record-detail.png`, then close the drawer with its `取 消` button and wait for it to hide.
- **Verify pre-confirm state.** Query `erp_project_cost` for `source_type = 'MEAL_RECORD'` and `source_id = 9003003`; it returns `[]`. `GET /admin-api/erp/project-cost/page?projectId=900001&sourceType=MEAL_RECORD&sourceId=9003003&pageNo=1&pageSize=50` has `total: 0`.
- **Confirm into payable.** Click fixed-right `确认入应付` for `WGVERIFY-CF-20261110-L`; confirm the popconfirm titled `确认入应付并计入项目费用成本吗？` by clicking its primary button. The toast reads `确认成功，已进入应付台账` and the main row updates to `已确认`. API `GET /admin-api/erp/construction/meal-record/get?id=9003003` returns `status: 10` and a non-empty `confirmTime`. SQL now returns exactly 1 cost row: `projectId: 900001`, `amount: 66`, `direction: 1`, `reversalOf: null`, `deleted: 0`. The project-cost page API now reports `total: 1` and amount `66`. Capture `screenshots/meal-record-confirmed.png`.
- **Unconfirm and reverse.** Click fixed-right `反确认` for `WGVERIFY-CF-20261110-L`; confirm the popconfirm titled `反确认后将移出应付台账并反冲成本，确认继续？` with its primary button. The toast reads `已反确认回草稿` and the main row shows `草稿`. API get returns `status: 0` with no `confirmTime`. SQL returns 2 cost rows: the original `66` (`direction: 1`) and a reversal `-66` (`direction: -1`) whose `reversalOf` equals the original row's `id`, both `deleted: 0`, netting to `0`. The project-cost page API reports `total: 2`. Capture `screenshots/meal-record-reversed.png`.
- **Inspect evidence.** `drive.json` records `results["meal-record"].dbChecks.mealCostAfterConfirm` (one row) and `results["meal-record"].dbChecks.mealCostAfterUnconfirm` (original + reversal).

## Gotchas

- `去登记页` is a cross-route handoff, not an inline edit. Assert the full `/erp/labor/daily-record` path plus the query context and the loaded draft meal; checking only a click or a pathname can miss the wrong date, meal type, or project.
- Main VXE rows contain status text (`草稿`/`已确认`) but not fixed-right action labels (`去登记页`, `确认入应付`, `反确认`). Resolve the row index from the main wrapper, then click inside `.vxe-table--fixed-right-wrapper .vxe-body--row`; do not search action text in the main row.
- VXE can mirror/clone rows between wrappers. Keep the main-row index and fixed-right index aligned; if the row moves or reloads after confirm/unconfirm, re-resolve the row before clicking the next action.
- Close the Vben detail drawer with its `取 消` button. Do not assume Escape closes it.
- Fresh seed has no cost rows for the two confirmed meal fixtures. Do not seed or expect cost rows before confirming `WGVERIFY-CF-20261110-L`; cost entries here are specifically the side effect of confirm and unconfirm.
- Unconfirm is an additive reversal, not a delete: after unconfirm there are 2 cost rows (original + negative reversal), `reversalOf` points to the original id, and the net is zero.
- Scope popconfirm and dropdown selectors to visible elements (`.ant-popconfirm:not(.ant-popover-hidden)`, `.ant-select-dropdown:visible`). Hidden Ant Design nodes left from earlier interactions can otherwise match.
- Do not run `meal-record` after `daily-record` on the same instance when asserting the fresh-seed totals: `daily-record` creates an additional `2026-11-09` meal record, changing the ledger count and totals. Use a fresh run ID or the `--feature all` order.
