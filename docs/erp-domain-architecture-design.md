# ERP 业务与财务联动总体架构设计

> 日期：2026-11-21
> 状态：**评审修订稿（v1.1，已吸收架构与代码评审意见，待确认后开工；尚未写代码、未建迁移）**
> 关联决策：`D-024`（ERP 单域重构）、`D-025`（财务菜单合并与材料成本 B 口径）、`D-026`（BOQ 单维库存 v2.1）、`D-027`（账户与收支总账）、`D-028`（本架构与三阶段细化设计评审修订）
> 分阶段细化设计索引：
> - 阶段一：[账务收口、统一付款、材料成本与毛利看板设计](./erp-stage1-finance-cost-design.md)（`V33–V34`）
> - 阶段二：[机械租赁（按天台班/自有档案 + 按供应商月结）设计](./erp-stage2-machine-lease-design.md)（`V35–V36`）
> - 阶段三：[工程管理（月度计量 4 类汇总 + 清单/定额双价 + 正负签证与返工）设计](./erp-stage3-engineering-measurement-design.md)（`V37–V38`）

---

## 1. 设计背景与问题诊断

当前项目管理与劳务管理已基本成型，采购与 BOQ 单维库存（D-026 v2.1）已落地，财务管理已完成账户与收支明细总账（D-027 P0b），但采购、工程（待补齐）、机械租赁（未做）、库存与财务之间联动过多且存在口径断层：

1. **三类事件混杂**：业务发生（采购订单、台班、记工、消耗草稿）、成本确认、资金收付边界不够锋利，导致跨模块互相写状态或不知道该在哪张单记账。
2. **现存代码口径割裂**（基于 V1–V32 源码核验）：
   - 材料成本缺过账：D-025/D-026 约定按采购入库减退货确认材料成本，但 `ErpPurchaseInServiceImpl` / `ErpPurchaseReturnServiceImpl` 尚未写入 `erp_project_cost`，且 `erp_project_cost` 缺少 `posting_version`，无法支撑入库反审核后重审。
   - 付款双轨与项目丢失：施工侧走 `erp_fin_payment`（工资/报销），采购走核心 `erp_finance_payment`；后者无 `project_id` 字段且在草稿期（`create`）即回写入库单已付金额，资金总账按项目筛选只能依赖手工 `erp_project_doc`。
   - 合同清单只读与 A/B 料范围断档：`V31/V32` 将「合同清单」设为只读后，缺乏 `MATERIAL` 维护入口；同时现场甲供 A 料几乎直接取自合同清单，而当前 `ErpOwnerSuppliedInServiceImpl` 仅允许 `MATERIAL` 类型。
   - 客户下线校验残留：`V30` 已将客户菜单下线并确立“甲方 = 项目主体”，但 `ErpMeasurementServiceImpl.validateContract`、`ErpOwnerSuppliedInServiceImpl`、`ErpOwnerReturnServiceImpl` 仍强校验 `CUSTOMER`/`customerId`。
   - 菜单目录分散：`31040 甲方结算`、`31400 项目材料`、`617 仓库管理`、`31030 报表` 与 `31020 财务管理` 职责交叉。

解法不是再堆关联表，而是**分线、分账、定死过账点**：业务域只管业务单据与证据，财务域只维护四本账，域与域之间只通过固定「过账点」和「反冲点」连接。

---

## 2. 已拍板的核心业务口径（5 条硬约束）

本系列文档严格锁定以下 5 条已确认口径，后续开发与验收不得漂移：

1. **材料成本确认选方案 B（采购入库/退货确认材料成本）+ A/B 料范围对齐**
   - **甲供 A 料**：只有数量、没有成本（单价与金额恒 0，不写 `erp_project_cost`，不产生应付）；范围几乎就是合同清单里的内容，允许在甲供入库/退回中引用合同清单 `WORK` 启用叶子项或 `MATERIAL` 材料项。
   - **乙供 B 料**：既有数量又有成本；采购入库审核时写数量账（B 批次）+ 写 `MATERIAL` 成本账 + 形成供应商应付；采购退货审核时按原批次扣减数量账并按**原批次成本**冲减 `MATERIAL` 成本，退货单金额与原批次成本的差额单列 `PURCHASE_RETURN_DIFF` 记入 `OTHER` 损益，保证「库存估值变动 ≡ `MATERIAL` 成本变动」。
   - **A/B 引用 `WORK` 穿透保护与“一项目一现场仓”边界**：后端必须同步打通 `ErpBoqItemServiceImpl` / `ErpStockLedgerServiceImpl` / 订单入退及计量消耗共 9 处 `stock_unit` 与类型校验，并锁死已入库存的 `WORK` 项（禁删/禁改属性/禁挂子项）；选品与报表侧将“产值(`erp_fin_measurement_item`)”与“库存(`erp_stock*`)”彻底解耦防双读。当前架构强制“**一项目一现场仓**”隔离（无跨项目材料调拨单与期末退库/报废处置单，已列入后期扩展与完工余料预警）。
   - **工程耗料与参考毛利命名**：月度计量审定时按消耗行（A/B）仅扣减数量账与库存估值，**不再次写 `erp_project_cost`**；项目毛利报表列示「投入口径毛利」「期末在库 B 料估值」「**含期末库存参考毛利**（投入口径毛利 + 期末在库 B 料估值）」，并明确说明后者未扣除呆滞、施工损耗或完工余料减值。
