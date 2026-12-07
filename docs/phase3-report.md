# 阶段三执行记录（2026-11-16）

> 对应 `docs/plan.md §3.2`，决策依据 `docs/decision-log.md` D-005 / D-007 与 P-02 / P-03 / P-04 / P-05 / P-07 / P-11 / P-13 / P-16。
> 结论：**ERP 33 张表、33 个序列已由 Flyway V1 建好；V2 完成菜单授权与清理；基线 0 + 重启幂等均验证通过。**

## 1. 做了什么

| 项 | 动作 | 结果 |
|---|---|---|
| 3.2.1 V1 DDL | 新增 `backend/yudao-server/src/main/resources/db/migration/V1__erp_schema.sql`：33 张 `erp_*` 表、33 个序列、33 个主键约束、索引与部分唯一索引；固定追加 BaseDO 5 列；无 `tenant_id`、无外键 | 在已有库与全新库均执行成功 |
| 3.2.2 建表口径 | 按 `docs/erp-schema-map.md` 逐列生成：376 个业务字段、`numeric(24,6)`、`int2/int4/int8`、`bool`；`account_id` 按 8 表矩阵（两张订单 NULL，其余 6 张 NOT NULL）；`erp_purchase_in` 的 `no/order_no=255`、`remark=1024`；P-07 仅对 12 张单据的 `no` 与 `erp_stock(product_id, warehouse_id)` 建 `UNIQUE ... WHERE deleted = 0` | 见 §2 校验 |
| 3.2.3 V2 种子 | 新增 `V2__seed_erp_grants_and_menu_cleanup.sql`：前置校验官方基线；清理 `id >= 100` 演示用户；停用 20 个非核心根菜单；新建 `erp` 角色（id 300）；给 role 1 与 role 300 各补 139 条 ERP 菜单授权（id 段 13000+/13200+） | 全部计数通过；V2 是一次性迁移，不可手工重放（见 §3.7） |
| 3.2.4 Flyway | `yudao-server/pom.xml` 增加 `flyway-core` 与 `flyway-database-postgresql`（Boot BOM 管理，11.7.2）；`application-local.yaml` 增加 `spring.flyway`（baseline-on-migrate=true、baseline-version=0、validate-on-migrate=true、out-of-order=false） | baseline 0 → V1 → V2 自动执行 |

## 2. 验收证据

### 2.1 表 / 序列 / 审计列

```text
erp_* 表        33
erp_* 序列      33
tenant_id 列     0
BaseDO 五列     165（33 × 5）
```

### 2.2 DO 一致性（脚本比对，非人工抽查）

```text
@TableName 集合与 DDL 表名集合：33 = 33，完全一致
@KeySequence 集合与 DDL 序列集合：33 = 33，完全一致
DO 字段（驼峰转下划线）与 DDL 列：33 张表 0 处缺失/多余
Java 类型 → PG 类型：376 个字段 0 处不匹配
```

脚本只做只读比对，未写入仓库。

### 2.3 Flyway 历史与幂等

```text
installed_rank | version | description                      | success
1              | 0       | yudao-official-pg-baseline       | t
2              | 1       | erp schema                       | t
3              | 2       | seed erp grants and menu cleanup | t
```

- 第二次启动：`Successfully validated 3 migrations`、`Schema "public" is up to date. No migration necessary.`，历史仍 3 行。
- 校验和：用 Flyway 11.7.2 同一 CRC32 算法对源码与 jar 内 V1/V2 复算，与 `flyway_schema_history` 一致，`validate-on-migrate=true` 通过。
- 空库启动：V2 前置校验直接失败，日志明确提示「缺少 yudao 官方表结构：请先执行 …ruoyi-vue-pro.sql 与 quartz.sql」，不会半初始化成功（V1 会先建表，属预期）。

### 2.4 种子结果（主库）

