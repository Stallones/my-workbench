# AGENTS.md

本文件是本仓库对编码智能体的唯一规范入口。系统/用户指令与更深层目录中的 `AGENTS.md` 优先；其余工作默认遵循本文件。

## 事实来源与工作边界

- 当前实现以源码和 `backend/yudao-server/src/main/resources/db/migration/` 中最新的 Flyway 迁移为准。历史报告、Runbook 中的版本号与记录条数可能已过期，不能作为实现依据。
- 架构决策查 `docs/decision-log.md`；本地与生产环境操作分别查 `docs/runbook-local.md`、`docs/runbook-prod.md`。Runbook 描述环境，不覆盖本文件的工程不变量。
- `_ref/` 是被忽略的上游参考，不是当前实现基线；`.local/` 含本机运行态与密钥，不得提交。
- 未经用户明确要求，不修改或重启生产基础设施、不执行生产发布/迁移脚本、不连接或写入生产数据库。
- 优先扩展已有领域所有者与契约，不顺带重构无关平台代码，也不新增重复的数据来源、URL 规则或同步清单。

## 仓库地图

| 路径 | 职责 |
| :--- | :--- |
| `backend/yudao-module-erp/` | ERP 与施工业务，领域服务、Mapper、DO/VO 和主要回归测试 |
| `backend/yudao-module-agent/`、`backend/yudao-module-mcp/` | AI 助手、工具桥接、MCP 资源目录、审计与安全 |
| `backend/yudao-server/src/main/resources/db/migration/` | Schema 与种子数据的唯一演进入口 |
| `frontend/apps/web-antd/` | 唯一前端应用，ERP 页面与 API 在 `src/views/erp`、`src/api/erp` |
| `deploy/` | 容器、反向代理与生产脚本；生产操作见 `docs/runbook-prod.md` |
| `docs/decision-log.md` | 已接受的架构与环境决策 |

## 必须保持的不变量

| ID | 触发场景 | 必须保持 | 当前强制器 / 已知缺口 |
| :--- | :--- | :--- | :--- |
| FIN-1 | 修改成本、利润或机械等财务汇总 | 以 `erp_project_cost` 台账为唯一事实来源，不在报表服务中从来源单据重新推导金额；反冲与有效分录必须使用同一口径 | `ErpMachineServiceImplTest` 覆盖机械汇总；其他汇总仍需代码审查 |
| DB-1 | 修改查询、锁或写入事务 | 数据库约束是最终权威，应用校验只做友好预检；多行加锁按稳定主键排序，并在同一入口领取相关行 | PostgreSQL 集成测试 `ErpP0PostgresIntegrationTest` 可验证约束，但需要显式数据库参数；尚无统一锁入口 |
| DB-2 | 新增或修改 Flyway 迁移 | 已进入 `main`/生产的 `V*__*.sql` 不可修改或改名；Schema/种子变更只能新增更高版本迁移 | 生产配置开启 Flyway 校验；仓库尚无“历史迁移不可变”机械检查 |
| DB-3 | 使用 MyBatis-Plus 更新实体 | 同一 SQL 不得重复赋值同一列；条件清空只能写 `.set(entity.getX() == null, ...)` | 代码审查与 PostgreSQL 集成测试；尚无静态检查 |
| STO-1 | 上传、直传或读取私有对象 | 私有桶的持久化值使用同源代理相对路径 `/admin-api/infra/file/{configId}/get/{path}`，不落库会过期的预签名 URL；S3 客户端配置的 `domain` 保持 presigner 可用的绝对地址 | `FileServiceImplTest`、`ErpContractPreviewServiceTest` |
| STO-2 | 从外部 URL 推导文件名 | 先剥离查询串和片段，再 URL 解码并限制到数据库列宽，保留扩展名 | `ErpFinReimburseServiceImplTest` |
| RUNTIME-1 | 修改生产镜像或 PDF/图像能力 | 生产产物必须自包含：中文字体内置、启用 headless、PDF/图像处理使用纯 Java；不得依赖宿主机字体、Python、LibreOffice 或外部命令 | `Dockerfile.backend`、Compose 配置与 PDF 回归测试；尚无静态门禁 |
| RUNTIME-2 | 修改容器内网络访问 | 容器访问依赖服务使用 Docker 服务名；访问宿主机服务使用 `host.docker.internal`，不得请求宿主机映射到 `127.0.0.1` 的端口 | Compose/配置审查与生产冒烟；尚无静态门禁 |
| MCP-1 | 修改 MCP 工具、资源目录、权限或提示词 | 资源目录与工具实现保持双向一致；写操作保留权限校验、确认/幂等和审计语义，外部入口校验来源 CIDR、Bearer key 与连接层地址，且覆盖异步派发 | `ErpResourceCatalogSyncTest`、网关与 `McpApiKeyAuthenticationFilterTest`；目录测试目前仍有手工预期，需避免只做单向抽查 |
| API-1 | 修改前后端业务契约 | 后端 DTO、字段语义、空集合含义与前端调用在同一变更内对齐；不要用前端猜测或静默降级绕过后端约束 | 前端 typecheck/build 只能发现编译问题；业务流程需补真实请求或 E2E 验证 |
| UI-1 | 修改生产前端地址或连接配置 | 保持同源部署，运行时从当前 origin 推导 WebSocket/API 地址，不在生产配置写死主机和端口 | `.env.production` 与构建检查；尚无自动断言 |
| PROD-1 | 修改部署、迁移或生产运维 | 先遵守 `docs/runbook-prod.md`，默认只操作业务容器；底座、凭据、备份和恢复必须获得明确授权 | 人工审批与 Runbook；无自动保护 |

