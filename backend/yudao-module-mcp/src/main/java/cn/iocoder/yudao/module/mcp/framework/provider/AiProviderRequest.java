package cn.iocoder.yudao.module.mcp.framework.provider;

import cn.iocoder.yudao.module.mcp.dal.dataobject.model.ErpAiModelConfigDO;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 统一 AI 模型协议请求（探活 / 视觉识图 / 工具对话）
 */
public record AiProviderRequest(
        ErpAiModelConfigDO config,
        String apiKey,
        List<Map<String, Object>> messages,
        List<AiImageAttachment> images,
        List<Map<String, Object>> tools,
        Integer maxTokens,
        BigDecimal temperatureOverride,
        Integer timeoutSecondsOverride,
        int maxRetries,
        String sourceFilename
) {

    public static AiProviderRequest forProbe(ErpAiModelConfigDO config, String apiKey) {
        int timeoutSeconds = AiProviderEndpointConfig.resolveTimeoutSeconds(
                config != null ? config.getTimeoutSeconds() : null, 15, 30);
        return new AiProviderRequest(
                config,
                apiKey,
                List.of(Map.of("role", "user", "content", "ping")),
                Collections.emptyList(),
                Collections.emptyList(),
                5,
                BigDecimal.ZERO,
                timeoutSeconds,
                0,
                null
        );
    }

    public static AiProviderRequest forVision(
            ErpAiModelConfigDO config,
            String apiKey,
            String prompt,
            AiImageAttachment image,
            String sourceFilename) {
        int timeoutSeconds = AiProviderEndpointConfig.resolveTimeoutSeconds(
                config != null ? config.getTimeoutSeconds() : null, 60, 180);
        int retries = config != null && config.getMaxRetries() != null && config.getMaxRetries() > 0
                ? Math.min(config.getMaxRetries(), 3)
                : 0;
        return new AiProviderRequest(
                config,
                apiKey,
                List.of(Map.of("role", "user", "content", prompt)),
                image != null ? List.of(image) : Collections.emptyList(),
                Collections.emptyList(),
                null,
                null,
                timeoutSeconds,
                retries,
                sourceFilename
        );
    }

    public static AiProviderRequest forChat(
            ErpAiModelConfigDO config,
            String apiKey,
            List<Map<String, Object>> messages,
            List<Map<String, Object>> tools,
            String sourceFilename) {
        int timeoutSeconds = AiProviderEndpointConfig.resolveTimeoutSeconds(
                config != null ? config.getTimeoutSeconds() : null, 60, 180);
        return new AiProviderRequest(
                config,
                apiKey,
                messages != null ? messages : Collections.emptyList(),
                Collections.emptyList(),
                tools != null ? tools : Collections.emptyList(),
                null,
                null,
                timeoutSeconds,
                0,
                sourceFilename
        );
    }

}
