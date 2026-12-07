# 阶段五验收报告（2026-11-16）

> 对应 `docs/plan.md §3.4` / `§6`，执行计划 `docs/phase5-plan.md`，决策 `D-010`。
> 结论：**六组验收全部执行；验收发现 2 处真实缺陷（ERP 销售订单反审核 NPE、工作台 `/workbench` 空白布局），均按「失败项回退对应阶段」新增 V6 修复并重跑通过。最终 release-17 jar 上 G4 40/0、G5 与 G6 复跑通过，但 G4 最终复跑留下 1 条 0 数量库存行与 2 条库存流水（已记录，未清理）。首轮独立评审（4 维度、30 条候选）确认 5 项证据/文档准确性问题；修正后复评（3 维度、17 条候选，去重 11 类）再确认 8 类新问题（构建命令记录、G3 `role_menu` 解释、前端证据溯源、日志时间标注、G6 登录码记录等），均已修正并重采 G6/前端证据；未推翻六组功能结论。用户于 2026-11-16 确认「关闭，保留残留」：阶段五已关闭，G4 残留不物理清理，作为已知偏差记录。**
> 证据目录：`/tmp/phase5/`（验收临时证据，不入库）；关键读数已摘录到本报告。

## 1. 范围、环境与执行口径

| 项 | 值 |
|---|---|
| 后端 | `yudao-server.jar`，`--spring.profiles.active=local`，`http://127.0.0.1:48080` |
| 前端 | Vite dev `http://127.0.0.1:5666`；`apps/web-antd` |
| 数据库 | `postgresql`（PG 16.15），库 `my-workbench` |
| Redis | `redis`，`127.0.0.1:6379` |
| 版本 | 项目 `2026.10-SNAPSHOT`、Java 17、Spring Boot 3.5.15；Node 24.18.0、pnpm 11.16.0 |
| 账号 | `admin/admin123`；本地关闭验证码与租户 |

与 §6 命令的必要适配（已在 `docs/phase5-plan.md §3` 先声明）：

1. **§6.2 的销毁性建库不在主库执行**：主库已有阶段三/四数据；改为 scratch 库 `my-workbench-accept` 从官方 PG 基线完整重放，主库只做只读计数。
2. **§6.4 使用唯一 `P5-` 夹具名**：阶段三明确保留同名冒烟夹具；链路与断言不变，只清理本脚本返回的 ID。
3. **财务只验结算账户 CRUD**：`plan.md §4.5` 明确付款/收款链路在单位统一前不纳入正式验收数据，继续 TODO。
4. **工作台菜单判据由「2 行」改为「1 行顶级单页」**：V6 后由 D-010 取代，以真实浏览器 `/workbench` 渲染为准。
5. **HTTP 状态与业务码分开记录**：yudao 参数校验/业务异常返回 HTTP 200 + body `code`；本报告的 `code=` 均指业务码。

## 2. G1 版本冻结与构建

```text
revision        2026.10-SNAPSHOT
java.version    17
spring.boot     3.5.15
Maven           3.9.16（运行时 JDK 21，编译 release 17）
Node / pnpm     24.18.0 / 11.16.0
```

| 步骤 | 结果 |
|---|---|
| `mvn -Dmaven.compiler.release=17 -Dmaven.test.skip=true clean package`（阶段五首轮，JDK 21） | `BUILD SUCCESS`，17.201s；jar 167,317,387 B |
| V6 后重新打包（历史 jar，已被最终重建取代） | `BUILD SUCCESS`，15.732s；jar 167,319,272 B，SHA256 `491221702795402eafbebe7ef494c0019743c2eddc5cbb2651d77b49f3751a74` |
| **最终全量重建**（显式 `-Dmaven.compiler.release=17 -Dmaven.test.skip=true`） | `BUILD SUCCESS`，17.918s；jar 167,319,272 B，SHA256 `b23588696cf5b1732f08095af03d09cb83dfe539cc2610c1a578cd35c3a319bd` |
| **最终 ERP 模块构建**（`-pl yudao-module-erp -am`，显式 release 17） | exit 0，14.174s；日志逐模块输出 `javac [release 17]` |
| `pnpm check:type`（强制重跑 `@vben/web-antd`） | exit 0，1m1.9s，1 successful / 1 total |
| `pnpm build:antd`（强制重跑） | exit 0，23.249s，11 successful / 11 total，生成 `apps/web-antd/dist/index.html` |
| 后端重启（最终 jar） | Flyway `Successfully validated 7 migrations` / `up to date`；端口 48080 就绪，`Started ... in 8.663s`，0 条 ERROR |

