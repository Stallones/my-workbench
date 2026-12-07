# 劳务管理打磨（工价/签到）实现口径

日期：2026-11-19
范围：工人档案、工种、记工/签到、班组退业务流。P2 财务不改。

## 1. 已确认口径

1. **工价按日**：工种维护「默认日工价」，工人档案可覆盖为个人默认日工价；二者都为空的工人不能签到。
2. **9 小时标准日**：
   - 小时单价 = 日工价 ÷ 9（6 位小数 HALF_UP）
   - 正常工资 = 小时单价 × 正常工时
   - 加班费 = 小时单价 × 加班时间 × 加班倍率（默认 1.0）
   - 当日合计 = 正常工资 + 加班费
   - 请假：工价/加班费/合计均为 0
3. **弱关联**：工种只用于带出默认日工价和展示；改工种不自动改已有工人默认工价，工人档案保存的工价为准，未填时运行时回退工种默认。
4. **工人档案主子表**：工人列表「查看」打开详情抽屉；上半工人信息只读，下半「记工记录」子表：日期、项目、工价、工时、加班时间、加班费、当日合计、状态；草稿记录可改当日工价。
5. **每日签到**：记工日页面改造为签到；选项目/日期/天气，勾选工人，一键生成记工记录；默认出勤 FULL、正常工时 9、加班 0、日工价取该工人有效默认日工价。已生成的工人显示已勾选，不重复生成。
6. **班组退业务流**：班组菜单/主数据保留；工人不再关联默认班组，记工单/明细不再要求或使用班组；工价版本不再参与记工计算，工价页面退役，历史数据保留。
7. **记录内改价**：只影响当天记录，不回写工人默认工价；日志确认后不可改；已进工资单不可改。

## 2. 数据库迁移 V21

新增 `backend/yudao-server/src/main/resources/db/migration/V21__workbench_labor_daily_wage.sql`：

```sql
ALTER TABLE workbench_work_type ADD COLUMN IF NOT EXISTS default_daily_wage numeric(24,6) NOT NULL DEFAULT 0;
ALTER TABLE workbench_worker ADD COLUMN IF NOT EXISTS default_daily_wage numeric(24,6) NULL;
ALTER TABLE workbench_work_log ALTER COLUMN team_id DROP NOT NULL;
ALTER TABLE workbench_work_log_item ALTER COLUMN team_id DROP NOT NULL;
ALTER TABLE workbench_work_log_item ADD COLUMN IF NOT EXISTS daily_wage numeric(24,6) NOT NULL DEFAULT 0;
ALTER TABLE workbench_work_log_item ADD COLUMN IF NOT EXISTS overtime_pay numeric(24,6) NOT NULL DEFAULT 0;
```

- 历史明细回填：`daily_wage = unit_price * 9`、`overtime_pay = overtime_hours * unit_price * overtime_multiplier`（只在 0 值时）。
- 新唯一索引：`CREATE UNIQUE INDEX IF NOT EXISTS uk_workbench_work_log_project_date_no_team ON workbench_work_log (project_id, work_date) WHERE deleted = 0 AND team_id IS NULL;`
- 菜单：31013 名称改「工种管理」；31014 名称改「每日签到」；删除工价按钮菜单 31132-31135 及其 `system_role_menu` 授权。
- 迁移可重复执行（使用 IF NOT EXISTS / 条件 UPDATE / DELETE 前先删授权）。

## 3. 后端接口与字段

### 3.1 工种

- `WorkbenchWorkTypeDO` 增加 `defaultDailyWage`。
- Save/Resp/Simple VO 增加 `defaultDailyWage`；保存校验 >= 0。
- 前端工种列表/表单展示与编辑默认日工价。

### 3.2 工人

- `WorkbenchWorkerDO` 增加 `defaultDailyWage`（可空）。
- SaveReqVO 增加 `defaultDailyWage`；删除 `defaultTeamId`（DO 字段保留，不再读写）。
- RespVO 增加 `defaultDailyWage`、`effectiveDailyWage`（worker 默认优先，否则工种默认）、`workTypeDefaultDailyWage`；删除 defaultTeam 字段展示。
- SimpleRespVO 增加 `workTypeName`、`defaultDailyWage`、`effectiveDailyWage`。
- 工作日志解析工价时以 worker.defaultDailyWage ?? workType.defaultDailyWage 为准。

### 3.3 记工/签到

**修改现有接口：**

