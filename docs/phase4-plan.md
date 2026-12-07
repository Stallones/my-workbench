# 阶段四执行计划（2026-11-16）

> 依据：`docs/plan.md §3.3`、`docs/decision-log.md` D-006 / D-007 / D-008、P-03 / P-10 / P-15。
> 目标：交付工作台空白骨架，并清掉阶段三评审留下的应用层/文档层尾巴。**不新建 `yudao-module-workbench`**（D-006）。

## 1. 范围与文件

| # | 事项 | 文件 | 判据 |
|---|---|---|---|
| 4.1 | ERP 列注释 | `backend/yudao-server/src/main/resources/db/migration/V3__erp_column_comments.sql`（新建） | 19 个 `status` 列 + 2 个 `default_status` 列 + 财务 12 个金额列有 `COMMENT ON COLUMN`；金额注释统一「元」 |
| 4.2 | 工作台菜单 | `backend/yudao-server/src/main/resources/db/migration/V4__workbench_skeleton.sql`（新建） | `system_menu` 30000（根 `/workbench`）、30001（页面 `index`，component `workbench/index`）存在；role 1 / 300 各有授权；重复执行 0 变更 |
| 4.3 | 前端骨架 | `frontend/apps/web-antd/src/views/workbench/index.vue`、`frontend/apps/web-antd/src/api/workbench/index.ts`（新建） | `defineOptions({ name: 'Workbench' })`；`Page` + 占位卡片；请求 `/system/user/profile/get` 验证链路 |
| 4.4 | 库存 VO 校验 | 4 个 `ErpStock*SaveReqVO` 的 `productPrice` 加 `@NotNull` | 空单价请求返回 400，不再落到 DB 的 `total_price` NOT NULL |
| 4.5 | 嵌套校验 | 采购订单/采购退货/销售订单/销售出库/销售退货的 `items` 加 `@Valid` | 明细缺 `count/warehouseId/orderItemId` 时返回 400 |
| 4.6 | P-10 文案 | 财务 4 个 VO 的 `@Schema`「单位：分」改为「单位：元」（10 处） | `grep '单位：分' controller/admin/finance` = 0；不改正向 DO 注释/字段名（D-007） |
| 4.7 | P-15 keep-alive | 5 个缺 `defineOptions` 的 ERP 页面补齐 | 名称与菜单 `component_name` 一致：ErpAccount / ErpCustomer / ErpProductUnit / ErpProductCategory / ErpProduct |

## 2. 验收命令

```bash
# 迁移与菜单
docker exec postgresql psql -U postgres -d my-workbench -c \
  "SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;"
docker exec postgresql psql -U postgres -d my-workbench -tAc \
  "SELECT count(*) FROM system_menu WHERE id IN (30000,30001) AND deleted=0;"
docker exec postgresql psql -U postgres -d my-workbench -tAc \
  "SELECT role_id||':'||count(*) FROM system_role_menu WHERE menu_id IN (30000,30001) AND deleted=0 GROUP BY role_id ORDER BY role_id;"

# 列注释
docker exec postgresql psql -U postgres -d my-workbench -tAc \
  "SELECT count(*) FROM pg_description d JOIN pg_class c ON c.oid=d.objoid JOIN pg_attribute a ON a.attrelid=c.oid AND a.attnum=d.objsubid WHERE c.relname LIKE 'erp\\_%' AND a.attname='status';"   # 期望 19

# 前端
cd frontend && corepack pnpm check:type && corepack pnpm build:antd
test -f apps/web-antd/src/views/workbench/index.vue
grep -q "name: 'Workbench'" apps/web-antd/src/views/workbench/index.vue

# 后端
cd ../backend && mvn -pl yudao-server -am -Dmaven.test.skip=true -Dmaven.compiler.release=17 clean package
# 重启后：登录 20/20；库存空单价 400；采购明细缺 count 400；菜单 JSON 含 workbench/index
```

## 3. 回滚

- 菜单：`DELETE FROM system_role_menu WHERE menu_id IN (30000,30001); DELETE FROM system_menu WHERE id IN (30000,30001);`
- 列注释：`COMMENT ON COLUMN ... IS NULL`（逐列）或恢复阶段四前快照。
- 前端：删除 `views/workbench` 与 `api/workbench`。
- Java：还原 9 个 VO 的注解/文案；重新打包。
- 迁移文件删除后需同时删除 `flyway_schema_history` 的 3/4 两行（仅本地）。
