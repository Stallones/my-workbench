package cn.iocoder.yudao.module.mcp.enums;

import cn.hutool.core.util.StrUtil;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 模型供应商枚举
 */
@Getter
@AllArgsConstructor
public enum AiModelProviderEnum {

    OPENAI_COMPAT("OPENAI_COMPAT", "OpenAI 兼容接口"),
    DEEPSEEK("DEEPSEEK", "DeepSeek"),
    GEMINI("GEMINI", "Google Gemini"),
    ANTHROPIC("ANTHROPIC", "Anthropic Claude"),
    OLLAMA("OLLAMA", "本地 Ollama");

    private final String code;
    private final String name;

    public static AiModelProviderEnum of(String code) {
        if (StrUtil.isBlank(code)) {
            return null;
        }
        return Arrays.stream(values())
                .filter(e -> e.code.equalsIgnoreCase(code.trim()))
                .findFirst()
                .orElse(null);
    }

}
