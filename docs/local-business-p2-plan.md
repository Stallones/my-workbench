# 本地乙方施工业务 P2「甲方财务」实施设计

日期：2026-11-18
范围：P2 甲方财务（BOQ、月度计量、应收、甲方收款/核销、质保金、付款计划、对账、账龄）
依据：
- `docs/local-business-p0-plan.md` §2.1 约定、§3 菜单/权限/字典、§4 设计、§7 金用例、§10 P2-P5 衔接
- `docs/local-business-blueprint.md` §2.6 甲方支付/应收、§3.4 进度→计量→应收→收款、§6 P2 范围、§7.1 已确认口径
- 现有实现：`V11__workbench_project_core.sql`、`V13__workbench_finance.sql`、`yudao-module-workbench`、`views/workbench/finance/*`

本文是设计文档，不包含 Java/Vue 实现代码；DDL、SQL 形状可直接落地。除 `workbench_contract` 增加 1 个账期列外，不修改既有表；不改 ERP 源码；不新增 tenant_id/dept_id/外键。

---

## 0. 结论与总口径

### 0.1 批次结论

| 批次 | 主题 | 交付物 | 验收口径 |
|---|---|---|---|
| **P2a** | BOQ + 月度计量 + 应收 + 质保金底座 | `V18` 13 张表与字典、`V19` P2a 菜单；BOQ/计量/应收/质保金台账与当月比率后端 + 页面 | 能完成「合同→BOQ→计量申报→审定→生成应收→质保金累计」；BOQ 不超量；计量按合同+期间唯一；质保金按月比率快照 |
| **P2b** | 甲方收款/核销 + 质保金释放/调整 + 付款计划 + 对账 + 账龄 | `V20` P2b 菜单；收款/核销、质保金释放/调整/结算、付款计划、对账、账龄、资金台账接入 | 能完成「应收→收款→核销→对账→账龄」；现金收款进台账、非现金不进；质保金可释放/多退少补；对账确认锁定；账龄分桶 + 质保金单列 |

### 0.2 关键公式与字段口径

| 口径 | 公式/取值 |
|---|---|
| BOQ 金额 | `amount = quantity × unit_price` |
| 计量申报金额 | `declared_amount = Σ item.declared_amount`，`declared_amount = declared_quantity × unit_price` |
| 计量审定金额 | `approved_amount = Σ item.approved_amount`，`approved_amount <= declared_amount`；单行 `approved_quantity <= declared_quantity` |
| 扣款合计 | `deduction_amount = deduct_advance + deduct_material + deduct_retention + deduct_penalty + deduct_other` |
| 计量净额 | `net_amount = approved_amount - deduction_amount`，且 `net_amount >= 0` |
| 当月质保金扣款 | `deduct_retention_amount = approved_amount × monthly_retention_rate`，6 位小数 HALF_UP；`monthly_retention_rate` 在提交时从 `workbench_fin_retention_rate(period_ym)` 快照，缺省回退合同 `retention_rate` |
| 竣工质保金目标 | `target_amount = final_settlement_amount × contract.retention_rate` |
| 质保金余额 | `balance_amount = retained_amount + adjusted_amount - released_amount`，不得为负 |
| 应收未收 | `unreceived_amount = amount - received_amount`，不得为负 |
| 收款未分配 | `unallocated_amount = amount - allocated_amount`，不得为负 |
| 对账期末 | `closing_balance = opening_balance + Σ(direction × our_amount)` |
| 对账差异 | 行 `difference_amount = our_amount - their_amount`；表头差异为非备注行差异合计 |
| 账龄 | 按 `due_date` 与查询基准日分桶：未到期 / 0-30 / 31-60 / 61-90 / 91-180 / 180+ |
| 资金台账 | 期初 + ERP 已审核收款 - ERP 已审核付款 + workbench 已过账**现金**收款 - workbench 已过账付款 |

### 0.3 统一约定（沿用 P0/P1）

- 表前缀 `workbench_`，财务子域 `workbench_fin_`。
- 每表：`id int8` + BaseDO 五列 `creator/create_time/updater/update_time/deleted`；`deleted int2 NOT NULL DEFAULT 0`。
- 每表一个序列 `workbench_<表名>_seq`，与 DO 的 `@KeySequence` 逐字一致；`id` 不写 `DEFAULT nextval(...)`，由 MyBatis-Plus 取号。
- 金额 `numeric(24,6)`；比率 `numeric(9,6)`，存小数（5% 存 `0.05`）。
- 无 `tenant_id`、无 `dept_id`、无外键；唯一性用部分唯一索引 + Service 校验。
- 逻辑删除；已审定/已过账单据不物理删除，用状态/反向分录。
- 状态类用 `int2` + Java 枚举（`ArrayValuable`）；用户可选分类用 `varchar(32)` + 字典。
- 所有金额计算统一 6 位小数、`RoundingMode.HALF_UP`；前端展示 2 位。
- 单据事件一律写 `workbench_document_event`（同事务）。

---

## 1. 范围与拆分

### 1.1 P2a：BOQ + 月度计量 + 应收 + 质保金底座

**交付物**

1. 迁移 `V18__workbench_owner_finance.sql`
   - 13 张表、13 个序列、索引、表注释；
   - `workbench_contract` 增加 `payment_days int4 NOT NULL DEFAULT 30`；
   - 18 个字典类型、65 条字典数据（见 §5.5）。
2. 迁移 `V19__workbench_owner_finance_menus.sql`
   - 31002（BOQ，挂 31000 项目下）；
   - 31040 甲方结算目录 + 31041 月度计量、31042 应收台账、31044 质保金；
   - 对应按钮 18 个；role 1/300 授权各 23 条。
3. 后端
   - 枚举：BOQ 状态、计量状态、应收来源/状态、质保金类型/状态、质保金单据状态、当月比率状态；
   - BOQ：CRUD、按合同取清单（只取叶子/启用项）、累计计量与剩余量控制；
   - 月度计量：草稿 CRUD、提交、审定、作废；明细按 BOQ 行；申报/审定数量、单价快照、扣款分列、净额；
   - 应收：自动生成（来源 MEASUREMENT/RETAINAGE）、手工创建（SETTLEMENT/ADVANCE/OPENING/OTHER）、分页/详情/作废；
   - 质保金：当月比率维护、按合同台账自动建账/累计、按合同查询；
   - 单据事件扩展。
4. 前端
   - BOQ 页面（`workbench/finance/boq`）；
   - 月度计量页面（`workbench/finance/measurement`），含明细编辑与审定弹窗；
   - 应收台账页面（`workbench/finance/receivable`）；
   - 质保金页面（`workbench/finance/retention`），P2a 只开放「台账」「当月比率」两个页签；
   - API/常量：`api/workbench/owner-finance/index.ts`、`views/workbench/finance/owner-constants.ts`。
5. 测试
   - 单元测试覆盖 BOQ 超量、计量状态机、扣款/净额、质保金快照、应收自动生成/作废；
   - 迁移与菜单 SQL 校验。

**P2a 验收口径**

- 同一合同+期间仅一张有效计量单（作废后可重开）；
- 计量行单价只能来自 BOQ 快照，不能手改；
- BOQ 累计计量数量不得超过清单数量；
- 审定后自动生成 1 张应收，金额 = 计量净额；重复审定不重复生成；
- 计量扣质保金按当月全局比率，跨月比率可不同，历史不回溯；
- 质保金台账按合同累计已扣、余额可追溯；
- 页面无 404，权限按钮可见性正确。

### 1.2 P2b：甲方收款/核销 + 质保金释放/调整 + 付款计划 + 对账 + 账龄

**交付物**

1. 迁移 `V20__workbench_owner_finance_menus_p2b.sql`
   - 31043 甲方收款、31045 付款计划、31046 甲方对账、31047 应收账龄；
   - 补齐质保金释放/调整按钮；
   - 对应按钮 24 个；role 1/300 授权各 28 条。
2. 后端
   - 甲方收款：草稿 CRUD、过账、作废、现金/非现金校验、预收未分配；
   - 收款核销：一张收款分多张应收、一张应收多次收款、金额上限、行锁、分配明细；
   - 质保金：释放审批、调整审批、竣工结算多退少补；
   - 付款计划：合同节点 CRUD、生成应收、与应收到期日联动；
   - 对账：期间生成明细、双方金额/差异、确认锁定、作废；
   - 账龄：按 due_date 分桶，质保金单列；
   - 资金台账：`workbenchReceiptAmount` 接入现金收款。
3. 前端
   - 甲方收款页面（`workbench/finance/owner-receipt`），含核销明细/分配弹窗；
   - 质保金页面补齐「释放」「调整」页签与结算确认；
   - 付款计划页面（`workbench/finance/payment-plan`）；
   - 对账页面（`workbench/finance/reconciliation`）；
   - 账龄页面（`workbench/finance/receivable-aging`）；
   - 资金流水页面增加「项目收款」展示。
4. 测试
   - 核销多对多、超付、重复、并发、作废反冲；
   - 质保金释放/调整/多退少补；
   - 对账确认锁定与下期调整；
   - 账龄分桶边界；
   - 资金台账现金/非现金口径。

**P2b 验收口径**

- 一张收款可核销多张应收，一张应收可被多次收款；任何时刻 `received_amount <= amount`；
- 现金收款必须填账户并计入台账；非现金不填账户且不计台账，但仍可核销应收；
- 预收可先过账后分配，未分配余额可查；
- 质保金释放生成来源 RETAINAGE 的应收，释放不得超过余额；
- 竣工结算目标 = 最终结算额 × 合同最终比例，差额多退少补；
- 对账确认后不可改历史，差异用下期调整行处理；
- 账龄按 due_date 分桶，质保金余额单列；
- 资金台账 `workbenchReceiptAmount` 只含已过账 CASH 收款。

### 1.3 本批不做（明确出界）

- 发票/开票/红字发票（P5，`workbench_fin_invoice`）；对账明细保留 INVOICE 类型但 P2 不生成。
- 多层分包结算（P5）；分包合同仍复用 `workbench_contract`。
- 期初导入批次表（`workbench_fin_opening_import`）；P2 的 OPENING 应收手工建单，批量导入后续补。
- 变更单/签证调整 BOQ（P4）；P2 通过编辑 BOQ 或新增 BOQ 行处理合同外，需人工控制。
- 预付款台账自动核销（P2 只手工录入 `deduct_advance_amount`）。
- 年龄物化表、账户余额表（均不建）。
- 银行代发、承兑贴现、票据台账、移动端。
- 项目级数据权限（沿用 P1 决策：单用户/小团队，菜单与角色授权为主）。

### 1.4 依赖

- P0：项目/合同/`workbench_document_event`/`workbench_fin_attachment`。
- P1：付款台账口径、`WorkbenchNoRedisDAO`、`WorkbenchErpAdapter`、`WorkbenchFinAccountOpening`。
- P2a 是 P2b 的硬前置：P2b 的收款核销依赖应收，质保金释放依赖质保金台账，对账依赖应收/收款，账龄依赖应收。

---

## 2. 数据模型

### 2.1 表清单（13 张）

| 组 | 表 | 序列 | 用途 |
|---|---|---|---|
| BOQ | `workbench_boq_item` | `workbench_boq_item_seq` | 甲方合同清单项（支持 parent_id 层级） |
| 计量 | `workbench_fin_measurement` | `workbench_fin_measurement_seq` | 月度计量/报量单头 |
| 计量 | `workbench_fin_measurement_item` | `workbench_fin_measurement_item_seq` | 计量明细（BOQ 行、申报/审定数量、单价快照） |
| 应收 | `workbench_fin_receivable` | `workbench_fin_receivable_seq` | 应收台账 |
| 收款 | `workbench_fin_owner_receipt` | `workbench_fin_owner_receipt_seq` | 甲方收款单 |
| 收款 | `workbench_fin_receipt_allocation` | `workbench_fin_receipt_allocation_seq` | 收款→应收核销明细 |
| 质保金 | `workbench_fin_retention` | `workbench_fin_retention_seq` | 按合同质保金台账 |
| 质保金 | `workbench_fin_retention_release` | `workbench_fin_retention_release_seq` | 质保金释放单 |
| 质保金 | `workbench_fin_retention_rate` | `workbench_fin_retention_rate_seq` | 当月全局质保金比率 |
| 质保金 | `workbench_fin_retention_adjustment` | `workbench_fin_retention_adjustment_seq` | 质保金调整（竣工多退少补/手工） |
| 计划 | `workbench_fin_payment_plan` | `workbench_fin_payment_plan_seq` | 合同收付款节点计划 |
| 对账 | `workbench_fin_reconciliation` | `workbench_fin_reconciliation_seq` | 甲方对账单头 |
| 对账 | `workbench_fin_reconciliation_item` | `workbench_fin_reconciliation_item_seq` | 对账明细（本期发生/双方金额/差异） |

### 2.2 关系与数据流

```text
workbench_contract (OWNER/SUPPLEMENT, status=10)
  └─ workbench_boq_item
        └─ workbench_fin_measurement_item ── workbench_fin_measurement
                                                   │ approve
                                                   ├─ workbench_fin_receivable (source=MEASUREMENT)
                                                   └─ workbench_fin_retention (retained += 扣款)

workbench_fin_owner_receipt ── workbench_fin_receipt_allocation ── workbench_fin_receivable
                                                                    ▲
workbench_fin_retention_release ────────────────────────────────────┘ (source=RETAINAGE)
workbench_fin_retention_adjustment ── workbench_fin_retention
workbench_fin_payment_plan ── 影响 receivable.due_date / 可生成应收
workbench_fin_reconciliation(_item) ── 汇总 receivable/owner_receipt/adjustment
```

### 2.3 表拆分/合并说明

以 plan §10 为基线，保持 13 张表，不额外拆表：

- **对账调整不建 `workbench_fin_reconciliation_adjustment`**：确认后的差异用「下期对账的 `biz_type=ADJUSTMENT` 明细」表达，历史行不改；这样既满足“调整不改历史”，也与 plan §10 的 `reconciliation(_item)` 基线一致。若未来需要独立审批的往来调整单，再在 P5 评估拆表。
- **账龄不建物理表**：按 `workbench_fin_receivable.due_date` 实时聚合；质保金余额从 `workbench_fin_retention` 单列，不进入账龄桶。
- **期初应收不建导入表**：用 `source_type=OPENING` 的应收手工建单；批量导入属于后续批次。
- **发票不建表**：P5；对账明细 `biz_type=INVOICE` 预留。
- **质保金比率不挂在合同**：月度预扣用全局 `workbench_fin_retention_rate(period_ym, rate)`；合同 `retention_rate` 只作竣工最终目标。两者分离是用户已确认口径（D-106）。
- **质保金释放/调整独立成单**：需要审批/签认与审计链，不能只改台账数字。

### 2.4 DDL（V18）

