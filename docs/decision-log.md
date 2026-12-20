# 决策日志（Decision Log）

第一阶段（2026-11-15）确认的决策。后续变更必须追加新条目，不覆盖旧条目。

**来源**：D-001～D-006 全部来自 2026-11-15 阶段一的两轮问答（AskUserQuestion），不是文档作者自拟。原文摘录见文末「附录：阶段一问答原文（2026-11-15）」；每条决策下方标注了它出自哪一轮的哪个问题。

## D-001 前端 app：apps/web-antd

- **来源**：第 1 轮 Q1。
- **决策**：固定使用 `apps/web-antd`（Ant Design Vue），不混用 `apps/web-ele`。
- **备选**：`apps/web-ele`（Element Plus）。
- **理由**：Vben5 默认 app，system/infra/erp 页面与官方文档示例最完整；团队排查成本最低。
- **影响**：所有页面 import 使用 ant-design-vue 的 `message`；`pnpm dev:antd` / `pnpm build:antd` / `pnpm check:type`。
- **状态**：已确认。

## D-002 ERP v1 范围：六个子域全接入

- **来源**：第 1 轮 Q2。
- **决策**：product / purchase / sale / stock / finance / home+statistics 全部接入。
- **备选**：仅进销存、最小闭环、仅 product。
- **理由**：33 张表的 DDL 反正要一次性反推；先全量建表，冒烟按五域各一条，避免二次改表。
- **影响**：阶段三 DDL 覆盖全部 33 个 DO；菜单沿用公开 SQL 的 ERP 菜单树；冒烟测试至少 5 条。
- **状态**：已确认。

## D-003 用户模型：多用户，关闭租户，保留数据权限机制

- **来源**：第 1 轮 Q3 + 第 2 轮 Q1。
- **决策**：
  - 多用户（保留登录、角色、菜单、按钮权限）。
  - `yudao.tenant.enable = false`，关闭多租户。
  - 保留 yudao 数据权限机制，但**仅对 system 内置表生效**（当前 `DataPermissionConfiguration` 只配置了 `AdminUserDO`、`DeptDO`）。
  - ERP 侧所有登录用户可见全量数据，不给 ERP 表加 `dept_id`。
- **备选**：ERP 单据加 `dept_id` 做部门隔离；按 creator 隔离；完全关闭数据权限。
- **理由**：ERP 33 个 DO 全部 `extends BaseDO`，没有 `dept_id`；加部门维度会同时改 DDL/DO/Service/前端/种子，收益与当前个人工作台目标不匹配。以后确有隔离需求再加。
- **影响**：
  - ERP 表不含 `tenant_id`、不含 `dept_id`。
  - 统计 Mapper XML 里的 `TenantContextHolder.getTenantId() != null` 条件在租户关闭后恒为 false，不会拼 `tenant_id`，与 ERP 表结构一致。
  - 验收时“无权限用户调不通 ERP 接口”仍然成立（角色/菜单/按钮权限不受影响）。
- **状态**：已确认。

## D-004 数据库：PostgreSQL 16.15（已有 Docker），Redis 7 独立 compose 服务

- **来源**：第 1 轮 Q4 + 第 2 轮 Q4。
- **决策**：
  - 数据库用 PostgreSQL，不用 MySQL。
  - 复用现有容器 `postgresql`（镜像 `pgvector/pgvector:pg16`，`127.0.0.1:5433 -> 5432`，用户 `postgres`，口令在容器环境变量中），新建数据库 `my-workbench`（名字可改，连接信息只进 `application-local.yaml` / `.env`）。
  - 初始化使用仓库自带的 `backend/sql/postgresql/ruoyi-vue-pro.sql` 与 `quartz.sql`，不用 MySQL 脚本。
  - Redis 7 作为独立服务加入同一 Docker Compose，不塞进 PG 容器。
- **备选**：MySQL 8（原 brief 默认）；Redis 装进 PG 容器；使用宿主 Redis。
- **理由**：现有环境就是 PG16；yudao 官方提供完整 PG 脚本；ERP 的 `@KeySequence` 与 PG 序列天然匹配；PG 下 `deleted int2 NOT NULL DEFAULT 0` 与统计 SQL 的 `deleted = 0` 兼容。
- **影响**：
  - 需在 `yudao-server/pom.xml` 显式加入 `org.postgresql:postgresql`（starter 里是 optional，不会传递）。
  - `mybatis-plus.global-config.db-config.id-type=NONE` 在 PG 下自动变 `INPUT`，配合 `@KeySequence("<table>_seq")`；33 张 ERP 表都要建对应序列。
  - 数据类型统一用 PG 写法：`int8`、`int2`、`numeric(p,s)`、`timestamp`、`bool/int2`、`jsonb`。
  - Quartz 使用 `sql/postgresql/quartz.sql`。
- **状态**：已确认。

## D-005 迁移工具：引入 Flyway

- **来源**：第 2 轮 Q2。
- **决策**：接受 Flyway。
- **策略（待阶段三细化）**：
  - baseline 现有 system/infra 库（`baseline-on-migrate` + `baseline-version`），Flyway 只管理 `erp_*` 与后续 `workbench_*` 新表及种子。
  - 不改 yudao 初始化 SQL；ERP DDL/种子全部走版本化迁移脚本。
  - 若 Flyway 与现有启动方式（dynamic-datasource、Quartz）冲突，先停下来给方案，不硬上。
- **备选**：手工执行 `sql/` 目录；先只产出 SQL。
- **状态**：已确认，实施细节待阶段三评审。

## D-006 工作台 v1：仅空白骨架

- **来源**：第 2 轮 Q3。
- **决策**：v1 只做最小骨架，不自创功能。
  - 前端：`apps/web-antd/src/views/workbench` + `src/api/workbench`，验证 Page/路由/权限/请求链路。
  - 后端：在拿到具体功能前**不新建** `yudao-module-workbench`；若骨架需要接口，先用前端 mock 或复用 system 接口。
- **备选**：待办聚合、快捷入口、指标卡等。
- **状态**：已确认；具体功能等后续需求。

## D-007 阶段二开工确认（2026-11-16）

- **来源**：2026-11-16 用户答复「这四项按建议，其余按建议，开始阶段二」。
- **决策**：
  - P-01 库名：新建 `my-workbench`，schema `public`。
  - P-05 演示数据：删除 `system_users` 中 `id ≥ 100` 的演示用户（含重名 `test` id=111）及其 `system_user_role`，只保留 `admin`；其余 system/infra 演示数据保留。
  - P-10 金额单位：财务域统一「元」；D-007 只锁定单位口径，具体对齐在阶段三/四改 DDL 注释、VO 与前端 label 时执行（不改 DO 字段名）。
  - P-13 ERP 授权：给 role 1 补 ERP 菜单 139 条显式授权（`system_role_menu` id 从 13000 起），并新建 `erp` 角色供普通用户使用。
  - **其余待定项（P-02/P-03/P-04/P-06/P-07/P-08/P-09/P-11/P-12/P-14/P-15/P-16/P-17）均按 `docs/plan.md §7.2` 的建议执行**，执行中若发现建议不可行，先停下来说明并更新本条。
- **影响**：阶段二按 `docs/plan.md §3.1` 执行（3.1.1 复制 ERP 模块 → 3.1.2 处理 test starter → 3.1.3 PG 连通与 DUAL 修正 → 3.1.4 关闭租户 + 清理用户 → 3.1.5 构建启动）。P-05 的实际删除放在 3.1.4 的 `backend/sql/local/seed-fix-phase2.sql`，先执行再关租户。
- **状态**：已确认。

## D-008 阶段三开工与实现口径（2026-11-16）

- **来源**：用户 2026-11-16 指示「继续阶段三」；本阶段无新增待拍板项，均沿用 D-005 / D-007 与 `docs/plan.md §7.2` 建议。
- **决策 / 执行口径**：
  - `V1__erp_schema.sql` 由 `docs/erp-schema-map.md` 的字段表与索引建议**脚本生成 + 人工复核**，未复制官方 ERP SQL；33 表 / 33 序列 / 376 业务字段 / 无 tenant_id / 无外键。
  - 金额与数量统一 `numeric(24,6)`（P-02 占位精度，逐列复核后移）。
  - P-11：仅 `erp_purchase_in` 使用夹具证据 `no/order_no varchar(255)`、`remark varchar(1024)`；其余 32 张表使用 schema map 建议长度并保留 TODO。
  - P-07：仅 12 张单据的 `no` 与 `erp_stock(product_id, warehouse_id)` 建 `UNIQUE ... WHERE deleted = 0` 部分唯一索引；其余唯一性留给 Service 校验。
  - `V2__seed_erp_grants_and_menu_cleanup.sql`：role 1 与新建 `erp` 角色（id 300）各授 139 条 ERP 菜单；停用 20 个非核心根菜单；删除 `id >= 100` 演示用户；不改 `data_scope`。
  - Flyway 11.7.2（Boot BOM），`baseline-version=0` 实测可用；V3 工作台骨架按 §3.3 放到阶段四。
