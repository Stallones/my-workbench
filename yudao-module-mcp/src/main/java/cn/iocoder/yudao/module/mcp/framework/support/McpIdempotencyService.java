package cn.iocoder.yudao.module.mcp.framework.support;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Optional;

/**
 * MCP 工具调用幂等防重服务（Redis TTL 24 小时）
 */
@Service
@RequiredArgsConstructor
public class McpIdempotencyService {

    private static final String KEY_PREFIX = "erp:mcp:idem:";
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
        McpAuditContext.setIdempotencyKey(idempotencyKey, true);
        return Optional.ofNullable(JsonUtils.parseObject(cached, McpToolResult.class));
    }

    public void cacheResult(String toolName, String idempotencyKey, McpToolResult result) {
        if (StrUtil.isBlank(toolName) || StrUtil.isBlank(idempotencyKey) || result == null) {
            return;
        }
        McpAuditContext.setIdempotencyKey(idempotencyKey, false);
        stringRedisTemplate.opsForValue().set(
                buildKey(toolName, idempotencyKey),
                JsonUtils.toJsonString(result),
                DEFAULT_TTL);
    }

    private String buildKey(String toolName, String idempotencyKey) {
        return KEY_PREFIX + toolName.trim() + ":" + idempotencyKey.trim();
    }

}
