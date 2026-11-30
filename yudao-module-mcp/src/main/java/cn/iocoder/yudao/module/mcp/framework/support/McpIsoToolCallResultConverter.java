package cn.iocoder.yudao.module.mcp.framework.support;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.ai.tool.execution.ToolCallResultConverter;

import java.lang.reflect.Type;

/**
 * Spring AI @Tool 结果转换器：统一按 ISO 日期格式输出 JSON，避免 String 结果二次转义。
 */
public class McpIsoToolCallResultConverter implements ToolCallResultConverter {

    @Override
    public String convert(Object result, Type returnType) {
        if (result == null) {
            return "null";
        }
        if (result instanceof String str) {
            String trimmed = str.trim();
            if ((trimmed.startsWith("{") && trimmed.endsWith("}"))
                    || (trimmed.startsWith("[") && trimmed.endsWith("]"))) {
                try {
                    JsonNode ignored = McpIsoJsonSupport.getMapper().readTree(trimmed);
                    return str;
                } catch (Exception ignored) {
                    // 非合法 JSON 文本则按普通 JSON 字符串序列化
                }
            }
            return McpIsoJsonSupport.toJson(str);
        }
        return McpIsoJsonSupport.toJson(result);
    }

}