修改契约或新增高风险逻辑时，优先增加能失败的测试或更窄的类型/入口，再更新本表。不要把只能靠记忆执行的规则伪装成“硬红线”；发现重复返工且没有强制器，应在同一变更中补测试、静态检查或收窄入口。

## 完成前验证

先运行离改动最近的测试，再扩展验证范围。不要用 `deploy/scripts/prod-deploy.sh` 代替验证：该脚本跳过 Maven 测试，也不运行前端单测或 lint。

```bash
# ERP；把模块换成 yudao-module-agent、yudao-module-mcp 或 yudao-module-infra 可验证对应改动
cd backend && mvn -pl yudao-module-erp -am test

# 单个后端测试
cd backend && mvn -pl yudao-module-erp -am \
  -Dtest=ErpMachineServiceImplTest \
  -Dsurefire.failIfNoSpecifiedTests=false test

# PostgreSQL 专属约束；未设置数据库参数时测试会跳过，不能把“跳过”报告为通过
cd backend && IT_DB_PASSWORD='...' mvn -pl yudao-module-erp -am \
  -Dtest=ErpP0PostgresIntegrationTest \
  -Dsurefire.failIfNoSpecifiedTests=false test

# 前端
cd frontend && pnpm -F @vben/web-antd typecheck
cd frontend && pnpm -F @vben/web-antd build
```

涉及共享前端代码或依赖时，再运行 `cd frontend && pnpm check` 和 `pnpm test:unit`。交付时说明实际运行的命令、结果，以及任何因缺少数据库或环境而被跳过的测试。

## 修改指令文件

- 新的判断规则只有在本文件或规则表中有明确触发场景、不变量和验证方式时才加入。
- 能由架构、类型或测试保证的规则，应落到代码并在“当前强制器”列引用，而不是只增加一段禁止性文字。
- 当前服务器、端口、IP、容器名、数据量、个人代理和发布步骤写入对应 Runbook；可复用的事实写入 `docs/decision-log.md`。
- 同一问题再次返工时，先检查旧规则是否缺少强制器；存在强制器时补漏，不存在时优先补测试或收窄入口。
