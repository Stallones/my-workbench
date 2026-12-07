# ERP 测试与可运行性侦察

侦察时间：2026-11-15。范围：`backend/`（yudao-boot-mini 底座）与 `_ref/ruoyi-vue-pro/`（主仓，ERP 源码来源）。

## 0. 先澄清仓库位置与总体结论

- 按 `docs/upstream.md:7-8`，`backend/` 是底座仓库，`_ref/ruoyi-vue-pro/` 才是含 ERP 源码的“主仓”。
- `backend/` 当前**没有** `yudao-module-erp` 目录；根 `pom.xml:25` 中 ERP module 被注释，`yudao-server/pom.xml:97-102` 中 ERP 依赖也被注释（与 `docs/upstream.md:27` 一致）。
- 5 个 ERP 测试类只存在于 `_ref/ruoyi-vue-pro/yudao-module-erp/src/test/java/...`，共 19 个 `@Test`。
- 5 个测试类**全部**继承 `BaseMockitoUnitTest`，不启动 Spring，不连 H2/MySQL/Redis，Mapper 全部用 Mockito mock。
- 因此：现有 ERP 测试没有任何“必须 MySQL/Redis”的用例；真正会阻塞后续工作的是 `backend` 缺 ERP 模块、缺 test starter 模块，以及 ERP 建表 SQL 不在两个 checkout 中。

## 1. 五个测试类分别覆盖什么

基类定义：

- `BaseMockitoUnitTest`：`_ref/ruoyi-vue-pro/yudao-framework/yudao-spring-boot-starter-test/src/main/java/cn/iocoder/yudao/framework/test/core/ut/BaseMockitoUnitTest.java:11-12`，只有 `@ExtendWith(MockitoExtension.class)`，无 Spring 上下文。
- `BaseDbUnitTest`：同目录 `BaseDbUnitTest.java:24-45`，`@SpringBootTest` + `@ActiveProfiles("unit-test")` + `@Sql("/sql/clean.sql")`，导入 H2/Druid/MyBatis 配置。
- `BaseDbAndRedisUnitTest`：同目录 `BaseDbAndRedisUnitTest.java:27-53`，在 DB 基础上增加 `RedisTestConfiguration`（内嵌 jedis-mock）。
- 测试 starter 依赖：`yudao-spring-boot-starter-test/pom.xml:18-58`，含 `mockito-inline`、`spring-boot-starter-test`、`h2`、`jedis-mock`、`podam`。

### 1.1 `ErpPurchaseOrderServiceImplTest`（5 个用例）

- 文件：`_ref/ruoyi-vue-pro/yudao-module-erp/src/test/java/cn/iocoder/yudao/module/erp/service/purchase/ErpPurchaseOrderServiceImplTest.java`
- 基类：`BaseMockitoUnitTest`（`:31`）。
- 被测类：`ErpPurchaseOrderServiceImpl`（`@InjectMocks`，`:33-34`）。
- Mock：
  - `ErpPurchaseOrderMapper`（`:36-37`）
  - `ErpPurchaseOrderItemMapper`（`:38-39`）
  - `ErpProductService`（`:40-41`）
- 未 mock 但真实实现类里存在的字段：`ErpNoRedisDAO`、`ErpSupplierService`、`ErpAccountService`（生产类 `ErpPurchaseOrderServiceImpl.java:45-58`），这些字段在 Mockito 中保持 null，但被测试的方法不触碰它们。
- 覆盖：
  - `updatePurchaseOrderInCount`：数量相同但 scale 不同不更新订单项（`:43-55`）；数量变化时更新订单项并更新订单汇总（`:57-71`）；超过订单数量抛 `PURCHASE_ORDER_ITEM_IN_FAIL_PRODUCT_EXCEED`（`:73-85`）。
  - `updatePurchaseOrderReturnCount`：相同 scale 差异不更新（`:87-99`）；超过已入库数量抛 `PURCHASE_ORDER_ITEM_RETURN_FAIL_IN_EXCEED`（`:101-113`）。
- 被测生产方法：`service/purchase/ErpPurchaseOrderServiceImpl.java:191-208`（入库数量）、`:211-228`（退货数量）。
- H2/MySQL/Redis：均不依赖。

### 1.2 `ErpPurchaseReturnServiceImplTest`（3 个用例）

- 文件：`_ref/ruoyi-vue-pro/yudao-module-erp/src/test/java/cn/iocoder/yudao/module/erp/service/purchase/ErpPurchaseReturnServiceImplTest.java`
- 基类：`BaseMockitoUnitTest`（`:24`）。
- 被测类：`ErpPurchaseReturnServiceImpl`（`:26-27`）。
- Mock：仅 `ErpPurchaseReturnMapper`（`:29-30`）。
- 覆盖 `updatePurchaseReturnRefundPrice`：金额相同但 scale 不同不更新（`:32-42`）；金额变化时更新（`:44-57`）；超过总金额抛 `PURCHASE_RETURN_FAIL_REFUND_PRICE_EXCEED`（`:59-69`）。
- 被测生产方法：`service/purchase/ErpPurchaseReturnServiceImpl.java:187-196`。
- H2/MySQL/Redis：均不依赖。未 mock 的 `ErpNoRedisDAO`、`ErpProductService`、`ErpPurchaseOrderService`、`ErpAccountService`、`ErpStockRecordService`（生产类 `:50-66`）不会被调用。

