# 阶段六执行计划：删除多租户功能（按官方文档 13）

> 依据：`D:\Markdown\ruoyi-vue-pro-doc\萌新必读\13-删除功能（以租户为例）.md`
> 编写日期：2026-11-17
> 状态：**仅计划，尚未执行任何删除**；等待用户批准后再开工。
> 基线：后端 `master-jdk17` HEAD `b3eedb5`（另有未提交的 ERP 迁移改动）；前端 HEAD `9c86ca4`；主库 `my-workbench` 已应用 Flyway 0–7，下一个版本为 **V8**。
> 治理口径：沿用阶段五做法。项目根不是 git 仓库，后端/前端是两个独立仓库，且没有 `docs/mgmt/`；因此不套用受管批次/commit 锚，改用「构建产物 SHA256 + Flyway 历史 + DB 计数 + 进程状态」作为验收锚。**本阶段不提交、不推送**，除非用户另行要求。

---

## 0. 先回答：文档 12 的迁移做完了吗？

**结论：可运行闭环已经完成；文档 12 的“清理型”步骤没有全部完成。**

| 层面 | 状态 | 依据 | 未完成项 |
|---|---|---|---|
| 后端模块 | **已完成** | `backend/pom.xml` 只启用 `yudao-module-system` / `yudao-module-infra` / `yudao-module-erp`；ERP 源码已复制进 `backend/yudao-module-erp`；阶段二至五构建、启动、E2E 均通过 | 无 |
| 数据库 | **部分完成，且采用了不同做法** | 非核心根菜单已按 P-04 置为 `status=1`（停用），没有删除；演示用户已清理；ERP 菜单授权已补 | 未删除非迁移模块的菜单子树（1,822 行，其中 1,804 行仍 `status=0`，只是被停用的根菜单挡住）；未清理 317 个非迁移字典类型（1,427 条字典数据，文档 12 §3.2 的字典清理没做） |
| 前端 | **未按文档 12 第 2 步清理** | `apps/web-antd/src/views`、`src/api` 仍保留 ai/bpm/crm/fms/hrm/im/iot/mall/member/mes/mp/oa/pay/pms/report/wms 共 16 个目录（2,296 个 view 文件 + 469 个 api 文件）；`src/router/routes` 仍有 15 个非迁移模块路由文件；`src/store/mall`、`layouts/basic.vue` 对 fms/im 仍有引用 | 未删未迁移模块的 `views/`、`api/`、路由模块、`store/mall` 及 `layouts/basic.vue` 中的 fms/im 引用；其他 4 个前端 app 也仍在 |
| 其他前端 app | **未清理** | `web-ele`、`web-antdv-next`、`web-naive`、`web-tdesign` 仍在仓库中 | 不影响 web-antd 运行，但保留会产生依赖与类型检查负担 |

**为什么现在还能正常用：** 后端只注册 system/infra/erp，菜单由后端下发，非核心根菜单已停用；前端未迁移页面只是“删了菜单入口后没人访问”，不是运行时错误。

**建议：** 本阶段只做文档 13 的“删除租户”；文档 12 的前端/字典清理另开阶段。原因：前端清理会牵动 15 个路由文件、`layouts/basic.vue` 的 fms/im 引用、`store/mall` 和 4 个其他 app，和租户删除混在一起会让回归面失控。若用户希望合并，本计划 §10 给出合并方式，但需要单独确认。

---

## 1. 本阶段目标与边界

### 1.1 目标

按文档 13 的“五步法”，把多租户从“配置关闭”改为“代码/菜单/数据表删除”：

1. 删除租户菜单与角色授权；
2. 删除 `system_tenant` / `system_tenant_package` 表与序列；
3. 删除后端租户 starter、system 租户模块及全部引用；
4. 删除前端 web-antd 租户页面、API、登录租户选择、租户切换组件引用；
5. 构建、启动、登录、菜单、ERP、前端全链路验证。

### 1.2 明确不做

- **不删除** `system_*` / `infra_*` 表上的 `tenant_id` 列（文档 13 推荐保留；26 列均为 `NOT NULL DEFAULT 0`，新插入不受影响）。
- **不删除**数据权限机制（D-003 保留；只注册 `AdminUserDO` / `DeptDO`，ERP 0 命中）。
- **不删除**前端共享包中的 `TenantDropdown`、`isTenantEnable`、`accessStore.tenantId/visitTenantId`：它们仍被 `web-naive` / `web-ele` / `web-antdv-next` 使用；删了会让全仓 `pnpm check:type` 失败。
- **不删除**官方 PG 种子 `backend/sql/postgresql/ruoyi-vue-pro.sql`（P-08）；清理只走新增 Flyway V8。
- **不删除**文档 12 的未迁移前端模块/字典（另开阶段）。
- **不改**已应用的 V1–V7；V8 只新增。

### 1.3 必须由用户确认的 5 件事

| # | 待确认 | 推荐 |
|---|---|---|
| A | 范围：只删租户，还是同时做文档 12 的前端/字典清理 | **只删租户** |
| B | 是否允许修改 `yudao-framework` / `yudao-module-system` / `yudao-module-infra` 核心代码（需要 D-012 取代原“不修改核心代码”约束） | **允许，逐条登记 `local-changes.md`** |
| C | V8 是否物理删除 3 行租户、2 行套餐、13 个菜单、36 条授权、2 张表、2 个序列 | **备份后物理删除** |
| D | 前端边界：web-antd-only，还是连共享包/其他 app 一起清 | **web-antd-only**（共享包保留） |
| E | 执行方式：按 B1→B2→B3 分批停下来复核，还是一次性完成 | **分批，B1/B2 后各停一次** |

---

## 2. 现状盘点（已实查）

### 2.1 后端

| 类别 | 数量 | 关键路径 |
|---|---:|---|
| 租户 starter 整目录 | **29 个跟踪文件**（备份含 `.flattened-pom.xml` 共 30；最初盘点记 71 为误计） | `backend/yudao-framework/yudao-spring-boot-starter-biz-tenant/` |
| system 租户模块 | **24 个文件** | `backend/yudao-module-system/.../api/tenant/`、`controller/{admin,app}/tenant/`、`convert/tenant/`、`dal/{dataobject,mysql}/tenant/`、`service/tenant/` |
| `TenantCommonApi` | 1 | `backend/yudao-framework/yudao-common/.../biz/system/tenant/TenantCommonApi.java` |
| `@TenantIgnore` 业务文件 | **30**（system 17 + infra 13） | 见附录 A.1 |
| `TenantBaseDO` 子类 | **7**（主构建）+ 3（`script/` 演示，不在 reactor） | 见附录 A.2 |
| framework 其他租户耦合 | 10 个改动 + 1 个保留 | 见附录 A.3 |
| infra 日志服务 | 2 | `ApiAccessLogServiceImpl`、`ApiErrorLogServiceImpl` |
| ERP 统计 Mapper XML | 2 | `ErpPurchaseStatisticsMapper.xml`、`ErpSaleStatisticsMapper.xml` |
| POM 引用 | 5 处需改 + starter 自身 | `yudao-framework/pom.xml`、`yudao-dependencies/pom.xml`、`yudao-spring-boot-starter-websocket/pom.xml`、`yudao-module-system/pom.xml`、`yudao-module-infra/pom.xml` |
| 配置 | 2 个 yaml | `application.yaml` 的 `yudao.tenant` 块、`application-local.yaml` 的覆盖块 |
| 测试 | 0 | `src/test` 无租户测试 |

**已发现的“文档 13 没列、但必须处理”的耦合：**

- `AdminUserServiceImpl`：2 处 `tenantService.handleTenantInfo(...)`，内层是“租户账户数配额”校验；
- `MenuServiceImpl` / `MenuService` / `MenuController`：`getMenuListByTenant(...)`，按租户套餐过滤菜单；
- `PermissionController`：`assignRoleMenu` 前按租户套餐过滤菜单；
- `OAuth2TokenServiceImpl`：创建 access token 时写 `tenantId`，刷新令牌时用 `TenantUtils.execute` 包住 `setUserInfo`；
- `AdminAuthQrcodeRedisDAO`：扫码登录 Redis key 追加租户后缀；
- `LoginUser` / `TokenAuthenticationFilter` / `SecurityFrameworkUtils.skipPermissionCheck()`：跨租户访问时跳过权限校验；
- `WebFrameworkUtils` / `YudaoSwaggerAutoConfiguration`：`tenant-id`、`visit-tenant-id` 请求头与 Swagger 参数；
- `WebSocketSessionManagerImpl` / `WebSocketFrameworkUtils` / `JsonWebSocketMessageHandler`：按租户过滤 WebSocket 会话；
- `OAuth2AccessTokenCheckRespDTO` / `OAuth2OpenCheckTokenRespVO`：响应里的 `tenantId`；
- ERP 统计 XML 里直接引用 `TenantContextHolder` 的 OGNL 条件（类是 `@class` 全名，删类后如果不清 XML，运行到统计接口会 `ClassNotFoundException`）。

