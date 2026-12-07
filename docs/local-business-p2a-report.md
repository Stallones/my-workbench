# 本地业务 P2a 甲方财务底座验收报告

日期：2026-11-18
范围：BOQ 清单、月度计量、应收台账、质保金台账/当月比率（P2a）；P2b 收款/核销/释放/调整/计划/对账/账龄不在本报告。

## 1. 交付内容

### 1.1 后端

- 新增 `cn.iocoder.yudao.module.workbench` P2a 代码：
  - 13 张表的 DO/Mapper（含 P2b 表的基础 DO/Mapper，P2b 业务未实现）。
  - BOQ：`WorkbenchBoqItemService(+Impl)`、Controller、VO；编码唯一、叶子校验、已计量禁改价/禁删、累计计量。
  - 月度计量：`WorkbenchMeasurementService(+Impl)`、Controller、VO；草稿/申报/审定/作废，BOQ 行锁与超量校验、月率快照、扣款分列、净额、生成应收、付款计划到期日匹配、作废反冲。
  - 应收：`WorkbenchFinReceivableService(+Impl)`、Controller、VO；手工应收 CRUD/作废、自动应收、未收列表、合同账期。
  - 质保金：`WorkbenchFinRetentionService(+Impl)`、Controller、VO；台账查询、当月比率 upsert、`retained/adjusted/released/balance` 累计与行锁。
- 枚举：`BoqItemStatusEnum`、`MeasurementStatusEnum`、`ReceivableSourceTypeEnum`、`ReceivableStatusEnum`、`RetentionTypeEnum`、`RetentionStatusEnum`、`RetentionDocStatusEnum`、`DueDateSourceEnum`。
- 错误码：090/091/092/094 全段；`DocumentBizTypeConstants` 扩展；`WorkbenchNoRedisDAO` 增加 QD/JL/YS/ZBJ 等前缀。
- 合同 `payment_days` 字段贯通 DO/VO/Service，创建缺省 30。

### 1.2 迁移

- `V18__workbench_owner_finance.sql`：13 表、13 序列、13 表注释、18 个业务唯一索引/54 个普通索引、`workbench_contract.payment_days`、18 个字典类型/65 条字典数据。
- `V19__workbench_owner_finance_menus.sql`：P2a 菜单 23 条（31002、31040、31041、31042、31044、31300-31315、31323、31329），role 1/300 各 23 条授权（14300-14322/14400-14422）。

### 1.3 前端

- `api/workbench/owner-finance/index.ts`、`views/workbench/finance/owner-constants.ts`。
- 页面：`finance/boq`、`finance/measurement`、`finance/receivable`、`finance/retention`（台账 + 当月比率）。
- 合同表单增加「账期天数」；P2a 页面不含 P2b 的收款核销/释放/调整/计划/对账/账龄入口。
- 日期字段兼容后端 `LocalDate` 数组序列化（`toDateString`），列表/详情/编辑均可正常显示与回填。

## 2. 验收结果

### 2.1 后端编译与单测

```bash
cd /home/marcus/project/my-workbench/backend
mvn -pl yudao-module-workbench -am test -Dtest='Workbench*Test' -Dsurefire.failIfNoSpecifiedTests=false
```

结果：`Tests run: 197, Failures: 0, Errors: 0, Skipped: 0`，`BUILD SUCCESS`（20 个测试类，含新增 P2a 单测）。评审修复后全模块复跑为 `Tests run: 255, Failures: 0, Errors: 0`（含 P2b 基础与 B3 测试，见 §3）。

### 2.2 前端类型检查与构建

```bash
cd /home/marcus/project/my-workbench/frontend
pnpm -F @vben/web-antd typecheck
pnpm -F @vben/web-antd build
```

结果：`TYPECHECK_EXIT:0`、`BUILD_EXIT:0`（仅既有 chunk 体积告警）。

### 2.3 V18/V19 独立库验证

在 `my-workbench-p2-test`（开发库 `my-workbench` 的副本，已应用 V11-V17）执行 V18/V19：

- `workbench_*` 表：13 张新增；业务序列：13 个；表注释 13 条。
- 唯一索引：31 个（13 主键 + 18 业务唯一）；普通索引 54 个。
- `workbench_contract.payment_days`：`integer NOT NULL DEFAULT 30`。
- 字典：18 类型（722-739）、65 数据（3204-3268）。
- 菜单：23 条；授权：role 1/300 各 23 条（合计 46）。
- 未在开发库 `my-workbench` 执行任何迁移。

### 2.4 独立库 API E2E

`E2E_BASE=http://127.0.0.1:48083/admin-api python3 -I /tmp/p2a_e2e.py` → `P2A_E2E_OK`。

覆盖：

