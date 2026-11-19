package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 质保金类型枚举
 */
@RequiredArgsConstructor
@Getter
public enum RetentionTypeEnum implements ArrayValuable<String> {

    QUALITY("QUALITY", "质量保证金"),
    PERFORMANCE("PERFORMANCE", "履约保证金"),
    WAGE_DEPOSIT("WAGE_DEPOSIT", "农民工工资保证金"),
    OTHER("OTHER", "其他");

    public static final String[] ARRAYS = Arrays.stream(values()).map(RetentionTypeEnum::getRetentionType).toArray(String[]::new);

    /**
     * 类型
     */
    private final String retentionType;
    /**
     * 类型名
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String retentionType) {
        return retentionType != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(retentionType));
    }

}
