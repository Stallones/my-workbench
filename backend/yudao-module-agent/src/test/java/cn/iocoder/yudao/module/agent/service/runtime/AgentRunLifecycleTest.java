package cn.iocoder.yudao.module.agent.service.runtime;

import cn.iocoder.yudao.module.agent.dal.dataobject.session.ErpAgentSessionDO;
import cn.iocoder.yudao.module.agent.dal.dataobject.session.ErpAgentTurnLogDO;
import cn.iocoder.yudao.module.agent.dal.mysql.session.ErpAgentSessionMapper;
import cn.iocoder.yudao.module.agent.dal.mysql.session.ErpAgentTurnLogMapper;
import cn.iocoder.yudao.module.agent.framework.config.ErpAgentProperties;
import cn.iocoder.yudao.module.agent.service.model.AgentModelFactory;
import cn.iocoder.yudao.module.agent.service.state.DbAgentStateStore;
import cn.iocoder.yudao.module.mcp.dal.dataobject.model.ErpAiModelConfigDO;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import cn.iocoder.yudao.module.mcp.framework.security.McpGatewayIdentityExecutor;
import cn.iocoder.yudao.module.mcp.framework.support.AiUploadImageStager;
import cn.iocoder.yudao.module.mcp.framework.support.ModelCryptoService;
import cn.iocoder.yudao.module.mcp.service.model.ErpAiModelConfigService;
import cn.iocoder.yudao.module.mcp.tool.gateway.ErpGatewayTool;
import cn.iocoder.yudao.module.mcp.tool.gateway.ErpResourceCatalog;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.permission.RoleService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ThinkingBlock;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.ChatUsage;
import io.agentscope.core.model.Model;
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
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;

/**
 * {@link ErpAgentServiceImpl} 流式生命周期与异常收尾单元测试：
 * 覆盖模型流式报错/超时降级释放锁、以及 streaming 模式下 thinking/delta/usage 事件处理。
 */
@ExtendWith(MockitoExtension.class)
class AgentRunLifecycleTest {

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

    private Path tempWorkspace;
    private DbAgentStateStore stateStore;

    @BeforeEach
    void setUp(@TempDir Path tempDir) {
        this.tempWorkspace = tempDir;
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
        lenient().when(resourceCatalog.renderIndexMarkdown()).thenReturn("# ERP 索引");

        ErpAiModelConfigDO activeModel = ErpAiModelConfigDO.builder()
                .id(1L)
                .name("test-model")
                .provider("OPENAI_COMPAT")
                .baseUrl("http://127.0.0.1:18080/v1")
                .apiKeyEncrypted("")
                .modelId("test-gpt")
                .contextWindow(32768)
                .temperature(new BigDecimal("0.10"))
                .timeoutSeconds(15)
                .build();
        lenient().when(modelConfigService.getActiveDefaultModelConfig()).thenReturn(activeModel);

        stateStore = new DbAgentStateStore(sessionMapper, objectMapper);
    }

    @Test
    void modelErrorOrTimeout_persistsFailedTurnEmitsErrorAndReleasesRun() throws Exception {
        ErpAgentProperties props = new ErpAgentProperties();
        props.setWorkspaceDir(tempWorkspace.toString());
        props.setStreamEnabled(true);
        props.setRunTimeoutMs(60_000L);
        McpServerProperties mcpProps = new McpServerProperties();

        AtomicInteger callSeq = new AtomicInteger(0);
        AgentModelFactory fakeFactory = new AgentModelFactory(new ModelCryptoService(mcpProps), props) {
            @Override
            public Model buildModel(ErpAiModelConfigDO config, boolean stream, String primaryImageFilename) {
                return new Model() {
                    @Override
                    public Flux<ChatResponse> stream(
                            List<Msg> messages,
                            List<io.agentscope.core.model.ToolSchema> tools,
                            io.agentscope.core.model.GenerateOptions options) {
                        if (callSeq.incrementAndGet() == 1) {
                            return Flux.error(new TimeoutException("upstream llm timeout"));
                        }
                        return Flux.just(ChatResponse.builder()
                                .content(List.of(TextBlock.builder().text("恢复成功").build()))
                                .build());
                    }

                    @Override
                    public String getModelName() {
                        return "flaky-model";
                    }
                };
            }
        };

        Queue<RecordingSseEmitter> emitters = new ArrayDeque<>();
        RecordingSseEmitter firstEmitter = new RecordingSseEmitter();
        RecordingSseEmitter secondEmitter = new RecordingSseEmitter();
        emitters.add(firstEmitter);
        emitters.add(secondEmitter);

        AgentRunRegistry runRegistry = new AgentRunRegistry();
        ErpAgentPromptBuilder promptBuilder = new ErpAgentPromptBuilder(resourceCatalog);
        AgentCompactionService compactionService = new AgentCompactionService(
                props, sessionMapper, turnLogMapper, stateStore, fakeFactory,
                promptBuilder, modelConfigService, runRegistry);
        ErpAgentServiceImpl service = new ErpAgentServiceImpl(
                props, sessionMapper, turnLogMapper, stateStore, fakeFactory,
                promptBuilder, modelConfigService,
                erpGatewayTool,
                new McpGatewayIdentityExecutor(mcpProps, adminUserService, permissionService, roleService),
                new AiUploadImageStager(mcpProps, fileService),
                objectMapper,
                runRegistry,
                compactionService
        ) {
            @Override
            protected SseEmitter createSseEmitter() {
                return emitters.remove();
            }
        };

        String sessionKey = service.createSession(10L, null).getSessionKey();
        service.streamChat(10L, sessionKey, "触发超时", null, null);
        assertTrue(firstEmitter.awaitComplete(5, TimeUnit.SECONDS));

        String firstOut = firstEmitter.joinedOutput();
        assertTrue(firstOut.contains("event:error"), "Error SSE event must be emitted on failure");
        assertTrue(firstOut.contains("event:done"), "Done SSE event must be emitted on failure");
        assertTrue(firstOut.contains("upstream llm timeout"));
        assertFalse(service.listSessions(10L).get(0).getRunning());

        List<ErpAgentTurnLogDO> turns = turnLogMapper.selectListBySessionKey(sessionKey);
        assertEquals(2, turns.size());
        assertEquals("FAILED", turns.get(1).getStatus());
        assertTrue(turns.get(1).getContentText().contains("执行失败"));

        // 失败收尾释放 ActiveRun 后，下一轮可正常对话
        service.streamChat(10L, sessionKey, "重试", null, null);
        assertTrue(secondEmitter.awaitComplete(5, TimeUnit.SECONDS));
        assertTrue(secondEmitter.joinedOutput().contains("恢复成功"));
        assertEquals("SUCCESS", turnLogMapper.selectListBySessionKey(sessionKey).get(3).getStatus());
    }

