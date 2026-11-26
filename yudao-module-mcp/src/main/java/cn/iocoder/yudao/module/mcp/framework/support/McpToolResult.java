package cn.iocoder.yudao.module.mcp.framework.support;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Collections;
import java.util.List;

/**
 * MCP 工具统一返回信封
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class McpToolResult {

    public static final String STATUS_OK = "OK";
    public static final String STATUS_NEED_CONFIRM = "NEED_CONFIRM";
    public static final String STATUS_AMBIGUOUS = "AMBIGUOUS";
    public static final String STATUS_VALIDATION_ERROR = "VALIDATION_ERROR";
    public static final String STATUS_FORBIDDEN = "FORBIDDEN";
    public static final String STATUS_ERROR = "ERROR";

    /**
     * 状态：OK / NEED_CONFIRM / AMBIGUOUS / VALIDATION_ERROR / FORBIDDEN / ERROR
     */
    private String status;

    /**
     * 人类可读的一句话总结
     */
    private String summary;

    /**
     * 关联业务单据引用
     */
    private BizRef bizRef;

    /**
     * 结构化返回数据
     */
    private Object data;

    /**
     * 歧义候选列表（status = AMBIGUOUS 时填充）
     */
    @Builder.Default
    private List<?> candidates = Collections.emptyList();

    /**
     * 告警列表
     */
    @Builder.Default
    private List<String> warnings = Collections.emptyList();

    /**
     * 两阶段确认令牌（status = NEED_CONFIRM 时填充）
     */
    private String confirmToken;

    /**
     * 追踪号
     */
    private String traceId;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BizRef {
        private String bizType;
        private Long bizId;
        private String bizNo;
    }

    public static McpToolResult ok(String summary, Object data) {
        return ok(summary, null, data, Collections.emptyList());
    }

    public static McpToolResult ok(String summary, BizRef bizRef, Object data) {
        return ok(summary, bizRef, data, Collections.emptyList());
    }

    public static McpToolResult ok(String summary, BizRef bizRef, Object data, List<String> warnings) {
        return McpToolResult.builder()
                .status(STATUS_OK)
                .summary(summary)
                .bizRef(bizRef)
                .data(data)
                .warnings(warnings != null ? warnings : Collections.emptyList())
                .build();
    }

    public static McpToolResult needConfirm(String summary, BizRef bizRef, Object data,
                                            String confirmToken, List<String> warnings) {
        return McpToolResult.builder()
                .status(STATUS_NEED_CONFIRM)
                .summary(summary)
                .bizRef(bizRef)
                .data(data)
                .confirmToken(confirmToken)
                .warnings(warnings != null ? warnings : Collections.emptyList())
                .build();
    }

    public static McpToolResult ambiguous(String summary, List<?> candidates) {
        return McpToolResult.builder()
                .status(STATUS_AMBIGUOUS)
                .summary(summary)
                .candidates(candidates != null ? candidates : Collections.emptyList())
                .build();
    }

    public static McpToolResult validationError(String summary) {
        return McpToolResult.builder()
                .status(STATUS_VALIDATION_ERROR)
                .summary(summary)
                .build();
    }

    public static McpToolResult forbidden(String summary) {
        return McpToolResult.builder()
                .status(STATUS_FORBIDDEN)
                .summary(summary)
                .build();
    }

    public static McpToolResult error(String summary) {
        return McpToolResult.builder()
                .status(STATUS_ERROR)
                .summary(summary)
                .build();
    }

}
