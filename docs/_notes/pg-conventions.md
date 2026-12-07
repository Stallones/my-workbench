# PostgreSQL DDL 约定（阶段三建表用）

依据：`backend/sql/postgresql/ruoyi-vue-pro.sql`（官方 PG 初始化脚本，2026-11-15 核对）与 `backend/sql/postgresql/quartz.sql`。
本文件是 `docs/erp-schema-map.md` §0 的展开版；阶段三所有 `erp_*` / `workbench_*` 建表语句必须遵守。

## 1. 类型映射（Java → PG）

| Java 类型 | PG 类型 | 说明 / 依据 |
|---|---|---|
| `Long` | `int8` | 官方脚本主键与关联 id 全用 `int8`（`ruoyi-vue-pro.sql:7983`） |
| `Integer` | `int2`（枚举/状态/小整数）或 `int4`（计数/天数/排序） | 官方脚本 `status int2`（:7994）、`sex int2`（:7992）、排序类用 `int4` |
| `String` | `varchar(n)` | 长度按 SaveReqVO 的 `@Size` 或前端 `maxlength`；两者都无时标 TODO，先给保守长度 |
| `BigDecimal` | `numeric(p,s)` | 金额与数量，精度见 §4 |
| `Boolean` | `bool` | 官方脚本共 17 处 `bool` |
| `LocalDateTime` | `timestamp` | 官方脚本全用 `timestamp`，不用 `timestamptz` |
| `LocalDate` | `date` | — |
| JSON 字段 | `jsonb` | 当前 ERP 33 个 DO 无 JSON 字段；后续工作台模块新增时使用 |

> MySQL 的 `tinyint` → PG `int2`；`int` → `int4`；`datetime` → `timestamp`；`decimal` → `numeric`；`bit(1)` → 不要用，见 §2。

## 2. BaseDO 审计列（每张表固定追加，顺序放最后）

```sql
creator     varchar(64)  NULL DEFAULT '',
create_time timestamp    NOT NULL DEFAULT CURRENT_TIMESTAMP,
updater     varchar(64)  NULL DEFAULT '',
update_time timestamp    NOT NULL DEFAULT CURRENT_TIMESTAMP,
deleted     int2         NOT NULL DEFAULT 0
```

依据 `ruoyi-vue-pro.sql:7997-8001`。`deleted` 用 `int2` 而不是 `bool`，因为 `BaseDO` 是 `Integer`，且 `@TableLogic` 拼的是 `deleted = 0`。

**不要**给 ERP 表加 `tenant_id`（D-003 关闭租户）。官方 PG 脚本里 system/infra 表都有 `tenant_id int8 NOT NULL DEFAULT 0`，那是给租户功能用的，ERP 表不跟随。

## 3. 主键与序列

`mybatis-plus.global-config.db-config.id-type=NONE` 在 PG 下由 `IdTypeEnvironmentPostProcessor` 切成 `INPUT`，取值靠 DO 上的 `@KeySequence("<table>_seq")`。因此**每张表都要建同名序列**：

```sql
CREATE SEQUENCE erp_product_seq START 1;
```

- 有新表时序列名必须与 DO 的 `@KeySequence` 完全一致（`erp_product_seq`、`erp_sale_order_seq` …）。
- 有种子行的表才把 `START` 设为 `max(id)+1`（官方脚本 `system_users_seq START 241`，`:8064-8065`）；ERP 表不预置业务数据，一律 `START 1`。
- 主键列写 `id int8 NOT NULL`，不要写 `DEFAULT nextval(...)`——MyBatis-Plus 自己取序列值。
- 主键约束命名与官方一致：`ALTER TABLE <t> ADD CONSTRAINT pk_<t> PRIMARY KEY (id);`（`:8005`）。
- 索引命名：`idx_<table>_NN`，两位序号（`:8007-8010`）。

## 4. 金额与数量精度

- 当前取值：金额 `numeric(24,6)`、数量 `numeric(24,6)`，作为**占位**（P-02）。
- 依据：ERP 源码对 BigDecimal 无精度校验，前端金额 `precision: 2`、数量多为 `precision: 0~2`。
- 阶段三逐列复核：以 Service 中 `BigDecimal` 运算（乘法/除法是否保留 6 位）和 Excel 导入导出格式为准，复核后在迁移脚本里写死，不再保留 TODO。
- 交叉印证（**只作参考，不作为官方 DDL 使用**）：主仓公开测试夹具 `_ref/ruoyi-vue-pro/sql/tools/test_convertor.py:164-192` 里有一个 `erp_purchase_in` 的建表样例（转换器单测用）。与我们的建议对比：`decimal(24,6)`、`file_url varchar(512)`、`UNIQUE(no)`、`idx_order_id` 一致；但 `no` / `order_no` 是 `varchar(255)`（片段建议 64）、`remark` 是 `varchar(1024)`（片段建议 500）、`account_id` 是 `NOT NULL`（片段标「待确认」）、`payment_price` / `other_price` 有 `DEFAULT 0`（片段标未知）。**这些差异记为 P-11，不按夹具定稿**；夹具还带 `tenant_id`，按 D-003 不能照抄。该夹具仅覆盖 1 张表，其余 32 张仍按反推处理。