- `WorkLogSaveReqVO` 删除 `teamId`；服务端新建/更新时 `teamId = null`。
- `WorkLogPageReqVO` 删除 `teamId`。
- `WorkLogItemSaveReqVO` 增加 `dailyWage`、`overtimeMultiplier`（可空；空则取默认/1.0）。
- `WorkLogItemRespVO` 增加 `dailyWage`、`overtimePay`、`logNo`、`logStatus`、`projectName`。
- `WorkLogRespVO` 删除 team 字段展示（DO 保留）。
- 现有 create/update 仍可用，但不再解析工价版本；工价取请求值或工人/工种默认。
- 记工唯一：项目 + 日期 + `team_id IS NULL`。

**新增接口（权限沿用 workbench:work-log:query/update）：**

1. `GET /workbench/work-log/check-in-candidates?projectId=&workDate=`
   - 返回在职工人（status=0）列表：workerId、workerNo、workerName、workTypeId、workTypeName、dailyWage（已签到取记录工价，否则有效默认）、checked、itemId、attendanceType、normalHours、overtimeHours、overtimePay、amount。
2. `POST /workbench/work-log/check-in`
   - Body：`{projectId, workDate, weather?, workerIds: []}`。
   - 校验项目、日期、工人非空；工人存在且在职。
   - 找到/创建项目+日期（team=null）草稿单；已确认/已作废则报错。
   - 已存在的工人跳过；新工人生成 FULL/9h/0 加班/默认日工价记录。
   - 返回 `{logId, createdCount, skippedCount}`。
3. `GET /workbench/work-log/item/page?workerId=&pageNo=&pageSize=`
   - 返回该工人记工明细分页，按日期倒序；带 logNo/logStatus/projectName。
4. `PUT /workbench/work-log/item/update`
   - Body：`{id, dailyWage, attendanceType, normalHours, overtimeHours, overtimeMultiplier, remark}`。
   - 仅草稿单、未进工资单可改；重算小时单价、加班费、合计，并回写单头 totalAmount。

**错误码新增：**

- `WORK_TYPE_DAILY_WAGE_INVALID`（1_031_010_003）
- `WORKER_DAILY_WAGE_INVALID`（1_031_011_007）
- `WORK_LOG_ITEM_DAILY_WAGE_INVALID`（1_031_014_012）
- `WORK_LOG_CHECK_IN_WORKER_EMPTY`（1_031_014_013）
- `WORK_LOG_CHECK_IN_FAIL_STATUS`（1_031_014_014）
- `WORK_LOG_ITEM_UPDATE_FAIL_PAYROLL`（1_031_014_015）
- `WORK_LOG_ITEM_NOT_EXISTS`（1_031_014_016）

## 4. 前端

- **工种页**：去掉「工价」Tab 和工价版本表单；标题「工种管理」；列表/表单增加「默认日工价（元/天）」。
- **工人页**：
  - 表单删除默认班组；增加「默认日工价」输入；选择工种时自动带出该工种默认日工价（可改）。
  - 列表增加「默认日工价」列；新增「查看」动作。
  - 新详情抽屉：只读工人信息 + 记工记录子表（日期/项目/工价/工时/加班时间/加班费/当日合计/状态），草稿行可「改价」。
- **记工页（菜单改名每日签到）**：
  - 顶部签到区：项目、日期、天气；工人勾选表（姓名/工种/默认日工价/已签到）；全选/清空；生成记工记录。
  - 已签到工人回显勾选并显示当日工价，不能重复生成。
  - 下方保留记工单列表（去掉班组搜索/列）。
  - 新建/编辑记工弹窗去掉班组；明细列增加「日工价（可改）」「加班费」「当日合计」，选工人自动带出默认日工价。
  - 详情弹窗去掉班组，增加日工价/加班费/合计。
- **工资页**：生成范围去掉「班组」选项（后端可保留兼容）；其余不动。

## 5. 验收

- 后端 `Workbench*Test` 全绿；新增签到、日工价回退、改价重算、越权/状态校验测试。
- 前端 `typecheck` + `build` EXIT 0。
- 独立库应用 V21 成功，列/索引/菜单核对；不得在开发库 `my-workbench` 执行。
- E2E：工种默认 350、工人 A 无覆盖→350、工人 B 覆盖 400；签到生成 2 条；A 改 380+加班 1h→加班费 42.222222、合计 422.222222；重复签到跳过；确认后签到报错；工资单取改后金额。
- 约束：不改 ERP/V1-V10、不改 application-local.yaml、不 commit、不启动 48080、不杀 48080、不写 DB 密码到磁盘。