### 1.3 `ErpSaleOrderServiceImplTest`（5 个用例）

- 文件：`_ref/ruoyi-vue-pro/yudao-module-erp/src/test/java/cn/iocoder/yudao/module/erp/service/sale/ErpSaleOrderServiceImplTest.java`
- 基类：`BaseMockitoUnitTest`（`:31`）。
- 被测类：`ErpSaleOrderServiceImpl`（`:33-34`）。
- Mock：`ErpSaleOrderMapper`（`:36-37`）、`ErpSaleOrderItemMapper`（`:38-39`）、`ErpProductService`（`:40-41`）。
- 未 mock：`ErpNoRedisDAO`、`ErpCustomerService`、`ErpAccountService`、`AdminUserApi`（生产类 `ErpSaleOrderServiceImpl.java:46-62`），被测试方法不触碰。
- 覆盖：
  - `updateSaleOrderOutCount`：scale 相同不更新（`:43-55`）；超过订单数量抛 `SALE_ORDER_ITEM_OUT_FAIL_PRODUCT_EXCEED`（`:57-69`）。
  - `updateSaleOrderReturnCount`：scale 相同不更新（`:71-83`）；变化时更新（`:85-99`）；超过已出库数量抛 `SALE_ORDER_ITEM_RETURN_FAIL_OUT_EXCEED`（`:101-113`）。
- 被测生产方法：`service/sale/ErpSaleOrderServiceImpl.java:203-220`、`:223-240`。
- H2/MySQL/Redis：均不依赖。

### 1.4 `ErpSaleOutServiceImplTest`（3 个用例）

- 文件：`_ref/ruoyi-vue-pro/yudao-module-erp/src/test/java/cn/iocoder/yudao/module/erp/service/sale/ErpSaleOutServiceImplTest.java`
- 基类：`BaseMockitoUnitTest`（`:24`）。
- 被测类：`ErpSaleOutServiceImpl`（`:26-27`）。
- Mock：仅 `ErpSaleOutMapper`（`:29-30`）。
- 覆盖 `updateSaleInReceiptPrice`：scale 相同不更新（`:32-42`）；金额变化时更新（`:44-57`）；超过总金额抛 `SALE_OUT_FAIL_RECEIPT_PRICE_EXCEED`（`:59-69`）。
- 被测生产方法：`service/sale/ErpSaleOutServiceImpl.java:199-208`。
- H2/MySQL/Redis：均不依赖。未 mock 的 `ErpNoRedisDAO`、`ErpProductService`、`ErpSaleOrderService`、`ErpAccountService`、`ErpStockRecordService`、`AdminUserApi`（生产类 `:51-70`）不会被调用。

### 1.5 `ErpSaleReturnServiceImplTest`（3 个用例）

- 文件：`_ref/ruoyi-vue-pro/yudao-module-erp/src/test/java/cn/iocoder/yudao/module/erp/service/sale/ErpSaleReturnServiceImplTest.java`
- 基类：`BaseMockitoUnitTest`（`:24`）。
- 被测类：`ErpSaleReturnServiceImpl`（`:26-27`）。
- Mock：仅 `ErpSaleReturnMapper`（`:29-30`）。
- 覆盖 `updateSaleReturnRefundPrice`：scale 相同不更新（`:32-42`）；金额变化时更新（`:44-57`）；超过总金额抛 `SALE_RETURN_FAIL_REFUND_PRICE_EXCEED`（`:59-69`）。
- 被测生产方法：`service/sale/ErpSaleReturnServiceImpl.java:199-208`。
- H2/MySQL/Redis：均不依赖。未 mock 的 `ErpNoRedisDAO`、`ErpProductService`、`ErpSaleOrderService`、`ErpAccountService`、`ErpStockRecordService`、`AdminUserApi`（生产类 `:51-70`）不会被调用。

### 1.6 覆盖缺口

这 19 个用例只覆盖“回写数量/金额时的 BigDecimal scale 比较与上限校验”，**没有覆盖** create/update/delete/审核、库存变更、Redis 单号生成、system 用户校验、controller 层和 Mapper SQL。

## 2. 不依赖外部服务即可运行的测试清单与命令

### 2.1 清单

全部 5 个类、19 个用例都可只靠 Mockito + JUnit 5 运行，不需要 H2、MySQL、Redis、RabbitMQ、Nacos 等：

| 测试类 | 用例数 | 外部依赖 |
|---|---:|---|
| `ErpPurchaseOrderServiceImplTest` | 5 | 无 |
| `ErpPurchaseReturnServiceImplTest` | 3 | 无 |
| `ErpSaleOrderServiceImplTest` | 5 | 无 |
| `ErpSaleOutServiceImplTest` | 3 | 无 |
| `ErpSaleReturnServiceImplTest` | 3 | 无 |

