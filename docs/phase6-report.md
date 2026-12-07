# 阶段六报告：删除多租户功能（2026-11-17）

> 对应官方文档《13-删除功能（以租户为例）》，执行计划 `docs/phase6-plan.md`，决策 `D-012`。
> 2026-11-18 追加 B5–B10「未启用模块残留清理」（D-013），菜单/字典/前端计数以 `docs/module-cleanup-report.md` 为准；本报告 §4、§5、§8 中的 2153/1803、2,788 等读数是阶段六当天的历史快照。
> **阶段六已于 2026-11-18 关闭（D-014）。**
> 结论：**B0–B4 全部执行完毕。后端删除租户 starter / system 租户模块及其耦合，新增 Flyway V8 清理菜单、授权、租户表与序列；前端 web-antd 删除租户页面/API/切换器/登录租户下拉。后端构建、前端 typecheck/build、数据库后置读数、浏览器登录/扫码冒烟均通过；B2/B3 独立只读复核 0 缺陷，B4 文档/证据复核发现 10 项缺陷（1 项 major 回滚顺序 + 9 项计数/命令/残留表述），已全部修复并复核。`tenant_id` 列与数据权限机制按 D-012 保留，仅停止使用。**
> 证据：`.local/tenant-delete-backup-20261117/`（备份与 SHA256）、`/tmp/phase6/`（B2 运行 PID/日志）、`/tmp/b4-*.png`（B4 浏览器截图）。

## 1. 范围与环境

| 项 | 值 |
|---|---|
| 后端 | `yudao-server.jar`，`--spring.profiles.active=local`，`http://127.0.0.1:48080` |
| 前端 | `apps/web-antd`；Vite dev `http://127.0.0.1:5666`；生产构建 `pnpm build:antd` |
| 数据库 | `postgresql`（PG 16.15），库 `my-workbench`，`127.0.0.1:5433` |
| Redis | `redis`，`127.0.0.1:6379` |
| 版本 | 项目 `2026.10-SNAPSHOT`、Java 17、Spring Boot 3.5.15、Node 24.18.0、pnpm 11.16.0 |
| 账号 | `admin/admin123`；本地关闭验证码、关闭 API 加密以外的额外开关 |
| 基线 commit | backend `b3eedb523fe85270c342d22e7d4f376e6f77b111`；frontend `9c86ca4c05a2333100fbc7615c155e504149fb16` |

## 2. B0 基线与备份

备份目录：`.local/tenant-delete-backup-20261117/`。

| 文件 | 读数 |
|---|---|
| `my-workbench.dump` | 602,529 bytes；SHA256 `950776813f4e484f9e08499d9a2592dd44b49f1a850d8cd2abc50fa2b73d243e` |
| `pre-v8.dump` | 602,529 bytes；SHA256 `d7e30b2c3a1779b0c37dc3db5a3cd02520ebbc64cecf92aee283456353122e6e` |
| `backend-source.tar.gz` | 2,018,048 bytes；SHA256 `5ca164940727ee04a01bcd010c57bb9f612e2116e32838a1f1a2c87bee447261` |
| `frontend-source.tar.gz` | 2,944,990 bytes；SHA256 `feecb8edd310b84a2db7cf7069a4e6101fa505652d0b4c2ebf11d73a406134db` |
| `yudao-server-pre-tenant-delete.jar` | 167,320,273 bytes；SHA256 `e8699e1c4d91251ffa12d5d5baa7219427fa5b07d01bdbcaf9c00c1566bd09a4` |
| `baseline.txt` / `pre-v8-state.txt` / `SHA256SUMS` / `pre-b1-references.txt` | 基线 commit、Flyway V0–V7、菜单/授权/租户表计数、删除前引用清单；`SHA256SUMS` 用备份目录内相对路径，`cd .local/tenant-delete-backup-20261117 && sha256sum -c SHA256SUMS` 5 项全 OK |

基线读数：`system_menu=2166`、`system_role_menu=1839`、`system_tenant=3`、`system_tenant_package=2`、`tenant_id` 列 26 个；Flyway V0–V7 全部 `success=t`。

## 3. B1 后端代码

