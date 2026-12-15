package cn.iocoder.yudao.module.mcp.framework.support;

import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerRespVO;
import com.fasterxml.jackson.databind.JsonNode;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.MCP_IDEMPOTENCY_IN_PROGRESS;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.MCP_IDEMPOTENCY_KEY_INVALID;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.MCP_IDEMPOTENCY_KEY_CONFLICT;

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
        lenient().when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class)))
                .thenAnswer(inv -> store.putIfAbsent(
                        inv.getArgument(0, String.class), inv.getArgument(1, String.class)) == null);
        lenient().when(stringRedisTemplate.delete(anyString()))
                .thenAnswer(inv -> store.remove(inv.getArgument(0, String.class)) != null);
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

    @Test
    void reservation_sameFingerprint_returnsCompletedResultWithoutReexecution() {
        String fingerprint = McpIdempotencyService.requestFingerprint("reimburse-100");
        McpIdempotencyService.ReservationClaim claim =
                idempotencyService.claimReservation("erp_write", "idem-fin-1", fingerprint);
        assertThat(claim.hit()).isFalse();
        assertThat(claim.reservationToken()).isNotBlank();

        McpToolResult result = McpToolResult.ok("已创建报销草稿",
                new McpToolResult.BizRef("REIMBURSE", 88L, "BX001"), Map.of("id", 88L));
        idempotencyService.completeReservation("erp_write", "idem-fin-1", fingerprint,
                claim.reservationToken(), result);

        McpAuditContext.clear();
        McpIdempotencyService.ReservationClaim replay =
                idempotencyService.claimReservation("erp_write", "idem-fin-1", fingerprint);
        assertThat(replay.hit()).isTrue();
        assertThat(replay.reservationToken()).isNull();
        assertThat(replay.cachedResult().getStatus()).isEqualTo(McpToolResult.STATUS_IDEMPOTENT_HIT);
        assertThat(replay.cachedResult().getBizRef().getBizId()).isEqualTo(88L);
    }

    @Test
    void reservation_sameKeyDifferentFingerprint_throwsConflict() {
        String first = McpIdempotencyService.requestFingerprint("payload-a");
        String second = McpIdempotencyService.requestFingerprint("payload-b");
        idempotencyService.claimReservation("erp_write", "idem-fin-2", first);

        assertThatThrownBy(() -> idempotencyService.claimReservation(
                "erp_write", "idem-fin-2", second))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MCP_IDEMPOTENCY_KEY_CONFLICT.getCode());
    }

    @Test
    void reservation_keyLongerThanAuditColumn_rejectedBeforeWrite() {
        String fingerprint = McpIdempotencyService.requestFingerprint("payload-a");

        assertThatThrownBy(() -> idempotencyService.claimReservation(
                "erp_write", "x".repeat(129), fingerprint))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MCP_IDEMPOTENCY_KEY_INVALID.getCode());
        assertThat(store).isEmpty();
    }

    @Test
    void reservation_controlCharacterInKey_rejectedBeforeAuditWrite() {
        String fingerprint = McpIdempotencyService.requestFingerprint("payload-a");

        assertThatThrownBy(() -> idempotencyService.claimReservation(
                "erp_write", "idem\u0000-fin", fingerprint))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MCP_IDEMPOTENCY_KEY_INVALID.getCode());
        assertThat(store).isEmpty();
    }

    @Test
    void reservation_completedRequestWithDifferentFingerprint_throwsConflict() {
        String first = McpIdempotencyService.requestFingerprint("payload-a");
        String second = McpIdempotencyService.requestFingerprint("payload-b");
        McpIdempotencyService.ReservationClaim claim =
                idempotencyService.claimReservation("erp_write", "idem-fin-5", first);
        idempotencyService.completeReservation("erp_write", "idem-fin-5", first,
                claim.reservationToken(), McpToolResult.ok("已完成", Map.of("id", 1L)));

        assertThatThrownBy(() -> idempotencyService.claimReservation(
                "erp_write", "idem-fin-5", second))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MCP_IDEMPOTENCY_KEY_CONFLICT.getCode());
    }

    @Test
    void reservation_sameKeyWhileProcessing_rejectsConcurrentRequest() {
        String fingerprint = McpIdempotencyService.requestFingerprint("payload-a");
        idempotencyService.claimReservation("erp_write", "idem-fin-3", fingerprint);

        assertThatThrownBy(() -> idempotencyService.claimReservation(
                "erp_write", "idem-fin-3", fingerprint))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MCP_IDEMPOTENCY_IN_PROGRESS.getCode());
    }

    @Test
    void reservation_releasedAfterNonWriteAllowsRetryWithSameKey() {
        String fingerprint = McpIdempotencyService.requestFingerprint("payload-a");
        McpIdempotencyService.ReservationClaim first =
                idempotencyService.claimReservation("erp_write", "idem-fin-4", fingerprint);

        idempotencyService.releaseReservation("erp_write", "idem-fin-4", fingerprint,
                first.reservationToken());

        McpIdempotencyService.ReservationClaim retry =
                idempotencyService.claimReservation("erp_write", "idem-fin-4", fingerprint);
        assertThat(retry.hit()).isFalse();
        assertThat(retry.reservationToken()).isNotBlank().isNotEqualTo(first.reservationToken());
    }

}
