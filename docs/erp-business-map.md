# ERP 业务线与实体关联地图（改造前基线）

> 生成日期：2026-11-18。只读探查，未修改任何源码。
> 定位：在 `docs/erp-schema-map.md`（33 表逐字段）之上，补一张“菜单 → 业务线 → 实体 → 状态机”的上位地图，用于判断“改造 ERP”还是“新开业务模块”。逐字段细节不在此重复。
> 证据口径：菜单以 `backend/sql/postgresql/ruoyi-vue-pro.sql` 的 `system_menu` 为准；表以 `V1__erp_schema.sql` 与 DO 的 `@TableName` 为准；行为以 Service 源码为准。

## 0. 结论摘要

**一句话：现有 ERP 覆盖了“货、款、账”，没有覆盖“项目、人、进度、变更、成本”。**

| 业务块 | 现有实体 | 覆盖程度 | 说明 |
|---|---|---|---|
| 产品主数据 | `erp_product` / 分类 / 单位 | 完整 | 条码、规格、保质期、采购价/销售价/最低价；被采购/销售/库存明细与库存余额/流水以 `product_id` 逻辑引用 |
| 采购 | 供应商 → 采购订单 → 采购入库/退货 → 付款单 | 完整（贸易采购） | 订单审核后才可入库/退货；入库加库存、退货减库存；付款回写已付/已退 |
| 销售 | 客户 → 销售订单 → 销售出库/退货 → 收款单 | 完整（贸易销售） | 与采购镜像；出库减库存、退货加库存；收款回写已收/已退 |
| 库存 | 仓库 / 库存余额 / 库存流水 + 其它出入库/调拨/盘点 | 完整（数量账） | 所有变动由单据审核/反审核驱动，统一写流水；硬编码禁止负库存 |
| 财务 | 结算账户 / 付款单 / 收款单 | 部分（往来款） | 只核销采购入库/退货、销售出库/退货；无余额、流水、发票、报销、工资 |
| 首页统计 | 无表，2 个 Mapper XML | 仅销售/采购金额 | 今日/昨日/本月/今年卡片 + 近 6 个月折线；无项目/人工/库存指标 |

**没有覆盖的本地业务**：项目与合同、工人/班组/工种/工价/记工/工资、费用报销、甲供材、供应商报价、工程进度/日报、返工、工件计价、变更签证、向甲方报量/结算、项目成本/利润。这些在 33 表中没有落点，不能靠改字段名解决。

## 1. 菜单总览：6 域 / 22 页面 / 111 按钮

### 1.1 计数与口径

- 根节点：`597 ERP 系统`，`type=1`，`path=/erp`（SQL `:3554`）。
- 子树范围：`id BETWEEN 597 AND 736 AND id <> 735`。
- 实测 **139 = 6 个 type=1（1 根 + 5 子目录）+ 22 个 type=2 页面 + 111 个 type=3 按钮**。
- **735 是 CRM 混入行**：`parent_id=480`、`component=crm/backlog/index`，不属于 ERP 子树；统计必须排除，否则得到 140。
- **736 是全树唯一带页面级权限（`erp:statistics:query`）和唯一带 `.vue` 后缀的页面**；批量生成/校验菜单时要兼容两种写法。
- 22 个页面 `component` 全部命中 `frontend/apps/web-antd/src/views/erp/**/index.vue`；`defineOptions.name` 与菜单 `component_name` 一致。
- 权限闭合：后端 112 个唯一 `@PreAuthorize` = 111 按钮 + `erp:statistics:query`；与 `system_menu` 非空 permission 双向差集为空。
- 授权：官方 PG 种子对 ERP 子树 `system_role_menu` 为 0 条；本地 `V2__seed_erp_grants_and_menu_cleanup.sql` 为 role 1 与 role 300 各补 139 条。

### 1.2 树状菜单（业务用途）

