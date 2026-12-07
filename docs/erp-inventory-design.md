# 本地乙方施工物资与工程量库存设计（BOQ 单维，v2.1）

- 日期：2026-11-19
- 状态：设计稿 v2.1 已确认（2026-11-20，进入实现）
- 关联：`D-024`（ERP 单域）、`D-025`（财务/材料成本口径）、`D-026`（本设计）
- 关键变更：**产品、销售整体退出**；`erp_boq_item` 成为采购/甲供/库存/消耗的唯一 item 维度；**取消领料、退料、项目盘点**；工程量确认时在工程量行手工填材料消耗，库存按批次 FIFO 扣减；只保留 **采购退货** 与 **甲供退回** 两类退库。

v2.1 修订（来自代码级评审）：

1. 库存写入口收敛为单一 `ErpStockLedgerService.post/reverse`，批次、流水、`erp_stock` 投影同事务，禁止各单据直接写聚合。
2. 所有可反审核来源单据增加 `posting_version`，流水幂等键含版本；反冲按原流水精确回补。
3. 明确批次状态语义：`remain_count=0` 不等于批次作废；只有反审核且无任何消耗/退货引用时才可置 40。
4. 明确部分审定与消耗的关系：消耗是实际用量绝对数，不按审定量比例缩放；审定前可调消耗行，审定量为 0 的行不得有消耗。
5. 采购入库/甲供入库以“一车一验收单一批次”为粒度，批次头带 `warehouse_id/arrival_date/truck_no`，同单同项目/合同/仓库，同 BOQ 项只允许一行。
6. 成本补齐：采购头级优惠/其他费用按行含税毛额分摊，尾差落最大行；批次成本固化，退货按原批次成本。
7. 旧产品/销售/库存接口必须代码级下线（4xx/404），不能只隐藏菜单；客户主数据先迁包再删销售。
8. 项目级消耗来源开关 `consumption_source` 进入 V26，防止未来进度与计量双扣。
9. 批次/聚合对账 V28 改为 P1 必交付；增加 DB CHECK 和每日差异告警。
10. 迁移保留旧 `uk_erp_stock_01` 直到旧产品写入路径彻底删除；V26 只新增 BOQ 部分唯一索引。

## 1. 结论

1. **不是传统仓库管理**：项目现场只有“入库 → 工程量消耗 → 退库”三段，没有领料单、退料单、项目盘点单，也没有产品 SKU。
2. **BOQ 清单项是唯一 item 维度**：`erp_boq_item` 增加 `item_type`（WORK 工作项 / MATERIAL 材料项）；采购、甲供入库、库存余额、批次、消耗全部引用 `boq_item_id`，不再引用 `product_id`。
3. **工程量确认即消耗**：月度计量审定（现有唯一已实现的工程量确认点）时，按计量行下手工填写的材料消耗行，扣减项目现场仓库存；作废时按原分配精确回补。未来进度管理确认工程量时复用同一消耗/库存服务。
4. **库存是工程量账的物资侧投影**：项目库存 = 期初 + 入库 − 工程量消耗 − 退库；批次 `remain_count` 是数量权威，`erp_stock` 是同事务维护、可重建的聚合投影，`erp_stock_record` 是不可变流水。
5. **A/B 分账**：甲供 A 只记数量、成本恒 0；乙自购 B 走采购入库、含税计价；同一现场仓同 BOQ 材料项可有 A/B 两行。
6. **产品/销售退出**：产品主数据、销售订单/出库/退货及对应菜单/页面/接口下线；客户主数据保留（业主合同/收款仍用）。采购、库存改为 BOQ 维度；旧产品/销售表先归档，不直接物理删除。
7. **迁移从 V26 起**：V24 财务菜单、V25 账户总账已存在并已应用，不得修改 V1–V25。
8. **单一写入口**：所有库存变动（采购入/退、甲供入/退、消耗、反冲、期初）都经 `ErpStockLedgerService.post/reverse`；任何 Controller/Service 不得直接改批次或 `erp_stock`。
9. **幂等可重放**：来源单据、批次分配、库存流水都有稳定键；重复点击、并发审定、反审核再审核不会重复扣减。
10. **旧入口硬下线**：产品、销售、其它出入库、调拨、盘点、销售出库/退货的写接口在代码层移除或返回 4xx，且回收角色权限。

## 2. 现状与约束

- 现有工程量模型只有 `erp_fin_measurement` + `_item`（月度计量，状态 0 草稿/10 已申报/20 已审定/40 已作废）；**没有 progress_record**。`ErpMeasurementServiceImpl.approveMeasurement` 是唯一把审定工程量写入 `erp_boq_item.measured_quantity/amount` 的事务点，`voidMeasurement` 是唯一反冲点。
- `erp_boq_item` 当前字段：project_id、contract_id（必填）、parent_id、item_code、item_name、wbs_code、unit（自由文本，可空）、quantity、unit_price、amount、measured_quantity/amount、status。没有 item_type、物料标记、单位主数据或换算；仅启用叶子项可计量。
- BOQ 创建强制合同为生效的 OWNER/SUPPLEMENT、party_type=CUSTOMER；项目现场采购的辅材、无业主合同项目无法建物料项。必须扩展 `item_type` 并允许 MATERIAL 项合同可选/项目级。
- 现有库存/采购全部是 `product_id` 维度：`erp_stock`、`erp_stock_record`、`erp_purchase_order_items`、`erp_purchase_in_items`、`erp_purchase_return_items`；销售表仍在。`ErpStockRecordCreateReqBO.productId` 必填，采购入库/退货、销售、其它出入库、调拨、盘点共用。
- 采购入库/退货的 `warehouse_id` 在**行**上，表头没有仓库、到场日、车号；一张单可跨仓。批次头要求单仓库，因此 V26 必须把 `warehouse_id` 提到表头并强制全行同仓，或拆单。
- 采购订单/入库/退货行的 `order_id/order_no/order_item_id` 当前为 NOT NULL；用户确认 P1 不允许无订单直采，V26 保持 NOT NULL，现场采购必须先建采购订单。
- `erp_stock` 旧唯一键 `uk_erp_stock_01(product_id, warehouse_id)`；`ErpStockServiceImpl.updateStockCountIncrement` 是先 select 再 insert，首次并发入库/消耗会撞唯一键或丢更新。
- `erp_customer` 位于 sale 包，被业主合同/收款/财务/库存出库及 `ErpMasterDataAdapter` 使用；退销售模块时必须先迁客户主数据，再删 sale 包。
- 现有核心库存页：产品库存、库存记录、其它入库、其它出库、调拨、盘点；产品/销售/旧库存子树共约 86 个菜单（含按钮），role 1/300 均有授权。本次全部退役并回收授权。
- 现有 390 个单测基本是 Mockito，无法验证部分唯一索引、行锁、FIFO、死锁与迁移幂等；P1 必须补 PostgreSQL 集成测试（Testcontainers 或专用 schema）。
- 迁移基线：V24、V25 已存在且已应用；库存/产品/销售重构从 **V26** 起。当前演示库 `erp_boq_item`、`erp_fin_measurement`、`erp_project_warehouse`、`erp_stock`、`erp_purchase_in` 均为 0 行，历史数据包袱小；生产化前仍要备份。

