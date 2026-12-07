# 平台机制侦察：多租户 / 数据权限 / 权限校验 / 字典 / 菜单映射

> 只读侦察结论。全部结论均标注 `文件:行号`，路径相对项目根目录 `/home/marcus/project/my-workbench`。
>
> 当前主仓状态：`backend/` 下只有 `yudao-module-system`、`yudao-module-infra` 两个业务模块（`backend/` 目录实测），ERP 代码不在主仓内，只在参考仓库 `_ref/ruoyi-vue-pro/yudao-module-erp`，因此第 2、6 节的 ERP 结论来自 `_ref`。

---

## 0. 结论速览

| 主题 | 结论 |
| --- | --- |
| 多租户开关 | `yudao.tenant.enable`，默认 `true`；设为 `false` 时整个 `YudaoTenantAutoConfiguration` 不装配，SQL 拦截器、租户上下文 Filter、租户校验 Filter、租户缓存管理器、租户 Job/MQ 全部消失 |
| 关闭多租户后表结构 | 不需要改表。`tenant_id` 列仍在，但不再自动过滤、不再自动填充，新数据落库为 `DEFAULT 0` |
| 单用户本地推荐 | `yudao.tenant.enable: false` + 前端 `VITE_APP_TENANT_ENABLE=false`；同时清理/确认没有跨租户重名账号（种子数据里 `test` 在租户 1 和 121 各有一个，关掉多租户后 `selectOne` 会炸） |
| 数据权限开关 | **没有配置开关**。`YudaoDataPermissionAutoConfiguration` 无条件装配；只能靠 `@DataPermission(enable=false)`、`DataPermissionUtils.executeIgnore(...)`、移除 `DeptDataPermissionRuleCustomizer`、或把所有角色 `data_scope` 改成 1（全部） |
| 数据权限实际影响面 | 只对 `UserTypeEnum.ADMIN` 登录用户生效；只对通过 customizer 注册的表生效；system 只注册了 `AdminUserDO` 与 `DeptDO`；ERP 一个都没注册，也没用 `@DataPermission` |
| 超管绕过 | `DeptDataPermissionRule` 里没有“角色=super_admin 就 return null”的硬编码；是超管角色种子数据 `data_scope=1(ALL)` 导致 `getDeptDataPermission` 返回 `all=true`，规则返回 `null` 条件 |
| 权限校验 | `@PreAuthorize("@ss.hasPermission('x')")` → Bean `ss` → `SecurityFrameworkServiceImpl.hasAnyPermissions` → `PermissionServiceImpl.hasAnyPermissions`；无权限返回 403，未登录返回 401 |
| 字典 | 后端 `DictTypeConstants` 与前端 `DICT_TYPE` 是“字符串约定”而非编译期绑定；字典通过 `/system/dict-data/simple-list` 全量下发；`@DictFormat` 只服务 Excel 导入导出 |
| 菜单映射 | `system_menu` 的 `component`/`component_name`/`path`/`visible`/`keep_alive` 生效；`always_show` 后端有字段但前端转换函数**未消费**；`type=3` 按钮在后端 `AuthConvert.buildMenuTree` 就被剔除，不会进入路由 |
| 错误码 | 10 位四段：`1-XXX-XXX-XXX`；system 已占 `1-002`，ERP 参考仓已占 `1-030`；新模块建议 `1-031-000-000` 起（或 `ServiceErrorCodeRange` 中未声明的段） |

---

## 1. 多租户（yudao.tenant.enable）

### 1.1 配置属性与默认值

- 属性前缀与字段：`backend/yudao-framework/yudao-spring-boot-starter-biz-tenant/src/main/java/cn/iocoder/yudao/framework/tenant/config/TenantProperties.java:15`（`prefix = "yudao.tenant"`）。
- 默认开启：`TenantProperties.java:22`（`ENABLE_DEFAULT = true`）、`:27`（`private Boolean enable = ENABLE_DEFAULT;`）。
- 其余字段：`ignoreUrls` `:34`、`ignoreVisitUrls` `:41`、`ignoreTables` `:48`、`ignoreCaches` `:55`。
- 当前主配置：`backend/yudao-server/src/main/resources/application.yaml:329-346`，其中 `enable: true`（`:330`），`ignore-urls` 为 `/jmreport/*`（`:331-332`），`ignore-visit-urls` 为 `/admin-api/system/user/profile/**`、`/admin-api/system/auth/**`（`:333-335`），`ignore-tables` 为空（`:336`），`ignore-caches` 包含 `user_role_ids`、`permission_menu_ids`、`oauth_client`、`notify_template`、`mail_account`、`mail_template`、`sms_template`、`iot:device`、`iot:thing_model_list`（`:337-346`）。
- `local` / `dev` profile 未覆盖 `yudao.tenant`（`application-local.yaml`、`application-dev.yaml` 全文无该键），因此本地当前也是开启状态。

### 1.2 `enable=false` 的精确语义

开关加在自动配置类上，而不是某个 Bean 上：

```java
// backend/.../tenant/config/YudaoTenantAutoConfiguration.java:52-54
@AutoConfiguration
@ConditionalOnProperty(prefix = "yudao.tenant", value = "enable", matchIfMissing = true)
@EnableConfigurationProperties(TenantProperties.class)
public class YudaoTenantAutoConfiguration {
```

结论：`yudao.tenant.enable=false` 会让**整个自动配置类不装配**，连带 `TenantProperties` Bean 也不会创建。因此下列 Bean/拦截器全部消失：

| Bean / 组件 | 作用 | 定义位置 |
| --- | --- | --- |
| `TenantFrameworkService` | 租户合法性校验、租户列表遍历 | `YudaoTenantAutoConfiguration.java:60-63` |
| `TenantIgnoreAspect` | 让 `@TenantIgnore` 注解生效 | `:67-70` |
| `TenantLineInnerInterceptor` | MyBatis-Plus 租户 SQL 改写（自动加 `tenant_id = ?`、INSERT 自动补 `tenant_id`） | `:74-82`（注册到 `MybatisPlusInterceptor` 第 0 位；`MybatisPlusInterceptor` 本体在 `backend/yudao-framework/yudao-spring-boot-starter-mybatis/src/main/java/cn/iocoder/yudao/framework/mybatis/config/YudaoMybatisAutoConfiguration.java:57-58`） |
| `TenantContextWebFilter` + `FilterRegistrationBean` | 从请求头 `tenant-id` 写入 `TenantContextHolder` | `:86-92` |
| `TenantVisitContextInterceptor` | 校验 `system:tenant:visit` 的跨租户访问 | `:94-111` |
| `TenantSecurityWebFilter` | 校验“已登录用户租户”与“请求租户”一致、租户是否合法 | `:115-125` |
| `tenantRedisCacheManager`（`@Primary`） | 给缓存 Key 加租户前缀 | `:194-211` |
| `TenantJobAspect` | Quartz Job 按租户逐个执行 | `:215-224` |
| Redis / Rabbit / RocketMQ 的租户消息拦截 | MQ 消息透传 `tenant_id` | `:159-190` |

