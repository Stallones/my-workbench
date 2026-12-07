-- =============================================================================
-- V62: ERP AI 模型配置新增上下文窗口与思考强度字段
--
-- 1. erp_ai_model_config 增加 context_window（上下文窗口大小）与 reasoning_effort（思考强度）；
-- 2. 更新字段注释（主配置供应商收敛为 OPENAI_COMPAT / DEEPSEEK）；
-- 3. 全脚本可重复幂等执行。
-- =============================================================================

ALTER TABLE erp_ai_model_config
    ADD COLUMN IF NOT EXISTS context_window INTEGER NOT NULL DEFAULT 32768;

ALTER TABLE erp_ai_model_config
    ADD COLUMN IF NOT EXISTS reasoning_effort VARCHAR(16) NOT NULL DEFAULT 'NONE';

COMMENT ON COLUMN erp_ai_model_config.provider IS '供应商类型：OPENAI_COMPAT / DEEPSEEK';
COMMENT ON COLUMN erp_ai_model_config.context_window IS '模型上下文窗口大小（token，默认 32768）';
COMMENT ON COLUMN erp_ai_model_config.reasoning_effort IS '思考强度：NONE / LOW / MEDIUM / HIGH';