## 3. 设计原则

1. **工程量是主账，物资是侧账**：没有独立领料/退料；材料消耗由工程量确认驱动。
2. **BOQ item 单维**：不再有产品/物料两套主数据；材料项与工作项都用 BOQ item 表达。
3. **A/B 分账**：A 不计价、不进入乙方存货价值；B 计价、可退货、按批次 FIFO 估值。
4. **批次权威**：项目仓 `remain_count` 为数量真相；`erp_stock.count` 是投影；跨批次消耗逐批写流水。
5. **只退不领**：只保留采购退货（B→供应商）和甲供退回（A→甲方）；不做出库领料、班组退料、项目盘点。
6. **单一写入、不可变流水**：库存只能经统一 ledger 服务变动；流水只增不改，反冲写反向流水。
7. **旧行为隔离**：旧产品/销售/库存页面与接口代码级下线；旧数据归档，不参与新账。

## 4. BOQ item：唯一物料/工程量维度

### 4.1 扩展 `erp_boq_item`

新增字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| item_type | varchar(16) NOT NULL DEFAULT 'WORK' | WORK 工作项 / MATERIAL 材料项 |
| stock_unit | varchar(32) NULL | 材料项库存单位；P1 必须等于 `unit`，不允许跨单位换算 |

约束与规则：

- **WORK**：合同必填，保持现有树形/叶子/可计量规则；只能用于计量行，不能采购/入库/消耗。
- **MATERIAL**：`contract_id` 可为 0（项目级材料项），`parent_id=0`，不参与工作项树；`item_code` 在 `(project_id, contract_id=0)` 内唯一；必须有 `unit`/`stock_unit`；只能用于采购/甲供/库存/消耗，不能计量。MATERIAL 的 `quantity/unit_price` 可置 0，采购价以采购行为准。
- `item_code` 唯一索引：把现有 `uk_erp_boq_item_code(contract_id,item_code)` 替换为 `(project_id,contract_id,item_code) WHERE deleted=0`。WORK 仍等价于合同内唯一；MATERIAL `contract_id=0` 时等价于项目内唯一。
- **单位由服务端派生**：采购、入库、退货、消耗行的 `unit` 一律取 `MATERIAL.stock_unit`，忽略客户端传值；前端只读展示。MATERIAL 创建时 `unit`/`stock_unit` 必填，且 P1 强制 `stock_unit=unit`。
- **引用后不可变**：MATERIAL 一旦被采购订单/入库/退货、批次、库存、消耗引用，禁止删除/停用/改 `project_id/contract_id/item_code/unit/stock_unit/item_type`；WORK 已计量后同样锁 `item_code/unit/unit_price/quantity`（补现有 `validateMeasuredUpdate` 未锁 unit 的漏洞）。
- **删除/停用校验**：`ErpBoqItemServiceImpl.deleteBoqItem` 需查计量、采购行、入库行、退货行、批次明细、`erp_stock`、消耗行全部活跃引用；不能只查计量引用。
- `ErpBoqItemServiceImpl.validateBoqItemMeasurable` 只允许 WORK；新增 `validateStockItem` 只允许 MATERIAL 且启用。
- 物料项不挂在工作项下，避免父项失去叶子资格；材料与工作的关系由消耗行表达。
- 若同一清单项既要计量又要入库，P1 建两条 BOQ（WORK + MATERIAL，编码可加后缀）；不引入 `BOTH`。
- **采购合同匹配**：采购头 `contract_id` 必须等于 MATERIAL 的 `contract_id`，或 MATERIAL 为项目级 `contract_id=0`；不允许跨合同。
- **维护入口**：BOQ 页 31002 支持 MATERIAL 建档/编辑（item_type、contract_id=0、unit/stock_unit、数量/单价默认 0）；采购/消耗选择器使用 BOQ 专用 `simple-list`，按项目/合同、item_type、启用过滤，不依赖 `erp:boq:query` 全量权限。

### 4.2 为什么不建第二套物料表

用户已确认“产品被工程量代替”。再建 `erp_material` 会重新引入产品主数据与双维度；因此 MATERIAL 行直接落在 BOQ 表，用 `item_type` 区分。代价是 BOQ 表承担两种语义，需严格用类型校验隔离。

## 5. 库存模型（BOQ 维度）

### 5.1 `erp_stock`（聚合投影）

- 新维度：`boq_item_id int8 NULL`、`project_id`、`warehouse_id`、`owner_type`（A/B）、`count`。
- 唯一 `uk_erp_stock_boq(boq_item_id, warehouse_id, owner_type) WHERE deleted=0 AND boq_item_id IS NOT NULL`；旧 `uk_erp_stock_01(product_id,warehouse_id)` 在 V26 保留，待旧产品写入路径删除后再由 V29 清理。
- 旧 `product_id` 列保留为 nullable/归档；旧产品库存不进入新账。
- 约束：`boq_item_id IS NULL OR owner_type IN ('A','B')`；`count >= 0`（BOQ 行）。
- 项目仓数量以批次明细 `remain_count` 为准；`erp_stock.count` 同事务维护，可按批次重建。
- **首建并发**：统一先 `INSERT ... ON CONFLICT DO NOTHING`，再 `SELECT ... FOR UPDATE` 聚合行；禁止先 select 再 insert。
- 所有写入都经 `ErpStockLedgerService`（见 5.5），禁止直接调用旧 `updateStockCountIncrement` 写 BOQ 行。