2. **统一付款、跨项目分摊与退货现金退款（无分包）**
   - 以 `erp_fin_payment` + `erp_fin_payment_item` 作为全系统**唯一付款引擎**，承载采购入库/退货（允许 `PURCHASE_RETURN` 负向明细，单头总实付仍 `> 0`）、机械月结、工资、报销及税金/其他支出；新增 **`erp_fin_payment_item_project`** 记录跨项目工资/报销/机械付款的项目分摊；供应商直接现金退赔（不抵扣应付时）走收支总账「其他收入」关联 `PURCHASE_RETURN` 核销 `refund_price` 并流入资金账。
   - 旧核心 `erp_finance_payment` 退为历史只读，关闭其写入口与菜单展示，同时按原采购入库单回填历史付款项目归属（无法归属者单列「未归属历史付款」兜底）；各业务页保留「一步快捷付款」按钮，共用同一套付款过账内核。
   - **无分包、无借支业务边界**：新流程、界面、报表、应付视图与新建单据枚举不开放分包与借支入口（属当前阶段业务边界，非技术限制；历史表列为兼容保留）。
3. **机械租赁只做台班（含自有/外租分型）、按天计费、油修归报销**
   - 机械目录区分**外租（`LEASED`，必填供应商）**与**自有（`OWNED`，无供应商、禁录台班与月结）**；外租台班记录按天计费（`shift_days > 0`，当日单价可调不回写目录，同机同日超 `1` 天需服务端强制确认留痕，可选挂 `LEASE` 租赁合同）→ 按供应商月度结算（允许同月拆多单，唯一过账点：按结算明细逐条写 `MACHINE` 成本 + 形成统一应付）。
   - 自有及外租设备的油料、维修费统一走**报销单**（`MACHINE_FUEL`/`MACHINE_REPAIR` → `MACHINE` 成本），机械档案增加「含油/含修」标记以防与租赁结算双计；允许选“公共/未指定机械”并在单机汇总表单列兜底对齐。
4. **工程管理只能按月度计量，不做施工进度**
   - 不建施工进度确认、施工日报或独立工件加工台账（属阶段业务边界）；`erp_project.consumption_source` 固定为 `MEASUREMENT`。
   - **本月计量合计构成** = ① 装新清单工件（`NEW_INSTALL`） + ② 旧件拆除（`DEMOLITION`） + ③ 签证变更（`CHANGE_VISA`，支持正增补与负核减） + ④ 甲方责任返工（`REWORK`）。
   - **计价规则**：清单内（`BOQ`）按 `工程量 × 清单单价`；**清单外（`QUOTA`）按 `工程量 × 定额单价`**（支持 `(code, spec)` 唯一定额参考库，审定时定死 `approved_unit_price` `NULL` 取申报价、`0` 为零价）。
   - **“转月总预收/应收”与返工闭环**：月度计量申报汇总本月 4 类净申报额（`declared_amount`）；甲方审定后核定 4 类金额（`approved_amount`）扣减预付款/甲供扣款/质保金/罚款得到净额（`net_amount >= 0`），**同一事务自动生成财务应收台账（`erp_fin_receivable`）及质保金台账**。乙方自身/供应商责任返工不进入计量、不重复记成本，改为结构化挂接供应商/班组/工人，支持现金索赔/扣款追溯与毛利表「返工损失备忘额」展示。
5. **接受 7 目录菜单重组（无分包）**
   - 在 ERP 根 `597` 下保持 `736 ERP 首页`，其余菜单统一收敛为 7 个业务目录：`项目管理`、`工程管理`、`采购管理`、`库存管理`、`机械租赁`、`劳务管理`、`财务管理`。

---

## 3. 总体架构：两线、四账、一对象

- **唯一成本与核算对象**：项目 `project_id`。合同（业主/补充/采购/机械租赁）和清单行作为单据归属与下钻维度，不另起第二套账。
- **两条主线**：
  - **收入线（甲方付款依据）**：仅工程域（月度计量审定 + 质保金释放）形成甲方应收，采购/库存/机械/劳务/报销永远不产生收入。
  - **成本线（乙方成本支出）**：采购（B 料入库按批次成本、退货按原批次成本+价差）、机械月结（按明细行）、工资单、报销单（含油修）、入成本的其他支出，通过各自固定过账点单向写入成本账与往来应付。

