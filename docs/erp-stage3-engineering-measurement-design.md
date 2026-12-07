# 阶段三：工程管理与月度计量增强细化设计文档

> **状态**：**评审修订稿（v1.1，已吸收架构与代码评审意见，待确认后开工；仅设计不改代码）**  
> **上游总纲**：[ERP 业务与财务联动总体架构设计](./erp-domain-architecture-design.md)  
> **前置依赖**：阶段一（[账务收口与菜单重组设计](./erp-stage1-finance-cost-design.md) 已完成 `31500 工程管理` 目录创建、客户校验清理与项目毛利表）、现有 `V18/V26` 月度计量与 BOQ 库存消耗基础  
> **交付包**：后端 `V37__erp_engineering_measurement_upgrade.sql`、`V38__erp_engineering_menus.sql` + `construction/.../{engineering,finance}` 扩展；前端 `measurement` 升级与 `views/erp/construction/engineering/{change-order,rework,quota}`。

---

## 1. 目标与边界锁定

### 1.1 已拍板口径
1. **只能按月度计量，不做进度/日报**：实际现场无法按形象进度百分比或日报计量（属阶段业务边界，非技术限制）；`erp_project.consumption_source` 保持仅 `MEASUREMENT`（不启用 `DAILY`），**不新建施工日志、进度计划或形象进度表**。
2. **只有工程域形成甲方收入**：采购、库存、机械、劳务、报销均属乙方成本；只有工程域通过 **月度计量单汇总 -> 甲方审定**，形成正式应收账款 `erp_fin_receivable`（含扣留质保金 `erp_fin_retention`）并进入回款流程。
3. **本月计量合计的四大构成（`work_category`）**：
   - `NEW_INSTALL`（装新清单工件）：按月计量新装合同工件。
   - `DEMOLITION`（旧件拆除）：现场旧件/老旧设备拆除工程量。
   - `CHANGE_VISA`（签证变更）：甲方确认的变更与现场签证，由变更签证单导入计量（**同时支持正增补与负核减**）。
   - `REWORK`（返工计量）：**仅责任在甲方 (`OWNER`) 的返工单**可导入本月计量向甲方请款；乙方自责 (`SELF`) 与供应商责任 (`SUPPLIER`) 返工**只做质量台账留痕、关联扣款/赔款闭环与毛利表「返工损失备忘额」展示，严禁向甲方计量，也不得重复写入 `erp_project_cost`**。
4. **双源计价（清单价 vs 定额价）与“转月总预收”对齐**：
   - 计价规则：`工程量 × 清单价`（`pricing_source = 'BOQ'`，取合同清单 `erp_boq_item.unit_price`）；**清单外项目走定额价**（`pricing_source = 'QUOTA'`，取企业定额库 `erp_eng_quota.unit_price`，申报时按定额价、甲方审定时支持独立核定单价 `approved_unit_price` 与核定工程量）。
   - **业务术语“转月总预收”落地机制**：上述四类业务在月度计量单自动汇算本月 `declared_amount`（申报总产值）；甲方审定确认时，系统基于 `approved_amount - 各类扣款`（即 `net_amount`）通过现有 `ErpFinReceivableService.createAutoReceivable` 自动生成 `erp_fin_receivable` 应收单据（俗称“转月总预收/本月应收总账”），供后续核销收款。
5. **与阶段一方案 B 材料成本及库存消耗兼容**：
   - 材料成本已按阶段一方案 B 在采购入库时写入 `erp_project_cost (MATERIAL)`。
   - 工程计量审定继续沿用 `erp_engineering_consumption` + `ErpStockLedgerService`（已穿透兼容 `WORK`/`MATERIAL`）扣减实物库存批次/A 料数量（**仅扣库存数量与期末存货估值，绝不再次写材料成本账**）。
   - 补齐现有前端 `measurement/index.vue` 缺失的消耗申报/修改与审定后更正 (`update-consumptions` / `correct-consumption`) 弹窗。

### 1.2 工程与四账流转图

```
  [合同清单 BOQ] ───────────────────────┐
       (清单内单价)                       ├──▶ [变更签证单 BG: ±方向+附件] ──(确认,待计量)──┐
  [定额库 DE: code+spec] ───────────────┤                                               ├──▶ [月度计量单 JL] (4类合计)
       (清单外定额价)                     └──▶ [返工单 FG: 附件+结构化责任]                │       │
                                                  ├─(OWNER,已确认)──────────────────────┘       │ 甲方审定 (10 -> 20)
                                                  └─(SELF/SUPPLIER: 扣款/现金索赔/毛利备忘)      ├▶ 往来账: 应收+ / 质保金+
                                                                                                ├▶ 数量账: A/B 消耗扣减库存
                                                                                                └▶ 回写: 仅NEW_INSTALL(BOQ)累计已计量; 锁定BG/FG单
```

---

## 2. 数据库设计（`V37__erp_engineering_measurement_upgrade.sql`）

遵循全库 PostgreSQL 规范：独立序列 `<table_name>_seq START 1`、`id int8 NOT NULL`、BaseDO 5 个审计列、无 `tenant_id`、无物理外键、金额数量 `numeric(24,6)`、partial unique index `WHERE deleted = 0`。

### 2.1 新建序列
- `erp_eng_quota_seq`（START 1）
- `erp_eng_change_order_seq`（START 1）
- `erp_eng_change_order_item_seq`（START 1）
- `erp_eng_rework_seq`（START 1）
- `erp_eng_rework_item_seq`（START 1）

### 2.2 企业/清单外定额库 `erp_eng_quota`

