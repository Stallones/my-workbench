# ERP 接入 mini 单体：依赖与配置事实

侦察基线：`backend` = yudao-boot-mini `master-jdk17`（`b3eedb5`），ERP 源码来自 `_ref/ruoyi-vue-pro` 同 2026.10 线（`4db71a7`）。版本对齐见 `docs/upstream.md:5-16`。

以下路径除非特别说明，均相对项目根 `/home/marcus/project/my-workbench`。ERP 源文件在 `_ref/ruoyi-vue-pro/yudao-module-erp/`，复制到 `backend/yudao-module-erp/` 后行号不变。

## 1. 依赖图

### 1.1 直接依赖

| 起点 | 依赖 | 证据（file:line） |
|---|---|---|
| erp | `yudao-module-system` | `_ref/ruoyi-vue-pro/yudao-module-erp/pom.xml:21-25` |
| erp | `yudao-spring-boot-starter-web` | 同上 `:30-33` |
| erp | `yudao-spring-boot-starter-security` | 同上 `:35-38` |
| erp | `yudao-spring-boot-starter-mybatis` | 同上 `:41-44` |
| erp | `yudao-spring-boot-starter-redis` | 同上 `:46-49` |
| erp | `yudao-spring-boot-starter-excel` | 同上 `:52-55` |
| erp | `yudao-spring-boot-starter-test`（mini 缺失，见 2.5） | 同上 `:58-61` |
| system | `yudao-module-infra` | `backend/yudao-module-system/pom.xml:21-25` |
| system | `biz-data-permission` | 同上 `:28-31` |
| system | `biz-tenant` | 同上 `:32-35` |
| system | `biz-ip` | 同上 `:36-39` |
| system | `security` | 同上 `:42-45` |
| system | `spring-boot-starter-validation` | 同上 `:47-50` |
| system | `mybatis` | 同上 `:53-56` |
| system | `redis` | 同上 `:58-61` |
| system | `job` | 同上 `:64-67` |
| system | `mq` | 同上 `:70-73` |
| system | `excel` | 同上 `:76-79` |
| system | 邮件 / JustAuth / 微信 / 验证码 / hutool-extra | 同上 `:81-113` |
| infra | biz-tenant、security、websocket、mybatis、redis、job、mq、excel、monitor 等 | `backend/yudao-module-infra/pom.xml:21-111` |
| server | `yudao-module-system` | `backend/yudao-server/pom.xml:24-28` |
| server | `yudao-module-infra` | 同上 `:29-33` |
| server | `yudao-module-erp`（当前注释） | 同上 `:97-102` |

因此实际传递链是：

```text
yudao-server
├── yudao-module-system ──> yudao-module-infra
├── yudao-module-infra
└── (待启用) yudao-module-erp
    ├── yudao-module-system ──> yudao-module-infra
    ├── starter-web
    ├── starter-security ──> starter-web（security 依赖 web）
    ├── starter-mybatis
    ├── starter-redis
    ├── starter-excel
    └── starter-test (mini 中不存在)
```

ERP 本身不声明 infra，但 `system` 在 POM 与源码里都依赖 infra：`backend/yudao-module-system/pom.xml:21-25`，源码示例 `backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/service/user/AdminUserServiceImpl.java:17`（`ConfigApi`）。所以 infra 会随 system 传递进入 ERP，**不需要**在 ERP POM 里重复声明。

### 1.2 各 starter 的作用与是否传递引入 infra/mall

结论先行：**所有 framework starter 的 POM 都没有任何 `yudao-module-*` 依赖**。对 `backend/yudao-framework/*/pom.xml` 执行 `grep -c "yudao-module"`，14 个 POM 全部为 `0`。infra 只由 module 级依赖（system -> infra）带入；mall/bpm/pay/crm 等完全不在依赖图中。

