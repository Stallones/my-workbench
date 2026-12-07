# ERP 甲供管理、库存管理与工程管理优化细化设计文档

> **状态**：**评审定稿（v1.0，仅设计文档，不改代码；已纳入仓库 `V39` / `V40–V41` 基线约束）**  
> **上游总纲**：[ERP 业务与财务联动总体架构设计](./erp-domain-architecture-design.md)  
> **前置基线**：  
> - `V33–V39`：三阶段（成本/统一付款/机械租赁/工程计量增强）及 P0–P2 修复（`V39`）；  
> - `V40–V41`：采购管理优化（公用供应商归位财务管理 + 公司级采购清单 `erp_purchase_catalog` + 采购订单主子表 + 入库票税跟踪，菜单 `31630–31635`、字典 `761–763` / `3470–3478`）；  
> - **本次编号保留**：Flyway 迁移严格从 **`V42` / `V43`** 起编，菜单 ID 使用 **`31640–31649`**，字典 ID 使用 **`764` / `3490–3499`**（经全库排查 0 碰撞）。

---

## 0. 设计目标与三大核心边界原则

### 0.1 解决的核心痛点
1. **进出边界不清**：目前「甲供入库」「甲供退回」挂在「库存管理」下，与乙方内部仓库结存/消耗混在一起；而「材料清单」目前只显示 `item_type = 'MATERIAL'`，既看不到合同清单主材，也不区分采购辅材与合同外甲供。
2. **库存操作繁琐**：采购和甲供仍可能被"先建材料清单再做业务单"打断；「项目库存」页搜不到名称/规格（还要输 `boqItemId` 数字）、无法下钻批次和流水；乙供零星辅材（`B` 料）难以每次领料打卡，常在"下次复购或完工盘点时才知道前批已用完"，导致 B 料结存长期虚高。
3. **工程计价偏重**：企业定额原本偏参考价 + 担心人材机调价维护繁重；签证变更和返工默认强选 `BOQ / QUOTA`，不符合现场"按工作内容与甲方协商定价 / 一口价"的习惯；「拆除」Tab 默认暴露 `BOQ / QUOTA` 切换增加了多余点击。

### 0.2 三大核心边界原则
1. **物理进出边界三分**：
   - **采购管理**（乙方自购花钱：计价 + 计量 → B 批次 + `MATERIAL` 成本 + 应付 + 票税）
   - **甲供管理**（甲方发料交接：只计量不计价 → A 数量 + 批次，0 成本、0 应付）
   - **库存管理**（乙方工地内部边界：仓库、项目结存总览、批次追踪、消耗台账、B 料辅材无痛核销）
2. **项目物料统一公式**：
   $$\text{项目材料清单} = \text{合同清单（WORK，甲供主材）} + \text{采购辅材（MATERIAL，采购订单自动落入）} + \text{合同外甲供（MATERIAL，甲供入库自动落入或手工补录）}$$
3. **工程计价三条口径**：
   - **合同清单内（装新主项，`BOQ`）**：合同内已有单价 → 只计数、锁合同单价算总价、累计不超合同清单量；
   - **合同清单外 & 旧件拆除（`QUOTA`）**：直接维护按合同挂接的**「定额清单」**，口径对齐合同清单、**纯手填单价（不做人材机调价公式、不做导入、不做附件）**，不占合同清单量；
   - **签证变更 & 返工（默认 `NEGOTIATED`）**：按实际工作内容与甲方**协商定价 / 一口价包干**，同时保留从合同清单/定额清单快捷带入的能力。

### 0.3 优化后跨域业务与四账联动总图

```
[外部流入：花钱] 采购订单 ─(自动沉淀 MATERIAL, material_source='PURCHASE')─┐
     └─▶ 采购入库 (B料成本 + 应付) ─(可选顺手核销旧B批: 130)─┐                │
                                                        ▼                ▼
[外部流入：不花钱] 甲供管理 (31640)                    ┌──────────────────────────────┐
     ├─ 甲供入库 ─(手填合同外料自动沉淀 'OWNER_EXTRA')─▶│ 材料清单 (项目物料总目录)     │
     └─ 甲供退回 ──────────────────────────────────────│ = CONTRACT + PURCHASE       │
                                                       │   + OWNER_EXTRA             │
[乙方内部库存边界] 库存管理 (617)                       └──────────────┬───────────────┘
     ├─ 项目库存 (主子表总览 + 批次 + 流水 + B料标记用完/实盘核销 130/131) ◄──┤
     └─ 消耗台账 (A/B料工程量计量消耗 100/104/101，均不重复写材料成本)         │
                                                                             │
[甲方收入线] 工程管理 (31500)                                                  │
     ├─ 合同清单 (BOQ) ───────────────────────┐                               │
     ├─ 定额清单 (QUOTA：挂项目+合同，手填价) ────┼──▶ 月度计量 (四分类汇总) ────┴─▶ 应收 + 质保金
     ├─ 签证变更 (默认 NEGOTIATED 协商定价) ─────┤
     └─ 返工管理 (默认 NEGOTIATED，仅 OWNER 进) ──┘
```

---

## 1. 第一部分：甲供管理独立与入库提速

### 1.1 独立一级菜单「甲供管理」（`V43`）
- 在 ERP 根菜单（`597`）下新增一级目录 `31640` **「甲供管理」**（`type = 1`, `path = 'owner-supply'`, `icon = 'ep:box'`, `sort = 35`）。
- 将现有页面 `31403`（甲供入库，`erp/stock/owner-supplied-in/index`）与 `31405`（甲供退回，`erp/stock/owner-return/index`）从「库存管理」（`617`）改挂至 `31640`（甲供管理），原有页面路由组件名（`ErpStockOwnerSuppliedIn` / `ErpStockOwnerReturn`）及下属按钮权限 `31414–31424` 全部保留不变。
- 前置校验：`597`、`617`、`31403`、`31405` 必须存在；新目录 `31640` 幂等授权给 `role 1` 与 `role 300`，推进 `system_menu_seq` 与 `system_role_menu_seq`，并校验无悬空 `parent_id`。

