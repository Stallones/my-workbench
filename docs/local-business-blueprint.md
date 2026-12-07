# 本地乙方项目业务蓝图（讨论稿）

> 生成日期：2026-11-18。状态：**讨论稿，未立项、未写代码、未改数据库**。
> 输入：ERP 现状（`docs/erp-business-map.md`）、本地业务需求（项目管理/工人/库存/工程/财务）、外部产品与领域模型调研（广联达、新中大、红圈、用友、金蝶、明源云、简道云、钉钉宜搭、Procore、Buildertrend、Sage 100 Contractor、Dynamics 365 Project Operations、Odoo、ERPNext、SAP 等）。
> 口径：所有结论以本仓库源码与迁移为准；外部产品只作形态参考，不照搬。无法核实的标“未核实”。

> **2026-11-19 架构变更（D-024）**：本项目已改为 **ERP 单域重构**。`yudao-module-workbench` 已并入 `yudao-module-erp`，代码包为 `cn.iocoder.yudao.module.erp.construction`；原 `workbench_*` 表/序列统一为 `erp_*`，接口 `/erp/*`、权限 `erp:*`、前端 `views/erp/construction`、`api/erp/construction`；菜单统一挂 ERP 根 `597`，不再有独立工作台根菜单。本文第 0、2.1、4 节中“新模块 / B-pure / 与 ERP 集成边界”的表述是 2026-11-18 的历史讨论，已被 D-024 取代；库存按单域方案重做。下文出现的 `workbench_*` 表名一律按 `erp_*` 阅读。

## 0. 结论：新模块承载项目业务；库存按“纯 B → A-lite”两级决策（历史，已被 D-024 取代）

**首选方向**：新建 `yudao-module-workbench`（项目业务域），以 `project_id` 为根维度，承载项目/合同、劳务、工程、财务、成本；复用 ERP 的 `erp_product` / `erp_product_category` / `erp_product_unit` / `erp_customer` / `erp_supplier` / `erp_warehouse` / `erp_account` 主数据。**不建议全量改造 ERP。**

**库存集成已确认（2026-11-18 用户答复）**：**少项目，一项目一现场仓，先走 B-pure**。乙供复用 `erp_stock` / `erp_stock_record`，用仓库当项目维度；采购订单等无仓库字段的单据用 `workbench_project_erp_doc` 关联；甲供走独立保管台账。A-lite（只给 ERP 库存域约 10 表加 `project_id`，8 个写库存流水的 Service 透传，ERP 页面加项目筛选）保留为“出现多项目共享仓/中央采购/要求 ERP 库存报表按项目”时的升级路径，不在 MVP 做。

- **不建议全量 A**：给采购/销售/财务 24-26 张表都加 `project_id`，会穿透 8 个库存服务、36+ VO、40+ 前端文件，且修不好 sale/finance 的语义。

命名说明：沿用 `docs/plan.md §4.6` 的 `cn.iocoder.yudao.module.workbench` / `yudao-module-workbench` / 表前缀 `workbench_` / 错误码 `1-031`。这是可逆命名；若担心与现有空白工作台首页混淆，可在写第一行代码前改成 `pm` / `project`，改坐标与包名即可。不要用上游预留的 `yudao-module-pms`。

### 0.1 决策矩阵

> 人日为量级参考，无历史速率校准；对抗核验判定为“不可验证”，只能用于比较相对大小，不能当交付承诺。

| 方案 | 做法 | 工作量（单人全职，含后端+前端，不含需求澄清） | 风险 | 结论 |
|---|---|---|---|---|
| **A 全量改造 ERP** | 给采购/销售/库存/财务单据加 `project_id`/`owner_type`，项目/工人/工程表也建在 ERP 内 | 30-50 人日（最小口径）/ 45-65 人日（完整口径） | 高：动已验收代码；`projectId` 要穿透 8 个写库存流水的 Service；ERP 0 自动化测试；完整口径接近重做事务层 | 不推荐 |
| **A-lite 只扩库存域** | 只给 ERP 库存域约 10 表加 `project_id`（可选 `owner_type`），8 个库存 Service 透传，ERP 库存页面加项目筛选；其余业务在新模块 | 8-12 人日 + ERP 库存回归 | 中：动已验收库存代码；ERP 0 测试；需先补冒烟/契约测试 | **升级路径**（出现共享仓/中央采购时） |
| **B-pure 新模块 + ERP 主数据/乙供库存底座** | 新建 `workbench_*`；复用 7 张主数据与 `erp_stock`/`erp_stock_record`；一项目一现场仓 + 单据关联；甲供独立台账；ERP 0 改动 | MVP 10-14 人日；P0-P4 约 35-50 人日（含 30-50% 缓冲）；P5 另计 4-8 | 中：跨模块依赖 ERP 内部 Service/DO；项目仓约定；ERP 页面不能按项目筛选；两套盘点 | **已选（MVP）** |
| **C 完全独立** | 自建产品/供应商/仓库/库存/采购/入库/出库/盘点/财务全套 | 35-55+ 人日 | 高：重复实现已验收库存/采购；双份主数据与库存账；并发/负库存/反审核坑重踩 | 不推荐，除非明确停用 ERP |

### 0.2 反方最强论点与回应

**A-lite 最强论点（也是纯 B 的最大弱点）**：项目不是 ERP 单据的可选标签，而是采购、入库、出库、盘点、库存余额、付款的共同第一维度。纯 B 里 `project_id` 只存在于 workbench 单据和 `project_erp_doc`，`erp_purchase_order`/`erp_purchase_in`/`erp_stock` 都没有项目字段；ERP 页面无法按项目筛选，所有项目库存/采购报表都要跨模块 join 且依赖人工关联；甲供/乙供两套账、两套盘点，现场“到底有多少料”没有一个数。

**回应**：
- 单项目/少项目、无共享仓/中央采购时，“一项目一现场仓”可以让 `erp_stock`/`erp_stock_record` 天然按项目统计；采购入库明细带 `warehouseId`，可推断项目；采购订单用 `project_erp_doc` 补。先用 B-pure 验证业务，成本最低。
- 一旦出现多项目共享仓、中央采购、或要求 ERP 库存报表直接按项目筛选，就升级 A-lite；A-lite 只动库存域 10 表，不动 sale/finance，不重做 ERP 事务层。
- 无论 B-pure 还是 A-lite，都要先补 ERP 库存冒烟/契约测试；ERP 当前 0 自动化测试是共同风险。
- 甲供材与乙供材的所有权/计价不同，即使 A-lite 加 `owner_type`，甲供仍建议独立保管台账或至少独立货主维度；不要为了“一个数”把甲供计入乙方存货价值。

**A 全量最强论点**：只有同模块同表，才能保证每张 ERP 单据都带项目，报表无需跨模块 join。**回应**：A 修不好 `sale`（报量不是商品销售）与 `finance`（工资/报销不是供应商付款）的语义；加 `project_id` 只解决“归项目”，不解决“单据类型”。全量 A 的成本与回归面远大于 A-lite + 新模块。

**C 最强论点**：零耦合，ERP 升级/删除不影响。**回应**：ERP 已验收且继续用于采购/库存/账户；C 双份主数据、双份库存账，代码量约为 B 的 1.6-2 倍；单用户本地投入产出比最差。C 只在明确停用 ERP 时选。

**B 最强反方**：直接依赖 ERP 内部 Service/DO，无 DTO 契约；长期有两套 UI、两次盘点、手工关联、两套付款。**回应**：所有 ERP 调用集中到 `WorkbenchErpAdapter`；项目仓/单据关联/未归属报表把操作成本显性化；若操作成本不可接受，升级 A-lite 或单付款入口。

### 0.3 关键设计选择

