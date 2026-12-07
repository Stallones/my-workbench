# 本地启动手册（ERP 单域版，2026-11-19）

> 适用：本机 WSL2；PostgreSQL / Redis / MinIO 由 `deploy/docker-compose.common.yaml`（compose 项目 `common`）启动，端口只绑 `127.0.0.1`。
> 所有口令只存在于容器环境变量和启动时的 `DB_PASSWORD` 环境变量中，不写入仓库。

## 1. 初始化数据库（只需一次）

```bash
cd /home/marcus/project/my-workbench

# 1) 建库
docker exec postgresql psql -U postgres -c 'CREATE DATABASE "my-workbench"'

# 2) 官方 PG 脚本（只读使用，不改文件）
docker exec -i postgresql psql -U postgres -d my-workbench -v ON_ERROR_STOP=1 \
  < backend/sql/postgresql/ruoyi-vue-pro.sql
docker exec -i postgresql psql -U postgres -d my-workbench -v ON_ERROR_STOP=1 \
  < backend/sql/postgresql/quartz.sql

# 3) 演示用户清理已并入 Flyway V2，无需再手工执行 seed-fix-phase2.sql
#    （阶段二遗留的 backend/sql/local/seed-fix-phase2.sql 可保留作手工兜底）
```

> Flyway 在应用**首次启动**时自动建 `flyway_schema_history`（baseline 0），随后执行
> `V1`–`V23`：`V1` 建 33 张核心 ERP 表，`V2` 做菜单授权/根菜单停用/演示用户清理，
> `V3`–`V7` 为 ERP 注释、序列、验收与出库价格修复，`V8` 删除租户菜单/授权/表
> （D-012），`V9` 删除未启用模块字典，`V10` 删除未启用模块菜单/授权（D-013）；
> `V4` 已按 D-024 退役为空迁移。`V11`–`V23` 建 38 张施工业务表并挂 ERP 菜单
> （项目/劳务/项目财务/甲方财务），全部 `erp_*` 前缀。不要手工执行迁移文件。

应用首次启动完成后验证：

```bash
docker exec postgresql psql -U postgres -d my-workbench -tAc \
  "SELECT 'menu='||count(*) FROM system_menu UNION ALL SELECT 'users='||count(*) FROM system_users WHERE deleted=0 UNION ALL SELECT 'role_menu='||count(*) FROM system_role_menu"
# 全新库（V1–V23）期望 menu=464、users=1（只剩 admin）、role_menu=993
# 其中施工菜单 140 条，role 1 / role 300 各授权 140 条
# 字典：system_dict_type=67、system_dict_data=291（V9 清理后 + V14 施工字典）
# 注意：官方种子自带 48 条孤儿授权、17 组重复 (role_id, menu_id) 与 1 条孤儿角色授权，与施工菜单无关
```

## 2. 启动通用依赖（common 栈：PostgreSQL / Redis / MinIO）

```bash
cd /home/marcus/project/my-workbench

# PostgreSQL 口令只在启动/重建时需要；从现有容器环境读取，不落盘
export POSTGRES_PASSWORD="$(docker inspect postgresql \
  --format '{{range .Config.Env}}{{println .}}{{end}}' | sed -n 's/^POSTGRES_PASSWORD=//p' | tr -d '\r')"

docker compose --env-file .local/common-stack-20261118/minio.env \
  -f deploy/docker-compose.common.yaml up -d

docker exec postgresql pg_isready -U postgres   # accepting connections
docker exec redis redis-cli ping                # PONG
```

> 三个容器（`postgresql` / `redis` / `minio`）同属 compose 项目 `common`；
> PG 数据卷 `common_postgresql-data`，Redis `common_redis-data`，MinIO `common_minio-data`。
> 只启动 MinIO 时也要保留上面的 `POSTGRES_PASSWORD` export，避免 compose 因变量缺失报错。

## 2.5 MinIO（Console 与 bucket）

```bash
docker exec minio sh -c \
  'mc alias set local http://127.0.0.1:9000 "$MINIO_ROOT_USER" "$MINIO_ROOT_PASSWORD" >/dev/null && mc ls local'
# Console: http://127.0.0.1:9001；bucket: my-workbench
```

