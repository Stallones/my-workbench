# 本地启动手册

> WSL2 本机栈（`deploy/docker-compose.common.yaml`，项目 `common`）；口令仅经环境变量注入。

## 1. 初始化数据库（仅首次）

```bash
cd /home/marcus/project/my-workbench

docker exec postgresql psql -U postgres -c 'CREATE DATABASE "my-workbench"'
docker exec -i postgresql psql -U postgres -d my-workbench -v ON_ERROR_STOP=1 \
  < backend/sql/postgresql/ruoyi-vue-pro.sql
docker exec -i postgresql psql -U postgres -d my-workbench -v ON_ERROR_STOP=1 \
  < backend/sql/postgresql/quartz.sql
```

> 首次启动后端时 Flyway 自动执行 `backend/yudao-server/src/main/resources/db/migration/V*.sql`，勿手工跑迁移。

## 2. 启动依赖（common 栈）

```bash
cd /home/marcus/project/my-workbench

export POSTGRES_PASSWORD="$(docker inspect postgresql \
  --format '{{range .Config.Env}}{{println .}}{{end}}' | sed -n 's/^POSTGRES_PASSWORD=//p' | tr -d '\r')"

docker compose --env-file .local/common-stack-20261118/minio.env \
  -f deploy/docker-compose.common.yaml up -d

docker exec postgresql pg_isready -U postgres
docker exec redis redis-cli ping
```

- MinIO 凭据：`.local/common-stack-20261118/minio.env`（`0600`）；Console `http://127.0.0.1:9001`，bucket `my-workbench`。
- `infra_file_config` 目标值：S3、`endpoint=http://127.0.0.1:9000`、`domain=http://127.0.0.1:9000/my-workbench`、Path Style 开、公开访问关、`region=us-east-1`。

```bash
docker exec minio sh -c \
  'mc alias set local http://127.0.0.1:9000 "$MINIO_ROOT_USER" "$MINIO_ROOT_PASSWORD" >/dev/null && mc ls local'
```

## 3. 构建并启动后端

```bash
cd /home/marcus/project/my-workbench/backend
mvn -pl yudao-server -am -Dmaven.test.skip=true -Dmaven.compiler.release=17 clean package

export DB_PASSWORD="$(docker inspect postgresql \
  --format '{{range .Config.Env}}{{println .}}{{end}}' | sed -n 's/^POSTGRES_PASSWORD=//p' | tr -d '\r')"
java -jar yudao-server/target/yudao-server.jar --spring.profiles.active=local
```

验证登录与 Flyway：

```bash
curl -s -X POST http://127.0.0.1:48080/admin-api/system/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin123"}'

docker exec postgresql psql -U postgres -d my-workbench -c \
  "SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;"
```

旧 Redis 权限缓存清理（新库可跳过）：

```bash
docker exec redis sh -c "redis-cli --scan --pattern 'menu_role_ids:*' | xargs -r redis-cli del"
docker exec redis sh -c "redis-cli --scan --pattern 'permission_menu_ids:*' | xargs -r redis-cli del"
```

## 4. 启动前端

```bash
cd /home/marcus/project/my-workbench/frontend
corepack enable pnpm && corepack prepare pnpm@11.16.0 --activate
pnpm install --frozen-lockfile
pnpm dev:antd  # http://127.0.0.1:5666
```