### 2.2 数据库（主库只读查询）

| 项 | 读数 |
|---|---:|
| 租户菜单 | **13 行**：`129,130,131,132,133,134,181,182,183,184,185,186,920` |
| 租户菜单的角色授权 | **36 行**：role 2 / 109 / 111 各 12 行；`920` 无授权 |
| `system_tenant` | 3 行（1 芋道源码 / 121 小租户 / 122 测试租户） |
| `system_tenant_package` | 2 行（111 普通套餐 / 113 测试套餐） |
| 租户序列 | `system_tenant_seq`、`system_tenant_package_seq` |
| 外键 | **0**（两张租户表没有任何 FK 引用，也无 FK 指向它们） |
| 序列归属 | 两个序列都没有 `OWNED BY`，`id` 列也没有默认值 |
| 带 `tenant_id` 的表 | **26 张**：21 张 system/infra + 5 张 demo；全部 `NOT NULL DEFAULT 0` |
| 租户字典 | 0（`system_dict_type` / `system_dict_data` 无租户项） |
| 错误码表 | 本库不存在 `system_error_code` / `infra_error_code` |
| 当前 Flyway | baseline 0 + V1–V7，全部 success；V8 为下一个 |

> **关键差异：** 文档 13 的示例菜单 ID 是 MySQL/Kiro 的 `1224`、`1138-1143`、`1225-1229`、`5010`；本库 PostgreSQL 实际是 `181`、`129-134`、`182-186`、`920`。**绝不能照抄文档 ID。**

### 2.3 前端 web-antd

| 类别 | 数量 | 文件 |
|---|---:|---|
| 整文件删除 | **8** | 6 个租户页面 + 2 个租户 API，见 §5.4 |
| 改写 | **14** | `api/core/auth.ts`、`api/request.ts`、`store/auth.ts`、`layouts/basic.vue`、`preferences.ts`、6 个登录页、2 个 `page.json`、`.env` |
| 共享包 | **保留** | `TenantDropdown`（4 个其他 app 在用）、`isTenantEnable`、`accessStore.tenantId/visitTenantId`、`authentication.tenant` 文案 |
| 可选共享清理 | 3 | `packages/locales/src/langs/{en-US,zh-CN,zh-TW}/preferences.json` 的 `tenantMode` 块（只有 web-antd 使用） |
| 可选一行清理 | 1 | `src/api/report/ureport/index.ts` 的 `isVisitTenant: false`（未迁移 report 模块，留着会发一个无意义请求头） |

> 当前 `frontend/apps/web-antd/.env:14` 是 `VITE_APP_TENANT_ENABLE=false`（工作区未提交改动，HEAD 里是 `true`）。也就是说 web-antd 运行时租户分支已经全关，删除是**行为等价**的；但 `.env` 一旦被还原，旧代码会重新启用，所以必须把代码一起删掉，而不是只依赖这个开关。

---

## 3. 删除原则与文档 13 的适配

### 3.1 拆壳保芯

| 位置 | 当前行为（tenant.enable=false） | 删除方式 |
|---|---|---|
| `ApiAccessLogServiceImpl` / `ApiErrorLogServiceImpl` | `TenantContextHolder.getTenantId()==null` → 走 `executeIgnore` 插入；两个分支都是 `insert` | 直接 `mapper.insert(...)`，保留 try/catch |
| `OAuth2TokenServiceImpl.convertToAccessToken` | `TenantUtils.execute(refreshTokenDO.getTenantId(), () -> setUserInfo(...))`；租户关闭时上下文设置不影响查询 | 拆掉 `TenantUtils.execute`，直接 `setUserInfo(buildUserInfo(...))` |
| `JsonWebSocketMessageHandler` | `TenantUtils.execute(tenantId, () -> listener.onMessage(...))` | 直接 `listener.onMessage(session, messageObj)` |
| `WebSocketSessionManagerImpl` | `contextTenantId==null` → 不做租户过滤 | 删除租户过滤块，保留其余会话收集逻辑 |
| `PermissionController.assignRoleMenu` | `handleTenantMenu` 在 tenant 关闭时立即 return，等于不过滤 | 删除这一行；保留 `permissionService.assignRoleMenu(...)` |
| `MenuServiceImpl.getMenuListByTenant` | 先 `getMenuList(reqVO)`，`handleTenantMenu` 立即 return | 删除该方法；调用方改用已有的 `getMenuList(reqVO)`（`MenuServiceImpl:186`） |
| `AdminAuthQrcodeRedisDAO.formatKey` | tenant 为 null → 普通 key | 直接返回 `String.format(AUTH_QRCODE, qrcodeId)` |
| `DemoJob` | `@TenantJob` 让任务按租户逐个执行；租户关闭时只跑一次，打印 null | 删注解、删 import、删打印行，方法体保留 |

### 3.2 必须“连芯一起删”的例外

`AdminUserServiceImpl` 的 2 处 `handleTenantInfo` 不能“拆壳保芯”：

```java
tenantService.handleTenantInfo(tenant -> {
    long count = userMapper.selectCount();
    if (count >= tenant.getAccountCount()) {
        throw exception(USER_COUNT_MAX, tenant.getAccountCount());
    }
});
```

内层逻辑依赖 `tenant.getAccountCount()`，没有租户就没有配额上限；而且 tenant 关闭时 `handleTenantInfo` 本来就是直接 return，配额校验从未执行。**正确做法是整块删除**（连同 `TenantService` 注入、`USER_COUNT_MAX` 常量），保持现有行为不变。这一点要在报告里明确写出，不能机械套用文档的“拆壳保芯”。

### 3.3 注解与 DO

- `@TenantIgnore`：**只删注解和 import，保留方法/DO**。它只是告诉租户拦截器“这条 SQL 不加 tenant_id 条件”；类删了之后注解没有意义，但业务方法必须留。
- `TenantBaseDO`：7 个主构建 DO 改为 `extends BaseDO`（补 `BaseDO` import，删 `TenantBaseDO` import）。DB 的 `tenant_id` 列保留，`BaseDO` 不映射它；MyBatis-Plus 插入时不会写该列，DB 默认 0 生效。
- `script/` 下 3 个演示 DO 不在 reactor，但为了避免留下坏 import，建议一并改为 `BaseDO`。

### 3.4 与文档 13 的顺序差异

文档顺序是「① 菜单 → ② 数据库 → ③ 后端 → ④ 前端 → ⑤ 验证」。本项目用 Flyway，实际执行顺序调整为：

1. **B1 后端代码**（改完先不启动）；
2. **B2 新增 V8 + 用新 jar 启动**：Flyway 在启动时原子执行「删菜单/授权 + 删表/序列」，同时新代码生效；
3. **B3 前端**；
4. **B4 验证**。

这样避免「菜单已删、旧代码还在跑」或「页面已删、菜单还指向它」的中间态。对外表现为一次切换。若用户坚持严格按文档顺序，可先在 scratch 库用 V8 做冷启动验证，再在主库启动新 jar；但不要手工在主库执行 V8 后再让 Flyway 重复记录。

---

## 4. 执行批次

### B0 基线与备份（只读 + 备份，不改代码）

1. 停止后端进程（避免备份期间写入）。
2. 记录基线：
   - `git -C backend rev-parse HEAD`、`git -C backend status --porcelain=v1`；
   - `git -C frontend rev-parse HEAD`、`git -C frontend status --porcelain=v1`；
   - 当前 jar 的 SHA256；
   - `flyway_schema_history` 的 version/description/success；
   - 租户菜单/表/授权的计数（本计划 §2.2 的 SQL）。
3. 数据库备份：
   ```bash
   mkdir -p .local/tenant-delete-backup-20261117
   docker exec postgresql pg_dump -U postgres -Fc -d my-workbench > .local/tenant-delete-backup-20261117/my-workbench.dump
   sha256sum .local/tenant-delete-backup-20261117/my-workbench.dump
   ```
