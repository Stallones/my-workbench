# P0b 账户与总账技术设计

- 日期：2026-11-19
- 状态：已完成并应用（D-027）
- 关联：`D-025`（P0a）、`D-026`（库存，迁移号顺延）、`D-027`（P0b）、`docs/local-business-finance-plan.md`

## 1. 目标

P0b 把「账户」和「收支明细总账」做成一套可核对的资金账：

1. `680 账户管理`：账户新增/编辑/停用、期初余额、账户间转账、当前余额。
2. `31023 收支明细总账`：按资金来源逐笔展示，带账户 Running Balance；支持账户/项目/日期/方向/来源筛选；提供其他收入/其他支出登记。
3. `31043 收款单`：新增收款保存即过账入账；保留历史草稿的过账入口。
4. 账户余额与总账期末余额由同一批资金来源计算，不维护第二套余额表。

## 2. 核心口径

### 2.1 资金来源（sourceType）

| sourceType | 含义 | 方向 | 金额来源 | 是否内部 |
|---|---|---|---|---|
| `OPENING` | 账户期初 | 收入 | `erp_fin_account_opening.opening_balance` | 是（不计本期收支） |
| `SALES_RECEIPT` | 销售收款 | 收入 | `erp_finance_receipt.receipt_price`，status=20 | 否 |
| `PURCHASE_PAYMENT` | 采购付款 | 支出 | `erp_finance_payment.payment_price`，status=20 | 否 |
| `PROJECT_RECEIPT` | 项目收款 | 收入 | `erp_fin_owner_receipt.amount`，status=10 且 settlement_type=CASH | 否 |
| `SALARY` | 工资付款 | 支出 | `erp_fin_payment` 成功明细合计，status=20/30 | 否 |
| `REIMBURSE` | 报销付款 | 支出 | 同上 | 否 |
| `PROJECT_PAYMENT` | 其他项目付款 | 支出 | 同上 | 否 |
| `TRANSFER_IN` / `TRANSFER_OUT` | 账户转账 | 收入/支出 | `erp_fin_account_transfer.amount`，status=10 | 是（不计本期收支） |
| `OTHER_INCOME` / `OTHER_EXPENSE` | 其他收入/支出 | 收入/支出 | `erp_fin_other_entry.amount`，status=10 | 否 |

付款单按单头生成一条资金流水，金额取该单 `status=10` 的明细合计；失败单中已成功明细仍计入，未成功明细不计入。付款类型映射：
- `SALARY` → `SALARY`
- `REIMBURSE` → `REIMBURSE`
- 其余（`SUBCONTRACT`/`PREPAY`/`TAX`/`OTHER`）→ `PROJECT_PAYMENT`

### 2.2 期初与 Running Balance

- 每个账户最多一条期初（`erp_fin_account_opening`，已有唯一索引）。
- 有期初的账户，只统计 `bizDate >= openingDate` 的资金流水；期初日之前的流水视为已包含在期初余额中，避免重复。
- 无期初的账户从 0 起算，统计全部流水。
- 全账户视图的 Running Balance 按账户分别累计：每一行展示「该行账户在该笔之后的余额」，不是全账户合计。
- 页面汇总的 `endBalance` 为所选账户在 `endDate` 的余额合计；`beginBalance` 为 `beginDate` 之前的余额合计。
- 排序：`bizDate` → `occurTime` → 来源优先级（OPENING 0、TRANSFER 1、OTHER 2、业务单据 3）→ 来源 id → 行号。保证同一日期下期初先计入。

### 2.3 项目筛选

- 施工单据直接按 `project_id`；ERP 收付款通过 `erp_project_doc` 关联。
- 项目筛选只影响**展示行和本期收支合计**，不影响 Running Balance 的账户累计；因此每行余额仍是真实账户余额。

### 2.4 内部转账与其他收支

- 转账保存即生效（status=10），支持作废（status=40）。作废后不再出现在总账，重新计算余额。
- 其他收入/支出保存即生效（status=10），支持作废（status=40）。
- 转账和期初不计入「本期收入/本期支出」，但计入账户余额。
- 其他收支计入「本期收入/本期支出」。

## 3. 数据库（V25）

> D-026 库存设计原计划占用 V25–V27，但尚未写迁移。P0b 先落 V25；D-026 顺延为 V26–V28，避免 Flyway 乱序。

新增表：

### 3.1 `erp_fin_account_transfer`

- `id`, `no`, `from_account_id`, `to_account_id`, `transfer_date`, `amount numeric(24,6)`, `status smallint`（10 已生效/40 已作废）, `remark`, 审计字段。
- 唯一索引 `no WHERE deleted=0`；索引 from/to/date/status。
- 序列 `erp_fin_account_transfer_seq`。

### 3.2 `erp_fin_other_entry`

- `id`, `no`, `account_id`, `entry_date`, `direction varchar(8)`（`IN`/`OUT`）, `category varchar(64)`, `amount numeric(24,6)`, `project_id`, `counterparty varchar(128)`, `status smallint`（10 已生效/40 已作废）, `remark`, 审计字段。
- 唯一索引 `no WHERE deleted=0`；索引 account/date/direction/status/project。
- 序列 `erp_fin_other_entry_seq`。

### 3.3 菜单按钮

在 `680 账户管理` 下新增：
- `31342 账户转账查询` → `erp:account:transfer:query`
- `31343 账户转账` → `erp:account:transfer:create`
- `31344 账户转账作废` → `erp:account:transfer:void`

在 `31023 收支明细总账` 下新增：
- `31345 其他收支登记` → `erp:fund-ledger:entry:create`
- `31346 其他收支作废` → `erp:fund-ledger:entry:void`

