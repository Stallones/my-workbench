package cn.iocoder.yudao.module.agent.service.runtime;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.agent.controller.admin.vo.AgentSessionCompactReqVO;
import cn.iocoder.yudao.module.agent.controller.admin.vo.AgentSessionCompactRespVO;
import cn.iocoder.yudao.module.agent.controller.admin.vo.AgentSessionRespVO;
import cn.iocoder.yudao.module.agent.controller.admin.vo.AgentSessionStatsRespVO;
import cn.iocoder.yudao.module.agent.dal.dataobject.session.ErpAgentSessionDO;
import cn.iocoder.yudao.module.agent.dal.dataobject.session.ErpAgentTurnLogDO;
import cn.iocoder.yudao.module.agent.dal.mysql.session.ErpAgentSessionMapper;
import cn.iocoder.yudao.module.agent.dal.mysql.session.ErpAgentTurnLogMapper;
import cn.iocoder.yudao.module.agent.framework.config.ErpAgentProperties;
import cn.iocoder.yudao.module.agent.service.model.AgentModelFactory;
import cn.iocoder.yudao.module.agent.service.runtime.AgentRunRegistry.ActiveRun;
import cn.iocoder.yudao.module.agent.service.state.DbAgentStateStore;
import cn.iocoder.yudao.module.mcp.dal.dataobject.model.ErpAiModelConfigDO;
import cn.iocoder.yudao.module.mcp.service.model.ErpAiModelConfigService;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.model.Model;
import io.agentscope.core.state.AgentState;
import io.agentscope.harness.agent.memory.compaction.CompactionConfig;
import io.agentscope.harness.agent.memory.compaction.ConversationCompactor;
import io.agentscope.harness.agent.memory.compaction.TokenCounterUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.agent.enums.AgentErrorCodeConstants.AGENT_MODEL_NOT_READY;
import static cn.iocoder.yudao.module.agent.enums.AgentErrorCodeConstants.AGENT_SESSION_BUSY;
import static cn.iocoder.yudao.module.agent.enums.AgentErrorCodeConstants.AGENT_SESSION_FORBIDDEN;
import static cn.iocoder.yudao.module.agent.enums.AgentErrorCodeConstants.AGENT_SESSION_NOT_EXISTS;

/**
 * ERP Agent 上下文压缩与 Token 统计服务：
 * 集中维护自动压缩阈值配置、手动压缩流程、摘要提取与轮次对齐游标。
 */
@Service
@RequiredArgsConstructor
public class AgentCompactionService {

    public static final int AUTO_COMPACT_THRESHOLD_PCT = 72;
    public static final String ERP_COMPACTION_SUMMARY_PROMPT = """
            请将以下工程施工 ERP 对话历史压缩为一段高保真中文工作摘要（控制在 800 字以内），用于后续多轮继续执行。
            注意：所有资源可读写字段白名单与业务列表均可随时通过 `erp_schema` / `erp_query` 重新查询，无需罗列整张大表或完整 JSON；重点保留：
            1. 当前默认或已确认的目标项目（projectId 与项目名称）及关键口径约束；
            2. 已经查询、创建或更新的单据类型、单据编号（bizNo）、业务 ID 与状态（如草稿/待审核入库 status=10）；
            3. 尚未确认的问题（如 NEED_CONFIRM 金额差异提示）或待执行的下一步操作；
            4. 用户已上传凭证/现场图片的关键识别结论与短句柄（IMG_1、IMG_2...）；不要记录本地 UUID 文件路径。

            <messages>
            {messages}
            </messages>
            """;

    private final ErpAgentProperties agentProperties;
    private final ErpAgentSessionMapper sessionMapper;
    private final ErpAgentTurnLogMapper turnLogMapper;
    private final DbAgentStateStore dbAgentStateStore;
    private final AgentModelFactory agentModelFactory;
    private final ErpAgentPromptBuilder promptBuilder;
    private final ErpAiModelConfigService modelConfigService;
    private final AgentRunRegistry runRegistry;

