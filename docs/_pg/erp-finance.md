# ERP「财务」域 schema 片段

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

## 表 erp_account（结算账户）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO`（extends BaseDO）
- **来源**：DO `$ERP/dal/dataobject/finance/ErpAccountDO.java:14`；Mapper `$ERP/dal/mysql/finance/ErpAccountMapper.java:20`；Controller `$ERP/controller/admin/finance/ErpAccountController.java:35`；前端 `$WEB/views/erp/finance/account/index.vue:1`、`$WEB/views/erp/finance/account/data.ts:95`、`$WEB/api/erp/finance/account/index.ts:19`
- **业务说明**：维护收付款使用的结算账户；`/simple-list` 只返回开启账户供下拉选择，默认账户切换由 Service 在应用层保证同一时间仅一个默认账户。

### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 | 否（主键） | 序列取号（`@TableId` 默认，序列 `erp_account_seq`） | 结算账户编号 | — | `ErpAccountDO.java:27-28` |
| 2 | name | name | String | varchar(64)（长度 TODO） | 否（`@NotEmpty`） | 未知 | 账户名称 | — | `ErpAccountDO.java:32`；`ErpAccountSaveReqVO.java:18-19` |
| 3 | no | no | String | varchar(64)（长度 TODO） | 未知（无校验） | 未知 | 账户编码 | — | `ErpAccountDO.java:36`；`ErpAccountSaveReqVO.java:22` |
| 4 | remark | remark | String | varchar(500)（长度 TODO） | 未知（无校验，建议允许 NULL） | 未知（建议 NULL） | 备注 | — | `ErpAccountDO.java:40` |
| 5 | status | status | Integer | int2 | 否（`@NotNull` + `@InEnum(CommonStatusEnum.class)`） | 未知（前端表单默认 0=开启） | 开启状态 | `CommonStatusEnum`：0 开启 / 1 关闭；字典 `common_status` | `ErpAccountDO.java:46`；`ErpAccountSaveReqVO.java:28-29` |
| 6 | sort | sort | Integer | int4 | 否（`@NotNull`） | 未知（前端表单默认 0） | 排序 | — | `ErpAccountDO.java:50`；`ErpAccountSaveReqVO.java:33` |
| 7 | default_status | defaultStatus | Boolean | bool | 未知（SaveReqVO 无该字段，仅 `/update-default-status` 可改） | false（建议；Boolean 对应 PG bool，不能写 0） | 是否默认 | — | `ErpAccountDO.java:54`；`ErpAccountController.java:57-67` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 唯一索引（建议，待业务确认） | `erp_account(no)` | 账户编码业务上应唯一；但源码创建/更新均未校验唯一性（`ErpAccountServiceImpl.java:33-48` 无 `selectByNo`），不能视为已确认约束 |
| 普通索引（建议） | `erp_account(status)` | `selectListByStatus` → `WHERE status = ?`（`ErpAccountMapper.java:32-34`），被 `/simple-list` 调用（`ErpAccountController.java:90`） |
| 普通索引（建议） | `erp_account(default_status)` | `selectByDefaultStatus` → `WHERE default_status = true`（`ErpAccountMapper.java:28-30`），默认账户切换时调用（`ErpAccountServiceImpl.java:57`） |
| 普通索引（建议） | `erp_account(remark)` | 分页条件 `remark = ?`（`ErpAccountMapper.java:24`） |
| 不建议单列索引 | `erp_account(name)`、`erp_account(no)` | 分页使用 `LIKE '%?%'`（`ErpAccountMapper.java:22-23`），前后模糊无法有效利用 B-Tree；如确有需要另行评估前缀/全文索引 |
| 主键已覆盖 | `erp_account(id)` | 分页 `ORDER BY id DESC`（`ErpAccountMapper.java:25`）由主键覆盖 |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:account:create | 创建结算账户 | `ErpAccountController.java:44` | 682（`$SQL:3639`） |
| erp:account:update | 更新结算账户 | `ErpAccountController.java:51` | 683（`$SQL:3640`） |
| erp:account:delete | 删除结算账户 | `ErpAccountController.java:72` | 684（`$SQL:3641`） |
| erp:account:query | 查询结算账户详情、分页 | `ErpAccountController.java:81,97` | 681（`$SQL:3638`） |
| erp:account:export | 导出结算账户 Excel | `ErpAccountController.java:105` | 685（`$SQL:3642`） |
| （无，未加 @PreAuthorize） | 更新默认状态 `/update-default-status` | `ErpAccountController.java:57-67` | — |
| （无，未加 @PreAuthorize） | 精简列表 `/simple-list` | `ErpAccountController.java:87-93` | — |

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| common_status | 0 | 开启 | `$SQL:761`；`$WEB/views/erp/finance/account/data.ts:35,162`（已存在） |
| common_status | 1 | 关闭 | `$SQL:762`；`$WEB/views/erp/finance/account/data.ts:35,162`（已存在） |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 结算账户列表页（`$WEB/views/erp/finance/account/index.vue`） | `erp/finance/account/index`（菜单 680，`$SQL:3637`） | GET `/erp/account/page`；DELETE `/erp/account/delete`；GET `/erp/account/export-excel`；PUT `/erp/account/update-default-status`（index.vue:12-16,34,55,75,93；`$WEB/api/erp/finance/account/index.ts:19-61`） | 菜单 680 的 permission 为空；按钮 `erp:account:create`（index.vue:131）、`erp:account:export`（:138）、`erp:account:update`（:151）、`erp:account:delete`（:159）；分页/详情接口另要求 `erp:account:query`（Controller:81,97） |
| 结算账户表单弹窗（`$WEB/views/erp/finance/account/modules/form.vue`） | 无独立菜单（index.vue:22-25 引入） | GET `/erp/account/get`；POST `/erp/account/create`；PUT `/erp/account/update`（form.vue:11-15,51,72） | 继承列表页菜单 680 与按钮权限 |