### 5.2 `erp_stock_batch` / `erp_stock_batch_item`

沿用 v1 的批次设计，但维度改为 BOQ：

- 批次头：`batch_no`（全局按日 `yyyyMMdd-A01/B01`、`OPEN-yyyyMMdd-01`）、`project_id`、`warehouse_id`、`owner_type`、`source_type`（PURCHASE_IN/OWNER_SUPPLIED/OPENING）、`source_id`、`source_no`、`arrival_date`、`truck_no`、`status`（20 有效/40 作废）、`total_amount_tax_incl`、`cost_basis`、`remark`。
- 批次明细：`batch_id`、`boq_item_id`、`item_code/item_name` 快照、`unit`、`source_item_id`、`in_count`、`remain_count`、`unit_price`、`tax_percent`、`unit_cost_tax_incl`、`amount_tax_incl`。
- 唯一：`batch_no`；`(source_type,source_id) WHERE deleted=0 AND status=20`；`(batch_id,boq_item_id) WHERE deleted=0`；`(batch_id,source_item_id) WHERE deleted=0`。一张来源单据只建一个批次头；同单同 BOQ 项只允许一行，保存时拒绝重复。
- **批次状态语义**：`remain_count=0` 只是用完，批次仍为 20；只有来源单据反审核/整批退回且无任何消耗、退货、退回引用时，才把 `remain_count` 清零并置 40。禁止把“用完”当“作废”。
- 约束：`remain_count BETWEEN 0 AND in_count`、`status IN (20,40)`、`owner_type IN ('A','B')`。
- 不再有 `PD` 盘点批次；期初可选 `OPEN`（P2）。
- 批次号全局按日生成，使用 Redis/数据库序列原子分配；不得用“查最大号+1”，也不得在 PG 事务内捕获唯一冲突后重试（事务已 abort）。
- 批次头不带 `total_count`（跨单位相加无意义）；数量以明细 `in_count/remain_count` 为准，报表按行汇总。

### 5.3 `erp_stock_record`（不可变流水）

- 新维度：`boq_item_id`、`project_id`、`owner_type`、`batch_id`、`batch_item_id`、`batch_no`、`source_type`、`biz_id`、`biz_item_id`、`biz_time`、`posting_version`、`unit`、`unit_cost_tax_incl`、`amount_tax_incl`。
- 幂等唯一：`(biz_type,biz_id,biz_item_id,batch_item_id,posting_version) WHERE deleted=0 AND batch_item_id>0`。
- `posting_version int4 NOT NULL DEFAULT 0`；采购入库/退货、甲供入库/退回、计量消耗的**来源单据头**都增加 `posting_version`，每次重新过账 +1，流水键随之变化。反冲流水使用原 `biz_type+1`、相同 `biz_id/biz_item_id/batch_item_id` 和原 `posting_version`。
- 语义固定：
  - 采购入库 70 / 反审核 71：`biz_id=采购入库单 id`、`biz_item_id=入库行 id`。
  - 采购退货 80 / 反审核 81：`biz_id=采购退货单 id`、`biz_item_id=退货行 id`。
  - 甲供入库 90 / 反审核 91：`biz_id=甲供入库单 id`、`biz_item_id=入库行 id`。
  - 工程量消耗 100 / 作废 101：`biz_id=计量单 id`、`biz_item_id=消耗行 id`、`biz_no=计量单号`。
  - 未来进度消耗 102 / 作废 103：`biz_id=进度单 id`、`biz_item_id=消耗行 id`。
  - 甲供退回 110 / 反审核 111：`biz_id=甲供退回单 id`、`biz_item_id=退回行 id`。
  - 期初 120 / 121（P2）：`biz_id=期初单 id`、`biz_item_id=期初行 id`。
- `biz_time`：采购/甲供入库取 `arrival_date`，消耗取 `measure_date`（或期间末日），退货/退回取单据日期；不得晚于当前账期。
- 旧贸易流水 `batch_item_id=0` 不纳入新唯一键；旧 `product_id` 保留归档。
- 该表同时充当 FIFO 分配明细，不另建“出库行批次表”；反冲按原 `batch_item_id` 精确回补。

### 5.4 不再使用的库存单据

- **领料出库**：取消；无 `PROJECT_ISSUE`。
- **退料入库**：取消；无 `PROJECT_RETURN`。
- **项目盘点**：取消；无 `PROJECT` check、无 `PD` 批次、无盘盈/盘亏。
- **库存调拨**：项目仓禁用；P1 不做项目间转移。
- **其它入库/出库**：旧页面/菜单/接口退役；`erp_stock_in`/`erp_stock_out` 表复用为甲供入库/甲供退回，旧业务行保留归档。A 入库、A 退回分别走两张表的新 scene。
- **销售出库/退货**：随销售模块退出，不再产生 50/51/60/61 流水。

### 5.5 单一库存写入口 `ErpStockLedgerService`

新增 `ErpStockLedgerService.post(PostCmd)` / `reverse(ReverseCmd)`，所有库存变动只调它：

- `PostCmd`：来源类型/来源单 id/单号、`posting_version`、项目、仓库、货主、业务时间、明细行（`boq_item_id`、数量、单位、成本/金额、`source_item_id`）。
- `ReverseCmd`：原来源类型/来源单 id、`posting_version`、要反冲的 `biz_type/biz_id/biz_item_id`；按原 `stock_record` 的 `batch_item_id` 与数量精确回补。
- **锁序（全局固定）**：单据头 → 单据行 → BOQ 行（id 升序）→ `erp_stock` 聚合行（按 `boq_item_id,warehouse_id,owner_type` 升序）→ 批次头（`arrival_date,batch.id` 升序）→ 批次明细（`batch_item.id` 升序）。
- **FIFO 加锁**：先一次性收集所有候选批次明细，全局按 `(arrival_date,batch.id,batch_item.id)` 排序后统一 `FOR UPDATE`，再按物料分配；不得按物料分组分别加锁，避免交叉死锁。
- 写批次 `remain_count`（`UPDATE ... WHERE remain_count>=?` 校验影响行数）→ 写 `erp_stock_record` → 更新 `erp_stock.count`（`count=count±? WHERE count>=?`）→ 返回分配结果。
- `ErpStockBatchService` 只作为内部批次子账，不独立更新 `erp_stock`；旧的 `ErpStockRecordService.createStockRecord` 不得再写 BOQ 行。
- 死锁/序列化失败：有限重试（例如 2 次，退避），并设置 `lock_timeout`；重试必须重新生成同一幂等键，不能重复扣减。

