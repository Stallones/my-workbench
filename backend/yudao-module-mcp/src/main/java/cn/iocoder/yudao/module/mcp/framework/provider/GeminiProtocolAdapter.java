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
 * Google Gemini 原生协议适配器
 */
public class GeminiProtocolAdapter implements AiProviderProtocolAdapter {

    @Override
    public Set<AiModelProviderEnum> supportedProviders() {
        return Set.of(AiModelProviderEnum.GEMINI);
    }

    @Override
    public String buildChatUrl(ErpAiModelConfigDO config, String apiKey) {
        String baseUrl = AiProviderEndpointConfig.stripTrailingSlash(config.getBaseUrl());
        return baseUrl + "/models/" + config.getModelId() + ":generateContent?key=" + StrUtil.nullToEmpty(apiKey);
    }

    @Override
    public Map<String, String> buildHeaders(String apiKey) {
        return Collections.emptyMap();
    }

    @Override
    public Map<String, Object> buildRequestBody(AiProviderRequest request) {
        List<Map<String, Object>> parts = new ArrayList<>();
        parts.add(Map.of("text", AiProviderProtocolAdapter.resolvePromptText(request.messages())));
        if (CollUtil.isNotEmpty(request.images())) {
            for (AiImageAttachment img : request.images()) {
                parts.add(Map.of(
                        "inline_data", Map.of(
                                "mime_type", img.mimeType(),
                                "data", img.base64()
                        )
                ));
            }
        }
        Map<String, Object> generationConfig = new LinkedHashMap<>();
        generationConfig.put("temperature", AiProviderProtocolAdapter.resolveTemperature(request));
        if (request.maxTokens() != null) {
            generationConfig.put("maxOutputTokens", request.maxTokens());
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("contents", List.of(Map.of("parts", parts)));
        body.put("generationConfig", generationConfig);
        return body;
    }

    @Override
    public AiProviderResponse parseResponse(String rawResponse, ObjectMapper objectMapper) throws IOException {
        JsonNode root = objectMapper.readTree(rawResponse);
        JsonNode candidates = root.path("candidates");
        if (!candidates.isArray() || candidates.isEmpty()) {
            return new AiProviderResponse("", Collections.emptyList(), rawResponse);
        }
        JsonNode parts = candidates.get(0).path("content").path("parts");
        return new AiProviderResponse(AiProviderProtocolAdapter.extractTextParts(parts), Collections.emptyList(), rawResponse);
    }

}