Maven 运行时为 JDK 21；`maven-compiler-plugin` 3.14.0 对全部模块输出 `javac [release 17]`，未使用 JDK 18–21 API。

证据：`g1-version-stop.log`、`g1-build.log`（首轮全量构建 :1-709，首轮 ERP 模块构建 :712-1333）、`g1-build-final.log`、`g1-erp-build-final.log`、`final-restart.log`、`g1-frontend.log`、`g1-frontend-forced.log`、`v6-build.log`（历史 jar 的 `target 17` 日志，已被最终 release-17 重建取代）。

## 3. G2 数据库 / Flyway / 33 表 33 序列

### 3.1 主库（只读核对）

```text
erp_* 表            33
erp_* 序列          33
erp_* tenant_id 列  0
erp_* 审计列        165
33 个 DO @TableName 与 DB 表名一致（DO_DB_MATCH=yes；修正提取见 g2-do-match.log）
```

> `tenant_id` 计数只针对 `erp_*` 表；官方 system/infra 表仍保留 `tenant_id` 列，但 `yudao.tenant.enable=false`，租户 Bean/Filter 不存在（G3 已验）。

> `g2-main.log:6-27` 的首次提取只匹配 `@TableName("...")`，漏掉 6 个 `@TableName(value = "...")` 的 DO，因此打印 27 与 6 表差值；修正后的提取同时接受两种写法，33/33、双向差集为空（`g2-do-match.log`）。

Flyway 历史（V6 应用后）：

```text
 version |           description            | success
---------+----------------------------------+---------
 0       | yudao-official-pg-baseline       | t
 1       | erp schema                       | t
 2       | seed erp grants and menu cleanup | t
 3       | erp column comments              | t
 4       | workbench skeleton               | t
 5       | advance system sequences         | t
 6       | acceptance fixes                 | t
```

- V6 首次应用：`Migrating schema "public" to version "6 - acceptance fixes"`，`Successfully applied 1 migration ... now at version v6`（19ms）。
- V6 后重启：`Successfully validated 7 migrations`、`Schema "public" is up to date. No migration necessary.`

### 3.2 scratch 库从零重放

`my-workbench-accept`：导入官方 `ruoyi-vue-pro.sql` + `quartz.sql`（V6 后重放的 `g2-rerun-import.log` 以 `COMMIT` 结束、无 `ERROR/FATAL`；首轮导入的显式退出码见 `g2-scratch-import.log:5,105,119`，pre-flyway 计数见 `:120-121`）→ 启动第二个实例（48081，master/slave 均指向 scratch，Redis 用 DB 1）：

```text
Database: jdbc:postgresql://127.0.0.1:5433/my-workbench-accept (PostgreSQL 16.15)
V1 → V2 → V3 → V4 → V5 → V6 全部 Migrating
Successfully applied 6 migrations to schema "public", now at version v6 (1.128s)
```

scratch 读数（`g2-rerun-checks.log`）：

```text
tables|33
sequences|33
tenant_id_columns|0
audit_columns|165
workbench_menus|1
workbench_grants|2
menu_row|30000|2|0|/workbench|workbench/index|Workbench
```

主库 V6 后读数（`g2-post-v6-checks.log`）：

```text
erp_sale_order(.items) out_count/return_count: is_nullable=NO, default=0
login: code 0, token_len=32
```

首次重启同一 scratch 实例因 48081 端口占用失败（`g2-restart.log:63-71`：`APPLICATION FAILED TO START` / `Port 48081 was already in use`）；停止占用该端口的进程后重跑，`g2-rerun-restart.log:34,36` 显示 `Successfully validated 7 migrations` / `Schema "public" is up to date`。

