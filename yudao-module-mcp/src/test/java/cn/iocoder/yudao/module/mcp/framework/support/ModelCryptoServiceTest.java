package cn.iocoder.yudao.module.mcp.framework.support;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ModelCryptoServiceTest {

    @Test
    void encryptAndDecrypt_roundTripSuccess() {
        McpServerProperties props = new McpServerProperties();
        props.setCryptoKey("test-master-secret-key-2026");
        ModelCryptoService service = new ModelCryptoService(props);

        String raw = "sk-proj-abc123xyz7890";
        String enc1 = service.encrypt(raw);
        String enc2 = service.encrypt(raw);

        assertThat(enc1).isNotBlank().isNotEqualTo(raw);
        assertThat(enc2).isNotEqualTo(enc1); // 随机 IV
        assertThat(service.decrypt(enc1)).isEqualTo(raw);
        assertThat(service.decrypt(enc2)).isEqualTo(raw);
    }

    @Test
    void maskKey_andPlaceholderDetection() {
        ModelCryptoService service = new ModelCryptoService(new McpServerProperties());

        assertThat(service.maskKey("sk-1234567890abcd")).isEqualTo("sk-****abcd");
        assertThat(service.maskKey("aikey-12345678")).isEqualTo("aike****5678");
        assertThat(service.maskKey("123456")).isEqualTo("****56");
        assertThat(service.maskKey("abcd")).isEqualTo("****");
        assertThat(service.maskKey("  ")).isEmpty();

        assertThat(service.isMaskedOrBlank(null)).isTrue();
        assertThat(service.isMaskedOrBlank("   ")).isTrue();
        assertThat(service.isMaskedOrBlank("sk-****abcd")).isTrue();
        assertThat(service.isMaskedOrBlank("sk-real-key-999")).isFalse();
    }

    @Test
    void encrypt_whenMasterKeyMissing_throwsCryptoKeyMissing() {
        McpServerProperties props = new McpServerProperties();
        props.setCryptoKey("");
        ModelCryptoService service = new ModelCryptoService(props);

        assertThatThrownBy(() -> service.encrypt("sk-123456789"))
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo(McpErrorCodeConstants.AI_CRYPTO_KEY_MISSING.getCode());
    }

}
