package cn.iocoder.yudao.module.agent.service.model;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.agent.framework.config.ErpAgentProperties;
import cn.iocoder.yudao.module.mcp.dal.dataobject.model.ErpAiModelConfigDO;
import cn.iocoder.yudao.module.mcp.enums.AiModelProviderEnum;
import cn.iocoder.yudao.module.mcp.framework.support.ModelCryptoService;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.transport.HttpTransportConfig;
import io.agentscope.core.model.transport.JdkHttpTransport;
import io.agentscope.extensions.model.anthropic.AnthropicChatModel;
import io.agentscope.extensions.model.gemini.GeminiChatModel;
import io.agentscope.extensions.model.ollama.OllamaChatModel;
import io.agentscope.extensions.model.ollama.options.OllamaOptions;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;

/**
 * 多供应商 AgentScope {@link Model} 工厂
 *
 * <p>复用 {@code erp_ai_model_config} 配置与 {@link ModelCryptoService} 密钥解密能力，
 * 并统一在兼容协议通道中使用 {@link JdkHttpTransport}，彻底规避 OkHttp 5.x 类路径冲突。
 */
@Component
@RequiredArgsConstructor
public class AgentModelFactory {

    private static final int MAX_TIMEOUT_SECONDS = 180;

    private final ModelCryptoService modelCryptoService;
    private final ErpAgentProperties properties;

    public Model buildModel(ErpAiModelConfigDO config, boolean stream, String primaryImageFilename) {
        String apiKey = StrUtil.isNotBlank(config.getApiKeyEncrypted())
                ? modelCryptoService.decrypt(config.getApiKeyEncrypted())
                : "";
        AiModelProviderEnum provider = AiModelProviderEnum.of(config.getProvider());
        if (provider == null) {
            provider = AiModelProviderEnum.OPENAI_COMPAT;
        }

        int timeoutSeconds = resolveTimeoutSeconds(config);
        double temperature = resolveTemperature(config);
        int contextWindow = resolveContextWindow(config);

        JdkHttpTransport transport = JdkHttpTransport.builder()
                .config(HttpTransportConfig.builder()
                        .connectTimeout(Duration.ofSeconds(Math.min(30, timeoutSeconds)))
                        .readTimeout(Duration.ofSeconds(timeoutSeconds))
                        .responseTimeout(Duration.ofSeconds(timeoutSeconds))
                        .build())
                .build();

        String normalizedBaseUrl = normalizeBaseUrl(config.getBaseUrl());
        GenerateOptions.Builder optionsBuilder = GenerateOptions.builder()
                .temperature(temperature);
        String effort = StrUtil.blankToDefault(config.getReasoningEffort(), "NONE").trim().toUpperCase(Locale.ROOT);
        if (!"NONE".equals(effort)) {
            optionsBuilder.reasoningEffort(effort.toLowerCase(Locale.ROOT));
            if (provider == AiModelProviderEnum.DEEPSEEK
                    && config.getModelId() != null
                    && !config.getModelId().toLowerCase(Locale.ROOT).contains("reasoner")) {
                optionsBuilder.additionalBodyParam("thinking", Map.of("type", "enabled"));
            }
        }
        if (StrUtil.isNotBlank(primaryImageFilename) && isLoopbackUrl(normalizedBaseUrl)) {
            optionsBuilder.additionalHeader("X-ERP-Source-Filename",
                    URLEncoder.encode(primaryImageFilename, StandardCharsets.UTF_8));
        }
        GenerateOptions generateOptions = optionsBuilder.build();

        return switch (provider) {
            case OPENAI_COMPAT, DEEPSEEK -> OpenAIChatModel.builder()
                    .apiKey(StrUtil.blankToDefault(apiKey, "sk-none"))
                    .baseUrl(normalizedBaseUrl)
                    .modelName(config.getModelId())
                    .stream(stream)
                    .httpTransport(transport)
                    .contextWindowSize(contextWindow)
                    .generateOptions(generateOptions)
                    .build();
            case OLLAMA -> OllamaChatModel.builder()
                    .baseUrl(normalizedBaseUrl)
                    .modelName(config.getModelId())
                    .stream(stream)
                    .httpTransport(transport)
                    .contextWindowSize(contextWindow)
                    .defaultOptions(OllamaOptions.builder().temperature(temperature).build())
                    .build();
            case ANTHROPIC -> AnthropicChatModel.builder()
                    .apiKey(apiKey)
                    .baseUrl(normalizedBaseUrl)
                    .modelName(config.getModelId())
                    .stream(stream)
                    .contextWindowSize(contextWindow)
                    .defaultOptions(generateOptions)
                    .build();
            case GEMINI -> GeminiChatModel.builder()
                    .apiKey(apiKey)
                    .baseUrl(normalizedBaseUrl)
                    .modelName(config.getModelId())
                    .streamEnabled(stream)
                    .contextWindowSize(contextWindow)
                    .defaultOptions(generateOptions)
                    .build();
        };
    }

    private int resolveTimeoutSeconds(ErpAiModelConfigDO config) {
        if (config.getTimeoutSeconds() != null && config.getTimeoutSeconds() > 0) {
            return Math.min(config.getTimeoutSeconds(), MAX_TIMEOUT_SECONDS);
        }
        return 60;
    }

    private double resolveTemperature(ErpAiModelConfigDO config) {
        BigDecimal temp = config.getTemperature();
        return temp != null ? temp.doubleValue() : 0.10d;
    }

    public int resolveContextWindow(ErpAiModelConfigDO config) {
        Integer configured = config != null ? config.getContextWindow() : null;
        int window = configured != null && configured >= 1024 ? configured : properties.getContextWindowSize();
        return Math.max(4096, window);
    }

    private String normalizeBaseUrl(String rawUrl) {
        String trimmed = StrUtil.removeSuffix(StrUtil.blankToDefault(rawUrl, "").trim(), "/");
        if (trimmed.endsWith("/chat/completions")) {
            trimmed = StrUtil.removeSuffix(trimmed, "/chat/completions");
        }
        return trimmed;
    }

    public static boolean isLoopbackUrl(String url) {
        if (StrUtil.isBlank(url)) {
            return false;
        }
        try {
            String host = URI.create(url).getHost();
            return "127.0.0.1".equals(host) || "localhost".equalsIgnoreCase(host) || "::1".equals(host);
        } catch (Exception ignored) {
            return false;
        }
    }

}