| 层级 | ID | 名称 | 类型 | 路由/组件 | 业务用途 |
|---|---|---|---|---|---|
| L0 | 597 | ERP 系统 | 1 | `/erp` | 根目录 |
| L1 | 598 | 产品管理 | 1 | `product` | 主数据目录 |
| L2 | 599 | 产品信息 | 2 | `erp/product/product/index` | 产品档案；采购/销售/库存明细引用 |
| L2 | 605 | 产品分类 | 2 | `erp/product/category/index` | 分类树；产品挂 `category_id` |
| L2 | 611 | 产品单位 | 2 | `erp/product/unit/index` | 计量单位；明细冗余 `product_unit_id` |
| L1 | 617 | 库存管理 | 1 | `stock` | 数量账目录 |
| L2 | 618 | 仓库信息 | 2 | `erp/stock/warehouse/index` | 仓库档案、默认仓 |
| L2 | 624 | 产品库存 | 2 | `erp/stock/stock/index` | 产品+仓库余额；只读 |
| L2 | 627 | 出入库明细 | 2 | `erp/stock/record/index` | 库存流水台账；只读 |
| L2 | 630 | 其它入库 | 2 | `erp/stock/in/index` | 非采购订单入库；审核加库存 |
| L2 | 644 | 其它出库 | 2 | `erp/stock/out/index` | 非销售订单出库；审核减库存 |
| L2 | 658 | 库存调拨 | 2 | `erp/stock/move/index` | 仓库间转移 |
| L2 | 665 | 库存盘点 | 2 | `erp/stock/check/index` | 账面 vs 实盘，盈亏调整 |
| L1 | 636 | 采购管理 | 1 | `purchase` | 采购目录 |
| L2 | 637 | 供应商信息 | 2 | `erp/purchase/supplier/index` | 供应商档案；采购单据引用 |
| L2 | 700 | 采购订单 | 2 | `erp/purchase/order/index` | 下单；汇总入库/退货进度 |
| L2 | 707 | 采购入库 | 2 | `erp/purchase/in/index` | 引用已审核订单；加库存、回写 `in_count` |
| L2 | 714 | 采购退货 | 2 | `erp/purchase/return/index` | 引用已审核订单；减库存、回写 `return_count` |
| L1 | 651 | 销售管理 | 1 | `sale` | 销售目录 |
| L2 | 652 | 客户信息 | 2 | `erp/sale/customer/index` | 客户档案 |
| L2 | 672 | 销售订单 | 2 | `erp/sale/order/index` | 销售下单；汇总出库/退货进度 |
| L2 | 686 | 销售出库 | 2 | `erp/sale/out/index` | 引用已审核订单；减库存、回写 `out_count` |
| L2 | 693 | 销售退货 | 2 | `erp/sale/return/index` | 引用已审核订单；加库存、回写 `return_count` |
| L1 | 679 | 财务管理 | 1 | `finance` | 往来款目录 |
| L2 | 680 | 结算账户 | 2 | `erp/finance/account/index` | 银行/现金账户；默认账户 |
| L2 | 721 | 付款单 | 2 | `erp/finance/payment/index` | 向供应商付款；核销采购入库/退货 |
| L2 | 728 | 收款单 | 2 | `erp/finance/receipt/index` | 从客户收款；核销销售出库/退货 |
| L1 | 736 | ERP 首页 | 2 | `erp/home/index.vue` | 销售/采购金额卡片与 6 个月折线 |

按钮构成：产品 15 + 采购 23 + 销售 23 + 库存 33 + 财务 17 = 111；另有首页页面级权限 1 个。

## 2. 六域业务流

### 2.1 端到端

```mermaid
flowchart LR
  MD["主数据<br/>产品/供应商/客户/仓库/账户"] --> PO["采购订单"]
  MD --> SO["销售订单"]
  PO --> PI["采购入库"] --> ST["库存余额 + 流水"]
  PO --> PR["采购退货"] --> ST
  SO --> OUT["销售出库"] --> ST
  SO --> SRT["销售退货"] --> ST
  PI --> PAY["付款单"] --> FIN["金额回写"]
  PR --> PAY
  OUT --> REC["收款单"] --> FIN2["金额回写"]
  SRT --> REC
  ST --> HOME["ERP 首页统计"]
```

### 2.2 产品域

