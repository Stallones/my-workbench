package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 付款收款对象类型枚举
 */
@RequiredArgsConstructor
@Getter
public enum PayeeTypeEnum implements ArrayValuable<String> {

    WORKER("WORKER", "工人"),
    TEAM("TEAM", "班组"),
    EMPLOYEE("EMPLOYEE", "员工"),
    SUPPLIER("SUPPLIER", "供应商"),
    SUBCONTRACTOR("SUBCONTRACTOR", "分包商"),
    OTHER("OTHER", "其他");

    public static final String[] ARRAYS = Arrays.stream(values()).map(PayeeTypeEnum::getType).toArray(String[]::new);

    /**
     * 收款对象类型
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

}
