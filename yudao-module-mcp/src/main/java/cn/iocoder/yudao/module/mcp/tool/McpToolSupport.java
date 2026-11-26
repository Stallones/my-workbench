package cn.iocoder.yudao.module.mcp.tool;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpIdempotencyService;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Optional;

/**
 * MCP 业务工具共享辅助方法
 */
final class McpToolSupport {

    private McpToolSupport() {
    }

    static void requirePermission(SecurityFrameworkService securityFrameworkService, String permission) {
        if (securityFrameworkService == null || !securityFrameworkService.hasPermission(permission)) {
            throw new AccessDeniedException("缺少操作权限：" + permission);
        }
    }

    static boolean hasPermission(SecurityFrameworkService securityFrameworkService, String permission) {
        return securityFrameworkService != null && securityFrameworkService.hasPermission(permission);
    }

    static Optional<McpToolResult> getCached(McpIdempotencyService idempotencyService,
                                             String toolName, String idempotencyKey) {
        if (idempotencyService == null || StrUtil.isBlank(idempotencyKey)) {
            return Optional.empty();
        }
        Optional<McpToolResult> cached = idempotencyService.getCachedResult(toolName, idempotencyKey);
        cached.ifPresent(result -> {
            if (result.getBizRef() != null) {
                McpToolResult.BizRef ref = result.getBizRef();
                McpAuditContext.setBizRef(ref.getBizType(), ref.getBizId(), ref.getBizNo());
            }
        });
        return cached;
    }

    static McpToolResult cacheAndReturn(McpIdempotencyService idempotencyService,
                                        String toolName, String idempotencyKey, McpToolResult result) {
        if (idempotencyService != null && StrUtil.isNotBlank(idempotencyKey) && result != null
                && (McpToolResult.STATUS_OK.equals(result.getStatus())
                || McpToolResult.STATUS_NEED_CONFIRM.equals(result.getStatus()))) {
            idempotencyService.cacheResult(toolName, idempotencyKey, result);
        }
        return result;
    }

    static LocalDate parseDate(String raw, LocalDate defaultValue) {
        if (StrUtil.isBlank(raw)) {
            return defaultValue;
        }
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("日期格式不正确（应为 yyyy-MM-dd）：" + raw);
        }
    }

    static LocalDateTime parseDateTime(String raw, LocalDateTime defaultValue) {
        if (StrUtil.isBlank(raw)) {
            return defaultValue;
        }
        String trimmed = raw.trim().replace(' ', 'T');
        try {
            if (trimmed.length() == 10) {
                return LocalDate.parse(trimmed).atStartOfDay();
            }
            return LocalDateTime.parse(trimmed);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("时间格式不正确（应为 yyyy-MM-ddTHH:mm:ss 或 yyyy-MM-dd）：" + raw);
        }
    }

    static BigDecimal toBigDecimal(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof BigDecimal bd) {
            return bd;
        }
        if (value instanceof Number n) {
            return new BigDecimal(n.toString());
        }
        String s = value.toString().trim();
        return StrUtil.isBlank(s) ? null : new BigDecimal(s);
    }

    static Long toLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number n) {
            return n.longValue();
        }
        String s = value.toString().trim();
        return StrUtil.isBlank(s) ? null : Long.parseLong(s);
    }

    static Integer toInteger(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number n) {
            return n.intValue();
        }
        String s = value.toString().trim();
        return StrUtil.isBlank(s) ? null : Integer.parseInt(s);
    }

    static Boolean toBoolean(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Boolean b) {
            return b;
        }
        String s = value.toString().trim();
        return StrUtil.isBlank(s) ? null : Boolean.parseBoolean(s);
    }

    static String toStr(Object value) {
        return value == null ? null : value.toString();
    }

}
