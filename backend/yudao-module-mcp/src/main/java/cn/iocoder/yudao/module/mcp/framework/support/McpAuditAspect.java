package cn.iocoder.yudao.module.mcp.framework.support;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.exceptions.ExceptionUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.module.mcp.dal.dataobject.log.ErpAiMcpLogDO;
import cn.iocoder.yudao.module.mcp.enums.McpAuditStatusEnum;
import cn.iocoder.yudao.module.mcp.service.log.ErpAiMcpLogService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.annotation.Order;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.*;

/**
 * MCP 工具统一审计切面：环绕 @McpAudit / @Tool 执行，使用 REQUIRES_NEW 独立事务 100% 留痕
 *
 * 优先级高于 Spring Security @PreAuthorize（AuthorizationInterceptorsOrder.PRE_AUTHORIZE ≈ 500）与 @Transactional，
 * 确保鉴权拒绝（AccessDeniedException）或事务回滚时审计日志仍能可靠落库。
 */
@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 50)
@Slf4j
@RequiredArgsConstructor
public class McpAuditAspect {

    private static final Set<String> SENSITIVE_KEYS = Set.of(
            "password", "apikey", "api_key", "secret", "token", "authorization", "cryptokey",
            "bankaccount", "bank_account", "idcard", "id_card", "mobile", "phone",
            "taxno", "tax_no", "taxpayer", "accountno", "account_no", "cardno", "card_no"
    );

    private final ErpAiMcpLogService mcpLogService;