| starter / 组件 | 作用 | 关键依赖（file:line） | 传递 module |
|---|---|---|---|
| `yudao-common`（非 starter） | 通用 POJO、异常、工具、枚举、校验注解；ERP 的 `CommonResult/PageParam/BeanUtils` 等来源 | `backend/yudao-framework/yudao-common/pom.xml:127-144`（hutool、TTL、fastjson、easy-trans-anno） | 无 |
| `starter-web` | MVC、Jackson、Swagger/Knife4j、XSS、API 加密、访问日志、Banner | `.../yudao-spring-boot-starter-web/pom.xml:20-65`；自动配置 `.../src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports:1-7` | 无；被 security 依赖 |
| `starter-security` | Spring Security、登录过滤器、`@ss` 权限、操作日志 | `.../yudao-spring-boot-starter-security/pom.xml:23-60`（`:35-36` 依赖 web） | 无 |
| `starter-mybatis` | MyBatis-Plus、Druid、动态数据源、MPJ 联表、Easy-Trans、`@MapperScan` | `.../yudao-spring-boot-starter-mybatis/pom.xml:20-106` | 无 |
| `starter-redis` | Redisson + Spring Cache + RedisTemplate | `.../yudao-spring-boot-starter-redis/pom.xml:20-41` | 无 |
| `starter-excel` | Fesod 导入导出、`@DictFormat` 字典转换 | `.../yudao-spring-boot-starter-excel/pom.xml:20-63` | 无 |
| `starter-job` | Quartz 定时任务 | `.../yudao-spring-boot-starter-job/pom.xml:23-36` | 无 |
| `starter-mq` | Redis MQ，Kafka/Rabbit/RocketMQ 可选 | `.../yudao-spring-boot-starter-mq/pom.xml:21-39` | 无 |
| `starter-monitor` | AOP、OpenTelemetry/SkyWalking、Prometheus、Admin Client | `.../yudao-spring-boot-starter-monitor/pom.xml:20-75` | 无 |
| `starter-protection` | 幂等、限流、分布式锁（lock4j） | `.../yudao-spring-boot-starter-protection/pom.xml:21-36` | 无 |
| `starter-websocket` | WebSocket + MQ + 租户上下文 | `.../yudao-spring-boot-starter-websocket/pom.xml:20-68` | 无 |
| `starter-biz-tenant` | 多租户上下文、SQL 租户拦截、租户缓存/MQ/Job | `.../yudao-spring-boot-starter-biz-tenant/pom.xml:20-72` | 无 |
| `starter-biz-data-permission` | 部门/自定义数据权限 | `.../yudao-spring-boot-starter-biz-data-permission/pom.xml:20-34` | 无 |
| `starter-biz-ip` | IP 归属地（ip2region） | `.../yudao-spring-boot-starter-biz-ip/pom.xml:25-43` | 无 |
| `starter-test`（mini 缺失） | 单元测试基类、断言、H2、jedis-mock、podam | `_ref/ruoyi-vue-pro/yudao-framework/yudao-spring-boot-starter-test/pom.xml:19-58` | 无 |

ERP 主源码真正用到的 framework 包只有：`framework.common.*`、`framework.mybatis.core.*`、`framework.excel.core.*`、`framework.apilog.core.*`、`framework.swagger.config.*`（`grep -rh '^import cn.iocoder.yudao.framework'` 的唯一包根）。其中 `apilog` 和 `swagger` 都在 `starter-web` 内（`backend/yudao-framework/yudao-spring-boot-starter-web/src/main/java/cn/iocoder/yudao/framework/apilog/core/annotation/ApiAccessLog.java`、`.../framework/swagger/config/YudaoSwaggerAutoConfiguration.java`），不需要额外 starter。

### 1.3 grep 证明 ERP 不 import infra / mall 等

在 `_ref/ruoyi-vue-pro/yudao-module-erp/src/main/java`（216 个主源码文件）执行：

```text
import cn.iocoder.yudao.module.infra                         -> 0 文件
import cn.iocoder.yudao.module.mall|product|promotion|trade|statistics -> 0 文件
import cn.iocoder.yudao.module.bpm                           -> 0 文件
import cn.iocoder.yudao.module.pay                           -> 0 文件
```

ERP 只 import system，共 37 行、24 个文件：

```text
19  import cn.iocoder.yudao.module.system.api.user.AdminUserApi
13  import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO
 5  import cn.iocoder.yudao.module.system.enums.DictTypeConstants
```

