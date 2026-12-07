# ERP AI 与 MCP 接入模块总体设计

> 日期：2026-11-27
> 状态：**设计定稿（待确认后开工；尚未写代码、未建迁移）**
> 上游基线：截至 `V59`，上位业务与账务架构参见 [ERP 业务与财务联动总体架构设计](./erp-domain-architecture-design.md)
> 目标迁移：`V60__erp_ai_mcp_foundation.sql`
> 资源占用分配（与现有 `V1–V59` 零冲突）：
> - 菜单 ID 段：`31700–31729`（一级目录 `AI 管理` + 3 个功能页面 + 按钮权限；`V59` 之前最大 `system_menu.id = 31695`）
> - 错误码段：`1-031-120-000`（模型配置）、`1-031-121-000`（项目记忆）、`1-031-122-000`（MCP 鉴权 / 媒体入库 / 幂等 / 确认令牌）
> - 新增数据表（仅 2 张）：`erp_ai_model_config`、`erp_ai_mcp_log`
> - 本地记忆目录：`data/ai-memory/`（`global.md` + `projects/project-{id}.md` + `.history/` 版本快照）

---

## 1. 背景、选型决策与核心边界

### 1.1 接入方案对比与选型结论

目标：移动端（语音 / 文字 / 拍照截图）→ 本地智能网关（当前为 Hermes，需保持网关可随时替换）→ 本机执行 ERP 业务操作并沉淀记录。

| 方案 | 原理 | 评估结论 |
|---|---|---|
| **方案 1：浏览器插件（Magpie Browser）模拟 UI** | 注入脚本点击前端表单与弹窗 | **否决**：Vben / VxeGrid 弹窗、远程搜索下拉与文件上传脆弱；复用人工登录态存在越权风险；批量与幂等无法保障 |
| **方案 2：独立 MCP Sidecar 转发 REST API** | 新增 Node/Python 进程把输入转发给 Java 接口 | **否决**：同机部署下多一层进程与 Token 维护，只是纯转发；且无法与后端共享同事务与 `FileService` 零拷贝落盘 |
| **最终方案：Java 原生 `yudao-module-mcp`** | 在主仓新增 `yudao-module-mcp`，基于 Spring AI `1.1.8` 暴露标准 Streamable HTTP `/mcp`（SYNC 模式） | **采纳**：零额外进程、复用 Spring Security `@PreAuthorize` 与 Bean Validation、`FileService` 本地读图零拷贝入库、同 JVM 事务与幂等控制、彻底解耦前置网关 |

### 1.2 已拍板的 5 条核心硬约束

1. **财务红线物理隔离（RBAC 硬拦截）**：
   - 在 `system_role` 与 `system_users` 中内置专用角色 `ai_operator`（非 `super_admin`）与专用账号 `ai-gateway`（密码置不可登录散列，仅允许本地 MCP API Key 认证接入）。
   - **禁止一切财务核心写/审/过账权限**：统一付款（`erp:fin-payment`）、甲方收款核销（`erp:owner-receipt`）、质保金调整/释放（`erp:retention`）、账户转账（`erp:fund-transfer`）、其他收支（`erp:other-entry`）、发票台账写操作（`erp:fin-invoice`）、工资单确认/发放（`erp:payroll:confirm/pay/void`）、机械月结确认（`erp:machine-settlement:confirm`）、月度计量审定（`erp:measurement:approve`）、报销审批与核销（`erp:reimburse:approve/settle/unsettle/void`）**一律不授权**，命中即返回 `403`。
   - **放开财务只读查询**：授予财务台账、项目成本、项目毛利报表、收支总账、应收应付查询的 `:query` 权限，支持移动端随时问询项目盈亏与往来欠款。
2. **采购入库与过账划界（源码对齐 `ErpPurchaseInServiceImpl`）**：
   - 核验 `backend/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/service/purchase/ErpPurchaseInServiceImpl.java`（L298–L350）：`updatePurchaseInStatus(id, 20)` 在同一事务内执行「写 B 料批次库存 + 写 `MATERIAL` 成本 + 形成应付账款」。**不拆散现有状态机**，以守住「库存估值变动 ≡ `MATERIAL` 成本变动」恒等式。
   - **已拍板口径**：**AI 可以完成采购下单、清单核对与审核入库（`status=20`，入库前强制两阶段 `ConfirmToken` 人机确认；未付款前支持反审核），所有付款、收款、报销审批/核销、工资确认、资金转账等财务过账动作一律由人操作。**
   - 该开关仅由 `ai_operator` 角色是否持有 `erp:purchase-in:update-status` 一条记录决定，无需改动业务代码即可随时切换为“AI 仅建待审核入库草稿（`status=10`）”。
3. **精简管理面，砍掉低收益重 UI**：
   - **不做「MCP 网关与护栏配置页」**：认证密钥走环境变量 `ERP_MCP_API_KEY`，媒体目录白名单走 `application*.yaml`，工具权限直接复用系统现成「系统管理 → 角色管理」勾选维护，避免绑定特定前置网关。
   - **不做「AI 复核台」**：AI 创建的全部单据 `BaseDO.creator` 均为 `ai-gateway`，在各自业务模块列表页一眼可辨，无需跨模块重复造轮子。