## 6. 工程量确认 → 库存消耗

### 6.1 消耗子表（通用表）

新增 `erp_engineering_consumption`：

| 字段 | 说明 |
|---|---|
| id | 主键 |
| source_type | MEASUREMENT（当前）/ PROGRESS（未来） |
| source_id | 计量单 id / 进度单 id |
| source_item_id | 计量行 id / 进度行 id |
| project_id | 项目 |
| boq_item_id | 被消耗的 **MATERIAL** 项 |
| item_code / item_name | MATERIAL 快照 |
| owner_type | A 甲供 / B 乙自购 |
| warehouse_id | 项目现场仓 |
| quantity | 消耗数量（MATERIAL 单位，绝对量） |
| unit | 单位快照（服务端取 `stock_unit`） |
| status | 0 草稿 / 20 已过账 / 40 已反冲 |
| posting_version | 过账版本 |
| remark | 备注 |

- 唯一活跃 `(source_type, source_id, source_item_id, boq_item_id, owner_type, warehouse_id) WHERE deleted=0 AND status<>40`，防重复消耗。
- 一条计量行可有多条材料消耗行；消耗行与计量行是子关系，不改变计量行 `(measurement_id,boq_item_id)` 唯一。
- 消耗行引用 MATERIAL 项，不能引用 WORK 项；**允许与计量行的 WORK 项不同**（例如混凝土浇筑行消耗水泥/砂/石多个 MATERIAL 行），项目一致、单位各自按 MATERIAL 项。
- 同一 MATERIAL 项同时有 A/B 库存时，必须分两行（owner_type=A/B）；FIFO 分别在各自货主内分配，不混价。
- **消耗是实际用量绝对数**，不是按审定量比例计算；审定前可修改/删除消耗行（仅 0/10 状态）。
- 未来进度模块写同样表，`source_type=PROGRESS`，库存侧无需再改。

### 6.2 计量单流程

1. **草稿/已申报维护**：计量行（WORK 项）下维护材料消耗行；选择 MATERIAL 项、货主 A/B、数量；带出单位/现场仓；可提示可用批次与结存。新增 `PUT /erp/measurement/update-consumptions`，仅允许 status 0/10，先锁计量头并复核状态，只改消耗子行，不动 WORK 计量数量/金额，写单据事件。用于申报后、审定前调整材料用量，避免只能作废重开。
2. **申报**：保存/校验消耗行；数量 > 0；MATERIAL 项启用且属于本项目；单位与 `stock_unit` 一致；项目必须已绑定唯一现场仓（`erp_project_warehouse`），否则不能消耗。申报不预占、不扣减库存。
3. **审定（触发出库）**：P1 以 `approveMeasurement`（20 已审定）作为“工程量确认”。审定在同一事务内：
   - 锁计量头 → 计量行 → BOQ 行（现有顺序）；再按 5.5 全局锁序锁库存/批次；
   - **带消耗的计量行必须 `approved_quantity>0`**；`approved_quantity=0` 且存在消耗行时拒绝（先删除消耗行或整行不审）；
   - 消耗按当前消耗行的**绝对数量**过账，不按 `approved_quantity/declared_quantity` 比例缩放；部分审定时如材料实际用量应同步调减，由用户在审定前通过 update-consumptions 调整（P1 明示此口径）；
   - 按消耗行逐条 FIFO：`project_id + warehouse_id + owner_type + boq_item_id`，全局按 `arrival_date,batch.id,batch_item.id` 升序；
   - 写 `erp_stock_record`（bizType=100，`biz_id=计量单 id`、`biz_item_id=消耗行 id`、`biz_no=计量单号`），扣减批次 `remain_count`，更新 `erp_stock`；
   - 消耗行置 20、`posting_version=计量单版本`；
   - 再执行现有 BOQ 累计、质保金、应收逻辑。
4. **作废（反冲）**：在 `voidMeasurement` 同一事务内，按原消耗行的 `stock_record.batch_item_id` 精确回补批次，写 bizType=101 反向流水，消耗行置 40；再执行现有 BOQ/应收/质保金反冲。若作废的是草稿/已申报（尚未审定），没有库存流水，只清理/置 40 草稿消耗行，不反冲库存。
5. **缺料**：默认整单拒绝审定，提示缺料 MATERIAL/货主/数量；不允许负库存。修复路径：先做采购入库/甲供入库，或在 0/10 状态调用 update-consumptions 调减/删除消耗行后重试。P2 可加“待耗用”队列。
6. **删除/重开**：`deleteMeasurement` 必须级联逻辑删除该计量单的消耗行；`updateMeasurement` 整体重建计量明细时，必须在同一事务重建消耗行，避免 `source_item_id` 悬空。审定后只能作废重开；作废后重新审定时生成新的消耗/流水版本，不重复扣减。
7. **跨期**：`biz_time=measure_date`；批次 `arrival_date` 不得晚于 `measure_date`（或至少给审计警告）；已关账期间禁止作废/回补，P1 至少记录审计标记。

### 6.3 为什么不在领料单里扣

领料/退料是传统仓库的中间状态；本项目材料直接对应工程量，领料单会重复表达同一事实，且需要班组/仓库二次确认。把消耗行挂在工程量行下，现场只需在报量/计量时填“这项工程用了多少材料”，库存与工程量天然同源。

### 6.4 未来进度管理

现有代码没有 `progress_record`；P1 以月度计量审定为触发点。后续进度模块建立后：

- 进度确认行写 `erp_engineering_consumption`，`source_type=PROGRESS`；
- 复用同一 `ErpStockLedgerService`；
- **项目级来源开关**：V26 在 `erp_project` 增加 `consumption_source`（MEASUREMENT / PROGRESS / NONE，默认 MEASUREMENT），`post` 服务在项目锁内校验；同一项目同一期间只允许一个来源扣料，进度接管后计量只审金额，避免双扣；
- 进度消耗 bizType 102/103，流水键与计量 100/101 隔离。

### 6.5 审定后更正

