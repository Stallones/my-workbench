# ERP 跨域一致性审查报告

审查范围：`docs/_fragments/erp-product.md`、`erp-purchase.md`、`erp-sale.md`、`erp-stock.md`、`erp-finance.md`、`erp-homestats.md`，以及 `docs/_notes/` 下全部笔记（`pg-conventions.md`、`seed-sql.md`、`frontend-platform.md`、`backend-platform.md`、`platform-tenancy-auth.md`、`tests.md`）。

审查方式：片段/笔记对读，并对 `_ref/ruoyi-vue-pro/yudao-module-erp` 源码、`backend/sql/mysql|postgresql/ruoyi-vue-pro.sql`、`frontend/apps/web-antd/src/views/erp` 做交叉核对。

约束：**只报告，不改片段**。本文件之外未修改任何片段或源码。

## 0. 结论摘要（量化）

| 项 | 实测结果 |
|---|---|
| ERP 页面菜单 | 22 个（type=2，含首页 736） |
| `views/erp` 下 `index.vue` | 22 个，与 22 个页面菜单一一对应 |
| ERP 菜单总行数 | 139（6 个 type=1 + 22 个 type=2 + 111 个 type=3） |
| 后端 `@PreAuthorize('erp:...')` 权限串 | 112 个（111 按钮 + `erp:statistics:query`） |
| 公开种子中的 ERP 权限串 | 112 个，与后端完全一致（差集为空） |
| 前端实际使用的 ERP 权限串 | 102 个，全部存在于种子（无“前端用了不存在的权限”） |
| 无 `@PreAuthorize` 的接口方法 | 10 个（7 个 `simple-list` + 2 个 `update-default-status` + 1 个 `stock/get-count`） |
| ERP 专属字典类型 | 2 个（`erp_audit_status` id=78、`erp_stock_record_biz_type` id=77） |
| 前端 `DICT_TYPE` ERP 项 | 2 个，与后端一一对应；另有共享 `COMMON_STATUS` |
| 公开 SQL 中 `CREATE TABLE erp_*` | 0（MySQL、PostgreSQL 两个种子均为 0） |
| ERP 菜单的 `system_role_menu` 分配 | 0 条（含 role 1） |
| 现有可运行 ERP 测试 | 0（backend 无 ERP 模块、无 test starter）；主仓 19 个 Mockito 用例可运行 |

总体判断：**五个维度的“形式统一”较好（权限前缀、菜单/页面、字典类型三项基本干净），但“约束/口径统一”存在系统性缺口**。最突出的是：金额单位（元/分）、单号长度与上游夹具冲突、明细表命名单复数混用、状态字段同名不同枚举、跨模块权限漏记、以及主数据删除/库存唯一键等引用完整性缺口。

---

## 1. 公共字段、命名、类型是否统一

### 1.1 单号字段（`no` / `order_no` / `biz_no`）

| 项 | 现状 | 问题 |
|---|---|---|
| 字段名 | 各单据统一用 `no`；冗余关联单号用 `order_no`；业务单号用 `biz_no` | 命名本身统一 |
| 生成规则 | `PREFIX + yyyyMMdd + 6 位自增`；采购 CGDD/CGRK/CGTH、销售 XSDD/XSCK/XSTH、库存 QTRK/QCKD/QCDB/QCPD、财务 FKD/SKD | 规则统一 |
| 长度建议 | 采购/销售/库存片段建议 `varchar(64)`；财务片段建议 `varchar(32)` | **跨域不一致**：同为单据号，财务比其他域短一半 |
| 上游夹具 | `_ref/ruoyi-vue-pro/sql/tools/test_convertor.py:164-192` 的 `erp_purchase_in` 夹具为 `no varchar(255)`、`order_no varchar(255)` | **与全部片段的 64/32 建议冲突**，且采购/销售/库存的 `order_no` 也建议 64 |
| 唯一性 | 各 Service 仅 `selectByNo` 应用层查重；片段统一建议 `UNIQUE(no)`，但公开 SQL 无 DDL 可核实 | 需 DDL 落实；逻辑删除下唯一键与 `deleted` 的取舍未统一 |

结论：字段名与生成规则统一，**长度口径不统一且与上游夹具冲突**；建议在拿到官方 DDL 前不要以 32/64 定稿，至少统一为同一长度（夹具指向 255）。

### 1.2 明细表命名

| 域 | 明细表名 | 风格 |
|---|---|---|
| 采购 | `erp_purchase_order_items`、`erp_purchase_in_items`、`erp_purchase_return_items` | 复数 `_items` |
| 销售 | `erp_sale_order_items`、`erp_sale_out_items`、`erp_sale_return_items` | 复数 `_items` |
| 库存 | `erp_stock_in_item`、`erp_stock_out_item`、`erp_stock_move_item`、`erp_stock_check_item` | 单数 `_item` |
| 财务 | `erp_finance_payment_item`、`erp_finance_receipt_item` | 单数 `_item` |

结论：**同一 ERP 模块内 6 张明细表用复数、6 张用单数**，无任何笔记规定统一口径。表名与 DO `@TableName`、Mapper、测试夹具、迁移脚本全部耦合，属于必须在 DDL 前定稿的高代价命名决策。

### 1.3 金额/数量精度

- 所有域统一以 `decimal(24,6)` 作为占位并标 TODO（product、purchase、sale、stock、finance、homestats 一致），这是**当前最统一的类型约定**。
- 但统一只是占位：
  - 服务端金额计算统一 `MoneyUtils` `setScale(2, HALF_UP)`（销售片段引用 `MoneyUtils.java:107-108,141-146`）；
  - 前端金额 `precision: 2`、数量 3 位（`formatNumber.ts:103-104`），部分页面金额展示 `decimals=0`（homestats）；
  - DB 若为 `numeric(24,6)`，则与前端 2 位、服务端 2 位形成 6/2 精度差。
- 上游夹具 `erp_purchase_in` 的金额/数量列全部是 `decimal(24,6)`（`test_convertor.py:173-180`），说明 6 位是上游真实选择，但业务口径仍需确认是否真的需要 6 位。
- `weight` 为 `BigDecimal` 且前端未设 `precision`（product 片段），是唯一没有前端精度约束的数值列。

结论：占位统一、**定稿未统一**。需一次决定：DB scale（2 还是 6）、服务端 scale、前端展示 scale，并在所有片段/DDL 中一致。

