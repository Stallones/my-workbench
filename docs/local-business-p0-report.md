# 本地乙方施工业务 P0-A 验收报告

> 日期：2026-11-18
> 范围：P0 底座（项目/合同/成员/项目仓/ERP 单据关联/单据事件/成本科目/项目成本）+ 为后续批次补齐 V12/V13 表结构
> 结论：**P0-A 通过**。编译、前端类型检查、V11-V15 迁移语法与种子数据、Spring Boot 启动冒烟均通过；未改 ERP 源码、未改 V1-V10、未改 `application-local.yaml`、未提交 git、未向开发库持久化写入。

## 1. 交付内容

### 1.1 后端

- 新模块 `yudao-module-workbench`，包 `cn.iocoder.yudao.module.workbench`，错误码段 `1-031`。
- 项目域 8 张表（V11）：
  - `workbench_project`
  - `workbench_contract`
  - `workbench_project_member`
  - `workbench_project_warehouse`
  - `workbench_project_erp_doc`
  - `workbench_document_event`
  - `workbench_fin_cost_code`
  - `workbench_project_cost`
- 项目/合同 CRUD、分页、精简列表、导出；成员/项目仓/ERP 单据关联/成本科目/项目成本支撑接口。
- `WorkbenchErpAdapter`：客户、供应商、仓库、账户的只读访问；客户/供应商支持批量 Map，避免列表 N+1。
- 合同按项目列表接口：`GET /workbench/contract/list-by-project-id?projectId=`。
- 显示字段补齐：
  - 项目：`customerName`、`managerUserName`。
  - 合同：`projectName`、`partyName`、`parentContractNo`。
  - 项目成员：`userName`。
  - 项目仓：`warehouseName`。
- 数据保护：
  - 有合同的项目不能删除。
  - 有子合同的合同不能删除。
  - 有子合同时不能变更合同所属项目。
  - 项目成员创建时校验系统用户存在。

### 1.2 迁移

| 版本 | 文件 | 内容 | 状态 |
|---|---|---|---|
| V11 | `V11__workbench_project_core.sql` | 8 张项目/成本表 | 已验证 |
| V12 | `V12__workbench_labor.sql` | 11 张劳务/借支/工资表 | 已验证，按 plan §2.4 逐字一致 |
| V13 | `V13__workbench_finance.sql` | 6 张报销/付款/账户期初表 | 已验证，按 plan §2.5 逐字一致 |
| V14 | `V14__workbench_dict_and_cost_code.sql` | 22 个字典类型、99 条字典数据、8 个成本科目 | 已验证 |
| V15 | `V15__workbench_project_menus.sql` | 项目管理目录/页面、18 个按钮、role 1/300 各 20 条授权 | 已验证 |

> V12/V13 虽属 P1a/P1b 表，但提前落地是为了解决 Flyway `out-of-order=false` 的顺序阻塞：迁移目录现为 V11→V15 连续，后续不会再出现低版本迁移被拒绝的问题。本批只建表，不写对应 Java DO。

### 1.3 前端

- `apps/web-antd/src/api/workbench/project/index.ts`
- `apps/web-antd/src/views/workbench/project/**`
  - 项目台账（列表/搜索/新增/编辑/删除/详情/导出）
  - 项目详情页签：合同、成员、项目仓、ERP 单据关联
  - 合同表单支持业主/补充/采购/分包、父合同、质保金比例、预付款比例、发票要求

## 2. 验收结果

### 2.1 后端编译

```bash
cd backend
mvn -pl yudao-module-workbench -am -DskipTests clean compile
```

结果：`BUILD SUCCESS`，18 个模块全部 SUCCESS，workbench 编译 73 个源文件，0 ERROR。

### 2.2 前端类型检查

```bash
cd frontend
pnpm -F @vben/web-antd typecheck
```

结果：退出码 0。

### 2.3 迁移与种子数据（事务内验证后回滚）

在开发库事务中依次执行 V11→V15，查询后 `ROLLBACK`：

