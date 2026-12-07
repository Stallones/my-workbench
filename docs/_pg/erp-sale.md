# ERP「销售」域 schema 片段

> 核对时间：2026-11-15。已逐一核对 7 个 DO 的 `@TableName`/`@KeySequence`/字段、4 个 Controller 的 `@PreAuthorize`、Mapper 查询条件、前端 `data.ts` 列/查询与 `api` URL。7 张表名与侦察清单完全一致，无改名、无清单外销售表。

公共字段见 schema map §0（create_time / update_time / creator / updater / deleted；定义位于 `_ref/ruoyi-vue-pro/yudao-framework/yudao-spring-boot-starter-mybatis/src/main/java/cn/iocoder/yudao/framework/mybatis/core/dataobject/BaseDO.java:29-54`，`deleted` 为 `@TableLogic`）。以下各表不再重复。

**DDL 缺口（影响所有表）**：公开 SQL `backend/sql/postgresql/ruoyi-vue-pro.sql` 中不存在 `erp_*` 建表语句（grep `erp_customer` 无命中，已确认），官方 ERP DDL 不在仓库内。因此各表“允许空 / 默认 / varchar 长度”均无法从源码或公开 SQL 确认，统一记“未知”；PostgreSQL 类型为按 Java 类型并参照官方 PG 脚本写法（int8 / varchar(n) / timestamp / int2 / int4 / numeric）给出的**建议值**；金额与数量精度统一写 `numeric(24,6)`（TODO 精度），不得视为已确认事实。

路径代号（均相对项目根 `/home/marcus/project/my-workbench`）：

- `DO` = `_ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/dal/dataobject/sale`
- `MAP` = `_ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/dal/mysql/sale`
- `CTRL` = `_ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/controller/admin/sale`
- `VO` = `_ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/controller/admin/sale/vo`
- `SVC` = `_ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/service/sale`
- `ENUM` = `_ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/enums`
- `V` = `frontend/apps/web-antd/src/views/erp/sale`
- `A` = `frontend/apps/web-antd/src/api/erp/sale`
- `S` = `backend/sql/postgresql/ruoyi-vue-pro.sql`

前端菜单 `component` 命中规则：`frontend/apps/web-antd/src/router/access.ts:17` 使用 `import.meta.glob('../views/**/*.vue')`，因此 `system_menu.component` 只需写 `erp/sale/<page>/index`，对应 `V/<page>/index.vue`。

---

## 表 erp_customer（客户）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpCustomerDO`（extends BaseDO；`@TableName("erp_customer")`、`@KeySequence("erp_customer_seq")`，`DO/ErpCustomerDO.java:16-17,24`）
- **来源**：`DO/ErpCustomerDO.java:16,24`；`MAP/ErpCustomerMapper.java:20`；`CTRL/ErpCustomerController.java:34`；`V/customer/data.ts:10,148,181`（页面 `V/customer/index.vue`；API `A/customer/index.ts:27-66`）
- **业务说明**：销售客户档案，供销售订单/出库/退货选择客户，并保存开票与银行信息。

### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 | 否（主键） | 序列 `erp_customer_seq` | 客户编号 | 无 | `DO/ErpCustomerDO.java:30` |
| 2 | name | name | String | varchar(255)（TODO 长度） | 未知 | 未知 | 客户名称 | 无 | `DO/ErpCustomerDO.java:34`；必填 `VO/customer/ErpCustomerSaveReqVO.java:17` |
| 3 | contact | contact | String | varchar(255)（TODO 长度） | 未知 | 未知 | 联系人 | 无 | `DO/ErpCustomerDO.java:38` |
| 4 | mobile | mobile | String | varchar(20)（TODO 长度） | 未知 | 未知 | 手机号码 | 无 | `DO/ErpCustomerDO.java:42`；分页等值查询 `MAP/ErpCustomerMapper.java:23` |
| 5 | telephone | telephone | String | varchar(50)（TODO 长度） | 未知 | 未知 | 联系电话 | 无 | `DO/ErpCustomerDO.java:46`；分页等值查询 `MAP/ErpCustomerMapper.java:24` |
| 6 | email | email | String | varchar(100)（TODO 长度） | 未知 | 未知 | 电子邮箱 | 无 | `DO/ErpCustomerDO.java:50` |
| 7 | fax | fax | String | varchar(50)（TODO 长度） | 未知 | 未知 | 传真 | 无 | `DO/ErpCustomerDO.java:54` |
| 8 | remark | remark | String | varchar(500)（TODO 长度） | 未知 | 未知 | 备注 | 无 | `DO/ErpCustomerDO.java:58` |
| 9 | status | status | Integer | int2 | 未知 | 未知 | 开启状态 | `common_status`（0 开启 / 1 关闭）；`CommonStatusEnum`（`DO/ErpCustomerDO.java:62`） | `DO/ErpCustomerDO.java:64` |
| 10 | sort | sort | Integer | int4 | 未知 | 未知 | 排序 | 无 | `DO/ErpCustomerDO.java:68`；必填 `VO/customer/ErpCustomerSaveReqVO.java:43` |
| 11 | tax_no | taxNo | String | varchar(50)（TODO 长度） | 未知 | 未知 | 纳税人识别号 | 无 | `DO/ErpCustomerDO.java:72` |
| 12 | tax_percent | taxPercent | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 税率，百分比 | 无 | `DO/ErpCustomerDO.java:76` |
| 13 | bank_name | bankName | String | varchar(255)（TODO 长度） | 未知 | 未知 | 开户行 | 无 | `DO/ErpCustomerDO.java:80` |
| 14 | bank_account | bankAccount | String | varchar(64)（TODO 长度） | 未知 | 未知 | 开户账号 | 无 | `DO/ErpCustomerDO.java:84` |
| 15 | bank_address | bankAddress | String | varchar(255)（TODO 长度） | 未知 | 未知 | 开户地址 | 无 | `DO/ErpCustomerDO.java:88` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 普通索引 | mobile | 分页查询等值条件 `eqIfPresent(mobile)`：`MAP/ErpCustomerMapper.java:23` |
| 普通索引 | telephone | 分页查询等值条件 `eqIfPresent(telephone)`：`MAP/ErpCustomerMapper.java:24` |
| 普通索引 | status | 启用客户精简列表 `selectList(status)`：`MAP/ErpCustomerMapper.java:28-30`；服务 `SVC/ErpCustomerServiceImpl.java:93-95` |
| 普通索引（不建议） | name | 分页 `likeIfPresent(name)`（`MAP/ErpCustomerMapper.java:22`）默认生成两侧通配 LIKE，BTREE 前缀索引无法命中；若确需按名称搜索，应改为前缀匹配或另行评估（见 TODO） |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:customer:query | 客户分页、详情 | `CTRL/ErpCustomerController.java:68,76` | 653 |
| erp:customer:create | 创建客户 | `CTRL/ErpCustomerController.java:43` | 654 |
| erp:customer:update | 更新客户 | `CTRL/ErpCustomerController.java:50` | 655 |
| erp:customer:delete | 删除客户 | `CTRL/ErpCustomerController.java:59` | 656 |
| erp:customer:export | 导出客户 Excel | `CTRL/ErpCustomerController.java:91` | 657 |
| —（无权限串） | `GET /erp/customer/simple-list` 客户下拉，方法上无 `@PreAuthorize` | `CTRL/ErpCustomerController.java:82-84` | — |