4. 代码备份（只备份将被删除/改写的文件，避免整仓 tar）：
   - `backend/yudao-framework/yudao-spring-boot-starter-biz-tenant/`
   - `backend/yudao-module-system/.../{api,controller,convert,dal,service}/tenant/`
   - 前端 8 个删除文件 + 14 个改写文件；
   - 打成 `.local/tenant-delete-backup-20261117/backend-source.tar.gz` 与 `frontend-source.tar.gz`，记录 SHA256。
5. 记录 Redis 现状（可选）：`redis-cli DBSIZE`；本阶段验证前会清空本地 Redis，避免旧权限/令牌缓存。

**通过标准：** dump 文件存在且非空；`pg_restore --list` 能列出表；两个仓库的 HEAD/status 已记录。

### B1 后端代码（先改代码，不启动）

#### B1.1 删除整块

- 删除 `backend/yudao-framework/yudao-spring-boot-starter-biz-tenant/` 整目录（基线 29 个跟踪文件）。
- 删除 `backend/yudao-module-system/.../api/tenant/TenantApiImpl.java`。
- 删除 system 租户模块 23 个文件（连同上面的 `TenantApiImpl` 共 24 个，清单见附录 A.4）。
- 删除 `backend/yudao-framework/yudao-common/.../biz/system/tenant/TenantCommonApi.java`。

#### B1.2 POM

| 文件 | 改动 |
|---|---|
| `backend/yudao-framework/pom.xml` | 删除 `<module>yudao-spring-boot-starter-biz-tenant</module>` |
| `backend/yudao-dependencies/pom.xml` | 删除 starter 的 `dependencyManagement` 条目 |
| `backend/yudao-framework/yudao-spring-boot-starter-websocket/pom.xml` | 删除 `provided` 的 starter-biz-tenant 依赖块 |
| `backend/yudao-module-system/pom.xml` | 删除 starter-biz-tenant 依赖 |
| `backend/yudao-module-infra/pom.xml` | 删除 starter-biz-tenant 依赖 |

#### B1.3 framework 安全 / Web / Swagger / WebSocket / DTO

| 文件 | 改动 |
|---|---|
| `yudao-spring-boot-starter-security/.../LoginUser.java` | 删除 `tenantId`、`visitTenantId` 两个字段及注释 |
| `.../TokenAuthenticationFilter.java` | 删除两处 `.setTenantId(...)`；保留 `WebFrameworkUtils.getLoginUserType(request)` |
| `.../SecurityFrameworkUtils.java` | 删除 `skipPermissionCheck()` 方法；`ObjUtil` 若无其他用途则删 import |
| `yudao-spring-boot-starter-biz-data-permission/.../DataPermissionRuleHandler.java` | 删除 `skipPermissionCheck()` 早退块与 import |
| `yudao-module-system/.../DeptServiceImpl.java` | 删除 `skipPermissionCheck()` 早退块与 import；保留后面的 `DataPermissionContextHolder` 判断 |
| `yudao-spring-boot-starter-security/.../SecurityFrameworkServiceImpl.java` | 删除 3 处 `skipPermissionCheck()` 早退块与 import |
| `yudao-spring-boot-starter-web/.../WebFrameworkUtils.java` | 删除 `HEADER_TENANT_ID`、`HEADER_VISIT_TENANT_ID`、`getTenantId`、`getVisitTenantId`；`NumberUtil` 仍被 `getTerminal` 使用，保留 |
| `yudao-spring-boot-starter-web/.../YudaoSwaggerAutoConfiguration.java` | 删除 `HEADER_TENANT_ID` static import、`.addParametersItem(buildTenantHeaderParameter())`、`buildTenantHeaderParameter()` 方法；`IntegerSchema` 若无其他用途则删 import |
| `yudao-spring-boot-starter-websocket/.../WebSocketFrameworkUtils.java` | 删除 `getTenantId(WebSocketSession)` |
| `.../WebSocketSessionManagerImpl.java` | 删除 `TenantContextHolder` 过滤块与 import |
| `.../JsonWebSocketMessageHandler.java` | 删除 `TenantUtils.execute(...)` 包装与 import，直接调用 listener |
| `yudao-common/.../OAuth2AccessTokenCheckRespDTO.java` | 删除 `tenantId` 字段 |
| `yudao-module-system/.../OAuth2OpenCheckTokenRespVO.java` | 删除 `tenantId` 字段及 `@JsonProperty("tenant_id")` |

> `YudaoOperateLogConfiguration` 的 `@EnableLogRecord(tenant = "")` 是 operatelog 库自己的参数，和本租户框架无关，**保留**。

#### B1.4 system 业务代码

| 文件 | 改动 |
|---|---|
| `AdminUserServiceImpl.java` | 删除 `TenantService` 注入/import；删除 `createUser`、`registerUser` 两处 `handleTenantInfo` 整块 |
| `MenuController.java` | `getMenuListByTenant(reqVO)` → `getMenuList(reqVO)`；`getSimpleMenuList()` 同样改用 `getMenuList(...)`；更新两处 `@Operation` 里“多租户场景”描述 |
| `MenuService.java` | 删除 `getMenuListByTenant(MenuListReqVO)` 声明与 Javadoc |
| `MenuServiceImpl.java` | 删除 `getMenuListByTenant` 方法、`TenantService` 注入/import |
| `PermissionController.java` | 删除 `TenantService` 注入/import、`handleTenantMenu` 那一行；`CollUtil` 只此一处使用则删 import |
| `OAuth2TokenServiceImpl.java` | 删除 186–192 行租户赋值块；`convertToAccessToken` 去掉 `TenantUtils.execute` 包装，直接 `setUserInfo(buildUserInfo(...))`；删两个 import |
| `AdminAuthQrcodeRedisDAO.java` | `formatKey` 直接返回普通 key；删 `TenantContextHolder` import 和租户注释 |
| `DemoJob.java` | 删除 `@TenantJob`、两个 import、`System.out.println("当前租户...")` |
| `ErrorCodeConstants.java` | 删除 `TENANT_*`（6 个）、`TENANT_PACKAGE_*`（4 个）、`USER_COUNT_MAX`（1 个，仅上述配额块使用） |
| 7 个 DO | `extends TenantBaseDO` → `extends BaseDO`，替换 import，见附录 A.2 |
| 30 个 `@TenantIgnore` 文件 | 删除注解与 import，见附录 A.1 |

#### B1.5 infra 业务代码

| 文件 | 改动 |
|---|---|
| `ApiAccessLogServiceImpl.java` | 直接 `apiAccessLogMapper.insert(apiAccessLog)`；删 `TenantContextHolder`/`TenantUtils` import 与 if/else |
| `ApiErrorLogServiceImpl.java` | 在原有 `try` 内直接 `apiErrorLogMapper.insert(apiErrorLog)`；删两个 import 与 if/else；保留 catch 兜底 |
| 13 个 `@TenantIgnore` 文件 | 删除注解与 import，见附录 A.1 |

#### B1.6 ERP 统计 Mapper

`ErpPurchaseStatisticsMapper.xml`、`ErpSaleStatisticsMapper.xml` 各删除 2 个 `<if>` 块（共 4 处）：

```xml
<if test="@cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder@getTenantId() != null">
    AND tenant_id = ${@cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder@getTenantId()}
</if>
```

保留 `deleted = 0`、`status = 20` 等业务条件。ERP 表本来就没有 `tenant_id`，租户关闭时这些 `<if>` 从未生效；删除是行为等价，但不删会在 V8/代码删除后运行统计接口时因类不存在报错。

#### B1.7 配置

- `backend/yudao-server/src/main/resources/application.yaml`：删除 `yudao.tenant` 整块（`enable`、`ignore-urls`、`ignore-visit-urls`、`ignore-tables`、`ignore-caches`）。
- `backend/yudao-server/src/main/resources/application-local.yaml`：删除 `yudao.tenant.enable: false` 覆盖块及 D-003 注释。

#### B1.8 构建检查点

```bash
cd backend
mvn -Dmaven.compiler.release=17 -Dmaven.test.skip=true clean package
```

**预期：** `BUILD SUCCESS`。若失败，按下面顺序排查：

| 编译错误 | 漏改位置 |
|---|---|
| `package cn.iocoder.yudao.framework.tenant... does not exist` | 还有 `@TenantIgnore` / `TenantUtils` / `TenantContextHolder` / `TenantBaseDO` import |
| `cannot find symbol: class TenantBaseDO` | 7 个 DO 或 3 个 script DO 没换父类 |
| `cannot find symbol: getTenantId/setTenantId` | `LoginUser`、OAuth2 DO、`WebFrameworkUtils` 残留调用 |
| `cannot find symbol: TenantService` | `AdminUserServiceImpl` / `MenuServiceImpl` / `PermissionController` 残留注入 |
| `cannot find symbol: getMenuListByTenant` | `MenuController` / `MenuService` 残留调用 |
| `cannot find symbol: USER_COUNT_MAX` | 常量删了但配额块没删干净 |

