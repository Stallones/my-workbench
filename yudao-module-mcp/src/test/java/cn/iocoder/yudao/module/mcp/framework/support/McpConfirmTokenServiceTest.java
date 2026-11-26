package cn.iocoder.yudao.module.mcp.framework.support;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class McpConfirmTokenServiceTest {

    @Mock
    private StringRedisTemplate stringRedisTemplate;
    @Mock
    private ValueOperations<String, String> valueOperations;

    private final Map<String, String> store = new ConcurrentHashMap<>();
    private McpConfirmTokenService confirmTokenService;

    @BeforeEach
    void setUp() {
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        doAnswer(inv -> {
            store.put(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(valueOperations).set(anyString(), anyString(), any(Duration.class));
        when(valueOperations.getAndDelete(anyString())).thenAnswer(inv -> store.remove(inv.<String>getArgument(0)));
        confirmTokenService = new McpConfirmTokenService(stringRedisTemplate);
    }

    @Test
    void issueAndConsumeOnce_successAndRejectsReplay() {
        String fingerprint = confirmTokenService.sha256Hex(Map.of("inId", 1088L, "total", "1850.00"));
        String token = confirmTokenService.issue("PURCHASE_IN_COMMIT", fingerprint, Map.of("inId", 1088L));

        assertThat(token).startsWith("tk_");
        McpConfirmTokenService.ConfirmPayload payload =
                confirmTokenService.verifyAndConsume(token, "PURCHASE_IN_COMMIT", fingerprint);
        assertThat(payload.getData()).containsEntry("inId", 1088);

        // 单次消费后再次使用应拒绝
        assertThatThrownBy(() -> confirmTokenService.verifyAndConsume(token, "PURCHASE_IN_COMMIT", fingerprint))
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo(McpErrorCodeConstants.MCP_CONFIRM_TOKEN_INVALID.getCode());
    }

    @Test
    void verifyAndConsume_whenFingerprintTampered_throwsMismatch() {
        String origFp = confirmTokenService.sha256Hex(Map.of("inId", 1088L, "total", "1850.00"));
        String changedFp = confirmTokenService.sha256Hex(Map.of("inId", 1088L, "total", "1950.00"));
        String token = confirmTokenService.issue("PURCHASE_IN_COMMIT", origFp, Map.of("inId", 1088L));

        assertThatThrownBy(() -> confirmTokenService.verifyAndConsume(token, "PURCHASE_IN_COMMIT", changedFp))
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo(McpErrorCodeConstants.MCP_CONFIRM_FINGERPRINT_MISMATCH.getCode());
    }

}
