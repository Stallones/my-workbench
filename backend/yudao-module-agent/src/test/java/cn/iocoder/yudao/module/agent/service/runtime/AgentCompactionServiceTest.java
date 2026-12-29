package cn.iocoder.yudao.module.agent.service.runtime;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.agent.controller.admin.vo.AgentSessionCompactReqVO;
import cn.iocoder.yudao.module.agent.controller.admin.vo.AgentSessionCompactRespVO;
import cn.iocoder.yudao.module.agent.dal.dataobject.session.ErpAgentSessionDO;
import cn.iocoder.yudao.module.agent.dal.dataobject.session.ErpAgentTurnLogDO;
import cn.iocoder.yudao.module.agent.dal.mysql.session.ErpAgentSessionMapper;
import cn.iocoder.yudao.module.agent.dal.mysql.session.ErpAgentTurnLogMapper;
import cn.iocoder.yudao.module.agent.framework.config.ErpAgentProperties;
import cn.iocoder.yudao.module.agent.service.model.AgentModelFactory;
import cn.iocoder.yudao.module.agent.service.runtime.AgentRunRegistry.ActiveRun;
import cn.iocoder.yudao.module.agent.service.state.DbAgentStateStore;
import cn.iocoder.yudao.module.mcp.dal.dataobject.model.ErpAiModelConfigDO;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import cn.iocoder.yudao.module.mcp.framework.support.ModelCryptoService;
import cn.iocoder.yudao.module.mcp.service.model.ErpAiModelConfigService;
import cn.iocoder.yudao.module.mcp.tool.gateway.ErpResourceCatalog;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.message.Base64Source;
import io.agentscope.core.message.ImageBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.ToolSchema;
import io.agentscope.core.state.AgentState;
import io.agentscope.harness.agent.memory.compaction.CompactionConfig;
import io.agentscope.harness.agent.memory.compaction.ConversationCompactor;
import io.agentscope.harness.agent.memory.compaction.TokenCounterUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static cn.iocoder.yudao.module.agent.enums.AgentErrorCodeConstants.AGENT_MODEL_NOT_READY;
import static cn.iocoder.yudao.module.agent.enums.AgentErrorCodeConstants.AGENT_SESSION_BUSY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * {@link AgentCompactionService} 单元测试：覆盖压缩边界、keepRecentTurns 钳位、异常释放锁与并发占用。
 */
@ExtendWith(MockitoExtension.class)
class AgentCompactionServiceTest {

    @Mock
    private ErpAgentSessionMapper sessionMapper;
    @Mock
    private ErpAgentTurnLogMapper turnLogMapper;
    @Mock
    private ErpAiModelConfigService modelConfigService;
    @Mock
    private ErpResourceCatalog resourceCatalog;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Map<String, ErpAgentSessionDO> sessionDb = new ConcurrentHashMap<>();
    private final List<ErpAgentTurnLogDO> turnDb = new CopyOnWriteArrayList<>();

    private DbAgentStateStore stateStore;
    private AgentRunRegistry runRegistry;
    private AgentCompactionService compactionService;
    private ErpAiModelConfigDO activeModel;