```sql
-- =============================================================================
-- V18: workbench 甲方财务（P2）
-- 依据：docs/local-business-p2-plan.md §2.4
-- 约定：每表一个序列、id 不写 DEFAULT、BaseDO 五列、无 tenant_id/外键；
--       金额 numeric(24,6)；比率 numeric(9,6)；唯一索引均为 partial（deleted=0）。
-- =============================================================================

-- ----------------------------
-- workbench_contract 补充列：账期天数
-- 说明：payment_terms 是文本，无法计算到期日；用 payment_days 作为兜底。
-- ----------------------------
ALTER TABLE workbench_contract ADD COLUMN IF NOT EXISTS payment_days int4 NOT NULL DEFAULT 30;
COMMENT ON COLUMN workbench_contract.payment_days IS '付款账期天数（应收到期日兜底 = 计量日 + payment_days）';

-- ----------------------------
-- workbench_boq_item（BOQ 清单项）
-- status: 0 启用 / 20 停用；parent_id=0 表示根；仅叶子行可计量。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_boq_item_seq START 1;
CREATE TABLE workbench_boq_item (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  project_id int8 NOT NULL,
  contract_id int8 NOT NULL,
  parent_id int8 NOT NULL DEFAULT 0,
  item_code varchar(64) NOT NULL,
  item_name varchar(255) NOT NULL,
  wbs_code varchar(64) NULL,
  unit varchar(32) NULL,
  quantity numeric(24,6) NOT NULL DEFAULT 0,
  unit_price numeric(24,6) NOT NULL DEFAULT 0,
  amount numeric(24,6) NOT NULL DEFAULT 0,
  measured_quantity numeric(24,6) NOT NULL DEFAULT 0,
  measured_amount numeric(24,6) NOT NULL DEFAULT 0,
  status int2 NOT NULL DEFAULT 0,
  sort int4 NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_boq_item ADD CONSTRAINT pk_workbench_boq_item PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_boq_item_no ON workbench_boq_item (no) WHERE deleted = 0;
CREATE UNIQUE INDEX uk_workbench_boq_item_code ON workbench_boq_item (contract_id, item_code) WHERE deleted = 0;
CREATE INDEX idx_workbench_boq_item_01 ON workbench_boq_item (project_id);
CREATE INDEX idx_workbench_boq_item_02 ON workbench_boq_item (contract_id);
CREATE INDEX idx_workbench_boq_item_03 ON workbench_boq_item (parent_id);
CREATE INDEX idx_workbench_boq_item_04 ON workbench_boq_item (status);
COMMENT ON TABLE workbench_boq_item IS 'BOQ 清单项（甲方合同清单，parent_id 支持分部分项层级）';

-- ----------------------------
-- workbench_fin_measurement（月度计量单头）
-- status: 0 草稿 / 10 已申报 / 20 已审定 / 40 已作废。
-- 扣款分列；net_amount = approved_amount - deduction_amount。
-- monthly_retention_rate 在提交时快照（小数）。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_fin_measurement_seq START 1;
CREATE TABLE workbench_fin_measurement (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  project_id int8 NOT NULL,
  contract_id int8 NOT NULL,
  period_ym varchar(7) NOT NULL,
  measure_date date NOT NULL,
  declared_amount numeric(24,6) NOT NULL DEFAULT 0,
  approved_amount numeric(24,6) NOT NULL DEFAULT 0,
  deduct_advance_amount numeric(24,6) NOT NULL DEFAULT 0,
  deduct_material_amount numeric(24,6) NOT NULL DEFAULT 0,
  deduct_retention_amount numeric(24,6) NOT NULL DEFAULT 0,
  deduct_penalty_amount numeric(24,6) NOT NULL DEFAULT 0,
  deduct_other_amount numeric(24,6) NOT NULL DEFAULT 0,
  deduction_amount numeric(24,6) NOT NULL DEFAULT 0,
  net_amount numeric(24,6) NOT NULL DEFAULT 0,
  monthly_retention_rate numeric(9,6) NOT NULL DEFAULT 0,
  payment_plan_id int8 NULL,
  receivable_id int8 NULL,
  status int2 NOT NULL DEFAULT 0,
  submit_time timestamp NULL,
  approve_time timestamp NULL,
  approved_by int8 NULL,
  approve_remark varchar(500) NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_fin_measurement ADD CONSTRAINT pk_workbench_fin_measurement PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_fin_measurement_no ON workbench_fin_measurement (no) WHERE deleted = 0;
CREATE UNIQUE INDEX uk_workbench_fin_measurement_period ON workbench_fin_measurement
  (contract_id, period_ym) WHERE deleted = 0 AND status <> 40;
CREATE INDEX idx_workbench_fin_measurement_01 ON workbench_fin_measurement (project_id);
CREATE INDEX idx_workbench_fin_measurement_02 ON workbench_fin_measurement (contract_id);
CREATE INDEX idx_workbench_fin_measurement_03 ON workbench_fin_measurement (period_ym);
CREATE INDEX idx_workbench_fin_measurement_04 ON workbench_fin_measurement (status);
CREATE INDEX idx_workbench_fin_measurement_05 ON workbench_fin_measurement (project_id, period_ym);
COMMENT ON TABLE workbench_fin_measurement IS '月度计量/报量单头（扣款分列，审定生成应收）';

-- ----------------------------
-- workbench_fin_measurement_item（计量明细）
-- 单价为 BOQ 快照；申报/审定数量、金额分行保存。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_fin_measurement_item_seq START 1;
CREATE TABLE workbench_fin_measurement_item (
  id int8 NOT NULL,
  measurement_id int8 NOT NULL,
  project_id int8 NOT NULL,
  boq_item_id int8 NOT NULL,
  item_code varchar(64) NOT NULL,
  item_name varchar(255) NOT NULL,
  wbs_code varchar(64) NULL,
  unit varchar(32) NULL,
  declared_quantity numeric(24,6) NOT NULL DEFAULT 0,
  approved_quantity numeric(24,6) NOT NULL DEFAULT 0,
  unit_price numeric(24,6) NOT NULL DEFAULT 0,
  declared_amount numeric(24,6) NOT NULL DEFAULT 0,
  approved_amount numeric(24,6) NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_fin_measurement_item ADD CONSTRAINT pk_workbench_fin_measurement_item PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_fin_measurement_item ON workbench_fin_measurement_item
  (measurement_id, boq_item_id) WHERE deleted = 0;
CREATE INDEX idx_workbench_fin_measurement_item_01 ON workbench_fin_measurement_item (measurement_id);
CREATE INDEX idx_workbench_fin_measurement_item_02 ON workbench_fin_measurement_item (boq_item_id);
CREATE INDEX idx_workbench_fin_measurement_item_03 ON workbench_fin_measurement_item (project_id);
COMMENT ON TABLE workbench_fin_measurement_item IS '月度计量明细（BOQ 行、单价快照、申报/审定数量）';

-- ----------------------------
-- workbench_fin_receivable（应收台账）
-- source_type: MEASUREMENT/SETTLEMENT/RETAINAGE/ADVANCE/OPENING/OTHER
-- status: 0 待收款 / 10 部分收款 / 20 已收清 / 40 已作废
-- due_date_source: PLAN/TERMS/MANUAL
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_fin_receivable_seq START 1;
CREATE TABLE workbench_fin_receivable (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  project_id int8 NOT NULL,
  contract_id int8 NOT NULL,
  customer_id int8 NULL,
  source_type varchar(32) NOT NULL,
  source_id int8 NULL,
  source_no varchar(64) NULL,
  receivable_date date NOT NULL,
  due_date date NOT NULL,
  due_date_source varchar(16) NOT NULL DEFAULT 'TERMS',
  payment_plan_id int8 NULL,
  amount numeric(24,6) NOT NULL DEFAULT 0,
  received_amount numeric(24,6) NOT NULL DEFAULT 0,
  unreceived_amount numeric(24,6) NOT NULL DEFAULT 0,
  status int2 NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_fin_receivable ADD CONSTRAINT pk_workbench_fin_receivable PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_fin_receivable_no ON workbench_fin_receivable (no) WHERE deleted = 0;
CREATE UNIQUE INDEX uk_workbench_fin_receivable_source ON workbench_fin_receivable
  (source_type, source_id) WHERE deleted = 0 AND source_id IS NOT NULL AND status <> 40;
CREATE INDEX idx_workbench_fin_receivable_01 ON workbench_fin_receivable (project_id);
CREATE INDEX idx_workbench_fin_receivable_02 ON workbench_fin_receivable (contract_id);
CREATE INDEX idx_workbench_fin_receivable_03 ON workbench_fin_receivable (status);
CREATE INDEX idx_workbench_fin_receivable_04 ON workbench_fin_receivable (due_date);
CREATE INDEX idx_workbench_fin_receivable_05 ON workbench_fin_receivable (project_id, status, due_date);
CREATE INDEX idx_workbench_fin_receivable_06 ON workbench_fin_receivable (payment_plan_id);
CREATE INDEX idx_workbench_fin_receivable_07 ON workbench_fin_receivable (customer_id);
COMMENT ON TABLE workbench_fin_receivable IS '应收台账（来源计量/结算/质保金/预付/期初/其他）';

-- ----------------------------
-- workbench_fin_owner_receipt（甲方收款）
-- receipt_type: ADVANCE/PROGRESS/SETTLEMENT/RETENTION/OTHER
-- settlement_type: CASH/OWNER_DIRECT_PAY/ACCEPTANCE_BILL/MATERIAL_OFFSET/OTHER
-- status: 0 草稿 / 10 已过账 / 40 已作废
-- 现金必须 account_id；非现金 account_id 必须为空。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_fin_owner_receipt_seq START 1;
CREATE TABLE workbench_fin_owner_receipt (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  project_id int8 NOT NULL,
  contract_id int8 NULL,
  customer_id int8 NULL,
  receipt_type varchar(32) NOT NULL,
  settlement_type varchar(32) NOT NULL DEFAULT 'CASH',
  account_id int8 NULL,
  receipt_date date NOT NULL,
  amount numeric(24,6) NOT NULL DEFAULT 0,
  allocated_amount numeric(24,6) NOT NULL DEFAULT 0,
  unallocated_amount numeric(24,6) NOT NULL DEFAULT 0,
  bank_txn_no varchar(64) NULL,
  status int2 NOT NULL DEFAULT 0,
  posted_time timestamp NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_fin_owner_receipt ADD CONSTRAINT pk_workbench_fin_owner_receipt PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_fin_owner_receipt_no ON workbench_fin_owner_receipt (no) WHERE deleted = 0;
CREATE INDEX idx_workbench_fin_owner_receipt_01 ON workbench_fin_owner_receipt (project_id);
CREATE INDEX idx_workbench_fin_owner_receipt_02 ON workbench_fin_owner_receipt (contract_id);
CREATE INDEX idx_workbench_fin_owner_receipt_03 ON workbench_fin_owner_receipt (account_id, receipt_date);
CREATE INDEX idx_workbench_fin_owner_receipt_04 ON workbench_fin_owner_receipt (status);
CREATE INDEX idx_workbench_fin_owner_receipt_05 ON workbench_fin_owner_receipt (receipt_type);
CREATE INDEX idx_workbench_fin_owner_receipt_06 ON workbench_fin_owner_receipt (customer_id);
COMMENT ON TABLE workbench_fin_owner_receipt IS '甲方收款（现金/甲方直付/承兑/材料抵扣/其他）';

-- ----------------------------
-- workbench_fin_receipt_allocation（收款核销明细）
-- status: 0 正常 / 40 已作废；同一收款+应收只有一条正常分配。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_fin_receipt_allocation_seq START 1;
CREATE TABLE workbench_fin_receipt_allocation (
  id int8 NOT NULL,
  receipt_id int8 NOT NULL,
  receivable_id int8 NOT NULL,
  project_id int8 NOT NULL,
  amount numeric(24,6) NOT NULL DEFAULT 0,
  status int2 NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_fin_receipt_allocation ADD CONSTRAINT pk_workbench_fin_receipt_allocation PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_fin_receipt_allocation ON workbench_fin_receipt_allocation
  (receipt_id, receivable_id) WHERE deleted = 0 AND status <> 40;
CREATE INDEX idx_workbench_fin_receipt_allocation_01 ON workbench_fin_receipt_allocation (receipt_id);
CREATE INDEX idx_workbench_fin_receipt_allocation_02 ON workbench_fin_receipt_allocation (receivable_id);
CREATE INDEX idx_workbench_fin_receipt_allocation_03 ON workbench_fin_receipt_allocation (project_id);
COMMENT ON TABLE workbench_fin_receipt_allocation IS '收款核销明细（收款→应收分配）';

-- ----------------------------
-- workbench_fin_retention（按合同质保金台账）
-- retention_type: QUALITY/PERFORMANCE/WAGE_DEPOSIT/OTHER
-- status: 0 计提中 / 10 已结算 / 20 已释放完毕
-- balance_amount = retained_amount + adjusted_amount - released_amount
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_fin_retention_seq START 1;
CREATE TABLE workbench_fin_retention (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  project_id int8 NOT NULL,
  contract_id int8 NOT NULL,
  retention_type varchar(32) NOT NULL DEFAULT 'QUALITY',
  final_settlement_amount numeric(24,6) NOT NULL DEFAULT 0,
  contract_retention_rate numeric(9,6) NOT NULL DEFAULT 0,
  target_amount numeric(24,6) NOT NULL DEFAULT 0,
  retained_amount numeric(24,6) NOT NULL DEFAULT 0,
  adjusted_amount numeric(24,6) NOT NULL DEFAULT 0,
  released_amount numeric(24,6) NOT NULL DEFAULT 0,
  balance_amount numeric(24,6) NOT NULL DEFAULT 0,
  status int2 NOT NULL DEFAULT 0,
  settled_date date NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_fin_retention ADD CONSTRAINT pk_workbench_fin_retention PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_fin_retention_no ON workbench_fin_retention (no) WHERE deleted = 0;
CREATE UNIQUE INDEX uk_workbench_fin_retention_contract ON workbench_fin_retention
  (contract_id, retention_type) WHERE deleted = 0;
CREATE INDEX idx_workbench_fin_retention_01 ON workbench_fin_retention (project_id);
CREATE INDEX idx_workbench_fin_retention_02 ON workbench_fin_retention (contract_id);
CREATE INDEX idx_workbench_fin_retention_03 ON workbench_fin_retention (status);
COMMENT ON TABLE workbench_fin_retention IS '按合同质保金台账（累计已扣/调整/已释放/余额）';

-- ----------------------------
-- workbench_fin_retention_release（质保金释放单）
-- release_type: PARTIAL/FULL；status: 0 草稿 / 10 已审批 / 40 已作废
-- 审批后生成 source_type=RETAINAGE 的应收，并回写台账。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_fin_retention_release_seq START 1;
CREATE TABLE workbench_fin_retention_release (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  retention_id int8 NOT NULL,
  project_id int8 NOT NULL,
  contract_id int8 NOT NULL,
  release_date date NOT NULL,
  release_type varchar(32) NOT NULL DEFAULT 'PARTIAL',
  amount numeric(24,6) NOT NULL DEFAULT 0,
  receivable_id int8 NULL,
  status int2 NOT NULL DEFAULT 0,
  approve_time timestamp NULL,
  approved_by int8 NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_fin_retention_release ADD CONSTRAINT pk_workbench_fin_retention_release PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_fin_retention_release_no ON workbench_fin_retention_release (no) WHERE deleted = 0;
CREATE INDEX idx_workbench_fin_retention_release_01 ON workbench_fin_retention_release (retention_id);
CREATE INDEX idx_workbench_fin_retention_release_02 ON workbench_fin_retention_release (project_id);
CREATE INDEX idx_workbench_fin_retention_release_03 ON workbench_fin_retention_release (contract_id);
CREATE INDEX idx_workbench_fin_retention_release_04 ON workbench_fin_retention_release (status);
CREATE INDEX idx_workbench_fin_retention_release_05 ON workbench_fin_retention_release (release_date);
COMMENT ON TABLE workbench_fin_retention_release IS '质保金释放单（审批生成 RETAINAGE 应收）';

-- ----------------------------
-- workbench_fin_retention_rate（当月全局质保金比率）
-- period_ym 格式 yyyy-MM；rate 存小数（0.03 = 3%）；status: 0 启用 / 20 停用
-- 全部项目共用一个当月比率，可每月调整。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_fin_retention_rate_seq START 1;
CREATE TABLE workbench_fin_retention_rate (
  id int8 NOT NULL,
  period_ym varchar(7) NOT NULL,
  rate numeric(9,6) NOT NULL DEFAULT 0,
  status int2 NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_fin_retention_rate ADD CONSTRAINT pk_workbench_fin_retention_rate PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_fin_retention_rate_period ON workbench_fin_retention_rate (period_ym) WHERE deleted = 0;
CREATE INDEX idx_workbench_fin_retention_rate_01 ON workbench_fin_retention_rate (status);
COMMENT ON TABLE workbench_fin_retention_rate IS '当月全局质保金比率（period_ym, rate）';

-- ----------------------------
-- workbench_fin_retention_adjustment（质保金调整）
-- adjustment_type: SETTLEMENT（竣工多退少补）/ MANUAL（手工）
-- amount 有符号：正数补扣，负数退还。
-- status: 0 草稿 / 10 已审批 / 40 已作废（仅草稿可作废）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_fin_retention_adjustment_seq START 1;
CREATE TABLE workbench_fin_retention_adjustment (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  retention_id int8 NOT NULL,
  project_id int8 NOT NULL,
  contract_id int8 NOT NULL,
  adjustment_type varchar(32) NOT NULL,
  adjustment_date date NOT NULL,
  amount numeric(24,6) NOT NULL DEFAULT 0,
  reason varchar(500) NULL,
  status int2 NOT NULL DEFAULT 0,
  approve_time timestamp NULL,
  approved_by int8 NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_fin_retention_adjustment ADD CONSTRAINT pk_workbench_fin_retention_adjustment PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_fin_retention_adjustment_no ON workbench_fin_retention_adjustment (no) WHERE deleted = 0;
CREATE INDEX idx_workbench_fin_retention_adjustment_01 ON workbench_fin_retention_adjustment (retention_id);
CREATE INDEX idx_workbench_fin_retention_adjustment_02 ON workbench_fin_retention_adjustment (project_id);
CREATE INDEX idx_workbench_fin_retention_adjustment_03 ON workbench_fin_retention_adjustment (contract_id);
CREATE INDEX idx_workbench_fin_retention_adjustment_04 ON workbench_fin_retention_adjustment (status);
CREATE INDEX idx_workbench_fin_retention_adjustment_05 ON workbench_fin_retention_adjustment (adjustment_date);
COMMENT ON TABLE workbench_fin_retention_adjustment IS '质保金调整（竣工多退少补/手工，金额有符号）';

-- ----------------------------
-- workbench_fin_payment_plan（合同收付款计划）
-- plan_stage: ADVANCE/PROGRESS/SETTLEMENT/RETENTION/OTHER
-- status: 0 未执行 / 10 已生成应收 / 40 已作废
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_fin_payment_plan_seq START 1;
CREATE TABLE workbench_fin_payment_plan (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  project_id int8 NOT NULL,
  contract_id int8 NOT NULL,
  plan_stage varchar(32) NOT NULL,
  plan_name varchar(128) NULL,
  due_date date NOT NULL,
  amount numeric(24,6) NOT NULL DEFAULT 0,
  percent numeric(9,6) NULL,
  payment_condition varchar(500) NULL,
  status int2 NOT NULL DEFAULT 0,
  receivable_id int8 NULL,
  sort int4 NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_fin_payment_plan ADD CONSTRAINT pk_workbench_fin_payment_plan PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_fin_payment_plan_no ON workbench_fin_payment_plan (no) WHERE deleted = 0;
CREATE INDEX idx_workbench_fin_payment_plan_01 ON workbench_fin_payment_plan (project_id);
CREATE INDEX idx_workbench_fin_payment_plan_02 ON workbench_fin_payment_plan (contract_id);
CREATE INDEX idx_workbench_fin_payment_plan_03 ON workbench_fin_payment_plan (due_date);
CREATE INDEX idx_workbench_fin_payment_plan_04 ON workbench_fin_payment_plan (status);
CREATE INDEX idx_workbench_fin_payment_plan_05 ON workbench_fin_payment_plan (contract_id, status);
COMMENT ON TABLE workbench_fin_payment_plan IS '合同收付款计划（预付款/进度款/结算款/质保金节点）';

-- ----------------------------
-- workbench_fin_reconciliation（甲方对账单头）
-- status: 0 草稿 / 10 已确认 / 40 已作废；确认后锁定。
-- our_amount/their_amount/difference_amount 为本期发生净额。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_fin_reconciliation_seq START 1;
CREATE TABLE workbench_fin_reconciliation (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  project_id int8 NOT NULL,
  contract_id int8 NOT NULL,
  customer_id int8 NULL,
  period_start date NOT NULL,
  period_end date NOT NULL,
  opening_balance numeric(24,6) NOT NULL DEFAULT 0,
  our_amount numeric(24,6) NOT NULL DEFAULT 0,
  their_amount numeric(24,6) NOT NULL DEFAULT 0,
  difference_amount numeric(24,6) NOT NULL DEFAULT 0,
  closing_balance numeric(24,6) NOT NULL DEFAULT 0,
  status int2 NOT NULL DEFAULT 0,
  confirm_time timestamp NULL,
  confirmed_by int8 NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_fin_reconciliation ADD CONSTRAINT pk_workbench_fin_reconciliation PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_fin_reconciliation_no ON workbench_fin_reconciliation (no) WHERE deleted = 0;
CREATE UNIQUE INDEX uk_workbench_fin_reconciliation_period ON workbench_fin_reconciliation
  (contract_id, period_start, period_end) WHERE deleted = 0 AND status <> 40;
CREATE INDEX idx_workbench_fin_reconciliation_01 ON workbench_fin_reconciliation (project_id);
CREATE INDEX idx_workbench_fin_reconciliation_02 ON workbench_fin_reconciliation (contract_id);
CREATE INDEX idx_workbench_fin_reconciliation_03 ON workbench_fin_reconciliation (status);
CREATE INDEX idx_workbench_fin_reconciliation_04 ON workbench_fin_reconciliation (period_start, period_end);
CREATE INDEX idx_workbench_fin_reconciliation_05 ON workbench_fin_reconciliation (customer_id);
COMMENT ON TABLE workbench_fin_reconciliation IS '甲方对账单头（期间、期初/期末、双方金额/差异）';

-- ----------------------------
-- workbench_fin_reconciliation_item（对账明细）
-- biz_type: CONTRACT/MEASUREMENT/INVOICE/RECEIPT/ADJUSTMENT
-- direction: 1 增加应收 / -1 减少应收 / 0 仅备注（合同额）
-- difference_amount = our_amount - their_amount
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_fin_reconciliation_item_seq START 1;
CREATE TABLE workbench_fin_reconciliation_item (
  id int8 NOT NULL,
  reconciliation_id int8 NOT NULL,
  biz_type varchar(32) NOT NULL,
  biz_id int8 NULL,
  biz_no varchar(64) NULL,
  biz_date date NULL,
  direction int2 NOT NULL DEFAULT 1,
  our_amount numeric(24,6) NOT NULL DEFAULT 0,
  their_amount numeric(24,6) NOT NULL DEFAULT 0,
  difference_amount numeric(24,6) NOT NULL DEFAULT 0,
  description varchar(255) NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_fin_reconciliation_item ADD CONSTRAINT pk_workbench_fin_reconciliation_item PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_fin_reconciliation_item ON workbench_fin_reconciliation_item
  (reconciliation_id, biz_type, biz_id) WHERE deleted = 0 AND biz_id IS NOT NULL;
CREATE INDEX idx_workbench_fin_reconciliation_item_01 ON workbench_fin_reconciliation_item (reconciliation_id);
CREATE INDEX idx_workbench_fin_reconciliation_item_02 ON workbench_fin_reconciliation_item (biz_type, biz_id);
COMMENT ON TABLE workbench_fin_reconciliation_item IS '对账明细（本期发生、双方金额、差异）';

-- ----------------------------
-- 序列说明
-- 本批 13 张表无种子数据，不做 setval；MyBatis-Plus @KeySequence 从 1 开始取号。
-- 若后续迁移写入种子行，参照 V14 的方式按 MAX(id) 推进对应序列。
-- ----------------------------
```