### 1.4 金额单位（元 vs 分）——最高风险的字段冲突

财务片段明确记录了三层矛盾：

- 主表 `erp_finance_payment.total_price/discount_price` 注释“元”，`payment_price` 注释“分”（`ErpFinancePaymentDO.java:66-79`）；
- 明细 `erp_finance_payment_item.total_price/payment_price` 注释“分”，而 Service 用明细 `payment_price` 求和赋给主表 `total_price`（`ErpFinancePaymentServiceImpl.java:135-138`）；
- RespVO 的 `paymentPrice` 又写“元”（`ErpFinancePaymentRespVO.java:64-66`）。
- 收款单 `ErpFinanceReceiptDO/ItemDO/RespVO` 存在完全对应的矛盾（`erp-finance.md:215-267,289-291`）。

采购/销售/库存域一律标“元”，财务域内部自相矛盾。这不是文档笔误级别的问题：若按注释落 DDL/接口，前端输入 20.00 元、后端按分存储会放大 100 倍。**必须在 DDL 前统一为“元”或“分”，并同步 DO/RespVO/SaveReqVO/前端 label/示例值**。

### 1.5 状态字段

| 字段 | 取值 | 使用域 | 备注 |
|---|---|---|---|
| `status`（主数据） | `CommonStatusEnum` 0 开启 / 1 关闭 | product、category、unit、supplier、customer、warehouse、account | 字典 `common_status` |
| `status`（单据） | `ErpAuditStatus` 10 未审核 / 20 已审核 | purchase_order/in/return、sale_order/out/return、stock_in/out/move/check、finance_payment/receipt | 字典 `erp_audit_status` |
| `default_status` | Boolean | warehouse、account | 无字典，仅 Service 保证唯一默认 |
| `receipt_status` / `refund_status` / `paymentStatus` | 0 未/1 部分/2 全部 | sale_out、sale_return、purchase_in、purchase_return 的分页筛选 | **前端硬编码，无 dict_type** |
| `bizType` | `ErpBizTypeEnum` 11/12、21/22 | finance_payment_item、finance_receipt_item | 无字典，用枚举 |

结论：**同一个列名 `status` 在不同表承载两套完全不同的枚举（0/1 与 10/20）**。这不是错误（上游即如此），但跨域文档/DDL 注释必须逐表标明，前端也必须按页选对字典；任何“统一 status 字典”的自动化脚本都会误伤。另有三类业务状态（收款/退款/付款进度）**没有字典**，只在前端硬编码 0/1/2，属于字典覆盖缺口（见 §4）。

### 1.6 排序、人员与关联字段类型

| 字段 | 不一致点 | 证据 |
|---|---|---|
| `sort` | `erp_warehouse.sort` 为 `Long`/`bigint`，而 product_category、supplier、customer、account 的 `sort` 为 `Integer`/`int` | `erp-stock.md:31` 等 |
| `financeUserId` | 财务分页入参为 `String`，DO 为 `Long` | `ErpFinancePaymentPageReqVO.java:34`；`ErpFinancePaymentDO.java:52`（receipt 同） |
| `customerId` | `ErpStockMoveSaveReqVO` 有 `customerId`，`ErpStockMoveDO` 无此字段；BeanUtils 静默丢弃且 Service 不校验 | `erp-stock.md` 调拨表 TODO |
| `customerId`（其它出库） | `erp_stock_out.customer_id` 有列，但 DO 注释 `TODO 芋艿：待关联`，无对应客户 DO | `ErpStockOutDO.java:39-41` |
| `account_id` | purchase_in/return 的 SaveReqVO 可空，但 Service 无条件 `validateAccount`；上游夹具却是 `bigint NOT NULL` | `erp-purchase.md:224,282,355,413`；`test_convertor.py:169` |
| `payment_id` / `receipt_id` | 财务明细的父单 ID 允许空未知，逻辑上必须 NOT NULL | `erp-finance.md:161,285` |

结论：`sort`、`financeUserId`、`account_id`、`customerId` 四处存在**类型/可空性/归属不一致**；`account_id` 与上游夹具的 NOT NULL 可直接用于消除 TODO。

### 1.7 时间字段

- 业务时间命名统一：`order_time`、`in_time`、`out_time`、`return_time`、`move_time`、`check_time`、`payment_time`、`receipt_time`，均为 `LocalDateTime`/`datetime`。
- 公共审计时间统一走 BaseDO 的 `create_time/update_time/creator/updater/deleted`。
- 缺口：**单据没有独立的审核时间/审核人字段**，审核信息只能从 `updater/update_time` 推断；`erp_stock_record` 没有业务发生时间，只能用 `create_time` 作为流水时间。是否满足审计要求未在片段中统一说明。

### 1.8 文档注释/复制痕迹（字段级）

以下不影响列名，但会误导 DDL/接口实现：

- `ErpSaleOutItemDO.out_id` 注释指向 `ErpStockOutDO##getId()`（应为 `erp_sale_out.id`）。
- `ErpSaleReturnItemDO.return_id` 注释写成 `ErpSaleReturnDO##getId()`（双 `#`）。
- 财务明细 `id` 注释写“入库项编号”（payment/receipt 均为复制痕迹）。
- `erp_stock_check_item.count` 注释 `stockCount - actualCount`，前端实际 `actualCount - stockCount`，审核按 `count > 0` 走盘盈入库（`ErpStockCheckServiceImpl.java:129-137`）——**只有注释方向相反**，但足以让 DDL 注释/后续实现把盘盈盘亏写反。
- `ErpStockMoveApi.StockMove` 类型用 `outTime/fromWarehouseId`，页面与 DO 用 `moveTime`（前端 API 类型与实际字段不一致）。

### 1.9 前端/后端字段一致性

- **`fileUrl`**：财务付款/收款前端有上传字段，后端 DO/RespVO/SaveReqVO 均无 `fileUrl`，按源码映射无对应列；采购/销售/库存均有 `file_url`。属于财务域独有的前后端字段缺口。
- **`accountId`**：财务前端未标必填，后端 SaveReqVO `@NotNull`。
- 前端状态筛选字段（`paymentStatus/receiptStatus/refundStatus`）属于分页 ReqVO 的派生筛选，不是表列，不应误当列缺失。

### 1.10 MySQL/PG 类型口径

