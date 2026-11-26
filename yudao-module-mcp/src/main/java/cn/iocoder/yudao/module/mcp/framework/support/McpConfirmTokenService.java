package cn.iocoder.yudao.module.mcp.framework.support;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.MCP_CONFIRM_FINGERPRINT_MISMATCH;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.MCP_CONFIRM_TOKEN_INVALID;

/**
 * MCP 两阶段人机确认令牌服务（Redis TTL 10 分钟，单次消费 + SHA-256 指纹防篡改）
 */
@Service
@RequiredArgsConstructor
public class McpConfirmTokenService {

    private static final String KEY_PREFIX = "erp:mcp:confirm:";
    private static final Duration DEFAULT_TTL = Duration.ofMinutes(10);

    private final StringRedisTemplate stringRedisTemplate;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ConfirmPayload {
        private String action;
        private String fingerprint;
        private Map<String, Object> data;
        private Long userId;
        private LocalDateTime createTime;
    }

    /**
     * 签发确认令牌
     */
    public String issue(String action, String fingerprint, Map<String, Object> data) {
        String token = "tk_" + IdUtil.fastSimpleUUID().substring(0, 16);
        ConfirmPayload payload = ConfirmPayload.builder()
                .action(action)
                .fingerprint(fingerprint)
                .data(data)
                .userId(SecurityFrameworkUtils.getLoginUserId())
                .createTime(LocalDateTime.now())
                .build();
        stringRedisTemplate.opsForValue().set(
                KEY_PREFIX + token,
                JsonUtils.toJsonString(payload),
                DEFAULT_TTL);
        return token;
    }

    /**
     * 仅校验令牌与指纹（不消费）
     */
    public ConfirmPayload peek(String token) {
        if (StrUtil.isBlank(token)) {
            throw exception(MCP_CONFIRM_TOKEN_INVALID);
        }
        String raw = stringRedisTemplate.opsForValue().get(KEY_PREFIX + token.trim());
        if (StrUtil.isBlank(raw)) {
            throw exception(MCP_CONFIRM_TOKEN_INVALID);
        }
        return JsonUtils.parseObject(raw, ConfirmPayload.class);
    }

    /**
     * 校验动作与指纹并单次消费（先原子取出再删）
     */
    public ConfirmPayload verifyAndConsume(String token, String expectedAction, String currentFingerprint) {
        if (StrUtil.isBlank(token)) {
            throw exception(MCP_CONFIRM_TOKEN_INVALID);
        }
        String raw = stringRedisTemplate.opsForValue().getAndDelete(KEY_PREFIX + token.trim());
        if (StrUtil.isBlank(raw)) {
            throw exception(MCP_CONFIRM_TOKEN_INVALID);
        }
        ConfirmPayload payload = JsonUtils.parseObject(raw, ConfirmPayload.class);
        if (payload == null) {
            throw exception(MCP_CONFIRM_TOKEN_INVALID);
        }
        if (StrUtil.isNotBlank(expectedAction) && !Objects.equals(expectedAction, payload.getAction())) {
            throw exception(MCP_CONFIRM_TOKEN_INVALID);
        }
        if (!Objects.equals(currentFingerprint, payload.getFingerprint())) {
            throw exception(MCP_CONFIRM_FINGERPRINT_MISMATCH);
        }
        return payload;
    }

    /**
     * 计算标准 JSON 的 SHA-256 指纹
     */
    public String sha256Hex(Object canonicalData) {
        String json = canonicalData instanceof String s ? s : JsonUtils.toJsonString(canonicalData);
        return DigestUtil.sha256Hex(json);
    }

}
