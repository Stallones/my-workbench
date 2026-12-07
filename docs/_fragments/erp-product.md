# ERP「产品」域 schema 片段

公共字段见 schema map §0（create_time / update_time / creator / updater / deleted；`BaseDO.java:29-54`，`deleted` 带 `@TableLogic`）。

> 路径缩写：`P = _ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp`；`F = frontend/apps/web-antd/src`；`SQL = backend/sql/mysql/ruoyi-vue-pro.sql`。
>
> 文件缩写：`CommonStatusEnum.java = _ref/ruoyi-vue-pro/yudao-framework/yudao-common/src/main/java/cn/iocoder/yudao/framework/common/enums/CommonStatusEnum.java`；`DictTypeConstants.java = _ref/ruoyi-vue-pro/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/enums/DictTypeConstants.java`；`BaseDO.java = _ref/ruoyi-vue-pro/yudao-framework/yudao-spring-boot-starter-mybatis/src/main/java/cn/iocoder/yudao/framework/mybatis/core/dataobject/BaseDO.java`；`ErpProduct*DO.java` 位于 `P/dal/dataobject/product/`，`ErpProduct*Mapper.java` 位于 `P/dal/mysql/product/`，`ErpProduct*ServiceImpl.java` 位于 `P/service/product/`，`ProductSaveReqVO.java` 与 `ErpProduct*ReqVO/RespVO.java` 位于 `P/controller/admin/product/vo/**`。
>
> 核对说明：
> - 三张表名均与源码 `@TableName` 一致：`erp_product`（`ErpProductDO.java:16`）、`erp_product_category`（`ErpProductCategoryDO.java:14`）、`erp_product_unit`（`ErpProductUnitDO.java:15`），无偏差。
> - 公开 SQL 未收录任何 `erp_*` 建表 DDL（`CREATE TABLE erp_*` 计数为 0）；因此“允许空 / 默认 / varchar 长度 / 既有索引”无法从 DDL 核对，下表按 SaveReqVO 校验与前端表单推断，最终以实际上线 DDL 为准。
> - 三个 DO 均 `extends BaseDO`，无 `tenant_id` 字段；本域所有关联均为逻辑关联，源码未见外键。
> - 侦察清单的部分字段行号与实际文件有 1-4 行偏差（如 `ErpProductDO.name` 实际 :34、`ErpProductUnitDO.id` 实际 :29），本片段均已按实际文件重新核对。
> - 页面菜单（type=2）的 permission 为空，但页面加载调用 page/list 接口强制要求 `erp:product:query` / `erp:product-category:query` / `erp:product-unit:query`；角色授权必须包含对应 query 按钮（菜单 id 600 / 606 / 612），否则页面数据会 403。

## 表 erp_product（产品信息）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/product/ErpProductDO.java:16-84`；Mapper `P/dal/mysql/product/ErpProductMapper.java:20-38`；Controller `P/controller/admin/product/ErpProductController.java:41-103`；前端 `F/views/erp/product/product/data.ts:159-257`、`F/views/erp/product/product/index.vue:62-148`、`F/api/erp/product/product/index.ts:25-61`
- **业务说明**：维护 ERP 产品主数据（条码、分类、单位、规格、保质期、重量及采购/销售/最低价），供采购、销售、库存单据引用。

### 字段