role 1 与 role 300 补齐授权；V25 可重复执行，结尾 `setval`。

## 4. 后端接口

### 4.1 总账

`GET /erp/fund-ledger/page`，权限 `erp:fund-ledger:query`

请求参数：
- `pageNo`, `pageSize`
- `accountId`, `projectId`
- `beginDate`, `endDate`（yyyy-MM-dd，含）
- `direction`：`IN`/`OUT`，可空
- `sourceType`：上表值；`TRANSFER` 匹配转入+转出，`OTHER` 匹配其他收入+其他支出
- `keyword`：匹配单号/来源名称/对方/备注

响应 `FundLedgerPageRespVO`：
```json
{
  "list": [FundLedgerLineRespVO],
  "total": 100,
  "beginBalance": "10000.000000",
  "endBalance": "12000.000000",
  "totalIncome": "5000.000000",
  "totalExpense": "3000.000000",
  "transferInAmount": "1000.000000",
  "transferOutAmount": "1000.000000",
  "balanced": true,
  "checkDifference": "0.000000"
}
```

`FundLedgerLineRespVO` 关键字段：
`lineKey`, `sourceType`, `sourceName`, `sourceId`, `bizNo`, `bizDate`, `accountId`, `accountName`, `direction`, `amount`, `balance`, `projectId`, `projectName`, `counterpartyName`, `remark`, `internal`。

`GET /erp/fund-ledger/account-balances?accountId=`，权限 `erp:fund-ledger:query`
返回 `FundAccountBalanceRespVO[]`：`accountId`, `accountName`, `openingDate`, `openingBalance`, `incomeAmount`, `expenseAmount`, `balance`。其中 income/expense 为累计流入/流出（含转账），用于账户页核对。

### 4.2 账户转账

- `GET /erp/account-transfer/page`，`erp:account:transfer:query`
- `POST /erp/account-transfer/create`，`erp:account:transfer:create`
- `POST /erp/account-transfer/void?id=`，`erp:account:transfer:void`

请求：`fromAccountId`, `toAccountId`, `transferDate`, `amount`, `remark`。
校验：转出/转入账户存在且启用、不能相同、金额 > 0、日期必填。单号前缀 `ZZ`。

### 4.3 其他收支

- `GET /erp/fund-other-entry/page`，`erp:fund-ledger:query`
- `POST /erp/fund-other-entry/create`，`erp:fund-ledger:entry:create`
- `POST /erp/fund-other-entry/void?id=`，`erp:fund-ledger:entry:void`

请求：`direction`（IN/OUT）、`accountId`、`entryDate`、`category`、`amount`、`projectId?`、`counterparty?`、`remark?`。金额 > 0，账户启用，项目存在（如填）。单号前缀 `QT`。

### 4.4 收款一步式

- `POST /erp/owner-receipt/create-and-post`，权限 `erp:owner-receipt:create` + `erp:owner-receipt:post`
- 服务层 `createAndPostOwnerReceipt`：外层 `@Transactional` 内调用 `createOwnerReceipt` → `postOwnerReceipt`；任一步失败整体回滚。
- 前端新增收款调用该接口；历史草稿仍可走「过账」。

## 5. 前端

### 5.1 `views/erp/finance/account/index.vue`

- 列表增加「期初余额、累计流入、累计流出、当前余额」列；余额来自 `/erp/fund-ledger/account-balances`，按 accountId 合并。
- 顶部显示账户余额合计。
- 工具栏：
  - 新增结算账户（原）
  - 期初维护（复用 `views/erp/construction/finance/fund-ledger/modules/opening-list.vue`）
  - 账户转账（新 `modules/transfer-list.vue` + `transfer-form.vue`）
  - 导出（原）
- 账户增删改逻辑不变。

### 5.2 `views/erp/construction/finance/fund-ledger/index.vue`

- 改为 `useVbenVxeGrid` 明细表。
- 筛选：账户、项目、日期范围、方向、来源、关键字。
- 汇总：期初余额、本期收入、本期支出、转账净额、期末余额、校验状态。
- 列：日期、账户、来源、单据号、项目、对方、收入、支出、余额、备注、操作。
- 工具栏：其他收入、其他支出、期初维护。
- 其他收支行可「作废」；期初行只读。
- `modules/other-entry-form.vue`：按方向预填，账户/日期/类别/金额/项目/对方/备注。

### 5.3 收款单

- `api/erp/construction/owner-finance` 增加 `createAndPostOwnerReceipt`。
- `owner-receipt/modules/form.vue` 新增分支调用一步式接口；提示「收款成功，已入账」。
- 页面新增按钮文案可保留「新增甲方收款」，但明确保存即入账。

## 6. 验收

1. 新建账户 → 维护期初 → 账户列表显示当前余额。
2. 新建转账 → 两个账户余额一增一减；总账出现转入/转出行，且本期收支不含转账。
3. 新建其他收入/支出 → 总账出现对应行，账户余额变化；作废后余额恢复。
4. 工资/报销/采购付款/项目收款各产生一条来源明确的总账行；项目收款保存即过账。
5. 总账 Running Balance 与账户余额一致；`balanced=true`。
6. 项目筛选只过滤展示行，不改变每行账户余额。
7. 后端单元测试、前端 typecheck/lint/build 通过；浏览器实测关键路径。

## 7. 实现边界

- 不修改 V24 及更早迁移；V25 增量。
- 不新增第二套账户余额表；余额由资金来源实时计算。
- 不改核心 ERP 收付款状态机；只在读取侧归集。
- 借支、税仍隐藏，不进入 P0b。
- 页面权限使用既有 `erp:account:*` / `erp:fund-ledger:*` 加 V25 新增按钮权限。
