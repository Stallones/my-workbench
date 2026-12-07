# 阶段一细化设计：账务收口、统一付款、材料成本与毛利看板

> 日期：2026-11-21
> 状态：**评审修订稿（v1.1，已修复架构与代码评审硬伤，待确认后开工；尚未写代码、未建迁移）**
> 上游总纲：[ERP 业务与财务联动总体架构设计](./erp-domain-architecture-design.md)
> 目标迁移：`V33__erp_cost_and_unified_payment.sql`、`V34__erp_menu_reorg_and_stage1_menus.sql`
> 资源占用：菜单 `31500–31549`；字典类型 `747–749`、字典数据 `3360–3399`

---

## 1. 阶段目标与范围边界

### 1.1 本阶段解决的问题
在不新增机械/工程业务域的前提下，先把现有已成型的「项目管理、劳务管理、采购管理、库存管理、财务管理」打通为**账实相符、单核付款、成本闭环、菜单清爽**的完整体系，并在开工前完成 4 项代码对齐 Spike：
1. **A/B 料范围对齐 + 材料清单维护 + V30 客户残留清理**：甲供 A 料与合同主材（B 料可选开启）允许引用合同清单 `WORK` 叶子项，并穿透改齐**全部 9 处**库存/采购/消耗/BOQ 服务校验与 `stock_unit` 派生逻辑（见 §2.1）；库存下补回独立的 `MATERIAL` 材料清单维护页；清理计量/甲供入退中过时的客户强校验。
2. **材料成本 B 口径与成本版本化闭环**：`erp_project_cost` 唯一键纳入 `project_id` 与 `posting_version`，修正 `ErpProjectCostMapper` 查重与反冲查询，清晰区分「付款失败重试（`reactivateCost`）」与「单据反审核重审（新 `posting_version`）」双路径；采购退货严格按**原批次成本**冲减 `MATERIAL` 成本（与库存 ledger 同源），退货单金额与原批次成本的差额单列 `PURCHASE_RETURN_DIFF` 记入 `OTHER`；计量消耗不写成本账。
3. **报销油修映射 + 其他支出入成本开关 & 供应商现金退款**：支持机械油料/维修类报销自动映射为 `MACHINE` 成本；收支总账「其他支出」支持可选计入指定项目的 6 类有效成本之一，同时「其他收入」支持绑定 `PURCHASE_RETURN` 登记供应商现金退款回写 `refund_price`。
4. **统一应付台账 + 统一付款引擎与跨项目分摊**：聚合采购、工资、报销应付；放行 `erp_fin_payment_item` 中 `PURCHASE_RETURN` 负向抵扣明细并允许与入库同单轧差，新增 **`erp_fin_payment_item_project`** 精确/按比例固化记录跨项目付款分摊，旧 `erp_finance_payment` 退为只读归档并回填历史项目归属，资金总账与毛利报表实付列按项目精准汇总。
5. **项目成本台账 & 项目毛利报表**：补齐前端项目成本台账页，交付项目毛利报表（采用 **6 类有效成本**，将「扣余料参考毛利」更名为**「含期末库存参考毛利」**并明示“一项目一现场仓”与余料折损边界，标示分摊与未归属历史付款兜底行）。
6. **7 目录菜单重组**：将原有分散目录整理为目标态 7 大目录框架（阶段二机械、阶段三工程页在对应阶段插入）。

### 1.2 不在本阶段范围
- 机械目录、台班记录、机械月结（属[阶段二](./erp-stage2-machine-lease-design.md)）；
- 签证变更、返工管理、定额参考库、月度计量 4 类工作项与双计价改造（属[阶段三](./erp-stage3-engineering-measurement-design.md)）；
- 跨项目材料调拨单、项目完工剩料集中报废/退库单（列为阶段三后增补边界；当前阶段强制“一项目一现场仓”隔离）；
- 分包业务与借支业务（业务口径决定不做分包、不做借支，新界面/新流程均不开放，非技术限制）；
- 旧 `erp_product*` / `erp_sale*` 归档清理（顺延至三阶段后 `V39`）。

---

## 2. 模块一：A/B 料范围对齐、材料清单与 V30 客户校验清理

### 2.1 A/B 料选择范围与校验规则拆分（9 处源码联动点全覆盖）

> **代码现状硬伤**：目前不仅 `ErpBoqItemServiceImpl.java:274-304` 强制校验 `BoqItemTypeEnum.isMaterial(item.getItemType())` 及 `stockUnit` 非空且等于 `unit`，而且 **`V26` 中的 `WORK` 项 `stock_unit` 为 `NULL`**；同时 `ErpStockLedgerServiceImpl.java:484, :563` 及各出入库/订单/消耗服务全部硬编码依赖旧校验与 `boqItem.getStockUnit()`。只改 `ErpBoqItemService` 一个方法会在库存过账时被 `STOCK_LEDGER_BOQ_ITEM_INVALID` 或 `STOCK_LEDGER_UNIT_MISMATCH` 拦死。

**统一改造策略**：
1. **不批量篡改历史 `WORK` 行 `stock_unit`**：在 `ErpBoqItemService` 新增纯函数单位解析器 **`resolveEffectiveStockUnit(ErpBoqItemDO item)`**：
   - `MATERIAL`：`item.getStockUnit()`（创建/更新时强制非空且等于 `unit`）；
   - `WORK`（启用、叶子项）：`StrUtil.blankToDefault(item.getStockUnit(), item.getUnit())`（要求 `item.getUnit()` 非空）。
2. **拆分业务校验入口**（按单据业务语义严格校验）：