```mermaid
flowchart LR
  P["项目管理 (31000)<br/>唯一核算对象: project_id<br/>项目 / 合同 / 合同清单(WORK) / 项目仓"]

  subgraph INC["收入线：唯一甲方付款依据"]
    E1["工程管理 (31500)<br/>正负签证(BG) / 返工管理(FG) / 定额库(DE)"]
    E2["月度计量 (JL)<br/>装新+拆除+正负签证+甲方返工<br/>清单价 / 定额价"]
    E1 --> E2
  end

  subgraph COST["成本线：乙方支出"]
    C1["采购 + 库存 (636 / 617)<br/>采购订单(证据) → B入库/退货(批次成本+价差)<br/>A甲供入/退(仅数量)"]
    C2["机械租赁 (31550)<br/>台班记录(TB,证据) → 机械月结(JXJS)"]
    C3["劳务管理 (31010)<br/>每日签到(WG,证据) → 工资单(GZ)"]
    C4["报销 / 其他收支 (31020)<br/>报销审批(含油修) / 其他收支(QT,含现金退赔)"]
  end

  subgraph LEDGER["财务四本账"]
    L1["① 数量账<br/>ErpStockLedgerService<br/>A/B 批次余量 / 投影 / 流水"]
    L2["② 成本账<br/>ErpProjectCostService<br/>6类有效成本 / 版本+project_id防重"]
    L3["③ 往来账<br/>AR 应收(含质保金)<br/>AP 统一应付 + ErpFinPaymentService + 项目分摊子表"]
    L4["④ 资金账<br/>ErpFundLedgerService<br/>只读收支总账 + 账户余额"]
  end

  RPT["项目成本台账 & 毛利报表<br/>审定产值 − 6类总成本 = 投入毛利<br/>投入毛利 + 在库B料估值 = 含期末库存参考毛利<br/>实收 − 实付(分摊+历史归属) = 净现金流"]

  P -.归属.-> INC
  P -.归属.-> COST

  E2 -- "审定: 扣A/B数量" --> L1
  E2 -- "审定: 净额转应收+质保金" --> L3

  C1 -- "B入/退 + A入/退" --> L1
  C1 -- "B入/退(批次成本): MATERIAL; 价差: OTHER" --> L2
  C1 -- "B入/退: 应付±" --> L3

  C2 -- "月结确认(按明细行): MACHINE成本" --> L2
  C2 -- "月结确认: 应付+" --> L3

  C3 -- "工资确认: LABOR成本" --> L2
  C3 -- "工资确认: 应付+" --> L3

  C4 -- "审批/生效: MACHINE/MATERIAL/EXPENSE等" --> L2
  C4 -- "报销应付+ / 退货赔款现金核销" --> L3

  L3 -- "收款 / 统一付款(核销+项目分摊，不重复记成本)" --> L4
  L1 --> RPT
  L2 --> RPT
  L3 --> RPT
  L4 --> RPT
```

### 四本账职责红线与写入口

| 账本 | 记什么 | 唯一写入口 / 查询事实源 | 架构铁律 |
|---|---|---|---|
| **① 数量账** | A/B 批次库存余量、聚合投影、不可变流水、计量消耗子表 | `ErpStockLedgerService.post/reverse/correctConsumption` | 批次 `remain_count` 为数量权威；A 供成本恒 0；计量消耗只写本账，不写成本账；统一走 `resolveEffectiveStockUnit` 兼容 `WORK`/`MATERIAL` |
| **② 成本账** | 按项目归集的 **6 类有效成本**（`LABOR` 人工 / `MATERIAL` 材料 / `MACHINE` 机械 / `EXPENSE` 费用 / `TAX` 税金 / `OTHER` 其他；表结构保留 `SUBCONTRACT`/`REWORK` 历史兼容但不写入，返工损失另设非成本备忘） | `ErpProjectCostService`（`addCost` / `addOffsetCost` / `reverseCost` / `reactivateCost`） | 唯一键含 `project_id + posting_version`；失败重试（`reactivateCost`）与重审升版本严格分离；**有源单的付款核销绝不重复写成本** |
| **③ 往来账** | 甲方应收与质保金（AR）、乙方应付（AP）与核销、跨项目付款分摊明细 | AR：`ErpFinReceivableService` / `ErpFinOwnerReceiptService`<br/>AP：`ErpPayableQueryService` + `ErpFinPaymentService` + `erp_fin_payment_item_project` | 只有生效单据进往来；`PURCHASE_RETURN` 允许负明细抵扣且支持其他收入登记现金退款；已核销单据禁止源单反审核/作废 |
| **④ 资金账** | 结算账户期初、收付款流水、转账、其他收支、账户当前余额 | `ErpFundLedgerService`（只读实时聚合计算） | 不建第二套余额表；项目筛选优先读取 `erp_fin_payment_item_project` 并回填历史采购付款项目，未归属历史单独列示 |

