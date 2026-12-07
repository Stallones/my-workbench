# 阶段五执行计划（2026-11-16）

> 依据：`docs/plan.md §3.4` 与 `§6`（六组验收命令）；用户 2026-11-16 指示「继续阶段五」。
> 目标：按 §6 六组逐组执行，记录每条命令的输出与失败项；失败项回退对应阶段修复后重跑。**阶段五不新增业务功能**。
> 治理口径：项目没有 `docs/mgmt/`，也不是 git 仓库（`git status` 报 `not a git repository`），因此 `phase-governance` 的受管批次/提交锚不适用；沿用本项目已有的 `docs/phaseN-plan.md` + `docs/phaseN-report.md` + 独立评审模式。验收锚改为：记录关键文件 SHA256、Flyway 历史、数据库计数与服务进程。

## 1. 前置与环境

| 项 | 当前值 |
|---|---|
| 后端 | `http://127.0.0.1:48080`，从本轮重新构建的 `yudao-server.jar` 启动 |
| 前端 | `http://127.0.0.1:5666`（Vite dev） |
| 数据库 | `postgresql`，库 `my-workbench`，PG 16.15 |
| Redis | `redis`，`127.0.0.1:6379` |
| 账号 | `admin/admin123`；本地关闭验证码 |
| 阶段三遗留夹具 | 1 单位、1 分类、1 仓库、1 账户、1 产品「测试产品」、1 供应商、1 采购订单、1 入库、1 库存、1 流水（阶段三报告 §2.5 明确保留，阶段五**不删除**） |

## 2. 六组验收与执行方式

| 组 | 对应 §6 | 执行方式 | 证据 |
|---|---|---|---|
| G1 | §6.1 版本冻结与构建 | 停掉旧后端 → 全量 `mvn clean package` + ERP 模块构建 → 用新 jar 重启；最终以显式 `release 17` 重建并复跑 G4–G6 | `/tmp/phase5/g1-*.log`、`final-restart.log` |
| G2 | §6.2 数据库 / Flyway / 33 表 33 序列 | 主库只读核对；另建 scratch 库 `my-workbench-accept` 完整重放「官方基线 → 应用启动 → Flyway 0→5（执行中因 V6 修复实际到 0→6）→ 重启幂等」，完成后删库 | `/tmp/phase5/g2-*.log` |
| G3 | §6.3 登录 / 租户 / 数据权限 / 多用户 | 主库 + 运行时；临时角色/用户验证 system 表 `data_scope` 过滤与 ERP 全量可见，完成后清理 | `/tmp/phase5/g3-*.log` |
| G4 | §6.4 ERP 五域冒烟 | `/tmp/phase5/smoke.sh`，使用唯一夹具名，只清理本脚本创建的 ID；V6 后与最终 release-17 jar 上各复跑一次 | `/tmp/phase5/g4-smoke*.log`、`g4-post-cleanup*.log` |
| G5 | §6.5 菜单 / 前端 / 工作台 | 主库只读 + `pnpm build:antd` / `check:type` + Playwright 真实登录 | `/tmp/phase5/g5-*.log` |
| G6 | §6.6 范围 / 本地改动 / 回归 | 静态核对 + 登录与分页回归 | `/tmp/phase5/g6-*.log` |

## 3. 与 §6 命令的必要适配（先声明，不视为放水）

1. **§6.2 的 `DROP DATABASE my-workbench` 不在主库执行。** 该步骤标注「建库（首次）」，主库已有阶段三/四数据与 Flyway 历史；直接重建会销毁验收对象。改为在 scratch 库完整执行同一流程，主库只做计数与幂等核对。这是「可重复建库」的更强证据，且不破坏主库。
2. **§6.4 使用唯一夹具名**（前缀 `P5-`），因为阶段三明确保留了同名冒烟夹具（单位「个」已被产品引用，重建会命中 `PRODUCT_UNIT_NAME_DUPLICATE`）。链路、接口、断言与 §6.4 一致；清理只按本脚本返回的 ID 删除。
3. **§6.4 财务付款单链路仍按计划标 TODO**：`plan.md §4.5` 明确「统一前财务付款/收款链路不纳入正式验收数据」，本次只跑结算账户 CRUD，与 §6.4 通过标准一致。
4. **§6.5 工作台菜单预期可能从 2 行变 1 行**：若真实浏览器访问 `/workbench` 仍出现空白布局与 `Component view not found`，按 §3.4「失败项回退对应阶段」回到阶段四，以新迁移 V6 改为单页菜单后重跑 G5；原「2 行」判据由阶段五报告与 D-010 记录取代。
5. **§6.6 第 4 步的期望文案已过时**：`local-changes.md` 的状态会随阶段更新（计划编写时为「阶段四已完成」），不是阶段一的「无任何改动」；以「与实际改动一致」为准。
6. **HTTP 状态与业务码分开记录**：yudao 参数校验返回 HTTP 200 + body `code=400`；报告中同时记录 `http=` 与 `code=`。