### 1.2 甲供入库体验优化（合同外甲供自动沉淀）
1. **选料口径**：甲供入库默认支持选本项目下的**合同清单 `WORK` 叶子项**（`CONTRACT`）以及已有 **`OWNER_EXTRA` 物料**；保持可不选历史 `customerId`（V30 去客户口径）。
2. **直接手填合同外甲供材料**（消除提前建料跳转）：
   - `ErpOwnerSuppliedInSaveReqVO.Item` 保留 `boqItemId`（选已有材料时传）同时新增可选手填字段：`materialName`、`spec`、`unit`、`category`（当 `boqItemId == null` 时，`materialName` 与 `unit` 必填，`spec` 归一化 `trim -> ""`，`category` 缺省 `'OTHER'`）。
   - `ErpOwnerSuppliedInServiceImpl.validateItems` 处理逻辑：
     - 若传入 `boqItemId`：走现有 `boqItemService.validateStockItemForOwnerA(boqItemId, projectId)`，校验通过后快照编码/名称/有效库存单位。
     - 若未传 `boqItemId`：按 `(projectId, materialName, spec, unit)` 查找本项目启用中的 `item_type = 'MATERIAL'` 项（`contract_id = 0`）：
       - 命中则直接复用该 `boq_item_id`；
       - 未命中则在事务内自动调用 `ErpBoqItemService` 创建一条项目级物料（`item_type = 'MATERIAL'`、`contract_id = 0`、`material_source = 'OWNER_EXTRA'`、`stock_unit = unit`、`quantity = 0`、`unit_price = 0`、`status = 0`，编码使用 `QD` 流水），并回填本次入库行的 `boq_item_id` / `item_code` / `item_name` / `unit`。
3. **账务红线**：甲供入库与甲供退回**永远只写 `A` 货主数量账与 `A` 批次**，`unitCostTaxIncl = 0`、`amountTaxIncl = 0`、**不写 `erp_project_cost`、不产生任何应付**。

---

## 2. 第二部分：库存管理重构（乙方工地内部边界）

### 2.1 材料清单升级为「项目物料总目录」

#### 2.1.1 数据模型扩展（`erp_boq_item`）
- 新增 `material_source varchar(16) NOT NULL DEFAULT 'CONTRACT'`：
  - `'CONTRACT'`：合同清单（`WORK` 项）
  - `'PURCHASE'`：采购辅材（由采购订单选用/手填自动沉淀的 `MATERIAL` 项）
  - `'OWNER_EXTRA'`：合同外甲供（由甲供入库手填沉淀或本页手工补录的 `MATERIAL` 项）
- 新增 `catalog_id int8 NULL`：可选追溯来源于哪个 `erp_purchase_catalog.id`（辅助标识，不作为项目级 `MATERIAL` 去重约束）。
- CHECK 约束：`chk_erp_boq_item_material_source CHECK (material_source IN ('CONTRACT', 'PURCHASE', 'OWNER_EXTRA'))`。
- **历史数据回填规则（不过滤 `deleted = 0`，避免表级 CHECK 冲突）**：
  1. `item_type = 'WORK'` → `material_source = 'CONTRACT'`；
  2. `item_type = 'MATERIAL'` 且在 `erp_purchase_order_items` 或 `erp_purchase_in_item` 中存在关联（或 `catalog_id IS NOT NULL`） → `material_source = 'PURCHASE'`；
  3. 其余 `item_type = 'MATERIAL'` → `material_source = 'OWNER_EXTRA'`。
- **同步联动**：采购订单优化代码（`ErpPurchaseOrderServiceImpl.findOrCreateProjectMaterial`）创建项目级 `MATERIAL` 时，传入并落库 `material_source = 'PURCHASE'`（及 `catalog_id`）。

#### 2.1.2 查询与写保护规则
- `ErpBoqItemController`（`/erp/material-item/*`）升级为「项目物料总目录」接口：
  - `getMaterialItemPage` **移除原来强制 `item_type = 'MATERIAL'` 的一刀切过滤**，改为根据筛选参数 `materialSource`（为空时返回全部 `CONTRACT` + `PURCHASE` + `OWNER_EXTRA`，也可传单值筛选）、`itemType`、`projectId`、`contractId`、`keyword`（编码/名称/规格模糊搜索）、`status` 分页返回，统一使用总目录视图；
  - 对 `WORK` 父分组行可按可选开关 `onlyLeaf`（或列表标识是否叶子）清晰呈现层级或物料项，避免混入无物理单位的章节点干扰（或仅展示叶子 + 材料）。
- **权限与修改边界**：
  - `CONTRACT`（合同清单）：在「材料清单」页**纯只读展示**，禁止通过 `/erp/material-item/*` 修改或删除（维护入口仍在项目管理 → 合同清单）；
  - `PURCHASE`（采购辅材）：在「材料清单」页**展示且仅允许停用/启用**（如已发生库存引用禁改编码/名称/规格/单位，且被采购/库存引用禁删）；
  - `OWNER_EXTRA`（合同外甲供）：支持通过「材料清单」页手工新增/编辑/启停（被库存或单据引用后锁不可变字段且禁删）。

### 2.2 项目库存升级为「主子表 ERP 台账」

#### 2.2.1 顶部搜索与统计栏
- **搜索表单**：
  - `projectId`（项目，ApiSelect，支持搜索）
  - `warehouseId`（现场仓，按项目联动）
  - `ownerType`（货主：`A` 甲供 / `B` 乙自购）
  - `materialSource`（物料来源：`CONTRACT` 合同清单 / `PURCHASE` 采购辅材 / `OWNER_EXTRA` 合同外甲供）
  - `keyword`（材料编码 / 名称 / 规格型号模糊匹配 — **彻底移除原数字 `boqItemId` 输入框**）
  - `onlyPositive`（仅看有结存：`boolean`，默认 `true` 勾选，取消可查看历史已清零物料）
