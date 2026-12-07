# my-workbench 技术方案（plan）

- 版本：v1.0
- 编写日期：2026-11-15
- 基线：mini `b3eedb523fe85270c342d22e7d4f376e6f77b111`；主仓 `4db71a7d9a5a394cb8c0ead2fb38ff6c1f9ec2a1`；前端 `9c86ca4c05a2333100fbc7615c155e504149fb16`（`docs/upstream.md:5-9`，本次已用 `git rev-parse HEAD` 复核）
- 约束优先级：**用户在阶段一问答中的答复（`docs/decision-log.md` D-001 ～ D-006）为最高优先级**。原始 brief 里的默认值（“单用户 / 关闭数据权限”）已被 D-003 覆盖为「**多用户 + 关闭多租户 + 数据权限机制保留但只对 system 内置表生效**」；后文一律以 D-003 为准。
- 证据规则：本文所有结论尽量引用 `文件:行号` 或 `docs/_notes/*.md` 的笔记小节；无法从源码或公开种子证实的，标 `TODO`，不编造官方 ERP DDL。

---

## 1. 目标与范围

### 1.1 目标

在 yudao-boot-mini 单体底座上，完成以下闭环：

1. **只启用上游业务模块 system / infra / erp**，保持单体 `yudao-server`，不拆微服务、不引入第二个 server（用户硬约束）。
2. 前端固定 Vben5 的 `apps/web-antd`（默认 Ant Design Vue），不混用 `apps/web-ele`（用户硬约束；D-001 同向）。
3. 将主仓 `yudao-module-erp` 源码接入 `backend/`，不改包名/groupId，不全局重命名（用户硬约束；`docs/upstream.md:27-29`）。
4. 多用户（保留登录、角色、菜单、按钮权限）；关闭多租户；数据权限机制保留但对 ERP 不做任何过滤——只有 `AdminUserDO` / `DeptDO` 注册了 customizer；保留 `BaseDO` 的 `creator/create_time/updater/update_time/deleted` 审计字段（D-003；`docs/erp-schema-map.md §0`）。
5. 第三阶段以 **DO / Mapper / 前端反推** 生成 ERP 33 张表的 PostgreSQL DDL 与种子，**不下载、不复制官方 ERP SQL**（用户硬约束；`docs/erp-schema-map.md:5-6`、`docs/_notes/pg-conventions.md §1-§7`）。
6. 完成工作台 v1 空白骨架，验证 Page、路由、菜单、权限、请求链路（`docs/decision-log.md D-006`）。
7. 不升级 Spring Boot / JDK / Vue / Vben / Vite / Node 大版本（用户硬约束；`docs/_notes/backend-platform.md §5.1`、`docs/_notes/frontend-platform.md §1`）。

### 1.2 明确不做什么

| 不做项 | 说明 / 依据 |
|---|---|
| 不启用 pay / bpm / mp / member / mall / crm / ai / iot / mes / wms / im / hrm / cms / fms / pms / oa / eam 等上游业务模块 | 用户硬约束；公开 PG 种子中这些模块的根菜单仍存在，但后端没有对应 Java 模块（`docs/_notes/pg-conventions.md §7`、`docs/_notes/seed-sql.md §5`） |
| 不改全局包名、groupId、artifactId 命名规则 | 用户硬约束；ERP 保持 `cn.iocoder.yudao.module.erp`，新模块用 `cn.iocoder.yudao.module.workbench` |
| 不修改 `yudao-framework` / `yudao-module-system` / `yudao-module-infra` 核心 Java/SQL/配置模板 | 用户硬约束；确需修改的逐条登记到 `docs/local-changes.md`。**例外（D-012，2026-11-17）**：阶段六按官方文档 13 删除多租户，已改动的 framework/system/infra 文件登记在 `docs/local-changes.md` 的「阶段六」表与 `docs/phase6-report.md` §3，仅限删除租户功能及其耦合 |
| 不升级 Spring Boot 3.5.15、JDK target 17、Vue/Vben/Vite/Node 大版本 | 用户硬约束；本机 JDK 21 仅作为运行/编译环境，产物目标仍是 17（`docs/_notes/backend-platform.md §5.3`） |
| 不下载、不复制官方 ERP 建表 SQL | 用户硬约束；两个 checkout 与 PG/MySQL 种子均无 `CREATE TABLE erp_*`（`docs/upstream.md:30`、`docs/_notes/pg-conventions.md §7`） |
| 不在 v1 实现工作台业务功能 | D-006：只做骨架；待办聚合、指标卡、快捷入口等留待需求确认 |
| 不做生产部署、高可用、压测、安全加固、多租户运营 | 本地优先；多用户（D-003）；本文只覆盖开发/验收闭环 |
| 不改官方初始化 SQL 作为“基线” | Flyway 只做 baseline，ERP/workbench 新表与种子走版本化迁移（`docs/decision-log.md D-005`） |
| 不把 MySQL 脚本的 id/上限直接套到 PostgreSQL | PG 是本次选定库；PG 快照与 MySQL 快照的菜单/角色菜单上限不同（`docs/_notes/pg-conventions.md §7`） |

---

## 2. 已核实事实基线

### 2.1 SHA、版本与工具链

| 项 | 已核实值 | 证据 |
|---|---|---|
| 后端底座 | `yudao-boot-mini`，`master-jdk17`，`b3eedb523fe85270c342d22e7d4f376e6f77b111` | `docs/upstream.md:7`；本次 `git -C backend rev-parse HEAD` |
| 主仓（只读参考） | `ruoyi-vue-pro`，`master-jdk17`，`4db71a7d9a5a394cb8c0ead2fb38ff6c1f9ec2a1` | `docs/upstream.md:8`；本次复核 |
| 前端 | `yudao-ui-admin-vben`，`master`，`9c86ca4c05a2333100fbc7615c155e504149fb16` | `docs/upstream.md:9`；本次复核 |
| 后端 revision | `2026.10-SNAPSHOT` | `backend/pom.xml:44`；`docs/_notes/backend-platform.md §5.1` |
| Java target | `17` | `backend/pom.xml:46-48`；`docs/_notes/backend-platform.md §5.1` |
| Spring Boot | `3.5.15` | `backend/pom.xml:54`；`docs/_notes/backend-platform.md §5.1` |
| MyBatis-Plus / Druid / dynamic-datasource | `3.5.17` / `1.2.28` / `4.6.0` | `backend/yudao-dependencies/pom.xml:26-30`；`docs/_notes/backend-platform.md §5.1` |
| 前端根版本 / yudao 版本 | `5.7.0` / `2026.10.0-snapshot` | `frontend/package.json:3-5`；`docs/upstream.md:15` |
| `apps/web-antd` 包版本 | `5.8.0`（monorepo 包版本，不是 yudao 版本） | `frontend/apps/web-antd/package.json:3`；`docs/upstream.md:16` |
| Node 约束 | `^22.18.0 \|\| ^24.12.0`；`.node-version` = `24.16.0` | `frontend/package.json:110-113`；`frontend/.node-version:1`；`docs/_notes/frontend-platform.md §1` |
| pnpm | `packageManager: pnpm@11.16.0`，要求 `>=11.0.0` | `frontend/package.json:114`；`docs/_notes/frontend-platform.md §1` |
| 本机工具链 | Node `24.18.0`、pnpm `11.17.0`、JDK `21.0.12`、Maven `3.9.16`、Docker `29.9.3` | `docs/upstream.md:20-23`；本次复核 |
| 本机 JDK 17 | **不存在**（只有 `/opt/jdk-21`） | 本次 `ls -d /opt/jdk*` 复核 |
| 本机 psql 客户端 | **不存在**；可用 `docker exec postgresql psql ...` | 本次复核 |
| 本机 Redis | 无容器、无 `redis-cli` | `docs/upstream.md:46`；本次复核 |

### 2.2 依赖图

```text
yudao-server
├── yudao-module-system ──> yudao-module-infra
├── yudao-module-infra
└── (待启用) yudao-module-erp
    ├── yudao-module-system ──> yudao-module-infra
    ├── starter-web
    ├── starter-security ──> starter-web
    ├── starter-mybatis
    ├── starter-redis
    ├── starter-excel
    └── starter-test（mini 中不存在，见 §2.3）
```

- ERP 直接依赖见 `_ref/ruoyi-vue-pro/yudao-module-erp/pom.xml:21-61`；`docs/_notes/backend-platform.md §1.1`。
- 所有 framework starter 的 POM 都没有 `yudao-module-*` 依赖，14 个 POM grep 计数为 0（`docs/_notes/backend-platform.md §1.2`）。
- ERP 只 import system 的 `AdminUserApi` / `AdminUserRespDTO` / `DictTypeConstants`，不 import infra / mall / bpm / pay；216 个主源码文件逐条映射 mini，`missing_total=0`（`docs/_notes/backend-platform.md §1.3`、§6）。
- `@MapperScan` 使用 `${yudao.info.base-package}`（`backend/yudao-framework/yudao-spring-boot-starter-mybatis/src/main/java/cn/iocoder/yudao/framework/mybatis/config/YudaoMybatisAutoConfiguration.java:41-43`）；ERP 的 35 个 `@Mapper` 全部覆盖（`docs/_notes/backend-platform.md §3.2`）。
- `type-aliases-package` 为 `${yudao.info.base-package}.module.*.dal.dataobject`（`backend/yudao-server/src/main/resources/application.yaml:79`），ERP DO 全覆盖。
- `mapper-locations` 未显式配置，依赖 MyBatis-Plus 默认 `classpath*:/mapper/**/*.xml`；ERP 的 2 个统计 XML 可被扫描（`docs/_notes/backend-platform.md §3.2`）。
- ERP 没有自带自动配置，只需要组件扫描与 `ErpWebConfiguration`（`docs/_notes/backend-platform.md §3.3`）。

### 2.3 接入缺口（P0 级基线）

| 缺口 | 事实 | 证据 |
|---|---|---|
| ERP 模块未启用 | `backend/pom.xml:25` 的 `<module>yudao-module-erp</module>` 被注释；`backend/yudao-module-erp` 目录不存在 | `docs/_notes/backend-platform.md §2.1-§2.2` |
| server 依赖未启用 | `backend/yudao-server/pom.xml:97-102` 的 ERP 依赖块被注释；启用时必须保留 `${revision}` | `docs/_notes/backend-platform.md §2.3-§2.4` |
| test starter 缺失 | ERP POM 声明 `yudao-spring-boot-starter-test`（`_ref/ruoyi-vue-pro/yudao-module-erp/pom.xml:58-61`），但 mini 没有该 framework module，也没有 BOM 条目；`-DskipTests` 不能解决依赖解析失败 | `docs/_notes/backend-platform.md §2.5` |
| ERP 测试不可运行 | backend 当前 ERP 测试 0 个；主仓 5 个测试类、19 个 `@Test` 均为 `BaseMockitoUnitTest`，不依赖 H2/MySQL/Redis | `docs/_notes/tests.md §0-§2.3` |
| PostgreSQL 驱动 | starter 中 `org.postgresql:postgresql` 是 `optional`（`backend/yudao-framework/yudao-spring-boot-starter-mybatis/pom.xml:42-44`），必须在 `yudao-server/pom.xml` 显式加入 | `docs/upstream.md:43`；`docs/_notes/pg-conventions.md §1-§3` |
| Flyway 未引入 | 后端 POM 与 `~/.m2` 中均无 Flyway | 本次 `grep -rn flyway` / `ls ~/.m2/repository/org/flywaydb` 复核 |

### 2.4 ERP 表、字段、权限与前端页面

| 计数项 | 实测值 | 证据 |
|---|---:|---|
| ERP 自有表 | **33** | `docs/erp-schema-map.md §1`；`find _ref/.../erp -name '*DO.java' \| wc -l` = 33 |
| ERP DO / `@TableName` / `@KeySequence` | 33 / 33 / 33 | 本次复核；`docs/erp-schema-map.md §1` |
| 业务字段（不含 BaseDO 5 列） | **376** | `docs/erp-schema-map.md §1`：33 表合计 541 列 = 376 + 33×5 |
| 权限串（去重） | **112** | `docs/erp-schema-map.md §A`；`docs/_notes/consistency.md §0` |
| Controller / Mapper | 23 个 `@RestController` / 35 个 `@Mapper` | `docs/_notes/backend-platform.md §3.1`；本次复核 |
| 页面菜单（type=2） | 22 个，含 `736 ERP 首页` | `docs/_notes/seed-sql.md §1.3`；`docs/_notes/consistency.md §5.1` |
| 前端 `views/erp/**/index.vue` | 22 个，与 22 个页面菜单一一对应 | 本次 `find` 复核；`docs/_notes/frontend-platform.md §7` |
| ERP 菜单总行 | 139 = 6 个 type=1 + 22 个 type=2 + 111 个 type=3 | `docs/_notes/seed-sql.md §1.1` |
| 域分布 | 产品 3 表 / 采购 7 表 / 销售 7 表 / 库存 11 表 / 财务 5 表 / 首页统计 0 表 | `docs/erp-schema-map.md §1` |
| 现有 ERP 测试 | 5 类 / 19 用例，只覆盖金额/数量回写 | `docs/_notes/tests.md §1.6` |

