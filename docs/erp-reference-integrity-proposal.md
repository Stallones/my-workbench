# ERP 档案引用完整性与快照边界改造方案

> 状态：已拍板。本方案作为 `V71` 迁移、前后端引用解析、删除拦截与回归测试的共同口径。
>
> 基线：`V1`–`V70`。在本地临时 PostgreSQL 16.15 库重放官方基础脚本和全部 ERP 迁移后，得到 103 张 `erp_*` 表的最终结构；ERP 表之间没有外键，`*_id` 列共 341 个。341 个 ID 不能一律补外键：其中混有实时关系、不可变来源身份、多态来源和纯审计线索。

## 1. 结论

问题的主因不是“缺一个统一补外键脚本”，而是同一个 `_id`、`_name` 列承担了不同语义：

1. **实时关系**：当前单据属于当前项目、工人、供应商、机械等。档案仍被引用时不应软删，新写入不能指向已软删档案。
2. **业务办理时的身份**：确认人、发放工资的工人、已确认台班的供应商。身份不随改名变化，但档案以后可以被停用或软删；落库文本用于档案物理缺失时兜底，显示名按第 3 节规则解析。
3. **业务事实快照**：手工发票抬头、计量时的清单名称/单价等。只有业务发生时点本身就是事实的字段才保持不可变；库存流水展示的物料编码/名称改为按来源 ID 解析最新档案。
4. **显示副本**：餐费明细的工人名、报销人当前姓名等只是为了让列表少一次关联而复制。它们会过期，应由身份实时解析；旧文本只作档案失联兜底。
5. **受引用阻断的派生关系**：机械台班的 `supplier_id` 来自机械当前供应商。机械一旦被台班或月结引用，就禁止修改供应商，避免已发生单据随机械归属漂移；确认记录仍保留办理时供应商身份。

建议采用以下边界，并把它作为后续代码与测试共用的规则：

| 类型 | 约束 | 读取 | 改名/软删行为 |
| :--- | :--- | :--- | :--- |
| `LIVE` 实时关系 | PostgreSQL 外键保证目标存在且 `deleted=0` | 按 ID 关联当前档案 | 被引用档案禁止软删；新单据禁止指向软删档案 |
| `WEAK` 历史身份 | 普通外键保证 ID 物理存在，不要求当前启用 | 读取必须包含软删档案 | 允许档案停用或软删；显示办理时快照或最后档案名 |
| `SNAPSHOT` 不可变事实 | 不建指向当前档案的外键 | 只读保存值，不按当前主数据重算 | 主数据改名、停用、软删都不影响 |
| `DERIVED` 派生值 | 不独立维护；由身份、日期或确认时点得出 | 查询时算出，或在确认时一次性冻结 | 父对象变化只能影响尚未冻结的数据 |
| `POLYMORPHIC` 多态引用 | 不能直接建单一外键；有固定枚举的应拆成有类型的字段/关系表 | 由封闭解析器解释 | 未知类型必须失败，不做名称猜测 |

一个字段可以组合两种语义。例如 `erp_payroll_item.worker_id` 是历史身份，`bank_name` 是发放时快照；它们不冲突。真正错误的是把“显示名称”当成身份，或把“身份 ID”当成不可变事实后又从当前档案刷新。

## 2. 为什么用数据库约束，而不是只补 Service 判断

普通外键只检查父行物理存在，不能阻止主数据 `UPDATE deleted=1`。以下做法能让 PostgreSQL 同时约束“存在”和“当前未删除”，并自然串行化并发写入与软删：

```sql
-- 父表已有唯一主键 id；再提供 (id, deleted) 作为引用目标
ALTER TABLE erp_worker
  ADD CONSTRAINT uk_erp_worker_id_deleted UNIQUE (id, deleted);

-- 生成的 active_ref 同时编码“当前有效”：软删行自动变为 NULL，不会阻止主子表同时软删
ALTER TABLE erp_meal_record_item
  ADD COLUMN active_ref smallint GENERATED ALWAYS AS
    (CASE WHEN deleted = 0 THEN 0 ELSE NULL END) STORED;

ALTER TABLE erp_meal_record_item
  ADD CONSTRAINT fk_meal_item_worker_live
  FOREIGN KEY (worker_id, active_ref)
  REFERENCES erp_worker (id, deleted)
  NOT VALID;
```

在临时库的实测结果是：

- 向 `deleted=1` 的档案插入引用：被外键拒绝。
- 软删仍被单据引用的档案：被外键拒绝。
- `parent_id IS NULL` 的可选引用：仍按 `MATCH SIMPLE` 正常允许。
- 迁移阶段使用 `NOT VALID`，不扫描旧数据即可先约束所有新写入；存量清理后再单独 `VALIDATE CONSTRAINT`。

