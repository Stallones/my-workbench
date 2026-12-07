# 阶段二执行记录（2026-11-16）

> 对应 `docs/plan.md §3.1`，决策依据 `docs/decision-log.md` D-004 / D-007。
> 结论：**底座已通**——system / infra / erp 可编译、可启动、可登录；ERP 接口在阶段三建表前列为预期失败。

## 1. 做了什么

| 项 | 动作 | 结果 |
|---|---|---|
| 3.1.1 ERP 模块 | 从 `_ref/ruoyi-vue-pro`（`4db71a7d`）复制 `yudao-module-erp/src/main`（216 Java、2 Mapper XML），启用 `backend/pom.xml` 的 module 与 `yudao-server/pom.xml` 依赖（保留 `${revision}`） | 构建通过 |
| 3.1.2 test starter | 删除 ERP pom 的 `yudao-spring-boot-starter-test`；不复制 `src/test` | 构建通过（P-06 最小方案） |
| 3.1.3 PostgreSQL | 新建库 `my-workbench`，导入 `ruoyi-vue-pro.sql` + `quartz.sql`；`application-local.yaml` 改 PG；server pom 显式加 `org.postgresql:postgresql`；Druid `validation-query` 改 `SELECT 1` | 启动成功，无驱动/连接错误 |
| 3.1.4 租户与用户 | 后端 `yudao.tenant.enable=false`、前端 `VITE_APP_TENANT_ENABLE=false`；新增并执行 `backend/sql/local/seed-fix-phase2.sql` 删除 `id >= 100` 演示用户；**未改** `system_role.data_scope` 与 `DataPermissionConfiguration` | `system_users` 仅剩 admin |
| 3.1.5 构建启动 | JDK 21 构建、`-Dmaven.compiler.release=17`；`java -jar ... --spring.profiles.active=local`；前端 `corepack pnpm@11.16.0 install` + `pnpm dev:antd` | 后端 48080、前端 5666 |

配套文件：

- `deploy/docker-compose.local.yaml`：Redis 7（`127.0.0.1:6379`，仅本机，无密码）。
- `backend/sql/local/seed-fix-phase2.sql`：幂等清理演示用户。
- `docs/runbook-local.md`：本地启动手册。
- `docs/local-changes.md`：配置类改动已登记；`yudao-framework` / `system` / `infra` 核心代码零改动。

## 2. 验收证据

### 2.1 构建

```text
mvn -pl yudao-server -am -Dmaven.test.skip=true -Dmaven.compiler.release=17 clean package  → EXIT=0
yudao-server/target/yudao-server.jar                                                       → 159 MB
yudao-module-erp/target/classes/.../ErpProductController.class                              → 存在
mvn -pl yudao-server dependency:tree -Dincludes=cn.iocoder.boot:yudao-module-erp            → 仅 2026.10-SNAPSHOT
```

### 2.2 数据库

| 检查 | 结果 |
|---|---|
| `system_menu` | 2162 |
| `system_users` | 21 → **1**（seed 修正后） |
| `system_users.username='test'` | **0** |
| `system_role_menu` | 1552（未改） |
| `system_dict_type` / `system_dict_data` | 344 / 1557 |
| `system_role.data_scope` | 1:1, 2:2, 3:1, 109:1, 111:1, 155:2, 162:2（未改） |
| ERP 菜单 597–736（排除 735） | 139 |
| ERP `system_role_menu` | 0（阶段三补授权） |

### 2.3 运行时

```text
Started YudaoServerApplication in 11.46 seconds
Tomcat started on port 48080
POST /admin-api/system/auth/login (admin/admin123)  → code=0，返回 accessToken
GET  /admin-api/system/user/page                     → code=0，total=1
GET  /admin-api/erp/product/page                     → code=501「表结构未导入」（阶段三前的预期结果）
GET  http://127.0.0.1:5666/                          → HTTP 200，<title>芋道管理系统
pnpm build:antd                                      → EXIT=0，11 tasks successful（31s），产出 dist.zip
```

- 最终构建的启动日志 `ERROR` 计数：0；`getMaxRows` / `This statement has been closed` 均为 0。
- 无 `tenantLineInnerInterceptor` / `tenantContextWebFilter` / `tenantSecurityWebFilter`；SQL 日志中无 `tenant_id = ?` 过滤；无 `dept_id IN (...)` 条件。

### 2.4 登录稳定性回归（独立验证发现的缺陷及修复）

首轮验证只做了单次登录，因此漏掉了一个真实缺陷。独立复核时连续登录暴露：

```text
0 / 500 系统异常 / 0 / 500 系统异常 / 0 / 500 系统异常
AdminUserMapper.selectWithCursor → DruidPooledPreparedStatement getMaxRows error
  → PSQLException: This statement has been closed
```

原因：Druid 的 PreparedStatement 缓存在 PG 下复用了已关闭的语句。仅配置 `pool-prepared-statements: false` **无效**，因为 `DruidAbstractDataSource.setMaxPoolPreparedStatementPerConnectionSize(n)` 在 `n > 0` 时会把 `poolPreparedStatements` 强制改回 `true`（1.2.28 字节码确认），而 `Properties` 的绑定顺序不确定。

修复：`application-local.yaml` 同时设置 `pool-prepared-statements: false` 与 `max-pool-prepared-statement-per-connection-size: 0`，重新打包。

回归证据（修复后、最终 jar）：

```text
GET /druid/datasource.json → PoolPreparedStatements=False, MaxPoolPreparedStatementPerConnectionSize=0, DbType=postgresql
连续登录 20 次               → ok=20 fail=0
日志 getMaxRows / statement closed / ERROR → 0 / 0 / 0
```

## 3. 与阶段一计划的偏差（均已回写文档）

1. **Druid/Dual 的表述已更正。** 阶段一记录为「PG 上必现失败」；实测官方 PG 脚本会创建 `dual` 表，导入后 `SELECT 1 FROM DUAL` 可执行。仍改为 `SELECT 1`：不依赖伪表，且空库时报错更明确。`docs/plan.md` §3.1.3 与风险表已同步。
2. **pnpm 版本冲突。** 初次 `corepack pnpm install` 在 postinstall 阶段因嵌套调用到全局 pnpm 11.17.0 而失败。处理：`corepack enable pnpm` 后统一为 `pnpm@11.16.0`（P-17 建议值），再次安装成功。
3. **数据库口令不落盘。** `application-local.yaml` 使用 `${DB_USERNAME:postgres}` / `${DB_PASSWORD}`，运行时从容器环境变量读取；仓库 diff 中只有被删除的旧演示口令，没有新增密钥。
4. **Druid 语句缓存导致登录隔次失败（首轮漏检，已修复）。** 单次登录验收掩盖了「成功一次、失败一次」的稳定复现缺陷；独立复核发现后按 §2.4 修复并做 20 次回归。教训：登录/关键接口验收必须连续多次执行。

## 4. 未做 / 留给阶段三

- 33 张 ERP 表、33 个序列、索引与约束（V1）。
- ERP 菜单授权（139 条）与未启用模块根菜单停用（V2）。
- Flyway 接入与 baseline=0（V1 起）。
- 工作台骨架（V3，阶段四）。
- 财务金额单位「元」的具体对齐（P-10 已定方向，改 DDL 注释/VO/前端 label 在阶段三/四）。