    @FunctionalInterface
    public interface NativeCompactionExecutor {
        Optional<List<Msg>> execute(
                Model model,
                RuntimeContext runtimeContext,
                List<Msg> context,
                int keepMessages,
                String sessionKey,
                int contextWindow);
    }

    public record CompactionBudget(
            int contextWindow,
            int systemPromptTokens,
            int toolSchemaTokens,
            int safetyReserveTokens,
            int fixedOverheadTokens,
            int effectiveContextTokens,
            int softTriggerTokens,
            int hardTriggerTokens,
            int keepTokens) {
    }

    public CompactionConfig buildAutoCompactionConfig(Model compactionModel, int configuredContextWindow) {
        return buildAutoCompactionConfig(
                compactionModel, configuredContextWindow, promptBuilder.buildSystemPrompt(null));
    }

    /**
     * 单轮执行期间使用的自动压缩配置。消息数触发被禁用，token 阈值靠近真实窗口硬上限，
     * 避免多工具 ReAct 轨迹在单轮中途触发全量摘要。
     */
    public CompactionConfig buildAutoCompactionConfig(
            Model compactionModel, int configuredContextWindow, String systemPrompt) {
        CompactionBudget budget = calculateCompactionBudget(configuredContextWindow, systemPrompt);
        return buildCompactionConfig(
                compactionModel,
                budget,
                budget.hardTriggerTokens(),
                0,
                budget.keepTokens());
    }

    /**
     * 在用户轮次入口判断并执行软阈值预压缩。调用方必须先领取会话 ActiveRun，
     * 以避免与手动压缩并发；若异步在写入当前用户消息后调用，应传入写入前的 historicalTurnLogs。
     */
    public AgentSessionCompactRespVO preCompactBeforeTurn(
            Long userId,
            ErpAgentSessionDO session,
            ErpAiModelConfigDO modelConfig,
            Model compactionModel,
            RuntimeContext runtimeContext,
            String systemPrompt) {
        return preCompactBeforeTurn(
                userId, session, modelConfig, compactionModel, runtimeContext, systemPrompt, null);
    }

    /**
     * 在用户轮次入口判断并执行软阈值预压缩（支持传入当前轮写入前的历史消息列表以保证游标对齐）。
     */
    public AgentSessionCompactRespVO preCompactBeforeTurn(
            Long userId,
            ErpAgentSessionDO session,
            ErpAiModelConfigDO modelConfig,
            Model compactionModel,
            RuntimeContext runtimeContext,
            String systemPrompt,
            List<ErpAgentTurnLogDO> historicalTurnLogs) {
        if (session == null || !Objects.equals(session.getUserId(), userId)) {
            throw exception(AGENT_SESSION_FORBIDDEN);
        }
        String sessionKey = session.getSessionKey();
        List<ErpAgentTurnLogDO> turnLogs = historicalTurnLogs != null
                ? historicalTurnLogs
                : turnLogMapper.selectListBySessionKey(sessionKey);
        AgentSessionStatsRespVO beforeStats = computeSessionStats(
                userId, session, turnLogs, modelConfig, false);

        Optional<AgentState> stateOpt = dbAgentStateStore.loadAgentState(userId, sessionKey);
        if (stateOpt.isEmpty() || CollUtil.isEmpty(stateOpt.get().getContext())) {
            return notCompacted(session, beforeStats, "当前会话尚无可压缩的上下文消息。");
        }

        AgentState state = stateOpt.get();
        List<Msg> originalContext = state.getContext();
        int contextWindow = agentModelFactory.resolveContextWindow(modelConfig);
        CompactionBudget budget = calculateCompactionBudget(contextWindow, systemPrompt);
        int contextTokens = TokenCounterUtil.calculateToken(originalContext);
        int messageTrigger = agentProperties.getCompactionTriggerMessages();
        boolean tokenTriggered = contextTokens >= budget.softTriggerTokens();
        boolean messageTriggered = messageTrigger > 0 && originalContext.size() >= messageTrigger;
        if (!tokenTriggered && !messageTriggered) {
            return notCompacted(session, beforeStats, "当前上下文未达到用户轮次边界压缩阈值。");
        }
        if (countUserMessages(originalContext) <= 1) {
            return notCompacted(session, beforeStats, "当前活跃对话轮次较短，暂无可压缩的历史消息。");
        }

        int keepMessages = resolveKeepMessages(originalContext, 1);
        Optional<List<Msg>> compactedOpt = runNativeCompaction(
                compactionModel, runtimeContext, originalContext, keepMessages, sessionKey, contextWindow);
        if (!hasEffectiveCompaction(originalContext, compactedOpt)) {
            return notCompacted(session, beforeStats, "当前上下文压缩未产生有效摘要。");
        }

        List<Msg> compactedMsgs = compactedOpt.get();
        AgentState updatedState = copyAgentState(state)
                .summary(extractSummaryFromMessages(compactedMsgs))
                .context(compactedMsgs)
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
                .compactedMessages(Math.max(1, countNonSummaryMessages(originalContext)
                        - countNonSummaryMessages(compactedMsgs)))
                .beforeTokens(beforeStats.getUsedTokens())
                .afterTokens(afterStats.getUsedTokens())
                .session(toSessionVO(latest, false))
                .stats(afterStats)
                .build();
    }

