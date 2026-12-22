# AGENTS.md

## 事实来源与工作边界

- 实现以源码和 `backend/yudao-server/src/main/resources/db/migration/` 最新 Flyway 迁移为准；架构决策查 `docs/decision-log.md`，环境与备份运维查 `docs/runbook-local.md`、`docs/runbook-prod.md`、`docs/runbook-backup.md`。
- `_ref/` 只读，`.local/` 含本机运行态与密钥（禁提交）。
- **PROD-1**：未经用户明确授权，不修改或重启生产基础设施、不执行生产发布/迁移脚本、不连接或写入生产数据库；按 `docs/runbook-prod.md` 默认只操作业务容器。
- 优先扩展已有领域所有者与契约，不新增重复数据源、URL 规则或同步清单。

## 需人工判断的不变量

机械约束由 `RepositoryInvariantsTest`、`ErpResourceCatalogSyncTest`、`prod-origin-invariant.test.ts` 与 `deploy/backup-runner/tests` 守卫；以下仍需人工判断：

| ID | 触发场景 | 必须保持 |
| :--- | :--- | :--- |
| FIN-1 | 新增或修改财务汇总、报表 | 有效分录与反冲必须与 `erp_project_cost` 台账保持同一口径，不从来源单据重推金额 |
| DB-1 | 修改查询、锁或写入事务 | 数据库约束是最终权威；多行加锁按稳定主键排序并在同一入口领取相关行（PostgreSQL 行为需跑 `ErpP0PostgresIntegrationTest`） |
| MCP-1 | 修改 MCP 工具、权限或安全过滤 | 写操作保留权限、确认/幂等与审计语义；外部 `/mcp` 按连接层 `remoteAddr` 与 Bearer key 校验并覆盖异步派发 |
| API-1 | 修改前后端业务契约 | 后端 DTO、字段语义、空集合含义与前端调用在同一变更内对齐，不用静默降级绕过后端约束 |

## 完成前验证

先跑离改动最近的测试，再扩展范围；不要用 `deploy/scripts/prod-deploy.sh` 代替验证（该脚本跳过测试与 lint）。

```bash
# 后端（模块可换 yudao-module-agent / yudao-module-mcp / yudao-module-infra）
cd backend && mvn -pl yudao-module-erp -am test

# PostgreSQL 集成测试（未传密码会跳过；不可把跳过报为通过）
cd backend && IT_DB_PASSWORD='...' mvn -pl yudao-module-erp -am \
  -Dtest=ErpP0PostgresIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test

# 备份 Runner
python3 -m unittest discover -s deploy/backup-runner/tests

# 前端
cd frontend && pnpm -F @vben/web-antd typecheck
cd frontend && pnpm -F @vben/web-antd build
cd frontend && pnpm test:unit
```