---

## 4. 全系统过账与反冲矩阵

### 4.1 过账点（生效 ↔ 作废/反审核对称）

| 所属线 | 单据与动作 | ① 数量账 | ② 成本账 | ③ 往来账（AR/AP） | ④ 资金账 |
|---|---|---|---|---|---|
| **收入** | **月度计量审定**（`20`） | 按消耗行 −B/−A 批次 *(100)* | —（B 料已在入库记成本） | AR +（四类净审定扣款后净额）<br/>质保金台账 + | — |
| **收入** | 月度计量作废（`40`） | 按原流水回补批次 *(101)* | — | AR 作废（仅未收款时）<br/>质保金台账 − | — |
| **收入** | 消耗台账管理员更正 *(104)* | ±B / ±A 批次差额 | — | — | — |
| **收入** | 质保金竣工结算调整 / 释放审批 | — | — | 释放生成 `RETAINAGE` 应收 + | — |
| **收入** | **甲方收款过账**（`CASH`） | — | — | AR −（按分配明细核销） | 资金 + |
| **收入** | 甲方非现金抵扣（代付/承兑/抵料） | — | — | AR −（核销，可选挂预收） | — |
| **成本** | **采购入库 B 审核**（`20`） | +B 批次 / +含税成本 *(70)* | +`MATERIAL`（批次成本 `totalPrice`） | AP +（采购入库应付 `totalPrice`） | — |
| **成本** | 采购入库 B 反审核（`10`） | −原 B 批次 *(71)* | 反冲 `MATERIAL`（保留审计成对分录） | AP −（仅未付款时允许） | — |
| **成本** | **采购退货 B 审核**（`20`） | −原 B 批次 *(80)* | −`MATERIAL`（**按原批次成本**）<br/>±`OTHER`（`PURCHASE_RETURN_DIFF` 退货价差） | AP −（退货单 `totalPrice` 负应付） | — |
| **成本** | 采购退货 B 反审核（`10`） | +回补原 B 批次 *(81)* | 对称反冲退货原分录及价差分录 | AP +（仅未冲抵/未退款时） | — |
| **成本** | 甲供入库 A / 甲供退回 A 审核/反审核 | ±A 批次（成本恒 0） *(90/91/110/111)* | — | — | — |
| **成本** | **机械月结确认**（`10`） | — | ±`MACHINE`（**按明细行 `item.id` 逐条写**） | AP +（机械月结应付） | — |
| **成本** | 机械月结作废（`40`） | — | 反冲 `MACHINE` | AP −（仅未付款时）并释放台班 | — |
| **成本** | **工资单确认**（`10`） *(已有)* | — | +`LABOR`（按明细 `workAmount`） | AP +（工资单应付） | — |
| **成本** | 工资单作废（`30`） *(已有)* | — | 反冲 `LABOR` | AP −（仅未付款时）并释放记工 | — |
| **成本** | **报销单审批**（`10`/`20`） *(已有+增强)* | — | 按分类写 `MACHINE`/`MATERIAL`/`EXPENSE`（非随工资单；含油修冲突校验） | AP +（非随工资、非全冲借支时） | — |
| **成本** | 报销单作废（`30`） *(已有)* | — | 反冲对应成本 | AP −（仅未付款/未入工资时） | — |
| **成本** | **统一付款过账 / 失败标记** | — | 仅 `TAX`/`OTHER` 无源单行写/反冲（失败重发走 `reactivateCost`）；有源单行**不写成本** | 回写采购入/退（正负轧差）、机械、工资、报销已付 ±；写/清 `erp_fin_payment_item_project` | 资金 −（成功明细净实付 `>0`） |
| **通用** | 账户内部转账生效 / 作废 | — | — | — | 账户间 ±（不计收支） |
| **通用** | 其他收支生效 / 作废 | — | 仅 `OUT` + `projectId != null` + 勾选入成本时 ±6 类之一 | 若 `IN` 且绑定 `PURCHASE_RETURN` 回写 `refund_price` ±；`REWORK_CLAIM` 更新返工赔款追偿 | 资金 ± |

### 4.2 「只作证据、一律不过账」单据清单

