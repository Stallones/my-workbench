# 阶段二：机械租赁域细化设计文档

> **状态**：**评审修订稿（v1.1，已吸收架构与代码评审意见，待确认后开工；仅设计不改代码）**  
> **上游总纲**：[ERP 业务与财务联动总体架构设计](./erp-domain-architecture-design.md)  
> **前置依赖**：阶段一（[成本闭环与统一付款设计](./erp-stage1-finance-cost-design.md)，含 `ErpProjectCostService` 唯一键与版本化红冲、`ErpPayableQueryService` 统一应付视图、`ErpFinPaymentService` 统一付款与跨项目分摊）  
> **交付包**：后端 `V35__erp_machine_lease.sql`、`V36__erp_machine_lease_menus.sql` + `construction/.../machine` 模块（另含 `ContractTypeEnum`/`ErpContractServiceImpl` 扩展）；前端 `views/erp/construction/machine/{catalog,shift,settlement}`。

---

## 1. 目标与边界锁定

### 1.1 已拍板口径
1. **只做台班，按天计费（含自有 vs 外租区分）**：
   - 机械档案明确划分 `ownership_type`：**外租机械（`LEASED`，必填 `supplier_id`）** 与 **自有机械（`OWNED`，`supplier_id` 必须为 `NULL`）**。
   - 只有 `LEASED` 外租机械允许录台班并进入供应商月结；一律按天数 `shift_days` × 日租单价 `daily_rate` 计费（支持小数天，如 `0.5`、`1.0`、`1.5` 天，底层 `numeric(24,6)`），不支持按工程方量/延长米结算。
   - 自有机械档案仅用于油料/维修报销归属与单机花费统计，**严禁录台班与进入应付月结**。
2. **目录单价可参考，现场可调价且不回写**：外租机械档案维护默认日租单价 `default_daily_rate`；录入台班时自动带出参考单价，允许按当天实际议价修改 `daily_rate`，修改仅作用于当条台班记录，**禁止回写机械档案默认单价**。
3. **租赁合同可选（补齐枚举与服务校验）**：沿用现有 `erp_contract`（不仅在 `erp_contract_type` 字典新增 `LEASE`，同步在 `ContractTypeEnum.java` 新增 `LEASE` 与 `ErpContractServiceImpl.validateParty` 供应商强校验）；台班和月结支持关联 `LEASE` 合同，但不作为强前置——零星临租机械只需选定外租机械、供应商、项目、日期即可录台班。
4. **台班是作业证据，月结是唯一过账点**：
   - 台班录入/确认只产生作业证据，**不写项目成本账、不写应付账、不写资金账**。
   - **机械月度结算单**确认时，按明细行（`item.id`）逐条写入项目成本账 `erp_project_cost (cost_type='MACHINE')`，并成为统一应付视图的应付来源；同一供应商同月**允许拆多张月结单**（按项目或按批次分批结算），由台班原子锁与明细局部唯一索引保障绝不双结。
   - 付款走阶段一统一付款入口 `ErpFinPaymentService`，只减应付、减资金与落库跨项目分摊，不写项目成本账。
5. **油料与维修归报销 + 含油/含修合同防双计**：
   - 自有与租赁设备的燃油、维修费不建独立单据，统一走阶段一 `erp_fin_reimburse` 报销单（`MACHINE_FUEL` / `MACHINE_REPAIR` → `MACHINE` 成本）。
   - `erp_machine` 增加 `fuel_included`（租金含油）与 `repair_included`（租金含修）标记；报销关联机械时若冲突默认拦截，需显式二次确认覆盖原因才放行，防止租金与油修双计成本；按单台机械统计全口径花费时单独列示「未指定机械公共油修」兜底对齐项目 `MACHINE` 总成本。
6. **严禁分包与折旧**：无分包商概念（`SUBCONTRACT` 不开放，属阶段业务边界）；自有机械固定资产折旧不纳入本期。

### 1.2 四账流转图

```
[机械档案 JX: LEASED/OWNED] ──(参考日租/含油含修防重标)──▶ [台班记录 TB: 仅LEASED] (不过任何财务账)
     ▲                                                           │
     │ (报销选关联机械; 允许未指定公共项)                         │ 月底按供应商汇总勾选(允许同月多单分批结)
     │                                                           ▼
[报销单 BX: 油料/维修]                                    [机械月度结算单 JXJS]
     │ 审批通过                                                  │ 确认 (status: 0 -> 10, payable > 0)
     ├───────────────────────────────────────────────────────────┼──▶ 成本账: 按settlement_item逐行写MACHINE成本
     │                                                           └──▶ 往来账: 成为统一应付待付单据 (payable_amount)
     │                                                                    │
     ▼                                                                    ▼ 付款过账 (ErpFinPaymentService)
[财务统一应付/付款页] ◀───────────────────────────────────────── [资金账 + 应付核销 + erp_fin_payment_item_project]
```

---

## 2. 数据库设计（`V35__erp_machine_lease.sql`）

遵循全库 PostgreSQL 规范：独立序列 `<table_name>_seq START 1`、`id int8 NOT NULL`（无 `DEFAULT`，由 MyBatis-Plus `@KeySequence` 分配）、BaseDO 5 个审计逻辑列、无 `tenant_id`、无物理外键、金额数量 `numeric(24,6)`、partial unique index `WHERE deleted = 0`、幂等 DDL 写法。

### 2.1 序列规划
- `erp_machine_seq`（START 1）
- `erp_machine_shift_seq`（START 1）
- `erp_machine_settlement_seq`（START 1）
- `erp_machine_settlement_item_seq`（START 1）

### 2.2 机械档案表 `erp_machine`