| 场景 | 服务校验方法 | 允许的 `item_type` | 单位派生规则 | 合同归属规则 |
|---|---|---|---|---|
| **月度计量行** | `validateBoqItemMeasurable` *(已有)* | 仅 `WORK`（启用、叶子项） | `boqItem.getUnit()` | 同项目、同业主/补充合同 |
| **甲供入库 / 退回（A 料）** | `validateStockItemForOwnerA(id, projectId)` *(新增)* | `WORK`（启用、**叶子项**、`unit` 非空）**或** `MATERIAL`（启用、`stockUnit` 非空） | `resolveEffectiveStockUnit` | 同 `projectId` 即可（合同可选） |
| **乙供采购 / 退货（B 料）** | `validateStockItemForPurchaseB(id, projectId, contractId)` *(改造原 `validateStockItem`)* | `MATERIAL`（启用、`stockUnit` 非空）**或** `WORK`（启用、叶子项、`unit` 非空，兼容合同主材转乙购） | `resolveEffectiveStockUnit` | 同 `projectId`；`contractId=0` 项目级通用，否则须等于单据 `contractId` |
| **计量消耗与更正** | `validateStockConsumptionItem(id, projectId, ownerType)` *(新增)* | `ownerType='A'` 走 `validateStockItemForOwnerA`；`ownerType='B'` 走 `validateStockItemForPurchaseB`（项目级放宽） | `resolveEffectiveStockUnit` | 同 `projectId` |

3. **必须同步修改的全部 9 处后端调用点清单（开发必查）**：

| # | 源码位置 | 现状问题 | 改造动作 |
|---|---|---|---|
| 1 | `ErpBoqItemServiceImpl.java:274-304` | `validateStockItem`/`validateStockItemForProject` 仅认 `MATERIAL` 且强求 `stockUnit` 非空 | 拆分为上述 3 个方法 + `resolveEffectiveStockUnit`；`validateParent(L382)` 与 `validateStockItemImmutable(L452)` 增加保护：**已发生库存引用的 `WORK` 项禁止删除、禁改类型/编码/单位/项目/合同、且禁止在其下挂子项（防叶子退化）** |
| 2 | `ErpStockLedgerServiceImpl.java:484-490` | `validateCorrectionCmd` 调旧 `validateStockItemForProject` 且直接读 `boqItem.getStockUnit()` | 改调 `validateStockConsumptionItem(cmd.getBoqItemId(), cmd.getProjectId(), cmd.getOwnerType())`，期待单位取 `resolveEffectiveStockUnit(boqItem)` |
| 3 | `ErpStockLedgerServiceImpl.java:563-570` | `validatePostCmd` 调旧 `validateStockItemForProject`/`validateStockItem` 且读 `getStockUnit()` | 按 `isProjectConsumptionSource` 与 `cmd.getOwnerType()` 分流：`A` 调 `validateStockItemForOwnerA`、`B` 调 `validateStockItemForPurchaseB`、消耗调 `validateStockConsumptionItem`，单位均取 `resolveEffectiveStockUnit(boqItem)` |
| 4 | `ErpOwnerSuppliedInServiceImpl.java:210-218` | 调 `validateStockItemForProject` 且 `item.setUnit(boqItem.getStockUnit())` | 改调 `validateStockItemForOwnerA` + `resolveEffectiveStockUnit(boqItem)` |
| 5 | `ErpOwnerReturnServiceImpl.java:212-224` | 调 `validateStockItemForProject` 且 `item.setUnit(boqItem.getStockUnit())` | 改调 `validateStockItemForOwnerA` + `resolveEffectiveStockUnit(boqItem)` |
| 6 | `ErpPurchaseOrderServiceImpl.java:183-189` | 调旧 `validateStockItem` 且 `item.setUnit(boqItem.getStockUnit())` | 改调 `validateStockItemForPurchaseB` + `resolveEffectiveStockUnit(boqItem)` |
| 7 | `ErpPurchaseInServiceImpl.java:369-375` | 调旧 `validateStockItem` 且 `item.setUnit(boqItem.getStockUnit())` | 改调 `validateStockItemForPurchaseB` + `resolveEffectiveStockUnit(boqItem)` |
| 8 | `ErpPurchaseReturnServiceImpl.java:332` | 调旧 `validateStockItem` | 改调 `validateStockItemForPurchaseB` |
| 9 | `ErpMeasurementServiceImpl.java:787-798` | `buildConsumptionRows` 调 `validateStockItemForProject` 且 `.unit(boqItem.getStockUnit())` | 改调 `validateStockConsumptionItem(boqItemId, projectId, row.getOwnerType())` + `.unit(resolveEffectiveStockUnit(boqItem))` |

4. **选品防误用与报表防双读（针对评审 #9）**：
   - 新增查询接口 `GET /erp/boq-item/stock-selectable-list`（入参 `projectId`、`contractId` 可选、`ownerType`、`includeWork` 默认值：A 料默认 `true`，B 料默认 `false` 需前端显式勾选「含合同主材(WORK)」才展开 `WORK` 叶子项），权限支持 `erp:purchase-order:query` / `erp:owner-supplied:query` / `erp:measurement:query` 任一即可。
   - **报表与口径隔离**：工程产值汇总**只读 `erp_fin_measurement_item`**，材料库存与估值**只读 `erp_stock`/`erp_stock_batch_item`**，B 料成本**只读 `erp_project_cost`**；严禁任何报表直接用 `boq_item_id` 将“工作项产值”和“库存估值”混加或互抵。

### 2.2 新增「材料清单」维护入口（解决 V32 合同清单只读断档）

- **菜单挂接**：挂在 `617 库存管理` 第一位（菜单 ID `31501`，path `material-list`，组件 `erp/stock/material-list/index`）。
- **数据落表**：仍写入 `erp_boq_item`，服务端创建/更新时强制固定 `item_type = 'MATERIAL'`、`parent_id = 0`、`contract_id = 0`（可选指定合同，默认项目级 `0`）、`stock_unit = unit`、`quantity = 0`、`unit_price = 0`。
- **与 `31002 合同清单` 权限隔离**：
  - `31002 合同清单` 保持 `V32` 只读（只有 `erp:boq:query`），专注展示业主合同 `WORK` 清单；
  - `31501 材料清单` 使用独立权限串 `erp:material-item:query/create/update/delete`，后端新增 `/erp/material-item/page|get|create|update|delete` 接口，Controller 层强制只查询与写入 `item_type = 'MATERIAL'` 的记录，防止绕过只读合同清单去篡改 `WORK` 项。

### 2.3 V30 客户强校验残留清理

