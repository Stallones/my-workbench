package cn.iocoder.yudao.module.mcp.framework.provider;

import java.util.List;
import java.util.Map;

/**
 * 统一 AI 模型协议响应
 */
public record AiProviderResponse(
        String content,
        List<Map<String, Object>> toolCalls,
        String rawBody
) {
}
