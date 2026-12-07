package cn.iocoder.yudao.module.mcp.framework.support;

import cn.hutool.core.util.StrUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.util.Optional;

/**
 * MCP 工具调用幂等防重服务（Redis TTL 24 小时，ISO 日期序列化）
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class McpIdempotencyService {

    private static final String KEY_PREFIX = "erp:mcp:idem:v2:";
    private static final Duration DEFAULT_TTL = Duration.ofHours(24);

    private final StringRedisTemplate stringRedisTemplate;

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
            McpAuditContext.setIdempotencyKey(idempotencyKey, true);
            hit.setStatus(McpToolResult.STATUS_IDEMPOTENT_HIT);
            hit.setTraceId(null);
            hit.setServerDate(LocalDate.now().toString());
            if (hit.getBizRef() != null) {
                hit.getBizRef().setBizNo(hit.getBizRef().getBizNo());
            }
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

}