| 字段 | 类型 | 约束 | 说明 |
|---|---|---|---|
| `id` | `int8` | `PK` | 主键（序列分配） |
| `no` | `varchar(64)` | `NOT NULL` | 机械编号（`JX` + 日期 + 流水） |
| `name` | `varchar(128)` | `NOT NULL` | 机械名称（如 25T汽车吊、75挖掘机） |
| `model` | `varchar(128)` | `NOT NULL DEFAULT ''` | 型号/规格 |
| `plate_or_serial` | `varchar(64)` | `NOT NULL DEFAULT ''` | 车牌号 / 出厂机身号 |
| `ownership_type` | `varchar(16)` | `NOT NULL DEFAULT 'LEASED'` | 权属类型：`LEASED` 外租（可台班/月结） / `OWNED` 自有（仅归集油修报销） |
| `supplier_id` | `int8` | `NULL` | 默认出租供应商（`LEASED` **必填**，`OWNED` 必须为 **`NULL`**） |
| `billing_unit` | `varchar(16)` | `NOT NULL DEFAULT 'DAY'` | 计费方式（固定 `DAY` 按天台班） |
| `default_daily_rate` | `numeric(24,6)` | `NOT NULL DEFAULT 0` | 默认参考日租单价（元/天，`OWNED` 恒 `0`） |
| `fuel_included` | `bool` | `NOT NULL DEFAULT false` | 租金是否含油料（仅 `LEASED` 生效，用于油料报销防双计） |
| `repair_included` | `bool` | `NOT NULL DEFAULT false` | 租金是否含维修（仅 `LEASED` 生效，用于维修报销防双计） |
| `status` | `int2` | `NOT NULL DEFAULT 0` | 状态：`0` 启用 / `1` 停用（`erp_machine_status`） |
| `remark` | `varchar(500)` | `NOT NULL DEFAULT ''` | 备注 |
| 审计列 | `creator/create_time/updater/update_time/deleted` | BaseDO 默认 | 逻辑删除规范 |

索引与约束：
- `uk_erp_machine_no ON erp_machine (no) WHERE deleted = 0`
- `idx_erp_machine_supplier ON erp_machine (supplier_id, status) WHERE deleted = 0 AND supplier_id IS NOT NULL`
- `idx_erp_machine_ownership ON erp_machine (ownership_type, status) WHERE deleted = 0`
- `chk_erp_machine_rate CHECK (default_daily_rate >= 0)`
- `chk_erp_machine_unit CHECK (billing_unit = 'DAY')`
- `chk_erp_machine_ownership CHECK ((ownership_type = 'LEASED' AND supplier_id IS NOT NULL) OR (ownership_type = 'OWNED' AND supplier_id IS NULL))`

### 2.3 机械台班记录表 `erp_machine_shift`

> 台班按“项目 × 外租机械 × 日期 × 当次作业”记录。同一台机械在同一天允许在多项目间分摊作业（如上午 A 项目 `0.5` 天、下午 B 项目 `0.5` 天），但服务端在保存/修改/确认时统计同机同日非作废台班总天数：当累计 **`shift_days > 1`** 时，必须显式传入 `overtime_confirmed = true` 与非空 `overtime_reason` 才允许放行并留痕，防止重复录台班造成双结。

| 字段 | 类型 | 约束 | 说明 |
|---|---|---|---|
| `id` | `int8` | `PK` | 主键 |
| `no` | `varchar(64)` | `NOT NULL` | 台班单号（`TB` + 日期 + 流水） |
| `project_id` | `int8` | `NOT NULL` | 归属项目 ID（强必填） |
| `machine_id` | `int8` | `NOT NULL` | 机械档案 ID（须 `ownership_type='LEASED'`） |
| `supplier_id` | `int8` | `NOT NULL` | 出租供应商 ID（创建时默认带出档案供应商快照） |
| `contract_id` | `int8` | `NULL` | 关联租赁合同 ID（可选，`erp_contract.contract_type='LEASE'`） |
| `work_date` | `date` | `NOT NULL` | 作业日期 |
| `period_ym` | `varchar(7)` | `NOT NULL` | 所属账期 `YYYY-MM`（由 `work_date` 自动派生） |
| `shift_days` | `numeric(24,6)` | `NOT NULL` | 本次台班天数（必须 `> 0`） |
| `daily_rate` | `numeric(24,6)` | `NOT NULL` | 本次执行日租单价（元/天，支持现场修改，不回写档案） |
| `amount` | `numeric(24,6)` | `NOT NULL` | 台班金额 = `round(shift_days * daily_rate, 2)` |
| `overtime_confirmed` | `bool` | `NOT NULL DEFAULT false` | 单机同日累计超 1 天确认标志 |
| `overtime_reason` | `varchar(255)` | `NOT NULL DEFAULT ''` | 单机同日累计超 1 天加班/换班原因留痕 |
| `operator_name` | `varchar(64)` | `NOT NULL DEFAULT ''` | 机手/联系人 |
| `work_content` | `varchar(500)` | `NOT NULL DEFAULT ''` | 作业内容/部位摘要 |
| `status` | `int2` | `NOT NULL DEFAULT 0` | 状态：`0` 草稿 / `10` 已确认 / `40` 已作废（`erp_machine_shift_status`） |
| `settlement_id` | `int8` | `NULL` | 关联的机械月结单 ID（未结算为 `NULL`） |
| `confirm_time` | `timestamp` | `NULL` | 确认时间 |
| `confirmed_by` | `varchar(64)` | `NOT NULL DEFAULT ''` | 确认人 |
| `remark` | `varchar(500)` | `NOT NULL DEFAULT ''` | 备注 |
| 审计列 | BaseDO 5 列 | BaseDO 默认 | 逻辑删除规范 |