该方案不需要触发器，不需要应用层自行证明并发安全。它只让 `deleted=0` 的有效单据阻止父档案软删，因此允许先软删草稿子表、再软删主表；这一最终选择见第 9 节。

`WEAK` 历史身份不用上述 `(id, deleted)` 复合键，而用普通 `REFERENCES system_users(id)`。这样确认人账号可以停用、软删，确认记录仍保留准确用户 ID；删除用户行本身仍受外键保护。读取该关系时必须显式包含软删行。

禁止使用恒定 `live_ref = 0`。对有效子行它会让“先软删子表、再软删父表”的草稿删除永远无法同时满足父子约束；`active_ref` 在子行软删后自动变为 `NULL`，复合外键按 `MATCH SIMPLE` 放行该行，而父行随后即可软删。`active_ref` 不进入 DO/VO，完全由 PostgreSQL 生成列维护。

## 3. 实时关系与不可变快照边界表

### 3.1 题述对象

| 表/字段 | 结论 | 落库与约束 | 读取规则 |
| :--- | :--- | :--- | :--- |
| `erp_meal_record_item.record_id` | `LIVE` | 复合外键指向餐费单 `(id, deleted)` | 正常主子关系 |
| `erp_meal_record_item.worker_id` | `LIVE` | 复合外键指向工人 `(id, deleted)` | 批量解析最新姓名与工号；只有档案物理缺失时才回退既有展示 |
| `erp_meal_record_item.worker_name` | 冗余显示副本 | 本批直接删除，不再持久化 | 详情按 `worker_id` 无条件解析最新姓名与工号 |
| `erp_meal_record_item.work_type_id` | `WEAK` 历史分类 | 普通外键指向 `erp_work_type(id)`，不阻止工种退出 | 读取工种最新档案名，物理缺失时保留可用的落库展示 |
| `erp_eng_change_order_worker.change_order_id` | `LIVE` | 主子复合外键 | 正常主子关系 |
| `erp_eng_change_order_worker.worker_id` | 可空 `LIVE` | 选了工人时用复合外键；未选工人可为空 | 有 ID 时展示当前档案名；无 ID 时使用自由文本 |
| `erp_eng_change_order_worker.worker_name` | “档案显示副本 + 自由文本”混合 | 选档案时必须写档案名作兜底；无 ID 时保存自由文本 | 有 ID 优先批量解析最新档案名，物理缺失才保留落库文本 |
| `erp_eng_change_order_worker.work_type_id` | 可空 `WEAK` 历史分类 | 新增列并仅在名称唯一或来自工人档案时确定性回填，普通外键指向 `erp_work_type(id)` | 有 ID 时批量覆盖最新工种名；无 ID 时保留 `work_type_name`，不猜测归属 |
| `erp_fin_invoice.project_id/contract_id` | `LIVE` | 复合外键 | 当前项目/合同关系 |
| `erp_fin_invoice.issuer_name` | 采购同步关系 + 手工快照 | 不补 party ID；`source_biz_type = 'PURCHASE_IN'` 时经采购入库单关联供应商 | 采购同步发票按 `source_biz_id -> supplier_id` 实时刷新供应商名；手工发票保持抬头快照 |
| `erp_fin_invoice.receiver_name` | `SNAPSHOT` | 发票法定抬头，不建指向主数据的外键 | 不因客户、班组改名而改写，也不为回填制造 party ID |
| `erp_fin_reimburse.project_id`、明细 `worker_id/team_id/machine_id` | `LIVE` | 普通字段改为有类型的复合外键 | 当前有效关系；被引用档案不可删 |
| `erp_fin_reimburse.applicant_type/applicant_id` | 冗余重复身份 | 先兜底回填 `claimant_*`，再直接删除两列与旧索引 | VO 保留同名字段作为兼容别名，后端只读写 `claimant_*` |
| `erp_fin_reimburse.claimant_type/claimant_id` | 唯一身份源 | 保留两列并建 `(claimant_type, claimant_id)` 索引；不拆三列，不新增猜测外键 | 工人/班组/员工均按类型和 ID 解析含软删档案；`OTHER` 或空 ID 才使用自由文本 |
| `erp_fin_reimburse.claimant_name` | 自由文本事实 + 关联行兜底 | 选系统档案时不再以它作为身份或搜索依据 | 有身份时返回最新档案名；无身份或物理缺失时回退原文 |
| 五张表的 `confirmed_by` | 历史兜底展示名 | 保留原字符串，新确认仍同步写昵称 | `confirm_user_id` 有匹配时显示最新昵称；仅 ID 为空或档案物理缺失时回退文本 |
| 五张表新增的 `confirm_user_id` | `WEAK` 历史身份 | 新增列、普通外键、索引；按昵称与确认时间“唯一证据”回填 | 新确认同时写 ID 与昵称；支持后续改昵称及软删用户历史查询 |
| `erp_stock_record.project_id/warehouse_id/product_id/boq_item_id/batch_id/batch_item_id` | `LIVE` | 有固定目标的字段建复合外键 | 当前关系 |
| `erp_stock_record.item_code/item_name/unit/batch_no/biz_no` | 流水展示 + 物料解析 | 落库值只作物理缺失兜底；不因展示刷新而回写流水 | 按 `(itemSource, itemId)` 批量解析计价项、采购目录、清单项的最新编码与名称 |
| `erp_stock_record.item_source/item_id/source_type/source_id/biz_type/biz_id/biz_item_id` | `POLYMORPHIC`/来源身份 | 不建一个虚假的通用外键；由封闭来源解析器解释 | 无法解释的类型直接报数据错误，不拿 `item_name` 猜目标 |
| `erp_machine.supplier_id` | 当前 `LIVE` 关系 | 复合外键；机械被台班或月结引用后禁止修改 | 不做供应商有效期区间；尝试改归属返回明确业务异常 |
| `erp_machine_shift.supplier_id` | 已确认台班的办理时身份 | 已确认行不可修改；由机械供应商在当前业务下提供稳定值 | 不从被引用后的机械重新刷新，供应商被单据引用时禁止删除 |
| `erp_machine_settlement.supplier_id` | 结算办理时身份 | 随结算冻结；被引用供应商不可删 | 不从机械或台班当前值刷新 |
| `erp_eng_change_order/daily_measure/rework/machine_shift/machine_settlement.confirmed_by` | 历史兜底展示名 | 五处共用 `ErpConfirmUserSupport` 同步写 `confirm_user_id` 与文本 | 响应返回 `confirmUserId`，`confirmedBy` 优先解析最新昵称，缺失时兜底原文本 |