- 删除 54 个文件、修改 76 个文件（含 B0 前已有的 `pom.xml`/YAML 底稿改动），共 130 个文件变化。
- 删除整目录 `yudao-framework/yudao-spring-boot-starter-biz-tenant/`（基线 29 个跟踪文件；B0 备份含 `.flattened-pom.xml` 共 30 个，原盘点记 71 为误计）；删除 system 租户模块 24 文件（`api/tenant`、`controller/{admin,app}/tenant`、`convert/tenant`、`dal/{dataobject,mysql}/tenant`、`service/tenant`）；删除 `TenantCommonApi`。
- 去掉租户耦合：`TenantBaseDO` → `BaseDO`（主构建 7 个 DO + `script/` 3 个演示 DO）、`LoginUser`/`TokenAuthenticationFilter`/`SecurityFrameworkUtils` 的跨租户跳过、`WebFrameworkUtils`/Swagger 的 `tenant-id`/`visit-tenant-id`、WebSocket 会话按租户过滤、`OAuth2TokenServiceImpl` 的 `TenantUtils.execute`、`AdminUserServiceImpl` 配额校验、`MenuService(Impl)`/`MenuController`/`PermissionController` 的租户套餐过滤、二维码 Redis key 租户后缀、日志服务的 `TenantUtils.execute`、ERP 统计 XML 的 OGNL 租户条件。
- 移除 5 处 POM 引用与 starter 自身；删除 `application.yaml` 的 `yudao.tenant` 块与 `application-local.yaml` 的覆盖；`DocumentEnum` / `WebFilterOrderEnum` 去掉租户枚举；`RedisKeyConstants` 注释去掉租户后缀。
- 构建：`mvn -Dmaven.compiler.release=17 -Dmaven.test.skip=true clean package` → `BUILD SUCCESS`（20 模块，21.1s）；jar 167,211,173 bytes，SHA256 `02fa42600e66dfc4531d897460c2d81f6f9c01093feb440df4fe00c3b6f0b6c9`。
- 产物核验：`jar tf` 中 `tenant` 匹配 0；`BOOT-INF/lib` 无 `starter-biz-tenant`；两份 YAML 无租户配置；全仓（排除 `target/`）无 `cn.iocoder.yudao.framework.tenant`、`TenantBaseDO`、`TenantContextHolder`、`TenantUtils`、`@TenantIgnore`、`@TenantJob`、`TenantService`、`TenantCommonApi`、`skipPermissionCheck`、`getMenuListByTenant` 引用。
- 有意保留：`CodegenBuilder.TENANT_ID_FIELD` 与 `codegen/sql/h2.vm` 的 `tenant_id` 分支（生成器继续跳过/声明该列，DB 列保留）；`.http` 示例的 `tenant-id` 请求头；`RoleCodeEnum.TENANT_ADMIN` 与 `AdminUserServiceImpl:305` 的保护检查（角色 109/111 仍存在）。

## 4. B2 数据库 V8

- 新增 `backend/yudao-server/src/main/resources/db/migration/V8__delete_tenant_feature.sql`（118 行，SHA256 `9a3a506f69a816a51fdbbee37a261100dfd138183f5f5e4b0cc9018e282da084`）。
- V8 结构：preflight `DO` 块用递归 CTE 锚定租户菜单（预期 13 行）与授权（预期 36 行），不符即 `RAISE EXCEPTION`；随后删除 `system_role_menu` / `system_menu`，`DROP TABLE IF EXISTS system_tenant, system_tenant_package`，`DROP SEQUENCE IF EXISTS system_tenant_seq, system_tenant_package_seq`。保留所有 `tenant_id` 列。
- 干跑（`BEGIN; V8; ROLLBACK;`）：`DO` → `DELETE 36` → `DELETE 13` → 4 个 DROP 成功；回滚后计数与 Flyway 版本不变。
- 重新构建：`BUILD SUCCESS`（19.1s）；jar 167,212,864 bytes，SHA256 `3698aca93dee37875efe6fae5bcf9ed048ffc0cea62c0c08a54be88b0f16bdb5`；`jar tf` 确认含 V8。
- 首次启动：`Migrating schema "public" to version "8 - delete tenant feature"` → `Successfully applied 1 migration` → `Started YudaoServerApplication in 11.697 seconds`。
- 重启：`Schema "public" is up to date. No migration necessary.`（11.412s），幂等成立。
- 后置读数：Flyway V0–V8 全部 `success=t`；`system_menu` 2166 → **2153**；`system_role_menu` 1839 → **1803**；13 个租户菜单与 36 条授权均为 **0**；`system_tenant` / `system_tenant_package` / 两个序列 `to_regclass` 为空；`tenant_id` 列仍为 **26**。
- API 抽查：登录 `code=0`；`get-permission-info` `code=0`（4 个根菜单 / 84 个菜单 / 247 个权限，tenant 命中 0）；`/admin-api/system/tenant/simple-list` 返回 `{"code":404,...}`；6 条已删租户路由均返回 body `code=404`。
- Redis 仅 4 个 `erp:seq_no:*` 键，无权限/令牌/租户缓存，未执行 `FLUSHDB`。

