package cn.iocoder.yudao.module.mcp.framework.support;

import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerRespVO;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * 幂等缓存服务单元测试：ISO 日期序列化、IDEMPOTENT_HIT 状态与 bizNo 归一化
 */
@ExtendWith(MockitoExtension.class)
class McpIdempotencyServiceTest {

    @Mock
    private StringRedisTemplate stringRedisTemplate;
    @Mock
    private ValueOperations<String, String> valueOperations;

    private final Map<String, String> store = new HashMap<>();
    private McpIdempotencyService idempotencyService;

    @BeforeEach
    void setUp() {
        lenient().when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        lenient().when(valueOperations.get(anyString())).thenAnswer(inv -> store.get(inv.getArgument(0, String.class)));
        lenient().doAnswer(inv -> {
            store.put(inv.getArgument(0, String.class), inv.getArgument(1, String.class));
            return null;
        }).when(valueOperations).set(anyString(), anyString(), any(Duration.class));
        idempotencyService = new McpIdempotencyService(stringRedisTemplate);
    }

    @AfterEach
    void tearDown() {
        McpAuditContext.clear();
    }

    @Test
    void cacheAndGet_usesIsoDateFormatAndReturnsIdempotentHit() throws Exception {
        WorkerRespVO worker = new WorkerRespVO();
        worker.setId(37L);
        worker.setName("张三");
        worker.setEntryDate(LocalDate.of(2026, 11, 28));

        McpToolResult original = McpToolResult.ok(
                "已更新 WORKER：张三",
                new McpToolResult.BizRef("WORKER", 37L, "  "),
                worker);
        original.setTraceId("orig-trace-1");

        idempotencyService.cacheResult("erp_write", "probe-worker-37-noop", original);
        assertThat(store).hasSize(1);
        String rawJson = store.values().iterator().next();
        JsonNode storedNode = McpIsoJsonSupport.getMapper().readTree(rawJson);
        assertThat(storedNode.path("data").path("entryDate").asText()).isEqualTo("2026-11-28");
        assertThat(storedNode.path("data").path("entryDate").isArray()).isFalse();

        McpAuditContext.clear();
        Optional<McpToolResult> hitOpt = idempotencyService.getCachedResult("erp_write", "probe-worker-37-noop");
        assertThat(hitOpt).isPresent();
        McpToolResult hit = hitOpt.get();
        assertThat(hit.getStatus()).isEqualTo(McpToolResult.STATUS_IDEMPOTENT_HIT);
        assertThat(hit.getTraceId()).isNull();
        assertThat(hit.getServerDate()).isEqualTo(LocalDate.now().toString());
        assertThat(hit.getBizRef()).isNotNull();
        assertThat(hit.getBizRef().getBizId()).isEqualTo(37L);
        assertThat(hit.getBizRef().getBizNo()).isNull();
        assertThat(McpAuditContext.get().isIdempotentHit()).isTrue();

        String reserialized = McpIsoJsonSupport.toJson(hit);
        assertThat(reserialized).contains("\"entryDate\":\"2026-11-28\"");
    }

}