> **口径说明（33 而非 32）**：任务书里写的是“33 个 DO / 32 张表”。按源码实测为 **33 张表**：33 个 DO 各自一个互不重复的 `@TableName`，33 个 `@KeySequence`，`statistics` 域有 2 个统计 XML 但**没有 DO、没有表**（6 域表数 3+7+7+11+5+0 = 33）。**建表与验收一律以 33 为准**；`docs/erp-schema-map.md §1` 已列出全部 33 张表名，§E 列出 22 个页面与 63 个 `.vue`。

### 2.5 公开 SQL 已含的种子（PostgreSQL 是本次基线）

`docs/decision-log.md D-004` 已选定 PostgreSQL 16.15；以下以 `backend/sql/postgresql/ruoyi-vue-pro.sql`（8310 行）为准。**不要使用 `docs/_notes/seed-sql.md` 中的 MySQL id 上限**（该笔记分析的是 MySQL 9841 行脚本，`docs/_notes/seed-sql.md:3-5`）。

| 项目 | PostgreSQL 快照事实 | 证据 |
|---|---|---|
| `system_menu` 行数 / 最大 id | **2162 / 12939** | 本次 `grep` 复核；`docs/_notes/pg-conventions.md §7` |
| ERP 菜单 | **139 条**（597-736，排除 735 CRM “待办事项”），与 MySQL 快照的 system/infra/erp 子树逐行一致 | `docs/_notes/pg-conventions.md §7`；`docs/_notes/seed-sql.md §1.1`；本次复核 735 为 `crm/backlog/index` |
| ERP 字典类型 | `erp_stock_record_biz_type` id=77、`erp_audit_status` id=78 | `docs/_notes/pg-conventions.md §7`；本次复核 |
| ERP 字典数据 | 22 条（319-340） | `docs/_notes/pg-conventions.md §7`；本次复核 |
| `system_role_menu` 行数 / 最大 id | **1552 / 9099** | `docs/_notes/pg-conventions.md §7`；本次复核最大 id |
| ERP 菜单的角色分配 | **0 条**（含 role 1 / role 2） | 本次按 `menu_id BETWEEN 597 AND 736` 复核；`docs/_notes/seed-sql.md §3.2`（MySQL 同结论） |
| `system_dict_type` / `system_dict_data` 最大 id | 352 / 1634 | 本次复核 |
| `system_role` / `system_users` 最大 id | 162 / 240 | 本次复核 |
| 未启用模块根菜单 | 20 个非 system/infra/erp 根（17 个业务/报表根 + 3 个外链），其中 `207 报表管理` 是 `type=2` 的异常根 | 本次复核；`docs/_notes/pg-conventions.md §7`；`docs/_notes/seed-sql.md §5` |
| `/workbench` 根菜单 | **不存在**；MySQL 的 `22429` 也未出现在 PG 快照 | `docs/_notes/pg-conventions.md §7`；本次 `grep workbench` 只命中 PMS 的二级页面 `8040` |
| ERP 建表 DDL | **0 条** `CREATE TABLE erp_*` | `docs/upstream.md:30`；`docs/_notes/pg-conventions.md §7`；本次复核 |
| 重复用户 | `username='test'` 有 id=104（tenant 1）与 id=111（tenant 121）两条 | `docs/_notes/pg-conventions.md §8`；本次复核 |
| 演示用户 | `system_users` 最大 id 240，存在大量 id≥100 的演示/租户用户 | `docs/_notes/seed-sql.md §4.1`（MySQL 对照）；本次 PG 复核 |

### 2.6 平台机制事实

| 主题 | 事实 | 证据 |
|---|---|---|
| 多租户开关 | `yudao.tenant.enable`，默认 `true`；`@ConditionalOnProperty` 加在整个 `YudaoTenantAutoConfiguration` 上，设为 `false` 后租户 SQL 拦截器、WebFilter、缓存管理器、Job/MQ 拦截全部不装配 | `docs/_notes/platform-tenancy-auth.md §1.1-§1.2` |
| BaseDO 与租户 | ERP 33 个 DO 全部 `extends BaseDO`，没有 `TenantBaseDO`；但 `BaseDO` **不等于**自动忽略租户，`yudao.tenant.enable=true` 时仍可能拼 `tenant_id` | `docs/upstream.md:29`；`docs/_notes/backend-platform.md §4.3`；`docs/_notes/platform-tenancy-auth.md §1.2` |
| 关闭租户后的表 | 不需要给 system/infra 表删 `tenant_id`；旧数据 tenant_id=1，新数据可能落 0；跨租户数据全部可见 | `docs/_notes/platform-tenancy-auth.md §1.3`、§1.7 |
| 关闭租户的登录坑 | `AdminUserMapper.selectByUsername` 用 `selectOne`，`test` 重名会抛 `TooManyResultsException`，登录直接不可用 | `docs/_notes/platform-tenancy-auth.md §1.7-3`；`docs/_notes/pg-conventions.md §8` |
| 数据权限 | **没有全局配置开关**；`YudaoDataPermissionAutoConfiguration` 无条件装配；system 只注册了 `AdminUserDO` 与 `DeptDO`；ERP 0 命中 | `docs/_notes/platform-tenancy-auth.md §2.1`、§2.5 |
| 数据权限的作用面（D-003） | 只注册了 `AdminUserDO` / `DeptDO` 两个 customizer，ERP 33 个 DO **0 命中**，因此 ERP 查询天然不带 `dept_id` 条件；system 侧按角色 `data_scope` 正常过滤即可，**不需要**改 `DataPermissionConfiguration`，也**不**把全角色改成 `data_scope=1` | `docs/_notes/platform-tenancy-auth.md §2.1`、§2.5；`docs/decision-log.md D-003` |
| 权限校验 | `@PreAuthorize("@ss.hasPermission('erp:...')")`，无权限 403、未登录 401；`super_admin` 在功能权限上全量放行，菜单树也会展开全部菜单 | `docs/_notes/platform-tenancy-auth.md §3.1-§3.2` |
| 菜单到前端路由 | `system_menu.component` 必须是相对 `src/views` 的路径；未命中 pageMap 会回退 404 并打印 `route component is invalid` | `docs/_notes/frontend-platform.md §3.3`、§8.6；`docs/upstream.md:35` |
| `always_show` | 后端有字段，但前端转换函数未消费，属于“可编辑但无效果” | `docs/_notes/platform-tenancy-auth.md §5.3`；`docs/_notes/frontend-platform.md §3.2` |
| 字典 | 前后端是字符串约定；ERP 仅 2 个专属字典 + 共享 `common_status`；收/付/退进度 0/1/2 无字典，前端硬编码 | `docs/_notes/consistency.md §4.1-§4.2` |

### 2.7 前端事实

| 主题 | 事实 | 证据 |
|---|---|---|
| 路由模式 | `accessMode: 'backend'`，菜单来自 `/system/auth/get-permission-info` | `frontend/apps/web-antd/src/preferences.ts:20-23`；`docs/_notes/frontend-platform.md §3.1` |
| 页面 glob | `import.meta.glob('../views/**/*.vue')` | `frontend/apps/web-antd/src/router/access.ts:17` |
| dev 端口 / 代理 | `5666`；`/admin-api` → `http://localhost:48080/admin-api` | `frontend/apps/web-antd/.env.development:2,9`；`frontend/apps/web-antd/vite.config.ts:11-22` |
| 租户开关 | `.env` 中 `VITE_APP_TENANT_ENABLE=true`，需改为 `false` | `frontend/apps/web-antd/.env:14`；`docs/_notes/platform-tenancy-auth.md §1.6` |
| 脚本名 | app 内是 `typecheck`，根目录才是 `check:type`；app 没有 `check:type` | `frontend/apps/web-antd/package.json:18-24`；`frontend/package.json:44`；`docs/_notes/frontend-platform.md §1` |
| 构建/开发命令 | `pnpm dev:antd`、`pnpm build:antd`、`pnpm check:type`；app 内 `pnpm -F @vben/web-antd typecheck` | `frontend/package.json:32-48` |
| ERP 菜单 component 命中 | 22 个 ERP 页面菜单全部命中 `views/erp` 下 22 个 `index.vue`；736 是唯一带 `.vue` 后缀的 component | `docs/_notes/consistency.md §5.1-§5.2`；`docs/_notes/frontend-platform.md §7` |
| keep-alive 缺口 | 5 个页面缺 `defineOptions({ name })`：product/product、product/category、product/unit、sale/customer、finance/account；其余 17 个与菜单 `component_name` 一致 | `docs/_notes/consistency.md §5.2` |
| 表格/弹窗坑 | 全局 `.vxe-grid { height: auto !important }`；Modal 默认确认不触发表单校验；`destroyOnClose: true` 是现有范式 | `docs/_notes/frontend-platform.md §8.3-§8.4` |

### 2.8 当前本地改动状态

- `docs/local-changes.md`：阶段一至五无核心代码改动；**阶段六（2026-11-17，D-012）为删除多租户首次修改 framework/system/infra**，变更行已登记，完整清单见 `docs/phase6-report.md` §3。
- 本计划执行阶段二至五时，任何对 framework/system/infra 核心代码的必要修改，必须在 `docs/local-changes.md` 追加行（日期、模块、文件、改动、理由、上游升级影响）。
- **阶段六例外**：D-012 明确取代「不修改核心代码」约束用于本次租户删除；后续升级不得把租户 starter/模块/配置重新带回（见 `docs/upstream.md` 的升级注意）。
- **未启用模块清理（2026-11-18，D-013）**：新增 V9（删字典）与 V10（删菜单/授权），web-antd 删除 2,788 文件；`frontend/apps` 只保留 web-antd，web-ele / web-antdv-next / web-naive / web-tdesign 整目录删除（B10）；详见 `docs/module-cleanup-report.md`。后续重启用任一模块需重导该模块菜单/字典种子并恢复前端目录。
- **阶段六已关闭（2026-11-18，D-014）**：多租户删除与未启用模块清理全部收尾，不再新开阶段六批次。

---

## 3. 分阶段任务

### 3.1 阶段二：底座接入（system / infra / erp 可编译、可启动、可登录）

> 阶段二只要求“底座通”，不要求 ERP 业务接口可用；ERP 接口在阶段三 DDL 之前调用会因表不存在失败。

#### 3.1.1 复制 ERP 模块并启用 POM

| 项 | 内容 |
|---|---|
| 动作 | 1) 将 `_ref/ruoyi-vue-pro/yudao-module-erp` 整体复制为 `backend/yudao-module-erp`（216 个 main Java、2 个 mapper XML；暂不复制 `src/test`）。2) 取消 `backend/pom.xml:25` 的 `<module>yudao-module-erp</module>` 注释。3) 取消 `backend/yudao-server/pom.xml:97-102` 的依赖注释，**保留 `${revision}`**。 |
| 涉及文件 | `backend/yudao-module-erp/**`；`backend/pom.xml:25`；`backend/yudao-server/pom.xml:97-102` |
| 依据 | `docs/_notes/backend-platform.md §2.1-§2.4`；`docs/upstream.md:27` |
| 验收判据 | `mvn -f backend/pom.xml -pl yudao-module-erp -am -Dmaven.test.skip=true clean package` 成功；`target/classes` 下存在 `cn/iocoder/yudao/module/erp/controller/admin/product/ErpProductController.class`；`mvn -q -pl yudao-server dependency:tree \| grep yudao-module-erp` 有且仅有 `${revision}` 版本。 |
| 回滚方式 | 删除 `backend/yudao-module-erp`；将 `backend/pom.xml:25` 与 `backend/yudao-server/pom.xml:97-102` 恢复为注释块。 |

#### 3.1.2 处理 test starter 缺口