- **影响**：`docs/phase3-report.md`（含多用户 role 300 验收、旧 Redis 权限缓存清理、V2 一次性迁移边界与独立评审结论）；`docs/local-changes.md`（Flyway 依赖与配置、V1/V2 两个新迁移文件、base 配置默认关闭 Flyway）。
- **阶段四衔接**：V3 改为 ERP 列注释迁移（`COMMENT ON COLUMN`），工作台骨架顺延为 V4；库存 4 个 SaveReqVO 的 `productPrice` 加 `@NotNull`、采购订单/退货 `items` 补 `@Valid`，与 P-10 的 VO/前端文案对齐一并在阶段四处理。
- **状态**：已执行并验证（33 表/33 序列/165 审计列、Flyway 0→1→2、重启幂等、登录 20/20、ERP 读写冒烟通过；role 300 临时账号 21+4 个接口通过、负向 system 接口 403）。

## D-009 阶段四开工与范围（2026-11-16）

- **来源**：用户 2026-11-16 指示「继续阶段四」；沿用 D-006（工作台仅空白骨架）与 D-008 的阶段四衔接项。
- **决策 / 执行口径**：
  - 迁移版本：V3 为 ERP 列注释（19 个 `status`、2 个 `default_status`、财务 12 个金额列，金额统一「元」）；V4 为工作台菜单与授权。工作台骨架原计划的 V3 顺延为 V4。
  - 菜单：根 30000（`/workbench`，type=1）+ 页面 30001（`index`，component `workbench/index`，component_name `Workbench`）；role 1 与 role 300 各授 2 条，`system_role_menu` id 取 13400 / 13500 段（13000-13339 已被 V2 占用）。
  - 前端：`views/workbench/index.vue` + `api/workbench/index.ts`；请求复用 `/system/user/profile/get`，**不新建后端 workbench 模块**（D-006）。
  - 应用层修正：库存 4 个 SaveReqVO 的 `productPrice` 加 `@NotNull`；采购订单/退货与销售订单/出库/退货 5 个 `items` 加 `@Valid`；财务 4 个 VO 的「单位：分」改「单位：元」（10 处）；5 个缺 `defineOptions` 的 ERP 页面补齐（P-15）。
  - 不改已应用的 V1/V2，不改 `yudao-framework` / `system` / `infra` 核心代码。
  - 验证补充（4.8）：V2/V4 直接写入 `system_role.id=300`、`system_role_menu.id=13000+/13500+`、`system_menu.id=30000+`，但未推进官方序列（起点 163 / 9100 / 12940），后台新增 ID 追上时会主键冲突。新增 `V5__advance_system_sequences.sql` 把三个序列 `setval` 到当前最大 ID；只改序列，不改业务数据。
- **影响**：`docs/phase4-plan.md`；`docs/local-changes.md`（V3/V4/V5、VO 校验与文案、前端页面）；`docs/phase4-report.md`。
- **状态**：已执行并验证（2026-11-16）。Flyway 0→5 成功（含验证补充的 V5 序列推进）、V3/V4 后重启 `Schema "public" is up to date`；19/2/12 列注释与菜单/授权计数正确；登录 20/20、工作台菜单进入 `get-permission-info`；两处嵌套校验返回 `code=400`；`web-antd` 强制 typecheck 与生产构建通过；Playwright 真实登录后 `/workbench/index` 渲染正常、`/system/user/profile/get` 200。`/workbench` 本身与 `/erp`、`/system` 一样是布局分组，无自动 redirect，实际页面为 `/workbench/index`（见阶段四报告 §3）。

## D-010 阶段五验收与 V6 修复（2026-11-16）

- **来源**：用户 2026-11-16 指示「继续阶段五」；验收依据 `docs/plan.md §3.4` 与 `§6`，执行口径见 `docs/phase5-plan.md`。
- **决策 / 执行口径**：
  - 按 §6 六组逐条执行并留证；验收不新增业务功能。项目不是 git 仓库、无 `docs/mgmt/`，沿用「plan + report + 独立评审」，以文件 SHA256、Flyway 历史、数据库计数与进程信息作为验收锚。
  - §6.2 的销毁性建库步骤只在 scratch 库 `my-workbench-accept` 执行（官方 PG 基线 → 应用启动 → Flyway 0→6 → 重启幂等），主库只做只读计数；不销毁阶段三/四数据。
  - §6.4 使用唯一 `P5-` 夹具名；财务只验结算账户 CRUD，付款/收款链路按 `plan.md §4.5` 继续 TODO。
  - 失败项按 §5 回退：**G4 销售订单反审核 NPE**（V1 的 `erp_sale_order` / `erp_sale_order_items` 四个数量列可空，Service 直接 `compareTo`）与 **G5 `/workbench` 空白布局 + `Component view not found`**（根分组 + 绝对路径子页不生成 redirect）合并为新增 `V6__acceptance_fixes.sql` 修复；不编辑已应用的 V1–V5。
  - **判据变更**：阶段四「工作台菜单 2 行」由 V6 后的「1 行顶级单页菜单（30000, type=2, /workbench）+ 2 条授权」取代；以真实浏览器 `/workbench` 渲染工作台内容为准。
  - V6 只改 ERP 两表四个数量列的默认值/约束、`system_menu` 30000/30001，以及 `system_role_menu` 中 menu_id=30001 的授权，不涉及 framework/system/infra 核心代码。
- **验收结果**：G1 构建/版本通过；G2 主库 33 表/33 序列/ERP 表 0 tenant_id/165 审计列、Flyway 0–6，scratch 冷启动 6 个迁移成功、重启 `up to date`；G3 19 PASS/0 FAIL（登录、租户、数据权限、多用户、清理）；G4 首轮 34 PASS/6 FAIL（销售订单反审核 500、库存断言脚本 bug、清理级联失败），V6 后重跑 **40 PASS/0 FAIL**；G5 首轮浏览器 `/workbench` 失败，V6 后重跑通过（单页菜单、无 404、无 `route component is invalid`，侧边栏无嵌套同名），静态 139/6/22/111、22 个 component 0 MISSING；G6 仅 system/infra/erp、web-antd 脚本（实际构建见 G1）、`local-changes.md` 与实际一致、登录（`login_http=200/login_code=0`）与两处分页 `code=0`。
- **最终制品复跑（2026-11-16）**：发现 V6 后 jar 的编译日志为 `javac [target 17]` 而非 `release 17`，用显式 `-Dmaven.compiler.release=17 -Dmaven.test.skip=true` 全量重建（17.918s），最终 jar SHA256 `b23588696cf5b1732f08095af03d09cb83dfe539cc2610c1a578cd35c3a319bd`；重启后 Flyway 7 个迁移校验、`up to date`。G4/G5/G6 在最终 jar 上复跑：G4 仍 **40 PASS/0 FAIL**，G5 浏览器与 G6 回归通过。G4 最终复跑留下 1 条 0 数量库存行（`erp_stock` id=4）与 2 条库存流水（`erp_stock_record` ids 6、7），软删除夹具行亦保留；物理清理被权限分类器拒绝，未执行，已在阶段五报告 §5.2/§8.3 如实记录。
- **独立评审（2026-11-16）**：首轮 4 个读取维度（coverage/technical/cleanup/integrity）产出 30 条候选，确认 5 项证据/文档问题（锚点过期、G6 证据缺失、scratch/主库读数混用、G3 `role_menu` 计数、G4 清理读数非同期）。修正后复评按 3 个读取维度产出 17 条候选，经对抗核验 15 条成立（去重 11 类，其中 3 类在核验前已修正），新增确认：§2 构建命令漏记 `release 17`、§4 对 `g3-run.log:76` 的「标签误写」解释错误（实为 role 301 的 140 条 `deleted=1` 遗留授权，随后 `DELETE` 清零）、§6.3 前端证据跨组复用、§5.2 日志时间标注错误、§7 G6 登录码未记录、G6 证据时间/状态过期、§10.2 复评结果缺失、最终锚点未重取，共 8 类。已按会话记录、日志与数据库逐项修正，G6（16:24:00，`login_http=200/login_code=0`）与前端检查（16:07:57–16:09:19）重采；最终锚点在全部文档定稿后重取（`/tmp/phase5/final-anchor.log`）。功能结论不变。
- **关闭确认（2026-11-16）**：用户选择「关闭，保留残留」；G4 最终复跑残留（`erp_stock` id=4、`erp_stock_record` ids 6、7）不物理清理，作为已知偏差记录；阶段五关闭，最终锚点重取。
- **影响**：`docs/phase5-report.md`（六组证据、失败与修复、清理、偏差、独立评审）；`docs/local-changes.md`（V6 行与阶段五状态）；`docs/phase5-plan.md`。
- **状态**：已关闭（2026-11-16，用户确认）；首轮与复评问题均已修正，G6/前端证据已重采，最终锚点已重取。

## D-011 E2E 发现修复范围：仅 D-01（2026-11-17）

