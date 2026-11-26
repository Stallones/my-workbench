package cn.iocoder.yudao.module.mcp.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * MCP 审计状态枚举
 */
@Getter
@AllArgsConstructor
public enum McpAuditStatusEnum {

    SUCCESS("SUCCESS", "成功"),
    NEED_CONFIRM("NEED_CONFIRM", "待确认"),
    AMBIGUOUS("AMBIGUOUS", "存在歧义"),
    VALIDATION_ERROR("VALIDATION_ERROR", "校验失败"),
    FORBIDDEN("FORBIDDEN", "越权拦截"),
    FAILED("FAILED", "执行失败"),
    IDEMPOTENT_HIT("IDEMPOTENT_HIT", "命中幂等缓存");

    private final String code;
    private final String name;

}
