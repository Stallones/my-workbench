package cn.iocoder.yudao.module.agent.service.tool;

import cn.hutool.core.exceptions.ExceptionUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.module.agent.controller.admin.vo.AgentToolTraceVO;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpIsoJsonSupport;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import cn.iocoder.yudao.module.mcp.tool.McpToolSupport;
import cn.iocoder.yudao.module.mcp.tool.gateway.ErpGatewayTool;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.permission.RoleService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.tool.AgentTool;
import io.agentscope.core.tool.ToolCallParam;
import io.agentscope.core.tool.Toolkit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import reactor.core.publisher.Mono;

import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.MCP_GATEWAY_USER_INVALID;

/**
 * 进程内三工具桥接器（按方案 2A 实现）：
 *
 * <p>仅向 AgentScope {@link Toolkit} 暴露 {@code erp_schema} / {@code erp_query} / {@code erp_write}
 * 三个 {@link AgentTool}，内部显式切换 {@link SecurityContextHolder} 为受限账号 {@code ai-gateway}，
 * 并确保每次并发/串行工具调用拥有独立 {@code traceId}、失败信封完整返回 {@code traceId}/{@code bizRef}/{@code serverDate}、
 * 参数兼容 object/array/string 多形态，且结果直接以非双重转义的 ISO 日期 JSON 文本返回。
 */
@Slf4j
@RequiredArgsConstructor
public class ErpAgentToolBridge {

    private final ErpGatewayTool erpGatewayTool;
    private final McpServerProperties mcpServerProperties;
    private final AdminUserService adminUserService;
    private final PermissionService permissionService;
    private final RoleService roleService;
    private final ObjectMapper objectMapper;

    private final String traceId;
    private final Long defaultProjectId;
    private final List<AgentToolTraceVO> traceCollector = new CopyOnWriteArrayList<>();
    private final AtomicInteger callSequence = new AtomicInteger(0);

    public List<AgentToolTraceVO> getTraces() {
        return List.copyOf(traceCollector);
    }

    /**
     * 向 AgentScope Toolkit 注册 3 个统一工具（使用自定义 Schema 与直出 ToolResultBlock，消除双重转义并兼容 object/string 参数）
     */
    public void registerInto(Toolkit toolkit) {
        toolkit.registerAgentTool(buildSchemaAgentTool());
        toolkit.registerAgentTool(buildQueryAgentTool());
        toolkit.registerAgentTool(buildWriteAgentTool());
    }

    public String erpSchema(List<String> resources) {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("resources", resources);
        return executeTool("erp_schema", args, () -> erpGatewayTool.erpSchema(resources));
    }

    public String erpQuery(
            String resource,
            Long projectId,
            Object filtersJson,
            Integer pageNo,
            Integer pageSize) {
        Long effectiveProjectId = projectId != null ? projectId : defaultProjectId;
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("resource", resource);
        args.put("projectId", effectiveProjectId);
        args.put("filtersJson", filtersJson);
        args.put("pageNo", pageNo);
        args.put("pageSize", pageSize);
        return executeTool("erp_query", args,
                () -> erpGatewayTool.erpQuery(resource, effectiveProjectId, McpIsoJsonSupport.toJsonNode(filtersJson), pageNo, pageSize));
    }

    public String erpWrite(
            String resource,
            String action,
            Long projectId,
            Object recordsJson,
            String idempotencyKey) {
        Long effectiveProjectId = projectId != null ? projectId : defaultProjectId;
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("resource", resource);
        args.put("action", action);
        args.put("projectId", effectiveProjectId);
        args.put("recordsJson", recordsJson);
        args.put("idempotencyKey", idempotencyKey);
        return executeTool("erp_write", args,
                () -> erpGatewayTool.erpWrite(resource, action, effectiveProjectId, McpIsoJsonSupport.toJsonNode(recordsJson), idempotencyKey));
    }