    public CompactionBudget calculateCompactionBudget(int configuredContextWindow, String systemPrompt) {
        int contextWindow = Math.max(4096, configuredContextWindow);
        int systemPromptTokens = estimateTokensFromChars(StrUtil.nullToEmpty(systemPrompt).length());
        int toolSchemaTokens = Math.max(0, agentProperties.getCompactionToolSchemaBudget());
        int safetyReserveTokens = Math.min(
                Math.max(0, agentProperties.getCompactionReserved()),
                Math.max(512, contextWindow / 4));
        int fixedOverheadTokens = systemPromptTokens + toolSchemaTokens;
        int effectiveContextTokens = Math.max(
                1024, contextWindow - fixedOverheadTokens - safetyReserveTokens);
        int dynamicSoftTrigger = Math.max(
                512, (int) Math.floor(effectiveContextTokens * clampRatio(
                        agentProperties.getCompactionTriggerRatio(), 0.50d, 0.85d)));
        int configuredTrigger = agentProperties.getCompactionTriggerTokens();
        int softTriggerTokens = configuredTrigger > 0
                ? Math.min(dynamicSoftTrigger, configuredTrigger)
                : dynamicSoftTrigger;
        double emergencyRatio = clampRatio(
                agentProperties.getCompactionEmergencyTriggerRatio(), 0.85d, 0.98d);
        int hardTriggerTokens = Math.min(
                effectiveContextTokens,
                Math.max(softTriggerTokens, (int) Math.floor(effectiveContextTokens * emergencyRatio)));
        int keepTokens = resolveDynamicKeepTokens(effectiveContextTokens);
        return new CompactionBudget(
                contextWindow,
                systemPromptTokens,
                toolSchemaTokens,
                safetyReserveTokens,
                fixedOverheadTokens,
                effectiveContextTokens,
                softTriggerTokens,
                hardTriggerTokens,
                keepTokens);
    }

    private CompactionConfig buildCompactionConfig(
            Model compactionModel,
            CompactionBudget budget,
            int triggerTokens,
            int triggerMessages,
            int keepTokens) {
        CompactionConfig.PruneConfig pruneConfig = CompactionConfig.PruneConfig.builder()
                .protectTokens(Math.max(1024, Math.min(8192, budget.effectiveContextTokens() / 5)))
                .minimumTokens(Math.max(512, Math.min(2048, budget.effectiveContextTokens() / 16)))
                .maxOutputChars(Math.max(400, agentProperties.getCompactionPruneMaxOutputChars()))
                .build();
        return CompactionConfig.builder()
                .triggerTokens(triggerTokens)
                .triggerMessages(triggerMessages)
                .keepTokens(keepTokens)
                .keepMessages(agentProperties.getCompactionKeepMessages())
                .keepTokensMin(Math.max(512, Math.min(2048, keepTokens)))
                .keepTokensMax(Math.max(1024, Math.min(
                        agentProperties.getCompactionKeepTokensMax(), budget.effectiveContextTokens())))
                .keepTokensRatio(agentProperties.getCompactionKeepTokensRatio())
                .reserved(budget.fixedOverheadTokens() + budget.safetyReserveTokens())
                .summaryPrompt(ERP_COMPACTION_SUMMARY_PROMPT)
                .flushBeforeCompact(false)
                .offloadBeforeCompact(false)
                .prune(pruneConfig)
                .model(compactionModel)
                .build();
    }