随后停止实例并删除 scratch 库；收尾复核 `my-workbench-accept` 已不存在（`g2-cleanup-verify.log` 的库列表只列了 `my-workbench`；环境另有既有的 `inspection-agent`、`inspection_agent_test`、`postgres`）。Redis DB 1 `DBSIZE=0`，DB 0 未清理（复查 `DBSIZE=87`；key 数随登录 token 漂移，验收时为 88，最终锚点读数为 15）。见 `g2-cleanup-verify.log`。

证据：`g2-main.log`、`g2-do-match.log`、`g2-rerun-import.log`、`g2-rerun-cold.log`、`g2-rerun-checks.log`、`g2-post-v6-checks.log`（主库 V6 后的列/登录读数）、`g2-rerun-restart.log`、`g2-rerun-main-restart.log`、`g2-cleanup-verify.log`。

## 4. G3 登录 / 租户 / 数据权限 / 多用户

`g3.sh` 结果：**19 PASS / 0 FAIL**。

| 检查 | 结果 |
|---|---|
| 无 `tenant-id` 头登录 admin | `code=0`，token len=32 |
| `get-permission-info` | `code=0`，根菜单含 `/workbench` |
| 用户分页（admin） | `code=0`，total=1 |
| 重名 `test` 用户 | 0 |
| admin 的 `system_users` SQL | 无 `tenant_id` 条件 |
| ERP 产品 SQL | 无 `dept_id` |
| 租户 Bean / Filter | 日志中不存在；local yaml 与前端均关闭租户 |
| 临时角色 301（`data_scope=2`，部门 103） | 创建/授权成功，140 条菜单 |
| 临时用户 242（部门 103）、243（部门 104） | 创建成功；242 登录 `code=0` |
| 受限用户用户分页 | total=2 < admin 的 3；SQL `system_users.dept_id IN (103)` |
| 受限用户 ERP 产品分页 | `code=0`，total=1，SQL 无 `dept_id` |
| 负向 `/system/role/page` | `code=403`「没有该操作权限」 |

清理后：`users_active=1`、`roles_active=8`、`temp_user_roles=0`（硬删除后）、`role_menu(301) total=0`（`deleted=0` 计数也为 0）。`g3-run.log:63` 的 `temp_user_roles=2` 是硬删除前读数；`:76` 的 `role_menu_301|140` 来自 `SELECT ... WHERE role_id=301`（未加 `deleted=0`），是 role 301 行被硬删除后遗留的 140 条软删除授权，并非标签误写；随后 `DELETE FROM system_role_menu WHERE role_id=301`（DELETE 140）将其清为 0。最终 `role_301=0`、`role_300=140`（139 条 ERP 菜单 + 1 条工作台根菜单，与 `:76` 无关），见 `g3-post-cleanup.log`（含 16:12 事后更正）。

> V6 只改 ERP 销售订单数量列与工作台菜单，不涉及登录、租户或数据权限；G3 结论沿用，G6 又复测了登录与 system 用户分页。

证据：`g3-run.log`、`g3-sql-admin.log`、`g3-sql-scope.log`、`g3-post-cleanup.log`。

## 5. G4 ERP 五域冒烟

运行环境复核（G4 后补录）：`redis-cli ping → PONG`；`pg_isready → accepting connections`（`g4-prereq.log`，15:12 补录）。G4 运行当时服务可用由 40/0 结果佐证。

### 5.1 首轮：34 PASS / 6 FAIL

失败项（`g4-smoke.log`）：

| 失败 | 响应 | 性质 |
|---|---|---|
| 销售订单反审核 | `code=500` 系统异常 | **真实缺陷** |
| 销售订单删除（反审核失败后） | `code=1020201001`「已审核，无法删除」 | 上一条的级联 |
| 库存数量断言 | 实际 `6.0`，脚本按字符串比较 `6`/`6.000000` | **脚本 bug** |
| 产品删除 | `code=1030500005`「产品已被销售订单引用」 | 级联 |
| 单位 / 分类删除 | `code=1030502002`「存在产品使用…」 | 级联 |

后端日志定位：

```text
java.lang.NullPointerException:
Cannot invoke "java.math.BigDecimal.compareTo(java.math.BigDecimal)"
because the return value of
"cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleOrderDO.getOutCount()" is null
at ErpSaleOrderServiceImpl.java:149
```