同时：

- `TenantContextHolder` 类本身仍在，但没有任何 Web 入口去 set（`TenantContextWebFilter` 不存在）。`getRequiredTenantId()` 会 NPE 的实现见 `backend/.../tenant/core/context/TenantContextHolder.java:37-44`；而唯一的生产调用方 `TenantDatabaseInterceptor.getTenantId()`（`backend/.../tenant/core/db/TenantDatabaseInterceptor.java:41-43`）也随拦截器一起消失，所以不会在业务查询中触发。
- `TenantProperties` 缺失不会导致启动失败：`TenantServiceImpl` 用 `@Autowired(required = false)` 注入并显式判空，见 `backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/service/tenant/TenantServiceImpl.java:58-60`；禁用判断在 `:316-318`（`tenantProperties == null || enable == false`），`handleTenantInfo`/`handleTenantMenu` 在 `:283-291`、`:294-309` 直接 return。
- `@TenantIgnore` 变成纯注解，无 AOP 消费方（`TenantIgnoreAspect` 未装配）。

### 1.3 关闭后 system/infra 表还需要 `tenant_id` 吗

**不需要改表。** 列可以保留；关闭多租户后它既不参与 WHERE，也不会被 INSERT 填充。

物理表事实（`backend/sql/mysql/ruoyi-vue-pro.sql`）：

- 含 `tenant_id` 的表（实测 `CREATE TABLE` 内出现该列）：`infra_api_access_log`（`:24`）、`infra_api_error_log`（`:64`）、`system_dept`（`:479`）、`system_login_log`（`:3078`）、`system_notice`（`:6681`）、`system_notify_message`（`:6709`）、`system_oauth2_access_token`（`:6864`）、`system_oauth2_approve`（`:6895`）、`system_oauth2_code`（`:6963`）、`system_oauth2_refresh_token`（`:6993`）、`system_operate_log`（`:7021`）、`system_post`（`:7057`）、`system_role`（`:7087`）、`system_role_menu`（`:7130`）、`system_sms_code`（`:9270`）、`system_social_client`（`:9387`）、`system_social_user`（`:9424`）、`system_social_user_bind`（`:9456`）、`system_user_post`（`:9541`）、`system_user_role`（`:9575`）、`system_users`（`:9627`）、`yudao_demo0x_*`（`:9692`、`:9719`、`:9749`、`:9790`、`:9817`）。
- **不含** `tenant_id` 的表：`system_menu`（DDL `:3209-3230`）、`system_dict_data`（`:524-540`）、`system_dict_type`（`:2602-2615`）、`system_tenant`（`:9482-9499`）。
- 所有 `tenant_id` 列都是 `bigint NOT NULL DEFAULT 0`，例如 `system_role` 在 `:7102`、`system_users` 在 `:9647`。
- 对应 DO：`AdminUserDO extends TenantBaseDO`（`backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/dataobject/user/AdminUserDO.java:29`，`tenantId` 字段在 `backend/.../tenant/core/db/TenantBaseDO.java:14-20`）；`RoleDO extends TenantBaseDO`（`.../dataobject/permission/RoleDO.java:26`）。
- 菜单/字典 DO 显式标注 `@TenantIgnore`：`MenuDO`（`.../dataobject/permission/MenuDO.java:22`）、`DictDataDO`（`.../dataobject/dict/DictDataDO.java:19`）、`DictTypeDO`（`.../dataobject/dict/DictTypeDO.java:26`）。关闭多租户后这个注解无意义。

关闭后的写库行为：MyBatis-Plus 默认 `NOT_NULL` 插入策略 + `tenantId=null` → INSERT 不含该列 → 由 DB 默认值补 `0`。也就是说，**旧数据 tenant_id=1，新建数据 tenant_id=0**，二者在关闭租户过滤后会同时可见。

### 1.4 登录 / 租户上下文还需要吗

- 不需要显式租户上下文。`TenantContextWebFilter` 不装配，`tenant-id` 请求头不会被读取；`TenantSecurityWebFilter` 不装配，不会出现“请求的租户标识未传递”（400，`TenantSecurityWebFilter.java:88-94`）或“您无权访问该租户的数据”（403，`:76-83`）。
- 登录本身不依赖租户上下文。`OAuth2TokenServiceImpl` 仅在刷新令牌路径取 `refreshTokenDO.getTenantId()`，否则取 `TenantContextHolder.getTenantId()`（`backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/service/oauth2/OAuth2TokenServiceImpl.java:186-192`）。关闭后 ThreadLocal 为 `null`，AccessToken 的 `tenantId` 就是 `null`；后续 `TenantUtils.execute(refreshTokenDO.getTenantId(), ...)`（`:208-213`）也只是设置/清理 ThreadLocal，无拦截器消费，无害。
- 唯一会在运行时抛错的地方是租户管理相关接口：`TenantServiceImpl` 里 `getRequiredTenantId()` 已被 `isTenantDisable()` 短路（见 1.2），所以正常访问不会 NPE。

### 1.5 默认租户与 admin

- 系统租户：`system_tenant` id=1，名称“芋道源码”，`backend/sql/mysql/ruoyi-vue-pro.sql:9505`。
- 超管角色：`system_role` id=1，`code='super_admin'`，`data_scope=1`，`tenant_id=1`，`:7110`。
- admin 用户：id=1，`username='admin'`，`tenant_id=1`，`:9659`。
- 种子数据里还存在其他租户（121/122，`:9506-9507`）和 `tenant_id=121/122/165` 的部门/用户（如 `system_dept` `:511-512`、`:517`；`system_users` `:9662`、`:9667` 等）。

### 1.6 “单用户本地”推荐配置

后端（`backend/yudao-server/src/main/resources/application-local.yaml`，或 `application.yaml` 的 `yudao:` 下）：

```yaml
yudao:
  tenant:
    enable: false
```

前端（`frontend/apps/web-antd/.env`）：

```dotenv
VITE_APP_TENANT_ENABLE=false
```

