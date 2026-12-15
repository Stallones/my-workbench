package cn.iocoder.yudao.module.agent.service.runtime;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.exceptions.ExceptionUtil;
import cn.hutool.core.io.FileUtil;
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
import cn.iocoder.yudao.module.agent.service.state.DbAgentStateStore;
import cn.iocoder.yudao.module.agent.service.tool.ErpAgentToolBridge;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.mcp.dal.dataobject.model.ErpAiModelConfigDO;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import cn.iocoder.yudao.module.mcp.service.model.ErpAiModelConfigService;
import cn.iocoder.yudao.module.mcp.tool.gateway.ErpGatewayTool;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.permission.RoleService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.event.*;
import io.agentscope.core.message.*;
import io.agentscope.core.model.Model;
import io.agentscope.core.state.AgentState;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.harness.agent.HarnessAgent;
import io.agentscope.harness.agent.memory.compaction.CompactionConfig;
import io.agentscope.harness.agent.memory.compaction.ConversationCompactor;
import io.agentscope.harness.agent.memory.compaction.TokenCounterUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.Disposable;
import reactor.core.scheduler.Schedulers;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.agent.enums.AgentErrorCodeConstants.*;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.AI_VISION_EXTRACT_FAILED;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.AI_VISION_IMAGE_INVALID;

