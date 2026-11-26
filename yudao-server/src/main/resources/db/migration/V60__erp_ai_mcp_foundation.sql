-- =============================================================================
-- V60: ERP AI 与 MCP 接入模块底座（数据表、AI 管理菜单、ai_operator 角色与 ai-gateway 账号）
--
-- 1. 新增表：erp_ai_model_config（模型配置）、erp_ai_mcp_log（MCP 审计日志）及各自序列与局部索引；
-- 2. 新增菜单：31700–31719（「AI 管理」目录 + 模型配置 / 项目记忆 / MCP 审计日志 + 按钮），
--    并幂等授予角色 1（super_admin）与 300（erp）；
-- 3. 新增专用角色 ai_operator 与专用不可密码登录账号 ai-gateway 并绑定；
-- 4. 按 RBAC 白名单精确授予 ai_operator 非财务读写、报销建草稿（query/create/update）、
--    财务只读（query）及项目记忆读写（31700/31702/31716/31717）权限；
--    物理隔离财务写/审/过账、模型配置、记忆回滚、审计日志权限；
-- 5. 重置相关 PostgreSQL 序列。
--
-- 约定：erp_* 表无外键、无 tenant_id；局部索引带 WHERE deleted = 0；全脚本可重复幂等执行。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. 模型配置表 erp_ai_model_config
-- ---------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS erp_ai_model_config_seq START 1;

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

COMMENT ON TABLE erp_ai_model_config IS 'ERP AI 模型配置';
COMMENT ON COLUMN erp_ai_model_config.provider IS '供应商类型：OPENAI_COMPAT / GEMINI / ANTHROPIC / OLLAMA';
COMMENT ON COLUMN erp_ai_model_config.purpose IS '用途：GENERAL / VISION_OCR / TEXT_EXTRACT / EMBEDDING';
COMMENT ON COLUMN erp_ai_model_config.api_key_encrypted IS 'AES-256-GCM 密文；主密钥取环境变量 AI_CRYPTO_KEY';
COMMENT ON COLUMN erp_ai_model_config.is_default IS '同 purpose 下默认启用模型';

-- ---------------------------------------------------------------------------
-- 2. MCP 审计日志表 erp_ai_mcp_log
-- ---------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS erp_ai_mcp_log_seq START 1;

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

CREATE INDEX IF NOT EXISTS idx_erp_ai_mcp_log_time
    ON erp_ai_mcp_log (create_time DESC) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_ai_mcp_log_project
    ON erp_ai_mcp_log (project_id, create_time DESC) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_ai_mcp_log_status_tool
    ON erp_ai_mcp_log (status, tool_name) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_ai_mcp_log_biz
    ON erp_ai_mcp_log (biz_type, biz_id) WHERE deleted = 0 AND biz_id IS NOT NULL;

COMMENT ON TABLE erp_ai_mcp_log IS 'ERP MCP 工具调用审计日志';
COMMENT ON COLUMN erp_ai_mcp_log.status IS '执行状态：SUCCESS / NEED_CONFIRM / AMBIGUOUS / VALIDATION_ERROR / FORBIDDEN / FAILED / IDEMPOTENT_HIT';

