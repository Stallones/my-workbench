# 线上部署与运维手册（prod-infra + prod-workbench）

> 适用：本机 WSL2 + Docker Desktop；与本地开发/测试栈（`deploy/docker-compose.common.yaml`，项目 `common`）物理隔离。

## 1. 环境隔离与拓扑架构

```text
[127.0.0.1:28080] ──► prod-gateway (prod-infra)
                          ├── /admin-api/ , /infra/ws ──► prod-workbench-backend (:48080)
                          └── /                       ──► prod-workbench-frontend (:80)
                                                              │
                       prod-net (172.29.0.0/24)               │
                 ┌────────────┴────────────┐                  │
                 ▼                         ▼                  │
        prod-postgres (:5432)     prod-minio (:9000)          │
        (127.0.0.1:29432)         (127.0.0.1:29000/29001)     │
                                                              │
            prod-workbench-internal (172.29.10.0/24, internal)│
                                  │                           │
                                  ▼                           │
                      prod-workbench-redis (:6379) ◄──────────┘
                      (仅内部网络可达，不暴露宿主机端口)
```

| 栈名 / 位置 | 容器名 | 所属网络 | 宿主机绑定 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `prod-infra` (`/home/marcus/project/infra-prod`) | `prod-postgres` | `prod-net` (`172.29.0.0/24`) | `127.0.0.1:29432` | PostgreSQL 16 (`pgvector`) |
| `prod-infra` (`/home/marcus/project/infra-prod`) | `prod-minio` | `prod-net` | `127.0.0.1:29000` (S3)<br>`127.0.0.1:29001` (Console) | MinIO 对象存储 |
| `prod-infra` (`/home/marcus/project/infra-prod`) | `prod-gateway` | `prod-net` | `127.0.0.1:28080` (`my-workbench`)<br>`127.0.0.1:28081` (预留) | Nginx 统一入口 |
| `prod-workbench` (`deploy/docker-compose.prod.yaml`) | `prod-workbench-redis` | `prod-workbench-internal` (`172.29.10.0/24`, `internal: true`) | 无 | 私有 Redis 7（带密码 + AOF） |
| `prod-workbench` (`deploy/docker-compose.prod.yaml`) | `prod-workbench-backend` | `prod-net` + `prod-workbench-internal` | 无 | Spring Boot (`prod`) |
| `prod-workbench` (`deploy/docker-compose.prod.yaml`) | `prod-workbench-frontend` | `prod-net` | 无 | Nginx 静态托管 `web-antd` |

## 2. 凭据与持久化数据

- **底座凭据**：`/home/marcus/project/infra-prod/.secrets/infra.env`（`0600`，不进仓库）
- **业务凭据**：`/home/marcus/project/my-workbench/.local/prod/workbench.env`（`0600`，不进仓库）
- **数据卷**：`prod-infra_prod-postgres-data`、`prod-infra_prod-minio-data`、`prod-workbench_prod-workbench-redis-data`、`prod-workbench_prod-workbench-data`（`/data/ai-memory`、`/data/ai-playground-media`）、`prod-workbench_prod-workbench-logs`（`/logs/yudao-server.log`）

## 3. 常用运维操作

### 3.1 启动底座与业务栈（`restart: unless-stopped`）

```bash
docker compose --env-file /home/marcus/project/infra-prod/.secrets/infra.env \
  -f /home/marcus/project/infra-prod/docker-compose.yaml up -d --wait

docker compose --env-file /home/marcus/project/my-workbench/.local/prod/workbench.env \
  -f /home/marcus/project/my-workbench/deploy/docker-compose.prod.yaml up -d --wait
```

### 3.2 首次初始化

```bash
/home/marcus/project/my-workbench/deploy/scripts/prod-init-db.sh
/home/marcus/project/my-workbench/deploy/scripts/prod-seed-minio-config.sh
```

### 3.3 业务发版（打包后端 JAR + 前端静态包 + 重建业务容器）

```bash
/home/marcus/project/my-workbench/deploy/scripts/prod-deploy.sh
```

> 发版前建议先执行一次线上备份；发版只重建 `prod-workbench-backend` / `prod-workbench-frontend`，不重启 `prod-infra`。

### 3.4 备份与恢复

```bash
/home/marcus/project/infra-prod/scripts/backup.sh
# 输出路径：/home/marcus/project/infra-prod/backups/YYYYMMDD-HHMMSS/
```

从备份恢复 `my_workbench`：

```bash
docker stop prod-workbench-backend
docker exec -i prod-postgres pg_restore -U postgres -d my_workbench --clean --if-exists \
  < /home/marcus/project/infra-prod/backups/<STAMP>/pg/my_workbench.dump
docker start prod-workbench-backend
```

### 3.5 日志排查与数据库只读检查

```bash
docker logs -f --tail 200 prod-workbench-backend
docker logs -f --tail 200 prod-gateway

source /home/marcus/project/my-workbench/.local/prod/workbench.env
docker exec -it -e PGPASSWORD="$DB_PASSWORD" prod-postgres psql -U "$DB_USERNAME" -d "$DB_NAME"
```

## 4. 安全与运维配置要点

1. **修改默认管理员密码**：首次访问 `http://127.0.0.1:28080` 后在个人中心修改 `admin` 密码。
2. **开启登录验证码（可选）**：同时修改 `.local/prod/workbench.env` 的 `YUDAO_CAPTCHA_ENABLE=true` 与 `frontend/apps/web-antd/.env.production` 的 `VITE_APP_CAPTCHA_ENABLE=true`，再运行 `deploy/scripts/prod-deploy.sh`。
3. **应用内模型连接宿主机 AI 网关**：后端在容器内，Base URL 填写 `http://host.docker.internal:<端口>/v1`（不填 `127.0.0.1`）。
4. **私有对象存储缓存刷新**：修改 `infra_file_config` 后，先运行 `deploy/scripts/prod-seed-minio-config.sh` 清理 Redis `file_config*` 缓存，再重启 `prod-workbench-backend` 刷新 JVM 内的 `FileClient` 缓存；`infra_file_config.domain` 需保留 presigner 可用的绝对地址。
5. **外部 `/mcp` 网关与 PostgreSQL 验证**：`prod-gateway` 的 `/mcp` 需关闭 `proxy_buffering`，`yudao.mcp.allowed-client-ips` 放行网关网段；涉及 PostgreSQL 约束或并发写入的改动，上线前需显式传参运行 `ErpP0PostgresIntegrationTest`。

## 5. 跨机迁移与上线后验收

跨机器迁移顺序：

1. 在原机器执行备份（PostgreSQL dump 与 MinIO 桶镜像）。
2. 在新机器启动 `prod-infra`，生成独立凭据，恢复数据库与对象。
3. 运行 `prod-seed-minio-config.sh` 与 `prod-deploy.sh`。
4. 如库中存在历史域名或绝对文件地址，按 `/admin-api/infra/file/{configId}/get/{encodedPath}` 订正。

发布/迁移后至少检查：

1. 生产相关容器均为 `healthy`，后端日志无 `ERROR` 或未处理异常。
2. 中文施工日志 PDF 可秒级预览、导出且字体正常。
3. 含中文文件名的图片可上传并保存业务单据，文件通过 `/admin-api/infra/file/...` 以 `200 inline` 打开，同时 MinIO 直连不可匿名访问。
4. 多页中文合同 PDF 可正确识别页数并预览。
5. AI 模型连通。