- **来源**：用户 2026-11-17 E2E 后指示「先修 D-01，其他按优先级列计划」，并追问「不用的功能有必要修吗？」，随后拍板：「都不用，纯本地使用，就我一个用户，部门层级都用不上，只保留 D-01 修复。」
- **决策**：
  - 仅修复 **D-01**（销售出库反审批 NPE）：新增 `V7__fix_sale_out_receipt_price.sql`，`erp_sale_out.receipt_price` 存量 NULL 回填 0 并设 `DEFAULT 0 NOT NULL`；未改 Java、未动 V1–V6。
  - **D-02..D-13 全部 won't-fix**：短信、站内信、邮件、OAuth2、岗位、部门层级、操作日志、地区 IP 等系统域附属功能不在本项目使用范围；不为未使用功能修改 `yudao-framework` / `yudao-module-system` / `yudao-module-infra` 核心代码。
  - 后续如实际启用上述功能，再按 `.local/e2e-report.md` 对应发现重新评估，不维护本地补丁。
- **影响**：`.local/fix-plan.md` 收敛为「仅 D-01 已修，其余 won't-fix」；`.local/e2e-report.md` §8 同步；`docs/local-changes.md` 保留 V7 登记。
- **状态**：已确认（2026-11-17）；D-01 定向回归通过，无后续修复批次。

## D-012 删除多租户功能（2026-11-17）

- **来源**：用户要求按官方文档 13 删除功能；本阶段以租户为例。2026-11-17 用户批准 B0+B1，随后确认执行 B2（V8 真正删表/菜单）。
- **决策**：
  - 把 D-003 的「关闭租户、保留代码」升级为「删除租户功能」：删除租户 starter、system 租户模块、租户菜单/授权、`system_tenant` / `system_tenant_package` 表与序列。
  - **保留** `system_*` / `infra_*` 的 `tenant_id` 列（NOT NULL DEFAULT 0）、数据权限机制、多用户/角色/菜单/按钮权限。
  - 本决策明确取代 `docs/plan.md` 中「不修改 yudao-framework / system / infra 核心代码」对本阶段的约束；所有核心代码改动逐条登记 `docs/local-changes.md`。
  - 官方 PG 种子不改（P-08）；清理通过新增 Flyway V8 完成。
  - 前端只清理 web-antd；共享包与其他 app 保留，避免全仓 typecheck 失败。
- **影响**：`docs/phase6-plan.md`、`docs/phase6-report.md`、`docs/local-changes.md`、`docs/plan.md`、`docs/upstream.md`。
- **状态**：已批准（2026-11-17，随 B2 执行）。

## D-013 未启用模块残留清理（2026-11-18）

- **来源**：用户 2026-11-18 指出「右上角 IM 聊天」「字典有很多其他模块内容」，要求列出可删项；随后指示「执行 B5+B6+B7 + B9 的 web-ele 2,780 个同类模块文件」。
- **决策**：
  - **B5**：web-antd 删除右上角 IM 按钮、FMS 账套切换、16 个未启用模块的 views/api/路由、Vben 演示 dashboard；默认首页改为 `/workbench`，`/dashboard/*` 保留重定向。
  - **B6**：新增 `V9__delete_unused_module_dicts.sql`，按 29 个类型名白名单删除未启用模块字典（类型 345 → 27、数据 1558 → 127）。
  - **B7**：新增 `V10__delete_disabled_module_menus.sql`，以 20 个停用根为锚点递归删除 1,825 行菜单 + 1,081 条授权（菜单 2153 → 328、授权 1803 → 722）。
  - **B9**：web-ele 删除同类模块文件 2,780 个，保留 `views/dashboard`（该 app 无 workbench 页面）与既有租户代码。
  - **B10（用户追加）**：`frontend/apps` 只保留 web-antd，删除 web-ele / web-antdv-next / web-naive / web-tdesign 四个模板 app 整目录（7,424 跟踪文件），同步清理根脚本、workspace/launch/CI/changeset 条目并更新 lockfile。
  - **不做**：48 条孤儿授权、E2E 软删数据、web-antd 的百度统计占位符。
- **理由**：只启用 system/infra/erp，其他模块的菜单/字典/前端文件均为种子或模板残留；前端静态路由会绕过菜单停用直接加载页面，必须删文件而不是只改菜单状态。
- **影响**：`docs/module-cleanup-report.md`（新）、`docs/local-changes.md`、`docs/runbook-local.md`、`docs/upstream.md`、`docs/phase6-report.md`。
- **状态**：已执行（2026-11-18，V9/V10 已应用，前端 typecheck/build/冒烟通过；B10 后 apps 只剩 web-antd，typecheck/build/冒烟复验通过）。

## D-014 阶段六关闭（2026-11-18）

- **来源**：用户在 B5–B10 清理、两仓库提交并验证服务后确认「可以，阶段六关闭」。
- **决策**：阶段六（删除多租户，D-012）连同收尾清理 B5–B10（未启用模块字典/菜单/前端文件，D-013）一并关闭；不再新开批次，除非用户提出新需求。
- **影响**：`docs/phase6-report.md`、`docs/module-cleanup-report.md`、`docs/local-changes.md`、`docs/plan.md` 标记关闭。
- **状态**：已关闭（2026-11-18）。

## D-015 本地依赖容器通用化命名（2026-11-18）

- **来源**：用户要求容器名不带项目前缀，后续作为通用本地依赖复用：「容器一个就叫 postgresql，一个叫 redis」。
- **决策**：
  - PostgreSQL 容器由 `postgresql-local` 重命名为 **`postgresql`**，并设置 `restart=unless-stopped`（Docker Desktop 重启后自动拉起）。
  - Redis 容器由 `my-workbench-redis` 改为 **`redis`**（compose `container_name: redis`），数据卷保持 `deploy_redis-data`，AOF 数据不丢。
  - 端口保持 `127.0.0.1:5433`（PG）与 `127.0.0.1:6379`（Redis）；应用连接串按端口，不依赖容器名。
  - `docs/`、`deploy/docker-compose.local.yaml`、`application-local.yaml` 注释中的旧名同步替换。
- **备选**：保留带项目前缀的容器名；把 PG 也纳入 compose 管理（需迁移现有数据卷，暂不做）。
- **影响**：`docs/runbook-local.md`、`docs/phase*-plan/report.md`、`docs/plan.md`、`docs/upstream.md`、`docs/local-changes.md`、`docs/module-cleanup-report.md`；`application-local.yaml` 仅注释变更。
- **状态**：已执行（2026-11-18）；容器运行正常，登录 `code=0`。

## D-016 本地对象存储采用 MinIO 冻结镜像（2026-11-18）

- **来源**：用户确认本地已有 `minio/minio:RELEASE.2025-04-22T22-12-26Z`，决定「还是用 MinIO」，并要求把镜像备份一份到自己的 GitHub。
- **决策**：
  - 本地对象存储使用 **MinIO** `RELEASE.2025-04-22T22-12-26Z`（最后一个带完整 Console 的社区版）；该版本已停止维护，仅用于本地/内网，端口只绑 `127.0.0.1`。
  - 镜像与 `minio/mc` 已备份到 `.local/common-stack-20261118/`（含 `SHA256SUMS`、`README.md`，`docker load` 验证通过），并上传到 GitHub 私有仓库 `Stallones/minio-frozen-backup` 的 release `minio-RELEASE.2025-04-22`；Release 资产 digest 与本地 SHA256 一致。
  - 运行时放在 `common` compose 项目（`deploy/docker-compose.common.yaml`）：容器 `minio`，端口 `127.0.0.1:9000`（S3）/`127.0.0.1:9001`（Console），命名卷 `common_minio-data`，bucket `my-workbench`。
  - 凭据保存在 `.local/common-stack-20261118/minio.env`（0600），不写入仓库；`MINIO_ROOT_USER=workbench`，密码为随机生成，未记录在文档中。
  - yudao 文件配置目标值：`storage=20`、`endpoint=http://127.0.0.1:9000`、`domain=http://127.0.0.1:9000/my-workbench`、`bucket=my-workbench`、`enablePathStyleAccess=true`、`enablePublicAccess=false`（私有 + 预签名）、`region=us-east-1`。
- **备选**：RustFS 1.0.6（Apache-2.0、活跃维护，但年轻）；SeaweedFS（成熟、可扩展，但本地单节点用不上）；MinIO AIStor Free（专有许可、需 License）。
- **影响**：`deploy/docker-compose.common.yaml`（新）、`docs/runbook-local.md`、`docs/decision-log.md`；后续 PostgreSQL/Redis 可继续加入同一 `common` 项目。
- **状态**：已完成（2026-11-18）。MinIO 已启动并健康、bucket `my-workbench` 已创建；yudao 文件配置 id=36 已保存并设为 master；配置测试、真实文件上传（`infra_file` id=1）、预签名下载（HTTP 200，18,385 bytes）均通过。测试对象：`public/72ed43f382554ef7862b3bc0a7cd3dc6.jpg`、`test/20261118/minio-upload-test.txt`。

