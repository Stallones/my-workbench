# 本地乙方施工业务 P1a 验收报告（劳务：人钱闭环）

> 日期：2026-11-18
> 范围：V12 劳务 11 张表的 DO/Mapper/Service/Controller/VO/枚举、V16 劳务菜单、前端 6 个页面
> 结论：**P1a 通过**。后端编译与 60 个单元测试、前端类型检查与生产构建、V11-V16 迁移事务验证、独立库 E2E（金用例 + 加密 + 单据事件 + 负向规则）均通过；评审确认的问题已修复并复验。未改 ERP 源码、未改 V1-V10、未改 `application-local.yaml`、未提交 git。后端正确性、前后端契约、数据/权限安全三维度共确认 13 项问题，全部修复。

## 1. 交付内容

### 1.1 后端

- 基础档案
  - 工种 `workbench_work_type`
  - 工人 `workbench_worker`：身份证/银行卡 `EncryptTypeHandler` 加密，`id_card_hash` SHA-256 唯一；列表默认脱敏，明文需 `workbench:worker:sensitive`
  - 班组 `workbench_team`、班组成员 `workbench_team_member`：班组长同步 `leader_worker_id`
  - 工价版本 `workbench_work_rate`：解析优先级 WORKER > TEAM > WORK_TYPE > PROJECT；同优先级取生效日期最新、版本最大
- 记工
  - 记工单/明细 `workbench_work_log` / `workbench_work_log_item`
  - 默认工时 9h、半天 4.5h、请假 0h；金额 = 正常工时×单价 + 加班工时×单价×倍率
  - 确认锁（草稿→已确认）、作废锁（已确认→已作废，且明细未进工资单）、项目删除前检查记工
- 工资
  - 工资单/明细 `workbench_payroll` / `workbench_payroll_item`
  - 按工人 × 项目汇总；`gross = work + reimburse`；`net = gross - tax - loan_offset - deduction`
  - 个税默认不扣；`tax_enabled` 打开后按工人快照口径（SALARY/LABOR）计算，可人工改税额
  - 确认时：FIFO 冲销借支、按明细写 `workbench_project_cost`（LABOR）；作废时反向成本、回滚借支、释放记工明细
- 借支
  - `workbench_fin_loan` / `workbench_fin_loan_offset`
  - 放款状态机、FIFO 冲销、`SELECT ... FOR UPDATE` 行锁、余额不得为负；工人退场前检查未结清借支
- 单据事件
  - `workbench_document_event` 记录记工 CONFIRM/VOID、工资 CREATE/UPDATE/CONFIRM/VOID、借支 PAY
- 错误码段 `1-031-010` ~ `1-031-016`，共 47 个业务错误码

### 1.2 迁移

| 版本 | 文件 | 内容 | 状态 |
|---|---|---|---|
| V12 | `V12__workbench_labor.sql` | 11 张劳务/借支/工资表 + 序列/索引 | 已验证 |
| V16 | `V16__workbench_labor_menus.sql` | 劳务目录 31010、6 个页面、35 个按钮、role 1/300 各 42 条授权 | 已验证 |

### 1.3 前端

- `api/workbench/labor/index.ts`（27 个文件，含 API 与 18 个 Vue 文件）
- 页面：
  - 工人档案（列表/搜索/新增/编辑/删除/导出）
  - 班组（列表/表单/成员管理）
  - 工种与工价（工种列表、工价版本维护）
  - 记工（列表/新增/编辑/删除/确认/作废/明细）
  - 月工资（列表/生成/详情编辑/确认/作废/删除/导出）
  - 借支台账（列表/新增/编辑/删除/放款）
- 按钮权限与 V16 菜单权限一一对应；工资详情编辑受 `workbench:payroll:update` 控制。

## 2. 验收结果

### 2.1 后端编译与测试

```bash
cd backend
mvn -pl yudao-module-workbench -am -DskipTests clean compile
mvn -pl yudao-module-workbench -am test
```

结果：编译 `EXIT 0`；单元测试 **60 个，0 failure，0 error**：

