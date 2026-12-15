package cn.iocoder.yudao.module.mcp.framework.support;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.*;

/**
 * MCP 工具调用幂等防重服务（内部兼容缓存 24 小时；外部写操作原子占位 7 天）
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class McpIdempotencyService {

    private static final String KEY_PREFIX = "erp:mcp:idem:v2:";
    private static final String RESERVATION_KEY_PREFIX = "erp:mcp:idem:v3:";
    private static final Duration DEFAULT_TTL = Duration.ofHours(24);
    private static final Duration RESERVATION_TTL = Duration.ofDays(7);
    private static final String RESERVATION_PENDING = "P";
    private static final String RESERVATION_COMPLETED = "C";

    private final StringRedisTemplate stringRedisTemplate;

    /**
     * 原子占用幂等键并绑定调用者与请求指纹。
     *
     * <p>先查完成结果，再通过 SETNX 抢占。处理中重复请求直接拒绝，不执行业务；
     * 同键不同请求指纹直接冲突，避免静默返回旧结果。
     */
    public ReservationClaim claimReservation(String toolName, String idempotencyKey, String fingerprint) {
        String normalizedKey = StrUtil.trimToNull(idempotencyKey);
        if (StrUtil.isBlank(toolName) || normalizedKey == null) {
            throw exception(MCP_IDEMPOTENCY_KEY_REQUIRED);
        }
        if (StrUtil.length(normalizedKey) > 128
                || normalizedKey.chars().anyMatch(Character::isISOControl)) {
            throw exception(MCP_IDEMPOTENCY_KEY_INVALID);
        }
        if (StrUtil.length(fingerprint) != 64) {
            throw exception(MCP_IDEMPOTENCY_STATE_INVALID);
        }
        McpAuditContext.setIdempotencyKey(normalizedKey, false);
        String resultKey = buildReservationKey(toolName, normalizedKey) + ":result";
        String lockKey = buildReservationKey(toolName, normalizedKey);

        String completed = stringRedisTemplate.opsForValue().get(resultKey);
        if (StrUtil.isNotBlank(completed)) {
            McpToolResult cached = readCompletedResult(completed, fingerprint);
            if (cached != null) {
                McpAuditContext.setIdempotencyKey(normalizedKey, true);
                return ReservationClaim.completed(asIdempotentHit(cached, normalizedKey));
            }
        }

        String token = UUID.randomUUID().toString();
        String pendingValue = RESERVATION_PENDING + "|" + fingerprint + "|" + token;
        Boolean acquired = stringRedisTemplate.opsForValue()
                .setIfAbsent(lockKey, pendingValue, RESERVATION_TTL);
        if (Boolean.TRUE.equals(acquired)) {
            return ReservationClaim.acquired(token);
        }

        String pending = stringRedisTemplate.opsForValue().get(lockKey);
        if (StrUtil.isBlank(pending)) {
            // 锁恰好在 SETNX 与 GET 之间过期：重新确认完成结果，禁止直接执行。
            completed = stringRedisTemplate.opsForValue().get(resultKey);
            if (StrUtil.isNotBlank(completed)) {
                McpToolResult cached = readCompletedResult(completed, fingerprint);
                if (cached != null) {
                McpAuditContext.setIdempotencyKey(normalizedKey, true);
                return ReservationClaim.completed(asIdempotentHit(cached, normalizedKey));
                }
            }
            throw exception(MCP_IDEMPOTENCY_STATE_INVALID);
        }

        String[] parts = pending.split("\\|", 3);
        if (parts.length < 2 || !RESERVATION_PENDING.equals(parts[0])) {
            throw exception(MCP_IDEMPOTENCY_STATE_INVALID);
        }
        if (!parts[1].equals(fingerprint)) {
            throw exception(MCP_IDEMPOTENCY_KEY_CONFLICT);
        }
        throw exception(MCP_IDEMPOTENCY_IN_PROGRESS);
    }

    /**
     * 仅在原占位仍属于当前请求时保存完成结果；任何失败都保持占位，禁止自动重放写操作。
     */
    public void completeReservation(String toolName, String idempotencyKey, String fingerprint,
                                    String reservationToken, McpToolResult result) {
        if (StrUtil.isBlank(toolName) || StrUtil.isBlank(idempotencyKey)
                || StrUtil.isBlank(reservationToken) || result == null) {
            throw exception(MCP_IDEMPOTENCY_STATE_INVALID);
        }
        String lockKey = buildReservationKey(toolName, idempotencyKey);
        String expectedPending = RESERVATION_PENDING + "|" + fingerprint + "|" + reservationToken;
        String current = stringRedisTemplate.opsForValue().get(lockKey);
        if (!expectedPending.equals(current)) {
            throw exception(MCP_IDEMPOTENCY_STATE_INVALID);
        }

        McpAuditContext.setIdempotencyKey(idempotencyKey, false);
        String completedValue = RESERVATION_COMPLETED + "|" + fingerprint + "|"
                + McpIsoJsonSupport.toJson(result);
        stringRedisTemplate.opsForValue().set(
                lockKey + ":result", completedValue, RESERVATION_TTL);
    }

    /**
     * 仅在业务明确未产生写入（如预校验失败、无可写动作）时释放占位，允许修正参数后复用同一幂等键。
     * 仅在占位仍属于当前请求时删除，避免误删并发请求的占位。
     */
    public void releaseReservation(String toolName, String idempotencyKey, String fingerprint,
                                   String reservationToken) {
        if (StrUtil.isBlank(toolName) || StrUtil.isBlank(idempotencyKey)
                || StrUtil.isBlank(reservationToken)) {
            return;
        }
        String lockKey = buildReservationKey(toolName, idempotencyKey);
        String expectedPending = RESERVATION_PENDING + "|" + fingerprint + "|" + reservationToken;
        String current = stringRedisTemplate.opsForValue().get(lockKey);
        if (expectedPending.equals(current)) {
            stringRedisTemplate.delete(lockKey);
        }
    }

    private McpToolResult readCompletedResult(String raw, String fingerprint) {
        int fingerprintEnd = raw.indexOf('|', 2);
        if (!raw.startsWith(RESERVATION_COMPLETED + "|") || fingerprintEnd < 0) {
            throw exception(MCP_IDEMPOTENCY_STATE_INVALID);
        }
        if (!raw.substring(2, fingerprintEnd).equals(fingerprint)) {
            throw exception(MCP_IDEMPOTENCY_KEY_CONFLICT);
        }
        String json = raw.substring(fingerprintEnd + 1);
        try {
            McpToolResult hit = McpIsoJsonSupport.getMapper().readValue(json, McpToolResult.class);
            if (hit == null) {
                throw new IllegalArgumentException("幂等缓存结果为空");
            }
            return hit;
        } catch (Exception ex) {
            log.error("[McpIdempotency][幂等完成结果损坏，拒绝重放风险请求]", ex);
            throw exception(MCP_IDEMPOTENCY_STATE_INVALID);
        }
    }

    public Optional<McpToolResult> getCachedResult(String toolName, String idempotencyKey) {
        if (StrUtil.isBlank(toolName) || StrUtil.isBlank(idempotencyKey)) {
            return Optional.empty();
        }
        String cached = stringRedisTemplate.opsForValue().get(buildKey(toolName, idempotencyKey));
        if (StrUtil.isBlank(cached)) {
            return Optional.empty();
        }
        try {
            McpToolResult hit = McpIsoJsonSupport.getMapper().readValue(cached, McpToolResult.class);
            if (hit == null) {
                return Optional.empty();
            }
            hit = asIdempotentHit(hit, idempotencyKey);
            return Optional.of(hit);
        } catch (Exception ex) {
            log.warn("[McpIdempotency][反序列化幂等缓存失败, key={}]", idempotencyKey, ex);
            return Optional.empty();
        }
    }

    public void cacheResult(String toolName, String idempotencyKey, McpToolResult result) {
        if (StrUtil.isBlank(toolName) || StrUtil.isBlank(idempotencyKey) || result == null) {
            return;
        }
        McpAuditContext.setIdempotencyKey(idempotencyKey, false);
        stringRedisTemplate.opsForValue().set(
                buildKey(toolName, idempotencyKey),
                McpIsoJsonSupport.toJson(result),
                DEFAULT_TTL);
    }

    private String buildKey(String toolName, String idempotencyKey) {
        return KEY_PREFIX + toolName.trim() + ":" + idempotencyKey.trim();
    }

    private McpToolResult asIdempotentHit(McpToolResult hit, String idempotencyKey) {
        hit.setStatus(McpToolResult.STATUS_IDEMPOTENT_HIT);
        hit.setTraceId(null);
        hit.setServerDate(LocalDate.now().toString());
        if (hit.getBizRef() != null) {
            hit.getBizRef().setBizNo(hit.getBizRef().getBizNo());
        }
        McpAuditContext.setIdempotencyKey(idempotencyKey, true);
        return hit;
    }

    private String buildReservationKey(String toolName, String idempotencyKey) {
        Long callerId = SecurityFrameworkUtils.getLoginUserId();
        String caller = callerId == null ? "anonymous" : String.valueOf(callerId);
        return RESERVATION_KEY_PREFIX + sha256(toolName.trim()) + ":" + caller + ":"
                + sha256(idempotencyKey.trim());
    }

    public static String requestFingerprint(String value) {
        return sha256(StrUtil.nullToEmpty(value));
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("JVM 不支持 SHA-256", ex);
        }
    }

    public record ReservationClaim(McpToolResult cachedResult, String reservationToken) {

        public static ReservationClaim acquired(String token) {
            return new ReservationClaim(null, token);
        }

        public static ReservationClaim completed(McpToolResult result) {
            return new ReservationClaim(result, null);
        }

        public boolean hit() {
            return cachedResult != null;
        }
    }

}