以下单据/状态仅承载业务过程与证据链，**不写任何账本**，从而彻底切断非必要联动：
- 采购订单（`erp_purchase_order`）：仅做采购承诺与入库限额校验；
- 每日签到 / 记工单（`erp_work_log`）：仅记录工人出勤工时与当日工价，由工资单确认统一入账；
- 机械台班记录（`erp_machine_shift`）：仅记录外租机械按天出勤与当日单价，由机械月结确认统一入账；
- 签证变更单（`erp_eng_change_order`）：支持正增补与负核减、带 `erp_fin_attachment` 签认附件，引入月度计量审定后才转应收；
- 返工单（`erp_eng_rework`）：带签认附件；甲方责任单引入计量审定后转应收；乙方自责/供应商责任单结构化挂责任方并联动扣款/赔款闭环、进毛利表备忘，**不写成本**（避免与人工/材料/机械双记）；
- 草稿态所有单据（计量草稿/申报、入库未审核、结算草稿、付款草稿）。

---

## 5. 现存代码缺口与历史残留清单（基于 V1–V32 源码核验）

| 序号 | 现状问题与源码证据 | 影响 | 归属修复阶段 |
|---|---|---|---|
| 1 | `V31/V32` 将 `31002 合同清单` 改为只读；`ErpBoqItemServiceImpl:285` 与 `ErpStockLedgerServiceImpl:484,563` 等 9 处硬编码只认 `MATERIAL` 且强求 `stock_unit` 非空（而 `WORK` 的 `stock_unit` 为 `NULL`） | 缺少 `MATERIAL` 维护页；A/B 料引用 `WORK` 会在 ledger 过账失败 | 阶段一（V34 + 9 处穿透改造） |
| 2 | `ErpPurchaseReturnServiceImpl:236-260` 扣减原入库批次成本，`erp_project_cost` 唯一键缺 `project_id`/`posting_version`，`ErpProjectCostMapper:33-106` 硬编码 `direction=1` 且 `reactivateBySourceItem` 误删 `direction=-1` | 退货成本与库存估值易漂移；重审与退货反冲会撞键或误删分录 | 阶段一（V33 + Spike 2/4） |
| 3 | `V30` 下线客户菜单但 `ErpMeasurementServiceImpl.validateContract`（L1040）仍校验 `CUSTOMER`、`ErpOwnerSuppliedInServiceImpl`（L193）/`ErpOwnerReturnServiceImpl`（L195）仍校验 `customerId` | 与 `V30`「甲方 = 项目主体」冲突 | 阶段一 |
| 4 | `erp_fin_payment_item`（`ErpFinPaymentServiceImpl:488`）拒绝 `amount<=0` 且缺跨项目分摊子表；退货现金退款无入口；`erp_finance_payment` 缺历史项目归属回填 | 退货无法负向抵扣或收现金；跨项目工资/报销与历史实付无法精准统计 | 阶段一（V33 + Spike 3） |
| 5 | `ExpenseCategoryEnum` 缺机械油料/维修分类；`erp_fin_other_entry` 缺入成本开关与退赔绑定字段；缺少项目成本台账前端页与项目毛利报表 | 机械油修无归口、项目盈亏无总表 | 阶段一（V33–V34） |
| 6 | `erp_machine` / `erp_machine_shift` / `erp_machine_settlement` 尚未建表，`ContractTypeEnum` 缺 `LEASE` 枚举与校验 | 机械租赁（外租/自有）无法管理与入账 | 阶段二（V35–V36） |
| 7 | `erp_fin_measurement_item.boq_item_id` 为 `NOT NULL` 且 `ErpFinMeasurementItemMapper`/`ErpMeasurementServiceImpl` 默认按 BOQ 项累计；无正负变更、返工结构化、定额库 | 无法支持拆除/正负签证/返工、定额计价与防跨单重复导入 | 阶段三（V37–V38） |

---

## 6. 7 目录菜单重组总表

> 重组原则：保留 ERP 根 `597` 及顶级首页 `736 ERP 首页`（`home`）；其余业务菜单收敛为 7 个一级目录。所有菜单调整通过迁移脚本安全执行：**先将存量页面 `parent_id` 改挂到目标目录，再停用/隐藏废弃目录，绝不破坏既有按钮权限码与路由引用。**

### 6.1 目标态 7 目录树（含实施阶段）

