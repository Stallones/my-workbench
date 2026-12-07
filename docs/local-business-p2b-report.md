# 本地业务 P2b 甲方资金闭环验收报告

日期：2026-11-18
范围：甲方收款/核销、质保金释放/调整/竣工结算、付款计划、甲方对账、应收账龄、资金台账 CASH 收款（P2b）；BOQ/月度计量/应收/质保金台账属 P2a，见 `docs/local-business-p2a-report.md`。

## 1. 交付内容

### 1.1 后端

- **B1 收款/核销**
  - `WorkbenchFinOwnerReceiptService(+Impl)`、`WorkbenchFinOwnerReceiptController`、`vo/receipt/*`：草稿创建/修改/删除、过账、已过账追加核销、作废。
  - 收款单头 + 核销明细；草稿核销只保存不影响应收，过账时锁单头，按应收 id 升序加锁后复核余额并落账。
  - 超付、重复核销、跨项目/跨合同核销、非 CASH 带账户、CASH 缺账户等校验；作废 0/10 状态均反冲已核销金额。
  - 资金台账 `WorkbenchFundLedgerService` 纳入已过账 CASH 甲方收款；非 CASH 结算方式只做核销、不入台账。
- **B2 质保金**
  - 释放：`release/*` 7 个接口。仅 `status=10（已结算）` 且无在途竣工结算调整可创建/修改/审批；审批生成 `RETAINAGE` 应收（`source_id=release.id`，到期日按合同账期）；作废反冲已释放金额并回写状态。
  - 调整：`adjustment/*` 7 个接口。手工调整 MANUAL，正数补扣/负数退还；审批累计 `adjusted_amount` 并重算余额、同步状态；竣工结算自动生成的 SETTLEMENT 调整单只允许审批，禁止改/删/作废。
  - 结算：`settle` 接收最终结算金额与合同最终比例，目标金额 = 最终结算 × 比例，生成多退少补 SETTLEMENT 草稿并返回调整单 id。
- **B3 计划/对账/账龄**
  - 付款计划：`payment-plan/*` 6 个接口；按 (due_date, sort, id) 匹配计量应收；计划生成应收只写 `payment_plan_id`，`source_id/source_no` 为空，`receivable_date` 取生成日、`due_date` 取计划节点；应收作废回置计划（显式清空 `receivable_id`）。
  - 对账：`reconciliation/*` 10 个接口；期间重叠校验（合同行锁）、期初余额、自动拉取应收/收款/已过账付款、明细差异、调整行、确认锁定与差异说明必填、作废。
  - 账龄：`receivable-aging/summary|detail`；6 个桶（未到期/0-30/31-60/61-90/91-180/181+），按客户过滤时质保金只统计该客户作为 CUSTOMER 的合同。
- **编号**：SK（收款）、ZBS（质保金释放）、ZBTZ（质保金调整）、DZ（对账）、FKJH（付款计划）统一走 `WorkbenchNoRedisDAO`，服务端生成、更新不可改号。
- **错误码**：094_023 `RETENTION_RELEASE_FAIL_NOT_SETTLED`、094_024 `RETENTION_SETTLEMENT_ADJUSTMENT_LOCKED`、094_025 `RETENTION_RELEASE_FAIL_SETTLEMENT_PENDING`；095/096 段计划/对账/账龄错误码随 B3 实现。

### 1.2 迁移

- `V20__workbench_owner_finance_menus_p2b.sql`：
  - 页面菜单 4 个：31043 甲方收款、31045 付款计划、31046 甲方对账、31047 应收账龄。
  - 按钮菜单 24 个：31316-31322、31324-31328、31330-31334、31335-31340、31341（避开已占用的 31323/31329）。
  - role 1 授权 28 条（14323-14350）、role 300 授权 28 条（14423-14450）；全部 `ON CONFLICT DO NOTHING`，结尾 `setval`，可重复执行。
- V18 已一次性建齐 P2 所需 13 张表/13 个序列，P2b 未新增表。

### 1.3 前端

- 新增页面：`workbench/finance/owner-receipt`（收款 + 核销）、`payment-plan`、`reconciliation`、`receivable-aging`。
- 质保金页面扩展：释放单/调整单列表与表单、竣工结算弹窗；释放选择仅列出 `已结算 && 余额>0` 的台账。
- `api/workbench/owner-finance/index.ts` 补齐 P2b 接口与类型；账龄类型与 B3 响应对齐；日期继续用 `toDateString` 兼容后端数组序列化。
- 应收编辑禁用项目/合同/来源类型/应收日期，避免已收款应收跨期间改挂。