- 3 张表：`erp_product`、`erp_product_category`、`erp_product_unit`。
- 产品创建/更新**不校验** `category_id` / `unit_id` 是否存在（`ErpProductServiceImpl.java:92` 仍有 TODO）。
- 产品删除只拦截 9 张业务明细表，**未检查** `erp_stock_move_item`、`erp_stock`、`erp_stock_record`，存在悬空引用缺口。
- `purchase_price` / `sale_price` / `min_price` 是商品单价，不是工序单价、人工单价或工程量清单单价；工件计价不能只靠这三个字段。

### 2.3 采购域

- 7 张表：供应商、采购订单+明细、采购入库+明细、采购退货+明细。
- 采购入库/退货必须引用 `status=20` 的采购订单（`ErpPurchaseOrderServiceImpl.java:267-273` 等）。
- 入库审核写 `PURCHASE_IN(70)` 正数流水，反审核写 `PURCHASE_IN_CANCEL(71)` 负数；反审核前 `payment_price>0` 直接拒绝。
- 退货审核写 `PURCHASE_RETURN(80)` 负数流水，反审核写 `PURCHASE_RETURN_CANCEL(81)` 正数；反审核前 `refund_price>0` 拒绝。
- **没有报价/询价/比价实体**；历史价格只能从采购订单明细反查。
- **没有“无订单直接采购入库”路径**；小额零星采购要么先建订单，要么走其它入库（但不产生应付/付款核销）。

### 2.4 销售域

- 7 张表：客户、销售订单+明细、销售出库+明细、销售退货+明细。
- 出库/退货必须引用 `status=20` 的销售订单。
- 出库审核写 `SALE_OUT(50)` 负数流水，反审核 `SALE_OUT_CANCEL(51)` 正数；反审核前 `receipt_price>0` 拒绝。
- 退货审核写 `SALE_RETURN(60)` 正数流水，反审核 `SALE_RETURN_CANCEL(61)` 负数；反审核前 `refund_price>0` 拒绝。
- **没有工程合同、进度款、结算单、签证变更、发票实体**；把甲方当客户只能表达“销售出库/收款”，不能表达“按工程进度计量/结算”。

### 2.5 库存域

- 11 张表：仓库、库存余额、库存流水、其它入库+明细、其它出库+明细、调拨+明细、盘点+明细。
- 库存数量不能手工改，只能由单据审核/反审核驱动；库存流水是唯一事实账，无更新/删除接口。
- 统一记账入口：`ErpStockRecordService.createStockRecord(BO)` → 先 `updateStockCountIncrement` 改 `erp_stock`，再插 `erp_stock_record`。`total_count` 写的是“更新前读到的余额 + 本次增量”的计算值，不是 UPDATE 后重新查询的真实余额；并发下可能陈旧。
- **没有项目/工区/甲供标识、没有领料人/班组、没有库存单价/成本层**；流水只有数量与 biz 字段。
- 其它入库 DDL 的 `supplier_id` 可空，但 Service 无条件 `validateSupplier`；其它出库同理无条件 `validateCustomer`。这直接影响甲供材/工地领料建模。
- 盘点盈亏符号的 DO 注释与实现相反：DO 注释写 `count = stockCount - actualCount`，但前端按 `actualCount - stockCount` 计算，服务端把正数记 `CHECK_MORE_IN`（盘盈）；前端与服务端一致，DO 注释是异类。复用盘点前先修正注释/统一口径。

### 2.6 财务域

- 5 张表：结算账户、付款单+明细、收款单+明细。
- 付款明细 `biz_type` 只允许 11 采购入库 / 12 采购退货；收款明细只允许 21 销售出库 / 22 销售退货（`ErpBizTypeEnum.java:16-27`）。
- 付款单供应商必填、收款单客户必填（`ErpFinancePaymentSaveReqVO.java:27-29`、`ErpFinanceReceiptSaveReqVO.java:27-29`）。
- 金额回写在 **create/update/delete 时立即发生**，与单据是否审核无关；`update-status` 只翻转 10/20，不校验金额、不触发库存/流水。
- **没有账户余额表、现金日记账、发票表、费用报销表、工资表**；`paid_price` / `receipted_price` 只是透传保存，不参与计算。
- `payment_status` / `receipt_status` / `refund_status` 0/1/2 是分页时按金额比较派生的，不是数据库列，也没有字典。