| 选择 | 决定 | 为什么 | 可逆性 |
|---|---|---|---|
| 架构 | 新模块承载项目/劳务/工程/财务 | 领域不同；保护已验收基线（项目偏好，不是技术硬约束） | 可逆（成本中） |
| 乙供库存 | MVP 复用 `erp_stock`/`erp_stock_record` + 一项目一现场仓；多项目共享仓时升级 A-lite | 先低成本验证；保留单一库存真相的升级路径 | 可逆（A-lite 需迁移） |
| 甲供材 | 独立 `workbench_owner_material_*` 保管台账 | 所有权/计价口径与乙方存货冲突 | 可逆（需数据迁移） |
| 项目归属 | 一项目一现场仓 + `workbench_project_erp_doc` | `erp_stock` 的唯一键是 `(product_id, warehouse_id)`（主键是 `id`），无 project | 可逆（A-lite 加 project_id） |
| 工价 | 生效日期 + 版本 + 单据快照 | 调价不能改历史工资 | 低/近不可逆 |
| 成本 | 追加式 `workbench_project_cost`，来源唯一键 + 反向分录 | 可审计、防重复 | 低 |
| 报量 | 自建 `workbench_fin_measurement`，不用 `erp_sale_*` | 销售会扣库存、强制商品数量，语义错误 | 高 |
| 付款 | 采购付款留 ERP；工资/报销/借支/分包/甲方收款走 workbench；**菜单可挂在 ERP 根 597 下（M1），数据模型分开**；资金台账用只读汇总视图 | 避免两套余额/桥接漂移；保留 ERP 采购付款规则；用户只看到一个 ERP 入口 | 中（可改单入口） |
| 审批 | 轻量状态机 + `workbench_document_event`，不接 BPM | BPM 未启用 | 高 |
| 菜单/ID | 31000+；role_menu 14000+；dict 700/3100；错误码 1-031；迁移从 **V11** 起（V9/V10 已被 2026-11-18 模块清理占用） | 实库序列 last_value：menu 30004、role_menu 13648、dict_type 353、dict_data 1635；active menu max 30000、active role_menu max 13500；V9 后字典只剩 27 类/127 条 | 低（授权后难改） |

## 1. 业务域与限界上下文

| 限界上下文 | 职责 | 核心聚合 | 与 ERP 关系 |
|---|---|---|---|
| 项目与合同 | 项目、合同、BOQ、成员、项目仓、单据关联 | PROJECT / CONTRACT / BOQ_ITEM | 复用客户、供应商档案 |
| 劳务 | 工人、班组、工种、工价、记工（点工、9h/天、加班）、月工资/个税、借支、**工人往返/调遣车船杂费** | WORKER / TEAM / WORK_LOG / PAYROLL | 仅复用账户 |
| 物资 | 材料需求、甲供保管、领料退料、盘点、报价、采购关联 | OWNER_MATERIAL_* / MATERIAL_ISSUE / SUPPLIER_QUOTE | 复用产品、供应商、仓库、`erp_stock`/`record`、采购订单/入库 |
| 工程履约 | WBS、日进度、返工、变更、工件/工序、**车辆/船舶/机械台班、材料运输/装卸/过磅** | WBS / DAILY_REPORT / CHANGE_ORDER / REWORK / EQUIPMENT_USAGE | 无 |
| 财务 | 报销、借支、付款、甲方合同/计量/应收/收款/质保/对账、资金台账 | REIMBURSE / PAYMENT / MEASUREMENT / RECEIVABLE | 复用账户；采购付款留 ERP |
| 成本与报表 | 项目成本、项目利润、驾驶舱、账龄 | PROJECT_COST | 读 ERP 采购/付款做归集 |

上下文关系：项目与合同 → 劳务/物资/工程 → 财务/成本；物资 → ERP 库存原语；财务 → ERP 账户。单体部署、模块内分包，不拆微服务、不加第二个 server。

## 2. 领域模型

### 2.1 表分组与命名

D-024 后统一 `erp_` 前缀（本表历史名称中的 `workbench_` 一律读作 `erp_`）；每表 `BaseDO` 五列、无 `tenant_id`/`dept_id`/外键、PG 序列、`numeric(24,6)`、金额单位「元」、逻辑删除。

> 下表是**目标态**表清单，不是一次建完；MVP 只建 P1（项目/劳务/报销/付款/成本）需要的表，其余按阶段追加。

| 组 | 表 |
|---|---|
| 项目/合同 | `workbench_project`、`workbench_contract`、`workbench_boq_item`、`workbench_project_member`、`workbench_project_warehouse`、`workbench_project_erp_doc` |
| 劳务 | `workbench_worker`、`workbench_team`、`workbench_team_member`、`workbench_work_type`、`workbench_work_rate`、`workbench_work_log`、`workbench_work_log_item`、`workbench_piece_record`、`workbench_workpiece`、`workbench_process`、`workbench_piece_rate`、`workbench_payroll`、`workbench_payroll_item`；**借支不另建表**，统一走财务 `workbench_fin_loan(_offset)` |
| 物资 | `workbench_material_requirement(_item)`、`workbench_supplier_quote(_item)`、`workbench_owner_material_in(_item)`、`workbench_owner_material_stock`、`workbench_owner_material_record`、`workbench_owner_material_statement`、`workbench_material_issue(_item)`、`workbench_stock_check(_item)` |
| 工程 | `workbench_wbs`、`workbench_daily_report(_item)`、`workbench_progress_record`、`workbench_rework`、`workbench_change_order(_item)` |
| 财务 | `workbench_fin_reimburse(_item)`、`workbench_fin_attachment`、`workbench_fin_loan(_offset)`、`workbench_fin_payment(_item)`、`workbench_fin_payment_plan`、`workbench_fin_measurement(_item)`、`workbench_fin_receivable`、`workbench_fin_owner_receipt`、`workbench_fin_receipt_allocation`、`workbench_fin_retention(_release)`、`workbench_fin_retention_rate`、`workbench_fin_retention_adjustment`、`workbench_fin_reconciliation(_item)`、`workbench_fin_reconciliation_adjustment`、`workbench_fin_opening_import(_item)`、`workbench_fin_invoice`、`workbench_fin_invoice_link` |
| 分包 | `workbench_contract`（`contract_type=SUBCONTRACT`，`parent_contract_id` 成链，不另建分包合同头）、`workbench_subcontract_settlement(_item)`（2 层分包，P5） |
| 资金/成本 | `workbench_fin_account_opening`（账户期初）、`workbench_fin_cost_code`、`workbench_project_cost` |
| 支撑 | `workbench_document_event` |

### 2.2 项目/合同

- `workbench_project`：项目编号、名称、甲方（`customer_id` 引用 `erp_customer`）、地点、合同额（汇总）、开工/竣工、状态、项目经理、备注。
- `workbench_contract`：统一合同台账，`contract_type` = OWNER / SUPPLEMENT / SUPPLIER / SUBCONTRACT；`party_type` + `party_id`；`contract_amount`、`pricing_method`（总价/单价/成本加酬金/清单）、`retention_rate`、`retention_months`、`advance_rate`、`payment_terms`、起止日期、`approval_status`、`file_url`。
- `workbench_boq_item`：合同清单/综合单价，`contract_id`、`wbs_id`、项目编码/名称/单位/数量/单价/金额，供计量与报量取价。
- `workbench_project_member`：项目成员与角色（项目经理/施工员/材料员/劳资/财务）；工人不建 `system_users`。
- `workbench_project_warehouse`：项目 ↔ ERP 仓库映射；MVP 约定“一项目一现场仓”。
- `workbench_project_erp_doc`：项目 ↔ ERP 单据关联（采购订单/入库/付款/收款），`biz_type` + `biz_id` 唯一，补 ERP 无 `project_id` 的缺口。

### 2.3 劳务

