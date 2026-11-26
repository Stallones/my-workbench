package cn.iocoder.yudao.module.mcp.framework.support;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.AI_CRYPTO_FAILED;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.AI_CRYPTO_KEY_MISSING;

/**
 * AI 模型密钥加解密与脱敏服务（AES-256-GCM）
 */
@Service
@RequiredArgsConstructor
public class ModelCryptoService {

    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int IV_LENGTH_BYTES = 12;
    private static final int TAG_LENGTH_BITS = 128;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final McpServerProperties properties;

    /**
     * 使用 AES-256-GCM 加密明文 API Key；若未配置 AI_CRYPTO_KEY 直接拦截抛异常
     */
    public String encrypt(String rawApiKey) {
        if (StrUtil.isBlank(rawApiKey)) {
            return "";
        }
        SecretKey key = deriveAes256Key();
        try {
            byte[] iv = new byte[IV_LENGTH_BYTES];
            SECURE_RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            byte[] cipherBytes = cipher.doFinal(rawApiKey.trim().getBytes(StandardCharsets.UTF_8));
            ByteBuffer buffer = ByteBuffer.allocate(iv.length + cipherBytes.length);
            buffer.put(iv);
            buffer.put(cipherBytes);
            return Base64.getEncoder().encodeToString(buffer.array());
        } catch (Exception ex) {
            throw exception(AI_CRYPTO_FAILED);
        }
    }

    /**
     * 解密密文 API Key
     */
    public String decrypt(String encryptedApiKey) {
        if (StrUtil.isBlank(encryptedApiKey)) {
            return "";
        }
        SecretKey key = deriveAes256Key();
        try {
            byte[] allBytes = Base64.getDecoder().decode(encryptedApiKey.trim());
            if (allBytes.length <= IV_LENGTH_BYTES) {
                throw exception(AI_CRYPTO_FAILED);
            }
            byte[] iv = new byte[IV_LENGTH_BYTES];
            byte[] cipherBytes = new byte[allBytes.length - IV_LENGTH_BYTES];
            System.arraycopy(allBytes, 0, iv, 0, IV_LENGTH_BYTES);
            System.arraycopy(allBytes, IV_LENGTH_BYTES, cipherBytes, 0, cipherBytes.length);
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            return new String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            throw exception(AI_CRYPTO_FAILED);
        }
    }

    /**
     * 脱敏展示密钥，例如 sk-****1234
     */
    public String maskKey(String rawApiKey) {
        if (StrUtil.isBlank(rawApiKey)) {
            return "";
        }
        String trimmed = rawApiKey.trim();
        int len = trimmed.length();
        if (len <= 4) {
            return "****";
        }
        if (len <= 8) {
            return "****" + trimmed.substring(len - 2);
        }
        int prefixLen = trimmed.startsWith("sk-") ? 3 : 4;
        return trimmed.substring(0, prefixLen) + "****" + trimmed.substring(len - 4);
    }

    /**
     * 判断入参是否为空或仍为脱敏占位符
     */
    public boolean isMaskedOrBlank(String apiKey) {
        return StrUtil.isBlank(apiKey) || apiKey.contains("****");
    }

    private SecretKey deriveAes256Key() {
        String masterKey = properties.getCryptoKey();
        if (StrUtil.isBlank(masterKey)) {
            throw exception(AI_CRYPTO_KEY_MISSING);
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(masterKey.trim().getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(digest, "AES");
        } catch (Exception ex) {
            throw exception(AI_CRYPTO_FAILED);
        }
    }

}