### TODO

- 公开 SQL 无 `erp_account` 建表 DDL：`varchar` 长度、允许空、默认值、现有索引均未知；`name/no` 建议 `varchar(64)`、`remark` 建议 `varchar(500)` 仅为建议，需以真实 DDL/业务确认。
- `no` 未做唯一性与非空校验（`ErpAccountServiceImpl.java:33-48`）；账户编码是否应唯一且必填待确认，若需要应补唯一索引。
- 默认账户仅由 Service 应用层保证（先关旧默认再置新默认，`ErpAccountServiceImpl.java:51-64`），DB 无约束；若存在多条 `default_status=true`，`selectOne` 会抛异常（`ErpAccountMapper.java:28-30`）。PG 支持部分唯一索引（`UNIQUE (...) WHERE deleted = 0`），是否需要额外约束/改为其他方案待确认。
- `/update-default-status` 未加 `@PreAuthorize`（`ErpAccountController.java:57-67`），且 `@Parameters` 声明 `status` 而实际参数是 `defaultStatus`（:59-64）；应使用哪个权限串、接口文档如何修正待确认。
- `/simple-list` 未加权限注解且方法名为 `getWarehouseSimpleList`（`ErpAccountController.java:87-93`，仓库复制痕迹）；是否允许所有登录用户访问待确认。
- 账户页未定义 `defineOptions({ name: ... })`（`$WEB/views/erp/finance/account/index.vue:1-21`），而菜单 `component_name=ErpAccount`（`$SQL:3637`）；keep-alive 名称一致性待运行时确认。

## 表 erp_finance_payment（付款单）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinancePaymentDO`（extends BaseDO）
- **来源**：DO `$ERP/dal/dataobject/finance/ErpFinancePaymentDO.java:18`；Mapper `$ERP/dal/mysql/finance/ErpFinancePaymentMapper.java:21`；Controller `$ERP/controller/admin/finance/ErpFinancePaymentController.java:45`；前端 `$WEB/views/erp/finance/payment/index.vue:25`、`$WEB/views/erp/finance/payment/data.ts:229`、`$WEB/api/erp/finance/payment/index.ts:44`
- **业务说明**：采购付款单主表；创建/更新/删除付款单时按明细 `(biz_id, biz_type)` 的 `SUM(payment_price)` 回写采购入库/退货的付款/退款金额；审核仅变更 `status`；付款账户仅为付款来源字段，明细校验仅要求供应商一致。

### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 | 否（主键） | 序列取号（`@TableId` 默认，序列 `erp_finance_payment_seq`） | 编号 | — | `ErpFinancePaymentDO.java:31-32` |
| 2 | no | no | String | varchar(32)（长度 TODO） | 未知（后端生成，建议 NOT NULL） | 未知 | 付款单号，`FKD + yyyyMMdd + 6 位自增` | — | `ErpFinancePaymentDO.java:36`；`ErpNoRedisDAO.java:70,80,86-94` |
| 3 | status | status | Integer | int2 | 未知（创建时服务端写入 10，建议 NOT NULL） | 未知 | 付款状态 | `ErpAuditStatus`：10 未审核 / 20 已审核；字典 `erp_audit_status` | `ErpFinancePaymentDO.java:42`；`ErpFinancePaymentServiceImpl.java:92-93`；`ErpFinancePaymentRespVO.java:30-32` |
| 4 | payment_time | paymentTime | LocalDateTime | timestamp | 否（`@NotNull`） | 未知 | 付款时间 | — | `ErpFinancePaymentDO.java:46`；`ErpFinancePaymentSaveReqVO.java:21-22` |
| 5 | finance_user_id | financeUserId | Long | int8 | 未知（无 `@NotNull`） | 未知 | 财务人员编号 | `AdminUserDO.id` | `ErpFinancePaymentDO.java:48-52` |
| 6 | supplier_id | supplierId | Long | int8 | 否（`@NotNull`） | 未知 | 供应商编号 | `ErpSupplierDO#getId()` | `ErpFinancePaymentDO.java:54-58`；`ErpFinancePaymentSaveReqVO.java:28-29` |
| 7 | account_id | accountId | Long | int8 | 否（`@NotNull`） | 未知 | 付款账户编号 | `ErpAccountDO#getId()` | `ErpFinancePaymentDO.java:60-64`；`ErpFinancePaymentSaveReqVO.java:32-33` |
| 8 | total_price | totalPrice | BigDecimal | numeric(24,6)（精度/单位 TODO） | 未知（服务端按明细求和写入） | 未知 | 合计价格；DO 注释“元”，实际由明细本次付款（明细注释“分”）求和 | — | `ErpFinancePaymentDO.java:66-69`；`ErpFinancePaymentServiceImpl.java:135-138` |
| 9 | discount_price | discountPrice | BigDecimal | numeric(24,6)（精度/单位 TODO） | 否（`@NotNull`） | 未知 | 优惠金额；DO 注释“元” | — | `ErpFinancePaymentDO.java:71-73`；`ErpFinancePaymentSaveReqVO.java:35-37` |
| 10 | payment_price | paymentPrice | BigDecimal | numeric(24,6)（精度/单位 TODO） | 未知（服务端计算写入） | 未知 | 实付金额；DO 注释“分”，公式 `paymentPrice = totalPrice - discountPrice`（单位矛盾见 TODO） | — | `ErpFinancePaymentDO.java:74-79`；`ErpFinancePaymentServiceImpl.java:137-138` |
| 11 | remark | remark | String | varchar(500)（长度 TODO） | 未知（无校验，建议允许 NULL） | 未知（建议 NULL） | 备注 | — | `ErpFinancePaymentDO.java:84` |

### 索引/唯一键建议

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

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:finance-payment:create | 创建付款单 | `ErpFinancePaymentController.java:61` | 723（`$SQL:3680`） |
| erp:finance-payment:update | 更新付款单 | `ErpFinancePaymentController.java:68` | 724（`$SQL:3681`） |
| erp:finance-payment:update-status | 审核/反审核付款单 | `ErpFinancePaymentController.java:76` | 727（`$SQL:3684`） |
| erp:finance-payment:delete | 删除付款单 | `ErpFinancePaymentController.java:86` | 725（`$SQL:3682`） |
| erp:finance-payment:query | 查询付款单详情、分页 | `ErpFinancePaymentController.java:95,108` | 722（`$SQL:3679`） |
| erp:finance-payment:export | 导出付款单 Excel | `ErpFinancePaymentController.java:116` | 726（`$SQL:3683`） |

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| erp_audit_status | 10 | 未审核 | `$SQL:1068`；`$WEB/views/erp/finance/payment/data.ts:306,396`；`ErpFinancePaymentRespVO.java:30-32`（已存在） |
| erp_audit_status | 20 | 已审核 | `$SQL:1069`；`$WEB/views/erp/finance/payment/data.ts:306,396`；`ErpFinancePaymentRespVO.java:30-32`（已存在） |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 付款单列表页（`$WEB/views/erp/finance/payment/index.vue`） | `erp/finance/payment/index`（菜单 721，`$SQL:3678`） | GET `/erp/finance-payment/page`、GET `/erp/finance-payment/get`、POST `/erp/finance-payment/create`、PUT `/erp/finance-payment/update`、PUT `/erp/finance-payment/update-status`、DELETE `/erp/finance-payment/delete`、GET `/erp/finance-payment/export-excel`（`$WEB/api/erp/finance/payment/index.ts:44-95`）；筛选/表单另用 GET `/erp/account/simple-list`（data.ts:125,296）、GET `/erp/supplier/simple-list`（data.ts:257）、GET `/system/user/simple-list`（data.ts:270,283） | 菜单 721 permission 为空；按钮 `erp:finance-payment:create`（index.vue:153）、`erp:finance-payment:export`（:160）、`erp:finance-payment:delete`（:169,215）、`erp:finance-payment:query`（:185）、`erp:finance-payment:update`（:192）、`erp:finance-payment:update-status`（:200） |
| 付款单表单弹窗（`$WEB/views/erp/finance/payment/modules/form.vue`） | 无独立菜单（index.vue:25 引入） | 同主表 create/update/get；新增默认账户 GET `/erp/account/simple-list`（form.vue:156）；明细选择 GET `/erp/purchase-in/page`（附加 `paymentEnable: true`，purchase-in-select.vue:35-39）、GET `/erp/purchase-return/page`（附加 `refundEnable: true`，sale-return-select.vue:35-39） | 继承列表页菜单 721 与按钮权限 |