| 项 | 内容 |
|---|---|
| 动作 | **推荐最小方案**：删除 `backend/yudao-module-erp/pom.xml:58-61` 的 `yudao-spring-boot-starter-test` 依赖，并且不复制 `src/test`；构建统一 `-Dmaven.test.skip=true`。**备选完整方案**：从主仓复制 `yudao-spring-boot-starter-test` 到 `backend/yudao-framework/`，在 `backend/yudao-framework/pom.xml` 加 module，在 `backend/yudao-dependencies/pom.xml` 补 starter-test / mockito-inline / spring-boot-starter-test 的 BOM 条目（照主仓 `_ref/.../yudao-dependencies/pom.xml:420-443`）。 |
| 涉及文件 | `backend/yudao-module-erp/pom.xml:58-61`；可选 `backend/yudao-framework/pom.xml`、`backend/yudao-dependencies/pom.xml` |
| 依据 | `docs/_notes/backend-platform.md §2.5`；`docs/_notes/tests.md §4.5` |
| 验收判据 | 最小方案：`mvn -pl yudao-module-erp -am -Dmaven.test.skip=true clean package` 成功，且 `find backend/yudao-module-erp/src/test -type f` 为空/目录不存在。完整方案：`mvn -pl yudao-module-erp -am test -Dtest=ErpPurchaseOrderServiceImplTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。 |
| 回滚方式 | 还原 ERP POM 的 test 依赖；删除新增的 framework module 与 BOM 条目。 |

#### 3.1.3 PostgreSQL 数据库与连接

| 项 | 内容 |
|---|---|
| 动作 | 1) 在现有 `postgresql` 容器（`pgvector/pgvector:pg16`，`127.0.0.1:5433 -> 5432`）中创建数据库 `my-workbench`。2) 用 `backend/sql/postgresql/ruoyi-vue-pro.sql` 与 `backend/sql/postgresql/quartz.sql` 初始化（顺序：业务库脚本 → quartz 脚本）。3) 修改 `backend/yudao-server/src/main/resources/application-local.yaml:50-60` 的 master/slave 连接为 PG（连接信息只进本地配置/环境变量，不写死到迁移脚本）。4) 在 `backend/yudao-server/pom.xml` 显式加入 `org.postgresql:postgresql`（版本由 Spring Boot BOM 管理）。5) 改 Druid 的 `validation-query`：`SELECT 1 FROM DUAL` → `SELECT 1`。**更正（2026-11-16 实测）**：官方 PG 脚本会创建 `dual` 表，导入后 `SELECT 1 FROM DUAL` 实际可执行；但空库/未导入时会报 `relation "dual" does not exist`，且没必要依赖伪表，统一改为 `SELECT 1`。 |
| 涉及文件 | `backend/yudao-server/src/main/resources/application-local.yaml:50-73`；`backend/yudao-server/pom.xml`；`backend/sql/postgresql/ruoyi-vue-pro.sql`、`backend/sql/postgresql/quartz.sql`（只读使用，不修改） |
| 依据 | `docs/decision-log.md D-004`；`docs/upstream.md:37-46`；`docs/_notes/pg-conventions.md §1-§6` |
| 验收判据 | `docker exec postgresql psql -U postgres -tAc "SELECT 1"` 成功；`docker exec postgresql psql -U postgres -d my-workbench -tAc "SELECT count(*) FROM system_menu"` = 2162；`SELECT count(*) FROM system_users` = 21（PG 脚本 21 条 `INSERT INTO system_users`，本次按行复核）；应用启动不再报 `No suitable driver` / `Communications link failure` / `relation "dual" does not exist`；`application-local.yaml` 中不存在 `FROM DUAL`。 |
| 回滚方式 | 删除 `my-workbench` 数据库；恢复 `application-local.yaml` 原 MySQL 连接；移除 server POM 的 PG 驱动依赖。 |

> 备注：本机没有宿主 `psql`，统一用 `docker exec -i postgresql psql ...`。数据库名/schema 已确认：`my-workbench` / `public`（D-007，2026-11-16）。

#### 3.1.4 关闭多租户、保留 system 侧数据权限、处理登录副作用

| 项 | 内容 |
|---|---|
| 动作 | 1) 后端在 `application-local.yaml`（或 `application.yaml` 的 `yudao.tenant` 下）设 `yudao.tenant.enable: false`，不直接改 `application.yaml:330` 的模板值；2) 前端 `frontend/apps/web-antd/.env:14` 设 `VITE_APP_TENANT_ENABLE=false`；3) **在关闭租户前**清理/去重 `system_users` 的 `test` 账号（至少删除 id=111，推荐删除 id≥100 的演示用户）：追加幂等脚本 `backend/sql/local/seed-fix-phase2.sql`（新建，**提交进仓库**，不含任何口令），导入官方脚本后立即 `psql -f` 执行一次；阶段三原样并入 `V2`；4) 数据权限按 D-003 **保留**：不改 `DataPermissionConfiguration`、不改 `system_role.data_scope`；ERP 的 33 个 DO 不在 customizer 里，天然全量可见。只在验收时确认 ERP 查询 SQL 里没有 `dept_id` 条件即可。 |
| 涉及文件 | `backend/yudao-server/src/main/resources/application-local.yaml`；`frontend/apps/web-antd/.env:14`；`backend/sql/postgresql/ruoyi-vue-pro.sql` 之后的 Flyway 清理脚本（阶段三 V2）；`docs/local-changes.md`（仅备选核心改动） |
| 依据 | `docs/_notes/platform-tenancy-auth.md §1.2`、§1.6、§1.7、§2.6；`docs/_notes/pg-conventions.md §8`；用户硬约束 |
| 验收判据 | 不带 `tenant-id` 头可登录并访问 `/admin-api/system/user/page`；`SELECT count(*) FROM system_users WHERE username='test'` 为 0 或 1；应用启动日志/Actuator 中不存在 `tenantLineInnerInterceptor`、`tenantContextWebFilter`、`tenantSecurityWebFilter`；打开 SQL 日志，`system_users` 查询不含 `tenant_id = ?`；**ERP 查询不含 `dept_id IN (...)`**（system 侧按角色 `data_scope` 的过滤保持原样，这是 D-003 要求保留的行为）。 |
| 回滚方式 | 恢复 `yudao.tenant.enable: true` 与前端 `VITE_APP_TENANT_ENABLE=true`；恢复被删除用户（从官方 SQL 重新导入或快照恢复）；恢复角色 `data_scope` 原值。 |

#### 3.1.5 阶段二构建与启动

| 项 | 内容 |
|---|---|
| 动作 | 用 JDK 17 目标编译；若本机只有 JDK 21，则显式加 `-Dmaven.compiler.release=17`（或临时安装/切换 JDK 17），避免 JDK 18-21 API 泄漏。启动 `yudao-server` 的 `local` profile；前端 `pnpm dev:antd` 启动，验证登录页可打开。 |
| 涉及文件 | `backend/pom.xml:46-48`（不直接改，构建参数覆盖）；`backend/yudao-server/target/yudao-server.jar`；`frontend/apps/web-antd/.env.development` |
| 依据 | `docs/_notes/backend-platform.md §5.2-§5.3`；`docs/_notes/frontend-platform.md §1-§2` |
| 验收判据 | `java -jar backend/yudao-server/target/yudao-server.jar --spring.profiles.active=local` 启动无异常；`curl -X POST http://127.0.0.1:48080/admin-api/system/auth/login -d '{"username":"admin","password":"admin123"}'` 返回 `code=0`；前端 `pnpm dev:antd` 可打开 `http://127.0.0.1:5666`。 |
| 回滚方式 | 停止进程；恢复构建参数/POM；不涉及数据回滚。 |

### 3.2 阶段三：DDL 与种子

#### 3.2.1 反推并编写 33 张 ERP 表 DDL

| 项 | 内容 |
|---|---|
| 动作 | 以 `docs/erp-schema-map.md §1` 的 33 张表为清单，按 §2 逐域字段表生成 PostgreSQL DDL。每张表固定追加 BaseDO 5 列；每张表建同名序列；主键 `pk_<table>`；索引 `idx_<table>_NN`；**不加 `tenant_id`、不加外键**。33 个序列名必须与 DO 的 `@KeySequence` 完全一致（例如 `erp_product_seq`、`erp_purchase_in_items_seq`）。 |
| 涉及文件 | `backend/yudao-server/src/main/resources/db/migration/V1__erp_schema.sql`（新建）；只读参考 `docs/erp-schema-map.md §1-§2`、`docs/_notes/pg-conventions.md §1-§5` |
| 依据 | `docs/erp-schema-map.md:5-6`（免责声明：反推，不是官方 DDL）；`docs/_notes/pg-conventions.md §2-§4`；`docs/_notes/consistency.md §6.3`（夹具是最高可得证据，但不能照抄 `tenant_id`） |
| 验收判据 | 在全新库执行 V1 成功；`SELECT count(*) FROM information_schema.tables WHERE table_schema='public' AND table_name LIKE 'erp\_%'` = **33**；`SELECT count(*) FROM information_schema.sequences WHERE sequence_name LIKE 'erp\_%'` = **33**；`SELECT count(*) FROM information_schema.columns WHERE table_name LIKE 'erp\_%' AND column_name='tenant_id'` = **0**；每张表都有 `creator/create_time/updater/update_time/deleted`；`SELECT table_name FROM information_schema.tables WHERE table_name LIKE 'erp\_%'` 与 `grep '@TableName'` 集合一致。 |
| 回滚方式 | 执行 `DROP TABLE erp_* CASCADE; DROP SEQUENCE erp_*_seq CASCADE;`（或直接恢复阶段三前的 `pg_dump` 快照）；Flyway 侧删除对应 history 行/重建库。 |

#### 3.2.2 DDL 的具体口径（阶段三逐列复核）

| 主题 | 本计划取值 | 依据 / 备注 |
|---|---|---|
| BaseDO 审计列 | `creator varchar(64) NULL DEFAULT ''`、`create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP`、`updater varchar(64) NULL DEFAULT ''`、`update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP`、`deleted int2 NOT NULL DEFAULT 0` | `docs/_notes/pg-conventions.md §2`；`deleted` 必须是 `int2` 而非 `bool`，因为 `@TableLogic` 拼 `deleted = 0`（阶段三复核：`BaseDO.deleted` 实际声明为 `Boolean`，但 int2 + 0/1 与官方 PG 口径、`@TableLogic` 行为均一致，保留 int2） |
| 主键 | `id int8 NOT NULL`，`ALTER TABLE <t> ADD CONSTRAINT pk_<t> PRIMARY KEY (id)` | `docs/_notes/pg-conventions.md §3`；不要写 `DEFAULT nextval(...)`，由 MyBatis-Plus 取序列 |
| 序列 | `CREATE SEQUENCE IF NOT EXISTS <table>_seq START 1` | 33 个 DO 均有 `@KeySequence`；无种子业务数据，全部 `START 1` |
| 类型映射 | `Long→int8`、`Integer→int2/int4`、`String→varchar(n)`、`BigDecimal→numeric(p,s)`、`Boolean→bool`、`LocalDateTime→timestamp`、`LocalDate→date`、JSON→`jsonb` | `docs/_notes/pg-conventions.md §1` |
| 金额/数量精度 | 暂定 `numeric(24,6)`，阶段三按 Service 的 `BigDecimal` 运算、Excel 导入导出、前端 `precision` 逐列复核后写死 | `docs/_notes/pg-conventions.md §4`；P-02 |
| 金额单位 | 统一为“元”；财务域 `payment_price` 存在“元/分”注释矛盾，**在 DDL 注释、VO 注释、前端 label 三处对齐后再落库**；不改 DO 字段名/注释（D-007） | `docs/_notes/consistency.md §1.4`；P-10 |
| 单号/备注长度 | **仅 `erp_purchase_in` 一张表**可按上游夹具取 `no`/`order_no varchar(255)`、`remark varchar(1024)`；其余 32 张表在 P-11 拍板前一律标 TODO，不要外推（夹具里只有这一张表） | `docs/_notes/consistency.md §6.3`；`_ref/ruoyi-vue-pro/sql/tools/test_convertor.py:164-192`；P-11 |
| `account_id` 可空性 | **逐表矩阵**（见下），不要写全局 `NOT NULL` | 见下表 Service/VO 证据；P-11 无关，属建表必守项 |
| 唯一约束 | 默认“服务层校验 + 普通索引”；单据 `no` 与 `erp_stock(product_id, warehouse_id)` 可考虑 `UNIQUE ... WHERE deleted = 0` 部分索引；不做物理外键 | `docs/_notes/pg-conventions.md §5`；`docs/_notes/consistency.md §2.2`；P-07 |
| 明细表名 | 保持源码原样：采购/销售 6 张用 `_items`，库存/财务 6 张用 `_item`；不重命名 | `docs/_notes/consistency.md §1.2`；P-12 |
| 索引 | 按 schema map 各表“索引/唯一键建议”生成；统计域建议索引与业务单列索引去重合并 | `docs/erp-schema-map.md §2`；`docs/_notes/consistency.md §7 P2-1` |

**`account_id` 可空性矩阵（已逐表核对 Service 与 SaveReqVO，勿外推）**