### 2.2 在 `_ref/ruoyi-vue-pro` 运行

前置事实：`_ref/ruoyi-vue-pro/pom.xml:25` 中 ERP module 仍被注释；`_ref/ruoyi-vue-pro/yudao-framework/pom.xml:26` 已包含 `yudao-spring-boot-starter-test`。因此有两种方式：

方式 A（不改根 pom，先安装依赖，再按单模块跑）：

```bash
cd /home/marcus/project/my-workbench/_ref/ruoyi-vue-pro
# 首次需要把 parent/BOM/framework/system 等 2026.10-SNAPSHOT 装进本地仓库
mvn -DskipTests install

mvn -f yudao-module-erp/pom.xml test \
  -Dtest='ErpPurchaseOrderServiceImplTest,ErpPurchaseReturnServiceImplTest,ErpSaleOrderServiceImplTest,ErpSaleOutServiceImplTest,ErpSaleReturnServiceImplTest'
```

方式 B（临时取消 `pom.xml:25` 的注释后，走 reactor）：

```bash
cd /home/marcus/project/my-workbench/_ref/ruoyi-vue-pro
mvn -pl yudao-module-erp -am test \
  -Dtest='ErpPurchaseOrderServiceImplTest,ErpPurchaseReturnServiceImplTest,ErpSaleOrderServiceImplTest,ErpSaleOutServiceImplTest,ErpSaleReturnServiceImplTest' \
  -Dsurefire.failIfNoSpecifiedTests=false
```

说明：

- 方式 A 中 `mvn -f yudao-module-erp/pom.xml test` 会通过默认 `relativePath=../pom.xml` 读取父 pom；它不会把 ERP 加入 reactor，所以必须先把 `yudao-module-system`、framework starters、`yudao-dependencies` 等安装到本地仓库。
- 方式 B 的 `-am` 会构建 ERP 依赖的 system/framework 模块；`-Dsurefire.failIfNoSpecifiedTests=false` 避免其它模块因 `-Dtest` 过滤后没有匹配用例而失败。
- 只跑单个类可把 `-Dtest` 换成类名，例如 `-Dtest=ErpSaleOrderServiceImplTest`。
- 测试 starter 在 ERP pom 中没有写 scope（`yudao-module-erp/pom.xml:57-61`），由 `_ref/ruoyi-vue-pro/yudao-dependencies/pom.xml:420-426` 的 dependencyManagement 统一设为 `test`。

### 2.3 在 `backend` 运行

当前 **0 个 ERP 测试可运行**：

- `backend/pom.xml:25` ERP module 被注释，且 `backend/yudao-module-erp` 目录不存在；`mvn -pl yudao-module-erp test` 会报 “Could not find the selected project in the reactor”。
- `backend/yudao-framework/pom.xml:12-30` 没有 `yudao-spring-boot-starter-test` 子模块，`backend/yudao-framework/yudao-spring-boot-starter-test` 目录也不存在。
- `backend/yudao-server/src/test/java/cn/iocoder/yudao/ProjectReactor.java:26` 只是一个带 `main()` 的改名工具，不是 JUnit 测试；backend 执行 `mvn test` 实际无测试用例。

把 ERP 模块与 test starter 拷入并完成第 4 节配置后，可用：

```bash
cd /home/marcus/project/my-workbench/backend
mvn -pl yudao-module-erp -am -DskipTests install
mvn -pl yudao-module-erp test \
  -Dtest='ErpPurchaseOrderServiceImplTest,ErpPurchaseReturnServiceImplTest,ErpSaleOrderServiceImplTest,ErpSaleOutServiceImplTest,ErpSaleReturnServiceImplTest' \
  -Dsurefire.failIfNoSpecifiedTests=false
```

## 3. 必须 MySQL / Redis 的测试清单与所需库表

### 3.1 现有 ERP 测试

**没有。** 5 个类全部是 `BaseMockitoUnitTest`，不读 `application-unit-test.yaml`，不执行 `@Sql`，不创建 Spring 容器。

### 3.2 如果后续补 Spring 单元测试

- 继承 `BaseDbUnitTest`：只需 **H2 内存库**，不是 MySQL。配置见 `_ref/ruoyi-vue-pro/yudao-module-system/src/test/resources/application-unit-test.yaml:12-21`：
  - URL：`jdbc:h2:mem:testdb;MODE=MYSQL;DATABASE_TO_UPPER=false;NON_KEYWORDS=value;`
  - `spring.sql.init.schema-locations: classpath:/sql/create_tables.sql`
  - 类上 `@Sql("/sql/clean.sql")` 清库（`BaseDbUnitTest.java:26`）。
