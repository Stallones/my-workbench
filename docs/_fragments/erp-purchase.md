# ERP「采购」域 schema 片段

公共字段见 schema map §0（create_time / update_time / creator / updater / deleted；`BaseDO.java:29-54`，`deleted` 带 `@TableLogic`）。

> 路径缩写：`P = _ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp`；`F = frontend/apps/web-antd/src`；`SQL = backend/sql/mysql/ruoyi-vue-pro.sql`。
>
> 文件缩写：`BaseDO.java = _ref/ruoyi-vue-pro/yudao-framework/yudao-spring-boot-starter-mybatis/src/main/java/cn/iocoder/yudao/framework/mybatis/core/dataobject/BaseDO.java`；DO 位于 `P/dal/dataobject/purchase/`，Mapper 位于 `P/dal/mysql/purchase/`，Controller 位于 `P/controller/admin/purchase/`，Service 位于 `P/service/purchase/`，VO 位于 `P/controller/admin/purchase/vo/**`。
>
> 核对说明：
> - 7 张表名均与源码 `@TableName` 一致，无偏差：`erp_supplier`（`ErpSupplierDO.java:16`）、`erp_purchase_order`（`ErpPurchaseOrderDO.java:18`）、`erp_purchase_order_items`（`ErpPurchaseOrderItemDO.java:17`，复数 `items`）、`erp_purchase_in`（`ErpPurchaseInDO.java:18`）、`erp_purchase_in_items`（`ErpPurchaseInItemDO.java:18`，复数 `items`）、`erp_purchase_return`（`ErpPurchaseReturnDO.java:18`）、`erp_purchase_return_items`（`ErpPurchaseReturnItemDO.java:18`，复数 `items`）。
> - 公开 SQL 未收录任何 `erp_*` 建表 DDL（`CREATE TABLE erp_*` 计数为 0）；因此“允许空 / 默认 / varchar 长度 / 既有索引”无法从 DDL 核对，下表按 SaveReqVO 校验、Service 赋值与前端表单推断，最终以实际上线 DDL 为准。
> - 7 个 DO 均 `extends BaseDO`；本域全部关联为逻辑关联，源码无外键、无 Mapper XML、无 `@Select/@Insert/@Update/@Delete`。
> - 金额与数量列源码均未声明精度；统一暂写 `decimal(24,6)` 并标 TODO，不得当作已确认事实。`varchar(n)` 的 n 均为建议值（源码未约束长度）。
> - 侦察清单字段行号与源码一致（本片段逐文件复核 DO、Controller、Mapper、前端 data.ts、api URL 与公开 SQL）。
> - 菜单权限（type=3）在公开 SQL 中全部已存在；页面菜单（type=2）permission 为空，但页面加载调用 page 接口强制要求对应 `:query` 权限。

## 表 erp_supplier（供应商）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/purchase/ErpSupplierDO.java:16-89`；Mapper `P/dal/mysql/purchase/ErpSupplierMapper.java:20-30`；Controller `P/controller/admin/purchase/ErpSupplierController.java:34-100`；前端 `F/views/erp/purchase/supplier/data.ts:180-234`、`F/views/erp/purchase/supplier/index.vue:60-83`、`F/api/erp/purchase/supplier/index.ts:27-66`
- **业务说明**：维护采购供应商主数据（联系方式、纳税人识别号、税率、银行信息与启停状态），供采购订单选择并做启用校验。

### 字段

| # | 列名 | Java 字段 | Java 类型 | MySQL 类型建议 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | bigint NOT NULL AUTO_INCREMENT | 否 | AUTO_INCREMENT | 供应商编号，主键；`@KeySequence("erp_supplier_seq")` 仅用于非 MySQL | — | `ErpSupplierDO.java:29-30`；`ErpSupplierSaveReqVO.java:20` |
| 2 | name | name | String | varchar(128)（建议） | 否（`@NotEmpty`） | 无 | 供应商名称；Service 无唯一性校验 | — | `ErpSupplierDO.java:34`；`ErpSupplierSaveReqVO.java:23-24` |
| 3 | contact | contact | String | varchar(64)（建议） | 是 | NULL | 联系人 | — | `ErpSupplierDO.java:38`；`ErpSupplierSaveReqVO.java:27` |
| 4 | mobile | mobile | String | varchar(32)（建议） | 是 | NULL | 手机号码；`@Mobile` 格式校验 | — | `ErpSupplierDO.java:42`；`ErpSupplierSaveReqVO.java:30-31` |
| 5 | telephone | telephone | String | varchar(32)（建议） | 是 | NULL | 联系电话；`@Telephone` 格式校验 | — | `ErpSupplierDO.java:46`；`ErpSupplierSaveReqVO.java:34-35` |
| 6 | email | email | String | varchar(128)（建议） | 是 | NULL | 电子邮箱；`@Email` 格式校验 | — | `ErpSupplierDO.java:50`；`ErpSupplierSaveReqVO.java:38-39` |
| 7 | fax | fax | String | varchar(32)（建议） | 是 | NULL | 传真 | — | `ErpSupplierDO.java:54`；`ErpSupplierSaveReqVO.java:42` |
| 8 | remark | remark | String | varchar(500)（建议） | 是 | NULL | 备注 | — | `ErpSupplierDO.java:58`；`ErpSupplierSaveReqVO.java:45` |
| 9 | status | status | Integer | tinyint NOT NULL | 否（`@NotNull`、`@InEnum`） | 0（前端默认 ENABLE；DDL 未确认） | 开启状态；采购订单创建/更新会校验必须为开启 | `CommonStatusEnum`：0 开启 / 1 关闭（`ErpSupplierDO.java:62`；`ErpSupplierServiceImpl.java:68-76`）；字典 `common_status` | `ErpSupplierDO.java:64`；`ErpSupplierSaveReqVO.java:48-50` |
| 10 | sort | sort | Integer | int NOT NULL | 否（`@NotNull`） | 0（建议） | 排序 | — | `ErpSupplierDO.java:68`；`ErpSupplierSaveReqVO.java:53-54` |
| 11 | tax_no | taxNo | String | varchar(64)（建议） | 是 | NULL | 纳税人识别号 | — | `ErpSupplierDO.java:72`；`ErpSupplierSaveReqVO.java:57` |
| 12 | tax_percent | taxPercent | BigDecimal | decimal(24,6)（TODO 精度） | 是 | NULL | 税率（百分比） | — | `ErpSupplierDO.java:76`；`ErpSupplierSaveReqVO.java:60` |
| 13 | bank_name | bankName | String | varchar(128)（建议） | 是 | NULL | 开户行 | — | `ErpSupplierDO.java:80`；`ErpSupplierSaveReqVO.java:63` |
| 14 | bank_account | bankAccount | String | varchar(64)（建议） | 是 | NULL | 开户账号 | — | `ErpSupplierDO.java:84`；`ErpSupplierSaveReqVO.java:66` |
| 15 | bank_address | bankAddress | String | varchar(255)（建议） | 是 | NULL | 开户地址 | — | `ErpSupplierDO.java:88`；`ErpSupplierSaveReqVO.java:69` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpSupplierDO.java:29`）；get/update/delete 与采购订单校验均 `selectById`（`ErpSupplierServiceImpl.java:57,64,69`） |
| 普通索引（建议） | status | `/erp/supplier/simple-list` 按 `status=0`（`CommonStatusEnum.ENABLE`）查询（`ErpSupplierMapper.java:28-30`；`ErpSupplierServiceImpl.java:90-92`） |
| 普通索引（建议） | name | 分页按 name 模糊查询，但 Mapper 为 `LIKE '%x%'`（`ErpSupplierMapper.java:22`），普通 B-Tree 索引通常不生效；仅当改为前缀匹配时才建议建索引 |
| — | mobile / telephone | 分页为 `LIKE`（`ErpSupplierMapper.java:23-24`），不满足前缀条件，暂不建议建索引 |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:supplier:create | 创建供应商 | `ErpSupplierController.java:43` | 639（type=3，parent_id=637，`SQL:3867`） |
| erp:supplier:update | 更新供应商 | `ErpSupplierController.java:50` | 640（type=3，parent_id=637，`SQL:3868`） |
| erp:supplier:delete | 删除供应商（单 id） | `ErpSupplierController.java:59` | 641（type=3，parent_id=637，`SQL:3869`） |
| erp:supplier:query | 获得供应商 / 供应商分页 | `ErpSupplierController.java:68,76` | 638（type=3，parent_id=637，`SQL:3866`） |
| erp:supplier:export | 导出供应商 Excel | `ErpSupplierController.java:91` | 642（type=3，parent_id=637，`SQL:3870`） |

`GET /erp/supplier/simple-list` 无 `@PreAuthorize`（`ErpSupplierController.java:82-87`），仅返回 `id`、`name`（`ErpSupplierController.java:86`），不列入上表。

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| common_status | 0 | 开启（已存在） | `ErpSupplierDO.java:62`（`CommonStatusEnum`）；`F/views/erp/purchase/supplier/data.ts:74`；SQL 种子已存在 `SQL:561`（dict_type id=5，`SQL:2625`） |
| common_status | 1 | 关闭（已存在） | `ErpSupplierDO.java:62`；`F/views/erp/purchase/supplier/data.ts:74`；SQL 种子已存在 `SQL:562` |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 供应商列表 + 新增/编辑弹窗（`F/views/erp/purchase/supplier/index.vue`、`F/views/erp/purchase/supplier/modules/form.vue`） | `erp/purchase/supplier/index`（对应 `views/erp/purchase/supplier/index.vue`，可被 `import.meta.glob("../views/**/*.vue")` 命中；`F/router/access.ts:17`；component 自动补 `.vue`，`frontend/packages/utils/src/helpers/generate-routes-backend.ts:81-89`） | GET `/erp/supplier/page`（`F/api/erp/purchase/supplier/index.ts:27-32`）；GET `/erp/supplier/get?id=`（:42-46）；POST `/erp/supplier/create`（:49-51）；PUT `/erp/supplier/update`（:54-56）；DELETE `/erp/supplier/delete?id=`（:59-61）；download `/erp/supplier/export-excel`（:64-66）；下拉 GET `/erp/supplier/simple-list`（:35-39，被采购订单/入库/退货 data.ts 引用） | 菜单 id 637；页面 permission 为空；按钮 `erp:supplier:create`（`supplier/index.vue:114`）、`erp:supplier:export`（:121）、`erp:supplier:update`（:134）、`erp:supplier:delete`（:142）；页面未使用 `erp:supplier:query` |

### TODO

- 供应商名称在 Service 创建时无唯一性校验（`ErpSupplierServiceImpl.java:33-37`），是否需要对 `name` 加唯一键需业务确认。
- `tax_percent` 源码与前端均未约束精度（前端 `precision: 2`，`supplier/data.ts:101-108`），`decimal(24,6)` 为暂定值，需确认。

## 表 erp_purchase_order（采购订单主表）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/purchase/ErpPurchaseOrderDO.java:18-114`；Mapper `P/dal/mysql/purchase/ErpPurchaseOrderMapper.java:23-73`；Controller `P/controller/admin/purchase/ErpPurchaseOrderController.java:46-134`；前端 `F/views/erp/purchase/order/data.ts:257-452`、`F/views/erp/purchase/order/index.vue:25-226`、`F/api/erp/purchase/order/index.ts:57-98`
- **业务说明**：采购订单头，记录供应商、下单时间、含税金额与优惠/订金信息，并汇总入库数量与退货数量驱动审核、入库与退货状态。

