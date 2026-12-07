# ERP 财务管理优化细化设计文档

> **状态**：**评审定稿（v1.0，仅设计文档，不改代码；已对齐仓库 `V39` / `V40–V41` / `V42–V43` 规划基线）**  
> **上游总纲**：[ERP 业务与财务联动总体架构设计](./erp-domain-architecture-design.md)  
> **关联设计**：  
> - `V33–V39`：三阶段及 P0–P2 闭环修复（已合入）；  
> - `V40–V41`：采购管理优化（公用供应商迁入财务更名「往来供应商」`637`、采购清单 `erp_purchase_catalog`、入库收票跟踪；菜单 `31630–31635`、字典 `761–763` / `3470–3478`）；  
> - `V42–V43`：[ERP 甲供管理、库存管理与工程管理优化细化设计文档](./erp-stock-owner-engineering-optimization-design.md)（预留菜单 `31640–31649`、字典 `764` / `3490–3499`）；  
> - **本次编号保留**：Flyway 迁移严格从 **`V44` / `V45`** 起编，菜单 ID 使用 **`31650–31669`**，字典 ID 使用 **`765–767` / `3500–3519`**（经全库迁移脚本核查 0 碰撞）。

---

## 0. 设计目标与全财务口径收口

### 0.1 四大核心优化目标
1. **高信息密度 9 页菜单体系（方案 B · Tab 聚合，保留后续一键切方案 A 分组目录能力）**：
   - 彻底隐藏 4 个实际不用/重复的菜单（`付款计划`、`甲方对账`、`应收账龄`、`项目人工成本`）；
   - 把强关联的页面按业务流合成 3 个 Tab 聚合页（`收款与应收`、`应付与付款`、`成本与毛利`）+ 新增 1 个 `发票与税费`；
   - 财务管理从 16 个可见页精简为 **9 个高信息密度平铺页**（3 级菜单直接点击直达，同时保留原页面组件与按钮权限串）。