### 2.7 首页与统计

- 0 张表、0 个 DO；只有 2 个统计 Mapper XML。
- 销售金额 = `SUM(sale_out.total_price) - SUM(sale_return.total_price)`；采购金额 = `SUM(purchase_in.total_price) - SUM(purchase_return.total_price)`；过滤 `deleted=0 AND status=20`。
- 没有项目进度、工日、工资、返工、库存、往来余额指标；本地化后首页需要重做。

## 3. 33 表实体关系

### 3.1 按域的表清单

| 域 | 表数 | 表 |
|---|---|---|
| product | 3 | `erp_product`、`erp_product_category`、`erp_product_unit` |
| purchase | 7 | `erp_supplier`、`erp_purchase_order(_items)`、`erp_purchase_in(_items)`、`erp_purchase_return(_items)` |
| sale | 7 | `erp_customer`、`erp_sale_order(_items)`、`erp_sale_out(_items)`、`erp_sale_return(_items)` |
| stock | 11 | `erp_warehouse`、`erp_stock`、`erp_stock_record`、`erp_stock_in(_item)`、`erp_stock_out(_item)`、`erp_stock_move(_item)`、`erp_stock_check(_item)` |
| finance | 5 | `erp_account`、`erp_finance_payment(_item)`、`erp_finance_receipt(_item)` |
| home/statistics | 0 | 无表、无 DO；2 个统计 Mapper XML |
| **合计** | **33** | 376 业务字段 + 33×5 审计列 = 541 列 |

### 3.2 关系图（逻辑关联，无外键）

```mermaid
erDiagram
  erp_product_category |o..o{ erp_product : category_id
  erp_product_unit |o..o{ erp_product : unit_id
  erp_supplier |o..o{ erp_purchase_order : supplier_id
  erp_purchase_order ||..o{ erp_purchase_order_items : order_id
  erp_purchase_order ||..o{ erp_purchase_in : order_id
  erp_purchase_order ||..o{ erp_purchase_return : order_id
  erp_purchase_in ||..o{ erp_purchase_in_items : in_id
  erp_purchase_return ||..o{ erp_purchase_return_items : return_id
  erp_customer |o..o{ erp_sale_order : customer_id
  erp_sale_order ||..o{ erp_sale_order_items : order_id
  erp_sale_order ||..o{ erp_sale_out : order_id
  erp_sale_order ||..o{ erp_sale_return : order_id
  erp_sale_out ||..o{ erp_sale_out_items : out_id
  erp_sale_return ||..o{ erp_sale_return_items : return_id
  erp_warehouse ||..o{ erp_stock : warehouse_id
  erp_product ||..o{ erp_stock : product_id
  erp_product ||..o{ erp_stock_record : product_id
  erp_warehouse ||..o{ erp_stock_record : warehouse_id
  erp_stock_in ||..o{ erp_stock_in_item : in_id
  erp_stock_out ||..o{ erp_stock_out_item : out_id
  erp_stock_move ||..o{ erp_stock_move_item : move_id
  erp_stock_check ||..o{ erp_stock_check_item : check_id
  erp_account |o..o{ erp_finance_payment : account_id
  erp_account |o..o{ erp_finance_receipt : account_id
  erp_supplier ||..o{ erp_finance_payment : supplier_id
  erp_customer ||..o{ erp_finance_receipt : customer_id
  erp_finance_payment ||..o{ erp_finance_payment_item : payment_id
  erp_finance_receipt ||..o{ erp_finance_receipt_item : receipt_id
```

关键逻辑关联：