### 字段

| # | 列名 | Java 字段 | Java 类型 | MySQL 类型建议 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | bigint NOT NULL AUTO_INCREMENT | 否 | AUTO_INCREMENT | 采购订单编号，主键；`@KeySequence("erp_purchase_order_seq")` | — | `ErpPurchaseOrderDO.java:31-32`；`ErpPurchaseOrderSaveReqVO.java:16` |
| 2 | no | no | String | varchar(64)（建议）UNIQUE | 否 | 无 | 采购订单号；前缀 `CGDD` + `yyyyMMdd` + 6 位自增（`ErpNoRedisDAO.java:57,86-94`），生成后 `selectByNo` 唯一性校验 | — | `ErpPurchaseOrderDO.java:36`；`ErpPurchaseOrderServiceImpl.java:72-75`；`ErpPurchaseOrderMapper.java:71-73` |
| 3 | status | status | Integer | tinyint NOT NULL | 否 | 10（Service 固定未审核） | 采购状态；仅 10/20 两态；审核/反审核走 `update-status` | `ErpAuditStatus`：10 未审核 / 20 已审核（`ErpPurchaseOrderDO.java:40`；`ErpAuditStatus.java:20-21`）；字典 `erp_audit_status` | `ErpPurchaseOrderDO.java:42`；`ErpPurchaseOrderServiceImpl.java:79` |
| 4 | supplier_id | supplierId | Long | bigint NOT NULL | 否（`@NotNull`） | 无 | 供应商编号 | 逻辑关联 `erp_supplier.id`（`ErpPurchaseOrderDO.java:46`）；会用 `validateSupplier` 校验存在且启用 | `ErpPurchaseOrderDO.java:48`；`ErpPurchaseOrderSaveReqVO.java:19-20` |
| 5 | account_id | accountId | Long | bigint NULL | 是 | NULL | 结算账户编号；为空时不校验，非空才 `validateAccount` | 逻辑关联 `erp_account.id`（`ErpPurchaseOrderDO.java:52`） | `ErpPurchaseOrderDO.java:54`；`ErpPurchaseOrderSaveReqVO.java:23`；`ErpPurchaseOrderServiceImpl.java:68-70` |
| 6 | order_time | orderTime | LocalDateTime | datetime NOT NULL | 否（`@NotNull`） | 无 | 下单时间 | — | `ErpPurchaseOrderDO.java:58`；`ErpPurchaseOrderSaveReqVO.java:26-27` |
| 7 | total_count | totalCount | BigDecimal | decimal(24,6)（TODO 精度） | 否 | 0 | 合计数量；`sum(items.count)` | — | `ErpPurchaseOrderDO.java:63`；`ErpPurchaseOrderServiceImpl.java:114` |
| 8 | total_price | totalPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否 | 0 | 最终合计价格，单位：元；`totalProductPrice + totalTaxPrice - discountPrice` | — | `ErpPurchaseOrderDO.java:67-69`；`ErpPurchaseOrderServiceImpl.java:113-124` |
| 9 | total_product_price | totalProductPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否 | 0 | 合计产品价格，单位：元；`sum(items.totalPrice)` | — | `ErpPurchaseOrderDO.java:74`；`ErpPurchaseOrderServiceImpl.java:113-124` |
| 10 | total_tax_price | totalTaxPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否 | 0 | 合计税额，单位：元；`sum(items.taxPrice)` | — | `ErpPurchaseOrderDO.java:78`；`ErpPurchaseOrderServiceImpl.java:113-124` |
| 11 | discount_percent | discountPercent | BigDecimal | decimal(24,6)（TODO 精度） | 否（Service 将 null 置 0） | 0 | 优惠率，百分比；前端 0-100、`precision: 2` | — | `ErpPurchaseOrderDO.java:82`；`ErpPurchaseOrderServiceImpl.java:118-119` |
| 12 | discount_price | discountPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否 | 0 | 优惠金额，单位：元；`(totalProductPrice + totalTaxPrice) * discountPercent%` | — | `ErpPurchaseOrderDO.java:86-88`；`ErpPurchaseOrderServiceImpl.java:120-122` |
| 13 | deposit_price | depositPrice | BigDecimal | decimal(24,6)（TODO 精度） | 是 | NULL | 定金金额，单位：元；不参与 `total_price` 计算 | — | `ErpPurchaseOrderDO.java:92`；`ErpPurchaseOrderSaveReqVO.java:33` |
| 14 | file_url | fileUrl | String | varchar(512)（建议） | 是 | NULL | 附件地址；前端单文件上传 | — | `ErpPurchaseOrderDO.java:97`；`ErpPurchaseOrderSaveReqVO.java:36` |
| 15 | remark | remark | String | varchar(500)（建议） | 是 | NULL | 备注 | — | `ErpPurchaseOrderDO.java:101`；`ErpPurchaseOrderSaveReqVO.java:39` |
| 16 | in_count | inCount | BigDecimal | decimal(24,6)（TODO 精度） | 否 | 0 | 采购入库数量；已审核入库单汇总回写 | — | `ErpPurchaseOrderDO.java:107`；`ErpPurchaseOrderServiceImpl.java:199-207` |
| 17 | return_count | returnCount | BigDecimal | decimal(24,6)（TODO 精度） | 否 | 0 | 采购退货数量；退货单汇总回写 | — | `ErpPurchaseOrderDO.java:113`；`ErpPurchaseOrderServiceImpl.java:219-227` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpPurchaseOrderDO.java:31`）；分页 `ORDER BY id DESC`（`ErpPurchaseOrderMapper.java:31`） |
| 唯一键（建议） | no | 单号生成后做唯一性校验（`ErpPurchaseOrderServiceImpl.java:72-75`；`ErpPurchaseOrderMapper.java:71-73`），业务唯一 |
| 普通索引（建议） | supplier_id | 分页等值过滤（`ErpPurchaseOrderMapper.java:26`） |
| 普通索引（建议） | order_time | 分页时间区间（`ErpPurchaseOrderMapper.java:27`） |
| 普通索引（建议） | status | 分页状态过滤与可入库/可退货过滤（`ErpPurchaseOrderMapper.java:28,50,55`） |
| 普通索引（建议） | creator | 分页创建人过滤（`ErpPurchaseOrderMapper.java:30`） |
| 普通索引（建议） | (status, in_count, total_count) | 可入库订单下拉：`status=20 AND in_count<total_count`（`ErpPurchaseOrderMapper.java:49-52`） |
| 普通索引（建议） | (status, return_count, in_count) | 可退货订单下拉：`status=20 AND return_count<in_count`（`ErpPurchaseOrderMapper.java:54-57`） |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:purchase-order:create | 创建采购订单 | `ErpPurchaseOrderController.java:64` | 702（type=3，parent_id=700，`SQL:3930`） |
| erp:purchase-order:update | 更新采购订单 | `ErpPurchaseOrderController.java:71` | 703（type=3，parent_id=700，`SQL:3931`） |
| erp:purchase-order:update-status | 更新采购订单状态（审核/反审核） | `ErpPurchaseOrderController.java:79` | 706（type=3，parent_id=700，`SQL:3934`） |
| erp:purchase-order:delete | 删除采购订单 | `ErpPurchaseOrderController.java:89` | 704（type=3，parent_id=700，`SQL:3932`） |
| erp:purchase-order:query | 获得采购订单 / 分页 | `ErpPurchaseOrderController.java:98,118` | 701（type=3，parent_id=700，`SQL:3929`） |
| erp:purchase-order:export | 导出采购订单 Excel | `ErpPurchaseOrderController.java:126` | 705（type=3，parent_id=700，`SQL:3933`） |

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| erp_audit_status | 10 | 未审核（已存在） | `ErpAuditStatus.java:20`；`F/views/erp/purchase/order/data.ts:319,442`；SQL 种子已存在 `SQL:868`（dict_type id=78，`SQL:2698`） |
| erp_audit_status | 20 | 已审核（已存在） | `ErpAuditStatus.java:21`；`F/views/erp/purchase/order/data.ts:319,442`；SQL 种子已存在 `SQL:869` |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 采购订单列表 + 新增/编辑/详情弹窗（`F/views/erp/purchase/order/index.vue`、`F/views/erp/purchase/order/modules/form.vue`） | `erp/purchase/order/index`（对应 `views/erp/purchase/order/index.vue`；`SQL:3928` 菜单 id=700；glob 见 `F/router/access.ts:17`，补 `.vue` 见 `generate-routes-backend.ts:81-89`） | GET `/erp/purchase-order/page`（`F/api/erp/purchase/order/index.ts:57-62`）；GET `/erp/purchase-order/get?id=`（:65-69）；POST `/erp/purchase-order/create`（:72-74）；PUT `/erp/purchase-order/update`（:77-79）；PUT `/erp/purchase-order/update-status`（:82-86）；DELETE `/erp/purchase-order/delete`（:89-93）；download `/erp/purchase-order/export-excel`（:96-98）；下拉 GET `/erp/supplier/simple-list`、`/erp/account/simple-list`、`/erp/product/simple-list`、`/system/user/simple-list`（`order/data.ts:9-12,58,149,274,296,309`） | 菜单 id 700；页面 permission 为空；按钮 `erp:purchase-order:create`（`order/index.vue:153`）、`:export`（:160）、`:delete`（:169,215）、`:query`（:185）、`:update`（:192）、`:update-status`（:200） |
| 明细子表（`F/views/erp/purchase/order/modules/item-form.vue`） | 子组件，无独立菜单 | 产品下拉 GET `/erp/product/simple-list`（`item-form.vue:16,222`）；库存 GET `/erp/stock/get-count`（参数 productId；`item-form.vue:17,162`）；保存随父页面 create/update | 无独立权限；随父页面 `erp:purchase-order:update` 等 |
| 可入库/可退货订单选择弹窗（`F/views/erp/purchase/in/modules/purchase-order-select.vue`、`F/views/erp/purchase/return/modules/purchase-order-select.vue`） | 子组件，无独立菜单 | GET `/erp/purchase-order/page`，分别带 `inEnable:true`（`in/.../purchase-order-select.vue:49`）或 `returnEnable:true`（`return/.../purchase-order-select.vue:49`） | 需 `erp:purchase-order:query`（Controller:118） |

### TODO

- 金额/数量列（total_count、total_price、total_product_price、total_tax_price、discount_percent、discount_price、deposit_price、in_count、return_count）源码未声明精度，`decimal(24,6)` 为暂定值，需确认。
- `deposit_price` 不参与 `total_price` 公式（`ErpPurchaseOrderDO.java:67`；`ErpPurchaseOrderServiceImpl.java:113-124`），是否为设计如此需业务确认。

## 表 erp_purchase_order_items（采购订单明细）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderItemDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/purchase/ErpPurchaseOrderItemDO.java:17-92`；Mapper `P/dal/mysql/purchase/ErpPurchaseOrderItemMapper.java:16-29`；Controller `P/controller/admin/purchase/ErpPurchaseOrderController.java:62-134`（随主单，无独立接口）；前端 `F/views/erp/purchase/order/data.ts:170-252`、`F/views/erp/purchase/order/modules/item-form.vue:119-320`、`F/api/erp/purchase/order/index.ts:35-53`
- **业务说明**：采购订单行项目，保存产品、单位、单价、数量、税率与行税额，并记录该行已入库/已退货数量。