示例：`_ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/controller/admin/stock/ErpStockMoveController.java:21-22`、`.../service/sale/ErpSaleOrderServiceImpl.java:19`、`.../controller/admin/stock/vo/warehouse/ErpWarehouseRespVO.java:5`。

兼容性核对：把 ERP 主源码所有 `import cn.iocoder.yudao.framework.*` 和 `import cn.iocoder.yudao.module.system.*` 逐条映射到 mini 的对应 `.java` 文件，**missing_total=0**。`AdminUserApi.getUserMap` 是默认方法（`backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/api/user/AdminUserApi.java:89-95`），`validateUser` 在 `:105`；实现类为 `@Service`（`.../AdminUserApiImpl.java:28-29`）。ERP 没有 `module.erp.api` 子包（`find ... -type d -name api` 为空），不会反向被其他模块依赖。

## 2. 精确接入点

### 2.1 复制目标

`backend/yudao-module-erp` 当前不存在（`ls` 报 `No such file or directory`）。需要从 `_ref/ruoyi-vue-pro/yudao-module-erp` 整体复制：216 个 `src/main/java` 文件、2 个 mapper XML、5 个测试类。复制后父 POM 默认相对路径 `../pom.xml` 正好指向 `backend/pom.xml`，`revision` 与主仓同为 `2026.10-SNAPSHOT`（`backend/pom.xml:44`，`_ref/ruoyi-vue-pro/yudao-dependencies/pom.xml:17`）。

### 2.2 根 POM modules

`backend/pom.xml:10-37` 是 `<modules>`。ERP 已有一行注释：

```xml
<!--        <module>yudao-module-erp</module>-->   <!-- backend/pom.xml:25 -->
```

最小改动就是删除该行注释。位置在 `yudao-module-infra`（`:17`）之后、`iot`（`:26`）之前即可；Maven reactor 不依赖书写顺序，但建议保持现有顺序，直接启用第 25 行。

### 2.3 yudao-server POM 依赖块

`backend/yudao-server/pom.xml:97-102` 已给出完整注释块：

```xml
<!-- ERP 相关模块。默认注释，保证编译速度 -->
<!--        <dependency>-->
<!--            <groupId>cn.iocoder.boot</groupId>-->
<!--            <artifactId>yudao-module-erp</artifactId>-->
<!--            <version>${revision}</version>-->
<!--        </dependency>-->
```

删除注释即可。**必须保留 `<version>${revision}</version>`**（原因见 2.4）。system/infra 已在 `:24-33` 引入，不需要再改。

### 2.4 是否需要 dependencyManagement

- 根 POM 只 import 了 `yudao-dependencies` BOM：`backend/pom.xml:59-69`。
- BOM 的 `<dependencyManagement>` 范围是 `backend/yudao-dependencies/pom.xml:91-751`；在其中 `grep "yudao-module"` 结果为 **0**，即 BOM **不管理任何 module 版本**。所以 server 对 ERP 的依赖必须自己写 `${revision}`，不能省略版本。
- ERP 对 system 的依赖也显式写了版本：`_ref/ruoyi-vue-pro/yudao-module-erp/pom.xml:22-25`。
- ERP 用到的 starter 版本由 BOM 管理：web `backend/yudao-dependencies/pom.xml:161-162`、security `:167-168`、mybatis `:197-198`、redis `:272-273`、excel `:451-452`。因此 ERP POM 中这些 starter 不写版本是正确的。
- 结论：只做 ERP 主路径接入时，**不需要**往 `yudao-dependencies` 增加 `dependencyManagement`，也不需要给根 POM 增加 ERP 的版本管理；server 依赖块写 `${revision}` 即可。

### 2.5 必须先处理的 test starter 缺口

`yudao-module-erp` 声明了 `yudao-spring-boot-starter-test`（`_ref/ruoyi-vue-pro/yudao-module-erp/pom.xml:58-61`，无 `scope`、无版本），但 mini 后端没有这个 artifact：