- **顶部汇总指标卡**（随搜索条件实时计算，后端提供 `/erp/stock-ledger/stock-summary`）：
  1. **A 料在库品种数**（`count > 0 AND owner_type = 'A'`）
  2. **B 料在库品种数**（`count > 0 AND owner_type = 'B'`）
  3. **B 料期末结存估值（元）**（直接汇总有效剩余批次 `SUM(bi.remain_count * bi.unit_cost_tax_incl)`，与项目毛利表 `endingStockValuation` 口径 100% 同源一致）

#### 2.2.2 上方主表（维度：`项目 × 现场仓 × 物料 × 货主`）
主表响应 VO（`ErpProjectStockRespVO`）扩展返回：
- 基础列：`projectName`、`warehouseName`、`ownerType`、`materialSource`、`itemCode`、`itemName`、`spec`、`unit`
- 数量对账列（由流水/关联台账或后端聚合查询补齐）：
  - `contractQuantity`（**合同清单量**：仅 `materialSource = 'CONTRACT'` 时显示原合同清单数量，其余显示 `-`）
  - `totalInCount`（累计入库：采购入库 70 / 甲供入库 90 净额）
  - `totalReturnCount`（累计退货/退甲：采购退货 80 / 甲供退回 110 净额）
  - `totalConsumeCount`（累计消耗：计量消耗/更正 100/104 + 辅材核销 130 净额）
  - `count`（**当前账面结存**）
  - `valuationAmount`（**当前结存估值**：A 料固定显示 `-` / 0；B 料显示有效批次 `SUM(remain_count * unit_cost_tax_incl)`）
- **A 料一眼对账价值**：`合同清单量` vs `累计入库(到货)` vs `累计消耗` vs `当前结存`，可直接看出甲方是否超供/欠供、工地是否超耗或剩料待退甲。

#### 2.2.3 下方联动只读子表（点击主表任意一行实时加载）
- **Tab 1：批次结存（当前物料在库批次）**
  - 按 `(boqItemId, warehouseId, ownerType)` 查询未作废且按 FIFO 顺序排列的 `erp_stock_batch` + `erp_stock_batch_item`（默认看剩余量 > 0，可切看历史已清零批次）；
  - 展示列：`批次号(batchNo)`、`到场日(arrivalDate)`、`车号(truckNo)`、`来源单号(sourceNo)`、`入库数量(inCount)`、`当前剩余(remainCount)`、`含税单价(unitCostTaxIncl，A 料显示 -)`、`剩余估值(remainCount × unitCostTaxIncl，A 料显示 -)`。
- **Tab 2：进出库流水（当前物料完整出入库轨迹）**
  - 按 `(boqItemId, warehouseId, ownerType)` 倒序查询 `erp_stock_record`；
  - 展示列：`业务时间(bizTime)`、`业务类型(bizType)`、`来源单号(bizNo)`、`批次号(batchNo)`、`变动数量(count，正绿负红)`、`变动后结存(totalCount)`、`B 料成本额(amountTaxIncl，A 料显示 -)`、`版本(postingVersion)`。

### 2.3 乙供零星辅材（B 料）无痛核销机制

#### 2.3.1 业务与账务原则
- **严禁误用**：**严格仅限 `owner_type = 'B'`（乙供辅材）**。任何对 `owner_type = 'A'`（甲供主材）发起的辅材核销必须被后端强拦截（A 料只能通过「月度计量消耗」或「甲供退回」减少结存）。
- **只扣数量账、绝对不写成本账**：B 料成本已在采购入库时记入 `erp_project_cost (MATERIAL)`。辅材核销通过 `ErpStockLedgerService` 按 FIFO 扣减 `erp_stock_batch_item.remain_count` 与 `erp_stock.count`，写入不可变流水 `130`，同步自然减少"期末剩料参考估值"，**绝对不产生 `erp_project_cost` 分录**。

#### 2.3.2 数据结构与流水枚举扩展
1. **枚举扩展**：
   - `ErpStockSourceTypeEnum` 新增：`AUX_CONSUME("AUX_CONSUME", "乙供辅材核销")`
   - `ErpStockRecordBizTypeEnum` 新增：
     - `130 = AUX_CONSUME("乙供辅材核销")`
     - `131 = AUX_CONSUME_CANCEL("乙供辅材核销（作废）")`
   - `ErpNoRedisDAO` 新增单据前缀：`STOCK_AUX_CONSUME_NO_PREFIX = "FLHX"`（辅材核销）。
2. **新增单据表 `erp_stock_aux_consume` & 明细表 `erp_stock_aux_consume_item`（支持追溯与作废反冲）**：
   - 主表 `erp_stock_aux_consume`：
     - `id int8 PK`、`no varchar(64) NOT NULL`（`FLHX...`）
     - `project_id int8 NOT NULL`、`warehouse_id int8 NOT NULL`
     - `biz_date date NOT NULL`（核销日期）
     - `op_type varchar(24) NOT NULL`（`MARK_EMPTY` 标记用完清零 / `PHYSICAL_ADJUST` 实盘余量核销 / `RESTOCK_CLEAR` 补货顺手核销）
     - `source_purchase_in_id int8 NULL`（若为补货顺手核销，记录触发本次核销的采购入库单 ID）
     - `status int2 NOT NULL DEFAULT 20`（`20` 已生效 / `40` 已作废）
     - `posting_version int4 NOT NULL DEFAULT 1`
     - `remark varchar(500) NOT NULL DEFAULT ''`
     - 标准审计列
   - 明细表 `erp_stock_aux_consume_item`：
     - `id int8 PK`、`consume_id int8 NOT NULL`、`boq_item_id int8 NOT NULL`
     - `item_code varchar(64)`、`item_name varchar(255)`、`spec varchar(255)`、`unit varchar(32)`
     - `book_count numeric(24,6) NOT NULL`（核销前账面结存）
     - `actual_remain_count numeric(24,6) NOT NULL`（实盘后余量：`0 <= actual_remain_count < book_count`）
     - `consume_count numeric(24,6) NOT NULL`（本次核销扣减数 `= book_count - actual_remain_count > 0`）
     - 标准审计列