前端开关读取逻辑：`frontend/packages/effects/hooks/src/use-app-config.ts:38-40`（严格等于字符串 `'true'` 才开启）；请求头注入在 `frontend/apps/web-antd/src/api/request.ts:91-96` 与刷新令牌路径 `:244-248`；登录时租户号必填校验在 `frontend/apps/web-antd/src/store/auth.ts:46-54`（开启时才要求正整数）。

只改后端不改前端也能跑：前端会继续带 `tenant-id` 头，但后端已无人读取（1.2）。反之只改前端不改后端会 400，因此**两边要一起关**。

### 1.7 副作用与风险（必须知道）

1. **跨租户数据全部可见**：`TenantLineInnerInterceptor` 不在，所有继承 `TenantBaseDO` 的查询都不再加 `tenant_id=?`。种子数据里 121/122 租户的数据会混进来。
2. **新数据 `tenant_id=0`**：旧数据是 1，新数据是 0。以后若重新开启多租户，新老数据不在同一租户下，会出现“看不到自己刚建的数据”。建议本地库一次性把相关表 `tenant_id` 统一（例如全部改成 1 或 0），或使用全新空库。
3. **账号重名会让登录直接报错**：登录走 `AdminAuthServiceImpl.authenticate` → `getUserByUsername`（`backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/service/auth/AdminAuthServiceImpl.java:83-86`）→ `AdminUserMapper.selectByUsername` 用 `selectOne`（`backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/mysql/user/AdminUserMapper.java:16-18`），而 `system_users` 只有普通索引 `idx_username`（`:9649`）、没有唯一约束。种子数据中 `test` 同时存在于租户 1（id=104，`:9662`）与租户 121（id=111，`:9667`）。关闭租户过滤后 `selectOne` 命中两条 → `TooManyResultsException`。**这是关闭多租户后最容易踩的坑。** 处理方式：删掉/改名重复账号，或用 `enable=true` 保持隔离。
4. **缓存 Key 变化**：`tenantRedisCacheManager` 不再作为 `@Primary`，原带租户前缀的 Redis 缓存不会被命中；上线/重启后首次访问是冷缓存（会回源查库）。
5. **`@TenantIgnore`、`ignore-tables`、`ignore-caches` 全部失效**：相关配置无需删除，但也别指望它们起作用。
6. **租户管理功能名存实亡**：租户切换拦截器不存在，`system:tenant:visit` 不再校验；租户套餐对菜单的过滤也因 `handleTenantMenu` 早退而不生效（`TenantServiceImpl.java:294-309`）。
7. **OAuth2 令牌 `tenant_id=null`**：如果有代码/表把 `tenant_id` 当非空使用，需要单独检查（主仓内未见强依赖）。

### 1.8 验证方法

1. 启动日志/Actuator `beans` 中不应存在 `tenantLineInnerInterceptor`、`tenantContextWebFilter`、`tenantSecurityWebFilter`、`tenantRedisCacheManager`、`tenantJobAspect`。
2. 不带任何 `tenant-id` 头调用 `GET /admin-api/system/user/page`：关闭后应正常返回；开启时应返回 400“请求的租户标识未传递”（对照 `TenantSecurityWebFilter.java:88-94`）。
3. 新建一条部门/用户，查库确认 `tenant_id=0`。
4. 用 `test` 账号登录，验证是否触发 1.7-3 的重名问题。

---

## 2. 数据权限

### 2.1 生效条件（没有任何全局开关）

- 自动配置无条件装配：`backend/yudao-framework/yudao-spring-boot-starter-biz-data-permission/src/main/java/cn/iocoder/yudao/framework/datapermission/config/YudaoDataPermissionAutoConfiguration.java:21-22`（仅 `@AutoConfiguration`，**没有** `@ConditionalOnProperty`）。
- 其中创建：
  - `DataPermissionRuleFactory`（`:24-27`）；
  - `DataPermissionRuleHandler` + MyBatis-Plus `DataPermissionInterceptor`，注册在拦截器第 0 位（`:29-39`）；
  - `DataPermissionAnnotationAdvisor`（`:41-44`）。
- 部门规则本身有装配条件：`.../config/YudaoDeptDataPermissionAutoConfiguration.java:20-22`，要求 classpath 有 `LoginUser` 且容器里存在 `DeptDataPermissionRuleCustomizer` Bean；规则 Bean 在 `:24-32`。
- system 模块提供了 customizer：`backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/framework/datapermission/config/DataPermissionConfiguration.java:17-26`，注册 `AdminUserDO.dept_id`、`DeptDO.id`、`AdminUserDO.id` 三列。**这是主仓里唯一一个 customizer**。
- 全仓 grep 确认不存在 `yudao.data-permission.enable` 之类的配置键；`application*.yaml` 中也没有数据权限配置。

因此主仓现状：**数据权限始终开启**，但只覆盖 `system_users` 与 `system_dept` 两张表。

### 2.2 `@DataPermission` 注解

- 定义：`backend/yudao-framework/yudao-spring-boot-starter-biz-data-permission/src/main/java/cn/iocoder/yudao/framework/datapermission/core/annotation/DataPermission.java:23`（`boolean enable() default true;`）、`:28`（`includeRules`）、`:33`（`excludeRules`）。
- 注解通过 AOP 压栈：`.../core/aop/DataPermissionAnnotationInterceptor.java:32-48`（push/pop），查找顺序“方法优先、其次类”在 `:61-69`。
- 规则工厂读取栈顶注解：`.../core/rule/DataPermissionRuleFactoryImpl.java:40-47`（无注解→全部规则；`enable=false`→空列表）；`:48-51`（数据翻译调用强制忽略）；`:53-62`（include/exclude）。
- 编程式忽略：`.../core/util/DataPermissionUtils.java:18`（内部方法标注 `@DataPermission(enable=false)`）、`:34`、`:51`（`executeIgnore` 两个重载）。
- 关键点：`@DataPermission` 只控制**是否应用规则**，不能单独“新增”规则；没有规则 Bean 时注解无意义。

### 2.3 `DeptDataPermissionRule` 如何拼 SQL

- 只有同时满足两个条件才处理：①当前线程有登录用户（`.../core/rule/dept/DeptDataPermissionRule.java:93-96`，为空直接放行）；②`userType == ADMIN`（`:98-100`，`UserTypeEnum.ADMIN` 值为 2，见 `backend/yudao-framework/yudao-common/src/main/java/cn/iocoder/yudao/framework/common/enums/UserTypeEnum.java:17-18`）。
- 取权限：优先从 `LoginUser.context` 缓存拿，没有则调 `permissionApi.getDeptDataPermission(userId)`（`:103-114`）。
- 分支：
  - `all=true` → 返回 `null`，即不拼任何条件（`:116-119`）；
  - 部门集合空且 `self != true` → `new EqualsTo(null, null)`，即 `WHERE null = null`，恒空结果（`:121-125`；另有 `:130-137` 的兜底同样返回恒空）；
  - 否则拼 `dept_id IN (...)` 与 `user_id = ?`，两者都有时用 OR 括起来（`:127-146`，注释 `:144`）。