4. **项目记忆沉淀机制（统一格式 `.md` 文件）**：
   - 用结构化 Markdown 文件沉淀工地口语别名、人员映射、供应商/物料目录映射、统一口径计价清单映射与业务习惯，人类可直接阅读编辑，AI 按条目原子读写并留存版本快照。
   - 仅沉淀**经用户明确确认的事实**（例如“老王是谁”经用户回答“王建国”后再写入），禁止模型擅自把猜测写入记忆。
5. **以「详细 MCP 审计日志」作为可观测核心**：
   - 每一次 MCP 工具调用（无论成功、待确认、参数校验拦截还是 `403` 越权）均通过独立事务切面全量落库 `erp_ai_mcp_log`，包含入参、出参、告警、挂载原图预览、耗时与关联业务单据直跳。

---

## 2. 总体架构与安全鉴权设计

### 2.1 系统分层与调用链路

```mermaid
flowchart LR
  M["移动端: 语音 / 文字 / 打卡图 / 支付图 / 采购单图"] --> GW["本地智能网关 (Hermes 或任意标准 MCP 客户端)"]
  GW -- "Streamable HTTP POST /mcp + Bearer Key" --> FLT["McpApiKeyAuthenticationFilter (回环IP + API Key + 注入 ai-gateway)"]
  FLT --> MCP["yudao-module-mcp (SYNC 线程 + REQUIRES_NEW 审计 + 6组 @Tool)"]
  MCP -- "toRealPath 白名单校验 + 本地读图" --> FILE["FileService.createFile (直写 infra_file)"]
  MCP -- "同 JVM 事务直调 + @PreAuthorize" --> ERP["yudao-module-erp Service (非财务读写 + 财务只读)"]
  MCP -- "ReentrantReadWriteLock 原子更新" --> MEM["data/ai-memory/*.md (全局 + 分项目记忆 + .history 快照)"]
  ERP --> PG[("PostgreSQL: 业务单据 + erp_fin_attachment + erp_ai_*")]
  MCP --> REDIS[("Redis: 幂等键 24h + ConfirmToken 10m")]
```

### 2.2 Maven 模块结构与依赖集成

在 `backend/` 下新增子模块 **`yudao-module-mcp`**，并纳入根 `backend/pom.xml` `<modules>` 与 `backend/yudao-server/pom.xml` `<dependencies>`：

- **依赖关系**：
  - `cn.iocoder.boot:yudao-module-erp`（直接复用 ERP 各域 Service 与 VO）
  - `cn.iocoder.boot:yudao-module-infra`（直接调用 `FileService` 完成本地原图入库）
  - `cn.iocoder.boot:yudao-module-system`（解析 `ai-gateway` 用户身份与权限校验）
  - `org.springframework.ai:spring-ai-starter-mcp-server-webmvc`（版本由 `yudao-dependencies/pom.xml` 中 `spring-ai.version=1.1.8` 统一管理）
- **现有 YAML 配置对齐**：
  `backend/yudao-server/src/main/resources/application.yaml`（L200–L206）已存在 `spring.ai.mcp.server` 配置占位。设计上将其启用并明确锁定为 **`SYNC` 同步模式 + Streamable HTTP**（不使用异步 Reactor 调度，保证 Spring Security `SecurityContextHolder` ThreadLocal 在整个 `@Tool` 与事务链路中不丢失）：

```yaml
spring:
  ai:
    mcp:
      server:
        enabled: true
        name: my-workbench-erp-mcp
        version: 1.0.0
        type: SYNC
        protocol: STREAMABLE
        streamable-http:
          mcp-endpoint: /mcp

yudao:
  mcp:
    enabled: true
    api-key: ${ERP_MCP_API_KEY:}        # 仅从环境变量注入，不落盘
    gateway-username: ai-gateway
    allowed-client-ips:
      - 127.0.0.1
      - 0:0:0:0:0:0:0:1
      - "::1"
    allowed-media-dirs:                 # 本地媒体读取白名单根路径
      - ${HERMES_MEDIA_DIR:/home/marcus/.hermes/media}
    max-media-bytes: 20971520           # 单文件上限 20MB
    memory-dir: ${ERP_AI_MEMORY_DIR:./data/ai-memory}
```

### 2.3 安全鉴权、媒体入库、幂等与确认机制

1. **MCP 端点认证过滤器（`McpApiKeyAuthenticationFilter`）**：
   - 仅匹配 `/mcp` 与 `/mcp/**`，执行顺序位于 `TokenAuthenticationFilter` 之后或直接由模块自定义 `AuthorizeRequestsCustomizer` 与 Filter 注册。
   - **四重校验**：
     1. 开关校验：`yudao.mcp.enabled=true` 且 `ERP_MCP_API_KEY` 非空；
     2. 来源 IP 校验：默认仅放行本机回环地址（`127.0.0.1`、`::1`）；
     3. Bearer 密钥校验：`MessageDigest.isEqual` 常量时间比对请求头 `Authorization: Bearer <key>`；
     4. 上下文注入：加载 `system_users` 中 `username = 'ai-gateway'` 的启用用户（核验其角色不含 `super_admin`），构造 `LoginUser` 写入 `SecurityFrameworkUtils.setLoginUser(loginUser, request)`。
   - Web 管理后台自身 `/admin-api/**` 仍完全走原有的 OAuth2 `TokenAuthenticationFilter`，两条链路互不干扰。