- `workbench_worker`：姓名、身份证、手机、工种、默认班组、银行卡、**个税类型 `tax_type`（NONE/SALARY/LABOR，默认 NONE 即不扣）**、入/退场日期、状态；身份证/银行卡用框架 `EncryptTypeHandler` 落库加密，`id_card_hash` 用于唯一校验，列表/详情默认脱敏，明文需 `workbench:worker:sensitive`。
- `workbench_team` / `workbench_team_member`：班组与成员，带有效期；班组长也是 worker。
- `workbench_work_type`：工种分类（木工/钢筋工/瓦工/架子工/普工等）；**默认点工**，不做点工/计件混合。
- `workbench_work_rate`：工价版本，`scope_type`（WORKER/TEAM/WORK_TYPE/PROJECT）+ `scope_id` + `effective_from` / `effective_to` + `version` + `unit_price`（元/小时）+ **`overtime_multiplier`（默认 1.000，可配 1.5/2.0）**；**调价不审批**，只新增版本，不改历史；记工明细快照 `rate_id`/单价/加班倍率。
- `workbench_work_log` + `_item`：按项目 × 日期 × 班组批量记工；**默认 9 小时/天，工时可调**；明细含工人、出勤（全天/半天/请假）、正常工时、**加班工时**、工种、`rate_id`、单价/加班倍率快照、金额=`正常工时×单价 + 加班工时×单价×加班倍率`；**月周期汇总**；单用户不设多级审批，记工单 `confirmed` 后锁定。
- `workbench_piece_record`：**不启用**（用户已确认工人工资不混合计件；工件计价见 §2.5 工程）。
- 借支不另建 `workbench_worker_advance`：统一走财务 `workbench_fin_loan` + `workbench_fin_loan_offset`（`borrower_type=WORKER/TEAM/EMPLOYEE`），借支是资产，扣款减少净额，退场结清；工人借支台账是 `fin_loan` 的过滤视图。
- `workbench_payroll` + `_item`：**月周期**汇总正常工时、加班工时、借支、扣款、工人车船报销（如随工资发放），形成工资单；`_item` 带 `worker_id` / `team_id` / `project_id` / `work_type_id`、正常/加班工时与金额、应发、**个税**、实发、银行卡快照；支持按工种、班组、全公司统计；**单用户只做“确认”不做多级审批**，确认后锁定并生成付款。**个税默认不扣**：工资单 `tax_enabled=false` 时税额为 0；勾选后按工人 `tax_type`（SALARY 工资薪金 / LABOR 劳务报酬）做简化按月预扣，不做累计预扣、年度汇算、专项附加扣除；税额允许人工调整。跨项目工人用“工资单头不绑单一项目 + 明细按项目分摊”承载。

### 2.4 物资

> **2026-11-19 库存设计已重做（D-026 v2.1）**：本节保留为 2026-11-18 的需求讨论，不再是实现依据。最终方案为 **BOQ 单维、工程量驱动**：产品/销售退出，`erp_boq_item`（WORK/MATERIAL）成为采购/甲供/库存/消耗唯一维度；取消领料、退料、项目盘点；计量审定/未来进度确认时按工程量行手工填写的材料消耗扣批次；只保留采购退货与甲供退回。v2.1 经代码评审补齐单一 `ErpStockLedgerService` 写入口、`posting_version` 幂等、一车一验收单一批次头、批次作废语义、对账必交付与旧接口硬下线。详见 `docs/erp-inventory-design.md`；下文 `workbench_owner_material_*`、`workbench_material_issue`、`workbench_stock_check` 等独立保管台账设计不再采用。

- `workbench_material_requirement(_item)`：项目/WBS 的材料需求，驱动询价与采购。
- `workbench_supplier_quote(_item)` + `workbench_supplier_quote_round`（P2）：按项目/材料收集多供应商、多轮报价；单价、税率、运费、交期、MOQ、有效期、版本；比价矩阵与拆分授标；`quote_item_id` 要能回链到 ERP 采购订单行（`workbench_project_erp_doc` 只到单据级，行级追溯需 `workbench_purchase_quote_link`），否则拆单/合并采购时无法追溯报价来源。
- **甲供材（用户已确认：乙方入库管理，不计超耗/损耗，按月对账）**：
  - `workbench_owner_material_in(_item)`：甲方/监理/材料员三方验收入库，只记数量/批次，可记备注单价但不进成本、不计入 `erp_stock` 的乙方存货价值；实物由乙方现场仓保管，在“项目库存”视图可见。
  - `workbench_owner_material_stock`：按 owner + project + warehouse + product + batch 的数量结存。
  - `workbench_owner_material_record`：不可变数量流水（入库/领用/退料/盘点调整/对账调整）。
  - `workbench_owner_material_statement(_item)`：**按月**按甲方/项目汇总期初 + 入库 - 领用 - 退料 = 结存；明细行按 product/batch/warehouse 展开；表头存签认与附件。**不做超耗/损耗扣款**，损耗/扣款字段保留但不启用（避免以后加规则时改表）。
- `workbench_material_issue(_item)`：按项目/班组/工人领用或退料；`owner_type` = OWNER（走保管台账）/ SELF（调用 ERP `createStockRecord(BO)` 写 `erp_stock`）；行带 `wbs_id`、`cost_code_id`、用途。
- `workbench_stock_check(_item)`：按项目/仓库/`owner_type` 盘点；甲供写保管台账，乙供写 `erp_stock`；**规定唯一入口**：项目盘点统一走 workbench，禁用/不引导 `erp_stock_check` 盘项目料，避免同一物料两次盘点、两条调整流水。统一 `count = actual - book`，复用前先修正 ERP 盘点 DO 注释与实现的符号差异。

### 2.5 工程

> **2026-11-19 实现状态（D-026 v2.1）**：进度记录/日报尚未实现；当前唯一“工程量确认”落点是月度计量审定（`erp_fin_measurement`）。P1 在计量行下手工填材料消耗并扣库存；未来进度确认复用同一 `erp_engineering_consumption` 服务和 `ErpStockLedgerService`，并用 `erp_project.consumption_source` 防止与计量双扣。

- `workbench_wbs`：项目工作分解（树），计划工程量、权重、起止、里程碑；与 `boq_item` 映射。
- `workbench_daily_report(_item)`：日施工日志；日期、天气、人数、机械、工作面、完成量、材料到场、问题、安全/质量事件、照片；作为计量/索赔/工资的原始证据。
- `workbench_progress_record`：按 WBS/日期累计已完工程量，来源 = 日报/工件加工/返工；供报量汇总。
- `workbench_rework`：返工原因、责任方（乙方/班组/甲方/供应商/材料/设计）、`worker_id` / `team_id` / `supplier_id`、返工工程量/工时/材料/费用、`deduction_amount` / `payroll_id` / `advance_id`、是否可向甲方计费、是否扣班组/供应商；返工量默认不计入正常进度。
- `workbench_change_order(_item)`：甲方要求/设计变更/现场签证/索赔；内容、工程量/金额增减、工期影响、甲方签认、**`file_url`/附件**、状态、`contract_version` / `boq_version`；批准后调整合同额/BOQ，并进入当期计量。变更与返工的关系：责任在甲方/设计 → 转变更；责任在班组/供应商 → 转扣款/索赔；乙方自身 → 进项目成本。
- **工件计价（用户已确认：对甲方/班组的加工计价；合同按清单计价、按月计量）**：
  - `workbench_boq_item` 的 `item_type` 支持 BOQ 清单项 / WORKPIECE_PROCESS 工件加工项；清单计价下，工件加工可直接作为 BOQ 行，不必另建一套计价。
  - `workbench_workpiece`：工件/构件档案（名称、规格、单位、图号、所属 WBS/BOQ）；`product_id` 仅作可选物料引用，**不进入 ERP 库存语义**。
  - `workbench_process`：工序/工艺路线；与工件组合形成加工单价。
  - `workbench_piece_rate`：工件 × 工序 × `pricing_party`（OWNER 甲方 / TEAM 班组 / SUBCONTRACTOR 外协）× 生效日期的单价版本；同一工件可同时有“对甲方报价”和“对班组结算价”，两者差额就是加工毛利。
  - `workbench_piece_record`：合格数量 × 单价 × `pricing_party`；必须带 `wbs_id` / `boq_item_id` / `team_id` / `supplier_id` 与 `source_type`；对甲方部分进入 `workbench_fin_measurement_item`（按月计量），对班组/外协部分进入分包结算或班组结算，**同一工作量不得同时进工资和计量**（用 `pricing_party` + 唯一键防重）。