| 字段 | 类型 | 约束 | 说明 |
|---|---|---|---|
| `id` | `int8` | `PK` | 主键 |
| `code` | `varchar(64)` | `NOT NULL` | 定额编码（可录标准/企业定额号，留空后端自动生成 `DE`+流水） |
| `name` | `varchar(256)` | `NOT NULL` | 定额项目名称 |
| `category` | `varchar(128)` | `NOT NULL DEFAULT ''` | 专业/类别（与 BOQ `category` 对齐，如 电气/管道/拆除/焊装） |
| `spec` | `varchar(256)` | `NOT NULL DEFAULT ''` | 规格型号 |
| `material` | `varchar(128)` | `NOT NULL DEFAULT ''` | 材质 |
| `unit` | `varchar(32)` | `NOT NULL DEFAULT ''` | 计量单位 |
| `unit_price` | `numeric(24,6)` | `NOT NULL DEFAULT 0` | 定额参考单价 |
| `source_desc` | `varchar(256)` | `NOT NULL DEFAULT ''` | 定额来源说明（如 2024省安装定额/双方协商价库） |
| `status` | `int2` | `NOT NULL DEFAULT 0` | `0` 启用 / `1` 停用（复用 `CommonStatusEnum`） |
| `remark` | `varchar(500)` | `NOT NULL DEFAULT ''` | 备注 |
| 审计列 | BaseDO 5 列 | BaseDO 默认 | 逻辑删除规范 |

索引与约束（针对评审扩展 `(code, spec)` 联合防重）：
- `uk_erp_eng_quota_code_spec ON erp_eng_quota (code, spec) WHERE deleted = 0`（允许同一国标定额编码下挂载不同规格档位，前端选价与新增编码留空自动生成 `DE...`）
- `idx_erp_eng_quota_category ON erp_eng_quota (category, status) WHERE deleted = 0`
- `chk_erp_eng_quota_price CHECK (unit_price >= 0)`

### 2.3 变更签证单主表 `erp_eng_change_order` & 明细表 `erp_eng_change_order_item`（支持正/负核减与附件）

#### 主表 `erp_eng_change_order`
| 字段 | 类型 | 约束 | 说明 |
|---|---|---|---|
| `id` | `int8` | `PK` | 主键 |
| `no` | `varchar(64)` | `NOT NULL` | 单号（`BG` + 日期 + 流水） |
| `project_id` | `int8` | `NOT NULL` | 所属项目 ID |
| `contract_id` | `int8` | `NOT NULL` | 所属业主合同（或补充协议）ID |
| `change_type` | `varchar(32)` | `NOT NULL` | 类型：`OWNER_CHANGE` 业主变更 / `SITE_VISA` 现场签证 / `DESIGN_CHANGE` 设计变更 |
| `title` | `varchar(256)` | `NOT NULL` | 变更签证主题 |
| `occur_date` | `date` | `NOT NULL` | 发生/签证日期 |
| `period_ym` | `varchar(7)` | `NOT NULL` | 归属月份 `YYYY-MM` |
| `total_amount` | `numeric(24,6)` | `NOT NULL DEFAULT 0` | **带符号估算净额** = `SUM(item.amount)`（可正、可负、或正负相抵为 `0`；至少需有 1 条明细） |
| `reason` | `varchar(1000)` | `NOT NULL DEFAULT ''` | 变更/签证原因及依据描述 |
| `status` | `int2` | `NOT NULL DEFAULT 0` | `0` 草稿 / `10` 已确认(待计量) / `40` 已作废 |
| `measurement_id` | `int8` | `NULL` | 已导入的月度计量单 ID（未导入为 `NULL`） |
| `confirm_time` | `timestamp` | `NULL` | 确认时间 |
| `confirmed_by` | `varchar(64)` | `NOT NULL DEFAULT ''` | 确认人 |
| `remark` | `varchar(500)` | `NOT NULL DEFAULT ''` | 备注 |
| 审计列 | BaseDO 5 列 | BaseDO 默认 | 逻辑删除规范 |

索引：`uk_erp_eng_change_order_no (no) WHERE deleted=0`、`idx_erp_eng_change_order_pool (contract_id, status, measurement_id) WHERE deleted=0`、`idx_erp_eng_change_order_project (project_id, period_ym) WHERE deleted=0`。

#### 明细表 `erp_eng_change_order_item`
| 字段 | 类型 | 约束 | 说明 |
|---|---|---|---|
| `id` | `int8` | `PK` | 主键 |
| `change_order_id` | `int8` | `NOT NULL` | 变更单 ID |
| `project_id` | `int8` | `NOT NULL` | 项目 ID |
| `direction` | `int2` | `NOT NULL DEFAULT 1` | 增减方向：`1` 增项(+) / `-1` 核减(-) |
| `pricing_source` | `varchar(16)` | `NOT NULL` | 计价来源：`BOQ` 合同清单价 / `QUOTA` 定额价 |
| `boq_item_id` | `int8` | `NULL` | `BOQ` 时关联 `erp_boq_item.id` |
| `quota_id` | `int8` | `NULL` | `QUOTA` 时可选关联 `erp_eng_quota.id` |
| `item_code` | `varchar(64)` | `NOT NULL DEFAULT ''` | 清单编码 / 定额编码快照 |
| `item_name` | `varchar(256)` | `NOT NULL` | 工件/工作名称 |
| `spec` | `varchar(256)` | `NOT NULL DEFAULT ''` | 规格型号 |
| `material` | `varchar(128)` | `NOT NULL DEFAULT ''` | 材质 |
| `unit` | `varchar(32)` | `NOT NULL DEFAULT ''` | 单位 |
| `quantity` | `numeric(24,6)` | `NOT NULL` | 变更工程量绝对值（`> 0`） |
| `unit_price` | `numeric(24,6)` | `NOT NULL DEFAULT 0` | 单价（`>= 0`） |
| `amount` | `numeric(24,6)` | `NOT NULL DEFAULT 0` | **带符号金额** = `direction * round(quantity * unit_price, 2)` |
| `remark` | `varchar(500)` | `NOT NULL DEFAULT ''` | 备注 |
| 审计列 | BaseDO 5 列 | BaseDO 默认 | 逻辑删除规范 |

