---
name: verify-web-antd
description: "Launch, inspect, and drive the web-antd ERP application (Vue 3 + Ant Design Vue front end backed by the Spring Boot API) in an isolated local stack. Use when proving user-facing changes under frontend/apps/web-antd or their backend APIs through a real browser, screenshots, API readbacks, and PostgreSQL checks."
---

# Verify web-antd

Isolated local verification harness for `frontend/apps/web-antd` backed by the real Spring Boot API, PostgreSQL (`pgvector/pgvector:pg16`), and Redis (`redis:7`). Feature map: [features/README.md](./features/README.md).

Safety boundary: never point at production, `prod-*`, `common`, or shared local containers. Every created resource carries labels `verify-web-antd.owner=verify-web-antd-skill` and `verify-web-antd.run-id=<run-id>`. Runtime proof supplements (does not replace) Maven tests, frontend typecheck, and production build.

## Commands

Run from repository root (`run-id` matches `[a-z0-9][a-z0-9-]{5,56}` and must be unique):

```bash
# Full proof (launch -> doctor -> drive -> cleanup in finally)
node .agent/skills/verify-web-antd/scripts/verify.mjs prove --run-id <run-id> --feature all

# Stepwise
node .agent/skills/verify-web-antd/scripts/verify.mjs launch --run-id <run-id>
node .agent/skills/verify-web-antd/scripts/verify.mjs doctor --run-id <run-id>
node .agent/skills/verify-web-antd/scripts/verify.mjs drive --run-id <run-id> --feature <name|all>
node .agent/skills/verify-web-antd/scripts/verify.mjs cleanup --run-id <run-id>
node .agent/skills/verify-web-antd/scripts/verify.mjs seed --run-id <run-id>
```

- `--feature` takes a comma-separated list (default: `attendance-meal-matrix`); `all` order is `erp-home` → `attendance-meal-matrix` → `meal-record` → `daily-record` → `work-log-detail` → `finance-account` → `purchase-proof` → `ai-backup`.
- `--skip-build` reuses an existing `backend/yudao-server/target/yudao-server.jar` and records `build.skipped: true`; omit it when proving backend changes.

## Requirements & Isolation

- Linux/WSL2 with `ss`, `/proc`, POSIX process groups, and Docker.
- Java 21 + Maven (`PATH`, `/opt/jdk-21`, `/opt/maven`, or `JAVA_HOME`/`VERIFY_JAVA_BIN`/`VERIFY_MVN_BIN`), Node 24 (`VERIFY_NODE_BIN`), Playwright + Chromium under `frontend/node_modules` (`VERIFY_CHROMIUM_PATH` / `PLAYWRIGHT_CHROMIUM_EXECUTABLE_PATH`).
- Credentials from `VERIFY_USERNAME`/`VERIFY_PASSWORD`, else `VITE_APP_DEFAULT_*` in `frontend/apps/web-antd/.env.development`. Never print or commit secrets.
- `launch` forces `--spring.profiles.active=local`, `--yudao.security.mock-enable=false`, `--yudao.backup.runner-base-url=http://127.0.0.1:1`, `VITE_APP_CAPTCHA_ENABLE=false`, dynamic `127.0.0.1` ports, a fresh per-run DB password under `<tmp>/verify-web-antd/<run-id>/`, and imports `ruoyi-vue-pro.sql` + `quartz.sql` before Flyway and `scripts/seed.sql`.
- `doctor` is strictly read-only (16 checks implemented in `scripts/verify.mjs`: containers/labels, PG/Redis, Flyway max version, fixture counts, PID/start-time/PGID/ports, auth-off mock rejection, login + `REQUIRED_PERMISSIONS`, Vite HTTP, browser login probe, V78 `ai_operator` redline). Run it before driving and after any failed drive.

## Evidence & Cleanup

- Preserved evidence: `.local/verification/<run-id>/` (`run.json`, `build.json`, `launch.json`, `seed.json`, `doctor.json`, `drive.json`, `cleanup.json`, `logs-sanitized.txt`, `proof.json`, `screenshots/*.png`).
- Ephemeral scratch: `<system-temp>/verify-web-antd/<run-id>/` (override `VERIFY_RAW_ROOT`), deleted by `cleanup`.
- `cleanup` kills only manifest-recorded process groups whose PID, `/proc/<pid>/stat` start time, PGID, and run-id marker all match (`-Dverify.run.id=` / `VERIFY_RUN_ID=`), and removes only Docker containers/volumes bearing both owner and run-id labels.
- Verify zero leftovers after teardown:

```bash
docker ps -a --filter 'label=verify-web-antd.owner=verify-web-antd-skill'
docker volume ls --filter 'label=verify-web-antd.owner=verify-web-antd-skill'
test ! -e "${VERIFY_RAW_ROOT:-${TMPDIR:-/tmp}/verify-web-antd}/<run-id>"
```

## Helpers

| File | Role |
| :--- | :--- |
| `scripts/verify.mjs` | Executable CLI (`launch`, `seed`, `doctor`, `drive`, `cleanup`, `prove`). Use `--help` for flags. |
| `scripts/drive.mjs` | Playwright feature journeys, selectors, API readbacks, and SQL checks (invoked by `verify.mjs`). |
| `scripts/lib.mjs` | Shared constants (`FIXTURE`, `REQUIRED_PERMISSIONS`), launchers, API/login helpers, redaction. |
| `scripts/seed.sql` | Idempotent disposable-DB seed (switches `infra_file_config` `id=4` to DB master, seeds fixtures). |
| `scripts/vite.verify.config.ts` | Vite wrapper assigning isolated `VERIFY_VITE_CACHE_DIR`. |

Syntax check after editing scripts: `node --check .agent/skills/verify-web-antd/scripts/verify.mjs && node --check .agent/skills/verify-web-antd/scripts/drive.mjs`.
