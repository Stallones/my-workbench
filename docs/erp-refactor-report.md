# ERP 单域重构报告（D-024）

> 2026-11-19；状态：已完成并合入主线
> 计划：`docs/erp-refactor-plan.md`；决策：`docs/decision-log.md` D-024
> 主线：backend `master-jdk17` @ `efe38cf`；frontend `master` @ `9ccc953`
> 范围：`yudao-module-workbench` 整体并入 `yudao-module-erp`，表/序列/接口/权限/字典/前端统一 `erp_` 前缀

## 1. 结果总览

| 项 | 结果 |
|---|---|
| Maven 模块 | `yudao-module-workbench` 已删除；`backend/pom.xml`、`yudao-server/pom.xml` 不再引用 |
| 后端代码 | 334 个 main + 24 个 test Java 文件迁入 `cn.iocoder.yudao.module.erp.construction` |
| 后端编译 | `yudao-server` clean package 通过（JDK 21，release 17） |
| 后端单测 | 24 个测试类 / 390 个用例，0 失败 0 错误 |
| 前端 | `views/workbench` → `views/erp/construction`；`api/workbench` → `api/erp/construction` |
| 前端校验 | `typecheck` 通过；目标目录 ESLint 0 错误；`build` 通过 |
| Flyway | 全新库 V1–V23 全部成功，共 24 条历史（含 baseline 0） |
| 数据库 | `erp_` 表 71 张、序列 71 个（33 核心 + 38 施工）；`workbench_` 表/序列 0 |
| 菜单 | 总菜单 464；施工菜单 140（含按钮），全部挂 ERP 根 597 子树；无重复 id/path |
| 授权 | `system_role_menu` 993；施工菜单 role 1 / role 300 各 140 条 |
| 字典 | `system_dict_type` 67、`system_dict_data` 291；前端使用的 38 个 `erp_*` 字典类型全部存在 |
| 登录/接口 | admin 登录成功；项目/工人/付款/甲方收款/资金台账/成本科目/权限信息 7 个接口均 `code=0` |
| 编号器 | 新建项目返回 `XM20261119000001`，`ErpNoRedisDAO` 合并后前缀正常 |

## 2. 命名落地

- 包：`cn.iocoder.yudao.module.erp.construction.*`；类名前缀 `Workbench*` → `Erp*`。
- 表/序列/索引/约束：38 张施工表及配套序列、154 个索引、38 个约束全部 `erp_*`，无重名。
- 接口：`/erp/*`；权限：`erp:*`；字典：`erp_*`。
- 前端组件名：`ErpConstruction*`；`views/erp/construction/**` 共 22 个页面组件，与迁移中的 22 个 `component_name` 完全一致。
- 前端字典常量：`WORKBENCH_DICT` / `WORKBENCH_LABOR_DICT` / `WORKBENCH_FINANCE_DICT` / `WORKBENCH_OWNER_DICT` 分别改为 `ERP_PROJECT_DICT` / `ERP_LABOR_DICT` / `ERP_FINANCE_DICT` / `ERP_OWNER_DICT`，源码中不再有 `workbench` 字样。
- 菜单：删除工作台根 30000；施工目录挂在 597 下的 31000（项目）/31010（劳务）/31020（项目财务）/31030、31040（甲方财务）；31020 path 改为 `project-finance`。
- 首页：`defaultHomePath` 与 dashboard 重定向改为 `/erp/home`。

## 3. 迁移调整

- V4 原 `workbench_skeleton` 退役为仅注释的 `V4__erp_app_skeleton.sql`。
- V6 保留销售订单四列修复，删除工作台菜单改造段。
- V10 启用根从 `(1,2,597,30000)` 改为 `(1,2,597)`。
- V11–V23 原地改写为 `erp_` 并重命名（`V11__erp_project_core` … `V23__erp_work_log_detail_menu`）。
- V9 计数修正：全新官方种子为 344 类型 / 1557 数据，删除 317/1430；旧读数 345/1558 多出的是本机 E2E 软删字典 `e2e_dict_1116`（type id=353、data id=1635），不属于种子。

## 4. 验证记录

- 后端：`mvn -pl yudao-module-erp -am test` → 390 tests / 0 failures / 0 errors。
- 前端：`pnpm -F @vben/web-antd typecheck`、目标目录 `eslint`、`pnpm -F @vben/web-antd build` 均通过。
- 数据库：备份旧库到 `.local/erp-refactor-backup-20261119/my-workbench-before-erp-refactor.sql.gz` 后重建；官方 PG + quartz 种子导入成功；Flyway 从 baseline 0 跑到 V23。
- 数据一致性：无重复菜单 id / 无重复同级 path / 无施工菜单孤儿授权；现存 48 条孤儿授权、17 组重复 `(role_id, menu_id)` 与 1 条孤儿角色授权均来自官方种子，与施工菜单无关。
- 页面 API 冒烟：`/erp/project/page`、`/erp/worker/page`、`/erp/payment/page`、`/erp/owner-receipt/page`、`/erp/fund-ledger/summary`、`/erp/cost-code/simple-list`、`/system/auth/get-permission-info` 全部 HTTP 200 且 `code=0`。

## 5. 已知事项

- `my-workbench-demo` 仍停留在旧库状态（38 张 `workbench_` 表、Flyway V10），且以 `--spring.flyway.enabled=false` 运行；本次不迁移，后续需要时删除重建。
- 48080 端口上的旧服务进程（PID 87949，启动参数含 `--spring.flyway.enabled=false`）未终止（权限限制）；本次验收使用 48081。旧进程加载的是重构前代码、连接的是已重建的同名库，继续使用会访问不到 `workbench_*` 表。前端 dev 代理默认指向 48080，因此需手工结束该进程后按 runbook 重启新 jar，或用 `VITE_PROXY_TARGET=http://127.0.0.1:48081 pnpm dev:antd` 临时指向验收实例。
- `application-local.yaml` 的库名仍为 `my-workbench`，属于项目名而非模块前缀，保留。
- `backend/sql/**/ruoyi-vue-pro.sql` 中的 PMS「工作台」菜单为上游种子，与本项目工作台无关，保留。
- 前端构建仍有单 chunk > 2 MB 的既有警告，不影响产物。
- 库存管理设计稿 v2.1 已完成（D-026，`docs/erp-inventory-design.md`）：BOQ 单维、工程量驱动、产品/销售退出，迁移从 V26 起；v2.1 经代码级评审补齐单一库存写入口、`posting_version` 幂等、批次作废语义、成本分摊、对账必交付与旧接口硬下线；尚未写代码，不再引入第二前缀。

## 6. 回滚

- 代码/迁移/前端原件：`.local/erp-refactor-backup-20261119/`。
- 数据库：删除 `my-workbench`，按 `docs/runbook-local.md` 重导官方种子并启动 Flyway；旧库逻辑备份见上。