- BOQ 编码唯一、父项不可计量、已计量禁改价/禁删、累计计量不超量。
- 计量审定：申报快照、审定数量上限、扣款分列、质保金月率快照、净额、生成 1 张 MEASUREMENT 应收、合同账期到期日（45 天）。
- 同合同+期间唯一、重复审定拒绝、重复期间拒绝。
- 计量作废：应收置 40、BOQ 累计回退、质保金 retained/balance 回退；作废后可重新审定同期间。
- 月率快照：2026-11=3%、2026-12=5%，修改 2027-01 比率后历史快照不变；停用月率回退合同比例。
- 手工应收 CRUD/作废；自动应收禁止手工作废（092_009）。
- 净额为负、审定超申报、BOQ 超量等错误码。
- P2 业务编号自动生成（QD/JL/YS/ZBJ）且更新请求携带伪造 `no` 不改号。
- 403 冒烟：无权限用户调用计量审定/BOQ 查询返回 403。

### 2.5 SQL 一致性核对

对 `my-workbench-p2-test` 执行 §8.3 核对点：应收/收款金额恒等式、计量扣款/净额恒等式、质保金余额恒等式、BOQ 累计不超量、计量与应收来源唯一性，全部返回 `0`。

### 2.6 演示环境

- `my-workbench-demo` 已应用 V18/V19，保留用户已建的 1 个项目/1 个班组/1 个工人。
- 48082 后端已换 P2a jar，5667 前端可访问；管理员菜单已出现 BOQ 清单、甲方结算（月度计量/应收台账/质保金），P2b 菜单未提前插入。

## 3. 代码评审与修复

### 3.1 评审结果

对 P2a 后端（BOQ/计量/应收/质保金）做了多代理对抗式评审（发现 → 独立复核），最终确认 9 条（含 2 条重复表述），去重后 7 个缺陷：

| # | 严重度 | 缺陷 | 处理 |
|---|---|---|---|
| 1 | high | 0 审定量的 BOQ 行可被删除，之后计量单作废因取不到该行永久失败（应收/质保金/B 行无法反冲） | 删除 BOQ 前校验“被非作废计量单引用”（090_014）；作废时缺失行按 0 审定量跳过 |
| 2 | high | 应收更新 guard 未比较 `receivableDate/sourceType`，已收款应收可改日期跨对账期间重复计入 | 项目/合同/来源/应收日期创建后不可改（092_013）；已收款仅金额/到期日受限 |
| 3 | medium | 应收更新可改合同/项目，客户快照不重算，产生错挂客户 | 同上不可变；客户按合同重新解析，解析空保留旧值 |
| 4 | medium | 质保金首次建账并发：唯一键冲突后在同事务内 SELECT，PostgreSQL 已 25P02 | 建账前锁合同行（`selectByIdForUpdate`），删除冲突内回读 |
| 5 | medium | BOQ 父项可迁到另一合同，子项仍留原合同，子项此后无法编辑 | 有子项时禁止改合同/项目（090_013） |
| 6 | low | 已计量叶子可再挂启用子项，剩余量从叶子列表消失 | 已计量父项禁止挂启用子项（090_012）；停用子项允许 |
| 7 | low | 当月质保金比率并发首次保存，后到请求报“已存在”而非 upsert | 按期间取 `pg_advisory_xact_lock` 后照常 select/update |

### 3.2 验收中发现并修复

- 付款计划回置：`plan.setReceivableId(null) + updateById` 受 MyBatis-Plus NOT_NULL 影响未清空外键，计划状态回 0 但仍指向已作废应收。改为显式 `LambdaUpdateWrapper.set(receivableId, null)`（P2b B3 代码）。
- 计量作废回置计划：同一写法的 P2a 缺陷，改为显式 UpdateWrapper，并保留行锁与匹配条件。
- 全模块自查 `setXxx(null) + updateById` 清空写法，仅上述两处，其余为 insert 前赋值或防覆盖 `setNo(null)`。

### 3.3 修复后回归

- 全模块单测：`Tests run: 255, Failures: 0, Errors: 0, Skipped: 0`（22 个测试类）。
- P2a E2E 追加 4 组回归用例：应收不可变字段（092_013）、已计量父项挂启用子项（090_012）、有子项父项改合同（090_013）、计划生成应收作废回置计划；`E2E_BASE=http://127.0.0.1:48083/admin-api python3 -I /tmp/p2a_e2e.py` → `P2A_E2E_OK`。
- V20 在临时库 `my-workbench-p2-test` 执行并重复执行成功：28 条 P2b 菜单、56 条授权，可重复执行。

## 4. 已知取舍与遗留

1. 月度计量/付款计划只实现到期日匹配逻辑；付款计划 CRUD 属 P2b，P2a 页面不展示计划选择。
2. 质保金释放/调整/结算、甲方收款/核销、对账、账龄、CASH 收款入台账属 P2b。
3. 后端 `LocalDate` 按平台 Jackson 配置序列化为数组；P2a 前端已用 `toDateString` 兼容，未改全局 Jackson 配置。
4. 计量审定允许净额为 0 时生成 0 元应收（便于闭环与审计）；账龄只统计未收金额 >0 的应收。
5. 应收自动来源只能通过源单作废；手工来源未收款可删除/作废。
6. 当月质保金比率状态使用本地 0/20（与 DDL 一致），未复用 `common_status`（0/1）。
7. P2a 未做项目级数据权限；沿用角色/菜单授权。

## 5. 下一批

P2b：甲方收款/核销、质保金释放/调整/结算、付款计划、对账、账龄、资金台账 CASH 收款、V20 菜单。