索引与约束：
- `uk_erp_machine_shift_no ON erp_machine_shift (no) WHERE deleted = 0`
- `idx_erp_machine_shift_pool ON erp_machine_shift (supplier_id, status, settlement_id, period_ym) WHERE deleted = 0`（月结选台班待结池高频索引）
- `idx_erp_machine_shift_project_date ON erp_machine_shift (project_id, work_date) WHERE deleted = 0`
- `idx_erp_machine_shift_settlement ON erp_machine_shift (settlement_id) WHERE deleted = 0 AND settlement_id IS NOT NULL`
- `chk_erp_machine_shift_positive CHECK (shift_days > 0 AND daily_rate >= 0 AND amount >= 0)`

### 2.4 机械月度结算表 `erp_machine_settlement`

> **多单规则明确**：月度结算面向**供应商对账与付款**，**允许同一供应商在同一个月 (`period_ym`) 存在多张结算单**（例如按不同项目分单结算、或月中/月末分批结算）；物理防双结依靠台班表 `settlement_id` 原子锁与结算明细表 `uk_erp_machine_settlement_item_shift (is_active = 1)` 唯一索引双重保障。  
> `project_id` 为单项目便捷字段（全部明细同属 1 个项目时自动填入，跨项目时为 `NULL`）；成本归属以明细行 `item.project_id` 为准，跨项目付款分摊由阶段一 `erp_fin_payment_item_project` 精准固化。

| 字段 | 类型 | 约束 | 说明 |
|---|---|---|---|
| `id` | `int8` | `PK` | 主键 |
| `no` | `varchar(64)` | `NOT NULL` | 结算单号（`JXJS` + 日期 + 流水） |
| `supplier_id` | `int8` | `NOT NULL` | 收款供应商 ID |
| `project_id` | `int8` | `NULL` | 单项目汇总归属（跨项目明细时为 `NULL`，仅供筛查快捷字段） |
| `contract_id` | `int8` | `NULL` | 关联租赁合同 ID（可选，`contract_type = 'LEASE'`） |
| `period_ym` | `varchar(7)` | `NOT NULL` | 结算月份 `YYYY-MM` |
| `settle_date` | `date` | `NOT NULL` | 结算/入账日期（决定成本账发生月份与应付日期） |
| `shift_amount` | `numeric(24,6)` | `NOT NULL DEFAULT 0` | 台班汇总金额（`item_type='SHIFT'` 合计） |
| `adjust_amount` | `numeric(24,6)` | `NOT NULL DEFAULT 0` | 调整/扣减汇总金额（`item_type='ADJUST'` 合计，可正可负，如停机扣款/进出场费） |
| `payable_amount` | `numeric(24,6)` | `NOT NULL DEFAULT 0` | 应付金额 = `shift_amount + adjust_amount`（确认时要求 `> 0`；无正向台班的纯扣款可顺延下月挂负 `ADJUST` 或走阶段一其他收入 `IN` 收现金退赔） |
| `paid_amount` | `numeric(24,6)` | `NOT NULL DEFAULT 0` | 累计已付金额（由统一付款单回写） |
| `status` | `int2` | `NOT NULL DEFAULT 0` | `0` 草稿 / `10` 已确认(待付) / `15` 部分付款 / `20` 已付清 / `40` 已作废 |
| `confirm_time` | `timestamp` | `NULL` | 确认时间 |
| `confirmed_by` | `varchar(64)` | `NOT NULL DEFAULT ''` | 确认人 |
| `remark` | `varchar(500)` | `NOT NULL DEFAULT ''` | 备注 |
| 审计列 | BaseDO 5 列 | BaseDO 默认 | 逻辑删除规范 |

索引与约束：
- `uk_erp_machine_settlement_no ON erp_machine_settlement (no) WHERE deleted = 0`
- `idx_erp_machine_settlement_supplier_period ON erp_machine_settlement (supplier_id, period_ym, status) WHERE deleted = 0`
- `idx_erp_machine_settlement_project ON erp_machine_settlement (project_id, status) WHERE deleted = 0 AND project_id IS NOT NULL`
- `chk_erp_machine_settlement_amounts CHECK (payable_amount >= 0 AND paid_amount >= 0 AND paid_amount <= payable_amount)`

### 2.5 机械月度结算明细表 `erp_machine_settlement_item`

| 字段 | 类型 | 约束 | 说明 |
|---|---|---|---|
| `id` | `int8` | `PK` | 主键 |
| `settlement_id` | `int8` | `NOT NULL` | 所属结算单 ID |
| `item_type` | `varchar(16)` | `NOT NULL` | 明细类型：`SHIFT` 台班明细 / `ADJUST` 调整扣减 |
| `project_id` | `int8` | `NOT NULL` | **必填**！该明细成本归属项目（支持跨项目分摊） |
| `shift_id` | `int8` | `NULL` | 台班 ID（`SHIFT` 时必填，`ADJUST` 时 `NULL`） |
| `machine_id` | `int8` | `NULL` | 机械 ID（`SHIFT` 时必填，`ADJUST` 时可选） |
| `work_date` | `date` | `NULL` | 作业日期快照 |
| `shift_days` | `numeric(24,6)` | `NOT NULL DEFAULT 0` | 天数快照（`SHIFT > 0`，`ADJUST = 0`） |
| `daily_rate` | `numeric(24,6)` | `NOT NULL DEFAULT 0` | 日租单价快照 |
| `amount` | `numeric(24,6)` | `NOT NULL` | 明细金额（`SHIFT > 0`；`ADJUST != 0`，正为加项如进出场费，负为扣款） |
| `description` | `varchar(500)` | `NOT NULL DEFAULT ''` | 费用/调整说明（如“25T汽车吊进出场费”或“故障停机扣款”） |
| `is_active` | `int2` | `NOT NULL DEFAULT 1` | 占用锁标志：生效链条(`0/10/15/20`)为 `1`，整单作废(`40`)置 `0` |
| `remark` | `varchar(500)` | `NOT NULL DEFAULT ''` | 备注 |
| 审计列 | BaseDO 5 列 | BaseDO 默认 | 逻辑删除规范 |