2. **本地图片安全入库（`McpMediaIngestService`）**：
   - 前置网关仅传入本地图片路径 `List<String> imagePaths`，不走 Base64，避免撑爆 LLM 上下文与 JSON 传输。
   - 校验步骤：`Path.of(raw).toAbsolutePath().toRealPath()` 解析真实路径（防 `../` 与符号链接逃逸）→ 校验落在 `allowed-media-dirs` 内 → 校验扩展名白名单（`jpg/jpeg/png/webp/pdf`）与大小（`<= 20MB`）→ 读取字节调 `FileService.createFile(bytes, fileName, "ai-mcp/" + bizType, mimeType)` → 返回 `fileId`、`fileUrl`、`fileName`、`fileSize`。
3. **幂等与防重（`McpIdempotencyService`）**：
   - 所有写工具接收可选 `idempotencyKey`（推荐由网关按“会话消息 ID / 图片 SHA-256”生成）。
   - Redis Key `erp:mcp:idem:{toolName}:{key}`（TTL 24 小时），命中直接返回首次缓存的 `McpToolResult`，防止移动端弱网重试造成重复打卡、重复报销或重复入库。
4. **两阶段确认闸门（`McpConfirmTokenService`）**：
   - 针对高影响动作（采购入库审核过账、大批量提交等），`prepare` 工具计算待确认单据集合与核心金额摘要的 SHA-256 指纹，生成随机 `confirmToken` 存入 Redis `erp:mcp:confirm:{token}`（TTL 10 分钟，单次消费即删）。
   - `commit` 工具强制比对服务端当前单据总额与指纹是否一致，期间单据若被人工修改过则拒绝提交。

---

## 3. `AI 管理` 3 大菜单与核心数据设计

遵循 `V56–V59` 的菜单编号与收敛风格，在菜单体系中新增一级目录 **`AI 管理`（ID `31700`）**，下设 **3 个页面菜单**（无多余弹窗型/低频配置页）：

| 菜单 ID | 名称 | 类型 | 路由 / Path | 组件路径 (`component`) | 权限标识 (`permission`) |
|---|---|---|---|---|---|
| `31700` | `AI 管理` | `1` 目录 | `/ai` | — | — |
| `31701` | `模型配置` | `2` 菜单 | `model-config` | `erp/ai/model-config/index` | `erp:ai-model:query` |
| `31711`–`31714` | 模型查询/新增/修改/删除 | `3` 按钮 | — | — | `erp:ai-model:query/create/update/delete` |
| `31715` | 模型连通测试 | `3` 按钮 | — | — | `erp:ai-model:test` |
| `31702` | `项目记忆` | `2` 菜单 | `memory` | `erp/ai/memory/index` | `erp:ai-memory:query` |
| `31716`–`31718` | 记忆查询/编辑保存/快照回滚 | `3` 按钮 | — | — | `erp:ai-memory:query/update/rollback` |
| `31703` | `MCP 审计日志` | `2` 菜单 | `mcp-log` | `erp/ai/mcp-log/index` | `erp:ai-mcp-log:query` |
| `31719` | 审计日志查询 | `3` 按钮 | — | — | `erp:ai-mcp-log:query` |

> 说明：`ai_operator` 角色仅授予 `31702`（含 `erp:ai-memory:query/update`），**不授予** `31701 模型配置`、`31718 记忆回滚` 及 `31703 审计日志` 管理页权限，确保 AI 无法修改系统模型密钥或删改审计记录。

---

### 3.1 模块一：模型配置（`erp_ai_model_config`）

用于配置 ERP 后端直接调用的 LLM / 视觉模型供应商与 Key（供后续 Web 端拖图填表、自动归类与多模型路由使用，与前置网关自身所用模型互相独立）。

#### PostgreSQL DDL 草案

```sql
CREATE TABLE IF NOT EXISTS erp_ai_model_config (
    id                 BIGINT PRIMARY KEY,
    name               VARCHAR(100) NOT NULL,                      -- 配置名称（如：阿里云千问视觉 / Gemini Flash）
    provider           VARCHAR(32)  NOT NULL,                      -- OPENAI_COMPAT / GEMINI / ANTHROPIC / OLLAMA
    purpose            VARCHAR(32)  NOT NULL DEFAULT 'GENERAL',    -- GENERAL / VISION_OCR / TEXT_EXTRACT / EMBEDDING
    base_url           VARCHAR(512) NOT NULL,                      -- 供应商接口根地址
    api_key_encrypted  TEXT         NOT NULL DEFAULT '',           -- AES-GCM 密文；主密钥取环境变量 AI_CRYPTO_KEY
    api_key_masked     VARCHAR(64)  NOT NULL DEFAULT '',           -- 脱敏展示，如 sk-****1234
    model_id           VARCHAR(128) NOT NULL,                      -- 模型标识，如 qwen-vl-max / gemini-2.5-flash
    temperature        NUMERIC(4, 2) NOT NULL DEFAULT 0.10,        -- 表单抽取建议 0.00~0.20
    timeout_seconds    INTEGER      NOT NULL DEFAULT 60,
    max_retries        INTEGER      NOT NULL DEFAULT 1,
    is_default         BOOLEAN      NOT NULL DEFAULT FALSE,        -- 同 purpose 下的默认启用路由
    status             SMALLINT     NOT NULL DEFAULT 0,            -- 0 启用 / 1 停用（复用 common_status）
    last_test_status   VARCHAR(16)  NOT NULL DEFAULT 'UNTESTED',   -- UNTESTED / SUCCESS / FAILED
    last_test_time     TIMESTAMP,
    last_test_message  VARCHAR(500),
    remark             VARCHAR(500),
    creator            VARCHAR(64)  DEFAULT '',
    create_time        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater            VARCHAR(64)  DEFAULT '',
    update_time        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted            SMALLINT     NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_ai_model_purpose_default
    ON erp_ai_model_config (purpose)
    WHERE deleted = 0 AND is_default = TRUE;
```

