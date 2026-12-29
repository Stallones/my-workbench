package cn.iocoder.yudao.module.agent.service.runtime;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.exceptions.ExceptionUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.agent.controller.admin.vo.*;
import cn.iocoder.yudao.module.agent.dal.dataobject.session.ErpAgentSessionDO;
import cn.iocoder.yudao.module.agent.dal.dataobject.session.ErpAgentTurnLogDO;
import cn.iocoder.yudao.module.agent.dal.mysql.session.ErpAgentSessionMapper;
import cn.iocoder.yudao.module.agent.dal.mysql.session.ErpAgentTurnLogMapper;
import cn.iocoder.yudao.module.agent.framework.config.ErpAgentProperties;
import cn.iocoder.yudao.module.agent.service.model.AgentModelFactory;
import cn.iocoder.yudao.module.agent.service.runtime.AgentRunRegistry.ActiveRun;
import cn.iocoder.yudao.module.agent.service.state.DbAgentStateStore;
import cn.iocoder.yudao.module.agent.service.tool.ErpAgentToolBridge;
import cn.iocoder.yudao.module.mcp.dal.dataobject.model.ErpAiModelConfigDO;
import cn.iocoder.yudao.module.mcp.framework.security.McpGatewayIdentityExecutor;
import cn.iocoder.yudao.module.mcp.framework.support.AiUploadImageStager;
import cn.iocoder.yudao.module.mcp.framework.support.AiUploadImageStager.StagedUploadImage;
import cn.iocoder.yudao.module.mcp.service.model.ErpAiModelConfigService;
import cn.iocoder.yudao.module.mcp.tool.gateway.ErpGatewayTool;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.event.*;
import io.agentscope.core.message.*;
import io.agentscope.core.model.Model;
import io.agentscope.core.state.AgentState;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.harness.agent.HarnessAgent;
import io.agentscope.harness.agent.memory.compaction.CompactionConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.agent.enums.AgentErrorCodeConstants.*;