索引与约束：
- **防双结物理兜底索引**：
  `uk_erp_machine_settlement_item_shift ON erp_machine_settlement_item (shift_id) WHERE deleted = 0 AND is_active = 1 AND shift_id IS NOT NULL`
  > **设计说明**：结算单作废时，明细不删行（保留作废历史供追查），但把 `is_active` 更新为 `0`，同时把 `erp_machine_shift.settlement_id` 置为 `NULL`。由此，历史审计与防并发双结同时兼得。
- `idx_erp_machine_settlement_item_sid ON erp_machine_settlement_item (settlement_id) WHERE deleted = 0`
- `chk_erp_machine_settlement_item_type CHECK ((item_type = 'SHIFT' AND shift_id IS NOT NULL AND machine_id IS NOT NULL AND amount > 0) OR (item_type = 'ADJUST' AND shift_id IS NULL AND amount <> 0))`

### 2.6 报销明细扩展与含油/含修防双计规则

在 `V35` 幂等追加：
- `ALTER TABLE erp_fin_reimburse_item ADD COLUMN IF NOT EXISTS machine_id int8;`
- `CREATE INDEX IF NOT EXISTS idx_erp_fin_reimburse_item_machine ON erp_fin_reimburse_item (machine_id) WHERE deleted = 0 AND machine_id IS NOT NULL;`
- **防双计与完整汇总规则**：
  1. 当报销明细 `expense_category IN ('MACHINE_FUEL', 'MACHINE_REPAIR')` 时：
     - 前端展示「关联机械」选择器（可单选启用状态的 `LEASED`/`OWNED` 机械，或显式选「公共/未指定机械（`NULL`）」）；
     - 若选定了 `machine_id` 且该外租机械设置了 **`fuel_included = true`**（针对 `MACHINE_FUEL`）或 **`repair_included = true`**（针对 `MACHINE_REPAIR`），后端默认抛 `REIMBURSE_MACHINE_COST_INCLUDED_CONFLICT` 拦截双计，必须在请求中显式传 `allowIncludedOverride = true` 与覆盖原因 `remark` 才放行并留痕。
  2. **按单机全口径机械成本报表**：按机械统计「台班月结租金 + 指定该机械的油料/维修报销」的同时，在列表底部/首行单独列示 **「未指定机械公共油修（`machine_id IS NULL`）」**，确保 `Σ各单机 + 未指定公共 == 项目成本账 MACHINE 总成本`。

### 2.7 新增字典与后端合同枚举同步规划（`V35`）

1. **扩展现有合同类型字典与后端 Java 校验**（缺一不可）：
   - 字典 `dict_type = 'erp_contract_type'`（`dict_type.id = 701`）新增 `3400`: label=`机械租赁合同`, value=`LEASE`, sort=`5`, css_class=`info`；
   - **后端代码必改点**：在 `ContractTypeEnum.java` 新增 `LEASE("LEASE", "机械租赁")`；在 `ErpContractServiceImpl.validateParty` 明确当 `contractType = LEASE` 时强制 `partyType = SUPPLIER` 且调用 `erpAdapter.validateSupplier(partyId)`（避免仅加字典被枚举校验拒绝）。
2. **新增字典类型 `750–754` 与字典项 `3401–3414`**：

| Dict Type ID | `type` 编码 | 名称 | Dict Data ID 范围与枚举项 |
|---|---|---|---|
| `750` | `erp_machine_status` | 机械档案状态 | `3401`: `0` 启用 / `3402`: `1` 停用 |
| `751` | `erp_machine_ownership_type` | 机械权属类型 | `3403`: `LEASED` 外租机械 / `3404`: `OWNED` 自有机械 |
| `752` | `erp_machine_shift_status` | 机械台班状态 | `3405`: `0` 草稿 / `3406`: `10` 已确认 / `3407`: `40` 已作废 |
| `753` | `erp_machine_settlement_status` | 机械结算状态 | `3408`: `0` 草稿 / `3409`: `10` 已确认 / `3410`: `15` 部分付款 / `3411`: `20` 已付清 / `3412`: `40` 已作废 |
| `754` | `erp_machine_settlement_item_type` | 机械结算明细类型 | `3413`: `SHIFT` 台班明细 / `3414`: `ADJUST` 扣减调整 |

> 若阶段一已补齐 `erp_project_cost_source_type` 展示字典，可在同迁移中补充 `MACHINE_SETTLEMENT` = `机械月结`；阶段一核心表 `erp_project_cost.source_type` 本身为 `varchar(32)`。

---

## 3. 核心业务流、状态机与并发控制

### 3.1 机械台班状态机与作业流

```
  [0 草稿] ──(确认 confirm)──▶ [10 已确认] ──(进入结算单)──▶ [10 已确认 + settlement_id!=NULL]
      │                             │                                    │
  (删除 delete)              (反确认 unconfirm)                    (结算单移除/作废)
      ▼                             │                                    ▼
   逻辑删除                     [0 草稿] ◀──────────────────── [10 已确认 + settlement_id=NULL]
                                    │
                                (作废 void)
                                    ▼
                               [40 已作废]
```