| 一级目录（ID / path / sort） | 页面名称 | 菜单 ID | path | component | 来源与变动说明 | 阶段 |
|---|---|---|---|---|---|---|
| **项目管理** (`31000` / `project` / `10`) | 项目台账 | `31001` | `list` | `erp/construction/project/index` | 保持不变 | 已有 |
| | 合同清单 | `31002` | `boq` | `erp/construction/finance/boq/index` | 保持只读（`V32`），专注 `WORK` | 已有 |
| **工程管理** (`31500` / `engineering` / `20`) | 月度计量 | `31041` | `measurement` | `erp/construction/finance/measurement/index` | 阶段一从 `31040` 移入；阶段三升级 4 类+双价+负变更 | 阶段一移入<br/>阶段三升级 |
| | 签证变更 | `31601` | `change-order` | `erp/construction/engineering/change-order/index` | 新建（支持正增/负核减 + 附件） | 阶段三 |
| | 返工管理 | `31602` | `rework` | `erp/construction/engineering/rework/index` | 新建（结构化责任方 + 扣款/赔款闭环） | 阶段三 |
| | 定额参考库 | `31603` | `quota` | `erp/construction/engineering/quota/index` | 新建（`(code, spec)` 唯一） | 阶段三 |
| **采购管理** (`636` / `purchase` / `30`) | 采购订单 | `700` | `order` | `erp/purchase/order/index` | 保持（默认选 `MATERIAL`，显式勾选展开合同主材 `WORK`） | 已有+阶段一 |
| | 采购入库 | `707` | `in` | `erp/purchase/in/index` | 保持（审核写 B 成本与应付） | 已有+阶段一 |
| | 采购退货 | `714` | `return` | `erp/purchase/return/index` | 保持（按原批次冲 `MATERIAL` + 价差进 `OTHER`） | 已有+阶段一 |
| | 供应商信息 | `637` | `supplier` | `erp/purchase/supplier/index` | 保持（含材料商与机械租赁商） | 已有 |
| **库存管理** (`617` / `stock` / `40`) | 材料清单 | `31501` | `material-list` | `erp/stock/material-list/index` | 新建（专注 `MATERIAL` 增删改查） | 阶段一 |
| | 项目库存 | `31401` | `project-stock` | `erp/stock/project-stock/index` | 从 `31400` 移入 | 阶段一移入 |
| | 库存批次 | `31402` | `stock-batch` | `erp/stock/batch/index` | 从 `31400` 移入 | 阶段一移入 |
| | 甲供入库 | `31403` | `owner-supplied-in` | `erp/stock/owner-supplied-in/index` | 从 `31400` 移入；放开选合同清单 `WORK` | 阶段一移入 |
| | 消耗台账 | `31404` | `consumption` | `erp/stock/consumption/index` | 从 `31400` 移入 | 阶段一移入 |
| | 甲供退回 | `31405` | `owner-return` | `erp/stock/owner-return/index` | 从 `31400` 移入 | 阶段一移入 |
| | 仓库信息 | `618` | `warehouse` | `erp/stock/warehouse/index` | 保持不变 | 已有 |
| **机械租赁** (`31550` / `machine` / `50`) | 机械目录 | `31551` | `catalog` | `erp/construction/machine/catalog/index` | 新建（区分 `LEASED` / `OWNED` 及含油/含修标记） | 阶段二 |
| | 台班记录 | `31552` | `shift` | `erp/construction/machine/shift/index` | 新建（仅外租按天，单机超 1 天服务端强制确认） | 阶段二 |
| | 机械月结 | `31553` | `settlement` | `erp/construction/machine/settlement/index` | 新建（按明细过账入成本+应付，允许同月多单） | 阶段二 |
| **劳务管理** (`31010` / `labor` / `60`) | 工人档案 | `31011` | `worker` | `erp/construction/labor/worker/index` | 保持不变 | 已有 |
| | 班组管理 | `31012` | `team` | `erp/construction/labor/team/index` | 保持不变 | 已有 |
| | 工种与工价 | `31013` | `work-type` | `erp/construction/labor/work-type/index` | 保持不变 | 已有 |
| | 记工日（每日签到） | `31014` | `work-log` | `erp/construction/labor/work-log/index` | 保持不变 | 已有 |
| | 工单详情 | `31018` | `work-log-detail` | `erp/construction/labor/work-log-detail/index` | 保持不变 | 已有 |
| | 工人车船杂费 | `31017` | `worker-travel` | `erp/construction/labor/worker-travel/index` | 保持不变 | 已有 |
| | *(隐藏)* 借支台账 | `31016` | `loan` | `erp/construction/labor/loan/index` | 保持 `visible=false` | 已有 |
| **财务管理** (`31020` / `finance` / `70`) | 应付台账 | `31502` | `payable` | `erp/construction/finance/payable/index` | 新建（聚合全部未付源单，含退货） | 阶段一 |
| | 付款管理 | `31022` | `payment` | `erp/construction/finance/payment/index` | 原隐藏 `付款单` 启用并更名，统一付款入口 | 阶段一 |
| | 报销单 | `31021` | `reimburse` | `erp/construction/finance/reimburse/index` | 保持（油修映射 `MACHINE` + 防双计校验） | 已有+阶段一 |
| | 工资单 | `31015` | `payroll` | `erp/construction/labor/payroll/index` | 保持（一步付款 + 自动分摊到项目） | 已有 |
| | 应收台账 | `31042` | `receivable` | `erp/construction/finance/receivable/index` | 从 `31040` 移入 | 阶段一移入 |
| | 收款单 | `31043` | `receipt` | `erp/construction/finance/owner-receipt/index` | 保持不变 | 已有 |
| | 质保金 | `31044` | `retention` | `erp/construction/finance/retention/index` | 从 `31040` 移入 | 阶段一移入 |
| | 付款计划 | `31045` | `payment-plan` | `erp/construction/finance/payment-plan/index` | 从 `31040` 移入 | 阶段一移入 |
| | 甲方对账 | `31046` | `reconciliation` | `erp/construction/finance/reconciliation/index` | 从 `31040` 移入 | 阶段一移入 |
| | 应收账龄 | `31047` | `receivable-aging` | `erp/construction/finance/receivable-aging/index` | 从 `31040` 移入 | 阶段一移入 |
| | 账户管理 | `680` | `account` | `erp/finance/account/index` | 保持不变 | 已有 |
| | 收支明细总账 | `31023` | `fund-ledger` | `erp/construction/finance/fund-ledger/index` | 保持（入成本开关 + 退货/赔款现金入账） | 已有+阶段一 |
| | 项目成本台账 | `31503` | `project-cost` | `erp/construction/finance/project-cost/index` | 新建前端页（复用后端 `/erp/project-cost/page`） | 阶段一 |
| | 项目毛利报表 | `31504` | `project-profit` | `erp/construction/report/project-profit/index` | 新建（6 类成本 + 期末在库估值 + 含期末库存参考毛利 + 返工备忘） | 阶段一 |
| | 项目人工成本 | `31031` | `project-labor-cost` | `erp/construction/report/project-labor-cost/index` | 从 `31030` 移入（保留既有查询页面） | 阶段一移入 |
| | *(隐藏)* 成本科目 | `31024` | `cost-code` | `erp/construction/finance/cost-code/index` | 保持 `visible=false` | 已有 |
| | *(停用/隐藏)* 历史采购付款 | `721` | `purchase-payment` | `erp/finance/payment/index` | `visible=false`，关闭写权限并回填历史项目归属 | 阶段一 |