**B1 完成标准：** 构建通过；后端尚未启动；主库仍是 V7 + 租户数据未动。

**B1 执行结果（2026-11-17 16:51）：**

- `mvn -Dmaven.compiler.release=17 -Dmaven.test.skip=true clean package` → `BUILD SUCCESS`（20 个模块，21.1s）。
- 新 jar：`yudao-server/target/yudao-server.jar`，167,211,173 bytes，SHA256 `02fa42600e66dfc4531d897460c2d81f6f9c01093feb440df4fe00c3b6f0b6c9`。
- `jar tf` 中 `tenant` 匹配数 **0**；`BOOT-INF/lib` 无 `starter-biz-tenant`；构建产物两份 YAML 无 `tenant` 配置。
- 全仓（排除 `target/`）已无 `cn.iocoder.yudao.framework.tenant`、`TenantBaseDO`、`TenantContextHolder`、`TenantUtils`、`@TenantIgnore`、`@TenantJob`、`TenantService`、`TenantCommonApi`、`skipPermissionCheck`、`getMenuListByTenant` 引用。
- 后端工作区：130 个文件变化（54 删除 / 76 修改，其中根 `pom.xml`、`yudao-server/pom.xml`、两份 YAML 的底稿在 B0 前已有改动）；新增未跟踪目录仍为 `sql/local/`、`yudao-module-erp/`、`yudao-server/src/main/resources/db/`。
- 残留但**有意保留**：`CodegenBuilder.TENANT_ID_FIELD` 与 `codegen/sql/h2.vm` 的 `tenant_id` 分支（生成器继续跳过/声明该列，DB 列保留）；`.http` 示例中的 `tenant-id` 请求头（仅示例，不影响运行）。
- 后端未启动；数据库仍为 Flyway V7，租户表/菜单未动。

### B2 数据库 V8（新增迁移 + 启动应用）

#### B2.1 新增 `V8__delete_tenant_feature.sql`

文件：`backend/yudao-server/src/main/resources/db/migration/V8__delete_tenant_feature.sql`

建议用递归 CTE 锚定 `181` 子树 + `system:tenant%` 权限，避免硬编码 13 个 ID：

```sql
-- 删除多租户功能：菜单、角色授权、租户/套餐表与序列。
-- 保留 system_*/infra_* 的 tenant_id 列（NOT NULL DEFAULT 0），仅停止使用。
-- 幂等：重复执行不会报错；已应用的 V1–V7 不做修改。

-- 1. 删除租户菜单的角色授权
WITH RECURSIVE tenant_menu AS (
    SELECT id
    FROM system_menu
    WHERE (parent_id = 1 AND path = 'tenant')
       OR permission LIKE 'system:tenant%'
       OR component LIKE 'system/tenant%'
    UNION
    SELECT m.id
    FROM system_menu m
    JOIN tenant_menu t ON m.parent_id = t.id
)
DELETE FROM system_role_menu
WHERE menu_id IN (SELECT id FROM tenant_menu);

-- 2. 删除租户菜单
WITH RECURSIVE tenant_menu AS (
    SELECT id
    FROM system_menu
    WHERE (parent_id = 1 AND path = 'tenant')
       OR permission LIKE 'system:tenant%'
       OR component LIKE 'system/tenant%'
    UNION
    SELECT m.id
    FROM system_menu m
    JOIN tenant_menu t ON m.parent_id = t.id
)
DELETE FROM system_menu
WHERE id IN (SELECT id FROM tenant_menu);

-- 3. 删除租户/套餐表（无外键；先删子表 system_tenant）
DROP TABLE IF EXISTS system_tenant;
DROP TABLE IF EXISTS system_tenant_package;

-- 4. 删除租户序列（序列无 OWNED BY，放在表删除之后最安全）
DROP SEQUENCE IF EXISTS system_tenant_seq;
DROP SEQUENCE IF EXISTS system_tenant_package_seq;
```

**说明：**

- 当前库里 `181` 的子树正好 13 行；CTE 还会兜住 `system:tenant:visit`（920）等权限项。执行后应删 13 行菜单、36 行授权。
- `system_tenant_package.menu_ids` 里引用了 12 个租户菜单 ID，但表本身要删，无需单独清理数组。
- 不删 `system_role` 2/109/111；角色本身可能还被其他菜单使用。是否清理空角色另议（本阶段不做）。
- 不删 `system_menu_seq`，因为删的是低 ID 行，序列当前值不受影响。

#### B2.2 执行方式

1. 确认 B1 构建出的新 jar 已包含 V8；
2. 停掉旧后端；
3. 用新 jar 启动（`local` profile）；
4. Flyway 自动执行 V8；
5. 检查 `flyway_schema_history` 版本 8、`success=t`；
6. 重启一次，确认 `Schema "public" is up to date`（幂等）。

#### B2.3 执行前/后 SQL 核对

执行前（只读）：

```sql
-- 应为 13
WITH RECURSIVE tenant_menu AS (
    SELECT id FROM system_menu
    WHERE (parent_id = 1 AND path = 'tenant')
       OR permission LIKE 'system:tenant%'
       OR component LIKE 'system/tenant%'
    UNION
    SELECT m.id FROM system_menu m JOIN tenant_menu t ON m.parent_id = t.id
)
SELECT count(*) FROM tenant_menu;

-- 应为 36
SELECT count(*) FROM system_role_menu
WHERE menu_id IN (129,130,131,132,133,134,181,182,183,184,185,186,920);

-- 应为 3 / 2
SELECT count(*) FROM system_tenant;
SELECT count(*) FROM system_tenant_package;
```

执行后：

```sql
-- 应为 0
SELECT count(*) FROM system_role_menu
WHERE menu_id IN (129,130,131,132,133,134,181,182,183,184,185,186,920);

-- 应为 0
SELECT count(*) FROM system_menu
WHERE id IN (129,130,131,132,133,134,181,182,183,184,185,186,920);

-- 应为 0 行（表不存在）
SELECT table_name FROM information_schema.tables
WHERE table_schema='public' AND table_name LIKE 'system_tenant%';

-- 应为 26（tenant_id 列保留）
SELECT count(*) FROM information_schema.columns
WHERE table_schema='public' AND column_name='tenant_id';
```

**B2 完成标准：** Flyway V8 success；13/36/3/2 全部清零；26 个 `tenant_id` 列仍在；应用启动无租户 Bean/Filter 报错。

**B2 执行结果（2026-11-17 17:07）：**