#### 核心设计点
- **密钥安全**：`api_key_encrypted` 使用 AES-256-GCM 加密落库，主密钥读取环境变量 `AI_CRYPTO_KEY`（未配置时拒绝保存明文 Key 或给出明确错误码 `1-031-120-003`）；编辑更新时若前端传空/保留脱敏占位符，则保留原密文不变。
- **管理端接口**（`/admin-api/erp/ai/model-config`）：
  - `GET /page`、`GET /get`、`POST /create`、`PUT /update`、`DELETE /delete`
  - `PUT /set-default`（一键设为某 `purpose` 默认模型）
  - `POST /test`（实时发起一次轻量 Chat/Vision 请求验证 `baseUrl + apiKey + modelId` 连通性并回写 `last_test_*`）。

---

### 3.2 模块二：项目记忆（统一 `.md` 文件沉淀）

用统一格式的 Markdown 文件按「全局 + 项目」沉淀工地简称、人员映射、供应商/物料目录、统一口径计价清单映射与业务规则。

#### 目录与文件布局

```text
data/ai-memory/
├── global.md                          # 全局记忆：跨项目通用规则、常驻供应商/员工别名、通用报销分类习惯
├── projects/
│   ├── project-1024.md                # 项目 1024 专属记忆（跟随 projectId，唯一核算对象）
│   └── project-1025.md
└── .history/
    ├── global/
    │   └── 20261127-004512-ai.md      # 每次写入前自动保留变更前完整快照
    └── project-1024/
        └── 20261127-011005-admin.md
```

#### 统一标准 Markdown 模板（前后端解析与渲染约定）

所有 `.md` 文件严格保持 **4 个固定二级标题（`## 1.` ~ `## 4.`）**，其中第 1~3 节使用固定列数的 Markdown 表格，第 4 节使用项目符号列表：

```markdown
# 项目记忆：东区市政改造（scope: project-1024）

> 最后更新：2026-11-27 00:45:12 | 更新人：ai-gateway

## 1. 人员与班组映射
| 口语/别名 | 类型 | 目标ID | 标准名称 | 备注/习惯口径 | 更新日期 |
|---|---|---|---|---|---|
| 老王 | WORKER | 1024 | 王建国 | 模板工，加班默认按1.5倍计 | 2026-11-27 |

## 2. 供应商与物料目录映射
| 常见叫法/单据写法 | 类型 | 目标ID | 标准名称/规格 | 换算/备注 | 更新日期 |
|---|---|---|---|---|---|
| 12#铁丝 | CATALOG | 88 | 镀锌铁丝 DN12 | 1捆=25kg | 2026-11-27 |
| 张总五金 | SUPPLIER | 15 | 顺达五金建材商行 | 常用微信对公收款 | 2026-11-27 |

## 3. 计价清单与合同清单映射
| 现场简称 | 目标类型 | 目标ID | 清单编码与名称 | 单位/计价说明 | 更新日期 |
|---|---|---|---|---|---|
| 室外穿线 | PRICING_ITEM | 305 | 0304-012 室外照明穿线管敷设 | m，合同内清单 | 2026-11-27 |

## 4. 业务规则与习惯
- [报销] 刘工买柴油默认归类 FUEL，关联机械由其指定或挂公共机械
- [采购] 顺达五金送货单未注明税率时，默认按不含税（NONE）建单
```

#### 并发原子写入与防误删机制
- **禁止模型整篇覆写**：MCP 工具只开放 `erp_memory_read(scope)` 与 `erp_memory_upsert(scope, section, key, fields)`；
- **行级幂等更新**：`MemoryMarkdownEngine` 解析指定 `section` 的表格，按第一列 `key`（如 `"老王"`）精确匹配——存在则原地更新该行，不存在则追加新行；第 4 节按 `[分类] 前缀` 或全文去重追加；
- **线程与文件原子性**：内存中按 `scope` 维护 `ReentrantReadWriteLock`；写入前先将当前内容备份至 `.history/{scope}/{yyyyMMdd-HHmmss-actor}.md`（每个 scope 默认保留最近 50 份快照），再写 `.tmp` 文件并执行 `Files.move(..., ATOMIC_MOVE, REPLACE_EXISTING)`，杜绝并发覆盖或崩溃半截文件。
- **管理端接口**（`/admin-api/erp/ai/memory`）：
  - `GET /scopes`（返回 `global` + 全量启用项目列表及各自记忆文件更新时间/条目数）
  - `GET /content?scope=...`（返回原始 Markdown + 结构化解析结果）
  - `PUT /save`（人工在页面直接编辑保存整篇 `.md`，保存前同样写 `.history` 快照）
  - `GET /history?scope=...`、`GET /history/content`、`POST /rollback`（一键回滚至任意历史快照）

