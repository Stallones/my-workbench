# 本地乙方施工业务 P0 正式 plan（P0 底座 + P1 劳务/费用/支付）

> 版本：v1.0 · 2026-11-18 · 状态：**待拍板后开工**
> 上游依据：[`docs/local-business-blueprint.md`](local-business-blueprint.md) §7.1（已确认口径）、[`docs/erp-business-map.md`](erp-business-map.md)、[`docs/plan.md`](plan.md) §4.6。
> 本文件只做计划：**未确认前不写代码、不改数据库**。本文不替代 `docs/plan.md`，也不改变已有 ERP 迁移 V1-V10。

## 0. 拍板结论（本 plan 的前提）

| # | 事项 | 结论 | 影响 |
|---|---|---|---|
| D-101 | 架构 | 新建 `yudao-module-workbench`，承载项目/劳务/费用/支付；复用 ERP 主数据与账户；ERP 不做全量改造 | 新模块 + Adapter |
| D-102 | 库存 | 仍按蓝图 B-pure；P0/P1 **不碰库存**，甲供/乙供在 P3 | P1 无库存表 |
| D-103 | 付款入口 | **采购付款留 ERP**（`erp_finance_payment`，bizType 11/12）；工资/报销/借支/分包付款走新模块；菜单挂在 ERP 根 597 下；资金台账只读汇总 | 两套数据模型、一个入口 |
| D-104 | 个税 | **默认不扣**（`tax_type=NONE`）；工资单勾选 `tax_enabled` 后才扣；可选工资薪金/劳务报酬简化按月预扣；不做累计预扣、年度汇算、专项附加扣除；税额可人工调整 | 税额默认 0，不阻塞工资流程 |
| D-105 | 加班 | **默认 1.0 倍**，工价版本可配 1.5/2.0；记工/工资单快照倍率 | `overtime_multiplier` |
| D-106 | 质保金 | 合同设最终比例（总结算金额 × 固定百分比）；**每月计量按“当月通用比率”预扣**，比率可每月调整；竣工结算多退少补 | P2 计量/质保金表 |
| D-107 | 分包链 | **业主 → 我们 → 分包（2 层）**；分包合同复用 `workbench_contract`（`parent_contract_id` 成链），不另建分包头表 | P5 结算/发票 |
| D-108 | 发票 | **可选**；专票/普票/电子票；税率 **3/9/13**（存 0.03/0.09/0.13）；不要求先开票后付款 | P5 发票表 |
| D-109 | 借支 | 不另建 `workbench_worker_advance`；统一 `workbench_fin_loan(_offset)`，`borrower_type=WORKER/TEAM/EMPLOYEE` | 少一张表、一套余额 |
| D-110 | 合同 | 业主/补充/采购/分包统一 `workbench_contract`，用 `contract_type` 区分 | 少一张分包头表 |
| D-111 | 审批 | 单用户轻量状态机 + `workbench_document_event`；不接 BPM、不做多级审批 | 状态机简单 |
| D-112 | 命名 | 模块 `cn.iocoder.yudao.module.workbench` / `yudao-module-workbench`；表前缀 `workbench_`；错误码 `1-031-xxx-xxx`；迁移从 **V11** 起 | 与 `docs/plan.md` §4.6 一致 |

> 注意：菜单 **30000 “工作台”** 是已有的空白首页（V4/V6），与本模块不是一回事。本模块页面放在 `views/workbench/**`，菜单挂在 ERP 根 **597** 下，路径为 `/erp/project/...`、`/erp/labor/...`、`/erp/finance/...`；不要复用 30000。

## 1. 范围

### 1.1 本批做（P0 + P1）

**P0 底座**
- 新模块 Maven 骨架、包结构、错误码、`WorkbenchErpAdapter`。
- 项目/合同/项目成员/项目仓/ERP 单据关联/单据事件/成本科目/项目成本 8 张表。
- 项目台账 + 合同台账（合同可嵌在项目详情页签）。
- 菜单骨架、角色授权、序列推进。
- ERP 主数据/账户原语冒烟测试。

**P1a 劳务**
- 工种、工人、班组、班组员、工价版本、记工单/明细、借支、工资单/明细 11 张表。
- 工价解析、记工金额、月工资汇总、借支冲销、个税可选计算。
- 工人档案/班组/工种与工价/记工日/月工资/借支台账页面；加班统计作为记工日筛选/页签。

**P1b 费用与支付**
- 报销单/明细、附件、付款单/明细、账户期初 6 张表。
- 报销审批、借支冲销、付款审批/过账、部分付款、失败重发、资金台账只读汇总。
- 报销单（含工人车船杂费筛选）、付款单、资金流水、成本科目/项目人工成本报表页面。

**验收与交付**
- 25 张表、V11-V17 迁移、菜单/权限/字典、单元测试 + 迁移冒烟 + 14 组验收金用例。
- 运行手册：建库/迁移/启动/回滚/初始数据。

### 1.2 本批不做（明确出界）

| 不做 | 阶段 |
|---|---|
| 甲方合同清单 BOQ、按月计量、应收、收款核销、质保金台账、对账、账龄 | P2 |
| 甲供材入库/领用/退料/盘点/月对账、供应商报价、乙供领料、采购关联 | P3 |
| WBS、日进度、返工、变更、工件/工序/加工计价、机械台班、材料运费 | P4 |
| 分包月度结算、进项/销项发票、发票链路 | P5 |
| 多级审批/BPM、银企直连、OCR、电子发票、年度汇算、移动 App、微服务 | 不做/远期 |
| 全量改造 ERP、A-lite 库存域加 `project_id` | 升级路径，不在本批 |

### 1.3 交付物

1. `backend/yudao-module-workbench/**`：DO/Mapper/Service/Controller/VO/枚举/Adapter。
2. `backend/yudao-server/src/main/resources/db/migration/V11`-`V17`。
3. `frontend/apps/web-antd/src/api/workbench/**`、`views/workbench/**`。
4. 菜单/角色授权/字典数据（V14-V17）。
5. 单元测试、迁移冒烟脚本、验收记录。
6. `docs/local-business-p0-runbook.md`（实施时补）。

## 2. 数据模型

### 2.1 约定

- 表前缀 `workbench_`；财务子域 `workbench_fin_`。
- 每表：`id int8` + BaseDO 五列 `creator/create_time/updater/update_time/deleted`；`deleted int2 NOT NULL DEFAULT 0`。
- 每表一个序列 `workbench_<表名>_seq`，与 DO 的 `@KeySequence` 逐字一致；`id` 不写 `DEFAULT nextval(...)`，由 MyBatis-Plus 取号（与 V1 一致）。
- 金额/单价/比率 `numeric(24,6)`；工时 `numeric(9,2)`；比率存小数（5% 存 `0.05`），不存 `5`。
- 无 `tenant_id`、无 `dept_id`、无外键；唯一性用部分唯一索引 + Service 校验。
- 逻辑删除；已确认/已过账单据不物理删除，用状态/反向分录。
- 敏感字段：`id_card`、`bank_account` 用 `EncryptTypeHandler` 落库加密（`@TableField(typeHandler = EncryptTypeHandler.class)`）；`id_card_hash` 存 SHA-256 十六进制用于唯一/检索；列表默认脱敏，明文需 `workbench:worker:sensitive`。
- 字典/枚举：状态类用 `int2` + 枚举 `ArrayValuable`；用户可选分类用 `varchar(32)` + 字典。

### 2.2 表清单（25 张）

| 组 | 表 | 迁移 | 用途 |
|---|---|---|---|
| 项目 | `workbench_project` | V11 | 项目台账 |
| 项目 | `workbench_contract` | V11 | 业主/补充/采购/分包合同（`parent_contract_id` 成链） |
| 项目 | `workbench_project_member` | V11 | 项目成员/角色（数据权限预留） |
| 项目 | `workbench_project_warehouse` | V11 | 项目 ↔ ERP 仓库（P3 用，P0 建） |
| 项目 | `workbench_project_erp_doc` | V11 | 项目 ↔ ERP 单据关联 |
| 支撑 | `workbench_document_event` | V11 | 状态转换审计 |
| 成本 | `workbench_fin_cost_code` | V11 | 成本科目（两级） |
| 成本 | `workbench_project_cost` | V11 | 追加式项目成本台账 |
| 劳务 | `workbench_work_type` | V12 | 工种 |
| 劳务 | `workbench_worker` | V12 | 工人档案（加密身份证/银行卡） |
| 劳务 | `workbench_team` | V12 | 班组 |
| 劳务 | `workbench_team_member` | V12 | 班组成员/有效期 |
| 劳务 | `workbench_work_rate` | V12 | 工价版本（生效日期 + 加班倍率） |
| 劳务 | `workbench_work_log` | V12 | 记工单头 |
| 劳务 | `workbench_work_log_item` | V12 | 记工明细（工时/单价快照/金额） |
| 财务 | `workbench_fin_loan` | V12 | 借支/借款（工人/班组/员工） |
| 财务 | `workbench_fin_loan_offset` | V12 | 借支冲销明细 |
| 劳务 | `workbench_payroll` | V12 | 月工资单头 |
| 劳务 | `workbench_payroll_item` | V12 | 工资明细（按工人 × 项目） |
| 财务 | `workbench_fin_reimburse` | V13 | 报销单头 |
| 财务 | `workbench_fin_reimburse_item` | V13 | 报销明细（费用分类/项目/成本科目） |
| 财务 | `workbench_fin_attachment` | V13 | 单据附件（`infra_file`） |
| 财务 | `workbench_fin_payment` | V13 | 付款单头 |
| 财务 | `workbench_fin_payment_item` | V13 | 付款明细（工资/报销/借支/其他） |
| 财务 | `workbench_fin_account_opening` | V13 | ERP 账户期初（资金台账） |

