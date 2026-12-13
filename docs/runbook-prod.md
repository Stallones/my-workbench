# 线上部署与运维手册（prod-infra + prod-workbench）

> 适用：本机 WSL2 + Docker Desktop；与本地开发/测试栈（`deploy/docker-compose.common.yaml`，项目 `common`）完全物理隔离。

## 1. 环境隔离与拓扑架构

线上分为两层 Compose 栈，避免测试/开发操作影响线上服务，同时为后续接入造价等其他线上服务预留共享底座：

```text
[127.0.0.1:28080] ──► prod-gateway (prod-infra)
                          ├── /admin-api/ , /infra/ws ──► prod-workbench-backend (:48080)
                          └── /                       ──► prod-workbench-frontend (:80)
                                                              │
                       prod-net (172.29.0.0/24)               │
                 ┌────────────┴────────────┐                  │
                 ▼                         ▼                  │
        prod-postgres (:5432)     prod-minio (:9000)          │
        (不暴露宿主机端口)        (127.0.0.1:29000/29001)     │
                                                              │
            prod-workbench-internal (172.29.10.0/24, internal)│
                                  │                           │
                                  ▼                           │
                      prod-workbench-redis (:6379) ◄──────────┘
                      (仅内部网络可达，不暴露宿主机端口)
```

### 网络与端口分配

| 栈名 / 位置 | 容器名 | 所属网络 | 宿主机绑定 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `prod-infra` (`/home/marcus/project/infra-prod`) | `prod-postgres` | `prod-net` (`172.29.0.0/24`) | `127.0.0.1:29432` | PostgreSQL 16 (`pgvector`)，按库与最小权限账号隔离服务 |
| `prod-infra` (`/home/marcus/project/infra-prod`) | `prod-minio` | `prod-net` | `127.0.0.1:29000` (S3)<br>`127.0.0.1:29001` (Console) | MinIO 对象存储，按桶与 IAM Policy 隔离服务 |
| `prod-infra` (`/home/marcus/project/infra-prod`) | `prod-gateway` | `prod-net` | `127.0.0.1:28080` (`my-workbench`)<br>`127.0.0.1:28081` (预留给造价等) | Nginx 统一入口 |
| `prod-workbench` (`deploy/docker-compose.prod.yaml`) | `prod-workbench-redis` | `prod-workbench-internal` (`172.29.10.0/24`, `internal: true`) | **无** | `my-workbench` 私有 Redis 7（带密码 + AOF） |
| `prod-workbench` (`deploy/docker-compose.prod.yaml`) | `prod-workbench-backend` | `prod-net` + `prod-workbench-internal` | **无** | Spring Boot (`--spring.profiles.active=prod`) |
| `prod-workbench` (`deploy/docker-compose.prod.yaml`) | `prod-workbench-frontend` | `prod-net` | **无** | Nginx 静态托管 `web-antd` 生产构建 |

> **防误连设计**：线上 Redis（`prod-workbench-redis`）与后端容器（`prod-workbench-backend`）**不暴露宿主机端口**；线上 PostgreSQL 仅暴露高位端口 `127.0.0.1:29432` 供人工管理工具连接，避免通用端口 `5432/5433/6379` 误连。

## 2. 凭据与持久化数据

- **底座凭据**：`/home/marcus/project/infra-prod/.secrets/infra.env`（`0600`，不进仓库）
- **业务凭据**：`/home/marcus/project/my-workbench/.local/prod/workbench.env`（`0600`，不进仓库）
- **数据卷**：
  - `prod-infra_prod-postgres-data`（PG 数据）
  - `prod-infra_prod-minio-data`（MinIO 对象数据）
  - `prod-workbench_prod-workbench-redis-data`（Redis AOF）
  - `prod-workbench_prod-workbench-data`（`/data/ai-memory`、`/data/ai-playground-media`）
  - `prod-workbench_prod-workbench-logs`（`/logs/yudao-server.log`）

## 3. 常用运维操作

### 3.1 启动底座与业务栈（均已配置 `restart: unless-stopped`）