    private AgentTool buildSchemaAgentTool() {
        Map<String, Object> resourcesProp = new LinkedHashMap<>();
        resourcesProp.put("description", "待查询的资源代码列表，如 ['WORKER','REIMBURSE','WORK_TYPE']；留空或传 ['INDEX'] 返回全部资源目录");
        resourcesProp.put("anyOf", List.of(
                Map.of("type", "array", "items", Map.of("type", "string")),
                Map.of("type", "string")
        ));
        Map<String, Object> schema = Map.of(
                "type", "object",
                "properties", Map.of("resources", resourcesProp),
                "additionalProperties", false
        );
        return new BridgeAgentTool(
                "erp_schema",
                "查阅 ERP MCP 操作手册与可读写字段白名单。不传参或传 ['INDEX'] 返回全部资源目录（含服务端日期 serverDate、可用过滤字段、可写字段与全局契约）；传入具体资源名返回精确字段、statusEnum 字典与示例。",
                schema,
                input -> erpSchema(coerceToStringList(input.get("resources")))
        );
    }

    private AgentTool buildQueryAgentTool() {
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("resource", Map.of(
                "type", "string",
                "description", "资源名称，如 MEMORY/PROJECT/WORKER/TEAM/WORK_TYPE/SUPPLIER/CATALOG/MACHINE/CHECKIN_CANDIDATE/WORK_LOG/REIMBURSE/STOCK/PURCHASE_ORDER/PURCHASE_IN/FINANCE_OVERVIEW/PAYABLE/RECEIVABLE"
        ));
        props.put("projectId", Map.of(
                "type", "integer",
                "description", "项目编号（缺省取当前默认项目）"
        ));
        Map<String, Object> filtersProp = new LinkedHashMap<>();
        filtersProp.put("description", "过滤条件，同时支持 JSON 对象或 JSON 字符串，如 {\"keyword\":\"老王\"} 或 {\"status\":10,\"startDate\":\"2026-11-01\"}；主数据留空默认进入 LIST 分页模式");
        filtersProp.put("anyOf", List.of(
                Map.of("type", "object"),
                Map.of("type", "string")
        ));
        props.put("filtersJson", filtersProp);
        props.put("pageNo", Map.of("type", "integer", "description", "页码，默认 1"));
        props.put("pageSize", Map.of("type", "integer", "description", "每页条数，默认 20，最大 100"));

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", props);
        schema.put("required", List.of("resource"));
        schema.put("additionalProperties", false);

        return new BridgeAgentTool(
                "erp_query",
                "统一只读查询 ERP 业务数据、主数据（空过滤默认 LIST 分页浏览；带关键字按别名消歧）、工种字典 WORK_TYPE、每日打卡候选人与财务只读台账。所有列表统一返回 data.items/total/pageNo/pageSize，日期统一 yyyy-MM-dd。",
                schema,
                input -> erpQuery(
                        McpToolSupport.toStr(input.get("resource")),
                        McpToolSupport.toLong(input.get("projectId")),
                        input.get("filtersJson"),
                        McpToolSupport.toInteger(input.get("pageNo")),
                        McpToolSupport.toInteger(input.get("pageSize")))
        );
    }

