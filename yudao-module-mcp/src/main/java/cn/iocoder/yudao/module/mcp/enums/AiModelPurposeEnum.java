package cn.iocoder.yudao.module.mcp.enums;

import cn.hutool.core.util.StrUtil;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 模型用途枚举
 */
@Getter
@AllArgsConstructor
public enum AiModelPurposeEnum {

    GENERAL("GENERAL", "通用对话"),
    VISION_OCR("VISION_OCR", "视觉识图/OCR"),
    TEXT_EXTRACT("TEXT_EXTRACT", "文本结构化抽取"),
    EMBEDDING("EMBEDDING", "向量嵌入");

    private final String code;
    private final String name;

    public static AiModelPurposeEnum of(String code) {
        if (StrUtil.isBlank(code)) {
            return null;
        }
        return Arrays.stream(values())
                .filter(e -> e.code.equalsIgnoreCase(code.trim()))
                .findFirst()
                .orElse(null);
    }

}