- 列名与表名来自 customizer：`addDeptColumn` / `addUserColumn` 会写入 `TABLE_NAMES`（`:179-205`）；`getTableNames()` 返回该集合（`:85-88`）。
- 拦截器侧：`.../core/db/DataPermissionRuleHandler.java:33` 先看 `skipPermissionCheck()`；`:38` 按 `mappedStatementId` 取规则；`:53` 逐表 `rule.getExpression(...)` 后 AND 合并（`:37-61`）。
- 权限数据来源：`PermissionServiceImpl.getDeptDataPermission` 带 `@DataPermission(enable=false)` 防递归（`backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/service/permission/PermissionServiceImpl.java:275-277`）；遍历角色累加：ALL→`all=true`（`:296-300`）、DEPT_CUSTOM→部门集合+本人部门（`:301-308`）、DEPT_ONLY→本人部门（`:309-313`）、DEPT_AND_CHILD→子部门+本人部门（`:314-325`）、SELF→`self=true`（`:326-330`）。
- 数据范围枚举：`backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/enums/permission/DataScopeEnum.java:20-26`（ALL=1、DEPT_CUSTOM=2、DEPT_ONLY=3、DEPT_AND_CHILD=4、SELF=5）。
- 角色默认值：新建角色默认 `dataScope=ALL`，见 `.../service/permission/RoleServiceImpl.java:63-66`。

### 2.4 超管是否绕过

**不是代码里硬编码“超管跳过”。** 两条路径：

1. 超管角色种子数据 `data_scope=1`（`backend/sql/mysql/ruoyi-vue-pro.sql:7110`）→ `getDeptDataPermission` 命中 ALL 分支（`PermissionServiceImpl.java:296-300`）→ 规则返回 `null` 条件（`DeptDataPermissionRule.java:116-119`）。所以“超管能看全部”是**角色数据范围配置**的结果。
2. 另有通用跳过：跨租户访问时 `SecurityFrameworkUtils.skipPermissionCheck()` 为 `true`（`backend/yudao-framework/yudao-spring-boot-starter-security/src/main/java/cn/iocoder/yudao/framework/security/core/util/SecurityFrameworkUtils.java:148-158`，条件为 `visitTenantId != null && !equals(tenantId)`），`DataPermissionRuleHandler.java:33` 会直接返回 `null`。

推论：只要把某个角色的 `data_scope` 从 1 改成 5，即使它是 `super_admin`，数据权限也会生效（权限校验的“超管放行”是另一套逻辑，见第 3 节）。

### 2.5 ERP 是否使用数据权限

在参考仓 `_ref/ruoyi-vue-pro/yudao-module-erp` 实测：

- `grep -rn "@DataPermission|DataPermissionUtils|DeptDataPermissionRuleCustomizer"` → **0 命中**；
- `grep -rn "TenantBaseDO"` → **0 命中**（ERP DO 不继承租户基类）；
- ERP 的 framework 包只有 `framework/web/config/ErpWebConfiguration.java`、`package-info.java`。
- ERP 控制器用的是功能权限，例如 `_ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/controller/admin/stock/ErpStockMoveController.java:61` 起的 `@PreAuthorize("@ss.hasPermission('erp:...')")`。

结论：**ERP 完全不参与数据权限**。即使全局规则开启，ERP 表也不会被拼接条件，因为没有注册表名、没有注解。主仓未引入 ERP，故主仓当前的数据权限影响面只有 system 的 `system_users` / `system_dept`。

### 2.6 最可靠地关闭数据权限

按可靠性排序：

1. **移除 customizer（最彻底、影响最小）**：删除/禁用 `DataPermissionConfiguration` 中的 `sysDeptDataPermissionRuleCustomizer` Bean（`backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/framework/datapermission/config/DataPermissionConfiguration.java:17-26`）。`YudaoDeptDataPermissionAutoConfiguration` 的 `@ConditionalOnBean(DeptDataPermissionRuleCustomizer.class)`（`:20-22`）随之不成立，`DeptDataPermissionRule` 不创建，规则列表为空。代价：所有 `@DataPermission` 注解都变成 no-op（主仓内只有 system 模块用到，且全部是 `enable=false` 的“局部关闭”，如 `AdminUserApiImpl.java:37,44,72`、`UserProfileController.java:52`、`SmsSendServiceImpl.java:57`、`DeptServiceImpl.java:281`、`TenantServiceImpl.java:99`）。
2. **把所有角色 `data_scope` 改成 1（全部）**：`system_role.data_scope=1`（种子值见 `:7110`），或调用 `POST /system/permission/assign-role-data-scope`（`backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/controller/admin/permission/PermissionController.java:53-59`）。规则仍在，但 `all=true` → 返回 `null`。缺点：新角色、外部导入角色需要同步维护；`RoleServiceImpl.java:66` 默认就是 ALL，所以本地一般已经是这个状态。
3. **注解级**：在类/方法上加 `@DataPermission(enable = false)`，或用 `DataPermissionUtils.executeIgnore(...)`（`.../core/util/DataPermissionUtils.java:34,51`）。只适合局部。（`AuthController.getPermissionInfo` 就是这样做的：`backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/controller/admin/auth/AuthController.java:97`。）
4. 不存在“配置文件一键关闭”。不要去找 `yudao.data-permission.enable`，框架没有这个键（2.1 已核实）。

**验证方法**：

- 建一个普通管理员（非超管），角色 `data_scope=5`（仅本人），部门为 101；登录后调用 `GET /admin-api/system/user/page`。
  - 规则生效：返回结果只有自己（或恒空），SQL 里能看到 `dept_id IN (...)` / `user_id = ?`；
  - 规则关闭（方案 1 或 2）：返回全量用户，SQL 无 `dept_id`/`user_id` 数据权限条件。
- 打开 MyBatis SQL 日志（`application-local.yaml:195` 的 `cn.iocoder.yudao.module.system.dal.mysql: debug`）直接观察。
- 也可用 `GET /admin-api/system/dept/list`（`DeptDO` 已注册 `id` 作为 dept 列）复验。

---

## 3. 权限校验

### 3.1 校验链路