- 片段给出的“MySQL 类型建议”使用 `bigint/tinyint/decimal(24,6)/datetime`；`pg-conventions.md` 要求 PostgreSQL 使用 `int8/int2/numeric/timestamp`。
- 若项目最终落 PG，需要一次全局映射；目前片段没有统一标注“MySQL 建议 / PG 对应类型”，存在照抄 MySQL 类型进 PG 迁移的风险。

---

## 2. 表之间外键/逻辑关联是否双向一致

### 2.1 关系矩阵

| 关系 | 正向字段 | 反向字段/机制 | 一致性判断 |
|---|---|---|---|
| 采购订单→明细 | `erp_purchase_order_items.order_id` | 主单删除按 `order_id`；分页 JOIN | 一致 |
| 采购入库→订单 | `erp_purchase_in.order_id/order_no`；明细 `order_item_id` | 订单 `in_count`、明细 `in_count` 由入库审核汇总回写；`inEnable` 下拉条件 | 一致 |
| 采购退货→订单 | `erp_purchase_return.order_id/order_no`；明细 `order_item_id` | 订单 `return_count`、明细 `return_count` 回写；`returnEnable` | 一致，但退货不直接关联 `purchase_in`（只受 `in_count` 限制） |
| 销售订单→明细 | `erp_sale_order_items.order_id` | 主单删除按 `order_id` | 一致 |
| 销售出库→订单 | `erp_sale_out.order_id/order_no`；明细 `order_item_id` | 订单 `out_count` 回写 | 一致 |
| 销售退货→订单 | `erp_sale_return.order_id/order_no`；明细 `order_item_id` | 订单 `return_count` 回写 | 一致 |
| 库存→仓库/产品 | `erp_stock.product_id/warehouse_id` | 产品删除检查业务明细；仓库删除**不检查** | **单向薄弱** |
| 库存流水→业务单据 | `erp_stock_record.biz_type/biz_id/biz_item_id` | 无反向关联、无外键；单据删除后保留 | 设计如此，但审计口径未定 |
| 收付款→业务单据 | `finance_*_item.biz_type/biz_id/biz_no` | 采购入库 `payment_price`、采购退货 `refund_price`、销售出库 `receipt_price`、销售退货 `refund_price` 按 `(biz_type,biz_id)` SUM 回写 | 业务双向存在，但无唯一键/无父单非空约束 |
| 采购入库/退货→供应商、账户 | `supplier_id`、`account_id` | 供应商/账户删除**不检查**引用 | **单向薄弱** |
| 销售出库/退货→客户、账户 | `customer_id`、`account_id` | 客户/账户删除**不检查**引用 | **单向薄弱** |
| 调拨→仓库/产品 | 明细 `from_warehouse_id/to_warehouse_id/product_id` | 产品删除**未检查调拨项**；仓库删除不检查 | **缺口** |
| 产品→分类/单位 | `category_id/unit_id` | 分类/单位删除会检查产品；但产品创建/更新**不校验**分类/单位存在 | **双向不对称** |

### 2.2 具体问题

1. **`erp_stock(product_id, warehouse_id)` 无唯一约束**：Mapper 用 `selectOne`，Service 在不存在时自动插入；并发可能产生重复库存行。片段标“强烈建议唯一”，但未最终定稿。
2. **主数据删除引用检查不对称**：
   - product 删除检查采购订单/入库/退货、销售订单/出库/退货、其它入库/出库/盘点明细，**独缺调拨项**，也不检查 `erp_stock` 与 `erp_stock_record`；
   - category/unit 删除有检查；
   - warehouse、supplier、customer、account 删除**只校验自身存在**，不检查任何引用（`ErpWarehouseServiceImpl.java:73-78`、`ErpSupplierServiceImpl.java:49-54`、`ErpCustomerServiceImpl.java:52-57`、`ErpAccountServiceImpl.java:67-72`）。
3. **仓库删除可留下悬空引用**：`erp_stock`、各类单据明细的 `warehouse_id` 都指向仓库，但删除不拦截。
4. **财务明细父单可空**：`payment_id`/`receipt_id` 未声明 NOT NULL；且 `(payment_id, biz_type, biz_id)`、`(receipt_id, biz_type, biz_id)` 无唯一键，前端可重复添加同一业务单据，后端也不去重。
5. **财务回写只校验对手方**：付款明细只校验供应商与采购入库/退货一致，收款只校验客户与销售出库/退货一致；`biz_type` 与目标表（入库/退货）的匹配、单据是否已审核等约束分散在采购/销售 Service 中，跨域调用链上无统一校验说明。
6. **`erp_stock_out.customer_id` 无关联 DO**（`TODO 芋艿：待关联`），但 Service 又调用 `validateCustomer`，实际上要求该字段非空且存在；前后矛盾。
7. **`ErpStockMoveSaveReqVO.customerId` 是幽灵字段**：不在 DO、不落库、不校验，属于跨表关系定义污染。
8. **订单累计数量列默认值不一致**：采购订单 `in_count/return_count` 明确默认 0；销售订单 `out_count/return_count` 创建时未赋值且 DB 默认未知，反审核 `compareTo` 无 null 兜底（NPE 风险）。
9. **退货不直接关联入库单**：`purchase_return` 只关联 `purchase_order`，退款关系通过 finance `biz_type=12` 指向退货单；如果业务需要“按入库单退货”，当前模型不支撑。销售退货同理。这一点片段未明确是设计决策还是缺失。

---

## 3. 权限串是否统一、是否有接口无权限、前端是否用了不存在的权限

### 3.1 前缀与总量

- 后端 112 个 `@PreAuthorize` 权限串全部为 `erp:<资源>:<动作>`：
  - 资源：`product`、`product-category`、`product-unit`、`supplier`、`purchase-order`、`purchase-in`、`purchase-return`、`customer`、`sale-order`、`sale-out`、`sale-return`、`warehouse`、`stock`、`stock-record`、`stock-in`、`stock-out`、`stock-move`、`stock-check`、`account`、`finance-payment`、`finance-receipt`、`statistics`；
  - 动作：`query/create/update/delete/export/update-status`。
- 与公开种子对比：后端 112 个 = 种子 112 个，**双向差集为空**。
- 前端 22 个页面共使用 102 个不同权限串，全部存在于种子，**没有使用不存在的权限**。
- 菜单权限与按钮权限无重复：112 个菜单行持有 112 个不同权限串，无重复行。

结论：**前缀、命名、动作集三者统一，且前后端/种子三方闭合**。这是本次审查最干净的一项。

### 3.2 有接口但没有权限串的端点（10 个）

