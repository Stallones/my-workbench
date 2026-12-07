# ERP「首页与统计」域 schema 片段

公共字段见 schema map §0（create_time / update_time / creator / updater / deleted）。

本域无自有表、无 DO（源码中不存在属于本域的 `@TableName`）；统计接口以只读 SQL 聚合销售/采购单据表，因此本片段以「统计查询」小节盘点依赖表/列与首页卡片数据来源。

> 说明：任务给定的 grep 关键字 `erp/homestats` 在公开 SQL 中无命中；实际菜单为 `path='home'`、`component='erp/home/index.vue'`（`backend/sql/mysql/ruoyi-vue-pro.sql:3964`，菜单 id=736，parent_id=597）。

## 统计查询（本域无自有表）

- **DO**：无（本域无 DO，无 `@TableName`，无 `extends BaseDO`）
- **来源**：
  - Controller：`_ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/controller/admin/statistics/ErpPurchaseStatisticsController.java:36-67`；`.../ErpSaleStatisticsController.java:36-67`
  - Service：`_ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/service/statistics/ErpPurchaseStatisticsServiceImpl.java:22-24`；`.../ErpSaleStatisticsServiceImpl.java:22-24`
  - Mapper：`_ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/dal/mysql/statistics/ErpPurchaseStatisticsMapper.java:17-18`；`.../ErpSaleStatisticsMapper.java:17-18`
  - XML：`_ref/ruoyi-vue-pro/yudao-module-erp/src/main/resources/mapper/statistics/ErpPurchaseStatisticsMapper.xml:5-30`；`.../ErpSaleStatisticsMapper.xml:5-30`
  - 前端：`frontend/apps/web-antd/src/views/erp/home/index.vue:24-34,49-63`；`.../views/erp/home/modules/time-summary-chart.vue:109-117,148-150`
- **业务说明**：ERP 首页展示今日/昨日/本月/今年的销售与采购金额卡片，以及最近 N 个月（默认 6）的销售/采购金额折线图；金额 = 出库/入库金额 − 退货金额，无统计落表。

### 依赖表字段（仅列统计查询实际使用的列）

> 4 张依赖表的生产建表 DDL 未收录于 `backend/sql/mysql/ruoyi-vue-pro.sql`（grep `erp_purchase_in` / `erp_sale_out` 无命中），故“允许空/默认”默认记“未知”；例外是 `erp_purchase_in`，仓库内的转换器测试夹具含其完整 CREATE TABLE（`_ref/ruoyi-vue-pro/sql/tools/test_convertor.py:164-192`），可作参考但仍需以生产 DDL 复核（见该表小节）。MySQL 类型建议按 DO Java 类型推断。金额精度统一 `decimal(24,6)` 并标 TODO。`deleted` 为 BaseDO 公共字段（见 schema map §0），4 张表的 WHERE 均含 `deleted = 0`（各 XML:16、27），下表不再重复。租户列：官方上游 DDL 的 ERP 单据表含 `tenant_id`（`erp_purchase_in` 样例见 `test_convertor.py:188`），但本项目目标 schema 按 D-003 关闭租户、**不建 `tenant_id`**；XML 的 tenant 条件在 `<if>` 内，租户关闭后 `TenantContextHolder.getTenantId()` 为 null，运行时不拼接该条件。

#### erp_purchase_in（采购入库单，依赖表）

| # | 列名 | Java 字段 | Java 类型 | MySQL 类型建议 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | total_price | totalPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否（NOT NULL） | 无 | 最终合计金额，作为采购入库金额 SUM | 无 | `ErpPurchaseInDO.java:82`；`ErpPurchaseStatisticsMapper.xml:7`；`test_convertor.py:174` |
| 2 | in_time | inTime | LocalDateTime | datetime | 否（NOT NULL） | 无 | 入库时间，统计时间范围条件 | 无 | `ErpPurchaseInDO.java:58`；`ErpPurchaseStatisticsMapper.xml:9-12`；`test_convertor.py:170` |
| 3 | status | status | Integer | tinyint | 否（NOT NULL） | 无 | 审核状态，仅统计已审核 | ErpAuditStatus.APPROVE(20, "已审核")，`ErpAuditStatus.java:21` | `ErpPurchaseInDO.java:42`；`ErpPurchaseStatisticsMapper.xml:17`；`test_convertor.py:167` |
| 4 | tenant_id | —（DO 未声明） | Long（推断） | bigint（上游 DDL；本项目不建） | —（不建） | —（不建） | 官方上游 DDL 含该列（样例 `test_convertor.py:188`）；本项目目标 schema 按 D-003 关闭租户、不建该列；XML 条件在 `<if>` 内，租户关闭后 `getTenantId()` 为 null，运行时不拼接 | 多租户已关闭（D-003） | `ErpPurchaseStatisticsMapper.xml:13-15` |