### TODO

- 公开 SQL 无 `erp_finance_payment` 建表 DDL：`varchar` 长度、允许空、默认值、现有索引均未知；`no` 建议 `varchar(32)`、`remark` 建议 `varchar(500)` 仅为建议。
- 金额单位矛盾：主表 `totalPrice/discountPrice` 注释“元”、`paymentPrice` 注释“分”（`ErpFinancePaymentDO.java:66-79`），RespVO 的 `paymentPrice` 又写“元”（`ErpFinancePaymentRespVO.java:64-66`），而 Service 用明细 `paymentPrice`（明细注释“分”）求和赋给 `totalPrice`（`ErpFinancePaymentServiceImpl.java:135-138`）；统一以元还是分为准、`numeric(24,6)` 精度均待确认。
- 前端有 `fileUrl` 上传字段（`$WEB/views/erp/finance/payment/data.ts:88-110`；`$WEB/api/erp/finance/payment/index.ts:18`；`modules/form.vue:27,37`），但后端 DO/RespVO/SaveReqVO 均无 `fileUrl`，按源码映射无对应列；是否需要新增 `file_url` 待确认。
- 分页入参 `financeUserId` 是 `String`（`ErpFinancePaymentPageReqVO.java:34`），DO 是 `Long`（`ErpFinancePaymentDO.java:52`）；绑定是否应改 `Long`、列类型是否为 `int8` 待确认。
- 审核接口未校验 `status` 必须是 `ErpAuditStatus` 的 10/20（`ErpFinancePaymentServiceImpl.java:141-157`），传任意整数会写入；是否需要 enum 校验或 DB CHECK 待确认。
- 明细未按业务单据去重：前端重复添加同一单据会直接 push（`payment/modules/item-form.vue:122-166`），后端也无唯一约束；是否允许同一 `(biz_type,biz_id)` 在多张付款单/同一付款单重复出现待确认。
- 前端 `accountId` 未标必填（`$WEB/views/erp/finance/payment/data.ts:117-129`），后端 SaveReqVO 为 `@NotNull`（`ErpFinancePaymentSaveReqVO.java:32-33`）；是否补前端必填校验待确认。

## 表 erp_finance_payment_item（付款项）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinancePaymentItemDO`（extends BaseDO）
- **来源**：DO `$ERP/dal/dataobject/finance/ErpFinancePaymentItemDO.java:17`；Mapper `$ERP/dal/mysql/finance/ErpFinancePaymentItemMapper.java:23`；Controller 无独立 Controller，随 `ErpFinancePaymentController.java:45`；前端 `$WEB/views/erp/finance/payment/data.ts:183`、`$WEB/views/erp/finance/payment/modules/item-form.vue:122`、`$WEB/api/erp/finance/payment/index.ts:30`
- **业务说明**：付款单明细；按采购入库/采购退货单据记录应付、已付、本次付款金额，并作为付款金额汇总与业务单据回写的来源。