对齐 `V30`「甲方 = 项目主体」口径，取消非财务单据对 `erp_customer` 的强制依赖：
1. `ErpMeasurementServiceImpl.validateContract`（原 L1040）：移除 `&& ContractPartyTypeEnum.CUSTOMER.getPartyType().equals(contract.getPartyType())` 校验，仅要求合同存在、`projectId` 一致、`status = EFFECTIVE`、`contractType IN (OWNER, SUPPLEMENT)`。
2. `ErpOwnerSuppliedInServiceImpl.validateHeader`（原 L193）与 `ErpOwnerReturnServiceImpl.validateHeader`（原 L195）：`customerId` 改为**可选**（`customerId != null` 且 `> 0` 时才校验存在性，前端默认不强制展示客户下拉，保留字段兼容历史数据）。

---

## 3. 模块二：材料成本 B 口径与 `erp_project_cost` 升级（V33）

### 3.1 `erp_project_cost` DDL 升级

现状唯一索引 `(source_type, source_id, source_item_id, cost_code_id) WHERE direction = 1 AND deleted = 0` 存在三个硬伤：① 不支持来源单据反审核后再审核；② 不支持原业务本身就是减少成本的负向分录（如采购退货 `direction = -1, reversal_of = NULL`）；③ 同一张跨项目单据若按 `sourceItemId=0` 写入不同项目或按不同维度拆分时会缺 `project_id` 维度。

**V33 DDL 变更**：
```sql
ALTER TABLE erp_project_cost
  ADD COLUMN IF NOT EXISTS posting_version int4 NOT NULL DEFAULT 0;

DROP INDEX IF EXISTS uk_erp_project_cost_source;

-- 原业务分录唯一（含正向增加与负向退货/冲减，纳入 project_id 与 posting_version 防重）
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_project_cost_origin
  ON erp_project_cost (source_type, source_id, source_item_id, cost_code_id, project_id, posting_version)
  WHERE reversal_of IS NULL AND deleted = 0;

-- 每条原分录最多被反向冲销一次
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_project_cost_reversal
  ON erp_project_cost (reversal_of)
  WHERE reversal_of IS NOT NULL AND deleted = 0;
```

### 3.2 `ErpProjectCostService` 与 `ErpProjectCostMapper` 升级（双路径闭环）

> **源码硬伤修复**：现有 `ErpProjectCostMapper.java:33-106` 全量查询均硬编码 `direction = 1` 且未带 `posting_version`，而 `reactivateBySourceItem` 删 `direction = -1`。若不同步重写 Mapper，升级后会出现 **重审命中旧版 / 漏冲退货负分录 / 误删退货原分录** 三重灾难！

1. **必须修改的 `ErpProjectCostMapper.java` 与 `ErpProjectCostServiceImpl` 全部方法**：
   - `selectOriginByKey(sourceType, sourceId, sourceItemId, costCodeId, projectId, postingVersion)`（改造原 L33 `selectBySource`）：查询 `reversal_of IS NULL AND deleted = 0` 且 6 键全匹配（**移除 `direction = 1` 与旧 `notInSql` 排除已反冲条件**，避免重审错命中旧版本或漏查负向原分录）。
   - `selectListUnreversedBySource(sourceType, sourceId, postingVersion)`（改造原 L60，保留无 `postingVersion` 重载供无版本单据调用）：将 `.eq(direction, 1)` 改为 **`.isNull(ErpProjectCostDO::getReversalOf)`**，这样负向原分录（`direction=-1, reversal_of=NULL`）同样能被正确查出并反冲！
   - `selectListUnreversedBySourceItem(sourceType, sourceId, sourceItemId)`（改造原 L78）：同样将 `.eq(direction, 1)` 改为 **`.isNull(ErpProjectCostDO::getReversalOf)`**。
   - `reactivateBySourceItem(sourceType, sourceId, sourceItemId)`（改造原 L100）：将 `.eq(direction, -1)` 改为 **`.isNotNull(ErpProjectCostDO::getReversalOf)`**（仅逻辑删除反向冲销分录，绝对不能误删负向原分录！）。
   - `insertReversalEntries`（改造 `ErpProjectCostServiceImpl.java:101-122`）：插入反向分录时改为 **`.direction(-original.getDirection())`**、`.postingVersion(original.getPostingVersion())`、`.reversalOf(original.getId())`。

2. **成本操作双路径状态迁移表（严格隔离“重试”与“重审”）**：

| 场景路径 | 触发动作 | 操作与数据库形态 | `posting_version` | 审计效果 |
|---|---|---|---|---|
| **路径 A：付款失败重试**<br/>*(仅无源单 `TAX`/`OTHER` 付款行)* | `markPaymentItemFailed` → `postPayment` 重发 | 先写 `reversal_of=orig.id` 反冲 → 重发时调用 `reactivateCost` **逻辑删除反向分录** → `addCost(v=0)` 幂等命中原分录 | 恒定 `0` | 失败重发复用原 `origin` id，不产生冗余版本 |
| **路径 B：业务单据反审核后重审**<br/>*(采购入库/退货)* | `APPROVE(v1)` → `PROCESS` 反审核 → 改单 → `APPROVE(v2)` | 审核写 `origin(v1)` → 反审核调用 `reverseCost(..., v1)` 插入 `reversal(v1)` **并永久保留** → 重审以 `postingVersion=v2` 写入全新 `origin(v2)` | 随每次审核递增 (`1 -> 2 -> 3...`) | 保留完整审→反审→改价重审审计链，净额严格等于最新生效版 |

3. **对外服务接口清单**：

| 方法 | 语义 | 参数与校验 |
|---|---|---|
| `addCost(reqVO)` *(扩展)* | 写入正向原分录 | 新增可选 `postingVersion`（默认 `0`）；`amount > 0`；按 6 键查 `selectOriginByKey` 幂等返回；插入 `direction=1, reversal_of=NULL` |
| `addOffsetCost(reqVO)` *(新增)* | 写入原业务负向成本分录（如退货、负调整） | 新增可选 `postingVersion`（默认 `0`）；入参 `amount > 0`（正数传入，落库取 `-abs(amount)`）；按 6 键查幂等返回；插入 `direction=-1, reversal_of=NULL` |
| `reverseCost(sourceType, sourceId)` / `reverseCost(..., postingVersion)` | 反冲未被 `reversal_of` 指向的原分录 | 对每条匹配分录对称取 `-original.direction` 与 `-original.amount`，保留 `postingVersion` |
| `reactivateCost(sourceType, sourceId, sourceItemId)` | 仅限付款失败重发清理反向分录 | 按 `reversal_of IS NOT NULL` 逻辑删除反向分录 |