- V8 文件：`backend/yudao-server/src/main/resources/db/migration/V8__delete_tenant_feature.sql`，118 行，SHA256 `9a3a506f69a816a51fdbbee37a261100dfd138183f5f5e4b0cc9018e282da084`。
- 执行前增量备份：`.local/tenant-delete-backup-20261117/pre-v8.dump`（602,529 bytes，SHA256 `d7e30b2c…2e6e`），已补进 `SHA256SUMS`；`pre-v8-state.txt` 记录 V7 + 13/36/3/2/26 基线。
- 干跑（`BEGIN; V8; ROLLBACK;`）：`DO` → `DELETE 36` → `DELETE 13` → 4 个 DROP 全部成功；回滚后计数与 Flyway 版本均未变。
- 重新构建：`BUILD SUCCESS`（19.1s），jar 167,212,864 bytes，SHA256 `3698aca93dee37875efe6fae5bcf9ed048ffc0cea62c0c08a54be88b0f16bdb5`；`jar tf` 确认含 `BOOT-INF/classes/db/migration/V8__delete_tenant_feature.sql`。
- Redis 当前仅 4 个 `erp:seq_no:*` 单号缓存，无权限/令牌/租户缓存，故未执行 `FLUSHDB`。
- 第一次启动（`http://127.0.0.1:48080`，local profile）：`Migrating schema "public" to version "8 - delete tenant feature"` → `Successfully applied 1 migration ... now at version v8` → `Started YudaoServerApplication in 11.697 seconds`。
- 重启一次：`Schema "public" is up to date. No migration necessary.` → 启动 11.412s，幂等成立。
- 数据库后置读数：Flyway V0–V8 全部 `success=t`；`system_menu` 2166 → **2153**；`system_role_menu` 1839 → **1803**；13 个租户菜单与 36 条授权均为 **0**；`system_tenant` / `system_tenant_package` / 两个序列 `to_regclass` 全部为空；`tenant_id` 列仍为 **26**。
- API 抽查：登录 `code=0`；`get-permission-info` `code=0`，84 个菜单中无 tenant/租户项，权限列表无 tenant；`/admin-api/system/tenant/simple-list` 返回 `{"code":404,"msg":"请求地址不存在..."}`。
- 日志仅有两处 WARN，均为上述故意探测 404 的 `NoResourceFoundException`，无租户 Bean/Filter 或迁移异常。
- D-012 已写入 `docs/decision-log.md`；回滚路径已改为实际备份文件（`pre-v8.dump`、`backend-source.tar.gz`、`frontend-source.tar.gz`）。
- 应用当前保持运行（PID 见 `/tmp/phase6/b2-start2.pid`），供 B3/B4 验证；B3 未开始。
- **独立只读复核（3 路）PASS**：V8 checksum `-2013467510`，9 条历史 0 失败/0 重复；对象级 diff 为 94→92 张表、81→79 个序列，恰好只少 2 张租户表 + 2 个租户序列；角色 109/111 授权 292/257 → 280/245（各 -12），0 用户绑定；48 条菜单孤儿授权 + 1 条角色孤儿授权迁移前后完全一致，V8 未新增孤儿；菜单树 0 行缺父；登录后 4 个根菜单 / 84 个菜单 / 247 权限，tenant 命中 0；6 条已删租户路由均返回 body `code=404`；运行中 jar 的 inode/SHA256 与磁盘一致，262 个嵌套依赖中无租户 starter。
- **复核给 B4 的注意项**：`docs/runbook-local.md` 仍写 menu=2162、Flyway 0–2、`yudao.tenant.enable=false`，需在 B4 更新；本机计数含 3 条软删 E2E 菜单与 7 条 role-302 授权，干净基线应为 2163→2150 菜单、1832→1796 授权（V8 的 13/36 锚点不变）；官方种子重导入且保留 `flyway_schema_history` 时不会自动重跑 V8，runbook 需加警告；`RoleCodeEnum.TENANT_ADMIN` 与 `AdminUserServiceImpl:305` 的保护检查是随角色 109/111 有意保留；`tenant_id` 列保留但历史值未清零（如 `system_role_menu` 1795/1803、`system_dept` 16/20），D-012 已说明仅停止使用。

### B3 前端 web-antd

#### B3.1 整文件删除（8 个）

```
frontend/apps/web-antd/src/api/system/tenant/index.ts
frontend/apps/web-antd/src/api/system/tenant-package/index.ts
frontend/apps/web-antd/src/views/system/tenant/index.vue
frontend/apps/web-antd/src/views/system/tenant/data.ts
frontend/apps/web-antd/src/views/system/tenant/modules/form.vue
frontend/apps/web-antd/src/views/system/tenantPackage/index.vue
frontend/apps/web-antd/src/views/system/tenantPackage/data.ts
frontend/apps/web-antd/src/views/system/tenantPackage/modules/form.vue
```

#### B3.2 改写（14 个）

| 文件 | 改动 |
|---|---|
| `src/api/core/auth.ts` | 删除 `TenantResult`、`getTenantSimpleList`、`getTenantByWebsite`；删除 `getAuthPermissionInfoApi` 的 `isVisitTenant:false`；`createQrcode` / `pollQrcode` 只保留 `isToken:false` |
| `src/api/request.ts` | 删除 `isTenantEnable` import、`tenantEnable`、`isVisitTenant` 逻辑、两个拦截器里的 `tenant-id` / `visit-tenant-id`；保留 `isToken`、`Authorization`、`Accept-Language` |
| `src/store/auth.ts` | 删除 `isTenantEnable`、`isPositiveId`、`parseId` import；删除 `authLogin` 开头 46–54 行租户校验；保留 `refreshDicts()`（登录后刷新字典） |
| `src/layouts/basic.vue` | 删除 `SystemTenantApi`、`isTenantEnable`、`refreshDicts`、`TenantDropdown`、`getSimpleTenantList` import；删除 `tenants`/`tenantEnable`/`handleGetTenantList`/`handleTenantChange` 与模板 327–334 行；`useTabs` 若只用于租户切换则删；`message` 若只用于切换提示则删 |
| `src/preferences.ts` | 删除 `tenantMode` 类型字段与表单 schema 项 |
| `src/views/_core/authentication/login.vue` | 删除租户下拉、`fetchTenantList`、第三方登录前租户校验、提交前租户校验、`getTenant*` import |
| `.../code-login.vue` | 同上；保留短信验证码逻辑 |
| `.../qrcode-login.vue` | 删除 `isTenantEnable`/`isPositiveId` 与两处租户前置校验、`resetAllStores` 后的 tenantId 恢复；保留扫码轮询 |
| `.../social-login.vue` | 删除租户下拉、`fetchTenantList` 及 `await fetchTenantList()` |
| `.../forget-password.vue` | 删除租户下拉、`fetchTenantList`、提交前租户校验 |
| `.../register.vue` | 删除租户下拉、`fetchTenantList`、提交前租户校验 |
| `src/locales/langs/zh-CN/page.json` | 删除 `"tenant"` 块 |
| `src/locales/langs/en-US/page.json` | 删除 `"tenant"` 块 |
| `frontend/apps/web-antd/.env` | 删除 `VITE_APP_TENANT_ENABLE=false`（第 14 行） |

#### B3.3 可选清理

- 3 个共享 `packages/locales/src/langs/{en-US,zh-CN,zh-TW}/preferences.json` 的 `tenantMode` 块：只有 web-antd 使用，删掉可减少残留；不影响其他 app。
- `src/api/report/ureport/index.ts` 的 `isVisitTenant: false`：未迁移 report 模块，建议删掉这一行和注释，避免请求头残留。

#### B3.4 前端构建检查点

```bash
cd frontend
pnpm -F @vben/web-antd typecheck
pnpm build:antd
```

**预期：** 两条命令退出码 0。若失败：

| 错误 | 原因 |
|---|---|
| `Cannot find module '#/api/system/tenant'` | `basic.vue` 或租户页面残留 import |
| `Cannot find module '#/views/system/tenant/...'` | 路由/页面残留引用 |
| `Property 'tenantId' does not exist` | 共享 store 类型被误删（本计划不删共享包，正常不会出现） |
| `isTenantEnable is declared but never used` | 只删了调用，没删 import |
| `tenantMode` 类型错误 | `preferences.ts` 与共享 locale/类型不一致 |

**B3 完成标准：** typecheck/build 通过；web-antd 源码（排除未迁移模块）无 `tenant` 引用；登录页无租户下拉；布局无租户切换。

**B3 执行结果（2026-11-17 17:22）：**
- 8 个文件已删除：`src/api/system/{tenant,tenant-package}/index.ts`、`src/views/system/tenant/{index.vue,data.ts,modules/form.vue}`、`src/views/system/tenantPackage/{index.vue,data.ts,modules/form.vue}`。
- 18 个文件已改写：计划内 14 个（`.env`、`api/core/auth.ts`、`api/request.ts`、`store/auth.ts`、`layouts/basic.vue`、`preferences.ts`、6 个认证页、2 个 `page.json`）；可选清理 3 个共享 `packages/locales/src/langs/{en-US,zh-CN,zh-TW}/preferences.json` 的 `tenantMode` 块；另删 `src/api/report/ureport/index.ts` 的 `isVisitTenant` 残留头（14+3+1=18）。
- `pnpm -F @vben/web-antd typecheck` 退出码 0；`pnpm build:antd` 11/11 任务成功，`✓ built in 14.66s`，`dist.zip` 10,867,193 bytes，SHA256 `36f2b59530e03b8191e96400579c2dcd362536f34bd162aed17a32ab1c9fae6c`。
- 对 15 个改动源文件（18 个改动中除 3 个共享语言包 JSON）跑 `oxlint`：无输出（无未使用 import/变量告警）；5 个改写的 locale JSON 均可解析。
- `dist/` 全量 grep：`system/tenant`、`tenant-package`、`getTenantSimpleList`、`getTenantByWebsite`、`visit-tenant-id` 均 **0 命中**；登录表单 schema 已无 `tenantId` 字段，布局模板已无 `TenantDropdown`。
- 允许保留的残留（均在未迁移业务模块/共享包）：`views/iot/.../database-config-form.vue` 的示例 DDL 字符串；`views/bpm/.../flowableDescriptor.json` 等 3 个 vendored 设计器描述符的 `*TenantId` 字段；`views/report/ureport/data.ts` 读取 `accessStore.tenantId`（有 truthiness 判断，空值不加参数）；`views/mall/promotion/diy/.../decorate/index.vue` 的预览 URL **无条件**拼 `&tenantId=${accessStore.tenantId}`（干净会话为 `tenantId=null`；该键在 persist 列表中，升级会话可能恢复旧值）；共享 `packages/locales/.../authentication.json` 的 `tenantTip` 键（web-antd 已无引用，保留供其他 app）；共享 `@vben/stores` 的 `tenantId`/`visitTenantId` 状态按计划未删。
- **独立只读复核（3 路）PASS**：残留引用、认证流程等价性、HTTP 客户端/布局/偏好/语言包三个维度，0 条确认缺陷（3 个 reviewer 均返回空 findings；242 次工具调用）。
- B3 已按治理停在确认点；B4（运行时验证 + `docs/phase6-report.md`、`local-changes.md`、`plan.md` 例外指针、`upstream.md`、`runbook-local.md`）尚未开始。

