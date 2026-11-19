package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 工资单范围类型枚举
 */
@RequiredArgsConstructor
@Getter
public enum PayrollScopeTypeEnum implements ArrayValuable<String> {

    ALL("ALL", "全部"),
    PROJECT("PROJECT", "项目"),
    TEAM("TEAM", "班组");

    public static final String[] ARRAYS = Arrays.stream(values()).map(PayrollScopeTypeEnum::getType).toArray(String[]::new);

    /**
     * 范围类型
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

    public static PayrollScopeTypeEnum getByType(String type) {
        return Arrays.stream(values()).filter(item -> item.getType().equals(type))
                .findFirst().orElse(null);
    }

}