1. 方法级开关：`@EnableMethodSecurity(securedEnabled = true)`，`backend/yudao-framework/yudao-spring-boot-starter-security/src/main/java/cn/iocoder/yudao/framework/security/config/YudaoWebSecurityConfigurerAdapter.java:48`。
2. URL 级：`anyRequest().authenticated()`（同文件 `:148`）；`@PermitAll` 注解收集为 permitAll（`:126`、`:132-141`）；Token 过滤器在 `:151` 之前插入。
3. 表达式里用的 Bean 名是 `ss`：`backend/.../security/config/YudaoSecurityAutoConfiguration.java:90-93`，`@Bean("ss") SecurityFrameworkService securityFrameworkService(PermissionCommonApi)`。
4. `SecurityFrameworkServiceImpl.hasAnyPermissions`：`backend/.../security/core/service/SecurityFrameworkServiceImpl.java:30-41`；`:32-35` 先看 `skipPermissionCheck()`（跨租户访问放行）；`:38-40` 无 userId 返回 `false`；`:41` 转调 `PermissionCommonApi`。
5. 落地实现：`backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/service/permission/PermissionServiceImpl.java:62-84`：
   - 权限参数为空 → `true`（`:64-67`）；
   - 用户没有任何启用角色 → `false`（`:69-73`）；
   - 逐个 permission 判断，命中一个即 `true`（`:75-80`）；
   - 都不命中再看是否超管（`:82-83`）。
6. 单个 permission 的判定：`:93-111`。先按权限字符串查菜单 ID（`menuService.getMenuIdListByPermissionFromCache`，缓存方法见 `.../service/permission/MenuServiceImpl.java:190-195`）；**严格模式**：查不到对应菜单直接 `false`（`PermissionServiceImpl.java:94-98`）；再取“拥有该菜单的角色集合”与用户角色求交集（`:100-109`）。

### 3.2 超管权限集

- 超管判定不看 `data_scope`，只看角色 `code`：`RoleCodeEnum.SUPER_ADMIN("super_admin")`（`backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/enums/permission/RoleCodeEnum.java:14`），判断方法 `:28-30`；`RoleServiceImpl.hasAnySuperAdmin` 遍历角色缓存（`.../service/permission/RoleServiceImpl.java:233-243`）。
- 超管在功能权限上是**全量放行**：`PermissionServiceImpl.hasAnyPermissions` 最后一档 `:82-83`；因此不需要给超管角色逐条绑定菜单。
- 但菜单树不是靠这个：`AuthController.getPermissionInfo` 先取角色→`getRoleMenuListByRoleId`，内部对超管展开全部菜单（`PermissionServiceImpl.java:190` 的 `if (roleService.hasAnySuperAdmin(roleIds))`），见 `AuthController.java:113-116`。
- 注意：`super_admin` 编码禁止被新建（`RoleServiceImpl.validateRoleDuplicate` `:149-152`）。

### 3.3 菜单 type 与 permission 的关系

- 枚举：`backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/enums/permission/MenuTypeEnum.java:15-17`：`DIR(1)` 目录、`MENU(2)` 菜单、`BUTTON(3)` 按钮。
- permission 字段语义（`backend/.../dataobject/permission/MenuDO.java:40-49`）：权限标识字符串，约定 `${系统}:${模块}:${操作}`，例如 `system:user:list`、`system:dict:create`。
- 三类菜单与 permission 的实际关系：
  - 类型 1（目录）：通常 `permission=''`，只用于路由分组，不参与权限判定（种子 `system_menu` id=1/2/3，`backend/sql/mysql/ruoyi-vue-pro.sql:3236-3238`）。
  - 类型 2（菜单）：`permission` 一般对应“列表/查看”权限，也是该路由的入口权限，例如 id=4 用户管理 `system:user:list`、`component='system/user/index'`、`component_name='SystemUser'`（`:3239`）。
  - 类型 3（按钮）：`permission` 对应具体操作（新增/修改/删除/导出），`path`、`component`、`component_name`、`icon` 会被强制清空（`MenuServiceImpl.initMenuProperty` `:301-309`）。
- 父子约束：父节点必须是 DIR 或 MENU（`MenuServiceImpl.validateParentMenu` `:226-244`，错误码 `MENU_PARENT_NOT_DIR_OR_MENU` `:239-243`）。
- 校验关系：一个 permission 字符串只有存在对应的 `system_menu` 行（任意类型）才可能通过；否则严格模式直接拒绝（`PermissionServiceImpl.java:94-98`）。所以“新增按钮权限”必须同时新增类型 3 菜单并分配给角色。

### 3.4 没有权限时的行为

- 已登录但无权限 → 403：`AccessDeniedHandlerImpl.handle` 返回 `FORBIDDEN`（`backend/.../security/core/handler/AccessDeniedHandlerImpl.java:32-39`，`GlobalErrorCodeConstants.FORBIDDEN` 在 `backend/yudao-framework/yudao-common/src/main/java/cn/iocoder/yudao/framework/common/exception/enums/GlobalErrorCodeConstants.java:23`）。
- 未登录 → 401：`AuthenticationEntryPointImpl.commence` 返回 `UNAUTHORIZED`（`backend/.../security/core/handler/AuthenticationEntryPointImpl.java:29-32`；`UNAUTHORIZED` 在 `GlobalErrorCodeConstants.java:22`）。
- 方法未被 `@PreAuthorize` 保护时，只要登录即可访问（`anyRequest().authenticated()`，见 3.1）。
- 空权限参数视为通过（`SecurityFrameworkServiceImpl.java:30` → `PermissionServiceImpl.java:64-67`），所以 `@ss.hasPermission()` 不写参数没有保护意义。

---

## 4. 字典

### 4.1 后端 `DictTypeConstants` ↔ 前端 `DICT_TYPE`

- 后端常量：`backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/enums/DictTypeConstants.java:10`（`USER_TYPE="user_type"`）、`:11`（`COMMON_STATUS="common_status"`）、`:15`（`USER_SEX="system_user_sex"`）、`:16`（`DATA_SCOPE="system_data_scope"`）、`:18-19`（登录类型/结果）、`:21-24`（短信四类）。
- 前端常量：`frontend/packages/constants/src/dict-enum.ts:2-7`（`COMMON_DICT`，含 `user_type`、`common_status`）、`:10-26`（`SYSTEM_DICT`，含 `system_user_sex`、`system_menu_type`、`system_role_type`、`system_data_scope`、`system_notice_type`、`system_login_type`、`system_login_result`、短信四类、`system_oauth2_grant_type`、`system_mail_send_status`、`system_notify_template_type`、`system_social_type`）。
- 汇总导出：`DICT_TYPE = {...AI/.../SYSTEM_DICT, ...COMMON_DICT}` 在 `dict-enum.ts:434-454`，导出 `:456`。
- 对应关系是**字符串值约定**，两侧没有代码生成或编译期校验。改名时必须同时改：数据库 `system_dict_data.dict_type`、后端常量、前端 `DICT_TYPE`、以及所有 `@DictFormat` / `getDictLabel` 调用点。
- 前端比后端常量多出不少（`system_menu_type`、`system_role_type`、`system_notice_type`、`system_social_type` 等），说明前端并不完全依赖后端 `DictTypeConstants` 的枚举集合。

