# AGENTS.md

## 事实来源与边界

- 实现以源码和 `backend/yudao-server/src/main/resources/db/migration/` 最新 Flyway 迁移为准；有效决策查 `docs/decision-log.md`，运维查 `docs/runbook-{local,prod,backup}.md`。
- `_ref/` 只读；`.local/` 含运行态与密钥（禁提交）。
- **PROD-1**：未经用户明确授权，不修改或重启生产基础设施、不执行生产发布/迁移脚本、不连接或写入生产数据库；默认只操作业务容器。
- 优先扩展已有领域所有者与契约，不新增重复数据源、URL 规则或同步清单。

## 需人工判断的不变量

机械约束由 `RepositoryInvariantsTest`（含 V77/V78 冻结与 `ai_operator` 权限红线）、`ErpResourceCatalogSyncTest`、`prod-origin-invariant.test.ts`、`master-detail-refresh-invariant.test.ts` 与 `deploy/backup-runner/tests` 守卫；以下需人工判断：

| ID | 触发场景 | 必须保持 |
| :--- | :--- | :--- |
| FIN-1 | 财务汇总、报表 | 有效分录与反冲与 `erp_project_cost` 台账同口径，不从来源单据重推金额 |
| DB-1 | 查询、锁、写入事务 | 数据库约束为最终权威；多行加锁按稳定主键排序并在同一入口领取（PG 行为跑 `ErpP0PostgresIntegrationTest`） |
| MCP-1 | MCP 工具、权限、安全过滤 | 写操作保留权限、确认/幂等与审计语义；外部 `/mcp` 按连接层 `remoteAddr` 与 Bearer key 校验并覆盖异步派发 |
| API-1 | 前后端业务契约 | 后端 DTO、字段语义、空集合含义与前端调用在同一变更内对齐，不用静默降级绕过后端约束 |

## 完成前验证

先跑改动最近测试再扩展；勿用 `deploy/scripts/prod-deploy.sh` 代替验证。

```bash
cd backend && mvn -pl yudao-module-erp -am test
cd backend && IT_DB_PASSWORD='...' mvn -pl yudao-module-erp -am \
  -Dtest=ErpP0PostgresIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test  # 未传密码会跳过，不可报通过
python3 -m unittest discover -s deploy/backup-runner/tests
cd frontend && pnpm -F @vben/web-antd typecheck && pnpm -F @vben/web-antd build && pnpm test:unit
```

全栈浏览器验收见 `.agent/skills/verify-web-antd/SKILL.md`。