### 字段

| # | 列名 | Java 字段 | Java 类型 | MySQL 类型建议 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | bigint NOT NULL AUTO_INCREMENT | 否 | AUTO_INCREMENT | 订单项编号，主键；`@KeySequence("erp_purchase_order_items_seq")` | — | `ErpPurchaseOrderItemDO.java:30-31`；`ErpPurchaseOrderSaveReqVO.java:48` |
| 2 | order_id | orderId | Long | bigint NOT NULL | 否 | 无 | 采购订单编号 | 逻辑关联 `erp_purchase_order.id`（`ErpPurchaseOrderItemDO.java:35`）；删除按 order_id（`ErpPurchaseOrderItemMapper.java:26-28`） | `ErpPurchaseOrderItemDO.java:37` |
| 3 | product_id | productId | Long | bigint NOT NULL | 否（`@NotNull`） | 无 | 产品编号 | 逻辑关联 `erp_product.id`（`ErpPurchaseOrderItemDO.java:41`） | `ErpPurchaseOrderItemDO.java:43`；`ErpPurchaseOrderSaveReqVO.java:51-52` |
| 4 | product_unit_id | productUnitId | Long | bigint NOT NULL | 否（`@NotNull`） | 无 | 产品单位编号；冗余字段，Service 强制用产品 `unitId` 覆盖 | 逻辑关联 `erp_product.unit_id`（`ErpPurchaseOrderItemDO.java:47`） | `ErpPurchaseOrderItemDO.java:49`；`ErpPurchaseOrderSaveReqVO.java:55-56`；`ErpPurchaseOrderServiceImpl.java:155-160` |
| 5 | product_price | productPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否（0 为有效值） | 0 | 产品单位单价，单位：元 | — | `ErpPurchaseOrderItemDO.java:54`；`ErpPurchaseOrderSaveReqVO.java:59` |
| 6 | count | count | BigDecimal | decimal(24,6)（TODO 精度） | 否（`@NotNull`） | 无 | 数量 | — | `ErpPurchaseOrderItemDO.java:58`；`ErpPurchaseOrderSaveReqVO.java:62-63` |
| 7 | total_price | totalPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否 | 0 | 总价，单位：元；`productPrice * count`，保留 2 位 HALF_UP | — | `ErpPurchaseOrderItemDO.java:62-64`；`ErpPurchaseOrderServiceImpl.java:161` |
| 8 | tax_percent | taxPercent | BigDecimal | decimal(24,6)（TODO 精度） | 是 | NULL | 税率，百分比；为空时不计税额 | — | `ErpPurchaseOrderItemDO.java:68`；`ErpPurchaseOrderServiceImpl.java:165-167` |
| 9 | tax_price | taxPrice | BigDecimal | decimal(24,6)（TODO 精度） | 是 | 0 | 税额，单位：元；`totalPrice * taxPercent%` | — | `ErpPurchaseOrderItemDO.java:72-74`；`ErpPurchaseOrderServiceImpl.java:165-167` |
| 10 | remark | remark | String | varchar(500)（建议） | 是 | NULL | 备注 | — | `ErpPurchaseOrderItemDO.java:79`；`ErpPurchaseOrderSaveReqVO.java:69` |
| 11 | in_count | inCount | BigDecimal | decimal(24,6)（TODO 精度） | 否 | 0 | 采购入库数量；不可超过 `count` | — | `ErpPurchaseOrderItemDO.java:85`；`ErpPurchaseOrderServiceImpl.java:199-207` |
| 12 | return_count | returnCount | BigDecimal | decimal(24,6)（TODO 精度） | 否 | 0 | 采购退货数量；不可超过 `in_count` | — | `ErpPurchaseOrderItemDO.java:91`；`ErpPurchaseOrderServiceImpl.java:219-227` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpPurchaseOrderItemDO.java:30`） |
| 普通索引（建议） | order_id | 按订单查明细（`ErpPurchaseOrderItemMapper.java:18-24`）；删除明细（同文件 :26-28）；分页联表 `items.order_id = t.id`（`ErpPurchaseOrderMapper.java:59`） |
| 普通索引（建议） | product_id | 分页按产品过滤（`ErpPurchaseOrderMapper.java:60`）；产品删除前引用计数（`ErpProductServiceImpl.java:104-111`） |
| — | (order_id, product_id) | 前端允许同一订单重复选择同一产品（`order/modules/item-form.vue:152-166`），当前无业务唯一性依据，不建议建唯一键（见 TODO） |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| 无独立权限串 | 子表无独立 Controller；查询/保存随主单 `/erp/purchase-order/get`、`/page`、`/create`、`/update` 的 `@PreAuthorize` 覆盖 | `ErpPurchaseOrderController.java:98,118,64,71` | 随 701/702/703 |

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| — | — | — | 无字典字段 |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 订单明细子表（`F/views/erp/purchase/order/modules/item-form.vue`） | 子组件，无独立菜单 | 产品下拉 GET `/erp/product/simple-list`（`item-form.vue:16,222`）；库存 GET `/erp/stock/get-count`（参数 productId；`item-form.vue:17,162`）；随父页面 `createPurchaseOrder` / `updatePurchaseOrder` / `getPurchaseOrder`（`F/api/erp/purchase/order/index.ts:65-79`） | 无独立权限；随父页面 `erp:purchase-order:update` 等 |

### TODO

- 金额/数量列（product_price、count、total_price、tax_percent、tax_price、in_count、return_count）源码未声明精度，`decimal(24,6)` 为暂定值，需确认。
- 同一订单是否允许同一产品多行：前端可重复选择产品（`order/modules/item-form.vue:152-166`），当前无唯一约束；是否应加 `(order_id, product_id)` 唯一键需业务确认。
- `ErpPurchaseOrderSaveReqVO.items` 缺少 `@Valid`（`ErpPurchaseOrderSaveReqVO.java:42`），嵌套 Item 的 `@NotNull` 不会级联校验；是否补 `@Valid` 待确认。

## 表 erp_purchase_in（采购入库主表）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/purchase/ErpPurchaseInDO.java:18-121`；Mapper `P/dal/mysql/purchase/ErpPurchaseInMapper.java:26-75`；Controller `P/controller/admin/purchase/ErpPurchaseInController.java:47-135`；前端 `F/views/erp/purchase/in/data.ts:320-525`、`F/views/erp/purchase/in/index.vue:25-226`、`F/api/erp/purchase/in/index.ts:51-101`
- **业务说明**：采购入库单头，由已审核采购订单生成，记录入库金额、优惠、其他费用与已付款金额，审核后驱动库存增加并回写订单入库进度。

