# AGENTS.md

## 事实来源与边界

- 实现以源码和 `backend/yudao-server/src/main/resources/db/migration/` 最新 Flyway 迁移为准；有效决策查 `docs/decision-log.md`，运维查 `docs/runbook-{local,prod,backup}.md`。
- `_ref/` 只读；`.local/` 含运行态与密钥（禁提交）。
- **PROD-1**：未经用户明确授权，不修改或重启生产基础设施、不执行生产发布/迁移脚本、不连接或写入生产数据库；默认只操作业务容器。
- 优先扩展已有领域所有者与契约，不新增重复数据源、URL 规则或同步清单。

## 不变量与守卫

| ID | 触发场景 | 必须保持 | 自动守卫 / 人工判断 |
| :--- | :--- | :--- | :--- |
| FIN-1 | 财务汇总、报表、成本/库存台账 | 有效分录与反冲与 `erp_project_cost` 台账同口径，成本与库存单据仅由各自所有者写入 | `RepositoryInvariantsTest#fin1_*`（单写所有者与利润表口径）；金额逻辑仍需人工核对 |
| FIN-2 | 资金流水过账（付款/收款/转账/其他收支）与账户期初维护 | 所有入资金总账的写入口统一经 `ErpFundBalanceGuard` 校验业务日期 >= 账户期初日期；`saveAccountOpening` 禁止将期初日期设在已有过账流水之后 | `RepositoryInvariantsTest#fin2_*` + `ErpFundBalanceGuardTest` + `ErpFundLedgerServiceImplTest` |
| STO-2 | 单据附件写入 | 单据附件统一经 `ErpDocumentAttachmentService` 写入 | `RepositoryInvariantsTest#sto2_*` |
| DB-1 | 查询、锁、写入事务 | 数据库约束为最终权威；多行加锁按稳定主键排序并在同一入口领取 | 人工判断；PG 行为跑 `ErpP0PostgresIntegrationTest` |
| DB-2 | Flyway 迁移变更 | 历史已冻结迁移（V1–V82）不可修改，新迁移命名规范 | `RepositoryInvariantsTest#db2_flywayMigrations_areImmutableAndWellNamed` |
| DB-3 | MyBatis-Plus 更新 | 实体更新不使用无条件双参 `wrapper.set(...)` | `RepositoryInvariantsTest#db3_*` |
| DB-4 | DO / Service `insert` 与 Flyway schema | 持久化 DO 字段在 Flyway 迁移中存在；`insert`/`insertBatch` 不向无 `DEFAULT` 的 `NOT NULL` 列写入 `null` | `FlywayInsertNullabilityGuard`（自动挂载）+ `RepositoryInvariantsTest#db4_*` + `ErpP0PostgresIntegrationTest#flywaySchemaRegistry_matchesRealPostgresInformationSchema` |
| MCP-1 | MCP 工具、权限、安全过滤 | 写操作保留权限、确认/幂等与审计语义；外部 `/mcp` 按连接层 `remoteAddr` 与 Bearer key 校验并覆盖异步派发 | `ErpResourceCatalogSyncTest` + `RepositoryInvariantsTest#aiOperatorRedline_*`（V78 权限红线）；语义需人工判断 |
| API-1 | 前后端业务契约 | 后端 DTO、字段语义、空集合含义与前端调用在同一变更内对齐，不用静默降级绕过后端约束 | 人工判断；部分前端守卫见 `prod-origin-invariant.test.ts`、`master-detail-refresh-invariant.test.ts` |
| OPS-1 | 运行态与备份配置 | 生产镜像自包含纯 Java、loopback 与备份安全边界 | `RepositoryInvariantsTest#runtime*`/`opsAndBoundaryConfigs*` + `deploy/backup-runner/tests` |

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