| Controller | 方法 | 路径 | 判断 |
|---|---|---|---|
| `ErpStockController` | `getStockCount` | `GET /erp/stock/get-count` | **应加 `erp:stock:query`**；该接口被其它入库/出库/调拨/盘点/采购订单明细页广泛调用，当前任何登录用户可读任意产品库存 |
| `ErpWarehouseController` | `updateWarehouseDefaultStatus` | `PUT /erp/warehouse/update-default-status` | **应加 `erp:warehouse:update`**；写操作无权限 |
| `ErpWarehouseController` | `getWarehouseSimpleList` | `GET /erp/warehouse/simple-list` | 下拉用途，可考虑保持匿名/登录态，但需明确 |
| `ErpAccountController` | `updateAccountDefaultStatus` | `PUT /erp/account/update-default-status` | **应加 `erp:account:update`**；写操作无权限 |
| `ErpAccountController` | `getWarehouseSimpleList` | `GET /erp/account/simple-list` | 下拉用途；方法名是从仓库复制的（应为 `getAccountSimpleList`），且无权限 |
| `ErpProductController` | `getProductSimpleList` | `GET /erp/product/simple-list` | 下拉用途，当前无权限 |
| `ErpProductCategoryController` | `getProductCategorySimpleList` | `GET /erp/product-category/simple-list` | 下拉用途，当前无权限 |
| `ErpProductUnitController` | `getProductUnitSimpleList` | `GET /erp/product-unit/simple-list` | 下拉用途，当前无权限 |
| `ErpSupplierController` | `getSupplierSimpleList` | `GET /erp/supplier/simple-list` | 下拉用途，当前无权限 |
| `ErpCustomerController` | `getCustomerSimpleList` | `GET /erp/customer/simple-list` | 下拉用途，当前无权限 |

分类判断：
- **真实权限洞（建议必须修）**：`stock/get-count`、`warehouse/update-default-status`、`account/update-default-status`。
- **设计取舍（建议明确）**：7 个 `simple-list`。它们服务于所有单据页的下拉框，若加 `query` 权限会让采购角色必须额外拥有产品/分类/单位/供应商/客户/仓库/账户的查询按钮权限，可能反而制造 403；但当前“任何登录用户可枚举主数据”是否接受，需在权限设计中显式决策。
- 另：`account/update-default-status` 的 Swagger `@Parameters` 声明参数名 `status`，实际参数为 `defaultStatus`，接口文档与实际请求不一致（`ErpAccountController.java:57-67`；仓库同）。

### 3.3 跨模块权限依赖（前端能打开页面但取数 403 的风险）

前端选择器/明细表格大量跨域调用分页接口，这些接口都有独立 `@PreAuthorize`：

| 调用方页面 | 被调接口 | 需要的权限 | 片段是否已记录 |
|---|---|---|---|
| 采购入库、采购退货的订单选择器 | `GET /erp/purchase-order/page` | `erp:purchase-order:query` | 采购片段已记录（`:147,277,408`） |
| 销售出库、销售退货的订单选择器 | `GET /erp/sale-order/page` | `erp:sale-order:query` | 销售片段已记录（`:292,428`） |
| 销售出库、销售退货明细查库存 | `GET /erp/stock/get` | `erp:stock:query` | 销售片段已记录（`:292,428`） |
| 采购入库、采购退货明细查库存 | `GET /erp/stock/get` | `erp:stock:query` | **未记录**；采购片段写“无独立权限；随父页面”（`:276,334,407,466`） |
| 库存入库/出库/调拨/盘点明细查库存 | `GET /erp/stock/get` | `erp:stock:query` | **未记录**；库存片段权限列只写 `erp:stock-in:*` 等 |
| 财务付款明细选采购入库/退货 | `GET /erp/purchase-in/page`、`GET /erp/purchase-return/page` | `erp:purchase-in:query`、`erp:purchase-return:query` | **完全未记录**；财务片段写“继承列表页菜单 721/728” |
| 财务收款明细选销售出库/退货 | `GET /erp/sale-out/page`、`GET /erp/sale-return/page` | `erp:sale-out:query`、`erp:sale-return:query` | **完全未记录**；财务片段写“继承列表页菜单 728” |
| 各类单据下拉主数据 | `/erp/product|supplier|customer|warehouse|account/simple-list` | 当前无权限 | 与 §3.2 的 simple-list 决策绑定 |

结论：**权限串本身统一，但“页面权限集合”在跨域场景下不闭合**。最严重的是财务域：只给 `erp:finance-payment:*` / `erp:finance-receipt:*` 的角色，打开付款/收款表单后无法加载采购入库/销售出库选择列表。库存/采购域的 `erp:stock:query` 漏记同类。建议在权限矩阵中把“页面自身权限 + 跨模块查询权限”显式列出，并在角色分配时一并授予。

### 3.4 其他权限事实

- 超级管理员 `super_admin` 绕过 `@PreAuthorize`，且 `getPermissionInfo` 会展开全部菜单；因此公开种子 `role_menu` 无 ERP 分配时，admin 仍可看到并使用 ERP，但**普通角色完全看不到**（详见 §6）。
- 前端有 10 个查询权限（`erp:product:query`、`erp:product-category:query`、`erp:product-unit:query`、`erp:supplier:query`、`erp:customer:query`、`erp:warehouse:query`、`erp:stock:query`、`erp:stock-record:query`、`erp:account:query`、`erp:statistics:query`）未作为按钮权限被前端引用；其中前 9 个仍被 page/get 接口强制要求，角色分配时不能漏授，`erp:statistics:query` 是菜单级权限。
- 菜单 `736 ERP 首页` 把权限串放在 type=2 菜单上（而非按钮），与其它页面“菜单无权限、按钮有权限”的模式不同；功能可用，但权限分配 UI 中容易漏勾。

---

## 4. 字典类型是否重复/冲突、前后端是否一一对应

### 4.1 一一对应关系（干净）

| 后端字典类型 | 种子 id | 值 | 前端 `DICT_TYPE` | 使用页面 |
|---|---|---|---|---|
| `erp_audit_status` | 78 | 10 未审核 / 20 已审核 | `ERP_AUDIT_STATUS` | 采购订单/入库/退货、销售订单/出库/退货、库存四类单据、财务付款/收款 |
| `erp_stock_record_biz_type` | 77 | 10–81 共 22 个值（11/21/31/33/41/43/51/61/71/81 为作废态） | `ERP_STOCK_RECORD_BIZ_TYPE` | 库存明细页 |
| `common_status` | 5 | 0 开启 / 1 关闭 | `COMMON_STATUS` | 产品/分类/单位、供应商、客户、仓库、结算账户 |

