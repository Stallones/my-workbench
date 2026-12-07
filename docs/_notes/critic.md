# 第一阶段文档完整性批评（critic）

- 审查对象：`docs/erp-schema-map.md`、`docs/plan.md`，并用 `docs/decision-log.md`、`docs/upstream.md`、`_ref/ruoyi-vue-pro/**`、`backend/sql/postgresql/ruoyi-vue-pro.sql`、`frontend/apps/web-antd/**` 交叉核对。
- 审查时间：2026-11-15。
- 口径：以源码 `@TableName` / `@KeySequence` / 字段声明 / `@PreAuthorize` 和 PG 种子为准，不把建议值当事实。
- 结论：**缺口 9 个：blocker 3、major 2、minor 4。**

## 0. 已核对通过的部分

以下项目逐项复核后与源码/种子完全一致，未发现编造：

| 项目 | 复核结果 |
|---|---|
| ERP DO / 表 / 序列 | 33 个 DO、33 个不同 `@TableName`、33 个 `@KeySequence`；`docs/erp-schema-map.md` §1 的 33 张表与源码集合完全一致 |
| 字段 | 33 表共 376 个业务字段，逐表列名/Java 字段与 DO 完全一致；加 33×5 个 BaseDO 列 = 541 列 |
| 权限 | 源码 112 个唯一 `@PreAuthorize` 串、§A 112 个、PG `system_menu` 112 个，三方逐字一致；§A 的 permission→menu id 映射 112/112 全对 |
| 菜单 | ERP 菜单 139 条（597-736，排除 735）＝ type1 6 + type2 22 + type3 111；22 个页面 component 全部命中 22 个 `views/erp/**/index.vue` |
| 字典 | 3 个字典类型、24 条字典数据与 PG 种子逐值一致（§B；含共享 `common_status` 2 条） |
| 前端文件 | 63 个 `.vue`、23 个 api `.ts` 均能在 schema map 中找到页面/接口映射（但缺少总清单，见 minor-3） |
| plan 结构 | 阶段二/三/四/五、每阶段动作/文件/验收/回滚、§6 六组验收判据、§5 23 条风险、§7 六个原始问题与 P-01～P-17 均有覆盖 |
| 官方 DDL | 文档明确声明“不是官方 ERP DDL”，未发现冒充官方 DDL 的 `CREATE TABLE erp_*` 痕迹 |
| 编造项 | 未发现编造的列、权限串或字典项；字段/权限/字典均可回溯到源码或种子 |

---

## 1. Blocker（3）

### B1. “33 DO / 32 张表”与文档/源码的 33 张表口径未对齐

- **位置**：`docs/erp-schema-map.md:60`、`:98`（33 张表）；`docs/plan.md:102`、`:229`、`:481`、`:508`、`:784`（33 张表/33 序列）；用户任务口径为“33 个 DO / 32 张表（statistics 无表）”。
- **证据**：
  - 源码 33 个 DO 均有 `@TableName`，且 33 个表名互不重复；33 个 DO 均有 `@KeySequence`。
  - `docs/_notes/pg-conventions.md:54` 也写“夹具仅覆盖 1 张表，其余 32 张仍按反推处理”，即总数为 **33**，不是 32。
  - 文档没有一段解释“为什么用户口径是 32、文档口径是 33”。
- **影响**：阶段三 DDL、§6.2 验收计数（33 表/33 序列）与用户 brief 的 32 表直接冲突；若按 32 建表，会漏一张表或让验收永远失败。
- **返工要求**：在 `docs/erp-schema-map.md §1` 与 `docs/plan.md §2.4/§3.2.1` 增加“口径说明”：确认 32 是笔误、还是排除某张表（例如排除唯一有夹具的 `erp_purchase_in`，或排除 `erp_stock_record`）；确认前不要把 33 写成无争议事实。若用户坚持 32，必须列出被排除表名及理由。

### B2. 两个 `Boolean` 列被映射成 PG `int2`，与 §0.2、D-004、索引建议和 MyBatis-Plus 行为冲突

- **位置**：
  - `docs/erp-schema-map.md:33`：`Boolean -> bool`。
  - `docs/erp-schema-map.md:1322`：`erp_warehouse.default_status`，Java `Boolean`，PG `int2 NOT NULL`。
  - `docs/erp-schema-map.md:1330`：索引建议使用 `default_status=true`。
  - `docs/erp-schema-map.md:1964`：`erp_account.default_status`，Java `Boolean`，PG `int2`。
  - `docs/erp-schema-map.md:1972`：索引建议使用 `WHERE default_status = true`。