## D-017 PostgreSQL / Redis 迁入 common 栈（2026-11-18）

- **来源**：用户在 MinIO 接入后要求「把 pg 和 redis 也迁进 common」。
- **决策**：
  - `deploy/docker-compose.common.yaml` 新增 `postgresql`（`pgvector/pgvector:pg16`，`127.0.0.1:5433`）与 `redis`（`redis:7`，`127.0.0.1:6379`）服务；容器名保持 `postgresql` / `redis`，与 MinIO 同属 compose 项目 `common`。
  - 数据迁移：PG 从旧匿名卷 `2cac9bc0…` 物理复制到 `common_postgresql-data`（保留属主 999:999/700）；Redis 从 `deploy_redis-data` 复制到 `common_redis-data`（999:999/755）。旧卷均保留作回滚，不删除。
  - `POSTGRES_PASSWORD` 从旧容器环境读取后仅在启动命令中传递，不写入 compose 文件或磁盘；后端启动时从新 `postgresql` 容器环境读取 `DB_PASSWORD`。
  - 迁移前 `pg_dump -Fc` 备份：`.local/common-stack-20261118/pre-common-migration.dump`（503 KB，SHA256 `3a98cb94…ba2b`）；Redis 执行 `SAVE`。
  - 迁移窗口内停止后端；迁移后重启后端，Flyway 输出 `Schema "public" is up to date`。
- **验证**：`common` 项目 running(3)，三容器 healthy；PG `system_menu=328`、`system_role_menu=722`、`infra_file=1`、Flyway 最大 rank=11；Redis `DBSIZE=19`（全部带 TTL）；登录 `code=0`、权限 4 菜单/247 权限、MinIO 文件配置测试 `code=0`；前端 HTTP 200。
- **回滚**：停 `common` 的 PG/Redis，按旧镜像与 `2cac9bc0…` / `deploy_redis-data` 重建 `postgresql` / `redis`；或用 `pre-common-migration.dump` 恢复到新库。
- **影响**：`deploy/docker-compose.common.yaml`、`docs/runbook-local.md`、`docs/decision-log.md`；`deploy/docker-compose.local.yaml` 已废弃（移至 `.local/common-stack-20261118/docker-compose.local.yaml.deprecated`）。
- **状态**：已完成（2026-11-18）。

## D-018 业务编号统一自动生成（2026-11-18）

- **来源**：用户反馈「公共问题，数据唯一id按规则自动生成，不要ui必填，手写的编号没有规范」。
- **决策**：workbench 所有主数据与单据的业务编号由后端生成，格式 `PREFIX + yyyyMMdd + 6位日序`；前端新增/编辑表单不再要求手填编号（列表/搜索保留）。
  - 主数据前缀：项目 `XM`、合同 `HT`、班组 `BZ`、工人 `GR`、工种 `GZL`、成本科目 `CB`。
  - 单据前缀沿用：记工 `WG`、工资 `GZ`、借支 `JZ`、报销 `BX`、付款 `FK`；P2 新单据在前缀表落定后统一登记。
  - create 由服务端无条件生成并覆盖请求编号；update 保留数据库原编号，不允许改号。
- **影响**：`WorkbenchNoRedisDAO`、六个主数据 SaveReqVO/Service、前端六个表单；P2 新表按同一规则执行。
- **状态**：已完成（2026-11-18）。138 个后端单测通过；前端 typecheck/build EXIT 0；独立库 E2E 验证项目/班组/工人/成本科目/工种编号自动生成、更新请求携带伪造编号也不改号。

## D-019 P2a 甲方财务底座落地（2026-11-18）

- **来源**：用户「开下一批 P2」；P2 设计见 `docs/local-business-p2-plan.md`，拆为 P2a/P2b 两批验收。
- **决策**：
  - P2a 实现 BOQ 清单、月度计量、应收台账、质保金台账/当月比率；V18 一次性建齐 P2 所需 13 表/13 序列，V19 插入 P2a 菜单 23 条及 role 1/300 授权。
  - 计量审定按当月全局质保金比率快照预扣；净额 = 审定金额 − 扣款分列；审定生成一张 MEASUREMENT 应收，到期日按合同 `payment_days`（默认 30 天）。
  - 应收自动来源只能由源单作废；手工来源未收款可改/删/作废。应收的项目/合同/来源/应收日期创建后不可改，客户按合同重算。
  - BOQ 编码唯一、父项不可计量、已计量禁改价/禁删；有子项禁迁合同；0 审定量行被计量引用时禁删。
  - 业务编号服务端自动生成（QD/JL/YS/ZBJ），更新不可改号（D-018 的延续）。
- **备选**：P2a/P2b 分表建 V18/V19；最终采用一次性建表、菜单分批插入，减少跨批 DDL 冲突。
- **影响**：`yudao-module-workbench`、`V18__workbench_owner_finance.sql`、`V19__workbench_owner_finance_menus.sql`、`docs/local-business-p2a-report.md`。
- **状态**：已验收（2026-11-18）。P2a E2E / 403 通过；评审修复 7 个缺陷后全模块 255 测试通过；演示环境已应用 V18/V19。

## D-020 P2b 甲方资金闭环落地（2026-11-18）

- **来源**：P2a 验收后继续 P2b（用户「开下一批 P2」的后续批次）。
- **决策**：
  - P2b 实现甲方收款/核销、质保金释放/调整/竣工结算、付款计划、甲方对账、应收账龄、资金台账 CASH 收款；V20 插入菜单 28 条及 role 1/300 各 28 条授权，可重复执行。
  - 收款草稿不落应收，过账才核销；同一收款可追加核销；超付、重复核销、跨项目/跨合同均拒绝；作废反冲全部核销。
  - 资金台账只计已过账 CASH 甲方收款；非 CASH（如甲方代付）只做核销。
  - 质保金释放必须先竣工结算（台账 `status=10`），且存在草稿 SETTLEMENT 调整时禁止释放（094_025）；SETTLEMENT 调整单只允许审批（094_024）；释放审批生成 RETAINAGE 应收。
  - 付款计划生成应收统一 `source_id/source_no=null`、只写 `payment_plan_id`，避免与质保金释放的来源 id 命名空间冲突；`receivable_date` 取生成日、`due_date` 取计划节点；应收作废显式清空计划 `receivable_id`。
  - 对账期间重叠用合同行锁保证原子；更新撞唯一索引转业务错误；`update-items` 未传 `theirAmount` 时保留原值。
  - 账龄按 6 桶，按客户过滤时质保金只统计该客户作为 CUSTOMER 的合同。
  - 编号前缀：SK/ZBS/ZBTZ/DZ/FKJH。
- **备选**：计划应收复用 RETAINAGE 来源 id（被否决，会与释放单串单）；释放仅校验“有余额”（被否决，先释放后结算会使结算调整无法落账）。
- **影响**：`WorkbenchFinOwnerReceiptService`、`WorkbenchFinRetentionService`、`WorkbenchFinPaymentPlanService`、`WorkbenchFinReconciliationService`、`WorkbenchFinReceivableAgingService`、`WorkbenchFundLedgerService`、前端 4 个新页面 + 质保金页面、`V20__workbench_owner_finance_menus_p2b.sql`、`docs/local-business-p2b-report.md`。
- **状态**：已验收（2026-11-18）。349 个后端单测、前端 typecheck/build、P2B/P2A E2E、403 冒烟、V20 重复执行、SQL 恒等式全部通过；演示环境已应用 V20 并换最终 jar。

## D-021 劳务日工价与每日签到落地（2026-11-19）

- **来源**：P2b 验收后用户菜单走查提出的劳务打磨口径：「工种弱关联，只是带出默认工价；工人档案主子表；班组独立保留、不进业务流；场景实体是工人-日期-工价，业务流是每日签到勾选工人生成记工记录，记录里工价可调（当日生效、不改就是默认）」。
- **决策**：
  - 工价统一按**日**：工种有默认日工价，工人可覆盖个人默认日工价；取值为「请求值 → 工人默认 → 工种默认」，0 一律视为未配置并继续回退；全部未配置时拒绝生成明细/签到。
  - 按 9 小时标准日折算：小时单价 = 日工价 ÷ 9，加班费 = 日工价 × 加班工时 × 倍率 ÷ 9，当日合计 = 正常工资 + 加班费；请假全 0。
  - 工人档案「查看」采用详情抽屉 + 记工记录子表；子表按「日期/项目/工价/工时/加班时间/加班费/当日合计/状态」展示，草稿行可改当日工价，不回写工人默认。
  - 记工页改造为每日签到：项目 + 日期 + 天气 + 勾选工人，一键生成草稿记工单；默认 FULL/9h/0 加班；已签到跳过，已确认拒绝；已作废单不占用日期，可重新生成新单；「项目 + 日期 + team_id IS NULL」部分唯一索引只约束草稿/已确认单。
  - 班组主数据与菜单保留，但工人不再关联默认班组，记工单/明细不再要求班组；`team_id` 放开非空并保留历史列。
  - 工价版本页面退役（删除按钮菜单 31132–31135 及授权），后端表/接口保留兼容，不再参与记工计算。
  - 记录内改价只影响当天记录；已确认或已进工资单的明细不可改；改价后重算明细与单头合计。