> 参考：`_ref/ruoyi-vue-pro/sql/tools/test_convertor.py:164-192` 的转换器测试夹具含该表完整 CREATE TABLE（测试样例，非生产 DDL，仍需以生产 DDL 复核）；除上表 NOT NULL 信息外，夹具还给出既有唯一索引 `no`（`:190`）与普通索引 `idx_order_id`（`:191`），与统计索引建议不冲突。

#### erp_purchase_return（采购退货单，依赖表）

| # | 列名 | Java 字段 | Java 类型 | MySQL 类型建议 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | total_price | totalPrice | BigDecimal | decimal(24,6)（TODO 精度） | 未知 | 未知 | 最终合计金额，作为采购退货金额 SUM | 无 | `ErpPurchaseReturnDO.java:82`；`ErpPurchaseStatisticsMapper.xml:18` |
| 2 | return_time | returnTime | LocalDateTime | datetime | 未知 | 未知 | 退货时间，统计时间范围条件 | 无 | `ErpPurchaseReturnDO.java:58`；`ErpPurchaseStatisticsMapper.xml:20-23` |
| 3 | status | status | Integer | tinyint | 未知 | 未知 | 审核状态，仅统计已审核 | ErpAuditStatus.APPROVE(20, "已审核")，`ErpAuditStatus.java:21` | `ErpPurchaseReturnDO.java:42`；`ErpPurchaseStatisticsMapper.xml:28` |
| 4 | tenant_id | —（DO 未声明） | Long（推断） | bigint（上游 DDL；本项目不建） | —（不建） | —（不建） | 官方上游 DDL 含该列（同类单据推断）；本项目目标 schema 按 D-003 关闭租户、不建该列；XML 条件在 `<if>` 内，租户关闭后 `getTenantId()` 为 null，运行时不拼接 | 多租户已关闭（D-003） | `ErpPurchaseStatisticsMapper.xml:24-26` |

#### erp_sale_out（销售出库单，依赖表）

| # | 列名 | Java 字段 | Java 类型 | MySQL 类型建议 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | total_price | totalPrice | BigDecimal | decimal(24,6)（TODO 精度） | 未知 | 未知 | 最终合计金额，作为销售出库金额 SUM | 无 | `ErpSaleOutDO.java:88`；`ErpSaleStatisticsMapper.xml:7` |
| 2 | out_time | outTime | LocalDateTime | datetime | 未知 | 未知 | 出库时间，统计时间范围条件 | 无 | `ErpSaleOutDO.java:64`；`ErpSaleStatisticsMapper.xml:9-12` |
| 3 | status | status | Integer | tinyint | 未知 | 未知 | 审核状态，仅统计已审核 | ErpAuditStatus.APPROVE(20, "已审核")，`ErpAuditStatus.java:21` | `ErpSaleOutDO.java:42`；`ErpSaleStatisticsMapper.xml:17` |
| 4 | tenant_id | —（DO 未声明） | Long（推断） | bigint（上游 DDL；本项目不建） | —（不建） | —（不建） | 官方上游 DDL 含该列（同类单据推断）；本项目目标 schema 按 D-003 关闭租户、不建该列；XML 条件在 `<if>` 内，租户关闭后 `getTenantId()` 为 null，运行时不拼接 | 多租户已关闭（D-003） | `ErpSaleStatisticsMapper.xml:13-15` |

#### erp_sale_return（销售退货单，依赖表）

| # | 列名 | Java 字段 | Java 类型 | MySQL 类型建议 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | total_price | totalPrice | BigDecimal | decimal(24,6)（TODO 精度） | 未知 | 未知 | 最终合计金额，作为销售退货金额 SUM | 无 | `ErpSaleReturnDO.java:88`；`ErpSaleStatisticsMapper.xml:18` |
| 2 | return_time | returnTime | LocalDateTime | datetime | 未知 | 未知 | 退货时间，统计时间范围条件 | 无 | `ErpSaleReturnDO.java:64`；`ErpSaleStatisticsMapper.xml:20-23` |
| 3 | status | status | Integer | tinyint | 未知 | 未知 | 审核状态，仅统计已审核 | ErpAuditStatus.APPROVE(20, "已审核")，`ErpAuditStatus.java:21` | `ErpSaleReturnDO.java:42`；`ErpSaleStatisticsMapper.xml:28` |
| 4 | tenant_id | —（DO 未声明） | Long（推断） | bigint（上游 DDL；本项目不建） | —（不建） | —（不建） | 官方上游 DDL 含该列（同类单据推断）；本项目目标 schema 按 D-003 关闭租户、不建该列；XML 条件在 `<if>` 内，租户关闭后 `getTenantId()` 为 null，运行时不拼接 | 多租户已关闭（D-003） | `ErpSaleStatisticsMapper.xml:24-26` |