- **证据**：`ErpWarehouseDO.java:68`、`ErpAccountDO.java:54` 均为 `private Boolean defaultStatus;`；`docs/decision-log.md:48` 的数据类型约定含 `bool/int2`；`docs/plan.md:245` 也写 `Boolean→bool`。PG 没有 `smallint = boolean` 运算符，MyBatis-Plus 的 Boolean 类型处理器会向 `int2` 列写 boolean，查询/写入都会失败。
- **影响**：仓库/账户的默认状态读写与 `selectByDefaultStatus` 直接不可用；按当前 schema map 生成的 V1 会留下两列错误类型。
- **返工要求**：把两行改为 `bool`（默认 `false`，不是 `0`），索引建议保持 `= true`；若坚持 `int2`，必须同时改 DO/TypeHandler/索引条件和 §0.2 约定，并说明理由。当前没有这种证据，建议改 `bool`。

### B3. plan 把“只覆盖 erp_purchase_in”的夹具规则外推成全局 `account_id NOT NULL`，会破坏可空单据

- **位置**：`docs/plan.md:249`（`account_id` 按上游夹具 `NOT NULL`）、`:394`、`:422`（风险 17“按夹具优先”）。
- **证据**：
  - 夹具 `_ref/ruoyi-vue-pro/sql/tools/test_convertor.py:164-192` 只有一个 `CREATE TABLE erp_purchase_in`，没有采购订单/销售订单等表；`docs/plan.md:728`（P-11）自己承认“夹具只覆盖 `erp_purchase_in`”。
  - `docs/erp-schema-map.md` 对 `account_id` 的可空性：采购订单 `NULL`（:402）、采购入库 `NULL`（:530）、采购退货 `NULL`（:661）、销售订单未知（:896）、销售出库未知（:1028）、销售退货未知（:1164）。
  - 源码允许采购订单/销售订单不传 `accountId`：`ErpPurchaseOrderServiceImpl.java:68-70`、`ErpSaleOrderServiceImpl.java:72-74` 都是“非空才校验”；而 `ErpPurchaseInServiceImpl.java:81`、`ErpPurchaseReturnServiceImpl.java:76`、`ErpSaleOutServiceImpl.java:80`、`ErpSaleReturnServiceImpl.java:80` 是无条件校验。
  - §6.4 冒烟脚本创建的采购订单（`docs/plan.md:584`）和销售订单（`:592`）都没有 `accountId`；若 DDL 按 `NOT NULL` 建，这两条会直接失败。
- **影响**：按 plan 当前口径建表，采购订单/销售订单的合法无账户单据无法插入，冒烟验收必挂；同时与 schema map 自身的 `NULL`/未知结论矛盾。
- **返工要求**：删除全局 `account_id NOT NULL` 表述，改为**逐表矩阵**：purchase_order / sale_order 可为 NULL；purchase_in / purchase_return / sale_out / sale_return 因 Service 无条件校验，建议 NOT NULL 或在服务层补 `@NotNull` 后统一；finance_payment / finance_receipt 已有 `@NotNull`，NOT NULL。矩阵需写进 `docs/plan.md §3.2.2` 并回填 `docs/erp-schema-map.md` 对应行。

---

## 2. Major（2）

### M1. P-11 尚未决（255/255/1024 vs 64/64/500），但 plan §3.2.2 已把夹具长度写成 DDL 口径，schema map 仍给另一套值

- **位置**：
  - `docs/plan.md:249`：建议 `no`/`order_no=varchar(255)`、`remark=varchar(1024)`；依据夹具。
  - `docs/plan.md:728`（P-11）：按夹具 **255/255/1024**，备选 **64/64/500**，仍标“阶段三”待定。
  - `docs/erp-schema-map.md:527`（purchase_in `no=varchar(64)`）、`:533`（`order_no=varchar(64)`）、`:543`（`remark=varchar(500)`）。
  - 夹具 `test_convertor.py:168-188` 确实是 255/255/1024。
- **影响**：这是典型的“把待定项当成已定 DDL”。按 schema map 生成会得到 64/500，按 plan §3.2.2 会得到 255/1024；P-11 还没拍板，阶段三无法确定唯一答案。plan 的全局写法还可能被误用到 32 张无夹具表。
- **返工要求**：在 P-11 拍板前，把 `docs/plan.md:249` 改为“仅对 `erp_purchase_in` 暂按夹具 255/255/1024，其余表仍 TODO”；或先拍板并同步修改 `docs/erp-schema-map.md:527/533/543` 及 `docs/decision-log.md:84`。不能一边写“P-11 待定”，一边在 DDL 口径里写死。

### M2. D-001～D-006 标记“已确认”，但仓库内没有用户答复原文/引用，无法证明不是把假设当确认

