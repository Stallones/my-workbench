# ERP「库存」域 schema 片段

公共字段见 schema map §0（create_time / update_time / creator / updater / deleted；`BaseDO.java:29-54`，其中 `deleted` 带 `@TableLogic`）。

> 路径缩写：`P = _ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp`；`F = frontend/apps/web-antd/src`；`SQL = backend/sql/mysql/ruoyi-vue-pro.sql`。
>
> 文件缩写：`Erp*DO.java` 位于 `P/dal/dataobject/stock/`；`Erp*Mapper.java` 位于 `P/dal/mysql/stock/`；`Erp*ServiceImpl.java` 位于 `P/service/stock/`；`Erp*Controller.java` 位于 `P/controller/admin/stock/`；`SaveReqVO/PageReqVO/RespVO` 位于 `P/controller/admin/stock/vo/**`；前端页面位于 `F/views/erp/stock/**`，API 位于 `F/api/erp/stock/**`。
>
> 核对说明：
> - 11 张表的 `@TableName` 与任务要求完全一致（`erp_warehouse` / `erp_stock` / `erp_stock_record` / `erp_stock_in` / `erp_stock_in_item` / `erp_stock_out` / `erp_stock_out_item` / `erp_stock_move` / `erp_stock_move_item` / `erp_stock_check` / `erp_stock_check_item`），无表名偏差。
> - 公开 SQL 中 `CREATE TABLE erp*` 计数为 0，**没有任何 ERP 建表 DDL**。因此“允许空 / 默认值 / varchar 长度 / decimal 精度 / 既有索引”均无法从 DDL 核对；下表按 DO 类型、SaveReqVO 校验与 Service 写入逻辑给出建议，长度与 `decimal` 精度一律标 TODO，最终以实际上线 DDL 为准。
> - 所有 DO 均 `extends BaseDO`，无 `tenant_id`，关联均为逻辑关联，源码未见外键。
> - 侦察清单部分行号有 1-4 行偏差，本片段已按实际文件重新核对（例如 `ErpStockCheckController` 的 `@PreAuthorize` 实际在 56/63/71/81/90/107/115 行）。
> - 仓库中无 ERP 建表 DDL，无法确认数据库唯一键；从代码看所有单据的 `no` 唯一性仅由“生成后 `selectByNo` 查一次”保证（入库 `ErpStockInServiceImpl.java:70-73`；出库 `:71-74`；调拨 `:67-70`；盘点 `:66-69`），建议加 `UNIQUE(no)`，但需人工确认。
> - 状态字典 `erp_audit_status` 只落 10 未审核 / 20 已审核（`P/enums/ErpAuditStatus.java:21-22`；`SQL:868-869`），无草稿/审核不通过。
> - 页面菜单父节点为库存管理 id=617（`SQL:3845`），7 个页面菜单 permission 均为空；页面数据访问由后端 `*:query` 权限控制。

## 表 erp_warehouse（仓库信息）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpWarehouseDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/stock/ErpWarehouseDO.java:16-69`；Mapper `P/dal/mysql/stock/ErpWarehouseMapper.java:20-33`；Controller `P/controller/admin/stock/ErpWarehouseController.java:35-114`；前端 `F/views/erp/stock/warehouse/data.ts:11-208`、`F/views/erp/stock/warehouse/index.vue:12-168`、`F/api/erp/stock/warehouse/index.ts:22-71`
- **业务说明**：维护仓库主数据（名称、地址、负责人、仓储费、搬运费、启停与默认仓库），供库存与各类单据引用。

### 字段

| # | 列名 | Java 字段 | Java 类型 | MySQL 类型建议 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | bigint NOT NULL AUTO_INCREMENT | 否 | AUTO_INCREMENT | 仓库编号，主键；`@KeySequence("erp_warehouse_seq")` 仅用于非 MySQL | — | `ErpWarehouseDO.java:30` |
| 2 | name | name | String | varchar(100)（TODO 长度） | 否（`@NotEmpty`） | 无 | 仓库名称 | — | `ErpWarehouseDO.java:34`；`ErpWarehouseSaveReqVO.java:20-21` |
| 3 | address | address | String | varchar(255)（TODO 长度） | 是（无校验） | NULL | 仓库地址 | — | `ErpWarehouseDO.java:38`；`ErpWarehouseSaveReqVO.java:23-24` |
| 4 | sort | sort | Long | bigint NOT NULL | 否（`@NotNull`） | 无 | 排序 | — | `ErpWarehouseDO.java:42`；`ErpWarehouseSaveReqVO.java:26-28` |
| 5 | remark | remark | String | varchar(500)（TODO 长度） | 是（无校验） | NULL | 备注 | — | `ErpWarehouseDO.java:46`；`ErpWarehouseSaveReqVO.java:30-31` |
| 6 | principal | principal | String | varchar(64)（TODO 长度） | 是（无校验） | NULL | 负责人 | — | `ErpWarehouseDO.java:50`；`ErpWarehouseSaveReqVO.java:33-34` |
| 7 | warehouse_price | warehousePrice | BigDecimal | decimal(24,6)（TODO 精度） | 是（无校验） | NULL | 仓储费，单位：元；前端 precision=2 | — | `ErpWarehouseDO.java:54`；`ErpWarehouseSaveReqVO.java:36-37`；`warehouse/data.ts:51-59` |
| 8 | truckage_price | truckagePrice | BigDecimal | decimal(24,6)（TODO 精度） | 是（无校验） | NULL | 搬运费，单位：元；前端 precision=2 | — | `ErpWarehouseDO.java:58`；`ErpWarehouseSaveReqVO.java:39-40`；`warehouse/data.ts:62-69` |
| 9 | status | status | Integer | tinyint NOT NULL | 否（`@NotNull`） | 无（前端默认 ENABLE=0，DDL 未确认） | 开启状态 | `CommonStatusEnum`：0 开启 / 1 关闭（`CommonStatusEnum.java:19-20`）；字典 `common_status` | `ErpWarehouseDO.java:64`；`ErpWarehouseSaveReqVO.java:42-45` |
| 10 | default_status | defaultStatus | Boolean | bit(1) NOT NULL | 否（建议） | 0（建议；服务端仅在设置为 true 时处理） | 是否默认仓库；SaveReqVO 无此字段，只能通过 `update-default-status` 修改 | — | `ErpWarehouseDO.java:68`；`ErpWarehouseServiceImpl.java:56-70` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpWarehouseDO.java:29`）；update/delete 按 id 校验存在（`ErpWarehouseServiceImpl.java:47-53,73-78,80-84`）；get 直接 `selectById`，不校验（`:87-89`） |
| 普通索引（建议） | status | 分页状态过滤 `eqIfPresent(status)`（`ErpWarehouseMapper.java:23`）；精简列表 `selectListByStatus`（`ErpWarehouseMapper.java:31-33`、`ErpWarehouseController.java:95-101`） |
| 普通索引（建议） | default_status | `selectByDefaultStatus` 以 `default_status=true` 查询（`ErpWarehouseMapper.java:27-29`） |
| 普通索引（可选） | name | 分页名称 LIKE（`ErpWarehouseMapper.java:22`）；LIKE 前置通配时索引收益有限，按实际 SQL 决定 |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:warehouse:create | 创建仓库 | `ErpWarehouseController.java:44` | 620（type=3，parent_id=618，`SQL:3848`） |
| erp:warehouse:update | 更新仓库 | `ErpWarehouseController.java:51` | 621（type=3，parent_id=618，`SQL:3849`） |
| erp:warehouse:delete | 删除仓库 | `ErpWarehouseController.java:72` | 622（type=3，parent_id=618，`SQL:3850`） |
| erp:warehouse:query | 获得仓库 / 仓库分页 | `ErpWarehouseController.java:81,89` | 619（type=3，parent_id=618，`SQL:3847`） |
| erp:warehouse:export | 导出仓库 Excel | `ErpWarehouseController.java:105` | 623（type=3，parent_id=618，`SQL:3851`） |

`PUT /erp/warehouse/update-default-status` 无 `@PreAuthorize`（`ErpWarehouseController.java:57-67`）；`GET /erp/warehouse/simple-list` 无 `@PreAuthorize`（`:95-101`），仅返回 `id/name/defaultStatus` 且只含启用仓库。

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| common_status | 0 | 开启（已存在） | `CommonStatusEnum.java:19`；`warehouse/data.ts:43,120`；`SQL:561` |
| common_status | 1 | 关闭（已存在） | `CommonStatusEnum.java:20`；`warehouse/data.ts:43,120`；`SQL:562` |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 仓库列表 + 新增/编辑弹窗（`F/views/erp/stock/warehouse/index.vue`、`warehouse/modules/form.vue`） | `erp/stock/warehouse/index`（菜单 id 618，`SQL:3846`；对应 `views/erp/stock/warehouse/index.vue`，可被 `import.meta.glob("../views/**/*.vue")` 命中） | GET `/erp/warehouse/page`（`F/api/erp/stock/warehouse/index.ts:23-27`）；GET `/erp/warehouse/get`（`:38`）；POST `/erp/warehouse/create`（`:45`）；PUT `/erp/warehouse/update`（`:50`）；PUT `/erp/warehouse/update-default-status`（`:58`）；DELETE `/erp/warehouse/delete?id=`（`:65`）；download `/erp/warehouse/export-excel`（`:70`）；GET `/erp/warehouse/simple-list`（`:31-34`） | 菜单 permission 空；按钮 `erp:warehouse:create`（`index.vue:134`）、`erp:warehouse:export`（`:141`）、`erp:warehouse:update`（`:155`）、`erp:warehouse:delete`（`:163`）；page/get 接口另需 `erp:warehouse:query`（Controller:81,89） |

### TODO

- `name` 无唯一性校验（`ErpWarehouseServiceImpl.java:41-55` 直接 `BeanUtils.toBean` 后 insert/update），是否需要仓库名唯一待确认。
- `default_status` 无唯一约束且 `selectByDefaultStatus` 使用 `selectOne`（`ErpWarehouseMapper.java:27-29`），若存在多条默认仓库会抛异常；是否加部分唯一索引或仅靠服务保证待确认。
- 删除仓库仅校验存在（`ErpWarehouseServiceImpl.java:73-78`），不检查 `erp_stock` 及各类单据引用；是否允许删除被引用仓库待确认。

## 表 erp_stock（产品库存）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/stock/ErpStockDO.java:17-48`；Mapper `P/dal/mysql/stock/ErpStockMapper.java:26-62`；Controller `P/controller/admin/stock/ErpStockController.java:44-110`；前端 `F/views/erp/stock/stock/data.ts:8-69`、`stock/index.vue:9-71`、`F/api/erp/stock/stock/index.ts:22-54`
- **业务说明**：记录每个「产品 + 仓库」的当前库存数量，是入库/出库/调拨/盘点审核后的库存落点。