### 索引/唯一键建议

> 以下 4 张表属于采购/销售域，本域只读；建议需与对应域片段合并去重（采购/销售片段已给出 `in_time`/`return_time`/`out_time`/`status` 单列索引，应改为联合索引替换而非叠加）。依据为统计 SQL 的条件：`deleted = 0`、`status = 20` 等值 + 业务时间范围；`deleted = 0` 选择性低，不放在联合索引首列（可按需做 `WHERE deleted = 0` 部分索引）。`tenant_id` 条件在 `<if>` 内，按 D-003 租户关闭后恒不拼接，目标 schema 也不建该列，故**不作为索引列**。末列 `total_price` 仅用于覆盖 SUM，不参与过滤。

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 普通索引（建议，与采购域单列索引合并为联合索引） | erp_purchase_in (status, in_time, total_price) | `status = 20` 等值 + `in_time >= ?` / `in_time < ?`，`total_price` 覆盖 SUM：`ErpPurchaseStatisticsMapper.xml:9-17`；对应域 `erp-purchase.md:246-247` |
| 普通索引（建议，与采购域单列索引合并为联合索引） | erp_purchase_return (status, return_time, total_price) | `status = 20` 等值 + `return_time` 范围，`total_price` 覆盖 SUM：`ErpPurchaseStatisticsMapper.xml:20-28`；对应域 `erp-purchase.md:377-378` |
| 普通索引（建议，与销售域单列索引合并为联合索引） | erp_sale_out (status, out_time, total_price) | `status = 20` 等值 + `out_time >= ?` / `out_time < ?`，`total_price` 覆盖 SUM：`ErpSaleStatisticsMapper.xml:9-17`；对应域 `erp-sale.md:262-263` |
| 普通索引（建议，与销售域单列索引合并为联合索引） | erp_sale_return (status, return_time, total_price) | `status = 20` 等值 + `return_time` 范围，`total_price` 覆盖 SUM：`ErpSaleStatisticsMapper.xml:20-28`；对应域 `erp-sale.md:398-399` |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:statistics:query | 销售/采购 4 个统计接口查询；同时是 ERP 首页菜单权限 | `ErpSaleStatisticsController.java:38,55`；`ErpPurchaseStatisticsController.java:38,55`；`backend/sql/mysql/ruoyi-vue-pro.sql:3964` | 736（name=ERP 首页，type=2，parent_id=597，path=home，component=erp/home/index.vue） |

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| （无） | — | — | 本域后端与前端均未使用 dict_type（`DICT_TYPE` / `getDictLabel` 均无命中） |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| ERP 首页（`frontend/apps/web-antd/src/views/erp/home/index.vue`） | erp/home/index.vue（可命中 `import.meta.glob("../views/**/*.vue")`） | GET `/erp/sale-statistics/summary`；GET `/erp/purchase-statistics/summary`（`api/erp/statistics/sale/index.ts:20-24`、`.../purchase/index.ts:20-24`） | erp:statistics:query（菜单 736） |
| 概览卡片（`views/erp/home/modules/summary-card.vue`） | 无独立菜单（`index.vue:14,49-52` 引入） | 无直接请求，数据由父组件 props 传入 | 随父页面 |
| 时段折线图（`views/erp/home/modules/time-summary-chart.vue`） | 无独立菜单（`index.vue:15,58-62` 引入） | GET `/erp/sale-statistics/summary`；GET `/erp/sale-statistics/time-summary`；GET `/erp/purchase-statistics/summary`；GET `/erp/purchase-statistics/time-summary`（`time-summary-chart.vue:31-43`） | 随父页面 |

### 首页卡片数据来源（统计口径）

