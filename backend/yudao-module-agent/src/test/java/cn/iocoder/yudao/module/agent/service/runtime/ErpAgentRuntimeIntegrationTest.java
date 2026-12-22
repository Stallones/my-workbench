package cn.iocoder.yudao.module.agent.service.runtime;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.agent.dal.dataobject.session.ErpAgentSessionDO;
import cn.iocoder.yudao.module.agent.dal.mysql.session.ErpAgentSessionMapper;
import cn.iocoder.yudao.module.agent.dal.mysql.session.ErpAgentTurnLogMapper;
import cn.iocoder.yudao.module.agent.framework.config.ErpAgentProperties;
import cn.iocoder.yudao.module.agent.service.model.AgentModelFactory;
import cn.iocoder.yudao.module.agent.service.state.DbAgentStateStore;
import cn.iocoder.yudao.module.agent.service.tool.ErpAgentToolBridge;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.mcp.dal.dataobject.model.ErpAiModelConfigDO;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import cn.iocoder.yudao.module.mcp.framework.security.McpGatewayIdentityExecutor;
import cn.iocoder.yudao.module.mcp.framework.support.AiUploadImageStager;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import cn.iocoder.yudao.module.mcp.framework.support.ModelCryptoService;
import cn.iocoder.yudao.module.mcp.service.model.ErpAiModelConfigService;
import cn.iocoder.yudao.module.mcp.tool.gateway.ErpGatewayTool;
import cn.iocoder.yudao.module.mcp.tool.gateway.ErpResourceCatalog;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.permission.RoleService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.event.AgentEvent;
import io.agentscope.core.event.ToolCallEndEvent;
import io.agentscope.core.event.ToolResultEndEvent;
import io.agentscope.core.model.Model;
import io.agentscope.core.state.AgentState;
import io.agentscope.harness.agent.HarnessAgent;
import io.agentscope.harness.agent.memory.compaction.ConversationCompactor;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class ErpAgentRuntimeIntegrationTest {

    @Mock
    private ErpAgentSessionMapper sessionMapper;
    @Mock
    private ErpAgentTurnLogMapper turnLogMapper;
    @Mock
    private ErpAiModelConfigService modelConfigService;
    @Mock
    private ErpGatewayTool erpGatewayTool;
    @Mock
    private AdminUserService adminUserService;
    @Mock
    private PermissionService permissionService;
    @Mock
    private RoleService roleService;
    @Mock
    private FileService fileService;
    @Mock
    private ErpResourceCatalog resourceCatalog;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Map<String, ErpAgentSessionDO> db = new ConcurrentHashMap<>();
    private final AtomicLong idSeq = new AtomicLong(1);

    private ErpAgentServiceImpl agentService;
    private AgentModelFactory modelFactory;
    private McpServerProperties mcpProps;
    private DbAgentStateStore stateStore;

    @BeforeEach
    void setUp(@TempDir Path tempDir) {
        db.clear();
        lenient().when(sessionMapper.selectBySessionKey(anyString()))
                .thenAnswer(inv -> db.get(inv.getArgument(0, String.class)));
        lenient().when(sessionMapper.insert(any(ErpAgentSessionDO.class)))
                .thenAnswer(inv -> {
                    ErpAgentSessionDO s = inv.getArgument(0);
                    if (s.getId() == null) {
                        s.setId(idSeq.getAndIncrement());
                    }
                    db.put(s.getSessionKey(), s);
                    return 1;
                });
        lenient().when(sessionMapper.updateById(any(ErpAgentSessionDO.class)))
                .thenAnswer(inv -> {
                    ErpAgentSessionDO s = inv.getArgument(0);
                    db.put(s.getSessionKey(), s);
                    return 1;
                });

        AdminUserDO gatewayUser = new AdminUserDO();
        gatewayUser.setId(999L);
        gatewayUser.setUsername("ai-gateway");
        gatewayUser.setStatus(CommonStatusEnum.ENABLE.getStatus());
        lenient().when(adminUserService.getUserByUsername("ai-gateway")).thenReturn(gatewayUser);
        lenient().when(permissionService.getUserRoleIdListByUserIdFromCache(999L)).thenReturn(Set.of(301L));
        lenient().when(roleService.hasAnySuperAdmin(Set.of(301L))).thenReturn(false);

        lenient().when(resourceCatalog.renderIndexMarkdown()).thenReturn("# ERP 资源索引\n- WORKER\n- REIMBURSE");
        lenient().when(erpGatewayTool.erpSchema(any())).thenReturn(
                McpToolResult.ok("操作手册已返回", new McpToolResult.BizRef("SCHEMA", null, "INDEX"), Map.of("total", 2)));
        lenient().when(erpGatewayTool.erpQuery(anyString(), any(), any(), any(), any())).thenReturn(
                McpToolResult.ok("查询成功", new McpToolResult.BizRef("MEMORY", null, "project-2"), List.of()));

        ErpAgentProperties props = new ErpAgentProperties();
        props.setWorkspaceDir(tempDir.toString());
        props.setContextWindowSize(16384);
        props.setCompactionReserved(512);
        props.setCompactionTriggerMessages(4);
        props.setCompactionTriggerTokens(50);
        props.setCompactionKeepMessages(2);
        props.setCompactionKeepTokens(0);

        mcpProps = new McpServerProperties();
        mcpProps.setGatewayUsername("ai-gateway");

        stateStore = new DbAgentStateStore(sessionMapper, objectMapper);
        modelFactory = new AgentModelFactory(new ModelCryptoService(mcpProps), props);
        AgentRunRegistry runRegistry = new AgentRunRegistry();
        ErpAgentPromptBuilder promptBuilder = new ErpAgentPromptBuilder(resourceCatalog);
        AgentCompactionService compactionService = new AgentCompactionService(
                props, sessionMapper, turnLogMapper, stateStore, modelFactory,
                promptBuilder, modelConfigService, runRegistry);
        agentService = new ErpAgentServiceImpl(
                props,
                sessionMapper,
                turnLogMapper,
                stateStore,
                modelFactory,
                promptBuilder,
                modelConfigService,
                erpGatewayTool,
                new McpGatewayIdentityExecutor(mcpProps, adminUserService, permissionService, roleService),
                new AiUploadImageStager(mcpProps, fileService),
                objectMapper,
                runRegistry,
                compactionService
        );
    }

    private ErpAiModelConfigDO fakeConfig() {
        return ErpAiModelConfigDO.builder()
                .id(1L)
                .name("fake-agent")
                .provider("OPENAI_COMPAT")
                .baseUrl("http://127.0.0.1:18080/v1")
                .apiKeyEncrypted("")
                .modelId("fake-agent-v1")
                .temperature(new BigDecimal("0.10"))
                .timeoutSeconds(15)
                .build();
    }

    private void requireFakeProviderUp() {
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL("http://127.0.0.1:18080/health").openConnection();
            conn.setConnectTimeout(1500);
            conn.setReadTimeout(1500);
            Assumptions.assumeTrue(conn.getResponseCode() == 200, "fake-provider not reachable");
        } catch (Exception ex) {
            Assumptions.abort("fake-provider unreachable: " + ex.getMessage());
        }
    }

    @Test
    void minimalHarnessShouldExposeOnlyThreeErpTools() throws Exception {
        Model model = modelFactory.buildModel(fakeConfig(), true, null);
        ErpAgentToolBridge bridge = new ErpAgentToolBridge(
                erpGatewayTool,
                new McpGatewayIdentityExecutor(mcpProps, adminUserService, permissionService, roleService),
                objectMapper, "t1", 2L);
        try (HarnessAgent agent = agentService.buildMinimalHarnessAgent(model, bridge, 2L)) {
            assertEquals(Set.of("erp_schema", "erp_query", "erp_write"), agent.getToolkit().getToolNames());
        }
    }

    @Test
    void streamingToolCallingDbPersistenceAndCompactionShouldWorkAgainstFakeProvider() throws Exception {
        requireFakeProviderUp();
        Model model = modelFactory.buildModel(fakeConfig(), true, null);
        ErpAgentToolBridge bridge = new ErpAgentToolBridge(
                erpGatewayTool,
                new McpGatewayIdentityExecutor(mcpProps, adminUserService, permissionService, roleService),
                objectMapper, "t2", 2L);

        RuntimeContext ctx = RuntimeContext.builder().userId("88").sessionId("ag_it_1").build();
        try (HarnessAgent agent = agentService.buildMinimalHarnessAgent(model, bridge, 2L)) {
            List<AgentEvent> events12 = agent.streamEvents("12", ctx).collectList().block();
            assertNotNull(events12);
            assertTrue(events12.stream().anyMatch(e -> e instanceof ToolCallEndEvent));
            assertTrue(events12.stream().anyMatch(e -> e instanceof ToolResultEndEvent));
            assertTrue(bridge.getTraces().stream().anyMatch(t -> "erp_schema".equals(t.getToolName())));

            assertNotNull(agent.call("1", ctx).block());
            assertTrue(bridge.getTraces().stream().anyMatch(t -> "erp_query".equals(t.getToolName())));
            assertNotNull(agent.call("0", ctx).block());

            Optional<AgentState> stateOpt = stateStore.get("88", "ag_it_1", "agent_state", AgentState.class);
            assertTrue(stateOpt.isPresent());
            assertTrue(stateOpt.get().getContext().stream()
                    .anyMatch(m -> ConversationCompactor.SUMMARY_MSG_NAME.equals(m.getName())));
        }
    }

}