    @Test
    void streamingMode_emitsThinkingDeltaAndRecordsInputTokens() throws Exception {
        ErpAgentProperties props = new ErpAgentProperties();
        props.setWorkspaceDir(tempWorkspace.toString());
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
                        return Flux.just(
                                ChatResponse.builder()
                                        .content(List.of(ThinkingBlock.builder().thinking("先核对项目").build()))
                                        .build(),
                                ChatResponse.builder()
                                        .content(List.of(TextBlock.builder().text("好的，").build()))
                                        .build(),
                                ChatResponse.builder()
                                        .content(List.of(TextBlock.builder().text("已完成。").build()))
                                        .usage(ChatUsage.builder().inputTokens(1234).outputTokens(56).build())
                                        .build()
                        );
                    }

                    @Override
                    public String getModelName() {
                        return "streaming-model";
                    }
                };
            }
        };

        RecordingSseEmitter emitter = new RecordingSseEmitter();
        AgentRunRegistry runRegistry = new AgentRunRegistry();
        ErpAgentPromptBuilder promptBuilder = new ErpAgentPromptBuilder(resourceCatalog);
        AgentCompactionService compactionService = new AgentCompactionService(
                props, sessionMapper, turnLogMapper, stateStore, fakeFactory,
                promptBuilder, modelConfigService, runRegistry);
        ErpAgentServiceImpl service = new ErpAgentServiceImpl(
                props, sessionMapper, turnLogMapper, stateStore, fakeFactory,
                promptBuilder, modelConfigService,
                erpGatewayTool,
                new McpGatewayIdentityExecutor(mcpProps, adminUserService, permissionService, roleService),
                new AiUploadImageStager(mcpProps, fileService),
                objectMapper,
                runRegistry,
                compactionService
        ) {
            @Override
            protected SseEmitter createSseEmitter() {
                return emitter;
            }
        };

        String sessionKey = service.createSession(11L, null).getSessionKey();
        service.streamChat(11L, sessionKey, "流式测试", null, null);
        assertTrue(emitter.awaitComplete(5, TimeUnit.SECONDS));

        String out = emitter.joinedOutput();
        assertTrue(out.contains("event:thinking"));
        assertTrue(out.contains("event:delta"));
        assertTrue(out.contains("event:context_stats"));
        assertTrue(out.contains("event:done"));

        List<ErpAgentTurnLogDO> turns = turnLogMapper.selectListBySessionKey(sessionKey);
        assertEquals(2, turns.size());
        assertEquals("SUCCESS", turns.get(1).getStatus());
        assertTrue(turns.get(1).getContentText().contains("好的，"));
        assertTrue(turns.get(1).getContentText().contains("已完成。"));
        assertTrue(turns.get(1).getThinkingText().contains("先核对项目"));
        assertEquals(1234, sessionDb.get(sessionKey).getLastPromptTokens());
        assertEquals(turns.get(1).getId(), sessionDb.get(sessionKey).getLastUsageTurnId());
    }

    private static class RecordingSseEmitter extends SseEmitter {
        private final List<String> events = new ArrayList<>();
        private final CountDownLatch completed = new CountDownLatch(1);

        RecordingSseEmitter() {
            super(30_000L);
        }

        @Override
        public void send(SseEventBuilder builder) throws IOException {
            StringBuilder sb = new StringBuilder();
            for (DataWithMediaType chunk : builder.build()) {
                sb.append(chunk.getData());
            }
            synchronized (events) {
                events.add(sb.toString());
            }
        }

        @Override
        public void complete() {
            completed.countDown();
        }

        boolean awaitComplete(long timeout, TimeUnit unit) throws InterruptedException {
            return completed.await(timeout, unit);
        }

        String joinedOutput() {
            synchronized (events) {
                return String.join("", events);
            }
        }
    }

}