| 卡片/图表 | 展示字段 | API | 统计口径（时间范围 / 计算） | 来源 file:line |
|---|---|---|---|---|
| 今日销售 / 今日采购 | saleSummary.todayPrice / purchaseSummary.todayPrice | GET `/erp/sale-statistics/summary`、GET `/erp/purchase-statistics/summary` | 今日 00:00 起、无上界：销售 `SUM(erp_sale_out.total_price) − SUM(erp_sale_return.total_price)`；采购 `SUM(erp_purchase_in.total_price) − SUM(erp_purchase_return.total_price)`；均过滤 `status=20` | `index.vue:27-30`；`summary-card.vue:38-42`；`ErpSaleStatisticsController.java:40,45-48`；`ErpPurchaseStatisticsController.java:40,45-48`；`ErpSaleStatisticsMapper.xml:7-28` |
| 昨日销售 / 昨日采购 | saleSummary.yesterdayPrice / purchaseSummary.yesterdayPrice | 同上 | 左闭右开 `[昨天 00:00, 今天 00:00)`（Controller 传 `endTime=today`） | `summary-card.vue:44-48`；`ErpSaleStatisticsController.java:41,46`；`ErpPurchaseStatisticsController.java:41,46` |
| 本月销售 / 本月采购 | saleSummary.monthPrice / purchaseSummary.monthPrice | 同上 | 本月 1 日 00:00 起、无上界 | `summary-card.vue:51-55`；`ErpSaleStatisticsController.java:42,47`；`ErpPurchaseStatisticsController.java:42,47` |
| 今年销售 / 今年采购 | saleSummary.yearPrice / purchaseSummary.yearPrice | 同上 | 本年 1 月 1 日 00:00 起、无上界 | `summary-card.vue:58-62`；`ErpSaleStatisticsController.java:43,48`；`ErpPurchaseStatisticsController.java:43,48` |
| 近 N 个月折线图 | time（`yyyy-MM`）/ price | GET `/erp/sale-statistics/time-summary`、GET `/erp/purchase-statistics/time-summary` | `count` 默认 6（前端不传）；逐月 `[月初 00:00, 月末 23:59:59.999999999)`，SQL 用 `< endTime`；月份升序 | `time-summary-chart.vue:109-117,127-140`；`ErpSaleStatisticsController.java:54-64`；`ErpPurchaseStatisticsController.java:54-64`；`LocalDateTimeUtils.java:639-641,660-662` |

### TODO

- 4 张依赖表的生产建表 DDL 未收录于公开 SQL（grep 无命中），“允许空/默认/既有索引”默认无法确认；仅 `erp_purchase_in` 有转换器测试夹具可参考（`test_convertor.py:164-192`，见上文），仍以生产 DDL 复核；`total_price` 的 `decimal(24,6)` 精度为 TODO，需以真实 DDL 或财务口径核对。
- `tenant_id`：按 D-003 已确认——租户关闭，ERP 表不含 `tenant_id`；XML 条件在 `<if>` 内，`TenantContextHolder.getTenantId()` 为 null 时恒不拼接，与目标 schema 一致。官方上游 DDL 曾有该列（`test_convertor.py:188`），本项目不建。
- XML 的租户条件使用 `${...}` 文本替换而非 `#{}` 预编译（`ErpPurchaseStatisticsMapper.xml:14,25`、`ErpSaleStatisticsMapper.xml:14,25`）；安全性/设计意图待确认。
- `time-summary` 的 `endTime` 为当月最后一纳秒（`LocalDateTimeUtils.java:660-662`），SQL 用 `< #{endTime}`，该纳秒区间记录不计入；是否为预期待确认。
- `count` 无 `@Min/@Max` 校验，传 0 或负数时返回空列表（`ErpSaleStatisticsController.java:57-59`、`ErpPurchaseStatisticsController.java:57-59`）；前端 API 也未暴露 `count`，是否预期待确认。
- 前端金额以 `decimals=0` 四舍五入并加千分位展示（`count-to-animator.vue:25-38,101-120`），后端 `BigDecimal` 的分位被舍去；是否符合财务展示要求待确认。
- 上述 4 条依赖表索引仅为跨域建议，需与采购/销售域片段合并去重；本域不建表、不改表。
- 首页与两个图表重复请求 summary（`index.vue:27-30` + `time-summary-chart.vue:31-43`，合计 6 次请求），且 `type` 变化不重新取数（`time-summary-chart.vue:148-150` 仅 `onMounted`）；是否后续优化待确认（不影响 schema）。
- 任务给定的 `erp/homestats` 在公开 SQL 无命中；实际目标菜单为 id=736、`path=home`、`component=erp/home/index.vue`（`backend/sql/mysql/ruoyi-vue-pro.sql:3964`，父菜单 597），需确认是否即目标菜单。

### 校验记录

- issue 1（blocker，tenant_id 索引）：**fixed** — 已核实 `docs/decision-log.md:31-32`（D-003：ERP 表不含 `tenant_id`，条件恒为 false）与 XML `<if>` 条件（`ErpPurchaseStatisticsMapper.xml:13-15,24-26`、`ErpSaleStatisticsMapper.xml:13-15,24-26`）。4 条索引建议首列已删除 `tenant_id`，改为 `(status, 业务时间, total_price)` 并与采购/销售域单列索引合并去重；依赖表字段节已区分“上游 DDL 曾有 / 本项目不建”，原 tenant_id TODO 已按 D-003 关闭。
- issue 2（minor，erp_purchase_in 夹具）：**fixed** — 已核实 `_ref/ruoyi-vue-pro/sql/tools/test_convertor.py:164-192` 夹具；补充 `status`/`in_time`/`total_price` 的 NOT NULL、既有 `UNIQUE no` 与 `idx_order_id`，并注明为转换器测试样例、仍需以生产 DDL 复核。
