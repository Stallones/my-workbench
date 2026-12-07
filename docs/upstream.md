# Upstream 基线

侦察时间：2026-11-15。三个仓库均为 `--depth 1` 浅克隆，本地路径相对项目根目录。

| 用途 | 仓库 | 分支 | Commit SHA | 提交时间 | 本地路径 |
|---|---|---|---|---|---|
| 后端底座（将作为项目基线） | https://gitee.com/yudaocode/yudao-boot-mini | master-jdk17 | `b3eedb523fe85270c342d22e7d4f376e6f77b111` | 2026-10-31 16:25:54 +0800 | `backend/` |
| 主仓（只读参考，ERP 源码来源） | https://gitee.com/zhijiantianya/ruoyi-vue-pro | master-jdk17 | `4db71a7d9a5a394cb8c0ead2fb38ff6c1f9ec2a1` | 2026-11-13 21:02:51 +0800 | `_ref/ruoyi-vue-pro/` |
| 前端 | https://gitee.com/yudaocode/yudao-ui-admin-vben | master | `9c86ca4c05a2333100fbc7615c155e504149fb16` | 2026-11-13 21:04:06 +0800 | `frontend/` |

## 版本对齐核对（已核实）

- 后端 `pom.xml`：`revision = 2026.10-SNAPSHOT`，`java.version = 17`，`spring.boot.version = 3.5.15`。
- 主仓 `yudao-module-erp/pom.xml` 父版本使用 `${revision}`，与 mini 同属 2026.10 线，可直接拷入。
- 前端 `package.json`：`version = 5.7.0`，`yudao-version = 2026.10.0-snapshot`，`packageManager = pnpm@11.16.0`。
- 结论：后端 revision 与前端 yudao-version 对得上（2026.10 线）。前端 monorepo 内部 `apps/web-antd` 自身版本为 `5.8.0`，属 monorepo 包版本，不是 yudao 版本，勿混淆。

## 本机工具链（侦察时）

- Node `v24.18.0`（满足 `^22.18.0 || ^24.12.0`）、pnpm `11.17.0`（满足 `>= 11.0`）
- JDK `21.0.12`（项目 target 17；后续如需严格 17 再切）
- Maven `3.9.16`、Docker `29.9.3`
- 网络：gitee 可达；github.com 在本环境超时（本次全部使用 gitee 源）

## 已核实的关键事实

1. mini 根 `pom.xml` 的 `<modules>` 中 `yudao-module-erp` 被注释，且 mini 仓库内**没有** ERP 源码；`yudao-server/pom.xml` 中 ERP 依赖同样被注释。ERP 必须从主仓同分支整模块拷入。
2. 主仓 `yudao-module-erp` 只依赖 `yudao-module-system` + framework starters（web/security/mybatis/redis/excel/test），不依赖 infra。
3. ERP 全部 33 个 DO 均 `extends BaseDO`，**没有** `TenantBaseDO`。注意：这**不**代表租户拦截器会忽略 ERP 表——`TenantDatabaseInterceptor` 只对 `TenantBaseDO` 或带 `@TenantIgnore` 的实体放行，`BaseDO` 实体在 `yudao.tenant.enable=true` 时仍会被拼 `tenant_id` 条件。本项目阶段五前按 D-003 关闭租户，阶段六已按 D-012 删除租户功能（见文末升级注意），因此 ERP 表不需要 `tenant_id` 列。
4. 主仓与 mini 的 `sql/mysql/ruoyi-vue-pro.sql` 中**没有** `erp_%` 建表语句（`CREATE TABLE erp_` 计数为 0）；官方 ERP DDL 不在仓库内，本次不下载/不复制官方 ERP SQL。
5. 但同一份公开 SQL 中**已有** ERP 菜单与字典种子：ERP 根菜单 id `597`（`/erp`），并有产品/采购/销售/库存/财务等菜单与按钮权限；`erp_stock_record_biz_type`（dict_type id 77）、`erp_audit_status`（id 78）及对应字典数据也在其中。第三阶段应优先复用/校验这些种子，而不是另造。
6. 同一份 SQL 还包含大量未启用模块（pay/bpm/mp/member/mall/crm/ai/iot/mes/wms/im/hrm/cms/fms/pms/oa/eam 等）的根菜单，以及预置的「工作台」根菜单 id `22429`（`/workbench`）。这些在只启用 system/infra/erp 时会导致菜单指向不存在的页面，需要在种子层处理（详见 plan.md）。
7. `sql/mysql/ruoyi-vue-pro.sql` 现有 `system_menu` id 最大约 `25343`，`system_role_menu` id 最大约 `12498`，角色 1 为 `super_admin`。
8. 多租户开关：`yudao.tenant.enable`（`TenantProperties`，`YudaoTenantAutoConfiguration` 上 `@ConditionalOnProperty(prefix = "yudao.tenant", value = "enable", matchIfMissing = true)`）。本地阶段六已删除该配置与租户 starter。
9. 前端菜单组件解析：`apps/web-antd/src/router/access.ts` 使用 `import.meta.glob('../views/**/*.vue')`，后端 `system_menu.component` 必须写成 `erp/product/product/index` 这类相对 `views/` 的路径（现有 ERP 菜单正是此格式）。

## 数据库路线补充（2026-11-15 核实，覆盖原 brief 的 MySQL 假设）

