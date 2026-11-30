package cn.iocoder.yudao.module.mcp.framework.support;

import cn.hutool.core.util.StrUtil;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * MCP 单次工具调用 ThreadLocal 上下文，供业务工具补充项目、单据、告警与媒体信息到审计日志
 */
public final class McpAuditContext {

    private static final ThreadLocal<ContextData> HOLDER = ThreadLocal.withInitial(ContextData::new);

    private McpAuditContext() {}

    @Data
    public static class ContextData {
        private String traceId;
        private String idempotencyKey = "";
        private boolean idempotentHit;
        private Long projectId;
        private String module = "";
        private String actionType = "";
        private String bizType = "";
        private Long bizId;
        private String bizNo;
        private final List<String> warnings = new ArrayList<>();
        private final List<Long> mediaFileIds = new ArrayList<>();
        private final List<String> mediaUrls = new ArrayList<>();
    }

    public static ContextData get() {
        return HOLDER.get();
    }

    public static void setTraceId(String traceId) {
        HOLDER.get().setTraceId(traceId);
    }

    public static String getTraceId() {
        return HOLDER.get().getTraceId();
    }

    public static void setIdempotencyKey(String key, boolean hit) {
        ContextData data = HOLDER.get();
        data.setIdempotencyKey(key != null ? key : "");
        data.setIdempotentHit(hit);
    }

    public static void setProjectId(Long projectId) {
        HOLDER.get().setProjectId(projectId);
    }

    public static void setModule(String module) {
        if (module != null && !module.isBlank()) {
            HOLDER.get().setModule(module.trim());
        }
    }

    public static void setActionType(String actionType) {
        if (actionType != null && !actionType.isBlank()) {
            HOLDER.get().setActionType(actionType.trim());
        }
    }

    public static void setBizRef(String bizType, Long bizId, String bizNo) {
        ContextData data = HOLDER.get();
        if (bizType != null) {
            data.setBizType(StrUtil.trimToNull(bizType));
            data.setBizNo(StrUtil.trimToNull(bizNo));
        } else if (bizNo != null) {
            data.setBizNo(StrUtil.trimToNull(bizNo));
        }
        if (bizId != null) {
            data.setBizId(bizId);
        }
    }

    public static void addWarning(String warning) {
        if (warning != null && !warning.isBlank()) {
            HOLDER.get().getWarnings().add(warning);
        }
    }

    public static void addMedia(Long fileId, String url) {
        ContextData data = HOLDER.get();
        if (fileId != null) {
            data.getMediaFileIds().add(fileId);
        }
        if (url != null && !url.isBlank()) {
            data.getMediaUrls().add(url);
        }
    }

    public static void clear() {
        HOLDER.remove();
    }

}