/**
 * ERP 对话 Agent 运行时服务实现
 *
 * <p>作为编排门面，基于最小化隔离的 {@link HarnessAgent} 驱动 SSE 流式对话，
 * 运行态与并发锁托管于 {@link AgentRunRegistry}，压缩与 Token 统计委托给 {@link AgentCompactionService}。
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class ErpAgentServiceImpl implements ErpAgentService {

    private static final List<String> CONVERGED_TOOLS = List.of("erp_schema", "erp_query", "erp_write");

    private final ErpAgentProperties agentProperties;
    private final ErpAgentSessionMapper sessionMapper;
    private final ErpAgentTurnLogMapper turnLogMapper;
    private final DbAgentStateStore dbAgentStateStore;
    private final AgentModelFactory agentModelFactory;
    private final ErpAgentPromptBuilder promptBuilder;
    private final ErpAiModelConfigService modelConfigService;
    private final ErpGatewayTool erpGatewayTool;
    private final McpGatewayIdentityExecutor gatewayIdentityExecutor;
    private final AiUploadImageStager uploadImageStager;
    private final ObjectMapper objectMapper;
    private final AgentRunRegistry runRegistry;
    private final AgentCompactionService compactionService;

    @Override
    public AgentStatusRespVO getStatus() {
        String activeModelName = null;
        String activeProvider = null;
        Integer contextWindow = agentProperties.getContextWindowSize();
        String reasoningEffort = "NONE";
        boolean modelReady = false;
        try {
            ErpAiModelConfigDO active = modelConfigService.getActiveDefaultModelConfig();
            activeModelName = StrUtil.blankToDefault(active.getName(), active.getModelId());
            activeProvider = active.getProvider();
            contextWindow = agentModelFactory.resolveContextWindow(active);
            reasoningEffort = StrUtil.blankToDefault(active.getReasoningEffort(), "NONE");
            modelReady = true;
        } catch (ServiceException ignored) {
            modelReady = false;
        }
        return AgentStatusRespVO.builder()
                .modelReady(modelReady)
                .activeModelName(activeModelName)
                .activeProvider(activeProvider)
                .registeredTools(CONVERGED_TOOLS)
                .contextWindow(contextWindow)
                .reasoningEffort(reasoningEffort)
                .build();
    }

    @Override
    public List<AgentSessionRespVO> listSessions(Long userId) {
        List<ErpAgentSessionDO> list = sessionMapper.selectListByUserId(userId, 50);
        return list.stream()
                .map(entity -> AgentCompactionService.toSessionVO(
                        entity, runRegistry.isSessionRunning(userId, entity.getSessionKey())))
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AgentSessionRespVO createSession(Long userId, AgentSessionCreateReqVO reqVO) {
        String sessionKey = "ag_" + IdUtil.fastSimpleUUID();
        String title = StrUtil.blankToDefault(reqVO != null ? reqVO.getTitle() : null, "新对话");
        Long projectId = reqVO != null ? reqVO.getProjectId() : null;
        ErpAgentSessionDO session = ErpAgentSessionDO.builder()
                .sessionKey(sessionKey)
                .userId(userId)
                .projectId(projectId)
                .title(StrUtil.maxLength(title.trim(), 120))
                .stateJson("{}")
                .summaryText("")
                .compactedCount(0)
                .compactedBeforeTurnId(0L)
                .lastPromptTokens(0)
                .lastUsageTurnId(0L)
                .messageCount(0)
                .version(0L)
                .lastActiveTime(LocalDateTime.now())
                .build();
        sessionMapper.insert(session);
        return AgentCompactionService.toSessionVO(session, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void renameSession(Long userId, AgentSessionRenameReqVO reqVO) {
        ErpAgentSessionDO session = requireOwnedSession(userId, reqVO.getSessionKey());
        session.setTitle(StrUtil.maxLength(reqVO.getTitle().trim(), 120));
        sessionMapper.updateById(session);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSession(Long userId, String sessionKey) {
        String cleanKey = sessionKey.trim();
        String runKey = runRegistry.buildRunKey(userId, cleanKey);
        ReentrantLock lifecycleLock = runRegistry.lifecycleLock(runKey);
        lifecycleLock.lock();
        try {
            ErpAgentSessionDO session = requireOwnedSession(userId, cleanKey);
            ActiveRun existing = runRegistry.get(runKey);
            if (existing != null) {
                if (existing.compacting) {
                    throw exception(AGENT_SESSION_BUSY);
                }
                runRegistry.requestRunStop(existing);
                if (!runRegistry.awaitRunFinished(existing)) {
                    throw exception(AGENT_SESSION_BUSY);
                }
            }
            turnLogMapper.deleteBySessionKey(session.getSessionKey());
            sessionMapper.deleteById(session.getId());
        } finally {
            runRegistry.unlockAfterTransaction(lifecycleLock);
        }
    }

    @Override
    public List<AgentTurnMessageRespVO> getSessionMessages(Long userId, String sessionKey) {
        requireOwnedSession(userId, sessionKey);
        List<ErpAgentTurnLogDO> rows = turnLogMapper.selectListBySessionKey(sessionKey);
        return rows.stream().map(row -> AgentTurnMessageRespVO.builder()
                .id(row.getId())
                .turnIndex(row.getTurnIndex())
                .role(row.getRole())
                .contentText(row.getContentText())
                .thinkingText(StrUtil.nullToEmpty(row.getThinkingText()))
                .mediaUrls(row.getMediaUrls())
                .toolTraces(row.getToolTraces())
                .status(row.getStatus())
                .modelName(row.getModelName())
                .provider(row.getProvider())
                .createTime(row.getCreateTime())
                .build()).toList();
    }

    @Override
    public AgentSessionStatsRespVO getSessionStats(Long userId, String sessionKey) {
        ErpAgentSessionDO session = requireOwnedSession(userId, sessionKey);
        List<ErpAgentTurnLogDO> turnLogs = turnLogMapper.selectListBySessionKey(session.getSessionKey());
        return compactionService.computeSessionStats(userId, session, turnLogs, null);
    }

    @Override
    public AgentSessionCompactRespVO compactSession(Long userId, AgentSessionCompactReqVO reqVO) {
        return compactionService.compactSession(userId, reqVO, this::runNativeCompaction);
    }

    @Override
    public SseEmitter streamChat(Long userId, String rawSessionKey, String message, List<MultipartFile> files,
                                 Long projectId, AgentPageContextVO pageContext) {
        List<MultipartFile> validFiles = filterNonEmptyFiles(files);
        if (StrUtil.isBlank(message) && validFiles.isEmpty()) {
            throw exception(AGENT_CHAT_EMPTY_INPUT);
        }

        ErpAiModelConfigDO modelConfig = resolveActiveModelConfigOrThrow();
        String requestedKey = StrUtil.isNotBlank(rawSessionKey) ? rawSessionKey.trim() : null;
        String requestedRunKey = requestedKey != null ? runRegistry.buildRunKey(userId, requestedKey) : null;
        ReentrantLock lifecycleLock = requestedRunKey != null ? runRegistry.lifecycleLock(requestedRunKey) : null;
        if (lifecycleLock != null) {
            lifecycleLock.lock();
        }

        ErpAgentSessionDO session;
        String sessionKey;
        String runKey;
        ActiveRun newRun;
        try {
            session = resolveOrCreateSession(userId, requestedKey, projectId);
            sessionKey = session.getSessionKey();
            runKey = runRegistry.buildRunKey(userId, sessionKey);
            newRun = new ActiveRun(userId, sessionKey);
            if (!runRegistry.tryRegister(runKey, newRun)) {
                throw exception(AGENT_SESSION_BUSY);
            }
        } finally {
            if (lifecycleLock != null) {
                lifecycleLock.unlock();
            }
        }

        try {
            Long effectiveProjectId = projectId != null ? projectId : session.getProjectId();
            updateSessionBeforeRun(session, message, effectiveProjectId, modelConfig.getId());

            Model compactionModel = agentModelFactory.buildModel(modelConfig, false, null, false);
            RuntimeContext runtimeContext = RuntimeContext.builder()
                    .userId(String.valueOf(userId))
                    .sessionId(sessionKey)
                    .build();
            String systemPrompt = promptBuilder.buildSystemPrompt(effectiveProjectId);

            List<StagedUploadImage> stagedImages = uploadImageStager.stage(validFiles, "ai-agent");
            List<String> mediaUrls = stagedImages.stream().map(StagedUploadImage::fileUrl).toList();
            List<ErpAgentTurnLogDO> previousTurnLogs = turnLogMapper.selectListBySessionKey(sessionKey);
            SessionImageHandles sessionImageHandles =
                    allocateSessionImageHandles(previousTurnLogs, stagedImages);

            int nextTurn = turnLogMapper.selectMaxTurnIndex(sessionKey) + 1;
            String displayUserText = StrUtil.isNotBlank(message) ? message.trim() : "已上传图片附件";
            turnLogMapper.insert(ErpAgentTurnLogDO.builder()
                    .sessionKey(sessionKey)
                    .userId(userId)
                    .turnIndex(nextTurn)
                    .role("user")
                    .contentText(displayUserText)
                    .thinkingText("")
                    .mediaUrls(mediaUrls)
                    .status("SUCCESS")
                    .build());

            String primaryImage = !stagedImages.isEmpty() ? stagedImages.get(0).fileName() : null;
            boolean streamMode = agentProperties.isStreamEnabled();
            Model model = agentModelFactory.buildModel(modelConfig, streamMode, primaryImage);

            String traceId = IdUtil.fastSimpleUUID();
            ErpAgentToolBridge toolBridge = new ErpAgentToolBridge(
                    erpGatewayTool, gatewayIdentityExecutor, objectMapper,
                    traceId, effectiveProjectId, userId, sessionKey,
                    sessionImageHandles.handleToFileUrl()
            );

            HarnessAgent agent = buildMinimalHarnessAgent(
                    model, compactionModel, toolBridge, effectiveProjectId,
                    agentModelFactory.resolveContextWindow(modelConfig));
            newRun.agent = agent;

            String userPromptText = buildUserTurnText(message, stagedImages, pageContext);
            Msg userMsg = buildUserMsg(userPromptText, stagedImages, sessionImageHandles.currentImageHandles());

            String modelDisplayName = StrUtil.blankToDefault(modelConfig.getName(), modelConfig.getModelId());
            String providerCode = modelConfig.getProvider();
            newRun.modelDisplayName = modelDisplayName;
            newRun.providerCode = providerCode;
            newRun.summaryBeforeRun = StrUtil.nullToEmpty(session.getSummaryText());

            SseEmitter emitter = createSseEmitter();
            attachEmitter(newRun, emitter, false);
            sendToSingleEmitter(newRun, emitter, "session", Map.of(
                    "sessionKey", sessionKey,
                    "title", session.getTitle(),
                    "modelName", modelDisplayName,
                    "provider", providerCode,
                    "mediaUrls", mediaUrls
            ));

            startAgentRunAsync(newRun, runKey, session, modelConfig, compactionModel,
                    systemPrompt, previousTurnLogs, userMsg, runtimeContext, toolBridge,
                    nextTurn + 1, modelDisplayName, providerCode, streamMode);
            return emitter;
        } catch (Throwable ex) {
            newRun.finalized.set(true);
            runRegistry.safeCloseAgent(newRun.agent);
            runRegistry.remove(runKey, newRun);
            newRun.finished.countDown();
            throw ex;
        }
    }

    @Override
    public SseEmitter attachChat(Long userId, String sessionKey) {
        String cleanKey = sessionKey.trim();
        requireOwnedSession(userId, cleanKey);
        SseEmitter emitter = createSseEmitter();
        ActiveRun run = runRegistry.get(runRegistry.buildRunKey(userId, cleanKey));
        if (run == null || run.compacting || !attachEmitter(run, emitter, true)) {
            AgentSessionStatsRespVO stats = getSessionStats(userId, cleanKey);
            sendDirectSseEvent(emitter, "idle", Map.of(
                    "sessionKey", cleanKey,
                    "stats", stats
            ));
            safeCompleteEmitter(emitter);
        }
        return emitter;
    }

    @Override
    public void stopChat(Long userId, String sessionKey) {
        requireOwnedSession(userId, sessionKey);
        runRegistry.stopChatIfActive(userId, sessionKey);
    }

    protected HarnessAgent buildMinimalHarnessAgent(Model model, ErpAgentToolBridge toolBridge, Long projectId) {
        return buildMinimalHarnessAgent(
                model, model, toolBridge, projectId, agentProperties.getContextWindowSize());
    }

    protected HarnessAgent buildMinimalHarnessAgent(
            Model model, ErpAgentToolBridge toolBridge, Long projectId, int configuredContextWindow) {
        return buildMinimalHarnessAgent(model, model, toolBridge, projectId, configuredContextWindow);
    }

    protected HarnessAgent buildMinimalHarnessAgent(
            Model model,
            Model compactionModel,
            ErpAgentToolBridge toolBridge,
            Long projectId,
            int configuredContextWindow) {
        Toolkit toolkit = new Toolkit();
        toolBridge.registerInto(toolkit);

        int contextWindow = Math.max(4096, configuredContextWindow);
        String systemPrompt = promptBuilder.buildSystemPrompt(projectId);
        CompactionConfig compactionConfig = compactionService.buildAutoCompactionConfig(
                compactionModel, contextWindow, systemPrompt);

        Path wsPath = Path.of(agentProperties.getWorkspaceDir()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(wsPath);
        } catch (IOException ignored) {
            // workspace 仅作 HarnessAgent 初始化占位
        }

        HarnessAgent agent = HarnessAgent.builder()
                .name("erp-assistant")
                .description("ERP 施工业务对话助手")
                .sysPrompt(systemPrompt)
                .model(model)
                .toolkit(toolkit)
                .maxIters(agentProperties.getMaxIters())
                .stateStore(dbAgentStateStore)
                .compaction(compactionConfig)
                .maxContextTokens(contextWindow)
                .workspace(wsPath)
                .disableFilesystemTools()
                .disableShellTool()
                .disableWebTools()
                .disableMemoryTools()
                .disableMemoryHooks()
                .disableWorkspaceContext()
                .disableAtPathExpansion()
                .disableSubagents()
                .disableDynamicSubagents()
                .disableDynamicSkills()
                .disableDefaultWorkspaceSkills()
                .skillsEnabled(false)
                .disableToolsConfig()
                .disableTranscript()
                .disableToolResultEviction()
                .build();
        agent.getToolkit().removeTool("wait_async_results");
        return agent;
    }

    protected Optional<List<Msg>> runNativeCompaction(
            Model model,
            RuntimeContext runtimeContext,
            List<Msg> context,
            int keepMessages,
            String sessionKey,
            int contextWindow) {
        return compactionService.runNativeCompaction(
                model, runtimeContext, context, keepMessages, sessionKey, contextWindow);
    }

    protected SseEmitter createSseEmitter() {
        return new SseEmitter(agentProperties.getSseTimeoutMs());
    }

    private void startAgentRunAsync(
            ActiveRun run,
            String runKey,
            ErpAgentSessionDO session,
            ErpAiModelConfigDO modelConfig,
            Model compactionModel,
            String systemPrompt,
            List<ErpAgentTurnLogDO> previousTurnLogs,
            Msg userMsg,
            RuntimeContext runtimeContext,
            ErpAgentToolBridge toolBridge,
            int assistantTurnIndex,
            String modelDisplayName,
            String providerCode,
            boolean streamMode) {

        AtomicInteger traceCursor = new AtomicInteger(0);
        AtomicBoolean finishing = new AtomicBoolean(false);
        Duration runTimeout = Duration.ofMillis(Math.max(30_000L, agentProperties.getRunTimeoutMs()));
        Mono<Void> preCompactStep = Mono.fromRunnable(() -> {
            if (run.interrupted.get()) {
                return;
            }
            AgentSessionCompactRespVO compactResp;
            try {
                compactResp = compactionService.preCompactBeforeTurn(
                        run.userId, session, modelConfig, compactionModel,
                        runtimeContext, systemPrompt, previousTurnLogs);
            } catch (Throwable ex) {
                log.warn("[streamChat] 会话 {} 轮次入口预压缩失败，降级继续执行: {}",
                        run.sessionKey, ExceptionUtil.getRootCauseMessage(ex));
                return;
            }
            if (compactResp != null && Boolean.TRUE.equals(compactResp.getCompacted())) {
                ErpAgentSessionDO refreshed = sessionMapper.selectBySessionKey(run.sessionKey);
                synchronized (run.stateLock) {
                    if (refreshed != null) {
                        run.summaryBeforeRun = StrUtil.nullToEmpty(refreshed.getSummaryText());
                    }
                    if (!run.finalized.get() && compactResp.getSession() != null && compactResp.getStats() != null) {
                        broadcastSseEvent(run, "compacted", Map.of(
                                "auto", true,
                                "session", compactResp.getSession(),
                                "stats", compactResp.getStats()
                        ));
                    }
                }
            }
        });

        Runnable cleanup = () -> {
            runRegistry.safeCloseAgent(run.agent);
            runRegistry.remove(runKey, run);
            run.finished.countDown();
        };
        Runnable abort = () -> {
            runRegistry.interruptActiveRun(run);
            finishTurn(run, finishing, cleanup, toolBridge.getTraces(),
                    assistantTurnIndex, modelDisplayName, providerCode, "INTERRUPTED", null);
        };
        run.abort = abort;
        boolean interruptedBeforeStart;
        synchronized (run.startLock) {
            interruptedBeforeStart = run.interrupted.get();
            if (!interruptedBeforeStart) {
                if (!streamMode) {
                    run.subscription = preCompactStep
                            .then(Mono.defer(() -> run.agent.call(userMsg, runtimeContext)))
                            .timeout(runTimeout)
                            .subscribeOn(Schedulers.boundedElastic())
                            .subscribe(
                                    reply -> {
                                        String text = reply != null ? StrUtil.nullToEmpty(reply.getTextContent()) : "";
                                        List<AgentToolTraceVO> traces = toolBridge.getTraces();
                                        synchronized (run.stateLock) {
                                            run.liveTraces.clear();
                                            run.liveTraces.addAll(traces);
                                            for (AgentToolTraceVO t : traces) {
                                                broadcastSseEvent(run, "tool_end", t);
                                            }
                                            if (StrUtil.isNotBlank(text)) {
                                                run.replyBuffer.append(text);
                                                broadcastSseEvent(run, "delta", Map.of("delta", text));
                                            }
                                        }
                                        String status = run.interrupted.get() ? "INTERRUPTED" : "SUCCESS";
                                        finishTurn(run, finishing, cleanup, traces,
                                                assistantTurnIndex, modelDisplayName, providerCode, status, null);
                                    },
                                    err -> finishOnError(run, finishing, cleanup,
                                            toolBridge.getTraces(), assistantTurnIndex, modelDisplayName, providerCode, err)
                            );
                } else {
                    run.subscription = preCompactStep
                            .thenMany(Flux.defer(() -> run.agent.streamEvents(userMsg, runtimeContext)))
                            .timeout(runTimeout)
                            .subscribeOn(Schedulers.boundedElastic())
                            .subscribe(
                                    event -> handleAgentEvent(run, event, toolBridge, traceCursor),
                                    err -> finishOnError(run, finishing, cleanup,
                                            toolBridge.getTraces(), assistantTurnIndex, modelDisplayName, providerCode, err),
                                    () -> {
                                        String status = run.interrupted.get() ? "INTERRUPTED" : "SUCCESS";
                                        finishTurn(run, finishing, cleanup, toolBridge.getTraces(),
                                                assistantTurnIndex, modelDisplayName, providerCode, status, null);
                                    }
                            );
                }
            }
        }
        if (interruptedBeforeStart) {
            abort.run();
        }
    }

    private void handleAgentEvent(
            ActiveRun run,
            AgentEvent event,
            ErpAgentToolBridge toolBridge,
            AtomicInteger traceCursor) {
        if (event == null) {
            return;
        }
        if (event instanceof ThinkingBlockDeltaEvent thinking && StrUtil.isNotEmpty(thinking.getDelta())) {
            synchronized (run.stateLock) {
                run.thinkingBuffer.append(thinking.getDelta());
                broadcastSseEvent(run, "thinking", Map.of("delta", thinking.getDelta()));
            }
            return;
        }
        if (event instanceof TextBlockDeltaEvent delta && StrUtil.isNotEmpty(delta.getDelta())) {
            synchronized (run.stateLock) {
                run.replyBuffer.append(delta.getDelta());
                broadcastSseEvent(run, "delta", Map.of("delta", delta.getDelta()));
            }
            return;
        }
        if (event instanceof ToolCallEndEvent toolCallEnd) {
            String callId = StrUtil.nullToEmpty(toolCallEnd.getToolCallId());
            String toolName = StrUtil.nullToEmpty(toolCallEnd.getToolCallName());
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("toolCallId", callId);
            payload.put("toolName", toolName);
            synchronized (run.stateLock) {
                run.liveTraces.add(AgentToolTraceVO.builder()
                        .toolCallId(callId)
                        .toolName(toolName)
                        .status("RUNNING")
                        .summary("正在执行...")
                        .build());
                broadcastSseEvent(run, "tool_start", payload);
            }
            return;
        }
        if (event instanceof ToolResultEndEvent toolResultEnd) {
            List<AgentToolTraceVO> traces = toolBridge.getTraces();
            int idx = traceCursor.getAndIncrement();
            AgentToolTraceVO matched = idx < traces.size() ? traces.get(idx) : AgentToolTraceVO.builder()
                    .toolCallId(toolResultEnd.getToolCallId())
                    .toolName(toolResultEnd.getToolCallName())
                    .status(toolResultEnd.getState() != null ? toolResultEnd.getState().name() : "OK")
                    .summary("")
                    .build();
            if (StrUtil.isNotBlank(toolResultEnd.getToolCallId())) {
                matched.setToolCallId(toolResultEnd.getToolCallId());
            }
            synchronized (run.stateLock) {
                replaceLiveTrace(run.liveTraces, matched);
                broadcastSseEvent(run, "tool_end", matched);
            }
            return;
        }
        if (event instanceof ModelCallEndEvent modelEnd && modelEnd.getUsage() != null) {
            int inputTokens = modelEnd.getUsage().getInputTokens();
            if (inputTokens > 0) {
                run.lastInputTokens.set(inputTokens);
            }
            return;
        }
        if (event instanceof AgentResultEvent resultEvent && resultEvent.getResult() != null) {
            synchronized (run.stateLock) {
                if (run.replyBuffer.isEmpty()) {
                    String fallbackText = StrUtil.nullToEmpty(resultEvent.getResult().getTextContent());
                    if (StrUtil.isNotEmpty(fallbackText)) {
                        run.replyBuffer.append(fallbackText);
                        broadcastSseEvent(run, "delta", Map.of("delta", fallbackText));
                    }
                }
            }
        }
    }

    private void replaceLiveTrace(List<AgentToolTraceVO> liveTraces, AgentToolTraceVO completed) {
        for (int i = 0; i < liveTraces.size(); i++) {
            AgentToolTraceVO cur = liveTraces.get(i);
            if ("RUNNING".equals(cur.getStatus())
                    && ((StrUtil.isNotBlank(completed.getToolCallId()) && Objects.equals(cur.getToolCallId(), completed.getToolCallId()))
                    || Objects.equals(cur.getToolName(), completed.getToolName()))) {
                liveTraces.set(i, completed);
                return;
            }
        }
        liveTraces.add(completed);
    }

    private void finishOnError(
            ActiveRun run,
            AtomicBoolean finishing,
            Runnable cleanup,
            List<AgentToolTraceVO> traces,
            int assistantTurnIndex,
            String modelDisplayName,
            String providerCode,
            Throwable err) {
        if (run.interrupted.get()) {
            finishTurn(run, finishing, cleanup, traces,
                    assistantTurnIndex, modelDisplayName, providerCode, "INTERRUPTED", null);
            return;
        }
        String errMsg = StrUtil.blankToDefault(ExceptionUtil.getRootCauseMessage(err), "Agent 执行异常");
        log.error("[streamChat] 会话 {} 执行失败: {}", run.sessionKey, errMsg, err);
        finishTurn(run, finishing, cleanup, traces,
                assistantTurnIndex, modelDisplayName, providerCode, "FAILED", errMsg);
    }

    private void finishTurn(
            ActiveRun run,
            AtomicBoolean finishing,
            Runnable cleanup,
            List<AgentToolTraceVO> traces,
            int assistantTurnIndex,
            String modelDisplayName,
            String providerCode,
            String status,
            String errorMessage) {
        if (!finishing.compareAndSet(false, true)) {
            return;
        }
        try {
            String replyText;
            String thinkingText;
            synchronized (run.stateLock) {
                replyText = run.replyBuffer.toString();
                thinkingText = run.thinkingBuffer.toString();
            }
            if ("FAILED".equals(status) && StrUtil.isBlank(replyText) && StrUtil.isNotBlank(errorMessage)) {
                replyText = "执行失败：" + errorMessage;
            }

            Long savedTurnId = saveAssistantTurn(
                    run, replyText, thinkingText, traces, assistantTurnIndex, modelDisplayName, providerCode, status);
            dbAgentStateStore.stripHistoricalThinkingForNextTurn(run.userId, run.sessionKey);

            ErpAgentSessionDO latest = sessionMapper.selectBySessionKey(run.sessionKey);
            boolean autoCompacted = false;
            AgentSessionStatsRespVO endStats = null;
            if (latest != null) {
                boolean dirty = false;
                int inputTokens = run.lastInputTokens.get();
                if (inputTokens > 0 && savedTurnId != null) {
                    latest.setLastPromptTokens(inputTokens);
                    latest.setLastUsageTurnId(savedTurnId);
                    dirty = true;
                }
                List<ErpAgentTurnLogDO> allTurnLogs = turnLogMapper.selectListBySessionKey(run.sessionKey);
                if (StrUtil.isNotBlank(latest.getSummaryText())
                        && !Objects.equals(latest.getSummaryText(), run.summaryBeforeRun)) {
                    Optional<AgentState> stateOpt = dbAgentStateStore.loadAgentState(run.userId, run.sessionKey);
                    if (stateOpt.isPresent()) {
                        latest.setCompactedBeforeTurnId(
                                compactionService.resolveCompactedBeforeTurnId(allTurnLogs, stateOpt.get().getContext()));
                        dirty = true;
                    }
                    autoCompacted = true;
                }
                if (dirty) {
                    sessionMapper.updateById(latest);
                }
                endStats = compactionService.computeSessionStats(run.userId, latest, allTurnLogs, null, false);
            }

            synchronized (run.stateLock) {
                run.finalized.set(true);
                if (autoCompacted && latest != null && endStats != null) {
                    broadcastSseEvent(run, "compacted", Map.of(
                            "auto", true,
                            "session", AgentCompactionService.toSessionVO(latest, false),
                            "stats", endStats
                    ));
                }
                if ("FAILED".equals(status) && StrUtil.isNotBlank(errorMessage)) {
                    broadcastSseEvent(run, "error", Map.of("message", errorMessage));
                }
                if (endStats != null) {
                    broadcastSseEvent(run, "context_stats", endStats);
                }
                Map<String, Object> donePayload = new LinkedHashMap<>();
                donePayload.put("sessionKey", run.sessionKey);
                donePayload.put("reply", StrUtil.nullToEmpty(replyText));
                donePayload.put("thinkingText", StrUtil.nullToEmpty(thinkingText));
                donePayload.put("status", status);
                donePayload.put("modelName", modelDisplayName);
                donePayload.put("provider", providerCode);
                donePayload.put("toolTraces", traces);
                if (endStats != null) {
                    donePayload.put("contextStats", endStats);
                }
                broadcastSseEvent(run, "done", donePayload);
                for (SseEmitter em : run.emitters) {
                    safeCompleteEmitter(em);
                }
                run.emitters.clear();
            }
        } catch (Exception ex) {
            log.warn("[finishTurn] 完成 SSE 输出时发生异常，强制收尾", ex);
            synchronized (run.stateLock) {
                run.finalized.set(true);
                broadcastSseEvent(run, "error", Map.of(
                        "message", "会话收尾异常，请刷新后重试"
                ));
                Map<String, Object> donePayload = new LinkedHashMap<>();
                donePayload.put("sessionKey", run.sessionKey);
                donePayload.put("reply", "");
                donePayload.put("status", "FAILED");
                broadcastSseEvent(run, "done", donePayload);
                for (SseEmitter em : run.emitters) {
                    safeCompleteEmitter(em);
                }
                run.emitters.clear();
            }
        } finally {
            cleanup.run();
        }
    }

    private Long saveAssistantTurn(
            ActiveRun run,
            String replyText,
            String thinkingText,
            List<AgentToolTraceVO> traces,
            int assistantTurnIndex,
            String modelDisplayName,
            String providerCode,
            String status) {
        ErpAgentTurnLogDO record = ErpAgentTurnLogDO.builder()
                .sessionKey(run.sessionKey)
                .userId(run.userId)
                .turnIndex(assistantTurnIndex)
                .role("assistant")
                .contentText(StrUtil.nullToEmpty(replyText))
                .thinkingText(StrUtil.nullToEmpty(thinkingText))
                .toolTraces(traces)
                .status(status)
                .modelName(modelDisplayName)
                .provider(providerCode)
                .build();
        turnLogMapper.insert(record);
        return record.getId();
    }

    private boolean attachEmitter(ActiveRun run, SseEmitter emitter, boolean sendSnapshot) {
        emitter.onCompletion(() -> run.emitters.remove(emitter));
        emitter.onTimeout(() -> {
            run.emitters.remove(emitter);
            safeCompleteEmitter(emitter);
        });
        emitter.onError(err -> run.emitters.remove(emitter));

        synchronized (run.stateLock) {
            if (run.finalized.get()) {
                return false;
            }
            if (sendSnapshot) {
                Map<String, Object> snapshot = new LinkedHashMap<>();
                snapshot.put("sessionKey", run.sessionKey);
                snapshot.put("thinkingText", run.thinkingBuffer.toString());
                snapshot.put("reply", run.replyBuffer.toString());
                snapshot.put("toolTraces", new ArrayList<>(run.liveTraces));
                snapshot.put("modelName", StrUtil.nullToEmpty(run.modelDisplayName));
                snapshot.put("provider", StrUtil.nullToEmpty(run.providerCode));
                try {
                    emitter.send(SseEmitter.event()
                            .name("snapshot")
                            .data(snapshot, MediaType.APPLICATION_JSON));
                } catch (Throwable ex) {
                    return false;
                }
            }
            run.emitters.add(emitter);
            return true;
        }
    }

    private void broadcastSseEvent(ActiveRun run, String eventName, Object data) {
        for (SseEmitter emitter : run.emitters) {
            sendToSingleEmitter(run, emitter, eventName, data);
        }
    }

    private void sendToSingleEmitter(ActiveRun run, SseEmitter emitter, String eventName, Object data) {
        try {
            emitter.send(SseEmitter.event()
                    .name(eventName)
                    .data(data, MediaType.APPLICATION_JSON));
        } catch (Throwable ex) {
            // 客户端断开连接/刷新页面时仅摘除连接，绝不中断后台 Agent 执行
            run.emitters.remove(emitter);
        }
    }

    private void sendDirectSseEvent(SseEmitter emitter, String eventName, Object data) {
        try {
            emitter.send(SseEmitter.event()
                    .name(eventName)
                    .data(data, MediaType.APPLICATION_JSON));
        } catch (Throwable ignored) {
        }
    }

    private void safeCompleteEmitter(SseEmitter emitter) {
        if (emitter == null) {
            return;
        }
        try {
            emitter.complete();
        } catch (Throwable ignored) {
        }
    }

    private ErpAiModelConfigDO resolveActiveModelConfigOrThrow() {
        try {
            return modelConfigService.getActiveDefaultModelConfig();
        } catch (ServiceException ex) {
            throw exception(AGENT_MODEL_NOT_READY);
        }
    }

    private ErpAgentSessionDO resolveOrCreateSession(Long userId, String rawSessionKey, Long projectId) {
        if (StrUtil.isNotBlank(rawSessionKey)) {
            return requireOwnedSession(userId, rawSessionKey.trim());
        }
        String sessionKey = "ag_" + IdUtil.fastSimpleUUID();
        ErpAgentSessionDO session = ErpAgentSessionDO.builder()
                .sessionKey(sessionKey)
                .userId(userId)
                .projectId(projectId)
                .title("新对话")
                .stateJson("{}")
                .summaryText("")
                .compactedCount(0)
                .compactedBeforeTurnId(0L)
                .lastPromptTokens(0)
                .lastUsageTurnId(0L)
                .messageCount(0)
                .version(0L)
                .lastActiveTime(LocalDateTime.now())
                .build();
        sessionMapper.insert(session);
        return session;
    }

    private ErpAgentSessionDO requireOwnedSession(Long userId, String sessionKey) {
        ErpAgentSessionDO session = sessionMapper.selectBySessionKey(sessionKey);
        if (session == null) {
            throw exception(AGENT_SESSION_NOT_EXISTS);
        }
        if (!Objects.equals(session.getUserId(), userId)) {
            throw exception(AGENT_SESSION_FORBIDDEN);
        }
        return session;
    }

    private void updateSessionBeforeRun(ErpAgentSessionDO session, String rawMessage, Long projectId, Long modelConfigId) {
        if ("新对话".equals(session.getTitle()) && StrUtil.isNotBlank(rawMessage)) {
            session.setTitle(StrUtil.maxLength(rawMessage.trim().replace('\n', ' '), 30));
        }
        if (projectId != null) {
            session.setProjectId(projectId);
        }
        session.setModelConfigId(modelConfigId);
        session.setLastActiveTime(LocalDateTime.now());
        sessionMapper.updateById(session);
    }

    static Msg buildUserMsg(
            String text,
            List<StagedUploadImage> stagedImages,
            List<String> imageHandles) {
        List<ContentBlock> blocks = new ArrayList<>();
        blocks.add(TextBlock.builder().text(text).build());
        List<StagedUploadImage> images = stagedImages != null ? stagedImages : Collections.emptyList();
        List<String> handles = imageHandles != null ? imageHandles : Collections.emptyList();
        for (int i = 0; i < images.size(); i++) {
            StagedUploadImage img = images.get(i);
            String handle = i < handles.size() ? handles.get(i) : "IMG_" + (i + 1);
            blocks.add(TextBlock.builder()
                    .text("[图片 " + handle + ": " + sanitizeImageLabel(img.fileName()) + "]")
                    .build());
            blocks.add(ImageBlock.builder()
                    .source(Base64Source.builder()
                            .mediaType(img.mimeType())
                            .data(img.base64())
                            .build())
                    .build());
        }
        return Msg.builder()
                .role(MsgRole.USER)
                .content(blocks)
                .build();
    }

    static String buildUserTurnText(String rawMessage, List<StagedUploadImage> stagedImages, AgentPageContextVO pageContext) {
        StringBuilder body = new StringBuilder();
        if (StrUtil.isNotBlank(rawMessage)) {
            body.append(rawMessage.trim());
        } else if (CollUtil.isNotEmpty(stagedImages)) {
            body.append("请按该图片对应默认流程处理。");
        }
        String prefix = pageContext != null ? pageContext.formatReadOnlyPrefixBlock() : "";
        if (StrUtil.isBlank(prefix)) {
            return body.toString();
        }
        if (body.isEmpty()) {
            return prefix;
        }
        return prefix + "\n\n" + body;
    }

    static SessionImageHandles allocateSessionImageHandles(
            List<ErpAgentTurnLogDO> previousTurnLogs,
            List<StagedUploadImage> currentImages) {
        Map<String, String> fileUrlToHandle = new LinkedHashMap<>();
        if (CollUtil.isNotEmpty(previousTurnLogs)) {
            for (ErpAgentTurnLogDO turnLog : previousTurnLogs) {
                if (turnLog == null || !"user".equals(turnLog.getRole())
                        || CollUtil.isEmpty(turnLog.getMediaUrls())) {
                    continue;
                }
                for (String fileUrl : turnLog.getMediaUrls()) {
                    if (StrUtil.isNotBlank(fileUrl) && !fileUrlToHandle.containsKey(fileUrl.trim())) {
                        fileUrlToHandle.put(fileUrl.trim(), "IMG_" + (fileUrlToHandle.size() + 1));
                    }
                }
            }
        }
        int nextHandleSeq = fileUrlToHandle.size() + 1;
        List<String> currentHandles = new ArrayList<>();
        if (CollUtil.isNotEmpty(currentImages)) {
            for (StagedUploadImage image : currentImages) {
                String fileUrl = image != null && StrUtil.isNotBlank(image.fileUrl())
                        ? image.fileUrl().trim() : "";
                if (StrUtil.isBlank(fileUrl)) {
                    currentHandles.add("IMG_" + (nextHandleSeq++));
                    continue;
                }
                String handle = fileUrlToHandle.get(fileUrl);
                if (handle == null) {
                    handle = "IMG_" + (nextHandleSeq++);
                    fileUrlToHandle.put(fileUrl, handle);
                }
                currentHandles.add(handle);
            }
        }
        Map<String, String> handleToFileUrl = new LinkedHashMap<>();
        fileUrlToHandle.forEach((fileUrl, handle) -> handleToFileUrl.put(handle, fileUrl));
        return new SessionImageHandles(List.copyOf(currentHandles), Collections.unmodifiableMap(handleToFileUrl));
    }

    private static String sanitizeImageLabel(String fileName) {
        return StrUtil.blankToDefault(
                StrUtil.blankToDefault(fileName, "image").replace('\r', ' ').replace('\n', ' ').trim(),
                "image");
    }

    record SessionImageHandles(List<String> currentImageHandles, Map<String, String> handleToFileUrl) {
    }

    private List<MultipartFile> filterNonEmptyFiles(List<MultipartFile> files) {
        if (CollUtil.isEmpty(files)) {
            return Collections.emptyList();
        }
        return files.stream().filter(f -> f != null && !f.isEmpty()).toList();
    }

}