- 前端 `frontend/packages/constants/src/dict-enum.ts:130-132` 正好定义 `ERP_AUDIT_STATUS`、`ERP_STOCK_RECORD_BIZ_TYPE`；加上共享 `COMMON_STATUS`，与后端 `DictTypeConstants`、种子三处**一一对应，无多余、无缺失、无重复**。
- 后端 `_ref/.../erp/enums/DictTypeConstants.java` 也正好定义 `AUDIT_STATUS`、`STOCK_RECORD_BIZ_TYPE` 两个常量。
- `erp_stock_record_biz_type` 的 50–81（销售出库/退货、采购入库/退货）虽然库存片段不写入，但采购/销售 Service 会写（`ErpSaleOutServiceImpl.java:188`、`ErpPurchaseInServiceImpl.java:195`、`ErpPurchaseReturnServiceImpl.java:176`、`ErpSaleReturnServiceImpl.java:188`），**不能按“库存域字典”裁剪**。
- `erp_audit_status` 只有 10/20，没有草稿/审核不通过；所有单据状态机统一，无冲突。

### 4.2 字典缺口

| 业务状态 | 当前实现 | 缺口 |
|---|---|---|
| 采购入库付款进度 | `ErpPurchaseInPageReqVO.paymentStatus` 0/1/2；前端 `purchase/in` 选择器硬编码“未付款/部分付款/全部付款” | 无 dict_type，无统一标签 |
| 采购退货退款进度 | `refundStatus` 0/1/2；前端硬编码“未退款/部分退款/全部退款” | 同上 |
| 销售出库收款进度 | `ErpSaleOutPageReqVO.receiptStatus` 0/1/2；前端硬编码 | 同上（`erp-sale.md:299`） |
| 销售退货退款进度 | `ErpSaleReturnPageReqVO.refundStatus` 0/1/2；前端硬编码 | 同上（`erp-sale.md:435`） |
| 财务付款/收款“状态”列 | 使用 `erp_audit_status`（10/20） | 与业务上的“付款/收款进度”不是同一概念，页面同时出现两个 status 语义，易混淆 |

结论：**已有字典无重复/冲突，前后端严格一一对应**；但“收/付/退进度”四类 0/1/2 状态缺字典，且与 `erp_audit_status` 语义并存，建议新增一个 `erp_finance_status`（或按域拆分）并同步前端 `DICT_TYPE`、种子（dict_type id 可用 700–799，data id 可用 3100–3199，见 §6）。

### 4.3 字典值/标签一致性

- `common_status` 0=开启、1=关闭，与 `CommonStatusEnum`、前端 `biz-system-enum.ts`、种子 `system_dict_data` id 16/17 一致。
- `erp_audit_status` 10/20 与 `ErpAuditStatus.java:20-21`、种子 323/324 一致。
- `erp_stock_record_biz_type` 10–81 与 `ErpStockRecordBizTypeEnum`、种子 319–340 逐值一致（含“作废”标签与 `danger` 颜色）。
- 片段中引用的 `SQL:864-885` 是**行号**，不是 dict_data id；实际 ERP 字典数据 id 为 319–340，引用时不要混淆。

---

## 5. 菜单 component 是否命中真实文件、是否存在页面无菜单/菜单无页面

### 5.1 命中情况

- 22 个 ERP 页面菜单（type=2）的 `component` 全部命中 `frontend/apps/web-antd/src/views/erp` 下的真实 `index.vue`：

| 菜单 id | component | 真实文件 |
|---|---|---|
| 599 | `erp/product/product/index` | `product/product/index.vue` |
| 605 | `erp/product/category/index` | `product/category/index.vue` |
| 611 | `erp/product/unit/index` | `product/unit/index.vue` |
| 618 | `erp/stock/warehouse/index` | `stock/warehouse/index.vue` |
| 624 | `erp/stock/stock/index` | `stock/stock/index.vue` |
| 627 | `erp/stock/record/index` | `stock/record/index.vue` |
| 630 | `erp/stock/in/index` | `stock/in/index.vue` |
| 644 | `erp/stock/out/index` | `stock/out/index.vue` |
| 658 | `erp/stock/move/index` | `stock/move/index.vue` |
| 665 | `erp/stock/check/index` | `stock/check/index.vue` |
| 637 | `erp/purchase/supplier/index` | `purchase/supplier/index.vue` |
| 700 | `erp/purchase/order/index` | `purchase/order/index.vue` |
| 707 | `erp/purchase/in/index` | `purchase/in/index.vue` |
| 714 | `erp/purchase/return/index` | `purchase/return/index.vue` |
| 652 | `erp/sale/customer/index` | `sale/customer/index.vue` |
| 672 | `erp/sale/order/index` | `sale/order/index.vue` |
| 686 | `erp/sale/out/index` | `sale/out/index.vue` |
| 693 | `erp/sale/return/index` | `sale/return/index.vue` |
| 680 | `erp/finance/account/index` | `finance/account/index.vue` |
| 721 | `erp/finance/payment/index` | `finance/payment/index.vue` |
| 728 | `erp/finance/receipt/index` | `finance/receipt/index.vue` |
| 736 | `erp/home/index.vue` | `home/index.vue` |

- 反向：22 个 `index.vue` 全部有对应页面菜单，**无页面无菜单、无菜单无页面**。
- 一级菜单 597/598/617/636/651/679 与 type=1 目录 `component` 为空，符合后端路由约定；`modules/*.vue` 为页面子组件，不需要菜单。
- 任务给出的 `erp/homestats` 关键词在种子无命中；实际首页菜单是 `736 erp/home/index.vue`（`erp-homestats.md:7` 已说明）。

### 5.2 形式不一致

1. **`.vue` 后缀不统一**：736 的 component 为 `erp/home/index.vue`（带后缀），其余 21 个不带。两者都能被 `import.meta.glob('../views/**/*.vue')` + `normalizeViewPath` 解析，但属于同一菜单表内的书写风格不一致，建议统一为不带后缀。
2. **5 个页面缺少 `defineOptions({ name })`**，但菜单 `component_name` 有值且 `keep_alive=1`：