    public AgentSessionCompactRespVO compactSession(Long userId, AgentSessionCompactReqVO reqVO) {
        return compactSession(userId, reqVO, this::runNativeCompaction);
    }

    public AgentSessionCompactRespVO compactSession(
            Long userId,
            AgentSessionCompactReqVO reqVO,
            NativeCompactionExecutor nativeExecutor) {
        String sessionKey = reqVO.getSessionKey().trim();
        String runKey = runRegistry.buildRunKey(userId, sessionKey);
        ReentrantLock lifecycleLock = runRegistry.lifecycleLock(runKey);
        ActiveRun compactRun;
        lifecycleLock.lock();
        try {
            requireOwnedSession(userId, sessionKey);
            compactRun = ActiveRun.forCompaction(userId, sessionKey);
            if (!runRegistry.tryRegister(runKey, compactRun)) {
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
            Optional<List<Msg>> compactedOpt = nativeExecutor.execute(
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

            AgentState updatedState = copyAgentState(state)
                    .sessionId(StrUtil.blankToDefault(state.getSessionId(), sessionKey))
                    .userId(StrUtil.blankToDefault(state.getUserId(), String.valueOf(userId)))
                    .summary(newSummary)
                    .context(compactedMsgs)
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
            runRegistry.remove(runKey, compactRun);
        }
    }

    protected Optional<List<Msg>> runNativeCompaction(
            Model model,
            RuntimeContext runtimeContext,
            List<Msg> context,
            int keepMessages,
            String sessionKey,
            int contextWindow) {
        CompactionBudget budget = calculateCompactionBudget(
                contextWindow, promptBuilder.buildSystemPrompt(null));
        CompactionConfig.PruneConfig pruneConfig = CompactionConfig.PruneConfig.builder()
                .protectTokens(Math.max(1024, Math.min(8192, budget.effectiveContextTokens() / 5)))
                .minimumTokens(Math.max(512, Math.min(2048, budget.effectiveContextTokens() / 16)))
                .maxOutputChars(Math.max(400, agentProperties.getCompactionPruneMaxOutputChars()))
                .build();
        CompactionConfig manualConfig = CompactionConfig.builder()
                .triggerTokens(1)
                .triggerMessages(1)
                .keepTokens(0)
                .keepMessages(Math.max(0, keepMessages))
                .reserved(budget.fixedOverheadTokens() + budget.safetyReserveTokens())
                .summaryPrompt(ERP_COMPACTION_SUMMARY_PROMPT)
                .flushBeforeCompact(false)
                .offloadBeforeCompact(false)
                .prune(pruneConfig)
                .model(model)
                .build();
        ConversationCompactor compactor = new ConversationCompactor(model, null);
        return compactor.compactIfNeeded(runtimeContext, context, manualConfig, sessionKey, "erp-assistant")
                .block(Duration.ofSeconds(120));
    }

    public AgentSessionStatsRespVO computeSessionStats(
            Long userId,
            ErpAgentSessionDO session,
            List<ErpAgentTurnLogDO> turnLogs,
            ErpAiModelConfigDO modelConfig) {
        return computeSessionStats(userId, session, turnLogs, modelConfig,
                runRegistry.isSessionRunning(userId, session.getSessionKey()));
    }

    public AgentSessionStatsRespVO computeSessionStats(
            Long userId,
            ErpAgentSessionDO session,
            List<ErpAgentTurnLogDO> turnLogs,
            ErpAiModelConfigDO providedModelConfig,
            boolean running) {
        ErpAiModelConfigDO modelConfig = providedModelConfig != null
                ? providedModelConfig
                : resolveActiveModelConfigQuietly();
        int contextWindow = agentModelFactory.resolveContextWindow(modelConfig);
        String systemPrompt = promptBuilder.buildSystemPrompt(session.getProjectId());
        CompactionBudget budget = calculateCompactionBudget(contextWindow, systemPrompt);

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
                }
            }
            contextTokens = estimateTokensFromChars(turnChars);
        }