## 5. 唯一索引与逻辑删除

ERP 的部分唯一性只在 Service 层校验（如 `erp_product_unit.name`、`erp_product_category(parent_id,name)`）。**不要**直接加 `UNIQUE`：`BaseDO` 是逻辑删除，删除后的同名记录仍占用唯一键，业务上会“删了却建不回来”。

三种可选做法，阶段三定一种并记录：
1. 只保留服务层校验 + **普通索引**（最保守，不改业务行为）；
2. `UNIQUE (col) WHERE deleted = 0` 部分索引（PG 天然支持，MySQL 不支持，需在 Service 捕获唯一冲突转业务异常）；
3. 唯一键包含 `deleted_time`（需要给 `BaseDO` 加字段，违反“不改框架核心”，不推荐）。

默认建议方案 1。

## 6. 执行与迁移

- ERP DDL 与种子全部走 Flyway 版本化脚本（D-005），例如 `backend/yudao-server/src/main/resources/db/migration/V1__erp_schema.sql`、`V2__erp_menu_seed.sql`。
- system/infra 由官方 PG 脚本初始化，Flyway 只 `baseline-on-migrate`，不接管、不修改官方 SQL。
- 脚本必须幂等可重跑：`CREATE SEQUENCE IF NOT EXISTS`、`CREATE TABLE IF NOT EXISTS`、种子用 `INSERT ... ON CONFLICT (id) DO NOTHING`。
- 严禁在脚本里写死数据库密码 / Redis 密码；连接信息只进 `application-local.yaml`、`.env` 或环境变量。

## 7. 官方 PG 种子的可用性结论（2026-11-15 核对）

| 项目 | MySQL 脚本 | PG 脚本 | 结论 |
|---|---|---|---|
| `system_menu` 行数 / 最大 id | 3439 / 25343 | 2162 / 12939 | PG 脚本是较旧快照，但 **system(122) / infra(76) / erp(139) 三棵子树逐行一致**，无缺失、无多余 |
| ERP 字典类型 | `erp_stock_record_biz_type`(77)、`erp_audit_status`(78) | 同 | 一致 |
| ERP 字典数据 | 22 条（20 + 2） | 同 22 条 | 一致 |
| ERP 建表 DDL | 无 | 无 | 需自建（D-002） |
| `system_role_menu` | 2086 行 / max 12498 | 1552 行 / max 9099 | 差异全在未启用模块 |

→ **结论：直接用官方 PG 脚本初始化，不需要 `sql/tools/convertor.py` 重新生成。**
→ 但要注意：PG 脚本里仍有 20 个未启用模块的根菜单（`/pay`、`/bpm`、`/mp`、`/report`、`/member`、`/mall`、`/crm`、`/ai`、`/iot`、`/mes`、`/wms`、`/im`、`/hrm`、`/cms`、`/fms`、`/pms`、`/oa`，以及 3 个外链菜单），需在 Flyway 种子里停用（P-04）。
→ PG 脚本**没有** `/workbench` 根菜单（MySQL 脚本里的 id 22429 在 PG 快照中不存在）。工作台根菜单需自建，id 取 `system_menu` 当前最大值之后（建议从 30000 起，P-03）。

## 8. 租户关闭的附带处理（D-003）

- 后端 `application-local.yaml`：`yudao.tenant.enable: false`。
- 前端 `apps/web-antd/.env*`：`VITE_APP_TENANT_ENABLE=false`（两边必须一致，否则前端仍会带租户头）。
- **种子里的重名用户必须清理**：PG 脚本 `system_users` 有两条 `username='test'`（id 104、111），`tenant_id` 不同。租户关闭后 `AdminUserMapper.selectByUsername` 用 `selectOne`，会抛 `TooManyResultsException`，登录直接不可用。同样 `admin` 与 `yudao` 的口令哈希重复但用户名不重复，无影响。
  → 在 Flyway 种子里删除 id ≥ 100 的演示用户，或至少去重 `test`（保留 id 104）。阶段三执行。
