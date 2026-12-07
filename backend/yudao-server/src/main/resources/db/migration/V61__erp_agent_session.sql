-- =============================================================================
-- V61: ERP Agent 对话会话与轮次记录表 + AI 助手对话权限菜单
--
-- 1. 新增表：erp_agent_session（AgentScope 会话状态快照与元信息）、
--    erp_agent_turn_log（前端聊天记录与工具轨迹明细）及各自序列与局部索引；
-- 2. 新增按钮权限 31720（AI 助手对话，erp:ai-agent:chat），并授予角色 1（super_admin）与 300（erp）；
-- 3. 约定：erp_* 表无外键、无 tenant_id；局部索引带 WHERE deleted = 0；全脚本可重复幂等执行。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. Agent 会话表 erp_agent_session
-- ---------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS erp_agent_session_seq START 1;

CREATE TABLE IF NOT EXISTS erp_agent_session (
    id                BIGINT PRIMARY KEY,
    session_key       VARCHAR(64)  NOT NULL,                      -- 会话唯一键（如 ag_xxx）
    user_id           BIGINT       NOT NULL,                      -- 归属后台操作员 ID
    project_id        BIGINT,                                     -- 会话默认关联项目 ID
    title             VARCHAR(200) NOT NULL DEFAULT '新对话',      -- 会话标题
    model_config_id   BIGINT,                                     -- 关联使用的模型配置 ID
    state_json        TEXT         NOT NULL DEFAULT '{}',         -- AgentStateStore 序列化快照 JSON
    summary_text      TEXT         NOT NULL DEFAULT '',           -- 最近一次上下文压缩摘要
    message_count     INTEGER      NOT NULL DEFAULT 0,            -- AgentState 上下文消息数
    version           BIGINT       NOT NULL DEFAULT 0,            -- 乐观锁版本号
    last_active_time  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    creator           VARCHAR(64)  DEFAULT '',
    create_time       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater           VARCHAR(64)  DEFAULT '',
    update_time       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted           SMALLINT     NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_agent_session_key
    ON erp_agent_session (session_key)
    WHERE deleted = 0;

CREATE INDEX IF NOT EXISTS idx_erp_agent_session_user
    ON erp_agent_session (user_id, last_active_time DESC)
    WHERE deleted = 0;

COMMENT ON TABLE erp_agent_session IS 'ERP Agent 对话会话与工作记忆快照';
COMMENT ON COLUMN erp_agent_session.session_key IS '会话唯一键';
COMMENT ON COLUMN erp_agent_session.user_id IS '会话归属用户 ID';
COMMENT ON COLUMN erp_agent_session.state_json IS 'AgentScope AgentStateStore JSON 快照';

-- ---------------------------------------------------------------------------
-- 2. Agent 轮次聊天记录表 erp_agent_turn_log
-- ---------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS erp_agent_turn_log_seq START 1;

CREATE TABLE IF NOT EXISTS erp_agent_turn_log (
    id                BIGINT PRIMARY KEY,
    session_key       VARCHAR(64)  NOT NULL,                      -- 所属会话唯一键
    user_id           BIGINT       NOT NULL,                      -- 归属后台操作员 ID
    turn_index        INTEGER      NOT NULL DEFAULT 0,            -- 会话内顺序号
    role              VARCHAR(16)  NOT NULL,                      -- user / assistant
    content_text      TEXT         NOT NULL DEFAULT '',           -- 对话文本内容
    media_urls        JSONB,                                      -- 上传图片列表（JSONB 数组）
    tool_traces       JSONB,                                      -- 工具调用轨迹列表（JSONB 数组）
    status            VARCHAR(24)  NOT NULL DEFAULT 'SUCCESS',    -- SUCCESS / INTERRUPTED / FAILED
    model_name        VARCHAR(128) DEFAULT '',                    -- 响应模型标识
    provider          VARCHAR(32)  DEFAULT '',                    -- 模型供应商
    creator           VARCHAR(64)  DEFAULT '',
    create_time       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater           VARCHAR(64)  DEFAULT '',
    update_time       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted           SMALLINT     NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_erp_agent_turn_session
    ON erp_agent_turn_log (session_key, id ASC)
    WHERE deleted = 0;

CREATE INDEX IF NOT EXISTS idx_erp_agent_turn_user
    ON erp_agent_turn_log (user_id, session_key)
    WHERE deleted = 0;

COMMENT ON TABLE erp_agent_turn_log IS 'ERP Agent 对话展示消息与工具调用轨迹';

-- ---------------------------------------------------------------------------
-- 3. 菜单按钮权限：AI 助手对话（31720，挂在 AI 管理目录 31700 -> 模型配置 31701 下）
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES
  (31720, 'AI 助手对话', 'erp:ai-agent:chat', 3, 6, 31701, '', '',
   NULL, NULL, 0, true, true, true,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO UPDATE
SET name           = EXCLUDED.name,
    permission     = EXCLUDED.permission,
    type           = EXCLUDED.type,
    sort           = EXCLUDED.sort,
    parent_id      = EXCLUDED.parent_id,
    status         = 0,
    deleted        = 0,
    updater        = 'flyway',
    update_time    = CURRENT_TIMESTAMP;

-- 授予角色 1（super_admin）与 300（erp）
WITH target_grants AS (
    SELECT r.role_id, m.id AS menu_id
    FROM (VALUES (1::bigint), (300::bigint)) AS r(role_id)
    CROSS JOIN system_menu m
    WHERE m.id = 31720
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
-- 4. 重置相关 PostgreSQL 序列
-- ---------------------------------------------------------------------------
SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 31720), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 1), true);
SELECT setval('erp_agent_session_seq',
              COALESCE((SELECT MAX(id) FROM erp_agent_session), 1),
              (SELECT COUNT(*) > 0 FROM erp_agent_session));
SELECT setval('erp_agent_turn_log_seq',
              COALESCE((SELECT MAX(id) FROM erp_agent_turn_log), 1),
              (SELECT COUNT(*) > 0 FROM erp_agent_turn_log));
