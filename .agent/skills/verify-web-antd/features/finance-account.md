# Settlement accounts and bank transfers (V79)

结算账户 (`/erp/finance/account`) and 账户与收支 (`/erp/finance/account-ledger`) manage bank archives for public/private settlement accounts, opening balances, cross-bank/same-bank account transfers with fees and electronic receipt attachments, frozen bank snapshots, transfer withdrawal/reversal, and live fund-ledger decomposition.

## Sub-features

- `account-archive` lists accounts with 4-char-grouped bank account numbers, validates required public-account bank fields (`accountHolderName`, `bankAccountNo`, `bankName`), strips internal whitespace on save, and toggles `持有人` as required when creating `PRIVATE` accounts (bank fields optional).
- `account-opening` maintains account opening balances via `期初维护` (`账户期初维护` → `新增账户期初`) so public accounts have funds available prior to transferring out.
- `account-transfer-create` runs the 3-step `新增账户转账` modal with auto-inferred `公转公`/`同行`/`跨行` tags, Chinese uppercase amount, total deduction including fee, live public overdraft warning, purpose/bankTxnNo inputs, and electronic receipt image upload via `DBFileClient` (`biz_type = 'ACCOUNT_TRANSFER'`).
- `account-transfer-detail` opens `转账详情` from both the transfer list modal and the account ledger row `详情` action, showing frozen sender/recipient bank snapshots and loaded electronic receipt images.
- `account-ledger-and-withdraw` decomposes transfers on `/erp/finance/account-ledger` into `TRANSFER_OUT` (internal), `TRANSFER_IN` (internal), and `TRANSFER_FEE` (expense), maintains `余额校验一致`, and withdraws the transfer via `撤回` (`deleted = 1` on transfer and attachments, restoring balances).

## How to get to it (user POV)

- Log in, expand `ERP 系统` → `财务管理`, and choose `账户与收支` (`/erp/finance/account-ledger`).
- `/erp/finance/account` (`结算账户`) is intentionally hidden from the sidebar; open it via the left-panel `管理` button on `/erp/finance/account-ledger`, and return via `← 返回账户与收支`.
- Open `账户转账` from the toolbar button on `/erp/finance/account` or the `转账` button on `/erp/finance/account-ledger`.
- Open `期初维护` from `/erp/finance/account`.

## Driving it with Playwright

Preconditions:

- A ready fresh run (`launch` + `doctor`, or `prove`) with deterministic seed (`erp_account` `900001` `验收建行基准户` default public account, `infra_file_config` `id=4` `DBFileClientConfig` master with `domain=""`).
- User logged in with `REQUIRED_PERMISSIONS` (`erp:account:{query,create,update,delete}`, `erp:account:transfer:{query,create,void}`, `erp:fund-ledger:{query,update}`).
- Run with `node .agent/skills/verify-web-antd/scripts/verify.mjs drive --run-id <run-id> --feature finance-account` (or `--feature all`).

- **Coverage boundary.** Drives public/private account creation (with required validation), opening balance, cross-bank transfer with fee and PNG receipt upload, transfer detail snapshots, ledger decomposition, and transfer withdrawal. Does not exercise account edit/delete, default-account toggle, PDF receipt upload, or public overdraft rejection toast.
- **Open ledger and enter account management.** Navigate via sidebar to `/erp/finance/account-ledger`; confirm `验收建行基准户` and `中国建设银行 · 尾号 8901`. Click `管理` → `/erp/finance/account`; verify row displays `6227 0000 1234 5678 901`.
- **Validate and create public & private accounts.** Open `新增结算账户`, submit empty to verify 3+ validation errors (`开户户名`, `银行账号`, `开户银行`). Fill cross-bank public account `验收工行公户` (`6222 0200 9876 5432 109`, `中国工商银行`, branch/city/union no), submit → toast `操作成功`, verify API strips whitespace (`6222020098765432109`). Create private account `验收备用金私户` (`私户/借支户`, `持有人` `验收出纳`, blank bank fields) → toast `操作成功`. Capture `screenshots/finance-account-list.png`.
- **Add opening balance.** Click `期初维护` → `新增期初`, select `验收建行基准户`, keep default today opening date, balance `10000` → toast `账户期初保存成功`; close modal and verify row shows `10000.00`.
- **Create cross-bank transfer with fee and receipt.** Click `账户转账` → `新增转账`. Verify default `验收建行基准户` and `当前可用余额：10000.00 元`. Select `转入账户` `验收工行公户`; verify `公转公`, `跨行`, and `已按双方开户行自动识别`. Fill amount `1000` (`大写金额：壹仟元整`), fee `5` (`转出账户实扣合计：1005.00 元`), purpose `内部调拨`, bankTxnNo `TXN-VERIFY-001`, upload `transfer-receipt-1.png` (`回单上传成功` + preview thumbnail), remark `验收跨行转账` → toast `转账登记成功`.
- **Inspect list, detail modal, API, and DB.** Confirm transfer list row shows `公转公`, `跨行`, `1000.00`, `5.00`, `内部调拨`, `TXN-VERIFY-001`, `1 张`; capture `screenshots/finance-account-transfer-list.png`. Click `详情`; verify `付款方（转出）`, `收款方（转入）`, both bank names/holders, `壹仟元整`, `TXN-VERIFY-001`, and loaded `<img>` under `电子回单 / 转账凭证`; capture `screenshots/finance-account-transfer-detail.png`. Verify API `account-transfer/get` and SQL `erp_fin_account_transfer` (`fee_amount = 5`, `cross_bank = true`, bank snapshots, `deleted = 0`) + `erp_fin_attachment` (`ACCOUNT_TRANSFER`, 1 active row).
- **Verify ledger decomposition and withdraw transfer.** Click `← 返回账户与收支`, reload for fresh state, confirm `余额校验一致`, `8995.00`, and `1000.00`. Click `验收建行基准户` card; verify `转账转出` (`1000.00`) and `转账手续费` (`5.00`), click `详情` → verify `转账详情` opens with `transferNo`; capture `screenshots/finance-account-ledger.png`. Open `转账` → click `撤回` → confirm popconfirm → toast `已撤回删除，账户余额已恢复`. Verify SQL soft-deletes both transfer and attachment (`deleted = 1`) and API `account-balances` restores `验收建行基准户` (`10000`) and `验收工行公户` (`0`). Capture `screenshots/finance-account-transfer-withdrawn.png`.

## Gotchas

- `infra_file_config` in `ruoyi-vue-pro.sql` defaults `id=22` (dummy Qiniu S3) as master; `seed.sql` switches `id=4` (`DBFileClientConfig`) to master with `domain=""` so uploads persist in `infra_file_content` and load same-origin via Vite `/admin-api/infra/file/4/get/...`.
- Every uploaded image must use a unique filename and valid binary image bytes (Apache Tika validates MIME type; `FileServiceImpl` uses `yyyyMMdd/<filename>` without timestamp suffix).
- `TransferList`, `TransferForm`, and `TransferDetailModal` nest VbenModals (`div[role="dialog"]`); always scope modal selectors by title text and `.last()`.
- Both `/erp/finance/account` and `/erp/finance/account-ledger` are `keep_alive=true`; returning to ledger via `← 返回账户与收支` needs a `page.reload()` to read fresh post-transfer balances.
- `erp_fin_account_transfer` withdrawal soft-deletes the row and its `erp_fin_attachment` rows (`deleted = 1`) rather than keeping a voided status row.