索引与约束：
- `idx_erp_eng_change_order_item_cid ON erp_eng_change_order_item (change_order_id) WHERE deleted = 0`
- `chk_erp_eng_change_order_item_vals CHECK (direction IN (1, -1) AND quantity > 0 AND unit_price >= 0)`

### 2.4 返工单主表 `erp_eng_rework` & 明细表 `erp_eng_rework_item`

#### 主表 `erp_eng_rework`
| 字段 | 类型 | 约束 | 说明 |
|---|---|---|---|
| `id` | `int8` | `PK` | 主键 |
| `no` | `varchar(64)` | `NOT NULL` | 单号（`FG` + 日期 + 流水） |
| `project_id` | `int8` | `NOT NULL` | 项目 ID |
| `contract_id` | `int8` | `NULL` | 业主合同 ID（`OWNER` 甲方原因时**必填**，`SELF/SUPPLIER` 可空） |
| `liability_type` | `varchar(16)` | `NOT NULL` | 责任归属：`OWNER` 甲方原因 / `SELF` 乙方自责 / `SUPPLIER` 供应商原因 |
| `supplier_id` | `int8` | `NULL` | 责任供应商 ID（`SUPPLIER` 责任时**必填**，用于索赔/扣款闭环） |
| `team_id` | `int8` | `NULL` | 责任班组 ID（`SELF` 责任时可选） |
| `worker_id` | `int8` | `NULL` | 责任工人 ID（`SELF` 责任时可选） |
| `title` | `varchar(256)` | `NOT NULL` | 返工部位/事项标题 |
| `occur_date` | `date` | `NOT NULL` | 返工发生日期 |
| `period_ym` | `varchar(7)` | `NOT NULL` | 归属月份 `YYYY-MM` |
| `total_amount` | `numeric(24,6)` | `NOT NULL DEFAULT 0` | 返工核算金额（`OWNER` 时为拟请款金额；`SELF/SUPPLIER` 时作质量损失备忘额） |
| `deduct_amount` | `numeric(24,6)` | `NOT NULL DEFAULT 0` | 已关联追偿/扣款金额（如已登记供应商现金赔款、退货/工资/应付扣减合计） |
| `deduct_source_type` | `varchar(32)` | `NULL` | 关联扣款/赔款单据类型（如 `OTHER_ENTRY`/`PAYROLL`/`PURCHASE_RETURN`） |
| `deduct_source_id` | `int8` | `NULL` | 关联扣款/赔款单据 ID |
| `responsible_party_name` | `varchar(128)` | `NOT NULL DEFAULT ''` | 责任方展示名称/甲方指令人说明 |
| `reason` | `varchar(1000)` | `NOT NULL DEFAULT ''` | 返工原因与处理方案 |
| `linked_deduct_note` | `varchar(500)` | `NOT NULL DEFAULT ''` | 追溯备注 |
| `status` | `int2` | `NOT NULL DEFAULT 0` | `0` 草稿 / `10` 已确认 / `40` 已作废 |
| `measurement_id` | `int8` | `NULL` | 导入的计量单 ID（仅 `liability_type='OWNER'` 时才可填入） |
| `confirm_time` | `timestamp` | `NULL` | 确认时间 |
| `confirmed_by` | `varchar(64)` | `NOT NULL DEFAULT ''` | 确认人 |
| `remark` | `varchar(500)` | `NOT NULL DEFAULT ''` | 备注 |
| 审计列 | BaseDO 5 列 | BaseDO 默认 | 逻辑删除规范 |

索引与约束：
- `uk_erp_eng_rework_no ON erp_eng_rework (no) WHERE deleted = 0`
- `idx_erp_eng_rework_pool ON erp_eng_rework (contract_id, liability_type, status, measurement_id) WHERE deleted = 0`
- `idx_erp_eng_rework_project ON erp_eng_rework (project_id, liability_type, status) WHERE deleted = 0`
- `chk_erp_eng_rework_owner CHECK (liability_type = 'OWNER' OR measurement_id IS NULL)` —— 数据库物理层面杜绝非甲方原因返工进入计量！
- `chk_erp_eng_rework_supplier CHECK (liability_type <> 'SUPPLIER' OR supplier_id IS NOT NULL)`

#### 明细表 `erp_eng_rework_item`
字段结构同 `erp_eng_change_order_item`（不含 `direction` 或固定正值 `quantity > 0, unit_price >= 0`，主列 `rework_id` 替换 `change_order_id`），补充索引 `idx_erp_eng_rework_item_rid ON erp_eng_rework_item (rework_id) WHERE deleted = 0`。

> **单据附件证据链复用 `erp_fin_attachment`（无新建冗余附件表）**：
> 变更签证单（甲方签认单/现场照片）与返工单（质量缺陷照片/签认单）直接复用现有 `V13` 表 **`erp_fin_attachment`**（在 `DocumentBizTypeConstants` 新增 `CHANGE_ORDER` 与 `REWORK`，调用既有 `ErpFinAttachmentMapper` 读写），保存/详情接口支持携带与展示附件列表。

### 2.5 扩展现有月度计量表 `erp_fin_measurement` 与明细 `erp_fin_measurement_item`

#### 2.5.1 `erp_fin_measurement` 新增四类汇总列与 DB 汇总恒等约束
在 `V37` 中为 `erp_fin_measurement` 新增 8 列（`numeric(24,6) NOT NULL DEFAULT 0`），**必须先回填历史数据，再追加 CHECK 约束**，保障历史行不违约且四类求和永不漂移：