餐费明细、变更签证明细、报销人和确认人应统一放在同一套显示解析器中；页面不应各自决定“显示旧名字还是当前名字”。

### 3.2 整个 ERP 中必须保留的快照

以下名称不按主数据刷新。它们记录业务发生时的材料、价格或外部相对方，是审计事实：

- 计量、变更、返工、采购、领退料、盘点和库存流水中的单价、税额及其业务事实快照；库存流水展示的物料编码与名称例外，按 `(itemSource, itemId)` 实时解析，物理缺失时才回退快照。
- 工资单中的开户行、银行账号、实名户名、税率口径。
- 手工发票的抬头、手工维护的发票相对方、餐费收款方、台班操作人、报销自由文本相对方、采购垫付人等外部文本；采购同步发票的 `issuerName` 按采购入库单供应商刷新。
- 已确认单据无法唯一关联用户时的确认人昵称；有关联 `confirm_user_id` 时展示最新昵称。
- 付款、对账、应收等来源单号快照。

这些字段没有“改名同步”任务。新增显示逻辑时，应明确显示“单据快照”；若产品要同时看档案现状，应另加 `currentXxxName`，不能覆盖快照字段。

## 4. 受影响血缘

### 4.1 七类核心主数据的删除引用面

以下七类主数据由 `ErpMasterDataReferenceMapper` 集中检查有效业务单据，Service 在删除前给出友好提示，数据库复合外键负责并发兜底。表内同时包含直接 ID 与多态 `(type, id)` 引用，不能只按列名批处理。