根因：V1 的 `erp_sale_order.out_count/return_count` 与 `erp_sale_order_items.out_count/return_count` 为可空且无默认值；创建订单不写这四列；反审核直接 `getOutCount().compareTo(ZERO)`。采购订单对应列已是 `NOT NULL DEFAULT 0`，属阶段三 DDL 不一致。

### 5.2 修复与重跑

`V6__acceptance_fixes.sql`：先回填存量 NULL 为 0，再设 `DEFAULT 0 NOT NULL`（主表 + 明细四列），与采购订单口径一致。

V6 后复跑 `smoke.sh`（`g4-smoke-rerun.log`，TAG=P5145958）：**40 PASS / 0 FAIL**，关键读数：

```text
sale order create/approve/unapprove/delete → 全部 code=0
stock-in approve → stock.count=6.000000
purchase order / stock-in / account 全链路 code=0
清理：product / warehouse / supplier / customer / unit / category delete 全部 code=0
```

清理后 active 计数回到验收前（`g4-post-cleanup.log`，15:38 快照）：

```text
unit=1 category=1 warehouse=1 account=1 product=1 supplier=1
purchase_order=1 purchase_in=1 purchase_in_items=1
sale_order=0 stock_in=0 stock=1 stock_record=1 customer=0
```

保留的软删除行（yudao 逻辑删除，`deleted=1`）：`erp_account(id=3)`、`erp_product_category(id=3)`、`erp_customer(id=2)`、`erp_supplier(id=3)`、`erp_product_unit(id=3)`、`erp_warehouse(id=3)`；每类各 1 行，不影响 active 读数。重跑产生的 `erp_product` / `erp_purchase_order` / `erp_sale_order` / `erp_stock_in` 单据行，以及重跑产品对应的 `erp_stock` / `erp_stock_record` 行，于 15:00–15:02 由逐条受控 SQL 硬删除（命令与 `DELETE n` 结果从会话记录重建于 `g4-hard-cleanup-reconstructed.log`；该文件非当时独立落盘）；因此该快照中四张单据表的 deleted 计数为 0、`stock` / `stock_record` 回到阶段三基线的 1 行，主数据软删除行保留。

**最终 release-17 jar 复跑**（`g4-smoke-final.log`，TAG=P5154520）：仍 **40 PASS / 0 FAIL**，链路全部 `code=0`。清理后状态（`g4-post-cleanup-final.log`，15:45:32）：

```text
unit=1 category=1 warehouse=1 account=1 product=1 supplier=1
purchase_order=1 purchase_in=1 purchase_in_items=1
sale_order=0 stock_in=0 stock=2 stock_record=3 customer=0
```

软删除行：unit / category / warehouse / account / supplier 各 2 行（ids 3、4），customer 2 行（ids 2、3），product id=4、purchase_order id=4、sale_order id=3、stock_in id=3。最终复跑新增的 `erp_stock(id=4, product_id=4, warehouse_id=4, count=0)` 与 `erp_stock_record(id=6,7)` 未被 API 清理；随后尝试物理清理被权限分类器拒绝（`Unverifiable Deletion Scope`），未执行。因此最终库比验收前多 1 条 0 数量库存行与 2 条库存流水，作为已知残留记录，不声称已完全清理。

最终 jar 于 15:42:58 构建完成（`g1-build-final.log:712`），PID 171322 于 15:45:04 启动（`final-restart.log:20`），15:45:32 的清理快照发生在最终 jar 启动之后；`g4-post-cleanup-final.log` 已追加 correction #2，修正早先注记误写的 15:41。

> 复核修正：阶段三报告 §2.5 的「1 入库」是 `erp_purchase_in` id=1（单号 `CGRK20261116000001`，status=20，未删除），不是 `erp_stock_in`；`erp_stock_in` 是另一张「其他入库」表，本轮前为空属正常。阶段三采购入库夹具完整保留（`g4-post-cleanup.log`），不存在缺失。

证据：`g4-smoke.log`、`g4-smoke-rerun.log`、`g4-prereq.log`、`g4-post-cleanup.log`、`g4-hard-cleanup-reconstructed.log`、`g4-smoke-final.log`、`g4-post-cleanup-final.log`；NPE 栈见 `backend.log:1824-1825`。