- 镜像固定为 `minio/minio:RELEASE.2025-04-22T22-12-26Z`（最后一个带完整 Console 的社区版，已停止维护）；只用于本地/内网，端口只绑 `127.0.0.1`。
- 凭据在 `.local/common-stack-20261118/minio.env`（0600），不要提交；镜像备份在同目录，GitHub release 为 `Stallones/minio-frozen-backup`。
- yudao 文件配置：S3、`endpoint=http://127.0.0.1:9000`、`domain=http://127.0.0.1:9000/my-workbench`、bucket `my-workbench`、Path Style 开、公开访问关（预签名）、region `us-east-1`；已配置为 id=36（master，2026-11-18），配置测试/上传/预签名下载均通过。

## 3. 构建并启动后端

```bash
cd /home/marcus/project/my-workbench/backend

# JDK 21 构建、target 17（本机暂无 JDK 17）
mvn -pl yudao-server -am -Dmaven.test.skip=true -Dmaven.compiler.release=17 clean package

# 口令从容器环境变量读取，不落盘
export DB_PASSWORD="$(docker inspect postgresql \
  --format '{{range .Config.Env}}{{println .}}{{end}}' | sed -n 's/^POSTGRES_PASSWORD=//p')"

java -jar yudao-server/target/yudao-server.jar --spring.profiles.active=local
```

验证：

```bash
curl -s -X POST http://127.0.0.1:48080/admin-api/system/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin123"}'
# 期望 {"code":0,...,"accessToken":"..."}

# 稳定性：连续执行 20 次，期望全部 code=0（见第 6 节 Druid 说明）
```

Flyway 验证：

```bash
docker exec postgresql psql -U postgres -d my-workbench -c \
  "SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;"
# 期望 version 0–23（0 baseline / 1 erp schema / … / 9 delete unused module dicts /
# 10 delete disabled module menus / 11 erp project core / … / 23 erp work log detail menu），success=t

docker exec postgresql psql -U postgres -d my-workbench -tAc \
  "SELECT count(*) FROM information_schema.tables WHERE table_schema='public' AND table_name LIKE 'erp\_%';"
# 期望 71（33 张核心 ERP + 38 张施工业务）；workbench_ 表应为 0

# 重启一次，日志应出现 "Schema \"public\" is up to date. No migration necessary."
```

首次启动后，若这台 Redis 在 V2 授权前已被旧版本使用过，清理陈旧权限缓存（空 Redis 可跳过）：

```bash
# Flyway 直接写 system_role_menu，不触发管理后台的缓存失效；
# 残留的空 menu_role_ids 会让 @PreAuthorize 误报 403（admin 因超管兜底不受影响）。
docker exec redis sh -c \
  "redis-cli --scan --pattern 'menu_role_ids:*' | xargs -r redis-cli del"
docker exec redis sh -c \
  "redis-cli --scan --pattern 'permission_menu_ids:*' | xargs -r redis-cli del"
```

> V2 / V8 都是一次性迁移：Flyway 正常重启不会重跑；**不要手工重放 V2 文件**（其中
> `DELETE ... id >= 100` 会误删真实用户，根菜单 `UPDATE` 会停用后加的根菜单）。
> **V8 会删除 `system_tenant*` 表与租户菜单**；重导入官方 PG 种子时，如果保留
> `flyway_schema_history`，V8 不会自动重跑，需确认租户菜单/表已删，或重建空库让 Flyway 全量执行。
> **V9/V10 会删除未启用模块的字典与菜单/授权**（D-013）；同理，重导入官方种子且保留
> `flyway_schema_history` 时不会重跑，需确认字典 67/291、菜单 464/993，或重建空库。
> 重启用某模块时必须重新导入该模块的字典/菜单种子，不能只恢复前端目录。

## 4. 启动前端

```bash
cd /home/marcus/project/my-workbench/frontend

# 固定 pnpm 11.16.0：corepack 直接调用时，嵌套的 pnpm 会落到全局版本导致 install 失败
corepack enable pnpm
corepack prepare pnpm@11.16.0 --activate
pnpm -v        # 期望 11.16.0

pnpm install --frozen-lockfile
pnpm dev:antd
# 打开 http://127.0.0.1:5666
```