- 采购：`supplier → purchase_order → purchase_in / purchase_return → stock_record / stock`，`finance_payment_item` 以 `biz_type=11/12` 回写入库/退货金额。
- 销售：`customer → sale_order → sale_out / sale_return → stock_record / stock`，`finance_receipt_item` 以 `biz_type=21/22` 回写。
- 库存多态：`erp_stock_record.biz_type` 决定 `biz_id / biz_item_id` 指向哪类单据；覆盖 8 类单据的审核/反审核。
- ERP → system：`sale_user_id`、`finance_user_id` 指向 `system_users.id`，经 `AdminUserApi.validateUser` 校验。
- 明细表命名混用：采购/销售 6 张 `_items`，库存/财务 6 张 `_item`；保持源码原样，不要统一改名。

### 3.3 结构特征与数据完整性

- 33 表全部无 `tenant_id`、无 `dept_id`、无外键；全部逻辑关联。
- 每表 `BaseDO` 五列：`creator`、`create_time`、`updater`、`update_time`、`deleted int2`。
- `erp_stock(product_id, warehouse_id)` 有部分唯一索引；其余唯一性主要靠 Service 校验 + 部分唯一索引。
- 删除防护不足：供应商/客户/仓库/账户删除只校验存在，不检查业务引用；产品删除漏 3 张表。
- 数量回写口径不一致：采购入库 `in_count` 只统计已审核入库单，而退货/出库/退货进度统计全部子单（含草稿）。

## 4. 状态机与库存/财务联动

### 4.1 二态审核

- 单据：`erp_audit_status` 10 未审核 / 20 已审核；主数据：`common_status` 0 停用 / 1 启用。
- 审核/反审核同时驱动库存流水或财务金额回写；没有草稿/提交/过账的多级状态。

### 4.2 反审核阻断

| 单据 | 阻断条件 |
|---|---|
| 采购入库 | `payment_price > 0` |
| 采购退货 | `refund_price > 0` |
| 销售出库 | `receipt_price > 0` |
| 销售退货 | `refund_price > 0` |
| 采购订单 | `in_count/return_count > 0` |
| 销售订单 | `out_count/return_count > 0` |

### 4.3 库存流水 bizType

| 业务 | 审核 | 反审核 |
|---|---|---|
| 其它入库 | 10 | 11 |
| 其它出库 | 20 | 21 |
| 调拨入库/出库 | 30 / 32 | 31 / 33 |
| 盘盈/盘亏 | 40 / 42 | 41 / 43 |
| 销售出库 | 50 | 51 |
| 销售退货 | 60 | 61 |
| 采购入库 | 70 | 71 |
| 采购退货 | 80 | 81 |

### 4.4 财务回写

- 付款/收款单 create/update/delete 时按 `(biz_id, biz_type)` 汇总明细金额回写源单；审核状态不影响回写。
- 回写有供应商/客户一致性与超付校验；草稿财务单也会阻断业务单据反审核。
- 应付/应收进度是计算值，不是持久化状态；`paid_price` / `receipted_price` 仅透传。

## 5. 可复用的资产与扩展点

### 5.1 可直接复用

- 主数据：`erp_product`（含分类/单位）、`erp_supplier`、`erp_customer`、`erp_warehouse`、`erp_account`。
- 库存数量底座：`erp_stock` + `erp_stock_record` + `ErpStockRecordService.createStockRecord(BO)`。
- 采购/入库/退货页面与流程：适合乙供材采购；订单/入库/退货/付款已闭环。
- 账户下拉：`/erp/account/simple-list`（`ErpAccountController.java:87`）。
- 单据编号、审计字段、逻辑删除、PG 序列、Flyway 迁移模式。

### 5.2 不可直接复用（语义冲突）

- `erp_sale_order/sale_out/sale_return`：工程报量不是商品销售，套用会扣库存、写销售流水。
- `erp_finance_payment` 发工资/报销/借支：`biz_type` 写死 11/12，供应商必填，工人不是供应商。
- `erp_finance_receipt` 收工程款：明细强制 `sale_out`，会触发销售出库与库存流水。
- `erp_stock` 存甲供材：无所有权维度，会与乙供存货混账，且产生应付/成本。
- `erp_product` 当工件/工序：会污染物料、采购、销售、库存语义。
- `erp_supplier` 当甲方：会污染应付与供应商付款。

### 5.3 扩展点