## 5. B3 前端 web-antd

- 删除 8 个文件：`src/api/system/tenant/index.ts`、`src/api/system/tenant-package/index.ts`、`src/views/system/tenant/{index.vue,data.ts,modules/form.vue}`、`src/views/system/tenantPackage/{index.vue,data.ts,modules/form.vue}`。
- 改写 18 个文件：`api/core/auth.ts`（删 `TenantResult`/`getTenantSimpleList`/`getTenantByWebsite`，二维码请求只留 `isToken:false`）、`api/request.ts`（删 `tenant-id`/`visit-tenant-id`/`isTenantEnable`，保留 `isToken`/`Authorization`/`Accept-Language`）、`store/auth.ts`（删登录前租户校验，保留 `refreshDicts()`）、`layouts/basic.vue`（删 `TenantDropdown` 与切换逻辑，保留 `FmsAccountSetSwitch`）、`preferences.ts`（删 `tenantMode`）、6 个认证页（删租户下拉/`fetchTenantList`/租户前置校验，保留验证码、短信、扫码轮询、社交回调）、2 个 `page.json`（删 `tenant` 块）、`.env`（删 `VITE_APP_TENANT_ENABLE`）；可选清理 3 个共享 `preferences.json` 的 `tenantMode` 块与 `report/ureport` 的 `isVisitTenant` 头。
- 验证：`pnpm -F @vben/web-antd typecheck` 退出码 0；`pnpm build:antd` 11/11 任务成功，`✓ built in 14.66s`，`dist.zip` 10,867,193 bytes，SHA256 `36f2b59530e03b8191e96400579c2dcd362536f34bd162aed17a32ab1c9fae6c`。
- 改动文件 `oxlint` 无输出；5 个改写 JSON 均可解析；`dist/` 检索 `system/tenant`、`tenant-package`、`getTenantSimpleList`、`getTenantByWebsite`、`visit-tenant-id` 均 0 命中；登录表单 schema 无 `tenantId`，布局模板无 `TenantDropdown`。

## 6. B4 运行时验证与文档

### 6.1 浏览器冒烟（Playwright + 本机 Chromium headless）

| 场景 | 读数 |
|---|---|
| 登录页 `/auth/login` | 页面文本无「租户」；仅 2 个输入框（用户名/密码）；`.ant-select` 数量 **0**；console/page error **0**；截图 `/tmp/b4-login.png` |
| 用户名登录 | `admin/admin123` 登录成功，跳转 `/dashboard/workspace`；页面与 header 文本均无「租户」；截图 `/tmp/b4-dashboard.png` |
| 请求头 | `auth/login`、`dict-data/simple-list`、`auth/get-permission-info`、`notify-message/get-unread-count` 的 `tenant-id` / `visit-tenant-id` 均为 **null**；登录请求无 Authorization，其余请求有 Bearer |
| 扫码登录 `/auth/qrcode-login` | `create-qrcode` `code=0`，二维码 `<img>` 渲染 1 个；页面无「租户」；console/page error **0**；截图 `/tmp/b4-qr-login.png` |
| 后端 | 登录接口 HTTP 200 / `code=0`，返回 accessToken |

### 6.2 文档更新

- 本报告；`docs/phase6-plan.md` 追加 B1/B2/B3/B4 执行结果。
- `docs/decision-log.md` D-012（B2 时写入）。
- `docs/local-changes.md` 新增「阶段六」核心代码改动登记；`docs/plan.md` 硬约束补例外指针。
- `docs/upstream.md` 新增本地删除租户的升级注意；`docs/runbook-local.md` 更新 Flyway 版本、菜单计数与租户删除说明。
- `MEMORY.md` 未改（用户未要求长期记住本阶段删除边界）。