- 继承 `BaseDbAndRedisUnitTest`：Redis 使用 **jedis-mock 内嵌服务**，不是外部 Redis。见 `RedisTestConfiguration.java:20-33`，端口来自 `RedisProperties`，system 模块测试配置为 `127.0.0.1:16379`（`application-unit-test.yaml:23-28`）。
- ERP 模块当前 `_ref/ruoyi-vue-pro/yudao-module-erp/src/test` 下只有 `java/`，**没有** `resources/`，也没有 `application-unit-test.yaml`、`sql/create_tables.sql`、`sql/clean.sql`。如果直接把某个测试改成 `BaseDbUnitTest`，会在启动/执行阶段失败：
  - 找不到 `classpath:/sql/clean.sql`；
  - 没有 ERP 表的 H2 DDL，业务 Mapper 无法建表。
- 可参考 system 模块的 H2 建表文件：`_ref/ruoyi-vue-pro/yudao-module-system/src/test/resources/sql/create_tables.sql:1`（共 33 张 `system_*` 表），但它**不包含**任何 `erp_*` 表。
- ERP 测试若需要 H2 DDL，必须新增 `src/test/resources/sql/create_tables.sql`，至少包含所测路径用到的表（见 3.3），并新增 `sql/clean.sql` 做 `DELETE FROM`。

### 3.3 第三阶段冒烟/集成测试的 MySQL + Redis 与库表

真实启动 `yudao-server` 时的本地默认配置：

- MySQL：`jdbc:mysql://127.0.0.1:3306/ruoyi-vue-pro`，`root/123456`（`backend/yudao-server/src/main/resources/application-local.yaml:71-73`）。
- Redis：`127.0.0.1:6379`，database 0（同文件 `:95-98`）。
- 多租户默认开启（`backend/yudao-server/src/main/resources/application.yaml:329-330`），HTTP 请求通常需要 `tenant-id: 1`；ERP DO 均未继承 `TenantBaseDO`（`docs/upstream.md:29`）。
- 登录/菜单/字典依赖 `system_*` 表与种子数据；ERP 菜单与字典种子已在 `_ref/ruoyi-vue-pro/sql/mysql/ruoyi-vue-pro.sql` 中（`docs/upstream.md:31`），但 **`erp_%` 建表语句不在该文件中**（`docs/upstream.md:30`，本次复核 `grep -c "CREATE TABLE erp_"` 为 0）。
- 因此，MySQL 冒烟前必须先取得官方 ERP DDL 并导入；这是当前第一阻塞项，不能只靠仓库内 SQL 完成。本次复核在两个 checkout 的 `*.sql` 中均未匹配到 `erp_product`、`erp_account`、`erp_supplier` 等 `erp_*` 建表内容。

按冒烟路径需要的表（表名来自 DO 的 `@TableName`）：

- 通用 product：
  - `erp_product_unit`（`dal/dataobject/product/ErpProductUnitDO.java:15`）
  - `erp_product_category`（`ErpProductCategoryDO.java:14`）
  - `erp_product`（`ErpProductDO.java:16`）
- purchase（采购订单 CRUD）：
  - `erp_supplier`（`purchase/ErpSupplierDO.java:16`）
  - `erp_account`（`finance/ErpAccountDO.java:14`，order 的 accountId 可选，但建议准备）
  - `erp_product`、`erp_product_unit`
  - `erp_purchase_order`（`purchase/ErpPurchaseOrderDO.java:18`）
  - `erp_purchase_order_items`（`ErpPurchaseOrderItemDO.java:17`）
- sale（销售订单 CRUD）：
  - `erp_customer`（`sale/ErpCustomerDO.java:16`）
  - `erp_account`
  - `erp_product`、`erp_product_unit`
  - `erp_sale_order`（`ErpSaleOrderDO.java:18`）
  - `erp_sale_order_items`（`ErpSaleOrderItemDO.java:17`）
- stock（其它入库单 + 库存）：
  - `erp_warehouse`（`stock/ErpWarehouseDO.java:16`）
  - `erp_supplier`（注意：`createStockIn` 无条件校验 supplier，见 `service/stock/ErpStockInServiceImpl.java:68`）
  - `erp_product`
  - `erp_stock_in`（`ErpStockInDO.java:18`）
  - `erp_stock_in_item`（`ErpStockInItemDO.java:17`）
  - `erp_stock`（`ErpStockDO.java:17`）
  - `erp_stock_record`（`ErpStockRecordDO.java:18`）
- finance（付款单路径）：
  - `erp_finance_payment`（`finance/ErpFinancePaymentDO.java:18`）
  - `erp_finance_payment_item`（`ErpFinancePaymentItemDO.java:17`）
  - `erp_account`、`erp_supplier`
  - `erp_purchase_in`、`erp_purchase_in_items`（付款项必须引用已审核采购入库，见 `service/finance/ErpFinancePaymentServiceImpl.java:163-166` 与 `service/purchase/ErpPurchaseInServiceImpl.java:298-303`）