- `workbench_equipment_usage`（车船/机械台班，用户归入工程管理）：车辆/船舶/机械档案、台班/航次/里程、燃料/过路/过闸/停泊、租赁或承运供应商；按项目/WBS 归集机械费，不混入工人报销。
- `workbench_material_freight`（材料运输/装卸/过磅，用户归入工程管理）：运输单/承运供应商/车船号/起止地/数量/单价/装卸费/过磅费；可关联 `erp_purchase_in` 或甲供入库，按项目/WBS 归集材料运费，P2 再做分摊。

### 2.6 财务

#### 报销

- `workbench_fin_reimburse(_item)` + `workbench_fin_attachment`：申请人、项目、费用类型、金额、票据号、说明、审批、冲借支、付款。
- `expense_category` 用字典而不是硬编码。按用户 2026-11-18 答复拆域：
  - **工人往返/调遣车船费（劳务/工人管理）**：走报销单，行带 `worker_id`/`team_id`，可随工资发放；菜单归“劳务管理”。
  - **车辆/船舶/机械台班、租赁、油耗、过路/过闸（工程管理）**：走 `workbench_equipment_usage`，不进报销单，按台班/航次归集机械费；菜单归“工程管理”。
  - **材料运输/装卸/过磅（工程管理）**：走 `workbench_material_freight`，可关联采购入库/甲供入库，按项目/WBS 归集材料运费；菜单归“工程管理”。
  - 其他差旅、住宿、餐费、材料杂费等仍走报销单。
- 头 `project_id` 为主归属；行 `project_id` 支持跨项目分摊；行 `cost_code_id` 进成本。
- 控制：`approved_amount <= total_amount`；`paid_amount + loan_offset_amount <= approved_amount`；借支余额不得为负；已付款不可编辑，红冲走反向单。

#### 借支

- `workbench_fin_loan`：借款人（员工/工人/班组）、项目、金额、已冲销、余额、审批、状态。
- `workbench_fin_loan_offset`：冲销来源（报销/工资/现金还款），`biz_type` + `biz_id` + 金额；一笔借款可分多次冲，报销/工资可冲多笔。

#### 支付

- `workbench_fin_payment(_item)`：付款类型 SALARY / REIMBURSE / LOAN / SUBCONTRACT / **PREPAY** / TAX / OTHER；收款对象 EMPLOYEE / WORKER / TEAM / SUPPLIER / SUBCONTRACTOR / OTHER；账户 `erp_account`；方式（银行/现金/微信/支付宝/其他）；日期、批次号、项目、审批、状态。
- 明细：`biz_type`（PAYROLL / REIMBURSE / LOAN / SUBCONTRACT_SETTLEMENT / **PREPAY** / OTHER）+ `biz_id` + 应付/已付/本次/状态；**预付款**用 `is_prepay` + `prepay_offset_amount` 支持“先付后结算、后续冲抵应付”；支持部分付款、多来源核销；跨付款单超付用事务内 `SUM` 校验 + 行锁，不能只靠唯一键。明细另带 `bank_txn_no` / `fail_reason` / `refund_of`，支持失败重发、原路退回。
- 付款执行：同一事务回写源单已付、写 `workbench_project_cost`（人工/费用）、写 `document_event`；资金台账由汇总视图实时反映，不写第二套余额。
- 工资批量发放：按项目/班组一张多明细，或一人一张；审批后导出银行代发文件（P3）；导入回执逐行置成功/失败；失败重发。
- **采购付款不在这里重复登记**：继续走 ERP `erp_finance_payment`（`biz_type=11/12`），项目归属用 `workbench_project_erp_doc` 补。若用户坚持“所有付款一个入口”，再评估让 `workbench_fin_payment` 引用 `ERP_PURCHASE_IN` 并调用 ERP Service 回写、同时关闭 ERP 付款菜单；二选一，禁止双录。

#### 甲方支付/应收

- `workbench_fin_measurement(_item)`：**按月计量/报量**；合同、项目、期间、申报金额、审定金额、扣款分列（预付款、甲供材、质保金、罚款、其他）、净额、状态、开票状态；行按 **BOQ 清单项**记部位/WBS、单位、数量、单价、金额；**按月付款**由计量净额生成应收/付款计划。
- `workbench_fin_receivable`：来源 MEASUREMENT / SETTLEMENT / RETAINAGE / ADVANCE / **OPENING** / OTHER；金额、已收、未收、到期日、状态；按审定净额生成；期初来源由 `workbench_fin_opening_import` 生成。
- `workbench_fin_owner_receipt`：收款类型 ADVANCE / PROGRESS / SETTLEMENT / RETENTION / OTHER；`settlement_type` = CASH / OWNER_DIRECT_PAY / ACCEPTANCE_BILL / MATERIAL_OFFSET / OTHER；现金收款必填 `account_id`，非现金可空并记对价方式；`unallocated_amount` 支持预收。
- `workbench_fin_receipt_allocation`：收款 → 应收分配；一张收款可分多张应收，一张应收可分多次收款；分配后更新未收。
- `workbench_fin_retention(_release)`：**合同设最终质保金比例 `contract.retention_rate`（总结算金额 × 固定百分比）**；**每月计量按“当月通用比率”预扣**：新增 `workbench_fin_retention_rate(period_ym, rate)`，全部项目共用一个当月比率、可每月调整；计量单快照 `monthly_retention_rate` 与 `retained_amount`；`workbench_fin_retention` 累计已扣/已释放；竣工结算时按 `target = 总结算金额 × contract.retention_rate` 多退少补，差额写 `workbench_fin_retention_adjustment`；部分释放必须留审批/签认。履约保证金、农民工工资保证金如需，另用 `retention_type` 区分。
- `workbench_fin_reconciliation(_item)`：按往来单位/项目/期间，表头存 `period_start` / `period_end` / `opening_balance` / `closing_balance`，明细列本期发生（合同/计量/开票/收款/调整）、双方金额、差异、确认、附件；确认后锁定，差异走 `workbench_fin_reconciliation_adjustment`，不改历史。
- `workbench_fin_payment_plan`：合同收付款计划（预付款/进度款/结算款/质保金节点、到期日、金额、条件），应收 `due_date` 与账龄从这里生成，不再只靠合同 `payment_terms` 文本。
- 期初导入：应收/应付/借支/质保金/已开票未收未付需要一次性期初批次（`workbench_fin_opening_import` + 明细）与对账方案，不能只导入账户期初。
- 账龄：按 `due_date` 分桶「未到期/0-30/31-60/61-90/91-180/180+」；质保金单独列示；不建物理账龄表。

#### 多层分包与发票（单独设计）

用户确认：**业主 → 我们 → 分包（2 层）**；**开票单独建表、发票可选**；**税率 3/9/13**。这块不塞进付款单，单独一组表：

- 分包合同复用 `workbench_contract`：`contract_type=SUBCONTRACT`、`party_type=SUPPLIER`（或扩展 SUBCONTRACTOR）、`parent_contract_id` 指向业主合同，形成 2 层链；**不另建 `workbench_subcontract` 头表**，避免两套合同台账。`retention_rate`、`pricing_method`、`payment_terms` 沿用。
- `workbench_subcontract_settlement(_item)`：分包月度结算/计量；按 BOQ/工序/工件加工量，扣质保金/借支/罚款，生成应付；2 层直接结算，`parent_settlement_id` 预留未来 3 层。
- `workbench_fin_invoice`：发票主表；`invoice_type`=SPECIAL/GENERAL/ELECTRONIC（专票/普票/电子票，可选），`invoice_direction`=OUTPUT（我们对业主）/INPUT（分包或供应商对我们），`counterparty_type/id`、`contract_id`、`measurement_id`/`settlement_id`、`invoice_code`/`invoice_no`/`invoice_date`/`amount`/`tax_rate numeric(9,6)`（存 0.03/0.09/0.13）/`tax_amount`/`status`/`red_flush_of`/`file_url`。
- `workbench_fin_invoice_link`：发票与合同/计量/结算/付款的多对多关联，支持“业主 → 我们 → 分包”逐级开票与票款对应；`chain_id` 标识同一合同链。
- `workbench_contract.invoice_required`（默认 false）：发票可选；不要求“先开票后付款”，付款单只记录票款状态，不阻塞。
- 规则：开票 ≠ 收款 ≠ 收入；进项/销项分开；红冲用负数/反向发票；发票号唯一（税局代码 + 号码）；2 层链路要能追溯“业主 → 我们 → 分包”的合同/结算/发票/付款。

