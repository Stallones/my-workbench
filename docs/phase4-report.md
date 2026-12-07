# 阶段四执行记录（2026-11-16）

> 对应 `docs/phase4-plan.md`，决策依据 `docs/decision-log.md` D-006 / D-007 / D-008 / D-009 与 P-03 / P-10 / P-15。
> 结论：**工作台空白骨架已交付；V3 列注释、V4 菜单/授权、V5 序列推进已应用且重启幂等；前后端构建、真实登录与页面渲染均通过。**

## 1. 做了什么

| 项 | 动作 | 结果 |
|---|---|---|
| 4.1 ERP 列注释 | 新增 `V3__erp_column_comments.sql`：19 个 `status`、2 个 `default_status`、财务 12 个金额列加 `COMMENT ON COLUMN`；金额统一「元」 | Flyway 应用成功；注释计数 19 / 2 / 12 |
| 4.2 工作台菜单 | 新增 `V4__workbench_skeleton.sql`：`system_menu` 30000（根 `/workbench`）+ 30001（页面 `index`，component `workbench/index`，component_name `Workbench`）；role 1 与 role 300 各授 2 条（13400 / 13500 段） | 菜单 2 条、授权 4 条；重启后无重复 |
| 4.3 前端骨架 | 新增 `views/workbench/index.vue` + `api/workbench/index.ts`；`Page` + 当前用户卡片 + 3 个占位卡片；复用 `/system/user/profile/get` | typecheck、生产构建、Playwright 渲染均通过 |
| 4.4 库存 VO 校验 | 4 个 `ErpStock*SaveReqVO` 的 `productPrice` 加 `@NotNull` | 空单价请求返回 `code=400`「产品单价不能为空」 |
| 4.5 嵌套校验 | 采购订单/采购退货/销售订单/销售出库/销售退货 5 个 `items` 加 `@Valid`（采购入库原本已有） | 明细缺 `count` 返回 `code=400`「产品数量不能为空」 |
| 4.6 P-10 文案 | 财务 4 个 VO 的 `@Schema`「单位：分」改「单位：元」，共 10 处 | `controller/admin/finance` 下「单位：分」= 0 |
| 4.7 P-15 | 5 个 ERP 页面补 `defineOptions`：`ErpAccount` / `ErpCustomer` / `ErpProductUnit` / `ErpProductCategory` / `ErpProduct` | 名称与菜单 `component_name` 一致 |
| 4.8 序列推进（验证补充） | 新增 `V5__advance_system_sequences.sql`：把 `system_menu_seq` / `system_role_seq` / `system_role_menu_seq` 推进到当前表内最大 ID | 避免 V2/V4 显式种子 ID 与后续后台新增 ID 主键冲突 |

## 2. 验收证据

### 2.1 Flyway 历史与幂等

```text
 version |           description            | success
---------+----------------------------------+---------
 0       | yudao-official-pg-baseline       | t
 1       | erp schema                       | t
 2       | seed erp grants and menu cleanup | t
 3       | erp column comments              | t
 4       | workbench skeleton               | t
 5       | advance system sequences         | t
```

- V3/V4 首次启动：`Migrating schema "public" to version "3 - erp column comments"`、`to version "4 - workbench skeleton"`、`Successfully applied 2 migrations ... now at version v4`。
- V3/V4 后第二次启动：`Schema "public" is up to date. No migration necessary.`；历史仍 5 行，`system_menu` 30000/30001 仍 2 条，授权仍 4 条。
- V5（验证补充）启动：`to version "5 - advance system sequences"`、`Successfully applied 1 migration ... now at version v5`；三个序列 `last_value` = 30001 / 300 / 13501，`is_called=t`（下次 nextval 为 30002 / 301 / 13502）。
- V4 的重复执行保护：菜单用 `ON CONFLICT (id) DO NOTHING`；授权按 `(role_id, menu_id)` 判重。Flyway 不会重跑已应用版本，上述重启验证覆盖正常升级路径。

### 2.2 菜单与授权

```text
id    | name   | type | parent_id | path       | component       | component_name | status | visible | keep_alive
30000 | 工作台 | 1    | 0         | /workbench |                 |                | 0      | t       | t
30001 | 工作台 | 2    | 30000     | index      | workbench/index | Workbench      | 0      | t       | t

role_id | count
1       | 2
300     | 2
```

### 2.3 列注释

```text
erp_* status 注释              19
erp_* default_status 注释       2
财务金额列注释（含「单位：元」） 12
财务金额列注释（含「单位：分」）  0
```

### 2.4 后端运行时

```text
连续登录 20 次                              → ok=20 fail=0
GET /system/auth/get-permission-info        → code=0，菜单含 30000/30001
POST /erp/stock-in/create（缺 productPrice） → code=400「产品单价不能为空」
POST /erp/purchase-order/create（明细缺 count）→ code=400「产品数量不能为空」
```