### 2.5 DO/@KeySequence 对照

| DO | `@TableName` | `@KeySequence` |
|---|---|---|
| `WorkbenchBoqItemDO` | `workbench_boq_item` | `workbench_boq_item_seq` |
| `WorkbenchFinMeasurementDO` | `workbench_fin_measurement` | `workbench_fin_measurement_seq` |
| `WorkbenchFinMeasurementItemDO` | `workbench_fin_measurement_item` | `workbench_fin_measurement_item_seq` |
| `WorkbenchFinReceivableDO` | `workbench_fin_receivable` | `workbench_fin_receivable_seq` |
| `WorkbenchFinOwnerReceiptDO` | `workbench_fin_owner_receipt` | `workbench_fin_owner_receipt_seq` |
| `WorkbenchFinReceiptAllocationDO` | `workbench_fin_receipt_allocation` | `workbench_fin_receipt_allocation_seq` |
| `WorkbenchFinRetentionDO` | `workbench_fin_retention` | `workbench_fin_retention_seq` |
| `WorkbenchFinRetentionReleaseDO` | `workbench_fin_retention_release` | `workbench_fin_retention_release_seq` |
| `WorkbenchFinRetentionRateDO` | `workbench_fin_retention_rate` | `workbench_fin_retention_rate_seq` |
| `WorkbenchFinRetentionAdjustmentDO` | `workbench_fin_retention_adjustment` | `workbench_fin_retention_adjustment_seq` |
| `WorkbenchFinPaymentPlanDO` | `workbench_fin_payment_plan` | `workbench_fin_payment_plan_seq` |
| `WorkbenchFinReconciliationDO` | `workbench_fin_reconciliation` | `workbench_fin_reconciliation_seq` |
| `WorkbenchFinReconciliationItemDO` | `workbench_fin_reconciliation_item` | `workbench_fin_reconciliation_item_seq` |

`WorkbenchContractDO` 增加 `paymentDays` 字段（`Integer`），`ContractSaveReqVO/RespVO` 增加同名字段，合同表单增加「账期天数」输入。

---

## 3. 编号规则

### 3.1 前缀分配

所有业务单号由后端 `WorkbenchNoRedisDAO.generate(prefix)` 生成，格式 `PREFIX + yyyyMMdd + 6 位自增`。前端不填、不传、不改 `no`；Service 忽略请求中的 `no` 并覆盖。

| 单据 | 表 | 前缀 | 说明 |
|---|---|---|---|
| BOQ 清单项 | `workbench_boq_item` | `QD` | 每个清单行一个内部号；`item_code` 另存清单编码，可手填/导入 |
| 月度计量 | `workbench_fin_measurement` | `JL` | 按计量单生成 |
| 应收 | `workbench_fin_receivable` | `YS` | 自动/手工应收均生成 |
| 甲方收款 | `workbench_fin_owner_receipt` | `SK` | 按收款单生成 |
| 质保金台账 | `workbench_fin_retention` | `ZBJ` | 首次计量扣款自动建账时生成 |
| 质保金释放 | `workbench_fin_retention_release` | `ZBS` | 按释放单生成 |
| 质保金调整 | `workbench_fin_retention_adjustment` | `ZBTZ` | 新增前缀（原需求未列，调整单必须有号） |
| 对账 | `workbench_fin_reconciliation` | `DZ` | 按对账单生成 |
| 付款计划 | `workbench_fin_payment_plan` | `FKJH` | 按计划节点生成 |

- `workbench_fin_retention_rate`、`workbench_fin_measurement_item`、`workbench_fin_receipt_allocation`、`workbench_fin_reconciliation_item` 不生成业务号。
- 与 P1 前缀 `WG/GZ/JZ/BX/FK` 不冲突。
- Redis key 仍为 `workbench:seq_no:<prefix><yyyyMMdd>`，过期 1 天；Redis 不可用时快速失败，不落库兜底。
- 单号唯一性由 `uk_*_no`（partial `deleted=0`）兜底；重复时返回业务错误并提示重试。
- 6 位/日上限 999999；超限抛错，不截断、不复用。

### 3.2 `WorkbenchNoRedisDAO` 新增常量

| 常量名 | 值 |
|---|---|
| `BOQ_ITEM_NO_PREFIX` | `QD` |
| `MEASUREMENT_NO_PREFIX` | `JL` |
| `RECEIVABLE_NO_PREFIX` | `YS` |
| `OWNER_RECEIPT_NO_PREFIX` | `SK` |
| `RETENTION_NO_PREFIX` | `ZBJ` |
| `RETENTION_RELEASE_NO_PREFIX` | `ZBS` |
| `RETENTION_ADJUSTMENT_NO_PREFIX` | `ZBTZ` |
| `RECONCILIATION_NO_PREFIX` | `DZ` |
| `PAYMENT_PLAN_NO_PREFIX` | `FKJH` |

---

## 4. 业务规则与状态机

### 4.1 BOQ 与合同/项目

1. **合同条件**：`workbench_contract.status=10`（生效），且 `contract_type in (OWNER, SUPPLEMENT)`、`party_type=CUSTOMER`、`project_id` 与 BOQ 的 `project_id` 一致。P2 默认只允许业主合同；补充合同沿用同一规则。
2. **唯一性**：同一合同下 `item_code` 唯一（partial `deleted=0`）；`no` 全局唯一。
3. **层级**：`parent_id=0` 为根；仅叶子（无启用子项）可被计量。父行可作分组，`quantity/unit_price/amount` 可为 0；合同金额汇总只取叶子，避免父子重复。
4. **金额**：`quantity >= 0`、`unit_price >= 0`、`amount = quantity × unit_price`；不强制 `amount > 0`（允许 0 价行、暂估行）。
5. **计量行取价**：计量明细只能从 BOQ 行取 `unit_price`，前端只读；提交时重新校验 BOQ 行存在、启用、属于同一合同，并刷新快照。审定后不再改价。
6. **累计计量控制**：
   - 审定通过时对每个 BOQ 行 `SELECT ... FOR UPDATE`（按 `boq_item_id` 升序，避免死锁）；
   - 校验 `measured_quantity + approved_quantity <= quantity`，超出抛 `BOQ_ITEM_OVER_MEASURE`；
   - 通过后 `measured_quantity += approved_quantity`、`measured_amount += approved_amount`；
   - 计量作废时反向扣减，扣减后不得为负。
7. **编辑/删除限制**：
   - 已有审定量（`measured_quantity > 0`）时，不允许改 `item_code`、`unit_price`，不允许把 `quantity` 降到 `measured_quantity` 以下；
   - `measured_quantity > 0` 时不允许删除；
   - 停用（status=20）只阻止新计量，不影响历史。
8. **合同金额不是硬上限**：以 BOQ 数量和单价为准；合同外增项通过新增 BOQ 行（P2 手工），变更单联动留给 P4。

### 4.2 月度计量

#### 4.2.1 状态机

| 当前 | 动作 | 下一状态 | 说明 |
|---|---|---|---|
| 0 草稿 | 修改/删除 | 0 | 仅草稿可改；删除为逻辑删除 |
| 0 草稿 | 提交 | 10 已申报 | 校验明细、刷新 BOQ 单价快照、快照当月质保金率 |
| 10 已申报 | 审定 | 20 已审定 | 校验审定数量/金额、扣款、净额；生成应收、累计质保金、累计 BOQ |
| 0/10 | 作废 | 40 已作废 | 无应收/无收款时可作废 |
| 20 已审定 | 作废 | 40 已作废 | 必须反冲应收/质保金/BOQ；应收已收款则拒绝 |

- `submit_time` 在提交时写；`approve_time/approved_by` 在审定时写。
- 每次转换写 `workbench_document_event`：`SUBMIT/APPROVE/VOID`，from/to 状态正确。
- 同一合同+期间只允许一张非作废计量单（唯一索引 + Service 预检）。作废后可重新创建。

#### 4.2.2 明细与金额

- 明细至少 1 行；`boq_item_id` 不重复。
- 草稿行：`declared_quantity >= 0`，`unit_price` 从 BOQ 快照，`declared_amount = declared_quantity × unit_price`。
- 提交时：`declared_amount = Σ line.declared_amount`，若为 0 拒绝。
- 审定时：
  - 每行 `approved_quantity` 必填且 `0 <= approved_quantity <= declared_quantity`；
  - `approved_amount = approved_quantity × unit_price`（使用提交时快照）；
  - 表头 `approved_amount = Σ line.approved_amount`，并校验 `approved_amount <= declared_amount`；
  - 扣款各项非负；`deduction_amount = Σ 五项`；`net_amount = approved_amount - deduction_amount >= 0`；
  - 质保金扣款由服务端计算并覆盖：`deduct_retention_amount = approved_amount × monthly_retention_rate`（6 位 HALF_UP）；不允许前端传入覆盖；
  - `payment_plan_id/due_date` 用于应收到期日（见 §4.4）。
- `approved_amount` 上限：表头不得超过 `declared_amount`；单行不得超过 `declared_quantity × unit_price`。若甲方审定超申报，必须修改申报单后再审定，不允许直接超审。

#### 4.2.3 审定生成应收（同事务）

1. 锁定计量单（`selectByIdForUpdate`），确认状态为 10。
2. 锁定明细对应 BOQ 行（升序），校验累计数量并更新 `measured_quantity/measured_amount`。
3. 锁定/创建质保金台账（`contract_id + retention_type=QUALITY`），`retained_amount += deduct_retention_amount`，重算 `balance_amount`；首次创建时生成 `ZBJ` 号，`contract_retention_rate` 快照合同比例。
4. 创建应收：
   - `source_type=MEASUREMENT`、`source_id=measurement.id`、`source_no=measurement.no`；
   - `amount=net_amount`、`received_amount=0`、`unreceived_amount=net_amount`、`status=0`；
   - `receivable_date=measure_date`；
   - 到期日：优先付款计划，否则 `measure_date + contract.payment_days`（默认 30），见 §4.7；
   - `customer_id` 取合同 `party_id`（若 party_type=CUSTOMER）。
5. 回写 `measurement.receivable_id`、`measurement.payment_plan_id`、`measurement.status=20`、`approve_time/approved_by`。
6. 幂等/重复：状态不是 10 一律拒绝（`MEASUREMENT_APPROVE_FAIL_STATUS`）；若并发重复请求，唯一索引 `(source_type, source_id)` 兜底，捕获后转为 `RECEIVABLE_SOURCE_EXISTS`，整单回滚。

#### 4.2.4 作废反冲（同事务）

1. 锁定计量单；状态必须为 20（10 可直接作废，无下游）。
2. 锁定生成的应收：`received_amount` 必须为 0 且无有效分配，否则拒绝 `MEASUREMENT_VOID_FAIL_RECEIVED`。
3. 锁定 BOQ 行（升序），反向扣减 `measured_quantity/measured_amount`，不得为负；否则拒绝。
4. 锁定质保金台账，反向扣减 `retained_amount`，重算余额；若会为负（已释放过多）拒绝 `RETENTION_BALANCE_NEGATIVE`。
5. 应收置 40；若关联付款计划，计划回置 0、清空 `receivable_id`。
6. 计量置 40；写事件。不回滚已开票（P2 无发票）。

### 4.3 质保金

#### 4.3.1 当月比率

- `workbench_fin_retention_rate` 按 `period_ym` 唯一；`rate` 为小数，范围 `0..1`。
- 维护入口：质保金页面「当月比率」页签；只允许写当月或未来月份？P2 允许任意月份维护，但提交计量时只读取该 `period_ym`；已审定计量的快照不回改。
- 缺省规则：提交时若该月无比率行，回退 `contract.retention_rate`；两者都没有则 0。回退不写比率表，只在计量单留快照。
- 比率行停用（status=20）视为无比率，走回退。

#### 4.3.2 台账累计

- 台账唯一键 `(contract_id, retention_type)`；P2 只自动使用 `QUALITY`。
- 首次审定扣款时自动建账；后续锁定台账行更新。
- `retained_amount` 只在计量审定/作废时增减；`adjusted_amount` 只在调整审批时增减；`released_amount` 只在释放审批/作废时增减。
- 每次更新后重算 `balance_amount = retained + adjusted - released`，并校验 >= 0。
- `status`：0 计提中；竣工结算确认后 10 已结算；`balance_amount=0` 且 `released_amount>0` 后 20 已释放完毕。回退（释放作废）可从 20 回 10 或 0。

#### 4.3.3 竣工结算与多退少补

1. **结算确认**（`POST /workbench/retention/settle`）：
   - 输入 `final_settlement_amount > 0`；`contract_retention_rate` 默认取合同 `retention_rate`，允许确认时快照覆盖但必须在 `0..1`；
   - 要求 `released_amount=0`（先结算后释放），否则拒绝；
   - 锁定台账，写 `final_settlement_amount`、`contract_retention_rate`、`target_amount = final_settlement_amount × contract_retention_rate`、`settled_date`、`status=10`；
   - 计算差额 `adjustment = target_amount - (retained_amount + adjusted_amount)`：
     - `adjustment > 0`：少扣，生成 `adjustment_type=SETTLEMENT`、`amount=+adjustment` 的调整草稿；
     - `adjustment < 0`：多扣，生成 `amount=-|adjustment|` 的调整草稿（负数是应退）；
     - `adjustment = 0`：不生成调整单；
   - 返回 `adjustmentId`（可空）。
2. **调整审批**：见 §4.3.4；审批后 `adjusted_amount += amount`，余额重算，结算完成。
3. **释放**：结算后可对余额发起释放；释放生成应收，收款通过核销完成。若差额为负数（应退），余额仍包含该应退金额，需走释放。
4. 结算确认不可重复（status 已为 10 拒绝）；结算后不允许再手工新增 `SETTLEMENT` 调整，只允许 `MANUAL` 调整（需 `workbench:retention:approve`）。

#### 4.3.4 调整