## 2. 验收结果

### 2.1 后端编译与单测

```bash
cd /home/marcus/project/my-workbench/backend
mvn -pl yudao-module-workbench -am test -Dtest='Workbench*Test' -Dsurefire.failIfNoSpecifiedTests=false
```

结果：`Tests run: 349, Failures: 0, Errors: 0, Skipped: 0`，23 个测试类（surefire 报告为最终一次构建生成）。其中质保金服务测试 61 条。

### 2.2 前端类型检查与构建

```bash
cd /home/marcus/project/my-workbench/frontend
pnpm -F @vben/web-antd typecheck
pnpm -F @vben/web-antd build
```

结果：`typecheck EXIT 0`、`build EXIT 0`（仅有既有 chunk 体积告警）。

### 2.3 V20 独立库验证

在临时库 `my-workbench-p2-test` 执行 V20：

- 菜单 28 条，role 1/300 各 28 条授权；重复执行 exit 0，不产生重复行。
- 与 P2a 合计：P2 菜单 51、role 1 授权 51、role 300 授权 51；P2 字典 18 类型/65 数据。
- 未在开发库 `my-workbench` 执行任何迁移。

### 2.4 P2b API E2E

`E2E_BASE=http://127.0.0.1:48083/admin-api python3 -I /tmp/p2b_e2e.py` → `P2B_E2E_OK`。

覆盖：

- 收款：SK 编号、双应收核销、草稿不落应收、超付/重复核销/跨合同/跨项目/非 CASH 带账户/CASH 缺账户错误码。
- 过账/追加核销/作废：部分收款置 10、全额置 20，作废逐笔反冲并回 0；非 CASH 可核销但不入资金台账，CASH 已过账收款 7000 正确入台账。
- 质保金：未结算禁释放（094_023）、竣工结算生成 +7000 SETTLEMENT 草稿且锁定（update/delete/void 094_024）、待审批结算调整禁释放（094_025）、部分/全额释放、FULL 后状态 20、释放作废恢复 10、负调整退还、余额不足拒绝、释放应收被收款后禁作废。
- 计划：FKJH 编号、生成应收 `source_id/source_no=null`、`payment_plan_id` 指向计划、`dueDate` 取计划节点、`receivableDate` 取生成日；应收作废后计划回 0 且 `receivableId=null`，可删除重建。
- 对账：DZ 编号、自动生成明细、差异锁定需说明、确认后不可改、重叠期间拒绝。
- 账龄：31-60 桶边界与逾期天数、汇总=明细合计、客户过滤下质保金 4000、未知客户质保金 0。
- 编号自动生成与更新不改号（SK/ZBS/ZBTZ/DZ/FKJH）。

### 2.5 P2a 回归与 403

- `E2E_BASE=http://127.0.0.1:48083/admin-api python3 -I /tmp/p2a_e2e.py` → `P2A_E2E_OK`（含 P2a 原用例 + 4 组修复回归）。
- `python3 -I /tmp/p2a_403.py` → `P2A_403_OK`，覆盖收款创建、释放创建、对账确认的 403。

### 2.6 SQL 一致性核对

对 `my-workbench-p2-test` 执行 P2 计划 §8.3 核对点：应收/收款金额恒等式、核销合计不超收款、计划生成应收与计划一对一、质保金余额恒等式（目标+调整−释放−已扣=余额）、对账差异恒等式、账龄桶合计=未收合计，全部返回 `0`。

### 2.7 演示环境

- `my-workbench-demo` 已应用 V20，保留用户已建 1 项目/1 班组/1 工人。
- 48082 后端已换最终 jar，健康 200、admin 登录成功；甲方收款/付款计划/甲方对账/应收账龄页面接口 `code=0`。
- 5667 前端 HTTP 200，可直接进菜单查看；P2a 菜单与数据不受影响。

## 3. 代码评审与修复

### 3.1 B3 只读评审（付款计划/对账/账龄）

多代理评审确认 8 条，全部处理：