#### 资金台账（关键集成设计）

**不建两套余额，不做写穿桥接。** 资金台账是只读汇总视图：

```
账户余额 = 账户期初
         + Σ 收款 IN（ERP erp_finance_receipt + workbench_fin_owner_receipt，已审核/已过账）
         - Σ 付款 OUT（ERP erp_finance_payment + workbench_fin_payment，已审核/已过账）
```

- `workbench_fin_account_opening` 只存每个 `erp_account` 的期初余额与期初日期。
- 资金流水页面实时汇总两个来源，按账户/项目/日期筛选；必要时物化快照，但快照不是事实源。
- 好处：没有“ERP 付款没进本地流水”的漂移，没有桥接失败；ERP 反审核（20→10）后汇总自动回退。
- 代价：查询要跨两个模块；项目归属依赖 `workbench_project_erp_doc` 或采购入库的现场仓推断；未归属单据要有“未归属”报表。

#### 成本

- `workbench_fin_cost_code`：两级成本科目（人工/材料/机械/分包/费用/返工/税金/其他；甲供损耗科目预留但不启用）。
- `workbench_project_cost`：追加式成本台账；`project_id`、`cost_type`、`cost_code_id`、`source_type`、`source_id`、`source_item_id`、`amount`、`business_date`、`reversal_of`；唯一键防重复过账。
- 项目利润 = 已审批计量收入 - 成本台账；现金流 = 收款 - 付款；甲供材不计乙方成本（用户确认不做超耗/损耗扣款）。

### 2.7 单据状态机

不混用单一 status，按单据类型使用：

- `approval_status`：0 草稿 / 10 待审批 / 20 已审批 / 30 已驳回 / 40 已撤回 / 50 已作废。
- `biz_status`：业务执行状态（如未开工/进行中/已完工/已结算）。
- `pay_status`：0 未付 / 10 部分 / 20 已付；`receive_status` 对称。
- 只有 `POSTED`/已审批才写成本、库存、工资、应收台账；反审核用反向分录，不物理删除已过账单据。
- `workbench_document_event` 记录每次状态转换：操作人、时间、动作、前后状态、意见、快照。

## 3. 关键流程

### 3.1 记工 → 工价 → 工资 → 发放

```mermaid
sequenceDiagram
  participant F as 班组长
  participant W as 记工服务
  participant R as 工价服务
  participant P as 工资服务
  participant C as 项目成本
  F->>W: 项目/日期/班组，批量录入出勤
  W->>R: 按 worker/team/work_type/project + work_date 解析
  R-->>W: rate_id、unit_price、version
  W->>W: 保存明细快照并计算金额
  W->>P: 审核锁定后按周期汇总
  P->>P: 点工（不混合计件）-借支-扣款+报销
  P->>C: 写入 LABOR 成本
  P->>P: 生成工资单与发放记录
```

### 3.2 甲供材入库 → 领用 → 盘点 → 对账

```mermaid
flowchart TD
  A[甲方/监理/材料员三方验收] --> B[甲供入库单]
  B --> C[甲供保管台账 +qty]
  D[班组领料申请] --> E{限额/库存足够?}
  E -- 否 --> D
  E -- 是 --> F[材料员审核发放]
  F --> G[领料/退料单]
  G --> H[甲供保管台账 -qty/+qty]
  I[盘点] --> J[账面 vs 实盘]
  J --> K[差异原因/责任/调整流水]
  K --> C
  L[月度对账] --> M[期初+入库-领用-退料=结存]
  M --> N[按月结存/甲方签认（不做损耗/扣款）]
```

### 3.3 供应商报价 → 采购 → 入库 → 成本

```mermaid
sequenceDiagram
  participant D as 需求
  participant Q as 报价服务
  participant S as 供应商
  participant B as 比价/授标
  participant E as ERP采购
  participant M as 物资/成本
  D->>Q: 项目/WBS/材料/数量/日期
  Q->>S: 多供应商/多轮询价
  S-->>Q: 单价/税率/交期/MOQ/有效期
  Q->>B: 比价矩阵
  B-->>Q: 授标（可拆分）
  Q->>E: 创建或关联采购订单
  E-->>M: 到货/采购入库
  M->>M: 更新 erp_stock/record + 项目成本
```

### 3.4 进度 → 计量 → 应收 → 收款

```mermaid
flowchart LR
  A[日进度/施工日志] --> B[进度记录]
  C[工件加工记录] --> B
  D[变更单] --> E[合同外金额/工程量]
  B --> F[计量明细]
  E --> F
  F --> G[本期+累计+质保金-扣款]
  G --> H[报量/计量单]
  H --> I[甲方确认]
  I --> J[应收]
  J --> K[收款/核销]
  K --> L[项目驾驶舱]
```

### 3.5 变更 → 返工 → 计价/扣款

```mermaid
flowchart TD
  A[甲方要求/设计变更/现场签证] --> B[变更单]
  B --> C[工程量/金额/工期影响]
  C --> D{甲方确认?}
  D -- 否 --> E[挂起/补充资料]
  D -- 是 --> F[合同额/BOQ 追加调整]
  F --> G[计量/报量]
  H[返工事件] --> I[返工单]
  I --> J{责任方?}
  J -- 甲方/设计 --> B
  J -- 班组/工人 --> K[班组结算/扣款]
  J -- 供应商/材料 --> L[供应商索赔/扣款]
  J -- 乙方自身 --> M[项目成本 REWORK]
```

### 3.6 报销 → 审批 → 冲借支 → 付款

```mermaid
flowchart LR
  A[报销单+票据] --> B[提交审批]
  B --> C{通过?}
  C -- 否 --> D[驳回/修改]
  C -- 是 --> E[冲借支]
  E --> F[付款单]
  F --> G[资金台账]
  G --> H[项目成本 EXPENSE]
```

## 4. 与 ERP 的集成边界（历史，已被 D-024 取代）

> D-024 后施工代码与 ERP 核心在同一 Maven 模块、同一 schema；本节“跨模块复用/调用约束”不再成立，保留作为当时的设计分析。实际代码通过 `ErpMasterDataAdapter` 复用客户/供应商/仓库/账户，库存下一步直接按单域扩展 ERP。

### 4.1 复用矩阵

| 能力 | ERP | workbench | 说明 |
|---|---|---|---|
| 产品/分类/单位 | `erp_product*` | 只读引用 | 材料主数据 |
| 甲方/客户 | `erp_customer` | 只读引用 + 扩展表 | 甲方档案 |
| 供应商/分包 | `erp_supplier` | 只读引用 | 供应商档案 |
| 仓库 | `erp_warehouse` | 项目仓映射 | 一项目一现场仓 |
| 账户 | `erp_account` | 只读引用 + 期初余额 | 资金台账 |
| 乙供库存余额/流水 | `erp_stock`/`erp_stock_record` | `createStockRecord(BO)` | 数量底座 |
| 乙供采购订单/入库/退货 | `erp_purchase_*` | 页面继续用 + 单据关联 | 项目归属补 |
| 采购付款 | `erp_finance_payment` | 只读引用 + 单据关联 | 保留 ERP 规则 |
| 销售单据 | `erp_sale_*` | **不复用** | 报量不是销售 |
| 销售收款 | `erp_finance_receipt` | **不复用** | 工程收款不是销售收款 |
| 工资/报销/借支/分包付款 | 无 | `workbench_fin_*` | 自建 |
| 甲方计量/应收/质保/对账 | 无 | `workbench_fin_*` | 自建 |
| 附件 | 财务无 | `workbench_fin_attachment` | 文件本体用 `infra_file` |