    @Around("@annotation(cn.iocoder.yudao.module.mcp.framework.support.McpAudit) || @annotation(org.springframework.ai.tool.annotation.Tool)")
    public Object aroundMcpTool(ProceedingJoinPoint joinPoint) throws Throwable {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        McpAudit mcpAudit = AnnotatedElementUtils.findMergedAnnotation(method, McpAudit.class);
        Tool toolAnno = AnnotatedElementUtils.findMergedAnnotation(method, Tool.class);

        String toolName = resolveToolName(method, mcpAudit, toolAnno);
        String module = mcpAudit != null ? mcpAudit.module() : "GENERAL";
        String actionType = mcpAudit != null ? mcpAudit.actionType() : "READ";
        String defaultBizType = mcpAudit != null ? mcpAudit.bizType() : "";

        String traceId = resolveTraceId();
        McpAuditContext.setTraceId(traceId);
        String clientIp = resolveClientIp();
        Map<String, Object> sanitizedArgs = sanitizeArgs(signature.getParameterNames(), joinPoint.getArgs());

        long startNanos = System.nanoTime();
        String status = McpAuditStatusEnum.SUCCESS.getCode();
        Integer errorCode = null;
        String errorMessage = null;
        String responseSummary = "";
        Object responseData = null;
        McpToolResult.BizRef resultBizRef = null;
        List<String> resultWarnings = null;

        try {
            Object result = joinPoint.proceed();
            if (result instanceof McpToolResult toolResult) {
                if (StrUtil.isBlank(toolResult.getTraceId())) {
                    toolResult.setTraceId(traceId);
                }
                if (StrUtil.isBlank(toolResult.getServerDate())) {
                    toolResult.setServerDate(java.time.LocalDate.now().toString());
                }
                McpAuditContext.ContextData ctxSnapshot = McpAuditContext.get();
                if (toolResult.getBizRef() == null && StrUtil.isNotBlank(ctxSnapshot.getBizType())) {
                    toolResult.setBizRef(new McpToolResult.BizRef(
                            ctxSnapshot.getBizType(), ctxSnapshot.getBizId(), StrUtil.trimToNull(ctxSnapshot.getBizNo())));
                } else if (toolResult.getBizRef() != null) {
                    toolResult.getBizRef().setBizNo(toolResult.getBizRef().getBizNo());
                }
                status = mapToolResultStatus(toolResult.getStatus(), ctxSnapshot.isIdempotentHit());
                responseSummary = StrUtil.maxLength(StrUtil.emptyToDefault(toolResult.getSummary(), ""), 980);
                responseData = toolResult.getData();
                resultBizRef = toolResult.getBizRef();
                resultWarnings = toolResult.getWarnings();
            } else if (result != null) {
                responseSummary = StrUtil.maxLength(String.valueOf(result), 980);
            }
            return result;
        } catch (AccessDeniedException ex) {
            status = McpAuditStatusEnum.FORBIDDEN.getCode();
            errorCode = 403;
            errorMessage = ex.getMessage();
            responseSummary = StrUtil.maxLength("权限不足：" + StrUtil.emptyToDefault(ex.getMessage(), "Access Denied"), 980);
            throw ex;
        } catch (ServiceException ex) {
            status = McpAuditStatusEnum.VALIDATION_ERROR.getCode();
            errorCode = ex.getCode();
            errorMessage = ex.getMessage();
            responseSummary = StrUtil.maxLength(StrUtil.emptyToDefault(ex.getMessage(), "业务校验异常"), 980);
            throw ex;
        } catch (IllegalArgumentException ex) {
            status = McpAuditStatusEnum.VALIDATION_ERROR.getCode();
            errorCode = 400;
            errorMessage = ex.getMessage();
            responseSummary = StrUtil.maxLength(StrUtil.emptyToDefault(ex.getMessage(), "参数不合法"), 980);
            throw ex;
        } catch (Throwable ex) {
            status = McpAuditStatusEnum.FAILED.getCode();
            errorCode = 500;
            errorMessage = ExceptionUtil.stacktraceToString(ex, 4000);
            Throwable root = ExceptionUtil.getRootCause(ex);
            String cleanMsg = root != null ? root.getMessage() : ex.getMessage();
            responseSummary = StrUtil.maxLength(StrUtil.blankToDefault(cleanMsg, "系统执行异常"), 980);
            throw ex;
        } finally {
            int durationMs = (int) Math.min(Integer.MAX_VALUE, (System.nanoTime() - startNanos) / 1_000_000L);
            try {
                McpAuditContext.ContextData ctx = McpAuditContext.get();
                List<String> mergedWarnings = mergeWarnings(ctx.getWarnings(), resultWarnings);
                String effectiveModule = StrUtil.blankToDefault(ctx.getModule(), module);
                String effectiveActionType = StrUtil.blankToDefault(ctx.getActionType(), actionType);
                String bizType = StrUtil.blankToDefault(
                        resultBizRef != null ? resultBizRef.getBizType() : null,
                        StrUtil.blankToDefault(ctx.getBizType(), defaultBizType));
                Long bizId = resultBizRef != null && resultBizRef.getBizId() != null ? resultBizRef.getBizId() : ctx.getBizId();
                String bizNo = StrUtil.blankToDefault(
                        resultBizRef != null ? resultBizRef.getBizNo() : null,
                        ctx.getBizNo());

                ErpAiMcpLogDO logDO = ErpAiMcpLogDO.builder()
                        .traceId(traceId)
                        .idempotencyKey(StrUtil.emptyToDefault(ctx.getIdempotencyKey(), ""))
                        .clientIp(clientIp)
                        .toolName(toolName)
                        .module(effectiveModule)
                        .actionType(effectiveActionType)
                        .projectId(ctx.getProjectId())
                        .bizType(StrUtil.emptyToDefault(bizType, ""))
                        .bizId(bizId)
                        .bizNo(StrUtil.emptyToDefault(bizNo, ""))
                        .requestArgs(sanitizedArgs)
                        .responseSummary(responseSummary)
                        .responseData(sanitizeValue("responseData", responseData))
                        .warnings(mergedWarnings)
                        .mediaFileIds(new ArrayList<>(ctx.getMediaFileIds()))
                        .mediaUrls(new ArrayList<>(ctx.getMediaUrls()))
                        .status(status)
                        .errorCode(errorCode)
                        .errorMessage(errorMessage)
                        .durationMs(durationMs)
                        .build();
                mcpLogService.recordLogInNewTx(logDO);
            } catch (Throwable auditEx) {
                log.error("[McpAudit][写入审计日志失败, tool={}, traceId={}]", toolName, traceId, auditEx);
            } finally {
                McpAuditContext.clear();
            }
        }
    }

    private String resolveToolName(Method method, McpAudit mcpAudit, Tool toolAnno) {
        if (mcpAudit != null && StrUtil.isNotBlank(mcpAudit.toolName())) {
            return mcpAudit.toolName();
        }
        if (toolAnno != null && StrUtil.isNotBlank(toolAnno.name())) {
            return toolAnno.name();
        }
        return method.getName();
    }

    private String resolveTraceId() {
        String existing = McpAuditContext.getTraceId();
        if (StrUtil.isNotBlank(existing)) {
            return existing;
        }
        HttpServletRequest request = ServletUtils.getRequest();
        if (request != null) {
            String headerTrace = request.getHeader("X-Trace-Id");
            if (StrUtil.isNotBlank(headerTrace)) {
                return StrUtil.maxLength(headerTrace.trim(), 60);
            }
        }
        return "mcp-" + IdUtil.fastSimpleUUID().substring(0, 16);
    }