| 字段 | 说明 |
|---|---|
| `new_install_declared_amount` / `new_install_approved_amount` | 本月装新清单工件申报/审定小计 |
| `demolition_declared_amount` / `demolition_approved_amount` | 本月旧件拆除申报/审定小计 |
| `change_visa_declared_amount` / `change_visa_approved_amount` | 本月签证变更申报/审定小计（**支持负核减**） |
| `rework_declared_amount` / `rework_approved_amount` | 本月甲方返工申报/审定小计 |

`V37` 幂等回填与约束语句：
- 回填历史行：`UPDATE erp_fin_measurement SET new_install_declared_amount = declared_amount, new_install_approved_amount = approved_amount WHERE deleted = 0;`
- 增加校验约束：
  - `chk_erp_fin_measurement_declared_sum CHECK (declared_amount = new_install_declared_amount + demolition_declared_amount + change_visa_declared_amount + rework_declared_amount)`
  - `chk_erp_fin_measurement_approved_sum CHECK (approved_amount = new_install_approved_amount + demolition_approved_amount + change_visa_approved_amount + rework_approved_amount)`

#### 2.5.2 `erp_fin_measurement_item` 改造清单外定额、负变更与跨单防重
1. **放宽非空**：`ALTER TABLE erp_fin_measurement_item ALTER COLUMN boq_item_id DROP NOT NULL;`
2. **新增列**：

| 字段 | 类型 | 约束 | 说明 |
|---|---|---|---|
| `work_category` | `varchar(16)` | `NOT NULL DEFAULT 'NEW_INSTALL'` | 业务分类：`NEW_INSTALL` / `DEMOLITION` / `CHANGE_VISA` / `REWORK` |
| `pricing_source` | `varchar(16)` | `NOT NULL DEFAULT 'BOQ'` | 计价来源：`BOQ` 清单价 / `QUOTA` 定额价 |
| `quota_id` | `int8` | `NULL` | `QUOTA` 时定额库 ID |
| `quota_code` | `varchar(64)` | `NOT NULL DEFAULT ''` | 定额编码快照 |
| `spec` | `varchar(256)` | `NOT NULL DEFAULT ''` | 规格型号（对齐 V31 `erp_boq_item.spec`） |
| `material` | `varchar(128)` | `NOT NULL DEFAULT ''` | 材质（对齐 V31 `erp_boq_item.material`） |
| `approved_unit_price` | `numeric(24,6)` | `NULL` | 审定单价：**请求为 `NULL` 时取申报价 `unit_price` 并回写；`0` 为合法零价；`< 0` 拒绝** |
| `source_doc_type` | `varchar(32)` | `NULL` | 来源单据类型：`CHANGE_ORDER` / `REWORK`（直接录入装新/拆除为 `NULL`） |
| `source_doc_id` | `int8` | `NULL` | 来源主单 ID |
| `source_doc_no` | `varchar(64)` | `NOT NULL DEFAULT ''` | 来源单号快照（如 `BG...`/`FG...`） |
| `source_doc_item_id` | `int8` | `NULL` | 来源明细 ID |
| `is_active` | `int2` | `NOT NULL DEFAULT 1` | 生效占用标记：非作废计量单为 `1`；计量单作废 (`status=40`) 时同步置 `0` |

3. **重建唯一索引（全局跨计量单物理防重）**：
   - `DROP INDEX IF EXISTS uk_erp_fin_measurement_item;`（原 V18 索引按 `(measurement_id, boq_item_id)` 限制了无法既装新又拆除，且禁用了多张变更单引同一清单）。
   - 新增两个局部唯一索引：
     - 手工按 BOQ 项录入去重（仅同计量单同分类且非来源单）：
       `CREATE UNIQUE INDEX uk_erp_fin_measurement_item_boq ON erp_fin_measurement_item (measurement_id, work_category, boq_item_id) WHERE deleted = 0 AND boq_item_id IS NOT NULL AND source_doc_id IS NULL;`
     - **来源单明细全局防重复导入索引（跨计量单物理防重）**：
       `CREATE UNIQUE INDEX uk_erp_fin_measurement_item_source ON erp_fin_measurement_item (source_doc_type, source_doc_item_id) WHERE deleted = 0 AND is_active = 1 AND source_doc_id IS NOT NULL;`
       *(注意：去除了 `measurement_id` 前缀列，任何变更/返工明细在未作废的计量单里全局仅能存在 1 次！)*
   - 新增查询索引：`idx_erp_fin_measurement_item_cat ON erp_fin_measurement_item (measurement_id, work_category) WHERE deleted = 0`。

#### 2.5.3 `boq_item_id` 放宽可空与「引用 vs 累计」全量代码审计清单

基于代码扫描，将 `erp_fin_measurement_item.boq_item_id` 改为可空并支持四分类后，**必须逐一排查改造以下全部引用点**，避免空指针或 BOQ 误锁：