---

### 3.3 模块三：详细 MCP 审计日志（`erp_ai_mcp_log`）

将可观测性做到“单据可直跳、原图可直看、异常可秒定位”。

#### PostgreSQL DDL 草案

```sql
CREATE TABLE IF NOT EXISTS erp_ai_mcp_log (
    id                BIGINT PRIMARY KEY,
    trace_id          VARCHAR(64)  NOT NULL,                      -- 同一轮对话或批量请求的追踪号
    idempotency_key   VARCHAR(128) DEFAULT '',                    -- 幂等键（命中幂等缓存时可标注）
    client_ip         VARCHAR(64)  DEFAULT '',
    tool_name         VARCHAR(100) NOT NULL,                      -- 如 erp_submit_daily_checkin
    module            VARCHAR(32)  NOT NULL,                      -- LABOR / REIMBURSE / PURCHASE / STOCK / MACHINE / ENG / FINANCE_QUERY / MEMORY / MASTER
    action_type       VARCHAR(16)  NOT NULL,                      -- READ / WRITE / MEMORY
    project_id        BIGINT,                                     -- 归属项目（若可解析）
    biz_type          VARCHAR(64)  DEFAULT '',                    -- WORK_LOG / REIMBURSE / PURCHASE_IN / PURCHASE_ORDER / ...
    biz_id            BIGINT,                                     -- 生成或操作的主单据 ID
    biz_no            VARCHAR(64)  DEFAULT '',                    -- 单据号（如 JG20261127001）
    request_args      JSONB,                                      -- 脱敏后的完整入参
    response_summary  VARCHAR(1000) DEFAULT '',                   -- 人类可读执行摘要
    response_data     JSONB,                                      -- 结构化返回结果
    warnings          JSONB,                                      -- 告警列表（如截图金额与口述不一致）
    media_file_ids    JSONB,                                      -- 本次入库的 infra_file ID 数组
    media_urls        JSONB,                                      -- 本次入库原图访问 URL 数组
    status            VARCHAR(24)  NOT NULL,                      -- SUCCESS / NEED_CONFIRM / AMBIGUOUS / VALIDATION_ERROR / FORBIDDEN / FAILED / IDEMPOTENT_HIT
    error_code        INTEGER,
    error_message     TEXT,
    duration_ms       INTEGER      NOT NULL DEFAULT 0,
    creator           VARCHAR(64)  DEFAULT '',
    create_time       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater           VARCHAR(64)  DEFAULT '',
    update_time       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted           SMALLINT     NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_erp_ai_mcp_log_time ON erp_ai_mcp_log (create_time DESC) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_ai_mcp_log_project ON erp_ai_mcp_log (project_id, create_time DESC) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_ai_mcp_log_status_tool ON erp_ai_mcp_log (status, tool_name) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_ai_mcp_log_biz ON erp_ai_mcp_log (biz_type, biz_id) WHERE deleted = 0 AND biz_id IS NOT NULL;
```

#### 核心设计与前端呈现
- **独立事务切面（`McpAuditAspect`）**：环绕所有 `@Tool` 方法执行。即使内部因参数校验失败、`AccessDeniedException`（403）或数据库异常触发业务事务回滚，审计写入也通过 `Propagation.REQUIRES_NEW` 独立事务提交，保证**拦截与报错 100% 留痕**。
- **前端「MCP 审计日志」页面**：
  - 顶部 4 格统计条：今日总调用、成功写入单据数、记忆沉淀次数、异常/拦截数；
  - 筛选栏：时间范围、项目、模块、工具名、状态（支持一键只看非 `SUCCESS`）、单据号/关键字；
  - 列表列：时间、工具与模块、项目、状态标签、摘要与告警角标、关联单据号（**点击直跳对应 ERP 页面或详情**）、原图数量标识、耗时；
  - **详情抽屉**：左侧展示入参 JSON、出参 JSON、告警条、错误栈与单据链接；右侧直接渲染 `media_urls` 原图缩略图与点击放大预览，实现“发了什么图、AI 填了什么数、生成了哪张单”一屏核对。

---

## 4. MCP 工具契约与核心场景端到端流程

### 4.1 统一返回信封（`McpToolResult`）

所有 `@Tool` 方法统一返回以下结构化 JSON（便于前置网关稳定解析、追问或弹出确认）：