**核心校验**：
1. **批量录入与单机超 1 天服务端硬校验（`POST /erp/machine-shift/batch-create`）**：工程现场通常一次补录一周多台班，支持数组提交。同事务逐条校验：
   - **仅限外租启用机械**：`machine.ownershipType == 'LEASED'` 且 `status == ENABLE`；自有机械（`OWNED`）与停用机械均禁止建台班，抛出明确错误码。
   - **项目/供应商/合同校验**：项目存在；供应商存在且启用；若选 `contract_id`，校验合同存在、`contract.contractType == 'LEASE'`、`contract.projectId == projectId`、`contract.partyId == supplierId`、`contract.status` 允许执行（已生效）。
   - **金额规范**：`shift_days > 0`、`daily_rate >= 0`，后端强制重算 `amount = shift_days.multiply(daily_rate).setScale(2, RoundingMode.HALF_UP)`。
   - **单机同日超 `1` 天服务端强制确认留痕**：按 `(machine_id, work_date)` 累加库内已有非作废（`status != 40`）台班天数 + 本次批量内新增同机同日天数，若 `totalDays > 1.0`：
     - 未传 `overtime_confirmed = true` 或 `overtime_reason` 为空时，**服务端直接抛 `MACHINE_SHIFT_DAILY_EXCEED_ONE_DAY` 拒绝**；
     - 传 `overtime_confirmed = true` 且填写原因后方放行并在记录中保留原因供月结复核。
2. **确认与反确认**：
   - 草稿允许修改/删除；确认时再次复核单机同日总天数校验；确认后 `status = 10` 进入月结可选池。
   - **仅当 `status = 10` 且 `settlement_id IS NULL` 时**允许反确认回草稿或作废；一旦被某结算单占用 (`settlement_id IS NOT NULL`)，严禁修改/反确认/作废。
   - 一键保存并确认接口 `POST /erp/machine-shift/create-and-confirm`：对录完无需二次审的台班可一步进池。

### 3.2 机械月结生命周期（唯一过账点）

#### A. 创建 / 修改草稿（原子占用台班锁）
1. 选定 `supplier_id`、`period_ym`（如 `2026-11`）、`settle_date`，从待结算池查询 `erp_machine_shift`（`supplier_id = ? AND status = 10 AND settlement_id IS NULL`，支持跨项目或多项目勾选，也允许同一供应商按项目或按批次拆分出多张月结单）。
2. 勾选 `shiftIds[]`，并可增补若干 `ADJUST` 行（每条 `ADJUST` 必须填写 `project_id`、`amount != 0`、`description`）。
3. **原子抢占锁（防并发双结）**：
   - 计算所有要新增绑定的 `shiftIds`，统一按 `shift_id ASC` 排序加锁；
   - 执行条件更新：
     ```sql
     UPDATE erp_machine_shift
     SET settlement_id = #{settlementId}, updater = #{user}, update_time = now()
     WHERE id = #{shiftId} AND deleted = 0 AND status = 10 AND settlement_id IS NULL
       AND supplier_id = #{supplierId};
     ```
   - 更新影响行数必须等于 `1`，否则抛 `MACHINE_SHIFT_ALREADY_SETTLED` 或 `MACHINE_SHIFT_SUPPLIER_MISMATCH`，整个事务回滚。
   - 修改草稿移除旧台班时，反向释放 `UPDATE erp_machine_shift SET settlement_id = NULL WHERE id = #{oldShiftId} AND settlement_id = #{settlementId}`，并逻辑删除对应的旧草稿明细（或删后重建）。
4. 头表金额重算：
   - `shift_amount = SUM(SHIFT item.amount)`
   - `adjust_amount = SUM(ADJUST item.amount)`
   - `payable_amount = shift_amount + adjust_amount`（允许草稿暂存 `>= 0`，确认时严格要求 `> 0`）。
   - 若所有明细（含 `SHIFT` 与 `ADJUST`）的唯一 `project_id` 只有 1 个，则 `settlement.project_id = thatProjectId`；若跨多项目，则 `settlement.project_id = NULL`。

#### B. 确认月结（`confirm`，`0 -> 10`）— **核心过账点（按结算明细逐条写成本）**
1. 行锁结算单：`SELECT * FROM erp_machine_settlement WHERE id = #{id} AND deleted = 0 FOR UPDATE`；校验 `status == 0 (DRAFT)`，校验明细非空且 `payable_amount > 0`。
2. **项目成本过账（修复硬伤 #5：按结算明细 `item.id` 逐条写 `erp_project_cost`，禁止拿 `projectId` 冒充 `sourceItemId`）**：
   - 阶段一 `V33` 的 `uk_erp_project_cost_origin` 已包含 `project_id` 与 `posting_version`，无需拼装假 `sourceItemId`。
   - 遍历结算单下所有明细行 `ErpMachineSettlementItemDO item`（`SHIFT` 与 `ADJUST`）：
     - 若 `item.amount > 0`：调用 `ErpProjectCostService.addCost(...)`：
       - `projectId = item.projectId`
       - `costType = CostTypeEnum.MACHINE`
       - `costCodeId = 0L`
       - `sourceType = "MACHINE_SETTLEMENT"`
       - `sourceId = settlement.id`
       - **`sourceItemId = item.id`**（精确挂回每一条台班明细或调整明细！）
       - `postingVersion = 0`
       - `businessDate = settlement.settleDate`
       - `amount = item.amount`
       - `remark = "机械月结-" + settlement.no + "-" + (SHIFT ? "台班" : item.description)`
     - 若 `item.amount < 0`（如负向 `ADJUST` 停机扣款 `-500`）：调用阶段一 **`ErpProjectCostService.addOffsetCost(...)`**（传入正数 `amount = item.amount.abs()`，同样 `sourceItemId = item.id`，底层落库 `direction=-1, amount = -500`）。
   - 收益：① 成本台账按明细精准下钻至单台班/单条扣款与对应项目；② `SUM(cost.amount) === settlement.payable_amount` 恒等；③ 未来按单个项目反冲也无需猜测或冲突。
