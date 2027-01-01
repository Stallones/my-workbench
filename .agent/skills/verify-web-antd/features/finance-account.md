# Settlement accounts and bank transfers (V79)

结算账户 (`/erp/finance/account`) and 账户与收支 (`/erp/finance/account-ledger`) manage public/private bank archives, opening balances, 3-step bank transfers with fees and receipt uploads (`ACCOUNT_TRANSFER`), frozen snapshots, live ledger decomposition (`TRANSFER_OUT`/`TRANSFER_IN` internal, `TRANSFER_FEE` expense), and transfer withdrawal (soft-delete restoring balances).

## Sub-features

- `account-archive` — 4-char grouped bank numbers, conditional required fields (`PUBLIC` bank fields vs `PRIVATE` holder), whitespace stripping on save.
- `account-opening` — `期初维护` opening balance CRUD.
- `account-transfer-create` — auto-inferred `公转公`/`同行`/`跨行` tags, uppercase amount, fee total, overdraft warning, electronic receipt upload via `DBFileClient`.
- `account-transfer-detail` — frozen sender/recipient snapshots and loaded receipt image from both transfer list and ledger row `详情`.
- `account-ledger-and-withdraw` — ledger decomposition, `余额校验一致`, and `撤回` soft-deleting transfer + attachments (`deleted = 1`).

## How to get to it (user POV)

- Sidebar: `ERP 系统` → `财务管理` → `账户与收支` (`/erp/finance/account-ledger`).
- `/erp/finance/account` is hidden from sidebar; open via `管理` on `账户与收支`, return via `← 返回账户与收支`.
- Open `账户转账` from `结算账户` (`转账` on ledger); open `期初维护` from `结算账户`.

## Driving it with Playwright

Preconditions: fresh ready run (`erp_account` `900001` default public account, `infra_file_config` `id=4` DB master with `domain=""`).

- Run `node .agent/skills/verify-web-antd/scripts/verify.mjs drive --run-id <run-id> --feature finance-account` (implemented in `scripts/drive.mjs#driveFinanceAccount`).
- Covers: account validation + create (`PUBLIC` whitespace-stripped & `PRIVATE`), opening balance (`10000`), cross-bank transfer (`1000`, fee `5`, `TXN-VERIFY-001`, PNG receipt), transfer list/detail snapshots + API/DB checks, ledger reload (`余额校验一致`, `8995.00`/`1000.00`, `转账转出`/`转账手续费`, `详情`), and `撤回` (soft-delete DB check + restored balances).
- Uncovered: account edit/delete, default toggle, PDF receipt upload, and public overdraft rejection toast.

## Gotchas

- `seed.sql` switches `infra_file_config` `id=4` (`DBFileClientConfig`) to master with `domain=""` so uploads load same-origin without MinIO.
- Use unique filenames and valid binary image bytes (no timestamp suffix in `FileServiceImpl`; Apache Tika validates MIME).
- `TransferList`, `TransferForm`, and `TransferDetailModal` nest VbenModals (`div[role="dialog"]`); scope by title text and `.last()`.
- Both pages are `keep_alive=true`; run `page.reload()` after returning via `← 返回账户与收支` to fetch updated balances.
- `voidAccountTransfer` soft-deletes transfer and attachment rows (`deleted = 1`) rather than keeping a `status=40` row.