> yudao 的参数校验沿用全局异常处理：HTTP 200，响应体 `code=400`。上表的 400 指业务码。

### 2.5 前端构建与真实页面

```text
corepack pnpm check:type（强制重跑 @vben/web-antd） → exit=0，1 successful / 1 total，1m2s
corepack pnpm build:antd                          → exit=0，11 successful，dist/js/workbench-*.js 生成
```

Playwright（headless Chromium）真实登录 `admin/admin123` 后：

```text
登录后地址                    /dashboard/workspace
侧边栏工作台链接              /workbench/index
访问 /workbench/index         页面渲染成功
当前登录用户卡片              true（昵称「芋道源码」，账号 admin）
三个占位卡片                  true（待办事项 / 快捷入口 / 指标卡）
route component is invalid    false
GET /system/user/profile/get  200
```

截图见 `docs/_notes/phase4-workbench.png`。控制台另有 2 条 `ERR_CONNECTION_REFUSED`，来自默认仪表盘演示图片 `test.yudao.iocoder.cn`（外网资源），与工作台无关。

### 2.6 应用层改动核对

```text
controller/admin/finance 下「单位：分」        0
purchase/sale SaveReqVO 中 items 前的 @Valid   6（5 个新增 + 采购入库原有 1 个）
5 个 ERP 页面 defineOptions 名称                与菜单 component_name 一致
```

## 3. 与计划的偏差与遗留

1. **`/workbench` 本身没有自动 redirect，实际页面是 `/workbench/index`。** 根菜单 30000 是 `type=1` 的布局分组，子菜单 30001 的路径经 Vben 转换后是绝对路径 `/workbench/index`；`generateAccessible` 只在首个子路由为相对路径时补 redirect，且 `packages/effects/access/src/__tests__/accessible.test.ts` 明确断言「首子路由为绝对路径(/foo)时不生成 redirect」。实测 `/workbench` 与既有 `/erp`、`/system` 行为一致（均只渲染布局并打印 2 条 `Component view not found`），侧边栏工作台链接指向 `/workbench/index`，页面正常。因此未改共享路由逻辑，留作平台级 UX 项。
2. **8 处 DO 注释仍写「单位：分」。** 位于 `ErpFinancePaymentItemDO` / `ErpFinanceReceiptDO` / `ErpFinancePaymentDO` / `ErpFinanceReceiptItemDO` 的字段注释。按 4.6「不改 DO 字段名/注释」保留；对外 DDL 注释、VO `@Schema` 与前端 label 已统一为「元」。这是上游注释遗留，建议阶段五处理真实财务数据时一并校正。
3. **工作台菜单根/子同名「工作台」**，侧边栏显示为「工作台 > 工作台」。按 D-009 的菜单定义保留；若需更清晰，可在后续迁移把子菜单改名为「工作台首页」。
4. **V4 已应用，不可直接编辑。** 后续菜单调整走 V6；直接改 V4 会破坏 Flyway 校验和。
5. **V5 是验证中追加的迁移，不在原计划 V3/V4 清单内。** 原因见 §1 4.8：显式种子 ID 未推进官方序列，后台新增 ID 追上会主键冲突。V5 只执行 `setval`，不改业务数据；如果审计严格按原计划文件清单核对，这是本阶段唯一的迁移编号偏差。副作用：后台新建菜单的 ID 将从 30002 起，后续手工菜单种子需先查 `max(id)` 或使用新的号段。

## 4. 回滚方式

```sql
-- 菜单与授权
DELETE FROM system_role_menu WHERE menu_id IN (30000, 30001);
DELETE FROM system_menu WHERE id IN (30000, 30001);
```

- 列注释：逐列 `COMMENT ON COLUMN ... IS NULL`，或恢复阶段四前快照。
- 前端：删除 `frontend/apps/web-antd/src/views/workbench` 与 `src/api/workbench`。
- Java：还原 9 个 VO 的注解/文案；重新打包。
- V5：无业务数据可回滚，序列前移不影响功能；如需完全还原，可手工 `setval` 回官方起点，但不建议（会把 ID 冲突风险带回来）。
- 迁移文件删除后，仅本地可同时删除 `flyway_schema_history` 的 version 3/4/5 三行；不要在有真实数据的环境重放 V2。

## 5. 独立评审

2026-11-16 用三个独立 subagent 分别评审 SQL 迁移、前端骨架、Java 应用层校验，每条发现再做对抗性复核（`Workflow` 编排，3 个 finder，0 条候选）：

```text
review:sql       → findings = []
review:frontend  → findings = []
review:java      → findings = []
确认缺陷          0
```

评审覆盖 V3/V4、`views/workbench` + `api/workbench`、9 个 VO 的注解与文案、5 个页面 `defineOptions`。V5 在评审启动后追加，未进入上述三家评审范围；由本次执行自查：`setval` 目标序列均存在、三个 `last_value` 与 `is_called` 已核、迁移在 PostgreSQL 16.15 上执行成功，无业务数据变更。