3. 更新 `erp_machine_settlement`：`status = 10 (CONFIRMED)`、`confirm_time = now()`、`confirmed_by = currentUser`。
4. **成为统一应付单据**：阶段一 `ErpPayableQueryService` 立即能查到本单（`bizType = MACHINE_SETTLEMENT`, `unpaidAmount = payable_amount - paid_amount`）。

#### C. 统一付款回写（对接阶段一 `ErpFinPaymentService` 与 `erp_fin_payment_item_project`）
- **状态流转**：`10 CONFIRMED` ⇄ `15 PARTIAL_PAID` ⇄ `20 PAID`。
- **付款前置校验**：只能付给 `status IN (10, 15)` 且 `payable_amount - paid_amount > 0` 且收款供应商匹配的结算单。
- **跨项目分摊自动落库**：统一付款过账时，若结算单跨越多个项目，`ErpFinPaymentService` 按结算单各项目的应付净额占比，自动向阶段一 **`erp_fin_payment_item_project`** 写入 `PROPORTIONAL` 分摊明细（单项目写 `EXACT`）；失败回退时同步清除/忽略，保障项目现金流精准统计。
- **过账回调 `applyPayment(settlementId, deltaAmount)`** / **作废回退 `reversePayment`**：行锁更新 `paid_amount` 与 `status`，**绝对禁止写 `erp_project_cost`**。
- **结算页“一步付款”快捷按钮**：同时具备 `erp:machine-settlement:pay` 与 `erp:payment:create` + `erp:payment:post` 时显示，调用 `ErpFinPaymentService.createAndPostPayment(...)`。

#### D. 作废月结（`void`，`10 -> 40`）
1. 加锁结算单，校验 `status == 10 (CONFIRMED)`、`paid_amount == 0`，且查询 `erp_fin_payment_item` 不存在 `biz_type='MACHINE_SETTLEMENT' AND biz_id = settlement.id AND deleted = 0` 且主单未作废(`status != 40`)的付款单（存在草稿/失败重试态付款也不允许先作废结算单，需先处理付款单）。
2. 释放占用台班与明细占坑锁：
   - `UPDATE erp_machine_settlement_item SET is_active = 0 WHERE settlement_id = #{id} AND deleted = 0`
   - `UPDATE erp_machine_shift SET settlement_id = NULL WHERE settlement_id = #{id} AND deleted = 0`（台班恢复 `status = 10` 待结算态，可被下次结算重新选取，或被反确认修改/作废）
3. 红冲项目成本：调用 `ErpProjectCostService.reverseCost("MACHINE_SETTLEMENT", settlement.id)`（所有按项目写入的正项和负向 `offset` 项统一生成反向红冲流水，项目合计归零）。
4. 更新结算单 `status = 40 (VOID)`。

### 3.3 并发与幂等加锁顺序规范

| 操作 | 加锁顺序 |
|---|---|
| 结算草稿创建/修改 | `settlement (FOR UPDATE)`（修改时）→ 按 `shift_id ASC` 条件更新锁定 `erp_machine_shift` |
| 结算确认 | `settlement (FOR UPDATE)` → 校验无重复台班占坑 → 写入 `erp_project_cost`（源键防重） |
| 结算作废 | `settlement (FOR UPDATE)` → 校验无有效付款 → 解锁 `settlement_item.is_active=0` + `shift.settlement_id=NULL` → `reverseCost` |
| 统一付款过账/作废 | 遵循阶段一多单顺序：按 `(biz_type, biz_id)` 升序锁源单（对机械即 `erp_machine_settlement FOR UPDATE`）→ 更新 `paid_amount` → 写资金台账口径 |

---

## 4. 后端模块与接口清单

### 4.1 包结构规划
`cn.iocoder.yudao.module.erp.construction` 下：
1. **新增 `machine` 子域**：
   - `dal/dataobject/machine/`: `ErpMachineDO`, `ErpMachineShiftDO`, `ErpMachineSettlementDO`, `ErpMachineSettlementItemDO`
   - `dal/mysql/machine/`: 对应 4 个 Mapper
   - `enums/`: `MachineStatusEnum`, `MachineOwnershipTypeEnum`, `MachineShiftStatusEnum`, `MachineSettlementStatusEnum`, `MachineSettlementItemTypeEnum`
   - `service/machine/`: `ErpMachineService(+Impl)`, `ErpMachineShiftService(+Impl)`, `ErpMachineSettlementService(+Impl)`
   - `controller/admin/machine/`: `ErpMachineController`, `ErpMachineShiftController`, `ErpMachineSettlementController` + 对应 `vo/`
2. **联动扩展现有模块**：
   - `enums/ContractTypeEnum.java` 新增 `LEASE("LEASE", "机械租赁")`；`ErpContractServiceImpl.validateParty` 增加 `LEASE -> SUPPLIER` 强校验；
   - `ErpFinReimburseServiceImpl` / `ReimburseItemSaveReqVO` / `ErpFinReimburseItemDO` 增加可选 `machineId` 及 `fuel_included`/`repair_included` 防双计校验（带 `allowIncludedOverride` 与原因覆盖）；
   - `ErpFinPaymentServiceImpl` 接入 `PaymentTypeEnum.MACHINE` 与 `PaymentItemBizTypeEnum.MACHINE_SETTLEMENT` 并写 `erp_fin_payment_item_project`。

### 4.2 单号前缀与错误码

1. **`ErpNoRedisDAO` 新增前缀**（已核实不冲突）：
   - `MACHINE_NO_PREFIX = "JX"`（机械档案）
   - `MACHINE_SHIFT_NO_PREFIX = "TB"`（机械台班）
   - `MACHINE_SETTLEMENT_NO_PREFIX = "JXJS"`（机械月结）

2. **错误码区间（接续 `construction/enums/ErrorCodeConstants.java`）**：