```json
{
  "status": "OK | NEED_CONFIRM | AMBIGUOUS | VALIDATION_ERROR | FORBIDDEN | ERROR",
  "summary": "人类可读的一句话总结",
  "bizRef": { "bizType": "PURCHASE_IN", "bizId": 1088, "bizNo": "CGRK202611270001" },
  "data": {},
  "candidates": [],
  "warnings": [],
  "confirmToken": null,
  "traceId": "mcp-9f3a..."
}
```

### 4.2 6 组工具清单（共 19 个意图级工具）

#### Group A：项目记忆与主数据（4 个）
| 工具名 | 权限码 | 核心职责 |
|---|---|---|
| `erp_memory_read` | `erp:ai-memory:query` | 读取 `global.md` 与指定 `project-{id}.md`（工具执行前按需拉取上下文） |
| `erp_memory_upsert` | `erp:ai-memory:update` | 仅在用户确认后，按章节+键名原子新增或更新一条映射/规则 |
| `erp_search_entities` | 按目标实体校验查询权限 | 统一模糊检索 `PROJECT / WORKER / TEAM / SUPPLIER / CATALOG / PRICING_ITEM / WAREHOUSE / MACHINE`；优先结合记忆匹配 |
| `erp_upsert_master_data` | `erp:worker/supplier/purchase-catalog/machine` 相关写权限 | 新增或批量维护非财务主数据（工人、班组、供应商、采购材料目录、机械档案） |

#### Group B：劳务与打卡（3 个）—— 对应目标 1
| 工具名 | 权限码 | 核心职责 |
|---|---|---|
| `erp_get_checkin_candidates` | `erp:work-log:query` | 获取项目某日候选工人列表与当日已有记工状态 |
| `erp_submit_daily_checkin` | `erp:work-log:create` + `erp:work-log:update` | **不识图**：接收项目、日期、缺勤人名列表 `absentNames`、特殊工日覆盖 `overrides`、天气、打卡图本地路径 `photoPaths`；落盘记工单（`status=5 待确认`）并挂接原图到 `erp_fin_attachment(WORK_LOG)` |
| `erp_query_work_logs` | `erp:work-log:query` | 按项目/日期/工人查考勤天数、工时、加班记录 |

#### Group C：报销登记（2 个）—— 对应目标 2
| 工具名 | 权限码 | 核心职责 |
|---|---|---|
| `erp_create_reimburse_draft` | `erp:reimburse:create` | 接收项目、报销人、报销日期、消费金额、事由、分类、原支付渠道、网关识别到的截图金额 `ocrAmount` 与本地截图路径 `receiptImagePaths`；**自动对比口述金额与 `ocrAmount`**，一致或经确认后调用 `ErpFinReimburseService.createReimburse` 生成待审批报销单并挂载 `attachments` + `proofImages` |
| `erp_query_reimburses` | `erp:reimburse:query` | 查询报销单据与审批/核销状态 |

#### Group D：采购与库存（4 个）—— 对应目标 3
| 工具名 | 权限码 | 核心职责 |
|---|---|---|
| `erp_prepare_purchase_and_in` | `erp:purchase-order:create/update-status` + `erp:purchase-in:create` | 接收项目、供应商、采购时间、逐行明细（品名/规格/单位/数量/单价/税率）、截图宣称总额 `declaredTotal`、清单原图路径 `listImagePaths`；**服务端 `BigDecimal` 强制核算每行与总额**，利用 `ErpPurchaseOrderServiceImpl` 自动匹配/沉淀材料目录，建订单（审核 `20`）+ 待入库单（`status=10`，挂原图 `fileUrl` + `erp_fin_attachment`），返回核对表与 `confirmToken` |
| `erp_commit_purchase_in` | `erp:purchase-in:update-status` | 校验 `confirmToken` 有效且金额指纹未变后，调用 `ErpPurchaseInService.updatePurchaseInStatus(inId, 20)` 完成入库 |
| `erp_create_owner_supplied_in` | `erp:owner-supplied:create` | 登记甲供 A 料入库草稿并挂原图凭证 |
| `erp_query_stock_and_purchases` | `erp:stock:query` / `erp:purchase-in:query` | 查询现场仓库存余量、批次、历史采购价格与入库状态 |

#### Group E：机械与工程（3 个）
| 工具名 | 权限码 | 核心职责 |
|---|---|---|
| `erp_batch_record_machine_shifts` | `erp:machine-shift:create` | 批量登记外租机械台班（沿用服务端同机同日超 1 天预警校验） |
| `erp_create_daily_measure_draft` | `erp:daily-measure:create` | 快速登记每日计量草稿（结合 `erp_pricing_item` 计价项映射） |
| `erp_create_change_order_draft` | `erp:change-order:create` | 现场照片 + 口述生成签证变更草稿并挂现场照片附件 |

#### Group F：财务只读查询 & 通用批量引擎（3 个）
| 工具名 | 权限码 | 核心职责 |
|---|---|---|
| `erp_query_project_finance_overview` | `erp:project-profit:query` + `erp:project-cost:query` | 只读汇总项目审定产值、6 类成本、期末在库 B 料估值、参考毛利与净现金流 |
| `erp_query_payables_and_receivables` | `erp:payable:query` + `erp:receivable:query` | 只读查询某项目/某供应商未付应付与甲方应收台账 |
| `erp_batch_preview` / `erp_batch_commit` | 动态校验对应模块写权限（禁财务写） | 面向非财务模块的多条批量操作（如批量建工人、批量录台班、批量改价/录单）：先 dry-run 逐行校验返回失败原因与 `batchToken`，再单事务提交 |

