# Data backup and mirror sync (`/ai/backup`)

数据备份 (`/ai/backup`) is the super-admin console for scheduled backups, `common` dual-DB hot mirror sync, Windows directory archiving, and manual removable-media cold backups. When `yudao.backup.enabled=false` (default in the isolated `local` stack) or the external WSL runner is unreachable, the page fails closed: it loads `/status` only, locks all write/trigger controls, and refuses non-status API calls with error code `1031123000`.

## Sub-features

- `backup-status-lazy` calls only `GET /admin-api/erp/ai/backup/status` on mount when disabled or offline (never `/drives` or `/runs`, zero error toasts).
- `backup-locked-ui` displays `DEV`, `默认关闭`, `WSL Runner 离线`, the disabled warning alert, backend default config values (`02:00`, `36`, `7`, `my-workbench-backups`), all 3 target cards (`common`, Windows archive, removable media), empty history table (`暂无备份运行记录`), and disables all 5 mutation buttons while hiding `从镜像库刷新 dev 主库` (`allowDevRefresh: false`).
- `backup-fail-closed-api` confirms `/drives`, `/runs`, `/config`, `/run`, `/refresh-dev`, and `/verify` all return `1031123000` (`BACKUP_FEATURE_DISABLED`) when disabled.
- `backup-rbac` verifies `system_menu` (`31704`, `31750`–`31753`) and `system_role_menu` grant backup permissions strictly to `role_id = 1` (`super_admin`), never to `role_id = 300` or `ai_operator`.

## How to get to it (user POV)

- Log in as `super_admin` (`admin`), expand top-level `AI 管理` in the sidebar, and click `数据备份` (`/ai/backup`).
- Note the frontend route is `/ai/backup`, **not** `/erp/ai/backup` (which is the backend API prefix `/admin-api/erp/ai/backup/*`).

## Driving it with Playwright

Preconditions:

- A ready fresh run (`launch` + `doctor`, or `prove`) where backend runs with `--spring.profiles.active=local` (`ERP_BACKUP_ENABLED=false`) and `--yudao.backup.runner-base-url=http://127.0.0.1:1` (isolating against any host WSL runner on port `18990`).
- User logged in with `REQUIRED_PERMISSIONS` (`erp:backup:{query,config,run,refresh-dev}`).
- Run with `node .agent/skills/verify-web-antd/scripts/verify.mjs drive --run-id <run-id> --feature ai-backup` (or `--feature all`).

- **Coverage boundary.** Verifies the real fail-closed local state (`featureEnabled=false`, `runnerOnline=false`), lazy mount requests, disabled controls, backend fail-closed error codes, and PostgreSQL RBAC. Does not mock or run the external WSL backup runner (so live backup runs, `刷新盘符`, `保存策略`, and `从镜像库刷新 dev 主库` modal execution are outside isolated-stack scope).
- **Open page with request listener.** Record `/admin-api/erp/ai/backup/*` requests while navigating via sidebar `AI 管理` → `数据备份` (`/ai/backup`). Wait for `数据备份与镜像同步`. Assert only `/admin-api/erp/ai/backup/status` fired and zero `.ant-message-error` toasts appeared.
- **Verify API status and locked UI.** Read `GET /admin-api/erp/ai/backup/status`; assert `featureEnabled: false`, `environment: 'DEV'`, `allowDevRefresh: false`, `runnerOnline: false`, and backend config defaults (`02:00`, `36`, `7`, `my-workbench-backups`). Confirm UI displays `DEV`, `默认关闭`, `WSL Runner 离线`, warning alert `备份功能当前处于关闭状态，所有写入与触发操作已锁定`, `未初始化`, `my_workbench_prod_mirror`, `my-workbench-prod-mirror`, `仅手动/未启用`, `仅手动触发 · 不参与定时`, and `暂无备份运行记录`. Confirm `当前任务进度` and `从镜像库刷新 dev 主库` are absent. Confirm all 5 mutation buttons are `disabled`. Click `刷新状态` and verify zero error toasts. Capture `screenshots/ai-backup-disabled.png`.
- **Verify fail-closed endpoints.** Call `GET /drives`, `GET /runs`, `PUT /config`, `POST /run`, `POST /refresh-dev`, and `POST /verify` with auth token; assert each returns `code === 1031123000`.
- **Verify RBAC in PostgreSQL.** Query `system_menu` (`31704`, `31750`–`31753`) and `system_role_menu`; assert all 5 rows exist and are granted strictly to `role_id = 1` (`super_admin`), zero grants to any other role.

## Gotchas

- `verify.mjs` passes `--yudao.backup.runner-base-url=http://127.0.0.1:1` so a real host WSL runner listening on `18990` cannot leak `runnerOnline: true` into an isolated run.
- No `erp_backup_*` PostgreSQL tables exist; the external runner owns config and run persistence.
- `刷新盘符` and `刷新列表` are intentionally not disabled in the UI; clicking them while locked calls `/drives` or `/runs` and displays an expected error toast (`1031123000` / `1031123001`).
- Pure Ant Design Vue components (no VXE Grid) and no custom root class on `<Page>`.