- 计量作废受“应收已收款/已核销”阻断；若现场材料填错且不能作废，P1 允许管理员在消耗台账做**库存消耗更正**（红/蓝字，生成 104/105 流水，不动计量金额/应收），必须填原因并写单据事件；该入口不是盘点，仅更正错误批次分配/数量。
- 实现口径（2026-11-20）：`POST /erp/measurement/correct-consumption` 接收消耗行与更正后绝对数量，按差额补扣（FIFO/指定批次）或退回该行原消耗批次，写 104 流水并提升该行 `posting_version`；消耗台账页提供入口。已做更正的计量单不允许作废（091032），避免 104 与 101 反冲叠加；V29 对账视图接受 100/104 当前凭证。
- P2 可做独立“库存消耗调整单”，走审批；P1 先提供受控管理员接口。

## 7. 入库

### 7.1 B 乙供采购入库（保留采购菜单 707）

1. 采购订单/入库行选择 **MATERIAL** BOQ 项（不是 product），带项目、合同、现场仓、到场日、车号；采购订单/入库/退货头增加 `project_id/contract_id/warehouse_id/arrival_date/truck_no`，一单一项目一合同一现场仓一车（一车一验收单）。
2. 校验项目未关闭、仓库是项目默认现场仓、所有行同一项目/合同/仓库、MATERIAL 启用、单位一致、数量 > 0、同一单据同一 BOQ 项不重复；MATERIAL 的 `contract_id` 必须为 0 或等于采购头 `contract_id`；必须有关联采购订单并校验订单行归属，**不允许无订单直采**（`order_id/order_no/order_item_id` 保持 NOT NULL）。采购数量允许超过 BOQ 合同 quantity（损耗/超供），但计量审定量仍受 BOQ quantity 限制。
3. 审核生成 `yyyyMMdd-Bxx` 批次头（`source_type=PURCHASE_IN`、`source_id=入库单 id`）、按行生成批次明细；含税成本按采购明细 `total_price + tax_price`，头级优惠/其他费用按行含税毛额比例分摊，尾差落最大行；`unit_cost_tax_incl = 分摊后含税金额 / 数量`（6 位小数），并断言 `SUM(batch_item.amount_tax_incl)=header.total_price`。
4. 逐行经 `ErpStockLedgerService.post` 写 `erp_stock_record`（bizType=70）、扣批次、更新投影；`posting_version` 从 1 起，每次重新过账 +1；回写采购订单 `in_count`（有订单时）。
5. 反审核：校验批次 `status=20`、`remain_count=in_count`（即完全没有消耗/退货/退回引用）；写 bizType=71 反向流水、批次置 40；回写订单；已消耗/已退货则拒绝，要求先冲消耗（计量作废）或退货。

### 7.2 A 甲供入库（库存菜单 31403）

1. `erp_stock_in` scene=`OWNER_SUPPLIED`，头带项目/现场仓/甲方（`customer_id`/owner）/验收人/到场日/车号；行选择 MATERIAL BOQ 项，只填数量，单价强制 0。
2. 校验同 7.1；A 不要求供应商、不产生应付。
3. 审核生成 `yyyyMMdd-Axx` 批次（`source_type=OWNER_SUPPLIED`），成本 0；写 bizType=90；`posting_version` 同上；反审核写 91、批次 40（未消耗/未退回时）。

### 7.3 期初

- P1 新账从 0 开始，不提供期初入口；旧产品库存不映射。
- P2 需要时增加 `OPEN-yyyyMMdd-01` 批次、来源单/导入批次 id、审核/权限，并把库存恒等式改为“期初 + 入库 − 消耗 − 退货”。`OPENING` 的 `(source_type,source_id)` 唯一键需定义 `source_id` 或 `import_batch_id`，避免重跑重复。

## 8. 退库（仅两类）

### 8.1 B 采购退货（保留采购菜单 714）

- scene=`PROJECT_B`；必须选原采购入库行 `source_purchase_in_item_id`，项目/仓库/货主/MATERIAL/批次从原行派生。
- 锁原批次，校验 `status=20` 且 `remain_count>=退货数量`；扣减并写 bizType=80（现有采购退货）；成本按原批次成本，不按退货单价格重算。
- 退货头增加 `posting_version`；反审核写 81，版本 +1；回补不得超过 `in_count`，并回写采购订单 `return_count`。
- D-025 项目材料成本按退货单金额冲减；库存按原批次成本回冲，差额记采购价差（P2）。

### 8.2 A 甲供退回（库存菜单 31405）

- `erp_stock_out` scene=`OWNER_RETURN`，头带项目/现场仓/甲方（`customer_id`/owner）/退回日期；行选择 MATERIAL BOQ 项（A 货主）、数量、退回批次（可选；不选按 FIFO）。
- 头增加 `source_type=OWNER_RETURN`、`source_id`、`source_no`、`posting_version`；唯一来源键 `(source_type,source_id,scene,posting_version) WHERE deleted=0`。
- 校验数量 <= A 可用结存；按批次扣减，写 bizType=110；成本 0；反审核写 111 回补批次，版本 +1。
- 不产生项目成本、不进入采购退货；需甲方签收字段/附件（P1 可先备注）。

### 8.3 不存在“班组退料/领料退回”

没有领料，因此没有班组退料；工程量作废产生的库存回补由消耗反冲处理，不是退料单。

## 9. 成本与估值

- **A 甲供**：成本 0；所有金额报表过滤 `owner_type='A'` 或显示数量。
- **B 乙供**：批次含税成本 = 采购行含税毛额 − 按行毛额分摊的头级优惠 + 分摊其他费用；入库固化，后续采购价不回溯；尾差落最大行。
- **消耗/退货成本**：按批次成本；消耗金额用于库存估值与耗用分析；**P1 不写 `erp_project_cost`**，项目材料成本仍按 D-025 P0c「采购入库 − 采购退货」。
- **库存估值**：B `SUM(remain_count × unit_cost_tax_incl)`；A 恒 0。
- **A 甲供消耗/扣款**：用户确认甲供消耗只记数量、没有价格；A 批次成本与消耗金额恒 0，不计入库存估值。`deduct_material_amount` 仍为计量单手工字段，不由 A 消耗自动计算；审定时只展示 A 消耗数量汇总供参考，并做“A 消耗数量 vs 扣款金额”对账报表（金额仅供参考，不自动生成）。
- **报表**：项目库存（BOQ 材料项/货主/批次）、收发存（期初+入库−消耗−退货=结存）、消耗台账（来源计量/进度、材料、数量、金额）、甲供结存（A 入库−A 消耗−A 退回）。
- **无盘点**：不做账实调整；负库存禁止；如现场确需调整，P1 管理员消耗更正（6.5），P2 单列“差异调整”审批，不伪装成盘点。
- **对账（P1 必交付）**：每日/每次过账后比较 `SUM(batch_item.remain_count)` 与 `erp_stock.count`、消耗行 status=20 与 bizType=100 流水、重复幂等键；差异告警并支持按批次重建投影。V28 不是可选项。

