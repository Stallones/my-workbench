# 线上部署与运维手册

> WSL2 + Docker Desktop；与本地 `common` 栈隔离。

## 1. 容器矩阵

| 栈 / 位置 | 容器 | 网络 | 宿主机绑定 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `prod-infra` (`/home/marcus/project/infra-prod`) | `prod-postgres` | `prod-net` | `127.0.0.1:29432` | PostgreSQL 16 (`pgvector`) |
| `prod-infra` | `prod-minio` | `prod-net` | `127.0.0.1:29000` / `29001` | MinIO S3 / Console |
| `prod-infra` | `prod-gateway` | `prod-net` | `127.0.0.1:28080` | Nginx：`/admin-api/`、`/infra/ws` → backend；`/` → frontend |
| `prod-workbench` (`deploy/docker-compose.prod.yaml`) | `prod-workbench-redis` | `prod-workbench-internal` (`internal: true`) | 无 | Redis 7（密码 + AOF） |
| `prod-workbench` | `prod-workbench-backend` | `prod-net` + `prod-workbench-internal` | 无 | Spring Boot (`prod`) |
| `prod-workbench` | `prod-workbench-frontend` | `prod-net` | 无 | Nginx 托管 `web-antd` |

## 2. 凭据与持久化卷

- **底座凭据**：`/home/marcus/project/infra-prod/.secrets/infra.env`（`0600`）
- **业务凭据**：`/home/marcus/project/my-workbench/.local/prod/workbench.env`（`0600`）
- **卷**：`prod-infra_prod-postgres-data`、`prod-infra_prod-minio-data`、`prod-workbench_prod-workbench-redis-data`、`prod-workbench_prod-workbench-data`（`/data/ai-memory`、`/data/ai-playground-media`）、`prod-workbench_prod-workbench-logs`

## 3. 常用操作

### 启动底座与业务栈

```bash
docker compose --env-file /home/marcus/project/infra-prod/.secrets/infra.env \
  -f /home/marcus/project/infra-prod/docker-compose.yaml up -d --wait

docker compose --env-file /home/marcus/project/my-workbench/.local/prod/workbench.env \
  -f /home/marcus/project/my-workbench/deploy/docker-compose.prod.yaml up -d --wait
```

### 首次初始化与业务发版

```bash
# 仅首次初始化
/home/marcus/project/my-workbench/deploy/scripts/prod-init-db.sh
/home/marcus/project/my-workbench/deploy/scripts/prod-seed-minio-config.sh

# 常规发版（仅重建业务容器，不重启 prod-infra；建议先备份）
/home/marcus/project/my-workbench/deploy/scripts/prod-deploy.sh
```

### 备份与恢复

分层备份与隔离冷恢复见 [runbook-backup.md](./runbook-backup.md)；生产启用备份需在 `.local/prod/workbench.env` 配置 `ERP_BACKUP_RUNNER_URL`、`ERP_BACKUP_RUNNER_TOKEN`。

```bash
/home/marcus/project/infra-prod/scripts/backup.sh
# 输出：/home/marcus/project/infra-prod/backups/YYYYMMDD-HHMMSS/

docker stop prod-workbench-backend
docker exec -i prod-postgres pg_restore -U postgres -d my_workbench --clean --if-exists \
  < /home/marcus/project/infra-prod/backups/<STAMP>/pg/my_workbench.dump
docker start prod-workbench-backend
```

### 日志与只读数据库检查

```bash
docker logs -f --tail 200 prod-workbench-backend
docker logs -f --tail 200 prod-gateway

source /home/marcus/project/my-workbench/.local/prod/workbench.env
docker exec -it -e PGPASSWORD="$DB_PASSWORD" prod-postgres psql -U "$DB_USERNAME" -d "$DB_NAME"
```

## 4. 安全与配置要点

1. 首次访问 `http://127.0.0.1:28080` 后立即修改默认 `admin` 密码。
2. 验证码开关：同步修改 `.local/prod/workbench.env` 的 `YUDAO_CAPTCHA_ENABLE` 与 `frontend/apps/web-antd/.env.production` 的 `VITE_APP_CAPTCHA_ENABLE`，再跑 `prod-deploy.sh`。
3. 容器内连接宿主机 AI 网关填 `http://host.docker.internal:<端口>/v1`（禁填 `127.0.0.1`）。
4. 修改 `infra_file_config` 后：先跑 `deploy/scripts/prod-seed-minio-config.sh` 清 Redis `file_config*`，再重启 `prod-workbench-backend` 刷新 JVM `FileClient`；`domain` 保持 presigner 可用绝对地址。
5. `prod-gateway` 的 `/mcp` 须关闭 `proxy_buffering`，`yudao.mcp.allowed-client-ips` 放行网关网段；涉及 PG 约束或并发写入改动，上线前显式传 `IT_DB_PASSWORD` 跑 `ErpP0PostgresIntegrationTest`。

## 5. 跨机迁移与上线验收

迁移：原机备份 PG dump + MinIO 桶 → 新机起 `prod-infra`（独立凭据）并恢复 → 跑 `prod-seed-minio-config.sh` 与 `prod-deploy.sh` → 历史绝对文件地址按 `/admin-api/infra/file/{configId}/get/{encodedPath}` 订正。

验收：
1. 容器均 `healthy`，后端日志无 `ERROR` 或未处理异常。
2. 中文施工日志 PDF 正常预览导出；多页中文合同 PDF 页数识别与预览正常。
3. 中文名图片上传并保存后经 `/admin-api/infra/file/...` 返回 `200 inline`，MinIO 直连不可匿名访问。
4. AI 模型连通。