#### 2.3.3 两个零负担业务入口
1. **入口一：采购入库审核时顺手核销前批**
   - 后端新增预检接口 `GET /erp/purchase-in/previous-b-stock?id={purchaseInId}`：检查本次入库明细中，当前 `(projectId, warehouseId, ownerType='B')` 下 `erp_stock.count > 0` 的旧结存清单（返回 `boqItemId, itemCode, itemName, spec, unit, remainCount`）。
   - 前端操作：点击采购入库「审核」时，若存在 `remainCount > 0` 的物料，弹出轻提示确认框：「以下 B 料当前仓仍有旧结存，如前批已用完可勾选同步核销（默认不勾选，避免备货误清）」，勾选后把选中 `boqItemIds` 传给审核接口 `POST /erp/purchase-in/update-status`（或扩展入参体 `clearPreviousBoqItemIds`）。
   - **事务执行顺序（核心！）**：若 `clearPreviousBoqItemIds` 非空，必须在**同一事务**中**先执行旧结存 B 料核销（生成 `op_type='RESTOCK_CLEAR'` 核销单 → 走 FIFO 扣减旧批次并写 `130` 流水）**，然后再执行本次新批次入库（写 `70` 流水），防止新批次被当成旧料扣掉（严格按 FIFO 时间顺序先清旧后入新）；若旧批次核销全量失败则整单事务回滚。
   - **反审核协同**：若后续采购入库单因故反审核（v1 撤销）且无新消耗占用新批次，其随单触发的 `RESTOCK_CLEAR` 核销单默认保留独立状态（如需恢复可在核销记录作废，避免把反审核和盘点混在一起；或如用户手工需要回退由辅材核销作废接口单独撤销）。
2. **入口二：项目库存页批量「标记用完 / 实盘余量核销」**
   - 前端在「项目库存」主表增加复选框（禁用 `ownerType = 'A'` 或 `count <= 0` 的行）与两个操作：
     - **批量标记用完（一键清零）**：将所选 B 料实盘余量按 `0` 处理，确认后一次性核销；
     - **实盘余量核销**：弹窗展示每行当前账面结存，填「当前实际还剩多少」（默认 0），实时计算扣减差额，确认后提交 `POST /erp/stock-aux-consume/create`。
   - 同时在「项目库存」提供「辅材核销记录」弹窗/抽屉（或在流水/单独列表页查看 `erp_stock_aux_consume`），支持**作废核销单（`POST /erp/stock-aux-consume/void?id=`）**，调用 `ErpStockLedgerService.reverse` 写 `131` 流水，精确回补当时扣掉的原 B 批次 `remain_count` 与 `erp_stock.count`。

### 2.4 重组后的「库存管理」目录（5 个核心内部菜单）
`项目库存`（`31401` 主子表 + B 料核销）｜ `材料清单`（`31501` 三源总目录）｜ `消耗台账`（`31404` 计量消耗）｜ `库存批次`（`31402`）｜ `仓库管理`（`618`）

---

## 3. 第三部分：工程管理优化

### 3.1 定额清单改版（`erp_eng_quota`）——对齐合同清单、手填价、去重去繁

#### 3.1.1 核心定位变更
- 菜单 `31603` 由「定额参考库」更名为 **「定额清单」**（路由和组件名保持 `quota` / `ErpConstructionEngQuota`，确保路由平稳）。
- **明确不做**：**不做人材机拆分与公式调价、不做 Excel 导入、不做附件功能**。单价由工程/造价人员线下定好后在「定额清单」内直接手工维护。

#### 3.1.2 表结构与字段对齐合同清单（`V42`）
`erp_eng_quota` 在保留现有字段基础上，补齐与合同清单 `erp_boq_item` 一致的业务维度与累计计量统计列：

| 字段名 | 类型 | 约束 / 默认值 | 说明 |
|---|---|---|---|
| `project_id` | `int8` | `NOT NULL DEFAULT 0` | 项目编号（新录入必填；历史库数据默认 `0` 视作通用历史定额兼容） |
| `contract_id` | `int8` | `NOT NULL DEFAULT 0` | 业主合同/补充协议编号（新录入必填，历史默认 `0`） |
| `group_name` | `varchar(128)` | `NOT NULL DEFAULT ''` | 表内分组（如「一、拆除项目」「二、清单外安装」） |
| `category` | `varchar(128)` | `NOT NULL DEFAULT 'OTHER'` | 专业分类，**统一复用合同清单分类字典 `erp_boq_category`**（`LOW_PRESSURE`/`MID_PRESSURE`/`NON_METAL`/`ELECTRIC_INSTRUMENT`/`OTHER`/`EQUIPMENT`） |
| `quantity` | `numeric(24,6)` | `NOT NULL DEFAULT 0` | 暂估/参考工程量（`>= 0`，仅参考核算，不作为审定超量拦截上限） |
| `amount` | `numeric(24,6)` | `NOT NULL DEFAULT 0` | 金额（`= quantity × unit_price`） |
| `measured_quantity` | `numeric(24,6)` | `NOT NULL DEFAULT 0` | 累计已审定计量数量（由月度计量审定累计、作废回扣） |
| `measured_amount` | `numeric(24,6)` | `NOT NULL DEFAULT 0` | 累计已审定计量金额 |
| `sort` | `int4` | `NOT NULL DEFAULT 0` | 排序号 |