## 10. 产品与销售退出

### 10.1 退出范围

- **产品**：`erp_product*`（含分类、单位）不再作为业务主数据；ERP 产品根菜单 598 及其页面/按钮（605 等）、API、权限、字典下线；旧表保留归档，不物理删除。只处理 ERP 根 597 下的产品/销售，不碰 CRM/MES 等其他模块的“产品”菜单。
- **销售**：销售根 651、销售订单 672、销售出库 686、销售退货 693 及按钮/页面/API/权限/测试下线；V24 移到 651 的销售收款 728 随销售退出；`erp_customer` 保留（业主合同/收款/Adapter 使用），客户档案菜单从销售根迁到 ERP 根 597 下。
- **销售收款/资金总账**：`erp_finance_receipt` 历史数据保留只读；`ErpFinanceReceiptServiceImpl` 去掉对 `ErpSaleOutDO/ErpSaleReturnDO` 的 import 和销售校验/回写分支；`ErpFundLedgerServiceImpl` 移除 `SOURCE_SALES_RECEIPT`，资金总账只看施工收款/付款。
- **旧库存页面**：产品库存 624、库存记录 627、其它入库 630、其它出库 644、调拨 658、盘点 665 全部退役；仓库 618 保留为项目现场仓维护。
- **首页/统计**：删除 `getSaleSummary`/`getSaleTimeSummary` 与销售统计后端，summary-card/time-summary-chart 改采购/库存/项目指标。
- **影响面基线**（只读勘察）：可直接删除产品 24 + 销售交易 30 + 收款单 10 = 70 个 Java 文件、37 个前端文件、48 行菜单；需改引用采购/库存 52 个 Java、16 个前端选择器、首页 3 个文件；客户 8 个 Java + 4 个前端文件保留但迁包、菜单 652 改挂 597；产品/销售/旧库存子树合计约 86 个菜单（含按钮）需退役并清 role_menu。
- **归档方式**：不重命名、不物理删表；旧表保留、菜单/写接口下线、页面只读历史不可达。V26 只把 `product_id` 改 nullable 并保留旧唯一索引；物理清理放到新库存稳定之后单独评估。

### 10.2 旧入口代码级下线

仅隐藏菜单不满足“砍掉产品和销售”。以下入口必须删除或硬禁用（404/403），并回收角色权限：

- 产品：`/erp/product/*`、产品分类/单位接口、`ErpProductService/ErpProductUnitService` 的采购/库存调用。
- 销售：`/erp/sale-order/*`、`/erp/sale-out/*`、`/erp/sale-return/*`、销售统计、销售收款写接口；`ErpSaleOutServiceImpl`/`ErpSaleReturnServiceImpl` 不再写 50/51/60/61 流水。
- 旧库存：其它入库/出库、调拨、盘点的 create/update/update-status/delete；`ErpStockMoveServiceImpl`、`ErpStockCheckServiceImpl`、`ErpStockInServiceImpl`、`ErpStockOutServiceImpl` 的 product 路径；旧 `ErpStockRecordService.createStockRecord` 的 product 写入口。
- 旧 `update-status` 必须严格状态机：只有 10↔20 可走人工；`PROJECT_CONSUME`/批次类单据只能由 ledger 内部调用；status=40 不当作“反审核”分支。
- 上线验收必须验证这些接口返回 4xx/404，且 role 1/300 不再有对应菜单/按钮权限。

### 10.3 采购/库存改造

- 采购订单行、入库行、退货行：`product_id` → `boq_item_id`（MATERIAL），`product_unit_id` → `unit`，`product_price` → `purchase_price`；新增 `item_code/item_name/unit` 快照列，旧数据从产品表回填，保证产品主数据退役后历史单据可读。
- 采购订单/入库/退货头增加 `project_id/contract_id/warehouse_id/arrival_date/truck_no`；行必须同项目同合同同仓库；采购选择器用 BOQ 的采购专用 `simple-list`（按项目/合同、MATERIAL、启用），避免采购角色因缺 `erp:boq:query` 403。
- 库存表、流水、批次：`product_id` → `boq_item_id`；旧 `product_id` 列 nullable 归档，旧唯一索引暂留。
- `ErpStockRecordCreateReqBO` 增加 `boqItemId`、`ownerType`、`batchId`、`batchItemId`、`bizTime`、成本字段；旧 product 入口删除或仅内部 legacy。
- `ErpMasterDataAdapter` 的产品查询/校验方法改为 BOQ 查询或删除；采购/库存不再依赖 `ErpProductService`、`ErpProductUnitService`。
- 采购/库存前端产品选择器改为 BOQ MATERIAL 选择器；显示单位、可用库存、批次；单位只读。

### 10.4 客户迁包顺序

1. 先把 `ErpCustomerDO/Mapper/Service/Controller` 从 `dal.dataobject.sale` 迁到中性包（建议 `erp.masterdata` 或 `erp.finance`），保留菜单 652/API/权限；改所有 import（业主合同/应收/收款/对账/账龄/资金台账/库存出库/Adapter）。
2. 再退役销售交易与销售收款写分支；最后删销售包。
3. `erp_finance_receipt` 若保留只读，其 DO/Mapper 可留，但不得再引用 sale DO/Service。

## 11. 接口、菜单、权限

### 11.1 接口

- 甲供入库：`/erp/owner-material-in/*`（底层 `erp_stock_in scene=OWNER_SUPPLIED`）
- 甲供退回：`/erp/owner-material-return/*`（底层 `erp_stock_out scene=OWNER_RETURN`）
- 项目库存：`/erp/project-stock/page|get-count|export-excel`（BOQ MATERIAL 维度）
- 批次台账：`/erp/stock-batch/page|get|item-list|available|export-excel`
- 消耗台账：`/erp/material-consumption/page|list-by-measurement|export-excel`（只读；编辑走计量页）
- 计量消耗：扩展 `/erp/measurement/create|update|get|approve|void` 的 VO，增加消耗行；新增 `PUT /erp/measurement/update-consumptions`（仅 0/10）；不新增独立领料接口。
- 采购入库/退货：保留 `/erp/purchase-in/*`、`/erp/purchase-return/*`，改为 BOQ MATERIAL 维度；库存页面只读深链。
- 旧接口：产品、销售、旧库存写接口删除或 4xx；`PROJECT_CONSUME` 不暴露通用 stock-out 接口。