---

### 4.3 三大目标与“记忆沉淀”典型交互时序

```mermaid
sequenceDiagram
  actor U as 手机端用户
  participant G as 本地智能网关 (Hermes)
  participant M as yudao-module-mcp
  participant E as yudao-module-erp / infra

  Note over U,E: 场景一：发全体打卡图 + 说“东区今天打卡，老王加班3小时，张三请假”
  U->>G: 图片(打卡合照) + 语音文本
  G->>M: erp_memory_read(scope="project-12")
  M-->>G: 返回东区记忆（暂无“老王”映射）
  G->>M: erp_search_entities(WORKER, "老王")
  M-->>G: status=AMBIGUOUS（候选：王建国#1024、王小军#1039）
  G-->>U: “东区有两位姓王的师傅，老王是王建国还是王小军？”
  U-->>G: “王建国”
  G->>M: erp_submit_daily_checkin(projectId=12, absent=["张三"], overrides=[{1024, overtime=3}], photoPaths=[".../checkin.jpg"])
  M->>E: FileService 存原图 -> ErpWorkLogService.saveAndLockWorkLog + 挂 WORK_LOG 附件
  M-->>G: status=OK, bizNo="JG20261127003"
  G->>M: erp_memory_upsert(scope="project-12", section=1, key="老王", targetId=1024, name="王建国")
  M-->>G: 原文件快照备份 + 原子更新 project-12.md
  G-->>U: “东区今日打卡已提交（共18人，张三缺勤，王建国加班3h），已记住 老王=王建国。”

  Note over U,E: 场景二：发采购清单图 -> 核对金额 -> 人确认后入库
  U->>G: 图片(送货单) + “顺达五金送到东区”
  G->>M: erp_prepare_purchase_and_in(items=[...], declaredTotal=1850.00, listImagePaths=[".../po.jpg"])
  M->>E: BigDecimal 逐行核算 + 建采购订单(20) + 建待入库单(10) + 挂原图
  M-->>G: status=NEED_CONFIRM, confirmToken="tk_88a1", summary="共4行，合计1850.00元"
  G-->>U: 推送逐行明细核对卡片，请回复“确认入库”
  U-->>G: “确认入库”
  G->>M: erp_commit_purchase_in(confirmToken="tk_88a1")
  M->>E: ErpPurchaseInService.updatePurchaseInStatus(inId, 20)
  M-->>G: status=OK（已入库；后续付款仍由人操作）
```

---

## 5. RBAC 权限白名单与现有代码补齐清单

### 5.1 `ai_operator` 角色权限边界（在 `V60` 写入，后续可在「角色管理」随时勾选调整）

| 类别 | 菜单 / 权限归属 |
|---|---|
| **授予（可操作）** | • **AI 管理**：`31702 项目记忆`（`erp:ai-memory:query/update`，不含 `rollback`）<br/>• **劳务管理**：工人/班组/工种/记工日/工单详情的 `query/create/update`（含 `erp:work-log:query/create/update`，不授 `confirm/void` 或视需要仅用 `saveAndLockWorkLog` 置待确认状态 `5`）<br/>• **采购管理**：供应商/采购订单（`query/create/update/update-status`）/采购入库（`query/create/update` + 默认授予 `update-status` 以支持二次确认入库）<br/>• **库存管理**：项目库存/材料清单/库存批次/盘点/甲供入退的 `query/create/update`（不授破坏性删除）<br/>• **机械租赁 & 工程管理**：机械目录/台班记录（`query/create/update`）、每日计量/每日签证/计价清单（`query/create/update`）<br/>• **报销单**：仅 `erp:reimburse:query/create/update`<br/>• **财务只读**：应付管理、应收管理、成本与毛利、账户及收支总账的 `:query` |
| **物理禁止（不授予）** | • `erp:reimburse:approve / settle / unsettle / void`<br/>• `erp:payroll:confirm / pay / void`<br/>• `erp:fin-payment:*`、`erp:owner-receipt:*`、`erp:retention:*`、`erp:fund-transfer:*`、`erp:other-entry:*`、`erp:fin-invoice:*`<br/>• `erp:measurement:approve / void`<br/>• `31701 模型配置`、`31703 MCP 审计日志` |

### 5.2 现有代码极小补齐清单