- **唯一索引调整**：
  - 删除原全局索引 `uk_erp_eng_quota_code_spec`；
  - 新建合同维度唯一索引 `uk_erp_eng_quota_contract_code_spec ON erp_eng_quota (contract_id, code, spec) WHERE deleted = 0`（不同项目/合同可以独立使用相同定额编码与规格；新增时编码留空仍由后端生成 `DE` 前缀流水号）。
  - 索引 `idx_erp_eng_quota_contract ON erp_eng_quota (project_id, contract_id, status) WHERE deleted = 0`。
- **删改与引用约束**：
  - 新建/修改定额时，要求 `projectId > 0`、`contractId > 0` 且为该项目的已生效 `OWNER` 或 `SUPPLEMENT` 合同（保留仅当编辑历史 `contract_id = 0` 旧记录时的向后兼容提示）；
  - 当 `erp_eng_quota` 已被任意未作废月度计量单、变更单或返工单引用，或 `measured_quantity > 0` 时，禁止删除（仅允许停用），且不可变更所属项目/合同；若已有 `measured_quantity > 0`，可开放修改提示或锁定编码/单位一致性。

### 3.2 签证变更与返工单：默认「协商定价（`NEGOTIATED`）」

#### 3.2.1 新增计价来源 `NEGOTIATED`
1. `MeasurementPricingSourceEnum` 枚举扩展为 3 项：
   - `BOQ`（`合同清单价`）
   - `QUOTA`（`定额价`）
   - `NEGOTIATED`（`协商定价`）
2. 字典 `erp_measurement_pricing_source`（`756`）补插字典项 `3496`：`value='NEGOTIATED'`、`label='协商定价'`。
3. 数据库 CHECK 约束规范化（`V42`）：为 `erp_eng_change_order_item`、`erp_eng_rework_item`、`erp_fin_measurement_item` 统一加（或重建）CHECK 约束：
   - `pricing_source IN ('BOQ', 'QUOTA', 'NEGOTIATED')`
   - 当 `pricing_source = 'NEGOTIATED'` 时允许 `boq_item_id IS NULL AND quota_id IS NULL`。

#### 3.2.2 签证变更 & 返工明细录入升级
- **默认直填工作内容 + 协商定价（一口价 / 按实计数）**：
  - 打开「新增明细」时，`pricingSource` **默认设为 `'NEGOTIATED'`**；
  - 默认展示简洁字段：`工作内容(itemName, 必填)`、`规格/说明(spec, 可选)`、`单位(unit, 默认 '项')`、`数量(quantity, 默认 1)`、`协商单价(unitPrice, 必填 >= 0)`、`金额(自动算)`、`备注(remark)`（签证变更保持 `+1 增项 / -1 减项` 方向选择）；
  - 如某条签证确实按一口价包干（如「零星抢修协调包干 5,000 元」），保持默认 `单位=项, 数量=1, 协商单价=5000`，10 秒录完。
- **保留辅助带入**：
  - 表格工具栏或行内保留两个快捷辅助按钮：**「从合同清单带入(`BOQ`)」** 与 **「从定额清单带入(`QUOTA`)」**，点选后按该清单/定额自动填充 `pricingSource`、关联 ID、编码、名称、规格、单位及默认单价（同时仍支持基于现场谈判修正最终协商单价）。
- **后端校验（`ErpEngChangeOrderServiceImpl` & `ErpEngReworkServiceImpl`）**：
  - 当 `pricingSource = 'NEGOTIATED'` 时：强制 `boqItemId = null`、`quotaId = null`，要求 `itemName` 非空、`unitPrice >= 0`、`quantity > 0`，`itemCode` 允许为空（存 `''`）；
  - 当 `pricingSource = 'QUOTA'` 时：若指定 `quotaId`，校验该定额存在、启用且归属于当前单据的项目/合同（兼容历史 `contractId=0` 定额），允许在单据上调整协商后的执行单价。

### 3.3 月度计量四分类计价口径收口

#### 3.3.1 四分类计价总表
| 业务分类 (`workCategory`) | 默认计价来源 | 选单来源与价格锁定规则 | 申报与审定规则 |
|---|---|---|---|
| **1. 装新（合同清单内）** | `BOQ`（合同清单价） | 选当前合同清单 `WORK` 叶子项；**强制锁定合同单价** | 申报只填数量；审定数量 `0 ≤ 审定 ≤ 申报` 且累计不超合同量；**`approvedUnitPrice` 锁定等于合同单价**；审定回写 `erp_boq_item.measured_*` |
| **2. 装新（清单外）** | `QUOTA`（定额价） | 选本项目+合同下的**「定额清单」**；默认带出定额手填单价 | **允许申报时微调单价**（如现场微调）；不占合同清单量；审定时支持核定数量与审定单价，回写 `erp_eng_quota.measured_*` |
| **3. 旧件拆除** | **默认锁定 `QUOTA`** | 直接从本项目+合同的**「定额清单」**挑选拆除定额项（前端去除默认 `BOQ/QUOTA` 必选开关，仅折叠保留极端需选 BOQ 情况） | 默认带出定额单价并**允许申报调整单价**；不占合同清单量；审定/作废同步累计/回扣 `erp_eng_quota.measured_*` |
| **4. 签证变更 & 返工计量** | 整单导入（主体为 `NEGOTIATED`，兼容 `BOQ`/`QUOTA`） | 从已确认变更单池 / 已确认甲方责任返工单池整单带入 | 负向变更单行 `申报 ≤ 审定 ≤ 0`；允许甲方审定核价（负向行审定绝对金额不得超过申报绝对金额）；`QUOTA` 来源行亦可统计入 `measured_*`（如有关联 `quota_id`） |