### 2.3 DDL（V11：项目/合同/成本底座）

```sql
-- =============================================================================
-- V11: workbench 项目/合同/成本底座
-- 约定同 V1：每表一个序列、id 不写 DEFAULT、BaseDO 五列、无 tenant_id/外键。
-- =============================================================================

-- ----------------------------
-- workbench_project（项目）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_project_seq START 1;
CREATE TABLE workbench_project (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  name varchar(128) NOT NULL,
  customer_id int8 NULL,
  status int2 NOT NULL DEFAULT 0,
  manager_user_id int8 NULL,
  location varchar(255) NULL,
  start_date date NULL,
  end_date date NULL,
  contract_amount numeric(24,6) NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_project ADD CONSTRAINT pk_workbench_project PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_project_no ON workbench_project (no) WHERE deleted = 0;
CREATE INDEX idx_workbench_project_01 ON workbench_project (customer_id);
CREATE INDEX idx_workbench_project_02 ON workbench_project (status);
CREATE INDEX idx_workbench_project_03 ON workbench_project (manager_user_id);
COMMENT ON TABLE workbench_project IS '项目';

-- ----------------------------
-- workbench_contract（合同：业主/补充/采购/分包）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_contract_seq START 1;
CREATE TABLE workbench_contract (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  project_id int8 NOT NULL,
  parent_contract_id int8 NULL,
  contract_type varchar(32) NOT NULL,
  party_type varchar(32) NOT NULL,
  party_id int8 NULL,
  name varchar(128) NOT NULL,
  contract_amount numeric(24,6) NOT NULL DEFAULT 0,
  pricing_method varchar(32) NOT NULL DEFAULT 'BOQ',
  retention_rate numeric(9,6) NOT NULL DEFAULT 0,
  advance_rate numeric(9,6) NULL,
  invoice_required bool NOT NULL DEFAULT false,
  start_date date NULL,
  end_date date NULL,
  sign_date date NULL,
  status int2 NOT NULL DEFAULT 0,
  payment_terms varchar(500) NULL,
  file_url varchar(500) NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_contract ADD CONSTRAINT pk_workbench_contract PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_contract_no ON workbench_contract (no) WHERE deleted = 0;
CREATE INDEX idx_workbench_contract_01 ON workbench_contract (project_id);
CREATE INDEX idx_workbench_contract_02 ON workbench_contract (parent_contract_id);
CREATE INDEX idx_workbench_contract_03 ON workbench_contract (contract_type);
CREATE INDEX idx_workbench_contract_04 ON workbench_contract (party_type, party_id);
CREATE INDEX idx_workbench_contract_05 ON workbench_contract (status);
COMMENT ON TABLE workbench_contract IS '合同（业主/补充/采购/分包）';

-- ----------------------------
-- workbench_project_member（项目成员）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_project_member_seq START 1;
CREATE TABLE workbench_project_member (
  id int8 NOT NULL,
  project_id int8 NOT NULL,
  user_id int8 NOT NULL,
  role_type varchar(32) NOT NULL,
  start_date date NULL,
  end_date date NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_project_member ADD CONSTRAINT pk_workbench_project_member PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_project_member ON workbench_project_member (project_id, user_id) WHERE deleted = 0;
CREATE INDEX idx_workbench_project_member_01 ON workbench_project_member (user_id);
COMMENT ON TABLE workbench_project_member IS '项目成员';

-- ----------------------------
-- workbench_project_warehouse（项目现场仓映射）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_project_warehouse_seq START 1;
CREATE TABLE workbench_project_warehouse (
  id int8 NOT NULL,
  project_id int8 NOT NULL,
  warehouse_id int8 NOT NULL,
  is_default bool NOT NULL DEFAULT false,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_project_warehouse ADD CONSTRAINT pk_workbench_project_warehouse PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_project_warehouse ON workbench_project_warehouse (project_id, warehouse_id) WHERE deleted = 0;
CREATE UNIQUE INDEX uk_workbench_project_warehouse_default ON workbench_project_warehouse (project_id) WHERE is_default = true AND deleted = 0;
CREATE INDEX idx_workbench_project_warehouse_01 ON workbench_project_warehouse (warehouse_id);
COMMENT ON TABLE workbench_project_warehouse IS '项目现场仓映射';

-- ----------------------------
-- workbench_project_erp_doc（项目 ↔ ERP 单据）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_project_erp_doc_seq START 1;
CREATE TABLE workbench_project_erp_doc (
  id int8 NOT NULL,
  project_id int8 NOT NULL,
  biz_type varchar(32) NOT NULL,
  biz_id int8 NOT NULL,
  biz_no varchar(64) NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_project_erp_doc ADD CONSTRAINT pk_workbench_project_erp_doc PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_project_erp_doc ON workbench_project_erp_doc (biz_type, biz_id) WHERE deleted = 0;
CREATE INDEX idx_workbench_project_erp_doc_01 ON workbench_project_erp_doc (project_id, biz_type);
COMMENT ON TABLE workbench_project_erp_doc IS '项目与 ERP 单据关联';

-- ----------------------------
-- workbench_document_event（单据事件，追加式）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_document_event_seq START 1;
CREATE TABLE workbench_document_event (
  id int8 NOT NULL,
  biz_type varchar(32) NOT NULL,
  biz_id int8 NOT NULL,
  action varchar(32) NOT NULL,
  from_status int2 NULL,
  to_status int2 NULL,
  operator_user_id int8 NULL,
  event_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  comment varchar(500) NULL,
  snapshot text NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_document_event ADD CONSTRAINT pk_workbench_document_event PRIMARY KEY (id);
CREATE INDEX idx_workbench_document_event_01 ON workbench_document_event (biz_type, biz_id, event_time);
COMMENT ON TABLE workbench_document_event IS '单据状态/操作事件';

-- ----------------------------
-- workbench_fin_cost_code（成本科目）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_fin_cost_code_seq START 1;
CREATE TABLE workbench_fin_cost_code (
  id int8 NOT NULL,
  parent_id int8 NOT NULL DEFAULT 0,
  code varchar(64) NOT NULL,
  name varchar(128) NOT NULL,
  cost_type varchar(32) NOT NULL,
  status int2 NOT NULL DEFAULT 0,
  sort int4 NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_fin_cost_code ADD CONSTRAINT pk_workbench_fin_cost_code PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_fin_cost_code_code ON workbench_fin_cost_code (code) WHERE deleted = 0;
CREATE INDEX idx_workbench_fin_cost_code_01 ON workbench_fin_cost_code (parent_id);
CREATE INDEX idx_workbench_fin_cost_code_02 ON workbench_fin_cost_code (cost_type);
COMMENT ON TABLE workbench_fin_cost_code IS '成本科目';

-- ----------------------------
-- workbench_project_cost（项目成本台账，追加式）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_project_cost_seq START 1;
CREATE TABLE workbench_project_cost (
  id int8 NOT NULL,
  project_id int8 NOT NULL,
  cost_type varchar(32) NOT NULL,
  cost_code_id int8 NOT NULL DEFAULT 0,
  source_type varchar(32) NOT NULL,
  source_id int8 NOT NULL,
  source_item_id int8 NOT NULL DEFAULT 0,
  amount numeric(24,6) NOT NULL,
  business_date date NOT NULL,
  direction int2 NOT NULL DEFAULT 1,
  reversal_of int8 NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_project_cost ADD CONSTRAINT pk_workbench_project_cost PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_project_cost_source ON workbench_project_cost
  (source_type, source_id, source_item_id, cost_code_id) WHERE direction = 1 AND deleted = 0;
CREATE INDEX idx_workbench_project_cost_01 ON workbench_project_cost (project_id, business_date);
CREATE INDEX idx_workbench_project_cost_02 ON workbench_project_cost (cost_type);
CREATE INDEX idx_workbench_project_cost_03 ON workbench_project_cost (cost_code_id);
COMMENT ON TABLE workbench_project_cost IS '项目成本台账（追加式）';
```

### 2.4 DDL（V12：劳务/借支/工资）

