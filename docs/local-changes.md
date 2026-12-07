# 本地改动记录（local changes）

规则：凡是改动 `yudao-framework` / `yudao-module-system` / `yudao-module-infra` 的**核心代码**（Java、SQL、配置模板），必须在此登记：改了什么、为什么、能不能靠配置绕开、后续升级怎么处理。
只改本项目的配置文件（`application-local.yaml`、`.env`、新增模块）不算「核心代码」，但涉及行为变化的也一并记在「配置类改动」小节，便于排查。

当前状态：**阶段六「删除多租户」已按 D-012 执行完毕（2026-11-17）；随后按用户 2026-11-18 指示执行 B5–B10「未启用模块残留清理」（D-013）：web-antd 删除禁用模块前端文件，新增 V9 删字典、V10 删菜单/授权；`frontend/apps` 只保留 web-antd。** 阶段五验收已完成并关闭（2026-11-16，用户确认保留 G4 残留）；阶段三/四缺陷通过新增 V6、E2E D-01 通过 V7 修复，均未改已应用迁移与 Java 代码。V9/V10 未改 V1–V8。**阶段六已于 2026-11-18 关闭（D-014）。**

## 核心代码改动

> 阶段六（2026-11-17，D-012）按 D-012 与 `docs/phase6-plan.md` 删除多租户；完整文件清单与验证读数见 `docs/phase6-report.md` §3。

| 日期 | 模块 | 文件 | 改动 | 理由 | 上游升级影响 |
|---|---|---|---|---|---|
| 2026-11-17 | framework | `yudao-spring-boot-starter-biz-tenant/`（基线 29 个跟踪文件；备份含 `.flattened-pom.xml` 共 30 个） | 删除租户 starter：`TenantContextHolder`、`TenantUtils`、`TenantBaseDO`、`TenantProperties`、`TenantDatabaseInterceptor`、`TenantSecurityWebFilter`、`TenantContextWebFilter`、`@TenantIgnore`、`TenantJob`、Redis/MQ 租户集成 | 按官方文档 13 删除多租户（D-012） | 上游升级不恢复该 starter；官方租户实现变更不再合入 |
| 2026-11-17 | framework | `yudao-common/.../biz/system/tenant/TenantCommonApi.java`（删）、`enums/DocumentEnum.java`、`enums/WebFilterOrderEnum.java`、`biz/system/oauth2/dto/OAuth2AccessTokenCheckRespDTO.java` | 删 `TenantCommonApi`；枚举去掉 `TENANT` / `TENANT_CONTEXT_FILTER` / `TENANT_SECURITY_FILTER`；token DTO 去 `tenantId` | D-012 | 上游新增租户枚举/常量时人工评估 |
| 2026-11-17 | framework | `LoginUser.java`、`TokenAuthenticationFilter.java`、`SecurityFrameworkServiceImpl.java`、`SecurityFrameworkUtils.java`、`WebFrameworkUtils.java`、`YudaoSwaggerAutoConfiguration.java`、`JsonWebSocketMessageHandler.java`、`WebSocketSessionManagerImpl.java`、`WebSocketFrameworkUtils.java`、`DataPermissionRuleHandler.java`、`yudao-spring-boot-starter-websocket/pom.xml` | 去掉 `tenantId` 字段、`tenant-id`/`visit-tenant-id` 请求头、跨租户跳过权限、Swagger 租户参数、WebSocket 按租户过滤、data-permission 租户放行 | D-012 | 上游升级按「保留无租户版本」解决冲突 |
| 2026-11-17 | system | 租户模块 24 文件：`api/tenant`、`controller/{admin,app}/tenant`、`convert/tenant`、`dal/{dataobject,mysql}/tenant`、`service/tenant` | 整体删除 | D-012 | 不恢复 |
| 2026-11-17 | system | 17 个 `@TenantIgnore` 文件 + `AdminUserServiceImpl`、`MenuService(Impl)`、`MenuController`、`PermissionController`、`OAuth2TokenServiceImpl`、`AdminAuthQrcodeRedisDAO`、`DeptServiceImpl`、`ErrorCodeConstants`、`RedisKeyConstants`、`DemoJob`、`TokenCleanJob`、`CaptchaController`、`SmsCallbackController`、`OAuth2OpenCheckTokenRespVO`、`OAuth2AccessTokenMapper`、`OAuth2RefreshTokenMapper` | 删租户注解/上下文、配额校验、租户套餐菜单过滤、二维码 Redis key 租户后缀、跨租户 token 逻辑；`TenantBaseDO` → `BaseDO` | D-012 | 上游升级需逐文件比对 |
| 2026-11-17 | infra | 9 个 DO（`CodegenColumnDO`、`CodegenTableDO`、`ConfigDO`、`DataSourceConfigDO`、`FileConfigDO`、`FileContentDO`、`FileDO`、`JobDO`、`JobLogDO`）、`ApiAccessLogServiceImpl`、`ApiErrorLogServiceImpl`、`JobLogCleanJob`、`AccessLogCleanJob`、`ErrorLogCleanJob`、`FileController`、`yudao-module-infra/pom.xml`（共 16 文件；13 个 `@TenantIgnore` 文件 = 9 DO + FileController + 3 Job） | 去掉 `TenantUtils.execute` / `@TenantIgnore` / `TenantBaseDO`；日志服务恢复直接插入 | D-012 | 上游升级需比对 |
| 2026-11-17 | server | `yudao-server/src/main/resources/db/migration/V8__delete_tenant_feature.sql`（新增） | 递归 CTE 删除 13 条租户菜单 + 36 条授权，`DROP` `system_tenant` / `system_tenant_package` 及两个序列；保留 `tenant_id` 列 | 数据层清理（D-012） | 官方种子重导入且保留 `flyway_schema_history` 时不会重跑；新库首次启动自动执行 |
| 2026-11-18 | server | `yudao-server/src/main/resources/db/migration/V9__delete_unused_module_dicts.sql`（新增） | 按 29 个类型名白名单删除未启用模块字典：`system_dict_type` 345 → 27，`system_dict_data` 1558 → 127（318 类型 / 1431 数据） | 未启用模块残留清理（D-013） | 重启用模块需重导官方种子字典；已应用迁移不回改 |
| 2026-11-18 | server | `yudao-server/src/main/resources/db/migration/V10__delete_disabled_module_menus.sql`（新增） | 以 20 个停用根为锚点递归删除 1,825 行菜单 + 1,081 条 `system_role_menu`；启用根 1/2/597/30000 预检 0 命中 | 未启用模块残留清理（D-013） | 重启用模块需重导官方种子菜单；执行后需清 Redis 权限缓存 |
| 2026-11-17 | 构建 | `pom.xml`、`yudao-dependencies/pom.xml`、`yudao-framework/pom.xml`、`yudao-spring-boot-starter-websocket/pom.xml`、`yudao-module-system/pom.xml`、`yudao-module-infra/pom.xml`、`yudao-server/pom.xml` | 移除租户 starter 的 module / dependency | D-012 | — |
| 2026-11-17 | 配置 | `yudao-server/src/main/resources/application.yaml`、`application-local.yaml` | 删除 `yudao.tenant.enable` 配置块 | D-012 | — |
| 2026-11-17 | script | `script/seata/.../DemoSeataAccountDO.java`、`DemoSeataOrderDO.java`、`script/sharding/.../DemoShardingOrderDO.java` | `TenantBaseDO` → `BaseDO`（演示脚本，不在主 reactor） | D-012 | — |