| # | 列名 | Java 字段 | Java 类型 | MySQL 类型建议 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | bigint NOT NULL AUTO_INCREMENT | 否 | AUTO_INCREMENT | 产品编号，主键；`@KeySequence("erp_product_seq")` 仅用于非 MySQL | — | `ErpProductDO.java:29-30`；`ProductSaveReqVO.java:15` |
| 2 | name | name | String | varchar(100)（TODO 长度） | 否（`@NotEmpty`） | 无 | 产品名称 | — | `ErpProductDO.java:34`；`ProductSaveReqVO.java:18-19` |
| 3 | bar_code | barCode | String | varchar(64)（TODO 长度） | 否（`@NotEmpty`） | 无 | 产品条码；无唯一性校验 | — | `ErpProductDO.java:38`；`ProductSaveReqVO.java:22-23` |
| 4 | category_id | categoryId | Long | bigint NOT NULL | 否（`@NotNull`） | 无 | 产品分类编号 | 逻辑关联 `erp_product_category.id`（`ErpProductDO.java:42`） | `ErpProductDO.java:44`；`ProductSaveReqVO.java:26-27` |
| 5 | unit_id | unitId | Long | bigint NOT NULL | 否（`@NotNull`） | 无 | 单位编号 | 逻辑关联 `erp_product_unit.id`（`ErpProductDO.java:48`） | `ErpProductDO.java:50`；`ProductSaveReqVO.java:30-31` |
| 6 | status | status | Integer | tinyint NOT NULL | 否（`@NotNull`） | 0（前端默认 ENABLE；DDL 未确认） | 产品状态，开启/关闭 | `CommonStatusEnum`：0 开启 / 1 关闭（`ErpProductDO.java:54`；`CommonStatusEnum.java:19-20`）；字典 `common_status` | `ErpProductDO.java:56`；`ProductSaveReqVO.java:34-35` |
| 7 | standard | standard | String | varchar(100)（TODO 长度） | 是（无校验） | NULL | 产品规格 | — | `ErpProductDO.java:60`；`ProductSaveReqVO.java:38` |
| 8 | remark | remark | String | varchar(500)（TODO 长度） | 是（无校验） | NULL | 产品备注 | — | `ErpProductDO.java:64`；`ProductSaveReqVO.java:41` |
| 9 | expiry_day | expiryDay | Integer | int NULL | 是（无校验） | NULL | 保质期天数；前端 `min: 0`、`precision: 0` | — | `ErpProductDO.java:68`；`ProductSaveReqVO.java:44`；`product/data.ts:95-97` |
| 10 | weight | weight | BigDecimal | decimal(24,6)（TODO 精度） | 是（无校验） | NULL | 基础重量（kg）；后端无精度校验，前端未设 precision | — | `ErpProductDO.java:72`；`ProductSaveReqVO.java:47`；`product/data.ts:106-107` |
| 11 | purchase_price | purchasePrice | BigDecimal | decimal(24,6)（TODO 精度） | 是（无校验） | NULL | 采购价格，单位：元；前端 `precision: 2` | — | `ErpProductDO.java:76`；`ProductSaveReqVO.java:50`；`product/data.ts:118-120` |
| 12 | sale_price | salePrice | BigDecimal | decimal(24,6)（TODO 精度） | 是（无校验） | NULL | 销售价格，单位：元；前端 `precision: 2` | — | `ErpProductDO.java:80`；`ProductSaveReqVO.java:53`；`product/data.ts:130-132` |
| 13 | min_price | minPrice | BigDecimal | decimal(24,6)（TODO 精度） | 是（无校验） | NULL | 最低价格，单位：元；前端 `precision: 2` | — | `ErpProductDO.java:84`；`ProductSaveReqVO.java:56`；`product/data.ts:142-144` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpProductDO.java:29`）；get/update/delete 的存在性校验均 `selectById`（`ErpProductServiceImpl.java:155,162`；93/102 为 validate 调用点） |
| 普通索引（建议） | category_id | 分页等值过滤（`ErpProductMapper.java:23`）；分类删除前产品计数（`ErpProductMapper.java:28-30`、`ErpProductCategoryServiceImpl.java:73`） |
| 普通索引（建议） | unit_id | 单位删除前产品计数（`ErpProductMapper.java:32-34`、`ErpProductUnitServiceImpl.java:78`） |
| 普通索引（建议） | status | 精简列表按状态查询（`ErpProductMapper.java:36-38`、`ErpProductController.java:84`） |
| 普通索引（建议） | create_time | 分页创建时间区间（`ErpProductMapper.java:24`）；排序 `id DESC`（同文件 :25） |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:product:create | 创建产品 | `ErpProductController.java:43` | 601（type=3，parent_id=599，`SQL:3829`） |
| erp:product:update | 更新产品 | `ErpProductController.java:50` | 602（type=3，parent_id=599，`SQL:3830`） |
| erp:product:delete | 删除产品 | `ErpProductController.java:59` | 603（type=3，parent_id=599，`SQL:3831`） |
| erp:product:query | 获得产品 / 产品分页 | `ErpProductController.java:68,76` | 600（type=3，parent_id=599，`SQL:3828`） |
| erp:product:export | 导出产品 Excel | `ErpProductController.java:94` | 604（type=3，parent_id=599，`SQL:3832`） |

`GET /erp/product/simple-list` 无 `@PreAuthorize`（`ErpProductController.java:81-90`），仅按 `status=ENABLE` 过滤，不列入上表。

`grep -n "erp/product"` 命中的页面菜单为 id 599（type=2，parent_id=598，path=product，component=erp/product/product/index，`SQL:3827`）。

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| common_status | 0 | 开启（已存在） | `CommonStatusEnum.java:19`；`DictTypeConstants.java:11`；`frontend/packages/constants/src/biz-system-enum.ts:4`；SQL 种子已存在 `SQL:561`（dict_type id=5，`SQL:2625`） |
| common_status | 1 | 关闭（已存在） | `CommonStatusEnum.java:20`；`frontend/packages/constants/src/biz-system-enum.ts:5`；SQL 种子已存在 `SQL:562` |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 产品列表 + 新增/编辑弹窗（`F/views/erp/product/product/index.vue`、`F/views/erp/product/product/modules/form.vue`） | `erp/product/product/index`（对应 `views/erp/product/product/index.vue`，可被 `import.meta.glob("../views/**/*.vue")` 命中；`F/router/access.ts:17`；组件串自动补 `.vue`，`frontend/packages/utils/src/helpers/generate-routes-backend.ts:78-86`） | GET `/erp/product/page`（`F/api/erp/product/product/index.ts:26-31`；`index.vue:72-78`）；POST `/erp/product/create`、PUT `/erp/product/update`、GET `/erp/product/get`（`form.vue:50,71`）；DELETE `/erp/product/delete`（`index.vue:54`）；download `/erp/product/export-excel`（`index.vue:33`）；下拉 GET `/erp/product-category/simple-list`（`product/data.ts:47`）、GET `/erp/product-unit/simple-list`（`product/data.ts:64`） | 菜单 id 599；页面 permission 为空；按钮 `erp:product:create`（`index.vue:111`）、`erp:product:update`（:131）、`erp:product:delete`（:139）、`erp:product:export`（:118）；page/get 接口另需 `erp:product:query`（Controller:68,76） |

### TODO

- `bar_code` 与 `name` 在 Service 均无唯一性校验（`ErpProductServiceImpl.java:80-97` 仅有 `TODO 芋艿：校验分类`），是否需要业务唯一键待确认；当前不建议擅自加唯一索引。
- `category_id` / `unit_id` 仅逻辑关联，创建/更新未校验分类与单位是否存在（`ErpProductServiceImpl.java:81,91`），也无外键；是否在 DDL 层加 FK 或仅服务层校验待确认。
- 分页查询无 `status` / `bar_code` 条件（`ErpProductPageReqVO.java:15-26`；前端 `product/data.ts:159-188` 仅有名称/分类），但列表展示状态列；是否需要补状态筛选待确认（影响 `status` 索引收益）。

## 表 erp_product_category（产品分类）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductCategoryDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/product/ErpProductCategoryDO.java:14-54`；Mapper `P/dal/mysql/product/ErpProductCategoryMapper.java:19-32`；Controller `P/controller/admin/product/ErpProductCategoryController.java:39-99`；前端 `F/views/erp/product/category/data.ts:89-150`、`F/views/erp/product/category/index.vue:76-180`、`F/api/erp/product/category/index.ts:16-62`
- **业务说明**：维护 ERP 产品的树形分类（支持父子层级与启停），供产品归属与下拉选择。