### 11.2 菜单

库存管理 `617` 下新增 `31400 项目物资`：

| ID | 名称 | path | 说明 |
|---|---|---|---|
| 31401 | 项目库存 | overview | BOQ 材料项/货主/批次结存 |
| 31402 | 批次台账 | batch | 入库批次、剩余、成本 |
| 31403 | 甲供入库 | owner-in | A 验收入库 |
| 31404 | 消耗台账 | consumption | 只读；来源计量/进度 |
| 31405 | 甲供退回 | owner-return | A 退回甲方 |

- 采购入库 707、采购退货 714 保留在采购管理 636；采购订单/入库页面改为 BOQ 选择。
- 月度计量 31041 不变，表单增加“材料消耗”子表；BOQ 页 31002 增加 MATERIAL 建档字段。
- 移除产品、销售、旧库存页面菜单及授权；role 1/300 只授新菜单。用户确认 P1 **ERP 全量可见**，不做项目级数据权限；项目材料员可看所有项目库存/批次。
- 按钮权限 31500+；role_menu 14500+；菜单初始 `visible=false`，UAT 后开启。
- 旧 86 个菜单（产品/销售/旧库存子树含按钮）逐项退役，删除或隐藏页面+按钮并清 `system_role_menu`；不能只删根菜单。

### 11.3 字典与 bizType

- 字典：`erp_boq_item_type`（WORK/MATERIAL）、`erp_stock_owner_type`（A/B）、`erp_stock_batch_source_type`、`erp_stock_batch_status`、`erp_stock_doc_scene`、`erp_consumption_source_type`（MEASUREMENT/PROGRESS）、`erp_consumption_status`。
- bizType：采购入 70/71；采购退 80/81；A 入 90/91；消耗 100/101；进度消耗 102/103；消耗更正 104/105；A 退回 110/111；期初 120/121（P2）。旧 50/51/60/61 不再产生。
- `erp_stock_record_biz_type` 字典补 90/91/100/101/102/103/104/105/110/111；`erp_audit_status` 补 40；新增批次状态字典。
- 编号：甲供 JGRK、甲供退回 JGTK、采购 XMCG/采购退货 XMCT（如现有采购编号不变则沿用）；消耗用计量单号，不单独编号。

## 12. 迁移（V26+）

### 12.1 版本

- **V26__erp_boq_stock_refactor.sql**：
  - `erp_boq_item` 加 `item_type/stock_unit`，回填 WORK，替换唯一索引为 `(project_id,contract_id,item_code) WHERE deleted=0`。
  - `erp_stock` 加 `boq_item_id/project_id/owner_type`，`product_id` DROP NOT NULL，新增部分唯一索引 `uk_erp_stock_boq`；**保留**旧 `uk_erp_stock_01`。
  - `erp_stock_record` 加 `boq_item_id/project_id/owner_type/batch_id/batch_item_id/batch_no/source_type/biz_time/posting_version/unit/unit_cost_tax_incl/amount_tax_incl`，`product_id` DROP NOT NULL，新增幂等唯一索引。
  - 新建 `erp_stock_batch`、`erp_stock_batch_item`（含 CHECK、部分唯一索引、FIFO/查询索引）。
  - `erp_stock_in/_item`、`erp_stock_out/_item` 加 `scene/project_id/contract_id/source_type/source_id/source_no/posting_version`、头 `warehouse_id/arrival_date/truck_no/customer_id`、行 `boq_item_id/unit`；旧 product 列 nullable。
  - 采购订单/入库/退货头加 `project_id/contract_id/warehouse_id/arrival_date/truck_no/posting_version`；行加 `boq_item_id/unit/item_code/item_name/purchase_price/source_purchase_in_item_id`；`order_id/order_no/order_item_id` 保持 NOT NULL（不允许直采）；旧数据快照回填。
  - 新建 `erp_engineering_consumption`（含 posting_version、唯一活跃键、索引）。
  - `erp_fin_measurement` 加 `consumption_posting_version`；`erp_project` 加 `consumption_source`。
  - `erp_project_warehouse` 增加 `(warehouse_id) WHERE deleted=0` 唯一（一仓一项目；当前数据为空，先人工收敛）。
  - 全部使用 `IF NOT EXISTS`/幂等 UPDATE（回填条件加 `WHERE ... IS NULL`）。
- **V27__erp_material_menus.sql**：下线产品/销售/旧库存菜单与授权；新增 31400 项目物资菜单、按钮、字典、权限；计量页消耗按钮与 `update-consumptions` 权限；BOQ 页 MATERIAL 按钮。
- **V28__erp_stock_reconcile.sql（P1 必交付）**：只读对账视图/任务：批次 remain 汇总 vs `erp_stock.count`、消耗行 vs bizType=100 流水、重复幂等键、收发存视图；支持按批次重建投影。
- **V29__erp_consumption_correction_reconciliation.sql**：消耗更正后的对账口径：已过账消耗行允许 100/104 作为当前版本凭证；已作废行以 101 反冲流水判断一致性，修复 40 状态误报。
- **V33__erp_product_sale_archive.sql（后续）**：产品/销售接口/代码下线且无引用后，归档旧表、清理旧 `uk_erp_stock_01`；不物理删表优先。

不修改 V1–V25。

### 12.2 预检

- V25 已成功应用（当前 flyway 最高 25）；V26 从 25 之后执行，校验和固定。
- 工作区无未提交迁移冲突。
- 现有 `erp_product*`/`erp_sale*` 是否有生产数据；有则先备份/归档，不能自动映射到 BOQ。
- 现有 `erp_stock`/`erp_stock_record`/采购行是否有需要保留的产品库存；测试库直接重建，生产库人工确认。
- 项目仓是否已有旧库存；新账从 0 开始，已有实物走期初 OPEN（P2）或人工盘清后录入。
- `erp_project_warehouse` 一项目多仓/一仓多项目清单；先人工收敛；至少为每个项目建默认现场仓。
- `erp_purchase_in/return` 的历史行是否有重复 BOQ/跨仓；V26 前先清洗或拆单。