| 指标 | 结果 | 预期 |
|---|---:|---:|
| `workbench_*` 表 | 25 | 25 |
| `workbench_*` 序列 | 25 | 25 |
| 字典类型 ID 700-721 | 22 | 22 |
| 字典数据 ID 3100-3198 | 99 | 99 |
| 成本科目 | 8 | 8 |
| workbench 菜单（31000/31001/31100-31117） | 20 | 20 |
| role 1/300 授权（14000-14039） | 40 | 40 |
| 项目台账页面组件 | 1 条 `workbench/project/index` | 1 |

回滚后复查：`workbench_*` 表 0 个、序列 0 个、`flyway_schema_history` 中 V11+ 记录 0 条，无残留。

### 2.4 Spring Boot 启动冒烟

```bash
export DB_PASSWORD="$(docker inspect postgresql \
  --format '{{range .Config.Env}}{{println .}}{{end}}' | sed -n 's/^POSTGRES_PASSWORD=//p')"
java -jar yudao-server/target/yudao-server.jar \
  --spring.profiles.active=local \
  --spring.flyway.enabled=false \
  --server.port=48081
```

结果：`Started YudaoServerApplication in 9.146 seconds`，Tomcat 监听 48081，无 Bean 装配错误；验证后由 `timeout` 关闭，未留下进程。开发库 48080 上原有进程未受影响。

### 2.5 保护文件检查

- ERP 源码：`git status` 无 ERP 文件变更。
- V1-V10：10 个文件 SHA-256 与本批开始前一致。
- `application-local.yaml`：SHA-256 与本批开始前一致（该文件在本批之前已有本地修改，本批未触碰）。
- 前端：仅新增 `api/workbench/project/` 与 `views/workbench/project/`。
- 未执行 `git commit`。

## 3. 已知取舍与遗留

| 项 | 现状 | 处理建议 |
|---|---|---|
| 项目 `contractAmount` | 项目主数据手工字段，未按合同自动汇总 | 如需要，P1b 或 P2 做合同金额汇总/重算 |
| 分包链 2 层 | 合同表已留 `parentContractId`，当前只校验父合同同项目，未禁止“分包再挂分包” | P5 分包结算/发票时补 2 层约束与环检测 |
| 项目成员/项目仓无 update | 前端只提供新增/删除；API 保留未使用的 update 函数 | P1 需要时补 update 或删除死代码 |
| 项目仓名称 | 按行调用 ERP `getWarehouse`，大分页时 N+1 | 后续可给 Adapter 补 `getWarehouseMap` |
| 成本科目/项目成本菜单 | 接口已存在，V15 只启用项目菜单 | P1b 的 V17 补财务菜单 |
| 单元测试 | 本批以编译/类型检查/迁移事务/启动冒烟验收 | P1a 的计算逻辑（工价、记工、工资、借支）补单元测试 |
| 开发库迁移 | 尚未持久化执行 V11-V15 | 演示/联调前执行一次 Flyway，并做登录后的菜单/页面冒烟 |

## 4. 下一批：P1a 劳务

范围：

- V12 已就绪，补 11 张表的 DO/Mapper/Service/Controller/VO/枚举。
- 工种、工人（身份证/银行卡加密 + 脱敏权限）、班组、班组成员、工价版本。
- 记工单/明细（工价解析、金额快照、确认锁、作废锁）。
- 月工资单/明细（按工人×项目汇总、个税可选、借支冲销、成本写入）。
- 借支/借款与冲销（余额不为负、并发锁）。
- V16 劳务菜单（目录 31010、页面 31011-31016）。工人车船杂费页面归 P1b 报销实现。
- 单元测试：金用例 A1-A3、B4-B6。

## 5. P1a 进展

P1a 劳务（工人/班组/工种/工价/记工/工资/借支）已完成并通过验收，详见 `docs/local-business-p1a-report.md`。

## 6. P1b 进展

P1b 财务闭环（报销、付款、资金台账、成本科目/项目成本、V17 财务菜单）已完成并通过验收，详见 `docs/local-business-p1b-report.md`。P1 阶段“人钱闭环”至此闭环；P2 未启动。