| 主数据 | 需拦截的有效业务引用 |
| :--- | :--- |
| 工人 | `erp_team_member`、`erp_team.leader_worker_id`、`erp_work_log_item`、`erp_meal_record_item`、`erp_payroll_item`、`erp_eng_change_order_worker`、`erp_eng_rework`、`erp_fin_reimburse_item`、`erp_fin_reimburse(claimant_type='WORKER')`、`erp_fin_loan(borrower_type='WORKER')`、`erp_fin_payment(payee_type='WORKER')` |
| 班组 | `erp_worker.default_team_id`、`erp_team_member`、`erp_work_log`、`erp_work_log_item`、`erp_payroll_item`、`erp_eng_rework`、`erp_fin_reimburse_item`、`erp_fin_reimburse(claimant_type='TEAM')`、`erp_fin_loan(borrower_type='TEAM')`、`erp_fin_payment(payee_type='TEAM')` |
| 工种 | `erp_worker`、`erp_team`、`erp_work_rate`、`erp_work_log_item`、`erp_meal_record_item`、`erp_payroll_item`、`erp_eng_change_order_worker` |
| 供应商 | `erp_purchase_catalog`、`erp_purchase_order`、`erp_purchase_in`、`erp_purchase_return`、`erp_stock_in`、`erp_machine`、`erp_machine_shift`、`erp_machine_settlement`、`erp_eng_rework`、`erp_finance_payment`、`erp_contract(party_type IN ('SUPPLIER','SUBCONTRACTOR'))`、`erp_fin_payment(payee_type IN ('SUPPLIER','SUBCONTRACTOR'))` |
| 客户 | `erp_project`、`erp_contract(party_type='CUSTOMER')`、`erp_fin_owner_receipt`、`erp_fin_receivable`、`erp_fin_reconciliation`、`erp_finance_receipt`、`erp_stock_in`、`erp_stock_out` |
| 账户 | `erp_fin_account_opening`、`erp_fin_account_transfer(from/to account_id)`、`erp_fin_other_entry`、`erp_fin_owner_receipt`、`erp_fin_payment`、`erp_finance_payment`、`erp_finance_receipt`、`erp_purchase_order`、`erp_purchase_in`、`erp_purchase_return` |
| 仓库 | `erp_project_warehouse`、`erp_stock`、`erp_stock_batch`、`erp_stock_in`、`erp_stock_out`、`erp_stock_aux_consume`、`erp_stock_record`、`erp_purchase_order`、`erp_purchase_in`、`erp_purchase_return`、`erp_eng_daily_measure`、`erp_engineering_consumption` |

项目、合同、机械等父表同样进入复合外键与唯一键范围；本表聚焦七类需要应用层明确删除错误码的核心主数据。`erp_agent_session`、`erp_ai_mcp_log` 等历史线索不归为 `LIVE`，不能因项目软删失效。

### 4.2 生产、快照与消费链

| 数据 | 写入端 | 当前/目标消费端 |
| :--- | :--- | :--- |
| 工人姓名 | 工人档案 | 餐费详情、变更签证明细、报销树/详情、工资、记工、MCP；按 ID 批量解析含软删档案的最新姓名 |
| 餐费工人 | `ErpMealRecordServiceImpl` 只保存 `worker_id` | 每日记录/餐费详情、应付来源、MCP；不再保存 `worker_name`，展示时解析最新姓名与工号 |
| 变更签证工人 | 选档案时保存 ID、名称和可空 `work_type_id`；未选档案时保存自由文本 | 编辑/只读页、汇总、MCP；有 ID 时覆盖最新工人名与工种名，无 ID 时保留文本 |
| 报销人 | 只以 `(claimant_type, claimant_id)` 为身份源，VO 兼容别名 | 报销树按类型与 ID 下钻，列表按当前/最后档案名反查 ID；`sameClaimant` 与应付兜底统一使用 claimant 字段 |
| 采购同步发票 | 引用采购入库单来源 | `PURCHASE_IN` 经供应商 ID 刷新 `issuerName`；手工发票保持抬头快照 |
| 库存流水 | `ErpStockLedgerService` 写入来源与落库展示值 | 库存总账、项目库存、对账按 `(itemSource,itemId)` 批量解析最新物料编码与名称，物理缺失才回退落库值 |
| 台班供应商 | 台班创建/编辑从机械复制；月结按供应商归集 | 机械被台班或月结引用时禁止修改 `supplierId`，正常更新不再手写昵称审计字段 |
| 确认人 | 五张表通过 `ErpConfirmUserSupport` 写 `confirm_user_id + confirmed_by` | 响应返回 `confirmUserId` 并以 ID 批量解析最新昵称，无法解析时才显示原文本 |

## 5. 最小实验及实测推荐

### 5.1 报销分页按最新档案姓名搜索

实验环境为 PostgreSQL 16.15，合成 30 万张报销、2 万工人、2 千班组、300 员工；工人、班组、员工 ID 故意重叠，条件必须同时比较类型和 ID。测试的是“总数查询 + 当前页查询”，因为最终分页不能只测恰好能提前停止的 LIMIT 查询。

方案 A 为单条 SQL，在报销主查询中按类型分别 `EXISTS` 档案姓名。方案 B 先分别查询三张档案表的匹配 ID，再由报销查询按 `(type, id)` 过滤；无匹配时直接返回空页。

| 搜索词/匹配量 | SQL `EXISTS` 总数 | SQL 当前页 | 应用反查档案 | 应用查报销总数 | 应用查当前页 |
| :--- | ---: | ---: | ---: | ---: | ---: |
| `张伟`：工人 500、员工 60 | 324.450 ms | 2.771 ms | 1.000 ms | 3.071 ms | 1.019 ms |
| `张`：工人 4000、员工 300 | 123.821 ms | 3.532 ms | 0.972 ms | 17.465 ms | 0.858 ms |