- 单据状态：0 草稿 → 10 已审批；40 已作废（仅草稿可作废）。**已审批调整不可作废/修改**；纠错用反向金额的新调整单。
- `amount != 0`；正数补扣、负数退还；`reason` 必填（竣工结算单可由系统填“竣工结算多退少补”）。
- 审批：锁定台账，计算新余额；若 `balance_amount < 0` 拒绝（退还超过余额）。
- 调整不直接产生现金/应收；负数应退通过后续释放生成应收，正数补扣降低可释放余额。
- `SETTLEMENT` 类型只由 `/settle` 自动生成；`MANUAL` 类型手工创建。

#### 4.3.5 释放

- 单据状态：0 草稿 → 10 已审批；40 已作废（仅已审批且下游应收未收款时可作废）。
- `amount > 0` 且 `amount <= balance_amount`；`release_type=PARTIAL/FULL`（FULL 要求 `amount=balance_amount`）。
- 审批（同事务）：
  1. 锁定释放单、台账；
  2. 校验余额；
  3. 创建应收：`source_type=RETAINAGE`、`source_id=release.id`、`amount=release.amount`、`receivable_date=release_date`、`due_date=release_date + contract.payment_days`、`due_date_source=TERMS`；
  4. 台账 `released_amount += amount`，重算余额；余额 0 时 status=20；
  5. 回写 `release.receivable_id`、status=10、approve_time/approved_by；
  6. 写事件。
- 作废：生成应收必须 `received_amount=0` 且无分配；先置应收 40，再反向 `released_amount`、重算余额，释放单置 40；若余额恢复 >0，status 回 10（已结算）或 0（未结算）。
- 释放金额不得超过余额；同一释放单不重复生成应收（唯一索引 + 状态校验）。

### 4.4 应收

#### 4.4.1 来源

| source_type | 生成方式 | source_id | 说明 |
|---|---|---|---|
| `MEASUREMENT` | 计量审定自动 | 计量单 id | 金额=净额 |
| `RETAINAGE` | 质保金释放审批自动 | 释放单 id | 金额=释放额 |
| `SETTLEMENT` | 手工 | NULL | 竣工/结算款，可关联付款计划 |
| `ADVANCE` | 手工/付款计划生成 | NULL 或 plan id | 预收/预付款 |
| `OPENING` | 手工 | NULL | 期初应收 |
| `OTHER` | 手工 | NULL | 其他 |

- 自动来源不允许手工创建/修改金额；只能通过源单审定/释放/作废处理。
- 手工来源 `amount > 0`；`receivable_date`、`due_date` 必填；`due_date_source=MANUAL`（若由计划生成则 PLAN）。

#### 4.4.2 金额与状态

- 新建：`received_amount=0`、`unreceived_amount=amount`、`status=0`。
- 核销回写：`received_amount += allocation.amount`、`unreceived_amount = amount - received_amount`；`status`：
  - `received_amount=0` → 0 待收款；
  - `0 < received_amount < amount` → 10 部分收款；
  - `received_amount=amount` → 20 已收清；
  - 作废 → 40。
- 任何时刻 `0 <= received_amount <= amount`、`unreceived_amount = amount - received_amount`；并发核销必须锁应收行。
- 状态 40 的应收不允许分配；状态 20 的应收也不允许再分配（未收为 0）。

#### 4.4.3 到期日

优先级：

1. **付款计划优先**：审定/生成时若指定 `payment_plan_id`，或按 §4.7 匹配到未执行计划，则用计划 `due_date`，`due_date_source=PLAN`，并回写计划 `status=10、receivable_id`。
2. **合同账期**：否则 `due_date = measure_date / receivable_date + contract.payment_days`，`due_date_source=TERMS`。
3. **手工指定**：手工应收可传 `due_date`，`due_date_source=MANUAL`；后端校验 `due_date` 非空。

计划匹配规则（计量审定）：

- 若请求带 `payment_plan_id`：计划必须属于同一合同、status=0、未关联应收；直接使用。
- 否则取同一合同、status=0、`plan_stage` 与业务匹配（计量默认 `PROGRESS`）、`due_date >= measure_date` 的最早一条（`due_date, sort, id` 升序）；匹配到即使用并标记。
- 都无则走合同账期。
- 计划金额不限制应收金额；一个计划只关联一张应收。若一个付款节点需要覆盖多期计量，应拆成多条计划或留待 P4 细化。

#### 4.4.4 修改/作废/红冲

- 草稿/未收款应收：可改 `customer_id/due_date/remark`；`amount` 仅 `received_amount=0` 可改；改后重算 `unreceived_amount`。
- 已有收款：只能改备注/客户（不影响金额），不能改金额/到期日；如需调整走作废后重建。
- 作废：仅 `received_amount=0` 且无有效分配；手工应收可直接 `POST /void`；自动应收必须通过源单作废（计量/释放），手工调用返回 `RECEIVABLE_VOID_FAIL_SOURCE`。
- 红冲：P2 采用「作废 + 重新生成」，不建负数应收；已收款应收不允许作废，需先作废/红冲收款（收款作废会反冲分配）。
- 应收删除：仅草稿且无来源/分配时可逻辑删除；已生成/已收款不允许删除，统一作废。

### 4.5 甲方收款

#### 4.5.1 字段与类型

- `receipt_type`：`ADVANCE` 预收 / `PROGRESS` 进度款 / `SETTLEMENT` 结算款 / `RETENTION` 质保金 / `OTHER`。
- `settlement_type`：
  - `CASH` 现金/银行到账：`account_id` 必填，调用 `WorkbenchErpAdapter.validateAccount`；计入资金台账 `workbenchReceiptAmount`。
  - `OWNER_DIRECT_PAY` 甲方直付：`account_id` 必须为空；记录对价方式；不计台账，但可核销应收。
  - `ACCEPTANCE_BILL` 承兑汇票：`account_id` 必须为空；不计台账（贴现/到期收款另行处理）。
  - `MATERIAL_OFFSET` 材料抵扣：`account_id` 必须为空；不计台账，不做库存移动（P3 再联动）。
  - `OTHER` 其他非现金：`account_id` 必须为空。
- `amount > 0`；`project_id` 必填；`contract_id` 可空（预收/无合同）。
- `bank_txn_no` 仅作参考，不强制。

#### 4.5.2 状态机与过账

| 当前 | 动作 | 下一状态 | 说明 |
|---|---|---|---|
| 0 草稿 | 修改/删除 | 0 | 可整体替换分配行；不影响应收 |
| 0 草稿 | 过账 | 10 已过账 | 校验并应用分配；现金账户校验；写 posted_time |
| 10 已过账 | 追加核销 | 10 | `allocate` 增加分配，更新未分配/应收；不改金额 |
| 0/10 | 作废 | 40 已作废 | 10 作废需反冲所有分配；0 可逻辑删除 |
| 40 已作废 | 再过账 | 禁止 | 只能新建收款 |

- 过账时：`allocated_amount = Σ 正常分配`，`unallocated_amount = amount - allocated_amount`；允许未分配（预收）。
- 过账后才计入资金台账（CASH）；草稿/作废不计。
- 作废（已过账）：锁定收款 → 按应收 id 升序锁应收 → 将有效分配置 40 → 反减 `received_amount/unreceived_amount`、恢复应收状态 → 收款置 40。资金台账因只统计 status=10 自动回退。
- 修改草稿：删除旧分配行（逻辑删除）后重建；仅在过账时影响应收。

### 4.6 收款核销

1. **多对多**：`workbench_fin_receipt_allocation` 支持一张收款分多张应收、一张应收多次收款；同一收款+应收只允许一条正常分配（唯一索引 partial status<>40）。
2. **分配金额**：`amount > 0`；`Σ 本次分配 <= receipt.unallocated_amount`；每行 `amount <= receivable.unreceived_amount`。
3. **对象校验**：应收存在、`status in (0,10)`、`unreceived_amount > 0`、同项目；若收款 `contract_id` 非空，应收合同必须相同（否则 `ALLOCATION_CONTRACT_MISMATCH`）。
4. **行锁与顺序**：锁收款头 → 按应收 id 升序 `selectByIdForUpdate` → 重新读取未收金额 → 校验 → 写分配 → 更新应收 → 更新收款汇总。禁止只依赖唯一键做超付校验。
5. **过账前分配**：草稿分配行先落库但不更新应收；过账时在同一事务中应用。
6. **过账后追加分配**：`POST /allocate` 用于预收/未分配余额；同样锁收款和应收，更新 `allocated/unallocated`。
7. **分配作废**：P2 不支持单行反核销；需要整张收款作废后重建。唯一索引允许作废行保留（status=40），便于审计。
8. **幂等/重复**：同一收款+应收重复分配返回 `ALLOCATION_DUPLICATE`；重复过账返回状态错误；唯一索引兜底。
9. **预收**：`unallocated_amount > 0` 可过账；后续按需分配；不直接冲应收。

### 4.7 付款计划

- 合同节点：`plan_stage=ADVANCE/PROGRESS/SETTLEMENT/RETENTION/OTHER`；`due_date`、`amount`、`payment_condition`、`percent` 可选。
- 创建条件：合同生效（status=10）、同一项目；`amount >= 0`；`due_date` 必填；`percent` 若填必须在 `0..1`。
- 状态：0 未执行 → 10 已生成应收 → 40 作废（仅 0 可作废/删除）。
- 编辑/删除仅 status=0 且无 `receivable_id`。
- 与应收到期日：见 §4.4.3；计划是到期日的优先来源，修改计划不会回改已生成应收的到期日（快照）。
- 手工生成应收（`POST /generate-receivable`）：status=0；金额默认 `plan.amount`，必须 >0；来源类型按阶段映射（ADVANCE→ADVANCE，SETTLEMENT→SETTLEMENT，RETAINAGE→RETAINAGE，其余→OTHER）；到期日=计划 `due_date`；回写计划 status=10、receivable_id。应收作废时回置计划 status=0、清空 receivable_id。
- 计划金额与实际应收金额允许不一致；不做强制分摊。账龄按应收 `due_date` 计算，不按计划。

### 4.8 对账

- **粒度**：同一合同 + 期间（`period_start`/`period_end`，含端点）；`customer_id` 快照合同业主。同一合同不允许期间完全重复；也不允许与已有非作废对账期间重叠（Service 校验，`RECONCILIATION_PERIOD_OVERLAP`）。
- **状态**：0 草稿 → 10 已确认；0 → 40 作废（逻辑删除）；已确认不可改、不可删、不可作废。
- **生成明细**（草稿可重复生成，先删旧草稿明细再生成）：
  - `CONTRACT`：合同额，`direction=0`（仅备注，不参与期末），`our_amount=their_amount=contract.contract_amount`。
  - `MEASUREMENT`：`status=20` 且 `approve_time::date` 在期间内；`direction=1`，`our_amount=net_amount`，`biz_id=measurement.id`。
  - `RECEIVABLE`：除 `source_type=MEASUREMENT` 外的应收，`status<>40` 且 `receivable_date` 在期间内；`direction=1`，`our_amount=amount`，`biz_id=receivable.id`（涵盖 SETTLEMENT/ADVANCE/OPENING/OTHER/RETAINAGE）。
  - `INVOICE`：P2 不生成，预留。
  - `RECEIPT`：`status=10` 且 `receipt_date` 在期间内；`direction=-1`，`our_amount=amount`（含非现金，因为都减少应收）；未分配预收也列入本期收款，期末允许为负（表示预收）。
  - `ADJUSTMENT`：用户在草稿明细中手工新增，`direction=±1`，`biz_id` 为空；用于差异调整、期初差错等。不自动拉取质保金调整（质保金不影响应收）。
- **期初（往来净额口径）**：`opening_balance = Σ(应收.amount，receivable_date < period_start 且 status<>40) - Σ(已过账收款.amount，receipt_date < period_start 且 status=10)`。该口径把所有期前已过账收款（含尚未分配的预收）作为净额抵减，因此期初/期末可以为负；若业务只希望看“应收未收”，可在报表侧另行过滤，不改对账事实。
- **表头汇总**：
  - `our_amount = Σ(direction × our_amount)`（`direction=0` 的备注行不参与）；
  - `their_amount = Σ(direction × their_amount)`；
  - `difference_amount = our_amount - their_amount`；
  - `closing_balance = opening_balance + our_amount`。
- **双方金额**：系统生成行 `our_amount` 只读，`their_amount` 可录入（甲方对账单金额）；`difference_amount` 自动算。调整行双方金额都可录入。
- **确认**：锁定头 → 汇总明细重算表头 → 校验明细非空 → 写 `confirm_time/confirmed_by`、status=10。允许差异非 0，但必须在 `remark` 写差异说明。确认后任何明细/表头不可改。
- **调整不改历史**：确认后发现差异，在下一期间新建对账单，新增 `biz_type=ADJUSTMENT` 明细调整；不回写旧对账单。
- **附件**：复用 `workbench_fin_attachment`，`biz_type='RECONCILIATION'`、`biz_id=对账单 id`；不建新表。

### 4.9 账龄

- 查询参数：`asOfDate`（默认当前日期）、`projectId`、`contractId`、`customerId`。
- 范围：`status in (0,10)` 且 `unreceived_amount > 0` 的应收；状态 20/40 排除。
- 桶（按 `due_date` 与 `asOfDate`）：
  - 未到期：`due_date > asOfDate`；
  - 0-30：`0 <= asOfDate - due_date <= 30`；
  - 31-60：31..60；
  - 61-90：61..90；
  - 91-180：91..180；
  - 180+：>180。
- 输出：总额、各桶金额、明细列表（客户/项目/合同/应收号/到期日/金额/已收/未收/逾期天数/桶）。
- **质保金单列**：单独汇总 `workbench_fin_retention.balance_amount`（status in (0,10)），可按合同展开；不进入上述账龄桶，因为质保金尚未释放/未形成到期应收。
- 不建物理账龄表；实时聚合，必要时后续加索引/物化视图，但不作为事实源。

### 4.10 资金台账

- 资金台账仍是只读汇总，不建第二套余额。
- 公式更新为：
  ```text
  账户余额 = 账户期初
           + Σ ERP 已审核收款
           - Σ ERP 已审核付款
           + Σ workbench 已过账 CASH 收款
           - Σ workbench 已过账付款
  ```
- `WorkbenchFinOwnerReceiptMapper.selectListForLedger(accountId, projectId, beginDate, endDate)`：
  - `status=10`（已过账）；
  - `settlement_type='CASH'`；
  - 日期区间用 `receipt_date`；
  - 项目筛选直接用 `project_id`，不走 ERP 单据关联。
- `workbenchReceiptAmount` 按查询区间展示、按截至 `endDate` 累计参与余额；与 P1 的 `workbenchPaymentAmount` 口径一致（区间展示、累计余额）。
- 非现金（甲方直付/承兑/材料抵扣/其他）不计入台账；草稿/作废不计。
- 前端资金流水页在「workbench 付款」旁增加「项目收款」展示 `workbenchReceiptAmount`；API 类型已存在，无需新增字段。

### 4.11 状态机汇总

| 单据 | 状态 |
|---|---|
| BOQ 清单项 | 0 启用 / 20 停用 |
| 月度计量 | 0 草稿 → 10 已申报 → 20 已审定；40 已作废 |
| 应收 | 0 待收款 ↔ 10 部分收款 → 20 已收清；40 已作废 |
| 甲方收款 | 0 草稿 → 10 已过账；0/10 → 40 已作废 |
| 收款分配 | 0 正常 / 40 已作废 |
| 质保金台账 | 0 计提中 → 10 已结算 → 20 已释放完毕；可回退 |
| 质保金释放 | 0 草稿 → 10 已审批；40 已作废（下游未收款） |
| 质保金调整 | 0 草稿 → 10 已审批；40 已作废（仅草稿） |
| 付款计划 | 0 未执行 → 10 已生成应收；40 已作废 |
| 对账 | 0 草稿 → 10 已确认；0 → 40 已作废 |

### 4.12 并发、幂等与反冲总则

- 所有写服务 `@Transactional(rollbackFor = Exception.class)`；单据事件同事务。
- 锁顺序固定：单据头 → BOQ 行（id 升序）→ 质保金台账 → 应收（id 升序）→ 付款计划；收款过账/作废：收款头 → 应收（id 升序）。
- 草稿修改/删除使用带 `status` 条件的 UPDATE/DELETE，受影响 0 行即拒绝（沿用 P1a 修复经验）。
- 审定/过账/确认等状态转换先 `selectByIdForUpdate`，再校验状态；不能只依赖前端。
- 唯一索引兜底：计量合同+期间、应收来源、收款+应收分配、对账合同+期间；捕获 `DuplicateKeyException` 转业务错误。
- 幂等：重复审定/过账/确认返回状态错误；重复分配返回 `ALLOCATION_DUPLICATE`；不重复生成应收/分配/台账。
- 反冲：已审定/已过账单据不物理删除；用状态 + 反向更新。已收款应收不能作废，先作废收款。

---

## 5. 菜单、权限、字典

### 5.1 菜单 ID 分配

已用 ID：31000/31001、31010-31017、31020-31024、31030/31031；按钮已用 31100-31152、31200-31221。本批避开：