| 区间 | 范围 | 示例错误码 |
|---|---|---|
| 机械档案 | `1-031-100-000` ~ `1-031-100-099` | `MACHINE_NOT_EXISTS`、`_DISABLED`、`_HAS_SHIFT_REFERENCE`、`_OWNERSHIP_SUPPLIER_MISMATCH` |
| 机械台班 | `1-031-101-000` ~ `1-031-101-099` | `MACHINE_SHIFT_NOT_EXISTS`、`_OWNED_NOT_ALLOWED`、`_STATUS_INVALID`、`_ALREADY_SETTLED`、`_DAYS_INVALID`、`_DAILY_EXCEED_ONE_DAY`、`_CONTRACT_MISMATCH` |
| 机械月结 | `1-031-102-000` ~ `1-031-102-099` | `MACHINE_SETTLEMENT_NOT_EXISTS`、`_STATUS_INVALID`、`_ITEMS_EMPTY`、`_PAYABLE_NOT_POSITIVE`、`_SUPPLIER_MISMATCH`、`_ALREADY_PAID_CANNOT_VOID`、`_OVER_PAID` |
| 报销机械冲突 | 复用 `1-031-050-*` 扩展 | `REIMBURSE_MACHINE_COST_INCLUDED_CONFLICT`（含油/含修双计提醒拦截） |

### 4.3 REST API 设计

#### 1. 机械档案 `/erp/machine`
| 方法与路径 | 说明 | 权限标识 |
|---|---|---|
| `GET /erp/machine/page` | 分页查询（编码/名称/车牌/权属/供应商/含油含修/状态） | `erp:machine:query` |
| `GET /erp/machine/simple-list` | 启用机械下拉（支持按 `ownershipType` 过滤：台班选 `LEASED`，报销全选含 `OWNED`；附带 `fuelIncluded`/`repairIncluded` 标志） | `erp:machine:query` |
| `GET /erp/machine/get` | 详情 | `erp:machine:query` |
| `POST /erp/machine/create` | 新增机械 | `erp:machine:create` |
| `PUT /erp/machine/update` | 修改机械（**不影响历史台班单价与供应商快照**；已被台班引用禁止改 `ownershipType`） | `erp:machine:update` |
| `PUT /erp/machine/update-status` | 启用 / 停用切换 | `erp:machine:update` |
| `DELETE /erp/machine/delete` | 删除（已被台班或报销引用则禁止删除，提示改用停用） | `erp:machine:delete` |
| `GET /erp/machine/cost-summary` | 按单台机械全口径成本统计（月结租金 + 油修报销 + 首行「未指定机械公共油修」） | `erp:machine:query` |

#### 2. 机械台班 `/erp/machine-shift`
| 方法与路径 | 说明 | 权限标识 |
|---|---|---|
| `GET /erp/machine-shift/page` | 分页查询（项目/供应商/机械/日期区间/月份/状态/是否已结） | `erp:machine-shift:query` |
| `GET /erp/machine-shift/unsettle-list` | 待结算台班池（按 `supplierId` + 可选 `projectId`/`periodYm` 查询 `status=10 AND settlement_id IS NULL`） | `erp:machine-shift:query` |
| `GET /erp/machine-shift/get` | 详情 | `erp:machine-shift:query` |
| `POST /erp/machine-shift/create` | 单条创建草稿 | `erp:machine-shift:create` |
| `POST /erp/machine-shift/batch-create` | **批量录入台班**（工地周报/月底补录高频；单机超 1 天须含确认原因） | `erp:machine-shift:create` |
| `POST /erp/machine-shift/create-and-confirm` | 一步保存并确认 | `erp:machine-shift:create` + `:confirm` |
| `PUT /erp/machine-shift/update` | 修改草稿 | `erp:machine-shift:update` |
| `DELETE /erp/machine-shift/delete` | 删除草稿 | `erp:machine-shift:delete` |
| `POST /erp/machine-shift/confirm` | 确认（支持批量 ID） | `erp:machine-shift:confirm` |
| `POST /erp/machine-shift/unconfirm` | 反确认回草稿（仅未结算允许） | `erp:machine-shift:confirm` |
| `POST /erp/machine-shift/void` | 作废（仅未结算允许） | `erp:machine-shift:void` |

#### 3. 机械月度结算 `/erp/machine-settlement`
| 方法与路径 | 说明 | 权限标识 |
|---|---|---|
| `GET /erp/machine-settlement/page` | 分页查询（单号/供应商/项目/月份/状态） | `erp:machine-settlement:query` |
| `GET /erp/machine-settlement/get` | 详情（含台班明细、调整明细、关联付款记录列表） | `erp:machine-settlement:query` |
| `GET /erp/machine-settlement/list-items` | 明细行与按项目汇总成本分布 | `erp:machine-settlement:query` |
| `POST /erp/machine-settlement/create` | 创建月结草稿（选台班 + 加调整行，原子锁台班） | `erp:machine-settlement:create` |
| `PUT /erp/machine-settlement/update` | 修改草稿（增减台班与调整行，差量锁/释放台班） | `erp:machine-settlement:update` |
| `DELETE /erp/machine-settlement/delete` | 删除草稿（释放全部已占台班） | `erp:machine-settlement:delete` |
| `POST /erp/machine-settlement/confirm` | 确认过账（逐明细写 `MACHINE` 成本 + 开放应付） | `erp:machine-settlement:confirm` |
| `POST /erp/machine-settlement/void` | 作废红冲（校验 `paid_amount=0`，释放台班 + 红冲成本） | `erp:machine-settlement:void` |

