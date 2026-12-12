package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 施工日志填报来源枚举
 */
@AllArgsConstructor
@Getter
public enum ConstructionLogSourceTypeEnum implements ArrayValuable<String> {

    MANUAL("MANUAL", "人工填报"),
    AI("AI", "AI 代填");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ConstructionLogSourceTypeEnum::getType)
            .toArray(String[]::new);

    private final String type;
    private final String label;

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
