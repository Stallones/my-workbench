# 分层备份与同步运行手册

> 生产源端严格只读；写入仅限 `common` 镜像库/桶、Windows 归档与可移动存储。  
> **安全边界**：备份产物不含 `AI_CRYPTO_KEY` 等外部主密钥，恢复时须从独立密码库注入。

## 1. 目标分层

- `COMMON_MIRROR` → `postgresql/my_workbench_prod_mirror` + `minio/my-workbench-prod-mirror`（禁写开发库 `my-workbench`）
- `WINDOWS_ARCHIVE` → `/mnt/<letter>/<subdir>/YYYYMMDD-HHMMSS/`
- `REMOVABLE_MEDIA` → `/mnt/<letter>/<removableSubdir>/YYYYMMDD-HHMMSS/`（默认 `workbench-cold-backups`）
- `DEV_REFRESH`（仅手动确认 `REFRESH_DEV`）→ `postgresql/my-workbench` + `minio/my-workbench` + 清理 Redis `file_config*`

## 2. 初始化与常驻 Runner

```bash
cd /home/marcus/project/my-workbench
# 首次运行自动生成 .local/backup-runner/runner.env（0600，含随机 RUNNER_TOKEN 与默认变量）
./deploy/backup-runner/start-runner.sh
```

`systemd --user` 常驻：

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

## 3. 业务后端接入变量

```bash
export ERP_BACKUP_ENABLED=true
export ERP_BACKUP_RUNNER_URL=http://127.0.0.1:18990
export ERP_BACKUP_RUNNER_TOKEN="$(sed -n 's/^RUNNER_TOKEN=//p' .local/backup-runner/runner.env)"
```

> 勿写入 `.env.production` 或提交密钥。后端在容器内时按实际网桥配置 `ERP_BACKUP_RUNNER_URL` 与 Runner 的 `RUNNER_HOST` / `RUNNER_ALLOWED_IPS`。

## 4. 校验快照

```bash
cd /mnt/d/workbench-backups/<YYYYMMDD-HHMMSS>
sha256sum -c SHA256SUMS
docker exec -i postgresql pg_restore --list < pg/my_workbench.dump | head -n 40
```

内容：`pg/my_workbench.dump`、`pg/tables.json`、`minio/my-workbench.tar`（未压缩 PAX TAR）、`minio/objects.json`、可选 `ai-memory/ai-memory.tar`、`manifest.json`、`SHA256SUMS`。

## 5. 隔离冷恢复（禁未经授权覆盖运行中生产库）

1. **校验**：`(cd "$SNAP" && sha256sum -c SHA256SUMS) && cat "$SNAP/manifest.json"`，确认 `crossStoreCheck.passed == true` 并记录 `sourceFlywayVersion`。
2. **恢复 PG 到空库**：
   ```bash
   docker exec postgresql psql -U postgres -c 'CREATE DATABASE "my_workbench_restore";'
   docker exec postgresql psql -U postgres -d my_workbench_restore -c 'CREATE EXTENSION IF NOT EXISTS vector;'
   docker exec -i postgresql pg_restore -U postgres -d my_workbench_restore \
     --exit-on-error --no-owner --no-acl < "$SNAP/pg/my_workbench.dump"
   ```
3. **核对版本与表计数**：
   ```bash
   docker exec postgresql psql -U postgres -d my_workbench_restore -c \
     "SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 5;"
   ```
   并与 `$SNAP/pg/tables.json` 对齐。
4. **恢复 MinIO**：按 `$SNAP/minio/my-workbench.tar` 原样上传（保留 UTF-8 中文与冒号路径），对齐 `$SNAP/minio/objects.json` 的 `sha256`/`size`。若切本地 `dev`，重映射 `infra_file_config`（`storage = 20`）地址/凭据（保留 `@class` 为 `cn.iocoder.yudao.module.infra.framework.file.core.client.s3.S3FileClientConfig`）并清 Redis `file_config*`。
5. **恢复 AI Memory（可选）**：
   ```bash
   docker exec -i <target-workbench-container> tar -xf - -C /data < "$SNAP/ai-memory/ai-memory.tar"
   ```
6. **注入密钥与启动**：从密码库注入 `AI_CRYPTO_KEY`（否则 `erp_ai_model_config` 无法解密），启动后验证文件下载、AI 配置解密与核心查询。
