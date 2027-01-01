# Purchase multi-image proof attachments

Purchase orders (`/erp/purchase/order` + `/erp/purchase/order-form`), purchase-in (`/erp/purchase/in`), and purchase returns (`/erp/purchase/return`) share `ProofImageUpload` / `erp_fin_attachment`. Orders require ≥1 payment screenshot before approval, copy payment & receipt proofs to the generated `CGRK` record on the backend, and pre-populate receipt proofs on purchase return creation.

## Sub-features

- `order-payment-guard` — blocks `保存并审批` without `支付截图`.
- `order-multi-proof-upload` — 2 payment + 2 receipt images via `ProofImageUpload`, previewed in `采购订单详情`.
- `purchase-in-proof-inherit` — backend copies both proof lists onto auto-generated `CGRK` (`PURCHASE_IN`, `PURCHASE_IN_PAYMENT_PROOF`) and keeps them post-approval (`status = 20`).
- `purchase-return-proof-extend` — inherits 2 receipt proofs from approved `CGRK`, adds a 3rd `PURCHASE_RETURN` image, previews all 3 in `采购退货详情`.

## How to get to it (user POV)

- Sidebar: `ERP 系统` → `采购管理`:
  - `采购订单` (`/erp/purchase/order`) → `新增采购订单` (`/erp/purchase/order-form`).
  - `采购入库` (`/erp/purchase/in`, tabs `待入库` / `已入库` / `全部`) → click `CGRK` link for `采购入库详情`, or fixed-right `入库` to approve.
  - `采购退货` (`/erp/purchase/return`) → `新增采购退货` → select `原采购入库单`.

## Driving it with Playwright

Preconditions: fresh ready run (with seeded warehouse, supplier, account, and `infra_file_config` `id=4` DB master). In `--feature all`, runs **after** `erp-home`.

- Run `node .agent/skills/verify-web-antd/scripts/verify.mjs drive --run-id <run-id> --feature purchase-proof` (implemented in `scripts/drive.mjs#drivePurchaseProof`).
- Covers: manual item entry, empty-payment-proof guard, 2+2 unique PNG upload (scoped to `div.col-span-6` proof blocks), order approval → `CGRK` draft, order detail 4-image preview + API/DB counts, `purchase-in` row lookup (main VXE rows) + detail open + inherited proof verification via **API and DB**, `入库` approval modal & DB check, and purchase-return inheritance + 3rd upload + detail 3-image preview.
- Uncovered: AI识图 auto-fill, catalog picker, image deletion (`×`), lightbox zoom, `退回采购订单`, and UI proof preview inside `采购入库详情` (removed in commit `8f25fb80` when slimming `in/modules/detail-drawer.vue`; backend inheritance remains intact).

## Gotchas

- `order/data.ts`, `in/data.ts`, and `return/data.ts` moved `no` out of `fixed: 'left'` (commit `8f25fb80`); locate `CGDD`/`CGRK`/`CGTH` links in **main** VXE rows, keeping row index for fixed-right actions (`入库`).
- `/erp/purchase/order-form` has **three** `input[type="file"]` inputs (AI识图, `支付截图`, `收据 / 货单`); always scope uploads to the matching `div.col-span-6` container.
- `FileServiceImpl` stores `yyyyMMdd/<filename>` without timestamp suffix and `ProofImageUpload` deduplicates URLs—use unique filenames and valid binary PNG bytes (Apache Tika checks MIME).
- Approving purchase-in mutates `erp_stock` (`B`), `erp_project_cost`, and `/erp/home` KPIs; always run after `erp-home`.
- `erp_purchase_return` requires an enabled `erp_account` (`900001` in seed).