| 测试类 | 数量 | 覆盖 |
|---|---:|---|
| `WorkbenchWorkRateServiceImplTest` | 7 | 工价优先级、生效日期、版本、缺失 |
| `WorkbenchWorkLogServiceImplTest` | 14 | 默认工时、金额、确认/作废锁、更新/删除并发、工种校验、请假工时、项目删除保护 |
| `WorkbenchTaxCalculatorTest` | 10 | SALARY/LABOR 税率档、边界、非负 |
| `WorkbenchPayrollServiceImplTest` | 15 | 汇总、个税开关、并发抢占、确认成本、作废反冲、借支超限、更新/删除并发、NONE 税额、银行卡脱敏 |
| `WorkbenchFinLoanServiceImplTest` | 9 | FIFO 冲销、余额、放款、回滚、删除并发 |
| `WorkbenchWorkerServiceImplTest` | 5 | 脱敏、明文权限、退场借支校验 |

### 2.2 前端

```bash
cd frontend
pnpm -F @vben/web-antd typecheck
pnpm -F @vben/web-antd build
```

结果：类型检查 `EXIT 0`；生产构建 `EXIT 0`。

### 2.3 迁移与种子数据（事务内执行后回滚）

在开发库事务中依次执行 V11→V16，查询后 `ROLLBACK`：

| 指标 | 结果 | 预期 |
|---|---:|---:|
| `workbench_*` 表 | 25 | 25 |
| `workbench_*` 序列 | 25 | 25 |
| 字典类型 ID 700-721 | 22 | 22 |
| 字典数据 ID 3100-3198 | 99 | 99 |
| 成本科目 | 8 | 8 |
| workbench 菜单行 | 62 | 62 |
| role 1/300 授权 | 124 | 124 |

回滚后复查：`workbench_*` 表 0 个、序列 0 个、`flyway_schema_history` 中 V11+ 记录 0 条，无残留。

### 2.4 独立库 E2E

在临时库 `my-workbench-p1a-test`（Flyway 关闭）启动 `48082`，通过真实登录 + HTTP 调用验证：

- 金用例 A1/A2：工价 30 元/h、加班倍率 1.5；4h + 2h → 270；9h + 0 → 270；9h + 1h → 315；记工合计 360。
- 金用例 B5：同一工人同月两个项目各 9h×30 → 工资明细 2 行、合计 540，确认后项目成本 2 行共 540。
- 借支：放款 1000 → 工资确认 FIFO 冲销 200、余额 800（部分冲销）→ 工资作废后余额恢复 1000、成本反向 675。
- 最终项目成本核对：P1 1275→600，P2/P3 各 270。
- 加密：`workbench_worker.id_card`、`workbench_payroll_item.bank_account` 落库非明文；管理员（有 sensitive）API 返回明文。
- 单据事件：WORK_LOG CONFIRM 0→10、PAYROLL CREATE/CONFIRM/VOID、LOAN PAY 0→10。
- 负向：已确认记工不可删/不可作废、有记工的项目不可删、无记工生成工资、工人有借支不可退场、净额不得为负、重复放款拒绝。

### 2.5 启动冒烟

Flyway 关闭、独立端口 `48081` 启动：`Started YudaoServerApplication in 9.171 seconds`，无 Bean 装配错误；验证后关闭，未影响 `48080` 上的原有进程。

### 2.6 保护文件

- ERP 源码、V1-V10、`application-local.yaml` 均未修改。
- 未执行 `git commit`。
- 迁移验证与 E2E 使用事务回滚/独立临时库；开发库复查 `workbench_*` 表 0 个、Flyway V11+ 记录 0 条。

## 3. 代码评审与修复

P1a 完成后进行了三维度独立评审（后端正确性、前后端契约、数据/权限安全），并对抗式复核。确认并修复：