### 4.2 字典数据如何下发

1. 后端接口：`GET /system/dict-data/simple-list`（兼容 `/list-all-simple`），`backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/controller/admin/dict/DictDataController.java:75-82`。**没有 `@PreAuthorize`**（注释写明“前端全局都需要”），但仍受 `anyRequest().authenticated()` 约束，需要登录。
   - 只返回启用状态（`CommonStatusEnum.ENABLE`，`:79-81`）。
   - 其余接口都有权限：`system:dict:create/update/delete`（`:43,51,60,69`）、`system:dict:query`（`:86,95`）、`system:dict:export`（`:103`）。
2. 前端 API：`frontend/apps/web-antd/src/api/system/dict/data/index.ts:22-26`（`GET /system/dict-data/simple-list`）。
3. 注册与预加载：路由守卫 `frontend/apps/web-antd/src/router/guard.ts:157` 调 `setupDictHandler(getSimpleDictDataList)`，`:99` 调 `preloadDicts()`。
4. Hook：`frontend/packages/effects/hooks/src/use-dict.ts:33-46`（按 `dictType` 分组）、`:53-60`（注册 handler，仅一次全量拉取）、`:106-134`（预加载）、`:151-176`（刷新，带“保留缓存”选项）、`:228-297`（`getDictLabel` / `getDictObj` / `getDictOptions`）。
5. Store 与持久化：`frontend/packages/stores/src/modules/dict.ts:54`（`dictMap`）、`:156-190`（`loadAllDicts`，`force` 参数与版本号防并发）、`:217-233` 导出状态与方法，持久化配置在 `:230-234`（`pick: ['dictMap', 'version']`）。
6. 后端内部调用（非 HTTP）：`DictDataCommonApi.getDictDataList(String dictType)`（`backend/yudao-framework/yudao-common/.../biz/system/dict/DictDataCommonApi.java:12-20`），实现 `DictDataApiImpl.getDictDataList`（`backend/yudao-module-system/.../api/dict/DictDataApiImpl.java:30-32`）。
7. 后端缓存：`DictFrameworkUtils` 的 `LoadingCache`（`backend/yudao-framework/yudao-spring-boot-starter-excel/src/main/java/cn/iocoder/yudao/framework/dict/core/DictFrameworkUtils.java:31`），提供 `parseDictDataLabel`（`:52-66`）、`getDictDataLabelList`（`:67`）等。

### 4.3 `@DictFormat` 的作用范围

- 注解定义：`backend/yudao-framework/yudao-spring-boot-starter-excel/src/main/java/cn/iocoder/yudao/framework/excel/core/annotations/DictFormat.java:10-21`，只允许标在 **字段** 上（`@Target({ElementType.FIELD})`），`value()` 是字典类型字符串。
- 消费方是 Excel 转换器：
  - `.../excel/core/convert/DictConvert.java:20`（`implements Converter<Object>`）、`:33-46`（导入：label → value）、`:49-66`（导出：value → label）、`:69`（从字段上的 `@DictFormat` 取字典类型）。
  - `MultiDictConvert` 同样从 `@DictFormat` 取类型（`.../excel/core/convert/MultiDictConvert.java:204`）。
- 注册方式：字段同时标注 `@ExcelProperty(..., converter = DictConvert.class)` 与 `@DictFormat(...)`，例如 `backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/controller/admin/user/vo/user/UserRespVO.java:52-53`、`.../controller/admin/logger/vo/loginlog/LoginLogRespVO.java:23-24`。
- 全仓共 32 处 `@DictFormat` 使用（实测 grep -c），覆盖 system/infra 的导入导出 VO。
- **范围限定**：仅 Excel 导入/导出时做“值 ↔ 标签”转换；普通 JSON 接口不会因 `@DictFormat` 自动翻译。JSON 响应里的字典翻译靠前端 `getDictLabel`（4.2-4）或后端显式调用 `DictFrameworkUtils`。
- 与租户无关：字典表 `system_dict_data` / `system_dict_type` 没有 `tenant_id`，DO 上还标了 `@TenantIgnore`（`DictDataDO.java:19`、`DictTypeDO.java:26`），所以字典是全局共享的。

### 4.4 新增一个字典的完整步骤

1. 在 `system_dict_type` 新增类型（或通过字典管理界面），`type` 用下划线小写，建议带模块前缀。
2. 在 `system_dict_data` 增删改条目，注意 `status=0`（启用）、`sort`、`label`/`value`、`color_type`/`css_class`。
3. 后端如需常量，加到对应模块的 `DictTypeConstants`（如 `backend/yudao-module-system/.../enums/DictTypeConstants.java:10-24`）。
4. 前端加到 `frontend/packages/constants/src/dict-enum.ts` 对应模块对象，并确认已被 `DICT_TYPE` 汇总（`:434-454`）。
5. 若用于 Excel，字段上同时加 `@ExcelProperty(converter = DictConvert.class)` 和 `@DictFormat(DICT_TYPE.XXX)`。
6. 前端展示用 `getDictLabel(DICT_TYPE.XXX, value)`；下拉用 `getDictOptions`。
7. 字典有 1 分钟级后端缓存（`DictFrameworkUtils.java:31` 的 LoadingCache）和前端持久化缓存（`dict.ts`）；改完数据若前端不生效，调用 `refreshDicts({ preserveCache: false })` 或清缓存。

---

## 5. 菜单到前端路由

### 5.1 `system_menu` 字段语义

DDL：`backend/sql/mysql/ruoyi-vue-pro.sql:3209-3230`。

