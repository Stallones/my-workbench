# Purchase multi-image proof attachments

Purchase orders (`/erp/purchase/order` + `/erp/purchase/order-form`), purchase-in records (`/erp/purchase/in`), and purchase returns (`/erp/purchase/return`) share `ProofImageUpload` and `ProofImagePreview` backed by `erp_fin_attachment`. Orders require at least one payment screenshot before approval, copy both payment and receipt proofs onto the auto-generated purchase-in record, and pre-populate receipt proofs when creating a purchase return.

## Sub-features

- `order-payment-guard` blocks `保存并审批` when `支付截图` is empty (`审批前请先上传至少 1 张支付截图`).
- `order-multi-proof-upload` uploads multiple unique payment screenshots (`PURCHASE_ORDER_PAYMENT_PROOF`) and receipt/delivery images (`PURCHASE_ORDER`) via `ProofImageUpload` and renders all 4 loaded previews in `采购订单详情`.
- `purchase-in-proof-inherit` copies both proof lists onto the auto-generated draft `CGRK` record (`PURCHASE_IN_PAYMENT_PROOF`, `PURCHASE_IN`) and preserves them after approval (`status = 20`).
- `purchase-return-proof-extend` pre-populates receipt proofs from the selected approved `CGRK`, allows uploading additional return proof images (`PURCHASE_RETURN`), and renders all images in disabled detail mode.

## How to get to it (user POV)

- Log in, expand `ERP 系统` → `采购管理`:
  - `采购订单` (`/erp/purchase/order`), then `新增采购订单` → hidden editor `/erp/purchase/order-form`.
  - `采购入库` (`/erp/purchase/in`), click `CGRK` number for `采购入库详情`, or fixed-right `入库` to approve.
  - `采购退货` (`/erp/purchase/return`), click `新增采购退货` to open the modal and pick `原采购入库单`.

## Driving it with Playwright

Preconditions:

- A ready fresh run (`launch` + `doctor`, or `prove`) with deterministic seed: `erp_warehouse` `900001` (`验收一号现场仓`), `erp_project_warehouse` mapping to `900001`, `erp_supplier` `900001` (`验收建材供应商`, `MATERIAL`), `erp_account` `900001` (`验收建行基准户`), and `infra_file_config` `id=4` (`DBFileClientConfig`) master with `domain=""`.
- User logged in with `REQUIRED_PERMISSIONS` (`erp:purchase-order:{query,create,update,delete,update-status}`, `erp:purchase-in:{query,update-status}`, `erp:purchase-return:{query,create,update,delete,update-status}`, `erp:purchase-catalog:query`, `erp:supplier:query`, `erp:warehouse:query`).
- Run with `node .agent/skills/verify-web-antd/scripts/verify.mjs drive --run-id <run-id> --feature purchase-proof` (or `--feature all`, after `erp-home` so KPIs/stock stay untouched on `erp-home`).

- **Coverage boundary.** Drives order manual-item entry, missing-payment-proof approval guard, 2+2 multi-image upload, order approval into purchase-in, purchase-in inherited proof preview & approval, and purchase-return proof inheritance + 3rd upload + detail view. Does not exercise AI识图 auto-fill, catalog picker, image deletion (`×`), lightbox zoom, or `退回采购订单`.
- **Create order draft and verify payment guard.** Navigate via sidebar to `/erp/purchase/order` → click `新增采购订单` (`/erp/purchase/order-form`). Verify `验收项目 2026年11月` and `验收一号现场仓` auto-selected; select supplier `验收建材供应商`. Add manual item via `+ 手填新辅材` (`验收焊条 J422`, `kg`, qty `10`, net price `15` → `确认加入`). Click `保存并审批` with 0 payment proofs; verify toast `审批前请先上传至少 1 张支付截图` and page stays on `/erp/purchase/order-form`.
- **Upload 2 payment + 2 receipt PNGs and approve.** Strictly scope file inputs to `div.col-span-6` containing `支付截图` (`order-pay-1.png`, `order-pay-2.png`) and `收据 / 货单` (`order-receipt-1.png`, `order-receipt-2.png`); verify 2 `.ant-image img` tiles loaded (`naturalWidth > 0`) in each. Capture `screenshots/purchase-proof-order-form.png`. Click `保存并审批` → toast `审批成功，已自动生成对应采购入库单`.
- **Verify order detail drawer, API, and DB.** Click `CGDD` link → verify 4 loaded images in `采购订单详情`; capture `screenshots/purchase-proof-order-detail.png`. Verify API `purchase-order/get` (`status: 20`, 2 `paymentProofImages`, 2 `proofImages`) and SQL `erp_fin_attachment` counts (`PURCHASE_ORDER: 2`, `PURCHASE_ORDER_PAYMENT_PROOF: 2`).
- **Verify purchase-in inheritance and approve.** Navigate via sidebar to `/erp/purchase/in`, click auto-generated `CGRK` link in `待审批` → verify 4 inherited images in `采购入库详情`; capture `screenshots/purchase-proof-in-detail.png`. Click fixed-right `入库`, verify `当前没有需要清空的 B 料旧结存，可直接审批。`, click `确定` → toast `审批成功`. Verify API `status: 20` and SQL `erp_fin_attachment` counts (`PURCHASE_IN: 2`, `PURCHASE_IN_PAYMENT_PROOF: 2`).
- **Verify purchase-return inheritance and extend to 3 images.** Navigate via sidebar to `/erp/purchase/return` → click `新增采购退货` → select `原采购入库单` (`CGRK...`) → verify 2 inherited images populate under `附件图片（选填）`. Upload `return-proof-3.png` → verify 3 loaded images; capture `screenshots/purchase-proof-return-form.png`. Submit (`操作成功`), verify API `proofImages.length === 3` and SQL `erp_fin_attachment` (`PURCHASE_RETURN: 3`). Open created `CGTH` row in detail mode, verify 3 loaded images, capture `screenshots/purchase-proof-return-detail.png`, and close.

## Gotchas

- `/erp/purchase/order-form` renders **three** `input[type="file"]` elements (header AI识图, `支付截图`, `收据 / 货单`). Always scope uploads to the `div.col-span-6` matching the section label.
- `FileServiceImpl` stores files at `yyyyMMdd/<filename>` without a timestamp suffix and `ProofImageUpload` deduplicates URLs, so every uploaded test PNG must have a unique filename and valid binary PNG bytes (checked by Apache Tika).
- Approving a purchase-in writes `erp_stock` (`owner_type = 'B'`), `erp_project_cost`, and `本月采购入库` KPIs on `/erp/home`; always run `purchase-proof` after `erp-home` in `--feature all`.
- `erp_purchase_return` requires an enabled `erp_account` (`900001` from `seed.sql`).