## 4. 通过标准

- G1：两条 Maven 构建 `BUILD SUCCESS`；版本仍为 `2026.10-SNAPSHOT / 17 / 3.5.15`；前端 `build:antd`、`check:type` 退出码 0；Node/pnpm 满足要求。
- G2：33 表、33 序列、`erp_*` 表 0 个 `tenant_id`、165 个审计列；Flyway 版本 0–6 全 `success=t`；scratch 库从零重放成功；重启 `up to date`。
- G3：无 `tenant-id` 登录成功；权限信息可取；`test` 重名 0/1；受限角色在 `system_users` 查询中看到的数据范围小于 admin；ERP 查询无 `dept_id`；无租户 Bean/Filter；第二个账号可登录且负向 system 接口 403。
- G4：五域每步 `code=0`；stock 审核后 `count` 正确；清理后无残留；财务账户 CRUD 成功。
- G5：ERP 菜单 139（6/22/111）；非核心根菜单停用；22 个 component 无 MISSING；工作台页面文件与 `defineOptions` 正确；真实浏览器 `/workbench` 可渲染工作台内容、无 404 fallback、无 `route component is invalid`；构建/类型通过。
- G6：仅 system/infra/erp；前端只用 web-antd；`local-changes.md` 与实际一致；登录、system 用户分页、ERP 产品分页 `code=0`。

> 执行偏差：G4 的 V6 复跑由受控 SQL 达到 active 计数基线；最终 release-17 复跑留下 1 条 0 数量库存行与 2 条库存流水，严格「清理后无残留」未满足。详见 `docs/phase5-report.md §5.2/§8.3`；用户已于 2026-11-16 确认接受该残留并关闭阶段五。

## 5. 失败路由

| 失败现象 | 回退阶段 | 处理 |
|---|---|---|
| 版本升级 / 构建失败 | 阶段二/四 | 修 POM 或环境后重跑 G1 |
| Flyway 计数/幂等失败 | 阶段三 | 不改已应用迁移；新增 V6 修复并重跑 G2 |
| 登录 / 租户 / 数据权限失败 | 阶段二/三 | 先查配置与缓存，再决定是否回退 |
| ERP 五域冒烟失败 | 阶段三/四 | 记录失败接口与业务码，回退对应 Service/VO 后重跑 G4 |
| 菜单 / 工作台失败 | 阶段三/四 | 新增迁移修复（V6+），重跑 G5 |
| 范围 / 回归失败 | 对应阶段 | 修正 POM/配置/文档后重跑 G6 |

## 6. 回滚

- 主库：不执行销毁性操作；验收期间新增的临时角色/用户/ERP 夹具按脚本清理，最后核对计数回到验收前。
- scratch 库：验收结束 `DROP DATABASE "my-workbench-accept"`；如失败保留并记录。
- 代码：本次追加了 V6（验收修复），按 `docs/phase5-report.md §9` 删除迁移并本地删除 `flyway_schema_history` 对应行；不改已应用 V1–V5。
- 后端：阶段五前 jar 仅记录 SHA256，未保留副本；回滚需从阶段五前源码重建，详见 `docs/phase5-report.md §9`。

## 7. 独立评审

六组证据收齐后，另派独立 subagent（不参与本轮执行）复核：命令与 §6 的对应关系、读数是否被截断/伪造、失败项是否真的回退重跑、清理后是否有残留。评审结论写入 `docs/phase5-report.md §独立评审`；不通过则按失败路由重跑，不直接关阶段。