## 配置类改动

| 日期 | 文件 | 改动 | 理由 |
|---|---|---|---|
| 2026-11-16 | `yudao-server/src/main/resources/application-local.yaml` | `pool-prepared-statements: false` + `max-pool-prepared-statement-per-connection-size: 0` | PG + MyBatis-Plus `selectWithCursor` 与 Druid 语句缓存冲突，登录稳定「成功一次失败一次」（`This statement has been closed`）。只设 `pool-prepared-statements: false` 不生效：Druid 的 `setMaxPoolPreparedStatementPerConnectionSize(n)` 在 `n > 0` 时会把 `poolPreparedStatements` 强制改回 `true`（1.2.28 字节码确认），故 max 必须为 0；复测 20 次登录全通过、日志 0 条相关 ERROR |
| 2026-11-16 | `yudao-server/src/main/resources/application-local.yaml` | 数据源改 PostgreSQL（`127.0.0.1:5433/my-workbench`，账号/口令走 `${DB_USERNAME}`/`${DB_PASSWORD}` 环境变量）；Druid `validation-query` 改 `SELECT 1`；新增 `yudao.tenant.enable: false`（阶段六已删除该配置） | 执行 D-004 / D-003 / D-007；口令不落盘 |
| 2026-11-16 | `yudao-server/pom.xml` | 显式加入 `org.postgresql:postgresql` | starter-mybatis 里该驱动是 optional，不会传递 |
| 2026-11-16 | `yudao-server/pom.xml` | 加入 `org.flywaydb:flyway-core`、`org.flywaydb:flyway-database-postgresql`（版本由 Boot BOM 管理，11.7.2） | 阶段三引入 Flyway（D-005）；PG 需额外 database 模块 |
| 2026-11-16 | `yudao-server/src/main/resources/application-local.yaml` | 新增 `spring.flyway`：`enabled=true`、`baseline-on-migrate=true`、`baseline-version=0`、`locations=classpath:db/migration`、`validate-on-migrate=true`、`out-of-order=false` | 官方 PG 脚本已建表，先 baseline 0 再执行 V1/V2 |
| 2026-11-16 | `yudao-server/src/main/resources/application.yaml` | 新增 `spring.flyway.enabled: false`，只由 local profile 覆盖为 true | flyway-core 在 classpath 时 Spring Boot 默认开启；dev/test profile 会拿 PG 迁移脚本跑 MySQL，启动直接失败（V2 评审发现） |
| 2026-11-16 | `yudao-server/src/main/resources/db/migration/V1__erp_schema.sql`、`V2__seed_erp_grants_and_menu_cleanup.sql`（新增） | ERP 33 表/33 序列；ERP 菜单授权、根菜单停用、演示用户清理 | 阶段三交付；V1 由 schema map 反推生成，未复制官方 ERP SQL |
| 2026-11-16 | `backend/pom.xml`、`yudao-server/pom.xml` | 取消 `yudao-module-erp` 的 module 与 dependency 注释 | 阶段二启用 ERP（用户要求只启用 system/infra/erp） |
| 2026-11-16 | `yudao-module-erp/pom.xml` | 删除 `yudao-spring-boot-starter-test` 依赖 | mini 仓库缺该 starter；不复制 `src/test`（P-06 最小方案） |
| 2026-11-16 | `frontend/apps/web-antd/.env` | `VITE_APP_TENANT_ENABLE=false` | 关闭租户（D-003） |
| 2026-11-16 | `backend/sql/local/seed-fix-phase2.sql`（新增） | 删除 `system_users` 中 `id >= 100` 的演示用户及 `system_user_role` | P-05：去掉重名 `test`，避免关租户后登录报错 |
| 2026-11-16 | `deploy/docker-compose.local.yaml`（新增） | Redis 7 服务（127.0.0.1:6379，无密码，仅本机） | 登录/token/ERP 单号依赖 Redis；PG 复用已有容器 |
| 2026-11-16 | `backend/yudao-server/src/main/resources/db/migration/V3__erp_column_comments.sql`（新增） | 19 个 `erp_*` `status` 列、2 个 `default_status` 列、财务 12 个金额列加 `COMMENT ON COLUMN`；金额统一「元」 | 阶段四 4.1 / P-10；只加注释，不改类型/默认值，可重复执行 |
| 2026-11-16 | `backend/yudao-server/src/main/resources/db/migration/V4__workbench_skeleton.sql`（新增） | `system_menu` 30000（`/workbench`）+ 30001（`index`，`workbench/index`）；role 1 / role 300 各 2 条授权（13400 / 13500 段） | 阶段四 4.2 / D-006 / D-009；菜单 `ON CONFLICT`、授权 `NOT EXISTS` 保证幂等 |
| 2026-11-16 | `backend/yudao-server/src/main/resources/db/migration/V5__advance_system_sequences.sql`（新增） | `setval` 推进 `system_menu_seq` / `system_role_seq` / `system_role_menu_seq` 到当前最大 ID | 阶段四验证补充：V2/V4 显式写入 300 / 13000+ / 30000+ 但没有推进官方序列，后台新建追到这些 ID 会主键冲突；幂等 |
| 2026-11-16 | `frontend/apps/web-antd/src/views/workbench/index.vue`、`frontend/apps/web-antd/src/api/workbench/index.ts`（新增） | 空白工作台骨架：`Page` + 当前用户卡片 + 3 个占位卡片；复用 `/system/user/profile/get` 验证请求链路 | 阶段四 4.3 / D-006；不新建后端 workbench 模块 |
| 2026-11-16 | `backend/yudao-module-erp/.../stock/vo/{in,out,move,check}/ErpStock*SaveReqVO.java` | 4 个 `productPrice` 加 `@NotNull` | 阶段四 4.4；`total_price` 为 NOT NULL，空单价原先落到 DB 才报错，现由参数校验返回 `code=400` |
| 2026-11-16 | `backend/yudao-module-erp/.../{purchase,sale}/vo/.../*SaveReqVO.java` | 采购订单/采购退货/销售订单/销售出库/销售退货 5 个 `items` 加 `@Valid`（采购入库原本已有） | 阶段四 4.5；嵌套明细的 `@NotNull` 生效 |
| 2026-11-16 | `backend/yudao-module-erp/.../finance/vo/*.java` | 财务 4 个 VO 的 `@Schema` 文案「单位：分」改「单位：元」，共 10 处 | 阶段四 4.6 / P-10；不改 DO 字段名与 DO 注释 |
| 2026-11-16 | `frontend/apps/web-antd/src/views/erp/{finance/account,sale/customer,product/unit,product/category,product/product}/index.vue` | 补 `defineOptions`：`ErpAccount` / `ErpCustomer` / `ErpProductUnit` / `ErpProductCategory` / `ErpProduct` | 阶段四 4.7 / P-15；与菜单 `component_name` 一致，保证 keep-alive |
| 2026-11-16 | `backend/yudao-server/src/main/resources/db/migration/V6__acceptance_fixes.sql`（新增） | ① `erp_sale_order` / `erp_sale_order_items` 的 `out_count`、`return_count` 存量 NULL 回填 0，并设 `DEFAULT 0 NOT NULL`；② 工作台菜单 30000 改为顶级单页（`type=2`、`path=/workbench`、`component=workbench/index`），删除子菜单 30001 及其授权 | 阶段五验收失败项回退修复：① G4 销售订单反审核 NPE（`ErpSaleOrderServiceImpl:149`）；② G5 访问 `/workbench` 只渲染布局并报 `Component view not found`，子页面实际在 `/workbench/index`。按 D-010 取代阶段四「2 行菜单」判据；未改 V1–V5 |
| 2026-11-17 | `backend/yudao-server/src/main/resources/db/migration/V7__fix_sale_out_receipt_price.sql`（新增） | `erp_sale_out.receipt_price` 存量 NULL 回填 0，并设 `DEFAULT 0 NOT NULL` | E2E D-01：`createSaleOut` 不写该列，新建行恒为 NULL；反审批 `ErpSaleOutServiceImpl:175` 直接 `getReceiptPrice().compareTo(ZERO)` 抛 NPE（HTTP 200 / code=500），任何新建销售出库单无法反审批、库存无法回补。与 V6 同类修法（0 表示未收款），未改 V1–V6、未改 Java。回归：`/tmp/e2e-magpie/fix_d01_regression.py` 全绿（新建行 receipt_price=0、反审批 code=0、库存 2→4、流水 SALE_OUT_CANCEL +2、活动数据回归基线）。上游升级时若官方已修该缺陷，可保留本迁移（幂等）或与本地补丁合并；不回改已应用迁移 |
| 2026-11-17 | `frontend/apps/web-antd/.env` | 删除 `VITE_APP_TENANT_ENABLE=false` | 阶段六 D-012；租户开关已无意义 |
| 2026-11-17 | `frontend/apps/web-antd/src/api/{core/auth,request}.ts`、`src/store/auth.ts`、`src/layouts/basic.vue`、`src/preferences.ts`、6 个认证页、2 个 `page.json`、`src/api/report/ureport/index.ts`、`packages/locales/src/langs/{en-US,zh-CN,zh-TW}/preferences.json` | 删除租户 API/页面引用、登录租户下拉、布局租户切换、`tenant-id`/`visit-tenant-id` 请求头、`tenantMode` 偏好与语言包键；`isVisitTenant` 头清理 | 阶段六 D-012；只清理 web-antd，共享包仅删无引用的语言包文本，避免其他 app typecheck 失败 |
| 2026-11-18 | `frontend/apps/web-antd` | 删除右上角 IM 按钮与 FMS 账套切换；删除 16 个禁用模块的 `views`/`api`、14 个 route、`external/pms.ts`、`store/mall`；删除 Vben 演示 `views/dashboard`，`/dashboard/*` 重定向 `/workbench`，`defaultHomePath` 改 `/workbench` | D-013；共删 2,788 文件，typecheck/build/浏览器冒烟通过 | 重启用模块需恢复对应前端目录与路由 |
| 2026-11-18 | `frontend/apps` | B9 先在 web-ele 删除 2,780 个禁用模块文件；随后 B10（用户追加）整目录删除 `web-ele` / `web-antdv-next` / `web-naive` / `web-tdesign`（共 7,424 跟踪文件），`apps` 只保留 `web-antd`；同步删根 `package.json` 8 个脚本、workspace/launch/CI/changeset 条目并更新 lockfile | D-013；web-antd typecheck/build/浏览器冒烟通过 | 恢复 app 需从上游或 git 历史取回，并重新做租户/模块清理 |
| 2026-11-18 | `deploy/docker-compose.common.yaml`（新增）、`deploy/docker-compose.local.yaml`（归档）、`docs/runbook-local.md`、`docs/decision-log.md` | PostgreSQL / Redis / MinIO 统一到 compose 项目 `common`；PG/Redis 数据卷迁移为 `common_postgresql-data` / `common_redis-data`，旧卷保留 | D-016/D-017；本地依赖容器通用化 |
| — | — | — | — |