### 字段

| # | 列名 | Java 字段 | Java 类型 | MySQL 类型建议 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | bigint NOT NULL AUTO_INCREMENT | 否 | AUTO_INCREMENT | 采购入库编号，主键；`@KeySequence("erp_purchase_in_seq")` | — | `ErpPurchaseInDO.java:31-32`；`ErpPurchaseInSaveReqVO.java:18` |
| 2 | no | no | String | varchar(64)（建议）UNIQUE | 否 | 无 | 采购入库单号；前缀 `CGRK` + `yyyyMMdd` + 6 位自增，生成后唯一性校验 | — | `ErpPurchaseInDO.java:36`；`ErpNoRedisDAO.java:61,86-94`；`ErpPurchaseInServiceImpl.java:83-86` |
| 3 | status | status | Integer | tinyint NOT NULL | 否 | 10（Service 固定未审核） | 入库状态；10/20 两态 | `ErpAuditStatus`：10 未审核 / 20 已审核（`ErpPurchaseInDO.java:40`；`ErpAuditStatus.java:20-21`）；字典 `erp_audit_status` | `ErpPurchaseInDO.java:42`；`ErpPurchaseInServiceImpl.java:90` |
| 4 | supplier_id | supplierId | Long | bigint NOT NULL | 否 | 无 | 供应商编号；从采购订单冗余 | 逻辑关联 `erp_supplier.id`（`ErpPurchaseInDO.java:46`） | `ErpPurchaseInDO.java:48`；`ErpPurchaseInServiceImpl.java:89-91` |
| 5 | account_id | accountId | Long | bigint NULL | 是（VO 未校验，Service 无条件校验） | NULL | 结算账户编号 | 逻辑关联 `erp_account.id`（`ErpPurchaseInDO.java:52`） | `ErpPurchaseInDO.java:54`；`ErpPurchaseInSaveReqVO.java:21`；`ErpPurchaseInServiceImpl.java:81` |
| 6 | in_time | inTime | LocalDateTime | datetime NOT NULL | 否（`@NotNull`） | 无 | 入库时间 | — | `ErpPurchaseInDO.java:58`；`ErpPurchaseInSaveReqVO.java:24-25` |
| 7 | order_id | orderId | Long | bigint NOT NULL | 否（`@NotNull`） | 无 | 采购订单编号 | 逻辑关联 `erp_purchase_order.id`（`ErpPurchaseInDO.java:63`）；必须已审核 | `ErpPurchaseInDO.java:65`；`ErpPurchaseInSaveReqVO.java:28-29`；`ErpPurchaseInServiceImpl.java:77` |
| 8 | order_no | orderNo | String | varchar(64)（建议） | 否 | 无 | 采购订单号；冗余字段，从订单带出 | 逻辑关联 `erp_purchase_order.no`（`ErpPurchaseInDO.java:69`） | `ErpPurchaseInDO.java:71`；`ErpPurchaseInServiceImpl.java:89-91` |
| 9 | total_count | totalCount | BigDecimal | decimal(24,6)（TODO 精度） | 否 | 0 | 合计数量；`sum(items.count)` | — | `ErpPurchaseInDO.java:76`；`ErpPurchaseInServiceImpl.java:135` |
| 10 | total_price | totalPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否 | 0 | 最终合计价格，单位：元；`totalProductPrice + totalTaxPrice - discountPrice + otherPrice` | — | `ErpPurchaseInDO.java:80-82`；`ErpPurchaseInServiceImpl.java:138-144` |
| 11 | payment_price | paymentPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否 | 0 | 已支付金额，单位：元；不得超过 `total_price` | 与 `ErpFinancePaymentDO` 结合（`ErpPurchaseInDO.java:86`） | `ErpPurchaseInDO.java:88`；`ErpPurchaseInServiceImpl.java:209-218` |
| 12 | total_product_price | totalProductPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否 | 0 | 合计产品价格，单位：元；`sum(items.totalPrice)` | — | `ErpPurchaseInDO.java:93`；`ErpPurchaseInServiceImpl.java:136` |
| 13 | total_tax_price | totalTaxPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否 | 0 | 合计税额，单位：元；`sum(items.taxPrice)` | — | `ErpPurchaseInDO.java:97`；`ErpPurchaseInServiceImpl.java:137` |
| 14 | discount_percent | discountPercent | BigDecimal | decimal(24,6)（TODO 精度） | 否（Service 将 null 置 0） | 0 | 优惠率，百分比；前端 0-100、`precision: 2` | — | `ErpPurchaseInDO.java:101`；`ErpPurchaseInServiceImpl.java:140-142` |
| 15 | discount_price | discountPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否 | 0 | 优惠金额，单位：元；`(totalProductPrice + totalTaxPrice) * discountPercent%` | — | `ErpPurchaseInDO.java:105-107`；`ErpPurchaseInServiceImpl.java:143` |
| 16 | other_price | otherPrice | BigDecimal | decimal(24,6)（TODO 精度） | 是（VO 未校验，Service 直接加法） | NULL | 其它金额，单位：元 | — | `ErpPurchaseInDO.java:111`；`ErpPurchaseInSaveReqVO.java:35`；`ErpPurchaseInServiceImpl.java:144` |
| 17 | file_url | fileUrl | String | varchar(512)（建议） | 是 | NULL | 附件地址；前端单文件上传 | — | `ErpPurchaseInDO.java:116`；`ErpPurchaseInSaveReqVO.java:38` |
| 18 | remark | remark | String | varchar(500)（建议） | 是 | NULL | 备注 | — | `ErpPurchaseInDO.java:120`；`ErpPurchaseInSaveReqVO.java:41` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpPurchaseInDO.java:31`）；分页 `ORDER BY id DESC`（`ErpPurchaseInMapper.java:36`） |
| 唯一键（建议） | no | 单号生成后唯一性校验（`ErpPurchaseInServiceImpl.java:83-86`；`ErpPurchaseInMapper.java:63-65`），业务唯一 |
| 普通索引（建议） | supplier_id | 分页等值过滤（`ErpPurchaseInMapper.java:29`） |
| 普通索引（建议） | in_time | 分页时间区间（`ErpPurchaseInMapper.java:30`） |
| 普通索引（建议） | status | 分页状态过滤与可付款过滤（`ErpPurchaseInMapper.java:31,46`） |
| 普通索引（建议） | creator | 分页创建人过滤（`ErpPurchaseInMapper.java:33`） |
| 普通索引（建议） | account_id | 分页账户过滤（`ErpPurchaseInMapper.java:34`） |
| 普通索引（建议） | order_id | 按订单查入库单（`ErpPurchaseInMapper.java:67-74`） |
| 普通索引（建议） | (status, payment_price, total_price) | 可付款入库单下拉：`status=20 AND payment_price<total_price`（`ErpPurchaseInMapper.java:45-48`） |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:purchase-in:create | 创建采购入库 | `ErpPurchaseInController.java:65` | 709（type=3，parent_id=707，`SQL:3937`） |
| erp:purchase-in:update | 更新采购入库 | `ErpPurchaseInController.java:72` | 710（type=3，parent_id=707，`SQL:3938`） |
| erp:purchase-in:update-status | 更新采购入库状态（审核/反审核） | `ErpPurchaseInController.java:80` | 713（type=3，parent_id=707，`SQL:3941`） |
| erp:purchase-in:delete | 删除采购入库 | `ErpPurchaseInController.java:90` | 711（type=3，parent_id=707，`SQL:3939`） |
| erp:purchase-in:query | 获得采购入库 / 分页 | `ErpPurchaseInController.java:99,119` | 708（type=3，parent_id=707，`SQL:3936`） |
| erp:purchase-in:export | 导出采购入库 Excel | `ErpPurchaseInController.java:127` | 712（type=3，parent_id=707，`SQL:3940`） |

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| erp_audit_status | 10 | 未审核（已存在） | `ErpAuditStatus.java:20`；`F/views/erp/purchase/in/data.ts:430,515`；SQL 种子已存在 `SQL:868` |
| erp_audit_status | 20 | 已审核（已存在） | `ErpAuditStatus.java:21`；`F/views/erp/purchase/in/data.ts:430,515`；SQL 种子已存在 `SQL:869` |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 采购入库列表 + 新增/编辑/详情弹窗（`F/views/erp/purchase/in/index.vue`、`F/views/erp/purchase/in/modules/form.vue`） | `erp/purchase/in/index`（对应 `views/erp/purchase/in/index.vue`；`SQL:3935` 菜单 id=707） | GET `/erp/purchase-in/page`（`F/api/erp/purchase/in/index.ts:51-58`）；GET `/erp/purchase-in/get?id=`（:61-65）；POST `/erp/purchase-in/create`（:68-70）；PUT `/erp/purchase-in/update`（:73-75）；PUT `/erp/purchase-in/update-status`（:78-85）；DELETE `/erp/purchase-in/delete`（:88-94）；download `/erp/purchase-in/export-excel`（:97-101）；下拉 GET `/erp/supplier/simple-list`、`/erp/warehouse/simple-list`、`/erp/account/simple-list`、`/erp/product/simple-list`、`/system/user/simple-list`（`in/data.ts:9-13,72,188,336,358,371,384,406`） | 菜单 id 707；页面 permission 为空；按钮 `erp:purchase-in:create`（`in/index.vue:153`）、`:export`（:160）、`:delete`（:169,215）、`:query`（:185）、`:update`（:192）、`:update-status`（:200） |
| 明细子表（`F/views/erp/purchase/in/modules/item-form.vue`） | 子组件，无独立菜单 | 产品下拉 GET `/erp/product/simple-list`（`item-form.vue:16,227`）；仓库下拉 GET `/erp/warehouse/simple-list`（`item-form.vue:18,228`）；库存 GET `/erp/stock/get`（参数 productId、warehouseId；:17,98,164） | 无独立权限；随父页面 |
| 关联订单选择（`F/views/erp/purchase/in/modules/purchase-order-select.vue`） | 子组件，无独立菜单 | GET `/erp/purchase-order/page`，`inEnable:true`（:49） | 需 `erp:purchase-order:query` |

### TODO

- 金额/数量列（total_count、total_price、payment_price、total_product_price、total_tax_price、discount_percent、discount_price、other_price）源码未声明精度，`decimal(24,6)` 为暂定值，需确认。
- `account_id` 在 SaveReqVO 无 `@NotNull`（`ErpPurchaseInSaveReqVO.java:21`），但 Service 无条件 `validateAccount`（`ErpPurchaseInServiceImpl.java:81`）；DB 是否应 NOT NULL 待确认。
- `other_price` 参与加法时无 null 兜底（`ErpPurchaseInServiceImpl.java:144`），为 null 存在 NPE 风险，默认值需确认。

## 表 erp_purchase_in_items（采购入库明细）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInItemDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/purchase/ErpPurchaseInItemDO.java:18-94`；Mapper `P/dal/mysql/purchase/ErpPurchaseInItemMapper.java:23-54`；Controller `P/controller/admin/purchase/ErpPurchaseInController.java:63-135`（随主单，无独立接口）；前端 `F/views/erp/purchase/in/data.ts:209-314`、`F/views/erp/purchase/in/modules/item-form.vue:237-327`、`F/api/erp/purchase/in/index.ts:28-47`
- **业务说明**：采购入库行项目，关联订单项与仓库，保存入库数量、单价、税率与税额，作为库存增加与订单入库数量回写的依据。