## 6. G5 菜单 / 前端 / 工作台

### 6.1 首轮静态检查（V6 前）

```text
ERP 菜单 139；type 1|6、2|22、3|111
非核心启用根菜单 0
22 个 component，MISSING=0
工作台菜单 2 行（30000 type=1 根 + 30001 子页）
workbench/index.vue 存在，defineOptions name=Workbench
```

### 6.2 首轮浏览器（V6 前，记录失败）

```text
/workbench        → 仅布局；profile=false；placeholders=false；
                    2 条 "Component view not found，please check the route configuration"
/workbench/index  → 工作台内容正常
```

根因：根菜单 `type=1` 生成 `BasicLayout`，子菜单路径被转为绝对路径 `/workbench/index`；`generateAccessible` 对首子路由为绝对路径的根路由不生成 redirect，所以 `/workbench` 无页面。属阶段四菜单形态缺陷。

### 6.3 修复与重跑

V6 把 30000 改为顶级单页菜单（`type=2`、`component=workbench/index`；`parent_id=0`、`path=/workbench` 沿用 V4 行），删除 30001 及其授权。

重跑静态：

```text
ERP 菜单 139；type 1|6、2|22、3|111
非核心启用根菜单 0
components=22 missing=0
30000|0|2|/workbench|workbench/index|Workbench|工作台
30001 count=0
role 1 / role 300 → 30000 各 1 条授权
workbench/index.vue 存在；defineOptions({ name: 'Workbench' })
typecheck_exit=0（58.317s）；build_exit=0（23.016s，11/11）
```

> 上两行为 2026-11-16T16:07:57–16:09:19 在最终前端树上强制重跑（`g5-static-final.log`，cache bypass，0 cached）。此前 `g5-static-rerun.log` 的 G5.5 只是转抄 G1 首轮 14:45/14:46 的 `forced_type_exit` / `forced_build_exit`（前端源码自 14:46 后未变），不再作为 G5 重跑证据。

重跑 Playwright（真实登录）：

```text
登录后地址                  /dashboard/workspace
侧边栏 /workbench 链接       1
侧边栏含「工作台」           true
侧边栏嵌套同名「工作台」     false
访问 /workbench              url 保持 /workbench
工作台标题 / 当前登录用户 / 3 个占位卡片   true
404 fallback                 false
route component is invalid   false
API                          permission-info / profile/get 等 200
控制台错误                   仅 1 条外部演示图片 ERR_CONNECTION_REFUSED
request_failed               image http://test.yudao.iocoder.cn/20260517/blob_1778998103688.png
```

截图：`/tmp/phase5/g5-workbench-rerun.png`、`/tmp/phase5/g5-workbench-final.png`。

> `/workbench/index` 作为路由已不存在（30001 删除）；侧边栏不再链接该地址。直接访问旧书签会走前端 404，属预期。

证据：`g5-static.log`、`g5-static-rerun.log`、`g5-static-final.log`、`g5-browser.log`、`g5-browser-rerun.log`、`g5-browser-final.log`、`g5-workbench-rerun.png`、`g5-workbench-final.png`。

## 7. G6 范围 / 本地改动 / 回归

```text
backend/pom.xml modules        yudao-module-system / infra / erp（仅 3 个）
yudao-server 依赖              仅 system / infra / erp 生效，其余模块均为注释
frontend scripts               build:antd / dev:antd 存在；验收使用 antd
docs/local-changes.md          状态「阶段五验收已完成并关闭（2026-11-16，用户确认保留 G4 残留）」，含 V6 行，与实际一致
登录                            login_http=200，login_code=0，token_len=32
/system/user/page               code=0，total=1
/erp/product/page               code=0，total=1
get-permission-info             根菜单 4 个：30000 /workbench、1 /system、2 /infra、597 /erp
```

未启用模块的根菜单仍全部停用（G5.2 的 active non-core root = 0）。

证据：`g6-scope.log`、`g6-regression.log`（2026-11-16 16:24:00 重采；首采 15:47:10 的日志已被覆盖。`g6-scope.log` 含 modules/dependencies/scripts/local-changes 原始输出，`g6-regression.log` 含 `login_http/login_code`、两处分页与根菜单读数）。