    private AgentTool buildWriteAgentTool() {
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("resource", Map.of(
                "type", "string",
                "description", "资源名称，如 MEMORY/WORKER/TEAM/SUPPLIER/CATALOG/MACHINE/WORK_LOG/REIMBURSE/PURCHASE_IN/OWNER_SUPPLIED_IN/OWNER_RETURN/MACHINE_SHIFT/DAILY_MEASURE/CHANGE_ORDER"
        ));
        props.put("action", Map.of(
                "type", "string",
                "description", "写动作：CREATE（默认）/ UPDATE / UPSERT / VALIDATE（dry-run 预校验不落库）"
        ));
        props.put("projectId", Map.of(
                "type", "integer",
                "description", "默认项目编号（自动补齐记录内缺省的 projectId / scope）"
        ));
        Map<String, Object> recordsProp = new LinkedHashMap<>();
        recordsProp.put("description", "待写入记录，同时支持 JSON 对象、JSON 对象数组或 JSON 字符串（1~100 条）");
        recordsProp.put("anyOf", List.of(
                Map.of("type", "object"),
                Map.of("type", "array", "items", Map.of("type", "object")),
                Map.of("type", "string")
        ));
        props.put("recordsJson", recordsProp);
        props.put("idempotencyKey", Map.of(
                "type", "string",
                "description", "幂等键（必填；同一业务意图的超时重试必须复用原键，修改参数或新建业务必须生成新键）"
        ));

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", props);
        schema.put("required", List.of("resource", "recordsJson", "idempotencyKey"));
        schema.put("additionalProperties", false);

        return new BridgeAgentTool(
                "erp_write",
                "统一写入 ERP 业务单据/草稿/停用态主数据与项目记忆（单条或 1~100 条数组，逐行独立直写无批次事务回滚；支持 action=VALIDATE 做 dry-run 预校验）。严禁任何财务写入、审批、作废与资金过账。",
                schema,
                input -> erpWrite(
                        McpToolSupport.toStr(input.get("resource")),
                        McpToolSupport.toStr(input.get("action")),
                        McpToolSupport.toLong(input.get("projectId")),
                        input.get("recordsJson"),
                        McpToolSupport.toStr(input.get("idempotencyKey")))
        );
    }