| ID | 名称 | 类型 | parent | path | component | component_name | 批次 |
|---|---|---|---|---|---|---|---|
| 31002 | BOQ 清单 | 页面 | 31000 | `boq` | `workbench/finance/boq/index` | `WorkbenchFinanceBoq` | P2a |
| 31040 | 甲方结算 | 目录 | 597 | `owner-settle` | — | — | P2a |
| 31041 | 月度计量 | 页面 | 31040 | `measurement` | `workbench/finance/measurement/index` | `WorkbenchFinanceMeasurement` | P2a |
| 31042 | 应收台账 | 页面 | 31040 | `receivable` | `workbench/finance/receivable/index` | `WorkbenchFinanceReceivable` | P2a |
| 31043 | 甲方收款 | 页面 | 31040 | `owner-receipt` | `workbench/finance/owner-receipt/index` | `WorkbenchFinanceOwnerReceipt` | P2b |
| 31044 | 质保金 | 页面 | 31040 | `retention` | `workbench/finance/retention/index` | `WorkbenchFinanceRetention` | P2a |
| 31045 | 付款计划 | 页面 | 31040 | `payment-plan` | `workbench/finance/payment-plan/index` | `WorkbenchFinancePaymentPlan` | P2b |
| 31046 | 甲方对账 | 页面 | 31040 | `reconciliation` | `workbench/finance/reconciliation/index` | `WorkbenchFinanceReconciliation` | P2b |
| 31047 | 应收账龄 | 页面 | 31040 | `receivable-aging` | `workbench/finance/receivable-aging/index` | `WorkbenchFinanceReceivableAging` | P2b |

按钮（type=3，`parent_id` 为所属页面）：

| ID | 权限串 | 名称 | 页面 | 批次 |
|---|---|---|---|---|
| 31300 | `workbench:boq:query` | BOQ 查询 | 31002 | P2a |
| 31301 | `workbench:boq:create` | BOQ 新增 | 31002 | P2a |
| 31302 | `workbench:boq:update` | BOQ 修改 | 31002 | P2a |
| 31303 | `workbench:boq:delete` | BOQ 删除 | 31002 | P2a |
| 31304 | `workbench:measurement:query` | 计量查询 | 31041 | P2a |
| 31305 | `workbench:measurement:create` | 计量新增 | 31041 | P2a |
| 31306 | `workbench:measurement:update` | 计量修改 | 31041 | P2a |
| 31307 | `workbench:measurement:delete` | 计量删除 | 31041 | P2a |
| 31308 | `workbench:measurement:submit` | 计量提交 | 31041 | P2a |
| 31309 | `workbench:measurement:approve` | 计量审定 | 31041 | P2a |
| 31310 | `workbench:measurement:void` | 计量作废 | 31041 | P2a |
| 31311 | `workbench:receivable:query` | 应收查询 | 31042 | P2a |
| 31312 | `workbench:receivable:create` | 应收新增 | 31042 | P2a |
| 31313 | `workbench:receivable:update` | 应收修改 | 31042 | P2a |
| 31314 | `workbench:receivable:delete` | 应收删除 | 31042 | P2a |
| 31315 | `workbench:receivable:void` | 应收作废 | 31042 | P2a |
| 31316 | `workbench:owner-receipt:query` | 收款查询 | 31043 | P2b |
| 31317 | `workbench:owner-receipt:create` | 收款新增 | 31043 | P2b |
| 31318 | `workbench:owner-receipt:update` | 收款修改 | 31043 | P2b |
| 31319 | `workbench:owner-receipt:delete` | 收款删除 | 31043 | P2b |
| 31320 | `workbench:owner-receipt:post` | 收款过账 | 31043 | P2b |
| 31321 | `workbench:owner-receipt:void` | 收款作废 | 31043 | P2b |
| 31322 | `workbench:owner-receipt:allocate` | 收款核销 | 31043 | P2b |
| 31323 | `workbench:retention:query` | 质保金查询 | 31044 | P2a |
| 31324 | `workbench:retention:create` | 质保金新增 | 31044 | P2b |
| 31325 | `workbench:retention:update` | 质保金修改 | 31044 | P2b |
| 31326 | `workbench:retention:delete` | 质保金删除 | 31044 | P2b |
| 31327 | `workbench:retention:approve` | 质保金审批 | 31044 | P2b |
| 31328 | `workbench:retention:void` | 质保金作废 | 31044 | P2b |
| 31329 | `workbench:retention:rate-update` | 当月比率维护 | 31044 | P2a |
| 31330 | `workbench:payment-plan:query` | 计划查询 | 31045 | P2b |
| 31331 | `workbench:payment-plan:create` | 计划新增 | 31045 | P2b |
| 31332 | `workbench:payment-plan:update` | 计划修改 | 31045 | P2b |
| 31333 | `workbench:payment-plan:delete` | 计划删除 | 31045 | P2b |
| 31334 | `workbench:payment-plan:generate` | 计划生成应收 | 31045 | P2b |
| 31335 | `workbench:reconciliation:query` | 对账查询 | 31046 | P2b |
| 31336 | `workbench:reconciliation:create` | 对账新增 | 31046 | P2b |
| 31337 | `workbench:reconciliation:update` | 对账修改 | 31046 | P2b |
| 31338 | `workbench:reconciliation:delete` | 对账删除 | 31046 | P2b |
| 31339 | `workbench:reconciliation:confirm` | 对账确认 | 31046 | P2b |
| 31340 | `workbench:reconciliation:void` | 对账作废 | 31046 | P2b |
| 31341 | `workbench:receivable-aging:query` | 账龄查询 | 31047 | P2b |

- 页面菜单 `permission=''`；按钮 `type=3` 带权限串；目录 `type=1`。
- 图标建议：BOQ `ep:list`、甲方结算 `ep:money`、计量 `ep:document-checked`（若无则 `ep:document`）、应收 `ep:tickets`、收款 `ep:wallet`、质保金 `ep:lock`、计划 `ep:calendar`、对账 `ep:files`、账龄 `ep:data-line`。
- 每批只插入已实现页面的菜单，避免 404；P2a 不插 31043/31045/31046/31047。

### 5.2 V19 / V20 菜单 SQL 形状

目录 + 页面 + 按钮：

```sql
-- 目录（31040）
INSERT INTO system_menu
  (id, name, permission, type, sort, parent_id, path, icon,
   component, component_name, status, visible, keep_alive, always_show,
   creator, create_time, updater, update_time, deleted)
VALUES (31040, '甲方结算', '', 1, 40, 597, 'owner-settle', 'ep:money',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- 页面（31041 月度计量）
INSERT INTO system_menu
  (id, name, permission, type, sort, parent_id, path, icon,
   component, component_name, status, visible, keep_alive, always_show,
   creator, create_time, updater, update_time, deleted)
VALUES (31041, '月度计量', '', 2, 1, 31040, 'measurement', 'ep:document',
        'workbench/finance/measurement/index', 'WorkbenchFinanceMeasurement',
        0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- 按钮（31309 计量审定）
INSERT INTO system_menu
  (id, name, permission, type, sort, parent_id, path, icon,
   component, component_name, status, visible, keep_alive, always_show,
   creator, create_time, updater, update_time, deleted)
VALUES (31309, '计量审定', 'workbench:measurement:approve', 3, 6, 31041, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
```

角色授权（role 1 与 role 300；V17 同样使用 `tenant_id=1`）：

```sql
-- role 1
INSERT INTO system_role_menu
  (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT v.id, 1, v.menu_id, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, 1
FROM (VALUES
  (14300, 31002),
  (14301, 31040),
  (14302, 31041),
  (14303, 31042),
  (14304, 31044),
  (14305, 31300),
  -- ... 31301-31315
  (14321, 31323),
  (14322, 31329)
) AS v(id, menu_id)
WHERE NOT EXISTS (
  SELECT 1 FROM system_role_menu rm WHERE rm.role_id = 1 AND rm.menu_id = v.menu_id
);

-- role 300：同菜单，ID 14400-14422
```

V19（P2a）授权：role 1 `14300-14322`，role 300 `14400-14422`，各 23 条。

V20（P2b）新增菜单：31043、31045、31046、31047 + 按钮 31316-31322、31324-31328、31330-31334、31335-31340、31341，共 28 条。

V20 授权：role 1 `14323-14350`，role 300 `14423-14450`，各 28 条。两批合计 role 1/300 各 51 条（102 条）。

迁移末尾：

```sql
-- V19
SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 12939), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 9099), true);

-- V20
SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 12939), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 9099), true);
```

### 5.3 角色授权

- role 1（super_admin）与 role 300（erp）均授予全部 P2 菜单；与 P1 一致。
- 单用户/小团队阶段不做项目级数据权限；`workbench_project_member` 仍只预留。
- 敏感字段：P2 无身份证/银行卡；对账/质保金无额外敏感权限。

### 5.4 权限清单

| 域 | 权限 |
|---|---|
| BOQ | `workbench:boq:query/create/update/delete` |
| 月度计量 | `workbench:measurement:query/create/update/delete/submit/approve/void` |
| 应收 | `workbench:receivable:query/create/update/delete/void` |
| 甲方收款 | `workbench:owner-receipt:query/create/update/delete/post/void/allocate` |
| 质保金 | `workbench:retention:query/create/update/delete/approve/void/rate-update` |
| 付款计划 | `workbench:payment-plan:query/create/update/delete/generate` |
| 对账 | `workbench:reconciliation:query/create/update/delete/confirm/void` |
| 账龄 | `workbench:receivable-aging:query` |

### 5.5 字典（V18）

字典类型 ID `722-739`（18 个），字典数据 ID `3204-3268`（65 条），预留至 `3299`。

| 类型 ID | 字典类型 | 值（排序：值=标签） |
|---|---|---|
| 722 | `workbench_boq_item_status` | 0=启用；20=停用 |
| 723 | `workbench_measurement_status` | 0=草稿；10=已申报；20=已审定；40=已作废 |
| 724 | `workbench_receivable_source_type` | MEASUREMENT=计量；SETTLEMENT=结算；RETAINAGE=质保金；ADVANCE=预付款；OPENING=期初；OTHER=其他 |
| 725 | `workbench_receivable_status` | 0=待收款；10=部分收款；20=已收清；40=已作废 |
| 726 | `workbench_owner_receipt_type` | ADVANCE=预收款；PROGRESS=进度款；SETTLEMENT=结算款；RETENTION=质保金；OTHER=其他 |
| 727 | `workbench_settlement_type` | CASH=现金；OWNER_DIRECT_PAY=甲方直付；ACCEPTANCE_BILL=承兑汇票；MATERIAL_OFFSET=材料抵扣；OTHER=其他 |
| 728 | `workbench_owner_receipt_status` | 0=草稿；10=已过账；40=已作废 |
| 729 | `workbench_retention_type` | QUALITY=质量保证金；PERFORMANCE=履约保证金；WAGE_DEPOSIT=农民工工资保证金；OTHER=其他 |
| 730 | `workbench_retention_status` | 0=计提中；10=已结算；20=已释放完毕 |
| 731 | `workbench_retention_release_type` | PARTIAL=部分释放；FULL=全额释放 |
| 732 | `workbench_retention_adjustment_type` | SETTLEMENT=竣工结算调整；MANUAL=人工调整 |
| 733 | `workbench_retention_doc_status` | 0=草稿；10=已审批；40=已作废 |
| 734 | `workbench_payment_plan_stage` | ADVANCE=预付款；PROGRESS=进度款；SETTLEMENT=结算款；RETENTION=质保金；OTHER=其他 |
| 735 | `workbench_payment_plan_status` | 0=未执行；10=已生成应收；40=已作废 |
| 736 | `workbench_due_date_source` | PLAN=付款计划；TERMS=合同账期；MANUAL=手工指定 |
| 737 | `workbench_reconciliation_status` | 0=草稿；10=已确认；40=已作废 |
| 738 | `workbench_reconciliation_biz_type` | CONTRACT=合同；MEASUREMENT=计量；RECEIVABLE=应收（其他来源）；INVOICE=发票；RECEIPT=收款；ADJUSTMENT=调整 |
| 739 | `workbench_receipt_allocation_status` | 0=正常；40=已作废 |

> `workbench_fin_retention_rate.status`（0 启用 / 20 停用）复用系统既有 `common_status` 字典，不新增字典类型；若目标库无该字典，则在 V18 补 1 个 `workbench_retention_rate_status`（类型 ID 740，数据 ID 3268-3269），本文按复用 `common_status` 执行。

SQL 形状（沿用 V14）：

```sql
INSERT INTO system_dict_type
  (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time)
VALUES (723, '计量状态', 'workbench_measurement_status', 0, NULL,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_dict_data
  (id, sort, label, value, dict_type, status, color_type, css_class, remark,
   creator, create_time, updater, update_time, deleted)
VALUES (3205, 2, '已申报', '10', 'workbench_measurement_status', 0, '', '', NULL,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
```

字典数据 ID 按上表顺序连续分配 `3204-3268`；状态类值用字符串存储（与 V14 一致），Java 枚举/Service 仍按数值校验。迁移末尾推进：

```sql
SELECT setval('system_dict_type_seq', COALESCE((SELECT MAX(id) FROM system_dict_type), 352), true);
SELECT setval('system_dict_data_seq', COALESCE((SELECT MAX(id) FROM system_dict_data), 1634), true);
```

---

## 6. 后端接口清单

### 6.1 包结构

沿用 `cn.iocoder.yudao.module.workbench`，新代码放现有 `finance` 域，避免新开一级域：

```text
controller/admin/finance/
  WorkbenchBoqItemController.java
  WorkbenchMeasurementController.java
  WorkbenchFinReceivableController.java
  WorkbenchFinOwnerReceiptController.java
  WorkbenchFinRetentionController.java
  WorkbenchFinPaymentPlanController.java
  WorkbenchFinReconciliationController.java
  WorkbenchFinReceivableAgingController.java
  vo/boq/... vo/measurement/... vo/receivable/...
  vo/receipt/... vo/retention/... vo/plan/... vo/reconciliation/... vo/aging/...
service/finance/
  WorkbenchBoqItemService(+Impl)
  WorkbenchMeasurementService(+Impl)
  WorkbenchFinReceivableService(+Impl)
  WorkbenchFinOwnerReceiptService(+Impl)
  WorkbenchFinRetentionService(+Impl)
  WorkbenchFinPaymentPlanService(+Impl)
  WorkbenchFinReconciliationService(+Impl)
  WorkbenchFinReceivableAgingService(+Impl)
dal/dataobject/finance/
dal/mysql/finance/
enums/
```

新增枚举：

- `BoqItemStatusEnum`（0/20）
- `MeasurementStatusEnum`（0/10/20/40）
- `ReceivableSourceTypeEnum`（MEASUREMENT/SETTLEMENT/RETAINAGE/ADVANCE/OPENING/OTHER）
- `ReceivableStatusEnum`（0/10/20/40）
- `OwnerReceiptTypeEnum`（ADVANCE/PROGRESS/SETTLEMENT/RETENTION/OTHER）
- `SettlementTypeEnum`（CASH/OWNER_DIRECT_PAY/ACCEPTANCE_BILL/MATERIAL_OFFSET/OTHER）
- `OwnerReceiptStatusEnum`（0/10/40）
- `ReceiptAllocationStatusEnum`（0/40）
- `RetentionTypeEnum`、`RetentionStatusEnum`、`RetentionReleaseTypeEnum`、`RetentionAdjustmentTypeEnum`、`RetentionDocStatusEnum`
- `PaymentPlanStageEnum`、`PaymentPlanStatusEnum`
- `DueDateSourceEnum`（PLAN/TERMS/MANUAL）
- `ReconciliationStatusEnum`、`ReconciliationBizTypeEnum`
- `DocumentBizTypeConstants` 新增：`BOQ_ITEM`、`MEASUREMENT`、`RECEIVABLE`、`OWNER_RECEIPT`、`RETENTION_RELEASE`、`RETENTION_ADJUSTMENT`、`PAYMENT_PLAN`、`RECONCILIATION`。

### 6.2 Controller 路径

