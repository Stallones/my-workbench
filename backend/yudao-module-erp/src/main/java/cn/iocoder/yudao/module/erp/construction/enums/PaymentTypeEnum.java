package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 付款单类型枚举
 */
@RequiredArgsConstructor
@Getter
public enum PaymentTypeEnum implements ArrayValuable<String> {

    SALARY("SALARY", "工资"),
    REIMBURSE("REIMBURSE", "报销"),
    LOAN("LOAN", "借支"),
    SUBCONTRACT("SUBCONTRACT", "分包"),
    PREPAY("PREPAY", "预付"),
    TAX("TAX", "税金"),
    OTHER("OTHER", "其他"),
    PURCHASE("PURCHASE", "采购付款"),
    MACHINE("MACHINE", "机械付款"),
    MEAL("MEAL", "餐费付款");

    public static final String[] ARRAYS = Arrays.stream(values()).map(PaymentTypeEnum::getType).toArray(String[]::new);

    /**
     * 付款类型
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