```sql
-- =============================================================================
-- V12: workbench 劳务（工种/工人/班组/工价/记工/工资）与借支
-- =============================================================================

-- ----------------------------
-- workbench_work_type（工种）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_work_type_seq START 1;
CREATE TABLE workbench_work_type (
  id int8 NOT NULL,
  code varchar(64) NOT NULL,
  name varchar(64) NOT NULL,
  status int2 NOT NULL DEFAULT 0,
  sort int4 NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_work_type ADD CONSTRAINT pk_workbench_work_type PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_work_type_code ON workbench_work_type (code) WHERE deleted = 0;
CREATE INDEX idx_workbench_work_type_01 ON workbench_work_type (status);
COMMENT ON TABLE workbench_work_type IS '工种';

-- ----------------------------
-- workbench_worker（工人）
-- id_card/bank_account 由 EncryptTypeHandler 加密；id_card_hash 用于唯一/检索。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_worker_seq START 1;
CREATE TABLE workbench_worker (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  name varchar(64) NOT NULL,
  id_card varchar(255) NULL,
  id_card_hash varchar(64) NULL,
  mobile varchar(32) NULL,
  work_type_id int8 NULL,
  default_team_id int8 NULL,
  bank_name varchar(128) NULL,
  bank_account varchar(255) NULL,
  bank_account_name varchar(64) NULL,
  tax_type varchar(16) NOT NULL DEFAULT 'NONE',
  entry_date date NULL,
  leave_date date NULL,
  status int2 NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_worker ADD CONSTRAINT pk_workbench_worker PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_worker_no ON workbench_worker (no) WHERE deleted = 0;
CREATE UNIQUE INDEX uk_workbench_worker_id_card ON workbench_worker (id_card_hash) WHERE deleted = 0 AND id_card_hash IS NOT NULL;
CREATE INDEX idx_workbench_worker_01 ON workbench_worker (work_type_id);
CREATE INDEX idx_workbench_worker_02 ON workbench_worker (default_team_id);
CREATE INDEX idx_workbench_worker_03 ON workbench_worker (status);
CREATE INDEX idx_workbench_worker_04 ON workbench_worker (name);
COMMENT ON TABLE workbench_worker IS '工人档案';

-- ----------------------------
-- workbench_team（班组）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_team_seq START 1;
CREATE TABLE workbench_team (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  name varchar(64) NOT NULL,
  project_id int8 NULL,
  work_type_id int8 NULL,
  leader_worker_id int8 NULL,
  status int2 NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_team ADD CONSTRAINT pk_workbench_team PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_team_no ON workbench_team (no) WHERE deleted = 0;
CREATE INDEX idx_workbench_team_01 ON workbench_team (project_id);
CREATE INDEX idx_workbench_team_02 ON workbench_team (work_type_id);
CREATE INDEX idx_workbench_team_03 ON workbench_team (leader_worker_id);
COMMENT ON TABLE workbench_team IS '班组';

-- ----------------------------
-- workbench_team_member（班组成员）
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_team_member_seq START 1;
CREATE TABLE workbench_team_member (
  id int8 NOT NULL,
  team_id int8 NOT NULL,
  worker_id int8 NOT NULL,
  join_date date NULL,
  leave_date date NULL,
  is_leader bool NOT NULL DEFAULT false,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_team_member ADD CONSTRAINT pk_workbench_team_member PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_team_member ON workbench_team_member (team_id, worker_id) WHERE deleted = 0;
CREATE INDEX idx_workbench_team_member_01 ON workbench_team_member (worker_id);
COMMENT ON TABLE workbench_team_member IS '班组成员';

-- ----------------------------
-- workbench_work_rate（工价版本）
-- unit_price 元/小时；overtime_multiplier 默认 1.000，可配 1.5/2.0。
-- scope_type: WORKER/TEAM/WORK_TYPE/PROJECT；work_type_id=0 表示不限工种。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_work_rate_seq START 1;
CREATE TABLE workbench_work_rate (
  id int8 NOT NULL,
  scope_type varchar(32) NOT NULL,
  scope_id int8 NOT NULL,
  work_type_id int8 NOT NULL DEFAULT 0,
  unit_price numeric(24,6) NOT NULL,
  overtime_multiplier numeric(9,6) NOT NULL DEFAULT 1.000,
  effective_from date NOT NULL,
  effective_to date NULL,
  version int4 NOT NULL DEFAULT 1,
  status int2 NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_work_rate ADD CONSTRAINT pk_workbench_work_rate PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_work_rate ON workbench_work_rate
  (scope_type, scope_id, work_type_id, effective_from) WHERE deleted = 0;
CREATE INDEX idx_workbench_work_rate_01 ON workbench_work_rate (scope_type, scope_id, effective_from);
CREATE INDEX idx_workbench_work_rate_02 ON workbench_work_rate (work_type_id);
COMMENT ON TABLE workbench_work_rate IS '工价版本（生效日期 + 加班倍率）';

-- ----------------------------
-- workbench_work_log（记工单头）
-- 同一项目 × 班组 × 日期唯一。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_work_log_seq START 1;
CREATE TABLE workbench_work_log (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  project_id int8 NOT NULL,
  team_id int8 NOT NULL,
  work_date date NOT NULL,
  weather varchar(32) NULL,
  recorder_user_id int8 NULL,
  status int2 NOT NULL DEFAULT 0,
  total_amount numeric(24,6) NOT NULL DEFAULT 0,
  confirm_user_id int8 NULL,
  confirm_time timestamp NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_work_log ADD CONSTRAINT pk_workbench_work_log PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_work_log ON workbench_work_log (project_id, team_id, work_date) WHERE deleted = 0;
CREATE UNIQUE INDEX uk_workbench_work_log_no ON workbench_work_log (no) WHERE deleted = 0;
CREATE INDEX idx_workbench_work_log_01 ON workbench_work_log (project_id, work_date);
CREATE INDEX idx_workbench_work_log_02 ON workbench_work_log (status);
COMMENT ON TABLE workbench_work_log IS '记工单';

-- ----------------------------
-- workbench_work_log_item（记工明细）
-- 金额 = normal_hours * unit_price + overtime_hours * unit_price * overtime_multiplier
-- payroll_id 在生成工资单时回填，防止同一工时重复进工资。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_work_log_item_seq START 1;
CREATE TABLE workbench_work_log_item (
  id int8 NOT NULL,
  log_id int8 NOT NULL,
  worker_id int8 NOT NULL,
  team_id int8 NOT NULL,
  work_type_id int8 NULL,
  work_date date NOT NULL,
  attendance_type varchar(16) NOT NULL DEFAULT 'FULL',
  normal_hours numeric(9,2) NOT NULL DEFAULT 9.00,
  overtime_hours numeric(9,2) NOT NULL DEFAULT 0.00,
  rate_id int8 NULL,
  unit_price numeric(24,6) NOT NULL DEFAULT 0,
  overtime_multiplier numeric(9,6) NOT NULL DEFAULT 1.000,
  amount numeric(24,6) NOT NULL DEFAULT 0,
  payroll_id int8 NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_work_log_item ADD CONSTRAINT pk_workbench_work_log_item PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_work_log_item ON workbench_work_log_item (log_id, worker_id) WHERE deleted = 0;
CREATE INDEX idx_workbench_work_log_item_01 ON workbench_work_log_item (worker_id, work_date);
CREATE INDEX idx_workbench_work_log_item_02 ON workbench_work_log_item (team_id);
CREATE INDEX idx_workbench_work_log_item_03 ON workbench_work_log_item (payroll_id);
COMMENT ON TABLE workbench_work_log_item IS '记工明细';

-- ----------------------------
-- workbench_fin_loan（借支/借款）
-- borrower_type: WORKER/TEAM/EMPLOYEE/OTHER；借支是资产，余额不为负。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_fin_loan_seq START 1;
CREATE TABLE workbench_fin_loan (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  borrower_type varchar(32) NOT NULL,
  borrower_id int8 NULL,
  project_id int8 NULL,
  loan_date date NOT NULL,
  amount numeric(24,6) NOT NULL,
  offset_amount numeric(24,6) NOT NULL DEFAULT 0,
  balance_amount numeric(24,6) NOT NULL DEFAULT 0,
  status int2 NOT NULL DEFAULT 0,
  payment_id int8 NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_fin_loan ADD CONSTRAINT pk_workbench_fin_loan PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_fin_loan_no ON workbench_fin_loan (no) WHERE deleted = 0;
CREATE INDEX idx_workbench_fin_loan_01 ON workbench_fin_loan (borrower_type, borrower_id);
CREATE INDEX idx_workbench_fin_loan_02 ON workbench_fin_loan (project_id);
CREATE INDEX idx_workbench_fin_loan_03 ON workbench_fin_loan (status);
COMMENT ON TABLE workbench_fin_loan IS '借支/借款';

-- ----------------------------
-- workbench_fin_loan_offset（借支冲销）
-- biz_type: PAYROLL/REIMBURSE/CASH_REPAY/OTHER；同一业务单据对同一借款只冲一次。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_fin_loan_offset_seq START 1;
CREATE TABLE workbench_fin_loan_offset (
  id int8 NOT NULL,
  loan_id int8 NOT NULL,
  biz_type varchar(32) NOT NULL,
  biz_id int8 NOT NULL,
  amount numeric(24,6) NOT NULL,
  offset_date date NOT NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_fin_loan_offset ADD CONSTRAINT pk_workbench_fin_loan_offset PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_fin_loan_offset ON workbench_fin_loan_offset (loan_id, biz_type, biz_id) WHERE deleted = 0;
CREATE INDEX idx_workbench_fin_loan_offset_01 ON workbench_fin_loan_offset (biz_type, biz_id);
COMMENT ON TABLE workbench_fin_loan_offset IS '借支冲销明细';

-- ----------------------------
-- workbench_payroll（工资单头）
-- tax_enabled 默认 false（个税默认不扣）；period_ym 形如 2026-11。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_payroll_seq START 1;
CREATE TABLE workbench_payroll (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  period_ym varchar(7) NOT NULL,
  scope_type varchar(16) NOT NULL DEFAULT 'ALL',
  scope_id int8 NULL,
  status int2 NOT NULL DEFAULT 0,
  tax_enabled bool NOT NULL DEFAULT false,
  total_normal_hours numeric(24,2) NOT NULL DEFAULT 0,
  total_overtime_hours numeric(24,2) NOT NULL DEFAULT 0,
  total_gross_amount numeric(24,6) NOT NULL DEFAULT 0,
  total_tax_amount numeric(24,6) NOT NULL DEFAULT 0,
  total_loan_offset_amount numeric(24,6) NOT NULL DEFAULT 0,
  total_deduction_amount numeric(24,6) NOT NULL DEFAULT 0,
  total_net_amount numeric(24,6) NOT NULL DEFAULT 0,
  paid_amount numeric(24,6) NOT NULL DEFAULT 0,
  confirm_user_id int8 NULL,
  confirm_time timestamp NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_payroll ADD CONSTRAINT pk_workbench_payroll PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_payroll_no ON workbench_payroll (no) WHERE deleted = 0;
CREATE INDEX idx_workbench_payroll_01 ON workbench_payroll (period_ym, status);
CREATE INDEX idx_workbench_payroll_02 ON workbench_payroll (scope_type, scope_id);
COMMENT ON TABLE workbench_payroll IS '月工资单';

-- ----------------------------
-- workbench_payroll_item（工资明细，按工人 × 项目）
-- work_amount=记工应发；reimburse_amount=随工资发放的工人车船报销；
-- gross_amount=work_amount+reimburse_amount；net=gross-tax-loan_offset-deduction。
-- bank_name/bank_account 是发放时快照；tax_type 快照工人个税口径。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_payroll_item_seq START 1;
CREATE TABLE workbench_payroll_item (
  id int8 NOT NULL,
  payroll_id int8 NOT NULL,
  worker_id int8 NOT NULL,
  team_id int8 NULL,
  project_id int8 NOT NULL,
  work_type_id int8 NULL,
  normal_hours numeric(9,2) NOT NULL DEFAULT 0,
  overtime_hours numeric(9,2) NOT NULL DEFAULT 0,
  work_amount numeric(24,6) NOT NULL DEFAULT 0,
  reimburse_amount numeric(24,6) NOT NULL DEFAULT 0,
  gross_amount numeric(24,6) NOT NULL DEFAULT 0,
  loan_offset_amount numeric(24,6) NOT NULL DEFAULT 0,
  deduction_amount numeric(24,6) NOT NULL DEFAULT 0,
  tax_type varchar(16) NOT NULL DEFAULT 'NONE',
  taxable_amount numeric(24,6) NOT NULL DEFAULT 0,
  tax_amount numeric(24,6) NOT NULL DEFAULT 0,
  net_amount numeric(24,6) NOT NULL DEFAULT 0,
  bank_name varchar(128) NULL,
  bank_account varchar(255) NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_payroll_item ADD CONSTRAINT pk_workbench_payroll_item PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_payroll_item ON workbench_payroll_item (payroll_id, worker_id, project_id) WHERE deleted = 0;
CREATE INDEX idx_workbench_payroll_item_01 ON workbench_payroll_item (worker_id);
CREATE INDEX idx_workbench_payroll_item_02 ON workbench_payroll_item (project_id);
COMMENT ON TABLE workbench_payroll_item IS '工资明细';
```