| Controller | 方法 | 路径 | 权限 | 关键 VO/说明 |
|---|---|---|---|---|
| `WorkbenchBoqItemController` | GET | `/workbench/boq-item/page` | `workbench:boq:query` | `BoqItemPageReqVO{projectId,contractId,itemCode,itemName,status}`；`BoqItemRespVO` 全字段 + `projectName/contractName/remainingQuantity` |
| | GET | `/workbench/boq-item/get` | `workbench:boq:query` | `id` |
| | GET | `/workbench/boq-item/list-by-contract` | `workbench:boq:query` | `contractId, onlyLeaf=true, status=0`，返回 `BoqItemSimpleRespVO{id,no,itemCode,itemName,unit,quantity,measuredQuantity,unitPrice}` |
| | POST | `/workbench/boq-item/create` | `workbench:boq:create` | `BoqItemSaveReqVO{projectId,contractId,parentId,itemCode,itemName,wbsCode,unit,quantity,unitPrice,status,sort,remark}`；`no` 后端生成 |
| | PUT | `/workbench/boq-item/update` | `workbench:boq:update` | 同上 + `id` |
| | DELETE | `/workbench/boq-item/delete` | `workbench:boq:delete` | `id` |
| `WorkbenchMeasurementController` | GET | `/workbench/measurement/page` | `workbench:measurement:query` | `MeasurementPageReqVO{projectId,contractId,periodYm,status,measureDate[]}` |
| | GET | `/workbench/measurement/get` | `workbench:measurement:query` | 头 + `items[]` |
| | GET | `/workbench/measurement/list-items` | `workbench:measurement:query` | `measurementId` |
| | POST | `/workbench/measurement/create` | `workbench:measurement:create` | `MeasurementSaveReqVO{projectId,contractId,periodYm,measureDate,remark,items[]}`；行 `{boqItemId,declaredQuantity,approvedQuantity?,remark}` |
| | PUT | `/workbench/measurement/update` | `workbench:measurement:update` | 同上 + `id`；仅草稿 |
| | DELETE | `/workbench/measurement/delete` | `workbench:measurement:delete` | `id`；仅草稿 |
| | POST | `/workbench/measurement/submit` | `workbench:measurement:submit` | `id`；刷新快照、冻结当月质保金率 |
| | POST | `/workbench/measurement/approve` | `workbench:measurement:approve` | `MeasurementApproveReqVO{id,items[{id,approvedQuantity}],deductAdvanceAmount,deductMaterialAmount,deductPenaltyAmount,deductOtherAmount,paymentPlanId,dueDate,comment}`；质保金扣款由后端算 |
| | POST | `/workbench/measurement/void` | `workbench:measurement:void` | `id`；反冲 BOQ/质保金/应收 |
| `WorkbenchFinReceivableController` | GET | `/workbench/receivable/page` | `workbench:receivable:query` | `ReceivablePageReqVO{no,projectId,contractId,customerId,sourceType,status,dueDate[]}` |
| | GET | `/workbench/receivable/get` | `workbench:receivable:query` | `id` |
| | GET | `/workbench/receivable/list-unreceived` | `workbench:receivable:query` | `projectId,contractId`；返回分配选择器 `{id,no,dueDate,amount,receivedAmount,unreceivedAmount}` |
| | POST | `/workbench/receivable/create` | `workbench:receivable:create` | `ReceivableSaveReqVO{projectId,contractId,customerId,sourceType(SETTLEMENT/ADVANCE/OPENING/OTHER),receivableDate,dueDate,amount,remark}` |
| | PUT | `/workbench/receivable/update` | `workbench:receivable:update` | 同上 + `id`；金额仅未收款可改 |
| | DELETE | `/workbench/receivable/delete` | `workbench:receivable:delete` | `id`；仅无来源、无分配 |
| | POST | `/workbench/receivable/void` | `workbench:receivable:void` | `id`；仅手工来源、未收款 |
| `WorkbenchFinOwnerReceiptController` | GET | `/workbench/owner-receipt/page` | `workbench:owner-receipt:query` | `OwnerReceiptPageReqVO{no,projectId,contractId,customerId,receiptType,settlementType,status,receiptDate[]}` |
| | GET | `/workbench/owner-receipt/get` | `workbench:owner-receipt:query` | 头 + `allocations[]` |
| | POST | `/workbench/owner-receipt/create` | `workbench:owner-receipt:create` | `OwnerReceiptSaveReqVO{projectId,contractId,customerId,receiptType,settlementType,accountId,receiptDate,amount,bankTxnNo,remark,allocations[{receivableId,amount,remark}]}` |
| | PUT | `/workbench/owner-receipt/update` | `workbench:owner-receipt:update` | 同上 + `id`；仅草稿 |
| | DELETE | `/workbench/owner-receipt/delete` | `workbench:owner-receipt:delete` | `id`；仅草稿 |
| | POST | `/workbench/owner-receipt/post` | `workbench:owner-receipt:post` | `id`；应用分配、置已过账 |
| | POST | `/workbench/owner-receipt/allocate` | `workbench:owner-receipt:allocate` | `ReceiptAllocationReqVO{receiptId,items[{receivableId,amount,remark}]}`；已过账追加分配 |
| | POST | `/workbench/owner-receipt/void` | `workbench:owner-receipt:void` | `id`；反冲分配 |
| `WorkbenchFinRetentionController` | GET | `/workbench/retention/page` | `workbench:retention:query` | `RetentionPageReqVO{projectId,contractId,retentionType,status}` |
| | GET | `/workbench/retention/get` | `workbench:retention:query` | `id` 或 `contractId` |
| | GET | `/workbench/retention/rate/page` | `workbench:retention:query` | `periodYm` 可选 |
| | GET | `/workbench/retention/rate/get` | `workbench:retention:query` | `periodYm` |
| | POST | `/workbench/retention/rate/save` | `workbench:retention:rate-update` | `RetentionRateSaveReqVO{id?,periodYm,rate,status,remark}`；按 period 唯一 upsert |
| | DELETE | `/workbench/retention/rate/delete` | `workbench:retention:rate-update` | `id` |
| | POST | `/workbench/retention/settle` | `workbench:retention:approve` | `RetentionSettleReqVO{retentionId,finalSettlementAmount,contractRetentionRate?,reason}`；返回 `adjustmentId` |
| | GET | `/workbench/retention/release/page` | `workbench:retention:query` | `RetentionReleasePageReqVO{retentionId,projectId,contractId,status}` |
| | GET | `/workbench/retention/release/get` | `workbench:retention:query` | `id` |
| | POST | `/workbench/retention/release/create` | `workbench:retention:create` | `RetentionReleaseSaveReqVO{retentionId,releaseDate,releaseType,amount,remark}` |
| | PUT | `/workbench/retention/release/update` | `workbench:retention:update` | 同上 + `id`；仅草稿 |
| | DELETE | `/workbench/retention/release/delete` | `workbench:retention:delete` | `id`；仅草稿 |
| | POST | `/workbench/retention/release/approve` | `workbench:retention:approve` | `id`；生成 RETAINAGE 应收 |
| | POST | `/workbench/retention/release/void` | `workbench:retention:void` | `id`；下游未收款 |
| | GET | `/workbench/retention/adjustment/page` | `workbench:retention:query` | `RetentionAdjustmentPageReqVO{retentionId,projectId,contractId,adjustmentType,status}` |
| | GET | `/workbench/retention/adjustment/get` | `workbench:retention:query` | `id` |
| | POST | `/workbench/retention/adjustment/create` | `workbench:retention:create` | `RetentionAdjustmentSaveReqVO{retentionId,adjustmentType(MANUAL),adjustmentDate,amount,reason,remark}` |
| | PUT | `/workbench/retention/adjustment/update` | `workbench:retention:update` | 同上 + `id`；仅草稿 |
| | DELETE | `/workbench/retention/adjustment/delete` | `workbench:retention:delete` | `id`；仅草稿 |
| | POST | `/workbench/retention/adjustment/approve` | `workbench:retention:approve` | `id` |
| | POST | `/workbench/retention/adjustment/void` | `workbench:retention:void` | `id`；仅草稿 |
| `WorkbenchFinPaymentPlanController` | GET | `/workbench/payment-plan/page` | `workbench:payment-plan:query` | `PaymentPlanPageReqVO{projectId,contractId,planStage,status,dueDate[]}` |
| | GET | `/workbench/payment-plan/get` | `workbench:payment-plan:query` | `id` |
| | POST | `/workbench/payment-plan/create` | `workbench:payment-plan:create` | `PaymentPlanSaveReqVO{projectId,contractId,planStage,planName,dueDate,amount,percent,paymentCondition,sort,remark}` |
| | PUT | `/workbench/payment-plan/update` | `workbench:payment-plan:update` | 同上 + `id`；仅未执行 |
| | DELETE | `/workbench/payment-plan/delete` | `workbench:payment-plan:delete` | `id`；仅未执行 |
| | POST | `/workbench/payment-plan/generate-receivable` | `workbench:payment-plan:generate` | `id`；生成应收并回写计划 |
| `WorkbenchFinReconciliationController` | GET | `/workbench/reconciliation/page` | `workbench:reconciliation:query` | `ReconciliationPageReqVO{no,projectId,contractId,customerId,status,periodStart,periodEnd}` |
| | GET | `/workbench/reconciliation/get` | `workbench:reconciliation:query` | 头 + `items[]` |
| | POST | `/workbench/reconciliation/create` | `workbench:reconciliation:create` | `ReconciliationSaveReqVO{projectId,contractId,periodStart,periodEnd,remark}` |
| | PUT | `/workbench/reconciliation/update` | `workbench:reconciliation:update` | 同上 + `id`；仅草稿 |
| | DELETE | `/workbench/reconciliation/delete` | `workbench:reconciliation:delete` | `id`；仅草稿 |
| | POST | `/workbench/reconciliation/generate` | `workbench:reconciliation:update` | `id`；重算期初/明细/表头（仅草稿） |
| | PUT | `/workbench/reconciliation/update-items` | `workbench:reconciliation:update` | `ReconciliationItemUpdateReqVO{reconciliationId,items[{id,theirAmount,description}]}`；仅草稿 |
| | POST | `/workbench/reconciliation/add-adjustment-item` | `workbench:reconciliation:update` | 草稿新增 `biz_type=ADJUSTMENT` 行 |
| | POST | `/workbench/reconciliation/confirm` | `workbench:reconciliation:confirm` | `id,comment`；锁定 |
| | POST | `/workbench/reconciliation/void` | `workbench:reconciliation:void` | `id`；仅草稿 |
| `WorkbenchFinReceivableAgingController` | GET | `/workbench/receivable-aging/summary` | `workbench:receivable-aging:query` | `AgingReqVO{asOfDate,projectId,contractId,customerId}`；返回各桶 + `retentionBalance` |
| | GET | `/workbench/receivable-aging/detail` | `workbench:receivable-aging:query` | 同上；返回明细分页/列表 |

### 6.3 Service 关键方法与事务/行锁

| Service | 关键方法 | 事务/锁 |
|---|---|---|
| `WorkbenchBoqItemServiceImpl` | `create/update/delete/get/page/listByContract` | 写：校验合同/项目；更新/删除带条件或先锁；删除校验 `measured_quantity=0`；不锁计量行 |
| `WorkbenchMeasurementServiceImpl` | `create/update/delete/submit/approve/void/get/page/getItems` | 写均 `@Transactional`；submit/approve/void 先 `selectByIdForUpdate`；approve 锁 BOQ 行（升序）→ 质保金台账 → 生成应收；void 锁应收 → BOQ → 质保金 |
| `WorkbenchFinReceivableServiceImpl` | `createManual/update/delete/void/page/listUnreceived/get` | 写 `@Transactional`；update/void 锁应收；自动应收由计量/释放服务内部调用，不暴露手工入口 |
| `WorkbenchFinOwnerReceiptServiceImpl` | `create/update/delete/post/allocate/void/get/page` | post/allocate/void 锁收款头 → 应收（id 升序）；草稿分配不更新应收；post 应用分配 |
| `WorkbenchFinRetentionServiceImpl` | `get/page/rate* /release* /adjustment* /settle` | 台账更新锁 retention；release approve 锁 release → retention → 生成应收；adjustment approve 锁 adjustment → retention；settle 锁 retention 并生成调整草稿 |
| `WorkbenchFinPaymentPlanServiceImpl` | `create/update/delete/generateReceivable/page/get` | generate 锁 plan → 生成应收 → 回写；update/delete 仅 status=0 |
| `WorkbenchFinReconciliationServiceImpl` | `create/update/delete/generate/updateItems/addAdjustmentItem/confirm/void/get/page` | generate/confirm/void 锁头；generate 先删草稿明细再汇总；confirm 汇总后置 10，之后不可写 |
| `WorkbenchFinReceivableAgingServiceImpl` | `summary/detail` | 只读；无锁；SQL 聚合 |
| `WorkbenchFundLedgerServiceImpl` | `getFundLedgerSummary`（改造） | 只读；增加 CASH 收款汇总与累计计算 |

### 6.4 错误码段

沿用 `1-031-xxx-xxx`。P2 使用 `090-097`：

| 段 | 域 | 错误码示例 |
|---|---|---|
| 090 | BOQ | `1_031_090_000 BOQ_ITEM_NOT_EXISTS`；`090_001 NO_EXISTS`；`090_002 ITEM_CODE_EXISTS`；`090_003 CONTRACT_INVALID`；`090_004 AMOUNT_INVALID`；`090_005 UPDATE_FAIL_MEASURED`；`090_006 DELETE_FAIL_MEASURED`；`090_007 OVER_MEASURE`；`090_008 STATUS_INVALID`；`090_009 LEAF_REQUIRED` |
| 091 | 月度计量 | `091_000 NOT_EXISTS`；`091_001 PERIOD_EXISTS`；`091_002 STATUS_INVALID`；`091_003 ITEM_EMPTY`；`091_004 ITEM_INVALID`；`091_005 ITEM_DUPLICATE`；`091_006 UPDATE_FAIL_NOT_DRAFT`；`091_007 DELETE_FAIL_NOT_DRAFT`；`091_008 SUBMIT_FAIL_STATUS`；`091_009 APPROVE_FAIL_STATUS`；`091_010 APPROVED_EXCEED_DECLARED`；`091_011 DEDUCTION_INVALID`；`091_012 VOID_FAIL_STATUS`；`091_013 VOID_FAIL_RECEIVED`；`091_014 PERIOD_INVALID`；`091_015 CONTRACT_INVALID`；`091_016 APPROVE_ITEM_MISMATCH`；`091_017 NET_NEGATIVE` |
| 092 | 应收 | `092_000 NOT_EXISTS`；`092_001 AMOUNT_INVALID`；`092_002 SOURCE_TYPE_INVALID`；`092_003 STATUS_INVALID`；`092_004 UPDATE_FAIL_RECEIVED`；`092_005 DELETE_FAIL_RECEIVED`；`092_006 VOID_FAIL_RECEIVED`；`092_007 SOURCE_EXISTS`；`092_008 DUE_DATE_INVALID`；`092_009 VOID_FAIL_SOURCE`；`092_010 PROJECT_MISMATCH`；`092_011 STATUS_NOT_ALLOW_ALLOCATE`；`092_012 RECEIVED_AMOUNT_INVALID` |
| 093 | 收款/核销 | `093_000 NOT_EXISTS`；`093_001 AMOUNT_INVALID`；`093_002 TYPE_INVALID`；`093_003 SETTLEMENT_TYPE_INVALID`；`093_004 ACCOUNT_REQUIRED`；`093_005 ACCOUNT_NOT_ALLOWED`；`093_006 UPDATE_FAIL_NOT_DRAFT`；`093_007 DELETE_FAIL_NOT_DRAFT`；`093_008 POST_FAIL_STATUS`；`093_009 VOID_FAIL_STATUS`；`093_010 ALLOCATION_EMPTY`；`093_011 ALLOCATION_AMOUNT_INVALID`；`093_012 ALLOCATION_EXCEED_UNALLOCATED`；`093_013 ALLOCATION_EXCEED_UNRECEIVED`；`093_014 ALLOCATION_DUPLICATE`；`093_015 ALLOCATION_RECEIVABLE_INVALID`；`093_016 ALLOCATION_PROJECT_MISMATCH`；`093_017 ALLOCATION_CONTRACT_MISMATCH` |
| 094 | 质保金 | `094_000 NOT_EXISTS`；`094_001 RATE_NOT_EXISTS`；`094_002 RATE_INVALID`；`094_003 RATE_EXISTS`；`094_004 BALANCE_NEGATIVE`；`094_005 RELEASE_NOT_EXISTS`；`094_006 RELEASE_AMOUNT_INVALID`；`094_007 RELEASE_EXCEED_BALANCE`；`094_008 RELEASE_STATUS_INVALID`；`094_009 RELEASE_VOID_FAIL_RECEIVED`；`094_010 ADJUSTMENT_NOT_EXISTS`；`094_011 ADJUSTMENT_AMOUNT_INVALID`；`094_012 ADJUSTMENT_STATUS_INVALID`；`094_013 SETTLE_AMOUNT_INVALID`；`094_014 SETTLE_FAIL_RELEASED`；`094_015 RELEASE_RECEIVABLE_EXISTS`；`094_016 ADJUSTMENT_APPROVED_NOT_VOIDABLE`；`094_017 SETTLE_FAIL_STATUS`；`094_018 TARGET_INVALID` |
| 095 | 付款计划 | `095_000 NOT_EXISTS`；`095_001 AMOUNT_INVALID`；`095_002 STAGE_INVALID`；`095_003 STATUS_INVALID`；`095_004 UPDATE_FAIL_LINKED`；`095_005 DELETE_FAIL_LINKED`；`095_006 DUE_DATE_INVALID`；`095_007 GENERATE_FAIL_STATUS`；`095_008 CONTRACT_INVALID` |
| 096 | 对账 | `096_000 NOT_EXISTS`；`096_001 PERIOD_INVALID`；`096_002 PERIOD_EXISTS`；`096_003 PERIOD_OVERLAP`；`096_004 STATUS_INVALID`；`096_005 UPDATE_FAIL_CONFIRMED`；`096_006 DELETE_FAIL_CONFIRMED`；`096_007 CONFIRM_FAIL_STATUS`；`096_008 ITEM_EMPTY`；`096_009 ITEM_AMOUNT_INVALID`；`096_010 ITEM_BIZ_TYPE_INVALID`；`096_011 BALANCE_MISMATCH`；`096_012 VOID_FAIL_CONFIRMED`；`096_013 ITEM_DUPLICATE`；`096_014 CONTRACT_INVALID` |
| 097 | 账龄 | `097_000 DATE_INVALID`；`097_001 DATE_REQUIRED` |

不启用 `0Ax` 段；`090-097` 已足够，后续保留 `098/099`。

### 6.5 单据事件

在 `WorkbenchDocumentEventService` 记录：

| biz_type | 事件 |
|---|---|
| `BOQ_ITEM` | CREATE/UPDATE/DELETE |
| `MEASUREMENT` | CREATE/UPDATE/SUBMIT/APPROVE/VOID |
| `RECEIVABLE` | CREATE/UPDATE/VOID |
| `OWNER_RECEIPT` | CREATE/UPDATE/POST/ALLOCATE/VOID |
| `RETENTION_RELEASE` | CREATE/UPDATE/APPROVE/VOID |
| `RETENTION_ADJUSTMENT` | CREATE/UPDATE/APPROVE/VOID |
| `PAYMENT_PLAN` | CREATE/UPDATE/GENERATE/VOID |
| `RECONCILIATION` | CREATE/UPDATE/GENERATE/CONFIRM/VOID |

事件与业务更新同事务；`from_status/to_status` 传数值；`comment` 存审批意见/差异说明。

---

## 7. 前端页面清单

### 7.1 路由/组件与 API

