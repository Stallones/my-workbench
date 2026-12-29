package cn.iocoder.yudao.module.agent.service.runtime;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.agent.controller.admin.vo.AgentSessionCompactReqVO;
import cn.iocoder.yudao.module.agent.controller.admin.vo.AgentSessionCompactRespVO;
import cn.iocoder.yudao.module.agent.controller.admin.vo.AgentSessionStatsRespVO;
import cn.iocoder.yudao.module.agent.dal.dataobject.session.ErpAgentSessionDO;
import cn.iocoder.yudao.module.agent.dal.dataobject.session.ErpAgentTurnLogDO;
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
import cn.iocoder.yudao.module.mcp.framework.support.ModelCryptoService;
import cn.iocoder.yudao.module.mcp.service.model.ErpAiModelConfigService;
import cn.iocoder.yudao.module.mcp.tool.gateway.ErpGatewayTool;
import cn.iocoder.yudao.module.mcp.tool.gateway.ErpResourceCatalog;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.permission.RoleService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ThinkingBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.Model;
import io.agentscope.core.state.AgentState;
import io.agentscope.harness.agent.memory.compaction.ConversationCompactor;
import io.agentscope.harness.agent.memory.compaction.TokenCounterUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static cn.iocoder.yudao.module.agent.enums.AgentErrorCodeConstants.AGENT_SESSION_BUSY;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class ErpAgentCompactionAndDetachTest {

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
    private final Map<String, ErpAgentSessionDO> sessionDb = new ConcurrentHashMap<>();
    private final List<ErpAgentTurnLogDO> turnDb = new CopyOnWriteArrayList<>();
    private final AtomicLong sessionIdSeq = new AtomicLong(1);
    private final AtomicLong turnIdSeq = new AtomicLong(100);

    private DbAgentStateStore stateStore;
    private ErpAgentServiceImpl service;

    @BeforeEach
    void setUp(@TempDir Path tempDir) {
        sessionDb.clear();
        turnDb.clear();

        lenient().when(sessionMapper.selectBySessionKey(anyString()))
                .thenAnswer(inv -> sessionDb.get(inv.getArgument(0, String.class)));
        lenient().when(sessionMapper.selectListByUserId(any(Long.class), any(Integer.class)))
                .thenAnswer(inv -> {
                    Long uid = inv.getArgument(0);
                    return sessionDb.values().stream().filter(s -> Objects.equals(s.getUserId(), uid)).toList();
                });
        lenient().when(sessionMapper.insert(any(ErpAgentSessionDO.class)))
                .thenAnswer(inv -> {
                    ErpAgentSessionDO s = inv.getArgument(0);
                    if (s.getId() == null) {
                        s.setId(sessionIdSeq.getAndIncrement());
                    }
                    sessionDb.put(s.getSessionKey(), s);
                    return 1;
                });
        lenient().when(sessionMapper.updateById(any(ErpAgentSessionDO.class)))
                .thenAnswer(inv -> {
                    ErpAgentSessionDO s = inv.getArgument(0);
                    sessionDb.put(s.getSessionKey(), s);
                    return 1;
                });
        lenient().when(sessionMapper.deleteById(any(Long.class)))
                .thenAnswer(inv -> {
                    Long id = inv.getArgument(0);
                    sessionDb.entrySet().removeIf(entry -> Objects.equals(entry.getValue().getId(), id));
                    return 1;
                });

        lenient().when(turnLogMapper.insert(any(ErpAgentTurnLogDO.class)))
                .thenAnswer(inv -> {
                    ErpAgentTurnLogDO row = inv.getArgument(0);
                    if (row.getId() == null) {
                        row.setId(turnIdSeq.getAndIncrement());
                    }
                    turnDb.add(row);
                    return 1;
                });
        lenient().when(turnLogMapper.selectListBySessionKey(anyString()))
                .thenAnswer(inv -> {
                    String sk = inv.getArgument(0);
                    return turnDb.stream()
                            .filter(r -> Objects.equals(sk, r.getSessionKey()))
                            .sorted(Comparator.comparing(ErpAgentTurnLogDO::getId))
                            .toList();
                });
        lenient().when(turnLogMapper.selectMaxTurnIndex(anyString()))
                .thenAnswer(inv -> {
                    String sk = inv.getArgument(0);
                    return turnDb.stream()
                            .filter(r -> Objects.equals(sk, r.getSessionKey()))
                            .mapToInt(r -> r.getTurnIndex() != null ? r.getTurnIndex() : 0)
                            .max()
                            .orElse(0);
                });
        lenient().when(turnLogMapper.deleteBySessionKey(anyString()))
                .thenAnswer(inv -> {
                    String sk = inv.getArgument(0);
                    turnDb.removeIf(row -> Objects.equals(sk, row.getSessionKey()));
                    return 1;
                });

        lenient().when(resourceCatalog.renderIndexMarkdown()).thenReturn("# ERP 资源索引");

        ErpAiModelConfigDO activeModel = ErpAiModelConfigDO.builder()
                .id(1L)
                .name("test-model")
                .provider("OPENAI_COMPAT")
                .baseUrl("http://127.0.0.1:18080/v1")
                .apiKeyEncrypted("")
                .modelId("test-gpt")
                .contextWindow(32768)
                .reasoningEffort("MEDIUM")
                .temperature(new BigDecimal("0.10"))
                .timeoutSeconds(15)
                .build();
        lenient().when(modelConfigService.getActiveDefaultModelConfig()).thenReturn(activeModel);

        ErpAgentProperties props = new ErpAgentProperties();
        props.setWorkspaceDir(tempDir.toString());
        props.setContextWindowSize(32768);
        props.setRunTimeoutMs(60_000L);
        props.setStreamEnabled(false);

        McpServerProperties mcpProps = new McpServerProperties();
        stateStore = new DbAgentStateStore(sessionMapper, objectMapper);
        AgentModelFactory modelFactory = new AgentModelFactory(new ModelCryptoService(mcpProps), props);
        service = newAgentService(props, modelFactory, mcpProps);
    }

    private ErpAgentServiceImpl newAgentService(
            ErpAgentProperties props, AgentModelFactory modelFactory, McpServerProperties mcpProps) {
        AgentRunRegistry runRegistry = new AgentRunRegistry();
        ErpAgentPromptBuilder promptBuilder = new ErpAgentPromptBuilder(resourceCatalog);
        AgentCompactionService compactionService = new AgentCompactionService(
                props, sessionMapper, turnLogMapper, stateStore, modelFactory,
                promptBuilder, modelConfigService, runRegistry);
        return new ErpAgentServiceImpl(
                props, sessionMapper, turnLogMapper, stateStore, modelFactory,
                promptBuilder, modelConfigService,
                erpGatewayTool,
                new McpGatewayIdentityExecutor(mcpProps, adminUserService, permissionService, roleService),
                new AiUploadImageStager(mcpProps, fileService),
                objectMapper,
                runRegistry,
                compactionService
        );
    }

    @Test
    void statsShouldFusePromptTokensAndTrailingEstimates() {
        ErpAgentSessionDO session = ErpAgentSessionDO.builder()
                .id(1L)
                .sessionKey("ag_stats_1")
                .userId(10L)
                .title("统计测试")
                .stateJson("{}")
                .summaryText("")
                .compactedCount(1)
                .compactedBeforeTurnId(100L)
                .lastPromptTokens(4200)
                .lastUsageTurnId(102L)
                .build();
        sessionDb.put("ag_stats_1", session);

        turnDb.add(ErpAgentTurnLogDO.builder().id(101L).sessionKey("ag_stats_1").userId(10L).turnIndex(1).role("user").contentText("hi").build());
        turnDb.add(ErpAgentTurnLogDO.builder().id(102L).sessionKey("ag_stats_1").userId(10L).turnIndex(2).role("assistant").contentText("hello").build());
        turnDb.add(ErpAgentTurnLogDO.builder().id(103L).sessionKey("ag_stats_1").userId(10L).turnIndex(3).role("user").contentText("补充一条很长的新消息用于估算增量").build());

        AgentSessionStatsRespVO stats = service.getSessionStats(10L, "ag_stats_1");
        assertEquals(32768, stats.getContextWindow());
        assertTrue(stats.getUsedTokens() > 4200);
        assertEquals(1, stats.getCompactedCount());
        assertEquals(100L, stats.getCompactedBeforeTurnId());
        assertEquals(3, stats.getActiveMessages());
        assertFalse(stats.getRunning());
    }

    @Test
    void strippingHistoricalThinkingShouldReduceTokensAndKeepAuditWithoutLosingBusinessIds() {
        String sessionKey = "ag_thinking_audit";
        ErpAgentSessionDO session = ErpAgentSessionDO.builder()
                .id(11L)
                .sessionKey(sessionKey)
                .userId(11L)
                .title("思考审计")
                .stateJson("{}")
                .summaryText("")
                .build();
        sessionDb.put(sessionKey, session);

        String historicalThinking = "核对供应商、税率、采购订单号与金额口径。".repeat(1200);
        ToolUseBlock toolUse = ToolUseBlock.builder()
                .id("call-po-88")
                .name("erp_write")
                .input(Map.of("resource", "PURCHASE_ORDER", "idempotencyKey", "idem-po-88"))
                .build();
        ToolResultBlock toolResult = ToolResultBlock.of(
                "call-po-88",
                "erp_write",
                TextBlock.builder().text("{\"orderId\":88,\"orderNo\":\"PO-88\"}").build());
        List<Msg> context = List.of(
                Msg.builder()
                        .role(MsgRole.ASSISTANT)
                        .content(List.of(
                                ThinkingBlock.builder().thinking(historicalThinking).build(),
                                TextBlock.builder().text("已创建待审核采购订单 PO-88").build(),
                                toolUse))
                        .build(),
                Msg.builder().role(MsgRole.TOOL).content(toolResult).build());
        stateStore.saveAgentState(11L, sessionKey, AgentState.builder()
                .userId("11")
                .sessionId(sessionKey)
                .context(context)
                .build());
        turnDb.add(ErpAgentTurnLogDO.builder()
                .id(1201L)
                .sessionKey(sessionKey)
                .userId(11L)
                .turnIndex(1)
                .role("assistant")
                .contentText("已创建待审核采购订单 PO-88，orderId=88")
                .thinkingText(historicalThinking)
                .build());

        int tokensBefore = TokenCounterUtil.calculateToken(context);
        int removed = stateStore.stripHistoricalThinkingForNextTurn(11L, sessionKey);
        List<Msg> sanitized = stateStore.loadAgentState(11L, sessionKey).orElseThrow().getContext();
        int tokensAfter = TokenCounterUtil.calculateToken(sanitized);

        assertEquals(1, removed);
        assertTrue(tokensBefore > tokensAfter * 2,
                "historical thinking must not continue contributing to cross-turn context tokens");
        assertTrue(sanitized.stream().noneMatch(msg -> msg.hasContentBlocks(ThinkingBlock.class)));
        assertEquals("call-po-88",
                sanitized.get(0).getContentBlocks(ToolUseBlock.class).get(0).getId());
        assertTrue(((TextBlock) sanitized.get(1)
                .getContentBlocks(ToolResultBlock.class).get(0)
                .getOutput().get(0)).getText().contains("\"orderId\":88"));
        assertEquals(historicalThinking, turnDb.get(0).getThinkingText(),
                "erp_agent_turn_log.thinking_text must retain the complete thinking audit text");
        assertTrue(turnDb.get(0).getContentText().contains("orderId=88"),
                "business IDs must remain intact in the persisted turn log");
    }

    @Test
    void compactSessionShouldUseNativeCompactorAndAlignTurnBoundary() {
        String sessionKey = "ag_compact_1";
        ErpAgentSessionDO session = ErpAgentSessionDO.builder()
                .id(2L)
                .sessionKey(sessionKey)
                .userId(20L)
                .title("压缩测试")
                .stateJson("{}")
                .summaryText("")
                .compactedCount(0)
                .compactedBeforeTurnId(0L)
                .lastPromptTokens(5000)
                .lastUsageTurnId(104L)
                .build();
        sessionDb.put(sessionKey, session);

        // 3 rounds of conversation with realistic message lengths so summary saves tokens
        List<Msg> msgs = new ArrayList<>();
        String longPad = "镇江项目安装工程材料采购与现场记工明细核对口径说明，包含镀锌钢管DN50、阀门配件及人工出勤班组信息。";
        for (int i = 1; i <= 3; i++) {
            long uid = 100L + (i * 2L - 1);
            long aid = 100L + (i * 2L);
            String uText = "用户提问 " + i + "：" + longPad.repeat(3);
            String aText = "助手回答 " + i + "：" + longPad.repeat(4);
            turnDb.add(ErpAgentTurnLogDO.builder().id(uid).sessionKey(sessionKey).userId(20L).turnIndex(i * 2 - 1).role("user").contentText(uText).build());
            turnDb.add(ErpAgentTurnLogDO.builder().id(aid).sessionKey(sessionKey).userId(20L).turnIndex(i * 2).role("assistant").contentText(aText).build());
            msgs.add(Msg.builder().role(MsgRole.USER).textContent(uText).build());
            msgs.add(Msg.builder().role(MsgRole.ASSISTANT).textContent(aText).build());
        }
        stateStore.saveAgentState(20L, sessionKey, AgentState.builder()
                .userId("20")
                .sessionId(sessionKey)
                .context(msgs)
                .build());

        ErpAgentProperties compactProps = new ErpAgentProperties();
        McpServerProperties compactMcpProps = new McpServerProperties();
        AgentModelFactory compactFactory = new AgentModelFactory(new ModelCryptoService(compactMcpProps), compactProps);
        AgentRunRegistry compactRegistry = new AgentRunRegistry();
        ErpAgentPromptBuilder compactPromptBuilder = new ErpAgentPromptBuilder(resourceCatalog);
        AgentCompactionService compactCompaction = new AgentCompactionService(
                compactProps, sessionMapper, turnLogMapper, stateStore, compactFactory,
                compactPromptBuilder, modelConfigService, compactRegistry);
        ErpAgentServiceImpl compactableService = new ErpAgentServiceImpl(
                compactProps, sessionMapper, turnLogMapper, stateStore, compactFactory,
                compactPromptBuilder, modelConfigService,
                erpGatewayTool,
                new McpGatewayIdentityExecutor(compactMcpProps, adminUserService, permissionService, roleService),
                new AiUploadImageStager(compactMcpProps, fileService),
                objectMapper,
                compactRegistry,
                compactCompaction
        ) {
            @Override
            protected Optional<List<Msg>> runNativeCompaction(
                    Model model, RuntimeContext runtimeContext, List<Msg> context,
                    int keepMessages, String sk, int contextWindow) {
                Model stubSummaryModel = new Model() {
                    @Override
                    public Flux<ChatResponse> stream(
                            List<Msg> m,
                            List<io.agentscope.core.model.ToolSchema> t,
                            io.agentscope.core.model.GenerateOptions o) {
                        return Flux.just(ChatResponse.builder()
                                .content(List.of(io.agentscope.core.message.TextBlock.builder()
                                        .text("摘要：已讨论第1轮核心口径，保留近期对话。")
                                        .build()))
                                .build());
                    }

                    @Override
                    public String getModelName() {
                        return "stub";
                    }
                };
                return super.runNativeCompaction(stubSummaryModel, runtimeContext, context, keepMessages, sk, contextWindow);
            }
        };

        AgentSessionCompactReqVO req = new AgentSessionCompactReqVO();
        req.setSessionKey(sessionKey);
        req.setKeepRecentTurns(2);
        req.setForce(true);

        AgentSessionCompactRespVO resp = compactableService.compactSession(20L, req);
        assertTrue(resp.getCompacted());
        assertEquals(2, resp.getCompactedMessages());
        assertEquals(1, resp.getSession().getCompactedCount());
        assertEquals(102L, resp.getSession().getCompactedBeforeTurnId());
        assertEquals("摘要：已讨论第1轮核心口径，保留近期对话。", resp.getSession().getSummaryText());
        assertEquals(0, sessionDb.get(sessionKey).getLastPromptTokens());

        Optional<AgentState> reloaded = stateStore.loadAgentState(20L, sessionKey);
        assertTrue(reloaded.isPresent());
        assertTrue(reloaded.get().getContext().stream()
                .anyMatch(m -> ConversationCompactor.SUMMARY_MSG_NAME.equals(m.getName())));
    }

    @Test
    void compactSessionShouldReturnNotCompactedWhenConversationIsTooShort() {
        String sessionKey = "ag_short_1";
        sessionDb.put(sessionKey, ErpAgentSessionDO.builder()
                .id(3L).sessionKey(sessionKey).userId(30L).title("短对话").stateJson("{}").summaryText("").build());

        AgentSessionCompactReqVO req = new AgentSessionCompactReqVO();
        req.setSessionKey(sessionKey);
        AgentSessionCompactRespVO resp = service.compactSession(30L, req);
        assertFalse(resp.getCompacted());
        assertNotNull(resp.getReason());
    }

    @Test
    void compactSessionShouldSkipSingleTurnWithToolTrajectory() {
        String sessionKey = "ag_single_turn_with_tools";
        sessionDb.put(sessionKey, ErpAgentSessionDO.builder()
                .id(31L).sessionKey(sessionKey).userId(31L).title("单轮工具对话")
                .stateJson("{}").summaryText("").build());
        ToolUseBlock toolUse = ToolUseBlock.builder()
                .id("call-1")
                .name("erp_query")
                .input(Map.of("resource", "PROJECT"))
                .build();
        ToolResultBlock toolResult = ToolResultBlock.of(
                "call-1", "erp_query", TextBlock.builder().text("{\"total\":2}").build());
        stateStore.saveAgentState(31L, sessionKey, AgentState.builder()
                .userId("31")
                .sessionId(sessionKey)
                .context(List.of(
                        Msg.builder().role(MsgRole.USER).textContent("当前有哪些项目？").build(),
                        Msg.builder().role(MsgRole.ASSISTANT).content(toolUse).build(),
                        Msg.builder().role(MsgRole.TOOL).content(toolResult).build(),
                        Msg.builder().role(MsgRole.ASSISTANT).textContent("共有 2 个项目。").build()))
                .build());

        AtomicInteger compactionCalls = new AtomicInteger();
        ErpAgentProperties customProps1 = new ErpAgentProperties();
        McpServerProperties customMcpProps1 = new McpServerProperties();
        AgentModelFactory customFactory1 = new AgentModelFactory(new ModelCryptoService(customMcpProps1), customProps1);
        AgentRunRegistry customRegistry1 = new AgentRunRegistry();
        ErpAgentPromptBuilder customPrompt1 = new ErpAgentPromptBuilder(resourceCatalog);
        AgentCompactionService customCompaction1 = new AgentCompactionService(
                customProps1, sessionMapper, turnLogMapper, stateStore, customFactory1,
                customPrompt1, modelConfigService, customRegistry1);
        ErpAgentServiceImpl customService = new ErpAgentServiceImpl(
                customProps1, sessionMapper, turnLogMapper, stateStore, customFactory1,
                customPrompt1, modelConfigService,
                erpGatewayTool,
                new McpGatewayIdentityExecutor(customMcpProps1, adminUserService, permissionService, roleService),
                new AiUploadImageStager(customMcpProps1, fileService),
                objectMapper,
                customRegistry1,
                customCompaction1
        ) {
            @Override
            protected Optional<List<Msg>> runNativeCompaction(
                    Model model, RuntimeContext runtimeContext, List<Msg> context,
                    int keepMessages, String sk, int contextWindow) {
                compactionCalls.incrementAndGet();
                return Optional.empty();
            }
        };

        AgentSessionCompactReqVO req = new AgentSessionCompactReqVO();
        req.setSessionKey(sessionKey);
        req.setKeepRecentTurns(2);
        req.setForce(true);

        AgentSessionCompactRespVO resp = customService.compactSession(31L, req);

        assertFalse(resp.getCompacted());
        assertEquals(0, compactionCalls.get());
        assertTrue(resp.getReason().contains("较短"));
    }

    @Test
    void compactSessionShouldNotCountExistingSummaryAsUserTurn() {
        String sessionKey = "ag_already_compacted";
        sessionDb.put(sessionKey, ErpAgentSessionDO.builder()
                .id(33L).sessionKey(sessionKey).userId(33L).title("已压缩会话")
                .stateJson("{}").summaryText("").build());
        List<Msg> context = List.of(
                Msg.builder()
                        .name(ConversationCompactor.SUMMARY_MSG_NAME)
                        .role(MsgRole.USER)
                        .textContent("摘要：第1轮已归档。")
                        .build(),
                Msg.builder().role(MsgRole.USER).textContent("第2轮问题").build(),
                Msg.builder().role(MsgRole.ASSISTANT).textContent("第2轮回答").build(),
                Msg.builder().role(MsgRole.USER).textContent("第3轮问题").build(),
                Msg.builder().role(MsgRole.ASSISTANT).textContent("第3轮回答").build()
        );
        stateStore.saveAgentState(33L, sessionKey, AgentState.builder()
                .userId("33")
                .sessionId(sessionKey)
                .context(context)
                .build());

        AtomicInteger compactionCalls = new AtomicInteger();
        ErpAgentProperties customProps2 = new ErpAgentProperties();
        McpServerProperties customMcpProps2 = new McpServerProperties();
        AgentModelFactory customFactory2 = new AgentModelFactory(new ModelCryptoService(customMcpProps2), customProps2);
        AgentRunRegistry customRegistry2 = new AgentRunRegistry();
        ErpAgentPromptBuilder customPrompt2 = new ErpAgentPromptBuilder(resourceCatalog);
        AgentCompactionService customCompaction2 = new AgentCompactionService(
                customProps2, sessionMapper, turnLogMapper, stateStore, customFactory2,
                customPrompt2, modelConfigService, customRegistry2);
        ErpAgentServiceImpl customService = new ErpAgentServiceImpl(
                customProps2, sessionMapper, turnLogMapper, stateStore, customFactory2,
                customPrompt2, modelConfigService,
                erpGatewayTool,
                new McpGatewayIdentityExecutor(customMcpProps2, adminUserService, permissionService, roleService),
                new AiUploadImageStager(customMcpProps2, fileService),
                objectMapper,
                customRegistry2,
                customCompaction2
        ) {
            @Override
            protected Optional<List<Msg>> runNativeCompaction(
                    Model model, RuntimeContext runtimeContext, List<Msg> messages,
                    int keepMessages, String sk, int contextWindow) {
                compactionCalls.incrementAndGet();
                return Optional.empty();
            }
        };

        AgentSessionCompactReqVO req = new AgentSessionCompactReqVO();
        req.setSessionKey(sessionKey);
        req.setKeepRecentTurns(2);

        AgentSessionCompactRespVO resp = customService.compactSession(33L, req);

        assertFalse(resp.getCompacted());
        assertEquals(0, compactionCalls.get());
        assertTrue(resp.getReason().contains("较短"));
    }

    @Test
    void compactSessionShouldKeepWholeRecentUserTurns() {
        String sessionKey = "ag_keep_whole_turns";
        sessionDb.put(sessionKey, ErpAgentSessionDO.builder()
                .id(32L).sessionKey(sessionKey).userId(32L).title("工具轮次压缩")
                .stateJson("{}").summaryText("").build());
        ToolUseBlock toolUse = ToolUseBlock.builder()
                .id("call-2")
                .name("erp_query")
                .input(Map.of("resource", "PROJECT"))
                .build();
        ToolResultBlock toolResult = ToolResultBlock.of(
                "call-2", "erp_query", TextBlock.builder().text("{\"total\":2}").build());
        List<Msg> context = List.of(
                Msg.builder().role(MsgRole.USER).textContent("第1轮问题").build(),
                Msg.builder().role(MsgRole.ASSISTANT).textContent("第1轮回答").build(),
                Msg.builder().role(MsgRole.USER).textContent("第2轮查询项目").build(),
                Msg.builder().role(MsgRole.ASSISTANT).content(toolUse).build(),
                Msg.builder().role(MsgRole.TOOL).content(toolResult).build(),
                Msg.builder().role(MsgRole.ASSISTANT).textContent("第2轮回答").build(),
                Msg.builder().role(MsgRole.USER).textContent("第3轮问题").build(),
                Msg.builder().role(MsgRole.ASSISTANT).textContent("第3轮回答").build()
        );
        stateStore.saveAgentState(32L, sessionKey, AgentState.builder()
                .userId("32")
                .sessionId(sessionKey)
                .context(context)
                .build());

        AtomicInteger capturedKeepMessages = new AtomicInteger(-1);
        ErpAgentProperties customProps3 = new ErpAgentProperties();
        McpServerProperties customMcpProps3 = new McpServerProperties();
        AgentModelFactory customFactory3 = new AgentModelFactory(new ModelCryptoService(customMcpProps3), customProps3);
        AgentRunRegistry customRegistry3 = new AgentRunRegistry();
        ErpAgentPromptBuilder customPrompt3 = new ErpAgentPromptBuilder(resourceCatalog);
        AgentCompactionService customCompaction3 = new AgentCompactionService(
                customProps3, sessionMapper, turnLogMapper, stateStore, customFactory3,
                customPrompt3, modelConfigService, customRegistry3);
        ErpAgentServiceImpl customService = new ErpAgentServiceImpl(
                customProps3, sessionMapper, turnLogMapper, stateStore, customFactory3,
                customPrompt3, modelConfigService,
                erpGatewayTool,
                new McpGatewayIdentityExecutor(customMcpProps3, adminUserService, permissionService, roleService),
                new AiUploadImageStager(customMcpProps3, fileService),
                objectMapper,
                customRegistry3,
                customCompaction3
        ) {
            @Override
            protected Optional<List<Msg>> runNativeCompaction(
                    Model model, RuntimeContext runtimeContext, List<Msg> messages,
                    int keepMessages, String sk, int contextWindow) {
                capturedKeepMessages.set(keepMessages);
                List<Msg> compacted = new ArrayList<>();
                compacted.add(Msg.builder()
                        .name(ConversationCompactor.SUMMARY_MSG_NAME)
                        .role(MsgRole.USER)
                        .textContent("摘要：第1轮已归档。")
                        .build());
                compacted.addAll(messages.subList(messages.size() - keepMessages, messages.size()));
                return Optional.of(compacted);
            }
        };

        AgentSessionCompactReqVO req = new AgentSessionCompactReqVO();
        req.setSessionKey(sessionKey);
        req.setKeepRecentTurns(2);

        AgentSessionCompactRespVO resp = customService.compactSession(32L, req);

        assertTrue(resp.getCompacted());
        assertEquals(6, capturedKeepMessages.get());
        assertEquals(2, resp.getCompactedMessages());
        AgentState reloaded = stateStore.loadAgentState(32L, sessionKey).orElseThrow();
        assertEquals(7, reloaded.getContext().size());
        assertEquals("第2轮查询项目", reloaded.getContext().get(1).getTextContent());
        assertEquals("第3轮回答", reloaded.getContext().get(6).getTextContent());
    }

    @Test
    void detachedRunShouldSurviveSseDisconnectAndSupportAttachReplay() throws Exception {
        CountDownLatch modelStarted = new CountDownLatch(1);
        CountDownLatch allowModelFinish = new CountDownLatch(1);
        AtomicBoolean agentInterrupted = new AtomicBoolean(false);

        ErpAgentProperties props = new ErpAgentProperties();
        props.setStreamEnabled(true);
        props.setRunTimeoutMs(60_000L);
        McpServerProperties mcpProps = new McpServerProperties();
        AgentModelFactory fakeFactory = new AgentModelFactory(new ModelCryptoService(mcpProps), props) {
            @Override
            public Model buildModel(ErpAiModelConfigDO config, boolean stream, String primaryImageFilename) {
                return new Model() {
                    @Override
                    public Flux<ChatResponse> stream(
                            List<Msg> messages,
                            List<io.agentscope.core.model.ToolSchema> tools,
                            io.agentscope.core.model.GenerateOptions options) {
                        return Flux.create(sink -> {
                            modelStarted.countDown();
                            sink.onCancel(() -> agentInterrupted.set(true));
                            new Thread(() -> {
                                try {
                                    sink.next(ChatResponse.builder()
                                            .content(List.of(io.agentscope.core.message.TextBlock.builder().text("第一段").build()))
                                            .build());
                                    allowModelFinish.await(5, TimeUnit.SECONDS);
                                    sink.next(ChatResponse.builder()
                                            .content(List.of(io.agentscope.core.message.TextBlock.builder().text("第二段").build()))
                                            .build());
                                    sink.complete();
                                } catch (InterruptedException ignored) {
                                    Thread.currentThread().interrupt();
                                }
                            }).start();
                        });
                    }

                    @Override
                    public String getModelName() {
                        return "fake-stream-model";
                    }
                };
            }
        };

        Queue<RecordingSseEmitter> emitterQueue = new ArrayDeque<>();
        RecordingSseEmitter brokenEmitter = new RecordingSseEmitter(true);
        RecordingSseEmitter reattachedEmitter = new RecordingSseEmitter(false);
        RecordingSseEmitter idleEmitter = new RecordingSseEmitter(false);
        emitterQueue.add(brokenEmitter);
        emitterQueue.add(reattachedEmitter);
        emitterQueue.add(idleEmitter);

        AgentRunRegistry detachedRegistry = new AgentRunRegistry();
        ErpAgentPromptBuilder detachedPrompt = new ErpAgentPromptBuilder(resourceCatalog);
        AgentCompactionService detachedCompaction = new AgentCompactionService(
                props, sessionMapper, turnLogMapper, stateStore, fakeFactory,
                detachedPrompt, modelConfigService, detachedRegistry);
        ErpAgentServiceImpl detachedService = new ErpAgentServiceImpl(
                props, sessionMapper, turnLogMapper, stateStore, fakeFactory,
                detachedPrompt, modelConfigService,
                erpGatewayTool,
                new McpGatewayIdentityExecutor(mcpProps, adminUserService, permissionService, roleService),
                new AiUploadImageStager(mcpProps, fileService),
                objectMapper,
                detachedRegistry,
                detachedCompaction
        ) {
            @Override
            protected SseEmitter createSseEmitter() {
                return emitterQueue.remove();
            }
        };

        String sessionKey = detachedService.createSession(40L, null).getSessionKey();
        SseEmitter initialEmitter = detachedService.streamChat(40L, sessionKey, "测试刷新不断流", null, null);
        assertSame(brokenEmitter, initialEmitter);
        assertTrue(modelStarted.await(3, TimeUnit.SECONDS));

        // Wait briefly so first chunk hits brokenEmitter (throws IOException) and gets detached without interrupting agent
        Thread.sleep(150);
        assertFalse(agentInterrupted.get(), "SSE disconnect must NOT interrupt background Agent");
        assertTrue(detachedService.listSessions(40L).get(0).getRunning(), "Session must still be running");

        // Concurrent send must still see AGENT_SESSION_BUSY
        ServiceException busyEx = assertThrows(ServiceException.class,
                () -> detachedService.streamChat(40L, sessionKey, "重复发", null, null));
        assertEquals(AGENT_SESSION_BUSY.getCode(), busyEx.getCode());

        // Re-attach after refresh
        SseEmitter attached = detachedService.attachChat(40L, sessionKey);
        assertSame(reattachedEmitter, attached);

        // Let model finish
        allowModelFinish.countDown();
        assertTrue(reattachedEmitter.awaitComplete(5, TimeUnit.SECONDS));

        String replayed = reattachedEmitter.joinedOutput();
        assertTrue(replayed.contains("event:snapshot"), "Reattached client must receive snapshot");
        assertTrue(replayed.contains("event:done"), "Reattached client must receive done");
        assertFalse(detachedService.listSessions(40L).get(0).getRunning());

        // Persisted assistant turn must contain full reply
        List<ErpAgentTurnLogDO> savedTurns = turnLogMapper.selectListBySessionKey(sessionKey);
        assertEquals(2, savedTurns.size());
        assertEquals("SUCCESS", savedTurns.get(1).getStatus());
        assertTrue(savedTurns.get(1).getContentText().contains("第一段"));

        // Attaching when idle must emit event:idle and complete immediately
        SseEmitter idle = detachedService.attachChat(40L, sessionKey);
        assertSame(idleEmitter, idle);
        assertTrue(idleEmitter.awaitComplete(2, TimeUnit.SECONDS));
        assertTrue(idleEmitter.joinedOutput().contains("event:idle"));
    }

    @Test
    void defaultSseTimeoutShouldExceedRunTimeout() {
        ErpAgentProperties defaults = new ErpAgentProperties();
        assertTrue(defaults.getSseTimeoutMs() >= defaults.getRunTimeoutMs(),
                "Default sseTimeoutMs should be >= runTimeoutMs to avoid premature SSE timeout");
    }

    @Test
    void stopAndDeleteShouldFinalizeRunWithoutLeavingActiveState() throws Exception {
        CountDownLatch modelStarted = new CountDownLatch(1);
        ErpAgentProperties props = new ErpAgentProperties();
        props.setStreamEnabled(true);
        props.setRunTimeoutMs(60_000L);
        McpServerProperties mcpProps = new McpServerProperties();

        AgentModelFactory fakeFactory = new AgentModelFactory(new ModelCryptoService(mcpProps), props) {
            @Override
            public Model buildModel(ErpAiModelConfigDO config, boolean stream, String primaryImageFilename) {
                return new Model() {
                    @Override
                    public Flux<ChatResponse> stream(
                            List<Msg> messages,
                            List<io.agentscope.core.model.ToolSchema> tools,
                            io.agentscope.core.model.GenerateOptions options) {
                        modelStarted.countDown();
                        return Flux.never();
                    }

                    @Override
                    public String getModelName() {
                        return "never-finish-model";
                    }
                };
            }
        };

        Queue<RecordingSseEmitter> emitterQueue = new ArrayDeque<>();
        RecordingSseEmitter firstEmitter = new RecordingSseEmitter(false);
        RecordingSseEmitter secondEmitter = new RecordingSseEmitter(false);
        emitterQueue.add(firstEmitter);
        emitterQueue.add(secondEmitter);

        AgentRunRegistry stopRegistry = new AgentRunRegistry();
        ErpAgentPromptBuilder stopPrompt = new ErpAgentPromptBuilder(resourceCatalog);
        AgentCompactionService stopCompaction = new AgentCompactionService(
                props, sessionMapper, turnLogMapper, stateStore, fakeFactory,
                stopPrompt, modelConfigService, stopRegistry);
        ErpAgentServiceImpl stopService = new ErpAgentServiceImpl(
                props, sessionMapper, turnLogMapper, stateStore, fakeFactory,
                stopPrompt, modelConfigService,
                erpGatewayTool,
                new McpGatewayIdentityExecutor(mcpProps, adminUserService, permissionService, roleService),
                new AiUploadImageStager(mcpProps, fileService),
                objectMapper,
                stopRegistry,
                stopCompaction
        ) {
            @Override
            protected SseEmitter createSseEmitter() {
                return emitterQueue.remove();
            }
        };

        String sessionKey = stopService.createSession(60L, null).getSessionKey();
        stopService.streamChat(60L, sessionKey, "停止测试", null, null);
        assertTrue(modelStarted.await(3, TimeUnit.SECONDS));

        stopService.stopChat(60L, sessionKey);
        assertFalse(stopService.listSessions(60L).get(0).getRunning());

        // 停止收尾完成后必须能立即继续发送，不能永久命中 AGENT_SESSION_BUSY
        assertNotNull(stopService.streamChat(60L, sessionKey, "停止后重发", null, null));

        stopService.deleteSession(60L, sessionKey);
        assertFalse(sessionDb.containsKey(sessionKey));
        assertTrue(turnDb.stream().noneMatch(row -> Objects.equals(sessionKey, row.getSessionKey())));
    }

    @Test
    void deleteShouldSerializeBeforeCompactReservation() throws Exception {
        String sessionKey = "ag_delete_before_compact";
        sessionDb.put(sessionKey, ErpAgentSessionDO.builder()
                .id(70L).sessionKey(sessionKey).userId(70L).title("删除先到")
                .stateJson("{}").summaryText("").compactedCount(0).build());

        CountDownLatch deleteStarted = new CountDownLatch(1);
        CountDownLatch allowDeleteFinish = new CountDownLatch(1);
        lenient().when(sessionMapper.deleteById(any(Long.class)))
                .thenAnswer(inv -> {
                    deleteStarted.countDown();
                    try {
                        allowDeleteFinish.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    }
                    Long id = inv.getArgument(0);
                    sessionDb.entrySet().removeIf(entry -> Objects.equals(entry.getValue().getId(), id));
                    return 1;
                });

        CompletableFuture<Void> deleteFuture = CompletableFuture.runAsync(
                () -> service.deleteSession(70L, sessionKey));
        assertTrue(deleteStarted.await(3, TimeUnit.SECONDS));

        AgentSessionCompactReqVO req = new AgentSessionCompactReqVO();
        req.setSessionKey(sessionKey);
        req.setKeepRecentTurns(2);
        req.setForce(true);
        CompletableFuture<AgentSessionCompactRespVO> compactFuture = CompletableFuture.supplyAsync(
                () -> service.compactSession(70L, req));

        // delete 持锁期间 compact 不得越过校验占位
        Thread.sleep(150);
        allowDeleteFinish.countDown();
        deleteFuture.get(5, TimeUnit.SECONDS);
        assertThrows(ExecutionException.class, () -> compactFuture.get(5, TimeUnit.SECONDS));
        assertFalse(sessionDb.containsKey(sessionKey));
    }

    @Test
    void compactSessionShouldSerializeAgainstConcurrentChatCompactAndDelete() throws Exception {
        String sessionKey = "ag_compact_lock";
        ErpAgentSessionDO session = ErpAgentSessionDO.builder()
                .id(5L)
                .sessionKey(sessionKey)
                .userId(50L)
                .title("并发锁测试")
                .stateJson("{}")
                .summaryText("")
                .compactedCount(0)
                .compactedBeforeTurnId(0L)
                .lastPromptTokens(0)
                .lastUsageTurnId(0L)
                .build();
        sessionDb.put(sessionKey, session);

        List<Msg> msgs = new ArrayList<>();
        String longPad = "镇江项目安装工程材料采购与现场记工明细核对口径说明，包含镀锌钢管DN50、阀门配件及人工出勤班组信息。";
        for (int i = 1; i <= 3; i++) {
            long uid = 500L + (i * 2L - 1);
            long aid = 500L + (i * 2L);
            String uText = "用户提问 " + i + "：" + longPad.repeat(3);
            String aText = "助手回答 " + i + "：" + longPad.repeat(4);
            turnDb.add(ErpAgentTurnLogDO.builder().id(uid).sessionKey(sessionKey).userId(50L).turnIndex(i * 2 - 1).role("user").contentText(uText).build());
            turnDb.add(ErpAgentTurnLogDO.builder().id(aid).sessionKey(sessionKey).userId(50L).turnIndex(i * 2).role("assistant").contentText(aText).build());
            msgs.add(Msg.builder().role(MsgRole.USER).textContent(uText).build());
            msgs.add(Msg.builder().role(MsgRole.ASSISTANT).textContent(aText).build());
        }
        stateStore.saveAgentState(50L, sessionKey, AgentState.builder()
                .userId("50")
                .sessionId(sessionKey)
                .context(msgs)
                .build());

        CountDownLatch compactionStarted = new CountDownLatch(1);
        CountDownLatch allowCompactionFinish = new CountDownLatch(1);
        RecordingSseEmitter attachIdleEmitter = new RecordingSseEmitter(false);
        ErpAgentProperties props = new ErpAgentProperties();
        McpServerProperties mcpProps = new McpServerProperties();

        AgentModelFactory blockingFactory = new AgentModelFactory(new ModelCryptoService(mcpProps), props);
        AgentRunRegistry blockingRegistry = new AgentRunRegistry();
        ErpAgentPromptBuilder blockingPrompt = new ErpAgentPromptBuilder(resourceCatalog);
        AgentCompactionService blockingCompaction = new AgentCompactionService(
                props, sessionMapper, turnLogMapper, stateStore, blockingFactory,
                blockingPrompt, modelConfigService, blockingRegistry);
        ErpAgentServiceImpl blockingCompactService = new ErpAgentServiceImpl(
                props, sessionMapper, turnLogMapper, stateStore, blockingFactory,
                blockingPrompt, modelConfigService,
                erpGatewayTool,
                new McpGatewayIdentityExecutor(mcpProps, adminUserService, permissionService, roleService),
                new AiUploadImageStager(mcpProps, fileService),
                objectMapper,
                blockingRegistry,
                blockingCompaction
        ) {
            @Override
            protected SseEmitter createSseEmitter() {
                return attachIdleEmitter;
            }

            @Override
            protected Optional<List<Msg>> runNativeCompaction(
                    Model model, RuntimeContext runtimeContext, List<Msg> context,
                    int keepMessages, String sk, int contextWindow) {
                compactionStarted.countDown();
                try {
                    allowCompactionFinish.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                Model stubSummaryModel = new Model() {
                    @Override
                    public Flux<ChatResponse> stream(
                            List<Msg> m,
                            List<io.agentscope.core.model.ToolSchema> t,
                            io.agentscope.core.model.GenerateOptions o) {
                        return Flux.just(ChatResponse.builder()
                                .content(List.of(TextBlock.builder()
                                        .text("摘要：并发锁验证完成。")
                                        .build()))
                                .build());
                    }

                    @Override
                    public String getModelName() {
                        return "stub";
                    }
                };
                return super.runNativeCompaction(stubSummaryModel, runtimeContext, context, keepMessages, sk, contextWindow);
            }
        };

        AgentSessionCompactReqVO req = new AgentSessionCompactReqVO();
        req.setSessionKey(sessionKey);
        req.setKeepRecentTurns(1);
        req.setForce(true);

        CompletableFuture<AgentSessionCompactRespVO> future = CompletableFuture.supplyAsync(
                () -> blockingCompactService.compactSession(50L, req));
        assertTrue(compactionStarted.await(3, TimeUnit.SECONDS));

        // While compacting: concurrent streamChat, compactSession, and deleteSession must all fail with AGENT_SESSION_BUSY
        ServiceException chatEx = assertThrows(ServiceException.class,
                () -> blockingCompactService.streamChat(50L, sessionKey, "并发发送", null, null));
        assertEquals(AGENT_SESSION_BUSY.getCode(), chatEx.getCode());

        ServiceException compactEx = assertThrows(ServiceException.class,
                () -> blockingCompactService.compactSession(50L, req));
        assertEquals(AGENT_SESSION_BUSY.getCode(), compactEx.getCode());

        ServiceException deleteEx = assertThrows(ServiceException.class,
                () -> blockingCompactService.deleteSession(50L, sessionKey));
        assertEquals(AGENT_SESSION_BUSY.getCode(), deleteEx.getCode());

        // Compaction slot must NOT appear as a running chat stream or accept attach replay
        assertFalse(blockingCompactService.listSessions(50L).get(0).getRunning());
        SseEmitter attached = blockingCompactService.attachChat(50L, sessionKey);
        assertSame(attachIdleEmitter, attached);
        assertTrue(attachIdleEmitter.awaitComplete(2, TimeUnit.SECONDS));
        assertTrue(attachIdleEmitter.joinedOutput().contains("event:idle"));

        // Release compaction and wait for completion
        allowCompactionFinish.countDown();
        AgentSessionCompactRespVO resp = future.get(5, TimeUnit.SECONDS);
        assertTrue(resp.getCompacted());

        // Slot must be released cleanly afterwards
        AgentSessionCompactRespVO followUp = blockingCompactService.compactSession(50L, req);
        assertNotNull(followUp);
    }

    @Test
    void preTurnCompactionShouldRunAsyncBroadcastCompactedEventAndAlignTurnCursor() throws Exception {
        String sessionKey = "ag_async_pre_compact";
        ErpAgentSessionDO session = ErpAgentSessionDO.builder()
                .id(80L)
                .sessionKey(sessionKey)
                .userId(80L)
                .title("异步预压缩")
                .stateJson("{}")
                .summaryText("")
                .compactedCount(0)
                .compactedBeforeTurnId(0L)
                .lastPromptTokens(0)
                .lastUsageTurnId(0L)
                .build();
        sessionDb.put(sessionKey, session);

        String longText = "采购订单核对与项目材料口径说明。".repeat(80);
        List<Msg> context = new ArrayList<>();
        for (int i = 1; i <= 2; i++) {
            long uid = 800L + (i * 2L - 1);
            long aid = 800L + (i * 2L);
            turnDb.add(ErpAgentTurnLogDO.builder()
                    .id(uid).sessionKey(sessionKey).userId(80L)
                    .turnIndex(i * 2 - 1).role("user").contentText("历史提问" + i + longText).build());
            turnDb.add(ErpAgentTurnLogDO.builder()
                    .id(aid).sessionKey(sessionKey).userId(80L)
                    .turnIndex(i * 2).role("assistant").contentText("历史回答" + i + longText).build());
            context.add(Msg.builder().role(MsgRole.USER).textContent("历史提问" + i + longText).build());
            context.add(Msg.builder().role(MsgRole.ASSISTANT).textContent("历史回答" + i + longText).build());
        }
        stateStore.saveAgentState(80L, sessionKey, AgentState.builder()
                .userId("80")
                .sessionId(sessionKey)
                .context(context)
                .build());

        ErpAiModelConfigDO smallModel = new ErpAiModelConfigDO();
        smallModel.setId(801L);
        smallModel.setName("small-model");
        smallModel.setModelId("small-model");
        smallModel.setProvider("OPENAI_COMPAT");
        smallModel.setBaseUrl("http://127.0.0.1:9999/v1");
        smallModel.setContextWindow(4096);
        smallModel.setTimeoutSeconds(30);
        smallModel.setTemperature(new BigDecimal("0.10"));
        smallModel.setReasoningEffort("NONE");
        lenient().when(modelConfigService.getActiveDefaultModelConfig()).thenReturn(smallModel);

        CountDownLatch preCompactEntered = new CountDownLatch(1);
        CountDownLatch allowPreCompactFinish = new CountDownLatch(1);
        RecordingSseEmitter emitter = new RecordingSseEmitter(false);
        ErpAgentProperties props = new ErpAgentProperties();
        props.setStreamEnabled(true);
        props.setCompactionToolSchemaBudget(128);
        props.setCompactionReserved(256);
        props.setCompactionTriggerRatio(0.50d);
        props.setCompactionKeepMessages(2);
        props.setRunTimeoutMs(60_000L);
        McpServerProperties mcpProps = new McpServerProperties();
        AgentModelFactory fakeFactory = new AgentModelFactory(new ModelCryptoService(mcpProps), props) {
            @Override
            public Model buildModel(ErpAiModelConfigDO config, boolean stream, String primaryImageFilename) {
                return new Model() {
                    @Override
                    public Flux<ChatResponse> stream(
                            List<Msg> messages,
                            List<io.agentscope.core.model.ToolSchema> tools,
                            io.agentscope.core.model.GenerateOptions options) {
                        return Flux.just(ChatResponse.builder()
                                .content(List.of(TextBlock.builder().text("继续处理本轮请求").build()))
                                .build());
                    }

                    @Override
                    public String getModelName() {
                        return "fake-stream-model";
                    }
                };
            }

            @Override
            public Model buildModel(
                    ErpAiModelConfigDO config, boolean stream, String primaryImageFilename, boolean reasoningEnabled) {
                return buildModel(config, stream, primaryImageFilename);
            }
        };
        AgentRunRegistry registry = new AgentRunRegistry();
        ErpAgentPromptBuilder promptBuilder = new ErpAgentPromptBuilder(resourceCatalog);
        AgentCompactionService asyncCompaction = new AgentCompactionService(
                props, sessionMapper, turnLogMapper, stateStore, fakeFactory,
                promptBuilder, modelConfigService, registry) {
            @Override
            protected Optional<List<Msg>> runNativeCompaction(
                    Model model, RuntimeContext runtimeContext, List<Msg> messages,
                    int keepMessages, String sk, int contextWindow) {
                preCompactEntered.countDown();
                try {
                    allowPreCompactFinish.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                List<Msg> compacted = new ArrayList<>();
                compacted.add(Msg.builder()
                        .name(ConversationCompactor.SUMMARY_MSG_NAME)
                        .role(MsgRole.USER)
                        .textContent("摘要：已归档历史第1轮对话。")
                        .build());
                compacted.addAll(messages.subList(messages.size() - keepMessages, messages.size()));
                return Optional.of(compacted);
            }
        };
        ErpAgentServiceImpl asyncService = new ErpAgentServiceImpl(
                props, sessionMapper, turnLogMapper, stateStore, fakeFactory,
                promptBuilder, modelConfigService, erpGatewayTool,
                new McpGatewayIdentityExecutor(mcpProps, adminUserService, permissionService, roleService),
                new AiUploadImageStager(mcpProps, fileService), objectMapper, registry, asyncCompaction) {
            @Override
            protected SseEmitter createSseEmitter() {
                return emitter;
            }
        };

        SseEmitter returned = asyncService.streamChat(80L, sessionKey, "第3轮新问题", null, null);
        assertSame(emitter, returned);
        // streamChat must return immediately before pre-compaction completes
        assertTrue(preCompactEntered.await(3, TimeUnit.SECONDS));
        assertFalse(emitter.awaitComplete(50, TimeUnit.MILLISECONDS));

        allowPreCompactFinish.countDown();
        assertTrue(emitter.awaitComplete(5, TimeUnit.SECONDS));

        String output = emitter.joinedOutput();
        assertTrue(output.contains("event:session"));
        assertTrue(output.contains("event:compacted"));
        assertEquals(1, output.split("event:compacted", -1).length - 1,
                "compacted SSE event must be emitted once for pre-turn compaction");
        assertTrue(output.contains("event:done"));
        assertEquals(802L, sessionDb.get(sessionKey).getCompactedBeforeTurnId(),
                "cursor must align against historical turns before the newly inserted current user turn");
        assertTrue(turnDb.stream().anyMatch(t -> "assistant".equals(t.getRole())
                && "SUCCESS".equals(t.getStatus())
                && t.getContentText().contains("继续处理本轮请求")));
    }

    @Test
    void preTurnCompactionFailureShouldDegradeGracefullyWithoutAbortingChat() throws Exception {
        String sessionKey = "ag_pre_compact_fail";
        ErpAgentSessionDO session = ErpAgentSessionDO.builder()
                .id(81L)
                .sessionKey(sessionKey)
                .userId(81L)
                .title("预压缩降级")
                .stateJson("{}")
                .summaryText("")
                .compactedCount(0)
                .compactedBeforeTurnId(0L)
                .lastPromptTokens(0)
                .lastUsageTurnId(0L)
                .build();
        sessionDb.put(sessionKey, session);

        RecordingSseEmitter emitter = new RecordingSseEmitter(false);
        ErpAgentProperties props = new ErpAgentProperties();
        props.setStreamEnabled(true);
        props.setRunTimeoutMs(60_000L);
        McpServerProperties mcpProps = new McpServerProperties();
        AgentModelFactory fakeFactory = new AgentModelFactory(new ModelCryptoService(mcpProps), props) {
            @Override
            public Model buildModel(ErpAiModelConfigDO config, boolean stream, String primaryImageFilename) {
                return new Model() {
                    @Override
                    public Flux<ChatResponse> stream(
                            List<Msg> messages,
                            List<io.agentscope.core.model.ToolSchema> tools,
                            io.agentscope.core.model.GenerateOptions options) {
                        return Flux.just(ChatResponse.builder()
                                .content(List.of(TextBlock.builder().text("降级后正常回复").build()))
                                .build());
                    }

                    @Override
                    public String getModelName() {
                        return "fake-stream-model";
                    }
                };
            }

            @Override
            public Model buildModel(
                    ErpAiModelConfigDO config, boolean stream, String primaryImageFilename, boolean reasoningEnabled) {
                return buildModel(config, stream, primaryImageFilename);
            }
        };
        AgentRunRegistry registry = new AgentRunRegistry();
        ErpAgentPromptBuilder promptBuilder = new ErpAgentPromptBuilder(resourceCatalog);
        AgentCompactionService failingCompaction = new AgentCompactionService(
                props, sessionMapper, turnLogMapper, stateStore, fakeFactory,
                promptBuilder, modelConfigService, registry) {
            @Override
            public AgentSessionCompactRespVO preCompactBeforeTurn(
                    Long userId, ErpAgentSessionDO s, ErpAiModelConfigDO mc,
                    Model cm, RuntimeContext rc, String sp, List<ErpAgentTurnLogDO> historicalTurnLogs) {
                throw new RuntimeException("summary provider timeout");
            }
        };
        ErpAgentServiceImpl resilientService = new ErpAgentServiceImpl(
                props, sessionMapper, turnLogMapper, stateStore, fakeFactory,
                promptBuilder, modelConfigService, erpGatewayTool,
                new McpGatewayIdentityExecutor(mcpProps, adminUserService, permissionService, roleService),
                new AiUploadImageStager(mcpProps, fileService), objectMapper, registry, failingCompaction) {
            @Override
            protected SseEmitter createSseEmitter() {
                return emitter;
            }
        };

        SseEmitter returned = resilientService.streamChat(81L, sessionKey, "测试降级", null, null);
        assertSame(emitter, returned);
        assertTrue(emitter.awaitComplete(5, TimeUnit.SECONDS));

        String output = emitter.joinedOutput();
        assertTrue(output.contains("event:done"));
        assertTrue(output.contains("status=SUCCESS") || output.contains("\"status\":\"SUCCESS\""));
        assertTrue(output.contains("降级后正常回复"));
        assertTrue(turnDb.stream().anyMatch(t -> "assistant".equals(t.getRole())
                && "SUCCESS".equals(t.getStatus())
                && t.getContentText().contains("降级后正常回复")));
    }

    private static class RecordingSseEmitter extends SseEmitter {
        private final boolean throwOnSend;
        private final List<String> events = new CopyOnWriteArrayList<>();
        private final CountDownLatch completedLatch = new CountDownLatch(1);

        RecordingSseEmitter(boolean throwOnSend) {
            super(60_000L);
            this.throwOnSend = throwOnSend;
        }

        @Override
        public void send(SseEventBuilder builder) throws IOException {
            StringBuilder sb = new StringBuilder();
            for (DataWithMediaType part : builder.build()) {
                sb.append(part.getData());
            }
            String payload = sb.toString();
            if (throwOnSend && !payload.contains("event:session")) {
                throw new IOException("Client aborted connection");
            }
            events.add(payload);
        }

        @Override
        public void complete() {
            completedLatch.countDown();
        }

        boolean awaitComplete(long timeout, TimeUnit unit) throws InterruptedException {
            return completedLatch.await(timeout, unit);
        }

        String joinedOutput() {
            return String.join("", events);
        }
    }

}