#### 3.3.2 `ErpMeasurementServiceImpl` 关键改造点
1. `buildManualItems`：
   - 对 `BOQ` 行（含 `NEW_INSTALL` 及极端折叠切换出的 `DEMOLITION + BOQ`）：单价强制取 `boqItem.getUnitPrice()`，忽略外部篡改；
   - 对 `QUOTA` 行：校验 `quota` 存在且启用，校验归属当前计量单 `(projectId, contractId)`（允许历史 `contractId == 0` 公共定额）；`unitPrice` 支持优先取 `item.getUnitPrice()`（非空且 `>= 0` 时），空则取 `quota.getUnitPrice()`。
2. `validateApproveItems`：
   - 对 `NEW_INSTALL + BOQ` 合同内清单行：**强制校验若传入 `approvedUnitPrice` 且与合同单价不一致时拒绝（或仅允许沿用合同单价 `item.unitPrice`）**，防止审定时绕过合同单价撑破合同总额；
   - 对 `QUOTA` / `NEGOTIATED` 行：允许甲方审定时独立核定 `approvedUnitPrice >= 0`（`null` 回退 `item.unitPrice`，`0` 为合法零价）；对 `declaredQuantity < 0` 的负向行额外校验 `|approvedAmount| <= |declaredAmount|`。
3. `approveMeasurement` & `voidMeasurement`：
   - 保持 `NEW_INSTALL + BOQ` 唯一回写/回扣 `erp_boq_item.measured_quantity / measured_amount`；
   - 新增对 `pricingSource == 'QUOTA' && item.getQuotaId() != null`（人工录入的清单外装新/拆除行）同步锁定并累加/回扣 `erp_eng_quota.measured_quantity / measured_amount`（按 `quota_id ASC` 加行锁，不设上限拦截，仅做统计累积；注意作废回扣时下限不低于 0）。
   - 修复 `buildChangeOrderMeasurementItem` / `buildReworkMeasurementItem` 顺带确保 `quotaCode` 完整回填（如关联了定额）。

---

## 4. 第四部分：数据库迁移规划（`V42` & `V43`）

### 4.1 `V42__erp_stock_and_engineering_optimization.sql`

| 序号 | 目标对象 | 变更内容 | 约束 / 索引 / 幂等策略 |
|---|---|---|---|
| 1 | `erp_boq_item` | 新增 `material_source varchar(16) NOT NULL DEFAULT 'CONTRACT'`、`catalog_id int8 NULL`；全表历史回填（**不含 `WHERE deleted = 0`**） | `ADD COLUMN IF NOT EXISTS`；`chk_erp_boq_item_material_source CHECK (material_source IN ('CONTRACT','PURCHASE','OWNER_EXTRA'))` |
| 2 | `erp_stock_aux_consume` & `_item` | 新建序列 `erp_stock_aux_consume_seq`、`erp_stock_aux_consume_item_seq` 与主子两张表 | 主键、唯一索引 `uk_erp_stock_aux_consume_no`、`idx_erp_stock_aux_consume_proj`、`chk_erp_stock_aux_consume_op`、`chk_erp_stock_aux_consume_status`、`chk_erp_stock_aux_consume_item_vals` (`book_count > 0 AND actual_remain_count >= 0 AND consume_count > 0 AND actual_remain_count + consume_count = book_count`) |
| 3 | `erp_eng_quota` | 新增 `project_id`、`contract_id`、`group_name`、`quantity`、`amount`、`measured_quantity`、`measured_amount`、`sort` | `DROP INDEX IF EXISTS uk_erp_eng_quota_code_spec`；新建 `uk_erp_eng_quota_contract_code_spec ON (contract_id, code, spec) WHERE deleted = 0`；非负 CHECK（`quantity >= 0 AND amount >= 0 AND measured_quantity >= 0 AND measured_amount >= 0`） |
| 4 | `erp_eng_change_order_item` / `erp_eng_rework_item` / `erp_fin_measurement_item` | 规范化 `pricing_source` 合法值约束；如发现 `erp_fin_measurement_item.item_name` 仍为 `varchar(255)` 一并扩至 `varchar(256)` 消除长度不匹配隐患 | `CHECK (pricing_source IN ('BOQ','QUOTA','NEGOTIATED'))`（先 `DROP CONSTRAINT IF EXISTS` 再 `ADD`） |
| 5 | `system_dict_type` & `system_dict_data` | 新增 `764` `erp_boq_material_source`（`3490` 合同清单 `CONTRACT`、`3491` 采购辅材 `PURCHASE`、`3492` 合同外甲供 `OWNER_EXTRA`）；`3493` `erp_stock_source_type` 增 `AUX_CONSUME`；`3494` `erp_stock_biz_type` 增 `130` 乙供辅材核销；`3495` `erp_stock_biz_type` 增 `131` 乙供辅材核销（作废）；`3496` `erp_measurement_pricing_source` 增 `NEGOTIATED` 协商定价 | 全部 `ON CONFLICT (id) DO NOTHING`，结尾校验 DO 块检查 `764` 与 `3490–3496` 并推进字典序列 |

### 4.2 `V43__erp_owner_supply_and_stock_menus.sql`

| 菜单 ID | 名称 | 类型 | `parent_id` | `path` / `component` / `component_name` | 权限标识 / 操作 |
|---|---|---|---|---|---|
| `31640` | **甲供管理** | 目录 (`1`) | `597` (ERP 根) | `owner-supply` / `NULL` / `NULL` (`sort=35`) | 新增目录 |
| `31403` | 甲供入库 | 页面 (`2`) | `617` → **`31640`** | 保持原 `owner-supplied-in` / `ErpStockOwnerSuppliedIn` | `UPDATE parent_id` 改挂 |
| `31405` | 甲供退回 | 页面 (`2`) | `617` → **`31640`** | 保持原 `owner-return` / `ErpStockOwnerReturn` | `UPDATE parent_id` 改挂 |
| `31603` | **定额清单** | 页面 (`2`) | `31500` | 原「定额参考库」更名 `定额清单`（保持 `ErpConstructionEngQuota`） | `UPDATE name` |
| `31641` | 乙供辅材核销 | 按钮 (`3`) | `31401` (项目库存) | `''` / `NULL` / `NULL` | `erp:stock:aux-consume` |
| `31642` | 辅材核销作废 | 按钮 (`3`) | `31401` (项目库存) | `''` / `NULL` / `NULL` | `erp:stock:aux-consume-void` |