“应用反查档案”列记录最慢的工人档案扫描；班组、员工档案体积更小，在同一实验中不是主要项。应用路径还有 ORM、网络和多次往返成本，表中不含这些开销。

实测结论：

- 两种方案在类型隔离、当前姓名和软删档案读取规则上可以做到完全一致。
- 选择性搜索时，SQL 相关 `EXISTS` 的总数查询会按大量报销行反复探测档案；应用反查先得到少量 ID，报销侧可使用 `(claimant_type, claimant_id)` 索引，总数加当前页约 5 ms，明显优于 `EXISTS`。
- 宽泛搜索返回数千 ID 时优势缩小，且把大量 ID 放进应用查询会遇到 SQL 长度和绑定参数上限。不能宣称无限量 ID 串永远更好。

推荐采用自适应方案：

1. 先查三张档案表的 ID；查询必须包含软删档案，取最后名称，但不能包含已物理消失的行。
2. 无论档案反查是否命中，都保留 `claimant_id IS NULL` 的自由文本节点；它与按类型分组的档案 ID 条件通过组合 `OR` 查询，不能用有 ID 行的旧 `claimant_name` 混入。
3. 匹配 ID 数在安全阈值内，使用按类型分组的 ID 条件；阈值由配置和 PostgreSQL 实测确定，首版可取 2000，并按 SQL 字节数再限制一次。
4. 超过阈值时不要硬塞参数，改用数据库内两阶段查询（先物化匹配 ID，再与有类型索引的报销关系做半连接），或提示缩小关键词。
5. 本批搜索只匹配当前/最后档案名，不提供“按旧名搜到”的隐式能力，也不能用过期的 `claimant_name` 暗中混入。

前端树节点还必须从 `claimantType + claimantName` 改为 `claimantType + claimantId` 作为 key 和下钻条件。现页面把姓名映射回 ID 的写法遇到同名会把多人覆盖成一个，单改 SQL 无法修正这个问题。

### 5.2 五张表 `confirmed_by` 回填

这五张表是 `erp_eng_change_order`、`erp_eng_daily_measure`、`erp_eng_rework`、`erp_machine_shift`、`erp_machine_settlement`。已有 `erp_fin_reconciliation.confirmed_by` 是用户 ID，`erp_meal_record.confirm_user_id` 已是 ID，二者不在本次字符串回填范围。

确认动作当前只保存登录用户昵称，且使用 UpdateWrapper 更新，不能依赖 `updater` 找到确认人。安全规则只能是“证据唯一才回填”：

1. 对一条记录取 `btrim(confirmed_by)` 与 `confirm_time`；`confirm_user_id` 非空则跳过。
2. 在 `system_users` 中找昵称精确相等、且 `confirm_time IS NULL OR create_time <= confirm_time` 的用户，软删用户也参加；这表示有确认时间时账号当时已经存在，今天停用不影响身份。
3. 候选恰好 1 个才写入 ID。
4. 候选 0 个表示已改名、导入文本或账号已物理删除；候选多个表示重名。两者都保持 `confirm_user_id = NULL`，不取最早、最小 ID 或最近用户。
5. 保留原 `confirmed_by`。读链路按 `confirm_user_id` 批量查询 `system_users`（显式包含软删用户）并以最新昵称覆盖展示；仅 ID 为空或档案物理缺失时回退原文本。

临时库构造用例的实测结果：

| 场景 | 结果 |
| :--- | :--- |
| 两个同名用户都早于确认时间 | 不猜，保持空 |
| 旧昵称已改，现昵称不再相等 | 不猜，保持空 |
| 唯一确认时存在的同名用户后来已软删 | 回填该 ID |
| 同名用户是在确认时间之后才创建 | 不把后创建者算作候选，唯一旧的候选可安全回填 |

五处确认代码应改为调用 `ErpConfirmUserSupport` 写入 `{userId, nickname, time}`，取消时同时清空 `confirm_user_id`、`confirmed_by`、`confirm_time`。`confirmedBy` 保留兼容字段名但由 ID 解析最新昵称，新增可空 `confirmUserId`；旧前端无需改协议即可继续显示，新前端和 MCP 按 ID 追踪身份。

### 5.3 主数据已软删时的历史读取

PostgreSQL 的普通外键只保证物理行在，不能保证业务查询的 `deleted=0`。因此读链路必须显式区分：