- 若走 HTTP，还需要 system 登录/权限/字典表（至少 `system_users`、`system_role`、`system_role_menu`、`system_menu`、`system_dict_type`、`system_dict_data`、`system_tenant` 等）及 `sql/mysql/ruoyi-vue-pro.sql` 中的种子数据。
- Redis 用于登录 token、权限缓存和 ERP 单号生成（`ErpNoRedisDAO.java:76-94`）；`create*` 类接口都会调用 `noRedisDAO.generate(...)`（例如 `ErpPurchaseOrderServiceImpl.java:72`、`ErpStockInServiceImpl.java:70`）。

## 4. ERP 测试是否会因缺少 system 模块 bean 而失败

### 4.1 现有 5 个测试：不会

- 它们没有 Spring 容器，`BaseMockitoUnitTest` 只启用 `MockitoExtension`（`BaseMockitoUnitTest.java:11-12`）。
- 被测 Service 用 `@InjectMocks` 实例化，`@Resource` 字段由 Mockito 按类型注入已声明的 mock；未声明的 `AdminUserApi` 等保持 null，但被测试的方法不访问它们。
- 因此不存在 “NoSuchBeanDefinitionException: AdminUserApi” 之类的问题。

### 4.2 但编译期依赖 system 模块

- `yudao-module-erp/pom.xml:21-25` 声明依赖 `yudao-module-system`。
- ERP 生产代码引用 system 的 `AdminUserApi`、`AdminUserRespDTO`、`DictTypeConstants`。例如：
  - `service/sale/ErpSaleOrderServiceImpl.java:19`、`:62`
  - `service/sale/ErpSaleOutServiceImpl.java:23`、`:70`
  - `service/sale/ErpSaleReturnServiceImpl.java:23`、`:70`
  - `service/finance/ErpFinancePaymentServiceImpl.java`、`ErpFinanceReceiptServiceImpl.java`
  - 多个 controller 及 `ErpSupplierRespVO` 等。
- backend 的 `AdminUserApi` 已包含 `validateUser(Long)`（`backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/api/user/AdminUserApi.java:105`），与主仓版本一致，拷入 ERP 后编译兼容。

### 4.3 如果改写成 Spring 测试：会失败，需要额外配置

`BaseDbUnitTest` / `BaseDbAndRedisUnitTest` 只导入 DB/MyBatis（及 Redis）自动配置，不扫描 `cn.iocoder.yudao.module` 下的业务 bean。若把 `ErpSaleOrderServiceImpl` 作为 bean 导入：

- `@Resource AdminUserApi` 没有对应 bean，会启动失败；需要：
  - `@MockitoBean AdminUserApi`（或导入 system 模块的 `AdminUserApiImpl` 及其依赖），以及
  - 对 `ErpProductService`、`ErpCustomerService`、`ErpAccountService`、`ErpNoRedisDAO` 等其它协作者按需 `@MockitoBean` 或 `@Import` 真实实现。
- `ErpSaleOutServiceImpl`、`ErpSaleReturnServiceImpl`、`ErpFinancePaymentServiceImpl`、`ErpFinanceReceiptServiceImpl` 也注入 `AdminUserApi`；`ErpPurchaseInServiceImpl` 注入 `AdminUserApi`（`service/purchase/ErpPurchaseInServiceImpl.java` 的 `AdminUserApi` import）。
- 还需要补齐 ERP 模块缺失的测试资源：
  - `src/test/resources/application-unit-test.yaml`（可复制 system 模块版本，H2 URL 与 schema-locations 见 `application-unit-test.yaml:12-21`）；
  - `src/test/resources/sql/create_tables.sql`，包含所有被测 `erp_*` 表的 H2 DDL；
  - `src/test/resources/sql/clean.sql`，按测试类清空对应的 `erp_*` 表；
  - 可选 `logback.xml`。
- 因为 `BaseDbUnitTest` 上的 `@Sql("/sql/clean.sql")` 是固定的（`BaseDbUnitTest.java:26`），缺文件会直接报错。

### 4.4 如果 ERP 作为业务模块接入 `yudao-server`：不会缺 system bean

- `backend/yudao-server/src/main/java/cn/iocoder/yudao/server/YudaoServerApplication.java:16` 的 `scanBasePackages` 包含 `${yudao.info.base-package}.module`，默认 `base-package: cn.iocoder.yudao`（`backend/yudao-server/src/main/resources/application.yaml:281`）。
- `AdminUserApiImpl` 标注 `@Service`（`_ref/ruoyi-vue-pro/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/api/user/AdminUserApiImpl.java:28-29`），所以运行时会扫描到；前提是 `yudao-server` 依赖 system（`backend/yudao-server/pom.xml:24-28` 已有）并且 ERP 依赖被打开（`backend/yudao-server/pom.xml:97-102`）。

### 4.5 把 ERP 测试接入 backend 的完整配置清单