- **备选**：继续使用工价版本优先级（被否决，配置成本高且用户只需日工价）；班组纳入签到/记工流（被否决，当前阶段用不到）；按小时工价存储（被否决，现场按日议价，9 小时仅作折算）。
- **影响**：`V21__workbench_labor_daily_wage.sql`、`V22__workbench_work_log_voided_regenerate.sql`；`WorkbenchWorkLogServiceImpl`、`WorkbenchWorkLogMapper`、`WorkbenchWorkerServiceImpl`、劳务 Controller/VO/Mapper；前端工种/工人/签到/工资页面；`docs/local-business-labor-polish.md`、`docs/local-business-labor-report.md`。
- **状态**：已验收（2026-11-19）。387 个后端单测、前端 typecheck/build、V21 独立库与演示库、签到 E2E（含重复签到、确认后拒绝、改价重算、工资单取数）全部通过；演示环境已应用 V21 并换最终 jar。验收中补充修复：workbench 各表单回填统一使用共享 `toDateString` 归一化后端 `LocalDate` 数组，避免编辑弹窗 `date.locale is not a function` 卡死。菜单走查后补充修复：V22 将记工单唯一索引改为只约束草稿/已确认单（`status <> 20`），`selectByUnique` 同步过滤已作废单，作废后签到候选恢复未勾选、可重新生成新单；演示库已应用 V22 并完成接口与浏览器回归。二次走查补充修复：作废/确认/删除/新建/编辑后统一刷新签到候选并清空旧勾选，作废后无需手动点表格刷新即可直接重新勾选生成。

## D-022 工单详情只读台账与日期区间查询（2026-11-19）

- **来源**：用户菜单走查后提出：「再加一个工单详情菜单，展示主表记工单列表和子表记工单详情，erp模式」；确认口径为「只读，全部显示，项目+日期区间+状态，每日只有一个有效单要保留」。
- **决策**：
  - 新增只读菜单「工单详情」（31018），挂在劳务管理下、每日签到之后；ERP 上下主子表：主表记工单列表，选中行后下方展示单头 + 记工明细。
  - 列表默认展示全部状态；筛选仅项目、记工日期区间、状态三项；日期区间为闭区间。
  - 页面不提供新增/编辑/删除/确认/作废/改价入口，写操作仍只在「每日签到」和既有记工单弹窗。
  - 主表默认高度约可视区 42%，主子表之间提供可拖拽分隔条，高度写入 localStorage；避免固定 340px 在大屏上显示行数过少。
  - 主表行键使用 `id`，同项目同日可同时展示已作废单与重新生成的有效单，不按「项目 + 日期」去重。
  - 保留「每日只有一个有效单」：草稿/已确认占用项目日期，作废/逻辑删除不占用；由 V22 部分唯一索引和 `selectByUnique` 共同保证。
  - 后端分页 VO 新增 `LocalDate[] workDateRange`；原单日 `workDate` 保留给每日签到页，两者同时传入按 AND 组合。
- **备选**：列表 + 详情弹窗/抽屉（被否决，用户明确要 ERP 主子表同屏）；默认只看有效单（被否决，用户要求全部显示）；在详情页增加改价/作废（被否决，保持只读单一写入口）。
- **影响**：`V23__workbench_work_log_detail_menu.sql`；`WorkLogPageReqVO`、`WorkbenchWorkLogMapper`；前端 `work-log-detail/index.vue`、`data.ts`、劳务 API 类型；`docs/local-business-labor-report.md`。
- **状态**：已验收（2026-11-19）。387 个后端单测、前端 typecheck/eslint/build、V23 演示库应用、菜单权限与浏览器主子表/筛选/联动回归通过；另验证同日重复创建有效单仍返回 `1_031_014_001`。用户追加「可拖拽分隔条给工单创建菜单也加一个」：签到区复用共享 `useResizablePane`，签到卡片高度可拖拽并写入 localStorage；同步修复 Ant Input 宽度覆盖 Tailwind `w-36`/`w-48` 导致签到条件换行的问题，候选表高度由 186px 提升至 318px（拖拽后 418px）。

## D-023 工人档案关联工单详情子表（2026-11-19）

- **来源**：用户在工人档案菜单走查后提出：「工人档案下面添加关联工单详情子表，关联每个工人已经确认的所有日期的工单详情」；确认口径为「工人档案页下方主子表（推荐）」。
- **决策**：
  - 工人档案页改为 ERP 上下主子表：上方工人列表，选中行后下方「关联工单详情」展示该工人所有日期、已确认（`status = 10`）的记工明细；不做日期筛选。
  - 复用「工单详情」页的可拖拽分隔条与选中联动：主表默认约可视区 42%，高度写入 localStorage；筛选/翻页后保留仍在结果中的工人，否则自动选中首行；无数据时清空详情。
  - 明细子表分页展示，切换工人回到第一页；保留单号、日期、项目、工种、出勤、工时、工价、加班费、金额、工资单、备注等只读列，不提供写入口。
  - 后端 `WorkLogItemPageReqVO` 增加可选 `logStatus`，通过相关 `EXISTS` 子查询过滤父记工单状态（父单 `deleted = 0`），不改变不传参时的原行为。
  - 保留原「查看」抽屉：抽屉仍展示全部状态并允许草稿行改价；新子表只读且仅已确认，两者口径分开。
  - 详情查询按工人串行排队：vxe 在 `tableLoading` 时会丢弃新的 query，快速切换必须等上一次结束；请求失败清空旧明细并显示错误提示，避免「头部新工人 + 表格旧工人」。
- **备选**：在「查看」抽屉内再加一个已确认子表（被否决，用户明确要工人档案页下方主子表）；把抽屉「记工记录」直接改为仅已确认（被否决，会丢失草稿改价入口）；前端拉全量后本地过滤（被否决，分页与总数会失真）。
- **影响**：`WorkLogItemPageReqVO`、`WorkbenchWorkLogItemMapper` 及其新增单测；前端 `worker/index.vue`、`worker/data.ts`、劳务 API 类型、劳务常量；`docs/local-business-labor-report.md`。
- **状态**：已验收（2026-11-19）。390 个后端单测、前端 typecheck/eslint/build 通过；演示库接口过滤核对通过；浏览器回归覆盖初始选中、切换工人、慢响应快速切换（2 次请求不串人）、请求失败清空与重试、分隔条拖拽持久化；演示后端已换新 jar。

## D-024 ERP 单域重构：取消 workbench 模块与前缀（2026-11-19）

- **来源**：用户「那就不对了。我们做的就是erp重构，不考虑同步上游的erp模块了。重构 前缀就是erp_，不再对接上游。」以及「全改 erp_，合并模块，先重构。全是测试数据，不用管哪个库是准的」。
- **决策**：
  - 取消 `yudao-module-workbench` Maven 模块，代码并入 `yudao-module-erp`；包名 `cn.iocoder.yudao.module.workbench` → `cn.iocoder.yudao.module.erp.construction`。
  - 原 `workbench_*` 38 张表/38 个序列及索引、约束统一改 `erp_*`；B-pure、双域 Adapter、上游 ERP 同步设计全部作废。
  - 接口 `/workbench/*` → `/erp/*`；权限 `workbench:*` → `erp:*`；字典类型 `workbench_*` → `erp_*`。
  - 前端 `views/workbench` → `views/erp/construction`，`api/workbench` → `api/erp/construction`；Vue 组件名统一 `ErpConstruction*` 前缀，避开核心 ERP 的 `ErpFinancePayment` 等同名组件。
  - 菜单保持挂 ERP 根 `597`；删除独立工作台根菜单 `30000`，默认首页改 `/erp/home`；菜单 `31020` 的 path 从 `finance` 改为 `project-finance`，避开核心 ERP 的 `/erp/finance`。
  - 定向重命名：`WorkbenchNoRedisDAO` 合并进核心 `ErpNoRedisDAO`；`WorkbenchErpAdapter` → `ErpMasterDataAdapter`；`WorkbenchProjectErpDoc*` → `ErpProjectDoc*`，表 `erp_project_doc`。
  - 全部测试数据可重置：V11–V23 原地改写为 `erp_` 并重命名；V4 退役为空迁移；V6 保留销售订单修复、删除工作台菜单段；V10 启用根去掉 `30000`；重建 `my-workbench` 后从 V1 跑到 V23。