- **写入校验**：只允许当前存在且未删除的档案。
- **历史展示**：批量查询包含软删档案；找不到物理行时才回退单据快照或显示“已删除 #id”。
- **列表搜索**：按当前/最后档案名解析到 ID，再按有类型的关系过滤。
- **历史行本身**：不因档案改名而回写，也不因只读查询失败而把 ID 清空。

不能给 MyBatis 全局关闭逻辑删除。应在对应 Mapper 提供 `selectByIdsIncludingDeleted` 一类明确入口，并在架构测试中禁止写入链路调用这些入口。档案被软删后的历史查询必须继续成功；这由数据库只读查询测试覆盖，而不是由“旧名字列还在”偶然保证。

## 6. 代码改造边界

不新增一套平行主数据源、URL 规则或同步清单。共享能力收敛为三个组件：

1. **只读档案解析**：`ErpArchiveLookupMapper` 提供明确命名为 `*IncludingDeleted` 的批量读取入口，覆盖用户、工人、班组、工种和供应商；仅用于查询、VO 组装和展示解析，禁止写入校验调用。
2. **统一确认人**：`ErpConfirmUserSupport` 提供当前用户确认戳、批量昵称解析和“ID 优先、文本兜底”的展示方法。五张确认表不得自行拼装昵称写入或绕过组件单独写 `confirmedBy`。
3. **统一删除引用检查**：`ErpMasterDataReferenceMapper` 集中维护七类核心主数据被哪些有效业务表引用，避免各 Service 注入大量 Mapper 或分别复制查询清单。

删除 Service 用统一 Mapper 做友好 4xx 前置检查，并在 `DataIntegrityViolationException` 时转换为对应的 `*_DELETE_HAS_REFERENCE`；数据库复合外键才是并发场景的最终仲裁，不能把裸 SQL 异常抛给前端。

各读写链路要做的最小改动：

- 餐费保存只写 `worker_id`，删除 `ErpMealRecordItemDO.workerName` 与落库字段；详情批量读取工人（含软删）后无条件覆盖最新姓名和工号。
- 变更签证明细增加可空 `workTypeId`。选档案时校验有效工人，以档案名称为准，并写入明确工种或工人默认工种；详情和列表对工人、工种 ID 批量解析最新名称，自由文本行不受影响。
- 报销只保留 `(claimant_type, claimant_id)` 为身份源，删除 DO 和表的 `applicant_*`；VO 保留兼容别名。`sameClaimant` 对双方有 ID 时只比较类型与 ID，只有双方无 ID 才比较自由文本；分页按当前/最后档案名反查 ID，不能拿有 ID 行的旧 `claimant_name` 兜底。
- `ReimbursePayableSource` 删除 applicant 回退；`DefaultCounterpartyResolver` 优先用 claimant 类型与 ID 解析最新档案名（含软删），只有 ID 为空或物理缺失才回退 `claimantName`。
- 采购同步发票在响应组装时经 `source_biz_id -> erp_purchase_in.supplier_id` 批量刷新供应商名到 `issuerName`；手工发票及其他发票抬头保持快照。
- 五张确认表新增 `confirm_user_id` 与响应字段 `confirmUserId`。确认通过统一组件同时写 ID、昵称、时间；反确认同时清空；响应批量解析最新昵称，ID 为空或物理缺失才显示原文本。
- 库存流水响应收集所有 `(itemSource, itemId)`，批量查询计价项、采购目录、清单项（含软删）并无条件覆盖最新编码与名称；只有档案物理缺失时才保留落库快照。
- `ErpMachineServiceImpl.updateMachine` 在机械已被台班或月结引用时禁止修改 `supplierId`，不做供应商有效期区间；同时删除手工把昵称写入 `updater` 及手写 `updateTime`，交由统一审计填充当前用户 ID。
- 七类主数据删除前分别检查工人、班组、工种、供应商、客户、账户、仓库的有效业务引用；数据库约束冲突同样映射为对应业务错误。

`API-1` 兼容方式统一为“旧展示字段保留，新增身份字段可选”：

```json
{
  "confirmedBy": "张三",
  "confirmUserId": 1024
}
```

旧记录无法安全回填时返回 `confirmUserId: null`，`confirmedBy` 仍是“张三”。不返回 0、猜出来的 ID，也不因 ID 为空把文本清空；有 ID 且档案可查时，`confirmedBy` 返回最新昵称。报销请求继续兼容 `applicantType/applicantId` 字段名，但落到 VO 兼容别名后必须与 `claimant_*` 一致，不再维护第二套身份源。页面和 MCP 新调用一律提交 ID，自由文本只用于明确的无身份场景。