## 8. 偏差、遗留与风险

1. **V6 是阶段五唯一新增迁移**，用于修复阶段三 DDL 与阶段四菜单形态；未改已应用的 V1–V5，scratch 从零重放已验证 V4→V6 的最终形态。已知限制：V6 的菜单 UPDATE 只匹配 `id=30000 AND deleted=0`，不重建 30000；若在非 pristine 升级库上该行缺失/软删除/被改父，迁移不会报错而会删除 30001。主库与 scratch 均从 V4 的 30000 行升级并验证目标形态；该边界记入已知限制，不在本阶段扩大迁移范围。
2. **工作台菜单判据变更**：阶段四「2 行」不再适用，D-010 记录为「1 行顶级单页 + 2 条授权」。原计划文档未改写，避免覆盖历史基线。
3. **软删除与库存残留**：验收夹具按 yudao 逻辑删除保留。V6 后首轮复跑的 active 计数已回到基线，单据与对应库存/流水行经受控 SQL 硬删除（见 §5.2）。最终 release-17 复跑后：unit / category / warehouse / account / supplier 各 2 行（ids 3、4），customer 2 行（ids 2、3），product id=4、purchase_order id=4、sale_order id=3、stock_in id=3；另有 1 条 0 数量库存行（`erp_stock` id=4）与 2 条流水（`erp_stock_record` ids 6、7，count 分别为 6 / -6）。最终复跑后的物理清理被权限分类器拒绝，未执行；用户于 2026-11-16 确认接受该残留并关闭阶段五，不再物理清理。
4. **阶段三入库夹具已核对**：阶段三的「1 入库」是 `erp_purchase_in` id=1（`CGRK20261116000001`，status=20，未删除），不是 `erp_stock_in`；`erp_stock_in` 是另一张「其他入库」表，本轮前为空属正常。夹具完整保留，不存在缺失。
5. **财务付款/收款链路**仍按 `plan.md §4.5` 保持 TODO，不在本次正式验收范围。
6. **Maven 运行时为 JDK 21，maven-compiler-plugin 3.14.0 以 release 17 编译**（全量与 ERP 模块构建日志均逐模块输出 `javac [release 17]`）；未升级 Spring Boot / JDK / Vue / Vben / Vite / Node 大版本。
7. **独立评审后的证据修正**：G2 首次 scratch 重启因 48081 端口占用失败，已改为「重跑后通过」；G3 `role_menu` 计数解释（首轮误判为标签误写，复评按会话记录更正为 role 301 的软删除遗留授权）与 G4 软删除计数已修正；G6 证据已补采并在复评后重采；构建耗时由 16.797s 更正为日志中的 17.201s；阶段三采购入库改按 `erp_purchase_in` 核对。详见 §10。
8. **最终制品与复跑**：发现 V6 后 jar 的编译日志是 `javac [target 17]` 而非 `release 17`，已用显式 `-Dmaven.compiler.release=17` 全量重建（`g1-build-final.log`）并重启；G4/G5/G6 均在最终 jar 上复跑，G4 留下 §8.3 所述库存残留。旧 jar SHA `49122170...` 已被最终 SHA `b2358869...` 取代。

## 9. 回滚

- **V6 数据层**：
  ```sql
  ALTER TABLE erp_sale_order ALTER COLUMN out_count DROP NOT NULL;
  ALTER TABLE erp_sale_order ALTER COLUMN out_count DROP DEFAULT;
  ALTER TABLE erp_sale_order ALTER COLUMN return_count DROP NOT NULL;
  ALTER TABLE erp_sale_order ALTER COLUMN return_count DROP DEFAULT;
  -- erp_sale_order_items 同理
  ```
  回填的 0 不自动还原为 NULL。
