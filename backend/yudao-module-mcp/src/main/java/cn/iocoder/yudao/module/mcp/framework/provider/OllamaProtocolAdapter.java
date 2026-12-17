package cn.iocoder.yudao.module.mcp.framework.provider;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.module.mcp.dal.dataobject.model.ErpAiModelConfigDO;
import cn.iocoder.yudao.module.mcp.enums.AiModelProviderEnum;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 本地 Ollama /api/chat 协议适配器
 */
public class OllamaProtocolAdapter implements AiProviderProtocolAdapter {

    @Override
    public Set<AiModelProviderEnum> supportedProviders() {
        return Set.of(AiModelProviderEnum.OLLAMA);
    }

    @Override
    public String buildChatUrl(ErpAiModelConfigDO config, String apiKey) {
        String baseUrl = AiProviderEndpointConfig.stripTrailingSlash(config.getBaseUrl());
        return baseUrl.endsWith("/api/chat") ? baseUrl : baseUrl + "/api/chat";
    }

    @Override
    public Map<String, String> buildHeaders(String apiKey) {
        return Collections.emptyMap();
    }

    @Override
    public Map<String, Object> buildRequestBody(AiProviderRequest request) {
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("role", "user");
        message.put("content", AiProviderProtocolAdapter.resolvePromptText(request.messages()));
        if (CollUtil.isNotEmpty(request.images())) {
            message.put("images", request.images().stream().map(AiImageAttachment::base64).toList());
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", request.config().getModelId());
        body.put("stream", false);
        if (request.temperatureOverride() == null || request.temperatureOverride().signum() != 0 || request.maxTokens() == null) {
            body.put("options", Map.of("temperature", AiProviderProtocolAdapter.resolveTemperature(request)));
        }
        body.put("messages", List.of(message));
        return body;
    }

    @Override
    public AiProviderResponse parseResponse(String rawResponse, ObjectMapper objectMapper) throws IOException {
        JsonNode root = objectMapper.readTree(rawResponse);
        JsonNode content = root.path("message").path("content");
        if (content.isTextual()) {
            return new AiProviderResponse(content.asText(), Collections.emptyList(), rawResponse);
        }
        JsonNode fallback = root.path("response");
        return new AiProviderResponse(fallback.isTextual() ? fallback.asText() : "", Collections.emptyList(), rawResponse);
    }

}
