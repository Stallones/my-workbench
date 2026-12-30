---
name: verify-web-antd
description: "Launch, inspect, and drive the web-antd ERP application (Vue 3 + Ant Design Vue front end backed by the Spring Boot API) in an isolated local stack. Use when proving user-facing changes under frontend/apps/web-antd or their backend APIs through a real browser, screenshots, API readbacks, and PostgreSQL checks."
---

# Verify web-antd

`verify-web-antd` is the project-local, agent-agnostic control skill for the primary surface of this repo: the single front end at `frontend/apps/web-antd`, talking to the real Spring Boot backend, PostgreSQL, and Redis. It runs an isolated local stack per run ID, seeds deterministic ERP labor fixtures, drives real browser journeys with Playwright, records UI/API/DB evidence, and cleans up without deleting evidence.

Use it for changes in the ERP overview, labor, finance account/transfer, purchase multi-proof, and backup console flows covered by the feature map:

- 概览与 AI 助手上下文 (`/erp/home`)
- 考勤就餐汇总 (`/erp/labor/attendance-meal-matrix`)
- 餐费台账 (`/erp/labor/meal-record`)
- 每日考勤餐费 (`/erp/labor/daily-record`)
- 工单详情 (`/erp/labor/work-log-detail`)
- 结算账户与账户转账（V79）(`/erp/finance/account-ledger`、`/erp/finance/account`)
- 采购多图凭证（订单 / 入库 / 退货）(`/erp/purchase/order`、`/erp/purchase/in`、`/erp/purchase/return`)
- 数据备份控制台（`/ai/backup`，fail-closed 隔离态）

Do not point it at production, `prod-*`, `common`, or shared local containers. Every resource it creates is labeled `verify-web-antd.owner=verify-web-antd-skill` and `verify-web-antd.run-id=<run-id>`. The skill proves runtime and user-facing behavior; it does not replace the repo's Maven tests, frontend typecheck, or production build.

## Launch

Run from the repository root:

```bash
node .agent/skills/verify-web-antd/scripts/verify.mjs launch --run-id <run-id>
```