| 源码位置 | 原假设 / 行为 | 阶段三必改动作 |
|---|---|---|
| `ErpFinMeasurementItemMapper.java:47-51` (`sumApprovedQuantityByBoqItemId`) | 统计某 `boq_item_id` 全部已审定计量行之和 | 必须追加 **`AND i.work_category = 'NEW_INSTALL' AND i.pricing_source = 'BOQ'`**，严禁把拆除/变更/返工行计入主合同已计量进度！ |
| `ErpFinMeasurementItemMapper.java:59-64` (`selectCountActiveByBoqItemId`) | 统计未作废计量明细引用次数 | 保留用于 `ErpBoqItemServiceImpl.deleteBoqItem(L187)` 禁删保护（防单据历史快照断链） |
| `ErpBoqItemServiceImpl.java:432-447` (`validateMeasuredUpdate`) | 按 `oldItem.measuredQuantity > 0` 锁单价/单位/合同等 | 保持仅在 `measuredQuantity > 0`（即 `NEW_INSTALL` 累计后）生效，因此**拆除/变更/返工引用 `boq_item_id` 快照不会误锁合同原清单量与单价调整** |
| `ErpMeasurementServiceImpl.java:364-380` (`approve` 校验 BOQ 上限) | 遍历全量 `items` 校验 `boqItem != null` 与不超合同量 | 先跳过 `boq_item_id == null`，且**仅 `NEW_INSTALL + BOQ` 执行上限校验与 `getBoqItemListForUpdate`** |
| `ErpMeasurementServiceImpl.java:410-417` (`approve` 累加 BOQ) | 遍历全量 `items` 直接 `boqItemMap.get(item.getBoqItemId()).getMeasuredQuantity()` | **仅 `NEW_INSTALL + BOQ` (`boq_item_id != null`) 累加 `measured_quantity`/`measured_amount`**，否则必 NPE |
| `ErpMeasurementServiceImpl.java:518-537` (`void` 反扣 BOQ) | 遍历全量 `items` 反扣 `boqItem.measuredQuantity` | **仅 `NEW_INSTALL + BOQ` (`boq_item_id != null`) 反向扣减** |
| `ErpMeasurementServiceImpl.java:1060-1115` (`validate/buildMeasurementItems`) | 强求 `item.getBoqItemId() != null` 且按 `boqItemId` 去重 | 按 `workCategory` 与 `pricingSource` 校验；核减行允许 `declaredQuantity < 0`；去重按 `(workCategory, boqItemId)` 或来源明细 ID |
| `ErpEngineeringConsumptionDO` / `ErpMeasurementServiceImpl:682` | 消耗行关联 `source_item_id = measurement_item.id`、自身带 `consumption.boq_item_id` | 结构独立；只须在填报消耗校验 `itemIds.contains(row.sourceItemId)` 与删除重建草稿时兼容四分类明细，无 `NPE` 风险 |
| 前端 `measurement/index.vue` | 列表与表单默认按 BOQ 清单列渲染 | 兼容 `boqItemId` 为空（展示定额编码 `quotaCode`、来源单号 `sourceDocNo`、规格材质、正负数量红字标注） |

---

### 2.6 新增字典规划（`V37`）

占用 `dict_type` `755–760`、`dict_data` `3450–3467`（不侵入前序号段）：

| Dict Type ID | `type` 编码 | 名称 | Dict Data ID 范围与枚举项 |
|---|---|---|---|
| `755` | `erp_measurement_work_category` | 计量业务分类 | `3450` `NEW_INSTALL` 装新清单工件 / `3451` `DEMOLITION` 旧件拆除 / `3452` `CHANGE_VISA` 签证变更 / `3453` `REWORK` 返工计量 |
| `756` | `erp_measurement_pricing_source` | 计量计价方式 | `3454` `BOQ` 合同清单价 / `3455` `QUOTA` 定额价 |
| `757` | `erp_eng_change_type` | 变更签证类型 | `3456` `OWNER_CHANGE` 业主变更 / `3457` `SITE_VISA` 现场签证 / `3458` `DESIGN_CHANGE` 设计变更 |
| `758` | `erp_eng_change_status` | 变更签证状态 | `3459` `0` 草稿 / `3460` `10` 已确认 / `3461` `40` 已作废 |
| `759` | `erp_eng_rework_liability` | 返工责任归属 | `3462` `OWNER` 甲方原因 / `3463` `SELF` 乙方自责 / `3464` `SUPPLIER` 供应商原因 |
| `760` | `erp_eng_rework_status` | 返工单状态 | `3465` `0` 草稿 / `3466` `10` 已确认 / `3467` `40` 已作废 |

---

## 3. 核心业务规则与计量生命周期改造

### 3.1 变更签证单（`BG`）与返工单（`FG`）状态机及赔款/扣款闭环
- 均遵循 `0 草稿` → `10 已确认` → `40 已作废`（已确认且 `measurement_id IS NULL` 时允许反确认回草稿或作废；一旦 `measurement_id IS NOT NULL`，严禁修改/反确认/作废）。
- 明细录入体验与正负变更规则：
  - 支持行级切换计价来源 `BOQ清单价` / `QUOTA定额价`；
  - 变更单每行选择 `direction`（`+1 增项` / `-1 核减`），`quantity > 0`、`unit_price >= 0`，行金额带符号保存（`direction * round(quantity * unit_price, 2)`），主单 `total_amount = SUM(item.amount)`，**允许主单为负（纯核减签证）**。
- **非甲方返工责任与索赔闭环（不再停留在文本备忘）**：
  - `SUPPLIER` 供应商原因返工：必填 `supplier_id`，保存/确认后可在「返工管理」一键发起或关联追偿：
    - ① 若供应商现金赔付：通过阶段一 `erp_fin_other_entry (direction='IN', biz_type='REWORK_CLAIM', biz_id=rework.id)` 记入资金总账并自动回写 `erp_eng_rework.deduct_amount` 与 `deduct_source_type/id`；
    - ② 若关联退货/采购折让/扣款单号：登记 `deduct_source_type`、`deduct_source_id`、`deduct_amount`、`linked_deduct_note` 形成追踪链；
  - `SELF` 乙方自责返工：可选填责任 `team_id` / `worker_id` 并登记人工扣罚说明，同时其 `total_amount` 在**项目毛利报表「返工损失备忘额」**展示（不重复写 `erp_project_cost`）。
- 变更单与返工单均通过 `erp_fin_attachment`（`biz_type = 'CHANGE_ORDER'` / `'REWORK'`）挂载甲方签认单、签证照片等扫描件。