### B4 文档与收尾

- 新增 `docs/phase6-report.md`：记录 B0–B4 的命令、读数、失败与修复、残留、独立评审结论。
- `docs/decision-log.md` 新增 **D-012**（见 §9）。
- `docs/local-changes.md` 追加本阶段核心代码改动行（见 §9）。
- `docs/plan.md` 的“不修改核心代码”约束补一条例外指针；`docs/upstream.md` 记录本地删除租户的升级注意。
- 更新 `MEMORY.md`（如用户要求长期记住本阶段的删除边界）。

**B4 执行结果（2026-11-17 17:46）：**

- 新增 `docs/phase6-report.md`（范围/B0–B4 读数/失败修复/残留/回滚/独立评审）；`docs/local-changes.md` 追加「阶段六」10 行核心代码改动 + 2 行前端配置改动；`docs/plan.md` 硬约束补 D-012 例外指针与 §2.8 状态；`docs/upstream.md` 追加删除租户后的升级注意；`docs/runbook-local.md` 更新为阶段六版（Flyway V0–V8、全新库 menu=2150 / role_menu=1796、租户删除说明与种子重导入警告）。
- 浏览器冒烟（Playwright + 本机 `chromium_headless_shell-1228`）：
  - 登录页 `/auth/login`：无「租户」文本，`.ant-select` 数量 0，仅用户名/密码输入框，console/page error 0。
  - `admin/admin123` 登录成功 → `/dashboard/workspace`；页面与 header 无「租户」；`auth/login`、`dict-data/simple-list`、`auth/get-permission-info`、`notify-message/get-unread-count` 的 `tenant-id` / `visit-tenant-id` 请求头均为 null。
  - 扫码登录 `/auth/qrcode-login`：`create-qrcode` `code=0`，二维码渲染，页面无「租户」，console/page error 0。
  - 截图：`/tmp/b4-login.png`、`/tmp/b4-dashboard.png`、`/tmp/b4-qr-login.png`。
- 后端登录接口复测 HTTP 200 / `code=0`。
- `MEMORY.md` 未改（用户未要求长期记住本阶段删除边界）。

---

## 5. 行为等价与行为变化

### 5.1 行为等价（租户已关闭）

- 日志插入、二维码 Redis key、菜单/权限过滤、配额校验、WebSocket 会话过滤：当前 `tenant.enable=false`，这些租户分支本来就不生效；删除不改变结果。
- ERP 统计 XML 的租户条件：ERP 表没有 `tenant_id`，条件本来不生效。
- `TenantBaseDO` → `BaseDO`：`tenant_id` 列有默认 0，插入不受影响；查询本来也不按租户过滤。
- `OAuth2TokenServiceImpl` 的 `TenantUtils.execute`：租户关闭时只是设置上下文，不改变 `buildUserInfo` 结果。

### 5.2 确实发生的变化

| 变化 | 影响 | 处理 |
|---|---|---|
| `/system/tenant/*`、`/system/tenant-package/*` 接口消失 | 前端租户页面删除后无人调用；外部无消费者 | 不需要兼容 |
| 菜单 181 子树消失 | 系统管理下不再有“租户管理/租户套餐” | 预期 |
| `system_tenant*` 表消失 | 租户/套餐数据删除（备份保留） | 预期 |
| OAuth2 校验响应不再有 `tenant_id` | `/oauth2/check-token` 的响应字段变化 | 本地无外部 OAuth2 客户端；报告注明 |
| Swagger 不再显示 `tenant-id` 请求头 | 文档页变化 | 预期 |
| `LoginUser` 不再有 `tenantId/visitTenantId` | Redis 里旧 token JSON 可能含这两个字段 | 验证前清空本地 Redis；Spring Boot Jackson 默认忽略未知字段，但清理更稳妥 |
| 前端不再发送 `tenant-id` / `visit-tenant-id` | 后端已无租户过滤器 | 预期 |
| 登录页不再有租户下拉 | 单租户登录 | 预期 |

### 5.3 不做但要注意

- `CodegenBuilder.TENANT_ID_FIELD` **建议保留**：它让代码生成继续忽略遗留的 `tenant_id` 列，避免给 system/infra 表生成无意义的表单字段。若要求“零 tenant 字面量”，可删除常量与 `BASE_DO_FIELDS.add(...)`，但代码生成对含 `tenant_id` 的表会多出一个字段；本项目不用代码生成，两种都可，默认保留。
- `DocumentEnum.TENANT`、`WebFilterOrderEnum.TENANT_*` 在 starter 删除后成为死代码，**建议删除**（无业务含义）。
- `system_role` 2/109/111 不删除；它们可能还有非租户菜单授权。若后续确认是纯租户角色，再单独清理。

---

## 6. 验证计划

### V1 静态检查

后端：

```bash
cd backend
grep -rn 'Tenant\|tenant' yudao-framework yudao-module-system yudao-module-infra yudao-module-erp \
  --include='*.java' --include='*.xml' --include='*.yaml' --include='*.yml' --include='pom.xml' \
  | grep -v '/target/'
```

**允许残留（白名单）：**

- `yudao-module-infra/.../CodegenBuilder.java` 的 `TENANT_ID_FIELD`（保留，见 §5.3）；
- `yudao-spring-boot-starter-security/.../YudaoOperateLogConfiguration.java` 的 `@EnableLogRecord(tenant = "")`（operatelog 参数，无关）；
- `yudao-server/src/main/resources/db/migration/V8__delete_tenant_feature.sql`（迁移本身）；
- `backend/sql/postgresql/ruoyi-vue-pro.sql`（官方种子，P-08 不改）；
- `backend/script/` 若保留演示 DO 的 `tenant` 字样（建议一并改掉）。

前端：

```bash
cd frontend/apps/web-antd
grep -rn 'tenant\|Tenant' src --include='*.ts' --include='*.vue' --include='*.json' \
  | grep -vE 'src/(views|api)/(ai|bpm|crm|fms|hrm|im|iot|mall|member|mes|mp|oa|pay|pms|report|wms)/'
```

**允许残留：**

- 未迁移模块目录内的租户字符串（本阶段不清理）；
- `src/api/report/ureport/index.ts` 若未做 §B3.3 的可选清理；
- 共享包/其他 app（不在 web-antd 目录内）。

### V2 构建

```bash
cd backend
mvn -Dmaven.compiler.release=17 -Dmaven.test.skip=true clean package

cd ../frontend
pnpm -F @vben/web-antd typecheck
pnpm build:antd
```

**通过：** 三条命令退出码 0；jar 生成；构建日志无 `tenant` 相关编译错误。

### V3 启动与 Flyway

```bash
# 先清本地 Redis，避免旧 token/权限缓存
docker exec redis redis-cli FLUSHDB

# 用新 jar 启动（按项目 runbook 的方式）
# 观察日志：无 TenantContextHolder/TenantDatabaseInterceptor 相关 Bean
```

检查：

```sql
SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;
-- 期望：0 baseline ... 7 ..., 8 delete tenant feature, success=t

SELECT count(*) FROM system_menu WHERE id IN (129,130,131,132,133,134,181,182,183,184,185,186,920); -- 0
SELECT count(*) FROM system_role_menu WHERE menu_id IN (129,130,131,132,133,134,181,182,183,184,185,186,920); -- 0
SELECT count(*) FROM information_schema.tables WHERE table_schema='public' AND table_name LIKE 'system_tenant%'; -- 0
SELECT count(*) FROM information_schema.columns WHERE table_schema='public' AND column_name='tenant_id'; -- 26
```