### 字段

| # | 列名 | Java 字段 | Java 类型 | MySQL 类型建议 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | bigint NOT NULL AUTO_INCREMENT | 否 | AUTO_INCREMENT | 分类编号，主键；`@KeySequence("erp_product_category_seq")` 仅用于非 MySQL | — | `ErpProductCategoryDO.java:29-30`；`ErpProductCategorySaveReqVO.java:13` |
| 2 | parent_id | parentId | Long | bigint NOT NULL | 否（`@NotNull`） | 0（根分类业务约定；DDL 未确认） | 父分类编号；`PARENT_ID_ROOT = 0L` | 自关联 `erp_product_category.id`；根值 0（`ErpProductCategoryDO.java:24`） | `ErpProductCategoryDO.java:34`；`ErpProductCategorySaveReqVO.java:16-17` |
| 3 | name | name | String | varchar(100)（TODO 长度） | 否（`@NotEmpty`） | 无 | 分类名称 | — | `ErpProductCategoryDO.java:38`；`ErpProductCategorySaveReqVO.java:20-21` |
| 4 | code | code | String | varchar(64)（TODO 长度） | 否（`@NotEmpty`） | 无 | 分类编码；无唯一性校验 | — | `ErpProductCategoryDO.java:42`；`ErpProductCategorySaveReqVO.java:24-25` |
| 5 | sort | sort | Integer | int NOT NULL | 否（`@NotNull`） | 未知（DDL 未确认） | 分类排序 | — | `ErpProductCategoryDO.java:46`；`ErpProductCategorySaveReqVO.java:28-29`；`category/data.ts:69` |
| 6 | status | status | Integer | tinyint NOT NULL | 否（`@NotNull`） | 0（前端默认 ENABLE；DDL 未确认） | 开启状态 | `CommonStatusEnum`：0 开启 / 1 关闭（`ErpProductCategoryDO.java:50`）；字典 `common_status` | `ErpProductCategoryDO.java:52`；`ErpProductCategorySaveReqVO.java:32-33` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpProductCategoryDO.java:29`）；get/update/delete 的存在性校验均 `selectById`（`ErpProductCategoryServiceImpl.java:81,136`；53/67 为 validate 调用点，95 为父分类校验） |
| 唯一索引（业务建议，逻辑删除冲突见跨表 TODO） | (parent_id, name) | 同一父分类下名称唯一校验（`ErpProductCategoryServiceImpl.java:120-132` 调用 `selectByParentIdAndName`，`ErpProductCategoryMapper.java:26-28`） |
| 普通索引（建议） | status | 列表 status 等值过滤并按 id 倒序（`ErpProductCategoryMapper.java:19-24`）；simple-list 固定 `status=0`（`ErpProductCategoryController.java:83-84`） |

说明：若采纳 `(parent_id, name)` 唯一索引，其最左前缀可覆盖 `selectCountByParentId`（`ErpProductCategoryMapper.java:30-32`）；若最终不加唯一索引，应补普通索引 `parent_id`。

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:product-category:create | 创建产品分类 | `ErpProductCategoryController.java:41` | 607（type=3，parent_id=605，`SQL:3835`） |
| erp:product-category:update | 更新产品分类 | `ErpProductCategoryController.java:48` | 608（type=3，parent_id=605，`SQL:3836`） |
| erp:product-category:delete | 删除产品分类 | `ErpProductCategoryController.java:57` | 609（type=3，parent_id=605，`SQL:3837`） |
| erp:product-category:query | 获得产品分类 / 产品分类列表 | `ErpProductCategoryController.java:66,74` | 606（type=3，parent_id=605，`SQL:3834`） |
| erp:product-category:export | 导出产品分类 Excel | `ErpProductCategoryController.java:91` | 610（type=3，parent_id=605，`SQL:3838`） |

`GET /erp/product-category/simple-list` 无 `@PreAuthorize`（`ErpProductCategoryController.java:80-87`）。但分类表单的上级下拉调用的是 `/erp/product-category/list`（`category/data.ts:30`），因此新增/编辑分类实际还需要 `erp:product-category:query`。

`grep -n "erp/product"` 命中的页面菜单为 id 605（type=2，parent_id=598，path=product-category，component=erp/product/category/index，`SQL:3833`）。

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| common_status | 0 | 开启（已存在） | `CommonStatusEnum.java:19`；`DictTypeConstants.java:11`；`frontend/packages/constants/src/biz-system-enum.ts:4`；SQL 种子已存在 `SQL:561`（dict_type id=5，`SQL:2625`） |
| common_status | 1 | 关闭（已存在） | `CommonStatusEnum.java:20`；`frontend/packages/constants/src/biz-system-enum.ts:5`；SQL 种子已存在 `SQL:562` |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 产品分类树形列表 + 新增/编辑弹窗（`F/views/erp/product/category/index.vue`、`F/views/erp/product/category/modules/form.vue`） | `erp/product/category/index`（对应 `views/erp/product/category/index.vue`，可被 `import.meta.glob("../views/**/*.vue")` 命中；`F/router/access.ts:17`；组件串自动补 `.vue`，`generate-routes-backend.ts:78-86`） | GET `/erp/product-category/list`（无分页，`index.vue:88-90`；`F/api/erp/product/category/index.ts:17-22`）；POST create / PUT update / GET get（`form.vue:52-54,77`）；DELETE delete（`index.vue:68`）；download export-excel（`index.vue:42`）；父级下拉再次调用 GET `/erp/product-category/list`（`category/data.ts:30`） | 菜单 id 605；页面 permission 为空；按钮 `erp:product-category:create`（`index.vue:130,155` 新建/新增下级）、`erp:product-category:update`（:162）、`erp:product-category:delete`（:170）、`erp:product-category:export`（:137）；list/get 接口另需 `erp:product-category:query`（Controller:66,74） |

### TODO

- `code` 只有 `@NotEmpty`，无唯一性/格式校验（`ErpProductCategoryServiceImpl.java:120-132` 只校验 `parent_id + name`）；是否需要业务唯一待确认；当前不建议擅自加唯一索引。

## 表 erp_product_unit（产品单位）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductUnitDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/product/ErpProductUnitDO.java:15-39`；Mapper `P/dal/mysql/product/ErpProductUnitMapper.java:20-33`；Controller `P/controller/admin/product/ErpProductUnitController.java:41-100`；前端 `F/views/erp/product/unit/data.ts:44-103`、`F/views/erp/product/unit/index.vue:62-147`、`F/api/erp/product/unit/index.ts:14-54`
- **业务说明**：维护产品计量单位（如个、箱、kg），供产品主数据与单据明细使用。

