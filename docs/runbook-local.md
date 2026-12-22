# 本地启动手册（ERP 单域版）

> 适用：本机 WSL2。依赖由 `deploy/docker-compose.common.yaml`（项目 `common`）提供；口令仅通过环境变量注入，不写入仓库。

## 1. 初始化数据库（只需一次）

```bash
cd /home/marcus/project/my-workbench

docker exec postgresql psql -U postgres -c 'CREATE DATABASE "my-workbench"'
docker exec -i postgresql psql -U postgres -d my-workbench -v ON_ERROR_STOP=1 \
  < backend/sql/postgresql/ruoyi-vue-pro.sql
docker exec -i postgresql psql -U postgres -d my-workbench -v ON_ERROR_STOP=1 \
  < backend/sql/postgresql/quartz.sql
```

> 首次启动后端时 Flyway 自动建表并按序执行 `backend/yudao-server/src/main/resources/db/migration/V*.sql`，不要手工执行迁移文件。
> `V2` / `V8` / `V9` / `V10` 为一次性基准清理迁移；若保留 `flyway_schema_history` 并重新导入官方 PG 种子，它们不会重跑。

## 2. 启动通用依赖（common 栈）

```bash
cd /home/marcus/project/my-workbench

export POSTGRES_PASSWORD="$(docker inspect postgresql \
  --format '{{range .Config.Env}}{{println .}}{{end}}' | sed -n 's/^POSTGRES_PASSWORD=//p' | tr -d '\r')"

docker compose --env-file .local/common-stack-20261118/minio.env \
  -f deploy/docker-compose.common.yaml up -d

docker exec postgresql pg_isready -U postgres   # accepting connections
docker exec redis redis-cli ping                # PONG
```

> 仅启动 MinIO 时也需保留上面的 `POSTGRES_PASSWORD` export。

### MinIO 对象存储

```bash
docker exec minio sh -c \
  'mc alias set local http://127.0.0.1:9000 "$MINIO_ROOT_USER" "$MINIO_ROOT_PASSWORD" >/dev/null && mc ls local'
# Console: http://127.0.0.1:9001；bucket: my-workbench
```

- 凭据位于 `.local/common-stack-20261118/minio.env`（0600，禁提交）；冻结镜像备份位于同目录及 GitHub 私有 release `Stallones/minio-frozen-backup`。
- yudao `infra_file_config` 目标值：S3、`endpoint=http://127.0.0.1:9000`、`domain=http://127.0.0.1:9000/my-workbench`、bucket `my-workbench`、Path Style 开、公开访问关（私有代理）、region `us-east-1`。

## 3. 构建并启动后端

```bash
cd /home/marcus/project/my-workbench/backend

mvn -pl yudao-server -am -Dmaven.test.skip=true -Dmaven.compiler.release=17 clean package

export DB_PASSWORD="$(docker inspect postgresql \
  --format '{{range .Config.Env}}{{println .}}{{end}}' | sed -n 's/^POSTGRES_PASSWORD=//p' | tr -d '\r')"

java -jar yudao-server/target/yudao-server.jar --spring.profiles.active=local
```

验证登录与迁移：

```bash
curl -s -X POST http://127.0.0.1:48080/admin-api/system/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin123"}'

docker exec postgresql psql -U postgres -d my-workbench -c \
  "SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;"
```

若该 Redis 在初始化授权前曾被旧版本使用过，清理陈旧权限缓存（空 Redis 可跳过）：

```bash
docker exec redis sh -c "redis-cli --scan --pattern 'menu_role_ids:*' | xargs -r redis-cli del"
docker exec redis sh -c "redis-cli --scan --pattern 'permission_menu_ids:*' | xargs -r redis-cli del"
```

## 4. 启动前端

```bash
cd /home/marcus/project/my-workbench/frontend

corepack enable pnpm
corepack prepare pnpm@11.16.0 --activate
pnpm -v        # 期望 11.16.0

pnpm install --frozen-lockfile
pnpm dev:antd  # http://127.0.0.1:5666
```