重启一次，确认日志 `Schema "public" is up to date`，V8 不重复执行。

### V4 登录与权限

```bash
# 不携带 tenant-id / visit-tenant-id
curl -s -X POST http://127.0.0.1:48080/admin-api/system/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin123"}'
```

**通过：** `code=0`，返回 `accessToken`；用 token 请求：

```bash
curl -s http://127.0.0.1:48080/admin-api/system/auth/get-permission-info \
  -H "Authorization: Bearer <token>"
```

**通过：** `code=0`；`menus` 中无“租户管理/租户套餐/租户切换”；`permissions` 中无 `system:tenant*`。

再验证租户接口已消失：

```bash
curl -s http://127.0.0.1:48080/admin-api/system/tenant/simple-list \
  -H "Authorization: Bearer <token>"
```

**通过：** HTTP 404 / 业务码 404（不再有租户 Controller）。`/system/tenant-package/list` 同理。

### V5 ERP 回归（重点：统计 XML）

登录后请求：

```bash
curl -s 'http://127.0.0.1:48080/admin-api/erp/purchase-statistics/summary' -H "Authorization: Bearer <token>"
curl -s 'http://127.0.0.1:48080/admin-api/erp/sale-statistics/summary' -H "Authorization: Bearer <token>"
curl -s 'http://127.0.0.1:48080/admin-api/erp/purchase-statistics/time-summary?count=6' -H "Authorization: Bearer <token>"
curl -s 'http://127.0.0.1:48080/admin-api/erp/sale-statistics/time-summary?count=6' -H "Authorization: Bearer <token>"
```

**通过：** 全部 `code=0`，无 `ClassNotFoundException` / OGNL 异常、无 `tenant_id` SQL 错误。

再跑阶段五的 ERP 五域冒烟（或至少采购/销售订单分页、库存查询），确认 `@TenantIgnore` 删除没有影响 Mapper 行为。

### V6 前端浏览器

1. 重启 Vite dev server（删除文件后热更新可能残留）；
2. 清除站点 localStorage（旧 `tenantId/visitTenantId/tenantMode`）；
3. 打开登录页：**无租户下拉**；
4. 登录 `admin/admin123`：进入布局，右上角**无租户切换**；
5. 系统管理：**无租户管理/租户套餐**；
6. ERP 采购/销售统计页：数据正常；
7. 浏览器控制台无 404、无 `route component is invalid`、无 `tenant` 相关报错。

### V7 scratch 冷启动（建议做，证据最强）

在临时库 `my-workbench-tenant-check` 上重放：

1. 导入官方 PG 种子 + quartz；
2. 用新 jar 启动（数据源指向 scratch 库）；
3. Flyway 0→8 全部 success；
4. 检查 13 个菜单、36 条授权、2 张租户表、2 个序列全部不存在；
5. 重启，`up to date`；
6. 删除 scratch 库。

这一步验证 V8 对“全新官方基线”也成立，而不只是对当前主库成立。

---

## 7. 风险与回滚

| 风险 | 影响 | 缓解 |
|---|---|---|
| 漏改引用导致编译失败 | B1 阻塞 | 按 §B1.8 错误表逐类排查；构建通过才进 B2 |
| ERP 统计 XML 漏删 | 运行时 `ClassNotFoundException` | B1.6 四处 `<if>` 全部删；V5 四个统计接口必测 |
| Redis 旧 token/权限缓存 | 登录后仍看到租户菜单 | 验证前 `FLUSHDB`（本地单用户） |
| Flyway V8 在主库执行失败 | 启动失败、菜单/表状态不一致 | B0 全库 dump；先在 scratch 库试跑；V8 只用 `IF EXISTS`/幂等语句 |
| 误删共享前端包 | 4 个其他 app typecheck 失败 | 本阶段只改 web-antd；共享 `TenantDropdown`/store/hook 保留 |
| 旧浏览器 localStorage 残留 | 前端仍发 tenant 头或显示旧状态 | 验证前清站点数据 |
| 误删 `tenant_id` 列 | 旧数据/兼容性受损 | V8 不包含任何 `DROP COLUMN`；V1 后核对 26 列仍在 |
| 回滚困难 | 数据/代码丢失 | B0 的 dump + 文件 tar + git HEAD/status；V8 已应用后回滚=恢复 dump，不手写反向 SQL |
| 文档 12 清理混入 | 回归面失控 | 本阶段不做；另开阶段 |

**回滚步骤：**

1. **B1 后、B2 前**：`git -C backend checkout -- <改动文件>` 或从 `.local/tenant-delete-backup-20261117/backend-source.tar.gz` 恢复；DB 未动。
2. **B2 后**：停应用 → `docker exec -i postgresql pg_restore -U postgres --clean --if-exists -d my-workbench < .local/tenant-delete-backup-20261117/pre-v8.dump` → 恢复代码 → 重启；Flyway 历史回到 V7。
3. **前端**：`git -C frontend checkout -- <改动文件>` 或从 `.local/tenant-delete-backup-20261117/frontend-source.tar.gz` 恢复；重启 Vite。
4. **V8 已应用但想保留数据**：不要编辑 V8；新增 V9 做补偿（本项目不建议，直接恢复 dump 更干净）。

---

## 8. 预计工作量与检查点

| 批次 | 内容 | 预计 | 检查点 |
|---|---|---:|---|
| B0 | 备份、基线 | 0.5 h | dump/tar/HEAD/status 记录 |
| B1 | 后端删除与改写 | 3–5 h | `mvn clean package` 成功 |
| B2 | V8 + 启动 | 0.5–1 h | Flyway V8 success；13/36/3/2 清零 |
| B3 | 前端删除与改写 | 2–3 h | typecheck + build 成功 |
| B4 | 验证、报告、文档 | 2–3 h | V1–V6 全绿；V7 建议绿 |
| 合计 | | **8–12 h** | 分两次停：B1 后、B2 后 |

---

## 9. 文档与决策更新

### 9.1 拟新增 D-012（待用户批准后写入 `docs/decision-log.md`）

```markdown
## D-012 删除多租户功能（2026-11-17）

- **来源**：用户要求按官方文档 13 删除功能；本阶段以租户为例。
- **决策**：
  - 把 D-003 的「关闭租户、保留代码」升级为「删除租户功能」：删除租户 starter、system 租户模块、租户菜单/授权、system_tenant / system_tenant_package 表与序列。
  - **保留** `system_*` / `infra_*` 的 `tenant_id` 列（NOT NULL DEFAULT 0）、数据权限机制、多用户/角色/菜单/按钮权限。
  - 本决策明确取代 `docs/plan.md` 中「不修改 yudao-framework / system / infra 核心代码」对本阶段的约束；所有核心代码改动逐条登记 `docs/local-changes.md`。
  - 官方 PG 种子不改（P-08）；清理通过新增 Flyway V8 完成。
  - 前端只清理 web-antd；共享包与其他 app 保留，避免全仓 typecheck 失败。
- **影响**：`docs/phase6-plan.md`、`docs/phase6-report.md`、`docs/local-changes.md`、`docs/plan.md`、`docs/upstream.md`。
- **状态**：待用户批准；批准后执行。
```

### 9.2 `docs/local-changes.md` 追加行（执行后）

按逻辑分组登记，避免 70+ 行噪音；每组写清文件范围、改动、理由、上游升级影响：

1. 删除 `yudao-spring-boot-starter-biz-tenant` 整模块（基线 29 个跟踪文件）；
2. 删除 system 租户模块 24 文件 + `TenantCommonApi`；
3. framework 安全/Web/Swagger/WebSocket/OAuth2 DTO 共 10 文件去租户；
4. system 业务 10 文件去租户（含 30 个 `@TenantIgnore` 注解、7 个 `TenantBaseDO` 父类）；
5. infra 日志 2 文件去租户；
6. ERP 统计 XML 2 文件去租户 OGNL；
7. 新增 V8；
8. 配置 2 个 yaml；
9. 前端 8 删 + 14 改（配置类改动，不记核心代码，但行为变化记一行）。

### 9.3 升级注意（写入 `docs/upstream.md`）

- 上游若恢复/升级租户 starter，`@TenantIgnore`、`TenantBaseDO`、`TenantUtils` 等会重新出现；本地已删除，合并时不要整文件覆盖。
- 上游 `system` 租户模块、`V8` 删除的菜单/表不会自动回来；升级 SQL 若重新插入租户菜单，需要新增迁移再次清理。
- 本地保留的 `tenant_id` 列与上游 DDL 兼容；不要因为上游删列而跟进。

