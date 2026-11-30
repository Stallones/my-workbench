package cn.iocoder.yudao.module.agent.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * Agent 模块错误码枚举类
 *
 * 使用 1-031-130-000 ~ 1-031-130-999 段
 */
public interface AgentErrorCodeConstants {

    ErrorCode AGENT_SESSION_NOT_EXISTS = new ErrorCode(1_031_130_000, "对话会话不存在");
    ErrorCode AGENT_SESSION_FORBIDDEN = new ErrorCode(1_031_130_001, "无权访问该对话会话");
    ErrorCode AGENT_SESSION_BUSY = new ErrorCode(1_031_130_002, "当前会话正在生成回复，请等待完成或先停止生成");
    ErrorCode AGENT_CHAT_EMPTY_INPUT = new ErrorCode(1_031_130_003, "消息内容与图片不能同时为空");
    ErrorCode AGENT_MODEL_NOT_READY = new ErrorCode(1_031_130_004, "未配置启用的默认模型，请先在「AI 管理 → 模型配置」中启用");

}