    private String resolveClientIp() {
        HttpServletRequest request = ServletUtils.getRequest();
        if (request == null) {
            return "";
        }
        return StrUtil.emptyToDefault(request.getRemoteAddr(), "");
    }

    private String mapToolResultStatus(String resultStatus, boolean idempotentHit) {
        if (idempotentHit || McpToolResult.STATUS_IDEMPOTENT_HIT.equals(resultStatus)) {
            return McpAuditStatusEnum.IDEMPOTENT_HIT.getCode();
        }
        if (McpToolResult.STATUS_OK.equals(resultStatus)) {
            return McpAuditStatusEnum.SUCCESS.getCode();
        }
        if (McpToolResult.STATUS_NEED_CONFIRM.equals(resultStatus)) {
            return McpAuditStatusEnum.NEED_CONFIRM.getCode();
        }
        if (McpToolResult.STATUS_AMBIGUOUS.equals(resultStatus)) {
            return McpAuditStatusEnum.AMBIGUOUS.getCode();
        }
        if (McpToolResult.STATUS_VALIDATION_ERROR.equals(resultStatus)) {
            return McpAuditStatusEnum.VALIDATION_ERROR.getCode();
        }
        if (McpToolResult.STATUS_FORBIDDEN.equals(resultStatus)) {
            return McpAuditStatusEnum.FORBIDDEN.getCode();
        }
        return McpAuditStatusEnum.FAILED.getCode();
    }

    private List<String> mergeWarnings(List<String> ctxWarnings, List<String> resultWarnings) {
        LinkedHashSet<String> set = new LinkedHashSet<>();
        if (CollUtil.isNotEmpty(ctxWarnings)) {
            set.addAll(ctxWarnings);
        }
        if (CollUtil.isNotEmpty(resultWarnings)) {
            set.addAll(resultWarnings);
        }
        return new ArrayList<>(set);
    }

    private Map<String, Object> sanitizeArgs(String[] paramNames, Object[] args) {
        Map<String, Object> map = new LinkedHashMap<>();
        if (args == null || args.length == 0) {
            return map;
        }
        for (int i = 0; i < args.length; i++) {
            String key = (paramNames != null && i < paramNames.length && StrUtil.isNotBlank(paramNames[i]))
                    ? paramNames[i] : "arg" + i;
            map.put(key, sanitizeValue(key, args[i]));
        }
        return map;
    }

    @SuppressWarnings("unchecked")
    private Object sanitizeValue(String key, Object value) {
        if (value == null) {
            return null;
        }
        if (isSensitiveKey(key)) {
            return "***";
        }
        if (value instanceof Collection<?> collection) {
            return collection.stream().map(item -> sanitizeValue("", item)).toList();
        }
        if (value.getClass().isArray()) {
            int length = java.lang.reflect.Array.getLength(value);
            List<Object> sanitized = new ArrayList<>(length);
            for (int i = 0; i < length; i++) {
                sanitized.add(sanitizeValue("", java.lang.reflect.Array.get(value, i)));
            }
            return sanitized;
        }
        if (value instanceof Map<?, ?> rawMap) {
            Map<String, Object> sanitized = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : rawMap.entrySet()) {
                String k = String.valueOf(entry.getKey());
                sanitized.put(k, sanitizeValue(k, entry.getValue()));
            }
            return sanitized;
        }
        if (value instanceof String s) {
            String trimmed = s.trim();
            if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                try {
                    Object parsed = JsonUtils.parseObject(s, Object.class);
                    if (parsed instanceof Map<?, ?> || parsed instanceof Collection<?>) {
                        return sanitizeValue("", parsed);
                    }
                } catch (Exception ignored) {
                    // 非合法 JSON 继续按普通字符串记录，避免因脱敏导致审计失败
                }
            }
            return StrUtil.maxLength(s, 2000);
        }
        if (value instanceof Number || value instanceof Boolean) {
            return value;
        }
        try {
            Object converted = JsonUtils.parseObject(JsonUtils.toJsonString(value), Object.class);
            return sanitizeValue("", converted);
        } catch (Exception e) {
            return StrUtil.maxLength(String.valueOf(value), 2000);
        }
    }

    private boolean isSensitiveKey(String key) {
        if (StrUtil.isBlank(key)) {
            return false;
        }
        String lower = key.toLowerCase(Locale.ROOT);
        for (String sensitive : SENSITIVE_KEYS) {
            if (lower.contains(sensitive)) {
                return true;
            }
        }
        return false;
    }

}