- **V6 菜单**：先重建 30001（`type=2, parent_id=30000, path=index, name=工作台, component=workbench/index, component_name=Workbench, status=0, visible=true, keep_alive=true, always_show=true`）及 role 1 / role 300 授权；再把 30000 改回 V4 形态 `type=1, component=NULL, component_name=NULL, status=0, visible=true, keep_alive=true, always_show=true`。仅改 type/component 会留下重复 `component_name`，Vben 会把子路由重命名。
- **迁移文件删除**：仅本地可删除 V6 文件与 `flyway_schema_history` 的 version 6 行；**部署的 jar 也必须不含 V6**，否则 history 删行后下次启动会重新应用 V6，撤销回滚。不要在有真实数据的环境重放。
- **后端**：阶段五前 jar 未保留（仅记录 SHA256 `9b42d07229b582c4bc750bd75b90a08833528235bec596d0ddefa534759eab40`）；回滚需从阶段五前源码重建并部署不含 V6 的 jar。当前最终 jar SHA256 `b23588696cf5b1732f08095af03d09cb83dfe539cc2610c1a578cd35c3a319bd`（release 17 重建，已含 V6）；历史 V6 jar `491221702795402eafbebe7ef494c0019743c2eddc5cbb2651d77b49f3751a74` 已被覆盖。

## 10. 独立评审

### 10.1 首轮评审（2026-11-16）

由未参与阶段五执行的独立 subagent 复核六组证据，读取维度 4 个（覆盖、技术、清理、完整性），产出 30 条候选；按严重度截断后确认 5 条，均为证据/文档准确性问题，未推翻功能结论：

| # | 确认问题 | 处置 |
|---|---|---|
| 1 | 验收锚早于被评审报告：锚记录 `94573d73...`（15:11:39），实际评审对象为 `6b26128a...`（15:12:12） | 全部编辑完成后重生成 `final-anchor.log`，同时记录「被评审 hash」与「最终 hash」 |
| 2 | G6 只有报告叙述，无证据文件 | 补采 `g6-scope.log` / `g6-regression.log`（首采 15:47:10；复评后于 16:24:00 重采覆盖，并新增 `login_http/login_code`），§7 引用重采结果 |
| 3 | G2 scratch 读数与主库读数混排，导入/Redis 清理无证据 | §3.2 拆分为 scratch（`g2-rerun-checks.log`）与主库 V6 后（`g2-post-v6-checks.log`）两块；补 `g2-cleanup-verify.log`；无日志的导入退出码改为按可查记录表述；补记首次重启 48081 端口占用失败与重跑通过 |
| 4 | `role_menu(301)=0` 与 `g3-run.log:76 role_menu_301\|140` 矛盾 | 首轮误判为「标签误写」；复评按生成命令确认为 role 301 的 140 条 `deleted=1` 遗留授权，随后 `DELETE ... WHERE role_id=301` 清零；§4 / §8.7 已更正，`g3-post-cleanup.log` 含 16:12 事后更正 |
| 5 | G4 清理计数与前置复核非同期 | 补 `g4-post-cleanup.log`（15:38 快照）；前置复核标注为 15:12 补录；最终复跑残留另见 §5.2/§8.3 |

另对未进入确认上限的同类问题一并修正：G2 首次 scratch 重启失败、构建耗时 16.797s→17.201s、G4 软删除计数、阶段三「1 入库」改为 `erp_purchase_in`、阶段五前 jar 未保留、V6 在非 pristine 库上的边界、DO 提取 27/33 的说明、外部图片 URL、回滚菜单字段与 `component_name`。评审建议在最终编辑完成后重取锚点，本报告按此执行。

### 10.2 修正后复评（2026-11-16）

复评由未参与执行的独立 subagent 按 3 个读取维度（证据完整性、覆盖与失败路由、跨文档一致性）进行，产出 17 条候选；每条候选再由独立 verifier 对照会话记录、日志与数据库尝试反驳。结果为 15 条成立、2 条因文档已在核验前修正而不再成立；按问题去重后共 11 类，其中 3 类（§9 回滚字段、D-010 V6 范围、§3.2 引用）在核验时已修正，其余 8 类本次修正。功能结论未变。