> 菜单/按钮来源：`S:3880`（客户菜单 652，component `erp/sale/customer/index`）、`S:3881-3885`（按钮 653-657）；父菜单 651「销售管理」在 `S:3879`。

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| common_status | 0 | 开启 | `DO/ErpCustomerDO.java:62`；`VO/customer/ErpCustomerRespVO.java:51-52`；`V/customer/data.ts:74,212-215`；`S:561`（已存在，dict_type 见 `S:2625`） |
| common_status | 1 | 关闭 | 同上；`S:562`（已存在） |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 客户管理（`V/customer/index.vue`；表单 `V/customer/modules/form.vue`） | `erp/sale/customer/index` | `GET /erp/customer/page`（列表）；`GET /erp/customer/simple-list`（供订单/出库/退货下拉）；`GET /erp/customer/get`；`POST /erp/customer/create`；`PUT /erp/customer/update`；`DELETE /erp/customer/delete`；`GET /erp/customer/export-excel`（`A/customer/index.ts:27-66`） | 按钮：`erp:customer:create`、`erp:customer:export`、`erp:customer:update`、`erp:customer:delete`（`V/customer/index.vue:110-138`）；页面未放 query 按钮，但查询/详情接口后端要求 `erp:customer:query` |

### TODO

- 官方 DDL 缺失：`允许空`、`默认`、所有 `varchar(n)` 长度（name/contact/mobile/telephone/email/fax/tax_no/bank_*）均需按官方 ERP DDL 确认。
- 客户名称/手机号/电话是否应唯一：`createCustomer` 直接 insert，无任何查重（`SVC/ErpCustomerServiceImpl.java:34-40`），源码不能证明业务唯一性。
- `tax_percent` 精度：DO 仅 `BigDecimal` 未声明 scale（`DO/ErpCustomerDO.java:76`），前端输入 `precision=2`（`V/customer/data.ts:101-109`），DB 是否应为 `numeric(?,2)` 待确认。

---

## 表 erp_sale_order（销售订单）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleOrderDO`（extends BaseDO；`@TableName(value = "erp_sale_order")`、`@KeySequence("erp_sale_order_seq")`，`DO/ErpSaleOrderDO.java:18-19,26`）
- **来源**：`DO/ErpSaleOrderDO.java:18,26`；`MAP/ErpSaleOrderMapper.java:24`；`CTRL/ErpSaleOrderController.java:46`；`V/order/data.ts:19,183,269,379`（页面 `V/order/index.vue`；API `A/order/index.ts:52-93`）
- **业务说明**：销售订单主表，记录客户、销售员、结算账户、下单时间、金额汇总、累计出库/退货数量与审核状态。

### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 | 否（主键） | 序列 `erp_sale_order_seq` | 编号 | 无 | `DO/ErpSaleOrderDO.java:32` |
| 2 | no | no | String | varchar(64)（TODO 长度） | 未知 | 未知 | 销售订单号，`XSDD` + yyyyMMdd + 6 位 | 生成算法 `_ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/dal/redis/no/ErpNoRedisDAO.java:44,86-94` | `DO/ErpSaleOrderDO.java:36` |
| 3 | status | status | Integer | int2 | 未知 | 未知 | 销售状态 | `ErpAuditStatus`（10 未审核 / 20 已审核，`ENUM/ErpAuditStatus.java:20-21`） | `DO/ErpSaleOrderDO.java:42` |
| 4 | customer_id | customerId | Long | int8 | 未知 | 未知 | 客户编号 | → `erp_customer.id`（`DO/ErpSaleOrderDO.java:46`） | `DO/ErpSaleOrderDO.java:48` |
| 5 | account_id | accountId | Long | int8 | 未知 | 未知 | 结算账户编号 | → `erp_account.id`（跨域；`DO/ErpSaleOrderDO.java:52`） | `DO/ErpSaleOrderDO.java:54` |
| 6 | sale_user_id | saleUserId | Long | int8 | 未知 | 未知 | 销售员编号 | → `system_users.id`（AdminUserDO，`DO/ErpSaleOrderDO.java:58`） | `DO/ErpSaleOrderDO.java:60` |
| 7 | order_time | orderTime | LocalDateTime | timestamp | 未知 | 未知 | 下单时间 | 无 | `DO/ErpSaleOrderDO.java:64`；必填 `VO/order/ErpSaleOrderSaveReqVO.java:23` |
| 8 | total_count | totalCount | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 合计数量 | 无 | `DO/ErpSaleOrderDO.java:69` |
| 9 | total_price | totalPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 最终合计价格（元）；= totalProductPrice + totalTaxPrice - discountPrice | 无 | `DO/ErpSaleOrderDO.java:75` |
| 10 | total_product_price | totalProductPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 合计产品价格（元） | 无 | `DO/ErpSaleOrderDO.java:80` |
| 11 | total_tax_price | totalTaxPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 合计税额（元） | 无 | `DO/ErpSaleOrderDO.java:84` |
| 12 | discount_percent | discountPercent | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 优惠率，百分比 | 无 | `DO/ErpSaleOrderDO.java:88` |
| 13 | discount_price | discountPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 优惠金额（元）；= (totalProductPrice + totalTaxPrice) * discountPercent | 无 | `DO/ErpSaleOrderDO.java:94` |
| 14 | deposit_price | depositPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 定金金额（元） | 无 | `DO/ErpSaleOrderDO.java:98` |
| 15 | file_url | fileUrl | String | varchar(512)（TODO 长度） | 未知 | 未知 | 附件地址 | 无 | `DO/ErpSaleOrderDO.java:103` |
| 16 | remark | remark | String | varchar(500)（TODO 长度） | 未知 | 未知 | 备注 | 无 | `DO/ErpSaleOrderDO.java:107` |
| 17 | out_count | outCount | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 销售出库累计数量 | 无 | `DO/ErpSaleOrderDO.java:113` |
| 18 | return_count | returnCount | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 销售退货累计数量 | 无 | `DO/ErpSaleOrderDO.java:119` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 唯一索引 | no | 单号生成后 `selectByNo` 查重，重复抛 `SALE_ORDER_NO_EXISTS`：`MAP/ErpSaleOrderMapper.java:72-74`、`SVC/ErpSaleOrderServiceImpl.java:81-83` |
| 普通索引 | customer_id | 分页等值条件 `eqIfPresent(customerId)`：`MAP/ErpSaleOrderMapper.java:27` |
| 普通索引 | order_time | 分页范围条件 `betweenIfPresent(orderTime)`：`MAP/ErpSaleOrderMapper.java:28` |
| 普通索引 | status | 分页等值条件 + 可出库/可退货固定 `status = 20`：`MAP/ErpSaleOrderMapper.java:29,51,56` |
| 普通索引 | creator | 分页等值条件 `eqIfPresent(creator)`：`MAP/ErpSaleOrderMapper.java:31` |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:sale-order:query | 销售订单分页、详情 | `CTRL/ErpSaleOrderController.java:98,118` | 673 |
| erp:sale-order:create | 创建销售订单 | `CTRL/ErpSaleOrderController.java:64` | 674 |
| erp:sale-order:update | 更新销售订单 | `CTRL/ErpSaleOrderController.java:71` | 675 |
| erp:sale-order:delete | 删除销售订单（`ids` 批量） | `CTRL/ErpSaleOrderController.java:89` | 676 |
| erp:sale-order:export | 导出销售订单 Excel | `CTRL/ErpSaleOrderController.java:126` | 677 |
| erp:sale-order:update-status | 审核/反审核 | `CTRL/ErpSaleOrderController.java:79` | 678 |