### 字段

| # | 列名 | Java 字段 | Java 类型 | MySQL 类型建议 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | bigint NOT NULL AUTO_INCREMENT | 否 | AUTO_INCREMENT | 入库项编号，主键；`@KeySequence("erp_purchase_in_items_seq")` | — | `ErpPurchaseInItemDO.java:31-32`；`ErpPurchaseInSaveReqVO.java:51` |
| 2 | in_id | inId | Long | bigint NOT NULL | 否 | 无 | 采购入库编号 | 逻辑关联 `erp_purchase_in.id`（`ErpPurchaseInItemDO.java:36`）；删除按 in_id（`ErpPurchaseInItemMapper.java:33-35`） | `ErpPurchaseInItemDO.java:38` |
| 3 | order_item_id | orderItemId | Long | bigint NOT NULL | 否（`@NotNull`） | 无 | 采购订单项编号；用于更新关联订单项的入库数量 | 逻辑关联 `erp_purchase_order_items.id`（`ErpPurchaseInItemDO.java:42`） | `ErpPurchaseInItemDO.java:45`；`ErpPurchaseInSaveReqVO.java:54-55` |
| 4 | warehouse_id | warehouseId | Long | bigint NOT NULL | 否（`@NotNull`） | 无 | 仓库编号 | 逻辑关联 `erp_warehouse.id`（`ErpPurchaseInItemDO.java:49`） | `ErpPurchaseInItemDO.java:51`；`ErpPurchaseInSaveReqVO.java:58-59` |
| 5 | product_id | productId | Long | bigint NOT NULL | 否（`@NotNull`） | 无 | 产品编号 | 逻辑关联 `erp_product.id`（`ErpPurchaseInItemDO.java:55`） | `ErpPurchaseInItemDO.java:57`；`ErpPurchaseInSaveReqVO.java:62-63` |
| 6 | product_unit_id | productUnitId | Long | bigint NOT NULL | 否（`@NotNull`） | 无 | 产品单位编号；冗余字段，Service 强制用产品 `unitId` 覆盖 | 逻辑关联 `erp_product.unit_id`（`ErpPurchaseInItemDO.java:61`） | `ErpPurchaseInItemDO.java:63`；`ErpPurchaseInSaveReqVO.java:66-67`；`ErpPurchaseInServiceImpl.java:220-236` |
| 7 | product_price | productPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否（0 为有效值） | 0 | 产品单位单价，单位：元 | — | `ErpPurchaseInItemDO.java:68`；`ErpPurchaseInSaveReqVO.java:70` |
| 8 | count | count | BigDecimal | decimal(24,6)（TODO 精度） | 否（`@NotNull`） | 无 | 数量；后端 `@DecimalMin(0, exclusive)` 要求大于 0 | — | `ErpPurchaseInItemDO.java:72`；`ErpPurchaseInSaveReqVO.java:73-75` |
| 9 | total_price | totalPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否 | 0 | 总价，单位：元；`productPrice * count`，保留 2 位 HALF_UP | — | `ErpPurchaseInItemDO.java:76-78`；`ErpPurchaseInServiceImpl.java:220-236` |
| 10 | tax_percent | taxPercent | BigDecimal | decimal(24,6)（TODO 精度） | 是 | NULL | 税率，百分比；为空时不计税额 | — | `ErpPurchaseInItemDO.java:82`；`ErpPurchaseInServiceImpl.java:220-236` |
| 11 | tax_price | taxPrice | BigDecimal | decimal(24,6)（TODO 精度） | 是 | 0 | 税额，单位：元；`totalPrice * taxPercent%` | — | `ErpPurchaseInItemDO.java:86-88`；`ErpPurchaseInServiceImpl.java:220-236` |
| 12 | remark | remark | String | varchar(500)（建议） | 是 | NULL | 备注 | — | `ErpPurchaseInItemDO.java:93`；`ErpPurchaseInSaveReqVO.java:81` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpPurchaseInItemDO.java:31`） |
| 普通索引（建议） | in_id | 按入库单查明细（`ErpPurchaseInItemMapper.java:25-31`）；删除明细（:33-35）；分页联表 `items.in_id = t.id`（`ErpPurchaseInMapper.java:50`） |
| 普通索引（建议） | order_item_id | 按 `in_id` 集合汇总 `SUM(count) GROUP BY order_item_id`（`ErpPurchaseInItemMapper.java:48-51`） |
| 普通索引（建议） | warehouse_id | 分页按仓库过滤（`ErpPurchaseInMapper.java:51`） |
| 普通索引（建议） | product_id | 分页按产品过滤（`ErpPurchaseInMapper.java:52`）；产品删除前引用计数（`ErpProductServiceImpl.java:104-111`） |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| 无独立权限串 | 子表无独立 Controller；查询/保存随主单 `/erp/purchase-in/get`、`/page`、`/create`、`/update` 的 `@PreAuthorize` 覆盖 | `ErpPurchaseInController.java:99,119,65,72` | 随 708/709/710 |

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| — | — | — | 无字典字段 |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 入库明细子表（`F/views/erp/purchase/in/modules/item-form.vue`） | 子组件，无独立菜单 | 产品下拉 GET `/erp/product/simple-list`（`item-form.vue:16,227`）；仓库下拉 GET `/erp/warehouse/simple-list`（`item-form.vue:18,228`）；库存 GET `/erp/stock/get`（参数 productId、warehouseId；:17,98,164）；随父页面 create/update/get | 无独立权限；随父页面 `erp:purchase-in:update` 等 |

### TODO

- 金额/数量列（product_price、count、total_price、tax_percent、tax_price）源码未声明精度，`decimal(24,6)` 为暂定值，需确认。
- `count` 的后端约束为 `@DecimalMin(0, exclusive)`（`ErpPurchaseInSaveReqVO.java:73-75`），是否在 DDL 层加 `CHECK (count > 0)` 待确认。

## 表 erp_purchase_return（采购退货主表）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/purchase/ErpPurchaseReturnDO.java:18-121`；Mapper `P/dal/mysql/purchase/ErpPurchaseReturnMapper.java:25-68`；Controller `P/controller/admin/purchase/ErpPurchaseReturnController.java:47-135`；前端 `F/views/erp/purchase/return/data.ts:320-512`、`F/views/erp/purchase/return/index.vue:25-226`、`F/api/erp/purchase/return/index.ts:47-98`
- **业务说明**：采购退货单头，由已审核采购订单生成，记录退货金额、优惠、其他费用与已退款金额，审核后驱动库存扣减并回写订单退货数量。