-- ---------------------------------------------------------------------------
-- 3. 菜单：AI 管理（31700–31719）
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES
  (31700, 'AI 管理', '', 1, 90, 0, '/ai', 'ep:cpu',
   '', '', 0, true, true, true,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31701, '模型配置', 'erp:ai-model:query', 2, 1, 31700, 'model-config', 'ep:setting',
   'erp/ai/model-config/index', 'ErpAiModelConfig', 0, true, true, false,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31711, '模型查询', 'erp:ai-model:query', 3, 1, 31701, '', '',
   NULL, NULL, 0, true, true, true,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31712, '模型新增', 'erp:ai-model:create', 3, 2, 31701, '', '',
   NULL, NULL, 0, true, true, true,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31713, '模型修改', 'erp:ai-model:update', 3, 3, 31701, '', '',
   NULL, NULL, 0, true, true, true,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31714, '模型删除', 'erp:ai-model:delete', 3, 4, 31701, '', '',
   NULL, NULL, 0, true, true, true,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31715, '模型连通测试', 'erp:ai-model:test', 3, 5, 31701, '', '',
   NULL, NULL, 0, true, true, true,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31702, '项目记忆', 'erp:ai-memory:query', 2, 2, 31700, 'memory', 'ep:notebook',
   'erp/ai/memory/index', 'ErpAiMemory', 0, true, true, false,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31716, '记忆查询', 'erp:ai-memory:query', 3, 1, 31702, '', '',
   NULL, NULL, 0, true, true, true,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31717, '记忆编辑保存', 'erp:ai-memory:update', 3, 2, 31702, '', '',
   NULL, NULL, 0, true, true, true,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31718, '记忆快照回滚', 'erp:ai-memory:rollback', 3, 3, 31702, '', '',
   NULL, NULL, 0, true, true, true,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31703, 'MCP 审计日志', 'erp:ai-mcp-log:query', 2, 3, 31700, 'mcp-log', 'ep:document',
   'erp/ai/mcp-log/index', 'ErpAiMcpLog', 0, true, true, false,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31719, '审计日志查询', 'erp:ai-mcp-log:query', 3, 1, 31703, '', '',
   NULL, NULL, 0, true, true, true,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO UPDATE
SET name           = EXCLUDED.name,
    permission     = EXCLUDED.permission,
    type           = EXCLUDED.type,
    sort           = EXCLUDED.sort,
    parent_id      = EXCLUDED.parent_id,
    path           = EXCLUDED.path,
    icon           = EXCLUDED.icon,
    component      = EXCLUDED.component,
    component_name = EXCLUDED.component_name,
    status         = 0,
    visible        = EXCLUDED.visible,
    keep_alive     = EXCLUDED.keep_alive,
    always_show    = EXCLUDED.always_show,
    deleted        = 0,
    updater        = 'flyway',
    update_time    = CURRENT_TIMESTAMP;

-- ---------------------------------------------------------------------------
-- 4. 全部 31700–31719 授予角色 1（super_admin）与 300（erp）
-- ---------------------------------------------------------------------------
WITH target_grants AS (
    SELECT r.role_id, m.id AS menu_id
    FROM (VALUES (1::bigint), (300::bigint)) AS r(role_id)
    CROSS JOIN system_menu m
    WHERE m.id BETWEEN 31700 AND 31719
      AND m.deleted = 0
      AND EXISTS (SELECT 1 FROM system_role sr WHERE sr.id = r.role_id AND sr.deleted = 0)
      AND NOT EXISTS (
        SELECT 1 FROM system_role_menu rm
        WHERE rm.role_id = r.role_id AND rm.menu_id = m.id AND rm.deleted = 0
      )
),
ordered_grants AS (
    SELECT role_id, menu_id, ROW_NUMBER() OVER (ORDER BY role_id, menu_id) AS seq
    FROM target_grants
),
id_base AS (
    SELECT COALESCE(MAX(id), 0) AS base_id FROM system_role_menu
)
INSERT INTO system_role_menu (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT id_base.base_id + ordered_grants.seq,
       ordered_grants.role_id,
       ordered_grants.menu_id,
       'flyway',
       CURRENT_TIMESTAMP,
       'flyway',
       CURRENT_TIMESTAMP,
       0,
       1
FROM ordered_grants
CROSS JOIN id_base;

-- ---------------------------------------------------------------------------
-- 5. 幂等创建角色 ai_operator 与专用网关账号 ai-gateway
-- ---------------------------------------------------------------------------
SELECT setval('system_role_seq', COALESCE((SELECT MAX(id) FROM system_role), 162), true);
SELECT setval('system_users_seq', COALESCE((SELECT MAX(id) FROM system_users), 1), true);
SELECT setval('system_user_role_seq', COALESCE((SELECT MAX(id) FROM system_user_role), 1), true);

INSERT INTO system_role (id, name, code, sort, data_scope, data_scope_dept_ids, status, type,
                         remark, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT nextval('system_role_seq'), 'AI 操作员', 'ai_operator', 10, 1, '', 0, 2,
       'AI 网关专用操作员角色（物理隔离财务写/审/过账与模型密钥管理）',
       'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, 1
WHERE NOT EXISTS (
    SELECT 1 FROM system_role WHERE code = 'ai_operator' AND deleted = 0
);

INSERT INTO system_users (id, username, password, nickname, remark, dept_id, post_ids,
                          email, mobile, sex, avatar, status,
                          creator, create_time, updater, update_time, deleted, tenant_id)
SELECT nextval('system_users_seq'), 'ai-gateway', '!LOCKED_AI_GATEWAY_NO_PASSWORD_LOGIN!', 'AI 网关',
       '本地 MCP 网关专用虚拟账号，禁止密码登录', NULL, NULL,
       '', '', 0, '', 0,
       'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, 1
WHERE NOT EXISTS (
    SELECT 1 FROM system_users WHERE username = 'ai-gateway' AND deleted = 0
);

INSERT INTO system_user_role (id, user_id, role_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT nextval('system_user_role_seq'), u.id, r.id,
       'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, 1
FROM system_users u
JOIN system_role r ON r.code = 'ai_operator' AND r.deleted = 0
WHERE u.username = 'ai-gateway' AND u.deleted = 0
  AND NOT EXISTS (
    SELECT 1 FROM system_user_role ur
    WHERE ur.user_id = u.id AND ur.role_id = r.id AND ur.deleted = 0
  );

-- ---------------------------------------------------------------------------
-- 6. 精确授予 ai_operator 白名单菜单与按钮权限
--    说明：
--      - AI 管理：仅 31700 / 31702 / 31716 / 31717（严禁 31701/31711-31715/31718/31703/31719）
--      - 劳务/采购订单+入库(含 update-status)/库存/机械台班/工程计量签证计价：非财务读写
--      - 报销：仅 erp:reimburse:query/create/update（严禁 approve/settle/unsettle/void/pay/delete）
--      - 财务只读：统计首页、应付、应收、成本与毛利、账户与收支总账、工资的 :query
--      - 严禁授予：erp:payroll:confirm/pay/void、erp:fin-payment:* / erp:payment:*、
--        erp:owner-receipt:*、erp:retention:*、erp:fund-transfer:* / erp:account:transfer:*、
--        erp:other-entry:* / erp:fund-ledger:entry:*、erp:fin-invoice:*、erp:measurement:approve/void
-- ---------------------------------------------------------------------------
WITH ai_whitelist(menu_id) AS (
    VALUES
      -- AI 管理（仅项目记忆查询与编辑保存）
      (31700::bigint), (31702::bigint), (31716::bigint), (31717::bigint),
      -- ERP 根与首页统计（只读）
      (597::bigint), (736::bigint),
      -- 项目管理（只读）
      (31000::bigint), (31001::bigint), (31002::bigint),
      (31100::bigint), (31105::bigint), (31109::bigint), (31112::bigint), (31115::bigint), (31300::bigint),
      -- 劳务管理（工人/班组/工种/记工 query/create/update；不含 delete/confirm/void/sensitive）
      (31010::bigint),
      (31011::bigint), (31118::bigint), (31119::bigint), (31120::bigint),
      (31012::bigint), (31124::bigint), (31125::bigint), (31126::bigint),
      (31013::bigint), (31128::bigint), (31129::bigint), (31130::bigint),
      (31014::bigint), (31018::bigint), (31136::bigint), (31137::bigint), (31138::bigint),
      -- 供应商 & 采购管理（供应商/物料清单/采购订单含 update-status/采购入库含 update-status；采购退货只读）
      (31683::bigint), (638::bigint), (639::bigint), (640::bigint),
      (636::bigint),
      (31630::bigint), (31631::bigint), (31632::bigint), (31633::bigint),
      (700::bigint), (31691::bigint), (701::bigint), (702::bigint), (703::bigint), (706::bigint),
      (707::bigint), (708::bigint), (709::bigint), (710::bigint), (713::bigint),
      (714::bigint), (715::bigint),
      -- 库存管理（仓库/甲供库存/物料库存/库存批次/消耗台账只读）
      (617::bigint),
      (618::bigint), (619::bigint),
      (31401::bigint), (31410::bigint),
      (31694::bigint),
      (31402::bigint), (31413::bigint),
      (31404::bigint), (31419::bigint),
      -- 机械租赁（机械目录/台班记录 query/create/update；不含 delete/confirm/void）
      (31550::bigint),
      (31551::bigint), (31560::bigint), (31561::bigint),
      (31552::bigint), (31563::bigint), (31564::bigint),
      -- 工程管理（计价清单/甲供入库/甲供退回/每日签证/每日计量 query/create/update；盘点新增；月度计量只读）
      (31500::bigint),
      (31660::bigint), (31661::bigint), (31663::bigint), (31664::bigint),
      (31403::bigint), (31692::bigint), (31414::bigint), (31415::bigint), (31416::bigint),
      (31405::bigint), (31693::bigint), (31420::bigint), (31421::bigint), (31422::bigint),
      (31601::bigint), (31610::bigint), (31611::bigint),
      (31670::bigint), (31671::bigint), (31672::bigint), (31673::bigint),
      (31695::bigint), (31641::bigint),
      (31041::bigint), (31304::bigint),
      -- 报销管理（仅 query/create/update）
      (31021::bigint), (31200::bigint), (31201::bigint), (31202::bigint),
      -- 财务管理（仅只读 :query：应付、应收、工资、成本与毛利、账户与收支总账）
      (31020::bigint),
      (637::bigint), (680::bigint),
      (31680::bigint), (681::bigint), (31213::bigint), (31023::bigint),
      (31650::bigint), (31311::bigint),
      (31651::bigint), (31514::bigint), (31142::bigint),
      (31652::bigint), (31515::bigint), (31516::bigint), (31215::bigint)
),
target_ai_grants AS (
    SELECT r.id AS role_id, w.menu_id
    FROM system_role r
    CROSS JOIN ai_whitelist w
    WHERE r.code = 'ai_operator'
      AND r.deleted = 0
      AND EXISTS (
        SELECT 1 FROM system_menu m
        WHERE m.id = w.menu_id AND m.deleted = 0 AND m.status = 0
      )
      AND NOT EXISTS (
        SELECT 1 FROM system_role_menu rm
        WHERE rm.role_id = r.id AND rm.menu_id = w.menu_id AND rm.deleted = 0
      )
),
ordered_ai_grants AS (
    SELECT role_id, menu_id, ROW_NUMBER() OVER (ORDER BY menu_id) AS seq
    FROM target_ai_grants
),
id_base AS (
    SELECT COALESCE(MAX(id), 0) AS base_id FROM system_role_menu
)
INSERT INTO system_role_menu (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT id_base.base_id + ordered_ai_grants.seq,
       ordered_ai_grants.role_id,
       ordered_ai_grants.menu_id,
       'flyway',
       CURRENT_TIMESTAMP,
       'flyway',
       CURRENT_TIMESTAMP,
       0,
       1
FROM ordered_ai_grants
CROSS JOIN id_base;

-- ---------------------------------------------------------------------------
-- 7. 重置相关 PostgreSQL 序列
-- ---------------------------------------------------------------------------
SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 31719), true);
SELECT setval('system_role_seq', COALESCE((SELECT MAX(id) FROM system_role), 300), true);
SELECT setval('system_users_seq', COALESCE((SELECT MAX(id) FROM system_users), 1), true);
SELECT setval('system_user_role_seq', COALESCE((SELECT MAX(id) FROM system_user_role), 1), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 1), true);
SELECT setval('erp_ai_model_config_seq',
              COALESCE((SELECT MAX(id) FROM erp_ai_model_config), 1),
              (SELECT COUNT(*) > 0 FROM erp_ai_model_config));
SELECT setval('erp_ai_mcp_log_seq',
              COALESCE((SELECT MAX(id) FROM erp_ai_mcp_log), 1),
              (SELECT COUNT(*) > 0 FROM erp_ai_mcp_log));