## 7. 失败、偏差与修复

| 问题 | 处理 |
|---|---|
| B1 首次构建被 `unzip` 缺失阻塞 | 改用 `jar tf` 检查 jar 内容 |
| B2 前 preflight 发现待测 jar 构建于 V8 之前、只含 V1–V7 | 重建后再验证，确认 V8 在 jar 内 |
| V8 注释误写「NOT EXISTS 语义」 | 改为「成功执行后菜单/授权匹配 0 行，删除为 no-op」 |
| 计划中的备份路径与实际文件不符 | 改为 `.local/tenant-delete-backup-20261117/{my-workbench.dump,pre-v8.dump,backend-source.tar.gz,frontend-source.tar.gz}`，并把 dump 哈希补进 `SHA256SUMS` |
| `D-012` 未及时写入决策日志 | 用户批准 B2 后补写 `docs/decision-log.md` |
| 想清空 Redis 避免旧缓存，命令被安全策略拒绝 | 改为只读 `--scan` 盘点；确认仅 4 个单号缓存后不做任何删除 |
| B4 Playwright 默认浏览器版本缺失 / 完整 Chromium 缺 `libcups` | 改用本机已安装的 `chromium_headless_shell-1228`，冒烟通过 |

## 8. 残留、行为变化与风险

- `tenant_id` 列全部保留（26 个），历史值未清零（如 `system_role_menu` 1795/1803、`system_dept` 16/20）；D-012 明确仅停止使用，不清理。
- `RoleCodeEnum.TENANT_ADMIN` 与 `AdminUserServiceImpl:305` 的保护检查有意保留；角色 109/111 仍存在（授权各 -12）。
- 代码生成器仍识别 `tenant_id` 并跳过/声明该列；`.http` 示例仍有 `tenant-id` 请求头。
- 未迁移业务模块仍有 `tenantId` 残留：`views/report/ureport/data.ts` 读取 `accessStore.tenantId`，代码有 truthiness 判断（空值时不加参数）；`views/mall/promotion/diy/.../decorate/index.vue` 的预览 URL **无条件**拼接 `&tenantId=${accessStore.tenantId}`（干净会话为 `tenantId=null`；`tenantId` 在 access store 的 persist 列表中，升级会话可能恢复旧值），本次未改 mall 模块；`views/iot` 示例 DDL、`views/bpm` vendored 设计器描述符含 `*TenantId` 字段。
- 共享 `@vben/stores` 的 `tenantId`/`visitTenantId` 状态与共享 `packages/locales/.../authentication.json` 的 `tenantTip` 键保留（D-012 只清理 web-antd，避免其他 app typecheck 失败）。
- 行为变化：`/system/tenant/*`、`/system/tenant-package/*` 接口消失；菜单 181 子树消失；`system_tenant*` 表消失；前端不再发送租户请求头。
- 干净基线（官方 PG 种子 + V1–V8）应为 `system_menu=2150`、`system_role_menu=1796`；本机现有 2153/1803 含 3 条软删 E2E 菜单与 7 条 role-302 授权。
- **升级/重装注意**：官方 PG 种子重导入且保留 `flyway_schema_history` 时不会自动重跑 V8；新库首次启动会自动执行。`docs/runbook-local.md` 已加警告。

## 9. 回滚

1. **先移除 V8，避免回滚后被再次删除**（三选一）：
   - 把 `backend/yudao-server/src/main/resources/db/migration/V8__delete_tenant_feature.sql` 移出 migration 目录；
   - 或直接用 B0 备份的 `yudao-server-pre-tenant-delete.jar`（V1–V7）启动；
   - 重建后确认 jar 不含 V8：`jar tf backend/yudao-server/target/yudao-server.jar | grep V8__delete_tenant_feature` 应为空。
2. 停应用；在仓库根执行（宿主机无 `pg_restore`，必须走容器）：
   ```bash
   docker exec -i postgresql pg_restore -U postgres --clean --if-exists -d my-workbench \
     < .local/tenant-delete-backup-20261117/pre-v8.dump
   ```