### 字段

| # | 列名 | Java 字段 | Java 类型 | MySQL 类型建议 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | bigint NOT NULL AUTO_INCREMENT | 否 | AUTO_INCREMENT | 编号，主键；`@KeySequence("erp_stock_seq")` | — | `ErpStockDO.java:31` |
| 2 | product_id | productId | Long | bigint NOT NULL | 否（建议；库存维度必填） | 无 | 产品编号 | 逻辑关联 `ErpProductDO#getId()`（`ErpStockDO.java:35`） | `ErpStockDO.java:37`；`ErpStockServiceImpl.java:66-70` |
| 3 | warehouse_id | warehouseId | Long | bigint NOT NULL | 否（建议） | 无 | 仓库编号 | 逻辑关联 `ErpWarehouseDO#getId()`（`ErpStockDO.java:41`） | `ErpStockDO.java:43`；`ErpStockServiceImpl.java:66-70` |
| 4 | count | count | BigDecimal | decimal(24,6)（TODO 精度） | 否（建议） | 0（服务新建时显式写 0） | 库存数量；可为正负，负库存由应用开关控制（当前硬编码 false） | — | `ErpStockDO.java:47`；`ErpStockServiceImpl.java:68` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpStockDO.java:30`）；增量更新按 id（`ErpStockMapper.java:38-50`） |
| 唯一（强烈建议） | product_id, warehouse_id | `selectByProductIdAndWarehouseId` 用 `selectOne` 按二元组取唯一记录（`ErpStockMapper.java:33-36`）；库存不存在时自动插入（`ErpStockServiceImpl.java:66-70`），并发下可能产生重复行。**需人工确认是否加 UNIQUE** |
| 普通索引（建议） | product_id | 分页过滤（`ErpStockMapper.java:28`）；跨仓库存汇总 `selectSumByProductId`（`ErpStockMapper.java:52-62`）；上面的二元唯一索引已可覆盖前缀 |
| 普通索引（建议） | warehouse_id | 分页过滤（`ErpStockMapper.java:29`）；库存详情按 `(productId, warehouseId)` 查询（`ErpStockMapper.java:33-36`） |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:stock:query | 获得产品库存 / 产品库存分页 | `ErpStockController.java:62,79` | 625（type=3，parent_id=624，`SQL:3853`） |
| erp:stock:export | 导出产品库存 Excel | `ErpStockController.java:87` | 626（type=3，parent_id=624，`SQL:3854`） |

`GET /erp/stock/get-count` 无 `@PreAuthorize`（`ErpStockController.java:70-75`），返回产品跨仓库库存合计。

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| — | — | 本表无字典字段 | — |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 产品库存只读列表（`F/views/erp/stock/stock/index.vue`） | `erp/stock/stock/index`（菜单 id 624，`SQL:3852`） | GET `/erp/stock/page`（`F/api/erp/stock/stock/index.ts:22-26`）；GET `/erp/stock/get`（`:29-36`）；GET `/erp/stock/get-count`（`:39-47`）；download `/erp/stock/export-excel`（`:50-54`） | 菜单 permission 空；按钮 `erp:stock:export`（`stock/index.vue:71`）；page/get 接口另需 `erp:stock:query`（Controller:62,79）；`get-count` 无权限 |

### TODO

- `(product_id, warehouse_id)` 的业务唯一性只靠应用层 `selectOne` + 自动插入维持，无数据库唯一键（`ErpStockMapper.java:33-36`、`ErpStockServiceImpl.java:66-70`）；高并发下可能重复，是否加唯一键待确认。
- 负库存开关硬编码 `NEGATIVE_STOCK_COUNT_ENABLE = false`（`ErpStockServiceImpl.java:32`），是否改为数据库配置待确认。
- `updateStockCountIncrement` 返回 `stock.getCount().add(count)` 基于更新前读到的库存（`ErpStockServiceImpl.java:86`），并发下可能不是数据库最新值，导致 `erp_stock_record.total_count` 非精确快照。

## 表 erp_stock_record（产品库存明细）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockRecordDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/stock/ErpStockRecordDO.java:18-81`；Mapper `P/dal/mysql/stock/ErpStockRecordMapper.java:18-26`；Controller `P/controller/admin/stock/ErpStockRecordController.java:44-103`；前端 `F/views/erp/stock/record/data.ts:12-133`、`record/index.vue:9-71`、`F/api/erp/stock/record/index.ts:21-31`
- **业务说明**：库存流水的只读明细，每次审核/反审核按业务单据写入一条或多条出入库记录，并回填变更后的库存量。

### 字段

| # | 列名 | Java 字段 | Java 类型 | MySQL 类型建议 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | bigint NOT NULL AUTO_INCREMENT | 否 | AUTO_INCREMENT | 编号，主键；`@KeySequence("erp_stock_record_seq")` | — | `ErpStockRecordDO.java:32` |
| 2 | product_id | productId | Long | bigint NOT NULL | 否（建议） | 无 | 产品编号 | 逻辑关联 `ErpProductDO#getId()`（`ErpStockRecordDO.java:36`） | `ErpStockRecordDO.java:38` |
| 3 | warehouse_id | warehouseId | Long | bigint NOT NULL | 否（建议） | 无 | 仓库编号 | 逻辑关联 `ErpWarehouseDO#getId()`（`ErpStockRecordDO.java:42`） | `ErpStockRecordDO.java:44` |
| 4 | count | count | BigDecimal | decimal(24,6)（TODO 精度） | 否（建议） | 无 | 出入库数量；正数入库、负数出库 | — | `ErpStockRecordDO.java:50` |
| 5 | total_count | totalCount | BigDecimal | decimal(24,6)（TODO 精度） | 否（建议） | 无 | 出入库之后的总库存量 | — | `ErpStockRecordDO.java:56` |
| 6 | biz_type | bizType | Integer | tinyint NOT NULL | 否（建议） | 无 | 业务类型 | `ErpStockRecordBizTypeEnum`：10/11/20/21/30/31/32/33/40/41/42/43 等（`ErpStockRecordBizTypeEnum.java:18-35`）；字典 `erp_stock_record_biz_type` | `ErpStockRecordDO.java:62` |
| 7 | biz_id | bizId | Long | bigint NOT NULL | 否（建议） | 无 | 业务编号（如入库单 id） | 例如 `ErpStockInDO#getId()`（`ErpStockRecordDO.java:66`） | `ErpStockRecordDO.java:68` |
| 8 | biz_item_id | bizItemId | Long | bigint NOT NULL | 否（建议） | 无 | 业务项编号（如入库项 id） | 例如 `ErpStockInItemDO#getId()`（`ErpStockRecordDO.java:72`） | `ErpStockRecordDO.java:74` |
| 9 | biz_no | bizNo | String | varchar(64)（TODO 长度） | 否（建议） | 无 | 业务单号 | 例如 `ErpStockInDO#getNo()`（`ErpStockRecordDO.java:78`） | `ErpStockRecordDO.java:80` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpStockRecordDO.java:31`）；分页 `ORDER BY id DESC`（`ErpStockRecordMapper.java:25`） |
| 普通索引（建议） | product_id, warehouse_id | 分页等值过滤（`ErpStockRecordMapper.java:20-21`） |
| 普通索引（建议） | biz_type | 分页等值过滤（`ErpStockRecordMapper.java:22`）；前端按类型筛选（`record/data.ts:47`） |
| 普通索引（建议） | biz_no | 分页 `LIKE biz_no`（`ErpStockRecordMapper.java:23`）；LIKE 前置通配时收益有限 |
| 普通索引（建议） | create_time | 分页时间区间（`ErpStockRecordMapper.java:24`） |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:stock-record:query | 获得产品库存明细 / 明细分页 | `ErpStockRecordController.java:61,69` | 628（type=3，parent_id=627，`SQL:3856`） |
| erp:stock-record:export | 导出产品库存明细 Excel | `ErpStockRecordController.java:77` | 629（type=3，parent_id=627，`SQL:3857`） |

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| erp_stock_record_biz_type | 10 | 其它入库（已存在） | `ErpStockRecordBizTypeEnum.java:18`；`record/data.ts:47`；`SQL:864` |
| erp_stock_record_biz_type | 11 | 其它入库（作废）（已存在） | `ErpStockRecordBizTypeEnum.java:19`；`SQL:865` |
| erp_stock_record_biz_type | 20 | 其它出库（已存在） | `ErpStockRecordBizTypeEnum.java:21`；`SQL:866` |
| erp_stock_record_biz_type | 21 | 其它出库（作废）（已存在） | `ErpStockRecordBizTypeEnum.java:22`；`SQL:867` |
| erp_stock_record_biz_type | 30 | 调拨入库（已存在） | `ErpStockRecordBizTypeEnum.java:24`；`SQL:870` |
| erp_stock_record_biz_type | 31 | 调拨入库（作废）（已存在） | `ErpStockRecordBizTypeEnum.java:25`；`SQL:871` |
| erp_stock_record_biz_type | 32 | 调拨出库（已存在） | `ErpStockRecordBizTypeEnum.java:26`；`SQL:872` |
| erp_stock_record_biz_type | 33 | 调拨出库（作废）（已存在） | `ErpStockRecordBizTypeEnum.java:27`；`SQL:873` |
| erp_stock_record_biz_type | 40 | 盘盈入库（已存在） | `ErpStockRecordBizTypeEnum.java:29`；`SQL:874` |
| erp_stock_record_biz_type | 41 | 盘盈入库（作废）（已存在） | `ErpStockRecordBizTypeEnum.java:30`；`SQL:875` |
| erp_stock_record_biz_type | 42 | 盘亏出库（已存在） | `ErpStockRecordBizTypeEnum.java:31`；`SQL:876` |
| erp_stock_record_biz_type | 43 | 盘亏出库（作废）（已存在） | `ErpStockRecordBizTypeEnum.java:32`；`SQL:877` |

同一 `dict_type` 下另有 50-81 销售/采购域值（`SQL:878-885`），本域 Service 不写入，前端字典下拉会展示。`erp_stock_record` 自身没有审核状态字段，不使用 `erp_audit_status`。

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 出入库明细只读列表（`F/views/erp/stock/record/index.vue`） | `erp/stock/record/index`（菜单 id 627，`SQL:3855`） | GET `/erp/stock-record/page`（`F/api/erp/stock/record/index.ts:22-26`）；download `/erp/stock-record/export-excel`（`:30`） | 菜单 permission 空；按钮 `erp:stock-record:export`（`record/index.vue:71`）；page 接口另需 `erp:stock-record:query`（Controller:69） |

### TODO

- 本表只读，无更新/删除接口；是否需要历史归档/清理策略待确认。
- `total_count` 来自 `updateStockCountIncrement` 的返回值，并发下可能是旧库存快照（见 `erp_stock` TODO），是否需要改为审核后重查待确认。
- `biz_id` / `biz_item_id` 均为逻辑关联、无外键，业务单据删除后流水保留；是否符合审计预期待确认。

## 表 erp_stock_in（其它入库单）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockInDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/stock/ErpStockInDO.java:18-69`；Mapper `P/dal/mysql/stock/ErpStockInMapper.java:20-45`；Controller `P/controller/admin/stock/ErpStockInController.java:47-163`；前端 `F/views/erp/stock/in/data.ts:17-335`、`in/index.vue:14-212`、`F/api/erp/stock/in/index.ts:42-87`
- **业务说明**：其它入库单主表，记录入库单号、供应商、入库时间、合计数量/金额、审核状态与附件；审核后按明细正向增加库存。