### 3.2 月度计量单四分类计价、BOQ 上限口径与锁定规则

#### A. 四类明细行为差异矩阵（关键业务规则）

| `work_category` | 来源方式 | 金额正负规则 | 审定时是否累计并校验 `erp_boq_item.measured_quantity` | 是否进入本月应收 |
|---|---|---|---|---|
| `NEW_INSTALL`（装新清单工件） | 直接选清单 / 选定额 | 数量与金额 `>= 0` | **是**（**仅 `pricing_source='BOQ'` 且 `boq_item_id!=null`** 时累计并校核不超清单量） | **是** |
| `DEMOLITION`（旧件拆除） | 直接选参照清单 / 选定额 | 数量与金额 `>= 0` | **否**（旧件拆除不冲占合同“安装清单量”额度，也不锁原清单数量调整） | **是** |
| `CHANGE_VISA`（签证变更） | 从 `erp_eng_change_order` 导入 | **允许正值增补与负值核减** | **否**（合同外增减，不受原清单工程量上限限制） | **是**（参与加减汇总） |
| `REWORK`（返工计量） | 从 `erp_eng_rework(OWNER)` 导入 | 数量与金额 `>= 0` | **否**（甲方原因额外返工，不占用原合同安装清单量） | **是** |

#### B. 变更/返工导入计量单的原子占用锁与释放
在 `ErpMeasurementServiceImpl` 的 `createMeasurement`、`updateMeasurement`、`deleteMeasurement`、`voidMeasurement` 中维护双重锁：
1. **整单导入完整性校验**：按来源主单勾选导入全部明细（正负明细全部带入），禁止半单拆分导入。
2. **原子抢占锁**：
   - `CHANGE_ORDER`：`UPDATE erp_eng_change_order SET measurement_id = #{mId} WHERE id = #{id} AND deleted = 0 AND status = 10 AND contract_id = #{contractId} AND measurement_id IS NULL`，影响行数必须为 `1`。
   - `REWORK`：`UPDATE erp_eng_rework SET measurement_id = #{mId} WHERE id = #{id} AND deleted = 0 AND status = 10 AND liability_type = 'OWNER' AND contract_id = #{contractId} AND measurement_id IS NULL`，影响行数必须为 `1`。
   - 落明细行同时依赖全局索引 `uk_erp_fin_measurement_item_source (source_doc_type, source_doc_item_id WHERE deleted=0 AND is_active=1)` 物理兜底绝不跨单重复。
3. **移除 / 删除草稿 / 作废计量单时同步释放**：
   - 编辑移除、删除草稿或作废计量单时，将 `erp_fin_measurement_item.is_active` 置为 `0`（草稿删除可直接逻辑删），并将原绑定的 `CHANGE_ORDER` / `REWORK` 头表 `measurement_id` 置回 `NULL` 回归待计量池。

#### C. 甲方审定（`approveMeasurement`，`10 -> 20`）— 转月总预收/应收
1. **`approved_unit_price` 空值与零价铁律（定死语义）**：
   - 请求传 `approvedUnitPrice == null` → 自动取申报快照单价 `item.getUnitPrice()` 并**同步回写到 `item.approvedUnitPrice`**；
   - 请求传 `approvedUnitPrice == 0` → 合法“甲方核定为零价”，`item.approvedAmount` 计算为 `0`；
   - 请求传 `approvedUnitPrice < 0` → 拒绝抛 `MEASUREMENT_ITEM_PRICE_NEGATIVE`（单价恒非负，负核减由 `quantity < 0` 表达）。
2. **正负行审定数量校验**：
   - 当明细为正向（`declared_quantity >= 0`）：校验 `0 <= approved_quantity <= declared_quantity`；
   - 当明细为核减负行（`declared_quantity < 0`，源自负变更）：校验 **`declared_quantity <= approved_quantity <= 0`**（允许甲方少扣或全扣，不得变成反向加钱）。
3. **行重算与四分类主表汇总**：`item.approved_amount = round(approved_quantity * effective_approved_unit_price, 2)`；分别求和写回 4 个 `*_approved_amount` 字段及 `approved_amount`（严格满足 DB CHECK 约束）；主单 `approved_amount <= declared_amount`（允许纯正向差额控制）且全单净额 `net_amount = approved_amount - deduction_amount >= 0`。*(注：若当月核减金额极大导致本期合计为负，则提示拆入后续有足够产值的月份计量或按合同违约金扣款，不在单期强行生成负向应收)*。
4. **生成应收与质保金**：`deduct_retention_amount > 0` 写入质保金台账；`net_amount > 0` 生成 `erp_fin_receivable`；为 `0` 则跳过零元应收。
5. **仅 `NEW_INSTALL (BOQ)` 更新已计量累计 & 扣减库存**：只为 `work_category='NEW_INSTALL' AND pricing_source='BOQ' AND boq_item_id != null` 更新 `erp_boq_item.measured_quantity/measured_amount`；遍历 `erp_engineering_consumption` 调用 `ErpStockLedgerService.post`（绝不写 `erp_project_cost`）。

---

## 4. 后端模块与接口清单

### 4.1 包结构规划
`cn.iocoder.yudao.module.erp.construction` 下：
1. **新增 `engineering` 子域**：
   - `dal/dataobject/engineering/`: `ErpEngQuotaDO`, `ErpEngChangeOrderDO`, `ErpEngChangeOrderItemDO`, `ErpEngReworkDO`, `ErpEngReworkItemDO`
   - `dal/mysql/engineering/`: 对应 5 个 Mapper
   - `enums/`: `MeasurementWorkCategoryEnum`, `MeasurementPricingSourceEnum`, `EngChangeTypeEnum`, `EngChangeStatusEnum`, `EngReworkLiabilityEnum`, `EngReworkStatusEnum`；在 `DocumentBizTypeConstants` 新增 `CHANGE_ORDER` 与 `REWORK`（复用 `erp_fin_attachment`）
   - `service/engineering/`: `ErpEngQuotaService(+Impl)`, `ErpEngChangeOrderService(+Impl)`, `ErpEngReworkService(+Impl)`
   - `controller/admin/engineering/`: `ErpEngQuotaController`, `ErpEngChangeOrderController`, `ErpEngReworkController` + VO（读写附件列表）
