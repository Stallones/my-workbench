package cn.iocoder.yudao.module.mcp.framework.provider;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.mcp.dal.dataobject.model.ErpAiModelConfigDO;
import cn.iocoder.yudao.module.mcp.enums.AiModelProviderEnum;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpHeaders;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * OpenAI 兼容协议与 DeepSeek 协议适配器
 */
public class OpenAiCompatProtocolAdapter implements AiProviderProtocolAdapter {

    @Override
    public Set<AiModelProviderEnum> supportedProviders() {
        return Set.of(AiModelProviderEnum.OPENAI_COMPAT, AiModelProviderEnum.DEEPSEEK);
    }

    @Override
    public String buildChatUrl(ErpAiModelConfigDO config, String apiKey) {
        String baseUrl = AiProviderEndpointConfig.stripTrailingSlash(config.getBaseUrl());
        return baseUrl.endsWith("/chat/completions") ? baseUrl : baseUrl + "/chat/completions";
    }

    @Override
    public Map<String, String> buildHeaders(String apiKey) {
        if (StrUtil.isBlank(apiKey)) {
            return Collections.emptyMap();
        }
        return Map.of(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey);
    }

    @Override
    public Map<String, Object> buildRequestBody(AiProviderRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", request.config().getModelId());
        body.put("temperature", AiProviderProtocolAdapter.resolveTemperature(request));
        if (request.maxTokens() != null) {
            body.put("max_tokens", request.maxTokens());
        }
        body.put("messages", buildMessages(request));
        if (CollUtil.isNotEmpty(request.tools())) {
            body.put("tools", request.tools());
        }
        return body;
    }

    private List<Map<String, Object>> buildMessages(AiProviderRequest request) {
        if (CollUtil.isEmpty(request.images())) {
            return request.messages();
        }
        String promptText = AiProviderProtocolAdapter.resolvePromptText(request.messages());
        List<Map<String, Object>> parts = new ArrayList<>();
        parts.add(Map.of("type", "text", "text", promptText));
        for (AiImageAttachment img : request.images()) {
            parts.add(Map.of(
                    "type", "image_url",
                    "image_url", Map.of("url", "data:" + img.mimeType() + ";base64," + img.base64())
            ));
        }
        return List.of(Map.of("role", "user", "content", parts));
    }

    @Override
    public AiProviderResponse parseResponse(String rawResponse, ObjectMapper objectMapper) throws IOException {
        JsonNode root = objectMapper.readTree(rawResponse);
        JsonNode choices = root.path("choices");
        if (!choices.isArray() || choices.isEmpty()) {
            return new AiProviderResponse(null, Collections.emptyList(), rawResponse);
        }
        JsonNode messageNode = choices.get(0).path("message");
        JsonNode contentNode = messageNode.path("content");
        String content = null;
        if (contentNode.isTextual()) {
            content = contentNode.asText();
        } else if (contentNode.isArray()) {
            content = AiProviderProtocolAdapter.extractTextParts(contentNode);
        }

        List<Map<String, Object>> toolCalls = Collections.emptyList();
        JsonNode tcNode = messageNode.path("tool_calls");
        if (tcNode.isArray() && !tcNode.isEmpty()) {
            toolCalls = objectMapper.convertValue(tcNode, new TypeReference<>() {});
        }
        return new AiProviderResponse(content, toolCalls, rawResponse);
    }

}