    private List<String> coerceToStringList(Object raw) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof List<?> list) {
            return list.stream().filter(Objects::nonNull).map(String::valueOf).toList();
        }
        String text = String.valueOf(raw).trim();
        if (StrUtil.isBlank(text)) {
            return Collections.emptyList();
        }
        if (text.startsWith("[")) {
            try {
                List<?> parsed = McpIsoJsonSupport.getMapper().readValue(text, List.class);
                return parsed.stream().filter(Objects::nonNull).map(String::valueOf).toList();
            } catch (Exception ignored) {
                // fallback comma split
            }
        }
        return Arrays.stream(text.split(",")).map(String::trim).filter(StrUtil::isNotBlank).toList();
    }

    private String executeTool(String toolName, Map<String, Object> args, Supplier<McpToolResult> action) {
        long startNanos = System.nanoTime();
        String callTraceId = nextCallTraceId();
        String argumentsJson = McpIsoJsonSupport.toJson(args);

        String status;
        String summary;
        String bizType = extractBizTypeFromArgs(toolName, args);
        Long bizId = extractBizIdFromArgs(args);
        String bizNo = null;
        List<String> warnings = Collections.emptyList();
        String rawResultJson;
        Object rawResultObj;

        try {
            McpToolResult result = executeAsGateway(callTraceId, action);
            if (StrUtil.isBlank(result.getTraceId())) {
                result.setTraceId(callTraceId);
            }
            if (StrUtil.isBlank(result.getServerDate())) {
                result.setServerDate(LocalDate.now().toString());
            }
            if (result.getBizRef() == null && StrUtil.isNotBlank(bizType)) {
                result.setBizRef(new McpToolResult.BizRef(bizType, bizId, null));
            }
            status = StrUtil.blankToDefault(result.getStatus(), "OK");
            summary = StrUtil.blankToDefault(result.getSummary(), "");
            if (result.getBizRef() != null) {
                result.getBizRef().setBizNo(result.getBizRef().getBizNo());
                bizType = StrUtil.blankToDefault(result.getBizRef().getBizType(), bizType);
                if (result.getBizRef().getBizId() != null) {
                    bizId = result.getBizRef().getBizId();
                }
                bizNo = result.getBizRef().getBizNo();
            }
            if (result.getWarnings() != null) {
                warnings = result.getWarnings();
            }
            rawResultJson = McpIsoJsonSupport.toJson(result);
            rawResultObj = parseJsonSafe(rawResultJson, result);
        } catch (Throwable ex) {
            String errorCode;
            AccessDeniedException denied = findCause(ex, AccessDeniedException.class);
            if (denied != null) {
                status = "FORBIDDEN";
                errorCode = "FORBIDDEN";
                summary = "权限不足（ai-gateway 已被安全红线拦截）：" + StrUtil.blankToDefault(denied.getMessage(), "无操作权限");
            } else {
                ServiceException svcEx = findCause(ex, ServiceException.class);
                if (svcEx != null) {
                    status = "VALIDATION_ERROR";
                    errorCode = svcEx.getCode() != null ? "ERP_" + svcEx.getCode() : "BIZ_ERROR";
                    summary = StrUtil.blankToDefault(svcEx.getMessage(), "业务校验未通过");
                } else {
                    IllegalArgumentException argEx = findCause(ex, IllegalArgumentException.class);
                    if (argEx != null) {
                        status = "VALIDATION_ERROR";
                        errorCode = "INVALID_ARGUMENT";
                        summary = StrUtil.blankToDefault(argEx.getMessage(), "参数不合法");
                    } else {
                        status = "ERROR";
                        errorCode = "INTERNAL_ERROR";
                        Throwable root = ExceptionUtil.getRootCause(ex);
                        String rawMsg = root != null ? root.getMessage() : ex.getMessage();
                        summary = StrUtil.blankToDefault(rawMsg, "系统执行异常，请凭 traceId 排查");
                    }
                }
            }
            McpToolResult.BizRef errBizRef = StrUtil.isNotBlank(bizType)
                    ? new McpToolResult.BizRef(bizType, bizId, null)
                    : null;
            Map<String, Object> errMap = new LinkedHashMap<>();
            errMap.put("status", status);
            errMap.put("errorCode", errorCode);
            errMap.put("summary", summary);
            errMap.put("bizRef", errBizRef);
            errMap.put("traceId", callTraceId);
            errMap.put("serverDate", LocalDate.now().toString());
            rawResultJson = McpIsoJsonSupport.toJson(errMap);
            rawResultObj = errMap;
        }

        int durationMs = (int) Math.min(Integer.MAX_VALUE, (System.nanoTime() - startNanos) / 1_000_000L);
        traceCollector.add(AgentToolTraceVO.builder()
                .toolCallId("call_" + (traceCollector.size() + 1))
                .toolName(toolName)
                .argumentsJson(argumentsJson)
                .status(status)
                .summary(summary)
                .bizType(bizType)
                .bizId(bizId)
                .bizNo(bizNo)
                .warnings(warnings)
                .durationMs(durationMs)
                .rawResult(rawResultObj)
                .build());
        return rawResultJson;
    }

    private String nextCallTraceId() {
        String prefix = StrUtil.isNotBlank(traceId) ? StrUtil.subPre(traceId, 12) : "ag";
        int seq = callSequence.incrementAndGet();
        return prefix + "-" + String.format("%02d", seq) + "-" + IdUtil.fastSimpleUUID().substring(0, 6);
    }

    private String extractBizTypeFromArgs(String toolName, Map<String, Object> args) {
        if ("erp_schema".equals(toolName)) {
            return "SCHEMA";
        }
        Object res = args.get("resource");
        if (res != null && StrUtil.isNotBlank(String.valueOf(res))) {
            return String.valueOf(res).trim().toUpperCase(Locale.ROOT);
        }
        return toolName.toUpperCase(Locale.ROOT);
    }

    private Long extractBizIdFromArgs(Map<String, Object> args) {
        Object records = args.get("recordsJson");
        if (records instanceof Map<?, ?> map) {
            return safelyToLong(map.get("id"));
        }
        if (records instanceof List<?> list && list.size() == 1 && list.get(0) instanceof Map<?, ?> map) {
            return safelyToLong(map.get("id"));
        }
        if (records instanceof String text && text.trim().startsWith("{")) {
            try {
                Map<?, ?> map = McpIsoJsonSupport.getMapper().readValue(text, Map.class);
                return safelyToLong(map.get("id"));
            } catch (Exception ignored) {
                return null;
            }
        }
        return null;
    }

    private Long safelyToLong(Object raw) {
        try {
            return McpToolSupport.toLong(raw);
        } catch (Exception ignored) {
            return null;
        }
    }

    private Object parseJsonSafe(String json, Object fallback) {
        try {
            return McpIsoJsonSupport.getMapper().readValue(json, Object.class);
        } catch (Exception ignored) {
            return fallback;
        }
    }

    protected <T> T executeAsGateway(Supplier<T> supplier) {
        return executeAsGateway(nextCallTraceId(), supplier);
    }

    /**
     * 在当前执行线程（通常为 Reactor boundedElastic）将 {@link SecurityContextHolder}
     * 统一切换为受限网关账号 {@code ai-gateway}，并设置单次调用唯一的 {@code callTraceId}。
     */
    protected <T> T executeAsGateway(String callTraceId, Supplier<T> supplier) {
        String username = StrUtil.blankToDefault(mcpServerProperties.getGatewayUsername(), "ai-gateway");
        AdminUserDO gatewayUser = adminUserService.getUserByUsername(username);
        if (gatewayUser == null || !CommonStatusEnum.isEnable(gatewayUser.getStatus())) {
            throw exception(MCP_GATEWAY_USER_INVALID, username);
        }
        Set<Long> roleIds = permissionService.getUserRoleIdListByUserIdFromCache(gatewayUser.getId());
        if (roleService.hasAnySuperAdmin(roleIds)) {
            throw exception(MCP_GATEWAY_USER_INVALID, username);
        }

        Map<String, String> info = new HashMap<>();
        info.put(LoginUser.INFO_KEY_NICKNAME, StrUtil.blankToDefault(gatewayUser.getNickname(), gatewayUser.getUsername()));
        if (gatewayUser.getDeptId() != null) {
            info.put(LoginUser.INFO_KEY_DEPT_ID, String.valueOf(gatewayUser.getDeptId()));
        }
        LoginUser gatewayLoginUser = new LoginUser()
                .setId(gatewayUser.getId())
                .setUserType(UserTypeEnum.ADMIN.getValue())
                .setInfo(info);

        SecurityContext previousContext = SecurityContextHolder.getContext();
        try {
            SecurityContext gatewayContext = SecurityContextHolder.createEmptyContext();
            gatewayContext.setAuthentication(
                    new UsernamePasswordAuthenticationToken(gatewayLoginUser, null, Collections.emptyList()));
            SecurityContextHolder.setContext(gatewayContext);
            McpAuditContext.clear();
            if (StrUtil.isNotBlank(callTraceId)) {
                McpAuditContext.setTraceId(callTraceId);
            }
            if (defaultProjectId != null) {
                McpAuditContext.setProjectId(defaultProjectId);
            }
            return supplier.get();
        } finally {
            McpAuditContext.clear();
            if (previousContext != null && previousContext.getAuthentication() != null) {
                SecurityContextHolder.setContext(previousContext);
            } else {
                SecurityContextHolder.clearContext();
            }
        }
    }

    private <T extends Throwable> T findCause(Throwable ex, Class<T> targetClass) {
        Throwable cur = ex;
        int guard = 0;
        while (cur != null && guard++ < 12) {
            if (targetClass.isInstance(cur)) {
                return targetClass.cast(cur);
            }
            cur = cur.getCause();
        }
        return null;
    }

    private static final class BridgeAgentTool implements AgentTool {

        private final String name;
        private final String description;
        private final Map<String, Object> parameters;
        private final java.util.function.Function<Map<String, Object>, String> invoker;

        private BridgeAgentTool(
                String name,
                String description,
                Map<String, Object> parameters,
                java.util.function.Function<Map<String, Object>, String> invoker) {
            this.name = name;
            this.description = description;
            this.parameters = parameters;
            this.invoker = invoker;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public String getDescription() {
            return description;
        }

        @Override
        public Map<String, Object> getParameters() {
            return parameters;
        }

        @Override
        public Mono<ToolResultBlock> callAsync(ToolCallParam param) {
            return Mono.fromCallable(() -> {
                Map<String, Object> input = param != null && param.getInput() != null
                        ? param.getInput() : Collections.emptyMap();
                String rawJson = invoker.apply(input);
                return ToolResultBlock.of(List.of(TextBlock.builder().text(rawJson).build()));
            });
        }
    }

}