### 3.3 采购入库 / 退货成本过账点（方案 B — 批次成本同源对齐）

1. **采购入库（`ErpPurchaseInServiceImpl.updatePurchaseInStatus`）**：
   - **前置校准**：确认 `project_id` 非空（校验属于当前项目现场仓）。
   - **审核（`PROCESS → APPROVE`）**：生成 B 批次（批次总成本 == `in.totalPrice`）后、同一 `@Transactional` 事务内，当 `in.totalPrice > 0` 时调用 `projectCostService.addCost(...)`（`costType = MATERIAL`, `sourceType = "PURCHASE_IN"`, `sourceId = in.id`, `sourceItemId = 0L`, `postingVersion = nextVersion`, `amount = in.totalPrice`）。
   - **反审核（`APPROVE → PROCESS`）**：已有校验 `paymentPrice == 0` 且批次未消耗未退货；反冲库存后同一事务调用 `projectCostService.reverseCost("PURCHASE_IN", in.getId(), postingVersion)`。
2. **采购退货（`ErpPurchaseReturnServiceImpl.updatePurchaseReturnStatus` — 修复退货与批次成本失配硬伤）**：
   - **背景**：库存侧 `ErpPurchaseReturnServiceImpl.java:236-269` 扣减的是**原采购入库批次 `batchItem.unitCostTaxIncl`**（`80` 流水金额之和 `batchCostTotal`）；若存在退货议价、整单折扣摊销或含税尾差，退货单 `ret.totalPrice` 可能与 `batchCostTotal` 不相等。
   - **审核（`PROCESS → APPROVE`）**：
     1. 执行 `stockLedgerService.post` 写入 `80` 流水，从产生的 `80` 出库流水汇总本次实际扣减原批次的库存成本总额 `batchCostTotal = SUM(abs(record.totalPrice))`。
     2. **按原批次成本冲减 `MATERIAL` 成本**（保证 `项目 MATERIAL 成本` 与 `库存 B 料估值减少额` **100% 严格相等**）：若 `batchCostTotal > 0`，调用 `addOffsetCost(..., costType = MATERIAL, sourceType = "PURCHASE_RETURN", sourceId = ret.id, sourceItemId = 0L, postingVersion = nextVersion, amount = batchCostTotal)`。
     3. **单独归集退货价差到 `OTHER`（如 `priceDiff != 0`）**：令 `priceDiff = ret.totalPrice - batchCostTotal`（正数=供应商按更高价退给我方即抵减总成本多退了；负数=折价退货亏损）。若 `priceDiff > 0`，调 `addOffsetCost(..., costType = OTHER, sourceType = "PURCHASE_RETURN_DIFF", amount = priceDiff)`；若 `priceDiff < 0`，调 `addCost(..., costType = OTHER, sourceType = "PURCHASE_RETURN_DIFF", amount = priceDiff.abs())`。从而实现 **`MATERIAL 净变化 ≡ 库存估值净变化` 且 `项目总成本净变化 ≡ 供应商应付净变化 (-ret.totalPrice)`**。
   - **反审核（`APPROVE → PROCESS`）**：校验 `refundPrice == 0` 后，回补库存并同步调用 `reverseCost("PURCHASE_RETURN", ret.id, postingVersion)` 与 `reverseCost("PURCHASE_RETURN_DIFF", ret.id, postingVersion)`。
3. **甲供与消耗红线**：
   - `ErpOwnerSuppliedInServiceImpl`、`ErpOwnerReturnServiceImpl`、`ErpMeasurementServiceImpl`（审定/作废/104 更正）**严禁**调用 `ErpProjectCostService`。

---

## 4. 模块三：报销油修映射与「其他收支」成本/退款开关（V33）

### 4.1 报销费用分类扩展与成本自动映射

- **枚举与字典扩展**（`ExpenseCategoryEnum` + `V33` 字典 `erp_expense_category`）：
  - `3360`：`MACHINE_FUEL`（「机械油料」）
  - `3361`：`MACHINE_REPAIR`（「机械维修」）
- **自动成本类型映射**（`ErpFinReimburseServiceImpl.approveReimburse`）：

| `expenseCategory` | 写入 `erp_project_cost.cost_type` | 说明 |
|---|---|---|
| `MACHINE_FUEL` / `MACHINE_REPAIR` | `MACHINE` | 自有/外租设备油料与维修归机械成本（阶段二增加与机械 `fuel_included`/`repair_included` 防双计校验） |
| `MATERIAL_MISC` | `MATERIAL` | 现场零星五金耗材报销归材料成本 |
| `WORKER_TRAVEL` / `TRAVEL` / `MEAL` / `HOTEL` / `MISC` | `EXPENSE` | 常规费用成本 |

- **随工资发放的工人报销**：按现状仍由 `ErpPayrollServiceImpl` 统一在工资确认时发钱（保证 `ErpPayrollServiceImpl` 只把 `workAmount` 写入 `LABOR` 成本，不把 `reimburseAmount` 当成本；`payWithSalary=true` 的报销已在审批时写 `EXPENSE` 成本）。

### 4.2 其他收入/支出（`erp_fin_other_entry`）入成本开关 & 退赔核销

1. **支持“入成本”**：银行扣手续费、零星工地赔付等直接走「收支明细总账 → 其他支出」且可选计入某项目 6 类成本。
2. **支持“供应商退货现金退款 / 返工赔款入账”**：当退货不抵扣后续应付、供应商直接微信/公户退回现金时，**统一付款（净付 > 0）无法直接记收款**，此时在「其他收入 (`direction='IN'`)」选择绑定关联单据即可完成现金入账与应付退货核销闭环。