### 2.5 DDL（V13：报销/付款/账户期初）

```sql
-- =============================================================================
-- V13: workbench 费用与支付（报销/付款/账户期初）
-- =============================================================================

-- ----------------------------
-- workbench_fin_reimburse（报销单头）
-- pay_with_salary=true 时，工人车船杂费可并入工资发放。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_fin_reimburse_seq START 1;
CREATE TABLE workbench_fin_reimburse (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  project_id int8 NULL,
  applicant_type varchar(32) NOT NULL,
  applicant_id int8 NOT NULL,
  reimburse_date date NOT NULL,
  total_amount numeric(24,6) NOT NULL DEFAULT 0,
  approved_amount numeric(24,6) NOT NULL DEFAULT 0,
  loan_offset_amount numeric(24,6) NOT NULL DEFAULT 0,
  paid_amount numeric(24,6) NOT NULL DEFAULT 0,
  pay_with_salary bool NOT NULL DEFAULT false,
  payroll_id int8 NULL,
  payment_id int8 NULL,
  status int2 NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_fin_reimburse ADD CONSTRAINT pk_workbench_fin_reimburse PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_fin_reimburse_no ON workbench_fin_reimburse (no) WHERE deleted = 0;
CREATE INDEX idx_workbench_fin_reimburse_01 ON workbench_fin_reimburse (project_id);
CREATE INDEX idx_workbench_fin_reimburse_02 ON workbench_fin_reimburse (applicant_type, applicant_id);
CREATE INDEX idx_workbench_fin_reimburse_03 ON workbench_fin_reimburse (status);
CREATE INDEX idx_workbench_fin_reimburse_04 ON workbench_fin_reimburse (reimburse_date);
COMMENT ON TABLE workbench_fin_reimburse IS '报销单';

-- ----------------------------
-- workbench_fin_reimburse_item（报销明细）
-- expense_category=WORKER_TRAVEL 时带 worker_id/team_id（工人往返/调遣车船费）。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_fin_reimburse_item_seq START 1;
CREATE TABLE workbench_fin_reimburse_item (
  id int8 NOT NULL,
  reimburse_id int8 NOT NULL,
  project_id int8 NULL,
  cost_code_id int8 NULL,
  expense_category varchar(32) NOT NULL,
  amount numeric(24,6) NOT NULL,
  tax_amount numeric(24,6) NOT NULL DEFAULT 0,
  invoice_no varchar(64) NULL,
  worker_id int8 NULL,
  team_id int8 NULL,
  description varchar(255) NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_fin_reimburse_item ADD CONSTRAINT pk_workbench_fin_reimburse_item PRIMARY KEY (id);
CREATE INDEX idx_workbench_fin_reimburse_item_01 ON workbench_fin_reimburse_item (reimburse_id);
CREATE INDEX idx_workbench_fin_reimburse_item_02 ON workbench_fin_reimburse_item (project_id, expense_category);
CREATE INDEX idx_workbench_fin_reimburse_item_03 ON workbench_fin_reimburse_item (worker_id);
COMMENT ON TABLE workbench_fin_reimburse_item IS '报销明细';

-- ----------------------------
-- workbench_fin_attachment（单据附件）
-- file_id 指向 infra_file；file_url 为访问地址。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_fin_attachment_seq START 1;
CREATE TABLE workbench_fin_attachment (
  id int8 NOT NULL,
  biz_type varchar(32) NOT NULL,
  biz_id int8 NOT NULL,
  file_id int8 NULL,
  file_url varchar(500) NOT NULL,
  file_name varchar(255) NULL,
  file_size int8 NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_fin_attachment ADD CONSTRAINT pk_workbench_fin_attachment PRIMARY KEY (id);
CREATE INDEX idx_workbench_fin_attachment_01 ON workbench_fin_attachment (biz_type, biz_id);
COMMENT ON TABLE workbench_fin_attachment IS '单据附件';

-- ----------------------------
-- workbench_fin_payment（付款单头）
-- payment_type: SALARY/REIMBURSE/LOAN/SUBCONTRACT/PREPAY/TAX/OTHER
-- status: 0 草稿/10 已审批/20 已过账/30 失败/40 作废
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_fin_payment_seq START 1;
CREATE TABLE workbench_fin_payment (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  payment_type varchar(32) NOT NULL,
  payee_type varchar(32) NOT NULL,
  payee_id int8 NULL,
  account_id int8 NOT NULL,
  payment_method varchar(16) NOT NULL DEFAULT 'BANK',
  payment_date date NOT NULL,
  total_amount numeric(24,6) NOT NULL DEFAULT 0,
  status int2 NOT NULL DEFAULT 0,
  project_id int8 NULL,
  batch_no varchar(64) NULL,
  posted_time timestamp NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_fin_payment ADD CONSTRAINT pk_workbench_fin_payment PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_fin_payment_no ON workbench_fin_payment (no) WHERE deleted = 0;
CREATE INDEX idx_workbench_fin_payment_01 ON workbench_fin_payment (payment_type);
CREATE INDEX idx_workbench_fin_payment_02 ON workbench_fin_payment (payee_type, payee_id);
CREATE INDEX idx_workbench_fin_payment_03 ON workbench_fin_payment (account_id, payment_date);
CREATE INDEX idx_workbench_fin_payment_04 ON workbench_fin_payment (status);
COMMENT ON TABLE workbench_fin_payment IS '付款单';

-- ----------------------------
-- workbench_fin_payment_item（付款明细）
-- biz_type: PAYROLL/REIMBURSE/LOAN/SUBCONTRACT_SETTLEMENT/PREPAY/OTHER
-- paid_amount 是本次付款前的已付；amount 是本次付款。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_fin_payment_item_seq START 1;
CREATE TABLE workbench_fin_payment_item (
  id int8 NOT NULL,
  payment_id int8 NOT NULL,
  biz_type varchar(32) NOT NULL,
  biz_id int8 NOT NULL,
  payable_amount numeric(24,6) NOT NULL DEFAULT 0,
  paid_amount numeric(24,6) NOT NULL DEFAULT 0,
  amount numeric(24,6) NOT NULL DEFAULT 0,
  status int2 NOT NULL DEFAULT 0,
  bank_txn_no varchar(64) NULL,
  fail_reason varchar(255) NULL,
  refund_of int8 NULL,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_fin_payment_item ADD CONSTRAINT pk_workbench_fin_payment_item PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_fin_payment_item ON workbench_fin_payment_item (payment_id, biz_type, biz_id) WHERE deleted = 0;
CREATE INDEX idx_workbench_fin_payment_item_01 ON workbench_fin_payment_item (biz_type, biz_id);
COMMENT ON TABLE workbench_fin_payment_item IS '付款明细';

-- ----------------------------
-- workbench_fin_account_opening（账户期初）
-- 资金台账只读汇总：期初 + ERP 已审核收付 + workbench 已过账收付。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS workbench_fin_account_opening_seq START 1;
CREATE TABLE workbench_fin_account_opening (
  id int8 NOT NULL,
  account_id int8 NOT NULL,
  opening_date date NOT NULL,
  opening_balance numeric(24,6) NOT NULL DEFAULT 0,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
ALTER TABLE workbench_fin_account_opening ADD CONSTRAINT pk_workbench_fin_account_opening PRIMARY KEY (id);
CREATE UNIQUE INDEX uk_workbench_fin_account_opening ON workbench_fin_account_opening (account_id) WHERE deleted = 0;
COMMENT ON TABLE workbench_fin_account_opening IS 'ERP 账户期初余额';
```