| 问题 | 修复 |
|---|---|
| 班组成员列表缺少 `workerName`，前端显示工人 ID | `TeamMemberRespVO` 增加 `workerName`，Controller 批量关联工人姓名 |
| 成员新增按钮用 `team:update`，后端要求 `team:create` | 前端按钮权限改为 `workbench:team:create` |
| 成员删除按钮用 `team:update`，后端要求 `team:delete` | 前端按钮权限改为 `workbench:team:delete` |
| 工资详情保存按钮未判断 `payroll:update` | 详情页用 `useAccess` 控制编辑控件与保存按钮 |
| 工资导出菜单存在但前端无入口 | 补 `exportPayroll` API 与导出按钮，权限 `workbench:payroll:export` |
| 工资明细向仅有 `payroll:query` 的用户返回明文银行卡 | `PayrollItemRespVO.bankAccount` 默认脱敏；`workbench:worker:sensitive` 才返回明文 |
| 工资单/记工单/借支的 update/delete 未带状态条件，可能并发改到已确认/已放款单据 | 写入改为带 `status` 条件的 update/delete，受影响行数为 0 即拒绝 |
| 记工明细未校验 `workTypeId`，可写入不存在工种 | 非 0 的 `workTypeId` 统一调用 `validateWorkTypeExists` |
| 工资生成与记工作废并发，作废工时仍可被工资单消费 | 工资生成对记工单头 `SELECT ... FOR UPDATE`（按 id 升序）；作废先锁单头再检查明细 |
| 确认记工汇总与并发编辑不一致 | `confirmWorkLog` 先锁单头再汇总明细；编辑/删除保留状态条件写锁 |
| `tax_type=NONE` 工人可被人工写入非零税额 | 工资更新对 NONE 口径强制税额 0，忽略请求中的 `taxAmount` |
| 请假明细可带非零正常/加班工时 | 请假工时必须为 0，否则拒绝 |
| `validateWorkerNoUnique` 方法格式 | 拆行修正 |

修复后复验：60 个单元测试通过；独立库 E2E 验证成员姓名、工资卡快照明文（管理员）、工资导出、非法工种拒绝、请假带工时拒绝、草稿工资单删除、草稿记工单更新/删除、草稿借支删除，均通过。

行锁与状态机修复在重新打包后的独立库上做了最终回归：

- 请假明细带 5h 正常工时：创建被拒绝，错误码 `1031014005`。
- 记工单确认 → 状态 10；作废 → 状态 20（先锁单头路径）。
- 同月已作废记工不进入工资单：生成 2026-06 工资仅 1 条明细、gross 270。
- 工资单确认 → 状态 10；作废 → 状态 30；记工明细 `payrollId` 释放，随后该记工单可正常作废 → 状态 20。

复验后已停止 `48082`、删除临时库 `my-workbench-p1a-test`；开发库复查 `workbench_*` 表 0 个、Flyway V11+ 记录 0 条，`48080` 原有进程未受影响。

## 4. 已知取舍与遗留

| 项 | 现状 | 处理建议 |
|---|---|---|
| 个税口径 | `tax_enabled=false` 时税额 0，但保留工人 `tax_type` 快照，便于草稿内重新勾选后重算；与 plan §4.5 字面“tax_type=NONE”有差异 | 与 V12 列注释及金用例 B4 一致；P2 如接税务申报再统一 |
| 个税税率表 | 简化表硬编码在 `WorkbenchTaxCalculator` | 后续可迁到字典/配置；当前标注“内部测算，以税务申报为准” |
| 个税按明细行 | 按工资明细（工人×项目）计算，未按工人跨项目合并 | 当前与 plan 汇总粒度一致；如需严格月度合并，P2 调整 |
| 工资 `pay` 权限 | V16 注释保留，P1b 付款模块实现 | P1b |
| `worker:sensitive` 授权 | role 1 与 role 300 均授予 | 单人/小团队阶段可接受；多角色时按最小权限收回 role 300 |
| 工资明细银行卡 | 默认按 `worker:sensitive` 脱敏，P1b 付款可走服务端读取 | — |
| 并发编辑 | 工资/记工/借支的 update/delete 已带状态条件；记工确认/作废、工资生成已加行锁串行化 | P2 可评估是否给工资确认/作废也补行锁 |
| 前端工资导出 | 已补入口，仅导出工资单头 | 如需明细导出，P1b 增加 |
| 临时测试库 | `my-workbench-p1a-test`、`48082` 已停止/清理（见验收记录） | — |
| 新库 Flyway V9 | 官方种子在全新库上按精确行数校验字典，V9 可能因种子差异失败（本批用临时 dummy 字典行绕过，未改 V1-V10） | 后续新库联调沿用“补 dummy 行”或单独处理 V9；不要修改已应用迁移 |

## 5. 下一批：P1b 财务闭环

- V13 报销/付款/账户期初 6 张表。
- 报销（含车船杂费、随工资发放、审批写成本）。
- 付款（ERP 采购付款复用；workbench 付款过账、幂等、失败重发）。
- 资金台账只读汇总（ERP 收付款 + workbench 付款）。
- 项目成本/成本科目页面、V17 财务菜单。
- 单元测试 + E2E：报销进工资、付款部分付、过账幂等、资金台账对账。
