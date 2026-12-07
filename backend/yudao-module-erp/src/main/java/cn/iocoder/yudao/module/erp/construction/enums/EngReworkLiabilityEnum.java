package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * 返工责任归属枚举
 */
@RequiredArgsConstructor
@Getter
public enum EngReworkLiabilityEnum implements ArrayValuable<String> {

    OWNER("OWNER", "甲方原因"),
    SELF("SELF", "乙方自责"),
    SUPPLIER("SUPPLIER", "供应商原因");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(EngReworkLiabilityEnum::getType).toArray(String[]::new);

    /**
     * 责任归属
     */
    private final String type;
    /**
     * 名称
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String type) {
        return type != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(type));
    }

}