## 3. 菜单、权限、字典

### 3.1 菜单树（挂在 ERP 根 597 下）

| ID | 名称 | 类型 | parent | path | component | 权限前缀 |
|---|---|---|---|---|---|---|
| 31000 | 项目管理 | 目录 | 597 | `project` | — | — |
| 31001 | 项目台账 | 页面 | 31000 | `list` | `workbench/project/index` | `workbench:project:*` |
| 31010 | 劳务管理 | 目录 | 597 | `labor` | — | — |
| 31011 | 工人档案 | 页面 | 31010 | `worker` | `workbench/labor/worker/index` | `workbench:worker:*` |
| 31012 | 班组管理 | 页面 | 31010 | `team` | `workbench/labor/team/index` | `workbench:team:*` |
| 31013 | 工种与工价 | 页面 | 31010 | `work-type` | `workbench/labor/work-type/index` | `workbench:work-type:*` / `workbench:work-rate:*` |
| 31014 | 记工日 | 页面 | 31010 | `work-log` | `workbench/labor/work-log/index` | `workbench:work-log:*` |
| 31015 | 月工资 | 页面 | 31010 | `payroll` | `workbench/labor/payroll/index` | `workbench:payroll:*` |
| 31016 | 借支台账 | 页面 | 31010 | `loan` | `workbench/labor/loan/index` | `workbench:loan:*` |
| 31017 | 工人车船杂费 | 页面 | 31010 | `worker-travel` | `workbench/labor/worker-travel/index` | `workbench:reimburse:*`（按 `WORKER_TRAVEL` 过滤） |
| 31020 | 项目财务 | 目录 | 597 | `finance` | — | — |
| 31021 | 报销单 | 页面 | 31020 | `reimburse` | `workbench/finance/reimburse/index` | `workbench:reimburse:*` |
| 31022 | 付款单 | 页面 | 31020 | `payment` | `workbench/finance/payment/index` | `workbench:payment:*` |
| 31023 | 资金流水 | 页面 | 31020 | `fund-ledger` | `workbench/finance/fund-ledger/index` | `workbench:fund-ledger:query` |
| 31024 | 成本科目 | 页面 | 31020 | `cost-code` | `workbench/finance/cost-code/index` | `workbench:cost-code:*` |
| 31030 | 报表 | 目录 | 597 | `report` | — | — |
| 31031 | 项目人工成本 | 页面 | 31030 | `project-labor-cost` | `workbench/report/project-labor-cost/index` | `workbench:report:query` |
| 31032 | 工资汇总 | 页面 | 31030 | `payroll-summary` | `workbench/report/payroll-summary/index` | `workbench:report:query` |

- 页面菜单 `permission=''`，按钮 `type=3` 带权限串（与 ERP 一致）。
- 按钮 ID 从 **31100** 起，按页面顺序分配；**每阶段只插入已实现页面的菜单**，避免 404。
- 图标建议：项目 `ep:office-building`、劳务 `ep:user`、财务 `ep:money`、报表 `ep:data-line`。
- 当前 `system_menu` 已有 30000/30001（空白工作台），31000+ 未被占用；ERP 菜单 597-736 不冲突。

### 3.2 权限清单

| 域 | 权限 |
|---|---|
| 项目 | `workbench:project:query/create/update/delete/export` |
| 合同 | `workbench:contract:query/create/update/delete` |
| 项目成员 | `workbench:project-member:query/create/delete` |
| 项目仓 | `workbench:project-warehouse:query/create/delete` |
| ERP 单据关联 | `workbench:project-erp-doc:query/create/delete` |
| 工人 | `workbench:worker:query/create/update/delete/export/sensitive` |
| 班组 | `workbench:team:query/create/update/delete` |
| 工种 | `workbench:work-type:query/create/update/delete` |
| 工价 | `workbench:work-rate:query/create/update/delete` |
| 记工 | `workbench:work-log:query/create/update/delete/confirm/void` |
| 工资 | `workbench:payroll:query/create/update/delete/confirm/pay/export` |
| 借支 | `workbench:loan:query/create/update/delete/pay` |
| 报销 | `workbench:reimburse:query/create/update/delete/approve/pay` |
| 付款 | `workbench:payment:query/create/update/delete/approve/post/void` |
| 资金台账 | `workbench:fund-ledger:query` |
| 成本科目 | `workbench:cost-code:query/create/update/delete` |
| 项目成本 | `workbench:project-cost:query` |
| 报表 | `workbench:report:query` |

- `workbench:worker:sensitive` 只授给需要看身份证/银行卡明文的角色；列表默认脱敏。
- 单用户阶段仍走角色授权（role 1 super_admin、role 300 erp）；P1 不做项目级数据权限，`workbench_project_member` 仅预留。

### 3.3 字典（V14）

| 字典类型 | 值 |
|---|---|
| `workbench_project_status` | 0 未开工 / 10 在建 / 20 已完工 / 30 已结算 / 40 已关闭 |
| `workbench_contract_type` | OWNER 业主 / SUPPLEMENT 补充 / SUPPLIER 采购 / SUBCONTRACT 分包 |
| `workbench_contract_status` | 0 草稿 / 10 生效 / 20 已终止 |
| `workbench_contract_pricing_method` | BOQ 清单 / LUMP_SUM 总价 / UNIT_PRICE 单价 / COST_PLUS 成本加酬金 |
| `workbench_contract_party_type` | CUSTOMER 业主 / SUPPLIER 供应商 / OTHER 其他 |
| `workbench_worker_status` | 0 在职 / 10 退场 / 20 停用 |
| `workbench_tax_type` | NONE 不扣税 / SALARY 工资薪金 / LABOR 劳务报酬 |
| `workbench_team_status` | 0 正常 / 20 停用 |
| `workbench_work_log_status` | 0 草稿 / 10 已确认 / 20 已作废 |
| `workbench_attendance_type` | FULL 全天 / HALF 半天 / LEAVE 请假 |
| `workbench_payroll_status` | 0 草稿 / 10 已确认 / 20 已付款 / 30 已作废 |
| `workbench_loan_status` | 0 待放款 / 10 已放款 / 20 部分冲销 / 30 已结清 / 40 已作废 |
| `workbench_reimburse_status` | 0 草稿 / 10 已审批 / 20 已付款 / 30 已作废 |
| `workbench_payment_type` | SALARY 工资 / REIMBURSE 报销 / LOAN 借支 / SUBCONTRACT 分包 / PREPAY 预付 / TAX 税金 / OTHER 其他 |
| `workbench_payment_status` | 0 草稿 / 10 已审批 / 20 已过账 / 30 失败 / 40 已作废 |
| `workbench_payment_method` | BANK 银行 / CASH 现金 / WECHAT 微信 / ALIPAY 支付宝 / OTHER 其他 |
| `workbench_payee_type` | WORKER 工人 / TEAM 班组 / EMPLOYEE 员工 / SUPPLIER 供应商 / SUBCONTRACTOR 分包商 / OTHER 其他 |
| `workbench_expense_category` | WORKER_TRAVEL 工人往返/调遣车船费 / TRAVEL 差旅 / MEAL 餐费 / HOTEL 住宿 / MATERIAL_MISC 材料杂费 / MISC 其他 |
| `workbench_cost_type` | LABOR 人工 / MATERIAL 材料 / MACHINE 机械 / SUBCONTRACT 分包 / EXPENSE 费用 / REWORK 返工 / TAX 税金 / OTHER 其他 |
| `workbench_payment_item_biz_type` | PAYROLL/REIMBURSE/LOAN/SUBCONTRACT_SETTLEMENT/PREPAY/OTHER |
| `workbench_loan_offset_biz_type` | PAYROLL/REIMBURSE/CASH_REPAY/OTHER |
| `workbench_project_member_role` | PM 项目经理 / SITE 施工员 / MATERIAL 材料员 / PAYROLL 劳资员 / FINANCE 财务 / VIEWER 查看 |