### 字段

| # | 列名 | Java 字段 | Java 类型 | MySQL 类型建议 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | bigint NOT NULL AUTO_INCREMENT | 否 | AUTO_INCREMENT | 入库编号，主键；`@KeySequence("erp_stock_in_seq")` | — | `ErpStockInDO.java:32` |
| 2 | no | no | String | varchar(64) NOT NULL（TODO 长度） | 否（服务生成） | 无 | 入库单号；格式 `QTRK + yyyyMMdd + 6 位自增` | 前缀 `QTRK`（`ErpNoRedisDAO.java:25`）；生成 `ErpNoRedisDAO.java:86-93` | `ErpStockInDO.java:36`；`ErpStockInServiceImpl.java:70-73` |
| 3 | supplier_id | supplierId | Long | bigint NULL | 是（SaveReqVO 无校验） | NULL | 供应商编号 | 逻辑关联 `ErpSupplierDO#getId()`（`ErpStockInDO.java:40`） | `ErpStockInDO.java:42`；`ErpStockInSaveReqVO.java:20-21` |
| 4 | in_time | inTime | LocalDateTime | datetime NOT NULL | 否（`@NotNull`） | 无 | 入库时间 | — | `ErpStockInDO.java:46`；`ErpStockInSaveReqVO.java:23-25` |
| 5 | total_count | totalCount | BigDecimal | decimal(24,6)（TODO 精度） | 否（服务端汇总） | 0（建议） | 合计数量 = Σ 明细 count | — | `ErpStockInDO.java:50`；`ErpStockInServiceImpl.java:76-79` |
| 6 | total_price | totalPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否（服务端汇总） | 0（建议） | 合计金额，单位：元 = Σ 明细 totalPrice | — | `ErpStockInDO.java:54`；`ErpStockInServiceImpl.java:76-79` |
| 7 | status | status | Integer | tinyint NOT NULL | 否（服务端赋值） | 10（应用创建时固定 PROCESS=10） | 审核状态 | `ErpAuditStatus`：10 未审核 / 20 已审核（`ErpAuditStatus.java:21-22`）；字典 `erp_audit_status` | `ErpStockInDO.java:60`；`ErpStockInServiceImpl.java:77` |
| 8 | remark | remark | String | varchar(500)（TODO 长度） | 是（无校验） | NULL | 备注 | — | `ErpStockInDO.java:64`；`ErpStockInSaveReqVO.java:27-28` |
| 9 | file_url | fileUrl | String | varchar(512)（TODO 长度） | 是（无校验） | NULL | 附件 URL | — | `ErpStockInDO.java:68`；`ErpStockInSaveReqVO.java:30-31` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpStockInDO.java:31`）；分页 `ORDER BY id DESC`（`ErpStockInMapper.java:28`）；条件更新按 id+status（`:38-41`） |
| 唯一（建议） | no | 生成后 `selectByNo` 查重（`ErpStockInServiceImpl.java:70-73`、`ErpStockInMapper.java:43-45`）；当前无 DB 唯一约束，**需确认** |
| 普通索引（建议） | supplier_id | 分页等值过滤（`ErpStockInMapper.java:23`） |
| 普通索引（建议） | in_time | 分页时间区间（`ErpStockInMapper.java:24`） |
| 普通索引（建议） | status | 分页等值过滤（`ErpStockInMapper.java:25`）；审核条件更新（`:38-41`） |
| 普通索引（建议） | creator | 分页等值过滤（`ErpStockInMapper.java:26`） |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:stock-in:create | 创建其它入库单 | `ErpStockInController.java:65` | 632（type=3，parent_id=630，`SQL:3860`） |
| erp:stock-in:update | 更新其它入库单 | `ErpStockInController.java:72` | 633（type=3，parent_id=630，`SQL:3861`） |
| erp:stock-in:update-status | 更新其它入库单状态（审核/反审核） | `ErpStockInController.java:80` | 643（type=3，parent_id=630，`SQL:3871`） |
| erp:stock-in:delete | 删除其它入库单 | `ErpStockInController.java:90` | 634（type=3，parent_id=630，`SQL:3862`） |
| erp:stock-in:query | 获得其它入库单 / 分页 | `ErpStockInController.java:99,119` | 631（type=3，parent_id=630，`SQL:3859`） |
| erp:stock-in:export | 导出其它入库单 Excel | `ErpStockInController.java:127` | 635（type=3，parent_id=630，`SQL:3863`） |

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| erp_audit_status | 10 | 未审核（已存在） | `ErpAuditStatus.java:21`；`in/data.ts:254`；`SQL:868` |
| erp_audit_status | 20 | 已审核（已存在） | `ErpAuditStatus.java:22`；`in/data.ts:254`；`SQL:869` |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 其它入库列表 + 新增/编辑/详情弹窗（`F/views/erp/stock/in/index.vue`、`in/modules/form.vue`、`in/modules/item-form.vue`） | `erp/stock/in/index`（菜单 id 630，`SQL:3858`） | GET `/erp/stock-in/page`（`F/api/erp/stock/in/index.ts:43-48`）；GET `/erp/stock-in/get`（`:53`）；POST `/erp/stock-in/create`（`:58`）；PUT `/erp/stock-in/update`（`:63`）；PUT `/erp/stock-in/update-status`（`:68`）；DELETE `/erp/stock-in/delete`（`:75`）；download `/erp/stock-in/export-excel`（`:84`）；明细库存查询 GET `/erp/stock/get`、`/erp/stock/get-count`（`in/modules/item-form.vue:118-151`）；下拉 `/erp/product/simple-list`、`/erp/warehouse/simple-list`、`/erp/supplier/simple-list`、`/system/user/simple-list`（`in/data.ts:48-248`） | 菜单 permission 空；按钮 `erp:stock-in:create`（`in/index.vue:150`）、`erp:stock-in:export`（`:157`）、`erp:stock-in:delete`（批量 `:166`、单行 `:212`）、`erp:stock-in:query`（详情 `:182`）、`erp:stock-in:update`（`:189`）、`erp:stock-in:update-status`（`:197`）；page/get 接口另需 `erp:stock-in:query`（Controller:99,119） |

### TODO

- 单号 `no` 仅应用层查重（`ErpStockInServiceImpl.java:70-73`），是否加 `UNIQUE(no)` 待确认（出库/调拨/盘点同理）。
- 供应商 `supplier_id` 在 SaveReqVO 中无 `@NotNull`，但前端表单 `rules: 'required'`（`in/data.ts:48-61`）；Service 创建/更新时均调用 `validateSupplier`（`ErpStockInServiceImpl.java:68,96`），传入 null 时 `selectById(null)` 返回 null 并抛 `SUPPLIER_NOT_EXISTS`，后端实际不允许为空。
- 更新时 `totalPrice` 的 `getSumValue` 未传默认值（`ErpStockInServiceImpl.java:101-103`），全空明细时可能得到 null；是否需要兜底 0 待确认。

## 表 erp_stock_in_item（其它入库单项）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockInItemDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/stock/ErpStockInItemDO.java:17-72`；Mapper `P/dal/mysql/stock/ErpStockInItemMapper.java:18-28`；Controller 同 `ErpStockInController.java:47-163`（无独立明细接口）；前端 `F/views/erp/stock/in/data.ts:106-174`、`in/modules/item-form.vue:208-298`、`F/api/erp/stock/in/index.ts:24-38`
- **业务说明**：其它入库单的明细行，保存仓库、产品、单位、单价、数量与金额；随主单 create/update/delete 批量写入与级联删除。