### 4.2 调用约束

- 只调用 DO/BO 级方法：`ErpProductService.getProduct/validProductList`、`ErpSupplierService.getSupplier/getSupplierList/validateSupplier`、`ErpCustomerService.getCustomer/validateCustomer`、`ErpWarehouseService.getWarehouse/validWarehouseList`、`ErpAccountService.getAccount/validateAccount`、`ErpStockService.getStock/getStockCount`、`ErpStockRecordService.createStockRecord(BO)/getStockRecord(id)`。
- 禁止调用吃 Controller VO 的方法（`getProductVOList`、`getStockPage`、各 `create*` 单据方法）。
- 所有调用集中到 `WorkbenchErpAdapter`，便于 ERP 升级时单点修改。
- 一次库存移动只调用 `createStockRecord(BO)`，不要先 `updateStockCountIncrement` 再 `createStockRecord`，否则库存会加两次；`bizItemId` 必填，表头级移动传 0。
- workbench 过账服务 `@Transactional(rollbackFor=Exception.class)`，同一事务内调用 ERP 库存原语、更新单据状态、写成本与事件；禁止异步/`AFTER_COMMIT`。

### 4.3 项目归属控制

- 一项目一现场仓（`workbench_project_warehouse`）；采购入库明细带 `warehouseId`，可推断项目。
- 采购订单等无仓库字段的单据用 `workbench_project_erp_doc`（唯一键 `biz_type+biz_id`）补项目。
- 提供“未归属 ERP 单据”对账页，防止绕过 workbench 建单。
- 共享仓库场景无法区分项目时，再评估只给 `erp_stock_record` 加 `project_id`（1 表小改）或自建台账。

## 5. 菜单/页面提案

**菜单挂在哪里是 UX 选择，不等于复用 ERP 表。** 两种都可以：

- **方案 M1（默认，符合“在 ERP 下面新开菜单”）**：把新目录挂在现有 ERP 根 `597` 下，ID 31000+；权限仍用 `workbench:*`，页面组件仍在新模块。用户只看到一个“ERP 系统”入口。
- **方案 M2（更清晰）**：新根 31000 `/biz`，与 ERP 平级；适合以后想把“项目业务”和“进销存”分开看。

两方案只是 `system_menu.parent_id` 不同，后端表/Service/权限不变；先用 M1，后续想拆再改 `parent_id`。下面是建议段位（挂在 597 下）：

| 段位 | 目录 | 页面 |
|---|---|---|
| 31010 | 项目管理 | 项目台账、合同与清单、项目成员、项目仓/单据关联 |
| 31020 | 劳务管理 | 工人档案、班组管理、工种与工价、记工日、加班统计、月工资/个税、借支台账、**工人往返/调遣车船杂费** |
| 31030 | 物资管理 | 材料需求、供应商报价、甲供入库、领料/退料、盘点、甲供对账、采购项目关联 |
| 31040 | 工程管理 | WBS/分部分项、日进度/施工日志、返工、变更单、**工件与工序/加工计价**、**机械台班/车船费**、**材料运输/装卸/过磅**、进度计量 |
| 31050 | 项目财务 | 报销单、借支放款、付款单、收款单、应收台账、质保金、对账单、资金流水、成本科目 |
| 31060 | 报表 | 项目驾驶舱、应收账龄、应付账龄、项目利润 |

- 权限前缀 `workbench:<domain>:<action>`；敏感字段单独 `workbench:worker:sensitive`。
- 角色建议：admin / pm / site / foreman / store / payroll / viewer；单用户也保留角色与日志。
- 顶级单页必须 type=2（V6 教训）；目录 + 子页用 type=1；每阶段只插入已实现页面的菜单，避免 404。
- PC 负责项目/合同/BOQ、工资、报价、计量、成本；移动端优先做记工网格、日报水印相机、收料/领料/盘点。**本仓库没有独立移动端**，移动优先只能做响应式 H5，不能默认已有 App。

## 6. MVP 与路线图

### 6.1 MVP 选择

建议 MVP = **项目 + 工人 + 记工 + 月工资（个税默认不扣、可开启；加班默认 1.0 倍、可配 1.5/2.0）+ 报销 + 付款 + 项目人工/费用成本**（“人钱闭环”），因为它歧义最少、数据链最短，且覆盖用户新增的财务诉求。用户已确认“工人不混合计件、工资不审批、甲供不超耗/损耗、按月对账”，P1/P3 可少建 6-8 张表（无计件工资、无多级审批、无损耗扣款），比目标态轻。甲方计量/应收作为 P2 紧随，物资与工程随后，多层分包/发票放 P5；2 层分包合同复用 `workbench_contract`，不另建分包头表。

> 下表的 P0-P4 相加约 37-49 人日，P5 另计；与决策矩阵的“35-50”一致。人日无历史速率校准，只能做相对比较，不能当承诺。