| 表 | VO 有 `@NotNull` | Service 校验方式 | DDL |
|---|---|---|---|
| `erp_purchase_order` | 否 | `if (accountId != null)` 才校验（`ErpPurchaseOrderServiceImpl.java:68-70`） | **NULL** |
| `erp_sale_order` | 否 | `if (accountId != null)` 才校验（`ErpSaleOrderServiceImpl.java:72-74`） | **NULL** |
| `erp_purchase_in` | 否 | 无条件 `validateAccount`（`ErpPurchaseInServiceImpl.java:81`）→ 等价必填 | **NOT NULL**（与上游夹具一致） |
| `erp_purchase_return` | 否 | 无条件（`ErpPurchaseReturnServiceImpl.java:76`） | **NOT NULL** |
| `erp_sale_out` | 否 | 无条件（`ErpSaleOutServiceImpl.java:80`） | **NOT NULL** |
| `erp_sale_return` | 否 | 无条件（`ErpSaleReturnServiceImpl.java:80`） | **NOT NULL** |
| `erp_finance_payment` | **是**（`ErpFinancePaymentSaveReqVO.java:32`） | 判空后校验（`ErpFinancePaymentServiceImpl.java:78-79`） | **NOT NULL** |
| `erp_finance_receipt` | **是**（`ErpFinanceReceiptSaveReqVO.java:32`） | 判空后校验（`ErpFinanceReceiptServiceImpl.java:78-79`） | **NOT NULL** |

> 采购订单/销售订单允许无结算账户（业务上可先下单后结算）；四类「入库/退货/出库」单据的 VO 没加 `@NotNull`，但 Service 无条件校验，实际等价必填——这是上游 VO 的缺口，v1 **不改代码**，只用 DDL `NOT NULL` 兜住；若将来前端允许空值，得先改 Service 并记 `docs/local-changes.md`。

#### 3.2.3 种子：复用公开 SQL、停用未启用菜单、补 ERP 授权

| 项 | 内容 |
|---|---|
| 动作 | 1) **不重复插入** ERP 菜单 597-736（139 条）与 ERP 字典 77/78、319-340；2) 将 `system_menu` 中所有 `parent_id=0` 且 `id NOT IN (1,2,597)` 的根菜单 `status=1`（停用），包括 17 个业务/报表根与 3 个外链；`filterDisableMenus` 会递归剔除其子树；3) 为 admin（role 1）补 ERP 菜单 `system_role_menu` 行，id 从 13000 起；4) 清理 `test` 重名用户（至少 id=111，推荐删除 id≥100 演示用户及对应 `system_user_role`）；5) **不动** `system_role.data_scope`（D-003 保留数据权限机制）；6) 不启用模块的菜单保留可回滚（停用而非删除）。 |
| 涉及文件 | `backend/yudao-server/src/main/resources/db/migration/V2__seed_erp_grants_and_menu_cleanup.sql`（新建） |
| 依据 | `docs/_notes/pg-conventions.md §7-§8`；`docs/_notes/seed-sql.md §8.1-§8.3`；`docs/_notes/consistency.md §6.1`；P-04、P-05、P-13 |
| 验收判据 | `SELECT count(*) FROM system_menu WHERE id BETWEEN 597 AND 736 AND id <> 735` = **139**；`SELECT type, count(*) FROM system_menu WHERE id BETWEEN 597 AND 736 AND id <> 735 GROUP BY type` 得到 `1=6, 2=22, 3=111`；`SELECT count(*) FROM system_role_menu WHERE menu_id BETWEEN 597 AND 736 AND menu_id <> 735` ≥ **139**；`SELECT count(*) FROM system_menu WHERE parent_id=0 AND status=0 AND id NOT IN (1,2,597)` = **0**（阶段四加入 30000 后允许 30000 为启用）；`SELECT count(*) FROM system_users WHERE username='test'` ≤ 1。 |
| 回滚方式 | 用备份恢复 `system_menu` / `system_role_menu` / `system_users` / `system_role`；或执行对称 SQL 把 `status` 恢复 0、恢复用户行。Flyway 版本回滚不推荐，直接恢复快照。 |

> 注意：`docs/_notes/seed-sql.md §6` 分析的是 MySQL 的 `22429 /workbench`（EAM 员工自助，含 404 占位与倒挂节点）。PG 快照没有该根菜单；**不要**把 22429 改名复用为通用工作台（`docs/_notes/seed-sql.md §8.3`）。

#### 3.2.4 Flyway 接入与基线策略

| 项 | 内容 |
|---|---|
| 动作 | 1) 在 `backend/yudao-server/pom.xml` 加入 `org.flywaydb:flyway-core` 与 `org.flywaydb:flyway-database-postgresql`（版本由 Spring Boot BOM 管理，TODO 核对 Boot 3.5.15 对应的 Flyway 版本/插件名）；2) 在 `application-local.yaml` 增加 `spring.flyway`：`enabled=true`、`locations=classpath:db/migration`、`baseline-on-migrate=true`、`baseline-version=0`、`baseline-description=yudao-official-pg-baseline`、`validate-on-migrate=true`、`out-of-order=false`；3) 迁移文件：`V1__erp_schema.sql`、`V2__seed_erp_grants_and_menu_cleanup.sql`、`V3__workbench_skeleton.sql`；4) 初始化顺序：先手工执行官方 PG 脚本 + quartz，再首次启动应用让 Flyway baseline 0 并执行 V1+；5) 不在迁移脚本里写死任何密码；6) 不改官方初始化 SQL。 |
| 涉及文件 | `backend/yudao-server/pom.xml`；`backend/yudao-server/src/main/resources/application-local.yaml`；`backend/yudao-server/src/main/resources/db/migration/V1__erp_schema.sql`、`V2__seed_erp_grants_and_menu_cleanup.sql`、`V3__workbench_skeleton.sql` |
| 依据 | `docs/decision-log.md D-005`；`docs/_notes/pg-conventions.md §6`；P-08 |
| 验收判据 | `SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank` 至少有 `0 baseline`、`1 erp schema`、`2 seed...`、`3 workbench...`，且 `success=true`；重启应用不重复执行、不报 `Validate failed`；在空库直接启动应用应明确失败并提示“先执行官方 PG 脚本”，而不是半初始化。 |
| 回滚方式 | 本地 `pg_dump` 快照恢复；或 `DROP SCHEMA public CASCADE; CREATE SCHEMA public;` 重导官方 SQL 后重跑；Flyway `clean` 仅在本地临时开启，绝不用于共享/生产库。若 Flyway 与 dynamic-datasource/Quartz 冲突，先停下来给方案（D-005 的约束），不硬上。 |

> 执行结果（D-008）：阶段三实际交付 V1/V2；V3 工作台骨架延至阶段四。阶段四先补 ERP 列注释迁移（V3），工作台骨架顺延为 V4；上表验收判据中的 `3 workbench` 相应后移。

### 3.3 阶段四：工作台骨架

| 项 | 内容 |
|---|---|
| 动作 | 1) 前端新增 `apps/web-antd/src/views/workbench/index.vue`，使用 `Page` + 占位卡片，`defineOptions({ name: 'Workbench' })`，不写业务逻辑；2) 新增菜单根 `30000 /workbench`（type=1）与页面 `30001 workbench/index`（type=2，component=`workbench/index`，component_name=`Workbench`）；3) 如页面需要请求链路验证，新增 `src/api/workbench/index.ts`，请求 `/admin-api/system/user/profile` 或 mock，不新建后端业务模块；4) **默认不创建** `yudao-module-workbench`（D-006）；若验收要求后端链路，则按 §4.6 的包结构创建最小模块。 |
| 涉及文件 | `frontend/apps/web-antd/src/views/workbench/index.vue`（新建）；`frontend/apps/web-antd/src/api/workbench/index.ts`（可选）；`backend/yudao-server/src/main/resources/db/migration/V3__workbench_skeleton.sql`（菜单）；可选 `backend/yudao-module-workbench/**`、`backend/pom.xml`、`backend/yudao-server/pom.xml` |
| 依据 | `docs/decision-log.md D-006`；`docs/_notes/frontend-platform.md §3.3`、§4；`docs/_notes/seed-sql.md §4.3`（新菜单 id 建议）；`docs/_notes/pg-conventions.md §7`（PG 无 /workbench） |
| 验收判据 | `test -f frontend/apps/web-antd/src/views/workbench/index.vue`；`grep -q "name: 'Workbench'" ...`；菜单 `SELECT count(*) FROM system_menu WHERE id IN (30000,30001)` = 2；登录后 `/workbench` 路由可访问、无 404 fallback、控制台无 `route component is invalid`；`pnpm build:antd` 与 `pnpm check:type` 通过。 |
| 回滚方式 | 删除前端 workbench 目录；`UPDATE system_menu SET status=1 WHERE id IN (30000,30001)` 或删除两行及对应 `system_role_menu`；删除 V3 迁移并重建库（本地）。 |

> 执行结果（D-009）：工作台菜单由 V4 交付（V3 改为 ERP 列注释）；实际页面路由是 `/workbench/index`，根 `/workbench` 是布局分组、无自动 redirect（与 `/erp`、`/system` 一致）；V5 为验证中追加的序列推进。详见 `docs/phase4-report.md`。

### 3.4 阶段五：验收

| 项 | 内容 |
|---|---|
| 动作 | 按 §6 的六组命令逐组执行；记录每条命令的输出与失败项；失败项回退到对应阶段修复后重跑。 |
| 涉及文件 | 无新增；使用 §6 的命令与 `/tmp` 下的冒烟脚本/日志（脚本不放入仓库，避免污染） |
| 依据 | 用户硬约束 6 条验收要求；`docs/_notes/tests.md §5`（五域冒烟路径） |
| 验收判据 | §6 六组全部通过；未通过项在 plan 中标记 TODO/阻塞原因。 |
| 回滚方式 | 任一阶段失败时按该阶段回滚；数据问题优先恢复 `pg_dump` 快照，不用 Flyway 反向迁移。 |

---

## 4. 关键设计决策

### 4.1 多租户关闭与数据权限保留方式

**决策：**

1. **多租户：关闭**。`yudao.tenant.enable=false`（`application-local.yaml` 覆盖），前端 `VITE_APP_TENANT_ENABLE=false`。纯配置改动，不动 framework 核心。
2. **数据权限：保留机制，只对 system 内置表生效**（D-003）。`DataPermissionConfiguration` 只注册了 `AdminUserDO` / `DeptDO` 两个 customizer（`backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/framework/datapermission/config/DataPermissionConfiguration.java:17-26`），ERP 33 个 DO **0 命中**，所以 ERP 查询天然不带 `dept_id` 条件；用户/部门页仍按角色 `data_scope` 过滤，这正是 D-003 要的效果。
3. **明确不做**：不改 `DataPermissionConfiguration`（属于 system 核心代码）；**不**把全角色 `system_role.data_scope` 批量置 1——那等于整体关掉数据权限，与 D-003 冲突；ERP 表不加 `dept_id`、不加 `tenant_id`。

**关闭租户的副作用与处理：**

- 跨租户数据全部可见；旧数据 `tenant_id=1`、新数据可能 `tenant_id=0`（`docs/_notes/platform-tenancy-auth.md §1.7`）。本地建议使用全新库，避免 121/122 租户演示数据混入。
- `test` 用户名重复会导致登录 `TooManyResultsException`；**必须在关闭租户前清理**（§3.1.4）。
- 租户缓存前缀消失，首次访问冷缓存；`@TenantIgnore`、`ignore-tables`、`ignore-caches` 全部失效（`docs/_notes/platform-tenancy-auth.md §1.7`）。
- ERP 统计 Mapper XML 的 `TenantContextHolder.getTenantId() != null` 条件在租户关闭后恒为 false，不会拼 `tenant_id`，与 ERP 表不建 `tenant_id` 一致（`docs/upstream.md:45`；`docs/erp-schema-map.md §2.6`）。

### 4.2 菜单种子复用与未启用模块菜单清理

**决策：**