| 页面 | 组件路径 | API/类型 |
|---|---|---|
| BOQ 清单 | `views/workbench/finance/boq/index.vue` | `api/workbench/owner-finance/index.ts` → `WorkbenchOwnerFinanceApi.BoqItem*` |
| 月度计量 | `views/workbench/finance/measurement/index.vue` | 同上 → `Measurement*` |
| 应收台账 | `views/workbench/finance/receivable/index.vue` | 同上 → `Receivable*` |
| 甲方收款 | `views/workbench/finance/owner-receipt/index.vue` | 同上 → `OwnerReceipt*`、`ReceiptAllocation*` |
| 质保金 | `views/workbench/finance/retention/index.vue` | 同上 → `Retention*`、`RetentionRate*`、`RetentionRelease*`、`RetentionAdjustment*` |
| 付款计划 | `views/workbench/finance/payment-plan/index.vue` | 同上 → `PaymentPlan*` |
| 甲方对账 | `views/workbench/finance/reconciliation/index.vue` | 同上 → `Reconciliation*` |
| 应收账龄 | `views/workbench/finance/receivable-aging/index.vue` | 同上 → `Aging*` |

- 新增 `views/workbench/finance/owner-constants.ts`：P2 字典常量、状态/类型选项、`formatMoney`/`formatPercent` 复用现有 `finance/constants.ts`。
- 新增 `api/workbench/owner-finance/index.ts`（namespace `WorkbenchOwnerFinanceApi`），不改动 P1 `api/workbench/finance/index.ts`（资金台账仅改页面展示）。
- 列表统一 `useVbenVxeGrid`；表单/审批统一 `useVbenModal` + `useVbenForm`；按钮 `TableAction` + `auth: ['workbench:xxx:yyy']`；页面 `defineOptions({ name: 'WorkbenchFinanceXxx' })` 与菜单 `component_name` 一致。
- 金额 `formatMoney`（2 位）；比率显示百分比（`0.03` → `3.00%`），提交时除以 100 转小数；日期 `YYYY-MM-DD`，期间 `YYYY-MM`。

### 7.2 页面明细

#### 7.2.1 BOQ 清单

- 搜索：项目、合同、清单编码/名称、状态。
- 列：内部号 `no`、清单编码 `itemCode`、名称、WBS、单位、清单数量、单价、金额、累计计量数量、剩余数量（`quantity - measuredQuantity`）、状态、操作。
- 表单：项目/合同（项目随合同联动，或合同选择后带出项目）、父项（ApiSelect 同合同叶子/根）、清单编码、名称、WBS、单位、数量、单价、状态、排序、备注。
- 操作：新增/编辑/删除；`workbench:boq:create/update/delete`；已计量行的删除按钮禁用并提示。
- 详情：只读展示累计计量/剩余量；供计量页选择。

#### 7.2.2 月度计量

- 搜索：项目、合同、期间（MonthPicker）、状态、计量日期范围。
- 列：单号、项目、合同、期间、计量日期、申报金额、审定金额、扣款合计、净额、当月质保金率、状态、操作。
- 表单（草稿）：头（项目/合同/期间/计量日期/备注）+ 明细网格：
  - 新增行：按合同选择启用叶子 BOQ；显示清单编码/名称/单位/剩余数量；
  - 申报数量可编辑；单价只读；申报金额自动算；
  - 审定数量在草稿可留空/预填，审定时必填。
- 审定弹窗：
  - 明细表：申报数量、审定数量（InputNumber，上限申报）、单价、审定金额；
  - 扣款：预付款扣回、甲供材扣款、罚款、其他扣款（InputNumber，>=0）；
  - 质保金扣款只读（按当月率计算）、扣款合计、净额；
  - 付款计划（可选，ApiSelect 同合同 status=0）、到期日（可选，默认按计划/账期预览）；
  - 审定意见。
- 操作：新增/编辑/删除/提交/审定/作废/详情；权限逐一对应。
- 状态为 10 可审定/作废；状态 20 只能作废；作废前提示会反冲应收/质保金/BOQ。

#### 7.2.3 应收台账

- 搜索：应收号、项目、合同、客户、来源、状态、到期日范围。
- 列：应收号、项目、合同、客户、来源、来源单号、应收日期、到期日、到期日来源、金额、已收、未收、状态、操作。
- 手工新增/编辑表单：项目、合同、客户、来源（仅 SETTLEMENT/ADVANCE/OPENING/OTHER）、应收日期、到期日、金额、备注；到期日来源固定 MANUAL。
- 操作：新增/编辑/删除/作废/收款（跳转收款表单并预填本应收）；自动来源行只读，作废按钮禁用，提示“请作废源单”。
- 详情：展示分配记录（收款号、收款日期、金额、状态）。

#### 7.2.4 甲方收款

- 搜索：收款号、项目、合同、客户、收款类型、结算方式、状态、收款日期范围。
- 列：收款号、项目、合同、客户、收款类型、结算方式、账户、收款日期、金额、已分配、未分配、状态、操作。
- 表单：
  - 头：项目、合同（可空）、客户、收款类型、结算方式、账户（仅 CASH 显示且必填；其他方式隐藏并清空）、收款日期、金额、银行流水号、备注；
  - 核销网格：选择同项目/同合同（若头合同非空）未收应收；显示应收号/到期日/未收金额；输入分配金额，实时汇总已分配/未分配；分配总额不得超过收款金额和各行未收。
- 操作：新增/编辑/删除/过账/作废/核销/详情；已过账的「核销」弹窗用于追加分配（预收）。
- 作废提示：会反冲所有应收；已核销的应收恢复未收。

#### 7.2.5 质保金

页签：

1. **台账**
   - 搜索：项目、合同、类型、状态。
   - 列：台账号、项目、合同、类型、最终结算额、合同比例、目标金额、累计已扣、累计调整、累计已释放、余额、状态、操作。
   - 操作：详情、结算确认（status=0 且 released=0）、新增释放、新增调整。
2. **当月比率**
   - 搜索：期间。
   - 列：期间、比率（百分比）、状态、备注、操作。
   - 表单：期间（MonthPicker）、比率（百分比输入，0-100）、状态、备注；保存按期间 upsert。
3. **释放**
   - 列：释放号、合同、释放日期、类型、金额、关联应收、状态、操作。
   - 操作：新增/编辑/删除/审批/作废；审批生成应收。
4. **调整**
   - 列：调整号、合同、类型、调整日期、金额（正负）、原因、状态、操作。
   - 操作：新增/编辑/删除/审批/作废（仅草稿）。
5. **结算确认弹窗**：最终结算金额、合同最终比例（默认合同值）、预览目标金额/当前已扣/差额；提交后生成结算调整草稿，提示去审批。

#### 7.2.6 付款计划

- 搜索：项目、合同、阶段、状态、到期日范围。
- 列：计划号、项目、合同、阶段、名称、到期日、金额、比例、条件、状态、关联应收、操作。
- 表单：项目/合同、阶段、名称、到期日、金额、比例（0-100%）、付款条件、排序、备注。
- 操作：新增/编辑/删除（仅未执行）、生成应收（仅未执行）、详情；生成前确认金额/到期日。

#### 7.2.7 甲方对账

- 搜索：对账号、项目、合同、客户、状态、期间。
- 列：对账号、项目、合同、客户、期间、期初、本期我方、本期甲方、差异、期末、状态、操作。
- 表单（草稿）：项目/合同、期间起止、备注；保存后点「生成明细」，按 §4.8 拉取数据。
- 明细网格：业务类型、单号、日期、方向、我方金额（只读）、甲方金额（可编辑）、差异、说明；底部「新增调整行」（类型 ADJUSTMENT，方向 ±1，双方金额/说明）。
- 操作：新增/编辑/删除/生成明细/确认/作废；确认后只读，差异非 0 必须填写备注。
- 附件：复用 `workbench_fin_attachment` 上传组件（bizType=RECONCILIATION）。

#### 7.2.8 应收账龄

- 筛选：基准日（默认今天）、项目、合同、客户。
- 顶部汇总：未收总额、未到期、0-30、31-60、61-90、91-180、180+、质保金余额（单列）。
- 明细网格：客户、项目、合同、应收号、到期日、金额、已收、未收、逾期天数、账龄桶。
- 只读，无新增/编辑；权限 `workbench:receivable-aging:query`。
- 质保金余额可点开按合同明细（台账号、合同、余额、状态），不进入账龄桶。

### 7.3 资金流水页改造

- 在 `views/workbench/finance/fund-ledger/index.vue` 的 Descriptions 中增加一项「项目收款」，展示 `summary.workbenchReceiptAmount`，格式化复用现有 `formatMoney`。
- 后端 `workbenchReceiptAmount` 由 CASH 已过账收款汇总；页面无需其他改动。
- 若表格流水明细后续需要列出 workbench 收款，P2 只做汇总，不新增流水明细接口。

### 7.4 前端约定

- 复用 `useVbenVxeGrid`、`useVbenModal`、`useVbenForm`、`TableAction`、`Page`；不引入新表格库。
- 所有金额输入使用 `InputNumber`，`precision=2`（前端展示），后端按 6 位接收/计算；比率输入用百分比、`precision=2`，提交除以 100。
- 按钮权限严格按 §5.4；页面内操作（应收→收款、质保金→释放/调整）使用目标单据权限。
- 状态/类型下拉优先使用 `getDictOptions('<type>', 'string'|'number')`；本地 `owner-constants.ts` 只放字典无法覆盖的计算标签/映射。
- 表单校验：项目/合同/日期/金额/数量必填；金额 >0；数量 >=0；分配金额 <= 未收/未分配；对账期间起 <= 止。

---

## 8. 金用例与验收

> 每条给出可复现数据与预期；验收时把命令/读数写入 `docs/local-business-p2-report.md`（P2a/P2b 可各一份）。

### 8.1 金用例（18 条）

**A. BOQ 与计量**

1. **BOQ 不超量**：合同 C1、BOQ 行 Q1 数量 100、单价 500。计量 M1 审定 60 → `measured_quantity=60`；M2 审定 50 被拒（`090_007`）；作废 M1 后再审 M2 50 → 成功，累计 50。
2. **计量净额与扣款**：Q1 100×500=50,000；扣预付款 5,000、甲供材 3,000、质保金 3%（1,500）、罚款 500、其他 0 → `deduction_amount=10,000`、`net_amount=40,000`。同合同同期间再建计量被拒（`091_001`）；审定数量 110 被拒（`091_010`/`090_007`）。
3. **质保金月率快照**：2026-11 比率 3%、2026-12 比率 5%；两月各审定 100,000 → 扣 3,000/5,000；2027-01 改比率不影响 11/12 月计量快照。
4. **审定生成应收 + 计划到期日**：付款计划 P1（合同 C1、阶段 PROGRESS、到期 2026-12-31、金额 40,000、status=0）；计量净额 40,000 审定 → 应收 40,000、`due_date=2026-12-31`、`due_date_source=PLAN`、`payment_plan_id=P1`；P1 status=10、`receivable_id=应收 id`；再次审定被拒，应收仅 1 条。
5. **账期兜底**：无计划、合同 `payment_days=45`、计量日期 2026-11-10 → 应收到期 2026-12-25、`due_date_source=TERMS`。
6. **计量作废反冲**：M 审定净额 50,000、质保金 1,500、应收 50,000 未收款 → 作废 M：应收 status=40、BOQ `measured_quantity` 减少、质保金 `retained_amount` 减少、余额重算；若应收已有分配 → 作废被拒（`091_013`）。

**B. 收款与核销**

7. **多对多核销**：应收 R1 100,000、R2 50,000；收款 SK1 120,000 分配 R1 80,000、R2 40,000 → R1 已收 80,000/未收 20,000（部分）、R2 40,000/10,000（部分）；SK1 已分配 120,000/未分配 0。收款 SK2 30,000 分配 R1 20,000、R2 10,000 → 两张应收均收清（20），SK2 未分配 0。
8. **超付/超核销/重复**：收款 50,000 分配 60,000 → `093_012`；应收未收 30,000 分配 40,000 → `093_013`；同一收款+应收再次分配 → `093_014`；金额 0/负数 → `093_011`。
9. **现金/非现金台账**：CASH 收款 100,000 过账 → 资金台账 `workbenchReceiptAmount=100,000`、余额 +100,000；OWNER_DIRECT_PAY 50,000 过账 → 应收减少 50,000，但台账仍只 +100,000；草稿/作废的 CASH 收款不计。
10. **收款作废反冲**：已过账 SK1 120,000 分配 R1/R2 → 作废 SK1：分配行 status=40、R1/R2 恢复未收、台账 `workbenchReceiptAmount` 减 120,000；作废单不能再次过账（`093_008`）；新建 SK3 可正常收。
11. **并发核销**：应收 R 100,000；两个并发请求各分配 60,000（两张收款）→ 仅一个成功，另一个 `093_013`；最终 `received_amount=60,000`、`unreceived=40,000`；若两个各 50,000 则都成功，合计 100,000。
12. **重复过账/重复分配**：收款重复过账第二次 `093_008`，台账只加一次；重复分配同对应收 `093_014`，分配表仅 1 条正常行。

**C. 质保金**

13. **多退少补**：
    - 合同 A：最终结算 1,200,000、合同比例 5% → target 60,000；累计已扣 50,000 → 结算调整 +10,000，审批后 balance 60,000。
    - 合同 B：最终结算 1,200,000、比例 5% → target 60,000；累计已扣 70,000 → 调整 -10,000，审批后 balance 60,000。
14. **释放与超释放**：余额 60,000；释放 70,000 被拒（`094_007`）；释放 60,000 审批 → 生成 RETAINAGE 应收 60,000、`released_amount=60,000`、balance=0、status=20；再释放 1 被拒（`094_007`）。
15. **释放作废**：释放 60,000 已审批、应收未收款 → 作废释放：应收 status=40、`released_amount=0`、balance 恢复 60,000、status 回 10；若应收已有收款分配 → 作废被拒（`094_009`）。

**D. 对账与账龄**

16. **对账期末/差异/锁定**：合同 C1、期间 2026-11；期初 10,000；计量 40,000；收款 30,000；手工调整 -1,000 → `our_amount=9,000`、`closing_balance=19,000`；甲方金额计量 39,000、收款 30,000、调整 -1,000 → `their_amount=8,000`、`difference_amount=1,000`。确认后修改/删除被拒（`096_005/096_006`）；下期新增 ADJUSTMENT 行不改旧对账。
17. **账龄分桶**：基准日 2026-12-31，6 张应收各 1,000，到期日分别为 2027-01-15（未到期）、2026-12-20（0-30）、2026-11-15（31-60）、2026-10-15（61-90）、2026-08-15（91-180）、2026-05-15（180+）；各桶金额正确，已收清/作废不计；质保金余额单列，不进入桶。

**E. 权限与迁移**

18. **权限/菜单/迁移**：非授权用户调用审定接口返回 403；V18/V19/V20 在临时库执行成功，13 张表 + 13 个序列存在；P2a 菜单 23 条、P2b 新增 28 条、合计 51 条；role 1/300 各 51 条授权；页面组件路径存在、无 404；序列 `last_value >= max(id)`。

### 8.2 验收命令

```bash
# 后端编译与单测
cd /home/marcus/project/my-workbench/backend
mvn -pl yudao-module-workbench -am test -Dtest='Workbench*Test' -Dsurefire.failIfNoSpecifiedTests=false

# 前端类型检查与构建
cd /home/marcus/project/my-workbench/frontend
pnpm -F @vben/web-antd typecheck
pnpm -F @vben/web-antd build

# Flyway 迁移（在临时库执行，勿在开发库 my-workbench 直接跑）
docker exec postgresql psql -U postgres -d my-workbench-p2-test -c '\dt workbench_*'
docker exec postgresql psql -U postgres -d my-workbench-p2-test -tAc \
  "SELECT version, success FROM flyway_schema_history WHERE version::int >= 18 ORDER BY installed_rank;"
```

### 8.3 SQL 核对点