```bash
# 1. 启动线上底座（若未启动）
docker compose --env-file /home/marcus/project/infra-prod/.secrets/infra.env \
  -f /home/marcus/project/infra-prod/docker-compose.yaml up -d --wait

# 2. 启动 my-workbench 线上栈
docker compose --env-file /home/marcus/project/my-workbench/.local/prod/workbench.env \
  -f /home/marcus/project/my-workbench/deploy/docker-compose.prod.yaml up -d --wait
```

### 3.2 首次初始化（空库建账号 + 导入基线 + 写入 MinIO 配置）

```bash
# 1. 创建 my_workbench 库、svc_workbench 低权限账号、my-workbench 桶与受限 AK，并导入官方 PG 基线 SQL
/home/marcus/project/my-workbench/deploy/scripts/prod-init-db.sh

# 2. 写入/更新 infra_file_config 主配置（容器内指向 prod-minio:9000，保持私有桶；对外访问统一走 /admin-api/infra/file/{id}/get/{path}）
/home/marcus/project/my-workbench/deploy/scripts/prod-seed-minio-config.sh
```

### 3.3 业务发版（打包后端 JAR + 前端静态包 + 重建业务容器）

```bash
/home/marcus/project/my-workbench/deploy/scripts/prod-deploy.sh
```

> 发版前建议先执行一次线上备份（见 3.4）；发版只重建 `prod-workbench-backend` / `prod-workbench-frontend`，不会重启 `prod-infra` 或其他线上服务。

### 3.4 备份与恢复

```bash
# 执行全量备份（PG 自定义格式 dump + MinIO 桶镜像，默认保留最近 14 份）
/home/marcus/project/infra-prod/scripts/backup.sh
# 备份输出路径：/home/marcus/project/infra-prod/backups/YYYYMMDD-HHMMSS/
```

从备份恢复 `my_workbench` 数据库示例：

```bash
# 恢复前先停止后端，防止连接占用与缓存不一致
docker stop prod-workbench-backend
docker exec -i prod-postgres pg_restore -U postgres -d my_workbench --clean --if-exists \
  < /home/marcus/project/infra-prod/backups/<STAMP>/pg/my_workbench.dump
docker start prod-workbench-backend
```

### 3.5 日志排查与数据库只读检查

```bash
# 查看后端日志
docker logs -f --tail 200 prod-workbench-backend

# 查看网关日志
docker logs -f --tail 200 prod-gateway

# 使用业务账号连接线上库排查（在容器内执行）
source /home/marcus/project/my-workbench/.local/prod/workbench.env
docker exec -it -e PGPASSWORD="$DB_PASSWORD" prod-postgres psql -U "$DB_USERNAME" -d "$DB_NAME"
```

## 4. 安全与后续调整

1. **修改默认管理员密码**：首次访问 `http://127.0.0.1:28080` 使用 `admin / admin123` 登录后，请立即在右上角个人中心修改 `admin` 密码。
2. **开启登录验证码（可选）**：
   - 将 `.local/prod/workbench.env` 中 `YUDAO_CAPTCHA_ENABLE` 改为 `true`；
   - 将 `frontend/apps/web-antd/.env.production` 中 `VITE_APP_CAPTCHA_ENABLE` 改为 `true`；
   - 重新运行 `deploy/scripts/prod-deploy.sh`。
3. **开启 Spring Boot Admin / Druid（不建议线上开放）**：默认已关闭 `springdoc`、`knife4j` 与未鉴权 `Druid` 监控页；如确有临时排查需求，可通过 `docker logs prod-workbench-backend` 查看日志或通过 `docker exec` 在容器内探测 `127.0.0.1:48080`。
4. **应用内模型连接宿主机本地 AI 网关**：由于后端运行在 Docker 容器内，模型配置里的 Base URL **不能填写 `127.0.0.1`**，请改用 `http://host.docker.internal:<端口>/v1`（例如本地 `magpie` 3425 端口填 `http://host.docker.internal:3425/v1`）。
