package cn.iocoder.yudao.module.mcp.framework.provider;

import cn.iocoder.yudao.module.mcp.dal.dataobject.model.ErpAiModelConfigDO;
import cn.iocoder.yudao.module.mcp.enums.AiModelProviderEnum;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 供应商协议适配器接缝：各自封装 URL、鉴权头、请求体拼装与响应解析
 */
public interface AiProviderProtocolAdapter {

    Set<AiModelProviderEnum> supportedProviders();

    String buildChatUrl(ErpAiModelConfigDO config, String apiKey);

    Map<String, String> buildHeaders(String apiKey);

    Map<String, Object> buildRequestBody(AiProviderRequest request);

    AiProviderResponse parseResponse(String rawResponse, ObjectMapper objectMapper) throws IOException;

    static BigDecimal resolveTemperature(AiProviderRequest request) {
        if (request.temperatureOverride() != null) {
            return request.temperatureOverride();
        }
        return AiProviderEndpointConfig.resolveTemperature(
                request.config() != null ? request.config().getTemperature() : null,
                new BigDecimal("0.10"));
    }

    static String resolvePromptText(List<Map<String, Object>> messages) {
        if (messages == null || messages.isEmpty()) {
            return "";
        }
        if (messages.size() == 1) {
            Object content = messages.get(0).get("content");
            if (content instanceof String text) {
                return text;
            }
        }
        StringBuilder sb = new StringBuilder();
        for (Map<String, Object> msg : messages) {
            Object role = msg.get("role");
            Object content = msg.get("content");
            if (content instanceof String text) {
                sb.append('[').append(role).append("] ").append(text).append('\n');
            } else if (content instanceof List<?> parts) {
                for (Object part : parts) {
                    if (part instanceof Map<?, ?> partMap && "text".equals(partMap.get("type"))) {
                        sb.append('[').append(role).append("] ").append(partMap.get("text")).append('\n');
                    }
                }
            }
        }
        return sb.toString();
    }

    static String extractTextParts(JsonNode parts) {
        if (!parts.isArray()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (JsonNode part : parts) {
            if (part.hasNonNull("text")) {
                sb.append(part.get("text").asText());
            }
        }
        return sb.toString();
    }

}
