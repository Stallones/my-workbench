package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 项目类型枚举
 */
@RequiredArgsConstructor
@Getter
public enum ProjectTypeEnum implements ArrayValuable<String> {

    PROJECT("PROJECT", "工程项目"),
    OVERHEAD("OVERHEAD", "公司公共费用");

    public static final String[] ARRAYS = Arrays.stream(values()).map(ProjectTypeEnum::getType).toArray(String[]::new);

    /**
     * 项目类型
     */
    private final String type;
    /**
     * 类型名
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String type) {
        return type != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(type));
    }

    public static ProjectTypeEnum getByType(String type) {
        return Arrays.stream(values()).filter(item -> item.getType().equals(type))
                .findFirst().orElse(null);
    }

}
