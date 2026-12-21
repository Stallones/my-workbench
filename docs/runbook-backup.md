# 分层备份与同步运行手册（Layered Backup & Sync）

> 适用：本机 WSL2；生产源端（`prod-postgres` / `prod-minio` / `prod-workbench-backend`）严格只读，写入仅允许指向 `common` 镜像库/桶、Windows 本地归档目录和可移动存储。  
> **安全边界**：本手册及备份产物均不包含 `AI_CRYPTO_KEY` 等外部主密钥，恢复后必须从独立密码库提供。

## 1. 架构总览

```text
生产源（只读）
  ├── prod-postgres (PGOPTIONS=default_transaction_read_only=on)
  ├── prod-minio (http://127.0.0.1:29000, S3 SigV4)
  └── prod-workbench-backend (/data/ai-memory)
          │
          ▼
WSL Backup Runner (127.0.0.1:18990, 纯 Python 3.13 stdlib, Bearer 鉴权 + CIDR 白名单 + 单飞锁)
  ├── COMMON_MIRROR    → postgresql/my_workbench_prod_mirror + minio/my-workbench-prod-mirror
  ├── WINDOWS_ARCHIVE  → /mnt/<letter>/<subdir>/YYYYMMDD-HHMMSS/ (原子写入 + 回读校验 + 保留策略)
  └── REMOVABLE_MEDIA  → /mnt/<letter>/<removableSubdir>/YYYYMMDD-HHMMSS/ (原子写入 + 回读校验，默认子目录 workbench-cold-backups)
          │
          └── (手动确认 REFRESH_DEV)
              DEV_REFRESH → postgresql/my-workbench + minio/my-workbench + 清理 Redis file_config*
```

### 核心安全不变量

- **方向锁（Direction Lock）**：任何写操作的目标 PostgreSQL 容器以 `prod-` 开头、或等于源容器、或目标 MinIO endpoint 等于源 endpoint 时，Runner 在执行任何写入前直接抛出 `DirectionLockError`。
- **镜像与开发隔离**：`COMMON_MIRROR` 只允许写入 `my_workbench_prod_mirror` 与桶 `my-workbench-prod-mirror`，严禁写入开发库 `my-workbench`。
- **跨存储一致性审计**：严格按 `T0`（PG 转储与活跃 S3 路径清单）→ `T1 >= T0`（MinIO 流式归档）→ 差集核对执行；只要存在任何数据库活跃引用但 MinIO 缺失的对象，本次备份立即判失败且不晋升快照。
- **原子提交与回读校验**：归档先写入 `.tmp-<stamp>-<runId>/`，写出 `manifest.json` 与 GNU 兼容 `SHA256SUMS`，从目标盘重新回读全量文件校验 SHA-256 并运行 `pg_restore --list`，`fsync` + `os.sync()` 后再 `rename` 为 `YYYYMMDD-HHMMSS/`；任何异常自动清理 `.tmp-*` 并保持历史快照不受影响。
- **不自动补跑（No Catch-Up）**：调度器仅在计划时间窗口（0~120s）内触发；若 PC 休眠或 Runner 离线错过窗口，不补跑，改为在状态 API 中置位 `missedScheduleWindow=true` 与 `stale=true`。

## 2. 首次初始化与启动 Runner

```bash
cd /home/marcus/project/my-workbench

# 首次运行会自动生成 .local/backup-runner/runner.env（权限 0600，含随机 RUNNER_TOKEN）
./deploy/backup-runner/start-runner.sh
```

> 状态目录默认位于 `.local/backup-runner/`（含 `runner.env`、`config.json`、`runs.json`、`runner.lock`），可通过 `BACKUP_RUNNER_STATE_DIR` 覆盖。严禁提交 `.local/` 到 Git。

### 检查关键环境变量（`.local/backup-runner/runner.env`）

| 变量 | 默认值 | 说明 |
| :--- | :--- | :--- |
| `RUNNER_TOKEN` | 自动生成随机值 | Bearer 鉴权密钥，需与后端配置一致 |
| `RUNNER_HOST` / `RUNNER_PORT` | `127.0.0.1` / `18990` | 监听地址与端口 |
| `RUNNER_ALLOWED_IPS` | `127.0.0.1,::1,172.16.0.0/12,192.168.0.0/16` | 允许访问的来源 CIDR |
| `PROD_INFRA_ENV_FILE` | `/home/marcus/project/infra-prod/.secrets/infra.env` | 只读读取生产 MinIO 凭据 |
| `COMMON_MINIO_ENV_FILE` | `<repo>/.local/common-stack-20261118/minio.env` | 读写本地 common MinIO 凭据 |

## 3. 配置 `systemd --user` 常驻与 `linger`