- **V33 DDL 扩展**：
```sql
ALTER TABLE erp_fin_other_entry
  ADD COLUMN IF NOT EXISTS include_in_cost bool NOT NULL DEFAULT false,
  ADD COLUMN IF NOT EXISTS cost_type varchar(32) NULL,
  ADD COLUMN IF NOT EXISTS biz_type varchar(32) NULL,
  ADD COLUMN IF NOT EXISTS biz_id int8 NULL;
CREATE INDEX IF NOT EXISTS idx_erp_fin_other_entry_biz
  ON erp_fin_other_entry (biz_type, biz_id) WHERE deleted = 0 AND biz_id IS NOT NULL;
```
- **业务规则（`ErpFundOtherEntryServiceImpl`）**：
  1. **入成本支出（`direction = 'OUT'` 且 `includeInCost = true`）**：必须指定 `projectId != null`，`costType` 必填且限 **6 类有效成本**（`LABOR`/`MATERIAL`/`MACHINE`/`EXPENSE`/`TAX`/`OTHER`，禁用 `SUBCONTRACT`/`REWORK`）；生效调用 `addCost`（`sourceType="OTHER_ENTRY"`, `sourceId=entry.id`, `postingVersion=0`），作废调用 `reverseCost("OTHER_ENTRY", entry.id)`。
  2. **退货现金退款（`direction = 'IN'` 且 `bizType = 'PURCHASE_RETURN'`）**：必选 `bizId`（已审核采购退货单），生效时锁 `erp_purchase_return FOR UPDATE` 校验 `refund_price + entry.amount <= total_price` 并递增回写 `refund_price`（若退货有待退余额，同步减少统一应付页的待抵扣负应付）；作废时校验并扣减 `refund_price`。
  3. **阶段三返工供应商现金赔款（`direction = 'IN'` 且 `bizType = 'REWORK_CLAIM'`）**：预留关联 `erp_eng_rework(SUPPLIER)`，更新其已追偿金额。

---

## 5. 模块四：统一应付台账、跨项目分摊与统一付款引擎（V33）

### 5.1 表结构、跨项目分摊表与枚举扩展

1. **`erp_fin_payment_item` 增加字段（V33）**：
```sql
ALTER TABLE erp_fin_payment_item
  ADD COLUMN IF NOT EXISTS project_id int8 NULL,
  ADD COLUMN IF NOT EXISTS biz_no varchar(64) NULL;
CREATE INDEX IF NOT EXISTS idx_erp_fin_payment_item_project
  ON erp_fin_payment_item (project_id);
```
   - 保持现有唯一键 `uk_erp_fin_payment_item ON erp_fin_payment_item (payment_id, biz_type, biz_id) WHERE deleted = 0` 不变（单条源单仍是 1 条付款明细，方便与银行回单与源单 `paid_amount` 对账）。

2. **新增跨项目付款分摊表 `erp_fin_payment_item_project`（V33，修复硬伤 #3/#6）**：
   > 解决工资单（全公司/跨项目）、报销单（主头跨项目明细）、跨项目机械月结在单头/单条明细无法拆分进“项目实付现金流”的硬伤。
```sql
CREATE SEQUENCE IF NOT EXISTS erp_fin_payment_item_project_seq START 1;
CREATE TABLE IF NOT EXISTS erp_fin_payment_item_project (
  id int8 NOT NULL,
  payment_id int8 NOT NULL,
  payment_item_id int8 NOT NULL,
  project_id int8 NOT NULL,
  amount numeric(24,6) NOT NULL,
  allocation_basis varchar(16) NOT NULL, -- EXACT 精确归属 / PROPORTIONAL 按源单明细净额占比固化
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE erp_fin_payment_item_project ADD CONSTRAINT pk_erp_fin_payment_item_project PRIMARY KEY (id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_fin_payment_item_project
  ON erp_fin_payment_item_project (payment_item_id, project_id) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_fin_payment_item_project_pid
  ON erp_fin_payment_item_project (project_id) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_fin_payment_item_project_pay
  ON erp_fin_payment_item_project (payment_id) WHERE deleted = 0;
```
   - **写入规则**：付款过账时，由 `ErpFinPaymentServiceImpl` 按明细 `biz_type` 写入分摊行（满足 `SUM(alloc.amount) == item.amount`）：
     - `PURCHASE_IN` / `PURCHASE_RETURN`（单单归属单项目）或单项目工资/报销/机械/无源单支出 → 写 1 条 **`EXACT`**；
     - 跨项目工资单 `PAYROLL` / 跨项目报销 `REIMBURSE` / 跨项目机械 `MACHINE_SETTLEMENT` → 按源单有效明细项目净额占比拆分并**固化**写入多条 **`PROPORTIONAL`**（尾差落最大占比项目）；
     - 若付款明细标记失败 `markPaymentItemFailed`，逻辑删除或失效对应 `payment_item_id` 的分摊行（重发成功后重建）。

3. **枚举与字典扩展**：
   - `PaymentTypeEnum` 与 `erp_payment_type`（`713`）：新增 `PURCHASE`（`3362` 采购付款）、`MACHINE`（`3363` 机械付款）；前端新建付款单仅展示 `PURCHASE / MACHINE / SALARY / REIMBURSE / TAX / OTHER`（隐藏 `SUBCONTRACT / LOAN / PREPAY`）。
   - `PaymentItemBizTypeEnum` 与 `erp_payment_item_biz_type`（`719`）：新增 `PURCHASE_IN`（`3364` 采购入库）、`PURCHASE_RETURN`（`3365` 采购退货）、`MACHINE_SETTLEMENT`（`3366` 机械月结）；前端不展示 `SUBCONTRACT_SETTLEMENT / LOAN / PREPAY`。
   - **新字典（`747–749`）**：
     - `747` `erp_payable_source_type`：`3367` `PURCHASE_IN` 采购入库、`3368` `PURCHASE_RETURN` 采购退货、`3369` `PAYROLL` 工资单、`3370` `REIMBURSE` 报销单、`3371` `MACHINE_SETTLEMENT` 机械月结。
     - `748` `erp_payable_status`：`3372` `0` 未付、`3373` `10` 部分付款、`3374` `20` 已付清。
     - `749` `erp_cost_direction`：`3375` `1` 增加成本、`3376` `-1` 冲减/反冲。