- **备选**：只让新库存表用 `erp_`、旧 workbench 表后迁（被否决，会长期两套前缀）；保留包名只改表前缀（被否决，模块仍分裂）；把施工代码平铺进核心 ERP 各包（被否决，`ErrorCodeConstants`/`DictTypeConstants` 同名冲突，且边界噪音大）。
- **影响**：`backend/pom.xml`、`yudao-server/pom.xml`、`yudao-module-erp/pom.xml`、`yudao-module-workbench/**`（删除）、V4–V23、前端 `views/workbench/**`/`api/workbench/**`、`preferences.ts`、`dashboard.ts`、`docs/local-business-blueprint.md`、`docs/runbook-local.md`；新增 `docs/erp-refactor-plan.md` 与重构报告。
- **状态**：已完成（2026-11-19）。全新库 V1–V23 迁移成功；后端 390 个单测、前端 typecheck/lint/build、7 个接口冒烟全部通过。验收明细见 `docs/erp-refactor-report.md`。
- **主线合并（2026-11-19）**：backend `master-jdk17` ← `local/baseline-phase6`（`efe38cf`）；frontend `master` ← `local/baseline-phase6`（`9ccc953`）。均为本地快进；远端 `origin` 是 yudao 官方仓库，未推送。

## D-025 财务菜单合并（P0a）（2026-11-19）

- **来源**：用户确认本地乙方施工财务收敛为「一个财务管理目录、六个可见菜单」，并要求付款一步完成、不做税与借支。P0a 同步落地菜单合并、一步付款接口与页面收口。
- **决策**：
  - 核心 ERP 目录 `679 财务管理` 合并进施工目录 `31020`：`31020` 更名「财务管理」，path 由 `project-finance` 改为 `finance`，挂 ERP 根 `597`，sort 20；随后删除 `679` 及其 `system_role_menu` 行。
  - `679` 的子页面先改挂：`680` 与 `721` 移入 `31020`，`728` 移入销售管理 `651`（更名「销售收款」，path 仍为 `receipt`，sort 5）。
  - 财务目录六个可见菜单：`721 采购付款`（`purchase-payment`）、`31021 报销单`（`reimburse`）、`31015 工资单`（`payroll`，由劳务管理移入并更名）、`31043 收款单`（`receipt`，由甲方结算移入并更名）、`680 账户管理`（`account`，原结算账户更名）、`31023 收支明细总账`（`fund-ledger`，原资金流水更名）。
  - 暂不显示：`31022 付款单` 与 `31024 成本科目` 置 `visible=false`，页面与授权保留；`31016 借支台账` 留在劳务管理 `31010` 下并置 `visible=false`（借支不做）。
  - role 1（super_admin）与 role 300（erp）对 `31020/721/680/31015/31043` 的授权按 `role_id + menu_id` 判重补齐；V24 使用 `UPDATE ... WHERE id`、`WHERE NOT EXISTS` 与结尾 `setval`，可重复执行。
  - 不删除 `31016/31022/31024/728`，不动业务表；路径调整顺序为「先改挂子页 → 删除 679 → 再改 31020 path」，避免 `/erp/finance` 冲突。
  - 一步付款：工程付款新增 `create-and-post`（创建→审批→过账同一事务），采购付款新增 `create-and-approve`（创建→审核同一事务）；工资、报销页面改为保存即付款，不再提示到隐藏的付款单二次操作。
  - 税与借支：工资、报销界面的税额、借支冲销字段移除，提交时分别置 0/false；后端表、字段与接口保留，借支菜单 `31016` 隐藏。
- **备选**：新建独立财务目录 ID（被否决，需重排全部授权且旧路径仍冲突）；直接删除 679 子页（被否决，核心 ERP 采购/销售资金页仍在使用）；物理删除借支/付款/成本科目菜单（被否决，保留页面与授权便于回归）。
- **影响**：`backend/yudao-server/src/main/resources/db/migration/V24__erp_finance_menu_merge.sql`、`system_menu`、`system_role_menu`；新增 `docs/local-business-finance-plan.md`。
- **状态**：已完成并应用（2026-11-19）。V24 在临时克隆库完成重复执行与缺失授权补齐验证后，已由 Flyway 应用到 `my-workbench`；后端 396 个测试、前端 typecheck/lint 通过，工资/报销/采购付款一步式已在浏览器实测。

## D-026 库存管理：BOQ 单维、工程量驱动（2026-11-19，v2.1）

- **来源**：用户「中间状态要改，不是传统仓库管理。入库的东西最后会变成工程量（相当于出库，这部分要和工程管理对接），中间的领料、退料砍掉，只有退库环节（包含采购入库了的退货和甲供退回），盘点也是非必要的」以及「同时砍掉产品和销售，产品被工程量代替」。随后确认：采购/甲供/库存按 **BOQ 清单项**记账；工程量行 **手工填材料消耗**。
- **决策**：
  - **BOQ 单维**：`erp_boq_item` 增加 `item_type`（WORK/MATERIAL）；采购、甲供入库、库存余额、批次、消耗全部引用 `boq_item_id`，不再引用 `product_id`。MATERIAL 项允许项目级（contract_id=0）、必须有单位、不可计量；WORK 项沿用合同/树/叶子/计量规则。MATERIAL 被引用后锁死 project/contract/item_code/unit/stock_unit/item_type。
  - **产品/销售退出**：产品主数据、销售订单/出库/退货及菜单/页面/API/权限/测试下线；`erp_customer` 先迁出 sale 包并保留（业主合同/收款仍用）；旧产品/销售/旧库存表先归档，不直接物理删除；采购/库存行改为 BOQ MATERIAL。旧产品/销售/库存写接口必须代码级 4xx/404，不能只隐藏菜单。
  - **工程量驱动**：新增 `erp_engineering_consumption`（source_type=MEASUREMENT/PROGRESS、source_id/source_item_id、boq_item_id、owner_type、warehouse_id、quantity、status、posting_version）。计量单 0/10 状态维护材料消耗行（新增 `PUT /erp/measurement/update-consumptions`）；`approveMeasurement` 同一事务 FIFO 扣批次并写 bizType=100 流水；`voidMeasurement` 按原分配回补并写 101；未来进度确认复用同一 ledger，bizType 102/103，并用 `erp_project.consumption_source` 防双扣。
  - **消耗口径**：消耗是实际用量绝对数，不按审定量比例缩放；带消耗的计量行审定数量必须 >0；部分审定时由用户在审定前调整消耗行；缺料整单拒绝审定，不允许负库存。
  - **砍掉中间状态**：无领料/退料/项目盘点；库存 = 期初 + 入库 − 工程量消耗 − 退库；项目仓禁止调拨、销售出/退、其它出/入；旧库存页/菜单/接口退役。
  - **只保留两类退库**：B 采购退货（原采购入库行/批次，bizType 80/81）；A 甲供退回（`erp_stock_out scene=OWNER_RETURN`，bizType 110/111，成本 0）。不存在班组退料。
  - **A/B 分账**：A 只记数量、成本恒 0；B 走采购入库、含税计价；同一现场仓同 BOQ 材料项可有 A/B 两行。
  - **批次口径**：一车=一批次=一张验收单；`yyyyMMdd-A01/B01` 全局按日，到场日=验收日；批次头必须有 `warehouse_id/arrival_date/truck_no`，同单同项目/合同/仓库，同 BOQ 项只一行；无 PD 盘点批次；FIFO 按 `arrival_date,batch.id,batch_item.id` 全局排序；`erp_stock_batch_item.remain_count` 权威，`erp_stock` 投影。批次用完（remain=0）不等于作废；只有反审核且无消耗/退货引用才置 40。
  - **单一写入口**：所有库存变动经 `ErpStockLedgerService.post/reverse`；固定锁序、`INSERT ON CONFLICT + FOR UPDATE` 首建聚合行、`remain_count>=?`/`count>=?` 条件更新、死锁有限重试；禁止各单据直接写 `erp_stock`/批次。
  - **幂等**：`erp_stock_record` 唯一键 `(biz_type,biz_id,biz_item_id,batch_item_id,posting_version)`；采购入/退、甲供入/退、计量消耗的来源单据头都带 `posting_version`，每次重新过账 +1；反冲用原版本。
  - **成本口径**：B 批次含税成本按采购行毛额分摊头级优惠/其他费用，尾差落最大行；消耗/退货成本只用于库存估值/耗用分析；**P1 不写 `erp_project_cost`**，项目材料成本仍按 D-025 P0c「采购入库 − 采购退货」。**甲供消耗只记数量、没有价格**：A 批次成本与消耗金额恒 0；`deduct_material_amount` 保持手工字段，不由 A 消耗自动计算。
  - **对账**：V28 对账视图/任务为 P1 必交付（批次 remain vs `erp_stock.count`、消耗 vs 100 流水、重复幂等键），加 DB CHECK（remain 0..in_count、count>=0、owner_type、batch status）。
  - **其他已确认**：P1 不允许无订单直采（采购订单字段保持 NOT NULL）；ERP 全量可见、不做项目数据权限；P1 新账从 0 开始、不提供期初入口；接受 P1 管理员“库存消耗更正（红/蓝字，104/105）”接口。
  - **迁移**：V24、V25 已存在并已应用；从 V26 起：V26 BOQ/库存/采购/批次/消耗/幂等字段；V27 下线产品/销售/旧库存菜单并新增 31400 项目物资；V28 对账；V29 后续归档产品/销售表并清理旧索引。不修改 V1–V25。