| 阶段 | 范围 | 产出/验收 | 人日（含 30-50% 缓冲） |
|---|---|---|---|
| **P0 底座** | 模块/迁移 V11+、Adapter、项目/合同/项目仓/成员、单据事件、菜单骨架；**B-pure 已定**；补 ERP 库存冒烟/契约测试 | 可启动、菜单可见、项目 CRUD、ERP 库存/主数据原语冒烟 | 3-6 |
| **P1 劳务 + 费用/支付** | 工人/班组/工种/工价、记工（默认 9h/天、工时可调、加班统计）、月工资、个税、借支、报销、付款、人工/费用成本 | “项目→班组→工价→记工→月工资→个税→发放→成本”闭环；调价不改历史；不混合计件、不审批 | 10-14 |
| **P2 甲方财务** | 甲方合同/BOQ、按月计量、应收、按月付款、收款/核销、质保金（总结算固定比例）、对账、账龄 | 能出项目应收账龄表与甲方对账单；收款可核销到计量；质保金台账可用 | 8-10 |
| **P3 物资** | 甲供入库/领用/退料/盘点/**按月对账**、供应商报价、采购关联、乙供领料、材料成本 | 甲供台账期初+入库-领用-退料=结存且按月签认；不做超耗/损耗扣款；乙供采购可归属；未归属单据报表 | 8-10 |
| **P4 工程/结算** | WBS/BOQ、日进度/施工日志、变更、返工、工件加工计价、进度计量联动 | 进度→计量→报量；变更→返工→计价三条责任路径；项目毛利 | 8-10 |
| **P5 多层分包/发票** | 分包合同/结算、进项/销项发票、发票链路、数据权限、移动 H5、银行代发文件/回执、窄 `erp-api` 门面 | 多层分包合同→结算→发票→付款链路可追溯；按需 | 6-10 |

> 人日为单人全职、熟悉 yudao 的全栈估算，不含需求澄清与反复改口径；F4 核验认为原估算偏乐观，故已加缓冲。若只能先做一件事，先做 P1 的报销/借支/付款/记工/工资，因为它解决现场最痛的费用与人工闭环。

### 6.2 验收金用例

1. 4/1 调价：3/31 记工按旧价、4/1 按新价；历史工资不变。
2. 点工不混合计件：同一工人同一日期同一项目只按工时计薪；工件计价不计入工资，另有对甲方/班组双价用例。加班默认 1.0 倍，改 1.5/2.0 后只影响新记工，历史快照不变；个税默认不扣，勾选后才按工资薪金/劳务报酬简化预扣。
3. 借支/扣款/退场结清：借支余额不为负；报销/工资可冲借支；退场出结清单。
4. 甲供入库-领用-退料-盘点-按月对账平；按月结存有签认；不做超耗/损耗扣款。
5. 报价→采购→到货→领料→成本不重复；未归属 ERP 单据可查。
6. 变更→返工→报量：甲方索赔/班组扣款/乙方成本三条路都走得通。
7. 工件加工计价：同一工件“对甲方报价”与“对班组结算价”分开，差额进加工毛利；同一工作量不得同时进工资和计量。
8. 收款→应收核销：一张收款分多张应收、一张应收分多次收款；预收不直接冲应收。
9. 质保金：每月计量按当月通用比率预扣，跨月比率可不同；竣工结算按合同最终比例（总结算金额 × 固定百分比）多退少补，台账累计已扣/已释放可追溯。
10. 反审核与幂等重试：已过账单据红冲不物理删除；重复提交不重复记账。
11. 资金台账：ERP 采购付款 + workbench 工资/报销付款合并后，账户余额与期初+流水一致。
12. 权限：非授权用户看不到财务/工资敏感字段；项目成员过滤（若启用）。

## 7. 需要拍板的业务规则

### 7.1 已确认（2026-11-18 用户答复）

- **车船杂费拆域**：工人往返/调遣的车费、船费、路桥、住宿餐补 → **劳务/工人管理**，走报销单，可随工资发放；车辆/船舶/机械台班、租赁、油耗、过路/过闸，以及材料运输/装卸/过磅 → **工程管理**，走机械台班/材料运费台账，不进工人报销。
- **工件计价**：**对甲方/班组的加工计价**（含材料 + 加工费），进产值/计量或分包结算，不进工人工资主模型；同一工件可同时有“对甲方报价”和“对班组结算价”，差额为加工毛利；合同按**清单计价**，工件加工可作为 BOQ 行。
- **库存架构**：**少项目，一项目一现场仓，先 B-pure**；A-lite 保留为共享仓/中央采购时的升级路径。
- **甲供材**：**乙方入库管理，不计算超耗/损耗，按月对账**；实物由乙方现场仓保管、在项目库存视图可见，但不计入乙方采购成本/存货价值；对账单按月按 product/batch/warehouse 展开。
- **工人与工资**：**自有工人、发个人**；**身份证/银行卡/个税必须**；**月周期**；**默认 9 小时/天、工时可调**；**需要加班统计**；**点工与计件不混合**；**调价/工资不设多级审批**（单用户确认即可）。**个税默认不扣（`tax_type=NONE`），需要时在工资单勾选再扣**；勾选后可选工资薪金/劳务报酬做简化按月预扣，不做累计预扣、年度汇算、专项附加扣除，税额允许人工调整。**加班默认 1.0 倍，可在工价版本配置 1.5/2.0**，记工/工资单快照倍率。
- **甲方结算**：**清单计价（BOQ）**、**按月计量**、**按月付款**；**质保金合同设最终比例 = 总结算金额 × 固定百分比**；**每月计量按“当月通用比率”预扣**（`workbench_fin_retention_rate(period_ym, rate)`，全部项目共用一个当月比率、可每月调整），竣工结算按合同最终比例多退少补；**发票单独建表、发票可选**，2 层分包链（业主 → 我们 → 分包），税率 3/9/13，专票/普票/电子票可选（合同链/结算链/发票链/付款链可追溯）。
- **付款入口的原则**：分开的是**数据模型**，不是菜单位置。采购付款继续用 `erp_finance_payment`（供应商 + 采购入库/退货，bizType 写死 11/12）；工资/报销/借支/分包/甲方收款用新模块 `workbench_fin_payment`。**新模块的财务页面可以挂在 ERP 根菜单下**（§5 方案 M1），用户只看到一个 ERP 入口；但不要复用 `erp_finance_payment` 去发工资/报销，否则要么给每个工人建假供应商、要么改 ERP 财务表/枚举/校验（等于全量 A）。

### 7.2 仍需确认（非阻塞；P1 不卡）

1. **甲供材对账签认**：按月已定；谁签认（甲方/监理/材料员）？是否收保管费？甲供是否单独仓？退料是否需甲方签收？
2. **项目与仓库**：一项目一现场仓已定；是否允许跨项目调拨/借料？是否有公司集中采购再分摊（出现则升级 A-lite）？
3. **数据权限**：单用户现在全量可见；未来是否按项目/角色隔离？项目经理/施工员/材料员/财务的可见范围？
4. **历史数据与期初**：ERP 产品/供应商/客户/仓库是否直接作为基础数据？项目、工人、班组、历史工日/工资、应收/应付/借支/质保金/账户期初如何初始化？需要一次性导入还是手工录入？

> 原第 1-5 项（付款入口、个税口径、质保金扣留、分包结构、发票细节）已在 2026-11-18 答复中确认，见 §7.1；P1 只做“人钱闭环”，这些不阻塞。

## 8. 外部调研要点（产品形态与设计模式）

### 8.1 产品形态

- **重型平台**：广联达、新中大 i8、明源云、建管家——项目/成本/物资/劳务/资金全周期，适合中大型企业；单项目/单用户过重，价格与实施成本高。
- **轻量 SaaS**：红圈、用友好业财、金蝶云星辰、斗栱云、施企云、益企工程云——项目为中心、人材机成本归集、物资全流程、甲方报量/变更签证；适合小团队，但仍有订阅与配置成本。
- **低代码/零代码**：简道云、钉钉宜搭、腾讯微搭、泛微 e-Builder——表单-流程-报表-驾驶舱，可自定义记工、工价、车船杂费、返工、工件计价；适合快速试错，但复杂台账（甲供对账、工资结算、应收核销）容易做成“表单堆”。
- **移动记工**：吉工家、鱼泡工地记工、品茗实名制——日历式记工、预设工价、借支/扣款、工资表导出、实名考勤；交互可借鉴，但不做项目成本/物资/财务。
- **国际**：Procore（Daily Log、Progress Billings、retainage）、Buildertrend、Sage 100 Contractor（AIA G702/G703、SOV、job cost）、Dynamics 365 Project Operations（WBS、成本价目表、承诺成本）、Odoo（analytic account、RFQ 比价）、ERPNext（项目维度、不可变 Stock Ledger、Employee Advance）、SAP（WBS、RFQ 授标、三单匹配）。
- **形态结论**：单项目/少项目、单用户/小团队不适合重型平台；更适合“轻量自建 + 移动记工交互参考”。本项目已有 yudao 底座与 ERP，复用比采购 SaaS 更划算。

### 8.2 可复用的设计模式

1. **项目/作业成本法**：项目为成本对象，WBS + cost code 归集人工/材料/分包/设备/费用；估算-预算-承诺-实际四层对比。
2. **WBS–BOQ–成本编码映射**：WBS 管进度、BOQ 管可计量单价、cost code 管财务归集；三者映射，禁止三套编码各自为政。
3. **SOV / 进度计量**：合同价拆成 Schedule of Values 行，每期记录 previous/current/cumulative，形成可审计计量。
4. **进度款/质保金**：本期产值 + 已进场未安装材料 - 质保金 - 预付款扣回 - 甲供材 - 罚款 = 本期应收；保留历次申请与累计已收。
5. **变更令/签证**：变更事件 → 影响估算（价格/成本/工期）→ 变更令 → 更新合同价、SOV、预算、进度基准；区分 instructed / constructive / provisional sum / daywork。
6. **返工/NCR**：不合格 → 返工单 → 原因/责任 → 返工工时/材料/外协成本 → 复检关闭；返工量默认不计入可收款进度。
7. **每日施工日志**：天气、人员、设备、工作面、完成量、材料到场、延误、安全/质量、照片；作为计量/索赔/工资原始证据。
8. **点工/计件双轨**：同一工人/班组支持 daywork 与 piecework 两类 earning line，用 `pay_basis` 区分；禁止同一工时重复计薪。**本项目工人工资只用点工，工件计价在工程域单独建模。**
9. **工价版本与生效日期**：工价、计件单价、合同单价按 `effective_from/to` + `version` 管理；历史单据冻结费率；调价只新增版本。
10. **工人往来账**：earning、advance、deduction、payment；余额 = 应得 - 已借 - 已扣 - 已付；退场结清。
11. **甲供材保管账**：所有权与占有分离；按 owner/project/warehouse/item/batch 记数量；不计乙方采购成本；月度对账、退料。**本项目用户确认不做损耗/扣款。**
12. **RFQ / 报价比较 / 授标**：需求 → 多供应商报价 → 比较矩阵（价格/税率/运费/交期/付款/质保/技术偏差）→ 拆分授标 → 采购订单；报价带版本与有效期。
13. **三单匹配**：采购订单、收货单、供应商发票；数量/价格容差内自动通过，差异挂起审批。
14. **不可变库存台账**：每次变动写不可变流水；当前库存是流水投影；取消/更正写反向流水；禁止修改历史。
15. **单据状态机与审计轨迹**：draft → submitted → approved → posted → closed；异常 cancelled/reversed；只有 posted 写台账；每次转换留操作人/时间/意见/前后状态/快照。
16. **幂等与并发**：业务唯一键 + `Idempotency-Key` + 乐观锁/行锁；重复提交不重复记账；跨模块事件用 transactional outbox（单机可先不做 MQ，但唯一键必须做）。
17. **模块化单体**：模块内高内聚，模块间通过公开 API/领域事件；每模块拥有自己的表，不跨模块直接写表。
18. **复式记账**（可选）：如果以后要出正式财务报表，再引入会计科目/凭证；MVP 先做项目成本台账，不一开始做总账。

### 8.3 对本项目的取舍

- **不做**：多租户、BPM、银企直连、OCR、电子发票、完整总账、移动 App、微服务。
- **要做**：项目维度、生效日期工价、点工（不混合计件）、**工件加工对甲方/班组双价**、借支往来、甲供保管账、供应商报价、日进度、变更/返工、机械台班/材料运费、计量的扣款分列、应收核销、质保金、对账、账龄、项目成本台账、单据事件、唯一键防重。
- **先做窄**：工件计价的双方价格/单位/验收规则、甲供对账周期、工人车船费是否随工资发放，先用字典/可配置字段承载，等实际单据验证后再固化，不提前写死业务规则。

## 9. 风险与未决

| 风险 | 影响 | 缓解 |
|---|---|---|
| 业务口径未定（甲供/工资/结算/工件双价） | 表结构返工 | P0 先确认 §7.2 的 1-6 项；用字典/枚举留扩展 |
| 跨模块依赖 ERP 内部 Service | ERP 升级破坏编译 | 所有调用集中 Adapter；补契约/冒烟测试；后续加窄 `erp-api` |
| 项目库存靠“一项目一现场仓”约定 | 共享仓库/中央采购场景失真；ERP 页面不能按项目筛选 | 未归属单据报表；出现共享仓/中央采购即升级 A-lite（库存域 10 表 + 8 个透传点） |
| 两套 UI、两套盘点、手工 project_erp_doc 关联 | 长期操作成本抵消开发节省 | 唯一盘点入口；未归属报表；评估单付款入口；A-lite 作为退出路径 |
| 人日估算无历史速率、与路线图易不一致 | 交付延期 | 只做相对比较；按阶段验收；每阶段留 30-50% 缓冲 |
| 资金台账跨两个来源 | 查询复杂、项目归属不全 | 只读汇总 + 未归属报表；不写穿 |
| 工资/报销审批单人多级 | 状态机复杂 | 先单级审批 + 金额分级；BPM 后接 |
| 甲供材数量与金额混用 | 成本口径错误 | 甲供只记数量、不计成本；不做损耗/扣款 |
| ERP 盘点符号注释与实现相反 | 盘点反向 | 复用前统一为 `actual - book`（前端/服务端已一致，DO 注释需修正） |
| 工期估算偏乐观 | 交付延期 | 已加 30-50% 缓冲；按阶段验收，不一次做完 |
| 菜单/权限 ID 冲突 | 主键冲突 | 31000+/14000+，迁移后 `setval` |
| 单用户数据权限缺失 | 未来多用户返工 | 预留 `project_member`；不在 MVP 做复杂过滤 |

### 9.1 对抗核验结论与修正（2026-11-18）

30 条关键断言：23 confirmed、5 refuted、2 unverifiable。已按核验结果修正本稿：

- **迁移版本**：S1/S2 原写 V9/V10 建新模块，与已应用的 V9（删字典）/V10（删菜单）冲突；本稿改为 **V11 起**。
- **`erp_account` 无余额字段**：不得把 `balance` 写进账户主数据；本稿用 `workbench_fin_account_opening` + 只读汇总视图。
- **menu/role_menu/dict 的“max”口径**：30004/13648/353/1635 是序列 `last_value`，不是表内 max；实库 active menu max=30000、active role_menu max=13500；V9 后字典只剩 27 类/127 条。ID 规划仍安全，但证据口径已改。
- **`erp_stock_record.total_count`**：是“旧余额 + 本次增量”的计算值，并发下可能不等于真实余额；已在 ERP 地图中改口径。
- **“ERP 0 改动”**：字面成立，但 B-full 有跨模块编译依赖、`system_dict_data` 自定义 bizType、`createStockRecord`/负库存行为契约；本稿明确“0 表 0 Java 改动 ≠ 0 耦合”，并要求契约/冒烟测试。
- **人日**：原估算无拆分、与路线图不一致；本稿改为相对量级并加缓冲，不作承诺。
- **A-lite**：原 S2 未把“只扩 ERP 库存域”作为正式选项；本稿新增 A-lite，并把它作为多项目/共享仓/中央采购时的条件推荐。
- **缺口补齐**：车船杂费 B/C 模型、工件计价与工资/计量的防重、返工责任与扣款字段、甲供对账单明细行、变更附件/版本、报价行级追溯、工资按工种/班组统计、项目盘点唯一入口、历史数据/期初、数据隔离，均已补入 §2/§7。
- **未完成**：国际产品调研子代理（R2）因结构化输出连续失败未返回；国际产品部分主要依据 R1/R3 与 S2 的二手引用，外部产品条款未逐条核验。

## 10. 证据与来源

### 10.1 本仓库

- `docs/erp-business-map.md`、`docs/erp-schema-map.md`、`docs/plan.md`、`docs/decision-log.md`、`docs/local-changes.md`。
- `backend/yudao-server/src/main/resources/db/migration/V1__erp_schema.sql` 至 `V10__delete_disabled_module_menus.sql`。
- `backend/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/**`。
- `frontend/apps/web-antd/src/{views,api}/erp/**`。

### 10.2 外部参考

- 广联达数字施工、新中大 i8、红圈工程、用友好业财、金蝶云星辰、明源云、建管家、蓝凌、致远、泛微、简道云、钉钉宜搭、腾讯微搭、斗栱云、施企云、益企工程云、吉工家、鱼泡工地记工、品茗实名制（产品页与公开资料，具体条款未逐条核验）。
- Procore Daily Log / Progress Billings；Buildertrend；Sage 100 Contractor（AIA G702/G703、SOV、retainage）；Microsoft Dynamics 365 Project Operations / Supply Chain（WBS、成本价目表、承诺成本、寄售/所有权转移）；Odoo RFQ；ERPNext Stock Ledger / Employee Advance；SAP RFQ 授标与三单匹配；FIDIC 甲供材条款。
- 具体 URL 见调研记录与上文产品名；外部产品功能以官方文档为准，价格与本地化能力未核实。

---

**下一步**：已收敛为正式计划 [`docs/local-business-p0-plan.md`](local-business-p0-plan.md)（P0 底座 + P1 劳务/费用/支付；25 张表、V11-V15 迁移、菜单 31000+、验收金用例）。本蓝图保留为讨论稿/决策来源，不替代 `docs/plan.md`，也不改变任何既有决策。