### 5.2 统一应付台账（只读聚合视图 `ErpPayableQueryService`）

**不新建冗余应付物理表**，通过后端查询服务统一聚合全部已生效乙方应付单据（接口 `/erp/payable/page`、`/erp/payable/unpaid-list`、`/erp/payable/summary`）：

| `sourceType` | 来源表与生效条件 | 收款方 | 应付总额 | 已付/已退 | 未付余额（可付/可抵扣） | 应付基准日 |
|---|---|---|---|---|---|---|
| `PURCHASE_IN` | `erp_purchase_in` (`status = 20`) | `SUPPLIER` (`supplier_id`) | `+total_price` | `+payment_price` | `total_price - payment_price` | `arrival_date`（兜底 `in_time::date`） |
| `PURCHASE_RETURN` | `erp_purchase_return` (`status = 20`) | `SUPPLIER` (`supplier_id`) | `-total_price` | `-refund_price` | `-(total_price - refund_price)` | `return_time::date` |
| `PAYROLL` | `erp_payroll` (`status IN (10, 20)`) | `TEAM` / `WORKER` *(或按明细汇总)* | `+total_net_amount` | `+paid_amount` | `total_net_amount - paid_amount` | `period_ym` 月末日 |
| `REIMBURSE` | `erp_fin_reimburse` (`status IN (10, 20) AND pay_with_salary = false`) | 申请人（`WORKER`/`TEAM`/`EMPLOYEE`） | `+ (approved_amount - loan_offset_amount)` | `+paid_amount` | `应付 - paid_amount` | `reimburse_date` |
| `MACHINE_SETTLEMENT` *(阶段二接入)* | `erp_machine_settlement` (`status IN (10, 15, 20)`) | `SUPPLIER` (`supplier_id`) | `+payable_amount` | `+paid_amount` | `payable_amount - paid_amount` | `settle_date` |

> **关键对齐**：
> - `PAYROLL` 单据头目前有 `scope_type/scope_id`（`PROJECT`/`TEAM`/`ALL`），跨项目时列表项目显示「多项目/全公司」，按项目过滤应付台账时可通过 `erp_payroll_item` 精准命中，汇总该项目应付余额时按 `erp_payroll_item.net_amount` 占比估算分摊，并在界面/报表标注“跨项目工资按工日净额比例分摊”。
> - `REIMBURSE` 跨项目明细同样在毛利汇总中按明细金额占比估算未付归属并标注；实际付款过账后则固化保存在 `erp_fin_payment_item_project`。

### 5.3 统一付款引擎改造（`ErpFinPaymentServiceImpl`）

1. **双入口、单内核**：
   - **财务统一入口（`31022 付款管理`）**：从应付台账勾选取款（或新建付款单选定供应商/收款人后点「选择待付单据」），支持同一供应商多张 `PURCHASE_IN`（正金额）与 `PURCHASE_RETURN`（负金额）同单轧差付款；
   - **业务快捷入口（保留 D-025 效率）**：工资单、报销单、（阶段二机械月结）、以及采购入库页可加「立即付款」弹窗，直接调用 `POST /erp/payment/create-and-post` 一步完成创建+审批+过账。
2. **采购入库/退货过账与负明细放行规则（修复硬伤 #3）**：
   - **`ErpFinPaymentServiceImpl.buildPaymentItems`（原 L488）改造**：不再笼统拒绝 `amount <= 0`。改为按 `bizType` 分支校验：
     - 当 `bizType == PURCHASE_RETURN`：要求 **`amount < 0`** 且 `abs(amount) <= totalPrice - refundPrice`，仅允许归属于 `payment_type == PURCHASE` 的付款单；
     - 其余所有 `bizType`（`PURCHASE_IN` / `MACHINE_SETTLEMENT` / `PAYROLL` / `REIMBURSE` / `TAX` / `OTHER`）：继续强校验 **`amount > 0`** 且不超过源单未付余额。
   - **`PURCHASE` 付款单规则**：`payeeType` 必须为 `SUPPLIER`，`payeeId` 非空；所有明细只能是 `PURCHASE_IN` 或 `PURCHASE_RETURN`，且全部源单的 `supplierId` 必须等于单头 `payeeId`。
   - **单头净实付约束**：`totalAmount = SUM(items.amount) > 0`（若退货金额大于等于入库金额导致无资金流出，或供应商纯退现金，走「收支总账 → 其他收入」绑定 `PURCHASE_RETURN` 现金退款，不制造零元或负向付款流水）。
   - **并发锁序与回写**：过账锁付款单头后，按 `(bizType, bizId)` 升序加行锁（新增 `ErpPurchaseInMapper.selectByIdForUpdate` / `ErpPurchaseReturnMapper.selectByIdForUpdate`），复核 `status = APPROVE` 且不超可付/可退余额，累加写回 `erp_purchase_in.payment_price`（正加）与 `erp_purchase_return.refund_price`（加 `abs(amount)`）并写入 `erp_fin_payment_item_project`；失败标记对称减去与失效分摊。
   - **旧 `erp_finance_payment` 退场**：`ErpFinancePaymentController` 关闭 `create` / `create-and-approve` / `update` / `update-status` / `delete`（保留只读分页查看历史单据），菜单 `721` 置 `visible = false`。

### 5.4 资金总账升级与历史采购付款回填（`ErpFundLedgerServiceImpl`，修复 #12）

1. **新付款类型映射**：
   - `PURCHASE → PURCHASE_PAYMENT`（`采购付款`）、`MACHINE → MACHINE_PAYMENT`（`机械付款`）。
2. **历史 `erp_finance_payment(status=20)` 项目归属解析优先级**：
   - ① 通过 `erp_finance_payment_item`（`biz_type = PURCHASE_IN / PURCHASE_RETURN`）反查原单 `project_id`（若单张历史付款跨多项目入库，按明细 `payment_price` 拆算归属）；
   - ② 无明细关联或原单为空时，回退 `erp_project_doc` 手工归属表；
   - ③ 仍无 `project_id` 的历史单据在总账行保留 `projectId = NULL`，并在项目毛利报表汇总区单列**「未归属项目历史采购付款」**兜底核对（绝不静默遗漏也不伪装精确）。