1. **复用**：PG 公开 SQL 已有的 ERP 菜单 597-736（139 条）、ERP 字典 77/78 与 319-340、admin 角色 id=1 全部复用；**不重复插入**（`docs/_notes/pg-conventions.md §7`；`docs/_notes/seed-sql.md §8.1`）。
2. **清理方式：停用而非删除**。`UPDATE system_menu SET status=1 WHERE parent_id=0 AND id NOT IN (1,2,597);`。`MenuServiceImpl.filterDisableMenus` 会递归剔除“自身或任一祖先禁用”的节点（`docs/_notes/platform-tenancy-auth.md §5.2`），因此停用根节点即可隐藏整棵子树；保留行便于回滚和后续合上游。
3. **不整段删除 `system_role_menu`**：官方种子中的 64 行孤儿引用、18 组重复分配属于上游脏数据，不在本次清理范围；新增授权只做增量（`docs/_notes/seed-sql.md §8.3`）。
4. **补 ERP 授权**：PG `system_role_menu` 对 597-736 为 0；为 role 1（super_admin）补 139 条显式授权，id 从 13000 起。虽然 super_admin 会展开全部菜单，但显式授权可避免未来 super_admin 逻辑变化或新增非超管角色时页面不可见（`docs/_notes/seed-sql.md §3.2`；P-13）。
5. **工作台菜单**：新根 `30000`，不复用 MySQL 的 `22429`（PG 无此节点；MySQL 的 22429 是 EAM 员工自助，不是通用工作台）（`docs/_notes/pg-conventions.md §7`；`docs/_notes/seed-sql.md §8.3`）。
6. **component 命中**：ERP 22 个 component 已全部命中 `views/erp/**/index.vue`；736 的 `erp/home/index.vue` 带 `.vue` 后缀也能被 `normalizeViewPath` 处理（`docs/_notes/frontend-platform.md §3.3`；`docs/_notes/consistency.md §5.1`）。工作台必须使用 `workbench/index`，文件必须真实存在，否则回退 404（`docs/_notes/frontend-platform.md §8.6`）。

### 4.3 Flyway 方案与基线策略

**决策：引入 Flyway，但只管理 `erp_*` 与 `workbench_*` 新对象，不接管、不修改官方 system/infra 初始化 SQL。**

- 基线：官方 PG 脚本 + quartz 先手工导入；Flyway `baseline-on-migrate=true`、`baseline-version=0`，这样 `V1` 才会在 baseline 0 之后执行。如果实测 Boot 3.5.15 的 Flyway 不接受 0，则改为 `baseline-version=1` 且迁移从 `V2` 起（TODO 验证）。
- 迁移目录：`backend/yudao-server/src/main/resources/db/migration`。
- 版本规划：`V1__erp_schema.sql`（33 表 + 33 序列）、`V2__seed_erp_grants_and_menu_cleanup.sql`（菜单/用户/角色/授权清理）、`V3__workbench_skeleton.sql`（工作台菜单；若后端模块则再加 V4）。
- 脚本要求：`CREATE SEQUENCE IF NOT EXISTS`、`CREATE TABLE IF NOT EXISTS`、`INSERT ... ON CONFLICT (id) DO NOTHING`、`UPDATE ... WHERE` 幂等；禁止写死密码/密钥（`docs/_notes/pg-conventions.md §6`）。
- 失败处理：Flyway 与 dynamic-datasource/Quartz 冲突时，先停止，给替代方案（例如启动前独立执行迁移 CLI），不硬改框架（D-005）。

### 4.4 ID 段规划

以 **PG 快照** 的实测上限为准，不使用 MySQL 的 25343/12498：

| 用途 | 建议区间 | 依据 |
|---|---|---|
| 工作台根/页面/按钮菜单 | **30000-30999**（根 30000，页面 30001+） | PG `system_menu` 最大 12939（本次复核；`docs/_notes/pg-conventions.md §7`）；决策日志 P-03 取 30000；避开 MySQL 的 22429/25343 |
| 工作台/ERP 角色-菜单分配 | **13000-13999** | PG `system_role_menu` 最大 9099（本次复核）；避开官方种子 |
| 新字典类型 | **700-799** | PG `system_dict_type` 最大 352（本次复核）；`docs/_notes/seed-sql.md §4.3` |
| 新字典数据 | **3100-3199** | PG `system_dict_data` 最大 1634（本次复核）；`docs/_notes/seed-sql.md §4.3` |
| 新角色 | **300+**（或 214+） | PG `system_role` 最大 162（本次复核）；`docs/_notes/seed-sql.md §4.3` 建议 214+，但本计划取 300 留余量 |
| 用户 | 演示数据只保留 `admin`（id=1），其余账号后续在系统里创建 | D-003 是**多用户**；PG `system_users` 最大 240 一行都是演示数据，不保留 |

> 注意：`system_menu` 与 `system_dict_type` 的 id 数值可能重叠（例如 600-616 既是 ERP 按钮又是 EAM/CMS 字典 id），但分属不同表，不是数据冲突；按 id 段做批量脚本时必须分表处理（`docs/_notes/consistency.md §6.1`）。

### 4.5 金额/数量精度

- **DB**：`numeric(24,6)` 作为占位（所有域统一），阶段三逐列复核后写死；不要直接照抄 `decimal(24,6)` 到 PG（PG 用 `numeric`）。
- **服务端**：ERP `MoneyUtils` 当前统一 `setScale(2, HALF_UP)`（`docs/_notes/consistency.md §1.3`）。
- **前端**：金额 `precision: 2`，数量多为 `precision: 0~2`；首页金额 `decimals=0`（`docs/_notes/consistency.md §1.3`、§7 P1-8）。
- **金额单位**：建议统一“元”。财务域存在主表/明细/RespVO 的“元/分”矛盾，若按注释落 DDL 会导致 100 倍错误（`docs/_notes/consistency.md §1.4`）。在统一前，财务付款/收款链路不纳入正式验收数据，仅做 CRUD 骨架。
- **长度**：单号/备注按 §3.2.2 建议，未知项标 TODO；不得把建议值当官方事实（`docs/erp-schema-map.md:5-6`）。

### 4.6 ERP 与 workbench 的包结构

| 对象 | 包/坐标 | 说明 |
|---|---|---|
| ERP 后端 | `cn.iocoder.yudao.module.erp`；artifactId `yudao-module-erp`；groupId 沿用 `cn.iocoder.boot` | 从主仓整模块复制，不改包名（`docs/_notes/backend-platform.md §2.1`；用户硬约束） |
| workbench 后端（如创建） | `cn.iocoder.yudao.module.workbench`；artifactId `yudao-module-workbench`；groupId `cn.iocoder.boot` | 用户硬约束；不要用 `cn.iocoder.yudao.module.workbench` 之外的包根 |
| workbench 分层 | `controller/admin/workbench`、`service/workbench`、`dal/dataobject/workbench`、`dal/mysql/workbench` | 与 yudao 现有模块同构；若 v1 无接口则不创建 |
| 错误码 | workbench 建议 `1-031-000-000` 起 | ERP 已占 `1-030`，system `1-002`，crm `1-020`（`docs/_notes/platform-tenancy-auth.md §6.4`） |
| 前端 | `apps/web-antd/src/views/workbench`、`src/api/workbench` | D-006；页面 `defineOptions({ name: 'Workbench' })` |

### 4.7 前端构建命令

```bash
cd /home/marcus/project/my-workbench/frontend
corepack enable
corepack prepare pnpm@11.16.0 --activate
pnpm install --frozen-lockfile
pnpm dev:antd        # 开发，http://127.0.0.1:5666
pnpm build:antd      # 生产构建 web-antd
pnpm check:type      # 根目录 turbo typecheck
pnpm -F @vben/web-antd typecheck   # 仅 web-antd 类型检查
```

- 不要写 `pnpm --filter @vben/web-antd check:type`：`apps/web-antd/package.json` 没有该脚本，脚本名是 `typecheck`（`frontend/apps/web-antd/package.json:18-24`；`docs/_notes/frontend-platform.md §1`）。
- Node 使用 `.node-version` 的 `24.16.0` 或满足 `^22.18.0 || ^24.12.0` 的版本；本机 `24.18.0` 满足，但建议用 corepack 固定 pnpm，避免 `11.17.0` 与 `packageManager: 11.16.0` 的差异（`docs/_notes/frontend-platform.md §1`；P-17）。

### 4.8 数据库与 Redis 部署

- PostgreSQL：复用现有 `postgresql` 容器（`pgvector/pgvector:pg16`，PG 16.15，`127.0.0.1:5433 -> 5432`），新建 `my-workbench` 库（`docs/decision-log.md D-004`；`docs/upstream.md:46`）。
- Redis：**独立** Redis 7 compose 服务，不塞进 PG 容器；ERP 单号生成依赖 Redis（`docs/_notes/backend-platform.md §4.8`；`docs/upstream.md:46`）。
- 本机当前只有 PG 容器，无 Redis；阶段二必须先补 Redis，否则登录 token/权限缓存与 ERP 单号生成会失败（`docs/upstream.md:46`；本次复核）。

### 4.9 DDL 证据优先级

1. **官方生产 ERP DDL**：本次不存在，不能用。
2. **上游测试夹具** `_ref/ruoyi-vue-pro/sql/tools/test_convertor.py:164-192`：目前唯一接近真实 DDL 的证据，但只覆盖 `erp_purchase_in` 一张表，且带 `tenant_id`（本项目按 D-003/硬约束删除）。可用于确认 `decimal(24,6)`、`account_id NOT NULL`、默认 0、`no varchar(255)` 等，但**不照抄整段**（`docs/_notes/consistency.md §6.3`）。
3. **片段/schema map 的推断**：作为字段清单与业务语义来源，类型/长度/默认值均为建议值，逐项标 TODO（`docs/erp-schema-map.md:5-6`）。
4. **禁止**：从网络下载/复制官方 ERP SQL；把 MySQL 类型直接抄进 PG（`docs/_notes/consistency.md §1.10`）。

---

## 5. 风险清单（按概率 × 影响排序）

评分：概率/影响各 1-3，分数 = 概率 × 影响。排序从高到低。