> 与阶段一统一应付/付款对接：阶段一 `ErpPayableQueryService` 在本阶段实现 `MACHINE_SETTLEMENT` 查询分支；`ErpFinPaymentService` 的 `bizType = MACHINE_SETTLEMENT` 处理器注入 `ErpMachineSettlementService` 并写入 `erp_fin_payment_item_project`，形成闭环。

---

## 5. 菜单、权限与前端页面设计

### 5.1 菜单与权限脚本（`V36__erp_machine_lease_menus.sql`）

占用菜单号段 `31550–31599`（授权给 `role_id IN (1, 300)`，使用 `COALESCE(MAX(id), 0) + ROW_NUMBER()` 幂等插入 `system_role_menu`）：

| Menu ID | Parent ID | 名称 | Type | Permission / Path | Component |
|---|---|---|---|---|---|
| `31550` | `597` | 机械租赁 | 1 目录 | `machine` (sort 50, icon `ep:van`) | `''` |
| `31551` | `31550` | 机械目录 | 2 菜单 | `erp:machine:query` / `catalog` | `erp/construction/machine/catalog/index` |
| `31552` | `31550` | 台班记录 | 2 菜单 | `erp:machine-shift:query` / `shift` | `erp/construction/machine/shift/index` |
| `31553` | `31550` | 机械月结 | 2 菜单 | `erp:machine-settlement:query` / `settlement` | `erp/construction/machine/settlement/index` |
| `31560–31562` | `31551` | 新增/修改/删除 | 3 按钮 | `erp:machine:{create,update,delete}` | — |
| `31563–31567` | `31552` | 新增/修改/删除/确认/作废 | 3 按钮 | `erp:machine-shift:{create,update,delete,confirm,void}` | — |
| `31568–31573` | `31553` | 新增/修改/删除/确认/作废/付款 | 3 按钮 | `erp:machine-settlement:{create,update,delete,confirm,void,pay}` | — |

### 5.2 前端页面交互设计

1. **`views/erp/construction/machine/catalog/index.vue`（机械目录）**：
   - 标准筛选 + 表格（编码、名称、规格、权属`外租/自有`、默认供应商、日租、含油/含修徽章、状态、单机总花费预览与操作）。
   - 弹窗选择 `OWNED 自有` 时自动隐藏并置空供应商与日租、`fuelIncluded`/`repairIncluded`；选 `LEASED 外租` 时供应商必填。
2. **`views/erp/construction/machine/shift/index.vue`（台班记录）**：
   - 机械下拉仅列启用且 `ownershipType = 'LEASED'` 的外租机械；表格显示“结算状态”徽章（未结算 / 已关联 `JXJS...`）。
   - **批量录入抽屉**：当检测到同机同日累计 `shift_days > 1` 时，自动弹出「加班/换班确认框」要求勾选确认并填写原因，否则禁用提交且后端双重拦截；当天日租支持手改（注明不改档案）。
3. **`views/erp/construction/machine/settlement/index.vue`（机械月结）**：
   - 列表支持同供应商同月多张结算单管理，展示供应商、月份、归属项目（多项目显示“跨项目(N个)”+ Hover 展开）、应付/已付/未付、状态、操作。
   - **新建/编辑弹窗**：上区待结算台班池勾选 + 下区调整项增删（明确提示若净扣减后须 `> 0`，纯扣款顺延下月或走收支总账退赔）；底栏预览按项目分组金额与明细成本清单。
   - 操作按钮：**确认过账**、**作废红冲**（仅未付款）、**立即付款**（调用阶段一统一付款弹窗组件 `bizType='MACHINE_SETTLEMENT'`）。
4. **报销页面联动（`views/erp/construction/finance/reimburse/index.vue`）**：
   - 明细选择 `MACHINE_FUEL` / `MACHINE_REPAIR` 时显露「关联机械」下拉（支持选全部启用机械，或显式选「公共/未指定机械」）；
   - 所选外租机械 `fuel_included = true` 或 `repair_included = true` 时，弹出冲突确认框并采集覆盖原因后再提交。

---

## 6. 验收测试用例清单

1. **台班不过账与自有机械隔离测试**：自有机械 `OWNED` 建档成功（`supplier_id = NULL`）且被禁止录台班；外租台班新建确认 3 条后，`erp_project_cost`、统一应付、资金流水均 **无新增**。
2. **单机同日超 `1` 天硬校验测试**：同机同日录入 A 项目 `0.6` 天后，再录入 B 项目 `0.6` 天（累计 `1.2 > 1`）不传确认原因被服务端 `MACHINE_SHIFT_DAILY_EXCEED_ONE_DAY` 拒绝；传 `overtimeConfirmed=true` 与原因后放行并保留留痕。
3. **跨项目按明细逐条入成本 + 负调整测试**：同一供应商跨项目 A（台班明细 `+5000`）与项目 B（调整扣款 `-500`）生成月结单 `payable_amount = 4500`；确认后 `erp_project_cost` 生成**对应 `source_item_id = item.id` 的两条明细分录**：项目 A `+5000`（正）、项目 B `-500`（`direction=-1`），可下钻至原结算明细。
4. **含油含修防双计与公共油修兜底汇总**：对 `fuel_included = true` 的挖机报销 `MACHINE_FUEL`，默认被拦截，确认覆盖后落库；另有一笔 `machine_id = NULL` 公共油修；按单台统计报表列出各单机 + 首行「未指定机械公共油修」，合计精确等于项目 `MACHINE` 总成本。
5. **同供应商同月多单与并发防双结测试**：允许同一供应商同月就项目 A 与项目 B 分别创建两张月结单；并发抢占同一 `shift_id` 时仅 1 单成功；部分付款与作废拦截/退回重审按期生效。
6. **租赁合同枚举与校验联调**：新增 `LEASE` 类型合同必须选 `SUPPLIER` 且存在校验通过，`OWNER`/`CUSTOMER` 被拒绝。