### 6.2 退役与停用清单（V34 执行）

- 空目录 `31040 甲方结算`、`31400 项目材料`、`31030 报表`：在其全部子页面改挂至 `31500`/`617`/`31020` 后，置 `status = 1, visible = false`（不物理删表行，保留审计），并删除该 3 个空目录的 `system_role_menu` 授权。
- 目录 `617` 从「仓库管理」更名回「库存管理」。
- 菜单 `721 采购付款` 置 `visible = false`，保留历史只读查询（在 `ErpFinancePaymentController` 关闭写入口）。

---

## 7. 全局资源分配与跨账对账恒等式

### 7.1 三阶段编号与迁移号分配表（与现有 V1–V32 零冲突）

> 现存基线截至 `V32`：最大 `system_menu.id = 31425`，最大 `system_dict_type.id = 746`，最大 `system_dict_data.id = 3354`。`system_role_menu` 插入统一采用 `V24/V25` 的 `COALESCE(MAX(id), 0) + ROW_NUMBER()` 判重写入，不硬编码主键值。

| 阶段 | Flyway 迁移 | 新增菜单 ID 段 | 字典类型 ID | 字典数据 ID | 错误码段（`1-031-xxx-000`） | 单据号前缀（`ErpNoRedisDAO`） |
|---|---|---|---|---|---|---|
| **阶段一** | `V33__erp_cost_and_unified_payment.sql`<br/>`V34__erp_menu_reorg_and_stage1_menus.sql` | `31500–31549` | `747–749` | `3360–3399` | `1-031-060-027+`（付款/分摊）<br/>`1-031-070-012+`（成本扩展）<br/>`1-031-080-011+`（其他收支/退款）<br/>`1-031-090-024+`（材料清单/A料）<br/>`1-031-098-000`（统一应付/毛利报表） | 无新增 |
| **阶段二** | `V35__erp_machine_lease.sql`<br/>`V36__erp_machine_lease_menus.sql` | `31550–31599` | `750–754` *(含 751 权属)* | `3400–3449` | `1-031-100-000`（机械目录）<br/>`1-031-101-000`（台班记录）<br/>`1-031-102-000`（机械月结） | `JX`、`TB`、`JXJS` |
| **阶段三** | `V37__erp_engineering_measurement_upgrade.sql`<br/>`V38__erp_engineering_menus.sql` | `31600–31649` | `755–760` | `3450–3499` | `1-031-091-033+`（计量增量）<br/>`1-031-110-000`（签证变更）<br/>`1-031-111-000`（返工管理）<br/>`1-031-112-000`（定额参考库） | `BG`、`FG`、`DE` |
| **后续归档** | `V39__erp_product_sale_archive.sql` *(原 D-026 预留 V33 顺延)* | — | — | — | — | — |

### 7.2 四账跨期对账恒等式