### 12.3 回填

- 新 `boq_item_id` 列默认 NULL/0；旧产品数据不映射；新单据必须 BOQ。
- 旧 `product_id` 先 `DROP NOT NULL`（`erp_stock`、`erp_stock_record`、采购订单/入库/退货明细），保留归档；旧唯一 `uk_erp_stock_01` 暂留，V29 再删；新唯一 `uk_erp_stock_boq` 只约束 `boq_item_id IS NOT NULL`。
- 历史单据可读性：采购/库存明细回填 `item_code/item_name/unit` 快照（来自 product/product_unit），产品主数据退役后仍可显示旧单；新单使用 BOQ 快照。
- `erp_boq_item` 的 `uk_erp_boq_item_code` 替换为 `(project_id,contract_id,item_code) WHERE deleted=0`；`contract_id=0` 的 MATERIAL 用项目内唯一。
- 旧流水 `biz_time=create_time::date`，金额 0；新流水完整。
- 回滚：产品/销售表未删，但一旦新代码写入 BOQ/批次/消耗账，旧代码/旧页面看不到项目库存；回滚只能“整库恢复 V26 前备份”或 feature flag/双写冻结，不能只回代码。上线前演练一次恢复。

## 13. 测试计划

1. **BOQ 类型**：WORK/MATERIAL 创建、合同 0、单位锁定、item_type 引用后不可变、叶子/计量隔离、删除/停用引用校验、采购选择器过滤。
2. **采购/库存改造**：采购订单→入库→批次→FIFO；采购退货按原批次；A 入库/退回；产品入口 4xx；无订单直采被拒绝；同单重复 BOQ/跨仓拒绝。
3. **工程量消耗**：计量草稿/申报消耗行、update-consumptions 状态/并发、审定扣批次、部分审定绝对量口径、作废精确回补、缺料整单拒绝、重复审定、删除级联、消耗行唯一键。
4. **批次/并发/幂等**：首建 `erp_stock` 并发（INSERT ON CONFLICT + FOR UPDATE）、两笔并发审定、两笔退货、批次作废/回补、重复审核 `posting_version`、死锁重试、`remain_count`/`count` CHECK。
5. **成本**：头级优惠/其他费用分摊、尾差、批次成本固化、退货价差、D-025 材料成本对账。
6. **产品/销售退出**：菜单/接口/页面不存在或 4xx；客户主数据仍可用；采购付款/甲方收款/资金总账不受影响；首页统计无 sale。
7. **迁移**：V25→V26→V27 重复执行幂等、旧数据快照回填、新唯一索引、旧索引保留、回滚恢复演练；Testcontainers PostgreSQL 跑真实迁移。
8. **回归**：现有 21 个计量单测 + 19 个 BOQ 单测扩展；采购/库存契约测试；前端 typecheck/lint/build；菜单/授权孤儿检查。

## 14. 分期与工作量

| 阶段 | 内容 | 估算 |
|---|---|---|
| P0 | BOQ item_type/合同 0/单位锁定、产品/销售菜单与接口下线、V26 骨架、客户迁包 | 6–8 |
| P1 | 采购订单/入库/退货 BOQ 化、B 批次与成本、A 入库、ledger 写入口 | 12–15 |
| P2 | 消耗子表、计量审定/作废集成、FIFO、update-consumptions、缺料 | 8–10 |
| P3 | A 退回、采购退货按原批次、消耗更正、对账 V28、报表 | 6–8 |
| P4 | 前端：项目库存/批次/甲供入/消耗台账/甲供退；计量消耗子表；采购 BOQ 选择；BOQ MATERIAL 维护 | 10–12 |
| P5 | 菜单/权限/字典、旧代码清理、Testcontainers 集成测试、迁移演练/验收 | 10–14 |

合计约 **55–70 人日**（含评审发现的幂等/锁/对账/产品清理；不含多单位换算、进度模块、移动端、生产历史数据映射）。先做 2 天技术 spike（V26 最小表 + FIFO/并发/幂等）再按实际重估。

## 15. 已确认口径（2026-11-20）

1. **同一 BOQ 项是否兼做工作项和材料项**：按推荐，拆成 WORK + MATERIAL 两条；不引入 `BOTH`。
2. **MATERIAL 项合同归属**：按推荐，允许 `contract_id=0` 的项目级材料项。
3. **部分审定与消耗**：按推荐，消耗是实际用量绝对数，不按审定量比例缩放；审定前用 `PUT /erp/measurement/update-consumptions` 调整；带消耗的计量行审定量必须 >0。
4. **缺料策略**：按推荐，P1 整单拒绝审定，不允许负库存，不做“待耗用”。
5. **计量 vs 进度触发**：按推荐，P1 挂月度计量审定（20）；未来进度复用同一 ledger，并用 `erp_project.consumption_source` 防双扣。
6. **批次号**：按推荐，全局按日 `yyyyMMdd-A01/B01`，`batch_no` 全局唯一。
7. **A 退回批次**：按推荐，默认 FIFO，可选指定批次。
8. **单位**：按推荐，P1 一个 MATERIAL 项一个单位，`stock_unit=unit`，不换算。
9. **甲供消耗/扣款**：用户确认 **甲供消耗只记数量，没有价格**；A 批次成本与消耗金额恒 0，不计入库存估值。`deduct_material_amount` 保持手工字段，不由 A 消耗自动计算；系统只展示 A 消耗数量汇总供参考。
10. **直采**：用户确认 **不允许** 无采购订单直接入库；保留 `order_id/order_no/order_item_id` NOT NULL，V26 不放宽。现场采购必须先建采购订单。
11. **项目数据权限**：用户确认 **全量可见**；P1 不做项目级数据权限。
12. **期初**：按推荐，P1 新账从 0 开始、不提供期初入口；旧库存人工盘清后 P2 走 OPEN 批次。
13. **产品/销售处置**：按推荐，菜单/代码下线 + 表归档，不物理删表。
14. **消耗更正**：用户确认 **接受** P1 管理员“库存消耗更正（红/蓝字）”接口（104/105），用于已收款、无法作废计量的填错场景。