> 菜单/按钮来源：`S:3900`（销售订单菜单 672，component `erp/sale/order/index`）、`S:3901-3906`（按钮 673-678）。

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| erp_audit_status | 10 | 未审核 | `ENUM/ErpAuditStatus.java:20`；`V/order/data.ts:333,454-457`；`S:868`（已存在，dict_type 见 `S:2698`） |
| erp_audit_status | 20 | 已审核 | `ENUM/ErpAuditStatus.java:21`；`V/order/data.ts:333,454-457`；`S:869`（已存在） |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 销售订单（`V/order/index.vue`；表单 `V/order/modules/form.vue`；明细 `V/order/modules/item-form.vue`） | `erp/sale/order/index` | `GET /erp/sale-order/page`；`GET /erp/sale-order/get`；`POST /erp/sale-order/create`；`PUT /erp/sale-order/update`；`PUT /erp/sale-order/update-status`；`DELETE /erp/sale-order/delete`；`GET /erp/sale-order/export-excel`（`A/order/index.ts:52-93`）；表单下拉：`GET /erp/customer/simple-list`、`GET /system/user/simple-list`、`GET /erp/account/simple-list`、`GET /erp/product/simple-list`、`GET /erp/stock/get-count` | 按钮：`erp:sale-order:create`、`export`、`delete`、`query`、`update`、`update-status`（`V/order/index.vue:153-215`）；编辑按钮仅 `status !== 20` 时显示 |

### TODO

- 官方 DDL 缺失：`允许空`、`默认`、所有 `varchar(n)` 长度未知。
- 金额/数量精度未知：服务端 `MoneyUtils.priceMultiply`/`priceMultiplyPercent` 统一 `setScale(2, HALF_UP)`（`_ref/ruoyi-vue-pro/yudao-framework/yudao-common/src/main/java/cn/iocoder/yudao/framework/common/util/number/MoneyUtils.java:107-108,141-146,157-162`），前端数量 3 位、金额 2 位（`frontend/packages/@core/base/shared/src/utils/formatNumber.ts:103-104`），但 DB 精度需官方 DDL 确认；暂按 `numeric(24,6)`。
- `out_count` / `return_count` 新建时未赋值（`SVC/ErpSaleOrderServiceImpl.java:86-92` 仅写金额与状态），DB 是否有 `DEFAULT 0` 未知；反审核处 `compareTo` 无 null 兜底（`SVC/ErpSaleOrderServiceImpl.java:149,153`）。
- `no` 是否已有数据库唯一索引：源码只有应用层 `selectByNo` 查重（`SVC/ErpSaleOrderServiceImpl.java:81-83`），需与官方 DDL 核对。
- `productId` 过滤依赖明细表 `LEFT JOIN + GROUP BY`（`MAP/ErpSaleOrderMapper.java:59-63`），该查询索引方案需与 `erp_sale_order_items` 联合确认。

---

## 表 erp_sale_order_items（销售订单项）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleOrderItemDO`（extends BaseDO；`@TableName("erp_sale_order_items")`、`@KeySequence("erp_sale_order_items_seq")`，`DO/ErpSaleOrderItemDO.java:17-18,25`）
- **来源**：`DO/ErpSaleOrderItemDO.java:17,25`；`MAP/ErpSaleOrderItemMapper.java:18`；`CTRL/ErpSaleOrderController.java:95-162`（明细随订单接口返回）；`V/order/data.ts:183-266`（`V/order/modules/item-form.vue`）
- **业务说明**：销售订单产品明细，记录产品、单位、单价、数量、税率与金额，并累计该订单项的出库/退货数量。

### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 | 否（主键） | 序列 `erp_sale_order_items_seq` | 编号 | 无 | `DO/ErpSaleOrderItemDO.java:31` |
| 2 | order_id | orderId | Long | int8 | 未知 | 未知 | 销售订单编号 | → `erp_sale_order.id`（`DO/ErpSaleOrderItemDO.java:35`） | `DO/ErpSaleOrderItemDO.java:37` |
| 3 | product_id | productId | Long | int8 | 未知 | 未知 | 产品编号 | → `erp_product.id`（`DO/ErpSaleOrderItemDO.java:41`） | `DO/ErpSaleOrderItemDO.java:43` |
| 4 | product_unit_id | productUnitId | Long | int8 | 未知 | 未知 | 产品单位单位（注释原文如此） | 冗余 `erp_product.unit_id` → `erp_product_unit.id`（`DO/ErpSaleOrderItemDO.java:47`） | `DO/ErpSaleOrderItemDO.java:49` |
| 5 | product_price | productPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 产品单位单价（元） | 无 | `DO/ErpSaleOrderItemDO.java:54` |
| 6 | count | count | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 数量 | 无 | `DO/ErpSaleOrderItemDO.java:58`；必填 `VO/order/ErpSaleOrderSaveReqVO.java:65` |
| 7 | total_price | totalPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 总价（元）；= productPrice * count | 无 | `DO/ErpSaleOrderItemDO.java:64` |
| 8 | tax_percent | taxPercent | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 税率，百分比 | 无 | `DO/ErpSaleOrderItemDO.java:68` |
| 9 | tax_price | taxPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 税额（元）；= totalPrice * taxPercent | 无 | `DO/ErpSaleOrderItemDO.java:74` |
| 10 | remark | remark | String | varchar(500)（TODO 长度） | 未知 | 未知 | 备注 | 无 | `DO/ErpSaleOrderItemDO.java:79` |
| 11 | out_count | outCount | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 销售出库数量 | 无 | `DO/ErpSaleOrderItemDO.java:85` |
| 12 | return_count | returnCount | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 销售退货数量 | 无 | `DO/ErpSaleOrderItemDO.java:91` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 普通索引 | order_id | 按订单查明细、按订单删除：`MAP/ErpSaleOrderItemMapper.java:18-20,22-24,26-28` |
| 普通索引 | product_id | 订单分页按产品过滤时 JOIN 明细：`MAP/ErpSaleOrderMapper.java:60-61` |
| 普通索引（可选复合） | (order_id, product_id) | 同时覆盖 `order_id = ?` 与 `product_id = ?` 的 JOIN 过滤：`MAP/ErpSaleOrderMapper.java:60-61`；是否可升级为唯一键见 TODO |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| —（无独立权限，随主单） | 明细无独立 Controller/接口，随 `erp:sale-order:*` 主单接口读写 | `CTRL/ErpSaleOrderController.java:62-126` | — |

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| — | — | — | 表内无字典字段（仅随主单 `status` 展示） |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 销售订单明细子表（`V/order/modules/item-form.vue`，内嵌于订单弹窗） | 无独立菜单（父页面 `erp/sale/order/index`） | 明细随 `GET /erp/sale-order/get`、`GET /erp/sale-order/page` 返回；产品下拉 `GET /erp/product/simple-list`；库存 `GET /erp/stock/get-count`（`V/order/modules/item-form.vue:16-17,162,219`） | 随父页面 `erp:sale-order:create` / `update` / `query` |

### TODO

- 官方 DDL 缺失：`允许空`、`默认`、`varchar(n)` 长度未知；金额/数量精度未知，暂按 `numeric(24,6)`。
- `(order_id, product_id)` 是否应唯一（同一订单同一产品是否允许多行）：源码无校验，明细按 id diff 更新（`SVC/ErpSaleOrderServiceImpl.java:183-200`），需业务确认。
- `out_count` / `return_count` 在创建订单明细时未赋值（`SVC/ErpSaleOrderServiceImpl.java:165-181`），DB 默认值未知。

---

## 表 erp_sale_out（销售出库）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleOutDO`（extends BaseDO；`@TableName(value = "erp_sale_out")`、`@KeySequence("erp_sale_out_seq")`，`DO/ErpSaleOutDO.java:18-19,26`）
- **来源**：`DO/ErpSaleOutDO.java:18,26`；`MAP/ErpSaleOutMapper.java:25`；`CTRL/ErpSaleOutController.java:47`；`V/out/data.ts:20,229,338,462,542`（页面 `V/out/index.vue`；API `A/out/index.ts:52-97`）
- **业务说明**：销售出库单主表，按已审核销售订单生成，记录客户、结算账户、出库时间、金额汇总、已收款金额与审核状态。

### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 | 否（主键） | 序列 `erp_sale_out_seq` | 编号 | 无 | `DO/ErpSaleOutDO.java:32` |
| 2 | no | no | String | varchar(64)（TODO 长度） | 未知 | 未知 | 销售出库单号，`XSCK` + yyyyMMdd + 6 位 | 生成算法 `_ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/dal/redis/no/ErpNoRedisDAO.java:48,86-94` | `DO/ErpSaleOutDO.java:36` |
| 3 | status | status | Integer | int2 | 未知 | 未知 | 出库状态 | `ErpAuditStatus`（10 未审核 / 20 已审核，`ENUM/ErpAuditStatus.java:20-21`） | `DO/ErpSaleOutDO.java:42` |
| 4 | customer_id | customerId | Long | int8 | 未知 | 未知 | 客户编号 | → `erp_customer.id`（`DO/ErpSaleOutDO.java:46`） | `DO/ErpSaleOutDO.java:48` |
| 5 | account_id | accountId | Long | int8 | 未知 | 未知 | 结算账户编号 | → `erp_account.id`（跨域；`DO/ErpSaleOutDO.java:52`） | `DO/ErpSaleOutDO.java:54` |
| 6 | sale_user_id | saleUserId | Long | int8 | 未知 | 未知 | 销售员编号 | → `system_users.id`（AdminUserDO，`DO/ErpSaleOutDO.java:58`） | `DO/ErpSaleOutDO.java:60` |
| 7 | out_time | outTime | LocalDateTime | timestamp | 未知 | 未知 | 出库时间 | 无 | `DO/ErpSaleOutDO.java:64`；必填 `VO/out/ErpSaleOutSaveReqVO.java:25` |
| 8 | order_id | orderId | Long | int8 | 未知 | 未知 | 销售订单编号 | → `erp_sale_order.id`（`DO/ErpSaleOutDO.java:69`） | `DO/ErpSaleOutDO.java:71` |
| 9 | order_no | orderNo | String | varchar(64)（TODO 长度） | 未知 | 未知 | 销售订单号（冗余） | 冗余 `erp_sale_order.no`（`DO/ErpSaleOutDO.java:75`） | `DO/ErpSaleOutDO.java:77` |
| 10 | total_count | totalCount | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 合计数量 | 无 | `DO/ErpSaleOutDO.java:82` |
| 11 | total_price | totalPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 最终合计价格（元）；= totalProductPrice + totalTaxPrice - discountPrice + otherPrice | 无 | `DO/ErpSaleOutDO.java:88` |
| 12 | receipt_price | receiptPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 已收款金额（元） | 与 `ErpFinanceReceiptDO` 结合（`DO/ErpSaleOutDO.java:92`） | `DO/ErpSaleOutDO.java:94` |
| 13 | total_product_price | totalProductPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 合计产品价格（元） | 无 | `DO/ErpSaleOutDO.java:99` |
| 14 | total_tax_price | totalTaxPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 合计税额（元） | 无 | `DO/ErpSaleOutDO.java:103` |
| 15 | discount_percent | discountPercent | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 优惠率，百分比 | 无 | `DO/ErpSaleOutDO.java:107` |
| 16 | discount_price | discountPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 优惠金额（元） | 无 | `DO/ErpSaleOutDO.java:113` |
| 17 | other_price | otherPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 其它金额（元） | 无 | `DO/ErpSaleOutDO.java:117` |
| 18 | file_url | fileUrl | String | varchar(512)（TODO 长度） | 未知 | 未知 | 附件地址 | 无 | `DO/ErpSaleOutDO.java:122` |
| 19 | remark | remark | String | varchar(500)（TODO 长度） | 未知 | 未知 | 备注 | 无 | `DO/ErpSaleOutDO.java:126` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 唯一索引 | no | 单号生成后 `selectByNo` 查重，重复抛 `SALE_OUT_NO_EXISTS`：`MAP/ErpSaleOutMapper.java:62-64`、`SVC/ErpSaleOutServiceImpl.java:86-89` |
| 普通索引 | customer_id | 分页等值条件 `eqIfPresent(customerId)`：`MAP/ErpSaleOutMapper.java:28` |
| 普通索引 | out_time | 分页范围条件 `betweenIfPresent(outTime)`：`MAP/ErpSaleOutMapper.java:29` |
| 普通索引 | status | 分页等值条件 + 可收款固定 `status = 20`：`MAP/ErpSaleOutMapper.java:30,45` |
| 普通索引 | creator | 分页等值条件 `eqIfPresent(creator)`：`MAP/ErpSaleOutMapper.java:32` |
| 普通索引 | account_id | 分页等值条件 `eqIfPresent(accountId)`：`MAP/ErpSaleOutMapper.java:33` |
| 普通索引 | order_id | 按订单重算出库数量 `selectList(orderId)`：`MAP/ErpSaleOutMapper.java:66-68`；服务 `SVC/ErpSaleOutServiceImpl.java:136-138,262-270` |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:sale-out:query | 销售出库分页、详情 | `CTRL/ErpSaleOutController.java:99,119` | 687 |
| erp:sale-out:create | 创建销售出库 | `CTRL/ErpSaleOutController.java:65` | 688 |
| erp:sale-out:update | 更新销售出库 | `CTRL/ErpSaleOutController.java:72` | 689 |
| erp:sale-out:delete | 删除销售出库（`ids` 批量） | `CTRL/ErpSaleOutController.java:90` | 690 |
| erp:sale-out:export | 导出销售出库 Excel | `CTRL/ErpSaleOutController.java:127` | 691 |
| erp:sale-out:update-status | 审核/反审核（同时触发库存扣减/回补） | `CTRL/ErpSaleOutController.java:80` | 692 |