1. 从 `_ref/ruoyi-vue-pro/yudao-module-erp` 整体复制为 `backend/yudao-module-erp`。
2. 从 `_ref/ruoyi-vue-pro/yudao-framework/yudao-spring-boot-starter-test` 复制为 `backend/yudao-framework/yudao-spring-boot-starter-test`，并在 `backend/yudao-framework/pom.xml:12-30` 的 `<modules>` 中加入该模块（主仓参考：`_ref/ruoyi-vue-pro/yudao-framework/pom.xml:26`）。
3. 在 `backend/yudao-dependencies/pom.xml` 的 `<dependencyManagement>` 中补充：
   - `yudao-spring-boot-starter-test`（版本 `${revision}`，`scope=test`），参考 `_ref/ruoyi-vue-pro/yudao-dependencies/pom.xml:420-426`；
   - `mockito-inline`（版本 `${mockito-inline.version}`），参考同文件 `:428-432`。
   backend 当前只有 `mockito-inline.version` 属性（`backend/yudao-dependencies/pom.xml:48`），**没有**这两条 dependencyManagement；否则 ERP pom 的 `yudao-spring-boot-starter-test` 会因缺版本而构建失败。`jedis-mock`、`podam` 的 management 已在 backend 中存在（`:417-427`）。
4. 取消 `backend/pom.xml:25` 的 ERP module 注释。
5. 如需启动服务或跑 HTTP 冒烟，取消 `backend/yudao-server/pom.xml:97-102` 的 ERP 依赖注释。
6. 现有 5 个 Mockito 测试无需新增 test resources；若新增 Spring DB 测试，按 4.3 补 `application-unit-test.yaml`、`create_tables.sql`、`clean.sql`。
7. 准备 MySQL（`ruoyi-vue-pro` 库）与 Redis；导入 system 种子 SQL、ERP 菜单/字典种子以及官方 ERP DDL。

## 5. 第三阶段冒烟测试建议（product / purchase / sale / stock / finance 各一条 CRUD 路径）

### 5.1 通用准备

- 启动服务后，API 前缀为 `/admin-api`（`WebProperties` 默认 `adminApi=/admin-api`，见 `_ref/ruoyi-vue-pro/yudao-framework/yudao-spring-boot-starter-web/src/main/java/cn/iocoder/yudao/framework/web/config/WebProperties.java:24`）。
- 登录：
  ```http
  POST /admin-api/system/auth/login
  Content-Type: application/json

  {"username":"admin","password":"admin123"}
  ```
  取 `data.accessToken`，后续带 `Authorization: Bearer <token>`。多租户开启时再加 `tenant-id: 1`。
- 使用 `super_admin` 可绕过 `@PreAuthorize`；否则需要给角色分配 ERP 菜单按钮权限（种子数据见 `docs/upstream.md:31`）。
- 先建公共基础数据：
  - `POST /admin-api/erp/product-unit/create`：`{"name":"个","status":0}`
  - `POST /admin-api/erp/product-category/create`：`{"parentId":0,"name":"默认分类","code":"SMOKE","sort":1,"status":0}`
  - `POST /admin-api/erp/supplier/create`：`{"name":"冒烟供应商","status":0,"sort":1}`
  - `POST /admin-api/erp/customer/create`：`{"name":"冒烟客户","status":0,"sort":1}`
  - `POST /admin-api/erp/account/create`：`{"name":"冒烟账户","no":"SMOKE-ACC","status":0,"sort":1}`
  - `POST /admin-api/erp/warehouse/create`：`{"name":"冒烟仓库","sort":1,"status":0}`
  - `POST /admin-api/erp/product/create`：`{"name":"冒烟产品","barCode":"SMOKE-001","categoryId":<分类ID>,"unitId":<单位ID>,"status":0,"purchasePrice":10.00,"salePrice":20.00}`
  - 状态值：`CommonStatusEnum.ENABLE=0`、`DISABLE=1`（`_ref/ruoyi-vue-pro/yudao-framework/yudao-common/src/main/java/cn/iocoder/yudao/framework/common/enums/CommonStatusEnum.java:19-20`）；审核状态 `PROCESS=10`、`APPROVE=20`（`_ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/enums/ErpAuditStatus.java:20-21`）。

### 5.2 product：产品 CRUD

接口：`product/ErpProductController.java:34`（`/erp/product`），create `:41-44`、update `:48-51`、delete `:56-60`、get `:65-69`。

1. `POST /admin-api/erp/product/create`，body 同上，返回 `data=<productId>`。
2. `GET /admin-api/erp/product/get?id=<productId>`，校验名称/条码。
3. `PUT /admin-api/erp/product/update`，body 带 `id`，把 `name` 改为“冒烟产品-改”，其余不变。
4. `GET` 再次校验更新成功。
5. `DELETE /admin-api/erp/product/delete?id=<productId>`。
6. `GET` 应查不到（或返回空）。

注意：产品删除会检查是否被采购/销售/库存/盘点等单据明细引用（`service/product/ErpProductServiceImpl.java:103-130`），所以清理时必须先删业务单据，再删产品。产品 create 当前有 TODO，未校验分类/单位存在性（`:80-87`），但 VO 仍要求 `categoryId/unitId` 非空（`controller/admin/product/vo/product/ProductSaveReqVO.java:25-31`）。

