-- =============================================================================
-- V67: ERP Agent 会话上下文压缩元数据与思考过程持久化字段
--
-- 1. erp_agent_session 增加压缩次数、压缩分界 turn_id、最近压缩时间与真实 prompt_tokens 统计字段；
-- 2. erp_agent_turn_log 增加 thinking_text 字段，保证刷新/切换会话后思考过程仍可回溯展示；
-- 3. 全脚本可重复幂等执行。
-- =============================================================================

ALTER TABLE erp_agent_session
    ADD COLUMN IF NOT EXISTS compacted_count INTEGER NOT NULL DEFAULT 0;

ALTER TABLE erp_agent_session
    ADD COLUMN IF NOT EXISTS compacted_before_turn_id BIGINT NOT NULL DEFAULT 0;

ALTER TABLE erp_agent_session
    ADD COLUMN IF NOT EXISTS last_compacted_time TIMESTAMP;

ALTER TABLE erp_agent_session
    ADD COLUMN IF NOT EXISTS last_prompt_tokens INTEGER NOT NULL DEFAULT 0;

ALTER TABLE erp_agent_session
    ADD COLUMN IF NOT EXISTS last_usage_turn_id BIGINT NOT NULL DEFAULT 0;

COMMENT ON COLUMN erp_agent_session.compacted_count IS '累计上下文压缩次数';
COMMENT ON COLUMN erp_agent_session.compacted_before_turn_id IS '已压缩截止的 erp_agent_turn_log.id';
COMMENT ON COLUMN erp_agent_session.last_compacted_time IS '最近一次上下文压缩时间';
COMMENT ON COLUMN erp_agent_session.last_prompt_tokens IS '最近一次模型调用真实 input_tokens';
COMMENT ON COLUMN erp_agent_session.last_usage_turn_id IS '采集 last_prompt_tokens 时对应的 turn_log.id';

ALTER TABLE erp_agent_turn_log
    ADD COLUMN IF NOT EXISTS thinking_text TEXT NOT NULL DEFAULT '';

COMMENT ON COLUMN erp_agent_turn_log.thinking_text IS '模型推理/思考过程文本';