### 字段

| # | 列名 | Java 字段 | Java 类型 | MySQL 类型建议 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | bigint NOT NULL AUTO_INCREMENT | 否 | AUTO_INCREMENT | 采购退货编号，主键；`@KeySequence("erp_purchase_return_seq")` | — | `ErpPurchaseReturnDO.java:31-32`；`ErpPurchaseReturnSaveReqVO.java:16` |
| 2 | no | no | String | varchar(64)（建议）UNIQUE | 否 | 无 | 采购退货单号；前缀 `CGTH` + `yyyyMMdd` + 6 位自增，生成后唯一性校验 | — | `ErpPurchaseReturnDO.java:36`；`ErpNoRedisDAO.java:65,86-94`；`ErpPurchaseReturnServiceImpl.java:78-81` |
| 3 | status | status | Integer | tinyint NOT NULL | 否 | 10（Service 固定未审核） | 退货状态；10/20 两态 | `ErpAuditStatus`：10 未审核 / 20 已审核（`ErpPurchaseReturnDO.java:40`；`ErpAuditStatus.java:20-21`）；字典 `erp_audit_status` | `ErpPurchaseReturnDO.java:42`；`ErpPurchaseReturnServiceImpl.java:85` |
| 4 | supplier_id | supplierId | Long | bigint NOT NULL | 否 | 无 | 供应商编号；从采购订单冗余 | 逻辑关联 `erp_supplier.id`（`ErpPurchaseReturnDO.java:46`） | `ErpPurchaseReturnDO.java:48`；`ErpPurchaseReturnServiceImpl.java:84-86` |
| 5 | account_id | accountId | Long | bigint NULL | 是（VO 未校验，Service 无条件校验） | NULL | 结算账户编号 | 逻辑关联 `erp_account.id`（`ErpPurchaseReturnDO.java:52`） | `ErpPurchaseReturnDO.java:54`；`ErpPurchaseReturnSaveReqVO.java:19`；`ErpPurchaseReturnServiceImpl.java:76` |
| 6 | return_time | returnTime | LocalDateTime | datetime NOT NULL | 否（`@NotNull`） | 无 | 退货时间 | — | `ErpPurchaseReturnDO.java:58`；`ErpPurchaseReturnSaveReqVO.java:22-23` |
| 7 | order_id | orderId | Long | bigint NOT NULL | 否（`@NotNull`） | 无 | 采购订单编号 | 逻辑关联 `erp_purchase_order.id`（`ErpPurchaseReturnDO.java:63`）；必须已审核 | `ErpPurchaseReturnDO.java:65`；`ErpPurchaseReturnSaveReqVO.java:26-27`；`ErpPurchaseReturnServiceImpl.java:72` |
| 8 | order_no | orderNo | String | varchar(64)（建议） | 否 | 无 | 采购订单号；冗余字段，从订单带出 | 逻辑关联 `erp_purchase_order.no`（`ErpPurchaseReturnDO.java:69`） | `ErpPurchaseReturnDO.java:71`；`ErpPurchaseReturnServiceImpl.java:84-86` |
| 9 | total_count | totalCount | BigDecimal | decimal(24,6)（TODO 精度） | 否 | 0 | 合计数量；`sum(items.count)` | — | `ErpPurchaseReturnDO.java:76`；`ErpPurchaseReturnServiceImpl.java:130` |
| 10 | total_price | totalPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否 | 0 | 最终合计价格，单位：元；`totalProductPrice + totalTaxPrice - discountPrice + otherPrice` | — | `ErpPurchaseReturnDO.java:80-82`；`ErpPurchaseReturnServiceImpl.java:133-139` |
| 11 | refund_price | refundPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否 | 0 | 已退款金额，单位：元；不得超过 `total_price` | 与 `ErpFinancePaymentDO` 结合（`ErpPurchaseReturnDO.java:86`） | `ErpPurchaseReturnDO.java:88`；`ErpPurchaseReturnServiceImpl.java:187-196` |
| 12 | total_product_price | totalProductPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否 | 0 | 合计产品价格，单位：元；`sum(items.totalPrice)` | — | `ErpPurchaseReturnDO.java:93`；`ErpPurchaseReturnServiceImpl.java:131` |
| 13 | total_tax_price | totalTaxPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否 | 0 | 合计税额，单位：元；`sum(items.taxPrice)` | — | `ErpPurchaseReturnDO.java:97`；`ErpPurchaseReturnServiceImpl.java:132` |
| 14 | discount_percent | discountPercent | BigDecimal | decimal(24,6)（TODO 精度） | 否（Service 将 null 置 0） | 0 | 优惠率，百分比；前端 0-100、`precision: 2` | — | `ErpPurchaseReturnDO.java:101`；`ErpPurchaseReturnServiceImpl.java:135-137` |
| 15 | discount_price | discountPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否 | 0 | 优惠金额，单位：元；`(totalProductPrice + totalTaxPrice) * discountPercent%` | — | `ErpPurchaseReturnDO.java:105-107`；`ErpPurchaseReturnServiceImpl.java:138` |
| 16 | other_price | otherPrice | BigDecimal | decimal(24,6)（TODO 精度） | 是（VO 未校验，Service 直接加法） | NULL | 其它金额，单位：元 | — | `ErpPurchaseReturnDO.java:111`；`ErpPurchaseReturnSaveReqVO.java:33`；`ErpPurchaseReturnServiceImpl.java:139` |
| 17 | file_url | fileUrl | String | varchar(512)（建议） | 是 | NULL | 附件地址；前端单文件上传 | — | `ErpPurchaseReturnDO.java:116`；`ErpPurchaseReturnSaveReqVO.java:36` |
| 18 | remark | remark | String | varchar(500)（建议） | 是 | NULL | 备注 | — | `ErpPurchaseReturnDO.java:120`；`ErpPurchaseReturnSaveReqVO.java:39` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpPurchaseReturnDO.java:31`）；分页 `ORDER BY id DESC`（`ErpPurchaseReturnMapper.java:35`） |
| 唯一键（建议） | no | 单号生成后唯一性校验（`ErpPurchaseReturnServiceImpl.java:78-81`；`ErpPurchaseReturnMapper.java:62-64`），业务唯一 |
| 普通索引（建议） | supplier_id | 分页等值过滤（`ErpPurchaseReturnMapper.java:28`） |
| 普通索引（建议） | return_time | 分页时间区间（`ErpPurchaseReturnMapper.java:29`） |
| 普通索引（建议） | status | 分页状态过滤与可退款过滤（`ErpPurchaseReturnMapper.java:30,45`） |
| 普通索引（建议） | creator | 分页创建人过滤（`ErpPurchaseReturnMapper.java:32`） |
| 普通索引（建议） | account_id | 分页账户过滤（`ErpPurchaseReturnMapper.java:33`） |
| 普通索引（建议） | order_id | 按订单查退货单，用于回写订单退货数量（`ErpPurchaseReturnMapper.java:66-68`；`ErpPurchaseReturnServiceImpl.java:142-148`） |
| 普通索引（建议） | (status, refund_price, total_price) | 可退款退货单下拉：`status=20 AND refund_price<total_price`（`ErpPurchaseReturnMapper.java:44-47`） |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:purchase-return:create | 创建采购退货 | `ErpPurchaseReturnController.java:65` | 716（type=3，parent_id=714，`SQL:3944`） |
| erp:purchase-return:update | 更新采购退货 | `ErpPurchaseReturnController.java:72` | 717（type=3，parent_id=714，`SQL:3945`） |
| erp:purchase-return:update-status | 更新采购退货状态（审核/反审核） | `ErpPurchaseReturnController.java:80` | 720（type=3，parent_id=714，`SQL:3948`） |
| erp:purchase-return:delete | 删除采购退货 | `ErpPurchaseReturnController.java:90` | 718（type=3，parent_id=714，`SQL:3946`） |
| erp:purchase-return:query | 获得采购退货 / 分页 | `ErpPurchaseReturnController.java:99,119` | 715（type=3，parent_id=714，`SQL:3943`） |
| erp:purchase-return:export | 导出采购退货 Excel | `ErpPurchaseReturnController.java:127` | 719（type=3，parent_id=714，`SQL:3947`） |

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| erp_audit_status | 10 | 未审核（已存在） | `ErpAuditStatus.java:20`；`F/views/erp/purchase/return/data.ts:417,502`；SQL 种子已存在 `SQL:868` |
| erp_audit_status | 20 | 已审核（已存在） | `ErpAuditStatus.java:21`；`F/views/erp/purchase/return/data.ts:417,502`；SQL 种子已存在 `SQL:869` |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 采购退货列表 + 新增/编辑/详情弹窗（`F/views/erp/purchase/return/index.vue`、`F/views/erp/purchase/return/modules/form.vue`） | `erp/purchase/return/index`（对应 `views/erp/purchase/return/index.vue`；`SQL:3942` 菜单 id=714） | GET `/erp/purchase-return/page`（`F/api/erp/purchase/return/index.ts:47-54`）；GET `/erp/purchase-return/get?id=`（:57-61）；POST `/erp/purchase-return/create`（:64-68）；PUT `/erp/purchase-return/update`（:71-75）；PUT `/erp/purchase-return/update-status`（:78-82）；DELETE `/erp/purchase-return/delete`（:85-91）；download `/erp/purchase-return/export-excel`（:94-98）；下拉 GET `/erp/supplier/simple-list`、`/erp/warehouse/simple-list`、`/erp/account/simple-list`、`/erp/product/simple-list`、`/system/user/simple-list`（`return/data.ts:9-13,72,187,336,358,371,384`） | 菜单 id 714；页面 permission 为空；按钮 `erp:purchase-return:create`（`return/index.vue:153`）、`:export`（:160）、`:delete`（:169,215）、`:query`（:185）、`:update`（:192）、`:update-status`（:200） |
| 明细子表（`F/views/erp/purchase/return/modules/item-form.vue`） | 子组件，无独立菜单 | 产品下拉 GET `/erp/product/simple-list`（`item-form.vue:15,232`）；仓库下拉 GET `/erp/warehouse/simple-list`（`item-form.vue:17,233`）；库存 GET `/erp/stock/get`（参数 productId、warehouseId；:16,99,169） | 无独立权限；随父页面 |
| 关联订单选择（`F/views/erp/purchase/return/modules/purchase-order-select.vue`） | 子组件，无独立菜单 | GET `/erp/purchase-order/page`，`returnEnable:true`（:49） | 需 `erp:purchase-order:query` |

### TODO

- 金额/数量列（total_count、total_price、refund_price、total_product_price、total_tax_price、discount_percent、discount_price、other_price）源码未声明精度，`decimal(24,6)` 为暂定值，需确认。
- `account_id` 在 SaveReqVO 无 `@NotNull`（`ErpPurchaseReturnSaveReqVO.java:19`），但 Service 无条件 `validateAccount`（`ErpPurchaseReturnServiceImpl.java:76`）；DB 是否应 NOT NULL 待确认。
- `other_price` 参与加法时无 null 兜底（`ErpPurchaseReturnServiceImpl.java:139`），为 null 存在 NPE 风险，默认值需确认。
- `ErpPurchaseReturnMapper.java:45` 的 `refundEnable` 条件使用 `ErpPurchaseInDO::getStatus`（类名疑似复制错误，实际列仍为 `status`），需确认是否修正。

## 表 erp_purchase_return_items（采购退货明细）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnItemDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/purchase/ErpPurchaseReturnItemDO.java:18-94`；Mapper `P/dal/mysql/purchase/ErpPurchaseReturnItemMapper.java:23-54`；Controller `P/controller/admin/purchase/ErpPurchaseReturnController.java:63-135`（随主单，无独立接口）；前端 `F/views/erp/purchase/return/data.ts:208-314`、`F/views/erp/purchase/return/modules/item-form.vue:237-327`、`F/api/erp/purchase/return/index.ts:25-43`
- **业务说明**：采购退货行项目，关联订单项与仓库，保存退货数量、单价、税率与税额，作为库存扣减与订单退货数量回写的依据。

