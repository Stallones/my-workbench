package cn.iocoder.yudao.module.agent.service.tool;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.module.agent.controller.admin.vo.AgentToolTraceVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerRespVO;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import cn.iocoder.yudao.module.mcp.framework.security.McpGatewayIdentityExecutor;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import cn.iocoder.yudao.module.mcp.tool.gateway.ErpGatewayTool;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.permission.RoleService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.tool.AgentTool;
import io.agentscope.core.tool.ToolCallParam;
import io.agentscope.core.tool.ToolValidator;
import io.agentscope.core.tool.Toolkit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ErpAgentToolBridgeTest {

    @Mock
    private ErpGatewayTool erpGatewayTool;
    @Mock
    private AdminUserService adminUserService;
    @Mock
    private PermissionService permissionService;
    @Mock
    private RoleService roleService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
        McpAuditContext.clear();
    }

    private ErpAgentToolBridge buildBridge(Long defaultProjectId) {
        McpServerProperties props = new McpServerProperties();
        props.setGatewayUsername("ai-gateway");
        McpGatewayIdentityExecutor identityExecutor = new McpGatewayIdentityExecutor(
                props, adminUserService, permissionService, roleService);
        return new ErpAgentToolBridge(
                erpGatewayTool, identityExecutor, objectMapper, "trace-unit-1", defaultProjectId
        );
    }

    private void stubValidGatewayUser() {
        AdminUserDO user = new AdminUserDO();
        user.setId(999L);
        user.setUsername("ai-gateway");
        user.setNickname("AI网关机器人");
        user.setStatus(CommonStatusEnum.ENABLE.getStatus());
        when(adminUserService.getUserByUsername("ai-gateway")).thenReturn(user);
        when(permissionService.getUserRoleIdListByUserIdFromCache(999L)).thenReturn(Set.of(301L));
        when(roleService.hasAnySuperAdmin(Set.of(301L))).thenReturn(false);
    }

    @Test
    void shouldSwitchToAiGatewayAndRestorePreviousContextAndFillProjectId() {
        stubValidGatewayUser();

        LoginUser humanUser = new LoginUser().setId(1L).setUserType(2);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(humanUser, null, Collections.emptyList()));

        AtomicReference<Long> seenAuthUserId = new AtomicReference<>();
        AtomicReference<String> seenTraceId = new AtomicReference<>();
        when(erpGatewayTool.erpQuery(eq("WORKER"), eq(42L), isNull(), isNull(), isNull()))
                .thenAnswer(inv -> {
                    LoginUser current = (LoginUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
                    seenAuthUserId.set(current.getId());
                    seenTraceId.set(McpAuditContext.getTraceId());
                    return McpToolResult.ok("查询成功", new McpToolResult.BizRef("WORKER", 1L, "W001"), List.of());
                });

        ErpAgentToolBridge bridge = buildBridge(42L);
        String json = bridge.erpQuery("WORKER", null, null, null, null);

        assertEquals(999L, seenAuthUserId.get(), "Tool must execute as ai-gateway (id=999)");
        assertNotNull(seenTraceId.get());
        assertTrue(seenTraceId.get().startsWith("trace-unit-1-01-"));
        LoginUser restored = (LoginUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        assertEquals(1L, restored.getId(), "Original SecurityContext must be restored in finally");
        assertTrue(json.contains("查询成功"));

        List<AgentToolTraceVO> traces = bridge.getTraces();
        assertEquals(1, traces.size());
        assertEquals("erp_query", traces.get(0).getToolName());
        assertEquals("OK", traces.get(0).getStatus());
        assertEquals("W001", traces.get(0).getBizNo());
    }

    @Test
    void shouldConvertAccessDeniedIntoForbiddenTrace() {
        stubValidGatewayUser();
        when(erpGatewayTool.erpWrite(eq("FIN_PAYMENT"), isNull(), eq(2L), any(), isNull(), eq(true)))
                .thenThrow(new AccessDeniedException("严禁AI写入财务付款"));

        ErpAgentToolBridge bridge = buildBridge(2L);
        String json = bridge.erpWrite("FIN_PAYMENT", null, null, "[{\"amount\":100}]", null);

        assertTrue(json.contains("FORBIDDEN"));
        assertTrue(json.contains("\"traceId\""));
        assertTrue(json.contains("\"serverDate\""));
        assertTrue(json.contains("\"bizType\":\"FIN_PAYMENT\""));
        assertEquals(1, bridge.getTraces().size());
        assertEquals("FORBIDDEN", bridge.getTraces().get(0).getStatus());
        assertEquals("FIN_PAYMENT", bridge.getTraces().get(0).getBizType());
        assertTrue(bridge.getTraces().get(0).getSummary().contains("ai-gateway"));
    }

    @Test
    void shouldRegisterAgentToolsWithDualSchemaUniqueTraceIdsIsoDatesAndNoDoubleEscaping() throws Exception {
        stubValidGatewayUser();

        AtomicReference<Set<String>> seenTraceIds = new AtomicReference<>(new LinkedHashSet<>());
        when(erpGatewayTool.erpQuery(eq("WORKER"), eq(2L), any(), eq(1), eq(5)))
                .thenAnswer(inv -> {
                    seenTraceIds.get().add(McpAuditContext.getTraceId());
                    WorkerRespVO w = new WorkerRespVO();
                    w.setId(37L);
                    w.setName("张三");
                    w.setEntryDate(LocalDate.of(2026, 11, 28));
                    return McpToolResult.ok("查询成功", new McpToolResult.BizRef("WORKER", 37L, "W037"),
                            Map.of("items", List.of(w), "total", 1, "pageNo", 1, "pageSize", 5));
                });

        when(erpGatewayTool.erpWrite(eq("WORKER"), eq("UPDATE"), eq(2L), any(), anyString(), eq(true)))
                .thenThrow(new ServiceException(1030001000, "工人不存在"));

        ErpAgentToolBridge bridge = buildBridge(2L);
        Toolkit toolkit = new Toolkit();
        bridge.registerInto(toolkit);

        assertEquals(Set.of("erp_schema", "erp_query", "erp_write"), toolkit.getToolNames());
        AgentTool queryTool = toolkit.getTool("erp_query");
        AgentTool writeTool = toolkit.getTool("erp_write");

        // 1. ToolValidator.validateInput(inputJson, schemaMap) 同时接受 object / array / string
        assertNull(ToolValidator.validateInput(
                objectMapper.writeValueAsString(Map.of("resource", "WORKER", "filtersJson", Map.of("status", 20), "pageNo", 1, "pageSize", 5)),
                queryTool.getParameters()));
        assertNull(ToolValidator.validateInput(
                objectMapper.writeValueAsString(Map.of("resource", "WORKER", "filtersJson", "{\"keyword\": \"张三\"}", "pageNo", 1, "pageSize", 5)),
                queryTool.getParameters()));
        assertNull(ToolValidator.validateInput(
                objectMapper.writeValueAsString(Map.of(
                        "resource", "WORKER", "action", "UPDATE",
                        "recordsJson", Map.of("id", 999L, "name", "不存在"),
                        "idempotencyKey", "idem-agent-update")),
                writeTool.getParameters()));
        assertNull(ToolValidator.validateInput(
                objectMapper.writeValueAsString(Map.of(
                        "resource", "WORKER", "action", "CREATE",
                        "recordsJson", List.of(Map.of("name", "李四", "idCard", "321")),
                        "idempotencyKey", "idem-agent-create")),
                writeTool.getParameters()));
        assertNotNull(ToolValidator.validateInput(
                objectMapper.writeValueAsString(Map.of(
                        "resource", "WORKER", "action", "UPDATE",
                        "recordsJson", Map.of("id", 999L, "name", "不存在"))),
                writeTool.getParameters()));
        assertNotNull(ToolValidator.validateInput(
                objectMapper.writeValueAsString(Map.of("resource", "WORKER", "filtersJson", 12345)),
                queryTool.getParameters()));

        // 2. AgentTool 直接返回非双重转义 JSON + ISO 日期 + 每次调用独立 traceId
        ToolResultBlock block1 = queryTool.callAsync(ToolCallParam.builder()
                .input(Map.of("resource", "WORKER", "filtersJson", Map.of("status", 20), "pageNo", 1, "pageSize", 5))
                .build()).block();
        ToolResultBlock block2 = queryTool.callAsync(ToolCallParam.builder()
                .input(Map.of("resource", "WORKER", "filtersJson", "{\"status\":20}", "pageNo", 1, "pageSize", 5))
                .build()).block();
        ToolResultBlock errBlock = writeTool.callAsync(ToolCallParam.builder()
                .input(Map.of(
                        "resource", "WORKER", "action", "UPDATE",
                        "recordsJson", Map.of("id", 999L, "name", "不存在"),
                        "idempotencyKey", "idem-agent-missing-worker"))
                .build()).block();

        String json1 = ((TextBlock) block1.getOutput().get(0)).getText();
        String json2 = ((TextBlock) block2.getOutput().get(0)).getText();
        String errJson = ((TextBlock) errBlock.getOutput().get(0)).getText();

        JsonNode n1 = objectMapper.readTree(json1);
        JsonNode n2 = objectMapper.readTree(json2);
        JsonNode ne = objectMapper.readTree(errJson);

        // 非双重转义（顶层即为 JSON object），且 LocalDate 为 ISO "2026-11-28"
        assertTrue(n1.isObject());
        assertEquals("2026-11-28", n1.path("data").path("items").get(0).path("entryDate").asText());
        // 同轮两次调用 traceId 必须严格不同
        assertNotEquals(n1.path("traceId").asText(), n2.path("traceId").asText());
        assertEquals(2, seenTraceIds.get().size());

        // ServiceException 失败响应同样包含唯一 traceId / serverDate / bizRef，且不泄漏内部异常类名
        assertEquals("VALIDATION_ERROR", ne.path("status").asText());
        assertEquals("ERP_1030001000", ne.path("errorCode").asText());
        assertEquals("工人不存在", ne.path("summary").asText());
        assertFalse(ne.path("summary").asText().contains("ServiceException"));
        assertFalse(ne.path("traceId").asText().isBlank());
        assertNotEquals(n1.path("traceId").asText(), ne.path("traceId").asText());
        assertFalse(ne.path("serverDate").asText().isBlank());
        assertEquals("WORKER", ne.path("bizRef").path("bizType").asText());
        assertEquals(999L, ne.path("bizRef").path("bizId").asLong());
        assertTrue(ne.path("bizRef").path("bizNo").isNull());
    }

    @Test
    void shouldRejectSuperAdminGatewayUser() {
        AdminUserDO user = new AdminUserDO();
        user.setId(1L);
        user.setUsername("ai-gateway");
        user.setStatus(CommonStatusEnum.ENABLE.getStatus());
        when(adminUserService.getUserByUsername("ai-gateway")).thenReturn(user);
        when(permissionService.getUserRoleIdListByUserIdFromCache(1L)).thenReturn(Set.of(1L));
        when(roleService.hasAnySuperAdmin(Set.of(1L))).thenReturn(true);

        ErpAgentToolBridge bridge = buildBridge(null);
        String json = bridge.erpSchema(List.of("INDEX"));

        assertTrue(json.contains("VALIDATION_ERROR") || json.contains("ERROR"));
        assertTrue(bridge.getTraces().get(0).getSummary().contains("超级管理员"));
    }

    @Test
    void shouldDegradeUnexpectedRuntimeExceptionAndRestoreSecurityContext() throws Exception {
        stubValidGatewayUser();

        LoginUser humanUser = new LoginUser().setId(7L).setUserType(2);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(humanUser, null, Collections.emptyList()));
        when(erpGatewayTool.erpQuery(eq("WORKER"), eq(9L), any(), isNull(), isNull()))
                .thenThrow(new IllegalStateException("downstream timeout"));

        ErpAgentToolBridge bridge = buildBridge(9L);
        String json = bridge.erpQuery("WORKER", null, null, null, null);
        JsonNode root = objectMapper.readTree(json);

        assertEquals("ERROR", root.path("status").asText());
        assertFalse(root.path("traceId").asText().isBlank());
        assertFalse(root.path("serverDate").asText().isBlank());
        assertEquals("WORKER", root.path("bizRef").path("bizType").asText());
        assertEquals(1, bridge.getTraces().size());
        assertEquals("ERROR", bridge.getTraces().get(0).getStatus());
        LoginUser restored = (LoginUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        assertEquals(7L, restored.getId());
        assertNull(McpAuditContext.getTraceId());
    }

}