- 官方提供完整的 PostgreSQL 初始化脚本：`backend/sql/postgresql/ruoyi-vue-pro.sql`（8310 行）与 `quartz.sql`；主仓同路径一致。
- PG 脚本同样**不含** ERP 建表语句（`CREATE TABLE ... erp_` 计数为 0），但**已含** ERP 菜单与字典（`/erp` 根菜单 id 597、`erp/product/product/index` 等 component、`erp_audit_status` / `erp_stock_record_biz_type`）。
- PG 脚本的审计列写法：`creator varchar(64) NULL DEFAULT ''`、`create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP`、`updater varchar(64) NULL DEFAULT ''`、`update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP`、`deleted int2 NOT NULL DEFAULT 0`。`deleted = 0` 在 PG 下成立。
- 主键采用 `CREATE SEQUENCE <table>_seq` + `int8`；MyBatis-Plus 的 `id-type: NONE` 在 PG 下由 `IdTypeEnvironmentPostProcessor` 自动切为 `INPUT`，配合 DO 上的 `@KeySequence` 取序列值。
- PG JDBC 驱动在 `yudao-spring-boot-starter-mybatis/pom.xml` 中是 `optional`；`sql/tools/README.md` 明确要求把 `org.postgresql:postgresql` 加到 `yudao-server/pom.xml`。
- `SqlDialectUtils` 已支持 PostgreSQL 方言（日期格式化、limit、fromDual 等）。
- ERP 统计 Mapper XML（`ErpSaleStatisticsMapper.xml:13-15`、`ErpPurchaseStatisticsMapper.xml`）内含 `TenantContextHolder.getTenantId() != null` 时追加 `tenant_id = ?` 的条件；租户关闭后该条件不会拼出，因此与 ERP 表无 `tenant_id` 的事实一致。
- 本机现有容器：`postgresql`（`pgvector/pgvector:pg16`，PG 16.15，`127.0.0.1:5433 -> 5432`，用户 `postgres`，库 `postgres`）；容器内无 Redis。

## 复现命令

```bash
git clone --depth 1 --single-branch -b master-jdk17 https://gitee.com/yudaocode/yudao-boot-mini.git backend
git clone --depth 1 --single-branch -b master-jdk17 https://gitee.com/zhijiantianya/ruoyi-vue-pro.git _ref/ruoyi-vue-pro
git clone --depth 1 --single-branch -b master https://gitee.com/yudaocode/yudao-ui-admin-vben.git frontend
```

> mini 首次克隆曾因 TLS 中断失败，重试时使用 `-c http.version=HTTP/1.1 -c http.postBuffer=524288000` 成功。

## 本地删除多租户后的升级注意（2026-11-17，D-012）

- 本地已删除 `yudao-spring-boot-starter-biz-tenant` 整目录（基线 29 个跟踪文件；备份含 `.flattened-pom.xml` 共 30 个）、system 租户模块（24 文件）与 `TenantCommonApi`，并去掉 `TenantBaseDO` / `TenantUtils` / `TenantContextHolder` / `@TenantIgnore` / `TenantJob` / `tenant-id` / `visit-tenant-id` 等耦合；删除清单见 `docs/phase6-report.md` §3 与 `docs/local-changes.md`「阶段六」。
- 从上游更新 framework / system / infra 时：不要把租户 starter 加回 `<modules>` 或依赖，不要恢复 `yudao.tenant.*` 配置；相关文件冲突按本地无租户版本处理，改完跑 `mvn -Dmaven.compiler.release=17 -Dmaven.test.skip=true clean package` 与 `docs/runbook-local.md` 的登录/菜单冒烟。
- `system_*` / `infra_*` 的 `tenant_id` 列仍保留（`NOT NULL DEFAULT 0`），但代码不再读写/过滤；上游新 SQL/DO 若带租户字段，可保留列，但不要恢复租户拦截器或 `TenantBaseDO`。
- 数据库升级：本地 Flyway V1–V8 管理 `erp_*`、workbench 与租户清理（V8 递归删除 13 条租户菜单 + 36 条授权并 DROP `system_tenant*`）。官方 PG 种子重导入且保留 `flyway_schema_history` 时 V8 **不会**重跑；需确认租户菜单/表已删，或重建空库后让 Flyway 全量执行。
- 保留项：`RoleCodeEnum.TENANT_ADMIN`、`AdminUserServiceImpl:305` 的保护检查（角色 109/111 仍在）；代码生成器对 `tenant_id` 的跳过/声明；`.http` 示例中的 `tenant-id` 头。上游若删除/重命名这些，升级时同步调整。
- 前端已清理 `apps/web-antd` 的租户页面/API/切换器/登录租户下拉与 `tenant-id`/`visit-tenant-id` 请求头；共享 `@vben/stores` / `@vben/hooks` 的租户能力保留给其他 app，**不要**整体删除。共享语言包仅删无引用的 `tenantMode` 文本。
- **未启用模块残留清理（2026-11-18，D-013）**：V9 删除未启用模块字典（类型 345 → 27、数据 1558 → 127），V10 删除 20 个停用根菜单整树（1,825 行）与 1,081 条授权；web-antd 删除 2,788 个文件；web-ele 先删 2,780 个模块文件，随后连同 web-antdv-next、web-naive、web-tdesign 整目录删除（B10，`frontend/apps` 只保留 web-antd）。上游新增这些模块的菜单/字典/前端页面时，按「未启用模块」处理：不要合入本地，除非同时重导种子并恢复前端目录。