- 项目维度：新模块原生 `project_id`；ERP 侧用“一项目一现场仓”+ 单据关联表补足，不给 33 表加列。
- 乙供材库存：新模块物料单调用 `createStockRecord(BO)` 写数量底座，成本在项目成本台账另记。
- 甲供材：新模块独立保管台账（数量、批次、对账），不进 `erp_stock`。
- 付款：采购付款继续走 ERP；工资/报销/借支/分包/甲方收款走新模块。
- 统计：首页指标重做，ERP 统计只保留采购/销售金额。

## 6. 文档/源码差异与已知坑

| 项 | 现状 | 影响 |
|---|---|---|
| `docs/erp-schema-map.md:519/2557` 称采购订单 `items` 缺 `@Valid` | 本地已补（`ErpPurchaseOrderSaveReqVO.java:43`） | 文档 TODO 失效 |
| `docs/erp-schema-map.md:783/2569` 称采购退货 `items` 缺 `@Valid` | 本地已补（`ErpPurchaseReturnSaveReqVO.java:43`） | 文档 TODO 失效 |
| `docs/erp-schema-map.md:2015` 称账户页缺 `defineOptions` | 本地已补 | 文档 TODO 失效 |
| `docs/erp-schema-map.md:1564` 等称 4 个库存 VO `productPrice` 可空 | 本地已加 `@NotNull` | 文档 TODO 失效 |
| `docs/plan.md:675-687` 工作台菜单仍按 V6 前“2 行”验收 | V6/D-010 已改为 1 行顶级单页 | 验收判据过期 |
| `docs/plan.md:94/111` 称 ERP 测试 5 类/19 用例 | 本地 `src/test` 不存在，属上游基线 | 不能作为本地回归依据 |
| `erp_stock_check_item.count` 符号 | DO 注释、前端、Service 三处不一致 | 盘点复用前必须修正 |
| ERP 财务 DO 注释“分” | D-007/V3 已统一“元”，DO 注释残留 | 新模块对接时以“元”为准 |
| 10 个接口无 `@PreAuthorize` | 7 个 simple-list、2 个 update-default-status、1 个 stock/get-count | 单用户可接受，多用户需补 |
| 菜单 30002-30004 等 E2E 残留 | `deleted=1`，不参与菜单树 | 改造前可清理 |
| 当前迁移链已到 V10 | V9 删未启用模块字典、V10 删停用模块菜单（2026-11-18 另一会话） | 任何新模块迁移从 **V11** 起 |

## 7. 对“改造 ERP vs 新模块”的事实输入

- ERP 是“商品进销存”模型，不是“工程施工乙方”模型；项目/合同/工人/工种/工日/工资/报销/报价/变更/返工/进度在 33 表中没有落点。
- 库存可承接甲供/乙供的**数量**，但缺 `project_id`、`owner_type`、领料班组、成本层。
- 财务可承接采购/销售往来款，但不能承载报销、工资、甲方计量/结算、账户余额。
- 因此：**ERP 适合作为主数据与乙供库存底座复用；项目、工人、工程、财务费用必须新增实体。**
- 新增实体是“扩 ERP”还是“新模块”，成本与风险差异见 `docs/local-business-blueprint.md` 的决策矩阵。

## 8. 证据索引

- 菜单：`backend/sql/postgresql/ruoyi-vue-pro.sql:3554`（597）、`:3692`（735）、`:3693`（736）。
- DDL：`backend/yudao-server/src/main/resources/db/migration/V1__erp_schema.sql`。
- 库存记账：`.../service/stock/ErpStockRecordServiceImpl.java`、`ErpStockServiceImpl.java`。
- 采购/销售审核与反审核：`.../service/purchase/ErpPurchaseInServiceImpl.java`、`ErpPurchaseReturnServiceImpl.java`、`.../service/sale/ErpSaleOutServiceImpl.java`、`ErpSaleReturnServiceImpl.java`。
- 财务回写：`.../service/finance/ErpFinancePaymentServiceImpl.java`、`ErpFinanceReceiptServiceImpl.java`。
- 权限与菜单：`.../controller/admin/**`、`docs/erp-schema-map.md §A`。
- 详细字段：`docs/erp-schema-map.md`。