| 字段 | 语义 | 行号 |
| --- | --- | --- |
| `permission` | 权限标识，`${系统}:${模块}:${操作}` | `:3212` |
| `type` | 1 目录 / 2 菜单 / 3 按钮 | `:3213` |
| `sort` | 排序，前端映射为 `meta.order` | `:3214` |
| `parent_id` | 父菜单 ID，0 为根 | `:3215` |
| `path` | 路由地址；外链可为 `http(s)://...` | `:3216` |
| `icon` | 菜单图标 | `:3217` |
| `component` | 组件路径；目录通常为空/NULL | `:3218` |
| `component_name` | 组件名，也是路由 `name` 的首选 | `:3219` |
| `visible` | 是否可见；前端转为 `meta.hideInMenu = !visible` | `:3221` |
| `keep_alive` | 是否缓存；前端转为 `meta.keepAlive` | `:3222` |
| `always_show` | 是否总是显示 | `:3223` |

后端 VO 字段：`backend/yudao-module-system/.../controller/admin/auth/vo/AuthPermissionInfoRespVO.java:63-100`（`MenuVO`：id `:66`、path `:75`、component `:78`、componentName `:81`、visible `:87`、keepAlive `:90`、alwaysShow `:93`）；老 VO `AuthMenuRespVO.java:46` 也有 `alwaysShow`。

### 5.2 后端返回菜单树时的处理

- `AuthController.getPermissionInfo`：`GET /admin-api/system/auth/get-permission-info`，`AuthController.java:95-120`。
- 取角色 → 取菜单 ID（超管展开全部，`:113-114`）→ 过滤禁用菜单（`:116`，实现 `MenuServiceImpl.filterDisableMenus` `:140-156`，会递归剔除“自身或任一祖先禁用”的节点）。
- **按钮在这一步被剔除**：`AuthConvert.buildMenuTree` 第 54 行 `menuList.removeIf(menu -> menu.getType().equals(MenuTypeEnum.BUTTON.getType()))`（`backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/convert/auth/AuthConvert.java:49-77`），随后按 `sort` 排序并建树。
- 因此前端拿到的菜单里不存在 type=3 的行；按钮权限只用于后端 `@PreAuthorize` 和前端 `v-access` 之类的指令（权限字符串仍通过菜单-角色关系生效）。

### 5.3 前端转换函数 `convertServerMenuToRouteRecordStringComponent`

实现：`frontend/packages/utils/src/helpers/generate-menus.ts:103-208`。逐条规则：

1. **外链优先**：`path` 是 http(s) 时（`:111`）：
   - 含 `_iframe` 查询参数 → 去掉该参数后作为 `meta.iframeSrc`（`:117-119`）；
   - 否则作为 `meta.link`（`:120-122`）；
   - 生成 `{ component: 'IFrameView', name: menu.name, path: String(menu.id), meta: { hideInMenu, icon, iframeSrc, link, order, title } }`（`:124-137`），**直接 return，不再递归子节点**。
2. **一级目录**：`menu.children && parentId === 0` → `component = 'BasicLayout'`（`:139-141`）。
3. **兼容旧值**：`component === 'Layout'` → `'BasicLayout'`（`:142-144`）。
4. **非一级目录**：`menu.children && parentId !== 0` → `component = ''`（`:146-148`）。
5. **path 拼接**：有父路径时 `menu.path = parent + '/' + menu.path`（`:151-153`）；再确保以 `/` 开头（`:155-157`）。根级 `path='/system'` 保持原样。
6. **路由 name**：`finalName = componentName || name`（`:160`）；重名时改用 `name + id` 并 `console.error`（`:161-165`）。`nameSet` 在整棵树间共享（`:106`、`:201`）。
7. **component 空值保护**：`null` → `''`（`:171-173`）。
8. **component 里的 query**：若含 `?`，拆出 `meta.query` 并从 component 中移除（`:174-181`），支持 Vben 的路由 query 用法。
9. **产出结构**：`{ component, name, path, meta: { hideInMenu: !visible, icon, keepAlive, order: sort, title: name, query? } }`（`:183-195`）。
10. **递归**：`children` 以当前 `menu.path` 作为父路径递归（`:197-203`）。

**注意：`alwaysShow` 没有被读取。** 该函数（`:183-195`）只写 `hideInMenu/icon/keepAlive/order/title/query`，全前端 grep `alwaysShow` 只命中菜单管理表单（`frontend/apps/web-antd/src/views/system/menu/data.ts:247`、`frontend/apps/web-antd/src/api/system/menu/index.ts:19`）和商城装修组件，路由/菜单生成链路完全没用到。即：`always_show` 目前是“可编辑但无效果”的字段。

### 5.4 type=1 目录且 component 为空时的行为

分两层：

- **转换层**（5.3）：
  - 根级目录（`parent_id=0`，如种子 id=1/2，`component` 为 NULL，见 `:3236-3237`）→ 被改成 `'BasicLayout'`（`generate-menus.ts:139-141`），生成带 children 的顶层路由。
  - 子级目录（`parent_id != 0`，如种子 id=3、`parent_id=148`、`component` 为 NULL，`:3238`）→ 被改成 `''`（`:146-148`），产出的 `component` 为空字符串。
- **路由装配层**：
  - `generateRoutesByBackend.convertRoutes`：只有 `component` 为真值时才解析；空字符串直接跳过，不赋值（`frontend/packages/utils/src/helpers/generate-routes-backend.ts:76-91`；layout 映射 `:77-79`、页面映射 `:80-90`，未命中会 `console.error` 并回退 `/_core/fallback/not-found.vue` `:87-90`）。
  - `generateAccessible`：对根路由，如果 `route.children.length > 0` 会**主动 delete route.component**，避免多层 `BasicLayout`（`frontend/packages/effects/access/src/accessible.ts:38-44`）；随后按 name 更新或 push 到根路由的 children（`:45-59`）。
  - 所以：目录节点最终只承担“分组 + redirect 容器”的职责，自身不渲染页面。`generateRoutes` 会给有子路由的节点补 `redirect` 到第一个子路由（`accessible.ts:141-176`，动态 `:id` 首子路由例外在 `:151-157`）。
  - 菜单侧：`generateMenus` 用 `meta.hideInMenu` 决定 `show`（`generate-menus.ts:84`），最后 `filterTree` 过滤隐藏项（`:92-93`）；`children` 为空时该目录就没有可点内容，但仍可能显示为父级。
- 实践结论：**目录的 `component` 填不填都能跑**。填 `''`/NULL 会走上面的“空 component”分支；填 `Layout` 会被规范化成 `BasicLayout`；只有叶子菜单（type=2）的 `component` 才必须真实存在（如 `system/user/index` 对应 `pageMap` 中的 `system/user/index.vue`）。

### 5.5 其他菜单映射注意事项

