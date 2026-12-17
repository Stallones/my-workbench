package cn.iocoder.yudao.module.mcp.framework.provider;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.mcp.enums.AiModelProviderEnum;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * AI 模型供应商端点归一化、超时与本地回环检测共享规则
 */
public final class AiProviderEndpointConfig {

    public static final String HEADER_SOURCE_FILENAME = "X-ERP-Source-Filename";

    private AiProviderEndpointConfig() {
    }

    public static AiModelProviderEnum resolveProvider(String providerCode) {
        AiModelProviderEnum parsed = AiModelProviderEnum.of(providerCode);
        return parsed != null ? parsed : AiModelProviderEnum.OPENAI_COMPAT;
    }

    public static String stripTrailingSlash(String rawBaseUrl) {
        return StrUtil.removeSuffix(StrUtil.blankToDefault(rawBaseUrl, "").trim(), "/");
    }

    public static String normalizeBaseUrl(String rawBaseUrl) {
        String url = stripTrailingSlash(rawBaseUrl);
        if (url.endsWith("/chat/completions")) {
            url = StrUtil.removeSuffix(url, "/chat/completions");
        }
        return url;
    }

    public static int resolveTimeoutSeconds(Integer configured, int defaultSeconds, int maxSeconds) {
        if (configured != null && configured > 0) {
            return Math.min(configured, maxSeconds);
        }
        return defaultSeconds;
    }

    public static BigDecimal resolveTemperature(BigDecimal configured, BigDecimal defaultTemp) {
        return configured != null ? configured : defaultTemp;
    }

    public static boolean isLoopbackUrl(String rawUrl) {
        if (StrUtil.isBlank(rawUrl)) {
            return false;
        }
        try {
            String host = URI.create(rawUrl.trim()).getHost();
            if (StrUtil.isBlank(host)) {
                return false;
            }
            String lower = host.toLowerCase(Locale.ROOT);
            return "127.0.0.1".equals(lower)
                    || "localhost".equals(lower)
                    || "::1".equals(lower)
                    || "[::1]".equals(lower);
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    public static String encodeSourceFilename(String filename) {
        return URLEncoder.encode(filename, StandardCharsets.UTF_8);
    }

}