### 5.3 purchase：采购订单 CRUD

接口：`purchase/ErpPurchaseOrderController.java:46`（`/erp/purchase-order`），create `:62-65`、update `:69-72`、update-status `:77-84`、delete `:86-90`、get `:95-99`。

1. `POST /admin-api/erp/purchase-order/create`
   ```json
   {
     "supplierId": <supplierId>,
     "orderTime": "2026-11-15 10:00:00",
     "discountPercent": 0,
     "items": [
       {"productId": <productId>, "productUnitId": <unitId>, "productPrice": 10.00, "count": 2, "taxPercent": 0}
     ]
   }
   ```
   返回订单 id。create 会校验 supplier、可选账户、产品，并用 Redis 生成 `CGDD...` 单号（`service/purchase/ErpPurchaseOrderServiceImpl.java:62-86`）。
2. `GET /admin-api/erp/purchase-order/get?id=<orderId>`，记录 `items[].id` 供后续采购入库使用。
3. `PUT /admin-api/erp/purchase-order/update`，body 带 `id`，把数量改为 3，校验汇总金额/数量变化。
4. `PUT /admin-api/erp/purchase-order/update-status?id=<orderId>&status=20` 审核通过；再 `status=10` 可反审核（无采购入库时）。
5. `DELETE /admin-api/erp/purchase-order/delete?ids=<orderId>`。
   删除只允许未审核状态（`service/purchase/ErpPurchaseOrderServiceImpl.java:232-243`），所以 CRUD 顺序应为 create → get → update → delete；审核/反审核作为额外冒烟分支。

### 5.4 sale：销售订单 CRUD

接口：`sale/ErpSaleOrderController.java:46`（`/erp/sale-order`），create `:62-65`、update `:69-72`、update-status `:77-84`、delete `:86-90`、get `:95-99`。

1. `POST /admin-api/erp/sale-order/create`
   ```json
   {
     "customerId": <customerId>,
     "orderTime": "2026-11-15 10:10:00",
     "discountPercent": 0,
     "items": [
       {"productId": <productId>, "productUnitId": <unitId>, "productPrice": 20.00, "count": 1, "taxPercent": 0}
     ]
   }
   ```
   `saleUserId` 可不传；若传，会调用 `AdminUserApi.validateUser`（`service/sale/ErpSaleOrderServiceImpl.java:66-94`）。
2. `GET /admin-api/erp/sale-order/get?id=<orderId>`，记录 `items[].id`。
3. `PUT /admin-api/erp/sale-order/update`，body 带 `id` 并修改数量/价格。
4. `PUT /admin-api/erp/sale-order/update-status?id=<orderId>&status=20` 审核；再 `status=10` 反审核。
5. `DELETE /admin-api/erp/sale-order/delete?ids=<orderId>`（仅未审核可删，`service/sale/ErpSaleOrderServiceImpl.java:242-254`）。

### 5.5 stock：其它入库单 CRUD + 库存校验

接口：`stock/ErpStockInController.java:47`（`/erp/stock-in`），create `:63-66`、update `:70-73`、update-status `:78-84`、delete `:87-91`、get `:96-100`；库存查询 `stock/ErpStockController.java:55-68`。

1. 前置：warehouse、supplier、product。注意 `createStockIn` 无条件调用 `supplierService.validateSupplier`（`service/stock/ErpStockInServiceImpl.java:64-73`），所以即使 VO 中 `supplierId` 可空，实际也必须传有效供应商。
2. `POST /admin-api/erp/stock-in/create`
   ```json
   {
     "supplierId": <supplierId>,
     "inTime": "2026-11-15 10:20:00",
     "items": [
       {"warehouseId": <warehouseId>, "productId": <productId>, "productPrice": 10.00, "count": 5}
     ]
   }
   ```
   返回入库单 id；Redis 生成 `QTRK...` 单号。
3. `GET /admin-api/erp/stock-in/get?id=<inId>`。
4. `PUT /admin-api/erp/stock-in/update`，body 带 `id`，把数量改为 6。
5. `PUT /admin-api/erp/stock-in/update-status?id=<inId>&status=20` 审核通过。此步会调用 `createStockRecord` 增加库存并写入库存流水（`service/stock/ErpStockInServiceImpl.java:127-136`）。
6. `GET /admin-api/erp/stock/get?productId=<productId>&warehouseId=<warehouseId>`，期望 `count=6`；`GET /admin-api/erp/stock/get-count?productId=<productId>` 也可校验总量。
7. 清理：先 `PUT /erp/stock-in/update-status?id=<inId>&status=10` 反审核（库存减回），再 `DELETE /erp/stock-in/delete?ids=<inId>`（已审核不可删，`service/stock/ErpStockInServiceImpl.java:174-193`）。

补充：库存不允许为负，`NEGATIVE_STOCK_COUNT_ENABLE=false`（`service/stock/ErpStockServiceImpl.java:32`，校验在 `:72-75`）。因此 sale-out 冒烟必须先通过 stock-in 或 purchase-in 入库。