| 页面 | 菜单 component_name | `defineOptions` |
|---|---|---|
| `product/product/index.vue` | `ErpProduct` | 缺失 |
| `product/category/index.vue` | `ErpProductCategory` | 缺失 |
| `product/unit/index.vue` | `ErpProductUnit` | 缺失 |
| `sale/customer/index.vue` | `ErpCustomer` | 缺失 |
| `finance/account/index.vue` | `ErpAccount` | 缺失 |

其余 17 个页面均有 `defineOptions`，且 name 与菜单 `component_name` 完全一致（`ErpFinancePayment`、`ErpFinanceReceipt`、`ErpHome`、`ErpPurchaseIn/Order/Return/Supplier`、`ErpSaleOrder/Out/Return`、`ErpStockCheck/In/Move/Out/Record/Stock`、`ErpWarehouse`）。按 `frontend-platform.md` 的 keep-alive 规则，缺少 `defineOptions` 的 5 个页面在 keep-alive/路由缓存上可能与菜单期望不一致，需运行时验证。

3. **`component_name` 与页面文件名的映射依赖约定**：菜单 `component_name` 是 keep-alive 的 route name；上述 5 个缺口是唯一风险点，其余无冲突。

---

## 6. 与公开 SQL 种子的冲突/重复

### 6.1 已经存在、不要重复插入的内容

- **ERP 菜单**：`backend/sql/mysql/ruoyi-vue-pro.sql` line 3825–3964 已有 139 条（597–736，其中 735 是 CRM 的“待办事项”，不属于 ERP）。`postgresql/ruoyi-vue-pro.sql` 同样包含 ERP 菜单；`_ref/ruoyi-vue-pro/sql/mysql/ruoyi-vue-pro.sql` 也有同一块（line 3838–3977，行号整体偏移 13 行）。**任何新种子/迁移都不得重复插入这 139 条**。
- **ERP 权限**：两个种子均有 112 个 `erp:*` 权限串，与后端 112 个完全一致；不要新增同义权限或改名。
- **ERP 字典类型**：`system_dict_type` id=77 `erp_stock_record_biz_type`、id=78 `erp_audit_status` 已存在。
- **ERP 字典数据**：`system_dict_data` id=319–340 已存在（22 条，10–81 全部值）；`common_status` 使用既有 id=16/17、dict_type id=5。不要按片段里的 `SQL:864-885`（行号）误当 id 重新插入。
- **角色-菜单**：`system_role_menu` 中 ERP 菜单（597–736）**0 条**，role 1/2 均未分配。超级管理员可绕过并展开全部菜单，但普通角色打开 ERP 会看不到菜单/按钮。若目标用户不是 super_admin，这是 UAT 阻塞项，必须新增 role_menu（新分配 id 可参考 seed-sql 的 13000–13999）。
- **`system_menu` 与 `system_dict_type` 的 id 数值重叠**：`system_menu` 600–616 是 ERP 按钮，`system_dict_type` 600–627 是 EAM/CMS 字典；分属不同表，**不是数据冲突**，但按 id 范围做批量删除/合并的脚本必须分表处理。

### 6.2 公开 SQL 没有、必须自建的内容

- **ERP 业务表 DDL**：MySQL/PG 两个种子 `CREATE TABLE erp_*` 计数均为 0；`backend/` 与 `_ref/` 的 `*.sql` 也无 ERP 建表。`tests.md` 将其列为 P0：没有 DDL 无法做 MySQL 冒烟，也无法补 H2 `create_tables.sql`。
- **workbench 业务表 DDL**：同样不存在。

### 6.3 上游夹具与片段建议的冲突（重要）

`_ref/ruoyi-vue-pro/sql/tools/test_convertor.py:164-192` 的 `erp_purchase_in` 夹具是目前唯一接近真实 DDL 的证据，与片段建议存在以下冲突：

| 项 | 夹具（上游） | 片段建议 | 处理 |
|---|---|---|---|
| `no` | `varchar(255)` | `varchar(64)`（采购/销售/库存）、`varchar(32)`（财务） | **以夹具为准或统一 255**；至少不要按 32/64 定稿 |
| `order_no` | `varchar(255)` | `varchar(64)` | 同上 |
| `account_id` | `bigint NOT NULL` | "VO 可空，Service 无条件校验，DB 是否 NOT NULL 待确认" | **夹具已给出答案：NOT NULL**；保存 VO 仍建议 `@NotNull` |
| `remark` | `varchar(1024)` | `varchar(500)` | 片段建议偏短，存在截断风险 |
| `file_url` | `varchar(512)` | `varchar(512)` | 一致 |
| `payment_price`/`other_price` | `decimal(24,6) NOT NULL DEFAULT 0.000000` | 默认值未知 | 可直接采用默认 0，消除 NPE TODO |
| `total_count`/`total_price` | `decimal(24,6) NOT NULL` | 精度 TODO | 夹具支持 `decimal(24,6)` |
| `tenant_id` | `bigint NOT NULL DEFAULT 0` | 按 D-003 不建 | **有意冲突**：若直接复制上游 DDL 会带回 `tenant_id`；必须按 D-003 删除 |
| `UNIQUE no` / `idx_order_id` | 已存在 | 建议 `UNIQUE(no)`、`INDEX(order_id)` | 一致，可作为既有索引的确认 |

结论：**夹具既解决了 3 个 TODO（account_id NOT NULL、默认 0、decimal(24,6)），又否定了 2 个长度建议（no/order_no、remark），并提醒 tenant_id 不能照抄**。在拿到正式 DDL 前，应以夹具为最高优先级证据。

### 6.4 菜单/字典 id 规划冲突

- `seed-sql.md` 建议新 workbench 菜单用 **26000–26999**、role_menu 用 **13000–13999**、dict_type 用 **700–799**、dict_data 用 **3100–3199**、role id 从 **214** 起。
- `pg-conventions.md:86` 建议工作台根菜单 id **从 30000 起**（因为 PG 快照没有 MySQL 的 22429 根菜单）。
- 两个笔记的建议不一致；若同时落地 MySQL/PG，需先定一个跨库不冲突的区间（26000–26999 与 30000 都可行，但不能两套并存）。
- MySQL 种子的 `22429 /workbench` 是 EAM 员工自助根（`seed-sql.md:378-412`），不是通用工作台；不要改名复用。
- ERP 菜单 597–736 内夹着 CRM 735；不要按“597–736 全是 ERP”做整段过滤。

### 6.5 行号引用问题（低）