### 字段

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

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 普通索引（建议） | `erp_finance_payment_item(payment_id)` | `selectListByPaymentId` / `selectListByPaymentIds`（`ErpFinancePaymentItemMapper.java:23-29`）；分页 LEFT JOIN 条件 `item.payment_id = payment.id`（`ErpFinancePaymentMapper.java:33`） |
| 复合索引（建议） | `erp_finance_payment_item(biz_id, biz_type)` | 业务金额汇总 `WHERE biz_id = ? AND biz_type = ?`（`ErpFinancePaymentItemMapper.java:31-42`） |
| 普通索引（建议） | `erp_finance_payment_item(biz_no)` | 分页按 `item.biz_no = ?` 过滤（`ErpFinancePaymentMapper.java:32-35`） |
| 唯一索引（建议，待业务确认） | `erp_finance_payment_item(payment_id, biz_type, biz_id)` | 防止同一付款单重复添加同一业务单据；源码未校验且前端不去重（`payment/modules/item-form.vue:122-166`），不能视为已确认约束 |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| （无独立权限串，随主表 Controller） | 付款项无独立接口，全部通过 `/erp/finance-payment/*` 读写 | `ErpFinancePaymentController.java:45,59-124` | —（随主表菜单 721 与按钮 722-727） |

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| （无） | — | — | `bizType` 使用 `ErpBizTypeEnum` 枚举，源码与前端均未走 dict_type；付款状态本地硬编码见 `payment/data.ts:434-440` |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 付款明细子表（`$WEB/views/erp/finance/payment/modules/item-form.vue`） | 无独立菜单（由 `payment/modules/form.vue:22,184` 引入） | 无直接 API；数据随父表单 POST `/erp/finance-payment/create`、PUT `/erp/finance-payment/update` 提交；子单据选择 GET `/erp/purchase-in/page`（`paymentEnable: true`，payment/modules/purchase-in-select.vue:35-39）、GET `/erp/purchase-return/page`（`refundEnable: true`，payment/modules/sale-return-select.vue:35-39） | 随付款单页面（菜单 721；`erp:finance-payment:*`） |

### TODO

- 公开 SQL 无 `erp_finance_payment_item` 建表 DDL：允许空、默认值、现有索引均未知；金额 `numeric(24,6)` 精度与单位沿用主表 TODO。
- `id` 注释为“入库项编号”（`ErpFinancePaymentItemDO.java:27-29`），疑为从入库明细复制；字段含义确认（不影响列名）。
- `paidPrice` 仅透传保存，不参与任何计算或校验（`ErpFinancePaymentServiceImpl.java:159-175`；`ErpFinancePaymentSaveReqVO.java:62-63`）；它是历史快照还是应实时计算/校验待确认。
- 无 `(payment_id, biz_type, biz_id)` 唯一约束，前端也不去重；是否需要 DB 唯一键待业务确认。

## 表 erp_finance_receipt（收款单）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinanceReceiptDO`（extends BaseDO）
- **来源**：DO `$ERP/dal/dataobject/finance/ErpFinanceReceiptDO.java:18`；Mapper `$ERP/dal/mysql/finance/ErpFinanceReceiptMapper.java:21`；Controller `$ERP/controller/admin/finance/ErpFinanceReceiptController.java:45`；前端 `$WEB/views/erp/finance/receipt/index.vue:25`、`$WEB/views/erp/finance/receipt/data.ts:229`、`$WEB/api/erp/finance/receipt/index.ts:44`
- **业务说明**：销售收款单主表；创建/更新/删除收款单时按明细 `(biz_id, biz_type)` 的 `SUM(receipt_price)` 回写销售出库/退货的收款/退款金额；审核仅变更 `status`；收款账户仅为收款来源字段，明细校验仅要求客户一致。

### 字段