---

## 10. 若用户要求合并文档 12 清理

不建议本阶段合并。若必须合并，需要追加：

1. 删除 `apps/web-antd/src/views` / `src/api` 下 16 个非迁移模块目录（约 2,765 文件）；
2. 删除 `src/router/routes/modules/{ai,bpm,crm,fms,hrm,im,iot,mall,member,mes,oa,pay,pms,leave}.ts` 与 `src/router/routes/external/pms.ts`（共 15 个）；
3. 删除 `src/store/mall/`；
4. 改 `src/layouts/basic.vue`：删除 `FmsAccountSetSwitch` import/模板、`handleOpenImHome` 与 IM 按钮；
5. 删除 `src/router/routes/index.ts` 对上述路由模块的 import；
6. 清理 317 个非迁移字典类型、1,427 条字典数据（新增迁移，按前缀/来源过滤）；
7. 处理 `src/api/report/ureport`、`views/report` 等残留；
8. 重新 typecheck/build + 全链路回归。

这会显著扩大回归面，建议单独排阶段七。

---

## 附录 A：文件清单

### A.1 `@TenantIgnore` 业务文件（30 个，删注解 + import）

**system（17）：**

```
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/controller/admin/captcha/CaptchaController.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/controller/admin/sms/SmsCallbackController.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/dataobject/dict/DictDataDO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/dataobject/dict/DictTypeDO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/dataobject/mail/MailAccountDO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/dataobject/mail/MailLogDO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/dataobject/mail/MailTemplateDO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/dataobject/notify/NotifyTemplateDO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/dataobject/oauth2/OAuth2ClientDO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/dataobject/permission/MenuDO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/dataobject/sms/SmsChannelDO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/dataobject/sms/SmsCodeDO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/dataobject/sms/SmsLogDO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/dataobject/sms/SmsTemplateDO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/mysql/oauth2/OAuth2AccessTokenMapper.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/mysql/oauth2/OAuth2RefreshTokenMapper.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/job/token/TokenCleanJob.java
```

**infra（13）：**

```
backend/yudao-module-infra/src/main/java/cn/iocoder/yudao/module/infra/controller/admin/file/FileController.java
backend/yudao-module-infra/src/main/java/cn/iocoder/yudao/module/infra/dal/dataobject/codegen/CodegenColumnDO.java
backend/yudao-module-infra/src/main/java/cn/iocoder/yudao/module/infra/dal/dataobject/codegen/CodegenTableDO.java
backend/yudao-module-infra/src/main/java/cn/iocoder/yudao/module/infra/dal/dataobject/config/ConfigDO.java
backend/yudao-module-infra/src/main/java/cn/iocoder/yudao/module/infra/dal/dataobject/db/DataSourceConfigDO.java
backend/yudao-module-infra/src/main/java/cn/iocoder/yudao/module/infra/dal/dataobject/file/FileConfigDO.java
backend/yudao-module-infra/src/main/java/cn/iocoder/yudao/module/infra/dal/dataobject/file/FileContentDO.java
backend/yudao-module-infra/src/main/java/cn/iocoder/yudao/module/infra/dal/dataobject/file/FileDO.java
backend/yudao-module-infra/src/main/java/cn/iocoder/yudao/module/infra/dal/dataobject/job/JobDO.java
backend/yudao-module-infra/src/main/java/cn/iocoder/yudao/module/infra/dal/dataobject/job/JobLogDO.java
backend/yudao-module-infra/src/main/java/cn/iocoder/yudao/module/infra/job/job/JobLogCleanJob.java
backend/yudao-module-infra/src/main/java/cn/iocoder/yudao/module/infra/job/logger/AccessLogCleanJob.java
backend/yudao-module-infra/src/main/java/cn/iocoder/yudao/module/infra/job/logger/ErrorLogCleanJob.java
```

### A.2 `TenantBaseDO` 子类

**主构建（7，必须改）：**

```
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/dataobject/dept/DeptDO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/dataobject/oauth2/OAuth2AccessTokenDO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/dataobject/oauth2/OAuth2RefreshTokenDO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/dataobject/permission/RoleDO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/dataobject/permission/RoleMenuDO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/dataobject/social/SocialClientDO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/dataobject/user/AdminUserDO.java
```

**script 演示（3，建议改，不在 reactor）：**

```
backend/script/seata/src/main/java/cn/iocoder/yudao/module/system/seatademo/DemoSeataOrderDO.java
backend/script/seata/src/main/java/cn/iocoder/yudao/module/infra/seatademo/DemoSeataAccountDO.java
backend/script/sharding/src/main/java/cn/iocoder/yudao/module/infra/shardingdemo/DemoShardingOrderDO.java
```

### A.3 framework 租户耦合文件

**改动（10）：**

```
yudao-framework/yudao-common/src/main/java/cn/iocoder/yudao/framework/common/biz/system/oauth2/dto/OAuth2AccessTokenCheckRespDTO.java
yudao-framework/yudao-spring-boot-starter-security/src/main/java/cn/iocoder/yudao/framework/security/core/LoginUser.java
yudao-framework/yudao-spring-boot-starter-security/src/main/java/cn/iocoder/yudao/framework/security/core/filter/TokenAuthenticationFilter.java
yudao-framework/yudao-spring-boot-starter-security/src/main/java/cn/iocoder/yudao/framework/security/core/util/SecurityFrameworkUtils.java
yudao-framework/yudao-spring-boot-starter-security/src/main/java/cn/iocoder/yudao/framework/security/core/service/SecurityFrameworkServiceImpl.java
yudao-framework/yudao-spring-boot-starter-biz-data-permission/src/main/java/cn/iocoder/yudao/framework/datapermission/core/db/DataPermissionRuleHandler.java
yudao-framework/yudao-spring-boot-starter-web/src/main/java/cn/iocoder/yudao/framework/web/core/util/WebFrameworkUtils.java
yudao-framework/yudao-spring-boot-starter-web/src/main/java/cn/iocoder/yudao/framework/swagger/config/YudaoSwaggerAutoConfiguration.java
yudao-framework/yudao-spring-boot-starter-websocket/src/main/java/cn/iocoder/yudao/framework/websocket/core/session/WebSocketSessionManagerImpl.java
yudao-framework/yudao-spring-boot-starter-websocket/src/main/java/cn/iocoder/yudao/framework/websocket/core/util/WebSocketFrameworkUtils.java
yudao-framework/yudao-spring-boot-starter-websocket/src/main/java/cn/iocoder/yudao/framework/websocket/core/handler/JsonWebSocketMessageHandler.java
```

**保留（1，无关）：**

```
yudao-framework/yudao-spring-boot-starter-security/src/main/java/cn/iocoder/yudao/framework/operatelog/config/YudaoOperateLogConfiguration.java
```

### A.4 system 租户模块（24 文件，整块删除）

```
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/api/tenant/TenantApiImpl.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/controller/admin/tenant/TenantController.http
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/controller/admin/tenant/TenantController.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/controller/admin/tenant/TenantPackageController.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/controller/admin/tenant/vo/packages/TenantPackagePageReqVO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/controller/admin/tenant/vo/packages/TenantPackageRespVO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/controller/admin/tenant/vo/packages/TenantPackageSaveReqVO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/controller/admin/tenant/vo/packages/TenantPackageSimpleRespVO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/controller/admin/tenant/vo/tenant/TenantPageReqVO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/controller/admin/tenant/vo/tenant/TenantRespVO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/controller/admin/tenant/vo/tenant/TenantSaveReqVO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/controller/app/tenant/AppTenantController.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/controller/app/tenant/vo/AppTenantRespVO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/convert/tenant/TenantConvert.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/dataobject/tenant/TenantDO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/dataobject/tenant/TenantPackageDO.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/mysql/tenant/TenantMapper.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/mysql/tenant/TenantPackageMapper.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/service/tenant/TenantService.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/service/tenant/TenantServiceImpl.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/service/tenant/TenantPackageService.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/service/tenant/TenantPackageServiceImpl.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/service/tenant/handler/TenantInfoHandler.java
backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/service/tenant/handler/TenantMenuHandler.java
```

---

## 附录 B：待用户批准后的第一步

用户批准后，先只执行 **B0 + B1**，然后停下来汇报：

- B0 备份/基线读数；
- B1 构建结果；
- 是否有计划外引用；
- 再确认是否进入 B2（V8 会真正删表/菜单，不可逆，需备份在手）。

不要在同一步里直接跑 B2。
