# Data backup and mirror sync (`/ai/backup`)

Super-admin console (`/ai/backup`) for scheduled backups, `common` hot mirror sync, Windows archiving, and manual cold backups. In the isolated `local` stack (`yudao.backup.enabled=false`, runner URL isolated to `http://127.0.0.1:1`), it fails closed: `/status` only on mount, controls locked, non-status APIs rejected with `1031123000` (`BACKUP_FEATURE_DISABLED`; when `enabled=true` and runner is offline, non-status calls return `1031123001` `BACKUP_RUNNER_OFFLINE`).

## Sub-features

- `backup-status-lazy` — only `GET /status` fires on mount when disabled (zero error toasts).
- `backup-locked-ui` — `DEV` / `默认关闭` / `WSL Runner 离线` warning state, 3 target cards, empty history, 5 mutation buttons disabled, `从镜像库刷新 dev 主库` & `当前任务进度` hidden (`allowDevRefresh: false`).
- `backup-fail-closed-api` — non-status endpoints (`/drives`, `/runs`, `/config`, `/run`, `/refresh-dev`, `/verify`) return `1031123000`.
- `backup-rbac` — `system_menu` (`31704`, `31750`–`31753`) granted solely to `role_id = 1` (`super_admin`).

## How to get to it (user POV)

- Log in as `super_admin`, expand `AI 管理` → `数据备份` (`/ai/backup`; backend prefix is `/admin-api/erp/ai/backup/*`).

## Driving it with Playwright

Preconditions: fresh ready run (`--spring.profiles.active=local`, `--yudao.backup.runner-base-url=http://127.0.0.1:1`, `ERP_BACKUP_ENABLED=false`).

- Run `node .agent/skills/verify-web-antd/scripts/verify.mjs drive --run-id <run-id> --feature ai-backup` (implemented in `scripts/drive.mjs#driveAiBackup`).
- Covers: lazy `/status`-only mount check, `/status` JSON defaults (`02:00`, `36`, `7`, `my-workbench-backups` on API payload), locked UI labels and 5 disabled buttons, `刷新状态` clean click, 6 fail-closed endpoint checks returning `1031123000`, and PG RBAC grant check (`role_id = 1` only).
- Uncovered: live runner backup execution, `GET /runs/{runId}`, `刷新盘符`, `保存策略`, and `从镜像库刷新 dev 主库` modal.

## Gotchas

- `verify.mjs` overrides `--yudao.backup.runner-base-url=http://127.0.0.1:1` so a host WSL runner on `18990` cannot leak `runnerOnline: true`.
- When `enabled=false`, `ErpBackupServiceImpl` forces `allowDevRefresh: false` regardless of `application-local.yaml`.
- No `erp_backup_*` PostgreSQL tables exist; the external runner owns state.
- `刷新盘符` and `刷新列表` remain clickable while locked and intentionally surface `1031123000`/`1031123001` error toasts if pressed.