- `component` 的路径是相对 `views` 的；`normalizeViewPath` 去掉 `./`、`../`、补齐 `/`、再去掉开头的 `/views`（`generate-routes-backend.ts:97-108`）；页面 Key 统一按 `xxx.vue` 匹配（`:81-86`）。
- 页面不存在时不会白屏报错，而是回退 404 组件并打印 `route component is invalid`（`:87-90`）。
- 路由重复：按 `name` 判断，已存在则替换根 children 中的同项（`accessible.ts:45-53`），用于切换用户时刷新一级目录。
- `visible=false` 只影响菜单显示（`meta.hideInMenu`），不影响路由是否注册；用户仍可直接访问 URL。
- `keep_alive` 进入 `meta.keepAlive`（`generate-menus.ts:188`），是否真正缓存由 Vben 的 keep-alive 包装决定（`frontend/packages/effects/access/src/accessible.ts:115-139`，按路由 `name` 重新包装组件）。
- 外链菜单的 `path` 用 `menu.id` 而非真实 URL（`generate-menus.ts:135`），点击行为由 `meta.link`/`meta.iframeSrc` 决定。

---

## 6. 错误码

### 6.1 编码结构

- 10 位、四段：`1-XXX-XXX-XXX`。说明见 `backend/yudao-framework/yudao-common/src/main/java/cn/iocoder/yudao/framework/common/exception/enums/ServiceErrorCodeRange.java:3-26`：
  - 第 1 段 1 位：类型（1=业务异常）；
  - 第 2 段 3 位：系统/模块大类；
  - 第 3 段 3 位：模块内子模块；
  - 第 4 段 3 位：模块内自增错误码。
- 全局码 `0-999` 保留：`backend/yudao-framework/yudao-common/.../enums/GlobalErrorCodeConstants.java:7`；常用值 `SUCCESS=0`（`:17`）、`BAD_REQUEST=400`（`:21`）、`UNAUTHORIZED=401`（`:22`）、`FORBIDDEN=403`（`:23`）、`INTERNAL_SERVER_ERROR=500`（`:31`）、`DEMO_DENY=901`（`:37`）、`UNKNOWN=999`（`:39`）。
- 已声明区段：`ServiceErrorCodeRange.java:32-46`：infra `1-001`、system `1-002`、report `1-003`、member `1-004`、mp `1-006`、pay `1-007`、bpm `1-009`、product `1-008`、trade `1-011`、promotion `1-013`、crm `1-020`、ai `1-022`。
- 注意：`1-005`（member 与 mp 之间）、`1-010`（bpm 与 trade 之间）、`1-012`（trade 与 promotion 之间）、`1-014 ~ 1-019`、`1-021`、`1-023` 之后均**未在 `ServiceErrorCodeRange` 声明**，可选但要先在该类补注释占位，避免团队内撞车。

### 6.2 system 模块实际分段

`backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/enums/ErrorCodeConstants.java`（全段 `1-002-000-000 ~ 1-002-999-999`）：

| 子段 | 模块 | 行号 |
| --- | --- | --- |
| `000` | auth 登录 | `:13-20` |
| `001` | menu | `:23-29` |
| `002` | role | `:32-37` |
| `003` | user | `:39-52` |
| `004` | dept | `:54-62` |
| `005` | post | `:64-68` |
| `006` | dict type | `:70-75` |
| `007` | dict data | `:77-80` |
| `008` | notice | `:82-83` |
| `011-014` | sms | `:85-108` |
| `015` | tenant | `:110-116` |
| `016` | tenant package | `:118-122` |
| `018` | social | `:124-135` |
| `020-022` | oauth2 | `:137-153` |
| `023-025` | mail | `:155-165` |
| `026/028` | notify | `:167-174` |

### 6.3 ERP 模块实际分段（参考仓）

`_ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/enums/ErrorCodeConstants.java:8` 明确声明“erp 系统，使用 `1-030-000-000` 段”。实际子段：

| 子段 | 模块 | 行号 |
| --- | --- | --- |
| `100` | 供应商 | `:12-14` |
| `101` | 采购订单 | `:16-27` |
| `102` | 采购入库 | `:29-38` |
| `103` | 采购退货 | `:40-49` |
| `200` | 客户（**值写成 `1_020_200_xxx`**） | `:51-53` |
| `201` | 销售订单（值写成 `1_020_201_xxx`） | `:55-66` |
| `202` | 销售出库（值写成 `1_020_202_xxx`） | `:68-77` |
| `203` | 销售退货（值写成 `1_020_203_xxx`） | `:79-88` |
| `400` | 仓库 | `:90-92` |
| `401` | 其它入库 | `:94-100` |
| `402` | 其它出库 | `:102-108` |
| `402`（注释写 403） | 库存调拨（值 `1_030_402_xxx`，与其它出库**撞码**） | `:110-116` |
| `403` | 库存盘点 | `:118-124` |
| `404` | 产品库存 | `:126-128` |
| `500` | 产品 | `:130-141` |
| `501` | 产品分类（其中 `:151` 使用 `1_030_502_002`） | `:143-151` |
| `502` | 产品单位 | `:152-155` |
| `600` | 结算账户 | `:157-159` |
| `601` | 付款单 | `:161-167` |
| `602` | 收款单 | `:169-175` |

已知问题（不要模仿）：`:52-88` 销售链路误用了 `1_020`（crm 段）而不是 `1_030`；`:110-116` 库存调拨与其它出库都用了 `1_030_402_xxx`；`:151` 产品分类用了 `1_030_502_002` 与产品单位撞码。

### 6.4 新模块推荐区段

- ERP 已占 `1-030`，system 占 `1-002`，crm 占 `1-020`。**推荐新模块使用 `1-031-000-000` 起**（即 `1_031_XXX_XXX`），这是最不容易与现有代码冲突、且延续现有编号习惯的选择。
- 若要与 `ServiceErrorCodeRange` 的“已声明区”严格对齐，也可选未声明的 `1-014 ~ 1-019`、`1-021`、`1-023`；选定后应先在 `backend/yudao-framework/yudao-common/src/main/java/cn/iocoder/yudao/framework/common/exception/enums/ServiceErrorCodeRange.java:32-46` 补一行注释占位。
- 段内约定：第 3 段按业务子域分配（`000` 保留给通用/认证，`100/200/...` 按聚合根），第 4 段从 `000` 自增；同一业务对象的“不存在/已审核/单号生成失败”等放在同一子段。
- 不要复用 `1-020`（crm）和 `1-030`（erp）；不要使用 `0-999`（全局保留，`GlobalErrorCodeConstants.java:7`）。