1. **数量账内部恒等（沿用 V28/V29）**：
   - `SUM(erp_stock_batch_item.remain_count) == erp_stock.count`（按 `(boq_item_id, warehouse_id, owner_type)`）。
   - `SUM(B 有效批次 remain_count × unit_cost_tax_incl) == 期末在库 B 料估值`（A 料恒 0）。
2. **材料成本与退货价差恒等（方案 B）**：
   - `项目 MATERIAL 净成本（erp_project_cost） == Σ(已审核采购入库批次成本) − Σ(已审核采购退货按原批次成本冲减) + Σ(MATERIAL 其他支出/报销)`。
   - `退货价差（OTHER: PURCHASE_RETURN_DIFF） == Σ(退货按原批次成本 − 退货单应付减少额 ret.totalPrice)`，确保两账估值变动严丝合缝。
3. **机械成本恒等（阶段二）**：
   - `项目 MACHINE 净成本 == Σ(已确认机械月结明细按项目净额) + Σ(指定该机械及公共未指定机械的已审批油料/维修成本)`。
4. **往来核销与分摊恒等**：
   - 任意应付源单 `已付/已退金额 == Σ(erp_fin_payment POSTED/FAILED 下对应明细 status=10 的 abs(amount) 合计) + Σ(其他收入现金退赔有效核销额)`（历史 `erp_finance_payment` 已审核数据另行叠加）。
   - 任意已过账付款明细 `amount == Σ(erp_fin_payment_item_project.amount)`（含明细归属项目的精确/按比例固化值）。
   - 任意应收单 `已收金额 == Σ(erp_fin_receipt_allocation 正常分配 amount)`。
5. **资金账恒等**：
   - `期末余额 == 期初余额 + 本期净收入 − 本期净支出 + 转账净额（恒 0） == Σ(各账户当前余额)`。
6. **项目经营毛利关系**：
   - `投入口径毛利 = 累计审定产值 − 项目 6 类总成本`
   - `含期末库存参考毛利 = 投入口径毛利 + 期末在库 B 料估值` *(口径注：仅在“一项目一现场仓且余料无减值/不跨项目”前提下作经营参考，非会计最终净利润)*

---

## 8. 分阶段落地路线图与开工前技术 Spike

### 8.1 阶段一开工前必做 4 项技术 Spike
为避免开发阶段在现有代码硬伤上反复返工，进入阶段一正式实现前须依次完成以下 4 个最小验证与打底改造：
1. **Spike 1（A/B `WORK` 穿透）**：改造 `ErpBoqItemServiceImpl` / `ErpStockLedgerServiceImpl` / 订单入退及消耗共 9 处校验点 + `resolveEffectiveStockUnit`，跑通 `A-WORK` 与 `B-WORK` 入库→退货→消耗→更正测试。
2. **Spike 2（退货按批次成本冲减与价差）**：实测 `ErpPurchaseReturnServiceImpl` 提取 `80` 流水批次成本之和并落双分录（`MATERIAL` + `PURCHASE_RETURN_DIFF -> OTHER`）。
3. **Spike 3（付款负明细 + 项目分摊 + 退货现金退款）**：修改 `ErpFinPaymentServiceImpl:488`、建 `erp_fin_payment_item_project`、验证同单入/退轧差、跨项目工资分摊及 `erp_fin_other_entry` 现金退赔核销 `refund_price`。
4. **Spike 4（成本版本化双路径）**：修改 `ErpProjectCostMapper` 4 处查询与 `insertReversalEntries`，同时实测「入库反审核→改价重审→再反审核→再重审」与「`TAX`/`OTHER` 付款失败 `reactivateCost` 重发」。

### 8.2 分阶段实施顺序
1. **阶段一（先闭环财务与现有 5 域，前置必做）**：完成上述 4 项 Spike、材料清单、V30 客户校验清理、项目成本台账、项目毛利报表、历史采购付款项目归属回填与 7 目录菜单重组（`V33–V34`）。
2. **阶段二（机械租赁域，依赖阶段一）**：新增机械目录（外租/自有/含油含修）、外租按天台班记录（单机超 1 天服务端硬校验）、按供应商月结（按明细逐条入 `MACHINE` 成本）并复用阶段一统一付款与分摊（`V35–V36`）。
3. **阶段三（工程收入线增强，依赖阶段一，可与阶段二并行）**：升级月度计量（`boq_item_id` 可空全量审计、四分类汇总 CHECK 约束、`approved_unit_price` 语义锁定、全局来源防重），新增正负变更签证 `BG`、结构化返工管理 `FG` 与 `(code, spec)` 定额参考库 `DE`（`V37–V38`）。
4. **后续清理与扩展**：三阶段稳定后执行 `V39` 归档旧 `erp_product*` / `erp_sale*` 表与旧 `uk_erp_stock_01`；按实际使用需求决定是否增补「项目间 B 料调拨单」与「完工项目剩料处置/退仓单」。