3. **按项目筛选精准归属（新 `erp_fin_payment`）**：
   - **全账户无项目筛选**：按单头一行展示（保证银行流水一笔对一笔），Running Balance 按账户正常累计；
   - **传入 `projectId` 筛选时**：优先查单头 `project_id == req.projectId` 或从 `erp_fin_payment_item_project` 读取对应 `projectId` 的 `EXACT`/`PROPORTIONAL` 分摊金额作为本项目现金支出（对按比例分摊行前端展示「按比例分摊」标识，全账 Running Balance 依然维护 D-027 铁律）。

---

## 6. 模块五：项目成本台账 & 项目毛利与资金看板

### 6.1 项目成本台账前端页（`31503 项目成本台账`）

后端 `ErpProjectCostController.getProjectCostPage`（`GET /erp/project-cost/page`）与权限 `erp:project-cost:query` 已存在，补齐前端台账页 `views/erp/construction/finance/project-cost/index.vue`：
- 筛选：项目、成本类型（6 类有效成本：`LABOR`/`MATERIAL`/`MACHINE`/`EXPENSE`/`TAX`/`OTHER`，历史若含 `REWORK`/`SUBCONTRACT` 仍可回显）、方向（正向/反冲）、来源类型（含 `PURCHASE_IN`、`PURCHASE_RETURN`、`PURCHASE_RETURN_DIFF`、`MACHINE_SETTLEMENT`、`PAYROLL`、`REIMBURSE`、`OTHER_ENTRY`、`PAYMENT`）、业务日期区间；
- 列表展示：项目、成本类型、来源单据类型与编号、业务日期、方向、金额（负向/反冲红色标识）、备注、创建时间；底部合计有效净成本。

### 6.2 项目毛利与资金看板（`31504 项目毛利报表`）

新增后端 `ErpProjectProfitReportController`（`/erp/report/project-profit/page|get|export-excel`，权限 `erp:report:profit:query`）与 `ErpProjectProfitReportService`，按项目维度一行一汇总：

| 列分组 | 指标名 | 精确计算口径（Facts Source）与口径备注 |
|---|---|---|
| **基础** | 项目编号 / 名称 / 状态 | `erp_project` |
| **收入侧** | 业主合同额 | `SUM(erp_contract.contract_amount WHERE project_id = p.id AND contract_type IN ('OWNER','SUPPLEMENT') AND status = 10)` |
| | 累计审定产值 *(收入)* | `SUM(erp_fin_measurement.approved_amount WHERE project_id = p.id AND status = 20)` |
| | 累计扣款与质保金余额 | 累计计量扣款 + `SUM(erp_fin_retention.balance_amount WHERE project_id = p.id)` |
| **成本侧（6 类）** | 人工成本 (`LABOR`) | `SUM(amount)` from `erp_project_cost` (`cost_type = 'LABOR'`) |
| | 材料成本 (`MATERIAL`) | `SUM(amount)` from `erp_project_cost` (`cost_type = 'MATERIAL'`) *(即采购批次入库净减按原批次成本退货)* |
| | 机械成本 (`MACHINE`) | `SUM(amount)` from `erp_project_cost` (`cost_type = 'MACHINE'`) *(月结+油修报销)* |
| | 费用成本 (`EXPENSE`) | `SUM(amount)` from `erp_project_cost` (`cost_type = 'EXPENSE'`) |
| | 税金 (`TAX`) | `SUM(amount)` from `erp_project_cost` (`cost_type = 'TAX'`) |
| | 其他成本 (`OTHER`) | `SUM(amount)` from `erp_project_cost` (`cost_type = 'OTHER'`) *(含退货价差 `PURCHASE_RETURN_DIFF`)* |
| | **项目总成本** | 上述 **6 类有效成本** 合计 |
| **毛利侧** | **投入口径毛利** | `累计审定产值 − 项目总成本` |
| | **投入口径毛利率** | `投入口径毛利 / 累计审定产值`（产值为 0 显示 `0%` / `-`） |
| | **期末在库 B 料估值** | `SUM(bi.remain_count * bi.unit_cost_tax_incl)` (`erp_stock_batch b JOIN erp_stock_batch_item bi WHERE b.project_id = p.id AND b.owner_type = 'B' AND b.status = 20`)；*若项目状态已完工/结案且估值 > 0 弹出「存在未处置余料」黄色预警* |
| | **含期末库存参考毛利** | `投入口径毛利 + 期末在库 B 料估值` *(口径注：非最终会计净利润，假定一项目一现场仓且未扣减呆滞/损耗或余料折价)* |
| **备忘列** | 返工损失备忘额 *(非成本)* | 阶段三接入：`SELF`/`SUPPLIER` 确认返工单 `total_amount` 备忘（已关联追偿单独附列），不计入总成本以免重复 |
| **往来与资金** | 甲方应收余额 | `SUM(unreceived_amount)` (`erp_fin_receivable WHERE project_id = p.id AND status IN (0, 10)`) |
| | 乙方应付余额 | 统一应付视图按项目聚合净未付（标示跨项目工资/报销比例估算口径） |
| | 项目实收 / 实付 / 净现金流 | 来自资金总账 + `erp_fin_payment_item_project`（`PROPORTIONAL` 打估算标签）+ 历史采购付款回填；**页底附带全公司「未归属项目历史付款」汇总校验栏** |

---

## 7. 模块六：菜单重组规范（V34）与新增菜单分配

### 7.1 `V34__erp_menu_reorg_and_stage1_menus.sql` 执行顺序

必须严格按 **「先建新目录 → 再改挂现有页面 → 再加新页面/按钮 → 最后停用空目录」** 顺序编写，确保任意时刻不产生悬空 `parent_id` 或同目录 `path` 冲突：
1. 插入 `31500 工程管理`（`parent_id=597, path='engineering', sort=20`）。
2. 将 `31041 月度计量` 的 `parent_id` 从 `31040` 迁至 `31500`；将 `31042 应收台账`、`31044 质保金`、`31045 付款计划`、`31046 甲方对账`、`31047 应收账龄`、`31031 项目人工成本` 迁至 `31020 财务管理`；将 `31401–31405` 迁至 `617 库存管理`，并把 `617` 更名为「库存管理」。
3. 更新 `31022 付款单`：`name = '付款管理', visible = true, sort = 2`；更新 `721 采购付款`：`visible = false`。
4. 插入阶段一新页面与按钮（菜单 ID `31500–31517`，均属 `31500–31549` 分配区间）：