- 授权 `role 1`（`super_admin`）与 `role 300`（`erp`）幂等写入 `31640–31642`（使用 `MAX(id) + ROW_NUMBER()` 判重插入），推进 `system_menu_seq` 与 `system_role_menu_seq`，并加完整性 & 无悬空 `parent_id` DO 块。

---

## 5. 第五部分：后端 API 契约与前端页面改造清单

### 5.1 后端接口契约（关键新增与变更）

| 模块 | 方法与路径 | 权限 | 关键逻辑 / 参数变更 |
|---|---|---|---|
| 甲供入库 | `POST /erp/owner-supplied-in/create`、`PUT /update` | `erp:owner-supplied:create/update` | 明细支持 `boqItemId` 为空并传 `materialName/spec/unit/category`，自动匹配或创建项目级 `MATERIAL (material_source='OWNER_EXTRA')` |
| 材料清单 | `GET /erp/material-item/page`、`POST /create`、`PUT /update`、`DELETE /delete`、`PUT /update-status` | `erp:material-item:*` | `page` 返回全源（`CONTRACT`/`PURCHASE`/`OWNER_EXTRA`），支持 `materialSource`、`keyword`；仅允许在 `OWNER_EXTRA` 上做增删改、`PURCHASE` 上做启停，`CONTRACT` 强制只读 |
| 项目库存 | `GET /erp/stock-ledger/stock-page`、`GET /stock-summary` | `erp:stock:query` | `stock-page` 补 `materialSource`、`keyword`、`onlyPositive`，返回 `contractQuantity`、`totalInCount`、`totalReturnCount`、`totalConsumeCount`、`valuationAmount`；`stock-summary` 返回 A/B 在库品种数与 B 料期末结存估值 |
| 采购入库前批提示 | `GET /erp/purchase-in/previous-b-stock`、`POST /update-status` | `erp:purchase-in:update-status` | 预检当前现场仓 B 料旧结存；审核支持可选传入 `clearPreviousBoqItemIds`，同事务先按 `130` 核销旧批次再按 `70` 新批次入库 |
| 辅材核销 | `GET /erp/stock-aux-consume/page`、`POST /create`、`POST /void` | `erp:stock:query` / `aux-consume` / `aux-consume-void` | `create` 仅允许 `ownerType='B'`，`actualRemainCount >= 0 && actualRemainCount < bookCount`，走 `ErpStockLedgerService` FIFO 写 `130`，**不写成本账**；`void` 写 `131` 精确回补 |
| 定额清单 | `/erp/eng-quota/{page,get,create,update,delete,simple-list,update-status}` | `erp:quota:*` | 绑定 `projectId` + `contractId`，维护 `groupName`/`category`(`erp_boq_category`)/`quantity`/`unitPrice`/`measured_*`，唯一索引 `(contract_id, code, spec)`；停/启/引用禁删完整；不支持导入/附件 |
| 签证变更 & 返工 | `/erp/eng-change-order/*`、`/erp/eng-rework/*` | 原有权限 | 明细支持 `pricingSource = 'NEGOTIATED'`（默认）及 `BOQ`/`QUOTA`；`NEGOTIATED` 校验 `itemName` 非空、`unitPrice >= 0`、`boqItemId = null`、`quotaId = null` |
| 月度计量 | `/erp/measurement/{create,update,approve,void}` | `erp:measurement:*` | `buildManualItems` 按合同校验 `QUOTA` 并允许修改申报单价；`approve` 锁定 `NEW_INSTALL+BOQ` 合同单价并累计 `QUOTA.measured_*`；`void` 同步回扣 `QUOTA.measured_*` |

### 5.2 前端页面与组件清单

| 页面 / 组件 | 文件路径（`frontend/apps/web-antd/src/`） | `defineOptions` 名称 | 改造重点 |
|---|---|---|---|
| 甲供入库表单 | `views/erp/stock/owner-supplied-in/modules/` | `ErpStockOwnerSuppliedIn` | 支持「选合同清单/已有甲供料」或「手填合同外甲供材料」双模式 |
| 材料清单 | `views/erp/stock/material-list/` | `ErpStockMaterialList` | 顶部来源 Tab（全部/合同清单/采购辅材/合同外甲供），展示统一总目录；按 `materialSource` 控制操作按钮显隐 |
| 项目库存（主子表） | `views/erp/stock/project-stock/` | `ErpStockProjectStock` | 重构为上下主子表：顶部汇总条 + 模糊关键字搜索 + 主表对账列 + B 料「标记用完 / 实盘余量核销 / 核销记录作废」 + 下方只读「批次结存 & 进出流水」Tab |
| 采购入库审核联动 | `views/erp/purchase/in/index.vue` | `ErpPurchaseIn` | 点「审核」先调 `/previous-b-stock`，有旧结存则弹窗勾选项（默认不勾）提示同步核销前批 |
| 定额清单 | `views/erp/construction/engineering/quota/` | `ErpConstructionEngQuota` | 菜单改名「定额清单」，对齐合同清单列（项目、合同、分组、专业分类、暂估量、手填单价、累计已计量量/额），不加导入/附件 |
| 签证变更 / 返工表单 | `views/erp/construction/engineering/{change-order,rework}/` | `ErpConstructionEngChangeOrder` / `ErpConstructionEngRework` | 明细默认 `NEGOTIATED`（直接填工作内容、单位「项」、数量 1、协商单价），保留「带入合同清单」「带入定额清单」快捷填充按钮 |
| 月度计量表单 & 审定 | `views/erp/construction/finance/measurement/` | `ErpConstructionFinanceMeasurement` | 「装新」支持 BOQ（锁价）与 QUOTA（可调定额价）；「拆除」默认锁定 `QUOTA` 并支持调整单价；审定弹窗锁定 BOQ 行单价 |