2. **升级现有 `finance` 下的计量代码**：
   - `ErpFinMeasurementDO`、`ErpFinMeasurementItemDO`、`ErpFinMeasurementItemMapper`、`ErpMeasurementServiceImpl` 按 §2.5 与 §3.2 改造。

### 4.2 单号前缀与错误码

1. **`ErpNoRedisDAO` 新增前缀**：
   - `CHANGE_ORDER_NO_PREFIX = "BG"`（变更签证单）
   - `REWORK_NO_PREFIX = "FG"`（返工单）
   - `QUOTA_NO_PREFIX = "DE"`（定额库自动编号）

2. **错误码区间（`construction/enums/ErrorCodeConstants.java`）**：

| 模块 | 错误码区间 | 新增核心错误码 |
|---|---|---|
| 月度计量增强 | `1-031-091-033` ~ `1-031-091-099` | `MEASUREMENT_ITEM_PRICING_SOURCE_INVALID`、`MEASUREMENT_SOURCE_DOC_LOCKED`、`MEASUREMENT_QUOTA_NOT_EXISTS`、`MEASUREMENT_ITEM_PRICE_NEGATIVE`、`MEASUREMENT_SUM_MISMATCH` |
| 变更签证 `BG` | `1-031-110-000` ~ `1-031-110-099` | `CHANGE_ORDER_NOT_EXISTS`、`_STATUS_INVALID`、`_ALREADY_MEASURED`、`_CONTRACT_MISMATCH`、`_ITEMS_EMPTY` |
| 返工单 `FG` | `1-031-111-000` ~ `1-031-111-099` | `REWORK_NOT_EXISTS`、`_STATUS_INVALID`、`_ALREADY_MEASURED`、`_NOT_OWNER_LIABILITY`、`_SUPPLIER_REQUIRED` |
| 定额库 `DE` | `1-031-112-000` ~ `1-031-112-099` | `QUOTA_NOT_EXISTS`、`_CODE_SPEC_DUPLICATE`、`_DISABLED`、`_IN_USE` |

### 4.3 REST API 设计

#### 1. 定额库 `/erp/eng-quota`
- `GET /page`、`GET /simple-list`（仅启用项供选价弹窗检索）、`GET /get`、`POST /create`、`PUT /update`、`PUT /update-status`、`DELETE /delete`（被引用禁止删，提示停用），权限 `erp:quota:{query,create,update,delete}`。

#### 2. 变更签证单 `/erp/eng-change-order`
- `GET /page`、`GET /get`（含明细与 `erp_fin_attachment` 附件列表）、`GET /unmeasured-list`（待计量池：`contractId` 下 `status=10 AND measurement_id IS NULL`）
- `POST /create`、`POST /create-and-confirm`、`PUT /update`、`DELETE /delete`、`POST /confirm`、`POST /unconfirm`、`POST /void`
- 权限 `erp:change-order:{query,create,update,delete,confirm,void}`。

#### 3. 返工单 `/erp/eng-rework`
- `GET /page`、`GET /get`（含明细、附件及扣款追偿明细）、`GET /unmeasured-owner-list`（仅返回 `liability_type='OWNER' AND status=10 AND measurement_id IS NULL`）
- `POST /create`、`POST /create-and-confirm`、`PUT /update`、`DELETE /delete`、`POST /confirm`、`POST /unconfirm`、`POST /void`、`POST /link-deduct`（关联工资/退货/手工扣款追踪）
- 权限 `erp:rework:{query,create,update,delete,confirm,void}`。

#### 4. 现有月度计量 `/erp/measurement` 增量扩展
- 保留全部现有路径（`/page`, `/get`, `/list-items`, `/create`, `/update`, `/delete`, `/submit`, `/approve`, `/update-consumptions`, `/correct-consumption`, `/void`），**请求与响应 VO 向下兼容扩展**（`workCategory` 默认 `'NEW_INSTALL'`、`pricingSource` 默认 `'BOQ'`），不破坏已有测试和调用。

---

## 5. 菜单与前端交互设计

### 5.1 菜单与权限脚本（`V38__erp_engineering_menus.sql`）

挂载在阶段一（`V34`）已创建的 **`31500`（`工程管理` 一级目录）** 下；同时 `月度计量`（现有菜单已由阶段一搬迁至 `31500` 目录第一位）。占用号段 `31600–31649`，授权给 `role_id IN (1, 300)`：

| Menu ID | Parent ID | 名称 | Type | Permission / Path | Component |
|---|---|---|---|---|---|
| `31601` | `31500` | 签证变更 | 2 菜单 | `erp:change-order:query` / `change-order` (`sort=20`) | `erp/construction/engineering/change-order/index` |
| `31602` | `31500` | 返工管理 | 2 菜单 | `erp:rework:query` / `rework` (`sort=30`) | `erp/construction/engineering/rework/index` |
| `31603` | `31500` | 定额参考库 | 2 菜单 | `erp:quota:query` / `quota` (`sort=40`) | `erp/construction/engineering/quota/index` |
| `31610–31614` | `31601` | 新增/修改/删除/确认/作废 | 3 按钮 | `erp:change-order:{create,update,delete,confirm,void}` | — |
| `31615–31619` | `31602` | 新增/修改/删除/确认/作废 | 3 按钮 | `erp:rework:{create,update,delete,confirm,void}` | — |
| `31620–31622` | `31603` | 新增/修改/删除 | 3 按钮 | `erp:quota:{create,update,delete}` | — |