2. **报销「付款截图 OSS 必填 + 审批弹窗看图过审」**：
   - 复用芋道统一文件通道 `/api/infra/file`（后台启用 OSS 主配置即直落 OSS）；
   - 新建/编辑草稿可直接上传截图；后端审批强制至少 1 张附件才可过审；审批弹窗直接展示缩略图支持放大看图核查；过审后锁定禁止删图。
   - **工人路费 & 餐费明确**：现有 [ExpenseCategoryEnum.java](file:///wsl.localhost/Debian/home/marcus/project/my-workbench/backend/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/construction/enums/ExpenseCategoryEnum.java) 已内置 `WORKER_TRAVEL`（工人往返/调遣车船费）、`MEAL`（餐费）、`HOTEL`（住宿）、`TRAVEL`（差旅），审批后均自动计入 `EXPENSE` 项目成本并进入项目毛利。
3. **收款单支持「资质公司扣完转净额」**：
   - 贴合“甲方付给资质公司 100 万，资质公司扣掉税差+管理费 5 万，实际打给我们银行卡 95 万”的常态：
   - 一张收款单同时记录 **银行实收净额（95 万）** + **资质扣税差（如 3 万）** + **资质管理费（如 2 万）** → 自动按 **毛回款总额（100 万）** 冲抵甲方应收（不再挂 5 万假欠款），银行账户与资金流水只进 **95 万实收**，扣税（`TAX`）与管理费（`EXPENSE`）自动计入项目成本。
4. **新增轻量「发票与税费」台账与项目汇总**：
   - 专为 **「个体（有季度免税额） ↔ 资质公司 ↔ 甲方」** 三方走票场景设计：
     - 记 3 类票：`资质 → 甲方`（对外销项票）、`个体 → 资质`（对内补票，实缴税额默认 0）、`供应商进项票`（抬头默认 `资质公司`，自动同步采购入库已登记收票的发票）；
     - 自动算出每个项目的 **「未给甲方开票额」**、**「尚缺资质公司票额（缺票报警）」** 与 **「项目实际税费成本」**。

---

## 1. 财务管理菜单重组（方案 B：16 页 → 9 页高信息密度平铺，`V45`）

### 1.1 彻底隐藏的 4 个冗余/不使用菜单
仅将 `system_menu.visible` 置为 `false`（不删除菜单记录、不破坏已有接口与审计数据）：
- `31045` 付款计划（现场按月计量审定直接生应收，不用死板节点计划）
- `31046` 甲方对账（直接使用应收台账与月度计量即可）
- `31047` 应收账龄（当前不需要账龄分析表）
- `31031` 项目人工成本（已被「项目成本台账」筛选人工完全覆盖）

### 1.2 新建 3 个 Tab 聚合页 + 1 个业务页（`31650–31658`）
> **架构技巧（可无缝切回方案 A）**：Tab 聚合页通过组件复用方式嵌入原业务子页（抽取各 `*Page` 内容组件，剥离外层 `<Page>` 壳以免双层滚动条），**原 `31042`/`31043`/`31044`/`31502`/`31022`/`31503`/`31504` 的 `visible` 置为 `false` 但保留其下挂的所有按钮权限（`31311–31335`、`31514–31517`、`31206–31212`）**。各聚合页内每个 Tab 依据原按钮权限动态显隐，且**未来若改回方案 A（4 个二级目录展开），只需 1 条菜单 SQL 切换 `visible` 与 `parent_id` 即可恢复独立页，零代码返工**。

| 新菜单 ID | 菜单名 | path | 前端组件路径 (`views/...`) | `component_name` (`defineOptions`) | 内嵌 Tab 构成与隐藏原页 |
|---|---|---|---|---|---|
| `31650` | **收款与应收** | `receivable-hub` | `erp/construction/finance/receivable-hub/index` | `ErpConstructionFinanceReceivableHub` | **Tab 1 应收台账**（原 `31042`）｜ **Tab 2 收款单**（原 `31043`）｜ **Tab 3 质保金**（原 `31044`） |
| `31651` | **应付与付款** | `payable-hub` | `erp/construction/finance/payable-hub/index` | `ErpConstructionFinancePayableHub` | **Tab 1 应付台账**（原 `31502`，勾单点"去付款"页内自动切到 Tab 2 并带入待付单据）｜ **Tab 2 付款管理**（原 `31022`） |
| `31652` | **成本与毛利** | `profit-hub` | `erp/construction/finance/profit-hub/index` | `ErpConstructionFinanceProfitHub` | **Tab 1 项目毛利报表**（原 `31504`，点击项目成本额支持页内下钻至 Tab 2 并预填 `projectId`+`costType`）｜ **Tab 2 项目成本台账**（原 `31503`） |
| `31653` | **发票与税费** | `invoice-tax` | `erp/construction/finance/invoice-tax/index` | `ErpConstructionFinanceInvoiceTax` | **Tab 1 发票登记台账** ｜ **Tab 2 项目开票与税费汇总**（配按钮 `31654–31658`） |

### 1.3 重组后「财务管理（`31020`）」最终 9 个可见菜单清单

| 排序 (`sort`) | 菜单 ID | 菜单名称 | 职责分组（内部逻辑） | 核心动作 |
|---|---|---|---|---|
| 1 | `637` | 往来供应商 | 基础档案 | 材料商/机械商税号、默认税率、收款银行卡（V41 已迁入） |
| 2 | `680` | 账户管理 | 基础档案 | 公户/个人卡/微信支付宝账户及期初余额 |
| 3 | `31650` | **收款与应收** | 收甲方钱 | 应收台账 ｜ 收款单（支持资质扣点）｜ 质保金（释放） |
| 4 | `31653` | **发票与税费** | 走票与税 | 发票台账（3 类票 + 采入自动同步）｜ 项目税费与缺票汇总 |
| 5 | `31015` | 工资单 | 成本单据 | 按月归集记工与随工资报销，确认记人工成本 & 进应付 |
| 6 | `31021` | 报销单 | 成本单据 | 工人路费/餐费/油修等，付款截图 OSS 必填看图过审 |
| 7 | `31651` | **应付与付款** | 付外面钱 | 应付台账（四源汇集，一键去付款）｜ 付款管理（唯一打款出口） |
| 8 | `31023` | 收支明细总账 | 资金对账 | 银行账户实时余额/流水 + 账户互转 + 其他收支 |
| 9 | `31652` | **成本与毛利** | 老板看账 | 项目毛利报表（产值-成本-现金流-剩料）｜ 项目成本台账下钻 |

---

## 2. 报销单增强：付款截图 OSS 必填 + 审批弹窗看大图过审

### 2.1 存储路径（零重复建设 OSS）
- 继续复用芋道已有文件上传体系 `/api/infra/file`（对应前端 `uploadFile`）：在管理后台「基础设施 → 文件配置」配置阿里云/腾讯云/MinIO 等 OSS 作为主配置后，图片自动落 OSS 并持久化 URL 至 `erp_fin_attachment`（`biz_type = 'REIMBURSE'`）。

### 2.2 四项改造规范

1. **创建/编辑草稿即支持直接传图（消除"先保存再重开"）**
   - `ReimburseSaveReqVO` 新增可选字段 `attachments: List<ReimburseAttachmentSaveReqVO>`；
   - `ErpFinReimburseServiceImpl.createReimburse` 在插入主子表后写入传入的 `attachments`；
   - `ErpFinReimburseServiceImpl.updateReimburse`：仅当 `updateReqVO.getAttachments() != null` 时才整体替换 `erp_fin_attachment`（若 `attachments == null` 则保持现有附件不被误删，与工程变更单/返工单 P2 修复保持一致）；
   - 前端 `reimburse/modules/form.vue` 内置「付款截图凭证（必填，支持多张）」照片墙上传控件（`a-upload` `list-type="picture-card"`，支持实时缩略图、放大预览、删改），打开新增即可直接上传。

2. **后端审批强校验至少 1 张截图**
   - 在 `ErpFinReimburseServiceImpl.approveReimburse` 获取行锁后、状态更新前校验：
     ```java
     List<ErpFinAttachmentDO> attachments = attachmentMapper.selectListByBiz(
             DocumentBizTypeConstants.REIMBURSE, reimburse.getId());
     if (CollUtil.isEmpty(attachments)) {
         throw exception(REIMBURSE_APPROVE_ATTACHMENT_REQUIRED, reimburse.getNo());
     }
     ```
   - `ErrorCodeConstants` 新增 `REIMBURSE_APPROVE_ATTACHMENT_REQUIRED`（「报销单必须至少上传 1 张付款截图凭证才允许审批」）。

3. **审批弹窗直接看大图过审**
   - 改造 `reimburse/modules/approve-form.vue`：打开弹窗时除调用 `getReimburse(id)` 外，同时调用 `getReimburseAttachmentList(id)` 并拉取明细简要信息；
   - 在「审批金额 / 审批意见」上方直接渲染 **「付款截图凭证」预览区**：
     - 图片类附件（`.jpg/.jpeg/.png/.webp/.gif` 或前缀匹配）用 Ant Design `<ImagePreviewGroup>` + `<Image>` 渲染缩略图网格，审批人**一点即看清晰原图、左右翻页、缩放旋转**；
     - 非图片附件（如 PDF/回单）展示文件名 + 点击预览/下载；
     - **若附件列表为空**：显示醒目红色警告提示「尚未上传付款截图凭证，无法通过审批，请先退回申请人补传」，并禁用确认按钮。

4. **过审锁定凭证，防止审计底稿被篡改**
   - `ErpFinReimburseServiceImpl.deleteReimburseAttachment(id)`：加锁读取主表 `ErpFinReimburseDO`，**仅当 `status == DRAFT (0)` 时允许删除**；已审批（`10`）/已付款（`20`）/已作废（`40`）严禁删除附件。
   - `createReimburseAttachment`：仅允许 `status IN (DRAFT, APPROVED, PAID)` 补充上传（`VOIDED` 禁止）。

### 2.3 工人路费、餐费等报销成本说明
- 工人往返车船费（`WORKER_TRAVEL`，校验须选工人）、餐费（`MEAL`）、住宿（`HOTEL`）、差旅（`TRAVEL`）审批后统一按明细 `projectId`（明细空则回退单头 `projectId`）写入 `erp_project_cost (cost_type = 'EXPENSE')`，归集到项目毛利表的「费用成本」。
- 若由工人先垫付并勾选「随工资发放（`payWithSalary = true`）」，审批时记一次成本、月底由工资单合并打款（工资单只把 `workAmount` 记人工成本，绝不双计）。

---

## 3. 收款单升级：支持「资质公司扣完转净额」（`erp_fin_owner_receipt`）

### 3.1 业务公式与字段扩展（`V44`）
保留 `amount` 作为 **本次收款毛额 / 冲抵应收总额**（保证既有 `allocated_amount <= amount`、`unallocated_amount = amount - allocated_amount` 与应收核销链路零破坏），新增 3 列：

| 列名 | 类型 | 默认值 | 含义 |
|---|---|---|---|
| `qual_tax_deduct_amount` | `numeric(24,6)` | `NOT NULL DEFAULT 0` | 资质公司扣税/税差（过账写入 `TAX` 成本） |
| `qual_mgmt_fee_amount` | `numeric(24,6)` | `NOT NULL DEFAULT 0` | 资质公司扣管理费/挂靠费（过账写入 `EXPENSE` 成本） |
| `net_cash_amount` | `numeric(24,6)` | `NOT NULL DEFAULT 0` | **实际银行收款净额**（进银行账户与资金流水、毛利实收） |

- **数学恒等式与 CHECK 约束**：
  $$\text{amount（冲抵应收毛额）} = \text{net\_cash\_amount（银行实收净额）} + \text{qual\_tax\_deduct\_amount（资质扣税）} + \text{qual\_mgmt\_fee\_amount（资质管理费）}$$
  约束 `chk_erp_fin_owner_receipt_qual_deduct`：
  `CHECK (qual_tax_deduct_amount >= 0 AND qual_mgmt_fee_amount >= 0 AND net_cash_amount >= 0 AND amount = net_cash_amount + qual_tax_deduct_amount + qual_mgmt_fee_amount)`
- **历史全表回填（不过滤 `deleted = 0`）**：
  `UPDATE erp_fin_owner_receipt SET net_cash_amount = amount WHERE qual_tax_deduct_amount = 0 AND qual_mgmt_fee_amount = 0 AND net_cash_amount = 0 AND amount <> 0;`

### 3.2 服务层、成本账、资金账与毛利表联动口径

1. **保存与校验（`ErpFinOwnerReceiptServiceImpl`）**：
   - 支持前端传 `netCashAmount` + `qualTaxDeductAmount` + `qualMgmtFeeAmount`（若历史调用只传 `amount` 而未传净额/扣费，后端自动令 `netCashAmount = amount`、`qualTax = 0`、`qualMgmt = 0`，100% 向后兼容旧 API 调用与单测）；
   - 重算并强校验 `amount = netCashAmount + qualTaxDeductAmount + qualMgmtFeeAmount > 0`；
   - `validateSettlementAccount`：**仅当 `settlementType == 'CASH' && netCashAmount > 0` 时要求 `accountId` 必填**（若整笔工程款全部被资质公司扣抵即 `netCashAmount == 0`，允许不填银行账户）；若传入 `qualTaxDeductAmount > 0` 或 `qualMgmtFeeAmount > 0`，`projectId` 必填（单头已必填）。

2. **过账与作废写项目成本（`ErpFinOwnerReceiptServiceImpl`）**：
   - **`postOwnerReceipt`**：
     - 应收核销仍按 **`amount`（毛额）** 执行；
     - 若 `qualTaxDeductAmount > 0` → 同一事务调用 `projectCostService.addCost`（`sourceType='OWNER_RECEIPT'`, `sourceId=receipt.id`, `sourceItemId=1L`, `costType='TAX'`, `costCodeId=0L`, `postingVersion=0`, `amount=qualTaxDeductAmount`, `businessDate=receipt.receiptDate`, `remark='收款资质扣税 ' + receipt.no`）；
     - 若 `qualMgmtFeeAmount > 0` → 同一事务调用 `projectCostService.addCost`（`sourceType='OWNER_RECEIPT'`, `sourceId=receipt.id`, `sourceItemId=2L`, `costType='EXPENSE'`, `costCodeId=0L`, `postingVersion=0`, `amount=qualMgmtFeeAmount`, `businessDate=receipt.receiptDate`, `remark='收款资质管理费 ' + receipt.no`）。
   - **`voidOwnerReceipt`**：
     - 在原有作废核销行、回退应收余额基础上，当原状态为 `POSTED (10)` 时，同事务调用 `projectCostService.reverseCost(DocumentBizTypeConstants.OWNER_RECEIPT, receipt.getId())`，精确反冲资质扣税与管理费两笔分录。

3. **资金总账对齐（`ErpFundLedgerServiceImpl`）**：
   - `buildLedgerLines` 与 `getFundLedgerSummary` 处理 `ErpFinOwnerReceiptDO` 时：
     - 取 **`netCashAmount`** 作为资金入账金额（不再读取 `amount`）；
     - 若 `netCashAmount <= 0`（全额抵扣无现金进卡），**不生成银行资金流水行**，保证银行卡余额与资金总账 100% 真实对平。

4. **项目毛利表实收口径对齐（`ErpProjectProfitReportMapper`）**：
   - 目前毛利表分别查询了 `selectAllocatedReceivedAmounts` + `selectUnallocatedReceivedAmounts`，若收款单存在 5 万非现金资质扣点而核销了 100 万应收，继续用核销额会导致实收错报成 100 万。
   - **修正为直接汇总现金实收净额**：因 `erp_fin_owner_receipt.project_id` 必非空且与所有核销行项目严格一致，毛利表 `receivedAmounts` 改为：
     `SUM(erp_fin_owner_receipt.net_cash_amount) WHERE deleted = 0 AND status = 10 AND settlement_type = 'CASH' AND project_id IN (...)` + `selectOtherEntryReceivedAmounts`（含退货现金退款、返工现金赔款）。
   - **账务验证闭环**（100 万应收、95 万到卡、3 万扣税、2 万管理费）：
     - 应收余额：`100 - 100 = 0`（不挂 5 万假欠款）
     - 银行余额：`+95`
     - 项目成本：`+3 (TAX) + 2 (EXPENSE) = +5`
     - 项目实收（毛利表现金流）：`+95`
     - 项目净毛利：`100(产值) - (其它成本 + 5)` = 实际落袋收益。

---

## 4. 新增「发票与税费」台账与项目汇总（`erp_fin_invoice`）

### 4.1 发票台账表结构（`erp_fin_invoice`，`V44`）

```sql
CREATE SEQUENCE IF NOT EXISTS erp_fin_invoice_seq START 1;
CREATE TABLE IF NOT EXISTS erp_fin_invoice (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,                      -- 内部编号 FP + yyyyMMdd + 6位
  project_id int8 NOT NULL,                     -- 所属项目（必填）
  contract_id int8 NULL,                        -- 关联合同（可选）
  direction varchar(24) NOT NULL,               -- QUAL_TO_OWNER / SELF_TO_QUAL / SUPPLIER_IN
  receiver_type varchar(24) NOT NULL,           -- OWNER / QUAL_COMPANY / SELF
  issuer_name varchar(128) NOT NULL DEFAULT '', -- 开票方名称
  receiver_name varchar(128) NOT NULL DEFAULT '',-- 受票方抬头名称
  invoice_type varchar(16) NOT NULL,            -- NORMAL 普票 / SPECIAL 专票
  invoice_no varchar(128) NOT NULL DEFAULT '',  -- 纸质/数电发票号
  invoice_date date NOT NULL,                   -- 开票日期
  period_ym varchar(7) NOT NULL,                -- 归属月份 YYYY-MM
  amount_tax_incl numeric(24,6) NOT NULL,       -- 含税金额 > 0
  tax_percent numeric(10,4) NOT NULL DEFAULT 0, -- 税率(%) 0~100
  amount_tax_excl numeric(24,6) NOT NULL,       -- 不含税金额 >= 0
  tax_amount numeric(24,6) NOT NULL DEFAULT 0,  -- 票面税额 >= 0
  self_tax_paid numeric(24,6) NOT NULL DEFAULT 0, -- 个体实缴税额（仅 SELF_TO_QUAL 可填，免税额内默认 0）
  include_in_cost bool NOT NULL DEFAULT false,  -- true 且 self_tax_paid > 0 时写入项目成本 TAX
  source_biz_type varchar(32) NULL,             -- PURCHASE_IN / MEASUREMENT / MACHINE_SETTLEMENT / OWNER_RECEIPT / NULL
  source_biz_id int8 NULL,                      -- 关联来源单据编号
  file_url varchar(512) NOT NULL DEFAULT '',    -- 发票扫描件/PDF URL（OSS）
  status int2 NOT NULL DEFAULT 20,              -- 20 已生效 / 40 已作废
  remark varchar(500) NOT NULL DEFAULT '',
  -- 标准审计列 creator / create_time / updater / update_time / deleted
);
```

- **核心约束与索引**：
  - `chk_erp_fin_invoice_direction`: `CHECK (direction IN ('QUAL_TO_OWNER', 'SELF_TO_QUAL', 'SUPPLIER_IN'))`
  - `chk_erp_fin_invoice_receiver`: `CHECK (receiver_type IN ('OWNER', 'QUAL_COMPANY', 'SELF'))`
  - `chk_erp_fin_invoice_type`: `CHECK (invoice_type IN ('NORMAL', 'SPECIAL'))`
  - `chk_erp_fin_invoice_status`: `CHECK (status IN (20, 40))`
  - `chk_erp_fin_invoice_amounts`: `CHECK (amount_tax_incl > 0 AND amount_tax_excl >= 0 AND tax_amount >= 0 AND amount_tax_incl = amount_tax_excl + tax_amount AND self_tax_paid >= 0 AND tax_percent >= 0 AND tax_percent <= 100)`
  - `chk_erp_fin_invoice_cost_rule`: `CHECK (NOT include_in_cost OR (direction = 'SELF_TO_QUAL' AND self_tax_paid > 0))`
  - `uk_erp_fin_invoice_no`: `UNIQUE (no) WHERE deleted = 0`
  - `uk_erp_fin_invoice_source_purchase_in`: `UNIQUE (source_biz_type, source_biz_id) WHERE deleted = 0 AND status = 20 AND source_biz_type = 'PURCHASE_IN'`（防止采购入库同步建重复发票）
  - `idx_erp_fin_invoice_proj`: `INDEX (project_id, direction, status, period_ym) WHERE deleted = 0`

### 4.2 三类发票的录入规范与自动同步

| 票据类型 (`direction`) | 受票抬头 (`receiverType`) | 核心联动与规则 |
|---|---|---|
| **`QUAL_TO_OWNER`（资质→甲方）** | 默认 `OWNER`（甲方） | 记资质公司按月计量给甲方开的销项票；可选关联计量单；不写成本账；用来算**「未给甲方开票额」**与**「资质对外已开票总额」** |
| **`SELF_TO_QUAL`（个体→资质）** | 默认 `QUAL_COMPANY`（资质公司） | 记我方个体户给资质公司开的票；**`selfTaxPaid`（个体实缴税）默认 `0`**（在季度免税额内填 0）；仅当超免税额实际缴税时填正数并可勾 **`includeInCost = true`**，保存生效时自动调用 `projectCostService.addCost` 记入 `TAX` 成本（`sourceType='FIN_INVOICE'`, `sourceId=invoice.id`, `sourceItemId=0L`）；作废时自动反冲 |
| **`SUPPLIER_IN`（供应商进项票）** | **默认 `QUAL_COMPANY`**（可选 `SELF` 我方个体） | ① **采购入库自动同步**：采购入库审核生效且 `invoice_status='RECEIVED'` 或调用 `registerPurchaseInInvoice` 登记为已收票时，自动 upsert 一条 `SUPPLIER_IN`（`receiverType='QUAL_COMPANY'`, `sourceBizType='PURCHASE_IN'`），反审核或改为未收票时同步作废；② **手工补录**：支持录入机械租赁商等其他供应商开来的进项票（允许修改 `receiverType`） |

> **保护规则**：由 `PURCHASE_IN` 自动同步生成的发票行，在「发票与税费」页禁止绕过采购入库直接修改金额或直接作废（允许修改 `receiverType` 抬头归属：资质公司 ↔ 我方个体），作废/改票号回到采购入库操作或保持单向一致。

### 4.3 Tab 2：项目开票与税费汇总（`GET /erp/fin-invoice/project-summary`，纯只读）
按项目一行展示 3 组核心管理数字（支持按项目、期间过滤）：

1. **对外开票（资质 → 甲方）**：
   - `approvedOutputAmount`：项目累计审定产值（取已审定月度计量汇总，与毛利表同源）
   - `qualToOwnerAmount`：`QUAL_TO_OWNER` 含税开票合计
   - `unbilledOwnerAmount`：**未给甲方开票额** `= approvedOutputAmount − qualToOwnerAmount`
   - `qualToOwnerTaxAmount`：对外销项税额合计
2. **对内补票与缺票提醒（防欠资质公司票）**：
   - `selfToQualAmount`：`SELF_TO_QUAL` 个体给资质开票合计
   - `supplierToQualAmount`：`SUPPLIER_IN` 且 **`receiver_type = 'QUAL_COMPANY'`** 的供应商进项票合计（**只有抬头开给资质公司的才用来抵资质缺票**）
   - `supplierToSelfAmount`：`SUPPLIER_IN` 且 `receiver_type = 'SELF'` 的供应商票（附列参考，不抵资质缺票）
   - `supplierSpecialTaxAmount`：专票进项税参考（`SUPPLIER_IN` 且 `invoice_type = 'SPECIAL'`）
   - **`qualInvoiceGapAmount`**：**尚缺资质公司票额** `= qualToOwnerAmount − selfToQualAmount − supplierToQualAmount`（`> 0` 标红橙高亮警示）
3. **项目税费与资质扣费汇总（与毛利表成本对平）**：
   - `selfTaxPaidAmount`：个体开票实缴税合计（`include_in_cost = true` 的 `self_tax_paid`）
   - `qualTaxDeductAmount`：收款单扣除的资质税差合计（已过账 `erp_fin_owner_receipt.qual_tax_deduct_amount`）
   - `qualMgmtFeeAmount`：收款单扣除的资质管理费合计（已过账 `erp_fin_owner_receipt.qual_mgmt_fee_amount`）
   - `otherTaxCostAmount`：付款单（`TAX`）及其他支出（`cost_type = 'TAX'`）合计
   - `totalTaxCostAmount`：项目税金成本合计（`= selfTaxPaidAmount + qualTaxDeductAmount + otherTaxCostAmount`，与项目毛利表 `TAX` 列完全对齐）

---

## 5. 数据库迁移规划（`V44` & `V45`）、API 契约与前端清单

### 5.1 `V44__erp_finance_invoice_and_qual_deduct.sql`

| 序号 | 对象 | 变更详情 | 约束 / 索引 / 幂等 |
|---|---|---|---|
| 1 | `erp_fin_owner_receipt` | 增列 `qual_tax_deduct_amount`、`qual_mgmt_fee_amount`、`net_cash_amount`（`numeric(24,6) NOT NULL DEFAULT 0`）；全表回填 `net_cash_amount = amount`（**不过滤 `deleted = 0`**） | `chk_erp_fin_owner_receipt_qual_deduct` |
| 2 | `erp_fin_invoice` | 新建序列 `erp_fin_invoice_seq` 与表 `erp_fin_invoice` | `pk_erp_fin_invoice`、`uk_erp_fin_invoice_no`、`uk_erp_fin_invoice_source_purchase_in`、`idx_erp_fin_invoice_proj`、`chk_erp_fin_invoice_*` |
| 3 | 字典 `765–767` / `3500–3508` | `765`: `erp_fin_invoice_direction`（`3500` `QUAL_TO_OWNER` 资质开给甲方、`3501` `SELF_TO_QUAL` 个体开给资质、`3502` `SUPPLIER_IN` 供应商进项票）；`766`: `erp_fin_invoice_receiver_type`（`3503` `OWNER` 甲方、`3504` `QUAL_COMPANY` 资质公司、`3505` `SELF` 我方个体）；`767`: `erp_fin_invoice_status`（`3506` `20` 已生效、`3507` `40` 已作废） | `ON CONFLICT (id) DO NOTHING`，结尾 DO 块核验并推进字典序列 |

### 5.2 `V45__erp_finance_menu_hub_reorg.sql`

| 操作类型 | 菜单 ID | 名称 | `parent_id` | `visible` / `sort` | 权限标识 / 组件 |
|---|---|---|---|---|---|
| 隐藏冗余页 | `31045, 31046, 31047, 31031` | 付款计划/甲方对账/应收账龄/项目人工成本 | 保持 | `visible = false` | 保留原记录与审计 |
| 隐藏原独立入口（组件被 Hub 复用） | `31042, 31043, 31044, 31502, 31022, 31503, 31504` | 应收/收款/质保金/应付/付款/成本台账/毛利 | 保持 | `visible = false` | **保留下属所有 `type=3` 按钮及授权** |
| 新建聚合页 | `31650` | **收款与应收** | `31020` | `visible = true, sort = 3` | `ErpConstructionFinanceReceivableHub`（`''` 或需子页任一查询权限） |
| 新建聚合页 | `31651` | **应付与付款** | `31020` | `visible = true, sort = 7` | `ErpConstructionFinancePayableHub` |
| 新建聚合页 | `31652` | **成本与毛利** | `31020` | `visible = true, sort = 9` | `ErpConstructionFinanceProfitHub` |
| 新建业务页 | `31653` | **发票与税费** | `31020` | `visible = true, sort = 4` | `ErpConstructionFinanceInvoiceTax` (`erp:fin-invoice:query`) |
| 新建按钮 | `31654–31658` | 发票查询/新增/修改/删除/作废 | `31653` | `type = 3` | `erp:fin-invoice:{query,create,update,delete,void}` |
| 排序重整 | `637, 680, 31650, 31653, 31015, 31021, 31651, 31023, 31652` | 往来供应商 → 账户 → 收款与应收 → 发票与税费 → 工资 → 报销 → 应付与付款 → 资金总账 → 成本与毛利 | `31020` | `sort = 1..9, visible = true` | 统一授权 `role 1` & `role 300`，推进序列并校验无悬空 |

### 5.3 后端与前端改造文件清单

| 层级 | 模块 / 路径 | 关键改动内容 |
|---|---|---|
| **后端常量与枚举** | `DocumentBizTypeConstants`、`ErpNoRedisDAO`、`ErrorCodeConstants` | 新增 `FIN_INVOICE = "FIN_INVOICE"`、编号前缀 `FIN_INVOICE_NO_PREFIX = "FP"`、错误码 `REIMBURSE_APPROVE_ATTACHMENT_REQUIRED` / `FIN_INVOICE_*` / `OWNER_RECEIPT_QUAL_DEDUCT_INVALID` |
| **后端报销** | `ErpFinReimburseServiceImpl`、`ReimburseSaveReqVO` | 创建/更新支持 `attachments`；`approveReimburse` 强校验附件数 `>= 1`；`deleteReimburseAttachment` 拦截非草稿单据 |
| **后端收款与资金/毛利** | `ErpFinOwnerReceiptServiceImpl`、`ErpFundLedgerServiceImpl`、`ErpProjectProfitReportMapper` | 支持 `netCashAmount` + `qualTaxDeductAmount` + `qualMgmtFeeAmount`；过账写 `TAX`/`EXPENSE` 成本，作废反冲；资金总账与毛利实收对齐 `net_cash_amount` |
| **后端发票与采购联动** | `controller/service/dal` 下 `ErpFinInvoice*`、`ErpPurchaseInServiceImpl` | 完整实现 `/erp/fin-invoice/{page,get,create,update,void,update-receiver-type,project-summary}`；采购入库审核/登记收票/反审核自动同步 `SUPPLIER_IN` |
| **前端报销** | `views/erp/construction/finance/reimburse/modules/{form,approve-form,attachment}.vue` | 表单内置 OSS 图片墙上传；审批弹窗直接渲染高清可放大图片组（无图禁审）；详情/已审锁定删除 |
| **前端收款** | `views/erp/construction/finance/owner-receipt/modules/{form,detail}.vue` | 输入「银行实收净额」+「资质扣税」+「资质管理费」，实时计算「冲抵应收毛总额」 |
| **前端发票与税费** | `views/erp/construction/finance/invoice-tax/`、`api/erp/construction/finance/invoice.ts` | 双 Tab 页（发票登记台账 + 项目开票与缺票/税费汇总），OSS 上传发票图、缺票红字预警 |
| **前端 3 个 Hub 页** | `views/erp/construction/finance/{receivable-hub,payable-hub,profit-hub}/index.vue` | 复用抽取各子页内容组件，支持同页切 Tab 联动带参（应付→付款、毛利→成本明细下钻），`defineOptions` 严格与 `V45` 一致 |

---

## 6. 账务不变量与验收测试用例

### 6.1 必须坚守的 6 条财务红线
1. **报销无图严禁审批，过审严禁删图**：`approveReimburse` 必检 `erp_fin_attachment >= 1`；状态非草稿后禁止物理/逻辑删除原凭证，保留 OSS 财务审计底稿。
2. **收款单净实收与毛核销双轨严密对齐**：`amount = net_cash_amount + qual_tax_deduct_amount + qual_mgmt_fee_amount`；应收核销取 `amount`，银行账户与资金流水及毛利表实收现金流只取 `net_cash_amount`（`<= 0` 不进银行流水），绝不因资质扣点多算进卡现金，也不在应收挂假欠款。
3. **资质扣点双边幂等过账与反冲**：收款过账对 `qual_tax_deduct_amount > 0`（`sourceItemId = 1` → `TAX`）和 `qual_mgmt_fee_amount > 0`（`sourceItemId = 2` → `EXPENSE`）分别写成本，作废时同事务 `reverseCost("OWNER_RECEIPT", receiptId)` 完整冲销。
4. **个体开票零税默认与不双计**：`SELF_TO_QUAL` 默认 `self_tax_paid = 0`（免税额内不记税成本）；仅明确勾 `include_in_cost = true` 且 `self_tax_paid > 0` 时写入一次 `TAX` 成本；严禁同一笔资质扣税同时在收款单和发票单重复记 `TAX` 成本。
5. **资质缺票仅认抬头为 `QUAL_COMPANY` 的供应商票**：`qual_invoice_gap = 资质对外开票(QUAL_TO_OWNER) − 个体给资质(SELF_TO_QUAL) − 抬头为资质公司的供应商进项票(SUPPLIER_IN & QUAL_COMPANY)`；抬头为 `SELF` 的供应商票不误算作帮资质公司抵掉的缺票。
6. **全表历史回填（含 `deleted = 1`）**：`V44` 对 `erp_fin_owner_receipt.net_cash_amount` 执行全表回填，避免存量软删除收款单触发 `chk_erp_fin_owner_receipt_qual_deduct` 中断迁移。

### 6.2 端到端验收测试用例（10 项）
1. **财务管理 9 页菜单重组与权限**：登录后「财务管理」展示 9 个平铺页（无 `付款计划/甲方对账/应收账龄/项目人工成本`）；打开 `收款与应收`/`应付与付款`/`成本与毛利` Tab 切换流畅且无双滚动条；`应付与付款` 勾选待付项点"去付款"可在页内自动带入付款 Tab；`成本与毛利` 点击成本数字可在页内下钻至项目成本明细。
2. **报销新建直接传图 & 无图拦截**：新建工人车船费/餐费报销，直接在表单传付款截图；另建一笔不传图的草稿点「审批」→ 弹窗直接提示无凭证并禁用确定，调后端 `/approve` 也被 `REIMBURSE_APPROVE_ATTACHMENT_REQUIRED` 拦截。
3. **审批弹窗看图过审 & 锁定删图**：打开有图报销审批弹窗，无需跳转即可清晰放大查看付款截图并过审；过审后列表成本台账记入 `EXPENSE`；尝试删除已审批报销单的截图 → 后端拒绝。
4. **收款单「资质扣完转净额」过账闭环**：100 万应收 → 新建收款录 `银行实收净额 = 95 万`、`资质扣税 = 3 万`、`资质管理费 = 2 万`（自动算冲抵应收 100 万）并全额核销 → 过账后：应收余额 = 0，账户管理与收支明细总账增加 **95 万**，成本台账增加 **3 万 `TAX` + 2 万 `EXPENSE`**，毛利报表实收 **95 万**、总成本多 **5 万**。
5. **收款单全额资质抵扣（`netCashAmount = 0`）**：录一笔 `实收净额 = 0`、`资质扣税 = 5 万` 的 CASH 收款（免填账户）过账 → 资金总账 0 流水，成本账 +5 万 `TAX`，作废后应收回退且成本精确反冲。
6. **采购入库登记收票自动同步发票台账**：采购入库审后点击「登记收票」（专票、含税 11,300、税额 1,300、发票号 `123456`）→ 打开「发票与税费」立即查见该 `SUPPLIER_IN`（默认抬头 `QUAL_COMPANY`）发票；入库反审核后该同步发票自动作废，无重复、无孤儿。
7. **个体免税额内开票（0 税）vs 超免税额缴税**：登记一笔 `SELF_TO_QUAL` 个体给资质开票 20 万（`selfTaxPaid = 0`）→ 资质缺票额减少 20 万，项目成本无新增；再登记一笔 `SELF_TO_QUAL` 10 万（`selfTaxPaid = 1000`, `includeInCost = true`）→ 成本台账自动新增 `TAX` 1,000 元，作废后精确反冲。
8. **项目开票与缺票汇总核算**：项目审定产值 100 万，资质对外开票 80 万（9% 专票），个体对资质开票 20 万，供应商开给资质专票 30 万、开给个体普票 5 万 → 汇总表精准显示：未给甲方开票 **20 万**、**尚缺资质公司票 `80 - 20 - 30 = 30 万`**（5 万个体抬头票不混入抵扣）。
9. **向后兼容旧版收款**：旧调用仅传 `amount = 10000` 不传净额/扣费字段时，`netCashAmount` 自动取 `10000`，`qualTax/Mgmt = 0`，全套旧逻辑与单元测试无回归。
10. **全局验证**：执行后端单测 `mvn test -pl yudao-module-erp` 与前端 `pnpm --filter @vben/web-antd typecheck` 全绿通过，Flyway `V44` / `V45` 在含历史软删除数据的 PostgreSQL 上迁移与幂等重跑无异常。