| 菜单 ID | 名称 | 类型 | `parent_id` | path | 权限码 / 组件 |
|---|---|---|---|---|---|
| `31500` | 工程管理 | 目录(1) | `597` | `engineering` | — |
| `31501` | 材料清单 | 页面(2) | `617` | `material-list` | `erp/stock/material-list/index` (`ErpStockMaterialList`) |
| `31510–31513` | 材料清单查询/新增/修改/删除 | 按钮(3) | `31501` | — | `erp:material-item:{query,create,update,delete}` |
| `31502` | 应付台账 | 页面(2) | `31020` | `payable` | `erp/construction/finance/payable/index` (`ErpConstructionFinancePayable`) |
| `31514` | 应付查询 | 按钮(3) | `31502` | — | `erp:payable:query` |
| `31503` | 项目成本台账 | 页面(2) | `31020` | `project-cost` | `erp/construction/finance/project-cost/index` (`ErpConstructionFinanceProjectCost`) |
| `31515` | 成本台账查询 | 按钮(3) | `31503` | — | `erp:project-cost:query` |
| `31504` | 项目毛利报表 | 页面(2) | `31020` | `project-profit` | `erp/construction/report/project-profit/index` (`ErpConstructionReportProjectProfit`) |
| `31516–31517` | 毛利报表查询 / 导出 | 按钮(3) | `31504` | — | `erp:report:profit:{query,export}` |

5. 停用空目录 `31040`、`31400`、`31030`（置 `status = 1, visible = false`，清理该 3 个目录的 `system_role_menu`），并为 `role 1` 与 `role 300` 幂等补齐 `31500–31517` 授权，结尾推进 `system_menu_seq` 与 `system_role_menu_seq`。

---

## 8. 接口清单与前后端文件改造计划

### 8.1 新增/改造后端 API 摘要

| 接口 | 方法 | 权限 | 说明 |
|---|---|---|---|
| `/erp/boq-item/stock-selectable-list` | GET | 登录/材料相关任一查询权 | 按 `ownerType=A/B` + `includeWork` 返回可选清单项 |
| `/erp/material-item/{page,get,create,update,delete}` | GET/POST/PUT/DELETE | `erp:material-item:*` | 专管 `item_type=MATERIAL` |
| `/erp/payable/{page,unpaid-list,summary}` | GET | `erp:payable:query` | 统一应付台账聚合查询 |
| `/erp/payment/create`、`create-and-post` | POST | `erp:payment:{create,post}` | 支持 `PURCHASE_IN`/`PURCHASE_RETURN`（负数明细）轧差与自动落 `erp_fin_payment_item_project` |
| `/erp/fund-other-entry/create` | POST | `erp:fund-other-entry:create` | 支持 `includeInCost` + `bizType='PURCHASE_RETURN'` 供应商现金退款 |
| `/erp/report/project-profit/{page,get,export-excel}` | GET | `erp:report:profit:{query,export}` | 项目毛利（6 类成本 + 含期末库存参考毛利 + 分摊与历史未归属） |

### 8.2 验收金用例（含 4 个必做 Spike 验证）

1. **Spike 1（`A-WORK` 与 `B-WORK` 穿透全链测试）**：合同 `WORK` 叶子项（原 `stock_unit=NULL`）分别执行：甲供 A 入库→退回→计量消耗→管理员更正；勾选合同主材下 B 料采购订单→入库→退货→计量消耗。校验 9 处调用点不报 `UNIT_MISMATCH` 或 `BOQ_ITEM_INVALID`，且该 `WORK` 项被禁止删除、改单位及下挂子项。
2. **Spike 2（退货按原批次成本与退货价差双分录）**：入库 10 个单价 100（成本 `1,000`），后按单价 90 协议退货 4 个（退货单应付减少 `360`，原批次估值减少 `400`）。校验：`erp_stock` 减 `400`、`MATERIAL` 成本减 `400`（`PURCHASE_RETURN`）、`OTHER` 增 `+40`（`PURCHASE_RETURN_DIFF`），总成本 `1000 - 400 + 40 = 640` 精确等于应付净额。
3. **Spike 3（付款负数明细 + 跨项目分摊 + 现金退赔）**：
   - 在应付台账选入库 `+10,000` + 退货 `-2,000` + B 项目入库 `+5,000` 合并生成 `13,000` 付款单并过账，校验 `erp_fin_payment_item_project` 分别写项目 A `+8,000`、项目 B `+5,000`（`EXACT`）；
   - 对全公司跨项目工资单一步付款，校验分摊子表按明细占比写入 `PROPORTIONAL`；
   - 对未抵扣退货单走其他收入 `PURCHASE_RETURN` 收现，校验退货 `refund_price` 增与资金加账。
4. **Spike 4（成本版本化双路径测试）**：
   - 路径 B：采购入库 10,000 审核(`v1`)→反审核(写`-10,000`)→改 12,000 重审(`v2`)→再反审核→改 11,000 再重审(`v3`)；再对含价差采购退货反审核→重审，确认无唯一键冲突且不误删原负分录；
   - 路径 A：`TAX`/`OTHER` 无源单付款失败标记→`reactivateCost`（按 `reversal_of IS NOT NULL`）→重新过账成功。
5. **毛利口径与余料预警测试**：月度计量审定消耗 B 料 `4,000` 后，毛利表显示 `MATERIAL=10,000`（不二次记成本）、期末在库 B 料估值=`6,000`、**「含期末库存参考毛利」**正常累加且标注口径说明；完工项目存在 B 料余料时弹出黄标预警。
6. **历史付款归属回填与 V30/7 目录验证**：验证历史 `erp_finance_payment` 按入库回填项目并单列未归属汇总；不选客户保存审定计量与甲供入退畅通；7 目录菜单授权无 `404` 与孤儿授权。