- mini 的 framework modules 只有 14 个，`backend/yudao-framework/pom.xml:12-30`，没有 `yudao-spring-boot-starter-test`；主仓对应位置在 `_ref/ruoyi-vue-pro/yudao-framework/pom.xml:26`。
- mini 的 BOM 也没有该 artifact：`backend/yudao-dependencies/pom.xml:91-751` 中 `grep "yudao-spring-boot-starter-test"` 为 0；主仓在 `_ref/ruoyi-vue-pro/yudao-dependencies/pom.xml:423-424` 管理它。
- mini 也缺少 `mockito-inline`、`spring-boot-starter-test` 的 BOM 条目（主仓 `_ref/ruoyi-vue-pro/yudao-dependencies/pom.xml:428-443`）；`jedis-mock`/`podam` 的版本属性与条目是有的（`backend/yudao-dependencies/pom.xml:46-47`、`:418-426`）。

后果：只要 ERP POM 保留该依赖，Maven 在依赖解析阶段就会失败，`-DskipTests` 也救不了；即使去掉依赖，5 个测试类仍 import `cn.iocoder.yudao.framework.test.*`（例如 `_ref/ruoyi-vue-pro/yudao-module-erp/src/test/java/cn/iocoder/yudao/module/erp/service/sale/ErpSaleOrderServiceImplTest.java:3,19,31`），测试编译仍会失败。

两个可执行方案：

1. **推荐（最小）**：删除 ERP POM `:57-61` 的 test 依赖，并且不复制 `src/test`（或构建时用 `-Dmaven.test.skip=true` 跳过测试编译）。这样 Main 源码不需要任何改动。
2. **保留测试**：复制 `_ref/ruoyi-vue-pro/yudao-framework/yudao-spring-boot-starter-test` 到 `backend/yudao-framework/`，在 `backend/yudao-framework/pom.xml:25` 后加 `<module>yudao-spring-boot-starter-test</module>`；同时在 `backend/yudao-dependencies/pom.xml` 增加 starter-test、`mockito-inline`、`spring-boot-starter-test` 的 BOM 条目（可照抄主仓 `:421-443`）。成本明显更高。

## 3. 组件扫描与自动配置

### 3.1 启动类扫描

`backend/yudao-server/src/main/java/cn/iocoder/yudao/server/YudaoServerApplication.java:16`：

```java
@SpringBootApplication(scanBasePackages = {"${yudao.info.base-package}.server", "${yudao.info.base-package}.module"})
```

`backend/yudao-server/src/main/resources/application.yaml:278-281`：

```yaml
yudao:
  info:
    version: 1.0.0
    base-package: cn.iocoder.yudao
```

所以扫描根实际为 `cn.iocoder.yudao.server` 和 `cn.iocoder.yudao.module`，**天然覆盖 `cn.iocoder.yudao.module.erp`**，不需要改启动类。

ERP 侧需要被扫描的组件：

- 唯一 `@Configuration`：`ErpWebConfiguration`（`_ref/.../erp/framework/web/config/ErpWebConfiguration.java:13-22`），位于 `module.erp.framework.web.config`，被扫描。
- 23 个 `@RestController`，包名均为 `cn.iocoder.yudao.module.erp.controller.admin.*`。
- 35 个 `@Mapper` 接口，由下面的 `@MapperScan` 扫描，不依赖组件扫描。

### 3.2 Mapper 扫描、type aliases、mapper-locations

- `@MapperScan`：`backend/yudao-framework/yudao-spring-boot-starter-mybatis/src/main/java/cn/iocoder/yudao/framework/mybatis/config/YudaoMybatisAutoConfiguration.java:41-43`：

```java
@MapperScan(value = "${yudao.info.base-package}", annotationClass = Mapper.class,
        lazyInitialization = "${mybatis.lazy-initialization:false}")
```

`${yudao.info.base-package}` = `cn.iocoder.yudao`，ERP 的 35 个 `@Mapper` 全部覆盖。

- `type-aliases-package`：`backend/yudao-server/src/main/resources/application.yaml:79`：

```yaml
type-aliases-package: ${yudao.info.base-package}.module.*.dal.dataobject
```

ERP DO 位于 `cn.iocoder.yudao.module.erp.dal.dataobject.*`（33 个 DO 均 `extends BaseDO`，例：`_ref/.../erp/dal/dataobject/product/ErpProductDO.java:24`），模式匹配，覆盖。

