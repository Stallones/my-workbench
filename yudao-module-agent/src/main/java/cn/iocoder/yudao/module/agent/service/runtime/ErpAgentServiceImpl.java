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
import reactor.core.Disposable;
import reactor.core.scheduler.Schedulers;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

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
    private static final List<String> CONVERGED_TOOLS = List.of("erp_schema", "erp_query", "erp_write");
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

    @Override
    public AgentStatusRespVO getStatus() {
        String activeModelName = null;
        String activeProvider = null;
        boolean modelReady = false;
        try {
            ErpAiModelConfigDO active = modelConfigService.getActiveDefaultModelConfig();
            activeModelName = StrUtil.blankToDefault(active.getName(), active.getModelId());
            activeProvider = active.getProvider();
            modelReady = true;
        } catch (ServiceException ignored) {
            modelReady = false;
        }
        return AgentStatusRespVO.builder()
                .modelReady(modelReady)
                .activeModelName(activeModelName)
                .activeProvider(activeProvider)
                .registeredTools(CONVERGED_TOOLS)
                .build();
    }

    @Override
    public List<AgentSessionRespVO> listSessions(Long userId) {
        List<ErpAgentSessionDO> list = sessionMapper.selectListByUserId(userId, 50);
        return list.stream().map(this::toSessionVO).toList();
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
                .messageCount(0)
                .version(0L)
                .lastActiveTime(LocalDateTime.now())
                .build();
        sessionMapper.insert(session);
        return toSessionVO(session);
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
        ErpAgentSessionDO session = requireOwnedSession(userId, sessionKey);
        stopChatIfActive(userId, sessionKey);
        turnLogMapper.deleteBySessionKey(session.getSessionKey());
        sessionMapper.deleteById(session.getId());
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
                .mediaUrls(row.getMediaUrls())
                .toolTraces(row.getToolTraces())
                .status(row.getStatus())
                .modelName(row.getModelName())
                .provider(row.getProvider())
                .createTime(row.getCreateTime())
                .build()).toList();
    }

    @Override
    public SseEmitter streamChat(Long userId, String rawSessionKey, String message, List<MultipartFile> files, Long projectId) {
        List<MultipartFile> validFiles = filterNonEmptyFiles(files);
        if (StrUtil.isBlank(message) && validFiles.isEmpty()) {
            throw exception(AGENT_CHAT_EMPTY_INPUT);
        }

        ErpAiModelConfigDO modelConfig;
        try {
            modelConfig = modelConfigService.getActiveDefaultModelConfig();
        } catch (ServiceException ex) {
            throw exception(AGENT_MODEL_NOT_READY);
        }

        ErpAgentSessionDO session = resolveOrCreateSession(userId, rawSessionKey, projectId);
        String sessionKey = session.getSessionKey();
        String runKey = buildRunKey(userId, sessionKey);

        ActiveRun newRun = new ActiveRun(userId, sessionKey);
        if (activeRuns.putIfAbsent(runKey, newRun) != null) {
            throw exception(AGENT_SESSION_BUSY);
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
                    .mediaUrls(mediaUrls)
                    .status("SUCCESS")
                    .build());

            String primaryImage = !stagedImages.isEmpty() ? stagedImages.get(0).fileName() : null;
            boolean streamMode = agentProperties.isStreamEnabled();
            Model model = agentModelFactory.buildModel(modelConfig, streamMode, primaryImage);

            String traceId = IdUtil.fastSimpleUUID();
            ErpAgentToolBridge toolBridge = new ErpAgentToolBridge(
                    erpGatewayTool, mcpServerProperties, adminUserService,
                    permissionService, roleService, objectMapper,
                    traceId, effectiveProjectId
            );

            HarnessAgent agent = buildMinimalHarnessAgent(
                    model, toolBridge, effectiveProjectId, agentModelFactory.resolveContextWindow(modelConfig));
            newRun.agent = agent;

            String userPromptText = buildUserTurnText(message, stagedImages);
            Msg userMsg = buildUserMsg(userPromptText, stagedImages);
            RuntimeContext runtimeContext = RuntimeContext.builder()
                    .userId(String.valueOf(userId))
                    .sessionId(sessionKey)
                    .build();

            SseEmitter emitter = new SseEmitter(agentProperties.getSseTimeoutMs());
            String modelDisplayName = StrUtil.blankToDefault(modelConfig.getName(), modelConfig.getModelId());
            String providerCode = modelConfig.getProvider();

            sendSseEvent(emitter, "session", Map.of(
                    "sessionKey", sessionKey,
                    "title", session.getTitle(),
                    "modelName", modelDisplayName,
                    "provider", providerCode,
                    "mediaUrls", mediaUrls
            ));

            startAgentRunAsync(newRun, runKey, emitter, userMsg, runtimeContext, toolBridge,
                    nextTurn + 1, modelDisplayName, providerCode, streamMode);
            return emitter;
        } catch (Throwable ex) {
            activeRuns.remove(runKey, newRun);
            if (newRun.agent != null) {
                safeCloseAgent(newRun.agent);
            }
            throw ex;
        }
    }

    @Override
    public void stopChat(Long userId, String sessionKey) {
        requireOwnedSession(userId, sessionKey);
        stopChatIfActive(userId, sessionKey);
    }

    protected HarnessAgent buildMinimalHarnessAgent(Model model, ErpAgentToolBridge toolBridge, Long projectId) {
        return buildMinimalHarnessAgent(model, toolBridge, projectId, agentProperties.getContextWindowSize());
    }

    protected HarnessAgent buildMinimalHarnessAgent(
            Model model, ErpAgentToolBridge toolBridge, Long projectId, int configuredContextWindow) {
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
                .flushBeforeCompact(false)
                .offloadBeforeCompact(false)
                .model(model)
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
            SseEmitter emitter,
            Msg userMsg,
            RuntimeContext runtimeContext,
            ErpAgentToolBridge toolBridge,
            int assistantTurnIndex,
            String modelDisplayName,
            String providerCode,
            boolean streamMode) {

        StringBuilder replyBuffer = new StringBuilder();
        AtomicInteger traceCursor = new AtomicInteger(0);
        AtomicBoolean finalized = new AtomicBoolean(false);

        Runnable cleanup = () -> {
            activeRuns.remove(runKey, run);
            safeCloseAgent(run.agent);
        };

        emitter.onTimeout(() -> {
            run.interrupted.set(true);
            interruptActiveRun(run);
            finishTurn(run, finalized, cleanup, emitter, replyBuffer.toString(), toolBridge.getTraces(),
                    assistantTurnIndex, modelDisplayName, providerCode, "INTERRUPTED", "生成超时已停止");
        });
        emitter.onError(err -> {
            run.interrupted.set(true);
            interruptActiveRun(run);
            if (finalized.compareAndSet(false, true)) {
                saveAssistantTurn(run, replyBuffer.toString(), toolBridge.getTraces(),
                        assistantTurnIndex, modelDisplayName, providerCode, "INTERRUPTED");
                cleanup.run();
            }
        });
        emitter.onCompletion(() -> {
            if (!finalized.get()) {
                run.interrupted.set(true);
                interruptActiveRun(run);
            }
        });

        if (!streamMode) {
            run.subscription = run.agent.call(userMsg, runtimeContext)
                    .subscribeOn(Schedulers.boundedElastic())
                    .subscribe(
                            reply -> {
                                String text = reply != null ? StrUtil.nullToEmpty(reply.getTextContent()) : "";
                                List<AgentToolTraceVO> traces = toolBridge.getTraces();
                                for (AgentToolTraceVO t : traces) {
                                    sendSseEvent(emitter, "tool_end", t);
                                }
                                if (StrUtil.isNotBlank(text)) {
                                    replyBuffer.append(text);
                                    sendSseEvent(emitter, "delta", Map.of("delta", text));
                                }
                                String status = run.interrupted.get() ? "INTERRUPTED" : "SUCCESS";
                                finishTurn(run, finalized, cleanup, emitter, replyBuffer.toString(), traces,
                                        assistantTurnIndex, modelDisplayName, providerCode, status, null);
                            },
                            err -> finishOnError(run, finalized, cleanup, emitter, replyBuffer.toString(),
                                    toolBridge.getTraces(), assistantTurnIndex, modelDisplayName, providerCode, err)
                    );
            return;
        }

        run.subscription = run.agent.streamEvents(userMsg, runtimeContext)
                .subscribeOn(Schedulers.boundedElastic())
                .subscribe(
                        event -> handleAgentEvent(event, emitter, replyBuffer, toolBridge, traceCursor),
                        err -> finishOnError(run, finalized, cleanup, emitter, replyBuffer.toString(),
                                toolBridge.getTraces(), assistantTurnIndex, modelDisplayName, providerCode, err),
                        () -> {
                            String status = run.interrupted.get() ? "INTERRUPTED" : "SUCCESS";
                            finishTurn(run, finalized, cleanup, emitter, replyBuffer.toString(), toolBridge.getTraces(),
                                    assistantTurnIndex, modelDisplayName, providerCode, status, null);
                        }
                );
    }

    private void handleAgentEvent(
            AgentEvent event,
            SseEmitter emitter,
            StringBuilder replyBuffer,
            ErpAgentToolBridge toolBridge,
            AtomicInteger traceCursor) {
        if (event == null) {
            return;
        }
        if (event instanceof ThinkingBlockDeltaEvent thinking && StrUtil.isNotEmpty(thinking.getDelta())) {
            sendSseEvent(emitter, "thinking", Map.of("delta", thinking.getDelta()));
            return;
        }
        if (event instanceof TextBlockDeltaEvent delta && StrUtil.isNotEmpty(delta.getDelta())) {
            replyBuffer.append(delta.getDelta());
            sendSseEvent(emitter, "delta", Map.of("delta", delta.getDelta()));
            return;
        }
        if (event instanceof ToolCallEndEvent toolCallEnd) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("toolCallId", StrUtil.nullToEmpty(toolCallEnd.getToolCallId()));
            payload.put("toolName", StrUtil.nullToEmpty(toolCallEnd.getToolCallName()));
            sendSseEvent(emitter, "tool_start", payload);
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
            sendSseEvent(emitter, "tool_end", matched);
            return;
        }
        if (event instanceof AgentResultEvent resultEvent && replyBuffer.isEmpty() && resultEvent.getResult() != null) {
            String fallbackText = StrUtil.nullToEmpty(resultEvent.getResult().getTextContent());
            if (StrUtil.isNotEmpty(fallbackText)) {
                replyBuffer.append(fallbackText);
                sendSseEvent(emitter, "delta", Map.of("delta", fallbackText));
            }
        }
    }

    private void finishOnError(
            ActiveRun run,
            AtomicBoolean finalized,
            Runnable cleanup,
            SseEmitter emitter,
            String partialText,
            List<AgentToolTraceVO> traces,
            int assistantTurnIndex,
            String modelDisplayName,
            String providerCode,
            Throwable err) {
        if (run.interrupted.get()) {
            finishTurn(run, finalized, cleanup, emitter, partialText, traces,
                    assistantTurnIndex, modelDisplayName, providerCode, "INTERRUPTED", null);
            return;
        }
        String errMsg = StrUtil.blankToDefault(ExceptionUtil.getRootCauseMessage(err), "Agent 执行异常");
        log.error("[streamChat] 会话 {} 执行失败: {}", run.sessionKey, errMsg, err);
        finishTurn(run, finalized, cleanup, emitter,
                StrUtil.isNotBlank(partialText) ? partialText : ("执行失败：" + errMsg),
                traces, assistantTurnIndex, modelDisplayName, providerCode, "FAILED", errMsg);
    }

    private void finishTurn(
            ActiveRun run,
            AtomicBoolean finalized,
            Runnable cleanup,
            SseEmitter emitter,
            String replyText,
            List<AgentToolTraceVO> traces,
            int assistantTurnIndex,
            String modelDisplayName,
            String providerCode,
            String status,
            String errorMessage) {
        if (!finalized.compareAndSet(false, true)) {
            return;
        }
        try {
            saveAssistantTurn(run, replyText, traces, assistantTurnIndex, modelDisplayName, providerCode, status);
            if ("FAILED".equals(status) && StrUtil.isNotBlank(errorMessage)) {
                sendSseEvent(emitter, "error", Map.of("message", errorMessage));
            }
            Map<String, Object> donePayload = new LinkedHashMap<>();
            donePayload.put("sessionKey", run.sessionKey);
            donePayload.put("reply", StrUtil.nullToEmpty(replyText));
            donePayload.put("status", status);
            donePayload.put("modelName", modelDisplayName);
            donePayload.put("provider", providerCode);
            donePayload.put("toolTraces", traces);
            sendSseEvent(emitter, "done", donePayload);
            emitter.complete();
        } catch (Exception ex) {
            log.debug("[finishTurn] 完成 SSE 输出时发生连接关闭: {}", ex.getMessage());
        } finally {
            cleanup.run();
        }
    }

    private void saveAssistantTurn(
            ActiveRun run,
            String replyText,
            List<AgentToolTraceVO> traces,
            int assistantTurnIndex,
            String modelDisplayName,
            String providerCode,
            String status) {
        turnLogMapper.insert(ErpAgentTurnLogDO.builder()
                .sessionKey(run.sessionKey)
                .userId(run.userId)
                .turnIndex(assistantTurnIndex)
                .role("assistant")
                .contentText(StrUtil.nullToEmpty(replyText))
                .toolTraces(traces)
                .status(status)
                .modelName(modelDisplayName)
                .provider(providerCode)
                .build());
    }

    private void sendSseEvent(SseEmitter emitter, String eventName, Object data) {
        try {
            emitter.send(SseEmitter.event()
                    .name(eventName)
                    .data(data, MediaType.APPLICATION_JSON));
        } catch (IOException | IllegalStateException ignored) {
            // 客户端主动断开连接，交由 onCompletion / onError 清理
        }
    }

    private void stopChatIfActive(Long userId, String sessionKey) {
        ActiveRun run = activeRuns.get(buildRunKey(userId, sessionKey));
        if (run != null) {
            run.interrupted.set(true);
            interruptActiveRun(run);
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

    private AgentSessionRespVO toSessionVO(ErpAgentSessionDO entity) {
        return AgentSessionRespVO.builder()
                .sessionKey(entity.getSessionKey())
                .title(entity.getTitle())
                .projectId(entity.getProjectId())
                .summaryText(entity.getSummaryText())
                .messageCount(entity.getMessageCount())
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
        final AtomicBoolean interrupted = new AtomicBoolean(false);
        volatile HarnessAgent agent;
        volatile Disposable subscription;

        ActiveRun(Long userId, String sessionKey) {
            this.userId = userId;
            this.sessionKey = sessionKey;
        }
    }

    private record ValidatedUpload(byte[] bytes, String fileName, String mimeType) {
    }

    private record StagedUploadImage(String fileName, String localPath, String fileUrl, String mimeType, String base64) {
    }

}