- 字典类型 ID 用 **700-721**，字典数据 ID 用 **3100-3203**；V14 末尾 `setval` 推进 `system_dict_type_seq` / `system_dict_data_seq`。
- 状态类同时用 Java 枚举（`ArrayValuable`）做服务端校验；字典只负责前端显示。

### 3.4 菜单/授权 SQL 形状

```sql
-- 页面（以项目台账为例）
INSERT INTO system_menu
  (id, name, permission, type, sort, parent_id, path, icon,
   component, component_name, status, visible, keep_alive, always_show,
   creator, create_time, updater, update_time, deleted)
VALUES (31001, '项目台账', '', 2, 0, 31000, 'list', 'ep:document',
        'workbench/project/index', 'WorkbenchProject', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- 按钮（以项目查询为例）
INSERT INTO system_menu
  (id, name, permission, type, sort, parent_id, path, icon,
   component, component_name, status, visible, keep_alive, always_show,
   creator, create_time, updater, update_time, deleted)
VALUES (31100, '项目查询', 'workbench:project:query', 3, 1, 31001, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
```

- 授权：role 1（super_admin）与 role 300（erp）各授一条；`system_role_menu` ID 从 **14000** 起，`WHERE NOT EXISTS (role_id, menu_id)` 判重。
- 迁移末尾：
  ```sql
  SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 12939), true);
  SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 9099), true);
  SELECT setval('system_dict_type_seq', COALESCE((SELECT MAX(id) FROM system_dict_type), 352), true);
  SELECT setval('system_dict_data_seq', COALESCE((SELECT MAX(id) FROM system_dict_data), 1634), true);
  SELECT setval('workbench_fin_cost_code_seq', COALESCE((SELECT MAX(id) FROM workbench_fin_cost_code), 0), true);
  ```

## 4. 后端设计

### 4.1 模块结构

```
backend/yudao-module-workbench/
  pom.xml
  src/main/java/cn/iocoder/yudao/module/workbench/
    controller/admin/project/    # 项目/合同/成员/仓/ERP 单据
    controller/admin/labor/      # 工种/工人/班组/工价/记工/工资/借支
    controller/admin/finance/    # 报销/付款/资金台账/成本科目
    controller/admin/report/     # 项目人工成本/工资汇总
    service/...
    dal/dataobject/...
    dal/mysql/...
    enums/...
    framework/erp/WorkbenchErpAdapter.java
    enums/ErrorCodeConstants.java
```

- `backend/pom.xml` 增加 `<module>yudao-module-workbench</module>`；`yudao-server/pom.xml` 增加依赖。
- workbench 依赖 `yudao-module-erp`（Adapter 只调用 DO/BO 级方法）；后续可换窄 `erp-api`。
- 包扫描沿用 `cn.iocoder.yudao.module.*`；不新建 server。
- 错误码 `1-031-xxx-xxx`：项目 `1_031_001_000`、合同 `1_031_002_000`、劳务 `1_031_010_000` 起、记工 `1_031_020_000`、工资 `1_031_030_000`、借支 `1_031_040_000`、报销 `1_031_050_000`、付款 `1_031_060_000`、成本 `1_031_070_000`、资金台账 `1_031_080_000`。

### 4.2 ERP Adapter（P1 只读主数据）

```java
public interface WorkbenchErpAdapter {
    ErpCustomerDO getCustomer(Long id);
    void validateCustomer(Long id);
    ErpSupplierDO getSupplier(Long id);
    void validateSupplier(Long id);
    ErpWarehouseDO getWarehouse(Long id);
    ErpAccountDO getAccount(Long id);
    void validateAccount(Long id);
    // P3 再补：
    // ErpStockDO getStock(Long productId, Long warehouseId);
    // void createStockRecord(ErpStockRecordCreateBO bo);
}
```

- 禁止调用吃 Controller VO 的方法（`getProductVOList`、`getStockPage`、各 `create*` 单据方法）。
- 所有 ERP 调用集中到 `WorkbenchErpAdapter`；单元测试 mock 该接口。
- P0 冒烟：用测试事务调用 `getCustomer/getSupplier/getWarehouse/getAccount`，确认 DO 字段与 ERP 服务可用；库存原语留到 P3。

### 4.3 工价解析（优先级 + 生效日期）

优先级：**WORKER > TEAM > WORK_TYPE > PROJECT**；同优先级取 `effective_from` 最新、`version` 最大；必须满足 `effective_from <= work_date` 且（`effective_to is null` 或 `>= work_date`）；`work_type_id != 0` 时还要求工种匹配。

```sql
SELECT *
FROM workbench_work_rate
WHERE deleted = 0 AND status = 0
  AND effective_from <= :workDate
  AND (effective_to IS NULL OR effective_to >= :workDate)
  AND (
    (scope_type = 'WORKER'    AND scope_id = :workerId) OR
    (scope_type = 'TEAM'      AND scope_id = :teamId) OR
    (scope_type = 'WORK_TYPE' AND scope_id = :workTypeId) OR
    (scope_type = 'PROJECT'   AND scope_id = :projectId)
  )
  AND (work_type_id = 0 OR work_type_id = :workTypeId)
ORDER BY CASE scope_type
           WHEN 'WORKER' THEN 1 WHEN 'TEAM' THEN 2
           WHEN 'WORK_TYPE' THEN 3 ELSE 4 END,
         effective_from DESC, version DESC
LIMIT 1;
```

- 找不到工价时拒绝保存记工，不默认为 0。
- 记工明细保存 `rate_id`、`unit_price`、`overtime_multiplier` 快照；调价只新增版本，不改历史。

### 4.4 记工金额与确认

```
amount = normal_hours × unit_price
       + overtime_hours × unit_price × overtime_multiplier
```

- 默认 `normal_hours=9.00`、`overtime_hours=0.00`；半天默认 `normal_hours=4.50`；请假 `normal_hours=0`。
- 记工单保存草稿可改；`confirm` 后锁定，明细不可改；`void` 前检查 `work_log_item.payroll_id` 为空（未进工资）。
- `confirm` 写 `workbench_document_event`（action=CONFIRM，from=0，to=10），并汇总 `work_log.total_amount`。
- 记工确认**不写成本**；成本在工资单确认时按工资明细写，避免日报/工资重复。

### 4.5 月工资生成与个税

1. 输入 `period_ym` + `scope_type/scope_id`，选已确认、`payroll_id IS NULL` 的记工明细。
2. 按 `worker_id + project_id` 汇总正常/加班工时与 `work_amount`，生成 `payroll_item`；再并入已审批、`pay_with_salary=true` 的工人车船报销到 `reimburse_amount`（要求报销有 `project_id`）。
3. 借支冲销：P1 **手工选择**（工资页列出该工人未结清借支，录入本次冲销额）；生成时只记录 `loan_offset_amount` 并校验 `offset_amount + amount <= loan.amount`，**确认时**才写 `fin_loan_offset(biz_type=PAYROLL, biz_id=payroll_id)` 并更新余额，避免草稿占用借支。
4. 个税：
   - `tax_enabled=false` → `tax_amount=0`、`tax_type=NONE`。
   - `tax_enabled=true` 且工人 `tax_type=SALARY/LABOR` → 按简化月度税率表计算；`taxable_amount=gross_amount`；允许人工改 `tax_amount`。
   - 不做累计预扣、年度汇算、专项附加扣除；税率表放字典/配置，不硬编码法律结论。
5. `gross_amount = work_amount + reimburse_amount`；`net_amount = gross_amount - tax_amount - loan_offset_amount - deduction_amount`。
6. `confirm` 后锁定；写 `fin_loan_offset` 并更新 `fin_loan` 余额；按 `payroll_item` 写 `workbench_project_cost`（`cost_type=LABOR`、`source_type=PAYROLL`、`source_item_id=payroll_item.id`），三者同一事务。
7. 付款单付款成功后回写 `payroll.paid_amount`、`payroll.status=20`、`payroll_item` 已付，并把随工资发放的报销单回写 `paid_amount/status=20`；付款**不重复写成本**。
8. 作废已确认工资单（未付款）时，写反向成本 `direction=-1`、`reversal_of=原成本 id`，清空 `work_log_item.payroll_id`，回滚借支冲销。

### 4.6 借支