| # | 列名 | Java 字段 | Java 类型 | PostgreSQL 类型 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | int8 | 否（主键） | 序列取号（`@TableId` 默认，序列 `erp_finance_receipt_seq`） | 编号 | — | `ErpFinanceReceiptDO.java:31-32` |
| 2 | no | no | String | varchar(32)（长度 TODO） | 未知（后端生成，建议 NOT NULL） | 未知 | 收款单号，`SKD + yyyyMMdd + 6 位自增` | — | `ErpFinanceReceiptDO.java:36`；`ErpNoRedisDAO.java:74,80,86-94` |
| 3 | status | status | Integer | int2 | 未知（创建时服务端写入 10，建议 NOT NULL） | 未知 | 收款状态 | `ErpAuditStatus`：10 未审核 / 20 已审核；字典 `erp_audit_status` | `ErpFinanceReceiptDO.java:42`；`ErpFinanceReceiptServiceImpl.java:92-93`；`ErpFinanceReceiptRespVO.java:30-32` |
| 4 | receipt_time | receiptTime | LocalDateTime | timestamp | 否（`@NotNull`） | 未知 | 收款时间 | — | `ErpFinanceReceiptDO.java:46`；`ErpFinanceReceiptSaveReqVO.java:21-22` |
| 5 | finance_user_id | financeUserId | Long | int8 | 未知（无 `@NotNull`） | 未知 | 财务人员编号 | `AdminUserDO.id` | `ErpFinanceReceiptDO.java:48-52` |
| 6 | customer_id | customerId | Long | int8 | 否（`@NotNull`） | 未知 | 客户编号 | `ErpCustomerDO#getId()` | `ErpFinanceReceiptDO.java:54-58`；`ErpFinanceReceiptSaveReqVO.java:28-29` |
| 7 | account_id | accountId | Long | int8 | 否（`@NotNull`） | 未知 | 收款账户编号 | `ErpAccountDO#getId()` | `ErpFinanceReceiptDO.java:60-64`；`ErpFinanceReceiptSaveReqVO.java:32-33` |
| 8 | total_price | totalPrice | BigDecimal | numeric(24,6)（精度/单位 TODO） | 未知（服务端按明细求和写入） | 未知 | 合计价格；DO 注释“元”，实际由明细本次收款（明细注释“分”）求和 | — | `ErpFinanceReceiptDO.java:66-69`；`ErpFinanceReceiptServiceImpl.java:135-138` |
| 9 | discount_price | discountPrice | BigDecimal | numeric(24,6)（精度/单位 TODO） | 否（`@NotNull`） | 未知 | 优惠金额；DO 注释“元” | — | `ErpFinanceReceiptDO.java:71-73`；`ErpFinanceReceiptSaveReqVO.java:35-37` |
| 10 | receipt_price | receiptPrice | BigDecimal | numeric(24,6)（精度/单位 TODO） | 未知（服务端计算写入） | 未知 | 实收金额；DO 注释为“实付金额，单位：分”（疑复制痕迹），公式 `receiptPrice = totalPrice - discountPrice`（单位矛盾见 TODO） | — | `ErpFinanceReceiptDO.java:74-79`；`ErpFinanceReceiptServiceImpl.java:137-138` |
| 11 | remark | remark | String | varchar(500)（长度 TODO） | 未知（无校验，建议允许 NULL） | 未知（建议 NULL） | 备注 | — | `ErpFinanceReceiptDO.java:84` |

### 索引/唯一键建议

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

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:finance-receipt:create | 创建收款单 | `ErpFinanceReceiptController.java:61` | 730（`$SQL:3687`） |
| erp:finance-receipt:update | 更新收款单 | `ErpFinanceReceiptController.java:68` | 731（`$SQL:3688`） |
| erp:finance-receipt:update-status | 审核/反审核收款单 | `ErpFinanceReceiptController.java:76` | 734（`$SQL:3691`） |
| erp:finance-receipt:delete | 删除收款单 | `ErpFinanceReceiptController.java:86` | 732（`$SQL:3689`） |
| erp:finance-receipt:query | 查询收款单详情、分页 | `ErpFinanceReceiptController.java:95,108` | 729（`$SQL:3686`） |
| erp:finance-receipt:export | 导出收款单 Excel | `ErpFinanceReceiptController.java:116` | 733（`$SQL:3690`） |

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| erp_audit_status | 10 | 未审核 | `$SQL:1068`；`$WEB/views/erp/finance/receipt/data.ts:306,396`；`ErpFinanceReceiptRespVO.java:30-32`（已存在） |
| erp_audit_status | 20 | 已审核 | `$SQL:1069`；`$WEB/views/erp/finance/receipt/data.ts:306,396`；`ErpFinanceReceiptRespVO.java:30-32`（已存在） |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 收款单列表页（`$WEB/views/erp/finance/receipt/index.vue`） | `erp/finance/receipt/index`（菜单 728，`$SQL:3685`） | GET `/erp/finance-receipt/page`、GET `/erp/finance-receipt/get`、POST `/erp/finance-receipt/create`、PUT `/erp/finance-receipt/update`、PUT `/erp/finance-receipt/update-status`、DELETE `/erp/finance-receipt/delete`、GET `/erp/finance-receipt/export-excel`（`$WEB/api/erp/finance/receipt/index.ts:44-95`）；筛选/表单另用 GET `/erp/account/simple-list`（data.ts:125,296）、GET `/erp/customer/simple-list`（data.ts:257）、GET `/system/user/simple-list`（data.ts:270,283） | 菜单 728 permission 为空；按钮 `erp:finance-receipt:create`（index.vue:153）、`erp:finance-receipt:export`（:160）、`erp:finance-receipt:delete`（:169,215）、`erp:finance-receipt:query`（:185）、`erp:finance-receipt:update`（:192）、`erp:finance-receipt:update-status`（:200） |
| 收款单表单弹窗（`$WEB/views/erp/finance/receipt/modules/form.vue`） | 无独立菜单（index.vue:25 引入） | 同主表 create/update/get；新增默认账户 GET `/erp/account/simple-list`（form.vue:170）；明细选择 GET `/erp/sale-out/page`（附加 `receiptEnable: true`，sale-out-select.vue:35-39）、GET `/erp/sale-return/page`（附加 `refundEnable: true`，sale-return-select.vue:35-39） | 继承列表页菜单 728 与按钮权限 |

