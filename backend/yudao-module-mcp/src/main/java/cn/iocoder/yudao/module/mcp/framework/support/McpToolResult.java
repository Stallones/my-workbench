package cn.iocoder.yudao.module.mcp.framework.support;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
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
    public static final String STATUS_IDEMPOTENT_HIT = "IDEMPOTENT_HIT";
    public static final String STATUS_NEED_CONFIRM = "NEED_CONFIRM";
    public static final String STATUS_AMBIGUOUS = "AMBIGUOUS";
    public static final String STATUS_VALIDATION_ERROR = "VALIDATION_ERROR";
    public static final String STATUS_FORBIDDEN = "FORBIDDEN";
    public static final String STATUS_ERROR = "ERROR";

    /**
     * 状态：OK / IDEMPOTENT_HIT / NEED_CONFIRM / AMBIGUOUS / VALIDATION_ERROR / FORBIDDEN / ERROR
     */
    private String status;

    /**
     * 标准错误码（仅失败响应填充，避免内部异常类名外泄）
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String errorCode;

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

    /**
     * 服务端当前日期（yyyy-MM-dd）
     */
    @Builder.Default
    private String serverDate = LocalDate.now().toString();

    @Data
    @Builder
    @NoArgsConstructor
    public static class BizRef {
        private String bizType;
        private Long bizId;
        private String bizNo;

        public BizRef(String bizType, Long bizId, String bizNo) {
            this.bizType = StrUtil.trimToNull(bizType);
            this.bizId = bizId;
            this.bizNo = StrUtil.trimToNull(bizNo);
        }

        public void setBizType(String bizType) {
            this.bizType = StrUtil.trimToNull(bizType);
        }

        public void setBizNo(String bizNo) {
            this.bizNo = StrUtil.trimToNull(bizNo);
        }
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
                .errorCode("VALIDATION_ERROR")
                .summary(summary)
                .build();
    }

    public static McpToolResult forbidden(String summary) {
        return McpToolResult.builder()
                .status(STATUS_FORBIDDEN)
                .errorCode("FORBIDDEN")
                .summary(summary)
                .build();
    }

    public static McpToolResult error(String summary) {
        return McpToolResult.builder()
                .status(STATUS_ERROR)
                .errorCode("INTERNAL_ERROR")
                .summary(summary)
                .build();
    }

}