- **位置**：`docs/decision-log.md:3`、`:11`、`:19`、`:34`、`:50`、`:60`、`:68`（六条均“已确认”）；`docs/plan.md:6`（称为“用户在阶段一问答中的答复”）、`:701`（“已确认…不再重复询问”）。
- **证据**：`docs/_notes/` 下没有问答记录文件；decision-log 只写结论与理由，没有记录用户问题的原话、答复时间或来源。仓库内也没有其他文件能证明这六条是用户拍板而非文档作者自拟。
- **影响**：这六条决定 PostgreSQL、Flyway、多用户、六域全接入、workbench 空白骨架等全部后续方案。若实际未获用户确认，plan 的最高优先级约束、§7.1“不再重复询问”和阶段二/三任务全部建立在假设上，属于典型的“TODO/建议当已确认”。
- **返工要求**：逐条补“用户答复引用/日期/来源”；若找不到答复记录，把 D-001～D-006 改回“建议/待确认”，并入 §7.2 让用户重新拍板；在补证前不要把 §7.1 写成“已确认”。

---

## 3. Minor（4）

### m1. §1 每表权限数合计 111，但同页写 112，差额是 `erp:statistics:query`

- **位置**：`docs/erp-schema-map.md:98`（写 112 个权限串）；§1 每表“权限数”列合计 111（6×12 + 0×12 + 5×7 + 2×2 = 111）；`erp:statistics:query` 只在 §2.6/§A（`:2490`）出现。
- **影响**：不是权限缺失（§A 与源码确实 112/112），但读者按表求和会对不上，验收时容易误判。
- **返工要求**：在 §1 合计后加一句“上表合计 111 个按钮权限；另有 `erp:statistics:query`（ERP 首页页面权限，见 §2.6/§A），合计 112”，或在 §1 增加统计行。

### m2. plan §4.1 标题写“数据权限关闭方式”，与 D-003“保留数据权限机制”相反

- **位置**：`docs/plan.md:300` 标题；`:305` 正文明确“数据权限：保留机制，只对 system 内置表生效”。
- **影响**：标题容易被阶段二执行者理解成“关闭数据权限”，与 D-003 和 plan 自身正文冲突，可能导致误改 `system_role.data_scope`。
- **返工要求**：标题改为“多租户关闭与数据权限保留方式”或类似表述。

### m3. 没有 63 个 `.vue` / 23 个 `.ts` 的总清单；4 个财务选择组件只用裸文件名引用

- **位置**：schema map 全文没有“63/23”计数或附录；`docs/erp-schema-map.md:2070`、`:2127`、`:2194`、`:2251` 只写 `purchase-in-select.vue`、`sale-return-select.vue`、`sale-out-select.vue`。
- **证据**：实际 63 个 `.vue`、23 个 `.ts` 均至少被引用一次；22 个页面菜单对应 22 个 `index.vue`；但 `sale-return-select.vue` 同时存在于 `finance/payment/modules/` 和 `finance/receipt/modules/`，裸文件名有歧义。
- **影响**：覆盖本身是完整的，但缺少可审计的清单，无法快速证明“63/23 全部映射”；4 个组件无法从文档直接定位到唯一文件。
- **返工要求**：在 schema map 加一个附录表：63 个 `.vue`（路径→页面/子组件/菜单）、23 个 `.ts`（路径→接口/页面）；把 4 个财务选择组件写成完整路径（`$WEB/views/erp/finance/payment/modules/purchase-in-select.vue`、`.../payment/modules/sale-return-select.vue`、`.../receipt/modules/sale-out-select.vue`、`.../receipt/modules/sale-return-select.vue`）。

### m4. §7.2 说“阶段二前只有 P-01/P-05/P-10/P-13 需要结论”，但表中 P-06/P-08/P-14/P-17 也标“阻塞阶段二”

- **位置**：`docs/plan.md:714` 的说明；`:718-736` 的 P-06/P-08/P-14/P-17 行（`阻塞阶段` 均为阶段二）。
- **影响**：执行者无法判断这些项是“可按建议默认”还是“必须先拍板”，阶段二开工门槛自相矛盾。
- **返工要求**：统一口径：要么把 P-06/P-08/P-14/P-17 的“阻塞阶段”改为“阶段二（可按建议默认）”，要么把它们加入“必须先有结论”的列表。

---

## 4. 需要补跑/返工的具体文件