| 检查 | 结果 |
|---|---|
| `system_menu` ERP 节点（597–736，排除 735） | 139（1=6 / 2=22 / 3=111） |
| role 1 ERP 授权 | 139 |
| role 300（`erp`）ERP 授权 | 139 |
| 启用根菜单（`parent_id=0 AND status=0 AND id NOT IN (1,2,597)`） | 0 |
| `system_users` | 1（仅 admin） |
| `system_user_post` 演示残留（评审补充） | 已清理 `user_id >= 100` 的 9 行；官方基线自带的 1 行孤儿 `system_user_role`（user_id=2）未动 |

### 2.5 运行时回归

```text
连续登录 20 次                      → ok=20 fail=0
日志 ERROR / getMaxRows / statement closed → 0 / 0 / 0
21 个 ERP 列表/分页接口             → 全部 code=0（product-category 无 /page，用 /list 验证 code=0）
purchase/sale statistics summary + time-summary → code=0
```

多用户（角色 300）验收：临时创建 `erpuser`（user 241，仅 role 300）后：

```text
21 个 ERP 列表/分页接口 + 4 个统计接口 → code=0
system/user/page（负向）              → 403 没有该操作权限（role 300 只授 ERP 菜单，符合预期）
```

验证完成后测试账号及其 token 已删除，`system_users` 恢复为仅 `admin`；role 300 的 139 条授权保留。

> 期间发现并修复一个旧缓存问题：erpuser 首次调 `/erp/product/page` 返回 403，而 `get-permission-info`
> 已包含 `erp:product:query`。原因是 Redis 中 `menu_role_ids:600` 缓存为空集合——阶段二 admin 访问
> 产品接口时写入，当时 V2 还没给任何角色授 ERP 菜单；admin 因超管兜底不受影响，普通角色被拒。
> 删除该 key 后缓存回源为 `[1,300]`，接口恢复 code=0。Flyway 直接写 `role_menu` 绕过了管理后台的
> 缓存失效逻辑，只在「沿用旧 Redis + 首次执行 V2」的环境出现；全新环境不会复现。清理命令见
> `docs/runbook-local.md §3`。

写路径冒烟（验证序列、NOT NULL、库存联动）：

```text
创建单位/分类/仓库/账户/产品/供应商   → id 均为 1（序列从 1 开始）
创建采购订单（1 条明细）              → no=CGDD20261116000001，totalPrice=21
订单审核 → 创建采购入库 → 入库审核    → erp_stock.count=2，erp_stock_record=1 条
```

> 上述冒烟数据仍保留在本地库（1 单位、1 分类、1 仓库、1 账户、1 产品、1 供应商、1 订单、1 入库、1 库存、1 库存流水），便于阶段四/五联调；如需清空可恢复 `pg_dump` 快照。

### 2.6 独立评审结论（V1 / V2）

两轮只读评审（V1 DDL；V2/Flyway）结论：**无阻塞、无 major**。

- V1：33 表 / 33 序列、376 个字段、165 个审计列、13 个部分唯一索引、`account_id` 8 表矩阵、P-11 长度均逐项核对通过；0 处列缺失、0 处类型不匹配；PG 语法、索引名、标识符均有效。
- V2：历史校验和用 Flyway 11.7.2 同一 CRC32 算法对源码与 jar 复算一致；139 条授权公式、role 300 字段、根菜单停用范围、无重复授权均核对通过。

评审发现及处理：

1. V2 文件头「可重复执行」不成立 → 已在 §3.7 与 runbook 标注「一次性迁移、不可手工重放」，未改已应用脚本。
2. 旧 Redis 权限缓存导致 product 403 → 已复现、清理并写入 runbook（§2.5）。
3. `system_user_post` 残留 9 行演示关联 → 已清理（§2.4）。
4. base `application.yaml` 未关闭 Flyway，dev/test profile 会误跑 PG 脚本 → 已改为默认关闭、仅 local 开启。

遗留到阶段四（均为应用层/文档层，不改已应用的 V1）：