### TODO

- 公开 SQL 无 `erp_finance_receipt` 建表 DDL：`varchar` 长度、允许空、默认值、现有索引均未知；`no` 建议 `varchar(32)`、`remark` 建议 `varchar(500)` 仅为建议。
- 金额单位矛盾：主表 `totalPrice/discountPrice` 注释“元”、`receiptPrice` 注释“分”（`ErpFinanceReceiptDO.java:66-79`），RespVO 的 `receiptPrice` 又写“元”（`ErpFinanceReceiptRespVO.java:64-66`），而 Service 用明细 `receiptPrice`（明细注释“分”）求和赋给 `totalPrice`（`ErpFinanceReceiptServiceImpl.java:135-138`）；统一以元还是分为准、`numeric(24,6)` 精度均待确认。
- 前端有 `fileUrl` 上传字段（`$WEB/views/erp/finance/receipt/data.ts:88-110`；`$WEB/api/erp/finance/receipt/index.ts:20-40`；`modules/form.vue:27,37`），但后端 DO/RespVO/SaveReqVO 均无 `fileUrl`，按源码映射无对应列；是否需要新增 `file_url` 待确认。
- 分页入参 `financeUserId` 是 `String`（`ErpFinanceReceiptPageReqVO.java:34`），DO 是 `Long`（`ErpFinanceReceiptDO.java:52`）；绑定是否应改 `Long`、列类型是否为 `int8` 待确认。
- 审核接口未校验 `status` 必须是 `ErpAuditStatus` 的 10/20（`ErpFinanceReceiptServiceImpl.java:141-157`），传任意整数会写入；是否需要 enum 校验或 DB CHECK 待确认。
- 明细未按业务单据去重：前端重复添加同一单据会直接 push（`receipt/modules/item-form.vue:122-166`），后端也无唯一约束；是否允许同一 `(biz_type,biz_id)` 在多张收款单/同一收款单重复出现待确认。
- 前端 `accountId` 未标必填（`$WEB/views/erp/finance/receipt/data.ts:117-129`），后端 SaveReqVO 为 `@NotNull`（`ErpFinanceReceiptSaveReqVO.java:32-33`）；是否补前端必填校验待确认。

## 表 erp_finance_receipt_item（收款项）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinanceReceiptItemDO`（extends BaseDO）
- **来源**：DO `$ERP/dal/dataobject/finance/ErpFinanceReceiptItemDO.java:17`；Mapper `$ERP/dal/mysql/finance/ErpFinanceReceiptItemMapper.java:23`；Controller 无独立 Controller，随 `ErpFinanceReceiptController.java:45`；前端 `$WEB/views/erp/finance/receipt/data.ts:183`、`$WEB/views/erp/finance/receipt/modules/item-form.vue:122`、`$WEB/api/erp/finance/receipt/index.ts:7`
- **业务说明**：收款单明细；按销售出库/销售退货单据记录应收、已收、本次收款金额，并作为收款金额汇总与业务单据回写的来源。

