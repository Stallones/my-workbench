package cn.iocoder.yudao.module.mcp.framework.provider;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.mcp.dal.dataobject.model.ErpAiModelConfigDO;
import cn.iocoder.yudao.module.mcp.enums.AiModelProviderEnum;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Anthropic Claude 原生协议适配器
 */
public class AnthropicProtocolAdapter implements AiProviderProtocolAdapter {

    private static final int DEFAULT_MAX_TOKENS = 2048;
    private static final String ANTHROPIC_VERSION = "2023-06-01";

    @Override
    public Set<AiModelProviderEnum> supportedProviders() {
        return Set.of(AiModelProviderEnum.ANTHROPIC);
    }

    @Override
    public String buildChatUrl(ErpAiModelConfigDO config, String apiKey) {
        String baseUrl = AiProviderEndpointConfig.stripTrailingSlash(config.getBaseUrl());
        return baseUrl.endsWith("/messages") ? baseUrl : baseUrl + "/v1/messages";
    }

    @Override
    public Map<String, String> buildHeaders(String apiKey) {
        return Map.of(
                "x-api-key", StrUtil.nullToEmpty(apiKey),
                "anthropic-version", ANTHROPIC_VERSION
        );
    }

    @Override
    public Map<String, Object> buildRequestBody(AiProviderRequest request) {
        String promptText = AiProviderProtocolAdapter.resolvePromptText(request.messages());
        Object content;
        if (CollUtil.isNotEmpty(request.images())) {
            List<Map<String, Object>> parts = new ArrayList<>();
            for (AiImageAttachment img : request.images()) {
                parts.add(Map.of(
                        "type", "image",
                        "source", Map.of(
                                "type", "base64",
                                "media_type", img.mimeType(),
                                "data", img.base64()
                        )
                ));
            }
            parts.add(Map.of("type", "text", "text", promptText));
            content = parts;
        } else {
            content = promptText;
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", request.config().getModelId());
        body.put("max_tokens", request.maxTokens() != null ? request.maxTokens() : DEFAULT_MAX_TOKENS);
        if (request.temperatureOverride() == null || request.temperatureOverride().signum() != 0 || request.maxTokens() == null) {
            body.put("temperature", AiProviderProtocolAdapter.resolveTemperature(request));
        }
        body.put("messages", List.of(Map.of("role", "user", "content", content)));
        return body;
    }

    @Override
    public AiProviderResponse parseResponse(String rawResponse, ObjectMapper objectMapper) throws IOException {
        JsonNode root = objectMapper.readTree(rawResponse);
        String text = AiProviderProtocolAdapter.extractTextParts(root.path("content"));
        return new AiProviderResponse(text, Collections.emptyList(), rawResponse);
    }

}
