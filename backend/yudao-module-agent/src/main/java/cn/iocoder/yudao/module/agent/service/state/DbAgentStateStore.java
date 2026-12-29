package cn.iocoder.yudao.module.agent.service.state;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.agent.dal.dataobject.session.ErpAgentSessionDO;
import cn.iocoder.yudao.module.agent.dal.mysql.session.ErpAgentSessionMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.ThinkingBlock;
import io.agentscope.core.state.AgentState;
import io.agentscope.core.state.AgentStateStore;
import io.agentscope.core.state.State;
import io.agentscope.core.util.JsonCodec;
import io.agentscope.core.util.JsonUtils;
import io.agentscope.harness.agent.memory.compaction.ConversationCompactor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 基于 PostgreSQL {@code erp_agent_session.state_json} 的 AgentScope {@link AgentStateStore} 实现
 *
 * <p>复用 AgentScope 官方 {@link JsonUtils#getJsonCodec()} 进行 {@link State} 多态序列化与反序列化，
 * 并同步更新 {@code summary_text} 与 {@code message_count} 供管理端列表快速展示。
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class DbAgentStateStore implements AgentStateStore {

    private static final String NODE_ENTRIES = "entries";
    private static final String NODE_LISTS = "lists";

    private final ErpAgentSessionMapper sessionMapper;
    private final ObjectMapper objectMapper;

    private final ConcurrentHashMap<String, ReentrantLock> sessionLocks = new ConcurrentHashMap<>();

    @Override
    public void save(String userId, String sessionId, String key, State state) {
        if (StrUtil.isBlank(sessionId) || StrUtil.isBlank(key) || state == null) {
            return;
        }
        ReentrantLock lock = lockFor(sessionId);
        lock.lock();
        try {
            ErpAgentSessionDO session = sessionMapper.selectBySessionKey(sessionId);
            if (session == null) {
                log.warn("[save] 会话 {} 已不存在，跳过迟到的状态写入", sessionId);
                return;
            }
            ObjectNode root = parseStateRoot(session.getStateJson());
            ObjectNode entries = ensureObjectChild(root, NODE_ENTRIES);

            JsonNode valueNode = toStateJsonNode(state);
            entries.set(key, valueNode);

            applyAgentStateSummaryIfNeeded(session, state);
            session.setStateJson(root.toString());
            session.setLastActiveTime(LocalDateTime.now());
            session.setVersion(safeIncrementVersion(session.getVersion()));
            persistSession(session);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void save(String userId, String sessionId, String key, List<? extends State> states) {
        if (StrUtil.isBlank(sessionId) || StrUtil.isBlank(key) || states == null) {
            return;
        }
        ReentrantLock lock = lockFor(sessionId);
        lock.lock();
        try {
            ErpAgentSessionDO session = sessionMapper.selectBySessionKey(sessionId);
            if (session == null) {
                log.warn("[save] 会话 {} 已不存在，跳过迟到的状态写入", sessionId);
                return;
            }
            ObjectNode root = parseStateRoot(session.getStateJson());
            ObjectNode lists = ensureObjectChild(root, NODE_LISTS);

            ArrayNode arrayNode = objectMapper.createArrayNode();
            for (State item : states) {
                if (item != null) {
                    arrayNode.add(toStateJsonNode(item));
                }
            }
            lists.set(key, arrayNode);

            session.setStateJson(root.toString());
            session.setLastActiveTime(LocalDateTime.now());
            session.setVersion(safeIncrementVersion(session.getVersion()));
            persistSession(session);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public <T extends State> Optional<T> get(String userId, String sessionId, String key, Class<T> type) {
        if (StrUtil.isBlank(sessionId) || StrUtil.isBlank(key) || type == null) {
            return Optional.empty();
        }
        ReentrantLock lock = lockFor(sessionId);
        lock.lock();
        try {
            ErpAgentSessionDO session = sessionMapper.selectBySessionKey(sessionId);
            if (session == null || !matchesUser(session, userId)) {
                return Optional.empty();
            }
            ObjectNode root = parseStateRoot(session.getStateJson());
            JsonNode entries = root.path(NODE_ENTRIES);
            JsonNode entry = entries.get(key);
            if (entry == null || entry.isNull() || entry.isMissingNode()) {
                return Optional.empty();
            }
            T parsed = fromStateJsonNode(entry, type);
            return Optional.ofNullable(parsed);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public <T extends State> List<T> getList(String userId, String sessionId, String key, Class<T> type) {
        if (StrUtil.isBlank(sessionId) || StrUtil.isBlank(key) || type == null) {
            return Collections.emptyList();
        }
        ReentrantLock lock = lockFor(sessionId);
        lock.lock();
        try {
            ErpAgentSessionDO session = sessionMapper.selectBySessionKey(sessionId);
            if (session == null || !matchesUser(session, userId)) {
                return Collections.emptyList();
            }
            ObjectNode root = parseStateRoot(session.getStateJson());
            JsonNode arr = root.path(NODE_LISTS).get(key);
            if (arr == null || !arr.isArray() || arr.isEmpty()) {
                return Collections.emptyList();
            }
            List<T> result = new ArrayList<>(arr.size());
            for (JsonNode item : arr) {
                if (item != null && !item.isNull()) {
                    T parsed = fromStateJsonNode(item, type);
                    if (parsed != null) {
                        result.add(parsed);
                    }
                }
            }
            return result;
        } finally {
            lock.unlock();
        }
    }

    @Override
    public boolean exists(String userId, String sessionId) {
        if (StrUtil.isBlank(sessionId)) {
            return false;
        }
        ErpAgentSessionDO session = sessionMapper.selectBySessionKey(sessionId);
        return session != null && matchesUser(session, userId);
    }

    @Override
    public void delete(String userId, String sessionId) {
        if (StrUtil.isBlank(sessionId)) {
            return;
        }
        ReentrantLock lock = lockFor(sessionId);
        lock.lock();
        try {
            ErpAgentSessionDO session = sessionMapper.selectBySessionKey(sessionId);
            if (session != null && matchesUser(session, userId)) {
                sessionMapper.deleteById(session.getId());
            }
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void delete(String userId, String sessionId, String key) {
        if (StrUtil.isBlank(sessionId) || StrUtil.isBlank(key)) {
            return;
        }
        ReentrantLock lock = lockFor(sessionId);
        lock.lock();
        try {
            ErpAgentSessionDO session = sessionMapper.selectBySessionKey(sessionId);
            if (session == null || !matchesUser(session, userId)) {
                return;
            }
            ObjectNode root = parseStateRoot(session.getStateJson());
            if (root.path(NODE_ENTRIES).isObject()) {
                ((ObjectNode) root.get(NODE_ENTRIES)).remove(key);
            }
            if (root.path(NODE_LISTS).isObject()) {
                ((ObjectNode) root.get(NODE_LISTS)).remove(key);
            }
            session.setStateJson(root.toString());
            session.setVersion(safeIncrementVersion(session.getVersion()));
            sessionMapper.updateById(session);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public Set<String> listSessionIds(String userId) {
        Long uid = parseUserId(userId);
        if (uid == null) {
            return Collections.emptySet();
        }
        List<ErpAgentSessionDO> list = sessionMapper.selectListByUserId(uid, 200);
        Set<String> ids = new LinkedHashSet<>(list.size());
        for (ErpAgentSessionDO item : list) {
            if (StrUtil.isNotBlank(item.getSessionKey())) {
                ids.add(item.getSessionKey());
            }
        }
        return ids;
    }

    public Optional<AgentState> loadAgentState(Long userId, String sessionKey) {
        if (userId == null || StrUtil.isBlank(sessionKey)) {
            return Optional.empty();
        }
        return get(String.valueOf(userId), sessionKey, "agent_state", AgentState.class);
    }

    public void saveAgentState(Long userId, String sessionKey, AgentState state) {
        if (userId == null || StrUtil.isBlank(sessionKey) || state == null) {
            return;
        }
        save(String.valueOf(userId), sessionKey, "agent_state", state);
    }

    /**
     * 在一轮对话完成、下一轮尚未开始时剥离历史 ThinkingBlock。
     * 完整思考文本由 erp_agent_turn_log.thinking_text 留存，这里仅清理会跨轮回灌给模型的上下文。
     */
    public int stripHistoricalThinkingForNextTurn(Long userId, String sessionKey) {
        if (userId == null || StrUtil.isBlank(sessionKey)) {
            return 0;
        }
        Optional<AgentState> stateOpt = loadAgentState(userId, sessionKey);
        if (stateOpt.isEmpty() || stateOpt.get().getContext() == null
                || stateOpt.get().getContext().isEmpty()) {
            return 0;
        }
        AgentState state = stateOpt.get();
        List<Msg> sanitized = new ArrayList<>(state.getContext().size());
        int removedBlocks = 0;
        for (Msg msg : state.getContext()) {
            if (msg == null || !msg.hasContentBlocks(ThinkingBlock.class)) {
                sanitized.add(msg);
                continue;
            }
            List<ContentBlock> retained = new ArrayList<>();
            for (ContentBlock block : msg.getContent()) {
                if (block instanceof ThinkingBlock) {
                    removedBlocks++;
                } else if (block != null) {
                    retained.add(block);
                }
            }
            if (!retained.isEmpty()) {
                sanitized.add(msg.withContent(retained));
            }
        }
        if (removedBlocks == 0) {
            return 0;
        }

        AgentState updatedState = AgentState.builder()
                .sessionId(state.getSessionId())
                .userId(state.getUserId())
                .summary(state.getSummary())
                .context(sanitized)
                .replyId(state.getReplyId())
                .curIter(state.getCurIter())
                .shutdownInterrupted(state.isShutdownInterrupted())
                .permissionContext(state.getPermissionContext())
                .toolContext(state.getToolContext())
                .tasksContext(state.getTasksContext())
                .planModeContext(state.getPlanModeContext())
                .build();
        saveAgentState(userId, sessionKey, updatedState);
        return removedBlocks;
    }

    private ReentrantLock lockFor(String sessionId) {
        return sessionLocks.computeIfAbsent(sessionId, k -> new ReentrantLock());
    }

    private void persistSession(ErpAgentSessionDO session) {
        sessionMapper.updateById(session);
    }

    private void applyAgentStateSummaryIfNeeded(ErpAgentSessionDO session, State state) {
        if (state instanceof AgentState agentState) {
            String extracted = extractCompactionSummary(agentState);
            String previous = StrUtil.nullToEmpty(session.getSummaryText());
            if (StrUtil.isNotBlank(extracted) && !Objects.equals(previous, extracted)) {
                int curCount = session.getCompactedCount() != null ? session.getCompactedCount() : 0;
                session.setCompactedCount(curCount + 1);
                session.setLastCompactedTime(LocalDateTime.now());
            }
            session.setSummaryText(extracted);
            session.setMessageCount(agentState.getContext() != null ? agentState.getContext().size() : 0);
        }
    }

    public static String extractCompactionSummary(AgentState agentState) {
        if (agentState == null) {
            return "";
        }
        if (StrUtil.isNotBlank(agentState.getSummary())) {
            return unwrapSummaryTags(agentState.getSummary());
        }
        List<Msg> context = agentState.getContext();
        if (context == null || context.isEmpty()) {
            return "";
        }
        for (int i = context.size() - 1; i >= 0; i--) {
            Msg msg = context.get(i);
            if (msg != null && ConversationCompactor.SUMMARY_MSG_NAME.equals(msg.getName())) {
                String text = unwrapSummaryTags(msg.getTextContent());
                if (StrUtil.isNotBlank(text)) {
                    return text;
                }
            }
        }
        return "";
    }

    public static String unwrapSummaryTags(String raw) {
        String text = StrUtil.nullToEmpty(raw).trim();
        if (text.isEmpty()) {
            return "";
        }
        int start = text.indexOf("<summary>");
        int end = text.lastIndexOf("</summary>");
        if (start >= 0 && end > start) {
            return text.substring(start + "<summary>".length(), end).trim();
        }
        return text;
    }

    private ObjectNode parseStateRoot(String stateJson) {
        if (StrUtil.isBlank(stateJson)) {
            return objectMapper.createObjectNode();
        }
        try {
            JsonNode tree = objectMapper.readTree(stateJson);
            return tree instanceof ObjectNode obj ? obj : objectMapper.createObjectNode();
        } catch (Exception ex) {
            log.warn("[DbAgentStateStore] state_json 解析异常，重建空状态: {}", ex.getMessage());
            return objectMapper.createObjectNode();
        }
    }

    private ObjectNode ensureObjectChild(ObjectNode parent, String fieldName) {
        JsonNode child = parent.get(fieldName);
        if (child instanceof ObjectNode obj) {
            return obj;
        }
        ObjectNode created = objectMapper.createObjectNode();
        parent.set(fieldName, created);
        return created;
    }

    private JsonNode toStateJsonNode(State state) {
        try {
            JsonCodec codec = JsonUtils.getJsonCodec();
            String json = codec.toJson(state);
            return objectMapper.readTree(json);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize AgentState entry: " + ex.getMessage(), ex);
        }
    }

    private <T extends State> T fromStateJsonNode(JsonNode node, Class<T> type) {
        try {
            String raw = objectMapper.writeValueAsString(node);
            return JsonUtils.getJsonCodec().fromJson(raw, type);
        } catch (Exception ex) {
            log.warn("[DbAgentStateStore] 反序列化状态失败 type={}: {}", type.getSimpleName(), ex.getMessage());
            return null;
        }
    }

    private boolean matchesUser(ErpAgentSessionDO session, String userId) {
        if (StrUtil.isBlank(userId)) {
            return true;
        }
        Long parsedUid = parseUserId(userId);
        return parsedUid == null || Objects.equals(parsedUid, session.getUserId());
    }

    private Long parseUserId(String userId) {
        if (StrUtil.isBlank(userId)) {
            return null;
        }
        try {
            return Long.parseLong(userId.trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private long safeIncrementVersion(Long current) {
        return current != null ? current + 1L : 1L;
    }

}