3. 代码：用 `backend-source.tar.gz` / `frontend-source.tar.gz` 覆盖对应目录，或 `git checkout` 回 B0 commit（未提交的本阶段改动需先保存）。解压覆盖**不会删除**现存的 V8 文件，步骤 1 必须先做。
4. 重新构建并启动；确认 `flyway_schema_history` 最新为 V7、`system_tenant` 有 3 行、租户菜单 13 行、租户授权 36 行。
5. 前端 `pnpm install --frozen-lockfile && pnpm build:antd`。

## 10. 独立评审

- **B2 数据库/后端（3 路只读）PASS**：V8 checksum `-2013467510`，9 条历史 0 失败/0 重复；对象级 diff 为 94→92 张表、81→79 个序列，恰好只少 2 张租户表 + 2 个租户序列；角色 109/111 授权 292/257 → 280/245（各 -12），0 用户绑定；48 条菜单孤儿授权 + 1 条角色孤儿授权迁移前后完全一致；菜单树 0 行缺父；运行中 jar 的 inode/SHA256 与磁盘一致，262 个嵌套依赖中无租户 starter。
- **B3 前端（3 路只读）PASS**：残留引用、认证流程等价性、HTTP 客户端/布局/偏好/语言包三个维度，0 条确认缺陷（3 个 reviewer 均返回空 findings；242 次工具调用）。
- **B4 文档/证据复核**：独立只读复核 + 主 agent 自查共发现 10 项缺陷，已全部修复：
  1. **major**：§9 回滚未要求先移除 V8，按原文恢复 `pre-v8.dump` 后重启会重跑 V8 再次删表；已改为先移出/用 pre-tenant-delete jar，再 `docker exec` 恢复。
  2. mall DIY 预览「自动省略 tenantId」表述不实（实际无条件拼接）；已按真实现状改写 §8 与 plan B3 结果。
  3. 「starter 71 文件」误计；实为 29 个跟踪文件（tar 30，含 `.flattened-pom.xml`），已在报告/`local-changes`/`upstream`/`plan` 全部改正。
  4. `local-changes` infra「13 个 DO」不符；实为 9 DO + `FileController` + 3 Job（13 个 `@TenantIgnore`），总 16 文件；已改正。
  5. plan B3「计划内 15 个」应为 14 个（14+3 共享 JSON+1 ureport=18）；已改正并注明 oxlint 覆盖 15 个源文件。
  6. runbook `users=1` 与原始计数（2，含软删 E2E 用户 id=244）不符；查询改为 `deleted=0` 并加注。
  7. runbook 工作台菜单归因 V3 → 实为 V4（V6 改顶级单页）；已改正。
  8. runbook `productPrice` 空值描述过期；阶段四 4.4 已加 `@NotNull`，现返回 `code=400`。
  9. `SHA256SUMS` 混用相对路径导致任意 cwd 校验失败；改为统一备份目录内相对路径，`sha256sum -c` 5/5 OK。
  10. §9 `jar tf` 路径改为仓库根基准 `backend/yudao-server/...`。

## 11. 结论

阶段六按 D-012 完成：多租户功能已从后端代码、数据库菜单/授权/表、前端 web-antd 三个层面删除，`tenant_id` 列与数据权限机制保留。构建、迁移、静态检查、浏览器登录/扫码冒烟全部通过；B4 复核发现的 10 项文档/证据缺陷已全部修复（回滚顺序、文件计数、runbook 查询与归因、校验清单路径），无未解决的阻断项。剩余项均为已登记的有意残留或未迁移模块，不影响当前 system/infra/erp 范围。

## 12. 后续清理（B5–B10，2026-11-18）

阶段六关闭前，按用户指示继续清理未启用模块残留（D-013）：web-antd 删除 2,788 个文件（禁用模块 + Vben 演示 dashboard）；随后 `frontend/apps` 只保留 web-antd，web-ele/web-antdv-next/web-naive/web-tdesign 四个模板 app 整目录删除（B10）；新增 V9 删字典（345 → 27 类型、1558 → 127 数据）与 V10 删菜单/授权（2153 → 328、1803 → 722）。详见 `docs/module-cleanup-report.md`。本报告 §4/§5/§8 的菜单、授权、dist 读数为阶段六当天快照，不再更新。