> 菜单/按钮来源：`S:3914`（销售出库菜单 686，component `erp/sale/out/index`）、`S:3915-3920`（按钮 687-692）。

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| erp_audit_status | 10 | 未审核 | `ENUM/ErpAuditStatus.java:20`；`V/out/data.ts:444,527-530`；`S:868`（已存在） |
| erp_audit_status | 20 | 已审核 | `ENUM/ErpAuditStatus.java:21`；`V/out/data.ts:444,527-530`；`S:869`（已存在） |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 销售出库（`V/out/index.vue`；表单 `V/out/modules/form.vue`；明细 `V/out/modules/item-form.vue`；订单选择 `V/out/modules/sale-order-select.vue`） | `erp/sale/out/index` | `GET /erp/sale-out/page`；`GET /erp/sale-out/get`；`POST /erp/sale-out/create`；`PUT /erp/sale-out/update`；`PUT /erp/sale-out/update-status`；`DELETE /erp/sale-out/delete`；`GET /erp/sale-out/export-excel`（`A/out/index.ts:52-97`）；订单选择 `GET /erp/sale-order/page`（带 `outEnable=true`，`V/out/modules/sale-order-select.vue:46-50`）；下拉：`/erp/product/simple-list`、`/erp/warehouse/simple-list`、`/erp/customer/simple-list`、`/erp/account/simple-list`、`/system/user/simple-list`；库存 `GET /erp/stock/get`（productId+warehouseId） | 按钮：`erp:sale-out:create`、`export`、`delete`、`query`、`update`、`update-status`（`V/out/index.vue:150-212`）；跨模块取数另需 `erp:sale-order:query`（订单选择 `GET /erp/sale-order/page`，`CTRL/ErpSaleOrderController.java:116-118`）、`erp:stock:query`（库存 `GET /erp/stock/get`，`CTRL/ErpStockController.java:55,62`） |

### TODO

- 官方 DDL 缺失：`允许空`、`默认`、所有 `varchar(n)` 长度未知。
- 金额/数量精度未知：服务端按 `setScale(2, HALF_UP)` 计算（`_ref/.../MoneyUtils.java:107-108,141-146`），DB 精度待官方 DDL 确认；暂按 `numeric(24,6)`。
- `receipt_price` 创建时未显式赋值（`SVC/ErpSaleOutServiceImpl.java:93-99`），DB 是否有 `DEFAULT 0` 未知；收款回写与反审核处 `compareTo` 无 null 兜底（`SVC/ErpSaleOutServiceImpl.java:175,201`）。
- `receipt_status`（未收款/部分收款/全部收款）只是前端硬编码 0/1/2（`V/out/data.ts:430-436`），无 dict_type；是否应落字典待确认。
- `order_no` 前端用 Input 查询（`V/out/data.ts:419`），后端为两侧通配 LIKE（`MAP/ErpSaleOutMapper.java:34`），普通索引无法命中；是否改为前缀/等值匹配待确认。

---

## 表 erp_sale_out_items（销售出库项）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleOutItemDO`（extends BaseDO；`@TableName("erp_sale_out_items")`、`@KeySequence("erp_sale_out_items_seq")`，`DO/ErpSaleOutItemDO.java:19-20,27`）
- **来源**：`DO/ErpSaleOutItemDO.java:19,27`；`MAP/ErpSaleOutItemMapper.java:25`；`CTRL/ErpSaleOutController.java:96-163`（明细随出库接口返回）；`V/out/data.ts:229-335`（`V/out/modules/item-form.vue`）
- **业务说明**：销售出库产品明细，关联订单项，记录仓库/产品/数量/金额，用于审核时扣减库存并按订单项回写出库数量。

### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 | 否（主键） | 序列 `erp_sale_out_items_seq` | 编号 | 无 | `DO/ErpSaleOutItemDO.java:33` |
| 2 | out_id | outId | Long | int8 | 未知 | 未知 | 销售出库编号 | → `erp_sale_out.id`（DO 注释写 `ErpStockOutDO##getId()`，疑笔误，见 TODO） | `DO/ErpSaleOutItemDO.java:39` |
| 3 | order_item_id | orderItemId | Long | int8 | 未知 | 未知 | 销售订单项编号 | → `erp_sale_order_items.id`（`DO/ErpSaleOutItemDO.java:43`） | `DO/ErpSaleOutItemDO.java:46` |
| 4 | warehouse_id | warehouseId | Long | int8 | 未知 | 未知 | 仓库编号 | → `erp_warehouse.id`（`DO/ErpSaleOutItemDO.java:50`） | `DO/ErpSaleOutItemDO.java:52` |
| 5 | product_id | productId | Long | int8 | 未知 | 未知 | 产品编号 | → `erp_product.id`（`DO/ErpSaleOutItemDO.java:56`） | `DO/ErpSaleOutItemDO.java:58` |
| 6 | product_unit_id | productUnitId | Long | int8 | 未知 | 未知 | 产品单位单位（注释原文如此） | 冗余 `erp_product.unit_id` → `erp_product_unit.id`（`DO/ErpSaleOutItemDO.java:62`） | `DO/ErpSaleOutItemDO.java:64` |
| 7 | product_price | productPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 产品单位单价（元） | 无 | `DO/ErpSaleOutItemDO.java:69` |
| 8 | count | count | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 数量 | 无 | `DO/ErpSaleOutItemDO.java:73`；必填 `VO/out/ErpSaleOutSaveReqVO.java:73` |
| 9 | total_price | totalPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 总价（元）；= productPrice * count | 无 | `DO/ErpSaleOutItemDO.java:79` |
| 10 | tax_percent | taxPercent | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 税率，百分比 | 无 | `DO/ErpSaleOutItemDO.java:83` |
| 11 | tax_price | taxPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 税额（元）；= totalPrice * taxPercent | 无 | `DO/ErpSaleOutItemDO.java:89` |
| 12 | remark | remark | String | varchar(500)（TODO 长度） | 未知 | 未知 | 备注 | 无 | `DO/ErpSaleOutItemDO.java:94` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 普通索引 | out_id | 按出库单查/删明细：`MAP/ErpSaleOutItemMapper.java:25-27,29-31,33-35` |
| 普通索引 | order_item_id | 汇总订单项出库数量：`SELECT order_item_id, SUM(count) ... GROUP BY order_item_id`，`MAP/ErpSaleOutItemMapper.java:48-51` |
| 普通索引 | warehouse_id | 出库分页按仓库 JOIN 明细过滤：`MAP/ErpSaleOutMapper.java:49-51` |
| 普通索引 | product_id | 出库分页按产品 JOIN 明细过滤：`MAP/ErpSaleOutMapper.java:49-51` |
| 普通索引（可选复合） | (out_id, order_item_id) | 同时覆盖 `out_id IN (...)` 与 `GROUP BY order_item_id` 的汇总查询：`MAP/ErpSaleOutItemMapper.java:48-51` |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| —（无独立权限，随主单） | 明细无独立 Controller/接口，随 `erp:sale-out:*` 主单接口读写 | `CTRL/ErpSaleOutController.java:63-127` | — |

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| — | — | — | 表内无字典字段 |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 销售出库明细子表（`V/out/modules/item-form.vue`，内嵌于出库弹窗） | 无独立菜单（父页面 `erp/sale/out/index`） | 明细随 `GET /erp/sale-out/get`、`GET /erp/sale-out/page` 返回；产品下拉 `GET /erp/product/simple-list`；仓库下拉 `GET /erp/warehouse/simple-list`；库存 `GET /erp/stock/get`（`V/out/modules/item-form.vue:15-17,97,165,227-228`） | 随父页面 `erp:sale-out:create` / `update` / `query` |

### TODO

- 官方 DDL 缺失：`允许空`、`默认`、`varchar(n)` 长度未知；金额/数量精度未知，暂按 `numeric(24,6)`。
- `out_id` 的 DO 注释关联写为 `ErpStockOutDO##getId()`（`DO/ErpSaleOutItemDO.java:37`），疑似笔误；Mapper 实际以 `out_id = erp_sale_out.id` 使用（`MAP/ErpSaleOutItemMapper.java:48-51`、`MAP/ErpSaleOutMapper.java:49`），需确认修正注释。

---

## 表 erp_sale_return（销售退货）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleReturnDO`（extends BaseDO；`@TableName(value = "erp_sale_return")`、`@KeySequence("erp_sale_return_seq")`，`DO/ErpSaleReturnDO.java:18-19,26`）
- **来源**：`DO/ErpSaleReturnDO.java:18,26`；`MAP/ErpSaleReturnMapper.java:26`；`CTRL/ErpSaleReturnController.java:47`；`V/return/data.ts:20,222,331,449,529`（页面 `V/return/index.vue`；API `A/return/index.ts:52-99`）
- **业务说明**：销售退货单主表，按已审核销售订单生成，记录客户、结算账户、退货时间、金额汇总、已退款金额与审核状态。

### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 | 否（主键） | 序列 `erp_sale_return_seq` | 编号 | 无 | `DO/ErpSaleReturnDO.java:32` |
| 2 | no | no | String | varchar(64)（TODO 长度） | 未知 | 未知 | 销售退货单号，`XSTH` + yyyyMMdd + 6 位 | 生成算法 `_ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/dal/redis/no/ErpNoRedisDAO.java:52,86-94` | `DO/ErpSaleReturnDO.java:36` |
| 3 | status | status | Integer | int2 | 未知 | 未知 | 退货状态 | `ErpAuditStatus`（10 未审核 / 20 已审核，`ENUM/ErpAuditStatus.java:20-21`） | `DO/ErpSaleReturnDO.java:42` |
| 4 | customer_id | customerId | Long | int8 | 未知 | 未知 | 客户编号 | → `erp_customer.id`（`DO/ErpSaleReturnDO.java:46`） | `DO/ErpSaleReturnDO.java:48` |
| 5 | account_id | accountId | Long | int8 | 未知 | 未知 | 结算账户编号 | → `erp_account.id`（跨域；`DO/ErpSaleReturnDO.java:52`） | `DO/ErpSaleReturnDO.java:54` |
| 6 | sale_user_id | saleUserId | Long | int8 | 未知 | 未知 | 销售员编号 | → `system_users.id`（AdminUserDO，`DO/ErpSaleReturnDO.java:58`） | `DO/ErpSaleReturnDO.java:60` |
| 7 | return_time | returnTime | LocalDateTime | timestamp | 未知 | 未知 | 退货时间 | 无 | `DO/ErpSaleReturnDO.java:64`；必填 `VO/returns/ErpSaleReturnSaveReqVO.java:25` |
| 8 | order_id | orderId | Long | int8 | 未知 | 未知 | 销售订单编号 | → `erp_sale_order.id`（`DO/ErpSaleReturnDO.java:69`） | `DO/ErpSaleReturnDO.java:71` |
| 9 | order_no | orderNo | String | varchar(64)（TODO 长度） | 未知 | 未知 | 销售订单号（冗余） | 冗余 `erp_sale_order.no`（`DO/ErpSaleReturnDO.java:75`） | `DO/ErpSaleReturnDO.java:77` |
| 10 | total_count | totalCount | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 合计数量 | 无 | `DO/ErpSaleReturnDO.java:82` |
| 11 | total_price | totalPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 最终合计价格（元）；= totalProductPrice + totalTaxPrice - discountPrice + otherPrice | 无 | `DO/ErpSaleReturnDO.java:88` |
| 12 | refund_price | refundPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 已退款金额（元） | 与 `ErpFinanceReceiptDO` 结合（`DO/ErpSaleReturnDO.java:92`） | `DO/ErpSaleReturnDO.java:94` |
| 13 | total_product_price | totalProductPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 合计产品价格（元） | 无 | `DO/ErpSaleReturnDO.java:99` |
| 14 | total_tax_price | totalTaxPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 合计税额（元） | 无 | `DO/ErpSaleReturnDO.java:103` |
| 15 | discount_percent | discountPercent | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 优惠率，百分比 | 无 | `DO/ErpSaleReturnDO.java:107` |
| 16 | discount_price | discountPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 优惠金额（元） | 无 | `DO/ErpSaleReturnDO.java:113` |
| 17 | other_price | otherPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 其它金额（元） | 无 | `DO/ErpSaleReturnDO.java:117` |
| 18 | file_url | fileUrl | String | varchar(512)（TODO 长度） | 未知 | 未知 | 附件地址 | 无 | `DO/ErpSaleReturnDO.java:122` |
| 19 | remark | remark | String | varchar(500)（TODO 长度） | 未知 | 未知 | 备注 | 无 | `DO/ErpSaleReturnDO.java:126` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 唯一索引 | no | 单号生成后 `selectByNo` 查重，重复抛 `SALE_RETURN_NO_EXISTS`：`MAP/ErpSaleReturnMapper.java:63-65`、`SVC/ErpSaleReturnServiceImpl.java:86-89` |
| 普通索引 | customer_id | 分页等值条件 `eqIfPresent(customerId)`：`MAP/ErpSaleReturnMapper.java:29` |
| 普通索引 | return_time | 分页范围条件 `betweenIfPresent(returnTime)`：`MAP/ErpSaleReturnMapper.java:30` |
| 普通索引 | status | 分页等值条件：`MAP/ErpSaleReturnMapper.java:31`（可退款分支的状态条件存在笔误，见 TODO） |
| 普通索引 | creator | 分页等值条件 `eqIfPresent(creator)`：`MAP/ErpSaleReturnMapper.java:33` |
| 普通索引 | account_id | 分页等值条件 `eqIfPresent(accountId)`：`MAP/ErpSaleReturnMapper.java:34` |
| 普通索引 | order_id | 按订单重算退货数量 `selectList(orderId)`：`MAP/ErpSaleReturnMapper.java:67-69`；服务 `SVC/ErpSaleReturnServiceImpl.java:136-138,262-270` |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:sale-return:query | 销售退货分页、详情 | `CTRL/ErpSaleReturnController.java:99,119` | 694 |
| erp:sale-return:create | 创建销售退货 | `CTRL/ErpSaleReturnController.java:65` | 695 |
| erp:sale-return:update | 更新销售退货 | `CTRL/ErpSaleReturnController.java:72` | 696 |
| erp:sale-return:delete | 删除销售退货（`ids` 批量） | `CTRL/ErpSaleReturnController.java:90` | 697 |
| erp:sale-return:export | 导出销售退货 Excel | `CTRL/ErpSaleReturnController.java:127` | 698 |
| erp:sale-return:update-status | 审核/反审核（同时触发退货入库/回滚） | `CTRL/ErpSaleReturnController.java:80` | 699 |

> 菜单/按钮来源：`S:3921`（销售退货菜单 693，component `erp/sale/return/index`）、`S:3922-3927`（按钮 694-699）。

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| erp_audit_status | 10 | 未审核 | `ENUM/ErpAuditStatus.java:20`；`V/return/data.ts:431,514-517`；`S:868`（已存在） |
| erp_audit_status | 20 | 已审核 | `ENUM/ErpAuditStatus.java:21`；`V/return/data.ts:431,514-517`；`S:869`（已存在） |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 销售退货（`V/return/index.vue`；表单 `V/return/modules/form.vue`；明细 `V/return/modules/item-form.vue`；订单选择 `V/return/modules/sale-order-select.vue`） | `erp/sale/return/index` | `GET /erp/sale-return/page`；`GET /erp/sale-return/get`；`POST /erp/sale-return/create`；`PUT /erp/sale-return/update`；`PUT /erp/sale-return/update-status`；`DELETE /erp/sale-return/delete`；`GET /erp/sale-return/export-excel`（`A/return/index.ts:52-99`）；订单选择 `GET /erp/sale-order/page`（带 `returnEnable=true`，`V/return/modules/sale-order-select.vue:46-50`）；下拉：`/erp/product/simple-list`、`/erp/warehouse/simple-list`、`/erp/customer/simple-list`、`/erp/account/simple-list`、`/system/user/simple-list`；库存 `GET /erp/stock/get` | 按钮：`erp:sale-return:create`、`export`、`delete`、`query`、`update`、`update-status`（`V/return/index.vue:153-215`）；跨模块取数另需 `erp:sale-order:query`（订单选择 `GET /erp/sale-order/page`，`CTRL/ErpSaleOrderController.java:116-118`）、`erp:stock:query`（库存 `GET /erp/stock/get`，`CTRL/ErpStockController.java:55,62`） |

### TODO

- 官方 DDL 缺失：`允许空`、`默认`、所有 `varchar(n)` 长度未知。
- 金额/数量精度未知：服务端按 `setScale(2, HALF_UP)` 计算（`_ref/.../MoneyUtils.java:107-108,141-146`），DB 精度待官方 DDL 确认；暂按 `numeric(24,6)`。
- `refund_price` 创建时未显式赋值（`SVC/ErpSaleReturnServiceImpl.java:93-99`），DB 是否有 `DEFAULT 0` 未知；退款回写与反审核处 `compareTo` 无 null 兜底（`SVC/ErpSaleReturnServiceImpl.java:175,201`）。
- `refund_status`（未退款/部分退款/全部退款）只是前端硬编码 0/1/2（`V/return/data.ts:417-423`），无 dict_type；是否应落字典待确认。
- `refund_enable=true` 分支误用 `ErpSaleOutDO::getStatus`（`MAP/ErpSaleReturnMapper.java:45-48`），当前 wrapper 为 `MPJLambdaWrapperX<ErpSaleReturnDO>`，疑似复制笔误，需确认是否应改为 `ErpSaleReturnDO::getStatus`。

---

## 表 erp_sale_return_items（销售退货项）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleReturnItemDO`（extends BaseDO；`@TableName("erp_sale_return_items")`、`@KeySequence("erp_sale_return_items_seq")`，`DO/ErpSaleReturnItemDO.java:18-19,26`）
- **来源**：`DO/ErpSaleReturnItemDO.java:18,26`；`MAP/ErpSaleReturnItemMapper.java:25`；`CTRL/ErpSaleReturnController.java:96-163`（明细随退货接口返回）；`V/return/data.ts:222-329`（`V/return/modules/item-form.vue`）
- **业务说明**：销售退货产品明细，关联订单项，记录仓库/产品/数量/金额，用于审核时退货入库并按订单项回写退货数量。

### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 | 否（主键） | 序列 `erp_sale_return_items_seq` | 编号 | 无 | `DO/ErpSaleReturnItemDO.java:32` |
| 2 | return_id | returnId | Long | int8 | 未知 | 未知 | 销售退货编号 | → `erp_sale_return.id`（DO 注释写 `ErpSaleReturnDO##getId()`，疑笔误，见 TODO） | `DO/ErpSaleReturnItemDO.java:38` |
| 3 | order_item_id | orderItemId | Long | int8 | 未知 | 未知 | 销售订单项编号 | → `erp_sale_order_items.id`（`DO/ErpSaleReturnItemDO.java:42`） | `DO/ErpSaleReturnItemDO.java:45` |
| 4 | warehouse_id | warehouseId | Long | int8 | 未知 | 未知 | 仓库编号 | → `erp_warehouse.id`（`DO/ErpSaleReturnItemDO.java:49`） | `DO/ErpSaleReturnItemDO.java:51` |
| 5 | product_id | productId | Long | int8 | 未知 | 未知 | 产品编号 | → `erp_product.id`（`DO/ErpSaleReturnItemDO.java:55`） | `DO/ErpSaleReturnItemDO.java:57` |
| 6 | product_unit_id | productUnitId | Long | int8 | 未知 | 未知 | 产品单位单位（注释原文如此） | 冗余 `erp_product.unit_id` → `erp_product_unit.id`（`DO/ErpSaleReturnItemDO.java:61`） | `DO/ErpSaleReturnItemDO.java:63` |
| 7 | product_price | productPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 产品单位单价（元） | 无 | `DO/ErpSaleReturnItemDO.java:68` |
| 8 | count | count | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 数量 | 无 | `DO/ErpSaleReturnItemDO.java:72`；必填 `VO/returns/ErpSaleReturnSaveReqVO.java:73` |
| 9 | total_price | totalPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 总价（元）；= productPrice * count | 无 | `DO/ErpSaleReturnItemDO.java:78` |
| 10 | tax_percent | taxPercent | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 税率，百分比 | 无 | `DO/ErpSaleReturnItemDO.java:82` |
| 11 | tax_price | taxPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 税额（元）；= totalPrice * taxPercent | 无 | `DO/ErpSaleReturnItemDO.java:88` |
| 12 | remark | remark | String | varchar(500)（TODO 长度） | 未知 | 未知 | 备注 | 无 | `DO/ErpSaleReturnItemDO.java:93` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 普通索引 | return_id | 按退货单查/删明细：`MAP/ErpSaleReturnItemMapper.java:25-27,29-31,33-35` |
| 普通索引 | order_item_id | 汇总订单项退货数量：`SELECT order_item_id, SUM(count) ... GROUP BY order_item_id`，`MAP/ErpSaleReturnItemMapper.java:48-51` |
| 普通索引 | warehouse_id | 退货分页按仓库 JOIN 明细过滤：`MAP/ErpSaleReturnMapper.java:50-52` |
| 普通索引 | product_id | 退货分页按产品 JOIN 明细过滤：`MAP/ErpSaleReturnMapper.java:50-52` |
| 普通索引（可选复合） | (return_id, order_item_id) | 同时覆盖 `return_id IN (...)` 与 `GROUP BY order_item_id` 的汇总查询：`MAP/ErpSaleReturnItemMapper.java:48-51` |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| —（无独立权限，随主单） | 明细无独立 Controller/接口，随 `erp:sale-return:*` 主单接口读写 | `CTRL/ErpSaleReturnController.java:63-127` | — |

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| — | — | — | 表内无字典字段 |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 销售退货明细子表（`V/return/modules/item-form.vue`，内嵌于退货弹窗） | 无独立菜单（父页面 `erp/sale/return/index`） | 明细随 `GET /erp/sale-return/get`、`GET /erp/sale-return/page` 返回；产品下拉 `GET /erp/product/simple-list`；仓库下拉 `GET /erp/warehouse/simple-list`；库存 `GET /erp/stock/get`（`V/return/modules/item-form.vue:15-17,97,165,227-228`） | 随父页面 `erp:sale-return:create` / `update` / `query` |

### TODO

- 官方 DDL 缺失：`允许空`、`默认`、`varchar(n)` 长度未知；金额/数量精度未知，暂按 `numeric(24,6)`。
- `return_id` 的 DO 注释写为 `ErpSaleReturnDO##getId()`（`DO/ErpSaleReturnItemDO.java:36`，双 `#`），疑似笔误；业务关联应为 `erp_sale_return.id`（Mapper 按 `return_id = erp_sale_return.id` JOIN：`MAP/ErpSaleReturnMapper.java:50`），需确认修正注释。

---

## 校验记录

| # | 表 | 问题摘要 | 结论 | 依据 |
|---|---|---|---|---|
| 1 | erp_sale_order_items | “明细按 id diff 更新”引用错位 | fixed | 已核实 `validateSaleOrderItems` 位于 `SVC/ErpSaleOrderServiceImpl.java:165`，真正做 id diff 的 `updateSaleOrderItemList` 位于 `:183-200`，引用已改。 |
| 2 | erp_sale_out | 前端映射多列 `GET /erp/stock/get-count` | fixed | 已核实 `V/out/modules/item-form.vue:16,97,165` 仅调 `getWarehouseStockCount` → `getStockCount(productId, warehouseId)` → `/erp/stock/get`（`api/erp/stock/stock/index.ts:39-46`），V/out 目录无 get-count 调用；已从出库行删除。 |
| 3 | erp_sale_out_items | TODO 的 `ErpSaleOutItemMapper.java:49` 不体现 `out_id` | fixed | 已核实 `:49` 为 `select("order_item_id, SUM(count) AS sum_count")`，`:51` 为 `.in("out_id", outIds)`；引用已改为 `:48-51`。 |
| 4 | erp_sale_out, erp_sale_return | 页面权限漏记跨模块取数权限 | fixed | 已核实订单选择器调 `getSaleOrderPage`（`V/out/modules/sale-order-select.vue:46`、`V/return/modules/sale-order-select.vue:46`）对应 `@PreAuthorize('erp:sale-order:query')`（`CTRL/ErpSaleOrderController.java:118`）；明细加载库存调 `/erp/stock/get` 对应 `erp:stock:query`（`CTRL/ErpStockController.java:55,62`）；已在两页权限列补充。 |