- `mapper-locations`：整个 mini 后端 `grep "mapper-locations\|mapperLocations"` 为 0，即未显式配置。MyBatis-Plus 默认值是 `classpath*:/mapper/**/*.xml`（BOM 指定 MP `3.5.17`，`backend/yudao-dependencies/pom.xml:28`；本机用 `javap -c` 验证 `mybatis-plus-spring-boot-autoconfigure:3.5.16` 的默认常量一致）。ERP 的 XML 位于 `src/main/resources/mapper/statistics/`，且 `classpath*:` 会扫描依赖 jar，**能够覆盖**：
  - `_ref/.../erp/src/main/resources/mapper/statistics/ErpSaleStatisticsMapper.xml:3`
  - `_ref/.../erp/src/main/resources/mapper/statistics/ErpPurchaseStatisticsMapper.xml:3`

XML 中通过 OGNL 引用了 `TenantContextHolder` 和 `SqlDialectUtils`（`ErpSaleStatisticsMapper.xml:13-15,29`），这两个类分别来自 `biz-tenant` 与 `starter-mybatis`；ERP 经 system 传递获得 `biz-tenant`，自身直接依赖 `starter-mybatis`，类路径满足。

### 3.3 ERP 自带自动配置

ERP 的 `src/main/resources` 只有两个 mapper XML（`find ... -type f` 计数为 2）；不存在 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`，不存在 `META-INF/spring.factories`，也没有 `spring-configuration-metadata.json`。因此 ERP **没有自带自动配置**，只需要组件扫描 + `ErpWebConfiguration`。

对照 mini 现有自动配置（`AutoConfiguration.imports`）：

- web：`backend/yudao-framework/yudao-spring-boot-starter-web/src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports:1-7`（API 日志、Jackson、Swagger、Web、XSS、Banner、API 加密）。
- security：`.../yudao-spring-boot-starter-security/.../AutoConfiguration.imports:1-3`。
- mybatis：`.../yudao-spring-boot-starter-mybatis/.../AutoConfiguration.imports:1-3`；另有 `.../META-INF/spring.factories:1-2` 注册 `IdTypeEnvironmentPostProcessor`。
- redis：`.../yudao-spring-boot-starter-redis/.../AutoConfiguration.imports:1-2`。
- tenant：`.../yudao-spring-boot-starter-biz-tenant/.../AutoConfiguration.imports:1`；`.../META-INF/spring.factories:1-2`。
- excel：`.../yudao-spring-boot-starter-excel/.../AutoConfiguration.imports:1`。

## 4. application.yaml 中与 ERP 相关或会冲突的配置

### 4.1 profile 与激活文件

- `backend/yudao-server/src/main/resources/application.yaml:5-6`：`spring.profiles.active: local`。
- 因此默认加载 `application-local.yaml`；`application-dev.yaml` 不会生效，除非显式 `--spring.profiles.active=dev`。
- 两者数据库同名（`ruoyi-vue-pro`）：local `application-local.yaml:49-52`，dev `application-dev.yaml:49-52`。

### 4.2 mybatis / mybatis-plus

- `application.yaml:67-81`：`map-underscore-to-camel-case`、`id-type: NONE`、逻辑删除、`type-aliases-package`（`:79`）、加密器（`:81`）。ERP 的 BaseDO 逻辑删除字段能直接工作；无需改。
- local 日志已显式包含 ERP：`application-local.yaml:203` `cn.iocoder.yudao.module.erp.dal.mysql: debug`，无需新增。
- `mapper-locations` 未配置，依赖 MP 默认值（见 3.2）。

### 4.3 tenant（最大冲突点）

现状：

- `application.yaml:329-346` 是 `yudao.tenant`；`:330` `enable: true`；`:336` `ignore-tables:` 为空；`:337` `ignore-caches` 列出若干系统缓存。
- 自动配置开关：`backend/yudao-framework/yudao-spring-boot-starter-biz-tenant/src/main/java/cn/iocoder/yudao/framework/tenant/config/YudaoTenantAutoConfiguration.java:53`（`@ConditionalOnProperty(prefix="yudao.tenant", value="enable", matchIfMissing=true)`）。
- 拦截逻辑：`.../tenant/core/db/TenantDatabaseInterceptor.java:68-80`。关键事实：
  - 只有实体 `extends TenantBaseDO` 才返回 `false`（不忽略）；
  - 否则只有实体类带 `@TenantIgnore` 才返回 `true`（忽略）；
  - **`extends BaseDO` 本身不会让表被忽略**。ERP 33 个 DO 全部是 `BaseDO`，且源码中没有任何 `@TenantIgnore`（`grep -rn "TenantIgnore" erp/src/main/java` 为 0）。
- `TenantProperties.java:44-48` 的注释明确写着：“默认所有表都开启多租户，所以记得添加对应的 tenant_id 字段”。

因此只要 `yudao.tenant.enable=true`，ERP 的 `erp_*` 表会被拼接 `tenant_id` 条件/列。ERP 自己的统计 XML 也手工引用了 `tenant_id`（`ErpSaleStatisticsMapper.xml:13-15`、`ErpPurchaseStatisticsMapper.xml:13-15`），说明官方 ERP DDL 预期有该列。接入时必须二选一：

1. 确认 ERP DDL 所有 `erp_*` 表都有 `tenant_id`（与官方 DDL 一致），保持现状；
2. 若使用不含 `tenant_id` 的 ERP DDL：在 `application.yaml:336` 的 `ignore-tables` 下逐个加入 `erp_*` 表（或直接 `yudao.tenant.enable: false`，但会影响 system/infra 的多租户行为）。

注意：`docs/upstream.md:29` 仅依据“DO extends BaseDO”推断“ERP 表不含 tenant_id”，该推断不充分；按 `TenantDatabaseInterceptor.java:68-80`，BaseDO 并不等于忽略租户。此项必须以实际 ERP DDL 为准。

### 4.4 security

- `application.yaml:290-292` 仅放行 `/admin-api/mp/open/**`；ERP 接口默认需要登录。
- `application-local.yaml:249-250`：`yudao.security.mock-enable: true`，本地可用 mock 登录；不影响 ERP。
- ERP 有 136 处 `@PreAuthorize("@ss.hasPermission('erp:...')")`，例如 `_ref/.../erp/controller/admin/product/ErpProductController.java:43,50,59,68`。接口能否访问取决于 `system_menu`/`system_role_menu` 权限数据，不是 yaml 配置项。
- 仓库 SQL 已包含 ERP 菜单与按钮种子：ERP 根菜单 `id=597` 在 `_ref/ruoyi-vue-pro/sql/mysql/ruoyi-vue-pro.sql:3838`，权限按钮从 `:3840` 起；字典 `erp_stock_record_biz_type`/`erp_audit_status` 在 `:865-886`、`:2710-2711`。无需另建。

### 4.5 swagger / knife4j

- `application.yaml:41-48` springdoc 开启，`:50-53` knife4j 开启。
- ERP 的 `ErpWebConfiguration.java:19-22` 注册 `GroupedOpenApi erpGroupedOpenApi()`，内部调用 `YudaoSwaggerAutoConfiguration.buildGroupedOpenApi("erp")`（`backend/yudao-framework/yudao-spring-boot-starter-web/src/main/java/cn/iocoder/yudao/framework/swagger/config/YudaoSwaggerAutoConfiguration.java:125-128`），匹配 `/admin-api/erp/**`。无需改配置。

### 4.6 codegen

- `application.yaml:321-328`；`:322` `base-package: ${yudao.info.base-package}`，即 `cn.iocoder.yudao`，与 ERP 包名一致；`:323` `db-schemas` 指向 `spring.datasource.dynamic.datasource.master.name`。
- ERP 运行不依赖 codegen；无需改。若用代码生成器生成 ERP 表代码，包路径可落在 `cn.iocoder.yudao.module.<module>`，现有配置适用。

### 4.7 easy-trans

- `application.yaml:98-99`：`is-enable-global: false`。
- ERP 主源码没有 `import org.dromara.easytrans.*`（grep 0），只通过 `BaseDO implements TransPojo` 被动引入（`backend/yudao-framework/yudao-spring-boot-starter-mybatis/src/main/java/cn/iocoder/yudao/framework/mybatis/core/dataobject/BaseDO.java:24`；`yudao-common` 引入 `easy-trans-anno` 见 `.../yudao-common/pom.xml:141-144`）。全局关闭对 ERP 无影响。

### 4.8 redis

- `application.yaml:90-95` 禁用 Spring Data Redis Repository；local 连接 `application-local.yaml:93-99`（127.0.0.1:6379 db0）；dev `application-dev.yaml:77-83`。
- ERP 的订单号生成器依赖 Redis：`_ref/.../erp/dal/redis/no/ErpNoRedisDAO.java:7,77,90-92`（`StringRedisTemplate.opsForValue().increment` + `expire`）。启动 ERP 后 Redis 必须可用，否则新增采购/销售/库存等单据会失败。

### 4.9 datasource

- local：`application-local.yaml:32-73`；`:32` dynamic，`:47` `primary: master`，`:49-68` master（MySQL `ruoyi-vue-pro`），`:69-73` slave。
- dev：`application-dev.yaml:32-57`；`:49-52` master，`:53-57` slave。
- ERP 源码没有 `@DataSource`（grep 0），全部走默认 master；不需要额外数据源配置。
- ERP 表 DDL 不在主仓 SQL 内（`find _ref/ruoyi-vue-pro -iname '*.sql' | grep -i erp` 为 0；`docs/upstream.md:30` 也确认 `CREATE TABLE erp_` 计数为 0）。需要另行提供/导入 ERP 建表 SQL，否则接口会在运行期报表不存在；菜单与字典种子已在内（见 4.4）。

### 4.10 其他

- `application.yaml:9` `spring.main.allow-circular-references: true`，对 ERP 这类三层架构的循环依赖有帮助，无需改。
- `backend/yudao-server/src/main/java/cn/iocoder/yudao/server/controller/DefaultController.java:55-59` 仍有 `/admin-api/erp/**` 的 404 兜底。启用 ERP 后，Spring 会优先匹配 ERP 的具体路径；该兜底只影响未实现的 `/admin-api/erp/**` 子路径，不阻塞启动。可按需清理，但不是必须。
- `controller.admin` 路径前缀由 `WebProperties` 配置：`backend/yudao-framework/yudao-spring-boot-starter-web/src/main/java/cn/iocoder/yudao/framework/web/config/WebProperties.java:24`（`/admin-api`，`**.controller.admin.**`），应用逻辑在 `YudaoWebAutoConfiguration.java:53`；ERP 控制器包名匹配，自动获得 `/admin-api` 前缀。

## 5. 构建命令与 JDK / Spring Boot 版本约束

### 5.1 版本事实

| 项 | 值 | 证据 |
|---|---|---|
| revision | `2026.10-SNAPSHOT` | `backend/pom.xml:44`；`backend/yudao-dependencies/pom.xml:17` |
| Java | `17` | `backend/pom.xml:46-48` |
| Spring Boot | `3.5.15` | `backend/pom.xml:54`；`backend/yudao-dependencies/pom.xml:20` |
| Lombok | `1.18.48` | `backend/pom.xml:53` |
| MapStruct | `1.7.0.Beta2` | `backend/pom.xml:55` |
| maven-compiler-plugin | `3.14.0` | `backend/pom.xml:50` |
| MyBatis-Plus | `3.5.17` | `backend/yudao-dependencies/pom.xml:28` |
| Druid | `1.2.28` | `backend/yudao-dependencies/pom.xml:26` |
| dynamic-datasource | `4.6.0` | `backend/yudao-dependencies/pom.xml:30` |
| easy-trans | `3.1.8` | `backend/yudao-dependencies/pom.xml:31` |
| Redisson | `4.8.0` | `backend/yudao-dependencies/pom.xml:32` |
| springdoc / knife4j | `2.8.17` / `4.5.0` | `backend/yudao-dependencies/pom.xml:23-24` |

本机：JDK `21.0.12`（Oracle，`/opt/jdk-21`），Maven `3.9.16`。

### 5.2 命令

完成 2.2、2.3、2.5 的 POM 处理后：

```bash
# 只构建 ERP 及依赖（需先把 ERP 加入根 modules）
mvn -f /home/marcus/project/my-workbench/backend/pom.xml -pl yudao-module-erp -am -Dmaven.test.skip=true clean package

# 全量构建（推荐首次执行）
mvn -f /home/marcus/project/my-workbench/backend/pom.xml -Dmaven.test.skip=true clean install

# 运行
java -jar /home/marcus/project/my-workbench/backend/yudao-server/target/yudao-server.jar --spring.profiles.active=local
```

说明：`-Dmaven.test.skip=true` 同时跳过测试编译，适合“删除 test 依赖 + 不复制 src/test”的最小方案；若保留测试，改用 `-DskipTests` 只跳过运行、仍需能编译测试。

### 5.3 JDK 21 编译 target 17 的风险

- `backend/pom.xml:46-48` 只设置 `maven.compiler.source/target=17`，没有设置 `maven.compiler.release`，也没有 `--release 17`。
- 用 JDK 21 的 `javac` 以 `-source 17 -target 17` 编译时，字节码版本是 17，但**类型检查仍针对 JDK 21 的 API**。如果代码误用了 JDK 18-21 才有的 API，编译不会报错，部署到 JDK 17 运行时会 `NoSuchMethodError`。当前本机运行环境也是 JDK 21，因此本地启动不受影响；但 `master-jdk17` 的部署目标应视为 JDK 17。
- 建议：构建时 `JAVA_HOME=/opt/jdk-17`；或在 POM 中增加 `maven.compiler.release=17` 以强制 API 兼容性（这是构建配置改动，不是业务代码改动）。
- Spring Boot `3.5.15` 支持 Java 17+，JDK 21 可正常编译/运行。
- Lombok `1.18.48`、MapStruct `1.7.0.Beta2`、`lombok-mapstruct-binding 0.2.0`（`backend/pom.xml:82-105`）均支持 JDK 21 注解处理；如遇 `No property named ...` 一类 MapStruct 增量编译问题，先 `clean` 再构建。
- 本机 `~/.m2` 目前只缓存了 MyBatis-Plus `3.5.16`，而 BOM 要求 `3.5.17`（`backend/yudao-dependencies/pom.xml:28`），首次构建需要联网下载；这不是代码风险，但离线构建会失败。

## 6. 必须先改的核心代码清单

**无。ERP 的 Java 主源码不需要任何改动；补齐下述 POM/配置后即可编译，补齐 ERP 建表 SQL 后即可运行。**

依据：

- ERP 216 个主源码文件对 `cn.iocoder.yudao.framework.*` 与 `cn.iocoder.yudao.module.system.*` 的 import，逐条在 mini 后端中都能找到对应类，`missing_total=0`。
- ERP 用到的 `AdminUserApi` / `AdminUserRespDTO` / `DictTypeConstants.COMMON_STATUS` 在 mini system 模块均存在（`AdminUserApi.java:17-114`、`AdminUserRespDTO.java:14-56`、`DictTypeConstants.java:11`）。
- ERP 没有自己的自动配置、没有 `erp.api` 对外 API 包，不需要适配 Spring Boot 或 Maven 插件。

但以下**非 Java 源码**改动是接入前必须完成的：

1. 复制 `_ref/ruoyi-vue-pro/yudao-module-erp` 到 `backend/yudao-module-erp`。
2. 启用 `backend/pom.xml:25` 的 `<module>yudao-module-erp</module>`。
3. 启用 `backend/yudao-server/pom.xml:97-102` 的依赖块（保留 `${revision}`）。
4. 处理 test starter：删除 `backend/yudao-module-erp/pom.xml:58-61` 且不复制 `src/test`（最小方案），或补齐 `yudao-spring-boot-starter-test` 模块与 BOM（完整方案）。
5. 根据 ERP DDL 决定租户配置：若 `erp_*` 表无 `tenant_id`，在 `application.yaml:336` 的 `ignore-tables` 中忽略全部 ERP 表，或关闭 `yudao.tenant.enable`；若 DDL 含 `tenant_id`，保持现状。
6. 准备 ERP 建表 SQL（仓库 SQL 只有菜单/字典种子，无 `CREATE TABLE erp_`），并确保 `erp:*` 权限已分配给目标角色。