- **备选**：保留产品 SKU、只把 BOQ 当项目标签（否决，双主数据）；把工程量确认直接当同 BOQ 消耗、不填消耗行（否决，无法表达一个工作项多种材料/损耗）；保留领料/退料/盘点（否决，用户明确砍掉）；物理删产品/销售表（暂缓，客户主数据在 sale 包且需归档）。
- **影响**：`docs/erp-inventory-design.md`（v2.1）；后续 V26–V29、`erp_boq_item`、`erp_stock*`、`erp_purchase_*`、`erp_fin_measurement*`、`erp_engineering_consumption`、`erp_project.consumption_source`、前端计量/采购/库存页面、菜单/字典/权限；不修改 V1–V25。
- **状态**：**已确认并进入实现（2026-11-20）**。用户确认：部分审定按推荐（消耗绝对量、不缩放）；甲供消耗只记数量、没有价格；不允许无订单直采；ERP 全量可见；P1 不做期初；接受管理员消耗更正接口。未写代码、未建迁移、未动数据库。工作量重估 55–70 人日，先做 2 天 Testcontainers 技术 spike。

## D-027 账户与收支明细总账（P0b）（2026-11-19）

- **来源**：用户「继续 P0b」。P0b 范围见 `docs/p0b-technical-design.md`：680 账户管理（开户/期初/转账/余额）、31023 收支明细总账（逐笔/Running Balance/其他收支）、31043 收款单一步式。
- **决策**：
  - **单一资金来源**：账户余额、总账期末余额、账户页余额全部由同一批资金来源实时计算，不新增第二套余额表；来源包括期初、ERP 已审核收付款、施工 CASH 收款、已过账/部分失败施工付款（按成功明细合计）、账户转账、其他收支。
  - **期初口径**：每账户最多一条期初；有期初的账户只统计 `bizDate >= openingDate` 的流水；期初日晚于查询 `endDate` 时该期初不计入期末余额。
  - **内部流转**：转账保存即生效（status=10，可作废 40），一条单据拆转出/转入两行，计入账户余额但不计入本期收入/支出；其他收支计入本期收支，可作废；期初同样不计本期收支。
  - **Running Balance**：按账户分别累计，每行展示该行账户在该笔之后的余额；项目/方向/来源/关键字筛选只影响展示行与本期合计，不影响余额与期末余额。
  - **V25**：新增 `erp_fin_account_transfer`、`erp_fin_other_entry`（金额 `numeric(24,6)`、partial unique `no WHERE deleted=0`、审计字段、无 tenant_id/外键）；菜单按钮 31342–31346 挂 680/31023，role 1/300 补齐授权；菜单 ID 冲突时迁移显式失败，避免权限串静默缺失。
  - **一步收款**：新增 `POST /erp/owner-receipt/create-and-post`，外层事务内创建→过账，任一步失败整体回滚；前端新增按钮仅在同时具备 `erp:owner-receipt:create` 与 `erp:owner-receipt:post` 时显示；历史草稿仍可单独过账。
  - **评审修正**：`/summary` 余额改为与 `/page`、`/account-balances` 同口径；分包商付款按供应商解析对方名称；转账/其他收支/一步收款先按 6 位小数归一化再校验金额，杜绝 0 元生效单据；账户余额接口允许 `erp:account:query` 或 `erp:fund-ledger:query`，前端余额加载改为 best-effort，不阻塞账户列表；工资/报销/隐藏付款页的一步付款前置校验改为同时校验 create 与 post，与后端权限一致。
- **备选**：新建账户余额表（否决，双向写入易漂移）；总账落流水表（否决，当前规模无需二次账）；项目筛选影响余额（否决，会让行余额偏离真实账户余额）；一步收款只校验 create 权限（否决，过账权限应独立）。
- **影响**：`V25__erp_fund_ledger.sql`、`erp_fin_account_transfer`、`erp_fin_other_entry`、`ErpFundLedgerServiceImpl`、`ErpFundTransferServiceImpl`、`ErpFundOtherEntryServiceImpl`、`ErpFinOwnerReceiptServiceImpl`、`ErpFundLedgerController`、前端账户/总账/收款页面与 API、`docs/p0b-technical-design.md`、`docs/local-business-finance-plan.md`。
- **状态**：已完成并应用（2026-11-19）。V25 在克隆库完成两次执行、菜单 ID 冲突失败验证后由 Flyway 应用到 `my-workbench`；后端 ERP 模块 424 个测试全绿，前端 typecheck/lint/build 通过；浏览器实测账户开户/期初/转账/其他收支/作废/一步收款/项目筛选，余额与总账期末一致（`校验 一致`）。测试数据已清理。

## D-028 采购/库存/机械/工程/财务联动架构与三阶段细化设计评审修订（2026-11-21）

- **来源**：用户指出项目与劳务管理成型后，采购、工程、机械租赁、库存管理、财务管理之间联动过多需重构对齐，确定“工程是甲方付款依据，其余全部是乙方成本”，给出 5 项核心拍板口径要求分阶段输出细化设计文档；随后结合 V1–V32 源码核验评审，收口库存调用点、退货批次成本、付款负数/跨项目分摊、成本版本化及机械/工程边界硬伤（只出设计，不改代码）。
- **决策**：
  - **两线四账一对象架构**：收入线仅工程月度计量 → 甲方审定 → 应收 → 收款；成本线由材料（B 料采购入库/退货）、机械月结、工资确认、报销审批（含油修）及入成本其他支出构成；四本账严格分责——数量账（`ErpStockLedgerService`）、成本账（`ErpProjectCostService` 新增 `posting_version` 与 `addOffsetCost` 并在 `uk_erp_project_cost_origin` 纳入 `project_id`）、往来账（统一应付视图 + `erp_fin_payment` + 跨项目分摊子表 `erp_fin_payment_item_project` + 应收核销）、资金账（实时汇总不建第二套余额）；业务证据单据（订单/台班/记工/未计量变更返工/草稿）绝不过财务账。
  - **1. 材料成本方案 B、A/B 引用 `WORK` 与边界约束**：
    - A 料（仅数量零成本）及 B 料（可选含合同主材）开放引用合同清单 `WORK` 启用叶子项，穿透改造 `ErpBoqItemServiceImpl` / `ErpStockLedgerServiceImpl` / 出入库 / 退货 / 订单 / 计量消耗全部 **9 处调用点**并统一 `resolveEffectiveStockUnit`（`WORK` 取 `stockUnit` 回退 `unit`），同时对进库存的 `WORK` 项锁定禁删/禁改属性/禁挂子项。
    - 采购退货按**原批次成本**（与 80 流水同源）冲减 `MATERIAL` 成本，退货单金额与原批次成本的差额单列 `PURCHASE_RETURN_DIFF` 记入 `OTHER`，保证数量账估值变动 ≡ 成本账材料冲减额。
    - 成本账收敛为 **6 类有效成本**（`LABOR/MATERIAL/MACHINE/EXPENSE/TAX/OTHER`），明确「一项目一现场仓」隔离边界；项目毛利表将参考指标正名为**「含期末库存参考毛利」**并披露余料边界与已完工未清零预警，返工另设非成本备忘列。
  - **2. 统一付款、跨项目分摊与供应商现金退款（无分包）**：
    - `erp_fin_payment_item` 放行 `PURCHASE_RETURN` 负数抵扣明细，单头总实付维持 `> 0`；新增 **`erp_fin_payment_item_project`** 记录跨项目工资/报销/机械付款分摊（精确或按源单净额占比固化）并标注毛利报表实付口径；`erp_fin_other_entry` 增加 `biz_type/biz_id` 支持供应商现金退赔直接核销退货待退额 `refund_price`；历史 `erp_finance_payment` 回填归属并在毛利表兜底披露「未归属历史付款」。
    - 重构 `ErpProjectCostMapper` 4 处查询并划分双路径：`markPaymentItemFailed` 走 `reactivateCost`（按 `reversal_of IS NOT NULL` 逻辑删反向分录），业务单据反审核后重审保留审计配对、递增 `posting_version`。
    - 全系统业务上**无分包**、**无借支**、**无进度/日报**（阶段边界锁定）。
  - **3. 机械租赁按天台班 + 自有/外租分型 + 按明细过账**：`erp_machine` 增加 `ownership_type`（`LEASED` 外租 / `OWNED` 自有，自有 `supplier_id` 为 `NULL` 且禁录台班与月结）与 `fuel_included`/`repair_included` 防油修双计标记；台班同机同日超 1 天服务端强制 `overtime_confirmed` + 原因留痕；同供应商同月允许按批/分项目多张月结，确认时按 **`erp_machine_settlement_item` 逐条写成本**（`sourceItemId = item.id`，负调整调 `addOffsetCost`）；`ContractTypeEnum` 与 `ErpContractServiceImpl` 同步补齐 `LEASE`。
  - **4. 工程月度计量 4 类合一与正负变更/返工闭环**：`NEW_INSTALL`/`DEMOLITION`/`CHANGE_VISA`/`REWORK` 四类合一，变更签证明细增加 `direction (±1)` 支持核减；仅 `NEW_INSTALL (BOQ)` 累计与锁控主合同 `measured_quantity`；`erp_fin_measurement_item.boq_item_id` 放宽可空并完成全量引用审计，增设 `is_active` 全局防来源单跨月重入及四类汇总 CHECK 约束，定死 `approved_unit_price` `NULL`（取申报价）与 `0`（零价）语义；定额唯一键扩展为 `(code, spec)`；返工单结构化 `supplier_id/team_id/worker_id/deduct_amount` 并与变更单共复用 `erp_fin_attachment`；`SELF`/`SUPPLIER` 不计量、不重复记成本，赔款现金走 `OTHER_ENTRY (REWORK_CLAIM)`。
  - **5. 7 目录菜单重组与阶段 Spike 顺序**：`597` 下重组为 7 个一级目录，保持 `V33–V38`、菜单 `31500–31649`、字典 `747–760`（`3360–3499`，其中 `751` 调整为 `erp_machine_ownership_type`）、前缀 `JX/TB/JXJS/BG/FG/DE`；规定阶段一开工前先完成 **4 项必做技术 Spike**（A/B `WORK` 9 处穿透、退货按批次冲减、付款负数与跨项目分摊、成本版本化双路径）。
