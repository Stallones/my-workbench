# Web-antd verification map

Single source for user-facing verification of `frontend/apps/web-antd` via `.agent/skills/verify-web-antd/scripts/verify.mjs`. Concrete fixture IDs, amounts, permissions, and Playwright selectors live in `scripts/lib.mjs`, `scripts/seed.sql`, and `scripts/drive.mjs`—do not duplicate them here.

## Baseline & Ordering Rules

- Always drive a `status: "ready"`, `doctor.ok: true` isolated run. Use a fresh run ID when asserting clean seed counts (`seed --run-id` upserts fixtures; it does not undo mutations).
- Viewport: headless Chromium `1440×900`, `zh-CN`, `Asia/Shanghai`. Collapse the right-hand AI dock (`button[aria-label="收起"]`) before layout checks.
- Cross-feature order in `--feature all`:
  1. `erp-home` first on untouched seed (later journeys mutate KPIs/todos).
  2. `attendance-meal-matrix` and `meal-record` before `daily-record` (which adds a `2026-11-09` draft meal and work log).
  3. `daily-record` before `work-log-detail` so `work-log-detail` exercises the created `2026-11-09` log (standalone `work-log-detail` falls back to seed fixture `WGVERIFY-WL-20261110`).
  4. `purchase-proof` after `erp-home` (approving purchase-in writes stock, project cost, and KPIs).
- Vben `keep_alive` tabs cache state across sidebar navigation; force a refresh (UI bounce/search or `page.reload()`) after cross-tab mutations.
- Mutations must go through the real UI; `apiGet` and `dbQuery` are read-only readbacks.
- Each feature doc follows: H1 summary, then four H2s: `Sub-features`, `How to get to it (user POV)`, `Driving it with Playwright`, `Gotchas`.

## Features

- [ERP overview and AI assistant context](./erp-home.md) — `/erp/home` KPIs, split todo inbox, local project filter, AI dock context/prompts.
- [Attendance and meal matrix](./attendance-meal-matrix.md) — `/erp/labor/attendance-meal-matrix` amount-free cards, two-row color cells, search/range filter, 31-day no-overflow layout.
- [Meal ledger](./meal-record.md) — `/erp/labor/meal-record` two-tab ledger, `CFHZ` settlement confirm (`MEAL_SETTLEMENT`), payable-hub reason-required return reversal.
- [Daily attendance and meal record](./daily-record.md) — `/erp/labor/daily-record` attendance lock, draft meal save (0 cost rows), cross-links.
- [Work log detail](./work-log-detail.md) — `/erp/labor/work-log-detail` confirm into V86 unified `ALL` company merged payroll + `erp_payroll_item_alloc`, return & daily-record unlock.
- [Settlement accounts and bank transfers](./finance-account.md) — `/erp/finance/account-ledger` & `/erp/finance/account` V79 bank archives, opening balance, transfer + receipt, ledger decomposition, withdraw.
- [Purchase multi-image proof attachments](./purchase-proof.md) — `/erp/purchase/{order,in,return}` payment-proof guard, 2+2 upload, backend inheritance, return proof extension.
- [Data backup and mirror sync](./ai-backup.md) — `/ai/backup` fail-closed isolated state, lazy `/status`, `1031123000` API guard, `super_admin`-only RBAC.
