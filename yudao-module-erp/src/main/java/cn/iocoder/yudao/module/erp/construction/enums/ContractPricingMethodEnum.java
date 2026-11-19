package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * 合同计价方式枚举
 */
@RequiredArgsConstructor
@Getter
public enum ContractPricingMethodEnum implements ArrayValuable<String> {

    BOQ("BOQ", "清单"),
    LUMP_SUM("LUMP_SUM", "总价"),
    UNIT_PRICE("UNIT_PRICE", "单价"),
    COST_PLUS("COST_PLUS", "成本加酬金");

    public static final String[] ARRAYS = Arrays.stream(values()).map(ContractPricingMethodEnum::getMethod).toArray(String[]::new);

    /**
     * 计价方式
     */
    private final String method;
    /**
     * 计价方式名
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String method) {
        return method != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(method));
    }

}