        int estTokens = budget.fixedOverheadTokens() + contextTokens;
        int usedTokens = estTokens;
        int lastPromptTokens = session.getLastPromptTokens() != null ? session.getLastPromptTokens() : 0;
        long lastUsageTurnId = session.getLastUsageTurnId() != null ? session.getLastUsageTurnId() : 0L;
        if (lastPromptTokens > 0 && lastUsageTurnId > compactedBeforeTurnId) {
            int trailingChars = 0;
            for (ErpAgentTurnLogDO row : turnLogs) {
                long rowId = row.getId() != null ? row.getId() : 0L;
                if (rowId > lastUsageTurnId) {
                    trailingChars += StrUtil.nullToEmpty(row.getContentText()).length();
                }
            }
            usedTokens = Math.max(estTokens, lastPromptTokens + estimateTokensFromChars(trailingChars));
        }

        double usagePct = Math.round(
                Math.min(100.0d, (usedTokens * 100.0d) / Math.max(1, contextWindow)) * 10.0d) / 10.0d;
        int totalSoftThresholdTokens = budget.fixedOverheadTokens() + budget.softTriggerTokens();
        int autoThresholdPct = Math.max(1, Math.min(100, (int) Math.round(
                totalSoftThresholdTokens * 100.0d / Math.max(1, contextWindow))));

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
                .autoThresholdPct(autoThresholdPct)
                .running(running)
                .build();
    }

    public long resolveCompactedBeforeTurnId(List<ErpAgentTurnLogDO> turnLogs, List<Msg> context) {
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

    public static AgentSessionRespVO toSessionVO(ErpAgentSessionDO entity, boolean running) {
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

    private int estimateTokensFromChars(int charCount) {
        if (charCount <= 0) {
            return 0;
        }
        return Math.max(1, (int) Math.ceil(charCount / 2.2d));
    }

    private AgentSessionCompactRespVO notCompacted(
            ErpAgentSessionDO session,
            AgentSessionStatsRespVO stats,
            String reason) {
        return AgentSessionCompactRespVO.builder()
                .compacted(false)
                .reason(reason)
                .compactedMessages(0)
                .beforeTokens(stats.getUsedTokens())
                .afterTokens(stats.getUsedTokens())
                .session(toSessionVO(session, false))
                .stats(stats)
                .build();
    }

    private AgentState.Builder copyAgentState(AgentState state) {
        return AgentState.builder()
                .sessionId(state.getSessionId())
                .userId(state.getUserId())
                .summary(state.getSummary())
                .context(state.getContext())
                .replyId(state.getReplyId())
                .curIter(state.getCurIter())
                .shutdownInterrupted(state.isShutdownInterrupted())
                .permissionContext(state.getPermissionContext())
                .toolContext(state.getToolContext())
                .tasksContext(state.getTasksContext())
                .planModeContext(state.getPlanModeContext());
    }

    private int resolveDynamicKeepTokens(int effectiveContextTokens) {
        int configured = agentProperties.getCompactionKeepTokens();
        if (configured > 0) {
            return Math.min(configured, Math.max(0, effectiveContextTokens / 3));
        }
        int ratioTokens = (int) Math.floor(effectiveContextTokens * clampRatio(
                agentProperties.getCompactionKeepTokensRatio(), 0.10d, 0.50d));
        return Math.min(
                agentProperties.getCompactionKeepTokensMax(),
                Math.max(512, ratioTokens));
    }

    private double clampRatio(double value, double min, double max) {
        if (Double.isNaN(value)) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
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

}