### 5.6 finance：先做结算账户 CRUD，再可选付款单链路

最稳的最小路径是结算账户 CRUD（同属 finance，且不依赖 Redis）：

接口：`finance/ErpAccountController.java:35`（`/erp/account`），create `:42-45`、update `:49-52`、delete `:69-73`、get `:78-82`。

1. `POST /admin-api/erp/account/create`：`{"name":"冒烟账户","no":"SMOKE-ACC","status":0,"sort":1}`。
2. `GET /admin-api/erp/account/get?id=<accountId>`。
3. `PUT /admin-api/erp/account/update`：带 `id`，改名。
4. `DELETE /admin-api/erp/account/delete?id=<accountId>`。

可选付款单链路（更能覆盖 finance 业务，但依赖采购入库）：

接口：`finance/ErpFinancePaymentController.java:45`（`/erp/finance-payment`），create `:59-64`、update `:66-71`、update-status `:74-81`、delete `:83-90`、get `:92-99`。

1. 先跑 purchase 链路：采购订单审核通过（status=20）。
2. `POST /admin-api/erp/purchase-in/create`（`purchase/ErpPurchaseInController.java:47`、create `:63-68`）：
   ```json
   {
     "orderId": <purchaseOrderId>,
     "accountId": <accountId>,
     "inTime": "2026-11-15 10:30:00",
     "items": [
       {
         "orderItemId": <purchaseOrderItemId>,
         "warehouseId": <warehouseId>,
         "productId": <productId>,
         "productUnitId": <unitId>,
         "productPrice": 10.00,
         "count": 2,
         "taxPercent": 0
       }
     ]
   }
   ```
   然后 `PUT /admin-api/erp/purchase-in/update-status?id=<inId>&status=20` 审核通过。付款项只能引用已审核采购入库（`service/purchase/ErpPurchaseInServiceImpl.java:298-303`）。
3. `POST /admin-api/erp/finance-payment/create`：
   ```json
   {
     "paymentTime": "2026-11-15 11:00:00",
     "supplierId": <supplierId>,
     "accountId": <accountId>,
     "discountPrice": 0,
     "items": [
       {"bizType": 11, "bizId": <purchaseInId>, "paidPrice": 0, "paymentPrice": 20.00}
     ]
   }
   ```
   `bizType=11` 表示采购入库（`enums/common/ErpBizTypeEnum.java:18-24`）；供应商必须与采购入库一致（`service/finance/ErpFinancePaymentServiceImpl.java:159-175`）；付款总额不能超过采购入库总金额，否则抛 `PURCHASE_IN_FAIL_PAYMENT_PRICE_EXCEED`（`service/purchase/ErpPurchaseInServiceImpl.java:209-218`）。
4. `GET /admin-api/erp/finance-payment/get?id=<paymentId>`。
5. `PUT /admin-api/erp/finance-payment/update`，带 `id` 修改 `discountPrice`/`paymentPrice`。
6. `PUT /admin-api/erp/finance-payment/update-status?id=<paymentId>&status=20` 审核（只改状态，不产生库存流水，`service/finance/ErpFinancePaymentServiceImpl.java:140-157`）。
7. 清理：未审核时 `DELETE /admin-api/erp/finance-payment/delete?ids=<paymentId>`；已审核需先反审核为 10。

### 5.7 冒烟顺序建议（一次跑通）

1. 基础数据：unit、category、supplier、customer、account、warehouse、product。
2. product CRUD（独立验证）。
3. purchase order：create → get → update → approve →（可选 purchase-in create → approve）。
4. sale order：create → get → update → approve →（可选 sale-out create → approve；需先有库存）。
5. stock-in：create → get → update → approve → 查 stock → 反审核 → delete。
6. finance：account CRUD（必跑）；如有 purchase-in，再跑 payment create → get → update → approve → 反审核 → delete。
7. 清理顺序与创建顺序相反：先删付款/出入库/订单，最后删 product/supplier/customer/account/warehouse/unit/category。否则会触发 ERP 的产品/供应商引用校验错误。

## 6. 阻塞项与建议优先级

1. **P0：ERP DDL 缺失。** 两个 checkout 都没有 `CREATE TABLE erp_*`；没有 DDL 就无法做 MySQL 冒烟，也无法在 H2 中补 ERP 的 `create_tables.sql`。
2. **P0：backend 缺 ERP 模块、test starter 模块及其 dependencyManagement。** 按 4.5 清单补齐后，现有 19 个 Mockito 用例即可运行。
3. **P1：ERP 测试资源缺失。** 仅影响未来新增 Spring/H2 测试；现有 Mockito 测试不受影响。
4. **P1：测试覆盖不足。** 现有测试只覆盖 5 个金额/数量回写方法；建议第三阶段至少补 create/update/approve 的 service 级测试，以及 5.2-5.6 的 HTTP 冒烟脚本。