Or run the complete proof in one command (see [Evidence](#evidence) for proof semantics):

```bash
node .agent/skills/verify-web-antd/scripts/verify.mjs prove --run-id proof-20261216-01 --feature all
```

Requirements:

- Linux or WSL2 with `ss`, `/proc`, POSIX process groups, and a Docker daemon usable by the current user.
- Java 21 and Maven on `PATH`, under `/opt/jdk-21` and `/opt/maven`, or through `JAVA_HOME` / `VERIFY_JAVA_BIN` / `VERIFY_MVN_BIN`.
- Node 24 on `PATH`. `VERIFY_NODE_BIN` overrides the executable used for Vite and child processes; otherwise the CLI reuses the Node process that launched it.
- Playwright installed under `frontend/node_modules` with a Chromium build (for example `cd frontend && pnpm exec playwright install chromium`). The headless launcher prefers `VERIFY_CHROMIUM_PATH` / `PLAYWRIGHT_CHROMIUM_EXECUTABLE_PATH`, then the newest installed headless shell, Playwright's resolved executable, and finally the newest full Chromium in the Playwright browser cache.
- Real verification credentials from `VERIFY_USERNAME` and `VERIFY_PASSWORD`, otherwise `VITE_APP_DEFAULT_USERNAME` and `VITE_APP_DEFAULT_PASSWORD` in `frontend/apps/web-antd/.env.development`. Secrets are never printed or stored in evidence.
- A unique run ID matching `[a-z0-9][a-z0-9-]{5,56}` (for example `proof-20261216-01`). `launch` refuses to reuse an existing `.local/verification/<run-id>/run.json`.

Launch sequence from an empty run directory:

1. Build `backend/yudao-server/target/yudao-server.jar` from current source with `mvn -B -pl yudao-server -am -Dmaven.test.skip=true -Dmaven.compiler.release=17 package` unless `--skip-build` is supplied. `--skip-build` requires an existing jar and records `skipped: true`; it does not prove the jar matches current backend source.
2. Start isolated PostgreSQL (`pgvector/pgvector:pg16`) and Redis (`redis:7`) containers on dynamically allocated `127.0.0.1` ports. Names: `verify-web-antd-<run-id>-pg` and `verify-web-antd-<run-id>-redis`; volume: `verify-web-antd-<run-id>-pgdata`.
3. Import `backend/sql/postgresql/ruoyi-vue-pro.sql` and `backend/sql/postgresql/quartz.sql`, then start the backend jar on `127.0.0.1:<free-port>` with `--spring.profiles.active=local`, isolated datasource and Redis URLs, `--yudao.security.mock-enable=false`, `--yudao.backup.runner-base-url=http://127.0.0.1:1` (isolates `/ai/backup` from any host WSL runner), Quartz disabled, and a fresh per-run database password stored only under the run's system temporary directory.
4. Start Vite for `frontend/apps/web-antd` on `127.0.0.1:<free-port>` through `.agent/skills/verify-web-antd/scripts/vite.verify.config.ts`, proxying `/admin-api` to the backend, with `VITE_APP_CAPTCHA_ENABLE=false` and isolated Vite cache/home directories.
5. Verify real API login and all required ERP permissions, verify the highest applied Flyway version equals the latest `V<number>__*.sql` file in `backend/yudao-server/src/main/resources/db/migration/`, verify the rendered login page in headless Chromium, then run `.agent/skills/verify-web-antd/scripts/seed.sql` and assert fixture counts.

Ready means `launch` returns `status: "ready"`, prints `[verify-web-antd] ready: http://127.0.0.1:<port>`, and writes `launch.json` with `backendUrl`, `frontendUrl`, `migration`, `seed`, `browserProbe`, and container ports. Teardown is `cleanup --run-id <run-id>`; a failed launch attempts cleanup automatically.

## Doctor

Run one read-only check whenever an instance looks off or before driving:

```bash
node .agent/skills/verify-web-antd/scripts/verify.mjs doctor --run-id <run-id>
```

`doctor` never re-seeds or mutates the app. It writes `doctor.json` and fails nonzero if any of these 16 checks fail:

| Check | What it proves |
| :--- | :--- |
| `postgresContainer` | The run's PostgreSQL container exists, is running, and carries the owner + run-id labels. |
| `redisContainer` | The run's Redis container exists, is running, and carries the owner + run-id labels. |
| `postgres` | `SELECT 1` succeeds through the run's database connection path. |
| `migration` | Applied Flyway max version equals the latest `V*__*.sql` migration file. |
| `fixtureSeed` | Read-only verification of exact fixture rows (`projects: 3`, `workers: 6`, `workLogs: 4`, `workLogItems: 5`, `mealRecords: 4`, `mealItems: 6`, `warehouses: 1`, `projectWarehouses: 1`, `suppliers: 1`, `accounts: 1`), exactly one default project, and `infra_file_config` `id=4` (`DBFileClientConfig`) set as master. |
| `redis` | `redis-cli ping` returns `PONG`. |
| `backendProcess` | Recorded backend PID is alive, start time and PGID match, and cmdline includes `-Dverify.run.id=<run-id>`. |
| `frontendProcess` | Recorded frontend PID is alive, start time and PGID match, and env includes `VERIFY_RUN_ID=<run-id>`. |
| `backendPort` | `ss` shows the backend port is listening by the recorded PID. |
| `frontendPort` | `ss` shows the frontend port is listening by the recorded PID. |
| `publishedContainerPorts` | Docker port mappings equal the recorded PostgreSQL/Redis ports and both are reachable on `127.0.0.1`. |
| `authReadiness` | Unauthenticated permission-info returns `401`, a fake `Bearer test1` token is rejected, and mock auth is off. |
| `realLoginAndPermissions` | Real API login succeeds and the user has all required ERP permissions from `.agent/skills/verify-web-antd/scripts/lib.mjs` (`REQUIRED_PERMISSIONS`). |
| `frontendHttp` | `GET /` returns HTTP 200 and contains `id="app"`. |
| `browserLoginProbe` | Headless Chromium renders the login page with username, password, and login button visible. |
| `aiOperatorRedline` | Read-only SQL verifies role `ai_operator` holds `0` active grants for the 6 permissions revoked in V78 (`erp:meal-record:confirm`, `erp:meal-record:unconfirm`, `erp:meal-record:delete`, `erp:construction-log:delete`, `erp:purchase-order:update-status`, `erp:purchase-in:update-status`). |

If `fixtureSeed` fails, run `seed --run-id <run-id>` (see Helpers) or launch a fresh run. `seed` upserts fixture rows; it does not undo arbitrary mutations, so a fresh run ID is safest for a clean baseline.

## Drive

Drive one feature or all mapped features against a ready run:

```bash
node .agent/skills/verify-web-antd/scripts/verify.mjs drive --run-id <run-id> --feature all
node .agent/skills/verify-web-antd/scripts/verify.mjs drive --run-id <run-id> --feature meal-record
node .agent/skills/verify-web-antd/scripts/verify.mjs drive --run-id <run-id> --feature attendance-meal-matrix,daily-record
```

`--feature` accepts a comma-separated list; it defaults to `attendance-meal-matrix`. `all` drives in this order:

1. `erp-home`
2. `attendance-meal-matrix`
3. `meal-record`
4. `daily-record`
5. `work-log-detail`
6. `finance-account`
7. `purchase-proof`
8. `ai-backup`

The order matters: `daily-record` creates the `2026-11-09` work log (status 5, total 435) and draft lunch meal (status 0, total 66); `work-log-detail` prefers that `2026-11-09` log when present and otherwise falls back to seed fixture `WGVERIFY-WL-20261110` (`2026-11-10`, total 470). Thus `work-log-detail` run alone proves the seed-fixture path, while `daily-record` followed by `work-log-detail` proves the cross-feature unlock path.

The driver:

- Logs in through the real login page (`input[placeholder="请输入用户名"]`, `input[placeholder="请输入密码"]`, `button[aria-label="login"]`) and also obtains a token through `POST /admin-api/system/auth/login` for read-only API checks.
- Uses a real headless Chromium context (1440×900, `zh-CN`, `Asia/Shanghai`) and navigates through the sidebar (`[data-layout-region="sidebar"]`): expands `ERP 系统` → `劳务管理` / `财务管理` / `采购管理`, or top-level `AI 管理`, then clicks the target route link. It collapses the right-hand AI dock via `button[aria-label="收起"]`.
- Uses stable selectors: ARIA labels, exact button text, `.ant-segmented-item`, `.ant-select-dropdown:visible`, `.ant-popconfirm:not(.ant-popover-hidden)`, `.ant-message-notice`, `div[role="dialog"]`, and VXE `.vxe-table--main-wrapper .vxe-body--row` / `.vxe-table--fixed-right-wrapper .vxe-body--row`.
- Performs all mutations through UI clicks, typing, and keyboard input; API requests and SQL queries are read-only readbacks.
- Writes evidence incrementally to `.local/verification/<run-id>/drive.json` so partial checks and screenshots survive a failure.

Feature recipes:

- [ERP overview and AI assistant context](./features/erp-home.md) — KPI cards, split todo inbox (finance redline vs business/AI), zero-count toggle, project filter toggle, stock/quick entries, and AI dock live context/route quick prompts (no LLM required).
- [Attendance and meal matrix](./features/attendance-meal-matrix.md) — amount-free attendance/hours/overtime/meal cards, color-coded two-row cells, detail, search, filters, empty project, month bounds, 31-day no-horizontal-scroll layout, API readback.
- [Meal ledger](./features/meal-record.md) — two-tab ledger (`餐费明细` + `餐费汇总单`), numeric column alignment/`tabular-nums`/no-`¥` check, item/settlement drawers, `编辑` cross-link, confirm into `CFHZ` meal settlement + `MEAL_SETTLEMENT` project cost, `去应付台账` handoff to `/erp/finance/payable-hub?tab=payable` for reason-required return reversal and soft-delete.
- [Daily attendance and meal record](./features/daily-record.md) — attendance capture/lock, `前往工单详情` cross-link, draft meal save (0 cost rows), `前往餐费台账` cross-link.
- [Work log detail](./features/work-log-detail.md) — stage list, fixture inspection, confirm into draft project payroll, return to draft, payroll removal, daily-record unlock.
- [Settlement accounts and bank transfers](./features/finance-account.md) — V79 bank archive validation, opening balance, cross-bank transfer with fee and PNG receipt upload, bank snapshots, ledger decomposition, transfer withdrawal.
- [Purchase multi-image proof attachments](./features/purchase-proof.md) — order payment-proof guard, 2+2 multi-image upload, purchase-in proof inheritance & approval, purchase-return inheritance + 3rd upload & detail preview.
- [Data backup and mirror sync](./features/ai-backup.md) — `/ai/backup` fail-closed isolated state, lazy `/status` mount, disabled controls, `1031123000` API checks, super-admin-only RBAC.

## Evidence

All proof artifacts live under `.local/verification/<run-id>/` (gitignored) and survive cleanup. Raw process scratch lives under `<system-temp>/verify-web-antd/<run-id>/` (configurable through `VERIFY_RAW_ROOT`) and is removed by cleanup.

Expected files:

- `run.json` — run manifest: status (`initializing` → `ready` → `stopped`/`failed`), build summary, container/process records, URLs, migration, seed, cleanup summary.
- `build.json` — backend build result (or `skipped: true` with jar size/mtime) and latest migration file.
- `launch.json` — readiness summary returned by `launch`.
- `seed.json` — deterministic fixture summary and row counts.
- `doctor.json` — all 16 check results and failures.
- `drive.json` — per-feature results: `ok`, `checks` (name, actual, expected/missing detail, `ok`), `apiReadbacks`, `dbChecks`, `screenshots`, `knownProductIssues` (currently `[]`), timestamps, and any `error`.
- `cleanup.json` — cleanup result: `ok`, `containersRemaining`, `processesRemaining`, `evidencePreserved`, `rawDirRemoved`, removed containers/volumes, errors.
- `logs-sanitized.txt` — sanitized tails of build, backend console/app, and Vite logs; passwords, tokens, cookies, and secrets are redacted.
- `proof.json` — written by `prove`, including step summaries and `missingEvidence`.
- `screenshots/*.png` — full viewport captures of action and resulting state.

Proof standards:

- Exercise the real user path: real UI login, sidebar navigation, clicks, typing, selects, popconfirms, and keyboard actions. Never mutate through internal setters or test-only endpoints.
- Capture both the action and the resulting state, not just a final screen. Mutations are paired with toast/tag/status assertions, a screenshot, an API readback, and a PostgreSQL check.
- Verify side effects where the behavior crosses surfaces: `erp_meal_settlement` and `MEAL_SETTLEMENT` `erp_project_cost` rows on meal confirm/return, `erp_payroll` and work-log item `payroll_id` on work-log confirm/return, and project-cost/payroll page APIs.
- Mock only where a production boundary already isolates the external system. This stack uses real local Postgres, Redis, backend, and frontend; the only disabled boundary is dev captcha (`VITE_APP_CAPTCHA_ENABLE=false`) and backend mock auth is explicitly forced off and checked.
- `prove` registers `launch`, `doctor`, `drive`, and `cleanup`; it always attempts cleanup in `finally`, then requires all expected evidence files to be non-empty, at least one screenshot, and the manifest to be `stopped` before writing `proof.json` with `ok: true`. A failure still preserves evidence and exits nonzero.
- Use a full proof without `--skip-build` when validating the skill or a backend change; `--skip-build` reuses a prebuilt jar and records that fact.

## Cleanup

Tear down a run explicitly:

```bash
node .agent/skills/verify-web-antd/scripts/verify.mjs cleanup --run-id <run-id>
```

`prove` always runs cleanup after launch/doctor/drive, including on failure. `launch` also cleans up automatically if any setup step fails. After an interrupted manual `drive`, run cleanup with the same run ID.

Cleanup safety and scope:

- Stops only the backend and frontend processes recorded in the run manifest. It verifies the PID is alive, `/proc/<pid>/stat` start time matches the recorded start time, the process group matches the detached launch PGID, and the run-id marker matches (`-Dverify.run.id=` for backend, `VERIFY_RUN_ID=` for frontend). It sends `SIGTERM` to that process group, then `SIGKILL` only to that same group if needed. It never kills by process name.
- Removes only Docker containers and volumes whose labels match both `verify-web-antd.owner=verify-web-antd-skill` and `verify-web-antd.run-id=<run-id>`, plus the run's manifest-recorded container/volume after re-checking those labels. Other runs and unrelated containers are untouched.
- Removes `<system-temp>/verify-web-antd/<run-id>` (temporary database password, logs, isolated home/tmp/cache).
- Preserves `.local/verification/<run-id>` and all screenshots/JSON/sanitized logs. `cleanup.json` records `evidencePreserved: true`, `rawDirRemoved: true`, `containersRemaining: 0`, and `processesRemaining: 0` on success.

After cleanup, independently confirm no leftovers:

```bash
docker ps -a --filter 'label=verify-web-antd.owner=verify-web-antd-skill'
docker volume ls --filter 'label=verify-web-antd.owner=verify-web-antd-skill'
test ! -e "${VERIFY_RAW_ROOT:-${TMPDIR:-/tmp}/verify-web-antd}/<run-id>"
```

## Maintenance

Run `/maintain-verification-skill` when routes, menus, selectors, status transitions, permissions, or fixture expectations change. Audit source readers against each feature map in parallel, update the map and driver together, then run one fresh full proof. Keep the `Sub-features` section as product scope, and make the `Driving it with Playwright` section state the exact covered paths and uncovered branches; never describe an assertion the driver does not make.

## Helpers

| File | Role | Invocation |
| :--- | :--- | :--- |
| `scripts/verify.mjs` | Executable CLI for `launch`, `seed`, `doctor`, `drive`, `cleanup`, and `prove`. Parses options, owns run isolation, builds backend, launches containers/processes, runs doctor, invokes feature drivers, writes evidence, and sanitizes logs. | `node .agent/skills/verify-web-antd/scripts/verify.mjs <command> [options]`; use `--help` for usage. |
| `scripts/lib.mjs` | Shared ES module: paths, image names, fixture constants, required permissions, tool discovery, run-key/evidence paths, credentials loading, API/login helpers, headless Chromium launch, screenshot capture, redaction, and retry helper. | Imported by `verify.mjs` and `drive.mjs`; not a CLI. |
| `scripts/drive.mjs` | ES module exporting `driveFeatures`; implements the eight Playwright feature journeys, exact selector helpers, checks, API readbacks, DB checks, and per-feature screenshots. | Invoked through `verify.mjs drive --run-id <id> --feature <name|all>` or `prove`; not a standalone CLI. |
| `scripts/seed.sql` | Idempotent fixture seed for this run's disposable PostgreSQL container: `infra_file_config` DB master switch (`id=4`), projects, workers, work logs/items, meal records/items, baseline warehouse/project-warehouse/supplier/account, and sequence bumps. | Runs during `launch`/`prove`, or explicitly via `node .agent/skills/verify-web-antd/scripts/verify.mjs seed --run-id <id>`. Never run outside the run's isolated container. |
| `scripts/vite.verify.config.ts` | Wraps `frontend/apps/web-antd/vite.config` and sets an isolated cache directory via `VERIFY_VITE_CACHE_DIR`. | Used by `verify.mjs launch`; not invoked directly. |

Useful verification and environment controls:

- Syntax check after editing scripts: `node --check .agent/skills/verify-web-antd/scripts/verify.mjs` and `node --check .agent/skills/verify-web-antd/scripts/drive.mjs`.
- Tool overrides: `VERIFY_NODE_BIN`, `VERIFY_JAVA_BIN`, `VERIFY_MVN_BIN`, `VERIFY_DOCKER_BIN`, `VERIFY_CHROMIUM_PATH` (or `PLAYWRIGHT_CHROMIUM_EXECUTABLE_PATH`), `VERIFY_RAW_ROOT`, `JAVA_HOME`.
- Credentials: `VERIFY_USERNAME` / `VERIFY_PASSWORD` override the dev defaults.
- Debugging: `VERIFY_DEBUG=1` includes sanitized stack traces in failure evidence; raw logs under `<system-temp>/verify-web-antd/<run-id>/` exist only until cleanup.