- 片段大量引用 `SQL:xxxx` 行号；backend MySQL 中 ERP 菜单块为 3825–3964，`_ref` 主仓为 3838–3977，PG 快照行号不同。片段行号只对 backend MySQL 快照成立，跨 checkout 使用时必须重新定位；建议后续改为引用 `system_menu.id` 或 `system_dict_data.id` 而非行号。

---

## 7. 全部 TODO 汇总（按阻塞程度排序）

> 仅汇总片段/笔记中已经出现的 TODO 与本次审查新增的跨域冲突；不修改片段。P0 = 阻塞 DDL/构建/启动/UAT；P1 = 影响正确性/权限/数据一致性；P2 = 体验/维护性/待业务确认。

### P0（阻塞）

| # | 事项 | 来源/证据 |
|---|---|---|
| P0-1 | **ERP 业务表 DDL 完全缺失**：两个 checkout、MySQL/PG 种子均无 `CREATE TABLE erp_*`；无 DDL 无法建库、无法写 H2 `create_tables.sql`、无法冒烟 | `tests.md:174-175,433`；本次复核两个种子计数为 0 |
| P0-2 | **backend 缺 ERP 模块、test starter 及 dependencyManagement**：`backend/pom.xml:25` ERP module 注释、`yudao-module-erp` 目录不存在、`yudao-spring-boot-starter-test` 不存在；当前 0 个 ERP 测试可运行 | `tests.md:130-146,434` |
| P0-3 | **片段与上游夹具的 DDL 口径冲突**：`no/order_no` 长度 255 vs 64/32、`remark` 1024 vs 500、`account_id` NOT NULL vs 可空、`tenant_id` 保留 vs D-003 删除；不解决会写出错误 DDL | §6.3；`test_convertor.py:164-192` |
| P0-4 | **财务金额单位元/分矛盾**：主表/明细/RespVO 三处注释与 Service 求和方向不一致，可能导致 100 倍金额错误 | `erp-finance.md:143,267,365,392` |
| P0-5 | **库存 `(product_id, warehouse_id)` 无唯一键 + `selectOne` 自动插入**：并发可产生重复库存行，后续汇总错乱 | `erp-stock.md:99,126,235` |
| P0-6 | **单据/账户/主数据唯一性未落库**：所有 `no` 仅应用层 `selectByNo`；`erp_account.no`、product `bar_code/name`、supplier/customer/warehouse `name` 无唯一约束；逻辑删除与唯一键策略未定 | product/purchase/sale/finance 片段 TODO |
| P0-7 | **引用完整性缺口**：warehouse/supplier/customer/account 删除不检查引用；product 删除漏调拨项、不检查 `erp_stock`/`erp_stock_record`；product 创建不校验 category/unit 存在 | §2.2；`ErpProductServiceImpl.java:103-130`、各 Service 删除方法 |
| P0-8 | **种子未给任何角色分配 ERP 菜单**：`system_role_menu` 597–736 为 0，普通角色不可见；super_admin 可绕过但不能作为生产角色 | `seed-sql.md:276-282` |
| P0-9 | **权限洞与跨模块权限不闭合**：`stock/get-count`、warehouse/account `update-default-status` 无 `@PreAuthorize`；财务选采购入库/销售出库、采购/库存明细查库存所需跨模块 query 权限未记录/未授予，运行时会 403 | §3.2、§3.3 |

### P1（正确性/权限/数据一致性）

| # | 事项 | 来源/证据 |
|---|---|---|
| P1-1 | 金额/数量精度未定：DB `decimal(24,6)` vs 服务端 `setScale(2)` vs 前端 precision 2/3 vs 首页 `decimals=0` | 六个片段 TODO；`MoneyUtils.java:107-108`；`formatNumber.ts:103-104` |
| P1-2 | 财务 `fileUrl` 前端有、后端无列；`financeUserId` String vs Long；前端 `accountId` 非必填 vs 后端 `@NotNull` | `erp-finance.md:144,268,367,394,370,397` |
| P1-3 | 未初始化/默认值/空指针：sale_out `receipt_price`、sale_return `refund_price`、sale_order `out_count/return_count`、purchase_return `refund_price` 创建时未赋值；`other_price` 加法无 null 兜底；反审核 `compareTo` 无 null 兜底 | `erp-sale.md:163,298,434`；`erp-purchase.md:282,413` |
| P1-4 | 复制粘贴类缺陷：采购退货 `refundEnable` 用 `ErpPurchaseInDO::getStatus`；销售退货用 `ErpSaleOutDO::getStatus`；库存盘点 Controller/Swagger 全文写“调拨单/出库单”；账户 `getWarehouseSimpleList`；财务明细 `id` 注释“入库项编号”；sale_out_item `out_id` 注释指向 `ErpStockOutDO##`；sale_return_item `return_id` 双 `##`；`ErpStockMove*` 错误码与 `ErpStockOut*` 完全重复 | `erp-purchase.md:95`；`erp-sale.md:198,210`；`erp-stock.md:297,318-319,328`；`backend-platform.md` 错误码冲突 |
| P1-5 | 校验缺口：`ErpPurchaseOrderSaveReqVO.items`、`ErpPurchaseReturnSaveReqVO.items` 缺 `@Valid`；采购入库 `count > 0`、采购退货无 `@DecimalMin`、盘点 count 完全由前端传入且无服务端一致性校验；财务审核不校验 status ∈ {10,20} | purchase/sale/finance 片段 TODO |
| P1-6 | 字典缺口：收/付/退进度 0/1/2 无 dict_type，前端硬编码；与 `erp_audit_status` 语义并存 | §4.2；`erp-sale.md:299,435`；`erp-finance.md:189,313` |
| P1-7 | keep-alive 风险：5 个页面缺 `defineOptions`，但菜单 `component_name` + `keep_alive=1` | §5.2；`erp-finance.md:355` |
| P1-8 | 统计口径：首页/图表重复请求 summary 6 次；`count` 无 `@Min/@Max`；`time-summary` endTime 为当月最后一纳秒且 SQL 用 `<`，该纳秒记录被排除；前端金额 `decimals=0` 舍去分位 | `erp-homestats.md:105-112` |
| P1-9 | `tenant_id` 处理：上游 DDL 含 `tenant_id`，本项目 D-003 不建；统计 XML 用 `${...}` 文本替换，需确认安全性与租户关闭时的行为 | `erp-homestats.md:22,31,106-107`；`pg-conventions.md` D-003 |
| P1-10 | 售后/采购退货与入库单无直接关联：退货只挂订单，退款通过 finance `biz_type=12/22` 指向退货单；若业务要求“按入库/出库单退货”，模型不支撑 | §2.2 第 9 条 |