### 字段

| # | 列名 | Java 字段 | Java 类型 | MySQL 类型建议 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | bigint NOT NULL AUTO_INCREMENT | 否 | AUTO_INCREMENT | 入库项编号，主键；`@KeySequence("erp_stock_in_item_seq")` | — | `ErpStockInItemDO.java:31` |
| 2 | in_id | inId | Long | bigint NOT NULL | 否（建议） | 无 | 入库编号 | 逻辑关联 `ErpStockInDO#getId()`（`ErpStockInItemDO.java:35`） | `ErpStockInItemDO.java:37`；`ErpStockInServiceImpl.java:161` |
| 3 | warehouse_id | warehouseId | Long | bigint NOT NULL | 否（`@NotNull`） | 无 | 仓库编号 | 逻辑关联 `ErpWarehouseDO#getId()`（`ErpStockInItemDO.java:41`） | `ErpStockInItemDO.java:43`；`ErpStockInSaveReqVO.java:44-46` |
| 4 | product_id | productId | Long | bigint NOT NULL | 否（`@NotNull`） | 无 | 产品编号 | 逻辑关联 `ErpProductDO#getId()`（`ErpStockInItemDO.java:47`） | `ErpStockInItemDO.java:49`；`ErpStockInSaveReqVO.java:48-50` |
| 5 | product_unit_id | productUnitId | Long | bigint NOT NULL | 否（服务端冗余） | 无 | 产品单位编号 | 冗余 `ErpProductDO#getUnitId()`（`ErpStockInItemDO.java:53`） | `ErpStockInItemDO.java:55`；`ErpStockInServiceImpl.java:148-150` |
| 6 | product_price | productPrice | BigDecimal | decimal(24,6)（TODO 精度） | 是（无校验） | NULL | 产品单价，单位：元；前端 precision=2 | — | `ErpStockInItemDO.java:59`；`ErpStockInSaveReqVO.java:52-53` |
| 7 | count | count | BigDecimal | decimal(24,6)（TODO 精度） | 否（`@NotNull`） | 无 | 产品数量；前端校验 `> 0` | — | `ErpStockInItemDO.java:63`；`ErpStockInSaveReqVO.java:55-57`；`in/modules/item-form.vue:175-191` |
| 8 | total_price | totalPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否（服务端计算） | 无 | 合计金额，单位：元 = price * count | — | `ErpStockInItemDO.java:67`；`ErpStockInServiceImpl.java:148-150` |
| 9 | remark | remark | String | varchar(500)（TODO 长度） | 是（无校验） | NULL | 备注 | — | `ErpStockInItemDO.java:71`；`ErpStockInSaveReqVO.java:59-60` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpStockInItemDO.java:30`）；diffList 按 id 更新/删除（`ErpStockInServiceImpl.java:156-170`） |
| 普通索引（建议） | in_id | 明细按主单查询 `selectListByInId` / `selectListByInIds`（`ErpStockInItemMapper.java:18-24`）；主单删除级联 `deleteByInId`（`:26-28`）；主单分页 LEFT JOIN 条件（`ErpStockInMapper.java:30`） |
| 普通索引（建议） | warehouse_id | 主单分页按仓库过滤 LEFT JOIN（`ErpStockInMapper.java:31`） |
| 普通索引（建议） | product_id | 主单分页按产品过滤 LEFT JOIN（`ErpStockInMapper.java:32`）；产品删除引用检查（`ErpProductServiceImpl.java:122-124`） |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| （无独立权限串） | 明细无独立 Controller/接口，随父单 `/erp/stock-in/**` 的 create/update/delete/query 权限读写 | `ErpStockInController.java:63-135`；`ErpStockInServiceImpl.java:153-191` | 继承父单 631-635、643（`SQL:3859-3863,3871`） |

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| — | — | 本表无字典字段；审核状态在父单 `erp_stock_in.status`（`erp_audit_status`） | — |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 其它入库弹窗内嵌明细子表（`F/views/erp/stock/in/modules/item-form.vue`） | `erp/stock/in/index`（与父单同一页面，菜单 id 630，`SQL:3858`） | 随父单 POST `/erp/stock-in/create`、PUT `/erp/stock-in/update` 提交 `items`（`F/api/erp/stock/in/index.ts:24-38,57-64`）；行内查库存 GET `/erp/stock/get` / `/erp/stock/get-count`（`in/modules/item-form.vue:118-151`） | 继承父单 `erp:stock-in:create` / `erp:stock-in:update` |

### TODO

- 经核实，前端入库子表 `totalPrice` 并非只在初始化时计算：`watch(() => props.items)`（`in/modules/item-form.vue:71-84`，immediate）会在父组件 `handleUpdateItems` 替换 items 引用（`in/modules/form.vue:48-56`）后对所有行重新执行 `initRow`（`:165-173`），改数量后金额会重算，不会停留在 0。

## 表 erp_stock_out（其它出库单）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockOutDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/stock/ErpStockOutDO.java:17-68`；Mapper `P/dal/mysql/stock/ErpStockOutMapper.java:20-45`；Controller `P/controller/admin/stock/ErpStockOutController.java:47-163`；前端 `F/views/erp/stock/out/data.ts:17-345`、`out/index.vue:14-215`、`F/api/erp/stock/out/index.ts:39-86`
- **业务说明**：其它出库单主表，记录出库单号、客户、出库时间、合计数量/金额、审核状态与附件；审核后按明细扣减库存。

### 字段

| # | 列名 | Java 字段 | Java 类型 | MySQL 类型建议 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | bigint NOT NULL AUTO_INCREMENT | 否 | AUTO_INCREMENT | 出库编号，主键；`@KeySequence("erp_stock_out_seq")` | — | `ErpStockOutDO.java:31` |
| 2 | no | no | String | varchar(64) NOT NULL（TODO 长度） | 否（服务生成） | 无 | 出库单号；格式 `QCKD + yyyyMMdd + 6 位自增` | 前缀 `QCKD`（`ErpNoRedisDAO.java:29`）；生成 `ErpNoRedisDAO.java:86-93` | `ErpStockOutDO.java:35`；`ErpStockOutServiceImpl.java:71-74` |
| 3 | customer_id | customerId | Long | bigint NULL | 是（SaveReqVO 无校验） | NULL | 客户编号；DO 注释 `TODO 芋艿：待关联`，无关联 DO | — | `ErpStockOutDO.java:41`；`ErpStockOutSaveReqVO.java:20-21` |
| 4 | out_time | outTime | LocalDateTime | datetime NOT NULL | 否（`@NotNull`） | 无 | 出库时间 | — | `ErpStockOutDO.java:45`；`ErpStockOutSaveReqVO.java:23-25` |
| 5 | total_count | totalCount | BigDecimal | decimal(24,6)（TODO 精度） | 否（服务端汇总） | 0（建议） | 合计数量 = Σ 明细 count | — | `ErpStockOutDO.java:49`；`ErpStockOutServiceImpl.java:77-80` |
| 6 | total_price | totalPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否（服务端汇总） | 0（建议） | 合计金额，单位：元 | — | `ErpStockOutDO.java:53`；`ErpStockOutServiceImpl.java:77-80` |
| 7 | status | status | Integer | tinyint NOT NULL | 否（服务端赋值） | 10（创建固定 PROCESS=10） | 审核状态 | `ErpAuditStatus`：10 / 20；字典 `erp_audit_status` | `ErpStockOutDO.java:59`；`ErpStockOutServiceImpl.java:78` |
| 8 | remark | remark | String | varchar(500)（TODO 长度） | 是（无校验） | NULL | 备注 | — | `ErpStockOutDO.java:63`；`ErpStockOutSaveReqVO.java:27-28` |
| 9 | file_url | fileUrl | String | varchar(512)（TODO 长度） | 是（无校验） | NULL | 附件 URL | — | `ErpStockOutDO.java:67`；`ErpStockOutSaveReqVO.java:30-31` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpStockOutDO.java:30`）；分页 `ORDER BY id DESC`（`ErpStockOutMapper.java:28`） |
| 唯一（建议） | no | 生成后 `selectByNo` 查重（`ErpStockOutServiceImpl.java:71-74`、`ErpStockOutMapper.java:43-45`）；**需确认** |
| 普通索引（建议） | customer_id | 分页等值过滤（`ErpStockOutMapper.java:23`） |
| 普通索引（建议） | out_time | 分页时间区间（`ErpStockOutMapper.java:24`） |
| 普通索引（建议） | status | 分页等值过滤（`ErpStockOutMapper.java:25`）；审核条件更新（`:38-41`） |
| 普通索引（建议） | creator | 分页等值过滤（`ErpStockOutMapper.java:26`） |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:stock-out:create | 创建其它出库单 | `ErpStockOutController.java:65` | 646（type=3，parent_id=644，`SQL:3874`） |
| erp:stock-out:update | 更新其它出库单 | `ErpStockOutController.java:72` | 647（type=3，parent_id=644，`SQL:3875`） |
| erp:stock-out:update-status | 更新其它出库单状态（审核/反审核） | `ErpStockOutController.java:80` | 650（type=3，parent_id=644，`SQL:3878`） |
| erp:stock-out:delete | 删除其它出库单 | `ErpStockOutController.java:90` | 648（type=3，parent_id=644，`SQL:3876`） |
| erp:stock-out:query | 获得其它出库单 / 分页 | `ErpStockOutController.java:99,119` | 645（type=3，parent_id=644，`SQL:3873`） |
| erp:stock-out:export | 导出其它出库单 Excel | `ErpStockOutController.java:127` | 649（type=3，parent_id=644，`SQL:3877`） |

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| erp_audit_status | 10 | 未审核（已存在） | `ErpAuditStatus.java:21`；`out/data.ts:264`；`SQL:868` |
| erp_audit_status | 20 | 已审核（已存在） | `ErpAuditStatus.java:22`；`out/data.ts:264`；`SQL:869` |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 其它出库列表 + 新增/编辑/详情弹窗（`F/views/erp/stock/out/index.vue`、`out/modules/form.vue`、`out/modules/item-form.vue`） | `erp/stock/out/index`（菜单 id 644，`SQL:3872`） | GET `/erp/stock-out/page`（`F/api/erp/stock/out/index.ts:40-45`）；GET `/erp/stock-out/get`（`:50`）；POST `/erp/stock-out/create`（`:57`）；PUT `/erp/stock-out/update`（`:62`）；PUT `/erp/stock-out/update-status`（`:67`）；DELETE `/erp/stock-out/delete`（`:74`）；download `/erp/stock-out/export-excel`（`:83`）；明细库存查询 GET `/erp/stock/get` / `/erp/stock/get-count`（`out/modules/item-form.vue:88-170`）；下拉 `/erp/customer/simple-list` 等（`out/data.ts:215-258`） | 菜单 permission 空；按钮 `erp:stock-out:create`（`out/index.vue:153`）、`erp:stock-out:export`（`:160`）、`erp:stock-out:delete`（批量 `:169`、单行 `:215`）、`erp:stock-out:query`（详情 `:185`）、`erp:stock-out:update`（`:192`）、`erp:stock-out:update-status`（`:200`）；page/get 接口另需 `erp:stock-out:query` |

### TODO

- `customer_id` 没有关联 DO，DO 注释明确 `TODO 芋艿：待关联`（`ErpStockOutDO.java:39-41`）；是否关联 `erp_customer.id` 待确认。
- 出库 Service 创建/更新时均调用 `validateCustomer`（`ErpStockOutServiceImpl.java:69,97`），但 `customerId` 在 SaveReqVO 无 `@NotNull`（`ErpStockOutSaveReqVO.java:20-21`）；传入 null 时 `selectById(null)` 返回 null 并抛 `CUSTOMER_NOT_EXISTS`，后端实际不允许为空。

## 表 erp_stock_out_item（其它出库单项）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockOutItemDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/stock/ErpStockOutItemDO.java:17-72`；Mapper `P/dal/mysql/stock/ErpStockOutItemMapper.java:18-28`；Controller 同 `ErpStockOutController.java:47-163`（无独立明细接口）；前端 `F/views/erp/stock/out/data.ts:108-176`、`out/modules/item-form.vue:205-295`、`F/api/erp/stock/out/index.ts:21-35`
- **业务说明**：其它出库单的明细行，保存仓库、产品、单位、单价、数量与金额；随主单批量写入/更新/删除。

### 字段

| # | 列名 | Java 字段 | Java 类型 | MySQL 类型建议 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | bigint NOT NULL AUTO_INCREMENT | 否 | AUTO_INCREMENT | 出库项编号，主键；`@KeySequence("erp_stock_out_item_seq")` | — | `ErpStockOutItemDO.java:31` |
| 2 | out_id | outId | Long | bigint NOT NULL | 否（建议） | 无 | 出库编号 | 逻辑关联 `ErpStockOutDO#getId()`（`ErpStockOutItemDO.java:35`） | `ErpStockOutItemDO.java:37`；`ErpStockOutServiceImpl.java:161` |
| 3 | warehouse_id | warehouseId | Long | bigint NOT NULL | 否（`@NotNull`） | 无 | 仓库编号 | 逻辑关联 `ErpWarehouseDO#getId()`（`ErpStockOutItemDO.java:41`） | `ErpStockOutItemDO.java:43`；`ErpStockOutSaveReqVO.java:44-46` |
| 4 | product_id | productId | Long | bigint NOT NULL | 否（`@NotNull`） | 无 | 产品编号 | 逻辑关联 `ErpProductDO#getId()`（`ErpStockOutItemDO.java:47`） | `ErpStockOutItemDO.java:49`；`ErpStockOutSaveReqVO.java:48-50` |
| 5 | product_unit_id | productUnitId | Long | bigint NOT NULL | 否（服务端冗余） | 无 | 产品单位编号 | 冗余 `ErpProductDO#getUnitId()`（`ErpStockOutItemDO.java:53`） | `ErpStockOutItemDO.java:55`；`ErpStockOutServiceImpl.java:148-150` |
| 6 | product_price | productPrice | BigDecimal | decimal(24,6)（TODO 精度） | 是（无校验） | NULL | 产品单价，单位：元；前端 precision=2 | — | `ErpStockOutItemDO.java:59`；`ErpStockOutSaveReqVO.java:52-53` |
| 7 | count | count | BigDecimal | decimal(24,6)（TODO 精度） | 否（`@NotNull`） | 无 | 产品数量；前端校验 `> 0` | — | `ErpStockOutItemDO.java:63`；`ErpStockOutSaveReqVO.java:55-57`；`out/modules/item-form.vue:172-188` |
| 8 | total_price | totalPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否（服务端计算） | 无 | 合计金额，单位：元 = price * count | — | `ErpStockOutItemDO.java:67`；`ErpStockOutServiceImpl.java:148-150` |
| 9 | remark | remark | String | varchar(500)（TODO 长度） | 是（无校验） | NULL | 备注 | — | `ErpStockOutItemDO.java:71`；`ErpStockOutSaveReqVO.java:59-60` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpStockOutItemDO.java:30`）；diffList 按 id 更新/删除（`ErpStockOutServiceImpl.java:156-170`） |
| 普通索引（建议） | out_id | `selectListByOutId` / `selectListByOutIds`（`ErpStockOutItemMapper.java:18-24`）；级联 `deleteByOutId`（`:26-28`）；主单分页 JOIN（`ErpStockOutMapper.java:30`） |
| 普通索引（建议） | warehouse_id | 主单分页按仓库过滤（`ErpStockOutMapper.java:31`） |
| 普通索引（建议） | product_id | 主单分页按产品过滤（`ErpStockOutMapper.java:32`）；产品删除引用检查（`ErpProductServiceImpl.java:125-127`） |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| （无独立权限串） | 明细无独立接口，随父单 `/erp/stock-out/**` 的 create/update/delete/query 权限读写 | `ErpStockOutController.java:63-135`；`ErpStockOutServiceImpl.java:153-191` | 继承父单 645-650（`SQL:3873-3878`） |

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| — | — | 本表无字典字段；审核状态在父单 `erp_stock_out.status`（`erp_audit_status`） | — |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 其它出库弹窗内嵌明细子表（`F/views/erp/stock/out/modules/item-form.vue`） | `erp/stock/out/index`（与父单同一页面，菜单 id 644，`SQL:3872`） | 随父单 POST `/erp/stock-out/create`、PUT `/erp/stock-out/update` 提交 `items`（`F/api/erp/stock/out/index.ts:21-35,56-63`）；行内查库存 GET `/erp/stock/get` / `/erp/stock/get-count`（`out/modules/item-form.vue:88-170`） | 继承父单 `erp:stock-out:create` / `erp:stock-out:update` |

### TODO

- 经核实，前端出库子表 `totalPrice` 同样由 `watch(() => props.items)`（`out/modules/item-form.vue:71-84`，immediate）在父组件 `handleUpdateItems` 替换 items 引用（`out/modules/form.vue:48-56`）后对所有行执行 `initRow`（`:162-170`）重算，“只在 initRow 计算、不重算”的判断不成立。

## 表 erp_stock_move（库存调拨单）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockMoveDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/stock/ErpStockMoveDO.java:17-62`；Mapper `P/dal/mysql/stock/ErpStockMoveMapper.java:20-44`；Controller `P/controller/admin/stock/ErpStockMoveController.java:45-158`；前端 `F/views/erp/stock/move/data.ts:16-309`、`move/index.vue:14-215`、`F/api/erp/stock/move/index.ts:43-88`
- **业务说明**：库存调拨单主表，记录调拨单号、调拨时间、合计数量/金额、审核状态与附件；审核后按明细同时扣减调出仓、增加调入仓库存。

### 字段

| # | 列名 | Java 字段 | Java 类型 | MySQL 类型建议 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | bigint NOT NULL AUTO_INCREMENT | 否 | AUTO_INCREMENT | 调拨编号，主键；`@KeySequence("erp_stock_move_seq")` | — | `ErpStockMoveDO.java:31` |
| 2 | no | no | String | varchar(64) NOT NULL（TODO 长度） | 否（服务生成） | 无 | 调拨单号；格式 `QCDB + yyyyMMdd + 6 位自增` | 前缀 `QCDB`（`ErpNoRedisDAO.java:34`）；生成 `ErpNoRedisDAO.java:86-93` | `ErpStockMoveDO.java:35`；`ErpStockMoveServiceImpl.java:67-70` |
| 3 | move_time | moveTime | LocalDateTime | datetime NOT NULL | 否（`@NotNull`） | 无 | 调拨时间 | — | `ErpStockMoveDO.java:39`；`ErpStockMoveSaveReqVO.java:26-28` |
| 4 | total_count | totalCount | BigDecimal | decimal(24,6)（TODO 精度） | 否（服务端汇总） | 0（建议） | 合计数量 = Σ 明细 count | — | `ErpStockMoveDO.java:43`；`ErpStockMoveServiceImpl.java:73-76` |
| 5 | total_price | totalPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否（服务端汇总） | 0（建议） | 合计金额，单位：元 | — | `ErpStockMoveDO.java:47`；`ErpStockMoveServiceImpl.java:73-76` |
| 6 | status | status | Integer | tinyint NOT NULL | 否（服务端赋值） | 10（创建固定 PROCESS=10） | 审核状态 | `ErpAuditStatus`：10 / 20；字典 `erp_audit_status` | `ErpStockMoveDO.java:53`；`ErpStockMoveServiceImpl.java:74` |
| 7 | remark | remark | String | varchar(500)（TODO 长度） | 是（无校验） | NULL | 备注 | — | `ErpStockMoveDO.java:57`；`ErpStockMoveSaveReqVO.java:30-31` |
| 8 | file_url | fileUrl | String | varchar(512)（TODO 长度） | 是（无校验） | NULL | 附件 URL | — | `ErpStockMoveDO.java:61`；`ErpStockMoveSaveReqVO.java:33-34` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpStockMoveDO.java:30`）；分页 `ORDER BY id DESC`（`ErpStockMoveMapper.java:27`） |
| 唯一（建议） | no | 生成后 `selectByNo` 查重（`ErpStockMoveServiceImpl.java:67-70`、`ErpStockMoveMapper.java:42-44`）；**需确认** |
| 普通索引（建议） | move_time | 分页时间区间（`ErpStockMoveMapper.java:23`） |
| 普通索引（建议） | status | 分页等值过滤（`ErpStockMoveMapper.java:24`）；审核条件更新（`:37-40`） |
| 普通索引（建议） | creator | 分页等值过滤（`ErpStockMoveMapper.java:25`） |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:stock-move:create | 创建库存调拨单 | `ErpStockMoveController.java:61` | 660（type=3，parent_id=658，`SQL:3888`） |
| erp:stock-move:update | 更新库存调拨单 | `ErpStockMoveController.java:68` | 661（type=3，parent_id=658，`SQL:3889`） |
| erp:stock-move:update-status | 更新库存调拨单状态（审核/反审核） | `ErpStockMoveController.java:76` | 664（type=3，parent_id=658，`SQL:3892`） |
| erp:stock-move:delete | 删除库存调拨单 | `ErpStockMoveController.java:86` | 662（type=3，parent_id=658，`SQL:3890`） |
| erp:stock-move:query | 获得库存调拨单 / 分页 | `ErpStockMoveController.java:95,115` | 659（type=3，parent_id=658，`SQL:3887`） |
| erp:stock-move:export | 导出库存调拨单 Excel | `ErpStockMoveController.java:123` | 663（type=3，parent_id=658，`SQL:3891`） |

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| erp_audit_status | 10 | 未审核（已存在） | `ErpAuditStatus.java:21`；`move/data.ts:233`；`SQL:868` |
| erp_audit_status | 20 | 已审核（已存在） | `ErpAuditStatus.java:22`；`move/data.ts:233`；`SQL:869` |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 库存调拨列表 + 新增/编辑/详情弹窗（`F/views/erp/stock/move/index.vue`、`move/modules/form.vue`、`move/modules/item-form.vue`） | `erp/stock/move/index`（菜单 id 658，`SQL:3886`） | GET `/erp/stock-move/page`（`F/api/erp/stock/move/index.ts:44-49`）；GET `/erp/stock-move/get`（`:54`）；POST `/erp/stock-move/create`（`:61`）；PUT `/erp/stock-move/update`（`:66`）；PUT `/erp/stock-move/update-status`（`:71`）；DELETE `/erp/stock-move/delete`（`:78`）；download `/erp/stock-move/export-excel`（`:87`）；行内查库存 GET `/erp/stock/get` / `/erp/stock/get-count`（`move/modules/item-form.vue:119-160`） | 菜单 permission 空；按钮 `erp:stock-move:create`（`move/index.vue:153`）、`erp:stock-move:export`（`:160`）、`erp:stock-move:delete`（批量 `:169`、单行 `:215`）、`erp:stock-move:query`（详情 `:185`）、`erp:stock-move:update`（`:192`）、`erp:stock-move:update-status`（`:200`）；page/get 接口另需 `erp:stock-move:query` |

### TODO

- `ErpStockMoveSaveReqVO` 有 `customerId`（`ErpStockMoveSaveReqVO.java:23-24`），但 `ErpStockMoveDO` 无此字段（`ErpStockMoveDO.java:30-61`）；`BeanUtils.toBean` 时被丢弃，且 Service 完全不校验（`ErpStockMoveServiceImpl.java:63-81`）。是否删除该 VO 字段待确认。
- `STOCK_MOVE_*` 错误码与 `STOCK_OUT_*` 完全重复（同为 `1_030_402_000`～`005`，`ErrorCodeConstants.java:103-108` 与 `:111-116`），需确认修码方案。
- 前端 API 类型 `ErpStockMoveApi.StockMove` 使用 `outTime`/`fromWarehouseId`（`F/api/erp/stock/move/index.ts:10-16`），而页面与后端实际用 `moveTime`（`move/data.ts:193,271`；`ErpStockMoveDO.java:39`）；类型定义需修正待确认。
- 调拨时间 `move_time` 在 `ErpStockMovePageReqVO` 无 `@NotNull`（分页可空，正常）；是否需要在创建时强制 `moveTime` 不早于当前时间等业务限制待确认。

## 表 erp_stock_move_item（库存调拨单项）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockMoveItemDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/stock/ErpStockMoveItemDO.java:17-78`；Mapper `P/dal/mysql/stock/ErpStockMoveItemMapper.java:18-28`；Controller 同 `ErpStockMoveController.java:45-158`（无独立明细接口）；前端 `F/views/erp/stock/move/data.ts:91-165`、`move/modules/item-form.vue:220-322`、`F/api/erp/stock/move/index.ts:25-39`
- **业务说明**：库存调拨单的明细行，记录调出仓库、调入仓库、产品、单位、单价、数量与金额；审核后同一行产生调出与调入两条库存流水。

### 字段

| # | 列名 | Java 字段 | Java 类型 | MySQL 类型建议 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | bigint NOT NULL AUTO_INCREMENT | 否 | AUTO_INCREMENT | 调拨项编号，主键；`@KeySequence("erp_stock_move_item_seq")` | — | `ErpStockMoveItemDO.java:31` |
| 2 | move_id | moveId | Long | bigint NOT NULL | 否（建议） | 无 | 调拨编号 | 逻辑关联 `ErpStockMoveDO#getId()`（`ErpStockMoveItemDO.java:35`） | `ErpStockMoveItemDO.java:37`；`ErpStockMoveServiceImpl.java:162` |
| 3 | from_warehouse_id | fromWarehouseId | Long | bigint NOT NULL | 否（`@NotNull`） | 无 | 调出仓库编号 | 逻辑关联 `ErpWarehouseDO#getId()`（`ErpStockMoveItemDO.java:41`） | `ErpStockMoveItemDO.java:43`；`ErpStockMoveSaveReqVO.java:47-49` |
| 4 | to_warehouse_id | toWarehouseId | Long | bigint NOT NULL | 否（`@NotNull`） | 无 | 调入仓库编号；与调出仓库不能相同（`@AssertTrue`） | 逻辑关联 `ErpWarehouseDO#getId()`（`ErpStockMoveItemDO.java:47`） | `ErpStockMoveItemDO.java:49`；`ErpStockMoveSaveReqVO.java:51-53,69-73` |
| 5 | product_id | productId | Long | bigint NOT NULL | 否（`@NotNull`） | 无 | 产品编号 | 逻辑关联 `ErpProductDO#getId()`（`ErpStockMoveItemDO.java:53`） | `ErpStockMoveItemDO.java:55`；`ErpStockMoveSaveReqVO.java:55-57` |
| 6 | product_unit_id | productUnitId | Long | bigint NOT NULL | 否（服务端冗余） | 无 | 产品单位编号 | 冗余 `ErpProductDO#getUnitId()`（`ErpStockMoveItemDO.java:59`） | `ErpStockMoveItemDO.java:61`；`ErpStockMoveServiceImpl.java:149-151` |
| 7 | product_price | productPrice | BigDecimal | decimal(24,6)（TODO 精度） | 是（无校验） | NULL | 产品单价，单位：元；前端 precision=2 | — | `ErpStockMoveItemDO.java:65`；`ErpStockMoveSaveReqVO.java:59-60` |
| 8 | count | count | BigDecimal | decimal(24,6)（TODO 精度） | 否（`@NotNull`） | 无 | 产品数量；前端校验 `> 0` | — | `ErpStockMoveItemDO.java:69`；`ErpStockMoveSaveReqVO.java:62-64`；`move/modules/item-form.vue:184-203` |
| 9 | total_price | totalPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否（服务端计算） | 无 | 合计金额，单位：元 = price * count | — | `ErpStockMoveItemDO.java:73`；`ErpStockMoveServiceImpl.java:149-151` |
| 10 | remark | remark | String | varchar(500)（TODO 长度） | 是（无校验） | NULL | 备注 | — | `ErpStockMoveItemDO.java:77`；`ErpStockMoveSaveReqVO.java:66-67` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpStockMoveItemDO.java:30`）；diffList 按 id 更新/删除（`ErpStockMoveServiceImpl.java:157-171`） |
| 普通索引（建议） | move_id | `selectListByMoveId` / `selectListByMoveIds`（`ErpStockMoveItemMapper.java:18-24`）；级联 `deleteByMoveId`（`:26-28`）；主单分页 JOIN（`ErpStockMoveMapper.java:30`） |
| 普通索引（建议） | from_warehouse_id | 主单分页按调出仓库过滤（`ErpStockMoveMapper.java:30`） |
| 普通索引（建议） | product_id | 主单分页按产品过滤（`ErpStockMoveMapper.java:31-32`）；审核时按产品查库存（`ErpStockMoveServiceImpl.java:129-137`） |
| 普通索引（可选） | to_warehouse_id | 审核时按 `(productId, toWarehouseId)` 增加库存（`ErpStockMoveServiceImpl.java:135-137`），明细表本身无直接过滤；是否单列待确认 |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| （无独立权限串） | 明细无独立接口，随父单 `/erp/stock-move/**` 的 create/update/delete/query 权限读写 | `ErpStockMoveController.java:59-131`；`ErpStockMoveServiceImpl.java:154-192` | 继承父单 659-664（`SQL:3887-3892`） |

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| — | — | 本表无字典字段；审核状态在父单 `erp_stock_move.status`（`erp_audit_status`） | — |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 库存调拨弹窗内嵌明细子表（`F/views/erp/stock/move/modules/item-form.vue`） | `erp/stock/move/index`（与父单同一页面，菜单 id 658，`SQL:3886`） | 随父单 POST `/erp/stock-move/create`、PUT `/erp/stock-move/update` 提交 `items`（`F/api/erp/stock/move/index.ts:25-39,60-67`）；行内查库存 GET `/erp/stock/get` / `/erp/stock/get-count`（`move/modules/item-form.vue:119-160`） | 继承父单 `erp:stock-move:create` / `erp:stock-move:update` |

### TODO

- 产品删除引用检查只覆盖入库项/出库项/盘点项，**未检查调拨项**（`ErpProductServiceImpl.java:122-130`）；删除被调拨单引用的产品可能留下悬空明细，是否补校验待确认。
- 经核实，前端调拨子表 `totalPrice` 由 `watch(() => props.items)`（`move/modules/item-form.vue:71-84`，immediate）在父组件 `handleUpdateItems` 替换 items 引用（`move/modules/form.vue:48-56`）后对所有行执行 `initRow`（`:174-182`）重算，“只在 initRow 计算、不重算”的判断不成立。

## 表 erp_stock_check（库存盘点单）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockCheckDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/stock/ErpStockCheckDO.java:17-62`；Mapper `P/dal/mysql/stock/ErpStockCheckMapper.java:20-44`；Controller `P/controller/admin/stock/ErpStockCheckController.java:42-147`；前端 `F/views/erp/stock/check/data.ts:16-309`、`check/index.vue:14-215`、`F/api/erp/stock/check/index.ts:41-88`
- **业务说明**：库存盘点单主表，记录盘点单号、盘点时间、合计盈亏数量/金额、审核状态与附件；审核后按明细盈亏方向调整库存。

### 字段

| # | 列名 | Java 字段 | Java 类型 | MySQL 类型建议 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | bigint NOT NULL AUTO_INCREMENT | 否 | AUTO_INCREMENT | 盘点编号，主键；`@KeySequence("erp_stock_check_seq")` | — | `ErpStockCheckDO.java:31` |
| 2 | no | no | String | varchar(64) NOT NULL（TODO 长度） | 否（服务生成） | 无 | 盘点单号；格式 `QCPD + yyyyMMdd + 6 位自增` | 前缀 `QCPD`（`ErpNoRedisDAO.java:39`）；生成 `ErpNoRedisDAO.java:86-93` | `ErpStockCheckDO.java:35`；`ErpStockCheckServiceImpl.java:66-69` |
| 3 | check_time | checkTime | LocalDateTime | datetime NOT NULL | 否（`@NotNull`） | 无 | 盘点时间 | — | `ErpStockCheckDO.java:39`；`ErpStockCheckSaveReqVO.java:20-22` |
| 4 | total_count | totalCount | BigDecimal | decimal(24,6)（TODO 精度） | 否（服务端汇总） | 0（建议） | 合计数量 = Σ 明细 count（盈亏数量合计，可为负） | — | `ErpStockCheckDO.java:43`；`ErpStockCheckServiceImpl.java:72-75` |
| 5 | total_price | totalPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否（服务端汇总） | 0（建议） | 合计金额，单位：元 | — | `ErpStockCheckDO.java:47`；`ErpStockCheckServiceImpl.java:72-75` |
| 6 | status | status | Integer | tinyint NOT NULL | 否（服务端赋值） | 10（创建固定 PROCESS=10） | 审核状态 | `ErpAuditStatus`：10 / 20；字典 `erp_audit_status` | `ErpStockCheckDO.java:53`；`ErpStockCheckServiceImpl.java:73` |
| 7 | remark | remark | String | varchar(500)（TODO 长度） | 是（无校验） | NULL | 备注 | — | `ErpStockCheckDO.java:57`；`ErpStockCheckSaveReqVO.java:24-25` |
| 8 | file_url | fileUrl | String | varchar(512)（TODO 长度） | 是（无校验） | NULL | 附件 URL | — | `ErpStockCheckDO.java:61`；`ErpStockCheckSaveReqVO.java:27-28` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpStockCheckDO.java:30`）；分页 `ORDER BY id DESC` 与 `GROUP BY id`（`ErpStockCheckMapper.java:27,32`） |
| 唯一（建议） | no | 生成后 `selectByNo` 查重（`ErpStockCheckServiceImpl.java:66-69`、`ErpStockCheckMapper.java:42-44`）；**需确认** |
| 普通索引（建议） | check_time | 分页时间区间（`ErpStockCheckMapper.java:23`） |
| 普通索引（建议） | status | 分页等值过滤（`ErpStockCheckMapper.java:24`）；审核条件更新（`:37-40`） |
| 普通索引（建议） | creator | 分页等值过滤（`ErpStockCheckMapper.java:26`） |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| erp:stock-check:create | 创建库存盘点单 | `ErpStockCheckController.java:56` | 667（type=3，parent_id=665，`SQL:3895`） |
| erp:stock-check:update | 更新库存盘点单 | `ErpStockCheckController.java:63` | 668（type=3，parent_id=665，`SQL:3896`） |
| erp:stock-check:update-status | 更新库存盘点单状态（审核/反审核） | `ErpStockCheckController.java:71` | 671（type=3，parent_id=665，`SQL:3899`） |
| erp:stock-check:delete | 删除库存盘点单 | `ErpStockCheckController.java:81` | 669（type=3，parent_id=665，`SQL:3897`） |
| erp:stock-check:query | 获得库存盘点单 / 分页 | `ErpStockCheckController.java:90,107` | 666（type=3，parent_id=665，`SQL:3894`） |
| erp:stock-check:export | 导出库存盘点单 Excel | `ErpStockCheckController.java:115` | 670（type=3，parent_id=665，`SQL:3898`） |

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| erp_audit_status | 10 | 未审核（已存在） | `ErpAuditStatus.java:21`；`check/data.ts:234`；`SQL:868` |
| erp_audit_status | 20 | 已审核（已存在） | `ErpAuditStatus.java:22`；`check/data.ts:234`；`SQL:869` |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 库存盘点列表 + 新增/编辑/详情弹窗（`F/views/erp/stock/check/index.vue`、`check/modules/form.vue`、`check/modules/item-form.vue`） | `erp/stock/check/index`（菜单 id 665，`SQL:3893`） | GET `/erp/stock-check/page`（`F/api/erp/stock/check/index.ts:42-47`）；GET `/erp/stock-check/get`（`:52`）；POST `/erp/stock-check/create`（`:59`）；PUT `/erp/stock-check/update`（`:64`）；PUT `/erp/stock-check/update-status`（`:69`）；DELETE `/erp/stock-check/delete`（`:76`）；download `/erp/stock-check/export-excel`（`:85`）；行内查库存 GET `/erp/stock/get` / `/erp/stock/get-count`（`check/modules/item-form.vue:118-159`） | 菜单 permission 空；按钮 `erp:stock-check:create`（`check/index.vue:153`）、`erp:stock-check:export`（`:160`）、`erp:stock-check:delete`（批量 `:169`、单行 `:215`）、`erp:stock-check:query`（详情 `:185`）、`erp:stock-check:update`（`:192`）、`erp:stock-check:update-status`（`:200`）；page/get 接口另需 `erp:stock-check:query` |

### TODO

- Controller 的 `@Tag` 与全部 `@Operation` 文案写成“库存调拨单”（`ErpStockCheckController.java:40,55,62,70,79,88,106,114`），与实际盘点语义不符；是否修正待确认。
- `ErpStockCheckSaveReqVO` 的 `@Schema` 也写成“其它出库单”“出库时间”“出库项列表”（`ErpStockCheckSaveReqVO.java:13,20,30`），需一并修正。

## 表 erp_stock_check_item（库存盘点单项）

- **DO**：`cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockCheckItemDO`（extends BaseDO）
- **来源**：DO `P/dal/dataobject/stock/ErpStockCheckItemDO.java:17-82`；Mapper `P/dal/mysql/stock/ErpStockCheckItemMapper.java:18-28`；Controller 同 `ErpStockCheckController.java:42-147`（无独立明细接口）；前端 `F/views/erp/stock/check/data.ts:91-167`、`check/modules/item-form.vue:224-314`、`F/api/erp/stock/check/index.ts:22-37`
- **业务说明**：库存盘点单的明细行，记录仓库、产品、单位、账面数量、实际数量、盈亏数量、单价与金额；审核时按盈亏数量调整库存。

### 字段

| # | 列名 | Java 字段 | Java 类型 | MySQL 类型建议 | 允许空 | 默认 | 说明 | 枚举/关联 | 来源 |
|---|---|---|---|---|---|---|---|---|---|
| 1 | id | id | Long | bigint NOT NULL AUTO_INCREMENT | 否 | AUTO_INCREMENT | 盘点项编号，主键；`@KeySequence("erp_stock_check_item_seq")` | — | `ErpStockCheckItemDO.java:31` |
| 2 | check_id | checkId | Long | bigint NOT NULL | 否（建议） | 无 | 盘点编号 | 逻辑关联 `ErpStockCheckDO#getId()`（`ErpStockCheckItemDO.java:35`） | `ErpStockCheckItemDO.java:37`；`ErpStockCheckServiceImpl.java:164` |
| 3 | warehouse_id | warehouseId | Long | bigint NOT NULL | 否（`@NotNull`） | 无 | 仓库编号 | 逻辑关联 `ErpWarehouseDO#getId()`（`ErpStockCheckItemDO.java:41`） | `ErpStockCheckItemDO.java:43`；`ErpStockCheckSaveReqVO.java:41-43` |
| 4 | product_id | productId | Long | bigint NOT NULL | 否（`@NotNull`） | 无 | 产品编号 | 逻辑关联 `ErpProductDO#getId()`（`ErpStockCheckItemDO.java:47`） | `ErpStockCheckItemDO.java:49`；`ErpStockCheckSaveReqVO.java:45-47` |
| 5 | product_unit_id | productUnitId | Long | bigint NOT NULL | 否（服务端冗余） | 无 | 产品单位编号 | 冗余 `ErpProductDO#getUnitId()`（`ErpStockCheckItemDO.java:53`） | `ErpStockCheckItemDO.java:55`；`ErpStockCheckServiceImpl.java:152-154` |
| 6 | product_price | productPrice | BigDecimal | decimal(24,6)（TODO 精度） | 是（无校验） | NULL | 产品单价，单位：元；前端 precision=2 | — | `ErpStockCheckItemDO.java:59`；`ErpStockCheckSaveReqVO.java:49-50` |
| 7 | stock_count | stockCount | BigDecimal | decimal(24,6)（TODO 精度） | 否（`@NotNull`） | 无 | 账面数量（当前库存） | — | `ErpStockCheckItemDO.java:63`；`ErpStockCheckSaveReqVO.java:52-54` |
| 8 | actual_count | actualCount | BigDecimal | decimal(24,6)（TODO 精度） | 否（`@NotNull`） | 无 | 实际数量（实际库存） | — | `ErpStockCheckItemDO.java:67`；`ErpStockCheckSaveReqVO.java:56-58` |
| 9 | count | count | BigDecimal | decimal(24,6)（TODO 精度） | 否（`@NotNull`） | 无 | 盈亏数量；DO 注释 `count = stockCount - actualCount`，与前端实际计算方向相反（见 TODO） | — | `ErpStockCheckItemDO.java:73`；`ErpStockCheckSaveReqVO.java:60-62` |
| 10 | total_price | totalPrice | BigDecimal | decimal(24,6)（TODO 精度） | 否（服务端计算） | 无 | 合计金额，单位：元 = price * count | — | `ErpStockCheckItemDO.java:77`；`ErpStockCheckServiceImpl.java:152-154` |
| 11 | remark | remark | String | varchar(500)（TODO 长度） | 是（无校验） | NULL | 备注 | — | `ErpStockCheckItemDO.java:81`；`ErpStockCheckSaveReqVO.java:64-65` |

### 索引/唯一键建议

| 类型 | 列 | 依据（查询条件或校验，带 file:line） |
|---|---|---|
| 主键 | id | `@TableId`（`ErpStockCheckItemDO.java:30`）；diffList 按 id 更新/删除（`ErpStockCheckServiceImpl.java:157-174`） |
| 普通索引（建议） | check_id | `selectListByCheckId` / `selectListByCheckIds`（`ErpStockCheckItemMapper.java:18-24`）；级联 `deleteByCheckId`（`:26-28`）；主单分页 JOIN（`ErpStockCheckMapper.java:29`） |
| 普通索引（建议） | warehouse_id | 主单分页按仓库过滤（`ErpStockCheckMapper.java:30`） |
| 普通索引（建议） | product_id | 主单分页按产品过滤（`ErpStockCheckMapper.java:31`）；产品删除引用检查（`ErpProductServiceImpl.java:128-130`） |

### 权限串

| 权限串 | 用途 | 来源 file:line | 已有菜单 id（若公开 SQL 中已有） |
|---|---|---|---|
| （无独立权限串） | 明细无独立接口，随父单 `/erp/stock-check/**` 的 create/update/delete/query 权限读写 | `ErpStockCheckController.java:54-123`；`ErpStockCheckServiceImpl.java:157-195` | 继承父单 666-671（`SQL:3894-3899`） |

### 字典

| dict_type | 值 | 标签 | 来源 file:line |
|---|---|---|---|
| — | — | 本表无字典字段；审核状态在父单 `erp_stock_check.status`（`erp_audit_status`） | — |

### 前端映射

| 页面/组件 | 菜单 component 字符串 | 使用的 API | 页面权限 |
|---|---|---|---|
| 库存盘点弹窗内嵌明细子表（`F/views/erp/stock/check/modules/item-form.vue`） | `erp/stock/check/index`（与父单同一页面，菜单 id 665，`SQL:3893`） | 随父单 POST `/erp/stock-check/create`、PUT `/erp/stock-check/update` 提交 `items`（`F/api/erp/stock/check/index.ts:22-37,58-65`）；行内查库存 GET `/erp/stock/get` / `/erp/stock/get-count`（`check/modules/item-form.vue:118-159`） | 继承父单 `erp:stock-check:create` / `erp:stock-check:update` |

### TODO

- `count` 语义冲突：DO 注释为 `count = stockCount - actualCount`（`ErpStockCheckItemDO.java:71-73`），前端实际计算为 `actualCount - stockCount`（`check/modules/item-form.vue:161-178`），审核逻辑又按 `count > 0` 走 `CHECK_MORE_IN` 盘盈入库（`ErpStockCheckServiceImpl.java:129-137`）。三者只有 DO 注释方向相反，需确认以哪个为准并修正注释/校验。
- 服务端不校验 `count = stockCount - actualCount`，三个数量全部由前端传入（`ErpStockCheckSaveReqVO.java:52-62`、`ErpStockCheckServiceImpl.java:152-154`）；是否补服务端一致性校验待确认。
- `ErpStockCheckRespVO.Item` 响应对象仍带 `@NotNull`（`ErpStockCheckRespVO.java:86-95`），响应校验通常无效；是否清理待确认。

## 校验记录

> 独立核验报告问题逐条回源码核实后的处理结果（仅修改本片段，未改源码）。

| # | 表 | 问题摘要 | 结果 | 说明 |
|---|---|---|---|---|
| 1 | erp_stock_in | 供应商下拉 API 路径错误 | fixed | 源码 `getSupplierSimpleList()` 实际请求 `/erp/supplier/simple-list`（`api/erp/purchase/supplier/index.ts:35-38`），已更正。 |
| 2 | erp_stock_out | 客户下拉 API 路径错误 | fixed | 源码 `getCustomerSimpleList()` 实际请求 `/erp/customer/simple-list`（`api/erp/sale/customer/index.ts:35-38`），已更正。 |
| 3 | erp_stock_in / erp_stock_out / erp_stock_move | totalPrice 只在 initRow 计算、handleRowChange 不重算 | fixed | 三处 item-form 的 `watch(() => props.items)` 为 immediate（:71-84），父组件 `handleUpdateItems` 每次替换 items 引用（form.vue:48-56），initRow 会对所有行重算；三条 TODO 已改写。 |
| 4 | erp_warehouse | get/update/delete 均校验存在 | fixed | `validateWarehouseExists`（:80-84）仅被 update（:47-53）与 delete（:73-78）调用，`getWarehouse`（:87-89）直接 selectById；已改为 update/delete 校验、get 不校验。 |
| 5 | erp_warehouse | 行号偏差 | fixed | `eqIfPresent(status)` 在 `ErpWarehouseMapper.java:23`；`CommonStatusEnum` ENABLE/DISABLE 在 19-20；已更正。 |
| 6 | erp_stock | 索引与默认值行号偏差 | fixed | productId/warehouseId 过滤在 `ErpStockMapper.java:28/29`；写 0 在 `ErpStockServiceImpl.java:68`（:32 是 NEGATIVE_STOCK_COUNT_ENABLE）；已更正。 |
| 7 | erp_stock_move_item | LEFT JOIN 行号偏差 | fixed | fromWarehouseId 过滤在 `ErpStockMoveMapper.java:30`（:31 为 productId）；已更正。 |
| 8 | erp_stock_in / erp_stock_out | 空供应商/空客户待确认 | fixed | Service 调用 validateSupplier/validateCustomer，null 时 `selectById(null)` 返回 null 并抛 `*_NOT_EXISTS`，实际不允许为空；两处 TODO 已改为结论。 |
| 9 | 多个表 | javadoc 行号指向注释结束符 | fixed | 逐项对照 DO 源码，将“枚举/关联”列的 25 处行号改为实际 `{@link}` 所在行（整体减 1）。 |
| 10 | erp_stock_in / erp_stock_out / erp_stock_move / erp_stock_check | “无数据库唯一约束”绝对断言 | fixed | 公开 SQL 中 `CREATE TABLE erp*` 计数为 0（`backend/sql/mysql/ruoyi-vue-pro.sql`），也无其它 erp*.sql；已改为“无 DDL，无法确认数据库唯一键，代码仅 selectByNo 查重”。 |
