# ERP Schema 映射表（PostgreSQL 版）

> 生成时间：2026-11-15
> 基线 commit：`yudao-boot-mini` `b3eedb523fe85270c342d22e7d4f376e6f77b111`（master-jdk17）／`ruoyi-vue-pro` `4db71a7d9a5a394cb8c0ead2fb38ff6c1f9ec2a1`（master-jdk17，只读参考）／`yudao-ui-admin-vben` `9c86ca4c05a2333100fbc7615c155e504149fb16`（master）
>
> **来源与免责**：仓库公开 SQL（`backend/sql/postgresql/ruoyi-vue-pro.sql`）**不含任何 `erp_*` 建表语句**。下表的表名取自 DO 的 `@TableName`，列名/类型由 DO 字段、Mapper 查询、SaveReqVO 校验、前端表单反推，**不是官方 ERP DDL**。标 `TODO` 的长度、可空、默认值、精度一律未确认，阶段三逐列定稿后再写死。
>
> 目标数据库：PostgreSQL 16。类型映射与建表约定见 §0 与 `docs/_notes/pg-conventions.md`。
> 本项目已关闭多租户（D-003），**所有 ERP 表都不建 `tenant_id`**，也不建 `dept_id`。

## §0 公共字段与类型约定

### 0.1 每张表的审计列（`BaseDO`，固定追加在表尾）

```sql
creator     varchar(64)  NULL DEFAULT '',
create_time timestamp    NOT NULL DEFAULT CURRENT_TIMESTAMP,
updater     varchar(64)  NULL DEFAULT '',
update_time timestamp    NOT NULL DEFAULT CURRENT_TIMESTAMP,
deleted     int2         NOT NULL DEFAULT 0
```

依据：`BaseDO.java:29-54`（`deleted` 带 `@TableLogic`）；PG 写法与官方脚本 `backend/sql/postgresql/ruoyi-vue-pro.sql:7997-8001` 一致。`deleted` 必须是 `int2`（对应 `Integer`），不能写成 `bool`。

### 0.2 Java → PostgreSQL 类型映射

| Java | PostgreSQL | 说明 |
|---|---|---|
| `Long` | `int8` | 主键与所有关联 id |
| `Integer` | `int2`（状态/枚举/小整数）、`int4`（排序/计数/天数） | 与官方脚本一致 |
| `String` | `varchar(n)` | 长度按 `@Size`/前端 `maxlength`；都没有时标 TODO |
| `BigDecimal` | `numeric(24,6)` | 金额与数量，精度待 P-02 定稿 |
| `Boolean` | `bool` | — |
| `LocalDateTime` | `timestamp` | 不用 `timestamptz` |
| `LocalDate` | `date` | — |

### 0.3 主键与序列

- `id int8 NOT NULL`，主键约束命名 `pk_<table>`。
- 每张表配一个序列，名字必须与 DO 上的 `@KeySequence` **逐字一致**（33 个，见 §1 末列）。
- 不写 `DEFAULT nextval(...)`：`mybatis-plus.global-config.db-config.id-type=NONE` 在 PG 下自动变 `INPUT`，由 MyBatis-Plus 取序列值。
- 索引命名 `idx_<table>_NN`。

### 0.4 唯一索引与逻辑删除

服务层有唯一性校验的列（单位名、分类名、单据号等）**默认不加唯一索引**：逻辑删除后同名记录仍占用唯一键。确需唯一时用部分索引 `UNIQUE (...) WHERE deleted = 0`，或在 Service 捕获冲突。见 P-07。

### 0.5 跨域约定与已知冲突（建表前必须知道）

| 主题 | 现状（已核对） | 对建表的影响 |
|---|---|---|
| 明细表命名 | 采购/销售 6 张用 `_items`，库存/财务 6 张用 `_item` | **保持源码原样**，不做「统一」（改名要动 DO/Mapper/XML/前端） |
| `status` 语义 | 主数据表 `common_status` 0/1；单据表 `erp_audit_status` 10/20 | 建表无影响；DDL 注释必须逐表标注，禁止写「统一 status 字典」的批处理 |
| 收/付/退进度 | `receipt_status`/`refund_status`/`payment_status` 取 0/1/2，前端硬编码，**无字典** | 建表按 `int2`；是否补 `erp_finance_status` 字典待定（P-13 之前不新增） |
| 金额单位 | 财务 DO 注释自相矛盾（`totalPrice` 元 / `paymentPrice` 分），明细整体标「分」 | 建表不受影响（`numeric`），**接口与前端单位必须先定**（P-10） |
| 单号/备注长度 | 片段建议 64/64/500；公开测试夹具仅覆盖 `erp_purchase_in` 一张表（255/255/1024） | `varchar` 长度未定稿（P-11）：仅 `erp_purchase_in` 可暂按夹具 255/255/1024，其余 32 张表无证据、先 TODO |
| `account_id` 可空性 | 逐表不同：订单允许无账户，入库/出库/退货 Service 无条件校验，财务 VO 有 `@NotNull` | **按 `docs/plan.md §3.2.2` 的 8 表矩阵建表**（订单 `NULL`，其余 6 张 `NOT NULL`），勿外推 |
| ERP 角色授权 | 官方 PG 种子中 ERP 子树（139 节点）的 `system_role_menu` 行为 **0** | 非超管角色看不到 ERP，阶段三必须补授权（P-13） |
| 无权限注解的接口 | 10 个（7 个 `simple-list`、2 个 `update-default-status`、1 个 `stock/get-count`） | 不阻塞建表；记录在 §A 备注 |

## §1 总览（33 张表）

| # | 表名 | 中文 | 域 | 字段数 | 权限数 | 页面菜单 id | 前端页面 | 序列 |
|---|---|---|---|---|---|---|---|---|
| 1 | `erp_product` | 产品信息 | 产品 | 13 | 5 | 599 | `erp/product/product/index` | `erp_product_seq` |
| 2 | `erp_product_category` | 产品分类 | 产品 | 6 | 5 | 605 | `erp/product/category/index` | `erp_product_category_seq` |
| 3 | `erp_product_unit` | 产品单位 | 产品 | 3 | 5 | 611 | `erp/product/unit/index` | `erp_product_unit_seq` |
| 4 | `erp_supplier` | 供应商 | 采购 | 15 | 5 | 637 | `erp/purchase/supplier/index` | `erp_supplier_seq` |
| 5 | `erp_purchase_order` | 采购订单主表 | 采购 | 17 | 6 | 700 | `erp/purchase/order/index` | `erp_purchase_order_seq` |
| 6 | `erp_purchase_order_items` | 采购订单明细 | 采购 | 12 | 0 | — | `—` | `erp_purchase_order_items_seq` |
| 7 | `erp_purchase_in` | 采购入库主表 | 采购 | 18 | 6 | 707 | `erp/purchase/in/index` | `erp_purchase_in_seq` |
| 8 | `erp_purchase_in_items` | 采购入库明细 | 采购 | 12 | 0 | — | `—` | `erp_purchase_in_items_seq` |
| 9 | `erp_purchase_return` | 采购退货主表 | 采购 | 18 | 6 | 714 | `erp/purchase/return/index` | `erp_purchase_return_seq` |
| 10 | `erp_purchase_return_items` | 采购退货明细 | 采购 | 12 | 0 | — | `—` | `erp_purchase_return_items_seq` |
| 11 | `erp_customer` | 客户 | 销售 | 15 | 5 | 652 | `erp/sale/customer/index` | `erp_customer_seq` |
| 12 | `erp_sale_order` | 销售订单 | 销售 | 18 | 6 | 672 | `erp/sale/order/index` | `erp_sale_order_seq` |
| 13 | `erp_sale_order_items` | 销售订单项 | 销售 | 12 | 0 | — | `—` | `erp_sale_order_items_seq` |
| 14 | `erp_sale_out` | 销售出库 | 销售 | 19 | 6 | 686 | `erp/sale/out/index` | `erp_sale_out_seq` |
| 15 | `erp_sale_out_items` | 销售出库项 | 销售 | 12 | 0 | — | `—` | `erp_sale_out_items_seq` |
| 16 | `erp_sale_return` | 销售退货 | 销售 | 19 | 6 | 693 | `erp/sale/return/index` | `erp_sale_return_seq` |
| 17 | `erp_sale_return_items` | 销售退货项 | 销售 | 12 | 0 | — | `—` | `erp_sale_return_items_seq` |
| 18 | `erp_warehouse` | 仓库信息 | 库存 | 10 | 5 | 618 | `erp/stock/warehouse/index` | `erp_warehouse_seq` |
| 19 | `erp_stock` | 产品库存 | 库存 | 4 | 2 | 624 | `erp/stock/stock/index` | `erp_stock_seq` |
| 20 | `erp_stock_record` | 产品库存明细 | 库存 | 9 | 2 | 627 | `erp/stock/record/index` | `erp_stock_record_seq` |
| 21 | `erp_stock_in` | 其它入库单 | 库存 | 9 | 6 | 630 | `erp/stock/in/index` | `erp_stock_in_seq` |
| 22 | `erp_stock_in_item` | 其它入库单项 | 库存 | 9 | 0 | — | `—` | `erp_stock_in_item_seq` |
| 23 | `erp_stock_out` | 其它出库单 | 库存 | 9 | 6 | 644 | `erp/stock/out/index` | `erp_stock_out_seq` |
| 24 | `erp_stock_out_item` | 其它出库单项 | 库存 | 9 | 0 | — | `—` | `erp_stock_out_item_seq` |
| 25 | `erp_stock_move` | 库存调拨单 | 库存 | 8 | 6 | 658 | `erp/stock/move/index` | `erp_stock_move_seq` |
| 26 | `erp_stock_move_item` | 库存调拨单项 | 库存 | 10 | 0 | — | `—` | `erp_stock_move_item_seq` |
| 27 | `erp_stock_check` | 库存盘点单 | 库存 | 8 | 6 | 665 | `erp/stock/check/index` | `erp_stock_check_seq` |
| 28 | `erp_stock_check_item` | 库存盘点单项 | 库存 | 11 | 0 | — | `—` | `erp_stock_check_item_seq` |
| 29 | `erp_account` | 结算账户 | 财务 | 7 | 5 | 680 | `erp/finance/account/index` | `erp_account_seq` |
| 30 | `erp_finance_payment` | 付款单 | 财务 | 11 | 6 | 721 | `erp/finance/payment/index` | `erp_finance_payment_seq` |
| 31 | `erp_finance_payment_item` | 付款项 | 财务 | 9 | 0 | — | `—` | `erp_finance_payment_item_seq` |
| 32 | `erp_finance_receipt` | 收款单 | 财务 | 11 | 6 | 728 | `erp/finance/receipt/index` | `erp_finance_receipt_seq` |
| 33 | `erp_finance_receipt_item` | 收款项 | 财务 | 9 | 0 | — | `—` | `erp_finance_receipt_item_seq` |

合计：**33 张表、376 个字段**；ERP 权限串 112 个（与后端 `@PreAuthorize` 及 PG 种子逐字一致）；ERP 菜单 139 个节点（6 目录 + 22 页面 + 111 按钮）。

> **口径说明（33 而非 32）**：任务书里曾出现“33 个 DO / 32 张表”的估算。按源码实测，33 个 DO 各自带一个互不重复的 `@TableName`，共 **33 张表**、33 个 `@KeySequence`（枚举见下表 1–33；复核命令：`grep -c @TableName` = 33、`distinct @TableName` = 33、`@KeySequence` 去重 = 33）。差额来自 `statistics` 域：它有 2 个统计 Mapper XML 但**没有 DO、没有表**，所以 6 个域的表数相加是 3+7+7+11+5+0 = 33。**建表与验收一律以 33 为准**（`docs/plan.md §6.2` 的计数也是 33）。

> **权限计数口径**：上表“权限数”逐表相加为 **111** 个按钮权限（`type=3` 菜单）；第 112 个是 `erp:statistics:query`，挂在 ERP 首页页面菜单（id 736）上，不对应任何表，见 §2.6 与 §A。两者合计 112，与源码 `@PreAuthorize` 及 PG 种子一致。

注：22 个页面菜单中 21 个已在上表（一一对应）；余下 1 个是 `erp/home/index.vue`（菜单 id 736，ERP 首页），无自有表，权限与统计查询见 §2.6。明细表（`*_item` / `*_items`）无独立菜单与 Controller，共用主表页面。

## §2 分域明细

> 以下六节逐字来自 `docs/_pg/erp-*.md`（由 `docs/_fragments/` 转 PostgreSQL 后人工校对），章节内 `file:line` 均指向真实源码。

## §2.1 产品

公共字段见 schema map §0（create_time / update_time / creator / updater / deleted；`BaseDO.java:29-54`，`deleted` 带 `@TableLogic`）。

> 路径缩写：`P = _ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp`；`F = frontend/apps/web-antd/src`；`SQL = backend/sql/postgresql/ruoyi-vue-pro.sql`。
>
> 文件缩写：`CommonStatusEnum.java = _ref/ruoyi-vue-pro/yudao-framework/yudao-common/src/main/java/cn/iocoder/yudao/framework/common/enums/CommonStatusEnum.java`；`DictTypeConstants.java = _ref/ruoyi-vue-pro/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/enums/DictTypeConstants.java`；`BaseDO.java = _ref/ruoyi-vue-pro/yudao-framework/yudao-spring-boot-starter-mybatis/src/main/java/cn/iocoder/yudao/framework/mybatis/core/dataobject/BaseDO.java`；`ErpProduct*DO.java` 位于 `P/dal/dataobject/product/`，`ErpProduct*Mapper.java` 位于 `P/dal/mysql/product/`，`ErpProduct*ServiceImpl.java` 位于 `P/service/product/`，`ProductSaveReqVO.java` 与 `ErpProduct*ReqVO/RespVO.java` 位于 `P/controller/admin/product/vo/**`。
>
> 核对说明：
> - 三张表名均与源码 `@TableName` 一致：`erp_product`（`ErpProductDO.java:16`）、`erp_product_category`（`ErpProductCategoryDO.java:14`）、`erp_product_unit`（`ErpProductUnitDO.java:15`），无偏差。
> - 公开 SQL 未收录任何 `erp_*` 建表 DDL（`CREATE TABLE erp_*` 计数为 0）；因此“允许空 / 默认 / varchar 长度 / 既有索引”无法从 DDL 核对，下表按 SaveReqVO 校验与前端表单推断，最终以实际上线 DDL 为准。
> - 三个 DO 均 `extends BaseDO`，无 `tenant_id` 字段；本域所有关联均为逻辑关联，源码未见外键。
> - 侦察清单的部分字段行号与实际文件有 1-4 行偏差（如 `ErpProductDO.name` 实际 :34、`ErpProductUnitDO.id` 实际 :29），本片段均已按实际文件重新核对。
> - 页面菜单（type=2）的 permission 为空，但页面加载调用 page/list 接口强制要求 `erp:product:query` / `erp:product-category:query` / `erp:product-unit:query`；角色授权必须包含对应 query 按钮（菜单 id 600 / 606 / 612），否则页面数据会 403。

### 表 erp_product（产品信息）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/product/ErpProductDO.java:16-84`；Mapper `P/dal/mysql/product/ErpProductMapper.java:20-38`；Controller `P/controller/admin/product/ErpProductController.java:41-103`；前端 `F/views/erp/product/product/data.ts:159-257`、`F/views/erp/product/product/index.vue:62-148`、`F/api/erp/product/product/index.ts:25-61`
- **业务说明**：维护 ERP 产品主数据（条码、分类、单位、规格、保质期、重量及采购/销售/最低价），供采购、销售、库存单据引用。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 NOT NULL | 否 | 序列 `erp_product_seq` | 产品编号，主键；序列 `erp_product_seq` | — | `ErpProductDO.java:29-30`；`ProductSaveReqVO.java:15` |
| 2 | name | name | String | varchar(100)（TODO 长度） | 否（`@NotEmpty`） | 无 | 产品名称 | — | `ErpProductDO.java:34`；`ProductSaveReqVO.java:18-19` |
| 3 | bar_code | barCode | String | varchar(64)（TODO 长度） | 否（`@NotEmpty`） | 无 | 产品条码；无唯一性校验 | — | `ErpProductDO.java:38`；`ProductSaveReqVO.java:22-23` |
| 4 | category_id | categoryId | Long | int8 NOT NULL | 否（`@NotNull`） | 无 | 产品分类编号 | 逻辑关联 `erp_product_category.id`（`ErpProductDO.java:42`） | `ErpProductDO.java:44`；`ProductSaveReqVO.java:26-27` |
| 5 | unit_id | unitId | Long | int8 NOT NULL | 否（`@NotNull`） | 无 | 单位编号 | 逻辑关联 `erp_product_unit.id`（`ErpProductDO.java:48`） | `ErpProductDO.java:50`；`ProductSaveReqVO.java:30-31` |
| 6 | status | status | Integer | int2 NOT NULL | 否（`@NotNull`） | 0（前端默认 ENABLE；DDL 未确认） | 产品状态，开启/关闭 | `CommonStatusEnum`：0 开启 / 1 关闭（`ErpProductDO.java:54`；`CommonStatusEnum.java:19-20`）；字典 `common_status` | `ErpProductDO.java:56`；`ProductSaveReqVO.java:34-35` |
| 7 | standard | standard | String | varchar(100)（TODO 长度） | 是（无校验） | NULL | 产品规格 | — | `ErpProductDO.java:60`；`ProductSaveReqVO.java:38` |
| 8 | remark | remark | String | varchar(500)（TODO 长度） | 是（无校验） | NULL | 产品备注 | — | `ErpProductDO.java:64`；`ProductSaveReqVO.java:41` |
| 9 | expiry_day | expiryDay | Integer | int4 NULL | 是（无校验） | NULL | 保质期天数；前端 `min: 0`、`precision: 0` | — | `ErpProductDO.java:68`；`ProductSaveReqVO.java:44`；`product/data.ts:95-97` |
| 10 | weight | weight | BigDecimal | numeric(24,6)（TODO 精度） | 是（无校验） | NULL | 基础重量（kg）；后端无精度校验，前端未设 precision | — | `ErpProductDO.java:72`；`ProductSaveReqVO.java:47`；`product/data.ts:106-107` |
| 11 | purchase_price | purchasePrice | BigDecimal | numeric(24,6)（TODO 精度） | 是（无校验） | NULL | 采购价格，单位：元；前端 `precision: 2` | — | `ErpProductDO.java:76`；`ProductSaveReqVO.java:50`；`product/data.ts:118-120` |
| 12 | sale_price | salePrice | BigDecimal | numeric(24,6)（TODO 精度） | 是（无校验） | NULL | 销售价格，单位：元；前端 `precision: 2` | — | `ErpProductDO.java:80`；`ProductSaveReqVO.java:53`；`product/data.ts:130-132` |
| 13 | min_price | minPrice | BigDecimal | numeric(24,6)（TODO 精度） | 是（无校验） | NULL | 最低价格，单位：元；前端 `precision: 2` | — | `ErpProductDO.java:84`；`ProductSaveReqVO.java:56`；`product/data.ts:142-144` |

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpProductDO.java:29`）；get/update/delete 的存在性校验均 `selectById`（`ErpProductServiceImpl.java:155,162`；93/102 为 validate 调用点） |
| 普通索引（建议） | category_id | 分页等值过滤（`ErpProductMapper.java:23`）；分类删除前产品计数（`ErpProductMapper.java:28-30`、`ErpProductCategoryServiceImpl.java:73`） |
| 普通索引（建议） | unit_id | 单位删除前产品计数（`ErpProductMapper.java:32-34`、`ErpProductUnitServiceImpl.java:78`） |
| 普通索引（建议） | status | 精简列表按状态查询（`ErpProductMapper.java:36-38`、`ErpProductController.java:84`） |
| 普通索引（建议） | create_time | 分页创建时间区间（`ErpProductMapper.java:24`）；排序 `id DESC`（同文件 :25） |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:product:create | 创建产品 | `ErpProductController.java:43` | 601（type=3，parent_id=599，`SQL:3558`） |
| erp:product:update | 更新产品 | `ErpProductController.java:50` | 602（type=3，parent_id=599，`SQL:3559`） |
| erp:product:delete | 删除产品 | `ErpProductController.java:59` | 603（type=3，parent_id=599，`SQL:3560`） |
| erp:product:query | 获得产品 / 产品分页 | `ErpProductController.java:68,76` | 600（type=3，parent_id=599，`SQL:3557`） |
| erp:product:export | 导出产品 Excel | `ErpProductController.java:94` | 604（type=3，parent_id=599，`SQL:3561`） |

`GET /erp/product/simple-list` 无 `@PreAuthorize`（`ErpProductController.java:81-90`），仅按 `status=ENABLE` 过滤，不列入上表。

`grep -n "erp/product"` 命中的页面菜单为 id 599（type=2，parent_id=598，path=product，component=erp/product/product/index，`SQL:3556`）。

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| common_status | 0 | 开启（已存在） | `CommonStatusEnum.java:19`；`DictTypeConstants.java:11`；`frontend/packages/constants/src/biz-system-enum.ts:4`；SQL 种子已存在 `SQL:761`（dict_type id=5，`SQL:2351`） |
| common_status | 1 | 关闭（已存在） | `CommonStatusEnum.java:20`；`frontend/packages/constants/src/biz-system-enum.ts:5`；SQL 种子已存在 `SQL:762` |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 产品列表 + 新增/编辑弹窗（`F/views/erp/product/product/index.vue`、`F/views/erp/product/product/modules/form.vue`） | `erp/product/product/index`（对应 `views/erp/product/product/index.vue`，可被 `import.meta.glob("../views/**/*.vue")` 命中；`F/router/access.ts:17`；组件串自动补 `.vue`，`frontend/packages/utils/src/helpers/generate-routes-backend.ts:78-86`） | GET `/erp/product/page`（`F/api/erp/product/product/index.ts:26-31`；`index.vue:72-78`）；POST `/erp/product/create`、PUT `/erp/product/update`、GET `/erp/product/get`（`form.vue:50,71`）；DELETE `/erp/product/delete`（`index.vue:54`）；download `/erp/product/export-excel`（`index.vue:33`）；下拉 GET `/erp/product-category/simple-list`（`product/data.ts:47`）、GET `/erp/product-unit/simple-list`（`product/data.ts:64`） | 菜单 id 599；页面 permission 为空；按钮 `erp:product:create`（`index.vue:111`）、`erp:product:update`（:131）、`erp:product:delete`（:139）、`erp:product:export`（:118）；page/get 接口另需 `erp:product:query`（Controller:68,76） |

#### TODO

- `bar_code` 与 `name` 在 Service 均无唯一性校验（`ErpProductServiceImpl.java:80-97` 仅有 `TODO 芋艿：校验分类`），是否需要业务唯一键待确认；当前不建议擅自加唯一索引。
- `category_id` / `unit_id` 仅逻辑关联，创建/更新未校验分类与单位是否存在（`ErpProductServiceImpl.java:81,91`），也无外键；是否在 DDL 层加 FK 或仅服务层校验待确认。
- 分页查询无 `status` / `bar_code` 条件（`ErpProductPageReqVO.java:15-26`；前端 `product/data.ts:159-188` 仅有名称/分类），但列表展示状态列；是否需要补状态筛选待确认（影响 `status` 索引收益）。

### 表 erp_product_category（产品分类）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductCategoryDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/product/ErpProductCategoryDO.java:14-54`；Mapper `P/dal/mysql/product/ErpProductCategoryMapper.java:19-32`；Controller `P/controller/admin/product/ErpProductCategoryController.java:39-99`；前端 `F/views/erp/product/category/data.ts:89-150`、`F/views/erp/product/category/index.vue:76-180`、`F/api/erp/product/category/index.ts:16-62`
- **业务说明**：维护 ERP 产品的树形分类（支持父子层级与启停），供产品归属与下拉选择。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 NOT NULL | 否 | 序列 `erp_product_category_seq` | 分类编号，主键；序列 `erp_product_category_seq` | — | `ErpProductCategoryDO.java:29-30`；`ErpProductCategorySaveReqVO.java:13` |
| 2 | parent_id | parentId | Long | int8 NOT NULL | 否（`@NotNull`） | 0（根分类业务约定；DDL 未确认） | 父分类编号；`PARENT_ID_ROOT = 0L` | 自关联 `erp_product_category.id`；根值 0（`ErpProductCategoryDO.java:24`） | `ErpProductCategoryDO.java:34`；`ErpProductCategorySaveReqVO.java:16-17` |
| 3 | name | name | String | varchar(100)（TODO 长度） | 否（`@NotEmpty`） | 无 | 分类名称 | — | `ErpProductCategoryDO.java:38`；`ErpProductCategorySaveReqVO.java:20-21` |
| 4 | code | code | String | varchar(64)（TODO 长度） | 否（`@NotEmpty`） | 无 | 分类编码；无唯一性校验 | — | `ErpProductCategoryDO.java:42`；`ErpProductCategorySaveReqVO.java:24-25` |
| 5 | sort | sort | Integer | int4 NOT NULL | 否（`@NotNull`） | 未知（DDL 未确认） | 分类排序 | — | `ErpProductCategoryDO.java:46`；`ErpProductCategorySaveReqVO.java:28-29`；`category/data.ts:69` |
| 6 | status | status | Integer | int2 NOT NULL | 否（`@NotNull`） | 0（前端默认 ENABLE；DDL 未确认） | 开启状态 | `CommonStatusEnum`：0 开启 / 1 关闭（`ErpProductCategoryDO.java:50`）；字典 `common_status` | `ErpProductCategoryDO.java:52`；`ErpProductCategorySaveReqVO.java:32-33` |

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpProductCategoryDO.java:29`）；get/update/delete 的存在性校验均 `selectById`（`ErpProductCategoryServiceImpl.java:81,136`；53/67 为 validate 调用点，95 为父分类校验） |
| 唯一索引（业务建议，逻辑删除冲突见跨表 TODO） | (parent_id, name) | 同一父分类下名称唯一校验（`ErpProductCategoryServiceImpl.java:120-132` 调用 `selectByParentIdAndName`，`ErpProductCategoryMapper.java:26-28`） |
| 普通索引（建议） | status | 列表 status 等值过滤并按 id 倒序（`ErpProductCategoryMapper.java:19-24`）；simple-list 固定 `status=0`（`ErpProductCategoryController.java:83-84`） |

说明：若采纳 `(parent_id, name)` 唯一索引，其最左前缀可覆盖 `selectCountByParentId`（`ErpProductCategoryMapper.java:30-32`）；若最终不加唯一索引，应补普通索引 `parent_id`。

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:product-category:create | 创建产品分类 | `ErpProductCategoryController.java:41` | 607（type=3，parent_id=605，`SQL:3564`） |
| erp:product-category:update | 更新产品分类 | `ErpProductCategoryController.java:48` | 608（type=3，parent_id=605，`SQL:3565`） |
| erp:product-category:delete | 删除产品分类 | `ErpProductCategoryController.java:57` | 609（type=3，parent_id=605，`SQL:3566`） |
| erp:product-category:query | 获得产品分类 / 产品分类列表 | `ErpProductCategoryController.java:66,74` | 606（type=3，parent_id=605，`SQL:3563`） |
| erp:product-category:export | 导出产品分类 Excel | `ErpProductCategoryController.java:91` | 610（type=3，parent_id=605，`SQL:3567`） |

`GET /erp/product-category/simple-list` 无 `@PreAuthorize`（`ErpProductCategoryController.java:80-87`）。但分类表单的上级下拉调用的是 `/erp/product-category/list`（`category/data.ts:30`），因此新增/编辑分类实际还需要 `erp:product-category:query`。

`grep -n "erp/product"` 命中的页面菜单为 id 605（type=2，parent_id=598，path=product-category，component=erp/product/category/index，`SQL:3562`）。

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| common_status | 0 | 开启（已存在） | `CommonStatusEnum.java:19`；`DictTypeConstants.java:11`；`frontend/packages/constants/src/biz-system-enum.ts:4`；SQL 种子已存在 `SQL:761`（dict_type id=5，`SQL:2351`） |
| common_status | 1 | 关闭（已存在） | `CommonStatusEnum.java:20`；`frontend/packages/constants/src/biz-system-enum.ts:5`；SQL 种子已存在 `SQL:762` |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 产品分类树形列表 + 新增/编辑弹窗（`F/views/erp/product/category/index.vue`、`F/views/erp/product/category/modules/form.vue`） | `erp/product/category/index`（对应 `views/erp/product/category/index.vue`，可被 `import.meta.glob("../views/**/*.vue")` 命中；`F/router/access.ts:17`；组件串自动补 `.vue`，`generate-routes-backend.ts:78-86`） | GET `/erp/product-category/list`（无分页，`index.vue:88-90`；`F/api/erp/product/category/index.ts:17-22`）；POST create / PUT update / GET get（`form.vue:52-54,77`）；DELETE delete（`index.vue:68`）；download export-excel（`index.vue:42`）；父级下拉再次调用 GET `/erp/product-category/list`（`category/data.ts:30`） | 菜单 id 605；页面 permission 为空；按钮 `erp:product-category:create`（`index.vue:130,155` 新建/新增下级）、`erp:product-category:update`（:162）、`erp:product-category:delete`（:170）、`erp:product-category:export`（:137）；list/get 接口另需 `erp:product-category:query`（Controller:66,74） |

#### TODO

- `code` 只有 `@NotEmpty`，无唯一性/格式校验（`ErpProductCategoryServiceImpl.java:120-132` 只校验 `parent_id + name`）；是否需要业务唯一待确认；当前不建议擅自加唯一索引。

### 表 erp_product_unit（产品单位）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductUnitDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/product/ErpProductUnitDO.java:15-39`；Mapper `P/dal/mysql/product/ErpProductUnitMapper.java:20-33`；Controller `P/controller/admin/product/ErpProductUnitController.java:41-100`；前端 `F/views/erp/product/unit/data.ts:44-103`、`F/views/erp/product/unit/index.vue:62-147`、`F/api/erp/product/unit/index.ts:14-54`
- **业务说明**：维护产品计量单位（如个、箱、kg），供产品主数据与单据明细使用。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 NOT NULL | 否 | 序列 `erp_product_unit_seq` | 单位编号，主键；序列 `erp_product_unit_seq` | — | `ErpProductUnitDO.java:28-29`；`ErpProductUnitSaveReqVO.java:15` |
| 2 | name | name | String | varchar(50)（TODO 长度） | 否（`@NotEmpty`） | 无 | 单位名字；Service 做名称唯一校验 | — | `ErpProductUnitDO.java:33`；`ErpProductUnitSaveReqVO.java:18-19` |
| 3 | status | status | Integer | int2 NOT NULL | 否（`@NotNull`） | 0（前端默认 ENABLE；DDL 未确认） | 单位状态 | `CommonStatusEnum`：0 开启 / 1 关闭；DO 无枚举注释，但 SaveReqVO 有 `@InEnum(CommonStatusEnum.class)`（`ErpProductUnitSaveReqVO.java:23`）；字典 `common_status` | `ErpProductUnitDO.java:37`；`ErpProductUnitSaveReqVO.java:22-24` |

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpProductUnitDO.java:28`）；get/update/delete 的存在性校验均 `selectById`（`ErpProductUnitServiceImpl.java:86,93`；50/76 为 validate 调用点） |
| 唯一索引（业务建议，逻辑删除冲突见跨表 TODO） | name | 名称唯一校验（`ErpProductUnitServiceImpl.java:58-71` 调用 `selectByName`，`ErpProductUnitMapper.java:27-29`） |
| 普通索引（建议） | status | 分页 status 等值过滤（`ErpProductUnitMapper.java:20-25`）；精简列表按状态查询（`:31-33`、`ErpProductUnitController.java:85`） |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:product-unit:create | 创建产品单位 | `ErpProductUnitController.java:43` | 613（type=3，parent_id=611，`SQL:3570`） |
| erp:product-unit:update | 更新产品单位 | `ErpProductUnitController.java:50` | 614（type=3，parent_id=611，`SQL:3571`） |
| erp:product-unit:delete | 删除产品单位 | `ErpProductUnitController.java:59` | 615（type=3，parent_id=611，`SQL:3572`） |
| erp:product-unit:query | 获得产品单位 / 产品单位分页 | `ErpProductUnitController.java:68,76` | 612（type=3，parent_id=611，`SQL:3569`） |
| erp:product-unit:export | 导出产品单位 Excel | `ErpProductUnitController.java:91` | 616（type=3，parent_id=611，`SQL:3573`） |

`GET /erp/product-unit/simple-list` 无 `@PreAuthorize`（`ErpProductUnitController.java:82-87`），不列入上表。

`grep -n "erp/product"` 命中的页面菜单为 id 611（type=2，parent_id=598，path=unit，component=erp/product/unit/index，`SQL:3568`）。

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| common_status | 0 | 开启（已存在） | `CommonStatusEnum.java:19`；`DictTypeConstants.java:11`；`frontend/packages/constants/src/biz-system-enum.ts:4`；SQL 种子已存在 `SQL:761`（dict_type id=5，`SQL:2351`） |
| common_status | 1 | 关闭（已存在） | `CommonStatusEnum.java:20`；`frontend/packages/constants/src/biz-system-enum.ts:5`；SQL 种子已存在 `SQL:762` |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 产品单位列表 + 新增/编辑弹窗（`F/views/erp/product/unit/index.vue`、`F/views/erp/product/unit/modules/form.vue`） | `erp/product/unit/index`（对应 `views/erp/product/unit/index.vue`，可被 `import.meta.glob("../views/**/*.vue")` 命中；`F/router/access.ts:17`；组件串自动补 `.vue`，`generate-routes-backend.ts:78-86`） | GET `/erp/product-unit/page`（`index.vue:72-78`；`F/api/erp/product/unit/index.ts:15-20`）；POST create / PUT update / GET get（`form.vue:51-53,74`）；DELETE delete（`index.vue:54`）；download export-excel（`index.vue:33`） | 菜单 id 611；页面 permission 为空；按钮 `erp:product-unit:create`（`index.vue:110`）、`erp:product-unit:update`（:130）、`erp:product-unit:delete`（:138）、`erp:product-unit:export`（:117）；page/get 接口另需 `erp:product-unit:query`（Controller:68,76） |

#### TODO

- 表无 `sort` 字段，列表固定按 `id DESC`（`ErpProductUnitMapper.java:20-25`）；是否需要显示顺序字段待确认。

### 跨表 TODO

- 公开 SQL 无 `erp_*` DDL；三张表的“允许空 / 默认 / varchar 长度 / 既有索引”均未核实，需以实际上线 DDL 为准。
- 金额列 `purchase_price` / `sale_price` / `min_price` 建议 `numeric(24,6)` 为占位；源码无精度校验，前端仅 `precision: 2`（`product/data.ts:118-120,130-132,142-144`）；需确认 DB scale（2 还是 6）。
- `weight` 为 `BigDecimal`，后端无精度校验，前端未设置 precision（`product/data.ts:106-107`）；需确认小数位。
- 三张表均使用逻辑删除（`BaseDO.deleted`，`BaseDO.java:53`，DDL 建议 `int2`）。若对 `erp_product_category` 加 `UNIQUE(parent_id, name)`、对 `erp_product_unit` 加 `UNIQUE(name)`，逻辑删除后的同名记录仍会占用唯一键，重建会失败；需确认唯一性策略（物理删除 / 唯一键含 `deleted_time` / 仅服务层校验）。
- 菜单 id 与 component 字符串取自公开 SQL 种子（`SQL:3555-3573`，页面菜单 599/605/611，按钮菜单 600-604/606-610/612-616）；实际部署的 `system_menu` 可能不同，需以运行库为准。

## §2.2 采购

公共字段见 schema map §0（create_time / update_time / creator / updater / deleted；`BaseDO.java:29-54`，`deleted` 带 `@TableLogic`）。

> 路径缩写：`P = _ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp`；`F = frontend/apps/web-antd/src`；`SQL = backend/sql/postgresql/ruoyi-vue-pro.sql`。
>
> 文件缩写：`BaseDO.java = _ref/ruoyi-vue-pro/yudao-framework/yudao-spring-boot-starter-mybatis/src/main/java/cn/iocoder/yudao/framework/mybatis/core/dataobject/BaseDO.java`；DO 位于 `P/dal/dataobject/purchase/`，Mapper 位于 `P/dal/mysql/purchase/`，Controller 位于 `P/controller/admin/purchase/`，Service 位于 `P/service/purchase/`，VO 位于 `P/controller/admin/purchase/vo/**`。
>
> 核对说明：
> - 7 张表名均与源码 `@TableName` 一致，无偏差：`erp_supplier`（`ErpSupplierDO.java:16`）、`erp_purchase_order`（`ErpPurchaseOrderDO.java:18`）、`erp_purchase_order_items`（`ErpPurchaseOrderItemDO.java:17`，复数 `items`）、`erp_purchase_in`（`ErpPurchaseInDO.java:18`）、`erp_purchase_in_items`（`ErpPurchaseInItemDO.java:18`，复数 `items`）、`erp_purchase_return`（`ErpPurchaseReturnDO.java:18`）、`erp_purchase_return_items`（`ErpPurchaseReturnItemDO.java:18`，复数 `items`）。
> - 公开 SQL 未收录任何 `erp_*` 建表 DDL（`CREATE TABLE erp_*` 计数为 0）；因此“允许空 / 默认 / varchar 长度 / 既有索引”无法从 DDL 核对，下表按 SaveReqVO 校验、Service 赋值与前端表单推断，最终以实际上线 DDL 为准。
> - 7 个 DO 均 `extends BaseDO`；本域全部关联为逻辑关联，源码无外键、无 Mapper XML、无 `@Select/@Insert/@Update/@Delete`。
> - 金额与数量列源码均未声明精度；统一暂写 `numeric(24,6)` 并标 TODO，不得当作已确认事实。`varchar(n)` 的 n 均为建议值（源码未约束长度）。
> - 侦察清单字段行号与源码一致（本片段逐文件复核 DO、Controller、Mapper、前端 data.ts、api URL 与公开 SQL）。
> - 菜单权限（type=3）在公开 SQL 中全部已存在；页面菜单（type=2）permission 为空，但页面加载调用 page 接口强制要求对应 `:query` 权限。

### 表 erp_supplier（供应商）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/purchase/ErpSupplierDO.java:16-89`；Mapper `P/dal/mysql/purchase/ErpSupplierMapper.java:20-30`；Controller `P/controller/admin/purchase/ErpSupplierController.java:34-100`；前端 `F/views/erp/purchase/supplier/data.ts:180-234`、`F/views/erp/purchase/supplier/index.vue:60-83`、`F/api/erp/purchase/supplier/index.ts:27-66`
- **业务说明**：维护采购供应商主数据（联系方式、纳税人识别号、税率、银行信息与启停状态），供采购订单选择并做启用校验。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 NOT NULL | 否 | 序列 `erp_supplier_seq` | 供应商编号，主键；序列 `erp_supplier_seq` | — | `ErpSupplierDO.java:29-30`；`ErpSupplierSaveReqVO.java:20` |
| 2 | name | name | String | varchar(128)（建议） | 否（`@NotEmpty`） | 无 | 供应商名称；Service 无唯一性校验 | — | `ErpSupplierDO.java:34`；`ErpSupplierSaveReqVO.java:23-24` |
| 3 | contact | contact | String | varchar(64)（建议） | 是 | NULL | 联系人 | — | `ErpSupplierDO.java:38`；`ErpSupplierSaveReqVO.java:27` |
| 4 | mobile | mobile | String | varchar(32)（建议） | 是 | NULL | 手机号码；`@Mobile` 格式校验 | — | `ErpSupplierDO.java:42`；`ErpSupplierSaveReqVO.java:30-31` |
| 5 | telephone | telephone | String | varchar(32)（建议） | 是 | NULL | 联系电话；`@Telephone` 格式校验 | — | `ErpSupplierDO.java:46`；`ErpSupplierSaveReqVO.java:34-35` |
| 6 | email | email | String | varchar(128)（建议） | 是 | NULL | 电子邮箱；`@Email` 格式校验 | — | `ErpSupplierDO.java:50`；`ErpSupplierSaveReqVO.java:38-39` |
| 7 | fax | fax | String | varchar(32)（建议） | 是 | NULL | 传真 | — | `ErpSupplierDO.java:54`；`ErpSupplierSaveReqVO.java:42` |
| 8 | remark | remark | String | varchar(500)（建议） | 是 | NULL | 备注 | — | `ErpSupplierDO.java:58`；`ErpSupplierSaveReqVO.java:45` |
| 9 | status | status | Integer | int2 NOT NULL | 否（`@NotNull`、`@InEnum`） | 0（前端默认 ENABLE；DDL 未确认） | 开启状态；采购订单创建/更新会校验必须为开启 | `CommonStatusEnum`：0 开启 / 1 关闭（`ErpSupplierDO.java:62`；`ErpSupplierServiceImpl.java:68-76`）；字典 `common_status` | `ErpSupplierDO.java:64`；`ErpSupplierSaveReqVO.java:48-50` |
| 10 | sort | sort | Integer | int4 NOT NULL | 否（`@NotNull`） | 0（建议） | 排序 | — | `ErpSupplierDO.java:68`；`ErpSupplierSaveReqVO.java:53-54` |
| 11 | tax_no | taxNo | String | varchar(64)（建议） | 是 | NULL | 纳税人识别号 | — | `ErpSupplierDO.java:72`；`ErpSupplierSaveReqVO.java:57` |
| 12 | tax_percent | taxPercent | BigDecimal | numeric(24,6)（TODO 精度） | 是 | NULL | 税率（百分比） | — | `ErpSupplierDO.java:76`；`ErpSupplierSaveReqVO.java:60` |
| 13 | bank_name | bankName | String | varchar(128)（建议） | 是 | NULL | 开户行 | — | `ErpSupplierDO.java:80`；`ErpSupplierSaveReqVO.java:63` |
| 14 | bank_account | bankAccount | String | varchar(64)（建议） | 是 | NULL | 开户账号 | — | `ErpSupplierDO.java:84`；`ErpSupplierSaveReqVO.java:66` |
| 15 | bank_address | bankAddress | String | varchar(255)（建议） | 是 | NULL | 开户地址 | — | `ErpSupplierDO.java:88`；`ErpSupplierSaveReqVO.java:69` |

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpSupplierDO.java:29`）；get/update/delete 与采购订单校验均 `selectById`（`ErpSupplierServiceImpl.java:57,64,69`） |
| 普通索引（建议） | status | `/erp/supplier/simple-list` 按 `status=0`（`CommonStatusEnum.ENABLE`）查询（`ErpSupplierMapper.java:28-30`；`ErpSupplierServiceImpl.java:90-92`） |
| 普通索引（建议） | name | 分页按 name 模糊查询，但 Mapper 为 `LIKE '%x%'`（`ErpSupplierMapper.java:22`），普通 B-Tree 索引通常不生效；仅当改为前缀匹配时才建议建索引 |
| — | mobile / telephone | 分页为 `LIKE`（`ErpSupplierMapper.java:23-24`），不满足前缀条件，暂不建议建索引 |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:supplier:create | 创建供应商 | `ErpSupplierController.java:43` | 639（type=3，parent_id=637，`SQL:3596`） |
| erp:supplier:update | 更新供应商 | `ErpSupplierController.java:50` | 640（type=3，parent_id=637，`SQL:3597`） |
| erp:supplier:delete | 删除供应商（单 id） | `ErpSupplierController.java:59` | 641（type=3，parent_id=637，`SQL:3598`） |
| erp:supplier:query | 获得供应商 / 供应商分页 | `ErpSupplierController.java:68,76` | 638（type=3，parent_id=637，`SQL:3595`） |
| erp:supplier:export | 导出供应商 Excel | `ErpSupplierController.java:91` | 642（type=3，parent_id=637，`SQL:3599`） |

`GET /erp/supplier/simple-list` 无 `@PreAuthorize`（`ErpSupplierController.java:82-87`），仅返回 `id`、`name`（`ErpSupplierController.java:86`），不列入上表。

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| common_status | 0 | 开启（已存在） | `ErpSupplierDO.java:62`（`CommonStatusEnum`）；`F/views/erp/purchase/supplier/data.ts:74`；SQL 种子已存在 `SQL:761`（dict_type id=5，`SQL:2351`） |
| common_status | 1 | 关闭（已存在） | `ErpSupplierDO.java:62`；`F/views/erp/purchase/supplier/data.ts:74`；SQL 种子已存在 `SQL:762` |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 供应商列表 + 新增/编辑弹窗（`F/views/erp/purchase/supplier/index.vue`、`F/views/erp/purchase/supplier/modules/form.vue`） | `erp/purchase/supplier/index`（对应 `views/erp/purchase/supplier/index.vue`，可被 `import.meta.glob("../views/**/*.vue")` 命中；`F/router/access.ts:17`；component 自动补 `.vue`，`frontend/packages/utils/src/helpers/generate-routes-backend.ts:81-89`） | GET `/erp/supplier/page`（`F/api/erp/purchase/supplier/index.ts:27-32`）；GET `/erp/supplier/get?id=`（:42-46）；POST `/erp/supplier/create`（:49-51）；PUT `/erp/supplier/update`（:54-56）；DELETE `/erp/supplier/delete?id=`（:59-61）；download `/erp/supplier/export-excel`（:64-66）；下拉 GET `/erp/supplier/simple-list`（:35-39，被采购订单/入库/退货 data.ts 引用） | 菜单 id 637；页面 permission 为空；按钮 `erp:supplier:create`（`supplier/index.vue:114`）、`erp:supplier:export`（:121）、`erp:supplier:update`（:134）、`erp:supplier:delete`（:142）；页面未使用 `erp:supplier:query` |

#### TODO

- 供应商名称在 Service 创建时无唯一性校验（`ErpSupplierServiceImpl.java:33-37`），是否需要对 `name` 加唯一键需业务确认。
- `tax_percent` 源码与前端均未约束精度（前端 `precision: 2`，`supplier/data.ts:101-108`），`numeric(24,6)` 为暂定值，需确认。

### 表 erp_purchase_order（采购订单主表）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/purchase/ErpPurchaseOrderDO.java:18-114`；Mapper `P/dal/mysql/purchase/ErpPurchaseOrderMapper.java:23-73`；Controller `P/controller/admin/purchase/ErpPurchaseOrderController.java:46-134`；前端 `F/views/erp/purchase/order/data.ts:257-452`、`F/views/erp/purchase/order/index.vue:25-226`、`F/api/erp/purchase/order/index.ts:57-98`
- **业务说明**：采购订单头，记录供应商、下单时间、含税金额与优惠/订金信息，并汇总入库数量与退货数量驱动审核、入库与退货状态。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 NOT NULL | 否 | 序列 `erp_purchase_order_seq` | 采购订单编号，主键；`@KeySequence("erp_purchase_order_seq")` | — | `ErpPurchaseOrderDO.java:31-32`；`ErpPurchaseOrderSaveReqVO.java:16` |
| 2 | no | no | String | varchar(64)（建议） | 否 | 无 | 采购订单号；前缀 `CGDD` + `yyyyMMdd` + 6 位自增（`ErpNoRedisDAO.java:57,86-94`），生成后 `selectByNo` 唯一性校验 | — | `ErpPurchaseOrderDO.java:36`；`ErpPurchaseOrderServiceImpl.java:72-75`；`ErpPurchaseOrderMapper.java:71-73` |
| 3 | status | status | Integer | int2 NOT NULL | 否 | 10（Service 固定未审核） | 采购状态；仅 10/20 两态；审核/反审核走 `update-status` | `ErpAuditStatus`：10 未审核 / 20 已审核（`ErpPurchaseOrderDO.java:40`；`ErpAuditStatus.java:20-21`）；字典 `erp_audit_status` | `ErpPurchaseOrderDO.java:42`；`ErpPurchaseOrderServiceImpl.java:79` |
| 4 | supplier_id | supplierId | Long | int8 NOT NULL | 否（`@NotNull`） | 无 | 供应商编号 | 逻辑关联 `erp_supplier.id`（`ErpPurchaseOrderDO.java:46`）；会用 `validateSupplier` 校验存在且启用 | `ErpPurchaseOrderDO.java:48`；`ErpPurchaseOrderSaveReqVO.java:19-20` |
| 5 | account_id | accountId | Long | int8 NULL | 是（仅在非空时校验） | NULL | 结算账户编号；为空时不校验，非空才 `validateAccount` | 逻辑关联 `erp_account.id`（`ErpPurchaseOrderDO.java:52`） | `ErpPurchaseOrderDO.java:54`；`ErpPurchaseOrderSaveReqVO.java:23`；`ErpPurchaseOrderServiceImpl.java:68-70` |
| 6 | order_time | orderTime | LocalDateTime | timestamp NOT NULL | 否（`@NotNull`） | 无 | 下单时间 | — | `ErpPurchaseOrderDO.java:58`；`ErpPurchaseOrderSaveReqVO.java:26-27` |
| 7 | total_count | totalCount | BigDecimal | numeric(24,6)（TODO 精度） | 否 | 0 | 合计数量；`sum(items.count)` | — | `ErpPurchaseOrderDO.java:63`；`ErpPurchaseOrderServiceImpl.java:114` |
| 8 | total_price | totalPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否 | 0 | 最终合计价格，单位：元；`totalProductPrice + totalTaxPrice - discountPrice` | — | `ErpPurchaseOrderDO.java:67-69`；`ErpPurchaseOrderServiceImpl.java:113-124` |
| 9 | total_product_price | totalProductPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否 | 0 | 合计产品价格，单位：元；`sum(items.totalPrice)` | — | `ErpPurchaseOrderDO.java:74`；`ErpPurchaseOrderServiceImpl.java:113-124` |
| 10 | total_tax_price | totalTaxPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否 | 0 | 合计税额，单位：元；`sum(items.taxPrice)` | — | `ErpPurchaseOrderDO.java:78`；`ErpPurchaseOrderServiceImpl.java:113-124` |
| 11 | discount_percent | discountPercent | BigDecimal | numeric(24,6)（TODO 精度） | 否（Service 将 null 置 0） | 0 | 优惠率，百分比；前端 0-100、`precision: 2` | — | `ErpPurchaseOrderDO.java:82`；`ErpPurchaseOrderServiceImpl.java:118-119` |
| 12 | discount_price | discountPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否 | 0 | 优惠金额，单位：元；`(totalProductPrice + totalTaxPrice) * discountPercent%` | — | `ErpPurchaseOrderDO.java:86-88`；`ErpPurchaseOrderServiceImpl.java:120-122` |
| 13 | deposit_price | depositPrice | BigDecimal | numeric(24,6)（TODO 精度） | 是 | NULL | 定金金额，单位：元；不参与 `total_price` 计算 | — | `ErpPurchaseOrderDO.java:92`；`ErpPurchaseOrderSaveReqVO.java:33` |
| 14 | file_url | fileUrl | String | varchar(512)（建议） | 是 | NULL | 附件地址；前端单文件上传 | — | `ErpPurchaseOrderDO.java:97`；`ErpPurchaseOrderSaveReqVO.java:36` |
| 15 | remark | remark | String | varchar(500)（建议） | 是 | NULL | 备注 | — | `ErpPurchaseOrderDO.java:101`；`ErpPurchaseOrderSaveReqVO.java:39` |
| 16 | in_count | inCount | BigDecimal | numeric(24,6)（TODO 精度） | 否 | 0 | 采购入库数量；已审核入库单汇总回写 | — | `ErpPurchaseOrderDO.java:107`；`ErpPurchaseOrderServiceImpl.java:199-207` |
| 17 | return_count | returnCount | BigDecimal | numeric(24,6)（TODO 精度） | 否 | 0 | 采购退货数量；退货单汇总回写 | — | `ErpPurchaseOrderDO.java:113`；`ErpPurchaseOrderServiceImpl.java:219-227` |

#### 索引/唯一键建议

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

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:purchase-order:create | 创建采购订单 | `ErpPurchaseOrderController.java:64` | 702（type=3，parent_id=700，`SQL:3659`） |
| erp:purchase-order:update | 更新采购订单 | `ErpPurchaseOrderController.java:71` | 703（type=3，parent_id=700，`SQL:3660`） |
| erp:purchase-order:update-status | 更新采购订单状态（审核/反审核） | `ErpPurchaseOrderController.java:79` | 706（type=3，parent_id=700，`SQL:3663`） |
| erp:purchase-order:delete | 删除采购订单 | `ErpPurchaseOrderController.java:89` | 704（type=3，parent_id=700，`SQL:3661`） |
| erp:purchase-order:query | 获得采购订单 / 分页 | `ErpPurchaseOrderController.java:98,118` | 701（type=3，parent_id=700，`SQL:3658`） |
| erp:purchase-order:export | 导出采购订单 Excel | `ErpPurchaseOrderController.java:126` | 705（type=3，parent_id=700，`SQL:3662`） |

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| erp_audit_status | 10 | 未审核（已存在） | `ErpAuditStatus.java:20`；`F/views/erp/purchase/order/data.ts:319,442`；SQL 种子已存在 `SQL:1068`（dict_type id=78，`SQL:2424`） |
| erp_audit_status | 20 | 已审核（已存在） | `ErpAuditStatus.java:21`；`F/views/erp/purchase/order/data.ts:319,442`；SQL 种子已存在 `SQL:1069` |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 采购订单列表 + 新增/编辑/详情弹窗（`F/views/erp/purchase/order/index.vue`、`F/views/erp/purchase/order/modules/form.vue`） | `erp/purchase/order/index`（对应 `views/erp/purchase/order/index.vue`；`SQL:3657` 菜单 id=700；glob 见 `F/router/access.ts:17`，补 `.vue` 见 `generate-routes-backend.ts:81-89`） | GET `/erp/purchase-order/page`（`F/api/erp/purchase/order/index.ts:57-62`）；GET `/erp/purchase-order/get?id=`（:65-69）；POST `/erp/purchase-order/create`（:72-74）；PUT `/erp/purchase-order/update`（:77-79）；PUT `/erp/purchase-order/update-status`（:82-86）；DELETE `/erp/purchase-order/delete`（:89-93）；download `/erp/purchase-order/export-excel`（:96-98）；下拉 GET `/erp/supplier/simple-list`、`/erp/account/simple-list`、`/erp/product/simple-list`、`/system/user/simple-list`（`order/data.ts:9-12,58,149,274,296,309`） | 菜单 id 700；页面 permission 为空；按钮 `erp:purchase-order:create`（`order/index.vue:153`）、`:export`（:160）、`:delete`（:169,215）、`:query`（:185）、`:update`（:192）、`:update-status`（:200） |
| 明细子表（`F/views/erp/purchase/order/modules/item-form.vue`） | 子组件，无独立菜单 | 产品下拉 GET `/erp/product/simple-list`（`item-form.vue:16,222`）；库存 GET `/erp/stock/get-count`（参数 productId；`item-form.vue:17,162`）；保存随父页面 create/update | 无独立权限；随父页面 `erp:purchase-order:update` 等 |
| 可入库/可退货订单选择弹窗（`F/views/erp/purchase/in/modules/purchase-order-select.vue`、`F/views/erp/purchase/return/modules/purchase-order-select.vue`） | 子组件，无独立菜单 | GET `/erp/purchase-order/page`，分别带 `inEnable:true`（`in/.../purchase-order-select.vue:49`）或 `returnEnable:true`（`return/.../purchase-order-select.vue:49`） | 需 `erp:purchase-order:query`（Controller:118） |

#### TODO

- 金额/数量列（total_count、total_price、total_product_price、total_tax_price、discount_percent、discount_price、deposit_price、in_count、return_count）源码未声明精度，`numeric(24,6)` 为暂定值，需确认。
- `deposit_price` 不参与 `total_price` 公式（`ErpPurchaseOrderDO.java:67`；`ErpPurchaseOrderServiceImpl.java:113-124`），是否为设计如此需业务确认。

### 表 erp_purchase_order_items（采购订单明细）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderItemDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/purchase/ErpPurchaseOrderItemDO.java:17-92`；Mapper `P/dal/mysql/purchase/ErpPurchaseOrderItemMapper.java:16-29`；Controller `P/controller/admin/purchase/ErpPurchaseOrderController.java:62-134`（随主单，无独立接口）；前端 `F/views/erp/purchase/order/data.ts:170-252`、`F/views/erp/purchase/order/modules/item-form.vue:119-320`、`F/api/erp/purchase/order/index.ts:35-53`
- **业务说明**：采购订单行项目，保存产品、单位、单价、数量、税率与行税额，并记录该行已入库/已退货数量。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 NOT NULL | 否 | 序列 `erp_purchase_order_items_seq` | 订单项编号，主键；`@KeySequence("erp_purchase_order_items_seq")` | — | `ErpPurchaseOrderItemDO.java:30-31`；`ErpPurchaseOrderSaveReqVO.java:48` |
| 2 | order_id | orderId | Long | int8 NOT NULL | 否 | 无 | 采购订单编号 | 逻辑关联 `erp_purchase_order.id`（`ErpPurchaseOrderItemDO.java:35`）；删除按 order_id（`ErpPurchaseOrderItemMapper.java:26-28`） | `ErpPurchaseOrderItemDO.java:37` |
| 3 | product_id | productId | Long | int8 NOT NULL | 否（`@NotNull`） | 无 | 产品编号 | 逻辑关联 `erp_product.id`（`ErpPurchaseOrderItemDO.java:41`） | `ErpPurchaseOrderItemDO.java:43`；`ErpPurchaseOrderSaveReqVO.java:51-52` |
| 4 | product_unit_id | productUnitId | Long | int8 NOT NULL | 否（`@NotNull`） | 无 | 产品单位编号；冗余字段，Service 强制用产品 `unitId` 覆盖 | 逻辑关联 `erp_product.unit_id`（`ErpPurchaseOrderItemDO.java:47`） | `ErpPurchaseOrderItemDO.java:49`；`ErpPurchaseOrderSaveReqVO.java:55-56`；`ErpPurchaseOrderServiceImpl.java:155-160` |
| 5 | product_price | productPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否（0 为有效值） | 0 | 产品单位单价，单位：元 | — | `ErpPurchaseOrderItemDO.java:54`；`ErpPurchaseOrderSaveReqVO.java:59` |
| 6 | count | count | BigDecimal | numeric(24,6)（TODO 精度） | 否（`@NotNull`） | 无 | 数量 | — | `ErpPurchaseOrderItemDO.java:58`；`ErpPurchaseOrderSaveReqVO.java:62-63` |
| 7 | total_price | totalPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否 | 0 | 总价，单位：元；`productPrice * count`，保留 2 位 HALF_UP | — | `ErpPurchaseOrderItemDO.java:62-64`；`ErpPurchaseOrderServiceImpl.java:161` |
| 8 | tax_percent | taxPercent | BigDecimal | numeric(24,6)（TODO 精度） | 是 | NULL | 税率，百分比；为空时不计税额 | — | `ErpPurchaseOrderItemDO.java:68`；`ErpPurchaseOrderServiceImpl.java:165-167` |
| 9 | tax_price | taxPrice | BigDecimal | numeric(24,6)（TODO 精度） | 是 | 0 | 税额，单位：元；`totalPrice * taxPercent%` | — | `ErpPurchaseOrderItemDO.java:72-74`；`ErpPurchaseOrderServiceImpl.java:165-167` |
| 10 | remark | remark | String | varchar(500)（建议） | 是 | NULL | 备注 | — | `ErpPurchaseOrderItemDO.java:79`；`ErpPurchaseOrderSaveReqVO.java:69` |
| 11 | in_count | inCount | BigDecimal | numeric(24,6)（TODO 精度） | 否 | 0 | 采购入库数量；不可超过 `count` | — | `ErpPurchaseOrderItemDO.java:85`；`ErpPurchaseOrderServiceImpl.java:199-207` |
| 12 | return_count | returnCount | BigDecimal | numeric(24,6)（TODO 精度） | 否 | 0 | 采购退货数量；不可超过 `in_count` | — | `ErpPurchaseOrderItemDO.java:91`；`ErpPurchaseOrderServiceImpl.java:219-227` |

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpPurchaseOrderItemDO.java:30`） |
| 普通索引（建议） | order_id | 按订单查明细（`ErpPurchaseOrderItemMapper.java:18-24`）；删除明细（同文件 :26-28）；分页联表 `items.order_id = t.id`（`ErpPurchaseOrderMapper.java:59`） |
| 普通索引（建议） | product_id | 分页按产品过滤（`ErpPurchaseOrderMapper.java:60`）；产品删除前引用计数（`ErpProductServiceImpl.java:104-111`） |
| — | (order_id, product_id) | 前端允许同一订单重复选择同一产品（`order/modules/item-form.vue:152-166`），当前无业务唯一性依据，不建议建唯一键（见 TODO） |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| 无独立权限串 | 子表无独立 Controller；查询/保存随主单 `/erp/purchase-order/get`、`/page`、`/create`、`/update` 的 `@PreAuthorize` 覆盖 | `ErpPurchaseOrderController.java:98,118,64,71` | 随 701/702/703 |

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| — | — | — | 无字典字段 |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 订单明细子表（`F/views/erp/purchase/order/modules/item-form.vue`） | 子组件，无独立菜单 | 产品下拉 GET `/erp/product/simple-list`（`item-form.vue:16,222`）；库存 GET `/erp/stock/get-count`（参数 productId；`item-form.vue:17,162`）；随父页面 `createPurchaseOrder` / `updatePurchaseOrder` / `getPurchaseOrder`（`F/api/erp/purchase/order/index.ts:65-79`） | 无独立权限；随父页面 `erp:purchase-order:update` 等 |

#### TODO

- 金额/数量列（product_price、count、total_price、tax_percent、tax_price、in_count、return_count）源码未声明精度，`numeric(24,6)` 为暂定值，需确认。
- 同一订单是否允许同一产品多行：前端可重复选择产品（`order/modules/item-form.vue:152-166`），当前无唯一约束；是否应加 `(order_id, product_id)` 唯一键需业务确认。
- `ErpPurchaseOrderSaveReqVO.items` 缺少 `@Valid`（`ErpPurchaseOrderSaveReqVO.java:42`），嵌套 Item 的 `@NotNull` 不会级联校验；是否补 `@Valid` 待确认。

### 表 erp_purchase_in（采购入库主表）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/purchase/ErpPurchaseInDO.java:18-121`；Mapper `P/dal/mysql/purchase/ErpPurchaseInMapper.java:26-75`；Controller `P/controller/admin/purchase/ErpPurchaseInController.java:47-135`；前端 `F/views/erp/purchase/in/data.ts:320-525`、`F/views/erp/purchase/in/index.vue:25-226`、`F/api/erp/purchase/in/index.ts:51-101`
- **业务说明**：采购入库单头，由已审核采购订单生成，记录入库金额、优惠、其他费用与已付款金额，审核后驱动库存增加并回写订单入库进度。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 NOT NULL | 否 | 序列 `erp_purchase_in_seq` | 采购入库编号，主键；`@KeySequence("erp_purchase_in_seq")` | — | `ErpPurchaseInDO.java:31-32`；`ErpPurchaseInSaveReqVO.java:18` |
| 2 | no | no | String | varchar(64)（建议；P-11 待定：夹具为 255） | 否 | 无 | 采购入库单号；前缀 `CGRK` + `yyyyMMdd` + 6 位自增，生成后唯一性校验 | — | `ErpPurchaseInDO.java:36`；`ErpNoRedisDAO.java:61,86-94`；`ErpPurchaseInServiceImpl.java:83-86` |
| 3 | status | status | Integer | int2 NOT NULL | 否 | 10（Service 固定未审核） | 入库状态；10/20 两态 | `ErpAuditStatus`：10 未审核 / 20 已审核（`ErpPurchaseInDO.java:40`；`ErpAuditStatus.java:20-21`）；字典 `erp_audit_status` | `ErpPurchaseInDO.java:42`；`ErpPurchaseInServiceImpl.java:90` |
| 4 | supplier_id | supplierId | Long | int8 NOT NULL | 否 | 无 | 供应商编号；从采购订单冗余 | 逻辑关联 `erp_supplier.id`（`ErpPurchaseInDO.java:46`） | `ErpPurchaseInDO.java:48`；`ErpPurchaseInServiceImpl.java:89-91` |
| 5 | account_id | accountId | Long | int8 NOT NULL | 否（Service 无条件校验，等价必填） | 无 | 结算账户编号 | 逻辑关联 `erp_account.id`（`ErpPurchaseInDO.java:52`） | `ErpPurchaseInDO.java:54`；`ErpPurchaseInSaveReqVO.java:21`；`ErpPurchaseInServiceImpl.java:81` |
| 6 | in_time | inTime | LocalDateTime | timestamp NOT NULL | 否（`@NotNull`） | 无 | 入库时间 | — | `ErpPurchaseInDO.java:58`；`ErpPurchaseInSaveReqVO.java:24-25` |
| 7 | order_id | orderId | Long | int8 NOT NULL | 否（`@NotNull`） | 无 | 采购订单编号 | 逻辑关联 `erp_purchase_order.id`（`ErpPurchaseInDO.java:63`）；必须已审核 | `ErpPurchaseInDO.java:65`；`ErpPurchaseInSaveReqVO.java:28-29`；`ErpPurchaseInServiceImpl.java:77` |
| 8 | order_no | orderNo | String | varchar(64)（建议；P-11 待定：夹具为 255） | 否 | 无 | 采购订单号；冗余字段，从订单带出 | 逻辑关联 `erp_purchase_order.no`（`ErpPurchaseInDO.java:69`） | `ErpPurchaseInDO.java:71`；`ErpPurchaseInServiceImpl.java:89-91` |
| 9 | total_count | totalCount | BigDecimal | numeric(24,6)（TODO 精度） | 否 | 0 | 合计数量；`sum(items.count)` | — | `ErpPurchaseInDO.java:76`；`ErpPurchaseInServiceImpl.java:135` |
| 10 | total_price | totalPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否 | 0 | 最终合计价格，单位：元；`totalProductPrice + totalTaxPrice - discountPrice + otherPrice` | — | `ErpPurchaseInDO.java:80-82`；`ErpPurchaseInServiceImpl.java:138-144` |
| 11 | payment_price | paymentPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否 | 0 | 已支付金额，单位：元；不得超过 `total_price` | 与 `ErpFinancePaymentDO` 结合（`ErpPurchaseInDO.java:86`） | `ErpPurchaseInDO.java:88`；`ErpPurchaseInServiceImpl.java:209-218` |
| 12 | total_product_price | totalProductPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否 | 0 | 合计产品价格，单位：元；`sum(items.totalPrice)` | — | `ErpPurchaseInDO.java:93`；`ErpPurchaseInServiceImpl.java:136` |
| 13 | total_tax_price | totalTaxPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否 | 0 | 合计税额，单位：元；`sum(items.taxPrice)` | — | `ErpPurchaseInDO.java:97`；`ErpPurchaseInServiceImpl.java:137` |
| 14 | discount_percent | discountPercent | BigDecimal | numeric(24,6)（TODO 精度） | 否（Service 将 null 置 0） | 0 | 优惠率，百分比；前端 0-100、`precision: 2` | — | `ErpPurchaseInDO.java:101`；`ErpPurchaseInServiceImpl.java:140-142` |
| 15 | discount_price | discountPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否 | 0 | 优惠金额，单位：元；`(totalProductPrice + totalTaxPrice) * discountPercent%` | — | `ErpPurchaseInDO.java:105-107`；`ErpPurchaseInServiceImpl.java:143` |
| 16 | other_price | otherPrice | BigDecimal | numeric(24,6)（TODO 精度） | 是（VO 未校验，Service 直接加法） | NULL | 其它金额，单位：元 | — | `ErpPurchaseInDO.java:111`；`ErpPurchaseInSaveReqVO.java:35`；`ErpPurchaseInServiceImpl.java:144` |
| 17 | file_url | fileUrl | String | varchar(512)（建议） | 是 | NULL | 附件地址；前端单文件上传 | — | `ErpPurchaseInDO.java:116`；`ErpPurchaseInSaveReqVO.java:38` |
| 18 | remark | remark | String | varchar(500)（建议；P-11 待定：夹具为 1024） | 是 | NULL | 备注 | — | `ErpPurchaseInDO.java:120`；`ErpPurchaseInSaveReqVO.java:41` |

#### 索引/唯一键建议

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

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:purchase-in:create | 创建采购入库 | `ErpPurchaseInController.java:65` | 709（type=3，parent_id=707，`SQL:3666`） |
| erp:purchase-in:update | 更新采购入库 | `ErpPurchaseInController.java:72` | 710（type=3，parent_id=707，`SQL:3667`） |
| erp:purchase-in:update-status | 更新采购入库状态（审核/反审核） | `ErpPurchaseInController.java:80` | 713（type=3，parent_id=707，`SQL:3670`） |
| erp:purchase-in:delete | 删除采购入库 | `ErpPurchaseInController.java:90` | 711（type=3，parent_id=707，`SQL:3668`） |
| erp:purchase-in:query | 获得采购入库 / 分页 | `ErpPurchaseInController.java:99,119` | 708（type=3，parent_id=707，`SQL:3665`） |
| erp:purchase-in:export | 导出采购入库 Excel | `ErpPurchaseInController.java:127` | 712（type=3，parent_id=707，`SQL:3669`） |

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| erp_audit_status | 10 | 未审核（已存在） | `ErpAuditStatus.java:20`；`F/views/erp/purchase/in/data.ts:430,515`；SQL 种子已存在 `SQL:1068` |
| erp_audit_status | 20 | 已审核（已存在） | `ErpAuditStatus.java:21`；`F/views/erp/purchase/in/data.ts:430,515`；SQL 种子已存在 `SQL:1069` |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 采购入库列表 + 新增/编辑/详情弹窗（`F/views/erp/purchase/in/index.vue`、`F/views/erp/purchase/in/modules/form.vue`） | `erp/purchase/in/index`（对应 `views/erp/purchase/in/index.vue`；`SQL:3664` 菜单 id=707） | GET `/erp/purchase-in/page`（`F/api/erp/purchase/in/index.ts:51-58`）；GET `/erp/purchase-in/get?id=`（:61-65）；POST `/erp/purchase-in/create`（:68-70）；PUT `/erp/purchase-in/update`（:73-75）；PUT `/erp/purchase-in/update-status`（:78-85）；DELETE `/erp/purchase-in/delete`（:88-94）；download `/erp/purchase-in/export-excel`（:97-101）；下拉 GET `/erp/supplier/simple-list`、`/erp/warehouse/simple-list`、`/erp/account/simple-list`、`/erp/product/simple-list`、`/system/user/simple-list`（`in/data.ts:9-13,72,188,336,358,371,384,406`） | 菜单 id 707；页面 permission 为空；按钮 `erp:purchase-in:create`（`in/index.vue:153`）、`:export`（:160）、`:delete`（:169,215）、`:query`（:185）、`:update`（:192）、`:update-status`（:200） |
| 明细子表（`F/views/erp/purchase/in/modules/item-form.vue`） | 子组件，无独立菜单 | 产品下拉 GET `/erp/product/simple-list`（`item-form.vue:16,227`）；仓库下拉 GET `/erp/warehouse/simple-list`（`item-form.vue:18,228`）；库存 GET `/erp/stock/get`（参数 productId、warehouseId；:17,98,164） | 无独立权限；随父页面 |
| 关联订单选择（`F/views/erp/purchase/in/modules/purchase-order-select.vue`） | 子组件，无独立菜单 | GET `/erp/purchase-order/page`，`inEnable:true`（:49） | 需 `erp:purchase-order:query` |

#### TODO

- 金额/数量列（total_count、total_price、payment_price、total_product_price、total_tax_price、discount_percent、discount_price、other_price）源码未声明精度，`numeric(24,6)` 为暂定值，需确认。
- `account_id` 在 SaveReqVO 无 `@NotNull`（`ErpPurchaseInSaveReqVO.java:21`），但 Service 无条件 `validateAccount`（`ErpPurchaseInServiceImpl.java:81`）；已按 `docs/plan.md §3.2.2` 的 `account_id` 矩阵定为 **`NOT NULL`**（Service 无条件校验，等价必填），不再是待定项。
- `other_price` 参与加法时无 null 兜底（`ErpPurchaseInServiceImpl.java:144`），为 null 存在 NPE 风险，默认值需确认。

### 表 erp_purchase_in_items（采购入库明细）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInItemDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/purchase/ErpPurchaseInItemDO.java:18-94`；Mapper `P/dal/mysql/purchase/ErpPurchaseInItemMapper.java:23-54`；Controller `P/controller/admin/purchase/ErpPurchaseInController.java:63-135`（随主单，无独立接口）；前端 `F/views/erp/purchase/in/data.ts:209-314`、`F/views/erp/purchase/in/modules/item-form.vue:237-327`、`F/api/erp/purchase/in/index.ts:28-47`
- **业务说明**：采购入库行项目，关联订单项与仓库，保存入库数量、单价、税率与税额，作为库存增加与订单入库数量回写的依据。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 NOT NULL | 否 | 序列 `erp_purchase_in_items_seq` | 入库项编号，主键；`@KeySequence("erp_purchase_in_items_seq")` | — | `ErpPurchaseInItemDO.java:31-32`；`ErpPurchaseInSaveReqVO.java:51` |
| 2 | in_id | inId | Long | int8 NOT NULL | 否 | 无 | 采购入库编号 | 逻辑关联 `erp_purchase_in.id`（`ErpPurchaseInItemDO.java:36`）；删除按 in_id（`ErpPurchaseInItemMapper.java:33-35`） | `ErpPurchaseInItemDO.java:38` |
| 3 | order_item_id | orderItemId | Long | int8 NOT NULL | 否（`@NotNull`） | 无 | 采购订单项编号；用于更新关联订单项的入库数量 | 逻辑关联 `erp_purchase_order_items.id`（`ErpPurchaseInItemDO.java:42`） | `ErpPurchaseInItemDO.java:45`；`ErpPurchaseInSaveReqVO.java:54-55` |
| 4 | warehouse_id | warehouseId | Long | int8 NOT NULL | 否（`@NotNull`） | 无 | 仓库编号 | 逻辑关联 `erp_warehouse.id`（`ErpPurchaseInItemDO.java:49`） | `ErpPurchaseInItemDO.java:51`；`ErpPurchaseInSaveReqVO.java:58-59` |
| 5 | product_id | productId | Long | int8 NOT NULL | 否（`@NotNull`） | 无 | 产品编号 | 逻辑关联 `erp_product.id`（`ErpPurchaseInItemDO.java:55`） | `ErpPurchaseInItemDO.java:57`；`ErpPurchaseInSaveReqVO.java:62-63` |
| 6 | product_unit_id | productUnitId | Long | int8 NOT NULL | 否（`@NotNull`） | 无 | 产品单位编号；冗余字段，Service 强制用产品 `unitId` 覆盖 | 逻辑关联 `erp_product.unit_id`（`ErpPurchaseInItemDO.java:61`） | `ErpPurchaseInItemDO.java:63`；`ErpPurchaseInSaveReqVO.java:66-67`；`ErpPurchaseInServiceImpl.java:220-236` |
| 7 | product_price | productPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否（0 为有效值） | 0 | 产品单位单价，单位：元 | — | `ErpPurchaseInItemDO.java:68`；`ErpPurchaseInSaveReqVO.java:70` |
| 8 | count | count | BigDecimal | numeric(24,6)（TODO 精度） | 否（`@NotNull`） | 无 | 数量；后端 `@DecimalMin(0, exclusive)` 要求大于 0 | — | `ErpPurchaseInItemDO.java:72`；`ErpPurchaseInSaveReqVO.java:73-75` |
| 9 | total_price | totalPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否 | 0 | 总价，单位：元；`productPrice * count`，保留 2 位 HALF_UP | — | `ErpPurchaseInItemDO.java:76-78`；`ErpPurchaseInServiceImpl.java:220-236` |
| 10 | tax_percent | taxPercent | BigDecimal | numeric(24,6)（TODO 精度） | 是 | NULL | 税率，百分比；为空时不计税额 | — | `ErpPurchaseInItemDO.java:82`；`ErpPurchaseInServiceImpl.java:220-236` |
| 11 | tax_price | taxPrice | BigDecimal | numeric(24,6)（TODO 精度） | 是 | 0 | 税额，单位：元；`totalPrice * taxPercent%` | — | `ErpPurchaseInItemDO.java:86-88`；`ErpPurchaseInServiceImpl.java:220-236` |
| 12 | remark | remark | String | varchar(500)（建议） | 是 | NULL | 备注 | — | `ErpPurchaseInItemDO.java:93`；`ErpPurchaseInSaveReqVO.java:81` |

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpPurchaseInItemDO.java:31`） |
| 普通索引（建议） | in_id | 按入库单查明细（`ErpPurchaseInItemMapper.java:25-31`）；删除明细（:33-35）；分页联表 `items.in_id = t.id`（`ErpPurchaseInMapper.java:50`） |
| 普通索引（建议） | order_item_id | 按 `in_id` 集合汇总 `SUM(count) GROUP BY order_item_id`（`ErpPurchaseInItemMapper.java:48-51`） |
| 普通索引（建议） | warehouse_id | 分页按仓库过滤（`ErpPurchaseInMapper.java:51`） |
| 普通索引（建议） | product_id | 分页按产品过滤（`ErpPurchaseInMapper.java:52`）；产品删除前引用计数（`ErpProductServiceImpl.java:104-111`） |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| 无独立权限串 | 子表无独立 Controller；查询/保存随主单 `/erp/purchase-in/get`、`/page`、`/create`、`/update` 的 `@PreAuthorize` 覆盖 | `ErpPurchaseInController.java:99,119,65,72` | 随 708/709/710 |

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| — | — | — | 无字典字段 |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 入库明细子表（`F/views/erp/purchase/in/modules/item-form.vue`） | 子组件，无独立菜单 | 产品下拉 GET `/erp/product/simple-list`（`item-form.vue:16,227`）；仓库下拉 GET `/erp/warehouse/simple-list`（`item-form.vue:18,228`）；库存 GET `/erp/stock/get`（参数 productId、warehouseId；:17,98,164）；随父页面 create/update/get | 无独立权限；随父页面 `erp:purchase-in:update` 等 |

#### TODO

- 金额/数量列（product_price、count、total_price、tax_percent、tax_price）源码未声明精度，`numeric(24,6)` 为暂定值，需确认。
- `count` 的后端约束为 `@DecimalMin(0, exclusive)`（`ErpPurchaseInSaveReqVO.java:73-75`），是否在 DDL 层加 `CHECK (count > 0)` 待确认。

### 表 erp_purchase_return（采购退货主表）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/purchase/ErpPurchaseReturnDO.java:18-121`；Mapper `P/dal/mysql/purchase/ErpPurchaseReturnMapper.java:25-68`；Controller `P/controller/admin/purchase/ErpPurchaseReturnController.java:47-135`；前端 `F/views/erp/purchase/return/data.ts:320-512`、`F/views/erp/purchase/return/index.vue:25-226`、`F/api/erp/purchase/return/index.ts:47-98`
- **业务说明**：采购退货单头，由已审核采购订单生成，记录退货金额、优惠、其他费用与已退款金额，审核后驱动库存扣减并回写订单退货数量。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 NOT NULL | 否 | 序列 `erp_purchase_return_seq` | 采购退货编号，主键；`@KeySequence("erp_purchase_return_seq")` | — | `ErpPurchaseReturnDO.java:31-32`；`ErpPurchaseReturnSaveReqVO.java:16` |
| 2 | no | no | String | varchar(64)（建议） | 否 | 无 | 采购退货单号；前缀 `CGTH` + `yyyyMMdd` + 6 位自增，生成后唯一性校验 | — | `ErpPurchaseReturnDO.java:36`；`ErpNoRedisDAO.java:65,86-94`；`ErpPurchaseReturnServiceImpl.java:78-81` |
| 3 | status | status | Integer | int2 NOT NULL | 否 | 10（Service 固定未审核） | 退货状态；10/20 两态 | `ErpAuditStatus`：10 未审核 / 20 已审核（`ErpPurchaseReturnDO.java:40`；`ErpAuditStatus.java:20-21`）；字典 `erp_audit_status` | `ErpPurchaseReturnDO.java:42`；`ErpPurchaseReturnServiceImpl.java:85` |
| 4 | supplier_id | supplierId | Long | int8 NOT NULL | 否 | 无 | 供应商编号；从采购订单冗余 | 逻辑关联 `erp_supplier.id`（`ErpPurchaseReturnDO.java:46`） | `ErpPurchaseReturnDO.java:48`；`ErpPurchaseReturnServiceImpl.java:84-86` |
| 5 | account_id | accountId | Long | int8 NOT NULL | 否（Service 无条件校验，等价必填） | 无 | 结算账户编号 | 逻辑关联 `erp_account.id`（`ErpPurchaseReturnDO.java:52`） | `ErpPurchaseReturnDO.java:54`；`ErpPurchaseReturnSaveReqVO.java:19`；`ErpPurchaseReturnServiceImpl.java:76` |
| 6 | return_time | returnTime | LocalDateTime | timestamp NOT NULL | 否（`@NotNull`） | 无 | 退货时间 | — | `ErpPurchaseReturnDO.java:58`；`ErpPurchaseReturnSaveReqVO.java:22-23` |
| 7 | order_id | orderId | Long | int8 NOT NULL | 否（`@NotNull`） | 无 | 采购订单编号 | 逻辑关联 `erp_purchase_order.id`（`ErpPurchaseReturnDO.java:63`）；必须已审核 | `ErpPurchaseReturnDO.java:65`；`ErpPurchaseReturnSaveReqVO.java:26-27`；`ErpPurchaseReturnServiceImpl.java:72` |
| 8 | order_no | orderNo | String | varchar(64)（建议） | 否 | 无 | 采购订单号；冗余字段，从订单带出 | 逻辑关联 `erp_purchase_order.no`（`ErpPurchaseReturnDO.java:69`） | `ErpPurchaseReturnDO.java:71`；`ErpPurchaseReturnServiceImpl.java:84-86` |
| 9 | total_count | totalCount | BigDecimal | numeric(24,6)（TODO 精度） | 否 | 0 | 合计数量；`sum(items.count)` | — | `ErpPurchaseReturnDO.java:76`；`ErpPurchaseReturnServiceImpl.java:130` |
| 10 | total_price | totalPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否 | 0 | 最终合计价格，单位：元；`totalProductPrice + totalTaxPrice - discountPrice + otherPrice` | — | `ErpPurchaseReturnDO.java:80-82`；`ErpPurchaseReturnServiceImpl.java:133-139` |
| 11 | refund_price | refundPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否 | 0 | 已退款金额，单位：元；不得超过 `total_price` | 与 `ErpFinancePaymentDO` 结合（`ErpPurchaseReturnDO.java:86`） | `ErpPurchaseReturnDO.java:88`；`ErpPurchaseReturnServiceImpl.java:187-196` |
| 12 | total_product_price | totalProductPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否 | 0 | 合计产品价格，单位：元；`sum(items.totalPrice)` | — | `ErpPurchaseReturnDO.java:93`；`ErpPurchaseReturnServiceImpl.java:131` |
| 13 | total_tax_price | totalTaxPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否 | 0 | 合计税额，单位：元；`sum(items.taxPrice)` | — | `ErpPurchaseReturnDO.java:97`；`ErpPurchaseReturnServiceImpl.java:132` |
| 14 | discount_percent | discountPercent | BigDecimal | numeric(24,6)（TODO 精度） | 否（Service 将 null 置 0） | 0 | 优惠率，百分比；前端 0-100、`precision: 2` | — | `ErpPurchaseReturnDO.java:101`；`ErpPurchaseReturnServiceImpl.java:135-137` |
| 15 | discount_price | discountPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否 | 0 | 优惠金额，单位：元；`(totalProductPrice + totalTaxPrice) * discountPercent%` | — | `ErpPurchaseReturnDO.java:105-107`；`ErpPurchaseReturnServiceImpl.java:138` |
| 16 | other_price | otherPrice | BigDecimal | numeric(24,6)（TODO 精度） | 是（VO 未校验，Service 直接加法） | NULL | 其它金额，单位：元 | — | `ErpPurchaseReturnDO.java:111`；`ErpPurchaseReturnSaveReqVO.java:33`；`ErpPurchaseReturnServiceImpl.java:139` |
| 17 | file_url | fileUrl | String | varchar(512)（建议） | 是 | NULL | 附件地址；前端单文件上传 | — | `ErpPurchaseReturnDO.java:116`；`ErpPurchaseReturnSaveReqVO.java:36` |
| 18 | remark | remark | String | varchar(500)（建议） | 是 | NULL | 备注 | — | `ErpPurchaseReturnDO.java:120`；`ErpPurchaseReturnSaveReqVO.java:39` |

#### 索引/唯一键建议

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

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:purchase-return:create | 创建采购退货 | `ErpPurchaseReturnController.java:65` | 716（type=3，parent_id=714，`SQL:3673`） |
| erp:purchase-return:update | 更新采购退货 | `ErpPurchaseReturnController.java:72` | 717（type=3，parent_id=714，`SQL:3674`） |
| erp:purchase-return:update-status | 更新采购退货状态（审核/反审核） | `ErpPurchaseReturnController.java:80` | 720（type=3，parent_id=714，`SQL:3677`） |
| erp:purchase-return:delete | 删除采购退货 | `ErpPurchaseReturnController.java:90` | 718（type=3，parent_id=714，`SQL:3675`） |
| erp:purchase-return:query | 获得采购退货 / 分页 | `ErpPurchaseReturnController.java:99,119` | 715（type=3，parent_id=714，`SQL:3672`） |
| erp:purchase-return:export | 导出采购退货 Excel | `ErpPurchaseReturnController.java:127` | 719（type=3，parent_id=714，`SQL:3676`） |

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| erp_audit_status | 10 | 未审核（已存在） | `ErpAuditStatus.java:20`；`F/views/erp/purchase/return/data.ts:417,502`；SQL 种子已存在 `SQL:1068` |
| erp_audit_status | 20 | 已审核（已存在） | `ErpAuditStatus.java:21`；`F/views/erp/purchase/return/data.ts:417,502`；SQL 种子已存在 `SQL:1069` |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 采购退货列表 + 新增/编辑/详情弹窗（`F/views/erp/purchase/return/index.vue`、`F/views/erp/purchase/return/modules/form.vue`） | `erp/purchase/return/index`（对应 `views/erp/purchase/return/index.vue`；`SQL:3671` 菜单 id=714） | GET `/erp/purchase-return/page`（`F/api/erp/purchase/return/index.ts:47-54`）；GET `/erp/purchase-return/get?id=`（:57-61）；POST `/erp/purchase-return/create`（:64-68）；PUT `/erp/purchase-return/update`（:71-75）；PUT `/erp/purchase-return/update-status`（:78-82）；DELETE `/erp/purchase-return/delete`（:85-91）；download `/erp/purchase-return/export-excel`（:94-98）；下拉 GET `/erp/supplier/simple-list`、`/erp/warehouse/simple-list`、`/erp/account/simple-list`、`/erp/product/simple-list`、`/system/user/simple-list`（`return/data.ts:9-13,72,187,336,358,371,384`） | 菜单 id 714；页面 permission 为空；按钮 `erp:purchase-return:create`（`return/index.vue:153`）、`:export`（:160）、`:delete`（:169,215）、`:query`（:185）、`:update`（:192）、`:update-status`（:200） |
| 明细子表（`F/views/erp/purchase/return/modules/item-form.vue`） | 子组件，无独立菜单 | 产品下拉 GET `/erp/product/simple-list`（`item-form.vue:15,232`）；仓库下拉 GET `/erp/warehouse/simple-list`（`item-form.vue:17,233`）；库存 GET `/erp/stock/get`（参数 productId、warehouseId；:16,99,169） | 无独立权限；随父页面 |
| 关联订单选择（`F/views/erp/purchase/return/modules/purchase-order-select.vue`） | 子组件，无独立菜单 | GET `/erp/purchase-order/page`，`returnEnable:true`（:49） | 需 `erp:purchase-order:query` |

#### TODO

- 金额/数量列（total_count、total_price、refund_price、total_product_price、total_tax_price、discount_percent、discount_price、other_price）源码未声明精度，`numeric(24,6)` 为暂定值，需确认。
- `account_id` 在 SaveReqVO 无 `@NotNull`（`ErpPurchaseReturnSaveReqVO.java:19`），但 Service 无条件 `validateAccount`（`ErpPurchaseReturnServiceImpl.java:76`）；已按 `docs/plan.md §3.2.2` 的 `account_id` 矩阵定为 **`NOT NULL`**（Service 无条件校验，等价必填），不再是待定项。
- `other_price` 参与加法时无 null 兜底（`ErpPurchaseReturnServiceImpl.java:139`），为 null 存在 NPE 风险，默认值需确认。
- `ErpPurchaseReturnMapper.java:45` 的 `refundEnable` 条件使用 `ErpPurchaseInDO::getStatus`（类名疑似复制错误，实际列仍为 `status`），需确认是否修正。

### 表 erp_purchase_return_items（采购退货明细）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnItemDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/purchase/ErpPurchaseReturnItemDO.java:18-94`；Mapper `P/dal/mysql/purchase/ErpPurchaseReturnItemMapper.java:23-54`；Controller `P/controller/admin/purchase/ErpPurchaseReturnController.java:63-135`（随主单，无独立接口）；前端 `F/views/erp/purchase/return/data.ts:208-314`、`F/views/erp/purchase/return/modules/item-form.vue:237-327`、`F/api/erp/purchase/return/index.ts:25-43`
- **业务说明**：采购退货行项目，关联订单项与仓库，保存退货数量、单价、税率与税额，作为库存扣减与订单退货数量回写的依据。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 NOT NULL | 否 | 序列 `erp_purchase_return_items_seq` | 退货项编号，主键；`@KeySequence("erp_purchase_return_items_seq")` | — | `ErpPurchaseReturnItemDO.java:31-32`；`ErpPurchaseReturnSaveReqVO.java:48` |
| 2 | return_id | returnId | Long | int8 NOT NULL | 否 | 无 | 采购退货编号 | 逻辑关联 `erp_purchase_return.id`（`ErpPurchaseReturnItemDO.java:36`）；删除按 return_id（`ErpPurchaseReturnItemMapper.java:33-35`） | `ErpPurchaseReturnItemDO.java:38` |
| 3 | order_item_id | orderItemId | Long | int8 NOT NULL | 否（`@NotNull`） | 无 | 采购订单项编号；用于更新关联订单项的退货数量 | 逻辑关联 `erp_purchase_order_items.id`（`ErpPurchaseReturnItemDO.java:42`） | `ErpPurchaseReturnItemDO.java:45`；`ErpPurchaseReturnSaveReqVO.java:51-52` |
| 4 | warehouse_id | warehouseId | Long | int8 NOT NULL | 否（`@NotNull`） | 无 | 仓库编号 | 逻辑关联 `erp_warehouse.id`（`ErpPurchaseReturnItemDO.java:49`） | `ErpPurchaseReturnItemDO.java:51`；`ErpPurchaseReturnSaveReqVO.java:55-56` |
| 5 | product_id | productId | Long | int8 NOT NULL | 否（`@NotNull`） | 无 | 产品编号 | 逻辑关联 `erp_product.id`（`ErpPurchaseReturnItemDO.java:55`） | `ErpPurchaseReturnItemDO.java:57`；`ErpPurchaseReturnSaveReqVO.java:59-60` |
| 6 | product_unit_id | productUnitId | Long | int8 NOT NULL | 否（`@NotNull`） | 无 | 产品单位编号；冗余字段，Service 强制用产品 `unitId` 覆盖 | 逻辑关联 `erp_product.unit_id`（`ErpPurchaseReturnItemDO.java:61`） | `ErpPurchaseReturnItemDO.java:63`；`ErpPurchaseReturnSaveReqVO.java:63-64`；`ErpPurchaseReturnServiceImpl.java:198-214` |
| 7 | product_price | productPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否（0 为有效值） | 0 | 产品单位单价，单位：元 | — | `ErpPurchaseReturnItemDO.java:68`；`ErpPurchaseReturnSaveReqVO.java:67` |
| 8 | count | count | BigDecimal | numeric(24,6)（TODO 精度） | 否（`@NotNull`） | 无 | 数量；后端仅 `@NotNull`，无 `@DecimalMin` | — | `ErpPurchaseReturnItemDO.java:72`；`ErpPurchaseReturnSaveReqVO.java:70-71` |
| 9 | total_price | totalPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否 | 0 | 总价，单位：元；`productPrice * count`，保留 2 位 HALF_UP | — | `ErpPurchaseReturnItemDO.java:76-78`；`ErpPurchaseReturnServiceImpl.java:198-214` |
| 10 | tax_percent | taxPercent | BigDecimal | numeric(24,6)（TODO 精度） | 是 | NULL | 税率，百分比；为空时不计税额 | — | `ErpPurchaseReturnItemDO.java:82`；`ErpPurchaseReturnServiceImpl.java:198-214` |
| 11 | tax_price | taxPrice | BigDecimal | numeric(24,6)（TODO 精度） | 是 | 0 | 税额，单位：元；`totalPrice * taxPercent%` | — | `ErpPurchaseReturnItemDO.java:86-88`；`ErpPurchaseReturnServiceImpl.java:198-214` |
| 12 | remark | remark | String | varchar(500)（建议） | 是 | NULL | 备注 | — | `ErpPurchaseReturnItemDO.java:93`；`ErpPurchaseReturnSaveReqVO.java:77` |

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpPurchaseReturnItemDO.java:31`） |
| 普通索引（建议） | return_id | 按退货单查明细（`ErpPurchaseReturnItemMapper.java:25-31`）；删除明细（:33-35）；分页联表 `items.return_id = t.id`（`ErpPurchaseReturnMapper.java:49`） |
| 普通索引（建议） | order_item_id | 按 `return_id` 集合汇总 `SUM(count) GROUP BY order_item_id`（`ErpPurchaseReturnItemMapper.java:48-51`） |
| 普通索引（建议） | warehouse_id | 分页按仓库过滤（`ErpPurchaseReturnMapper.java:50`） |
| 普通索引（建议） | product_id | 分页按产品过滤（`ErpPurchaseReturnMapper.java:51`）；产品删除前引用计数（`ErpProductServiceImpl.java:104-111`） |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| 无独立权限串 | 子表无独立 Controller；查询/保存随主单 `/erp/purchase-return/get`、`/page`、`/create`、`/update` 的 `@PreAuthorize` 覆盖 | `ErpPurchaseReturnController.java:99,119,65,72` | 随 715/716/717 |

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| — | — | — | 无字典字段 |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 退货明细子表（`F/views/erp/purchase/return/modules/item-form.vue`） | 子组件，无独立菜单 | 产品下拉 GET `/erp/product/simple-list`（`item-form.vue:15,232`）；仓库下拉 GET `/erp/warehouse/simple-list`（`item-form.vue:17,233`）；库存 GET `/erp/stock/get`（参数 productId、warehouseId；:16,99,169）；随父页面 create/update/get | 无独立权限；随父页面 `erp:purchase-return:update` 等 |

#### TODO

- 金额/数量列（product_price、count、total_price、tax_percent、tax_price）源码未声明精度，`numeric(24,6)` 为暂定值，需确认。
- `count` 仅 `@NotNull`、无 `@DecimalMin`（`ErpPurchaseReturnSaveReqVO.java:70-71`），是否允许 0/负数、是否加 DB CHECK 待确认。
- `ErpPurchaseReturnSaveReqVO.items` 缺少 `@Valid`（`ErpPurchaseReturnSaveReqVO.java:42`），嵌套 Item 的 `@NotNull` 不会级联校验；是否补 `@Valid` 待确认。

---

### 域级备注

- **菜单树**：父菜单 id 636「采购管理」（path `purchase`，component 空，`SQL:3593`）；子页面 637 供应商、700 采购订单、707 采购入库、714 采购退货。四页面的 `component` 均不带 `.vue` 后缀，运行时由 `normalizeViewPath` 自动补全（`frontend/packages/utils/src/helpers/generate-routes-backend.ts:81-89`），可被 `import.meta.glob("../views/**/*.vue")` 命中（`F/router/access.ts:17`）。
- **无 DDL**：公开 SQL 只有菜单/字典数据，无 `erp_*` 建表语句；金额精度、varchar 长度、物理索引均需人工确认后再落 DDL。
- **单号规则**：订单 `CGDD`、入库 `CGRK`、退货 `CGTH`，格式 `PREFIX + yyyyMMdd + 6位自增`，Redis key 1 天过期（`ErpNoRedisDAO.java:57,61,65,86-94`）；三张主表均应保证 `no` 唯一。
- **状态机**：三张单据均仅 10 未审核 / 20 已审核（`ErpAuditStatus.java:20-21`）；审核后禁止修改/删除，反审核受下游单据与付款/退款金额限制（见各 Service）。

## §2.3 销售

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

### 表 erp_customer（客户）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpCustomerDO`（extends BaseDO；`@TableName("erp_customer")`、`@KeySequence("erp_customer_seq")`，`DO/ErpCustomerDO.java:16-17,24`）
- **来源**：`DO/ErpCustomerDO.java:16,24`；`MAP/ErpCustomerMapper.java:20`；`CTRL/ErpCustomerController.java:34`；`V/customer/data.ts:10,148,181`（页面 `V/customer/index.vue`；API `A/customer/index.ts:27-66`）
- **业务说明**：销售客户档案，供销售订单/出库/退货选择客户，并保存开票与银行信息。

#### 字段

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

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 普通索引 | mobile | 分页查询等值条件 `eqIfPresent(mobile)`：`MAP/ErpCustomerMapper.java:23` |
| 普通索引 | telephone | 分页查询等值条件 `eqIfPresent(telephone)`：`MAP/ErpCustomerMapper.java:24` |
| 普通索引 | status | 启用客户精简列表 `selectList(status)`：`MAP/ErpCustomerMapper.java:28-30`；服务 `SVC/ErpCustomerServiceImpl.java:93-95` |
| 普通索引（不建议） | name | 分页 `likeIfPresent(name)`（`MAP/ErpCustomerMapper.java:22`）默认生成两侧通配 LIKE，BTREE 前缀索引无法命中；若确需按名称搜索，应改为前缀匹配或另行评估（见 TODO） |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:customer:query | 客户分页、详情 | `CTRL/ErpCustomerController.java:68,76` | 653 |
| erp:customer:create | 创建客户 | `CTRL/ErpCustomerController.java:43` | 654 |
| erp:customer:update | 更新客户 | `CTRL/ErpCustomerController.java:50` | 655 |
| erp:customer:delete | 删除客户 | `CTRL/ErpCustomerController.java:59` | 656 |
| erp:customer:export | 导出客户 Excel | `CTRL/ErpCustomerController.java:91` | 657 |
| —（无权限串） | `GET /erp/customer/simple-list` 客户下拉，方法上无 `@PreAuthorize` | `CTRL/ErpCustomerController.java:82-84` | — |

> 菜单/按钮来源：`S:3880`（客户菜单 652，component `erp/sale/customer/index`）、`S:3881-3885`（按钮 653-657）；父菜单 651「销售管理」在 `S:3879`。

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| common_status | 0 | 开启 | `DO/ErpCustomerDO.java:62`；`VO/customer/ErpCustomerRespVO.java:51-52`；`V/customer/data.ts:74,212-215`；`S:561`（已存在，dict_type 见 `S:2625`） |
| common_status | 1 | 关闭 | 同上；`S:562`（已存在） |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 客户管理（`V/customer/index.vue`；表单 `V/customer/modules/form.vue`） | `erp/sale/customer/index` | `GET /erp/customer/page`（列表）；`GET /erp/customer/simple-list`（供订单/出库/退货下拉）；`GET /erp/customer/get`；`POST /erp/customer/create`；`PUT /erp/customer/update`；`DELETE /erp/customer/delete`；`GET /erp/customer/export-excel`（`A/customer/index.ts:27-66`） | 按钮：`erp:customer:create`、`erp:customer:export`、`erp:customer:update`、`erp:customer:delete`（`V/customer/index.vue:110-138`）；页面未放 query 按钮，但查询/详情接口后端要求 `erp:customer:query` |

#### TODO

- 官方 DDL 缺失：`允许空`、`默认`、所有 `varchar(n)` 长度（name/contact/mobile/telephone/email/fax/tax_no/bank_*）均需按官方 ERP DDL 确认。
- 客户名称/手机号/电话是否应唯一：`createCustomer` 直接 insert，无任何查重（`SVC/ErpCustomerServiceImpl.java:34-40`），源码不能证明业务唯一性。
- `tax_percent` 精度：DO 仅 `BigDecimal` 未声明 scale（`DO/ErpCustomerDO.java:76`），前端输入 `precision=2`（`V/customer/data.ts:101-109`），DB 是否应为 `numeric(?,2)` 待确认。

---

### 表 erp_sale_order（销售订单）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleOrderDO`（extends BaseDO；`@TableName(value = "erp_sale_order")`、`@KeySequence("erp_sale_order_seq")`，`DO/ErpSaleOrderDO.java:18-19,26`）
- **来源**：`DO/ErpSaleOrderDO.java:18,26`；`MAP/ErpSaleOrderMapper.java:24`；`CTRL/ErpSaleOrderController.java:46`；`V/order/data.ts:19,183,269,379`（页面 `V/order/index.vue`；API `A/order/index.ts:52-93`）
- **业务说明**：销售订单主表，记录客户、销售员、结算账户、下单时间、金额汇总、累计出库/退货数量与审核状态。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 | 否（主键） | 序列 `erp_sale_order_seq` | 编号 | 无 | `DO/ErpSaleOrderDO.java:32` |
| 2 | no | no | String | varchar(64)（TODO 长度） | 未知 | 未知 | 销售订单号，`XSDD` + yyyyMMdd + 6 位 | 生成算法 `_ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/dal/redis/no/ErpNoRedisDAO.java:44,86-94` | `DO/ErpSaleOrderDO.java:36` |
| 3 | status | status | Integer | int2 | 未知 | 未知 | 销售状态 | `ErpAuditStatus`（10 未审核 / 20 已审核，`ENUM/ErpAuditStatus.java:20-21`） | `DO/ErpSaleOrderDO.java:42` |
| 4 | customer_id | customerId | Long | int8 | 未知 | 未知 | 客户编号 | → `erp_customer.id`（`DO/ErpSaleOrderDO.java:46`） | `DO/ErpSaleOrderDO.java:48` |
| 5 | account_id | accountId | Long | int8 NULL | 是（仅在非空时校验） | NULL | 结算账户编号 | → `erp_account.id`（跨域；`DO/ErpSaleOrderDO.java:52`） | `DO/ErpSaleOrderDO.java:54` |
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

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 唯一索引 | no | 单号生成后 `selectByNo` 查重，重复抛 `SALE_ORDER_NO_EXISTS`：`MAP/ErpSaleOrderMapper.java:72-74`、`SVC/ErpSaleOrderServiceImpl.java:81-83` |
| 普通索引 | customer_id | 分页等值条件 `eqIfPresent(customerId)`：`MAP/ErpSaleOrderMapper.java:27` |
| 普通索引 | order_time | 分页范围条件 `betweenIfPresent(orderTime)`：`MAP/ErpSaleOrderMapper.java:28` |
| 普通索引 | status | 分页等值条件 + 可出库/可退货固定 `status = 20`：`MAP/ErpSaleOrderMapper.java:29,51,56` |
| 普通索引 | creator | 分页等值条件 `eqIfPresent(creator)`：`MAP/ErpSaleOrderMapper.java:31` |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:sale-order:query | 销售订单分页、详情 | `CTRL/ErpSaleOrderController.java:98,118` | 673 |
| erp:sale-order:create | 创建销售订单 | `CTRL/ErpSaleOrderController.java:64` | 674 |
| erp:sale-order:update | 更新销售订单 | `CTRL/ErpSaleOrderController.java:71` | 675 |
| erp:sale-order:delete | 删除销售订单（`ids` 批量） | `CTRL/ErpSaleOrderController.java:89` | 676 |
| erp:sale-order:export | 导出销售订单 Excel | `CTRL/ErpSaleOrderController.java:126` | 677 |
| erp:sale-order:update-status | 审核/反审核 | `CTRL/ErpSaleOrderController.java:79` | 678 |

> 菜单/按钮来源：`S:3900`（销售订单菜单 672，component `erp/sale/order/index`）、`S:3901-3906`（按钮 673-678）。

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| erp_audit_status | 10 | 未审核 | `ENUM/ErpAuditStatus.java:20`；`V/order/data.ts:333,454-457`；`S:868`（已存在，dict_type 见 `S:2698`） |
| erp_audit_status | 20 | 已审核 | `ENUM/ErpAuditStatus.java:21`；`V/order/data.ts:333,454-457`；`S:869`（已存在） |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 销售订单（`V/order/index.vue`；表单 `V/order/modules/form.vue`；明细 `V/order/modules/item-form.vue`） | `erp/sale/order/index` | `GET /erp/sale-order/page`；`GET /erp/sale-order/get`；`POST /erp/sale-order/create`；`PUT /erp/sale-order/update`；`PUT /erp/sale-order/update-status`；`DELETE /erp/sale-order/delete`；`GET /erp/sale-order/export-excel`（`A/order/index.ts:52-93`）；表单下拉：`GET /erp/customer/simple-list`、`GET /system/user/simple-list`、`GET /erp/account/simple-list`、`GET /erp/product/simple-list`、`GET /erp/stock/get-count` | 按钮：`erp:sale-order:create`、`export`、`delete`、`query`、`update`、`update-status`（`V/order/index.vue:153-215`）；编辑按钮仅 `status !== 20` 时显示 |

#### TODO

- 官方 DDL 缺失：`允许空`、`默认`、所有 `varchar(n)` 长度未知。
- 金额/数量精度未知：服务端 `MoneyUtils.priceMultiply`/`priceMultiplyPercent` 统一 `setScale(2, HALF_UP)`（`_ref/ruoyi-vue-pro/yudao-framework/yudao-common/src/main/java/cn/iocoder/yudao/framework/common/util/number/MoneyUtils.java:107-108,141-146,157-162`），前端数量 3 位、金额 2 位（`frontend/packages/@core/base/shared/src/utils/formatNumber.ts:103-104`），但 DB 精度需官方 DDL 确认；暂按 `numeric(24,6)`。
- `out_count` / `return_count` 新建时未赋值（`SVC/ErpSaleOrderServiceImpl.java:86-92` 仅写金额与状态），DB 是否有 `DEFAULT 0` 未知；反审核处 `compareTo` 无 null 兜底（`SVC/ErpSaleOrderServiceImpl.java:149,153`）。
- `no` 是否已有数据库唯一索引：源码只有应用层 `selectByNo` 查重（`SVC/ErpSaleOrderServiceImpl.java:81-83`），需与官方 DDL 核对。
- `productId` 过滤依赖明细表 `LEFT JOIN + GROUP BY`（`MAP/ErpSaleOrderMapper.java:59-63`），该查询索引方案需与 `erp_sale_order_items` 联合确认。

---

### 表 erp_sale_order_items（销售订单项）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleOrderItemDO`（extends BaseDO；`@TableName("erp_sale_order_items")`、`@KeySequence("erp_sale_order_items_seq")`，`DO/ErpSaleOrderItemDO.java:17-18,25`）
- **来源**：`DO/ErpSaleOrderItemDO.java:17,25`；`MAP/ErpSaleOrderItemMapper.java:18`；`CTRL/ErpSaleOrderController.java:95-162`（明细随订单接口返回）；`V/order/data.ts:183-266`（`V/order/modules/item-form.vue`）
- **业务说明**：销售订单产品明细，记录产品、单位、单价、数量、税率与金额，并累计该订单项的出库/退货数量。

#### 字段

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

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 普通索引 | order_id | 按订单查明细、按订单删除：`MAP/ErpSaleOrderItemMapper.java:18-20,22-24,26-28` |
| 普通索引 | product_id | 订单分页按产品过滤时 JOIN 明细：`MAP/ErpSaleOrderMapper.java:60-61` |
| 普通索引（可选复合） | (order_id, product_id) | 同时覆盖 `order_id = ?` 与 `product_id = ?` 的 JOIN 过滤：`MAP/ErpSaleOrderMapper.java:60-61`；是否可升级为唯一键见 TODO |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| —（无独立权限，随主单） | 明细无独立 Controller/接口，随 `erp:sale-order:*` 主单接口读写 | `CTRL/ErpSaleOrderController.java:62-126` | — |

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| — | — | — | 表内无字典字段（仅随主单 `status` 展示） |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 销售订单明细子表（`V/order/modules/item-form.vue`，内嵌于订单弹窗） | 无独立菜单（父页面 `erp/sale/order/index`） | 明细随 `GET /erp/sale-order/get`、`GET /erp/sale-order/page` 返回；产品下拉 `GET /erp/product/simple-list`；库存 `GET /erp/stock/get-count`（`V/order/modules/item-form.vue:16-17,162,219`） | 随父页面 `erp:sale-order:create` / `update` / `query` |

#### TODO

- 官方 DDL 缺失：`允许空`、`默认`、`varchar(n)` 长度未知；金额/数量精度未知，暂按 `numeric(24,6)`。
- `(order_id, product_id)` 是否应唯一（同一订单同一产品是否允许多行）：源码无校验，明细按 id diff 更新（`SVC/ErpSaleOrderServiceImpl.java:183-200`），需业务确认。
- `out_count` / `return_count` 在创建订单明细时未赋值（`SVC/ErpSaleOrderServiceImpl.java:165-181`），DB 默认值未知。

---

### 表 erp_sale_out（销售出库）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleOutDO`（extends BaseDO；`@TableName(value = "erp_sale_out")`、`@KeySequence("erp_sale_out_seq")`，`DO/ErpSaleOutDO.java:18-19,26`）
- **来源**：`DO/ErpSaleOutDO.java:18,26`；`MAP/ErpSaleOutMapper.java:25`；`CTRL/ErpSaleOutController.java:47`；`V/out/data.ts:20,229,338,462,542`（页面 `V/out/index.vue`；API `A/out/index.ts:52-97`）
- **业务说明**：销售出库单主表，按已审核销售订单生成，记录客户、结算账户、出库时间、金额汇总、已收款金额与审核状态。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 | 否（主键） | 序列 `erp_sale_out_seq` | 编号 | 无 | `DO/ErpSaleOutDO.java:32` |
| 2 | no | no | String | varchar(64)（TODO 长度） | 未知 | 未知 | 销售出库单号，`XSCK` + yyyyMMdd + 6 位 | 生成算法 `_ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/dal/redis/no/ErpNoRedisDAO.java:48,86-94` | `DO/ErpSaleOutDO.java:36` |
| 3 | status | status | Integer | int2 | 未知 | 未知 | 出库状态 | `ErpAuditStatus`（10 未审核 / 20 已审核，`ENUM/ErpAuditStatus.java:20-21`） | `DO/ErpSaleOutDO.java:42` |
| 4 | customer_id | customerId | Long | int8 | 未知 | 未知 | 客户编号 | → `erp_customer.id`（`DO/ErpSaleOutDO.java:46`） | `DO/ErpSaleOutDO.java:48` |
| 5 | account_id | accountId | Long | int8 NOT NULL | 否（Service 无条件校验，等价必填） | 无 | 结算账户编号 | → `erp_account.id`（跨域；`DO/ErpSaleOutDO.java:52`） | `DO/ErpSaleOutDO.java:54` |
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

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 唯一索引 | no | 单号生成后 `selectByNo` 查重，重复抛 `SALE_OUT_NO_EXISTS`：`MAP/ErpSaleOutMapper.java:62-64`、`SVC/ErpSaleOutServiceImpl.java:86-89` |
| 普通索引 | customer_id | 分页等值条件 `eqIfPresent(customerId)`：`MAP/ErpSaleOutMapper.java:28` |
| 普通索引 | out_time | 分页范围条件 `betweenIfPresent(outTime)`：`MAP/ErpSaleOutMapper.java:29` |
| 普通索引 | status | 分页等值条件 + 可收款固定 `status = 20`：`MAP/ErpSaleOutMapper.java:30,45` |
| 普通索引 | creator | 分页等值条件 `eqIfPresent(creator)`：`MAP/ErpSaleOutMapper.java:32` |
| 普通索引 | account_id | 分页等值条件 `eqIfPresent(accountId)`：`MAP/ErpSaleOutMapper.java:33` |
| 普通索引 | order_id | 按订单重算出库数量 `selectList(orderId)`：`MAP/ErpSaleOutMapper.java:66-68`；服务 `SVC/ErpSaleOutServiceImpl.java:136-138,262-270` |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:sale-out:query | 销售出库分页、详情 | `CTRL/ErpSaleOutController.java:99,119` | 687 |
| erp:sale-out:create | 创建销售出库 | `CTRL/ErpSaleOutController.java:65` | 688 |
| erp:sale-out:update | 更新销售出库 | `CTRL/ErpSaleOutController.java:72` | 689 |
| erp:sale-out:delete | 删除销售出库（`ids` 批量） | `CTRL/ErpSaleOutController.java:90` | 690 |
| erp:sale-out:export | 导出销售出库 Excel | `CTRL/ErpSaleOutController.java:127` | 691 |
| erp:sale-out:update-status | 审核/反审核（同时触发库存扣减/回补） | `CTRL/ErpSaleOutController.java:80` | 692 |

> 菜单/按钮来源：`S:3914`（销售出库菜单 686，component `erp/sale/out/index`）、`S:3915-3920`（按钮 687-692）。

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| erp_audit_status | 10 | 未审核 | `ENUM/ErpAuditStatus.java:20`；`V/out/data.ts:444,527-530`；`S:868`（已存在） |
| erp_audit_status | 20 | 已审核 | `ENUM/ErpAuditStatus.java:21`；`V/out/data.ts:444,527-530`；`S:869`（已存在） |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 销售出库（`V/out/index.vue`；表单 `V/out/modules/form.vue`；明细 `V/out/modules/item-form.vue`；订单选择 `V/out/modules/sale-order-select.vue`） | `erp/sale/out/index` | `GET /erp/sale-out/page`；`GET /erp/sale-out/get`；`POST /erp/sale-out/create`；`PUT /erp/sale-out/update`；`PUT /erp/sale-out/update-status`；`DELETE /erp/sale-out/delete`；`GET /erp/sale-out/export-excel`（`A/out/index.ts:52-97`）；订单选择 `GET /erp/sale-order/page`（带 `outEnable=true`，`V/out/modules/sale-order-select.vue:46-50`）；下拉：`/erp/product/simple-list`、`/erp/warehouse/simple-list`、`/erp/customer/simple-list`、`/erp/account/simple-list`、`/system/user/simple-list`；库存 `GET /erp/stock/get`（productId+warehouseId） | 按钮：`erp:sale-out:create`、`export`、`delete`、`query`、`update`、`update-status`（`V/out/index.vue:150-212`）；跨模块取数另需 `erp:sale-order:query`（订单选择 `GET /erp/sale-order/page`，`CTRL/ErpSaleOrderController.java:116-118`）、`erp:stock:query`（库存 `GET /erp/stock/get`，`CTRL/ErpStockController.java:55,62`） |

#### TODO

- 官方 DDL 缺失：`允许空`、`默认`、所有 `varchar(n)` 长度未知。
- 金额/数量精度未知：服务端按 `setScale(2, HALF_UP)` 计算（`_ref/.../MoneyUtils.java:107-108,141-146`），DB 精度待官方 DDL 确认；暂按 `numeric(24,6)`。
- `receipt_price` 创建时未显式赋值（`SVC/ErpSaleOutServiceImpl.java:93-99`），DB 是否有 `DEFAULT 0` 未知；收款回写与反审核处 `compareTo` 无 null 兜底（`SVC/ErpSaleOutServiceImpl.java:175,201`）。
- `receipt_status`（未收款/部分收款/全部收款）只是前端硬编码 0/1/2（`V/out/data.ts:430-436`），无 dict_type；是否应落字典待确认。
- `order_no` 前端用 Input 查询（`V/out/data.ts:419`），后端为两侧通配 LIKE（`MAP/ErpSaleOutMapper.java:34`），普通索引无法命中；是否改为前缀/等值匹配待确认。

---

### 表 erp_sale_out_items（销售出库项）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleOutItemDO`（extends BaseDO；`@TableName("erp_sale_out_items")`、`@KeySequence("erp_sale_out_items_seq")`，`DO/ErpSaleOutItemDO.java:19-20,27`）
- **来源**：`DO/ErpSaleOutItemDO.java:19,27`；`MAP/ErpSaleOutItemMapper.java:25`；`CTRL/ErpSaleOutController.java:96-163`（明细随出库接口返回）；`V/out/data.ts:229-335`（`V/out/modules/item-form.vue`）
- **业务说明**：销售出库产品明细，关联订单项，记录仓库/产品/数量/金额，用于审核时扣减库存并按订单项回写出库数量。

#### 字段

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

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 普通索引 | out_id | 按出库单查/删明细：`MAP/ErpSaleOutItemMapper.java:25-27,29-31,33-35` |
| 普通索引 | order_item_id | 汇总订单项出库数量：`SELECT order_item_id, SUM(count) ... GROUP BY order_item_id`，`MAP/ErpSaleOutItemMapper.java:48-51` |
| 普通索引 | warehouse_id | 出库分页按仓库 JOIN 明细过滤：`MAP/ErpSaleOutMapper.java:49-51` |
| 普通索引 | product_id | 出库分页按产品 JOIN 明细过滤：`MAP/ErpSaleOutMapper.java:49-51` |
| 普通索引（可选复合） | (out_id, order_item_id) | 同时覆盖 `out_id IN (...)` 与 `GROUP BY order_item_id` 的汇总查询：`MAP/ErpSaleOutItemMapper.java:48-51` |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| —（无独立权限，随主单） | 明细无独立 Controller/接口，随 `erp:sale-out:*` 主单接口读写 | `CTRL/ErpSaleOutController.java:63-127` | — |

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| — | — | — | 表内无字典字段 |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 销售出库明细子表（`V/out/modules/item-form.vue`，内嵌于出库弹窗） | 无独立菜单（父页面 `erp/sale/out/index`） | 明细随 `GET /erp/sale-out/get`、`GET /erp/sale-out/page` 返回；产品下拉 `GET /erp/product/simple-list`；仓库下拉 `GET /erp/warehouse/simple-list`；库存 `GET /erp/stock/get`（`V/out/modules/item-form.vue:15-17,97,165,227-228`） | 随父页面 `erp:sale-out:create` / `update` / `query` |

#### TODO

- 官方 DDL 缺失：`允许空`、`默认`、`varchar(n)` 长度未知；金额/数量精度未知，暂按 `numeric(24,6)`。
- `out_id` 的 DO 注释关联写为 `ErpStockOutDO##getId()`（`DO/ErpSaleOutItemDO.java:37`），疑似笔误；Mapper 实际以 `out_id = erp_sale_out.id` 使用（`MAP/ErpSaleOutItemMapper.java:48-51`、`MAP/ErpSaleOutMapper.java:49`），需确认修正注释。

---

### 表 erp_sale_return（销售退货）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleReturnDO`（extends BaseDO；`@TableName(value = "erp_sale_return")`、`@KeySequence("erp_sale_return_seq")`，`DO/ErpSaleReturnDO.java:18-19,26`）
- **来源**：`DO/ErpSaleReturnDO.java:18,26`；`MAP/ErpSaleReturnMapper.java:26`；`CTRL/ErpSaleReturnController.java:47`；`V/return/data.ts:20,222,331,449,529`（页面 `V/return/index.vue`；API `A/return/index.ts:52-99`）
- **业务说明**：销售退货单主表，按已审核销售订单生成，记录客户、结算账户、退货时间、金额汇总、已退款金额与审核状态。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 | 否（主键） | 序列 `erp_sale_return_seq` | 编号 | 无 | `DO/ErpSaleReturnDO.java:32` |
| 2 | no | no | String | varchar(64)（TODO 长度） | 未知 | 未知 | 销售退货单号，`XSTH` + yyyyMMdd + 6 位 | 生成算法 `_ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/dal/redis/no/ErpNoRedisDAO.java:52,86-94` | `DO/ErpSaleReturnDO.java:36` |
| 3 | status | status | Integer | int2 | 未知 | 未知 | 退货状态 | `ErpAuditStatus`（10 未审核 / 20 已审核，`ENUM/ErpAuditStatus.java:20-21`） | `DO/ErpSaleReturnDO.java:42` |
| 4 | customer_id | customerId | Long | int8 | 未知 | 未知 | 客户编号 | → `erp_customer.id`（`DO/ErpSaleReturnDO.java:46`） | `DO/ErpSaleReturnDO.java:48` |
| 5 | account_id | accountId | Long | int8 NOT NULL | 否（Service 无条件校验，等价必填） | 无 | 结算账户编号 | → `erp_account.id`（跨域；`DO/ErpSaleReturnDO.java:52`） | `DO/ErpSaleReturnDO.java:54` |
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

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 唯一索引 | no | 单号生成后 `selectByNo` 查重，重复抛 `SALE_RETURN_NO_EXISTS`：`MAP/ErpSaleReturnMapper.java:63-65`、`SVC/ErpSaleReturnServiceImpl.java:86-89` |
| 普通索引 | customer_id | 分页等值条件 `eqIfPresent(customerId)`：`MAP/ErpSaleReturnMapper.java:29` |
| 普通索引 | return_time | 分页范围条件 `betweenIfPresent(returnTime)`：`MAP/ErpSaleReturnMapper.java:30` |
| 普通索引 | status | 分页等值条件：`MAP/ErpSaleReturnMapper.java:31`（可退款分支的状态条件存在笔误，见 TODO） |
| 普通索引 | creator | 分页等值条件 `eqIfPresent(creator)`：`MAP/ErpSaleReturnMapper.java:33` |
| 普通索引 | account_id | 分页等值条件 `eqIfPresent(accountId)`：`MAP/ErpSaleReturnMapper.java:34` |
| 普通索引 | order_id | 按订单重算退货数量 `selectList(orderId)`：`MAP/ErpSaleReturnMapper.java:67-69`；服务 `SVC/ErpSaleReturnServiceImpl.java:136-138,262-270` |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:sale-return:query | 销售退货分页、详情 | `CTRL/ErpSaleReturnController.java:99,119` | 694 |
| erp:sale-return:create | 创建销售退货 | `CTRL/ErpSaleReturnController.java:65` | 695 |
| erp:sale-return:update | 更新销售退货 | `CTRL/ErpSaleReturnController.java:72` | 696 |
| erp:sale-return:delete | 删除销售退货（`ids` 批量） | `CTRL/ErpSaleReturnController.java:90` | 697 |
| erp:sale-return:export | 导出销售退货 Excel | `CTRL/ErpSaleReturnController.java:127` | 698 |
| erp:sale-return:update-status | 审核/反审核（同时触发退货入库/回滚） | `CTRL/ErpSaleReturnController.java:80` | 699 |

> 菜单/按钮来源：`S:3921`（销售退货菜单 693，component `erp/sale/return/index`）、`S:3922-3927`（按钮 694-699）。

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| erp_audit_status | 10 | 未审核 | `ENUM/ErpAuditStatus.java:20`；`V/return/data.ts:431,514-517`；`S:868`（已存在） |
| erp_audit_status | 20 | 已审核 | `ENUM/ErpAuditStatus.java:21`；`V/return/data.ts:431,514-517`；`S:869`（已存在） |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 销售退货（`V/return/index.vue`；表单 `V/return/modules/form.vue`；明细 `V/return/modules/item-form.vue`；订单选择 `V/return/modules/sale-order-select.vue`） | `erp/sale/return/index` | `GET /erp/sale-return/page`；`GET /erp/sale-return/get`；`POST /erp/sale-return/create`；`PUT /erp/sale-return/update`；`PUT /erp/sale-return/update-status`；`DELETE /erp/sale-return/delete`；`GET /erp/sale-return/export-excel`（`A/return/index.ts:52-99`）；订单选择 `GET /erp/sale-order/page`（带 `returnEnable=true`，`V/return/modules/sale-order-select.vue:46-50`）；下拉：`/erp/product/simple-list`、`/erp/warehouse/simple-list`、`/erp/customer/simple-list`、`/erp/account/simple-list`、`/system/user/simple-list`；库存 `GET /erp/stock/get` | 按钮：`erp:sale-return:create`、`export`、`delete`、`query`、`update`、`update-status`（`V/return/index.vue:153-215`）；跨模块取数另需 `erp:sale-order:query`（订单选择 `GET /erp/sale-order/page`，`CTRL/ErpSaleOrderController.java:116-118`）、`erp:stock:query`（库存 `GET /erp/stock/get`，`CTRL/ErpStockController.java:55,62`） |

#### TODO

- 官方 DDL 缺失：`允许空`、`默认`、所有 `varchar(n)` 长度未知。
- 金额/数量精度未知：服务端按 `setScale(2, HALF_UP)` 计算（`_ref/.../MoneyUtils.java:107-108,141-146`），DB 精度待官方 DDL 确认；暂按 `numeric(24,6)`。
- `refund_price` 创建时未显式赋值（`SVC/ErpSaleReturnServiceImpl.java:93-99`），DB 是否有 `DEFAULT 0` 未知；退款回写与反审核处 `compareTo` 无 null 兜底（`SVC/ErpSaleReturnServiceImpl.java:175,201`）。
- `refund_status`（未退款/部分退款/全部退款）只是前端硬编码 0/1/2（`V/return/data.ts:417-423`），无 dict_type；是否应落字典待确认。
- `refund_enable=true` 分支误用 `ErpSaleOutDO::getStatus`（`MAP/ErpSaleReturnMapper.java:45-48`），当前 wrapper 为 `MPJLambdaWrapperX<ErpSaleReturnDO>`，疑似复制笔误，需确认是否应改为 `ErpSaleReturnDO::getStatus`。

---

### 表 erp_sale_return_items（销售退货项）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleReturnItemDO`（extends BaseDO；`@TableName("erp_sale_return_items")`、`@KeySequence("erp_sale_return_items_seq")`，`DO/ErpSaleReturnItemDO.java:18-19,26`）
- **来源**：`DO/ErpSaleReturnItemDO.java:18,26`；`MAP/ErpSaleReturnItemMapper.java:25`；`CTRL/ErpSaleReturnController.java:96-163`（明细随退货接口返回）；`V/return/data.ts:222-329`（`V/return/modules/item-form.vue`）
- **业务说明**：销售退货产品明细，关联订单项，记录仓库/产品/数量/金额，用于审核时退货入库并按订单项回写退货数量。

#### 字段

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

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 普通索引 | return_id | 按退货单查/删明细：`MAP/ErpSaleReturnItemMapper.java:25-27,29-31,33-35` |
| 普通索引 | order_item_id | 汇总订单项退货数量：`SELECT order_item_id, SUM(count) ... GROUP BY order_item_id`，`MAP/ErpSaleReturnItemMapper.java:48-51` |
| 普通索引 | warehouse_id | 退货分页按仓库 JOIN 明细过滤：`MAP/ErpSaleReturnMapper.java:50-52` |
| 普通索引 | product_id | 退货分页按产品 JOIN 明细过滤：`MAP/ErpSaleReturnMapper.java:50-52` |
| 普通索引（可选复合） | (return_id, order_item_id) | 同时覆盖 `return_id IN (...)` 与 `GROUP BY order_item_id` 的汇总查询：`MAP/ErpSaleReturnItemMapper.java:48-51` |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| —（无独立权限，随主单） | 明细无独立 Controller/接口，随 `erp:sale-return:*` 主单接口读写 | `CTRL/ErpSaleReturnController.java:63-127` | — |

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| — | — | — | 表内无字典字段 |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 销售退货明细子表（`V/return/modules/item-form.vue`，内嵌于退货弹窗） | 无独立菜单（父页面 `erp/sale/return/index`） | 明细随 `GET /erp/sale-return/get`、`GET /erp/sale-return/page` 返回；产品下拉 `GET /erp/product/simple-list`；仓库下拉 `GET /erp/warehouse/simple-list`；库存 `GET /erp/stock/get`（`V/return/modules/item-form.vue:15-17,97,165,227-228`） | 随父页面 `erp:sale-return:create` / `update` / `query` |

#### TODO

- 官方 DDL 缺失：`允许空`、`默认`、`varchar(n)` 长度未知；金额/数量精度未知，暂按 `numeric(24,6)`。
- `return_id` 的 DO 注释写为 `ErpSaleReturnDO##getId()`（`DO/ErpSaleReturnItemDO.java:36`，双 `#`），疑似笔误；业务关联应为 `erp_sale_return.id`（Mapper 按 `return_id = erp_sale_return.id` JOIN：`MAP/ErpSaleReturnMapper.java:50`），需确认修正注释。

---

## §2.4 库存

公共字段见 schema map §0（create_time / update_time / creator / updater / deleted；`BaseDO.java:29-54`，其中 `deleted` 带 `@TableLogic`）。

> 路径缩写：`P = _ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp`；`F = frontend/apps/web-antd/src`；`SQL = backend/sql/postgresql/ruoyi-vue-pro.sql`。
>
> 文件缩写：`Erp*DO.java` 位于 `P/dal/dataobject/stock/`；`Erp*Mapper.java` 位于 `P/dal/mysql/stock/`；`Erp*ServiceImpl.java` 位于 `P/service/stock/`；`Erp*Controller.java` 位于 `P/controller/admin/stock/`；`SaveReqVO/PageReqVO/RespVO` 位于 `P/controller/admin/stock/vo/**`；前端页面位于 `F/views/erp/stock/**`，API 位于 `F/api/erp/stock/**`。
>
> 核对说明：
> - 11 张表的 `@TableName` 与任务要求完全一致（`erp_warehouse` / `erp_stock` / `erp_stock_record` / `erp_stock_in` / `erp_stock_in_item` / `erp_stock_out` / `erp_stock_out_item` / `erp_stock_move` / `erp_stock_move_item` / `erp_stock_check` / `erp_stock_check_item`），无表名偏差。
> - 公开 SQL 中 `CREATE TABLE erp*` 计数为 0，**没有任何 ERP 建表 DDL**。因此“允许空 / 默认值 / varchar 长度 / numeric 精度 / 既有索引”均无法从 DDL 核对；下表按 DO 类型、SaveReqVO 校验与 Service 写入逻辑给出建议，长度与 `numeric` 精度一律标 TODO，最终以实际上线 DDL 为准。
> - 所有 DO 均 `extends BaseDO`，无 `tenant_id`，关联均为逻辑关联，源码未见外键。
> - 侦察清单部分行号有 1-4 行偏差，本片段已按实际文件重新核对（例如 `ErpStockCheckController` 的 `@PreAuthorize` 实际在 56/63/71/81/90/107/115 行）。
> - 仓库中无 ERP 建表 DDL，无法确认数据库唯一键；从代码看所有单据的 `no` 唯一性仅由“生成后 `selectByNo` 查一次”保证（入库 `ErpStockInServiceImpl.java:70-73`；出库 `:71-74`；调拨 `:67-70`；盘点 `:66-69`），建议加 `UNIQUE(no)`，但需人工确认。
> - 状态字典 `erp_audit_status` 只落 10 未审核 / 20 已审核（`P/enums/ErpAuditStatus.java:21-22`；`SQL:1068-1069`），无草稿/审核不通过。
> - 页面菜单父节点为库存管理 id=617（`SQL:3574`），7 个页面菜单 permission 均为空；页面数据访问由后端 `*:query` 权限控制。

### 表 erp_warehouse（仓库信息）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpWarehouseDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/stock/ErpWarehouseDO.java:16-69`；Mapper `P/dal/mysql/stock/ErpWarehouseMapper.java:20-33`；Controller `P/controller/admin/stock/ErpWarehouseController.java:35-114`；前端 `F/views/erp/stock/warehouse/data.ts:11-208`、`F/views/erp/stock/warehouse/index.vue:12-168`、`F/api/erp/stock/warehouse/index.ts:22-71`
- **业务说明**：维护仓库主数据（名称、地址、负责人、仓储费、搬运费、启停与默认仓库），供库存与各类单据引用。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 NOT NULL | 否 | 序列 `erp_warehouse_seq` | 仓库编号，主键；序列 `erp_warehouse_seq` | — | `ErpWarehouseDO.java:30` |
| 2 | name | name | String | varchar(100)（TODO 长度） | 否（`@NotEmpty`） | 无 | 仓库名称 | — | `ErpWarehouseDO.java:34`；`ErpWarehouseSaveReqVO.java:20-21` |
| 3 | address | address | String | varchar(255)（TODO 长度） | 是（无校验） | NULL | 仓库地址 | — | `ErpWarehouseDO.java:38`；`ErpWarehouseSaveReqVO.java:23-24` |
| 4 | sort | sort | Long | int8 NOT NULL | 否（`@NotNull`） | 无 | 排序 | — | `ErpWarehouseDO.java:42`；`ErpWarehouseSaveReqVO.java:26-28` |
| 5 | remark | remark | String | varchar(500)（TODO 长度） | 是（无校验） | NULL | 备注 | — | `ErpWarehouseDO.java:46`；`ErpWarehouseSaveReqVO.java:30-31` |
| 6 | principal | principal | String | varchar(64)（TODO 长度） | 是（无校验） | NULL | 负责人 | — | `ErpWarehouseDO.java:50`；`ErpWarehouseSaveReqVO.java:33-34` |
| 7 | warehouse_price | warehousePrice | BigDecimal | numeric(24,6)（TODO 精度） | 是（无校验） | NULL | 仓储费，单位：元；前端 precision=2 | — | `ErpWarehouseDO.java:54`；`ErpWarehouseSaveReqVO.java:36-37`；`warehouse/data.ts:51-59` |
| 8 | truckage_price | truckagePrice | BigDecimal | numeric(24,6)（TODO 精度） | 是（无校验） | NULL | 搬运费，单位：元；前端 precision=2 | — | `ErpWarehouseDO.java:58`；`ErpWarehouseSaveReqVO.java:39-40`；`warehouse/data.ts:62-69` |
| 9 | status | status | Integer | int2 NOT NULL | 否（`@NotNull`） | 无（前端默认 ENABLE=0，DDL 未确认） | 开启状态 | `CommonStatusEnum`：0 开启 / 1 关闭（`CommonStatusEnum.java:19-20`）；字典 `common_status` | `ErpWarehouseDO.java:64`；`ErpWarehouseSaveReqVO.java:42-45` |
| 10 | default_status | defaultStatus | Boolean | bool NOT NULL | 否（建议） | false（建议；Java `Boolean` 对应 PG `bool`，不要写 `0`/`int2`） | 是否默认仓库；SaveReqVO 无此字段，只能通过 `update-default-status` 修改 | — | `ErpWarehouseDO.java:68`；`ErpWarehouseServiceImpl.java:56-70` |

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpWarehouseDO.java:29`）；update/delete 按 id 校验存在（`ErpWarehouseServiceImpl.java:47-53,73-78,80-84`）；get 直接 `selectById`，不校验（`:87-89`） |
| 普通索引（建议） | status | 分页状态过滤 `eqIfPresent(status)`（`ErpWarehouseMapper.java:23`）；精简列表 `selectListByStatus`（`ErpWarehouseMapper.java:31-33`、`ErpWarehouseController.java:95-101`） |
| 普通索引（建议） | default_status | `selectByDefaultStatus` 以 `default_status=true` 查询（`ErpWarehouseMapper.java:27-29`） |
| 普通索引（可选） | name | 分页名称 LIKE（`ErpWarehouseMapper.java:22`）；LIKE 前置通配时索引收益有限，按实际 SQL 决定 |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:warehouse:create | 创建仓库 | `ErpWarehouseController.java:44` | 620（type=3，parent_id=618，`SQL:3577`） |
| erp:warehouse:update | 更新仓库 | `ErpWarehouseController.java:51` | 621（type=3，parent_id=618，`SQL:3578`） |
| erp:warehouse:delete | 删除仓库 | `ErpWarehouseController.java:72` | 622（type=3，parent_id=618，`SQL:3579`） |
| erp:warehouse:query | 获得仓库 / 仓库分页 | `ErpWarehouseController.java:81,89` | 619（type=3，parent_id=618，`SQL:3576`） |
| erp:warehouse:export | 导出仓库 Excel | `ErpWarehouseController.java:105` | 623（type=3，parent_id=618，`SQL:3580`） |

`PUT /erp/warehouse/update-default-status` 无 `@PreAuthorize`（`ErpWarehouseController.java:57-67`）；`GET /erp/warehouse/simple-list` 无 `@PreAuthorize`（`:95-101`），仅返回 `id/name/defaultStatus` 且只含启用仓库。

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| common_status | 0 | 开启（已存在） | `CommonStatusEnum.java:19`；`warehouse/data.ts:43,120`；`SQL:761` |
| common_status | 1 | 关闭（已存在） | `CommonStatusEnum.java:20`；`warehouse/data.ts:43,120`；`SQL:762` |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 仓库列表 + 新增/编辑弹窗（`F/views/erp/stock/warehouse/index.vue`、`warehouse/modules/form.vue`） | `erp/stock/warehouse/index`（菜单 id 618，`SQL:3575`；对应 `views/erp/stock/warehouse/index.vue`，可被 `import.meta.glob("../views/**/*.vue")` 命中） | GET `/erp/warehouse/page`（`F/api/erp/stock/warehouse/index.ts:23-27`）；GET `/erp/warehouse/get`（`:38`）；POST `/erp/warehouse/create`（`:45`）；PUT `/erp/warehouse/update`（`:50`）；PUT `/erp/warehouse/update-default-status`（`:58`）；DELETE `/erp/warehouse/delete?id=`（`:65`）；download `/erp/warehouse/export-excel`（`:70`）；GET `/erp/warehouse/simple-list`（`:31-34`） | 菜单 permission 空；按钮 `erp:warehouse:create`（`index.vue:134`）、`erp:warehouse:export`（`:141`）、`erp:warehouse:update`（`:155`）、`erp:warehouse:delete`（`:163`）；page/get 接口另需 `erp:warehouse:query`（Controller:81,89） |

#### TODO

- `name` 无唯一性校验（`ErpWarehouseServiceImpl.java:41-55` 直接 `BeanUtils.toBean` 后 insert/update），是否需要仓库名唯一待确认。
- `default_status` 无唯一约束且 `selectByDefaultStatus` 使用 `selectOne`（`ErpWarehouseMapper.java:27-29`），若存在多条默认仓库会抛异常；是否加部分唯一索引或仅靠服务保证待确认。
- 删除仓库仅校验存在（`ErpWarehouseServiceImpl.java:73-78`），不检查 `erp_stock` 及各类单据引用；是否允许删除被引用仓库待确认。

### 表 erp_stock（产品库存）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/stock/ErpStockDO.java:17-48`；Mapper `P/dal/mysql/stock/ErpStockMapper.java:26-62`；Controller `P/controller/admin/stock/ErpStockController.java:44-110`；前端 `F/views/erp/stock/stock/data.ts:8-69`、`stock/index.vue:9-71`、`F/api/erp/stock/stock/index.ts:22-54`
- **业务说明**：记录每个「产品 + 仓库」的当前库存数量，是入库/出库/调拨/盘点审核后的库存落点。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 NOT NULL | 否 | 序列 `erp_stock_seq` | 编号，主键；`@KeySequence("erp_stock_seq")` | — | `ErpStockDO.java:31` |
| 2 | product_id | productId | Long | int8 NOT NULL | 否（建议；库存维度必填） | 无 | 产品编号 | 逻辑关联 `ErpProductDO#getId()`（`ErpStockDO.java:35`） | `ErpStockDO.java:37`；`ErpStockServiceImpl.java:66-70` |
| 3 | warehouse_id | warehouseId | Long | int8 NOT NULL | 否（建议） | 无 | 仓库编号 | 逻辑关联 `ErpWarehouseDO#getId()`（`ErpStockDO.java:41`） | `ErpStockDO.java:43`；`ErpStockServiceImpl.java:66-70` |
| 4 | count | count | BigDecimal | numeric(24,6)（TODO 精度） | 否（建议） | 0（服务新建时显式写 0） | 库存数量；可为正负，负库存由应用开关控制（当前硬编码 false） | — | `ErpStockDO.java:47`；`ErpStockServiceImpl.java:68` |

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpStockDO.java:30`）；增量更新按 id（`ErpStockMapper.java:38-50`） |
| 唯一（强烈建议） | product_id, warehouse_id | `selectByProductIdAndWarehouseId` 用 `selectOne` 按二元组取唯一记录（`ErpStockMapper.java:33-36`）；库存不存在时自动插入（`ErpStockServiceImpl.java:66-70`），并发下可能产生重复行。**需人工确认是否加 UNIQUE** |
| 普通索引（建议） | product_id | 分页过滤（`ErpStockMapper.java:28`）；跨仓库存汇总 `selectSumByProductId`（`ErpStockMapper.java:52-62`）；上面的二元唯一索引已可覆盖前缀 |
| 普通索引（建议） | warehouse_id | 分页过滤（`ErpStockMapper.java:29`）；库存详情按 `(productId, warehouseId)` 查询（`ErpStockMapper.java:33-36`） |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:stock:query | 获得产品库存 / 产品库存分页 | `ErpStockController.java:62,79` | 625（type=3，parent_id=624，`SQL:3582`） |
| erp:stock:export | 导出产品库存 Excel | `ErpStockController.java:87` | 626（type=3，parent_id=624，`SQL:3583`） |

`GET /erp/stock/get-count` 无 `@PreAuthorize`（`ErpStockController.java:70-75`），返回产品跨仓库库存合计。

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| — | — | 本表无字典字段 | — |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 产品库存只读列表（`F/views/erp/stock/stock/index.vue`） | `erp/stock/stock/index`（菜单 id 624，`SQL:3581`） | GET `/erp/stock/page`（`F/api/erp/stock/stock/index.ts:22-26`）；GET `/erp/stock/get`（`:29-36`）；GET `/erp/stock/get-count`（`:39-47`）；download `/erp/stock/export-excel`（`:50-54`） | 菜单 permission 空；按钮 `erp:stock:export`（`stock/index.vue:71`）；page/get 接口另需 `erp:stock:query`（Controller:62,79）；`get-count` 无权限 |

#### TODO

- `(product_id, warehouse_id)` 的业务唯一性只靠应用层 `selectOne` + 自动插入维持，无数据库唯一键（`ErpStockMapper.java:33-36`、`ErpStockServiceImpl.java:66-70`）；高并发下可能重复，是否加唯一键待确认。
- 负库存开关硬编码 `NEGATIVE_STOCK_COUNT_ENABLE = false`（`ErpStockServiceImpl.java:32`），是否改为数据库配置待确认。
- `updateStockCountIncrement` 返回 `stock.getCount().add(count)` 基于更新前读到的库存（`ErpStockServiceImpl.java:86`），并发下可能不是数据库最新值，导致 `erp_stock_record.total_count` 非精确快照。

### 表 erp_stock_record（产品库存明细）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockRecordDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/stock/ErpStockRecordDO.java:18-81`；Mapper `P/dal/mysql/stock/ErpStockRecordMapper.java:18-26`；Controller `P/controller/admin/stock/ErpStockRecordController.java:44-103`；前端 `F/views/erp/stock/record/data.ts:12-133`、`record/index.vue:9-71`、`F/api/erp/stock/record/index.ts:21-31`
- **业务说明**：库存流水的只读明细，每次审核/反审核按业务单据写入一条或多条出入库记录，并回填变更后的库存量。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 NOT NULL | 否 | 序列 `erp_stock_record_seq` | 编号，主键；`@KeySequence("erp_stock_record_seq")` | — | `ErpStockRecordDO.java:32` |
| 2 | product_id | productId | Long | int8 NOT NULL | 否（建议） | 无 | 产品编号 | 逻辑关联 `ErpProductDO#getId()`（`ErpStockRecordDO.java:36`） | `ErpStockRecordDO.java:38` |
| 3 | warehouse_id | warehouseId | Long | int8 NOT NULL | 否（建议） | 无 | 仓库编号 | 逻辑关联 `ErpWarehouseDO#getId()`（`ErpStockRecordDO.java:42`） | `ErpStockRecordDO.java:44` |
| 4 | count | count | BigDecimal | numeric(24,6)（TODO 精度） | 否（建议） | 无 | 出入库数量；正数入库、负数出库 | — | `ErpStockRecordDO.java:50` |
| 5 | total_count | totalCount | BigDecimal | numeric(24,6)（TODO 精度） | 否（建议） | 无 | 出入库之后的总库存量 | — | `ErpStockRecordDO.java:56` |
| 6 | biz_type | bizType | Integer | int2 NOT NULL | 否（建议） | 无 | 业务类型 | `ErpStockRecordBizTypeEnum`：10/11/20/21/30/31/32/33/40/41/42/43 等（`ErpStockRecordBizTypeEnum.java:18-35`）；字典 `erp_stock_record_biz_type` | `ErpStockRecordDO.java:62` |
| 7 | biz_id | bizId | Long | int8 NOT NULL | 否（建议） | 无 | 业务编号（如入库单 id） | 例如 `ErpStockInDO#getId()`（`ErpStockRecordDO.java:66`） | `ErpStockRecordDO.java:68` |
| 8 | biz_item_id | bizItemId | Long | int8 NOT NULL | 否（建议） | 无 | 业务项编号（如入库项 id） | 例如 `ErpStockInItemDO#getId()`（`ErpStockRecordDO.java:72`） | `ErpStockRecordDO.java:74` |
| 9 | biz_no | bizNo | String | varchar(64)（TODO 长度） | 否（建议） | 无 | 业务单号 | 例如 `ErpStockInDO#getNo()`（`ErpStockRecordDO.java:78`） | `ErpStockRecordDO.java:80` |

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpStockRecordDO.java:31`）；分页 `ORDER BY id DESC`（`ErpStockRecordMapper.java:25`） |
| 普通索引（建议） | product_id, warehouse_id | 分页等值过滤（`ErpStockRecordMapper.java:20-21`） |
| 普通索引（建议） | biz_type | 分页等值过滤（`ErpStockRecordMapper.java:22`）；前端按类型筛选（`record/data.ts:47`） |
| 普通索引（建议） | biz_no | 分页 `LIKE biz_no`（`ErpStockRecordMapper.java:23`）；LIKE 前置通配时收益有限 |
| 普通索引（建议） | create_time | 分页时间区间（`ErpStockRecordMapper.java:24`） |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:stock-record:query | 获得产品库存明细 / 明细分页 | `ErpStockRecordController.java:61,69` | 628（type=3，parent_id=627，`SQL:3585`） |
| erp:stock-record:export | 导出产品库存明细 Excel | `ErpStockRecordController.java:77` | 629（type=3，parent_id=627，`SQL:3586`） |

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| erp_stock_record_biz_type | 10 | 其它入库（已存在） | `ErpStockRecordBizTypeEnum.java:18`；`record/data.ts:47`；`SQL:1064` |
| erp_stock_record_biz_type | 11 | 其它入库（作废）（已存在） | `ErpStockRecordBizTypeEnum.java:19`；`SQL:1065` |
| erp_stock_record_biz_type | 20 | 其它出库（已存在） | `ErpStockRecordBizTypeEnum.java:21`；`SQL:1066` |
| erp_stock_record_biz_type | 21 | 其它出库（作废）（已存在） | `ErpStockRecordBizTypeEnum.java:22`；`SQL:1067` |
| erp_stock_record_biz_type | 30 | 调拨入库（已存在） | `ErpStockRecordBizTypeEnum.java:24`；`SQL:1070` |
| erp_stock_record_biz_type | 31 | 调拨入库（作废）（已存在） | `ErpStockRecordBizTypeEnum.java:25`；`SQL:1071` |
| erp_stock_record_biz_type | 32 | 调拨出库（已存在） | `ErpStockRecordBizTypeEnum.java:26`；`SQL:1072` |
| erp_stock_record_biz_type | 33 | 调拨出库（作废）（已存在） | `ErpStockRecordBizTypeEnum.java:27`；`SQL:1073` |
| erp_stock_record_biz_type | 40 | 盘盈入库（已存在） | `ErpStockRecordBizTypeEnum.java:29`；`SQL:1074` |
| erp_stock_record_biz_type | 41 | 盘盈入库（作废）（已存在） | `ErpStockRecordBizTypeEnum.java:30`；`SQL:1075` |
| erp_stock_record_biz_type | 42 | 盘亏出库（已存在） | `ErpStockRecordBizTypeEnum.java:31`；`SQL:1076` |
| erp_stock_record_biz_type | 43 | 盘亏出库（作废）（已存在） | `ErpStockRecordBizTypeEnum.java:32`；`SQL:1077` |

同一 `dict_type` 下另有 50-81 销售/采购域值（`SQL:1078-1085`），本域 Service 不写入，前端字典下拉会展示。`erp_stock_record` 自身没有审核状态字段，不使用 `erp_audit_status`。

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 出入库明细只读列表（`F/views/erp/stock/record/index.vue`） | `erp/stock/record/index`（菜单 id 627，`SQL:3584`） | GET `/erp/stock-record/page`（`F/api/erp/stock/record/index.ts:22-26`）；download `/erp/stock-record/export-excel`（`:30`） | 菜单 permission 空；按钮 `erp:stock-record:export`（`record/index.vue:71`）；page 接口另需 `erp:stock-record:query`（Controller:69） |

#### TODO

- 本表只读，无更新/删除接口；是否需要历史归档/清理策略待确认。
- `total_count` 来自 `updateStockCountIncrement` 的返回值，并发下可能是旧库存快照（见 `erp_stock` TODO），是否需要改为审核后重查待确认。
- `biz_id` / `biz_item_id` 均为逻辑关联、无外键，业务单据删除后流水保留；是否符合审计预期待确认。

### 表 erp_stock_in（其它入库单）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockInDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/stock/ErpStockInDO.java:18-69`；Mapper `P/dal/mysql/stock/ErpStockInMapper.java:20-45`；Controller `P/controller/admin/stock/ErpStockInController.java:47-163`；前端 `F/views/erp/stock/in/data.ts:17-335`、`in/index.vue:14-212`、`F/api/erp/stock/in/index.ts:42-87`
- **业务说明**：其它入库单主表，记录入库单号、供应商、入库时间、合计数量/金额、审核状态与附件；审核后按明细正向增加库存。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 NOT NULL | 否 | 序列 `erp_stock_in_seq` | 入库编号，主键；`@KeySequence("erp_stock_in_seq")` | — | `ErpStockInDO.java:32` |
| 2 | no | no | String | varchar(64) NOT NULL（TODO 长度） | 否（服务生成） | 无 | 入库单号；格式 `QTRK + yyyyMMdd + 6 位自增` | 前缀 `QTRK`（`ErpNoRedisDAO.java:25`）；生成 `ErpNoRedisDAO.java:86-93` | `ErpStockInDO.java:36`；`ErpStockInServiceImpl.java:70-73` |
| 3 | supplier_id | supplierId | Long | int8 NULL | 是（SaveReqVO 无校验） | NULL | 供应商编号 | 逻辑关联 `ErpSupplierDO#getId()`（`ErpStockInDO.java:40`） | `ErpStockInDO.java:42`；`ErpStockInSaveReqVO.java:20-21` |
| 4 | in_time | inTime | LocalDateTime | timestamp NOT NULL | 否（`@NotNull`） | 无 | 入库时间 | — | `ErpStockInDO.java:46`；`ErpStockInSaveReqVO.java:23-25` |
| 5 | total_count | totalCount | BigDecimal | numeric(24,6)（TODO 精度） | 否（服务端汇总） | 0（建议） | 合计数量 = Σ 明细 count | — | `ErpStockInDO.java:50`；`ErpStockInServiceImpl.java:76-79` |
| 6 | total_price | totalPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否（服务端汇总） | 0（建议） | 合计金额，单位：元 = Σ 明细 totalPrice | — | `ErpStockInDO.java:54`；`ErpStockInServiceImpl.java:76-79` |
| 7 | status | status | Integer | int2 NOT NULL | 否（服务端赋值） | 10（应用创建时固定 PROCESS=10） | 审核状态 | `ErpAuditStatus`：10 未审核 / 20 已审核（`ErpAuditStatus.java:21-22`）；字典 `erp_audit_status` | `ErpStockInDO.java:60`；`ErpStockInServiceImpl.java:77` |
| 8 | remark | remark | String | varchar(500)（TODO 长度） | 是（无校验） | NULL | 备注 | — | `ErpStockInDO.java:64`；`ErpStockInSaveReqVO.java:27-28` |
| 9 | file_url | fileUrl | String | varchar(512)（TODO 长度） | 是（无校验） | NULL | 附件 URL | — | `ErpStockInDO.java:68`；`ErpStockInSaveReqVO.java:30-31` |

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpStockInDO.java:31`）；分页 `ORDER BY id DESC`（`ErpStockInMapper.java:28`）；条件更新按 id+status（`:38-41`） |
| 唯一（建议） | no | 生成后 `selectByNo` 查重（`ErpStockInServiceImpl.java:70-73`、`ErpStockInMapper.java:43-45`）；当前无 DB 唯一约束，**需确认** |
| 普通索引（建议） | supplier_id | 分页等值过滤（`ErpStockInMapper.java:23`） |
| 普通索引（建议） | in_time | 分页时间区间（`ErpStockInMapper.java:24`） |
| 普通索引（建议） | status | 分页等值过滤（`ErpStockInMapper.java:25`）；审核条件更新（`:38-41`） |
| 普通索引（建议） | creator | 分页等值过滤（`ErpStockInMapper.java:26`） |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:stock-in:create | 创建其它入库单 | `ErpStockInController.java:65` | 632（type=3，parent_id=630，`SQL:3589`） |
| erp:stock-in:update | 更新其它入库单 | `ErpStockInController.java:72` | 633（type=3，parent_id=630，`SQL:3590`） |
| erp:stock-in:update-status | 更新其它入库单状态（审核/反审核） | `ErpStockInController.java:80` | 643（type=3，parent_id=630，`SQL:3600`） |
| erp:stock-in:delete | 删除其它入库单 | `ErpStockInController.java:90` | 634（type=3，parent_id=630，`SQL:3591`） |
| erp:stock-in:query | 获得其它入库单 / 分页 | `ErpStockInController.java:99,119` | 631（type=3，parent_id=630，`SQL:3588`） |
| erp:stock-in:export | 导出其它入库单 Excel | `ErpStockInController.java:127` | 635（type=3，parent_id=630，`SQL:3592`） |

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| erp_audit_status | 10 | 未审核（已存在） | `ErpAuditStatus.java:21`；`in/data.ts:254`；`SQL:1068` |
| erp_audit_status | 20 | 已审核（已存在） | `ErpAuditStatus.java:22`；`in/data.ts:254`；`SQL:1069` |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 其它入库列表 + 新增/编辑/详情弹窗（`F/views/erp/stock/in/index.vue`、`in/modules/form.vue`、`in/modules/item-form.vue`） | `erp/stock/in/index`（菜单 id 630，`SQL:3587`） | GET `/erp/stock-in/page`（`F/api/erp/stock/in/index.ts:43-48`）；GET `/erp/stock-in/get`（`:53`）；POST `/erp/stock-in/create`（`:58`）；PUT `/erp/stock-in/update`（`:63`）；PUT `/erp/stock-in/update-status`（`:68`）；DELETE `/erp/stock-in/delete`（`:75`）；download `/erp/stock-in/export-excel`（`:84`）；明细库存查询 GET `/erp/stock/get`、`/erp/stock/get-count`（`in/modules/item-form.vue:118-151`）；下拉 `/erp/product/simple-list`、`/erp/warehouse/simple-list`、`/erp/supplier/simple-list`、`/system/user/simple-list`（`in/data.ts:48-248`） | 菜单 permission 空；按钮 `erp:stock-in:create`（`in/index.vue:150`）、`erp:stock-in:export`（`:157`）、`erp:stock-in:delete`（批量 `:166`、单行 `:212`）、`erp:stock-in:query`（详情 `:182`）、`erp:stock-in:update`（`:189`）、`erp:stock-in:update-status`（`:197`）；page/get 接口另需 `erp:stock-in:query`（Controller:99,119） |

#### TODO

- 单号 `no` 仅应用层查重（`ErpStockInServiceImpl.java:70-73`），是否加 `UNIQUE(no)` 待确认（出库/调拨/盘点同理）。
- 供应商 `supplier_id` 在 SaveReqVO 中无 `@NotNull`，但前端表单 `rules: 'required'`（`in/data.ts:48-61`）；Service 创建/更新时均调用 `validateSupplier`（`ErpStockInServiceImpl.java:68,96`），传入 null 时 `selectById(null)` 返回 null 并抛 `SUPPLIER_NOT_EXISTS`，后端实际不允许为空。
- 更新时 `totalPrice` 的 `getSumValue` 未传默认值（`ErpStockInServiceImpl.java:101-103`），全空明细时可能得到 null；是否需要兜底 0 待确认。

### 表 erp_stock_in_item（其它入库单项）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockInItemDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/stock/ErpStockInItemDO.java:17-72`；Mapper `P/dal/mysql/stock/ErpStockInItemMapper.java:18-28`；Controller 同 `ErpStockInController.java:47-163`（无独立明细接口）；前端 `F/views/erp/stock/in/data.ts:106-174`、`in/modules/item-form.vue:208-298`、`F/api/erp/stock/in/index.ts:24-38`
- **业务说明**：其它入库单的明细行，保存仓库、产品、单位、单价、数量与金额；随主单 create/update/delete 批量写入与级联删除。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 NOT NULL | 否 | 序列 `erp_stock_in_item_seq` | 入库项编号，主键；`@KeySequence("erp_stock_in_item_seq")` | — | `ErpStockInItemDO.java:31` |
| 2 | in_id | inId | Long | int8 NOT NULL | 否（建议） | 无 | 入库编号 | 逻辑关联 `ErpStockInDO#getId()`（`ErpStockInItemDO.java:35`） | `ErpStockInItemDO.java:37`；`ErpStockInServiceImpl.java:161` |
| 3 | warehouse_id | warehouseId | Long | int8 NOT NULL | 否（`@NotNull`） | 无 | 仓库编号 | 逻辑关联 `ErpWarehouseDO#getId()`（`ErpStockInItemDO.java:41`） | `ErpStockInItemDO.java:43`；`ErpStockInSaveReqVO.java:44-46` |
| 4 | product_id | productId | Long | int8 NOT NULL | 否（`@NotNull`） | 无 | 产品编号 | 逻辑关联 `ErpProductDO#getId()`（`ErpStockInItemDO.java:47`） | `ErpStockInItemDO.java:49`；`ErpStockInSaveReqVO.java:48-50` |
| 5 | product_unit_id | productUnitId | Long | int8 NOT NULL | 否（服务端冗余） | 无 | 产品单位编号 | 冗余 `ErpProductDO#getUnitId()`（`ErpStockInItemDO.java:53`） | `ErpStockInItemDO.java:55`；`ErpStockInServiceImpl.java:148-150` |
| 6 | product_price | productPrice | BigDecimal | numeric(24,6)（TODO 精度） | 是（无校验） | NULL | 产品单价，单位：元；前端 precision=2 | — | `ErpStockInItemDO.java:59`；`ErpStockInSaveReqVO.java:52-53` |
| 7 | count | count | BigDecimal | numeric(24,6)（TODO 精度） | 否（`@NotNull`） | 无 | 产品数量；前端校验 `> 0` | — | `ErpStockInItemDO.java:63`；`ErpStockInSaveReqVO.java:55-57`；`in/modules/item-form.vue:175-191` |
| 8 | total_price | totalPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否（服务端计算） | 无 | 合计金额，单位：元 = price * count | — | `ErpStockInItemDO.java:67`；`ErpStockInServiceImpl.java:148-150` |
| 9 | remark | remark | String | varchar(500)（TODO 长度） | 是（无校验） | NULL | 备注 | — | `ErpStockInItemDO.java:71`；`ErpStockInSaveReqVO.java:59-60` |

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpStockInItemDO.java:30`）；diffList 按 id 更新/删除（`ErpStockInServiceImpl.java:156-170`） |
| 普通索引（建议） | in_id | 明细按主单查询 `selectListByInId` / `selectListByInIds`（`ErpStockInItemMapper.java:18-24`）；主单删除级联 `deleteByInId`（`:26-28`）；主单分页 LEFT JOIN 条件（`ErpStockInMapper.java:30`） |
| 普通索引（建议） | warehouse_id | 主单分页按仓库过滤 LEFT JOIN（`ErpStockInMapper.java:31`） |
| 普通索引（建议） | product_id | 主单分页按产品过滤 LEFT JOIN（`ErpStockInMapper.java:32`）；产品删除引用检查（`ErpProductServiceImpl.java:122-124`） |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| （无独立权限串） | 明细无独立 Controller/接口，随父单 `/erp/stock-in/**` 的 create/update/delete/query 权限读写 | `ErpStockInController.java:63-135`；`ErpStockInServiceImpl.java:153-191` | 继承父单 631-635、643（`SQL:3588-3592,3871`） |

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| — | — | 本表无字典字段；审核状态在父单 `erp_stock_in.status`（`erp_audit_status`） | — |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 其它入库弹窗内嵌明细子表（`F/views/erp/stock/in/modules/item-form.vue`） | `erp/stock/in/index`（与父单同一页面，菜单 id 630，`SQL:3587`） | 随父单 POST `/erp/stock-in/create`、PUT `/erp/stock-in/update` 提交 `items`（`F/api/erp/stock/in/index.ts:24-38,57-64`）；行内查库存 GET `/erp/stock/get` / `/erp/stock/get-count`（`in/modules/item-form.vue:118-151`） | 继承父单 `erp:stock-in:create` / `erp:stock-in:update` |

#### TODO

- 经核实，前端入库子表 `totalPrice` 并非只在初始化时计算：`watch(() => props.items)`（`in/modules/item-form.vue:71-84`，immediate）会在父组件 `handleUpdateItems` 替换 items 引用（`in/modules/form.vue:48-56`）后对所有行重新执行 `initRow`（`:165-173`），改数量后金额会重算，不会停留在 0。

### 表 erp_stock_out（其它出库单）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockOutDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/stock/ErpStockOutDO.java:17-68`；Mapper `P/dal/mysql/stock/ErpStockOutMapper.java:20-45`；Controller `P/controller/admin/stock/ErpStockOutController.java:47-163`；前端 `F/views/erp/stock/out/data.ts:17-345`、`out/index.vue:14-215`、`F/api/erp/stock/out/index.ts:39-86`
- **业务说明**：其它出库单主表，记录出库单号、客户、出库时间、合计数量/金额、审核状态与附件；审核后按明细扣减库存。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 NOT NULL | 否 | 序列 `erp_stock_out_seq` | 出库编号，主键；`@KeySequence("erp_stock_out_seq")` | — | `ErpStockOutDO.java:31` |
| 2 | no | no | String | varchar(64) NOT NULL（TODO 长度） | 否（服务生成） | 无 | 出库单号；格式 `QCKD + yyyyMMdd + 6 位自增` | 前缀 `QCKD`（`ErpNoRedisDAO.java:29`）；生成 `ErpNoRedisDAO.java:86-93` | `ErpStockOutDO.java:35`；`ErpStockOutServiceImpl.java:71-74` |
| 3 | customer_id | customerId | Long | int8 NULL | 是（SaveReqVO 无校验） | NULL | 客户编号；DO 注释 `TODO 芋艿：待关联`，无关联 DO | — | `ErpStockOutDO.java:41`；`ErpStockOutSaveReqVO.java:20-21` |
| 4 | out_time | outTime | LocalDateTime | timestamp NOT NULL | 否（`@NotNull`） | 无 | 出库时间 | — | `ErpStockOutDO.java:45`；`ErpStockOutSaveReqVO.java:23-25` |
| 5 | total_count | totalCount | BigDecimal | numeric(24,6)（TODO 精度） | 否（服务端汇总） | 0（建议） | 合计数量 = Σ 明细 count | — | `ErpStockOutDO.java:49`；`ErpStockOutServiceImpl.java:77-80` |
| 6 | total_price | totalPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否（服务端汇总） | 0（建议） | 合计金额，单位：元 | — | `ErpStockOutDO.java:53`；`ErpStockOutServiceImpl.java:77-80` |
| 7 | status | status | Integer | int2 NOT NULL | 否（服务端赋值） | 10（创建固定 PROCESS=10） | 审核状态 | `ErpAuditStatus`：10 / 20；字典 `erp_audit_status` | `ErpStockOutDO.java:59`；`ErpStockOutServiceImpl.java:78` |
| 8 | remark | remark | String | varchar(500)（TODO 长度） | 是（无校验） | NULL | 备注 | — | `ErpStockOutDO.java:63`；`ErpStockOutSaveReqVO.java:27-28` |
| 9 | file_url | fileUrl | String | varchar(512)（TODO 长度） | 是（无校验） | NULL | 附件 URL | — | `ErpStockOutDO.java:67`；`ErpStockOutSaveReqVO.java:30-31` |

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpStockOutDO.java:30`）；分页 `ORDER BY id DESC`（`ErpStockOutMapper.java:28`） |
| 唯一（建议） | no | 生成后 `selectByNo` 查重（`ErpStockOutServiceImpl.java:71-74`、`ErpStockOutMapper.java:43-45`）；**需确认** |
| 普通索引（建议） | customer_id | 分页等值过滤（`ErpStockOutMapper.java:23`） |
| 普通索引（建议） | out_time | 分页时间区间（`ErpStockOutMapper.java:24`） |
| 普通索引（建议） | status | 分页等值过滤（`ErpStockOutMapper.java:25`）；审核条件更新（`:38-41`） |
| 普通索引（建议） | creator | 分页等值过滤（`ErpStockOutMapper.java:26`） |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:stock-out:create | 创建其它出库单 | `ErpStockOutController.java:65` | 646（type=3，parent_id=644，`SQL:3603`） |
| erp:stock-out:update | 更新其它出库单 | `ErpStockOutController.java:72` | 647（type=3，parent_id=644，`SQL:3604`） |
| erp:stock-out:update-status | 更新其它出库单状态（审核/反审核） | `ErpStockOutController.java:80` | 650（type=3，parent_id=644，`SQL:3607`） |
| erp:stock-out:delete | 删除其它出库单 | `ErpStockOutController.java:90` | 648（type=3，parent_id=644，`SQL:3605`） |
| erp:stock-out:query | 获得其它出库单 / 分页 | `ErpStockOutController.java:99,119` | 645（type=3，parent_id=644，`SQL:3602`） |
| erp:stock-out:export | 导出其它出库单 Excel | `ErpStockOutController.java:127` | 649（type=3，parent_id=644，`SQL:3606`） |

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| erp_audit_status | 10 | 未审核（已存在） | `ErpAuditStatus.java:21`；`out/data.ts:264`；`SQL:1068` |
| erp_audit_status | 20 | 已审核（已存在） | `ErpAuditStatus.java:22`；`out/data.ts:264`；`SQL:1069` |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 其它出库列表 + 新增/编辑/详情弹窗（`F/views/erp/stock/out/index.vue`、`out/modules/form.vue`、`out/modules/item-form.vue`） | `erp/stock/out/index`（菜单 id 644，`SQL:3601`） | GET `/erp/stock-out/page`（`F/api/erp/stock/out/index.ts:40-45`）；GET `/erp/stock-out/get`（`:50`）；POST `/erp/stock-out/create`（`:57`）；PUT `/erp/stock-out/update`（`:62`）；PUT `/erp/stock-out/update-status`（`:67`）；DELETE `/erp/stock-out/delete`（`:74`）；download `/erp/stock-out/export-excel`（`:83`）；明细库存查询 GET `/erp/stock/get` / `/erp/stock/get-count`（`out/modules/item-form.vue:88-170`）；下拉 `/erp/customer/simple-list` 等（`out/data.ts:215-258`） | 菜单 permission 空；按钮 `erp:stock-out:create`（`out/index.vue:153`）、`erp:stock-out:export`（`:160`）、`erp:stock-out:delete`（批量 `:169`、单行 `:215`）、`erp:stock-out:query`（详情 `:185`）、`erp:stock-out:update`（`:192`）、`erp:stock-out:update-status`（`:200`）；page/get 接口另需 `erp:stock-out:query` |

#### TODO

- `customer_id` 没有关联 DO，DO 注释明确 `TODO 芋艿：待关联`（`ErpStockOutDO.java:39-41`）；是否关联 `erp_customer.id` 待确认。
- 出库 Service 创建/更新时均调用 `validateCustomer`（`ErpStockOutServiceImpl.java:69,97`），但 `customerId` 在 SaveReqVO 无 `@NotNull`（`ErpStockOutSaveReqVO.java:20-21`）；传入 null 时 `selectById(null)` 返回 null 并抛 `CUSTOMER_NOT_EXISTS`，后端实际不允许为空。

### 表 erp_stock_out_item（其它出库单项）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockOutItemDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/stock/ErpStockOutItemDO.java:17-72`；Mapper `P/dal/mysql/stock/ErpStockOutItemMapper.java:18-28`；Controller 同 `ErpStockOutController.java:47-163`（无独立明细接口）；前端 `F/views/erp/stock/out/data.ts:108-176`、`out/modules/item-form.vue:205-295`、`F/api/erp/stock/out/index.ts:21-35`
- **业务说明**：其它出库单的明细行，保存仓库、产品、单位、单价、数量与金额；随主单批量写入/更新/删除。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 NOT NULL | 否 | 序列 `erp_stock_out_item_seq` | 出库项编号，主键；`@KeySequence("erp_stock_out_item_seq")` | — | `ErpStockOutItemDO.java:31` |
| 2 | out_id | outId | Long | int8 NOT NULL | 否（建议） | 无 | 出库编号 | 逻辑关联 `ErpStockOutDO#getId()`（`ErpStockOutItemDO.java:35`） | `ErpStockOutItemDO.java:37`；`ErpStockOutServiceImpl.java:161` |
| 3 | warehouse_id | warehouseId | Long | int8 NOT NULL | 否（`@NotNull`） | 无 | 仓库编号 | 逻辑关联 `ErpWarehouseDO#getId()`（`ErpStockOutItemDO.java:41`） | `ErpStockOutItemDO.java:43`；`ErpStockOutSaveReqVO.java:44-46` |
| 4 | product_id | productId | Long | int8 NOT NULL | 否（`@NotNull`） | 无 | 产品编号 | 逻辑关联 `ErpProductDO#getId()`（`ErpStockOutItemDO.java:47`） | `ErpStockOutItemDO.java:49`；`ErpStockOutSaveReqVO.java:48-50` |
| 5 | product_unit_id | productUnitId | Long | int8 NOT NULL | 否（服务端冗余） | 无 | 产品单位编号 | 冗余 `ErpProductDO#getUnitId()`（`ErpStockOutItemDO.java:53`） | `ErpStockOutItemDO.java:55`；`ErpStockOutServiceImpl.java:148-150` |
| 6 | product_price | productPrice | BigDecimal | numeric(24,6)（TODO 精度） | 是（无校验） | NULL | 产品单价，单位：元；前端 precision=2 | — | `ErpStockOutItemDO.java:59`；`ErpStockOutSaveReqVO.java:52-53` |
| 7 | count | count | BigDecimal | numeric(24,6)（TODO 精度） | 否（`@NotNull`） | 无 | 产品数量；前端校验 `> 0` | — | `ErpStockOutItemDO.java:63`；`ErpStockOutSaveReqVO.java:55-57`；`out/modules/item-form.vue:172-188` |
| 8 | total_price | totalPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否（服务端计算） | 无 | 合计金额，单位：元 = price * count | — | `ErpStockOutItemDO.java:67`；`ErpStockOutServiceImpl.java:148-150` |
| 9 | remark | remark | String | varchar(500)（TODO 长度） | 是（无校验） | NULL | 备注 | — | `ErpStockOutItemDO.java:71`；`ErpStockOutSaveReqVO.java:59-60` |

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpStockOutItemDO.java:30`）；diffList 按 id 更新/删除（`ErpStockOutServiceImpl.java:156-170`） |
| 普通索引（建议） | out_id | `selectListByOutId` / `selectListByOutIds`（`ErpStockOutItemMapper.java:18-24`）；级联 `deleteByOutId`（`:26-28`）；主单分页 JOIN（`ErpStockOutMapper.java:30`） |
| 普通索引（建议） | warehouse_id | 主单分页按仓库过滤（`ErpStockOutMapper.java:31`） |
| 普通索引（建议） | product_id | 主单分页按产品过滤（`ErpStockOutMapper.java:32`）；产品删除引用检查（`ErpProductServiceImpl.java:125-127`） |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| （无独立权限串） | 明细无独立接口，随父单 `/erp/stock-out/**` 的 create/update/delete/query 权限读写 | `ErpStockOutController.java:63-135`；`ErpStockOutServiceImpl.java:153-191` | 继承父单 645-650（`SQL:3602-3607`） |

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| — | — | 本表无字典字段；审核状态在父单 `erp_stock_out.status`（`erp_audit_status`） | — |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 其它出库弹窗内嵌明细子表（`F/views/erp/stock/out/modules/item-form.vue`） | `erp/stock/out/index`（与父单同一页面，菜单 id 644，`SQL:3601`） | 随父单 POST `/erp/stock-out/create`、PUT `/erp/stock-out/update` 提交 `items`（`F/api/erp/stock/out/index.ts:21-35,56-63`）；行内查库存 GET `/erp/stock/get` / `/erp/stock/get-count`（`out/modules/item-form.vue:88-170`） | 继承父单 `erp:stock-out:create` / `erp:stock-out:update` |

#### TODO

- 经核实，前端出库子表 `totalPrice` 同样由 `watch(() => props.items)`（`out/modules/item-form.vue:71-84`，immediate）在父组件 `handleUpdateItems` 替换 items 引用（`out/modules/form.vue:48-56`）后对所有行执行 `initRow`（`:162-170`）重算，“只在 initRow 计算、不重算”的判断不成立。

### 表 erp_stock_move（库存调拨单）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockMoveDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/stock/ErpStockMoveDO.java:17-62`；Mapper `P/dal/mysql/stock/ErpStockMoveMapper.java:20-44`；Controller `P/controller/admin/stock/ErpStockMoveController.java:45-158`；前端 `F/views/erp/stock/move/data.ts:16-309`、`move/index.vue:14-215`、`F/api/erp/stock/move/index.ts:43-88`
- **业务说明**：库存调拨单主表，记录调拨单号、调拨时间、合计数量/金额、审核状态与附件；审核后按明细同时扣减调出仓、增加调入仓库存。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 NOT NULL | 否 | 序列 `erp_stock_move_seq` | 调拨编号，主键；`@KeySequence("erp_stock_move_seq")` | — | `ErpStockMoveDO.java:31` |
| 2 | no | no | String | varchar(64) NOT NULL（TODO 长度） | 否（服务生成） | 无 | 调拨单号；格式 `QCDB + yyyyMMdd + 6 位自增` | 前缀 `QCDB`（`ErpNoRedisDAO.java:34`）；生成 `ErpNoRedisDAO.java:86-93` | `ErpStockMoveDO.java:35`；`ErpStockMoveServiceImpl.java:67-70` |
| 3 | move_time | moveTime | LocalDateTime | timestamp NOT NULL | 否（`@NotNull`） | 无 | 调拨时间 | — | `ErpStockMoveDO.java:39`；`ErpStockMoveSaveReqVO.java:26-28` |
| 4 | total_count | totalCount | BigDecimal | numeric(24,6)（TODO 精度） | 否（服务端汇总） | 0（建议） | 合计数量 = Σ 明细 count | — | `ErpStockMoveDO.java:43`；`ErpStockMoveServiceImpl.java:73-76` |
| 5 | total_price | totalPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否（服务端汇总） | 0（建议） | 合计金额，单位：元 | — | `ErpStockMoveDO.java:47`；`ErpStockMoveServiceImpl.java:73-76` |
| 6 | status | status | Integer | int2 NOT NULL | 否（服务端赋值） | 10（创建固定 PROCESS=10） | 审核状态 | `ErpAuditStatus`：10 / 20；字典 `erp_audit_status` | `ErpStockMoveDO.java:53`；`ErpStockMoveServiceImpl.java:74` |
| 7 | remark | remark | String | varchar(500)（TODO 长度） | 是（无校验） | NULL | 备注 | — | `ErpStockMoveDO.java:57`；`ErpStockMoveSaveReqVO.java:30-31` |
| 8 | file_url | fileUrl | String | varchar(512)（TODO 长度） | 是（无校验） | NULL | 附件 URL | — | `ErpStockMoveDO.java:61`；`ErpStockMoveSaveReqVO.java:33-34` |

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpStockMoveDO.java:30`）；分页 `ORDER BY id DESC`（`ErpStockMoveMapper.java:27`） |
| 唯一（建议） | no | 生成后 `selectByNo` 查重（`ErpStockMoveServiceImpl.java:67-70`、`ErpStockMoveMapper.java:42-44`）；**需确认** |
| 普通索引（建议） | move_time | 分页时间区间（`ErpStockMoveMapper.java:23`） |
| 普通索引（建议） | status | 分页等值过滤（`ErpStockMoveMapper.java:24`）；审核条件更新（`:37-40`） |
| 普通索引（建议） | creator | 分页等值过滤（`ErpStockMoveMapper.java:25`） |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:stock-move:create | 创建库存调拨单 | `ErpStockMoveController.java:61` | 660（type=3，parent_id=658，`SQL:3617`） |
| erp:stock-move:update | 更新库存调拨单 | `ErpStockMoveController.java:68` | 661（type=3，parent_id=658，`SQL:3618`） |
| erp:stock-move:update-status | 更新库存调拨单状态（审核/反审核） | `ErpStockMoveController.java:76` | 664（type=3，parent_id=658，`SQL:3621`） |
| erp:stock-move:delete | 删除库存调拨单 | `ErpStockMoveController.java:86` | 662（type=3，parent_id=658，`SQL:3619`） |
| erp:stock-move:query | 获得库存调拨单 / 分页 | `ErpStockMoveController.java:95,115` | 659（type=3，parent_id=658，`SQL:3616`） |
| erp:stock-move:export | 导出库存调拨单 Excel | `ErpStockMoveController.java:123` | 663（type=3，parent_id=658，`SQL:3620`） |

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| erp_audit_status | 10 | 未审核（已存在） | `ErpAuditStatus.java:21`；`move/data.ts:233`；`SQL:1068` |
| erp_audit_status | 20 | 已审核（已存在） | `ErpAuditStatus.java:22`；`move/data.ts:233`；`SQL:1069` |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 库存调拨列表 + 新增/编辑/详情弹窗（`F/views/erp/stock/move/index.vue`、`move/modules/form.vue`、`move/modules/item-form.vue`） | `erp/stock/move/index`（菜单 id 658，`SQL:3615`） | GET `/erp/stock-move/page`（`F/api/erp/stock/move/index.ts:44-49`）；GET `/erp/stock-move/get`（`:54`）；POST `/erp/stock-move/create`（`:61`）；PUT `/erp/stock-move/update`（`:66`）；PUT `/erp/stock-move/update-status`（`:71`）；DELETE `/erp/stock-move/delete`（`:78`）；download `/erp/stock-move/export-excel`（`:87`）；行内查库存 GET `/erp/stock/get` / `/erp/stock/get-count`（`move/modules/item-form.vue:119-160`） | 菜单 permission 空；按钮 `erp:stock-move:create`（`move/index.vue:153`）、`erp:stock-move:export`（`:160`）、`erp:stock-move:delete`（批量 `:169`、单行 `:215`）、`erp:stock-move:query`（详情 `:185`）、`erp:stock-move:update`（`:192`）、`erp:stock-move:update-status`（`:200`）；page/get 接口另需 `erp:stock-move:query` |

#### TODO

- `ErpStockMoveSaveReqVO` 有 `customerId`（`ErpStockMoveSaveReqVO.java:23-24`），但 `ErpStockMoveDO` 无此字段（`ErpStockMoveDO.java:30-61`）；`BeanUtils.toBean` 时被丢弃，且 Service 完全不校验（`ErpStockMoveServiceImpl.java:63-81`）。是否删除该 VO 字段待确认。
- `STOCK_MOVE_*` 错误码与 `STOCK_OUT_*` 完全重复（同为 `1_030_402_000`～`005`，`ErrorCodeConstants.java:103-108` 与 `:111-116`），需确认修码方案。
- 前端 API 类型 `ErpStockMoveApi.StockMove` 使用 `outTime`/`fromWarehouseId`（`F/api/erp/stock/move/index.ts:10-16`），而页面与后端实际用 `moveTime`（`move/data.ts:193,271`；`ErpStockMoveDO.java:39`）；类型定义需修正待确认。
- 调拨时间 `move_time` 在 `ErpStockMovePageReqVO` 无 `@NotNull`（分页可空，正常）；是否需要在创建时强制 `moveTime` 不早于当前时间等业务限制待确认。

### 表 erp_stock_move_item（库存调拨单项）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockMoveItemDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/stock/ErpStockMoveItemDO.java:17-78`；Mapper `P/dal/mysql/stock/ErpStockMoveItemMapper.java:18-28`；Controller 同 `ErpStockMoveController.java:45-158`（无独立明细接口）；前端 `F/views/erp/stock/move/data.ts:91-165`、`move/modules/item-form.vue:220-322`、`F/api/erp/stock/move/index.ts:25-39`
- **业务说明**：库存调拨单的明细行，记录调出仓库、调入仓库、产品、单位、单价、数量与金额；审核后同一行产生调出与调入两条库存流水。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 NOT NULL | 否 | 序列 `erp_stock_move_item_seq` | 调拨项编号，主键；`@KeySequence("erp_stock_move_item_seq")` | — | `ErpStockMoveItemDO.java:31` |
| 2 | move_id | moveId | Long | int8 NOT NULL | 否（建议） | 无 | 调拨编号 | 逻辑关联 `ErpStockMoveDO#getId()`（`ErpStockMoveItemDO.java:35`） | `ErpStockMoveItemDO.java:37`；`ErpStockMoveServiceImpl.java:162` |
| 3 | from_warehouse_id | fromWarehouseId | Long | int8 NOT NULL | 否（`@NotNull`） | 无 | 调出仓库编号 | 逻辑关联 `ErpWarehouseDO#getId()`（`ErpStockMoveItemDO.java:41`） | `ErpStockMoveItemDO.java:43`；`ErpStockMoveSaveReqVO.java:47-49` |
| 4 | to_warehouse_id | toWarehouseId | Long | int8 NOT NULL | 否（`@NotNull`） | 无 | 调入仓库编号；与调出仓库不能相同（`@AssertTrue`） | 逻辑关联 `ErpWarehouseDO#getId()`（`ErpStockMoveItemDO.java:47`） | `ErpStockMoveItemDO.java:49`；`ErpStockMoveSaveReqVO.java:51-53,69-73` |
| 5 | product_id | productId | Long | int8 NOT NULL | 否（`@NotNull`） | 无 | 产品编号 | 逻辑关联 `ErpProductDO#getId()`（`ErpStockMoveItemDO.java:53`） | `ErpStockMoveItemDO.java:55`；`ErpStockMoveSaveReqVO.java:55-57` |
| 6 | product_unit_id | productUnitId | Long | int8 NOT NULL | 否（服务端冗余） | 无 | 产品单位编号 | 冗余 `ErpProductDO#getUnitId()`（`ErpStockMoveItemDO.java:59`） | `ErpStockMoveItemDO.java:61`；`ErpStockMoveServiceImpl.java:149-151` |
| 7 | product_price | productPrice | BigDecimal | numeric(24,6)（TODO 精度） | 是（无校验） | NULL | 产品单价，单位：元；前端 precision=2 | — | `ErpStockMoveItemDO.java:65`；`ErpStockMoveSaveReqVO.java:59-60` |
| 8 | count | count | BigDecimal | numeric(24,6)（TODO 精度） | 否（`@NotNull`） | 无 | 产品数量；前端校验 `> 0` | — | `ErpStockMoveItemDO.java:69`；`ErpStockMoveSaveReqVO.java:62-64`；`move/modules/item-form.vue:184-203` |
| 9 | total_price | totalPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否（服务端计算） | 无 | 合计金额，单位：元 = price * count | — | `ErpStockMoveItemDO.java:73`；`ErpStockMoveServiceImpl.java:149-151` |
| 10 | remark | remark | String | varchar(500)（TODO 长度） | 是（无校验） | NULL | 备注 | — | `ErpStockMoveItemDO.java:77`；`ErpStockMoveSaveReqVO.java:66-67` |

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpStockMoveItemDO.java:30`）；diffList 按 id 更新/删除（`ErpStockMoveServiceImpl.java:157-171`） |
| 普通索引（建议） | move_id | `selectListByMoveId` / `selectListByMoveIds`（`ErpStockMoveItemMapper.java:18-24`）；级联 `deleteByMoveId`（`:26-28`）；主单分页 JOIN（`ErpStockMoveMapper.java:30`） |
| 普通索引（建议） | from_warehouse_id | 主单分页按调出仓库过滤（`ErpStockMoveMapper.java:30`） |
| 普通索引（建议） | product_id | 主单分页按产品过滤（`ErpStockMoveMapper.java:31-32`）；审核时按产品查库存（`ErpStockMoveServiceImpl.java:129-137`） |
| 普通索引（可选） | to_warehouse_id | 审核时按 `(productId, toWarehouseId)` 增加库存（`ErpStockMoveServiceImpl.java:135-137`），明细表本身无直接过滤；是否单列待确认 |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| （无独立权限串） | 明细无独立接口，随父单 `/erp/stock-move/**` 的 create/update/delete/query 权限读写 | `ErpStockMoveController.java:59-131`；`ErpStockMoveServiceImpl.java:154-192` | 继承父单 659-664（`SQL:3616-3621`） |

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| — | — | 本表无字典字段；审核状态在父单 `erp_stock_move.status`（`erp_audit_status`） | — |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 库存调拨弹窗内嵌明细子表（`F/views/erp/stock/move/modules/item-form.vue`） | `erp/stock/move/index`（与父单同一页面，菜单 id 658，`SQL:3615`） | 随父单 POST `/erp/stock-move/create`、PUT `/erp/stock-move/update` 提交 `items`（`F/api/erp/stock/move/index.ts:25-39,60-67`）；行内查库存 GET `/erp/stock/get` / `/erp/stock/get-count`（`move/modules/item-form.vue:119-160`） | 继承父单 `erp:stock-move:create` / `erp:stock-move:update` |

#### TODO

- 产品删除引用检查只覆盖入库项/出库项/盘点项，**未检查调拨项**（`ErpProductServiceImpl.java:122-130`）；删除被调拨单引用的产品可能留下悬空明细，是否补校验待确认。
- 经核实，前端调拨子表 `totalPrice` 由 `watch(() => props.items)`（`move/modules/item-form.vue:71-84`，immediate）在父组件 `handleUpdateItems` 替换 items 引用（`move/modules/form.vue:48-56`）后对所有行执行 `initRow`（`:174-182`）重算，“只在 initRow 计算、不重算”的判断不成立。

### 表 erp_stock_check（库存盘点单）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockCheckDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/stock/ErpStockCheckDO.java:17-62`；Mapper `P/dal/mysql/stock/ErpStockCheckMapper.java:20-44`；Controller `P/controller/admin/stock/ErpStockCheckController.java:42-147`；前端 `F/views/erp/stock/check/data.ts:16-309`、`check/index.vue:14-215`、`F/api/erp/stock/check/index.ts:41-88`
- **业务说明**：库存盘点单主表，记录盘点单号、盘点时间、合计盈亏数量/金额、审核状态与附件；审核后按明细盈亏方向调整库存。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 NOT NULL | 否 | 序列 `erp_stock_check_seq` | 盘点编号，主键；`@KeySequence("erp_stock_check_seq")` | — | `ErpStockCheckDO.java:31` |
| 2 | no | no | String | varchar(64) NOT NULL（TODO 长度） | 否（服务生成） | 无 | 盘点单号；格式 `QCPD + yyyyMMdd + 6 位自增` | 前缀 `QCPD`（`ErpNoRedisDAO.java:39`）；生成 `ErpNoRedisDAO.java:86-93` | `ErpStockCheckDO.java:35`；`ErpStockCheckServiceImpl.java:66-69` |
| 3 | check_time | checkTime | LocalDateTime | timestamp NOT NULL | 否（`@NotNull`） | 无 | 盘点时间 | — | `ErpStockCheckDO.java:39`；`ErpStockCheckSaveReqVO.java:20-22` |
| 4 | total_count | totalCount | BigDecimal | numeric(24,6)（TODO 精度） | 否（服务端汇总） | 0（建议） | 合计数量 = Σ 明细 count（盈亏数量合计，可为负） | — | `ErpStockCheckDO.java:43`；`ErpStockCheckServiceImpl.java:72-75` |
| 5 | total_price | totalPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否（服务端汇总） | 0（建议） | 合计金额，单位：元 | — | `ErpStockCheckDO.java:47`；`ErpStockCheckServiceImpl.java:72-75` |
| 6 | status | status | Integer | int2 NOT NULL | 否（服务端赋值） | 10（创建固定 PROCESS=10） | 审核状态 | `ErpAuditStatus`：10 / 20；字典 `erp_audit_status` | `ErpStockCheckDO.java:53`；`ErpStockCheckServiceImpl.java:73` |
| 7 | remark | remark | String | varchar(500)（TODO 长度） | 是（无校验） | NULL | 备注 | — | `ErpStockCheckDO.java:57`；`ErpStockCheckSaveReqVO.java:24-25` |
| 8 | file_url | fileUrl | String | varchar(512)（TODO 长度） | 是（无校验） | NULL | 附件 URL | — | `ErpStockCheckDO.java:61`；`ErpStockCheckSaveReqVO.java:27-28` |

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpStockCheckDO.java:30`）；分页 `ORDER BY id DESC` 与 `GROUP BY id`（`ErpStockCheckMapper.java:27,32`） |
| 唯一（建议） | no | 生成后 `selectByNo` 查重（`ErpStockCheckServiceImpl.java:66-69`、`ErpStockCheckMapper.java:42-44`）；**需确认** |
| 普通索引（建议） | check_time | 分页时间区间（`ErpStockCheckMapper.java:23`） |
| 普通索引（建议） | status | 分页等值过滤（`ErpStockCheckMapper.java:24`）；审核条件更新（`:37-40`） |
| 普通索引（建议） | creator | 分页等值过滤（`ErpStockCheckMapper.java:26`） |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:stock-check:create | 创建库存盘点单 | `ErpStockCheckController.java:56` | 667（type=3，parent_id=665，`SQL:3624`） |
| erp:stock-check:update | 更新库存盘点单 | `ErpStockCheckController.java:63` | 668（type=3，parent_id=665，`SQL:3625`） |
| erp:stock-check:update-status | 更新库存盘点单状态（审核/反审核） | `ErpStockCheckController.java:71` | 671（type=3，parent_id=665，`SQL:3628`） |
| erp:stock-check:delete | 删除库存盘点单 | `ErpStockCheckController.java:81` | 669（type=3，parent_id=665，`SQL:3626`） |
| erp:stock-check:query | 获得库存盘点单 / 分页 | `ErpStockCheckController.java:90,107` | 666（type=3，parent_id=665，`SQL:3623`） |
| erp:stock-check:export | 导出库存盘点单 Excel | `ErpStockCheckController.java:115` | 670（type=3，parent_id=665，`SQL:3627`） |

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| erp_audit_status | 10 | 未审核（已存在） | `ErpAuditStatus.java:21`；`check/data.ts:234`；`SQL:1068` |
| erp_audit_status | 20 | 已审核（已存在） | `ErpAuditStatus.java:22`；`check/data.ts:234`；`SQL:1069` |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 库存盘点列表 + 新增/编辑/详情弹窗（`F/views/erp/stock/check/index.vue`、`check/modules/form.vue`、`check/modules/item-form.vue`） | `erp/stock/check/index`（菜单 id 665，`SQL:3622`） | GET `/erp/stock-check/page`（`F/api/erp/stock/check/index.ts:42-47`）；GET `/erp/stock-check/get`（`:52`）；POST `/erp/stock-check/create`（`:59`）；PUT `/erp/stock-check/update`（`:64`）；PUT `/erp/stock-check/update-status`（`:69`）；DELETE `/erp/stock-check/delete`（`:76`）；download `/erp/stock-check/export-excel`（`:85`）；行内查库存 GET `/erp/stock/get` / `/erp/stock/get-count`（`check/modules/item-form.vue:118-159`） | 菜单 permission 空；按钮 `erp:stock-check:create`（`check/index.vue:153`）、`erp:stock-check:export`（`:160`）、`erp:stock-check:delete`（批量 `:169`、单行 `:215`）、`erp:stock-check:query`（详情 `:185`）、`erp:stock-check:update`（`:192`）、`erp:stock-check:update-status`（`:200`）；page/get 接口另需 `erp:stock-check:query` |

#### TODO

- Controller 的 `@Tag` 与全部 `@Operation` 文案写成“库存调拨单”（`ErpStockCheckController.java:40,55,62,70,79,88,106,114`），与实际盘点语义不符；是否修正待确认。
- `ErpStockCheckSaveReqVO` 的 `@Schema` 也写成“其它出库单”“出库时间”“出库项列表”（`ErpStockCheckSaveReqVO.java:13,20,30`），需一并修正。

### 表 erp_stock_check_item（库存盘点单项）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockCheckItemDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/stock/ErpStockCheckItemDO.java:17-82`；Mapper `P/dal/mysql/stock/ErpStockCheckItemMapper.java:18-28`；Controller 同 `ErpStockCheckController.java:42-147`（无独立明细接口）；前端 `F/views/erp/stock/check/data.ts:91-167`、`check/modules/item-form.vue:224-314`、`F/api/erp/stock/check/index.ts:22-37`
- **业务说明**：库存盘点单的明细行，记录仓库、产品、单位、账面数量、实际数量、盈亏数量、单价与金额；审核时按盈亏数量调整库存。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 NOT NULL | 否 | 序列 `erp_stock_check_item_seq` | 盘点项编号，主键；`@KeySequence("erp_stock_check_item_seq")` | — | `ErpStockCheckItemDO.java:31` |
| 2 | check_id | checkId | Long | int8 NOT NULL | 否（建议） | 无 | 盘点编号 | 逻辑关联 `ErpStockCheckDO#getId()`（`ErpStockCheckItemDO.java:35`） | `ErpStockCheckItemDO.java:37`；`ErpStockCheckServiceImpl.java:164` |
| 3 | warehouse_id | warehouseId | Long | int8 NOT NULL | 否（`@NotNull`） | 无 | 仓库编号 | 逻辑关联 `ErpWarehouseDO#getId()`（`ErpStockCheckItemDO.java:41`） | `ErpStockCheckItemDO.java:43`；`ErpStockCheckSaveReqVO.java:41-43` |
| 4 | product_id | productId | Long | int8 NOT NULL | 否（`@NotNull`） | 无 | 产品编号 | 逻辑关联 `ErpProductDO#getId()`（`ErpStockCheckItemDO.java:47`） | `ErpStockCheckItemDO.java:49`；`ErpStockCheckSaveReqVO.java:45-47` |
| 5 | product_unit_id | productUnitId | Long | int8 NOT NULL | 否（服务端冗余） | 无 | 产品单位编号 | 冗余 `ErpProductDO#getUnitId()`（`ErpStockCheckItemDO.java:53`） | `ErpStockCheckItemDO.java:55`；`ErpStockCheckServiceImpl.java:152-154` |
| 6 | product_price | productPrice | BigDecimal | numeric(24,6)（TODO 精度） | 是（无校验） | NULL | 产品单价，单位：元；前端 precision=2 | — | `ErpStockCheckItemDO.java:59`；`ErpStockCheckSaveReqVO.java:49-50` |
| 7 | stock_count | stockCount | BigDecimal | numeric(24,6)（TODO 精度） | 否（`@NotNull`） | 无 | 账面数量（当前库存） | — | `ErpStockCheckItemDO.java:63`；`ErpStockCheckSaveReqVO.java:52-54` |
| 8 | actual_count | actualCount | BigDecimal | numeric(24,6)（TODO 精度） | 否（`@NotNull`） | 无 | 实际数量（实际库存） | — | `ErpStockCheckItemDO.java:67`；`ErpStockCheckSaveReqVO.java:56-58` |
| 9 | count | count | BigDecimal | numeric(24,6)（TODO 精度） | 否（`@NotNull`） | 无 | 盈亏数量；DO 注释 `count = stockCount - actualCount`，与前端实际计算方向相反（见 TODO） | — | `ErpStockCheckItemDO.java:73`；`ErpStockCheckSaveReqVO.java:60-62` |
| 10 | total_price | totalPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否（服务端计算） | 无 | 合计金额，单位：元 = price * count | — | `ErpStockCheckItemDO.java:77`；`ErpStockCheckServiceImpl.java:152-154` |
| 11 | remark | remark | String | varchar(500)（TODO 长度） | 是（无校验） | NULL | 备注 | — | `ErpStockCheckItemDO.java:81`；`ErpStockCheckSaveReqVO.java:64-65` |

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpStockCheckItemDO.java:30`）；diffList 按 id 更新/删除（`ErpStockCheckServiceImpl.java:157-174`） |
| 普通索引（建议） | check_id | `selectListByCheckId` / `selectListByCheckIds`（`ErpStockCheckItemMapper.java:18-24`）；级联 `deleteByCheckId`（`:26-28`）；主单分页 JOIN（`ErpStockCheckMapper.java:29`） |
| 普通索引（建议） | warehouse_id | 主单分页按仓库过滤（`ErpStockCheckMapper.java:30`） |
| 普通索引（建议） | product_id | 主单分页按产品过滤（`ErpStockCheckMapper.java:31`）；产品删除引用检查（`ErpProductServiceImpl.java:128-130`） |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| （无独立权限串） | 明细无独立接口，随父单 `/erp/stock-check/**` 的 create/update/delete/query 权限读写 | `ErpStockCheckController.java:54-123`；`ErpStockCheckServiceImpl.java:157-195` | 继承父单 666-671（`SQL:3623-3628`） |

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| — | — | 本表无字典字段；审核状态在父单 `erp_stock_check.status`（`erp_audit_status`） | — |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 库存盘点弹窗内嵌明细子表（`F/views/erp/stock/check/modules/item-form.vue`） | `erp/stock/check/index`（与父单同一页面，菜单 id 665，`SQL:3622`） | 随父单 POST `/erp/stock-check/create`、PUT `/erp/stock-check/update` 提交 `items`（`F/api/erp/stock/check/index.ts:22-37,58-65`）；行内查库存 GET `/erp/stock/get` / `/erp/stock/get-count`（`check/modules/item-form.vue:118-159`） | 继承父单 `erp:stock-check:create` / `erp:stock-check:update` |

#### TODO

- `count` 语义冲突：DO 注释为 `count = stockCount - actualCount`（`ErpStockCheckItemDO.java:71-73`），前端实际计算为 `actualCount - stockCount`（`check/modules/item-form.vue:161-178`），审核逻辑又按 `count > 0` 走 `CHECK_MORE_IN` 盘盈入库（`ErpStockCheckServiceImpl.java:129-137`）。三者只有 DO 注释方向相反，需确认以哪个为准并修正注释/校验。
- 服务端不校验 `count = stockCount - actualCount`，三个数量全部由前端传入（`ErpStockCheckSaveReqVO.java:52-62`、`ErpStockCheckServiceImpl.java:152-154`）；是否补服务端一致性校验待确认。
- `ErpStockCheckRespVO.Item` 响应对象仍带 `@NotNull`（`ErpStockCheckRespVO.java:86-95`），响应校验通常无效；是否清理待确认。

## §2.5 财务

公共字段见 schema map §0（create_time / update_time / creator / updater / deleted，均来自 `BaseDO`），以下 5 张表不再逐表重复。

路径缩写：
- `$ERP` = `_ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp`
- `$WEB` = `frontend/apps/web-antd/src`
- `$SQL` = `backend/sql/postgresql/ruoyi-vue-pro.sql`

核对说明：
- 5 张表的 `@TableName` 与任务给定表名完全一致，无改名。
- `grep -n "erp/finance" $SQL` 命中 3 个 type=2 菜单：`680 结算账户`（`$SQL:3637`）、`721 付款单`（`$SQL:3678`）、`728 收款单`（`$SQL:3685`）；其 component 分别为 `erp/finance/account/index`、`erp/finance/payment/index`、`erp/finance/receipt/index`，均位于 `views/` 下，可被 `$WEB/router/access.ts:17` 的 `import.meta.glob('../views/**/*.vue')` 命中。
- 公开 SQL 未收录本域任何建表 DDL（`grep "CREATE TABLE.*erp_account\|erp_finance_payment\|erp_finance_receipt"` 无命中），故“允许空 / 默认 / 现有索引 / 字符长度”除代码显式约束外均无法确认，统一写“未知”并进入 TODO。
- 权限串均逐字取自 `@PreAuthorize("@ss.hasPermission('...')")` 内的字符串，未改大小写或冒号。

### 表 erp_account（结算账户）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO`（extends BaseDO）
- **来源**：DO `$ERP/dal/dataobject/finance/ErpAccountDO.java:14`；Mapper `$ERP/dal/mysql/finance/ErpAccountMapper.java:20`；Controller `$ERP/controller/admin/finance/ErpAccountController.java:35`；前端 `$WEB/views/erp/finance/account/index.vue:1`、`$WEB/views/erp/finance/account/data.ts:95`、`$WEB/api/erp/finance/account/index.ts:19`
- **业务说明**：维护收付款使用的结算账户；`/simple-list` 只返回开启账户供下拉选择，默认账户切换由 Service 在应用层保证同一时间仅一个默认账户。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 | 否（主键） | 序列取号（`@TableId` 默认，序列 `erp_account_seq`） | 结算账户编号 | — | `ErpAccountDO.java:27-28` |
| 2 | name | name | String | varchar(64)（长度 TODO） | 否（`@NotEmpty`） | 未知 | 账户名称 | — | `ErpAccountDO.java:32`；`ErpAccountSaveReqVO.java:18-19` |
| 3 | no | no | String | varchar(64)（长度 TODO） | 未知（无校验） | 未知 | 账户编码 | — | `ErpAccountDO.java:36`；`ErpAccountSaveReqVO.java:22` |
| 4 | remark | remark | String | varchar(500)（长度 TODO） | 未知（无校验，建议允许 NULL） | 未知（建议 NULL） | 备注 | — | `ErpAccountDO.java:40` |
| 5 | status | status | Integer | int2 | 否（`@NotNull` + `@InEnum(CommonStatusEnum.class)`） | 未知（前端表单默认 0=开启） | 开启状态 | `CommonStatusEnum`：0 开启 / 1 关闭；字典 `common_status` | `ErpAccountDO.java:46`；`ErpAccountSaveReqVO.java:28-29` |
| 6 | sort | sort | Integer | int4 | 否（`@NotNull`） | 未知（前端表单默认 0） | 排序 | — | `ErpAccountDO.java:50`；`ErpAccountSaveReqVO.java:33` |
| 7 | default_status | defaultStatus | Boolean | bool | 未知（SaveReqVO 无该字段，仅 `/update-default-status` 可改） | false（建议；Java `Boolean` 对应 PG `bool`，不要写 `0`/`int2`） | 是否默认 | — | `ErpAccountDO.java:54`；`ErpAccountController.java:57-67` |

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 唯一索引（建议，待业务确认） | `erp_account(no)` | 账户编码业务上应唯一；但源码创建/更新均未校验唯一性（`ErpAccountServiceImpl.java:33-48` 无 `selectByNo`），不能视为已确认约束 |
| 普通索引（建议） | `erp_account(status)` | `selectListByStatus` → `WHERE status = ?`（`ErpAccountMapper.java:32-34`），被 `/simple-list` 调用（`ErpAccountController.java:90`） |
| 普通索引（建议） | `erp_account(default_status)` | `selectByDefaultStatus` → `WHERE default_status = true`（`ErpAccountMapper.java:28-30`），默认账户切换时调用（`ErpAccountServiceImpl.java:57`） |
| 普通索引（建议） | `erp_account(remark)` | 分页条件 `remark = ?`（`ErpAccountMapper.java:24`） |
| 不建议单列索引 | `erp_account(name)`、`erp_account(no)` | 分页使用 `LIKE '%?%'`（`ErpAccountMapper.java:22-23`），前后模糊无法有效利用 B-Tree；如确有需要另行评估前缀/全文索引 |
| 主键已覆盖 | `erp_account(id)` | 分页 `ORDER BY id DESC`（`ErpAccountMapper.java:25`）由主键覆盖 |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:account:create | 创建结算账户 | `ErpAccountController.java:44` | 682（`$SQL:3639`） |
| erp:account:update | 更新结算账户 | `ErpAccountController.java:51` | 683（`$SQL:3640`） |
| erp:account:delete | 删除结算账户 | `ErpAccountController.java:72` | 684（`$SQL:3641`） |
| erp:account:query | 查询结算账户详情、分页 | `ErpAccountController.java:81,97` | 681（`$SQL:3638`） |
| erp:account:export | 导出结算账户 Excel | `ErpAccountController.java:105` | 685（`$SQL:3642`） |
| （无，未加 @PreAuthorize） | 更新默认状态 `/update-default-status` | `ErpAccountController.java:57-67` | — |
| （无，未加 @PreAuthorize） | 精简列表 `/simple-list` | `ErpAccountController.java:87-93` | — |

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| common_status | 0 | 开启 | `$SQL:761`；`$WEB/views/erp/finance/account/data.ts:35,162`（已存在） |
| common_status | 1 | 关闭 | `$SQL:762`；`$WEB/views/erp/finance/account/data.ts:35,162`（已存在） |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 结算账户列表页（`$WEB/views/erp/finance/account/index.vue`） | `erp/finance/account/index`（菜单 680，`$SQL:3637`） | GET `/erp/account/page`；DELETE `/erp/account/delete`；GET `/erp/account/export-excel`；PUT `/erp/account/update-default-status`（index.vue:12-16,34,55,75,93；`$WEB/api/erp/finance/account/index.ts:19-61`） | 菜单 680 的 permission 为空；按钮 `erp:account:create`（index.vue:131）、`erp:account:export`（:138）、`erp:account:update`（:151）、`erp:account:delete`（:159）；分页/详情接口另要求 `erp:account:query`（Controller:81,97） |
| 结算账户表单弹窗（`$WEB/views/erp/finance/account/modules/form.vue`） | 无独立菜单（index.vue:22-25 引入） | GET `/erp/account/get`；POST `/erp/account/create`；PUT `/erp/account/update`（form.vue:11-15,51,72） | 继承列表页菜单 680 与按钮权限 |

#### TODO

- 公开 SQL 无 `erp_account` 建表 DDL：`varchar` 长度、允许空、默认值、现有索引均未知；`name/no` 建议 `varchar(64)`、`remark` 建议 `varchar(500)` 仅为建议，需以真实 DDL/业务确认。
- `no` 未做唯一性与非空校验（`ErpAccountServiceImpl.java:33-48`）；账户编码是否应唯一且必填待确认，若需要应补唯一索引。
- 默认账户仅由 Service 应用层保证（先关旧默认再置新默认，`ErpAccountServiceImpl.java:51-64`），DB 无约束；若存在多条 `default_status=true`，`selectOne` 会抛异常（`ErpAccountMapper.java:28-30`）。PG 支持部分唯一索引（`UNIQUE (...) WHERE deleted = 0`），是否需要额外约束/改为其他方案待确认。
- `/update-default-status` 未加 `@PreAuthorize`（`ErpAccountController.java:57-67`），且 `@Parameters` 声明 `status` 而实际参数是 `defaultStatus`（:59-64）；应使用哪个权限串、接口文档如何修正待确认。
- `/simple-list` 未加权限注解且方法名为 `getWarehouseSimpleList`（`ErpAccountController.java:87-93`，仓库复制痕迹）；是否允许所有登录用户访问待确认。
- 账户页未定义 `defineOptions({ name: ... })`（`$WEB/views/erp/finance/account/index.vue:1-21`），而菜单 `component_name=ErpAccount`（`$SQL:3637`）；keep-alive 名称一致性待运行时确认。

### 表 erp_finance_payment（付款单）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinancePaymentDO`（extends BaseDO）
- **来源**：DO `$ERP/dal/dataobject/finance/ErpFinancePaymentDO.java:18`；Mapper `$ERP/dal/mysql/finance/ErpFinancePaymentMapper.java:21`；Controller `$ERP/controller/admin/finance/ErpFinancePaymentController.java:45`；前端 `$WEB/views/erp/finance/payment/index.vue:25`、`$WEB/views/erp/finance/payment/data.ts:229`、`$WEB/api/erp/finance/payment/index.ts:44`
- **业务说明**：采购付款单主表；创建/更新/删除付款单时按明细 `(biz_id, biz_type)` 的 `SUM(payment_price)` 回写采购入库/退货的付款/退款金额；审核仅变更 `status`；付款账户仅为付款来源字段，明细校验仅要求供应商一致。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 | 否（主键） | 序列取号（`@TableId` 默认，序列 `erp_finance_payment_seq`） | 编号 | — | `ErpFinancePaymentDO.java:31-32` |
| 2 | no | no | String | varchar(32)（长度 TODO） | 未知（后端生成，建议 NOT NULL） | 未知 | 付款单号，`FKD + yyyyMMdd + 6 位自增` | — | `ErpFinancePaymentDO.java:36`；`ErpNoRedisDAO.java:70,80,86-94` |
| 3 | status | status | Integer | int2 | 未知（创建时服务端写入 10，建议 NOT NULL） | 未知 | 付款状态 | `ErpAuditStatus`：10 未审核 / 20 已审核；字典 `erp_audit_status` | `ErpFinancePaymentDO.java:42`；`ErpFinancePaymentServiceImpl.java:92-93`；`ErpFinancePaymentRespVO.java:30-32` |
| 4 | payment_time | paymentTime | LocalDateTime | timestamp | 否（`@NotNull`） | 未知 | 付款时间 | — | `ErpFinancePaymentDO.java:46`；`ErpFinancePaymentSaveReqVO.java:21-22` |
| 5 | finance_user_id | financeUserId | Long | int8 | 未知（无 `@NotNull`） | 未知 | 财务人员编号 | `AdminUserDO.id` | `ErpFinancePaymentDO.java:48-52` |
| 6 | supplier_id | supplierId | Long | int8 | 否（`@NotNull`） | 未知 | 供应商编号 | `ErpSupplierDO#getId()` | `ErpFinancePaymentDO.java:54-58`；`ErpFinancePaymentSaveReqVO.java:28-29` |
| 7 | account_id | accountId | Long | int8 NOT NULL | 否（`@NotNull`） | 未知 | 付款账户编号 | `ErpAccountDO#getId()` | `ErpFinancePaymentDO.java:60-64`；`ErpFinancePaymentSaveReqVO.java:32-33` |
| 8 | total_price | totalPrice | BigDecimal | numeric(24,6)（精度/单位 TODO） | 未知（服务端按明细求和写入） | 未知 | 合计价格；DO 注释“元”，实际由明细本次付款（明细注释“分”）求和 | — | `ErpFinancePaymentDO.java:66-69`；`ErpFinancePaymentServiceImpl.java:135-138` |
| 9 | discount_price | discountPrice | BigDecimal | numeric(24,6)（精度/单位 TODO） | 否（`@NotNull`） | 未知 | 优惠金额；DO 注释“元” | — | `ErpFinancePaymentDO.java:71-73`；`ErpFinancePaymentSaveReqVO.java:35-37` |
| 10 | payment_price | paymentPrice | BigDecimal | numeric(24,6)（精度/单位 TODO） | 未知（服务端计算写入） | 未知 | 实付金额；DO 注释“分”，公式 `paymentPrice = totalPrice - discountPrice`（单位矛盾见 TODO） | — | `ErpFinancePaymentDO.java:74-79`；`ErpFinancePaymentServiceImpl.java:137-138` |
| 11 | remark | remark | String | varchar(500)（长度 TODO） | 未知（无校验，建议允许 NULL） | 未知（建议 NULL） | 备注 | — | `ErpFinancePaymentDO.java:84` |

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 唯一索引（建议） | `erp_finance_payment(no)` | 创建时 `selectByNo(no)` 做单号唯一性校验（`ErpFinancePaymentServiceImpl.java:87-89`；`ErpFinancePaymentMapper.java:45-47`） |
| 普通索引（建议） | `erp_finance_payment(payment_time)` | 分页 `payment_time BETWEEN ?`（`ErpFinancePaymentMapper.java:24`） |
| 普通索引（建议） | `erp_finance_payment(supplier_id)` | 分页等值条件（`ErpFinancePaymentMapper.java:25`） |
| 普通索引（建议） | `erp_finance_payment(creator)` | 分页等值条件（`ErpFinancePaymentMapper.java:26`） |
| 普通索引（建议） | `erp_finance_payment(finance_user_id)` | 分页等值条件（`ErpFinancePaymentMapper.java:27`） |
| 普通索引（建议） | `erp_finance_payment(account_id)` | 分页等值条件（`ErpFinancePaymentMapper.java:28`） |
| 普通索引（建议） | `erp_finance_payment(status)` | 分页等值条件（`ErpFinancePaymentMapper.java:29`） |
| 主键已覆盖 | `erp_finance_payment(id)` | 分页 `ORDER BY id DESC`（`ErpFinancePaymentMapper.java:31`）由主键覆盖 |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:finance-payment:create | 创建付款单 | `ErpFinancePaymentController.java:61` | 723（`$SQL:3680`） |
| erp:finance-payment:update | 更新付款单 | `ErpFinancePaymentController.java:68` | 724（`$SQL:3681`） |
| erp:finance-payment:update-status | 审核/反审核付款单 | `ErpFinancePaymentController.java:76` | 727（`$SQL:3684`） |
| erp:finance-payment:delete | 删除付款单 | `ErpFinancePaymentController.java:86` | 725（`$SQL:3682`） |
| erp:finance-payment:query | 查询付款单详情、分页 | `ErpFinancePaymentController.java:95,108` | 722（`$SQL:3679`） |
| erp:finance-payment:export | 导出付款单 Excel | `ErpFinancePaymentController.java:116` | 726（`$SQL:3683`） |

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| erp_audit_status | 10 | 未审核 | `$SQL:1068`；`$WEB/views/erp/finance/payment/data.ts:306,396`；`ErpFinancePaymentRespVO.java:30-32`（已存在） |
| erp_audit_status | 20 | 已审核 | `$SQL:1069`；`$WEB/views/erp/finance/payment/data.ts:306,396`；`ErpFinancePaymentRespVO.java:30-32`（已存在） |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 付款单列表页（`$WEB/views/erp/finance/payment/index.vue`） | `erp/finance/payment/index`（菜单 721，`$SQL:3678`） | GET `/erp/finance-payment/page`、GET `/erp/finance-payment/get`、POST `/erp/finance-payment/create`、PUT `/erp/finance-payment/update`、PUT `/erp/finance-payment/update-status`、DELETE `/erp/finance-payment/delete`、GET `/erp/finance-payment/export-excel`（`$WEB/api/erp/finance/payment/index.ts:44-95`）；筛选/表单另用 GET `/erp/account/simple-list`（data.ts:125,296）、GET `/erp/supplier/simple-list`（data.ts:257）、GET `/system/user/simple-list`（data.ts:270,283） | 菜单 721 permission 为空；按钮 `erp:finance-payment:create`（index.vue:153）、`erp:finance-payment:export`（:160）、`erp:finance-payment:delete`（:169,215）、`erp:finance-payment:query`（:185）、`erp:finance-payment:update`（:192）、`erp:finance-payment:update-status`（:200） |
| 付款单表单弹窗（`$WEB/views/erp/finance/payment/modules/form.vue`） | 无独立菜单（index.vue:25 引入） | 同主表 create/update/get；新增默认账户 GET `/erp/account/simple-list`（form.vue:156）；明细选择 GET `/erp/purchase-in/page`（附加 `paymentEnable: true`，purchase-in-select.vue:35-39）、GET `/erp/purchase-return/page`（附加 `refundEnable: true`，sale-return-select.vue:35-39） | 继承列表页菜单 721 与按钮权限 |

#### TODO

- 公开 SQL 无 `erp_finance_payment` 建表 DDL：`varchar` 长度、允许空、默认值、现有索引均未知；`no` 建议 `varchar(32)`、`remark` 建议 `varchar(500)` 仅为建议。
- 金额单位矛盾：主表 `totalPrice/discountPrice` 注释“元”、`paymentPrice` 注释“分”（`ErpFinancePaymentDO.java:66-79`），RespVO 的 `paymentPrice` 又写“元”（`ErpFinancePaymentRespVO.java:64-66`），而 Service 用明细 `paymentPrice`（明细注释“分”）求和赋给 `totalPrice`（`ErpFinancePaymentServiceImpl.java:135-138`）；统一以元还是分为准、`numeric(24,6)` 精度均待确认。
- 前端有 `fileUrl` 上传字段（`$WEB/views/erp/finance/payment/data.ts:88-110`；`$WEB/api/erp/finance/payment/index.ts:18`；`modules/form.vue:27,37`），但后端 DO/RespVO/SaveReqVO 均无 `fileUrl`，按源码映射无对应列；是否需要新增 `file_url` 待确认。
- 分页入参 `financeUserId` 是 `String`（`ErpFinancePaymentPageReqVO.java:34`），DO 是 `Long`（`ErpFinancePaymentDO.java:52`）；绑定是否应改 `Long`、列类型是否为 `int8` 待确认。
- 审核接口未校验 `status` 必须是 `ErpAuditStatus` 的 10/20（`ErpFinancePaymentServiceImpl.java:141-157`），传任意整数会写入；是否需要 enum 校验或 DB CHECK 待确认。
- 明细未按业务单据去重：前端重复添加同一单据会直接 push（`payment/modules/item-form.vue:122-166`），后端也无唯一约束；是否允许同一 `(biz_type,biz_id)` 在多张付款单/同一付款单重复出现待确认。
- 前端 `accountId` 未标必填（`$WEB/views/erp/finance/payment/data.ts:117-129`），后端 SaveReqVO 为 `@NotNull`（`ErpFinancePaymentSaveReqVO.java:32-33`）；是否补前端必填校验待确认。

### 表 erp_finance_payment_item（付款项）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinancePaymentItemDO`（extends BaseDO）
- **来源**：DO `$ERP/dal/dataobject/finance/ErpFinancePaymentItemDO.java:17`；Mapper `$ERP/dal/mysql/finance/ErpFinancePaymentItemMapper.java:23`；Controller 无独立 Controller，随 `ErpFinancePaymentController.java:45`；前端 `$WEB/views/erp/finance/payment/data.ts:183`、`$WEB/views/erp/finance/payment/modules/item-form.vue:122`、`$WEB/api/erp/finance/payment/index.ts:30`
- **业务说明**：付款单明细；按采购入库/采购退货单据记录应付、已付、本次付款金额，并作为付款金额汇总与业务单据回写的来源。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 | 否（主键） | 序列取号（`@TableId` 默认，序列 `erp_finance_payment_item_seq`） | 付款项编号（DO 注释误写“入库项编号”，见 TODO） | — | `ErpFinancePaymentItemDO.java:27-31` |
| 2 | payment_id | paymentId | Long | int8 | 未知（后端回填，建议 NOT NULL） | 未知 | 付款单编号 | `ErpFinancePaymentDO#getId()` | `ErpFinancePaymentItemDO.java:32-37` |
| 3 | biz_type | bizType | Integer | int2 | 否（`@NotNull`） | 未知 | 业务类型 | `ErpBizTypeEnum`：11 采购入库 / 12 采购退货 | `ErpFinancePaymentItemDO.java:39-44`；`ErpFinancePaymentSaveReqVO.java:54-55` |
| 4 | biz_id | bizId | Long | int8 | 否（`@NotNull`） | 未知 | 业务编号 | 采购入库/采购退货单据 id（如 `ErpPurchaseInDO#getId()`、`ErpPurchaseReturnDO#getId()`） | `ErpFinancePaymentItemDO.java:45-50`；`ErpFinancePaymentSaveReqVO.java:58-59` |
| 5 | biz_no | bizNo | String | varchar(64)（长度 TODO） | 未知（后端回填，建议 NOT NULL） | 未知 | 业务单号 | 对应入库/退货单号（如 `ErpPurchaseInDO#getNo()`） | `ErpFinancePaymentItemDO.java:51-56`；`ErpFinancePaymentServiceImpl.java:166,170` |
| 6 | total_price | totalPrice | BigDecimal | numeric(24,6)（精度/单位 TODO） | 未知（后端回填） | 未知 | 应付金额；DO 注释“分”（与主表“元”矛盾） | — | `ErpFinancePaymentItemDO.java:58-61`；`ErpFinancePaymentServiceImpl.java:166,170` |
| 7 | paid_price | paidPrice | BigDecimal | numeric(24,6)（精度/单位 TODO） | 否（`@NotNull`） | 未知 | 已付金额；仅透传保存，不参与汇总/校验 | — | `ErpFinancePaymentItemDO.java:62-65`；`ErpFinancePaymentSaveReqVO.java:62-63` |
| 8 | payment_price | paymentPrice | BigDecimal | numeric(24,6)（精度/单位 TODO） | 否（`@NotNull`） | 未知 | 本次付款，单位注释“分”；主表 `totalPrice` 由该列 SUM 得到 | — | `ErpFinancePaymentItemDO.java:66-69`；`ErpFinancePaymentServiceImpl.java:135-138` |
| 9 | remark | remark | String | varchar(500)（长度 TODO） | 未知（无校验，建议允许 NULL） | 未知（建议 NULL） | 备注 | — | `ErpFinancePaymentItemDO.java:70-73` |

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 普通索引（建议） | `erp_finance_payment_item(payment_id)` | `selectListByPaymentId` / `selectListByPaymentIds`（`ErpFinancePaymentItemMapper.java:23-29`）；分页 LEFT JOIN 条件 `item.payment_id = payment.id`（`ErpFinancePaymentMapper.java:33`） |
| 复合索引（建议） | `erp_finance_payment_item(biz_id, biz_type)` | 业务金额汇总 `WHERE biz_id = ? AND biz_type = ?`（`ErpFinancePaymentItemMapper.java:31-42`） |
| 普通索引（建议） | `erp_finance_payment_item(biz_no)` | 分页按 `item.biz_no = ?` 过滤（`ErpFinancePaymentMapper.java:32-35`） |
| 唯一索引（建议，待业务确认） | `erp_finance_payment_item(payment_id, biz_type, biz_id)` | 防止同一付款单重复添加同一业务单据；源码未校验且前端不去重（`payment/modules/item-form.vue:122-166`），不能视为已确认约束 |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| （无独立权限串，随主表 Controller） | 付款项无独立接口，全部通过 `/erp/finance-payment/*` 读写 | `ErpFinancePaymentController.java:45,59-124` | —（随主表菜单 721 与按钮 722-727） |

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| （无） | — | — | `bizType` 使用 `ErpBizTypeEnum` 枚举，源码与前端均未走 dict_type；付款状态本地硬编码见 `payment/data.ts:434-440` |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 付款明细子表（`$WEB/views/erp/finance/payment/modules/item-form.vue`） | 无独立菜单（由 `payment/modules/form.vue:22,184` 引入） | 无直接 API；数据随父表单 POST `/erp/finance-payment/create`、PUT `/erp/finance-payment/update` 提交；子单据选择 GET `/erp/purchase-in/page`（`paymentEnable: true`，payment/modules/purchase-in-select.vue:35-39）、GET `/erp/purchase-return/page`（`refundEnable: true`，payment/modules/sale-return-select.vue:35-39） | 随付款单页面（菜单 721；`erp:finance-payment:*`） |

#### TODO

- 公开 SQL 无 `erp_finance_payment_item` 建表 DDL：允许空、默认值、现有索引均未知；金额 `numeric(24,6)` 精度与单位沿用主表 TODO。
- `id` 注释为“入库项编号”（`ErpFinancePaymentItemDO.java:27-29`），疑为从入库明细复制；字段含义确认（不影响列名）。
- `paidPrice` 仅透传保存，不参与任何计算或校验（`ErpFinancePaymentServiceImpl.java:159-175`；`ErpFinancePaymentSaveReqVO.java:62-63`）；它是历史快照还是应实时计算/校验待确认。
- 无 `(payment_id, biz_type, biz_id)` 唯一约束，前端也不去重；是否需要 DB 唯一键待业务确认。

### 表 erp_finance_receipt（收款单）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinanceReceiptDO`（extends BaseDO）
- **来源**：DO `$ERP/dal/dataobject/finance/ErpFinanceReceiptDO.java:18`；Mapper `$ERP/dal/mysql/finance/ErpFinanceReceiptMapper.java:21`；Controller `$ERP/controller/admin/finance/ErpFinanceReceiptController.java:45`；前端 `$WEB/views/erp/finance/receipt/index.vue:25`、`$WEB/views/erp/finance/receipt/data.ts:229`、`$WEB/api/erp/finance/receipt/index.ts:44`
- **业务说明**：销售收款单主表；创建/更新/删除收款单时按明细 `(biz_id, biz_type)` 的 `SUM(receipt_price)` 回写销售出库/退货的收款/退款金额；审核仅变更 `status`；收款账户仅为收款来源字段，明细校验仅要求客户一致。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 | 否（主键） | 序列取号（`@TableId` 默认，序列 `erp_finance_receipt_seq`） | 编号 | — | `ErpFinanceReceiptDO.java:31-32` |
| 2 | no | no | String | varchar(32)（长度 TODO） | 未知（后端生成，建议 NOT NULL） | 未知 | 收款单号，`SKD + yyyyMMdd + 6 位自增` | — | `ErpFinanceReceiptDO.java:36`；`ErpNoRedisDAO.java:74,80,86-94` |
| 3 | status | status | Integer | int2 | 未知（创建时服务端写入 10，建议 NOT NULL） | 未知 | 收款状态 | `ErpAuditStatus`：10 未审核 / 20 已审核；字典 `erp_audit_status` | `ErpFinanceReceiptDO.java:42`；`ErpFinanceReceiptServiceImpl.java:92-93`；`ErpFinanceReceiptRespVO.java:30-32` |
| 4 | receipt_time | receiptTime | LocalDateTime | timestamp | 否（`@NotNull`） | 未知 | 收款时间 | — | `ErpFinanceReceiptDO.java:46`；`ErpFinanceReceiptSaveReqVO.java:21-22` |
| 5 | finance_user_id | financeUserId | Long | int8 | 未知（无 `@NotNull`） | 未知 | 财务人员编号 | `AdminUserDO.id` | `ErpFinanceReceiptDO.java:48-52` |
| 6 | customer_id | customerId | Long | int8 | 否（`@NotNull`） | 未知 | 客户编号 | `ErpCustomerDO#getId()` | `ErpFinanceReceiptDO.java:54-58`；`ErpFinanceReceiptSaveReqVO.java:28-29` |
| 7 | account_id | accountId | Long | int8 NOT NULL | 否（`@NotNull`） | 未知 | 收款账户编号 | `ErpAccountDO#getId()` | `ErpFinanceReceiptDO.java:60-64`；`ErpFinanceReceiptSaveReqVO.java:32-33` |
| 8 | total_price | totalPrice | BigDecimal | numeric(24,6)（精度/单位 TODO） | 未知（服务端按明细求和写入） | 未知 | 合计价格；DO 注释“元”，实际由明细本次收款（明细注释“分”）求和 | — | `ErpFinanceReceiptDO.java:66-69`；`ErpFinanceReceiptServiceImpl.java:135-138` |
| 9 | discount_price | discountPrice | BigDecimal | numeric(24,6)（精度/单位 TODO） | 否（`@NotNull`） | 未知 | 优惠金额；DO 注释“元” | — | `ErpFinanceReceiptDO.java:71-73`；`ErpFinanceReceiptSaveReqVO.java:35-37` |
| 10 | receipt_price | receiptPrice | BigDecimal | numeric(24,6)（精度/单位 TODO） | 未知（服务端计算写入） | 未知 | 实收金额；DO 注释为“实付金额，单位：分”（疑复制痕迹），公式 `receiptPrice = totalPrice - discountPrice`（单位矛盾见 TODO） | — | `ErpFinanceReceiptDO.java:74-79`；`ErpFinanceReceiptServiceImpl.java:137-138` |
| 11 | remark | remark | String | varchar(500)（长度 TODO） | 未知（无校验，建议允许 NULL） | 未知（建议 NULL） | 备注 | — | `ErpFinanceReceiptDO.java:84` |

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 唯一索引（建议） | `erp_finance_receipt(no)` | 创建时 `selectByNo(no)` 做单号唯一性校验（`ErpFinanceReceiptServiceImpl.java:87-89`；`ErpFinanceReceiptMapper.java:45-47`） |
| 普通索引（建议） | `erp_finance_receipt(receipt_time)` | 分页 `receipt_time BETWEEN ?`（`ErpFinanceReceiptMapper.java:24`） |
| 普通索引（建议） | `erp_finance_receipt(customer_id)` | 分页等值条件（`ErpFinanceReceiptMapper.java:25`） |
| 普通索引（建议） | `erp_finance_receipt(creator)` | 分页等值条件（`ErpFinanceReceiptMapper.java:26`） |
| 普通索引（建议） | `erp_finance_receipt(finance_user_id)` | 分页等值条件（`ErpFinanceReceiptMapper.java:27`） |
| 普通索引（建议） | `erp_finance_receipt(account_id)` | 分页等值条件（`ErpFinanceReceiptMapper.java:28`） |
| 普通索引（建议） | `erp_finance_receipt(status)` | 分页等值条件（`ErpFinanceReceiptMapper.java:29`） |
| 主键已覆盖 | `erp_finance_receipt(id)` | 分页 `ORDER BY id DESC`（`ErpFinanceReceiptMapper.java:31`）由主键覆盖 |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:finance-receipt:create | 创建收款单 | `ErpFinanceReceiptController.java:61` | 730（`$SQL:3687`） |
| erp:finance-receipt:update | 更新收款单 | `ErpFinanceReceiptController.java:68` | 731（`$SQL:3688`） |
| erp:finance-receipt:update-status | 审核/反审核收款单 | `ErpFinanceReceiptController.java:76` | 734（`$SQL:3691`） |
| erp:finance-receipt:delete | 删除收款单 | `ErpFinanceReceiptController.java:86` | 732（`$SQL:3689`） |
| erp:finance-receipt:query | 查询收款单详情、分页 | `ErpFinanceReceiptController.java:95,108` | 729（`$SQL:3686`） |
| erp:finance-receipt:export | 导出收款单 Excel | `ErpFinanceReceiptController.java:116` | 733（`$SQL:3690`） |

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| erp_audit_status | 10 | 未审核 | `$SQL:1068`；`$WEB/views/erp/finance/receipt/data.ts:306,396`；`ErpFinanceReceiptRespVO.java:30-32`（已存在） |
| erp_audit_status | 20 | 已审核 | `$SQL:1069`；`$WEB/views/erp/finance/receipt/data.ts:306,396`；`ErpFinanceReceiptRespVO.java:30-32`（已存在） |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 收款单列表页（`$WEB/views/erp/finance/receipt/index.vue`） | `erp/finance/receipt/index`（菜单 728，`$SQL:3685`） | GET `/erp/finance-receipt/page`、GET `/erp/finance-receipt/get`、POST `/erp/finance-receipt/create`、PUT `/erp/finance-receipt/update`、PUT `/erp/finance-receipt/update-status`、DELETE `/erp/finance-receipt/delete`、GET `/erp/finance-receipt/export-excel`（`$WEB/api/erp/finance/receipt/index.ts:44-95`）；筛选/表单另用 GET `/erp/account/simple-list`（data.ts:125,296）、GET `/erp/customer/simple-list`（data.ts:257）、GET `/system/user/simple-list`（data.ts:270,283） | 菜单 728 permission 为空；按钮 `erp:finance-receipt:create`（index.vue:153）、`erp:finance-receipt:export`（:160）、`erp:finance-receipt:delete`（:169,215）、`erp:finance-receipt:query`（:185）、`erp:finance-receipt:update`（:192）、`erp:finance-receipt:update-status`（:200） |
| 收款单表单弹窗（`$WEB/views/erp/finance/receipt/modules/form.vue`） | 无独立菜单（index.vue:25 引入） | 同主表 create/update/get；新增默认账户 GET `/erp/account/simple-list`（form.vue:170）；明细选择 GET `/erp/sale-out/page`（附加 `receiptEnable: true`，sale-out-select.vue:35-39）、GET `/erp/sale-return/page`（附加 `refundEnable: true`，sale-return-select.vue:35-39） | 继承列表页菜单 728 与按钮权限 |

#### TODO

- 公开 SQL 无 `erp_finance_receipt` 建表 DDL：`varchar` 长度、允许空、默认值、现有索引均未知；`no` 建议 `varchar(32)`、`remark` 建议 `varchar(500)` 仅为建议。
- 金额单位矛盾：主表 `totalPrice/discountPrice` 注释“元”、`receiptPrice` 注释“分”（`ErpFinanceReceiptDO.java:66-79`），RespVO 的 `receiptPrice` 又写“元”（`ErpFinanceReceiptRespVO.java:64-66`），而 Service 用明细 `receiptPrice`（明细注释“分”）求和赋给 `totalPrice`（`ErpFinanceReceiptServiceImpl.java:135-138`）；统一以元还是分为准、`numeric(24,6)` 精度均待确认。
- 前端有 `fileUrl` 上传字段（`$WEB/views/erp/finance/receipt/data.ts:88-110`；`$WEB/api/erp/finance/receipt/index.ts:20-40`；`modules/form.vue:27,37`），但后端 DO/RespVO/SaveReqVO 均无 `fileUrl`，按源码映射无对应列；是否需要新增 `file_url` 待确认。
- 分页入参 `financeUserId` 是 `String`（`ErpFinanceReceiptPageReqVO.java:34`），DO 是 `Long`（`ErpFinanceReceiptDO.java:52`）；绑定是否应改 `Long`、列类型是否为 `int8` 待确认。
- 审核接口未校验 `status` 必须是 `ErpAuditStatus` 的 10/20（`ErpFinanceReceiptServiceImpl.java:141-157`），传任意整数会写入；是否需要 enum 校验或 DB CHECK 待确认。
- 明细未按业务单据去重：前端重复添加同一单据会直接 push（`receipt/modules/item-form.vue:122-166`），后端也无唯一约束；是否允许同一 `(biz_type,biz_id)` 在多张收款单/同一收款单重复出现待确认。
- 前端 `accountId` 未标必填（`$WEB/views/erp/finance/receipt/data.ts:117-129`），后端 SaveReqVO 为 `@NotNull`（`ErpFinanceReceiptSaveReqVO.java:32-33`）；是否补前端必填校验待确认。

### 表 erp_finance_receipt_item（收款项）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinanceReceiptItemDO`（extends BaseDO）
- **来源**：DO `$ERP/dal/dataobject/finance/ErpFinanceReceiptItemDO.java:17`；Mapper `$ERP/dal/mysql/finance/ErpFinanceReceiptItemMapper.java:23`；Controller 无独立 Controller，随 `ErpFinanceReceiptController.java:45`；前端 `$WEB/views/erp/finance/receipt/data.ts:183`、`$WEB/views/erp/finance/receipt/modules/item-form.vue:122`、`$WEB/api/erp/finance/receipt/index.ts:7`
- **业务说明**：收款单明细；按销售出库/销售退货单据记录应收、已收、本次收款金额，并作为收款金额汇总与业务单据回写的来源。

#### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 | 否（主键） | 序列取号（`@TableId` 默认，序列 `erp_finance_receipt_item_seq`） | 收款项编号（DO 注释误写“入库项编号”，见 TODO） | — | `ErpFinanceReceiptItemDO.java:27-31` |
| 2 | receipt_id | receiptId | Long | int8 | 未知（后端回填，建议 NOT NULL） | 未知 | 收款单编号 | `ErpFinanceReceiptDO#getId()` | `ErpFinanceReceiptItemDO.java:32-37` |
| 3 | biz_type | bizType | Integer | int2 | 否（`@NotNull`） | 未知 | 业务类型 | `ErpBizTypeEnum`：21 销售出库 / 22 销售退货 | `ErpFinanceReceiptItemDO.java:39-44`；`ErpFinanceReceiptSaveReqVO.java:54-55` |
| 4 | biz_id | bizId | Long | int8 | 否（`@NotNull`） | 未知 | 业务编号 | 销售出库/销售退货单据 id（如 `ErpSaleOutDO#getId()`、`ErpSaleReturnDO#getId()`） | `ErpFinanceReceiptItemDO.java:45-50`；`ErpFinanceReceiptSaveReqVO.java:58-59` |
| 5 | biz_no | bizNo | String | varchar(64)（长度 TODO） | 未知（后端回填，建议 NOT NULL） | 未知 | 业务单号 | 对应出库/退货单号（如 `ErpSaleOutDO#getNo()`） | `ErpFinanceReceiptItemDO.java:51-56`；`ErpFinanceReceiptServiceImpl.java:166,170` |
| 6 | total_price | totalPrice | BigDecimal | numeric(24,6)（精度/单位 TODO） | 未知（后端回填） | 未知 | 应收金额；DO 注释“分”（与主表“元”矛盾） | — | `ErpFinanceReceiptItemDO.java:58-61`；`ErpFinanceReceiptServiceImpl.java:166,170` |
| 7 | receipted_price | receiptedPrice | BigDecimal | numeric(24,6)（精度/单位 TODO） | 否（`@NotNull`） | 未知 | 已收金额；仅透传保存，不参与汇总/校验 | — | `ErpFinanceReceiptItemDO.java:62-65`；`ErpFinanceReceiptSaveReqVO.java:62-63` |
| 8 | receipt_price | receiptPrice | BigDecimal | numeric(24,6)（精度/单位 TODO） | 否（`@NotNull`） | 未知 | 本次收款，单位注释“分”；主表 `totalPrice` 由该列 SUM 得到 | — | `ErpFinanceReceiptItemDO.java:66-69`；`ErpFinanceReceiptServiceImpl.java:135-138` |
| 9 | remark | remark | String | varchar(500)（长度 TODO） | 未知（无校验，建议允许 NULL） | 未知（建议 NULL） | 备注 | — | `ErpFinanceReceiptItemDO.java:70-73` |

#### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 普通索引（建议） | `erp_finance_receipt_item(receipt_id)` | `selectListByReceiptId` / `selectListByReceiptIds`（`ErpFinanceReceiptItemMapper.java:23-29`）；分页 LEFT JOIN 条件 `item.receipt_id = receipt.id`（`ErpFinanceReceiptMapper.java:33`） |
| 复合索引（建议） | `erp_finance_receipt_item(biz_id, biz_type)` | 业务金额汇总 `WHERE biz_id = ? AND biz_type = ?`（`ErpFinanceReceiptItemMapper.java:31-42`） |
| 普通索引（建议） | `erp_finance_receipt_item(biz_no)` | 分页按 `item.biz_no = ?` 过滤（`ErpFinanceReceiptMapper.java:32-35`） |
| 唯一索引（建议，待业务确认） | `erp_finance_receipt_item(receipt_id, biz_type, biz_id)` | 防止同一收款单重复添加同一业务单据；源码未校验且前端不去重（`receipt/modules/item-form.vue:122-166`），不能视为已确认约束 |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| （无独立权限串，随主表 Controller） | 收款项无独立接口，全部通过 `/erp/finance-receipt/*` 读写 | `ErpFinanceReceiptController.java:45,59-124` | —（随主表菜单 728 与按钮 729-734） |

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| （无） | — | — | `bizType` 使用 `ErpBizTypeEnum` 枚举，源码与前端均未走 dict_type；收款状态本地硬编码见 `receipt/data.ts:434-440` |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 收款明细子表（`$WEB/views/erp/finance/receipt/modules/item-form.vue`） | 无独立菜单（由 `receipt/modules/form.vue:22,198` 引入） | 无直接 API；数据随父表单 POST `/erp/finance-receipt/create`、PUT `/erp/finance-receipt/update` 提交；子单据选择 GET `/erp/sale-out/page`（`receiptEnable: true`，receipt/modules/sale-out-select.vue:35-39）、GET `/erp/sale-return/page`（`refundEnable: true`，receipt/modules/sale-return-select.vue:35-39） | 随收款单页面（菜单 728；`erp:finance-receipt:*`） |

#### TODO

- 公开 SQL 无 `erp_finance_receipt_item` 建表 DDL：允许空、默认值、现有索引均未知；金额 `numeric(24,6)` 精度与单位沿用主表 TODO。
- `id` 注释为“入库项编号”（`ErpFinanceReceiptItemDO.java:27-29`），疑为从入库明细复制；字段含义确认（不影响列名）。
- `receiptedPrice` 仅透传保存，不参与任何计算或校验（`ErpFinanceReceiptServiceImpl.java:159-175`；`ErpFinanceReceiptSaveReqVO.java:62-63`）；它是历史快照还是应实时计算/校验待确认。
- 无 `(receipt_id, biz_type, biz_id)` 唯一约束，前端也不去重；是否需要 DB 唯一键待业务确认。

## §2.6 首页与统计

公共字段见 schema map §0（create_time / update_time / creator / updater / deleted）。

本域无自有表、无 DO（源码中不存在属于本域的 `@TableName`）；统计接口以只读 SQL 聚合销售/采购单据表，因此本片段以「统计查询」小节盘点依赖表/列与首页卡片数据来源。

> 说明：任务给定的 grep 关键字 `erp/homestats` 在公开 SQL 中无命中；实际菜单为 `path='home'`、`component='erp/home/index.vue'`（`backend/sql/postgresql/ruoyi-vue-pro.sql:3693`，菜单 id=736，parent_id=597）。

### 统计查询（本域无自有表）

- **DO**：无（本域无 DO，无 `@TableName`，无 `extends BaseDO`）
- **来源**：
  - Controller：`_ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/controller/admin/statistics/ErpPurchaseStatisticsController.java:36-67`；`.../ErpSaleStatisticsController.java:36-67`
  - Service：`_ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/service/statistics/ErpPurchaseStatisticsServiceImpl.java:22-24`；`.../ErpSaleStatisticsServiceImpl.java:22-24`
  - Mapper：`_ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/dal/mysql/statistics/ErpPurchaseStatisticsMapper.java:17-18`；`.../ErpSaleStatisticsMapper.java:17-18`
  - XML：`_ref/ruoyi-vue-pro/yudao-module-erp/src/main/resources/mapper/statistics/ErpPurchaseStatisticsMapper.xml:5-30`；`.../ErpSaleStatisticsMapper.xml:5-30`
  - 前端：`frontend/apps/web-antd/src/views/erp/home/index.vue:24-34,49-63`；`.../views/erp/home/modules/time-summary-chart.vue:109-117,148-150`
- **业务说明**：ERP 首页展示今日/昨日/本月/今年的销售与采购金额卡片，以及最近 N 个月（默认 6）的销售/采购金额折线图；金额 = 出库/入库金额 − 退货金额，无统计落表。

#### 依赖表字段（仅列统计查询实际使用的列）

> 4 张依赖表的生产建表 DDL 未收录于 `backend/sql/postgresql/ruoyi-vue-pro.sql`（grep `erp_purchase_in` / `erp_sale_out` 无命中），故“允许空/默认”默认记“未知”；例外是 `erp_purchase_in`，仓库内的转换器测试夹具含其完整 CREATE TABLE（`_ref/ruoyi-vue-pro/sql/tools/test_convertor.py:164-192`），仅用于交叉印证（不作为建表依据），仍需以生产 DDL 复核（见该表小节）。PostgreSQL 类型按 DO Java 类型推断。金额精度统一 `numeric(24,6)` 并标 TODO。`deleted` 为 BaseDO 公共字段（见 schema map §0），4 张表的 WHERE 均含 `deleted = 0`（各 XML:16、27），下表不再重复。租户列：官方上游 DDL 的 ERP 单据表含 `tenant_id`（`erp_purchase_in` 样例见 `test_convertor.py:188`），但本项目目标 schema 按 D-003 关闭租户、**不建 `tenant_id`**；XML 的 tenant 条件在 `<if>` 内，租户关闭后 `TenantContextHolder.getTenantId()` 为 null，运行时不拼接该条件。

#### erp_purchase_in（采购入库单，依赖表）

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | total_price | totalPrice | BigDecimal | numeric(24,6)（TODO 精度） | 否（NOT NULL） | 无 | 最终合计金额，作为采购入库金额 SUM | 无 | `ErpPurchaseInDO.java:82`；`ErpPurchaseStatisticsMapper.xml:7`；`test_convertor.py:174` |
| 2 | in_time | inTime | LocalDateTime | timestamp | 否（NOT NULL） | 无 | 入库时间，统计时间范围条件 | 无 | `ErpPurchaseInDO.java:58`；`ErpPurchaseStatisticsMapper.xml:9-12`；`test_convertor.py:170` |
| 3 | status | status | Integer | int2 | 否（NOT NULL） | 无 | 审核状态，仅统计已审核 | ErpAuditStatus.APPROVE(20, "已审核")，`ErpAuditStatus.java:21` | `ErpPurchaseInDO.java:42`；`ErpPurchaseStatisticsMapper.xml:17`；`test_convertor.py:167` |

> 参考：`_ref/ruoyi-vue-pro/sql/tools/test_convertor.py:164-192` 的转换器测试夹具含该表完整 CREATE TABLE（测试样例，非生产 DDL，仍需以生产 DDL 复核）；除上表 NOT NULL 信息外，夹具还给出既有唯一索引 `no`（`:190`）与普通索引 `idx_order_id`（`:191`），与统计索引建议不冲突。

#### erp_purchase_return（采购退货单，依赖表）

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | total_price | totalPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 最终合计金额，作为采购退货金额 SUM | 无 | `ErpPurchaseReturnDO.java:82`；`ErpPurchaseStatisticsMapper.xml:18` |
| 2 | return_time | returnTime | LocalDateTime | timestamp | 未知 | 未知 | 退货时间，统计时间范围条件 | 无 | `ErpPurchaseReturnDO.java:58`；`ErpPurchaseStatisticsMapper.xml:20-23` |
| 3 | status | status | Integer | int2 | 未知 | 未知 | 审核状态，仅统计已审核 | ErpAuditStatus.APPROVE(20, "已审核")，`ErpAuditStatus.java:21` | `ErpPurchaseReturnDO.java:42`；`ErpPurchaseStatisticsMapper.xml:28` |

#### erp_sale_out（销售出库单，依赖表）

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | total_price | totalPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 最终合计金额，作为销售出库金额 SUM | 无 | `ErpSaleOutDO.java:88`；`ErpSaleStatisticsMapper.xml:7` |
| 2 | out_time | outTime | LocalDateTime | timestamp | 未知 | 未知 | 出库时间，统计时间范围条件 | 无 | `ErpSaleOutDO.java:64`；`ErpSaleStatisticsMapper.xml:9-12` |
| 3 | status | status | Integer | int2 | 未知 | 未知 | 审核状态，仅统计已审核 | ErpAuditStatus.APPROVE(20, "已审核")，`ErpAuditStatus.java:21` | `ErpSaleOutDO.java:42`；`ErpSaleStatisticsMapper.xml:17` |

#### erp_sale_return（销售退货单，依赖表）

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | total_price | totalPrice | BigDecimal | numeric(24,6)（TODO 精度） | 未知 | 未知 | 最终合计金额，作为销售退货金额 SUM | 无 | `ErpSaleReturnDO.java:88`；`ErpSaleStatisticsMapper.xml:18` |
| 2 | return_time | returnTime | LocalDateTime | timestamp | 未知 | 未知 | 退货时间，统计时间范围条件 | 无 | `ErpSaleReturnDO.java:64`；`ErpSaleStatisticsMapper.xml:20-23` |
| 3 | status | status | Integer | int2 | 未知 | 未知 | 审核状态，仅统计已审核 | ErpAuditStatus.APPROVE(20, "已审核")，`ErpAuditStatus.java:21` | `ErpSaleReturnDO.java:42`；`ErpSaleStatisticsMapper.xml:28` |

#### 索引/唯一键建议

> 以下 4 张表属于采购/销售域，本域只读；建议需与对应域片段合并去重（采购/销售片段已给出 `in_time`/`return_time`/`out_time`/`status` 单列索引，应改为联合索引替换而非叠加）。依据为统计 SQL 的条件：`deleted = 0`、`status = 20` 等值 + 业务时间范围；`deleted = 0` 选择性低，不放在联合索引首列（可按需做 `WHERE deleted = 0` 部分索引）。`tenant_id` 条件在 `<if>` 内，按 D-003 租户关闭后恒不拼接，目标 schema 也不建该列，故**不作为索引列**。末列 `total_price` 仅用于覆盖 SUM，不参与过滤。

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 普通索引（建议，与采购域单列索引合并为联合索引） | erp_purchase_in (status, in_time, total_price) | `status = 20` 等值 + `in_time >= ?` / `in_time < ?`，`total_price` 覆盖 SUM：`ErpPurchaseStatisticsMapper.xml:9-17`；对应域 `erp-purchase.md:246-247` |
| 普通索引（建议，与采购域单列索引合并为联合索引） | erp_purchase_return (status, return_time, total_price) | `status = 20` 等值 + `return_time` 范围，`total_price` 覆盖 SUM：`ErpPurchaseStatisticsMapper.xml:20-28`；对应域 `erp-purchase.md:377-378` |
| 普通索引（建议，与销售域单列索引合并为联合索引） | erp_sale_out (status, out_time, total_price) | `status = 20` 等值 + `out_time >= ?` / `out_time < ?`，`total_price` 覆盖 SUM：`ErpSaleStatisticsMapper.xml:9-17`；对应域 `erp-sale.md:262-263` |
| 普通索引（建议，与销售域单列索引合并为联合索引） | erp_sale_return (status, return_time, total_price) | `status = 20` 等值 + `return_time` 范围，`total_price` 覆盖 SUM：`ErpSaleStatisticsMapper.xml:20-28`；对应域 `erp-sale.md:398-399` |

#### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:statistics:query | 销售/采购 4 个统计接口查询；同时是 ERP 首页菜单权限 | `ErpSaleStatisticsController.java:38,55`；`ErpPurchaseStatisticsController.java:38,55`；`backend/sql/postgresql/ruoyi-vue-pro.sql:3693` | 736（name=ERP 首页，type=2，parent_id=597，path=home，component=erp/home/index.vue） |

#### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| （无） | — | — | 本域后端与前端均未使用 dict_type（`DICT_TYPE` / `getDictLabel` 均无命中） |

#### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| ERP 首页（`frontend/apps/web-antd/src/views/erp/home/index.vue`） | erp/home/index.vue（可命中 `import.meta.glob("../views/**/*.vue")`） | GET `/erp/sale-statistics/summary`；GET `/erp/purchase-statistics/summary`（`api/erp/statistics/sale/index.ts:20-24`、`.../purchase/index.ts:20-24`） | erp:statistics:query（菜单 736） |
| 概览卡片（`views/erp/home/modules/summary-card.vue`） | 无独立菜单（`index.vue:14,49-52` 引入） | 无直接请求，数据由父组件 props 传入 | 随父页面 |
| 时段折线图（`views/erp/home/modules/time-summary-chart.vue`） | 无独立菜单（`index.vue:15,58-62` 引入） | GET `/erp/sale-statistics/summary`；GET `/erp/sale-statistics/time-summary`；GET `/erp/purchase-statistics/summary`；GET `/erp/purchase-statistics/time-summary`（`time-summary-chart.vue:31-43`） | 随父页面 |

#### 首页卡片数据来源（统计口径）

| 卡片/图表 | 展示字段 | API | 统计口径（时间范围 / 计算） | 来源 file:line |
|---|---|---|---|---|
| 今日销售 / 今日采购 | saleSummary.todayPrice / purchaseSummary.todayPrice | GET `/erp/sale-statistics/summary`、GET `/erp/purchase-statistics/summary` | 今日 00:00 起、无上界：销售 `SUM(erp_sale_out.total_price) − SUM(erp_sale_return.total_price)`；采购 `SUM(erp_purchase_in.total_price) − SUM(erp_purchase_return.total_price)`；均过滤 `status=20` | `index.vue:27-30`；`summary-card.vue:38-42`；`ErpSaleStatisticsController.java:40,45-48`；`ErpPurchaseStatisticsController.java:40,45-48`；`ErpSaleStatisticsMapper.xml:7-28` |
| 昨日销售 / 昨日采购 | saleSummary.yesterdayPrice / purchaseSummary.yesterdayPrice | 同上 | 左闭右开 `[昨天 00:00, 今天 00:00)`（Controller 传 `endTime=today`） | `summary-card.vue:44-48`；`ErpSaleStatisticsController.java:41,46`；`ErpPurchaseStatisticsController.java:41,46` |
| 本月销售 / 本月采购 | saleSummary.monthPrice / purchaseSummary.monthPrice | 同上 | 本月 1 日 00:00 起、无上界 | `summary-card.vue:51-55`；`ErpSaleStatisticsController.java:42,47`；`ErpPurchaseStatisticsController.java:42,47` |
| 今年销售 / 今年采购 | saleSummary.yearPrice / purchaseSummary.yearPrice | 同上 | 本年 1 月 1 日 00:00 起、无上界 | `summary-card.vue:58-62`；`ErpSaleStatisticsController.java:43,48`；`ErpPurchaseStatisticsController.java:43,48` |
| 近 N 个月折线图 | time（`yyyy-MM`）/ price | GET `/erp/sale-statistics/time-summary`、GET `/erp/purchase-statistics/time-summary` | `count` 默认 6（前端不传）；逐月 `[月初 00:00, 月末 23:59:59.999999999)`，SQL 用 `< endTime`；月份升序 | `time-summary-chart.vue:109-117,127-140`；`ErpSaleStatisticsController.java:54-64`；`ErpPurchaseStatisticsController.java:54-64`；`LocalDateTimeUtils.java:639-641,660-662` |

#### TODO

- 4 张依赖表的生产建表 DDL 未收录于公开 SQL（grep 无命中），“允许空/默认/既有索引”默认无法确认；仅 `erp_purchase_in` 有转换器测试夹具可参考（`test_convertor.py:164-192`，见上文），仍以生产 DDL 复核；`total_price` 的 `numeric(24,6)` 精度为 TODO，需以真实 DDL 或财务口径核对。
- `tenant_id`：按 D-003 已确认——租户关闭，ERP 表不含 `tenant_id`；XML 条件在 `<if>` 内，`TenantContextHolder.getTenantId()` 为 null 时恒不拼接，与目标 schema 一致。官方上游 DDL 曾有该列（`test_convertor.py:188`），本项目不建。
- XML 的租户条件使用 `${...}` 文本替换而非 `#{}` 预编译（`ErpPurchaseStatisticsMapper.xml:14,25`、`ErpSaleStatisticsMapper.xml:14,25`）；安全性/设计意图待确认。
- `time-summary` 的 `endTime` 为当月最后一纳秒（`LocalDateTimeUtils.java:660-662`），SQL 用 `< #{endTime}`，该纳秒区间记录不计入；是否为预期待确认。
- `count` 无 `@Min/@Max` 校验，传 0 或负数时返回空列表（`ErpSaleStatisticsController.java:57-59`、`ErpPurchaseStatisticsController.java:57-59`）；前端 API 也未暴露 `count`，是否预期待确认。
- 前端金额以 `decimals=0` 四舍五入并加千分位展示（`count-to-animator.vue:25-38,101-120`），后端 `BigDecimal` 的分位被舍去；是否符合财务展示要求待确认。
- 上述 4 条依赖表索引仅为跨域建议，需与采购/销售域片段合并去重；本域不建表、不改表。
- 首页与两个图表重复请求 summary（`index.vue:27-30` + `time-summary-chart.vue:31-43`，合计 6 次请求），且 `type` 变化不重新取数（`time-summary-chart.vue:148-150` 仅 `onMounted`）；是否后续优化待确认（不影响 schema）。
- 任务给定的 `erp/homestats` 在公开 SQL 无命中；实际目标菜单为 id=736、`path=home`、`component=erp/home/index.vue`（`backend/sql/postgresql/ruoyi-vue-pro.sql:3693`，父菜单 597），需确认是否即目标菜单。

#### 校验记录

- issue 1（blocker，tenant_id 索引）：**fixed** — 已核实 `docs/decision-log.md:31-32`（D-003：ERP 表不含 `tenant_id`，条件恒为 false）与 XML `<if>` 条件（`ErpPurchaseStatisticsMapper.xml:13-15,24-26`、`ErpSaleStatisticsMapper.xml:13-15,24-26`）。4 条索引建议首列已删除 `tenant_id`，改为 `(status, 业务时间, total_price)` 并与采购/销售域单列索引合并去重；依赖表字段节已区分“上游 DDL 曾有 / 本项目不建”，原 tenant_id TODO 已按 D-003 关闭。
- issue 2（minor，erp_purchase_in 夹具）：**fixed** — 已核实 `_ref/ruoyi-vue-pro/sql/tools/test_convertor.py:164-192` 夹具；补充 `status`/`in_time`/`total_price` 的 NOT NULL、既有 `UNIQUE no` 与 `idx_order_id`，并注明为转换器测试样例、仍需以生产 DDL 复核。

## §A 权限串总表（112 个）

| 权限串 | 用途 | 源码位置 | 菜单 id | 域 |
|---|---|---|---|---|
| `erp:product:create` | 创建产品 | `ErpProductController.java:43` | 601（type=3，parent_id=599，`SQL:3558`） | 产品 |
| `erp:product:update` | 更新产品 | `ErpProductController.java:50` | 602（type=3，parent_id=599，`SQL:3559`） | 产品 |
| `erp:product:delete` | 删除产品 | `ErpProductController.java:59` | 603（type=3，parent_id=599，`SQL:3560`） | 产品 |
| `erp:product:query` | 获得产品 / 产品分页 | `ErpProductController.java:68,76` | 600（type=3，parent_id=599，`SQL:3557`） | 产品 |
| `erp:product:export` | 导出产品 Excel | `ErpProductController.java:94` | 604（type=3，parent_id=599，`SQL:3561`） | 产品 |
| `erp:product-category:create` | 创建产品分类 | `ErpProductCategoryController.java:41` | 607（type=3，parent_id=605，`SQL:3564`） | 产品 |
| `erp:product-category:update` | 更新产品分类 | `ErpProductCategoryController.java:48` | 608（type=3，parent_id=605，`SQL:3565`） | 产品 |
| `erp:product-category:delete` | 删除产品分类 | `ErpProductCategoryController.java:57` | 609（type=3，parent_id=605，`SQL:3566`） | 产品 |
| `erp:product-category:query` | 获得产品分类 / 产品分类列表 | `ErpProductCategoryController.java:66,74` | 606（type=3，parent_id=605，`SQL:3563`） | 产品 |
| `erp:product-category:export` | 导出产品分类 Excel | `ErpProductCategoryController.java:91` | 610（type=3，parent_id=605，`SQL:3567`） | 产品 |
| `erp:product-unit:create` | 创建产品单位 | `ErpProductUnitController.java:43` | 613（type=3，parent_id=611，`SQL:3570`） | 产品 |
| `erp:product-unit:update` | 更新产品单位 | `ErpProductUnitController.java:50` | 614（type=3，parent_id=611，`SQL:3571`） | 产品 |
| `erp:product-unit:delete` | 删除产品单位 | `ErpProductUnitController.java:59` | 615（type=3，parent_id=611，`SQL:3572`） | 产品 |
| `erp:product-unit:query` | 获得产品单位 / 产品单位分页 | `ErpProductUnitController.java:68,76` | 612（type=3，parent_id=611，`SQL:3569`） | 产品 |
| `erp:product-unit:export` | 导出产品单位 Excel | `ErpProductUnitController.java:91` | 616（type=3，parent_id=611，`SQL:3573`） | 产品 |
| `erp:supplier:create` | 创建供应商 | `ErpSupplierController.java:43` | 639（type=3，parent_id=637，`SQL:3596`） | 采购 |
| `erp:supplier:update` | 更新供应商 | `ErpSupplierController.java:50` | 640（type=3，parent_id=637，`SQL:3597`） | 采购 |
| `erp:supplier:delete` | 删除供应商（单 id） | `ErpSupplierController.java:59` | 641（type=3，parent_id=637，`SQL:3598`） | 采购 |
| `erp:supplier:query` | 获得供应商 / 供应商分页 | `ErpSupplierController.java:68,76` | 638（type=3，parent_id=637，`SQL:3595`） | 采购 |
| `erp:supplier:export` | 导出供应商 Excel | `ErpSupplierController.java:91` | 642（type=3，parent_id=637，`SQL:3599`） | 采购 |
| `erp:purchase-order:create` | 创建采购订单 | `ErpPurchaseOrderController.java:64` | 702（type=3，parent_id=700，`SQL:3659`） | 采购 |
| `erp:purchase-order:update` | 更新采购订单 | `ErpPurchaseOrderController.java:71` | 703（type=3，parent_id=700，`SQL:3660`） | 采购 |
| `erp:purchase-order:update-status` | 更新采购订单状态（审核/反审核） | `ErpPurchaseOrderController.java:79` | 706（type=3，parent_id=700，`SQL:3663`） | 采购 |
| `erp:purchase-order:delete` | 删除采购订单 | `ErpPurchaseOrderController.java:89` | 704（type=3，parent_id=700，`SQL:3661`） | 采购 |
| `erp:purchase-order:query` | 获得采购订单 / 分页 | `ErpPurchaseOrderController.java:98,118` | 701（type=3，parent_id=700，`SQL:3658`） | 采购 |
| `erp:purchase-order:export` | 导出采购订单 Excel | `ErpPurchaseOrderController.java:126` | 705（type=3，parent_id=700，`SQL:3662`） | 采购 |
| `erp:purchase-in:create` | 创建采购入库 | `ErpPurchaseInController.java:65` | 709（type=3，parent_id=707，`SQL:3666`） | 采购 |
| `erp:purchase-in:update` | 更新采购入库 | `ErpPurchaseInController.java:72` | 710（type=3，parent_id=707，`SQL:3667`） | 采购 |
| `erp:purchase-in:update-status` | 更新采购入库状态（审核/反审核） | `ErpPurchaseInController.java:80` | 713（type=3，parent_id=707，`SQL:3670`） | 采购 |
| `erp:purchase-in:delete` | 删除采购入库 | `ErpPurchaseInController.java:90` | 711（type=3，parent_id=707，`SQL:3668`） | 采购 |
| `erp:purchase-in:query` | 获得采购入库 / 分页 | `ErpPurchaseInController.java:99,119` | 708（type=3，parent_id=707，`SQL:3665`） | 采购 |
| `erp:purchase-in:export` | 导出采购入库 Excel | `ErpPurchaseInController.java:127` | 712（type=3，parent_id=707，`SQL:3669`） | 采购 |
| `erp:purchase-return:create` | 创建采购退货 | `ErpPurchaseReturnController.java:65` | 716（type=3，parent_id=714，`SQL:3673`） | 采购 |
| `erp:purchase-return:update` | 更新采购退货 | `ErpPurchaseReturnController.java:72` | 717（type=3，parent_id=714，`SQL:3674`） | 采购 |
| `erp:purchase-return:update-status` | 更新采购退货状态（审核/反审核） | `ErpPurchaseReturnController.java:80` | 720（type=3，parent_id=714，`SQL:3677`） | 采购 |
| `erp:purchase-return:delete` | 删除采购退货 | `ErpPurchaseReturnController.java:90` | 718（type=3，parent_id=714，`SQL:3675`） | 采购 |
| `erp:purchase-return:query` | 获得采购退货 / 分页 | `ErpPurchaseReturnController.java:99,119` | 715（type=3，parent_id=714，`SQL:3672`） | 采购 |
| `erp:purchase-return:export` | 导出采购退货 Excel | `ErpPurchaseReturnController.java:127` | 719（type=3，parent_id=714，`SQL:3676`） | 采购 |
| `erp:customer:query` | 客户分页、详情 | `CTRL/ErpCustomerController.java:68,76` | 653 | 销售 |
| `erp:customer:create` | 创建客户 | `CTRL/ErpCustomerController.java:43` | 654 | 销售 |
| `erp:customer:update` | 更新客户 | `CTRL/ErpCustomerController.java:50` | 655 | 销售 |
| `erp:customer:delete` | 删除客户 | `CTRL/ErpCustomerController.java:59` | 656 | 销售 |
| `erp:customer:export` | 导出客户 Excel | `CTRL/ErpCustomerController.java:91` | 657 | 销售 |
| `erp:sale-order:query` | 销售订单分页、详情 | `CTRL/ErpSaleOrderController.java:98,118` | 673 | 销售 |
| `erp:sale-order:create` | 创建销售订单 | `CTRL/ErpSaleOrderController.java:64` | 674 | 销售 |
| `erp:sale-order:update` | 更新销售订单 | `CTRL/ErpSaleOrderController.java:71` | 675 | 销售 |
| `erp:sale-order:delete` | 删除销售订单（`ids` 批量） | `CTRL/ErpSaleOrderController.java:89` | 676 | 销售 |
| `erp:sale-order:export` | 导出销售订单 Excel | `CTRL/ErpSaleOrderController.java:126` | 677 | 销售 |
| `erp:sale-order:update-status` | 审核/反审核 | `CTRL/ErpSaleOrderController.java:79` | 678 | 销售 |
| `erp:sale-out:query` | 销售出库分页、详情 | `CTRL/ErpSaleOutController.java:99,119` | 687 | 销售 |
| `erp:sale-out:create` | 创建销售出库 | `CTRL/ErpSaleOutController.java:65` | 688 | 销售 |
| `erp:sale-out:update` | 更新销售出库 | `CTRL/ErpSaleOutController.java:72` | 689 | 销售 |
| `erp:sale-out:delete` | 删除销售出库（`ids` 批量） | `CTRL/ErpSaleOutController.java:90` | 690 | 销售 |
| `erp:sale-out:export` | 导出销售出库 Excel | `CTRL/ErpSaleOutController.java:127` | 691 | 销售 |
| `erp:sale-out:update-status` | 审核/反审核（同时触发库存扣减/回补） | `CTRL/ErpSaleOutController.java:80` | 692 | 销售 |
| `erp:sale-return:query` | 销售退货分页、详情 | `CTRL/ErpSaleReturnController.java:99,119` | 694 | 销售 |
| `erp:sale-return:create` | 创建销售退货 | `CTRL/ErpSaleReturnController.java:65` | 695 | 销售 |
| `erp:sale-return:update` | 更新销售退货 | `CTRL/ErpSaleReturnController.java:72` | 696 | 销售 |
| `erp:sale-return:delete` | 删除销售退货（`ids` 批量） | `CTRL/ErpSaleReturnController.java:90` | 697 | 销售 |
| `erp:sale-return:export` | 导出销售退货 Excel | `CTRL/ErpSaleReturnController.java:127` | 698 | 销售 |
| `erp:sale-return:update-status` | 审核/反审核（同时触发退货入库/回滚） | `CTRL/ErpSaleReturnController.java:80` | 699 | 销售 |
| `erp:warehouse:create` | 创建仓库 | `ErpWarehouseController.java:44` | 620（type=3，parent_id=618，`SQL:3577`） | 库存 |
| `erp:warehouse:update` | 更新仓库 | `ErpWarehouseController.java:51` | 621（type=3，parent_id=618，`SQL:3578`） | 库存 |
| `erp:warehouse:delete` | 删除仓库 | `ErpWarehouseController.java:72` | 622（type=3，parent_id=618，`SQL:3579`） | 库存 |
| `erp:warehouse:query` | 获得仓库 / 仓库分页 | `ErpWarehouseController.java:81,89` | 619（type=3，parent_id=618，`SQL:3576`） | 库存 |
| `erp:warehouse:export` | 导出仓库 Excel | `ErpWarehouseController.java:105` | 623（type=3，parent_id=618，`SQL:3580`） | 库存 |
| `erp:stock:query` | 获得产品库存 / 产品库存分页 | `ErpStockController.java:62,79` | 625（type=3，parent_id=624，`SQL:3582`） | 库存 |
| `erp:stock:export` | 导出产品库存 Excel | `ErpStockController.java:87` | 626（type=3，parent_id=624，`SQL:3583`） | 库存 |
| `erp:stock-record:query` | 获得产品库存明细 / 明细分页 | `ErpStockRecordController.java:61,69` | 628（type=3，parent_id=627，`SQL:3585`） | 库存 |
| `erp:stock-record:export` | 导出产品库存明细 Excel | `ErpStockRecordController.java:77` | 629（type=3，parent_id=627，`SQL:3586`） | 库存 |
| `erp:stock-in:create` | 创建其它入库单 | `ErpStockInController.java:65` | 632（type=3，parent_id=630，`SQL:3589`） | 库存 |
| `erp:stock-in:update` | 更新其它入库单 | `ErpStockInController.java:72` | 633（type=3，parent_id=630，`SQL:3590`） | 库存 |
| `erp:stock-in:update-status` | 更新其它入库单状态（审核/反审核） | `ErpStockInController.java:80` | 643（type=3，parent_id=630，`SQL:3600`） | 库存 |
| `erp:stock-in:delete` | 删除其它入库单 | `ErpStockInController.java:90` | 634（type=3，parent_id=630，`SQL:3591`） | 库存 |
| `erp:stock-in:query` | 获得其它入库单 / 分页 | `ErpStockInController.java:99,119` | 631（type=3，parent_id=630，`SQL:3588`） | 库存 |
| `erp:stock-in:export` | 导出其它入库单 Excel | `ErpStockInController.java:127` | 635（type=3，parent_id=630，`SQL:3592`） | 库存 |
| `erp:stock-out:create` | 创建其它出库单 | `ErpStockOutController.java:65` | 646（type=3，parent_id=644，`SQL:3603`） | 库存 |
| `erp:stock-out:update` | 更新其它出库单 | `ErpStockOutController.java:72` | 647（type=3，parent_id=644，`SQL:3604`） | 库存 |
| `erp:stock-out:update-status` | 更新其它出库单状态（审核/反审核） | `ErpStockOutController.java:80` | 650（type=3，parent_id=644，`SQL:3607`） | 库存 |
| `erp:stock-out:delete` | 删除其它出库单 | `ErpStockOutController.java:90` | 648（type=3，parent_id=644，`SQL:3605`） | 库存 |
| `erp:stock-out:query` | 获得其它出库单 / 分页 | `ErpStockOutController.java:99,119` | 645（type=3，parent_id=644，`SQL:3602`） | 库存 |
| `erp:stock-out:export` | 导出其它出库单 Excel | `ErpStockOutController.java:127` | 649（type=3，parent_id=644，`SQL:3606`） | 库存 |
| `erp:stock-move:create` | 创建库存调拨单 | `ErpStockMoveController.java:61` | 660（type=3，parent_id=658，`SQL:3617`） | 库存 |
| `erp:stock-move:update` | 更新库存调拨单 | `ErpStockMoveController.java:68` | 661（type=3，parent_id=658，`SQL:3618`） | 库存 |
| `erp:stock-move:update-status` | 更新库存调拨单状态（审核/反审核） | `ErpStockMoveController.java:76` | 664（type=3，parent_id=658，`SQL:3621`） | 库存 |
| `erp:stock-move:delete` | 删除库存调拨单 | `ErpStockMoveController.java:86` | 662（type=3，parent_id=658，`SQL:3619`） | 库存 |
| `erp:stock-move:query` | 获得库存调拨单 / 分页 | `ErpStockMoveController.java:95,115` | 659（type=3，parent_id=658，`SQL:3616`） | 库存 |
| `erp:stock-move:export` | 导出库存调拨单 Excel | `ErpStockMoveController.java:123` | 663（type=3，parent_id=658，`SQL:3620`） | 库存 |
| `erp:stock-check:create` | 创建库存盘点单 | `ErpStockCheckController.java:56` | 667（type=3，parent_id=665，`SQL:3624`） | 库存 |
| `erp:stock-check:update` | 更新库存盘点单 | `ErpStockCheckController.java:63` | 668（type=3，parent_id=665，`SQL:3625`） | 库存 |
| `erp:stock-check:update-status` | 更新库存盘点单状态（审核/反审核） | `ErpStockCheckController.java:71` | 671（type=3，parent_id=665，`SQL:3628`） | 库存 |
| `erp:stock-check:delete` | 删除库存盘点单 | `ErpStockCheckController.java:81` | 669（type=3，parent_id=665，`SQL:3626`） | 库存 |
| `erp:stock-check:query` | 获得库存盘点单 / 分页 | `ErpStockCheckController.java:90,107` | 666（type=3，parent_id=665，`SQL:3623`） | 库存 |
| `erp:stock-check:export` | 导出库存盘点单 Excel | `ErpStockCheckController.java:115` | 670（type=3，parent_id=665，`SQL:3627`） | 库存 |
| `erp:account:create` | 创建结算账户 | `ErpAccountController.java:44` | 682（`$SQL:3639`） | 财务 |
| `erp:account:update` | 更新结算账户 | `ErpAccountController.java:51` | 683（`$SQL:3640`） | 财务 |
| `erp:account:delete` | 删除结算账户 | `ErpAccountController.java:72` | 684（`$SQL:3641`） | 财务 |
| `erp:account:query` | 查询结算账户详情、分页 | `ErpAccountController.java:81,97` | 681（`$SQL:3638`） | 财务 |
| `erp:account:export` | 导出结算账户 Excel | `ErpAccountController.java:105` | 685（`$SQL:3642`） | 财务 |
| `erp:finance-payment:create` | 创建付款单 | `ErpFinancePaymentController.java:61` | 723（`$SQL:3680`） | 财务 |
| `erp:finance-payment:update` | 更新付款单 | `ErpFinancePaymentController.java:68` | 724（`$SQL:3681`） | 财务 |
| `erp:finance-payment:update-status` | 审核/反审核付款单 | `ErpFinancePaymentController.java:76` | 727（`$SQL:3684`） | 财务 |
| `erp:finance-payment:delete` | 删除付款单 | `ErpFinancePaymentController.java:86` | 725（`$SQL:3682`） | 财务 |
| `erp:finance-payment:query` | 查询付款单详情、分页 | `ErpFinancePaymentController.java:95,108` | 722（`$SQL:3679`） | 财务 |
| `erp:finance-payment:export` | 导出付款单 Excel | `ErpFinancePaymentController.java:116` | 726（`$SQL:3683`） | 财务 |
| `erp:finance-receipt:create` | 创建收款单 | `ErpFinanceReceiptController.java:61` | 730（`$SQL:3687`） | 财务 |
| `erp:finance-receipt:update` | 更新收款单 | `ErpFinanceReceiptController.java:68` | 731（`$SQL:3688`） | 财务 |
| `erp:finance-receipt:update-status` | 审核/反审核收款单 | `ErpFinanceReceiptController.java:76` | 734（`$SQL:3691`） | 财务 |
| `erp:finance-receipt:delete` | 删除收款单 | `ErpFinanceReceiptController.java:86` | 732（`$SQL:3689`） | 财务 |
| `erp:finance-receipt:query` | 查询收款单详情、分页 | `ErpFinanceReceiptController.java:95,108` | 729（`$SQL:3686`） | 财务 |
| `erp:finance-receipt:export` | 导出收款单 Excel | `ErpFinanceReceiptController.java:116` | 733（`$SQL:3690`） | 财务 |
| `erp:statistics:query` | 销售/采购 4 个统计接口查询；同时是 ERP 首页菜单权限 | `ErpSaleStatisticsController.java:38,55`；`ErpPurchaseStatisticsController.java:38,55`；`backend/sql/postgresql/ruoyi-vue-pro.sql:3693` | 736（name=ERP 首页，type=2，parent_id=597，path=home，component=erp/home/index.vue） | 首页与统计 |

合计 112 个唯一权限串，与后端 `@PreAuthorize` 及官方 PG 种子三方逐字一致。

> 另有 10 个接口方法**没有** `@PreAuthorize`：7 个 `simple-list`（产品/分类/单位/供应商/客户/仓库/账户）、2 个 `update-default-status`（仓库/账户）、1 个 `GET /erp/stock/get-count`。它们靠登录态即可访问，建表阶段无需处理；若要收紧权限，需改 Controller（属于 Phase 2 之后的事，且须记 `docs/local-changes.md`）。

## §B 字典总表（取自官方 PG 种子）

| dict_type | 值 | 标签 | 来源 | 域 |
|---|---|---|---|---|
| `common_status` | 0 | 开启 | `system_dict_data` id=16，`ruoyi-vue-pro.sql:761` | 产品/采购/销售/库存/财务 |
| `common_status` | 1 | 关闭 | `system_dict_data` id=17，`ruoyi-vue-pro.sql:762` | 产品/采购/销售/库存/财务 |
| `erp_stock_record_biz_type` | 10 | 其它入库 | `system_dict_data` id=319，`ruoyi-vue-pro.sql:1064` | 库存 |
| `erp_stock_record_biz_type` | 11 | 其它入库（作废） | `system_dict_data` id=320，`ruoyi-vue-pro.sql:1065` | 库存 |
| `erp_stock_record_biz_type` | 20 | 其它出库 | `system_dict_data` id=321，`ruoyi-vue-pro.sql:1066` | 库存 |
| `erp_stock_record_biz_type` | 21 | 其它出库（作废） | `system_dict_data` id=322，`ruoyi-vue-pro.sql:1067` | 库存 |
| `erp_audit_status` | 10 | 未审核 | `system_dict_data` id=323，`ruoyi-vue-pro.sql:1068` | 采购/销售/库存/财务 |
| `erp_audit_status` | 20 | 已审核 | `system_dict_data` id=324，`ruoyi-vue-pro.sql:1069` | 采购/销售/库存/财务 |
| `erp_stock_record_biz_type` | 30 | 调拨入库 | `system_dict_data` id=325，`ruoyi-vue-pro.sql:1070` | 库存 |
| `erp_stock_record_biz_type` | 31 | 调拨入库（作废） | `system_dict_data` id=326，`ruoyi-vue-pro.sql:1071` | 库存 |
| `erp_stock_record_biz_type` | 32 | 调拨出库 | `system_dict_data` id=327，`ruoyi-vue-pro.sql:1072` | 库存 |
| `erp_stock_record_biz_type` | 33 | 调拨出库（作废） | `system_dict_data` id=328，`ruoyi-vue-pro.sql:1073` | 库存 |
| `erp_stock_record_biz_type` | 40 | 盘盈入库 | `system_dict_data` id=329，`ruoyi-vue-pro.sql:1074` | 库存 |
| `erp_stock_record_biz_type` | 41 | 盘盈入库（作废） | `system_dict_data` id=330，`ruoyi-vue-pro.sql:1075` | 库存 |
| `erp_stock_record_biz_type` | 42 | 盘亏出库 | `system_dict_data` id=331，`ruoyi-vue-pro.sql:1076` | 库存 |
| `erp_stock_record_biz_type` | 43 | 盘亏出库（作废） | `system_dict_data` id=332，`ruoyi-vue-pro.sql:1077` | 库存 |
| `erp_stock_record_biz_type` | 50 | 销售出库 | `system_dict_data` id=333，`ruoyi-vue-pro.sql:1078` | 库存 |
| `erp_stock_record_biz_type` | 51 | 销售出库（作废） | `system_dict_data` id=334，`ruoyi-vue-pro.sql:1079` | 库存 |
| `erp_stock_record_biz_type` | 60 | 销售退货入库 | `system_dict_data` id=335，`ruoyi-vue-pro.sql:1080` | 库存 |
| `erp_stock_record_biz_type` | 61 | 销售退货入库（作废） | `system_dict_data` id=336，`ruoyi-vue-pro.sql:1081` | 库存 |
| `erp_stock_record_biz_type` | 70 | 采购入库 | `system_dict_data` id=337，`ruoyi-vue-pro.sql:1082` | 库存 |
| `erp_stock_record_biz_type` | 71 | 采购入库（作废） | `system_dict_data` id=338，`ruoyi-vue-pro.sql:1083` | 库存 |
| `erp_stock_record_biz_type` | 80 | 采购退货出库 | `system_dict_data` id=339，`ruoyi-vue-pro.sql:1084` | 库存 |
| `erp_stock_record_biz_type` | 81 | 采购退货出库（作废） | `system_dict_data` id=340，`ruoyi-vue-pro.sql:1085` | 库存 |

共 24 条，全部已存在于官方 PG 种子（`erp_audit_status` dict_type id=78、`erp_stock_record_biz_type` id=77），阶段三只需校验、不需新增。前端 `DICT_TYPE` / 后端枚举与上表逐值一致（见各域 §2 小节）。

## §C 全量 TODO / 待确认清单

> 共 **118** 条。其中 4 条 `account_id` 可空性已由 `docs/plan.md §3.2.2` 定为 `NOT NULL`（条目标注「不再是待定项」），实际仍待拍板 114 条。

### 产品

- [erp_product] `bar_code` 与 `name` 在 Service 均无唯一性校验（`ErpProductServiceImpl.java:80-97` 仅有 `TODO 芋艿：校验分类`），是否需要业务唯一键待确认；当前不建议擅自加唯一索引。
- [erp_product] `category_id` / `unit_id` 仅逻辑关联，创建/更新未校验分类与单位是否存在（`ErpProductServiceImpl.java:81,91`），也无外键；是否在 DDL 层加 FK 或仅服务层校验待确认。
- [erp_product] 分页查询无 `status` / `bar_code` 条件（`ErpProductPageReqVO.java:15-26`；前端 `product/data.ts:159-188` 仅有名称/分类），但列表展示状态列；是否需要补状态筛选待确认（影响 `status` 索引收益）。
- [erp_product_category] `code` 只有 `@NotEmpty`，无唯一性/格式校验（`ErpProductCategoryServiceImpl.java:120-132` 只校验 `parent_id + name`）；是否需要业务唯一待确认；当前不建议擅自加唯一索引。
- [erp_product_unit] 表无 `sort` 字段，列表固定按 `id DESC`（`ErpProductUnitMapper.java:20-25`）；是否需要显示顺序字段待确认。
- [跨表] 公开 SQL 无 `erp_*` DDL；三张表的“允许空 / 默认 / varchar 长度 / 既有索引”均未核实，需以实际上线 DDL 为准。
- [跨表] 金额列 `purchase_price` / `sale_price` / `min_price` 建议 `numeric(24,6)` 为占位；源码无精度校验，前端仅 `precision: 2`（`product/data.ts:118-120,130-132,142-144`）；需确认 DB scale（2 还是 6）。
- [跨表] `weight` 为 `BigDecimal`，后端无精度校验，前端未设置 precision（`product/data.ts:106-107`）；需确认小数位。
- [跨表] 三张表均使用逻辑删除（`BaseDO.deleted`，`BaseDO.java:53`，DDL 建议 `int2`）。若对 `erp_product_category` 加 `UNIQUE(parent_id, name)`、对 `erp_product_unit` 加 `UNIQUE(name)`，逻辑删除后的同名记录仍会占用唯一键，重建会失败；需确认唯一性策略（物理删除 / 唯一键含 `deleted_time` / 仅服务层校验）。
- [跨表] 菜单 id 与 component 字符串取自公开 SQL 种子（`SQL:3555-3573`，页面菜单 599/605/611，按钮菜单 600-604/606-610/612-616）；实际部署的 `system_menu` 可能不同，需以运行库为准。

### 采购

- [erp_supplier] 供应商名称在 Service 创建时无唯一性校验（`ErpSupplierServiceImpl.java:33-37`），是否需要对 `name` 加唯一键需业务确认。
- [erp_supplier] `tax_percent` 源码与前端均未约束精度（前端 `precision: 2`，`supplier/data.ts:101-108`），`numeric(24,6)` 为暂定值，需确认。
- [erp_purchase_order] 金额/数量列（total_count、total_price、total_product_price、total_tax_price、discount_percent、discount_price、deposit_price、in_count、return_count）源码未声明精度，`numeric(24,6)` 为暂定值，需确认。
- [erp_purchase_order] `deposit_price` 不参与 `total_price` 公式（`ErpPurchaseOrderDO.java:67`；`ErpPurchaseOrderServiceImpl.java:113-124`），是否为设计如此需业务确认。
- [erp_purchase_order_items] 金额/数量列（product_price、count、total_price、tax_percent、tax_price、in_count、return_count）源码未声明精度，`numeric(24,6)` 为暂定值，需确认。
- [erp_purchase_order_items] 同一订单是否允许同一产品多行：前端可重复选择产品（`order/modules/item-form.vue:152-166`），当前无唯一约束；是否应加 `(order_id, product_id)` 唯一键需业务确认。
- [erp_purchase_order_items] `ErpPurchaseOrderSaveReqVO.items` 缺少 `@Valid`（`ErpPurchaseOrderSaveReqVO.java:42`），嵌套 Item 的 `@NotNull` 不会级联校验；是否补 `@Valid` 待确认。
- [erp_purchase_in] 金额/数量列（total_count、total_price、payment_price、total_product_price、total_tax_price、discount_percent、discount_price、other_price）源码未声明精度，`numeric(24,6)` 为暂定值，需确认。
- [erp_purchase_in] `account_id` 在 SaveReqVO 无 `@NotNull`（`ErpPurchaseInSaveReqVO.java:21`），但 Service 无条件 `validateAccount`（`ErpPurchaseInServiceImpl.java:81`）；已按 `docs/plan.md §3.2.2` 的 `account_id` 矩阵定为 **`NOT NULL`**（Service 无条件校验，等价必填），不再是待定项。
- [erp_purchase_in] `other_price` 参与加法时无 null 兜底（`ErpPurchaseInServiceImpl.java:144`），为 null 存在 NPE 风险，默认值需确认。
- [erp_purchase_in_items] 金额/数量列（product_price、count、total_price、tax_percent、tax_price）源码未声明精度，`numeric(24,6)` 为暂定值，需确认。
- [erp_purchase_in_items] `count` 的后端约束为 `@DecimalMin(0, exclusive)`（`ErpPurchaseInSaveReqVO.java:73-75`），是否在 DDL 层加 `CHECK (count > 0)` 待确认。
- [erp_purchase_return] 金额/数量列（total_count、total_price、refund_price、total_product_price、total_tax_price、discount_percent、discount_price、other_price）源码未声明精度，`numeric(24,6)` 为暂定值，需确认。
- [erp_purchase_return] `account_id` 在 SaveReqVO 无 `@NotNull`（`ErpPurchaseReturnSaveReqVO.java:19`），但 Service 无条件 `validateAccount`（`ErpPurchaseReturnServiceImpl.java:76`）；已按 `docs/plan.md §3.2.2` 的 `account_id` 矩阵定为 **`NOT NULL`**（Service 无条件校验，等价必填），不再是待定项。
- [erp_purchase_return] `other_price` 参与加法时无 null 兜底（`ErpPurchaseReturnServiceImpl.java:139`），为 null 存在 NPE 风险，默认值需确认。
- [erp_purchase_return] `ErpPurchaseReturnMapper.java:45` 的 `refundEnable` 条件使用 `ErpPurchaseInDO::getStatus`（类名疑似复制错误，实际列仍为 `status`），需确认是否修正。
- [erp_purchase_return_items] 金额/数量列（product_price、count、total_price、tax_percent、tax_price）源码未声明精度，`numeric(24,6)` 为暂定值，需确认。
- [erp_purchase_return_items] `count` 仅 `@NotNull`、无 `@DecimalMin`（`ErpPurchaseReturnSaveReqVO.java:70-71`），是否允许 0/负数、是否加 DB CHECK 待确认。
- [erp_purchase_return_items] `ErpPurchaseReturnSaveReqVO.items` 缺少 `@Valid`（`ErpPurchaseReturnSaveReqVO.java:42`），嵌套 Item 的 `@NotNull` 不会级联校验；是否补 `@Valid` 待确认。

### 销售

- [erp_customer] 官方 DDL 缺失：`允许空`、`默认`、所有 `varchar(n)` 长度（name/contact/mobile/telephone/email/fax/tax_no/bank_*）均需按官方 ERP DDL 确认。
- [erp_customer] 客户名称/手机号/电话是否应唯一：`createCustomer` 直接 insert，无任何查重（`SVC/ErpCustomerServiceImpl.java:34-40`），源码不能证明业务唯一性。
- [erp_customer] `tax_percent` 精度：DO 仅 `BigDecimal` 未声明 scale（`DO/ErpCustomerDO.java:76`），前端输入 `precision=2`（`V/customer/data.ts:101-109`），DB 是否应为 `numeric(?,2)` 待确认。
- [erp_sale_order] 官方 DDL 缺失：`允许空`、`默认`、所有 `varchar(n)` 长度未知。
- [erp_sale_order] 金额/数量精度未知：服务端 `MoneyUtils.priceMultiply`/`priceMultiplyPercent` 统一 `setScale(2, HALF_UP)`（`_ref/ruoyi-vue-pro/yudao-framework/yudao-common/src/main/java/cn/iocoder/yudao/framework/common/util/number/MoneyUtils.java:107-108,141-146,157-162`），前端数量 3 位、金额 2 位（`frontend/packages/@core/base/shared/src/utils/formatNumber.ts:103-104`），但 DB 精度需官方 DDL 确认；暂按 `numeric(24,6)`。
- [erp_sale_order] `out_count` / `return_count` 新建时未赋值（`SVC/ErpSaleOrderServiceImpl.java:86-92` 仅写金额与状态），DB 是否有 `DEFAULT 0` 未知；反审核处 `compareTo` 无 null 兜底（`SVC/ErpSaleOrderServiceImpl.java:149,153`）。
- [erp_sale_order] `no` 是否已有数据库唯一索引：源码只有应用层 `selectByNo` 查重（`SVC/ErpSaleOrderServiceImpl.java:81-83`），需与官方 DDL 核对。
- [erp_sale_order] `productId` 过滤依赖明细表 `LEFT JOIN + GROUP BY`（`MAP/ErpSaleOrderMapper.java:59-63`），该查询索引方案需与 `erp_sale_order_items` 联合确认。
- [erp_sale_order_items] 官方 DDL 缺失：`允许空`、`默认`、`varchar(n)` 长度未知；金额/数量精度未知，暂按 `numeric(24,6)`。
- [erp_sale_order_items] `(order_id, product_id)` 是否应唯一（同一订单同一产品是否允许多行）：源码无校验，明细按 id diff 更新（`SVC/ErpSaleOrderServiceImpl.java:183-200`），需业务确认。
- [erp_sale_order_items] `out_count` / `return_count` 在创建订单明细时未赋值（`SVC/ErpSaleOrderServiceImpl.java:165-181`），DB 默认值未知。
- [erp_sale_out] 官方 DDL 缺失：`允许空`、`默认`、所有 `varchar(n)` 长度未知。
- [erp_sale_out] 金额/数量精度未知：服务端按 `setScale(2, HALF_UP)` 计算（`_ref/.../MoneyUtils.java:107-108,141-146`），DB 精度待官方 DDL 确认；暂按 `numeric(24,6)`。
- [erp_sale_out] `receipt_price` 创建时未显式赋值（`SVC/ErpSaleOutServiceImpl.java:93-99`），DB 是否有 `DEFAULT 0` 未知；收款回写与反审核处 `compareTo` 无 null 兜底（`SVC/ErpSaleOutServiceImpl.java:175,201`）。
- [erp_sale_out] `receipt_status`（未收款/部分收款/全部收款）只是前端硬编码 0/1/2（`V/out/data.ts:430-436`），无 dict_type；是否应落字典待确认。
- [erp_sale_out] `order_no` 前端用 Input 查询（`V/out/data.ts:419`），后端为两侧通配 LIKE（`MAP/ErpSaleOutMapper.java:34`），普通索引无法命中；是否改为前缀/等值匹配待确认。
- [erp_sale_out_items] 官方 DDL 缺失：`允许空`、`默认`、`varchar(n)` 长度未知；金额/数量精度未知，暂按 `numeric(24,6)`。
- [erp_sale_out_items] `out_id` 的 DO 注释关联写为 `ErpStockOutDO##getId()`（`DO/ErpSaleOutItemDO.java:37`），疑似笔误；Mapper 实际以 `out_id = erp_sale_out.id` 使用（`MAP/ErpSaleOutItemMapper.java:48-51`、`MAP/ErpSaleOutMapper.java:49`），需确认修正注释。
- [erp_sale_return] 官方 DDL 缺失：`允许空`、`默认`、所有 `varchar(n)` 长度未知。
- [erp_sale_return] 金额/数量精度未知：服务端按 `setScale(2, HALF_UP)` 计算（`_ref/.../MoneyUtils.java:107-108,141-146`），DB 精度待官方 DDL 确认；暂按 `numeric(24,6)`。
- [erp_sale_return] `refund_price` 创建时未显式赋值（`SVC/ErpSaleReturnServiceImpl.java:93-99`），DB 是否有 `DEFAULT 0` 未知；退款回写与反审核处 `compareTo` 无 null 兜底（`SVC/ErpSaleReturnServiceImpl.java:175,201`）。
- [erp_sale_return] `refund_status`（未退款/部分退款/全部退款）只是前端硬编码 0/1/2（`V/return/data.ts:417-423`），无 dict_type；是否应落字典待确认。
- [erp_sale_return] `refund_enable=true` 分支误用 `ErpSaleOutDO::getStatus`（`MAP/ErpSaleReturnMapper.java:45-48`），当前 wrapper 为 `MPJLambdaWrapperX<ErpSaleReturnDO>`，疑似复制笔误，需确认是否应改为 `ErpSaleReturnDO::getStatus`。
- [erp_sale_return_items] 官方 DDL 缺失：`允许空`、`默认`、`varchar(n)` 长度未知；金额/数量精度未知，暂按 `numeric(24,6)`。
- [erp_sale_return_items] `return_id` 的 DO 注释写为 `ErpSaleReturnDO##getId()`（`DO/ErpSaleReturnItemDO.java:36`，双 `#`），疑似笔误；业务关联应为 `erp_sale_return.id`（Mapper 按 `return_id = erp_sale_return.id` JOIN：`MAP/ErpSaleReturnMapper.java:50`），需确认修正注释。

### 库存

- [erp_warehouse] `name` 无唯一性校验（`ErpWarehouseServiceImpl.java:41-55` 直接 `BeanUtils.toBean` 后 insert/update），是否需要仓库名唯一待确认。
- [erp_warehouse] `default_status` 无唯一约束且 `selectByDefaultStatus` 使用 `selectOne`（`ErpWarehouseMapper.java:27-29`），若存在多条默认仓库会抛异常；是否加部分唯一索引或仅靠服务保证待确认。
- [erp_warehouse] 删除仓库仅校验存在（`ErpWarehouseServiceImpl.java:73-78`），不检查 `erp_stock` 及各类单据引用；是否允许删除被引用仓库待确认。
- [erp_stock] `(product_id, warehouse_id)` 的业务唯一性只靠应用层 `selectOne` + 自动插入维持，无数据库唯一键（`ErpStockMapper.java:33-36`、`ErpStockServiceImpl.java:66-70`）；高并发下可能重复，是否加唯一键待确认。
- [erp_stock] 负库存开关硬编码 `NEGATIVE_STOCK_COUNT_ENABLE = false`（`ErpStockServiceImpl.java:32`），是否改为数据库配置待确认。
- [erp_stock] `updateStockCountIncrement` 返回 `stock.getCount().add(count)` 基于更新前读到的库存（`ErpStockServiceImpl.java:86`），并发下可能不是数据库最新值，导致 `erp_stock_record.total_count` 非精确快照。
- [erp_stock_record] 本表只读，无更新/删除接口；是否需要历史归档/清理策略待确认。
- [erp_stock_record] `total_count` 来自 `updateStockCountIncrement` 的返回值，并发下可能是旧库存快照（见 `erp_stock` TODO），是否需要改为审核后重查待确认。
- [erp_stock_record] `biz_id` / `biz_item_id` 均为逻辑关联、无外键，业务单据删除后流水保留；是否符合审计预期待确认。
- [erp_stock_in] 单号 `no` 仅应用层查重（`ErpStockInServiceImpl.java:70-73`），是否加 `UNIQUE(no)` 待确认（出库/调拨/盘点同理）。
- [erp_stock_in] 供应商 `supplier_id` 在 SaveReqVO 中无 `@NotNull`，但前端表单 `rules: 'required'`（`in/data.ts:48-61`）；Service 创建/更新时均调用 `validateSupplier`（`ErpStockInServiceImpl.java:68,96`），传入 null 时 `selectById(null)` 返回 null 并抛 `SUPPLIER_NOT_EXISTS`，后端实际不允许为空。
- [erp_stock_in] 更新时 `totalPrice` 的 `getSumValue` 未传默认值（`ErpStockInServiceImpl.java:101-103`），全空明细时可能得到 null；是否需要兜底 0 待确认。
- [erp_stock_in_item] 经核实，前端入库子表 `totalPrice` 并非只在初始化时计算：`watch(() => props.items)`（`in/modules/item-form.vue:71-84`，immediate）会在父组件 `handleUpdateItems` 替换 items 引用（`in/modules/form.vue:48-56`）后对所有行重新执行 `initRow`（`:165-173`），改数量后金额会重算，不会停留在 0。
- [erp_stock_out] `customer_id` 没有关联 DO，DO 注释明确 `TODO 芋艿：待关联`（`ErpStockOutDO.java:39-41`）；是否关联 `erp_customer.id` 待确认。
- [erp_stock_out] 出库 Service 创建/更新时均调用 `validateCustomer`（`ErpStockOutServiceImpl.java:69,97`），但 `customerId` 在 SaveReqVO 无 `@NotNull`（`ErpStockOutSaveReqVO.java:20-21`）；传入 null 时 `selectById(null)` 返回 null 并抛 `CUSTOMER_NOT_EXISTS`，后端实际不允许为空。
- [erp_stock_out_item] 经核实，前端出库子表 `totalPrice` 同样由 `watch(() => props.items)`（`out/modules/item-form.vue:71-84`，immediate）在父组件 `handleUpdateItems` 替换 items 引用（`out/modules/form.vue:48-56`）后对所有行执行 `initRow`（`:162-170`）重算，“只在 initRow 计算、不重算”的判断不成立。
- [erp_stock_move] `ErpStockMoveSaveReqVO` 有 `customerId`（`ErpStockMoveSaveReqVO.java:23-24`），但 `ErpStockMoveDO` 无此字段（`ErpStockMoveDO.java:30-61`）；`BeanUtils.toBean` 时被丢弃，且 Service 完全不校验（`ErpStockMoveServiceImpl.java:63-81`）。是否删除该 VO 字段待确认。
- [erp_stock_move] `STOCK_MOVE_*` 错误码与 `STOCK_OUT_*` 完全重复（同为 `1_030_402_000`～`005`，`ErrorCodeConstants.java:103-108` 与 `:111-116`），需确认修码方案。
- [erp_stock_move] 前端 API 类型 `ErpStockMoveApi.StockMove` 使用 `outTime`/`fromWarehouseId`（`F/api/erp/stock/move/index.ts:10-16`），而页面与后端实际用 `moveTime`（`move/data.ts:193,271`；`ErpStockMoveDO.java:39`）；类型定义需修正待确认。
- [erp_stock_move] 调拨时间 `move_time` 在 `ErpStockMovePageReqVO` 无 `@NotNull`（分页可空，正常）；是否需要在创建时强制 `moveTime` 不早于当前时间等业务限制待确认。
- [erp_stock_move_item] 产品删除引用检查只覆盖入库项/出库项/盘点项，**未检查调拨项**（`ErpProductServiceImpl.java:122-130`）；删除被调拨单引用的产品可能留下悬空明细，是否补校验待确认。
- [erp_stock_move_item] 经核实，前端调拨子表 `totalPrice` 由 `watch(() => props.items)`（`move/modules/item-form.vue:71-84`，immediate）在父组件 `handleUpdateItems` 替换 items 引用（`move/modules/form.vue:48-56`）后对所有行执行 `initRow`（`:174-182`）重算，“只在 initRow 计算、不重算”的判断不成立。
- [erp_stock_check] Controller 的 `@Tag` 与全部 `@Operation` 文案写成“库存调拨单”（`ErpStockCheckController.java:40,55,62,70,79,88,106,114`），与实际盘点语义不符；是否修正待确认。
- [erp_stock_check] `ErpStockCheckSaveReqVO` 的 `@Schema` 也写成“其它出库单”“出库时间”“出库项列表”（`ErpStockCheckSaveReqVO.java:13,20,30`），需一并修正。
- [erp_stock_check_item] `count` 语义冲突：DO 注释为 `count = stockCount - actualCount`（`ErpStockCheckItemDO.java:71-73`），前端实际计算为 `actualCount - stockCount`（`check/modules/item-form.vue:161-178`），审核逻辑又按 `count > 0` 走 `CHECK_MORE_IN` 盘盈入库（`ErpStockCheckServiceImpl.java:129-137`）。三者只有 DO 注释方向相反，需确认以哪个为准并修正注释/校验。
- [erp_stock_check_item] 服务端不校验 `count = stockCount - actualCount`，三个数量全部由前端传入（`ErpStockCheckSaveReqVO.java:52-62`、`ErpStockCheckServiceImpl.java:152-154`）；是否补服务端一致性校验待确认。
- [erp_stock_check_item] `ErpStockCheckRespVO.Item` 响应对象仍带 `@NotNull`（`ErpStockCheckRespVO.java:86-95`），响应校验通常无效；是否清理待确认。

### 财务

- [erp_account] 公开 SQL 无 `erp_account` 建表 DDL：`varchar` 长度、允许空、默认值、现有索引均未知；`name/no` 建议 `varchar(64)`、`remark` 建议 `varchar(500)` 仅为建议，需以真实 DDL/业务确认。
- [erp_account] `no` 未做唯一性与非空校验（`ErpAccountServiceImpl.java:33-48`）；账户编码是否应唯一且必填待确认，若需要应补唯一索引。
- [erp_account] 默认账户仅由 Service 应用层保证（先关旧默认再置新默认，`ErpAccountServiceImpl.java:51-64`），DB 无约束；若存在多条 `default_status=true`，`selectOne` 会抛异常（`ErpAccountMapper.java:28-30`）。PG 支持部分唯一索引（`UNIQUE (...) WHERE deleted = 0`），是否需要额外约束/改为其他方案待确认。
- [erp_account] `/update-default-status` 未加 `@PreAuthorize`（`ErpAccountController.java:57-67`），且 `@Parameters` 声明 `status` 而实际参数是 `defaultStatus`（:59-64）；应使用哪个权限串、接口文档如何修正待确认。
- [erp_account] `/simple-list` 未加权限注解且方法名为 `getWarehouseSimpleList`（`ErpAccountController.java:87-93`，仓库复制痕迹）；是否允许所有登录用户访问待确认。
- [erp_account] 账户页未定义 `defineOptions({ name: ... })`（`$WEB/views/erp/finance/account/index.vue:1-21`），而菜单 `component_name=ErpAccount`（`$SQL:3637`）；keep-alive 名称一致性待运行时确认。
- [erp_finance_payment] 公开 SQL 无 `erp_finance_payment` 建表 DDL：`varchar` 长度、允许空、默认值、现有索引均未知；`no` 建议 `varchar(32)`、`remark` 建议 `varchar(500)` 仅为建议。
- [erp_finance_payment] 金额单位矛盾：主表 `totalPrice/discountPrice` 注释“元”、`paymentPrice` 注释“分”（`ErpFinancePaymentDO.java:66-79`），RespVO 的 `paymentPrice` 又写“元”（`ErpFinancePaymentRespVO.java:64-66`），而 Service 用明细 `paymentPrice`（明细注释“分”）求和赋给 `totalPrice`（`ErpFinancePaymentServiceImpl.java:135-138`）；统一以元还是分为准、`numeric(24,6)` 精度均待确认。
- [erp_finance_payment] 前端有 `fileUrl` 上传字段（`$WEB/views/erp/finance/payment/data.ts:88-110`；`$WEB/api/erp/finance/payment/index.ts:18`；`modules/form.vue:27,37`），但后端 DO/RespVO/SaveReqVO 均无 `fileUrl`，按源码映射无对应列；是否需要新增 `file_url` 待确认。
- [erp_finance_payment] 分页入参 `financeUserId` 是 `String`（`ErpFinancePaymentPageReqVO.java:34`），DO 是 `Long`（`ErpFinancePaymentDO.java:52`）；绑定是否应改 `Long`、列类型是否为 `int8` 待确认。
- [erp_finance_payment] 审核接口未校验 `status` 必须是 `ErpAuditStatus` 的 10/20（`ErpFinancePaymentServiceImpl.java:141-157`），传任意整数会写入；是否需要 enum 校验或 DB CHECK 待确认。
- [erp_finance_payment] 明细未按业务单据去重：前端重复添加同一单据会直接 push（`payment/modules/item-form.vue:122-166`），后端也无唯一约束；是否允许同一 `(biz_type,biz_id)` 在多张付款单/同一付款单重复出现待确认。
- [erp_finance_payment] 前端 `accountId` 未标必填（`$WEB/views/erp/finance/payment/data.ts:117-129`），后端 SaveReqVO 为 `@NotNull`（`ErpFinancePaymentSaveReqVO.java:32-33`）；是否补前端必填校验待确认。
- [erp_finance_payment_item] 公开 SQL 无 `erp_finance_payment_item` 建表 DDL：允许空、默认值、现有索引均未知；金额 `numeric(24,6)` 精度与单位沿用主表 TODO。
- [erp_finance_payment_item] `id` 注释为“入库项编号”（`ErpFinancePaymentItemDO.java:27-29`），疑为从入库明细复制；字段含义确认（不影响列名）。
- [erp_finance_payment_item] `paidPrice` 仅透传保存，不参与任何计算或校验（`ErpFinancePaymentServiceImpl.java:159-175`；`ErpFinancePaymentSaveReqVO.java:62-63`）；它是历史快照还是应实时计算/校验待确认。
- [erp_finance_payment_item] 无 `(payment_id, biz_type, biz_id)` 唯一约束，前端也不去重；是否需要 DB 唯一键待业务确认。
- [erp_finance_receipt] 公开 SQL 无 `erp_finance_receipt` 建表 DDL：`varchar` 长度、允许空、默认值、现有索引均未知；`no` 建议 `varchar(32)`、`remark` 建议 `varchar(500)` 仅为建议。
- [erp_finance_receipt] 金额单位矛盾：主表 `totalPrice/discountPrice` 注释“元”、`receiptPrice` 注释“分”（`ErpFinanceReceiptDO.java:66-79`），RespVO 的 `receiptPrice` 又写“元”（`ErpFinanceReceiptRespVO.java:64-66`），而 Service 用明细 `receiptPrice`（明细注释“分”）求和赋给 `totalPrice`（`ErpFinanceReceiptServiceImpl.java:135-138`）；统一以元还是分为准、`numeric(24,6)` 精度均待确认。
- [erp_finance_receipt] 前端有 `fileUrl` 上传字段（`$WEB/views/erp/finance/receipt/data.ts:88-110`；`$WEB/api/erp/finance/receipt/index.ts:20-40`；`modules/form.vue:27,37`），但后端 DO/RespVO/SaveReqVO 均无 `fileUrl`，按源码映射无对应列；是否需要新增 `file_url` 待确认。
- [erp_finance_receipt] 分页入参 `financeUserId` 是 `String`（`ErpFinanceReceiptPageReqVO.java:34`），DO 是 `Long`（`ErpFinanceReceiptDO.java:52`）；绑定是否应改 `Long`、列类型是否为 `int8` 待确认。
- [erp_finance_receipt] 审核接口未校验 `status` 必须是 `ErpAuditStatus` 的 10/20（`ErpFinanceReceiptServiceImpl.java:141-157`），传任意整数会写入；是否需要 enum 校验或 DB CHECK 待确认。
- [erp_finance_receipt] 明细未按业务单据去重：前端重复添加同一单据会直接 push（`receipt/modules/item-form.vue:122-166`），后端也无唯一约束；是否允许同一 `(biz_type,biz_id)` 在多张收款单/同一收款单重复出现待确认。
- [erp_finance_receipt] 前端 `accountId` 未标必填（`$WEB/views/erp/finance/receipt/data.ts:117-129`），后端 SaveReqVO 为 `@NotNull`（`ErpFinanceReceiptSaveReqVO.java:32-33`）；是否补前端必填校验待确认。
- [erp_finance_receipt_item] 公开 SQL 无 `erp_finance_receipt_item` 建表 DDL：允许空、默认值、现有索引均未知；金额 `numeric(24,6)` 精度与单位沿用主表 TODO。
- [erp_finance_receipt_item] `id` 注释为“入库项编号”（`ErpFinanceReceiptItemDO.java:27-29`），疑为从入库明细复制；字段含义确认（不影响列名）。
- [erp_finance_receipt_item] `receiptedPrice` 仅透传保存，不参与任何计算或校验（`ErpFinanceReceiptServiceImpl.java:159-175`；`ErpFinanceReceiptSaveReqVO.java:62-63`）；它是历史快照还是应实时计算/校验待确认。
- [erp_finance_receipt_item] 无 `(receipt_id, biz_type, biz_id)` 唯一约束，前端也不去重；是否需要 DB 唯一键待业务确认。

### 首页与统计

- 4 张依赖表的生产建表 DDL 未收录于公开 SQL（grep 无命中），“允许空/默认/既有索引”默认无法确认；仅 `erp_purchase_in` 有转换器测试夹具可参考（`test_convertor.py:164-192`，见上文），仍以生产 DDL 复核；`total_price` 的 `numeric(24,6)` 精度为 TODO，需以真实 DDL 或财务口径核对。
- `tenant_id`：按 D-003 已确认——租户关闭，ERP 表不含 `tenant_id`；XML 条件在 `<if>` 内，`TenantContextHolder.getTenantId()` 为 null 时恒不拼接，与目标 schema 一致。官方上游 DDL 曾有该列（`test_convertor.py:188`），本项目不建。
- XML 的租户条件使用 `${...}` 文本替换而非 `#{}` 预编译（`ErpPurchaseStatisticsMapper.xml:14,25`、`ErpSaleStatisticsMapper.xml:14,25`）；安全性/设计意图待确认。
- `time-summary` 的 `endTime` 为当月最后一纳秒（`LocalDateTimeUtils.java:660-662`），SQL 用 `< #{endTime}`，该纳秒区间记录不计入；是否为预期待确认。
- `count` 无 `@Min/@Max` 校验，传 0 或负数时返回空列表（`ErpSaleStatisticsController.java:57-59`、`ErpPurchaseStatisticsController.java:57-59`）；前端 API 也未暴露 `count`，是否预期待确认。
- 前端金额以 `decimals=0` 四舍五入并加千分位展示（`count-to-animator.vue:25-38,101-120`），后端 `BigDecimal` 的分位被舍去；是否符合财务展示要求待确认。
- 上述 4 条依赖表索引仅为跨域建议，需与采购/销售域片段合并去重；本域不建表、不改表。
- 首页与两个图表重复请求 summary（`index.vue:27-30` + `time-summary-chart.vue:31-43`，合计 6 次请求），且 `type` 变化不重新取数（`time-summary-chart.vue:148-150` 仅 `onMounted`）；是否后续优化待确认（不影响 schema）。
- 任务给定的 `erp/homestats` 在公开 SQL 无命中；实际目标菜单为 id=736、`path=home`、`component=erp/home/index.vue`（`backend/sql/postgresql/ruoyi-vue-pro.sql:3693`，父菜单 597），需确认是否即目标菜单。

## §D 跨域一致性审查摘要

完整报告见 `docs/_notes/consistency.md`（44 KB，六个维度逐一核对，含命令口径）。建表前需要知道的高优先级结论：

| # | 结论 | 证据 | 处理 |
|---|---|---|---|
| 1 | 权限三方闭合：后端 `@PreAuthorize`、官方 PG 种子、本表 §A 均为 **112 个**，完全一致 | §A；`system_menu.permission` | 无需新增权限串 |
| 2 | 22 个页面菜单与 `views/erp/**/index.vue` **一一对应**，无孤儿页面、无死菜单 | `system_menu.component` vs `import.meta.glob` | 无需新增菜单（除工作台） |
| 3 | 财务前端表单有 `fileUrl`，但 `ErpFinancePaymentDO` / `ErpFinanceReceiptDO` **无此字段**，保存时静默丢失 | `payment/modules/form.vue:27`、`receipt/modules/form.vue:27` vs DO | 建表不建该列；功能缺失记入 TODO，不在本阶段修 |
| 4 | `erp_stock(product_id, warehouse_id)` 缺唯一键，并发下可能产生重复行 | `ErpStockMapper.java:33-36`；`ErpStockServiceImpl.java:66-70` | 见该表索引建议，阶段三定 |
| 5 | 金额单位矛盾（元/分）只影响接口与前端，不影响列类型 | `ErpFinancePaymentDO.java:66-79` | P-10 |
| 6 | ERP 菜单在官方种子中无任何角色授权（0 条 `role_menu`） | `system_role_menu` 全表扫描 | P-13 |
| 7 | `sort` 字段类型不统一：`erp_warehouse.sort` 是 `Long`，其余主数据是 `Integer` | DO 字段声明 | 建表按各自类型（`int8` / `int4`），不强行统一 |
| 8 | 10 个接口无 `@PreAuthorize`，其中 2 个会**改数据**（warehouse / account 的 `update-default-status`），1 个只读跨仓合计（`stock/get-count`），7 个是下拉 `simple-list` | Controller | 建表阶段不处理；收紧需改代码并记 `local-changes.md` |

---

## §E 前端文件清单（审计用）

共 **63 个 `.vue`**（22 个页面 + 41 个子组件）、**23 个 `api/erp/**/*.ts`**，均位于 `frontend/apps/web-antd/src/`。所有路径均已在 §2 各域出现，本附录给出完整清单以便核对“无孤儿页面、无未映射接口”。

### E.1 页面（22 个 `index.vue`）

| # | 文件 | 菜单 id（PG 种子 type=2） |
|---|---|---|
| 1 | `views/erp/finance/account/index.vue` | 680 |
| 2 | `views/erp/finance/payment/index.vue` | 721 |
| 3 | `views/erp/finance/receipt/index.vue` | 728 |
| 4 | `views/erp/home/index.vue` | 736 |
| 5 | `views/erp/product/category/index.vue` | 605 |
| 6 | `views/erp/product/product/index.vue` | 599 |
| 7 | `views/erp/product/unit/index.vue` | 611 |
| 8 | `views/erp/purchase/in/index.vue` | 707 |
| 9 | `views/erp/purchase/order/index.vue` | 700 |
| 10 | `views/erp/purchase/return/index.vue` | 714 |
| 11 | `views/erp/purchase/supplier/index.vue` | 637 |
| 12 | `views/erp/sale/customer/index.vue` | 652 |
| 13 | `views/erp/sale/order/index.vue` | 672 |
| 14 | `views/erp/sale/out/index.vue` | 686 |
| 15 | `views/erp/sale/return/index.vue` | 693 |
| 16 | `views/erp/stock/check/index.vue` | 665 |
| 17 | `views/erp/stock/in/index.vue` | 630 |
| 18 | `views/erp/stock/move/index.vue` | 658 |
| 19 | `views/erp/stock/out/index.vue` | 644 |
| 20 | `views/erp/stock/record/index.vue` | 627 |
| 21 | `views/erp/stock/stock/index.vue` | 624 |
| 22 | `views/erp/stock/warehouse/index.vue` | 618 |

### E.2 子组件（41 个 `modules/*.vue`）

| # | 文件 | 用途 |
|---|---|---|
| 1 | `views/erp/finance/account/modules/form.vue` | 新增/修改弹窗表单 |
| 2 | `views/erp/finance/payment/modules/form.vue` | 新增/修改弹窗表单 |
| 3 | `views/erp/finance/payment/modules/item-form.vue` | 单据明细行编辑 |
| 4 | `views/erp/finance/payment/modules/purchase-in-select.vue` | 选择采购入库单（跨模块） |
| 5 | `views/erp/finance/payment/modules/sale-return-select.vue` | 选择销售退货单（跨模块） |
| 6 | `views/erp/finance/receipt/modules/form.vue` | 新增/修改弹窗表单 |
| 7 | `views/erp/finance/receipt/modules/item-form.vue` | 单据明细行编辑 |
| 8 | `views/erp/finance/receipt/modules/sale-out-select.vue` | 选择销售出库单（跨模块） |
| 9 | `views/erp/finance/receipt/modules/sale-return-select.vue` | 选择销售退货单（跨模块） |
| 10 | `views/erp/home/modules/summary-card.vue` | 其他子组件 |
| 11 | `views/erp/home/modules/time-summary-chart.vue` | 其他子组件 |
| 12 | `views/erp/product/category/modules/form.vue` | 新增/修改弹窗表单 |
| 13 | `views/erp/product/product/modules/form.vue` | 新增/修改弹窗表单 |
| 14 | `views/erp/product/unit/modules/form.vue` | 新增/修改弹窗表单 |
| 15 | `views/erp/purchase/in/modules/form.vue` | 新增/修改弹窗表单 |
| 16 | `views/erp/purchase/in/modules/item-form.vue` | 单据明细行编辑 |
| 17 | `views/erp/purchase/in/modules/purchase-order-select.vue` | 选择采购订单（跨模块） |
| 18 | `views/erp/purchase/order/modules/form.vue` | 新增/修改弹窗表单 |
| 19 | `views/erp/purchase/order/modules/item-form.vue` | 单据明细行编辑 |
| 20 | `views/erp/purchase/return/modules/form.vue` | 新增/修改弹窗表单 |
| 21 | `views/erp/purchase/return/modules/item-form.vue` | 单据明细行编辑 |
| 22 | `views/erp/purchase/return/modules/purchase-order-select.vue` | 选择采购订单（跨模块） |
| 23 | `views/erp/purchase/supplier/modules/form.vue` | 新增/修改弹窗表单 |
| 24 | `views/erp/sale/customer/modules/form.vue` | 新增/修改弹窗表单 |
| 25 | `views/erp/sale/order/modules/form.vue` | 新增/修改弹窗表单 |
| 26 | `views/erp/sale/order/modules/item-form.vue` | 单据明细行编辑 |
| 27 | `views/erp/sale/out/modules/form.vue` | 新增/修改弹窗表单 |
| 28 | `views/erp/sale/out/modules/item-form.vue` | 单据明细行编辑 |
| 29 | `views/erp/sale/out/modules/sale-order-select.vue` | 选择销售订单（跨模块） |
| 30 | `views/erp/sale/return/modules/form.vue` | 新增/修改弹窗表单 |
| 31 | `views/erp/sale/return/modules/item-form.vue` | 单据明细行编辑 |
| 32 | `views/erp/sale/return/modules/sale-order-select.vue` | 选择销售订单（跨模块） |
| 33 | `views/erp/stock/check/modules/form.vue` | 新增/修改弹窗表单 |
| 34 | `views/erp/stock/check/modules/item-form.vue` | 单据明细行编辑 |
| 35 | `views/erp/stock/in/modules/form.vue` | 新增/修改弹窗表单 |
| 36 | `views/erp/stock/in/modules/item-form.vue` | 单据明细行编辑 |
| 37 | `views/erp/stock/move/modules/form.vue` | 新增/修改弹窗表单 |
| 38 | `views/erp/stock/move/modules/item-form.vue` | 单据明细行编辑 |
| 39 | `views/erp/stock/out/modules/form.vue` | 新增/修改弹窗表单 |
| 40 | `views/erp/stock/out/modules/item-form.vue` | 单据明细行编辑 |
| 41 | `views/erp/stock/warehouse/modules/form.vue` | 新增/修改弹窗表单 |

### E.3 接口（23 个 `api/erp/**/*.ts`）

| # | 文件 | 对应页面 |
|---|---|---|
| 1 | `api/erp/finance/account/index.ts` | `views/erp/finance/account/index.vue` |
| 2 | `api/erp/finance/payment/index.ts` | `views/erp/finance/payment/index.vue` |
| 3 | `api/erp/finance/receipt/index.ts` | `views/erp/finance/receipt/index.vue` |
| 4 | `api/erp/product/category/index.ts` | `views/erp/product/category/index.vue` |
| 5 | `api/erp/product/product/index.ts` | `views/erp/product/product/index.vue` |
| 6 | `api/erp/product/unit/index.ts` | `views/erp/product/unit/index.vue` |
| 7 | `api/erp/purchase/in/index.ts` | `views/erp/purchase/in/index.vue` |
| 8 | `api/erp/purchase/order/index.ts` | `views/erp/purchase/order/index.vue` |
| 9 | `api/erp/purchase/return/index.ts` | `views/erp/purchase/return/index.vue` |
| 10 | `api/erp/purchase/supplier/index.ts` | `views/erp/purchase/supplier/index.vue` |
| 11 | `api/erp/sale/customer/index.ts` | `views/erp/sale/customer/index.vue` |
| 12 | `api/erp/sale/order/index.ts` | `views/erp/sale/order/index.vue` |
| 13 | `api/erp/sale/out/index.ts` | `views/erp/sale/out/index.vue` |
| 14 | `api/erp/sale/return/index.ts` | `views/erp/sale/return/index.vue` |
| 15 | `api/erp/statistics/purchase/index.ts` | `views/erp/home/index.vue` |
| 16 | `api/erp/statistics/sale/index.ts` | `views/erp/home/index.vue` |
| 17 | `api/erp/stock/check/index.ts` | `views/erp/stock/check/index.vue` |
| 18 | `api/erp/stock/in/index.ts` | `views/erp/stock/in/index.vue` |
| 19 | `api/erp/stock/move/index.ts` | `views/erp/stock/move/index.vue` |
| 20 | `api/erp/stock/out/index.ts` | `views/erp/stock/out/index.vue` |
| 21 | `api/erp/stock/record/index.ts` | `views/erp/stock/record/index.vue` |
| 22 | `api/erp/stock/stock/index.ts` | `views/erp/stock/stock/index.vue` |
| 23 | `api/erp/stock/warehouse/index.ts` | `views/erp/stock/warehouse/index.vue` |

> 说明：`api/erp/statistics/*.ts` 由首页 `views/erp/home/index.vue` 调用；`stock/stock` 与 `stock/record` 各自独立，不共用接口文件。

### E.4 复核命令

```bash
cd frontend/apps/web-antd/src
find views/erp -name '*.vue' | wc -l          # 63
find views/erp -name index.vue | wc -l       # 22
find api/erp -name '*.ts' | wc -l           # 23
```