### 字段

| # | 列名 | Java 字段 | Java 类型 | MySQL 类型建议 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | bigint NOT NULL AUTO_INCREMENT | 否 | AUTO_INCREMENT | 退货项编号，主键；`@KeySequence("erp_purchase_return_items_seq")` | — | `ErpPurchaseReturnItemDO.java:31-32`；`ErpPurchaseReturnSaveReqVO.java:48` |
| 2 | return_id | returnId | Long | bigint NOT NULL | 否 | 无 | 采购退货编号 | 逻辑关联 `erp_purchase_return.id`（`ErpPurchaseReturnItemDO.java:36`）；删除按 return_id（`ErpPurchaseReturnItemMapper.java:33-35`） | `ErpPurchaseReturnItemDO.java:38` |
| 3 | order_item_id | orderItemId | Long | bigint NOT NULL | 否（`@NotNull`） | 无 | 采购订单项编号；用于更新关联订单项的退货数量 | 逻辑关联 `erp_purchase_order_items.id`（`ErpPurchaseReturnItemDO.java:42`） | `ErpPurchaseReturnItemDO.java:45`；`ErpPurchaseReturnSaveReqVO.java:51-52` |
| 4 | warehouse_id | warehouseId | Long | bigint NOT NULL | 否（`@NotNull`） | 无 | 仓库编号 | 逻辑关联 `erp_warehouse.id`（`ErpPurchaseReturnItemDO.java:49`） | `ErpPurchaseReturnItemDO.java:51`；`ErpPurchaseReturnSaveReqVO.java:55-56` |
| 5 | product_id | productId | Long | bigint NOT NULL | 否（`@NotNull`） | 无 | 产品编号 | 逻辑关联 `erp_product.id`（`ErpPurchaseReturnItemDO.java:55`） | `ErpPurchaseReturnItemDO.java:57`；`ErpPurchaseReturnSaveReqVO.java:59-60` |
| 6 | product_unit_id | productUnitId | Long | bigint NOT NULL | 否（`@NotNull`） | 无 | 产品单位编号；冗余字段，Service 强制用产品 `unitId` 覆盖 | 逻辑关联 `erp_product.unit_id`（`ErpPurchaseReturnItemDO.java:61`） | `ErpPurchaseReturnItemDO.java:63`；`ErpPurchaseReturnSaveReqVO.java:63-64`；`ErpPurchaseReturnServiceImpl.java:198-214` |
| 7 | product_price | productPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否（0 为有效值） | 0 | 产品单位单价，单位：元 | — | `ErpPurchaseReturnItemDO.java:68`；`ErpPurchaseReturnSaveReqVO.java:67` |
| 8 | count | count | BigDecimal | decimal(24,6)（TODO 精度） | 否（`@NotNull`） | 无 | 数量；后端仅 `@NotNull`，无 `@DecimalMin` | — | `ErpPurchaseReturnItemDO.java:72`；`ErpPurchaseReturnSaveReqVO.java:70-71` |
| 9 | total_price | totalPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否 | 0 | 总价，单位：元；`productPrice * count`，保留 2 位 HALF_UP | — | `ErpPurchaseReturnItemDO.java:76-78`；`ErpPurchaseReturnServiceImpl.java:198-214` |
| 10 | tax_percent | taxPercent | BigDecimal | decimal(24,6)（TODO 精度） | 是 | NULL | 税率，百分比；为空时不计税额 | — | `ErpPurchaseReturnItemDO.java:82`；`ErpPurchaseReturnServiceImpl.java:198-214` |
| 11 | tax_price | taxPrice | BigDecimal | decimal(24,6)（TODO 精度） | 是 | 0 | 税额，单位：元；`totalPrice * taxPercent%` | — | `ErpPurchaseReturnItemDO.java:86-88`；`ErpPurchaseReturnServiceImpl.java:198-214` |
| 12 | remark | remark | String | varchar(500)（建议） | 是 | NULL | 备注 | — | `ErpPurchaseReturnItemDO.java:93`；`ErpPurchaseReturnSaveReqVO.java:77` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpPurchaseReturnItemDO.java:31`） |
| 普通索引（建议） | return_id | 按退货单查明细（`ErpPurchaseReturnItemMapper.java:25-31`）；删除明细（:33-35）；分页联表 `items.return_id = t.id`（`ErpPurchaseReturnMapper.java:49`） |
| 普通索引（建议） | order_item_id | 按 `return_id` 集合汇总 `SUM(count) GROUP BY order_item_id`（`ErpPurchaseReturnItemMapper.java:48-51`） |
| 普通索引（建议） | warehouse_id | 分页按仓库过滤（`ErpPurchaseReturnMapper.java:50`） |
| 普通索引（建议） | product_id | 分页按产品过滤（`ErpPurchaseReturnMapper.java:51`）；产品删除前引用计数（`ErpProductServiceImpl.java:104-111`） |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| 无独立权限串 | 子表无独立 Controller；查询/保存随主单 `/erp/purchase-return/get`、`/page`、`/create`、`/update` 的 `@PreAuthorize` 覆盖 | `ErpPurchaseReturnController.java:99,119,65,72` | 随 715/716/717 |

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| — | — | — | 无字典字段 |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 退货明细子表（`F/views/erp/purchase/return/modules/item-form.vue`） | 子组件，无独立菜单 | 产品下拉 GET `/erp/product/simple-list`（`item-form.vue:15,232`）；仓库下拉 GET `/erp/warehouse/simple-list`（`item-form.vue:17,233`）；库存 GET `/erp/stock/get`（参数 productId、warehouseId；:16,99,169）；随父页面 create/update/get | 无独立权限；随父页面 `erp:purchase-return:update` 等 |

### TODO

- 金额/数量列（product_price、count、total_price、tax_percent、tax_price）源码未声明精度，`decimal(24,6)` 为暂定值，需确认。
- `count` 仅 `@NotNull`、无 `@DecimalMin`（`ErpPurchaseReturnSaveReqVO.java:70-71`），是否允许 0/负数、是否加 DB CHECK 待确认。
- `ErpPurchaseReturnSaveReqVO.items` 缺少 `@Valid`（`ErpPurchaseReturnSaveReqVO.java:42`），嵌套 Item 的 `@NotNull` 不会级联校验；是否补 `@Valid` 待确认。

---

## 域级备注

- **菜单树**：父菜单 id 636「采购管理」（path `purchase`，component 空，`SQL:3864`）；子页面 637 供应商、700 采购订单、707 采购入库、714 采购退货。四页面的 `component` 均不带 `.vue` 后缀，运行时由 `normalizeViewPath` 自动补全（`frontend/packages/utils/src/helpers/generate-routes-backend.ts:81-89`），可被 `import.meta.glob("../views/**/*.vue")` 命中（`F/router/access.ts:17`）。
- **无 DDL**：公开 SQL 只有菜单/字典数据，无 `erp_*` 建表语句；金额精度、varchar 长度、物理索引均需人工确认后再落 DDL。
- **单号规则**：订单 `CGDD`、入库 `CGRK`、退货 `CGTH`，格式 `PREFIX + yyyyMMdd + 6位自增`，Redis key 1 天过期（`ErpNoRedisDAO.java:57,61,65,86-94`）；三张主表均应保证 `no` 唯一。
- **状态机**：三张单据均仅 10 未审核 / 20 已审核（`ErpAuditStatus.java:20-21`）；审核后禁止修改/删除，反审核受下游单据与付款/退款金额限制（见各 Service）。

## 校验记录

| 项 | 状态 | 说明 |
|---|---|---|
| 1. 订单明细库存接口 URL | fixed | 已核实前端不存在 `GET /erp/stock/get-stock-count`：`getStockCount(productId)` 无仓库参数时请求 `GET /erp/stock/get-count`（`F/api/erp/stock/stock/index.ts:39-46`），后端仅 `/erp/stock/get`、`/erp/stock/get-count`（`ErpStockController.java:55,70`）。已把“采购订单明细”“订单明细子表”两处改为 `GET /erp/stock/get-count`（参数 productId）。 |
| 2. 入库/退货明细库存接口 URL | fixed | 已核实 `getWarehouseStockCount({productId,warehouseId})` 委托 `getStockCount(productId, warehouseId)`，带 warehouseId 时走 `getStockByProductAndWarehouse` → `GET /erp/stock/get`（`F/api/erp/stock/stock/index.ts:29-36,39-48,57-59`）；`GET /erp/stock/get-warehouse-stock-count` 前后端均不存在。已把采购入库与采购退货明细共四处改为 `GET /erp/stock/get`（参数 productId、warehouseId）。 |
| 3. file:line 偏移与越界 | fixed | 已核实 `setTotalCount` 在 `ErpPurchaseOrderServiceImpl.java:114`（:113 为 `calculateTotalPrice` 签名）；`getSupplier` 的 `selectById` 在 `ErpSupplierServiceImpl.java:64`（:63 为方法签名）；三个 `purchase/{order,in,return}/index.vue` 均为 226 行。已分别由 113→114、63→64、25-227→25-226 修正，引用区间 `113-124` 属方法区间保持不变。 |