- **库存明细 `total_price` 空值风险。** 4 张库存明细表的 `total_price` 为 `NOT NULL` 且无默认值，`ErpStockIn/Out/Move/CheckServiceImpl` 用 `MoneyUtils.priceMultiply(productPrice, count)` 计算，`productPrice` 为空时返回 null，而对应 SaveReqVO 的 `productPrice` 没有 `@NotNull`。正常 UI 会传 0，直接调 API 可能触发 NOT NULL。建议给 4 个 VO 的 `productPrice` 加 `@NotNull`，或在 Service 空值置 0。
- **采购订单/退货明细缺 `@Valid`。** `ErpPurchaseOrderSaveReqVO.items`、`ErpPurchaseReturnSaveReqVO.items` 未级联嵌套校验，缺失 `count/warehouseId/orderItemId` 时会在 DB 层报 NOT NULL；销售侧同类但不报错（明细列可空）。建议补 `@Valid` 或 Service 显式校验。
- **列注释未落库。** V1 只有表注释，没有 `COMMENT ON COLUMN`；`erp-schema-map.md §0.5` 要求的状态语义注释计划在阶段四补一个迁移（工作台骨架顺延为 V4）。
- **V1 头注释与 plan §3.2.2 称 `BaseDO.deleted` 为 `Integer`，实际声明是 `Boolean`。** `int2 + 0/1` 与官方 PG 口径、`@TableLogic` 行为均一致，结论不变；只修正说明，不改已应用脚本。

## 3. 与计划的偏差

1. **V3 未在本阶段创建。** `docs/plan.md §3.2.4` 的文件清单列了 `V3__workbench_skeleton.sql`，但工作台骨架属于阶段四（§3.3，D-006）。本阶段只交付 V1/V2，Flyway 历史因此只有 0/1/2；阶段四先补 V3 列注释迁移，工作台骨架顺延为 V4。
2. **P-02 仍为占位精度。** 全部金额/数量按 `numeric(24,6)` 落库，未逐列细分；逐列复核留到有真实业务数据/统计 SQL 时做。
3. **P-11 仍只有一张表有证据。** `erp_purchase_in` 使用夹具的 255/255/1024；其余 32 张表使用 schema map 的建议长度（64/32/100/500/512 等），未当官方事实。
4. **V1 由脚本生成、人工复核。** 生成器解析 `docs/erp-schema-map.md` 的字段表与索引建议，未从官方 SQL 复制任何内容；生成器不进仓库。
5. **P-10 的 VO 注释/前端 label 对齐留到阶段四。** V1 文件头已声明「金额单位统一为元」，但财务 VO 注释与前端 `data.ts` 里的单位文案尚未逐处改成「元」；按 D-007 属阶段三/四工作，阶段四联调时一并处理。
6. **旧 Redis 环境需手工清理权限缓存。** Flyway V2 直接写 `system_role_menu`，不经过管理后台的缓存失效逻辑；若 Redis 中残留授权前写入的 `menu_role_ids:*` / `permission_menu_ids:*`，`@PreAuthorize` 会误判 403（admin 因超管兜底不暴露）。本次已复现并清理 `menu_role_ids:600`，runbook 已补清理命令；全新环境（空 Redis + 空库）不受影响。
7. **V2 是一次性迁移，不要手工重放。** 文件头的「可重复执行」只对角色/授权插入成立；`DELETE FROM system_users WHERE id >= 100` 与根菜单 `UPDATE` 在已有真实用户、或在阶段四加入菜单 30000 之后重放，会误删用户/误停用菜单。Flyway 不会重跑已应用的版本，正常启动与升级不受影响；评审时已把该边界写入 runbook，未修改已应用的脚本（改注释也会破坏校验和）。

## 4. 回滚方式

```sql
DROP TABLE IF EXISTS erp_* CASCADE;   -- 按实际表名逐个执行
DROP SEQUENCE IF EXISTS erp_*_seq;
DELETE FROM flyway_schema_history WHERE version IN ('1','2');
```

更稳妥：恢复阶段三前的 `pg_dump` 快照。V2 的菜单停用可通过 `UPDATE system_menu SET status=0 WHERE …` 或快照恢复；角色/授权同理。
