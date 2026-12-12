package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 施工日志天气枚举
 */
@AllArgsConstructor
@Getter
public enum ConstructionLogWeatherEnum implements ArrayValuable<String> {

    SUNNY("SUNNY", "晴"),
    CLOUDY("CLOUDY", "阴"),
    RAINY("RAINY", "雨"),
    SNOWY("SNOWY", "雪");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ConstructionLogWeatherEnum::getCode)
            .toArray(String[]::new);

    private final String code;
    private final String label;

    public static ConstructionLogWeatherEnum of(String code) {
        if (code == null) {
            return null;
        }
        String normalized = code.trim().toUpperCase();
        for (ConstructionLogWeatherEnum item : values()) {
            if (item.code.equals(normalized) || item.label.equals(code.trim())) {
                return item;
            }
        }
        return null;
    }

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