核对当前 `backend/yudao-module-erp` 源码，各场景基础能力完备度极高，仅需补齐 **2 处轻量能力**：
1. **`ErpWorkLog` 挂载打卡原图附件**：
   - `ErpFinAttachmentDO` 与 `DocumentBizTypeConstants.WORK_LOG` 已存在，但 [ErpWorkLogController.java](file://wsl.localhost/Debian/home/marcus/project/my-workbench/backend/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/construction/controller/admin/labor/ErpWorkLogController.java) 与 [WorkLogSaveReqVO.java](file://wsl.localhost/Debian/home/marcus/project/my-workbench/backend/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/construction/controller/admin/labor/vo/worklog/WorkLogSaveReqVO.java) 尚未提供附件读写；
   - 参照 `ErpReimburseController` 做法：为 `WorkLogSaveReqVO` / `WorkLogRespVO` 补 `attachments` 字段，并增补 `/erp/work-log/attachment/create|delete|list`，使前端工单详情页可直接查看打卡合照。
2. **`ErpPurchaseIn` 多图送货单附件（可选增强）**：
   - [ErpPurchaseInSaveReqVO.java](file://wsl.localhost/Debian/home/marcus/project/my-workbench/backend/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/controller/admin/purchase/vo/in/ErpPurchaseInSaveReqVO.java#L70) 已有单图 `fileUrl`；若采购单多页拍照，可同步复用 `erp_fin_attachment(bizType = "PURCHASE_IN")` 存多图，主图同时回写 `fileUrl` 兼容原页面展示。

### 5.3 前置网关接入约定（以 Hermes 为例，不绑定具体实现）

前置网关仅需配置一处 MCP Server 连接（无需定制插件代码），外加约 20 行通用行为提示词（Skill）：
- **MCP 端点**：`http://127.0.0.1:48080/mcp`（Streamable HTTP），Header：`Authorization: Bearer ${ERP_MCP_API_KEY}`；
- **网关行为约定**：
  1. 任何涉及项目人员/物料/简称的操作，先调 `erp_memory_read` 获取上下文；遇到简称歧义必须追问用户，确认后再调 `erp_memory_upsert` 写入记忆；
  2. 收到打卡合照时**禁止消耗视觉识图算人头**，直接把原图路径传给 `erp_submit_daily_checkin` + 用户的缺勤/加班说明；
  3. 收到支付截图时抽取金额/时间/渠道后调用 `erp_create_reimburse_draft`，并如实传入 `ocrAmount` 供后端交叉校验；
  4. 收到采购清单图时先调用 `erp_prepare_purchase_and_in` 生成核对卡片，**必须等用户明确回复确认**后再调用 `erp_commit_purchase_in`。

---

## 6. 分阶段实施计划与验收清单

### Phase 1：底座、3 个管理页与 3 大核心场景（优先交付）
1. **Flyway 迁移 `V60__erp_ai_mcp_foundation.sql`**：
   - 建表 `erp_ai_model_config`、`erp_ai_mcp_log`；
   - 新增菜单 `31700–31703` 及按钮权限，并授权给角色 `1` / `300`；
   - 初始化 `ai_operator` 角色、`ai-gateway` 账号与白名单 `system_role_menu`。
2. **`yudao-module-mcp` 核心底座**：
   - 模块骨架 + `McpApiKeyAuthenticationFilter` + `McpAuditAspect`（`REQUIRES_NEW`）+ `McpMediaIngestService` + `McpIdempotencyService` + `McpConfirmTokenService`；
   - 模型配置 CRUD / 加密 / 连通性测试；
   - 项目记忆 `.md` 原子读写引擎 + 历史快照与回滚接口。
3. **3 大核心业务工具 + 财务只读**：
   - `ErpWorkLog` 补齐 `WORK_LOG` 附件挂载；
   - 落地记忆工具、主数据检索、每日打卡、报销建草稿、采购下单+两阶段确认入库、财务只读查询。
4. **前端 `AI 管理` 3 个页面**（`frontend/apps/web-antd/src/views/erp/ai/`）：
   - `model-config/index.vue`、`memory/index.vue`、`mcp-log/index.vue`（含详情抽屉原图预览与单据链接跳转）。
5. **Hermes 实机联调**：手机端实测“打卡图考勤 + 支付图报销 + 采购清单图入库 + 老王加班记忆沉淀”。

### Phase 2：全非财务域接管、批量引擎与 Web 端 AI 辅助
1. 补齐机械台班批量登记、甲供 A 料入库/退回、每日计量草稿、每日签证草稿；
2. 落地通用批量引擎 `erp_batch_preview / erp_batch_commit`；
3. 利用 Phase 1 已配置的「模型配置（`VISION_OCR`）」，在 Web 端报销/采购页面增加「上传截图自动填表」按钮，让电脑端也能复用模型配置。

### 验收清单（Acceptance Checklist）
- [ ] **权限隔离**：用 `ai-gateway` 身份尝试触发付款/报销审批/工资确认/修改模型配置，均返回 `403` 且 `erp_ai_mcp_log` 完整记录 `FORBIDDEN`；
- [ ] **路径防穿越**：传入白名单外路径（如 `/etc/passwd` 或 `../`）直接拦截拒绝并记审计；
- [ ] **采购算术与防篡改**：截图行小计或合计不平时 `erp_prepare_purchase_and_in` 返回 `VALIDATION_ERROR` 不入库；生成草稿后若人工改价再持旧 `confirmToken` 提交，`erp_commit_purchase_in` 拒绝执行；
- [ ] **记忆原子性与可回滚**：连续多次 `erp_memory_upsert` 不丢失其他章节与行，且 `.history/` 生成完整快照、前端点击可回滚；
- [ ] **审计可靠性**：故意触发参数异常或 `403` 越权，业务事务回滚但 `erp_ai_mcp_log` 中仍有完整入参、报错与原图记录。