- `workbench_fin_loan` 是唯一借支台账；`borrower_type=WORKER/TEAM/EMPLOYEE/OTHER`。
- 放款：`status 0→10`，可关联 `payment_id`；放款不是成本（资产）。
- 冲销：报销审批/工资确认时写 `fin_loan_offset`，更新 `offset_amount`、`balance_amount`、`status`（20 部分/30 结清）。
- 并发：`SELECT ... FOR UPDATE` 锁借支行；校验 `offset_amount + new <= amount`；余额不得为负。
- 退场：工人 `status=10` 前检查未结清借支；有余额则拒绝或走结清流程。

### 4.7 报销与付款

- 报销审批：`approved_amount <= total_amount`；可冲借支 `loan_offset_amount`；审批通过写 `workbench_project_cost`（`cost_type=EXPENSE`、`source_type=REIMBURSE`、`source_item_id=item.id`）。
- `pay_with_salary=true` 的工人车船杂费：不单独付款；工资生成时把已审批金额并入对应工人/项目的 `payroll_item.reimburse_amount`，`gross_amount = work_amount + reimburse_amount`；报销单回写 `payroll_id`。要求报销必须有 `project_id`；**同一报销单不得既进工资又单独付款**。
- 付款单：
  - 明细 `amount <= payable_amount - paid_amount`；部分付款更新源单 `paid_amount`/`pay_status`。
  - 付款过账（POSTED）才进资金台账；过账前可作废。
  - `PAYROLL/REIMBURSE/LOAN/SUBCONTRACT_SETTLEMENT/PREPAY` 过账**不写成本**（成本已在源单确认时写）；`TAX/OTHER` 过账写 `cost_type=EXPENSE/TAX` 成本。
  - 幂等：`(payment_id, biz_type, biz_id)` 唯一；重复提交返回已存在，不重复扣款/记账。
  - 失败重发：`payment_item.status=20` + `fail_reason`；重发用新 payment_item 或同单重试，禁止重复过账。

### 4.8 资金台账（只读汇总）

```
账户余额 = 账户期初
         + Σ ERP 收款（erp_finance_receipt.status=20，receipt_price）
         - Σ ERP 付款（erp_finance_payment.status=20，payment_price）
         + Σ workbench 收款（P2；P1 无）
         - Σ workbench 付款（workbench_fin_payment.status=20，total_amount）
```

- `workbench_fin_account_opening` 只存期初；不建第二套余额。
- 查询按账户/日期/项目筛选；ERP 单据项目归属用 `workbench_project_erp_doc`，未归属进“未归属”列表。
- 资金流水页面只读；不做写穿、不做桥接。

### 4.9 状态机

| 单据 | 状态 |
|---|---|
| 项目 | 0 未开工 → 10 在建 → 20 已完工 → 30 已结算 → 40 已关闭 |
| 合同 | 0 草稿 → 10 生效 → 20 已终止 |
| 记工单 | 0 草稿 → 10 已确认 → 20 已作废 |
| 工资单 | 0 草稿 → 10 已确认 → 20 已付款 → 30 已作废 |
| 借支 | 0 待放款 → 10 已放款 → 20 部分冲销 → 30 已结清；40 作废 |
| 报销单 | 0 草稿 → 10 已审批 → 20 已付款 → 30 已作废 |
| 付款单 | 0 草稿 → 10 已审批 → 20 已过账；30 失败；40 作废 |

- 只有已确认/已过账才写成本/台账；反审核/作废用反向分录，不物理删除。
- 每次转换写 `workbench_document_event`（操作人、时间、动作、前后状态、意见、快照）。

## 5. 前端设计

### 5.1 页面

| 页面 | 文件 | 关键交互 |
|---|---|---|
| 项目台账 | `views/workbench/project/index.vue` | 列表 + 新增/编辑抽屉；详情页签：合同、成员、项目仓、ERP 单据 |
| 工人档案 | `views/workbench/labor/worker/index.vue` | 列表/表单；身份证/银行卡默认脱敏，明文按钮需 `sensitive` 权限 |
| 班组管理 | `views/workbench/labor/team/index.vue` | 班组 + 成员维护 |
| 工种与工价 | `views/workbench/labor/work-type/index.vue` | 页签：工种、工价版本；工价显示生效区间/加班倍率 |
| 记工日 | `views/workbench/labor/work-log/index.vue` | 项目/日期/班组选择；工人网格；默认 9h；加班列；保存/确认/作废 |
| 月工资 | `views/workbench/labor/payroll/index.vue` | 期间/范围生成；明细可调税额/扣款；确认/付款；工资汇总页签 |
| 借支台账 | `views/workbench/labor/loan/index.vue` | 借支/放款/冲销/余额；退场结清 |
| 工人车船杂费 | `views/workbench/labor/worker-travel/index.vue` | 复用报销页组件，固定 `expense_category=WORKER_TRAVEL` |
| 报销单 | `views/workbench/finance/reimburse/index.vue` | 明细行、附件、审批、冲借支、付款/随工资 |
| 付款单 | `views/workbench/finance/payment/index.vue` | 从工资/报销/借支生成；部分付款；审批/过账/失败重发 |
| 资金流水 | `views/workbench/finance/fund-ledger/index.vue` | 账户/日期/项目筛选；期初/收入/支出/余额；只读 |
| 成本科目 | `views/workbench/finance/cost-code/index.vue` | 两级科目维护；默认 8 个科目 |
| 项目人工成本 | `views/workbench/report/project-labor-cost/index.vue` | 项目 × 期间人工/费用成本汇总 |
| 工资汇总 | `views/workbench/report/payroll-summary/index.vue` | 按工种/班组/项目汇总工时、应发、实发 |

### 5.2 前端约定

- API 放 `src/api/workbench/<domain>/index.ts`，沿用 yudao `requestClient` 与 `PageParam`。
- 列表用 `useVbenVxeGrid`；表单用 `useVbenForm` / `Modal`；与 `views/erp/**` 同构。
- 菜单路由由后端菜单生成；component 必须命中 `views/workbench/**`，否则 404。
- 权限用 `v-access:code="['workbench:xxx:query']"`；敏感字段按钮用 `workbench:worker:sensitive`。
- 金额显示 `formatMoney`，工时保留 2 位；比率显示百分比（`0.05` → `5%`）。
- 记工网格支持键盘连续录入；移动端只做响应式 H5，不做独立 App。

## 6. 迁移与上线

### 6.1 迁移清单

| 迁移 | 内容 | 应用时机 |
|---|---|---|
| `V11__workbench_project_core.sql` | 8 张项目/成本底座表 | P0 |
| `V12__workbench_labor.sql` | 11 张劳务/借支/工资表 | P1a |
| `V13__workbench_finance.sql` | 6 张报销/付款/期初表 | P1b |
| `V14__workbench_dict_and_cost_code.sql` | 22 个字典类型 + 数据；8 个默认成本科目；`system_dict_*` 与 `workbench_fin_cost_code_seq` 的 `setval` | P0 |
| `V15__workbench_project_menus.sql` | 项目管理菜单 + 按钮 + role 1/300 授权；`setval` | P0（页面已存在） |
| `V16__workbench_labor_menus.sql` | 劳务菜单 + 按钮 + 授权；`setval` | P1a（页面已存在） |
| `V17__workbench_finance_menus.sql` | 财务/报表菜单 + 按钮 + 授权；`setval` | P1b（页面已存在） |

- 迁移版本从 **V11** 起：V9（删字典）/V10（删菜单）已被 2026-11-18 模块清理占用。
- 每个迁移只建 `workbench_*` 对象，不改官方 system/infra 表（除 V14-V17 的菜单/字典/授权数据）。
- 可重复执行：建表用 `IF NOT EXISTS`；种子用 `ON CONFLICT (id) DO NOTHING` / `WHERE NOT EXISTS`；`setval` 按当前 max。
- V15-V17 插入前检查 ID 区间无活跃冲突；插入后断言本次插入行数 = 预期。

### 6.2 上线顺序

1. 备份数据库（`pg_dump`），记录 `system_menu`/`system_role_menu`/`system_dict_*` 行数。
2. 应用 V11-V14（表 + 字典 + 成本科目）。
3. 部署后端模块（P0 页面/接口），应用 V15。
4. 冒烟：登录、菜单、项目 CRUD、ERP Adapter。
5. P1a 页面/接口完成后应用 V16；P1b 完成后应用 V17。
6. 跑验收金用例；记录读数。
7. 回滚：停应用 → 按 V17→V11 逆序删除菜单/字典/授权/表/序列 → `setval` 回 max；恢复备份（如需）。

### 6.3 回滚 SQL 要点

```sql
-- 菜单/授权（按实际插入 ID 区间）
DELETE FROM system_role_menu WHERE menu_id BETWEEN 31000 AND 31299;
DELETE FROM system_menu WHERE id BETWEEN 31000 AND 31299;
-- 字典
DELETE FROM system_dict_data WHERE dict_type LIKE 'workbench_%';
DELETE FROM system_dict_type WHERE type LIKE 'workbench_%';
-- 表（逆序）
DROP TABLE IF EXISTS workbench_fin_account_opening;
DROP TABLE IF EXISTS workbench_fin_payment_item;
-- ... 其余表
DROP SEQUENCE IF EXISTS workbench_fin_account_opening_seq;
-- ... 其余序列
-- 序列回推
SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 12939), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 9099), true);
```