### 字段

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

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 普通索引（建议） | `erp_finance_receipt_item(receipt_id)` | `selectListByReceiptId` / `selectListByReceiptIds`（`ErpFinanceReceiptItemMapper.java:23-29`）；分页 LEFT JOIN 条件 `item.receipt_id = receipt.id`（`ErpFinanceReceiptMapper.java:33`） |
| 复合索引（建议） | `erp_finance_receipt_item(biz_id, biz_type)` | 业务金额汇总 `WHERE biz_id = ? AND biz_type = ?`（`ErpFinanceReceiptItemMapper.java:31-42`） |
| 普通索引（建议） | `erp_finance_receipt_item(biz_no)` | 分页按 `item.biz_no = ?` 过滤（`ErpFinanceReceiptMapper.java:32-35`） |
| 唯一索引（建议，待业务确认） | `erp_finance_receipt_item(receipt_id, biz_type, biz_id)` | 防止同一收款单重复添加同一业务单据；源码未校验且前端不去重（`receipt/modules/item-form.vue:122-166`），不能视为已确认约束 |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| （无独立权限串，随主表 Controller） | 收款项无独立接口，全部通过 `/erp/finance-receipt/*` 读写 | `ErpFinanceReceiptController.java:45,59-124` | —（随主表菜单 728 与按钮 729-734） |

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| （无） | — | — | `bizType` 使用 `ErpBizTypeEnum` 枚举，源码与前端均未走 dict_type；收款状态本地硬编码见 `receipt/data.ts:434-440` |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 收款明细子表（`$WEB/views/erp/finance/receipt/modules/item-form.vue`） | 无独立菜单（由 `receipt/modules/form.vue:22,198` 引入） | 无直接 API；数据随父表单 POST `/erp/finance-receipt/create`、PUT `/erp/finance-receipt/update` 提交；子单据选择 GET `/erp/sale-out/page`（`receiptEnable: true`，receipt/modules/sale-out-select.vue:35-39）、GET `/erp/sale-return/page`（`refundEnable: true`，receipt/modules/sale-return-select.vue:35-39） | 随收款单页面（菜单 728；`erp:finance-receipt:*`） |

### TODO

- 公开 SQL 无 `erp_finance_receipt_item` 建表 DDL：允许空、默认值、现有索引均未知；金额 `numeric(24,6)` 精度与单位沿用主表 TODO。
- `id` 注释为“入库项编号”（`ErpFinanceReceiptItemDO.java:27-29`），疑为从入库明细复制；字段含义确认（不影响列名）。
- `receiptedPrice` 仅透传保存，不参与任何计算或校验（`ErpFinanceReceiptServiceImpl.java:159-175`；`ErpFinanceReceiptSaveReqVO.java:62-63`）；它是历史快照还是应实时计算/校验待确认。
- 无 `(receipt_id, biz_type, biz_id)` 唯一约束，前端也不去重；是否需要 DB 唯一键待业务确认。

## 校验记录

- issue-1（erp_account，major）：fixed — 已核实 `account/index.vue:12-16` 只导入 `deleteAccount`/`exportAccount`/`getAccountPage`/`updateAccountDefaultStatus`（调用点 :34,55,75,93），`account/modules/form.vue:11-15` 只导入 `createAccount`/`getAccount`/`updateAccount`（调用点 :51,72）；`getAccountSimpleList` 仅在 `payment/data.ts:125,296` 与 `receipt/data.ts:125,296` 使用。已把页面行改为 page/delete/export/update-default-status，表单行改为 get/create/update。
- issue-2（erp_finance_payment，minor）：fixed — 已核实 `ErpFinancePaymentServiceImpl.java:101`（create）、:132→:196（update）、:236（delete）调用 `updatePurchasePrice`；`updateFinancePaymentStatus`（:142-157）仅 `updateByIdAndStatus` 改 `status`；`validateFinancePaymentItems`（:159-175）仅校验 `supplierId` 一致。已修正业务说明并删去“按付款账户汇总”。
- issue-3（erp_finance_receipt，minor）：fixed — 已核实 `ErpFinanceReceiptServiceImpl.java:101`（create）、:132→:196（update）、:236（delete）调用 `updateSalePrice`；`updateFinanceReceiptStatus`（:142-157）仅 `updateByIdAndStatus` 改 `status`；`validateFinanceReceiptItems`（:159-175）仅校验 `customerId` 一致。已修正业务说明并删去“按收款账户汇总”。