MCP 的 `erp-resources.yml`、统一网关白名单和专用 `ReimburseTool`/`MachineAndEngineeringTool` 同步执行同一规则：写白名单以 ID 为身份，展示名只读；查询结果同时返回 ID 和按上述边界解析出的名称。Agent 提示词只说明“选档案用 ID，显示名不代表身份”，不得另存名称到身份字段。

## 7. `V71__erp_reference_integrity.sql`

本批只新增一个迁移文件，不改 `V1`–`V70`，也不再拆 `V72` Contract。迁移设置 `SET lock_timeout = '5s';`，DDL 与回填均按幂等方式编写；不改业务金额或状态，不为无证据文本猜测 ID。

### 7.1 结构、回填与约束

1. **报销身份收敛**：先用 `applicant_*` 兜底回填 `claimant_*`，把 `OTHER` 和 0 的 `claimant_id` 归一为 `NULL`；删除旧索引 `idx_erp_fin_reimburse_02`，创建 `(claimant_type, claimant_id) WHERE deleted = 0` 索引，再删除 `applicant_type/applicant_id` 两列。
2. **餐费冗余列**：删除 `erp_meal_record_item.worker_name`，读链路统一解析工人档案。
3. **变更签证工种**：增加 `erp_eng_change_order_worker.work_type_id`；仅在名称在工种档案（含软删）中精确唯一命中时回填，空名称且 `worker_id` 非空时回退工人默认工种，歧义保持 `NULL`；建普通 `WEAK` 外键。
4. **确认人身份**：五张确认表增加可空 `confirm_user_id`、普通 `WEAK` 外键与部分索引；按昵称精确相等、账号创建时间不晚于确认时间且候选唯一的规则回填，歧义、改名和物理缺失均保持 `NULL`。
5. **有效关系约束**：为 `erp_project`、`erp_contract`、`erp_customer`、`erp_supplier`、`erp_worker`、`erp_team`、`erp_work_type`、`erp_machine`、`erp_account`、`erp_warehouse`、`erp_meal_record`、`erp_eng_change_order` 增加 `UNIQUE (id, deleted)`。
6. **LIVE 子表**：为餐费明细、变更工人、报销明细、发票、机械、台班、月结及明细、记工明细、工资明细、班组成员、返工和库存流水增加 `active_ref smallint GENERATED ALWAYS AS (CASE WHEN deleted = 0 THEN 0 ELSE NULL END) STORED`，并为每一条高风险有效父引用建立 `(fk_id, active_ref) -> (id, deleted)` 外键。全部先使用 `NOT VALID`，不扫描拒绝历史孤儿。
7. **WEAK 与索引补全**：为 `erp_meal_record_item.work_type_id`、`erp_work_log_item.work_type_id`、`erp_payroll_item.work_type_id` 等历史身份建立普通外键；补齐工人、班组、机械、确认人等缺失子列索引。
8. **只读审计**：创建 `v_erp_reference_integrity_audit`，集中展示无法唯一回填的确认人和历史孤儿引用。该视图不承担修复，也不建立第二份主数据。

### 7.2 迁移与代码同批验收

- 前后端与 `V71` 在同一变更中切换：确认双写、报销 claimant 唯一源、实时名称解析和删除拦截不能分批留出不一致窗口。
- 唯一证据回填必须同时覆盖重名、确认后新建同名用户、已软删唯一用户和无法回填场景；空身份报销保持空，金额与行数不变。
- 草稿主子表按“先软删子表、再软删主表”验证必须成功；指向已软删父档案的新写入和软删仍被有效单据引用的父档案必须由复合外键拒绝。
- `V71` 定稿后把文件 SHA-256 追加到 `frozen-migrations.sha256`，`V1`–`V70` 的既有哈希不得变化。
- 若本地 `V1`–`V70` 重放暴露未预期脏数据或历史断言要求保留旧名称，暂停并按 re-plan 条件交回评审，不在迁移里静默跳过。

## 8. 防复发守卫与验收

### 8.1 `RepositoryInvariantsTest`

新增的检查都应有纯方法接受“虚构错误样本”的负向自测，不能只在当前源码恰好正确时通过：

1. **确认人原子写入**：五张表只能调用 `ErpConfirmUserSupport`；发现手写昵称审计字段或绕过组件只写 `confirmedBy` 的调用即失败。负向源码样本分别覆盖旧 `ErpMachineServiceImpl.setUpdater(getLoginUserNickname())` 和裸 `setConfirmedBy`。
2. **实时名称不得被旧值守卫挡住**：餐费服务、变更签证服务和库存流水控制器不得以 `isBlank(...Name)` 之类的条件阻止档案名覆盖。负向样本必须命中旧餐费写法。
3. **软删读取边界**：任何 Service 的写或校验链路不得调用 `*IncludingDeleted*`；这些入口只允许查询、VO 组装和解析器使用。负向样本覆盖写入口误用。
4. **搜索不依赖显示快照**：`ErpFinReimburseMapper` 不得让有身份行通过旧 `claimant_name` 命中分页搜索；同一 ID 跨工人/班组/员工必须带类型。负向样本让同名同 ID 落错类型时必须报错。
5. **迁移不可变**：检查 `V1`–`V70` 哈希保持不变，且 `V71` 定稿后进入 frozen hash 清单。