```sql
-- 1. 表/序列数量
SELECT count(*) FROM information_schema.tables
 WHERE table_schema = 'public'
   AND table_name IN ('workbench_boq_item','workbench_fin_measurement',
     'workbench_fin_measurement_item','workbench_fin_receivable',
     'workbench_fin_owner_receipt','workbench_fin_receipt_allocation',
     'workbench_fin_retention','workbench_fin_retention_release',
     'workbench_fin_retention_rate','workbench_fin_retention_adjustment',
     'workbench_fin_payment_plan','workbench_fin_reconciliation',
     'workbench_fin_reconciliation_item'); -- 13

SELECT count(*) FROM information_schema.sequences
 WHERE sequence_name LIKE 'workbench_%_seq'
   AND sequence_name IN ('workbench_boq_item_seq','workbench_fin_measurement_seq',
     'workbench_fin_measurement_item_seq','workbench_fin_receivable_seq',
     'workbench_fin_owner_receipt_seq','workbench_fin_receipt_allocation_seq',
     'workbench_fin_retention_seq','workbench_fin_retention_release_seq',
     'workbench_fin_retention_rate_seq','workbench_fin_retention_adjustment_seq',
     'workbench_fin_payment_plan_seq','workbench_fin_reconciliation_seq',
     'workbench_fin_reconciliation_item_seq'); -- 13

-- 2. 唯一索引存在（partial）
SELECT indexname FROM pg_indexes
 WHERE tablename IN ('workbench_fin_measurement','workbench_fin_receivable',
       'workbench_fin_receipt_allocation','workbench_fin_reconciliation')
   AND indexdef LIKE 'CREATE UNIQUE INDEX%';

-- 3. 金额一致性
SELECT count(*) FROM workbench_fin_receivable
 WHERE received_amount < 0 OR unreceived_amount < 0
    OR received_amount > amount
    OR abs(unreceived_amount - (amount - received_amount)) > 0.000001; -- 0

SELECT count(*) FROM workbench_fin_owner_receipt
 WHERE allocated_amount < 0 OR unallocated_amount < 0
    OR allocated_amount > amount
    OR abs(unallocated_amount - (amount - allocated_amount)) > 0.000001; -- 0

SELECT count(*) FROM workbench_fin_measurement
 WHERE net_amount < 0
    OR abs(deduction_amount - (deduct_advance_amount + deduct_material_amount
        + deduct_retention_amount + deduct_penalty_amount + deduct_other_amount)) > 0.000001
    OR abs(net_amount - (approved_amount - deduction_amount)) > 0.000001; -- 0

SELECT count(*) FROM workbench_fin_retention
 WHERE balance_amount < 0
    OR abs(balance_amount - (retained_amount + adjusted_amount - released_amount)) > 0.000001; -- 0

SELECT count(*) FROM workbench_boq_item
 WHERE measured_quantity > quantity OR measured_quantity < 0; -- 0

-- 4. 收款分配合计 = 已分配
SELECT count(*) FROM workbench_fin_owner_receipt r
 WHERE r.status = 10
   AND abs(r.allocated_amount - COALESCE((
     SELECT sum(a.amount) FROM workbench_fin_receipt_allocation a
      WHERE a.receipt_id = r.id AND a.status = 0 AND a.deleted = 0
   ), 0)) > 0.000001; -- 0

-- 5. 计量/对账唯一性
SELECT contract_id, period_ym, count(*) FROM workbench_fin_measurement
 WHERE deleted = 0 AND status <> 40
 GROUP BY contract_id, period_ym HAVING count(*) > 1; -- 0 行
SELECT contract_id, period_start, period_end, count(*) FROM workbench_fin_reconciliation
 WHERE deleted = 0 AND status <> 40
 GROUP BY contract_id, period_start, period_end HAVING count(*) > 1; -- 0 行

-- 6. 菜单/授权/字典
SELECT count(*) FROM system_menu
 WHERE id = 31002 OR id = 31040 OR id BETWEEN 31041 AND 31047 OR id BETWEEN 31300 AND 31341; -- 51
SELECT role_id, count(*) FROM system_role_menu
 WHERE id BETWEEN 14300 AND 14450 GROUP BY role_id; -- role 1=51, role 300=51
SELECT count(*) FROM system_dict_type WHERE id BETWEEN 722 AND 739; -- 18
SELECT count(*) FROM system_dict_data WHERE id BETWEEN 3204 AND 3268; -- 65

-- 7. 账龄核对（示例，基准日 2026-12-31）
SELECT
  sum(CASE WHEN due_date > DATE '2026-12-31' THEN unreceived_amount ELSE 0 END) AS not_due,
  sum(CASE WHEN DATE '2026-12-31' - due_date BETWEEN 0 AND 30 THEN unreceived_amount ELSE 0 END) AS d0_30,
  sum(CASE WHEN DATE '2026-12-31' - due_date BETWEEN 31 AND 60 THEN unreceived_amount ELSE 0 END) AS d31_60,
  sum(CASE WHEN DATE '2026-12-31' - due_date BETWEEN 61 AND 90 THEN unreceived_amount ELSE 0 END) AS d61_90,
  sum(CASE WHEN DATE '2026-12-31' - due_date BETWEEN 91 AND 180 THEN unreceived_amount ELSE 0 END) AS d91_180,
  sum(CASE WHEN DATE '2026-12-31' - due_date > 180 THEN unreceived_amount ELSE 0 END) AS d180_plus
FROM workbench_fin_receivable
WHERE deleted = 0 AND status IN (0, 10) AND unreceived_amount > 0;
```

- 资金台账核对：构造期初 10,000、ERP 收款 5,000/付款 2,000、workbench 付款 1,000、CASH 收款 3,000、非现金收款 4,000 → 余额 15,000，`workbenchReceiptAmount=3,000`。
- 权限核对：无 `workbench:measurement:approve` 的用户调用 `/workbench/measurement/approve` 返回 403；无 `workbench:owner-receipt:post` 过账返回 403。

---

## 9. 实施批次与依赖

### 9.1 P2a 文件清单与顺序

**迁移**

- `backend/yudao-server/src/main/resources/db/migration/V18__workbench_owner_finance.sql`（13 表 + 合同账期列 + 字典）
- `backend/yudao-server/src/main/resources/db/migration/V19__workbench_owner_finance_menus.sql`（P2a 菜单 + 授权）

**后端**

- `enums/`：`BoqItemStatusEnum`、`MeasurementStatusEnum`、`ReceivableSourceTypeEnum`、`ReceivableStatusEnum`、`RetentionTypeEnum`、`RetentionStatusEnum`、`RetentionDocStatusEnum`、`DueDateSourceEnum`；`ErrorCodeConstants` 增加 090-092/094 段；`DocumentBizTypeConstants` 扩展。
- `dal/dataobject/finance/`：`WorkbenchBoqItemDO`、`WorkbenchFinMeasurementDO`、`WorkbenchFinMeasurementItemDO`、`WorkbenchFinReceivableDO`、`WorkbenchFinRetentionDO`、`WorkbenchFinRetentionRateDO`；`WorkbenchContractDO` 增加 `paymentDays`。
- `dal/mysql/finance/`：对应 6 个 Mapper，含 `selectByIdForUpdate`、`selectPage`、`selectListByContractId`、`sumApprovedQuantityByBoqItemId`、`selectByContractAndPeriod`。
- `service/finance/`：`WorkbenchBoqItemService(+Impl)`、`WorkbenchMeasurementService(+Impl)`、`WorkbenchFinReceivableService(+Impl)`、`WorkbenchFinRetentionService(+Impl)`（P2a 只实现台账/比率/建账累计）。
- `controller/admin/finance/`：4 个 Controller + `vo/boq`、`vo/measurement`、`vo/receivable`、`vo/retention`。
- `WorkbenchNoRedisDAO` 增加 P2 前缀；`WorkbenchDocumentEventService` 复用。
- 单元测试：BOQ、计量、应收、质保金率/台账。

**前端**

- `api/workbench/owner-finance/index.ts`（BOQ/计量/应收/质保金/比率）。
- `views/workbench/finance/owner-constants.ts`。
- `views/workbench/finance/boq/{index.vue,data.ts,modules/form.vue}`。
- `views/workbench/finance/measurement/{index.vue,data.ts,modules/form.vue,modules/approve-form.vue,modules/detail.vue}`。
- `views/workbench/finance/receivable/{index.vue,data.ts,modules/form.vue,modules/detail.vue}`。
- `views/workbench/finance/retention/{index.vue,data.ts,modules/rate-form.vue,modules/detail.vue}`。

**顺序**

1. V18 + 枚举/DO/Mapper/合同 `paymentDays`，编译通过。
2. BOQ 后端 + 页面 + 单测。
3. 计量后端（含质保金建账、应收生成）+ 页面 + 单测。
4. 应收后端/页面、质保金台账/比率后端/页面。
5. V19 菜单；P2a E2E（用例 1-6、12、14、18）。
6. 主代理验收 P2a，再开 P2b。

**P2a 主代理必跑**

- 后端 `mvn ... test`；
- 前端 `typecheck/build`；
- 临时库执行 V18/V19，核对 13 表/13 序列/P2a 菜单 23 条/授权 46 条/字典 18+65；
- P2a E2E 脚本：BOQ 超量、计量审定生成应收、质保金快照、作废反冲、重复审定。

### 9.2 P2b 文件清单与顺序

**迁移**

- `backend/yudao-server/src/main/resources/db/migration/V20__workbench_owner_finance_menus_p2b.sql`（P2b 菜单 + 授权）

**后端**

- 枚举：`OwnerReceiptTypeEnum`、`SettlementTypeEnum`、`OwnerReceiptStatusEnum`、`ReceiptAllocationStatusEnum`、`RetentionReleaseTypeEnum`、`RetentionAdjustmentTypeEnum`、`PaymentPlanStageEnum`、`PaymentPlanStatusEnum`、`ReconciliationStatusEnum`、`ReconciliationBizTypeEnum`。
- DO/Mapper：`WorkbenchFinOwnerReceiptDO`、`WorkbenchFinReceiptAllocationDO`、`WorkbenchFinRetentionReleaseDO`、`WorkbenchFinRetentionAdjustmentDO`、`WorkbenchFinPaymentPlanDO`、`WorkbenchFinReconciliationDO`、`WorkbenchFinReconciliationItemDO` + 7 个 Mapper。
- Service：`WorkbenchFinOwnerReceiptService(+Impl)`、`WorkbenchFinPaymentPlanService(+Impl)`、`WorkbenchFinReconciliationService(+Impl)`、`WorkbenchFinReceivableAgingService(+Impl)`；扩展 `WorkbenchFinRetentionService`（释放/调整/结算）、`WorkbenchFinReceivableService`（分配回写）、`WorkbenchFundLedgerServiceImpl`（CASH 收款）。
- Controller：4 个新 Controller + 扩展 Retention Controller；VO 增加 `receipt`、`retention release/adjustment/settle`、`plan`、`reconciliation`、`aging`。
- `ErrorCodeConstants` 增加 093/094/095/096/097 段。
- 单元测试：核销多对多/超付/并发、现金/非现金台账、质保金释放/调整/多退少补、计划到期日、对账锁定、账龄分桶。

**前端**

- `api/workbench/owner-finance/index.ts` 扩展收款/核销/释放/调整/计划/对账/账龄。
- `views/workbench/finance/owner-receipt/{index.vue,data.ts,modules/form.vue,modules/allocate-form.vue,modules/detail.vue}`。
- `views/workbench/finance/retention/` 增加 `modules/release-form.vue`、`modules/adjustment-form.vue`、`modules/settle-form.vue`，页面增加「释放」「调整」页签。
- `views/workbench/finance/payment-plan/{index.vue,data.ts,modules/form.vue}`。
- `views/workbench/finance/reconciliation/{index.vue,data.ts,modules/form.vue,modules/detail.vue}`。
- `views/workbench/finance/receivable-aging/{index.vue,data.ts}`。
- `views/workbench/finance/fund-ledger/index.vue` 增加「项目收款」展示。
- `views/workbench/finance/owner-constants.ts` 增加收款/结算方式/质保金/计划/对账/账龄常量。

**顺序**

1. 收款 + 分配（后端/页面/单测）。
2. 质保金释放/调整/结算（后端/页面/单测）。
3. 付款计划（后端/页面/单测）。
4. 对账（后端/页面/单测）。
5. 账龄 + 资金台账接入（后端/页面/单测）。
6. V20 菜单；P2b E2E（用例 7-11、13-18）+ P2a 回归。
7. 主代理 P2b 验收。

**P2b 主代理必跑**

- 后端全量测试 + 前端 `typecheck/build`；
- 临时库执行 V18-V20，核对 13 表/13 序列/51 菜单/102 授权/18+65 字典；
- P2b E2E：多对多核销、超付、并发、作废反冲、CASH/非 CASH 台账、质保金多退少补/释放、对账锁定/差异、账龄分桶；
- SQL 核对点 §8.3 全部为 0/预期值；
- 资金台账余额与 `workbenchReceiptAmount` 口径核对；
- 403 权限冒烟。

### 9.3 依赖关系

```text
V18 schema ── BOQ ── 计量 ── 应收 ── 质保金台账/比率
                                  │
                                  ├─ 收款/核销
                                  ├─ 质保金释放/调整
                                  ├─ 付款计划（影响到期日）
                                  ├─ 对账
                                  └─ 账龄
```

- P2b 的所有功能都依赖 P2a 的应收；不得在 P2a 未验收前开始 P2b 的核销/对账页面。
- V18 一次性建齐 13 表，P2b 不再新增表；只有 V20 菜单。
- 若主代理希望 P2a/P2b 迁移严格分表，可把 V18 拆成 V18（P2a 7 表）+ V19（P2b 6 表）+ V20/V21 菜单；本文推荐一次性建表，减少跨批 DDL 冲突，但菜单仍按批次插。

---

## 10. 已知取舍与未决（按现有文档默认值决策）

| # | 取舍/未决 | 默认决策 | 理由/后续 |
|---|---|---|---|
| 1 | 合同账期 | `workbench_contract` 增加 `payment_days int4 NOT NULL DEFAULT 30`，不解析 `payment_terms` 文本 | 到期日必须有可计算字段；合同表单增加「账期天数」。若不允许改合同表，则退化为全局 30 天常量 |
| 2 | 对账调整表 | 不建 `workbench_fin_reconciliation_adjustment`，用下期 `ADJUSTMENT` 明细 | 与 plan §10 的 `reconciliation(_item)` 基线一致；确认后不改历史 |
| 3 | 期初应收导入 | 不建导入表；OPENING 应收手工建单 | plan §10 未列导入表；批量导入后续补 |
| 4 | 发票 | P2 不建发票表；对账明细预留 INVOICE | P5 发票单独设计 |
| 5 | 质保金调整的现金影响 | 调整只改台账，不自动生成应收/付款；负数应退通过释放生成应收 | 避免调整单与释放单重复表达；P5 可评估自动生成释放草稿 |
| 6 | 质保金释放的现金 | 释放审批生成 RETAINAGE 应收；收款通过收款核销完成，不直接记现金 | 与应收/核销模型一致，可追溯 |
| 7 | 预付款扣回 | `deduct_advance_amount` 手工录入，不自动核对 ADVANCE 收款余额 | P2 无预付款核销台账；P5/后续补 |
| 8 | 非现金收款 | 甲方直付/承兑/材料抵扣/其他不计资金台账；仍可核销应收 | 资金未进账户；承兑贴现/材料库存联动后续 |
| 9 | 收款单笔反核销 | P2 不支持单行反核销；整张收款作废后重建 | 降低复杂度；分配表保留 status=40 审计 |
| 10 | 收款核销幂等键 | 不引入请求幂等键；同一收款+应收唯一索引防重复 | 唯一键已覆盖主要重复；跨请求不同金额的重复录入需人工核对 |
| 11 | 付款计划金额 | 计划金额不约束计量应收金额；一个计划只关联一张应收 | 计划是节点/到期日来源；多期覆盖需拆计划，P4 细化 |
| 12 | BOQ 层级 | 支持 parent_id，但仅叶子可计量；父行金额不汇总 | 避免父子重复；合同总额取叶子 |
| 13 | 合同外增项 | P2 手工新增 BOQ 行，变更单联动 P4 | P4 变更→BOQ 追加 |
| 14 | 计量超审 | 不允许 `approved_amount > declared_amount`，需先改申报 | 审计严谨；如业务要求超审，P4 加签证 |
| 15 | 质保金月率缺省 | 当月无比率时回退合同 `retention_rate`，不写比率表 | 不阻塞计量；快照仍可追溯 |
| 16 | 质保金结算 | 需手工录入最终结算金额；P2 无结算单 | 结算单/竣工结算在 P4/P5 细化 |
| 17 | 对账期间重叠 | 同一合同禁止与非作废对账期间重叠 | 防止重复统计；精确相等由唯一索引兜底 |
| 18 | 对账确认后差异 | 允许差异非 0，但必须备注；下期 ADJUSTMENT 调整 | 不阻塞签认；保留差异说明 |
| 19 | 对账明细 INVOICE | P2 不生成 | P5 |
| 20 | 账龄 180+ | `逾期天数 > 180` | 与蓝图分桶一致 |
| 21 | 质保金是否进账龄 | 单列余额，不进入应收账龄桶 | 质保金未释放前不是到期应收 |
| 22 | 资金台账展示 | 区间展示金额、累计余额；CASH 收款计入 `workbenchReceiptAmount` | 与 P1 付款口径一致 |
| 23 | 多币种 | 不做，默认人民币 | 现有 ERP/项目无币种字段；后续需要再加 |
| 24 | 项目级数据权限 | 不做；角色/菜单授权 | 沿用 P1 决策 |
| 25 | 编号前缀 | `ZBTZ` 为质保金调整新增前缀；其余按需求 | 调整单也需可审计单号 |
| 26 | 单号跨日 | Redis 按日重置 | 沿用 P1；单号唯一索引兜底 |
| 27 | 金额舍入 | 6 位 HALF_UP | 与 numeric(24,6) 一致 |
| 28 | 前端比率 | 百分比输入，提交转小数 | 用户易读；后端统一小数 |

---

## 11. 交付检查清单（主代理可直接勾）

- [ ] V18 执行成功；13 表、13 序列、partial unique 索引、表注释齐全；`workbench_contract.payment_days` 存在。
- [ ] V19 执行成功；P2a 菜单 23 条（31002、31040、31041、31042、31044、31300-31315、31323、31329）；role 1/300 各 23 条。
- [ ] V20 执行成功；P2b 新增菜单 28 条；两批合计 51 条；role 1/300 各 51 条。
- [ ] 字典 18 类型、65 数据；`system_dict_*_seq` 推进。
- [ ] BOQ 超量拒绝；计量合同+期间唯一；审定生成 1 张应收；重复审定拒绝。
- [ ] 计量作废反冲 BOQ/质保金/应收；已收款拒绝作废。
- [ ] 收款多对多核销；超付/重复/并发校验；作废反冲。
- [ ] CASH 收款进台账，非现金不进；草稿/作废不计。
- [ ] 质保金月率快照；结算多退少补；释放生成 RETAINAGE 应收；超释放拒绝。
- [ ] 对账期初/期末/差异正确；确认锁定；下期调整不改历史。
- [ ] 账龄 6 桶边界正确；质保金单列。
- [ ] 前端 8 个页面路由存在、菜单无 404；typecheck/build 通过。
- [ ] 403 权限冒烟；SQL 核对点全部通过；临时库清理，未污染开发库；未 git commit。
