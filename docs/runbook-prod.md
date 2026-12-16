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

## 5. 生产不变量与故障背景

### 5.1 自包含运行环境

1. **中文字体随镜像发布**：`deploy/Dockerfile.backend` 内置 `fonts-arphic-uming` 与 `fonts-wqy-zenhei`，并设置 `ERP_CONSTRUCTION_LOG_PDF_FONT_PATH`。`ErpConstructionLogPdfService` 将字体文件一次性读入内存并复用 `BaseFont`，避免通过 WSL2 的 `/mnt/c/Windows/Fonts` 挂载进行大量随机读取。禁止在 Compose 中重新挂载宿主机字体目录。
2. **PDF/图像处理使用纯 Java**：合同预览使用 Apache PDFBox 并启用 `-Djava.awt.headless=true`；后端 JRE 镜像不包含 Python/LibreOffice，禁止用 `ProcessBuilder` 重新引入外部进程依赖。
3. **容器内使用服务发现**：容器内 `127.0.0.1` 指向容器自身，访问 PostgreSQL、MinIO、Redis 等依赖必须使用 Compose 服务名或进程内 Bean；只有访问宿主机服务时使用 `host.docker.internal`。

### 5.2 私有对象存储

1. 生产 MinIO 桶保持私有。上传与直传在私有访问模式下统一落库并返回同源代理相对路径：
   `/admin-api/infra/file/{configId}/get/{encodedPath}`。该路径不会因预签名过期而失效，也不会把长签名写入长度受限的业务列。
2. `infra_file_config.domain` 同时参与 URL 校验和 `S3Presigner.endpointOverride(...)`，必须保留可用的绝对地址；不要把数据库中的 `domain` 改成相对路径。
3. 修改 `infra_file_config` 后，先运行 `deploy/scripts/prod-seed-minio-config.sh` 清理 Redis 中的 `file_config*` 缓存，再重启 `prod-workbench-backend` 刷新 JVM 内的 `FileClient` 缓存。
4. 从 URL 反推文件名时，先剥离 `?` 与 `#`，再做 URL 解码并截断到列宽以内，保留扩展名。

### 5.3 PostgreSQL、Flyway 与并发写入

1. `application-prod.yaml` 保持 `pool-prepared-statements: false`，避免 PostgreSQL 协议下复用已关闭预编译语句导致登录隔次失败。
2. 生产 Flyway 保持 `validate-on-migrate: true`、`out-of-order: false`。已发布到 `main`/生产的 `V*__*.sql` 不得修改或改名，所有变更新增更高版本。
3. 使用 MyBatis-Plus 的 `mapper.update(entity, updateWrapper)` 时，不得对实体中可能非空的列再无条件 `.set(...)`；否则 PostgreSQL 会拒绝同一列重复赋值。需要用 wrapper 清空字段时，应加 `entity.getX() == null` 条件。
4. 数据库唯一索引、CHECK 与外键是最终约束，应用层校验只能提供更友好的错误提示。涉及 PostgreSQL 行为的改动必须运行 `ErpP0PostgresIntegrationTest`，不能以测试被跳过作为验证通过。

### 5.4 外部 `/mcp` 入口

1. 站内 AI 助手与识图走 `/admin-api/**` 进程内调用。
2. 外部客户端通过 `prod-gateway` 的 `/mcp` 访问；网关需要关闭 `proxy_buffering`，`yudao.mcp.allowed-client-ips` 放行实际容器网络来源。
3. 安全过滤器按连接层 `remoteAddr` 校验来源并检查 `Authorization: Bearer ${ERP_MCP_API_KEY}`，不信任 `X-Forwarded-For`。同时保留 `ASYNC` 派发下的认证行为。

### 5.5 迁移与上线后验收

跨机器迁移顺序：

1. 在原机器执行备份（PostgreSQL dump 与 MinIO 桶镜像）。
2. 在新机器启动 `prod-infra`，重新生成独立凭据，并恢复数据库与对象。
3. 运行 `prod-seed-minio-config.sh` 与 `prod-deploy.sh`。
4. 如库中存在历史域名或绝对文件地址，按当前同源代理格式订正。

发布/迁移后至少检查：

1. 生产相关容器均为 `healthy`，后端日志没有 `ERROR` 或未处理异常。
2. 中文施工日志 PDF 可秒级预览、导出且字体正常。
3. 含中文文件名的图片可上传并保存业务单据，文件通过 `/admin-api/infra/file/...` 以 `200 inline` 打开，同时 MinIO 直连仍不可匿名访问。
4. 一份多页中文合同 PDF 可正确识别页数并预览。
5. AI 模型连通；连接宿主机服务时使用 `host.docker.internal` 或公网可达地址。