### 字段

| # | 列名 | Java 字段 | Java 类型 | MySQL 类型建议 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | bigint NOT NULL AUTO_INCREMENT | 否 | AUTO_INCREMENT | 单位编号，主键；`@KeySequence("erp_product_unit_seq")` 仅用于非 MySQL | — | `ErpProductUnitDO.java:28-29`；`ErpProductUnitSaveReqVO.java:15` |
| 2 | name | name | String | varchar(50)（TODO 长度） | 否（`@NotEmpty`） | 无 | 单位名字；Service 做名称唯一校验 | — | `ErpProductUnitDO.java:33`；`ErpProductUnitSaveReqVO.java:18-19` |
| 3 | status | status | Integer | tinyint NOT NULL | 否（`@NotNull`） | 0（前端默认 ENABLE；DDL 未确认） | 单位状态 | `CommonStatusEnum`：0 开启 / 1 关闭；DO 无枚举注释，但 SaveReqVO 有 `@InEnum(CommonStatusEnum.class)`（`ErpProductUnitSaveReqVO.java:23`）；字典 `common_status` | `ErpProductUnitDO.java:37`；`ErpProductUnitSaveReqVO.java:22-24` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpProductUnitDO.java:28`）；get/update/delete 的存在性校验均 `selectById`（`ErpProductUnitServiceImpl.java:86,93`；50/76 为 validate 调用点） |
| 唯一索引（业务建议，逻辑删除冲突见跨表 TODO） | name | 名称唯一校验（`ErpProductUnitServiceImpl.java:58-71` 调用 `selectByName`，`ErpProductUnitMapper.java:27-29`） |
| 普通索引（建议） | status | 分页 status 等值过滤（`ErpProductUnitMapper.java:20-25`）；精简列表按状态查询（`:31-33`、`ErpProductUnitController.java:85`） |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:product-unit:create | 创建产品单位 | `ErpProductUnitController.java:43` | 613（type=3，parent_id=611，`SQL:3841`） |
| erp:product-unit:update | 更新产品单位 | `ErpProductUnitController.java:50` | 614（type=3，parent_id=611，`SQL:3842`） |
| erp:product-unit:delete | 删除产品单位 | `ErpProductUnitController.java:59` | 615（type=3，parent_id=611，`SQL:3843`） |
| erp:product-unit:query | 获得产品单位 / 产品单位分页 | `ErpProductUnitController.java:68,76` | 612（type=3，parent_id=611，`SQL:3840`） |
| erp:product-unit:export | 导出产品单位 Excel | `ErpProductUnitController.java:91` | 616（type=3，parent_id=611，`SQL:3844`） |

`GET /erp/product-unit/simple-list` 无 `@PreAuthorize`（`ErpProductUnitController.java:82-87`），不列入上表。

`grep -n "erp/product"` 命中的页面菜单为 id 611（type=2，parent_id=598，path=unit，component=erp/product/unit/index，`SQL:3839`）。

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| common_status | 0 | 开启（已存在） | `CommonStatusEnum.java:19`；`DictTypeConstants.java:11`；`frontend/packages/constants/src/biz-system-enum.ts:4`；SQL 种子已存在 `SQL:561`（dict_type id=5，`SQL:2625`） |
| common_status | 1 | 关闭（已存在） | `CommonStatusEnum.java:20`；`frontend/packages/constants/src/biz-system-enum.ts:5`；SQL 种子已存在 `SQL:562` |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 产品单位列表 + 新增/编辑弹窗（`F/views/erp/product/unit/index.vue`、`F/views/erp/product/unit/modules/form.vue`） | `erp/product/unit/index`（对应 `views/erp/product/unit/index.vue`，可被 `import.meta.glob("../views/**/*.vue")` 命中；`F/router/access.ts:17`；组件串自动补 `.vue`，`generate-routes-backend.ts:78-86`） | GET `/erp/product-unit/page`（`index.vue:72-78`；`F/api/erp/product/unit/index.ts:15-20`）；POST create / PUT update / GET get（`form.vue:51-53,74`）；DELETE delete（`index.vue:54`）；download export-excel（`index.vue:33`） | 菜单 id 611；页面 permission 为空；按钮 `erp:product-unit:create`（`index.vue:110`）、`erp:product-unit:update`（:130）、`erp:product-unit:delete`（:138）、`erp:product-unit:export`（:117）；page/get 接口另需 `erp:product-unit:query`（Controller:68,76） |

### TODO

- 表无 `sort` 字段，列表固定按 `id DESC`（`ErpProductUnitMapper.java:20-25`）；是否需要显示顺序字段待确认。

## 跨表 TODO

- 公开 SQL 无 `erp_*` DDL；三张表的“允许空 / 默认 / varchar 长度 / 既有索引”均未核实，需以实际上线 DDL 为准。
- 金额列 `purchase_price` / `sale_price` / `min_price` 建议 `decimal(24,6)` 为占位；源码无精度校验，前端仅 `precision: 2`（`product/data.ts:118-120,130-132,142-144`）；需确认 DB scale（2 还是 6）。
- `weight` 为 `BigDecimal`，后端无精度校验，前端未设置 precision（`product/data.ts:106-107`）；需确认小数位。
- 三张表均使用逻辑删除（`BaseDO.deleted`，`BaseDO.java:53`，DDL 建议 `bit(1)`）。若对 `erp_product_category` 加 `UNIQUE(parent_id, name)`、对 `erp_product_unit` 加 `UNIQUE(name)`，逻辑删除后的同名记录仍会占用唯一键，重建会失败；需确认唯一性策略（物理删除 / 唯一键含 `deleted_time` / 仅服务层校验）。
- 菜单 id 与 component 字符串取自公开 SQL 种子（`SQL:3826-3844`，页面菜单 599/605/611，按钮菜单 600-604/606-610/612-616）；实际部署的 `system_menu` 可能不同，需以运行库为准。

## 校验记录

- fixed：`erp:product-category:delete` 来源行号由 `ErpProductCategoryController.java:58` 改为 `:57`（复核：54=@DeleteMapping、57=@PreAuthorize、58=方法签名）。
- fixed：`erp_product_category.sort` 默认值由“0（前端 `min: 0`）”改为“未知（DDL 未确认）”（复核：`category/data.ts:63-73` 仅 `min: 0` 与 `rules: 'required'`，无默认值；DO 与 Service 未设默认；公开 SQL 无 `erp_*` DDL）。
- fixed：三张表主键索引依据中的 `selectById` 行号改为实际位置（产品 `ErpProductServiceImpl.java:155,162`、分类 `:81,136`、单位 `:86,93`），并将原 93/102、53/67、50/76 标注为 validate 调用点（分类 95 为父分类校验）。