| 排名 | 风险 | 概率 | 影响 | 分数 | 触发条件 / 证据 | 缓解措施 |
|---:|---|---:|---:|---:|---|---|
| 1 | **ERP 无官方 DDL，反推表结构错误**（列名/类型/长度/可空/默认/索引与真实业务不一致） | 3 | 3 | 9 | 两个 checkout 与 PG/MySQL 种子均无 `CREATE TABLE erp_*`（`docs/upstream.md:30`；`docs/_notes/pg-conventions.md §7`）；schema map 明确是反推（`docs/erp-schema-map.md:5-6`） | 以 schema map §1/§2 为清单；先用上游夹具校准 `erp_purchase_in`；DDL 全部走 Flyway 可增量修正；每域至少一条冒烟；字段级 TODO 保留；不做破坏性变更 |
| 2 | **Druid `validation-query: SELECT 1 FROM DUAL` 依赖 `dual` 伪表** | 2 | 3 | 6 | 官方 PG 脚本会创建 `dual` 表，导入后可执行；但未导入/空库时实测 `relation "dual" does not exist`，默认 `application-local.yaml` 沿用 MySQL 写法 | 阶段二改成 `SELECT 1`（§3.1.3），验收 grep 配置无 `FROM DUAL` |
| 3 | **关闭租户后 `test` 重名导致登录直接不可用** | 3 | 3 | 9 | `system_users` id=104/111 两条 `test`；`selectByUsername` 用 `selectOne`（`docs/_notes/platform-tenancy-auth.md §1.7-3`；`docs/_notes/pg-conventions.md §8`） | 关闭租户前删除 id=111 或删除 id≥100 演示用户；登录验收同时测 admin 与普通账号；保留 SQL 快照 |
| 4 | **公开 SQL 含大量未启用模块菜单，前端出现 404/空菜单/误导入口** | 3 | 2 | 6 | PG 有 20 个非核心根菜单（17 个业务/报表 + 3 个外链），其中 207 是 `type=2` 异常根（`docs/_notes/pg-conventions.md §7`；`docs/_notes/seed-sql.md §5`） | V2 停用所有非 (1,2,597) 根；用 `filterDisableMenus` 递归生效；验收检查启用根数；保留可回滚 |
| 5 | **ERP 菜单未授权给任何角色，非超管看不到/调不通** | 3 | 2 | 6 | PG `system_role_menu` 对 597-736 为 0（本次复核；`docs/_notes/seed-sql.md §3.2`） | V2 为 role 1 补 139 条授权；如新增 ERP 角色，按“页面权限 + 跨模块 query 权限”一并授予（`docs/_notes/consistency.md §3.3`） |
| 6 | **财务金额“元/分”矛盾导致 100 倍错误** | 2 | 3 | 6 | 主表/明细/RespVO 注释互相矛盾；Service 求和方向不一致（`docs/_notes/consistency.md §1.4`） | 阶段三前冻结“元”；DDL/DO/RespVO/SaveReqVO/前端 label/示例值五处一致；财务付款/收款不作为正式金额验收，先做账户 CRUD |
| 7 | **Flyway baseline 配置错误，V1 被跳过或初始化顺序错误** | 2 | 3 | 6 | Flyway 未引入；官方 SQL 先建表，Flyway 后 baseline（`docs/decision-log.md D-005`；`docs/_notes/pg-conventions.md §6`） | 用 `baseline-version=0` 让 V1 执行；在全新库演练“先官方 SQL、后应用启动”；失败则改 baseline=1 + V2 起；冲突时停手给方案 |
| 8 | **JDK 21 编译 target 17 导致 API 泄漏，部署到 JDK 17 运行时报 NoSuchMethodError** | 2 | 3 | 6 | POM 只设 source/target，无 `release`（`docs/_notes/backend-platform.md §5.3`）；本机只有 JDK21 | 用 JDK17 构建或加 `-Dmaven.compiler.release=17`；CI/验收固定 JDK17；不引入 18-21 API |
| 9 | **Redis 缺失导致登录/权限缓存/ERP 单号生成失败** | 2 | 3 | 6 | 本机只有 PG 容器，无 Redis；ERP `ErpNoRedisDAO` 依赖 Redis（`docs/_notes/backend-platform.md §4.8`；`docs/upstream.md:46`） | 阶段二新增 Redis 7 compose；启动前 `redis-cli ping`；冒烟前检查 token/单号接口 |
| 10 | **PostgreSQL 驱动未显式加入 server，运行期无驱动** | 2 | 3 | 6 | starter 中 `org.postgresql:postgresql` 是 optional（`backend/yudao-framework/yudao-spring-boot-starter-mybatis/pom.xml:42-44`；`docs/upstream.md:43`） | `yudao-server/pom.xml` 显式加驱动；启动日志检查 driver；BOM 管版本 |
| 11 | **唯一键/引用完整性缺口导致重复库存/悬空引用** | 3 | 2 | 6 | `erp_stock(product_id,warehouse_id)` 无唯一键；warehouse/supplier/customer/account 删除不检查引用；product 删除漏调拨项（`docs/_notes/consistency.md §2.2`、§7 P0-5/P0-7） | `erp_stock` 用部分唯一索引 `WHERE deleted=0`；单号类似处理；主数据删除统一做引用检查（服务层）；不建物理外键 |
| 12 | **误把“保留数据权限”当成“关闭”，批量改 `data_scope`** | 2 | 2 | 4 | 无 `yudao.data-permission.enable`，容易被理解成必须关掉；但 D-003 要求**保留**机制、只让 system 表生效（`docs/_notes/platform-tenancy-auth.md §2.1`、§2.5） | 不改 `system_role.data_scope`、不改 customizer；验收只看「ERP 查询无 `dept_id` 条件」+「system 用户页按角色过滤仍生效」 |
| 13 | **菜单 component 未命中或 keep-alive 不一致** | 2 | 2 | 4 | 22 个 ERP component 已命中；5 个页面缺 `defineOptions`（`docs/_notes/consistency.md §5.1-§5.2`） | 阶段三/四用脚本核对 component→文件；运行时不报 `route component is invalid`；5 个页面如 keep-alive 异常，补 `defineOptions` 并记录（不属核心代码） |
| 14 | **Node/pnpm 版本与 packageManager 不一致** | 2 | 2 | 4 | engines `^22.18 \|\| ^24.12`；`packageManager pnpm@11.16.0`；本机 pnpm 11.17.0（`frontend/package.json:110-114`；`docs/_notes/frontend-platform.md §1`） | 用 corepack 固定 `pnpm@11.16.0`；Node 用 `.node-version` 或 24.18；构建前 `pnpm -v` 校验 |
| 15 | **ID 段使用 MySQL 上限导致与 PG 种子冲突** | 2 | 2 | 4 | MySQL 菜单 max 25343，PG max 12939（`docs/_notes/seed-sql.md §4.1` vs `docs/_notes/pg-conventions.md §7`） | 一律以 PG max 为准；工作台 30000、role_menu 13000、dict_type 700、dict_data 3100、role 300 |
| 16 | **ERP test starter 缺失导致 Maven 依赖解析失败** | 2 | 2 | 4 | ERP POM 引用不存在的 starter；`-DskipTests` 无效（`docs/_notes/backend-platform.md §2.5`） | 阶段二删除 test 依赖且不复制 `src/test`；或完整补 framework module + BOM；见 P-06 |
| 17 | **DDL 长度/可空与上游夹具冲突** | 2 | 2 | 4 | 夹具 `no/order_no 255`、`remark 1024`、`account_id NOT NULL` vs 片段 64/500/可空（`docs/_notes/consistency.md §6.3`） | 夹具只覆盖 `erp_purchase_in`：长度按 P-11（该表 255/255/1024，其余 32 表 TODO）；`account_id` 按 §3.2.2 逐表矩阵（订单可 NULL，出入库/退货 NOT NULL）；不把夹具当官方 DDL |
| 18 | **PG 快照比 MySQL 旧，部分菜单/字典不存在** | 2 | 1 | 2 | PG 2162 菜单 / max 12939，MySQL 3439 / max 25343；但 system/infra/erp 子树一致（`docs/_notes/pg-conventions.md §7`） | 只以 PG 为基线；不合并 MySQL 的 AI/CMS 菜单；工作台菜单自建 |
| 19 | **统计时间边界/金额展示口径错误** | 2 | 2 | 4 | `time-summary` endTime 为月末最后一纳秒且 SQL 用 `<`，可能漏记录；前端金额 `decimals=0`（`docs/_notes/consistency.md §7 P1-8`） | 阶段三/五单独复核统计 SQL；首页金额展示不改 ERP 核心，必要时在前端格式化；作为 TODO |
| 20 | **5 个 ERP 页面缺 defineOptions，keep-alive 失效** | 2 | 1 | 2 | product/product、category、unit、sale/customer、finance/account（`docs/_notes/consistency.md §5.2`） | 运行时验证标签页缓存；如需修复，补 `defineOptions` 并记录（非核心） |
| 21 | **工作台误用 MySQL 22429/EAM 子树** | 1 | 2 | 2 | MySQL 22429 是 EAM 员工自助，含 404 占位；PG 无该根（`docs/_notes/seed-sql.md §6`、§8.3；`docs/_notes/pg-conventions.md §7`） | 新根 30000；不复用 22429；不复制 EAM 页面 |
| 22 | **官方 role_menu 脏数据/孤儿引用被新脚本放大** | 1 | 2 | 2 | 64 行孤儿、18 组重复、12 条 tenant_id=0（`docs/_notes/seed-sql.md §8.3`） | 新授权只做增量；不按整数区间批量删；按 `system_menu.id` 定位；保留官方数据不动 |
| 23 | **单据无审核时间/审核人，审计口径不足** | 2 | 1 | 2 | 只有 BaseDO 的 updater/update_time；`erp_stock_record` 无业务发生时间（`docs/_notes/consistency.md §1.7`） | v1 接受；在 DDL 注释/后续需求中标注；不在本次加列（避免改 DO） |

---

## 6. 验收判据（对应用户 6 条，写成可执行命令）

> 说明：以下六组按用户给定的 6 条验收要求归纳；如用户原始表述与此不同，以原始表述为准并在执行前更新本节。所有命令均以项目根 `/home/marcus/project/my-workbench` 为基准。前置：已安装 `curl`；`jq` 可选（本机没有，可用 `python3 -c` 解析 JSON）；数据库操作统一走 `docker exec postgresql psql`。

### 6.1 第 1 条：版本冻结与构建通过

```bash
cd /home/marcus/project/my-workbench/backend

# 1) 版本核对：不得升级大版本
grep -E '<revision>|<java.version>|<spring.boot.version>' pom.xml
# 期望：2026.10-SNAPSHOT / 17 / 3.5.15

# 2) 后端构建（本机无 JDK17 时显式 release=17；有 JDK17 则用 JAVA_HOME）
JAVA_HOME=/opt/jdk-17 mvn -Dmaven.test.skip=true clean package
# 若 /opt/jdk-17 不存在：
# mvn -Dmaven.compiler.release=17 -Dmaven.test.skip=true clean package

# 3) 仅构建 ERP 及依赖
mvn -pl yudao-module-erp -am -Dmaven.test.skip=true clean package

cd /home/marcus/project/my-workbench/frontend
corepack enable
corepack prepare pnpm@11.16.0 --activate
node -v    # 期望 v24.16.x 或满足 ^22.18.0 || ^24.12.0
pnpm -v    # 期望 11.16.0
pnpm install --frozen-lockfile
pnpm build:antd
pnpm check:type
```

**通过标准**：两条 Maven 命令均 `BUILD SUCCESS`；`frontend/apps/web-antd/dist` 生成；`pnpm check:type` 退出码 0；没有升级 Spring Boot/JDK/Vue/Vben/Vite/Node 大版本。

### 6.2 第 2 条：数据库、Flyway、33 表 33 序列

```bash
DB=my-workbench

# 1) 建库（首次）
docker exec postgresql psql -U postgres -c "DROP DATABASE IF EXISTS \"$DB\";"
docker exec postgresql psql -U postgres -c "CREATE DATABASE \"$DB\";"

# 2) 官方 PG 基线（只读使用，不修改）
docker exec -i postgresql psql -U postgres -d "$DB" < backend/sql/postgresql/ruoyi-vue-pro.sql
docker exec -i postgresql psql -U postgres -d "$DB" < backend/sql/postgresql/quartz.sql

# 3) 启动应用一次，让 Flyway 执行 V1/V2/V3
java -jar backend/yudao-server/target/yudao-server.jar --spring.profiles.active=local

# 4) 33 张 ERP 表 + 33 个序列
docker exec postgresql psql -U postgres -d "$DB" -tAc \
  "SELECT count(*) FROM information_schema.tables WHERE table_schema='public' AND table_name LIKE 'erp\_%';"
# 期望 33

docker exec postgresql psql -U postgres -d "$DB" -tAc \
  "SELECT count(*) FROM information_schema.sequences WHERE sequence_schema='public' AND sequence_name LIKE 'erp\_%';"
# 期望 33

# 5) ERP 表不得含 tenant_id
docker exec postgresql psql -U postgres -d "$DB" -tAc \
  "SELECT count(*) FROM information_schema.columns WHERE table_name LIKE 'erp\_%' AND column_name='tenant_id';"
# 期望 0

# 6) BaseDO 五列齐全（每张表 5 列）
docker exec postgresql psql -U postgres -d "$DB" -tAc \
  "SELECT count(*) FROM information_schema.columns WHERE table_name LIKE 'erp\_%' AND column_name IN ('creator','create_time','updater','update_time','deleted');"
# 期望 33*5 = 165

# 7) Flyway 历史
docker exec postgresql psql -U postgres -d "$DB" -c \
  "SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;"
# 期望至少 baseline(0), 1, 2, 3，且 success=t

# 8) 幂等：再次启动应用，版本数不增加、无 Validate failed
```

**通过标准**：上述计数全部符合；重启后 Flyway 不重复执行；`erp_*` 表集合与 33 个 DO `@TableName` 完全一致；无 `tenant_id`。

### 6.3 第 3 条：登录、租户关闭、数据权限（system 表生效、ERP 全量可见）、多用户

```bash
BASE=http://127.0.0.1:48080/admin-api

# 1) 不带 tenant-id 登录（关闭租户后应成功）
LOGIN=$(curl -s -X POST "$BASE/system/auth/login" \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin123"}')
echo "$LOGIN" | python3 -c 'import sys,json; d=json.load(sys.stdin); print(d["code"], d.get("data",{}).get("accessToken","")[:12])'
# 期望 code=0，有 accessToken

TOKEN=$(echo "$LOGIN" | python3 -c 'import sys,json; print(json.load(sys.stdin)["data"]["accessToken"])')

# 2) 权限信息可拉取
curl -s "$BASE/system/auth/get-permission-info" -H "Authorization: Bearer $TOKEN" \
  | python3 -c 'import sys,json; d=json.load(sys.stdin); print(d["code"], len(d["data"]["menus"]))'

# 3) 关闭租户后系统用户分页不需要 tenant-id
curl -s "$BASE/system/user/page?pageNo=1&pageSize=10" -H "Authorization: Bearer $TOKEN" \
  | python3 -c 'import sys,json; d=json.load(sys.stdin); print(d["code"], d["data"]["total"])'

# 4) 重复用户（关闭租户后 selectOne 不能命中两行）
docker exec postgresql psql -U postgres -d my-workbench -tAc \
  "SELECT count(*) FROM system_users WHERE username='test';"
# 期望 0 或 1

# 5) 数据权限只作用 system 表：ERP 查询不得出现 dept_id 条件（D-003）
curl -s "$BASE/erp/product/page?pageNo=1&pageSize=1" -H "Authorization: Bearer $TOKEN" >/dev/null
grep -E 'erp_product.*dept_id|dept_id.*erp_product' /tmp/yudao-server.log && echo "FAIL: ERP 被数据权限过滤" || echo "OK: ERP 无 dept_id 条件"

# 6) 启动日志检查：不应出现租户拦截器
grep -E 'TenantLineInnerInterceptor|TenantContextWebFilter|TenantSecurityWebFilter' \
  /tmp/yudao-server.log || echo "OK: no tenant beans in log"
```

