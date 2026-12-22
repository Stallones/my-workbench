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
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.state.AgentState;
import io.agentscope.harness.agent.memory.compaction.ConversationCompactor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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

}