    @BeforeEach
    void setUp() {
        sessionDb.clear();
        turnDb.clear();

        lenient().when(sessionMapper.selectBySessionKey(anyString()))
                .thenAnswer(inv -> sessionDb.get(inv.getArgument(0, String.class)));
        lenient().when(sessionMapper.updateById(any(ErpAgentSessionDO.class)))
                .thenAnswer(inv -> {
                    ErpAgentSessionDO s = inv.getArgument(0);
                    sessionDb.put(s.getSessionKey(), s);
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
        lenient().when(resourceCatalog.renderIndexMarkdown()).thenReturn("# ERP 索引");

        activeModel = ErpAiModelConfigDO.builder()
                .id(1L)
                .name("test-model")
                .provider("OPENAI_COMPAT")
                .baseUrl("http://127.0.0.1:18080/v1")
                .apiKeyEncrypted("")
                .modelId("test-gpt")
                .contextWindow(16384)
                .temperature(new BigDecimal("0.10"))
                .timeoutSeconds(15)
                .build();
        lenient().when(modelConfigService.getActiveDefaultModelConfig()).thenReturn(activeModel);

        ErpAgentProperties props = new ErpAgentProperties();
        McpServerProperties mcpProps = new McpServerProperties();
        stateStore = new DbAgentStateStore(sessionMapper, objectMapper);
        runRegistry = new AgentRunRegistry();
        AgentModelFactory modelFactory = new AgentModelFactory(new ModelCryptoService(mcpProps), props);
        compactionService = new AgentCompactionService(
                props, sessionMapper, turnLogMapper, stateStore, modelFactory,
                new ErpAgentPromptBuilder(resourceCatalog), modelConfigService, runRegistry);
    }

    @Test
    void emptyContext_returnsNotCompactedAndReleasesActiveRun() {
        String sessionKey = "ag_comp_empty";
        sessionDb.put(sessionKey, ErpAgentSessionDO.builder()
                .id(1L).sessionKey(sessionKey).userId(1L).title("空会话").stateJson("{}").build());

        AgentSessionCompactReqVO req = new AgentSessionCompactReqVO();
        req.setSessionKey(sessionKey);
        AgentSessionCompactRespVO resp = compactionService.compactSession(1L, req);

        assertFalse(resp.getCompacted());
        assertNull(runRegistry.get(runRegistry.buildRunKey(1L, sessionKey)));
    }

    @Test
    void keepRecentTurns_clampsLowAndHighBounds() {
        String sessionKey = "ag_comp_clamp";
        sessionDb.put(sessionKey, ErpAgentSessionDO.builder()
                .id(2L).sessionKey(sessionKey).userId(2L).title("钳位测试")
                .stateJson("{}").summaryText("").compactedCount(0).build());
        List<Msg> msgs = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            turnDb.add(ErpAgentTurnLogDO.builder().id(i * 2L - 1).sessionKey(sessionKey).userId(2L)
                    .turnIndex(i * 2 - 1).role("user").contentText("问题" + i).build());
            turnDb.add(ErpAgentTurnLogDO.builder().id(i * 2L).sessionKey(sessionKey).userId(2L)
                    .turnIndex(i * 2).role("assistant").contentText("回答" + i).build());
            msgs.add(Msg.builder().role(MsgRole.USER).textContent("问题" + i).build());
            msgs.add(Msg.builder().role(MsgRole.ASSISTANT).textContent("回答" + i).build());
        }
        stateStore.saveAgentState(2L, sessionKey, AgentState.builder()
                .userId("2").sessionId(sessionKey).context(msgs).build());

        // 0 应钳位为 1（保留最后 1 轮共 2 条消息）
        AtomicInteger capturedKeep = new AtomicInteger(-1);
        AgentSessionCompactReqVO lowReq = new AgentSessionCompactReqVO();
        lowReq.setSessionKey(sessionKey);
        lowReq.setKeepRecentTurns(0);
        AgentSessionCompactRespVO lowResp = compactionService.compactSession(2L, lowReq,
                (model, rc, ctx, keepMessages, sk, win) -> {
                    capturedKeep.set(keepMessages);
                    List<Msg> compacted = new ArrayList<>();
                    compacted.add(Msg.builder()
                            .name(ConversationCompactor.SUMMARY_MSG_NAME)
                            .role(MsgRole.USER)
                            .textContent("摘要：前两轮已压缩。")
                            .build());
                    compacted.addAll(ctx.subList(ctx.size() - keepMessages, ctx.size()));
                    return Optional.of(compacted);
                });
        assertTrue(lowResp.getCompacted());
        assertEquals(2, capturedKeep.get());
        assertEquals(4, lowResp.getCompactedMessages());
        assertEquals(1, sessionDb.get(sessionKey).getCompactedCount());
        assertEquals(0, sessionDb.get(sessionKey).getLastPromptTokens());
        assertEquals(0L, sessionDb.get(sessionKey).getLastUsageTurnId());
        assertEquals(4L, sessionDb.get(sessionKey).getCompactedBeforeTurnId());

        // 99 应钳位为 10，此时用户轮数 <= 10 直接跳过压缩
        AgentSessionCompactReqVO highReq = new AgentSessionCompactReqVO();
        highReq.setSessionKey(sessionKey);
        highReq.setKeepRecentTurns(99);
        AgentSessionCompactRespVO highResp = compactionService.compactSession(2L, highReq,
                (model, rc, ctx, keepMessages, sk, win) -> {
                    throw new AssertionError("Should skip compaction when user turns <= clamped keepTurns");
                });
        assertFalse(highResp.getCompacted());
    }

    @Test
    void modelNotReady_throwsAndReleasesActiveRun() {
        String sessionKey = "ag_comp_no_model";
        sessionDb.put(sessionKey, ErpAgentSessionDO.builder()
                .id(3L).sessionKey(sessionKey).userId(3L).title("无模型").stateJson("{}").build());
        when(modelConfigService.getActiveDefaultModelConfig())
                .thenThrow(new ServiceException(AGENT_MODEL_NOT_READY.getCode(), "未配置模型"));

        AgentSessionCompactReqVO req = new AgentSessionCompactReqVO();
        req.setSessionKey(sessionKey);
        ServiceException ex = assertThrows(ServiceException.class,
                () -> compactionService.compactSession(3L, req));
        assertEquals(AGENT_MODEL_NOT_READY.getCode(), ex.getCode());
        assertNull(runRegistry.get(runRegistry.buildRunKey(3L, sessionKey)));

        // 模型恢复后可立即重试，不会被 AGENT_SESSION_BUSY 锁死
        doReturn(activeModel).when(modelConfigService).getActiveDefaultModelConfig();
        AgentSessionCompactRespVO retryResp = compactionService.compactSession(3L, req);
        assertFalse(retryResp.getCompacted());
    }

    @Test
    void activeChatRun_blocksCompactionWithBusyError() {
        String sessionKey = "ag_comp_busy";
        sessionDb.put(sessionKey, ErpAgentSessionDO.builder()
                .id(4L).sessionKey(sessionKey).userId(4L).title("运行中").stateJson("{}").build());
        String runKey = runRegistry.buildRunKey(4L, sessionKey);
        ActiveRun chatRun = new ActiveRun(4L, sessionKey);
        assertTrue(runRegistry.tryRegister(runKey, chatRun));

        AgentSessionCompactReqVO req = new AgentSessionCompactReqVO();
        req.setSessionKey(sessionKey);
        ServiceException ex = assertThrows(ServiceException.class,
                () -> compactionService.compactSession(4L, req));
        assertEquals(AGENT_SESSION_BUSY.getCode(), ex.getCode());

        runRegistry.remove(runKey, chatRun);
    }

    @Test
    void dynamicBudgetShouldScaleFrom32KTo128KWithoutFixed24000Cap() {
        AgentCompactionService.CompactionBudget budget32K =
                compactionService.calculateCompactionBudget(32 * 1024, "系统提示词");
        AgentCompactionService.CompactionBudget budget64K =
                compactionService.calculateCompactionBudget(64 * 1024, "系统提示词");
        AgentCompactionService.CompactionBudget budget128K =
                compactionService.calculateCompactionBudget(128 * 1024, "系统提示词");

        assertTrue(budget32K.softTriggerTokens() < 32 * 1024 - 4096);
        assertTrue(budget64K.softTriggerTokens() > budget32K.softTriggerTokens());
        assertTrue(budget128K.softTriggerTokens() > 24000,
                "128K 模型不得继续被固定 24000 token 阈值封顶");
        assertTrue(budget128K.hardTriggerTokens() > budget128K.softTriggerTokens());
        assertTrue(budget32K.keepTokens() >= 512);
        assertEquals(4096, budget128K.toolSchemaTokens());

        CompactionConfig runtimeConfig =
                compactionService.buildAutoCompactionConfig(null, 128 * 1024, "系统提示词");
        assertTrue(runtimeConfig.getTriggerTokens() > 24000);
        assertEquals(0, runtimeConfig.getTriggerMessages(),
                "单轮运行中禁用消息数触发，避免多工具轨迹中途软压缩");
        assertTrue(runtimeConfig.getPruneConfig().getProtectTokens() < 40000,
                "轻量 PruneConfig 不得沿用 40000 token 默认保护线");
        assertTrue(AgentCompactionService.ERP_COMPACTION_SUMMARY_PROMPT.contains("IMG_1"));
        assertFalse(AgentCompactionService.ERP_COMPACTION_SUMMARY_PROMPT.contains("本地文件路径"));
    }

    @Test
    void statsFallbackShouldNotChargeHistoricalThinkingToModelContext() {
        String sessionKey = "ag_stats_without_thinking";
        ErpAgentSessionDO session = ErpAgentSessionDO.builder()
                .id(8L).sessionKey(sessionKey).userId(8L).title("思考隔离")
                .stateJson("{}").summaryText("").compactedCount(0).build();
        turnDb.add(ErpAgentTurnLogDO.builder()
                .id(1L).sessionKey(sessionKey).userId(8L).turnIndex(1).role("assistant")
                .contentText("已创建采购订单")
                .thinkingText("仅供审计的历史推理。".repeat(20_000))
                .build());

        var stats = compactionService.computeSessionStats(8L, session, turnDb, activeModel, false);

        assertEquals(1, stats.getActiveMessages());
        assertTrue(stats.getUsedTokens() < 6000,
                "thinking_text 仅供展示审计，不得继续计入跨轮模型上下文 token");
    }

    @Test
    void fiveDeliveryNotesInOneTurnBelowHardLimitShouldNotTriggerFullSummaryCompaction() {
        AtomicInteger summaryCalls = new AtomicInteger();
        Model summaryModel = new Model() {
            @Override
            public Flux<ChatResponse> stream(
                    List<Msg> messages,
                    List<ToolSchema> tools,
                    GenerateOptions options) {
                summaryCalls.incrementAndGet();
                return Flux.empty();
            }

            @Override
            public String getModelName() {
                return "summary-model";
            }
        };
        String systemPrompt = new ErpAgentPromptBuilder(resourceCatalog).buildSystemPrompt(1L);
        CompactionConfig runtimeConfig = compactionService.buildAutoCompactionConfig(
                summaryModel, 32 * 1024, systemPrompt);

        List<io.agentscope.core.message.ContentBlock> userBlocks = new ArrayList<>();
        userBlocks.add(TextBlock.builder().text("请一次录入这五张送货单").build());
        List<Msg> context = new ArrayList<>();
        for (int index = 1; index <= 5; index++) {
            userBlocks.add(TextBlock.builder()
                    .text("[图片 IMG_" + index + ": delivery-" + index + ".jpg]")
                    .build());
            userBlocks.add(ImageBlock.builder()
                    .source(Base64Source.builder()
                            .mediaType("image/jpeg")
                            .data("AA==")
                            .build())
                    .build());
        }
        context.add(Msg.builder().role(MsgRole.USER).content(userBlocks).build());

        for (int index = 1; index <= 5; index++) {
            String callId = "call-po-" + index;
            context.add(Msg.builder()
                    .role(MsgRole.ASSISTANT)
                    .content(ToolUseBlock.builder()
                            .id(callId)
                            .name("erp_write")
                            .input(Map.of(
                                    "resource", "PURCHASE_ORDER",
                                    "idempotencyKey", "idem-po-" + index,
                                    "recordsJson", Map.of(
                                            "supplierId", 2,
                                            "listImagePaths", List.of("IMG_" + index))))
                            .build())
                    .build());
            context.add(Msg.builder()
                    .role(MsgRole.TOOL)
                    .content(ToolResultBlock.of(
                            callId,
                            "erp_write",
                            TextBlock.builder()
                                    .text("{\"orderId\":" + (100 + index)
                                            + ",\"status\":10,\"actualResource\":\"PURCHASE_ORDER\"}")
                                    .build()))
                    .build());
        }

        int contextTokens = TokenCounterUtil.calculateToken(context);
        assertTrue(contextTokens < runtimeConfig.getTriggerTokens(),
                "fixture must stay below the single-turn hard trigger");
        assertEquals(0, runtimeConfig.getTriggerMessages(),
                "message-count triggering must be disabled during ReAct so five tool calls cannot compact mid-turn");

        Optional<List<Msg>> compacted = new ConversationCompactor(summaryModel, null)
                .compactIfNeeded(
                        RuntimeContext.builder().userId("1").sessionId("ag_five_images").build(),
                        context,
                        runtimeConfig,
                        "ag_five_images",
                        "erp-assistant")
                .block();

        assertEquals(0, summaryCalls.get(),
                "a below-limit five-delivery-note turn must not invoke the full-summary model");
        assertTrue(compacted == null || compacted.isEmpty()
                        || compacted.get().stream()
                        .noneMatch(msg -> ConversationCompactor.SUMMARY_MSG_NAME.equals(msg.getName())),
                "lightweight pruning must not replace the turn with a summary message");
    }

    @Test
    void preCompactBeforeTurnShouldOnlyCompactAtUserBoundary() {
        String sessionKey = "ag_pre_compact_boundary";
        ErpAgentSessionDO session = ErpAgentSessionDO.builder()
                .id(9L).sessionKey(sessionKey).userId(9L).title("边界压缩")
                .stateJson("{}").summaryText("").compactedCount(0).build();
        sessionDb.put(sessionKey, session);

        String longText = "采购订单核对与项目材料口径说明。".repeat(80);
        List<Msg> context = new ArrayList<>();
        for (int i = 1; i <= 2; i++) {
            turnDb.add(ErpAgentTurnLogDO.builder()
                    .id(i * 2L - 1).sessionKey(sessionKey).userId(9L)
                    .turnIndex(i * 2 - 1).role("user").contentText("问题" + i + longText).build());
            turnDb.add(ErpAgentTurnLogDO.builder()
                    .id(i * 2L).sessionKey(sessionKey).userId(9L)
                    .turnIndex(i * 2).role("assistant").contentText("回答" + i + longText).build());
            context.add(Msg.builder().role(MsgRole.USER).textContent("问题" + i + longText).build());
            context.add(Msg.builder().role(MsgRole.ASSISTANT).textContent("回答" + i + longText).build());
        }
        stateStore.saveAgentState(9L, sessionKey, AgentState.builder()
                .userId("9").sessionId(sessionKey).context(context).build());

        activeModel.setContextWindow(4096);
        ErpAgentProperties props = new ErpAgentProperties();
        props.setCompactionToolSchemaBudget(128);
        props.setCompactionReserved(256);
        props.setCompactionTriggerRatio(0.50d);
        props.setCompactionKeepMessages(2);
        AgentCompactionService boundaryCompaction = new AgentCompactionService(
                props, sessionMapper, turnLogMapper, stateStore,
                new AgentModelFactory(new ModelCryptoService(new McpServerProperties()), props),
                new ErpAgentPromptBuilder(resourceCatalog), modelConfigService, new AgentRunRegistry()) {
            @Override
            protected Optional<List<Msg>> runNativeCompaction(
                    io.agentscope.core.model.Model model,
                    RuntimeContext runtimeContext,
                    List<Msg> messages,
                    int keepMessages,
                    String sk,
                    int contextWindow) {
                List<Msg> compacted = new ArrayList<>();
                compacted.add(Msg.builder()
                        .name(ConversationCompactor.SUMMARY_MSG_NAME)
                        .role(MsgRole.USER)
                        .textContent("摘要：已保留项目与采购单关键信息。")
                        .build());
                compacted.addAll(messages.subList(messages.size() - keepMessages, messages.size()));
                return Optional.of(compacted);
            }
        };

        AgentSessionCompactRespVO result = boundaryCompaction.preCompactBeforeTurn(
                9L,
                session,
                activeModel,
                null,
                RuntimeContext.builder().userId("9").sessionId(sessionKey).build(),
                new ErpAgentPromptBuilder(resourceCatalog).buildSystemPrompt(null));

        assertTrue(result.getCompacted(), () -> result.getReason()
                + " before=" + result.getBeforeTokens()
                + " after=" + result.getAfterTokens()
                + " budget=" + boundaryCompaction.calculateCompactionBudget(
                        4096, new ErpAgentPromptBuilder(resourceCatalog).buildSystemPrompt(null)));
        assertTrue(result.getBeforeTokens() > result.getAfterTokens());
        assertEquals(1, result.getSession().getCompactedCount());
        assertEquals(2L, result.getSession().getCompactedBeforeTurnId());
        List<Msg> compactedContext = stateStore.loadAgentState(9L, sessionKey)
                .orElseThrow().getContext();
        assertEquals(3, compactedContext.size());
        assertEquals(ConversationCompactor.SUMMARY_MSG_NAME, compactedContext.get(0).getName());
    }

}