**通过标准**：无 `tenant-id` 头可登录、可访问系统接口；`test` 不再重名；`system_users` 查询不含 `tenant_id = ?`，但 system 用户页**仍按角色 `data_scope` 过滤**（D-003 要求保留机制）；ERP 查询不含 `dept_id` 条件；无租户 Bean/Filter；能创建第二个账号并登录（多用户）。

### 6.4 第 4 条：ERP 五域冒烟（product / purchase / sale / stock / finance）

前置：Redis 可用（`docker exec <redis> redis-cli ping` 返回 `PONG`）；已建基础数据。以下用 `python3` 解析 JSON（本机无 jq）。脚本放入 `/tmp/smoke.sh`，不要放进仓库。

```bash
BASE=http://127.0.0.1:48080/admin-api
TOKEN=$(curl -s -X POST "$BASE/system/auth/login" -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin123"}' \
  | python3 -c 'import sys,json; print(json.load(sys.stdin)["data"]["accessToken"])')
AUTH="Authorization: Bearer $TOKEN"

api() { # method path body
  local m=$1 p=$2 b=${3:-}
  if [ -n "$b" ]; then
    curl -s -X "$m" "$BASE$p" -H "$AUTH" -H 'Content-Type: application/json' -d "$b"
  else
    curl -s -X "$m" "$BASE$p" -H "$AUTH"
  fi
}
# 从 {"code":0,"data":123} 取 data
did() { python3 -c 'import sys,json; d=json.load(sys.stdin); assert d["code"]==0, d; print(d["data"])'; }

# --- 基础主数据 ---
UNIT=$(api POST /erp/product-unit/create '{"name":"个","status":0}' | did)
CAT=$(api POST /erp/product-category/create '{"parentId":0,"name":"默认分类","code":"SMOKE","sort":1,"status":0}' | did)
SUP=$(api POST /erp/supplier/create '{"name":"冒烟供应商","status":0,"sort":1}' | did)
CUS=$(api POST /erp/customer/create '{"name":"冒烟客户","status":0,"sort":1}' | did)
ACC=$(api POST /erp/account/create '{"name":"冒烟账户","no":"SMOKE-ACC","status":0,"sort":1}' | did)
WH=$(api POST /erp/warehouse/create '{"name":"冒烟仓库","sort":1,"status":0}' | did)

# --- product（删到最后的清理段，见末尾；理由：product 删不掉被单据明细引用的记录） ---
PROD=$(api POST /erp/product/create "{\"name\":\"冒烟产品\",\"barCode\":\"SMOKE-001\",\"categoryId\":$CAT,\"unitId\":$UNIT,\"status\":0,\"purchasePrice\":10.00,\"salePrice\":20.00}" | did)
api GET "/erp/product/get?id=$PROD"
api PUT /erp/product/update "{\"id\":$PROD,\"name\":\"冒烟产品-改\",\"barCode\":\"SMOKE-001\",\"categoryId\":$CAT,\"unitId\":$UNIT,\"status\":0}"

# --- purchase ---
PO=$(api POST /erp/purchase-order/create "{\"supplierId\":$SUP,\"orderTime\":\"2026-11-15 10:00:00\",\"discountPercent\":0,\"items\":[{\"productId\":$PROD,\"productUnitId\":$UNIT,\"productPrice\":10.00,\"count\":2,\"taxPercent\":0}]}" | did)
api GET "/erp/purchase-order/get?id=$PO"
api PUT /erp/purchase-order/update "{\"id\":$PO,\"supplierId\":$SUP,\"orderTime\":\"2026-11-15 10:00:00\",\"discountPercent\":0,\"items\":[{\"productId\":$PROD,\"productUnitId\":$UNIT,\"productPrice\":10.00,\"count\":3,\"taxPercent\":0}]}"
api PUT "/erp/purchase-order/update-status?id=$PO&status=20"   # 审核
api PUT "/erp/purchase-order/update-status?id=$PO&status=10"   # 反审核（已审核单据不允许删除，见 ErpPurchaseOrderServiceImpl.java:240）
api DELETE "/erp/purchase-order/delete?ids=$PO"

# --- sale ---
SO=$(api POST /erp/sale-order/create "{\"customerId\":$CUS,\"orderTime\":\"2026-11-15 10:10:00\",\"discountPercent\":0,\"items\":[{\"productId\":$PROD,\"productUnitId\":$UNIT,\"productPrice\":20.00,\"count\":1,\"taxPercent\":0}]}" | did)
api GET "/erp/sale-order/get?id=$SO"
api PUT /erp/sale-order/update "{\"id\":$SO,\"customerId\":$CUS,\"orderTime\":\"2026-11-15 10:10:00\",\"discountPercent\":0,\"items\":[{\"productId\":$PROD,\"productUnitId\":$UNIT,\"productPrice\":20.00,\"count\":2,\"taxPercent\":0}]}"
api PUT "/erp/sale-order/update-status?id=$SO&status=20"       # 审核
api PUT "/erp/sale-order/update-status?id=$SO&status=10"       # 反审核（ErpSaleOrderServiceImpl.java:252）
api DELETE "/erp/sale-order/delete?ids=$SO"

# --- stock（其它入库；审核后查库存；再反审核并删除） ---
SI=$(api POST /erp/stock-in/create "{\"supplierId\":$SUP,\"inTime\":\"2026-11-15 10:20:00\",\"items\":[{\"warehouseId\":$WH,\"productId\":$PROD,\"productPrice\":10.00,\"count\":5}]}" | did)
api GET "/erp/stock-in/get?id=$SI"
api PUT /erp/stock-in/update "{\"id\":$SI,\"supplierId\":$SUP,\"inTime\":\"2026-11-15 10:20:00\",\"items\":[{\"warehouseId\":$WH,\"productId\":$PROD,\"productPrice\":10.00,\"count\":6}]}"
api PUT "/erp/stock-in/update-status?id=$SI&status=20"
api GET "/erp/stock/get?productId=$PROD&warehouseId=$WH"   # 期望 count=6
api PUT "/erp/stock-in/update-status?id=$SI&status=10"
api DELETE "/erp/stock-in/delete?ids=$SI"

# --- finance（结算账户 CRUD，必跑；付款单链路待金额单位确认后再跑） ---
api GET "/erp/account/get?id=$ACC"
api PUT /erp/account/update "{\"id\":$ACC,\"name\":\"冒烟账户-改\",\"no\":\"SMOKE-ACC\",\"status\":0,\"sort\":1}"
api DELETE "/erp/account/delete?id=$ACC"

# --- 清理（顺序不能颠倒：产品被单据明细引用就删不掉，见 ErpProductServiceImpl.java:100-132） ---
api DELETE "/erp/product/delete?id=$PROD"
api DELETE "/erp/warehouse/delete?id=$WH"
api DELETE "/erp/supplier/delete?id=$SUP"
api DELETE "/erp/customer/delete?id=$CUS"
api DELETE "/erp/product-unit/delete?id=$UNIT"
api DELETE "/erp/product-category/delete?id=$CAT"
```

**通过标准**：五域每一步 `code=0`；product/purchase/sale/stock 的 create→get→update→（审核→反审核）→delete 闭环成功；已审核单据**必须**先反审核再删（否则 `*_DELETE_FAIL_APPROVE`）；产品**必须**在所有单据删除之后再删（否则 `PRODUCT_DELETE_FAIL_*_EXISTS`）；stock 审核后 `get` 返回 `count=6`；account CRUD 成功；清理后基础数据可按“付款/出入库/订单/产品/供应商/客户/账户/仓库/单位/分类”倒序删除（`docs/_notes/tests.md §5.7`）。若财务“元/分”未确认，付款单链路标 TODO，不计入本次通过。

### 6.5 第 5 条：菜单、前端页面与工作台骨架

```bash
DB=my-workbench

# 1) ERP 菜单 139 条（排除 735 CRM）
docker exec postgresql psql -U postgres -d "$DB" -tAc \
  "SELECT count(*) FROM system_menu WHERE id BETWEEN 597 AND 736 AND id <> 735;"
# 期望 139

docker exec postgresql psql -U postgres -d "$DB" -tAc \
  "SELECT type, count(*) FROM system_menu WHERE id BETWEEN 597 AND 736 AND id <> 735 GROUP BY type ORDER BY type;"
# 期望 1|6, 2|22, 3|111

# 2) 非核心根菜单全部停用（工作台 30000 启用）
docker exec postgresql psql -U postgres -d "$DB" -tAc \
  "SELECT count(*) FROM system_menu WHERE parent_id=0 AND status=0 AND id NOT IN (1,2,597,30000);"
# 期望 0

# 3) ERP 22 个 component 全部命中前端文件
docker exec postgresql psql -U postgres -d "$DB" -tAc \
  "SELECT component FROM system_menu WHERE id BETWEEN 597 AND 736 AND id <> 735 AND type=2 AND component <> '';" \
| while read -r c; do
    f="frontend/apps/web-antd/src/views/${c%.vue}.vue"
    test -f "$f" || echo "MISSING: $c -> $f"
  done
# 期望无输出

# 4) 工作台菜单与页面
docker exec postgresql psql -U postgres -d "$DB" -tAc \
  "SELECT id, path, component, component_name FROM system_menu WHERE id IN (30000,30001) ORDER BY id;"
test -f frontend/apps/web-antd/src/views/workbench/index.vue
grep -q "name: 'Workbench'" frontend/apps/web-antd/src/views/workbench/index.vue

# 5) 前端构建与类型
cd frontend
pnpm build:antd
pnpm check:type
```

**通过标准**：ERP 菜单计数 139/6/22/111；非核心根菜单全部停用；22 个 component 无 MISSING；工作台菜单 2 行、页面文件存在、`defineOptions` 名称正确；构建与类型检查通过；登录后浏览器访问 `/workbench` 不出现 404 fallback，控制台无 `route component is invalid`。

### 6.6 第 6 条：范围、本地改动与回归

```bash
# 1) 后端只启用 system/infra/erp（workbench 若创建则额外一行）
grep -E '^[[:space:]]*<module>yudao-module-' backend/pom.xml
# 期望仅 yudao-module-system、yudao-module-infra、yudao-module-erp（以及可选 yudao-module-workbench）

# 2) server 依赖不得出现其他业务模块
grep -A2 '<artifactId>yudao-module' backend/yudao-server/pom.xml

# 3) 前端固定 web-antd 构建
grep -n '"build:antd"\|"dev:antd"' frontend/package.json
# 期望存在；不要使用 build:ele/dev:ele 作为验收命令

# 4) 本地改动记录：若改过 framework/system/infra 核心，必须有行
cat docs/local-changes.md
# 期望：无核心改动时仍是“阶段一，无任何改动”；有改动时存在日期/文件/理由/升级影响行

# 5) 回归：后端启动 + 登录 + 系统用户分页 + ERP 产品分页
BASE=http://127.0.0.1:48080/admin-api
TOKEN=$(curl -s -X POST "$BASE/system/auth/login" -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin123"}' \
  | python3 -c 'import sys,json; print(json.load(sys.stdin)["data"]["accessToken"])')
curl -s "$BASE/system/user/page?pageNo=1&pageSize=1" -H "Authorization: Bearer $TOKEN" \
  | python3 -c 'import sys,json; print(json.load(sys.stdin)["code"])'   # 期望 0
curl -s "$BASE/erp/product/page?pageNo=1&pageSize=1" -H "Authorization: Bearer $TOKEN" \
  | python3 -c 'import sys,json; print(json.load(sys.stdin)["code"])'   # 期望 0
```

**通过标准**：仅 system/infra/erp（+可选 workbench）启用；无其他模块依赖；前端构建使用 web-antd；`local-changes.md` 与实际改动一致；登录与 ERP 分页返回 `code=0`；不启用模块的菜单不可见。

---

## 7. 决策状态与待确认问题

### 7.1 已确认（D-001 ～ D-007，不再重复询问）

