package cn.iocoder.yudao.module.agent.service.state;

import cn.iocoder.yudao.module.agent.dal.dataobject.session.ErpAgentSessionDO;
import cn.iocoder.yudao.module.agent.dal.mysql.session.ErpAgentSessionMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.message.*;
import io.agentscope.core.state.AgentState;
import io.agentscope.harness.agent.memory.compaction.ConversationCompactor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class DbAgentStateStoreTest {

    @Mock
    private ErpAgentSessionMapper sessionMapper;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Map<String, ErpAgentSessionDO> db = new ConcurrentHashMap<>();
    private final AtomicLong idSeq = new AtomicLong(1);
    private DbAgentStateStore store;

    @BeforeEach
    void setUp() {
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
        lenient().when(sessionMapper.deleteById(any(Long.class)))
                .thenAnswer(inv -> {
                    Long id = inv.getArgument(0);
                    db.values().removeIf(s -> Objects.equals(s.getId(), id));
                    return 1;
                });
        lenient().when(sessionMapper.selectListByUserId(any(Long.class), any(Integer.class)))
                .thenAnswer(inv -> {
                    Long uid = inv.getArgument(0);
                    return db.values().stream().filter(s -> Objects.equals(s.getUserId(), uid)).toList();
                });

        store = new DbAgentStateStore(sessionMapper, objectMapper);
    }

    private void insertSession(String sessionKey, Long userId) {
        db.put(sessionKey, ErpAgentSessionDO.builder()
                .id(idSeq.getAndIncrement())
                .sessionKey(sessionKey)
                .userId(userId)
                .title("测试会话")
                .stateJson("{}")
                .summaryText("")
                .compactedCount(0)
                .compactedBeforeTurnId(0L)
                .messageCount(0)
                .version(0L)
                .build());
    }

    @Test
    void shouldRoundTripAgentStateWithMessagesAndSummary() {
        insertSession("ag_test_1", 101L);
        Msg userMsg = Msg.builder()
                .role(MsgRole.USER)
                .content(List.of(
                        TextBlock.builder().text("查询今日打卡").build(),
                        ImageBlock.builder().source(Base64Source.builder().mediaType("image/png").data("AQID").build()).build()
                ))
                .build();
        Msg assistantMsg = Msg.builder().role(MsgRole.ASSISTANT).textContent("已查到 3 名候选人").build();

        AgentState state = AgentState.builder()
                .userId("101")
                .sessionId("ag_test_1")
                .summary("前序汇总：项目 2")
                .context(List.of(userMsg, assistantMsg))
                .build();

        store.save("101", "ag_test_1", "agent_state", state);

        assertTrue(store.exists("101", "ag_test_1"));
        assertFalse(store.exists("202", "ag_test_1"), "Other user must not access session");
        assertEquals(Set.of("ag_test_1"), store.listSessionIds("101"));

        ErpAgentSessionDO storedRow = db.get("ag_test_1");
        assertNotNull(storedRow);
        assertEquals("前序汇总：项目 2", storedRow.getSummaryText());
        assertEquals(2, storedRow.getMessageCount());

        Optional<AgentState> loadedOpt = store.get("101", "ag_test_1", "agent_state", AgentState.class);
        assertTrue(loadedOpt.isPresent());
        AgentState loaded = loadedOpt.get();
        assertEquals("前序汇总：项目 2", loaded.getSummary());
        assertEquals(2, loaded.getContext().size());
        assertEquals("已查到 3 名候选人", loaded.getContext().get(1).getTextContent());

        store.delete("101", "ag_test_1");
        assertFalse(store.exists("101", "ag_test_1"));
    }

    @Test
    void shouldExtractCompactionSummaryFromContextSummaryMessage() {
        insertSession("ag_cmp_1", 101L);
        Msg summaryMsg = Msg.builder()
                .name(ConversationCompactor.SUMMARY_MSG_NAME)
                .role(MsgRole.USER)
                .textContent("已完成镇江项目前期口径确认，保留待审核入库单 PO-2026-01")
                .build();
        Msg recentUser = Msg.builder()
                .role(MsgRole.USER)
                .textContent("继续查今天打卡")
                .build();

        AgentState state = AgentState.builder()
                .userId("101")
                .sessionId("ag_cmp_1")
                .summary("")
                .context(List.of(summaryMsg, recentUser))
                .build();

        store.save("101", "ag_cmp_1", "agent_state", state);

        ErpAgentSessionDO storedRow = db.get("ag_cmp_1");
        assertNotNull(storedRow);
        assertEquals("已完成镇江项目前期口径确认，保留待审核入库单 PO-2026-01", storedRow.getSummaryText());
        assertEquals(1, storedRow.getCompactedCount());
        assertNotNull(storedRow.getLastCompactedTime());
        assertEquals(2, storedRow.getMessageCount());
    }

    @Test
    void shouldStripHistoricalThinkingWhilePreservingBusinessBlocks() {
        insertSession("ag_strip_thinking", 101L);
        ToolUseBlock toolUse = ToolUseBlock.builder()
                .id("call-purchase-1")
                .name("erp_write")
                .input(Map.of("resource", "PURCHASE_ORDER", "idempotencyKey", "idem-1"))
                .build();
        ToolResultBlock toolResult = ToolResultBlock.of(
                "call-purchase-1",
                "erp_write",
                TextBlock.builder().text("{\"orderId\":88,\"orderNo\":\"PO-88\"}").build());
        Msg historicalAssistant = Msg.builder()
                .role(MsgRole.ASSISTANT)
                .content(List.of(
                        ThinkingBlock.builder().thinking("内部推演：核对供应商与单价").build(),
                        TextBlock.builder().text("已创建待审核采购订单 PO-88").build(),
                        toolUse))
                .build();
        Msg toolMessage = Msg.builder().role(MsgRole.TOOL).content(toolResult).build();
        Msg onlyThinking = Msg.builder()
                .role(MsgRole.ASSISTANT)
                .content(ThinkingBlock.builder().thinking("仅存在于历史上下文中的旧思考").build())
                .build();
        String auditThinkingText = "内部推演：核对供应商与单价";

        store.saveAgentState(101L, "ag_strip_thinking", AgentState.builder()
                .userId("101")
                .sessionId("ag_strip_thinking")
                .context(List.of(historicalAssistant, toolMessage, onlyThinking))
                .build());

        int removed = store.stripHistoricalThinkingForNextTurn(101L, "ag_strip_thinking");

        assertEquals(2, removed);
        assertEquals(0, store.stripHistoricalThinkingForNextTurn(101L, "ag_strip_thinking"),
                "重复剥离必须幂等");
        AgentState sanitized = store.loadAgentState(101L, "ag_strip_thinking").orElseThrow();
        assertEquals(2, sanitized.getContext().size(),
                "只含 ThinkingBlock 的历史消息应整体移除");
        assertTrue(sanitized.getContext().stream()
                .noneMatch(msg -> msg.hasContentBlocks(ThinkingBlock.class)));
        Msg retainedAssistant = sanitized.getContext().get(0);
        assertEquals("已创建待审核采购订单 PO-88", retainedAssistant.getTextContent());
        assertEquals("call-purchase-1",
                retainedAssistant.getContentBlocks(ToolUseBlock.class).get(0).getId());
        Msg retainedTool = sanitized.getContext().get(1);
        ToolResultBlock retainedResult =
                retainedTool.getContentBlocks(ToolResultBlock.class).get(0);
        assertEquals("{\"orderId\":88,\"orderNo\":\"PO-88\"}",
                ((TextBlock) retainedResult.getOutput().get(0)).getText());
        assertEquals(auditThinkingText, "内部推演：核对供应商与单价",
                "审计 thinking_text 不受上下文剥离影响");
    }

    @Test
    void lateSaveAfterDeleteShouldNotRecreateSession() {
        insertSession("ag_deleted_1", 101L);
        store.save("101", "ag_deleted_1", "agent_state", AgentState.builder()
                .userId("101")
                .sessionId("ag_deleted_1")
                .summary("删除前摘要")
                .context(List.of(Msg.builder().role(MsgRole.USER).textContent("历史消息").build()))
                .build());

        store.delete("101", "ag_deleted_1");
        assertFalse(store.exists("101", "ag_deleted_1"));

        store.save("101", "ag_deleted_1", "agent_state", AgentState.builder()
                .userId("101")
                .sessionId("ag_deleted_1")
                .summary("迟到写入")
                .context(List.of(Msg.builder().role(MsgRole.USER).textContent("不应复活").build()))
                .build());
        store.save("101", "ag_deleted_1", "agent_state_list", List.of(AgentState.builder()
                .userId("101")
                .sessionId("ag_deleted_1")
                .summary("迟到列表写入")
                .context(List.of(Msg.builder().role(MsgRole.USER).textContent("也不应复活").build()))
                .build()));

        assertFalse(db.containsKey("ag_deleted_1"), "迟到的状态写入不得重建已删除会话");
        assertFalse(store.exists("101", "ag_deleted_1"));
    }

}