---

## 6. 第六部分：账务不变量与验收测试用例

### 6.1 必须坚守的 6 条架构红线
1. **A 料严禁走辅材核销**：所有 `/erp/stock-aux-consume/*` 与入库前批核销仅操作 `owner_type = 'B'`；A 料减少结存的唯二合法路径只有「月度计量消耗（100/104）」与「甲供退回（110）」。
2. **B 料辅材核销绝不写成本账**：B 料成本已在采购入库时记入 `erp_project_cost (MATERIAL)`，辅材核销（`130`/`131`）只改 `erp_stock_batch_item`、`erp_stock` 与 `erp_stock_record`，同时自然影响毛利表中的「期末库存参考估值」，**绝不再写入 `erp_project_cost`**。
3. **甲供合同外料永远 0 成本 0 应付**：通过甲供入库自动生成的 `OWNER_EXTRA` 物料与入库单，批次单价与成本始终为 `0`，绝不写入应付或项目成本。
4. **合同清单已计量进度严格隔离**：`erp_boq_item.measured_*` 仍然只由 `NEW_INSTALL + BOQ` 累加和回扣；清单外 `QUOTA` 统计只写入 `erp_eng_quota.measured_*`，且不卡超量。
5. **全表回填原则（含 `deleted = 1`）**：`V42` 中任何新加 `CHECK` 约束前的历史回填 `UPDATE`（如 `erp_boq_item.material_source`、`pricing_source`）均不得加 `WHERE deleted = 0`，避免存量库软删除行触发迁移中断。
6. **`updateById` 禁止用于需要置空字段的场景**：更新 nullable 列必须走显式 `LambdaUpdateWrapper.set(..., null)`，且尽量保留审计列更新（`updater`/`updateTime`）。

### 6.2 端到端验收测试用例（10 项）
1. **甲供菜单独立与权限**：登录后「甲供管理（`31640`）」位于一级菜单，包含「甲供入库」「甲供退回」；「库存管理（`617`）」仅剩 5 个内部菜单且无旧页面残留或悬空路由。
2. **甲供入库手填合同外料**：选择项目/仓，不选客户，第 1 行选合同清单 `WORK` 项，第 2 行手填合同外材料「临时镀锌管 DN50 / 米 / 100」→ 审核入库 → 自动在材料清单中产生 `OWNER_EXTRA` 记录、`erp_stock` 生成 `A` 货主 100、成本台账与应付均为 0。
3. **材料清单三源统一视图**：同一项目存在合同清单（`CONTRACT`）、采购订单生成的辅材（`PURCHASE`）、甲供生成的合同外料（`OWNER_EXTRA`）→ 材料清单可一屏全部查出并按来源 Tab 过滤；对 `CONTRACT` 行不显示修改/删除，对已有库存的 `PURCHASE` 仅允许停用。
4. **项目库存主子表对账 & 下钻**：用关键字搜材料名，主表同时展示 A 料「合同量 / 累计入库 / 累计消耗 / 当前结存」，点击该行下方只读展示其批次与入出库流水；选 B 料行下方可查含税剩余金额，顶部汇总卡 B 料结存估值与项目毛利表期末库存参考值一致。
5. **B 料补货顺手核销前批（FIFO + 0 成本变动）**：仓库原有 B 料焊条 2026-11-01 批次剩余 5 盒（50 元）。11-15 新采购入库 10 盒（100 元），审核弹出提示，勾选"前批已用完同步核销" → 库内仅余新批次 10 盒（100 元），流水依次记录 `130 (-5)` 与 `70 (+10)`，`erp_project_cost` 新增额严格仅为 100 元（无重复成本、无冲减）。
6. **B 料一键标记用完 / 实盘余量核销 & 作废回补**：库存页选 B 料（账面 10 盒）填实盘余量 3 盒 → 扣减 7 盒（写 `130` 流水）；随后作废该核销单 → 写 `131` 流水，精确回补原批次至 10 盒；尝试对 A 料调用辅材核销接口 → 被后端拒绝。
7. **定额清单按项目+合同维护**：在工程管理 → 「定额清单（`31603`）」为合同 C1 新增拆除定额与清单外定额（含分组、分类 `erp_boq_category`、手填单价、编码留空自动生成 `DE...`），同合同 `(code, spec)` 重复报错，不同合同允许相同编码；已被测量引用的定额禁删仅可停用。
8. **签证变更 & 返工默认协商定价**：新建签证单/返工单新增明细，默认即 `NEGOTIATED` 模式，直接填工作内容「管道穿墙洞口封堵」+ 单位「项」+ 数量 1 + 协商单价 3000 → 提交确认，无须提前建定额或选 BOQ；也支持通过"从合同清单带入"做负向核减。
9. **月度计量「拆除」默认定额 + 申报调价 + 审定累计**：月度计量「旧件拆除」Tab 默认直接从本合同「定额清单」选定额项，带出定额单价 200 并手工微调为 220，填工程量 10（2,200 元）；「装新」BOQ 行审定时不可篡改合同单价；审定后 `erp_eng_quota.measured_quantity / measured_amount` 精确累加，作废后回扣且 `erp_boq_item.measured_*` 不受拆除与清单外定额影响。
10. **全局基线回归**：执行后端测试（`mvn test -pl yudao-module-erp`）与前端类型检查（`pnpm --filter @vben/web-antd typecheck`）全绿通过，PostgreSQL Flyway `V42` / `V43` 迁移与幂等重跑无异常。
