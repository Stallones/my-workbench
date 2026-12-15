package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * 餐费统计餐次枚举
 */
@RequiredArgsConstructor
@Getter
public enum MealTypeEnum implements ArrayValuable<String> {

    LUNCH("LUNCH", "中餐"),
    DINNER("DINNER", "晚餐");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(MealTypeEnum::getType).toArray(String[]::new);

    private final String type;
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String type) {
        return type != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(type));
    }

    public static String getNameByType(String type) {
        if (type == null) {
            return "";
        }
        return Arrays.stream(values())
                .filter(item -> item.getType().equals(type))
                .map(MealTypeEnum::getName)
                .findFirst()
                .orElse(type);
    }

}
