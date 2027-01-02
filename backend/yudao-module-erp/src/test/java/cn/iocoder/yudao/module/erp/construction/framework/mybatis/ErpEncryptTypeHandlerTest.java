package cn.iocoder.yudao.module.erp.construction.framework.mybatis;

import cn.hutool.crypto.SecureUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class ErpEncryptTypeHandlerTest {

    private static final String TEST_KEY = "XDV71a+xqStEA3WH";

    @BeforeEach
    void setUp() {
        ErpEncryptTypeHandler.setEncryptorForTest(TEST_KEY);
    }

    @AfterEach
    void tearDown() {
        ErpEncryptTypeHandler.resetEncryptorForTest();
    }

    @Test
    void encryptAndDecrypt_roundTripWithPrefix() {
        String plain = "6222021234567890";
        String cipher = ErpEncryptTypeHandler.encrypt(plain);

        assertThat(cipher).startsWith(ErpEncryptTypeHandler.CIPHER_PREFIX);
        assertThat(cipher).doesNotContain(plain);
        assertThat(ErpEncryptTypeHandler.isEncryptedWithPrefix(cipher)).isTrue();
        assertThat(ErpEncryptTypeHandler.decrypt(cipher)).isEqualTo(plain);
    }

    @Test
    void encrypt_alreadyPrefixedCiphertext_isIdempotent() {
        String cipher = ErpEncryptTypeHandler.encrypt("13800138000");
        assertThat(ErpEncryptTypeHandler.encrypt(cipher)).isEqualTo(cipher);
    }

    @Test
    void decrypt_legacyUnprefixedAesCiphertext_succeeds() {
        String plain = "420501234567890123";
        String legacyCipher = SecureUtil.aes(TEST_KEY.getBytes(StandardCharsets.UTF_8))
                .encryptBase64(plain);

        assertThat(legacyCipher).doesNotStartWith(ErpEncryptTypeHandler.CIPHER_PREFIX);
        assertThat(ErpEncryptTypeHandler.decrypt(legacyCipher)).isEqualTo(plain);
    }

    @Test
    void decrypt_legacyPlaintext_returnsAsIs() {
        assertThat(ErpEncryptTypeHandler.decrypt("13800138000")).isEqualTo("13800138000");
        assertThat(ErpEncryptTypeHandler.decrypt("6222021234567890")).isEqualTo("6222021234567890");
        assertThat(ErpEncryptTypeHandler.decrypt("0724-88889999")).isEqualTo("0724-88889999");
    }

    @Test
    void encryptAndDecrypt_nullAndEmpty_preserved() {
        assertThat(ErpEncryptTypeHandler.encrypt(null)).isNull();
        assertThat(ErpEncryptTypeHandler.encrypt("")).isEmpty();
        assertThat(ErpEncryptTypeHandler.decrypt(null)).isNull();
        assertThat(ErpEncryptTypeHandler.decrypt("")).isEmpty();
    }

}