- **备选**：保持单 `stockUnit` 校验仅覆盖 `MATERIAL` 或按 `ret.totalPrice` 直接冲材料成本（否决，会在库存与对账层直接报废）；用 `groupProjectId` 冒充 `sourceItemId`（否决，改用 `uk_erp_project_cost_origin` 含 `project_id` + 按明细过账）；按方案 A 消耗时确认材料成本或保留分包/进度模块（否决，与用户 5 项决策冲突）。
- **影响**：四份评审修订设计文档（`docs/erp-domain-architecture-design.md`、`docs/erp-stage1-finance-cost-design.md`、`docs/erp-stage2-machine-lease-design.md`、`docs/erp-stage3-engineering-measurement-design.md`）；阶段一前置 Spike 及后续 `V33–V38` 开发。
- **状态**：**评审修订稿（v1.1，已吸收评审全部意见，待最终确认后按阶段开工；尚未写代码与 SQL）**。

## D-029 报销第三方人员身份链路（2026-12-18）

- **来源**：用户反馈报销有时是第三方人员，需要手写姓名，不能按工人处理；随后发现页面与 MCP 写入都依赖姓名反推身份，同名第三方会被误绑为工人。
- **决策**：
  - 第三方人员继续复用既有 `claimant_type=OTHER` 作为一次性事实快照，不新增第三方人员档案或同步清单；`claimant_id` 必须为空，`claimant_name` 必填。
  - 页面报销表单恢复显式报销人类型：工人 `WORKER`、班组 `TEAM`、员工 `EMPLOYEE`、第三方人员 `OTHER`。前三类按 `claimant_id` 关联档案，只有 `OTHER` 展示手写姓名字段，编辑时保持原类型，不再按姓名推断。
  - `OTHER` 不得随工资发放，也不得冲借支；付款侧继续按 `payee_type=OTHER + payee_name` 生成自由文本收款人。
  - `/erp_write` 的 `REIMBURSE` 白名单恢复 `claimantType`，枚举为 `WORKER/TEAM/EMPLOYEE/OTHER`；显式 `OTHER` 不查询同名工人，显式 `WORKER` 未匹配唯一工人时拒绝而不是静默降级为 `OTHER`。未传类型时保留原“按姓名精确匹配唯一工人，否则 `OTHER`”的兼容行为。
  - 报销左侧树与详情展示报销人类型，同名工人与第三方节点可区分；无迁移、无新表。
- **备选**：新增第三方人员主数据表（否决，第三方多为一次性往来，需求是手写事实而非档案维护）；继续单字段按姓名推断（否决，同名会误绑工人且无法强制第三方）。
- **影响**：`ReimburseTool`、`ErpGatewayTool`、`erp-resources.yml`、前端报销表单/左侧树/详情与应付来源详情、`reimburse/claimant.ts`；新增 `claimant.test.ts` 与 MCP 第三方/同名回归测试。
- **状态**：已完成（2026-12-18）。MCP 定向测试 33 项通过；前端全量单测 756 项、`typecheck`、`build` 通过。

## 待定事项（阶段二/三前需要定）

| 编号 | 事项 | 当前建议 | 阻塞阶段 |
|---|---|---|---|
| P-01 | PG 数据库名与 schema | `my-workbench`，schema `public` | 阶段二；按建议确认（D-007） |
| P-02 | 金额/数量精度 | 金额 `numeric(24,6)`、数量 `numeric(24,6)`；以 ERP 代码中的 BigDecimal 运算为准，阶段三逐列复核 | 阶段三；已按 24,6 落库，逐列复核待后续（D-008） |
| P-03 | 菜单 ID 段（原 workbench） | 官方 **PG** 脚本没有 `/workbench` 根菜单（MySQL 的 22429 在 PG 快照中不存在）；`system_menu` 当前最大 id 12939 → 新菜单从 **30000** 起，`system_role_menu` 从 13000 起 | 阶段三已用 13000+/13200+；D-024 后根 30000 已删除，施工菜单改用 31000+ |
| P-04 | 未启用模块菜单清理方式 | Flyway 种子中把非 system/infra/erp 根菜单置为停用或删除（幂等），不改 yudao 初始化 SQL | 阶段三；已停用 20 个根菜单（D-008） |
| P-05 | 是否保留公开 SQL 中的演示数据 | **不整段保留**：删掉 id ≥ 100 的演示用户（至少去重 `test`，否则租户关闭后登录直接报错），其余 system/infra 演示数据保留 | 阶段二；按建议确认（D-007） |
| P-06 | ERP 单元测试 | 阶段二不拷 `src/test`（mini 缺 test starter 与 3 个 BOM 条目） | 阶段二 |
| P-07 | 唯一约束策略 | 默认只做服务层校验 + 普通索引；确需唯一用部分索引 `WHERE deleted = 0` | 阶段三；12 张单据 no + erp_stock 已落库（D-008） |
| P-08 | 官方 PG 脚本是否纳入版本管理 | 不纳入，只记 SHA；Flyway 从 0 开始 | 阶段二 |
| P-09 | 公开测试夹具 `test_convertor.py` 的定位 | 只作类型/长度交叉印证，**不照抄** | 阶段三；仅作交叉印证（D-008） |
| P-10 | 财务金额单位（元/分） | 建表不受影响；接口与前端必须先统一（建议「元」） | 阶段二；按建议确认（D-007） |
| P-11 | 单号/备注 `varchar` 长度 | `erp_purchase_in` 按夹具取 255/255/1024；其余 32 张表建议沿用但无证据，先标 TODO | 阶段三；purchase_in 已用 255/255/1024，其余用建议值（D-008） |
| P-12 | 明细表 `_item` / `_items` 混用 | 保持源码原样，不改名 | 已定（不作为变更项） |
| P-13 | ERP 菜单的角色授权 | 官方种子中 ERP 子树 0 条 `role_menu`：阶段三给 role 1 补 139 条显式授权，并新建 `erp` 角色给普通用户（否则多用户在 ERP 上不成立） | 阶段三；已授 role 1 与 role 300（D-008） |
| P-14 | 构建用 JDK 17 还是 21 | 装/切 JDK 17；临时可用 `-Dmaven.compiler.release=17` | 阶段二 |
| P-15 | 5 个 ERP 页面缺 `defineOptions` | 先运行时验证 keep-alive，异常再补 | 阶段四 |
| P-16 | Flyway `baseline-version` | `0`（让 V1 执行）；实测不接受则改 `1` 并从 V2 起 | 阶段三；baseline 0 已验证（D-008） |
| P-17 | Node / pnpm 版本 | corepack 固定 `pnpm@11.16.0`，Node 取 `.node-version`（24.16.0） | 阶段二 |

## 附录：阶段一问答原文（2026-11-15）

| 轮次 | 问题 | 你的选择 |
|---|---|---|
| 第 1 轮 Q1 | 前端固定用哪个 app | `apps/web-antd` |
| 第 1 轮 Q2 | ERP v1 覆盖哪些子域 | 全部六块（product / purchase / sale / stock / finance / home+statistics） |
| 第 1 轮 Q3 | 单用户还是多用户；租户与数据权限 | 多用户 + 数据权限；关闭租户 |
| 第 1 轮 Q4 | MySQL / Redis 怎么跑 | 用 PostgreSQL（Docker 已有），Redis 放同一 compose |
| 第 2 轮 Q1 | 数据权限作用范围 | 仅 system 表生效，ERP 全量可见 |
| 第 2 轮 Q2 | 是否接受 Flyway | 接受 |
| 第 2 轮 Q3 | 工作台 v1 范围 | 先只做空白骨架 |
| 第 2 轮 Q4 | Redis 部署方式 | 同一 compose 加 `redis:7` 服务 |