| # | 复评确认问题 | 处置 |
|---|---|---|
| 1 | §2 首轮构建命令写作 `mvn -B ...`，实际为 `mvn -Dmaven.compiler.release=17 ...`（无 `-B`）；漏记 release 参数使 `[release 17]` 不可复现 | §2 按会话记录改为实际命令 |
| 2 | §4 把 `g3-run.log:76 role_menu_301\|140` 解释为「标签误写、属于 role 300」；实际命令是 `WHERE role_id=301`，140 条是 role 301 删除后遗留的 `deleted=1` 授权 | §4 / §8.7 / §10.1 改为真实时序；`g3-post-cleanup.log` 追加 16:12 更正 |
| 3 | §5.2 所引 `g4-post-cleanup-final.log` 的 post-hoc 注记写「jar 自 15:41 启动」，与最终 jar 15:42:58 构建、15:45:04 启动不符 | 日志追加 correction #2；§5.2 补最终 jar 构建/启动时间 |
| 4 | §6.3 把 G1 首轮（14:45/14:46，V6 前）的 `forced_type_exit/forced_build_exit` 当作 G5 重跑证据 | 在最终前端树上强制重跑 typecheck/build（16:07:57–16:09:19，`g5-static-final.log`），§6.3 改引新读数 |
| 5 | §7 引用的 G6 证据采集时间 15:47:10 与 `local-changes.md` 旧状态已被重采覆盖 | §7 改引 16:24:00 重采结果与当前状态 |
| 6 | §7 称登录 `code=0`，但原 `g6-regression.log` 只记录 `token_len=32` | `g6-run.sh` 增加 `login_http/login_code`，重采得 `login_http=200/login_code=0` |
| 7 | §10.2 指向不存在的「复评结果」小节，复评结果未落盘 | 以本小节记录 17 条候选、核验与处置 |
| 8 | 最终锚点仍为 15:11:39 旧文件，§10.1 / D-010 却称已重取 | 全部文档定稿后重跑 `make-final-anchor.sh`，记录被评审 hash、最终四文档 / V6 / jar 的 SHA256 与 DB/进程读数 |
| 9 | §9 回滚把 30000 的 `keep_alive` / `always_show` 写成 false，V4/V6 均为 true | 已在复评前修正为 true/true |
| 10 | D-010 的 V6 范围遗漏 `system_role_menu` 中 menu_id=30001 的删除 | 已在复评前补入 |
| 11 | §3.2 把 `g2-scratch-import.log:121` 的 `tables\|60` 列为退出码 | 已在复评前拆分为 `:5,105,119`（退出码）与 `:120-121`（pre-flyway 计数） |

§5.2 / §8.3 如实保留最终复跑残留；复评未发现新的功能缺陷，也未改变 G1–G6 的通过/失败结论。

## 11. 结论

- G1：构建/版本通过；最终制品以显式 release 17 重建（SHA256 `b2358869...`），ERP 模块构建 exit 0。
- G2：主库读数与迁移首轮通过；scratch 首次重启因 48081 端口占用失败，停止占用后重跑通过（迁移 0→6、重启幂等）；scratch 已删除，Redis DB1 清零。
- G3：19 PASS / 0 FAIL；临时角色/用户清理后 `users_active=1`、`roles_active=8`、`role_menu(301)=0`。
- G4：首轮 34 PASS / 6 FAIL，定位并修复销售订单反审核 NPE 后 V6 复跑 **40 PASS / 0 FAIL**，最终 release-17 jar 再复跑 **40 PASS / 0 FAIL**；V6 复跑的 active 计数回到基线并由受控 SQL 清掉单据/库存行，但最终复跑留下 1 条 0 数量库存行与 2 条库存流水（§8.3）。业务断言不受影响，但 plan §4 的「清理后无残留」在最终复跑上未严格满足，已如实记录；用户于 2026-11-16 确认接受该残留并关闭阶段五。
- G5：首轮 `/workbench` 浏览器失败，修复菜单形态后重跑通过（静态 + 最终 jar 上的真实浏览器）。
- G6：最终 jar 上范围、`local-changes.md`、登录（`login_http=200/login_code=0`）与两处分页回归通过。
- 首轮独立评审确认的 5 项证据/文档问题、复评确认的 8 类新问题均已修正；G6 与前端检查已重采，最终锚点已重取（`/tmp/phase5/final-anchor.log`）。功能结论不变；最终复跑残留已如实记录。**阶段五已关闭（用户确认，保留残留）**。