| 问题 | 结论 | 决策 |
|---|---|---|
| 前端用哪个 app | `apps/web-antd`（Ant Design Vue），不混用 `web-ele` | D-001 |
| ERP v1 覆盖哪些子域 | product / purchase / sale / stock / finance / home+statistics **六域全接入** | D-002 |
| 单用户还是多用户；租户/数据权限 | **多用户**；关闭多租户；数据权限机制**保留**，只对 system 内置表生效，ERP 全量可见 | D-003 |
| MySQL 还是 PostgreSQL；Redis 放哪 | PostgreSQL 16（复用已有容器）+ 同 compose 的独立 `redis:7` 服务 | D-004 |
| 是否接受 Flyway | 接受；只管理 `erp_*` / `workbench_*`，官方 system/infra 脚本只做 baseline | D-005 |
| 工作台 v1 要哪些核心动作 | 只做**空白骨架**，不自创功能；后端模块暂不创建 | D-006 |

### 7.2 决策项状态（P-01 ～ P-17，D-007 确认；阶段三执行情况见 D-008）

> 编号与 `docs/decision-log.md` 的「待定事项」表**一一对应**。2026-11-16 用户确认（D-007）：P-01 / P-05 / P-10 / P-13 按建议执行，其余项也按建议执行；下表保留备选与阻塞阶段，供回溯与变更时对照。

| 编号 | 事项 | 建议 | 备选 | 阻塞阶段 |
|---|---|---|---|---|
| P-01 | PG 库名与 schema | 新建库 `my-workbench`，schema `public` | 复用 `postgres` 库 + schema 隔离 | 阶段二 |
| P-02 | 金额/数量精度 | `numeric(24,6)` 占位，阶段三按 Service 的 `BigDecimal` 运算逐列复核后写死 | 金额 `numeric(18,2)`、数量 `numeric(18,4)` | 阶段三；已按 24,6 落库（D-008） |
| P-03 | ID 段 | 菜单 **30000+**、`system_role_menu` **13000+**、`dict_type` 700+、`dict_data` 3100+、新角色 300+（均以 PG 快照上限为准） | 紧跟当前最大值（12940 / 9100 / 353 / 1635 / 163） | 阶段三；role_menu 13000+/13200+ 已用（D-008） |
| P-04 | 未启用模块菜单 | `status=1` 停用（可逆，`filterDisableMenus` 递归隐藏整棵子树），不改官方 SQL | 物理删除（不可逆，丢失上游对照） | 阶段三；已停用 20 个根（D-008） |
| P-05 | 演示数据 | 删除 `id ≥ 100` 的演示用户（含重名 `test` id=111），只留 `admin` | 只删 `test` id=111，其余演示数据保留 | 阶段二 |
| P-06 | ERP 单元测试 | 阶段二**不拷 `src/test`**、删掉 ERP POM 的 test starter 依赖，用 `-Dmaven.test.skip=true` | 补 `yudao-spring-boot-starter-test` 模块 + 3 个 BOM 条目（记 `local-changes.md`） | 阶段二 |
| P-07 | 唯一约束 | 服务层校验 + 普通索引；例外：`erp_stock(product_id, warehouse_id)` 用 `UNIQUE ... WHERE deleted = 0` 部分索引，单据 `no` 同理 | 全部只做服务层校验（最保守） | 阶段三；已落库 13 个部分唯一索引（D-008） |
| P-08 | 官方 PG 脚本是否纳入版本管理 | 不纳入，只记 SHA 与日期；Flyway 从 0 开始 | 把官方脚本也放进 Flyway（baseline 复杂化） | 阶段二 |
| P-09 | 上游测试夹具 `test_convertor.py:164-192` 的定位 | 只作类型/长度**交叉印证**，不照抄整段 | 当作 `erp_purchase_in` 的权威 DDL 直接转写 | 阶段三；仅作交叉印证（D-008） |
| P-10 | 财务金额单位（元/分） | **统一「元」**，在 DDL 注释、VO 注释、前端 label 三处对齐（不改 DO，D-007） | 统一「分」（前端输入换算，改动面更大） | 阶段二（已确认） |
| P-11 | `no` / `order_no` / `remark` 长度 | 只有 `erp_purchase_in` 有夹具证据（**255 / 255 / 1024**）；其余 32 张表建议沿用同一组值但**无证据**，先标 TODO | 全部按片段建议 64 / 64 / 500 | 阶段三；purchase_in 已用 255/255/1024（D-008） |
| P-12 | 明细表 `_item` / `_items` 混用 | **保持源码原样**，不改名（改名要动 DO/Mapper/XML/前端/迁移） | 统一改名（代价高、收益仅为一致性） | 已定，不作为变更项 |
| P-13 | ERP 菜单的角色授权 | 阶段三给 role 1 补 139 条显式授权，**并新建一个 `erp` 角色**给普通用户（否则「多用户」在 ERP 上不成立） | 只补 role 1（普通角色仍看不到 ERP），或给现有演示角色授权 | 阶段三；role 1 + role 300 各 139（D-008） |
| P-14 | 用 JDK 17 还是 21 构建 | 装/切 JDK 17 构建；临时可用 `-Dmaven.compiler.release=17` | 只在 JDK 21 上构建（有 API 泄漏风险） | 阶段二 |
| P-15 | 5 个页面缺 `defineOptions` | 先运行时验证 keep-alive，异常再补（不属核心代码） | 阶段二直接补齐 5 个页面 | 阶段四 |
| P-16 | Flyway `baseline-version` | `0`，让 `V1` 执行；实测不接受则改 `1` 并从 `V2` 起 | 手工执行迁移脚本、不引入 Flyway | 阶段三；baseline 0 已验证（D-008） |
| P-17 | Node / pnpm 版本 | corepack 固定 `pnpm@11.16.0`，Node 取 `.node-version`（24.16.0）或本机 24.18 | 直接用本机 pnpm 11.17.0 | 阶段二 |

---

## 8. 本阶段（第一阶段）交付物清单与“未做/未验证”声明

### 8.1 本阶段交付物

| 交付物 | 路径 | 说明 |
|---|---|---|
| 上游基线 | `docs/upstream.md` | SHA、版本、依赖、数据库路线、复现命令 |
| ERP 结构汇编 | `docs/erp-schema-map.md` | 33 表总览、字段、索引、权限、字典、前端映射、118 条 TODO |
| 侦察笔记 | `docs/_notes/backend-platform.md`、`platform-tenancy-auth.md`、`frontend-platform.md`、`seed-sql.md`、`tests.md`、`consistency.md`、`pg-conventions.md` | 依赖/租户/前端/种子/测试/一致性/PG 约定 |
| 域片段 | `docs/_fragments/erp-*.md` | schema map 的原始片段 |
| PG 对照片段 | `docs/_pg/erp-*.md` | PG 口径对照材料 |
| 决策日志 | `docs/decision-log.md` | D-001 ~ D-006，P-01 ~ P-17 |
| 本地改动记录 | `docs/local-changes.md` | 当前无核心改动 |
| 本计划 | `docs/plan.md` | 目标、基线、阶段任务、决策、风险、验收、待确认问题 |

### 8.2 未做 / 未验证（必须明确）

| 项 | 状态 |
|---|---|
| 复制 ERP 模块、改 POM、构建 | **未做**：本阶段只写方案，未复制/未改任何后端文件 |
| 创建 `my-workbench` 数据库、导入官方 PG 脚本 | **未做**：本阶段未建库、未导入 |
| 编写 ERP 33 表 DDL / 33 序列 | **未做**：阶段三产出；当前只有 schema map 反推建议 |
| 编写 Flyway 迁移与 baseline | **未做**：仅设计；Flyway 依赖/版本/兼容性未验证 |
| 清理 `test` 重名用户、停用未启用菜单、补 ERP 授权 | **未做**：`test` 去重在阶段二手工执行一次（否则登录直接失败），全部动作在阶段三并入 V2 |
| 修改后端 `yudao.tenant.enable`、前端 `VITE_APP_TENANT_ENABLE` | **未做**：阶段二执行 |
| 数据权限（D-003：机制保留、只对 system 表生效） | **未做**：不改 `data_scope`、不改 customizer；阶段二只需验证 ERP 查询无 `dept_id` 条件 |
| 工作台前端骨架与菜单 30000/30001 | **未做**：阶段四执行 |
| 后端 `yudao-module-workbench` | **未做**：默认不创建（D-006） |
| 五域 HTTP 冒烟 | **未做**：阶段五执行；当前没有 ERP 表，跑不了 |
| 前端 `pnpm build:antd` / `pnpm check:type` | **未做**：本阶段未执行前端构建 |
| 后端 `mvn package` | **未做**：本阶段未执行后端构建 |
| 官方 ERP DDL | **不存在、未获取、未下载**：两个 checkout 与 MySQL/PG 种子均无 `CREATE TABLE erp_*` |
| 官方 PG 快照的完整业务正确性 | **未验证**：只核对了行数/最大 id/ERP 子树一致性/角色菜单 0 条；未逐行审计 2162 条菜单与 1552 条 role_menu 的业务正确性 |
| Flyway 与 dynamic-datasource/Quartz 的兼容性 | **未验证**：阶段三实测；冲突时按 D-005 停手 |
| JDK 17 构建 | **未验证**：本机只有 JDK21；需安装 JDK17 或用 `release=17` |
| Redis 可用性 | **未验证/未创建**：本机当前只有 PG 容器 |
| 菜单 component 的运行时命中 | **未验证**：静态核对 22 个文件存在；运行时需浏览器/日志确认 |
| 5 个页面 keep-alive 行为 | **未验证**：需运行时验证；缺 `defineOptions` |
| 财务“元/分”最终口径 | **未确认**：阶段三前必须定稿 |
| Node/pnpm 与 `packageManager` 完全一致 | **未验证**：本机 pnpm 11.17.0 vs 11.16.0 |
| 用户原始 6 条验收的逐字表述 | **TODO**：任务只给出归纳要求；§6 为按硬约束归纳的六组，执行前需用户确认 |

---

## 附录 A：阶段三 DDL 生成检查清单（可直接作为 PR 检查项）

- [ ] 33 个 DO 的 `@TableName` 与 33 个 DDL 表名一一对应，无多无少。
- [ ] 33 个 `@KeySequence` 与 33 个 `CREATE SEQUENCE <table>_seq` 完全一致（注意 `_items_seq` 复数）。
- [ ] 每张表有 `creator/create_time/updater/update_time/deleted` 五列，类型/默认值与 `docs/_notes/pg-conventions.md §2` 一致。
- [ ] 所有 ERP 表无 `tenant_id`、无 `dept_id`、无物理外键。
- [ ] 主键 `pk_<table>`，索引 `idx_<table>_NN`，无重复/未使用索引。
- [ ] 金额/数量列全部 `numeric(24,6)` 并标 TODO；金额单位“元”已在 DDL 注释写明。
- [ ] `no` / `order_no` / `remark` 长度与 `account_id` 可空性按 P-11 决策。
- [ ] `erp_stock(product_id, warehouse_id)` 部分唯一索引已评估。
- [ ] 迁移脚本幂等：`IF NOT EXISTS` / `ON CONFLICT DO NOTHING` / 精确 `WHERE`。
- [ ] 官方 SQL 未被修改；Flyway 只新增 `erp_*` / `workbench_*`。
- [ ] `docs/local-changes.md` 与实际核心改动一致。

## 附录 B：本计划引用的笔记小节索引

| 主题 | 笔记 |
|---|---|
| 依赖、POM、组件扫描、构建、JDK | `docs/_notes/backend-platform.md §1-§6` |
| 多租户、数据权限、权限校验、字典、菜单映射、错误码 | `docs/_notes/platform-tenancy-auth.md §0-§6` |
| Vben5、web-antd、菜单/路由、请求层、页面范式、已知坑 | `docs/_notes/frontend-platform.md §1-§8` |
| MySQL 公开种子、ERP 菜单/字典/角色、ID 规划、未启用菜单 | `docs/_notes/seed-sql.md §1-§9` |
| ERP 测试、冒烟路径、阻塞项 | `docs/_notes/tests.md §0-§6` |
| 跨域一致性、字段冲突、权限闭合、种子冲突、TODO | `docs/_notes/consistency.md §0-§8` |
| PostgreSQL 类型、BaseDO、序列、精度、唯一键、Flyway | `docs/_notes/pg-conventions.md §1-§8` |
| 上游 SHA、版本、依赖、数据库路线 | `docs/upstream.md` |
| ERP 33 表/376 字段/112 权限 | `docs/erp-schema-map.md §0-§C` |
| 已确认决策 | `docs/decision-log.md D-001~D-006、P-01~P-17` |
| 本地核心改动登记 | `docs/local-changes.md` |

---

**结论**：本计划在“只启用 system/infra/erp、单体、web-antd、PostgreSQL、反推 DDL、关闭租户（数据权限只作用 system 表）、不升级大版本”的约束下，给出了阶段二至五的可执行路径。最大不确定项是 ERP DDL 反推与财务金额单位；二者必须在阶段三前用实测/业务确认收敛，否则不应进入阶段五正式验收。
