# 分层备份与同步运行手册（Layered Backup & Sync）

> 适用：本机 WSL2；生产源端严格只读，写入仅允许指向 `common` 镜像库/桶、Windows 本地归档目录和可移动存储。  
> **安全边界**：本手册与备份产物均不包含 `AI_CRYPTO_KEY` 等外部主密钥，恢复后必须从独立密码库提供。

## 1. 目标分层

- `COMMON_MIRROR` → `postgresql/my_workbench_prod_mirror` + `minio/my-workbench-prod-mirror`（严禁写开发库 `my-workbench`）
- `WINDOWS_ARCHIVE` → `/mnt/<letter>/<subdir>/YYYYMMDD-HHMMSS/`
- `REMOVABLE_MEDIA` → `/mnt/<letter>/<removableSubdir>/YYYYMMDD-HHMMSS/`（默认 `workbench-cold-backups`）
- `DEV_REFRESH`（仅手动确认 `REFRESH_DEV`）→ `postgresql/my-workbench` + `minio/my-workbench` + 清理 Redis `file_config*`

## 2. 首次初始化与启动 Runner

```bash
cd /home/marcus/project/my-workbench

# 首次运行自动生成 .local/backup-runner/runner.env（权限 0600，含随机 RUNNER_TOKEN 与全部默认变量）
./deploy/backup-runner/start-runner.sh
```

> 默认状态目录为 `.local/backup-runner/`（可通过 `BACKUP_RUNNER_STATE_DIR` 覆盖），禁提交。变量默认值与说明以 `deploy/backup-runner/start-runner.sh` 生成的 `runner.env` 为准。

## 3. 配置 `systemd --user` 常驻与 `linger`

```bash
mkdir -p ~/.config/systemd/user
cp /home/marcus/project/my-workbench/deploy/backup-runner/workbench-backup-runner.service.example \
   ~/.config/systemd/user/workbench-backup-runner.service

# 核对 WorkingDirectory / ExecStart 后启用
systemctl --user daemon-reload
systemctl --user enable --now workbench-backup-runner.service
sudo loginctl enable-linger "$USER"

systemctl --user status workbench-backup-runner.service
journalctl --user -u workbench-backup-runner.service -n 50 --no-pager
```

## 4. 在业务后端启用备份控制台

```bash
export ERP_BACKUP_ENABLED=true
export ERP_BACKUP_RUNNER_URL=http://127.0.0.1:18990
export ERP_BACKUP_RUNNER_TOKEN="$(sed -n 's/^RUNNER_TOKEN=//p' .local/backup-runner/runner.env)"
```

本地 `local`/`dev` 默认关闭（`ERP_BACKUP_ENABLED=false`），测试时需显式开启；生产 `prod` profile 与 `deploy/docker-compose.prod.yaml` 默认开启，可用 `ERP_BACKUP_ENABLED=false` 显式关闭。

> 切勿写入 `.env.production` 或提交密钥。后端在 Docker 容器内运行时，按实际网桥地址配置 `ERP_BACKUP_RUNNER_URL` 与 Runner 的 `RUNNER_HOST` / `RUNNER_ALLOWED_IPS`。

## 5. 校验快照完整性

```bash
cd /mnt/d/workbench-backups/20261220-030000
sha256sum -c SHA256SUMS
docker exec -i postgresql pg_restore --list < pg/my_workbench.dump | head -n 40
```

快照包含 `pg/my_workbench.dump`、`pg/tables.json`、`minio/my-workbench.tar`（未压缩 PAX TAR）、`minio/objects.json`、可选 `ai-memory/ai-memory.tar`、`manifest.json` 与 GNU 兼容 `SHA256SUMS`。

## 6. 手动冷恢复流程（仅恢复到隔离空环境）

切勿未经授权直接覆盖运行中的生产库。

1. **校验快照完整性**：
   ```bash
   SNAP="/mnt/d/workbench-backups/<YYYYMMDD-HHMMSS>"
   (cd "$SNAP" && sha256sum -c SHA256SUMS)
   cat "$SNAP/manifest.json"
   ```
   确认 `crossStoreCheck.passed == true` 并记录 `sourceFlywayVersion`。

2. **恢复 PostgreSQL 到空目标库**（示例 `my_workbench_restore`）：
   ```bash
   docker exec postgresql psql -U postgres -c 'CREATE DATABASE "my_workbench_restore";'
   docker exec postgresql psql -U postgres -d my_workbench_restore -c 'CREATE EXTENSION IF NOT EXISTS vector;'
   docker exec -i postgresql pg_restore -U postgres -d my_workbench_restore \
     --exit-on-error --no-owner --no-acl < "$SNAP/pg/my_workbench.dump"
   ```

3. **校验表与 Flyway 版本**：
   ```bash
   docker exec postgresql psql -U postgres -d my_workbench_restore -c \
     "SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 5;"
   ```
   并与 `$SNAP/pg/tables.json` 核对。

4. **恢复 MinIO 对象**：
   - 按 `$SNAP/minio/my-workbench.tar` 原样上传对象键（保留 UTF-8 中文和冒号路径），并与 `$SNAP/minio/objects.json` 的 `sha256` / `size` 对齐。
   - 切到本地 `dev` 调试时，重映射 `infra_file_config`（`storage = 20`）的 `endpoint` / `domain` / `bucket` / `accessKey` / `accessSecret`，保留 `@class` 为 `cn.iocoder.yudao.module.infra.framework.file.core.client.s3.S3FileClientConfig`，随后清理 Redis `file_config*` 缓存。

5. **恢复 AI Memory（如包含 `ai-memory/ai-memory.tar`）**：
   ```bash
   docker exec -i <target-workbench-container> tar -xf - -C /data < "$SNAP/ai-memory/ai-memory.tar"
   ```

6. **注入外部密钥与启动应用**：
   - 从独立密码库注入 `AI_CRYPTO_KEY`（否则 `erp_ai_model_config` 无法解密）。
   - 启动应用并验证文件下载、AI 配置解密与核心业务查询；用于 `dev` 分支时重启本地后端以自动执行领先迁移。
