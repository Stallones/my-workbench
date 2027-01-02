package cn.iocoder.yudao.module.erp.construction.framework.mybatis;

import cn.hutool.core.lang.Assert;
import cn.hutool.crypto.SecureUtil;
import cn.hutool.crypto.symmetric.AES;
import cn.hutool.extra.spring.SpringUtil;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

import java.nio.charset.StandardCharsets;
import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.regex.Pattern;

/**
 * ERP 敏感字段统一加解密 TypeHandler（复用系统 mybatis-plus.encryptor.password 密钥）
 *
 * - 写入统一输出 {@code ENC:v1:<AES-Base64>}，防止重复加密；
 * - 读取兼容：
 *   1) 新版 {@code ENC:v1:} 前缀密文；
 *   2) 旧版 {@code EncryptTypeHandler} 无前缀 AES-Base64 密文；
 *   3) 迁移回填前的历史明文（原样返回）。
 */
public class ErpEncryptTypeHandler extends BaseTypeHandler<String> {

    public static final String CIPHER_PREFIX = "ENC:v1:";

    private static final String ENCRYPTOR_PROPERTY_NAME = "mybatis-plus.encryptor.password";

    private static final Pattern LEGACY_BASE64_CHARS = Pattern.compile("^[A-Za-z0-9+/=]+$");
    private static final Pattern HAS_NON_DIGIT_BASE64_CHAR = Pattern.compile(".*[A-Za-z+/=].*");

    private static volatile AES aes;

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, String parameter, JdbcType jdbcType) throws SQLException {
        ps.setString(i, encrypt(parameter));
    }

    @Override
    public String getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return decrypt(rs.getString(columnName));
    }

    @Override
    public String getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return decrypt(rs.getString(columnIndex));
    }

    @Override
    public String getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return decrypt(cs.getString(columnIndex));
    }

    public static boolean isEncryptedWithPrefix(String value) {
        return value != null && value.startsWith(CIPHER_PREFIX);
    }

    public static String encrypt(String rawValue) {
        if (rawValue == null || rawValue.isEmpty()) {
            return rawValue;
        }
        if (isEncryptedWithPrefix(rawValue)) {
            return rawValue;
        }
        return CIPHER_PREFIX + getEncryptor().encryptBase64(rawValue);
    }

    public static String decrypt(String value) {
        if (value == null || value.isEmpty()) {
            return value;
        }
        if (isEncryptedWithPrefix(value)) {
            return getEncryptor().decryptStr(value.substring(CIPHER_PREFIX.length()));
        }
        if (looksLikeLegacyBase64Ciphertext(value)) {
            try {
                return getEncryptor().decryptStr(value);
            } catch (Exception ignored) {
                // 非合法旧版密文，按历史明文原样返回
            }
        }
        return value;
    }

    private static boolean looksLikeLegacyBase64Ciphertext(String value) {
        return value.length() >= 24
                && value.length() % 4 == 0
                && LEGACY_BASE64_CHARS.matcher(value).matches()
                && HAS_NON_DIGIT_BASE64_CHAR.matcher(value).matches();
    }

    private static AES getEncryptor() {
        AES current = aes;
        if (current != null) {
            return current;
        }
        synchronized (ErpEncryptTypeHandler.class) {
            if (aes == null) {
                String password = SpringUtil.getProperty(ENCRYPTOR_PROPERTY_NAME);
                Assert.notEmpty(password, "配置项({}) 不能为空", ENCRYPTOR_PROPERTY_NAME);
                aes = SecureUtil.aes(password.getBytes(StandardCharsets.UTF_8));
            }
            return aes;
        }
    }

    /** 仅供单元测试注入加密密钥 */
    public static void setEncryptorForTest(String password) {
        Assert.notEmpty(password, "测试密钥不能为空");
        aes = SecureUtil.aes(password.getBytes(StandardCharsets.UTF_8));
    }

    /** 仅供单元测试清理加密实例 */
    public static void resetEncryptorForTest() {
        aes = null;
    }

}