/**
 * ERP 对话 Agent 运行时服务实现
 *
 * <p>基于最小化隔离的 {@link HarnessAgent} 驱动 SSE 流式对话，
 * 结合 {@link DbAgentStateStore} 维护可压缩上下文，并同步落库 {@link ErpAgentTurnLogDO} 保留完整历史气泡。
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class ErpAgentServiceImpl implements ErpAgentService {

    private static final long MAX_IMAGE_BYTES = 10L * 1024 * 1024;
    private static final int AUTO_COMPACT_THRESHOLD_PCT = 72;
    private static final List<String> CONVERGED_TOOLS = List.of("erp_schema", "erp_query", "erp_write");
    private static final String ERP_COMPACTION_SUMMARY_PROMPT = """
            请将以下工程施工 ERP 对话历史压缩为一段高保真中文工作摘要（控制在 800 字以内），用于后续多轮继续执行。
            注意：所有资源可读写字段白名单与业务列表均可随时通过 `erp_schema` / `erp_query` 重新查询，无需罗列整张大表或完整 JSON；重点保留：
            1. 当前默认或已确认的目标项目（projectId 与项目名称）及关键口径约束；
            2. 已经查询、创建或更新的单据类型、单据编号（bizNo）、业务 ID 与状态（如草稿/待审核入库 status=10）；
            3. 尚未确认的问题（如 NEED_CONFIRM 金额差异提示）或待执行的下一步操作；
            4. 用户已上传凭证/现场图片的关键识别结论与本地文件路径。

            <messages>
            {messages}
            </messages>
            """;
    private static final Map<String, String> EXT_TO_MIME = Map.of(
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "png", "image/png",
            "webp", "image/webp"
    );
    private static final Map<String, String> MIME_TO_EXT = Map.of(
            "image/jpeg", "jpg",
            "image/jpg", "jpg",
            "image/png", "png",
            "image/webp", "webp"
    );

    private final ErpAgentProperties agentProperties;
    private final ErpAgentSessionMapper sessionMapper;
    private final ErpAgentTurnLogMapper turnLogMapper;
    private final DbAgentStateStore dbAgentStateStore;
    private final AgentModelFactory agentModelFactory;
    private final ErpAgentPromptBuilder promptBuilder;
    private final ErpAiModelConfigService modelConfigService;
    private final ErpGatewayTool erpGatewayTool;
    private final McpServerProperties mcpServerProperties;
    private final AdminUserService adminUserService;
    private final PermissionService permissionService;
    private final RoleService roleService;
    private final FileService fileService;
    private final ObjectMapper objectMapper;

    private final ConcurrentHashMap<String, ActiveRun> activeRuns = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, ReentrantLock> sessionLifecycleLocks = new ConcurrentHashMap<>();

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
                .map(entity -> toSessionVO(entity, isSessionRunning(userId, entity.getSessionKey())))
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
        return toSessionVO(session, false);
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
        String runKey = buildRunKey(userId, cleanKey);
        ReentrantLock lifecycleLock = sessionLifecycleLock(runKey);
        lifecycleLock.lock();
        try {
            ErpAgentSessionDO session = requireOwnedSession(userId, cleanKey);
            ActiveRun existing = activeRuns.get(runKey);
            if (existing != null) {
                if (existing.compacting) {
                    throw exception(AGENT_SESSION_BUSY);
                }
                requestRunStop(existing);
                if (!awaitRunFinished(existing)) {
                    throw exception(AGENT_SESSION_BUSY);
                }
            }
            turnLogMapper.deleteBySessionKey(session.getSessionKey());
            sessionMapper.deleteById(session.getId());
        } finally {
            unlockAfterTransaction(lifecycleLock);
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
        return computeSessionStats(userId, session, turnLogs, null);
    }

    @Override
    public AgentSessionCompactRespVO compactSession(Long userId, AgentSessionCompactReqVO reqVO) {
        String sessionKey = reqVO.getSessionKey().trim();
        String runKey = buildRunKey(userId, sessionKey);
        ReentrantLock lifecycleLock = sessionLifecycleLock(runKey);
        ActiveRun compactRun = null;
        lifecycleLock.lock();
        try {
            requireOwnedSession(userId, sessionKey);
            compactRun = ActiveRun.forCompaction(userId, sessionKey);
            if (activeRuns.putIfAbsent(runKey, compactRun) != null) {
                throw exception(AGENT_SESSION_BUSY);
            }
        } finally {
            lifecycleLock.unlock();
        }

        try {
            ErpAgentSessionDO session = requireOwnedSession(userId, sessionKey);
            ErpAiModelConfigDO modelConfig = resolveActiveModelConfigOrThrow();
            List<ErpAgentTurnLogDO> turnLogs = turnLogMapper.selectListBySessionKey(sessionKey);
            AgentSessionStatsRespVO beforeStats = computeSessionStats(userId, session, turnLogs, modelConfig);

            Optional<AgentState> stateOpt = dbAgentStateStore.loadAgentState(userId, sessionKey);
            if (stateOpt.isEmpty() || CollUtil.isEmpty(stateOpt.get().getContext())) {
                return AgentSessionCompactRespVO.builder()
                        .compacted(false)
                        .reason("当前会话尚无可压缩的上下文消息。")
                        .compactedMessages(0)
                        .beforeTokens(beforeStats.getUsedTokens())
                        .afterTokens(beforeStats.getUsedTokens())
                        .session(toSessionVO(session, false))
                        .stats(beforeStats)
                        .build();
            }

            AgentState state = stateOpt.get();
            List<Msg> originalContext = state.getContext();
            int nonSummaryBefore = countNonSummaryMessages(originalContext);
            int keepTurns = reqVO.getKeepRecentTurns() != null
                    ? Math.max(1, Math.min(10, reqVO.getKeepRecentTurns()))
                    : 2;
            if (countUserMessages(originalContext) <= keepTurns) {
                return AgentSessionCompactRespVO.builder()
                        .compacted(false)
                        .reason("当前活跃对话轮次较短，暂无可压缩的历史消息。")
                        .compactedMessages(0)
                        .beforeTokens(beforeStats.getUsedTokens())
                        .afterTokens(beforeStats.getUsedTokens())
                        .session(toSessionVO(session, false))
                        .stats(beforeStats)
                        .build();
            }

            Model model = agentModelFactory.buildModel(modelConfig, false, null, false);
            int contextWindow = agentModelFactory.resolveContextWindow(modelConfig);
            RuntimeContext runtimeContext = RuntimeContext.builder()
                    .userId(String.valueOf(userId))
                    .sessionId(sessionKey)
                    .build();

            int keepMessages = resolveKeepMessages(originalContext, keepTurns);
            Optional<List<Msg>> compactedOpt = runNativeCompaction(
                    model, runtimeContext, originalContext, keepMessages, sessionKey, contextWindow);

            if (!hasEffectiveCompaction(originalContext, compactedOpt)) {
                return AgentSessionCompactRespVO.builder()
                        .compacted(false)
                        .reason("当前活跃对话轮次较短，暂无可压缩的历史消息。")
                        .compactedMessages(0)
                        .beforeTokens(beforeStats.getUsedTokens())
                        .afterTokens(beforeStats.getUsedTokens())
                        .session(toSessionVO(session, false))
                        .stats(beforeStats)
                        .build();
            }

            List<Msg> compactedMsgs = compactedOpt.get();
            int nonSummaryAfter = countNonSummaryMessages(compactedMsgs);
            int compactedMsgCount = Math.max(1, nonSummaryBefore - nonSummaryAfter);
            String newSummary = extractSummaryFromMessages(compactedMsgs);

            AgentState updatedState = AgentState.builder()
                    .sessionId(StrUtil.blankToDefault(state.getSessionId(), sessionKey))
                    .userId(StrUtil.blankToDefault(state.getUserId(), String.valueOf(userId)))
                    .summary(newSummary)
                    .context(compactedMsgs)
                    .replyId(state.getReplyId())
                    .curIter(state.getCurIter())
                    .shutdownInterrupted(state.isShutdownInterrupted())
                    .permissionContext(state.getPermissionContext())
                    .toolContext(state.getToolContext())
                    .tasksContext(state.getTasksContext())
                    .planModeContext(state.getPlanModeContext())
                    .build();

            int prevCount = session.getCompactedCount() != null ? session.getCompactedCount() : 0;
            dbAgentStateStore.saveAgentState(userId, sessionKey, updatedState);

            ErpAgentSessionDO latest = sessionMapper.selectBySessionKey(sessionKey);
            if (latest == null) {
                latest = session;
            }
            int savedCount = latest.getCompactedCount() != null ? latest.getCompactedCount() : 0;
            if (savedCount <= prevCount) {
                latest.setCompactedCount(prevCount + 1);
                latest.setLastCompactedTime(LocalDateTime.now());
            }
            latest.setCompactedBeforeTurnId(resolveCompactedBeforeTurnId(turnLogs, compactedMsgs));
            latest.setLastPromptTokens(0);
            latest.setLastUsageTurnId(0L);
            sessionMapper.updateById(latest);

            AgentSessionStatsRespVO afterStats = computeSessionStats(userId, latest, turnLogs, modelConfig, false);
            return AgentSessionCompactRespVO.builder()
                    .compacted(true)
                    .compactedMessages(compactedMsgCount)
                    .beforeTokens(beforeStats.getUsedTokens())
                    .afterTokens(afterStats.getUsedTokens())
                    .session(toSessionVO(latest, false))
                    .stats(afterStats)
                    .build();
        } finally {
            compactRun.finalized.set(true);
            activeRuns.remove(runKey, compactRun);
        }
    }

    @Override
    public SseEmitter streamChat(Long userId, String rawSessionKey, String message, List<MultipartFile> files, Long projectId) {
        List<MultipartFile> validFiles = filterNonEmptyFiles(files);
        if (StrUtil.isBlank(message) && validFiles.isEmpty()) {
            throw exception(AGENT_CHAT_EMPTY_INPUT);
        }

        ErpAiModelConfigDO modelConfig = resolveActiveModelConfigOrThrow();
        String requestedKey = StrUtil.isNotBlank(rawSessionKey) ? rawSessionKey.trim() : null;
        String requestedRunKey = requestedKey != null ? buildRunKey(userId, requestedKey) : null;
        ReentrantLock lifecycleLock = requestedRunKey != null ? sessionLifecycleLock(requestedRunKey) : null;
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
            runKey = buildRunKey(userId, sessionKey);
            newRun = new ActiveRun(userId, sessionKey);
            if (activeRuns.putIfAbsent(runKey, newRun) != null) {
                throw exception(AGENT_SESSION_BUSY);
            }
        } finally {
            if (lifecycleLock != null) {
                lifecycleLock.unlock();
            }
        }

        try {
            List<StagedUploadImage> stagedImages = stageUploadedImages(validFiles);
            List<String> mediaUrls = stagedImages.stream().map(StagedUploadImage::fileUrl).toList();

            Long effectiveProjectId = projectId != null ? projectId : session.getProjectId();
            updateSessionBeforeRun(session, message, effectiveProjectId, modelConfig.getId());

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
            Model compactionModel = agentModelFactory.buildModel(modelConfig, false, null, false);

            String traceId = IdUtil.fastSimpleUUID();
            ErpAgentToolBridge toolBridge = new ErpAgentToolBridge(
                    erpGatewayTool, mcpServerProperties, adminUserService,
                    permissionService, roleService, objectMapper,
                    traceId, effectiveProjectId
            );

            HarnessAgent agent = buildMinimalHarnessAgent(
                    model, compactionModel, toolBridge, effectiveProjectId,
                    agentModelFactory.resolveContextWindow(modelConfig));
            newRun.agent = agent;

            String userPromptText = buildUserTurnText(message, stagedImages);
            Msg userMsg = buildUserMsg(userPromptText, stagedImages);
            RuntimeContext runtimeContext = RuntimeContext.builder()
                    .userId(String.valueOf(userId))
                    .sessionId(sessionKey)
                    .build();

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

            startAgentRunAsync(newRun, runKey, userMsg, runtimeContext, toolBridge,
                    nextTurn + 1, modelDisplayName, providerCode, streamMode);
            return emitter;
        } catch (Throwable ex) {
            newRun.finalized.set(true);
            if (newRun.agent != null) {
                safeCloseAgent(newRun.agent);
            }
            activeRuns.remove(runKey, newRun);
            newRun.finished.countDown();
            throw ex;
        }
    }

    @Override
    public SseEmitter attachChat(Long userId, String sessionKey) {
        String cleanKey = sessionKey.trim();
        requireOwnedSession(userId, cleanKey);
        SseEmitter emitter = createSseEmitter();
        ActiveRun run = activeRuns.get(buildRunKey(userId, cleanKey));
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
        stopChatIfActive(userId, sessionKey);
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
        int reserved = Math.min(agentProperties.getCompactionReserved(), Math.max(512, contextWindow / 4));
        int triggerTokens = Math.min(agentProperties.getCompactionTriggerTokens(), Math.max(1024, (int) (contextWindow * 0.72)));
        int keepTokens = Math.min(agentProperties.getCompactionKeepTokens(), Math.max(0, (int) (contextWindow * 0.20)));
        CompactionConfig compactionConfig = CompactionConfig.builder()
                .triggerTokens(triggerTokens)
                .triggerMessages(agentProperties.getCompactionTriggerMessages())
                .keepTokens(keepTokens)
                .keepMessages(agentProperties.getCompactionKeepMessages())
                .reserved(reserved)
                .summaryPrompt(ERP_COMPACTION_SUMMARY_PROMPT)
                .flushBeforeCompact(false)
                .offloadBeforeCompact(false)
                .model(compactionModel)
                .build();

        Path wsPath = Path.of(agentProperties.getWorkspaceDir()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(wsPath);
        } catch (IOException ignored) {
            // workspace 仅作 HarnessAgent 初始化占位
        }

        HarnessAgent agent = HarnessAgent.builder()
                .name("erp-assistant")
                .description("ERP 施工业务对话助手")
                .sysPrompt(promptBuilder.buildSystemPrompt(projectId))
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

    private void startAgentRunAsync(
            ActiveRun run,
            String runKey,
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

        Runnable cleanup = () -> {
            safeCloseAgent(run.agent);
            activeRuns.remove(runKey, run);
            run.finished.countDown();
        };
        Runnable abort = () -> {
            interruptActiveRun(run);
            finishTurn(run, finishing, cleanup, toolBridge.getTraces(),
                    assistantTurnIndex, modelDisplayName, providerCode, "INTERRUPTED", null);
        };
        run.abort = abort;
        boolean interruptedBeforeStart;
        synchronized (run.startLock) {
            interruptedBeforeStart = run.interrupted.get();
            if (!interruptedBeforeStart) {
                if (!streamMode) {
                    run.subscription = run.agent.call(userMsg, runtimeContext)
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
                    run.subscription = run.agent.streamEvents(userMsg, runtimeContext)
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
                        latest.setCompactedBeforeTurnId(resolveCompactedBeforeTurnId(allTurnLogs, stateOpt.get().getContext()));
                        dirty = true;
                    }
                    autoCompacted = true;
                }
                if (dirty) {
                    sessionMapper.updateById(latest);
                }
                endStats = computeSessionStats(run.userId, latest, allTurnLogs, null, false);
            }

            synchronized (run.stateLock) {
                run.finalized.set(true);
                if (autoCompacted && latest != null && endStats != null) {
                    broadcastSseEvent(run, "compacted", Map.of(
                            "auto", true,
                            "session", toSessionVO(latest, false),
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

    protected SseEmitter createSseEmitter() {
        return new SseEmitter(agentProperties.getSseTimeoutMs());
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

    private void stopChatIfActive(Long userId, String sessionKey) {
        ActiveRun run = activeRuns.get(buildRunKey(userId, sessionKey));
        if (run != null && !run.compacting) {
            requestRunStop(run);
            awaitRunFinished(run);
        }
    }

    private void requestRunStop(ActiveRun run) {
        Runnable abort;
        synchronized (run.startLock) {
            run.interrupted.set(true);
            abort = run.abort;
        }
        if (abort != null) {
            abort.run();
            return;
        }
        interruptActiveRun(run);
    }

    private void unlockAfterTransaction(ReentrantLock lock) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    lock.unlock();
                }
            });
            return;
        }
        lock.unlock();
    }

    private ReentrantLock sessionLifecycleLock(String runKey) {
        return sessionLifecycleLocks.computeIfAbsent(runKey, key -> new ReentrantLock());
    }

    private boolean awaitRunFinished(ActiveRun run) {
        try {
            return run.finished.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private void interruptActiveRun(ActiveRun run) {
        try {
            if (run.agent != null) {
                run.agent.interrupt(String.valueOf(run.userId), run.sessionKey);
            }
        } catch (Exception ignored) {
        }
        try {
            if (run.subscription != null && !run.subscription.isDisposed()) {
                run.subscription.dispose();
            }
        } catch (Exception ignored) {
        }
    }

    private ErpAiModelConfigDO resolveActiveModelConfigOrThrow() {
        try {
            return modelConfigService.getActiveDefaultModelConfig();
        } catch (ServiceException ex) {
            throw exception(AGENT_MODEL_NOT_READY);
        }
    }

    private ErpAiModelConfigDO resolveActiveModelConfigQuietly() {
        try {
            return modelConfigService.getActiveDefaultModelConfig();
        } catch (ServiceException ignored) {
            return null;
        }
    }

    private boolean isSessionRunning(Long userId, String sessionKey) {
        if (userId == null || StrUtil.isBlank(sessionKey)) {
            return false;
        }
        ActiveRun run = activeRuns.get(buildRunKey(userId, sessionKey));
        return run != null && !run.compacting && !run.finalized.get();
    }

    protected Optional<List<Msg>> runNativeCompaction(
            Model model,
            RuntimeContext runtimeContext,
            List<Msg> context,
            int keepMessages,
            String sessionKey,
            int contextWindow) {
        int safeWindow = Math.max(4096, contextWindow);
        int reserved = Math.min(agentProperties.getCompactionReserved(), Math.max(512, safeWindow / 4));
        CompactionConfig manualConfig = CompactionConfig.builder()
                .triggerTokens(1)
                .triggerMessages(1)
                .keepTokens(0)
                .keepMessages(Math.max(0, keepMessages))
                .reserved(reserved)
                .summaryPrompt(ERP_COMPACTION_SUMMARY_PROMPT)
                .flushBeforeCompact(false)
                .offloadBeforeCompact(false)
                .model(model)
                .build();
        ConversationCompactor compactor = new ConversationCompactor(model, null);
        return compactor.compactIfNeeded(runtimeContext, context, manualConfig, sessionKey, "erp-assistant")
                .block(Duration.ofSeconds(120));
    }

    private boolean hasEffectiveCompaction(List<Msg> original, Optional<List<Msg>> compactedOpt) {
        if (compactedOpt == null || compactedOpt.isEmpty()) {
            return false;
        }
        List<Msg> compacted = compactedOpt.get();
        if (CollUtil.isEmpty(compacted)) {
            return false;
        }
        boolean hasSummary = compacted.stream()
                .anyMatch(m -> m != null && ConversationCompactor.SUMMARY_MSG_NAME.equals(m.getName()));
        return hasSummary && countNonSummaryMessages(compacted) < countNonSummaryMessages(original);
    }

    private int countNonSummaryMessages(List<Msg> msgs) {
        if (CollUtil.isEmpty(msgs)) {
            return 0;
        }
        int cnt = 0;
        for (Msg msg : msgs) {
            if (msg != null && !ConversationCompactor.SUMMARY_MSG_NAME.equals(msg.getName())) {
                cnt++;
            }
        }
        return cnt;
    }

    private int countUserMessages(List<Msg> msgs) {
        if (CollUtil.isEmpty(msgs)) {
            return 0;
        }
        int cnt = 0;
        for (Msg msg : msgs) {
            if (isUserTurn(msg)) {
                cnt++;
            }
        }
        return cnt;
    }

    private int resolveKeepMessages(List<Msg> msgs, int keepTurns) {
        int remainingTurns = keepTurns;
        for (int index = msgs.size() - 1; index >= 0; index--) {
            Msg msg = msgs.get(index);
            if (isUserTurn(msg) && --remainingTurns == 0) {
                return msgs.size() - index;
            }
        }
        return msgs.size();
    }

    private boolean isUserTurn(Msg msg) {
        return msg != null
                && msg.getRole() == MsgRole.USER
                && !ConversationCompactor.SUMMARY_MSG_NAME.equals(msg.getName());
    }

    private String extractSummaryFromMessages(List<Msg> msgs) {
        if (CollUtil.isEmpty(msgs)) {
            return "";
        }
        for (int i = msgs.size() - 1; i >= 0; i--) {
            Msg msg = msgs.get(i);
            if (msg != null && ConversationCompactor.SUMMARY_MSG_NAME.equals(msg.getName())) {
                String text = DbAgentStateStore.unwrapSummaryTags(msg.getTextContent());
                if (StrUtil.isNotBlank(text)) {
                    return text;
                }
            }
        }
        return "";
    }

    private long resolveCompactedBeforeTurnId(List<ErpAgentTurnLogDO> turnLogs, List<Msg> context) {
        if (CollUtil.isEmpty(turnLogs)) {
            return 0L;
        }
        int keptUserTurns = 0;
        if (CollUtil.isNotEmpty(context)) {
            for (Msg msg : context) {
                if (msg != null
                        && !ConversationCompactor.SUMMARY_MSG_NAME.equals(msg.getName())
                        && msg.getRole() == MsgRole.USER) {
                    keptUserTurns++;
                }
            }
        }
        List<ErpAgentTurnLogDO> userTurns = turnLogs.stream()
                .filter(t -> t != null && "user".equals(t.getRole()) && t.getId() != null)
                .toList();
        if (userTurns.isEmpty()) {
            return 0L;
        }
        if (keptUserTurns <= 0) {
            ErpAgentTurnLogDO last = turnLogs.get(turnLogs.size() - 1);
            return last.getId() != null ? last.getId() : 0L;
        }
        if (keptUserTurns >= userTurns.size()) {
            return 0L;
        }
        ErpAgentTurnLogDO firstKeptUser = userTurns.get(userTurns.size() - keptUserTurns);
        long anchorId = firstKeptUser.getId();
        long beforeId = 0L;
        for (ErpAgentTurnLogDO row : turnLogs) {
            if (row.getId() != null && row.getId() < anchorId) {
                beforeId = row.getId();
            }
        }
        return beforeId;
    }

    private AgentSessionStatsRespVO computeSessionStats(
            Long userId,
            ErpAgentSessionDO session,
            List<ErpAgentTurnLogDO> turnLogs,
            ErpAiModelConfigDO modelConfig) {
        return computeSessionStats(userId, session, turnLogs, modelConfig,
                isSessionRunning(userId, session.getSessionKey()));
    }

    private AgentSessionStatsRespVO computeSessionStats(
            Long userId,
            ErpAgentSessionDO session,
            List<ErpAgentTurnLogDO> turnLogs,
            ErpAiModelConfigDO providedModelConfig,
            boolean running) {
        ErpAiModelConfigDO modelConfig = providedModelConfig != null
                ? providedModelConfig
                : resolveActiveModelConfigQuietly();
        int contextWindow = agentModelFactory.resolveContextWindow(modelConfig);

        int sysChars = promptBuilder.buildSystemPrompt(session.getProjectId()).length();
        int sysTokens = estimateTokensFromChars(sysChars);

        Optional<AgentState> stateOpt = dbAgentStateStore.loadAgentState(userId, session.getSessionKey());
        long compactedBeforeTurnId = session.getCompactedBeforeTurnId() != null
                ? session.getCompactedBeforeTurnId()
                : 0L;
        String summaryText = StrUtil.nullToEmpty(session.getSummaryText());

        int contextTokens;
        if (stateOpt.isPresent() && CollUtil.isNotEmpty(stateOpt.get().getContext())) {
            contextTokens = TokenCounterUtil.calculateToken(stateOpt.get().getContext());
        } else {
            int turnChars = summaryText.length();
            for (ErpAgentTurnLogDO row : turnLogs) {
                long rowId = row.getId() != null ? row.getId() : Long.MAX_VALUE;
                if (compactedBeforeTurnId <= 0L || rowId > compactedBeforeTurnId) {
                    turnChars += StrUtil.nullToEmpty(row.getContentText()).length();
                    turnChars += StrUtil.nullToEmpty(row.getThinkingText()).length();
                }
            }
            contextTokens = estimateTokensFromChars(turnChars);
        }

        int estTokens = sysTokens + contextTokens;
        int usedTokens = estTokens;
        int lastPromptTokens = session.getLastPromptTokens() != null ? session.getLastPromptTokens() : 0;
        long lastUsageTurnId = session.getLastUsageTurnId() != null ? session.getLastUsageTurnId() : 0L;
        if (lastPromptTokens > 0 && lastUsageTurnId > compactedBeforeTurnId) {
            int trailingChars = 0;
            for (ErpAgentTurnLogDO row : turnLogs) {
                long rowId = row.getId() != null ? row.getId() : 0L;
                if (rowId > lastUsageTurnId) {
                    trailingChars += StrUtil.nullToEmpty(row.getContentText()).length();
                    trailingChars += StrUtil.nullToEmpty(row.getThinkingText()).length();
                }
            }
            usedTokens = Math.max(estTokens, lastPromptTokens + estimateTokensFromChars(trailingChars));
        }

        double usagePct = Math.round(
                Math.min(100.0d, (usedTokens * 100.0d) / Math.max(1, contextWindow)) * 10.0d) / 10.0d;

        int activeMessages = 0;
        for (ErpAgentTurnLogDO row : turnLogs) {
            long rowId = row.getId() != null ? row.getId() : Long.MAX_VALUE;
            if (compactedBeforeTurnId <= 0L || rowId > compactedBeforeTurnId) {
                activeMessages++;
            }
        }
        if (turnLogs.isEmpty() && stateOpt.isPresent() && stateOpt.get().getContext() != null) {
            activeMessages = stateOpt.get().getContext().size();
        }

        return AgentSessionStatsRespVO.builder()
                .sessionKey(session.getSessionKey())
                .usedTokens(usedTokens)
                .estTokens(estTokens)
                .contextWindow(contextWindow)
                .usagePct(usagePct)
                .activeMessages(activeMessages)
                .totalMessages(turnLogs.size())
                .compactedCount(session.getCompactedCount() != null ? session.getCompactedCount() : 0)
                .compactedBeforeTurnId(compactedBeforeTurnId)
                .summaryChars(summaryText.length())
                .lastCompactedTime(session.getLastCompactedTime())
                .autoThresholdPct(AUTO_COMPACT_THRESHOLD_PCT)
                .running(running)
                .build();
    }

    private int estimateTokensFromChars(int charCount) {
        if (charCount <= 0) {
            return 0;
        }
        return Math.max(1, (int) Math.ceil(charCount / 2.2d));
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

    private Msg buildUserMsg(String text, List<StagedUploadImage> stagedImages) {
        List<ContentBlock> blocks = new ArrayList<>();
        blocks.add(TextBlock.builder().text(text).build());
        for (StagedUploadImage img : stagedImages) {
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

    private String buildUserTurnText(String rawMessage, List<StagedUploadImage> stagedImages) {
        StringBuilder sb = new StringBuilder();
        if (StrUtil.isNotBlank(rawMessage)) {
            sb.append(rawMessage.trim());
        } else if (!stagedImages.isEmpty()) {
            sb.append("请按该图片对应默认流程处理。");
        }
        for (StagedUploadImage img : stagedImages) {
            if (!sb.isEmpty()) {
                sb.append('\n');
            }
            sb.append("[本地图片路径: ").append(img.localPath()).append("]");
        }
        return sb.toString();
    }

    private List<StagedUploadImage> stageUploadedImages(List<MultipartFile> files) {
        if (CollUtil.isEmpty(files)) {
            return Collections.emptyList();
        }
        String baseDirProp = StrUtil.blankToDefault(mcpServerProperties.getPlaygroundMediaDir(), "./data/ai-playground-media");
        Path rootDir = Path.of(baseDirProp.trim()).toAbsolutePath().normalize();
        List<StagedUploadImage> results = new ArrayList<>(files.size());
        for (MultipartFile file : files) {
            ValidatedUpload validated = validateUploadImage(file);
            try {
                Path batchDir = rootDir.resolve(UUID.randomUUID().toString());
                Files.createDirectories(batchDir);
                Path target = batchDir.resolve(validated.fileName()).normalize();
                if (!target.startsWith(batchDir)) {
                    throw exception(AI_VISION_IMAGE_INVALID);
                }
                Files.write(target, validated.bytes());
                String realPath = target.toRealPath().toString();
                String fileUrl = fileService.createFile(validated.bytes(), validated.fileName(), "ai-agent", validated.mimeType());
                String base64 = Base64.getEncoder().encodeToString(validated.bytes());
                results.add(new StagedUploadImage(validated.fileName(), realPath, fileUrl, validated.mimeType(), base64));
            } catch (IOException ex) {
                throw exception(AI_VISION_EXTRACT_FAILED, "保存附件图片失败：" + ex.getMessage());
            }
        }
        return results;
    }

    private ValidatedUpload validateUploadImage(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() > MAX_IMAGE_BYTES) {
            throw exception(AI_VISION_IMAGE_INVALID);
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw exception(AI_VISION_IMAGE_INVALID);
        }
        if (bytes.length == 0 || bytes.length > MAX_IMAGE_BYTES) {
            throw exception(AI_VISION_IMAGE_INVALID);
        }
        String rawName = StrUtil.blankToDefault(file.getOriginalFilename(), "").trim().replace('\\', '/');
        String baseName = rawName.contains("/") ? rawName.substring(rawName.lastIndexOf('/') + 1) : rawName;
        if (baseName.contains("..")) {
            throw exception(AI_VISION_IMAGE_INVALID);
        }
        String ext = StrUtil.emptyToDefault(FileUtil.extName(baseName), "").toLowerCase(Locale.ROOT);
        String rawMime = normalizeMimeType(file.getContentType());

        String mimeType = EXT_TO_MIME.get(ext);
        if (mimeType == null && rawMime != null && MIME_TO_EXT.containsKey(rawMime)) {
            mimeType = "image/jpg".equals(rawMime) ? "image/jpeg" : rawMime;
        }
        if (mimeType == null) {
            throw exception(AI_VISION_IMAGE_INVALID);
        }
        String resolvedExt = EXT_TO_MIME.containsKey(ext) ? ext : MIME_TO_EXT.get(mimeType);
        String safeFileName = StrUtil.isNotBlank(baseName) ? baseName : "agent-upload." + resolvedExt;
        return new ValidatedUpload(bytes, safeFileName, mimeType);
    }

    private String normalizeMimeType(String contentType) {
        if (StrUtil.isBlank(contentType)) {
            return null;
        }
        int semicolonIdx = contentType.indexOf(';');
        String base = semicolonIdx >= 0 ? contentType.substring(0, semicolonIdx) : contentType;
        return base.trim().toLowerCase(Locale.ROOT);
    }

    private List<MultipartFile> filterNonEmptyFiles(List<MultipartFile> files) {
        if (CollUtil.isEmpty(files)) {
            return Collections.emptyList();
        }
        return files.stream().filter(f -> f != null && !f.isEmpty()).toList();
    }

    private AgentSessionRespVO toSessionVO(ErpAgentSessionDO entity, boolean running) {
        return AgentSessionRespVO.builder()
                .sessionKey(entity.getSessionKey())
                .title(entity.getTitle())
                .projectId(entity.getProjectId())
                .summaryText(entity.getSummaryText())
                .messageCount(entity.getMessageCount())
                .compactedCount(entity.getCompactedCount() != null ? entity.getCompactedCount() : 0)
                .compactedBeforeTurnId(entity.getCompactedBeforeTurnId() != null ? entity.getCompactedBeforeTurnId() : 0L)
                .lastCompactedTime(entity.getLastCompactedTime())
                .running(running)
                .lastActiveTime(entity.getLastActiveTime())
                .createTime(entity.getCreateTime())
                .build();
    }

    private String buildRunKey(Long userId, String sessionKey) {
        return userId + ":" + sessionKey;
    }

    private void safeCloseAgent(HarnessAgent agent) {
        if (agent == null) {
            return;
        }
        try {
            agent.close();
        } catch (Exception ignored) {
        }
    }

    private static class ActiveRun {
        final Long userId;
        final String sessionKey;
        final boolean compacting;
        final Object startLock = new Object();
        final Object stateLock = new Object();
        final AtomicBoolean interrupted = new AtomicBoolean(false);
        final AtomicBoolean finalized = new AtomicBoolean(false);
        final CountDownLatch finished = new CountDownLatch(1);
        final StringBuilder thinkingBuffer = new StringBuilder();
        final StringBuilder replyBuffer = new StringBuilder();
        final List<AgentToolTraceVO> liveTraces = new ArrayList<>();
        final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();
        final AtomicInteger lastInputTokens = new AtomicInteger(0);
        volatile String modelDisplayName;
        volatile String providerCode;
        volatile String summaryBeforeRun;
        volatile HarnessAgent agent;
        volatile Disposable subscription;
        volatile Runnable abort;

        ActiveRun(Long userId, String sessionKey) {
            this(userId, sessionKey, false);
        }

        ActiveRun(Long userId, String sessionKey, boolean compacting) {
            this.userId = userId;
            this.sessionKey = sessionKey;
            this.compacting = compacting;
        }

        static ActiveRun forCompaction(Long userId, String sessionKey) {
            return new ActiveRun(userId, sessionKey, true);
        }
    }

    private record ValidatedUpload(byte[] bytes, String fileName, String mimeType) {
    }

    private record StagedUploadImage(String fileName, String localPath, String fileUrl, String mimeType, String base64) {
    }

}