### P2（体验/维护性/待业务确认）

| # | 事项 | 来源/证据 |
|---|---|---|
| P2-1 | 索引建议跨域重复：homestats 的 4 条 `(status, 业务时间, total_price)` 与采购/销售片段的单列索引应合并去重，不能叠加 | `erp-homestats.md:64,111` |
| P2-2 | `order_no` 前端输入 + 后端两侧 `LIKE`，普通索引无法命中 | `erp-sale.md:171` |
| P2-3 | 产品分类/单位创建不校验存在；产品名称/条码无唯一校验；分类 `code`、供应商/客户/仓库/账户名称唯一性待业务确认 | product/purchase/sale/stock/finance TODO |
| P2-4 | 产品单位无 `sort` 字段；产品分页无 `status/bar_code` 条件；`erp_warehouse.default_status` 无唯一约束且 `selectOne` | `erp-product.md:23,5`；`erp-stock.md:224-225` |
| P2-5 | 库存流水 `total_count` 基于更新前读值，并发快照可能不准；负库存开关硬编码 false；流水只读、无归档策略 | `erp-stock.md:236-237,246-248` |
| P2-6 | 其它出库 `customer_id` 无关联 DO（TODO 芋艿）；调拨 VO 幽灵 `customerId`；调拨前端 API 类型用 `outTime/fromWarehouseId` | `erp-stock.md:277,296,298` |
| P2-7 | 财务明细分页/表单去重：`(payment_id,biz_type,biz_id)`、`(receipt_id,biz_type,biz_id)` 无唯一键，前端可重复 push；`paidPrice/receiptedPrice` 只透传不校验 | `erp-finance.md:147,202,271,326,381,408` |
| P2-8 | 账户/仓库 `update-default-status` Swagger 参数名 `status` 与实际 `defaultStatus` 不一致 | `erp-finance.md:353`；`ErpWarehouseController.java:57-66` |
| P2-9 | 明细表单复数、`.vue` 后缀、`sort` 的 Long/Integer 等命名/类型统一 | §1.2、§1.6、§5.2 |
| P2-10 | MySQL 类型建议未给 PG 映射（`bigint→int8`、`tinyint→int2`、`decimal→numeric`、`datetime→timestamp`） | §1.10；`pg-conventions.md` |
| P2-11 | 工作台菜单 id 规划两套建议（26000–26999 vs ≥30000）；MySQL/PG 的 workbench 根菜单不一致 | `seed-sql.md:330,466`；`pg-conventions.md:86` |
| P2-12 | 测试覆盖仅 19 个 Mockito 用例，只覆盖金额/数量回写；无 create/update/audit/库存/单号/HTTP 冒烟 | `tests.md:81-83,436` |
| P2-13 | 单据无审核时间/审核人字段；`erp_stock_record` 无业务发生时间，仅 `create_time` | §1.7 |

---

## 8. 建议的统一口径（仅建议，未改片段）

1. **单号**：所有单据 `no`、冗余 `order_no` 统一长度；以上游夹具 255 为基线，财务不要单独用 32。
2. **明细表名**：全部统一为 `_item` 或全部 `_items`；考虑与上游 ERP 官方 DDL 对齐（上游为 `_items` 的采购/销售已存在，库存/财务若新建可向上游确认）。
3. **金额**：所有域统一“元”或“分”，并在 DO/RespVO/前端 label/示例值/DDL 注释四处一致；`decimal(24,6)` 若保留，前端与 Service 的 scale 必须显式约定。
4. **状态**：`status` 在 DDL 注释中逐表标注枚举（`common_status` 或 `erp_audit_status`）；收/付/退进度新增独立字典，不要复用 `erp_audit_status`。
5. **权限**：保留 `erp:<资源>:<动作>` 前缀；给 `stock/get-count`、warehouse/account `update-default-status` 补权限；在权限矩阵中为财务/采购/库存页面显式列出跨模块 query 权限（`purchase-in:query`、`purchase-return:query`、`sale-out:query`、`sale-return:query`、`stock:query`、`sale-order:query`、`purchase-order:query`）。
6. **引用完整性**：至少为 `erp_stock(product_id, warehouse_id)`、各单据 `no`、财务 `(parent_id,biz_type,biz_id)` 建唯一键；主数据删除统一做引用检查（warehouse/supplier/customer/account），product 删除补调拨项与 `erp_stock`/`erp_stock_record`。
7. **种子**：ERP 菜单/权限/字典已存在，新增只做“增量”；role_menu 必须补普通角色；工作台 id 区间先定 26000–26999 或 ≥30000 之一；dict_type 700–799、dict_data 3100–3199、role 214+ 为可用区间。
8. **DDL 证据优先级**：官方生产 DDL > `test_convertor.py` 夹具 > 片段推测。夹具已确认 `account_id NOT NULL`、默认 0、`decimal(24,6)`、`no varchar(255)`；在正式 DDL 到手前按夹具执行，不要按片段的 32/64/可空猜测。

---

## 附录：本次复核的关键计数与命令口径

- 页面菜单：解析 `system_menu` 中 `parent_id` 属于 597 树的 type=2 行，共 22 个；`find frontend/apps/web-antd/src/views/erp -name index.vue` 共 22 个。
- 权限：后端 `hasPermission\('(erp:[^']+)'\)` 去重 112；种子 `'(erp:[a-z-]+:[a-z-]+)'` 去重 112；前端 views 下 `erp:[a-z-]+:[a-z-]+` 去重 102；三个集合差集为空。
- Controller 无权限：对每个 `@Get/Post/Put/DeleteMapping` 向后 700 字符内查找 `@PreAuthorize`，得到 10 个方法（7 simple-list + 2 update-default-status + 1 stock/get-count）。
- 字典：`system_dict_type` 中 `type LIKE 'erp_%'` 仅 77/78；`system_dict_data` 中 ERP 行 id 319–340；前端 `DICT_TYPE` ERP 项 2 个。
- 角色菜单：`system_role_menu` 中 `menu_id BETWEEN 597 AND 736` 计数 0。
- DDL：两个种子 `grep -c "CREATE TABLE.*erp_"` 均为 0。