```bash
mkdir -p ~/.config/systemd/user
cp /home/marcus/project/my-workbench/deploy/backup-runner/workbench-backup-runner.service.example \
   ~/.config/systemd/user/workbench-backup-runner.service

# 按实际仓库路径确认 WorkingDirectory / ExecStart 后启用
systemctl --user daemon-reload
systemctl --user enable --now workbench-backup-runner.service

# 启用 linger，保证退出交互终端后服务持续运行
sudo loginctl enable-linger "$USER"

# 查看状态与日志
systemctl --user status workbench-backup-runner.service
journalctl --user -u workbench-backup-runner.service -n 50 --no-pager
```

## 4. 在业务后端启用备份控制台

在后端运行环境中设置（切勿写入 `.env.production` 或提交密钥）：

```bash
export ERP_BACKUP_ENABLED=true
export ERP_BACKUP_RUNNER_URL=http://127.0.0.1:18990
export ERP_BACKUP_RUNNER_TOKEN="$(sed -n 's/^RUNNER_TOKEN=//p' .local/backup-runner/runner.env)"
```

> 若后端运行在 Docker 容器中，请按实际网桥地址配置 `ERP_BACKUP_RUNNER_URL` 与 Runner 的 `RUNNER_HOST` / `RUNNER_ALLOWED_IPS`。

## 5. 原生 `SHA256SUMS` 校验

每个快照目录（`YYYYMMDD-HHMMSS/`）包含：

```text
YYYYMMDD-HHMMSS/
  ├── pg/my_workbench.dump      # PostgreSQL custom-format dump (-Fc --no-owner --no-acl)
  ├── pg/tables.json            # 源库名、Flyway 版本、表估算行数、活跃文件数
  ├── minio/my-workbench.tar    # 未压缩 PAX TAR（保留 UTF-8 中文/特殊字符对象键）
  ├── minio/objects.json        # [{ key, size, sha256 }]
  ├── ai-memory/ai-memory.tar   # 可选（存在且启用 includeAiMemory 时生成）
  ├── ai-memory/files.json      # AI memory 文件清单
  ├── manifest.json             # 快照元数据、跨存储审计结果、恢复提醒
  └── SHA256SUMS                # GNU sha256sum 标准格式（覆盖除自身外全部文件）
```

在 WSL 中直接验证完整性：

```bash
cd /mnt/d/workbench-backups/20261220-030000
sha256sum -c SHA256SUMS
docker exec -i postgresql pg_restore --list < pg/my_workbench.dump | head -n 40
```

## 6. 手动冷恢复流程（含 Agent 协同说明）

以下流程用于在灾难场景下将快照恢复到**全新的隔离环境**（切勿未经授权直接覆盖运行中的生产库）：

1. **校验快照完整性**：
   ```bash
   SNAP="/mnt/d/workbench-backups/<YYYYMMDD-HHMMSS>"
   (cd "$SNAP" && sha256sum -c SHA256SUMS)
   cat "$SNAP/manifest.json"
   ```
   确认 `crossStoreCheck.passed == true` 并记录 `sourceFlywayVersion`。

2. **恢复 PostgreSQL 到空目标库**（示例为隔离库 `my_workbench_restore`）：
   ```bash
   docker exec postgresql psql -U postgres -c 'CREATE DATABASE "my_workbench_restore";'
   docker exec postgresql psql -U postgres -d my_workbench_restore -c 'CREATE EXTENSION IF NOT EXISTS vector;'
   docker exec -i postgresql pg_restore -U postgres -d my_workbench_restore \
     --exit-on-error --no-owner --no-acl < "$SNAP/pg/my_workbench.dump"
   ```

3. **校验恢复后的表与 Flyway 版本**：
   ```bash
   docker exec postgresql psql -U postgres -d my_workbench_restore -c \
     "SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 5;"
   ```
   并与 `$SNAP/pg/tables.json` 核对。

4. **恢复 MinIO 对象到目标桶**：
   - 使用 Python / `mc` 按 `$SNAP/minio/my-workbench.tar` 原样上传对象键（保留 UTF-8 中文和冒号路径），并与 `$SNAP/minio/objects.json` 的 `sha256` / `size` 对齐。
   - 若需要切到本地 `dev` 调试，执行 `infra_file_config`（`storage = 20`）的 `endpoint` / `domain` / `bucket` / `accessKey` / `accessSecret` 重映射，并保留 `@class` 为 `cn.iocoder.yudao.module.infra.framework.file.core.client.s3.S3FileClientConfig`，随后清理 Redis `file_config*` 缓存。

5. **恢复 AI Memory（如快照包含 `ai-memory/ai-memory.tar`）**：
   ```bash
   docker exec -i <target-workbench-container> tar -xf - -C /data < "$SNAP/ai-memory/ai-memory.tar"
   ```

6. **注入外部密钥与启动应用**：
   - **必须**从外部密码库注入 `AI_CRYPTO_KEY`（备份不包含该密钥），否则 `erp_ai_model_config` 中的加密凭据无法解密。
   - 启动应用服务并验证文件下载、AI 配置解密与核心业务查询。
   - 若将恢复库用于 `dev` 分支，重启本地 `dev` 后端使 Flyway 自动补齐 `dev` 领先的迁移脚本。