## 5. 当前已知边界（阶段六后）

- ERP 33 张核心表由 V1 建好；施工业务 38 张表由 V11–V23 建好，统一 `erp_` 前缀、接口 `/admin-api/erp/**`，页面在 `views/erp/construction/**`（D-024）。
- 对象存储使用 MinIO 冻结镜像 `RELEASE.2025-04-22T22-12-26Z`（最后一个带完整 Console 的社区版，已停止维护）；容器 `minio` 属于 `common` 栈，只绑 `127.0.0.1:9000/9001`，bucket `my-workbench`，yudao 文件配置 id=36（master）。镜像备份在 `.local/common-stack-20261118/` 与 GitHub 私有 release `Stallones/minio-frozen-backup`。
- PostgreSQL / Redis 已迁入 compose 项目 `common`（2026-11-18）：PG 数据卷 `common_postgresql-data`（旧匿名卷 `2cac9bc0…` 保留作回滚），Redis 数据卷 `common_redis-data`（旧 `deploy_redis-data` 保留）；容器名仍为 `postgresql` / `redis`，端口不变（`127.0.0.1:5433` / `127.0.0.1:6379`）。
- **多租户功能已删除（D-012，2026-11-17）**：租户 starter/模块/配置、租户菜单（181 子树）、`system_tenant` / `system_tenant_package` 表与序列、前端租户页面/切换器/登录租户下拉均已移除；`/system/tenant/*`、`/system/tenant-package/*` 返回 404。
- **未启用模块残留已清理（D-013，2026-11-18）**：20 个停用根菜单整树（1,825 行）与 1,081 条授权、317 个字典类型 / 1,430 条字典数据已删除；web-antd 的对应 views/api/静态路由已删，右上角 IM 与 FMS 入口已移除；`frontend/apps` 只保留 web-antd（其余四个模板 app 已删除）；侧边栏为系统管理/基础设施/ERP 系统（工作台根 30000 已按 D-024 删除，默认首页 `/erp/home`）。重启用模块需重导该模块的菜单与字典种子。
- `system_*` / `infra_*` 的 `tenant_id` 列仍保留（`NOT NULL DEFAULT 0`），但代码不再读写；数据权限机制保留，只作用于 system 内置表。
- 官方 PG 脚本会创建 `dual` 表，但 Druid 仍使用 `SELECT 1`，不依赖该表。
- 金额/数量统一 `numeric(24,6)`（P-02 占位精度）；单号/备注长度只有 `erp_purchase_in` 有夹具证据（P-11）。
- 阶段三冒烟数据仍保留在本地库（1 产品/1 订单/1 入库/库存 2 等），清空请恢复 `pg_dump` 快照。
- V2 为一次性迁移，不要手工重放；首次在旧 Redis 环境完成授权后，若个别接口 403，按第 3 节清理权限缓存。
- 直接调库存接口时若 `productPrice` 传空，参数校验返回 `code=400`（阶段四 4.4 已给 4 个 `ErpStock*SaveReqVO.productPrice` 加 `@NotNull`；前端默认 0）。

## 6. 常见问题：登录隔次 500

现象：登录「成功一次、失败一次」，日志出现 `getMaxRows error` 或 `This statement has been closed`。

原因：Druid 的 PreparedStatement 缓存在 PostgreSQL 下复用了已关闭的语句。仅设 `pool-prepared-statements: false` 不生效——Druid 的 `setMaxPoolPreparedStatementPerConnectionSize(n)` 在 `n > 0` 时会把缓存强制打开。

处理：确认 `application-local.yaml` 中两项同时存在：

```yaml
pool-prepared-statements: false
max-pool-prepared-statement-per-connection-size: 0
```

改完**必须重新打包**（profile 配置在 jar 内）；启动后 `GET /druid/datasource.json` 应显示 `PoolPreparedStatements=False`、`MaxPoolPreparedStatementPerConnectionSize=0`。