### 5.2 前端页面设计

1. **`views/erp/construction/engineering/quota/index.vue`（定额参考库）**：
   - 搜索（编码/名称/专业类别/规格材质/状态）、列表、弹窗维护；同编码允许不同规格并存，编码留空后端自动生成 `DE...`。
2. **`views/erp/construction/engineering/change-order/index.vue`（签证变更）**：
   - 列表增加“计量关联”列（未计量 / 已入单 `JL...` 徽章）及净金额正负色标。
   - 编辑弹窗支持混合明细行：每行切换 **`+1 增项 / -1 核减`** 与 **`BOQ 清单价 / QUOTA 定额价`**，并集成 `erp_fin_attachment` 组件上传甲方签认单与现场签证照片。
3. **`views/erp/construction/engineering/rework/index.vue`（返工管理）**：
   - 责任归属 Tab 快捷筛选（全部 / 甲方原因可计量 / 乙方自责 / 供应商责任）。
   - 选 `SUPPLIER` 时必选供应商，详情页展示「追偿与扣款记录」支持一键登记其他收入现金额外索赔（`REWORK_CLAIM`）或关联扣款单号；选 `SELF` 时可选关联班组/工人；均支持附件上传，明确提示非甲方返工进毛利备忘、不进计量也不重复记成本。
4. **`views/erp/construction/finance/measurement/index.vue`（月度计量升级）**：
   - **列表摘要优化**：除申报/审定/扣款/净额/关联应收单外，Hover 或展开行可查看本月四类构成（装新 / 拆除 / 正负签证 / 返工）。
   - **计量编辑弹窗改造成“四分页签 + 本月总预收预览底栏”**：
     - Tab 1 `装新清单工件`：从合同清单勾选或加定额项，实时提示该清单剩余可计量合同量（含提醒不阻断）。
     - Tab 2 `旧件拆除`：可参照合同清单选价或从定额库选定额，标注“不累计消耗也不锁定主清单安装量”。
     - Tab 3 `签证变更`：点击【导入待计量变更单】弹窗多选已确认未计量的 `BG` 单（附签认文件预览），带入正负明细行（核减行红字标识）。
     - Tab 4 `返工计量`：点击【导入甲方返工单】弹窗多选已确认未计量的 `FG (OWNER)` 单，只读带入（兼容 `boqItemId` 为空的定额行显示）。
     - 底部固定总账卡：实时求和显示 四类小计 + **本月拟转总预收(申报净产值)**。
   - **审定弹窗升级**：支持对行微调 `approved_unit_price`（明确提示：**留空 = 沿用申报价，填 `0` = 零价核定**）与 `approved_quantity`（负变更行校验不得超回正值），实时计算审定后净额，提交后展示生成的应收单号 `YS...`。
   - **补齐材料消耗维护与更正抽屉**：在草稿/已提交态开放【登记材料消耗】调用 `update-consumptions`（A 料选消耗，B 料选消耗自动校验库内可用批次）；在已审定态对管理员开放【更正消耗】调用 `correct-consumption`，完整打通 D-026 消耗界面。

---

## 6. 验收测试用例清单

1. **四类合一（含负变更）与“转月总预收”闭环**：同月一张计量单同时包含装新清单 `+50,000` + 旧件拆除（定额价）`+8,000` + 变更单 `BG`（含 `+12,000` 增项与 `-2,000` 核减，净 `+10,000`）+ 甲方返工 `FG` `+5,000`，合计 `declared_amount = 73,000`；甲方核定净额扣 5% 质保金后自动生成 `erp_fin_receivable` 与 `erp_fin_retention`，四类汇总 DB CHECK 约束通过。
2. **旧件拆除与变更不占且不误锁合同清单**：合同某清单量 `10` 台；当月计量“装新 `10` 台” + “旧件拆除 `10` 台”（参照同一 `boq_item_id`），审定后 `erp_boq_item.measured_quantity` 精确为 `10`（不是 `20`），不会被误判超量；若某清单项仅被 `DEMOLITION` 或 `CHANGE_VISA` 引用（未 `NEW_INSTALL` 计量），仍允许修改原合同清单未履约数量。
3. **非甲方返工结构化责任与现金索赔闭环**：创建 `SUPPLIER` 返工单（必填供应商、附缺陷照片），禁止选入计量单；在收支总账录一笔 `IN` 关联 `REWORK_CLAIM` 赔款后，`erp_eng_rework.deduct_amount` 精确回写；毛利表「返工损失备忘额」可见该金额且项目 6 类总成本无重复记录。
4. **跨计量单全局防重与作废释放测试**：`BG001` 导入 `JL001` 后，`JL002` 在业务校验与 DB `uk_erp_fin_measurement_item_source (is_active=1)` 两层同时被阻止重入；删除 `JL001` 草稿或作废已审定 `JL001`（`is_active` 置 `0` 并置空 `BG001.measurement_id`）后，`JL002` 可成功重新导入。
5. **审定单价 `NULL` vs `0` 与 `boq_item_id` 可空审计测试**：审定定额行时，`approved_unit_price = NULL` 自动按原申报单价计算并回写；显式传 `approved_unit_price = 0` 时审定金额精确为 `0`；对无 `boq_item_id` 计量单执行审定、作废、消耗挂接全流程均无空指针异常，且 `erp_project_cost` 零新增。
6. **无进度模块边界校验**：菜单与后端接口均不包含施工日志/进度表，`erp_project.consumption_source` 保持 `MEASUREMENT`。