| # | 严重度 | 缺陷 | 处理 |
|---|---|---|---|
| 1 | high | 应收作废回置计划用 `updateById` 清 `receivable_id`，NOT_NULL 跳过 null，计划永久卡死 | 显式 `LambdaUpdateWrapper.set(receivableId,null)`；计量作废复用同一逻辑 |
| 2 | high | RETENTION 阶段计划生成的 RETAINAGE 应收无法作废/删除 | 计划应收统一 `sourceId/sourceNo=null`、只保留 `payment_plan_id`；作废 guard 放行 `sourceId==null` |
| 3 | medium | RETAINAGE `source_id` 混用 plan.id 与 release.id，唯一索引/来源查询串单 | 同上，计划应收不再占用 RETAINAGE 来源命名空间 |
| 4 | medium | 对账期间重叠校验非原子，并发可产生重叠；更新撞唯一索引未转业务错误 | create/update 前锁合同行；捕获 `DuplicateKeyException` 转 `RECONCILIATION_PERIOD_EXISTS` |
| 5 | medium | update-items 未传 `theirAmount` 被当 0，静默清零甲方金额 | 未传时保留原值，仅显式传入才更新 |
| 6 | medium | 账龄质保金汇总未应用 `customerId` 过滤 | 按客户 CUSTOMER 合同集合过滤质保金 |
| 7 | low | 计划生成应收把 `receivable_date` 设成 `due_date`，跨对账期间错配 | `receivable_date=生成日`，`due_date=计划节点` |
| 8 | low | 更新计划时 `sort=null` 被重置为 0 | 仅非空时设置 sort |

### 3.2 质保金状态机复核

在释放/结算实现后追加一次状态机对抗复核，提出 4 条：

| # | 严重度 | 问题 | 处理 |
|---|---|---|---|
| 1 | medium | 结算生成待审批 SETTLEMENT 调整时仍可先释放，审批调整时余额转负，调整单无法落账 | 释放 create/update/approve 增加“存在草稿 SETTLEMENT 调整”拦截（094_025）；已补 4 条单测 |
| 2 | low | 释放/调整更新只写非空 remark，界面清空备注不生效（NOT_NULL 既有语义） | 记录为已知取舍，不在本批改全局更新策略 |
| 3 | low | SETTLEMENT 调整锁死后缺少“审批成功累计金额/重算状态”的正向单测 | 补 `approveRetentionAdjustment_settlementDraftAppliesAndKeepsSettled` 等用例 |
| 4 | info | 前端释放选择文件在并行任务中被修改 | 确认属本批“仅已结算且有余额”前端交付，非误改 |

### 3.3 验收中发现并修复

- `resetPlanByReceivableId` 清空外键失效（B3 finding 1，E2E 实测计划状态回 0 但仍指向已作废应收）。
- `voidMeasurement` 同样的 `setReceivableId(null)+updateById` 写法，改为显式 UpdateWrapper。
- 计划生成应收的 RETAINAGE `source_id` 与释放单冲突，统一改为 `sourceId=null`。
- 释放前置条件从“有余额”收紧为“已结算 + 无待批结算调整”。
- 调整审批/释放作废后统一 `applyRetentionStatus`，避免状态停在错误值。

### 3.4 修复后回归

- 全模块：`Tests run: 349, Failures: 0, Errors: 0, Skipped: 0`（23 类）。
- P2b E2E、P2a E2E、403 冒烟全部通过；V20 重复执行通过。
- 前端 typecheck/build 复跑通过。

## 4. 已知取舍与遗留

1. 可选字段（备注/付款条件/计划名称等）传 `null` 时按 MyBatis-Plus NOT_NULL 语义“不修改”，界面“清空备注”不生效；需要清空时后续统一改显式 UpdateWrapper 或约定空串。
2. 对账未做附件上传；差异说明为文本备注。
3. 计划生成应收的应收日期取生成日（为对齐对账期间），不是计划到期日；到期日仍取计划节点并标记 PLAN 来源。
4. 质保金释放必须先完成竣工结算并审批结算调整（含正数补扣）；这是为避免余额转负的硬约束。
5. 账龄 90/91 天边界缺少单测（现有覆盖 0/30/31/60/61/180/181），实现按 `overdueDays` 连续分桶；已记录为测试缺口。
6. 未做项目级数据权限，沿用角色/菜单授权。
7. `LocalDate` 仍按平台 Jackson 配置序列化为数组，前端用 `toDateString` 兼容，未改全局 Jackson。
8. 计划/对账/账龄沿用 P2 单表模型，未新增附件、审批流或多级复核。

## 5. 下一批（建议）

P2（甲方财务：计量→应收→收款→质保金→计划→对账→账龄）至此闭环。后续可另立项：

- P3a 分包/班组结算与付款、发票（多层分包、3/9/13 税率）。
- P3b 材料抵扣与库存联动（MATERIAL_OFFSET）、期初应收批量导入。
- 前端体验：备注清空语义、对账附件、账龄边界单测补齐。