> 回滚只适用于本地/未产生业务数据；已录入工资/付款后不要回滚表，改用补丁迁移。

## 7. 验收金用例

> 每条给出可复现数据与预期；实施时把命令/读数写进 `docs/local-business-p0-report.md`。

### A. 工价与记工

1. **生效日期**：工人 W1 工价 30 元/时（2026-03-01 起）、35 元/时（2026-04-01 起）。3/31 记 9h → 270；4/1 记 9h → 315；新增 4 月工价后 3 月金额仍 270。
2. **加班倍率**：工价 30、倍率 1.0，9h 正常 + 2h 加班 → 330；新版本倍率 1.5，新记工 2h 加班 → 360；历史记工仍 330。
3. **记工确认锁**：确认后修改/删除返回业务错误；作废后不能再次确认；已进工资的记工不能作废。

### B. 工资与个税

4. **个税默认不扣**：工资单 `tax_enabled=false` → 税额 0，实发 = 应发 − 借支冲销 − 扣款；勾选后工人 `tax_type=SALARY` → 税额按简化表计算，可人工改；`NONE` 工人仍为 0。
5. **月工资汇总**：同一工人同月两个项目各 9h×30，工资明细 2 行、合计 540；确认后项目成本 2 行共 540；银行卡快照与工人档案一致。
6. **借支冲销**：借支 1000，报销冲 300、工资冲 200，余额 500；再冲 600 被拒；冲 500 后结清；余额不为负。
7. **工人车船杂费**：报销 200（`WORKER_TRAVEL`，`pay_with_salary=true`、有 `project_id`）审批后并入工资明细的 `reimburse_amount`，`gross_amount = work_amount + 200`，不单独付款；成本只记 200 一次；若又单独付款则被拒。

### C. 付款与资金台账

8. **部分付款/幂等**：工资净额 1000，付款 400 → `payroll.paid_amount=400`、`status=10`；重复提交同一付款不重复；再付 600 → `paid_amount=1000`、`status=20`；重复过账被拒。
9. **资金台账**：期初 10000；ERP 已审核付款 2000、已审核收款 5000；workbench 已过账付款 1000 → 余额 12000；未审核 ERP 单据、草稿付款不计入。
10. **成本不重复**：工资确认 10000 + 报销审批 500 → 项目成本 10500；付款不再加成本；工资作废写 −10000 反向分录，净 500。

### D. 权限与迁移

11. **敏感字段**：无 `workbench:worker:sensitive` 的用户看到身份证/银行卡脱敏；有权限的用户看到明文；无 `workbench:worker:query` 调用接口返回 403。
12. **菜单/迁移**：V11-V17 在现有库执行成功，`flyway_schema_history.success=true`；`workbench_*` 表 25 张；菜单 31000/31001、31010-31017、31020-31024、31030-31032 可见、页面无 404；role 1/300 授权数 = 2 × 菜单数；序列 `last_value > max(id)`。
13. **单据事件**：记工确认、工资确认、付款过账各写一条 `workbench_document_event`，from/to 状态正确。
14. **删除保护**：有合同/记工的项目不能删除；已确认记工不能删除；已付款工资不能作废；有明细的付款单不能删除。

### 验收命令（示例）

```bash
cd backend && mvn -pl yudao-module-workbench -am test
cd frontend && pnpm check:type && pnpm build:antd
docker exec postgresql psql -U postgres -d my-workbench -tAc \
  "SELECT count(*) FROM information_schema.tables WHERE table_name LIKE 'workbench_%';"
docker exec postgresql psql -U postgres -d my-workbench -tAc \
  "SELECT version, success FROM flyway_schema_history WHERE version::int >= 11 ORDER BY installed_rank;"
```

## 8. 实施顺序与工作量

| 批次 | 内容 | 预计（人日，含缓冲） |
|---|---|---|
| P0-A 底座 | 模块骨架、V11、Adapter、项目/合同、V14/V15、菜单冒烟 | 4-6 |
| P1a 劳务 | V12、工种/工人/班组/工价/记工/工资/借支后端 + 页面、V16 | 8-12 |
| P1b 财务 | V13、报销/付款/资金台账/成本后端 + 页面、V17 | 6-9 |
| 验收 | 单元测试、迁移冒烟、14 组金用例、运行手册 | 3-5 |
| **合计** | | **21-32** |

> 人日为单人全职、熟悉 yudao 的量级参考，无历史速率校准；用代码生成器可压低 20-30%。P0-A + P1a 合计 12-18 人日，与蓝图 P0+P1 的 13-20 接近；P1b 是拆出的财务页面与验收，故总额更高。若只能先做一件事，先做 **P1a 的记工→工资→借支**，它解决现场最痛的人工闭环；报销/付款紧随。

## 9. 风险与未决

| 风险 | 影响 | 缓解 |
|---|---|---|
| 25 张表 + 14 个页面一次做完 | 交付延期/半成品 | 按 P0-A/P1a/P1b 三批，每批可独立验收；菜单只随页面启用 |
| 跨模块依赖 `yudao-module-erp` | ERP 升级破坏编译 | 所有调用集中 `WorkbenchErpAdapter`；补契约/冒烟；后续窄 `erp-api` |
| 加密密钥 `mybatis-plus.encryptor.password` 变更 | 身份证/银行卡无法解密 | 备份密钥；密钥不进代码库；变更需数据迁移 |
| 个税简化税率表与实际申报不一致 | 工资税额偏差 | 默认不扣；税额可人工改；标注“内部测算，以税务申报为准” |
| 付款双入口（ERP 采购付款 + workbench 其他付款） | 用户漏看/重复录 | 资金台账只读汇总 + 未归属报表；采购付款菜单保留在 ERP；禁止双录 |
| `workbench` 与已有 30000「工作台」混淆 | 菜单/命名误解 | 新页面在 `/erp/**`；30000 保持空白首页；如需改名在 V11 前定 |
| 单用户无项目级数据权限 | 未来多用户返工 | 预留 `workbench_project_member`；P1 不做过滤 |
| 期初/历史数据 | 工资/借支/应收初始化缺失 | 先手工录入/CSV 导入；`workbench_fin_account_opening` 先做账户期初；历史工资单可后补 |
| 质保金/发票未进 P1 | 甲方结算要等 P2/P5 | P2 先做计量/应收/质保金；P5 发票；合同表已留 `retention_rate`/`invoice_required`/`parent_contract_id` |

## 10. P2-P5 衔接（本 plan 已留位）

- **P2 甲方财务**：`workbench_boq_item`、`workbench_fin_measurement(_item)`、`workbench_fin_receivable`、`workbench_fin_owner_receipt`、`workbench_fin_receipt_allocation`、`workbench_fin_retention(_release)`、`workbench_fin_retention_rate`、`workbench_fin_retention_adjustment`、`workbench_fin_payment_plan`、`workbench_fin_reconciliation(_item)`。
  - 质保金算法：月度 `retention = approved_amount × monthly_rate`（`period_ym` 全局一个比率）；竣工 `target = final_settlement_amount × contract.retention_rate`；差额多退少补。
- **P3 物资**：`workbench_material_requirement(_item)`、`workbench_supplier_quote(_item)`、`workbench_owner_material_*`、`workbench_material_issue(_item)`、`workbench_stock_check(_item)`；复用 ERP 库存原语。
- **P4 工程**：`workbench_wbs`、`workbench_daily_report(_item)`、`workbench_progress_record`、`workbench_rework`、`workbench_change_order(_item)`、`workbench_workpiece`、`workbench_process`、`workbench_piece_rate`、`workbench_piece_record`、`workbench_equipment_usage`、`workbench_material_freight`。
- **P5 分包/发票**：`workbench_subcontract_settlement(_item)`、`workbench_fin_invoice`、`workbench_fin_invoice_link`；2 层链（业主 → 我们 → 分包），发票可选，税率 3/9/13。

## 11. 拍板记录

| 日期 | 事项 | 答复 | 落点 |
|---|---|---|---|
| 2026-11-18 | 个税 | 默认不扣，选择了再扣 | D-104、`payroll.tax_enabled`、`worker.tax_type` |
| 2026-11-18 | 加班 | 默认 1.0 倍，可配 1.5/2.0 | D-105、`work_rate.overtime_multiplier` |
| 2026-11-18 | 质保金 | 每月计量按比例预扣，每月通用一个比率 | D-106、P2 `retention_rate(period_ym, rate)` |
| 2026-11-18 | 付款入口 | 默认拆分：采购付款留 ERP，其他走新模块，菜单挂 ERP 下 | D-103 |
| 2026-11-18 | 分包链 | 业主→我们→分包（2 层） | D-107 |
| 2026-11-18 | 发票 | 可选，税率 3/9/13 | D-108、P5 发票表 |

> 下一步：你确认本 plan（或指出要改的字段/范围）后，按 P0-A → P1a → P1b 开工；每批先交迁移/后端/页面/验收读数，再进下一批。