### 8.2 `ErpP0PostgresIntegrationTest`

在这个测试中直接运行真实 PostgreSQL，不以跳过测试作为通过。至少增加：

1. 分别准备指向已软删档案的插入、软删仍被引用档案、物理删除仍被引用档案，三者都拒绝；可选空引用成功。
2. 并发一个会话插入引用、一个会话软删档案：结果只能是一方成功，禁止两个都提交。复合外键自然给出这个结果。
3. 五张确认表覆盖唯一重名、同步同名、已改名、已软删、确认后新建同名、唯一能回填、不能回填；断言 ID 和原文本同时满足第 5.2 节。
4. 重命名工人后，报销分页按新姓名能找到、按旧姓名不再默认命中、类型相同的另一个班组 ID 不会被误命中；软删工人的历史报销仍能返回最后档案名，自由文本不丢。
5. 草稿主子表先软删子表、再软删主表成功，证明 `active_ref` 没有制造删除死锁；再验证有效子表引用会阻止父表软删。
6. 工人在餐费明细和变更签证明细改名后返回最新姓名与工号；工种改名后返回最新工种名；无 ID 的自由文本保持不变。
7. 采购同步发票在供应商改名后刷新 `issuerName`，手工发票保持保存值；库存物料改名后流水返回最新编码与名称。
8. 七类主数据各取至少一个有效业务引用验证删除拦截；机械已有台班或月结时修改供应商失败，正常更新不把昵称写入 `updater`。
9. 迁移测试从带历史脏数据、重名确认人、空身份报销的 `V70` 样本执行到 `V71`，断言行数不变、无金额/状态变化、未决项可见、草稿软删可行且新写约束已生效。

搜索方案再增加一条计划守卫即可，不要用固定毫秒当 CI 门槛：对实际“先取 ID、再查报销”的两步 SQL 在足够样本上检查使用了预先设计的类型/ID 索引，并在大结果集上走有上限/物化半连接分支。毫秒数随机器变化，适合写进评审实验记录，不适合做易碎的单元测试。

## 9. 已拍板的选择

以下口径已锁定，实施时不得自行改回旧方案：

1. **显示名口径**：餐费工人、变更签证工人与工种、报销 claimant、确认用户、采购同步发票供应商和库存流水物料均按 ID/来源解析当前或最后档案名；只有档案物理缺失、无 ID 或明确自由文本时才回退落库文本。手工发票抬头、餐费收款方、台班操作人、报销 `OTHER` 等仍是事实快照。
2. **机械供应商**：不建立供应商有效期区间。机械一旦被台班或月结引用，禁止修改 `supplierId`；正常更新同时修复原始昵称写入 `updater` 的缺陷，改由审计处理器写当前用户 ID。
3. **主数据软删**：有效业务单据（`deleted=0`）引用时禁止软删；允许先软删子表再软删父表。数据库使用 `active_ref` 条件生成列与复合外键表达这一规则，不使用恒定 `live_ref=0`。
4. **确认用户生命周期**：允许员工账号软删。确认关系使用普通 `WEAK` 外键定位 `system_users(id)`，历史读取显式包含 `deleted=1` 并显示最新昵称。
5. **按姓名搜索**：默认只匹配当前/最后档案名，不混用旧 `claimant_name` 快照；无 ID 的自由文本节点保留独立条件。`sameClaimant` 和 `DefaultCounterpartyResolver` 都必须以 `(claimant_type, claimant_id)` 为主。
6. **无法唯一回填的确认人**：保持 `confirm_user_id = NULL`，永久保留原 `confirmed_by` 文本，不按最小 ID、最早用户、当前同名用户或改名后文本猜测。
7. **冗余身份列清理**：直接删除 `erp_fin_reimburse.applicant_type/applicant_id` 和 `erp_meal_record_item.worker_name`，通过 VO 兼容别名和解析逻辑保持 API 语义；`claimant_name`、变更签证自由文本与五张确认表的 `confirmed_by` 兜底列保留。

`V71` 按上述已拍板口径一次落地，并以后续测试验证，不再保留与此冲突的 Expand/Contract 草稿分支。