| 文件 | 返工内容 | 对应缺口 |
|---|---|---|
| `docs/erp-schema-map.md` | §1 增加 32/33 口径说明；`:1322`、`:1964` 的 `int2` 改 `bool`；`:527/533/543` 与 P-11 统一长度；`:98` 补 111+1 权限说明；增加 63/23 附录与 4 个财务选择组件完整路径 | B1、B2、M1、m1、m3 |
| `docs/plan.md` | §3.2.2 删除全局 `account_id NOT NULL`，改逐表矩阵；P-11 未决前不写死 255/1024；§4.1 标题改为“保留数据权限”；§7.2 与 P-06/P-08/P-14/P-17 的阻塞口径统一 | B1、B3、M1、m2、m4 |
| `docs/decision-log.md` | 给 D-001～D-006 补用户答复引用/日期；若无法补证则改回“待确认”；同步 P-11 的长度决定 | M2、M1 |
| `docs/_notes/pg-conventions.md` | 复核 `:54` 的“其余 32 张”表述，明确总数 33，避免与 B1 的口径混淆 | B1 |
| 源码核对（只读） | 复核 `ErpPurchaseOrderServiceImpl.java:68-70`、`ErpSaleOrderServiceImpl.java:72-74` 的 accountId 可空逻辑；复核 `ErpPurchaseInServiceImpl.java:81`、`ErpPurchaseReturnServiceImpl.java:76`、`ErpSaleOutServiceImpl.java:80`、`ErpSaleReturnServiceImpl.java:80` 的无条件校验 | B3 |
| 验收脚本 | 若采纳 `account_id NOT NULL` 前，先用 `docs/plan.md:584`、`:592` 的无 accountId 采购/销售订单验证 DDL 是否接受 NULL | B3 |

## 5. 复核命令（可复现）

```bash
# 33 DO / 33 表 / 33 序列
find _ref/ruoyi-vue-pro/yudao-module-erp -path '*dal/dataobject*' -name '*DO.java' | wc -l
grep -rho '@TableName\(value = "\|@TableName("' _ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/dal/dataobject | wc -l
grep -rho '@KeySequence("[^"]*")' _ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/dal/dataobject | sort -u | wc -l

# 112 权限（源码 / §A / PG 种子）
grep -rho "@ss.hasPermission('[^']*')" _ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/controller/admin | sort -u | wc -l

# 63 .vue / 23 .ts
find frontend/apps/web-antd/src/views/erp -name '*.vue' | wc -l
find frontend/apps/web-antd/src/api/erp -name '*.ts' | wc -l

# 两个 Boolean 字段
grep -rn 'private Boolean' _ref/ruoyi-vue-pro/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/dal/dataobject
```

---

## 6. 处理结果（2026-11-16 复核）

| 编号 | 结论 | 实际改动 |
|---|---|---|
| B1 | 已处理 | `docs/erp-schema-map.md §1`、`docs/plan.md §2.4` 增加「33 而非 32」口径说明：statistics 域 0 表，6 域相加 3+7+7+11+5+0=33；建表与验收统一按 33 |
| B2 | 已处理（批评成立） | 两行改为 `bool`（`erp_warehouse.default_status`、`erp_account.default_status`），并注明「不要写 `0`/`int2`」；`/tmp/pg_transform.py` 加 Boolean→bool 守卫，`docs/_pg/*` 同步 |
| B3 | 已处理（批评成立） | 删除全局 `account_id NOT NULL`；`docs/plan.md §3.2.2` 增 8 表矩阵（订单 `NULL`，入库/出库/退货/财务 `NOT NULL`）；`docs/erp-schema-map.md` 8 行已回填，§0.5 增约定行，§C 4 条 TODO 标为已定 |
| M1 | 已处理 | P-11 统一口径：仅 `erp_purchase_in` 有夹具证据（255/255/1024），其余 32 表无证据标 TODO；schema map 该表三列已加「P-11 待定」标注，其余表不再引用夹具值 |
| M2 | 已处理 | `docs/decision-log.md` 增加来源声明与「附录：阶段一问答原文（2026-11-15）」，D-001～D-006 逐条标注出自第几轮问答 |
| m1 | 已处理 | §1 合计后增加「111 按钮权限 + `erp:statistics:query` = 112」口径说明 |
| m2 | 已处理 | `docs/plan.md §4.1` 标题改为「多租户关闭与数据权限保留方式」 |
| m3 | 已处理 | schema map 新增 §E 前端文件清单（22 页面 / 41 子组件 / 23 api 接口 + 复核命令）；4 个财务选择组件改为完整路径 |
| m4 | 已处理 | §7.2 说明明确：必须拍板 P-01/P-05/P-10/P-13；P-06/P-08/P-14/P-17 可按建议默认 |

复核方式：三条文档重跑表格列数校验（0 异常）；`git -C backend/frontend/_ref/ruoyi-vue-pro status --porcelain` 均为空，确认未动源码。

